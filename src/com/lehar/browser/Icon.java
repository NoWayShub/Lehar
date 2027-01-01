package com.lehar.browser;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Thin line icons drawn in code, on a 24x24 grid. */
final class Icon extends View {
    static final int BACK = 0, TABS = 1, PAGE = 2, RELOAD = 3, STOP = 4, PLUS = 5, UP = 6, DOWN = 7;
    static final int SHARE = 8, STAR = 9, PRIVATE = 10, BOOK = 11, SAVE = 12, GEAR = 13, INFO = 14, TOOLS = 15,
            NEXT = 16, REOPEN = 17, TRASH = 18, LIST = 19, SEARCH = 20, FILL = 21;
    static final int CLOCK = 22, FLAME = 23, PIN = 24, CHIP = 25, BALL = 26, TROPHY = 27, MOON = 28;
    static final int GLASSES = 29, DOTS = 30, CHECK = 31, DESKTOP = 32, SHIELD = 33, HIDEBAR = 34, ZOOM = 35, MIC = 36;
    private int type;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Icon(Context c, int type, int color) {
        super(c);
        this.type = type;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(color);
    }

    /** A soft shadow, so white strokes stay visible on clear glass over a white page. */
    void halo() { p.setShadowLayer(2.2f, 0, 0, 0xB0000000); invalidate(); }

    void tone(int color) { if (p.getColor() != color) { p.setColor(color); invalidate(); } }

