package com.ipvio.stream

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.LongState
import androidx.compose.runtime.snapshots.Snapshot
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shortly after closing a selection window in the guide (Back) do not perform another back step. */
object GuideBack {
    @Volatile var mutedUntil = 0L
    /** Back step of the open guide (the player intercepts the Back key first and calls this). */
    var handler: (() -> Unit)? = null
}

/** Remembers the view of the TV guide (zoom, row height, past shows, guide-only channels). */
object GuidePrefs {
    // Default (round 14, user's wish): zoom "Large", row height "Compact"
    var zoom by mutableIntStateOf(2)
    var rowSize by mutableIntStateOf(0)
    var hidePast by mutableStateOf(false)
    /** Only channels with known program data (loaded XMLTV or EPG already fetched once). */
    var onlyWithGuide by mutableStateOf(false)
    private var inited = false

    fun init(c: Context) {
        if (inited) return
        inited = true
        val p = Profiles.sp(c, "ipvio_guide")
        // One-time: new default view (Large / Compact) also for everyone who had already saved
        if (p.getInt("ver", 1) < 2) p.edit().putInt("zoom", 2).putInt("row", 0).putInt("ver", 2).apply()
        zoom = p.getInt("zoom", 2).coerceIn(0, 2)
        rowSize = p.getInt("row", 0).coerceIn(0, 2)
        hidePast = p.getBoolean("past", false)
        onlyWithGuide = p.getBoolean("onlyGuide", false)
    }

    fun save(c: Context) {
        Profiles.sp(c, "ipvio_guide").edit()
            .putInt("zoom", zoom).putInt("row", rowSize).putBoolean("past", hidePast).putBoolean("onlyGuide", onlyWithGuide).apply()
    }
}

