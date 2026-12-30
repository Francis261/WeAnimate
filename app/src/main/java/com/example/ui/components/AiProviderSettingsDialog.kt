package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.AiDefaultProviders
import com.example.ai.AiImageGenMode
import com.example.ai.AiImageModelOption
import com.example.ai.AiModelRole
import com.example.ai.AiModelRoleRef
import com.example.ai.AiPermissionSettings
import com.example.ai.AiProviderConfig
import com.example.ai.AiProviderConnectionResult
import com.example.ai.AiProviderModelEntry
import com.example.ai.AiProviderProtocol
import com.example.ai.AiProviderRegistryState
import com.example.ai.validateProviderBaseUrl
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.util.UUID

/**
 * Full-page settings dialog for configuring AI model providers (Gemini, OpenAI, Claude,
 * Ollama Cloud, NVIDIA, Grok, plus unlimited user-added custom OpenAI/Anthropic endpoints),
 * encrypted API keys, and active/custom models.
 */
@Composable
fun AiProviderSettingsDialog(
    registry: AiProviderRegistryState,
    permissions: AiPermissionSettings = AiPermissionSettings(),
    onSetAutoApproveDestructive: (Boolean) -> Unit = {},
    selectedImageModel: AiImageModelOption,
    connectionResult: AiProviderConnectionResult?,
    isTestingConnection: Boolean,
    isFetchingModels: Boolean,
    fetchModelsMessage: String?,
    onSelectActive: (providerId: String, modelId: String) -> Unit,
    onSelectImageModel: (AiImageModelOption) -> Unit,
    onAssignRole: (AiModelRole, AiModelRoleRef?) -> Unit = { _, _ -> },
    onSetImageGenMode: (AiImageGenMode) -> Unit = {},
    onSaveProvider: (config: AiProviderConfig, newApiKey: String?) -> Unit,
    onClearApiKey: (providerId: String) -> Unit,
    onResetBuiltIn: (providerId: String) -> Unit,
    onDeleteCustomProvider: (providerId: String) -> Unit,
    onTestConnection: (config: AiProviderConfig, draftApiKey: String?, modelId: String) -> Unit,
    onFetchModels: (config: AiProviderConfig, draftApiKey: String?, onFetched: (List<AiProviderModelEntry>) -> Unit) -> Unit,
    onClearTransientStatus: () -> Unit,
    onDismiss: () -> Unit,
) {
    var editingProvider by remember { mutableStateOf<AiProviderConfig?>(null) }
    var creatingCustom by remember { mutableStateOf(false) }
    // The new-provider draft keeps one identity for the whole editor session. The editor keys
    // its field state on initial.id, so minting a fresh UUID on every recomposition would wipe
    // every keystroke as soon as anything else in the dialog changed (test, fetch, registry).
    var newProviderDraft by remember { mutableStateOf<AiProviderConfig?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f)
                .imePadding()
                .testTag("ai_provider_settings_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            val activeEditor = editingProvider
            val draftForNew = newProviderDraft
            if (activeEditor != null || (creatingCustom && draftForNew != null)) {
                fun closeEditor() {
                    editingProvider = null
                    creatingCustom = false
                    newProviderDraft = null
                    onClearTransientStatus()
                }
                BackHandler { closeEditor() }
                val isNew = creatingCustom
                val initial = activeEditor ?: draftForNew!!
                ProviderEditorPage(
                    initial = initial,
                    isNew = isNew,
                    maskedKeyHint = registry.maskedKeyHints[initial.id].orEmpty(),
                    hasSavedKey = initial.id in registry.configuredKeyIds,
                    activeProviderId = registry.activeProviderId,
                    activeModelId = registry.activeModelId,
                    connectionResult = connectionResult?.takeIf { it.providerId == initial.id },
                    isTesting = isTestingConnection,
                    isFetchingModels = isFetchingModels,
                    fetchModelsMessage = fetchModelsMessage,
                    onBack = { closeEditor() },
                    onSave = { updated, draftKey ->
                        onSaveProvider(updated, draftKey)
                        if (isNew && updated.models.isNotEmpty()) {
                            onSelectActive(updated.id, updated.models.first().id)
                        }
                        closeEditor()
                    },
                    onSelectModelActive = { modelId ->
                        onSelectActive(initial.id, modelId)
                    },
                    onClearKey = { onClearApiKey(initial.id) },
                    onResetBuiltIn = {
                        onResetBuiltIn(initial.id)
                        editingProvider = AiDefaultProviders.byId(initial.id)
                    },
                    onDeleteCustom = {
                        onDeleteCustomProvider(initial.id)
                        closeEditor()
                    },
                    onTest = { cfg, key, modelId -> onTestConnection(cfg, key, modelId) },
                    onFetch = { cfg, key, cb -> onFetchModels(cfg, key, cb) },
                )
            } else {
                ProviderListPage(
                    registry = registry,
                    permissions = permissions,
                    onSetAutoApproveDestructive = onSetAutoApproveDestructive,
                    selectedImageModel = selectedImageModel,
                    onSelectActive = onSelectActive,
                    onSelectImageModel = onSelectImageModel,
                    onAssignRole = onAssignRole,
                    onSetImageGenMode = onSetImageGenMode,
                    onConfigureProvider = { cfg ->
                        onClearTransientStatus()
                        editingProvider = cfg
                    },
                    onAddCustom = {
                        onClearTransientStatus()
                        newProviderDraft = AiProviderConfig(
                            id = "custom_${UUID.randomUUID().toString().take(8)}",
                            name = "",
                            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
                            baseUrl = "https://",
                            isBuiltIn = false,
                            requiresApiKey = true,
                            supportsVision = true,
                            models = emptyList(),
                            accentColorArgb = 0xFF8B5CF6L,
                        )
                        creatingCustom = true
                    },
                    onDismiss = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun ProviderListPage(
    registry: AiProviderRegistryState,
    permissions: AiPermissionSettings,
    onSetAutoApproveDestructive: (Boolean) -> Unit,
    selectedImageModel: AiImageModelOption,
    onSelectActive: (providerId: String, modelId: String) -> Unit,
    onSelectImageModel: (AiImageModelOption) -> Unit,
    onAssignRole: (AiModelRole, AiModelRoleRef?) -> Unit,
    onSetImageGenMode: (AiImageGenMode) -> Unit,
    onConfigureProvider: (AiProviderConfig) -> Unit,
    onAddCustom: () -> Unit,
    onDismiss: () -> Unit,
) {
    val activeProvider = registry.activeProvider
    val activeModel = registry.activeModel
    val activeReady = registry.isReady(activeProvider)
    var pickingRole by remember { mutableStateOf<AiModelRole?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurfaceHigh)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BrandPink.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = BrandPink, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI Providers & Models",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${registry.providers.size} providers · configure endpoints, keys & models",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.testTag("ai_provider_settings_close")) {
                Icon(Icons.Rounded.Close, contentDescription = "Close settings", tint = TextSecondary)
            }
        }

        HorizontalDivider(color = StudioOutline)

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Active Provider Banner
            item(key = "active_banner") {
                val accent = Color(activeProvider.accentColorArgb)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (activeReady) StudioSuccess else Color(0xFFFFD166)),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "ACTIVE CHAT MODEL",
                                color = accent,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = MonoFontFamily,
                            )
                            Text(
                                text = "${activeProvider.name} · ${activeModel.displayName}",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (!activeProvider.requiresApiKey) {
                                    "Built-in Firebase AI · No API key needed"
                                } else if (activeReady) {
                                    "${activeModel.id} · Key saved on device"
                                } else {
                                    "Tap Configure to enter your ${activeProvider.name} API key"
                                },
                                color = TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            onClick = { onConfigureProvider(activeProvider) },
                            shape = RoundedCornerShape(10.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioOutline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text("Configure", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Permissions: what the AI is allowed to do without asking.
            item(key = "section_permissions") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(
                        1.dp,
                        if (permissions.autoApproveDestructiveActions) Color(0xFFFFD166).copy(alpha = 0.55f) else StudioOutline,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (permissions.autoApproveDestructiveActions) Color(0xFFFFD166) else TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "PERMISSIONS",
                                color = TextSecondary,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Grant the AI full permission",
                                    color = TextPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = permissions.summary,
                                    color = TextSecondary,
                                    fontSize = 10.5.sp,
                                )
                            }
                            Switch(
                                checked = permissions.autoApproveDestructiveActions,
                                onCheckedChange = { onSetAutoApproveDestructive(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF1A1404),
                                    checkedTrackColor = Color(0xFFFFD166),
                                ),
                                modifier = Modifier.testTag("ai_permission_auto_approve_switch"),
                            )
                        }
                        if (permissions.autoApproveDestructiveActions) {
                            Text(
                                text = "Destructive actions (delete / clear existing artwork, erase regions, merge layers) run without an approval prompt.",
                                color = Color(0xFFFFD166).copy(alpha = 0.9f),
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
            }

            item(key = "section_roles") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "MODEL ROLES & SMART FALLBACK",
                            color = BrandPink,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (registry.imageGenMode == AiImageGenMode.AUTO) "Photo Gen On" else "Fallback: Vision + Draw",
                            color = if (registry.imageGenMode == AiImageGenMode.AUTO) StudioSuccess else OnionPrevBlue,
                            fontFamily = MonoFontFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    AiModelRole.entries.forEach { role ->
                        val isImageRole = role == AiModelRole.IMAGE_GEN
                        val resolved = registry.resolveForRole(role)
                        val isExplicit = role in registry.roleAssignments
                        val valueLabel = when {
                            isImageRole && registry.imageGenMode == AiImageGenMode.DISABLED -> "Off → Falls back to Vision + Draw"
                            isImageRole -> selectedImageModel.shortName + " (Built-in)"
                            else -> buildString {
                                append("${resolved.provider.name} · ${resolved.model.shortDisplayLabel}")
                                if (role == AiModelRole.VISION && resolved.isFallback) append(" (auto)")
                                else if (!isExplicit) append(" (active)")
                            }
                        }
                        Surface(
                            onClick = { pickingRole = role },
                            shape = RoundedCornerShape(12.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioOutline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("ai_role_row_${role.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = when (role) {
                                        AiModelRole.REASONING -> Icons.Rounded.AutoAwesome
                                        AiModelRole.DRAWING -> Icons.Rounded.Tune
                                        AiModelRole.VISION -> Icons.Rounded.Visibility
                                        AiModelRole.IMAGE_GEN -> Icons.Rounded.CloudDone
                                    },
                                    contentDescription = null,
                                    tint = if (role == AiModelRole.IMAGE_GEN) BrandPink else OnionPrevBlue,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(role.title, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = valueLabel,
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text("Change", color = OnionPrevBlue, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            item(key = "section_providers") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "MODEL PROVIDERS",
                        color = OnionPrevBlue,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${registry.providers.count { it.isBuiltIn }} built-in · ${registry.providers.count { !it.isBuiltIn }} custom",
                        color = TextSecondary,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                    )
                }
            }

            items(registry.providers, key = { it.id }) { provider ->
                ProviderListCard(
                    provider = provider,
                    isActive = provider.id == registry.activeProviderId,
                    activeModelId = if (provider.id == registry.activeProviderId) registry.activeModelId else null,
                    hasKey = provider.id in registry.configuredKeyIds,
                    onSelectProvider = {
                        val firstModel = provider.models.firstOrNull()?.id
                        if (firstModel != null) onSelectActive(provider.id, firstModel)
                        else onConfigureProvider(provider)
                    },
                    onSelectModel = { mId -> onSelectActive(provider.id, mId) },
                    onConfigure = { onConfigureProvider(provider) },
                )
            }

            item(key = "add_custom_btn") {
                OutlinedButton(
                    onClick = onAddCustom,
                    border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("ai_add_custom_provider_btn"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = BrandPink, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Add Custom Provider (OpenRouter, DeepSeek, Groq…)",
                        color = BrandPink,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                    )
                }
            }

            item(key = "section_images") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    HorizontalDivider(color = StudioOutline)
                    Text(
                        text = "IMAGE & ANIMATION CLIP ENGINE (BUILT-IN)",
                        color = BrandPink,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    AiImageModelOption.entries.forEach { option ->
                        val chosen = option == selectedImageModel
                        Surface(
                            onClick = { onSelectImageModel(option) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (chosen) OnionPrevBlue.copy(alpha = 0.14f) else StudioSurfaceHigh,
                            border = BorderStroke(if (chosen) 1.5.dp else 1.dp, if (chosen) OnionPrevBlue else StudioOutline),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(option.displayName, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text(option.description, color = TextSecondary, fontSize = 10.5.sp, lineHeight = 14.sp)
                                }
                                if (chosen) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = OnionPrevBlue, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }

            item(key = "security_note") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(11.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(15.dp))
                        Text(
                            text = "API keys are encrypted with Android Keystore on this device, excluded from backups, and never logged. Built-in Gemini uses Firebase AI Logic and needs no key.",
                            color = TextSecondary,
                            fontSize = 10.5.sp,
                            lineHeight = 14.5.sp,
                        )
                    }
                }
            }
        }
    }

    pickingRole?.let { role ->
        AiModelRolePickerDialog(
            role = role,
            registry = registry,
            selectedImageModel = selectedImageModel,
            onSelectImageModel = onSelectImageModel,
            onSetImageGenMode = onSetImageGenMode,
            onAssignRole = { ref -> onAssignRole(role, ref) },
            onDismiss = { pickingRole = null },
        )
    }
}

@Composable
private fun ProviderListCard(
    provider: AiProviderConfig,
    isActive: Boolean,
    activeModelId: String?,
    hasKey: Boolean,
    onSelectProvider: () -> Unit,
    onSelectModel: (String) -> Unit,
    onConfigure: () -> Unit,
) {
    val accent = Color(provider.accentColorArgb)
    val statusText = when {
        !provider.requiresApiKey -> "Keyless"
        hasKey -> "Key Saved"
        else -> "No Key"
    }
    val statusColor = when {
        !provider.requiresApiKey || hasKey -> StudioSuccess
        else -> Color(0xFFFFD166)
    }

    Surface(
        onClick = onSelectProvider,
        shape = RoundedCornerShape(15.dp),
        color = if (isActive) accent.copy(alpha = 0.11f) else StudioSurfaceHigh,
        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) accent else StudioOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_provider_card_${provider.id}"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = provider.name.take(2).uppercase(),
                        color = accent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.5.sp,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = provider.name,
                            color = TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(shape = RoundedCornerShape(5.dp), color = statusColor.copy(alpha = 0.16f)) {
                            Text(
                                text = statusText,
                                color = statusColor,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = MonoFontFamily,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                        if (!provider.isBuiltIn) {
                            Surface(shape = RoundedCornerShape(5.dp), color = StudioSurfaceHighest) {
                                Text(
                                    text = "Custom",
                                    color = TextSecondary,
                                    fontSize = 8.5.sp,
                                    fontFamily = MonoFontFamily,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "${provider.hostLabel} · ${provider.models.size} ${if (provider.models.size == 1) "model" else "models"}",
                        color = TextSecondary,
                        fontSize = 10.5.sp,
                        fontFamily = MonoFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (provider.protocol == AiProviderProtocol.FIREBASE_GEMINI) {
                            "Native Artist Tools · Vision · Image Gen"
                        } else {
                            "Native Artist Tools · No Direct Image Gen"
                        },
                        color = accent.copy(alpha = 0.85f),
                        fontSize = 9.5.sp,
                        fontFamily = MonoFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onConfigure,
                    modifier = Modifier.testTag("ai_provider_configure_${provider.id}"),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Configure ${provider.name}", tint = TextSecondary)
                }
            }

            if (provider.models.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    provider.models.take(3).forEach { m ->
                        val picked = isActive && activeModelId == m.id
                        Surface(
                            onClick = { onSelectModel(m.id) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (picked) accent.copy(alpha = 0.24f) else StudioSurfaceHighest,
                            border = BorderStroke(1.dp, if (picked) accent else StudioOutline.copy(alpha = 0.65f)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                                Text(
                                    text = m.displayName,
                                    color = if (picked) TextPrimary else TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderEditorPage(
    initial: AiProviderConfig,
    isNew: Boolean,
    maskedKeyHint: String,
    hasSavedKey: Boolean,
    activeProviderId: String,
    activeModelId: String,
    connectionResult: AiProviderConnectionResult?,
    isTesting: Boolean,
    isFetchingModels: Boolean,
    fetchModelsMessage: String?,
    onBack: () -> Unit,
    onSave: (AiProviderConfig, String?) -> Unit,
    onSelectModelActive: (String) -> Unit,
    onClearKey: () -> Unit,
    onResetBuiltIn: () -> Unit,
    onDeleteCustom: () -> Unit,
    onTest: (AiProviderConfig, String?, String) -> Unit,
    onFetch: (AiProviderConfig, String?, (List<AiProviderModelEntry>) -> Unit) -> Unit,
) {
    var name by rememberSaveable(initial.id) { mutableStateOf(initial.name) }
    var protocol by remember(initial.id) { mutableStateOf(initial.protocol) }
    var baseUrl by rememberSaveable(initial.id) { mutableStateOf(initial.baseUrl) }
    var supportsVision by rememberSaveable(initial.id) { mutableStateOf(initial.supportsVision) }
    var models by remember(initial.id) { mutableStateOf(initial.models) }

    var draftApiKey by rememberSaveable(initial.id) { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

    var newModelId by rememberSaveable { mutableStateOf("") }
    var newModelName by rememberSaveable { mutableStateOf("") }
    var newModelMaxTok by rememberSaveable { mutableStateOf("16384") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val isGeminiBuiltIn = protocol == AiProviderProtocol.FIREBASE_GEMINI
    val urlValidation = if (isGeminiBuiltIn) Result.success("") else validateProviderBaseUrl(baseUrl)

    fun buildDraftConfig(): AiProviderConfig = initial.copy(
        name = name.trim().ifBlank { initial.name.ifBlank { "Custom Provider" } },
        protocol = protocol,
        baseUrl = if (isGeminiBuiltIn) "" else urlValidation.getOrDefault(baseUrl.trim()),
        supportsVision = supportsVision,
        models = models,
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // Editor Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurfaceHigh)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("ai_provider_editor_back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isNew) "Add Custom Provider" else "Configure ${initial.name}",
                    color = TextPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = protocol.subtitle,
                    color = TextSecondary,
                    fontSize = 10.5.sp,
                )
            }
            if (initial.isBuiltIn && !isNew) {
                IconButton(onClick = onResetBuiltIn) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset defaults", tint = TextSecondary)
                }
            } else if (!isNew && !initial.isBuiltIn) {
                IconButton(onClick = onDeleteCustom, modifier = Modifier.testTag("ai_delete_custom_provider_btn")) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete provider", tint = StudioError)
                }
            }
        }

        HorizontalDivider(color = StudioOutline)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (validationError != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StudioError.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StudioError.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StudioError, modifier = Modifier.size(16.dp))
                        Text(validationError.orEmpty(), color = TextPrimary, fontSize = 11.5.sp)
                    }
                }
            }

            if (!initial.isBuiltIn || isNew) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32); validationError = null },
                    label = { Text("Provider Name") },
                    placeholder = { Text("e.g. OpenRouter, DeepSeek, Groq") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ai_provider_name_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                )

                Text(
                    text = "API FORMAT",
                    color = OnionPrevBlue,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(AiProviderProtocol.OPENAI_COMPATIBLE, AiProviderProtocol.ANTHROPIC).forEach { fmt ->
                        val selected = protocol == fmt
                        Surface(
                            onClick = { protocol = fmt },
                            shape = RoundedCornerShape(11.dp),
                            color = if (selected) BrandPink.copy(alpha = 0.18f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutline),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Text(
                                    text = fmt.label,
                                    color = if (selected) Color.White else TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (!isGeminiBuiltIn) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it; validationError = null },
                    label = { Text("Base URL (HTTPS)") },
                    placeholder = { Text("https://api.openai.com/v1") },
                    singleLine = true,
                    isError = baseUrl.isNotBlank() && urlValidation.isFailure,
                    supportingText = {
                        val err = urlValidation.exceptionOrNull()?.message
                        if (baseUrl.isNotBlank() && err != null) {
                            Text(err, color = StudioError, fontSize = 10.5.sp)
                        } else {
                            Text("Must start with https:// (no trailing slash needed)", color = TextSecondary, fontSize = 10.5.sp)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("ai_provider_url_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OnionPrevBlue,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                )

                // API Key section
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Key, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(16.dp))
                                Text("API Key", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            if (hasSavedKey) {
                                Text(
                                    text = "Saved: $maskedKeyHint",
                                    color = StudioSuccess,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                )
                            }
                        }
                        OutlinedTextField(
                            value = draftApiKey,
                            onValueChange = { draftApiKey = it },
                            placeholder = {
                                Text(
                                    if (hasSavedKey) "Enter new key to replace saved key" else "Paste your API key",
                                    fontSize = 12.sp,
                                )
                            },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showKey) "Hide key" else "Show key",
                                        tint = TextSecondary,
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("ai_provider_key_input"),
                            shape = RoundedCornerShape(11.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = OnionPrevBlue,
                                unfocusedBorderColor = StudioOutline,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                            ),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = {
                                    val cfg = buildDraftConfig()
                                    val testModel = models.firstOrNull()?.id.orEmpty()
                                    onTest(cfg, draftApiKey.takeIf { it.isNotBlank() }, testModel)
                                },
                                enabled = !isTesting && urlValidation.isSuccess && (hasSavedKey || draftApiKey.isNotBlank()),
                                colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ai_provider_test_btn"),
                            ) {
                                if (isTesting) {
                                    CircularProgressIndicator(color = Color(0xFF06131C), strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = Color(0xFF06131C), modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(5.dp))
                                Text("Test", color = Color(0xFF06131C), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            if (hasSavedKey) {
                                OutlinedButton(
                                    onClick = onClearKey,
                                    border = BorderStroke(1.dp, StudioError.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Remove Key", color = StudioError, fontSize = 11.5.sp)
                                }
                            }
                        }
                        if (connectionResult != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (connectionResult.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (connectionResult.ok) StudioSuccess else StudioError,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = connectionResult.message,
                                    color = if (connectionResult.ok) StudioSuccess else StudioError,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = OnionPrevBlue.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Gemini runs through built-in Firebase AI Logic with no API key required.",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                    }
                }
            }

            // Vision toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioSurfaceHigh)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Vision / Frame Attachment", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("Allow attaching canvas frames for critique & inspection", color = TextSecondary, fontSize = 10.5.sp)
                }
                Switch(
                    checked = supportsVision,
                    onCheckedChange = { supportsVision = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = BrandPink),
                )
            }

            // Models section
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "MODELS (${models.size})",
                    color = BrandPink,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (!isGeminiBuiltIn) {
                    OutlinedButton(
                        onClick = {
                            onFetch(buildDraftConfig(), draftApiKey.takeIf { it.isNotBlank() }) { fetched ->
                                val existingIds = models.map { it.id }.toSet()
                                val merged = models + fetched.filterNot { it.id in existingIds }
                                models = merged
                            }
                        },
                        enabled = !isFetchingModels && urlValidation.isSuccess && (hasSavedKey || draftApiKey.isNotBlank()),
                        border = BorderStroke(1.dp, StudioOutline),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("ai_provider_fetch_models_btn"),
                    ) {
                        if (isFetchingModels) {
                            CircularProgressIndicator(color = TextPrimary, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("Fetch Models", color = TextPrimary, fontSize = 11.sp)
                    }
                }
            }

            if (!fetchModelsMessage.isNullOrBlank()) {
                Text(fetchModelsMessage, color = OnionPrevBlue, fontSize = 11.sp)
            }

            models.forEach { entry ->
                val isCurrentlyActive = initial.id == activeProviderId && entry.id == activeModelId
                Surface(
                    onClick = {
                        if (!isNew) onSelectModelActive(entry.id)
                    },
                    shape = RoundedCornerShape(11.dp),
                    color = if (isCurrentlyActive) BrandPink.copy(alpha = 0.14f) else StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (isCurrentlyActive) BrandPink else StudioOutline),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.displayName, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${entry.id} · ${entry.maxOutputTokens / 1024}K out${if (entry.supportsVision) " · vision" else ""}",
                                color = TextSecondary,
                                fontSize = 9.5.sp,
                                fontFamily = MonoFontFamily,
                            )
                        }
                        if (isCurrentlyActive) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Active", tint = BrandPink, modifier = Modifier.size(18.dp))
                        }
                        if (!isGeminiBuiltIn) {
                            IconButton(
                                onClick = { models = models.filterNot { it.id == entry.id } },
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove model", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Add new model row
            if (!isGeminiBuiltIn) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Add Model ID", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        OutlinedTextField(
                            value = newModelId,
                            onValueChange = { newModelId = it },
                            placeholder = { Text("e.g. gpt-4.1, meta-llama/llama-3.3-70b", fontSize = 11.5.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("ai_new_model_id_input"),
                            shape = RoundedCornerShape(10.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newModelName,
                                onValueChange = { newModelName = it.take(32) },
                                placeholder = { Text("Label (optional)", fontSize = 11.5.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1.3f),
                                shape = RoundedCornerShape(10.dp),
                            )
                            OutlinedTextField(
                                value = newModelMaxTok,
                                onValueChange = { v -> newModelMaxTok = v.filter { it.isDigit() }.take(5) },
                                label = { Text("Max tok", fontSize = 10.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f),
                                shape = RoundedCornerShape(10.dp),
                            )
                        }
                        Button(
                            onClick = {
                                val idClean = newModelId.trim()
                                if (idClean.isNotEmpty() && models.none { it.id == idClean }) {
                                    val maxTok = (newModelMaxTok.toIntOrNull() ?: 16_384).coerceIn(1024, 65_536)
                                    models = models + AiProviderModelEntry(
                                        id = idClean,
                                        displayName = newModelName.trim().ifBlank { idClean },
                                        supportsVision = supportsVision,
                                        maxOutputTokens = maxTok,
                                    )
                                    newModelId = ""
                                    newModelName = ""
                                }
                            },
                            enabled = newModelId.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceHighest),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_add_model_btn"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Add Model", color = OnionPrevBlue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Bottom Save Bar
        Surface(color = StudioSurfaceHigh, border = BorderStroke(1.dp, StudioOutline)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onBack,
                    border = BorderStroke(1.dp, StudioOutline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.9f).heightIn(min = 48.dp),
                ) {
                    Text("Cancel", color = TextPrimary)
                }
                Button(
                    onClick = {
                        if (name.trim().isEmpty() && (!initial.isBuiltIn || isNew)) {
                            validationError = "Enter a provider name."
                            return@Button
                        }
                        if (!isGeminiBuiltIn && urlValidation.isFailure) {
                            validationError = urlValidation.exceptionOrNull()?.message ?: "Enter a valid HTTPS URL."
                            return@Button
                        }
                        if (models.isEmpty()) {
                            validationError = "Add at least one model ID."
                            return@Button
                        }
                        val cfg = buildDraftConfig()
                        onSave(cfg, draftApiKey.takeIf { it.isNotBlank() })
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.4f).heightIn(min = 48.dp).testTag("ai_provider_save_btn"),
                ) {
                    Text("Save Provider", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AiModelRolePickerDialog(
    role: AiModelRole,
    registry: AiProviderRegistryState,
    selectedImageModel: AiImageModelOption,
    onSelectImageModel: (AiImageModelOption) -> Unit,
    onSetImageGenMode: (AiImageGenMode) -> Unit,
    onAssignRole: (AiModelRoleRef?) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(role.title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(role.description, color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                HorizontalDivider(color = StudioOutline)
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (role == AiModelRole.IMAGE_GEN) {
                        AiImageGenMode.entries.forEach { mode ->
                            val selected = registry.imageGenMode == mode
                            Surface(
                                onClick = {
                                    onSetImageGenMode(mode)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) BrandPink.copy(alpha = 0.16f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutline),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(mode.label, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text(mode.subtitle, color = TextSecondary, fontSize = 10.5.sp, lineHeight = 14.sp)
                                }
                            }
                        }
                        if (registry.imageGenMode == AiImageGenMode.AUTO) {
                            Spacer(Modifier.height(4.dp))
                            AiImageModelOption.entries.forEach { opt ->
                                val chosen = opt == selectedImageModel
                                Surface(
                                    onClick = {
                                        onSelectImageModel(opt)
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (chosen) OnionPrevBlue.copy(alpha = 0.16f) else StudioSurfaceHigh,
                                    border = BorderStroke(1.dp, if (chosen) OnionPrevBlue else StudioOutline),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(opt.displayName, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        if (chosen) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        val isAuto = role !in registry.roleAssignments
                        Surface(
                            onClick = {
                                onAssignRole(null)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isAuto) OnionPrevBlue.copy(alpha = 0.16f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (isAuto) OnionPrevBlue else StudioOutline),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Auto (Use Active / Best Match)", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = if (role == AiModelRole.VISION) "Auto-picks a vision model if active model is text-only" else "Uses your active chat model",
                                        color = TextSecondary,
                                        fontSize = 10.5.sp,
                                    )
                                }
                                if (isAuto) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(18.dp))
                            }
                        }
                        val currentRef = registry.roleAssignments[role]
                        registry.providers.filter { it.enabled }.forEach { prov ->
                            val ready = registry.isReady(prov)
                            prov.models
                                .filter { mod -> role != AiModelRole.VISION || (prov.supportsVision && mod.supportsVision) }
                                .forEach { mod ->
                                    val chosen = currentRef?.providerId == prov.id && currentRef.modelId == mod.id
                                    Surface(
                                        onClick = {
                                            onAssignRole(AiModelRoleRef(prov.id, mod.id))
                                            onDismiss()
                                        },
                                        enabled = ready,
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (chosen) OnionPrevBlue.copy(alpha = 0.16f) else StudioSurfaceHigh,
                                        border = BorderStroke(1.dp, if (chosen) OnionPrevBlue else StudioOutline),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    ) {
                                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${prov.name} · ${mod.displayName}",
                                                    color = if (ready) TextPrimary else TextTertiary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    text = if (ready) (if (mod.supportsVision) "Vision + Text" else "Text / Reasoning") else "Add API key first",
                                                    color = TextSecondary,
                                                    fontSize = 10.sp,
                                                )
                                            }
                                            if (chosen) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                        }
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Close", color = TextPrimary)
                }
            }
        }
    }
}
