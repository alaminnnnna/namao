package com.example.domain.logic

import com.example.domain.model.EngineType
import com.example.domain.model.FormatOption
import com.example.domain.model.MediaInfoResult
import kotlin.math.roundToInt

data class DownloadRoute(
    val engine: EngineType,
    val primaryUrl: String,
    val connections: Int,
    val pairedAudioUrl: String? = null,
    val mimeType: String,
)

object DownloadRouter {

    private const val TWO_MB = 2L * 1024L * 1024L
    private const val FIFTEEN_MB = 15L * 1024L * 1024L

    fun scaleConnectionsForSize(preferredConnections: Int, knownSizeBytes: Long?): Int {
        val clamped = preferredConnections.coerceIn(1, 16)
        if (knownSizeBytes == null || knownSizeBytes <= 0L) {
            return clamped.coerceAtMost(8)
        }
        return when {
            knownSizeBytes <= 512_000L -> 1
            knownSizeBytes < TWO_MB -> clamped.coerceAtMost(2)
            knownSizeBytes < FIFTEEN_MB -> clamped.coerceAtMost(4)
            else -> clamped
        }
    }

    fun route(
        info: MediaInfoResult,
        format: FormatOption,
        preferredConnections: Int,
    ): DownloadRoute {
        val clampedConnections = preferredConnections.coerceIn(1, 16)
        val mime = guessMimeType(format.ext, info.directMimeType)

        if (format.isHls) {
            return DownloadRoute(
                engine = EngineType.HLS_PLAYLIST,
                primaryUrl = format.url,
                connections = clampedConnections.coerceAtMost(6),
                mimeType = mime,
            )
        }

        if (info.isDirectFile && !info.acceptsRanges) {
            return DownloadRoute(
                engine = EngineType.SINGLE_STREAM,
                primaryUrl = format.url,
                connections = 1,
                mimeType = mime,
            )
        }

        val knownSize = format.effectiveSizeBytes ?: info.directFileSize
        val effectiveConnections = scaleConnectionsForSize(clampedConnections, knownSize)

        return DownloadRoute(
            engine = EngineType.MULTI_SEGMENT,
            primaryUrl = format.url,
            connections = effectiveConnections,
            pairedAudioUrl = format.pairedAudioUrl,
            mimeType = mime,
        )
    }

