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
import com.lehar.browser.MainActivity.Tab;

/** Moved out of MainActivity unchanged; reaches the activity through "app". */
final class PopupGuard {
    final MainActivity app;
    PopupGuard(MainActivity app) { this.app = app; }

    static java.lang.reflect.Method isRedirect;

    /** True for server redirects (API 24+). If unsure, say yes so nothing is wrongly stopped. */
    static boolean redirected(WebResourceRequest r) {
        try {
            if (isRedirect == null) isRedirect = WebResourceRequest.class.getMethod("isRedirect");
            return Boolean.TRUE.equals(isRedirect.invoke(r));
        } catch (Exception e) {
            return true;
        }
    }

    void openWindow(Tab t, Message msg) {
        Tab n = new Tab();
        n.priv = t.priv;
        n.opener = t;
        n.url = "about:blank";
        n.web = app.createWeb(n);
        app.tabs.add(app.tabs.indexOf(t) + 1, n);
        ((WebView.WebViewTransport) msg.obj).setWebView(n.web);
        msg.sendToTarget();
        app.select(n);
    }

    /** Hands the site an invisible page that loads nothing, so its script is not left waiting. */
    void blockWindow(Message msg) {
        final WebView sink = new WebView(app);
        sink.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String u) { return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
            }
        });
        ((WebView.WebViewTransport) msg.obj).setWebView(sink);
        msg.sendToTarget();
        app.root.postDelayed(new Runnable() { public void run() { sink.destroy(); } }, 3000);
    }

    /** "This site is trying to open another tab": Allow, Block, or always allow this site. */
    void askWindow(final Tab t, final String from, final Message msg) {
        if (app.askingWindow) { blockWindow(msg); return; }
        app.askingWindow = true;
        final boolean[] done = {false};
        final Runnable block = new Runnable() { public void run() {
            if (done[0]) return;
            done[0] = true;
            app.askingWindow = false;
            blockWindow(msg);
            app.toast("Blocked a pop-up from " + from);
        } };
        final Runnable allow = new Runnable() { public void run() {
            if (done[0]) return;
            done[0] = true;
            app.askingWindow = false;
            openWindow(t, msg);
        } };
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        app.add(n, a, "Allow", new Action() { public void run() { allow.run(); } });
        app.add(n, a, "Block", new Action() { public void run() { block.run(); } });
        app.add(n, a, "Always Allow from This Site", new Action() { public void run() {
            app.store.flag("popups", from, true);
            allow.run();
        } });
        app.sheet(from + " is trying to open another tab", n, a);
        app.sheetDismiss = block;
    }

    /** A page that sends itself to another site without a tap asks first. */
    void askJump(final Tab t, final WebView v, final String url) {
        if (app.askingJump) return;
        app.askingJump = true;
        final String from = Url.host(t.url), to = Url.host(url);
        final Runnable done = new Runnable() { public void run() { app.askingJump = false; } };
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        app.add(n, a, "Continue to " + to, new Action() { public void run() { done.run(); v.loadUrl(url); } });
        app.add(n, a, "Stay on " + from, new Action() { public void run() { done.run(); } });
        app.add(n, a, "Always Allow from This Site", new Action() { public void run() {
            done.run();
            app.store.flag("popups", from, true);
            v.loadUrl(url);
        } });
        app.sheet(from + " is trying to take you to " + to, n, a);
        app.sheetDismiss = done;
    }

    /** Lehar uses the system WebView, which cannot run browser extensions, so point to real options. */
    void adTips() {
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        app.add(n, a, "AdGuard DNS (every app)", new Action() { public void run() {
            app.copyText("dns.adguard-dns.com");
            try { app.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); } catch (Exception e) { }
        } });
        app.add(n, a, "Firefox with uBlock Origin", new Action() { public void run() {
            try {
                app.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=org.mozilla.firefox")));
            } catch (Exception e) { app.toast("Couldn't open the store"); }
        } });
        app.sheet("Lehar can't run browser extensions, so it asks before sites open new tabs. To block more ads:\n"
                + "AdGuard DNS works in every app. Tap it to copy the name, then paste it in Settings under Private DNS.\n"
                + "Firefox for Android can run extensions such as uBlock Origin.", n, a);
    }
}
