package com.oncheck.app.data.local

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.oncheck.app.domain.model.ExpenseShareCard
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Desenha o cartão de resumo em JPEG, sem observação, local ou identificador. */
internal object ExpenseShareCardRenderer {
    private const val WIDTH = 1080
    private const val HEIGHT = 720
    private const val JPEG_QUALITY = 90
    private const val PADDING = 72f
    private const val CARD_ERROR = "Não foi possível compartilhar o cartão."

    fun writeJpeg(
        card: ExpenseShareCard,
        destination: File,
    ) {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        try {
            draw(Canvas(bitmap), card)
            FileOutputStream(destination).use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) {
                    throw IOException(CARD_ERROR)
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun draw(
        canvas: Canvas,
        card: ExpenseShareCard,
    ) {
        canvas.drawColor(Color.WHITE)
        val titlePaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1B5E20")
                textSize = 40f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        val merchantPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#212121")
                textSize = 56f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        val amountPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1B5E20")
                textSize = 80f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        val bodyPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#424242")
                textSize = 44f
                typeface = Typeface.SANS_SERIF
            }

        var y = 120f
        canvas.drawText("OnCheck", PADDING, y, titlePaint)
        y += 100f
        canvas.drawText(ellipsize(card.merchantName, merchantPaint), PADDING, y, merchantPaint)
        y += 120f
        canvas.drawText(card.amountLabel, PADDING, y, amountPaint)
        y += 90f
        canvas.drawText(card.dateLabel, PADDING, y, bodyPaint)
        y += 70f
        canvas.drawText(ellipsize(card.categoryLabel, bodyPaint), PADDING, y, bodyPaint)
    }

    private fun ellipsize(
        text: String,
        paint: Paint,
    ): String {
        val maxWidth = WIDTH - PADDING * 2
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.take(end) + ellipsis) > maxWidth) {
            end--
        }
        return if (end == 0) ellipsis else text.take(end) + ellipsis
    }
}
