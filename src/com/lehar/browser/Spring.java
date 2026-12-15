package com.lehar.browser;

import android.animation.TimeInterpolator;
import android.view.MotionEvent;
import android.view.View;

/** iOS-like damped spring, plus the "press to shrink" touch feedback. */
final class Spring implements TimeInterpolator {
    static final Spring SOFT = new Spring(7f, 6f), BOUNCY = new Spring(6f, 10f);
    private final double decay, freq;

    private Spring(float decay, float freq) { this.decay = decay; this.freq = freq; }

    public float getInterpolation(float t) {
        if (t >= 1) return 1;
        return (float) (1 - Math.exp(-decay * t) * (Math.cos(freq * t) + decay / freq * Math.sin(freq * t)));
    }

    static void press(View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN)
                    view.animate().scaleX(0.92f).scaleY(0.92f).setInterpolator(SOFT).setDuration(160).start();
                else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                    view.animate().scaleX(1).scaleY(1).setInterpolator(BOUNCY).setDuration(450).start();
                return false;
            }
        });
    }
}
