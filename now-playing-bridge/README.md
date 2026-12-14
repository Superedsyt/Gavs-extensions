# Now Playing Bridge (companion app)

A small Android app that reads what your music app is playing, and sends it to the Kav app on the same phone, for a Kav
extension (Trip Music 1.1) to show: the song, the artist, the album, the cover and where in the song you are.

## Why an app

Android tells what another app is playing only to an app that has **notification access** (a setting the user turns on).
A Kav extension runs inside Kav and can't have that, so this app has it and passes the answer on. It does not read your
notifications: it uses the access to list the active media sessions and watch them.

## How it sends

`NowPlayingListener` (a `NotificationListenerService`) watches the active `MediaController`s: a new song, a pause, a
seek, and every 15 seconds. It reports the one that is playing (else the first with a song). `Bridge` sends one broadcast,
action `org.example.nowplayingbridge.NOW_PLAYING`, aimed at the Kav app's package alone (`Intent.setPackage`), with extras:

| extra | meaning |
| --- | --- |
| `token` | the pairing code, shown on this app's screen; the extension ignores anything without its own |
| `pkg`, `title`, `artist`, `album` | the music app and the song |
| `duration`, `position` | milliseconds |
| `positionAt` | wall-clock ms (since 1970) at which `position` was true |
| `speed`, `state` | playback speed; `PlaybackState` state (3 playing, 2 paused, 1 stopped, 0 nothing, 6 buffering) |
| `trackKey` | changes with the song |
| `art` | 96-pixel JPEG of the cover (a few KB), when there is one and "send the cover" is on |
| `sentAt` | wall-clock ms the message was sent |
| `control` | a `PendingIntent` to this app's `ControlReceiver`, for the extension's buttons (see below) |

Progress between messages is worked out by the receiver: `position + (now - positionAt) * speed` while playing.

## Set up

1. Open this folder in **Android Studio** (it fetches Gradle and makes the wrapper), then Build > Build APK, and install.
2. Open the app. **Notification access**: turn on Now Playing Bridge in the list it opens.
3. **The Kav app**: choose it from the list (apps with a launcher icon; ones named like Kav come first).
4. **Pairing code**: copy it, and put it in the extension's settings (Trip Music: Pairing code).
5. Play a song. The app's screen shows what it is sending; the extension shows it in Kav.

Nothing goes to the internet. The only receiver is the Kav package you chose. minSdk 26, targetSdk 35.

## The buttons (the way back)

Each message to Kav carries a mutable, explicit `PendingIntent` (`getBroadcast`, to `ControlReceiver`). The extension fires it
with extras: the pairing code and a command (`play`, `pause`, `toggle`, `next`, `previous`). A PendingIntent works without Kav
having to see this app (package visibility), and the receiver isn't exported, so no other app can use it. `ControlReceiver`
checks the code and hands the command to the running listener, which calls `MediaController.transportControls` on the
session that is playing (`play()`, `pause()`, `skipToNext()`, `skipToPrevious()`): the call music apps expect from a
remote. With no session to talk to it presses the media key instead. The app's own screen has Play/pause, Next and Previous
buttons to test this without Kav.
