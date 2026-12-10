# Speak the Board, a Kav extension

A **Listen to departures** row on every stop board (`slot.stop`). Tap it and the next departures are read aloud with
Android's own voice, in Kav's language: "Line 18 to Azrieli, in 4 minutes. Line 480 to Herzliya, in 11 minutes." Tap it again
to stop. Live times are used where Kav has them; a cancelled bus is said to be cancelled; for trains the platform is said.
Settings: how many departures (1 to 6), speed, whether to start by itself when a board opens (off by default; once every two
minutes per stop), the stop's name first, the platform.

The departures come from `kav.departures` (Kav's own server or the phone's timetable), off the main thread. If the phone has
no voice for the language, a line says so in the log: add one in Android's Text-to-speech settings. Works with TalkBack.
Needs Kav 5.2 (minKav 48).
