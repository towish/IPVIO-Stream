# T-115 – Live controls as a left dock (maintainer's design pick)

After T-114 the maintainer asked for 5 visual variants of the OK menu;
he picked #4 "Dock gauche" from the mockups (5 Dec 2026).

## Change (PlayerScreen.kt, live controls only — VOD keeps its bottom bar)
- The whole live button cluster (transport trio from T-114, then the
  configurable PlayerButtonPrefs buttons, "Settings" last) moves out of the
  bottom row into a vertical glass dock: CenterStart, 28 dp from the edge,
  pill-shaped (RoundedCornerShape 999), navy glass (0x8C0D101A) with a light
  border, capped at 560 dp and vertically scrollable (focus scrolls to the
  focused button). Same buttons, same handlers, same first focus (seekback).
- The bottom block keeps the channel info, the recent channels and the
  focused button's label row, all shifted 88 dp right to clear the dock.
- The old row's "Down closes the controls" shortcut goes away with the row;
  in the dock, Down/Up move between buttons as expected.

## Status
Implemented; CI build + maintainer device check (in-app update).
