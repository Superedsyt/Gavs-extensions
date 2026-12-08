[![Add to Kav](https://kavapp.link/img/add-to-kav.svg)](https://kavapp.link/add-source?github=Superedsyt/Gavs-extensions)

New Extensions: Followed Trip Widget & Screen Awake
This document explains two extensions that improve the experience of
following a trip in Kav.
1. Followed Trip Widget
The Followed Trip Widget displays information about the trip you are
currently following in a home-screen widget.
What it shows
Depending on the trip data Kav provides, the widget can display:
- Origin and destination --- the start and end points of the
  followed trip.
- ETA --- the estimated arrival time.
- Current step --- the current part of the journey.
- Current line --- the line or service associated with the current
  step, when available.
- Next step --- what comes next in the journey.
- Progress --- trip progress information supplied by Kav.
How it works
- The extension listens for followed-trip updates from Kav.
- It stores the latest trip update locally in the extension's private
  preferences for the widget to display.
- When a new update arrives, the widget is refreshed.
- When Kav reports that the followed trip has ended, the stored trip
  information is cleared.
Setup
1. Install and enable the Followed Trip Widget extension in Kav.
2. Add the Followed Trip widget to your device's home screen using
   your launcher's widget picker.
3. Follow a trip in Kav. The widget should update when Kav sends trip
   information.
The widget depends on Kav providing followed-trip events. If no trip is
being followed, or Kav has not supplied trip data, there may be no
active trip details to show.
2. Followed Trip Screen Awake
Followed Trip Screen Awake prevents the Kav screen from automatically
turning off while you are following a trip and Kav is visible.
What it does
- Keeps the screen awake during a followed trip while Kav's activity
  is on screen.
- Uses a lightweight, transparent overlay view to request that Android
  keep the screen on.
- Responds to trip lifecycle updates, including trip start, step
  changes, replanning, and trip end.
- Stops requesting an awake screen when the followed trip ends or the
  configured time limit is reached.
Settings
  Setting                 Options / default       Description
  Enabled                 On by default           Turns the screen-awake
behavior on or off.

  Mode                    Ride by default;    Ride mode limits the
All also available  behavior to the ride
portion of a trip. All
mode keeps the screen
awake for the full
followed trip.
Maximum duration        15--180 minutes; 120  Safety limit for how
minutes by default    long one followed trip
can keep the screen
awake.
Important limitations
- Kav must remain visible. The extension requests that the screen
  stay on while Kav's activity/window is visible; it does not keep the
  display awake when Kav is in the background.
- No background wake lock is used. It is not designed to keep the
  phone awake with the screen off or while another app is in the
  foreground.
- Battery use may increase. Keeping the display on for longer can
  use considerably more battery.
- The extension relies on Kav's followed-trip events and its overlay
  contribution being available.
Setup
1. Install and enable Followed Trip Screen Awake in Kav.
2. Open its settings.
3. Leave Enabled on, choose Ride or All, and set the
   maximum duration.
4. Follow a trip in Kav and keep Kav on screen.
