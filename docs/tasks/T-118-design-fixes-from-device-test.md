# T-118 — Design fixes from the maintainer's device test of build 1087 (2026-12-05)

Verdict on 1087: quick guide closest, OK dock "medium", full guide "respects nothing — redo it".
All three fixed here, against the approved mockups (not against taste):

## Quick guide (Left)
- Rail circles 54 dp → **42 dp** (icons/glyphs scaled with them, tighter rail padding/spacing) —
  the mockup's circles are ~4 % of the screen width, the build's were ~7 %.
- The preview column **loses its picture** (still and live preview removed; title, number · channel ·
  time, progress and "Ensuite" stay). The `quick_live` setting now has no effect in the quick guide.

## OK menu (center button)
- **Bottom fade removed**: the 400 dp bottom scrim (T-114) is gone; the controls float on the picture
  like in the mockups. (The top scrim stays.)
- Dock buttons 52 dp → **42 dp** via a new `DockButton` wrapper (icons 26 → 21 dp, record dot 20 → 15 dp);
  the VOD bar keeps the standard `PRoundButton` sizes.
- Info block type reduced ~25 % (logo 72 → 52 dp, title 26 → 20 sp, number 22 → 17 sp, show line
  18 → 15 sp, next 15 → 13 sp); the focused-button label row 14 → 13 sp.

## Full guide (Right) — redone to the G2 mockup
- Page veil Bg alpha 0.90 → **0.60**, then **0.35** (maintainer: the G2 prototype was paler still —
  the picture dominates, the veil only takes the glare off the texts).
- Show blocks are **glass** again (BlockBase/BlockPast translucent, hairline border in white 18 %);
  safe because the focused block is an opaque white pill (the round-14 overlap concern).
- Channel cells are **bare** (no glass pill, no border) — only the focused cell is a white pill.
- Rail: collections show **their own emoji** instead of the generic list icon (as in the quick guide).
- The detail panel **opens on the current channel's running show** (loaded via EpgFull at open) —
  before, it showed the empty "choose a show" hint text until the first focus rest.
