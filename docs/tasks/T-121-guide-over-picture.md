# T-121 — The full guide opens OVER the fullscreen picture (2026-12-05)

Maintainer: "your right-arrow guide does not display over the picture as it should — it displays
as before, with the picture small in the corner." He was right: the G2 redesign (T-117) only
restyled the guide's surface; the player still shrank the video into a 400 × 225 dp box at the
top right whenever the guide opened, and the guide's background cut a matching PiP hole.

- PlayerScreen: the `showGuide` branch of `videoMod` is gone — the video keeps its normal
  fullscreen layout (and the user's aspect mode) while the guide is open; `sized` no longer
  excludes the guide state.
- PlayerGuide: the drawBehind PiP hole is gone — one even neutral veil (0xFF05070C at 35 %)
  over the whole screen, the picture playing behind it, as in the G2 mockup.
