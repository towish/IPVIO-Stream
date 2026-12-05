package com.ipvio.stream

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Band of the quick guide: navy glass at 90 %, as the side menu. */
private val QuickBand = Color(0xE6090C14)
private val QuickRowH = 52.dp

/**
 * T-111: quick guide of the live player, like the mini guide of a Québec set-top box (Bell Fibe / Vidéotron Helix):
 * a band at the bottom while the picture keeps playing. Left: 5 channels around the focused one (number, logo, show now,
 * progress). Right: the last picture of the focused channel (or a muted live preview), its show and the next ones.
 * Filter chips: all channels, favorites, recently watched and the user's keyword collections. Rules in [QuickGuideLogic].
 * Nothing here scans the whole channel list on the main thread: filters and numbers are built on Dispatchers.Default,
 * and only the visible rows ask for their program.
 */
@Composable
fun QuickGuide(
    liveAll: List<Item>, curId: String, focus: FocusRequester,
    onInteract: () -> Unit,
    onTune: (Item, List<Item>) -> Unit,
    onLastChannel: () -> Unit,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    // The collections are loaded by the full guide too; the quick guide may be opened first
    GuideCollections.init(ctx)
    // Snapshots of the observable lists are taken here (main thread), the work runs on Default
    val favIds = Library.favs.toList()
    val recentIds = History.ids.toList()
    val colls = GuideCollections.list.toList()
    val filters by produceState(listOf(QuickFilter("Alle Sender", true, liveAll)), liveAll, favIds, recentIds, colls) {
        value = withContext(Dispatchers.Default) {
            GuideCollectionLogic.buildCache(liveAll)
            val c = colls.map { it to GuideCollectionLogic.itemsOfCached(it, liveAll, liveAll) }
            QuickGuideLogic.filters(liveAll, favIds, recentIds, c)
        }
    }
    val numbers by produceState(emptyMap<String, Int>(), liveAll) {
        value = withContext(Dispatchers.Default) { QcOrder.numbers(liveAll) }
    }
    var active by remember { mutableIntStateOf(0) }
    val list = filters.getOrNull(active)?.items ?: liveAll
    // Focused channel: index in the active list plus its ID (the ID survives a list switch). One ID lookup on open and
    // on a filter switch; no folding or sorting of the list here.
    var sel by remember { mutableIntStateOf(QuickGuideLogic.startIndex(liveAll, curId)) }
    var selId by remember { mutableStateOf(curId) }
    fun select(i: Int) { sel = i; selId = list.getOrNull(i)?.id ?: selId }
    // -1 = filter chips, 0 = show now, 1.. = later shows of the focused channel
    var pos by remember { mutableIntStateOf(0) }
    var digits by remember { mutableStateOf("") }
    var digitMsg by remember { mutableStateOf<String?>(null) }
    val nowState = remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); nowState.longValue = System.currentTimeMillis() / 1000 } }
    val nowSec = nowState.longValue
    val focused = list.getOrNull(sel.coerceIn(0, (list.size - 1).coerceAtLeast(0)))

    // Program of the focused channel (rows ask for their own in QuickRow)
    val epg by produceState(focused?.let { Epg.peek(it) } ?: emptyList(), focused?.id) {
        val f = focused ?: return@produceState
        value = Epg.peek(f) ?: emptyList()
        delay(150)
        while (LiveHold.active()) delay(80)
        value = Epg.now(f)
    }
    val strip = QuickGuideLogic.strip(epg, nowSec)

    fun commitDigits() {
        val n = digits.toIntOrNull() ?: 0
        digits = ""
        val hit = QuickGuideLogic.jump(filters, active, numbers, n)
        if (hit == null) { digitMsg = Lang.tr("Kein Kanal mit dieser Nummer"); return }
        active = hit.first; sel = hit.second; pos = 0
        selId = filters.getOrNull(hit.first)?.items?.getOrNull(hit.second)?.id ?: selId
    }
    LaunchedEffect(digits) { if (digits.isNotEmpty()) { delay(1800); commitDigits() } }
    LaunchedEffect(digitMsg) { if (digitMsg != null) { delay(2000); digitMsg = null } }
    // The list switched (filters ready or another chip): keep the focused channel when it is in the new list
    LaunchedEffect(list) { sel = QuickGuideLogic.startIndex(list, selId) }
    LaunchedEffect(Unit) { repeat(10) { if (runCatching { focus.requestFocus() }.isSuccess) return@LaunchedEffect; delay(50) } }

    fun toggleReminder(item: Item, e: EpgEntry) {
        val n = System.currentTimeMillis() / 1000
        if (!ReminderLogic.canRemind(e.start, n)) return
        val on = Reminders.toggle(ctx, Reminder(item.id, item.title, e.title, e.start, e.end))
        if (on) Reminders.askPermission(ctx as? android.app.Activity)
        android.widget.Toast.makeText(
            ctx,
            if (on) Lang.tr("Erinnerung gesetzt – ${Reminders.leadMin} Min vorher") else Lang.tr("Erinnerung gelöscht"),
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    Box(
        Modifier.fillMaxSize().focusRequester(focus).liveHoldThrottle().onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            onInteract()
            val k = ev.key
            val d = quickDigitOf(k)
            if (d >= 0) {
                if (digits.isEmpty() && d == 0) onLastChannel() else if (digits.length < 5) digits += d
                return@onPreviewKeyEvent true
            }
            when (k) {
                Key.DirectionUp -> when {
                    pos < 0 -> Unit // on the filter chips: Up stays there
                    pos > 0 -> pos = 0
                    // T-114 (maintainer): the chips sit ABOVE the list — Up on the first channel must reach them
                    QuickGuideLogic.upToChips(sel, pos) -> pos = -1
                    else -> { select(QuickGuideLogic.step(sel, -1, list.size)); pos = 0 }
                }
                Key.DirectionDown -> {
                    if (pos < 0) pos = 0 else { select(QuickGuideLogic.step(sel, 1, list.size)); pos = 0 }
                }
                Key.DirectionRight -> {
                    if (pos < 0) active = QuickGuideLogic.step(active, 1, filters.size)
                    else if (pos < strip.size - 1) pos++
                }
                Key.DirectionLeft -> {
                    if (pos < 0) active = QuickGuideLogic.step(active, -1, filters.size) else pos--
                }
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                    if (!QuickGuideLogic.acceptsOk(ev.nativeKeyEvent.repeatCount)) return@onPreviewKeyEvent true
                    val f = focused
                    when {
                        digits.isNotEmpty() -> commitDigits()
                        pos < 0 -> pos = 0
                        f == null -> onClose()
                        pos == 0 || strip.getOrNull(pos) == null -> onTune(f, list)
                        else -> toggleReminder(f, strip[pos])
                    }
                }
                Key.Back, Key.Escape -> if (pos > 0) pos = 0 else onClose()
                else -> return@onPreviewKeyEvent false
            }
            true
        }.focusable()
    ) {
        if (digits.isNotEmpty() || digitMsg != null) QuickDigits(digits, digitMsg, numbers, liveAll)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(QuickBand).padding(horizontal = 28.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Scrollable: with several collections the chips are wider than the screen; the active one stays in view
                val chipState = rememberLazyListState()
                LaunchedEffect(active, filters.size) { if (active < filters.size) chipState.animateScrollToItem(maxOf(active - 1, 0)) }
                LazyRow(Modifier.weight(1f), state = chipState, horizontalArrangement = Arrangement.spacedBy(8.dp), userScrollEnabled = false) {
                    itemsIndexed(filters) { i, f -> QuickChip(f, i == active, pos < 0 && i == active) }
                }
                Text(raw = true, text = hhmm(nowSec), color = Muted, fontSize = 14.sp, style = TNUM)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(0.42f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for ((slot, i) in QuickGuideLogic.window(list.size, sel).withIndex()) {
                        val item = list[i]
                        QuickRow(item, numbers[item.id] ?: -1, i == sel, item.id == curId, edge = slot == 0 || slot == QuickGuideLogic.VISIBLE - 1, nowSec)
                    }
                }
                Box(Modifier.width(1.dp).height(QuickRowH * QuickGuideLogic.VISIBLE).background(Color(0x14FFFFFF)))
                if (focused != null) QuickDetail(focused, curId, numbers[focused.id] ?: -1, strip, pos, nowSec, Modifier.weight(0.58f))
            }
        }
    }
}

