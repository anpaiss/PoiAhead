<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://gist.githubusercontent.com/anpaiss/78cf5eb76ad50594402b9778008a00a8/raw/PoiAhead-card-dark.svg">
  <img alt="Downloads and latest release" src="https://gist.githubusercontent.com/anpaiss/78cf5eb76ad50594402b9778008a00a8/raw/PoiAhead-card-light.svg">
</picture>

# PoiAhead

> **Version 1.3.0** — install the APK from the [latest release](../../releases/latest/download/PoiAhead.apk).

> [!IMPORTANT]
> **Location is off until you turn it on.** After installing or updating to 1.3.0, open PoiAhead on the Karoo and turn on **Use my location** at the top of the app page. Your position says where you live and where you ride, so whether PoiAhead may use it is your choice, made knowingly. Until you turn it on, it looks up no fountains. See [Privacy and location](#privacy-and-location).

Drinking-water fountains from OpenStreetMap along your ride, on the Hammerhead Karoo. A popup tells you when a fountain is coming up and takes you there with one tap.

For now PoiAhead shows water only. The same machinery could later show other points of interest (public toilets, rest areas with tables and benches, …) wherever OpenStreetMap has the data.

![The popup over the map page](docs/popup.png)

## What it does

**The popup is the point.** While you ride, when a fountain is coming up within the alert distance and close enough to your route, a popup appears at the top of the screen, whatever page you are on, with a short double beep: the name of the fountain and the distance, with **NAVIGATE** and **DISMISS**. NAVIGATE hands the fountain to the Karoo's own pin navigation. The distance is live: it is recomputed at every GPS fix while the popup is on screen (25 s, about 170 m of road at 25 km/h), and once you are past the closest point it turns amber and says *moving away*. Without a tap the popup closes on its own.

**The data page** is a full-page field, *Water Ahead*, listing the ten fountains closest to you with their distance. It is worth a page mainly on very long rides, to see what is coming and get ready for the refills; on an ordinary ride the popup alone does the job.

**Map icons**: the fountains from OpenStreetMap (the 50 closest within 10 km) are drawn on the Karoo map as water symbols, the same pin the Karoo uses for the water points of a route; the fountains that the route itself carries are drawn by the Karoo anyway. Together with the popup off, this is the "show me, don't tell me" mode.

Each of the three can be switched off in the app, and the popup alerts also from the ride screen, through the **Switches** field (see below).

![The Water Ahead data page](docs/page.png)

## What's new in 1.3.0

**After updating, open PoiAhead on the Karoo and turn on "Use my location".** PoiAhead now asks before using your position, and it starts switched off, also for those who update. Until you turn it on, it looks up no fountains.

Why: your position says where you live and where you ride. Whether an extension may use it should be your choice, made knowingly, not something it takes for granted. So it starts off, and you decide.

- **Feet and miles** when the Karoo's profile is set to imperial: popup, page, alert and the distance options in the settings.
- **Faster downloads on Wi-Fi**: one request for the whole area instead of up to about a hundred.
- **The water popup leaves the radar bar visible** on the left edge.
- **Your location, your choice**: turning "Use my location" off asks first, then deletes your position, Home, the route area, the cached fountains and the logs.
- **Fixes**
  - After a navigated route ends, the fountains of the free ride that follows are shown again.
  - A fountain that is both an OpenStreetMap fountain and a water POI of your route or account is shown once.
  - A popup that never appeared, because another popup was on screen, no longer blocks the next one.
  - The app and the extension no longer overwrite each other's downloaded areas.

Updating keeps the settings. The fountains are downloaded again after you turn the switch on.

## What's new in 1.2.3

- **One popup at a time with the other extensions by the same author.** When a fountain comes up while another popup is on screen, BetterETA's mandatory arrival time for one, the water popup waits instead of covering it, and appears as soon as the other one is closed or times out. While it waits the distance keeps being recomputed, so it shows the right number when it appears; its beep and its 25 seconds start only then. If the fountain is behind you by the time the screen is free, the popup is dropped. It works with BetterETA 1.1 or later (shared library [KarooSwitches](https://github.com/anpaiss/KarooSwitches) 0.4.0); popups of other extensions and of the Karoo itself do not take part.

## What's new in 1.2.2

- **Water Ahead page readable in small cells.** The page shows only the rows that fit whole: when it took a third of the screen, the third row was cut in half. In a half cell (a page with ten fields) the nearest fountain's name stays on one line with its distance below; before, it was cut to "Font…". The "no data" message is smaller and takes the header's place.
- **FIELD PREVIEW in the app**: the page and the Switches field drawn by their own code at the real sizes of the Karoo cells, dark and light, to see how they look before putting them on a ride page.
- **Switches field sized to its cell** (shared library 0.2.4): the caption fits a half cell, and ON / OFF no longer touches the edge.

## What's new in 1.2.1

- **78 % less CPU with the Karoo standing still.** Every 5 seconds PoiAhead sorted all the fountains in its cache by distance, thousands of them around home, even when you were not riding, and Android had to clean up after it. Now only the fountains within 10 km are sorted, the list is rebuilt only when the cache changes, and nothing is recomputed while you move less than 20 m. Popup, page and map show exactly the same fountains (a test checks it against the old computation on 5400 fountains). Measured on a Karoo with 5392 cached fountains: 1.1 % CPU before, 0.24 % after.

## What's new in 1.2

- **"Wi‑Fi OFF — switch it on to download"**: the app screen says, above the download button, whether the Karoo's Wi‑Fi is off, on but not connected, or connected, and a failed download with no network starts with the same words. The ride screen switches the Wi‑Fi off by itself, so this is the first thing to check.
- **Overpass servers that really answer.** 1.1 fell back to overpass.osm.ch, which covers Switzerland only and answers an empty, successful result everywhere else: when the main server was busy, a route elsewhere was cached as "no fountain" for 30 days. The list is now the FOSSGIS front end plus its two machines reached directly (lz4 and z) and overpass.private.coffee as last resort, all worldwide (checked with the same query in Italy, Austria, the US east and west coast, London and Sydney: identical counts); kumi.systems is gone (dead), maps.mail.ru is worldwide too but the Karoo does not trust its certificate. The wait per server is 60 s on the Karoo's Wi‑Fi, since the healthy ones take 25-40 s at busy hours (the Karoo's own channel over the phone link gives up after 30 s on its own).
- **Download POIs for current route downloads again** even when the area is already cached, and the result says how many fountains the route area has, not the cache total.
- **The failure says which server did what**, one line per server: `overpass-api.de: HTTP 502, server busy`, `z.overpass-api.de: no answer in 60 s`, and "no network" when the Karoo has no link at all.
- **Download from the home screen.** On the ride screen the Karoo switches its Wi‑Fi off, so a download started from there finds no network: open the app from the home screen (the Wi‑Fi comes back in a few seconds), or use the phone link.

