package com.lehar.browser;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewOutlineProvider;

/** A page preview: scaled to the view's width, top aligned, so it never stretches while zooming. */
final class Shot extends View {
    private final Bitmap picture;
    private final int background;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Matrix fit = new Matrix();
    float corner;

    Shot(Context c, Bitmap picture, int background, float corner) {
        super(c);
        this.picture = picture;
        this.background = background;
        this.corner = corner;
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Shot.this.corner);
            }
        });
        setClipToOutline(true);
    }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(background);
        if (picture == null) return;
        float k = getWidth() / (float) picture.getWidth();
        fit.setScale(k, k);
        c.drawBitmap(picture, fit, paint);
    }
}
