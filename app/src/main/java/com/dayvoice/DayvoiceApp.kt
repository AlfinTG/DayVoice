package com.dayvoice

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.dayvoice.data.reminder.NotificationHelper
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class DayvoiceApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            NotificationHelper.CHANNEL_ID,
            "Daily reminder",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "A quiet daily reminder to write your diary."
            setShowBadge(false)
        }
        manager?.createNotificationChannel(channel)
    }
}
