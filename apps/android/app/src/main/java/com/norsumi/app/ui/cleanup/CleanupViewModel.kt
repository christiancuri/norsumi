package com.norsumi.app.ui.cleanup

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.norsumi.app.AppContainer
import com.norsumi.app.capture.MediaAccess
import com.norsumi.app.capture.MediaPermissions
import com.norsumi.app.capture.MediaRow
import com.norsumi.app.capture.MediaStoreScanner
import com.norsumi.app.cleanup.CleanupCard
import com.norsumi.app.cleanup.cleanupDeck
import com.norsumi.app.cleanup.linkCards
import com.norsumi.app.data.model.Item
import com.norsumi.app.data.model.ItemKind
import com.norsumi.app.data.model.ItemQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CleanupPhase { Loading, Error, Swiping, Review, Deleting, Done }

data class Decision(val card: CleanupCard, val keep: Boolean)

data class CleanupState(
    val phase: CleanupPhase = CleanupPhase.Loading,
    /** Still to review; the first one is on top. */
    val deck: List<CleanupCard> = emptyList(),
    /** In order, so undo pops the last one. */
    val decisions: List<Decision> = emptyList(),
    val error: String? = null,
    /** False when only library copies can be cleaned (no photo access, or Android 10). */
    val phoneIncluded: Boolean = true,
    val deleted: Int = 0,
    val failed: Int = 0,
    val freedBytes: Long = 0,
    /** Cards being deleted right now; they finish even if the screen is left. */
    val batchSize: Int = 0,
) {
    /** False while more prompts must follow the current batch. */
    val canLeave: Boolean get() = phase != CleanupPhase.Deleting || marked.size <= batchSize
    val marked: List<CleanupCard> get() = decisions.filter { !it.keep }.map { it.card }
    val total: Int get() = deck.size + decisions.size
}

/**
 * Swipe-to-clean session. Swipes only mark: nothing is deleted until the user confirms the review.
 * Phone files go first, through Android's own delete prompt (one per batch); only when that is
 * approved are the library copies deleted, so declining it leaves everything as it was.
 */
class CleanupViewModel(private val container: AppContainer, private val context: Context) : ViewModel() {
    private val _state = MutableStateFlow(CleanupState())
    val state: StateFlow<CleanupState> = _state.asStateFlow()

    private val _prompts = Channel<IntentSender>(Channel.BUFFERED)
    /** System delete prompts to launch; report the answer to [onPromptResult]. */
    val prompts = _prompts.receiveAsFlow()

    private val scanner = MediaStoreScanner(context.contentResolver)
    private var batch: List<CleanupCard> = emptyList()

    init {
        load()
    }

    fun uriOf(row: MediaRow): Uri = scanner.uriOf(row.id)

    /** Photo access was granted meanwhile: adds the phone's files, keeping the decisions made so far. */
    fun onResume() {
        val s = _state.value
        val idle = s.phase == CleanupPhase.Swiping || s.phase == CleanupPhase.Review || s.phase == CleanupPhase.Done
        if (idle && !s.phoneIncluded && phoneAccess()) load(s.decisions)
    }

    /** Before Android 11 other apps' files need a prompt each: clean the library only. */
    private fun phoneAccess() = Build.VERSION.SDK_INT >= 30 && MediaPermissions.access(context) == MediaAccess.Full

