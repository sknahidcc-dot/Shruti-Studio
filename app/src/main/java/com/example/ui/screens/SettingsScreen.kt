package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.example.data.ai.AiProvider
import com.example.data.ai.ApiKeyEntry
import com.example.data.ai.ApiKeyStatus
import com.example.data.local.CharacterProfile
import com.example.data.local.StudioDefaults
import com.example.data.local.StudioModelCatalog
import com.example.data.local.VideoSkillPreset
import com.example.domain.model.VoiceCatalog
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.EmeraldSync
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnAmber
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalAmberDim
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle
import com.example.ui.theme.WaveformTeal
import com.example.ui.theme.WaveformTealDim

@Composable
fun SettingsScreen(
    apiKeys: List<ApiKeyEntry>,
    activeKeyId: String?,
    autoFailover: Boolean,
    testingKeyId: String?,
    studioDefaults: StudioDefaults,
    skills: List<VideoSkillPreset>,
    characters: List<CharacterProfile>,
    backgroundLayers: List<com.example.data.cloud.BackgroundLayerPreset>,
    activeBgLayerId: String?,
    cloudSettings: com.example.data.cloud.CloudRenderSettings,
    hasGitHubToken: Boolean,
    cloudStatusText: String = "",
    cloudJobs: List<com.example.data.cloud.CloudJobStatus> = emptyList(),
    isCheckingCloudStatus: Boolean = false,
    isDispatchingCloudJob: Boolean = false,
    isCancellingCloudJob: Boolean = false,
    onSaveCloudSettings: ((com.example.data.cloud.CloudRenderSettings) -> com.example.data.cloud.CloudRenderSettings) -> Unit,
    onSaveGitHubToken: (String) -> Unit,
    onUploadBundleAndRender: (
        audioBytes: ByteArray?,
        audioName: String?,
        htmlContent: String,
        htmlName: String,
        onDispatched: () -> Unit,
    ) -> Unit = { _, _, _, _, _ -> },
    onCancelCloudJob: (Long) -> Unit = {},
    onAutoSetupRepo: () -> Unit = {},
    onRefreshCloudJobs: () -> Unit = {},
    onSelectBgLayer: (String?) -> Unit,
    onAddBgLayer: (name: String, primary: String, secondary: String, accent: String, description: String) -> Unit,
    onDeleteBgLayer: (String) -> Unit,
    onAddKey: (label: String, key: String, provider: AiProvider) -> Unit,
    onSelectActiveKey: (String) -> Unit,
    onToggleKeyEnabled: (String, Boolean) -> Unit,
    onTestKey: (ApiKeyEntry) -> Unit,
    onDeleteKey: (String) -> Unit,
    onToggleAutoFailover: (Boolean) -> Unit,
    onResetQuotaFlags: () -> Unit,
    onUpdateDefaultTextProvider: (AiProvider) -> Unit,
    onUpdateDefaultTextModel: (String) -> Unit,
    onUpdateDefaultTtsModel: (String) -> Unit,
    onUpdateDefaultVoice: (String) -> Unit,
    onUpdateDefaultLanguage: (String) -> Unit,
    onSelectActiveSkill: (String?) -> Unit,
    onAddSkill: (name: String, instructions: String) -> Unit,
    onDeleteSkill: (String) -> Unit,
    onSelectActiveCharacter: (String?) -> Unit,
    onAddCharacter: (name: String, description: String, voiceId: String) -> Unit,
    onDeleteCharacter: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var showAddSkillDialog by remember { mutableStateOf(false) }
    var showAddCharacterDialog by remember { mutableStateOf(false) }
    val enabledCount = apiKeys.count { it.isEnabled && it.status != ApiKeyStatus.INVALID }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "AI অ্যাকাউন্ট ও সেটিংস",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "একাধিক AI প্রোভাইডারের (Gemini, Groq, OpenRouter ও ঐচ্ছিক Claude) API Key যুক্ত করুন—একটির কোটা শেষ হলেই অটো পরেরটিতে কাজ চলবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Active Engine Summary Card
        item {
            val usingDirect = enabledCount > 0
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = if (usingDirect) WaveformTealDim else StudioSurface,
                border = BorderStroke(1.dp, if (usingDirect) WaveformTeal.copy(alpha = 0.65f) else StudioBorder),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (usingDirect) Icons.Rounded.VerifiedUser else Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = if (usingDirect) WaveformTeal else SignalAmber,
                        modifier = Modifier.size(30.dp),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (usingDirect) {
                                "ডাইরেক্ট Gemini API চালু ($enabledCount টি সক্রিয়)"
                            } else {
                                "বিল্ট-ইন Firebase ব্যাকআপ মোড"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = if (usingDirect) {
                                "কোনো পুরনো 2.5 TTS ব্যাকআপ নেই — সরাসরি আপনার অ্যাকাউন্ট দিয়ে চলছে।"
                            } else {
                                "ফোনে সরাসরি APK চালাতে নিজের ফ্রি Google AI Studio API Key যোগ করুন।"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(shape = RoundedCornerShape(6.dp), color = SignalAmberDim) {
                                Text(
                                    text = "TTS: ${studioDefaults.defaultTtsModel}",
                                    style = TimecodeTextStyle.copy(fontSize = 10.sp),
                                    color = SignalAmber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Surface(shape = RoundedCornerShape(6.dp), color = StudioSurfaceElevated) {
                                Text(
                                    text = if (usingDirect) studioDefaults.defaultTextModel else "gemini-4-hydrogen",
                                    style = TimecodeTextStyle.copy(fontSize = 10.sp),
                                    color = WaveformTeal,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Auto-failover toggle + Add Key button
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, null, tint = SignalAmber)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "অটো অ্যাকাউন্ট সুইচ (Auto-Failover)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "কোটা শেষ (429) হলে অটোমেটিক পরের Key ব্যবহার করবে",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoFailover,
                            onCheckedChange = onToggleAutoFailover,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnAmber,
                                checkedTrackColor = SignalAmber,
                            ),
                            modifier = Modifier.testTag("auto_failover_switch"),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showAddDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalAmber,
                                contentColor = OnAmber,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("add_api_key_button"),
                        ) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("নতুন API Key যোগ করুন", fontWeight = FontWeight.Bold)
                        }

                        if (apiKeys.any { it.status == ApiKeyStatus.QUOTA_EXCEEDED }) {
                            OutlinedButton(
                                onClick = onResetQuotaFlags,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Saved API keys list
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "সংরক্ষিত অ্যাকাউন্ট (${apiKeys.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Android Keystore-এ এনক্রিপ্টেড",
                    style = TimecodeTextStyle.copy(fontSize = 10.sp),
                    color = EmeraldSync,
                )
            }
        }

        if (apiKeys.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Key, null, tint = SignalAmber, modifier = Modifier.size(32.dp))
                        Text(
                            text = "এখনো কোনো API Key যোগ করা হয়নি",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "aistudio.google.com/apikey থেকে আপনার Gmail দিয়ে ফ্রি Key বানিয়ে এখানে যোগ করুন। চাইলে ২–৩টি আলাদা Gmail-এর Key একসাথে রাখতে পারবেন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(apiKeys, key = { it.id }) { entry ->
                val isActive = entry.id == activeKeyId
                val isTesting = testingKeyId == entry.id
                ApiKeyCard(
                    entry = entry,
                    isActive = isActive,
                    isTesting = isTesting,
                    onSelect = { onSelectActiveKey(entry.id) },
                    onToggleEnabled = { onToggleKeyEnabled(entry.id, it) },
                    onTest = { onTestKey(entry) },
                    onDelete = { onDeleteKey(entry.id) },
                )
            }
        }

        // Default Model, Voice & Language Settings Card
        item {
            DefaultsSettingsCard(
                defaults = studioDefaults,
                onSelectTtsModel = onUpdateDefaultTtsModel,
                onSelectTextProvider = onUpdateDefaultTextProvider,
                onSelectTextModel = onUpdateDefaultTextModel,
                onSelectVoice = onUpdateDefaultVoice,
                onSelectLanguage = onUpdateDefaultLanguage,
            )
        }

        // Reusable Video/Story Skills Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Psychology, null, tint = SignalAmber, modifier = Modifier.size(20.dp))
                    Text(
                        text = "ভিডিও ও গল্পের স্কিল (${skills.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                TextButton(
                    onClick = { showAddSkillDialog = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_skill_button"),
                ) {
                    Icon(Icons.Rounded.Add, null, tint = SignalAmber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("নতুন স্কিল", color = SignalAmber)
                }
            }
        }
        items(skills, key = { it.id }) { skill ->
            val isActive = skill.id == studioDefaults.activeSkillId
            Surface(
                onClick = { onSelectActiveSkill(if (isActive) null else skill.id) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = if (isActive) SignalAmberDim.copy(alpha = 0.55f) else StudioSurface,
                border = BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) SignalAmber else StudioBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = isActive,
                        onClick = { onSelectActiveSkill(if (isActive) null else skill.id) },
                        colors = RadioButtonDefaults.colors(selectedColor = SignalAmber),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = skill.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = skill.instructions,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { onDeleteSkill(skill.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "স্কিল মুছুন", tint = CoralPulse)
                    }
                }
            }
        }

        // Character Demo Profiles Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Person, null, tint = WaveformTeal, modifier = Modifier.size(20.dp))
                    Text(
                        text = "ক্যারেক্টার ডেমো প্রোফাইল (${characters.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                TextButton(
                    onClick = { showAddCharacterDialog = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_character_button"),
                ) {
                    Icon(Icons.Rounded.Add, null, tint = WaveformTeal, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("নতুন ক্যারেক্টার", color = WaveformTeal)
                }
            }
        }
        if (characters.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioBorder),
                ) {
                    Text(
                        text = "নিয়মিত কোনো চরিত্র বা ন্যারেটর ব্যবহার করলে এখানে সেভ করে রাখুন। চ্যাট ও ভয়েস স্টুডিওতে এক ট্যাপে ব্যবহার করতে পারবেন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(characters, key = { it.id }) { ch ->
                val isActive = ch.id == studioDefaults.activeCharacterId
                val voiceLabel = VoiceCatalog.personas.firstOrNull { it.id == ch.defaultVoiceId }?.nameBn ?: ch.defaultVoiceId
                Surface(
                    onClick = { onSelectActiveCharacter(if (isActive) null else ch.id) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isActive) WaveformTealDim.copy(alpha = 0.65f) else StudioSurface,
                    border = BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) WaveformTeal else StudioBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = isActive,
                            onClick = { onSelectActiveCharacter(if (isActive) null else ch.id) },
                            colors = RadioButtonDefaults.colors(selectedColor = WaveformTeal),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = ch.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Surface(shape = RoundedCornerShape(6.dp), color = SignalAmberDim) {
                                    Text(
                                        text = voiceLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SignalAmber,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = ch.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onDeleteCharacter(ch.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "ক্যারেক্টার মুছুন", tint = CoralPulse)
                        }
                    }
                }
            }
        }

        // Cloud Render (GitHub Actions & Webhook) Card
        item {
            CloudRenderSettingsCard(
                settings = cloudSettings,
                hasGitHubToken = hasGitHubToken,
                cloudStatusText = cloudStatusText,
                cloudJobs = cloudJobs,
                isCheckingCloudStatus = isCheckingCloudStatus,
                isDispatchingCloudJob = isDispatchingCloudJob,
                isCancellingCloudJob = isCancellingCloudJob,
                onSaveSettings = onSaveCloudSettings,
                onSaveGitHubToken = onSaveGitHubToken,
                onUploadBundleAndRender = onUploadBundleAndRender,
                onCancelCloudJob = onCancelCloudJob,
                onAutoSetupRepo = onAutoSetupRepo,
                onRefreshCloudJobs = onRefreshCloudJobs,
            )
        }

        // Reusable Background Layers & Color Palettes
        item {
            BackgroundLayersCard(
                layers = backgroundLayers,
                activeLayerId = activeBgLayerId,
                onSelectLayer = onSelectBgLayer,
                onAddLayer = onAddBgLayer,
                onDeleteLayer = onDeleteBgLayer,
            )
        }

        // Quick 3-step setup guide
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "ফ্রি API Key কোথায় পাবেন?",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = SignalAmber,
                    )
                    Text(
                        text = "• Google AI Studio (Gemini — ফ্রি): aistudio.google.com/apikey\n• GroqCloud (ফ্রি ও দ্রুত): console.groq.com/keys\n• OpenRouter (:free মডেল): openrouter.ai/keys\n• Claude (Anthropic — পেইড API): console.anthropic.com\n\nউপরে \"নতুন API Key যোগ করুন\" চেপে যেকোনো প্রোভাইডারের Key সেভ করলেই চ্যাট ও 2D অ্যানিমেশনে ব্যবহার করতে পারবেন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddApiKeyDialog(
            suggestedLabel = "অ্যাকাউন্ট ${apiKeys.size + 1}",
            onDismiss = { showAddDialog = false },
            onSave = { label, key, provider ->
                onAddKey(label, key, provider)
                showAddDialog = false
            },
        )
    }

    if (showAddSkillDialog) {
        AddSkillDialog(
            onDismiss = { showAddSkillDialog = false },
            onSave = { name, instructions ->
                onAddSkill(name, instructions)
                showAddSkillDialog = false
            },
        )
    }

    if (showAddCharacterDialog) {
        AddCharacterDialog(
            defaultVoiceId = studioDefaults.defaultVoiceId,
            onDismiss = { showAddCharacterDialog = false },
            onSave = { name, desc, voiceId ->
                onAddCharacter(name, desc, voiceId)
                showAddCharacterDialog = false
            },
        )
    }
}

