package com.lehar.browser;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** An iOS-style switch. The row that holds it handles the tap. */
final class Toggle extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean on;
    private float at;

    Toggle(Context c, boolean on) {
        super(c);
        this.on = on;
        at = on ? 1 : 0;
    }

    boolean isOn() { return on; }

    void set(boolean value) {
        on = value;
        ValueAnimator a = ValueAnimator.ofFloat(at, value ? 1 : 0);
        a.setDuration(320);
        a.setInterpolator(Spring.SOFT);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator v) {
                at = (Float) v.getAnimatedValue();
                invalidate();
            }
        });
        a.start();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), k = Math.max(0, Math.min(1, at));
        int off = 0xFF39393D, green = 0xFF34C759, color = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int from = (off >> shift) & 255, to = (green >> shift) & 255;
            color |= (int) (from + (to - from) * k) << shift;
        }
        p.setColor(color);
        c.drawRoundRect(new RectF(0, 0, w, h), h / 2, h / 2, p);
        p.setColor(0xFFFFFFFF);
        float r = h / 2 - h * 0.07f;
        c.drawCircle(h / 2 + (w - h) * at, h / 2, r, p);
    }
}
