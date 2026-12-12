package com.example.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import androidx.core.content.ContextCompat
import com.example.imaging.ImageEnhancer
import com.example.imaging.WatermarkRenderer
import com.example.model.ColorPreset
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Fallback H.264 + AAC MP4 recorder used automatically when CameraX VideoCapabilities
 * reports no supported EncoderProfiles (e.g. virtual/emulator cameras or legacy HALs).
 * Burns the permanent "Taklish Smart 9 pro" Bold Serif watermark and applies live color presets.
 */
class FallbackVideoMp4Recorder(
    private val context: Context,
    private val width: Int,
    private val height: Int,
    private val bitrate: Int,
    private val fps: Int = 24,
    private val colorPresetProvider: () -> ColorPreset,
    private val isMutedProvider: () -> Boolean,
    private val onAudioDb: (Float) -> Unit
) {
    private val isRunning = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)

    private var videoCodec: MediaCodec? = null
    private var videoInputSurface: Surface? = null
    private var audioCodec: MediaCodec? = null
    private var audioRecord: AudioRecord? = null
    private var muxer: MediaMuxer? = null

    private val muxerLock = Any()
    private var pendingVideoFormat: MediaFormat? = null
    private var pendingAudioFormat: MediaFormat? = null
    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var muxerStarted = false
    private var expectAudioTrack = false

    private var tempFile: File? = null
    private var watermarkStamp: Bitmap? = null
    private val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private var audioThread: Thread? = null
    private var frameCount = 0L

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        return try {
            val outFile = File(context.cacheDir, "lumina_vid_${System.currentTimeMillis()}.mp4")
            tempFile = outFile
            watermarkStamp = WatermarkRenderer.createVideoWatermarkStamp(
                context = context,
                stampWidthPx = (width * 0.56f).toInt(),
                stampHeightPx = (height * 0.068f).toInt()
            )

            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val vCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            vCodec.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            videoInputSurface = vCodec.createInputSurface()
            vCodec.start()
            videoCodec = vCodec

            val hasAudioPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            if (hasAudioPerm) {
                expectAudioTrack = setupAudioEncoderAndMic()
            } else {
                expectAudioTrack = false
            }

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            isRunning.set(true)
            isPaused.set(false)
            frameCount = 0L

            if (expectAudioTrack) {
                startAudioLoop()
            }
            true
        } catch (_: Exception) {
            releaseInternal()
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun setupAudioEncoderAndMic(): Boolean {
        val sampleRate = 44100
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false

        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf.coerceAtLeast(4096)
            )
        } catch (_: Exception) {
            null
        } ?: return false

        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return false
        }

        return try {
            val aFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            val aCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            aCodec.configure(aFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            aCodec.start()
            audioRecord = rec
            audioCodec = aCodec
            true
        } catch (_: Exception) {
            runCatching { rec.release() }
            false
        }
    }

    private fun startAudioLoop() {
        val rec = audioRecord ?: return
        val aCodec = audioCodec ?: return
        audioThread = Thread {
            val sampleRate = 44100
            val pcmShorts = ShortArray(1024)
            val pcmBytes = ByteArray(pcmShorts.size * 2)
            var totalSamples = 0L
            val aInfo = MediaCodec.BufferInfo()

            runCatching { rec.startRecording() }
            while (isRunning.get()) {
                val read = runCatching { rec.read(pcmShorts, 0, pcmShorts.size) }.getOrDefault(0)
                if (read > 0) {
                    val paused = isPaused.get()
                    val muted = isMutedProvider()
                    if (!paused) {
                        if (muted) {
                            pcmBytes.fill(0)
                            onAudioDb(-60f)
                        } else {
                            var sumSq = 0.0
                            for (i in 0 until read) {
                                val s = pcmShorts[i]
                                val norm = s.toDouble() / 32768.0
                                sumSq += norm * norm
                                pcmBytes[i * 2] = (s.toInt() and 0xFF).toByte()
                                pcmBytes[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
                            }
                            val rms = sqrt(sumSq / read).coerceAtLeast(1e-6)
                            val db = (20.0 * log10(rms)).toFloat().coerceIn(-60f, 0f)
                            onAudioDb(db)
                        }

                        val inIdx = runCatching { aCodec.dequeueInputBuffer(5_000L) }.getOrDefault(-1)
                        if (inIdx >= 0) {
                            val buf = aCodec.getInputBuffer(inIdx)
                            if (buf != null) {
                                buf.clear()
                                val byteCount = (read * 2).coerceAtMost(buf.remaining())
                                buf.put(pcmBytes, 0, byteCount)
                                val ptsUs = (totalSamples * 1_000_000L) / sampleRate
                                aCodec.queueInputBuffer(inIdx, 0, byteCount, ptsUs, 0)
                                totalSamples += read
                            }
                        }
                    }
                }
                drainCodec(aCodec, aInfo, isVideo = false, endOfStream = false)
            }

            // Signal audio EOS
            val eosIdx = runCatching { aCodec.dequeueInputBuffer(10_000L) }.getOrDefault(-1)
            if (eosIdx >= 0) {
                val ptsUs = (totalSamples * 1_000_000L) / sampleRate
                runCatching {
                    aCodec.queueInputBuffer(eosIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                }
            }
            drainCodec(aCodec, aInfo, isVideo = false, endOfStream = true)
            runCatching { rec.stop() }
        }.apply {
            name = "LuminaFallbackAudio"
            start()
        }
    }

    fun setPaused(paused: Boolean) {
        isPaused.set(paused)
    }

    @Synchronized
    fun encodeFrame(bitmap: Bitmap) {
        if (!isRunning.get() || isPaused.get()) return
        val surface = videoInputSurface ?: return
        val vCodec = videoCodec ?: return
        try {
            val canvas: Canvas = surface.lockCanvas(null)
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
                val preset = colorPresetProvider()
                drawPaint.colorFilter = if (preset == ColorPreset.NATURAL) {
                    null
                } else {
                    ColorMatrixColorFilter(ImageEnhancer.toAndroidColorMatrix(preset))
                }
                canvas.drawBitmap(bitmap, matrix, drawPaint)

                // Permanent non-deletable "Taklish Smart 9 pro" watermark
                watermarkStamp?.let { wm ->
                    val margin = 22f
                    canvas.drawBitmap(wm, width - wm.width - margin, height - wm.height - margin, null)
                }
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
            frameCount++
            drainCodec(vCodec, MediaCodec.BufferInfo(), isVideo = true, endOfStream = false)
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun stopAndSaveToGallery(): Uri? {
        if (!isRunning.getAndSet(false)) return null
        val vCodec = videoCodec
        if (vCodec != null) {
            runCatching { vCodec.signalEndOfInputStream() }
            drainCodec(vCodec, MediaCodec.BufferInfo(), isVideo = true, endOfStream = true)
        }
        runCatching { audioThread?.join(1500L) }
        audioThread = null

        val file = tempFile
        releaseInternal()
        return if (file != null && file.exists() && file.length() > 0L) {
            val uri = saveMp4ToMediaStore(file)
            file.delete()
            uri
        } else {
            file?.delete()
            null
        }
    }

    private fun drainCodec(
        codec: MediaCodec,
        info: MediaCodec.BufferInfo,
        isVideo: Boolean,
        endOfStream: Boolean
    ) {
        while (true) {
            val outIdx = runCatching { codec.dequeueOutputBuffer(info, 5_000L) }.getOrDefault(MediaCodec.INFO_TRY_AGAIN_LATER)
            if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
                // Avoid infinite spin if audio/video hasn't started muxer
                if (!muxerStarted) break
            } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                synchronized(muxerLock) {
                    if (isVideo) {
                        pendingVideoFormat = codec.outputFormat
                    } else {
                        pendingAudioFormat = codec.outputFormat
                    }
                    tryStartMuxerLocked()
                }
            } else if (outIdx >= 0) {
                val data = codec.getOutputBuffer(outIdx)
                if (data != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    synchronized(muxerLock) {
                        if (muxerStarted) {
                            val trackIdx = if (isVideo) videoTrackIndex else audioTrackIndex
                            if (trackIdx >= 0) {
                                data.position(info.offset)
                                data.limit(info.offset + info.size)
                                runCatching { muxer?.writeSampleData(trackIdx, data, info) }
                            }
                        }
                    }
                }
                runCatching { codec.releaseOutputBuffer(outIdx, false) }
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    break
                }
            }
        }
    }

    private fun tryStartMuxerLocked() {
        val m = muxer ?: return
        if (muxerStarted) return
        val vFmt = pendingVideoFormat ?: return
        if (expectAudioTrack && pendingAudioFormat == null) return

        videoTrackIndex = m.addTrack(vFmt)
        pendingAudioFormat?.let { aFmt ->
            audioTrackIndex = m.addTrack(aFmt)
        }
        m.start()
        muxerStarted = true
    }

    private fun saveMp4ToMediaStore(sourceFile: File): Uri? {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "LuminaPro_VID_$timestamp.mp4")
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
                sourceFile.inputStream().use { input -> input.copyTo(out) }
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

    fun release() {
        isRunning.set(false)
        runCatching { audioThread?.join(500L) }
        releaseInternal()
        tempFile?.delete()
        tempFile = null
    }

    private fun releaseInternal() {
        runCatching { videoCodec?.stop() }
        runCatching { videoCodec?.release() }
        videoCodec = null
        runCatching { videoInputSurface?.release() }
        videoInputSurface = null

        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { audioCodec?.stop() }
        runCatching { audioCodec?.release() }
        audioCodec = null

        synchronized(muxerLock) {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            muxer = null
            muxerStarted = false
            videoTrackIndex = -1
            audioTrackIndex = -1
            pendingVideoFormat = null
            pendingAudioFormat = null
        }
        watermarkStamp?.recycle()
        watermarkStamp = null
    }
}
