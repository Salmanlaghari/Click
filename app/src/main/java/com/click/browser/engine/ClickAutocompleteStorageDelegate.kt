package com.click.browser.engine

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoResult

/**
 * GeckoView login storage for Click's own password vault.
 *
 * The save-login UI and the encrypted write are owned by Click's per-tab
 * PromptDelegate, so [onLoginSave] deliberately does not write a second
 * copy — confirmed saves are already persisted before the prompt resolves.
 *
 * Fetch (autofill) is served from [PasswordManager] and is gated by BOTH
 * the password-manager enabled flag AND the "Autofill in Click" toggle:
 * - [onLoginFetch] with a domain returns ONLY records whose stored host is
 *   exactly that domain (see [savedPasswordsForExactHost]). The earlier
 *   all-empty implementation existed so an origin-only record could never
 *   leak into a different port or site; exact-host matching plus keeping
 *   each record's stored origin on the returned entry (Gecko re-checks the
 *   origin before filling) preserves that guarantee while letting Gecko
 *   fill forms in regular GeckoView tabs.
 * - The no-domain [onLoginFetch] stays empty on purpose: without a domain
 *   there is nothing safe to match against.
 *
 * Threading: GeckoView invokes StorageDelegate methods on the UI thread, so
 * this delegate never blocks. It answers synchronously from
 * [PasswordManager]'s in-memory cache when the vault is already loaded
 * (the cache path is likewise gated by both flags — see
 * [PasswordManager.cachedLoginsForHost]), and otherwise completes the
 * returned [GeckoResult] asynchronously once the IO read lands.
 *
 * Address and card fetches are gated by the "Autofill in Click" toggle
 * alone (via [autofillEnabled]).
 */
internal class ClickAutocompleteStorageDelegate(context: Context) : Autocomplete.StorageDelegate {

    private val appContext = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onLoginFetch(): GeckoResult<Array<Autocomplete.LoginEntry>> =
        GeckoResult.fromValue(emptyArray())

    override fun onLoginFetch(domain: String): GeckoResult<Array<Autocomplete.LoginEntry>> {
        PasswordManager.cachedLoginsForHost(domain)?.let { cached ->
            return GeckoResult.fromValue(cached.toLoginEntries())
        }
        val result = GeckoResult<Array<Autocomplete.LoginEntry>>()
        ioScope.launch {
            val entries = try {
                if (PasswordManager.isEnabled(appContext) &&
                    PasswordManager.autofillEnabled(appContext)
                ) {
                    PasswordManager.getAllForHost(appContext, domain)
                } else {
                    emptyList()
                }
            } catch (error: Exception) {
                // The requested domain is deliberately not logged: it names
                // a site the user has a saved login for.
                Log.w(TAG, "Login fetch failed", error)
                emptyList()
            }
            result.complete(entries.toLoginEntries())
        }
        return result
    }

    override fun onLoginSave(login: Autocomplete.LoginEntry) = Unit

    /**
     * Address autofill, served from [SecureAddressStore] and gated by the
     * user's Autofill toggle (the same switch as in Privacy & Security —
     * before this, that toggle was written but never read anywhere).
     * Async like the login fetch: encrypted-prefs reads involve Keystore
     * crypto and must never block the UI thread Gecko calls us on.
     */
    override fun onAddressFetch(): GeckoResult<Array<Autocomplete.Address>> {
        val result = GeckoResult<Array<Autocomplete.Address>>()
        ioScope.launch {
            val entries = try {
                if (autofillEnabled()) {
                    SecureAddressStore.listAddresses(appContext).toAutocompleteAddresses()
                } else {
                    emptyArray()
                }
            } catch (error: Exception) {
                Log.w(TAG, "Address fetch failed", error)
                emptyArray()
            }
            result.complete(entries)
        }
        return result
    }

    /** Card autofill, served from [SecureCardStore] under the same toggle. */
    override fun onCreditCardFetch(): GeckoResult<Array<Autocomplete.CreditCard>> {
        val result = GeckoResult<Array<Autocomplete.CreditCard>>()
        ioScope.launch {
            val entries = try {
                if (autofillEnabled()) {
                    SecureCardStore.listCards(appContext).toAutocompleteCards()
                } else {
                    emptyArray()
                }
            } catch (error: Exception) {
                Log.w(TAG, "Card fetch failed", error)
                emptyArray()
            }
            result.complete(entries)
        }
        return result
    }

