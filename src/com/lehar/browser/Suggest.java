package com.lehar.browser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Address bar suggestions. No Android imports, so it can be tested on the JVM. */
public final class Suggest {
    /** Same order as the search engine list in settings. */
    private static final String[] ENDPOINTS = {
        "https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&q=",
        "https://duckduckgo.com/ac/?type=list&q=",
        "https://api.bing.com/osjson.aspx?query=",
        "https://search.brave.com/api/suggest?q="};

    /** Text that looks like an address or contains a login is never sent to the search engine. */
    public static boolean sendable(String q) {
        return q.length() > 0 && q.length() <= 80 && q.indexOf('/') < 0 && q.indexOf('@') < 0;
    }

    public static List<String> online(int engine, String q) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(ENDPOINTS[engine] + URLEncoder.encode(q, "UTF-8")).openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(4000);
            try {
                if (c.getResponseCode() != 200) return new ArrayList<String>();
                String type = String.valueOf(c.getContentType()).toLowerCase(Locale.ROOT);
                InputStream in = c.getInputStream();
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                for (int n = in.read(buf); n >= 0 && data.size() < 100000; n = in.read(buf)) data.write(buf, 0, n);
                in.close();
                return parse(data.toString(type.contains("8859-1") ? "ISO-8859-1" : "UTF-8"));
            } finally {
                c.disconnect();
            }
        } catch (IOException e) {
            return new ArrayList<String>();
        }
    }

    /** Reads the second element of ["typed", ["one", "two"], ...]. */
    public static List<String> parse(String s) {
        List<String> out = new ArrayList<String>();
        int depth = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '[') depth++;
            else if (ch == ']') {
                if (depth-- == 2) break;
            } else if (ch == '"') {
                StringBuilder b = new StringBuilder();
                for (i++; i < s.length() && s.charAt(i) != '"'; i++) {
                    char c = s.charAt(i);
                    if (c == '\\' && i + 1 < s.length()) {
                        c = s.charAt(++i);
                        if (c == 'u' && i + 4 < s.length()) {
                            try { c = (char) Integer.parseInt(s.substring(i + 1, i + 5), 16); } catch (NumberFormatException e) { return out; }
                            i += 4;
                        } else if (c == 'n' || c == 't' || c == 'r') c = ' ';
                    }
                    b.append(c);
                }
                if (depth == 2) out.add(b.toString());
            }
        }
        return out;
    }

    private static String bare(String url) {
        String h = Url.host(url).toLowerCase(Locale.ROOT);
        return h.startsWith("m.") ? h.substring(2) : h;
    }

    /**
     * Sites the user has been to. Each entry is {title, url}; put favourites first, then history newest first.
     * A site whose name starts with the typed text comes first, as the site itself; then matching pages.
     */
    public static List<String[]> sites(String q, List<String[]> visited, int max) {
        String n = q.trim().toLowerCase(Locale.ROOT);
        Map<String, String[]> out = new LinkedHashMap<String, String[]>();
        if (n.length() == 0) return new ArrayList<String[]>();
        for (String[] v : visited) {
            if (out.size() >= 2 || !v[1].startsWith("http")) continue;
            String h = bare(v[1]);
            if (!h.startsWith(n)) continue;
            String root = v[1].substring(0, v[1].indexOf("//") + 2) + authority(v[1]) + "/";
            if (!out.containsKey(root)) out.put(root, new String[]{h, root});
        }
        for (String[] v : visited) {
            if (out.size() >= max) break;
            if (!v[1].startsWith("http") || out.containsKey(v[1])) continue;
            if (bare(v[1]).contains(n) || v[0].toLowerCase(Locale.ROOT).contains(n)) out.put(v[1], v);
        }
        return new ArrayList<String[]>(out.values());
    }

    private static String authority(String url) {
        int from = url.indexOf("//") + 2, to = from;
        while (to < url.length() && "/?#".indexOf(url.charAt(to)) < 0) to++;
        return url.substring(from, to);
    }
}
