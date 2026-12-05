# Quick guide Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A set-top-box style quick guide in the live player: OK opens a bottom band (5 channels left, still + now/next strip right, filter chips), the video keeps playing.

**Architecture:** Pure rules in `QuickGuideLogic` (window, filters, number jump, show strip; JVM-tested). One Compose overlay `QuickGuide.kt` that reads only snapshot lists prepared off the main thread. `PlayerScreen.kt` only routes OK/digits and shows the overlay. Two settings in `LiveSettings`.

**Tech Stack:** Kotlin, Jetpack Compose (no material3), Coil 2.7, existing app objects (`QcOrder`, `Epg`, `LiveStills`, `LivePreview`, `Reminders`, `GuideCollectionLogic`, `LiveHold`).

**Spec:** `docs/superpowers/specs/2026-12-05-quick-guide-design.md` (approved 2026-12-05). Task ID in the repo: **T-111**.

## Global Constraints

- Repository text in English (comments, KDoc, test names, docs); UI strings are German keys with a line in every dictionary.
- No new dependencies. No renamed preference stores or keys; new keys `quick_ok` (default `true`) and `quick_live` (default `false`) in `ipvio_livetv` only.
- `PlayerScreen.kt` is protected: change only key routing, one state, one auto-close effect, one overlay call.
- No pass over the whole channel list on the main thread (open, key step, filter switch).
- Auto-close after `10_000` ms without a key. 5 visible rows. 3 next shows in the strip.
- Live preview only when `LiveSettings.quickLive` is on and `DevicePerf.reduceVisuals` is false; on any player error fall back to the still.
- Checks in this environment: kotlinc + `/home/claude/runtests.sh <TestClass>` (minimal JUnit-compatible runner; real JUnit unavailable). Maintainer/CI: `./gradlew :app:testDebugUnitTest`. Never report Gradle or device results that were not run.

## Review Focus

1. Fewer than 5 channels in a filter (1–4): rows must not repeat → `windowRepeatsNothingForSmallLists` (Task 1).
2. Current channel not in the list (played from elsewhere): guide opens on row 0, no crash → `startIndexFallsBackToZero` (Task 1).
3. Channel without any program: strip is empty, row shows the channel name without a bar → `stripOfEmptyProgramIsEmpty` (Task 1), rendering rule in Task 3.
4. Shows that end while the guide is open: dropped from the strip on the next tick → `stripDropsEndedShows` (Task 1), 30 s tick in Task 3.
5. Typed number unknown, or outside the active filter → null / switch to "All" → `jumpUnknownNumberIsNull`, `jumpOutsideFilterSwitchesToAll` (Task 1).

---

### Task 1: `QuickGuideLogic` (pure rules)

**Files:**
- Create: `app/src/main/java/com/ipvio/stream/QuickGuideLogic.kt`
- Test: `app/src/test/java/com/ipvio/stream/QuickGuideLogicTest.kt`

**Interfaces:**
- Produces:
  - `data class QuickFilter(val label: String, val translate: Boolean, val items: List<Item>)` – `translate = true` for built-in labels (German key), `false` for a collection's own "emoji name".
  - `object QuickGuideLogic` with
    - `const val VISIBLE = 5`, `const val NEXT_SHOWS = 3`, `const val AUTO_CLOSE_MS = 10_000L`
    - `fun window(size: Int, center: Int, count: Int = VISIBLE): List<Int>` – indices top to bottom, center in the middle, wrap-around, no repeats when `size < count`.
    - `fun step(index: Int, delta: Int, size: Int): Int` – wrap-around; 0 when size 0.
    - `fun startIndex(items: List<Item>, currentId: String): Int` – index of current, else 0.
    - `fun filters(all: List<Item>, favIds: List<String>, recentIds: List<String>, collections: List<Pair<CollectionDef, List<Item>>>): List<QuickFilter>` – order: "Alle Sender" (all), "Favoriten" (favIds order, only ids in `all`), "Zuletzt gesehen" (recentIds order, only ids in `all`), then each collection as `"${emoji} ${name}".trim()`; any filter with no items is left out except "Alle Sender".
    - `fun jump(filters: List<QuickFilter>, active: Int, numbers: Map<String, Int>, n: Int): Pair<Int, Int>?` – (filter index, item index): in the active filter if present, else in filter 0; null when no channel has number `n`.
    - `fun strip(entries: List<EpgEntry>, nowSec: Long): List<EpgEntry>` – drops `end <= nowSec`, sorted by start, the running show (if any) first, at most `1 + NEXT_SHOWS`.
    - `fun progress(e: EpgEntry, nowSec: Long): Float` – 0..1.

- [ ] **Step 1: Write the failing tests** in `QuickGuideLogicTest` (helper `ch(id)` = `Item(id, Kind.LIVE, id, null, "http://x/$id", null, "G")`, `ep(t, s, e)` = `EpgEntry(t, "", s, e)`):

