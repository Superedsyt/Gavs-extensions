# Trip Music, a Kav extension

Control the music you are playing while you follow a trip, without leaving Kav.

- **A bar of buttons**: previous, play or pause, next, volume down, volume up, under navigation's row of step dots
  (the part `nav.banner`, on Kav's own glass card) and under the trip card on Home (`home.journey`). Each can be switched
  off in settings.
- **A home screen widget** ("Trip music") with the same controls as rows.
- **Optionally by itself** (off until switched on): pause the music a minute (1 to 5) before the stop you get off at, so
  you hear it, and play again when you arrive, only if it was this that paused it.

How it works (without the bridge app): the buttons send Android's media keys (`AudioManager.dispatchMediaKeyEvent`), as a headset's buttons do, to the
app that last played, and the volume keys change the music volume. No permission is needed, so it works with any music
or podcast app. The play button shows Pause while some app is playing (`AudioManager.isMusicActive`).

**The song and its progress** (title, artist, album, cover, a progress bar that moves on while it plays) come from the
companion **Now Playing Bridge** app (a separate Android app, in the now-playing-bridge folder): Android gives them only
to an app with notification access, which an extension inside Kav can't have. The bridge sends one broadcast to Kav's package
alone, and this extension, which registers a receiver for it, believes only a message with the **pairing code** the bridge
shows, put in this extension's settings. The song line is hidden when the bridge isn't sending (nothing for two minutes) or
the code doesn't match. If nothing has played for a while the media keys may do nothing: start a song in your music
app first.

The pause before you get off follows the followed trip (`kav.onTrip`; the rider must switch on "Follow your trips" on its
page) and sets one Android alarm for the moment, as Kav estimates it. Uses `part.nav.banner`, `part.home.journey`,
`trips.follow`, `widget.provide` and declared settings. Needs Kav 5.2 (minKav 48).

    kavx check .
    kavx bundle . --out trip-music.kavb

## If the buttons don't work

Android decides which app gets a media key, and may not route one sent from Kav to your music app. So when the **Now Playing
Bridge** app is running, the buttons go to it instead (through a PendingIntent it sends with each message), and it presses
play, next and previous on the music app's own session (`MediaController.transportControls`), the call music apps are built
to answer. Only if the bridge isn't running does it fall back to the media key. Volume changes directly either way.
