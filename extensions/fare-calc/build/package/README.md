# Fare Calculator, a Kav extension

A line under every search result with the **fare band** (local, regional, long distance) and the **cost** of the trip,
and how it compares with the other routes of the same search: cheapest, how much more it costs, how many minutes it
arrives sooner or later. Tap the line for every alternative side by side, cheapest first. The cheapest route also gets
the tag "Cheapest".

Where the cost comes from:

- **The planner's fare**, when Kav's own planner gave one (`fare` on the route, in agorot). Shown as `₪5.50`.
- **An estimate**, when it gave none (or another planner did, or you switched "Use the planner's fare" off). Shown as
  `~₪12.00`. The start-to-end distance picks a band: up to the "local" distance is local, up to the "regional"
  distance is regional, beyond is long distance, each with the price you set. A local trip is charged again for each
  "local fare covers changes within" period it lasts (90 minutes by default).
- Your **discount** (percent) comes off either one. Leave it at 0 if the planner's fare already includes it.

The prices are set in shekels (for example 5.50). The planner's own fare is in agorot and is divided by 100 for display. The prices and distances are defaults I could not check against the current tariff: set them to yours under this
extension's settings. They only matter for estimates.

Why two parts: a result's card is told only its own route, so `results.annotate` (told every route of a search) works
the fares out and the cards compare with them. A card made a moment before the annotator finishes looks again for about
two seconds.

Uses: `slot.results`, `results.annotate`, declared settings. Needs Kav 5.2 (minKav 48).

    kavx check .
    kavx bundle . --out fare-calc.kavb
