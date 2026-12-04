# My Way, a Kav extension

Choose where you change and which line you take, for trips you pick.

A **rule** is about a trip (from A to B, or any trip) and says what its route must do: **change at** a stop or station
you choose, and/or **use one of these lines**. For every search a rule is about:

- routes that don't keep the rule are hidden, with the reason shown ("Home → Work: no change at Hashalom");
- routes that keep it get the tag "Your rule";
- when fewer than three kept routes are on screen, Kav's planner is asked again at nearby times and with other
  settings (`kav.plan`), and routes that keep the rule are added first (`results.add`).

Rules are made on this extension's page in Settings, or on its page, which can be pinned as a tab. Places come from
Kav's own place search, which finds stops and stations too. Two settings say how close counts as the same place
(trip start and end, default 700 m; a change, default 250 m).

Uses: `results.filter`, `results.annotate`, `results.add`, `page.provide` (a tab), declared settings and its own
settings view. Needs Kav 5.2 (minKav 48). Rules are stored on the phone only.

Limits: Kav's planner only offers routes it finds, so a rule can't force a change the planner never proposes; and a
hidden route can be shown once with the row Kav puts under the results ("Show").

    kavx check .
    kavx bundle . --out my-way.kavb
