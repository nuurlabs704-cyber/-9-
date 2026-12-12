package com.example.viewmodel

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.camera2.CaptureRequest
import android.media.CamcorderProfile
import android.media.MediaActionSound
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.camera.AudioLevelMonitor
import com.example.camera.CleanVoiceAudioPostProcessor
import com.example.camera.FallbackVideoMp4Recorder
import com.example.camera.FrameTelemetryAnalyzer
import com.example.camera.HardwareAuditHelper
import com.example.camera.ProVideoEffectsProcessor
import com.example.camera.SensorTelemetryManager
import com.example.camera.TimeLapseEncoder
import com.example.data.PresetPreferencesRepository
import com.example.imaging.ImageEnhancer
import com.example.imaging.MediaGalleryRepository
import com.example.imaging.WatermarkRenderer
import com.example.model.AspectRatioOption
import com.example.model.CameraPresetConfig
import com.example.model.CameraUiState
import com.example.model.CaptureMode
import com.example.model.ColorPreset
import com.example.model.CustomPresetSlot
import com.example.model.ExifInfo
import com.example.model.FlashMode
import com.example.model.FocusTapPoint
import com.example.model.GridMode
import com.example.model.IntervalOption
import com.example.model.MediaItem
import com.example.model.PrimaryTab
import com.example.model.ProFeatureItem
import com.example.model.RingLightMode
import com.example.model.SaveFormat
import com.example.model.TelemetryData
import com.example.model.TimeLapseSpeed
import com.example.model.TimerOption
import com.example.model.VideoQualityOption
import com.example.model.WhiteBalancePreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.log10
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefsRepo = PresetPreferencesRepository(appContext)
    private val sensorManager = SensorTelemetryManager(appContext)
    private val audioMonitor = AudioLevelMonitor(appContext)
    private val videoEffectsProcessor = ProVideoEffectsProcessor(appContext)
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val mediaActionSound = MediaActionSound().apply {
        load(MediaActionSound.SHUTTER_CLICK)
        load(MediaActionSound.START_VIDEO_RECORDING)
        load(MediaActionSound.STOP_VIDEO_RECORDING)
    }

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val _telemetry = MutableStateFlow(TelemetryData())
    val telemetry: StateFlow<TelemetryData> = _telemetry.asStateFlow()

    private var cameraProvider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null
    private var previewUseCase: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var previewViewRef: PreviewView? = null
    private var lifecycleOwnerRef: LifecycleOwner? = null

    private var timerJob: Job? = null
    private var intervalJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var timeLapseJob: Job? = null
    private var bannerJob: Job? = null
    private var burstJob: Job? = null
    private var timeLapseEncoder: TimeLapseEncoder? = null
    private var fallbackRecorder: FallbackVideoMp4Recorder? = null
    private var fallbackRecordJob: Job? = null
    private var lastSmileTriggerMs = 0L
    private var useVideoEffectPipeline = true
    private var useCameraXVideoCapture = false
    private val supportedVideoQualitiesCache = mutableMapOf<Int, List<Quality>>()
    private val sessionExtraUris = mutableListOf<Uri>()

    private val telemetryAnalyzer = FrameTelemetryAnalyzer(
        isSmileDetectionActive = {
            val s = _uiState.value
            s.smileShutterEnabled && !s.isRecording && !s.isTimeLapseRecording && !s.isProcessingCapture
        },
        isTelemetryNeeded = {
            val s = _uiState.value
            s.histogramEnabled || s.zebraEnabled || s.autoVideoLightColorEnabled
        },
        onResult = { result ->
            videoEffectsProcessor.lightBalance = result.autoLightBalance
            videoEffectsProcessor.autoBalanceEnabled = _uiState.value.autoVideoLightColorEnabled
            videoEffectsProcessor.colorPreset = _uiState.value.colorPreset

            val smiling = result.smileProbability >= 0.72f
            _telemetry.update {
                it.copy(
                    histogramBins = result.histogramBins,
                    avgLuminance = result.avgLuminance,
                    overexposedPercent = result.overexposedPercent,
                    zebraZones = result.zebraZones,
                    smileProbability = result.smileProbability,
                    smileDetected = smiling,
                    detectedFaceCount = result.detectedFaceCount,
                    autoLightBalance = result.autoLightBalance
                )
            }
            if (smiling && _uiState.value.smileShutterEnabled) {
                val now = System.currentTimeMillis()
                if (now - lastSmileTriggerMs > 2800L) {
                    lastSmileTriggerMs = now
                    viewModelScope.launch(Dispatchers.Main) {
                        onShutterClick()
                    }
                }
            }
        }
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val audit = HardwareAuditHelper.collectAudit(appContext)
            _uiState.update { it.copy(hardwareAudit = audit) }
        }
        viewModelScope.launch {
            val stored = prefsRepo.preferencesFlow.first()
            _uiState.update { state ->
                state.copy(
                    selfieMirrorEnabled = stored.selfieMirror,
                    silentShutter = stored.silentShutter,
                    hapticsEnabled = stored.hapticsEnabled,
                    saveFormat = stored.saveFormat,
                    dateStampEnabled = stored.dateStampEnabled,
                    autoEnhanceEnabled = stored.autoEnhance,
                    smartHdrEnabled = stored.smartHdr,
                    c1Config = stored.c1 ?: state.c1Config,
                    c2Config = stored.c2 ?: state.c2Config,
                    c3Config = stored.c3 ?: state.c3Config
                )
            }
            refreshGallery()
        }
        viewModelScope.launch {
            sensorManager.observeLevel().collect { level ->
                _telemetry.update {
                    it.copy(
                        rollDegrees = level.rollDegrees,
                        pitchDegrees = level.pitchDegrees,
                        isLevel = level.isLevel
                    )
                }
            }
        }
        viewModelScope.launch {
            audioMonitor.dbLevel.collect { db ->
                if (_uiState.value.mode == CaptureMode.VIDEO && !_uiState.value.isRecording) {
                    _telemetry.update { prev ->
                        prev.copy(
                            audioDb = db,
                            audioPeakDb = maxOf(db, prev.audioPeakDb - 0.6f)
                        )
                    }
                }
            }
        }
    }

    fun bindCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        lifecycleOwnerRef = lifecycleOwner
        previewViewRef = previewView
        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener({
            cameraProvider = future.get()
            rebindUseCases()
        }, ContextCompat.getMainExecutor(appContext))
    }

    private fun rebindUseCases() {
        val provider = cameraProvider ?: return
        val lifecycleOwner = lifecycleOwnerRef ?: return
        val previewView = previewViewRef ?: return
        val state = _uiState.value

        val lensFacing = if (state.isFrontCamera) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()

        val aspectStrategy = when (state.aspectRatio) {
            AspectRatioOption.RATIO_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            else -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        }
        val resolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(aspectStrategy)
            .build()

        val preview = Preview.Builder()
            .setResolutionSelector(resolutionSelector)
            .build().apply {
                surfaceProvider = previewView.surfaceProvider
            }

        previewUseCase = preview

        try {
            provider.unbindAll()

            if (state.mode == CaptureMode.VIDEO) {
                val supportedQualities = resolveSupportedVideoQualities(provider, selector, lensFacing)
                if (supportedQualities.isNotEmpty()) {
                    val preferred = if (state.videoQuality == VideoQualityOption.HD) Quality.HD else Quality.SD
                    val chosenQuality = when {
                        supportedQualities.contains(preferred) -> preferred
                        supportedQualities.contains(Quality.SD) -> Quality.SD
                        else -> supportedQualities.first()
                    }
                    val qualitySelector = QualitySelector.from(
                        chosenQuality,
                        FallbackStrategy.lowerQualityOrHigherThan(chosenQuality)
                    )
                    val recorder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                        .setTargetVideoEncodingBitRate(
                            if (state.videoQuality == VideoQualityOption.HD) 10_000_000 else 4_500_000
                        )
                        .build()
                    val vidCapture = VideoCapture.withOutput(recorder)
                    val imgAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build().apply {
                            setAnalyzer(cameraExecutor, telemetryAnalyzer)
                        }

                    videoCapture = vidCapture
                    imageCapture = null
                    imageAnalysis = imgAnalysis

                    val bound = bindVideoWithFallbacks(provider, lifecycleOwner, selector, preview, vidCapture, imgAnalysis)
                    if (bound != null) {
                        useCameraXVideoCapture = true
                        activeCamera = bound
                    } else {
                        supportedVideoQualitiesCache[lensFacing] = emptyList()
                        useCameraXVideoCapture = false
                        bindPhotoPipelineForFallbackVideo(provider, lifecycleOwner, selector, preview, resolutionSelector, state.flashMode)
                    }
                } else {
                    useCameraXVideoCapture = false
                    bindPhotoPipelineForFallbackVideo(provider, lifecycleOwner, selector, preview, resolutionSelector, state.flashMode)
                }
                audioMonitor.startMonitoring(viewModelScope, state.isMicMuted)
            } else {
                audioMonitor.stopMonitoring()
                useCameraXVideoCapture = false
                val imgCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setResolutionSelector(resolutionSelector)
                    .setFlashMode(mapCameraXFlashMode(state.flashMode))
                    .build()

                val imgAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build().apply {
                        setAnalyzer(cameraExecutor, telemetryAnalyzer)
                    }

                imageCapture = imgCapture
                imageAnalysis = imgAnalysis
                videoCapture = null

                activeCamera = runCatching {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imgCapture,
                        imgAnalysis
                    )
                }.getOrElse {
                    provider.unbindAll()
                    imageAnalysis = null
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, imgCapture)
                }
            }

            syncCameraHardwareState()
        } catch (_: Exception) {
            runCatching {
                provider.unbindAll()
                val imgCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .build()
                imageCapture = imgCapture
                videoCapture = null
                useCameraXVideoCapture = false
                activeCamera = provider.bindToLifecycle(lifecycleOwner, selector, preview, imgCapture)
                syncCameraHardwareState()
            }
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun resolveSupportedVideoQualities(
        provider: ProcessCameraProvider,
        selector: CameraSelector,
        lensFacing: Int
    ): List<Quality> {
        supportedVideoQualitiesCache[lensFacing]?.let { return it }

        val camInfo = runCatching {
            selector.filter(provider.availableCameraInfos).firstOrNull()
        }.getOrNull()
        if (camInfo == null) {
            supportedVideoQualitiesCache[lensFacing] = emptyList()
            return emptyList()
        }

        val hasProfiles = runCatching {
            val camIdStr = Camera2CameraInfo.from(camInfo).cameraId
            val camId = camIdStr.toIntOrNull()
            val stdQualities = intArrayOf(
                CamcorderProfile.QUALITY_HIGH,
                CamcorderProfile.QUALITY_1080P,
                CamcorderProfile.QUALITY_720P,
                CamcorderProfile.QUALITY_480P,
                CamcorderProfile.QUALITY_LOW
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                stdQualities.any { q ->
                    val profiles = CamcorderProfile.getAll(camIdStr, q)
                    profiles != null && profiles.videoProfiles.isNotEmpty()
                }
            } else if (camId != null) {
                stdQualities.any { q ->
                    @Suppress("DEPRECATION")
                    CamcorderProfile.hasProfile(camId, q)
                }
            } else {
                false
            }
        }.getOrDefault(false)

        if (!hasProfiles) {
            supportedVideoQualitiesCache[lensFacing] = emptyList()
            return emptyList()
        }

        val qualities = runCatching {
            Recorder.getVideoCapabilities(camInfo).getSupportedQualities(DynamicRange.SDR)
        }.getOrDefault(emptyList())

        supportedVideoQualitiesCache[lensFacing] = qualities
        return qualities
    }

    private fun bindPhotoPipelineForFallbackVideo(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        selector: CameraSelector,
        preview: Preview,
        resolutionSelector: ResolutionSelector,
        flashMode: FlashMode
    ) {
        provider.unbindAll()
        val imgCapture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(resolutionSelector)
            .setFlashMode(mapCameraXFlashMode(flashMode))
            .build()
        val imgAnalysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build().apply {
                setAnalyzer(cameraExecutor, telemetryAnalyzer)
            }
        videoCapture = null
        imageCapture = imgCapture
        imageAnalysis = imgAnalysis
        activeCamera = runCatching {
            provider.bindToLifecycle(lifecycleOwner, selector, preview, imgCapture, imgAnalysis)
        }.getOrElse {
            provider.unbindAll()
            imageAnalysis = null
            provider.bindToLifecycle(lifecycleOwner, selector, preview, imgCapture)
        }
    }

    private fun bindVideoWithFallbacks(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        selector: CameraSelector,
        preview: Preview,
        vidCapture: VideoCapture<Recorder>,
        imgAnalysis: ImageAnalysis
    ): Camera? {
        if (useVideoEffectPipeline) {
            val effect = videoEffectsProcessor.createCameraEffect {
                useVideoEffectPipeline = false
            }
            // Tier 1: Preview + VideoCapture + ImageAnalysis + Auto Light/Color/Watermark Effect
            runCatching {
                val group = UseCaseGroup.Builder()
                    .addUseCase(preview)
                    .addUseCase(vidCapture)
                    .addUseCase(imgAnalysis)
                    .addEffect(effect)
                    .build()
                return provider.bindToLifecycle(lifecycleOwner, selector, group)
            }
            // Tier 2: Preview + VideoCapture + Effect
            runCatching {
                provider.unbindAll()
                val group = UseCaseGroup.Builder()
                    .addUseCase(preview)
                    .addUseCase(vidCapture)
                    .addEffect(effect)
                    .build()
                return provider.bindToLifecycle(lifecycleOwner, selector, group)
            }
            useVideoEffectPipeline = false
        }
        // Tier 3: Standard Preview + VideoCapture
        return runCatching {
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, selector, preview, vidCapture)
        }.getOrNull()
    }

    private fun syncCameraHardwareState() {
        val cam = activeCamera ?: return
        val info = cam.cameraInfo
        val zoomState = info.zoomState.value
        val expState = info.exposureState

        val minZoom = zoomState?.minZoomRatio ?: 1f
        val maxZoom = zoomState?.maxZoomRatio ?: 4f
        val expRange = if (expState.isExposureCompensationSupported) {
            expState.exposureCompensationRange.lower..expState.exposureCompensationRange.upper
        } else {
            -4..4
        }
        val stepEv = if (expState.isExposureCompensationSupported) {
            expState.exposureCompensationStep.toFloat()
        } else {
            0.5f
        }

        _uiState.update { state ->
            val clampedZoom = state.zoomRatio.coerceIn(minZoom, maxZoom)
            val clampedExp = state.exposureIndex.coerceIn(expRange.first, expRange.last)
            state.copy(
                zoomRatio = clampedZoom,
                exposureIndex = clampedExp,
                hardwareAudit = state.hardwareAudit.copy(
                    minZoomRatio = minZoom,
                    maxZoomRatio = maxZoom,
                    exposureRange = expRange,
                    exposureStepEv = stepEv
                )
            )
        }

        val current = _uiState.value
        cam.cameraControl.setZoomRatio(current.zoomRatio)
        if (expState.isExposureCompensationSupported) {
            cam.cameraControl.setExposureCompensationIndex(current.exposureIndex)
        }
        cam.cameraControl.enableTorch(current.flashMode == FlashMode.TORCH && !current.isFrontCamera)
        applyCamera2ManualOptions()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyCamera2ManualOptions() {
        val cam = activeCamera ?: return
        val state = _uiState.value
        runCatching {
            val c2Control = Camera2CameraControl.from(cam.cameraControl)
            val builder = CaptureRequestOptions.Builder()

            val awbMode = when (state.whiteBalance) {
                WhiteBalancePreset.AUTO -> CaptureRequest.CONTROL_AWB_MODE_AUTO
                WhiteBalancePreset.DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
                WhiteBalancePreset.CLOUDY -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
                WhiteBalancePreset.TUNGSTEN -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
                WhiteBalancePreset.FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
            }
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, awbMode)
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, state.aeAfLocked)

            if (state.mode == CaptureMode.PRO && state.hardwareAudit.supportsManualSensor) {
                val iso = state.selectedIso
                val shutterNs = parseShutterNs(state.selectedShutterLabel)
                if (iso != null || shutterNs != null) {
                    builder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_MODE,
                        CaptureRequest.CONTROL_AE_MODE_OFF
                    )
                    iso?.let {
                        val clamped = it.coerceIn(state.hardwareAudit.isoRange.first, state.hardwareAudit.isoRange.last)
                        builder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, clamped)
                    }
                    shutterNs?.let {
                        builder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, it)
                    }
                } else {
                    builder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_MODE,
                        CaptureRequest.CONTROL_AE_MODE_ON
                    )
                }
            }
            c2Control.setCaptureRequestOptions(builder.build())
        }
    }

    private fun parseShutterNs(label: String): Long? {
        return when (label) {
            "1/8000" -> 125_000L
            "1/1000" -> 1_000_000L
            "1/500" -> 2_000_000L
            "1/250" -> 4_000_000L
            "1/125" -> 8_000_000L
            "1/60" -> 16_666_666L
            "1/30" -> 33_333_333L
            "1/15" -> 66_666_666L
            else -> null
        }
    }

    private fun mapCameraXFlashMode(mode: FlashMode): Int {
        return when (mode) {
            FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
            FlashMode.ON -> ImageCapture.FLASH_MODE_ON
            FlashMode.OFF, FlashMode.TORCH -> ImageCapture.FLASH_MODE_OFF
        }
    }

    fun selectPrimaryTab(tab: PrimaryTab) {
        if (_uiState.value.isRecording || _uiState.value.isTimeLapseRecording) return
        val targetMode = when (tab) {
            PrimaryTab.PHOTO -> CaptureMode.PHOTO
            PrimaryTab.PRO -> CaptureMode.PRO
            PrimaryTab.VIDEO -> if (_uiState.value.timeLapseSpeed != TimeLapseSpeed.OFF) {
                CaptureMode.TIMELAPSE
            } else {
                CaptureMode.VIDEO
            }
            PrimaryTab.STUDIO -> _uiState.value.mode
        }
        val prevMode = _uiState.value.mode
        _uiState.update {
            it.copy(
                primaryTab = tab,
                mode = targetMode,
                activeCustomSlot = null
            )
        }
        triggerHaptic(light = true)
        if (tab != PrimaryTab.STUDIO && (prevMode == CaptureMode.VIDEO || targetMode == CaptureMode.VIDEO)) {
            rebindUseCases()
        }
    }

    fun selectMode(mode: CaptureMode) {
        if (_uiState.value.isRecording || _uiState.value.isTimeLapseRecording) return
        stopIntervalometer()
        val prevMode = _uiState.value.mode
        val tab = when (mode) {
            CaptureMode.PRO -> PrimaryTab.PRO
            CaptureMode.VIDEO, CaptureMode.TIMELAPSE -> PrimaryTab.VIDEO
            else -> PrimaryTab.PHOTO
        }
        _uiState.update {
            it.copy(
                primaryTab = tab,
                mode = mode,
                nightBoostEnabled = mode == CaptureMode.NIGHT,
                activeCustomSlot = null,
                isIntervalActive = false
            )
        }
        triggerHaptic(light = true)
        if (prevMode == CaptureMode.VIDEO || mode == CaptureMode.VIDEO) {
            rebindUseCases()
        }
    }

    fun toggleCameraFacing() {
        if (_uiState.value.isRecording || _uiState.value.isTimeLapseRecording) return
        stopIntervalometer()
        _uiState.update {
            it.copy(
                isFrontCamera = !it.isFrontCamera,
                aeAfLocked = false,
                focusPoint = null,
                zoomRatio = 1f,
                flashMode = if (!it.isFrontCamera && it.flashMode == FlashMode.TORCH) FlashMode.OFF else it.flashMode
            )
        }
        triggerHaptic()
        rebindUseCases()
    }

    fun toggleSelfieMirror() {
        val next = !_uiState.value.selfieMirrorEnabled
        _uiState.update { it.copy(selfieMirrorEnabled = next) }
        viewModelScope.launch { prefsRepo.updateSettings(selfieMirror = next) }
        triggerHaptic(light = true)
        showBanner(if (next) "Selfie Mirror ON" else "Selfie Mirror OFF")
    }

    fun cycleFlashMode() {
        val order = if (_uiState.value.isFrontCamera) {
            listOf(FlashMode.OFF, FlashMode.AUTO, FlashMode.ON)
        } else {
            FlashMode.entries
        }
        val curr = _uiState.value.flashMode
        val next = order[(order.indexOf(curr) + 1) % order.size]
        _uiState.update { it.copy(flashMode = next) }
        imageCapture?.flashMode = mapCameraXFlashMode(next)
        activeCamera?.cameraControl?.enableTorch(next == FlashMode.TORCH && !_uiState.value.isFrontCamera)
        triggerHaptic(light = true)
    }

    fun toggleTorchForVideo() {
        if (_uiState.value.isFrontCamera) return
        val next = if (_uiState.value.flashMode == FlashMode.TORCH) FlashMode.OFF else FlashMode.TORCH
        _uiState.update { it.copy(flashMode = next) }
        activeCamera?.cameraControl?.enableTorch(next == FlashMode.TORCH)
        triggerHaptic(light = true)
    }

    fun setZoomRatio(zoom: Float) {
        val audit = _uiState.value.hardwareAudit
        val clamped = zoom.coerceIn(audit.minZoomRatio, audit.maxZoomRatio)
        _uiState.update { it.copy(zoomRatio = clamped) }
        activeCamera?.cameraControl?.setZoomRatio(clamped)
    }

    fun cycleZoomStep() {
        val maxZ = _uiState.value.hardwareAudit.maxZoomRatio
        val curr = _uiState.value.zoomRatio
        val next = when {
            curr < 1.8f && maxZ >= 2f -> 2.0f
            curr < 2.8f && maxZ >= 3f -> 3.0f
            else -> 1.0f
        }
        setZoomRatio(next)
        triggerHaptic(light = true)
    }

    fun scaleZoomBy(scaleFactor: Float) {
        setZoomRatio(_uiState.value.zoomRatio * scaleFactor)
    }

    fun cycleTimer() {
        val entries = TimerOption.entries
        val next = entries[(entries.indexOf(_uiState.value.timerOption) + 1) % entries.size]
        _uiState.update { it.copy(timerOption = next) }
        triggerHaptic(light = true)
    }

    fun cycleAspectRatio() {
        val entries = AspectRatioOption.entries
        val next = entries[(entries.indexOf(_uiState.value.aspectRatio) + 1) % entries.size]
        _uiState.update { it.copy(aspectRatio = next) }
        triggerHaptic(light = true)
        rebindUseCases()
    }

    fun cycleSaveFormat() {
        val next = if (_uiState.value.saveFormat == SaveFormat.JPEG_100) SaveFormat.LOSSLESS_PNG else SaveFormat.JPEG_100
        setSaveFormat(next)
    }

    fun setSaveFormat(format: SaveFormat) {
        _uiState.update { it.copy(saveFormat = format) }
        viewModelScope.launch { prefsRepo.updateSettings(saveFormat = format) }
        triggerHaptic(light = true)
    }

    fun toggleSilentShutter() {
        val next = !_uiState.value.silentShutter
        _uiState.update { it.copy(silentShutter = next) }
        viewModelScope.launch { prefsRepo.updateSettings(silentShutter = next) }
    }

    fun toggleHaptics() {
        val next = !_uiState.value.hapticsEnabled
        _uiState.update { it.copy(hapticsEnabled = next) }
        viewModelScope.launch { prefsRepo.updateSettings(hapticsEnabled = next) }
    }

    fun toggleAutoEnhance() {
        val next = !_uiState.value.autoEnhanceEnabled
        _uiState.update { it.copy(autoEnhanceEnabled = next) }
        viewModelScope.launch { prefsRepo.updateSettings(autoEnhance = next) }
        triggerHaptic(light = true)
    }

    fun toggleNightBoost() {
        val next = !_uiState.value.nightBoostEnabled
        _uiState.update {
            it.copy(
                nightBoostEnabled = next,
                mode = if (next) CaptureMode.NIGHT else CaptureMode.PHOTO
            )
        }
        triggerHaptic(light = true)
    }

    fun toggleSmartHdr() {
        val next = !_uiState.value.smartHdrEnabled
        _uiState.update { it.copy(smartHdrEnabled = next) }
        viewModelScope.launch { prefsRepo.updateSettings(smartHdr = next) }
        triggerHaptic(light = true)
    }

    fun toggleMultiFrameStack() {
        val next = !_uiState.value.multiFrameStackEnabled
        _uiState.update { it.copy(multiFrameStackEnabled = next) }
        triggerHaptic(light = true)
        showBanner(if (next) "3-Frame HD Stacking ON" else "Single-Frame Capture")
    }

    fun setBeautyStrength(value: Int) {
        _uiState.update { it.copy(beautyStrength = value.coerceIn(0, 100)) }
    }

    fun setBokehStrength(value: Int) {
        val v = value.coerceIn(0, 100)
        _uiState.update {
            it.copy(
                bokehStrength = v,
                mode = if (v > 0 && it.mode == CaptureMode.PHOTO) CaptureMode.PORTRAIT else it.mode
            )
        }
    }

    fun selectColorPreset(preset: ColorPreset) {
        _uiState.update { it.copy(colorPreset = preset) }
        videoEffectsProcessor.colorPreset = preset
        triggerHaptic(light = true)
    }

    fun cycleRingLight() {
        val entries = RingLightMode.entries
        val next = entries[(entries.indexOf(_uiState.value.ringLightMode) + 1) % entries.size]
        _uiState.update { it.copy(ringLightMode = next) }
        triggerHaptic(light = true)
    }

    fun toggleSmileShutter() {
        val next = !_uiState.value.smileShutterEnabled
        _uiState.update { it.copy(smileShutterEnabled = next) }
        triggerHaptic(light = true)
        showBanner(if (next) "Smile Shutter Armed" else "Smile Shutter Off")
    }

    fun cycleGridMode() {
        val entries = GridMode.entries
        val next = entries[(entries.indexOf(_uiState.value.gridMode) + 1) % entries.size]
        _uiState.update { it.copy(gridMode = next) }
        triggerHaptic(light = true)
    }

    fun toggleSpiritLevel() {
        _uiState.update { it.copy(spiritLevelEnabled = !it.spiritLevelEnabled) }
    }

    fun toggleHistogram() {
        _uiState.update { it.copy(histogramEnabled = !it.histogramEnabled) }
    }

    fun toggleZebraAlert() {
        _uiState.update { it.copy(zebraEnabled = !it.zebraEnabled) }
    }

    fun toggleDateStamp() {
        val next = !_uiState.value.dateStampEnabled
        _uiState.update { it.copy(dateStampEnabled = next) }
        viewModelScope.launch { prefsRepo.updateSettings(dateStampEnabled = next) }
    }

    fun toggleAutoVideoLightColor() {
        val next = !_uiState.value.autoVideoLightColorEnabled
        _uiState.update { it.copy(autoVideoLightColorEnabled = next) }
        videoEffectsProcessor.autoBalanceEnabled = next
        triggerHaptic(light = true)
    }

    fun toggleCleanVoice() {
        val next = !_uiState.value.cleanVoiceEnabled
        _uiState.update { it.copy(cleanVoiceEnabled = next) }
        triggerHaptic(light = true)
    }

    fun setExposureIndex(index: Int) {
        val range = _uiState.value.hardwareAudit.exposureRange
        val clamped = index.coerceIn(range.first, range.last)
        _uiState.update { it.copy(exposureIndex = clamped) }
        activeCamera?.cameraControl?.setExposureCompensationIndex(clamped)
    }

    fun selectWhiteBalance(wb: WhiteBalancePreset) {
        _uiState.update { it.copy(whiteBalance = wb) }
        applyCamera2ManualOptions()
        triggerHaptic(light = true)
    }

    fun selectIso(iso: Int?) {
        _uiState.update { it.copy(selectedIso = iso) }
        applyCamera2ManualOptions()
        triggerHaptic(light = true)
    }

    fun selectShutterLabel(label: String) {
        _uiState.update { it.copy(selectedShutterLabel = label) }
        applyCamera2ManualOptions()
        triggerHaptic(light = true)
    }

    fun setVideoQuality(quality: VideoQualityOption) {
        if (_uiState.value.isRecording) return
        _uiState.update { it.copy(videoQuality = quality) }
        rebindUseCases()
        triggerHaptic(light = true)
    }

    fun toggleMicMute() {
        val nextMuted = !_uiState.value.isMicMuted
        _uiState.update { it.copy(isMicMuted = nextMuted) }
        activeRecording?.mute(nextMuted)
        if (_uiState.value.mode == CaptureMode.VIDEO && !_uiState.value.isRecording) {
            audioMonitor.startMonitoring(viewModelScope, nextMuted)
        }
        if (nextMuted) {
            _telemetry.update { it.copy(audioDb = -60f) }
        }
        triggerHaptic(light = true)
    }

    fun selectTimeLapseSpeed(speed: TimeLapseSpeed) {
        if (_uiState.value.isRecording || _uiState.value.isTimeLapseRecording) return
        val prevMode = _uiState.value.mode
        val nextMode = if (speed == TimeLapseSpeed.OFF) CaptureMode.VIDEO else CaptureMode.TIMELAPSE
        _uiState.update { it.copy(timeLapseSpeed = speed, mode = nextMode) }
        triggerHaptic(light = true)
        if (prevMode != nextMode && (prevMode == CaptureMode.VIDEO || nextMode == CaptureMode.VIDEO)) {
            rebindUseCases()
        }
    }

    fun cycleIntervalOption() {
        if (_uiState.value.isIntervalActive) {
            stopIntervalometer()
            return
        }
        val entries = IntervalOption.entries
        val next = entries[(entries.indexOf(_uiState.value.intervalOption) + 1) % entries.size]
        _uiState.update { it.copy(intervalOption = next) }
        triggerHaptic(light = true)
    }

    fun applyCustomSlot(slot: CustomPresetSlot) {
        if (_uiState.value.isRecording || _uiState.value.isTimeLapseRecording) return
        val config = when (slot) {
            CustomPresetSlot.C1 -> _uiState.value.c1Config
            CustomPresetSlot.C2 -> _uiState.value.c2Config
            CustomPresetSlot.C3 -> _uiState.value.c3Config
        }
        val needRebind = config.isFrontCamera != _uiState.value.isFrontCamera ||
            _uiState.value.mode == CaptureMode.VIDEO
        _uiState.update {
            it.copy(
                primaryTab = if (config.mode == CaptureMode.PRO) PrimaryTab.PRO else PrimaryTab.PHOTO,
                mode = config.mode,
                isFrontCamera = config.isFrontCamera,
                selfieMirrorEnabled = config.selfieMirrorEnabled,
                beautyStrength = config.beautyStrength,
                colorPreset = config.colorPreset,
                gridMode = config.gridMode,
                autoEnhanceEnabled = config.autoEnhanceEnabled,
                multiFrameStackEnabled = config.multiFrameStackEnabled,
                activeCustomSlot = slot
            )
        }
        triggerHaptic()
        if (needRebind) rebindUseCases()
        showBanner("Loaded ${slot.label} Preset")
    }

    fun saveCurrentToCustomSlot(slot: CustomPresetSlot) {
        val s = _uiState.value
        val config = CameraPresetConfig(
            mode = if (s.mode == CaptureMode.VIDEO || s.mode == CaptureMode.TIMELAPSE) CaptureMode.PHOTO else s.mode,
            isFrontCamera = s.isFrontCamera,
            selfieMirrorEnabled = s.selfieMirrorEnabled,
            beautyStrength = s.beautyStrength,
            colorPreset = s.colorPreset,
            gridMode = s.gridMode,
            autoEnhanceEnabled = s.autoEnhanceEnabled,
            multiFrameStackEnabled = s.multiFrameStackEnabled
        )
        _uiState.update {
            when (slot) {
                CustomPresetSlot.C1 -> it.copy(c1Config = config, activeCustomSlot = slot)
                CustomPresetSlot.C2 -> it.copy(c2Config = config, activeCustomSlot = slot)
                CustomPresetSlot.C3 -> it.copy(c3Config = config, activeCustomSlot = slot)
            }
        }
        viewModelScope.launch { prefsRepo.saveCustomSlot(slot, config) }
        triggerHaptic()
        showBanner("Saved current setup to ${slot.label}")
    }

    fun onViewfinderTap(x: Float, y: Float, lockAeAf: Boolean) {
        val pv = previewViewRef ?: return
        val cam = activeCamera ?: return
        val point = pv.meteringPointFactory.createPoint(x, y)
        val builder = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
        if (lockAeAf) {
            builder.disableAutoCancel()
        } else {
            builder.setAutoCancelDuration(3, TimeUnit.SECONDS)
        }
        cam.cameraControl.startFocusAndMetering(builder.build())
        _uiState.update {
            it.copy(
                aeAfLocked = lockAeAf,
                focusPoint = FocusTapPoint(x, y, lockAeAf)
            )
        }
        applyCamera2ManualOptions()
        triggerHaptic(light = !lockAeAf)
    }

    fun unlockAeAf() {
        _uiState.update { it.copy(aeAfLocked = false, focusPoint = null) }
        activeCamera?.cameraControl?.cancelFocusAndMetering()
        applyCamera2ManualOptions()
    }

    fun onVolumeShutterPressed(): Boolean {
        onShutterClick()
        return true
    }

    fun onShutterClick() {
        val state = _uiState.value
        when {
            state.mode == CaptureMode.VIDEO -> {
                if (state.isRecording) stopVideoRecording() else startVideoRecording()
            }
            state.mode == CaptureMode.TIMELAPSE -> {
                if (state.isTimeLapseRecording) stopTimeLapse() else startTimeLapse()
            }
            else -> {
                if (state.isIntervalActive) {
                    stopIntervalometer()
                    return
                }
                if (state.isProcessingCapture || state.countdownRemaining > 0) return
                if (state.intervalOption != IntervalOption.OFF) {
                    startIntervalometer(state.intervalOption.seconds)
                    return
                }
                if (state.timerOption != TimerOption.OFF) {
                    startCountdownAndCapture(state.timerOption.seconds)
                } else {
                    capturePhotoNow()
                }
            }
        }
    }

    fun snapPhotoDuringVideo() {
        val pv = previewViewRef ?: return
        val bmp = pv.bitmap ?: return
        val state = _uiState.value
        viewModelScope.launch {
            val uri = withContext(Dispatchers.Default) {
                val processed = ImageEnhancer.processCapture(
                    context = appContext,
                    source = bmp,
                    preset = state.colorPreset,
                    autoEnhance = true,
                    smartHdr = true,
                    nightBoost = false,
                    documentCrisp = false,
                    beautyStrength = 0,
                    portraitBokehStrength = 0,
                    applyPortraitSegmentation = false,
                    includeDateStamp = state.dateStampEnabled,
                    burnPermanentWatermark = true
                )
                bmp.recycle()
                val saved = MediaGalleryRepository.saveBitmapToGallery(
                    context = appContext,
                    bitmap = processed,
                    saveFormat = state.saveFormat,
                    isoTag = null,
                    shutterTag = "Auto",
                    namePrefix = "LuminaPro_Snap"
                )
                processed.recycle()
                saved
            }
            if (uri != null) {
                _uiState.update { it.copy(latestMediaUri = uri) }
                refreshGallery()
                showBanner("Photo snapped with Taklish Smart 9 pro watermark")
            }
        }
    }

    private fun startCountdownAndCapture(seconds: Int) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            for (sec in seconds downTo 1) {
                _uiState.update { it.copy(countdownRemaining = sec) }
                triggerHaptic(light = true)
                delay(1000L)
            }
            _uiState.update { it.copy(countdownRemaining = 0) }
            capturePhotoNow()
        }
    }

    private fun startIntervalometer(intervalSec: Int) {
        intervalJob?.cancel()
        _uiState.update { it.copy(isIntervalActive = true, intervalNextShotSec = intervalSec) }
        intervalJob = viewModelScope.launch {
            while (isActive) {
                capturePhotoNow()
                for (s in intervalSec downTo 1) {
                    _uiState.update { it.copy(intervalNextShotSec = s) }
                    delay(1000L)
                }
            }
        }
    }

    fun stopIntervalometer() {
        intervalJob?.cancel()
        intervalJob = null
        _uiState.update { it.copy(isIntervalActive = false, intervalNextShotSec = 0) }
    }

    fun startBurstCapture() {
        val state = _uiState.value
        if (state.mode == CaptureMode.VIDEO || state.mode == CaptureMode.TIMELAPSE) return
        if (state.isBurstCapturing || state.isProcessingCapture) return
        burstJob?.cancel()
        burstJob = viewModelScope.launch {
            _uiState.update { it.copy(isBurstCapturing = true, burstCount = 0) }
            val capturedUris = mutableListOf<Uri>()
            for (i in 1..6) {
                if (!isActive || !_uiState.value.isBurstCapturing) break
                val uri = captureSingleProcessedPhoto(allowMultiFrame = false, prefix = "LuminaPro_Burst")
                if (uri != null) {
                    capturedUris.add(uri)
                    _uiState.update { it.copy(burstCount = i, latestMediaUri = uri) }
                }
                delay(180L)
            }
            _uiState.update {
                it.copy(
                    isBurstCapturing = false,
                    burstCandidates = capturedUris
                )
            }
            refreshGallery()
        }
    }

    fun stopBurstCapture() {
        _uiState.update { it.copy(isBurstCapturing = false) }
    }

    fun dismissBurstDialog() {
        _uiState.update { it.copy(burstCandidates = emptyList(), burstCount = 0) }
    }

    fun keepOnlyBurstWinner(winner: Uri) {
        val candidates = _uiState.value.burstCandidates
        viewModelScope.launch {
            candidates.filter { it != winner }.forEach { uri ->
                MediaGalleryRepository.deleteMedia(appContext, uri)
            }
            _uiState.update { it.copy(burstCandidates = emptyList(), burstCount = 0, latestMediaUri = winner) }
            refreshGallery()
            showBanner("Best burst shot kept")
        }
    }

    private fun capturePhotoNow() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessingCapture = true,
                    processingLabel = when {
                        state.multiFrameStackEnabled -> "Stacking 3 HD Frames..."
                        state.mode == CaptureMode.PORTRAIT -> "Portrait Bokeh..."
                        state.mode == CaptureMode.NIGHT || state.nightBoostEnabled -> "Night Boost..."
                        else -> "Enhancing..."
                    }
                )
            }
            val uri = captureSingleProcessedPhoto(
                allowMultiFrame = state.multiFrameStackEnabled,
                prefix = "LuminaPro"
            )
            _uiState.update {
                it.copy(
                    isProcessingCapture = false,
                    processingLabel = "",
                    latestMediaUri = uri ?: it.latestMediaUri
                )
            }
            if (uri != null) {
                refreshGallery()
                showBanner(
                    if (state.saveFormat == SaveFormat.LOSSLESS_PNG) "Saved Lossless PNG" else "Saved JPEG 100%"
                )
            } else {
                showBanner("Capture failed — please try again")
            }
        }
    }

    private suspend fun captureSingleProcessedPhoto(
        allowMultiFrame: Boolean,
        prefix: String
    ): Uri? {
        val cap = imageCapture ?: return null
        val state = _uiState.value
        if (!state.silentShutter) {
            runCatching { mediaActionSound.play(MediaActionSound.SHUTTER_CLICK) }
        }
        triggerHaptic()

        val frameCount = if (allowMultiFrame) 3 else 1
        val rawFrames = mutableListOf<Bitmap>()
        var rotationDeg = 0

        for (i in 0 until frameCount) {
            val proxy = runCatching { takePictureSuspend(cap) }.getOrNull() ?: continue
            rotationDeg = proxy.imageInfo.rotationDegrees
            val rawBmp = withContext(Dispatchers.Default) { imageProxyToBitmap(proxy) }
            proxy.close()
            if (rawBmp != null) rawFrames.add(rawBmp)
        }

        if (rawFrames.isEmpty()) return null

        val finalBitmap = withContext(Dispatchers.Default) {
            val merged = if (rawFrames.size > 1) {
                val stacked = ImageEnhancer.stackFrames(rawFrames)
                rawFrames.forEach { it.recycle() }
                stacked
            } else {
                rawFrames.first()
            }

            val shouldMirror = state.isFrontCamera && state.selfieMirrorEnabled
            val oriented = ImageEnhancer.transformOrientationAndCrop(
                source = merged,
                rotationDegrees = rotationDeg,
                mirrorHorizontally = shouldMirror,
                aspectRatio = state.aspectRatio
            )
            if (oriented !== merged) merged.recycle()

            val isPortrait = state.mode == CaptureMode.PORTRAIT || state.bokehStrength > 0
            val isNight = state.mode == CaptureMode.NIGHT || state.nightBoostEnabled
            val isDoc = state.mode == CaptureMode.DOC_ID

            val processed = ImageEnhancer.processCapture(
                context = appContext,
                source = oriented,
                preset = state.colorPreset,
                autoEnhance = state.autoEnhanceEnabled,
                smartHdr = state.smartHdrEnabled,
                nightBoost = isNight,
                documentCrisp = isDoc,
                beautyStrength = state.beautyStrength,
                portraitBokehStrength = state.bokehStrength,
                applyPortraitSegmentation = isPortrait,
                includeDateStamp = state.dateStampEnabled,
                burnPermanentWatermark = true
            )
            if (processed !== oriented) oriented.recycle()
            processed
        }

        val savedUri = MediaGalleryRepository.saveBitmapToGallery(
            context = appContext,
            bitmap = finalBitmap,
            saveFormat = state.saveFormat,
            isoTag = state.selectedIso,
            shutterTag = state.selectedShutterLabel,
            namePrefix = prefix
        )
        finalBitmap.recycle()
        return savedUri
    }

    private suspend fun takePictureSuspend(imageCapture: ImageCapture): ImageProxy =
        suspendCancellableCoroutine { cont ->
            imageCapture.takePicture(
                cameraExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        if (cont.isActive) cont.resume(image) else image.close()
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (cont.isActive) cont.resumeWithException(exception)
                    }
                }
            )
        }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    // --- Pro Video Recording + Auto Light/Color + Clean Voice + Permanent Watermark ---

    fun startVideoRecording() {
        val vidCap = videoCapture
        if (!useCameraXVideoCapture || vidCap == null) {
            startFallbackVideoRecording()
            return
        }
        val state = _uiState.value
        audioMonitor.stopMonitoring()

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val contentValues = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "LuminaPro_VID_$timestamp.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/LuminaPro")
            }
        }

        val outputOptions = MediaStoreOutputOptions.Builder(
            appContext.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(contentValues).build()

        var pending = vidCap.output.prepareRecording(appContext, outputOptions)
        if (audioMonitor.hasAudioPermission()) {
            @Suppress("MissingPermission")
            pending = pending.withAudioEnabled()
        }

        if (!state.silentShutter) {
            runCatching { mediaActionSound.play(MediaActionSound.START_VIDEO_RECORDING) }
        }
        triggerHaptic()

        activeRecording = pending.start(ContextCompat.getMainExecutor(appContext)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    _uiState.update {
                        it.copy(isRecording = true, isRecordingPaused = false, recordingElapsedSec = 0L)
                    }
                    activeRecording?.mute(_uiState.value.isMicMuted)
                    startRecordingClock()
                }
                is VideoRecordEvent.Pause -> {
                    _uiState.update { it.copy(isRecordingPaused = true) }
                }
                is VideoRecordEvent.Resume -> {
                    _uiState.update { it.copy(isRecordingPaused = false) }
                }
                is VideoRecordEvent.Status -> {
                    val audioStats = event.recordingStats.audioStats
                    val amp = if (audioStats.hasAudio() && !_uiState.value.isMicMuted) {
                        audioStats.audioAmplitude.coerceIn(1e-5, 1.0)
                    } else {
                        1e-5
                    }
                    val db = (20.0 * log10(amp)).toFloat().coerceIn(-60f, 0f)
                    _telemetry.update { prev ->
                        prev.copy(
                            audioDb = db,
                            audioPeakDb = maxOf(db, prev.audioPeakDb - 0.5f)
                        )
                    }
                }
                is VideoRecordEvent.Finalize -> {
                    stopRecordingClock()
                    val savedUri = if (!event.hasError()) event.outputResults.outputUri else null
                    activeRecording = null

                    if (savedUri != null && _uiState.value.cleanVoiceEnabled && !_uiState.value.isMicMuted) {
                        viewModelScope.launch {
                            _uiState.update {
                                it.copy(
                                    isRecording = false,
                                    isRecordingPaused = false,
                                    recordingElapsedSec = 0L,
                                    isProcessingCapture = true,
                                    processingLabel = "Clean Voice Audio Mastering..."
                                )
                            }
                            CleanVoiceAudioPostProcessor.enhanceVideoAudioInPlace(appContext, savedUri)
                            _uiState.update {
                                it.copy(
                                    isProcessingCapture = false,
                                    processingLabel = "",
                                    latestMediaUri = savedUri
                                )
                            }
                            refreshGallery()
                            if (_uiState.value.mode == CaptureMode.VIDEO) {
                                audioMonitor.startMonitoring(viewModelScope, _uiState.value.isMicMuted)
                            }
                            showBanner("Saved HD Video with Clean Voice & Watermark")
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isRecording = false,
                                isRecordingPaused = false,
                                recordingElapsedSec = 0L,
                                latestMediaUri = savedUri ?: it.latestMediaUri
                            )
                        }
                        if (_uiState.value.mode == CaptureMode.VIDEO) {
                            audioMonitor.startMonitoring(viewModelScope, _uiState.value.isMicMuted)
                        }
                        if (savedUri != null) {
                            viewModelScope.launch { refreshGallery() }
                            showBanner("Video saved to Movies/LuminaPro")
                        }
                    }
                }
            }
        }
    }

    private fun startFallbackVideoRecording() {
        val pv = previewViewRef ?: return
        val state = _uiState.value
        audioMonitor.stopMonitoring()

        val isHd = state.videoQuality == VideoQualityOption.HD
        val recorder = FallbackVideoMp4Recorder(
            context = appContext,
            width = if (isHd) 720 else 480,
            height = if (isHd) 1280 else 854,
            bitrate = if (isHd) 6_000_000 else 3_000_000,
            fps = 24,
            colorPresetProvider = { _uiState.value.colorPreset },
            isMutedProvider = { _uiState.value.isMicMuted },
            onAudioDb = { db ->
                _telemetry.update { prev ->
                    prev.copy(
                        audioDb = db,
                        audioPeakDb = maxOf(db, prev.audioPeakDb - 0.5f)
                    )
                }
            }
        )
        if (!recorder.start()) {
            showBanner("Video encoder unavailable")
            if (_uiState.value.mode == CaptureMode.VIDEO) {
                audioMonitor.startMonitoring(viewModelScope, _uiState.value.isMicMuted)
            }
            return
        }

        if (!state.silentShutter) {
            runCatching { mediaActionSound.play(MediaActionSound.START_VIDEO_RECORDING) }
        }
        triggerHaptic()

        fallbackRecorder = recorder
        _uiState.update {
            it.copy(isRecording = true, isRecordingPaused = false, recordingElapsedSec = 0L)
        }
        startRecordingClock()

        fallbackRecordJob?.cancel()
        fallbackRecordJob = viewModelScope.launch {
            while (isActive) {
                if (!_uiState.value.isRecordingPaused) {
                    val frame = pv.bitmap
                    if (frame != null) {
                        withContext(Dispatchers.Default) {
                            recorder.encodeFrame(frame)
                            frame.recycle()
                        }
                    }
                }
                delay(42L)
            }
        }
    }

    fun togglePauseResumeVideo() {
        val fb = fallbackRecorder
        if (fb != null) {
            val nextPaused = !_uiState.value.isRecordingPaused
            fb.setPaused(nextPaused)
            _uiState.update { it.copy(isRecordingPaused = nextPaused) }
            triggerHaptic(light = true)
            return
        }
        val rec = activeRecording ?: return
        if (_uiState.value.isRecordingPaused) {
            rec.resume()
        } else {
            rec.pause()
        }
        triggerHaptic(light = true)
    }

    fun stopVideoRecording() {
        if (!_uiState.value.silentShutter) {
            runCatching { mediaActionSound.play(MediaActionSound.STOP_VIDEO_RECORDING) }
        }
        triggerHaptic()

        val fb = fallbackRecorder
        if (fb != null) {
            fallbackRecorder = null
            fallbackRecordJob?.cancel()
            fallbackRecordJob = null
            stopRecordingClock()

            viewModelScope.launch {
                val applyCleanVoice = _uiState.value.cleanVoiceEnabled && !_uiState.value.isMicMuted
                _uiState.update {
                    it.copy(
                        isRecording = false,
                        isRecordingPaused = false,
                        recordingElapsedSec = 0L,
                        isProcessingCapture = true,
                        processingLabel = if (applyCleanVoice) "Clean Voice Audio Mastering..." else "Finalizing MP4..."
                    )
                }
                val uri = withContext(Dispatchers.IO) {
                    val saved = fb.stopAndSaveToGallery()
                    if (saved != null && applyCleanVoice) {
                        CleanVoiceAudioPostProcessor.enhanceVideoAudioInPlace(appContext, saved)
                    }
                    saved
                }
                _uiState.update {
                    it.copy(
                        isProcessingCapture = false,
                        processingLabel = "",
                        latestMediaUri = uri ?: it.latestMediaUri
                    )
                }
                if (uri != null) {
                    refreshGallery()
                    showBanner("Saved Video with Clean Voice & Watermark")
                }
                if (_uiState.value.mode == CaptureMode.VIDEO) {
                    audioMonitor.startMonitoring(viewModelScope, _uiState.value.isMicMuted)
                }
            }
            return
        }

        activeRecording?.stop()
    }

    private fun startRecordingClock() {
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                if (!_uiState.value.isRecordingPaused) {
                    _uiState.update { it.copy(recordingElapsedSec = it.recordingElapsedSec + 1L) }
                }
            }
        }
    }

    private fun stopRecordingClock() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
    }

    // --- Time-Lapse Video Mode ---

    fun startTimeLapse() {
        val pv = previewViewRef ?: return
        val speed = _uiState.value.timeLapseSpeed
        if (speed == TimeLapseSpeed.OFF) return
        val encoder = TimeLapseEncoder(appContext, width = 720, height = 1280, fps = 30)
        if (!encoder.start()) {
            showBanner("Time-Lapse encoder unavailable")
            return
        }
        timeLapseEncoder = encoder
        _uiState.update { it.copy(isTimeLapseRecording = true, timeLapseFrameCount = 0) }
        triggerHaptic()

        timeLapseJob?.cancel()
        timeLapseJob = viewModelScope.launch {
            while (isActive) {
                val frame = pv.bitmap
                if (frame != null) {
                    withContext(Dispatchers.Default) {
                        encoder.addFrame(frame)
                        frame.recycle()
                    }
                    _uiState.update { it.copy(timeLapseFrameCount = it.timeLapseFrameCount + 1) }
                }
                delay(speed.intervalMs)
            }
        }
    }

    fun stopTimeLapse() {
        timeLapseJob?.cancel()
        timeLapseJob = null
        val encoder = timeLapseEncoder
        timeLapseEncoder = null
        triggerHaptic()

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTimeLapseRecording = false,
                    isProcessingCapture = true,
                    processingLabel = "Finalizing Time-Lapse MP4..."
                )
            }
            val uri = withContext(Dispatchers.IO) {
                encoder?.finishAndSaveToGallery()
            }
            _uiState.update {
                it.copy(
                    isProcessingCapture = false,
                    processingLabel = "",
                    timeLapseFrameCount = 0,
                    latestMediaUri = uri ?: it.latestMediaUri
                )
            }
            if (uri != null) {
                refreshGallery()
                showBanner("Time-Lapse MP4 saved to Movies/LuminaPro")
            }
        }
    }

    // --- Gallery & Studio ---

    fun refreshGallery() {
        viewModelScope.launch {
            val items = MediaGalleryRepository.loadGalleryMedia(appContext, sessionExtraUris)
            _uiState.update {
                it.copy(
                    galleryItems = items,
                    latestMediaUri = items.firstOrNull()?.uri ?: it.latestMediaUri
                )
            }
        }
    }

    fun importExternalPhoto(uri: Uri) {
        if (!sessionExtraUris.contains(uri)) {
            sessionExtraUris.add(0, uri)
        }
        refreshGallery()
        showBanner("Imported photo into Studio")
    }

    fun deleteGalleryItem(item: MediaItem, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            sessionExtraUris.remove(item.uri)
            MediaGalleryRepository.deleteMedia(appContext, item.uri)
            refreshGallery()
            showBanner("Deleted from Gallery")
            onDone()
        }
    }

    suspend fun loadStudioBitmap(uri: Uri): Bitmap? {
        return MediaGalleryRepository.loadSampledBitmap(appContext, uri, maxDim = 1440)
    }

    suspend fun loadExif(item: MediaItem): ExifInfo {
        return MediaGalleryRepository.readExifInfo(appContext, item)
    }

    fun saveStudioBitmap(bitmap: Bitmap, format: SaveFormat, onSaved: (Uri?) -> Unit) {
        viewModelScope.launch {
            val withWatermark = withContext(Dispatchers.Default) {
                WatermarkRenderer.burnOnBitmap(
                    context = appContext,
                    source = bitmap,
                    includeDateStamp = _uiState.value.dateStampEnabled
                )
            }
            val uri = MediaGalleryRepository.saveBitmapToGallery(
                context = appContext,
                bitmap = withWatermark,
                saveFormat = format,
                isoTag = null,
                shutterTag = "Auto",
                namePrefix = "LuminaPro_Edit"
            )
            if (withWatermark !== bitmap) withWatermark.recycle()
            refreshGallery()
            showBanner(if (uri != null) "Edited photo saved to Gallery" else "Save failed")
            onSaved(uri)
        }
    }

    fun shareStudioBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            val withWatermark = withContext(Dispatchers.Default) {
                WatermarkRenderer.burnOnBitmap(
                    context = appContext,
                    source = bitmap,
                    includeDateStamp = _uiState.value.dateStampEnabled
                )
            }
            MediaGalleryRepository.shareBitmap(appContext, withWatermark)
            if (withWatermark !== bitmap) withWatermark.recycle()
        }
    }

    fun shareMediaItem(item: MediaItem) {
        MediaGalleryRepository.shareMedia(appContext, item.uri, item.isVideo)
    }

    fun showBanner(message: String) {
        bannerJob?.cancel()
        _uiState.update { it.copy(statusBanner = message) }
        bannerJob = viewModelScope.launch {
            delay(2400L)
            _uiState.update { it.copy(statusBanner = null) }
        }
    }

    private fun triggerHaptic(light: Boolean = false) {
        if (!_uiState.value.hapticsEnabled) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val duration = if (light) 14L else 28L
                val amp = if (light) 70 else 160
                vibrator.vibrate(VibrationEffect.createOneShot(duration, amp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(if (light) 14L else 28L)
            }
        }
    }

    fun getAllFeaturesList(): List<ProFeatureItem> = listOf(
        ProFeatureItem(1, "A. Core & Selfie", "Selfie Mirror Toggle", "Save as Previewed ON/OFF prevents left-right flipping."),
        ProFeatureItem(2, "A. Core & Selfie", "Max Quality CameraX Capture", "Full sensor capture to MediaStore Gallery."),
        ProFeatureItem(3, "A. Core & Selfie", "Tap-to-Focus & Brightness Slider", "Touch metering reticle with instant EV control."),
        ProFeatureItem(4, "A. Core & Selfie", "Flash Modes & Pinch-to-Zoom", "Off / Auto / On / Torch plus smooth zoom."),
        ProFeatureItem(5, "A. Core & Selfie", "Timer & Aspect Ratios", "3s / 10s countdown and 4:3, 16:9, 1:1 framing."),
        ProFeatureItem(6, "A. Core & Selfie", "Lossless / 100% Quality Save", "JPEG 100% Max Quality or uncompressed PNG."),
        ProFeatureItem(7, "A. Core & Selfie", "Silent Shutter & Haptic Dial", "Mute click sound with tactile DSLR feedback."),
        ProFeatureItem(8, "A. Core & Selfie", "3GB RAM Memory Optimization", "Keep-only-latest frames & recycled bitmap pipeline."),
        ProFeatureItem(9, "B. AI & Enhancement", "Auto-Enhance Engine", "Shadow lift, highlight balance, and micro-sharpness."),
        ProFeatureItem(10, "B. AI & Enhancement", "Beauty / Skin Smoothing 0–100%", "Natural edge-preserving skin refinement."),
        ProFeatureItem(11, "B. AI & Enhancement", "Color Presets", "Natural, Vivid, Warm, and Crisp B&W."),
        ProFeatureItem(12, "B. AI & Enhancement", "Multi-Frame 3-Frame Stacking", "Stacks 3 frames to cut noise and boost detail."),
        ProFeatureItem(13, "B. AI & Enhancement", "Night Boost & Smart HDR", "Brightens dark scenes while protecting highlights."),
        ProFeatureItem(14, "B. AI & Enhancement", "DSLR Portrait Blur / Bokeh", "ML Kit segmentation with 0–100% bokeh slider."),
        ProFeatureItem(15, "B. AI & Enhancement", "Selfie Screen Ring-Light", "Warm or cool luminous front screen fill light."),
        ProFeatureItem(16, "B. AI & Enhancement", "Smile & Volume-Button Shutter", "Auto smile capture + volume key shutter."),
        ProFeatureItem(17, "B. AI & Enhancement", "Live Viewfinder Filters", "Golden Hour, Cinema, Soft Portrait & more."),
        ProFeatureItem(18, "B. AI & Enhancement", "Document & ID Crisp Mode", "High-contrast adaptive text sharpening."),
        ProFeatureItem(19, "C. Pro DSLR & HUD", "Pro Manual Controls", "EV, White Balance Kelvin, ISO & Shutter dials."),
        ProFeatureItem(20, "C. Pro DSLR & HUD", "AE/AF Lock", "Long-press viewfinder to lock focus and exposure."),
        ProFeatureItem(21, "C. Pro DSLR & HUD", "Spirit Level Horizon Indicator", "Live accelerometer tilt indicator."),
        ProFeatureItem(22, "C. Pro DSLR & HUD", "Live Brightness Histogram", "Real-time amber luminance waveform & telemetry."),
        ProFeatureItem(23, "C. Pro DSLR & HUD", "Overexposure Zebra Alert", "Live highlight clipping overlay & warning."),
        ProFeatureItem(24, "C. Pro DSLR & HUD", "Pro Viewfinder Grids", "3×3 Rule of Thirds, 1:1 Square & Crosshair."),
        ProFeatureItem(25, "C. Pro DSLR & HUD", "Custom Pro Modes (C1 / C2 / C3)", "Persistent 3-slot DSLR memory presets."),
        ProFeatureItem(26, "D. Video & Clean Voice", "Pro HD/SD Video Recording", "Pause, Resume, Torch, and high bitrate MP4."),
        ProFeatureItem(27, "D. Video & Clean Voice", "Live Video Audio Level Meter", "32-bar dBFS meter (-60 to 0 dB) & Mic Mute."),
        ProFeatureItem(28, "D. Video & Clean Voice", "Time-Lapse Video Mode", "5x / 10x / 30x accelerated MP4 capture."),
        ProFeatureItem(29, "D. Video & Clean Voice", "Auto Scene Light & Color Video", "Real-time GL shadow/highlight & color balance."),
        ProFeatureItem(30, "D. Video & Clean Voice", "Clean Voice Audio DSP", "85Hz wind filter, noise gate & peak limiter."),
        ProFeatureItem(31, "D. Video & Clean Voice", "Photo Snap During Video", "Snap full photos while recording MP4."),
        ProFeatureItem(32, "E. Studio & Watermark", "Burst Mode & Intervalometer", "Hold shutter for burst picker or 3s/5s/10s interval."),
        ProFeatureItem(33, "E. Studio & Watermark", "Before/After Studio & EXIF", "Interactive split compare, Crop, Rotate, Adjust."),
        ProFeatureItem(34, "E. Studio & Watermark", "Permanent Taklish Smart 9 pro", "Non-deletable Bold Serif burn-in on Photo & Video.")
    )

    override fun onCleared() {
        super.onCleared()
        audioMonitor.stopMonitoring()
        telemetryAnalyzer.close()
        videoEffectsProcessor.release()
        runCatching { fallbackRecorder?.release() }
        runCatching { timeLapseEncoder?.cancel() }
        runCatching { mediaActionSound.release() }
        cameraExecutor.shutdown()
    }
}
