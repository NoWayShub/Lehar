package com.lehar.browser;

import android.Manifest;
import android.animation.LayoutTransition;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Message;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import com.lehar.browser.MainActivity.Tab;
import com.lehar.browser.MainActivity.Action;

/** Moved out of MainActivity unchanged; reaches the activity through "app". */
final class SettingsScreen {
    final MainActivity app;
    SettingsScreen(MainActivity app) { this.app = app; }

    void showSettings() {
        app.stopEditing();
        app.closeFind();
        drawSettings();
        if (app.prefs.getVisibility() == View.VISIBLE) return;
        app.prefs.setVisibility(View.VISIBLE);
        app.prefs.setAlpha(0);
        app.prefs.setTranslationY(app.dp(80));
        app.prefs.animate().alpha(1).translationY(0).setInterpolator(Spring.SOFT).setDuration(420).start();
    }

    void hideSettings() {
        app.prefs.animate().cancel();
        app.prefs.setVisibility(View.GONE);
        app.refresh();
    }

    /** Dark, Light or System for the whole app. Rebuilds the screen; tabs are restored. */
    void chooseTheme() {
        if (app.privateMode()) { app.toast("Change the theme from a normal tab"); return; }
        final int now = app.store.cfg.getInt("theme", 0);
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        for (int i = 0; i < 3; i++) {
            final int k = i;
            app.add(n, a, (k == now ? "\u2713 " : "") + app.THEMES[k], new Action() { public void run() {
                if (k == now) return;
                app.store.cfg.edit().putInt("theme", k).commit();
                app.recreate();
            } });
        }
        app.sheet("App Theme", n, a);
    }

