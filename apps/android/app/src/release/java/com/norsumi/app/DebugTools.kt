package com.norsumi.app

import okhttp3.Interceptor

object DebugTools {
    const val demoLabel = "" // Release builds have no demo mode.

    fun networkInterceptors(): List<Interceptor> = emptyList()
}
