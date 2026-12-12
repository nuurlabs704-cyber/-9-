package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ShutterSpeed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WbCloudy
import androidx.compose.material.icons.filled.WbIncandescent
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CameraUiState
import com.example.model.FlashMode
import com.example.model.TimeLapseSpeed
import com.example.model.VideoQualityOption
import com.example.model.WhiteBalancePreset
import com.example.ui.theme.AmberPro
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalRed
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Matches Mockup #5 (Video + Audio Level 32-bar dB meter + Torch/Pause/Resume/Quality + Time Lapse Speed).
 */
@Composable
fun VideoProControlsSection(
    uiState: CameraUiState,
    audioDb: Float,
    onToggleMute: () -> Unit,
    onToggleTorch: () -> Unit,
    onPauseResume: () -> Unit,
    onStopOrSnap: () -> Unit,
    onSelectQuality: (VideoQualityOption) -> Unit,
    onSelectTimeLapse: (TimeLapseSpeed) -> Unit,
    modifier: Modifier = Modifier
) {
    val normalized = ((audioDb + 60f) / 60f).coerceIn(0f, 1f)
    val bars = 30

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Audio Level Card (Mockup #5)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianCard)
                .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = "Audio Waveform",
                tint = AmberPro,
                modifier = Modifier.size(22.dp)
            )

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (uiState.isMicMuted) "Audio Muted" else "Audio Level",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    Text(
                        text = if (uiState.cleanVoiceEnabled && !uiState.isMicMuted) "CLEAN VOICE ON" else "",
                        style = MonoTelemetryStyle.copy(fontSize = 9.sp),
                        color = AmberPro
                    )
                }

                // 30 vertical rounded bar segments
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    for (i in 0 until bars) {
                        val thresh = (i + 1).toFloat() / bars.toFloat()
                        val lit = !uiState.isMicMuted && normalized >= thresh * 0.9f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(if (lit) 16.dp else 13.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    when {
                                        !lit -> Color(0xFF2B2D34)
                                        i >= 26 -> SignalRed
                                        else -> AmberPro
                                    }
                                )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("-60", "-48", "-36", "-24", "-12", "-6", "0.dB").forEach { tick ->
                        Text(
                            text = tick,
                            style = MonoTelemetryStyle.copy(fontSize = 8.sp),
                            color = TextSecondary
                        )
                    }
                }
            }

            // Right Amber Mic Switch
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (!uiState.isMicMuted) AmberPro else ObsidianSurfaceVariant)
                    .clickable(onClick = onToggleMute)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("video_mic_mute_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (uiState.isMicMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = if (uiState.isMicMuted) "Unmute Mic" else "Mute Mic",
                    tint = if (uiState.isMicMuted) SignalRed else Color.Black,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Video Controls Row: Torch | Stop/Snap | Pause/Resume | Quality HD/SD
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Torch
            val torchOn = uiState.flashMode == FlashMode.TORCH && !uiState.isFrontCamera
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clickable(enabled = !uiState.isFrontCamera, onClick = onToggleTorch)
                    .testTag("video_torch_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (torchOn) AmberPro.copy(alpha = 0.22f) else ObsidianCard)
                        .border(1.dp, if (torchOn) AmberPro else OutlineSubtle, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.FlashlightOn,
                        contentDescription = "Torch",
                        tint = if (torchOn) AmberPro else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text("Torch", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }

            // Stop (when recording) or Video Photo Snap (when idle)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clickable(onClick = onStopOrSnap)
                    .testTag("video_stop_or_snap_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(ObsidianCard)
                        .border(1.5.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (uiState.isRecording) Icons.Filled.Stop else Icons.Filled.CameraAlt,
                        contentDescription = if (uiState.isRecording) "Stop Video" else "Snap Photo",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = if (uiState.isRecording) "Stop" else "Snap",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            // Large Amber Double-Ring Pause / Resume Button
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clickable(enabled = uiState.isRecording, onClick = onPauseResume)
                    .testTag("video_pause_resume_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .border(2.dp, AmberPro.copy(alpha = if (uiState.isRecording) 1f else 0.35f), CircleShape)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(AmberPro.copy(alpha = if (uiState.isRecording) 1f else 0.32f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (uiState.isRecordingPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = if (uiState.isRecordingPaused) "Resume" else "Pause",
                        tint = Color.Black,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Text(
                    text = if (uiState.isRecordingPaused) "Resume" else "Pause",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (uiState.isRecording) Color.White else TextSecondary
                )
            }

            // Quality HD / SD Card
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianCard)
                        .border(1.dp, OutlineSubtle, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    VideoQualityOption.entries.forEach { q ->
                        val active = uiState.videoQuality == q
                        Text(
                            text = q.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) Color.Black else TextSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) AmberPro else Color.Transparent)
                                .clickable(enabled = !uiState.isRecording) { onSelectQuality(q) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("video_quality_${q.name.lowercase()}")
                        )
                    }
                }
                Text("Quality", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }

        // Time Lapse Speed Bar (Mockup #5)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianCard)
                .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = "Time Lapse Speed",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = if (uiState.isTimeLapseRecording) {
                            "Recording ${uiState.timeLapseFrameCount} frames"
                        } else {
                            "Time Lapse Speed"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianSurfaceVariant)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                TimeLapseSpeed.entries.forEach { speed ->
                    val active = uiState.timeLapseSpeed == speed
                    Text(
                        text = speed.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) Color.Black else TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (active) AmberPro else Color.Transparent)
                            .clickable(enabled = !uiState.isRecording && !uiState.isTimeLapseRecording) {
                                onSelectTimeLapse(speed)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("timelapse_speed_${speed.name.lowercase()}")
                    )
                }
            }
        }
    }
}

