package com.example

import android.app.Application
import com.example.auth.AuthManager
import com.example.notifications.RentNotificationScheduler
import com.example.notifications.SystemNotificationHelper
import com.google.firebase.FirebaseApp

class RentManagerApp : Application() {
    override fun onCreate() {
        super.onCreate()

        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Initialize AuthManager with application context so user login state is immediately restored
        AuthManager.getInstance(this)

        // Create system notification channels and schedule background sync / daily due reminders
        SystemNotificationHelper.ensureNotificationChannels(this)
        RentNotificationScheduler.scheduleWorkers(this)
    }
}

