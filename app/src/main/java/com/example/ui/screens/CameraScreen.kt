package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BurstMode
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Portrait
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShutterSpeed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.imaging.ImageEnhancer
import com.example.model.CameraUiState
import com.example.model.CaptureMode
import com.example.model.ColorPreset
import com.example.model.CustomPresetSlot
import com.example.model.FlashMode
import com.example.model.GridMode
import com.example.model.IntervalOption
import com.example.model.PrimaryTab
import com.example.model.RingLightMode
import com.example.model.TelemetryData
import com.example.model.TimerOption
import com.example.model.VideoQualityOption
import com.example.ui.components.FocusReticleOverlay
import com.example.ui.components.LiveHistogramHud
import com.example.ui.components.ProManualControlDeck
import com.example.ui.components.SelfieRingLightOverlay
import com.example.ui.components.SpiritLevelOverlay
import com.example.ui.components.VideoProControlsSection
import com.example.ui.components.ViewfinderGridOverlay
import com.example.ui.components.ZebraOverexposureOverlay
import com.example.ui.theme.AmberPro
import com.example.ui.theme.LevelGreen
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.PlayfairSerifFontFamily
import com.example.ui.theme.SignalRed
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.CameraViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onOpenStudio: () -> Unit,
    onOpenFeaturesHub: () -> Unit,
    onOpenEnhance: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCameraPermission = grants[Manifest.permission.CAMERA] ?: hasCameraPermission
        hasAudioPermission = grants[Manifest.permission.RECORD_AUDIO] ?: hasAudioPermission
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission || !hasAudioPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            onRequestPermissions = {
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                )
            },
            onOpenSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                context.startActivity(intent)
            }
        )
        return
    }

    var showSmartToolsBar by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Top Header Bar (Mockups #6, #2, #5): Settings Gear | LuminaPro Camera | Format / Quality Pill
        CameraTopHeaderBar(
            uiState = uiState,
            onOpenSettings = onOpenFeaturesHub,
            onCycleFormatOrQuality = {
                if (uiState.primaryTab == PrimaryTab.VIDEO) {
                    val next = if (uiState.videoQuality == VideoQualityOption.HD) {
                        VideoQualityOption.SD
                    } else {
                        VideoQualityOption.HD
                    }
                    viewModel.setVideoQuality(next)
                } else {
                    viewModel.cycleSaveFormat()
                }
            }
        )

        // 2. Rounded Live Viewfinder Stage (Dynamic Weight)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(ObsidianCard)
                .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp))
        ) {
            CameraViewfinderStage(
                uiState = uiState,
                telemetry = telemetry,
                viewModel = viewModel,
                modifier = Modifier.fillMaxSize()
            )

            SelfieRingLightOverlay(
                mode = uiState.ringLightMode,
                visible = uiState.isFrontCamera,
                modifier = Modifier.fillMaxSize()
            )

            // Viewfinder Top Row: [o] Smart-Mode / REC Timer (left) & Histogram / HD|SD (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Top-Left HUD
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (uiState.primaryTab == PrimaryTab.VIDEO) {
                        val elapsed = uiState.recordingElapsedSec
                        val hrs = elapsed / 3600
                        val mins = (elapsed % 3600) / 60
                        val secs = elapsed % 60
                        val recTime = String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianGlass)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (uiState.isRecording || uiState.isTimeLapseRecording) SignalRed
                                        else SignalRed.copy(alpha = 0.65f)
                                    )
                            )
                            Text(
                                text = when {
                                    uiState.isTimeLapseRecording -> "${uiState.timeLapseFrameCount}F"
                                    uiState.isRecordingPaused -> "PAUSED"
                                    else -> recTime
                                },
                                style = MonoTelemetryStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianGlass)
                                .border(
                                    1.dp,
                                    if (showSmartToolsBar) AmberPro else Color.White.copy(alpha = 0.16f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { showSmartToolsBar = !showSmartToolsBar }
                                .testTag("viewfinder_smart_tools_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CenterFocusStrong,
                                contentDescription = "Toggle Smart Camera Modes & Telemetry",
                                tint = if (showSmartToolsBar) AmberPro else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Active Status Pills (AE/AF Lock, Smile, Interval, Sub-mode)
                    if (uiState.aeAfLocked) {
                        HudBadgePill(
                            text = stringResource(R.string.ae_af_locked),
                            color = AmberPro,
                            icon = Icons.Filled.Lock,
                            onClick = viewModel::unlockAeAf
                        )
                    }
                    if (uiState.smileShutterEnabled) {
                        HudBadgePill(
                            text = if (telemetry.smileDetected) "SMILE!" else "SMILE",
                            color = if (telemetry.smileDetected) LevelGreen else OpticalCyan,
                            icon = Icons.Filled.SentimentSatisfiedAlt,
                            onClick = viewModel::toggleSmileShutter
                        )
                    }
                    if (uiState.isIntervalActive) {
                        HudBadgePill(
                            text = "INT ${uiState.intervalNextShotSec}s",
                            color = AmberPro,
                            icon = Icons.Filled.ShutterSpeed,
                            onClick = viewModel::stopIntervalometer
                        )
                    }
                    if (uiState.mode in listOf(CaptureMode.PORTRAIT, CaptureMode.NIGHT, CaptureMode.DOC_ID)) {
                        HudBadgePill(
                            text = uiState.mode.label.uppercase(),
                            color = AmberPro,
                            icon = Icons.Filled.AutoAwesome,
                            onClick = { viewModel.selectMode(CaptureMode.PHOTO) }
                        )
                    }
                }

                // Top-Right HUD
                if (uiState.primaryTab == PrimaryTab.VIDEO) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianGlass)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            VideoQualityOption.entries.forEach { q ->
                                val active = uiState.videoQuality == q
                                Text(
                                    text = q.label,
                                    style = MonoTelemetryStyle.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) Color.Black else Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (active) AmberPro else Color.Transparent)
                                        .clickable(enabled = !uiState.isRecording) {
                                            viewModel.setVideoQuality(q)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Auto Light & Color Balance + Clean Voice Status Badges
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (uiState.autoVideoLightColorEnabled) {
                                    "AI Light: ${telemetry.autoLightBalance.sceneLabel}"
                                } else {
                                    "AI Light OFF"
                                },
                                style = MonoTelemetryStyle.copy(fontSize = 9.sp),
                                color = if (uiState.autoVideoLightColorEnabled) AmberPro else TextSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ObsidianGlass)
                                    .clickable { viewModel.toggleAutoVideoLightColor() }
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                                    .testTag("video_auto_light_badge")
                            )
                            Text(
                                text = if (uiState.cleanVoiceEnabled) "Clean Voice" else "Raw Mic",
                                style = MonoTelemetryStyle.copy(fontSize = 9.sp),
                                color = if (uiState.cleanVoiceEnabled) LevelGreen else TextSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ObsidianGlass)
                                    .clickable { viewModel.toggleCleanVoice() }
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                                    .testTag("video_clean_voice_badge")
                            )
                        }

                        if (!hasAudioPermission) {
                            Text(
                                text = "Enable Mic",
                                style = MonoTelemetryStyle.copy(fontSize = 10.sp),
                                color = SignalRed,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ObsidianGlass)
                                    .clickable {
                                        permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                } else if (uiState.histogramEnabled) {
                    LiveHistogramHud(
                        telemetry = telemetry,
                        isoLabel = uiState.selectedIso?.toString() ?: "100",
                        shutterLabel = uiState.selectedShutterLabel.let { if (it == "Auto") "1/250" else it },
                        zebraEnabled = uiState.zebraEnabled
                    )
                }
            }

            // Viewfinder Bottom Row: Flip Camera + Selfie Mirror + Gallery Thumbnail (left) | Permanent Watermark + 1.0x Zoom Pill (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Studio Gallery Thumbnail Shortcut
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ObsidianGlass)
                            .border(1.5.dp, AmberPro.copy(alpha = 0.7f), CircleShape)
                            .clickable(onClick = onOpenStudio)
                            .testTag("viewfinder_gallery_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (uiState.latestMediaUri != null) {
                            AsyncImage(
                                model = uiState.latestMediaUri,
                                contentDescription = "Open Studio Gallery",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = "Open Studio Gallery",
                                tint = AmberPro,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Camera Flip Front/Rear
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ObsidianGlass)
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                            .clickable(
                                enabled = !uiState.isRecording && !uiState.isTimeLapseRecording,
                                onClick = viewModel::toggleCameraFacing
                            )
                            .testTag("flip_camera_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cameraswitch,
                            contentDescription = "Flip Front / Rear Camera",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (uiState.isFrontCamera) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianGlass)
                                .border(
                                    1.dp,
                                    if (uiState.selfieMirrorEnabled) AmberPro else OutlineSubtle,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable(onClick = viewModel::toggleSelfieMirror)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                .testTag("viewfinder_mirror_chip"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Flip,
                                contentDescription = "Selfie Mirror",
                                tint = if (uiState.selfieMirrorEnabled) AmberPro else TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (uiState.selfieMirrorEnabled) "Mirror" else "Normal",
                                style = MonoTelemetryStyle.copy(fontSize = 10.sp),
                                color = if (uiState.selfieMirrorEnabled) AmberPro else TextSecondary
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Permanent Bold Serif Watermark Preview (zero background, native camera style)
                    Text(
                        text = "Taklish Smart 9 pro",
                        style = TextStyle(
                            fontFamily = PlayfairSerifFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.94f),
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.78f),
                                offset = Offset(0f, 2f),
                                blurRadius = 6f
                            )
                        )
                    )

                    // Zoom Pill (Mockup #6 & #2)
                    Text(
                        text = String.format(Locale.US, "%.1fx", uiState.zoomRatio),
                        style = MonoTelemetryStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ObsidianGlass)
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .clickable(onClick = viewModel::cycleZoomStep)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("viewfinder_zoom_pill")
                    )
                }
            }

            // Countdown Overlay (3s / 10s)
            if (uiState.countdownRemaining > 0) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = uiState.countdownRemaining.toString(),
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 84.sp),
                        color = AmberPro
                    )
                }
            }

            // Processing / Burst Overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = uiState.isProcessingCapture || uiState.isBurstCapturing,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(ObsidianGlass)
                        .border(1.dp, AmberPro.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = AmberPro
                    )
                    Text(
                        text = if (uiState.isBurstCapturing) "BURST ${uiState.burstCount}/6" else uiState.processingLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }

            // Status Banner Toast inside viewfinder
            androidx.compose.animation.AnimatedVisibility(
                visible = uiState.statusBanner != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 58.dp)
            ) {
                Text(
                    text = uiState.statusBanner.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianGlass)
                        .border(1.dp, AmberPro.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        // Expandable Smart Tools & Sub-Modes Drawer (triggered via [o] button)
        AnimatedVisibility(visible = showSmartToolsBar && uiState.primaryTab != PrimaryTab.VIDEO) {
            SmartQuickModesBar(
                uiState = uiState,
                onSelectMode = viewModel::selectMode,
                onToggleMultiFrame = viewModel::toggleMultiFrameStack,
                onToggleSmile = viewModel::toggleSmileShutter,
                onCycleInterval = viewModel::cycleIntervalOption,
                onCycleRingLight = viewModel::cycleRingLight,
                onCycleGrid = viewModel::cycleGridMode,
                onToggleZebra = viewModel::toggleZebraAlert,
                onSelectCustomSlot = viewModel::applyCustomSlot,
                onSaveCustomSlot = viewModel::saveCurrentToCustomSlot
            )
        }

        // 3. 4-Pill Mode Capsule Bar: Photo | Pro | Video | Studio (Mockups #6 & #2, compact in Video too)
        PrimaryModeCapsuleBar(
            selectedTab = uiState.primaryTab,
            enabled = !uiState.isRecording && !uiState.isTimeLapseRecording,
            onSelectTab = { tab ->
                if (tab == PrimaryTab.STUDIO) {
                    onOpenStudio()
                } else {
                    viewModel.selectPrimaryTab(tab)
                }
            }
        )

        // 4. Mode-Specific Deck: Pro Manual Controls (Mockup #2) OR Video Audio/Controls/TimeLapse (Mockup #5)
        when (uiState.primaryTab) {
            PrimaryTab.PRO -> {
                ProManualControlDeck(
                    uiState = uiState,
                    onExposureChange = viewModel::setExposureIndex,
                    onSelectWb = viewModel::selectWhiteBalance,
                    onSelectIso = viewModel::selectIso,
                    onSelectShutter = viewModel::selectShutterLabel
                )
            }
            PrimaryTab.VIDEO -> {
                VideoProControlsSection(
                    uiState = uiState,
                    audioDb = telemetry.audioDb,
                    onToggleMute = viewModel::toggleMicMute,
                    onToggleTorch = viewModel::toggleTorchForVideo,
                    onPauseResume = viewModel::togglePauseResumeVideo,
                    onStopOrSnap = {
                        if (uiState.isRecording) {
                            viewModel.stopVideoRecording()
                        } else {
                            viewModel.snapPhotoDuringVideo()
                        }
                    },
                    onSelectQuality = viewModel::setVideoQuality,
                    onSelectTimeLapse = viewModel::selectTimeLapseSpeed
                )
            }
            else -> Unit
        }

        // 5. Bottom 5-Item Shutter Bar: Flash | Timer | Shutter | Aspect Ratio | Filter (Mockups #6, #2, #5)
        BottomShutterBar(
            uiState = uiState,
            onCycleFlash = viewModel::cycleFlashMode,
            onCycleTimer = viewModel::cycleTimer,
            onShutterTap = viewModel::onShutterClick,
            onShutterLongPress = viewModel::startBurstCapture,
            onShutterRelease = {
                if (uiState.isBurstCapturing) viewModel.stopBurstCapture()
            },
            onCycleAspect = viewModel::cycleAspectRatio,
            onOpenEnhance = onOpenEnhance
        )

        Spacer(modifier = Modifier.height(2.dp))
    }

    if (uiState.burstCandidates.isNotEmpty()) {
        BurstBestShotDialog(
            candidates = uiState.burstCandidates,
            onKeepOnly = viewModel::keepOnlyBurstWinner,
            onKeepAll = viewModel::dismissBurstDialog
        )
    }
}