## What's new in 1.1

- **Switches data field.** A field for your ride pages that shows whether the water alerts are ON or OFF; a tap opens a popup over the ride screen to flip them without leaving the page or touching the app. The popup is shared with the other extensions by the same author (Auto Loop, BetterETA): their switches appear in it as you install them, no extra APK. See [Switches field](#switches-field).
- **Switches popup, second generation**: a row can also be a time with its own switch, like BetterETA's mandatory arrival time (ON/OFF plus −15 / −5 / +5 / +15); the Water alerts row stays a plain ON/OFF button.
- **Map icons finally drawn**: the water symbols on the Karoo map were declared but never requested by the Karoo (`mapLayer` missing in the extension manifest).
- **Quiet start up to 40 km** (2, 5, 10, 20, 30, 40).
- **Taps marked not potable** (`drinking_water=no`) are skipped.
- **Download over the phone link, and clearer errors** (issue #1): the manual *Download POIs for current route* and the Home-area check in the app used the Karoo's own network only, so on a Karoo linked to the phone through the companion app they failed with "check the connection" while the connection worked. They now go through the Karoo's HTTP channel first, like the extension does, and the message says whether it is the link or the Overpass servers.
- **Four Overpass servers**: the main one (overpass-api.de) is often busy or down at peak hours; the mirrors at osm.ch, kumi.systems and private.coffee are tried in turn, for each network path. The app identifies itself with its version and project URL, as the Overpass usage policy asks (the main server rejects anonymous agents with a 406).
- **Fixes from the October code review**: the POI cache is written atomically (no half-written file read by the other process), a non-JSON Overpass answer (HTML error page) falls through to the next transport instead of giving up, the preferences listener is unregistered when the extension stops; six new unit tests on the repository.

## Switches field

Add the **Switches** data field (under PoiAhead) to any ride page. It shows **POIAHEAD** with ON or OFF underneath, and a tap opens a popup over the ride screen with one row per switch of every installed extension that supports it: **Water alerts** here, **Auto Loop** in [Auto Loop Karoo](https://github.com/anpaiss/AutoLoopKaroo), more as they come. Tap a button to flip the switch, CLOSE or wait 20 seconds to dismiss; touches outside the popup still reach the ride screen. It needs the overlay permission PoiAhead already asks for.

A row can also be a time with its own switch, when an extension exposes one — BetterETA's mandatory arrival time here, ON with its −15 / −5 / +5 / +15 buttons on the left, OFF on the right:

<table>
  <tr>
    <td><img width="240" alt="Switches popup: a time row ON above the Auto Loop and Water alerts switches" src="docs/switches_on.png" /></td>
    <td><img width="240" alt="Switches popup: the time row OFF, Auto Loop and Water alerts left" src="docs/switches_off.png" /></td>
  </tr>
</table>

Each extension ships the same field through the shared [KarooSwitches](https://github.com/anpaiss/KarooSwitches) library, so whichever one you install first already gives you the popup.

## When the popup fires

- The fountain is within the **alert distance** (200, 400 or 800 m, default 400).
- With a route loaded and you on it, the fountain is within the **max detour** from the route line (50, 100 or 200 m, default 100). Without a route, or off route, the straight-line distance from you must be within the max detour instead: only fountains you are really passing by.
- Only while the ride is recording, and not during the **quiet start** (the first 2, 5, 10, 20, 30 or 40 km, default 5: you leave with full bottles, and where fountains are everywhere you may only want to hear about them late in the ride).
- One popup every two minutes at most; the same fountain can alert again after 30 minutes, so on an out-and-back it is still there on the way home.
- If a popup of BetterETA is on screen, the water popup waits for it to close (see What's new in 1.2.3).

Distances are straight-line. A fountain just behind you is as "close" as one ahead; the along-the-route version is being measured on real rides (see the technical notes) and will replace it when the numbers hold up.

## Where the fountains come from

- **OpenStreetMap**, nodes tagged `amenity=drinking_water`, fetched from the Overpass API and cached on the device for 30 days. Three areas are covered: a radius around the **Home** POI of your Karoo account (10, 25 or 50 km, default 25), downloaded on its own as soon as there is a connection; a 1 km corridor around the route when you load one; 5 km around your position, checked every 10 minutes while riding. For a trip far from home, load the route, go back to the home screen and press **Download POIs for current route** in the app before leaving (on the ride screen the Karoo switches its Wi‑Fi off).
- **The route's own POIs** (the water points you placed on Komoot, for example) and the water POIs saved on your Karoo account. They are already drawn on the map by the Karoo; PoiAhead only adds them to the popup and to the page.

The network is used for the Overpass download only: the Karoo's Wi‑Fi, or the phone through the companion app, which is enough to cover a new area during a ride. Nothing else leaves the device.

## Privacy and location

PoiAhead asks before using your location. Until you turn on **Use my location** at the top of the app, it ignores the Karoo's position, the route and the Home POI, downloads nothing and saves nothing: the page says *Location off* and no popup fires.

- **What it uses.** During a ride, the Karoo's position, the route you load and the Home POI of your Karoo account, to find drinking water ahead.
- **What it sends.** To public OpenStreetMap servers (Overpass), only the areas around your route, your position and your Home, so they answer with the fountains there. No name, no account, nothing to the developer.
- **What it keeps on the Karoo.** The fountains found and the areas asked (so it does not ask again), your last position, the route's area, your Home position, and the logs (`poi_ahead.log`, `poi_ahead_samples.csv`), which hold positions.
- **Turning it off.** PoiAhead stops using your position at once, without a restart, and deletes all of the above.

## Install

1. Download [`PoiAhead.apk`](../../releases/latest/download/PoiAhead.apk) from the latest release.
2. Sideload it onto the Karoo, for example with `adb install -r PoiAhead.apk`, or copy it to the device and open it there.
3. Open **PoiAhead** from the app list, turn on **Use my location** at the top (see [Privacy and location](#privacy-and-location)) and grant the **overlay permission** when asked: the popup is a window drawn over the ride screen and the Karoo does not allow it by default. **TEST POPUP** shows a sample popup three seconds later, time enough to go back to the ride screen and see it where it will really appear.
4. With the Karoo on Wi‑Fi, the status at the bottom of the app shows the Home area downloaded and the number of cached fountains.
5. Optionally, in the Karoo profile editor, add a data page with the single field *Water Ahead* from the PoiAhead extension.

![Water Ahead in the field picker of the profile editor](docs/picker.png)

It is not on the Hammerhead app store, but once installed it appears in the Karoo **Extensions** library with its description, screenshots and version, and the Karoo checks there for a newer release. The APK is release-signed: new versions install over the old one with the same command, settings and cache are kept.

![The PoiAhead app](docs/app.png)

## Settings

- **Use my location**: on top, off until you turn it on; off again deletes what was saved from your position.
- **Popup alerts**, **Beep with popup**, **Map icons**, **Data page**: the three surfaces, independent.
- **Max detour**, **Alert distance**, **No alerts for the first…**: the rules above.
- **Home radius**: the area around the Home POI kept in the cache.
- **Download POIs for current route**: manual download of the corridor of the loaded route.
- **Status**: overlay permission, cached fountains, last position, active route, and the test popup.

## Technical notes

- **Popup.** An Android overlay window (`TYPE_APPLICATION_OVERLAY`, not focusable: touches outside it go to the ride app) in the upper part of the screen, since the Karoo draws its turn banner over the bottom. Without the overlay permission the alert falls back to the Karoo's native in-ride alert, informative only, no NAVIGATE.
- **Data page.** The engine recomputes every 5 s, but the page redraws only when a displayed line changes and only while it is the page on screen (on e-ink every redraw costs battery and leaves ghosting). If the active page is unknown the page draws anyway: a gate that filtered it out by mistake would freeze it for a whole ride and fail silently.
- **Ahead along the route, in the shadow.** Every fountain is projected onto the route (one entry per pass, so an out-and-back yields two) and the rider's position along the route comes from the Karoo (`routeDistance − DISTANCE_TO_DESTINATION`, invalid while off route or rejoining). This criterion runs on every tick but fires nothing: its decision is logged next to the real one, and it is promoted only after enough rides with a route show that the Karoo position is reliable and that the alerts it classifies as *behind* were indeed false positives.
- **Network.** Overpass is reached through the Karoo's own HTTP channel first (Wi‑Fi, or the companion app over Bluetooth), plain HTTP as fallback — from the extension and, since 1.1, from the app screen too. The SDK channel caps responses at 100 KB, so an area is fetched as tiles of about 0.1°. Overpass is a public, shared service: four worldwide servers are tried in turn (overpass-api.de, lz4.overpass-api.de, z.overpass-api.de, overpass.private.coffee); a `502`/`504` or a hang from one of them is normal at busy hours, and if all four fail the cache fills on the next try. Regional servers (overpass.osm.ch) are not used: they answer an empty result outside their area. The `FETCH` lines of the log name the transport and the server of every attempt.
- **Logs.** `Android/data/com.anpaiss.poiahead/files/poi_ahead.log` (1 MB, one `.old` generation): version, route, GPS, downloads, every alert decision with its reason, popups. Next to it `poi_ahead_samples.csv`, one row per 5 s tick while recording (4 MB rotation): what PoiAhead saw and decided, what the along-route criterion would have decided, and what the Karoo says about the position on the route. Numbers always use a dot as decimal separator.
- **Tested on** a Karoo 3 (Android 12, 480 × 800 px). The Karoo 2 is supported by the SDK but untested.
- **Build.** Every push runs the unit tests and builds a debug APK; a tag `vX.Y` builds the signed release APK and attaches it, with the Karoo extension manifest (`app/manifest.json`, generated at build time), to a GitHub release. Secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`; `karoo-ext` comes from GitHub Packages (`GITHUB_TOKEN`, or `GPR_TOKEN`; locally `gpr.user` / `gpr.key` in `local.properties`).

## Known limitations

- Distances are straight-line, in the popup and on the page; a fountain behind you can still alert.
- Many fountains have no name in OpenStreetMap and show as *Water fountain*.
- The cache needs a connection once per area; without it the page says so and nothing alerts. If the download fails with the connection up, the message says which side failed; the log (`/sdcard/Android/data/com.anpaiss.poiahead/files/poi_ahead.log`, readable with `adb pull`) has one line per attempt.

## Feedback

Bug reports and ideas are welcome as [issues](../../issues). Please include the Karoo model, the Karoo OS version and, if you can, the log file.

## Data

Water source data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors, via the Overpass API (ODbL).

<!-- battery:poiahead -->
## Battery use

**< 0.1 % of the Karoo's battery use**, measured with Android's battery statistics (provisional, Karoo 3, 4 November 2026). How it was measured, and why the number is provisional: [the battery measurements of the extensions](https://lagorai.bike/blog/karoo-extensions-battery-use/).
<!-- /battery:poiahead -->

## Is it safe?

- The code is all here, open source.
- `PoiAhead.apk` 1.2.3 on [VirusTotal](https://www.virustotal.com/gui/file/38d21ddb43fe2fa578698211bd4581837f5ccc0429379194a519ab540ba2e429): none of the 66 antivirus engines flag it.
- Its SHA-256 is `38d21ddb43fe2fa578698211bd4581837f5ccc0429379194a519ab540ba2e429`; compare it with the file you downloaded (`certutil -hashfile PoiAhead.apk SHA256` on Windows, `sha256sum PoiAhead.apk` elsewhere).
- The APK is built by GitHub Actions from the tagged source, with a signed provenance; each release's notes link its VirusTotal report. Check the provenance with `gh attestation verify PoiAhead.apk -R anpaiss/PoiAhead`.

## Support

PoiAhead is free and open source, and will stay that way. If it made a ride better, you can [buy me a coffee on Ko-fi](https://ko-fi.com/anpaiss): it pays for the small things, a development board, a 3D-printed case, a few hours of testing on the trails.

## License

MIT, see [LICENSE](LICENSE).

Built with [karoo-ext](https://github.com/hammerheadnav/karoo-ext) by Hammerhead, licensed under the Apache License 2.0.

If you build on this code, or on its ideas, a mention is much appreciated: a link to this repository is enough.
