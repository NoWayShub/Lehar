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
final class ConsentScreen {
    final MainActivity app;
    ConsentScreen(MainActivity app) { this.app = app; }

    String policyText() {
        try {
            java.io.InputStream in = app.getAssets().open("privacy.txt");
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            in.close();
            return out.toString("UTF-8");
        } catch (Exception e) {
            return "The privacy policy is at https://github.com/NoWayShub/Lehar/blob/main/docs/PRIVACY.md";
        }
    }

    /** The full policy, readable offline. Also reachable from Settings. */
    void showPolicy() {
        if (app.policyView != null) return;
        final FrameLayout screen = new FrameLayout(app);
        screen.setBackgroundColor(app.bg);
        screen.setClickable(true);
        ScrollView sv = new ScrollView(app);
        TextView t = app.label(policyText(), 15, app.text);
        t.setLineSpacing(0, 1.15f);
        t.setPadding(app.dp(22), app.dp(28), app.dp(22), app.dp(110));
        sv.addView(t);
        screen.addView(sv, app.fill());
        TextView done = app.label("Done", 16, Color.WHITE);
        done.setGravity(Gravity.CENTER);
        done.setTypeface(Typeface.DEFAULT_BOLD);
        done.setBackground(app.round(app.accent, 26));
        app.click(done, new Action() { public void run() { hidePolicy(); } });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(app.dp(160), app.dp(52), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = app.dp(20);
        screen.addView(done, lp);
        app.policyView = screen;
        app.root.addView(screen, app.fill());
    }

    void hidePolicy() {
        if (app.policyView != null) app.root.removeView(app.policyView);
        app.policyView = null;
    }

    /** First run: a short summary, a link to the full policy and a tick box before anything loads. */
    void showConsent() {
        final FrameLayout screen = new FrameLayout(app);
        screen.setBackgroundColor(app.bg);
        screen.setClickable(true);
        LinearLayout col = app.column();
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(app.dp(26), app.dp(64), app.dp(26), app.dp(130));
        android.widget.ImageView logo = new android.widget.ImageView(app);
        logo.setImageResource(R.mipmap.ic_launcher);
        col.addView(logo, app.size(88, 88));
        TextView title = app.label("Welcome to Lehar", 26, app.text);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, app.dp(18), 0, app.dp(14));
        col.addView(title);
        TextView body = app.label("Your browsing stays on your phone. Lehar has no account, no ads and no analytics.\n\n"
                + "A few things do leave your phone:\n"
                + "\u2022 The sites you visit see your IP address, as in any browser.\n"
                + "\u2022 What you type in the address bar goes to your search engine for suggestions. You can turn this off.\n"
                + "\u2022 The Discover news on the start page loads from NDTV and Gadgets 360. You can turn this off.", 15, app.sub);
        body.setLineSpacing(0, 1.15f);
        col.addView(body);
        TextView link = app.label("Read the full Privacy Policy", 15, app.accent);
        link.setPadding(0, app.dp(18), 0, app.dp(10));
        app.click(link, new Action() { public void run() { showPolicy(); } });
        col.addView(link);
        final android.widget.CheckBox tick = new android.widget.CheckBox(app);
        tick.setText("I have read and agree to the Privacy Policy");
        tick.setTextColor(app.text);
        tick.setTextSize(15);
        tick.setButtonTintList(android.content.res.ColorStateList.valueOf(app.accent));
        col.addView(tick);
        ScrollView sv = new ScrollView(app);
        sv.addView(col);
        screen.addView(sv, app.fill());
        final TextView go = app.label("Continue", 17, Color.WHITE);
        go.setGravity(Gravity.CENTER);
        go.setTypeface(Typeface.DEFAULT_BOLD);
        go.setBackground(app.round(app.accent, 26));
        go.setAlpha(0.4f);
        tick.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                go.animate().alpha(on ? 1f : 0.4f).setDuration(160).start();
            }
        });
        app.click(go, new Action() { public void run() {
            if (!tick.isChecked()) { app.toast("Tick the box to continue"); return; }
            app.store.cfg.edit().putBoolean("policyOk", true).putInt("policyVersion", 1).commit();
            app.root.removeView(screen);
            app.consentView = null;
            app.boot();
        } });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, app.dp(54), Gravity.BOTTOM);
        lp.setMargins(app.dp(26), 0, app.dp(26), app.dp(24));
        screen.addView(go, lp);
        app.consentView = screen;
        app.root.addView(screen, app.fill());
    }
}
