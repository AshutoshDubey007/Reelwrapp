package com.reelwrapped.app.analytics

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.reelwrapped.app.data.local.DailyStatDao
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.RecognizedReelDao
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.ml.GenreClassifier
import com.reelwrapped.app.recognition.MetadataFingerprintEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipInputStream

data class ImportedReelCandidate(
    val creatorUsername: String?,
    val caption: String?,
    val officialUrl: String?,
    val timestampMs: Long,
    val sourceKind: String
)

data class ImportPreviewSummary(
    val fileName: String,
    val candidateItems: List<ImportedReelCandidate>,
    val detectedSources: List<String>,
    val skippedSensitiveFilesCount: Int,
    val note: String
)

/**
 * Optional local importer for Instagram "Download Your Information" JSON or ZIP archives.
 * Enforces strict ZIP path traversal guards, decompression bomb limits, and DM exclusion.
 */
object InstagramExportImporter {

    private const val MAX_ZIP_ENTRIES = 500
    private const val MAX_ENTRY_BYTES = 15L * 1024L * 1024L
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 50L * 1024L * 1024L

    private val sensitiveDirPrefixes = listOf(
        "messages/",
        "your_instagram_activity/messages/",
        "inbox/",
        "autofill/",
        "security_and_login_information/",
        "personal_information/"
    )

