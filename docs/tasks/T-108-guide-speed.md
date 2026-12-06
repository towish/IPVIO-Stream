# T-108 – TV guide: no full-catalogue passes on the main thread

Branch `guide-filtres` (DubTvP fork). Maintainer's request (5 Dec 2026, in French): both guides (full EPG grid and the side guide in the player) are slow on the Fire TV Stick 4K with the 8K provider (18,215 live channels, 228 categories). Rule from the request: no synchronous pass over the whole catalogue on screen mount or on the UI thread.

## Analysis (code reading and a desktop JVM measurement; nothing measured on a device)
1. **`PlayerGuide.kt` categories** (`remember { guideCategories(list, all) }`): ran in composition on the main thread. Per run: "guide only" filter over all channels, `associateBy`, 10 collections × keyword matching and sorting (one collection over the 8K list: 40–190 ms on a desktop JVM, several times that on the Stick), grouping of all channels, `pinnedFirst`. It ran again when the fold cache finished (`GuideCollections.version`) and when the EPG load finished (`Xmltv.channelCount`): two or three freezes per open.
2. **Preload** (`LaunchedEffect(shown)`): sorted every index of the category by distance on the main thread (~15,000 entries), then fetched 80 full tables (`get_simple_data_table`, Base64) in parallel with the rows' own requests.
3. **`idx`** (`shown.indexOfFirst`) ran on every recomposition, including every horizontal shift of the grid.
4. **`PlayerLive.kt` InfoBar** loaded the full table of the focused channel to show now / next.

## Change
| File | Change | Cause |
|---|---|---|
| `PlayerGuide.kt` | Categories built in `produceState` on `Dispatchers.Default` from snapshot copies (favorites, own lists, collections, guide filter); the guide opens at once with "Current list" / "All channels". `guideCategories(list, all)` stays (reads the settings) and calls the new pure overload | 1 |
| `PlayerGuide.kt` | The chosen category follows its name when the list is rebuilt; smart default when zapping in all channels: the collection (else provider group) of the current channel, focus given back to the current row | 1 |
| `PlayerGuide.kt` | `idx` remembered per category and channel | 3 |
| `PlayerGuide.kt` | Preload: ring of ±12 rows (`GuideGridLogic.preloadOrder`), channels covered by XMLTV skipped | 2 |
| `GuideGridLogic.kt` | `preloadOrder`, `PRELOAD_RADIUS`, `defaultCategory` (pure, tested) | 1, 2 |
| `GuideCollections.kt` | Fold cache is one immutable snapshot swapped in at the end (now read off the main thread); collection results remembered per list | 1 |
| `PlayerLive.kt` | InfoBar uses `Epg.now` (XMLTV, else `get_short_epg` with 8 entries) | 4 |

Not changed: `LazyColumn` keys (channel IDs are hashes; a duplicate key would crash the list), `MenuIndexCache` (already in the background above 4,000 channels), UI strings.

## Risks
- Visible change: zapping in all channels, the guide now opens on the collection or group of the current channel, not on "All channels". Any category can still be picked; the choice then stays.
- For a moment after opening, only "Current list" / "All channels" are listed; with "guide only" on, those first rows are not filtered yet.
- Fewer channels preloaded (25 instead of 80): rows further away load when they become visible (as before for rows outside the 80).

## Tests
- New in `GuideGridLogicTest`: `preloadOrderRingsAroundTheCurrentChannel`, `defaultCategoryPrefersCollectionThenGroup`. Passed here.
- `GuideCollectionTest.foldCacheErstLeerDannVoll` passes with the new cache.
- `GuideCollectionTest.kanadaGruppenZuerst` calls `guideCategories(items, items)` (unchanged signature); **not run here** (needs Compose classes), runs in the Gradle unit tests.

How the checks ran: kotlinc on the pure logic files with a minimal JUnit-compatible runner (real JUnit jars could not be downloaded here). Syntax check of `PlayerGuide.kt` and `PlayerLive.kt` with kotlinc (no syntax errors; unresolved Android references expected). Not run: Gradle build, full unit test suite, device test.

## Device test steps (Fire TV Stick 4K, 8K playlist)
1. Play a channel from Live TV "All channels" (e.g. TVA), open the guide. Expected: the guide appears without a freeze; after a moment the left column shows the collections and groups, the guide switches to "⚜ Postes québécois" with TVA focused.
2. Move Up/Down quickly for 10 s, then hold Down. Expected: no stutter, rows fill in.
3. Pick "All channels" with OK, close and reopen the guide. Expected: the left column and the grid follow; the choice is kept while the guide stays open.
4. Settings of the guide: "only channels with program" on. Expected: categories rebuild without a freeze.
5. Player, Left (channel menu): move through the channels. Expected: the info bar shows now / next after a short rest, without delay compared to before.

## Status
Implemented, not built, not device tested.
