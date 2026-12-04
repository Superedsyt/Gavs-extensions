# Commute Coach, a Kav extension

Learns the trips you repeat and, around the time you usually make them, puts the next one on Home: when to leave,
which line, and how late it is running. Tap the card for the steps and to open the trip in Kav's planner. A pinned-able
page lists every place it has learned a routine for.

How it decides: every trip Kav shows in `kav.trips()` is copied into this extension's own history on the phone
(Kav's Recent trips list is short). Trips to the same place (within 300 m) are grouped; a group scores higher the more
recent its trips are, the closer they were to the current time of day and the same kind of day (Sun-Thu, Fri, Sat).
The best group above your threshold is planned from your phone's last known location (or, without it, from the start
you most often used) with `kav.plan`, which gives live times.

## Reminders

A few minutes before a routine trip (15 by default, 5 to 60 in settings), Commute Coach posts one notification: "Usual
trip to Work. Leave by 08:05 - line 18 at 08:12 - running 3 min late". Tapping it opens Kav.

- One Android alarm (`kav.alarm("remind", ...)`) is always set for the next routine in the coming three days: the
  usual times of day (the middle of each cluster of trips in the last 90 days, for that kind of day) that pass the same
  score test as the Home card.
- When it rings, the trip is planned with `kav.plan` for live times. If the planner doesn't answer, it tries again in
  5 minutes while the reminder is still current.
- A routine is told once a day; nothing is sent when your last known location is within 400 m of the place.
- The alarm is set again each time Kav starts, every three hours when history is synced, and when you change a setting.
  Android may hold an inexact alarm a few minutes, and a restart of the phone drops alarms until Kav is opened again.
- It needs Android's notification permission for Kav (the app), which an extension can't ask for.

Uses: `trips.history`, `slot.home`, `page.provide`, settings, notifications, alarms, and the phone's last known location
(read only while Home is open or a reminder is being made, and only if Kav already holds location permission). Needs Kav 5.2 (minKav 48). The rider must switch on
"Read your trip history" on the extension's page.

    kavx check .
    kavx bundle . --out commute-coach.kavb
