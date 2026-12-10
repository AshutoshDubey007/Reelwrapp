package com.reelwrapped.app.analytics

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withTranslation
import com.reelwrapped.app.R
import com.reelwrapped.app.ui.theme.FontRegistry
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.toHexRgb
import java.io.File
import java.text.NumberFormat

/**
 * Renders a 4-second 720x1280 (9:16) H.264 MP4 animated recap story on-device
 * using MediaCodec + MediaMuxer + Canvas, bundled theme TTF typography, and Devanagari fallback.
 */
object RecapMp4Generator {

    fun generateMp4Uri(
        context: Context,
        recap: WrappedRecapSummary,
        includeCreatorHandle: Boolean,
        includeAccountUsername: Boolean = false,
        exportThemeId: ThemeId = ThemeRegistry.defaultThemeId,
        isDarkVariant: Boolean? = null
    ): Uri {
        val width = 720
        val height = 1280
        val fps = 24
        val totalFrames = fps * 4

        val outDir = File(context.cacheDir, "recaps").apply { mkdirs() }
        val outFile = File(outDir, "wrappiz_story.mp4")
        if (outFile.exists()) outFile.delete()

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 2_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = codec.createInputSurface()
        codec.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        val def = ThemeRegistry.get(exportThemeId)
        val useDark = isDarkVariant ?: def.signatureIsDark
        val c = def.resolveColors(useDark)
        val isSunsetLight = def.id == ThemeId.SUNSET_SOCIAL && !useDark

        val displayTf = FontRegistry.getCanvasTypeface(context, def.typography.displayCanvasFontRes, Typeface.DEFAULT_BOLD)
        val bodyTf = FontRegistry.getCanvasTypeface(context, def.typography.bodyCanvasFontRes, Typeface.DEFAULT)
        val wordmarkTf = FontRegistry.getCanvasTypeface(context, R.font.bricolage_grotesque_extrabold, Typeface.DEFAULT_BOLD)

        val bgInt = (if (isSunsetLight) c.wrappedBackground else c.background).toHexRgb().toColorInt()
        val circleInt = (if (isSunsetLight) c.heroBackground else c.surfaceElevated).toHexRgb().toColorInt()
        val accentInt = (if (isSunsetLight) c.wrappedAccent else c.primary).toHexRgb().toColorInt()
        val textInt = c.textPrimary.toHexRgb().toColorInt()
        val subInt = c.accentText.toHexRgb().toColorInt()

        val bgPaint = Paint().apply { color = bgInt }
        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = circleInt }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textInt
            textSize = 46f
            typeface = wordmarkTf
        }
        val titleZPaint = Paint(titlePaint).apply { color = c.primary.toHexRgb().toColorInt() }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subInt
            textSize = 26f
            typeface = bodyTf
        }
        val linePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textInt
            textSize = 36f
            typeface = displayTf
        }

        val nf = NumberFormat.getIntegerInstance()
        val storyLines = buildList {
            add("${nf.format(recap.totalTransitions)} Reels Watched")
            add("${nf.format(recap.totalDurationMinutes)} min est. scrolling")
            add("Personality: ${recap.reelPersonality}")
            add("Top Category: ${recap.topGenre ?: "Unknown"}")
            if (includeCreatorHandle) {
                add("Top Creator: ${recap.topCreator?.let { "@$it" } ?: "Unknown"}")
            }
            if (!recap.audioEra.topAudioLabel.isNullOrBlank()) {
                add("Audio Era: ${recap.audioEra.topAudioLabel}")
            }
        }
        val contentWidth = width - 120

        try {
            for (frame in 0 until totalFrames) {
                val canvas = inputSurface.lockCanvas(null)
                try {
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
                    val progress = frame.toFloat() / totalFrames
                    canvas.drawCircle(width * 0.85f, height * (0.20f + 0.04f * progress), 170f, circlePaint)
                    canvas.drawRect(0f, 0f, width * progress, 14f, accentPaint)

                    val prefixW = titlePaint.measureText("Wrappi")
                    canvas.drawText("Wrappi", 60f, 130f, titlePaint)
                    canvas.drawText("Z", 60f + prefixW, 130f, titleZPaint)

                    val rangeLine = if (includeAccountUsername && !recap.accountLabel.isNullOrBlank()) {
                        "${recap.accountLabel} · ${recap.trackedDateRange}"
                    } else {
                        "${def.id.displayName} · ${recap.trackedDateRange}"
                    }
                    canvas.drawText(rangeLine, 60f, 182f, subPaint)

                    val alpha = ((progress * 2.5f).coerceIn(0f, 1f) * 255).toInt()
                    linePaint.alpha = alpha

                    var y = 310f
                    for (line in storyLines) {
                        linePaint.typeface = FontRegistry.getCanvasTypefaceForText(
                            context = context,
                            text = line,
                            primaryFontResId = def.typography.statsCanvasFontRes,
                            boldFallback = true
                        )
                        val layout = StaticLayout.Builder
                            .obtain(line, 0, line.length, linePaint, contentWidth)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setMaxLines(2)
                            .setEllipsize(android.text.TextUtils.TruncateAt.END)
                            .build()
                        canvas.withTranslation(60f, y) {
                            layout.draw(this)
                        }
                        y += layout.height + 34f
                    }

                    canvas.drawText(
                        "On-device · Metadata-only · ${recap.coverage.creatorCoveragePercent}% creator coverage",
                        60f,
                        height - 76f,
                        subPaint
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainEncoder(codec, muxer, bufferInfo, endOfStream = false) { newTrack ->
                    trackIndex = newTrack
                    muxer.start()
                    muxerStarted = true
                }
            }

            codec.signalEndOfInputStream()
            drainEncoder(codec, muxer, bufferInfo, endOfStream = true) { newTrack ->
                trackIndex = newTrack
                muxer.start()
                muxerStarted = true
            }
        } finally {
            try {
                codec.stop()
                codec.release()
            } catch (_: Throwable) {
            }
            try {
                if (muxerStarted) muxer.stop()
                muxer.release()
            } catch (_: Throwable) {
            }
            inputSurface.release()
        }

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    private fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        onFormatChanged: (Int) -> Unit
    ) {
        var trackIndex = -1
        while (true) {
            val idx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
            if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                trackIndex = muxer.addTrack(codec.outputFormat)
                onFormatChanged(trackIndex)
            } else if (idx >= 0) {
                val encoded = codec.getOutputBuffer(idx)
                if (encoded != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0) {
                    encoded.position(bufferInfo.offset)
                    encoded.limit(bufferInfo.offset + bufferInfo.size)
                    if (trackIndex >= 0) {
                        muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                    }
                }
                codec.releaseOutputBuffer(idx, false)
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
    }
}
