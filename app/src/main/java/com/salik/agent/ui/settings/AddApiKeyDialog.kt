package com.salik.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AddApiKeyDialog(
    onDismiss: () -> Unit,
    onSave: (label: String, apiKey: String) -> Unit
) {
    val strings = LocalSalikStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var label by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }
    val detectedKey = remember(context) {
        runCatching {
            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            val raw = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
            com.salik.agent.data.remote.ModelFilter.detectApiKeyInText(raw)
        }.getOrNull()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = strings.addKeyDialogTitle,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (detectedKey != null && apiKey.isBlank()) {
                    TextButton(
                        onClick = {
                            apiKey = detectedKey.apiKey
                            if (label.isBlank()) label = detectedKey.displayName
                            showError = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dialog_paste_clipboard_key_button")
                    ) {
                        Text("Detected ${detectedKey.displayName} API key in clipboard — Paste")
                    }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(40) },
                    label = { Text(strings.addKeyLabelField) },
                    placeholder = { Text(strings.addKeyLabelPlaceholder) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_key_label_input")
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            if (showError && it.trim().length >= 10) showError = false
                        },
                        label = { Text(strings.addKeyValueField) },
                        placeholder = { Text(strings.addKeyValuePlaceholder) },
                        singleLine = true,
                        isError = showError,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        visualTransformation = if (showSecret) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(
                                onClick = { showSecret = !showSecret },
                                modifier = Modifier.testTag("toggle_secret_visibility")
                            ) {
                                Icon(
                                    imageVector = if (showSecret) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = if (showSecret) {
                                        strings.addKeyHideSecretDesc
                                    } else {
                                        strings.addKeyShowSecretDesc
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        supportingText = if (showError) {
                            { Text(strings.addKeyErrorTooShort) }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_key_secret_input")
                    )
                }

                Text(
                    text = strings.addKeySecurityNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = apiKey.trim()
                    if (trimmed.length < 10) {
                        showError = true
                    } else {
                        onSave(label.trim(), trimmed)
                        onDismiss()
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_add_key_button")
            ) {
                Text(strings.actionSave)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_add_key_button")
            ) {
                Text(strings.actionCancel)
            }
        }
    )
}
