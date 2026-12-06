package com.ipvio.stream

/**
 * T-039: cleans up the live channel list. Many providers carry the same channel several times
 * ("RDS", "RDS HD", "RDS SD", the same station in two categories). For every channel only the
 * best copy stays: a favourite copy first, then the highest quality (4K > FHD > HD > untagged),
 * then a copy with a guide ID, then the first one in the provider order (T-109: a kept copy without a guide ID
 * inherits the one of a dropped copy). An SD copy is dropped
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

    /**
     * The live list with only the best copy of every channel; movies and series pass through unchanged.
     * T-109: a kept copy without a guide ID takes the guide ID of a dropped copy of the same channel (the best
     * ranked one that has it). Before, "CA FR: TVA HD" (no ID) beat "CA FR: TVA" (ID) on quality and the channel
     * lost its program; 21 channels of the 8K list, among them TVA, TVA Sports, Historia and Super Écran 2.
     */
    fun apply(items: List<Item>, favIds: Set<String> = emptySet()): List<Item> {
        val best = HashMap<String, Int>()
        val withId = HashMap<String, Int>()
        val keys = arrayOfNulls<String>(items.size)
        for ((i, it) in items.withIndex()) {
            if (it.kind != Kind.LIVE) continue
            val k = keyOf(it)
            keys[i] = k
            val cur = best[k]
            if (cur == null || better(it, items[cur], favIds)) best[k] = i
            if (!it.tvgId.isNullOrBlank()) {
                val w = withId[k]
                if (w == null || rankOf(it) > rankOf(items[w])) withId[k] = i
            }
        }
        if (best.isEmpty()) return items
        val keep = best.values.toHashSet()
        val out = ArrayList<Item>(items.size)
        for ((i, it) in items.withIndex()) {
            if (it.kind != Kind.LIVE) { out.add(it); continue }
            if (i !in keep) continue
            val donor = if (it.tvgId.isNullOrBlank()) withId[keys[i]] else null
            out.add(if (donor != null) it.copy(tvgId = items[donor].tvgId) else it)
        }
        return out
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
