package com.salik.agent.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.data.local.ConfiguredService
import com.salik.agent.data.local.ServicesState
import com.salik.agent.data.remote.ServiceProviderClient
import com.salik.agent.data.remote.ServiceProviderSpec
import com.salik.agent.data.remote.ServiceProtocol
import com.salik.agent.data.remote.ServicesCatalog
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.FreeGreen
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.PastelSkyBg
import com.salik.agent.ui.theme.PastelSkyInk
import kotlinx.coroutines.launch

/**
 * Aurora Pro Services / Provider & API Key Manager.
 * Matches the collapsible multi-provider card UX with:
 * - "Add Service" modal sheet listing all 18 providers with monochrome vector icons
 * - Drag/priority up-down ordering arrows wired directly into LlmFailoverRouter
 * - Green (Verified) / Gray (Missing key) status dot
 * - Encrypted API key input + clickable official portal URL
 * - Live "Test & Save" ping + dynamic /models discovery
 * - "Remove" button and "Use as fallback" toggle
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServicesManagerScreen(
    onBack: () -> Unit,
    onOpenModels: () -> Unit = {}
) {
    val context = LocalContext.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val glass = LocalGlassTokens.current
    val scope = rememberCoroutineScope()
    val client = remember { ServiceProviderClient() }

    val servicesState by appGraph.servicesStore.stateFlow.collectAsStateWithLifecycle(ServicesState())
    val expandedIds = remember { mutableStateMapOf<String, Boolean>() }
    val testingIds = remember { mutableStateMapOf<String, Boolean>() }
    val feedbackMap = remember { mutableStateMapOf<String, Pair<Boolean, String>>() }
    var showAddSheet by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(top = 12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.size(48.dp).testTag("services_back_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Services & Models",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${servicesState.services.count { it.isVerified }} verified · ${ServicesCatalog.allProviders.size} providers",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onOpenModels,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("services_open_offline_button")
                ) {
                    Text("Offline", maxLines = 1, softWrap = false)
                }
            }

            val clipboardDetected = remember(context) {
                runCatching {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    val raw = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                    com.salik.agent.data.remote.ModelFilter.detectApiKeyInText(raw)
                }.getOrNull()
            }
            var clipboardDismissed by remember { mutableStateOf(false) }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (clipboardDetected != null && !clipboardDismissed) {
                    item {
                        Surface(
                            onClick = {
                                val spec = ServicesCatalog.findById(clipboardDetected.providerId) ?: return@Surface
                                testingIds[spec.id] = true
                                clipboardDismissed = true
                                scope.launch {
                                    appGraph.servicesStore.addService(spec.id)
                                    expandedIds[spec.id] = true
                                    val result = client.testAndFetchModels(spec, spec.defaultBaseUrl, clipboardDetected.apiKey)
                                    appGraph.servicesStore.saveVerifiedService(
                                        providerId = spec.id,
                                        plainApiKey = clipboardDetected.apiKey,
                                        baseUrl = spec.defaultBaseUrl,
                                        selectedModelId = result.models.firstOrNull() ?: spec.defaultModelId,
                                        availableModels = result.models,
                                        verified = result.ok,
                                        error = if (result.ok) "" else result.message
                                    )
                                    feedbackMap[spec.id] = result.ok to result.message
                                    testingIds[spec.id] = false
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("services_clipboard_key_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Detected ${clipboardDetected.displayName} API key in clipboard — Paste & Verify",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (servicesState.services.isEmpty()) {
                    item {
                        GlassCard(cornerRadius = 24.dp, contentPadding = PaddingValues(20.dp)) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No AI services added yet",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Add Gemini, DeepSeek, GroqCloud, OpenRouter, or Local Offline models to enable automatic failover routing.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                itemsIndexed(servicesState.services, key = { _, item -> item.providerId }) { index, entry ->
                    val spec = ServicesCatalog.findById(entry.providerId) ?: return@itemsIndexed
                    val isExpanded = expandedIds[entry.providerId] ?: (index == 0)
                    val isTesting = testingIds[entry.providerId] == true
                    val feedback = feedbackMap[entry.providerId]

                    CollapsibleServiceCard(
                        spec = spec,
                        entry = entry,
                        isExpanded = isExpanded,
                        isFirst = index == 0,
                        isLast = index == servicesState.services.lastIndex,
                        isTesting = isTesting,
                        feedback = feedback,
                        onToggleExpand = { expandedIds[entry.providerId] = !isExpanded },
                        onMoveUp = {
                            scope.launch { appGraph.servicesStore.moveService(entry.providerId, -1) }
                        },
                        onMoveDown = {
                            scope.launch { appGraph.servicesStore.moveService(entry.providerId, 1) }
                        },
                        onOpenPortal = { url ->
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        onTestAndSave = { keyInput, baseUrlInput, modelInput ->
                            testingIds[entry.providerId] = true
                            feedbackMap.remove(entry.providerId)
                            scope.launch {
                                val effectiveKey = keyInput.ifBlank {
                                    appGraph.servicesStore.getDecryptedApiKey(entry.providerId).orEmpty()
                                }
                                val result = client.testAndFetchModels(
                                    spec = spec,
                                    baseUrl = baseUrlInput.ifBlank { spec.defaultBaseUrl },
                                    apiKey = effectiveKey
                                )
                                val chosenModel = when {
                                    modelInput.isNotBlank() -> modelInput.trim()
                                    result.models.isNotEmpty() -> result.models.first()
                                    else -> spec.defaultModelId
                                }
                                appGraph.servicesStore.saveVerifiedService(
                                    providerId = entry.providerId,
                                    plainApiKey = if (keyInput.isNotBlank()) keyInput else null,
                                    baseUrl = baseUrlInput,
                                    selectedModelId = chosenModel,
                                    availableModels = result.models,
                                    verified = result.ok,
                                    error = if (result.ok) "" else result.message
                                )
                                if (result.ok && spec.protocol == ServiceProtocol.GEMINI_NATIVE && chosenModel.isNotBlank()) {
                                    appGraph.settingsRepository.setTextModel(chosenModel)
                                }
                                feedbackMap[entry.providerId] = result.ok to result.message
                                testingIds[entry.providerId] = false
                            }
                        },
                        onRemove = {
                            scope.launch {
                                appGraph.servicesStore.removeService(entry.providerId)
                                expandedIds.remove(entry.providerId)
                                feedbackMap.remove(entry.providerId)
                            }
                        }
                    )
                }

                // Centered "Add Service" pill button matching reference screenshot
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        OutlinedButton(
                            onClick = { showAddSheet = true },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .heightIn(min = 50.dp)
                                .testTag("services_add_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Add Service",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                }

                // Free Tier / Fallback Router card matching reference screenshot
                item {
                    GlassCard(cornerRadius = 24.dp, contentPadding = PaddingValues(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Failover Routing · 100% Free",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = AuroraLavender
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Use as fallback",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Automatically try verified services in priority order when a key hits rate limits or errors.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = servicesState.useAsFallback,
                                    onCheckedChange = { enabled ->
                                        scope.launch { appGraph.servicesStore.setUseAsFallback(enabled) }
                                    },
                                    modifier = Modifier.testTag("services_fallback_switch")
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val addedIds = servicesState.services.map { it.providerId }.toSet()
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            sheetState = sheetState,
            containerColor = if (glass.isDark) Color(0xFF141B2D) else Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Add AI Service",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Choose any cloud provider or run offline models directly on your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(ServicesCatalog.allProviders, key = { it.id }) { spec ->
                        val alreadyAdded = spec.id in addedIds
                        Surface(
                            onClick = {
                                scope.launch {
                                    appGraph.servicesStore.addService(spec.id)
                                    expandedIds[spec.id] = true
                                    showAddSheet = false
                                }
                            },
                            enabled = !alreadyAdded,
                            shape = RoundedCornerShape(16.dp),
                            color = if (glass.isDark) Color(0xFF1D2740) else Color(0xFFF6F8FC),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .testTag("add_provider_${spec.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(if (glass.isDark) Color(0xFF283454) else PastelSkyBg, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ServicesCatalog.iconFor(spec.iconKey),
                                        contentDescription = null,
                                        tint = if (glass.isDark) Color.White else PastelSkyInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = spec.displayName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = spec.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (alreadyAdded) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = "Added",
                                        tint = FreeGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsibleServiceCard(
    spec: ServiceProviderSpec,
    entry: ConfiguredService,
    isExpanded: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    isTesting: Boolean,
    feedback: Pair<Boolean, String>?,
    onToggleExpand: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onOpenPortal: (String) -> Unit,
    onTestAndSave: (key: String, baseUrl: String, modelId: String) -> Unit,
    onRemove: () -> Unit
) {
    val glass = LocalGlassTokens.current
    var keyDraft by remember(entry.providerId) { mutableStateOf("") }
    var baseUrlDraft by remember(entry.providerId, entry.customBaseUrl) {
        mutableStateOf(entry.effectiveBaseUrl())
    }
    var modelDraft by remember(entry.providerId, entry.selectedModelId) {
        mutableStateOf(entry.effectiveModelId())
    }
    var showKey by remember { mutableStateOf(false) }

    val statusDotColor = if (entry.isVerified) FreeGreen else Color(0xFF94A3B8)

    GlassCard(cornerRadius = 22.dp, contentPadding = PaddingValues(0.dp)) {
        // Header row matching screenshot: drag icon + green/gray dot + Provider name + expand chevron
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.DragIndicator,
                contentDescription = "Priority order",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .background(statusDotColor, CircleShape)
            )
            Icon(
                imageVector = ServicesCatalog.iconFor(spec.iconKey),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = spec.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (entry.isVerified) "Verified · ${entry.effectiveModelId()}" else if (spec.requiresApiKey) "Missing key" else "Ready offline",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.isVerified) FreeGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!isFirst) {
                IconButton(onClick = onMoveUp) {
                    Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                }
            }
            if (!isLast) {
                IconButton(onClick = onMoveDown) {
                    Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                }
            }
            Icon(
                imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (isExpanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                if (spec.editableBaseUrl) {
                    OutlinedTextField(
                        value = baseUrlDraft,
                        onValueChange = { baseUrlDraft = it },
                        label = { Text("HTTPS Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (spec.requiresApiKey) {
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        label = {
                            Text(if (entry.hasKey) "API Key (encrypted · enter to replace)" else "API Key")
                        },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    imageVector = if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle key visibility"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("service_key_input_${spec.id}")
                    )
                }

                if (spec.keyPortalUrl.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Sign in and copy your API key from",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = spec.keyPortalDisplay,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = AuroraLavender,
                                textDecoration = TextDecoration.Underline
                            ),
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clickable { onOpenPortal(spec.keyPortalUrl) }
                        )
                    }
                } else {
                    Text(
                        text = spec.keyPortalDisplay,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (spec.protocol != ServiceProtocol.LOCAL_OFFLINE) {
                    Text(
                        text = "Cloud Model",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = modelDraft,
                        onValueChange = { modelDraft = it },
                        label = { Text("Selected Model ID") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("service_model_input_${spec.id}")
                    )
                    val quickModels = remember(entry.availableModels, spec.protocol, spec.defaultModelId) {
                        when {
                            entry.availableModels.isNotEmpty() -> entry.availableModels.take(16)
                            spec.protocol == ServiceProtocol.GEMINI_NATIVE ->
                                com.salik.agent.data.remote.ModelFilter.VERIFIED_GEMINI_TEXT_MODELS
                            spec.defaultModelId.isNotBlank() -> listOf(spec.defaultModelId)
                            else -> emptyList()
                        }
                    }
                    if (quickModels.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(quickModels) { modelId ->
                                val selected = modelDraft == modelId
                                Surface(
                                    onClick = { modelDraft = modelId },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) glass.ctaFill else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("service_model_chip_${spec.id}_$modelId")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = modelId,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) glass.ctaContent else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val statusMsg = feedback ?: entry.lastError.takeIf { it.isNotBlank() }?.let { false to it }
                statusMsg?.let { (ok, msg) ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ok) FreeGreen else MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onTestAndSave(keyDraft, baseUrlDraft, modelDraft) },
                        enabled = !isTesting,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glass.ctaFill,
                            contentColor = glass.ctaContent
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("service_test_save_${spec.id}")
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = glass.ctaContent
                            )
                        } else {
                            Text("Test & Save")
                        }
                    }
                    TextButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("service_remove_${spec.id}")
                    ) {
                        Text(
                            text = "Remove",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