@Composable
private fun CameraTopHeaderBar(
    uiState: CameraUiState,
    onOpenSettings: () -> Unit,
    onCycleFormatOrQuality: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .size(48.dp)
                .testTag("settings_hub_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = "Open Settings & Pro Features",
                tint = AmberPro,
                modifier = Modifier.size(26.dp)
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
            Text(
                text = "Camera",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        val pillText = if (uiState.primaryTab == PrimaryTab.VIDEO) {
            uiState.videoQuality.label
        } else {
            uiState.saveFormat.shortLabel
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .border(1.2.dp, AmberPro, RoundedCornerShape(8.dp))
                .clickable(onClick = onCycleFormatOrQuality)
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("top_format_pill"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = pillText,
                style = MonoTelemetryStyle.copy(fontWeight = FontWeight.Bold),
                color = AmberPro
            )
        }
    }
}

@Composable
private fun PrimaryModeCapsuleBar(
    selectedTab: PrimaryTab,
    enabled: Boolean,
    onSelectTab: (PrimaryTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(ObsidianCard)
            .border(1.dp, OutlineSubtle, RoundedCornerShape(28.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        PrimaryTab.entries.forEach { tab ->
            val active = tab == selectedTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (active) AmberPro else Color.Transparent)
                    .clickable(enabled = enabled || tab == PrimaryTab.STUDIO) { onSelectTab(tab) }
                    .padding(vertical = 10.dp)
                    .testTag("mode_tab_${tab.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) Color.Black else TextSecondary
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BottomShutterBar(
    uiState: CameraUiState,
    onCycleFlash: () -> Unit,
    onCycleTimer: () -> Unit,
    onShutterTap: () -> Unit,
    onShutterLongPress: () -> Unit,
    onShutterRelease: () -> Unit,
    onCycleAspect: () -> Unit,
    onOpenEnhance: () -> Unit
) {
    val isVideoTab = uiState.primaryTab == PrimaryTab.VIDEO ||
        uiState.mode == CaptureMode.VIDEO ||
        uiState.mode == CaptureMode.TIMELAPSE

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Flash
        BottomBarActionItem(
            icon = when (uiState.flashMode) {
                FlashMode.OFF -> Icons.Filled.FlashOff
                FlashMode.AUTO -> Icons.Filled.FlashAuto
                FlashMode.ON -> Icons.Filled.FlashOn
                FlashMode.TORCH -> Icons.Filled.Highlight
            },
            label = if (uiState.flashMode == FlashMode.OFF) "Flash" else uiState.flashMode.label,
            tint = if (uiState.flashMode == FlashMode.OFF) Color.White else AmberPro,
            onClick = onCycleFlash,
            modifier = Modifier.testTag("bottom_flash_button")
        )

        // 2. Timer
        BottomBarActionItem(
            icon = Icons.Filled.Timer,
            label = if (uiState.timerOption == TimerOption.OFF) "Timer" else uiState.timerOption.label,
            tint = if (uiState.timerOption == TimerOption.OFF) Color.White else AmberPro,
            onClick = onCycleTimer,
            modifier = Modifier.testTag("bottom_timer_button")
        )

        // 3. Center Shutter / Video Record Button
        val isRecording = uiState.isRecording || uiState.isTimeLapseRecording
        val ringColor = if (isVideoTab) SignalRed else AmberPro
        val innerColor = when {
            isVideoTab -> SignalRed
            else -> AmberPro
        }

        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .border(2.5.dp, ringColor.copy(alpha = 0.85f), CircleShape)
                .padding(5.dp)
                .clip(CircleShape)
                .background(innerColor)
                .combinedClickable(
                    onClick = onShutterTap,
                    onLongClick = onShutterLongPress
                )
                .pointerInput(uiState.isBurstCapturing) {
                    if (uiState.isBurstCapturing) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.all { !it.pressed }) {
                                    onShutterRelease()
                                    break
                                }
                            }
                        }
                    }
                }
                .testTag("main_shutter_button"),
            contentAlignment = Alignment.Center
        ) {
            if (isRecording) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = "Stop Recording",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        // 4. Aspect Ratio (or Video Quality badge)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = !isRecording, onClick = onCycleAspect)
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("bottom_aspect_button")
        ) {
            Box(
                modifier = Modifier
                    .border(1.4.dp, Color.White, RoundedCornerShape(5.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isVideoTab) uiState.videoQuality.label else uiState.aspectRatio.label,
                    style = MonoTelemetryStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
            Text(
                text = "Aspect Ratio",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextSecondary
            )
        }

        // 5. Filter (opens EnhanceFilterScreen Mockup #1)
        BottomBarActionItem(
            icon = Icons.Filled.FilterVintage,
            label = "Filter",
            tint = if (uiState.colorPreset == ColorPreset.NATURAL) Color.White else AmberPro,
            onClick = onOpenEnhance,
            modifier = Modifier.testTag("bottom_filter_button")
        )
    }
}

@Composable
private fun BottomBarActionItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = TextSecondary
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SmartQuickModesBar(
    uiState: CameraUiState,
    onSelectMode: (CaptureMode) -> Unit,
    onToggleMultiFrame: () -> Unit,
    onToggleSmile: () -> Unit,
    onCycleInterval: () -> Unit,
    onCycleRingLight: () -> Unit,
    onCycleGrid: () -> Unit,
    onToggleZebra: () -> Unit,
    onSelectCustomSlot: (CustomPresetSlot) -> Unit,
    onSaveCustomSlot: (CustomPresetSlot) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianCard)
            .border(1.dp, OutlineSubtle, RoundedCornerShape(14.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickToolPill("Portrait", uiState.mode == CaptureMode.PORTRAIT, Icons.Filled.Portrait) {
                onSelectMode(if (uiState.mode == CaptureMode.PORTRAIT) CaptureMode.PHOTO else CaptureMode.PORTRAIT)
            }
            QuickToolPill("Night", uiState.mode == CaptureMode.NIGHT, Icons.Filled.NightlightRound) {
                onSelectMode(if (uiState.mode == CaptureMode.NIGHT) CaptureMode.PHOTO else CaptureMode.NIGHT)
            }
            QuickToolPill("Doc/ID", uiState.mode == CaptureMode.DOC_ID, Icons.Filled.DocumentScanner) {
                onSelectMode(if (uiState.mode == CaptureMode.DOC_ID) CaptureMode.PHOTO else CaptureMode.DOC_ID)
            }
            QuickToolPill("3-Frame", uiState.multiFrameStackEnabled, Icons.Filled.BurstMode, onToggleMultiFrame)
            QuickToolPill("Smile", uiState.smileShutterEnabled, Icons.Filled.SentimentSatisfiedAlt, onToggleSmile)
            QuickToolPill(
                "Intv: ${uiState.intervalOption.label}",
                uiState.intervalOption != IntervalOption.OFF,
                Icons.Filled.ShutterSpeed,
                onCycleInterval
            )
            if (uiState.isFrontCamera) {
                QuickToolPill(
                    "Ring: ${uiState.ringLightMode.label}",
                    uiState.ringLightMode != RingLightMode.OFF,
                    Icons.Filled.Lightbulb,
                    onCycleRingLight
                )
            }
            QuickToolPill(
                "Grid: ${uiState.gridMode.label}",
                uiState.gridMode != GridMode.OFF,
                Icons.Filled.GridOn,
                onCycleGrid
            )
            QuickToolPill("Zebra", uiState.zebraEnabled, Icons.Filled.Tune, onToggleZebra)
        }

        // Custom Presets C1 / C2 / C3 quick row
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Presets:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            CustomPresetSlot.entries.forEach { slot ->
                val active = uiState.activeCustomSlot == slot
                Text(
                    text = slot.label,
                    style = MonoTelemetryStyle,
                    color = if (active) Color.Black else Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) AmberPro else ObsidianSurfaceVariant)
                        .combinedClickable(
                            onClick = { onSelectCustomSlot(slot) },
                            onLongClick = { onSaveCustomSlot(slot) }
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Text("Hold to save", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = TextSecondary)
        }
    }
}

@Composable
private fun QuickToolPill(
    label: String,
    active: Boolean,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) AmberPro.copy(alpha = 0.2f) else ObsidianSurfaceVariant)
            .border(1.dp, if (active) AmberPro else OutlineSubtle, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) AmberPro else TextSecondary,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) AmberPro else Color.White
        )
    }
}

