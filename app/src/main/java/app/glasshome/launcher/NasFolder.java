package app.glasshome.launcher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wallpapers from a NAS folder shared over HTTP with a directory listing (config.json
 * "wallpapers": {"nas": "http://nas.local/wallpapers/"}): nginx autoindex, Apache, Synology Web
 * Station, `python3 -m http.server`… Images in the folder itself go in the "any" set; subfolders
 * named morning, day, evening, night, rain or snow become those sets (one level deep).
 * shortcut: SMB/NFS shares can't be read this way; serve the folder over HTTP instead.
 */
final class NasFolder {
    private static final Pattern HREF = Pattern.compile("href\\s*=\\s*[\"']([^\"'#]+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern IMAGE = Pattern.compile(".*\\.(jpe?g|png|webp)$", Pattern.CASE_INSENSITIVE);

    /** Absolute URLs of the images and subfolders a listing page links to, inside base only. */
    static List<String> links(String html, String base) throws Exception {
        List<String> out = new ArrayList<>();
        URL b = new URL(base);
        Matcher m = HREF.matcher(html);
        while (m.find()) {
            String href = m.group(1).replace("&amp;", "&");
            if (href.contains("?")) continue; // sort links (?C=N;O=D)
            String abs = new URL(b, href).toString();
            if (!abs.startsWith(base) || abs.equals(base)) continue; // parent folder, other sites
            if (abs.endsWith("/") || IMAGE.matcher(abs).matches()) {
                if (!out.contains(abs)) out.add(abs);
            }
        }
        return out;
    }

    /** The folder picked in Glass Home settings, else config.json's wallpapers.nas; "" if neither is a valid http(s) URL. */
    static String folder(String picked, JSONObject config) {
        JSONObject w = config.optJSONObject("wallpapers");
        String base = picked != null && !picked.isEmpty() ? picked : w == null ? "" : w.optString("nas");
        return clean(base);
    }

    /** base with a trailing "/", or "" if it isn't a plain http(s) URL (trust boundary: typed on the TV). */
    static String clean(String base) {
        base = base == null ? "" : base.trim();
        if (!base.matches("^https?://[^?#\\s]+$")) return "";
        return base.endsWith("/") ? base : base + "/";
    }

    /** One folder for the settings browser: {"url": ..., "dirs": ["2024/", ...], "images": 12}. */
    static JSONObject browse(String html, String base) throws Exception {
        JSONArray dirs = new JSONArray();
        int images = 0;
        for (String link : links(html, base)) {
            if (link.endsWith("/")) dirs.put(link.substring(base.length()));
            else images++;
        }
        return new JSONObject().put("url", base).put("dirs", dirs).put("images", images);
    }

    /** {"any": [...], "night": [...], ...} for a NAS folder from folder(), or {} if base is "". */
    static JSONObject list(String base) throws Exception {
        JSONObject sets = new JSONObject();
        if (base.isEmpty()) return sets;
        for (String link : links(MainActivity.httpGet(base, "NAS"), base)) {
            if (!link.endsWith("/")) { add(sets, "any", link); continue; }
            String set = link.substring(base.length(), link.length() - 1).toLowerCase(Locale.ROOT);
            if (!set.matches("morning|day|evening|night|rain|snow")) continue;
            for (String img : links(MainActivity.httpGet(link, "NAS"), link)) {
                if (!img.endsWith("/")) add(sets, set, img);
            }
        }
        return sets;
    }

    private static void add(JSONObject sets, String set, String url) throws Exception {
        if (!sets.has(set)) sets.put(set, new JSONArray());
        sets.getJSONArray(set).put(url);
    }
}
