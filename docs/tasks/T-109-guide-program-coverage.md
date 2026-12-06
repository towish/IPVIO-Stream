# T-109 – TV guide: "Programme indisponible" on channels that have a guide

Branch `guide-filtres` (DubTvP fork). Maintainer's request (5 Dec 2026, in French): almost every channel shows "no program", even TVA and RDS. Provider "IPTV 8K" (Xtream): 1,673 of 18,215 live channels have an `epg_channel_id`; guide from the provider's `xmltv.php`.

## Analysis (code reading; the real `normName` run in Kotlin; dedup simulated on `catalogue-8k.csv`)
1. **Dedup drops the copy with the guide ID** (`LiveDedupLogic.better`: favorite > quality > guide ID). "CA FR: TVA HD" (no ID) beats "CA FR: TVA" (ID). 21 kept channels lost their ID although a sibling had one, among them TVA, TVA Sports, Super Écran 2, Historia, Cinépop, ICI Explora.
2. **Name matching misses the provider's tags** (`EpgMatchLogic.normName`): "CA FR: TVA HD" → "cafrtva" (two tags, only one was stripped), "CA: TVA SPORTS" → "catvasports" (CA is no language for `LangTagLogic`), "UK: BBC ONE ᴴᴰ" → "bbconeᴴᴰ" (NFD keeps superscript letters).
3. **Ambiguous names**: `countryFits("ca", "fr")` was false, so a French channel with a Canadian guide ID that shares its name with another guide channel got nothing.
4. **`hasGuide`** (`PlayerGuide.kt`) counted only the tvg-id: name-matched channels disappeared with "guide only".

## Change
| File | Change | Cause |
|---|---|---|
| `LiveDedupLogic.kt` | The kept copy without a guide ID takes the ID of the best dropped copy of the same channel; its own ID, its channel ID and the ranking are unchanged | 1 |
| `EpgMatchLogic.kt` | `normName`: strips 1–3 upper-case country / language tags before ":" or "|" ("CA FR: ", "CA: ", "UK| ") when each is a known country or language; NFKD before lower case; `leadCountry` | 2 |
| `EpgMatchLogic.kt` | `countryFits`: "fr" accepts "ca"; `pick`: when several (or no) candidates fit the language, the one with the country of the name's tag wins; `Channel.country` | 3 |
| `PlayerGuide.kt` | `hasGuide` uses `Xmltv.hasItem` | 4 |

Measured on the catalogue (simulation, desktop JVM): channels kept with a guide ID 991 → 1,012; "CA FR: TVA HD", "CA FR: HISTORIA HD", "CA FR: TVA SPORTS HD" now carry the ID of their sibling.

Not done: the planned diagnostics line (CA FR channels with program) needs a new UI string in every dictionary; left for a later task.

## Unknown (needs the maintainer)
- The real `<display-name>` values of the provider's XMLTV (a sample of 10–20 `<channel>` lines without URL or credentials) – to confirm the name matching for channels without any ID.
- Whether the XMLTV is cut on the Stick (status in Settings > TV guide: "gekürzt, Speicher knapp").

## Risks
- The XMLTV cache key (`EpgCacheLogic.channelSig`) changes once because tvg-ids changed: the first start after the update reloads the guide.
- A channel name starting with a country tag that is not a tag (e.g. "US: …" as part of a title) loses that word for matching only; titles shown are unchanged.
- Kept items are copies with a new tvg-id: code that compares a kept item with the undeduplicated list by equality (not by ID) would not find it. None found in the guide, the player or Live TV (they compare IDs).

## Tests
- `LiveDedupLogicTest.keptCopyInheritsTheGuideIdOfADroppedCopy` (new).
- `EpgMatchLogicTest.countryAndLanguageTagsAreStripped`, `frenchChannelsTakeCanadianIdsAndTheTagBreaksTies` (new).
- Existing `EpgMatchLogicTest`, `LiveDedupLogicTest`, `EpgCacheLogicTest` unchanged and passed here (kotlinc + minimal JUnit-compatible runner). Not run: Gradle, device.

## Device test steps
1. Install, open Settings > TV guide, reload the guide; wait for "Geladen: N Sender mit Programm". Expected: N higher than before.
2. Guide on "⚜ Postes québécois": TVA, TVA Sports, RDS, Historia, Super Écran show programs.
3. Guide option "only channels with program" on: TVA stays listed.
4. Live TV: favorites and channel numbers unchanged (TVA 103, RDS 108).

## Status
Implemented, not built, not device tested.
