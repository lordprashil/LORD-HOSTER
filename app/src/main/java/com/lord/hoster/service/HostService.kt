package com.lord.hoster.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.lord.hoster.MainActivity
import com.lord.hoster.data.HosterPrefs
import com.lord.hoster.server.ServerState
import com.lord.hoster.server.ServerStatus
import com.lord.hoster.server.StaticHttpServer
import java.io.IOException

/**
 * Foreground service that owns the HTTP server, so hosting continues while
 * the user moves between HOSTER screens or other apps.
 */
class HostService : Service() {

    private var server: StaticHttpServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            return START_NOT_STICKY
        }

        // Must call startForeground promptly after a startForegroundService request.
        try {
            startInForeground("Starting server…")
        } catch (_: RuntimeException) {
            // Android 12+ can refuse a foreground start from the background, and a missing
            // foreground-service permission also throws. Report it instead of crashing.
            ServerState.update(
                ServerStatus.Failed("Android blocked the background service. Open HOSTER and tap START SERVER.")
            )
            stopSelf()
            return START_NOT_STICKY
        }

        val prefs = HosterPrefs(this)
        val port = intent?.getIntExtra(EXTRA_PORT, prefs.port) ?: prefs.port

        server?.stop()
        server = null
        launchServer(port)
        return START_NOT_STICKY
    }

    private fun launchServer(port: Int) {
        if (port !in HosterPrefs.MIN_PORT..HosterPrefs.MAX_PORT) {
            fail("Invalid port $port. Use 1025–65535.")
            return
        }
        val treeUri = HosterPrefs(this).rootUri?.let(Uri::parse)
        if (treeUri == null) {
            fail("No website folder selected.")
            return
        }
        try {
            val started = StaticHttpServer(applicationContext, treeUri, port)
            started.start()
            server = started
            ServerState.update(ServerStatus.Running(port))
            startInForeground("Serving on http://localhost:$port/")
        } catch (e: IOException) {
            fail("Port $port is unavailable: ${e.message}")
        }
    }

    private fun fail(message: String) {
        ServerState.update(ServerStatus.Failed(message))
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun shutdown() {
        server?.stop()
        server = null
        ServerState.update(ServerStatus.Stopped)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        server?.stop()
        server = null
        ServerState.update(ServerStatus.Stopped)
        super.onDestroy()
    }

    private fun startInForeground(text: String) {
        ensureChannel()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(text), type)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Website hosting", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(text: String): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val openApp = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, HostService::class.java).setAction(ACTION_STOP), flags
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("HOSTER")
            .setContentText(text)
            .setContentIntent(openApp)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        const val ACTION_START = "com.lord.hoster.action.START"
        const val ACTION_STOP = "com.lord.hoster.action.STOP"
        private const val EXTRA_PORT = "port"
        private const val CHANNEL_ID = "hoster_server"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context, port: Int) {
            val intent = Intent(context, HostService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_PORT, port)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, HostService::class.java).setAction(ACTION_STOP))
        }
    }
}
