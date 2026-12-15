package com.lehar.browser;

import android.content.Context;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashSet;
import java.util.Set;

/** Loads the block list and the page script from the APK's assets. */
final class AdBlock {
    private static volatile Set<String> hosts;
    static String script = "";

    static void load(final Context c) {
        try {
            BufferedReader r = reader(c, "adblock.js");
            StringBuilder b = new StringBuilder();
            for (String l = r.readLine(); l != null; l = r.readLine()) b.append(l).append('\n');
            r.close();
            script = b.toString();
        } catch (Exception ignored) { }
        if (hosts != null) return;
        new Thread() {
            @Override public void run() {
                try {
                    Set<String> s = new HashSet<String>(120000);
                    BufferedReader r = reader(c, "hosts.txt");
                    for (String l = r.readLine(); l != null; l = r.readLine()) if (l.length() > 0) s.add(l);
                    r.close();
                    hosts = s;
                } catch (Exception ignored) { }
            }
        }.start();
    }

    private static BufferedReader reader(Context c, String name) throws java.io.IOException {
        InputStream in = c.getAssets().open(name);
        return new BufferedReader(new InputStreamReader(in, "UTF-8"));
    }

    /** A site's requests to its own domain are never blocked by the host list, so pages keep working. */
    static boolean blocks(String host, String path, String pageHost) {
        if (Url.isAdPath(host, path)) return true;
        if (host == null || (pageHost.length() > 0 && Url.site(host).equals(Url.site(pageHost)))) return false;
        return Url.isAd(host) || Url.listed(hosts, host);
    }
}
