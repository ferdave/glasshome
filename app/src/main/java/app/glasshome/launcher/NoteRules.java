package app.glasshome.launcher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns a Hubitat Maker API event into a notification for core.js notify(), using the rules in
 * config.json "notifications.rules". A rule matches on attribute (required), and optionally on
 * device id, an exact value, or a number below a limit. Title/body may use {name} and {value}.
 * The same rule won't fire again within its cooldown (seconds, default 30): doorbells and door
 * sensors often send a burst of events for one press or opening.
 */
final class NoteRules {
    private final JSONArray rules;
    private final Map<Integer, Long> lastFired = new HashMap<>();

    NoteRules(JSONObject config) {
        JSONObject n = config.optJSONObject("notifications");
        JSONArray r = n == null ? null : n.optJSONArray("rules");
        rules = r == null ? new JSONArray() : r;
    }

    boolean isEmpty() {
        return rules.length() == 0;
    }

    /** event = the Maker API POST body's "content" object; null if no rule matches. */
    JSONObject match(JSONObject event, long nowMs) throws Exception {
        if (event == null) return null;
        String attr = event.optString("name");
        String value = event.optString("value");
        String device = event.optString("deviceId");
        String name = event.optString("displayName", "Device");
        for (int i = 0; i < rules.length(); i++) {
            JSONObject r = rules.optJSONObject(i);
            if (r == null || !attr.equals(r.optString("attribute"))) continue;
            if (r.has("device") && !r.optString("device").equals(device)) continue;
            if (r.has("value") && !r.optString("value").equals(value)) continue;
            if (r.has("below")) {
                double v;
                try { v = Double.parseDouble(value); } catch (NumberFormatException e) { continue; }
                if (!(v < r.optDouble("below"))) continue;
            }
            Long last = lastFired.get(i);
            if (last != null && nowMs - last < r.optLong("cooldown", 30) * 1000L) return null;
            lastFired.put(i, nowMs);
            JSONObject note = new JSONObject();
            note.put("title", fill(r.optString("title", "{name}: {value}"), name, value));
            if (r.has("body")) note.put("body", fill(r.optString("body"), name, value));
            note.put("icon", r.optString("icon", "info"));
            note.put("urgent", r.optBoolean("urgent", false));
            if (r.has("cam")) note.put("cam", r.optString("cam"));
            return note;
        }
        return null;
    }

    private static String fill(String t, String name, String value) {
        return t.replace("{name}", name).replace("{value}", value);
    }
}
