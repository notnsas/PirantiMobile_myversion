package com.nouzen.siaprak

import android.app.Application
import android.content.Context
import android.util.Log
import com.nouzen.siaprak.notifikasi.ChatNotificationManager
import com.nouzen.siaprak.utils.AppLifecycleTracker

class MyApplication : Application() {

    companion object {
        private const val TAG = "MyApplication"
        lateinit var instance: MyApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        Log.d(TAG, "Application started")

        // Initialize app lifecycle tracking
        initializeLifecycleTracker()

        // Initialize notification system
        initializeNotificationSystem()

        // Request notification permission for Android 13+
        requestNotificationPermission()
    }

    private fun initializeLifecycleTracker() {
        try {
            val lifecycleTracker = AppLifecycleTracker.getInstance()
            lifecycleTracker.initialize(this)
            Log.d(TAG, "Lifecycle tracker initialized successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing lifecycle tracker", e)
        }
    }

    private fun initializeNotificationSystem() {
        try {
            val sharedPref = getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
            val userId = sharedPref.getString("userId", "")

            if (!userId.isNullOrEmpty() && userId.trim().isNotBlank()) {
                val notificationManager = ChatNotificationManager.getInstance()
                // Inisialisasi akan otomatis memulai global listening
                notificationManager.initializeForUser(this, userId.trim())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing notification system", e)
        }
    }

    private fun requestNotificationPermission() {
        // This will be handled in MainActivity or LoginActivity for runtime permission
        Log.d(TAG, "Notification permission will be requested at runtime")
    }

    fun initializeNotificationsForUser(userId: String) {
        try {
            if (userId.isBlank()) {
                Log.w(TAG, "Cannot initialize notifications: userId is empty or blank")
                return
            }

            val cleanUserId = userId.trim()
            val notificationManager = ChatNotificationManager.getInstance()
            notificationManager.initializeForUser(this, cleanUserId)
            Log.d(TAG, "Notifications initialized for user: $cleanUserId")
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing notifications for user: $userId", e)
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        Log.d(TAG, "Application terminating")
        
        // Stop background service
        try {
            val notificationManager = ChatNotificationManager.getInstance()
            notificationManager.stopBackgroundService(this)
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping background service", e)
        }
    }
}