```kotlin
@Test fun windowWrapsAroundTheCenter() {
    assertEquals(listOf(8, 9, 0, 1, 2), QuickGuideLogic.window(10, 0))
    assertEquals(listOf(3, 4, 5, 6, 7), QuickGuideLogic.window(10, 5))
}
@Test fun windowRepeatsNothingForSmallLists() {
    assertEquals(listOf(0), QuickGuideLogic.window(1, 0))
    assertEquals(3, QuickGuideLogic.window(3, 1).toSet().size)
    assertEquals(4, QuickGuideLogic.window(4, 0).size)
    assertTrue(QuickGuideLogic.window(0, 0).isEmpty())
}
@Test fun stepWraps() {
    assertEquals(0, QuickGuideLogic.step(9, 1, 10)); assertEquals(9, QuickGuideLogic.step(0, -1, 10)); assertEquals(0, QuickGuideLogic.step(0, 1, 0))
}
@Test fun startIndexFallsBackToZero() {
    assertEquals(1, QuickGuideLogic.startIndex(listOf(ch("a"), ch("b")), "b")); assertEquals(0, QuickGuideLogic.startIndex(listOf(ch("a")), "zz"))
}
@Test fun filtersKeepOrderAndHideEmpty() {
    val all = listOf(ch("1"), ch("2"), ch("3"))
    val qc = CollectionDef(1, "Postes québécois", "⚜", listOf("x"), emptyList(), 0)
    val empty = CollectionDef(2, "NHL", "🏒", listOf("y"), emptyList(), 0)
    val f = QuickGuideLogic.filters(all, listOf("3", "gone"), emptyList(), listOf(qc to listOf(all[0]), empty to emptyList()))
    assertEquals(listOf("Alle Sender", "Favoriten", "⚜ Postes québécois"), f.map { it.label })
    assertEquals(listOf(true, true, false), f.map { it.translate })
    assertEquals(listOf("3"), f[1].items.map { it.id })
}
@Test fun jumpInActiveFilter() {
    val f = QuickGuideLogic.filters(listOf(ch("1"), ch("2")), listOf("2"), emptyList(), emptyList())
    assertEquals(1 to 0, QuickGuideLogic.jump(f, 1, mapOf("1" to 103, "2" to 108), 108))
}
@Test fun jumpOutsideFilterSwitchesToAll() {
    val f = QuickGuideLogic.filters(listOf(ch("1"), ch("2")), listOf("2"), emptyList(), emptyList())
    assertEquals(0 to 0, QuickGuideLogic.jump(f, 1, mapOf("1" to 103, "2" to 108), 103))
}
@Test fun jumpUnknownNumberIsNull() {
    val f = QuickGuideLogic.filters(listOf(ch("1")), emptyList(), emptyList(), emptyList())
    assertNull(QuickGuideLogic.jump(f, 0, mapOf("1" to 103), 999))
}
@Test fun stripDropsEndedShows() {
    val s = QuickGuideLogic.strip(listOf(ep("old", 0, 100), ep("c", 300, 400), ep("now", 100, 200), ep("b", 200, 300), ep("d", 400, 500), ep("e", 500, 600)), 150)
    assertEquals(listOf("now", "b", "c", "d"), s.map { it.title })
}
@Test fun stripOfEmptyProgramIsEmpty() { assertTrue(QuickGuideLogic.strip(emptyList(), 0).isEmpty()) }
@Test fun progressIsClamped() {
    assertEquals(0.5f, QuickGuideLogic.progress(ep("n", 100, 200), 150), 0.001f)
    assertEquals(1f, QuickGuideLogic.progress(ep("n", 100, 200), 999), 0.001f)
    assertEquals(0f, QuickGuideLogic.progress(ep("n", 100, 100), 50), 0.001f)
}
```