private fun quickDigitOf(k: Key): Int = when (k) {
    Key.Zero, Key.NumPad0 -> 0; Key.One, Key.NumPad1 -> 1; Key.Two, Key.NumPad2 -> 2; Key.Three, Key.NumPad3 -> 3
    Key.Four, Key.NumPad4 -> 4; Key.Five, Key.NumPad5 -> 5; Key.Six, Key.NumPad6 -> 6; Key.Seven, Key.NumPad7 -> 7
    Key.Eight, Key.NumPad8 -> 8; Key.Nine, Key.NumPad9 -> 9; else -> -1
}

/** Typed number (top right), with the channel it will jump to, or the "no channel" message. */
@Composable
private fun BoxScope.QuickDigits(digits: String, msg: String?, numbers: Map<String, Int>, liveAll: List<Item>) {
    val n = digits.toIntOrNull()
    val target = remember(digits, numbers) { n?.let { v -> numbers.entries.firstOrNull { it.value == v }?.key }?.let { id -> liveAll.firstOrNull { it.id == id } } }
    Column(
        Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 36.dp).clip(RoundedCornerShape(DS.RadiusL)).background(QuickBand)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.End
    ) {
        if (digits.isNotEmpty()) Text(raw = true, text = digits, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold, style = TNUM)
        val sub = msg ?: target?.title
        if (sub != null) Text(raw = true, text = sub, color = Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickChip(f: QuickFilter, selected: Boolean, focused: Boolean) {
    val shape = RoundedCornerShape(50)
    val bg = when {
        focused -> Color.White
        selected -> Accent1
        else -> Color(0x14FFFFFF)
    }
    Text(
        raw = !f.translate, text = f.label, color = if (focused) Color(0xFF0B0F19) else if (selected) OnAccent else Color(0xFFC5CDDC),
        fontSize = 13.sp, maxLines = 1,
        modifier = Modifier.clip(shape).background(bg).padding(horizontal = 12.dp, vertical = 4.dp)
    )
}

/** One channel of the list: number, logo, show now and its progress. Fixed height, program loaded after a short rest. */
@Composable
private fun QuickRow(item: Item, num: Int, selected: Boolean, current: Boolean, edge: Boolean, nowSec: Long) {
    val epg by produceState(Epg.peek(item) ?: emptyList(), item.id) {
        val cached = Epg.peek(item)
        value = cached ?: emptyList()
        if (cached != null) return@produceState
        delay(150)
        while (LiveHold.active()) delay(120)
        value = Epg.now(item)
    }
    val nowE = Epg.current(epg)
    val shape = RoundedCornerShape(DS.RadiusM)
    val target = if (selected) Accent1.copy(alpha = 0.20f) else Color.Transparent
    val fill = if (DevicePerf.reduceVisuals) target else animateColorAsState(target, tween(150), label = "quickRow").value
    Row(
        Modifier.fillMaxWidth().height(QuickRowH).clip(shape).background(fill),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(if (selected) Accent1 else Color.Transparent))
        Text(
            raw = true, text = if (num > 0) "$num" else "", color = if (current) Accent1 else if (selected) Color.White else Muted,
            fontSize = 15.sp, fontWeight = FontWeight.Bold, style = TNUM, maxLines = 1, modifier = Modifier.width(44.dp)
        )
        ChannelLogoBadge(item.logo, item.title, 34.dp)
        Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                raw = true, text = nowE?.title ?: item.title, color = if (edge && !selected) Muted else Color.White,
                fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (nowE != null) QuickBar(QuickGuideLogic.progress(nowE, nowSec), Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun QuickBar(frac: Float, modifier: Modifier) {
    Box(modifier.height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x29FFFFFF))) {
        Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(Accent1))
    }
}

/** Right column: still or live preview, number and name, the selected show, the strip of the next shows. */
@Composable
private fun QuickDetail(item: Item, curId: String, num: Int, strip: List<EpgEntry>, pos: Int, nowSec: Long, modifier: Modifier) {
    val ctx = LocalContext.current
    val shown = strip.getOrNull(pos.coerceAtLeast(0))
    // Live preview (setting, never on a weak device): only after the focus rests 1.5 s on a channel
    var live by remember(item.id) { mutableStateOf(false) }
    val liveAllowed = QuickGuideLogic.previewAllowed(LiveSettings.quickLive, DevicePerf.reduceVisuals, item.id, curId)
    LaunchedEffect(item.id, liveAllowed) {
        live = false
        if (!liveAllowed) return@LaunchedEffect
        delay(1500)
        while (LiveHold.active()) delay(100)
        live = true
    }
    DisposableEffect(Unit) { onDispose { LivePreviewHub.stopNow() } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val box = Modifier.size(width = 192.dp, height = 108.dp).clip(RoundedCornerShape(DS.RadiusM)).background(Color(0xFF1B2130))
            Box(box, contentAlignment = Alignment.Center) {
                val still = remember(item.id) { LiveStills.model(ctx, item) }
                if (still != null) AsyncImage(still, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else ChannelLogoBadge(item.logo, item.title, 56.dp)
                if (live) LivePreview(item, active = true, modifier = Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(raw = true, text = (if (num > 0) "$num · " else "") + item.title, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    raw = true, text = shown?.title ?: item.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 26.sp
                )
                if (shown != null) {
                    val action = when {
                        pos <= 0 -> Lang.tr("Ansehen")
                        Reminders.isSet(item.id, shown.start) -> Lang.tr("Erinnerung löschen")
                        else -> Lang.tr("Erinnerung setzen")
                    }
                    Text(raw = true, text = "${hhmm(shown.start)}–${hhmm(shown.end)}  ·  OK = $action", color = Color(0xFFC5CDDC), fontSize = 13.sp, maxLines = 1)
                    if (pos <= 0) QuickBar(QuickGuideLogic.progress(shown, nowSec), Modifier.width(180.dp))
                }
            }
        }
        if (strip.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            strip.forEachIndexed { i, e ->
                val on = i == pos
                Column(
                    Modifier.weight(if (i == 0) 1.3f else 1f).clip(RoundedCornerShape(DS.RadiusS))
                        .background(if (on) Color(0x24FFFFFF) else Color(0x0DFFFFFF)).padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(text = if (i == 0) "Jetzt" else hhmm(e.start), raw = i != 0, color = if (on) Accent1 else Muted, fontSize = 12.sp, maxLines = 1)
                    Text(raw = true, text = e.title, color = if (on) Color.White else Color(0xFFC5CDDC), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
