package com.example.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.QuantumApp
import com.example.data.QuantumPreferences
import com.example.engine.SegmentedDownloadEngine
import com.example.network.NetworkInterfaceManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker that automatically starts queued downloads inside the user's
 * configured night schedule window while respecting Wi-Fi Only and Low Battery (< 15%) guards.
 */
class QuantumScheduleWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? QuantumApp ?: return Result.success()
        val settings = app.preferences.settings.value
        if (!settings.schedulerEnabled) {
            return Result.success()
        }

        val now = Calendar.getInstance()
        val inWindow = DownloadScheduler.isInsideWindow(
            nowHour = now.get(Calendar.HOUR_OF_DAY),
            nowMinute = now.get(Calendar.MINUTE),
            startHour = settings.scheduleStartHour,
            startMinute = settings.scheduleStartMinute,
            endHour = settings.scheduleEndHour,
            endMinute = settings.scheduleEndMinute
        )

        if (!inWindow) {
            app.downloadScheduler.scheduleNextWindow()
            return Result.success()
        }

        if (settings.wifiOnlyScheduled && !app.networkManager.telemetry.value.wifiAvailable) {
            app.downloadScheduler.setStatusMessage("Scheduled run deferred — waiting for Wi-Fi")
            app.downloadScheduler.scheduleNextCheckMinutes(15)
            return Result.success()
        }

        val (isLowBattery, batteryPct) = DownloadScheduler.isBatteryLowAndNotCharging(app)
        if (settings.lowBatteryGuardEnabled && isLowBattery) {
            app.downloadEngine.pauseAll()
            app.downloadScheduler.setStatusMessage("Paused — Battery at $batteryPct% (below 15% guard)")
            app.downloadScheduler.scheduleNextCheckMinutes(15)
            return Result.success()
        }

        app.downloadEngine.resumeQueuedForScheduler()
        app.downloadScheduler.setStatusMessage(
            "Night schedule active (${DownloadScheduler.formatTime12h(settings.scheduleStartHour, settings.scheduleStartMinute)} – " +
                "${DownloadScheduler.formatTime12h(settings.scheduleEndHour, settings.scheduleEndMinute)})"
        )
        // Re-schedule for tomorrow's window
        app.downloadScheduler.scheduleNextCheckMinutes(60 * 24)
        return Result.success()
    }
}

