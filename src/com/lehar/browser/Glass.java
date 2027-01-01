package com.lehar.browser;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

/**
 * Native version of the "glass surface" look (refracting rim, colour fringe, frost).
 * Android 13+: blur + refraction shader. Android 12: blur. Older: translucent panel.
 * The newer APIs are reached by reflection because the build SDK is API 23.
 */
final class Glass extends FrameLayout {
    static final String SHADER =
          "uniform shader img;\n"
        + "uniform float2 size;\n"
        + "uniform float radius;\n"
        + "uniform float band;\n"    // width of the bending rim
        + "uniform float bend;\n"    // strongest shift in pixels
        + "uniform float split;\n"   // how far the colours part; 1 for the toolbar
        + "float sd(float2 p) {\n"
        + "  float2 q = abs(p - size * 0.5) - size * 0.5 + radius;\n"
        + "  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;\n"
        + "}\n"
        + "half4 main(float2 p) {\n"
        + "  float d = sd(p);\n"
        + "  float2 n = float2(sd(p + float2(1, 0)) - sd(p - float2(1, 0)),\n"
        + "                    sd(p + float2(0, 1)) - sd(p - float2(0, 1)));\n"
        + "  n = n / max(length(n), 0.001);\n"
        + "  float t = clamp(1.0 + d / band, 0.0, 1.0);\n"
        + "  float2 o = -n * t * t * bend;\n"
        // per-channel strength mirrors distortionScale -180 with offsets 0 / 10 / 20
        + "  half4 r = img.eval(p + o);\n"
        + "  half4 g = img.eval(p + o * (1.0 - 0.056 * split));\n"
        + "  half4 b = img.eval(p + o * (1.0 - 0.111 * split));\n"
        + "  return half4(r.r, g.g, b.b, g.a);\n"
        + "}\n";

    /**
     * Everything behind the glass. The page is drawn on screen normally; the glass works from a
     * small software snapshot of it. The live WebView is never drawn a second time on the GPU,
     * because that can crash the WebView.
     */
    static final class Backdrop extends FrameLayout {
        static final float SCALE = 0.4f;
        Bitmap shot;
        /**
         * Live mode: the content is rendered once per frame into a GPU layer, and both the screen
         * and the glass panes read that layer, so the WebView is never drawn a second time.
         */
        boolean direct;
        Object node;
        boolean on, moving, whole;
        long stamp;
        int color;
        final java.util.ArrayList<Glass> panes = new java.util.ArrayList<Glass>();

        void redrawPanes() {
            for (Glass g : panes) g.invalidate();
        }
        private final Runnable take = new Runnable() {
            public void run() {
                moving = false;
                int w = Math.round(getWidth() * SCALE), h = Math.round(getHeight() * SCALE);
                if (!on || Build.VERSION.SDK_INT < 31 || w <= 0 || h <= 0) return;
                try {
                    if (shot == null || shot.getWidth() != w || shot.getHeight() != h)
                        shot = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
                    Canvas c = new Canvas(shot);
                    c.drawColor(color);
                    c.scale(SCALE, SCALE);
                    // Only the strip under the toolbar is needed, unless a tall sheet is open.
                    float strip = 190 * getResources().getDisplayMetrics().density;
                    if (!whole) c.clipRect(0, getHeight() - strip, getWidth(), getHeight());
                    draw(c);
                } catch (RuntimeException e) {
                    on = false;
                } catch (OutOfMemoryError e) {
                    on = false;
                }
                stamp = SystemClock.uptimeMillis();
                redrawPanes();
            }
        };

        Backdrop(Context c) { super(c); }

        @Override protected void dispatchDraw(Canvas canvas) {
            if (!on || !direct || Build.VERSION.SDK_INT < 31 || !canvas.isHardwareAccelerated()) {
                super.dispatchDraw(canvas);
                return;
            }
            try {
                if (node == null) {
                    node = newNode("backdrop");
                    call(node, "setUseCompositingLayer", new Class<?>[]{boolean.class, Paint.class}, true, null);
                }
                call(node, "setPosition", ints(), 0, 0, getWidth(), getHeight());
                Canvas rec = (Canvas) call(node, "beginRecording", new Class<?>[0]);
                try {
                    rec.drawColor(color);
                    super.dispatchDraw(rec);
                } finally {
                    call(node, "endRecording", new Class<?>[0]);
                }
                drawNode(canvas, node);
            } catch (Exception e) {
                direct = false;
                super.dispatchDraw(canvas);
            }
        }

