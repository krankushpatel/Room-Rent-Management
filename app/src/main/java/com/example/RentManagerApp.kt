package com.example

import android.app.Application
import com.example.auth.AuthManager
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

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
    }
}

