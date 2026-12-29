package com.happypuppy.taximeter.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.happypuppy.taximeter.MainActivity
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Location foreground service that keeps the active trip running with the screen off or the app
 * backgrounded, and displays an ongoing notification with the live fare estimate and a Stop
 * action.
 *
 * Uses [START_NOT_STICKY]: on process death, [TripSessionManager] restores the persisted
 * [com.happypuppy.taximeter.data.database.entities.ActiveTripSnapshot] when the user reopens the
 * app so a location FGS is never restarted from the background on Android 14+.
 */
@AndroidEntryPoint
class TripTrackingService : Service() {

    @Inject
    lateinit var tripSessionManager: TripSessionManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private var lastNotificationSignature: String? = null
    private var isStopping: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                isStopping = true
                stateObserverJob?.cancel()
                stateObserverJob = null
                tripSessionManager.stopTrip()
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            else -> {
                isStopping = false
                ensureNotificationChannel()
                val initialState = tripSessionManager.uiState.value
                val initialNotification = buildNotification(initialState)
                val promoted = startLocationForeground(initialNotification)
                if (!promoted) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                lastNotificationSignature = notificationSignature(initialState)
                observeSessionState()
                return START_NOT_STICKY
            }
        }
    }

    private fun startLocationForeground(notification: Notification): Boolean {
        return try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot promote TripTrackingService without location permission", e)
            false
        } catch (e: IllegalStateException) {
            // Covers ForegroundServiceStartNotAllowedException on Android 12+.
            Log.w(TAG, "Foreground service start not allowed in current state", e)
            false
        }
    }

    private fun observeSessionState() {
        if (stateObserverJob?.isActive == true) return
        val notificationManager = getSystemService(NotificationManager::class.java)
        stateObserverJob = serviceScope.launch {
            tripSessionManager.uiState.collect { state ->
                if (isStopping || !state.isRunning) {
                    stopForegroundAndSelf()
                    return@collect
                }
                val signature = notificationSignature(state)
                if (signature != lastNotificationSignature) {
                    lastNotificationSignature = signature
                    notificationManager?.notify(NOTIFICATION_ID, buildNotification(state))
                }
            }
        }
    }

    private fun stopForegroundAndSelf() {
        isStopping = true
        stateObserverJob?.cancel()
        stateObserverJob = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.trip_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.trip_notification_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(state: TaxiMeterUiState): Notification {
        val cityName = state.activePricing?.cityName
        val title = if (cityName.isNullOrBlank()) {
            getString(R.string.trip_notification_title)
        } else {
            getString(R.string.trip_notification_title_city, cityName)
        }

        val amount = TripNotificationFormatter.formatAmount(state.displayTotal)
        val duration = TripNotificationFormatter.formatDuration(state.duration)
        val distance = TripNotificationFormatter.formatDistance(
            distanceMeters = state.distance,
            distanceUnit = state.activePricing?.distanceUnit ?: DistanceUnit.KM
        )
        val body = getString(
            R.string.trip_notification_content_format,
            state.currency,
            amount,
            duration,
            distance
        )

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPendingIntent = PendingIntent.getService(
            this,
            REQUEST_STOP_TRIP,
            stopIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_trip_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppPendingIntent)
            .addAction(
                R.drawable.ic_stop,
                getString(R.string.trip_notification_action_stop),
                stopPendingIntent
            )
            .build()
    }

    private fun notificationSignature(state: TaxiMeterUiState): String {
        val amount = TripNotificationFormatter.formatAmount(state.displayTotal)
        val duration = TripNotificationFormatter.formatDuration(state.duration)
        val distance = TripNotificationFormatter.formatDistance(
            distanceMeters = state.distance,
            distanceUnit = state.activePricing?.distanceUnit ?: DistanceUnit.KM
        )
        return "${state.activePricing?.cityName}|${state.currency}|$amount|$duration|$distance"
    }

    override fun onDestroy() {
        isStopping = true
        stateObserverJob?.cancel()
        stateObserverJob = null
        serviceScope.cancel()
        getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "trip_tracking"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.happypuppy.taximeter.action.START_TRIP_TRACKING"
        const val ACTION_STOP = "com.happypuppy.taximeter.action.STOP_TRIP_TRACKING"

        private const val REQUEST_OPEN_APP = 100
        private const val REQUEST_STOP_TRIP = 101
        private const val TAG = "TripTrackingService"

        fun baseIntent(context: Context): Intent =
            Intent(context, TripTrackingService::class.java)

        fun startIntent(context: Context): Intent =
            baseIntent(context).setAction(ACTION_START)

        fun stopIntent(context: Context): Intent =
            baseIntent(context).setAction(ACTION_STOP)
    }
}
