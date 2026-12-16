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
final class LibraryScreen {
    final MainActivity app;
    LibraryScreen(MainActivity app) { this.app = app; }

    void showLibrary() {
        if (app.prefs.getVisibility() == View.VISIBLE) app.prefs.setVisibility(View.GONE);
        app.stopEditing();
        app.closeFind();
        LinearLayout body = app.column();
        body.setPadding(app.dp(14), app.dp(68), app.dp(14), app.dp(90));
        final LinearLayout rows = app.column();
        app.tabBar(body, new String[]{"Tabs", "Saved", "Reading", "History", "Offline"},
                new int[]{Icon.TABS, Icon.STAR, Icon.LIST, Icon.CLOCK, Icon.SAVE}, app.libSection, new LiquidTabs.Picked() {
            public void at(int n) {
                if (app.library.getVisibility() != View.VISIBLE) return;   // closed in the meantime
                app.libSection = n;
                showLibrary();
            }
        });
        final EditText search = app.field(app.libQuery, "Search");
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                app.libQuery = s.toString();
                fillLibrary(rows);
            }
            public void afterTextChanged(android.text.Editable e) { }
        });
        body.addView(search);
        body.addView(rows);
        fillLibrary(rows);
        Glass.Backdrop back = app.fillScreen(app.library, body);
        app.header(app.library, back, "Library");
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(app.dp(140), app.dp(52), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = app.dp(14);
        app.library.addView(app.glassButton(back, "Done", new Action() { public void run() { hideLibrary(); } }), lp);
        app.library.setVisibility(View.VISIBLE);
    }

    void hideLibrary() {
        app.keyboard(app.library, false);
        app.library.setVisibility(View.GONE);
        app.refresh();
    }

    void fillLibrary(LinearLayout rows) {
        rows.removeAllViews();
        String q = app.libQuery.trim().toLowerCase();
        int shown = 0;
        if (app.libSection == 0) {
            for (final Tab t : app.tabs) {
                String title = t.url == null ? "Start Page" : t.title.length() > 0 ? t.title : Url.host(t.url);
                if (!(title + " " + t.url).toLowerCase().contains(q)) continue;
                shown++;
                libraryRow(rows, title, t.url == null ? "" : Url.host(t.url), new Action() { public void run() {
                    hideLibrary();
                    app.select(t);
                } }, null);
            }
        } else {
            final String key = app.libSection == 1 ? Store.FAV : app.libSection == 2 ? Store.READ
                    : app.libSection == 3 ? Store.HIST : Store.OFFLINE;
            if (key.equals(Store.HIST) && q.length() == 0 && !app.store.list(key).isEmpty()) {
                LinearLayout tools = new LinearLayout(app);
                tools.setPadding(app.dp(8), app.dp(6), 0, 0);
                tools.addView(app.chip("Clear Today", new Action() { public void run() { deleteHistory(true); } }));
                tools.addView(app.chip("Clear All", new Action() { public void run() { deleteHistory(false); } }));
                rows.addView(tools);
            }
            String day = "";
            for (final Store.Item it : app.store.list(key)) {
                String date = it.at == 0 ? "Earlier" : android.text.format.DateUtils.isToday(it.at) ? "Today"
                        : java.text.DateFormat.getDateInstance().format(new java.util.Date(it.at));
                if (!(it.title + " " + it.url + " " + date).toLowerCase().contains(q)) continue;
                if (++shown > 200) break;
                if (key.equals(Store.HIST) && !date.equals(day)) {
                    day = date;
                    TextView h = app.label(date, 13, app.sub);
                    h.setPadding(app.dp(8), app.dp(14), 0, 0);
                    rows.addView(h);
                }
                libraryRow(rows, it.title, Url.host(it.url), new Action() { public void run() {
                    hideLibrary();
                    if (key.equals(Store.OFFLINE)) app.openOffline(it);
                    else app.load(it.url);
                } }, new Action() { public void run() { itemMenu(key, it); } });
            }
        }
        if (shown == 0) {
            TextView none = app.label(q.length() > 0 ? "No matches" : "Nothing here yet", 14, app.sub);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, app.dp(60), 0, 0);
            rows.addView(none);
        }
    }

    void deleteHistory(final boolean todayOnly) {
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        app.add(n, a, "Delete", new Action() { public void run() {
            List<Store.Item> keep = app.store.list(Store.HIST);
            for (int i = keep.size() - 1; i >= 0; i--)
                if (!todayOnly || android.text.format.DateUtils.isToday(keep.get(i).at)) keep.remove(i);
            app.store.save(Store.HIST, keep);
            showLibrary();
        } });
        app.add(n, a, "Cancel", new Action() { public void run() { } });
        app.sheet(todayOnly ? "Delete today's history?" : "Delete all history?", n, a);
    }

    void libraryRow(LinearLayout rows, String title, String detail, Action open, final Action more) {
        TextView t = app.label(title + "\n" + detail, 14, app.text);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(app.dp(16), app.dp(10), app.dp(16), app.dp(10));
        t.setBackground(app.round(app.card, 16));
        app.click(t, open);
        if (more != null) t.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { more.run(); return true; }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = app.dp(8);
        rows.addView(t, lp);
    }

    void itemMenu(final String key, final Store.Item it) {
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        app.add(n, a, "Open in New Tab", new Action() { public void run() { hideLibrary(); app.newTab(it.url, false); } });
        if (key.equals(Store.HIST)) app.add(n, a, "Delete All From This Site", new Action() { public void run() {
            List<Store.Item> keep = app.store.list(key);
            for (int i = keep.size() - 1; i >= 0; i--)
                if (Url.host(keep.get(i).url).equals(Url.host(it.url))) keep.remove(i);
            app.store.save(key, keep);
            showLibrary();
        } });
        if (!key.equals(Store.HIST) && !key.equals(Store.OFFLINE)) app.add(n, a, "Edit", new Action() { public void run() { app.edit(key, it); } });
        app.add(n, a, "Copy Link", new Action() { public void run() { app.copyText(it.url); } });
        app.add(n, a, "Delete", new Action() { public void run() {
            app.store.delete(key, it.url);
            if (key.equals(Store.OFFLINE)) app.offlineFile(it.url).delete();
            showLibrary();
        } });
        app.sheet(it.title, n, a);
    }
}