@Composable
private fun ApiKeyCard(
    entry: ApiKeyEntry,
    isActive: Boolean,
    isTesting: Boolean,
    onSelect: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val statusColor = when (entry.status) {
        ApiKeyStatus.VERIFIED -> EmeraldSync
        ApiKeyStatus.READY -> WaveformTeal
        ApiKeyStatus.QUOTA_EXCEEDED -> SignalAmber
        ApiKeyStatus.INVALID -> CoralPulse
    }
    val statusIcon = when (entry.status) {
        ApiKeyStatus.VERIFIED -> Icons.Rounded.CheckCircle
        ApiKeyStatus.READY -> Icons.Rounded.Key
        ApiKeyStatus.QUOTA_EXCEEDED -> Icons.Rounded.WarningAmber
        ApiKeyStatus.INVALID -> Icons.Rounded.ErrorOutline
    }

    Surface(
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isActive) StudioSurfaceElevated else StudioSurface,
        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) WaveformTeal else StudioBorder),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = isActive,
                    onClick = onSelect,
                    colors = RadioButtonDefaults.colors(selectedColor = WaveformTeal),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (entry.provider.isFreeTier) WaveformTealDim else SignalAmberDim,
                        ) {
                            Text(
                                text = entry.provider.shortLabel,
                                style = TimecodeTextStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = if (entry.provider.isFreeTier) WaveformTeal else SignalAmber,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Text(
                        text = entry.maskedKey,
                        style = TimecodeTextStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = entry.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OnAmber,
                        checkedTrackColor = WaveformTeal,
                    ),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.14f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(statusIcon, null, tint = statusColor, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (isActive) "${entry.status.labelBn} • সক্রিয়" else entry.status.labelBn,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onTest,
                        enabled = !isTesting,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = SignalAmber,
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("টেস্ট করুন", color = SignalAmber)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = CoralPulse)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddApiKeyDialog(
    suggestedLabel: String,
    onDismiss: () -> Unit,
    onSave: (label: String, key: String, provider: AiProvider) -> Unit,
) {
    var selectedProvider by remember { mutableStateOf(AiProvider.GEMINI) }
    var label by remember { mutableStateOf(suggestedLabel) }
    var apiKey by remember { mutableStateOf("") }
    val valid = apiKey.trim().length >= 16

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurfaceElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Key, null, tint = SignalAmber)
                Text("AI API Key যোগ করুন")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("প্রোভাইডার সিলেক্ট করুন:", style = MaterialTheme.typography.labelLarge, color = WaveformTeal)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiProvider.entries.forEach { provider ->
                        val selected = provider == selectedProvider
                        FilterChip(
                            selected = selected,
                            onClick = { selectedProvider = provider },
                            label = {
                                Text(
                                    "${provider.shortLabel} (${provider.badgeBn})",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (provider.isFreeTier) WaveformTealDim else SignalAmberDim,
                                selectedLabelColor = if (provider.isFreeTier) WaveformTeal else SignalAmber,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("অ্যাকাউন্টের নাম") },
                    placeholder = { Text("যেমন: ${selectedProvider.shortLabel} Main") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SignalAmber,
                        unfocusedBorderColor = StudioBorder,
                    ),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("${selectedProvider.shortLabel} API Key পেস্ট করুন") },
                    placeholder = { Text(selectedProvider.keyHint) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_key_value_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WaveformTeal,
                        unfocusedBorderColor = StudioBorder,
                    ),
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selectedProvider.isFreeTier) WaveformTealDim else SignalAmberDim,
                ) {
                    Text(
                        text = if (selectedProvider.isFreeTier) {
                            "${selectedProvider.consoleUrl} থেকে ফ্রি Key নিন। Key ফোনের Keystore-এ এনক্রিপ্টেড থাকবে।"
                        } else {
                            "দ্রষ্টব্য: ${selectedProvider.shortLabel} API-তে কোনো ফ্রি টিয়ার নেই (${selectedProvider.consoleUrl})।"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selectedProvider.isFreeTier) WaveformTeal else SignalAmber,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label, apiKey, selectedProvider) },
                enabled = valid,
                colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = OnAmber),
                modifier = Modifier.testTag("save_api_key_button"),
            ) {
                Text("সেভ করুন", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun DefaultsSettingsCard(
    defaults: StudioDefaults,
    onSelectTtsModel: (String) -> Unit,
    onSelectTextProvider: (AiProvider) -> Unit,
    onSelectTextModel: (String) -> Unit,
    onSelectVoice: (String) -> Unit,
    onSelectLanguage: (String) -> Unit,
) {
    val activeTextProvider = AiProvider.fromId(defaults.defaultTextProvider)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Memory, null, tint = WaveformTeal, modifier = Modifier.size(20.dp))
                Text(
                    text = "ডিফল্ট মডেল, ভয়েস ও ভাষা",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // Default TTS Model (Strictly Gemini 3.8 series — no 2.5 fallback)
            Text(
                text = "ভয়েসওভার মডেল (Gemini 3.8 TTS — ফ্রি)",
                style = MaterialTheme.typography.labelLarge,
                color = SignalAmber,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioModelCatalog.ttsModels.forEach { opt ->
                    val selected = defaults.defaultTtsModel == opt.id
                    Surface(
                        onClick = { onSelectTtsModel(opt.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) SignalAmberDim else StudioSurfaceElevated,
                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) SignalAmber else StudioBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("default_tts_${opt.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSelectTtsModel(opt.id) },
                                colors = RadioButtonDefaults.colors(selectedColor = SignalAmber),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = opt.noteBn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Default Text / SRT / Chat Provider & Model
            Text(
                text = "চ্যাট ও গল্প তৈরির AI প্রোভাইডার ও মডেল",
                style = MaterialTheme.typography.labelLarge,
                color = WaveformTeal,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AiProvider.entries.forEach { provider ->
                    val selected = activeTextProvider == provider
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTextProvider(provider) },
                        label = { Text("${provider.shortLabel} (${provider.badgeBn})", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (provider.isFreeTier) SignalAmberDim else CoralPulse.copy(alpha = 0.2f),
                            selectedLabelColor = if (provider.isFreeTier) SignalAmber else CoralPulse,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                activeTextProvider.models.forEach { opt ->
                    val selected = defaults.defaultTextModel == opt.id
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTextModel(opt.id) },
                        label = { Text(opt.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WaveformTealDim,
                            selectedLabelColor = WaveformTeal,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = StudioBorder,
                            selectedBorderColor = WaveformTeal,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("default_text_${opt.id}"),
                    )
                }
            }

            // Default Voice Persona
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Mic, null, tint = SignalAmber, modifier = Modifier.size(16.dp))
                Text(
                    text = "ডিফল্ট কণ্ঠশিল্পী",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VoiceCatalog.personas.forEach { persona ->
                    val selected = defaults.defaultVoiceId == persona.id
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectVoice(persona.id) },
                        label = { Text(persona.nameBn, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SignalAmberDim,
                            selectedLabelColor = SignalAmber,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = StudioBorder,
                            selectedBorderColor = SignalAmber,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            // Default Language
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Language, null, tint = WaveformTeal, modifier = Modifier.size(16.dp))
                Text(
                    text = "ডিফল্ট ভাষা",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StudioModelCatalog.languages.forEach { lang ->
                    val selected = defaults.defaultLanguage == lang
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WaveformTealDim,
                            selectedLabelColor = WaveformTeal,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = StudioBorder,
                            selectedBorderColor = WaveformTeal,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AddSkillDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, instructions: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    val valid = name.isNotBlank() && instructions.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurfaceElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Psychology, null, tint = SignalAmber)
                Text("নতুন ভিডিও / গল্পের স্কিল")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("স্কিলের নাম") },
                    placeholder = { Text("যেমন: ইসলামিক শিক্ষামূলক গল্প") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("skill_name_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SignalAmber,
                        unfocusedBorderColor = StudioBorder,
                    ),
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("স্কিলের নিয়ম ও নির্দেশনা") },
                    placeholder = { Text("কীভাবে গল্প শুরু হবে, কত লাইন, টোন, ভোকাল ট্যাগ, CTA...") },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth().testTag("skill_instructions_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WaveformTeal,
                        unfocusedBorderColor = StudioBorder,
                    ),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, instructions) },
                enabled = valid,
                colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = OnAmber),
                modifier = Modifier.testTag("save_skill_button"),
            ) {
                Text("সেভ করুন", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun AddCharacterDialog(
    defaultVoiceId: String,
    onDismiss: () -> Unit,
    onSave: (name: String, description: String, voiceId: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedVoiceId by remember { mutableStateOf(defaultVoiceId) }
    val valid = name.isNotBlank() && description.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurfaceElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Person, null, tint = WaveformTeal)
                Text("নতুন ক্যারেক্টার প্রোফাইল")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("ক্যারেক্টারের নাম") },
                    placeholder = { Text("যেমন: রহিম দাদা / আরিয়ান") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("character_name_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WaveformTeal,
                        unfocusedBorderColor = StudioBorder,
                    ),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("চরিত্রের ডেমো ও কথা বলার ধরন") },
                    placeholder = { Text("বয়স, স্বভাব, আবেগ, কথা বলার স্টাইল...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("character_desc_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SignalAmber,
                        unfocusedBorderColor = StudioBorder,
                    ),
                )
                Text("পছন্দের কণ্ঠ:", style = MaterialTheme.typography.labelLarge, color = SignalAmber)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VoiceCatalog.personas.forEach { persona ->
                        val picked = selectedVoiceId == persona.id
                        FilterChip(
                            selected = picked,
                            onClick = { selectedVoiceId = persona.id },
                            label = { Text(persona.id, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalAmberDim,
                                selectedLabelColor = SignalAmber,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, description, selectedVoiceId) },
                enabled = valid,
                colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = OnAmber),
                modifier = Modifier.testTag("save_character_button"),
            ) {
                Text("সেভ করুন", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}
