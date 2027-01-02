package com.salik.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.data.local.ZariaEndpointPreferences
import com.salik.agent.data.local.ZariaEndpointSummary
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.remote.ZariaCloudWebhookClient
import com.salik.agent.data.remote.ZariaUrlValidator
import com.salik.agent.ui.components.GlassCard
import kotlinx.coroutines.launch

/**
 * Settings card configuring Zaria's HTTPS cloud storage & HMAC-signed webhook endpoints
 * powered by OkHttp and encrypted DataStore storage.
 */
@Composable
fun ZariaCloudWebhookCard(
    preferences: ZariaEndpointPreferences,
    client: ZariaCloudWebhookClient,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val summary by preferences.summaryFlow.collectAsStateWithLifecycle(ZariaEndpointSummary())

    var cloudUrl by remember { mutableStateOf("") }
    var webhookUrl by remember { mutableStateOf("") }
    var apiToken by remember { mutableStateOf("") }
    var webhookSecret by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var showSecret by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var hydrated by remember { mutableStateOf(false) }

    LaunchedEffect(summary.cloudBaseUrl, summary.webhookUrl) {
        if (!hydrated && (summary.cloudBaseUrl.isNotEmpty() || summary.webhookUrl.isNotEmpty())) {
            cloudUrl = summary.cloudBaseUrl
            webhookUrl = summary.webhookUrl
            hydrated = true
        }
    }

    GlassCard(
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("zaria_cloud_webhook_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudSync,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (language) {
                            AppLanguage.URDU -> "Zaria کلاؤڈ اور ویب ہک (OkHttp)"
                            AppLanguage.HINDI -> "Zaria क्लाउड और वेबहुक (OkHttp)"
                            AppLanguage.ENGLISH -> "Zaria Cloud & Webhooks (OkHttp)"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "HTTPS only · Bearer: ${if (summary.hasApiToken) "Saved" else "Unset"} · HMAC: ${if (summary.hasWebhookSecret) "Saved" else "Unset"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = cloudUrl,
                onValueChange = { cloudUrl = it },
                singleLine = true,
                label = { Text("Cloud Storage Base URL (https://...)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("zaria_cloud_url_input")
            )

            OutlinedTextField(
                value = webhookUrl,
                onValueChange = { webhookUrl = it },
                singleLine = true,
                label = { Text("Task Webhook URL (https://...)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("zaria_webhook_url_input")
            )

            OutlinedTextField(
                value = apiToken,
                onValueChange = { apiToken = it },
                singleLine = true,
                label = {
                    Text(if (summary.hasApiToken) "API Bearer Token (saved, enter to replace)" else "API Bearer Token")
                },
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showToken = !showToken }) {
                        Icon(
                            imageVector = if (showToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showToken) "Hide token" else "Show token"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("zaria_api_token_input")
            )

            OutlinedTextField(
                value = webhookSecret,
                onValueChange = { webhookSecret = it },
                singleLine = true,
                label = {
                    Text(if (summary.hasWebhookSecret) "HMAC Secret (saved, enter to replace)" else "HMAC Webhook Secret")
                },
                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showSecret = !showSecret }) {
                        Icon(
                            imageVector = if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showSecret) "Hide secret" else "Show secret"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("zaria_webhook_secret_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = !busy,
                    onClick = {
                        val cUrl = cloudUrl.trim()
                        val wUrl = webhookUrl.trim()
                        if (cUrl.isNotEmpty() && ZariaUrlValidator.validateHttpsEndpoint(cUrl).isFailure) {
                            statusIsError = true
                            statusMessage = ZariaUrlValidator.validateHttpsEndpoint(cUrl).exceptionOrNull()?.message
                            return@Button
                        }
                        if (wUrl.isNotEmpty() && ZariaUrlValidator.validateHttpsEndpoint(wUrl).isFailure) {
                            statusIsError = true
                            statusMessage = ZariaUrlValidator.validateHttpsEndpoint(wUrl).exceptionOrNull()?.message
                            return@Button
                        }
                        scope.launch {
                            preferences.saveEndpoints(cUrl, wUrl)
                            preferences.saveSecrets(
                                apiToken = apiToken.takeIf { it.isNotBlank() },
                                webhookSecret = webhookSecret.takeIf { it.isNotBlank() }
                            )
                            apiToken = ""
                            webhookSecret = ""
                            statusIsError = false
                            statusMessage = "Endpoints saved. Secrets encrypted in DataStore."
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("zaria_save_endpoints_button")
                ) {
                    Text("Save", maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        statusMessage = null
                        scope.launch {
                            val saved = preferences.loadConfig()
                            val activeConfig = saved.copy(
                                cloudBaseUrl = cloudUrl.trim().ifEmpty { saved.cloudBaseUrl },
                                webhookUrl = webhookUrl.trim().ifEmpty { saved.webhookUrl },
                                apiToken = apiToken.trim().ifEmpty { saved.apiToken },
                                webhookSecret = webhookSecret.trim().ifEmpty { saved.webhookSecret }
                            )
                            val result = client.triggerTaskWebhook(
                                config = activeConfig,
                                eventType = "zaria.ping",
                                taskId = "ping-check",
                                summary = "Connectivity test from Salik Agent"
                            )
                            busy = false
                            statusIsError = !result.ok
                            statusMessage = if (result.ok) {
                                "Webhook verified (${result.message})"
                            } else {
                                result.message
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("zaria_test_webhook_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Send,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(" Test", maxLines = 1, softWrap = false)
                }
            }

            statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (statusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("zaria_cloud_status_text")
                )
            }
        }
    }
}