@Composable
private fun HudBadgePill(
    text: String,
    color: Color,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianGlass)
            .border(1.dp, color.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
        Text(text = text, style = MonoTelemetryStyle.copy(fontSize = 9.sp), color = color)
    }
}

@Composable
private fun CameraViewfinderStage(
    uiState: CameraUiState,
    telemetry: TelemetryData,
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        viewModel.bindCamera(lifecycleOwner, previewView)
        onDispose { }
    }

    LaunchedEffect(uiState.colorPreset) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (uiState.colorPreset == ColorPreset.NATURAL) {
                previewView.setRenderEffect(null)
            } else {
                val cm = ImageEnhancer.toAndroidColorMatrix(uiState.colorPreset)
                previewView.setRenderEffect(
                    RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
                )
            }
        }
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (zoom != 1f) {
                        viewModel.scaleZoomBy(zoom)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { offset ->
                        viewModel.onViewfinderTap(offset.x, offset.y, lockAeAf = false)
                    },
                    onLongPress = { offset ->
                        viewModel.onViewfinderTap(offset.x, offset.y, lockAeAf = true)
                    }
                )
            }
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && uiState.colorPreset != ColorPreset.NATURAL) {
            val tint = when (uiState.colorPreset) {
                ColorPreset.GOLDEN_HOUR, ColorPreset.WARM -> Color(0x26FF9800)
                ColorPreset.CINEMA -> Color(0x2200BCD4)
                ColorPreset.CRISP_BW -> Color(0x33000000)
                else -> Color.Transparent
            }
            Box(modifier = Modifier.fillMaxSize().background(tint))
        }

        ViewfinderGridOverlay(gridMode = uiState.gridMode)
        ZebraOverexposureOverlay(enabled = uiState.zebraEnabled, zebraZones = telemetry.zebraZones)
        SpiritLevelOverlay(
            enabled = uiState.spiritLevelEnabled && uiState.primaryTab != PrimaryTab.VIDEO,
            rollDegrees = telemetry.rollDegrees,
            isLevel = telemetry.isLevel
        )
        FocusReticleOverlay(focusPoint = uiState.focusPoint)

        // Bottom-centered horizontal Exposure Slider on Tap (matches Mockup #2 slider track)
        if (uiState.focusPoint != null && uiState.primaryTab != PrimaryTab.PRO) {
            val range = uiState.hardwareAudit.exposureRange
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 58.dp)
                    .width(190.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianGlass)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("EV", style = MonoTelemetryStyle.copy(fontSize = 10.sp), color = AmberPro)
                Slider(
                    value = uiState.exposureIndex.toFloat(),
                    onValueChange = { viewModel.setExposureIndex(it.roundToInt()) },
                    valueRange = range.first.toFloat()..range.last.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = AmberPro,
                        activeTrackColor = AmberPro,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.weight(1f).height(24.dp)
                )
            }
        }
    }
}

