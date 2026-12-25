package com.norsumi.app.cleanup

import com.norsumi.app.capture.MediaRow
import com.norsumi.app.data.model.Item
import com.norsumi.app.data.model.ItemKind
import java.time.Instant

/** One screenshot to review: on the phone, in the library, or (usually) both. */
data class CleanupCard(val device: MediaRow?, val item: Item?) {
    init {
        require(device != null || item != null)
    }

    /**
     * Every identity of this screenshot. All of them are remembered when it is kept, so it stays
     * reviewed after being uploaded, or after its file leaves the phone.
     */
    val keys: Set<String> = setOfNotNull(device?.clientId, item?.let { "item:${it.id}" })
    val key: String get() = keys.first()

    val capturedAtMillis: Long
        get() = device?.capturedAtMillis
            ?: runCatching { Instant.parse(item!!.capturedAt).toEpochMilli() }.getOrDefault(0)

    /** Width / height of the card's frame; long scroll captures are clamped (cropped from the top). */
    val aspectRatio: Float
        get() {
            val (w, h) = item?.image?.let { it.width to it.height } ?: (device!!.width to device.height)
            return if (w > 0 && h > 0) (w.toFloat() / h).coerceIn(0.42f, 1.4f) else 0.46f
        }
}

/** Pairs phone files with their library items by exact upload id. Never guesses: deletes are final. */
fun linkCards(rows: List<MediaRow>, items: List<Item>): List<CleanupCard> {
    val byClientId = items.filter { it.clientId != null }.associateBy { it.clientId }
    return rows.map { CleanupCard(it, byClientId[it.clientId]) }
}

/**
 * The screenshots to review, newest first: every one on the phone plus the library's that have no
 * file here. Skips those already [kept], and archived items with no file (already put away).
 */
fun cleanupDeck(rows: List<MediaRow>, items: List<Item>, kept: Set<String>): List<CleanupCard> {
    val onPhone = linkCards(rows, items)
    val linked = onPhone.mapNotNullTo(mutableSetOf()) { it.item?.id }
    val libraryOnly = items
        .filter { it.kind == ItemKind.Screenshot && !it.archived && it.id !in linked }
        .map { CleanupCard(null, it) }
    return (onPhone + libraryOnly)
        .filter { card -> card.keys.none { it in kept } }
        .sortedByDescending { it.capturedAtMillis }
}
