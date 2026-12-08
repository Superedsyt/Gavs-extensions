# Line Log, a Kav extension

A passport of the lines you ride. Follow a trip in Kav (Start on a trip's page) and when it ends, every bus, train and
light rail line you actually rode goes into your log: ride counts, your last journey on each line, and a rank
(Newcomer → Line legend). It shows as a Home card and as a page you can pin as a tab. The log has a submenu with a chip for each type of transportation you've ridden (buses, trains, light rail and metro), and each opens its own list of lines that scrolls on its own. Tap a line to plan a trip to where
you last took it. Everything is stored on the phone, in this extension's own preferences.

Uses: `trips.follow` (API 5), `slot.home`, `page.provide`, a settings toggle and a settings view. Needs Kav 5.2 (minKav 48).

## Build

With the Kav extension kit (`git clone https://github.com/ImNoammm/kav-extension-kit`, `npm link`):

    kavx check .
    kavx bundle .          # writes line-log.kavb

## Try it

    adb push line-log.kavb /sdcard/Download/

Kav → Settings → Extensions → Sources → + → Add a bundle file. Switch the extension on, then on its page switch on
**Follow your trips** (Kav never turns that on for you). Follow a trip to its end.

## Publish

Put this folder in a public GitHub repo (as `extensions/line-log/` if the repo holds several), run `kavx bundle`, and
attach the one `.kavb` to a GitHub Release. Riders add it with
`https://kavapp.link/add-source?github=OWNER/REPO`.
