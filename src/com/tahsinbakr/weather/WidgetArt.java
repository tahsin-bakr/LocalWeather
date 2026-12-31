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

import android.graphics.*;
import java.util.Date;
import java.util.Locale;

/** Pieces of the home-screen widget, drawn in dp units (canvas scaled by density). */
public class WidgetArt {
    static Paint tp(Typeface f, float size, int color, float den) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(f); p.setTextSize(size); p.setColor(color);
        p.setShadowLayer(4f, 0, 1.2f, 0xB0000000);
        return p;
    }

    /** Draws the state icon: sun, moon with the real phase, clouds, fog, rain, snow, storm, or wind when it is windy. */
    static void stateIcon(Canvas c, float cx, float cy, float r, Wx.Weather w) {
        int k = Wx.kind(w.code);
        if (w.wind >= 30 && k <= 2) windIcon(c, cx, cy, r);
        else Art.icon(c, cx, cy, r, w.code, w.isDay == 1); // v2.9: white clouds again
    }

    static void windIcon(Canvas c, float cx, float cy, float r) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(r * 0.15f); p.setColor(0xFFE6EEF8);
        p.setShadowLayer(3f, 0, 1f, 0xB0000000);
        float x0 = cx - r * 0.95f, rad = r * 0.26f;
        // top line curls up
        float y = cy - r * 0.6f, x1 = cx + r * 0.75f;
        Path q = new Path(); q.moveTo(x0, y); q.lineTo(x1 - rad, y);
        q.arcTo(new RectF(x1 - 2 * rad, y - 2 * rad, x1, y), 90, -270); c.drawPath(q, p);
        // middle line straight and long
        c.drawLine(x0 - r * 0.1f, cy, cx + r * 0.95f, cy, p);
        // bottom line curls down
        y = cy + r * 0.6f; x1 = cx + r * 0.6f;
        q = new Path(); q.moveTo(x0 + r * 0.2f, y); q.lineTo(x1 - rad, y);
        q.arcTo(new RectF(x1 - 2 * rad, y, x1, y + 2 * rad), -90, 270); c.drawPath(q, p);
    }

    static void refreshGlyph(Canvas c, float cx, float cy, float R) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF); p.setStrokeWidth(R * 0.26f); p.setStrokeCap(Paint.Cap.ROUND);
        p.setShadowLayer(3f, 0, 1f, 0xB0000000);
        p.setStyle(Paint.Style.STROKE);
        RectF r = new RectF(cx - R, cy - R, cx + R, cy + R);
        c.drawArc(r, -70, 140, false, p);
        c.drawArc(r, 110, 140, false, p);
        p.setStyle(Paint.Style.FILL);
        for (int k = 0; k < 2; k++) {
            double an = Math.toRadians(70 + 180 * k);
            float ex = cx + (float) (R * Math.cos(an)), ey = cy + (float) (R * Math.sin(an));
            float tx = (float) -Math.sin(an), ty = (float) Math.cos(an), nx = (float) Math.cos(an), ny = (float) Math.sin(an), s = R * 0.47f;
            Path a = new Path();
            a.moveTo(ex + tx * s * 1.1f, ey + ty * s * 1.1f);
            a.lineTo(ex + nx * s * 0.8f - tx * s * 0.2f, ey + ny * s * 0.8f - ty * s * 0.2f);
            a.lineTo(ex - nx * s * 0.8f - tx * s * 0.2f, ey - ny * s * 0.8f - ty * s * 0.2f);
            a.close();
            c.drawPath(a, p);
        }
    }

    /** Manual Hijri correction in days (-1, 0, +1), set by WidgetProvider.build from the saved choice. */
    public static int hijriAdj = 0;

    /** Result of laying the widget out for a real size (all numbers in dp). */
    public static class Lay {
        public Bitmap bmp; public float cs, ck, pmSize, pmPad, pad, ytop, glyphCx, glyphCy;
    }

    /**
     * Draws everything except the live clock into one bitmap of the real widget size, and says where
     * the live clock (TextClock) has to sit so the two line up. Nothing here depends on the launcher's layout.
     */
    public static Lay compose(float den, float Wd, float Hd, String place, Wx.Weather w, boolean h24, Date date) { return compose(den, Wd, Hd, place, place, w, h24, date); }
    /** ref = the place text WITHOUT the street: the clock and date sizes follow it, exactly as in v2.24, so a street name never changes them. */
    public static Lay compose(float den, float Wd, float Hd, String place, String ref, Wx.Weather w, boolean h24, Date date) {
        Lay L = new Lay();
        // v2.24: data age. 3 h or older = dimmed with an "Updated <time>" mark. 24 h or older = no numbers at all.
        long ageMs = w != null && w.fetchedAt > 0 ? System.currentTimeMillis() - w.fetchedAt : 0;
        boolean stale = ageMs >= 170L * 60000, veryOld = ageMs >= 24L * 3600000;
        String staleLbl = "";
        if (stale) {
            java.util.Date fd = new java.util.Date(w.fetchedAt);
            boolean sameDay = new java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(fd).equals(new java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(date));
            staleLbl = (veryOld ? "No recent data \u00B7 " : "") + "Updated " + new java.text.SimpleDateFormat((sameDay ? "" : "EEE ") + (h24 ? "HH:mm" : "h:mm a"), Locale.ENGLISH).format(fd);
        }
        if (veryOld) w = null;
        // v2.35: two EQUAL halves. Left half = clock, date, Hijri date; right half = temperature + icon, place. Divider exactly in the middle.
        // Everything is centred in its own half, horizontally and vertically.
        final float m = 8f, half = Wd / 2f, leftAvail = half - 2 * m;
        String t = w != null ? Fmt.temp(w.temp) : "--\u00B0";
        String hj = "";
        try {
            long ed = date.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay();
            // v2.78: the widget's Hijri line is Arabic, as he wants it there. The screen carries the English line
            // above the Arabic one; a widget has room for one line, and that line is Arabic.
            hj = Hijri.ar(ed, hijriAdj);
        } catch (Throwable ignore) {}
        boolean hasH = hj.length() > 0 && Hd >= 60f;
        // v2.33: leave room for the Hijri line so a 1-row (4x1) widget shows everything
        float cs = Math.min(40.5f, (Hd - 14 - (hasH ? 15 : 0)) / 1.5f);
        Paint pc = new Paint(Paint.ANTI_ALIAS_FLAG), pm = new Paint(Paint.ANTI_ALIAS_FLAG);
        pc.setTypeface(Fonts.clock); pm.setTypeface(Fonts.regular);
        float cw, pmw, tw, lw, rw0 = half - 2 * m;
        String ds1 = new java.text.SimpleDateFormat("EEE, MMM d", Locale.ENGLISH).format(date);
        Paint pdm = new Paint(Paint.ANTI_ALIAS_FLAG);
        pdm.setTypeface(Fonts.thin);
        while (true) {
            pc.setTextSize(cs); pm.setTextSize(cs * 0.4f);
            cw = pc.measureText("00:00");
            pmw = h24 ? 0 : pm.measureText("PM") + 4;
            tw = pc.measureText(t);
            pdm.setTextSize(Math.max(11, cs * 0.43f));
            lw = Math.max(cw + pmw, pdm.measureText(ds1) + 2);
            if ((rw0 >= tw + 8 + 30 && lw <= leftAvail) || cs <= 21) break;   // the place name never takes part in this decision
            cs -= 1;
        }
        // the live clock is about 10% bigger and bold; it only grows while the left half still has the room
        float ck = cs * 1.10f;
        Paint pcb = new Paint(Paint.ANTI_ALIAS_FLAG); pcb.setTypeface(Fonts.clockBold);
        while (true) {
            pcb.setTextSize(ck);
            float lwB = Math.max(pcb.measureText("00:00") + pmw, pdm.measureText(ds1) + 2);
            if (ck <= cs * 0.92f || lwB <= leftAvail) { lw = lwB; break; }
            ck -= 0.5f;
        }
        float ds = Math.max(11, cs * 0.43f);
        float hz = 0.85f * ds;
        // left block, centred vertically: digits top (0.7 cs above the clock baseline) to the bottom of the last line
        float E = 0.7f * cs + (0.12f * cs + 0.8f * ds) + (hasH ? 1.45f * hz : 0.2f * ds);
        float vistop = (Hd - E) / 2f;
        float ytop = vistop - 0.35f * cs, yb = ytop + 1.05f * cs, yd = yb + 0.12f * cs + 0.8f * ds;
        L.cs = cs; L.ck = ck; L.pmSize = cs * 0.4f; L.pmPad = 0.35f * (cs - cs * 0.4f); L.pad = 0; L.ytop = ytop;   // pad 0: the layout centres the live clock in the left half
        L.glyphCx = Wd - 10f; L.glyphCy = 10f;
        Bitmap b = Bitmap.createBitmap((int) (Wd * den), (int) (Hd * den), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(den, den);
        float xl = Wd / 4f;
        // date and Hijri date, centred under the clock
        Paint pd = tp(Fonts.thin, ds, 0xFFFFFFFF, den);
        pd.setTextAlign(Paint.Align.CENTER);
        c.drawText(ds1, xl, yd, pd);
        if (hasH) {
            // v2.78: Arabic glyphs are not in the Poppins cut, so this one line uses the system face.
            Paint ph = tp(android.graphics.Typeface.DEFAULT, hz, 0xFFFFFFFF, den);
            String hs = fit(ph, hj, leftAvail, hz, 9f);
            float hsz = lastFit;
            ph.setTextSize(hsz); ph.setTextAlign(Paint.Align.CENTER);
            c.drawText(hs, xl, yd + 1.15f * hsz, ph);
        }
        // right half: temperature + icon on one centre line, place name under it; the group is centred vertically in the half
        float xr0 = half + m, xr1 = Wd - m, rw = Math.max(40, xr1 - xr0);
        float Er = 0.72f * cs + 0.28f * cs + 0.92f * ds;
        float topR = (Hd - Er) / 2f, ybR = topR + 0.72f * cs, ydR = ybR + 0.28f * cs + 0.72f * ds;
        Paint pp = tp(Fonts.thin, ds, 0xFFFFFFFF, den);
        String nm = clip(pp, stale && Hd < 80 ? staleLbl : (place == null ? "" : place), rw - 2);
        float box = Math.max(24, Math.min(Math.min(rw - tw - 8, 1.6f * cs), Hd - 8));
        float cy = ybR - 0.36f * cs, r = 0; boolean windyG = false;
        if (w != null) {
            float rMax = Math.max(10, Math.min(cy - 2, ydR - 0.78f * ds - cy));
            boolean windy = w.wind >= 30 && Wx.kind(w.code) <= 2; windyG = windy;
            int k = Wx.kind(w.code);
            float f = windy ? 0.9f : (k == 0 && w.isDay != 1) ? 1.5f : (k == 1 || k == 2) ? 1.3f : k == 7 ? 0.78f : 0.95f;
            r = Math.min(box / 2f * 0.95f, rMax * f);
        }
        float iw = w != null ? (windyG ? 2.1f : 1.8f) * r : 0;
        float total = tw + (w != null ? 8 + iw : 0);
        float mid = Wd * 0.75f, xs = mid - total / 2f;
        Paint pt = tp(Fonts.light, cs, stale ? 0x73FFFFFF : 0xFFFFFFFF, den);
        c.drawText(t, xs, ybR, pt);
        if (w != null) {
            if (stale) c.saveLayerAlpha(0, 0, Wd, Hd, 115);
            stateIcon(c, xs + tw + 8 + iw / 2f, cy, r, w);
            if (stale) c.restore();
        }
        if (stale && Hd >= 80) {
            Paint ps = tp(Fonts.regular, 9.5f, 0xFFFFC107, den);
            ps.setTextAlign(Paint.Align.RIGHT);
            c.drawText(staleLbl, Wd - 22f, L.glyphCy + 3.5f, ps);
        }
        float nmW = pp.measureText(nm), nmX = Math.max(xr0, Math.min(mid - nmW / 2f, xr1 - nmW));
        c.drawText(nm, nmX, ydR, pp);
        // very thin divider exactly in the middle
        Paint dv = new Paint(Paint.ANTI_ALIAS_FLAG);
        dv.setColor(0x4DFFFFFF); dv.setStrokeWidth(0.6f); dv.setStyle(Paint.Style.STROKE);
        c.drawLine(half, Hd * 0.2f, half, Hd * 0.8f, dv);
        refreshGlyph(c, L.glyphCx, L.glyphCy, 5.6f);
        L.bmp = b;
        return L;
    }

    /** v2.28: fixed text size. Too long: drop trailing ", part"s first (keeps whole words), then cut at a word and add an ellipsis. */
    static String clip(Paint p, String s, float maxW) {
        if (s == null) return "";
        while (p.measureText(s) > maxW) {
            int c = s.lastIndexOf(", ");
            if (c <= 0) break;
            s = s.substring(0, c);
        }
        if (p.measureText(s) <= maxW) return s;
        String cut = s;
        while (cut.length() > 1 && p.measureText(cut + "\u2026") > maxW) cut = cut.substring(0, cut.length() - 1);
        int sp = cut.lastIndexOf(' ');
        if (sp >= 6) cut = cut.substring(0, sp);   // end on a whole word when that keeps a useful amount
        return cut.trim() + "\u2026";
    }

    static float lastFit;
    static String fit(Paint p, String s, float maxW, float size, float min) {
        float ps = size;
        p.setTextSize(ps);
        while (ps > min && p.measureText(s) > maxW) { ps -= 0.5f; p.setTextSize(ps); }
        lastFit = ps;
        String full = s;
        while (s.length() > 1 && p.measureText(s) > maxW) s = s.substring(0, s.length() - 1);
        if (!s.equals(full) && s.length() > 1) s = s.substring(0, s.length() - 1).trim() + "\u2026";
        return s;
    }
}
