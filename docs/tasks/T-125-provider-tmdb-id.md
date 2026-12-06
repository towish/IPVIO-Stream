# T-125 — The external sources are back: the provider's TMDB id is used (2026-12-05)

Maintainer: "I seem to have lost the external sources for series and movies — can you check?"

Diagnosis (verified, not guessed):
- The "Sources web" button needs a TMDB id > 0 from the detail page's meta. That meta came from
  MetaRepo's TMDB title search. When the search finds nothing, the fallback (ProviderInfo) builds
  a meta with tmdbId = 0 — and the button vanishes.
- The new provider (CandyCloud) names titles "FR - Title (2026)" / "FR - Title (2026) (FR)",
  which defeats the title search often; its 2026 rows are also full of titles TMDB barely knows.
  The old provider's plainer names matched, so the button was there.
- But CandyCloud sends the exact TMDB id with every title (field "tmdb": measured 429/429 movies
  and 210/210 series in the FR categories). The app already parsed it for movies (T-076, dedup)
  and then never used it for the meta. For series the id was not even carried into the list.

Fix:
- MetaRepo.basic: when the item carries a provider TMDB id, that record is fetched directly
  (/movie/{id} or /tv/{id}) and used — before the stored title-search miss and before the search.
  The title search remains the fallback for titles without an id.
- XtreamLogic: Series gains the tmdb field (parsed like the movies'), and lazyEntry/episodeEntry
  write it as the tmdb="…" attribute, so series items carry it after the next playlist reload.

Note for the device: movies benefit at once (their items already carry the id); series pick the
id up when the playlist is next reloaded from the provider.
