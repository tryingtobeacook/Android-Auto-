package com.example.carbrowser

import android.os.Handler
import android.os.Looper

/** In-process link: the phone-screen browser sends a URL to the car-screen browser. */
object NavBus {
    @Volatile
    var carListener: ((String) -> Unit)? = null

    fun sendToCar(url: String): Boolean {
        val l = carListener ?: return false
        Handler(Looper.getMainLooper()).post { l(url) }
        return true
    }
}
