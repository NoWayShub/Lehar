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
final class NewsFeed {
    final MainActivity app;
    NewsFeed(MainActivity app) { this.app = app; }

    void drawNews() {
        final LinearLayout box = app.newsBox;
        if (box == null) return;
        box.removeAllViews();
        final int topic = app.store.cfg.getInt("topic", 0) % News.TOPICS.length;

        TextView head = app.label("Discover", 20, app.text);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setPadding(app.dp(4), app.dp(28), 0, app.dp(10));
        box.addView(head);

        app.tabBar(box, News.TOPICS, new int[]{Icon.FLAME, Icon.PIN, Icon.CHIP, Icon.BALL, Icon.TROPHY}, topic,
                new LiquidTabs.Picked() {
            public void at(int n) {
                app.store.cfg.edit().putInt("topic", n).apply();
                app.newsShown = 8;
                app.newsFailed.clear();
                drawNews();
            }
        });

        List<News.Story> list = app.news.get(topic);
        java.io.File saved = new java.io.File(app.getCacheDir(), "news" + topic + ".xml");
        Long tried = app.newsTried.get(topic);
        long fetched = Math.max(saved.lastModified(), tried == null ? 0 : tried);
        boolean stale = System.currentTimeMillis() - fetched > 30 * 60000L;
        if (list == null && saved.exists()) {
            try {
                java.io.FileInputStream in = new java.io.FileInputStream(saved);
                byte[] data = new byte[(int) saved.length()];
                int got = 0, n;
                while (got < data.length && (n = in.read(data, got, data.length - got)) >= 0) got += n;
                in.close();
                list = News.parse(new String(data, 0, got, "UTF-8"), News.source(topic), 30);
                if (!list.isEmpty()) app.news.put(topic, list);
            } catch (java.io.IOException ignored) { }
        }
        if (stale && !app.newsFailed.contains(topic)) fetchNews(topic, saved);

        if (list == null || list.isEmpty()) {
            TextView note = app.label(app.newsFailed.contains(topic) ? "Couldn't load stories. Tap to try again." : "Loading stories...", 14, app.sub);
            note.setGravity(Gravity.CENTER);
            note.setPadding(0, app.dp(40), 0, app.dp(40));
            note.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { app.newsFailed.remove(topic); app.newsTried.remove(topic); saved.delete(); drawNews(); }
            });
            box.addView(note);
            return;
        }
        long now = System.currentTimeMillis();
        for (int i = 0; i < Math.min(app.newsShown, list.size()); i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = app.dp(12);
            box.addView(storyCard(list.get(i), i % 4 == 0, now), lp);
        }
        if (list.size() > app.newsShown) {
            TextView more = app.label("More Stories", 15, app.accent);
            more.setGravity(Gravity.CENTER);
            more.setTypeface(Typeface.DEFAULT_BOLD);
            more.setBackground(app.round(app.card, 18));
            app.click(more, new Action() { public void run() { app.newsShown += 8; drawNews(); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, app.dp(48));
            lp.topMargin = app.dp(12);
            box.addView(more, lp);
        }
    }

    void fetchNews(final int topic, final java.io.File saved) {
        if (!app.newsBusy.add(topic)) return;
        app.newsTried.put(topic, System.currentTimeMillis());
        app.pictures.execute(new Runnable() { public void run() {
            final String xml = News.download(topic);
            final List<News.Story> list = xml == null ? null : News.parse(xml, News.source(topic), 30);
            if (list != null && !list.isEmpty()) {
                try {
                    java.io.FileOutputStream out = new java.io.FileOutputStream(saved);
                    out.write(xml.getBytes("UTF-8"));
                    out.close();
                } catch (java.io.IOException ignored) { }
            }
            app.runOnUiThread(new Runnable() { public void run() {
                app.newsBusy.remove(topic);
                if (list == null || list.isEmpty()) app.newsFailed.add(topic);
                else app.news.put(topic, list);
                if (app.newsBox != null && app.store.cfg.getInt("topic", 0) % News.TOPICS.length == topic) drawNews();
            } });
        } });
    }

    /** A large card with the picture on top, or a compact one with it on the side. */
    View storyCard(final News.Story s, boolean large, long now) {
        LinearLayout card = new LinearLayout(app);
        card.setOrientation(large ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        card.setBackground(app.round(app.card, 18));
        card.setClipToOutline(true);
        android.widget.ImageView picture = new android.widget.ImageView(app);
        picture.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        picture.setBackgroundColor(app.pic);
        LinearLayout words = app.column();
        words.setPadding(app.dp(14), app.dp(12), app.dp(14), app.dp(12));
        TextView title = app.label(s.title, large ? 17 : 14, app.text);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setMaxLines(3);
        title.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(title);
        String ago = News.ago(s.at, now);
        TextView by = app.label(ago.length() > 0 ? s.source + "  \u00b7  " + ago : s.source, 12, app.sub);
        by.setPadding(0, app.dp(6), 0, 0);
        words.addView(by);
        if (large) {
            if (s.image != null) card.addView(picture, new LinearLayout.LayoutParams(-1, app.dp(180)));
            card.addView(words);
        } else {
            card.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            if (s.image != null) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(app.dp(104), app.dp(96));
                lp.gravity = Gravity.CENTER_VERTICAL;
                card.addView(picture, lp);
            }
        }
        if (s.image != null) photo(s.image, picture);
        app.click(card, new Action() { public void run() { app.load(s.link); } });
        return card;
    }

    void photo(final String url, final android.widget.ImageView into) {
        Bitmap have = app.photos.get(url);
        if (have != null) { into.setImageBitmap(have); return; }
        app.pictures.execute(new Runnable() { public void run() {
            byte[] data = News.bytes(url, 3000000);
            if (data == null) return;
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length, o);
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= 600) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            final Bitmap b = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (b == null) return;
            app.runOnUiThread(new Runnable() { public void run() {
                app.photos.put(url, b);
                into.setImageBitmap(b);
                into.setAlpha(0f);
                into.animate().alpha(1).setDuration(220).start();
            } });
        } });
    }
}
