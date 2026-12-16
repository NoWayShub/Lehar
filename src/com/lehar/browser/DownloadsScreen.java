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
import com.lehar.browser.MainActivity.Action;

/** Moved out of MainActivity unchanged; reaches the activity through "app". */
final class DownloadsScreen {
    final MainActivity app;
    DownloadsScreen(MainActivity app) { this.app = app; }

    void hideDownloads() {
        app.shelf.animate().cancel();
        app.shelf.setVisibility(View.GONE);
        app.shelf.removeCallbacks(app.downloadTick);
    }

    void drawDownloads() {
        int wasCard = app.card;
        if (app.dark) app.card = 0xFF1C1C1E;      // the Downloads page stays fully black in dark mode
        buildDownloads();
        app.card = wasCard;
    }

    void buildDownloads() {
        app.rowUpdates.clear();
        final Downloads store = Downloads.get(app);
        LinearLayout list = app.column();
        list.setPadding(app.dp(14), app.dp(68), app.dp(14), app.dp(90));
        List<Downloads.Item> items = store.snapshot();
        if (items.isEmpty()) {
            TextView none = app.label("No downloads yet", 15, app.sub);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, app.dp(120), 0, 0);
            list.addView(none);
        }
        for (final Downloads.Item d : items) {
            LinearLayout box = app.column();
            box.setBackground(app.round(app.card, 20));
            box.setPadding(app.dp(16), app.dp(12), app.dp(16), app.dp(8));
            TextView name = app.label(d.name, 15, app.text);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            box.addView(name);
            final TextView info = app.label("", 12, app.sub);
            box.addView(info);
            final ProgressBar line = new ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal);
            line.setProgressTintList(android.content.res.ColorStateList.valueOf(app.accent));
            box.addView(line, new LinearLayout.LayoutParams(-1, app.dp(8)));
            final int shown = d.state;
            LinearLayout buttons = new LinearLayout(app);
            if (d.state == Downloads.RUNNING) buttons.addView(chip("Pause", new Action() { public void run() {
                store.pause(d); drawDownloads();
            } }));
            else if (d.state == Downloads.DONE) buttons.addView(chip("Open", new Action() { public void run() {
                Intent i = store.openIntent(d);
                try {
                    if (i == null) app.toast("The file isn't ready yet");
                    else app.startActivity(i);
                } catch (ActivityNotFoundException e) {
                    app.toast("No app can open this file");
                }
            } }));
            else buttons.addView(chip(d.state == Downloads.FAILED ? "Retry" : "Resume", new Action() { public void run() {
                store.resume(d); drawDownloads();
            } }));
            buttons.addView(chip("Delete", new Action() { public void run() {
                List<String> n = new ArrayList<String>();
                List<Action> a = new ArrayList<Action>();
                app.add(n, a, "Delete File", new Action() { public void run() { store.delete(d); drawDownloads(); } });
                app.add(n, a, "Cancel", new Action() { public void run() { } });
                app.sheet(d.name, n, a);
            } }));
            box.addView(buttons);
            Runnable update = new Runnable() {
                public void run() {
                    if (d.state != shown) {
                        app.shelf.post(new Runnable() { public void run() { drawDownloads(); } });
                        return;
                    }
                    String size = mb(d.done) + (d.total > 0 && d.state != Downloads.DONE ? " / " + mb(d.total) : "");
                    String state = d.state == Downloads.RUNNING ? "Downloading" : d.state == Downloads.PAUSED ? "Paused"
                            : d.state == Downloads.DONE ? "Completed" : "Failed: " + d.error;
                    info.setText(size + "  ·  " + state);
                    line.setVisibility(d.state == Downloads.DONE ? View.GONE : View.VISIBLE);
                    line.setIndeterminate(d.total <= 0 && d.state == Downloads.RUNNING);
                    line.setProgress(d.total > 0 ? (int) (d.done * 100 / d.total) : 0);
                }
            };
            update.run();
            app.rowUpdates.add(update);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = app.dp(10);
            list.addView(box, lp);
        }
        Glass.Backdrop back = app.fillScreen(app.shelf, list);
        app.header(app.shelf, back, "Downloads");
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(app.dp(140), app.dp(52), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = app.dp(14);
        app.shelf.addView(app.glassButton(back, "Done", new Action() { public void run() { hideDownloads(); } }), lp);
    }

    static String mb(long bytes) {
        return bytes < 1048576 ? (bytes / 1024) + " KB" : String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576f);
    }

    TextView chip(String name, Action a) {
        TextView t = app.label(name, 14, app.accent);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, app.dp(8), app.dp(28), app.dp(8));
        app.click(t, a);
        return t;
    }
}