    fun load(decisions: List<Decision> = emptyList()) {
        _state.value = CleanupState()
        viewModelScope.launch {
            try {
                val phone = phoneAccess()
                val rows = withContext(Dispatchers.IO) {
                    when {
                        !phone -> emptyList()
                        container.settings.current.demoMode -> scanner.demoImages()
                        else -> scanner.allScreenshots()
                    }
                }
                val items = libraryScreenshots()
                // Library cards decided earlier may have a phone file now.
                val all = cleanupDeck(rows, items, emptySet())
                val decided = decisions.map { d -> d.copy(card = all.firstOrNull { c -> c.keys.any { it in d.card.keys } } ?: d.card) }
                val skip = container.settings.current.cleanupKept + decided.flatMap { it.card.keys }
                val deck = cleanupDeck(rows, items, skip)
                _state.value = CleanupState(
                    phase = when {
                        deck.isNotEmpty() -> CleanupPhase.Swiping
                        decided.any { !it.keep } -> CleanupPhase.Review
                        else -> CleanupPhase.Done
                    },
                    deck = deck, decisions = decided, phoneIncluded = phone,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Load failed", e)
                _state.value = CleanupState(phase = CleanupPhase.Error, error = e.message ?: "Couldn't load")
            }
        }
    }

    /** Every screenshot in the library, archived ones included so their phone files still match. */
    private suspend fun libraryScreenshots(): List<Item> {
        val all = mutableListOf<Item>()
        for (archived in listOf(false, true)) {
            val query = ItemQuery(kinds = listOf(ItemKind.Screenshot), archived = archived, limit = PAGE)
            var cursor: String? = null
            do {
                val page = container.library.items(query, cursor)
                all += page.items
                cursor = page.nextCursor
            } while (cursor != null)
        }
        return container.store.withoutDeleted(all)
    }

    fun decide(card: CleanupCard, keep: Boolean) {
        val s = _state.value
        if (s.phase != CleanupPhase.Swiping || s.deck.firstOrNull()?.key != card.key) return
        val next = s.copy(deck = s.deck.drop(1), decisions = s.decisions + Decision(card, keep))
        _state.value = next
        if (keep) viewModelScope.launch { container.settings.addCleanupKept(card.keys) }
        if (next.deck.isEmpty()) finishSwiping()
    }

    fun undo(): Decision? {
        val s = _state.value
        val last = s.decisions.lastOrNull() ?: return null
        if (s.phase != CleanupPhase.Swiping) return null
        _state.value = s.copy(deck = listOf(last.card) + s.deck, decisions = s.decisions.dropLast(1))
        if (last.keep) viewModelScope.launch { container.settings.removeCleanupKept(last.card.keys) }
        return last
    }

    /** Reviews what is marked so far, or ends the session when nothing is. */
    fun finishSwiping() {
        if (_state.value.marked.isEmpty()) finish() else _state.update { it.copy(phase = CleanupPhase.Review) }
    }

    fun backToSwiping() = _state.update { if (it.deck.isEmpty()) it else it.copy(phase = CleanupPhase.Swiping) }

    /** Rescues a marked screenshot from the review. */
    fun rescue(card: CleanupCard) {
        _state.update { s -> s.copy(decisions = s.decisions.map { if (it.card.key == card.key) it.copy(keep = true) else it }) }
        viewModelScope.launch { container.settings.addCleanupKept(card.keys) }
        if (_state.value.marked.isEmpty()) {
            if (_state.value.deck.isEmpty()) finish() else backToSwiping()
        }
    }

    fun deleteMarked() {
        if (_state.value.phase != CleanupPhase.Review) return
        _state.update { it.copy(phase = CleanupPhase.Deleting) }
        nextBatch()
    }

    private fun nextBatch() {
        // Only the system prompt has a size limit: library-only cards go together at the end.
        val marked = _state.value.marked
        batch = marked.filter { it.device != null }.take(BATCH).ifEmpty { marked }
        if (batch.size == marked.count { it.device != null }) batch = marked
        _state.update { it.copy(batchSize = batch.size) }
        val uris = batch.mapNotNull { it.device }.map(::uriOf)
        when {
            batch.isEmpty() -> finish()
            uris.isEmpty() || Build.VERSION.SDK_INT < 30 -> deleteBatchFromLibrary()
            else -> try {
                _prompts.trySend(MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender)
            } catch (e: Exception) {
                Log.w(TAG, "Delete request failed", e)
                _state.update { it.copy(phase = CleanupPhase.Review, error = "Android refused to delete these files.") }
            }
        }
    }

    fun onPromptResult(approved: Boolean) {
        if (_state.value.phase != CleanupPhase.Deleting) return
        if (approved) deleteBatchFromLibrary() else _state.update { it.copy(phase = CleanupPhase.Review) }
    }

    private fun deleteBatchFromLibrary() {
        val cards = batch
        viewModelScope.launch {
            // On the app scope: leaving the screen must not stop halfway.
            val failed = container.scope.async {
                // Uploads still queued for these files would fail, or save a copy after the fact.
                cards.filter { it.item == null }.forEach { card -> card.device?.let { container.scheduler.cancelUpload(it.clientId) } }
                // A screenshot may have been uploaded since the deck was loaded.
                val known = if (cards.any { it.item == null }) {
                    runCatching { linkCards(cards.mapNotNull { it.device }, libraryScreenshots()) }
                        .getOrDefault(emptyList()).mapNotNull { it.item }
                } else {
                    emptyList()
                }
                container.store.deleteAll((cards.mapNotNull { it.item } + known).distinctBy { it.id })
            }.await()
            val done = cards.mapTo(mutableSetOf()) { it.key }
            _state.update { s ->
                s.copy(
                    decisions = s.decisions.filterNot { it.card.key in done },
                    deleted = s.deleted + cards.size - failed.size,
                    failed = s.failed + failed.size,
                    freedBytes = s.freedBytes + cards.sumOf { it.device?.size ?: 0 },
                )
            }
            nextBatch()
        }
    }

    private fun finish() {
        _state.update { it.copy(phase = CleanupPhase.Done) }
        container.scope.launch { container.settings.setLastCleanupAt(System.currentTimeMillis()) }
    }

    /** Forgets what was kept before and reviews everything again. */
    fun startOver() {
        _state.value = CleanupState()
        viewModelScope.launch {
            container.settings.clearCleanupKept()
            // The settings flow lags the write; load() must not see the old set.
            container.settings.settings.first { it.cleanupKept.isEmpty() }
            load()
        }
    }

    private companion object {
        const val TAG = "norsumi.cleanup"
        const val PAGE = 100
        /** MediaStore caps how many files one prompt can cover. */
        const val BATCH = 500
    }
}
