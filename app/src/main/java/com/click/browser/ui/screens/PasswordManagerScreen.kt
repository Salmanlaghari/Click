package com.click.browser.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.datastore.preferences.core.edit
import com.click.browser.engine.AppSettings
import com.click.browser.engine.BrowserSettingsPolicy
import com.click.browser.engine.ModeTheme
import com.click.browser.engine.PasswordManager
import com.click.browser.engine.SavedPassword
import com.click.browser.engine.dataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Saved passwords management: lists all saved logins (decrypted in memory
 * only), with per-entry delete and a "delete all" option. Passwords are
 * shown masked by default; tap the eye to reveal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordManagerScreen(
    theme: ModeTheme,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var passwords by remember { mutableStateOf<List<SavedPassword>>(emptyList()) }
    var revealed by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteAll by remember { mutableStateOf(false) }
    // IronFox-style password settings (Prince, 15 Dec 2026): save mode,
    // autofill in Click, and never-save exceptions — all wired to the
    // real offer gate in PasswordManager.saveOfferAllowed.
    var saveMode by remember {
        mutableStateOf(BrowserSettingsPolicy.SavePasswordMode.ASK)
    }
    var autofillOn by remember { mutableStateOf(true) }
    var exceptions by remember { mutableStateOf<Set<String>>(emptySet()) }
    var newException by remember { mutableStateOf("") }
    var exceptionError by remember { mutableStateOf<String?>(null) }
    var settingsError by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var settingsLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        passwords = PasswordManager.getAll(context)
        try {
            val prefs = context.dataStore.data.first()
            saveMode = BrowserSettingsPolicy.normalizeSavePasswordMode(
                prefs[AppSettings.SAVE_PASSWORD_MODE]
            )
            autofillOn = prefs[AppSettings.AUTOFILL_ENABLED] ?: true
            exceptions = prefs[AppSettings.SAVE_PASSWORD_EXCEPTIONS] ?: emptySet()
            settingsLoaded = true
        } catch (_: Exception) {
            loadError = "Couldn't load password settings. Controls are disabled — reopen this screen to try again."
        }
    }

    fun refresh() {
        scope.launch { passwords = PasswordManager.getAll(context) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Saved Passwords", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (passwords.isNotEmpty()) {
                        TextButton(onClick = { showDeleteAll = true }) {
                            Text("Delete all", color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = theme.background,
                    titleContentColor = theme.onSurface
                )
            )
        },
        containerColor = theme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = theme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        if (loadError != null) {
                            Text(
                                loadError!!,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        if (settingsError != null) {
                            Text(
                                settingsError!!,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        Text(
                            "Save passwords",
                            color = theme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                        Text(
                            "When you sign in on a site, Click can offer to save the login.",
                            color = theme.onSurface.copy(alpha = 0.6f),
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        listOf(
                            BrowserSettingsPolicy.SavePasswordMode.ASK to
                                ("Ask to save" to "Offer to save each new login"),
                            BrowserSettingsPolicy.SavePasswordMode.NEVER to
                                ("Never save" to "Never offer to save passwords")
                        ).forEach { (mode, labels) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = settingsLoaded) {
                                        val previousMode = saveMode
                                        saveMode = mode
                                        settingsError = null
                                        scope.launch {
                                            try {
                                                context.dataStore.edit { prefs ->
                                                    prefs[AppSettings.SAVE_PASSWORD_MODE] =
                                                        BrowserSettingsPolicy.savePasswordModeValue(mode)
                                                }
                                            } catch (_: Exception) {
                                                saveMode = previousMode
                                                settingsError = "Couldn't save this setting. Please try again."
                                            }
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = saveMode == mode,
                                    onClick = null,
                                    enabled = settingsLoaded
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(labels.first, color = theme.onSurface, fontSize = 14.sp)
                                    Text(
                                        labels.second,
                                        color = theme.onSurface.copy(alpha = 0.6f),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            color = theme.onSurface.copy(alpha = 0.1f),
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Autofill in Click",
                                    color = theme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    "Fill saved logins, addresses and cards on web forms.",
                                    color = theme.onSurface.copy(alpha = 0.6f),
                                    fontSize = 12.sp
                                )
                            }
                            Switch(
                                checked = autofillOn,
                                enabled = settingsLoaded,
                                onCheckedChange = { on ->
                                    val previousAutofill = autofillOn
                                    autofillOn = on
                                    settingsError = null
                                    scope.launch {
                                        try {
                                            context.dataStore.edit { prefs ->
                                                prefs[AppSettings.AUTOFILL_ENABLED] = on
                                            }
                                            PasswordManager.setCachedAutofill(on)
                                        } catch (_: Exception) {
                                            autofillOn = previousAutofill
                                            PasswordManager.setCachedAutofill(previousAutofill)
                                            settingsError = "Couldn't save this setting. Please try again."
                                        }
                                    }
                                }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                try {
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE)
                                    )
                                } catch (_: Exception) {
                                    try {
                                        context.startActivity(
                                            Intent(android.provider.Settings.ACTION_SETTINGS)
                                        )
                                    } catch (_: Exception) { }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("System autofill service (other apps)", fontSize = 13.sp) }
                        Text(
                            "Click itself is not a system autofill provider. This opens the Android setting where you pick a provider, such as Google, for autofill in other apps.",
                            color = theme.onSurface.copy(alpha = 0.6f),
                            fontSize = 12.sp
                        )
                        HorizontalDivider(
                            color = theme.onSurface.copy(alpha = 0.1f),
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        Text(
                            "Exceptions — never save for these sites",
                            color = theme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        if (exceptions.isEmpty()) {
                            Text(
                                "No exceptions yet.",
                                color = theme.onSurface.copy(alpha = 0.6f),
                                fontSize = 12.sp
                            )
                        } else {
                            exceptions.sorted().forEach { host ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        host,
                                        color = theme.onSurface,
                                        fontSize = 13.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            val previousExceptions = exceptions
                                            val updated = exceptions - host
                                            exceptions = updated
                                            exceptionError = null
                                            scope.launch {
                                                try {
                                                    context.dataStore.edit { prefs ->
                                                        prefs[AppSettings.SAVE_PASSWORD_EXCEPTIONS] = updated
                                                    }
                                                } catch (_: Exception) {
                                                    exceptions = previousExceptions
                                                    exceptionError = "Couldn't remove this exception. Please try again."
                                                }
                                            }
                                        },
                                        enabled = settingsLoaded
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Remove exception",
                                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newException,
                                onValueChange = {
                                    newException = it
                                    exceptionError = null
                                },
                                label = { Text("example.com") },
                                singleLine = true,
                                enabled = settingsLoaded,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val host = BrowserSettingsPolicy.normalizeExceptionHost(newException)
                                    if (host == null) {
                                        exceptionError = "Enter a valid site, like example.com"
                                    } else {
                                        val previousExceptions = exceptions
                                        val updated = exceptions + host
                                        exceptions = updated
                                        exceptionError = null
                                        scope.launch {
                                            try {
                                                context.dataStore.edit { prefs ->
                                                    prefs[AppSettings.SAVE_PASSWORD_EXCEPTIONS] = updated
                                                }
                                                newException = ""
                                            } catch (_: Exception) {
                                                exceptions = previousExceptions
                                                exceptionError = "Couldn't save this exception. Please try again."
                                            }
                                        }
                                    }
                                },
                                enabled = settingsLoaded
                            ) { Text("Add") }
                        }
                        if (exceptionError != null) {
                            Text(
                                exceptionError!!,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            if (passwords.isEmpty()) {
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
                    ) {
                        Text("🔐", fontSize = 48.sp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "No saved passwords yet.",
                            color = theme.onSurface.copy(alpha = 0.7f),
                            fontSize = 15.sp
                        )
                        Text(
                            "Log into a site and Click will offer to save it.",
                            color = theme.onSurface.copy(alpha = 0.5f),
                            fontSize = 13.sp
                        )
                    }
                }
            }
            item {
                    Text(
                        "🔒 Credential values use Android Keystore AES-GCM; site names stay on this device for matching. Hardware backing depends on your device. Authenticate before viewing or filling saved logins.",
                        color = theme.onSurface.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                items(passwords, key = { it.origin + it.username }) { pw ->
                    val key = pw.origin + pw.username
                    val isRevealed = key in revealed
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = theme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    pw.origin.removePrefix("https://"),
                                    color = theme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    pw.username.ifBlank { "(no username)" },
                                    color = theme.onSurface.copy(alpha = 0.7f),
                                    fontSize = 13.sp
                                )
                                Text(
                                    if (isRevealed) pw.password else "••••••••",
                                    color = theme.onSurface.copy(alpha = 0.6f),
                                    fontSize = 13.sp
                                )
                            }
                            IconButton(onClick = {
                                revealed = if (isRevealed) revealed - key else revealed + key
                            }) {
                                Icon(
                                    if (isRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (isRevealed) "Hide" else "Show",
                                    tint = theme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    PasswordManager.deleteForOrigin(context, pw.origin, pw.username)
                                    refresh()
                                }
                            }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete",
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
        }

        if (showDeleteAll) {
            AlertDialog(
                onDismissRequest = { showDeleteAll = false },
                title = { Text("Delete all passwords?") },
                text = { Text("This removes all ${passwords.size} saved logins. This cannot be undone.") },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch {
                            PasswordManager.clearAll(context)
                            refresh()
                        }
                        showDeleteAll = false
                    }) {
                        Text("Delete all", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteAll = false }) { Text("Cancel") }
                }
            )
        }
    }
}
