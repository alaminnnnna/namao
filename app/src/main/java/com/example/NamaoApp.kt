package com.example

import android.app.Application
import com.example.data.db.NamaoDatabase
import com.example.data.prefs.SecureTokenStore
import com.example.data.prefs.SettingsDataStore
import com.example.service.CookieRepository
import com.example.service.DownloadCoordinator
import com.example.service.MediaExtractorService
import com.example.service.MediaStoreWriter
import com.example.service.SegmentedDownloadEngine
import com.example.service.TelegramUploadService
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    private val ipv4FirstDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return Dns.SYSTEM.lookup(hostname).sortedBy { addr ->
                if (addr is Inet4Address) 0 else 1
            }
        }
    }

    val okHttpClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        }
        OkHttpClient.Builder()
            .dns(ipv4FirstDns)
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(20, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val database: NamaoDatabase by lazy { NamaoDatabase.build(application) }
    val settingsStore: SettingsDataStore by lazy { SettingsDataStore(application) }
    val secureStore: SecureTokenStore by lazy { SecureTokenStore(application) }
    val mediaStoreWriter: MediaStoreWriter by lazy { MediaStoreWriter(application) }

    val cookieRepository: CookieRepository by lazy {
        CookieRepository(
            accountDao = database.accountCookieDao(),
            secureStore = secureStore,
        )
    }

    val mediaExtractorService: MediaExtractorService by lazy {
        MediaExtractorService(
            okHttpClient = okHttpClient,
            cookieRepository = cookieRepository,
        )
    }

    val telegramUploadService: TelegramUploadService by lazy {
        TelegramUploadService(
            context = application,
            okHttpClient = okHttpClient,
        )
    }

    val downloadEngine: SegmentedDownloadEngine by lazy {
        SegmentedDownloadEngine(
            okHttpClient = okHttpClient,
            segmentDao = database.segmentDao(),
        )
    }

    val downloadCoordinator: DownloadCoordinator by lazy {
        DownloadCoordinator(
            context = application,
            downloadDao = database.downloadDao(),
            segmentDao = database.segmentDao(),
            settingsStore = settingsStore,
            secureStore = secureStore,
            cookieRepository = cookieRepository,
            engine = downloadEngine,
            mediaStoreWriter = mediaStoreWriter,
            telegramService = telegramUploadService,
            mediaExtractorService = mediaExtractorService,
        )
    }
}

class NamaoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
