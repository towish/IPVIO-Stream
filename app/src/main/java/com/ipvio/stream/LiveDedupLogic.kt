package com.ipvio.stream

/**
 * T-039: cleans up the live channel list. Many providers carry the same channel several times
 * ("RDS", "RDS HD", "RDS SD", the same station in two categories). For every channel only the
 * best copy stays: a favourite copy first, then the highest quality (4K > FHD > HD > untagged),
 * then a copy with a guide ID, then the first one in the provider order. An SD copy is dropped
 * whenever a better copy of the same channel exists; a channel that only exists in SD stays.
 * Regional versions (CBC Montréal vs CBC Toronto) are different channels and all stay.
 * Pure Kotlin without Android imports, so it can be unit tested.
 */
object LiveDedupLogic {
    private val SD_WORD = Regex("""(?i)(?<![a-z0-9])sd(?![a-z0-9])""")

    /** True when the name or the category marks the channel as SD. */
    fun isSd(item: Item): Boolean = SD_WORD.containsMatchIn(item.title) || SD_WORD.containsMatchIn(item.group)

    /** Quality rank of a copy: SD 0, untagged 1, HD 2, FHD 3, 4K 4 (item.quality comes from the playlist parse). */
    fun rankOf(item: Item): Int = when {
        isSd(item) -> 0
        item.quality == "4K" -> 4
        item.quality == "FHD" -> 3
        item.quality == "HD" -> 2
        else -> 1
    }

    /** Channel identity: the cleaned name (provider prefix, quality and country tags removed) plus its region. */
    fun keyOf(item: Item): String {
        val c = QcLineupLogic.clean(item.title)
        return c.tokens.joinToString(" ") + "#" + c.region
    }

    /** The live list with only the best copy of every channel; movies and series pass through unchanged. */
    fun apply(items: List<Item>, favIds: Set<String> = emptySet()): List<Item> {
        val best = HashMap<String, Int>()
        for ((i, it) in items.withIndex()) {
            if (it.kind != Kind.LIVE) continue
            val k = keyOf(it)
            val cur = best[k]
            if (cur == null || better(it, items[cur], favIds)) best[k] = i
        }
        if (best.isEmpty()) return items
        val keep = best.values.toHashSet()
        return items.filterIndexed { i, it -> it.kind != Kind.LIVE || i in keep }
    }

    /** True when copy [a] should replace the current keeper [b]. */
    private fun better(a: Item, b: Item, favIds: Set<String>): Boolean {
        val fa = a.id in favIds; val fb = b.id in favIds
        if (fa != fb) return fa
        val ra = rankOf(a); val rb = rankOf(b)
        if (ra != rb) return ra > rb
        val ea = a.tvgId != null; val eb = b.tvgId != null
        if (ea != eb) return ea
        return false // full tie: the copy earlier in the provider order (the current keeper) stays
    }
}
