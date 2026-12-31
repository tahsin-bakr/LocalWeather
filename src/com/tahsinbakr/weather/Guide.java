/*
 * Local Weather - Android weather and prayer times app
 * Copyright (C) 2026 Tahsin Bakr
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.tahsinbakr.weather;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/**
 * v2.47 first-run guidance overlay. Purely visual: it never changes the stored value, the alarms or the
 * layout, and it always shows the real stored state. Since v2.56 any touch only dismisses it - the touch
 * is swallowed, never forwarded, so a stray dismiss tap can never flip a switch or press a button.
 */
public class Guide extends View {
    /** 3 s on the azan row, then the second step until 8 s, then a 300 ms fade: it dismisses itself at 8 s. */
    static final long A_MS = 3000, B_MS = 4700, FADE_MS = 300;
    final ScrollView scroll;
    final TextView label, button;
    final Runnable done;
    final float dp;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final String real;
    long t0 = -1;
    boolean over;

    public Guide(Context c, ScrollView sc, TextView label, TextView button, Runnable done) {
        super(c);
        this.scroll = sc; this.label = label; this.button = button; this.done = done;
        this.dp = c.getResources().getDisplayMetrics().density;
        this.real = label.getText().toString();
        setFocusable(false);
        setClickable(true);
        setSoundEffectsEnabled(false);
        p.setStyle(Paint.Style.FILL);
    }

    /** Scroll the azan row into view, then run the two steps. */
    public void start() {
        if (over || getParent() == null) return;
        if (getWidth() == 0 || getHeight() == 0) { post(new Runnable() { public void run() { start(); } }); return; }
        int[] w = new int[2];
        label.getLocationInWindow(w);
        int[] me = new int[2];
        getLocationInWindow(me);
        int targetY = (int) (getHeight() * 0.46f);
        int delta = (w[1] - me[1]) - targetY;
        if (Math.abs(delta) > dp * 6) scroll.smoothScrollTo(0, Math.max(0, scroll.getScrollY() + delta));
        t0 = SystemClock.uptimeMillis() + 480;
        postInvalidateOnAnimation();
    }

    long elapsed() {
        long v = SystemClock.uptimeMillis() - t0;
        return v < 0 ? 0 : v;
    }

    float[] pos(View v) {
        int[] a = new int[2];
        int[] b = new int[2];
        v.getLocationInWindow(a);
        getLocationInWindow(b);
        return new float[]{a[0] - b[0], a[1] - b[1], v.getWidth(), v.getHeight()};
    }

    /** Middle of the ON/OFF token at the end of the label text, in this view's coordinates. */
    float tokenX() {
        float[] q = pos(label);
        String t = label.getText().toString();
        int sp = t.lastIndexOf(' ');
        String tok = sp < 0 ? t : t.substring(sp + 1);
        Paint tp = label.getPaint();
        float tw = tp.measureText(t), kw = tp.measureText(tok);
        int g = label.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK;
        float start;
        if (g == Gravity.CENTER_HORIZONTAL) start = q[0] + (q[2] - tw) / 2f;
        else if (g == Gravity.RIGHT) start = q[0] + q[2] - label.getPaddingRight() - tw;
        else start = q[0] + label.getPaddingLeft();
        return start + tw - kw / 2f;
    }

    /** v2.54: the label always shows the real stored state. The old OFF/ON/OFF demo told the user the
     *  alerts were on when they were not, which is what hid the missed Fajr. */
    void stage(long e) {
        if (!real.contentEquals(label.getText())) label.setText(real);
    }