    /**
     * Deduplicates redundant/DRC formats, builds clean unified Video + Audio auto-merge
     * rows from DASH video-only streams paired with compatible audio, and sorts descending.
     */
    fun prepareDisplayFormats(rawFormats: List<FormatOption>): List<FormatOption> {
        val valid = rawFormats.filter { it.url.startsWith("http") }
        if (valid.isEmpty()) return emptyList()

        // Deduplicate native combined formats by (height, fps, ext)
        val nativeCombined = sortFormatsDescending(valid.filter { it.isCombined })
            .distinctBy { "${it.height}_${it.fps}_${it.ext.lowercase()}" }

        // Deduplicate audio-only tracks: group by (acodec family, rounded bitrate bucket)
        val dedupAudio = sortFormatsDescending(valid.filter { it.isAudioOnly })
            .filterNot { fmt ->
                // Filter redundant DRC duplicate tracks if a standard non-DRC track exists at same bitrate
                fmt.formatId.contains("drc", ignoreCase = true) ||
                    fmt.formatNote.contains("drc", ignoreCase = true)
            }
            .ifEmpty { sortFormatsDescending(valid.filter { it.isAudioOnly }) }
            .distinctBy { fmt ->
                val codecFamily = when {
                    fmt.ext.equals("m4a", true) || fmt.acodec.contains("mp4a", true) -> "m4a"
                    fmt.acodec.contains("opus", true) || fmt.ext.equals("webm", true) -> "opus"
                    else -> fmt.ext.lowercase()
                }
                val bitrateBucket = ((fmt.tbrKbps ?: 128.0) / 16.0).roundToInt() * 16
                "${codecFamily}_$bitrateBucket"
            }
            .map { fmt ->
                val kbps = fmt.tbrKbps?.roundToInt()
                val label = if (kbps != null && kbps > 0) {
                    "$kbps kbps ${fmt.ext.uppercase()}"
                } else {
                    fmt.formatNote.ifBlank { fmt.ext.uppercase() }
                }
                fmt.copy(
                    formatNote = if (fmt.formatNote.isBlank() || fmt.formatNote == "Audio stream") label else fmt.formatNote,
                )
            }

        val bestM4aAudio = dedupAudio.firstOrNull {
            it.ext.equals("m4a", ignoreCase = true) || it.acodec.contains("mp4a", ignoreCase = true)
        } ?: dedupAudio.firstOrNull()

        val bestWebmAudio = dedupAudio.firstOrNull {
            it.ext.equals("webm", ignoreCase = true) || it.acodec.contains("opus", ignoreCase = true)
        } ?: bestM4aAudio

        // Deduplicate video-only streams by (height, fps, ext)
        val dedupVideoOnly = sortFormatsDescending(valid.filter { it.isVideoOnly })
            .distinctBy { "${it.height}_${it.fps}_${it.ext.lowercase()}" }
            .map { v ->
                val compatibleAudio = if (v.ext.equals("webm", true)) bestWebmAudio else bestM4aAudio
                if (compatibleAudio != null && v.pairedAudioUrl == null) {
                    v.copy(pairedAudioUrl = compatibleAudio.url, pairedAudioExt = compatibleAudio.ext)
                } else {
                    v
                }
            }

        // Synthesize smart combined (Video + Audio Auto-Merge) options for every unique resolution
        // Prefer MP4 video + M4A audio so Android MediaMuxer merges natively into universally playable MP4.
        val existingCombinedKeys = nativeCombined.map { "${it.height}_${it.fps}" }.toMutableSet()
        val synthesizedCombined = mutableListOf<FormatOption>()

        val videoByResolution = dedupVideoOnly
            .filter { it.height > 0 && it.pairedAudioUrl != null }
            .groupBy { "${it.height}_${it.fps}" }

        for ((resKey, candidates) in videoByResolution) {
            // Prefer MP4 (H.264/HEVC) candidate for maximum compatibility with MediaMuxer & players
            val preferred = candidates.firstOrNull { it.ext.equals("mp4", true) } ?: candidates.first()
            val pairedAudio = if (preferred.ext.equals("webm", true)) bestWebmAudio else bestM4aAudio
            if (pairedAudio != null) {
                // Skip if native progressive exists at exact same resolution & non-MP4, otherwise keep native + HD merged
                if (resKey !in existingCombinedKeys || preferred.height >= 720) {
                    val alreadyHasRes = resKey in existingCombinedKeys
                    if (!alreadyHasRes) {
                        val combinedSize = if (preferred.effectiveSizeBytes != null && pairedAudio.effectiveSizeBytes != null) {
                            preferred.effectiveSizeBytes!! + pairedAudio.effectiveSizeBytes!!
                        } else {
                            preferred.filesize
                        }
                        synthesizedCombined += preferred.copy(
                            formatId = "mux_${preferred.formatId}",
                            ext = if (preferred.ext.equals("webm", true)) "webm" else "mp4",
                            acodec = pairedAudio.acodec,
                            filesize = combinedSize,
                            formatNote = "Auto Merge • ${preferred.ext.uppercase()} + ${pairedAudio.ext.uppercase()}",
                            pairedAudioUrl = pairedAudio.url,
                            pairedAudioExt = pairedAudio.ext,
                        )
                        existingCombinedKeys += resKey
                    }
                }
            }
        }

        val allCombined = sortFormatsDescending(nativeCombined + synthesizedCombined)
            .distinctBy { "${it.height}_${it.fps}_${it.ext.lowercase()}" }

        return allCombined + dedupVideoOnly + dedupAudio
    }

    fun sortFormatsDescending(formats: List<FormatOption>): List<FormatOption> {
        return formats.sortedWith(
            compareByDescending<FormatOption> { it.height }
                .thenByDescending { it.fps }
                .thenByDescending { it.tbrKbps ?: 0.0 }
                .thenByDescending { it.effectiveSizeBytes ?: 0L }
                .thenBy { it.ext },
        )
    }

    fun pickBestVideo(formats: List<FormatOption>): FormatOption? {
        val combined = sortFormatsDescending(formats.filter { it.isCombined })
        val videoOnly = sortFormatsDescending(formats.filter { it.isVideoOnly })
        val bestCombined = combined.firstOrNull()
        val bestVideoOnly = videoOnly.firstOrNull()
        return when {
            bestCombined != null && bestVideoOnly != null ->
                if (bestVideoOnly.height > bestCombined.height) bestVideoOnly else bestCombined
            else -> bestCombined ?: bestVideoOnly ?: formats.firstOrNull()
        }
    }

    fun pickBestAudio(formats: List<FormatOption>, preferredExt: String? = null): FormatOption? {
        val audioOnly = sortFormatsDescending(formats.filter { it.isAudioOnly })
        if (preferredExt != null) {
            audioOnly.firstOrNull { it.ext.equals(preferredExt, ignoreCase = true) }?.let { return it }
        }
        return audioOnly.firstOrNull() ?: formats.lastOrNull()
    }

    fun guessMimeType(ext: String, fallback: String? = null): String {
        return when (ext.lowercase()) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "opus", "ogg" -> "audio/ogg"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            else -> fallback?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        }
    }
}
