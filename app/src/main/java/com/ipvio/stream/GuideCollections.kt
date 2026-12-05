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
 * "canal d" matches "Canal D"). Logic in [GuideCollectionLogic] (without Android, testable).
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
    const val MAX_KEYWORDS = 200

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

    /**
     * [keywordWords] match the text words when they appear in order, the first one as a word start:
     * "rds" matches "RDS 2", "canal d" matches "Canal D", neither matches "Jailbirds".
     */
    fun matchesKeyword(textWords: List<String>, keywordWords: List<String>): Boolean {
        if (keywordWords.isEmpty()) return false
        for (i in textWords.indices) {
            if (!textWords[i].startsWith(keywordWords[0])) continue
            var ok = true
            for (j in 1 until keywordWords.size) {
                if (i + j >= textWords.size || textWords[i + j] != keywordWords[j]) { ok = false; break }
            }
            if (ok) return true
        }
        return false
    }

    /** The collections a fresh install starts with: Quebec channels, then the sports ones. */
    fun defaultCollections(): List<CollectionDef> = listOf(
        CollectionDef(
            1, "Postes québécois", "⚜",
            listOf("tva", "radio-canada", "ici", "tele-quebec", "noovo", "lcn", "rdi", "rds", "canal d",
                "super ecran", "canal vie", "evasion", "series", "addik", "teletoon", "tele toon", "yoopa",
                "z tele", "prise", "meteo", "historia"),
            listOf("quebec", "fr"), 0
        ),
        CollectionDef(
            2, "Sports Canada", "🇨🇦",
            listOf("rds", "tsn", "sportsnet", "tva sports"),
            listOf("ca sports"), 0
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

    /** Name keywords of the first default collection as shipped before the 8K provider retune. */
    private val OLD_QC_NAME_KEYWORDS = listOf("tva", "radio-canada", "tele-quebec", "noovo", "lcn", "rdi", "rds", "canal d")
    private val OLD_QC_GROUP_KEYWORDS = listOf("quebec")

    /**
     * Upgrade a stored list that only has the first default collection (Quebec, id 1)
     * with the sports collections added later (ids 2+). Lists the user already edited
     * (Quebec deleted, or a collection with id >= 2 present) are left alone.
     * A Quebec collection still carrying the exact old default keywords gets the retuned
     * keyword set (the new provider names its channels differently: "ICI Télévision",
     * "Super Écran" in a cinema category, French groups without "quebec" in the name).
     */
    fun migrateDefaults(list: List<CollectionDef>): List<CollectionDef> {
        val defaults = defaultCollections()
        // T-038 keyword refresh, but only for an untouched default list: either the
        // lone stored default (pre-sports installs) or the full default set. A list
        // the user extended, renamed or trimmed stays exactly as it is.
        val isDefaultSet = list.map { it.id } == defaults.map { it.id } &&
            list.zip(defaults).all { (a, b) -> a.id == 1 || (a.name == b.name && a.emoji == b.emoji) }
        var out = list
        val qc = out.firstOrNull { it.id == 1 }
        if (qc != null && (list.size == 1 || isDefaultSet) &&
            qc.nameKeywords == OLD_QC_NAME_KEYWORDS && qc.groupKeywords == OLD_QC_GROUP_KEYWORDS) {
            val fresh = defaults.first { it.id == 1 }
            out = out.map { if (it.id == 1) it.copy(nameKeywords = fresh.nameKeywords, groupKeywords = fresh.groupKeywords) else it }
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
        val nk = c.nameKeywords.map { words(fold(it)) }.filter { it.isNotEmpty() }
        val gk = c.groupKeywords.map { words(fold(it)) }.filter { it.isNotEmpty() }
        if (nk.isEmpty() && gk.isEmpty()) return emptyList()
        val l = all.filter { item ->
            val nw = words(fold(item.title))
            if (nk.any { matchesKeyword(nw, it) }) return@filter true
            if (gk.isEmpty()) return@filter false
            val gw = words(fold(item.group))
            gk.any { matchesKeyword(gw, it) }
        }
        return if (c.sort == 1) l else l.sortedBy { fold(it.title) }
    }

    // ------------------------------------------------------------------ Fold cache
    // Matching folds every channel title (Normalizer + regex) – on a list of 16,000 channels
    // that blocks the main thread for seconds at guide open, until Android kills the app.
    // So the folds are built once per list off the main thread, and the guide opens at once
    // (without collections); the collections appear when the scan finishes.

    /** Folded words per channel id, folded title for sorting, folded words per provider group. */
    private var cacheList: List<Item>? = null
    private val titleWords = HashMap<String, List<String>>()
    private val titleFolded = HashMap<String, String>()
    private val groupWords = HashMap<String, List<String>>()

    /** True when the fold cache was built for this exact list. */
    fun cacheReady(all: List<Item>): Boolean = cacheList === all

    /** Build the fold cache for [all]. Heavy: run off the main thread. Safe to call again. */
    fun buildCache(all: List<Item>) {
        if (cacheList === all) return
        val tw = HashMap<String, List<String>>(all.size)
        val tf = HashMap<String, String>(all.size)
        val gw = HashMap<String, List<String>>()
        for (it in all) {
            val f = fold(it.title)
            tw[it.id] = words(f)
            tf[it.id] = f
            if (!gw.containsKey(it.group)) gw[it.group] = words(fold(it.group))
        }
        titleWords.clear(); titleWords.putAll(tw)
        titleFolded.clear(); titleFolded.putAll(tf)
        groupWords.clear(); groupWords.putAll(gw)
        cacheList = all
    }

    /**
     * Channels of the collection, using the fold cache ([buildCache] first).
     * Empty when the cache is not ready for [all]: the guide opens without the
     * collections first, they appear once the background scan finishes.
     */
    fun itemsOfCached(c: CollectionDef, items: List<Item>, all: List<Item>): List<Item> {
        if (cacheList !== all) return emptyList()
        val nk = c.nameKeywords.map { words(fold(it)) }.filter { it.isNotEmpty() }
        val gk = c.groupKeywords.map { words(fold(it)) }.filter { it.isNotEmpty() }
        if (nk.isEmpty() && gk.isEmpty()) return emptyList()
        val l = items.filter { item ->
            val nw = titleWords[item.id] ?: return@filter false
            if (nk.any { matchesKeyword(nw, it) }) return@filter true
            if (gk.isEmpty()) return@filter false
            val gw = groupWords[item.group] ?: return@filter false
            gk.any { matchesKeyword(gw, it) }
        }
        return if (c.sort == 1) l else l.sortedBy { titleFolded[it.id] ?: "" }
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
