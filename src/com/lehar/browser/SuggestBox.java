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
final class SuggestBox {
    final MainActivity app;
    SuggestBox(MainActivity app) { this.app = app; }

    void hideHints() {
        app.question++;
        if (app.asking != null) app.root.removeCallbacks(app.asking);
        if (app.hints.getVisibility() != View.VISIBLE || app.hintsLeaving) return;
        app.hintsLeaving = true;
        stopGrowing();
        app.hints.animate().alpha(0).translationY(app.dp(28)).scaleX(0.95f).scaleY(0.93f)
                .setInterpolator(Spring.SOFT).setDuration(180).withEndAction(new Runnable() { public void run() {
                    app.hints.setVisibility(View.GONE);
                    app.hintList.removeAllViews();
                    app.hintsSeen.clear();
                    app.hintsLeaving = false;
                } }).start();
        if (app.sheetView == null) app.content.whole = false;
        app.redrawGlass();
    }

    void stopGrowing() {
        if (app.hintGrow != null) app.hintGrow.cancel();
        app.hintGrow = null;
        app.hints.getLayoutParams().height = -2;
        app.hints.requestLayout();
    }

    void suggest(String raw) {
        final String q = raw.trim();
        // The page's own address, as filled in on focus, is not something the user typed.
        if (app.privateMode() || (app.cur.url != null && q.equals(app.cur.url))) { hideHints(); return; }
        final int mine = ++app.question;
        if (app.asking != null) app.root.removeCallbacks(app.asking);
        final int engine = app.store.cfg.getInt("engine", 0);
        drawHints(q, engine, new ArrayList<String>());
        if (!app.store.cfg.getBoolean("suggest", true) || !Suggest.sendable(q)) return;
        app.asking = new Runnable() { public void run() {
            app.asker.execute(new Runnable() { public void run() {
                if (mine != app.question) return;
                final List<String> found = Suggest.online(engine, q);
                app.runOnUiThread(new Runnable() { public void run() {
                    if (mine == app.question && app.editing && !found.isEmpty()) drawHints(q, engine, found);
                } });
            } });
        } };
        app.root.postDelayed(app.asking, 160);
    }

