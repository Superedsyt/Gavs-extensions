# Followed Trip Widget

A native Kav API 5 extension that shows the trip currently followed in Kav on an Android home-screen widget.

## Features
- Origin and destination
- Current navigation step (walking, waiting, riding or arriving)
- Current transit line when Kav supplies it
- Kav's estimated arrival time
- Next step when the widget has room
- Step progress

The widget updates on followed-trip events (start, step changes, replans and ETA changes) and clears when the trip ends.

## Setup
1. Enable the extension in Kav.
2. Open its page under Settings → Extensions.
3. Enable **Follow your trips**. This permission is off until you turn it on.
4. Add **Followed Trip** to the phone's home screen from the extension page, or add a Kav extension widget and select it.
5. Start following a trip from a trip's page in Kav.

## Build on Windows
Requires Kav extension kit (`kavx`), Node 22.2+, JDK 17+, Android SDK platform 36/build-tools 36, and Kotlin compiler 2.2.10.

```powershell
kavx check .
kavx bundle .
```

## Compatibility
Kav 5.2 or newer (`minKav: 48`), API 5.

## Privacy and limitations
Uses Kav's documented `trips.follow` event API; it does not independently track GPS. The latest trip event is stored locally in private SharedPreferences so Android can redraw the widget. Updates depend on Kav receiving trip events and Android refreshing widgets. Compilation and on-device testing have not been performed here.
