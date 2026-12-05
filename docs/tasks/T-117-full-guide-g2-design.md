# T-117 — Full TV guide: G2 design (icon rail + floating grid)

Status: implemented 2026-12-05 (maintainer picked G2 of the full-guide design round:
the same icon rail as the quick guide, a floating grid, white focus — coherent with T-115/T-116).

## What changed (PlayerGuide.kt only; no logic changes)

- **Categories → icon rail**: the 206 dp list panel became an 84 dp glass pill (navy glass, thin border).
  One 52 dp circle per category: its AIcon (star gold when idle), or the first two letters for provider
  groups (often a country code: CA, US, UK). Focused circle = white with dark icon; shown category = red.
  Focus, hover-preview (the grid follows after a rest), OK and Left behaviour are unchanged — the grid
  header still names the shown category, so nothing is lost by hiding the names.
  (GuideCatRow is kept in the file, now unused, for reference.)
- **Grid floats**: the grid container's glass background and rounding are removed; the page veil behind
  the guide is lighter (Bg alpha 0.97 → 0.90) so the picture shows through a little more.
- **White focus everywhere**: the focused channel cell is a white pill (dark name, red number), and the
  focused show block is white with dark title/time (its progress bar and bell/archive icons turn red to
  stay visible). Other blocks keep their opaque navy fills (round-14 rule: no translucent block texts).
- The "now" line is DubTvP red now (was Accent2 gold), as in the design.
- **Detail panel is bare**: the card background/border of GuideDetailPanel are gone; its content
  (status, title, progress, description, show picture) is unchanged.

## Notes

- All navigation, wrap-around, archive/seek keys, settings popup and the collection editor are untouched.
