package com.ipvio.stream

/**
 * T-124 (maintainer): Bell-style navigation for the full guide.
 *
 * Column rule: moving up/down keeps the time column — the target is the show of the row above/below
 * that covers the anchor moment (the start of the show you come from, kept across consecutive vertical
 * moves so the column cannot drift). The old behaviour was Compose's spatial focus search, which landed
 * on whatever block was geometrically nearest — with the rows' different show lengths the selection
 * jumped left-right-left and the thread was lost.
 */
object GuideNavLogic {
    /** The show covering [anchorStart], else the one whose start is nearest to it. Null on an empty row. */
    fun <T> verticalTarget(entries: List<T>, anchorStart: Long, start: (T) -> Long, end: (T) -> Long): T? {
        if (entries.isEmpty()) return null
        entries.firstOrNull { anchorStart >= start(it) && anchorStart < end(it) }?.let { return it }
        return entries.minByOrNull { kotlin.math.abs(start(it) - anchorStart) }
    }
}

/**
 * T-124: the grid is a full mosaic, as on the Bell guide — the holes between shows (the provider's EPG
 * rarely tiles seamlessly) get a filler block "Programme indisponible", so every moment of every row is
 * covered and column navigation always has a block to land on. Pure, no Android imports.
 */
object GuideGapLogic {
    /** Holes shorter than this stay (rounding between back-to-back shows). */
    const val MIN_GAP_SEC = 60L

    /** [entries] plus a filler over every hole of at least [MIN_GAP_SEC] within [from, to]. */
    fun fill(entries: List<EpgEntry>, from: Long, to: Long): List<EpgEntry> {
        if (to <= from) return entries
        val sorted = entries.sortedBy { it.start }
        val out = ArrayList<EpgEntry>(sorted.size + 4)
        var covered = from
        for (e in sorted) {
            if (e.start - covered >= MIN_GAP_SEC) out.add(EpgEntry("", "", covered, e.start, null, filler = true))
            if (e.end > covered) covered = e.end
            out.add(e)
        }
        if (to - covered >= MIN_GAP_SEC) out.add(EpgEntry("", "", covered, to, null, filler = true))
        return out
    }
}