@Composable
fun Guide(
    list: List<Item>, curId: String, focus: FocusRequester, onClose: () -> Unit,
    onArchive: (Item, EpgEntry) -> Unit = { _, _ -> },
    /** All channels (for the categories on the left); default = only the passed list. */
    all: List<Item> = list,
    /** Channel chosen from another category: continue switching with this list. */
    onPickIn: ((Item, List<Item>) -> Unit)? = null,
    onPick: (Item) -> Unit
) {
    val ctx = LocalContext.current
    GuidePrefs.init(ctx)
    GuideCollections.init(ctx)
    // Keyword matching folds every channel title: build that cache off the main thread.
    // The guide opens at once (without collections); they appear when the scan finishes.
    LaunchedEffect(all) {
        withContext(Dispatchers.Default) { GuideCollectionLogic.buildCache(all) }
        GuideCollections.touch()
    }
    val openedAt = remember { System.currentTimeMillis() / 1000 }
    val base = (openedAt - 1800) - ((openedAt - 1800) % 1800)
    // Channels with archive (catchup): this many days can be scrolled back
    val pastDays = remember(list, Catchup.version) { Catchup.maxDays(list) }
    val minStart = base - pastDays * 86400L
    // "Now" moves along: the highlight and the state of the shows are updated every 30 s
    // T-028: the rows get the state object, not the value: a new "now" redraws the progress and the now line, and recomposes
    // only the shows whose state changes (upcoming → now → past), instead of every visible row every 30 s
    val nowState = remember { mutableLongStateOf(openedAt) }
    var nowSec by nowState
    LaunchedEffect(Unit) { while (true) { delay(30_000); nowSec = System.currentTimeMillis() / 1000 } }
    // dp per minute: "Small" shows a good 3 hours at once, "Medium" a good 2 hours
    val zooms = listOf(3.5f, 5f, 8f)
    val zoomNames = listOf("Klein", "Mittel", "Groß")
    val rowNames = listOf("Kompakt", "Normal", "Groß")
    val rowHeights = listOf(54, 66, 82)
    val dpm = zooms[GuidePrefs.zoom]
    val rowH = rowHeights[GuidePrefs.rowSize]
    val maxSpan = 2880L * 60
    var viewMin by remember { mutableIntStateOf(150) }
    var winStart by remember { mutableLongStateOf(base) }
    var infoE by remember { mutableStateOf<EpgEntry?>(null) }
    var infoItem by remember { mutableStateOf<Item?>(null) }
    var inBlock by remember { mutableStateOf(false) }
    var inCats by remember { mutableStateOf(false) }
    var rowReq by remember { mutableStateOf<FocusRequester?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showCollections by remember { mutableStateOf(false) }
    // Categories on the left (as in the design): current list, all channels, favorites, own lists, collections, provider groups
    // T-108: building the categories scans the whole channel list (guide filter, 10 collections, groups) – on the
    // Fire TV Stick that froze the guide 2–3 times per open (again when the fold cache and the EPG finished).
    // It now runs off the main thread on snapshot copies; the guide opens at once with the current list.
    val quickCats = remember(list, all) {
        if (list.size != all.size && list.isNotEmpty()) listOf(GuideCat("Aktuelle Liste", list, AIcon.Play), GuideCat("Alle Sender", all, AIcon.Grid))
        else listOf(GuideCat("Alle Sender", all, AIcon.Grid))
    }
    val onlyGuide = GuidePrefs.onlyWithGuide
    val favIds = Library.favs.toList()
    val ownLists = ChannelLists.lists.toList()
    val colls = GuideCollections.list.toList()
    val cats by produceState(quickCats, list, all, favIds, ownLists, colls, GuideCollections.version, onlyGuide, Xmltv.channelCount) {
        value = withContext(Dispatchers.Default) { guideCategories(list, all, onlyGuide, favIds, ownLists, colls, ::hasGuide) }
    }
    var catIdx by remember { mutableIntStateOf(0) }
    // T-108: the chosen category follows its name when the list is rebuilt (indices move when e.g. favorites appear)
    var catName by remember { mutableStateOf<String?>(null) }
    var catPicked by remember { mutableStateOf(false) }
    LaunchedEffect(cats) {
        val c = cats
        if (c === quickCats) return@LaunchedEffect
        val n = catName
        val i = when {
            // Smart default: zapping in all channels, open on the collection (else the provider group) of the
            // current channel instead of all 18,000 channels – until the user picks a category himself
            !catPicked && list.size == all.size -> guideDefaultCategory(c, curId)
            n != null -> c.indexOfFirst { it.name == n }
            else -> -1
        }
        val moved = i >= 0 && i != catIdx
        if (i >= 0) catIdx = i
        catName = c.getOrNull(catIdx)?.name
        // The grid was rebuilt under the focused row: give the focus back to the current channel
        if (moved && !inCats) repeat(10) { if (runCatching { focus.requestFocus() }.isSuccess) return@LaunchedEffect; delay(50) }
    }
    /** The user chose category [i]: keep it by name across rebuilds, no smart default any more. */
    fun pickCat(i: Int) {
        catIdx = i
        catName = cats.getOrNull(i)?.name
        catPicked = true
    }
    val shown = cats.getOrNull(catIdx)?.items ?: list
    val catReq = remember { FocusRequester() }
    // T-028: a focus step in the categories no longer switches the grid (each switch rebuilt the rows and started loading their
    // program). The grid follows after a short rest and never while Up/Down is held; OK switches at once.
    var catHover by remember { mutableIntStateOf(-1) }
    LaunchedEffect(catHover) {
        val h = catHover
        if (h < 0 || h == catIdx) return@LaunchedEffect
        delay(ChannelMenuLogic.PREVIEW_DELAY_MS)
        while (LiveHold.active()) delay(80)
        pickCat(h)
    }
    val catScope = rememberCoroutineScope()
    val catLs = rememberLazyListState()
    // Channel numbers: the same as Live TV and the channel menu (Bell numbers with the Québec order, T-029)
    val numOf by produceState(emptyMap<String, Int>(), all) {
        value = withContext(Dispatchers.Default) { QcOrder.numbers(all) }
    }
    // T-108: once per category / channel, not on every recomposition (each time shift recomposes the guide)
    val idx = remember(shown, curId) { shown.indexOfFirst { it.id == curId }.coerceAtLeast(0) }
    val ls = key(catIdx) { rememberLazyListState(maxOf(idx - 1, 0)) }
    // Row with the focus (-1 = none yet) and the first/last row requesters for the Up/Down wrap-around (#107)
    var focusedIdx by remember { mutableIntStateOf(-1) }
    val wrapStartReq = remember { FocusRequester() }
    val wrapEndReq = remember { FocusRequester() }

    // Preload program data: first the channels around the current one, 8 at a time.
    // T-108: only the ~2 screens around the current channel (no sort over the whole category on the main thread),
    // and only channels the loaded XMLTV guide does not already cover (each fetch downloads the whole table).
    LaunchedEffect(shown) {
        val order = GuideGridLogic.preloadOrder(shown.size, idx, GuideGridLogic.PRELOAD_RADIUS).map { shown[it] }.filter { !Xmltv.hasItem(it) }
        for (chunk in order.chunked(8)) {
            // No preloading while Up/Down is held: network and parsing would compete with scrolling
            while (LiveHold.active()) delay(150)
            coroutineScope { chunk.map { async { EpgFull.get(it) } }.awaitAll() }
        }
    }

    fun shiftFor(e: EpgEntry) {
        val center = e.start + minOf(e.end - e.start, viewMin * 60L) / 2
        winStart = (center - viewMin * 30L).coerceIn(minStart, base + maxSpan - viewMin * 60L)
    }

    fun jumpNow() {
        winStart = (nowSec - 20 * 60L).coerceIn(minStart, base + maxSpan - viewMin * 60L)
        runCatching { focus.requestFocus() }
    }

    // Focus on a channel cell: info and time window follow only after a short pause. Each shift moves the whole grid and
    // recomposes every visible row; while Down is held this happened on every step. Written only, read in the flow below.
    val rowFocus = remember { mutableStateOf<Pair<EpgEntry?, Item>?>(null) }
    val jumpScope = rememberCoroutineScope()
    // T-124 (Bell-style column navigation): every row registers its blocks (holes filled) and their focus
    // requesters here, so Up/Down can land on the show of the next row that covers the same moment.
    // The anchor is the start of the show the vertical run began on — kept across consecutive Up/Down
    // presses, reset by any horizontal move or cell focus, so the column cannot drift sideways.
    val rowEntriesReg = remember { HashMap<Int, List<EpgEntry>>() }
    val rowBlocksReg = remember { HashMap<Int, Map<Long, FocusRequester>>() }
    val rowCellsReg = remember { HashMap<Int, FocusRequester>() }
    var navAnchor by remember { mutableStateOf<Long?>(null) }
    val navFlags = remember { object { var fromVertical = false } }
    LaunchedEffect(catIdx) { rowEntriesReg.clear(); rowBlocksReg.clear(); rowCellsReg.clear(); navAnchor = null }
    val shiftLatest by androidx.compose.runtime.rememberUpdatedState<(EpgEntry) -> Unit> { e -> shiftFor(e) }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { rowFocus.value }.collectLatest { p ->
            if (p == null) return@collectLatest
            delay(120)
            while (LiveHold.active()) delay(80)
            infoE = p.first; infoItem = p.second
            p.first?.let { shiftLatest(it) }
        }
    }
    // T-118: the detail panel opens on the current channel's running show — before, it showed the empty
    // hint text until the first focus rest, because the focused row's entries were not loaded yet
    LaunchedEffect(curId) {
        if (infoE != null) return@LaunchedEffect
        val item = (list + all).firstOrNull { it.id == curId } ?: return@LaunchedEffect
        val entries = EpgFull.get(item)
        if (infoE == null) {
            infoItem = item
            if (entries.isNotEmpty()) infoE = Epg.current(entries)
        }
    }

    // Back (user's wish, round 14): in the shows → to the channel of this row (whose program you are looking at);
    // in the channel column → to the chosen category; in the categories → close (Left there as well).
    // The player intercepts the Back key and calls this step via GuideBack.handler (before, it closed the guide immediately).
    val backStep by androidx.compose.runtime.rememberUpdatedState<() -> Unit> {
        if (System.currentTimeMillis() >= GuideBack.mutedUntil) when {
            showCollections -> showCollections = false
            inBlock -> {
                val r = rowReq
                if (r == null || !runCatching { r.requestFocus() }.isSuccess) { if (!runCatching { catReq.requestFocus() }.isSuccess) onClose() }
            }
            !inCats -> if (!runCatching { catReq.requestFocus() }.isSuccess) onClose()
            else -> onClose()
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        GuideBack.handler = { backStep() }
        onDispose { GuideBack.handler = null }
    }
    LaunchedEffect(GuidePrefs.zoom) { infoE?.let { shiftFor(it) } }

    if (showSearch) GuideSearchDialog(
        all,
        onPick = { ch -> showSearch = false; val p = onPickIn; if (p != null) p(ch, all) else onPick(ch) },
        onClose = { showSearch = false; GuideBack.mutedUntil = System.currentTimeMillis() + 400 }
    )
    if (showCollections) CollectionEditor(onClose = { showCollections = false })
    // Top: header + selected show. Below: categories and program grid across the full width – so several
    // hours are visible at once. T-121: the guide lies OVER the fullscreen picture (PlayerScreen no longer
    // shrinks it) — one even veil, no PiP hole.
    Column(
        Modifier.fillMaxSize()
            .drawBehind { drawRect(Color(0xFF05070C).copy(alpha = 0.35f)) }
            .padding(start = 24.dp, top = 14.dp, bottom = 10.dp, end = 24.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(238.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(end = 20.dp)) {
                // Header: title, date and time, Now and View
                Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MenuIcon(3, Accent1, Modifier.size(30.dp))
                    Column(Modifier.weight(1f)) {
                        Text("TV-Guide", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Live TV · Jetzt und in den nächsten Stunden", color = Muted, fontSize = 13.sp, maxLines = 1)
                    }
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(Color(0x1FFFFFFF)).border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(raw = true, text = dayLabel(nowSec), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Box(Modifier.width(1.dp).height(14.dp).background(Color(0x44FFFFFF)))
                        Text(raw = true, text = hhmm(nowSec), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, style = TNUM)
                    }
                    SmallPill("Suche", icon = AIcon.Edit) { showSearch = true }
                    SmallPill("Jetzt", icon = AIcon.Dot) { jumpNow() }
                    Box {
                        SmallPill("", icon = AIcon.Gear) { showSettings = true }
                        if (showSettings) {
                            val first = remember { FocusRequester() }
                            LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
                            Popup(
                                alignment = Alignment.TopStart, offset = IntOffset(0, 80),
                                onDismissRequest = { showSettings = false }, properties = PopupProperties(focusable = true)
                            ) {
                                Column(
                                    Modifier.width(380.dp).clip(RoundedCornerShape(DS.RadiusL)).background(Tok.GlassStrong).padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("TV-Guide – Ansicht", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("Zoom", color = Color.White, fontSize = 15.sp)
                                        SmallPill(zoomNames[GuidePrefs.zoom], Modifier.focusRequester(first)) { GuidePrefs.zoom = (GuidePrefs.zoom + 1) % 3; GuidePrefs.save(ctx) }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("Zeilenhöhe", color = Color.White, fontSize = 15.sp)
                                        SmallPill(rowNames[GuidePrefs.rowSize]) { GuidePrefs.rowSize = (GuidePrefs.rowSize + 1) % 3; GuidePrefs.save(ctx) }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("Vergangene Sendungen", color = Color.White, fontSize = 15.sp)
                                        SmallPill(if (GuidePrefs.hidePast) "Ausblenden" else "Abdunkeln") { GuidePrefs.hidePast = !GuidePrefs.hidePast; GuidePrefs.save(ctx) }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("Nur Sender mit Programm", color = Color.White, fontSize = 15.sp)
                                        SmallPill(if (GuidePrefs.onlyWithGuide) "Ein" else "Aus") { GuidePrefs.onlyWithGuide = !GuidePrefs.onlyWithGuide; GuidePrefs.save(ctx) }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("Sammlungen", color = Color.White, fontSize = 15.sp)
                                        SmallPill("Verwalten") { showSettings = false; showCollections = true }
                                    }
                                    Text("Zurück: Sendung, Sender, Kategorie, dann schließen", color = Muted, fontSize = 13.sp)
                                    Text("Jetzt ${hhmm(nowSec)} · Zeitzone ${epgZone().id} (änderbar unter Einstellungen > Sprache & Region)", color = Muted, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
                GuideDetailPanel(infoE, infoItem, nowSec, Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp))
            }
            Spacer(Modifier.width(400.dp))
        }
        Row(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
            // Categories
            // T-117 (maintainer's G2 design): the categories are an icon rail in a glass pill, as in the quick guide
            // T-119: same pill, same circles as the other two menus (DockGlass / DockCircle)
            LazyColumn(
                Modifier.width(40.dp).fillMaxHeight().clip(RoundedCornerShape(28.dp)).background(DockGlass).border(1.dp, DockGlassBorder, RoundedCornerShape(28.dp)).liveHoldThrottle()
                    // Right = into the grid of the focused category, also when its preview has not started yet
                    .onPreviewKeyEvent { ev ->
                        val h = catHover
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionRight && h >= 0 && h != catIdx) {
                            catHover = -1
                            pickCat(h)
                            catScope.launch { repeat(10) { if (runCatching { focus.requestFocus() }.isSuccess) return@launch; delay(50) } }
                            true
                        } else false
                    },
                state = catLs,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(cats) { ci, c ->
                    GuideRailCat(c, ci == catIdx, if (ci == catIdx) Modifier.focusRequester(catReq) else Modifier,
                        onFocus = { inCats = true; inBlock = false; catHover = ci; catScope.launch { holdJump(catLs, ci) } }, onLeft = onClose) {
                        // OK: this category at once, then into the grid (its rows need a frame or two before they take the focus)
                        catHover = -1
                        pickCat(ci)
                        catScope.launch { repeat(10) { if (runCatching { focus.requestFocus() }.isSuccess) return@launch; delay(50) } }
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 8.dp, vertical = 6.dp)) {
                val vm = ((maxWidth - GUIDE_CELL_W).value / dpm).toInt().coerceAtLeast(40)
                val headerW = (maxWidth - GUIDE_CELL_W).value
                SideEffect { if (viewMin != vm) viewMin = vm }
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(raw = true, text = cats.getOrNull(catIdx)?.name?.let { Lang.tr(it) } ?: "", color = Muted, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(GUIDE_CELL_W).padding(start = 6.dp))
                        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                            // only the visible time marks (with archive the grid reaches days back)
                            var t = maxOf(minStart, winStart - winStart % 1800 - 3600)
                            val tEnd = minOf(base + maxSpan, winStart + viewMin * 60L + 3600)
                            while (t < tEnd) {
                                val x = (t - winStart) / 60f * dpm
                                val isDay = SettingsLogic.isMidnight(t, epgZone())
                                // T-028: only marks that fit completely (before, the first and last mark were cut in half at the edges)
                                if (GuideGridLogic.labelFits(x, if (isDay) GuideGridLogic.DAY_LABEL_W else GuideGridLogic.TIME_LABEL_W, headerW)) {
                                    val label = if (isDay) dayLabel(t) else hhmm(t)
                                    val full = isDay || t % 3600L == 0L
                                    Box(Modifier.offset(x = x.dp).width(1.dp).height(if (full) 10.dp else 6.dp).background(if (full) DS.Overlay4 else DS.Overlay2).align(Alignment.BottomStart))
                                    Text(
                                        raw = true, text = label, color = if (isDay) Accent2 else if (full) Tok.TextMid else Muted, fontSize = 13.sp,
                                        fontWeight = if (full) FontWeight.Bold else FontWeight.Medium, style = TNUM, maxLines = 1,
                                        modifier = Modifier.offset(x = (x + 5f).dp).align(Alignment.CenterStart)
                                    )
                                }
                                t += 1800
                            }
                            val nx = (nowSec - winStart) / 60f * dpm
                            if (nx > 0f && nx < viewMin * dpm) Box(Modifier.offset(x = (nx - 4f).dp).size(8.dp).clip(RoundedCornerShape(50)).background(Accent2).align(Alignment.BottomStart))
                        }
                    }
                    if (shown.isEmpty()) Text("Keine Sender", color = Muted, fontSize = 15.sp, modifier = Modifier.padding(16.dp))
                    // Up on the first channel jumps to the last one, Down on the last to the first (#107). Only on a
                    // fresh key press: a held key keeps scrolling normally and does not spin around the list.
                    fun wrapTo(target: Int) {
                        jumpScope.launch {
                            ls.scrollToItem(target)
                            val req = if (target == idx) focus else if (target == shown.lastIndex) wrapEndReq else wrapStartReq
                            // The target row is composed after the scroll; retry briefly until its focus requester is attached
                            repeat(20) {
                                if (runCatching { req.requestFocus() }.isSuccess) return@launch
                                delay(30)
                            }
                        }
                    }
                    // T-124: one column step — the show of the row above/below covering the anchor moment
                    // (the wrap at the list ends stays with the LazyColumn handler above, as before)
                    fun moveVertical(fromEntry: EpgEntry, down: Boolean) {
                        val anchor = navAnchor ?: fromEntry.start
                        navAnchor = anchor
                        val targetRow = focusedIdx + if (down) 1 else -1
                        if (targetRow !in shown.indices) return
                        jumpScope.launch {
                            if (targetRow !in ls.layoutInfo.visibleItemsInfo.map { it.index }) ls.scrollToItem(targetRow)
                            repeat(30) {
                                val es = rowEntriesReg[targetRow]
                                val t = if (es != null) GuideNavLogic.verticalTarget(es, anchor, { it.start }, { it.end }) else null
                                val req = if (t != null) rowBlocksReg[targetRow]?.get(t.start) else rowCellsReg[targetRow]
                                if (req != null) {
                                    // The flag goes up BEFORE the request: the focus callback can fire inside it,
                                    // and it must see that this focus came from a vertical move (anchor kept)
                                    navFlags.fromVertical = true
                                    if (runCatching { req.requestFocus() }.isSuccess) {
                                        if (t != null) shiftFor(t)
                                        return@launch
                                    }
                                    navFlags.fromVertical = false
                                }
                                delay(30)
                            }
                        }
                    }
                    LazyColumn(
                        state = ls,
                        // Held Up/Down: at most ~9 steps per second (as in the Live TV list), and rows wait with loading
                        modifier = Modifier.weight(1f).onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && (e.key == Key.DirectionDown || e.key == Key.DirectionUp) && e.nativeKeyEvent.repeatCount == 0) {
                                val target = GuideWrapLogic.wrapTarget(focusedIdx, shown.size, e.key == Key.DirectionDown)
                                if (target != null) { wrapTo(target); return@onPreviewKeyEvent true }
                            }
                            if (e.type == KeyEventType.KeyDown && (e.key == Key.DirectionDown || e.key == Key.DirectionUp) && e.nativeKeyEvent.repeatCount > 0) {
                                val now = android.os.SystemClock.uptimeMillis()
                                LiveHold.lastRepeat = now
                                if (now - LiveHold.lastStep < 110) true else { LiveHold.lastStep = now; false }
                            } else false
                        }
                            .drawWithContent {
                                drawContent()
                                val x = GUIDE_CELL_W.toPx() + ((nowState.longValue - winStart) / 60f * dpm).dp.toPx()
                                if (x >= GUIDE_CELL_W.toPx() && x <= size.width) {
                                    drawRect(Accent1.copy(alpha = 0.9f), topLeft = Offset(x - 1.dp.toPx(), 0f), size = Size(2.dp.toPx(), size.height))
                                }
                            }
                    ) {
                        itemsIndexed(shown) { i, ch ->
                            // Focus target of the current channel; the first and last row get their own requesters for the wrap
                            val ownReq = remember { FocusRequester() }
                            val cellReq = when {
                                i == idx -> focus
                                i == shown.lastIndex -> wrapEndReq
                                i == 0 -> wrapStartReq
                                else -> ownReq
                            }
                            SideEffect { rowCellsReg[i] = cellReq }
                            GuideRow(
                                ch, numOf[ch.id] ?: -1, ch.id == curId, { winStart }, viewMin, dpm, nowState, rowH.dp, GuidePrefs.hidePast, cellReq,
                                onInfo = { e ->
                                    infoItem = ch
                                    // T-124: a hole filler shows the channel itself in the detail panel (as a channel
                                    // without program data); the time anchor survives vertical moves only
                                    if (e == null || e.filler) {
                                        infoE = null
                                        if (navFlags.fromVertical) navFlags.fromVertical = false
                                    } else {
                                        infoE = e
                                        if (navFlags.fromVertical) navFlags.fromVertical = false else navAnchor = e.start
                                    }
                                },
                                onShift = { e -> shiftFor(e) },
                                onRowFocus = { e -> navAnchor = null; rowFocus.value = e to ch; jumpScope.launch { holdJump(ls, i) } },
                                onRowHasFocus = { focusedIdx = i },
                                onBlock = { inB, r -> inBlock = inB; inCats = false; rowReq = r; if (inB) rowFocus.value = null },
                                // Left from the channel column: to the categories (before: close)
                                onClose = { if (!runCatching { catReq.requestFocus() }.isSuccess) onClose() },
                                onArchive = { e -> onArchive(ch, e) },
                                onPick = { val p = onPickIn; if (p != null) p(ch, shown) else onPick(ch) },
                                onRegister = { es, reqs -> rowEntriesReg[i] = es; rowBlocksReg[i] = reqs },
                                onVertical = { e, down -> moveVertical(e, down) }
                            )
                        }
                    }
                }
            }
        }
        // Key hints
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            GuideHint(null, "Sendungen", AIcon.Left, AIcon.Right)
            GuideHint(null, "Sender", AIcon.Up, AIcon.Down)
            // What OK does on the selected show (before a button in the detail field that was dropped for long texts)
            val okText = guideOkAction(infoE, infoItem, nowSec)
            GuideHint("OK", okText)
            if (pastDays > 0) GuideHint(null, "1 Tag", AIcon.Rewind, AIcon.FastForward)
            GuideHint("Zurück", "Sender, Kategorie, schließen")
        }
}
}

