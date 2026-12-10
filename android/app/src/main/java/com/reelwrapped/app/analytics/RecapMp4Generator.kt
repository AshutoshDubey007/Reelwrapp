package com.reelwrapped.app.analytics

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Renders a 4-second 720x1280 H.264 MP4 animated recap story on-device
 * using MediaCodec + MediaMuxer + Canvas from real WrappedRecapSummary data.
 */
object RecapMp4Generator {

    fun generateMp4Uri(
        context: Context,
        recap: WrappedRecapSummary,
        includeCreatorHandle: Boolean,
        includeAccountUsername: Boolean = false
    ): Uri {
        val width = 720
        val height = 1280
        val fps = 24
        val totalFrames = fps * 4

        val outDir = File(context.cacheDir, "recaps").apply { mkdirs() }
        val outFile = File(outDir, "reelwrapped_story.mp4")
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

        val bgPaint = Paint().apply { color = Color.parseColor("#0E0E12") }
        val accentPaint = Paint().apply { color = Color.parseColor("#8B5CF6") }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            isFakeBoldText = true
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EC4899")
            textSize = 32f
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 36f
            isFakeBoldText = true
        }

        try {
            for (frame in 0 until totalFrames) {
                val canvas = inputSurface.lockCanvas(null)
                try {
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
                    val progress = frame.toFloat() / totalFrames
                    canvas.drawRect(0f, 0f, width * progress, 14f, accentPaint)

                    canvas.drawText("ReelWrapped", 60f, 140f, titlePaint)
                    val rangeLine = if (includeAccountUsername && !recap.accountLabel.isNullOrBlank()) {
                        "${recap.accountLabel} · ${recap.trackedDateRange}"
                    } else {
                        recap.trackedDateRange
                    }
                    canvas.drawText(rangeLine, 60f, 195f, subPaint)

                    val alpha = ((progress * 2.5f).coerceIn(0f, 1f) * 255).toInt()
                    bodyPaint.alpha = alpha

                    canvas.drawText("${recap.totalTransitions} Reels Watched", 60f, 360f, bodyPaint)
                    canvas.drawText("Personality: ${recap.reelPersonality}", 60f, 460f, bodyPaint)
                    canvas.drawText("Top Genre: ${recap.topGenre ?: "Unknown"}", 60f, 560f, bodyPaint)
                    if (includeCreatorHandle) {
                        canvas.drawText(
                            "Top Creator: ${recap.topCreator?.let { "@$it" } ?: "Unknown"}",
                            60f,
                            660f,
                            bodyPaint
                        )
                    }
                    canvas.drawText(
                        "Coverage: ${recap.coverage.creatorCoveragePercent}% creator",
                        60f,
                        780f,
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
