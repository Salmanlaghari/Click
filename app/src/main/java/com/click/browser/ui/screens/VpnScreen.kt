package com.click.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.click.browser.engine.vpn.VpnController
import com.click.browser.engine.vpn.VlessLink
import com.click.browser.engine.vpn.VpnServer
import kotlinx.coroutines.launch

/**
 * Click VPN — manual custom server list only.
 *
 * There is no built-in server and no connect button in this build.
 * Servers the user adds are stored on this device only. V9 Shield
 * (DNS protection) is separate and keeps working.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun VpnScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var servers by remember { mutableStateOf<List<VpnServer>>(emptyList()) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingServer by remember { mutableStateOf<VpnServer?>(null) }

    fun refresh() {
        scope.launch {
            servers = VpnController.getServers(context)
            selectedId = VpnController.getSelectedServer(context)?.id
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Click VPN") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Honest notice: manual servers only, no connect yet.
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Manual servers only",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Connecting is not supported in this build yet. Servers you add are saved on this device only — there is no connect button. " +
                        "V9 Shield (DNS protection) is separate and keeps working.",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Text("Servers", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))

            if (servers.isEmpty()) {
                Text(
                    "No manual servers yet. Add your own server below.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
            }

            servers.forEach { server ->
                ServerRow(
                    server = server,
                    selected = server.id == selectedId,
                    onSelect = {
                        scope.launch {
                            VpnController.selectServer(context, server.id)
                            selectedId = server.id
                        }
                    },
                    onEdit = { editingServer = server },
                    onDelete = {
                        scope.launch {
                            VpnController.removeCustomServer(context, server.id)
                            refresh()
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add custom server")
            }
        }
    }

    if (showAddDialog) {
        ServerEditorDialog(
            initial = null,
            onDismiss = { showAddDialog = false },
            onSave = { name, url, onResult ->
                scope.launch {
                    val saved = runCatching {
                        VpnController.addCustomServer(context, name, url)
                    }.getOrDefault(false)
                    if (saved) {
                        showAddDialog = false
                        refresh()
                        onResult(null)
                    } else {
                        onResult("Couldn't save this server. Check the link and try again.")
                    }
                }
            }
        )
    }

    editingServer?.let { server ->
        ServerEditorDialog(
            initial = server,
            onDismiss = { editingServer = null },
            onSave = { name, url, onResult ->
                scope.launch {
                    val saved = runCatching {
                        VpnController.updateCustomServer(context, server.id, name, url)
                    }.getOrDefault(false)
                    if (saved) {
                        editingServer = null
                        refresh()
                        onResult(null)
                    } else {
                        onResult("Couldn't save this server. Check the link and try again.")
                    }
                }
            }
        )
    }
}

@Composable
private fun ServerRow(
    server: VpnServer,
    selected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect),
        shape = RoundedCornerShape(12.dp),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(server.flagEmoji, fontSize = 24.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(server.name, fontWeight = FontWeight.SemiBold)
                Text(
                    VlessLink.parse(server.config)?.summary() ?: "Custom server",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Remove")
            }
        }
    }
}

@Composable
private fun ServerTextField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label) },
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder) }) else null,
        modifier = Modifier.fillMaxWidth(), singleLine = true
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ServerFieldDropdown(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = options.firstOrNull { it.first == selected }?.second ?: selected,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = { onSelect(value); expanded = false }
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

/**
 * Add/edit dialog for custom servers (B4). Two ways in, HA Tunnel style:
 * paste a share link (with clipboard import), or fill the manual VLESS
 * form field by field — both end up as the same validated share link.
 * The manual form only covers VLESS; other schemes edit as raw links.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ServerEditorDialog(
    initial: VpnServer?,
    onDismiss: () -> Unit,
    onSave: (name: String, url: String, onResult: (String?) -> Unit) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val initialVless = remember { initial?.let { VlessLink.parse(it.config) } }
    val manualAvailable = initial == null || initialVless != null
    var manualMode by remember { mutableStateOf(initial != null && initialVless != null) }
    var name by remember { mutableStateOf(initial?.name ?: initialVless?.name ?: "") }
    var url by remember { mutableStateOf(initial?.config ?: "") }
    var error by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    var fUuid by remember { mutableStateOf(initialVless?.uuid ?: "") }
    var fHost by remember { mutableStateOf(initialVless?.host ?: "") }
    var fPort by remember { mutableStateOf((initialVless?.port ?: 443).toString()) }
    var fFlow by remember { mutableStateOf(initialVless?.flow ?: "") }
    var fNetwork by remember { mutableStateOf(initialVless?.network ?: "tcp") }
    var fSecurity by remember { mutableStateOf(initialVless?.security ?: "reality") }
    var fSni by remember { mutableStateOf(initialVless?.sni ?: "") }
    var fFingerprint by remember { mutableStateOf(initialVless?.fingerprint ?: "") }
    var fPublicKey by remember { mutableStateOf(initialVless?.publicKey ?: "") }
    var fShortId by remember { mutableStateOf(initialVless?.shortId ?: "") }
    var fPath by remember { mutableStateOf(initialVless?.path ?: "") }
    var fHostHeader by remember { mutableStateOf(initialVless?.hostHeader ?: "") }
    var fServiceName by remember { mutableStateOf(initialVless?.serviceName ?: "") }
    var fAllowInsecure by remember { mutableStateOf(initialVless?.allowInsecure ?: false) }

    fun submit() {
        val finalUrl: String
        if (manualMode) {
            val port = fPort.trim().toIntOrNull()
            if (fUuid.isBlank() || fHost.isBlank()) {
                error = "UUID and server address are required."
                return
            }
            if (port == null || port !in 1..65535) {
                error = "Port must be a number between 1 and 65535."
                return
            }
            if (fSecurity == "reality" && fPublicKey.isBlank()) {
                error = "Reality servers need the public key (pbk)."
                return
            }
            if (fFlow.isNotBlank() && fSecurity == "none") {
                error = "The vision flow needs TLS or Reality security."
                return
            }
            finalUrl = VlessLink(
                uuid = fUuid.trim(),
                host = fHost.trim(),
                port = port,
                name = name.trim(),
                flow = fFlow,
                network = fNetwork,
                security = fSecurity,
                sni = fSni.trim(),
                fingerprint = fFingerprint.trim(),
                publicKey = fPublicKey.trim(),
                shortId = fShortId.trim(),
                path = fPath.trim(),
                hostHeader = fHostHeader.trim(),
                serviceName = fServiceName.trim(),
                encryption = initialVless?.encryption ?: "none",
                allowInsecure = fAllowInsecure
            ).toShareLink()
        } else {
            finalUrl = url.trim()
            if (finalUrl.isBlank()) {
                error = "Paste a proxy URL first."
                return
            }
        }
        val pastedVless = if (!manualMode) VlessLink.parse(finalUrl) else null
        if (pastedVless != null && pastedVless.security == "reality" && pastedVless.publicKey.isBlank()) {
            error = "Reality servers need the public key (pbk) in the link."
            return
        }
        if (!VpnController.isSupportedCustomServerLink(finalUrl)) {
            error = "This server isn't valid or supported. Use vless://, vmess://, trojan://, or ss://."
            return
        }
        saving = true
        error = ""
        onSave(name.trim(), finalUrl) { failure ->
            saving = false
            if (failure != null) error = failure
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(16.dp)) {
            Column(
                Modifier.padding(20.dp)
                    .heightIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    if (initial == null) "Add custom server" else "Edit server",
                    fontWeight = FontWeight.Bold, fontSize = 18.sp
                )
                Spacer(Modifier.height(12.dp))
                if (manualAvailable) {
                    Row(Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = !manualMode,
                            onClick = { manualMode = false; error = "" },
                            label = { Text("Paste link") }
                        )
                        Spacer(Modifier.width(8.dp))
                        FilterChip(
                            selected = manualMode,
                            onClick = { manualMode = true; error = "" },
                            label = { Text("Manual form (VLESS)") }
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
                ServerTextField("Name (e.g. My USA server)", name, { name = it })
                if (manualMode) {
                    ServerTextField("Server address", fHost, { fHost = it }, "node.example.com or 203.0.113.10")
                    ServerTextField("Port", fPort, { fPort = it.filter { c -> c.isDigit() } }, "443")
                    ServerTextField("UUID", fUuid, { fUuid = it })
                    ServerFieldDropdown(
                        "Transport",
                        listOf("tcp" to "TCP", "ws" to "WebSocket", "grpc" to "gRPC"),
                        fNetwork
                    ) { fNetwork = it }
                    ServerFieldDropdown(
                        "Security",
                        listOf("reality" to "Reality", "tls" to "TLS", "none" to "None"),
                        fSecurity
                    ) { fSecurity = it }
                    ServerFieldDropdown(
                        "Flow",
                        listOf("" to "None", "xtls-rprx-vision" to "xtls-rprx-vision"),
                        fFlow
                    ) { fFlow = it }
                    if (fSecurity != "none") {
                        ServerTextField("SNI", fSni, { fSni = it }, "www.example.com")
                        ServerTextField("Fingerprint", fFingerprint, { fFingerprint = it }, "chrome")
                    }
                    if (fSecurity == "reality") {
                        ServerTextField("Reality public key (pbk)", fPublicKey, { fPublicKey = it })
                        ServerTextField("Reality short ID (sid)", fShortId, { fShortId = it })
                    }
                    if (fNetwork == "ws") {
                        ServerTextField("WebSocket path", fPath, { fPath = it }, "/")
                        ServerTextField("WebSocket Host header", fHostHeader, { fHostHeader = it })
                    }
                    if (fNetwork == "grpc") {
                        ServerTextField("gRPC service name", fServiceName, { fServiceName = it })
                    }
                    if (fSecurity == "tls") {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Allow insecure certificates", fontSize = 14.sp)
                                Text(
                                    "Only for self-signed servers you trust",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = fAllowInsecure,
                                onCheckedChange = { fAllowInsecure = it }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                } else {
                    OutlinedTextField(
                        value = url, onValueChange = { url = it; error = "" },
                        label = { Text("Proxy URL") },
                        placeholder = { Text("vless://… / vmess://… / trojan://… / ss://…") },
                        modifier = Modifier.fillMaxWidth(), minLines = 3
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            clipboard.getText()?.text?.takeIf { it.isNotBlank() }?.let {
                                url = it.trim()
                                error = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Import from clipboard")
                    }
                }
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(enabled = !saving, onClick = { submit() }) {
                        Text(if (saving) "Saving…" else if (initial == null) "Add" else "Save")
                    }
                }
            }
        }
    }
}
