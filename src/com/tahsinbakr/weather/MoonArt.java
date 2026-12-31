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
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

/**
 * Realistic Moon disc: NASA/GSFC Scientific Visualization Studio "CGI Moon Kit" (LRO LROC WAC mosaic),
 * lit in code for the real phase. Orthographic projection of the near side, soft terminator, earthshine.
 */
public class MoonArt {
    static int[] tex; static int tw, th;
    static Bitmap cache; static int cd = -1; static int cp = -1;

    public static void init(Context c) {
        if (tex != null) return;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            Bitmap b = BitmapFactory.decodeResource(c.getResources(), R.drawable.moon_tex, o);
            int[] px = new int[b.getWidth() * b.getHeight()];
            b.getPixels(px, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
            setTexture(px, b.getWidth(), b.getHeight());
        } catch (Throwable ignore) {}
    }

    public static void setTexture(int[] px, int w, int h) { tex = px; tw = w; th = h; }
    public static boolean ready() { return tex != null; }

    static float sample(float u, float v) {
        float x = u * tw - 0.5f, y = v * th - 0.5f;
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = x - x0, fy = y - y0;
        float a = at(x0, y0), b = at(x0 + 1, y0), c = at(x0, y0 + 1), d = at(x0 + 1, y0 + 1);
        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy;
    }
    static float at(int x, int y) {
        x = ((x % tw) + tw) % tw; y = Math.max(0, Math.min(th - 1, y));
        return (tex[y * tw + x] & 255) / 255f;
    }

    /** Moon bitmap of diameter d px for phase (0 new, 0.5 full, <0.5 waxing). Cached for the last request. */
    public static Bitmap get(int d, double phase) {
        d = Math.max(16, Math.min(520, d));
        int pk = (int) Math.round(phase * 400);
        if (cache != null && cd == d && cp == pk) return cache;
        double al = 2 * Math.PI * (pk / 400.0);
        float sx = (float) Math.sin(al), sz = (float) -Math.cos(al);
        int[] out = new int[d * d];
        float r = d / 2f;
        for (int y = 0; y < d; y++) {
            for (int x = 0; x < d; x++) {
                float nx = (x + 0.5f - r) / r, ny = (y + 0.5f - r) / r;
                float rr = nx * nx + ny * ny;
                if (rr >= 1.02f) continue;
                float edge = Math.min(1f, (1f - (float) Math.sqrt(rr)) * r + 0.5f);
                if (edge <= 0) continue;
                float nz = (float) Math.sqrt(Math.max(0, 1 - rr));
                float lat = (float) Math.asin(Math.max(-1, Math.min(1, -ny)));
                float lon = (float) Math.atan2(nx, nz);
                float g = sample(0.5f + lon / (2 * (float) Math.PI), 0.5f - lat / (float) Math.PI);
                float dot = nx * sx + nz * sz; // nx*sx + ny*0 + nz*sz
                float t = (dot + 0.03f) / 0.30f; t = Math.max(0, Math.min(1, t));
                float lit = t * t * (3 - 2 * t);
                float shade = lit * (0.80f + 0.20f * Math.max(0, dot));
                float earth = 0.05f;
                float v = g * (shade + earth * (1 - lit));
                // faint limb darkening
                v *= 1f - 0.12f * rr * rr;
                float rch = v * 1.00f, gch = v * 0.975f, bch = v * 0.90f + earth * 0.10f * (1 - lit);
                int R = (int) (Math.min(1, rch) * 255), G = (int) (Math.min(1, gch) * 255), B = (int) (Math.min(1, bch) * 255);
                out[y * d + x] = ((int) (edge * (0.25f + 0.75f * lit) * 255) << 24) | (R << 16) | (G << 8) | B;
            }
        }
        Bitmap b = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888);
        b.setPixels(out, 0, d, 0, 0, d, d);
        cache = b; cd = d; cp = pk;
        return b;
    }
}
