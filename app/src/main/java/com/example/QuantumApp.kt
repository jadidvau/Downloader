package com.example

import android.app.Application
import com.example.data.DownloadDatabase
import com.example.data.DownloadRepository
import com.example.data.QuantumPreferences
import com.example.engine.SegmentedDownloadEngine
import com.example.network.NetworkInterfaceManager
import com.example.service.DownloadService
import com.example.updater.UpdateManager

class QuantumApp : Application() {
    lateinit var preferences: QuantumPreferences
        private set

    lateinit var database: DownloadDatabase
        private set

    lateinit var repository: DownloadRepository
        private set

    lateinit var networkManager: NetworkInterfaceManager
        private set

    lateinit var downloadEngine: SegmentedDownloadEngine
        private set

    lateinit var updateManager: UpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        DownloadService.ensureNotificationChannel(this)

        preferences = QuantumPreferences(this)
        database = DownloadDatabase.getInstance(this)
        repository = DownloadRepository(database.downloadDao(), database.segmentDao())
        networkManager = NetworkInterfaceManager(this).apply {
            val saved = preferences.settings.value
            setWifiEnabled(saved.wifiEnabled)
            setMobileEnabled(saved.mobileEnabled)
            start()
        }
        downloadEngine = SegmentedDownloadEngine(
            context = this,
            repository = repository,
            networkManager = networkManager,
            preferences = preferences
        )
        updateManager = UpdateManager(this)
    }

    override fun onTerminate() {
        networkManager.stop()
        super.onTerminate()
    }
}
