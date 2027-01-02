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

public class MainActivity extends Activity {
    static final String[] ENGINES = {"Google", "DuckDuckGo", "Bing", "Brave"};
    static final String[] SEARCH = {"https://www.google.com/search?q=", "https://duckduckgo.com/?q=",
            "https://www.bing.com/search?q=", "https://search.brave.com/search?q="};
    static final int EXPORT = 8, IMPORT = 9;

    final List<String[]> closed = new ArrayList<String[]>();
    FrameLayout library, prefs;
    Glass hints;
    ScrollView hintScroll;
    LinearLayout hintList;
    android.animation.ValueAnimator hintGrow;
    boolean hintsLeaving;
    final java.util.Set<String> hintsSeen = new java.util.HashSet<String>();
    final List<String[]> visited = new ArrayList<String[]>();
    final java.util.concurrent.ExecutorService asker = java.util.concurrent.Executors.newSingleThreadExecutor();
    Runnable asking;
    int question;
    View hero;
    Runnable sheetDismiss, afterGrant, afterDeny;
    android.speech.tts.TextToSpeech speaker;
    int libSection = 1;
    String libQuery = "";

    /** True in the separate private-browsing activity. */
    boolean privateMode() { return false; }
    static final int PICK_FILE = 7;

    static final class Tab {
        WebView web;
        String url, title = "";
        Bitmap thumb;
        boolean priv, desktop, loading, muted;
        int nav;
        volatile String host = "";
        final List<String> problems = new ArrayList<String>();
        long id = nextId++;
        String error, errorDetail, errorUrl;
        int progress;
        Tab opener;
    }

    interface Action { void run(); }

    static long nextId = System.currentTimeMillis();
    LinearLayout errorView;
    boolean pinned;

    final List<Tab> tabs = new ArrayList<Tab>();
    Tab cur;
    Store store;
    boolean dark, editing, collapsed, crashedLastTime;
    int bg, card, text, sub, accent, field, rule, press, fillc, headc, pic, screenBg;

    FrameLayout root, webHolder, dock;
    Glass.Backdrop content;
    Glass pill, backGlass, tabsGlass, cancelGlass, miniGlass, findGlass;
    View sheetView;
    View sheetPane;
    boolean frosted;
    /** Reduce Transparency: opaque bars and sheets. On by setting, or when the phone's High contrast text is on. */
    boolean solid;
    ScrollView start;
    LinearLayout row, findBar;
    LinearLayout bar;
    FrameLayout overview, shelf;
    Glass toastPane;
    TextView mini, findCount;
    EditText address, findInput;
    Icon reload, pageIcon;
    ProgressBar progress;
    int section;

    ValueCallback<Uri[]> fileCallback;
    View fullView;
    WebChromeClient.CustomViewCallback fullCallback;

    // ---------------------------------------------------------------- setup

    final ConsentScreen consentScreen = new ConsentScreen(this);

    void showPolicy() { consentScreen.showPolicy(); }
    void hidePolicy() { consentScreen.hidePolicy(); }
    void showConsent() { consentScreen.showConsent(); }

    final SettingsScreen settingsScreen = new SettingsScreen(this);

    void showSettings() { settingsScreen.showSettings(); }
    void hideSettings() { settingsScreen.hideSettings(); }
    void chooseTheme() { settingsScreen.chooseTheme(); }

    final DownloadsScreen downloadsScreen = new DownloadsScreen(this);

    void hideDownloads() { downloadsScreen.hideDownloads(); }
    void drawDownloads() { downloadsScreen.drawDownloads(); }
    TextView chip(String name, Action a) { return downloadsScreen.chip(name, a); }



    final LibraryScreen libraryScreen = new LibraryScreen(this);

    void showLibrary() { libraryScreen.showLibrary(); }
    void hideLibrary() { libraryScreen.hideLibrary(); }

    final CrashReports crashReports = new CrashReports(this);

    void recordCrashes() { crashReports.recordCrashes(); }
    void showLastCrash() { crashReports.showLastCrash(); }
    void crashSheet(final String trace, String title) { crashReports.crashSheet(trace, title); }

    final PopupGuard popupGuard = new PopupGuard(this);

    static boolean redirected(WebResourceRequest r) { return PopupGuard.redirected(r); }
    void openWindow(Tab t, Message msg) { popupGuard.openWindow(t, msg); }
    void askWindow(final Tab t, final String from, final Message msg) { popupGuard.askWindow(t, from, msg); }
    void askJump(final Tab t, final WebView v, final String url) { popupGuard.askJump(t, v, url); }
    void adTips() { popupGuard.adTips(); }

    final SuggestBox suggestBox = new SuggestBox(this);

