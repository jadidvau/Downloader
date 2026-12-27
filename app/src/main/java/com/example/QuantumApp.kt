package com.example

import android.app.Application
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.example.data.DataUsageTracker
import com.example.data.DownloadDatabase
import com.example.data.DownloadRepository
import com.example.data.QuantumPreferences
import com.example.engine.SegmentedDownloadEngine
import com.example.engine.VideoResolver
import com.example.network.NetworkInterfaceManager
import com.example.scheduler.DownloadScheduler
import com.example.service.DownloadService
import com.example.stream.AddonManager
import com.example.stream.StreamCatalogRepository
import com.example.stream.StreamStore
import com.example.updater.UpdateManager
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

@UnstableApi
class QuantumApp : Application(), ImageLoaderFactory {
    lateinit var preferences: QuantumPreferences
        private set

    lateinit var dataUsageTracker: DataUsageTracker
        private set

    lateinit var database: DownloadDatabase
        private set

    lateinit var repository: DownloadRepository
        private set

    lateinit var networkManager: NetworkInterfaceManager
        private set

    lateinit var downloadEngine: SegmentedDownloadEngine
        private set

    lateinit var videoResolver: VideoResolver
        private set

    lateinit var downloadScheduler: DownloadScheduler
        private set

    lateinit var streamStore: StreamStore
        private set

    lateinit var streamOkHttpClient: OkHttpClient
        private set

    lateinit var addonManager: AddonManager
        private set

    lateinit var streamCatalogRepository: StreamCatalogRepository
        private set

    lateinit var updateManager: UpdateManager
        private set

    var mediaCache: SimpleCache? = null
        private set

    override fun onCreate() {
        super.onCreate()
        DownloadService.ensureNotificationChannel(this)

        val streamDispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 16
        }
        streamOkHttpClient = OkHttpClient.Builder()
            .connectionPool(ConnectionPool(32, 5, TimeUnit.MINUTES))
            .dispatcher(streamDispatcher)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                    .build()
                chain.proceed(req)
            }
            .build()

        mediaCache = runCatching {
            val cacheDir = File(cacheDir, "quantum_media_cache").apply { mkdirs() }
            val evictor = LeastRecentlyUsedCacheEvictor(100L * 1024L * 1024L)
            SimpleCache(cacheDir, evictor, StandaloneDatabaseProvider(this))
        }.getOrNull()

        preferences = QuantumPreferences(this)
        dataUsageTracker = DataUsageTracker(this)
        database = DownloadDatabase.getInstance(this)
        repository = DownloadRepository(database.downloadDao(), database.segmentDao())
        networkManager = NetworkInterfaceManager(
            context = this,
            dataUsageTracker = dataUsageTracker
        ).apply {
            val saved = preferences.settings.value
            setWifiEnabled(saved.wifiEnabled)
            setMobileEnabled(saved.mobileEnabled)
            start()
        }
        downloadEngine = SegmentedDownloadEngine(
            context = this,
            repository = repository,
            networkManager = networkManager,
            preferences = preferences,
            dataUsageTracker = dataUsageTracker
        )
        videoResolver = VideoResolver(
            context = this,
            repository = repository,
            networkManager = networkManager,
            dataUsageTracker = dataUsageTracker
        ).apply {
            initializeAsync()
        }
        downloadScheduler = DownloadScheduler(
            context = this,
            preferences = preferences,
            networkManager = networkManager,
            downloadEngine = downloadEngine
        ).apply {
            startBatteryGuard()
            syncSchedule()
        }
        streamStore = StreamStore(this)
        addonManager = AddonManager(
            context = this,
            httpClient = streamOkHttpClient
        )
        streamCatalogRepository = StreamCatalogRepository(
            context = this,
            networkManager = networkManager,
            addonManager = addonManager
        )
        updateManager = UpdateManager(this)
    }

    override fun newImageLoader(): ImageLoader {
        val imageHttpClient = streamOkHttpClient.newBuilder()
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                    .build()
                chain.proceed(req)
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(imageHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "quantum_image_cache"))
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }

    override fun onTerminate() {
        runCatching { mediaCache?.release() }
        mediaCache = null
        downloadScheduler.stopBatteryGuard()
        dataUsageTracker.stop()
        networkManager.stop()
        super.onTerminate()
    }
}

