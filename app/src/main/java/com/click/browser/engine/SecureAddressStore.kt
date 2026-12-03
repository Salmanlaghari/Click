package com.click.browser.engine

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Saved addresses stored in EncryptedSharedPreferences (AES-256-GCM, key in
 * the Android Keystore) — the same on-device-only treatment as payment cards
 * ([SecureCardStore]). Addresses NEVER leave the device and are never logged.
 *
 * They serve two real consumers:
 * - the Addresses settings screen (view / add / edit / delete), and
 * - GeckoView address autofill via [ClickAutocompleteStorageDelegate]
 *   (`onAddressFetch`), gated by the user's Autofill toggle.
 *
 * Field names mirror GeckoView's `Autocomplete.Address` so the delegate
 * mapping stays one-to-one: addressLevel2 = city, addressLevel1 =
 * state/province, addressLevel3 = district/neighbourhood.
 */
data class SavedAddress(
    val id: String = UUID.randomUUID().toString(),
    val label: String,          // "Home", "Office" …
    val name: String,           // full name
    val organization: String = "",
    val streetAddress: String,
    val city: String = "",      // GeckoView addressLevel2
    val state: String = "",     // GeckoView addressLevel1
    val district: String = "",  // GeckoView addressLevel3
    val postalCode: String = "",
    val country: String = "",
    val phone: String = "",     // GeckoView tel
    val email: String = "",
    val addedAt: Long = System.currentTimeMillis()
) {
    /** One-line summary for list rows: "Street, City". */
    val summary: String
        get() = listOf(streetAddress, city).filter { it.isNotBlank() }.joinToString(", ")
}

object SecureAddressStore {

    private const val TAG = "SecureAddressStore"
    private const val PREFS_FILE = "click_addresses"
    private const val ADDRESSES_KEY = "addresses_json_v1"

    /** Cached EncryptedSharedPreferences — same rationale as [SecureCardStore]:
     * MasterKey creation hits the Keystore, so build once per process. */
    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    private fun prefs(context: Context): SharedPreferences {
        return cachedPrefs ?: synchronized(this) {
            cachedPrefs ?: createPrefs(context.applicationContext).also { cachedPrefs = it }
        }
    }

    private fun createPrefs(appContext: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            appContext,
            PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    /**
     * Returns the saved addresses. Empty list = genuinely none saved.
     * @throws IllegalStateException when the encrypted store is unreadable or
     * the saved JSON is corrupt — callers surface this distinctly from
     * "no addresses yet" so data loss is never silent.
     */
    fun listAddresses(context: Context): List<SavedAddress> {
        val json = try {
            prefs(context).getString(ADDRESSES_KEY, null)
        } catch (e: Exception) {
            Log.w(TAG, "Encrypted prefs unreadable", e)
            throw IllegalStateException("Saved addresses couldn't be decrypted", e)
        } ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                SavedAddress(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    label = o.optString("label"),
                    name = o.optString("name"),
                    organization = o.optString("organization"),
                    streetAddress = o.optString("streetAddress"),
                    city = o.optString("city"),
                    state = o.optString("state"),
                    district = o.optString("district"),
                    postalCode = o.optString("postalCode"),
                    country = o.optString("country"),
                    phone = o.optString("phone"),
                    email = o.optString("email"),
                    addedAt = o.optLong("addedAt", System.currentTimeMillis())
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Address JSON corrupt", e)
            throw IllegalStateException("Saved addresses are corrupt and couldn't be read", e)
        }
    }

    /** Returns null when valid; otherwise a message explaining the problem. */
    fun validate(label: String, name: String, streetAddress: String): String? {
        if (label.isBlank()) return "Give the address a label (e.g. Home)"
        if (name.isBlank()) return "Full name is required"
        if (streetAddress.isBlank()) return "Street address is required"
        return null
    }

    /** Serializes the read-modify-write cycle of every mutation: the
     * Addresses screen and the GeckoView delegate (onAddressSave) can write
     * concurrently, and without this lock the last writer would silently
     * win and drop the other's change (Kilo WARNING, PR #282). */
    private val writeMutex = Mutex()

    /** All writes run on Dispatchers.IO: encrypted-prefs writes involve
     * Keystore crypto and must never block the UI thread. */
    suspend fun addAddress(context: Context, address: SavedAddress) {
        writeMutex.withLock {
            withContext(Dispatchers.IO) {
                persist(context, listAddresses(context) + address)
            }
        }
    }

    suspend fun updateAddress(context: Context, address: SavedAddress) {
        writeMutex.withLock {
            withContext(Dispatchers.IO) {
                persist(context, listAddresses(context).map { if (it.id == address.id) address else it })
            }
        }
    }

    suspend fun deleteAddress(context: Context, id: String) {
        writeMutex.withLock {
            withContext(Dispatchers.IO) {
                persist(context, listAddresses(context).filterNot { it.id == id })
            }
        }
    }

    private fun persist(context: Context, addresses: List<SavedAddress>) {
        val arr = JSONArray()
        addresses.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("label", a.label)
                    .put("name", a.name)
                    .put("organization", a.organization)
                    .put("streetAddress", a.streetAddress)
                    .put("city", a.city)
                    .put("state", a.state)
                    .put("district", a.district)
                    .put("postalCode", a.postalCode)
                    .put("country", a.country)
                    .put("phone", a.phone)
                    .put("email", a.email)
                    .put("addedAt", a.addedAt)
            )
        }
        // commit() (synchronous) not apply(): same reasoning as cards —
        // never risk losing a write if the process dies before the flush.
        // Failures THROW (Kilo WARNING, PR #282): a swallowed write error
        // would let callers report success while nothing was stored.
        val ok = try {
            prefs(context).edit().putString(ADDRESSES_KEY, arr.toString()).commit()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to persist addresses", e)
            throw IllegalStateException("Saved addresses couldn't be written", e)
        }
        if (!ok) {
            Log.w(TAG, "persist: commit() returned false")
            throw IllegalStateException("Saved addresses couldn't be written")
        }
    }
}
