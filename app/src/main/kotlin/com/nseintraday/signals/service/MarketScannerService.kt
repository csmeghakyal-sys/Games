package com.nseintraday.signals.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.nseintraday.signals.MainActivity
import com.nseintraday.signals.R
import com.nseintraday.signals.scanner.MarketScanner
import com.nseintraday.signals.scanner.ScanCache
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import javax.inject.Inject

@AndroidEntryPoint
class MarketScannerService : Service() {

    @Inject lateinit var scanner: MarketScanner

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scanJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Scanning market..."))
        scanJob?.cancel()
        scanJob = scope.launch {
            while (isActive) {
                try {
                    val result = scanner.scan()
                    ScanCache.update(result)
                    updateNotification("Last scan: ${result.orbSignals.size + result.vwapSignals.size} signals")
                } catch (e: Exception) {
                    updateNotification("Scan error — retrying")
                }
                delay(60_000)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scanJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "Market Scanner", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val intent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.scanner_notification_title))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(intent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        const val CHANNEL_ID = "market_scanner"
        const val NOTIFICATION_ID = 1001
    }
}
