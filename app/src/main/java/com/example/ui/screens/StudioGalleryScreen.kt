package com.example.ui.screens

import android.graphics.Bitmap
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.imaging.ImageEnhancer
import com.example.model.ColorPreset
import com.example.model.ExifInfo
import com.example.model.MediaItem
import com.example.model.SaveFormat
import com.example.ui.theme.AmberPro
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.PlayfairSerifFontFamily
import com.example.ui.theme.SignalRed
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.CameraViewModel
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class StudioTool {
    CROP, ROTATE, ADJUST, FILTERS
}

@Composable
fun StudioGalleryScreen(
    viewModel: CameraViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedItem by remember { mutableStateOf<MediaItem?>(uiState.galleryItems.firstOrNull()) }
    var showGridView by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var activeEditBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            viewModel.importExternalPhoto(it)
            selectedItem = MediaItem(
                uri = it,
                displayName = "Imported Photo",
                isVideo = false,
                dateAddedSec = System.currentTimeMillis() / 1000L,
                sizeBytes = 0L,
                width = 0,
                height = 0
            )
            showGridView = false
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshGallery()
    }

    LaunchedEffect(uiState.galleryItems) {
        if (selectedItem == null && !showGridView && uiState.galleryItems.isNotEmpty()) {
            selectedItem = uiState.galleryItems.first()
        }
    }

    BackHandler {
        if (!showGridView && selectedItem != null && uiState.galleryItems.size > 1) {
            showGridView = true
        } else {
            onBack()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header matching Mockup #3: Back | LuminaPro Studio | Overflow Menu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (!showGridView && selectedItem != null && uiState.galleryItems.size > 1) {
                        showGridView = true
                    } else {
                        onBack()
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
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
                Text("Studio", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }

            Box {
                IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier.size(48.dp).testTag("studio_more_menu")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Studio Options",
                        tint = AmberPro
                    )
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                    containerColor = ObsidianSurface
                ) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Filled.GridView, contentDescription = null, tint = AmberPro) },
                        text = { Text(if (showGridView) "Open Editor" else "Gallery Grid", color = Color.White) },
                        onClick = {
                            showGridView = !showGridView
                            showOverflowMenu = false
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = AmberPro) },
                        text = { Text("Import Photo (Photo Picker)", color = Color.White) },
                        onClick = {
                            showOverflowMenu = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    if (activeEditBitmap != null && selectedItem?.isVideo == false) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Filled.Save, contentDescription = null, tint = AmberPro) },
                            text = { Text("Save Edited Copy", color = Color.White) },
                            onClick = {
                                showOverflowMenu = false
                                activeEditBitmap?.let { bmp ->
                                    viewModel.saveStudioBitmap(bmp, uiState.saveFormat) {}
                                }
                            }
                        )
                    }
                }
            }
        }

        val active = selectedItem
        if (showGridView || active == null) {
            if (uiState.galleryItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Compare,
                            contentDescription = null,
                            tint = AmberPro,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = "No LuminaPro Captures Yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Snap a photo, record Pro video/audio, or import a photo for Before/After comparison.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AmberPro, contentColor = Color.Black),
                            modifier = Modifier.testTag("import_photo_button")
                        ) {
                            Text("Import Photo via Photo Picker")
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Captures (${uiState.galleryItems.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        TextButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("import_photo_button")
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = AmberPro, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import", color = AmberPro)
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 108.dp),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(uiState.galleryItems, key = { it.uri.toString() }) { item ->
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ObsidianSurfaceVariant)
                                    .border(
                                        width = if (item.uri == selectedItem?.uri) 2.dp else 1.dp,
                                        color = if (item.uri == selectedItem?.uri) AmberPro else OutlineSubtle,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        selectedItem = item
                                        showGridView = false
                                    }
                            ) {
                                AsyncImage(
                                    model = item.uri,
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (item.isVideo) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayCircleFilled,
                                        contentDescription = "Video",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(34.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            MediaStudioDetailView(
                item = active,
                viewModel = viewModel,
                onEditedBitmapChanged = { activeEditBitmap = it },
                onDeleted = {
                    val remaining = uiState.galleryItems.filter { it.uri != active.uri }
                    selectedItem = remaining.firstOrNull()
                    if (selectedItem == null) showGridView = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}

@Composable
private fun MediaStudioDetailView(
    item: MediaItem,
    viewModel: CameraViewModel,
    onEditedBitmapChanged: (Bitmap?) -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var exifInfo by remember(item.uri) { mutableStateOf<ExifInfo?>(null) }
    var showExifDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(item.uri) {
        exifInfo = viewModel.loadExif(item)
    }

    if (item.isVideo) {
        Column(
            modifier = modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(item.uri)
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                start()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            ExifSummaryCard(exifInfo = exifInfo, onClick = { showExifDialog = true })

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomTextIconButton("Share", Icons.Filled.Share, Color.White) {
                    viewModel.shareMediaItem(item)
                }
                BottomTextIconButton("Delete", Icons.Filled.DeleteOutline, SignalRed) {
                    showDeleteConfirm = true
                }
            }
        }
    } else {
        var originalBitmap by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
        var editedBitmap by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
        var selectedTool by remember { mutableStateOf(StudioTool.CROP) }
        var showToolControls by remember { mutableStateOf(false) }
        var selectedPreset by remember { mutableStateOf(ColorPreset.NATURAL) }
        var autoEnhance by remember { mutableStateOf(true) }
        var includeDateStamp by remember { mutableStateOf(uiState.dateStampEnabled) }
        var rotateCount by remember { mutableIntStateOf(0) }
        var straightenDeg by remember { mutableFloatStateOf(0f) }
        var cropRatio by remember { mutableStateOf<Float?>(null) }
        var sliderFraction by remember { mutableFloatStateOf(0.5f) }
        var isRendering by remember { mutableStateOf(false) }

        LaunchedEffect(item.uri) {
            originalBitmap = viewModel.loadStudioBitmap(item.uri)
            editedBitmap = originalBitmap
        }

        LaunchedEffect(originalBitmap, selectedPreset, autoEnhance, includeDateStamp, rotateCount, straightenDeg, cropRatio) {
            val base = originalBitmap ?: return@LaunchedEffect
            isRendering = true
            val rendered = withContext(Dispatchers.Default) {
                val rotated = ImageEnhancer.rotateAndStraighten(base, rotateCount, straightenDeg)
                val cropped = ImageEnhancer.cropRatio(rotated, cropRatio)
                if (cropped !== rotated && rotated !== base) rotated.recycle()
                val processed = ImageEnhancer.processCapture(
                    context = context,
                    source = cropped,
                    preset = selectedPreset,
                    autoEnhance = autoEnhance,
                    smartHdr = autoEnhance,
                    nightBoost = false,
                    documentCrisp = false,
                    beautyStrength = 0,
                    portraitBokehStrength = 0,
                    applyPortraitSegmentation = false,
                    includeDateStamp = includeDateStamp,
                    burnPermanentWatermark = true
                )
                if (processed !== cropped && cropped !== base) cropped.recycle()
                processed
            }
            editedBitmap = rendered
            onEditedBitmapChanged(rendered)
            isRendering = false
        }

        Column(
            modifier = modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Before/After Split Comparison Stage (Mockup #3)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianCard)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                val orig = originalBitmap
                val edit = editedBitmap
                if (orig == null || edit == null) {
                    CircularProgressIndicator(color = AmberPro)
                } else {
                    BeforeAfterComparisonStage(
                        original = orig,
                        enhanced = edit,
                        fraction = sliderFraction,
                        onFractionChange = { sliderFraction = it },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (isRendering) {
                    CircularProgressIndicator(
                        color = AmberPro,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(28.dp),
                        strokeWidth = 2.5.dp
                    )
                }

                // Permanent watermark reminder (zero background, native camera style)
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
                        .padding(12.dp)
                )
            }

            // 2. EXIF Information > Card (Mockup #3)
            ExifSummaryCard(exifInfo = exifInfo, onClick = { showExifDialog = true })

            // Contextual Inline Tool Controls
            AnimatedVisibility(visible = showToolControls) {
                when (selectedTool) {
                    StudioTool.CROP -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianCard)
                                .border(1.dp, OutlineSubtle, RoundedCornerShape(14.dp))
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                null to "Original",
                                1f to "1:1",
                                3f / 4f to "4:3",
                                9f / 16f to "16:9"
                            ).forEach { (ratio, label) ->
                                val active = cropRatio == ratio
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) Color.Black else Color.White,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) AmberPro else ObsidianSurfaceVariant)
                                        .clickable { cropRatio = ratio }
                                        .padding(vertical = 8.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                    StudioTool.ROTATE -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianCard)
                                .border(1.dp, OutlineSubtle, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Rotation: ${(rotateCount % 4) * 90}°", style = MonoTelemetryStyle, color = Color.White)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "+90°",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.Black,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AmberPro)
                                        .clickable { rotateCount = (rotateCount + 1) % 4 }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                                Text(
                                    text = "Reset",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ObsidianSurfaceVariant)
                                        .clickable { rotateCount = 0; straightenDeg = 0f }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    StudioTool.ADJUST -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianCard)
                                .border(1.dp, OutlineSubtle, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Straighten", style = MaterialTheme.typography.labelMedium, color = Color.White, modifier = Modifier.width(74.dp))
                                Slider(
                                    value = straightenDeg,
                                    onValueChange = { straightenDeg = it },
                                    valueRange = -15f..15f,
                                    colors = SliderDefaults.colors(thumbColor = AmberPro, activeTrackColor = AmberPro),
                                    modifier = Modifier.weight(1f).height(24.dp)
                                )
                                Text(String.format(Locale.US, "%+.0f°", straightenDeg), style = MonoTelemetryStyle, color = AmberPro)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ToggleStudioPill("Auto-Enhance", autoEnhance) { autoEnhance = !autoEnhance }
                                ToggleStudioPill("Date Stamp", includeDateStamp) { includeDateStamp = !includeDateStamp }
                            }
                        }
                    }
                    StudioTool.FILTERS -> {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianCard)
                                .border(1.dp, OutlineSubtle, RoundedCornerShape(14.dp))
                                .padding(8.dp)
                        ) {
                            items(ColorPreset.entries) { preset ->
                                val active = preset == selectedPreset
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) Color.Black else Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) AmberPro else ObsidianSurfaceVariant)
                                        .clickable { selectedPreset = preset }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. 4-Button Tool Row: Crop | Rotate | Adjust | Filters (Mockup #3)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StudioToolTab(
                    label = "Crop",
                    icon = Icons.Filled.Crop,
                    selected = selectedTool == StudioTool.CROP && showToolControls,
                    onClick = {
                        if (selectedTool == StudioTool.CROP) showToolControls = !showToolControls
                        else { selectedTool = StudioTool.CROP; showToolControls = true }
                    },
                    modifier = Modifier.weight(1f)
                )
                StudioToolTab(
                    label = "Rotate",
                    icon = Icons.Filled.RotateRight,
                    selected = selectedTool == StudioTool.ROTATE && showToolControls,
                    onClick = {
                        rotateCount = (rotateCount + 1) % 4
                        selectedTool = StudioTool.ROTATE
                        showToolControls = true
                    },
                    modifier = Modifier.weight(1f)
                )
                StudioToolTab(
                    label = "Adjust",
                    icon = Icons.Filled.Tune,
                    selected = selectedTool == StudioTool.ADJUST && showToolControls,
                    onClick = {
                        if (selectedTool == StudioTool.ADJUST) showToolControls = !showToolControls
                        else { selectedTool = StudioTool.ADJUST; showToolControls = true }
                    },
                    modifier = Modifier.weight(1f)
                )
                StudioToolTab(
                    label = "Filters",
                    icon = Icons.Filled.FilterVintage,
                    selected = selectedTool == StudioTool.FILTERS && showToolControls,
                    onClick = {
                        if (selectedTool == StudioTool.FILTERS) showToolControls = !showToolControls
                        else { selectedTool = StudioTool.FILTERS; showToolControls = true }
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // 4. Bottom Action Row: Share | Save Copy | Delete (Mockup #3)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomTextIconButton("Share", Icons.Filled.Share, Color.White) {
                    editedBitmap?.let { bmp -> viewModel.shareStudioBitmap(bmp) }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(AmberPro)
                        .clickable {
                            editedBitmap?.let { bmp ->
                                viewModel.saveStudioBitmap(bmp, uiState.saveFormat) {}
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                        .testTag("studio_save_copy_button")
                ) {
                    Text(
                        text = "Save Copy",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }

                BottomTextIconButton("Delete", Icons.Filled.DeleteOutline, Color.White) {
                    showDeleteConfirm = true
                }
            }
        }
    }

    if (showExifDialog && exifInfo != null) {
        val info = exifInfo!!
        AlertDialog(
            onDismissRequest = { showExifDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("EXIF & Media Telemetry", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExifRow("Device", info.model)
                    ExifRow("Resolution", info.resolution)
                    ExifRow("Format", info.format)
                    ExifRow("ISO", info.iso)
                    ExifRow("Shutter", info.shutterSpeed)
                    ExifRow("Aperture", info.aperture)
                    ExifRow("Focal Length", info.focalLength)
                    ExifRow("File Size", info.fileSize)
                    ExifRow("Date", info.dateTime)
                }
            },
            confirmButton = {
                TextButton(onClick = { showExifDialog = false }) {
                    Text("Close", color = AmberPro)
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = ObsidianSurface,
            title = { Text("Delete Media?", color = Color.White) },
            text = { Text("Remove ${item.displayName} from device gallery?", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteGalleryItem(item, onDone = onDeleted)
                }) {
                    Text("Delete", color = SignalRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = Color.White)
                }
            }
        )
    }
}

@Composable
private fun ExifSummaryCard(
    exifInfo: ExifInfo?,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCard)
            .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("studio_exif_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                Icon(Icons.Filled.Image, contentDescription = null, tint = AmberPro, modifier = Modifier.size(18.dp))
                Text("EXIF Information", style = MaterialTheme.typography.titleSmall, color = Color.White)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Full EXIF", tint = AmberPro)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ExifMetricColumn("ISO", exifInfo?.iso ?: "100", Modifier.weight(0.7f))
            ExifMetricColumn("Shutter", exifInfo?.shutterSpeed ?: "1/200 s", Modifier.weight(0.95f))
            ExifMetricColumn("Resolution", exifInfo?.resolution ?: "--", Modifier.weight(1.2f))
            ExifMetricColumn("Date", exifInfo?.dateTime?.substringBefore(" ") ?: "--", Modifier.weight(1.1f))
        }
    }
}

@Composable
private fun ExifMetricColumn(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StudioToolTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) ObsidianCard else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) OutlineSubtle else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) AmberPro else Color.White,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) AmberPro else TextSecondary
        )
    }
}

