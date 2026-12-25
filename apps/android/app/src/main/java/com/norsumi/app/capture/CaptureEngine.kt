package com.norsumi.app.capture

import android.content.Context
import android.util.Log
import com.norsumi.app.data.auth.SessionManager
import com.norsumi.app.data.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Finds new screenshots and queues their uploads. The mutex keeps the content trigger and the hourly
 * safety net from racing on the watermark.
 */
class CaptureEngine(
    private val context: Context,
    private val settings: SettingsStore,
    private val session: SessionManager,
    private val scheduler: CaptureScheduler,
) {
    private val scanner = MediaStoreScanner(context.contentResolver)
    private val mutex = Mutex()

    private fun canRun(): Boolean {
        val s = settings.current
        return s.autoCapture && s.captureConsented && !s.demoMode && session.isSignedIn && MediaPermissions.access(context) == MediaAccess.Full
    }

    /** Returns how many uploads were queued. */
    suspend fun scan(): Int = mutex.withLock {
        session.awaitReady()
        if (!canRun()) return 0
        withContext(Dispatchers.IO) {
            val watermark = settings.current.watermarkId
            if (watermark <= 0L) {
                // Never upload the existing camera roll implicitly.
                settings.setWatermark(scanner.maxId())
                return@withContext 0
            }
            val rows = scanner.newerThan(watermark)
            val uploads = Screenshots.uploadable(rows)
            uploads.forEach { enqueue(it) }
            settings.setWatermark(Screenshots.nextWatermark(watermark, rows))
            if (uploads.isNotEmpty()) Log.i(TAG, "Queued ${uploads.size} screenshot(s)")
            uploads.size
        }
    }

    /** Turns auto-capture on starting from "now". */
    suspend fun enable() {
        withContext(Dispatchers.IO) { settings.setWatermark(scanner.maxId()) }
        settings.setAutoCapture(true)
        scheduler.arm()
    }

    suspend fun disable() {
        settings.setAutoCapture(false)
        scheduler.disarm()
    }

    /** Uploads the latest [count] screenshots regardless of the watermark (server dedups). */
    suspend fun importLatest(count: Int): Int = withContext(Dispatchers.IO) {
        session.awaitReady()
        if (!session.isSignedIn || !settings.current.captureConsented || MediaPermissions.access(context) != MediaAccess.Full) return@withContext 0
        val rows = scanner.latestScreenshots(count)
        rows.forEach { enqueue(it) }
        rows.size
    }

    private fun enqueue(row: MediaRow) {
        scheduler.enqueueUpload(
            UploadJob(
                uri = scanner.uriOf(row.id),
                kind = "screenshot",
                clientId = row.clientId,
                capturedAt = Instant.ofEpochMilli(row.capturedAtMillis).toString(),
                mime = row.mimeType,
                size = row.size,
                fileName = row.displayName ?: "screenshot-${row.id}.png",
            ),
            wifiOnly = settings.current.wifiOnly,
        )
    }

    private companion object {
        const val TAG = "norsumi.capture"
    }
}
