package com.reelwrapped.app.analytics

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.core.content.FileProvider
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import java.io.File
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Renders an automatic silent portrait 9:16 H.264 MP4 directly from [WrappedStoryCanvasRenderer]
 * using the exact immutable [WrappedSnapshot] watched in [com.reelwrapped.app.ui.screens.WrappedStoryPlayer].
 *
 * Uses a bounded temporary cache keyed by period, stats revision, theme, and renderer version
 * so repeated shares reuse the valid MP4 while edited/reconciled stats invalidate stale files.
 */
object WrappedVideoRenderer {

    private const val MAX_CACHED_VIDEOS = 3
    private const val MAX_CACHE_AGE_MS = 48L * 60L * 60L * 1000L

    fun cacheKeyFor(snapshot: WrappedSnapshot, themeId: ThemeId, isDark: Boolean): String {
        val mode = if (isDark) "dark" else "light"
        val cleanPeriodKey = snapshot.periodKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return "wrappiz_${snapshot.period.name.lowercase()}_${cleanPeriodKey}_${snapshot.statsRevision}_${themeId.storageKey.lowercase()}_${mode}_v${snapshot.rendererVersion}"
    }

    fun cacheDir(context: Context): File = File(context.cacheDir, "wrapped_exports").apply { mkdirs() }

