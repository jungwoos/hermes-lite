package com.ssunday.hermeslite

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log

/** The two notifications the app posts: "working" while a turn runs, and "done" when it ends unseen. */
object Notifier {
    private const val TURN = "turn"
    private const val DONE = "done"
    private const val DONE_ID = 2
    internal var serviceUp = false
        private set

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(TURN, ctx.getString(R.string.channel_turn), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(DONE, ctx.getString(R.string.channel_done), NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun open(ctx: Context) = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)

    internal fun working(ctx: Context): Notification = Notification.Builder(ctx, TURN)
        .setSmallIcon(R.drawable.ic_stat).setContentTitle(ctx.getString(R.string.working)).setOngoing(true).setContentIntent(open(ctx)).build()

    /**
     * Keeps the process, and so the socket, alive while a turn runs, so its ending can be announced.
     * shortcut: this covers a turn only while the app's task exists; a reply that ends after the app
     * is swiped away or killed is not announced. Upgrade with server push (the hermex-push relay).
     */
    fun turn(ctx: Context, running: Boolean) {
        if (!running && !serviceUp) return
        try {
            val intent = Intent(ctx, TurnService::class.java).setAction(if (running) "start" else "stop")
            if (running) ctx.startForegroundService(intent) else ctx.startService(intent)
            serviceUp = running
        } catch (e: Exception) {
            // The system refuses a start from the background; the turn still runs, just unprotected.
            Log.w("HermesLite", "turn service", e)
            serviceUp = false
        }
    }

    /** The system's foreground-service time limit hit: the service is stopping itself, so forget it is up. */
    internal fun serviceTimedOut() { serviceUp = false }

    fun done(ctx: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ctx.getSystemService(NotificationManager::class.java).notify(DONE_ID, Notification.Builder(ctx, DONE)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(open(ctx)).build())
    }

    fun clear(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).cancel(DONE_ID)
}

class TurnService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always enter the foreground first: the system requires it of every startForegroundService.
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, Notifier.working(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(1, Notifier.working(this))
        } catch (e: Exception) {
            Log.w("HermesLite", "foreground refused", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action != "start") {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    // dataSync services get a time limit (Android 15+); not stopping on it crashes the app. The turn itself goes on.
    override fun onTimeout(startId: Int) = giveUp()

    override fun onTimeout(startId: Int, fgsType: Int) = giveUp()

    private fun giveUp() {
        Notifier.serviceTimedOut()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}
