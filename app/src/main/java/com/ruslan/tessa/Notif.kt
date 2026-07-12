package com.ruslan.tessa

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat

/** Канали сповіщень + постійне сповіщення служби. */
object Notif {
    const val CH_SERVICE = "tessa_service"
    const val CH_REMIND = "tessa_reminders"

    fun channels(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CH_SERVICE, "Тесса працює", NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_REMIND, "Нагадування Тесси", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    fun service(c: Context): Notification =
        NotificationCompat.Builder(c, CH_SERVICE)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Тесса на звʼязку")
            .setContentText("Кажіть «Тесса»")
            .setOngoing(true)
            .build()
}
