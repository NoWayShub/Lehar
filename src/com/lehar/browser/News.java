package com.lehar.browser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Headlines for the start page, read from the publishers' RSS feeds. No Android imports. */
public final class News {
    public static final String[] TOPICS = {"Top", "India", "Tech", "Cricket", "Sports"};
    private static final String[] FEEDS = {
        "https://feeds.feedburner.com/ndtvnews-top-stories",
        "https://feeds.feedburner.com/ndtvnews-india-news",
        "https://feeds.feedburner.com/gadgets360-latest",
        "https://feeds.feedburner.com/ndtvsports-cricket",
        "https://feeds.feedburner.com/ndtvsports-latest"};
    private static final String[] SOURCES = {"NDTV", "NDTV", "Gadgets 360", "NDTV Sports", "NDTV Sports"};

    public static final class Story {
        public final String title, link, image, source;
        public final long at;
        Story(String title, String link, String image, String source, long at) {
            this.title = title; this.link = link; this.image = image; this.source = source; this.at = at;
        }
    }

    private static final Pattern ITEM = Pattern.compile("<item[\\s>].*?</item>", Pattern.DOTALL);
    private static final Pattern[] IMAGES = {
        Pattern.compile("<media:(?:content|thumbnail)[^>]*?\\burl=[\"']([^\"']+)"),
        Pattern.compile("<enclosure[^>]*?\\burl=[\"']([^\"']+)"),
        Pattern.compile("<(?:StoryImage|fullimage)>\\s*(?:<!\\[CDATA\\[)?\\s*([^<\\]]+)"),
        Pattern.compile("<img[^>]*?\\bsrc=(?:[\"']|&quot;)(https?://[^\"'&]+)")};

    public static List<Story> parse(String xml, String source, int max) {
        List<Story> out = new ArrayList<Story>();
        Matcher m = ITEM.matcher(xml);
        while (out.size() < max && m.find()) {
            String item = m.group();
            String title = tag(item, "title"), link = tag(item, "link");
            if (title.length() == 0 || !link.startsWith("http")) continue;
            String image = null;
            for (Pattern p : IMAGES) {
                Matcher i = p.matcher(item);
                if (i.find()) { image = unescape(i.group(1).trim()); break; }
            }
            if (image != null && image.startsWith("http://")) image = "https://" + image.substring(7);
            out.add(new Story(title, link, image, source, date(tag(item, "pubDate"))));
        }
        return out;
    }

    private static String tag(String item, String name) {
        Matcher m = Pattern.compile("<" + name + "(?:\\s[^>]*)?>(.*?)</" + name + ">", Pattern.DOTALL).matcher(item);
        if (!m.find()) return "";
        String v = m.group(1).trim();
        if (v.startsWith("<![CDATA[") && v.endsWith("]]>")) v = v.substring(9, v.length() - 3);
        return unescape(v).replaceAll("\\s+", " ").trim();
    }

    static String unescape(String s) {
        Matcher m = Pattern.compile("&(#x?[0-9a-fA-F]+|amp|lt|gt|quot|apos|nbsp);").matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            String e = m.group(1), r;
            if (e.equals("amp")) r = "&";
            else if (e.equals("lt")) r = "<";
            else if (e.equals("gt")) r = ">";
            else if (e.equals("quot")) r = "\"";
            else if (e.equals("apos")) r = "'";
            else if (e.equals("nbsp")) r = " ";
            else {
                try {
                    r = new String(Character.toChars(e.charAt(1) == 'x' ? Integer.parseInt(e.substring(2), 16)
                            : Integer.parseInt(e.substring(1))));
                } catch (IllegalArgumentException bad) { r = ""; }
            }
            m.appendReplacement(b, Matcher.quoteReplacement(r));
        }
        m.appendTail(b);
        return b.toString();
    }

    private static long date(String s) {
        Date d = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).parse(s, new ParsePosition(0));
        return d == null ? 0 : d.getTime();
    }

    public static String ago(long then, long now) {
        if (then <= 0) return "";
        long min = Math.max(0, (now - then) / 60000);
        if (min < 60) return Math.max(1, min) + "m ago";
        if (min < 24 * 60) return min / 60 + "h ago";
        return min / (24 * 60) + "d ago";
    }

    /** The raw feed, or null when it could not be fetched. */
    public static String download(int topic) {
        byte[] data = bytes(FEEDS[topic], 2000000);
        try {
            return data == null ? null : new String(data, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    public static String source(int topic) { return SOURCES[topic]; }

    public static byte[] bytes(String url, int max) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            try {
                if (c.getResponseCode() != 200) return null;
                InputStream in = c.getInputStream();
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n = in.read(buf); n >= 0; n = in.read(buf)) {
                    data.write(buf, 0, n);
                    if (data.size() > max) return null;
                }
                in.close();
                return data.toByteArray();
            } finally {
                c.disconnect();
            }
        } catch (IOException e) {
            return null;
        }
    }
}
