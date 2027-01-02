package com.lehar.browser;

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
 * The app's tab bar, modelled on the iOS 26 one: a glass track with a selector that is
 * pressed, carried and thrown with a finger.
 *
 *  - Touch: the selector lifts into a larger, clearer glass lens that magnifies what is under it.
 *  - Drag: it follows the finger, stretches with speed, and resists (rubber band) past either end.
 *  - Release: it springs to the nearest tab, carrying the speed of the throw.
 *
 * Every row of choices in the app should use this.
 */
final class LiquidTabs extends FrameLayout {
    interface Picked { void at(int index); }

    // spring of the selector's position (cells) and of its lift (0..1)
    // Springs. With Reduce Motion (animations off in system settings) they are stiff and fully damped, so the selector just snaps.
    private final float K, C, PK, PC;

    private final boolean night, bright, iconOnly, textOnly;
    private final int outside, inside;      // colour of icons and names outside / inside the selector
    private final String[] names;
    private final Icon[] icons;
    private final Picked picked;
    private final float unit;
    private final int slop;
    private final boolean real;             // can draw live glass
    private final Glass.Backdrop under;
    private final View face, rim;
    private final Glass lens;
    private final RectF pill = new RectF();

    private int selected, target, owed = -1;
    private float pos, vel;                 // selector position in cells, and its speed in cells/s
    private float press, pressVel;          // lift of the selector, 0..1
    private boolean held, dragging, running;
    private float downX, downY, grab, lastPos, dragVel;
    private long lastNs, lastMove;

    LiquidTabs(Context c, String[] names, int[] types, int selected, boolean glass, boolean night, int back, Picked picked) {
        this(c, names, types, selected, glass, night, back, false, picked);
    }