    fun pruneCache(dir: File, keepFile: File? = null, nowMs: Long = System.currentTimeMillis()) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".mp4") }?.toList().orEmpty()
        files.filter { it != keepFile && (nowMs - it.lastModified()) > MAX_CACHE_AGE_MS }
            .forEach { it.delete() }
        val remaining = dir.listFiles { f -> f.isFile && f.name.endsWith(".mp4") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        if (remaining.size > MAX_CACHED_VIDEOS) {
            remaining.drop(MAX_CACHED_VIDEOS).filter { it != keepFile }.forEach { it.delete() }
        }
    }

    fun exportStoryMp4Uri(
        context: Context,
        snapshot: WrappedSnapshot,
        themeId: ThemeId,
        isDark: Boolean,
        reducedMotion: Boolean,
        includeCreatorOnFinalCard: Boolean,
        onProgress: (Float) -> Unit = {},
        cancelledFlag: AtomicBoolean = AtomicBoolean(false)
    ): Pair<Uri, File> {
        val dir = cacheDir(context)
        val outFile = File(dir, "${cacheKeyFor(snapshot, themeId, isDark)}.mp4")
        if (outFile.exists() && outFile.length() > 8192L) {
            outFile.setLastModified(System.currentTimeMillis())
            pruneCache(dir, keepFile = outFile)
            onProgress(1f)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            return uri to outFile
        }

        val tmpFile = File(dir, "${outFile.name}.tmp")
        if (tmpFile.exists()) tmpFile.delete()

        val fps = 30
        val totalDurationMs = snapshot.totalDurationMs.coerceIn(6_000L, 45_000L)
        val attempts = listOf(1080 to 1920, 720 to 1280)
        var lastErr: Throwable? = null

        for ((w, h) in attempts) {
            if (cancelledFlag.get()) {
                tmpFile.delete()
                throw CancellationException("Wrapped MP4 export cancelled")
            }
            try {
                encodeSnapshotToFile(
                    context = context,
                    outFile = tmpFile,
                    width = w,
                    height = h,
                    fps = fps,
                    totalDurationMs = totalDurationMs,
                    snapshot = snapshot,
                    themeId = themeId,
                    isDark = isDark,
                    reducedMotion = reducedMotion,
                    includeCreatorOnFinalCard = includeCreatorOnFinalCard,
                    onProgress = onProgress,
                    cancelledFlag = cancelledFlag
                )
                if (outFile.exists()) outFile.delete()
                check(tmpFile.renameTo(outFile)) { "Failed to finalize exported MP4" }
                pruneCache(dir, keepFile = outFile)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                return uri to outFile
            } catch (c: CancellationException) {
                tmpFile.delete()
                throw c
            } catch (t: Throwable) {
                lastErr = t
                tmpFile.delete()
            }
        }
        throw lastErr ?: IllegalStateException("Unable to encode Wrapped MP4")
    }

    private fun encodeSnapshotToFile(
        context: Context,
        outFile: File,
        width: Int,
        height: Int,
        fps: Int,
        totalDurationMs: Long,
        snapshot: WrappedSnapshot,
        themeId: ThemeId,
        isDark: Boolean,
        reducedMotion: Boolean,
        includeCreatorOnFinalCard: Boolean,
        onProgress: (Float) -> Unit,
        cancelledFlag: AtomicBoolean
    ) {
        val totalFrames = ((totalDurationMs * fps) / 1000L).toInt().coerceAtLeast(60)
        val bitRate = if (width >= 1080) 4_200_000 else 2_400_000
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = codec.createInputSurface()
        codec.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        val scenes = snapshot.scenes.ifEmpty { error("Empty Wrapped scenes") }

        try {
            for (frame in 0 until totalFrames) {
                if (cancelledFlag.get()) throw CancellationException("Export cancelled")
                val timeMs = (frame * 1000L) / fps
                val scene = scenes.firstOrNull { timeMs >= it.startMs && timeMs < it.endMs } ?: scenes.last()
                val sceneProgress = ((timeMs - scene.startMs).toFloat() / scene.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                val canvas = surface.lockCanvas(null)
                try {
                    WrappedStoryCanvasRenderer.renderSceneFrame(
                        context = context,
                        canvas = canvas,
                        width = width,
                        height = height,
                        snapshot = snapshot,
                        themeId = themeId,
                        isDark = isDark,
                        scene = scene,
                        sceneProgress = sceneProgress,
                        globalTimeSec = timeMs / 1000f,
                        reducedMotion = reducedMotion,
                        includeCreatorOnFinalCard = includeCreatorOnFinalCard
                    )
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(
                    codec = codec,
                    muxer = muxer,
                    info = bufferInfo,
                    endOfStream = false,
                    trackIndexProvider = { trackIndex },
                    onFormatChanged = { newTrack ->
                        trackIndex = newTrack
                        if (!muxerStarted) {
                            muxer.start()
                            muxerStarted = true
                        }
                    },
                    canWrite = { muxerStarted }
                )
                onProgress(((frame + 1).toFloat() / totalFrames).coerceIn(0f, 0.96f))
            }

            codec.signalEndOfInputStream()
            drainEncoder(
                codec = codec,
                muxer = muxer,
                info = bufferInfo,
                endOfStream = true,
                trackIndexProvider = { trackIndex },
                onFormatChanged = { newTrack ->
                    trackIndex = newTrack
                    if (!muxerStarted) {
                        muxer.start()
                        muxerStarted = true
                    }
                },
                canWrite = { muxerStarted }
            )
            onProgress(1f)
        } finally {
            runCatching { codec.stop(); codec.release() }
            runCatching { if (muxerStarted) muxer.stop(); muxer.release() }
            surface.release()
        }
    }

    private fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        info: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        trackIndexProvider: () -> Int,
        onFormatChanged: (Int) -> Unit,
        canWrite: () -> Boolean
    ) {
        val timeoutUs = if (endOfStream) 10_000L else 0L
        while (true) {
            val outIdx = codec.dequeueOutputBuffer(info, timeoutUs)
            if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (canWrite()) continue
                onFormatChanged(muxer.addTrack(codec.outputFormat))
            } else if (outIdx >= 0) {
                val encoded = codec.getOutputBuffer(outIdx)
                if (encoded != null) {
                    if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0
                    if (info.size > 0 && canWrite()) {
                        encoded.position(info.offset)
                        encoded.limit(info.offset + info.size)
                        muxer.writeSampleData(trackIndexProvider(), encoded, info)
                    }
                }
                codec.releaseOutputBuffer(outIdx, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
    }
}
