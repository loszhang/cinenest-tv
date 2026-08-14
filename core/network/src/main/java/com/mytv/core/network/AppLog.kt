package com.mytv.core.network

import android.util.Log

object AppLog {
    fun e(tag: String, message: String, error: Throwable? = null) {
        if (BuildConfig.DEBUG && error != null) {
            Log.e(tag, message, error)
        } else {
            val suffix = error?.let { " (${it.javaClass.simpleName})" }.orEmpty()
            Log.e(tag, message + suffix)
        }
    }

    fun i(tag: String, message: String) {
        if (BuildConfig.DEBUG) {
            Log.i(tag, message)
        }
    }
}
