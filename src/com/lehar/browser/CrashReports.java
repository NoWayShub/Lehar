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
final class CrashReports {
    final MainActivity app;
    CrashReports(MainActivity app) { this.app = app; }

    void recordCrashes() {
        final Thread.UncaughtExceptionHandler next = Thread.getDefaultUncaughtExceptionHandler();
        if (next != null && next.getClass().getName().startsWith("com.lehar")) return;
        final android.content.SharedPreferences p = app.store.p;
        String version = "?";
        try { version = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName; } catch (Exception e) { }
        final String header = "Lehar " + version + "\nAndroid " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT
                + "), " + Build.MANUFACTURER + " " + Build.MODEL + "\n";
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                String trace = android.util.Log.getStackTraceString(e);
                String report = header + "Thread: " + t.getName() + "\n\n"
                        + trace.substring(0, Math.min(trace.length(), 6000));
                p.edit().putString("crash", report).putString("lastCrash", report).commit();
                if (next != null) next.uncaughtException(t, e);
            }
        });
    }

    void showLastCrash() {
        final String trace = app.store.p.getString("crash", null);
        if (trace == null) return;
        app.store.p.edit().remove("crash").apply();
        crashSheet(trace, "Lehar closed unexpectedly last time. Sharing the report helps fix the problem. "
                + "It has your phone model, Android version and an error trace; read it before you send it.");
    }

    void crashSheet(final String trace, String title) {
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        app.add(n, a, "Share Report", new Action() { public void run() {
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Lehar crash report").putExtra(Intent.EXTRA_TEXT, trace);
            app.startActivity(Intent.createChooser(i, "Share report"));
        } });
        app.add(n, a, "Copy Report", new Action() { public void run() { app.copyText(trace); } });
        app.add(n, a, "Close", new Action() { public void run() { } });
        app.sheet(title, n, a);
    }
}