    void drawHints(String q, int engine, List<String> online) {
        final boolean fresh = app.hints.getVisibility() != View.VISIBLE || app.hintsLeaving;
        final int before = fresh ? 0 : app.hints.getHeight();
        stopGrowing();
        app.hintList.removeAllViews();
        List<String[]> sites = Suggest.sites(q, app.visited, 3);
        if (q.length() == 0) {
            // nothing typed yet: the latest sites
            for (String[] v : app.visited) {
                if (sites.size() >= 4) break;
                if (v[1].startsWith("http")) sites.add(v);
            }
        }
        // The box sits above the address bar, so the best match goes at the bottom, nearest the thumb.
        if (q.length() > 0) {
            LinearLayout g = app.group();
            List<String> words = new ArrayList<String>();
            words.add(q);
            for (String s : online) {
                if (s.equalsIgnoreCase(q)) continue;
                words.add(s);
                if (words.size() == 6) break;
            }
            for (int i = words.size() - 1; i >= 0; i--) hintRow(g, words.get(i), null, null, words.get(i));
            app.hintList.addView(g);
        }
        if (!sites.isEmpty()) {
            LinearLayout g = app.group();
            for (int i = sites.size() - 1; i >= 0; i--)
                hintRow(g, sites.get(i)[0], Url.host(sites.get(i)[1]), sites.get(i)[1], null);
            if (app.hintList.getChildCount() > 0) app.spaced(app.hintList, g);
            else app.hintList.addView(g);
        }
        if (app.hintList.getChildCount() == 0) {
            hideHints();
            return;
        }
        if (fresh) {
            app.hints.animate().cancel();
            app.hintsLeaving = false;
            app.hintsSeen.clear();
            app.hints.setVisibility(View.VISIBLE);
            app.hints.setAlpha(0);
        }
        slideRows();
        // Once the new size is known: open from the bar, or glide to the new height.
        app.hints.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            public boolean onPreDraw() {
                app.hints.getViewTreeObserver().removeOnPreDrawListener(this);
                app.hintScroll.scrollTo(0, app.hintList.getHeight());
                if (app.hintsLeaving) return true;
                if (fresh) {
                    app.hints.setPivotX(app.hints.getWidth() / 2f);
                    app.hints.setPivotY(app.hints.getHeight());
                    app.hints.setTranslationY(app.dp(36));
                    app.hints.setScaleX(0.92f);
                    app.hints.setScaleY(0.86f);
                    app.hints.animate().alpha(1).translationY(0).scaleX(1).scaleY(1)
                            .setInterpolator(Spring.SOFT).setDuration(400).start();
                } else if (before > 0 && app.hints.getHeight() != before) {
                    grow(before, app.hints.getHeight());
                    return false;
                }
                return true;
            }
        });
        app.content.whole = true;
        app.redrawGlass();
    }

    void grow(int from, int to) {
        final android.view.ViewGroup.LayoutParams lp = app.hints.getLayoutParams();
        lp.height = from;
        app.hints.requestLayout();
        app.hintGrow = android.animation.ValueAnimator.ofInt(from, to);
        app.hintGrow.setDuration(240);
        app.hintGrow.setInterpolator(Spring.SOFT);
        app.hintGrow.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator a) {
                lp.height = (Integer) a.getAnimatedValue();
                app.hints.requestLayout();
                app.hintScroll.scrollTo(0, app.hintList.getHeight());
            }
        });
        app.hintGrow.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean stopped;
            @Override public void onAnimationCancel(android.animation.Animator a) { stopped = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (stopped) return;
                lp.height = -2;
                app.hints.requestLayout();
            }
        });
        app.hintGrow.start();
    }

    /** Rows that were not there a moment ago rise into place, the nearest one first. */
    void slideRows() {
        java.util.Set<String> now = new java.util.HashSet<String>();
        int order = 0;
        for (int g = app.hintList.getChildCount() - 1; g >= 0; g--) {
            ViewGroup group = (ViewGroup) app.hintList.getChildAt(g);
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View row = group.getChildAt(i);
                String key = (String) row.getTag();
                if (key == null) continue;
                now.add(key);
                if (app.hintsSeen.contains(key)) continue;
                row.setAlpha(0);
                row.setTranslationY(app.dp(14));
                row.animate().alpha(1).translationY(0).setStartDelay(Math.min(order++, 8) * 28)
                        .setInterpolator(Spring.SOFT).setDuration(280).start();
            }
        }
        app.hintsSeen.clear();
        app.hintsSeen.addAll(now);
    }

    /** A site (url set) or a search (words set). */
    void hintRow(LinearLayout group, String title, String detail, final String url, final String words) {
        if (group.getChildCount() > 0) {
            View rule = new View(app);
            rule.setBackgroundColor(app.rule);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 1);
            rp.leftMargin = app.dp(52);
            group.addView(rule, rp);
        }
        LinearLayout row = new LinearLayout(app);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(app.dp(12), app.dp(4), app.dp(6), app.dp(4));
        row.setMinimumHeight(app.dp(52));
        Bitmap icon = url == null ? null : android.graphics.BitmapFactory.decodeFile(app.iconFile(url).getPath());
        if (icon == null) row.addView(new Icon(app, url == null ? Icon.SEARCH : Icon.PAGE, app.sub), app.size(28, 28));
        else {
            android.widget.ImageView image = new android.widget.ImageView(app);
            image.setImageBitmap(icon);
            image.setBackground(app.round(app.tileColor(icon), 7));
            image.setPadding(app.dp(3), app.dp(3), app.dp(3), app.dp(3));
            row.addView(image, app.size(28, 28));
        }
        LinearLayout words2 = app.column();
        words2.setPadding(app.dp(12), 0, app.dp(6), 0);
        TextView t = app.label(title, 16, app.text);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        words2.addView(t);
        if (detail != null) {
            TextView d = app.label(detail, 12, app.sub);
            d.setSingleLine(true);
            words2.addView(d);
        }
        row.addView(words2, new LinearLayout.LayoutParams(0, -2, 1));
        if (words != null) {
            // put the suggestion in the bar to keep typing
            Icon fillIn = new Icon(app, Icon.FILL, app.sub);
            fillIn.setContentDescription("Edit this suggestion");
            app.click(fillIn, new Action() { public void run() {
                app.address.setText(words);
                app.address.setSelection(app.address.length());
            } });
            row.addView(fillIn, app.size(40, 40));
        }
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                app.load(url != null ? url : Url.fromInput(words, app.SEARCH[app.store.cfg.getInt("engine", 0)]));
                app.stopEditing();
            }
        });
        row.setTag(url != null ? url : "?" + title);
        row.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) v.setBackgroundColor(app.press);
                else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) v.setBackgroundColor(0);
                return false;
            }
        });
        group.addView(row);
    }
}
