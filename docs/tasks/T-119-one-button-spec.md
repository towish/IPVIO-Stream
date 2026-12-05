# T-119 — ONE button spec for the three player menus (2026-12-05)

Maintainer's verdict on 1088/1089: "no coherence in the 3 menus — different buttons, different
colors, different sizes." He was right; each menu had grown its own values:

| | OK dock | quick rail | full-guide rail |
|---|---|---|---|
| circle | 42 dp | 42 dp | **52 dp** |
| idle fill | white 14 % (PT.BtnBg) | **transparent** | white 8 % |
| idle icon tint | white | light grey | **Muted (blue-grey)** |
| pill glass | 0x8C0D101A | 0x9E0B0E17 | 0x9E0B0E17 |
| icon | 21 dp | 19 dp | 22 dp |

## The spec (PlayerTheme.kt — DockCircle / DockIcon / DockEmoji / DockIdle / DockGlass / DockGlassBorder)

- Circle **42 dp** everywhere; icon **21 dp**; emoji **17 sp**.
- Idle fill **white 10 %** (DockIdle), icon **white**; applied filter/category = **Accent1 red**;
  focus = **white circle, dark icon** (already PRoundButton's behaviour).
- Pill: **DockGlass** 0x9E0B0E17, border 0x2EFFFFFF, padding 8×10, item spacing 8 dp — all three menus.
- `PRoundButton` takes a `bg` parameter (default PT.BtnBg, so the VOD bar is unchanged);
  `DockButton` passes DockIdle. The full-guide rail circles use the same tokens directly.
- The favorites star in the full-guide rail lost its gold idle tint (the quick guide's star is white too).

## Also in this round

- The full guide's veil is **neutral** now: the theme background "Marineblau" (BRAND_NAVY) tinted the
  whole guide blue; the mockups' veil is near-black navy → `Color(0xFF05070C)` at 35 %.
- GuideDetailPanel: a channel without program data now shows the channel itself ("Kein Programm
  verfügbar") instead of the how-to text; the open-state fill also sets the channel when its entry
  list is empty.
