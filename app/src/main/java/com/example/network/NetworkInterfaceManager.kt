package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.data.DataUsageTracker
import com.example.data.NetworkSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class BoundClient(
    val source: NetworkSource,
    val client: OkHttpClient
)

data class SpeedHistory(
    val wifiSamplesBps: List<Long> = List(NetworkInterfaceManager.HISTORY_SECONDS) { 0L },
    val mobileSamplesBps: List<Long> = List(NetworkInterfaceManager.HISTORY_SECONDS) { 0L }
)

data class NetworkTelemetry(
    val wifiAvailable: Boolean = false,
    val mobileAvailable: Boolean = false,
    val defaultAvailable: Boolean = false,
    val wifiEnabled: Boolean = true,
    val mobileEnabled: Boolean = true,
    val wifiSpeedBytesPerSec: Long = 0L,
    val mobileSpeedBytesPerSec: Long = 0L,
    val totalSpeedBytesPerSec: Long = 0L,
    val peakSpeedBytesPerSec: Long = 0L,
    val wifiLinkDownMbps: Int = 0,
    val mobileLinkDownMbps: Int = 0,
    val wifiSessionBytes: Long = 0L,
    val mobileSessionBytes: Long = 0L
) {
    val wifiActive: Boolean get() = wifiEnabled && wifiAvailable
    val mobileActive: Boolean get() = mobileEnabled && mobileAvailable
    val isAggregating: Boolean get() = wifiActive && mobileActive
    val hasAnyNetwork: Boolean get() = wifiActive || mobileActive || defaultAvailable
}

