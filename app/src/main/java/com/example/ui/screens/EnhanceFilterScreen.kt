package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.imaging.ImageEnhancer
import com.example.model.CaptureMode
import com.example.model.ColorPreset
import com.example.model.GridMode
import com.example.model.IntervalOption
import com.example.model.RingLightMode
import com.example.ui.theme.AmberPro
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.PlayfairSerifFontFamily
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.CameraViewModel
import kotlin.math.roundToInt

/**
 * Matches Mockup #1: Enhance, Beauty, Color Preset cards, Auto-Enhance / Night Boost toggles,
 * Portrait Blur slider, and bottom Filters visual thumbnail strip.
 */
@Composable
fun EnhanceFilterScreen(
    viewModel: CameraViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showToolsMenu by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    val mainPresets = listOf(
        ColorPreset.NATURAL,
        ColorPreset.VIVID,
        ColorPreset.WARM,
        ColorPreset.CRISP_BW
    )
    val filterStripPresets = listOf(
        ColorPreset.GOLDEN_HOUR,
        ColorPreset.CINEMA,
        ColorPreset.SOFT_PORTRAIT,
        ColorPreset.NATURAL,
        ColorPreset.VIVID,
        ColorPreset.WARM,
        ColorPreset.CRISP_BW
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header matching Mockup #1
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
                    style = MaterialTheme.typography.titleMedium
                )
                Text("Camera", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Box {
                IconButton(
                    onClick = { showToolsMenu = true },
                    modifier = Modifier.size(48.dp).testTag("enhance_more_menu")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "More Pro Smart Tools",
                        tint = AmberPro
                    )
                }
                DropdownMenu(
                    expanded = showToolsMenu,
                    onDismissRequest = { showToolsMenu = false },
                    containerColor = ObsidianSurface
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "3-Frame HD Stack: ${if (uiState.multiFrameStackEnabled) "ON" else "OFF"}",
                                color = Color.White
                            )
                        },
                        onClick = { viewModel.toggleMultiFrameStack(); showToolsMenu = false }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Smile Shutter: ${if (uiState.smileShutterEnabled) "ON" else "OFF"}",
                                color = Color.White
                            )
                        },
                        onClick = { viewModel.toggleSmileShutter(); showToolsMenu = false }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Document & ID Crisp: ${if (uiState.mode == CaptureMode.DOC_ID) "ON" else "OFF"}",
                                color = Color.White
                            )
                        },
                        onClick = {
                            val next = if (uiState.mode == CaptureMode.DOC_ID) CaptureMode.PHOTO else CaptureMode.DOC_ID
                            viewModel.selectMode(next)
                            showToolsMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Intervalometer: ${uiState.intervalOption.label}",
                                color = Color.White
                            )
                        },
                        onClick = { viewModel.cycleIntervalOption(); showToolsMenu = false }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Selfie Ring-Light: ${uiState.ringLightMode.label}",
                                color = Color.White
                            )
                        },
                        onClick = { viewModel.cycleRingLight(); showToolsMenu = false }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Grid: ${uiState.gridMode.label}",
                                color = Color.White
                            )
                        },
                        onClick = { viewModel.cycleGridMode(); showToolsMenu = false }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Zebra Alert: ${if (uiState.zebraEnabled) "ON" else "OFF"}",
                                color = Color.White
                            )
                        },
                        onClick = { viewModel.toggleZebraAlert(); showToolsMenu = false }
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Preview Image Card with Before / After badges
            val filterColorMatrix = remember(uiState.colorPreset) {
                ImageEnhancer.toComposeColorMatrix(uiState.colorPreset)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianCard)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
            ) {
                if (uiState.latestMediaUri != null) {
                    AsyncImage(
                        model = uiState.latestMediaUri,
                        contentDescription = "Live Preset Preview",
                        contentScale = ContentScale.Crop,
                        colorFilter = ColorFilter.colorMatrix(filterColorMatrix),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_preset_portrait_1797105255631),
                        contentDescription = "Preset Preview",
                        contentScale = ContentScale.Crop,
                        colorFilter = ColorFilter.colorMatrix(filterColorMatrix),
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Text(
                    text = "Before",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianGlass)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
                Text(
                    text = "After",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AmberPro)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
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
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                )
            }

            // Beauty Slider Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianCard)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Face, contentDescription = null, tint = AmberPro, modifier = Modifier.size(20.dp))
                        Text("Beauty", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                    Text("${uiState.beautyStrength}%", style = MonoTelemetryStyle, color = Color.White)
                }
                Slider(
                    value = uiState.beautyStrength.toFloat(),
                    onValueChange = { viewModel.setBeautyStrength(it.roundToInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = AmberPro,
                        activeTrackColor = AmberPro,
                        inactiveTrackColor = ObsidianSurfaceVariant
                    ),
                    modifier = Modifier.height(28.dp).testTag("enhance_beauty_slider")
                )
            }

            // Color Preset 4-Card Row
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianCard)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.FilterVintage, contentDescription = null, tint = AmberPro, modifier = Modifier.size(20.dp))
                    Text("Color Preset", style = MaterialTheme.typography.titleSmall, color = Color.White)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    mainPresets.forEach { preset ->
                        val active = uiState.colorPreset == preset
                        val cm = remember(preset) { ImageEnhancer.toComposeColorMatrix(preset) }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (active) 2.dp else 1.dp,
                                    color = if (active) AmberPro else OutlineSubtle,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { viewModel.selectColorPreset(preset) }
                                .testTag("preset_card_${preset.name.lowercase()}")
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_preset_scenic_1797105255338),
                                contentDescription = preset.label,
                                contentScale = ContentScale.Crop,
                                colorFilter = ColorFilter.colorMatrix(cm),
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .padding(vertical = 3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) AmberPro else Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Auto-Enhance & Night Boost Toggle Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianCard)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = AmberPro, modifier = Modifier.size(18.dp))
                    Text("Auto-Enhance", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Switch(
                        checked = uiState.autoEnhanceEnabled,
                        onCheckedChange = { viewModel.toggleAutoEnhance() },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AmberPro)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.NightlightRound, contentDescription = null, tint = AmberPro, modifier = Modifier.size(18.dp))
                    Text("Night Boost", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Switch(
                        checked = uiState.nightBoostEnabled,
                        onCheckedChange = { viewModel.toggleNightBoost() },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AmberPro)
                    )
                }
            }

            // Portrait Blur Slider Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianCard)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = AmberPro, modifier = Modifier.size(20.dp))
                        Text("Portrait Blur", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                    Text("${uiState.bokehStrength}%", style = MonoTelemetryStyle, color = Color.White)
                }
                Slider(
                    value = uiState.bokehStrength.toFloat(),
                    onValueChange = { viewModel.setBokehStrength(it.roundToInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = AmberPro,
                        activeTrackColor = AmberPro,
                        inactiveTrackColor = ObsidianSurfaceVariant
                    ),
                    modifier = Modifier.height(28.dp).testTag("enhance_bokeh_slider")
                )
            }
        }

        // Bottom Filter Visual Strip matching Mockup #1
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianSurface)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable(onClick = onBack)
            ) {
                Icon(Icons.Filled.FilterVintage, contentDescription = "Filters", tint = AmberPro, modifier = Modifier.size(22.dp))
                Text("Filters", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 8.dp)
            ) {
                items(filterStripPresets) { preset ->
                    val active = uiState.colorPreset == preset
                    val cm = remember(preset) { ImageEnhancer.toComposeColorMatrix(preset) }
                    Box(
                        modifier = Modifier
                            .size(width = 86.dp, height = 66.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) AmberPro else OutlineSubtle,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { viewModel.selectColorPreset(preset) }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_preset_portrait_1797105255631),
                            contentDescription = preset.label,
                            contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(cm),
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .padding(vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = if (active) AmberPro else Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