    /**
     * The engine asks us to keep an address the user just used on a form.
     * Persist it into the same encrypted store the Addresses screen edits,
     * skipping an exact name+street duplicate so re-submits don't pile up.
     */
    override fun onAddressSave(address: Autocomplete.Address) {
        ioScope.launch {
            try {
                if (!autofillEnabled()) return@launch
                val existing = SecureAddressStore.listAddresses(appContext)
                val isDuplicate = existing.any {
                    it.name.equals(address.name.orEmpty(), ignoreCase = true) &&
                        it.streetAddress.equals(address.streetAddress.orEmpty(), ignoreCase = true)
                }
                if (!isDuplicate) {
                    SecureAddressStore.addAddress(
                        appContext,
                        SavedAddress(
                            id = address.guid?.takeIf { it.isNotBlank() }
                                ?: java.util.UUID.randomUUID().toString(),
                            label = "Web form",
                            name = address.name.orEmpty(),
                            organization = address.organization.orEmpty(),
                            streetAddress = address.streetAddress.orEmpty(),
                            city = address.addressLevel2.orEmpty(),
                            state = address.addressLevel1.orEmpty(),
                            district = address.addressLevel3.orEmpty(),
                            postalCode = address.postalCode.orEmpty(),
                            country = address.country.orEmpty(),
                            phone = address.tel.orEmpty(),
                            email = address.email.orEmpty()
                        )
                    )
                }
            } catch (error: Exception) {
                Log.w(TAG, "Address save failed", error)
            }
        }
    }

    /** Card counterpart of [onAddressSave]: dedupe by card number digits. */
    override fun onCreditCardSave(card: Autocomplete.CreditCard) {
        ioScope.launch {
            try {
                if (!autofillEnabled()) return@launch
                val digits = card.number.orEmpty().filter { it.isDigit() }
                if (digits.length < 13) return@launch
                val existing = SecureCardStore.listCards(appContext)
                if (existing.none { it.number == digits }) {
                    val month = card.expirationMonth.orEmpty().padStart(2, '0')
                    val year = card.expirationYear.orEmpty().takeLast(2)
                    SecureCardStore.addCard(
                        appContext,
                        PaymentCard(
                            label = "Web form",
                            cardholder = card.name.orEmpty(),
                            number = digits,
                            expiry = "$month/$year"
                        )
                    )
                }
            } catch (error: Exception) {
                Log.w(TAG, "Card save failed", error)
            }
        }
    }

    /**
     * Autofill gate for addresses and cards, delegated to
     * [PasswordManager.autofillEnabled] so the read also refreshes its
     * in-memory cache (fail-open on read failure, as before).
     */
    private suspend fun autofillEnabled(): Boolean =
        PasswordManager.autofillEnabled(appContext)

    private fun List<SavedAddress>.toAutocompleteAddresses(): Array<Autocomplete.Address> =
        map { saved ->
            Autocomplete.Address.Builder()
                .guid(saved.id)
                .name(saved.name)
                .organization(saved.organization)
                .streetAddress(saved.streetAddress)
                .addressLevel1(saved.state)
                .addressLevel2(saved.city)
                .addressLevel3(saved.district)
                .postalCode(saved.postalCode)
                .country(saved.country)
                .tel(saved.phone)
                .email(saved.email)
                .build()
        }.toTypedArray()

    private fun List<PaymentCard>.toAutocompleteCards(): Array<Autocomplete.CreditCard> =
        mapNotNull { card ->
            val month = card.expiry.substringBefore("/").trim()
            val yearShort = card.expiry.substringAfter("/", "").trim()
            if (month.isBlank() || yearShort.isBlank()) {
                null
            } else {
                Autocomplete.CreditCard.Builder()
                    .guid(card.id)
                    .name(card.cardholder)
                    .number(card.number)
                    .expirationMonth(month)
                    .expirationYear(if (yearShort.length == 2) "20$yearShort" else yearShort)
                    .build()
            }
        }.toTypedArray()

    private fun List<SavedPassword>.toLoginEntries(): Array<Autocomplete.LoginEntry> =
        map { saved ->
            Autocomplete.LoginEntry.Builder()
                .origin(saved.origin)
                .username(saved.username)
                .password(saved.password)
                .build()
        }.toTypedArray()

    private companion object {
        const val TAG = "ClickAutocomplete"
    }
}
