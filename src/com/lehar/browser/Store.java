package com.lehar.browser;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Bookmarks, reading list, history and settings, kept on the phone only. */
final class Store {
    static final String FAV = "fav", READ = "read", HIST = "hist", OFFLINE = "off";

    static final class Item {
        final String title, url;
        long at;
        Item(String title, String url) { this.title = title; this.url = url; }
    }

    /** p: tabs and crash flags of this process. cfg: bookmarks, history and settings. */
    final SharedPreferences p, cfg;
    private final boolean readOnly;

    /** A private session gets its own state file and never writes the shared one. */
    Store(Context c, boolean isPrivate) {
        readOnly = isPrivate;
        cfg = c.getSharedPreferences("lehar", Context.MODE_PRIVATE);
        p = isPrivate ? c.getSharedPreferences("lehar_private", Context.MODE_PRIVATE) : cfg;
        // Older versions filled Favourites with sites the user never chose. Remove that untouched set.
        if (!isPrivate && !cfg.getBoolean("noPresets", false)) {
            List<Item> fav = list(FAV);
            String all = "";
            for (Item i : fav) all += i.url + " ";
            if (all.equals("https://www.google.com/ https://m.youtube.com/ https://www.wikipedia.org/ https://github.com/ "))
                save(FAV, new ArrayList<Item>());
            cfg.edit().putBoolean("noPresets", true).apply();
        }
    }

    List<Item> list(String key) {
        List<Item> out = new ArrayList<Item>();
        try {
            JSONArray a = new JSONArray(cfg.getString(key, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item it = new Item(o.optString("t"), o.optString("u"));
                it.at = o.optLong("a");
                out.add(it);
            }
        } catch (JSONException ignored) { }
        return out;
    }

    void save(String key, List<Item> items) {
        if (readOnly) return;
        JSONArray a = new JSONArray();
        try {
            for (Item i : items) a.put(new JSONObject().put("t", i.title).put("u", i.url).put("a", i.at));
        } catch (JSONException ignored) { }
        cfg.edit().putString(key, a.toString()).apply();
    }

    /** Newest first, no duplicates. */
    void add(String key, String title, String url) {
        List<Item> l = list(key);
        remove(l, url);
        Item it = new Item(title == null || title.length() == 0 ? Url.host(url) : title, url);
        it.at = System.currentTimeMillis();
        l.add(0, it);
        while (l.size() > (HIST.equals(key) ? 2000 : 500)) l.remove(l.size() - 1);
        save(key, l);
    }

    void delete(String key, String url) {
        List<Item> l = list(key);
        remove(l, url);
        save(key, l);
    }

    boolean has(String key, String url) {
        for (Item i : list(key)) if (i.url.equals(url)) return true;
        return false;
    }

    /** Settings stored as a set of host names, e.g. "always desktop site". */
    boolean flagged(String set, String host) {
        return cfg.getString(set, "").contains(" " + host + " ");
    }

    void flag(String set, String host, boolean on) {
        if (readOnly) return;
        String v = cfg.getString(set, "").replace(" " + host + " ", "");
        cfg.edit().putString(set, on ? v + " " + host + " " : v).apply();
    }

    private static void remove(List<Item> l, String url) {
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).url.equals(url)) l.remove(i);
    }
}
