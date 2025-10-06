package com.nouzen.siaprak.utils

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner

class AppLifecycleTracker : Application.ActivityLifecycleCallbacks, DefaultLifecycleObserver {

    companion object {
        private const val TAG = "AppLifecycleTracker"
        private var instance: AppLifecycleTracker? = null
        private var isAppInForegroundStatic = false
        private var currentActivityNameStatic = ""

        fun getInstance(): AppLifecycleTracker {
            if (instance == null) {
                instance = AppLifecycleTracker()
            }
            return instance!!
        }

        // ✅ PERBAIKAN: Tambahkan method static untuk akses dari luar
        fun isAppInForegroundStatic(): Boolean = isAppInForegroundStatic
        fun getCurrentActivityNameStatic(): String = currentActivityNameStatic
    }

    private lateinit var context: Context

    fun initialize(application: Application) {
        this.context = application.applicationContext
        application.registerActivityLifecycleCallbacks(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        Log.d(TAG, "AppLifecycleTracker initialized")
    }

    // ✅ PERBAIKAN: Tambahkan method instance untuk akses dari object
    fun isAppInForeground(): Boolean {
        val sharedPref = context.getSharedPreferences("AppState", Context.MODE_PRIVATE)
        return sharedPref.getBoolean("isAppInForeground", false)
    }

    fun getCurrentActivityName(): String {
        return currentActivityNameStatic
    }

    // ProcessLifecycleOwner callbacks
    override fun onStart(owner: LifecycleOwner) {
        super.onStart(owner)
        isAppInForegroundStatic = true
        updateAppState(true)
        Log.d(TAG, "App moved to foreground")
    }

    override fun onStop(owner: LifecycleOwner) {
        super.onStop(owner)
        isAppInForegroundStatic = false
        updateAppState(false)
        Log.d(TAG, "App moved to background")
    }

    // Activity lifecycle callbacks
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        Log.d(TAG, "Activity created: ${activity.localClassName}")
    }

    override fun onActivityStarted(activity: Activity) {
        Log.d(TAG, "Activity started: ${activity.localClassName}")
    }

    override fun onActivityResumed(activity: Activity) {
        currentActivityNameStatic = activity.localClassName
        updateCurrentActivity(activity.localClassName)
        Log.d(TAG, "Activity resumed: ${activity.localClassName}")
    }

    override fun onActivityPaused(activity: Activity) {
        Log.d(TAG, "Activity paused: ${activity.localClassName}")
    }

    override fun onActivityStopped(activity: Activity) {
        Log.d(TAG, "Activity stopped: ${activity.localClassName}")
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {
        Log.d(TAG, "Activity save instance state: ${activity.localClassName}")
    }

    override fun onActivityDestroyed(activity: Activity) {
        Log.d(TAG, "Activity destroyed: ${activity.localClassName}")
        if (currentActivityNameStatic == activity.localClassName) {
            currentActivityNameStatic = ""
            updateCurrentActivity("")
        }
    }

    private fun updateAppState(isInForeground: Boolean) {
        if (!::context.isInitialized) return

        val sharedPref = context.getSharedPreferences("AppState", Context.MODE_PRIVATE)
        sharedPref.edit().putBoolean("isAppInForeground", isInForeground).apply()
    }

    private fun updateCurrentActivity(activityName: String) {
        if (!::context.isInitialized) return

        val sharedPref = context.getSharedPreferences("AppState", Context.MODE_PRIVATE)

        // Detect if GroupChatActivity is active
        if (activityName.contains("GroupChatActivity", ignoreCase = true)) {
            // Will be updated by the activity itself with specific chat ID
            Log.d(TAG, "Chat activity detected")
        } else {
            // Clear chat state if not in chat activity
            sharedPref.edit().remove("currentChatId").apply()
        }

        sharedPref.edit().putString("currentActivity", activityName).apply()
    }

    fun isInChatActivity(): Boolean {
        return currentActivityNameStatic.contains("GroupChatActivity", ignoreCase = true)
    }

    fun getCurrentChatId(): String {
        if (!::context.isInitialized) return ""

        val sharedPref = context.getSharedPreferences("AppState", Context.MODE_PRIVATE)
        return sharedPref.getString("currentChatId", "") ?: ""
    }
}