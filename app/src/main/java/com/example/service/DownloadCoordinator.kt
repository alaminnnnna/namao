package com.example.service

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.ContextCompat
import com.example.data.db.DownloadDao
import com.example.data.db.DownloadEntity
import com.example.data.db.SegmentDao
import com.example.data.prefs.NamaoSettings
import com.example.data.prefs.SecureTokenStore
import com.example.data.prefs.SettingsDataStore
import com.example.domain.logic.DownloadRouter
import com.example.domain.logic.UrlExtractor
import com.example.domain.model.DownloadState
import com.example.domain.model.EngineType
import com.example.domain.model.FormatOption
import com.example.domain.model.MediaInfoResult
import com.example.domain.model.TelegramUploadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DownloadCoordinator(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val segmentDao: SegmentDao,
    private val settingsStore: SettingsDataStore,
    private val secureStore: SecureTokenStore,
    private val cookieRepository: CookieRepository,
    private val engine: SegmentedDownloadEngine,
    private val mediaStoreWriter: MediaStoreWriter,
    private val telegramService: TelegramUploadService,
    private val mediaExtractorService: MediaExtractorService? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val queueMutex = Mutex()
    private val latestSettings = MutableStateFlow(NamaoSettings())

    val downloadsFlow: Flow<List<DownloadEntity>> = downloadDao.observeAll()

    init {
        scope.launch {
            settingsStore.settings.collect { latestSettings.value = it }
        }
    }

    suspend fun enqueueDownload(
        mediaInfo: MediaInfoResult,
        format: FormatOption,
        sendToTelegram: Boolean,
    ): String {
        val settings = settingsStore.settings.first()
        val id = UUID.randomUUID().toString()
        val route = DownloadRouter.route(mediaInfo, format, settings.connectionsPerDownload)
        val ext = format.ext.ifBlank { "mp4" }
        val baseTitle = mediaInfo.directFileName?.substringBeforeLast('.') ?: mediaInfo.title
        val fileName = UrlExtractor.sanitizeFileName("$baseTitle.$ext", ext)

        val requiredBytes = format.effectiveSizeBytes ?: mediaInfo.directFileSize ?: -1L
        if (requiredBytes > 0L && !mediaStoreWriter.hasEnoughFreeSpace(requiredBytes)) {
            throw IllegalStateException("Not enough free storage space for ${UrlExtractor.formatBytes(requiredBytes)}.")
        }

        val cookieHeader = if (mediaInfo.cookieSiteUsed != null) {
            cookieRepository.findMatchingCookiesForUrl(mediaInfo.url, requireAlwaysUseFlag = false)?.second
                ?: cookieRepository.findMatchingCookiesForUrl(route.primaryUrl, requireAlwaysUseFlag = false)?.second
        } else {
            cookieRepository.findMatchingCookiesForUrl(mediaInfo.url, requireAlwaysUseFlag = true)?.second
        }

        val headersJson = if (format.httpHeaders.isNotEmpty()) {
            JSONObject(format.httpHeaders).toString()
        } else {
            null
        }

        val entity = DownloadEntity(
            id = id,
            url = mediaInfo.url,
            resolvedUrl = route.primaryUrl,
            pairedAudioUrl = route.pairedAudioUrl,
            title = mediaInfo.title,
            uploader = mediaInfo.uploader,
            thumbnailUrl = mediaInfo.thumbnailUrl,
            durationSec = mediaInfo.durationSec,
            formatId = format.formatId,
            formatLabel = format.qualityBadge,
            ext = ext,
            engine = route.engine.key,
            state = DownloadState.QUEUED.key,
            bytesTotal = requiredBytes,
            tempPath = mediaStoreWriter.createTempFile(id, ext).absolutePath,
            fileName = fileName,
            mimeType = route.mimeType,
            connections = route.connections,
            sendToTelegram = sendToTelegram,
            telegramState = if (sendToTelegram) TelegramUploadState.QUEUED.key else TelegramUploadState.NONE.key,
            httpHeadersJson = headersJson,
            cookieHeader = cookieHeader,
            sortOrder = System.currentTimeMillis(),
        )
        downloadDao.upsert(entity)
        scheduleQueue()
        return id
    }

    fun scheduleQueue() {
        scope.launch {
            queueMutex.withLock {
                val settings = settingsStore.settings.first()
                val runnable = downloadDao.getRunnable()
                val runningCount = activeJobs.count { it.value.isActive }
                val slotsAvailable = (settings.maxConcurrentDownloads - runningCount).coerceAtLeast(0)

                val queuedItems = runnable.filter {
                    it.state == DownloadState.QUEUED.key && !activeJobs.containsKey(it.id)
                }

                var startedAny = runningCount > 0
                queuedItems.take(slotsAvailable).forEach { item ->
                    startItemJob(item)
                    startedAny = true
                }

                if (startedAny || runnable.any { DownloadState.fromKey(it.state).isRunning }) {
                    startForegroundService()
                }
            }
        }
    }

    private fun startItemJob(item: DownloadEntity) {
        val job = scope.launch {
            try {
                runDownloadPipeline(item.id)
            } finally {
                activeJobs.remove(item.id)
                scheduleQueue()
            }
        }
        activeJobs[item.id] = job
    }

    private suspend fun runDownloadPipeline(downloadId: String) {
        var item = downloadDao.getById(downloadId) ?: return
        val settings = latestSettings.value

        if (settings.wifiOnly && !isOnWifi()) {
            downloadDao.updateStateAndError(
                id = downloadId,
                state = DownloadState.PAUSED.key,
                errorCode = "WIFI_ONLY",
                errorMessage = "Paused: waiting for Wi-Fi connection",
            )
            return
        }

        val tempFile = item.tempPath?.let { File(it) } ?: mediaStoreWriter.createTempFile(item.id, item.ext)
        downloadDao.updateStateAndError(downloadId, DownloadState.DOWNLOADING.key, null, null)

        try {
            try {
                executeEngineTransfer(item, tempFile, settings)
            } catch (httpErr: HttpStatusException) {
                val extractor = mediaExtractorService
                if (httpErr.code == 403 && extractor != null) {
                    // Smart 403 Recovery: re-resolve fresh unthrottled stream URL (e.g. YouTube ANDROID_VR / IOS) and retry once
                    val refreshed = runCatching {
                        extractor.resolve(item.url, forceWithCookies = !item.cookieHeader.isNullOrBlank())
                    }.getOrNull()
                    val matchedFmt = refreshed?.formats?.firstOrNull {
                        it.formatId == item.formatId || it.qualityBadge == item.formatLabel
                    } ?: refreshed?.formats?.let { DownloadRouter.pickBestVideo(it) }

                    if (matchedFmt != null) {
                        val updatedHeadersJson = if (matchedFmt.httpHeaders.isNotEmpty()) {
                            JSONObject(matchedFmt.httpHeaders).toString()
                        } else {
                            null
                        }
                        item = item.copy(
                            resolvedUrl = matchedFmt.url,
                            pairedAudioUrl = matchedFmt.pairedAudioUrl,
                            httpHeadersJson = updatedHeadersJson,
                            connections = 1,
                        )
                        downloadDao.upsert(item)
                        segmentDao.deleteForDownload(item.id)
                        runCatching { tempFile.delete() }
                        executeEngineTransfer(item, tempFile, settings)
                    } else {
                        throw httpErr
                    }
                } else {
                    throw httpErr
                }
            }

            downloadDao.updateStateAndError(item.id, DownloadState.MERGING.key, null, null)
            val saved = mediaStoreWriter.saveToPublicDownloads(
                tempFile = tempFile,
                desiredFileName = item.fileName,
                mimeType = item.mimeType,
                folderName = latestSettings.value.downloadFolderName,
            )
            segmentDao.deleteForDownload(item.id)
            downloadDao.markCompleted(item.id, saved.uriString, saved.finalFileName)
            DownloadForegroundService.notifyCompleted(context, item.title, saved.uriString, item.mimeType)

            if (item.sendToTelegram || latestSettings.value.telegramAutoSend) {
                uploadItemToTelegram(item.id)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val friendly = toFriendlyErrorMessage(t)
            downloadDao.updateStateAndError(
                id = item.id,
                state = DownloadState.FAILED.key,
                errorCode = (t as? HttpStatusException)?.code?.toString() ?: "ERR",
                errorMessage = friendly,
            )
        }
    }

    private suspend fun executeEngineTransfer(
        item: DownloadEntity,
        tempFile: File,
        settings: NamaoSettings,
    ) {
        val headers = parseHeaders(item.httpHeadersJson)
        val engineType = EngineType.fromKey(item.engine)
        var lastDbUpdateMs = 0L

        suspend fun emitDbProgress(progress: EngineProgress, maxFraction: Float = 1f) {
            val now = System.currentTimeMillis()
            val isTerminal = progress.bytesTotal > 0L && progress.bytesDone >= progress.bytesTotal
            if (!isTerminal && now - lastDbUpdateMs < 95L) return
            lastDbUpdateMs = now

            val pct = if (progress.bytesTotal > 0L) {
                (progress.bytesDone.toFloat() / progress.bytesTotal.toFloat()).coerceIn(0f, maxFraction)
            } else {
                0f
            }
            downloadDao.updateProgress(
                id = item.id,
                state = DownloadState.DOWNLOADING.key,
                progress = pct,
                bytesDone = progress.bytesDone,
                bytesTotal = progress.bytesTotal,
                speedBps = progress.speedBps,
                etaSec = progress.etaSec,
            )
        }

        when (engineType) {
            EngineType.HLS_PLAYLIST -> {
                engine.downloadHlsPlaylist(
                    downloadId = item.id,
                    playlistUrl = item.resolvedUrl,
                    destTempFile = tempFile,
                    headers = headers,
                    cookieHeader = item.cookieHeader,
                    speedLimitKbpsProvider = { latestSettings.value.speedLimitKbps },
                    onProgress = { progress -> emitDbProgress(progress) },
                )
            }

            EngineType.MULTI_SEGMENT, EngineType.SINGLE_STREAM -> {
                val connCount = if (engineType == EngineType.SINGLE_STREAM) 1 else item.connections
                val audioUrl = item.pairedAudioUrl
                if (!audioUrl.isNullOrBlank()) {
                    val videoTemp = File(mediaStoreWriter.tempDirectory(), "vid_${item.id}.${item.ext}")
                    val audioExt = if (item.ext.equals("webm", true)) "webm" else "m4a"
                    val audioTemp = File(mediaStoreWriter.tempDirectory(), "aud_${item.id}.$audioExt")

                    engine.downloadFile(
                        downloadId = item.id,
                        url = item.resolvedUrl,
                        destTempFile = videoTemp,
                        connections = connCount,
                        knownTotalBytes = item.bytesTotal,
                        headers = headers,
                        cookieHeader = item.cookieHeader,
                        speedLimitKbpsProvider = { latestSettings.value.speedLimitKbps },
                        autoRetry = settings.autoRetry,
                        onProgress = { progress -> emitDbProgress(progress, maxFraction = 0.9f) },
                    )

                    downloadDao.updateStateAndError(item.id, DownloadState.MERGING.key, null, null)
                    engine.downloadFile(
                        downloadId = "${item.id}_aud",
                        url = audioUrl,
                        destTempFile = audioTemp,
                        connections = 2,
                        knownTotalBytes = -1L,
                        headers = headers,
                        cookieHeader = item.cookieHeader,
                        speedLimitKbpsProvider = { latestSettings.value.speedLimitKbps },
                        autoRetry = settings.autoRetry,
                        onProgress = {},
                    )

                    val mergedOk = MediaMuxerHelper.muxVideoAndAudio(
                        videoFile = videoTemp,
                        audioFile = audioTemp,
                        outputFile = tempFile,
                        preferWebm = item.ext.equals("webm", true),
                    )
                    if (mergedOk) {
                        videoTemp.delete()
                        audioTemp.delete()
                    } else {
                        videoTemp.copyTo(tempFile, overwrite = true)
                        videoTemp.delete()
                        audioTemp.delete()
                    }
                } else {
                    engine.downloadFile(
                        downloadId = item.id,
                        url = item.resolvedUrl,
                        destTempFile = tempFile,
                        connections = connCount,
                        knownTotalBytes = item.bytesTotal,
                        headers = headers,
                        cookieHeader = item.cookieHeader,
                        speedLimitKbpsProvider = { latestSettings.value.speedLimitKbps },
                        autoRetry = settings.autoRetry,
                        onProgress = { progress -> emitDbProgress(progress) },
                    )
                }
            }
        }
    }

    suspend fun uploadItemToTelegram(downloadId: String) {
        val item = downloadDao.getById(downloadId) ?: return
        val uriString = item.finalUri ?: return
        val tgConfig = secureStore.telegramConfig.value
        val settings = latestSettings.value
        if (!tgConfig.isConfigured) {
            downloadDao.updateTelegramState(downloadId, TelegramUploadState.FAILED.key)
            return
        }
        if (settings.telegramWifiOnly && !isOnWifi()) {
            downloadDao.updateTelegramState(downloadId, TelegramUploadState.FAILED.key)
            return
        }

        downloadDao.updateTelegramState(downloadId, TelegramUploadState.UPLOADING.key)
        downloadDao.updateStateAndError(downloadId, DownloadState.UPLOADING.key, null, null)

        val result = telegramService.uploadUri(
            config = tgConfig,
            uriString = uriString,
            fileName = item.fileName,
            mimeType = item.mimeType,
            title = item.title,
            sourceUrl = item.url,
            includeCaption = settings.telegramIncludeCaption,
            onProgress = { sent, total ->
                val pct = if (total > 0L) (sent.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                downloadDao.updateProgress(
                    id = item.id,
                    state = DownloadState.UPLOADING.key,
                    progress = pct,
                    bytesDone = sent,
                    bytesTotal = total,
                    speedBps = 0L,
                    etaSec = null,
                )
            },
        )

        when (result) {
            is TelegramResult.Success -> {
                downloadDao.updateTelegramState(downloadId, TelegramUploadState.UPLOADED.key, result.messageId)
                downloadDao.updateStateAndError(downloadId, DownloadState.COMPLETED.key, null, null)
                if (settings.telegramDeleteAfterUpload) {
                    mediaStoreWriter.deleteSavedFile(uriString)
                }
            }
            is TelegramResult.Error -> {
                downloadDao.updateTelegramState(downloadId, TelegramUploadState.FAILED.key)
                downloadDao.updateStateAndError(
                    id = downloadId,
                    state = DownloadState.COMPLETED.key,
                    errorCode = "TG_ERR",
                    errorMessage = result.message,
                )
            }
        }
    }

    fun pauseDownload(downloadId: String) {
        scope.launch {
            activeJobs[downloadId]?.cancel()
            activeJobs.remove(downloadId)
            downloadDao.updateStateAndError(downloadId, DownloadState.PAUSED.key, null, null)
        }
    }

    fun resumeDownload(downloadId: String) {
        scope.launch {
            downloadDao.updateStateAndError(downloadId, DownloadState.QUEUED.key, null, null)
            scheduleQueue()
        }
    }

    fun retryDownload(downloadId: String) {
        scope.launch {
            downloadDao.updateStateAndError(downloadId, DownloadState.QUEUED.key, null, null)
            scheduleQueue()
        }
    }

    fun cancelDownload(downloadId: String) {
        scope.launch {
            activeJobs[downloadId]?.cancel()
            activeJobs.remove(downloadId)
            val item = downloadDao.getById(downloadId)
            item?.tempPath?.let { runCatching { File(it).delete() } }
            segmentDao.deleteForDownload(downloadId)
            downloadDao.updateStateAndError(downloadId, DownloadState.CANCELLED.key, null, null)
        }
    }

    fun deleteDownload(downloadId: String, deleteSavedFile: Boolean = false) {
        scope.launch {
            activeJobs[downloadId]?.cancel()
            activeJobs.remove(downloadId)
            val item = downloadDao.getById(downloadId)
            item?.tempPath?.let { runCatching { File(it).delete() } }
            if (deleteSavedFile) {
                mediaStoreWriter.deleteSavedFile(item?.finalUri)
            }
            downloadDao.deleteById(downloadId)
        }
    }

    fun pauseAll() {
        scope.launch {
            activeJobs.values.forEach { it.cancel() }
            activeJobs.clear()
            downloadDao.getUnfinished().forEach { item ->
                if (item.state != DownloadState.PAUSED.key) {
                    downloadDao.updateStateAndError(item.id, DownloadState.PAUSED.key, null, null)
                }
            }
        }
    }

    fun resumeAll() {
        scope.launch {
            downloadDao.getUnfinished().forEach { item ->
                if (item.state == DownloadState.PAUSED.key) {
                    downloadDao.updateStateAndError(item.id, DownloadState.QUEUED.key, null, null)
                }
            }
            scheduleQueue()
        }
    }

    fun restoreInterruptedOnStartup(fromBoot: Boolean = false) {
        scope.launch {
            val settings = settingsStore.settings.first()
            if (fromBoot && !settings.resumeOnBoot) return@launch
            val unfinished = downloadDao.getUnfinished()
            var anyQueued = false
            unfinished.forEach { item ->
                if (item.state == DownloadState.DOWNLOADING.key ||
                    item.state == DownloadState.FETCHING.key ||
                    item.state == DownloadState.MERGING.key
                ) {
                    downloadDao.updateStateAndError(item.id, DownloadState.QUEUED.key, null, null)
                    anyQueued = true
                } else if (item.state == DownloadState.QUEUED.key) {
                    anyQueued = true
                }
            }
            if (anyQueued) {
                scheduleQueue()
            }
        }
    }

    fun swapOrder(first: DownloadEntity, second: DownloadEntity) {
        scope.launch {
            downloadDao.updateSortOrder(first.id, second.sortOrder)
            downloadDao.updateSortOrder(second.id, first.sortOrder)
        }
    }

    fun clearFinished() {
        scope.launch { downloadDao.clearFinished() }
    }

    private fun startForegroundService() {
        val intent = Intent(context, DownloadForegroundService::class.java)
        runCatching { ContextCompat.startForegroundService(context, intent) }
    }

    private fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun parseHeaders(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            buildMap {
                obj.keys().forEach { key -> put(key, obj.optString(key)) }
            }
        }.getOrDefault(emptyMap())
    }

    private fun toFriendlyErrorMessage(t: Throwable): String {
        val code = (t as? HttpStatusException)?.code
        return when (code) {
            401, 403 -> "Access denied (HTTP $code). Link may have expired or require sign-in cookies."
            404, 410 -> "Source link expired or unavailable (HTTP $code). Re-fetch formats and retry."
            429 -> "Too many requests (HTTP 429). Wait a moment and tap Retry."
            in 500..599 -> "Server error (HTTP $code). Try again shortly."
            else -> t.message?.takeIf { it.isNotBlank() } ?: "Download interrupted. Tap Retry to resume."
        }
    }
}
