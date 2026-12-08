# Followed Trip Screen Awake

Keeps the Android display awake while a trip is being followed in Kav.

## How it works
- Uses Kav API 5's `trips.follow` events to know when a followed trip starts, changes step, or ends.
- Adds a transparent, touch-through `screen.overlay` view and sets Android's `View.keepScreenOn` only while the selected trip condition is true.
- By default, it keeps the screen on only during a `ride` step (on board a bus/train), not while walking or waiting.
- Releases the request when the trip ends or the maximum screen-on timer expires.
- Does not use a background service or a partial wake lock.

Android honours `keepScreenOn` only while Kav's Activity/window is visible. This extension cannot keep the display on after you leave Kav, and it does not prevent manual screen-off/lock actions. See Android's documentation: https://developer.android.com/develop/background-work/background-tasks/awake/screen-on

## Settings
- **Keep screen on during followed trips** — master switch, on by default.
- **When to keep the screen on** — only while riding (default), or throughout all followed-trip steps.
- **Maximum screen-on time** — 15 to 180 minutes (default 120), as a safety limit if trip tracking does not end cleanly.

## Setup
1. Install and enable the extension in Kav.
2. Open Settings → Extensions → Followed Trip Screen Awake.
3. Enable **Follow your trips** on the extension page. This permission is off until you turn it on.
4. Leave Kav open during the trip. The screen stays awake only while Kav is visible and the followed-trip condition is met.

## Build on Windows
Requires Kav extension kit (`kavx`), Node 22.2+, JDK 17+, Android SDK platform 36/build-tools 36, and Kotlin compiler 2.2.10.

```powershell
kavx check .
kavx bundle .
```

## Compatibility
Kav 5.2 or newer (`minKav: 48`), API 5.

## Battery note
Keeping the display on uses more battery. The default is ride-only, with a two-hour safety limit. Turn the master switch off when you do not need it.

Source ZIP only; compilation and on-device testing have not been performed here.
