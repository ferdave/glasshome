package app.glasshome.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Notifications over any app. Hubitat's Maker API POSTs every device event to this TV
 * ("URL to send device events to by POST" = http://<tv-ip>:<port>/); events that match a rule in
 * config.json "notifications" are drawn by assets/web/notify.html in a see-through window on top
 * of whatever is playing. Corner cards let the remote keep working in the app below; an urgent
 * one (doorbell) takes the remote until it's dismissed. Needs "display over other apps":
 *   adb shell appops set app.glasshome.launcher SYSTEM_ALERT_WINDOW allow
 * Without it, notifications only show while Glass Home itself is on screen.
 */
public class OverlayService extends Service {
    private static final String TAG = "GlassHome";
    private static final int MAX_BODY = 64 * 1024;

    private final Handler main = new Handler(Looper.getMainLooper());
    private JSONObject config;
    private NoteRules rules;
    private ServerSocket server;
    private Thread serverThread;

    // overlay window (main thread only)
    private WindowManager wm;
    private FrameLayout root;
    private WebView page;
    private WindowManager.LayoutParams lp;
    private boolean pageReady;
    private final List<String> queue = new ArrayList<>();

    /** Starts the service if config.json has notification rules; safe to call repeatedly. */
    static void start(Context ctx) {
        if (new NoteRules(MainActivity.readConfig(ctx)).isEmpty()) return;
        try {
            ctx.startForegroundService(new Intent(ctx, OverlayService.class));
        } catch (Exception e) {
            Log.w(TAG, "notifications: can't start service: " + e);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        if (serverThread == null) {
            config = MainActivity.readConfig(this);
            rules = new NoteRules(config);
            serverThread = new Thread(this::serve, "glass-notify");
            serverThread.start();
        }
        return START_STICKY;
    }

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("listen", "Home notifications", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "listen")
                .setSmallIcon(R.drawable.icon)
                .setContentTitle("Listening for home notifications")
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(1, n);
        } catch (Exception e) {
            Log.w(TAG, "notifications: can't run in the foreground: " + e);
        }
    }

    // ---------- tiny HTTP listener for Maker API event POSTs ----------

    private void serve() {
        JSONObject n = config.optJSONObject("notifications");
        int port = n == null ? 8095 : n.optInt("port", 8095);
        Set<String> allowed = allowedSenders();
        try (ServerSocket ss = new ServerSocket(port)) {
            server = ss;
            Log.i(TAG, "notifications: listening on port " + port + " for " + allowed);
            while (!ss.isClosed()) {
                try (Socket s = ss.accept()) {
                    s.setSoTimeout(5000);
                    String from = s.getInetAddress().getHostAddress();
                    if (!allowed.contains(from)) { reply(s, 403); Log.w(TAG, "notifications: refused event from " + from); continue; }
                    String body = readBody(s.getInputStream());
                    reply(s, body == null ? 400 : 200);
                    if (body == null) continue;
                    JSONObject note = rules.match(new JSONObject(body).optJSONObject("content"), System.currentTimeMillis());
                    if (note != null) main.post(() -> show(note.toString()));
                } catch (Exception e) {
                    if (!ss.isClosed()) Log.w(TAG, "notifications: bad event: " + e);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "notifications: listener stopped: " + e);
        }
    }

    /** Only the Hubitat hub may send events, plus any IPs in notifications.allowFrom (e.g. a PC, for testing). */
    private Set<String> allowedSenders() {
        Set<String> out = new HashSet<>();
        JSONObject h = config.optJSONObject("hubitat");
        String host = h == null ? "" : h.optString("host").replaceAll(":\\d+$", "");
        JSONObject n = config.optJSONObject("notifications");
        JSONArray extra = n == null ? null : n.optJSONArray("allowFrom");
        List<String> names = new ArrayList<>();
        if (!host.isEmpty()) names.add(host);
        for (int i = 0; extra != null && i < extra.length(); i++) names.add(extra.optString(i));
        for (String name : names) {
            try { out.add(InetAddress.getByName(name).getHostAddress()); } catch (Exception e) { Log.w(TAG, "notifications: unknown host " + name); }
        }
        return out;
    }

    /** POST body by Content-Length, or null if it isn't a POST with a sane body. */
    static String readBody(InputStream in) throws Exception {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int c, last4 = 0;
        while (last4 != 0x0D0A0D0A) { // headers end at \r\n\r\n
            if ((c = in.read()) == -1 || head.size() > 16 * 1024) return null;
            head.write(c);
            last4 = (last4 << 8) | c;
        }
        String[] lines = head.toString(StandardCharsets.UTF_8.name()).split("\r\n");
        if (!lines[0].startsWith("POST ")) return null;
        int len = -1;
        for (String l : lines) {
            if (l.toLowerCase(Locale.ROOT).startsWith("content-length:")) len = Integer.parseInt(l.substring(15).trim());
        }
        if (len < 0 || len > MAX_BODY) return null;
        byte[] buf = new byte[len];
        int got = 0;
        while (got < len) {
            int r = in.read(buf, got, len - got);
            if (r < 0) return null;
            got += r;
        }
        return new String(buf, StandardCharsets.UTF_8);
    }

    private static void reply(Socket s, int code) throws Exception {
        OutputStream out = s.getOutputStream();
        out.write(("HTTP/1.1 " + code + (code == 200 ? " OK" : " Error") + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    // ---------- the overlay window ----------

    private void show(String noteJson) {
        if (!Settings.canDrawOverlays(this)) {
            WebView w = MainActivity.shown; // fallback: only while Glass Home is on screen
            if (w != null) w.evaluateJavascript("window.notify && notify(" + noteJson + ")", null);
            else Log.i(TAG, "notifications: not allowed to draw over apps; dropped " + noteJson);
            return;
        }
        if (page == null) openWindow();
        if (pageReady) page.evaluateJavascript("show(" + noteJson + ")", null);
        else queue.add(noteJson);
    }

    private void openWindow() {
        wm = getSystemService(WindowManager.class);
        root = new FrameLayout(this) {
            // Only reached while an urgent notification has the remote: same keys as MainActivity
            @Override
            public boolean dispatchKeyEvent(KeyEvent ev) {
                String k = null;
                switch (ev.getKeyCode()) {
                    case KeyEvent.KEYCODE_DPAD_UP: k = "u"; break;
                    case KeyEvent.KEYCODE_DPAD_DOWN: k = "d"; break;
                    case KeyEvent.KEYCODE_DPAD_LEFT: k = "l"; break;
                    case KeyEvent.KEYCODE_DPAD_RIGHT: k = "r"; break;
                    case KeyEvent.KEYCODE_DPAD_CENTER:
                    case KeyEvent.KEYCODE_ENTER:
                    case KeyEvent.KEYCODE_NUMPAD_ENTER: k = "ok"; break;
                    case KeyEvent.KEYCODE_BACK: k = "back"; break;
                    default: return super.dispatchKeyEvent(ev);
                }
                if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) {
                    page.evaluateJavascript("back".equals(k) ? "window.onTvBack()" : "window.__tvKey('" + k + "')", null);
                }
                return true;
            }
        };
        page = new WebView(this);
        page.setBackgroundColor(Color.TRANSPARENT);
        page.getSettings().setJavaScriptEnabled(true);
        page.getSettings().setAllowFileAccess(true);
        page.addJavascriptInterface(new Bridge(), "GlassHome");
        page.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                pageReady = true;
                for (String q : queue) v.evaluateJavascript("show(" + q + ")", null);
                queue.clear();
            }
        });
        root.addView(page);
        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                passThrough(), PixelFormat.TRANSLUCENT);
        wm.addView(root, lp);
        page.loadUrl("file:///android_asset/web/notify.html");
    }

    /** Corner cards only: the window can't take the remote or touches, so the app below keeps them. */
    private static int passThrough() {
        return WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
    }

    private void setState(int open, boolean urgent) {
        if (root == null) return;
        if (open <= 0) { closeWindow(); return; }
        int flags = urgent ? WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN : passThrough();
        if (lp.flags != flags) {
            lp.flags = flags;
            wm.updateViewLayout(root, lp);
            if (urgent) root.requestFocus();
        }
    }

    private void closeWindow() {
        if (root == null) return;
        try { wm.removeView(root); } catch (Exception ignored) { }
        page.destroy();
        root = null;
        page = null;
        pageReady = false;
        queue.clear();
    }

    /** window.GlassHome inside notify.html */
    private class Bridge {
        @JavascriptInterface
        public String getConfig() { return MainActivity.pageConfig(OverlayService.this, config); }

        @JavascriptInterface
        public String getPref(String key) {
            return getSharedPreferences("glass", MODE_PRIVATE).getString("p_" + key, "");
        }

        /** How many notifications are on screen, and whether one of them should have the remote. */
        @JavascriptInterface
        public void overlayState(int open, boolean urgent) { main.post(() -> setState(open, urgent)); }

        /** "View camera": open Glass Home's dashboard on that camera (allowed from the background
         *  because the app may draw over other apps). */
        @JavascriptInterface
        public void openCamera(String src) {
            main.post(() -> {
                Intent i = new Intent(OverlayService.this, MainActivity.class)
                        .putExtra("page", "dashboard").putExtra("cam", src)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(i); } catch (Exception e) { Log.w(TAG, "notifications: can't open camera: " + e); }
            });
        }
    }

    @Override
    public void onDestroy() {
        try { if (server != null) server.close(); } catch (Exception ignored) { }
        main.post(this::closeWindow);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