    void hideHints() { suggestBox.hideHints(); }
    void suggest(String raw) { suggestBox.suggest(raw); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this, privateMode());
        if (privateMode()) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
            if (b == null) wipeWeb();
        } else if (b == null && store.cfg.getBoolean("clearOnStart", false)) {
            store.save(Store.HIST, new ArrayList<Store.Item>());
            CookieManager.getInstance().removeAllCookies(null);
            WebStorage.getInstance().deleteAllData();
        }
        crashedLastTime = store.p.getBoolean("busy", false);
        busy(true);
        recordCrashes();
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? 0xFF1E1E20 : 0xFFF2F2F7;
        card = dark ? 0xFF2C2C2E : 0xFFFFFFFF;
        screenBg = bg;
        rule = dark ? 0x1FFFFFFF : 0x1F000000;
        press = dark ? 0x26FFFFFF : 0x14000000;
        fillc = dark ? 0x2EFFFFFF : 0x12000000;
        headc = dark ? 0xFFBBBBC0 : 0xFF6C6C70;
        pic = dark ? 0xFF2C2C2E : 0xFFE5E5EA;
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(bg));
        field = dark ? 0xFF2C2C2E : 0xFFE5E5EA;
        text = dark ? Color.WHITE : 0xFF111111;
        sub = dark ? 0xFFAEAEB2 : 0xFF6C6C70;   // secondary label: 4.5:1 or better on its surface
        accent = dark ? 0xFF0A84FF : 0xFF007AFF;
        buildUi();
        launchFresh = b == null;
        if (consented()) boot(); else showConsent();
    }

    boolean booted, launchFresh;
    FrameLayout consentView, policyView;

    boolean consented() { return privateMode() || store.cfg.getBoolean("policyOk", false); }

    /** Opens the saved tabs. Held back on a first run until the privacy policy is accepted. */
    void boot() {
        booted = true;
        if (!privateMode()) restore();
        if (!(launchFresh && open(getIntent())) && cur == null) newTab(null, false);
        root.postDelayed(settled, 6000);
        showLastCrash();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (booted) open(i);
    }

    boolean open(Intent i) {
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return false;
        String url = null;
        if (Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null) {
            String s = i.getData().getScheme();
            if ("http".equalsIgnoreCase(s) || "https".equalsIgnoreCase(s)) url = i.getDataString();
        } else if (Intent.ACTION_SEND.equals(i.getAction())) {
            String shared = i.getStringExtra(Intent.EXTRA_TEXT);
            if (shared != null && shared.trim().length() > 0) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("https?://\\S+").matcher(shared);
                url = m.find() ? m.group() : Url.fromInput(shared, SEARCH[store.cfg.getInt("engine", 0)]);
            }
        }
        if (url == null) return false;
        hideOverview();
        hideDownloads();
        hideLibrary();
        hideSettings();
        newTab(url, false);
        i.setAction(Intent.ACTION_MAIN);
        return true;
    }

    /** Dark (pure black) by default; Light or the phone's own setting if the user chose so. */
    @Override protected void attachBaseContext(android.content.Context base) {
        Configuration c = new Configuration(base.getResources().getConfiguration());
        int theme = base.getSharedPreferences("lehar", MODE_PRIVATE).getInt("theme", 0);
        if (theme != 2)
            c.uiMode = (c.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | (theme == 1 ? Configuration.UI_MODE_NIGHT_NO : Configuration.UI_MODE_NIGHT_YES);
        super.attachBaseContext(base.createConfigurationContext(c));
    }

    void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(bg);
        content = new Glass.Backdrop(this);
        content.color = bg;
        content.on = glassAllowed();
        content.direct = store.cfg.getBoolean("live", true);
        frosted = store.cfg.getBoolean("frosted", false);
        boolean highContrast = android.provider.Settings.Secure.getInt(getContentResolver(), "high_text_contrast_enabled", 0) == 1;
        solid = store.cfg.getBoolean("solid", false) || highContrast;
        content.setFocusableInTouchMode(true);
        webHolder = new FrameLayout(this);
        start = new ScrollView(this);
        start.setBackgroundColor(bg);
        content.addView(webHolder, fill());
        content.addView(start, fill());
        errorView = column();
        errorView.setGravity(Gravity.CENTER);
        errorView.setPadding(dp(32), dp(32), dp(32), dp(96));
        errorView.setBackgroundColor(bg);
        errorView.setClickable(true);
        errorView.setVisibility(View.GONE);
        content.addView(errorView, fill());
        start.getViewTreeObserver().addOnScrollChangedListener(new android.view.ViewTreeObserver.OnScrollChangedListener() {
            public void onScrollChanged() { if (pill != null) content.scrolled(); }
        });
        root.addView(content, fill());

        // The toolbar floats over the page so the glass has something to bend.
        bar = column();
        bar.setClipChildren(false);
        buildFindBar();
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, dp(52));
        fp.setMargins(dp(12), 0, dp(12), 0);
        bar.addView(findGlass, fp);

        dock = new FrameLayout(this);
        dock.setClipChildren(false);
        row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(26), dp(8), dp(26), dp(10));
        row.setClipChildren(false);
        row.setClipToPadding(false);
        LayoutTransition morph = new LayoutTransition();
        morph.enableTransitionType(LayoutTransition.CHANGING);
        morph.setDuration(220);
        row.setLayoutTransition(morph);

        backGlass = circle(content, Icon.BACK, "Back", new Action() { public void run() { goBack(); } });
        backGlass.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { tabHistory(); return true; }
        });
        row.addView(backGlass, size(44, 44));

        pill = barGlass(new Glass(this, content, 26, dark));
        LinearLayout inner = new LinearLayout(this);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        pageIcon = new Icon(this, Icon.PAGE, text);
        pageIcon.setContentDescription("Page menu");
        click(pageIcon, new Action() { public void run() {
            if (cur.url == null) { address.requestFocus(); keyboard(address, true); }
            else showMenu();
        } });
        inner.addView(pageIcon, size(42, 44));
        address = new EditText(this);
        address.setBackground(null);
        address.setSingleLine(true);
        address.setGravity(Gravity.CENTER);
        address.setTextSize(15);
        address.setTextColor(text);
        address.setHintTextColor(sub);
        address.setHint("Search or enter website");
        address.setSelectAllOnFocus(true);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        address.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int id, KeyEvent e) {
                if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true;
                String s = address.getText().toString().trim();
                if (s.length() > 0) load(Url.fromInput(s, SEARCH[store.cfg.getInt("engine", 0)]));
                stopEditing();
                return true;
            }
        });
        address.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) { setEditing(has); }
        });
        // Tap: edit. Double tap: shrink to a movable pill. Swipe sideways: switch tabs.
        final android.view.GestureDetector taps = new android.view.GestureDetector(this,
                new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                address.requestFocus();
                keyboard(address, true);
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                pinToolbar();
                return true;
            }
        });
        address.setOnTouchListener(new View.OnTouchListener() {
            float x0;
            public boolean onTouch(View v, MotionEvent e) {
                if (editing) return false;
                if (e.getAction() == MotionEvent.ACTION_DOWN) x0 = e.getRawX();
                if (e.getAction() == MotionEvent.ACTION_UP && Math.abs(e.getRawX() - x0) > dp(60)) {
                    swipeTab(e.getRawX() < x0 ? 1 : -1);
                    return true;
                }
                taps.onTouchEvent(e);
                return true;
            }
        });
        address.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (editing) suggest(s.toString());
            }
            public void afterTextChanged(android.text.Editable e) { }
        });
        inner.addView(address, new LinearLayout.LayoutParams(0, -1, 1));

        reload = new Icon(this, Icon.RELOAD, text);
        reload.setContentDescription("Reload");
        click(reload, new Action() { public void run() {
            if (editing) address.setText("");
            else if (cur.url == null) voiceSearch();
            else if (cur.web != null && cur.url != null) {
                if (cur.loading) cur.web.stopLoading();
                else {
                    cur.error = null;
                    cur.web.reload();
                    refresh();
                }
            }
        } });
        inner.addView(reload, size(42, 44));
        pill.addView(inner, fill());
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0));
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(-1, dp(3), Gravity.BOTTOM);
        gp.setMargins(dp(22), 0, dp(22), 0);
        pill.addView(progress, gp);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(0, dp(44), 1);
        pp.setMargins(dp(8), 0, dp(8), 0);
        row.addView(pill, pp);

        tabsGlass = circle(content, Icon.TABS, "Tabs", new Action() { public void run() { showOverview(); } });
        row.addView(tabsGlass, size(44, 44));
        cancelGlass = circle(content, Icon.STOP, "Cancel", new Action() { public void run() { stopEditing(); } });
        cancelGlass.setVisibility(View.GONE);
        row.addView(cancelGlass, size(44, 44));
        dock.addView(row, new FrameLayout.LayoutParams(-1, -2));

        miniGlass = barGlass(new Glass(this, content, 17, dark));
        mini = label("", 12, text);
        mini.setGravity(Gravity.CENTER);
        mini.setPadding(dp(18), 0, dp(18), 0);
        mini.setMinWidth(dp(110));
        miniGlass.addView(mini, new FrameLayout.LayoutParams(-2, -1));
        miniGlass.setVisibility(View.GONE);
        miniGlass.setContentDescription("Show toolbar");
        miniGlass.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { unpinToolbar(); }
        });
        miniGlass.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY, startX, startY;
            boolean dragged;
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.animate().cancel();
                        v.setAlpha(1);
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = v.getTranslationX();
                        startY = v.getTranslationY();
                        dragged = false;
                        v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120).start();
                        break;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                        int slop = android.view.ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
                        if (!dragged && Math.hypot(dx, dy) > slop) {
                            dragged = true;
                            pinned = true;  // a moved pill stays where it was put
                        }
                        if (dragged) {
                            v.setTranslationX(clamp(startX + dx, -v.getLeft(), root.getWidth() - v.getRight()));
                            v.setTranslationY(clamp(startY + dy, -v.getTop(), root.getHeight() - v.getBottom()));
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                        v.animate().scaleX(1).scaleY(1).setInterpolator(Spring.BOUNCY).setDuration(350).start();
                        if (!dragged) v.performClick();
                        break;
                    case MotionEvent.ACTION_CANCEL:
                        v.animate().scaleX(1).scaleY(1).setDuration(150).start();
                        break;
                }
                return true;
            }
        });
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(-2, dp(34), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        mp.bottomMargin = dp(6);
        bar.addView(dock);
        root.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        root.addView(miniGlass, mp);
        watchKeyboard();
        hints = new Glass(this, content, 30, dark);
        hints.color(sheetColor());
        hints.setClickable(true);
        hints.setVisibility(View.GONE);
        hintList = column();
        hintList.setPadding(dp(10), dp(10), dp(10), dp(10));
        hintScroll = new ScrollView(this);
        hintScroll.addView(hintList);
        hints.addView(hintScroll, new FrameLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        hl.setMargins(dp(12), dp(10), dp(12), dp(70));
        root.addView(hints, hl);
        for (Glass g : new Glass[]{backGlass, tabsGlass, cancelGlass}) ((Icon) g.getChildAt(0)).halo();
        pageIcon.halo();
        reload.halo();
        address.setShadowLayer(dp(3), 0, 0, dark ? 0xB0000000 : 0x90FFFFFF);
        mini.setShadowLayer(dp(3), 0, 0, dark ? 0xB0000000 : 0x90FFFFFF);
        applyTint();

        overview = screen();
        shelf = screen();
        library = screen();
        prefs = screen();
        setContentView(root);
        // Android 15+ draws apps edge to edge. Keep the page between the bars, as before.
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets in) {
                int l, t, r, b;
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets i = in.getInsets(android.view.WindowInsets.Type.systemBars()
                            | android.view.WindowInsets.Type.displayCutout() | android.view.WindowInsets.Type.ime());
                    l = i.left; t = i.top; r = i.right; b = i.bottom;
                } else {
                    l = in.getSystemWindowInsetLeft(); t = in.getSystemWindowInsetTop();
                    r = in.getSystemWindowInsetRight(); b = in.getSystemWindowInsetBottom();
                }
                v.setPadding(l, t, r, b);
                // The page runs on under the navigation bar area, like Safari's page runs under its toolbar.
                int under = Math.max(0, in.getStableInsetBottom());
                boolean keyboard = Build.VERSION.SDK_INT >= 30
                        ? in.isVisible(android.view.WindowInsets.Type.ime()) : b > under;
                FrameLayout.LayoutParams cp = (FrameLayout.LayoutParams) content.getLayoutParams();
                int want = keyboard ? 0 : -Math.min(b, under);
                if (cp.bottomMargin != want) { cp.bottomMargin = want; content.setLayoutParams(cp); }
                return Build.VERSION.SDK_INT >= 30 ? android.view.WindowInsets.CONSUMED : in.consumeSystemWindowInsets();
            }
        });
        root.setClipToPadding(false);
        root.setClipChildren(false);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        root.requestApplyInsets();
        systemBars();
        highRefreshRate();
    }

    /**
     * If the app died while on screen with live glass, fall back to safe (snapshot) glass.
     * If it died in safe mode while loading, turn the glass off.
     */
    boolean glassAllowed() {
        if (privateMode()) return store.cfg.getBoolean("glass", true);
        boolean live = store.p.getBoolean("live", true);
        if (live && (crashedLastTime || store.p.getBoolean("front", false)))
            store.p.edit().putBoolean("live", false).commit();
        else if (!live && crashedLastTime)
            store.p.edit().putBoolean("glass", false).commit();
        return store.p.getBoolean("glass", true);
    }

    void busy(boolean on) {
        store.p.edit().putBoolean("busy", on).apply();
    }

    final Runnable settled = new Runnable() { public void run() { busy(false); } };

    /** Fill of the toolbar glass: a grey veil, so the bars read as frosted panes like Safari's. */
    int barColor() {
        if (solid) return dark ? 0xFF48484A : 0xFFE5E5EA;
        int a = frosted ? 0x90 : 0x70;
        return dark ? (a << 24) | 0x6E6E73 : (a << 24) | 0xE5E5EA;
    }

    /** Fill of sheets, menus and other panes that hold text: a little stronger than the bars. */
    int sheetColor() {
        if (solid) return dark ? 0xFF2C2C2E : 0xFFF2F2F7;
        return dark ? 0xCC3A3A3C : 0xCCF2F2F7;
    }

    Glass barGlass(Glass g) {
        g.frost();
        g.color(barColor());
        return g;
    }

    void applyTint() {
        for (Glass g : new Glass[]{pill, backGlass, tabsGlass, cancelGlass, miniGlass, findGlass}) g.color(barColor());
        refresh();
    }

    void redrawGlass() {
        content.request();
    }

    /** Pages keep painting after they report "finished", so look again a little later. */
    void redrawLater() {
        content.postDelayed(new Runnable() { public void run() { redrawGlass(); } }, 400);
        content.postDelayed(new Runnable() { public void run() { redrawGlass(); } }, 1500);
    }

    /** Ask for the fastest mode (90/120 Hz) the screen has at its current resolution. */
    void highRefreshRate() {
        android.view.Display display = getWindowManager().getDefaultDisplay();
        android.view.Display.Mode now = display.getMode(), best = now;
        for (android.view.Display.Mode m : display.getSupportedModes())
            if (m.getPhysicalWidth() == now.getPhysicalWidth() && m.getPhysicalHeight() == now.getPhysicalHeight()
                    && m.getRefreshRate() > best.getRefreshRate()) best = m;
        android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.preferredDisplayModeId = best.getModeId();
        getWindow().setAttributes(lp);
    }

    void systemBars() {
        // 0x10 = SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR (API 27, not in the build SDK)
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
        int layout = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        getWindow().getDecorView().setSystemUiVisibility(layout
                | (dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10));
    }

    void buildFindBar() {
        findBar = new LinearLayout(this);
        findBar.setGravity(Gravity.CENTER_VERTICAL);
        findBar.setPadding(dp(16), 0, dp(8), 0);
        findGlass = barGlass(new Glass(this, content, 26, dark));
        findGlass.setVisibility(View.GONE);
        findInput = new EditText(this);
        findInput.setHint("Find on page");
        findInput.setSingleLine(true);
        findInput.setTextColor(text);
        findInput.setHintTextColor(sub);
        findInput.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (cur != null && cur.web != null) cur.web.findAllAsync(s.toString());
            }
            public void afterTextChanged(android.text.Editable e) { }
        });
        findBar.addView(findInput, new LinearLayout.LayoutParams(0, -2, 1));
        findCount = label("", 13, sub);
        findBar.addView(findCount);
        int[] icons = {Icon.UP, Icon.DOWN, Icon.STOP};
        for (int i = 0; i < 3; i++) {
            final int n = i;
            Icon ic = new Icon(this, icons[i], text);
            click(ic, new Action() { public void run() {
                if (n == 2) closeFind();
                else if (cur.web != null) cur.web.findNext(n == 1);
            } });
            findBar.addView(ic, size(42, 42));
        }
        findGlass.addView(findBar, fill());
    }

    void closeFind() {
        if (findGlass.getVisibility() != View.VISIBLE) return;
        findGlass.setVisibility(View.GONE);
        findInput.setText("");
        findCount.setText("");
        if (cur != null && cur.web != null) cur.web.clearMatches();
        keyboard(findInput, false);
    }

    // ---------------------------------------------------------------- web

    WebView createWeb(final Tab t) {
        final WebView w = new WebView(this) {
            @Override protected void onScrollChanged(int x, int y, int ox, int oy) {
                super.onScrollChanged(x, y, ox, oy);
                if (this != (cur == null ? null : cur.web)) return;
                content.scrolled();
                if (editing || keyboardUp) return;
                checkBottom(t);
                // Only shrink on long pages, so resizing cannot bounce the bar back and forth.
                boolean longPage = getContentHeight() * getResources().getDisplayMetrics().density > getHeight() + dp(200);
                if (y - oy > dp(6) && y > dp(80) && longPage) collapse(true);
                else if (oy - y > dp(6) || y <= 0) collapse(false);
            }
        };
        w.setBackgroundColor(dark ? Color.BLACK : Color.WHITE);
        darken(w);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        // Look like a normal mobile browser, not an embedded view.
        s.setUserAgentString(s.getUserAgentString().replace("; wv", "").replace("Version/4.0 ", ""));
        if (t.priv) {
            s.setCacheMode(WebSettings.LOAD_NO_CACHE);
            s.setSaveFormData(false);
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, !t.priv && store.cfg.getBoolean("thirdParty", true));
        s.setTextZoom(store.cfg.getInt("zoom", 100));
        t.desktop = false;
        s.setMediaPlaybackRequiresUserGesture(!store.cfg.getBoolean("autoplay", false));
        s.setGeolocationEnabled(true);

        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return external(v, url);
            }
            /** Page-started navigations with no tap behind them (ad redirects) ask first. */
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String url = r.getUrl().toString();
                if (r.isForMainFrame() && !r.hasGesture() && !redirected(r) && url.startsWith("http")
                        && store.cfg.getBoolean("askPopups", true)
                        && t.url != null && t.url.startsWith("http")
                        && !Url.site(Url.host(t.url)).equals(Url.site(Url.host(url)))
                        && !store.flagged("popups", Url.host(t.url))) {
                    askJump(t, v, url);
                    return true;
                }
                return external(v, url);
            }
            @Override public void onPageStarted(WebView v, String url, Bitmap icon) {
                t.loading = true;
                t.progress = 5;
                root.removeCallbacks(settled);
                busy(true);
                t.url = url;
                if (!url.equals(t.errorUrl)) t.error = null;
                applySite(t, v, url);
                String host = Uri.parse(url).getHost();
                t.host = host == null ? "" : host;
                t.problems.clear();
                // Local files can only be read while showing a page saved by the user.
                v.getSettings().setAllowFileAccess(url.startsWith("file:"));
                if (t == cur) { collapse(false); refresh(); }
            }
            @Override public void onPageCommitVisible(WebView v, String url) {
                // pages without a colour of their own expect white, unless they are being darkened
                v.setBackgroundColor(darkWeb() ? Color.BLACK : Color.WHITE);
                darken(v);
            }
            @Override public void onPageFinished(WebView v, String url) {
                v.setBackgroundColor(darkWeb() ? Color.BLACK : Color.WHITE);
                darken(v);
                t.loading = false;
                root.removeCallbacks(settled);
                root.postDelayed(settled, 4000);
                redrawLater();
                if (t.muted) applyMute(t);
                v.postDelayed(new Runnable() { public void run() {
                    if (t == cur && overview.getVisibility() != View.VISIBLE) capture(t);
                } }, 1200);
                if (!t.priv && t.error == null && url.startsWith("http")) store.add(Store.HIST, v.getTitle(), url);
                if (t == cur) refresh();
                checkBottom(t);
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, android.webkit.WebResourceError e) {
                if (!r.isForMainFrame()) return;
                t.errorUrl = r.getUrl().toString();
                int code = e.getErrorCode();
                if (!online()) fail(t, "You're Offline", "Check your Wi-Fi or mobile data, then try again.");
                else if (code == ERROR_HOST_LOOKUP)
                    fail(t, "Site Not Found", "Lehar couldn't find " + Url.host(r.getUrl().toString()) + ". Check the address.");
                else if (code == ERROR_TIMEOUT) fail(t, "Request Timed Out", "The site took too long to respond.");
                else if (code == ERROR_CONNECT) fail(t, "Can't Connect", "The site refused or dropped the connection.");
                else fail(t, "Can't Open Page", String.valueOf(e.getDescription()));
            }
            @Override public void onReceivedSslError(WebView v, android.webkit.SslErrorHandler h, android.net.http.SslError e) {
                h.cancel();
                t.errorUrl = e.getUrl();
                if (Url.host(e.getUrl()).equals(Url.host(t.url)))
                    fail(t, "Connection Not Private", "This site's security certificate is not valid, so it was not opened.");
            }
            // Overrides an API 26 method that the older build SDK does not declare.
            public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail detail) {
                ViewGroup parent = (ViewGroup) v.getParent();
                if (parent != null) parent.removeView(v);
                v.destroy();
                if (t.web == v) {
                    t.web = null;
                    t.errorUrl = null;
                    fail(t, "Page Crashed", "This page stopped working. The rest of the browser is fine.");
                }
                return true;
            }
            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean isReload) {
                if (url != null && url.startsWith("http")) { t.url = url; if (t == cur) refresh(); checkBottom(t); }
            }
        });

        w.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                t.progress = p;
                if (p >= 100) t.loading = false;
                if (t == cur) refresh();
            }
            @Override public boolean onConsoleMessage(android.webkit.ConsoleMessage m) {
                if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR && t.problems.size() < 8) {
                    String line = m.message();
                    t.problems.add(line.length() > 200 ? line.substring(0, 200) : line);
                }
                return false;
            }
            @Override public void onReceivedIcon(WebView v, Bitmap icon) {
                if (!t.priv && icon != null) saveIcon(v.getUrl(), icon);
            }
            @Override public void onReceivedTouchIconUrl(WebView v, String url, boolean precomposed) {
                if (!t.priv) fetchIcon(v.getUrl(), url);
            }
            @Override public void onReceivedTitle(WebView v, String title) { t.title = title; }
            @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean gesture, Message msg) {
                // a tap opened it: just open it. Otherwise ask before leaving the page
                String from = Url.host(t.url == null ? "" : t.url);
                if (gesture || !store.cfg.getBoolean("askPopups", true) || store.flagged("popups", from)) openWindow(t, msg);
                else askWindow(t, from, msg);
                return true;
            }
            @Override public void onCloseWindow(WebView v) { close(t); }
            @Override public void onPermissionRequest(final android.webkit.PermissionRequest r) {
                String drm = "android.webkit.resource.PROTECTED_MEDIA_ID";
                List<String> wanted = java.util.Arrays.asList(r.getResources());
                String host = r.getOrigin().getHost();
                // Spotify's web player needs protected (DRM) media to play songs.
                if (wanted.contains(drm)) {
                    if ("open.spotify.com".equals(host)) r.grant(new String[]{drm});
                    else r.deny();
                    return;
                }
                final List<String> give = new ArrayList<String>();
                List<String> system = new ArrayList<String>();
                String what = "";
                if (wanted.contains("android.webkit.resource.VIDEO_CAPTURE")) {
                    give.add("android.webkit.resource.VIDEO_CAPTURE");
                    system.add(Manifest.permission.CAMERA);
                    what = "your camera";
                }
                if (wanted.contains("android.webkit.resource.AUDIO_CAPTURE")) {
                    give.add("android.webkit.resource.AUDIO_CAPTURE");
                    system.add(Manifest.permission.RECORD_AUDIO);
                    what = what.length() > 0 ? what + " and microphone" : "your microphone";
                }
                if (give.isEmpty()) { r.deny(); return; }
                askSite(t, host, what, system.toArray(new String[0]),
                        new Runnable() { public void run() { r.grant(give.toArray(new String[0])); } },
                        new Runnable() { public void run() { r.deny(); } });
            }
            @Override public void onGeolocationPermissionsShowPrompt(final String origin,
                    final GeolocationPermissions.Callback c) {
                askSite(t, Url.host(origin), "your location",
                        new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                        new Runnable() { public void run() { c.invoke(origin, true, false); } },
                        new Runnable() { public void run() { c.invoke(origin, false, false); } });
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try {
                    startActivityForResult(pickerIntent(params), PICK_FILE);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
            @Override public void onShowCustomView(View v, CustomViewCallback cb) {
                if (fullView != null) { cb.onCustomViewHidden(); return; }
                fullView = v;
                fullCallback = cb;
                v.setBackgroundColor(Color.BLACK);
                root.addView(v, fill());
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
            @Override public void onHideCustomView() { exitFullscreen(); }
        });

        w.setDownloadListener(new DownloadListener() {
            public void onDownloadStart(String url, String ua, String disposition, String mime, long len) {
                download(url, ua, disposition, mime);
            }
        });
        w.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                WebView.HitTestResult h = w.getHitTestResult();
                final String link = h.getExtra();
                if (link == null || !link.startsWith("http")
                        || (h.getType() != WebView.HitTestResult.SRC_ANCHOR_TYPE
                        && h.getType() != WebView.HitTestResult.IMAGE_TYPE)) return false;
                List<String> names = new ArrayList<String>();
                List<Action> acts = new ArrayList<Action>();
                add(names, acts, "Open in New Tab", new Action() { public void run() { newTab(link, t.priv); } });
                add(names, acts, "Open in Background", new Action() { public void run() {
                    Tab n = new Tab();
                    n.priv = t.priv;
                    n.url = link;
                    tabs.add(tabs.indexOf(cur) + 1, n);
                    toast("Added as a background tab");
                } });
                if (!privateMode()) add(names, acts, "Open in Private", new Action() { public void run() { openPrivate(link); } });
                add(names, acts, "Copy Link", new Action() { public void run() { copyText(link); } });
                add(names, acts, "Share Link", new Action() { public void run() { share(link); } });
                if (!privateMode()) add(names, acts, "Download", new Action() { public void run() {
                    download(link, w.getSettings().getUserAgentString(), null, null);
                } });
                sheet(Url.host(link), names, acts);
                return true;
            }
        });
        w.setFindListener(new WebView.FindListener() {
            public void onFindResultReceived(int i, int n, boolean done) {
                findCount.setText(n == 0 ? "0" : (i + 1) + "/" + n);
            }
        });
        return w;
    }

    boolean online() {
        android.net.ConnectivityManager m = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        android.net.NetworkInfo n = m.getActiveNetworkInfo();
        return n != null && n.isConnected();
    }

    void fail(Tab t, String title, String detail) {
        t.error = title;
        t.errorDetail = detail;
        t.loading = false;
        if (t == cur) refresh();
    }

    void drawError() {
        errorView.removeAllViews();
        TextView mark = label("!", 40, text);
        mark.setGravity(Gravity.CENTER);
        mark.setTypeface(Typeface.DEFAULT_BOLD);
        mark.setBackground(round(accent, 42));
        errorView.addView(mark, size(84, 84));
        TextView title = label(cur.error, 24, text);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(22), 0, dp(10));
        errorView.addView(title);
        TextView detail = label(cur.errorDetail, 15, sub);
        detail.setGravity(Gravity.CENTER);
        errorView.addView(detail);
        TextView retry = label("Try Again", 16, Color.WHITE);
        retry.setTypeface(Typeface.DEFAULT_BOLD);
        retry.setGravity(Gravity.CENTER);
        retry.setBackground(round(accent, 25));
        click(retry, new Action() { public void run() {
            cur.error = null;
            if (cur.web == null) load(cur.url);
            else cur.web.reload();
            refresh();
        } });
        LinearLayout.LayoutParams lp = size(180, 50);
        lp.topMargin = dp(28);
        errorView.addView(retry, lp);
    }

    final java.util.Map<Tab, Runnable> looking = new java.util.HashMap<Tab, Runnable>();

    /**
     * Pages always fill the screen. When a site has its own bar along the bottom,
     * measure it so that the toolbar can sit above it.
     */
    void checkBottom(final Tab t) {
        final WebView w = t.web;
        if (w == null) return;
        Runnable old = looking.get(t);
        if (old != null) root.removeCallbacks(old);
        Runnable check = new Runnable() {
            public void run() {
                if (t.web != w) return;
                w.evaluateJavascript("(function(){var e=document.elementFromPoint(innerWidth/2,innerHeight-4);"
                        + "while(e&&e!==document.body&&e!==document.documentElement){"
                        + "var p=getComputedStyle(e).position;if(p==='fixed'||p==='sticky'){var b=e.getBoundingClientRect(),"
                        + "h=innerHeight-b.top;if(b.width>innerWidth*0.8&&h>=36&&h<=104)return h/innerWidth}"
                        + "e=e.parentElement}return 0})()", new ValueCallback<String>() {
                    public void onReceiveValue(String v) {
                        if (t.web != w) return;
                        float ratio;
                        try { ratio = Float.parseFloat(v); } catch (RuntimeException e) { return; }
                        t.nav = Math.round(ratio * w.getWidth());
                        if (t == cur) lift();
                    }
                });
            }
        };
        looking.put(t, check);
        root.postDelayed(check, 600);
        w.postDelayed(check, 2500);
    }

    int lifted;

    /** Moves the toolbar (and the small pill) above the site's own bottom bar. */
    void lift() {
        int to = cur == null || cur.url == null || cur.error != null || editing || keyboardUp ? 0 : cur.nav;
        FrameLayout.LayoutParams pill = (FrameLayout.LayoutParams) miniGlass.getLayoutParams();
        // A pill the user has placed somewhere stays there.
        int pillShift = pinned ? 0 : dp(6) + to - pill.bottomMargin;
        if (pillShift != 0) {
            pill.bottomMargin = dp(6) + to;
            miniGlass.requestLayout();
            miniGlass.setTranslationY(pillShift);
            miniGlass.animate().translationY(0).setInterpolator(Spring.SOFT).setDuration(260).start();
        }
        if (to == lifted) return;
        float shift = to - lifted;
        lifted = to;
        ((FrameLayout.LayoutParams) bar.getLayoutParams()).bottomMargin = to;
        bar.requestLayout();
        bar.setTranslationY(shift);
        bar.animate().translationY(0).setInterpolator(Spring.SOFT).setDuration(260).start();
    }

    boolean keyboardUp;
    int tallest, tallestAt;

    /** While the user types into a page, the toolbar steps aside so the page keeps the room. */
    void watchKeyboard() {
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int top, int r, int b, int ol, int ot, int or, int ob) {
                int w = r - l, h = b - top;
                if (w != tallestAt) { tallestAt = w; tallest = h; }
                tallest = Math.max(tallest, h);
                // only a keyboard opened by the page itself; split screen also makes the window short
                final boolean up = tallest - h > dp(140) && !splitScreen()
                        && cur != null && cur.web != null && cur.web.hasFocus();
                root.post(new Runnable() { public void run() { pageKeyboard(up); } });
            }
        });
    }

    boolean splitScreen() {
        try {   // API 24, not in the build SDK
            return (Boolean) android.app.Activity.class.getMethod("isInMultiWindowMode").invoke(this);
        } catch (Exception e) {
            return false;
        }
    }

    void pageKeyboard(boolean up) {
        boolean finding = findGlass.getVisibility() == View.VISIBLE;
        boolean away = up && !editing && !finding;
        keyboardUp = up;
        int want = away ? View.GONE : View.VISIBLE;
        if (bar.getVisibility() != want) {
            bar.setVisibility(want);
            miniGlass.setVisibility(!away && collapsed ? View.VISIBLE : View.INVISIBLE);
            if (!away) miniGlass.setAlpha(1);
        }
        lift();
    }

    /** Returns true when the link must not load inside the web view. */
    boolean external(WebView v, String url) {
        if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("about:")
                || url.startsWith("data:") || url.startsWith("blob:")) return false;
        try {
            Intent i;
            if (url.startsWith("intent:")) i = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
            else if (url.startsWith("tel:") || url.startsWith("mailto:") || url.startsWith("sms:")
                    || url.startsWith("geo:") || url.startsWith("market:") || url.startsWith("upi:")
                    || url.startsWith("whatsapp:")) i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            else {
                toast("Lehar can't open this kind of link");
                return true;
            }
            i.addCategory(Intent.CATEGORY_BROWSABLE);
            i.setComponent(null);
            i.setSelector(null);
            final Intent app = i;
            final WebView page = v;
            final String web = i.getStringExtra("browser_fallback_url");
            // No app for it, but the site offered a web address: just open that.
            if (web != null && web.startsWith("http") && getPackageManager().resolveActivity(i, 0) == null) {
                v.loadUrl(web);
                return true;
            }
            List<String> n = new ArrayList<String>();
            List<Action> a = new ArrayList<Action>();
            add(n, a, "Open App", new Action() { public void run() {
                try {
                    startActivity(app);
                } catch (ActivityNotFoundException e) {
                    String fallback = app.getStringExtra("browser_fallback_url");
                    if (fallback != null && fallback.startsWith("http")) page.loadUrl(fallback);
                    else toast("No app can open this link");
                }
            } });
            add(n, a, "Cancel", new Action() { public void run() {
                if (web != null && web.startsWith("http")) page.loadUrl(web);
            } });
            sheet(Url.host(v.getUrl()) + " wants to open another app", n, a);
        } catch (Exception e) {
            toast("Couldn't open the link");
        }
        return true;
    }

    Intent pickerIntent(WebChromeClient.FileChooserParams params) {
        List<String> types = new ArrayList<String>();
        boolean any = false;
        for (String entry : params.getAcceptTypes())
            for (String part : entry.split(",")) {
                String type = part.trim().toLowerCase(java.util.Locale.ROOT);
                if (type.length() == 0) continue;
                if (type.startsWith("."))
                    type = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(type.substring(1));
                if (type == null || type.indexOf('/') < 0) any = true;
                else if (!types.contains(type)) types.add(type);
            }
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(!any && types.size() == 1 ? types.get(0) : "*/*");
        if (!any && types.size() > 1) i.putExtra(Intent.EXTRA_MIME_TYPES, types.toArray(new String[0]));
        if (params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE)
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        return Intent.createChooser(i, "Choose file");
    }

    boolean darkWeb() { return store.cfg.getBoolean("darkweb", false); }

    /**
     * Darkens sites that have no dark style of their own. Android 13+ does it in the web engine;
     * older versions invert light pages with a style sheet, leaving pictures and video alone.
     */
    void darken(WebView w) {
        boolean on = darkWeb();
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            try {
                WebSettings.class.getMethod("setAlgorithmicDarkeningAllowed", boolean.class).invoke(w.getSettings(), on);
            } catch (Exception ignored) { }
            return;
        }
        w.evaluateJavascript("(function(on){var id='lehar-dark',old=document.getElementById(id);"
                + "if(!on){if(old)old.remove();return}if(old||!document.documentElement)return;"
                + "var els=[document.body,document.documentElement],c=null;for(var i=0;i<els.length&&!c;i++){if(!els[i])continue;"
                + "var m=getComputedStyle(els[i]).backgroundColor.match(/[0-9.]+/g);if(m&&(m.length<4||+m[3]>0.5))c=m}"
                + "if(c&&0.3*c[0]+0.59*c[1]+0.11*c[2]<110)return;"
                + "var s=document.createElement('style');s.id=id;s.textContent="
                + "'html{filter:invert(0.93) hue-rotate(180deg)!important;background:#fff}"
                + "img,video,picture,canvas,iframe{filter:invert(1) hue-rotate(180deg)!important}picture img{filter:none!important}';"
                + "document.documentElement.appendChild(s)})(" + on + ")", null);
    }

    void setDarkWeb(boolean on) {
        store.cfg.edit().putBoolean("darkweb", on).apply();
        for (Tab t : tabs) if (t.web != null) {
            darken(t.web);
            if (t.url != null) t.web.setBackgroundColor(on ? Color.BLACK : Color.WHITE);
        }
    }


    boolean askingWindow, askingJump;

    void download(final String url, final String ua, String disposition, final String mime) {
        if (privateMode()) { toast("Downloads are off in private browsing"); return; }
        if (!url.startsWith("http")) { toast("This type of download isn't supported yet"); return; }
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
            toast("Allow access, then download again");
            return;
        }
        final String name = URLUtil.guessFileName(url, disposition, mime);
        boolean again = false;
        for (Downloads.Item d : Downloads.get(this).snapshot()) if (d.name.equals(name)) again = true;
        final String page = cur == null ? null : cur.url;
        Action go = new Action() { public void run() {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
            Downloads.get(MainActivity.this).add(url, name, mime, ua, page);
            toast("Downloading " + name);
        } };
        if (!again && !store.cfg.getBoolean("askDownload", true)) { go.run(); return; }
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        add(n, a, again ? "Download Again (keeps both)" : "Download", go);
        add(n, a, "Cancel", new Action() { public void run() { } });
        String kind = name.toLowerCase().endsWith(".apk") ? "\nAndroid app (APK). Install only if you trust the source."
                : name.toLowerCase().endsWith(".zip") ? "\nZIP archive" : "";
        sheet((again ? "You already downloaded this file.\n" : "") + name + "\nFrom " + Url.host(url) + kind, n, a);
    }

    static final int VOICE = 4711;

    /** Speech to text through the phone's own recogniser; the words come back as a search. */
    void voiceSearch() {
        Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        try {
            startActivityForResult(i, VOICE);
        } catch (ActivityNotFoundException e) {
            toast("Voice search is not available on this phone");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == VOICE) {
            if (res == RESULT_OK && data != null) {
                ArrayList<String> said = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
                if (said != null && !said.isEmpty()) load(Url.fromInput(said.get(0), SEARCH[store.cfg.getInt("engine", 0)]));
            }
            return;
        }
        if ((req == EXPORT || req == IMPORT) && res == RESULT_OK && data != null && data.getData() != null) {
            bookmarkFile(req, data.getData());
            return;
        }
        if (req == PICK_FILE && fileCallback != null) {
            Uri[] picked = null;
            if (res == RESULT_OK && data != null) {
                android.content.ClipData many = data.getClipData();
                if (many != null) {
                    picked = new Uri[many.getItemCount()];
                    for (int i = 0; i < picked.length; i++) picked[i] = many.getItemAt(i).getUri();
                } else if (data.getData() != null) picked = new Uri[]{data.getData()};
            }
            fileCallback.onReceiveValue(picked);
            fileCallback = null;
        }
    }

    void exitFullscreen() {
        if (fullView == null) return;
        root.removeView(fullView);
        fullView = null;
        systemBars();
        fullCallback.onCustomViewHidden();
    }

    // ---------------------------------------------------------------- tabs

    Tab newTab(String url, boolean priv) {
        Tab t = new Tab();
        t.priv = priv || privateMode();
        String home = store.cfg.getString("home", "");
        t.url = url != null || t.priv || home.length() == 0 ? url : home;
        tabs.add(t);
        if (url == null && pinned) unpinToolbar();
        select(t);
        content.setTranslationY(dp(60));
        content.setAlpha(0.4f);
        content.animate().translationY(0).alpha(1).setInterpolator(Spring.SOFT).setDuration(420).start();
        return t;
    }

    void select(Tab t) {
        closeFind();
        stopEditing();
        if (cur != null && cur != t && tabs.contains(cur)) capture(cur);
        if (cur != null && cur != t) {
            stopReading();
            if (cur.web != null) {
                pauseMedia(cur.web);
                cur.web.onPause();
            }
        }
        cur = t;
        webHolder.removeAllViews();
        if (t.url != null && t.web == null) {
            t.web = createWeb(t);
            t.web.loadUrl(t.url);
        }
        if (t.web != null) {
            webHolder.addView(t.web, fill());
            t.web.onResume();
        }
        collapse(false);
        refresh();
        redrawGlass();
    }

    void load(String url) {
        if (cur.web == null) {
            cur.web = createWeb(cur);
            webHolder.addView(cur.web, fill());
        }
        cur.url = url;
        cur.error = null;
        cur.web.loadUrl(url);
        cur.web.requestFocus();
        refresh();
    }

    void close(Tab t) {
        int i = tabs.indexOf(t);
        if (i < 0) return;
        tabs.remove(i);
        forgetThumb(t);
        if (!t.priv && t.url != null) {
            closed.add(new String[]{t.url, t.title});
            if (closed.size() > 30) closed.remove(0);
        }
        boolean wasCur = t == cur;
        if (t.web != null) {
            ViewGroup parent = (ViewGroup) t.web.getParent();
            if (parent != null) parent.removeView(t.web);
            t.web.destroy();
            t.web = null;
        }
        if (wasCur) {
            cur = null;
            if (tabs.isEmpty() && privateMode()) exitPrivate();
            else if (tabs.isEmpty()) newTab(null, false);
            else select(t.opener != null && tabs.contains(t.opener) ? t.opener
                    : tabs.get(Math.max(0, i - 1)));
        }
    }

    void swipeTab(int dir) {
        int i = tabs.indexOf(cur) + dir;
        if (i >= 0 && i < tabs.size()) select(tabs.get(i));
        else if (dir > 0 && cur.url != null) newTab(null, cur.priv);
        else return;
        content.setTranslationX(dir * content.getWidth() / 3f);
        content.animate().translationX(0).setInterpolator(Spring.SOFT).setDuration(420).start();
    }

    void goBack() {
        if (cur.web != null && cur.web.canGoBack()) cur.web.goBack();
        else if (cur.opener != null && tabs.contains(cur.opener)) close(cur);
        else if (cur.url != null) {
            // Back from the first page returns to the start page.
            webHolder.removeAllViews();
            cur.web.destroy();
            cur.web = null;
            cur.url = null;
            cur.error = null;
            forgetThumb(cur);
            cur.title = "";
            cur.loading = false;
            refresh();
        }
    }

    /** Saves a small picture of the tab that is on screen right now. */
    void capture(final Tab t) {
        if (t != cur) return;
        View v = t.url == null ? start : t.error != null ? errorView : t.web;
        if (v == null || v.getWidth() == 0 || v.getHeight() == 0) return;
        try {
            float scale = 360f / v.getWidth();
            final Bitmap b = Bitmap.createBitmap(360, 440, Bitmap.Config.RGB_565);
            Canvas c = new Canvas(b);
            c.drawColor(bg);
            c.scale(scale, scale);
            c.translate(-v.getScrollX(), -v.getScrollY());
            v.draw(c);
            t.thumb = b;
            if (t.priv) return;  // private tabs never touch the disk
            final java.io.File file = thumbFile(t);
            new Thread() {
                @Override public void run() {
                    try {
                        java.io.FileOutputStream out = new java.io.FileOutputStream(file);
                        b.compress(Bitmap.CompressFormat.JPEG, 80, out);
                        out.close();
                    } catch (java.io.IOException ignored) { }
                }
            }.start();
        } catch (RuntimeException ignored) {
        } catch (OutOfMemoryError ignored) { }
    }

    java.io.File thumbFile(Tab t) { return new java.io.File(getCacheDir(), "tab-" + t.id + ".jpg"); }

    Bitmap thumbOf(Tab t) {
        if (t.thumb == null && !t.priv) t.thumb = android.graphics.BitmapFactory.decodeFile(thumbFile(t).getPath());
        return t.thumb;
    }

    void forgetThumb(Tab t) {
        t.thumb = null;
        thumbFile(t).delete();
    }

    void showOverview() {
        if (prefs.getVisibility() == View.VISIBLE) prefs.setVisibility(View.GONE);
        stopEditing();
        closeFind();
        capture(cur);
        drawOverview();
        overview.setVisibility(View.VISIBLE);
        overview.setAlpha(0);
        overview.setScaleX(1.12f);
        overview.setScaleY(1.12f);
        overview.animate().alpha(1).scaleX(1).scaleY(1).setInterpolator(Spring.SOFT).setDuration(420)
                .withEndAction(null).start();
        zoomOut();
    }

    /** Grows the tapped card into the page. */
    void zoomIn(final Tab t, View card) {
        if (hero != null || !tabs.contains(t)) return;
        android.graphics.Rect from = within(card);
        select(t);
        dismissOverview();
        zoom(t, from, new android.graphics.Rect(0, 0, root.getWidth(), root.getHeight()), true);
    }

    /** Shrinks the current page into its card when the tab screen opens. */
    void zoomOut() {
        overview.post(new Runnable() { public void run() {
            if (overview.getVisibility() != View.VISIBLE) return;
            View card = overview.findViewWithTag(cur);
            if (card == null || card.getWidth() == 0) return;
            // within() is measured with the screen's opening scale removed
            float sx = overview.getScaleX();
            overview.setScaleX(1);
            overview.setScaleY(1);
            android.graphics.Rect to = within(card);
            overview.setScaleX(sx);
            overview.setScaleY(sx);
            zoom(cur, new android.graphics.Rect(0, 0, root.getWidth(), root.getHeight()), to, false);
        } });
    }

    android.graphics.Rect within(View v) {
        int[] a = new int[2], b = new int[2];
        v.getLocationInWindow(a);
        root.getLocationInWindow(b);
        return new android.graphics.Rect(a[0] - b[0], a[1] - b[1], a[0] - b[0] + v.getWidth(), a[1] - b[1] + v.getHeight());
    }

    void zoom(Tab t, final android.graphics.Rect from, final android.graphics.Rect to, final boolean growing) {
        if (hero != null || thumbOf(t) == null) return;
        final Shot shot = new Shot(this, t.thumb, bg, 0);
        final FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(from.width(), from.height(), Gravity.TOP | Gravity.LEFT);
        lp.leftMargin = from.left;
        lp.topMargin = from.top;
        root.addView(shot, lp);
        hero = shot;
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0, 1);
        a.setDuration(380);
        a.setInterpolator(Spring.SOFT);
        a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator v) {
                float k = (Float) v.getAnimatedValue(), p = v.getAnimatedFraction();
                lp.leftMargin = Math.round(from.left + (to.left - from.left) * k);
                lp.topMargin = Math.round(from.top + (to.top - from.top) * k);
                lp.width = Math.round(from.width() + (to.width() - from.width()) * k);
                lp.height = Math.round(from.height() + (to.height() - from.height()) * k);
                shot.corner = dp(18) * (growing ? Math.max(0, 1 - k) : Math.min(1, k));
                shot.invalidateOutline();
                shot.setLayoutParams(lp);
                // fade into the live page (or the real card) at the end
                if (p > 0.7f) shot.setAlpha((1 - p) / 0.3f);
            }
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                root.removeView(shot);
                hero = null;
            }
        });
        a.start();
    }

    void hideOverview() {
        overview.animate().cancel();
        overview.setVisibility(View.GONE);
    }

    void dismissOverview() {
        overview.animate().alpha(0).scaleX(1.1f).scaleY(1.1f).setInterpolator(Spring.SOFT).setDuration(260)
                .withEndAction(new Runnable() { public void run() { overview.setVisibility(View.GONE); } }).start();
    }

    LinearLayout cards;
    LiquidTabs tabsSwitch;

    void fillCards() {
        LinearLayout grid = cards;
        grid.removeAllViews();
        LinearLayout line = null;
        for (int i = 0; i < tabs.size(); i++) {
            if (i % 2 == 0) {
                line = new LinearLayout(this);
                grid.addView(line);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(6), dp(6), dp(6), dp(6));
            line.addView(tabCard(tabs.get(i)), lp);
        }
        if (tabs.size() % 2 == 1) line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        if (tabsSwitch != null) tabsSwitch.setName(1, tabs.size() + (tabs.size() == 1 ? " Tab" : " Tabs"));
    }

    void drawOverview() {
        cards = column();
        cards.setPadding(dp(10), dp(66), dp(10), dp(110));
        tabsSwitch = null;
        fillCards();
        screenBg = dark ? 0xFF262833 : 0xFFE9EAF0;
        Glass.Backdrop back = fillScreen(overview, cards);

        // a round menu button at the top
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP | Gravity.END);
        mp.setMargins(0, dp(10), dp(14), 0);
        overview.addView(circle(back, Icon.DOTS, "Tab actions", new Action() { public void run() { tabActions(); } }), mp);

        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setClipChildren(false);
        foot.setPadding(dp(14), dp(4), dp(14), dp(8));
        foot.addView(circle(back, Icon.PLUS, "New tab", new Action() { public void run() {
            hideOverview(); newTab(null, false);
        } }), size(44, 44));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(0, LiquidTabs.slim(getResources().getDisplayMetrics().density), 1);
        pp.setMargins(dp(8), 0, dp(8), 0);
        foot.setClipToPadding(false);
        tabsSwitch = new LiquidTabs(this, new String[]{"Private", tabs.size() + (tabs.size() == 1 ? " Tab" : " Tabs")}, null,
                privateMode() ? 0 : 1, content.on, dark, screenBg, true, new LiquidTabs.Picked() {
            public void at(int n) {
                if (overview.getVisibility() != View.VISIBLE) return;
                if (n == 0 && !privateMode()) { hideOverview(); openPrivate(null); }
                else if (n == 1 && privateMode()) { hideOverview(); exitPrivate(); }
            }
        });
        foot.addView(tabsSwitch, pp);
        Icon tick = new Icon(this, Icon.CHECK, Color.WHITE);
        GradientDrawable blue = new GradientDrawable();
        blue.setShape(GradientDrawable.OVAL);
        blue.setColor(accent);
        tick.setBackground(blue);
        tick.setElevation(dp(2));
        tick.setContentDescription("Done");
        click(tick, new Action() { public void run() { dismissOverview(); } });
        foot.addView(tick, size(44, 44));
        overview.addView(foot, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        screenBg = bg;
    }

    void tabActions() {
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        if (!closed.isEmpty()) add(n, a, "Reopen Closed Tab", new Action() { public void run() {
            String[] c = closed.remove(closed.size() - 1);
            hideOverview();
            newTab(c[0], false);
        } });
        if (tabs.size() > 1) add(n, a, "Close All Tabs", new Action() { public void run() { closeAll(); } });
        add(n, a, "Done", new Action() { public void run() { dismissOverview(); } });
        sheet("Tabs", n, a);
    }

    // ---------------------------------------------------------------- full screens

    FrameLayout screen() {
        FrameLayout f = new FrameLayout(this);
        f.setClickable(true);
        f.setVisibility(View.GONE);
        root.addView(f, fill());
        return f;
    }

    /** Puts the scrolling content into its own backdrop; glass is layered on top by the caller. */
    Glass.Backdrop fillScreen(FrameLayout screen, View body) {
        int y = 0;
        final Glass.Backdrop back = new Glass.Backdrop(this);
        back.color = screenBg;
        back.on = content.on;
        back.direct = true;
        ScrollView sv = new ScrollView(this);
        sv.addView(body);
        // A child view, not a background, so the glass can see it too.
        View wall = new View(this);
        wall.setBackgroundColor(screenBg);
        back.addView(wall, fill());
        back.addView(sv, fill());
        if (screen.getChildCount() > 0) {
            View old = ((ViewGroup) screen.getChildAt(0)).getChildAt(1);
            y = old.getScrollY();
        }
        screen.removeAllViews();
        screen.addView(back, fill());
        final ScrollView list = sv;
        final int keep = y;
        list.post(new Runnable() { public void run() { list.scrollTo(0, keep); } });
        list.getViewTreeObserver().addOnScrollChangedListener(new android.view.ViewTreeObserver.OnScrollChangedListener() {
            public void onScrollChanged() { back.redrawPanes(); }
        });
        return back;
    }

    TextView header(FrameLayout screen, Glass.Backdrop back, String title) {
        Glass g = new Glass(this, back, 24, dark);
        g.color(barColor());
        TextView t = label(title, 17, text);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(28), 0, dp(28), 0);
        g.addView(t, new FrameLayout.LayoutParams(-2, -1));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, dp(48), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = dp(10);
        screen.addView(g, lp);
        return t;
    }

    Glass glassButton(Glass.Backdrop back, String name, Action a) {
        Glass g = new Glass(this, back, 26, dark);
        g.color(barColor());
        TextView t = label(name, 15, accent);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        g.addView(t, fill());
        click(g, a);
        return g;
    }

    // ---------------------------------------------------------------- downloads screen

    final List<Runnable> rowUpdates = new ArrayList<Runnable>();
    final Runnable downloadTick = new Runnable() {
        public void run() {
            if (shelf.getVisibility() != View.VISIBLE) return;
            for (Runnable r : rowUpdates) r.run();
            shelf.postDelayed(this, 500);
        }
    };

    void showDownloads() {
        if (prefs.getVisibility() == View.VISIBLE) prefs.setVisibility(View.GONE);
        stopEditing();
        closeFind();
        drawDownloads();
        shelf.setVisibility(View.VISIBLE);
        shelf.setAlpha(0);
        shelf.setTranslationY(dp(80));
        shelf.animate().alpha(1).translationY(0).setInterpolator(Spring.SOFT).setDuration(420).start();
        shelf.removeCallbacks(downloadTick);
        shelf.postDelayed(downloadTick, 500);
    }

    View tabCard(final Tab t) {
        final LinearLayout box = column();
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(round(t.priv ? 0xFF3A2D5C : card, 18));
        frame.setClipToOutline(true);
        frame.setElevation(dp(3));
        if (thumbOf(t) != null) {
            frame.addView(new Shot(this, t.thumb, bg, 0), fill());
        } else {
            TextView h = label(t.url == null ? "Start Page" : Url.host(t.url), 13, t.priv ? Color.WHITE : sub);
            h.setGravity(Gravity.CENTER);
            frame.addView(h, fill());
        }
        frame.setTag(t);
        Icon x = new Icon(this, Icon.STOP, Color.WHITE);
        x.setBackground(round(0x99000000, 15));
        x.setContentDescription("Close tab");
        click(x, new Action() { public void run() {
            box.animate().alpha(0).scaleX(0.6f).scaleY(0.6f).setDuration(180).withEndAction(new Runnable() {
                public void run() {
                    if (!tabs.contains(t)) return;
                    close(t);
                    // only the cards change; rebuilding the screen made it flash
                    if (overview.getVisibility() == View.VISIBLE) {
                        fillCards();
                        content.postDelayed(new Runnable() { public void run() {
                            ((Glass.Backdrop) overview.getChildAt(0)).redrawPanes();
                        } }, 32);
                    }
                }
            }).start();
        } });
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.TOP | Gravity.END);
        xp.setMargins(0, dp(6), dp(6), 0);
        frame.addView(x, xp);
        box.addView(frame, new LinearLayout.LayoutParams(-1, dp(210)));
        String name = t.url == null ? "Start Page" : t.title.length() > 0 ? t.title : Url.host(t.url);
        TextView title = label((t.priv ? "Private · " : "") + (t.muted ? "Muted · " : "") + name, 12, t == cur ? accent : text);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(6), 0, 0);
        box.addView(title);
        click(box, new Action() { public void run() { zoomIn(t, box.getChildAt(0)); } });
        box.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { tabMenu(t); return true; }
        });
        return box;
    }

    // ---------------------------------------------------------------- start page

    void drawStart() {
        start.removeAllViews();
        LinearLayout page = column();
        page.setPadding(dp(20), dp(56), dp(20), dp(110));

        TextView heading = label("Favourites", 22, text);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPadding(dp(2), 0, 0, dp(14));
        page.addView(heading);

        if (cur.priv) {
            TextView note = label("Private browsing: history, cookies and logins are kept apart from normal tabs and erased when you close it.", 13, sub);
            note.setPadding(dp(2), 0, dp(2), dp(14));
            page.addView(note);
        }

        List<Store.Item> items = store.list(Store.FAV);
        if (items.isEmpty()) {
            TextView none = label("No favourites yet.\nOpen a site, then use the page menu > Favourite.", 14, sub);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, dp(60), 0, 0);
            page.addView(none);
        } else {
            int cols = 4;
            float widthDp = getResources().getConfiguration().screenWidthDp;
            tileDp = Math.max(56, Math.min(92, (int) ((widthDp - 40 - 14 * (cols - 1)) / cols)));
            LinearLayout line = null;
            int total = items.size();
            for (int i = 0; i < total; i++) {
                if (i % cols == 0) {
                    line = new LinearLayout(this);
                    line.setPadding(0, i == 0 ? 0 : dp(18), 0, 0);
                    page.addView(line);
                }
                line.addView(tile(items.get(i)), new LinearLayout.LayoutParams(0, -2, 1));
            }
            for (int i = total % cols; i > 0 && i < cols; i++)
                line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        }
        // the reading list, like Safari's start page
        List<Store.Item> later = cur.priv || privateMode() ? new ArrayList<Store.Item>() : store.list(Store.READ);
        if (!later.isEmpty()) {
            TextView rh = label("Reading List", 22, text);
            rh.setTypeface(Typeface.DEFAULT_BOLD);
            rh.setPadding(dp(2), dp(30), 0, dp(10));
            page.addView(rh);
            LinearLayout g = column();
            g.setBackground(round(card, 16));
            g.setClipToOutline(true);
            for (int i = 0; i < Math.min(3, later.size()); i++) {
                final Store.Item it = later.get(i);
                libraryScreen.libraryRow(g, it, new Action() { public void run() { load(it.url); } }, null);
            }
            page.addView(g, new LinearLayout.LayoutParams(-1, -2));
        }
        start.addView(page);
    }

    int tileDp = 76;

    View tile(final Store.Item it) {
        LinearLayout box = column();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        String h = Url.host(it.url);
        int radius = Math.round(tileDp * 0.23f);
        Bitmap icon = android.graphics.BitmapFactory.decodeFile(iconFile(it.url).getPath());
        TextView letter = label((it.title.length() > 0 ? it.title : h + "?").substring(0, 1).toUpperCase(), 30, Color.WHITE);
        letter.setGravity(Gravity.CENTER);
        int[] colors = {0xFF007AFF, 0xFFFF3B30, 0xFF34C759, 0xFFFF9500, 0xFFAF52DE, 0xFF5856D6};
        letter.setBackground(round(colors[(h.hashCode() & 0x7fffffff) % colors.length], radius));
        if (icon == null) box.addView(letter, size(tileDp, tileDp));
        else {
            android.widget.ImageView image = new android.widget.ImageView(this);
            image.setImageBitmap(icon);
            image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            // Small icons sit on a tile with a margin; large ones fill it.
            int pad = icon.getWidth() < 96 ? dp(tileDp * 0.2f) : 0;
            image.setPadding(pad, pad, pad, pad);
            image.setBackground(round(tileColor(icon), radius));
            image.setClipToOutline(true);
            box.addView(image, size(tileDp, tileDp));
        }
        TextView name = label(it.title, 14, text);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        name.setPadding(dp(2), dp(8), dp(2), 0);
        box.addView(name);
        click(box, new Action() { public void run() { load(it.url); } });
        removable(box, Store.FAV, it);
        return box;
    }

    void removable(View v, final String key, final Store.Item it) {
        v.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View view) {
                List<String> n = new ArrayList<String>();
                List<Action> a = new ArrayList<Action>();
                add(n, a, "Remove", new Action() { public void run() { store.delete(key, it.url); drawStart(); } });
                add(n, a, "Cancel", new Action() { public void run() { } });
                sheet(it.title, n, a);
                return true;
            }
        });
    }

    // ---------------------------------------------------------------- menu

    void showMenu() {
        stopEditing();
        closeSheet();
        final Tab t = cur;
        final boolean page = t.url != null && t.web != null;
        LinearLayout box = column();
        box.setPadding(0, dp(6), 0, dp(6));
        boolean first = true;

        if (page) {
            box.addView(popRow("Share", Icon.SHARE, true, new Action() { public void run() { share(t.url); } }));
            if (!privateMode()) {
                box.addView(popRow("Add to Favourites", Icon.STAR, true, new Action() { public void run() { bookmark(Store.FAV, t); } }));
                box.addView(popRow("Add to Reading List", Icon.GLASSES, true, new Action() { public void run() { bookmark(Store.READ, t); } }));
            }
            box.addView(popGap());
            box.addView(popRow("Find on Page", Icon.SEARCH, true, new Action() { public void run() {
                findGlass.setVisibility(View.VISIBLE);
                findInput.requestFocus();
                keyboard(findInput, true);
            } }));
            box.addView(popRow(t.desktop ? "Request Mobile Website" : "Request Desktop Website", Icon.DESKTOP, true, new Action() { public void run() {
                store.flag("desktop", Url.host(t.url), !t.desktop);
                setDesktop(t, t.web, !t.desktop);
                t.web.reload();
            } }));
            box.addView(popRow(darkWeb() ? "Dark Websites: On" : "Dark Websites: Off", Icon.MOON, true, new Action() { public void run() {
                setDarkWeb(!darkWeb());
                toast(darkWeb() ? "Websites will be dark" : "Websites use their own colours");
            } }));
            box.addView(popRow("Hide Toolbar", Icon.HIDEBAR, true, new Action() { public void run() { pinToolbar(); } }));
            box.addView(popRow("Page Tools", Icon.TOOLS, true, new Action() { public void run() { pageTools(); } }));
            if (t.web.canGoForward())
                box.addView(popRow("Forward", Icon.NEXT, true, new Action() { public void run() { t.web.goForward(); } }));
            box.addView(popRow("Site Info", Icon.INFO, true, new Action() { public void run() { siteInfo(); } }));
            box.addView(popGap());
        }
        box.addView(popRow("New Tab", Icon.PLUS, true, new Action() { public void run() { newTab(null, false); } }));
        if (privateMode()) box.addView(popRow("Close Private Tabs", Icon.STOP, true, new Action() { public void run() { exitPrivate(); } }));
        else box.addView(popRow("New Private Tab", Icon.PRIVATE, true, new Action() { public void run() { openPrivate(null); } }));
        if (!privateMode()) {
            if (!closed.isEmpty()) box.addView(popRow("Reopen Closed Tab", Icon.REOPEN, true, new Action() { public void run() {
                String[] c = closed.remove(closed.size() - 1);
                newTab(c[0], false);
            } }));
            if (tabs.size() > 1) box.addView(popRow("Close All Tabs", Icon.TRASH, true, new Action() { public void run() { closeAll(); } }));
            box.addView(popGap());
            box.addView(popRow("Library", Icon.BOOK, true, new Action() { public void run() { showLibrary(); } }));
            box.addView(popRow("Downloads", Icon.SAVE, true, new Action() { public void run() { showDownloads(); } }));
            box.addView(popRow("Theme: " + THEMES[store.cfg.getInt("theme", 0)], Icon.MOON, true, new Action() { public void run() { chooseTheme(); } }));
            box.addView(popRow("Settings", Icon.GEAR, true, new Action() { public void run() { showSettings(); } }));
        }
        popover(box);
    }

    /** One line of the floating menu: icon on the left, name beside it. */
    View popRow(String name, int icon, boolean enabled, final Action act) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), 0, dp(14), 0);
        row.addView(new Icon(this, icon, text), size(30, 30));
        TextView t = label(name, 17, text);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(dp(14), dp(10), 0, dp(10));
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        row.setMinimumHeight(dp(50));
        if (!enabled) row.setAlpha(0.35f);
        else {
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    sheetDismiss = null;
                    closeSheet();
                    act.run();
                }
            });
            row.setOnTouchListener(new View.OnTouchListener() {
                public boolean onTouch(View v, MotionEvent e) {
                    int a = e.getActionMasked();
                    if (a == MotionEvent.ACTION_DOWN) v.setBackgroundColor(press);
                    else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) v.setBackgroundColor(0);
                    return false;
                }
            });
        }
        return row;
    }

    /** The thick divider between groups in the floating menu. */
    View popGap() {
        FrameLayout gap = new FrameLayout(this);
        View line = new View(this);
        line.setBackgroundColor(dark ? 0x33FFFFFF : 0x1F000000);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, 1, Gravity.CENTER_VERTICAL);
        lp.setMargins(dp(18), 0, dp(18), 0);
        gap.addView(line, lp);
        gap.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(14)));
        return gap;
    }

    /** A solid grey card that floats just above the toolbar, growing out of the menu button. */
    void popover(View box) {
        closeSheet();
        final FrameLayout scrim = new FrameLayout(this);
        scrim.setBackground(new android.graphics.drawable.ColorDrawable(0xFF000000));
        dim(scrim, 0, 0);
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int width = Math.min(Math.round(screenW * 0.66f), dp(320));
        box.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int height = Math.min(box.getMeasuredHeight(), Math.round(screenH * 0.7f));
        Glass.Backdrop behind = content;
        for (FrameLayout s : new FrameLayout[]{overview, shelf, library, prefs})
            if (s.getVisibility() == View.VISIBLE) behind = (Glass.Backdrop) s.getChildAt(0);
        final Glass panel = new Glass(this, behind, 32, dark);
        panel.frost();
        panel.soft = 20;
        panel.color(sheetColor());
        panel.setElevation(dp(12));
        panel.setClickable(true);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(box);
        panel.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width, height, Gravity.BOTTOM | Gravity.END);
        lp.rightMargin = Math.max(dp(12), Math.round(screenW * 0.16f));
        lp.bottomMargin = dp(80);
        scrim.addView(panel, lp);
        click(scrim, new Action() { public void run() { closeSheet(); } });
        scrim.setOnTouchListener(null);
        root.addView(scrim, fill());
        sheetView = scrim;
        sheetPane = panel;
        dim(scrim, 38, 160);
        panel.setPivotX(width * 0.5f);
        panel.setPivotY(height);
        panel.setScaleX(0.86f);
        panel.setScaleY(0.86f);
        panel.setAlpha(0);
        panel.animate().scaleX(1).scaleY(1).alpha(1).setInterpolator(Spring.SOFT).setDuration(360).start();
    }

    void spaced(LinearLayout box, View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        box.addView(v, lp);
    }

    void pageTools() {
        final Tab t = cur;
        if (t.web == null) return;
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        add(n, a, "Find on Page", new Action() { public void run() {
            findGlass.setVisibility(View.VISIBLE);
            findInput.requestFocus();
            keyboard(findInput, true);
        } });
        add(n, a, "Hide Toolbar", new Action() { public void run() { pinToolbar(); } });
        add(n, a, t.desktop ? "Request Mobile Website" : "Request Desktop Website", new Action() { public void run() {
            store.flag("desktop", Url.host(t.url), !t.desktop);
            setDesktop(t, t.web, !t.desktop);
            t.web.reload();
        } });
        if (!privateMode() && t.url.startsWith("http"))
            add(n, a, "Save for Offline", new Action() { public void run() { saveOffline(t); } });
        add(n, a, "Copy Address", new Action() { public void run() { copyText(t.url); } });
        if (!privateMode()) {
            add(n, a, "Duplicate Tab", new Action() { public void run() { newTab(t.url, false); } });
            add(n, a, "Add to Home Screen", new Action() { public void run() { addShortcut(t); } });
            add(n, a, "Print / Save as PDF", new Action() { public void run() { print(t); } });
        }
        add(n, a, speaker == null ? "Read Aloud" : "Stop Reading", new Action() { public void run() {
            if (speaker == null) readAloud();
            else stopReading();
        } });
        add(n, a, "Translate to English", new Action() { public void run() {
            load("https://translate.google.com/translate?sl=auto&tl=en&u=" + Uri.encode(t.url));
        } });
        add(n, a, "Copy Problem Report", new Action() { public void run() {
            StringBuilder r = new StringBuilder("Page: ").append(t.url.split("\\?")[0])
                    .append("\nAndroid ").append(Build.VERSION.RELEASE).append(", ").append(Build.MODEL)
                    .append("\nErrors:");
            for (String p : t.problems) r.append("\n- ").append(p);
            copyText(r.toString());
        } });
        add(n, a, "Open in Another Browser", new Action() { public void run() {
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW, Uri.parse(t.url)), "Open with"));
        } });
        sheet("Page Tools", n, a);
    }

    static void add(List<String> n, List<Action> a, String name, Action act) {
        n.add(name);
        a.add(act);
    }

    void clearData() {
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        add(n, a, "History", new Action() { public void run() { clear(true, false, false); } });
        add(n, a, "Cookies & Site Data", new Action() { public void run() { clear(false, true, false); } });
        add(n, a, "Cache", new Action() { public void run() { clear(false, false, true); } });
        add(n, a, "Everything", new Action() { public void run() { clear(true, true, true); } });
        add(n, a, "Cancel", new Action() { public void run() { } });
        sheet("Clear browsing data\nDeleting cookies signs you out of websites.", n, a);
    }

    void clear(boolean history, boolean cookies, boolean cache) {
        if (history) {
            java.io.File[] icons = new java.io.File(getFilesDir(), "icons").listFiles();
            if (icons != null) for (java.io.File f : icons) f.delete();
            store.save(Store.HIST, new ArrayList<Store.Item>());
            closed.clear();
            for (Tab t : tabs) {
                forgetThumb(t);
                if (t.web != null) t.web.clearHistory();
            }
        }
        if (cookies) {
            CookieManager.getInstance().removeAllCookies(null);
            WebStorage.getInstance().deleteAllData();
        }
        if (cache) {
            WebView w = new WebView(this);
            w.clearCache(true);
            w.destroy();
        }
        refresh();
        toast("Cleared");
    }

    void sheet(String title, List<String> names, final List<Action> actions) {
        closeSheet();
        LinearLayout box = column();
        box.setPadding(dp(12), dp(12), dp(12), dp(12));
        TextView head = label(title, 13, headc);
        head.setGravity(Gravity.CENTER);
        head.setMaxLines(8);
        head.setPadding(dp(10), dp(4), dp(10), dp(12));
        box.addView(head);
        LinearLayout group = group();
        for (int i = 0; i < names.size(); i++) group.addView(menuRow(names.get(i), -1, actions.get(i)));
        box.addView(group);
        present(box);
    }

    LinearLayout group() {
        LinearLayout g = column();
        g.setBackground(round(fillc, 18));
        g.setClipToOutline(true);
        return g;
    }

    /** One tappable line of a menu; rows after the first get a hairline above. */
    View menuRow(String name, int icon, final Action act) {
        final LinearLayout line = column();
        final View rule = new View(this);
        rule.setBackgroundColor(MainActivity.this.rule);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 1);
        rp.leftMargin = dp(16);
        line.addView(rule, rp);
        line.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                rule.setAlpha(((ViewGroup) v.getParent()).indexOfChild(v) == 0 ? 0 : 1);
            }
        });
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), 0, dp(12), 0);
        TextView t = label(name, 16, text);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (icon >= 0) row.addView(new Icon(this, icon, text), size(34, 34));
        line.addView(row, new LinearLayout.LayoutParams(-1, dp(48)));
        line.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                sheetDismiss = null;
                closeSheet();
                act.run();
            }
        });
        line.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) v.setBackgroundColor(press);
                else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) v.setBackgroundColor(0);
                return false;
            }
        });
        return line;
    }

    /** A round shortcut button for the top of the main menu. */
    View tileButton(int icon, String name, boolean enabled, final Action act) {
        LinearLayout box = column();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        Icon i = new Icon(this, icon, text);
        i.setBackground(round(fillc, 18));
        box.addView(i, new LinearLayout.LayoutParams(-1, dp(54)));
        TextView t = label(name, 11, text);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(6), 0, 0);
        t.setSingleLine(true);
        box.addView(t);
        box.setContentDescription(name);
        if (!enabled) box.setAlpha(0.35f);
        else click(box, new Action() { public void run() {
            closeSheet();
            act.run();
        } });
        return box;
    }

    void present(View box) {
        closeSheet();
        final FrameLayout scrim = new FrameLayout(this);
        scrim.setBackground(new android.graphics.drawable.ColorDrawable(0xFF000000));
        dim(scrim, 0, 0);
        Glass.Backdrop behind = content;
        for (FrameLayout s : new FrameLayout[]{overview, shelf, library, prefs})
            if (s.getVisibility() == View.VISIBLE) behind = (Glass.Backdrop) s.getChildAt(0);
        final Glass panel = new Glass(this, behind, 30, dark);
        panel.color(sheetColor());
        panel.setClickable(true);
        ScrollView sv = new DragScroll(panel, scrim);
        sv.addView(box);
        FrameLayout.LayoutParams svp = new FrameLayout.LayoutParams(-1, -2);
        svp.topMargin = dp(14);
        panel.addView(sv, svp);
        View grabber = new View(this);
        grabber.setBackground(round(dark ? 0x66FFFFFF : 0x4D000000, 3));
        grabber.setContentDescription("Close sheet");
        click(grabber, new Action() { public void run() { closeSheet(); } });
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(dp(36), dp(5), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        gp.topMargin = dp(5);
        panel.addView(grabber, gp);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(dp(12), dp(40), dp(12), dp(12));
        scrim.addView(panel, lp);
        click(scrim, new Action() { public void run() { closeSheet(); } });
        scrim.setOnTouchListener(null);
        root.addView(scrim, fill());
        sheetView = scrim;
        sheetPane = panel;
        // Snapshot after the slide-up, so the animation is not interrupted.
        content.postDelayed(new Runnable() { public void run() {
            content.whole = true;
            redrawGlass();
        } }, 450);
        dim(scrim, 64, 180);
        panel.setTranslationY(dp(420));
        panel.animate().translationY(0).setInterpolator(Spring.SOFT).setDuration(480).start();
    }

    /** A sheet's scroller that also lets the finger pull the whole sheet down to dismiss it. */
    final class DragScroll extends ScrollView {
        private final View panel, scrim;
        private final int slop = android.view.ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
        private float startY, base, lastY, speed;
        private long lastT;
        private boolean fromTop, dragging;

        DragScroll(View panel, View scrim) {
            super(MainActivity.this);
            this.panel = panel;
            this.scrim = scrim;
        }

        private void begin(MotionEvent e) {
            startY = lastY = e.getRawY();
            lastT = e.getEventTime();
            speed = 0;
            fromTop = getScrollY() == 0;
            dragging = false;
        }

        private void follow(MotionEvent e) {
            long dt = Math.max(1, e.getEventTime() - lastT);
            speed = 0.6f * speed + 0.4f * (e.getRawY() - lastY) / dt * 1000;
            lastY = e.getRawY();
            lastT = e.getEventTime();
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) begin(e);
            else if (a == MotionEvent.ACTION_MOVE) {
                follow(e);
                if (!dragging && fromTop && getScrollY() == 0 && e.getRawY() - startY > slop) {
                    dragging = true;
                    base = e.getRawY();
                    panel.animate().cancel();
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
            }
            return dragging || super.onInterceptTouchEvent(e);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) begin(e);
            else if (a == MotionEvent.ACTION_MOVE) {
                follow(e);
                if (!dragging && fromTop && getScrollY() == 0 && e.getRawY() - startY > slop) {
                    dragging = true;
                    base = e.getRawY();
                    panel.animate().cancel();
                }
            }
            if (!dragging) return super.onTouchEvent(e);
            if (a == MotionEvent.ACTION_MOVE) {
                float dy = e.getRawY() - base;
                float ty = dy > 0 ? dy : dy * 0.15f;
                panel.setTranslationY(ty);
                dim(scrim, Math.round(64 * Math.max(0.15f, 1 - Math.max(0, ty) / (panel.getHeight() * 1.4f))), 0);
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                boolean away = a == MotionEvent.ACTION_UP
                        && (panel.getTranslationY() > panel.getHeight() * 0.28f || speed > 1100);
                if (away) {
                    closeSheet();
                } else {
                    panel.animate().translationY(0).setInterpolator(Spring.SOFT).setDuration(320).start();
                    dim(scrim, 64, 200);
                }
            }
            return true;
        }
    }

    void closeSheet() {
        final View v = sheetView;
        if (v == null) return;
        final View pane = sheetPane;
        sheetView = null;
        sheetPane = null;
        Runnable dismissed = sheetDismiss;
        sheetDismiss = null;
        if (dismissed != null) dismissed.run();
        content.whole = false;
        v.setOnClickListener(null);
        dim(v, 0, 200);
        // the sheet itself stays solid and slides away; only the dimming behind it fades
        if (pane == null) { root.removeView(v); return; }
        pane.animate().cancel();
        pane.animate().translationY(pane.getHeight() + dp(40)).setDuration(210)
                .setInterpolator(new android.view.animation.AccelerateInterpolator())
                .withEndAction(new Runnable() { public void run() { root.removeView(v); } }).start();
    }

    /** Sets the darkness behind a sheet, straight away or over a few milliseconds. */
    void dim(View scrim, int to, int ms) {
        final android.graphics.drawable.Drawable d = scrim.getBackground();
        if (d == null) return;
        Object running = scrim.getTag();
        if (running instanceof android.animation.ValueAnimator) ((android.animation.ValueAnimator) running).cancel();
        if (ms <= 0) { d.setAlpha(to); return; }
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofInt(d.getAlpha(), to);
        a.setDuration(ms);
        a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator x) { d.setAlpha((Integer) x.getAnimatedValue()); }
        });
        scrim.setTag(a);
        a.start();
    }

    void share(String url) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url);
        startActivity(Intent.createChooser(i, "Share"));
    }

    // ---------------------------------------------------------------- state

    void refresh() {
        if (cur == null) return;
        boolean onStart = cur.url == null;
        start.setVisibility(onStart ? View.VISIBLE : View.GONE);
        if (onStart) drawStart();
        if (onStart && pinned) unpinToolbar();
        boolean failed = !onStart && cur.error != null;
        errorView.setVisibility(failed ? View.VISIBLE : View.GONE);
        if (failed) drawError();
        lift();
        if (!editing) address.setText(onStart ? "" : cur.url.startsWith("file:") ? "Offline page" : Url.host(cur.url));
        boolean secureWarn = !onStart && cur.url.startsWith("http://");
        address.setTextColor(secureWarn ? 0xFFFF3B30 : text);
        boolean home = onStart && !editing;
        pageIcon.set(home ? Icon.SEARCH : Icon.PAGE);
        pageIcon.setContentDescription(home ? "Search" : "Page menu");
        reload.set(editing ? Icon.STOP : home ? Icon.MIC : cur.loading ? Icon.STOP : Icon.RELOAD);
        reload.setContentDescription(home ? "Voice search" : "Reload");
        reload.setAlpha(1f);
        backGlass.getChildAt(0).setAlpha(onStart && cur.opener == null ? 0.3f : 1f);
        progress.setProgress(cur.progress);
        progress.setVisibility(cur.loading ? View.VISIBLE : View.INVISIBLE);
        mini.setText(onStart ? "" : cur.url.startsWith("file:") ? "Offline page" : Url.host(cur.url));
        for (Glass g : new Glass[]{backGlass, tabsGlass, cancelGlass, miniGlass}) g.color(barColor());
        if (cur.priv) pill.color(dark ? 0xB03A2D5C : 0xB0C9B6FF);
        else pill.color(barColor());
    }

    static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    void pinToolbar() {
        if (cur == null || cur.url == null) return;
        pinned = true;
        collapse(true);
    }

    /** The pill glides back to its place and opens into the toolbar. */
    void unpinToolbar() {
        pinned = false;
        miniGlass.animate().translationX(0).translationY(0).setInterpolator(Spring.SOFT).setDuration(280)
                .withEndAction(new Runnable() { public void run() {
                    collapse(false);
                } }).start();
    }

    void collapse(boolean c) {
        if (!c && pinned) return;
        if (c == collapsed) return;
        collapsed = c;
        final View show = c ? miniGlass : row, hide = c ? row : miniGlass;
        show.animate().cancel();
        hide.animate().cancel();
        show.setVisibility(View.VISIBLE);
        show.setAlpha(0);
        show.setScaleX(c ? 1.7f : 0.7f);
        show.setScaleY(c ? 1.4f : 0.7f);
        show.animate().alpha(1).scaleX(1).scaleY(1).setInterpolator(Spring.SOFT).setDuration(420).start();
        hide.animate().alpha(0).scaleX(c ? 0.7f : 1.7f).scaleY(0.7f).setInterpolator(Spring.SOFT).setDuration(180)
                .withEndAction(new Runnable() { public void run() {
                    if (collapsed == (hide == row)) hide.setVisibility(View.INVISIBLE);
                } }).start();
    }

    void setEditing(boolean on) {
        editing = on;
        if (on && pinned) {
            pinned = false;
            miniGlass.setTranslationX(0);
            miniGlass.setTranslationY(0);
        }
        backGlass.setVisibility(on ? View.GONE : View.VISIBLE);
        tabsGlass.setVisibility(on ? View.GONE : View.VISIBLE);
        cancelGlass.setVisibility(on ? View.VISIBLE : View.GONE);
        pageIcon.setVisibility(on ? View.GONE : View.VISIBLE);
        address.setGravity(on ? Gravity.CENTER_VERTICAL : Gravity.CENTER);
        address.setPadding(on ? dp(18) : 0, 0, 0, 0);
        if (on) {
            closeFind();
            collapse(false);
            rememberVisited();
            address.setText(cur.url == null ? "" : cur.url);
            address.post(new Runnable() { public void run() { address.selectAll(); } });
        } else hideHints();
        refresh();
    }

    void stopEditing() {
        if (!editing) return;
        keyboard(address, false);
        address.clearFocus();
        content.requestFocus();
    }

    // ---------------------------------------------------------------- suggestions

    /** Read once when typing starts, not on every key. Private mode shows none of it. */
    void rememberVisited() {
        visited.clear();
        if (privateMode()) return;
        for (String key : new String[]{Store.FAV, Store.HIST})
            for (Store.Item i : store.list(key)) visited.add(new String[]{i.title, i.url});
    }

    void keyboard(View v, boolean show) {
        InputMethodManager m = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (show) m.showSoftInput(v, 0);
        else m.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    void persist() {
        if (privateMode() || !booted) return;
        JSONArray a = new JSONArray();
        int index = 0;
        try {
            for (Tab t : tabs) {
                if (t.priv) continue;
                if (t == cur) index = a.length();
                a.put(new JSONObject().put("u", t.url == null || t.url.startsWith("file:") ? "" : t.url).put("t", t.title).put("i", t.id));
            }
        } catch (org.json.JSONException ignored) { }
        store.p.edit().putString("tabs", a.toString()).putInt("tab", index).apply();
    }

    void restore() {
        try {
            JSONArray a = new JSONArray(store.p.getString("tabs", "[]"));
            for (int i = 0; i < a.length(); i++) {
                Tab t = new Tab();
                String u = a.getJSONObject(i).optString("u");
                t.url = u.length() == 0 || (crashedLastTime && i == store.p.getInt("tab", 0)) ? null : u;
                t.title = a.getJSONObject(i).optString("t");
                t.id = a.getJSONObject(i).optLong("i", t.id);
                if (t.url == null && u.length() > 0) forgetThumb(t);
                tabs.add(t);
            }
        } catch (org.json.JSONException ignored) { }
        if (!tabs.isEmpty()) select(tabs.get(Math.min(Math.max(0, store.p.getInt("tab", 0)), tabs.size() - 1)));
    }

    @Override protected void onPause() {
        super.onPause();
        root.removeCallbacks(settled);
        busy(false);
        if (cur != null && overview.getVisibility() != View.VISIBLE) capture(cur);
        store.p.edit().putBoolean("front", false).apply();
        persist();
        CookieManager.getInstance().flush();
        if (cur != null && cur.web != null) cur.web.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        store.p.edit().putBoolean("front", true).apply();
        if (cur != null && cur.web != null) cur.web.onResume();
    }

    @Override protected void onStop() {
        super.onStop();
        stopReading();
        if (cur != null && cur.web != null && !store.cfg.getBoolean("background", false)) pauseMedia(cur.web);
    }

    /** Free inactive pages when the phone is low on memory; they reload when opened. */
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level < 10 || level == 20) return;
        for (Tab t : tabs) {
            if (t == cur || t.web == null || (cur != null && cur.opener == t)) continue;
            t.web.destroy();
            t.web = null;
        }
    }

    @Override protected void onDestroy() {
        stopReading();
        if (privateMode() && isFinishing()) wipeWeb();
        for (Tab t : tabs) if (t.web != null) {
            ViewGroup parent = (ViewGroup) t.web.getParent();
            if (parent != null) parent.removeView(t.web);
            t.web.destroy();
        }
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (policyView != null) hidePolicy();
        else if (consentView != null) finish();
        else if (fullView != null) exitFullscreen();
        else if (sheetView != null) closeSheet();
        else if (shelf.getVisibility() == View.VISIBLE) hideDownloads();
        else if (library.getVisibility() == View.VISIBLE) hideLibrary();
        else if (prefs.getVisibility() == View.VISIBLE) hideSettings();
        else if (overview.getVisibility() == View.VISIBLE) hideOverview();
        else if (findGlass.getVisibility() == View.VISIBLE) closeFind();
        else if (editing) stopEditing();
        else if (cur.url != null || cur.opener != null) goBack();
        else moveTaskToBack(true);
    }

    // ---------------------------------------------------------------- site permissions

    void askSite(final Tab t, final String host, String what, final String[] system,
                         final Runnable allow, final Runnable deny) {
        final String key = "perm:" + host + ":" + what;
        final Runnable grant = new Runnable() { public void run() {
            for (String p : system)
                if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                    afterGrant = allow;
                    afterDeny = deny;
                    requestPermissions(system, 10);
                    return;
                }
            allow.run();
        } };
        if (t != cur) { deny.run(); return; }
        if (!t.priv && store.cfg.contains(key)) {
            if (store.cfg.getBoolean(key, false)) grant.run();
            else deny.run();
            return;
        }
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        add(n, a, "Allow", new Action() { public void run() {
            if (!t.priv) store.cfg.edit().putBoolean(key, true).apply();
            grant.run();
        } });
        add(n, a, "Block", new Action() { public void run() {
            if (!t.priv) store.cfg.edit().putBoolean(key, false).apply();
            deny.run();
        } });
        sheet(host + " wants to use " + what, n, a);
        sheetDismiss = deny;
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code != 10) return;
        boolean any = false;  // "approximate location only" still counts
        for (int r : results) if (r == PackageManager.PERMISSION_GRANTED) any = true;
        boolean all = results.length > 0;
        for (int r : results) if (r != PackageManager.PERMISSION_GRANTED) all = false;
        boolean location = names.length > 0 && names[0].endsWith("LOCATION");
        Runnable next = (location ? any : all) ? afterGrant : afterDeny;
        afterGrant = null;
        afterDeny = null;
        if (next != null) next.run();
    }

    void forgetPermissions(String host) {
        android.content.SharedPreferences.Editor e = store.cfg.edit();
        for (String k : store.cfg.getAll().keySet())
            if (k.startsWith(host == null ? "perm:" : "perm:" + host + ":")) e.remove(k);
        e.apply();
    }

    // ---------------------------------------------------------------- site info

    void siteInfo() {
        final Tab t = cur;
        if (t.web == null || t.url == null) return;
        final String host = Url.host(t.url);
        boolean secure = t.url.startsWith("https://") && t.error == null;
        StringBuilder info = new StringBuilder(host).append('\n')
                .append(secure ? "Connection is secure (HTTPS)" : "Connection is NOT secure");
        android.net.http.SslCertificate cert = t.web.getCertificate();
        if (secure && cert != null && cert.getIssuedBy() != null)
            info.append("\nCertificate issued by ").append(cert.getIssuedBy().getOName());
        for (java.util.Map.Entry<String, ?> e : store.cfg.getAll().entrySet())
            if (e.getKey().startsWith("perm:" + host + ":"))
                info.append('\n').append(e.getKey().substring(("perm:" + host + ":").length()))
                        .append(": ").append(Boolean.TRUE.equals(e.getValue()) ? "allowed" : "blocked");
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        if (!privateMode()) {
            add(n, a, "Reset Permissions", new Action() { public void run() {
                forgetPermissions(host);
                toast("Permissions reset");
            } });
            add(n, a, "Clear This Site's Data", new Action() { public void run() { clearSite(t); } });
        }
        add(n, a, "Close", new Action() { public void run() { } });
        sheet(info.toString(), n, a);
    }

    void clearSite(Tab t) {
        CookieManager m = CookieManager.getInstance();
        String cookies = m.getCookie(t.url);
        Uri u = Uri.parse(t.url);
        String host = u.getHost();
        if (cookies != null && host != null) {
            for (String c : cookies.split(";")) {
                int eq = c.indexOf('=');
                String name = (eq < 0 ? c : c.substring(0, eq)).trim();
                String gone = name + "=; Max-Age=0; Path=/" + (name.startsWith("__") ? "; Secure" : "");
                m.setCookie(t.url, gone);
                for (String d = host; d.indexOf('.') > 0; d = d.substring(d.indexOf('.') + 1))
                    m.setCookie(t.url, gone + "; Domain=" + d);
            }
        }
        WebStorage.getInstance().deleteOrigin(u.getScheme() + "://" + u.getEncodedAuthority());
        t.web.evaluateJavascript("try{localStorage.clear();sessionStorage.clear()}catch(e){}", null);
        t.web.reload();
        toast("Site data cleared");
    }

    void applySite(Tab t, WebView w, String url) {
        String host = Url.host(url);
        boolean desktop = store.flagged("desktop", host);
        if (desktop != t.desktop) setDesktop(t, w, desktop);
    }

    void setDesktop(Tab t, WebView w, boolean on) {
        t.desktop = on;
        String ua = WebSettings.getDefaultUserAgent(this).replace("; wv", "").replace("Version/4.0 ", "");
        if (on) ua = ua.replaceFirst("\\([^)]*\\)", "(X11; Linux x86_64)").replace(" Mobile", "");
        w.getSettings().setUserAgentString(ua);
    }

    // ---------------------------------------------------------------- settings

    static final String[] THEMES = {"Dark", "Light", "System"};

    // ---------------------------------------------------------------- tabs: history, close all, private

    void tabHistory() {
        if (cur == null || cur.web == null) return;
        android.webkit.WebBackForwardList list = cur.web.copyBackForwardList();
        final WebView w = cur.web;
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        for (int i = list.getSize() - 1; i >= 0 && n.size() < 15; i--) {
            final int step = i - list.getCurrentIndex();
            String title = list.getItemAtIndex(i).getTitle();
            if (title == null || title.length() == 0) title = Url.host(list.getItemAtIndex(i).getUrl());
            if (title.length() > 34) title = title.substring(0, 33) + "\u2026";
            add(n, a, (step == 0 ? "\u2022 " : "") + title, new Action() { public void run() { w.goBackOrForward(step); } });
        }
        if (!n.isEmpty()) sheet("This tab's history", n, a);
    }

    void tabMenu(final Tab t) {
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        final int i = tabs.indexOf(t);
        if (i > 0) add(n, a, "Move Earlier", new Action() { public void run() { move(t, -1); } });
        if (i < tabs.size() - 1) add(n, a, "Move Later", new Action() { public void run() { move(t, 1); } });
        if (t.web != null) add(n, a, t.muted ? "Unmute" : "Mute", new Action() { public void run() {
            t.muted = !t.muted;
            applyMute(t);
            drawOverview();
        } });
        if (t.url != null) add(n, a, "Duplicate", new Action() { public void run() {
            hideOverview();
            newTab(t.url, t.priv);
        } });
        if (tabs.size() > 1) add(n, a, "Close Other Tabs", new Action() { public void run() {
            select(t);
            for (Tab other : new ArrayList<Tab>(tabs)) if (other != t) close(other);
            drawOverview();
        } });
        sheet(t.url == null ? "Start Page" : Url.host(t.url), n, a);
    }

    void move(Tab t, int by) {
        int i = tabs.indexOf(t);
        tabs.remove(i);
        tabs.add(i + by, t);
        drawOverview();
    }

    /** WebView has no mute switch, so media elements are muted from the page. */
    void applyMute(Tab t) {
        if (t.web == null) return;
        t.web.evaluateJavascript("(function(on){clearInterval(window.__leharMute);function set(){"
                + "document.querySelectorAll('video,audio').forEach(function(m){m.muted=on})}"
                + "set();if(on)window.__leharMute=setInterval(set,500)})(" + t.muted + ")", null);
    }

    void closeAll() {
        final List<String[]> saved = new ArrayList<String[]>();
        for (Tab t : tabs) if (t.url != null) saved.add(new String[]{t.url, t.title});
        for (Tab t : new ArrayList<Tab>(tabs)) if (t != cur) close(t);
        close(cur);
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        add(n, a, "Undo", new Action() { public void run() {
            for (String[] s : saved) {
                Tab t = new Tab();
                t.url = s[0];
                t.title = s[1];
                tabs.add(t);
            }
            if (!saved.isEmpty()) select(tabs.get(tabs.size() - 1));
        } });
        add(n, a, "OK", new Action() { public void run() { } });
        sheet("All tabs closed", n, a);
    }

    void openPrivate(String url) {
        if (Build.VERSION.SDK_INT < 28) { toast("Private browsing needs Android 9 or newer"); return; }
        Intent i = new Intent(this, PrivateActivity.class);
        if (url != null) i.setAction(Intent.ACTION_VIEW).setData(Uri.parse(url));
        startActivity(i);
    }

    void wipeWeb() {
        if (privateMode() && !PrivateActivity.separated) return;
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
        WebStorage.getInstance().deleteAllData();
        WebView w = new WebView(this);
        w.clearCache(true);
        w.clearFormData();
        w.destroy();
    }

    void exitPrivate() {
        for (Tab t : tabs) if (t.web != null) {
            ViewGroup parent = (ViewGroup) t.web.getParent();
            if (parent != null) parent.removeView(t.web);
            t.web.destroy();
            t.web = null;
        }
        wipeWeb();
        finishAndRemoveTask();
    }

    // ---------------------------------------------------------------- page tools

    void copyText(String s) {
        ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                .setPrimaryClip(android.content.ClipData.newPlainText("link", s));
        toast("Copied");
    }

    void pauseMedia(WebView w) {
        w.evaluateJavascript("document.querySelectorAll('video,audio').forEach(function(m){m.pause()})", null);
    }

    void addShortcut(Tab t) {
        try {
            Class<?> manager = Class.forName("android.content.pm.ShortcutManager");
            Class<?> info = Class.forName("android.content.pm.ShortcutInfo");
            Class<?> builder = Class.forName("android.content.pm.ShortcutInfo$Builder");
            Object b = builder.getConstructor(android.content.Context.class, String.class).newInstance(this, t.url);
            builder.getMethod("setShortLabel", CharSequence.class)
                    .invoke(b, t.title.length() > 0 ? t.title : Url.host(t.url));
            builder.getMethod("setIntent", Intent.class).invoke(b,
                    new Intent(Intent.ACTION_VIEW, Uri.parse(t.url), this, MainActivity.class));
            builder.getMethod("setIcon", android.graphics.drawable.Icon.class)
                    .invoke(b, android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher));
            Object made = builder.getMethod("build").invoke(b);
            manager.getMethod("requestPinShortcut", info, android.content.IntentSender.class)
                    .invoke(getSystemService("shortcut"), made, null);
        } catch (Exception e) {
            toast("Your launcher doesn't support shortcuts");
        }
    }

    void print(Tab t) {
        android.print.PrintManager m = (android.print.PrintManager) getSystemService(PRINT_SERVICE);
        String name = t.title.length() > 0 ? t.title : Url.host(t.url);
        m.print(name, t.web.createPrintDocumentAdapter(name), null);
    }

    void readAloud() {
        final WebView w = cur.web;
        w.evaluateJavascript("document.body?document.body.innerText:''", new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                final String words;
                try {
                    words = new JSONArray("[" + v + "]").getString(0).trim();
                } catch (org.json.JSONException e) { return; }
                if (words.length() == 0) { toast("Nothing to read on this page"); return; }
                stopReading();
                speaker = new android.speech.tts.TextToSpeech(MainActivity.this,
                        new android.speech.tts.TextToSpeech.OnInitListener() {
                    public void onInit(int status) {
                        if (speaker == null) return;
                        if (status != android.speech.tts.TextToSpeech.SUCCESS) {
                            stopReading();
                            toast("Text-to-speech isn't available");
                            return;
                        }
                        for (int i = 0; i < words.length() && i < 60000; i += 3500)
                            speaker.speak(words.substring(i, Math.min(words.length(), i + 3500)),
                                    android.speech.tts.TextToSpeech.QUEUE_ADD, null, "p" + i);
                    }
                });
            }
        });
    }

    void stopReading() {
        if (speaker == null) return;
        speaker.stop();
        speaker.shutdown();
        speaker = null;
    }

    final android.util.LruCache<String, Bitmap> photos = new android.util.LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    // ---------------------------------------------------------------- site icons

    java.io.File iconFile(String url) {
        java.io.File dir = new java.io.File(getFilesDir(), "icons");
        dir.mkdirs();
        return new java.io.File(dir, Url.host(url).replaceAll("[^A-Za-z0-9.-]", "_") + ".png");
    }

    /** A dark tile for icons drawn in white on nothing, a white one for the rest. */
    static int tileColor(Bitmap b) {
        int light = 0, solid = 0, clear = 0;
        int stepX = Math.max(1, b.getWidth() / 24), stepY = Math.max(1, b.getHeight() / 24);
        for (int y = 0; y < b.getHeight(); y += stepY)
            for (int x = 0; x < b.getWidth(); x += stepX) {
                int c = b.getPixel(x, y);
                if (Color.alpha(c) < 128) { clear++; continue; }
                solid++;
                if (0.3 * Color.red(c) + 0.59 * Color.green(c) + 0.11 * Color.blue(c) > 210) light++;
            }
        return clear > 0 && solid > 0 && light * 10 > solid * 8 ? 0xFF2C2C2E : Color.WHITE;
    }

    /** Keeps the biggest icon seen for each site. */
    void saveIcon(String page, Bitmap icon) {
        if (page == null || !page.startsWith("http")) return;
        java.io.File f = iconFile(page);
        android.graphics.BitmapFactory.Options old = new android.graphics.BitmapFactory.Options();
        old.inJustDecodeBounds = true;
        if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.getPath(), old);
        if (old.outWidth >= icon.getWidth()) return;
        try {
            java.io.FileOutputStream out = new java.io.FileOutputStream(f);
            icon.compress(Bitmap.CompressFormat.PNG, 100, out);
            out.close();
        } catch (java.io.IOException ignored) { }
    }

    void fetchIcon(final String page, final String url) {
        if (url == null || !url.startsWith("http")) return;
        new Thread() {
            @Override public void run() {
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(10000);
                    java.io.InputStream in = c.getInputStream();
                    java.io.ByteArrayOutputStream data = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    for (int n = in.read(buf); n >= 0 && data.size() <= 500000; n = in.read(buf)) data.write(buf, 0, n);
                    in.close();
                    if (data.size() > 500000) return;
                    android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    android.graphics.BitmapFactory.decodeByteArray(data.toByteArray(), 0, data.size(), o);
                    if (o.outWidth <= 0 || o.outWidth > 1024 || o.outHeight > 1024) return;
                    final Bitmap b = android.graphics.BitmapFactory.decodeByteArray(data.toByteArray(), 0, data.size());
                    if (b != null) runOnUiThread(new Runnable() { public void run() { saveIcon(page, b); } });
                } catch (Exception ignored) { }
            }
        }.start();
    }

    // ---------------------------------------------------------------- offline pages

    java.io.File offlineFile(String url) {
        java.io.File dir = new java.io.File(getFilesDir(), "offline");
        dir.mkdirs();
        return new java.io.File(dir, Integer.toHexString(url.hashCode()) + ".mht");
    }

    void saveOffline(final Tab t) {
        final String url = t.url, title = t.title;
        t.web.saveWebArchive(offlineFile(url).getPath(), false, new ValueCallback<String>() {
            public void onReceiveValue(String saved) {
                if (saved == null) { toast("Couldn't save this page"); return; }
                store.add(Store.OFFLINE, title, url);
                toast("Saved. Find it in Library > Offline");
            }
        });
    }

    void openOffline(Store.Item it) {
        java.io.File f = offlineFile(it.url);
        if (!f.exists()) { toast("The saved copy is missing"); return; }
        if (cur.web == null) {
            cur.web = createWeb(cur);
            webHolder.addView(cur.web, fill());
        }
        cur.web.getSettings().setAllowFileAccess(true);
        load(Uri.fromFile(f).toString());
    }

    // ---------------------------------------------------------------- bookmarks

    void bookmark(final String key, final Tab t) {
        if (!store.has(key, t.url)) {
            store.add(key, t.title, t.url);
            toast(key.equals(Store.FAV) ? "Added to Favourites" : "Added to Reading List");
            return;
        }
        List<String> n = new ArrayList<String>();
        List<Action> a = new ArrayList<Action>();
        add(n, a, "Edit", new Action() { public void run() {
            for (Store.Item i : store.list(key)) if (i.url.equals(t.url)) { edit(key, i); break; }
        } });
        add(n, a, "OK", new Action() { public void run() { } });
        sheet("Already saved", n, a);
    }

    void edit(final String key, final Store.Item item) {
        LinearLayout box = column();
        box.setPadding(dp(22), dp(16), dp(22), dp(10));
        box.addView(label("Edit Bookmark", 13, sub));
        final EditText name = field(item.title, "Name");
        final EditText address = field(item.url, "Address");
        box.addView(name);
        box.addView(address);
        box.addView(button("Save", new Action() { public void run() {
            String u = address.getText().toString().trim();
            if (u.length() == 0) { toast("Address can't be empty"); return; }
            u = Url.fromInput(u, SEARCH[store.cfg.getInt("engine", 0)]);
            List<Store.Item> all = store.list(key);
            for (int i = 0; i < all.size(); i++)
                if (all.get(i).url.equals(item.url)) {
                    Store.Item changed = new Store.Item(name.getText().toString(), u);
                    changed.at = all.get(i).at;
                    all.set(i, changed);
                }
            store.save(key, all);
            keyboard(name, false);
            closeSheet();
            if (library.getVisibility() == View.VISIBLE) showLibrary();
            refresh();
        } }), new LinearLayout.LayoutParams(-1, dp(48)));
        present(box);
    }

    EditText field(String value, String hint) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextColor(text);
        e.setHintTextColor(sub);
        return e;
    }

    void pick(Intent i, int code) {
        try {
            startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE), code);
        } catch (ActivityNotFoundException e) {
            toast("No file app found");
        }
    }

    void bookmarkFile(int req, Uri file) {
        try {
            if (req == EXPORT) {
                JSONObject all = new JSONObject();
                for (String key : new String[]{Store.FAV, Store.READ}) {
                    JSONArray a = new JSONArray();
                    for (Store.Item i : store.list(key)) a.put(new JSONObject().put("t", i.title).put("u", i.url));
                    all.put(key, a);
                }
                java.io.OutputStream out = getContentResolver().openOutputStream(file);
                out.write(all.toString(2).getBytes("UTF-8"));
                out.close();
                toast("Bookmarks exported");
                return;
            }
            java.io.InputStream in = getContentResolver().openInputStream(file);
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n = in.read(buf); n >= 0 && bytes.size() < 5000000; n = in.read(buf)) bytes.write(buf, 0, n);
            in.close();
            JSONObject all = new JSONObject(bytes.toString("UTF-8"));
            int added = 0;
            for (String key : new String[]{Store.FAV, Store.READ}) {
                JSONArray a = all.optJSONArray(key);
                for (int i = 0; a != null && i < a.length(); i++) {
                    String u = a.getJSONObject(i).optString("u");
                    if ((u.startsWith("https://") || u.startsWith("http://")) && !store.has(key, u)) {
                        store.add(key, a.getJSONObject(i).optString("t"), u);
                        added++;
                    }
                }
            }
            refresh();
            toast(added + " bookmarks imported");
        } catch (Exception e) {
            toast(req == EXPORT ? "Export failed" : "That isn't a Lehar bookmarks file");
        }
    }

    // ---------------------------------------------------------------- library

    /** Every row of choices in the app is this sliding glass bar. */
    void tabBar(LinearLayout into, String[] names, int[] icons, int selected, LiquidTabs.Picked picked) {
        boolean plain = true;
        for (String n : names) if (n.length() > 0) plain = false;
        float density = getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, plain ? LiquidTabs.slim(density) : LiquidTabs.height(density));
        into.setClipChildren(false);    // the lens may reach past the ends of the bar
        into.addView(new LiquidTabs(this, names, icons, selected, content.on, dark, screenBg, picked), lp);
    }

    // ---------------------------------------------------------------- crash report

    // ---------------------------------------------------------------- view helpers

    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    static FrameLayout.LayoutParams fill() { return new FrameLayout.LayoutParams(-1, -1); }
    LinearLayout.LayoutParams size(int w, int h) { return new LinearLayout.LayoutParams(dp(w), dp(h)); }
    GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }
    TextView label(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }
    TextView button(String s, Action a) {
        TextView t = label(s, 16, accent);
        t.setGravity(Gravity.CENTER);
        click(t, a);
        return t;
    }
    Glass circle(Glass.Backdrop source, int type, String name, Action a) {
        Glass g = barGlass(new Glass(this, source, 26, dark));
        g.addView(new Icon(this, type, text), fill());
        g.setContentDescription(name);
        click(g, a);
        return g;
    }
    void click(View v, final Action a) {
        v.setOnClickListener(new View.OnClickListener() {
            public void onClick(View view) { a.run(); }
        });
        Spring.press(v);
    }
    final Runnable hideToast = new Runnable() {
        public void run() { removeToast(); }
    };

    void removeToast() {
        if (toastPane != null) root.removeView(toastPane);
        toastPane = null;
    }

    void toast(String s) {
        root.removeCallbacks(hideToast);
        removeToast();
        toastPane = new Glass(this, content, 22, dark);
        toastPane.color(sheetColor());
        TextView t = label(s, 14, text);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(18), dp(12), dp(18), dp(12));
        toastPane.addView(t, new FrameLayout.LayoutParams(-2, -2));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.setMargins(dp(24), dp(14), dp(24), 0);
        root.addView(toastPane, lp);
        toastPane.setTranslationY(-dp(60));
        toastPane.animate().translationY(0).setInterpolator(Spring.SOFT).setDuration(420).start();
        redrawGlass();
        root.postDelayed(hideToast, 2400);
    }
}
