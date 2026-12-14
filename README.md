# Trip Music

**A Kav extension that puts your music controls in the trip you're following.**
Play, pause, skip and change the volume without leaving Kav, and, with the companion app, see the song, the artist, the
cover and how far into it you are.

> Status: source only. It has not been built or tried on a phone yet. Build it with `kavx` (see below).

## What you get

| Where | What |
| --- | --- |
| Under navigation's row of step dots | The song line (with the companion app) and a row of buttons |
| Under the trip card on Home | The same, on a card |
| A home screen widget, "Trip music" | The song (with the companion app), Play/Pause, Next, Previous, Volume up, Volume down |

The buttons are previous, play or pause, next, volume down and volume up. The play button shows Pause while something is
playing. They work with any music or podcast app. The song line shows the cover, the title, the artist and album, and a
progress bar with the time (`1:12 / 3:45`) that keeps moving while the song plays.

### Optional: pause before your stop

Switch on **Pause the music before I get off** and Trip Music pauses a minute (1 to 5) before the stop you get off at, so
you hear it. Switch on **Play again when I arrive** and it resumes when the trip arrives, but only if it was Trip Music that
paused it. Both are off until you turn them on. They need **Follow your trips** (see Setup).

## How it fits with the companion app

```
 your music app ──▶ Now Playing Bridge app ──▶ Trip Music (inside Kav)
   (Spotify, …)      reads the song and         shows it, and sends your
                     where you are in it         button presses back
                                                        │
 your music app ◀── Now Playing Bridge app ◀────────────┘
                      presses play, next, …
```

- Android tells **what's playing** (title, artist, progress) only to an app that has *notification access*. An extension
  inside Kav can't have that, so the **Now Playing Bridge** app (a separate app, in this package's sibling folder) has it and
  sends the details to Kav.
- Button presses go back the same way: through the bridge app, which presses play, next and previous on the music app's own
  controls, the call music apps are built to answer.
- **Without the bridge app** the buttons fall back to Android's media keys, as a headset's buttons work. Android may not
  route a key sent from Kav to your music app, so play, next and previous can fail. Volume always works. There is no song
  line.

## Setup

1. **Build and install the extension**: `kavx check .` then `kavx bundle . --out trip-music.kavb`, and add the file in Kav
   under Settings, Extensions, Sources, +, Add a bundle file. Switch the extension on.
2. **Build and install the bridge app** (see its README), turn on its notification access, choose the Kav app in it, and copy
   its **pairing code**.
3. **Open Trip Music's settings** in Kav and paste the code into **Pairing code from the Now Playing Bridge app**.
4. **For the pause and resume options**: on the extension's page, switch on **Follow your trips**, then press Start on a
   trip's page when you set off.
5. Play a song. The song line appears in a few seconds.

## Settings

| Setting | Default | What it does |
| --- | --- | --- |
| Controls under navigation's step dots | on | Shows the bar in the navigation view |
| Controls under the trip card on Home | on | Shows the bar on Home's trip card |
| Show the song and its progress | on | The song line (needs the bridge app) |
| Pairing code | empty | The bridge app's code. Nothing is believed without it |
| Pause the music before I get off | off | Pauses before your stop |
| Pause this long before getting off | 1 min | 1 to 5 minutes |
| Play again when I arrive | off | Resumes at the end, only if Trip Music paused it |

## If something doesn't work

| What you see | What to check |
| --- | --- |
| Buttons do nothing | Is the bridge app running, with notification access on and the pairing code entered? Try the test buttons on the bridge app's own screen first. If those work, the way back from Kav is the problem: tell me which one fails |
| No song line | Code wrong or missing; bridge app has no Kav app chosen; nothing playing; the music app doesn't expose its song (a few don't); two minutes without a message hides it |
| The bar shows no progress | Some music apps report no length, so there's nothing to fill |
| Play and pause icon is behind | It looks again 0.8 seconds after a press; a slow music app can take longer |
| Pause before I get off never fires | **Follow your trips** must be on and the trip started with Start; the pause is set for the moment Kav estimates you'll get off |
| It works on a trip but not on Home | Turn on *Controls under the trip card on Home* |

## Privacy

Everything stays on the phone. The only messages are between the bridge app and Kav, sent to Kav's package alone, and
Trip Music believes only a message that carries the pairing code you set. It never sends your listening anywhere, and it
has no network permission of its own.

## Limits

- It can't change what the music app plays, only press its buttons (and, with the bridge, report what is playing).
- The song name and progress exist only with the bridge app running and Kav running.
- Progress between messages is worked out (`position + time passed × speed`) and is corrected every 15 seconds, so after a
  seek or an ad it can be a moment off.
- Needs Kav 5.2 (`minKav` 48). Uses the parts `nav.banner` and `home.journey`, `trips.follow`, `widget.provide`, a broadcast
  receiver for the bridge, and declared settings.

## For developers

- `Control.kt`: sends each command through the bridge's `PendingIntent` (`NowPlaying.control`), or the media key if there
  isn't one. Volume is `AudioManager.adjustStreamVolume`.
- `NowPlaying.kt`: a dynamic `BroadcastReceiver` for action `org.example.nowplayingbridge.NOW_PLAYING`, registered exported;
  messages without the right `token` extra are dropped; strings are capped; the cover (≤ 60 KB) is kept per `trackKey`.
- `SongView.kt`, `MusicBar.kt`, `Glyphs.kt`: the views, drawn in Kav's theme colors.
- `Auto.kt`: pause before the stop (one `kav.alarm("pause", …)` set from the trip's `alightAt`) and resume at the end.
- `Widgets.kt`: the widget rows; a tap's command is run by `tapped`.

```
kavx check .
kavx bundle . --out trip-music.kavb
```
