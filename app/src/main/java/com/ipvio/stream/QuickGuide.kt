package com.ipvio.stream

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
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

/** T-116: soft shadow that keeps the floating texts readable over a bright picture. */
private val QuickShadow = TextStyle(shadow = Shadow(Color(0x99000000), Offset(0f, 1.5f), 6f))

/** T-116: stepped fade of the list rows towards the edges (Apple-style edge fade, per-row alpha). */
private fun quickFade(slot: Int, total: Int, selected: Boolean): Float {
    if (selected) return 1f
    val d = kotlin.math.abs(slot - (total - 1) / 2f)
    return when {
        d <= 1f -> 1f
        d <= 2f -> 0.72f
        else -> 0.38f
    }
}

/**
 * T-111: quick guide of the live player, like the mini guide of a Québec set-top box (Bell Fibe / Vidéotron Helix).
 * T-116 restyle (maintainer's design): the band became a floating group — filter rail on the left (all channels,
 * favorites, recently watched and the user's keyword collections), 7 channels around the focused one in the middle
 * (number, logo, show now, progress; the focused row is a white pill, the edge rows fade), the bare preview of the
 * focused channel on the right (still or muted live preview, its show and the next one). Rules in [QuickGuideLogic].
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
                    // T-116: the filters are a vertical rail now — Up/Down move inside it
                    pos < 0 -> active = QuickGuideLogic.step(active, -1, filters.size)
                    pos > 0 -> pos = 0
                    // T-114 (maintainer): Left on the first channel reaches the rail; Up keeps that path too
                    QuickGuideLogic.upToChips(sel, pos) -> pos = -1
                    else -> { select(QuickGuideLogic.step(sel, -1, list.size)); pos = 0 }
                }
                Key.DirectionDown -> {
                    if (pos < 0) active = QuickGuideLogic.step(active, 1, filters.size)
                    else { select(QuickGuideLogic.step(sel, 1, list.size)); pos = 0 }
                }
                Key.DirectionRight -> {
                    if (pos < 0) pos = 0
                    else if (pos < strip.size - 1) pos++
                }
                Key.DirectionLeft -> {
                    if (pos < 0) Unit else pos--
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
        // T-116 (maintainer's chosen mix): no band any more. A light veil on the left keeps the texts readable;
        // the filter rail of V4, the floating list with the white focus pill of V3 and the bare preview of V2
        // float over the picture, in the same glass language as the OK-menu dock (T-115).
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0x59000000), Color(0x33000000), Color.Transparent), startX = 0f, endX = 1050f)))
        Row(
            Modifier.align(Alignment.CenterStart).padding(start = 28.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0x9E0B0E17)).border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(999.dp))
                        .heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    filters.forEachIndexed { i, f -> QuickRailItem(f, i, i == active, pos < 0 && i == active) }
                }
                Text(
                    raw = true, text = quickRailName(filters.getOrNull(active), active), color = Color(0xFFFF8FA0),
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(104.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            val win = QuickGuideLogic.window(list.size, sel, 7)
            Column(Modifier.width(470.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for ((slot, i) in win.withIndex()) {
                    val item = list[i]
                    QuickRow(item, numbers[item.id] ?: -1, i == sel, item.id == curId, fade = quickFade(slot, win.size, i == sel), nowSec)
                }
            }
            if (focused != null) QuickPreview(focused, curId, numbers[focused.id] ?: -1, strip, pos, nowSec, Modifier.width(300.dp))
        }
        if (digits.isNotEmpty() || digitMsg != null) QuickDigits(digits, digitMsg, numbers, liveAll)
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

/** T-116: one circle of the filter rail — icon or collection emoji; white when focused, red when applied. */
@Composable
private fun QuickRailItem(f: QuickFilter, index: Int, selected: Boolean, focused: Boolean) {
    val bg = when {
        focused -> Color.White
        selected -> Accent1
        else -> Color.Transparent
    }
    val tint = when {
        focused -> Color(0xFF0B0F19)
        selected -> Color.White
        else -> Color(0xFFC5CDDC)
    }
    Box(Modifier.size(54.dp).clip(RoundedCornerShape(50)).background(bg), contentAlignment = Alignment.Center) {
        when {
            index == 0 -> Text(raw = true, text = "∞", color = tint, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            f.translate && f.label == "Favoriten" -> PlayerIcon(PIcon.StarOn, tint, size = 24.dp)
            f.translate && f.label == "Zuletzt gesehen" -> PlayerIcon(PIcon.Replay, tint, size = 24.dp)
            else -> Text(raw = true, text = quickGlyph(f.label), color = tint, fontSize = 19.sp)
        }
    }
}

/** Leading emoji / symbol of a collection label ("⚜ Postes québécois" → "⚜"); falls back to its first letter. */
private fun quickGlyph(label: String): String {
    val g = label.takeWhile { !it.isLetterOrDigit() }.trim()
    return g.ifEmpty { label.firstOrNull { it.isLetterOrDigit() }?.toString() ?: "?" }
}

/** Short name under the rail: the active filter, one or two words. */
private fun quickRailName(f: QuickFilter?, index: Int): String {
    if (f == null) return ""
    if (!f.translate) return f.label.dropWhile { !it.isLetterOrDigit() }.substringBefore(' ')
    return when {
        index == 0 -> Lang.tr("Alle Sender").substringBefore(' ')
        f.label == "Favoriten" -> Lang.tr("Favoriten")
        else -> Lang.tr(f.label)
    }
}

/** One channel of the list: number, logo, show now and its progress. Fixed height, program loaded after a short rest. */
@Composable
private fun QuickRow(item: Item, num: Int, selected: Boolean, current: Boolean, fade: Float, nowSec: Long) {
    val epg by produceState(Epg.peek(item) ?: emptyList(), item.id) {
        val cached = Epg.peek(item)
        value = cached ?: emptyList()
        if (cached != null) return@produceState
        delay(150)
        while (LiveHold.active()) delay(120)
        value = Epg.now(item)
    }
    val nowE = Epg.current(epg)
    val shape = RoundedCornerShape(14.dp)
    // T-116: the focused row is a white pill with dark text (Apple focus); the others float on the picture
    val target = if (selected) Color.White else Color.Transparent
    val fill = if (DevicePerf.reduceVisuals) target else animateColorAsState(target, tween(150), label = "quickRow").value
    Row(
        Modifier.fillMaxWidth().height(QuickRowH).alpha(fade).clip(shape).background(fill).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            raw = true, text = if (num > 0) "$num" else "", color = if (selected || current) Accent1 else Color(0xFFD8DEE9),
            fontSize = 15.sp, fontWeight = FontWeight.Bold, style = if (selected) TNUM else TNUM.merge(QuickShadow), maxLines = 1, modifier = Modifier.width(40.dp)
        )
        ChannelLogoBadge(item.logo, item.title, 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                raw = true, text = nowE?.title ?: item.title, color = if (selected) Color(0xFF10131C) else Color.White,
                fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = if (selected) TextStyle.Default else QuickShadow
            )
            if (nowE != null) QuickBar(QuickGuideLogic.progress(nowE, nowSec), Modifier.fillMaxWidth(), track = if (selected) Color(0x26000000) else Color(0x29FFFFFF))
        }
    }
}