/**
 * Colors of the show fields. T-028 had them fully opaque (a widened focused field must not show its
 * neighbours through); T-118 (maintainer's G2 redo): the focused field is an opaque white pill now, so the
 * resting fields can be glass over the picture again, as in the design.
 */
private val BlockBase = Color(0xC41B2130)
private val BlockPast = Color(0xA6131722)
private val BlockLine = Color(0x2EFFFFFF)

/** Width of the channel column of the grid (number, logo, name). */
private val GUIDE_CELL_W = 224.dp

/** A category on the left in the TV guide. */
class GuideCat(val name: String, val items: List<Item>, val icon: AIcon?)

/**
 * Channel with known program data: loaded XMLTV (by tvg-id or, T-109, by its matched name), or EPG already
 * fetched once (Xtream cache). Before T-109 only the tvg-id counted: name-matched channels vanished with "guide only".
 */
fun hasGuide(it: Item): Boolean = Xmltv.hasItem(it) || EpgFull.peek(it) != null

/** T-108 smart default: the collection / own list, else the provider group of [curId] ([GuideGridLogic.defaultCategory]). */
fun guideDefaultCategory(cats: List<GuideCat>, curId: String): Int =
    GuideGridLogic.defaultCategory(cats, { it.icon == AIcon.Lists }, { it.icon == null }, { c -> c.items.any { it.id == curId } })

