package com.ipvio.stream

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import java.text.Normalizer

/**
 * Keyword collection for the TV guide: groups channels by words in the channel name or in the
 * provider category – e.g. all Québec channels, no matter which provider category they are in.
 * A keyword matches when a word starts with it ("rds" matches "RDS 2", not "Jailbirds";
 * "canal d" matches "Canal D"). Keywords of up to 3 letters must be the whole word or the word
 * followed by digits ("ici" matches "ICI", not "ICIO"; "rds" matches "RDS2").
 * Prefix "^" anchors a keyword to the first word ("^ca fr" matches "CA FR: TVA", not
 * "UK: CA FR"); prefix "-" excludes, and an exclusion wins over every match ("-^us" drops
 * any channel whose category starts with "US").
 * Logic in [GuideCollectionLogic] (without Android, testable).
 */
data class CollectionDef(
    val id: Int,
    val name: String,
    val emoji: String,
    val nameKeywords: List<String>,
    val groupKeywords: List<String>,
    /** 0 = by name (A–Z), 1 = by number (playlist order) */
    val sort: Int
)

/** Create, match and sort keyword collections (without Android, testable). */
object GuideCollectionLogic {
    const val MAX_NAME = 40
    /** Length limit of a keyword field in the editor (the Quebec default alone is 200 characters). */
    const val MAX_KEYWORDS = 400

    private val MARK = Regex("\\p{M}")

    fun cleanName(n: String): String = n.replace(Regex("[\\t\\n\\r]"), " ").trim().take(MAX_NAME)
    fun cleanEmoji(e: String): String = e.replace(Regex("[\\t\\n\\r]"), "").trim().take(6)

    /** Keywords: comma-separated, empties and duplicates dropped (kept as typed, folded only for matching). */
    fun cleanKeywords(s: String): List<String> =
        s.split(',').map { it.replace(Regex("[\\t\\n\\r]"), " ").trim() }.filter { it.isNotEmpty() }.distinct().take(40)

