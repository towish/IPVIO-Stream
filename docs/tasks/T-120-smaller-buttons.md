# T-120 — Buttons halved, one icon size in the dock (2026-12-05)

Maintainer's verdict on 1090: the buttons are still far too big — "reduce by 50%", make them
premium, coherent icons. Because the spec lives in ONE place (T-119), the halving is three values:

- `DockCircle` 42 → **21 dp**, `DockIcon` 21 → **12 dp**, `DockEmoji` 17 → **11 sp**.
- Pill padding 8×10 → 6×8 and item spacing 8 → 6 dp in all three menus; full-guide rail 66 → 40 dp wide.
- Found while doing this: five dock buttons (catchup, archive, sliders, live, programs) still carried
  **26 dp AppIcons** — the T-118 pass had only caught the PlayerIcons. All 14 dock icons are 12 dp now.
- Full-guide group monograms: 2 letters → **1 letter** at DockEmoji size, so a group glyph sits in the
  circle exactly like a collection's emoji — one glyph style per circle.