    void set(int t) { if (t != type) { type = t; invalidate(); } }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 44f * 22f / 24f * 1.05f;
        c.translate(getWidth() / 2f - 12 * s, getHeight() / 2f - 12 * s);
        c.scale(s, s);
        Path q = new Path();
        switch (type) {
            case BACK: q.moveTo(15, 4); q.lineTo(7, 12); q.lineTo(15, 20); break;
            case TABS:
                c.drawRoundRect(new RectF(8, 8, 21, 21), 3, 3, p);
                q.moveTo(5, 16); q.lineTo(5, 16); q.cubicTo(3.5f, 16, 3, 15, 3, 14);
                q.lineTo(3, 6); q.cubicTo(3, 4, 4, 3, 6, 3); q.lineTo(14, 3); q.cubicTo(15, 3, 16, 3.5f, 16, 5);
                break;
            case PAGE:
                c.drawRoundRect(new RectF(4, 4, 20, 10), 2, 2, p);
                q.moveTo(4, 15); q.lineTo(20, 15); q.moveTo(4, 20); q.lineTo(14, 20); break;
            case RELOAD:
                c.drawArc(new RectF(4, 4, 20, 20), -20, 300, false, p);
                q.moveTo(13, 1.5f); q.lineTo(16.5f, 5); q.lineTo(12.5f, 7.5f); break;
            case STOP: q.moveTo(6, 6); q.lineTo(18, 18); q.moveTo(18, 6); q.lineTo(6, 18); break;
            case PLUS: q.moveTo(12, 4); q.lineTo(12, 20); q.moveTo(4, 12); q.lineTo(20, 12); break;
            case UP: q.moveTo(5, 15); q.lineTo(12, 8); q.lineTo(19, 15); break;
            case DOWN: q.moveTo(5, 9); q.lineTo(12, 16); q.lineTo(19, 9); break;
            case SHARE:
                q.moveTo(12, 15); q.lineTo(12, 3); q.moveTo(8, 7); q.lineTo(12, 3); q.lineTo(16, 7);
                q.moveTo(8, 10); q.lineTo(6, 10); q.lineTo(6, 21); q.lineTo(18, 21); q.lineTo(18, 10); q.lineTo(16, 10); break;
            case STAR:
                for (int i = 0; i < 10; i++) {
                    double ang = -Math.PI / 2 + i * Math.PI / 5;
                    float r = i % 2 == 0 ? 9.5f : 4.2f;
                    float x = 12 + (float) (r * Math.cos(ang)), y = 12.5f + (float) (r * Math.sin(ang));
                    if (i == 0) q.moveTo(x, y); else q.lineTo(x, y);
                }
                q.close(); break;
            case PRIVATE:
                c.drawCircle(7, 15, 3.5f, p); c.drawCircle(17, 15, 3.5f, p);
                q.moveTo(10.5f, 14.5f); q.quadTo(12, 13, 13.5f, 14.5f); q.moveTo(3, 10); q.lineTo(21, 10);
                q.moveTo(6, 10); q.lineTo(8, 4); q.lineTo(16, 4); q.lineTo(18, 10); break;
            case BOOK:
                q.moveTo(12, 6); q.quadTo(8, 3, 3, 5); q.lineTo(3, 19); q.quadTo(8, 17, 12, 20);
                q.quadTo(16, 17, 21, 19); q.lineTo(21, 5); q.quadTo(16, 3, 12, 6); q.lineTo(12, 20); break;
            case SAVE: q.moveTo(12, 3); q.lineTo(12, 15); q.moveTo(7, 10); q.lineTo(12, 15); q.lineTo(17, 10);
                q.moveTo(5, 20); q.lineTo(19, 20); break;
            case GEAR:
                c.drawCircle(12, 12, 3, p); c.drawCircle(12, 12, 7, p);
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI / 4;
                    q.moveTo(12 + (float) (7 * Math.cos(ang)), 12 + (float) (7 * Math.sin(ang)));
                    q.lineTo(12 + (float) (9.5 * Math.cos(ang)), 12 + (float) (9.5 * Math.sin(ang)));
                }
                break;
            case INFO: c.drawCircle(12, 12, 9, p); q.moveTo(12, 11); q.lineTo(12, 17); q.moveTo(12, 7.5f); q.lineTo(12, 7.6f); break;
            case TOOLS: c.drawRoundRect(new RectF(3, 7, 21, 20), 2.5f, 2.5f, p);
                q.moveTo(9, 7); q.lineTo(9, 4); q.lineTo(15, 4); q.lineTo(15, 7); q.moveTo(3, 13); q.lineTo(21, 13); break;
            case NEXT: q.moveTo(9, 5); q.lineTo(16, 12); q.lineTo(9, 19); break;
            case REOPEN: c.drawArc(new RectF(4, 4, 20, 20), 200, 300, false, p);
                q.moveTo(3.5f, 4.5f); q.lineTo(4.5f, 9.5f); q.lineTo(9.5f, 8.5f); break;
            case TRASH: q.moveTo(4, 7); q.lineTo(20, 7); q.moveTo(9, 7); q.lineTo(9, 4); q.lineTo(15, 4); q.lineTo(15, 7);
                q.moveTo(6, 7); q.lineTo(7, 21); q.lineTo(17, 21); q.lineTo(18, 7); break;
            case SEARCH: c.drawCircle(10.5f, 10.5f, 6.5f, p); q.moveTo(15.5f, 15.5f); q.lineTo(20.5f, 20.5f); break;
            case FILL: q.moveTo(17, 17); q.lineTo(7, 7); q.moveTo(7, 15); q.lineTo(7, 7); q.lineTo(15, 7); break;
            case CLOCK: c.drawCircle(12, 12, 9, p); q.moveTo(12, 7); q.lineTo(12, 12); q.lineTo(15.5f, 14.5f); break;
            case FLAME:
                q.moveTo(12, 3); q.cubicTo(13, 7, 19, 9, 19, 15); q.cubicTo(19, 19, 16, 21, 12, 21);
                q.cubicTo(8, 21, 5, 19, 5, 15); q.cubicTo(5, 12, 7, 10, 8, 9); q.cubicTo(8, 11, 9, 12, 10, 12);
                q.cubicTo(12, 10, 11, 6, 12, 3); break;
            case PIN:
                q.moveTo(12, 21); q.cubicTo(8, 16, 5.5f, 13, 5.5f, 9.5f); q.cubicTo(5.5f, 6, 8.5f, 3, 12, 3);
                q.cubicTo(15.5f, 3, 18.5f, 6, 18.5f, 9.5f); q.cubicTo(18.5f, 13, 16, 16, 12, 21);
                c.drawCircle(12, 9.5f, 2.4f, p); break;
            case CHIP:
                c.drawRoundRect(new RectF(6, 6, 18, 18), 2.5f, 2.5f, p);
                for (int i = 9; i <= 15; i += 6) {
                    q.moveTo(i, 6); q.lineTo(i, 3); q.moveTo(i, 18); q.lineTo(i, 21);
                    q.moveTo(6, i); q.lineTo(3, i); q.moveTo(18, i); q.lineTo(21, i);
                }
                break;
            case BALL: c.drawCircle(12, 12, 9, p); q.moveTo(8, 4); q.quadTo(13, 12, 8, 20); q.moveTo(16, 4); q.quadTo(11, 12, 16, 20); break;
            case TROPHY:
                q.moveTo(7, 4); q.lineTo(17, 4); q.lineTo(17, 9); q.cubicTo(17, 16, 7, 16, 7, 9); q.close();
                q.moveTo(7, 6); q.quadTo(2.5f, 6, 7.5f, 11); q.moveTo(17, 6); q.quadTo(21.5f, 6, 16.5f, 11);
                q.moveTo(12, 14.5f); q.lineTo(12, 20); q.moveTo(8, 20.5f); q.lineTo(16, 20.5f); break;
            case MOON:
                q.moveTo(14, 3.5f); q.cubicTo(8, 3, 3.5f, 7, 3.5f, 12); q.cubicTo(3.5f, 17, 7.5f, 20.5f, 12, 20.5f);
                q.cubicTo(16, 20.5f, 19, 18, 20.5f, 14.5f); q.cubicTo(14, 16.5f, 9, 9.5f, 14, 3.5f); break;
            case GLASSES:
                c.drawCircle(6.5f, 14.5f, 4, p); c.drawCircle(17.5f, 14.5f, 4, p);
                q.moveTo(10.3f, 13.6f); q.quadTo(12, 11.8f, 13.7f, 13.6f);
                q.moveTo(3, 14); q.lineTo(4.5f, 7); q.moveTo(21, 14); q.lineTo(19.5f, 7); break;
            case DOTS:
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(5.5f, 12, 1.9f, p); c.drawCircle(12, 12, 1.9f, p); c.drawCircle(18.5f, 12, 1.9f, p);
                p.setStyle(Paint.Style.STROKE); break;
            case CHECK: q.moveTo(5, 12.5f); q.lineTo(10, 17.5f); q.lineTo(19, 7); break;
            case DESKTOP:
                c.drawRoundRect(new RectF(3, 4, 21, 16), 2, 2, p);
                q.moveTo(9, 20); q.lineTo(15, 20); q.moveTo(12, 16); q.lineTo(12, 20); break;
            case SHIELD:
                q.moveTo(12, 3); q.lineTo(19.5f, 6); q.lineTo(19.5f, 12); q.cubicTo(19.5f, 16.5f, 16, 19.5f, 12, 21);
                q.cubicTo(8, 19.5f, 4.5f, 16.5f, 4.5f, 12); q.lineTo(4.5f, 6); q.close(); break;
            case HIDEBAR:
                c.drawRoundRect(new RectF(3, 4, 21, 20), 3, 3, p);
                q.moveTo(3, 15); q.lineTo(21, 15); break;
            case ZOOM:
                c.drawCircle(10.5f, 10.5f, 6.5f, p);
                q.moveTo(15.5f, 15.5f); q.lineTo(20, 20); q.moveTo(8, 10.5f); q.lineTo(13, 10.5f); q.moveTo(10.5f, 8); q.lineTo(10.5f, 13); break;
            case MIC:
                c.drawRoundRect(new RectF(9, 3, 15, 14), 3, 3, p);
                q.moveTo(6, 11); q.cubicTo(6, 15.5f, 9, 17.5f, 12, 17.5f); q.cubicTo(15, 17.5f, 18, 15.5f, 18, 11);
                q.moveTo(12, 17.5f); q.lineTo(12, 21); q.moveTo(9, 21); q.lineTo(15, 21); break;
            case LIST:
                for (int y = 6; y <= 18; y += 6) { q.moveTo(8, y); q.lineTo(20, y); q.moveTo(4, y); q.lineTo(4.1f, y); }
                break;
        }
        c.drawPath(q, p);
    }
}