/** Categories for the TV guide from the current settings (favorites, own lists, collections, guide filter). */
fun guideCategories(list: List<Item>, all: List<Item>): List<GuideCat> =
    guideCategories(list, all, GuidePrefs.onlyWithGuide, Library.favs.toList(), ChannelLists.lists.toList(), GuideCollections.list.toList(), ::hasGuide)

/**
 * Categories for the TV guide: current list, all channels, favorites, own lists, keyword collections, groups.
 * T-108: works only on its arguments (snapshot copies), so the guide can build it off the main thread.
 */
fun guideCategories(
    list: List<Item>, all: List<Item>, onlyGuide: Boolean, favIds: List<String>, lists: List<ChList>,
    colls: List<CollectionDef>, has: (Item) -> Boolean
): List<GuideCat> {
    val out = ArrayList<GuideCat>()
    // "Guide only": every category shows only channels with known program data (empty rows disappear)
    val allF = if (onlyGuide) all.filter(has) else all
    val listF = if (onlyGuide) list.filter(has) else list
    if (listF.size != allF.size && listF.isNotEmpty()) out.add(GuideCat("Aktuelle Liste", listF, AIcon.Play))
    out.add(GuideCat("Alle Sender", allF, AIcon.Grid))
    val byId = allF.associateBy { it.id }
    val favs = favIds.mapNotNull { byId[it] }
    if (favs.isNotEmpty()) out.add(GuideCat("Favoriten", favs, AIcon.Star))
    for (l in lists) {
        val items = l.ids.mapNotNull { byId[it] }
        if (items.isNotEmpty()) out.add(GuideCat(l.name, items, AIcon.Lists))
    }
    // Keyword collections (own sauce): channels matched by words in the name or the provider category.
    // Cached folds: the first guide open shows no collections yet (cache still building),
    // they appear once the background scan finishes (see the LaunchedEffect in Guide).
    for (c in colls) {
        val items = GuideCollectionLogic.itemsOfCached(c, allF, all)
        if (items.isNotEmpty()) out.add(GuideCat("${c.emoji} ${c.name}".trim(), items, AIcon.Lists))
    }
    val groups = LinkedHashMap<String, ArrayList<Item>>()
    for (it in allF) groups.getOrPut(it.group) { ArrayList() }.add(it)
    // Canadian / Quebec groups first (e.g. "CA: Canada FR"), the rest in provider order
    if (groups.size > 1) for (g in GuideCollectionLogic.pinnedFirst(groups.keys.toList())) out.add(GuideCat(g, groups.getValue(g), null))
    return out
}

