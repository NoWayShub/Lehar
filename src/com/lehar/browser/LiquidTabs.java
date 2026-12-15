package com.lehar.browser;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/**
 * The app's tab bar: a clear capsule whose selector can be tapped or slid with a finger.
 * While held, the selector swells into a pane of the same glass as the toolbar, which
 * magnifies and bends what is under it. Every row of choices in the app should use this.
 */
final class LiquidTabs extends FrameLayout {
    interface Picked { void at(int index); }

    private static final int BLUE = 0xFF2F9BFF;
    private final int ink;             // text and icons outside the selector
    private final boolean night;

    private final String[] names;
    private final Icon[] icons;
    private final Picked picked;
    private final float unit;           // one dp
    private final int slop;
    private final boolean real;         // can draw live glass
    private final Glass.Backdrop under;
    private final View face;
    private final Glass lens;
    private final RectF pill = new RectF();

    private int selected;
    private float at, trail, lifted;    // selector position in cells, its lagging end, 0..1 lens amount
    private float downX, downY;
    private boolean dragging;
    private ValueAnimator slide, swell;
    private Runnable deliver;

    LiquidTabs(Context c, String[] names, int[] types, int selected, boolean glass, boolean night, int back, Picked picked) {
        super(c);
        this.night = night;
        ink = night ? 0xFFFFFFFF : 0xFF1C1C1E;
        this.names = names;
        this.selected = selected;
        this.picked = picked;
        at = trail = selected;
        unit = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        real = glass && Build.VERSION.SDK_INT >= 31;
        icons = new Icon[names.length];
        int box = Math.round(40 * unit);
        for (int i = 0; i < names.length; i++) {
            icons[i] = new Icon(c, types[i], ink);
            icons[i].measure(MeasureSpec.makeMeasureSpec(box, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(box, MeasureSpec.EXACTLY));
            icons[i].layout(0, 0, box, box);
        }

        // the bar itself sits in its own layer, so the lens can look into it
        under = new Glass.Backdrop(c);
        under.on = real;
        under.direct = true;
        under.color = back;
        face = new Face(c);
        under.addView(face, new LayoutParams(-1, -1));
        addView(under, new LayoutParams(-1, -1));
        lens = new Glass(c, under, 40, night);
        lens.soft = 0.35f;              // nearly sharp: names stay readable through it
        lens.zoom = 1.14f;
        lens.band = 20;                 // bends the rim without swallowing the name in the middle
        lens.bend = 16;
        lens.split = 2.4f;
        lens.prism = true;
        lens.color(night ? 0x12FFFFFF : 0x10FFFFFF);
        lens.setVisibility(INVISIBLE);
        addView(lens, new LayoutParams(0, 0));

        setClipChildren(false);
        setClickable(true);
        setFocusable(true);
        describe();
    }

    /** Height to give the view: the bar itself plus room for the lens to swell. */
    static int height(float density) { return Math.round(78 * density); }

    private void describe() { setContentDescription(names[selected] + " tab selected"); }

    private float cell() { return (getWidth() - 8 * unit) / names.length; }

    private float centre(float position) { return 4 * unit + cell() * (position + 0.5f); }

    /** Moves the selector and the lens to where the numbers say, and redraws. */
    private void place() {
        float h = getHeight(), cell = cell(), k = Math.max(0, lifted);
        if (getWidth() == 0) return;
        trail += (at - trail) * 0.3f;
        boolean settling = Math.abs(at - trail) > 0.004f;
        float stretch = Math.min(cell * 0.28f, Math.abs(at - trail) * cell * 0.5f);
        float rest = h - 20 * unit;                 // height of the resting selector
        float tall = rest + (h - 2 * unit - rest) * k;
        float wide = cell + (Math.max(cell * 1.16f, (h - 2 * unit) * 1.3f) - cell) * k + stretch;
        float cx = centre(at) + (at > trail ? -stretch : stretch) / 2;
        pill.set(cx - wide / 2, (h - tall) / 2, cx + wide / 2, (h + tall) / 2);

        boolean show = real && k > 0.02f;
        lens.setVisibility(show ? VISIBLE : INVISIBLE);
        if (show) {
            lens.setAlpha(Math.min(1, k * 1.6f));
            lens.layout(Math.round(pill.left), Math.round(pill.top), Math.round(pill.right), Math.round(pill.bottom));
            lens.invalidate();
        }
        face.invalidate();
        under.invalidate();
        if (settling) postOnAnimation(new Runnable() { public void run() { place(); } });
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        place();
    }

    // ---------------------------------------------------------------- touch

    @Override public boolean onInterceptTouchEvent(MotionEvent e) { return true; }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (deliver != null) removeCallbacks(deliver);
                downX = x;
                downY = e.getY();
                dragging = false;
                swellTo(1);
                slideTo(under(x));
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(x - downX);
                if (!dragging && dx > slop && dx > Math.abs(e.getY() - downY)) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    if (slide != null) slide.cancel();
                }
                if (dragging) {
                    at = Math.max(0, Math.min(names.length - 1, (x - 4 * unit) / cell() - 0.5f));
                    place();
                }
                return true;
            case MotionEvent.ACTION_UP:
                choose(dragging ? Math.round(at) : under(x));
                return true;
            case MotionEvent.ACTION_CANCEL:     // the page started scrolling instead
                slideTo(selected);
                swellTo(0);
                return true;
            default:
                return true;
        }
    }

    private int under(float x) {
        return Math.max(0, Math.min(names.length - 1, (int) ((x - 4 * unit) / cell())));
    }

    private void choose(final int index) {
        dragging = false;
        slideTo(index);
        swellTo(0);
        if (index == selected) return;
        selected = index;
        describe();
        // let the selector land before the screen behind is rebuilt
        deliver = new Runnable() { public void run() { picked.at(index); } };
        postDelayed(deliver, 270);
    }

    private void slideTo(float target) {
        if (slide != null) slide.cancel();
        slide = ValueAnimator.ofFloat(at, target);
        slide.setDuration(250);
        slide.setInterpolator(Spring.SOFT);
        slide.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                at = (Float) a.getAnimatedValue();
                place();
            }
        });
        slide.start();
    }

    private void swellTo(float target) {
        if (swell != null) swell.cancel();
        swell = ValueAnimator.ofFloat(lifted, target);
        swell.setDuration(target > 0 ? 240 : 180);
        swell.setStartDelay(target > 0 ? 0 : 80);    // a tap still shows the glass travel
        swell.setInterpolator(target > 0 ? Spring.BOUNCY : Spring.SOFT);
        swell.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                lifted = (Float) a.getAnimatedValue();
                place();
            }
        });
        swell.start();
    }

    // ---------------------------------------------------------------- the bar

    /** The capsule, the resting selector, the icons and names. */
    private final class Face extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint word = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();

        Face(Context c) {
            super(c);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(unit);
            word.setTextAlign(Paint.Align.CENTER);
            word.setTextSize(11 * c.getResources().getDisplayMetrics().scaledDensity);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), k = Math.max(0, Math.min(1, lifted));
            RectF track = new RectF(unit, 7 * unit, w - unit, h - 7 * unit);
            float round = track.height() / 2;
            // the same clear pane and lit rim as the toolbar; its shade never changes
            fill.setColor(night ? 0x14FFFFFF : 0x0F000000);
            c.drawRoundRect(track, round, round, fill);
            line.setShader(new LinearGradient(track.left, track.top, track.left + track.width() * 0.35f, track.bottom,
                    night ? new int[]{0x70FFFFFF, 0x14FFFFFF, 0x70FFFFFF} : new int[]{0x38000000, 0x0C000000, 0x38000000}, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(track, round, round, line);
            line.setShader(null);

            // the resting selector gives way to the glass as it lifts
            float r = pill.height() / 2;
            int shade = real ? Math.round(0x30 * (1 - k)) : 0x30;
            fill.setColor(night ? shade << 24 | 0xFFFFFF : (shade * 2 / 3) << 24);
            c.drawRoundRect(pill, r, r, fill);

            // white outside the selector, blue inside it, split exactly at its edge
            shape.reset();
            shape.addRoundRect(pill, r, r, Path.Direction.CW);
            c.save();
            c.clipPath(shape, Region.Op.DIFFERENCE);
            contents(c, ink, false);
            c.restore();
            c.save();
            c.clipPath(shape);
            contents(c, BLUE, true);
            c.restore();
        }

        private void contents(Canvas c, int colour, boolean bold) {
            float middle = getHeight() / 2f;
            word.setColor(colour);
            word.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            float size = word.getTextSize(), room = cell() - 4 * unit;
            for (int i = 0; i < names.length; i++) {
                float x = centre(i);
                icons[i].tone(colour);
                c.save();
                c.translate(x - icons[i].getWidth() / 2f, middle - 9 * unit - icons[i].getHeight() / 2f);
                icons[i].draw(c);
                c.restore();
                float need = word.measureText(names[i]);
                if (need > room) word.setTextSize(size * room / need);
                c.drawText(names[i], x, middle + 18 * unit, word);
                word.setTextSize(size);
            }
        }
    }
}