    /**
     * @param types  one Icon type per name, or null for a row of names only
     * @param bright the selector is a light pane with dark text (the tab switcher); otherwise it is dark
     */
    LiquidTabs(Context c, String[] names, int[] types, int selected, boolean glass, boolean night, int back,
               boolean bright, Picked picked) {
        super(c);
        this.night = night;
        this.bright = bright;
        this.names = names;
        this.selected = this.target = selected;
        this.picked = picked;
        pos = selected;
        unit = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        boolean calm = android.provider.Settings.Global.getFloat(c.getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        K = calm ? 6000 : 380;
        C = 2 * (calm ? 1.2f : 0.72f) * (float) Math.sqrt(K);
        PK = calm ? 6000 : 720;
        PC = 2 * (calm ? 1.2f : 0.82f) * (float) Math.sqrt(PK);
        real = glass && Build.VERSION.SDK_INT >= 31;
        boolean none = true;
        for (String n : names) if (n.length() > 0) none = false;
        iconOnly = none;
        textOnly = types == null;
        int ink = night ? 0xFFFFFFFF : 0xFF1C1C1E;
        if (bright) {
            outside = night ? 0xFF9A9AA0 : 0xFF8E8E93;
            inside = 0xFF1C1C1E;
        } else {
            outside = inside = ink;
        }
        icons = new Icon[names.length];
        if (!textOnly) {
            int box = Math.round(40 * unit);
            for (int i = 0; i < names.length; i++) {
                icons[i] = new Icon(c, types[i], ink);
                icons[i].measure(MeasureSpec.makeMeasureSpec(box, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(box, MeasureSpec.EXACTLY));
                icons[i].layout(0, 0, box, box);
            }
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
        lens.band = 16;                 // bends the rim without swallowing the middle
        lens.bend = 14;
        lens.split = 1.8f;
        lens.prism = false;
        lens.rimK = 0;                  // the highlight is drawn by Rim
        lens.color(bright ? (night ? 0x26FFFFFF : 0x30FFFFFF) : (night ? 0x10FFFFFF : 0x22FFFFFF));
        lens.setVisibility(INVISIBLE);
        addView(lens, new LayoutParams(0, 0));
        rim = new Rim(c);
        addView(rim, new LayoutParams(-1, -1));

        setClipChildren(false);
        setClickable(true);
        setFocusable(true);
        describe();
    }

    /** Height for a bar with icons over names. */
    static int height(float density) { return Math.round(78 * density); }

    /** The shorter bar used for rows of icons or names alone. */
    static int slim(float density) { return Math.round(64 * density); }

    /** Changes a name, for example the tab count. */
    void setName(int index, String name) {
        names[index] = name;
        face.invalidate();
        describe();
    }

    private void describe() {
        String n = names[selected].length() > 0 ? names[selected] : "Section " + (selected + 1);
        setContentDescription(n + " selected");
    }

    private float cell() { return (getWidth() - 8 * unit) / names.length; }

    private float centre(float position) { return 4 * unit + cell() * (position + 0.5f); }

    // ---------------------------------------------------------------- motion

    private void start() {
        if (running) return;
        running = true;
        lastNs = System.nanoTime();
        postOnAnimation(frame);
    }

    private final Runnable frame = new Runnable() {
        public void run() {
            long now = System.nanoTime();
            float dt = Math.min(0.032f, (now - lastNs) / 1e9f);
            lastNs = now;
            step(dt);
            place();
            if (settledForDelivery() && owed >= 0) {
                final int at = owed;
                owed = -1;
                post(new Runnable() { public void run() { picked.at(at); } });
            }
            if (alive()) postOnAnimation(this);
            else running = false;
        }
    };

    private void step(float dt) {
        int n = Math.max(1, Math.round(dt * 240));
        float s = dt / n;
        for (int i = 0; i < n; i++) {
            if (!dragging) {
                vel += (-K * (pos - target) - C * vel) * s;
                pos += vel * s;
            }
            float lift = held || Math.abs(pos - target) > 0.04f ? 1 : 0;   // stays lifted while it travels
            pressVel += (-PK * (press - lift) - PC * pressVel) * s;
            press += pressVel * s;
        }
        if (press < 0) { press = 0; pressVel = 0; }
    }

    private boolean alive() {
        if (dragging) return true;
        boolean sliding = Math.abs(pos - target) > 0.002f || Math.abs(vel) > 0.02f;
        float lift = held ? 1 : 0;
        boolean lifting = Math.abs(press - lift) > 0.004f || Math.abs(pressVel) > 0.05f;
        return sliding || lifting;
    }

    /** The screen behind is rebuilt only once the selector has landed, so the move is never cut short. */
    private boolean settledForDelivery() {
        return !dragging && !held && Math.abs(pos - target) < 0.03f && Math.abs(vel) < 0.6f && press < 0.06f;
    }

    private final Runnable late = new Runnable() {
        public void run() {
            if (owed >= 0) {
                int at = owed;
                owed = -1;
                picked.at(at);
            }
        }
    };

    private void choose(int index) {
        held = false;
        dragging = false;
        target = index;
        if (index != selected) {
            selected = index;
            owed = index;
            describe();
            removeCallbacks(late);
            postDelayed(late, 750);        // in case the animation is stopped early
        }
        start();
    }

    /** Position of the selector for a finger at raw cell position; past either end it resists. */
    private float resist(float raw) {
        float hi = names.length - 1;
        if (raw < 0) { float d = -raw; return -d * 0.4f / (1 + d * 0.7f); }
        if (raw > hi) { float d = raw - hi; return hi + d * 0.4f / (1 + d * 0.7f); }
        return raw;
    }

    /** Lays out the selector and the lens for the current numbers, and redraws. */
    private void place() {
        float w = getWidth(), h = getHeight();
        if (w == 0) return;
        float cell = cell(), k = Math.max(0, Math.min(1.12f, press));
        float speed = Math.min(0.32f, Math.abs(vel) * 0.05f);      // stretch along the direction of travel
        float restH = h - 14 * unit - 8 * unit, restW = cell - 6 * unit;
        float tall = Math.min(h - 2 * unit, restH * (1 + 0.32f * k) * (1 - speed * 0.3f));
        float wide = Math.min(w - 2 * unit, restW * (1 + 0.2f * k) * (1 + speed));
        float cx = centre(pos);
        float left = Math.max(unit, Math.min(w - unit - wide, cx - wide / 2));
        pill.set(left, (h - tall) / 2, left + wide, (h + tall) / 2);

        boolean show = real && k > 0.02f;
        lens.setVisibility(show ? VISIBLE : INVISIBLE);
        if (show) {
            lens.setAlpha(Math.min(1, k * 1.6f));
            lens.layout(Math.round(pill.left), Math.round(pill.top), Math.round(pill.right), Math.round(pill.bottom));
            lens.invalidate();
        }
        face.invalidate();
        rim.invalidate();
        under.invalidate();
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
                removeCallbacks(late);
                downX = x;
                downY = e.getY();
                dragging = false;
                held = true;
                if (Math.abs(x - centre(pos)) > cell() * 0.5f) target = under(x);   // tap elsewhere: glide there
                start();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(x - downX) > slop && Math.abs(x - downX) > Math.abs(e.getY() - downY)) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    grab = x - centre(pos);              // keep the selector under the finger, no jump
                    lastPos = pos;
                    lastMove = e.getEventTime();
                    dragVel = 0;
                    start();
                }
                if (dragging) {
                    float raw = (x - grab - 4 * unit) / cell() - 0.5f;
                    float next = resist(raw);
                    float dt = Math.max(1, e.getEventTime() - lastMove) / 1000f;
                    dragVel = 0.6f * dragVel + 0.4f * (next - lastPos) / dt;
                    lastPos = next;
                    lastMove = e.getEventTime();
                    pos = next;
                    vel = dragVel;
                    place();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    int index = Math.max(0, Math.min(names.length - 1, Math.round(pos + dragVel * 0.14f)));
                    vel = dragVel;                       // the throw carries into the spring
                    choose(index);
                } else {
                    choose(under(x));
                }
                return true;
            case MotionEvent.ACTION_CANCEL:              // the page started scrolling instead
                choose(selected);
                return true;
            default:
                return true;
        }
    }

