package com.aura.assistant

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class AuraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_LISTEN, "Wake-word listening", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_WAKE, "Wake word heard", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    companion object {
        const val CH_REMINDERS = "reminders"
        const val CH_LISTEN = "listen"
        const val CH_WAKE = "wake"
    }
}
