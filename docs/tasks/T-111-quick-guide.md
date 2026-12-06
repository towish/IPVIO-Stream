# T-111 – Quick guide in the live player

Branch `guide-filtres` (DubTvP fork). Maintainer's request (5 Dec 2026, in French): fluidity and beauty; a quick guide like a Québec TV provider's set-top box ("the best of Bell and Vidéotron"). Design: `docs/superpowers/specs/2026-12-05-quick-guide-design.md` (hybrid layout picked from mockups, approved). Plan: `docs/superpowers/plans/2026-12-05-quick-guide.md`.

## Change
| File | Change |
|---|---|
| `QuickGuideLogic.kt` (new) | Rules: 5-row window with wrap, step, start index, filter chips (all, favorites, recent, collections; empty ones hidden), typed number → (filter, row) with switch to "all", show strip (now + 3), progress |
| `QuickGuide.kt` (new) | The overlay. Filters and numbers built on `Dispatchers.Default`; only visible rows ask for `Epg.now` after a 150 ms rest and not while a key is held; still from `LiveStills`, optional muted `LivePreview` after 1.5 s; reminders as in the full guide |
| `PlayerScreen.kt` (protected, minimal) | State `showQuick`, focus requester, auto-close after 10 s, closes when another overlay opens, Back closes it, digits go to the quick guide while open, OK opens it (setting on, not Boomer) |
| `LiveTimeshift.kt` (`LiveSettings`) | `quickOk` (key `quick_ok`, default on), `quickLive` (key `quick_live`, default off) in `ipvio_livetv` |
| `LiveSettingsUi.kt`, `SettingsReset.kt` | Two switches under "Schnellguide"; reset to defaults |
| `DictT111.kt` (new), `Lang.kt` | 5 new texts in all languages (drafted, not reviewed by native speakers) |

## Decisions (see the ledger rulings)
- Back closes the quick guide directly: the player's root handler consumes Back (`handleBack`), so the planned step "later show → now" on Back is not there (Left does it).
- One ID lookup on the main thread on open / filter switch / typed number (no folding or sorting) so the focused row is right on the first frame.

## Risks
- OK habit changes (the setting brings the old behaviour back).
- Live preview opens a second connection to the provider; with a one-connection subscription it can cut the main picture (off by default).
- `PlayerScreen.kt` is the player core: only key routing and the overlay call were touched.
- Compiled here only as a syntax check: no Compose/Android jars available; the maintainer's Gradle build is the first full compile.

## Tests
- New `QuickGuideLogicTest` (11) and `DictT111Test` (2): passed here (kotlinc + minimal JUnit-compatible runner), watched fail first.
- `DictConsistencyTest` (5) passed here with all dictionaries.
- T-108..T-110 suites re-run: all passed (68 tests in this session's run).
- Not run: Gradle build, full unit tests, device test.

## Device test steps (Fire TV Stick 4K)
1. Live channel, OK → band opens at once, video keeps playing.
2. Hold Down 5 s → no stutter of the video, rows fill in.
3. Right twice, OK → reminder set (toast), label shows "Erinnerung löschen".
4. Left back to "now", Left again → chips; Right → next filter; Down → list.
5. Under Favorites type 1 0 8 → switches to All, RDS focused; OK tunes RDS.
6. "0" alone → previous channel.
7. Wait 10 s without a key → closes. Back → closes.
8. Settings > Live TV > "OK öffnet den Schnellguide" off → OK shows the controls.
9. "Live-Vorschau im Schnellguide" on → muted preview after 1.5 s; if the main picture stops, the subscription allows one connection: leave it off.

## Status
Implemented, not built, not device tested.
