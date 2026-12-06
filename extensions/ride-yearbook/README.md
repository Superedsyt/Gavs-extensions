# Ride Yearbook, a Kav extension

Your year in rides: a picture to share and a page of numbers.

- **The picture** (1080 by 1350, drawn on the phone): the year, the number of rides, kilometers on board, hours, lines,
  your top line and stop, your longest streak and a few words about you as a rider.
- **The page** (a tab you can pin, and a sheet from a Home card): highlights, top lines and stops, a chart of the days
  of the week and of the hours of the day, buses against trains, and what your year's rider type is. Chips pick a year
  or all time.
- **Share** saves the picture to Pictures/Ride Yearbook (Android 10 and later) and opens Android's share sheet with it;
  on an older Android it shares the words alone. **Save to gallery** only saves.

## Settings

Open **Yearbook settings** on the yearbook page. You can:

- Choose whether the page opens on the current year or All time.
- Show or hide walking statistics.
- Show or hide the rider personality label.
- Show or hide the top-stop section.
- Show 3, 5 or 10 top lines and stops.

These preferences are stored locally. Hiding personality or top stops also hides them on the shareable poster. Walking remains a separate statistic and is not added to distance travelled on board.

## What it counts

Only the trips you **follow** in Kav (Start on a trip's page), once you switch on "Follow your trips" on this
extension's page: Kav never turns it on for you. When a trip ends, the rides really taken are kept: all of them when
you arrived, those before the step you were on when you ended it early. It starts from the day you switch it on; Kav
gives an extension no way to read the rides it already knows about, and the Recent trips list is searches, not rides.

A ride's distance follows its road (`leg.shape`) where Kav gives it (Kav 5.2.5 and later), else its stops, else a
straight line. Times on board are the live times when there are some. Walking is counted for finished trips only.

Everything is stored on the phone (the newest 6000 rides). "Erase my yearbook" deletes it.

## Build

    kavx check .
    kavx bundle . --out ride-yearbook.kavb

Uses `trips.follow`, `slot.home`, `page.provide` (a tab). Needs Kav 5.2 (minKav 48).


## Poster layout fix (v1.1.1)

The yearbook poster now uses a taller 1080 × 1920 canvas. The rider-personality badge is positioned after the statistics rather than at a fixed overlapping position, and the footer has dedicated bottom spacing. Both saved and shared posters use this corrected layout.