    void shape(Canvas c, GuideShapes.P s, boolean dark) {
        p.setShader(null);
        if (!dark && s.c0 != 0) {
            p.setShader(new LinearGradient(s.gx0, s.gy0, s.gx1, s.gy1, s.c0, s.c1, Shader.TileMode.CLAMP));
        }
        p.setColor(dark ? 0xFF06101E : Color.WHITE);
        p.setAlpha(dark ? (int) (s.alpha * 0.42f) : s.alpha);
        float g = dark ? dp * 1.1f : 0f;
        if (s.type == GuideShapes.CIRCLE) {
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(s.cx, s.cy, s.w / 2 + g, p);
            return;
        }
        if (s.type == GuideShapes.RING) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s.sw + g * 2);
            p.setStrokeCap(Paint.Cap.ROUND);
            c.drawCircle(s.cx, s.cy, s.w + g, p);
            p.setStyle(Paint.Style.FILL);
            return;
        }
        if (s.type == GuideShapes.PATH) {
            if (dark) return;
            Path path = new Path();
            path.moveTo(s.pts[0], s.pts[1]);
            for (int i = 2; i + 1 < s.pts.length; i += 2) path.lineTo(s.pts[i], s.pts[i + 1]);
            path.close();
            p.setStyle(Paint.Style.FILL);
            c.drawPath(path, p);
            p.setShader(null);
            return;
        }
        if (s.type == GuideShapes.STROKE) {
            Path path = new Path();
            path.moveTo(s.pts[0], s.pts[1]);
            for (int i = 2; i + 1 < s.pts.length; i += 2) path.lineTo(s.pts[i], s.pts[i + 1]);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s.sw + g * 2);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
            return;
        }
        int sc = c.save();
        if (s.rot != 0) c.rotate(s.rot, s.cx, s.cy);
        c.drawRoundRect(s.cx - s.w / 2 - g, s.cy - s.h / 2 - g, s.cx + s.w / 2 + g, s.cy + s.h / 2 + g, s.r + g, s.r + g, p);
        c.restoreToCount(sc);
        p.setShader(null);
    }

    void drawAll(Canvas c, List<GuideShapes.P> l) {
        for (int i = 0; i < l.size(); i++) shape(c, l.get(i), true);
        for (int i = 0; i < l.size(); i++) shape(c, l.get(i), false);
    }

    @Override protected void onDraw(Canvas c) {
        if (t0 < 0 || over) return;
        long e = elapsed();
        float bob = (float) Math.sin(e / 210.0) * 2f * dp;
        if (e < A_MS) {
            stage(e);
            float[] q = pos(label);
            int a = (int) (235 * Math.min(1f, e / 300f));
            float pulse = (float) (0.5 - 0.5 * Math.cos(e / 1500.0 * 2 * Math.PI));
            drawAll(c, GuideShapes.arrow(tokenX(), q[1] + q[3] * 0.35f, dp, bob, a, false, pulse));
        } else {
            float[] q = pos(button);
            long b = e - A_MS;
            int a = 235;
            if (b > B_MS) {
                long f = b - B_MS;
                a = (int) (235 * Math.max(0f, 1f - f / (float) FADE_MS));
                if (a <= 0) { finish(); return; }
            } else {
                a = (int) (235 * Math.min(1f, b / 250f));
            }
            float pulse = (float) (0.5 - 0.5 * Math.cos(b / 1500.0 * 2 * Math.PI));
            drawAll(c, GuideShapes.arrow(q[0] + q[2] / 2, q[1] + q[3] * 0.30f, dp, bob, a, false, pulse));
        }
        postInvalidateOnAnimation();
    }

    @Override public boolean onTouchEvent(MotionEvent ev) {
        // v2.56: a touch only dismisses the tour. It is never forwarded to the view underneath, so a tap
        // meant to close the guide cannot flip the azan switch or fire the test alert.
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) { finish(); return true; }
        return true;
    }

    void detach() {
        over = true;
        label.setText(real);
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
    }

    /** The user tapped: it is gone for this version. */
    void finish() {
        if (over) return;
        detach();
        if (done != null) done.run();
    }

    /** The screen went away mid-demo: restore the label, but show it again next open. */
    public void cancel() {
        if (over) return;
        detach();
    }
}
