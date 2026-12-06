# T-122 — Quick guide: a real filter behind the menu (2026-12-05)

Maintainer, on the device: in the left-arrow menu "the writing gets lost in the picture behind".
The T-116 veil was black 35 % → 20 % → transparent over 1050 px — over a bright show the list and
preview texts washed out.

- The veil is now the full guide's neutral tint (0xFF05070C) in four stops — 70 % at the left edge,
  40 %, 15 %, transparent — spread over 1500 px: firm under the rail and the channel list, gentle
  behind the preview text, gone before the right edge. Still a gradient, no panel.
