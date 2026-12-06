# T-123 — The left bar becomes the guides' rail (2026-12-05)

Maintainer: "Implement the left bar, but not the rest" — of the app-wide design mockups in the
guides' language, only the left icon rail is built now; the screens themselves stay as they are.

- Sidebar.kt: when the bar is on the LEFT and in icons-only mode, it renders as the guides' rail —
  a floating glass pill (DockGlass / DockGlassBorder) with the player menus' round buttons
  (DockCircle / DockIcon / DockIdle): current section red, focus white, the focused section's
  name in pink (0xFFFF8FA0) under the pill, exactly like the quick guide's filter name.
- Same entries in the same order (menuOrder / menuHidden, Downloads only when downloads exist),
  same anchor focus, same pick behaviour (pick → content focus), the phone-search entry becomes
  the last circle of the pill. Long menus scroll inside the pill.
- Untouched: the right and top bars, the always-with-text mode (old bar), every screen's layout,
  and the content's 92 dp left reserve. MenuIcon gained an iconSize parameter (default 26 dp —
  all existing callers render exactly as before).
