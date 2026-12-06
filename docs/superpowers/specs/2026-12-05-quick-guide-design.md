# Quick guide ("guide rapide") – design

Date: 2026-12-05. Branch `guide-filtres` (DubTvP fork). Status: draft for the maintainer's approval.

## Intent

The maintainer watches live TV on a Fire TV Stick 4K (weak CPU, 85" TV) with the 8K provider (about 15,000 live channels after the duplicate filter). He wants **fluidity and beauty**, and a quick guide that feels like a Québec TV provider's set-top box: "the best of Bell Fibe and Vidéotron Helix". Today the player has a side menu (Left: categories, channel list, info bar) and a full guide grid (Right). Neither feels like a set-top box mini guide: both are organised around provider categories and long lists.

The picked look is the **hybrid** layout (mockup "hybride v2" shown in the conversation):

```
┌──────────────── video keeps playing, full screen ─────────────┐
│ 103 TVA · Le Tricheur                                    1 0 8│ ← digit entry (only while typing)
│                                                               │
├───────────────────────────────────────────────────────────────┤
│ [Tous] [★ Favoris] [⚜ Québec] [Sports] [Récents]  sam. 5 déc. 19:47
│  100 [ICI ] Téléjournal       ▬▬▬▬▬░░ │ [still 16:9] 103 · TVA
│  102 [Noov] Le Bon côté…      ▬▬░░░░░ │              Le Tricheur
│▌ 103 [TVA ] Le Tricheur       ▬▬▬▬▬▬░ │              19:30–20:00 · OK = regarder
│  104 [TQ  ] Les Francs-tireurs ▬░░░░░ │ [Maintenant][20:00 TVA Nouvelles][20:30 Indéfendable]
│  108 [RDS ] Canadiens vs Bruins ▬▬▬░░ │
└───────────────────────────────────────────────────────────────┘
```

## Goals

1. A quick guide in the player for live channels: bottom band (about 40 % of the screen height), video stays visible and playing above it.
2. Left column: 5 channels (focused one in the middle), each with number, logo, show now and a progress bar.
3. Right column: still of the focused channel (last picture seen, T-105), number and name, show title, time and progress, a strip of the next 3 shows.
4. Filter chips: All, Favorites, Recent, then the user's own keyword collections in their stored order, with their own emoji and name (by default "⚜ Postes québécois", "🇨🇦 Sports Canada", NHL …). A chip whose list is empty is hidden; a deleted collection simply has no chip. *(Assistant's call: follows what the maintainer set up instead of fixed Québec/Sports chips; labels reuse existing strings, so only "Recent" may need a new dictionary line if no existing key fits.)*
5. Remote:
   - OK (while watching live, no other overlay open) opens the quick guide, focused on the current channel.
   - Up/Down: move through the channels of the active filter (wrap around); the video does not change.
   - Right: moves the selection along the show strip (later shows of the focused channel); Left steps back, and from the first show focuses the filter chips; Left/Right on the chips switches the filter (applies at once).
   - OK on "now": tune to the channel (guide closes). OK on a later show: toggle a reminder (`Reminders.toggle`), as the full guide does.
   - Digits: same number entry as today (Bell numbers, `QcOrder.byNumber`). While the guide is open, a completed number moves the focus to that channel; when the channel is not in the active filter, the filter switches to All first. A number with no channel shows the existing "Kein Kanal mit dieser Nummer". "0" alone keeps its meaning (last channel: tunes and closes the guide). *(Assistant's calls.)*
   - Back: closes the guide (first returns from the show strip to "now").
   - The guide closes by itself after 10 s without a key.
6. Fluid on the Stick: opening and every key step take no full pass over the channel list on the main thread.
7. Beautiful: DubTvP look (red accent, navy glass), calm motion (focus moves, the list slides by one row), no flicker of empty rows.

## Non-goals

- No change to the Left side menu, the Right full guide, Live TV, numbering, favorites or storage.
- No live video in the preview by default (see Approaches: connection limit of the provider and decoding cost).
- No recording, no catch-up actions in the quick guide (the full guide keeps them).
- Fluidity of the rest of the app (Live TV, home): separate project.

## Anti-goals (failure even if it works)

- Any stutter of the playing video when the guide opens or while browsing.
- The guide opening empty and filling in row by row with visible jumps.
- Breaking the current OK habit without a way back (see Decisions: setting).
- A second stream that makes the provider cut the main video.

## Constraints

- CLAUDE.md: `PlayerScreen.kt` is a protected area (player core). Changes there are limited to key routing and showing the new composable; this design is the plan to approve.
- New UI strings are German keys with a line in every `Dict*.kt` (14 languages); `DictConsistencyTest` must stay green.
- Preferences: a new key may be added to an existing store only by plan; existing names and keys are never renamed.
- No new dependencies.
- The assistant cannot build or test on a device; pure logic goes into a testable `*Logic` object.

## Approaches considered

1. **New quick-guide composable opened with OK** (picked). A separate overlay reusing the existing pieces: Bell order (`QcOrder.live`), short EPG (`Epg.now`), stills (`LiveStills.model`), number entry, reminders. Left menu and full guide unchanged. Least risk to what works; built light from the start.
2. Turn the Left side menu into the hybrid. One overlay less, but loses the categories column the maintainer uses, and touches `PlayerLive.kt` heavily.
3. A compact mode of the full guide. Reuses the grid, but the grid is built for hours of shows and is the heavy part we are trying to avoid.

Preview: **last still by default**; live muted preview (`LivePreview`, T-104) only as an option, off by default, never with "Weak device", and dropped back to the still on any playback error. Reason: many IPTV subscriptions allow one connection; the maintainer did not know his limit.

## Decisions taken in the conversation

- Hybrid layout (maintainer picked it from three mockups, asked for "better"; v2 accepted with "go").
- Still image by default, live preview optional (assistant's call, maintainer said "go").
- OK opens the quick guide; the player control bar stays on Menu (already mapped) – assistant's call.

## Design

### New files

- `QuickGuideLogic.kt` (pure, tested): filter lists, window of 5 rows around an index with wrap-around, focus step, number-to-index, show strip from a list of `EpgEntry` (now + next 3, ended shows dropped), auto-close timing constant.
- `QuickGuide.kt` (Compose): the overlay. Parameters: `liveAll`, current item id, number map, focus requester, callbacks `onTune(item)`, `onClose()`.

### Data and fluidity

- Channel order and numbers: the lists the player already holds (`liveAll` in Bell order and the number map built in the background). The filter lists are computed **once per open** on `Dispatchers.Default` (favorites from `Library.favs`, each collection through the fold cache `GuideCollectionLogic.itemsOfCached`, Recent = `History.ids`), cached by list identity, and the guide shows "All" around the current channel until they are ready.
- Only the 5 visible rows (plus 2 ahead in the scroll direction) ask for `Epg.now`; requests start after a 150 ms rest and not while a key is held (`LiveHold`), as the side menu does.
- The still is loaded through Coil with a small size (`ImageRequest` with size ~320×180) for the focused channel only.
- Rows have fixed heights; the list is a plain `Column` of 5 rows driven by the window (no lazy list over thousands of items).

### Player integration (`PlayerScreen.kt`, protected – minimal)

- New state `showQuick`. In the key handler: OK while live and nothing else open → `showQuick = true` (instead of `controls = true`) when the setting is on. Up/Down/Left/Right/OK/Back/digits are consumed by the quick guide while it is open.
- Digit entry: the existing `digitBuf` path stays; when the quick guide is open, a completed number moves its focus (instead of tuning) and OK tunes.
- `onTune` calls the existing `switchTo(item, src)` with the active filter list as `src`, so Up/Down zapping continues in that filter (as the full guide's `onPickIn`).

### Setting

- Settings > Live TV: "OK öffnet den Schnellguide" (on by default), so the maintainer can return to OK = control bar. Stored with the other Live TV settings (`LiveSettings`, store `ipvio_livetv`, app-wide, already in the backup list) under a new key `quick_ok` (added, nothing renamed). Second setting "Live-Vorschau im Schnellguide" (off by default) in the same store, key `quick_live`. *(Corrected after the review: the first draft named `ipvio_live`, which is the per-profile store of the Live tab.)*

### Look

- Band background: navy glass `#090C14` at 90 %, top edge hairline; red accent `#E3342F` for focus bar, progress and the selected chip (theme accent if the user changed it).
- Typography: TV sizes (focused title ~22 sp, rows ~15 sp); no text below 12 sp.
- Motion: focus row highlight animates (150 ms); the window slides by one row; no animation with "Weak device" / reduced visuals (`DevicePerf.reduceVisuals`).

## Left to the builder

- Exact sizes, paddings and animation curves within the look above.
- How the filter lists are cached (object vs `remember`) as long as no main-thread pass over all channels happens.
- Test names and structure.

## Tests

- JVM: `QuickGuideLogicTest` (window and wrap, filters, number to index, show strip, auto-close).
- `DictConsistencyTest` for the new strings.
- Device test steps in the task file (open speed, browsing while video plays, digits, filters, reminder, setting off).
