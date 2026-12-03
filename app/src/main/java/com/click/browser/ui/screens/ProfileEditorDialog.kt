package com.click.browser.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.click.browser.engine.ModeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Editor for the LOCAL user profile (1.9.3): a display name and a photo
 * shown as the homepage profile icon in all four modes. There is no
 * account behind it — the values are saved only in Click's settings on
 * this device and nothing is uploaded anywhere.
 */
@Composable
fun ProfileEditorDialog(
    theme: ModeTheme,
    initialName: String,
    initialPhotoUri: String?,
    onDismiss: () -> Unit,
    onSave: (name: String, photoUri: String?) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialName) }
    var photoUri by remember { mutableStateOf(initialPhotoUri) }

    // Same persistable-URI pattern as the home-screen wallpaper picker:
    // OpenDocument + a persistable read grant, so the photo survives
    // app restarts without copying the file.
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            // Only keep the URI when the persistable grant actually
            // succeeded: saving it after a failed grant would persist
            // a photo that can no longer be read after a restart, and
            // the avatar would silently vanish (Kilo warning on
            // PR #282, verified here).
            val granted = try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                true
            } catch (_: Exception) {
                false
            }
            if (granted) {
                photoUri = uri.toString()
            }
        }
    }

    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(photoUri) {
        photoBitmap = withContext(Dispatchers.IO) {
            photoUri?.let { decodeProfileAvatarBitmap(context, it) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.surface,
        title = {
            Text("Your profile", color = theme.onSurface, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(theme.primary.copy(alpha = 0.5f), theme.secondary.copy(alpha = 0.5f))
                            )
                        )
                        .border(1.5.dp, theme.primary.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    val photo = photoBitmap
                    val initial = name.trim().firstOrNull()?.uppercaseChar()
                    when {
                        photo != null -> Image(
                            bitmap = photo.asImageBitmap(),
                            contentDescription = "Profile photo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        initial != null -> Text(
                            initial.toString(),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 30.sp
                        )
                        else -> Icon(
                            Icons.Default.Person,
                            contentDescription = "Profile",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { photoPicker.launch(arrayOf("image/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (photoUri == null) "Choose photo" else "Change photo")
                }
                if (photoUri != null) {
                    TextButton(onClick = { photoUri = null }) {
                        Text("Remove photo")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Saved only on this device. Click has no account — your name and photo are never uploaded.",
                    color = theme.onSurface.copy(alpha = 0.6f),
                    fontSize = 12.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim(), photoUri) }) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
