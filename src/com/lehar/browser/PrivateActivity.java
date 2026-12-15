package com.lehar.browser;

import android.os.Build;
import android.os.Bundle;
import android.webkit.WebView;

/**
 * Private browsing. Runs in its own process with its own WebView data folder, so cookies, logins
 * and site storage are separate from normal tabs. Everything is erased when it is closed.
 */
public class PrivateActivity extends MainActivity {
    static boolean separated;

    @Override protected void onCreate(Bundle b) {
        if (!separated && Build.VERSION.SDK_INT >= 28) {
            try {
                WebView.class.getMethod("setDataDirectorySuffix", String.class).invoke(null, "private");
                separated = true;
            } catch (Exception ignored) { }
        }
        if (!separated) {  // never pretend to be private without the separate folder
            super.onCreate(b);
            finish();
            return;
        }
        super.onCreate(b);
    }

    @Override boolean privateMode() { return true; }
}