@Composable
private fun BottomTextIconButton(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = tint)
    }
}

@Composable
private fun ToggleStudioPill(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (active) Color.Black else Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) AmberPro else ObsidianSurfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
private fun BeforeAfterComparisonStage(
    original: Bitmap,
    enhanced: Bitmap,
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier.pointerInput(Unit) {
            detectHorizontalDragGestures { change, _ ->
                change.consume()
                val next = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                onFractionChange(next)
            }
        }
    ) {
        val density = LocalDensity.current
        val containerWidth = maxWidth
        val widthPx = with(density) { containerWidth.toPx() }
        val splitX = (widthPx * fraction).roundToInt()

        Image(
            bitmap = enhanced.asImageBitmap(),
            contentDescription = "After Enhanced",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(with(density) { splitX.toDp() })
                .clipToBounds()
        ) {
            Image(
                bitmap = original.asImageBitmap(),
                contentDescription = "Before Original",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .requiredWidth(containerWidth)
                    .fillMaxHeight()
            )
        }

        // Amber Vertical Divider + < > Circle Handle (Mockup #3)
        Box(
            modifier = Modifier
                .offset { IntOffset(splitX - 1, 0) }
                .width(2.dp)
                .fillMaxHeight()
                .background(AmberPro)
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(splitX - 18, 0) }
                .align(Alignment.CenterStart)
                .size(36.dp)
                .clip(CircleShape)
                .background(AmberPro),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "< >",
                style = MonoTelemetryStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = Color.Black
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
    }
}

@Composable
private fun ExifRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(value, style = MonoTelemetryStyle, color = Color.White)
    }
}
