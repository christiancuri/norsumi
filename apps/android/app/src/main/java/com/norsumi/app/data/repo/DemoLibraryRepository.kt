package com.norsumi.app.data.repo

import android.content.Context
import com.norsumi.app.data.model.Category
import com.norsumi.app.data.model.CategoryPatch
import com.norsumi.app.data.model.CategoryRef
import com.norsumi.app.data.model.Field
import com.norsumi.app.data.model.Item
import com.norsumi.app.data.model.ItemEntity
import com.norsumi.app.data.model.ItemImage
import com.norsumi.app.data.model.ItemKind
import com.norsumi.app.data.model.ItemLink
import com.norsumi.app.data.model.ItemListResponse
import com.norsumi.app.data.model.ItemPatch
import com.norsumi.app.data.model.ItemQuery
import com.norsumi.app.data.model.ItemStatus
import com.norsumi.app.data.model.LibraryStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Debug-only in-memory library with synthetic content, for UI work without the API. */
class DemoLibraryRepository(context: Context) : BaseLibraryRepository() {
    private val images = DemoImages(context.applicationContext)
    private var seeded = false
    private val categories = mutableListOf<Category>()
    private val items = mutableListOf<Item>()

    private suspend fun ensureSeeded() {
        if (seeded) return
        withContext(Dispatchers.IO) { seed() }
        seeded = true
    }

    override suspend fun items(query: ItemQuery, cursor: String?): ItemListResponse {
        ensureSeeded()
        delay(250)
        promotePending()
        val childIds = query.categoryId?.let { id -> categories.filter { it.parentId == id }.map { it.id } + id }
        val q = query.q?.trim()?.lowercase()
        val list = items.filter { item ->
            (query.kinds.isEmpty() || item.kind in query.kinds) &&
                (query.favorite == null || item.favorite == query.favorite) &&
                (item.archived == (query.archived ?: false)) &&
                (childIds == null || item.categoryId in childIds) &&
                (q.isNullOrEmpty() || listOf(item.title, item.summary, item.text.orEmpty(), item.tags.joinToString(" "), item.source.orEmpty())
                    .any { it.lowercase().contains(q) })
        }
        return ItemListResponse(list, null)
    }

    override suspend fun item(id: String): Item {
        ensureSeeded()
        promotePending()
        return items.first { it.id == id }
    }

    override suspend fun update(id: String, patch: ItemPatch): Item {
        val i = items.indexOfFirst { it.id == id }
        var item = items[i]
        patch.title?.let { item = item.copy(title = it) }
        patch.summary?.let { item = item.copy(summary = it) }
        patch.note?.let { item = item.copy(note = (it as? Field.Set)?.value) }
        patch.tags?.let { item = item.copy(tags = it) }
        patch.favorite?.let { item = item.copy(favorite = it) }
        patch.archived?.let { item = item.copy(archived = it) }
        patch.categoryId?.let { f ->
            val id2 = (f as? Field.Set)?.value
            item = item.copy(categoryId = id2, categoryPath = pathOf(id2))
        }
        items[i] = item
        emit(LibraryChange.Updated(item))
        return item
    }

    override suspend fun delete(id: String) {
        items.removeAll { it.id == id }
        emit(LibraryChange.Deleted(id))
    }

    override suspend fun reprocess(id: String): Item {
        val i = items.indexOfFirst { it.id == id }
        items[i] = items[i].copy(status = ItemStatus.Processing, updatedAt = Instant.now().toString())
        emit(LibraryChange.Updated(items[i]))
        return items[i]
    }

    override suspend fun createNote(text: String): Item = add(
        Item(id = newId(), kind = ItemKind.Note, status = ItemStatus.Pending, text = text, capturedAt = now(), updatedAt = now()),
    )

    override suspend fun createLink(url: String, text: String?): Item = add(
        Item(
            id = newId(), kind = ItemKind.Link, status = ItemStatus.Pending, text = text, capturedAt = now(), updatedAt = now(),
            link = ItemLink(url = url, domain = runCatching { java.net.URI(url).host.removePrefix("www.") }.getOrDefault(url)),
        ),
    )

    override suspend fun stats(): LibraryStats {
        ensureSeeded()
        val live = items.filter { !it.archived }
        return LibraryStats(
            total = live.size,
            byKind = live.groupingBy { it.kind.wire }.eachCount(),
            favorites = live.count { it.favorite },
            processing = live.count { it.status.isWorking },
            failed = live.count { it.status == ItemStatus.Failed },
            uncategorized = live.count { it.categoryId == null },
            archived = items.count { it.archived },
        )
    }

