package com.example.camera

import android.annotation.SuppressLint
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.model.AutoLightBalanceState
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

data class FrameTelemetryResult(
    val histogramBins: List<Float>,
    val avgLuminance: Float,
    val overexposedPercent: Float,
    val zebraZones: List<Boolean>,
    val smileProbability: Float,
    val detectedFaceCount: Int,
    val autoLightBalance: AutoLightBalanceState
)

class FrameTelemetryAnalyzer(
    private val isSmileDetectionActive: () -> Boolean,
    private val isTelemetryNeeded: () -> Boolean,
    private val onResult: (FrameTelemetryResult) -> Unit
) : ImageAnalysis.Analyzer {

    private val faceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build()
        FaceDetection.getClient(options)
    }

    private var lastFrameMs = 0L
    private var lastFaceMs = 0L
    private val faceBusy = AtomicBoolean(false)
    private var latestSmileProb = 0f
    private var latestFaceCount = 0

    @SuppressLint("UnsafeOptInUsageError")
    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val needTelemetry = isTelemetryNeeded()
        val needSmile = isSmileDetectionActive()

        if (!needTelemetry && !needSmile) {
            image.close()
            return
        }

        if (now - lastFrameMs < 110L) {
            image.close()
            return
        }
        lastFrameMs = now

        val bins = IntArray(32)
        val zebraCounts = IntArray(64)
        val zebraTotals = IntArray(64)
        var totalSamples = 0
        var overexposedCount = 0
        var lumSum = 0L

        if (needTelemetry) {
            val yPlane = image.planes[0]
            val buffer = yPlane.buffer
            val rowStride = yPlane.rowStride
            val pixelStride = yPlane.pixelStride
            val width = image.width
            val height = image.height
            val step = 6

            var y = 0
            while (y < height) {
                val rowOffset = y * rowStride
                val cellY = min(7, (y * 8) / height.coerceAtLeast(1))
                var x = 0
                while (x < width) {
                    val idx = rowOffset + x * pixelStride
                    if (idx < buffer.limit()) {
                        val lum = buffer.get(idx).toInt() and 0xFF
                        val bin = (lum * 31) / 255
                        bins[bin]++
                        lumSum += lum
                        totalSamples++

                        val cellX = min(7, (x * 8) / width.coerceAtLeast(1))
                        val cellIdx = cellY * 8 + cellX
                        zebraTotals[cellIdx]++
                        if (lum >= 245) {
                            overexposedCount++
                            zebraCounts[cellIdx]++
                        }
                    }
                    x += step
                }
                y += step
            }
        }

        val maxBin = (bins.maxOrNull() ?: 1).coerceAtLeast(1)
        val normalizedBins = bins.map { (it.toFloat() / maxBin.toFloat()).coerceIn(0.04f, 1f) }
        val avgLum = if (totalSamples > 0) lumSum.toFloat() / totalSamples else 128f
        val overexposedPct = if (totalSamples > 0) (overexposedCount * 100f) / totalSamples else 0f
        val zebraZones = (0 until 64).map { idx ->
            val tot = zebraTotals[idx]
            tot > 0 && (zebraCounts[idx].toFloat() / tot.toFloat()) > 0.14f
        }

        val lightBalance = computeAutoLightBalance(avgLum, overexposedPct)

        val mediaImage = image.image
        if (needSmile && mediaImage != null && now - lastFaceMs >= 320L && faceBusy.compareAndSet(false, true)) {
            lastFaceMs = now
            val inputImage = InputImage.fromMediaImage(mediaImage, image.imageInfo.rotationDegrees)
            faceDetector.process(inputImage)
                .addOnSuccessListener { faces ->
                    latestFaceCount = faces.size
                    latestSmileProb = faces.maxOfOrNull { it.smilingProbability ?: 0f } ?: 0f
                    onResult(
                        FrameTelemetryResult(
                            histogramBins = normalizedBins,
                            avgLuminance = avgLum,
                            overexposedPercent = overexposedPct,
                            zebraZones = zebraZones,
                            smileProbability = latestSmileProb,
                            detectedFaceCount = latestFaceCount,
                            autoLightBalance = lightBalance
                        )
                    )
                }
                .addOnFailureListener {
                    onResult(
                        FrameTelemetryResult(
                            histogramBins = normalizedBins,
                            avgLuminance = avgLum,
                            overexposedPercent = overexposedPct,
                            zebraZones = zebraZones,
                            smileProbability = latestSmileProb,
                            detectedFaceCount = latestFaceCount,
                            autoLightBalance = lightBalance
                        )
                    )
                }
                .addOnCompleteListener {
                    faceBusy.set(false)
                    image.close()
                }
        } else {
            onResult(
                FrameTelemetryResult(
                    histogramBins = normalizedBins,
                    avgLuminance = avgLum,
                    overexposedPercent = overexposedPct,
                    zebraZones = zebraZones,
                    smileProbability = if (needSmile) latestSmileProb else 0f,
                    detectedFaceCount = if (needSmile) latestFaceCount else 0,
                    autoLightBalance = lightBalance
                )
            )
            image.close()
        }
    }

    private fun computeAutoLightBalance(avgLum: Float, overexposedPct: Float): AutoLightBalanceState {
        return when {
            avgLum < 72f -> AutoLightBalanceState(
                shadowLift = 0.28f,
                highlightCompress = 0.04f,
                warmthOffset = 0.02f,
                saturationBoost = 1.08f,
                contrastBoost = 1.10f,
                sceneLabel = "Night Lift"
            )
            overexposedPct > 3.5f || avgLum > 195f -> AutoLightBalanceState(
                shadowLift = 0.14f,
                highlightCompress = 0.24f,
                warmthOffset = 0.01f,
                saturationBoost = 1.14f,
                contrastBoost = 1.08f,
                sceneLabel = "HDR Sky Protect"
            )
            else -> AutoLightBalanceState(
                shadowLift = 0.09f,
                highlightCompress = 0.07f,
                warmthOffset = 0.015f,
                saturationBoost = 1.12f,
                contrastBoost = 1.06f,
                sceneLabel = "Auto Balanced"
            )
        }
    }

    fun close() {
        runCatching { faceDetector.close() }
    }
}