    /** Lowercase, accents stripped, anything else becomes a space (word separator). */
    fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARK, "")
            .lowercase(java.util.Locale.ROOT).map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("")

    private fun words(folded: String): List<String> = folded.split(' ').filter { it.isNotEmpty() }

    /** A parsed keyword: folded words, "^" = only at the first word, "-" = exclusion. */
    data class Keyword(val words: List<String>, val anchored: Boolean, val exclude: Boolean)

    /** Parse a keyword as typed ("-^ca en" = exclude names starting with "CA EN"). Folding drops "^" and "-" otherwise. */
    fun parseKeyword(raw: String): Keyword {
        var t = raw.trim()
        val exclude = t.startsWith("-")
        if (exclude) t = t.substring(1).trim()
        val anchored = t.startsWith("^")
        if (anchored) t = t.substring(1).trim()
        return Keyword(words(fold(t)), anchored, exclude)
    }

    private fun parseAll(raw: List<String>): List<Keyword> = raw.map { parseKeyword(it) }.filter { it.words.isNotEmpty() }

    /** Short keywords (up to 3 letters) only match the whole word or the word plus digits ("rds" → "rds2"). */
    private fun firstWordHits(textWord: String, kw: String): Boolean {
        if (!textWord.startsWith(kw)) return false
        if (kw.length > 3 || textWord.length == kw.length) return true
        for (i in kw.length until textWord.length) if (!textWord[i].isDigit()) return false
        return true
    }

    /** [kw] matches the text words (word-start rule, short-word rule, "^" anchor). */
    fun matches(textWords: List<String>, kw: Keyword): Boolean {
        val k = kw.words
        if (k.isEmpty()) return false
        val last = if (kw.anchored) minOf(0, textWords.size - 1) else textWords.size - 1
        for (i in 0..last) {
            if (!firstWordHits(textWords[i], k[0])) continue
            var ok = true
            for (j in 1 until k.size) {
                if (i + j >= textWords.size || textWords[i + j] != k[j]) { ok = false; break }
            }
            if (ok) return true
        }
        return false
    }

    /**
     * Collection rule for one channel: no exclusion matches (name exclusions on the name words,
     * category exclusions on the category words), and at least one inclusion matches.
     */
    private fun accepts(nw: List<String>, gw: () -> List<String>?, nk: List<Keyword>, gk: List<Keyword>): Boolean {
        for (k in nk) if (k.exclude && matches(nw, k)) return false
        var groupWords: List<String>? = null
        var groupRead = false
        fun g(): List<String>? { if (!groupRead) { groupWords = gw(); groupRead = true }; return groupWords }
        for (k in gk) if (k.exclude) { val w = g() ?: continue; if (matches(w, k)) return false }
        for (k in nk) if (!k.exclude && matches(nw, k)) return true
        for (k in gk) if (!k.exclude) { val w = g() ?: continue; if (matches(w, k)) return true }
        return false
    }

    /** The collections a fresh install starts with: Quebec channels, then the sports ones. */
    fun defaultCollections(): List<CollectionDef> = listOf(
        CollectionDef(
            1, "Postes québécois", "⚜",
            QC_NAME_KEYWORDS, QC_GROUP_KEYWORDS, 0
        ),
        CollectionDef(
            2, "Sports Canada", "🇨🇦",
            SPORTS_CA_NAME_KEYWORDS, SPORTS_CA_GROUP_KEYWORDS, 0
        ),
        CollectionDef(
            3, "NHL", "🏒",
            listOf("nhl", "hockey"),
            listOf("nhl"), 0
        ),
        CollectionDef(
            4, "Golf", "⛳",
            listOf("golf"),
            listOf("golf"), 0
        ),
        CollectionDef(
            5, "NFL", "🏈",
            listOf("nfl"),
            listOf("nfl"), 0
        ),
        CollectionDef(
            6, "NBA", "🏀",
            listOf("nba", "basketball"),
            listOf("nba"), 0
        ),
        CollectionDef(
            7, "Baseball", "⚾",
            listOf("mlb", "baseball"),
            listOf("mlb"), 0
        ),
        CollectionDef(
            8, "Soccer", "⚽",
            listOf("soccer", "futbol"),
            listOf("soccer"), 0
        ),
        CollectionDef(
            9, "Course auto", "🏎️",
            listOf("f1", "nascar", "racing"),
            listOf("f1", "nascar"), 0
        ),
        CollectionDef(
            10, "Tennis", "🎾",
            listOf("tennis"),
            listOf("tennis"), 0
        )
    )

    /**
     * Quebec defaults (T-110): every "CA FR:" channel by its prefix, the station names for the
     * French "CA:" copies, "CA EN:" copies excluded. In the category: the "CA| … FR" groups,
     * but never a US / UK group or a pay-per-view group ("series" alone pulled in 86 US/UK
     * series channels, the group word "fr" 6 separator lines).
     */
    private val QC_NAME_KEYWORDS = listOf("^ca fr", "tva", "radio-canada", "ici", "tele-quebec", "noovo", "lcn", "rdi", "rds",
        "canal d", "super ecran", "canal vie", "evasion", "series", "addik", "teletoon", "tele toon", "yoopa",
        "z tele", "prise", "meteo", "historia", "cinepop", "-^ca en")
    private val QC_GROUP_KEYWORDS = listOf("quebec", "fr", "-^us", "-^uk", "-ppv")
    /** Sports Canada (T-110): US / UK groups excluded (US regional Sportsnet channels). */
    private val SPORTS_CA_NAME_KEYWORDS = listOf("rds", "tsn", "sportsnet", "tva sports")
    private val SPORTS_CA_GROUP_KEYWORDS = listOf("ca sports", "-^us", "-^uk")

    /** Earlier shipped keyword sets per default collection id (name keywords to group keywords). */
    private val SHIPPED_KEYWORDS: Map<Int, List<Pair<List<String>, List<String>>>> = mapOf(
        1 to listOf(
            // Before the 8K retune
            listOf("tva", "radio-canada", "tele-quebec", "noovo", "lcn", "rdi", "rds", "canal d") to listOf("quebec"),
            // T-038
            listOf("tva", "radio-canada", "ici", "tele-quebec", "noovo", "lcn", "rdi", "rds", "canal d",
                "super ecran", "canal vie", "evasion", "series", "addik", "teletoon", "tele toon", "yoopa",
                "z tele", "prise", "meteo", "historia") to listOf("quebec", "fr")
        ),
        2 to listOf(
            listOf("rds", "tsn", "sportsnet", "tva sports") to listOf("ca sports")
        )
    )

    /**
     * Upgrade a stored list that only has the first default collection (Quebec, id 1)
     * with the sports collections added later (ids 2+). Lists the user already edited
     * (Quebec deleted, or a collection with id >= 2 present) are left alone.
     * A default collection (Quebec, Sports Canada) still carrying the exact keywords of an
     * earlier release gets the current set (T-038: new provider names; T-110: anchors and
     * exclusions against US/UK false hits). Keywords the user changed are never touched.
     */
    fun migrateDefaults(list: List<CollectionDef>): List<CollectionDef> {
        val defaults = defaultCollections()
        // T-038 keyword refresh, but only for an untouched default list: either the
        // lone stored default (pre-sports installs) or the full default set. A list
        // the user extended, renamed or trimmed stays exactly as it is.
        val isDefaultSet = list.map { it.id } == defaults.map { it.id } &&
            list.zip(defaults).all { (a, b) -> a.id == 1 || (a.name == b.name && a.emoji == b.emoji) }
        var out = list
        val qcAlone = list.size == 1 && list[0].id == 1
        if (qcAlone || isDefaultSet) {
            var changed = false
            val upgraded = out.map { c ->
                val old = SHIPPED_KEYWORDS[c.id] ?: return@map c
                if (old.none { (n, g) -> c.nameKeywords == n && c.groupKeywords == g }) return@map c
                val fresh = defaults.first { it.id == c.id }
                changed = true
                c.copy(nameKeywords = fresh.nameKeywords, groupKeywords = fresh.groupKeywords)
            }
            if (changed) out = upgraded
        }
        if (out.size == 1 && out[0].id == 1) return out + defaults.drop(1)
        return out
    }

    /**
     * Provider groups, Canadian / Quebec groups first (e.g. "CA: Canada FR"):
     * the groups the user watches most, instead of buried after the US groups.
     * "ca" counts only as a whole word ("CA | Sports"), not inside another word.
     */
    fun pinnedFirst(names: List<String>): List<String> {
        val (pinned, rest) = names.partition { g ->
            val f = fold(g)
            "canada" in f || "quebec" in f || "ca" in words(f)
        }
        return pinned + rest
    }

    /** Channels of the collection, in its sort order (name A–Z, or playlist order). Empty without keywords. */
    fun itemsOf(c: CollectionDef, all: List<Item>): List<Item> {
        val nk = parseAll(c.nameKeywords)
        val gk = parseAll(c.groupKeywords)
        if ((nk + gk).none { !it.exclude }) return emptyList()
        val l = all.filter { item -> accepts(words(fold(item.title)), { words(fold(item.group)) }, nk, gk) }
        return if (c.sort == 1) l else l.sortedBy { fold(it.title) }
    }

    // ------------------------------------------------------------------ Fold cache
    // Matching folds every channel title (Normalizer + regex) – on a list of 16,000 channels
    // that blocks the main thread for seconds at guide open, until Android kills the app.
    // So the folds are built once per list off the main thread, and the guide opens at once
    // (without collections); the collections appear when the scan finishes (T-108: the
    // categories themselves are built off the main thread as well).

    /**
     * Folded words per channel id, folded title for sorting, folded words per provider group – built for one
     * list. T-108: one immutable snapshot swapped in at the end (the guide now reads it off the main thread too,
     * so a rebuild must never clear maps under a running scan), plus the results per collection for that list.
     */
    private class FoldCache(
        val list: List<Item>,
        val titleWords: Map<String, List<String>>,
        val titleFolded: Map<String, String>,
        val groupWords: Map<String, List<String>>
    ) {
        /** Collection results when matched against the whole [list] (the usual case: no "guide only" filter). */
        val results = java.util.concurrent.ConcurrentHashMap<CollectionDef, List<Item>>()
    }

    @Volatile private var cache: FoldCache? = null

    /** True when the fold cache was built for this exact list. */
    fun cacheReady(all: List<Item>): Boolean = cache?.list === all

    /** Build the fold cache for [all]. Heavy: run off the main thread. Safe to call again. */
    fun buildCache(all: List<Item>) {
        if (cache?.list === all) return
        val tw = HashMap<String, List<String>>(all.size)
        val tf = HashMap<String, String>(all.size)
        val gw = HashMap<String, List<String>>()
        for (it in all) {
            val f = fold(it.title)
            tw[it.id] = words(f)
            tf[it.id] = f
            if (!gw.containsKey(it.group)) gw[it.group] = words(fold(it.group))
        }
        cache = FoldCache(all, tw, tf, gw)
    }

    /**
     * Channels of the collection, using the fold cache ([buildCache] first).
     * Empty when the cache is not ready for [all]: the guide opens without the
     * collections first, they appear once the background scan finishes.
     * Matching all of [all] is remembered per collection until the list changes (T-108).
     */
    fun itemsOfCached(c: CollectionDef, items: List<Item>, all: List<Item>): List<Item> {
        val fc = cache
        if (fc == null || fc.list !== all) return emptyList()
        if (items === all) fc.results[c]?.let { return it }
        val nk = parseAll(c.nameKeywords)
        val gk = parseAll(c.groupKeywords)
        if ((nk + gk).none { !it.exclude }) return emptyList()
        val l = items.filter { item ->
            val nw = fc.titleWords[item.id] ?: return@filter false
            accepts(nw, { fc.groupWords[item.group] }, nk, gk)
        }
        val out = if (c.sort == 1) l else l.sortedBy { fc.titleFolded[it.id] ?: "" }
        if (items === all) fc.results[c] = out
        return out
    }

    /** Text form: one line per collection "id TAB emoji TAB name TAB nameKw,nameKw TAB groupKw,groupKw TAB sort". */
    fun encode(list: List<CollectionDef>): String = list.joinToString("\n") {
        "${it.id}\t${cleanEmoji(it.emoji)}\t${cleanName(it.name)}\t${it.nameKeywords.joinToString(",")}\t${it.groupKeywords.joinToString(",")}\t${it.sort}"
    }

    fun decode(s: String?): List<CollectionDef> {
        if (s.isNullOrBlank()) return emptyList()
        return s.split('\n').mapNotNull { line ->
            val p = line.split('\t')
            if (p.size != 6) return@mapNotNull null
            val id = p[0].toIntOrNull() ?: return@mapNotNull null
            CollectionDef(id, cleanName(p[2]), cleanEmoji(p[1]), cleanKeywords(p[3]), cleanKeywords(p[4]), p[5].toIntOrNull()?.coerceIn(0, 1) ?: 0)
        }
    }
}

