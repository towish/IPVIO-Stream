# T-124 — Bell-style guide navigation: one time column, no holes (2026-12-05)

Maintainer, with two TV photos: in the full guide, moving down is chaos — the selection jumps
left-right-left across the rows and the thread is lost; and the holes between shows do not help
navigation either. He wants the Bell guide's behaviour.

Diagnosis (code read before touching): Left/Right inside a row was already deterministic
(show to show), but Up/Down was left to Compose's spatial focus search — with every row's shows
starting and ending at different times, "down" landed on the geometrically nearest block, which
is how the selection zigzagged. And the provider EPG rarely tiles: rows had empty spans with
nothing to land on at all.

- GuideNavLogic.verticalTarget (pure, tested): the target of an Up/Down step is the show of the
  row above/below that COVERS the anchor moment; fallback = nearest start. The anchor is the start
  of the show the vertical run began on and is kept across consecutive vertical steps (reset by a
  horizontal move or a channel-cell focus), so a long show in between cannot drift the column.
- PlayerGuide: blocks intercept Up/Down and call Guide.moveVertical, which scrolls the target row
  into view if needed and focuses the computed block (retry loop while the row composes; falls
  back to the row's channel cell while its program loads). The list-end wrap (#107) and the held-key
  throttle stay as they were. Every row registers its blocks + focus requesters with the guide.
- GuideGapLogic.fill (pure, tested): the rows are rendered as a full mosaic — every hole of at
  least 60 s between shows (and at the row window's head/tail) gets a filler block labelled
  "Programme indisponible" (EpgEntry.filler). Fillers are focusable and navigable like shows;
  OK on a filler just watches the channel (no reminder, no archive), the detail panel shows the
  channel itself, and a filler never gets the "now" progress bar or the archive icon.
