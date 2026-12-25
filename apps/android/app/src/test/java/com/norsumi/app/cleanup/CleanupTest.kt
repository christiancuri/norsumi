package com.norsumi.app.cleanup

import com.norsumi.app.capture.MediaRow
import com.norsumi.app.data.model.Item
import com.norsumi.app.data.model.ItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CleanupTest {
    private fun row(id: Long, seconds: Long = 1_767_225_600 + id) =
        MediaRow(id, seconds, "Screenshot_$id.png", "DCIM/Screenshots/", "image/png", 1000, null, false, 1440, 3120)

    private fun item(id: String, clientId: String? = null, at: String = "2026-01-01T00:00:00Z", archived: Boolean = false, kind: ItemKind = ItemKind.Screenshot) =
        Item(id = id, kind = kind, clientId = clientId, capturedAt = at, archived = archived)

    @Test fun `a phone file and its library item are one card`() {
        val deck = cleanupDeck(listOf(row(1)), listOf(item("a", row(1).clientId)), emptySet())
        assertEquals("a", deck.single().item?.id)
        assertEquals(1L, deck.single().device?.id)
    }

    @Test fun `a reused media id with another date is not linked`() {
        val deck = cleanupDeck(listOf(row(1)), listOf(item("a", "mediastore:1:42")), emptySet())
        assertEquals(2, deck.size)
        assertNull(deck.first { it.device != null }.item)
    }

    @Test fun `newest first across phone and library`() {
        val deck = cleanupDeck(listOf(row(1), row(2)), listOf(item("old", at = "2025-01-01T00:00:00Z"), item("new", at = "2026-06-01T00:00:00Z")), emptySet())
        assertEquals(listOf("item:new", row(2).clientId, row(1).clientId, "item:old"), deck.map { it.key })
    }

    @Test fun `kept screenshots stay reviewed after an upload or losing the file`() {
        val keptBeforeUpload = CleanupCard(row(1), null).keys
        assertEquals(0, cleanupDeck(listOf(row(1)), listOf(item("a", row(1).clientId)), keptBeforeUpload).size)
        val keptWithBoth = CleanupCard(row(1), item("a", row(1).clientId)).keys
        assertEquals(0, cleanupDeck(emptyList(), listOf(item("a", row(1).clientId)), keptWithBoth).size)
    }

    @Test fun `archived and non-screenshot items only show up through their phone file`() {
        val archived = item("a", row(1).clientId, archived = true)
        assertEquals(0, cleanupDeck(emptyList(), listOf(archived, item("n", kind = ItemKind.Note)), emptySet()).size)
        assertEquals("a", cleanupDeck(listOf(row(1)), listOf(archived), emptySet()).single().item?.id)
    }
}