class NetworkInterfaceManager(
    context: Context,
    private val dataUsageTracker: DataUsageTracker? = null
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _telemetry = MutableStateFlow(NetworkTelemetry())
    val telemetry: StateFlow<NetworkTelemetry> = _telemetry.asStateFlow()

    private val _speedHistory = MutableStateFlow(SpeedHistory())
    val speedHistory: StateFlow<SpeedHistory> = _speedHistory.asStateFlow()

    private val wifiRing = ArrayDeque<Long>(HISTORY_SECONDS).apply {
        repeat(HISTORY_SECONDS) { addLast(0L) }
    }
    private val mobileRing = ArrayDeque<Long>(HISTORY_SECONDS).apply {
        repeat(HISTORY_SECONDS) { addLast(0L) }
    }
    private var lastHistoryPushMs = 0L

    @Volatile
    private var wifiNetwork: Network? = null

    @Volatile
    private var mobileNetwork: Network? = null

    @Volatile
    private var wifiClient: OkHttpClient? = null

    @Volatile
    private var mobileClient: OkHttpClient? = null

    // High-throughput shared pool (64 keep-alive sockets, 5m TTL) prevents TLS/TCP handshake churn
    private val sharedConnectionPool = ConnectionPool(
        MAX_IDLE_CONNECTIONS,
        KEEP_ALIVE_MINUTES,
        TimeUnit.MINUTES
    )

    val defaultClient: OkHttpClient = buildBaseClient("default").build()

    // Lock-free byte counters sampled every 280ms across ALL active downloads
    private val wifiWindowBytes = AtomicLong(0L)
    private val mobileWindowBytes = AtomicLong(0L)
    private val defaultWindowBytes = AtomicLong(0L)
    private val wifiTotalSessionBytes = AtomicLong(0L)
    private val mobileTotalSessionBytes = AtomicLong(0L)

    private var smoothedWifiBps = 0.0
    private var smoothedMobileBps = 0.0
    private var smoothedDefaultBps = 0.0
    private var lastSampleTimeNs = System.nanoTime()

    private var wifiCallback: ConnectivityManager.NetworkCallback? = null
    private var mobileCallback: ConnectivityManager.NetworkCallback? = null
    private var defaultCallback: ConnectivityManager.NetworkCallback? = null
    private var samplerJob: Job? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        registerDefaultCallback()
        registerWifiRequest()
        registerMobileRequest()
        startSpeedSampler()
    }

    fun stop() {
        if (!started) return
        started = false
        samplerJob?.cancel()
        samplerJob = null
        unregisterSafely(wifiCallback)
        unregisterSafely(mobileCallback)
        unregisterSafely(defaultCallback)
        wifiCallback = null
        mobileCallback = null
        defaultCallback = null
        wifiNetwork = null
        mobileNetwork = null
        wifiClient = null
        mobileClient = null
    }

    fun setWifiEnabled(enabled: Boolean) {
        _telemetry.update { it.copy(wifiEnabled = enabled) }
    }

    fun setMobileEnabled(enabled: Boolean) {
        _telemetry.update { it.copy(mobileEnabled = enabled) }
    }

    fun recordBytes(source: NetworkSource, byteCount: Long) {
        if (byteCount <= 0L) return
        val preferWifi = _telemetry.value.wifiAvailable && _telemetry.value.wifiEnabled
        when (source) {
            NetworkSource.WIFI -> {
                wifiWindowBytes.addAndGet(byteCount)
                wifiTotalSessionBytes.addAndGet(byteCount)
            }
            NetworkSource.MOBILE -> {
                mobileWindowBytes.addAndGet(byteCount)
                mobileTotalSessionBytes.addAndGet(byteCount)
            }
            NetworkSource.DEFAULT -> {
                defaultWindowBytes.addAndGet(byteCount)
                if (preferWifi) {
                    wifiTotalSessionBytes.addAndGet(byteCount)
                } else {
                    mobileTotalSessionBytes.addAndGet(byteCount)
                }
            }
        }
        dataUsageTracker?.recordBytes(source, byteCount, preferWifiForDefault = preferWifi)
    }

    fun resetPeakSpeed() {
        _telemetry.update { it.copy(peakSpeedBytesPerSec = 0L) }
    }

    /**
     * Selects the best bound OkHttpClient for a given download segment index.
     * When both Wi-Fi and Mobile Data are enabled and connected, threads are distributed
     * across both physical interfaces to aggregate bandwidth with zero artificial cap.
     * If either interface drops, requests automatically fail over to the surviving network.
     */
    fun selectClientForSegment(segmentIndex: Int, preferAlternateFrom: NetworkSource? = null): BoundClient {
        val state = _telemetry.value
        val wClient = if (state.wifiEnabled && state.wifiAvailable) wifiClient else null
        val mClient = if (state.mobileEnabled && state.mobileAvailable) mobileClient else null

        if (preferAlternateFrom != null) {
            when (preferAlternateFrom) {
                NetworkSource.WIFI -> if (mClient != null) return BoundClient(NetworkSource.MOBILE, mClient)
                NetworkSource.MOBILE -> if (wClient != null) return BoundClient(NetworkSource.WIFI, wClient)
                NetworkSource.DEFAULT -> Unit
            }
        }

        return when {
            wClient != null && mClient != null -> {
                val wifiSpeed = state.wifiSpeedBytesPerSec
                val mobileSpeed = state.mobileSpeedBytesPerSec
                val totalSpeed = wifiSpeed + mobileSpeed
                val wifiShare = if (totalSpeed > 512 * 1024L) {
                    (wifiSpeed.toFloat() / totalSpeed.toFloat()).coerceIn(0.25f, 0.80f)
                } else {
                    val linkTotal = (state.wifiLinkDownMbps + state.mobileLinkDownMbps).coerceAtLeast(1)
                    if (state.wifiLinkDownMbps > 0 && state.mobileLinkDownMbps > 0) {
                        (state.wifiLinkDownMbps.toFloat() / linkTotal).coerceIn(0.30f, 0.75f)
                    } else {
                        0.60f
                    }
                }
                val slot = (segmentIndex % 10) / 10f
                if (slot < wifiShare) {
                    BoundClient(NetworkSource.WIFI, wClient)
                } else {
                    BoundClient(NetworkSource.MOBILE, mClient)
                }
            }
            wClient != null -> BoundClient(NetworkSource.WIFI, wClient)
            mClient != null -> BoundClient(NetworkSource.MOBILE, mClient)
            else -> BoundClient(NetworkSource.DEFAULT, defaultClient)
        }
    }

    fun hasEnabledBoundNetwork(): Boolean {
        val state = _telemetry.value
        return (state.wifiEnabled && wifiClient != null) ||
            (state.mobileEnabled && mobileClient != null) ||
            state.defaultAvailable
    }

    fun getProbeClient(): BoundClient {
        val state = _telemetry.value
        val wClient = if (state.wifiEnabled && state.wifiAvailable) wifiClient else null
        val mClient = if (state.mobileEnabled && state.mobileAvailable) mobileClient else null
        return when {
            wClient != null -> BoundClient(NetworkSource.WIFI, wClient)
            mClient != null -> BoundClient(NetworkSource.MOBILE, mClient)
            else -> BoundClient(NetworkSource.DEFAULT, defaultClient)
        }
    }

    private fun registerDefaultCallback() {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = connectivityManager.getNetworkCapabilities(network)
                val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                val isCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
                _telemetry.update {
                    it.copy(
                        defaultAvailable = true,
                        wifiAvailable = it.wifiAvailable || isWifi,
                        mobileAvailable = it.mobileAvailable || isCellular
                    )
                }
            }

            override fun onLost(network: Network) {
                val active = connectivityManager.activeNetwork
                _telemetry.update { it.copy(defaultAvailable = active != null) }
            }
        }
        defaultCallback = callback
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(callback)
            val currentCaps = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
            if (currentCaps != null) {
                _telemetry.update {
                    it.copy(
                        defaultAvailable = true,
                        wifiAvailable = it.wifiAvailable || currentCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
                        mobileAvailable = it.mobileAvailable || currentCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
                        wifiLinkDownMbps = if (currentCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                            currentCaps.linkDownstreamBandwidthKbps / 1000
                        } else it.wifiLinkDownMbps,
                        mobileLinkDownMbps = if (currentCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                            currentCaps.linkDownstreamBandwidthKbps / 1000
                        } else it.mobileLinkDownMbps
                    )
                }
            }
        }
    }

    private fun registerWifiRequest() {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                wifiNetwork = network
                wifiClient = buildNetworkBoundClient(network, "wifi")
                _telemetry.update { it.copy(wifiAvailable = true) }
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val downMbps = (caps.linkDownstreamBandwidthKbps / 1000).coerceAtLeast(0)
                _telemetry.update { it.copy(wifiAvailable = true, wifiLinkDownMbps = downMbps) }
            }

            override fun onLost(network: Network) {
                if (wifiNetwork == network) {
                    wifiNetwork = null
                    wifiClient = null
                    _telemetry.update {
                        it.copy(
                            wifiAvailable = false,
                            wifiLinkDownMbps = 0,
                            wifiSpeedBytesPerSec = 0L
                        )
                    }
                }
            }
        }
        wifiCallback = callback
        runCatching { connectivityManager.requestNetwork(request, callback) }
    }

    private fun registerMobileRequest() {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                mobileNetwork = network
                mobileClient = buildNetworkBoundClient(network, "mobile")
                _telemetry.update { it.copy(mobileAvailable = true) }
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val downMbps = (caps.linkDownstreamBandwidthKbps / 1000).coerceAtLeast(0)
                _telemetry.update { it.copy(mobileAvailable = true, mobileLinkDownMbps = downMbps) }
            }

            override fun onLost(network: Network) {
                if (mobileNetwork == network) {
                    mobileNetwork = null
                    mobileClient = null
                    _telemetry.update {
                        it.copy(
                            mobileAvailable = false,
                            mobileLinkDownMbps = 0,
                            mobileSpeedBytesPerSec = 0L
                        )
                    }
                }
            }
        }
        mobileCallback = callback
        runCatching { connectivityManager.requestNetwork(request, callback) }
    }

    private fun buildNetworkBoundClient(network: Network, label: String): OkHttpClient {
        val boundDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                return try {
                    network.getAllByName(hostname).toList()
                } catch (_: Exception) {
                    Dns.SYSTEM.lookup(hostname)
                }
            }
        }
        return buildBaseClient(label)
            .socketFactory(network.socketFactory)
            .dns(boundDns)
            .build()
    }

    private fun buildBaseClient(label: String): OkHttpClient.Builder {
        val threadIdx = AtomicInteger(1)
        val executor = ThreadPoolExecutor(
            0,
            MAX_REQUESTS,
            60L,
            TimeUnit.SECONDS,
            SynchronousQueue(),
            ThreadFactory { runnable ->
                Thread(runnable, "QuantumHttp-$label-${threadIdx.getAndIncrement()}").apply {
                    isDaemon = true
                }
            }
        )
        // Bypasses OkHttp's default 5-requests-per-host cap so parallel CDN/R2 streams never throttle
        val dispatcher = Dispatcher(executor).apply {
            maxRequests = MAX_REQUESTS
            maxRequestsPerHost = MAX_REQUESTS_PER_HOST
        }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(sharedConnectionPool)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
    }

    private fun startSpeedSampler() {
        lastSampleTimeNs = System.nanoTime()
        samplerJob = scope.launch {
            while (isActive) {
                delay(SAMPLE_INTERVAL_MS)
                val nowNs = System.nanoTime()
                val elapsedSec = ((nowNs - lastSampleTimeNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                lastSampleTimeNs = nowNs

                val rawWifi = wifiWindowBytes.getAndSet(0L) / elapsedSec
                val rawMobile = mobileWindowBytes.getAndSet(0L) / elapsedSec
                val rawDefault = defaultWindowBytes.getAndSet(0L) / elapsedSec

                // Fast-rise EMA sums all concurrent downloads accurately with minimal lag
                smoothedWifiBps = blendSpeed(smoothedWifiBps, rawWifi)
                smoothedMobileBps = blendSpeed(smoothedMobileBps, rawMobile)
                smoothedDefaultBps = blendSpeed(smoothedDefaultBps, rawDefault)

                val state = _telemetry.value
                val attributeDefaultToWifi = state.wifiAvailable && state.wifiEnabled
                val attributeDefaultToMobile = !attributeDefaultToWifi && state.mobileAvailable && state.mobileEnabled

                val wifiDisplay = (smoothedWifiBps + if (attributeDefaultToWifi) smoothedDefaultBps else 0.0).toLong()
                val mobileDisplay = (smoothedMobileBps + if (attributeDefaultToMobile) smoothedDefaultBps else 0.0).toLong()
                val totalDisplay = (smoothedWifiBps + smoothedMobileBps + smoothedDefaultBps).toLong()
                val rawTotal = (rawWifi + rawMobile + rawDefault).toLong()

                val wifiSafe = wifiDisplay.coerceAtLeast(0L)
                val mobileSafe = mobileDisplay.coerceAtLeast(0L)
                val totalSafe = totalDisplay.coerceAtLeast(0L)

                _telemetry.update { current ->
                    current.copy(
                        wifiSpeedBytesPerSec = wifiSafe,
                        mobileSpeedBytesPerSec = mobileSafe,
                        totalSpeedBytesPerSec = totalSafe,
                        peakSpeedBytesPerSec = maxOf(current.peakSpeedBytesPerSec, totalSafe, rawTotal),
                        wifiSessionBytes = wifiTotalSessionBytes.get(),
                        mobileSessionBytes = mobileTotalSessionBytes.get()
                    )
                }

                // Append one sample per second into the 60-second sparkline ring buffer
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastHistoryPushMs >= 1_000L) {
                    lastHistoryPushMs = nowMs
                    if (wifiRing.size >= HISTORY_SECONDS) wifiRing.removeFirst()
                    if (mobileRing.size >= HISTORY_SECONDS) mobileRing.removeFirst()
                    wifiRing.addLast(wifiSafe)
                    mobileRing.addLast(mobileSafe)
                    _speedHistory.value = SpeedHistory(
                        wifiSamplesBps = wifiRing.toList(),
                        mobileSamplesBps = mobileRing.toList()
                    )
                }
            }
        }
    }

    private fun blendSpeed(prev: Double, current: Double): Double {
        if (current < 1024.0 && prev < 4096.0) return 0.0
        val alpha = if (current > prev) 0.65 else 0.38
        return prev * (1.0 - alpha) + current * alpha
    }

    private fun unregisterSafely(callback: ConnectivityManager.NetworkCallback?) {
        if (callback == null) return
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
    }

    companion object {
        const val MAX_REQUESTS = 128
        const val MAX_REQUESTS_PER_HOST = 64
        const val MAX_IDLE_CONNECTIONS = 64
        const val KEEP_ALIVE_MINUTES = 5L
        const val SAMPLE_INTERVAL_MS = 280L
        const val HISTORY_SECONDS = 60
    }
}