    override suspend fun categories(): List<Category> {
        ensureSeeded()
        return categories.map { c -> c.copy(itemCount = items.count { it.categoryId == c.id && !it.archived }) }
    }

    override suspend fun updateCategory(id: String, patch: CategoryPatch): Category {
        val i = categories.indexOfFirst { it.id == id }
        var c = categories[i]
        patch.name?.let { c = c.copy(name = it) }
        patch.emoji?.let { c = c.copy(emoji = it) }
        patch.color?.let { c = c.copy(color = it) }
        categories[i] = c
        emit(LibraryChange.CategoriesChanged)
        return c
    }

    override suspend fun deleteCategory(id: String) {
        val ids = categories.filter { it.id == id || it.parentId == id }.map { it.id }.toSet()
        categories.removeAll { it.id in ids }
        items.replaceAll { if (it.categoryId in ids) it.copy(categoryId = null, categoryPath = emptyList()) else it }
        emit(LibraryChange.CategoriesChanged)
    }

    private fun add(item: Item): Item {
        items.add(0, item)
        emit(LibraryChange.Created)
        return item
    }

    /** Pending items "finish thinking" a few seconds later so the shimmer is visible. */
    private fun promotePending() {
        val cutoff = Instant.now().minusSeconds(7)
        items.replaceAll { item ->
            if (item.status.isWorking && Instant.parse(item.updatedAt.ifEmpty { now() }).isBefore(cutoff)) {
                val leaf = categories.first { it.name == "Ideas" }
                item.copy(
                    status = ItemStatus.Ready,
                    title = item.title.ifEmpty { item.text?.lineSequence()?.firstOrNull()?.take(60) ?: item.link?.domain ?: "Saved item" },
                    summary = item.summary.ifEmpty { "Organized by norsumi." },
                    categoryId = item.categoryId ?: leaf.id,
                    categoryPath = item.categoryPath.ifEmpty { pathOf(leaf.id) },
                )
            } else item
        }
    }

    private fun pathOf(id: String?): List<CategoryRef> {
        val leaf = categories.firstOrNull { it.id == id } ?: return emptyList()
        val root = categories.firstOrNull { it.id == leaf.parentId }
        return listOfNotNull(root, leaf).map { CategoryRef(it.id, it.name, it.emoji, it.color) }
    }

    private fun cat(name: String, emoji: String, color: String, parent: String? = null, description: String? = null): String {
        val id = "cat-" + name.lowercase().replace(" ", "-") + (parent?.let { "-$it" } ?: "")
        categories += Category(id = id, name = name, slug = name.lowercase(), parentId = parent, emoji = emoji, color = color, description = description)
        return id
    }