        /** Ask for a fresh snapshot once things have been still for a moment. */
        void request() {
            if (!on) return;
            if (direct) {
                redrawPanes();
                return;
            }
            removeCallbacks(take);
            postDelayed(take, 220);
        }

        /** While scrolling, panes stay plain and see-through: no snapshot work at all. */
        void scrolled() {
            if (!on) return;
            if (direct) {
                // Redraw the panes with the scroll so they refract the current frame.
                redrawPanes();
                return;
            }
            if (!moving) {
                moving = true;
                redrawPanes();
            }
            request();
        }
    }

    private final Backdrop source;
    private final float radiusDp, density;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final int[] mine = new int[2], theirs = new int[2], last = new int[4];
    private int tint;
    private boolean dark;
    private Object node, effect, shader;
    float soft = 2.5f;          // blur in dp
    float zoom = 1;             // magnification of what is behind
    float band = 26, bend = 24; // bending rim, in dp
    float split = 1;            // colour fringe strength
    boolean prism;              // coloured light in the rim
    float rimK = 1;             // strength of the lit rim, 0..1
    private int effectW, effectH;

    private final ViewTreeObserver.OnPreDrawListener watch = new ViewTreeObserver.OnPreDrawListener() {
        public boolean onPreDraw() {
            // Redraw only when this pane has moved relative to what is behind it.
            if (source != null && isShown()) {
                getLocationInWindow(mine);
                source.getLocationInWindow(theirs);
                int x = mine[0] - theirs[0], y = mine[1] - theirs[1];
                if (x != last[0] || y != last[1] || getWidth() != last[2] || getHeight() != last[3]) {
                    last[0] = x; last[1] = y; last[2] = getWidth(); last[3] = getHeight();
                    invalidate();
                }
            }
            return true;
        }
    };

