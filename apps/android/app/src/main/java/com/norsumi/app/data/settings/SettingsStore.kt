package com.norsumi.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.norsumi.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking

enum class ThemeMode { System, Light, Dark }

data class AppSettings(
    val serverUrl: String = BuildConfig.DEFAULT_SERVER_URL,
    val autoCapture: Boolean = false,
    /** The person agreed to what the current disclosure says (see [CONSENT_VERSION]). Nothing is captured without it. */
    val captureConsented: Boolean = false,
    val wifiOnly: Boolean = false,
    val theme: ThemeMode = ThemeMode.System,
    val demoMode: Boolean = false,
    val permissionsOnboarded: Boolean = false,
    /** Highest MediaStore `_ID` already considered by auto-capture. */
    val watermarkId: Long = 0,
    /** Screenshots already kept in a cleanup, so the next one skips them (see [com.norsumi.app.cleanup.CleanupCard.keys]). */
    val cleanupKept: Set<String> = emptySet(),
    /** When the last cleanup was finished (epoch millis), 0 if never. */
    val lastCleanupAt: Long = 0,
)

val Context.norsumiDataStore: DataStore<Preferences> by preferencesDataStore(name = "norsumi")

/** Non-secret preferences. Secrets (the refresh token) live in [com.norsumi.app.data.auth.TokenStore]. */
class SettingsStore(context: Context, scope: CoroutineScope) {
    private val dataStore = context.applicationContext.norsumiDataStore

    val settings: StateFlow<AppSettings> = dataStore.data
        .map { it.toSettings() }
        // Blocking first read: everything downstream (base URL, demo mode) needs real values at startup.
        .stateIn(scope, SharingStarted.Eagerly, runBlocking { dataStore.data.first().toSettings() })

    val current: AppSettings get() = settings.value

    /** The yes to capture was for sending to the old server, so a new one asks again. */
    suspend fun setServerUrl(url: String) = dataStore.edit {
        val new = normalizeServerUrl(url)
        if (new != (it[SERVER_URL] ?: BuildConfig.DEFAULT_SERVER_URL)) it.remove(CAPTURE_CONSENT)
        it[SERVER_URL] = new
    }
    suspend fun setAutoCapture(enabled: Boolean) = dataStore.edit { it[AUTO_CAPTURE] = enabled }

    /** Only allows it: turning capture on is the next step, and starts from that moment. */
    suspend fun agreeToCapture() = dataStore.edit {
        it[CAPTURE_CONSENT] = CONSENT_VERSION
        it.remove(AUTO_CAPTURE)
        it.remove(WATERMARK_ID)
    }

    /** Capture off and never agreed to, for whoever signs in next. Returns when [current] shows it. */
    suspend fun resetCapture() {
        dataStore.edit {
            it.remove(AUTO_CAPTURE)
            it.remove(CAPTURE_CONSENT)
            it.remove(WATERMARK_ID)
            it.remove(PERMISSIONS_ONBOARDED)
        }
        settings.first { !it.autoCapture && !it.captureConsented && !it.permissionsOnboarded }
    }

    suspend fun setWifiOnly(enabled: Boolean) = dataStore.edit { it[WIFI_ONLY] = enabled }
    suspend fun setTheme(mode: ThemeMode) = dataStore.edit { it[THEME] = mode.name }
    suspend fun setDemoMode(enabled: Boolean) = dataStore.edit { it[DEMO_MODE] = enabled }
    suspend fun setPermissionsOnboarded(done: Boolean) = dataStore.edit { it[PERMISSIONS_ONBOARDED] = done }
    suspend fun setWatermark(id: Long) = dataStore.edit { it[WATERMARK_ID] = id }

    suspend fun addCleanupKept(keys: Set<String>) = dataStore.edit { it[CLEANUP_KEPT] = it[CLEANUP_KEPT].orEmpty() + keys }
    suspend fun removeCleanupKept(keys: Set<String>) = dataStore.edit { it[CLEANUP_KEPT] = it[CLEANUP_KEPT].orEmpty() - keys }
    suspend fun clearCleanupKept() = dataStore.edit { it.remove(CLEANUP_KEPT) }
    suspend fun setLastCleanupAt(millis: Long) = dataStore.edit { it[LAST_CLEANUP_AT] = millis }

    /** Raw access for the token store, which shares the same file. */
    internal val store: DataStore<Preferences> get() = dataStore

    private fun Preferences.toSettings() = AppSettings(
        serverUrl = this[SERVER_URL] ?: BuildConfig.DEFAULT_SERVER_URL,
        autoCapture = this[AUTO_CAPTURE] ?: false,
        captureConsented = this[CAPTURE_CONSENT] == CONSENT_VERSION,
        wifiOnly = this[WIFI_ONLY] ?: false,
        theme = this[THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.System,
        demoMode = BuildConfig.DEBUG && (this[DEMO_MODE] ?: false),
        permissionsOnboarded = this[PERMISSIONS_ONBOARDED] ?: false,
        watermarkId = this[WATERMARK_ID] ?: 0,
        cleanupKept = this[CLEANUP_KEPT].orEmpty(),
        lastCleanupAt = this[LAST_CLEANUP_AT] ?: 0,
    )

    companion object {
        /** Raise it when ConsentScreen starts saying something different, so everybody is asked again. */
        const val CONSENT_VERSION = 1

        private val SERVER_URL = stringPreferencesKey("server_url")
        private val AUTO_CAPTURE = booleanPreferencesKey("auto_capture")
        private val CAPTURE_CONSENT = intPreferencesKey("capture_consent")
        private val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        private val THEME = stringPreferencesKey("theme")
        private val DEMO_MODE = booleanPreferencesKey("demo_mode")
        private val PERMISSIONS_ONBOARDED = booleanPreferencesKey("permissions_onboarded")
        private val WATERMARK_ID = longPreferencesKey("watermark_id")
        private val CLEANUP_KEPT = stringSetPreferencesKey("cleanup_kept")
        private val LAST_CLEANUP_AT = longPreferencesKey("last_cleanup_at")

        /** Trims, adds https:// when no scheme is given and drops trailing slashes. */
        fun normalizeServerUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return BuildConfig.DEFAULT_SERVER_URL
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
        }
    }
}