@Composable
private fun BurstBestShotDialog(
    candidates: List<Uri>,
    onKeepOnly: (Uri) -> Unit,
    onKeepAll: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepAll,
        containerColor = ObsidianSurface,
        title = {
            Text(
                text = "Burst Mode — Pick Best Shot (${candidates.size})",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
        },
        text = {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(candidates) { uri ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .width(120.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianSurfaceVariant)
                            .clickable { onKeepOnly(uri) }
                            .padding(6.dp)
                    ) {
                        AsyncImage(
                            model = uri,
                            contentDescription = "Burst Candidate",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(110.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Text("Keep This", style = MaterialTheme.typography.labelMedium, color = AmberPro)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onKeepAll) {
                Text("Keep All", color = Color.White)
            }
        }
    )
}

@Composable
private fun CameraPermissionGate(
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(AmberPro.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CenterFocusStrong,
                    contentDescription = null,
                    tint = AmberPro,
                    modifier = Modifier.size(36.dp)
                )
            }
            Text(
                text = stringResource(R.string.permission_camera_title),
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.permission_camera_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.permission_audio_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onRequestPermissions,
                colors = ButtonDefaults.buttonColors(containerColor = AmberPro, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().testTag("grant_camera_permission_button")
            ) {
                Text(stringResource(R.string.grant_camera_access))
            }
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.open_settings), color = Color.White)
            }
        }
    }
}
