# Jewish Holiday Theme Controller for Kav

After initial installation and enabling, automatically selects one of the six supplied themes by the Hebrew calendar, with the holiday day beginning at sunset in `Asia/Jerusalem`. Install and enable the six theme extensions from `seasonal.kavb`, and enable this controller once; no further theme selection is needed:

- `season-tu-bishvat` — Tu BiShvat (15 Shevat)
- `season-purim` — Purim (14 Adar; Adar II in leap years)
- `season-independence-day` — Israel's Independence Day (5 Iyar)
- `season-rosh-hashanah` — Rosh Hashanah (1–2 Tishrei)
- `season-sukkot` — Sukkot (15–21 Tishrei)
- `season-hanukkah` — Hanukkah (25 Kislev through 2/3 Tevet)

When none of these dates is active, the extension restores the theme that was selected before it first took control. It stores that baseline in the app's private preferences so it survives restarts.

## How theme switching works

The public Kav extension API does not currently expose a theme-selection method. This adapter therefore uses the internals of Kav 5.2.x, matched against the supplied Kav 5.2.5 APK and Kav's published source:

1. Gets Kav's already-open `ExtApp` hub and live `Registry` (it does **not** create a second registry).
2. Finds the enabled installed theme by its manifest name.
3. Resolves it through `Screens.themeOf`.
4. Persists the choice with `Screens.chooseTheme`.
5. Calls `ExtShown.publish`, then directly invokes Kav's `ExtLook.set$app_release(Screens.Theme)` setter to apply the live theme state.

The adapter uses reflection so the extension still compiles against the small public `kav-api.jar`. These internal class and method names can change in a future Kav release. It is intended for Kav 5.2.x; verify it again after a Kav update. This version always republishes the selection even when `Screens.getTheme()` already matches; that persisted selection can be out of sync with the live Compose theme. It then calls `ExtLook.set$app_release` directly after publication to force the live theme update.

## Background behavior

- Rechecks every 15 minutes while Kav is running (to notice clock or timezone changes).
- Schedules a Kav API 5 alarm shortly after the next calculated sunset, so the extension can switch themes while Kav is closed.
- Kav's documented alarms can be delayed a few minutes while the phone is idle and are dropped on phone restart. Kav must be opened again after a reboot for the extension to start and schedule a new alarm.

## First-time setup

1. Import the supplied `seasonal.kavb` theme bundle into Kav.
2. Enable the six `Seasonal: ...` theme extensions in Kav.
3. Install the controller bundle built below and enable **Jewish Holiday Theme Controller**.

The themes are separate from the controller because the supplied bundle contains themes only. Kav installs extensions switched off until enabled.

## Build

Install the Kav extension kit and its prerequisites from the official extension guide, then run in this directory:

```sh
kavx check .
kavx bundle .
```

The entry point is `org.example.kavseasonal.SeasonalController`. The output bundle is `seasonal-controller.kavb`.

## Calendar limitations

- Sunset is a NOAA-style approximation for central Israel (32.0853° N, 34.7818° E), not a halachic zman and not suitable for religious observance.
- Independence Day currently uses the nominal 5 Iyar date; official postponement rules are not implemented.
- Purim selects 14 Adar (Adar II in leap years); Jerusalem's 15 Adar observance is not separately selected.
- Only the six theme IDs above are handled. Other Jewish holidays leave the baseline theme in place.

## Compatibility and safety

This is third-party extension code running inside Kav with the permissions Kav grants its process. It is not made, endorsed or approved by Kav. The bridge fails closed if it cannot resolve a matching installed theme or expected internal methods; it does not report a theme change unless the selection was persisted and published.

Official extension guide: https://kavapp.link/docs/extensions/agent.txt
Kav source used to verify the internal adapter: https://github.com/ImNoammm/Kav
