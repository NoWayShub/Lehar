package com.lehar.browser;

import java.net.URLEncoder;
import java.util.regex.Pattern;

/** Address bar text -> URL. No Android imports, so it can be tested on the JVM. */
public final class Url {
    private static final Pattern HOST = Pattern.compile(
        "^(localhost|(\\d{1,3}\\.){3}\\d{1,3}|([\\p{L}\\p{M}\\p{N}-]+\\.)+(\\p{L}[\\p{L}\\p{M}]+|xn--[a-z0-9-]+))(:\\d{1,5})?([/?#]\\S*)?$",
        Pattern.CASE_INSENSITIVE);

    public static String fromInput(String in, String searchPrefix) {
        String s = in.trim();
        String l = s.toLowerCase(java.util.Locale.ROOT);
        if (l.startsWith("http://") || l.startsWith("https://")) return s;
        if (HOST.matcher(s).matches()) return "https://" + s;
        try {
            return searchPrefix + URLEncoder.encode(s, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    public static String host(String url) {
        if (url == null) return "";
        try {
            String h = new java.net.URI(url).getHost();
            if (h == null) return url;
            return h.startsWith("www.") ? h.substring(4) : h;
        } catch (Exception e) {
            return url;
        }
    }

    /** "a.b.example.co.in" -> "example.co.in". Used to tell a site's own requests from others. */
    public static String site(String host) {
        if (host == null) return "";
        String[] p = host.split("\\.");
        if (p.length <= 2) return host;
        int keep = p[p.length - 1].length() == 2 && p[p.length - 2].length() <= 3 ? 3 : 2;
        StringBuilder out = new StringBuilder(p[p.length - keep]);
        for (int i = p.length - keep + 1; i < p.length; i++) out.append('.').append(p[i]);
        return out.toString();
    }
}
