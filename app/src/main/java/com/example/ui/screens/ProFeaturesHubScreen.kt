package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CustomPresetSlot
import com.example.model.SaveFormat
import com.example.ui.theme.AmberPro
import com.example.ui.theme.LevelGreen
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.PlayfairSerifFontFamily
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.CameraViewModel

/**
 * Matches Mockup #4 (Settings): Selfie Mirror, Silent Shutter, Haptic Feedback, Shot Stamp
 * (+ locked permanent Taklish Smart 9 pro watermark notice), Custom Mode C1/C2/C3 star cards,
 * Image Quality JPEG 100% / PNG segmented toggle, and Hardware Audit + Capabilities Sheet.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProFeaturesHubScreen(
    viewModel: CameraViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val features = remember { viewModel.getAllFeaturesList() }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showCapabilitiesDialog by remember { mutableStateOf(false) }
    var showProVideoTuning by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header matching Mockup #4
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Camera",
                    tint = AmberPro
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append("Lumina") }
                        withStyle(SpanStyle(color = AmberPro, fontWeight = FontWeight.Bold)) { append("Pro") }
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)
                )
                Text("Camera", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Box {
                IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier.size(48.dp).testTag("settings_more_menu")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Hardware Audit & All Features",
                        tint = AmberPro
                    )
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                    containerColor = ObsidianSurface
                ) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Filled.Memory, contentDescription = null, tint = AmberPro) },
                        text = { Text("Device Audit & All Capabilities", color = Color.White) },
                        onClick = {
                            showOverflowMenu = false
                            showCapabilitiesDialog = true
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = AmberPro) },
                        text = { Text("Pro Video & HUD Tuning", color = Color.White) },
                        onClick = {
                            showOverflowMenu = false
                            showProVideoTuning = !showProVideoTuning
                        }
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Settings Heading
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Customize your shooting experience",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            // 1. Main Settings Switches Card (Mockup #4)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianCard)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                SettingsToggleRow(
                    icon = Icons.Filled.Flip,
                    title = "Selfie Mirror",
                    subtitle = "Flip front camera preview",
                    checked = uiState.selfieMirrorEnabled,
                    onToggle = viewModel::toggleSelfieMirror,
                    testTag = "setting_selfie_mirror"
                )
                HorizontalDivider(color = OutlineSubtle, thickness = 0.7.dp)

                SettingsToggleRow(
                    icon = Icons.Filled.VolumeOff,
                    title = "Silent Shutter",
                    subtitle = "Play no sound when capturing",
                    checked = uiState.silentShutter,
                    onToggle = viewModel::toggleSilentShutter,
                    testTag = "setting_silent_shutter"
                )
                HorizontalDivider(color = OutlineSubtle, thickness = 0.7.dp)

                SettingsToggleRow(
                    icon = Icons.Filled.Vibration,
                    title = "Haptic Feedback",
                    subtitle = "Vibrate on capture",
                    checked = uiState.hapticsEnabled,
                    onToggle = viewModel::toggleHaptics,
                    testTag = "setting_haptics"
                )
                HorizontalDivider(color = OutlineSubtle, thickness = 0.7.dp)

                SettingsToggleRow(
                    icon = Icons.Filled.Badge,
                    title = "Shot Stamp",
                    subtitle = "Add date and time to photos",
                    checked = uiState.dateStampEnabled,
                    onToggle = viewModel::toggleDateStamp,
                    testTag = "setting_shot_stamp"
                )

                // Permanent Non-Deletable Watermark Lock Notice
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AmberPro.copy(alpha = 0.12f))
                        .border(1.dp, AmberPro.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = AmberPro, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Taklish Smart 9 pro",
                            fontFamily = PlayfairSerifFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color.White
                        )
                        Text(
                            text = "Permanent Photo & Video Watermark (Always Active)",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberPro
                        )
                    }
                }
            }

            // 2. Custom Mode Card: C1 | C2 | C3 Star Cards (Mockup #4)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianCard)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showProVideoTuning = !showProVideoTuning },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, tint = AmberPro, modifier = Modifier.size(22.dp))
                        Column {
                            Text("Custom Mode", style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text("Tap to load • Long-press to save", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextSecondary)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CustomPresetSlot.entries.forEach { slot ->
                        val active = uiState.activeCustomSlot == slot
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) AmberPro.copy(alpha = 0.14f) else ObsidianSurfaceVariant)
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) AmberPro else OutlineSubtle,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .combinedClickable(
                                    onClick = { viewModel.applyCustomSlot(slot) },
                                    onLongClick = { viewModel.saveCurrentToCustomSlot(slot) }
                                )
                                .padding(vertical = 12.dp)
                                .testTag("settings_custom_${slot.label.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (active) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = slot.label,
                                tint = if (active) AmberPro else TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = slot.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // 3. Image Quality Card: JPEG 100% / PNG Segmented Toggle (Mockup #4)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianCard)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null, tint = AmberPro, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Image Quality", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text("Choose the best format for your needs", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(ObsidianSurfaceVariant)
                        .padding(4.dp)
                ) {
                    SaveFormat.entries.forEach { fmt ->
                        val active = uiState.saveFormat == fmt
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (active) AmberPro else Color.Transparent)
                                .clickable { viewModel.setSaveFormat(fmt) }
                                .padding(vertical = 10.dp)
                                .testTag("format_${fmt.name.lowercase()}"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (active) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(16.dp).padding(end = 3.dp)
                                )
                            }
                            Text(
                                text = fmt.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.Black else Color.White
                            )
                        }
                    }
                }
            }

            // Optional Pro Video & Telemetry Section
            if (showProVideoTuning) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(ObsidianCard)
                        .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Pro Video & Telemetry", style = MaterialTheme.typography.titleSmall, color = AmberPro)
                    SettingsToggleRow(
                        icon = Icons.Filled.GraphicEq,
                        title = "Auto Video Light & Color",
                        subtitle = "Balance scene exposure & color in real time",
                        checked = uiState.autoVideoLightColorEnabled,
                        onToggle = viewModel::toggleAutoVideoLightColor
                    )
                    SettingsToggleRow(
                        icon = Icons.Filled.GraphicEq,
                        title = "Clean Voice Audio DSP",
                        subtitle = "85Hz wind filter, noise gate & vocal polish",
                        checked = uiState.cleanVoiceEnabled,
                        onToggle = viewModel::toggleCleanVoice
                    )
                    SettingsToggleRow(
                        icon = Icons.Filled.Settings,
                        title = "Spirit Level & Histogram HUD",
                        subtitle = "Show horizon tilt & live luminance curve",
                        checked = uiState.histogramEnabled,
                        onToggle = {
                            viewModel.toggleHistogram()
                            viewModel.toggleSpiritLevel()
                        }
                    )
                }
            }

            // Hardware Audit & Capabilities Shortcut Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianCard)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
                    .clickable { showCapabilitiesDialog = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("open_hardware_audit_button"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Memory, contentDescription = null, tint = OpticalCyan, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = "${uiState.hardwareAudit.deviceModel} Hardware Audit",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Text(
                            text = "${features.size} Pro Photo, Video & Clean Voice capabilities",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open", tint = AmberPro)
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showCapabilitiesDialog) {
        val hw = uiState.hardwareAudit
        AlertDialog(
            onDismissRequest = { showCapabilitiesDialog = false },
            containerColor = ObsidianSurface,
            title = {
                Text("${hw.deviceModel} Hardware & Pro Features", color = Color.White)
            },
            text = {
                LazyColumn(
                    modifier = Modifier.height(380.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianCard)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AuditLine("Device", hw.deviceModel)
                            AuditLine("System", hw.androidVersion)
                            AuditLine("Sensors", "${hw.rearMpLabel} Rear / ${hw.frontMpLabel} Front")
                            AuditLine("Memory", hw.totalRamGb)
                            AuditLine("ISO Range", "${hw.isoRange.first} – ${hw.isoRange.last}")
                        }
                    }
                    items(features, key = { it.number }) { feat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianCard)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(AmberPro.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(String.format("%02d", feat.number), style = MonoTelemetryStyle, color = AmberPro)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(feat.title, style = MaterialTheme.typography.labelLarge, color = Color.White)
                                Text(feat.subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = LevelGreen, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCapabilitiesDialog = false }) {
                    Text("Close", color = AmberPro)
                }
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
    testTag: String = ""
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 10.dp)
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = AmberPro, modifier = Modifier.size(22.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AmberPro,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = ObsidianSurfaceVariant
            )
        )
    }
}

@Composable
private fun AuditLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Text(value, style = MonoTelemetryStyle.copy(fontSize = 11.sp), color = Color.White)
    }
}