    private fun seed() {
        // Everything here is invented: it also shows up in the store listing.
        val social = cat("Social", "📸", "rose", description = "Posts and reels you saved")
        val food = cat("Restaurants", "🍝", "orange", social, "Places to eat, from pizza to omakase")
        val travel = cat("Travel", "✈️", "sky", social, "Trips and spots to visit")
        val forum = cat("Forums", "🗞️", "slate", description = "Threads worth reading again")
        val ai = cat("AI", "🤖", "violet", forum, "Models, papers and prompts")
        val design = cat("Design", "🎨", "fuchsia", forum)
        val web = cat("Web", "🌐", "blue", description = "Articles and sites")
        val dev = cat("Dev", "🛠️", "teal", web, "Libraries, repos and docs")
        val recipes = cat("Recipes", "🍲", "amber", web, "Things to cook")
        val chats = cat("Chats", "💬", "emerald", description = "Messages worth remembering")
        val plans = cat("Plans", "🗓️", "lime", chats)
        val notes = cat("Notes", "📝", "amber")
        val ideas = cat("Ideas", "💡", "amber", notes)

        var minutes = 0L
        fun ts() = Instant.now().minus(minutes.also { minutes += 97 }, ChronoUnit.MINUTES).toString()
        fun shot(
            app: String, accent: String, art: String, headline: String, title: String, summary: String, cat: String, tags: List<String>,
            entities: List<ItemEntity> = emptyList(), dark: Boolean = false, h: Int = 1170, fav: Boolean = false,
            status: ItemStatus = ItemStatus.Ready,
        ) {
            val url = images.screenshot(app, accent, art, headline, summary, dark, h = h)
            items += Item(
                id = newId(), kind = ItemKind.Screenshot, status = status,
                title = if (status.isWorking) "" else title, summary = if (status.isWorking) "" else summary, source = app,
                categoryId = if (status.isWorking) null else cat, categoryPath = if (status.isWorking) emptyList() else pathOf(cat), tags = tags, entities = entities,
                text = "$headline\n$summary", image = ItemImage(540, h, accent, "image/png", 120_000, url, url), favorite = fav,
                capturedAt = ts(), createdAt = now(), updatedAt = now(),
            )
        }

        shot(
            "Social", "#F97316", "🍕", "The pizza worth crossing town for", "Forno Aurora: wood-fired pizza",
            "A small pizzeria praised for its margherita and long natural fermentation. Go early, there is always a line.", food,
            listOf("pizza", "dinner"),
            listOf(
                ItemEntity("place", "Forno Aurora", "Rua das Figueiras, 120", "https://maps.google.com/?q=Forno+Aurora"),
                ItemEntity("account", "@forno.aurora", null, null),
                ItemEntity("price", "R$ 89", "per pizza", null),
            ),
            fav = true,
        )
        shot(
            "Forums", "#7C3AED", "🤖", "Small models are catching up", "Why small language models are catching up",
            "A thread comparing small distilled models with large ones on everyday tasks, with charts.", ai,
            listOf("ai", "benchmarks"), dark = true, h = 980,
        )
        shot(
            "Social", "#0EA5E9", "🏝️", "Lagoons in the dunes", "Lençóis Maranhenses lagoons",
            "The lagoons are full from June to September. Fly into São Luís, then four hours by road.", travel,
            listOf("brazil", "travel", "dunes"),
            listOf(ItemEntity("place", "Lençóis Maranhenses", "Maranhão, Brazil", "https://maps.google.com/?q=Len%C3%A7%C3%B3is+Maranhenses")), h = 1080,
        )
        items += Item(
            id = newId(), kind = ItemKind.Note, title = "Gift ideas for Ana",
            summary = "A short list of birthday gift ideas.", categoryId = ideas, categoryPath = pathOf(ideas), tags = listOf("gifts"),
            text = "Gift ideas for Ana\nFilm camera\nCeramics class for two\nThat bookstore downtown",
            capturedAt = ts(), updatedAt = now(),
        )
        shot(
            "Web", "#DC2626", "🍲", "Tomato soup in 30 minutes", "Roasted tomato soup",
            "Roast tomatoes, garlic and onion at 220 °C, then blend with basil and a little cream.", recipes,
            listOf("recipe", "soup"), h = 1000,
        )
        shot(
            "Chats", "#16A34A", "🥾", "Saturday: trail at 7am", "Saturday hike with the group",
            "Meet at the park entrance at 7am. Bring water and sunscreen. Two cars are going.", plans,
            listOf("hike", "weekend"), listOf(ItemEntity("date", "Saturday 7:00", null, null)), dark = true, h = 900,
        )
        items += Item(
            id = newId(), kind = ItemKind.Link, title = "Smooth lists: a checklist",
            summary = "Stable keys, content types and deferred reads: what to check when a list stutters.",
            source = "devnotes.example", categoryId = dev, categoryPath = pathOf(dev), tags = listOf("android", "performance"),
            link = ItemLink(
                "https://devnotes.example/lists", "devnotes.example", "Dev Notes",
                "Smooth lists", "What to check when a list stutters", null, images.cover("lists", "#0D9488"),
            ),
            capturedAt = ts(), updatedAt = now(),
        )
        shot(
            "Forums", "#DB2777", "🎨", "A type scale that sings", "A modular type scale for product UI",
            "A 1.25 scale with tight tracking for large sizes and tabular numbers.", design,
            listOf("typography", "design systems"), h = 820,
        )
        shot(
            "Social", "#B45309", "🍣", "Omakase night", "Hoshi: twelve-seat omakase counter",
            "A seasonal menu for twelve people a night. Reservations open on the first of each month.", food,
            listOf("japanese", "special occasion"), listOf(ItemEntity("place", "Hoshi", "Rua do Lago, 45", "https://maps.google.com/?q=Hoshi")), h = 1170,
        )
        items += Item(
            id = newId(), kind = ItemKind.Note, title = "Reading list", summary = "Books to read next.",
            categoryId = notes, categoryPath = pathOf(notes), text = "Reading list\nThe one about lighthouses\nThe short stories from Lisbon\nThe history of maps",
            capturedAt = ts(), updatedAt = now(), favorite = true,
        )
        shot(
            "Web", "#2563EB", "🚢", "Ship small, ship often", "Notes on shipping in small steps",
            "Argues for short-lived branches and feature flags over long release trains.", dev, listOf("engineering"), h = 1000,
        )
        items.sortByDescending { it.capturedAt }
    }

    private fun now() = Instant.now().toString()
    private fun newId() = UUID.randomUUID().toString().replace("-", "").take(24)
}
