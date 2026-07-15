package com.allenleila.mindcheck.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.CountDownTimer
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.allenleila.mindcheck.R

class FloatingWindowService : Service() {

    private var timer: CountDownTimer? = null
    private var targetPackage: String? = null
    private val channelId = "mindcheck_countdown_timer"
    private val notificationId = 2

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val durationMinutes = intent?.getIntExtra("DURATION_MINUTES", 10) ?: 10
        targetPackage = intent?.getStringExtra("TARGET_PACKAGE")
        val durationMillis = durationMinutes * 60_000L

        AppInterceptorService.markOverlayClosed()
        AppInterceptorService.markSessionStarted(targetPackage)
        clearOtherMindCheckNotifications()

        timer?.cancel()
        startForeground(notificationId, createCountdownNotification(durationMillis))
        startSilentTimer(durationMinutes)

        return START_NOT_STICKY
    }

    private fun startSilentTimer(minutes: Int) {
        timer = object : CountDownTimer((minutes * 60 * 1000).toLong(), 1000) {
            override fun onTick(millisUntilFinished: Long) = Unit

            override fun onFinish() {
                val packageName = targetPackage
                AppInterceptorService.clearSession()

                if (packageName.isNullOrBlank()) {
                    stopSelf()
                    return
                }

                AppInterceptorService.markOverlayShown(packageName)
                startService(
                    Intent(this@FloatingWindowService, InterceptOverlayService::class.java).apply {
                        putExtra("INTERCEPTED_PACKAGE", packageName)
                        putExtra("TIME_EXPIRED", true)
                    }
                )
                stopSelf()
            }
        }
        timer?.start()
    }

    private fun createCountdownNotification(totalMillis: Long) =
        NotificationCompat.Builder(this, channelId)
            .setContentTitle("MindCheck 倒计时中")
            .setContentText("专注任务进行中，时间到后会重新确认使用目的")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setWhen(System.currentTimeMillis() + totalMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setShowWhen(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()

    private fun clearOtherMindCheckNotifications() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.cancel(1)
        manager.cancel(3)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            channelId,
            "MindCheck 倒计时",
            NotificationManager.IMPORTANCE_LOW
        )
        channel.setSound(null, null)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        super.onDestroy()
        timer?.cancel()
        AppInterceptorService.clearSession()
    }
}