/** Keyword collections of the TV guide (per profile). Logic in [GuideCollectionLogic]. */
object GuideCollections {
    val list = mutableStateListOf<CollectionDef>()
    /** Changes with every switch (trigger to rebuild the guide categories). */
    var version by mutableIntStateOf(0)
        private set

    /** Rebuild trigger for the guide categories (e.g. when the fold cache is ready). */
    fun touch() {
        version++
    }
    private var inited = false
    private fun prefs(c: Context) = Profiles.sp(c, "ipvio_guidecoll")

    fun init(c: Context) {
        if (inited) return
        inited = true
        val p = prefs(c)
        // First run only (no key yet): one collection to start with. Deleting every collection stays deleted.
        if (!p.contains("l")) {
            list.addAll(GuideCollectionLogic.defaultCollections())
            save(c)
        } else {
            val stored = GuideCollectionLogic.decode(p.getString("l", null))
            val migrated = GuideCollectionLogic.migrateDefaults(stored)
            list.addAll(migrated)
            if (migrated !== stored) save(c)
        }
    }

    private fun save(c: Context) {
        prefs(c).edit().putString("l", GuideCollectionLogic.encode(list.toList())).apply()
        version++
    }

    /** New collection; returns the new ID. */
    fun create(c: Context, def: CollectionDef): Int {
        init(c)
        val id = (list.maxOfOrNull { it.id } ?: 0) + 1
        list.add(def.copy(id = id))
        save(c)
        return id
    }

    fun update(c: Context, def: CollectionDef) {
        init(c)
        val i = list.indexOfFirst { it.id == def.id }
        if (i < 0) return
        list[i] = def
        save(c)
    }

    fun delete(c: Context, id: Int) {
        init(c)
        if (list.removeAll { it.id == id }) save(c)
    }
}