- [ ] **Step 2: Run, expect failure** – `/home/claude/runtests.sh com.ipvio.stream.QuickGuideLogicTest` (after copying the test into the runner's `tsrc` and the new source into `src`): compile error "unresolved reference QuickGuideLogic".
- [ ] **Step 3: Implement** the interfaces above in `QuickGuideLogic.kt` (no Android imports).
- [ ] **Step 4: Run, expect** `Tests run: 11, failures: 0`.
- [ ] **Step 5: Commit** `feat(player): quick guide rules (T-111)`.

### Task 2: Settings and strings

**Files:**
- Modify: `LiveTimeshift.kt` (`LiveSettings`), `LiveSettingsUi.kt` (`LiveBufferSection`), `SettingsReset.kt` (`SettingsResetLogic.LIVE` branch), `Lang.kt` (dictionary loading lines 37–48)
- Create: `app/src/main/java/com/ipvio/stream/DictT111.kt`
- Test: `app/src/test/java/com/ipvio/stream/DictT111Test.kt`

**Interfaces:**
- Produces: `LiveSettings.quickOk: Boolean` (key `quick_ok`, default `true`), `LiveSettings.quickLive: Boolean` (key `quick_live`, default `false`), `fun setQuickOk(c: Context, v: Boolean)`, `fun setQuickLive(c: Context, v: Boolean)`; both read in `init`, written in `save`.
- New German keys (exact): `Schnellguide`; `OK öffnet den Schnellguide`; `Im Live-TV-Player öffnet OK eine Leiste mit den Sendern und ihrem Programm, das Bild läuft weiter. Aus: OK zeigt die Wiedergabe-Steuerung.`; `Live-Vorschau im Schnellguide`; `Zeigt den markierten Sender nach kurzer Pause als stumme Vorschau statt des letzten Bildes. Braucht eine zweite Verbindung zum Anbieter; nicht bei „Schwaches Gerät“.`
- Existing keys reused (no new lines): `Alle Sender`, `Favoriten`, `Zuletzt gesehen`, `Jetzt`, `Danach`, `Ansehen`, `Erinnerung setzen`, `Erinnerung löschen`, `Kein Kanal mit dieser Nummer`.

- [ ] **Step 1: Write `DictT111Test`** modelled on `DictT106Test`: `everyLanguageHasEveryRow` (5 rows, 9 columns in `DictT111`; Nl/Ar/Pl/Zh/Pt blocks have the same keys) and `textsAreTranslated` (`"Quick guide"` for `Schnellguide` in column 1; every language non-blank and different from the key).
- [ ] **Step 2: Run, expect failure** (unresolved `DictT111`).
- [ ] **Step 3: Create `DictT111.kt`** (`DictT111`, `DictT111Nl`, `DictT111Ar`, `DictT111Pl`, `DictT111Zh`, `DictT111Pt`, header comment "T-111 … Drafted, not reviewed by a native speaker"); French column: `Guide rapide`, `OK ouvre le guide rapide`, … ; register all six in `Lang.kt` next to the `DictT106*` entries.
- [ ] **Step 4: Add the settings**: `LiveSettings` fields/setters/keys above; in `LiveBufferSection` under `SectionTitle("Kanaltasten")` add `SectionTitle("Schnellguide")` and two `ToggleRow`s with the keys above; in `SettingsReset` LIVE branch `setQuickOk(ctx, true)` and `setQuickLive(ctx, false)`.
- [ ] **Step 5: Run** `DictT111Test` (expect 2/2) and `DictConsistencyTest` if it compiles here (else mark "not run, Gradle"); syntax-check `LiveTimeshift.kt`, `LiveSettingsUi.kt`, `SettingsReset.kt` with kotlinc (0 "expecting/syntax" errors).
- [ ] **Step 6: Commit** `feat(settings): quick guide switches and texts (T-111)`.

### Task 3: `QuickGuide` overlay

**Files:**
- Create: `app/src/main/java/com/ipvio/stream/QuickGuide.kt`

**Interfaces:**
- Consumes: Task 1 (`QuickGuideLogic`, `QuickFilter`), Task 2 (`LiveSettings.quickLive`).
- Produces:

```kotlin
@Composable
fun QuickGuide(
    liveAll: List<Item>, curId: String, focus: FocusRequester,
    onInteract: () -> Unit,            // every key: resets the player's auto-close timer (`interact = System.currentTimeMillis()`)
    onTune: (Item, List<Item>) -> Unit, // item + active filter list (zapping continues there)
    onLastChannel: () -> Unit,          // "0" typed alone
    onClose: () -> Unit
)
```

Rules the code must follow (spec sections Goals 2–5, Data and fluidity, Look):
- Filters: `produceState(listOf(QuickFilter("Alle Sender", true, liveAll)), liveAll)` → on `Dispatchers.Default`: `GuideCollectionLogic.buildCache(liveAll)`, collections via `itemsOfCached(c, liveAll, liveAll)` over a snapshot of `GuideCollections.list`, then `QuickGuideLogic.filters(liveAll, Library.favs.toList(), History.ids.toList(), …)` (snapshots taken on the main thread before `withContext`). Numbers: `produceState(emptyMap(), liveAll) { QcOrder.numbers(liveAll) on Default }`.
- State: `active` filter index, `sel` item index (start `QuickGuideLogic.startIndex`), `col` (0 = list, 1 = strip, -1 = chips), `stripIdx`, own digit buffer (commits after 1,800 ms or OK, through `QuickGuideLogic.jump`; unknown → `Lang.tr("Kein Kanal mit dieser Nummer")` shown in the digit box for 2 s).
- Keys (one focusable root with `onPreviewKeyEvent`, `liveHoldThrottle()` for Up/Down): as spec Goals 5; Back: strip → list, list/chips → `onClose`. Every key calls `onInteract`.
- Program: for the `QuickGuideLogic.window` rows only, `Epg.now(item)` inside `produceState(…, item.id)` after `delay(150)` and `while (LiveHold.active()) delay(80)`; a 30 s ticker for `nowSec`.
- Right column: still `AsyncImage(LiveStills.model(ctx, item))` at ~160×90 dp, logo badge (`ChannelLogoBadge`) when null; with `LiveSettings.quickLive && !DevicePerf.reduceVisuals`, after 1,500 ms rest a muted `LivePreview(item, active = true, modifier)` (from `LivePreview.kt`) drawn over the still in the same box; it ends silently on error, leaving the still visible; `LivePreviewHub.stopNow()` on focus change and on close.
- OK label: `Ansehen` on "now"; on a later show `Erinnerung setzen` / `Erinnerung löschen` (`Reminders.isSet`), action `Reminders.toggle(ctx, Reminder(item.id, item.title, e.title, e.start, e.end))`.
- Look: band `Color(0xE6090C14)`, accent = app theme accent (DubTvP red by default), focus row tint accent 18 %, progress bars 3 dp; title of focused show ~22 sp, rows 15 sp, nothing below 12 sp; highlight animates 150 ms, none when `DevicePerf.reduceVisuals`. Fixed row height; plain `Column`, no lazy list.

- [ ] **Step 1: Write `QuickGuide.kt`** following the rules above.
- [ ] **Step 2: Syntax check** with kotlinc: 0 "expecting/syntax/unexpected token" errors (unresolved Android references expected).
- [ ] **Step 3: Re-run** `QuickGuideLogicTest` (11/11).
- [ ] **Step 4: Commit** `feat(player): quick guide overlay (T-111)`.

### Task 4: Player integration, docs

**Files:**
- Modify: `PlayerScreen.kt` (state near line 221; auto-close effect near 1060; key handler: digit branch ~1158, OK branch ~1177; overlay near 1734)
- Create: `docs/tasks/T-111-quick-guide.md`
- Modify: `CHANGELOG.md`, `docs/tasks/WORK_STATE.md`, `docs/BEHAVIOUR-REGISTER.md` (new B-entry: "OK in the live player opens the quick guide; setting off = control bar")

**Interfaces:**
- Consumes: Task 3 `QuickGuide(...)`, Task 2 `LiveSettings.quickOk`.

- [ ] **Step 1: Add** `var showQuick by remember { mutableStateOf(false) }`; `LaunchedEffect(showQuick) { if (showQuick) snapshotFlow { interact }.collectLatest { delay(QuickGuideLogic.AUTO_CLOSE_MS); showQuick = false } }`.
- [ ] **Step 2: Key routing**: add `showQuick` to the "overlay open → return false" condition and `!showQuick` to the digit branch condition; in the OK branch replace `else if (cur.live) { controls = true; true }` with `else if (cur.live) { if (LiveSettings.quickOk && !Boomer.enabled) showQuick = true else controls = true; true }`. Opening the side menu, the full guide or a panel sets `showQuick = false`.
- [ ] **Step 3: Overlay**: next to `if (showGuide)` add `if (showQuick) QuickGuide(liveAll.ifEmpty { zapSrc }, cur.itemId, quickFocus, { interact = System.currentTimeMillis() }, { ch, src -> showQuick = false; switchTo(ch, src) }, { showQuick = false; lastChannel() }, { showQuick = false })` with a `quickFocus` requester requested on open (same retry pattern as `guideFocus`).
- [ ] **Step 4: Syntax check** `PlayerScreen.kt` (0 syntax errors); run all suites touched this session: `QuickGuideLogicTest`, `DictT111Test`, plus T-108..T-110 suites (expect all green).
- [ ] **Step 5: Docs**: task file (goal, files, risks: OK habit change, second connection for live preview, `PlayerScreen` touch; checks run / not run; device test steps below), CHANGELOG line under Unreleased, WORK_STATE update (next free ID T-112), behaviour register entry.
- [ ] **Step 6: Commit** `feat(player): OK opens the quick guide (T-111)`.

Device test steps (task file): 1) live channel, OK → band opens < 0.5 s, video keeps playing; 2) hold Down 5 s → no stutter, rows fill; 3) Right twice, OK → reminder set, label flips; 4) type 1 0 8 under Favorites → switches to All, focus RDS, OK tunes; 5) chips: Left from first show, Left/Right switches filter; 6) wait 10 s → closes; 7) setting off → OK shows the control bar; 8) live preview on → muted preview after 1.5 s, main video not cut (if it cuts: provider allows one connection, leave off).
