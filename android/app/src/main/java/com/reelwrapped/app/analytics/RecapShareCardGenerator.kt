package com.reelwrapped.app.analytics

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withTranslation
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.ui.theme.FontRegistry
import com.reelwrapped.app.ui.theme.HeroStyle
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.toHexRgb
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat

/**
 * Renders shareable PNG recap cards (both 1080x1350 and 1080x1920 9:16 Stories) from real
 * tracked WrappedRecapSummary data using the active export theme's bundled TTF typography and
 * automatic Devanagari fallback for Hindi/Hinglish text.
 */
object RecapShareCardGenerator {

    fun generatePngUri(
        context: Context,
        recap: WrappedRecapSummary,
        includeCreatorHandle: Boolean,
        includeAccountUsername: Boolean = false,
        exportThemeId: ThemeId = ThemeRegistry.defaultThemeId,
        isDarkVariant: Boolean? = null,
        aspectNineSixteen: Boolean = false
    ): Uri {
        val outFile = renderPngFile(
            context = context,
            recap = recap,
            includeCreatorHandle = includeCreatorHandle,
            includeAccountUsername = includeAccountUsername,
            exportThemeId = exportThemeId,
            isDarkVariant = isDarkVariant,
            aspectNineSixteen = aspectNineSixteen
        )
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    internal fun renderPngFile(
        context: Context,
        recap: WrappedRecapSummary,
        includeCreatorHandle: Boolean,
        includeAccountUsername: Boolean = false,
        exportThemeId: ThemeId = ThemeRegistry.defaultThemeId,
        isDarkVariant: Boolean? = null,
        aspectNineSixteen: Boolean = false
    ): File {
        val width = 1080
        val height = if (aspectNineSixteen) 1920 else 1350
        val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val def = ThemeRegistry.get(exportThemeId)
        val useDark = isDarkVariant ?: def.signatureIsDark
        val c = def.resolveColors(useDark)

        val isSunsetLight = def.id == ThemeId.SUNSET_SOCIAL && !useDark
        val bgInt = (if (isSunsetLight) c.wrappedBackground else c.background).toHexRgb().toColorInt()
        val surfaceInt = c.surface.toHexRgb().toColorInt()
        val primaryInt = c.primary.toHexRgb().toColorInt()
        val secondaryInt = (if (isSunsetLight) c.wrappedAccent else c.secondary).toHexRgb().toColorInt()
        val textInt = c.textPrimary.toHexRgb().toColorInt()
        val mutedInt = c.textSecondary.toHexRgb().toColorInt()
        val accentInt = c.accentText.toHexRgb().toColorInt()

        val displayTf = FontRegistry.getCanvasTypeface(context, def.typography.displayCanvasFontRes, Typeface.DEFAULT_BOLD)
        val bodyTf = FontRegistry.getCanvasTypeface(context, def.typography.bodyCanvasFontRes, Typeface.DEFAULT)
        val statsTf = FontRegistry.getCanvasTypeface(context, def.typography.statsCanvasFontRes, Typeface.DEFAULT_BOLD)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(bgInt, surfaceInt),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Decorative motif
        val motifPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (if (isSunsetLight) c.heroBackground else c.primary).toHexRgb(alpha = 0x55).toColorInt()
        }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryInt
            alpha = 44
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        when (def.heroStyle) {
            HeroStyle.SUNSET_LAYERED -> {
                canvas.drawCircle(width * 0.84f, height * 0.16f, 240f, motifPaint)
                canvas.drawCircle(width * 0.84f, height * 0.16f, 150f, ringPaint)
            }
            HeroStyle.SWISS_GRID, HeroStyle.EDITORIAL_ISSUE -> {
                val rulePaint = Paint().apply { color = primaryInt }
                canvas.drawRect(88f, 92f, 260f, 104f, rulePaint)
            }
            HeroStyle.BRUTAL_STICKER, HeroStyle.STREETWEAR_POSTER -> {
                canvas.drawRect(width - 240f, 70f, width - 60f, 250f, motifPaint)
            }
            else -> {
                canvas.drawCircle(width * 0.86f, height * 0.14f, 190f, motifPaint)
                canvas.drawCircle(width * 0.16f, height * 0.86f, 140f, ringPaint)
            }
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryInt
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRoundRect(42f, 42f, width - 42f, height - 42f, 44f, 44f, borderPaint)

        val wordmarkMainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textInt
            textSize = 54f
            typeface = FontRegistry.getCanvasTypeface(context, com.reelwrapped.app.R.font.bricolage_grotesque_extrabold, Typeface.DEFAULT_BOLD)
        }
        val wordmarkZPaint = Paint(wordmarkMainPaint).apply { color = primaryInt }
        val prefixWidth = wordmarkMainPaint.measureText("Wrappi")
        canvas.drawText("Wrappi", 88f, 134f, wordmarkMainPaint)
        canvas.drawText("Z", 88f + prefixWidth, 134f, wordmarkZPaint)

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInt
            textSize = 27f
            typeface = bodyTf
        }
        val scopeLabel = if (includeAccountUsername && !recap.accountLabel.isNullOrBlank()) {
            "${recap.accountLabel} · ${recap.trackedDateRange}"
        } else {
            "${def.id.displayName} · ${recap.trackedDateRange}"
        }
        canvas.drawText(scopeLabel, 88f, 184f, subtitlePaint)

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInt
            textSize = 23f
            letterSpacing = 0.08f
            typeface = bodyTf
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textInt
            textSize = 44f
            typeface = statsTf
        }

        val nf = NumberFormat.getIntegerInstance()
        val rows = buildList {
            add("REELS DETECTED" to "${nf.format(recap.totalTransitions)} Reels · ${nf.format(recap.totalDurationMinutes)} min")
            add("REEL PERSONALITY" to recap.reelPersonality)
            add("CONSISTENCY & DAILY AVG" to "${nf.format(recap.averageDailyReels)}/day · ${recap.consistencyPercent}% active")
            add("TOP CATEGORY" to (recap.topGenre ?: "Not enough metadata"))
            if (includeCreatorHandle) {
                add("TOP CREATOR" to (recap.topCreator?.let { "@$it" } ?: "Not enough metadata"))
            }
            add("AUDIO ERA" to (recap.audioEra.topAudioLabel ?: "No audio metadata yet"))
            add("ALGORITHM EVOLUTION" to recap.algorithmEvolutionNote)
        }

        val contentWidth = width - 176
        var y = if (aspectNineSixteen) 310f else 265f
        val maxBottomY = height - 115f
        val rowGap = if (aspectNineSixteen) 42f else 24f

        for ((label, value) in rows) {
            if (y > maxBottomY - 80f) break
            canvas.drawText(label, 88f, y, labelPaint)
            y += 14f

            valuePaint.typeface = FontRegistry.getCanvasTypefaceForText(
                context = context,
                text = value,
                primaryFontResId = def.typography.statsCanvasFontRes,
                boldFallback = true
            )
            valuePaint.textSize = when {
                value.length > 34 -> 34f
                value.length > 22 -> 40f
                else -> 46f
            }
            val layout = StaticLayout.Builder
                .obtain(value, 0, value.length, valuePaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(2)
                .setEllipsize(android.text.TextUtils.TruncateAt.END)
                .build()
            canvas.withTranslation(88f, y) {
                layout.draw(this)
            }
            y += layout.height + rowGap
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentInt
            textSize = 24f
            typeface = bodyTf
        }
        canvas.drawText(
            "Generated on-device · Metadata-only · No screen recording",
            88f,
            height - 68f,
            footerPaint
        )

        val outDir = File(context.cacheDir, "recaps").apply { mkdirs() }
        val fileName = if (aspectNineSixteen) "wrappiz_story_9x16.png" else "wrappiz_recap.png"
        val outFile = File(outDir, fileName)
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bitmap.recycle()
        return outFile
    }

    fun generateConfiguredPngUri(
        context: Context,
        config: ExportConfiguration,
        recap: WrappedRecapSummary,
        dailyStats: List<DailyStatEntity>,
        periodLabel: String
    ): Pair<Uri, File> {
        val file = renderConfiguredPngFile(context, config, recap, dailyStats, periodLabel)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return uri to file
    }

    internal fun renderConfiguredPngFile(
        context: Context,
        config: ExportConfiguration,
        recap: WrappedRecapSummary,
        dailyStats: List<DailyStatEntity>,
        periodLabel: String
    ): File {
        val w = config.aspectRatio.widthPx
        val h = config.aspectRatio.heightPx
        val bitmap = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val settleTime = config.durationSeconds.coerceAtLeast(1).toFloat() * 0.78f
        AnimatedShareCardRenderer.renderFrame(
            context = context,
            canvas = canvas,
            width = w,
            height = h,
            config = config.copy(format = ShareExportFormat.STATIC_PNG, reducedMotion = true),
            recap = recap,
            dailyStats = dailyStats,
            periodLabel = periodLabel,
            timeSec = settleTime
        )
        val outDir = File(context.cacheDir, "recaps").apply { mkdirs() }
        pruneOldExports(outDir)
        val fileName = "wrappiz_${config.themeId.storageKey.lowercase()}_${config.aspectRatio.name.lowercase()}.png"
        val outFile = File(outDir, fileName)
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 96, fos)
        }
        bitmap.recycle()
        return outFile
    }

    fun saveImageFileToMediaStore(context: Context, sourceFile: File, displayName: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/WrappiZ")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val destUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(destUri)?.use { os ->
                sourceFile.inputStream().use { ins -> ins.copyTo(os) }
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(destUri, values, null, null)
            destUri
        } catch (_: Throwable) {
            resolver.delete(destUri, null, null)
            null
        }
    }

    internal fun pruneOldExports(dir: File, maxAgeMs: Long = 3_600_000L) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < cutoff) {
                f.delete()
            }
        }
    }
}