    fun inspectExportUri(context: Context, uri: Uri): ImportPreviewSummary {
        val fileName = resolveFileName(context, uri)
        val lower = fileName.lowercase()
        val candidates = mutableListOf<ImportedReelCandidate>()
        val sources = linkedSetOf<String>()
        var skippedSensitive = 0

        context.contentResolver.openInputStream(uri)?.use { stream ->
            if (lower.endsWith(".zip")) {
                var entryCount = 0
                var totalBytes = 0L
                val zip = ZipInputStream(stream)
                var entry = zip.nextEntry
                while (entry != null) {
                    entryCount++
                    if (entryCount > MAX_ZIP_ENTRIES) {
                        throw IllegalArgumentException("ZIP archive exceeds $MAX_ZIP_ENTRIES entries limit.")
                    }
                    val entryName = entry.name.replace('\\', '/')
                    if (!isSafeRelativePath(entryName)) {
                        throw IllegalArgumentException("Unsafe ZIP entry path rejected: $entryName")
                    }
                    val lowerEntry = entryName.lowercase()
                    if (sensitiveDirPrefixes.any { lowerEntry.contains(it) }) {
                        skippedSensitive++
                        zip.closeEntry()
                        entry = zip.nextEntry
                        continue
                    }
                    if (!entry.isDirectory && lowerEntry.endsWith(".json")) {
                        val bytes = readBoundedBytes(zip, MAX_ENTRY_BYTES)
                        totalBytes += bytes.size
                        if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                            throw IllegalArgumentException("Uncompressed archive exceeds 50 MB safety limit.")
                        }
                        if (isSupportedActivityJson(lowerEntry)) {
                            parseInstagramJson(bytes.toString(Charsets.UTF_8), lowerEntry, candidates, sources)
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            } else if (lower.endsWith(".json")) {
                val bytes = readBoundedBytes(stream, MAX_ENTRY_BYTES)
                parseInstagramJson(bytes.toString(Charsets.UTF_8), lower, candidates, sources)
            } else {
                throw IllegalArgumentException("Unsupported file type. Select a .json or .zip Instagram export.")
            }
        } ?: throw IllegalArgumentException("Unable to open selected file.")

        val note = if (candidates.isEmpty()) {
            "No supported Reel activity arrays found. Standard Instagram exports typically include liked/saved/posted media rather than passive Reels watch history."
        } else {
            "Found ${candidates.size} supported Reel/media items (${sources.joinToString(", ")}). Note: Instagram exports do not always contain full passive Reels watch history."
        }

        return ImportPreviewSummary(
            fileName = fileName,
            candidateItems = candidates,
            detectedSources = sources.toList(),
            skippedSensitiveFilesCount = skippedSensitive,
            note = note
        )
    }

    suspend fun commitImport(
        preview: ImportPreviewSummary,
        targetProfileId: String?,
        reelDao: RecognizedReelDao,
        dailyStatDao: DailyStatDao
    ): Int {
        val existingReels = reelDao.getRecentReelsForScope(targetProfileId)
        val existingKeys = existingReels.map { "${it.contentFingerprint}|${it.firstSeenMs / 60_000L}" }.toMutableSet()
        var importedCount = 0

        for (item in preview.candidateItems) {
            val snap = com.reelwrapped.app.domain.model.ReelMetadataSnapshot(
                creatorUsername = item.creatorUsername,
                caption = item.caption,
                officialReelUrl = item.officialUrl
            )
            val fp = MetadataFingerprintEngine.buildFingerprint(snap)
            val dedupKey = "${fp.fingerprintHex}|${item.timestampMs / 60_000L}"
            if (!existingKeys.add(dedupKey)) continue

            val genres = GenreClassifier.classify(snap)
            val topGenre = genres.firstOrNull()?.category?.name ?: "UNKNOWN"
            reelDao.insert(
                RecognizedReelEntity(
                    profileId = targetProfileId,
                    dataQualityFlag = "IMPORTED_HISTORY",
                    contentFingerprint = fp.fingerprintHex,
                    officialReelUrl = item.officialUrl,
                    creatorUsername = item.creatorUsername,
                    captionSnippet = item.caption,
                    primaryGenre = topGenre,
                    detectionConfidence = genres.firstOrNull()?.confidence ?: 0f,
                    matchClassification = "IMPORTED_${item.sourceKind}",
                    appearanceCount = 1,
                    totalVisibleDurationMs = 0L,
                    firstSeenMs = item.timestampMs,
                    lastSeenMs = item.timestampMs
                )
            )
            val dateIso = Instant.ofEpochMilli(item.timestampMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString()
            val scopeKey = DailyStatEntity.scopeKey(targetProfileId, dateIso)
            val existingDaily = dailyStatDao.getByScopeKey(scopeKey)
                ?: DailyStatEntity(
                    scopeKey = scopeKey,
                    profileId = targetProfileId,
                    dateIso = dateIso,
                    dataQualityFlag = "IMPORTED_HISTORY"
                )
            dailyStatDao.upsert(
                existingDaily.copy(
                    totalTransitions = existingDaily.totalTransitions + 1,
                    recognizedVideos = existingDaily.recognizedVideos + 1
                )
            )
            importedCount++
        }
        return importedCount
    }

    private fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.contains("..") || path.contains('\u0000')) return false
        val root = File("/safe_root")
        val target = File(root, path).canonicalPath
        return target.startsWith(root.canonicalPath)
    }

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Entry exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB).")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun isSupportedActivityJson(lowerName: String): Boolean {
        return lowerName.contains("liked") ||
            lowerName.contains("saved") ||
            lowerName.contains("reels") ||
            lowerName.contains("watch") ||
            lowerName.endsWith(".json")
    }

    private fun parseInstagramJson(
        raw: String,
        fileName: String,
        out: MutableList<ImportedReelCandidate>,
        sources: MutableSet<String>
    ) {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return

        val arraysToInspect = mutableListOf<Pair<String, JSONArray>>()
        if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = obj.optJSONArray(k)
                if (arr != null) arraysToInspect.add(k to arr)
            }
        } else {
            arraysToInspect.add(fileName.substringAfterLast('/') to JSONArray(trimmed))
        }

        for ((sectionKey, arr) in arraysToInspect) {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val title = item.optString("title").takeIf { it.isNotBlank() }
                val listData = item.optJSONObject("string_list_data")
                val strArr = item.optJSONArray("string_list_data")
                val firstEntry = strArr?.optJSONObject(0) ?: listData
                val href = firstEntry?.optString("href")?.takeIf { it.isNotBlank() }
                    ?: item.optString("uri").takeIf { it.isNotBlank() }
                val tsSeconds = firstEntry?.optLong("timestamp", 0L)
                    ?: item.optLong("creation_timestamp", 0L)
                val tsMs = if (tsSeconds > 0L) tsSeconds * 1000L else System.currentTimeMillis()
                val value = firstEntry?.optString("value")?.takeIf { it.isNotBlank() }

                val looksLikeReel = href?.contains("/reel") == true ||
                    sectionKey.contains("reel", ignoreCase = true) ||
                    fileName.contains("reel", ignoreCase = true)
                if (looksLikeReel || (!title.isNullOrBlank() && sectionKey.contains("like", ignoreCase = true)) || sectionKey.contains("saved", ignoreCase = true)) {
                    sources.add(sectionKey)
                    out.add(
                        ImportedReelCandidate(
                            creatorUsername = title?.removePrefix("@")?.lowercase()?.take(60),
                            caption = value?.take(240),
                            officialUrl = href,
                            timestampMs = tsMs,
                            sourceKind = sectionKey.uppercase().take(24)
                        )
                    )
                }
            }
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx) ?: "export.json"
            }
        }
        return uri.lastPathSegment ?: "export.json"
    }
}
