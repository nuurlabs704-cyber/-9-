package com.example.camera

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Remuxes the untouched H.264 video track while applying Clean Voice DSP
 * (85Hz wind/rumble high-pass filter, adaptive noise gate, vocal clarity gain,
 * and soft peak limiter) to the audio track of a recorded MP4 video.
 */
object CleanVoiceAudioPostProcessor {

    suspend fun enhanceVideoAudioInPlace(context: Context, videoUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val tempInput = File(context.cacheDir, "cv_in_${System.currentTimeMillis()}.mp4")
            val tempOutput = File(context.cacheDir, "cv_out_${System.currentTimeMillis()}.mp4")
            try {
                context.contentResolver.openInputStream(videoUri)?.use { input ->
                    tempInput.outputStream().use { out -> input.copyTo(out) }
                } ?: return@withContext false

                val ok = processMp4File(tempInput, tempOutput)
                if (!ok || !tempOutput.exists() || tempOutput.length() < 1024L) {
                    return@withContext false
                }

                context.contentResolver.openOutputStream(videoUri, "wt")?.use { out ->
                    tempOutput.inputStream().use { input -> input.copyTo(out) }
                } ?: return@withContext false

                true
            } catch (_: Exception) {
                false
            } finally {
                tempInput.delete()
                tempOutput.delete()
            }
        }

