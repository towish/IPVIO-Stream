# T-114 – Live controls: transport trio always there, chips reachable, controls no longer clipped

Maintainer feedback on device (5 Dec 2026, with photos):
1. The OK menu (live controls) had NO pause / rewind / forward buttons on his
   provider (no catchup, timeshift off): pause was missing entirely, the seek
   buttons only render with a timeshift buffer or a catchup archive.
2. In the quick guide he could not reach the filter chips at the top.
3. The controls looked clipped at the bottom edge ("rogné") and plain.

## Changes
- PlayerScreen live row: rewind / pause / fast-forward are now ALWAYS shown,
  in this order, before the configurable buttons. Pause = togglePlay (works on
  every live stream; the app already tracks "behind live" and offers
  "Back to live"). The jumps try, in order: the timeshift buffer
  (LiveTimeshift.seekBy), the catchup archive (rewindLive), then the player's
  own live window (seekTo within the seekable window); forward at the live
  edge flashes "LIVE". `firstBtn` is now always "seekback".
- QuickGuide: Up is now a real navigation key — from a later show it returns
  to "now", on the FIRST channel of the list it moves up to the filter chips
  (QuickGuideLogic.upToChips, tested), on the chips it stays. Down from the
  chips returns to the list. The Left path to the chips is unchanged.
- Controls look: bottom scrim is taller (400 dp) and darkens earlier; the
  controls column gets +24 dp bottom padding so the focused button's label
  row is never cut by the TV edge / overscan (live and VOD share the column).
- The bottom-right hint still said "Left: channel list" (stale since T-113):
  new key "Links: Schnellguide · Rechts: TV-Guide · …" with translations in
  the new DictT114 (all languages, drafted), registered like DictT111.

## Status
Implemented; CI build + maintainer device check (in-app update).
