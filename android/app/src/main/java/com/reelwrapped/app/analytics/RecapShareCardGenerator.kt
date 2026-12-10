package com.reelwrapped.app.analytics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a shareable 1080x1350 PNG recap card from real tracked WrappedRecapSummary data
 * for sharing to Instagram Stories, WhatsApp, or the Android share sheet.
 */
object RecapShareCardGenerator {

    fun generatePngUri(
        context: Context,
        recap: WrappedRecapSummary,
        includeCreatorHandle: Boolean,
        includeAccountUsername: Boolean = false
    ): Uri {
        val width = 1080
        val height = 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Dark charcoal background with subtle electric purple/magenta accent bar
        val bgPaint = Paint().apply {
            color = Color.parseColor("#0E0E12")
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val accentPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), 0f,
                Color.parseColor("#8B5CF6"),
                Color.parseColor("#EC4899"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), 18f, accentPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 68f
            isFakeBoldText = true
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8B5CF6")
            textSize = 32f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CA3AF")
            textSize = 26f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            isFakeBoldText = true
        }

        canvas.drawText("ReelWrapped", 80f, 130f, titlePaint)
        val rangeLine = if (includeAccountUsername && !recap.accountLabel.isNullOrBlank()) {
            "${recap.accountLabel} · ${recap.trackedDateRange}"
        } else {
            "Range: ${recap.trackedDateRange}"
        }
        canvas.drawText(rangeLine, 80f, 185f, subtitlePaint)

        var y = 310f
        fun drawStat(label: String, value: String) {
            canvas.drawText(label, 80f, y, labelPaint)
            canvas.drawText(value, 80f, y + 58f, valuePaint)
            y += 150f
        }

        drawStat("REELS DETECTED", "${recap.totalTransitions} Reels · ${recap.totalDurationMinutes} min")
        drawStat("REEL PERSONALITY", recap.reelPersonality)
        drawStat("TOP GENRE", recap.topGenre ?: "Not enough data")
        if (includeCreatorHandle) {
            drawStat("TOP CREATOR", recap.topCreator?.let { "@$it" } ?: "Not enough data")
        }
        drawStat("AUDIO ERA", recap.audioEra.topAudioLabel ?: "No audio metadata yet")
        drawStat("ALGORITHM EVOLUTION", recap.algorithmEvolutionNote.take(36))

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F97316")
            textSize = 26f
        }
        canvas.drawText("Generated on-device · Metadata-only · No screen recording", 80f, 1270f, footerPaint)

        val outDir = File(context.cacheDir, "recaps").apply { mkdirs() }
        val outFile = File(outDir, "reelwrapped_recap.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bitmap.recycle()

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }
}
