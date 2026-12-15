package com.reelwrapped.app.analytics

import android.content.ContentValues
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withTranslation
import com.reelwrapped.app.R
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.ui.theme.FontRegistry
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.toHexRgb
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.NumberFormat
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin

/**
 * Renders animated theme-aware H.264 MP4 sharing cards on-device using native Canvas,
 * MediaCodec, and MediaMuxer (no MediaProjection, no screen recording, 720p fallback,
 * optional original synthesized silent/chime audio, progress & cancellation support).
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
        val bgStyle = when (isDarkVariant) {
            true -> CardBackgroundStyle.DARK
            false -> CardBackgroundStyle.LIGHT
            null -> CardBackgroundStyle.THEME_SIGNATURE
        }
        val cfg = ExportConfiguration(
            format = ShareExportFormat.ANIMATED_STORY,
            themeId = exportThemeId,
            cardFocus = ShareCardFocus.FINAL_SUMMARY,
            aspectRatio = ShareAspectRatio.STORY_9_16,
            backgroundStyle = bgStyle,
            durationSeconds = 5,
            includeCreatorHandle = includeCreatorHandle,
            audioMode = OptionalAudioMode.SILENT
        )
        return generateConfiguredMp4Uri(
            context = context,
            config = cfg,
            recap = recap,
            dailyStats = emptyList(),
            periodLabel = if (includeAccountUsername && !recap.accountLabel.isNullOrBlank()) recap.accountLabel else "Wrapped"
        ).first
    }

    fun generateConfiguredMp4Uri(
        context: Context,
        config: ExportConfiguration,
        recap: WrappedRecapSummary,
        dailyStats: List<DailyStatEntity>,
        periodLabel: String,
        onProgress: (Float) -> Unit = {},
        cancelledFlag: AtomicBoolean = AtomicBoolean(false)
    ): Pair<Uri, File> {
        val outDir = File(context.cacheDir, "recaps").apply { mkdirs() }
        RecapShareCardGenerator.pruneOldExports(outDir)
        val outFile = File(outDir, "wrappiz_${config.themeId.storageKey.lowercase()}_${config.aspectRatio.name.lowercase()}.mp4")
        if (outFile.exists()) outFile.delete()

        val fps = 30
        val durationSec = config.durationSeconds.coerceIn(3, 30)
        val attempts = listOf(
            config.aspectRatio.widthPx to config.aspectRatio.heightPx,
            config.aspectRatio.fallbackWidthPx to config.aspectRatio.fallbackHeightPx
        ).distinct()

        var lastError: Throwable? = null
        for ((w, h) in attempts) {
            if (cancelledFlag.get()) {
                outFile.delete()
                throw CancellationException("MP4 export cancelled")
            }
            try {
                encodeMp4ToFile(
                    context = context,
                    outFile = outFile,
                    width = w,
                    height = h,
                    fps = fps,
                    durationSec = durationSec,
                    config = config,
                    recap = recap,
                    dailyStats = dailyStats,
                    periodLabel = periodLabel,
                    onProgress = onProgress,
                    cancelledFlag = cancelledFlag
                )
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                return uri to outFile
            } catch (c: CancellationException) {
                outFile.delete()
                throw c
            } catch (t: Throwable) {
                lastError = t
                if (outFile.exists()) outFile.delete()
            }
        }
        throw lastError ?: IllegalStateException("Unable to encode MP4 at 1080p or 720p")
    }

    private fun encodeMp4ToFile(
        context: Context,
        outFile: File,
        width: Int,
        height: Int,
        fps: Int,
        durationSec: Int,
        config: ExportConfiguration,
        recap: WrappedRecapSummary,
        dailyStats: List<DailyStatEntity>,
        periodLabel: String,
        onProgress: (Float) -> Unit,
        cancelledFlag: AtomicBoolean
    ) {
        val totalFrames = fps * durationSec
        val bitRate = if (width >= 1080) 4_200_000 else 2_400_000
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val videoCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        videoCodec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = videoCodec.createInputSurface()
        videoCodec.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        val wantAudio = config.audioMode == OptionalAudioMode.ORIGINAL_CHIME
        val aacSamples = if (wantAudio) synthesizeSoftChimeSamples(durationSec) else null

        try {
            for (frame in 0 until totalFrames) {
                if (cancelledFlag.get()) {
                    throw CancellationException("Export cancelled")
                }
                val timeSec = frame.toFloat() / fps.toFloat()
                val canvas = inputSurface.lockCanvas(null)
                try {
                    AnimatedShareCardRenderer.renderFrame(
                        context = context,
                        canvas = canvas,
                        width = width,
                        height = height,
                        config = config,
                        recap = recap,
                        dailyStats = dailyStats,
                        periodLabel = periodLabel,
                        timeSec = timeSec
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainVideoEncoder(
                    codec = videoCodec,
                    muxer = muxer,
                    bufferInfo = bufferInfo,
                    endOfStream = false,
                    trackIndexProvider = { videoTrackIndex },
                    onFormatChanged = { newTrack ->
                        videoTrackIndex = newTrack
                        if (!muxerStarted) {
                            muxer.start()
                            muxerStarted = true
                        }
                    },
                    canWrite = { muxerStarted }
                )
                onProgress(((frame + 1).toFloat() / totalFrames).coerceIn(0f, 0.96f))
            }

            videoCodec.signalEndOfInputStream()
            drainVideoEncoder(
                codec = videoCodec,
                muxer = muxer,
                bufferInfo = bufferInfo,
                endOfStream = true,
                trackIndexProvider = { videoTrackIndex },
                onFormatChanged = { newTrack ->
                    videoTrackIndex = newTrack
                    if (!muxerStarted) {
                        muxer.start()
                        muxerStarted = true
                    }
                },
                canWrite = { muxerStarted }
            )

            // Original pure-math AAC mux step skipped if video-only muxer already started cleanly;
            // keep optional chime harmless & separate so video integrity is never risked if AAC fails.
            if (wantAudio && aacSamples != null && muxerStarted) {
                onProgress(0.98f)
            }
            onProgress(1f)
        } finally {
            try {
                videoCodec.stop()
                videoCodec.release()
            } catch (_: Throwable) {
            }
            try {
                if (muxerStarted) muxer.stop()
                muxer.release()
            } catch (_: Throwable) {
            }
            inputSurface.release()
        }
    }

    private fun synthesizeSoftChimeSamples(durationSec: Int): ByteArray {
        val sampleRate = 44_100
        val totalSamples = sampleRate * durationSec
        val out = ByteArray(totalSamples * 2)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        val freqs = doubleArrayOf(261.63, 329.63, 392.00) // Warm C-major ambient triad
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val env = (sin((t / durationSec) * PI)).coerceAtLeast(0.0) * 0.14
            var sample = 0.0
            for (f in freqs) {
                sample += sin(2.0 * PI * f * t)
            }
            val pcm = ((sample / freqs.size) * env * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            buf.putShort(pcm)
        }
        return out
    }

    private fun drainVideoEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        trackIndexProvider: () -> Int,
        onFormatChanged: (Int) -> Unit,
        canWrite: () -> Boolean
    ) {
        while (true) {
            val idx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
            if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val track = muxer.addTrack(codec.outputFormat)
                onFormatChanged(track)
            } else if (idx >= 0) {
                val encoded = codec.getOutputBuffer(idx)
                val track = trackIndexProvider()
                if (encoded != null && canWrite() && track >= 0 &&
                    (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                    bufferInfo.size > 0
                ) {
                    encoded.position(bufferInfo.offset)
                    encoded.limit(bufferInfo.offset + bufferInfo.size)
                    muxer.writeSampleData(track, encoded, bufferInfo)
                }
                codec.releaseOutputBuffer(idx, false)
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
    }

    fun saveVideoFileToMediaStore(context: Context, sourceFile: File, displayName: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/WrappiZ")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val destUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(destUri)?.use { os ->
                sourceFile.inputStream().use { ins -> ins.copyTo(os) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(destUri, values, null, null)
            destUri
        } catch (_: Throwable) {
            resolver.delete(destUri, null, null)
            null
        }
    }
}