    private int under(float x) {
        return Math.max(0, Math.min(names.length - 1, (int) ((x - 4 * unit) / cell())));
    }

    // ---------------------------------------------------------------- the bar

    /** The track, the resting selector, the icons and names. */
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
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), k = Math.max(0, Math.min(1, press));
            RectF track = new RectF(unit, 7 * unit, w - unit, h - 7 * unit);
            float round = track.height() / 2;
            fill.setColor(night ? 0xB32C2C2E : 0xE6FFFFFF);
            c.drawRoundRect(track, round, round, fill);
            line.setShader(new LinearGradient(track.left, track.top, track.left + track.width() * 0.35f, track.bottom,
                    night ? new int[]{0x2EFFFFFF, 0x0AFFFFFF, 0x2EFFFFFF} : new int[]{0x16000000, 0x06000000, 0x16000000}, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(track, round, round, line);
            line.setShader(null);

            // the resting selector gives way to the glass as it lifts
            float r = pill.height() / 2;
            int paint = bright ? (night ? 0xF0D8D8DC : 0xFFFFFFFF) : (night ? 0xFF000000 : 0xFFE3E3E8);
            int shade = real ? Math.round((paint >>> 24) * (1 - k)) : paint >>> 24;
            fill.setColor((shade << 24) | (paint & 0xFFFFFF));
            c.drawRoundRect(pill, r, r, fill);

            // one colour outside the selector, another inside it, split exactly at its edge
            shape.reset();
            shape.addRoundRect(pill, r, r, Path.Direction.CW);
            c.save();
            c.clipPath(shape, Region.Op.DIFFERENCE);
            contents(c, outside, false);
            c.restore();
            c.save();
            c.clipPath(shape);
            contents(c, inside, bright);
            c.restore();
        }

        private void contents(Canvas c, int colour, boolean bold) {
            float middle = getHeight() / 2f;
            word.setColor(colour);
            word.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            float scale = getResources().getDisplayMetrics().scaledDensity;
            float size = (textOnly ? 16 : 11) * scale, room = cell() - 8 * unit;
            word.setTextSize(size);
            for (int i = 0; i < names.length; i++) {
                float x = centre(i);
                if (!textOnly) {
                    icons[i].tone(colour);
                    c.save();
                    c.translate(x - icons[i].getWidth() / 2f, (iconOnly ? middle : middle - 9 * unit) - icons[i].getHeight() / 2f);
                    icons[i].draw(c);
                    c.restore();
                }
                if (iconOnly) continue;
                float need = word.measureText(names[i]);
                if (need > room) word.setTextSize(size * room / need);
                c.drawText(names[i], x, textOnly ? middle + size * 0.35f : middle + 18 * unit, word);
                word.setTextSize(size);
            }
        }
    }

    /** Light catching the edge of the lens: bright at two opposite corners, faint between. */
    private final class Rim extends View {
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG);

        Rim(Context c) {
            super(c);
            edge.setStyle(Paint.Style.STROKE);
            dark.setStyle(Paint.Style.STROKE);
        }

        @Override protected void onDraw(Canvas c) {
            float k = Math.max(0, Math.min(1, press));
            if (!real || k < 0.02f || pill.width() <= 0) return;
            float r = pill.height() / 2;
            int a = Math.round(255 * Math.min(1, k * 1.6f));
            RectF box = new RectF(pill);
            dark.setStrokeWidth(unit);
            dark.setColor(night ? 0x55000000 : 0x1A000000);
            dark.setAlpha(Math.round(Color255(dark.getColor()) * a / 255f));
            box.inset(-0.5f * unit, -0.5f * unit);
            c.drawRoundRect(box, r, r, dark);
            box.set(pill);
            box.inset(unit, unit);
            edge.setStrokeWidth(1.6f * unit);
            edge.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom,
                    new int[]{0xF2FFFFFF, 0x10FFFFFF, 0x10FFFFFF, 0xD9FFFFFF}, new float[]{0, 0.38f, 0.62f, 1}, Shader.TileMode.CLAMP));
            edge.setAlpha(a);
            c.drawRoundRect(box, r - unit, r - unit, edge);
        }

        private int Color255(int argb) { return argb >>> 24; }
    }
}
