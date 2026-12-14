# Now Playing Bridge

**A small Android app that tells the Kav app what your music is playing, and carries your button presses back.**
It is the companion to the **Trip Music** Kav extension.

> Status: source project, not built or tried on a phone yet. Open it in Android Studio to build it.

## What it does

- Reads what your music app is playing: **title, artist, album, cover, the length, where you are in it, and whether it's
  playing or paused**.
- Sends that to the **Kav app** on the same phone, a moment after every change (a new song, a pause, a seek) and every 15
  seconds, so Trip Music can show it.
- Takes **play, pause, next and previous** from Trip Music and presses them on your music app.
- Sends nothing over the internet. It has no internet permission.

## Why it exists

Android gives a song's title, artist and position only to an app that has **notification access**, a setting you turn on
yourself. A Kav extension runs inside Kav and can't have it. So this app has it, and passes the details to Kav. It does not
read your notifications: it uses the access to list the active media sessions, and watches them.

## Set up

1. Open this folder in **Android Studio** (it fetches Gradle 8.9 for you), then **Build, Build APK**, and install the
   APK. (Android Gradle plugin 8.7.3, Kotlin 2.0.21, compile and target SDK 35, minimum SDK 26.)
2. Open **Now Playing Bridge**:
   - **1. Notification access**: tap the button and turn Now Playing Bridge **on** in the list.
   - **2. The Kav app**: tap **Choose the Kav app** and pick it from the list of apps. The app can't know Kav's name, so you
     pick it once (apps named like Kav come first).
   - **3. Pairing code**: copy the 8-character code and paste it into Trip Music's settings in Kav. **Make a new code**
     if you want to change it (then enter the new one in Trip Music).
3. Play a song. The screen shows what is being sent and when.

The screen also has **Send the cover picture too** (on by default) and test buttons, **Play / pause**, **Next** and
**Previous**, that work without Kav: if they work, the app's side is fine.

## What it sends

One broadcast to the Kav package alone (`Intent.setPackage`), action `org.example.nowplayingbridge.NOW_PLAYING`:

| Extra | Meaning |
| --- | --- |
| `token` | the pairing code. Trip Music ignores anything without its own |
| `pkg`, `title`, `artist`, `album` | the music app and the song |
| `duration`, `position` | milliseconds (`duration` is 0 when the app doesn't say) |
| `positionAt` | wall-clock ms at which `position` was true, so the receiver can keep the bar moving |
| `speed`, `state` | playback speed; state: 3 playing, 2 paused, 1 stopped, 0 nothing, 6 buffering |
| `trackKey` | changes with the song, so the receiver knows when to take a new cover |
| `art` | a 96-pixel JPEG of the cover (a few KB), when there is one and the option is on |
| `sentAt` | when it was sent |
| `control` | a `PendingIntent` to this app's `ControlReceiver`: the way back (see below) |

If several apps have a session, it reports the one that is **playing**, else the first with a song.

## How the buttons get back

Each message carries a **mutable, explicit `PendingIntent`** (`getBroadcast`, to `ControlReceiver`). Trip Music fires it with
a command (`play`, `pause`, `toggle`, `next`, `previous`) and the pairing code. A PendingIntent works without Kav having to
be able to see this app, and `ControlReceiver` isn't exported, so no other app can use it. The receiver checks the code, then
the running listener calls **`MediaController.transportControls`** (`play()`, `pause()`, `skipToNext()`, `skipToPrevious()`)
on the playing session. With no session to talk to, it presses the media key as a fallback.

## Privacy and safety

- **Nothing leaves the phone.** The only recipient is the Kav package you chose.
- **The pairing code** stops another app from sending Kav fake songs, or pressing your buttons.
- Notification access lets Android give an app *all* notifications; this app only touches the media sessions, and its source
  is small enough to read: `NowPlayingListener.kt` is the part that uses it.
- You can turn notification access off in Android's settings any time; the buttons and song line then stop.

## Troubleshooting

| What you see | Try |
| --- | --- |
| "Off" next to notification access | Turn it on in the list; if the app is missing from the list, reinstall it |
| "Nothing playing" while music plays | The music app doesn't publish a media session (rare), or a different app holds it |
| "Last sent" never changes | Choose the Kav app; make sure notification access is on |
| Song shows in the app but not in Kav | The pairing code in Trip Music must be this one; Kav must be running (the extension receives only while Kav's process is alive) |
| The app's test buttons work but Kav's don't | The way back: tell me, and I'll look at that part |
| No cover | The music app gives none, or **Send the cover picture too** is off |
| Battery | The listener wakes for changes and every 15 seconds; the messages are a few KB |

## For developers

- `NowPlayingListener.kt`: a `NotificationListenerService`; registers an `OnActiveSessionsChangedListener` and a
  `MediaController.Callback` per session; coalesces changes for 250 ms; heartbeat every 15 s; `command()` runs a button.
- `Snapshot.kt`: reads a `MediaController` into one object; converts `PlaybackState.lastPositionUpdateTime` (elapsed
  realtime) to wall-clock; scales and caches the cover by `trackKey`.
- `Bridge.kt`: builds and sends the broadcast; `ControlReceiver.kt`: takes the commands; `Settings.kt`: the Kav package,
  the code, the cover option; `MainActivity.kt`: the one screen.
- `AndroidManifest.xml` declares the listener (`BIND_NOTIFICATION_LISTENER_SERVICE`), the non-exported receiver, and a
  `<queries>` entry for apps with a launcher icon, so the list of apps can show Kav.
- The gradle wrapper jar and `gradlew` are not included; Android Studio makes them from `gradle-wrapper.properties`.