@Composable
private fun GuideCatRow(c: GuideCat, selected: Boolean, modifier: Modifier, onFocus: () -> Unit, onLeft: () -> Unit, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(DS.RadiusS)
    // T-028: fixed height, light glass with a frame in the highlight color on focus, a short bar on the chosen category
    Row(
        modifier.fillMaxWidth().height(42.dp).clip(shape)
            .background(if (f) Color(0x2EFFFFFF) else if (selected) Color(0x12FFFFFF) else Color.Transparent)
            .then(if (f) Modifier.border(2.dp, Accent1, shape) else Modifier)
            .onFocusChanged { f = it.isFocused; if (it.isFocused) onFocus() }
            // Left in the categories: close the guide (like Back)
            .onPreviewKeyEvent { ev -> if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) { onLeft(); true } else false }
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.width(3.dp).height(16.dp).clip(RoundedCornerShape(50)).background(if (selected) Accent1 else Color.Transparent))
        if (c.icon != null) AppIcon(c.icon, if (c.icon == AIcon.Star) DS.Gold else if (selected) Accent1 else Muted, size = 15.dp)
        // Provider names stay as they are; the app's own labels are translated
        Text(c.name, color = if (selected || f) Tok.TextHi else Tok.TextMid, fontSize = 14.sp, fontWeight = if (selected || f) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), raw = c.icon == null || c.icon == AIcon.Lists)
        Text(raw = true, text = c.items.size.toString(), color = Muted, fontSize = 12.sp, style = TNUM)
    }
}

/**
 * T-117: one circle of the category rail (G2 design): the category's icon, or its first two letters for
 * provider groups (often a country code: CA, US, UK). White when focused, red when it is the shown category.
 * Same focus / hover / Left behaviour as the rows it replaces.
 */
@Composable
private fun GuideRailCat(c: GuideCat, selected: Boolean, modifier: Modifier, onFocus: () -> Unit, onLeft: () -> Unit, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    val bg = when {
        f -> Color.White
        selected -> Accent1
        else -> DockIdle
    }
    val tint = when {
        f -> Color(0xFF0B0F19)
        selected -> Color.White
        else -> Color.White
    }
    Box(
        modifier.fillMaxWidth()
            .onFocusChanged { f = it.isFocused; if (it.isFocused) onFocus() }
            .onPreviewKeyEvent { ev -> if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) { onLeft(); true } else false }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(DockCircle).clip(RoundedCornerShape(50)).background(bg), contentAlignment = Alignment.Center) {
            // T-118: a collection shows its own emoji (as in the quick guide), not the generic list icon
            val glyph = c.name.takeWhile { !it.isLetterOrDigit() }.trim()
            when {
                glyph.isNotEmpty() -> Text(raw = true, text = glyph, color = tint, fontSize = DockEmoji)
                c.icon != null -> AppIcon(c.icon, tint, size = DockIcon)
                else -> Text(raw = true, text = c.name.filter { it.isLetterOrDigit() }.take(1).uppercase(), color = tint, fontSize = DockEmoji, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun GuideHint(key: String?, text: String, vararg keys: AIcon) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(DS.RadiusXs)).background(Color(0x2EFFFFFF)).padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            if (key != null) Text(key, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 2.dp))
            for (k in keys) AppIcon(k, Color.White, size = 14.dp)
        }
        Text(text, color = Muted, fontSize = 13.sp)
    }
}

/**
 * Manage the keyword collections of the guide (create / edit / delete).
 * Same dialog pattern as NameDialog in LiveTab: full-screen scrim, centered card.
 * Back closes the whole editor without saving (see the back step in Guide).
 */
