# T-110 – Guide collections: anchors, exclusions, short keywords

Branch `guide-filtres` (DubTvP fork). Maintainer's request (5 Dec 2026, in French): collections filter badly, e.g. "UK: BBC IPLAYER SERIES 5 ᴿᴬᵂ" lands in "Postes québécois" through the keyword "series".

## Analysis (default collections run on `catalogue-8k.csv`)
"Postes québécois" had 254 channels, 93 of them wrong: 86 through "series" (US/UK series channels), 1 through "historia" ("HISTORIAN"), 6 separator lines through the category word "fr". Also wrong: "CA EN: TVA QUEST", "CA EN: TELETOON", "CA EN: ICI EXPLORA". No "CA FR" channel was missing. "Sports Canada" also took US regional Sportsnet channels.

## Change (`GuideCollections.kt`)
- Keyword grammar (stored as typed, the storage format is unchanged): `^kw` = only at the first word, `-kw` = exclusion (wins over every match; name exclusions on the name, category exclusions on the category), keywords of up to 3 letters match the whole word or the word plus digits ("rds" → "RDS2", not "RDSX"); longer keywords keep the word-start rule.
- Quebec default: `^ca fr`, the station names, `cinepop`, `-^ca en`; category `quebec`, `fr`, `-^us`, `-^uk`, `-ppv`. Sports Canada: category adds `-^us`, `-^uk`.
- Migration: a default collection still carrying the exact keywords of an earlier release (before 8K, T-038) gets the new ones, only on an untouched default list. Edited keywords are never changed. Prefs `ipvio_guidecoll` key `l` unchanged.
- `MAX_KEYWORDS` (editor field length) 200 → 400: the Quebec default alone is 200 characters.

Result on the catalogue (Kotlin, desktop JVM): "Postes québécois" 159 channels = all 134 "CA FR" + 25 French "CA:" copies, 0 US/UK. No channel lost by the short-keyword rule in NHL, NFL, NBA, Baseball, Course auto, Sports Canada. Sports Canada still holds ~219 pay-per-view event slots of the "CA" groups (left to the user: add `-ppv`).

## Risks
- Visible change to collection content (wanted). A user who typed a keyword starting with "-" or "^" before now gets the new meaning.
- The editor has no hint for the new syntax (a UI string would need every dictionary); documented here and in `docs/FEATURES.md` is a follow-up.

## Tests
New `GuideCollectionKeywordTest` (8 tests): prefix parsing, anchor, short-keyword rule, exclusion wins, Quebec default against US/UK/CA EN/PPV names, Sports Canada, migration from T-038 (idempotent), edited keywords and extended lists left alone. All existing collection tests unchanged and passed (except `kanadaGruppenZuerst`'s end-to-end part and `cacheFavoritBleibt`, not run here: they need Compose / Android classes; they run in Gradle). Not run: Gradle, device.

## Device test steps
1. Install over the current version; open the guide. Expected: "⚜ Postes québécois" lists only Québec channels; no BBC iPlayer, Sky, Disney+ series.
2. Collections > edit "Postes québécois": the keywords show the new list (only when the collection was never edited).
3. Create a collection "Test" with keyword `^uk` and `-bbc`: UK channels without BBC.

## Status
Implemented, not built, not device tested.
