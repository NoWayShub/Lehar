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

    static final String[] TITLES = {"", "Favourites", "Reading List", "History", "Offline"};
    static final String[][] EMPTY = {
        {"", ""},
        {"No Favourites", "Pages you add with the page menu will show up here."},
        {"No Reading List Items", "Save pages to read later, then find them here."},
        {"No History", "Sites you visit will show up here."},
        {"No Offline Pages", "Pages you save for offline reading will show up here."}};

    int libBg() { return app.dark ? 0xFF000000 : 0xFFF2F2F7; }
    int libCard() { return app.dark ? 0xFF1C1C1E : 0xFFFFFFFF; }

    void showLibrary() {
        if (app.prefs.getVisibility() == View.VISIBLE) app.prefs.setVisibility(View.GONE);
        app.stopEditing();
        app.closeFind();
        if (app.libSection < 1) app.libSection = 1;
        app.screenBg = libBg();
        LinearLayout body = app.column();
        body.setPadding(app.dp(16), app.dp(14), app.dp(16), app.dp(100));
        final LinearLayout rows = app.column();
        app.tabBar(body, new String[]{"", "", "", ""},
                new int[]{Icon.BOOK, Icon.GLASSES, Icon.CLOCK, Icon.SAVE}, app.libSection - 1, new LiquidTabs.Picked() {
            public void at(int n) {
                if (app.library.getVisibility() != View.VISIBLE) return;   // closed in the meantime
                app.libSection = n + 1;
                app.libQuery = "";
                showLibrary();
            }
        });

        LinearLayout head = new LinearLayout(app);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(app.dp(4), app.dp(12), 0, app.dp(10));
        TextView title = app.label(TITLES[app.libSection], 32, app.text);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Icon dots = new Icon(app, Icon.DOTS, app.text);
        dots.setBackground(app.round(libCard(), 22));
        dots.setContentDescription("More");
        app.click(dots, new Action() { public void run() { moreMenu(); } });
        head.addView(dots, app.size(44, 44));
        body.addView(head);

        if (app.libSection >= 2) {
            final EditText search = app.field(app.libQuery, "Search " + TITLES[app.libSection]);
            search.setBackground(app.round(libCard(), 12));
            search.setPadding(app.dp(14), 0, app.dp(14), 0);
            search.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                public void onTextChanged(CharSequence s, int a, int b, int c) {
                    app.libQuery = s.toString();
                    fillLibrary(rows);
                }
                public void afterTextChanged(android.text.Editable e) { }
            });
            body.addView(search, new LinearLayout.LayoutParams(-1, app.dp(44)));
        }
        body.addView(rows);
        fillLibrary(rows);
        Glass.Backdrop back = app.fillScreen(app.library, body);
        app.screenBg = app.bg;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(app.dp(140), app.dp(52), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = app.dp(14);
        app.library.addView(app.glassButton(back, "Done", new Action() { public void run() { hideLibrary(); } }), lp);
        app.library.setVisibility(View.VISIBLE);
    }

    void hideLibrary() {
        app.keyboard(app.library, false);
        app.library.setVisibility(View.GONE);
        app.screenBg = app.bg;
        app.refresh();
    }

    String keyFor(int section) {
        return section == 1 ? Store.FAV : section == 2 ? Store.READ : section == 3 ? Store.HIST : Store.OFFLINE;
    }

    void moreMenu() {
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        final String key = keyFor(app.libSection);
        if (app.store.list(key).isEmpty()) { app.toast("Nothing to delete"); return; }
        if (key.equals(Store.HIST)) {
            app.add(n, a, "Clear Today", new Action() { public void run() { deleteHistory(true); } });
            app.add(n, a, "Clear All History", new Action() { public void run() { deleteHistory(false); } });
        } else {
            app.add(n, a, "Delete All", new Action() { public void run() { deleteAll(key); } });
        }
        app.add(n, a, "Cancel", new Action() { public void run() { } });
        app.sheet(TITLES[app.libSection], n, a);
    }

    void deleteAll(final String key) {
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        app.add(n, a, "Delete", new Action() { public void run() {
            if (key.equals(Store.OFFLINE))
                for (Store.Item it : app.store.list(key)) app.offlineFile(it.url).delete();
            app.store.save(key, new ArrayList<Store.Item>());
            showLibrary();
        } });
        app.add(n, a, "Cancel", new Action() { public void run() { } });
        app.sheet("Delete everything in " + TITLES[app.libSection] + "?", n, a);
    }

    void fillLibrary(LinearLayout rows) {
        rows.removeAllViews();
        String q = app.libSection >= 2 ? app.libQuery.trim().toLowerCase() : "";
        int shown = 0;
        final String key = keyFor(app.libSection);
        LinearLayout group = null;
        String day = "";
        for (final Store.Item it : app.store.list(key)) {
            String date = it.at == 0 ? "Earlier" : android.text.format.DateUtils.isToday(it.at) ? "Today"
                    : java.text.DateFormat.getDateInstance().format(new java.util.Date(it.at));
            if (!(it.title + " " + it.url + " " + date).toLowerCase().contains(q)) continue;
            if (++shown > 200) break;
            if (group == null || (key.equals(Store.HIST) && !date.equals(day))) {
                day = date;
                if (key.equals(Store.HIST)) {
                    TextView h = app.label(date, 20, app.text);
                    h.setTypeface(Typeface.DEFAULT_BOLD);
                    h.setPadding(app.dp(6), app.dp(22), 0, app.dp(8));
                    rows.addView(h);
                } else if (group == null) {
                    View gap = new View(app);
                    rows.addView(gap, new LinearLayout.LayoutParams(-1, app.dp(6)));
                }
                group = app.column();
                group.setBackground(app.round(libCard(), 14));
                group.setClipToOutline(true);
                rows.addView(group, new LinearLayout.LayoutParams(-1, -2));
            }
            libraryRow(group, it, new Action() { public void run() {
                hideLibrary();
                if (key.equals(Store.OFFLINE)) app.openOffline(it);
                else app.load(it.url);
            } }, new Action() { public void run() { itemMenu(key, it); } });
        }
        if (shown == 0) {
            String[] words = q.length() > 0 ? new String[]{"No Results", "Try a different search."} : EMPTY[app.libSection];
            LinearLayout none = app.column();
            none.setGravity(Gravity.CENTER_HORIZONTAL);
            none.setPadding(app.dp(30), app.dp(90), app.dp(30), 0);
            TextView big = app.label(words[0], 22, app.text);
            big.setTypeface(Typeface.DEFAULT_BOLD);
            big.setGravity(Gravity.CENTER);
            none.addView(big);
            TextView small = app.label(words[1], 15, app.sub);
            small.setGravity(Gravity.CENTER);
            small.setPadding(0, app.dp(8), 0, 0);
            none.addView(small);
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

    void libraryRow(LinearLayout group, Store.Item it, Action open, final Action more) {
        if (group.getChildCount() > 0) {
            View line = new View(app);
            line.setBackgroundColor(app.rule);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 1);
            rp.leftMargin = app.dp(62);
            group.addView(line, rp);
        }
        LinearLayout row = new LinearLayout(app);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(app.dp(14), app.dp(9), app.dp(14), app.dp(9));
        String h = Url.host(it.url);
        Bitmap icon = android.graphics.BitmapFactory.decodeFile(app.iconFile(it.url).getPath());
        if (icon == null) {
            TextView letter = app.label((it.title.length() > 0 ? it.title : h + "?").substring(0, 1).toUpperCase(), 17, Color.WHITE);
            letter.setGravity(Gravity.CENTER);
            int[] colors = {0xFF007AFF, 0xFFFF3B30, 0xFF34C759, 0xFFFF9500, 0xFFAF52DE, 0xFF5856D6};
            letter.setBackground(app.round(colors[(h.hashCode() & 0x7fffffff) % colors.length], 8));
            row.addView(letter, app.size(36, 36));
        } else {
            android.widget.ImageView image = new android.widget.ImageView(app);
            image.setImageBitmap(icon);
            image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            int pad = icon.getWidth() < 96 ? app.dp(7) : 0;
            image.setPadding(pad, pad, pad, pad);
            image.setBackground(app.round(MainActivity.tileColor(icon), 8));
            image.setClipToOutline(true);
            row.addView(image, app.size(36, 36));
        }
        LinearLayout words = app.column();
        words.setPadding(app.dp(12), 0, 0, 0);
        TextView t = app.label(it.title.length() > 0 ? it.title : h, 16, app.text);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(t);
        TextView d = app.label(h, 13, app.sub);
        d.setSingleLine(true);
        d.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(d);
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        app.click(row, open);
        if (more != null) row.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { more.run(); return true; }
        });
        group.addView(row, new LinearLayout.LayoutParams(-1, -2));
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
