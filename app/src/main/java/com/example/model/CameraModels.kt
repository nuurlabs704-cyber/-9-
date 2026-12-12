package com.example.model

import android.net.Uri

enum class PrimaryTab(val label: String) {
    PHOTO("Photo"),
    PRO("Pro"),
    VIDEO("Video"),
    STUDIO("Studio")
}

enum class CaptureMode(val label: String) {
    PHOTO("Photo"),
    PORTRAIT("Portrait"),
    NIGHT("Night"),
    DOC_ID("Doc / ID"),
    PRO("Pro"),
    VIDEO("Video"),
    TIMELAPSE("Time-Lapse")
}

enum class FlashMode(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On"),
    TORCH("Torch")
}

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    THREE(3, "3s"),
    TEN(10, "10s")
}

enum class AspectRatioOption(val label: String, val ratioValue: Float) {
    RATIO_4_3("4:3", 3f / 4f),
    RATIO_16_9("16:9", 9f / 16f),
    RATIO_1_1("1:1", 1f)
}

enum class SaveFormat(val label: String, val shortLabel: String) {
    JPEG_100("JPEG 100%", "JPG 100"),
    LOSSLESS_PNG("PNG", "PNG")
}

enum class ColorPreset(val label: String) {
    NATURAL("Natural"),
    VIVID("Vivid"),
    WARM("Warm"),
    CRISP_BW("Crisp B&W"),
    GOLDEN_HOUR("Golden Hour"),
    CINEMA("Cinema"),
    SOFT_PORTRAIT("Soft Portrait")
}

enum class GridMode(val label: String) {
    OFF("Off"),
    RULE_OF_THIRDS("3×3"),
    SQUARE("1:1"),
    CROSSHAIR("Cross")
}

enum class WhiteBalancePreset(val label: String, val shortLabel: String, val kelvinLabel: String) {
    AUTO("Auto", "Auto", "5600K"),
    DAYLIGHT("Daylight", "Daylight", "5500K"),
    CLOUDY("Cloudy", "Cloudy", "6500K"),
    TUNGSTEN("Tungsten", "Tungsten", "3200K"),
    FLUORESCENT("Fluorescent", "Fluorescent", "4200K")
}

enum class VideoQualityOption(val label: String) {
    HD("HD"),
    SD("SD")
}

enum class TimeLapseSpeed(val multiplier: Int, val label: String, val intervalMs: Long) {
    OFF(0, "Off", 0L),
    X5(5, "5x", 167L),
    X10(10, "10x", 333L),
    X30(30, "30x", 1000L)
}

enum class IntervalOption(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    SEC_3(3, "3s"),
    SEC_5(5, "5s"),
    SEC_10(10, "10s")
}

enum class RingLightMode(val label: String) {
    OFF("Off"),
    WARM("Warm"),
    COOL_WHITE("White")
}

enum class CustomPresetSlot(val label: String) {
    C1("C1"),
    C2("C2"),
    C3("C3")
}

data class AutoLightBalanceState(
    val shadowLift: Float = 0.08f,
    val highlightCompress: Float = 0.08f,
    val warmthOffset: Float = 0.02f,
    val saturationBoost: Float = 1.10f,
    val contrastBoost: Float = 1.06f,
    val sceneLabel: String = "Balanced"
)

data class CameraPresetConfig(
    val mode: CaptureMode,
    val isFrontCamera: Boolean,
    val selfieMirrorEnabled: Boolean,
    val beautyStrength: Int,
    val colorPreset: ColorPreset,
    val gridMode: GridMode,
    val autoEnhanceEnabled: Boolean,
    val multiFrameStackEnabled: Boolean
)

data class TelemetryData(
    val histogramBins: List<Float> = List(32) { 0.08f },
    val avgLuminance: Float = 128f,
    val overexposedPercent: Float = 0f,
    val zebraZones: List<Boolean> = List(64) { false },
    val rollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val isLevel: Boolean = true,
    val audioDb: Float = -60f,
    val audioPeakDb: Float = -60f,
    val smileProbability: Float = 0f,
    val smileDetected: Boolean = false,
    val detectedFaceCount: Int = 0,
    val autoLightBalance: AutoLightBalanceState = AutoLightBalanceState()
)

data class HardwareAuditInfo(
    val deviceModel: String = "SMART 9",
    val androidVersion: String = "Android 13",
    val frontMpLabel: String = "5 MP",
    val rearMpLabel: String = "8 MP",
    val totalRamGb: String = "3.00 GB",
    val isoRange: IntRange = 50..3200,
    val exposureRange: IntRange = -4..4,
    val exposureStepEv: Float = 0.5f,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 4f,
    val supportsManualSensor: Boolean = false
)

