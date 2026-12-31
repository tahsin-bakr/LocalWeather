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
import java.util.Random;

/** All artwork is drawn in code: sky backgrounds, weather icons, moon. Depends only on Canvas/Paint/Path. */
public class Art {
    public static boolean tint = false; // widget: softly coloured clouds
    public static boolean noBody = false; // widget: the icon already shows the sun/moon
    public static double moonPhase = 0.5; // set by the caller (0 new, 0.5 full)

    static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int ar = a >> 24 & 255, rr = a >> 16 & 255, gg = a >> 8 & 255, bb = a & 255;
        int br = b >> 24 & 255, r2 = b >> 16 & 255, g2 = b >> 8 & 255, b2 = b & 255;
        return ((int) (ar + (br - ar) * t) << 24) | ((int) (rr + (r2 - rr) * t) << 16) | ((int) (gg + (g2 - gg) * t) << 8) | (int) (bb + (b2 - bb) * t);
    }
    static int alpha(int c, float a) { return ((int) (255 * Math.max(0, Math.min(1, a))) << 24) | (c & 0xFFFFFF); }

    /** weights {night, dawn, day, dusk} summing to 1. */
    public static float[] weights(long now, long rise, long set) {
        float night = 0, dawn = 0, day = 0, dusk = 0;
        long tw = 50 * 60;
        if (now < rise - tw || now > set + tw) night = 1;
        else if (now < rise) { float f = (now - (rise - tw)) / (float) tw; night = 1 - f; dawn = f; }
        else if (now < rise + tw) { float f = (now - rise) / (float) tw; dawn = 1 - f; day = f; }
        else if (now <= set - tw) day = 1;
        else if (now < set) { float f = (now - (set - tw)) / (float) tw; day = 1 - f; dusk = f; }
        else { float f = (now - set) / (float) tw; dusk = 1 - f; night = f; }
        return new float[]{night, dawn, day, dusk};
    }

    static float gloom(int k) {
        switch (k) { case 0: return 0; case 1: return 0.22f; case 2: return 0.55f; case 3: return 0.5f; case 4: return 0.68f; case 5: return 0.8f; case 6: return 0.45f; case 8: return 0.5f; default: return 0.9f; }
    }

    public static int[] skyColors(int code, float[] w) {
        int[] nT = {0xFF040919, 0xFF15234A}, dT = {0xFF38458A, 0xFFF5A06C}, yT = {0xFF2B7BD6, 0xFF8ED1FF}, sT = {0xFF2A2766, 0xFFF0714E};
        int top = 0, bot = 0;
        float[] a = {0, 0, 0, 0, 0, 0, 0, 0};
        int[][] ps = {nT, dT, yT, sT};
        // weighted mix, channel by channel
        int[] outT = new int[1], outB = new int[1];
        top = mix4(nT[0], dT[0], yT[0], sT[0], w);
        bot = mix4(nT[1], dT[1], yT[1], sT[1], w);
        float dayness = w[2] + 0.6f * (w[1] + w[3]);
        int gt = lerp(0xFF0C111D, 0xFF56667B, dayness), gb = lerp(0xFF232B3E, 0xFF9FADBC, dayness);
        float g = gloom(Wx.kind(code));
        return new int[]{lerp(top, gt, g), lerp(bot, gb, g)};
    }

    static int mix4(int a, int b, int c, int d, float[] w) {
        int r = 0;
        for (int sh = 16; sh >= 0; sh -= 8) {
            float v = (a >> sh & 255) * w[0] + (b >> sh & 255) * w[1] + (c >> sh & 255) * w[2] + (d >> sh & 255) * w[3];
            r |= (Math.max(0, Math.min(255, (int) v))) << sh;
        }
        return r | 0xFF000000;
    }

    public static void sky(Canvas c, float w, float h, int code, long now, long rise, long set, float t) {
        float[] wt = weights(now, rise, set);
        if (Photos.draw(c, w, h, code, wt)) return;
        float ref = Math.min(w, h);
        int k = Wx.kind(code);
        float g = gloom(k);
        int[] cols = skyColors(code, wt);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, h, cols[0], cols[1], Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        // stars
        float starA = wt[0] * (1 - 0.85f * g) + wt[1] * 0.15f * (1 - g) + wt[3] * 0.15f * (1 - g);
        if (starA > 0.02f) {
            Random r = new Random(11);
            for (int i = 0; i < 110; i++) {
                float x = r.nextFloat() * w, y = r.nextFloat() * h * 0.75f, s = 0.6f + r.nextFloat() * 1.8f;
                float tw = 0.55f + 0.45f * (float) Math.sin(t * (0.8 + r.nextFloat() * 1.6) + i);
                p.setColor(alpha(0xFFFFFFFF, starA * tw * (0.5f + 0.5f * r.nextFloat())));
                c.drawCircle(x, y, s * (ref / 1080f + 0.5f), p);
            }
        }

        // sun or moon
        float bodyA = noBody ? 0 : Math.max(0, 1 - g * 1.25f);
        float f = (set > rise) ? (now - rise) / (float) (set - rise) : 0.5f;
        if (f >= 0 && f <= 1 && bodyA > 0.02f) {
            float sx = w * (0.14f + 0.72f * f), sy = h * (0.30f - 0.16f * (float) Math.sin(Math.PI * f));
            float rad = ref * 0.075f;
            int warm = lerp(0xFFFFF4C8, 0xFFFFA24A, Math.max(wt[1], wt[3]));
            p.setShader(new RadialGradient(sx, sy, rad * 5, alpha(warm, 0.55f * bodyA), alpha(warm, 0), Shader.TileMode.CLAMP));
            c.drawCircle(sx, sy, rad * 5, p);
            p.setShader(null);
            if (k <= 1 && wt[2] > 0.25f) {
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 12; i++) {
                    double an = Math.toRadians(i * 30 + t * 2.5);
                    double a1 = an - 0.045, a2 = an + 0.045;
                    float L = rad * 16;
                    Path ray = new Path();
                    ray.moveTo(sx, sy);
                    ray.lineTo(sx + (float) Math.cos(a1) * L, sy + (float) Math.sin(a1) * L);
                    ray.lineTo(sx + (float) Math.cos(a2) * L, sy + (float) Math.sin(a2) * L);
                    ray.close();
                    p.setColor(alpha(0xFFFFFFFF, 0.07f * bodyA * wt[2]));
                    c.drawPath(ray, p);
                }
            }
            p.setColor(alpha(lerp(0xFFFFFBE6, 0xFFFFC06A, Math.max(wt[1], wt[3])), bodyA));
            c.drawCircle(sx, sy, rad, p);
        } else if (bodyA > 0.02f && wt[0] + wt[1] + wt[3] > 0.2f) {
            float mx = w * 0.78f, my = h * 0.15f, rad = ref * 0.075f;
            p.setShader(new RadialGradient(mx, my, rad * 4.5f, alpha(0xFFBBD0FF, 0.35f * bodyA), alpha(0xFFBBD0FF, 0), Shader.TileMode.CLAMP));
            c.drawCircle(mx, my, rad * 4.5f, p);
            p.setShader(null);
            moon(c, mx, my, rad, moonPhase, bodyA);
        }

        // clouds
        int n = k == 0 ? (wt[2] > 0.5f ? 3 : 0) : k == 1 ? 4 : k == 3 ? 3 : (k == 6 || k == 8) ? 7 : 9;
        float dayness = wt[2] + 0.6f * (wt[1] + wt[3]);
        int cloudCol = lerp(lerp(0xFF2B3550, 0xFFFFFFFF, dayness), lerp(0xFF1B2230, 0xFF8B97A6, dayness), g);
        Random r = new Random(5);
        for (int i = 0; i < n; i++) {
            float size = ref * (0.28f + r.nextFloat() * 0.22f) * (k >= 2 ? 1.25f : 1f);
            float speed = 6 + r.nextFloat() * 10;
            float span = w + size * 2;
            float x = ((r.nextFloat() * span + t * speed) % span) - size;
            float y = h * (0.08f + r.nextFloat() * 0.42f);
            cloud(c, x, y, size, alpha(cloudCol, (k >= 2 ? 0.78f : 0.62f) - 0.25f * r.nextFloat()), p);
        }
        // fog
        if (k == 3) {
            for (int i = 0; i < 5; i++) {
                float y = h * (0.18f + i * 0.13f), dx = (float) Math.sin(t * 0.15 + i) * w * 0.08f;
                p.setColor(alpha(0xFFDDE4EC, 0.16f));
                c.drawRoundRect(new RectF(-w * 0.1f + dx, y, w * 1.1f + dx, y + h * 0.07f), 40, 40, p);
            }
        }
        // rain
        if (k == 4 || k == 5 || k == 7) {
            int count = k == 4 ? 70 : 140;
            Random q = new Random(3);
            p.setStrokeWidth(Math.max(1.5f, w / 420f));
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < count; i++) {
                float x = q.nextFloat() * w * 1.2f, sp = 0.7f + q.nextFloat() * 0.8f, len = h * (0.03f + q.nextFloat() * 0.03f);
                float y = ((q.nextFloat() + t * sp * 0.9f) % 1f) * (h + len) - len;
                float xx = x - y * 0.12f;
                p.setColor(alpha(0xFFCFE6FF, 0.22f + 0.3f * q.nextFloat()));
                c.drawLine(xx, y, xx - len * 0.16f, y + len, p);
            }
        }
        // snow
        if (k == 6 || k == 8) {
            Random q = new Random(9);
            for (int i = 0; i < 80; i++) {
                float x0 = q.nextFloat() * w, sp = 0.08f + q.nextFloat() * 0.12f, s = 1.5f + q.nextFloat() * 3f;
                float y = ((q.nextFloat() + t * sp) % 1f) * h;
                float x = x0 + (float) Math.sin(t * 0.8 + i) * 14;
                p.setColor(alpha(0xFFFFFFFF, 0.5f + 0.4f * q.nextFloat()));
                c.drawCircle(x, y, s, p);
            }
        }
        // lightning flash
        if (k == 7) {
            float ph = t % 7f;
            if (ph < 0.18f) { p.setColor(alpha(0xFFFFFFFF, 0.32f * (1 - ph / 0.18f))); c.drawRect(0, 0, w, h, p); }
        }
        // landscape layers (tall screens only)
        if (h > w * 1.2f) {
            float dn = wt[2] + 0.6f * (wt[1] + wt[3]);
            int[] hc = {lerp(0xFF0A1226, 0xFF7FC4A0, dn), lerp(0xFF070E1E, 0xFF4FA07C, dn), lerp(0xFF050A18, 0xFF2F7C63, dn)};
            for (int j = 0; j < 3; j++) {
                int col = lerp(hc[j], lerp(0xFF1A2230, 0xFF7E8C99, dn), g * 0.8f);
                float base = h * (0.78f + 0.065f * j), amp = h * (0.022f - 0.004f * j);
                Path hp = new Path();
                hp.moveTo(0, h);
                for (int s = 0; s <= 40; s++) {
                    float x = w * s / 40f;
                    hp.lineTo(x, base + amp * (float) Math.sin(x / w * (3.2 + j) + j * 1.7) + amp * 0.5f * (float) Math.sin(x / w * 9 + j));
                }
                hp.lineTo(w, h);
                hp.close();
                p.setStyle(Paint.Style.FILL);
                p.setColor(col);
                c.drawPath(hp, p);
            }
        }
        // soft darkening at the bottom for card legibility
        p.setShader(new LinearGradient(0, h * 0.55f, 0, h, 0x00000000, (wt[2] > 0.5f ? 0x26000000 : 0x55000000), Shader.TileMode.CLAMP));
        c.drawRect(0, h * 0.55f, w, h, p);
        p.setShader(null);
    }

    public static void cloud(Canvas c, float x, float y, float s, int color, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        float u = s / 4f;
        c.drawCircle(x + u * 1.2f, y + u * 0.2f, u * 0.9f, p);
        c.drawCircle(x + u * 2.0f, y - u * 0.35f, u * 1.15f, p);
        c.drawCircle(x + u * 3.0f, y + u * 0.15f, u * 0.95f, p);
        c.drawRoundRect(new RectF(x + u * 0.3f, y + u * 0.1f, x + u * 3.9f, y + u * 1.1f), u * 0.5f, u * 0.5f, p);
    }

    public static void moon(Canvas c, float cx, float cy, float r, double phase, float a) {
        if (MoonArt.ready() && r >= 6) {
            android.graphics.Bitmap b = MoonArt.get((int) Math.ceil(r * 2), phase);
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            bp.setFilterBitmap(true);
            bp.setAlpha((int) (255 * Math.max(0, Math.min(1, a))));
            c.drawBitmap(b, null, new RectF(cx - r, cy - r, cx + r, cy + r), bp);
            return;
        }
        moonFlat(c, cx, cy, r, phase, a);
    }

    public static void moonFlat(Canvas c, float cx, float cy, float r, double phase, float a) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(alpha(0xFF2A3350, 0.9f * a));
        c.drawCircle(cx, cy, r, p);
        double k = Math.cos(2 * Math.PI * phase);
        boolean waxing = phase < 0.5;
        float rx = (float) (r * Math.abs(k));
        Path path = new Path();
        RectF circle = new RectF(cx - r, cy - r, cx + r, cy + r), ell = new RectF(cx - rx, cy - r, cx + rx, cy + r);
        path.moveTo(cx, cy - r);
        path.arcTo(circle, -90, waxing ? 180 : -180);
        float back = waxing ? (k > 0 ? -180 : 180) : (k > 0 ? 180 : -180);
        path.arcTo(ell, 90, back);
        path.close();
        p.setColor(alpha(0xFFF4EFD8, a));
        c.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, r * 0.04f));
        p.setColor(alpha(0xFFFFFFFF, 0.25f * a));
        c.drawCircle(cx, cy, r, p);
    }

    public static void drop(Canvas c, float cx, float cy, float s, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        Path d = new Path();
        d.moveTo(cx, cy - s);
        d.cubicTo(cx + s * 0.15f, cy - s * 0.55f, cx + s * 0.8f, cy - s * 0.05f, cx + s * 0.8f, cy + s * 0.35f);
        d.arcTo(new RectF(cx - s * 0.8f, cy - s * 0.25f, cx + s * 0.8f, cy + s * 0.95f), 0, 180);
        d.cubicTo(cx - s * 0.8f, cy - s * 0.05f, cx - s * 0.15f, cy - s * 0.55f, cx, cy - s);
        d.close();
        c.drawPath(d, p);
    }

    /** Weather icon in a box of about 2r x 2r around (cx, cy). */
    public static void icon(Canvas c, float cx, float cy, float r, int code, boolean day) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int k = Wx.kind(code);
        if (k == 0) { body(c, cx, cy, r * 0.9f, day, p); return; }
        if (k == 1) {
            body(c, cx - r * 0.36f, cy - r * 0.38f, r * 0.7f, day, p);
            cloud(c, cx - r * 0.7f, cy + r * 0.12f, r * 1.55f, tint ? 0xFF93C4FA : 0xFFF4F7FB, p);
            return;
        }
        if (k == 3) {
            cloud(c, cx - r * 0.9f, cy - r * 0.35f, r * 1.8f, tint ? 0xFF86AEE3 : 0xFFD3DBE5, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * 0.14f); p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(tint ? 0xFF5E92D6 : 0xFFC3CDD9);
            for (int i = 0; i < 3; i++) c.drawLine(cx - r * 0.8f + i * r * 0.12f, cy + r * (0.45f + i * 0.28f), cx + r * 0.8f - i * r * 0.12f, cy + r * (0.45f + i * 0.28f), p);
            return;
        }
        int cc = tint ? ((k == 2) ? 0xFF8FB9EE : (k == 7 ? 0xFF6678AD : 0xFF7EA6DE)) : ((k == 2) ? 0xFFE3E9F1 : (k == 7 ? 0xFF8B97AA : 0xFFC4CEDB));
        cloud(c, cx - r * 0.9f, cy - r * 0.3f, r * 1.8f, cc, p);
        float by = cy + r * 0.55f;
        if (k == 4 || k == 5) {
            int n = k == 5 ? 3 : 2;
            for (int i = 0; i < n; i++) drop(c, cx + (i - (n - 1) / 2f) * r * 0.5f, by + (i % 2) * r * 0.12f, r * 0.2f, tint ? 0xFF2F9BFF : 0xFF4DB0FF);
        } else if (k == 6) {
            p.setColor(0xFFFFFFFF); p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 3; i++) c.drawCircle(cx + (i - 1) * r * 0.5f, by + (i % 2) * r * 0.12f, r * 0.11f, p);
        } else if (k == 8) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(tint ? 0xFF3FB7F0 : 0xFFA8E9FF);
            for (int i = 0; i < 3; i++) {
                float ix = cx + (i - 1) * r * 0.5f, len = r * (i == 1 ? 0.78f : 0.55f);
                Path ic = new Path();
                ic.moveTo(ix - r * 0.14f, by - r * 0.12f); ic.lineTo(ix + r * 0.14f, by - r * 0.12f); ic.lineTo(ix, by - r * 0.12f + len); ic.close();
                c.drawPath(ic, p);
            }
            p.setColor(0xFFFFFFFF);
            c.drawCircle(cx + r * 0.78f, by + r * 0.25f, r * 0.07f, p);
            c.drawCircle(cx - r * 0.78f, by + r * 0.4f, r * 0.07f, p);
        } else if (k == 7) {
            Path b = new Path();
            b.moveTo(cx + r * 0.1f, by - r * 0.12f); b.lineTo(cx - r * 0.18f, by + r * 0.32f); b.lineTo(cx, by + r * 0.32f);
            b.lineTo(cx - r * 0.12f, by + r * 0.78f); b.lineTo(cx + r * 0.25f, by + r * 0.2f); b.lineTo(cx + r * 0.06f, by + r * 0.2f); b.close();
            p.setColor(0xFFFFD43B); p.setStyle(Paint.Style.FILL);
            c.drawPath(b, p);
        }
    }

    static void body(Canvas c, float cx, float cy, float r, boolean day, Paint p) {
        if (day) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFC83D);
            c.drawCircle(cx, cy, r * 0.46f, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * 0.12f); p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                c.drawLine(cx + (float) Math.cos(a) * r * 0.66f, cy + (float) Math.sin(a) * r * 0.66f, cx + (float) Math.cos(a) * r * 0.9f, cy + (float) Math.sin(a) * r * 0.9f, p);
            }
            p.setStyle(Paint.Style.FILL);
        } else {
            moon(c, cx, cy, r * 0.66f, moonPhase, 1f); // real phase
        }
    }
}
