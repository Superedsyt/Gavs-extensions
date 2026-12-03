# Commute Coach, a Kav extension

Learns the trips you repeat and, around the time you usually make them, puts the next one on Home: when to leave,
which line, and how late it is running. Tap the card for the steps and to open the trip in Kav's planner. A pinned-able
page lists every place it has learned a routine for.

How it decides: every trip Kav shows in `kav.trips()` is copied into this extension's own history on the phone
(Kav's Recent trips list is short). Trips to the same place (within 300 m) are grouped; a group scores higher the more
recent its trips are, the closer they were to the current time of day and the same kind of day (Sun-Thu, Fri, Sat).
The best group above your threshold is planned from your phone's last known location (or, without it, from the start
you most often used) with `kav.plan`, which gives live times.

Uses: `trips.history`, `slot.home`, `page.provide`, settings, and the phone's last known location (read only while
Home is open, and only if Kav already holds location permission). Needs Kav 5.2 (minKav 48). The rider must switch on
"Read your trip history" on the extension's page.

    kavx check .
    kavx bundle . --out commute-coach.kavb
