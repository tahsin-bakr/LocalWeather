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
import android.content.res.Resources;
import android.graphics.*;
import java.util.HashMap;

/** Real photographic sky backgrounds (all CC0 / public domain, see footer). */
public class Photos {
    static Resources res;
    static final String[][] DAY = {
        {"d_clear1","d_clear2","d_clear3","d_clear4","d_clear5","d_clear6","d_clear7","d_clear8"},
        {"d_partly","d_partly2","d_partly3","d_partly4","d_partly5","d_partly6"},
        {"d_overcast","d_overcast2","d_overcast3","d_overcast4"},
        {"d_fog","d_fog2","d_fog3"},
        {"d_rain","d_rain2","d_rain3","d_rain4","d_rain5"},
        {"d_rain","d_rain2","d_rain3","d_rain4","d_rain5"},
        {"d_snow","d_snow2","d_snow3","d_snow4"},
        {"d_storm","d_storm2"},
        {"d_ice1","d_ice2","d_ice3","d_ice4"}};
    static final String[][] NIGHT = {
        {"n_clear1","n_clear2","n_clear3","n_clear4","n_clear5","n_clear6","n_clear7","n_clear8","n_clear9","n_clear10","n_clear11","n_clear12"},
        {"n_cloudy","n_cloudy2","n_cloudy3"},
        {"n_cloudy","n_cloudy2","n_cloudy3"},
        {"n_fog","n_fog2"},
        {"n_rain","n_rain2"},
        {"n_rain","n_rain2"},
        {"n_snow","n_snow2","n_snow3"},
        {"n_storm","n_storm2"},
        {"n_ice1","n_ice2","n_ice3"}};
    static final String[] DAWN = {"dawn", "dawn2"}, DUSK = {"dusk", "dusk2"};
    static final java.util.ArrayList<String> ALL = new java.util.ArrayList<String>();
    static int NP;
    static int[] ids;
    static final HashMap<Integer, Bitmap> cache = new HashMap<Integer, Bitmap>();
    static final HashMap<Integer, Integer> topA = new HashMap<Integer, Integer>();
    static Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG), ovp = new Paint();

    static int idx(String name) {
        int i = ALL.indexOf(name);
        if (i < 0) { ALL.add(name); i = ALL.size() - 1; }
        return i;
    }

    public static boolean init(Context c) {
        res = c.getApplicationContext().getResources();
        ALL.clear();
        for (String[] l : DAY) for (String n : l) idx(n);
        for (String[] l : NIGHT) for (String n : l) idx(n);
        for (String n : DAWN) idx(n);
        for (String n : DUSK) idx(n);
        NP = ALL.size();
        ids = new int[NP];
        for (int i = 0; i < NP; i++) ids[i] = res.getIdentifier("sky_" + ALL.get(i), "drawable", c.getPackageName());
        return true;
    }

    static Bitmap get(int n) {
        Bitmap b = cache.get(n);
        if (b != null) return b;
        try {
            b = BitmapFactory.decodeResource(res, ids[n]);
        } catch (Throwable e) { b = null; }
        if (b == null) return null;
        // luminance of the top third decides how strongly the text area is darkened
        long s = 0; int cnt = 0;
        for (int y = 0; y < b.getHeight() / 3; y += 8)
            for (int x = 0; x < b.getWidth(); x += 8) {
                int p = b.getPixel(x, y);
                s += (((p >> 16) & 255) * 3 + ((p >> 8) & 255) * 6 + (p & 255)) / 10; cnt++;
            }
        int lum = (int) (s / Math.max(1, cnt));
        topA.put(n, Math.min(150, 40 + Math.max(0, lum - 60) * 7 / 10));
        cache.put(n, b);
        return b;
    }

    /** Strict time of day: night weight shows only real night photos, day weight only real day photos.
     *  Within each set the photo changes once per local day (local midnight). */
    static void pick(int k, int[] idx, float[] dk) {
        dk[0] = dk[1] = dk[2] = dk[3] = 0;
        long now = System.currentTimeMillis();
        int dayNo = (int) ((now + java.util.TimeZone.getDefault().getOffset(now)) / 86400000L);
        String[] dl = DAY[k], nl = NIGHT[k];
        int d = idx(dl[dayNo % dl.length]), n = idx(nl[dayNo % nl.length]);
        idx[0] = n; idx[2] = d;
        if (k <= 1) { idx[1] = idx(DAWN[dayNo % 2]); idx[3] = idx(DUSK[dayNo % 2]); }
        else { idx[1] = d; idx[3] = d; dk[1] = 0.15f; dk[3] = 0.25f; }
    }

    public static boolean draw(Canvas c, float w, float h, int code, float[] wt) {
        if (res == null) return false;
        int[] idx = new int[4]; float[] dk = new float[4];
        pick(Wx.kind(code), idx, dk);
        // merge identical photos so a single photo is drawn once
        float[] pw = new float[NP], pd = new float[NP];
        for (int i = 0; i < 4; i++) { pw[idx[i]] += wt[i]; pd[idx[i]] += wt[i] * dk[i]; }
        // keep memory low: drop bitmaps not needed now
        java.util.Iterator<Integer> it = cache.keySet().iterator();
        while (it.hasNext()) { int key = it.next(); if (pw[key] < 0.005f) it.remove(); }
        c.drawColor(0xFF000000);
        float acc = 0; boolean any = false;
        for (int n = 0; n < NP; n++) {
            if (pw[n] < 0.005f) continue;
            Bitmap b = get(n);
            if (b == null) continue;
            acc += pw[n];
            int a = Math.round(255 * Math.min(1f, pw[n] / acc));
            c.saveLayerAlpha(0, 0, w, h, a);
            float sc = Math.max(w / b.getWidth(), h / b.getHeight());
            float dw = b.getWidth() * sc, dh = b.getHeight() * sc;
            c.drawBitmap(b, null, new RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), bmp);
            float d = pw[n] > 0 ? pd[n] / pw[n] : 0;
            if (d > 0.01f) { ovp.setShader(null); ovp.setColor(Color.argb((int) (d * 255), 0, 6, 20)); c.drawRect(0, 0, w, h, ovp); }
            Integer ta = topA.get(n); int top = ta == null ? 90 : ta;
            top = Math.round(top * (1 - d * 0.6f));
            ovp.setShader(new LinearGradient(0, 0, 0, h, new int[]{Color.argb(top, 0, 0, 0), Color.argb(top / 3, 0, 0, 0), 0, Color.argb(70, 0, 0, 0)},
                    new float[]{0f, 0.35f, 0.6f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, ovp); ovp.setShader(null);
            c.restore();
            any = true;
        }
        return any;
    }
}