@Composable
private fun QuickBar(frac: Float, modifier: Modifier, track: Color = Color(0x29FFFFFF)) {
    Box(modifier.height(3.dp).clip(RoundedCornerShape(2.dp)).background(track)) {
        Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(Accent1))
    }
}

/**
 * T-116 preview (the bare V2 of the design round): still or live preview, the selected show's title,
 * number · channel · time, its progress and the next show — no card, no strip; Left/Right swaps the show.
 */
@Composable
private fun QuickPreview(item: Item, curId: String, num: Int, strip: List<EpgEntry>, pos: Int, nowSec: Long, modifier: Modifier) {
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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val box = Modifier.fillMaxWidth().height(168.dp).shadow(18.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(Color(0xFF1B2130))
        Box(box, contentAlignment = Alignment.Center) {
            val still = remember(item.id) { LiveStills.model(ctx, item) }
            if (still != null) AsyncImage(still, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else ChannelLogoBadge(item.logo, item.title, 56.dp)
            if (live) LivePreview(item, active = true, modifier = Modifier.fillMaxSize())
        }
        Text(
            raw = true, text = shown?.title ?: item.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 26.sp, style = QuickShadow
        )
        if (shown != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    raw = true, text = (if (num > 0) "$num · " else "") + item.title + " · ", color = Color(0xFFD8DEE9),
                    fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = QuickShadow, modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    raw = true, text = "${hhmm(shown.start)}–${hhmm(shown.end)}", color = Color(0xFFFF8FA0),
                    fontSize = 13.5.sp, fontWeight = FontWeight.Bold, style = TNUM.merge(QuickShadow), maxLines = 1
                )
            }
            if (pos <= 0) QuickBar(QuickGuideLogic.progress(shown, nowSec), Modifier.fillMaxWidth())
            val next = strip.getOrNull(pos + 1)
            if (next != null) Text(
                raw = true, text = "${Lang.tr("Danach")} : ${next.title}", color = Color(0xFFD8DEE9),
                fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = QuickShadow
            )
            if (pos > 0) {
                val action = if (Reminders.isSet(item.id, shown.start)) Lang.tr("Erinnerung löschen") else Lang.tr("Erinnerung setzen")
                Text(text = "OK = $action", color = Color(0xFFFF8FA0), fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}
