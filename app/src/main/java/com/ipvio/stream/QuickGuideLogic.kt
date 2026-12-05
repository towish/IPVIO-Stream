package com.ipvio.stream

/**
 * One filter chip of the quick guide: the channels it shows. [translate] = [label] is a German UI key
 * (built-in filters); false = the label is a collection's own "emoji name" and is shown as typed.
 */
data class QuickFilter(val label: String, val translate: Boolean, val items: List<Item>)

/**
 * T-111: rules of the quick guide in the live player (set-top-box mini guide: a band with 5 channels,
 * the focused one in the middle, and the now / next shows of the focused channel).
 * Pure Kotlin without Android imports, so it can be unit tested.
 */
object QuickGuideLogic {
    const val VISIBLE = 5
    const val NEXT_SHOWS = 3
    /** The guide closes by itself after this long without a key. */
    const val AUTO_CLOSE_MS = 10_000L

    /** Indices of the visible rows, top to bottom, [center] in the middle; wraps around, never repeats a channel. */
    fun window(size: Int, center: Int, count: Int = VISIBLE): List<Int> {
        if (size <= 0 || count <= 0) return emptyList()
        val n = minOf(count, size)
        val c = center.coerceIn(0, size - 1)
        val before = (n - 1) / 2
        return (0 until n).map { ((c - before + it) % size + size) % size }
    }

    /** Next index [delta] steps away, wrapping around; 0 for an empty list. */
    fun step(index: Int, delta: Int, size: Int): Int = if (size <= 0) 0 else ((index + delta) % size + size) % size

    /** Index of the current channel in [items], 0 when it is not there. */
    fun startIndex(items: List<Item>, currentId: String): Int = items.indexOfFirst { it.id == currentId }.coerceAtLeast(0)

    /**
     * Filter chips: all channels, favorites, recently watched (in their own order, only channels of [all]),
     * then the user's keyword collections as stored. Empty filters are left out, except "all channels".
     */
    fun filters(
        all: List<Item>, favIds: List<String>, recentIds: List<String>,
        collections: List<Pair<CollectionDef, List<Item>>>
    ): List<QuickFilter> {
        val byId = all.associateBy { it.id }
        val out = ArrayList<QuickFilter>()
        out.add(QuickFilter("Alle Sender", true, all))
        val favs = favIds.distinct().mapNotNull { byId[it] }
        if (favs.isNotEmpty()) out.add(QuickFilter("Favoriten", true, favs))
        val recent = recentIds.distinct().mapNotNull { byId[it] }
        if (recent.isNotEmpty()) out.add(QuickFilter("Zuletzt gesehen", true, recent))
        for ((c, items) in collections) if (items.isNotEmpty()) out.add(QuickFilter("${c.emoji} ${c.name}".trim(), false, items))
        return out
    }

    /**
     * Typed channel number [n]: (filter index, item index) – in the [active] filter when the channel is there,
     * otherwise in "all channels" (filter 0); null when no channel has this number.
     */
    fun jump(filters: List<QuickFilter>, active: Int, numbers: Map<String, Int>, n: Int): Pair<Int, Int>? {
        val id = numbers.entries.firstOrNull { it.value == n }?.key ?: return null
        filters.getOrNull(active)?.items?.indexOfFirst { it.id == id }?.takeIf { it >= 0 }?.let { return active to it }
        val i = filters.getOrNull(0)?.items?.indexOfFirst { it.id == id } ?: -1
        return if (i >= 0) 0 to i else null
    }

    /** Show strip of a channel: the running show first, then the next [NEXT_SHOWS]; ended shows dropped. */
    fun strip(entries: List<EpgEntry>, nowSec: Long): List<EpgEntry> =
        entries.filter { it.end > nowSec }.sortedBy { it.start }.take(1 + NEXT_SHOWS)

    /**
     * Muted live preview of the focused channel: only with the setting, never on a weak device, and never for the
     * channel already playing (it would open a second stream of the same channel for nothing; many subscriptions
     * allow one connection and the provider would cut the main picture).
     */
    fun previewAllowed(setting: Boolean, weakDevice: Boolean, itemId: String, curId: String): Boolean =
        setting && !weakDevice && itemId != curId

    /** OK counts only on the first key-down: a held OK (the press that opened the guide) must not tune at once. */
    fun acceptsOk(repeatCount: Int): Boolean = repeatCount == 0

    /** T-114: Up on the first channel of the list (focused on its running show) moves to the filter chips above. */
    fun upToChips(sel: Int, pos: Int): Boolean = pos == 0 && sel == 0

    /** Progress of a show at [nowSec], 0..1 (0 for a show without length). */
    fun progress(e: EpgEntry, nowSec: Long): Float {
        val len = e.end - e.start
        if (len <= 0) return 0f
        return ((nowSec - e.start).toFloat() / len).coerceIn(0f, 1f)
    }
}