class DownloadScheduler(
    context: Context,
    private val preferences: QuantumPreferences,
    private val networkManager: NetworkInterfaceManager,
    private val downloadEngine: SegmentedDownloadEngine
) {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _guardEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val guardEvents: SharedFlow<String> = _guardEvents.asSharedFlow()

    @Volatile
    private var batteryReceiverRegistered = false

    @Volatile
    private var lastLowBatteryPauseAtMs = 0L

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            evaluateBatteryGuard(intent)
        }
    }

    fun startBatteryGuard() {
        if (batteryReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = runCatching { appContext.registerReceiver(batteryReceiver, filter) }.getOrNull()
        batteryReceiverRegistered = true
        if (sticky != null) {
            evaluateBatteryGuard(sticky)
        }
    }

    fun stopBatteryGuard() {
        if (!batteryReceiverRegistered) return
        runCatching { appContext.unregisterReceiver(batteryReceiver) }
        batteryReceiverRegistered = false
    }

    fun setStatusMessage(message: String?) {
        _statusMessage.value = message
    }

    fun syncSchedule() {
        val settings = preferences.settings.value
        if (!settings.schedulerEnabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            if (_statusMessage.value?.startsWith("Scheduled") == true ||
                _statusMessage.value?.startsWith("Night schedule") == true
            ) {
                _statusMessage.value = null
            }
            return
        }
        scheduleNextWindow()
    }

    fun scheduleNextWindow() {
        val settings = preferences.settings.value
        if (!settings.schedulerEnabled) return

        val now = Calendar.getInstance()
        val inWindow = isInsideWindow(
            nowHour = now.get(Calendar.HOUR_OF_DAY),
            nowMinute = now.get(Calendar.MINUTE),
            startHour = settings.scheduleStartHour,
            startMinute = settings.scheduleStartMinute,
            endHour = settings.scheduleEndHour,
            endMinute = settings.scheduleEndMinute
        )

        val delayMinutes = if (inWindow) {
            1L
        } else {
            computeDelayMinutesUntil(
                startHour = settings.scheduleStartHour,
                startMinute = settings.scheduleStartMinute
            )
        }

        enqueueWork(delayMinutes, settings.wifiOnlyScheduled, settings.lowBatteryGuardEnabled)
        _statusMessage.value = if (inWindow) {
            "Inside schedule window — checking queued downloads"
        } else {
            "Scheduled for ${formatTime12h(settings.scheduleStartHour, settings.scheduleStartMinute)}" +
                if (settings.wifiOnlyScheduled) " (Wi-Fi only)" else ""
        }
    }

    fun scheduleNextCheckMinutes(minutes: Long) {
        val settings = preferences.settings.value
        if (!settings.schedulerEnabled) return
        enqueueWork(minutes.coerceAtLeast(15L), settings.wifiOnlyScheduled, settings.lowBatteryGuardEnabled)
    }

    private fun enqueueWork(delayMinutes: Long, wifiOnly: Boolean, batteryNotLow: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(batteryNotLow)
            .build()

        val request = OneTimeWorkRequestBuilder<QuantumScheduleWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun evaluateBatteryGuard(intent: Intent) {
        val settings = preferences.settings.value
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        if (level < 0 || scale <= 0) return
        val pct = ((level * 100f) / scale.toFloat()).toInt()

        if (settings.lowBatteryGuardEnabled && !isCharging && pct < LOW_BATTERY_THRESHOLD_PCT) {
            val activeCount = downloadEngine.activeDownloadCount.value
            val nowMs = System.currentTimeMillis()
            if (activeCount > 0 && nowMs - lastLowBatteryPauseAtMs > 15_000L) {
                lastLowBatteryPauseAtMs = nowMs
                downloadEngine.pauseAll()
                val msg = "Paused — Battery at $pct% (below $LOW_BATTERY_THRESHOLD_PCT% while not charging)"
                _statusMessage.value = msg
                _guardEvents.tryEmit(msg)
            } else if (_statusMessage.value == null) {
                _statusMessage.value = "Low battery guard armed ($pct% • not charging)"
            }
        } else if (_statusMessage.value?.startsWith("Paused — Battery") == true ||
            _statusMessage.value?.startsWith("Low battery guard armed") == true
        ) {
            _statusMessage.value = null
        }

        // Also respect Wi-Fi only mode on active scheduler window if Wi-Fi drops
        if (settings.schedulerEnabled && settings.wifiOnlyScheduled &&
            !networkManager.telemetry.value.wifiAvailable &&
            downloadEngine.activeDownloadCount.value > 0
        ) {
            val now = Calendar.getInstance()
            val inWindow = isInsideWindow(
                now.get(Calendar.HOUR_OF_DAY),
                now.get(Calendar.MINUTE),
                settings.scheduleStartHour,
                settings.scheduleStartMinute,
                settings.scheduleEndHour,
                settings.scheduleEndMinute
            )
            if (inWindow && _statusMessage.value == null) {
                _statusMessage.value = "Waiting for Wi-Fi (Wi-Fi Only schedule active)"
            }
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "quantum_night_scheduler"
        const val LOW_BATTERY_THRESHOLD_PCT = 15

        fun isInsideWindow(
            nowHour: Int,
            nowMinute: Int,
            startHour: Int,
            startMinute: Int,
            endHour: Int,
            endMinute: Int
        ): Boolean {
            val now = nowHour * 60 + nowMinute
            val start = startHour * 60 + startMinute
            val end = endHour * 60 + endMinute
            return if (start <= end) {
                now in start until end
            } else {
                // Overnight window (e.g., 22:00 -> 06:00)
                now >= start || now < end
            }
        }

        fun computeDelayMinutesUntil(startHour: Int, startMinute: Int): Long {
            val now = Calendar.getInstance()
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, startHour)
                set(Calendar.MINUTE, startMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (!after(now)) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            return ((target.timeInMillis - now.timeInMillis) / 60_000L).coerceAtLeast(1L)
        }

        fun formatTime12h(hour24: Int, minute: Int): String {
            val suffix = if (hour24 < 12) "AM" else "PM"
            val hour12 = when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
            return String.format(Locale.US, "%02d:%02d %s", hour12, minute, suffix)
        }

        fun isBatteryLowAndNotCharging(context: Context): Pair<Boolean, Int> {
            val intent = runCatching {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull() ?: return Pair(false, 100)

            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

            if (level < 0 || scale <= 0) return Pair(false, 100)
            val pct = ((level * 100f) / scale.toFloat()).toInt()
            return Pair(!isCharging && pct < LOW_BATTERY_THRESHOLD_PCT, pct)
        }
    }
}
