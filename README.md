# Glass Home

A home-screen app for **Google TV / Android TV** with a calm, frosted-glass look: a big glass clock over
full-screen scenes, a dock of white app logos, a smart-home widget and dashboard (Hubitat), live cameras
(go2rtc), an iOS-style weather screen and a privacy cleanup screen.

Built for and tested on a Hisense Google TV (Android 14), 1920×1080 UI. Works with the TV remote only.

**Try it in your browser: [glasshome.fernandos.ca](https://glasshome.fernandos.ca)**. This is the real UI with made-up
smart-home data: use the arrow keys, Enter and Esc, or click. The demo is built from the app's own pages by
`demo/build.sh` and served by a Cloudflare Worker (`wrangler.jsonc`; build command `bash demo/build.sh`,
deploy command `npx wrangler deploy`).

> **Demo-only extras:** the smart-home devices and cameras in the web demo are simulated (camera feeds are drawn
> from the bundled scene photos), and the dock's **bounce and edge fade** that hint at more apps exist only in the
> web demo (`demo/dock-hints.js`). The TV app doesn't have them.

## Features

**Home screen**
- **Scenes + big glass clock** — five scenes (night, dawn, golden hour, waterline, fog) picked by the sun's
  position and the weather at your location; the scenery is drawn in front of the clock digits.
  Adapted from [couch-tv](https://github.com/Seagey/couch-tv) (MIT).
- Date + current weather line (opens the weather screen).
- **Weather effects** — when it's raining, snowing or foggy outside, drops on the glass, snow or haze show in
  front of the home screen, screensaver and weather page (Settings can turn them off).
- **Photos instead of scenes** (Settings → Background) — from the TV's own folders or a NAS folder shared over
  HTTP with a file listing (`"wallpapers": { "nas": "http://nas.local/wallpapers/" }` (or type the address in Glass Home settings and browse to the folder) in config.json). Photos in
  that folder show any time; subfolders named `morning`, `day`, `evening`, `night`, `rain`, `snow` follow the time
  and the weather. SMB/NFS shares can't be read directly: serve the folder over HTTP (Synology Web Station, nginx…).
- **Quick buttons**: HDMI/AV inputs, the TV's picture settings, a screensaver (the scene + clock full screen),
  all apps, Glass Home settings.
- **Smart-home widget (3×3)**: lock (with battery), two camera stills, five lights (OK toggles), a temperature
  sensor, and an "Open dashboard" button. OK on a camera opens it full screen.
- **Dock** of your apps with white logos (official icons turned white, or bundled white brand logos).

**Dashboard** (`dashboard.html`) — lights, front-door card (lock with battery, door sensor, door light;
unlock needs two presses), temperature, and cameras. Tabs: All · Lights · Security.
Camera tiles show stills refreshed every 5 s; OK opens live video full screen.

**Weather** (`weather.html`) — Now · Hourly (temperature curve, chance of precipitation and mm per hour, any of
7 days) · 7-day. Data by [Open-Meteo](https://open-meteo.com) (CC BY 4.0).

**Settings** (`settings.html`) — background (scenes or photos), a fixed scene or Auto, weather effects on/off;
turn cameras on or off (lists every camera go2rtc knows, new ones marked "new"); privacy cleanup status
(collapsed, at the bottom).

**Notifications** (`notify()` in `core.js`) — corner cards that leave by themselves, or a centred modal for urgent
ones (doorbell, with a camera still and View camera / Dismiss). Press **N** in the web demo to see them. On the TV they
also show **over other apps** (Netflix, YouTube…), see [Notifications over other apps](#notifications-over-other-apps).

**Privacy cleanup** — a list of tracking / ad / promo apps (`privacy-list.js`). Glass Home shows whether each
one is on or off; `privacy.ps1` switches them off (or back on) from a PC with adb. Nothing is uninstalled.

## How it works

- `MainActivity.java` is a full-screen WebView that loads the pages in `app/src/main/assets/web/` and exposes a
  small bridge (`window.GlassHome`): list/open apps (with white logos), Hubitat Maker API calls,
  HDMI inputs, picture settings, a small key/value store, and app on/off state for the privacy screen.
- **Your Hubitat token never reaches the web pages**: Maker API calls are made by the native code.
- Remote arrows/OK are handled by a spatial-navigation layer in `core.js`.

## Setup

1. Build: JDK 17, Android SDK (platform 34, build-tools 34.0.0), Gradle 8.7

   ```bash
   gradle :app:assembleDebug
   ```

   → `app/build/outputs/apk/debug/app-debug.apk`
2. Turn on *Developer options → Wireless debugging* on the TV, pair with `adb pair`, then

   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

3. Copy `config.example.json` to `config.json`, fill in your Hubitat hub, Maker API app id + token, device IDs,
   location, go2rtc address and cameras, then push it to the TV:

   ```powershell
   .\push-config.ps1 -Tv <tv-ip>:<port> -Adb <path to adb>
   ```

   `config.json` is git-ignored — keep it private. Anything in `assets/web/config.default.js` can be overridden.

### Notifications over other apps

Hubitat sends every device event to the TV; the ones matching a rule in `config.json` → `notifications.rules` pop up.

1. Let Glass Home draw over other apps (once, from the PC):

   ```bash
   adb shell appops set app.glasshome.launcher SYSTEM_ALERT_WINDOW allow
   ```

   Without this, notifications only show while Glass Home itself is on screen.
2. Give the TV a fixed IP (a DHCP reservation on your router).
3. In Hubitat → Apps → Maker API, set **URL to send device events to by POST** to `http://<tv-ip>:8095/`
   (the port is `notifications.port`). Only the hub's IP (`hubitat.host`) may send events; add a PC's IP to
   `notifications.allowFrom` to test with curl.
4. Add rules (see `config.example.json`). A rule needs `attribute` and can also match `device` (Hubitat id), an exact
   `value`, or a number `below` a limit. `title`/`body` can use `{name}` and `{value}`; `icon` is bell, door, lock,
   battery or info; `urgent: true` makes it the centred modal that takes the remote (use it for the doorbell only);
   `cam` adds that camera's still; `cooldown` (seconds, default 30) stops repeats.

Test from a PC listed in `allowFrom`:

```bash
curl -X POST http://<tv-ip>:8095/ -H "Content-Type: application/json" \
  -d '{"content":{"name":"pushed","value":"1","deviceId":"11","displayName":"Doorbell"}}'
```

### Cameras (go2rtc)

`cameras[].src` = go2rtc stream name (used for stills). Optional `cameras[].mjpeg` = a go2rtc MJPEG transcode
used for full-screen live video — useful when the TV's web view can't play the camera's codec (e.g. H.265):

```yaml
streams:
  driveway_mjpeg: "ffmpeg:driveway#video=mjpeg#width=1280"
```

### Make it the Home button

Google TV keeps its own launcher in front, so making Glass Home the Home button means disabling it
(reversible):

```bash
adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
```

Undo:

```bash
adb shell pm enable com.google.android.apps.tv.launcherx
```

## Credits

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). In short: scenes, glass clock and privacy list from
[couch-tv](https://github.com/Seagey/couch-tv) (MIT); look inspired by
[CleanFrame](https://github.com/nthnclrk/CleanFrame) (MIT); logos from [Simple Icons](https://simpleicons.org)
(CC0) and [Custom Brand Icons](https://github.com/elax46/custom-brand-icons) (MIT); Antonio font (OFL);
weather by [Open-Meteo](https://open-meteo.com); cameras via [go2rtc](https://github.com/AlexxIT/go2rtc).

Brand logos belong to their owners; this project is not affiliated with any of them.

## Licence

Glass Home is released under the [MIT License](LICENSE). Bundled third-party code, images, fonts and logos keep
their own licences — see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
