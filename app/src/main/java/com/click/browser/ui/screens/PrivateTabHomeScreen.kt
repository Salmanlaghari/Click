package com.click.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.click.browser.engine.ModeTheme

enum class HomeSurface {
    NORMAL_HOME,
    PRIVATE_HOME,
    WEB_PAGE
}

fun homeSurfaceFor(url: String, isIncognito: Boolean): HomeSurface {
    return if (url.isBlank() || url.equals("about:blank", ignoreCase = true)) {
        if (isIncognito) HomeSurface.PRIVATE_HOME else HomeSurface.NORMAL_HOME
    } else {
        HomeSurface.WEB_PAGE
    }
}

@Composable
fun PrivateTabHomeScreen(
    theme: ModeTheme,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var input by remember { mutableStateOf("") }
    // First navigation can pay the cold engine/session start on the main
    // thread; show a loading state for one frame BEFORE navigating so
    // the tap never looks like a hang (Prince, 17 Dec 2026).
    var opening by remember { mutableStateOf(false) }
    var pendingInput by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingInput) {
        val destination = pendingInput ?: return@LaunchedEffect
        try {
            withFrameNanos { }
            onNavigate(destination)
            input = ""
        } finally {
            // Kilo warning: a throwing onNavigate must not leave the
            // loading state stuck on forever.
            pendingInput = null
            opening = false
        }
    }

    fun submit() {
        val trimmed = input.trim()
        if (trimmed.isNotEmpty() && !opening) {
            opening = true
            pendingInput = trimmed
        }
    }

    val privateBackground = Color(0xFF111827)
    val privateSurface = Color(0xFF1F2937)
    val privateOnSurface = Color(0xFFF9FAFB)
    val privateMuted = Color(0xFFD1D5DB)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(privateBackground)
            .semantics { contentDescription = "Private tab home" }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .semantics { contentDescription = "Private browsing lock" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Private tab lock",
                    tint = privateOnSurface,
                    modifier = Modifier.size(48.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Private tab",
                color = privateOnSurface,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "History is not recorded in this tab.",
                color = privateOnSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Pages you open here won't appear in history or recent tabs. Bookmarks and downloads you save will still be kept.",
                color = privateMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(32.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    enabled = !opening,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "Search or type a web address" },
                    placeholder = {
                        Text(
                            text = "Search or type a web address",
                            color = privateMuted
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = privateMuted
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { submit() }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = theme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                        focusedTextColor = privateOnSurface,
                        unfocusedTextColor = privateOnSurface,
                        focusedPlaceholderColor = privateMuted,
                        unfocusedPlaceholderColor = privateMuted,
                        cursorColor = theme.primary,
                        focusedContainerColor = privateSurface,
                        unfocusedContainerColor = privateSurface
                    )
                )

                Spacer(modifier = Modifier.width(12.dp))

                Button(
                    onClick = { submit() },
                    enabled = !opening,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.primary,
                        contentColor = Color(0xFF111827)
                    ),
                    modifier = Modifier
                        .semantics { contentDescription = "Open" }
                ) {
                    if (opening) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color(0xFF111827),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Opening…")
                    } else {
                        Text(text = "Open")
                    }
                }
            }
        }
    }
}