    private fun processMp4File(inputFile: File, outputFile: File): Boolean {
        val extractor = MediaExtractor()
        extractor.setDataSource(inputFile.absolutePath)

        var videoTrackIdx = -1
        var audioTrackIdx = -1
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("video/") && videoTrackIdx == -1) videoTrackIdx = i
            if (mime.startsWith("audio/") && audioTrackIdx == -1) audioTrackIdx = i
        }
        if (videoTrackIdx == -1 || audioTrackIdx == -1) {
            extractor.release()
            return false
        }

        val audioInFormat = extractor.getTrackFormat(audioTrackIdx)
        val decodedPcm = decodeAndCleanPcm(inputFile, audioTrackIdx, audioInFormat)
        if (decodedPcm == null || decodedPcm.samples.isEmpty()) {
            extractor.release()
            return false
        }

        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val videoFormat = extractor.getTrackFormat(videoTrackIdx)
        val muxVideoTrack = muxer.addTrack(videoFormat)

        val outSampleRate = decodedPcm.sampleRate
        val outChannels = decodedPcm.channelCount
        val aacFormat = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            outSampleRate,
            outChannels
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        encoder.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()

        // First copy video samples after muxer starts once AAC format is ready
        val encodedAudioChunks = encodePcmToAac(encoder, decodedPcm)
        encoder.stop()
        encoder.release()

        if (encodedAudioChunks.second == null || encodedAudioChunks.first.isEmpty()) {
            muxer.release()
            extractor.release()
            return false
        }

        val muxAudioTrack = muxer.addTrack(encodedAudioChunks.second!!)
        muxer.start()

        // Write Video Samples untouched
        extractor.selectTrack(videoTrackIdx)
        val vBuf = ByteBuffer.allocateDirect(512 * 1024)
        val vInfo = MediaCodec.BufferInfo()
        while (true) {
            val size = extractor.readSampleData(vBuf, 0)
            if (size < 0) break
            vInfo.offset = 0
            vInfo.size = size
            vInfo.presentationTimeUs = extractor.sampleTime
            vInfo.flags = extractor.sampleFlags
            muxer.writeSampleData(muxVideoTrack, vBuf, vInfo)
            extractor.advance()
        }

        // Write Cleaned Audio Samples
        for ((bytes, ptsUs, flags) in encodedAudioChunks.first) {
            val info = MediaCodec.BufferInfo().apply {
                set(0, bytes.size, ptsUs, flags)
            }
            muxer.writeSampleData(muxAudioTrack, ByteBuffer.wrap(bytes), info)
        }

        muxer.stop()
        muxer.release()
        extractor.release()
        return true
    }

    private data class CleanPcmResult(
        val samples: ShortArray,
        val sampleRate: Int,
        val channelCount: Int
    )

    private fun decodeAndCleanPcm(
        file: File,
        audioTrackIdx: Int,
        inFormat: MediaFormat
    ): CleanPcmResult? {
        val mime = inFormat.getString(MediaFormat.KEY_MIME) ?: return null
        var sampleRate = inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

        val extractor = MediaExtractor()
        extractor.setDataSource(file.absolutePath)
        extractor.selectTrack(audioTrackIdx)

        val decoder = MediaCodec.createDecoderByType(mime)
        decoder.configure(inFormat, null, null, 0)
        decoder.start()

        val pcmOut = ArrayList<Short>(sampleRate * channels * 4)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false

        // High-pass wind filter state + envelope follower
        var prevIn = 0f
        var prevOut = 0f
        val hpAlpha = 0.968f // ~85Hz cutoff at 44.1kHz/48kHz
        var env = 0f

        while (!outputDone) {
            if (!inputDone) {
                val inIdx = decoder.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val buf = decoder.getInputBuffer(inIdx)!!
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }

            val outIdx = decoder.dequeueOutputBuffer(info, 10_000L)
            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val outFmt = decoder.outputFormat
                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else if (outIdx >= 0) {
                val outBuf = decoder.getOutputBuffer(outIdx)
                if (outBuf != null && info.size > 0) {
                    outBuf.position(info.offset)
                    outBuf.limit(info.offset + info.size)
                    val shortBuf = outBuf.order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    while (shortBuf.hasRemaining()) {
                        val raw = shortBuf.get() / 32768f
                        // 1) High-pass wind/rumble filter
                        val hp = hpAlpha * (prevOut + raw - prevIn)
                        prevIn = raw
                        prevOut = hp

                        // 2) Smooth envelope & adaptive noise gate
                        val absVal = abs(hp)
                        env = if (absVal > env) 0.1f * absVal + 0.9f * env else 0.004f * absVal + 0.996f * env
                        val gateGain = if (env < 0.012f) (env / 0.012f).coerceIn(0.22f, 1f) else 1f

                        // 3) Clean Voice presence gain + soft tanh peak limiter
                        val boosted = tanh((hp * gateGain * 1.45).toDouble()).toFloat()
                        pcmOut.add((boosted * 31500f).roundToInt().coerceIn(-32767, 32767).toShort())
                    }
                }
                decoder.releaseOutputBuffer(outIdx, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    outputDone = true
                }
            }
        }

        decoder.stop()
        decoder.release()
        extractor.release()

        return CleanPcmResult(pcmOut.toShortArray(), sampleRate, channels)
    }

    private fun encodePcmToAac(
        encoder: MediaCodec,
        pcm: CleanPcmResult
    ): Pair<List<Triple<ByteArray, Long, Int>>, MediaFormat?> {
        val packets = mutableListOf<Triple<ByteArray, Long, Int>>()
        var outFormat: MediaFormat? = null
        val info = MediaCodec.BufferInfo()
        val samples = pcm.samples
        var sampleCursor = 0
        var inputDone = false
        var outputDone = false
        val frameRateDiv = pcm.sampleRate * pcm.channelCount

        while (!outputDone) {
            if (!inputDone) {
                val inIdx = encoder.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val buf = encoder.getInputBuffer(inIdx)!!
                    buf.clear()
                    val maxShorts = buf.remaining() / 2
                    val toWrite = minOf(maxShorts, samples.size - sampleCursor)
                    if (toWrite <= 0) {
                        val ptsUs = (sampleCursor.toLong() * 1_000_000L) / frameRateDiv
                        encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        val ptsUs = (sampleCursor.toLong() * 1_000_000L) / frameRateDiv
                        for (i in 0 until toWrite) {
                            val s = samples[sampleCursor + i].toInt()
                            buf.put((s and 0xFF).toByte())
                            buf.put(((s shr 8) and 0xFF).toByte())
                        }
                        sampleCursor += toWrite
                        encoder.queueInputBuffer(inIdx, 0, toWrite * 2, ptsUs, 0)
                    }
                }
            }

            val outIdx = encoder.dequeueOutputBuffer(info, 10_000L)
            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                outFormat = encoder.outputFormat
            } else if (outIdx >= 0) {
                val outBuf = encoder.getOutputBuffer(outIdx)
                if (outBuf != null && info.size > 0 &&
                    (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                ) {
                    outBuf.position(info.offset)
                    outBuf.limit(info.offset + info.size)
                    val data = ByteArray(info.size)
                    outBuf.get(data)
                    packets.add(Triple(data, info.presentationTimeUs, info.flags))
                }
                encoder.releaseOutputBuffer(outIdx, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    outputDone = true
                }
            }
        }
        return packets to outFormat
    }
}