/**
 * Matches Mockup #2 (Pro 4-column EV/WB/ISO/Shutter dials + White Balance card).
 */
@Composable
fun ProManualControlDeck(
    uiState: CameraUiState,
    onExposureChange: (Int) -> Unit,
    onSelectWb: (WhiteBalancePreset) -> Unit,
    onSelectIso: (Int?) -> Unit,
    onSelectShutter: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val expRange = uiState.hardwareAudit.exposureRange
    val evText = String.format(
        Locale.US,
        "%+.1f",
        uiState.exposureIndex * uiState.hardwareAudit.exposureStepEv
    )
    val wbOptions = listOf(
        WhiteBalancePreset.TUNGSTEN,
        WhiteBalancePreset.FLUORESCENT,
        WhiteBalancePreset.AUTO,
        WhiteBalancePreset.DAYLIGHT,
        WhiteBalancePreset.CLOUDY
    )
    val isoOptions = listOf(null, 100, 200, 400, 800, 1600, 3200)
    val shutterOptions = listOf("Auto", "1/8000", "1/1000", "1/500", "1/250", "1/125", "1/60", "1/30")

    var wbExpanded by remember { mutableStateOf(true) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 4-Column Pro Dials Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianCard)
                .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // EV Dial
            ProDialColumn(
                icon = Icons.Filled.WbSunny,
                title = "EV",
                valueText = evText,
                sliderValue = uiState.exposureIndex.toFloat(),
                valueRange = expRange.first.toFloat()..expRange.last.toFloat(),
                minLabel = "${expRange.first}",
                midLabel = "0",
                maxLabel = "+${expRange.last}",
                onSliderChange = { onExposureChange(it.roundToInt()) },
                modifier = Modifier.weight(1f)
            )

            // WB Dial
            val wbIndex = wbOptions.indexOf(uiState.whiteBalance).coerceAtLeast(2)
            ProDialColumn(
                icon = Icons.Filled.WbCloudy,
                title = "WB",
                valueText = uiState.whiteBalance.kelvinLabel,
                sliderValue = wbIndex.toFloat(),
                valueRange = 0f..(wbOptions.size - 1).toFloat(),
                minLabel = "3200K",
                midLabel = "5600K",
                maxLabel = "6500K",
                onSliderChange = { idx ->
                    onSelectWb(wbOptions[idx.roundToInt().coerceIn(0, wbOptions.lastIndex)])
                },
                modifier = Modifier.weight(1f)
            )

            // ISO Dial
            val isoIndex = isoOptions.indexOf(uiState.selectedIso).coerceAtLeast(0)
            ProDialColumn(
                icon = Icons.Filled.CameraAlt,
                title = "ISO",
                valueText = uiState.selectedIso?.toString() ?: "AUTO",
                sliderValue = isoIndex.toFloat(),
                valueRange = 0f..(isoOptions.size - 1).toFloat(),
                minLabel = "Auto",
                midLabel = "400",
                maxLabel = "3200",
                onSliderChange = { idx ->
                    onSelectIso(isoOptions[idx.roundToInt().coerceIn(0, isoOptions.lastIndex)])
                },
                modifier = Modifier.weight(1f)
            )

            // Shutter Dial
            val shtIndex = shutterOptions.indexOf(uiState.selectedShutterLabel).coerceAtLeast(0)
            ProDialColumn(
                icon = Icons.Filled.ShutterSpeed,
                title = "Shutter",
                valueText = uiState.selectedShutterLabel,
                sliderValue = shtIndex.toFloat(),
                valueRange = 0f..(shutterOptions.size - 1).toFloat(),
                minLabel = "Auto",
                midLabel = "1/250",
                maxLabel = "1/30",
                onSliderChange = { idx ->
                    onSelectShutter(shutterOptions[idx.roundToInt().coerceIn(0, shutterOptions.lastIndex)])
                },
                modifier = Modifier.weight(1f)
            )
        }

        // White Balance Presets Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianCard)
                .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { wbExpanded = !wbExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "WB",
                        style = MonoTelemetryStyle.copy(fontSize = 10.sp),
                        color = Color.Black,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "White Balance",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                }
                Icon(
                    imageVector = if (wbExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Toggle White Balance",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = wbExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        WhiteBalancePreset.AUTO to Icons.Filled.WbSunny,
                        WhiteBalancePreset.DAYLIGHT to Icons.Filled.WbSunny,
                        WhiteBalancePreset.CLOUDY to Icons.Filled.WbCloudy,
                        WhiteBalancePreset.TUNGSTEN to Icons.Filled.WbIncandescent,
                        WhiteBalancePreset.FLUORESCENT to Icons.Filled.FlashlightOn
                    ).forEach { (wb, icon) ->
                        val active = uiState.whiteBalance == wb
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) AmberPro else ObsidianSurfaceVariant)
                                .clickable { onSelectWb(wb) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = wb.label,
                                tint = if (active) Color.Black else TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = wb.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.Black else Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProDialColumn(
    icon: ImageVector,
    title: String,
    valueText: String,
    sliderValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    minLabel: String,
    midLabel: String,
    maxLabel: String,
    onSliderChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(12.dp))
            Text(text = title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = AmberPro
        )
        Slider(
            value = sliderValue.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onSliderChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = AmberPro,
                activeTrackColor = AmberPro,
                inactiveTrackColor = Color(0xFF2B2D34)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(minLabel, style = MonoTelemetryStyle.copy(fontSize = 8.sp), color = TextSecondary)
            Text(midLabel, style = MonoTelemetryStyle.copy(fontSize = 8.sp), color = TextSecondary)
            Text(maxLabel, style = MonoTelemetryStyle.copy(fontSize = 8.sp), color = TextSecondary)
        }
    }
}
