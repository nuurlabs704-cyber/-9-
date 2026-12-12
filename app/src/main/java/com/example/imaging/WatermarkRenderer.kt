package com.example.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Permanent, non-removable "Taklish Smart 9 pro" Bold Serif watermark renderer
 * stamped directly onto photo pixels and video/time-lapse frames with zero background box
 * (clean native smartphone camera watermark style).
 */
object WatermarkRenderer {

    const val PERMANENT_WATERMARK_TEXT = "Taklish Smart 9 pro"

    private fun getBoldSerifTypeface(context: Context): Typeface {
        val loaded = runCatching {
            ResourcesCompat.getFont(context, R.font.playfair_display)
        }.getOrNull()
        return if (loaded != null) {
            Typeface.create(loaded, Typeface.BOLD)
        } else {
            Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
    }

    fun burnOnBitmap(
        context: Context,
        source: Bitmap,
        includeDateStamp: Boolean = false
    ): Bitmap {
        val out = if (source.isMutable && source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val minDim = minOf(w, h)

        val textSize = (minDim * 0.036f).coerceIn(22f, 70f)
        val subSize = (textSize * 0.56f).coerceIn(13f, 36f)
        val margin = (minDim * 0.034f).coerceIn(18f, 56f)
        val serifBold = getBoldSerifTypeface(context)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(242, 255, 255, 255)
            this.textSize = textSize
            typeface = serifBold
            textAlign = Paint.Align.RIGHT
            setShadowLayer(textSize * 0.16f, 0f, textSize * 0.07f, Color.argb(190, 0, 0, 0))
        }

        val anchorX = w - margin
        if (includeDateStamp) {
            val dateText = SimpleDateFormat("yyyy.MM.dd  HH:mm", Locale.US).format(Date())
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(228, 240, 242, 248)
                this.textSize = subSize
                typeface = Typeface.MONOSPACE
                textAlign = Paint.Align.RIGHT
                setShadowLayer(subSize * 0.18f, 0f, subSize * 0.08f, Color.argb(185, 0, 0, 0))
            }
            val subBaseline = h - margin
            val mainBaseline = subBaseline - subSize * 1.32f
            canvas.drawText(PERMANENT_WATERMARK_TEXT, anchorX, mainBaseline, textPaint)
            canvas.drawText(dateText, anchorX, subBaseline, subPaint)
        } else {
            val mainBaseline = h - margin
            canvas.drawText(PERMANENT_WATERMARK_TEXT, anchorX, mainBaseline, textPaint)
        }

        return out
    }

    /**
     * Generates a clean transparent RGBA bitmap of the permanent watermark text (zero background)
     * for OpenGL video compositing and MediaCodec Surface overlays.
     */
    fun createVideoWatermarkStamp(context: Context, stampWidthPx: Int = 520, stampHeightPx: Int = 88): Bitmap {
        val bmp = Bitmap.createBitmap(stampWidthPx, stampHeightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val serifBold = getBoldSerifTypeface(context)
        val textSize = (stampHeightPx * 0.48f).coerceIn(22f, 54f)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(242, 255, 255, 255)
            this.textSize = textSize
            typeface = serifBold
            textAlign = Paint.Align.RIGHT
            setShadowLayer(textSize * 0.16f, 0f, textSize * 0.07f, Color.argb(195, 0, 0, 0))
        }

        val rightEdge = stampWidthPx - 8f
        val baseline = (stampHeightPx / 2f) + (textSize * 0.34f)
        canvas.drawText(PERMANENT_WATERMARK_TEXT, rightEdge, baseline, textPaint)
        return bmp
    }

    fun drawWatermarkOnVideoCanvas(context: Context, canvas: Canvas, frameW: Int, frameH: Int) {
        val stamp = createVideoWatermarkStamp(
            context = context,
            stampWidthPx = (frameW * 0.56f).roundToInt().coerceIn(280, 620),
            stampHeightPx = (frameH * 0.064f).roundToInt().coerceIn(52, 104)
        )
        val margin = (minOf(frameW, frameH) * 0.032f).coerceAtLeast(16f)
        canvas.drawBitmap(
            stamp,
            frameW - stamp.width - margin,
            frameH - stamp.height - margin,
            null
        )
        stamp.recycle()
    }
}
