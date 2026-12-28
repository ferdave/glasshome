/* Glass Home — web demo.
 * Stands in for the Android bridge (window.GlassHome in MainActivity.java) so the real pages run in a
 * desktop browser with made-up smart-home data. Loaded before config.default.js by demo/build.sh.
 * Nothing here talks to a real hub, camera or TV. */
(function () {
  "use strict";
  var REPO = "https://github.com/ferdave/glasshome";

  // ---------- demo config (what config.json would hold on the TV, minus the token) ----------
  var CONFIG = {
    location: { name: "Toronto", lat: 43.6532, lon: -79.3832, timezone: "America/Toronto" },
    devices: {
      lock: 1, lockLabel: "Front door lock",
      doorContact: 2, porchLight: 3,
      lights: [4, 5, 6, 7, 8, 9],
      garageTemp: 10, tempLabel: "Garage"
    },
    // Fake go2rtc: stills are drawn by demo-cams/cam.js, live view is demo-cams/stream.html
    go2rtc: "demo-cams",
    cameras: [
      { name: "Lakefront", src: "lakefront" },
      { name: "Dock", src: "dock" },
      { name: "Ridge", src: "ridge" },
      { name: "Valley", src: "valley" },
      { name: "Trail · night", src: "trail" }
    ],
    _hubitatReady: true,
    _configPath: "(web demo)"
  };

  // ---------- fake Hubitat devices (Maker API "devices/all" shape), kept per browser tab ----------
  var DEVICES = [
    { id: 1, label: "Front door lock", attributes: { lock: "locked", battery: 78 } },
    { id: 2, label: "Front door", attributes: { contact: "closed" } },
    { id: 3, label: "Porch light", attributes: { "switch": "off" } },
    { id: 4, label: "Living room", attributes: { "switch": "on" } },
    { id: 5, label: "Kitchen", attributes: { "switch": "on" } },
    { id: 6, label: "Hallway", attributes: { "switch": "off" } },
    { id: 7, label: "Bedroom", attributes: { "switch": "off" } },
    { id: 8, label: "Office", attributes: { "switch": "on" } },
    { id: 9, label: "Patio", attributes: { "switch": "off" } },
    { id: 10, label: "Garage sensor", attributes: { temperature: 11.4, battery: 34 } }
  ];
  var KEY = "glassdemo.devices";
  function load() {
    try { var s = JSON.parse(sessionStorage.getItem(KEY) || "null"); if (s) return s; } catch (e) {}
    return JSON.parse(JSON.stringify(DEVICES));
  }
  function save(d) { try { sessionStorage.setItem(KEY, JSON.stringify(d)); } catch (e) {} }

  function hub(path) {
    var devs = load();
    if (path === "devices/all") return devs;
    var m = /^devices\/(\d+)\/(\w+)/.exec(path);
    if (!m) throw new Error("unknown path");
    var d = devs.filter(function (x) { return String(x.id) === m[1]; })[0];
    if (!d) throw new Error("no such device");
    var cmd = m[2];
    if (cmd === "on" || cmd === "off") d.attributes["switch"] = cmd;
    else if (cmd === "lock") d.attributes.lock = "locked";
    else if (cmd === "unlock") d.attributes.lock = "unlocked";
    save(devs);
    return d;
  }

  var APPS = [
    ["com.netflix.ninja", "Netflix"], ["com.google.android.youtube.tv", "YouTube"], ["org.xbmc.kodi", "Kodi"],
    ["com.disney.disneyplus", "Disney+"], ["com.formulaone.production", "F1 TV"], ["org.jellyfin.androidtv", "Jellyfin"],
    ["com.amazon.amazonvideo.livingroom", "Prime Video"], ["ca.cbc.android.cbctv", "CBC Gem"], ["com.spotify.tv.android", "Spotify"]
  ];
  function appName(pkg) { var a = APPS.filter(function (x) { return x[0] === pkg; })[0]; return a ? a[1] : pkg; }

  function say(msg) { if (window.toast) window.toast(msg); }
  function reply(cbId, fn) {
    setTimeout(function () {
      var ok = true, body;
      try { body = JSON.stringify(fn()); } catch (e) { ok = false; body = String(e.message); }
      window.__glassCb && window.__glassCb(cbId, ok, body);
    }, 120 + Math.random() * 180);
  }

  window.GlassHome = {
    getConfig: function () { return JSON.stringify(CONFIG); },
    reloadConfig: function () {},
    getApps: function (cbId) {
      reply(cbId, function () {
        return APPS.map(function (a) { return { pkg: a[0], label: a[1], icon: "", mono: "", banner: "", custom: "" }; });
      });
    },
    launch: function (pkg) { say("Demo: on the TV this opens " + appName(pkg)); },
    openSettings: function () { say("Demo: on the TV this opens Android settings"); },
    openTvSettings: function () { say("Demo: on the TV this opens Android settings"); },
    hub: function (path, cbId) { reply(cbId, function () { return hub(path); }); },
    // Fake go2rtc /api/streams: the five cameras above plus two the TV hasn't been told about yet
    go2rtcStreams: function (cbId) {
      reply(cbId, function () {
        var o = {};
        ["lakefront", "dock", "ridge", "valley", "trail", "side_gate", "garage"].forEach(function (s) { o[s] = { producers: [] }; });
        return o;
      });
    },
    listWallpapers: function () { return "{}"; },
    // Fake NAS folder: the scene photos stand in for your own, sorted into time-of-day / weather folders
    nasWallpapers: function (cbId) {
      reply(cbId, function () {
        return { morning: ["scenes/scene-dawn.jpg"], day: ["scenes/scene-water.jpg"], evening: ["scenes/scene-golden.jpg"],
          night: ["scenes/scene-night.jpg"], rain: ["scenes/scene-fog.jpg"], snow: ["scenes/scene-fog.jpg"] };
      });
    },
    nasBrowse: function (url, cbId) {
      reply(cbId, function () {
        var base = /\/$/.test(url) ? url : url + "/", path = base.replace(/^https?:\/\/[^/]+\//, "");
        // whatever address is typed acts as the NAS's top folder
        var last = decodeURIComponent(path.split("/").slice(-2)[0] || ""), depth = path.split("/").length - 1;
        var tree = { "Glass Home": ["morning/", "day/", "evening/", "night/", "rain/", "snow/"], "Family": ["2025/", "2026/"] };
        var dirs = depth <= 1 ? ["Family/", "Glass%20Home/", "Holidays/"] : tree[last] || [];
        return { url: base, dirs: dirs, images: dirs.length ? 4 : 23 };
      });
    },
    askText: function (title, cur, cbId) {
      var v = null;
      try { v = window.prompt(title, cur); } catch (e) {} // prompt can be blocked inside some frames
      window.__glassCb && window.__glassCb(cbId, v != null, v == null ? "cancel" : v);
    },
    getPref: function (k) { try { return localStorage.getItem("pref." + k) || ""; } catch (e) { return ""; } },
    setPref: function (k, v) { try { localStorage.setItem("pref." + k, v == null ? "" : v); } catch (e) {} },
    listInputs: function () {
      return JSON.stringify([
        { id: "hdmi1", label: "HDMI 1 · Apple TV", connected: true },
        { id: "hdmi2", label: "HDMI 2 · PlayStation", connected: true },
        { id: "hdmi3", label: "HDMI 3", connected: false },
        { id: "av", label: "AV", connected: false }
      ]);
    },
    openInput: function (id) { say("Demo: on the TV this switches to " + id.toUpperCase()); },
    openPicture: function () { say("Demo: on the TV this opens picture settings"); },
    packageStates: function (json) {
      var out = {};
      try {
        JSON.parse(json).forEach(function (pkg, i) { out[pkg] = i % 7 === 6 ? "missing" : i % 5 === 4 ? "on" : "off"; });
      } catch (e) {}
      return JSON.stringify(out);
    }
  };

  // ---------- fake camera stills ----------
  // The pages load stills from <go2rtc>/api/frame.jpeg?src=<camera>; swap those for frames drawn by DemoCams.
  var srcDesc = Object.getOwnPropertyDescriptor(HTMLImageElement.prototype, "src");
  if (srcDesc && window.DemoCams) {
    Object.defineProperty(HTMLImageElement.prototype, "src", {
      configurable: true, enumerable: true,
      get: function () { return srcDesc.get.call(this); },
      set: function (v) {
        var m = /(^|\/)demo-cams\/api\/frame\.jpeg\?src=([^&]+)/.exec(String(v));
        if (!m) { srcDesc.set.call(this, v); return; }
        var self = this;
        window.DemoCams.still(decodeURIComponent(m[2])).then(
          function (url) { srcDesc.set.call(self, url); },
          function () { srcDesc.set.call(self, v); });
      }
    });
  }

  // ---------- keyboard Back (the TV remote's Back button) ----------
  function isHome() { return /(^\/$|\/index(\.html)?$)/.test(location.pathname); }
  document.addEventListener("keydown", function (e) {
    if (e.key !== "Escape" && e.key !== "Backspace") return;
    var t = e.target;
    if (e.key === "Backspace" && t && (t.tagName === "INPUT" || t.tagName === "TEXTAREA")) return;
    e.preventDefault();
    back();
  });
  function back() {
    if (!window.onTvBack) return;
    // core.js sends any page that isn't index.html home; hosts that drop ".html" would just reload it
    if (isHome()) { for (var i = (window.backHandlers || []).length - 1; i >= 0; i--) if (window.backHandlers[i]()) return; return; }
    window.onTvBack();
  }

  // ---------- mockup: force the weather (rain/snow/fog/clear) ----------
  var WX = { clear: 0, rain: 63, snow: 73, fog: 45, cloud: 3 };
  var wxPick = "live";
  try { wxPick = localStorage.getItem("demo.wx") || "live"; } catch (e) {}
  if (WX[wxPick] != null) {
    var realFetch = window.fetch.bind(window);
    window.fetch = function (u, o) {
      if (String(u).indexOf("api.open-meteo.com/v1/forecast") < 0) return realFetch(u, o);
      var code = WX[wxPick];
      return realFetch(u, o).then(function (r) { if (!r.ok) throw new Error("HTTP " + r.status); return r.json(); }).then(function (j) {
        j.current.weather_code = code;
        return j;
      }, function () { return fakeForecast(code); }) /* offline or rate-limited */.then(function (j) { return new Response(JSON.stringify(j), { headers: { "Content-Type": "application/json" } }); });
    };
  }

  function fakeForecast(code) {
    var now = new Date(), pad = function (n) { return (n < 10 ? "0" : "") + n; };
    var iso = function (d) { return d.getFullYear() + "-" + pad(d.getMonth() + 1) + "-" + pad(d.getDate()); };
    var h = { time: [], temperature_2m: [], apparent_temperature: [], precipitation_probability: [], precipitation: [], weather_code: [], is_day: [] };
    var d = { time: [], weather_code: [], temperature_2m_max: [], temperature_2m_min: [], precipitation_sum: [], snowfall_sum: [], precipitation_probability_max: [], sunrise: [], sunset: [] };
    for (var i = 0; i < 7 * 24; i++) {
      var t = new Date(now.getFullYear(), now.getMonth(), now.getDate(), i);
      h.time.push(iso(t) + "T" + pad(t.getHours()) + ":00");
      h.temperature_2m.push(2 + 4 * Math.sin((t.getHours() - 9) / 24 * 6.28));
      h.apparent_temperature.push(h.temperature_2m[i] - 3);
      h.precipitation_probability.push(code ? 70 : 5);
      h.precipitation.push(code ? 0.6 : 0);
      h.weather_code.push(code);
      h.is_day.push(t.getHours() > 7 && t.getHours() < 17 ? 1 : 0);
    }
    for (var j = 0; j < 7; j++) {
      var day = iso(new Date(now.getFullYear(), now.getMonth(), now.getDate() + j));
      d.time.push(day); d.weather_code.push(code); d.temperature_2m_max.push(6); d.temperature_2m_min.push(-2);
      d.precipitation_sum.push(code ? 4 : 0); d.snowfall_sum.push(code === 73 ? 3 : 0); d.precipitation_probability_max.push(code ? 80 : 5);
      d.sunrise.push(day + "T07:50"); d.sunset.push(day + "T16:50");
    }
    return { current: { weather_code: code, temperature_2m: 2, apparent_temperature: -1, relative_humidity_2m: 88, dew_point_2m: 0,
      wind_speed_10m: 14, wind_direction_10m: 250, wind_gusts_10m: 30, uv_index: 1, is_day: 1 }, hourly: h, daily: d };
  }

  // ---------- sample notifications: press N ----------
  var NOTES = [
    { urgent: true, icon: "bell", title: "Someone's at the front door", body: "Doorbell pressed", cam: "lakefront" },
    { icon: "door", title: "Front door opened", body: "Front door sensor" },
    { icon: "lock", title: "Front door is unlocked", body: "Unlocked for 10 minutes" },
    { icon: "battery", title: "Garage sensor battery low", body: "34% left" }
  ];
  var noteIdx = 0;
  document.addEventListener("keydown", function (e) {
    if ((e.key === "n" || e.key === "N") && window.notify) window.notify(NOTES[noteIdx++ % NOTES.length]);
  });

  // ---------- mockup panel: flip pages, time of day, weather and background ----------
  function mockupPanel() {
    function get(k, d) { try { return localStorage.getItem(k) || d; } catch (e) { return d; } }
    function put(k, v) { try { localStorage.setItem(k, v); localStorage.removeItem("glass.wx2"); } catch (e) {} location.reload(); }
    var page = (location.pathname.split("/").pop() || "index.html").replace(/\.html$/, "") || "index";
    var groups = [
      ["Page", page, [["index", "Home"], ["weather", "Weather"], ["dashboard", "Dashboard"], ["settings", "Settings"], ["ambient", "Screensaver"]],
        function (v) { location.href = v + ".html"; }],
      ["Time", get("pref.scene", "auto"), [["auto", "Auto"], ["dawn", "Dawn"], ["water", "Day"], ["golden", "Golden hour"], ["night", "Night"], ["fog", "Grey day"]],
        function (v) { put("pref.scene", v); }],
      ["Weather", wxPick, [["live", "Live"], ["clear", "Clear"], ["rain", "Rain"], ["snow", "Snow"], ["fog", "Fog"], ["cloud", "Cloudy"]],
        function (v) { put("demo.wx", v); }],
      ["Background", get("pref.theme", "scenes"), [["scenes", "Scenes"], ["wallpapers", "NAS photos"]],
        function (v) { put("pref.theme", v); }]
    ];
    var css = document.createElement("style");
    css.textContent =
      "#mockup{position:fixed;z-index:2147483000;left:10px;top:10px;display:flex;flex-wrap:wrap;gap:6px 14px;max-width:calc(100% - 420px);" +
      "padding:8px 12px;border-radius:14px;font:500 13px/1.2 system-ui,-apple-system,Segoe UI,sans-serif;color:#fff;" +
      "background:rgba(20,22,28,.6);border:1px solid rgba(255,255,255,.18);-webkit-backdrop-filter:blur(14px);backdrop-filter:blur(14px)}" +
      "#mockup .g{display:flex;gap:4px;align-items:center}#mockup .l{opacity:.7;margin-right:2px}" +
      "#mockup button{all:unset;cursor:pointer;padding:4px 9px;border-radius:999px;background:rgba(255,255,255,.12)}" +
      "#mockup button.on{background:#fff;color:#111;font-weight:600}#mockup button:focus-visible{outline:2px solid #fff;outline-offset:2px}" +
      "#mockup.min>.g{display:none}#mockup .fold{font-weight:600}" +
      "@media (max-width:900px){#mockup{max-width:calc(100% - 20px);top:auto;bottom:40px}}";
    document.head.appendChild(css);
    var box = document.createElement("div");
    box.id = "mockup";
    box.setAttribute("aria-label", "Mockup controls");
    groups.forEach(function (g) {
      var row = document.createElement("div");
      row.className = "g";
      row.innerHTML = "<span class=\"l\">" + g[0] + "</span>";
      g[2].forEach(function (o) {
        var b = document.createElement("button");
        b.type = "button";
        b.textContent = o[1];
        if (o[0] === g[1]) { b.className = "on"; b.setAttribute("aria-pressed", "true"); }
        b.addEventListener("click", function (e) { e.stopPropagation(); g[3](o[0]); });
        row.appendChild(b);
      });
      box.appendChild(row);
    });
    // On-screen remote, for phones and tablets with no arrow keys
    var row = document.createElement("div");
    row.className = "g";
    row.innerHTML = "<span class=\"l\">Remote</span>";
    [["\u2190", "Left", function () { window.__tvKey("l"); }], ["\u2191", "Up", function () { window.__tvKey("u"); }],
     ["\u2193", "Down", function () { window.__tvKey("d"); }], ["\u2192", "Right", function () { window.__tvKey("r"); }],
     ["OK", "OK", function () { window.__tvKey("ok"); }], ["Back", "Back", back],
     ["Notify", "Show a sample notification", function () { if (window.notify) window.notify(NOTES[noteIdx++ % NOTES.length]); }]
    ].forEach(function (k) {
      var b = document.createElement("button");
      b.type = "button";
      b.textContent = k[0];
      b.setAttribute("aria-label", k[1]);
      b.addEventListener("pointerdown", function (e) { e.preventDefault(); }); // keep the selection on the page, not on this button
      b.addEventListener("click", function (e) { e.stopPropagation(); k[2](); });
      row.appendChild(b);
    });
    box.appendChild(row);
    // fold the panel away to see the whole screen (small screens)
    var fold = document.createElement("button");
    fold.type = "button";
    fold.className = "fold";
    function setFold(min) { box.classList.toggle("min", min); fold.textContent = min ? "Mockup controls" : "Hide controls"; try { localStorage.setItem("demo.min", min ? "1" : ""); } catch (e) {} }
    fold.addEventListener("click", function (e) { e.stopPropagation(); setFold(!box.classList.contains("min")); });
    box.appendChild(fold);
    setFold(get("demo.min", "") === "1");
    // clicks on the panel shouldn't count as remote presses (the screensaver leaves on any key)
    box.addEventListener("keydown", function (e) { e.stopPropagation(); }, true);
    document.body.appendChild(box);
  }

  // ---------- demo bar ----------
  document.addEventListener("DOMContentLoaded", function () {
    var css = document.createElement("style");
    css.textContent =
      "#demobar{position:fixed;z-index:2147483000;top:10px;right:10px;display:flex;gap:10px;align-items:center;" +
      "padding:7px 8px 7px 14px;border-radius:999px;font:500 13px/1.2 system-ui,-apple-system,Segoe UI,sans-serif;" +
      "color:#fff;background:rgba(20,22,28,.55);border:1px solid rgba(255,255,255,.18);" +
      "-webkit-backdrop-filter:blur(14px);backdrop-filter:blur(14px);box-shadow:0 6px 24px rgba(0,0,0,.25)}" +
      "#demobar .k{opacity:.75}#demobar kbd{font:inherit;padding:1px 6px;border-radius:5px;background:rgba(255,255,255,.14)}" +
      "#demobar a{color:#111;background:#fff;text-decoration:none;padding:5px 12px;border-radius:999px;font-weight:600}" +
      "#demobar a:focus-visible{outline:2px solid #fff;outline-offset:2px}" +
      "#demobar button{all:unset;cursor:pointer;opacity:.7;padding:0 6px;font-size:16px}" +
      "#demobar>*{white-space:nowrap}" +
      "@media (max-width:700px){#demobar .k{display:none}#demonote{font-size:11px;padding:4px 8px}}" +
      "#demonote{position:fixed;z-index:2147483000;left:50%;bottom:8px;transform:translateX(-50%);max-width:calc(100% - 32px);box-sizing:border-box;" +
      "padding:5px 12px;border-radius:8px;text-align:center;font:400 12px/1.4 system-ui,-apple-system,Segoe UI,sans-serif;" +
      "color:rgba(255,255,255,.75);background:rgba(20,22,28,.5);pointer-events:none}";
    document.head.appendChild(css);
    var bar = document.createElement("div");
    bar.id = "demobar";
    bar.innerHTML =
      "<span><b>Glass Home</b> web demo</span>" +
      "<span class=\"k\"><kbd>←↑→↓</kbd> move · <kbd>Enter</kbd> OK · <kbd>Esc</kbd> back · <kbd>N</kbd> notification</span>" +
      "<a href=\"" + REPO + "\" target=\"_blank\" rel=\"noopener\">GitHub ↗</a>" +
      "<button type=\"button\" aria-label=\"Hide demo bar\">×</button>";
    bar.querySelector("button").addEventListener("click", function () { bar.remove(); });
    document.body.appendChild(bar);

    var note = document.createElement("div");
    note.id = "demonote";
    note.textContent = "Demo notes: smart-home devices and cameras are simulated. The dock's bounce and edge fade " +
      "(hinting at more apps) are only in this web demo, not in the TV app.";
    document.body.appendChild(note);
    mockupPanel();
  });
})();
