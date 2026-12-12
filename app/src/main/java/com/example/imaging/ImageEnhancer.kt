package com.example.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import com.example.model.AspectRatioOption
import com.example.model.ColorPreset
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

object ImageEnhancer {

    fun toAndroidColorMatrix(preset: ColorPreset): ColorMatrix {
        return when (preset) {
            ColorPreset.NATURAL -> ColorMatrix()
            ColorPreset.GOLDEN_HOUR -> ColorMatrix(
                floatArrayOf(
                    1.12f, 0.04f, 0f, 0f, 10f,
                    0.02f, 1.04f, 0f, 0f, 4f,
                    0f, 0f, 0.86f, 0f, -6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ColorPreset.CINEMA -> ColorMatrix(
                floatArrayOf(
                    1.08f, -0.02f, 0.04f, 0f, -6f,
                    0f, 1.02f, 0.04f, 0f, -4f,
                    0.03f, 0.05f, 1.10f, 0f, 2f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ColorPreset.VIVID -> ColorMatrix().apply { setSaturation(1.32f) }.also { m ->
                val contrast = ColorMatrix(
                    floatArrayOf(
                        1.10f, 0f, 0f, 0f, -10f,
                        0f, 1.10f, 0f, 0f, -10f,
                        0f, 0f, 1.10f, 0f, -10f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                m.postConcat(contrast)
            }
            ColorPreset.WARM -> ColorMatrix(
                floatArrayOf(
                    1.10f, 0f, 0f, 0f, 12f,
                    0f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 0.90f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ColorPreset.SOFT_PORTRAIT -> ColorMatrix(
                floatArrayOf(
                    0.96f, 0.03f, 0.02f, 0f, 8f,
                    0.02f, 0.96f, 0.02f, 0f, 8f,
                    0.02f, 0.02f, 0.95f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ColorPreset.CRISP_BW -> ColorMatrix().apply { setSaturation(0f) }.also { m ->
                val contrast = ColorMatrix(
                    floatArrayOf(
                        1.18f, 0f, 0f, 0f, -18f,
                        0f, 1.18f, 0f, 0f, -18f,
                        0f, 0f, 1.18f, 0f, -18f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                m.postConcat(contrast)
            }
        }
    }

    fun toComposeColorMatrix(preset: ColorPreset): androidx.compose.ui.graphics.ColorMatrix {
        return androidx.compose.ui.graphics.ColorMatrix(toAndroidColorMatrix(preset).array)
    }

    fun transformOrientationAndCrop(
        source: Bitmap,
        rotationDegrees: Int,
        mirrorHorizontally: Boolean,
        aspectRatio: AspectRatioOption
    ): Bitmap {
        val matrix = Matrix()
        if (rotationDegrees != 0) {
            matrix.postRotate(rotationDegrees.toFloat())
        }
        if (mirrorHorizontally) {
            matrix.postScale(-1f, 1f)
        }
        val oriented = if (rotationDegrees != 0 || mirrorHorizontally) {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        val w = oriented.width
        val h = oriented.height
        val targetRatio = if (w >= h) 1f / aspectRatio.ratioValue else aspectRatio.ratioValue
        val currentRatio = w.toFloat() / h.toFloat()

        val cropped = if (abs(currentRatio - targetRatio) > 0.02f) {
            if (currentRatio > targetRatio) {
                val newW = (h * targetRatio).roundToInt().coerceIn(1, w)
                val x = (w - newW) / 2
                Bitmap.createBitmap(oriented, x, 0, newW, h)
            } else {
                val newH = (w / targetRatio).roundToInt().coerceIn(1, h)
                val y = (h - newH) / 2
                Bitmap.createBitmap(oriented, 0, y, w, newH)
            }
        } else {
            oriented
        }

        if (oriented !== source && oriented !== cropped) {
            oriented.recycle()
        }
        return cropped
    }

    fun stackFrames(frames: List<Bitmap>): Bitmap {
        if (frames.isEmpty()) throw IllegalArgumentException("Frames cannot be empty")
        if (frames.size == 1) return frames.first().copy(Bitmap.Config.ARGB_8888, true)

        val base = frames.first()
        val w = base.width
        val h = base.height
        val count = frames.size
        val accR = IntArray(w * h)
        val accG = IntArray(w * h)
        val accB = IntArray(w * h)
        val rowPixels = IntArray(w)

        for (frame in frames) {
            val scaled = if (frame.width != w || frame.height != h) {
                Bitmap.createScaledBitmap(frame, w, h, true)
            } else {
                frame
            }
            for (y in 0 until h) {
                scaled.getPixels(rowPixels, 0, w, 0, y, w, 1)
                val rowOffset = y * w
                for (x in 0 until w) {
                    val p = rowPixels[x]
                    val idx = rowOffset + x
                    accR[idx] += (p shr 16) and 0xFF
                    accG[idx] += (p shr 8) and 0xFF
                    accB[idx] += p and 0xFF
                }
            }
            if (scaled !== frame) scaled.recycle()
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val idx = rowOffset + x
                val r = (accR[idx] / count).coerceIn(0, 255)
                val g = (accG[idx] / count).coerceIn(0, 255)
                val b = (accB[idx] / count).coerceIn(0, 255)
                rowPixels[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            out.setPixels(rowPixels, 0, w, 0, y, w, 1)
        }
        return out
    }

    fun processCapture(
        context: Context,
        source: Bitmap,
        preset: ColorPreset,
        autoEnhance: Boolean,
        smartHdr: Boolean,
        nightBoost: Boolean,
        documentCrisp: Boolean,
        beautyStrength: Int,
        portraitBokehStrength: Int,
        applyPortraitSegmentation: Boolean,
        includeDateStamp: Boolean,
        burnPermanentWatermark: Boolean = true
    ): Bitmap {
        var working = downscaleIfHuge(source, maxDim = 2560)

        if (applyPortraitSegmentation && portraitBokehStrength > 0) {
            val bokehResult = applyPortraitBokeh(working, portraitBokehStrength)
            if (bokehResult !== working && working !== source) working.recycle()
            working = bokehResult
        }

        if (beautyStrength > 0) {
            val beautyResult = applySkinSmoothing(working, beautyStrength)
            if (beautyResult !== working && working !== source) working.recycle()
            working = beautyResult
        }

        if (nightBoost || smartHdr || autoEnhance || documentCrisp) {
            val enhanced = applyToneAndSharpness(
                src = working,
                autoEnhance = autoEnhance,
                smartHdr = smartHdr,
                nightBoost = nightBoost,
                documentCrisp = documentCrisp
            )
            if (enhanced !== working && working !== source) working.recycle()
            working = enhanced
        }

        if (preset != ColorPreset.NATURAL) {
            val filtered = applyColorPreset(working, preset)
            if (filtered !== working && working !== source) working.recycle()
            working = filtered
        }

        if (burnPermanentWatermark) {
            val stamped = WatermarkRenderer.burnOnBitmap(
                context = context,
                source = working,
                includeDateStamp = includeDateStamp
            )
            if (stamped !== working && working !== source) working.recycle()
            working = stamped
        }

        return working
    }

    private fun downscaleIfHuge(src: Bitmap, maxDim: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= maxDim) return src
        val scale = maxDim.toFloat() / longest.toFloat()
        val nw = (src.width * scale).roundToInt().coerceAtLeast(1)
        val nh = (src.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    fun applyColorPreset(src: Bitmap, preset: ColorPreset): Bitmap {
        if (preset == ColorPreset.NATURAL) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(toAndroidColorMatrix(preset))
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun applyToneAndSharpness(
        src: Bitmap,
        autoEnhance: Boolean,
        smartHdr: Boolean,
        nightBoost: Boolean,
        documentCrisp: Boolean
    ): Bitmap {
        val w = src.width
        val h = src.height
        val lut = IntArray(256)
        for (i in 0..255) {
            var v = i / 255.0
            if (nightBoost) {
                v = v.pow(0.68) * 0.94 + 0.04
            } else if (smartHdr) {
                val shadowLift = if (v < 0.45) v + 0.09 * (1.0 - v / 0.45) * v else v
                val highlightSave = if (shadowLift > 0.80) 0.80 + (shadowLift - 0.80) * 0.85 else shadowLift
                v = highlightSave
            }
            if (autoEnhance && !documentCrisp) {
                v = v - 0.045 * kotlin.math.sin(2.0 * Math.PI * v)
            }
            if (documentCrisp) {
                v = ((v - 0.5) * 1.48 + 0.54).coerceIn(0.0, 1.0)
            }
            lut[i] = (v * 255.0).roundToInt().coerceIn(0, 255)
        }

        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (idx in pixels.indices) {
            val p = pixels[idx]
            val r = lut[(p shr 16) and 0xFF]
            val g = lut[(p shr 8) and 0xFF]
            val b = lut[p and 0xFF]
            pixels[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        val sharpStrength = when {
            documentCrisp -> 0.55f
            autoEnhance -> 0.22f
            else -> 0f
        }

        if (sharpStrength > 0f && w > 4 && h > 4) {
            val outPixels = pixels.clone()
            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val idx = row + x
                    val c = pixels[idx]
                    val up = pixels[idx - w]
                    val down = pixels[idx + w]
                    val left = pixels[idx - 1]
                    val right = pixels[idx + 1]

                    val cr = (c shr 16) and 0xFF
                    val cg = (c shr 8) and 0xFF
                    val cb = c and 0xFF

                    val avgR = (((up shr 16) and 0xFF) + ((down shr 16) and 0xFF) +
                        ((left shr 16) and 0xFF) + ((right shr 16) and 0xFF)) shr 2
                    val avgG = (((up shr 8) and 0xFF) + ((down shr 8) and 0xFF) +
                        ((left shr 8) and 0xFF) + ((right shr 8) and 0xFF)) shr 2
                    val avgB = ((up and 0xFF) + (down and 0xFF) + (left and 0xFF) + (right and 0xFF)) shr 2

                    val nr = (cr + (cr - avgR) * sharpStrength).roundToInt().coerceIn(0, 255)
                    val ng = (cg + (cg - avgG) * sharpStrength).roundToInt().coerceIn(0, 255)
                    val nb = (cb + (cb - avgB) * sharpStrength).roundToInt().coerceIn(0, 255)
                    outPixels[idx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            out.setPixels(outPixels, 0, w, 0, 0, w, h)
            return out
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun applySkinSmoothing(src: Bitmap, strengthPercent: Int): Bitmap {
        val factor = (strengthPercent.coerceIn(0, 100) / 100f) * 0.65f
        if (factor <= 0.01f) return src
        val w = src.width
        val h = src.height

        val sw = (w / 4).coerceAtLeast(16)
        val sh = (h / 4).coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(src, sw, sh, true)
        val blurred = Bitmap.createScaledBitmap(small, w, h, true)
        small.recycle()

        val srcPixels = IntArray(w * h)
        val blurPixels = IntArray(w * h)
        src.getPixels(srcPixels, 0, w, 0, 0, w, h)
        blurred.getPixels(blurPixels, 0, w, 0, 0, w, h)
        blurred.recycle()

        for (i in srcPixels.indices) {
            val sp = srcPixels[i]
            val r = (sp shr 16) and 0xFF
            val g = (sp shr 8) and 0xFF
            val b = sp and 0xFF

            val isSkin = r > 80 && g > 35 && b > 18 &&
                r > g && r > b &&
                (r - min(g, b)) > 12 && abs(r - g) > 10

            if (isSkin) {
                val bp = blurPixels[i]
                val br = (bp shr 16) and 0xFF
                val bg = (bp shr 8) and 0xFF
                val bb = bp and 0xFF

                val edgeDelta = (abs(r - br) + abs(g - bg) + abs(b - bb)) / 3f
                val localWeight = factor * (1f - (edgeDelta / 48f).coerceIn(0f, 0.85f))

                val nr = (r + (br - r) * localWeight).roundToInt().coerceIn(0, 255)
                val ng = (g + (bg - g) * localWeight).roundToInt().coerceIn(0, 255)
                val nb = (b + (bb - b) * localWeight).roundToInt().coerceIn(0, 255)
                srcPixels[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(srcPixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyPortraitBokeh(src: Bitmap, bokehStrength: Int): Bitmap {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        val segmenter = Segmentation.getClient(options)

        return try {
            val input = InputImage.fromBitmap(src, 0)
            val mask = Tasks.await(segmenter.process(input))
            val maskW = mask.width
            val maskH = mask.height
            val buffer = mask.buffer
            buffer.rewind()

            val confidences = FloatArray(maskW * maskH)
            var personPixels = 0
            for (i in confidences.indices) {
                val conf = buffer.float
                confidences[i] = conf
                if (conf > 0.6f) personPixels++
            }

            if (personPixels < (confidences.size * 0.03f)) {
                return src
            }

            val blurScale = (0.28f - (bokehStrength / 100f) * 0.18f).coerceIn(0.08f, 0.30f)
            val bw = (src.width * blurScale).roundToInt().coerceAtLeast(24)
            val bh = (src.height * blurScale).roundToInt().coerceAtLeast(24)
            val small = Bitmap.createScaledBitmap(src, bw, bh, true)
            val passes = if (bokehStrength > 60) 2 else 1
            var tempSmall = small
            repeat(passes) {
                val down = Bitmap.createScaledBitmap(
                    tempSmall,
                    (bw * 0.7f).roundToInt().coerceAtLeast(16),
                    (bh * 0.7f).roundToInt().coerceAtLeast(16),
                    true
                )
                val up = Bitmap.createScaledBitmap(down, bw, bh, true)
                down.recycle()
                if (tempSmall !== small) tempSmall.recycle()
                tempSmall = up
            }
            val blurredBg = Bitmap.createScaledBitmap(tempSmall, src.width, src.height, true)
            if (tempSmall !== small) tempSmall.recycle()
            small.recycle()

            val w = src.width
            val h = src.height
            val fgPixels = IntArray(w * h)
            val bgPixels = IntArray(w * h)
            src.getPixels(fgPixels, 0, w, 0, 0, w, h)
            blurredBg.getPixels(bgPixels, 0, w, 0, 0, w, h)
            blurredBg.recycle()

            for (y in 0 until h) {
                val my = ((y * maskH) / h).coerceIn(0, maskH - 1)
                val rowOff = y * w
                val maskRow = my * maskW
                for (x in 0 until w) {
                    val mx = ((x * maskW) / w).coerceIn(0, maskW - 1)
                    val conf = confidences[maskRow + mx].coerceIn(0f, 1f)
                    val alpha = ((conf - 0.32f) / 0.45f).coerceIn(0f, 1f)
                    if (alpha < 0.99f) {
                        val idx = rowOff + x
                        val fg = fgPixels[idx]
                        val bg = bgPixels[idx]
                        val r = (((fg shr 16) and 0xFF) * alpha + ((bg shr 16) and 0xFF) * (1f - alpha)).roundToInt()
                        val g = (((fg shr 8) and 0xFF) * alpha + ((bg shr 8) and 0xFF) * (1f - alpha)).roundToInt()
                        val b = ((fg and 0xFF) * alpha + (bg and 0xFF) * (1f - alpha)).roundToInt()
                        fgPixels[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
            }

            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            out.setPixels(fgPixels, 0, w, 0, 0, w, h)
            out
        } catch (_: Exception) {
            src
        } finally {
            runCatching { segmenter.close() }
        }
    }

    fun rotateAndStraighten(src: Bitmap, rotate90Count: Int, straightenDeg: Float): Bitmap {
        val totalDeg = (rotate90Count * 90f) + straightenDeg
        if (abs(totalDeg) < 0.1f) return src
        val matrix = Matrix().apply { postRotate(totalDeg) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    fun cropRatio(src: Bitmap, targetRatio: Float?): Bitmap {
        if (targetRatio == null) return src
        val w = src.width
        val h = src.height
        val current = w.toFloat() / h.toFloat()
        return if (current > targetRatio) {
            val nw = (h * targetRatio).roundToInt().coerceIn(1, w)
            Bitmap.createBitmap(src, (w - nw) / 2, 0, nw, h)
        } else {
            val nh = (w / targetRatio).roundToInt().coerceIn(1, h)
            Bitmap.createBitmap(src, 0, (h - nh) / 2, w, nh)
        }
    }
}
