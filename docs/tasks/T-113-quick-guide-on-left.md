# T-113 – Player keys: OK = controls again, Left = quick guide

Maintainer feedback on T-111 (5 Dec 2026, on device): OK must give the
playback options (pause, rewind, forward), not the quick guide. His map:
**Left = quick guide, Right = full guide, OK = controls.**

## Change (PlayerScreen.kt root key handler, live TV)
- OK (DirectionCenter/Enter): always `controls = true` — the T-111
  `quickOk` branch is gone.
- Left: opens the quick guide (`showQuick`) instead of the old channel
  list; Boomer mode keeps the channel list. VOD unchanged (seek).
- Right: unchanged — already opened the full guide.
- The now-dead `LiveSettings.quickOk` (T-111) is removed, with its
  Settings toggle ("OK öffnet den Schnellguide"); the quick guide's live
  preview toggle stays. The DictT111 strings stay in the dictionaries
  (harmless, consistency intact).

## Status
Implemented; device check by the maintainer (in-app update to this build).