@Composable
private fun CollectionEditor(onClose: () -> Unit) {
    val ctx = LocalContext.current
    GuideCollections.init(ctx)
    var editing by remember { mutableStateOf<CollectionDef?>(null) }
    var confirmDelete by remember { mutableStateOf<CollectionDef?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(editing) { if (editing == null) { delay(100); runCatching { first.requestFocus() } } }
    Box(Modifier.fillMaxSize().background(Color(0xB3000000)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(680.dp).clip(RoundedCornerShape(DS.RadiusL)).background(Surf)
                .border(1.dp, DS.Overlay3, RoundedCornerShape(DS.RadiusL)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Sammlungen", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Eine Sammlung fasst Sender nach Stichwörtern zusammen – zum Beispiel alle Québec-Sender, egal in welcher Kategorie des Anbieters sie stehen. Ein Stichwort trifft, wenn ein Wort im Namen damit beginnt.", color = PT.T2, fontSize = 14.sp)
            val ed = editing
            if (ed != null) {
                key(ed.id) {
                    CollectionForm(ed,
                        onSave = { def ->
                            if (def.id == 0) GuideCollections.create(ctx, def) else GuideCollections.update(ctx, def)
                            editing = null
                        },
                        onCancel = { editing = null })
                }
            } else {
                if (GuideCollections.list.isEmpty()) Text("Keine Sammlungen", color = Muted, fontSize = 15.sp)
                for (c in GuideCollections.list) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(raw = true, text = "${c.emoji} ${c.name}".trim(), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val kws = (c.nameKeywords + c.groupKeywords).joinToString(", ")
                            if (kws.isNotEmpty()) Text(raw = true, text = kws, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        SmallPill("Bearbeiten") { editing = c }
                        Box {
                            SmallPill("Löschen") { confirmDelete = c }
                            if (confirmDelete == c) OptionPopup(listOf("Löschen", "Abbrechen"), -1, { confirmDelete = null }) { i ->
                                confirmDelete = null
                                if (i == 0) GuideCollections.delete(ctx, c.id)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton("Neue Sammlung", Modifier.focusRequester(first), icon = AIcon.Plus) {
                        editing = CollectionDef(0, "", "📺", emptyList(), emptyList(), 0)
                    }
                    PillButton("Fertig", light = true) { onClose() }
                }
            }
        }
    }
}

/** Edit one keyword collection: name, emoji, keywords for the channel name and the category, sort order. */
@Composable
private fun CollectionForm(def: CollectionDef, onSave: (CollectionDef) -> Unit, onCancel: () -> Unit) {
    var name by remember { mutableStateOf(def.name) }
    var emoji by remember { mutableStateOf(def.emoji) }
    var nameKw by remember { mutableStateOf(def.nameKeywords.joinToString(", ")) }
    var groupKw by remember { mutableStateOf(def.groupKeywords.joinToString(", ")) }
    var sort by remember { mutableIntStateOf(def.sort) }
    val nameReq = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(100); runCatching { nameReq.requestFocus() } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Field(name, { name = it.take(GuideCollectionLogic.MAX_NAME) }, "Name", inner = Modifier.focusRequester(nameReq))
        Field(emoji, { emoji = it.take(6) }, "Emoji")
        Field(nameKw, { nameKw = it.take(GuideCollectionLogic.MAX_KEYWORDS) }, "Stichwörter im Sendernamen")
        Text("Stichwörter, getrennt durch Kommas", color = Muted, fontSize = 13.sp)
        Field(groupKw, { groupKw = it.take(GuideCollectionLogic.MAX_KEYWORDS) }, "Stichwörter in der Kategorie")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Sortierung", color = Color.White, fontSize = 15.sp)
            SmallPill(if (sort == 0) "Name" else "Nummer") { sort = (sort + 1) % 2 }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton("Speichern", light = true) {
                onSave(def.copy(
                    name = GuideCollectionLogic.cleanName(name).ifEmpty { if (def.id == 0) "Neue Sammlung" else def.name },
                    emoji = GuideCollectionLogic.cleanEmoji(emoji).ifEmpty { "📺" },
                    nameKeywords = GuideCollectionLogic.cleanKeywords(nameKw),
                    groupKeywords = GuideCollectionLogic.cleanKeywords(groupKw),
                    sort = sort
                ))
            }
            PillButton("Abbrechen") { onCancel() }
        }
    }
}

/**
 * Right column (design picture 3): selected show with status, title, channel · time · duration, description,
 * what OK does (watch / from the archive / remind) and the next shows of the channel.
 */
@Composable
private fun GuideDetailPanel(e: EpgEntry?, ch: Item?, nowSec: Long, modifier: Modifier) {
    // T-117: bare detail, no card — the G2 design floats its texts over the picture veil
    Row(
        modifier.padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (e == null || ch == null) {
                // T-119: a channel without program data shows itself, not the how-to text
                if (ch != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ChannelLogoBadge(ch.logo, ch.title, 34.dp)
                        Text(raw = true, text = ch.title, color = Tok.TextHi, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("Kein Programm verfügbar", color = Muted, fontSize = 14.sp)
                } else {
                    Text("TV-Guide", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Wähle eine Sendung mit den Pfeiltasten, OK schaltet auf den Sender.", color = PT.T2, fontSize = 14.sp)
                    Text("Zurück: zum Sender, dann zur Kategorie, dann schließen.", color = Muted, fontSize = 13.sp)
                }
                return@Column
            }
            val isNow = nowSec >= e.start && nowSec < e.end
            val past = e.end <= nowSec
            val untilMin = (e.start - nowSec) / 60
            val archived = past && Catchup.canPlay(ch, e, nowSec)
            val status = when {
                isNow -> "JETZT"
                archived -> "IM ARCHIV"
                past -> "BEENDET"
                untilMin < 180 -> "in $untilMin Min"
                else -> dayLabel(e.start)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    status, color = if (isNow) OnAccent else Tok.TextMid, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(RoundedCornerShape(DS.RadiusXs)).background(if (isNow) Accent1 else Color(0x2EFFFFFF)).padding(horizontal = 8.dp, vertical = 3.dp)
                )
                Text(raw = true, text = ch.title, color = PT.T2, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(raw = true, text = "·  ${hhmm(e.start)} – ${hhmm(e.end)}", color = PT.T2, fontSize = 13.sp, style = TNUM, maxLines = 1)
                Text("·  ${(e.end - e.start) / 60} Min", color = PT.T2, fontSize = 13.sp, maxLines = 1)
                if (Reminders.isSet(ch.id, e.start)) AppIcon(AIcon.Bell, Accent2, size = 14.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ChannelLogoBadge(ch.logo, ch.title, 34.dp)
                Text(raw = true, text = e.title, color = Tok.TextHi, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (isNow) {
                val frac = ((nowSec - e.start).toFloat() / (e.end - e.start).coerceAtLeast(1)).coerceIn(0f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50)).background(DS.Overlay3)) {
                        Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(Accent1))
                    }
                    Text("noch ${((e.end - nowSec) / 60).coerceAtLeast(0)} Min", color = Accent2, fontSize = 13.sp, fontWeight = FontWeight.Bold, style = TNUM)
                }
            }
            // The whole width belongs to the description (the "Next shows" column was dropped at the user's request).
            // T-028: as many whole lines as fit into the room left, the last one ends with "…" instead of being cut through.
            if (e.desc.isNotBlank()) {
                val lineDp = with(LocalDensity.current) { 19.sp.toDp().value }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    Text(
                        raw = true, text = e.desc, color = DS.TextSoft, fontSize = 14.sp, lineHeight = 19.sp,
                        maxLines = GuideGridLogic.linesThatFit(maxHeight.value, lineDp), overflow = TextOverflow.Ellipsis
                    )
                }
            } else Spacer(Modifier.weight(1f))
        }
        // Picture of the show from the XMLTV feed, if any (lazy load: only the shown show fetches its image)
        val icon = e?.icon
        if (icon != null) {
            Box(
                Modifier.fillMaxHeight().width(220.dp).clip(RoundedCornerShape(DS.RadiusS)).background(DS.Overlay2),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(icon, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

/** Label for OK in the key help: watch, watch from the archive or set/delete a reminder. */
private fun guideOkAction(e: EpgEntry?, ch: Item?, nowSec: Long): String {
    if (e == null || ch == null) return "Ansehen / Erinnerung"
    return when {
        ReminderLogic.canRemind(e.start, nowSec) -> if (Reminders.isSet(ch.id, e.start)) "Erinnerung löschen" else "Erinnerung setzen"
        e.end <= nowSec && Catchup.canPlay(ch, e, nowSec) -> "Aus dem Archiv ansehen"
        else -> "Ansehen"
    }
}

@Composable
private fun GuideRow(
    ch: Item, num: Int, current: Boolean, winStart: () -> Long, viewMin: Int, dpm: Float, now: LongState, rowH: Dp, hidePast: Boolean,
    cellReq: FocusRequester, onInfo: (EpgEntry?) -> Unit, onShift: (EpgEntry) -> Unit, onRowFocus: (EpgEntry?) -> Unit,
    onBlock: (Boolean, FocusRequester) -> Unit, onClose: () -> Unit, onArchive: (EpgEntry) -> Unit, onPick: () -> Unit,
    /** Focus is on this row (channel cell or one of its shows); used for the Up/Down wrap-around (#107) */
    onRowHasFocus: () -> Unit,
    /** T-124: this row's blocks (with the EPG holes filled) and their focus requesters, for the column navigation. */
    onRegister: (List<EpgEntry>, Map<Long, FocusRequester>) -> Unit,
    /** T-124: Up/Down on a show — the guide moves the focus itself, in the same time column (Bell style). */
    onVertical: (EpgEntry, Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val cu = remember(ch.id, Catchup.version) { Catchup.of(ch) }
    // null = still loading (shows "loading …" instead of wrongly "No program available")
    // Cached program right away; otherwise wait briefly and not while Up/Down is held (rows that only fly past load nothing)
    // While Up/Down is held even cached rows stay empty: a row with its program builds a dozen focusable fields
    val raw by produceState<List<EpgEntry>?>(if (LiveHold.active()) null else EpgFull.peek(ch), ch.id) {
        value = if (LiveHold.active()) null else EpgFull.peek(ch)
        if (value != null) return@produceState
        delay(150)
        while (LiveHold.active()) delay(120)
        value = EpgFull.get(ch)
    }
    // "Hide past" leaves shows in the archive: they can still be watched. T-028: fillers under 2 minutes are left out (slivers).
    // "Now" is read without subscribing: the list is rebuilt with its data, not every 30 s.
    val entries = remember(raw, hidePast, cu) {
        val nowSec = Snapshot.withoutReadObservation { now.longValue }
        GuideGridLogic.visible(cleanEpg(raw.orEmpty()), { it.start }, { it.end })
            .let { l -> if (hidePast) l.filter { it.end > nowSec || CatchupLogic.canPlay(cu, it.start, it.end, nowSec) } else l }
    }
    val shortTitle = remember(ch.title) { QcLineupLogic.stripPrefix(ch.title).ifBlank { ch.title } }
    // The time window is read as a lambda: moving it only shifts the row content (placement), the shows are not recomposed.
    // Which shows exist in the row changes only when the window crosses a full hour.
    val origin = remember { winStart() }
    val hour by remember { androidx.compose.runtime.derivedStateOf { Math.floorDiv(winStart(), 3600L) } }
    val from = hour * 3600L - 120 * 60L
    val to = hour * 3600L + 3600L + (viewMin + 120) * 60L
    // T-124: the row's blocks with the EPG holes filled (full mosaic, Bell style) — navigation and rendering
    // run on this list; the day jump and the cell's current show keep the real shows only.
    val rowEntries = remember(entries, from, to, raw) { if (raw == null) entries else GuideGapLogic.fill(entries, from, to) }
    val blockReqs = remember(rowEntries) { HashMap<Long, FocusRequester>() }
    SideEffect { onRegister(rowEntries, blockReqs) }
    // hasFocus is true for the row's channel cell and for every show block in it
    Row(Modifier.height(rowH).padding(vertical = 3.dp).onFocusChanged { if (it.hasFocus) onRowHasFocus() }) {
        var f by remember { mutableStateOf(false) }
        val shape = RoundedCornerShape(DS.RadiusS)
        Row(
            Modifier.focusRequester(cellReq).width(GUIDE_CELL_W).fillMaxHeight().padding(end = 8.dp).clip(shape)
                // T-117/T-118: bare cell (G2) — only the focused cell is a white pill, the rest is just the texts
                .background(if (f) Color.White else Color.Transparent)
                .then(if (f) Modifier.border(1.dp, Color.White, shape) else Modifier)
                .onFocusChanged {
                    f = it.isFocused
                    if (it.isFocused) {
                        onBlock(false, cellReq)
                        onRowFocus(Epg.current(entries))
                    }
                }
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) { onClose(); true } else false
                }
                .clickable(onClick = onPick)
                .padding(start = 6.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // T-028: channel number (same as Live TV), logo or monogram, name without the provider prefix ("CA: ")
            Text(raw = true, text = if (num > 0) "$num" else "", color = if (f || current) Accent1 else Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = TNUM, maxLines = 1, modifier = Modifier.width(38.dp))
            ChannelLogoBadge(ch.logo, ch.title, 38.dp)
            Text(
                raw = true, text = shortTitle, color = if (f) Color(0xFF10131C) else Tok.TextHi, fontSize = 14.sp,
                fontWeight = if (current || f) FontWeight.ExtraBold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp
            )
        }
        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            val shown = remember(rowEntries, from, to) { rowEntries.filter { it.end > from && it.start < to } }
            if (shown.isEmpty()) Text(
                if (raw == null) "lädt …" else "Kein Programm verfügbar", color = Muted, fontSize = 13.sp,
                modifier = Modifier.padding(start = 8.dp).align(Alignment.CenterStart)
            )
            Box(Modifier.fillMaxSize().offset { IntOffset(-((winStart() - origin) / 60f * dpm).dp.roundToPx(), 0) }) {
            shown.forEach { e ->
                key(e.start) {
                    val x = (e.start - origin) / 60f * dpm
                    val w = GuideGridLogic.blockWidth(e.end - e.start, dpm)
                    // 0 = later, 1 = now, 2 = past: the block recomposes only when this changes, not on every new "now"
                    val phase by remember(e.start, e.end) {
                        androidx.compose.runtime.derivedStateOf { val n = now.longValue; if (n >= e.end) 2 else if (n >= e.start) 1 else 0 }
                    }
                    val isNow = phase == 1
                    val past = phase == 2
                    var bf by remember { mutableStateOf(false) }
                    val reminded = Reminders.isSet(ch.id, e.start)
                    val inArchive = remember(phase, cu) { past && !e.filler && CatchupLogic.canPlay(cu, e.start, e.end, Snapshot.withoutReadObservation { now.longValue }) }
                    val dw = if (bf) maxOf(w, 200f) else w
                    val req = blockReqs.getOrPut(e.start) { FocusRequester() }
                    val blockShape = RoundedCornerShape(GuideGridLogic.blockRadius(dw, DS.RadiusXs.value).dp)
                    val barColor = Accent1
                    Box(
                        Modifier.offset(x = x.dp).zIndex(if (bf) 2f else 0f).width(dw.dp).fillMaxHeight().clip(blockShape)
                            .then(
                                // All fields opaque (round 14): the selected show becomes wider and lies over its neighbors –
                                // semi-transparent, the texts of short shows would overlap.
                                // T-117: the focused field is a white pill (Apple focus, as in the quick guide and the OK dock)
                                // T-124: a hole filler stays dim, also while it covers "now"
                                if (bf) Modifier.background(Color.White)
                                else if (e.filler) Modifier.background(BlockPast)
                                else if (isNow) Modifier.background(lerp(BlockBase, Accent1, .14f))
                                else Modifier.background(if (past && !inArchive) BlockPast else BlockBase)
                            )
                            // Progress of the running show along the bottom edge, drawn from "now" in the draw phase
                            .then(if (isNow && !e.filler) Modifier.drawBehind {
                                val n = now.longValue
                                val fr = ((n - e.start).toFloat() / (e.end - e.start).coerceAtLeast(1)).coerceIn(0f, 1f)
                                val h = 3.dp.toPx()
                                drawRect(barColor, topLeft = Offset(0f, size.height - h), size = Size(size.width * fr, h))
                            } else Modifier)
                            .then(if (dw >= 12f || bf) Modifier.border(if (bf) 2.dp else 1.dp, if (bf) Color.White else if (isNow) lerp(BlockBase, Accent1, .40f) else BlockLine, blockShape) else Modifier)
                            .focusRequester(req)
                            .onPreviewKeyEvent { ev ->
                                // T-124: Up/Down is the guide's own column move (same time, row above/below) —
                                // never the spatial focus search, which jumped left-right-left across the rows
                                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.DirectionUp || ev.key == Key.DirectionDown)) {
                                    onVertical(e, ev.key == Key.DirectionDown)
                                    return@onPreviewKeyEvent true
                                }
                                // Seek keys: one day back/forward (quickly to older shows in the archive)
                                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.MediaRewind || ev.key == Key.MediaFastForward)) {
                                    val want = e.start + (if (ev.key == Key.MediaFastForward) 86400L else -86400L)
                                    val target = entries.minByOrNull { kotlin.math.abs(it.start - want) }
                                    if (target != null && target.start != e.start) {
                                        onShift(target)
                                        scope.launch {
                                            androidx.compose.runtime.withFrameNanos { }
                                            androidx.compose.runtime.withFrameNanos { }
                                            runCatching { blockReqs[target.start]?.requestFocus() }
                                        }
                                    }
                                    return@onPreviewKeyEvent true
                                }
                                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.DirectionRight || ev.key == Key.DirectionLeft)) {
                                    val i = rowEntries.indexOfFirst { it.start == e.start }
                                    val ni = i + (if (ev.key == Key.DirectionRight) 1 else -1)
                                    if (ni < 0) { runCatching { cellReq.requestFocus() } }
                                    else if (ni <= rowEntries.lastIndex) {
                                        val target = rowEntries[ni]
                                        onShift(target)
                                        scope.launch {
                                            androidx.compose.runtime.withFrameNanos { }
                                            androidx.compose.runtime.withFrameNanos { }
                                            runCatching { blockReqs[target.start]?.requestFocus() }
                                        }
                                    }
                                    true
                                } else false
                            }
                            .onFocusChanged { bf = it.isFocused; if (it.isFocused) { onBlock(true, cellReq); onInfo(e); onShift(e) } }
                            // Later show: OK sets/deletes the reminder (round 14: without a selection window);
                            // in the archive: play the show; otherwise watch the channel.
                            // T-124: a hole filler has no show behind it — OK just watches the channel.
                            .clickable {
                                if (e.filler) { onPick(); return@clickable }
                                val n = System.currentTimeMillis() / 1000
                                if (ReminderLogic.canRemind(e.start, n)) {
                                    val on = Reminders.toggle(ctx, Reminder(ch.id, ch.title, e.title, e.start, e.end))
                                    if (on) Reminders.askPermission(ctx as? android.app.Activity)
                                    android.widget.Toast.makeText(
                                        ctx,
                                        if (on) Lang.tr("Erinnerung gesetzt – ${Reminders.leadMin} Min vorher") else Lang.tr("Erinnerung gelöscht"),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                                else if (e.end <= n && CatchupLogic.canPlay(cu, e.start, e.end, n)) onArchive(e)
                                else onPick()
                            }
                            .padding(horizontal = if (dw >= 24f) 8.dp else 0.dp, vertical = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (reminded) AppIcon(AIcon.Bell, if (bf) Accent1 else Accent2, Modifier.align(Alignment.TopEnd), 13.dp)
                        if (inArchive && dw >= 30f) AppIcon(AIcon.Catchup, if (bf) Accent1 else Accent2, Modifier.align(Alignment.TopEnd), 13.dp)
                        // Design: title on top, time below
                        if (dw >= 44f) Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            if (dw >= 72f) Text(
                                // T-124: a filler shows the translated "no program" label, not a (missing) title
                                if (e.filler) "Kein Programm verfügbar" else e.title, color = if (bf) Color(0xFF10131C) else if (past && !inArchive) Color(0xFF9AA0B2) else Tok.TextHi,
                                fontSize = 13.sp, fontWeight = if (isNow || bf) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, raw = !e.filler
                            )
                            Text(
                                raw = true, text = hhmm(e.start) + " – " + hhmm(e.end), color = if (bf) Color(0xFF5A4A52) else Muted,
                                fontSize = 12.sp, style = TNUM, maxLines = 1
                            )
                        }
                    }
                }
            }
            // T-028: the "now" line is drawn once over the whole grid (see Guide), no longer one box per row
            }
        }
    }
}
