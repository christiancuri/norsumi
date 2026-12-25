package com.norsumi.app

import okhttp3.Interceptor
import okhttp3.logging.HttpLoggingInterceptor

/** Debug builds log request lines and headers (never bodies: they carry passwords and tokens). */
object DebugTools {
    /** Under the library title in demo mode. The store pictures (store/build.sh) show what people see there. */
    val demoLabel = if (System.getProperty("store.out") != null) "Auto-capture is on" else "Demo mode · sample content"

    fun networkInterceptors(): List<Interceptor> = listOf(
        HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("Authorization")
        },
    )
}
