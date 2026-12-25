package com.norsumi.app

import android.app.Application
import androidx.work.WorkManager
import androidx.work.await
import com.norsumi.app.capture.CaptureEngine
import com.norsumi.app.capture.CaptureScheduler
import com.norsumi.app.data.api.NorsumiApi
import com.norsumi.app.data.auth.AuthState
import com.norsumi.app.data.auth.SessionManager
import com.norsumi.app.data.auth.TokenStore
import com.norsumi.app.data.model.AuthSession
import com.norsumi.app.data.model.User
import com.norsumi.app.data.repo.DemoLibraryRepository
import com.norsumi.app.data.repo.LibraryRepository
import com.norsumi.app.data.repo.LibraryStore
import com.norsumi.app.data.repo.RemoteLibraryRepository
import com.norsumi.app.data.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Manual DI: one instance per process, owned by [NorsumiApplication]. */
class AppContainer(private val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings = SettingsStore(app, scope)
    val session = SessionManager(TokenStore(settings.store), scope)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .apply { DebugTools.networkInterceptors().forEach { addNetworkInterceptor(it) } }
        .build()

    val api = NorsumiApi(http, session) { settings.current.serverUrl }
    val remote = RemoteLibraryRepository(api)
    val demo: DemoLibraryRepository by lazy { DemoLibraryRepository(app) }

    /** The live repository; demo mode (debug builds only) swaps in seeded content. */
    val library: LibraryRepository get() = if (settings.current.demoMode) demo else remote

    /** Single source of truth for categories/stats + the invalidation bus every screen follows. */
    val store = LibraryStore({ library }, merge(remote.changes, demo.changes), scope)

    val scheduler = CaptureScheduler(app)
    val capture = CaptureEngine(app, settings, session, scheduler)

    val authState: StateFlow<AuthState> = combine(session.state, settings.settings) { auth, s ->
        if (s.demoMode) AuthState.SignedIn(DEMO_USER) else auth
    }.stateIn(scope, SharingStarted.Eagerly, AuthState.Loading)

    init {
        // Switching between demo and a real account swaps the whole library.
        scope.launch {
            settings.settings.map { it.demoMode }.distinctUntilChanged().drop(1).collect {
                store.reset()
                store.refreshMeta()
            }
        }
    }

    /** Each sign-in is asked about capture again: the yes, and anything still queued, may be of someone else. */
    suspend fun signIn(session: AuthSession) {
        settings.resetCapture()
        WorkManager.getInstance(app).cancelAllWorkByTag(CaptureScheduler.TAG_UPLOAD).await()
        this.session.onSession(session)
    }

    suspend fun signOut() {
        if (settings.current.demoMode) {
            settings.setDemoMode(false)
            return
        }
        val token = clearLocalSession()
        if (token != null) runCatching { api.logout(token) }
    }

    /**
     * Deletes the account on the server (throws [com.norsumi.app.data.api.ApiException] 403 on a wrong
     * password), then wipes everything local: session, upload queue, capture state and caches.
     */
    suspend fun deleteAccount(password: String?) {
        api.deleteMe(password)
        // The dialog that called this goes away with the session, and must not take the rest with it.
        withContext(NonCancellable + Dispatchers.IO) {
            clearLocalSession()
            settings.clearCleanupKept()
            settings.setLastCleanupAt(0)
            app.filesDir.resolve("share-queue").deleteRecursively()
            app.cacheDir.resolve("shared-out").deleteRecursively()
            app.cacheDir.resolve("images").deleteRecursively()
        }
    }

    /** Forgets the session and stops all background work. Returns the refresh token, if any. */
    private suspend fun clearLocalSession(): String? {
        val token = session.clear()
        store.reset()
        WorkManager.getInstance(app).cancelAllWorkByTag(CaptureScheduler.TAG_UPLOAD)
        scheduler.disarm()
        settings.resetCapture()
        return token
    }

    companion object {
        val DEMO_USER = User(id = "demo", email = "demo@norsumi.com", name = "Demo", providers = listOf("password"))
    }
}