    /** @param source what to refract, or null for a plain translucent pane */
    Glass(Context c, Backdrop source, float radiusDp, boolean dark) {
        super(c);
        this.source = source;
        this.radiusDp = radiusDp;
        this.dark = dark;
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(density);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius(v.getHeight()));
                o.setAlpha(0.35f);
            }
        });
        setClipToOutline(true);
        setElevation(4 * density);
        frost();
        color(dark ? 0x806E6E73 : 0x88E5E5EA);   // every pane starts as the same frosted grey
    }

    private float radius(int h) { return Math.min(radiusDp * density, h / 2f); }

    /** backgroundOpacity of the web component. */
    void tint(float opacity) {
        tint = ((int) (opacity * 255) << 24) | (dark ? 0x000000 : 0xFFFFFF);
        invalidate();
    }

    void color(int argb) { tint = argb; invalidate(); }

    /** The look of a frosted bar: strong blur, a calm rim and hardly any bending. */
    void frost() {
        soft = 12; bend = 12; band = 16; split = 0.5f; rimK = 0.8f;
        effect = null;
        invalidate();
    }

    private static int fade(int c, float k) { return ((int) ((c >>> 24) * k) << 24) | (c & 0xFFFFFF); }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (source != null) source.panes.add(this);
        getViewTreeObserver().addOnPreDrawListener(watch);
    }

    @Override protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnPreDrawListener(watch);
        super.onDetachedFromWindow();
        if (source != null) source.panes.remove(this);
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float r = radius(h);
        rect.set(0, 0, w, h);
        boolean live = false;
        if (source != null && source.on && (source.direct ? source.node != null : source.shot != null && !source.moving) && canvas.isHardwareAccelerated()
                && Build.VERSION.SDK_INT >= 31) {
            try {
                if (node == null) node = newNode("glass");
                call(node, "setPosition", ints(), 0, 0, w, h);
                if (effect == null || effectW != w || effectH != h) {
                    effect = buildEffect(w, h, r);
                    effectW = w;
                    effectH = h;
                    call(node, "setRenderEffect", new Class<?>[]{Class.forName("android.graphics.RenderEffect")}, effect);
                }
                getLocationInWindow(mine);
                source.getLocationInWindow(theirs);
                Canvas rec = (Canvas) call(node, "beginRecording", new Class<?>[0]);
                try {
                    rec.drawColor(source.color);
                    rec.scale(zoom, zoom, w / 2f, h / 2f);
                    rec.translate(theirs[0] - mine[0], theirs[1] - mine[1]);
                    if (source.direct) {
                        drawNode(rec, source.node);
                    } else {
                        rec.scale(1 / Backdrop.SCALE, 1 / Backdrop.SCALE);
                        rec.drawBitmap(source.shot, 0, 0, smooth);
                    }
                } finally {
                    call(node, "endRecording", new Class<?>[0]);
                }
                drawNode(canvas, node);
                live = true;
            } catch (Exception e) {
                source.on = false;
            }
        }
        // Without a live backdrop the pane has to be nearly solid to stay readable.
        int plain = source != null && source.on && source.moving ? (dark ? 0xCC2C2C2E : 0xCCFFFFFF)
                : (dark ? 0xF02C2C2E : 0xF2FFFFFF);
        fill.setColor(live ? tint : plain);
        canvas.drawRoundRect(rect, r, r, fill);
        if (live && !source.direct) {
            // Fade from the plain pane into the glass, so the change is not a flash.
            float k = 1 - (SystemClock.uptimeMillis() - source.stamp) / 180f;
            if (k > 0) {
                fill.setColor((plain & 0x00FFFFFF) | ((int) ((plain >>> 24) * Math.min(1, k)) << 24));
                canvas.drawRoundRect(rect, r, r, fill);
                postInvalidateOnAnimation();
            }
        }
        int hi = fade(dark ? 0x70FFFFFF : 0xE0FFFFFF, rimK), lo = fade(dark ? 0x14FFFFFF : 0x22000000, rimK);
        rim.setShader(new LinearGradient(0, 0, w * 0.35f, h, new int[]{hi, lo, hi}, null, Shader.TileMode.CLAMP));
        rect.inset(density / 2, density / 2);
        canvas.drawRoundRect(rect, r, r, rim);
        if (prism) {
            rim.setShader(new SweepGradient(w / 2f, h / 2f, new int[]{0x0033E0FF, 0x9933E0FF, 0x66B9FF7A, 0x00FFFFFF,
                    0x99FF5A8A, 0x66FFC24D, 0x00FFFFFF, 0x0033E0FF}, null));
            rim.setStrokeWidth(1.8f * density);
            canvas.drawRoundRect(rect, r, r, rim);
            rim.setStrokeWidth(density);
        }
    }

    private Object buildEffect(int w, int h, float r) throws Exception {
        Class<?> fx = Class.forName("android.graphics.RenderEffect");
        float soft = this.soft * density;
        Object blur = fx.getMethod("createBlurEffect", float.class, float.class, Shader.TileMode.class)
                .invoke(null, soft, soft, Shader.TileMode.CLAMP);
        if (Build.VERSION.SDK_INT < 33) return blur;
        Class<?> rs = Class.forName("android.graphics.RuntimeShader");
        if (shader == null) shader = rs.getConstructor(String.class).newInstance(SHADER);
        Object s = shader;
        float side = Math.min(w, h);
        rs.getMethod("setFloatUniform", String.class, float.class, float.class).invoke(s, "size", (float) w, (float) h);
        set(rs, s, "radius", r);
        set(rs, s, "band", Math.min(side * 0.45f, band * density));
        set(rs, s, "bend", Math.min(side * 0.4f, bend * density));
        set(rs, s, "split", split);
        Object lens = fx.getMethod("createRuntimeShaderEffect", rs, String.class).invoke(null, s, "img");
        return fx.getMethod("createChainEffect", fx, fx).invoke(null, lens, blur);
    }

    private static void set(Class<?> rs, Object s, String name, float v) throws Exception {
        rs.getMethod("setFloatUniform", String.class, float.class).invoke(s, name, v);
    }

    private static Class<?>[] ints() { return new Class<?>[]{int.class, int.class, int.class, int.class}; }

    private static Object newNode(String name) throws Exception {
        return Class.forName("android.graphics.RenderNode").getConstructor(String.class).newInstance(name);
    }

    private static Object call(Object o, String name, Class<?>[] types, Object... args) throws Exception {
        return o.getClass().getMethod(name, types).invoke(o, args);
    }

    private static void drawNode(Canvas c, Object node) throws Exception {
        Canvas.class.getMethod("drawRenderNode", Class.forName("android.graphics.RenderNode")).invoke(c, node);
    }
}
