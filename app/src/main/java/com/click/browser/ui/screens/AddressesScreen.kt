package com.click.browser.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.click.browser.engine.ModeTheme
import com.click.browser.engine.SavedAddress
import com.click.browser.engine.SecureAddressStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Saved addresses: stored encrypted on-device (see [SecureAddressStore]).
 * Used by GeckoView address autofill when the Autofill toggle is on, and
 * editable here — add / edit / delete, like Payment Methods.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddressesScreen(
    theme: ModeTheme,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var addresses by remember { mutableStateOf<List<SavedAddress>>(emptyList()) }
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SavedAddress?>(null) }
    var confirmDelete by remember { mutableStateOf<SavedAddress?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    // Save/delete failures surface here instead of being swallowed — the
    // store throws on write errors (Kilo WARNING, PR #282).
    var actionError by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        // Encrypted-prefs reads involve Keystore crypto — never on the UI thread.
        scope.launch {
            loadError = null
            addresses = try {
                withContext(Dispatchers.IO) { SecureAddressStore.listAddresses(context) }
            } catch (e: Exception) {
                loadError = (e.message ?: "Couldn't load saved addresses").take(120)
                emptyList()
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Addresses", fontWeight = FontWeight.Bold, color = theme.onSurface) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = theme.onSurface)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = theme.topBarBg)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = null; showEditor = true },
                containerColor = theme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add address", tint = theme.surface)
            }
        },
        containerColor = theme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp)
        ) {
            Text(
                "Stored encrypted on this device only — Click never uploads your addresses. " +
                    "With Autofill on, Click can offer them on web checkout and contact forms.",
                fontSize = 12.sp, color = theme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(12.dp))
            if (loadError != null) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Couldn't load saved addresses",
                                fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                loadError!!,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                            )
                        }
                        TextButton(onClick = { refresh() }) { Text("Retry", fontSize = 12.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            // Local val: a delegated state var can't be smart-cast, so the
            // banner binds the message once instead of using !! (Kilo, PR #282).
            val actionErrorMessage = actionError
            if (actionErrorMessage != null) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            actionErrorMessage,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { actionError = null }) { Text("Dismiss", fontSize = 12.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (addresses.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.LocationOn, contentDescription = null,
                            tint = theme.onSurface.copy(alpha = 0.3f), modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("No saved addresses yet", color = theme.onSurface.copy(alpha = 0.5f), fontSize = 14.sp)
                        Text("Tap + to add one", color = theme.onSurface.copy(alpha = 0.4f), fontSize = 12.sp)
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(addresses, key = { it.id }) { address ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = theme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.LocationOn, contentDescription = null,
                                    tint = theme.primary, modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(address.label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = theme.onSurface)
                                    Text(address.name, fontSize = 13.sp, color = theme.onSurface.copy(alpha = 0.8f))
                                    if (address.summary.isNotBlank()) {
                                        Text(
                                            address.summary,
                                            fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.55f)
                                        )
                                    }
                                }
                                IconButton(onClick = { editing = address; showEditor = true }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = theme.onSurface.copy(alpha = 0.6f))
                                }
                                IconButton(onClick = { confirmDelete = address }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        AddressEditorDialog(
            theme = theme,
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { address ->
                scope.launch {
                    try {
                        if (editing == null) SecureAddressStore.addAddress(context, address)
                        else SecureAddressStore.updateAddress(context, address.copy(id = editing!!.id, addedAt = editing!!.addedAt))
                        actionError = null
                    } catch (e: Exception) {
                        actionError = "Couldn't save the address — stored data was not changed. " +
                            (e.message ?: "").take(80)
                    }
                    refresh()
                    showEditor = false
                }
            }
        )
    }

    confirmDelete?.let { address ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete address?") },
            text = { Text("“${address.label}” (${address.name}) will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            SecureAddressStore.deleteAddress(context, address.id)
                            actionError = null
                        } catch (e: Exception) {
                            actionError = "Couldn't delete the address — it is still stored. " +
                                (e.message ?: "").take(80)
                        }
                        refresh()
                        confirmDelete = null
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AddressEditorDialog(
    theme: ModeTheme,
    initial: SavedAddress?,
    onDismiss: () -> Unit,
    onSave: (SavedAddress) -> Unit
) {
    var label by remember { mutableStateOf(initial?.label ?: "") }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var organization by remember { mutableStateOf(initial?.organization ?: "") }
    var street by remember { mutableStateOf(initial?.streetAddress ?: "") }
    var city by remember { mutableStateOf(initial?.city ?: "") }
    var state by remember { mutableStateOf(initial?.state ?: "") }
    var district by remember { mutableStateOf(initial?.district ?: "") }
    var postalCode by remember { mutableStateOf(initial?.postalCode ?: "") }
    var country by remember { mutableStateOf(initial?.country ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var email by remember { mutableStateOf(initial?.email ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    @Composable
    fun field(
        value: String,
        onChange: (String) -> Unit,
        labelText: String,
        keyboardType: KeyboardType = KeyboardType.Text
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it); error = null },
            label = { Text(labelText) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add address" else "Edit address", color = theme.onSurface) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                field(label, { label = it }, "Label (e.g. Home)")
                field(name, { name = it }, "Full name")
                field(organization, { organization = it }, "Organization (optional)")
                field(street, { street = it }, "Street address")
                field(city, { city = it }, "City")
                field(state, { state = it }, "State / Province")
                field(district, { district = it }, "District (optional)")
                field(postalCode, { postalCode = it }, "Postal code", KeyboardType.Number)
                field(country, { country = it }, "Country")
                field(phone, { phone = it }, "Phone", KeyboardType.Phone)
                field(email, { email = it }, "Email", KeyboardType.Email)
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                Text(
                    "Encrypted with your device's secure key before storage.",
                    fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.5f)
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val problem = SecureAddressStore.validate(label.trim(), name.trim(), street.trim())
                if (problem != null) {
                    error = problem
                } else {
                    onSave(
                        SavedAddress(
                            label = label.trim(),
                            name = name.trim(),
                            organization = organization.trim(),
                            streetAddress = street.trim(),
                            city = city.trim(),
                            state = state.trim(),
                            district = district.trim(),
                            postalCode = postalCode.trim(),
                            country = country.trim(),
                            phone = phone.trim(),
                            email = email.trim()
                        )
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
