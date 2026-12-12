package com.example.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import com.example.imaging.WatermarkRenderer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TimeLapseEncoder(
    private val context: Context,
    private val width: Int = 720,
    private val height: Int = 1280,
    private val fps: Int = 30
) {
    private var codec: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var muxer: MediaMuxer? = null
    private var trackIndex = -1
    private var muxerStarted = false
    private var tempFile: File? = null
    private var frameIndex = 0L
    private val bufferInfo = MediaCodec.BufferInfo()
    private val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var watermarkStamp: Bitmap? = null

    fun start(): Boolean {
        return try {
            val outFile = File(context.cacheDir, "timelapse_${System.currentTimeMillis()}.mp4")
            tempFile = outFile
            watermarkStamp = WatermarkRenderer.createVideoWatermarkStamp(
                context = context,
                stampWidthPx = (width * 0.56f).toInt(),
                stampHeightPx = (height * 0.068f).toInt()
            )

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()
            codec = encoder

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            trackIndex = -1
            muxerStarted = false
            frameIndex = 0L
            true
        } catch (_: Exception) {
            releaseInternal()
            false
        }
    }

    @Synchronized
    fun addFrame(bitmap: Bitmap) {
        val surface = inputSurface ?: return
        val encoder = codec ?: return
        try {
            val canvas: Canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching { surface.lockHardwareCanvas() }.getOrElse { surface.lockCanvas(null) }
            } else {
                surface.lockCanvas(null)
            }
            try {
                canvas.drawColor(android.graphics.Color.BLACK)
                val scale = maxOf(
                    width.toFloat() / bitmap.width.coerceAtLeast(1),
                    height.toFloat() / bitmap.height.coerceAtLeast(1)
                )
                val dx = (width - bitmap.width * scale) / 2f
                val dy = (height - bitmap.height * scale) / 2f
                val matrix = Matrix().apply {
                    postScale(scale, scale)
                    postTranslate(dx, dy)
                }
                canvas.drawBitmap(bitmap, matrix, drawPaint)

                // Permanent non-deletable "Taklish Smart 9 pro" watermark on every Time-Lapse frame
                watermarkStamp?.let { wm ->
                    val margin = 22f
                    canvas.drawBitmap(wm, width - wm.width - margin, height - wm.height - margin, null)
                }
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
            frameIndex++
            drainEncoder(encoder, endOfStream = false)
        } catch (_: Exception) {
            // Ignore transient frame drop on low-memory devices
        }
    }

    @Synchronized
    fun finishAndSaveToGallery(): Uri? {
        val encoder = codec ?: return null
        return try {
            drainEncoder(encoder, endOfStream = true)
            val file = tempFile
            releaseInternal()
            if (file != null && file.exists() && file.length() > 0L) {
                val uri = saveMp4ToMediaStore(file)
                file.delete()
                uri
            } else {
                file?.delete()
                null
            }
        } catch (_: Exception) {
            releaseInternal()
            null
        }
    }

    fun cancel() {
        releaseInternal()
        tempFile?.delete()
        tempFile = null
    }

    private fun drainEncoder(encoder: MediaCodec, endOfStream: Boolean) {
        if (endOfStream) {
            runCatching { encoder.signalEndOfInputStream() }
        }
        val currentMuxer = muxer ?: return
        while (true) {
            val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
            if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (!muxerStarted) {
                    trackIndex = currentMuxer.addTrack(encoder.outputFormat)
                    currentMuxer.start()
                    muxerStarted = true
                }
            } else if (outputIndex >= 0) {
                val encodedData = encoder.getOutputBuffer(outputIndex)
                if (encodedData != null && bufferInfo.size > 0 &&
                    (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                    muxerStarted
                ) {
                    encodedData.position(bufferInfo.offset)
                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                    currentMuxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                }
                encoder.releaseOutputBuffer(outputIndex, false)
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    break
                }
            }
        }
    }

    private fun saveMp4ToMediaStore(sourceFile: File): Uri? {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "LuminaPro_TL_$timestamp.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/LuminaPro")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    private fun releaseInternal() {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        codec = null
        runCatching { inputSurface?.release() }
        inputSurface = null
        if (muxerStarted) {
            runCatching { muxer?.stop() }
        }
        runCatching { muxer?.release() }
        muxer = null
        muxerStarted = false
        trackIndex = -1
        watermarkStamp?.recycle()
        watermarkStamp = null
    }
}