    void drawSettings() {
        final android.content.SharedPreferences c = app.store.cfg;
        LinearLayout body = app.column();
        body.setPadding(app.dp(14), app.dp(68), app.dp(14), app.dp(96));

        LinearLayout g = section(body, "General");
        final int theme = c.getInt("theme", 0);
        value(g, "Appearance (whole app)", app.THEMES[theme], new Action() { public void run() { chooseTheme(); } });
        value(g, "Reduce Transparency", app.solid ? "On" : "Off", new Action() { public void run() {
            c.edit().putBoolean("solid", !c.getBoolean("solid", false)).commit();
            app.recreate();
        } });
        final int engine = c.getInt("engine", 0);
        value(g, "Search Engine", app.ENGINES[engine], new Action() { public void run() {
            List<String> n = new ArrayList<String>();
            List<Action> a = new ArrayList<Action>();
            for (int i = 0; i < app.ENGINES.length; i++) {
                final int k = i;
                app.add(n, a, (k == engine ? "\u2713 " : "") + app.ENGINES[k], new Action() { public void run() {
                    c.edit().putInt("engine", k).apply();
                    drawSettings();
                } });
            }
            app.sheet("Search Engine", n, a);
        } });
        final String home = c.getString("home", "");
        value(g, "Homepage", home.length() == 0 ? "Start Page" : Url.host(home), new Action() { public void run() {
            List<String> n = new ArrayList<String>();
            List<Action> a = new ArrayList<Action>();
            app.add(n, a, "Start Page", new Action() { public void run() { c.edit().remove("home").apply(); drawSettings(); } });
            if (app.cur.url != null && app.cur.url.startsWith("http"))
                app.add(n, a, "Use " + Url.host(app.cur.url), new Action() { public void run() {
                    c.edit().putString("home", app.cur.url).apply();
                    drawSettings();
                } });
            app.sheet("Homepage for new tabs", n, a);
        } });
        final int zoom = c.getInt("zoom", 100);
        value(g, "Text Size", zoom + "%", new Action() { public void run() {
            List<String> n = new ArrayList<String>();
            List<Action> a = new ArrayList<Action>();
            for (final int z : new int[]{80, 100, 120, 140, 160})
                app.add(n, a, (z == zoom ? "\u2713 " : "") + z + "%", new Action() { public void run() {
                    c.edit().putInt("zoom", z).apply();
                    for (Tab t : app.tabs) if (t.web != null) t.web.getSettings().setTextZoom(z);
                    drawSettings();
                } });
            app.sheet("Text Size", n, a);
        } });
        value(g, "Set as Default Browser", "", new Action() { public void run() {
            try {
                app.startActivity(new Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"));
            } catch (ActivityNotFoundException e) {
                app.toast("Open Android Settings > Apps > Default apps");
            }
        } });

        g = section(body, "Privacy");
        toggle(g, "Search Suggestions", "suggest", true);
        option(g, "Dark Websites", app.darkWeb(), new Action() { public void run() { app.setDarkWeb(!app.darkWeb()); } });
        toggle(g, "Ask Before Sites Open Tabs", "askPopups", true);
        value(g, "Block More Ads", "", new Action() { public void run() { app.adTips(); } });
        toggle(g, "Third-party Cookies", "thirdParty", true);
        toggle(g, "Clear History & Cookies on Start", "clearOnStart", false);
        value(g, "Clear Browsing Data", "", new Action() { public void run() { app.clearData(); } });
        value(g, "Reset Site Permissions", "", new Action() { public void run() {
            app.forgetPermissions(null);
            app.toast("Permissions reset");
        } });

        g = section(body, "Media & Downloads");
        toggle(g, "Allow Autoplay", "autoplay", false);
        toggle(g, "Play Audio in Background", "background", false);
        toggle(g, "Ask Before Downloading", "askDownload", true);

        g = section(body, "Glass");
        option(g, "Glass Effect", app.content.on, new Action() { public void run() {
            app.content.on = !app.content.on;
            c.edit().putBoolean("glass", app.content.on).apply();
            app.redrawGlass();
        } });
        option(g, "Frosted Style", app.frosted, new Action() { public void run() {
            app.frosted = !app.frosted;
            c.edit().putBoolean("frosted", app.frosted).apply();
            app.applyTint();
        } });
        option(g, "Live Refraction", app.content.direct, new Action() { public void run() {
            app.content.direct = !app.content.direct;
            app.content.moving = false;
            c.edit().putBoolean("live", app.content.direct).apply();
            app.content.invalidate();
            app.redrawGlass();
        } });

        g = section(body, "Bookmarks");
        value(g, "Export Bookmarks", "", new Action() { public void run() {
            app.pick(new Intent("android.intent.action.CREATE_DOCUMENT").setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, "lehar-bookmarks.json"), app.EXPORT);
        } });
        value(g, "Import Bookmarks", "", new Action() { public void run() {
            app.pick(new Intent("android.intent.action.OPEN_DOCUMENT").setType("*/*"), app.IMPORT);
        } });

        g = section(body, "About");
        String version = "";
        try { version = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName; } catch (Exception e) { }
        value(g, "Version", version, new Action() { public void run() { } });
        value(g, "Privacy Policy", "", new Action() { public void run() { app.showPolicy(); } });
        final String lastCrash = app.store.p.getString("lastCrash", null);
        if (lastCrash != null)
            value(g, "Last Crash Report", "", new Action() { public void run() {
                app.crashSheet(lastCrash, "The last time Lehar closed unexpectedly");
            } });

        Glass.Backdrop back = app.fillScreen(app.prefs, body);
        app.header(app.prefs, back, "Settings");
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(app.dp(140), app.dp(52), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = app.dp(14);
        app.prefs.addView(app.glassButton(back, "Done", new Action() { public void run() { hideSettings(); } }), lp);
    }

    LinearLayout section(LinearLayout body, String name) {
        TextView t = app.label(name, 13, app.sub);
        t.setPadding(app.dp(16), app.dp(18), 0, app.dp(8));
        body.addView(t);
        LinearLayout g = app.column();
        g.setBackground(app.round(app.card, 18));
        g.setClipToOutline(true);
        body.addView(g);
        return g;
    }

    LinearLayout settingRow(LinearLayout g, String name) {
        if (g.getChildCount() > 0) {
            View rule = new View(app);
            rule.setBackgroundColor(app.rule);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 1);
            rp.leftMargin = app.dp(16);
            g.addView(rule, rp);
        }
        LinearLayout row = new LinearLayout(app);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(app.dp(16), app.dp(6), app.dp(12), app.dp(6));
        row.setMinimumHeight(app.dp(52));
        row.addView(app.label(name, 16, app.text), new LinearLayout.LayoutParams(0, -2, 1));
        g.addView(row);
        return row;
    }

    void value(LinearLayout g, String name, String now, final Action act) {
        LinearLayout row = settingRow(g, name);
        row.addView(app.label(now, 15, app.sub));
        row.addView(new Icon(app, Icon.NEXT, app.sub), app.size(26, 26));
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { act.run(); }
        });
    }

    void option(LinearLayout g, String name, boolean on, final Action flip) {
        LinearLayout row = settingRow(g, name);
        final Toggle t = new Toggle(app, on);
        row.addView(t, app.size(51, 31));
        row.setContentDescription(name + (on ? ", on" : ", off"));
        final String title = name;
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                t.set(!t.isOn());
                v.setContentDescription(title + (t.isOn() ? ", on" : ", off"));
                flip.run();
            }
        });
    }

    void toggle(LinearLayout g, String name, final String key, final boolean initial) {
        option(g, name, app.store.cfg.getBoolean(key, initial), new Action() { public void run() {
            boolean now = !app.store.cfg.getBoolean(key, initial);
            app.store.cfg.edit().putBoolean(key, now).apply();
            for (Tab t : app.tabs) if (t.web != null) {
                if (key.equals("thirdParty")) CookieManager.getInstance().setAcceptThirdPartyCookies(t.web, now);
                if (key.equals("autoplay")) t.web.getSettings().setMediaPlaybackRequiresUserGesture(!now);
            }
        } });
    }
}
