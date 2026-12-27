package com.example

import android.app.Application
import com.example.data.DataUsageTracker
import com.example.data.DownloadDatabase
import com.example.data.DownloadRepository
import com.example.data.QuantumPreferences
import com.example.engine.SegmentedDownloadEngine
import com.example.engine.VideoResolver
import com.example.network.NetworkInterfaceManager
import com.example.scheduler.DownloadScheduler
import com.example.service.DownloadService
import com.example.stream.StreamCatalogRepository
import com.example.stream.StreamStore
import com.example.updater.UpdateManager

class QuantumApp : Application() {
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

    lateinit var streamCatalogRepository: StreamCatalogRepository
        private set

    lateinit var updateManager: UpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        DownloadService.ensureNotificationChannel(this)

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
        streamCatalogRepository = StreamCatalogRepository(networkManager)
        updateManager = UpdateManager(this)
    }

    override fun onTerminate() {
        downloadScheduler.stopBatteryGuard()
        dataUsageTracker.stop()
        networkManager.stop()
        super.onTerminate()
    }
}