data class FocusTapPoint(
    val x: Float,
    val y: Float,
    val isLocked: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class MediaItem(
    val uri: Uri,
    val displayName: String,
    val isVideo: Boolean,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long = 0L
)

data class ExifInfo(
    val resolution: String = "--",
    val iso: String = "100",
    val shutterSpeed: String = "1/250 s",
    val aperture: String = "F1.8",
    val focalLength: String = "--",
    val fileSize: String = "--",
    val format: String = "JPEG",
    val dateTime: String = "--",
    val model: String = "--",
    val orientation: String = "Normal"
)

data class ProFeatureItem(
    val number: Int,
    val section: String,
    val title: String,
    val subtitle: String
)

data class CameraUiState(
    val primaryTab: PrimaryTab = PrimaryTab.PHOTO,
    val mode: CaptureMode = CaptureMode.PHOTO,
    val isFrontCamera: Boolean = false,
    val selfieMirrorEnabled: Boolean = true,
    val flashMode: FlashMode = FlashMode.OFF,
    val zoomRatio: Float = 1.0f,
    val timerOption: TimerOption = TimerOption.OFF,
    val countdownRemaining: Int = 0,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val saveFormat: SaveFormat = SaveFormat.JPEG_100,
    val silentShutter: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val autoEnhanceEnabled: Boolean = true,
    val smartHdrEnabled: Boolean = true,
    val nightBoostEnabled: Boolean = false,
    val multiFrameStackEnabled: Boolean = false,
    val beautyStrength: Int = 40,
    val bokehStrength: Int = 45,
    val colorPreset: ColorPreset = ColorPreset.NATURAL,
    val ringLightMode: RingLightMode = RingLightMode.OFF,
    val smileShutterEnabled: Boolean = false,
    val gridMode: GridMode = GridMode.RULE_OF_THIRDS,
    val spiritLevelEnabled: Boolean = true,
    val histogramEnabled: Boolean = true,
    val zebraEnabled: Boolean = false,
    val exposureIndex: Int = 0,
    val whiteBalance: WhiteBalancePreset = WhiteBalancePreset.AUTO,
    val selectedIso: Int? = null,
    val selectedShutterLabel: String = "Auto",
    val aeAfLocked: Boolean = false,
    val focusPoint: FocusTapPoint? = null,
    val activeCustomSlot: CustomPresetSlot? = CustomPresetSlot.C1,
    val c1Config: CameraPresetConfig = CameraPresetConfig(
        mode = CaptureMode.PORTRAIT,
        isFrontCamera = true,
        selfieMirrorEnabled = true,
        beautyStrength = 40,
        colorPreset = ColorPreset.WARM,
        gridMode = GridMode.RULE_OF_THIRDS,
        autoEnhanceEnabled = true,
        multiFrameStackEnabled = false
    ),
    val c2Config: CameraPresetConfig = CameraPresetConfig(
        mode = CaptureMode.PHOTO,
        isFrontCamera = false,
        selfieMirrorEnabled = true,
        beautyStrength = 0,
        colorPreset = ColorPreset.VIVID,
        gridMode = GridMode.RULE_OF_THIRDS,
        autoEnhanceEnabled = true,
        multiFrameStackEnabled = true
    ),
    val c3Config: CameraPresetConfig = CameraPresetConfig(
        mode = CaptureMode.NIGHT,
        isFrontCamera = false,
        selfieMirrorEnabled = true,
        beautyStrength = 0,
        colorPreset = ColorPreset.CINEMA,
        gridMode = GridMode.RULE_OF_THIRDS,
        autoEnhanceEnabled = true,
        multiFrameStackEnabled = true
    ),
    // Video, Clean Voice, Auto Light Balance & Time-Lapse
    val videoQuality: VideoQualityOption = VideoQualityOption.HD,
    val autoVideoLightColorEnabled: Boolean = true,
    val cleanVoiceEnabled: Boolean = true,
    val isRecording: Boolean = false,
    val isRecordingPaused: Boolean = false,
    val isMicMuted: Boolean = false,
    val recordingElapsedSec: Long = 0L,
    val timeLapseSpeed: TimeLapseSpeed = TimeLapseSpeed.OFF,
    val isTimeLapseRecording: Boolean = false,
    val timeLapseFrameCount: Int = 0,
    // Burst & Intervalometer
    val intervalOption: IntervalOption = IntervalOption.OFF,
    val isIntervalActive: Boolean = false,
    val intervalNextShotSec: Int = 0,
    val isBurstCapturing: Boolean = false,
    val burstCount: Int = 0,
    val burstCandidates: List<Uri> = emptyList(),
    // Processing & Studio
    val isProcessingCapture: Boolean = false,
    val processingLabel: String = "",
    val dateStampEnabled: Boolean = false,
    val latestMediaUri: Uri? = null,
    val galleryItems: List<MediaItem> = emptyList(),
    val hardwareAudit: HardwareAuditInfo = HardwareAuditInfo(),
    val statusBanner: String? = null
)
