package com.aura.aod.shared

import android.util.Log

object AuraLog {
    private const val TAG = AuraConfigContract.LOG_TAG

    @Volatile
    var verboseEnabled: Boolean = AuraConfigContract.DEFAULT_VERBOSE_LOGS

    private val onceKeys = HashSet<String>()

    fun d(message: String) {
        if (verboseEnabled) {
            Log.d(TAG, message)
        }
    }

    fun i(message: String) {
        Log.i(TAG, message)
    }

    fun w(message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Log.w(TAG, message, throwable)
        } else {
            Log.w(TAG, message)
        }
    }

    fun e(message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Log.e(TAG, message, throwable)
        } else {
            Log.e(TAG, message)
        }
    }

    /** Logs a warning only once per unique key to prevent logcat spam on missing hooks. */
    fun warnOnce(key: String, message: String) {
        val shouldLog = synchronized(onceKeys) { onceKeys.add(key) }
        if (shouldLog) {
            Log.w(TAG, message)
        }
    }

    fun clearOnceCache() {
        synchronized(onceKeys) { onceKeys.clear() }
    }
}
