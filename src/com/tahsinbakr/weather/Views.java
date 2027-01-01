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
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** Custom-drawn pieces: animated sky, hourly strip, daily list, moon, sun arc, detail tiles. */
public class Views {
    static float dp(Context c, float v) { return v * c.getResources().getDisplayMetrics().density; }

    static Paint tp(float size, int color, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size); p.setColor(color);
        p.setTypeface(bold ? Fonts.medium : Fonts.regular);
        return p;
    }

    /** Full-screen animated sky behind everything. */
    public static class SkyView extends View {
        public Wx.Weather w;
        boolean running;
        public SkyView(Context c) { super(c); }
        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); running = true; invalidate(); }
        @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); running = false; }
        @Override protected void onDraw(Canvas c) {
            float t = (SystemClock.uptimeMillis() % 3600000L) / 1000f;
            if (w == null) Art.sky(c, getWidth(), getHeight(), 0, 12 * 3600, 6 * 3600, 18 * 3600, t);
            else {
                int i = 0;
                long now = Wx.nowL(w);
                long rise = w.dRise[0], set = w.dSet[0];
                // pick the sunrise/sunset of the local day we are in
                for (int d = 0; d < w.dDate.length; d++) if (now >= w.dDate[d]) i = d;
                rise = w.dRise[i]; set = w.dSet[i];
                Art.sky(c, getWidth(), getHeight(), w.code, now, rise, set, t);
            }
            if (running) postInvalidateDelayed(250);
        }
    }

    public static abstract class Base extends View {
        protected Wx.Weather w;
        public Base(Context c) { super(c); }
        public void set(Wx.Weather w) { this.w = w; requestLayout(); invalidate(); }
    }

    /** 24 hours from now. */
    public static class HourlyStrip extends Base {
        final float itemW, h;
        public HourlyStrip(Context c) { super(c); itemW = dp(c, 62); h = dp(c, 132); }
        int start() {
            if (w == null) return 0;
            long now = Wx.nowL(w);
            int s = 0;
            for (int i = 0; i < w.hTime.length; i++) if (w.hTime[i] <= now) s = i;
            return s;
        }
        @Override protected void onMeasure(int a, int b) {
            setMeasuredDimension((int) (itemW * 24 + dp(getContext(), 16)), (int) h);
        }
        @Override protected void onDraw(Canvas c) {
            if (w == null) return;
            Context cx = getContext();
            int s = start();
            Paint tm = tp(dp(cx, 12), 0xCCFFFFFF, false), tt = tp(dp(cx, 16), 0xFFFFFFFF, true), pp = tp(dp(cx, 10.5f), 0xFF8FD0FF, true);
            tm.setTextAlign(Paint.Align.CENTER); tt.setTextAlign(Paint.Align.LEFT); pp.setTextAlign(Paint.Align.LEFT);
            for (int k = 0; k < 24 && s + k < w.hTime.length; k++) {
                int i = s + k;
                float x = dp(cx, 8) + itemW * k + itemW / 2;
                c.drawText(k == 0 ? "Now" : Fmt.hour(w.hTime[i]), x, dp(cx, 20), tm);
                Art.icon(c, x, dp(cx, 56), dp(cx, 17), w.hCode[i], w.hDay[i] == 1);
                String t = Fmt.temp(w.hTemp[i]);
                tt.setTextAlign(Paint.Align.CENTER);
                c.drawText(t, x, dp(cx, 98), tt);
                int kind = Wx.kind(w.hCode[i]);
                if (w.hPop[i] >= 20 || kind >= 4 && kind != 6) {
                    String ps = w.hPop[i] + "%";
                    float tw = pp.measureText(ps);
                    float sx = x - (tw + dp(cx, 10)) / 2;
                    Art.drop(c, sx + dp(cx, 4), dp(cx, 119), dp(cx, 6), 0xFF4DB0FF);
                    pp.setTextAlign(Paint.Align.LEFT);
                    c.drawText(ps, sx + dp(cx, 11), dp(cx, 123), pp);
                }
            }
        }
    }

    /** 7 days after today (today first). */
    public static class DailyList extends Base {
        final float rowH;
        public DailyList(Context c) { super(c); rowH = dp(c, 56); }
        @Override protected void onMeasure(int a, int b) {
            int n = w == null ? 0 : Math.min(8, w.dDate.length);
            setMeasuredDimension(MeasureSpec.getSize(a), (int) (rowH * n));
        }
        @Override protected void onDraw(Canvas c) {
            if (w == null) return;
            Context cx = getContext();
            int n = Math.min(8, w.dDate.length);
            double mn = 1e9, mx = -1e9;
            for (int i = 0; i < n; i++) { mn = Math.min(mn, w.dMin[i]); mx = Math.max(mx, w.dMax[i]); }
            if (mx - mn < 4) mx = mn + 4;
            int W = getWidth();
            Paint name = tp(dp(cx, 16), 0xFFFFFFFF, true), pop = tp(dp(cx, 10.5f), 0xFF8FD0FF, true),
                lo = tp(dp(cx, 15), 0xAAFFFFFF, false), hi = tp(dp(cx, 15), 0xFFFFFFFF, true), bar = new Paint(Paint.ANTI_ALIAS_FLAG);
            name.setTextAlign(Paint.Align.LEFT);
            lo.setTextAlign(Paint.Align.RIGHT); hi.setTextAlign(Paint.Align.LEFT);
            float pad = dp(cx, 16);
            float barL = pad + dp(cx, 176), barR = W - pad - dp(cx, 46);
            long now = Wx.nowL(w);
            for (int i = 0; i < n; i++) {
                float y = rowH * i, cy = y + rowH / 2;
                if (i > 0) { bar.setColor(0x18FFFFFF); c.drawRect(pad, y, W - pad, y + 1, bar); }
                // v3.03: the first row is Today, the second Tomorrow (8 letters, so it is shrunk
                // to the name column instead of running into the icon), then the weekday names
                String nm = (i == 0) ? "Today" : (i == 1 ? "Tomorrow" : Fmt.day(w.dDate[i]).substring(0, 3));
                float ns = dp(cx, 16);
                name.setTextSize(ns);
                // v3.05: the icon column moves right, so even the longest label (Tomorrow) ends
                // with a real gap before the weather icon instead of touching it
                float nameMax = dp(cx, 72);
                while (name.measureText(nm) > nameMax && ns > dp(cx, 10.5f)) { ns -= dp(cx, 0.5f); name.setTextSize(ns); }
                c.drawText(nm, pad, cy + dp(cx, 5.5f), name);
                name.setTextSize(dp(cx, 16));
                float ix = pad + dp(cx, 104);
                // v3.06: the icon is centred on the day-name line, not on the whole row. The name's
                // visual middle is its baseline minus about a third of its size, and the cloudy
                // glyphs in Art.icon hang above the point they are given, so each kind gets the
                // offset that puts its visible mass on that line.
                int kind = Wx.kind(w.dCode[i]);
                float textMid = cy + dp(cx, 5.5f) - ns * 0.36f;
                float bias = kind == 0 ? 0f : (kind == 1 ? dp(cx, 2f) : dp(cx, 4.5f));
                Art.icon(c, ix, textMid + bias, dp(cx, 15), w.dCode[i], true);
                if (w.dPop[i] >= 20) {
                    pop.setTextAlign(Paint.Align.LEFT);
                    String ps = w.dPop[i] + "%";
                    float tw = pop.measureText(ps) + dp(cx, 9);
                    Art.drop(c, ix - tw / 2 + dp(cx, 3), cy + dp(cx, 17), dp(cx, 5), 0xFF4DB0FF);
                    c.drawText(ps, ix - tw / 2 + dp(cx, 9), cy + dp(cx, 21), pop);
                }
                c.drawText(Fmt.temp(w.dMin[i]), barL - dp(cx, 8), cy + dp(cx, 5.5f), lo);
                c.drawText(Fmt.temp(w.dMax[i]), barR + dp(cx, 8), cy + dp(cx, 5.5f), hi);
                float bw = barR - barL;
                bar.setColor(0x33FFFFFF);
                c.drawRoundRect(new RectF(barL, cy - dp(cx, 2.5f), barR, cy + dp(cx, 2.5f)), 9, 9, bar);
                float x0 = barL + (float) ((w.dMin[i] - mn) / (mx - mn)) * bw, x1 = barL + (float) ((w.dMax[i] - mn) / (mx - mn)) * bw;
                bar.setShader(new LinearGradient(barL, 0, barR, 0, 0xFF59C3FF, 0xFFFFB347, Shader.TileMode.CLAMP));
                c.drawRoundRect(new RectF(x0, cy - dp(cx, 2.5f), Math.max(x1, x0 + dp(cx, 6)), cy + dp(cx, 2.5f)), 9, 9, bar);
                bar.setShader(null);
                if (i == 0) {
                    float nx = barL + (float) ((w.temp - mn) / (mx - mn)) * bw;
                    bar.setColor(0xFFFFFFFF);
                    c.drawCircle(Math.max(barL, Math.min(barR, nx)), cy, dp(cx, 4), bar);
                }
            }
        }
    }

    /** Moon phase card content. */
    public static class MoonCard extends Base {
        public MoonCard(Context c) { super(c); }
        @Override protected void onMeasure(int a, int b) { setMeasuredDimension(MeasureSpec.getSize(a), (int) dp(getContext(), 140)); }
        @Override protected void onDraw(Canvas c) {
            if (w == null) return;
            Context cx = getContext();
            long utcNow = System.currentTimeMillis();
            double[] il = Moon.illumination(utcNow);
            long[] rs = Moon.riseSet(w.dDate[0], w.utcOff, w.lat, w.lon);
            float pad = dp(cx, 16);
            float r = dp(cx, 42), mcx = pad + r + dp(cx, 4), mcy = dp(cx, 66);
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setShader(new RadialGradient(mcx, mcy, r * 2, 0x40BBD0FF, 0x00BBD0FF, Shader.TileMode.CLAMP));
            c.drawCircle(mcx, mcy, r * 2, glow);
            Art.moon(c, mcx, mcy, r, il[1], 1f);
            Paint a = tp(dp(cx, 21), 0xFFFFFFFF, true), b = tp(dp(cx, 13.5f), 0xCCFFFFFF, false);
            float tx = mcx + r + dp(cx, 22);
            c.drawText(Moon.phaseName(il[1]), tx, dp(cx, 42), a);
            c.drawText("Illumination " + Math.round(il[0] * 100) + "%", tx, dp(cx, 70), b);
            c.drawText("Moonrise  " + Fmt.hm(rs[0]), tx, dp(cx, 96), b);
            c.drawText("Moonset   " + Fmt.hm(rs[1]), tx, dp(cx, 120), b);
        }
    }

    /** Sun arc with sunrise and sunset. */
    public static class SunCard extends Base {
        public SunCard(Context c) { super(c); }
        @Override protected void onMeasure(int a, int b) { setMeasuredDimension(MeasureSpec.getSize(a), (int) dp(getContext(), 150)); }
        @Override protected void onDraw(Canvas c) {
            if (w == null) return;
            Context cx = getContext();
            int W = getWidth();
            long now = Wx.nowL(w);
            int i = 0;
            for (int d = 0; d < w.dDate.length; d++) if (now >= w.dDate[d]) i = d;
            long rise = w.dRise[i], set = w.dSet[i];
            float pad = dp(cx, 46), left = pad, right = W - pad, base = dp(cx, 98), amp = dp(cx, 66);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(cx, 1.5f)); p.setColor(0x55FFFFFF);
            c.drawLine(left - dp(cx, 12), base, right + dp(cx, 12), base, p);
            Path arc = new Path();
            for (int k = 0; k <= 60; k++) {
                float f = k / 60f, x = left + (right - left) * f, y = base - amp * (float) Math.sin(Math.PI * f);
                if (k == 0) arc.moveTo(x, y); else arc.lineTo(x, y);
            }
            p.setPathEffect(new DashPathEffect(new float[]{dp(cx, 4), dp(cx, 5)}, 0));
            p.setColor(0x88FFFFFF);
            c.drawPath(arc, p);
            p.setPathEffect(null);
            float f = (set > rise) ? (now - rise) / (float) (set - rise) : 0;
            Paint fl = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (f > 0 && f < 1) {
                Path done = new Path();
                for (int k = 0; k <= Math.round(f * 60); k++) {
                    float ff = k / 60f, x = left + (right - left) * ff, y = base - amp * (float) Math.sin(Math.PI * ff);
                    if (k == 0) done.moveTo(x, y); else done.lineTo(x, y);
                }
                p.setStrokeWidth(dp(cx, 3)); p.setColor(0xFFFFC83D); p.setStrokeCap(Paint.Cap.ROUND);
                c.drawPath(done, p);
                float sx = left + (right - left) * f, sy = base - amp * (float) Math.sin(Math.PI * f);
                fl.setShader(new RadialGradient(sx, sy, dp(cx, 22), 0x66FFC83D, 0x00FFC83D, Shader.TileMode.CLAMP));
                c.drawCircle(sx, sy, dp(cx, 22), fl); fl.setShader(null);
                fl.setColor(0xFFFFE08A); c.drawCircle(sx, sy, dp(cx, 7), fl);
            }
            Paint t1 = tp(dp(cx, 19), 0xFFFFFFFF, true), t2 = tp(dp(cx, 12), 0xAAFFFFFF, false);
            t1.setTextAlign(Paint.Align.CENTER); t2.setTextAlign(Paint.Align.CENTER);
            c.drawText(Fmt.hm(rise), left, base + dp(cx, 24), t1);
            c.drawText("Sunrise", left, base + dp(cx, 42), t2);
            c.drawText(Fmt.hm(set), right, base + dp(cx, 24), t1);
            c.drawText("Sunset", right, base + dp(cx, 42), t2);
            Paint t3 = tp(dp(cx, 13), 0xCCFFFFFF, false);
            t3.setTextAlign(Paint.Align.CENTER);
            c.drawText("Daylight " + Fmt.dur(Math.max(0, set - rise)), W / 2f, base + dp(cx, 30), t3);
        }
    }

    /** v2.32: five prayer times (computed offline, Egyptian General Authority of Survey) + Hijri date, English above Arabic. */
    public static class PrayerCard extends Base {
        /** v2.97: the icon radius in dp. Every use multiplies it by the density; in 2.96 the
         *  constant went to prayerIcon() raw and was drawn as 12.4 px, about 4.5dp on a 2.75x
         *  screen, which is why the icons looked tiny on his phone.
         *  v2.98: 14dp. 2.97 drew 16.5dp, which left only 1.5dp of frame either side and read as
         *  one solid edge; he picked the smaller icon with a gap he can actually see. */
        static final float ICON_R = 14f;
        /** v2.98: the clear gap the frame leaves on each side of an icon, in dp. 2.97 had 1.5dp. */
        static final float ICON_GAP = 3f;
        /** v2.99: Sunrise and Maghrib each draw a horizon line of their own, and at the shared
         *  centre that line lands on the frame's line - Sunrise 7.18dp below it, Maghrib 0.1dp
         *  below it - so the frame reads as running through those two glyphs. Lifting both by
         *  ICON_LIFT puts their lines 3.6dp either side of the frame's line, mirror-symmetric,
         *  and keeps the pair reading as one glyph turned over. */
        static final float ICON_LIFT = 3.5f;
        /** v2.97: the box corner radius, 14dp until now. A 28dp icon needs the straight part of the
         *  top edge to be long enough to end, with a gap, on both sides of it. */
        static final float BOX_CORNER = 10f;
        public int adj = 0;
        public PrayerCard(Context c) { super(c); }
        @Override protected void onMeasure(int a, int b) { setMeasuredDimension(MeasureSpec.getSize(a), (int) dp(getContext(), 206)); }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            return false;
        }
        /** Settings gear: ring with 8 teeth and a hole, drawn with paths (no image file). */
        static void gear(Canvas c, float cx, float cy, float r, int color) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color); p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 8; i++) {
                Matrix m = new Matrix(); m.setRotate(i * 45, cx, cy);
                Path t = new Path(); t.addRect(cx - r * 0.2f, cy - r, cx + r * 0.2f, cy - r * 0.6f, Path.Direction.CW); t.transform(m);
                c.drawPath(t, p);
            }
            c.drawCircle(cx, cy, r * 0.74f, p);
            Paint h = new Paint(Paint.ANTI_ALIAS_FLAG); h.setColor(0xFF1A2438); h.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy, r * 0.3f, h);
        }
        /**
         * v2.90: one small icon above each prayer box, in that box's own colour - the amber of the
         * next prayer, or the cool grey of the rest, dimmed the same way the name is when the
         * prayer has passed. Drawn with paths and strokes, no image files, so it stays sharp at
         * any density and adds nothing to the APK.
         */
        static void prayerIcon(Canvas c, int i, float cx, float cy, float r, int color) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(r * 0.18f);
            p.setStrokeCap(Paint.Cap.ROUND);
            Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
            f.setColor(color);
            f.setStyle(Paint.Style.FILL);
            switch (i) {
                case 0:   // Fajr: crescent and a star
                case 5:   // Isha: the same sky, turned the other way
                    crescent(c, f, cx - r * 0.12f, cy, r * 0.78f, i == 5);
                    star(c, f, cx + r * 0.62f, cy - r * 0.52f, r * 0.30f);
                    break;
                case 1:   // Sunrise: disc on the horizon, rays above
                    c.drawLine(cx - r, cy + r * 0.62f, cx + r, cy + r * 0.62f, p);
                    c.drawArc(new RectF(cx - r * 0.52f, cy - r * 0.02f, cx + r * 0.52f, cy + r * 1.02f), 180, 180, true, f);
                    for (int k = -2; k <= 2; k++) {
                        double a = Math.toRadians(-90 + k * 34);
                        c.drawLine((float) (cx + Math.cos(a) * r * 0.70f), (float) (cy + Math.sin(a) * r * 0.70f),
                                (float) (cx + Math.cos(a) * r * 1.02f), (float) (cy + Math.sin(a) * r * 1.02f), p);
                    }
                    break;
                case 2:   // Dhuhr: the sun overhead
                    c.drawCircle(cx, cy, r * 0.46f, f);
                    for (int k = 0; k < 8; k++) {
                        double a = Math.toRadians(k * 45);
                        c.drawLine((float) (cx + Math.cos(a) * r * 0.66f), (float) (cy + Math.sin(a) * r * 0.66f),
                                (float) (cx + Math.cos(a) * r * 1.0f), (float) (cy + Math.sin(a) * r * 1.0f), p);
                    }
                    break;
                case 3:   // Asr: cloud
                    c.drawCircle(cx - r * 0.38f, cy + r * 0.10f, r * 0.36f, f);
                    c.drawCircle(cx + r * 0.02f, cy - r * 0.16f, r * 0.46f, f);
                    c.drawCircle(cx + r * 0.44f, cy + r * 0.12f, r * 0.32f, f);
                    c.drawRoundRect(new RectF(cx - r * 0.72f, cy + r * 0.10f, cx + r * 0.74f, cy + r * 0.52f), r * 0.2f, r * 0.2f, f);
                    break;
                case 4:   // Maghrib: the sun sunk through the horizon - sunrise's dome turned
                          // upside down and hung under the same line, so the two read as a pair
                    c.drawLine(cx - r, cy + r * 0.10f, cx + r, cy + r * 0.10f, p);
                    c.drawArc(new RectF(cx - r * 0.60f, cy + r * 0.10f - r * 0.60f,
                            cx + r * 0.60f, cy + r * 0.10f + r * 0.60f), 0, 180, true, f);
                    break;
            }
        }

        /** A crescent: one disc with a second disc bitten out of it. */
        static void crescent(Canvas c, Paint f, float cx, float cy, float r, boolean flip) {
            Path outer = new Path();
            outer.addCircle(cx, cy, r, Path.Direction.CW);
            Path bite = new Path();
            bite.addCircle(cx + (flip ? -r * 0.62f : r * 0.62f), cy - r * 0.18f, r * 0.82f, Path.Direction.CW);
            Path out = new Path();
            if (out.op(outer, bite, Path.Op.DIFFERENCE)) c.drawPath(out, f);
            else c.drawCircle(cx, cy, r, f);
        }

        /** A four-point star, small enough to read as a sparkle. */
        static void star(Canvas c, Paint f, float cx, float cy, float r) {
            Path p = new Path();
            p.moveTo(cx, cy - r);
            p.quadTo(cx + r * 0.18f, cy - r * 0.18f, cx + r, cy);
            p.quadTo(cx + r * 0.18f, cy + r * 0.18f, cx, cy + r);
            p.quadTo(cx - r * 0.18f, cy + r * 0.18f, cx - r, cy);
            p.quadTo(cx - r * 0.18f, cy - r * 0.18f, cx, cy - r);
            p.close();
            c.drawPath(p, f);
        }

        static String adjLabel(int a) { return a == 0 ? "0" : (a > 0 ? "+" + a : "" + a); }
        static String[] fmt(int min) {
            if (min < 0) return new String[]{"--:--", ""};
            int h = min / 60 % 24, m = min % 60;
            if (Fmt.h24) return new String[]{String.format(java.util.Locale.US, "%02d:%02d", h, m), ""};
            return new String[]{String.format(java.util.Locale.US, "%d:%02d", h % 12 == 0 ? 12 : h % 12, m), h < 12 ? "AM" : "PM"};
        }
        static final String[] NAMES = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};
        static final int[] IDX = {Prayer.FAJR, Prayer.SUNRISE, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA};
        static int[] mins(Wx.Weather w, long epochDay) {
            java.time.LocalDate ld = java.time.LocalDate.ofEpochDay(epochDay);
            double[] t = Prayer.times(w.lat, w.lon, ld.getYear(), ld.getMonthValue(), ld.getDayOfMonth(), w.utcOff / 3600.0);
            int[] r = new int[6];
            for (int i = 0; i < 6; i++) r[i] = Prayer.minutes(t[IDX[i]]);
            return r;
        }
        @Override protected void onDraw(Canvas c) {
            if (w == null) return;
            Context cx = getContext();
            int W = getWidth();
            long now = Wx.nowL(w);
            long ed = Math.floorDiv(now, 86400L);
            int sod = (int) (now - ed * 86400L);
            int[] mt = mins(w, ed);
            int nx = -1;
            for (int i = 0; i < 6; i++) if (i != 1 && mt[i] >= 0 && mt[i] * 60 > sod) { nx = i; break; }
            // v2.78: the Hijri date is two stacked lines again, the English one on top and the Arabic one under it,
            // both always drawn. v2.75 had dropped the Arabic line; this puts it back.
            // v2.79: the two lines sit in the same 62dp header the single line used, so there is no empty band
            // between the Hijri date and the prayer boxes, and the card is back to 206dp.
            String[] hl = Hijri.lines(ed, adj);
            if (hl.length == 2) {
                Paint pe = tp(dp(cx, 12.5f), 0xDDFFFFFF, false);
                pe.setTextAlign(Paint.Align.CENTER);
                String e1 = hl[0] + (adj != 0 ? "  (" + adjLabel(adj) + (Math.abs(adj) == 1 ? " day)" : " days)") : "");
                fitText(c, e1, W / 2f, dp(cx, 10), pe, W - dp(cx, 32), dp(cx, 12.5f));
                Paint pa = tp(dp(cx, 15), 0xEEFFFFFF, false);
                pa.setTypeface(android.graphics.Typeface.DEFAULT);   // the bundled Poppins cut has no Arabic glyphs
                pa.setTextAlign(Paint.Align.CENTER);
                fitText(c, hl[1], W / 2f, dp(cx, 28), pa, W - dp(cx, 32), dp(cx, 15));
            }
            float side = dp(cx, 12), gap = dp(cx, 6), top = dp(cx, 62), ch = dp(cx, 74);
            float cw = (W - 2 * side - 5 * gap) / 6f;
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), st = new Paint(Paint.ANTI_ALIAS_FLAG);
            st.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < 6; i++) {
                float x0 = side + (5 - i) * (cw + gap), cxm = x0 + cw / 2f;
                boolean next = i == nx || (nx < 0 && i == 0);
                boolean past = i == 1 ? (mt[1] >= 0 && mt[1] * 60 <= sod) : (nx >= 0 && i < nx);
                RectF r = new RectF(x0, top, x0 + cw, top + ch);
                fill.setColor(next ? 0x40FFC83D : 0x22FFFFFF);
                c.drawRoundRect(r, dp(cx, BOX_CORNER), dp(cx, BOX_CORNER), fill);
                st.setStrokeWidth(dp(cx, next ? 1.6f : 0.8f)); st.setColor(next ? 0xFFFFC83D : 0x33FFFFFF);
                // v2.96: the top edge stops on both sides of the icon instead of running through
                // it, so the icon sits in a break in the frame. The break is never wider than the
                // straight part of that edge, so the two corner arcs always survive.
                // v2.98: the break is the icon plus ICON_GAP each side, so what shows between the
                // corner arc and the icon is a real 3dp at any width that can hold it.
                // v3.00: THE BUG that made every break since 2.96 a no-op. The path started at the
                // break's LEFT end and then ran to the top-right corner, and finished by running
                // from the top-left corner to the break's RIGHT end - so the two "stub" segments
                // crossed the gap and drew the top edge solid, straight through the icon. It only
                // looked broken in the proofs because the glyph was painted over the middle. The
                // path now starts at the break's right end and ends at its left end, and the break
                // is clamped just inside the straight part of the edge so the stubs can never
                // reverse and cross it again. Where the straight part is shorter than the icon
                // plus its gaps - his phone, 52dp boxes - the clamp leaves no stub at all and the
                // top edge is just the two corner arcs, which is the honest shape at that width.
                float cr = dp(cx, BOX_CORNER);
                float half = cw / 2f - cr;
                float brk = Math.min(dp(cx, ICON_R) + dp(cx, ICON_GAP), Math.max(dp(cx, 0.01f), half - dp(cx, 0.01f)));
                Path bp = new Path();
                bp.moveTo(cxm + brk, top);
                bp.lineTo(x0 + cw - cr, top);
                bp.arcTo(new RectF(x0 + cw - 2 * cr, top, x0 + cw, top + 2 * cr), 270, 90, false);
                bp.lineTo(x0 + cw, top + ch - cr);
                bp.arcTo(new RectF(x0 + cw - 2 * cr, top + ch - 2 * cr, x0 + cw, top + ch), 0, 90, false);
                bp.lineTo(x0 + cr, top + ch);
                bp.arcTo(new RectF(x0, top + ch - 2 * cr, x0 + 2 * cr, top + ch), 90, 90, false);
                bp.lineTo(x0, top + cr);
                bp.arcTo(new RectF(x0, top, x0 + 2 * cr, top + 2 * cr), 180, 90, false);
                bp.lineTo(cxm - brk, top);
                c.drawPath(bp, st);
                int a = past ? 0x99 : 0xFF;
                Paint pn = tp(dp(cx, 12), (a << 24) | (next ? 0xFFE08A : 0xD0D8E8), true), pt = tp(dp(cx, 17), (a << 24) | 0xFFFFFF, true), pa = tp(dp(cx, 10), (a << 24) | 0xB8C2D6, false);
                pn.setTextAlign(Paint.Align.CENTER); pt.setTextAlign(Paint.Align.CENTER); pa.setTextAlign(Paint.Align.CENTER);
                // v2.96: the name and the time move down inside the box to clear the larger icon,
                // whose lower half now reaches 12.4dp into the card. v2.98 keeps 28 / 52 / 66: the
                // box is the same 74dp, so the smaller glyph only adds air above the name.
                c.drawText(NAMES[i], cxm, top + dp(cx, 28), pn);
                String[] tm = fmt(mt[i]);
                float ts = dp(cx, 17);
                pt.setTextSize(ts);
                while (pt.measureText(tm[0]) > cw - dp(cx, 6) && ts > dp(cx, 11)) { ts -= dp(cx, 0.5f); pt.setTextSize(ts); }
                c.drawText(tm[0], cxm, top + dp(cx, 52), pt);
                if (tm[1].length() > 0) c.drawText(tm[1], cxm, top + dp(cx, 66), pa);
            }
            // v2.90: the icons, once the boxes are down so they sit on top of the border and in the
            // same colour each box already uses for its name.
            for (int i = 0; i < 6; i++) {
                float x0 = side + (5 - i) * (cw + gap), cxm = x0 + cw / 2f;
                boolean next = i == nx || (nx < 0 && i == 0);
                boolean past = i == 1 ? (mt[1] >= 0 && mt[1] * 60 <= sod) : (nx >= 0 && i < nx);
                int a = past ? 0x99 : 0xFF;
                int col = (a << 24) | (next ? 0xFFE08A : 0xD0D8E8);
                // v2.96: set into the break in the frame. v2.97: the radius is dp, like every
                // other measurement in this card. v2.98: 14dp, centred on the break.
                // v2.99: the two glyphs that carry a horizon line ride ICON_LIFT higher, so that
                // line clears the frame's line instead of sitting on it.
                float lift = (i == 1 || i == 4) ? dp(cx, ICON_LIFT) : 0f;
                prayerIcon(c, i, cxm, top - dp(cx, 1.5f) - lift, dp(cx, ICON_R), col);
            }
            // next-prayer line
            String line = "";
            if (nx >= 0) {
                // v2.55: under an hour the countdown reads in whole minutes, and it can never go negative
                // (nx is picked as the first prayer still ahead of this second).
                long left = (mt[nx] * 60L) - sod;
                String cd = left >= 3600 ? Fmt.dur(left).replace(" h 0 min", " h") : left >= 60 ? (left / 60) + " min" : "<1 min";
                line = "Next: " + NAMES[nx] + "  \u00B7  in " + cd;
            }
            else {
                int[] tmw = mins(w, ed + 1);
                if (tmw[0] >= 0) line = "Next: Fajr (tomorrow)  \u00B7  in " + Fmt.dur(86400L - sod + tmw[0] * 60L);
            }
            Paint pl = tp(dp(cx, 13), 0xFFFFE08A, true); pl.setTextAlign(Paint.Align.CENTER);
            fitText(c, line, W / 2f, top + ch + dp(cx, 24), pl, W - 2 * side, dp(cx, 13));
            Paint nt = tp(dp(cx, 10), 0x88FFFFFF, false); nt.setTextAlign(Paint.Align.CENTER);
            fitText(c, "Egyptian General Authority of Survey (Fajr 19.5\u00B0, Isha 17.5\u00B0), Asr standard.", W / 2f, top + ch + dp(cx, 42), nt, W - 2 * side, dp(cx, 10));
            fitText(c, "May differ 1-2 min from mosque calendars. Gear: adjust the Hijri day (+2 to -2).", W / 2f, top + ch + dp(cx, 55), nt, W - 2 * side, dp(cx, 10));
        }
        /** Draws text shrunk (down to 8dp) until it fits maxW, so long lines never spill past the card edges. */
        static void fitText(Canvas c, String s, float x, float y, Paint p, float maxW, float size) {
            float ts = size, min = size * 0.8f;
            p.setTextSize(ts);
            while (p.measureText(s) > maxW && ts > min) { ts -= 1; p.setTextSize(ts); }
            c.drawText(s, x, y, p);
        }
    }

    /** Six small tiles. */
    public static class Tiles extends Base {
        public Tiles(Context c) { super(c); }
        @Override protected void onMeasure(int a, int b) { setMeasuredDimension(MeasureSpec.getSize(a), (int) (dp(getContext(), 94) * 3 + dp(getContext(), 8) * 2)); }
        @Override protected void onDraw(Canvas c) {
            if (w == null) return;
            Context cx = getContext();
            int W = getWidth();
            float gap = dp(cx, 8), tw = (W - gap) / 2f, th = dp(cx, 94);
            String[][] t = {
                {"Feels like", Fmt.temp(w.feels), w.feels > w.temp + 1 ? "Warmer than the air" : w.feels < w.temp - 1 ? "Cooler than the air" : "Close to the air temp"},
                {"Humidity", w.hum + "%", w.hum > 70 ? "Humid" : w.hum < 30 ? "Dry" : "Comfortable"},
                {"Wind", Math.round(w.wind) + " km/h", Wx.windDirName(w.windDir)},
                {"Pressure", Math.round(w.pressure) + " hPa", w.pressure < 1005 ? "Low" : w.pressure > 1022 ? "High" : "Normal"},
                {"UV index", String.valueOf(Math.round(w.dUv[0])), uvName(w.dUv[0])},
                {"Chance of rain", w.dPop[0] + "%", w.dPop[0] >= 60 ? "Likely" : w.dPop[0] >= 20 ? "Possible" : "Unlikely"},
            };
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG), st = new Paint(Paint.ANTI_ALIAS_FLAG);
            st.setStyle(Paint.Style.STROKE); st.setColor(0x22FFFFFF); st.setStrokeWidth(dp(cx, 1));
            Paint a = tp(dp(cx, 12), 0xBBFFFFFF, false), b = tp(dp(cx, 24), 0xFFFFFFFF, true), d = tp(dp(cx, 12), 0xAAFFFFFF, false);
            
            for (int i = 0; i < 6; i++) {
                int col = i % 2, row = i / 2;
                float x = (col == 0) ? 0 : W - tw, y = row * (th + gap);
                RectF r = new RectF(x, y, x + tw, y + th);
                bg.setColor(0x33000000);
                c.drawRoundRect(r, dp(cx, 18), dp(cx, 18), bg);
                c.drawRoundRect(r, dp(cx, 18), dp(cx, 18), st);
                float rx = x + dp(cx, 14);
                c.drawText(t[i][0], rx, y + dp(cx, 25), a);
                c.drawText(t[i][1], rx, y + dp(cx, 58), b);
                c.drawText(t[i][2], rx, y + dp(cx, 80), d);
            }
        }
        static String uvName(double u) { return u < 3 ? "Low" : u < 6 ? "Moderate" : u < 8 ? "High" : u < 11 ? "Very high" : "Extreme"; }
    }

    /** "Current weather": 3x3 grid, thin icons, light numbers. */
    public static class NowGrid extends Base {
        public NowGrid(Context c) { super(c); }
        float rowH() { return dp(getContext(), 84); }
        @Override protected void onMeasure(int a, int b) { setMeasuredDimension(MeasureSpec.getSize(a), (int) (rowH() * 3 + dp(getContext(), 8))); }
        static Paint line(float sw) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(sw); p.setColor(0xDDFFFFFF); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); return p; }
        static void drop(Canvas c, float x, float y, float r, Paint p) {
            Path q = new Path(); q.moveTo(x, y - r * 1.2f);
            q.cubicTo(x + r * 0.2f, y - r * 0.6f, x + r, y - r * 0.1f, x + r, y + r * 0.35f);
            q.arcTo(new RectF(x - r, y - r * 0.35f, x + r, y + r * 1.35f), 0, 180);
            q.cubicTo(x - r, y - r * 0.1f, x - r * 0.2f, y - r * 0.6f, x, y - r * 1.2f);
            c.drawPath(q, p);
        }
        /** Icon i centred at (x,y) with half-size r. */
        static void icon(Canvas c, int i, float x, float y, float r, double dir) {
            Paint p = line(r * 0.14f);
            switch (i) {
                case 0: case 1: // thermometer
                    c.drawRoundRect(new RectF(x - r * 0.25f, y - r, x + r * 0.25f, y + r * 0.35f), r * 0.25f, r * 0.25f, p);
                    c.drawCircle(x, y + r * 0.6f, r * 0.4f, p);
                    c.drawLine(x, y - r * 0.2f, x, y + r * 0.5f, p);
                    if (i == 1) { c.drawLine(x + r * 0.6f, y - r * 0.7f, x + r * 0.95f, y - r * 0.7f, p); c.drawLine(x + r * 0.6f, y - r * 0.2f, x + r * 0.95f, y - r * 0.2f, p); }
                    break;
                case 2: drop(c, x, y, r * 0.6f, p); c.drawLine(x - r * 0.9f, y + r * 0.95f, x + r * 0.9f, y + r * 0.95f, p); break;
                case 3: { // cloud
                    Path q = new Path();
                    q.moveTo(x - r * 0.7f, y + r * 0.6f);
                    q.arcTo(new RectF(x - r, y - r * 0.1f, x - r * 0.2f, y + r * 0.6f), 90, 180);
                    q.arcTo(new RectF(x - r * 0.6f, y - r * 0.7f, x + r * 0.35f, y + r * 0.25f), 180, 200);
                    q.arcTo(new RectF(x + r * 0.05f, y - r * 0.25f, x + r, y + r * 0.6f), 260, 190);
                    q.close(); c.drawPath(q, p); break; }
                case 4: { // wind arrow, rotated to direction the wind blows towards
                    c.save(); c.rotate((float) (dir + 180), x, y);
                    c.drawLine(x, y + r * 0.9f, x, y - r * 0.9f, p);
                    c.drawLine(x, y - r * 0.9f, x - r * 0.45f, y - r * 0.35f, p);
                    c.drawLine(x, y - r * 0.9f, x + r * 0.45f, y - r * 0.35f, p);
                    c.restore(); break; }
                case 5: { // gauge
                    c.drawArc(new RectF(x - r, y - r, x + r, y + r), 140, 260, false, p);
                    c.drawLine(x, y, x + r * 0.5f, y - r * 0.45f, p);
                    c.drawCircle(x, y, r * 0.1f, p); break; }
                case 6: drop(c, x, y - r * 0.1f, r * 0.62f, p); c.drawLine(x - r * 0.25f, y + r * 0.35f, x + r * 0.25f, y + r * 0.35f, p); c.drawLine(x - r * 0.15f, y + r * 0.0f, x + r * 0.15f, y + r * 0.0f, p); break;
                case 7: drop(c, x, y - r * 0.1f, r * 0.62f, p); c.drawCircle(x, y + r * 0.35f, r * 0.12f, p); break;
                case 8: { // sun
                    c.drawCircle(x, y, r * 0.42f, p);
                    for (int k = 0; k < 8; k++) { double a = k * Math.PI / 4; c.drawLine(x + (float) Math.cos(a) * r * 0.68f, y + (float) Math.sin(a) * r * 0.68f, x + (float) Math.cos(a) * r * 0.98f, y + (float) Math.sin(a) * r * 0.98f, p); }
                    break; }
            }
        }
        @Override protected void onDraw(Canvas c) {
            if (w == null) return;
            Context cx = getContext();
            float W = getWidth(), cw = W / 3f, rh = rowH();
            String[] lab = {"Temp", "Feels like", "Precipitation", "Cloud cover", "Wind", "Pressure", "Humidity", "Dew point", "UV index"};
            String[] val = {Fmt.tempNum(w.temp), Fmt.tempNum(w.feels), String.format(java.util.Locale.US, "%.1f", w.precip).replace(".0", ""), w.cloud + "", Math.round(w.wind) + "", Math.round(w.pressure) + "", w.hum + "", Fmt.tempNum(w.dew), Math.round(w.uvNow) + ""};
            String[] unit = {Fmt.unitLabel(), Fmt.unitLabel(), " mm", "%", " km/h", " hPa", "%", Fmt.unitLabel(), "/11"};
            Paint a = tp(dp(cx, 10.5f), 0xBBFFFFFF, false), big = tp(dp(cx, 28), 0xFFFFFFFF, false), un = tp(dp(cx, 12), 0xCCFFFFFF, false);
            big.setTypeface(Fonts.light);
            for (int i = 0; i < 9; i++) {
                int col = i % 3, row = i / 3;
                float x = col * cw + dp(cx, 12), y = row * rh + dp(cx, 6);
                icon(c, i, x + dp(cx, 8), y + dp(cx, 16), dp(cx, 8), w.windDir);
                c.drawText(lab[i], x + dp(cx, 22), y + dp(cx, 20), a);
                float by = y + dp(cx, 58);
                c.drawText(val[i], x, by, big);
                float vw = big.measureText(val[i]);
                String u = unit[i];
                if (i == 4) { c.drawText(u, x + vw, by, un); c.drawText(Wx.compass(w.windDir), x + vw + un.measureText(u) + dp(cx, 4), by - dp(cx, 14), un); }
                else c.drawText(u, x + vw, by - (u.startsWith("\u00B0") || u.equals("%") ? dp(cx, 10) : 0), un);
            }
        }
    }

    /** "Air Quality": ring + 24 h bar strip (US AQI, CAMS model). */
    public static class AirCard extends Base {
        public AirCard(Context c) { super(c); }
        @Override protected void onMeasure(int a, int b) { setMeasuredDimension(MeasureSpec.getSize(a), (int) dp(getContext(), 300)); }
        @Override protected void onDraw(Canvas c) {
            if (w == null) return;
            Context cx = getContext();
            float W = getWidth();
            Wx.Aq q = w.aq;
            // v2.93: even with no feed at all the card keeps its shape - the ring, the category and
            // the hourly chart - and says what it does not know instead of collapsing to a line of
            // text. Only the reading is withheld: a dash in the ring, and no bar where the model
            // has nothing to say.
            final double[] v = q == null ? new double[0] : q.v;
            final double cur = q == null ? -1 : q.cur;
            boolean blank = q == null || cur < 0 || Wx.aqBlankNow(q, Wx.nowL(w));
            float R = dp(cx, 52), ccx = dp(cx, 16) + R + dp(cx, 4), ccy = dp(cx, 66);
            Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG); ring.setStyle(Paint.Style.STROKE); ring.setStrokeWidth(dp(cx, 9)); ring.setStrokeCap(Paint.Cap.ROUND);
            RectF rr = new RectF(ccx - R, ccy - R, ccx + R, ccy + R);
            ring.setColor(0x22FFFFFF); c.drawCircle(ccx, ccy, R, ring);
            if (!blank) {
                ring.setColor(Wx.aqColor(cur));
                c.drawArc(rr, -90, 360f * (float) Math.min(1, Math.max(0.04, cur / 300.0)), false, ring);
            }
            Paint n = tp(dp(cx, 36), 0xFFFFFFFF, false); n.setTypeface(Fonts.light); n.setTextAlign(Paint.Align.CENTER);
            c.drawText(blank ? "--" : Math.round(cur) + "", ccx, ccy + dp(cx, 6), n);
            Paint s = tp(dp(cx, 12), 0xCCFFFFFF, false); s.setTextAlign(Paint.Align.CENTER);
            c.drawText("US AQI", ccx, ccy + dp(cx, 26), s);
            float tx = ccx + R + dp(cx, 22);
            Paint cat = tp(dp(cx, 19), 0xFFFFFFFF, true);
            String nm = blank ? "No data" : Wx.aqName(cur);
            android.text.StaticLayout sl = new android.text.StaticLayout(nm, new android.text.TextPaint(cat), (int) (W - tx - dp(cx, 14)), android.text.Layout.Alignment.ALIGN_NORMAL, 1f, 0, false);
            c.save(); c.translate(tx, ccy - dp(cx, 34)); sl.draw(c); c.restore();
            Paint cap = tp(dp(cx, 11), 0x99FFFFFF, false);
            String[] lines = {"Model data (CAMS), may differ", "from other apps. Scale: US AQI."};
            float cy2 = ccy - dp(cx, 34) + sl.getHeight() + dp(cx, 14);
            for (String l : lines) { c.drawText(l, tx, cy2, cap); cy2 += dp(cx, 15); }
            // 24 h strip
            float sx = dp(cx, 16), ex = W - dp(cx, 16), top = dp(cx, 156), bot = dp(cx, 262);
            Paint hd = tp(dp(cx, 12), 0xBBFFFFFF, true); c.drawText("Today, hour by hour", sx, dp(cx, 144), hd);
            int n24 = Math.min(24, v.length);
            double mx = 100; for (int i = 0; i < n24; i++) mx = Math.max(mx, v[i]);
            float bw = (ex - sx) / 24f;
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            long now = Wx.nowL(w); int nh = (int) ((((now % 86400) + 86400) % 86400) / 3600);
            if (nh > 23) nh = 23;
            float nhH = dp(cx, 3);
            for (int i = 0; i < n24; i++) {
                // v2.94: back to the bar strip of 2.85 - every hour that has a value gets a bar,
                // a zero included, at no less than 3dp. Only a missing hour (negative) is skipped.
                // The current reading is what carries the honesty: a dash when there is no data.
                if (v[i] < 0) continue;
                float h = (float) (v[i] / mx) * (bot - top);
                h = Math.max(h, dp(cx, 3));
                if (i == nh) nhH = h;
                bp.setColor(Wx.aqColor(v[i]));
                float x0 = sx + i * bw + bw * 0.14f, x1 = sx + (i + 1) * bw - bw * 0.14f;
                c.drawRoundRect(new RectF(x0, bot - h, x1, bot), bw * 0.3f, bw * 0.3f, bp);
            }
            {   // the "now" outline stays, even on an empty chart
                Paint o = NowGrid.line(dp(cx, 1.5f)); o.setColor(0xFFFFFFFF);
                float x0 = sx + nh * bw + bw * 0.14f, x1 = sx + (nh + 1) * bw - bw * 0.14f;
                c.drawRoundRect(new RectF(x0 - 1, bot - nhH - 1, x1 + 1, bot + 1), bw * 0.3f, bw * 0.3f, o);
            }
            Paint ax = tp(dp(cx, 9.5f), 0x99FFFFFF, false); ax.setTextAlign(Paint.Align.CENTER);
            for (int h = 0; h < 24; h += 3) c.drawText(Fmt.hour(h * 3600L).replace(":00", "").replace(" ", ""), sx + (h + 0.5f) * bw, bot + dp(cx, 18), ax);
            Paint nt = tp(dp(cx, 10), 0x88FFFFFF, false);
            c.drawText("White outline = now", sx, bot + dp(cx, 36), nt);
        }

    }

    /** v2.94: the settings gear as its own button, for the card's title line. */
    /** v3.10 test build: the small station glyph on the home card: a globe with an orbit and a dot. */
    public static class IssGlyph extends View {
        public IssGlyph(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float r = Math.min(w, h) * 0.32f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.3f * d);
            p.setColor(0xCCFFFFFF);
            c.drawCircle(cx, cy, r, p);
            p.setColor(0x66FFFFFF);
            p.setStrokeWidth(1.0f * d);
            c.drawOval(new RectF(cx - r * 0.42f, cy - r, cx + r * 0.42f, cy + r), p);
            c.drawLine(cx - r, cy, cx + r, cy, p);
            c.save();
            c.rotate(-22, cx, cy);
            p.setColor(0xFFFFC83D);
            p.setStrokeWidth(1.3f * d);
            c.drawOval(new RectF(cx - r * 1.45f, cy - r * 0.60f, cx + r * 1.45f, cy + r * 0.60f), p);
            c.restore();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFE08A);
            c.drawCircle(cx + r * 1.20f, cy - r * 0.40f, 2.6f * d, p);
        }
    }

    public static class GearBtn extends View {
        public GearBtn(Context c) { super(c); setClickable(true); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            PrayerCard.gear(c, w / 2f, h / 2f, dp(getContext(), 10), 0xCCFFFFFF);
        }
    }

    /** Tiny round icon buttons drawn in code. */
    public static class IconBtn extends View {
        final int kind; // 0 list, 1 refresh, 2 compass
        public IconBtn(Context c, int kind) { super(c); this.kind = kind; setClickable(true); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2, u = Math.min(w, h) / 2;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(isPressed() ? 0x55FFFFFF : 0x33000000);
            c.drawCircle(cx, cy, u, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(u * 0.1f); p.setColor(0xFFFFFFFF); p.setStrokeCap(Paint.Cap.ROUND);
            if (kind == 2) {
                // v3.02: the compass - a needle with its north half filled
                p.setStrokeWidth(u * 0.09f);
                c.drawLine(cx, cy + u * 0.5f, cx, cy - u * 0.5f, p);
                Path head = new Path();
                head.moveTo(cx, cy - u * 0.62f);
                head.lineTo(cx - u * 0.24f, cy - u * 0.05f);
                head.lineTo(cx + u * 0.24f, cy - u * 0.05f);
                head.close();
                p.setStyle(Paint.Style.FILL);
                c.drawPath(head, p);
                p.setStyle(Paint.Style.STROKE);
                c.drawCircle(cx, cy, u * 0.62f, p);
            } else if (kind == 0) {
                for (int i = -1; i <= 1; i++) c.drawLine(cx - u * 0.35f, cy + i * u * 0.3f, cx + u * 0.45f, cy + i * u * 0.3f, p);
            } else {
                // two circular arrows
                p.setStrokeWidth(u * 0.085f);
                float R = u * 0.42f;
                RectF r = new RectF(cx - R, cy - R, cx + R, cy + R);
                p.setStyle(Paint.Style.STROKE);
                c.drawArc(r, -70, 140, false, p);
                c.drawArc(r, 110, 140, false, p);
                p.setStyle(Paint.Style.FILL);
                for (int k = 0; k < 2; k++) {
                    double ang = Math.toRadians(70 + 180 * k);
                    float ex = cx + (float) (R * Math.cos(ang)), ey = cy + (float) (R * Math.sin(ang));
                    float tx = (float) (-Math.sin(ang)), ty = (float) Math.cos(ang); // clockwise tangent
                    float nx = (float) Math.cos(ang), ny = (float) Math.sin(ang);
                    float s = u * 0.2f;
                    Path a = new Path();
                    a.moveTo(ex + tx * s * 1.1f, ey + ty * s * 1.1f);
                    a.lineTo(ex + nx * s * 0.8f - tx * s * 0.2f, ey + ny * s * 0.8f - ty * s * 0.2f);
                    a.lineTo(ex - nx * s * 0.8f - tx * s * 0.2f, ey - ny * s * 0.8f - ty * s * 0.2f);
                    a.close();
                    c.drawPath(a, p);
                }
            }
        }
    }

    /** Dots showing which place is selected. */
    public static class Dots extends View {
        public int n = 1, sel = 0;
        public Dots(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float r = dp(getContext(), 3.2f), gap = dp(getContext(), 11), total = (n - 1) * gap;
            for (int i = 0; i < n; i++) {
                p.setColor(i == sel ? 0xFFFFFFFF : 0x66FFFFFF);
                c.drawCircle(getWidth() / 2f - total / 2 + i * gap, getHeight() / 2f, i == sel ? r * 1.2f : r, p);
            }
        }
    }

    /**
     * v3.02: the compass rose.
     *
     * The card turns with the phone: it is drawn rotated by -heading, so the letter N always sits
     * at true north on the screen. Each mode carries one gold arrow, drawn the same way and at the
     * same size: in true-north mode it points at magnetic north (the model's declination away from
     * N), in Qibla mode at the Kaaba, where it locks bright when the phone is within two degrees.
     *
     * Everything drawn comes from the sensors or from Geomag; there is no placeholder needle. With
     * no heading yet the card is drawn without one, and the centre reads --.
     */
    public static class CompassDial extends View {
        public float heading = Float.NaN;      // where the top of the phone points, degrees from true north
        public float declination = Float.NaN;  // degrees east: magnetic north is this far clockwise of N
        public float qibla = Float.NaN;        // bearing to the Kaaba from the current position
        public int mode = 0;                   // 0 true north, 1 Qibla
        public boolean aligned;
        public float tilt = 0f;                // degrees away from flat, for the "hold it flat" hint
        public CompassDial(Context c) { super(c); }

        @Override protected void onMeasure(int a, int b) {
            // v3.03: the rose is a square of 70% of the width it is offered - so it grows on a big
            // screen and stays clear of the cards on a small one - and never more than half the
            // screen height, so the heading and Qibla cards stay in view under it on an A51.
            int w = MeasureSpec.getSize(a);
            int cap = (int) (getContext().getResources().getDisplayMetrics().heightPixels * 0.50f);
            int size = Math.min(Math.round(w * 0.70f), cap);
            setMeasuredDimension(size, size);
        }

        static float norm(float d) { return ((d % 360f) + 360f) % 360f; }

        /**
         * The arrow both modes share: a gold shaft and head. In Qibla mode the Kaaba sits at the tip;
         * the true-north arrow carries no marker (v3.04). relDeg is the bearing measured clockwise
         * from the top of the screen, so the caller passes the direction minus the heading.
         */
        void arrow(Canvas c, float mx, float my, float R, float relDeg, boolean bright, int marker) {
            Context cx = getContext();
            double a = Math.toRadians(relDeg);
            float ux = (float) Math.sin(a), uy = (float) -Math.cos(a);
            float tail = R * 0.26f, tip = R * 0.62f;
            if (bright) {
                Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
                g.setShader(new RadialGradient(mx + ux * tip, my + uy * tip, R * 0.55f, 0x55FFC83D, 0x00FFC83D, Shader.TileMode.CLAMP));
                c.drawCircle(mx + ux * tip, my + uy * tip, R * 0.55f, g);
                g.setShader(null);
            }
            Paint pa = new Paint(Paint.ANTI_ALIAS_FLAG);
            pa.setColor(bright ? 0xFFFFE08A : 0xFFFFC83D);
            pa.setStrokeWidth(dp(cx, 6)); pa.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(mx + ux * tail, my + uy * tail, mx + ux * (tip - dp(cx, 12)), my + uy * (tip - dp(cx, 12)), pa);
            Path head = new Path();
            head.moveTo(mx + ux * (tip + dp(cx, 6)), my + uy * (tip + dp(cx, 6)));
            head.lineTo(mx + ux * (tip - dp(cx, 16)) - uy * dp(cx, 11), my + uy * (tip - dp(cx, 16)) + ux * dp(cx, 11));
            head.lineTo(mx + ux * (tip - dp(cx, 16)) + uy * dp(cx, 11), my + uy * (tip - dp(cx, 16)) - ux * dp(cx, 11));
            head.close();
            pa.setStyle(Paint.Style.FILL);
            c.drawPath(head, pa);
            if (marker != 1) return;   // v3.04: the true-north arrow carries no marker, just the head
            float kx = mx + ux * (tip + dp(cx, 9)), ky = my + uy * (tip + dp(cx, 9));
            {
                // the Kaaba: a small square with the kiswa band
                float ks = dp(cx, 8);
                Paint pk = new Paint(Paint.ANTI_ALIAS_FLAG);
                pk.setColor(0xFF10141C);
                c.drawRoundRect(new RectF(kx - ks, ky - ks, kx + ks, ky + ks), dp(cx, 2), dp(cx, 2), pk);
                pk.setStyle(Paint.Style.STROKE); pk.setStrokeWidth(dp(cx, 1)); pk.setColor(0xFFFFC83D);
                c.drawRoundRect(new RectF(kx - ks, ky - ks, kx + ks, ky + ks), dp(cx, 2), dp(cx, 2), pk);
                pk.setStyle(Paint.Style.FILL);
                c.drawRect(new RectF(kx - ks, ky - dp(cx, 2.5f), kx + ks, ky + dp(cx, 0.5f)), pk);
            }
        }
        static String cardinal(float deg) {
            String[] n = {"N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"};
            return n[Math.round(norm(deg) / 22.5f) % 16];
        }

        @Override protected void onDraw(Canvas c) {
            Context cx = getContext();
            float W = getWidth(), H = getHeight();
            float mx = W / 2f, my = H / 2f;
            float R = Math.min(W, H) / 2f - dp(cx, 8);
            boolean have = !Float.isNaN(heading);
            float rot = have ? heading : 0f;

            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0x2E000000);
            c.drawCircle(mx, my, R, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(cx, 1)); p.setColor(0x33FFFFFF);
            c.drawCircle(mx, my, R, p);
            p.setStyle(Paint.Style.FILL);

            c.save();
            c.rotate(-rot, mx, my);

            // ticks: every 5 degrees, longer every 15 and 30
            for (int d = 0; d < 360; d += 5) {
                double a = Math.toRadians(d);
                float sx = (float) Math.sin(a), sy = (float) -Math.cos(a);
                boolean major = d % 30 == 0, mid = d % 15 == 0;
                float r0 = R - dp(cx, major ? 17 : mid ? 12 : 7);
                p.setColor(major ? 0xCCFFFFFF : 0x66FFFFFF);
                p.setStrokeWidth(dp(cx, major ? 1.8f : 1f));
                c.drawLine(mx + sx * r0, my + sy * r0, mx + sx * (R - dp(cx, 2.5f)), my + sy * (R - dp(cx, 2.5f)), p);
            }

            // cardinal letters and the numbers between them, each turned back upright so the card
            // stays readable at any rotation
            String[] card = {"N", "E", "S", "W"};
            Paint pl = tp(dp(cx, 17), 0xFFFFFFFF, true);
            pl.setTextAlign(Paint.Align.CENTER);
            for (int k = 0; k < 4; k++) {
                double a = Math.toRadians(k * 90);
                float lx = mx + (float) Math.sin(a) * (R - dp(cx, 30));
                float ly = my - (float) Math.cos(a) * (R - dp(cx, 30)) + dp(cx, 6);
                c.save(); c.rotate(rot, lx, ly);
                pl.setColor(k == 0 ? 0xFFFFC83D : 0xE6FFFFFF);
                c.drawText(card[k], lx, ly, pl);
                c.restore();
            }
            Paint pn = tp(dp(cx, 11.5f), 0xB8FFFFFF, false);
            pn.setTextAlign(Paint.Align.CENTER);
            for (int d = 30; d < 360; d += 30) {
                if (d % 90 == 0) continue;
                double a = Math.toRadians(d);
                float lx = mx + (float) Math.sin(a) * (R - dp(cx, 31));
                float ly = my - (float) Math.cos(a) * (R - dp(cx, 31)) + dp(cx, 4);
                c.save(); c.rotate(rot, lx, ly);
                c.drawText(String.valueOf(d), lx, ly, pn);
                c.restore();
            }

            c.restore();

            // v3.03: one arrow per mode, drawn the same way and at the same size. In Qibla mode it
            // points at the Kaaba; in true-north mode at magnetic north. It turns with the phone, not
            // with the card, so the tip always shows which way to turn.
            if (have) {
                if (mode == 1 && !Float.isNaN(qibla)) {
                    float rel = (float) ((qibla - heading + 540) % 360 - 180);
                    arrow(c, mx, my, R, rel, aligned, 1);
                } else if (mode == 0) {
                    float d = Float.isNaN(declination) ? 0f : declination;
                    float rel = (float) ((d - heading + 540) % 360 - 180);
                    arrow(c, mx, my, R, rel, false, 0);
                }
            }

            // v3.03: the centre is two short lines - the degrees with their sixteen-point letter,
            // then a one- or two-word description - and both are fitted inside the clear middle of
            // the rose (the tick numbers sit at R-31dp) instead of running into them.
            String deg = have ? String.valueOf(Math.round(norm(heading))) + "\u00B0" : "--\u00B0";
            String let = have ? cardinal(heading) : "";
            Paint pdeg = tp(dp(cx, 34), 0xFFFFFFFF, false);
            pdeg.setTypeface(Fonts.light);
            pdeg.setTextAlign(Paint.Align.LEFT);
            Paint plet = tp(dp(cx, 13), 0xFFFFFFff, true);
            plet.setTextAlign(Paint.Align.LEFT);
            float size = dp(cx, 34);
            float wDeg = pdeg.measureText(deg);
            float wLet = let.length() > 0 ? plet.measureText(let) + dp(cx, 6) : 0;
            while (wDeg + wLet > R * 1.30f && size > dp(cx, 22)) {
                size -= dp(cx, 1); pdeg.setTextSize(size); wDeg = pdeg.measureText(deg);
            }
            float x0 = mx - (wDeg + wLet) / 2f;
            c.drawText(deg, x0, my + dp(cx, 9), pdeg);
            if (wLet > 0) c.drawText(let, x0 + wDeg + dp(cx, 6), my + dp(cx, 9), plet);
            String sub = !have ? "waiting for the sensors"
                : (mode == 0 ? "true north" : (aligned ? "facing the Qibla" : "turn to the Qibla"));
            Paint pcn = tp(dp(cx, 11.5f), 0xCCFFFFFF, true);
            pcn.setTextAlign(Paint.Align.CENTER);
            float ds = dp(cx, 11.5f);
            while (pcn.measureText(sub) > R * 1.10f && ds > dp(cx, 9)) { ds -= dp(cx, 0.5f); pcn.setTextSize(ds); }
            c.drawText(sub, mx, my + dp(cx, 28), pcn);
        }
    }

    /**
     * v3.03: the small rose on the main screen's compass card. It is the same idea as the compass
     * screen's dial, at card size: a ring of ticks with N marked, and a needle pointing at true
     * north for the heading the phone currently has. With no reading yet there is no needle.
     */
    public static class MiniCompass extends View {
        public float heading = Float.NaN;
        public MiniCompass(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            Context cx = getContext();
            float w = getWidth(), h = getHeight();
            float mx = w / 2f, my = h / 2f, R = Math.min(w, h) / 2f - dp(cx, 1.5f);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0x33FFFFFF);
            c.drawCircle(mx, my, R, p);
            p.setStyle(Paint.Style.STROKE);
            for (int d = 0; d < 360; d += 30) {
                double a = Math.toRadians(d);
                float sx = (float) Math.sin(a), sy = (float) -Math.cos(a);
                p.setColor(d == 0 ? 0xFFFFC83D : 0x77FFFFFF);
                p.setStrokeWidth(dp(cx, d == 0 ? 1.8f : 1f));
                c.drawLine(mx + sx * (R - dp(cx, 4.5f)), my + sy * (R - dp(cx, 4.5f)),
                           mx + sx * (R - dp(cx, 0.5f)), my + sy * (R - dp(cx, 0.5f)), p);
            }
            Paint pt = tp(dp(cx, 9.5f), 0xFFFFC83D, true);
            pt.setTextAlign(Paint.Align.CENTER);
            c.drawText("N", mx, my - R + dp(cx, 13), pt);
            if (!Float.isNaN(heading)) {
                double a = Math.toRadians(-heading);
                float ux = (float) Math.sin(a), uy = (float) -Math.cos(a);
                Paint n = new Paint(Paint.ANTI_ALIAS_FLAG);
                n.setStrokeWidth(dp(cx, 2.6f)); n.setStrokeCap(Paint.Cap.ROUND);
                n.setColor(0xFFFF6B5A);
                c.drawLine(mx + ux * R * 0.22f, my + uy * R * 0.22f, mx + ux * R * 0.74f, my + uy * R * 0.74f, n);
                n.setColor(0x99D0D8E8);
                c.drawLine(mx - ux * R * 0.22f, my - uy * R * 0.22f, mx - ux * R * 0.55f, my - uy * R * 0.55f, n);
            }
            p.setStyle(Paint.Style.FILL); p.setColor(0xFFFFFFFF);
            c.drawCircle(mx, my, dp(cx, 2.2f), p);
        }
    }
}
