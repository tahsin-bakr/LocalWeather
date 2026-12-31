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

import java.util.ArrayList;
import java.util.List;

/** v2.49 first-run guidance shapes: plain geometry, shared by the on-device overlay and the desktop preview. */
public class GuideShapes {
    public static final int RR = 0, CIRCLE = 1, STROKE = 2, RING = 3, PATH = 4;

    public static class P {
        public int type; public float cx, cy, w, h, r, rot; public int alpha;
        public float[] pts; public float sw;
        public int c0, c1;                 // gradient (0 = solid)
        public float gx0, gy0, gx1, gy1;   // gradient axis
        P(int type, float cx, float cy, float w, float h, float r, float rot, int alpha) {
            this.type = type; this.cx = cx; this.cy = cy; this.w = w; this.h = h;
            this.r = r; this.rot = rot; this.alpha = alpha;
        }
        P tint(int a, int b) { c0 = a; c1 = b; return this; }
        P axis(float x0, float y0, float x1, float y1) { gx0 = x0; gy0 = y0; gx1 = x1; gy1 = y1; return this; }
    }
    static P stroke(float[] pts, float sw, int a) {
        P p = new P(STROKE, 0, 0, 0, 0, 0, 0, a);
        p.pts = pts; p.sw = sw;
        return p;
    }
    static P ring(float cx, float cy, float rad, float sw, int a) {
        P p = new P(RING, cx, cy, rad, rad, 0, 0, a);
        p.sw = sw;
        return p;
    }

    // gold palette (v2.49)
    public static final int DEEP = 0xFF7A4305, GOLD_A = 0xFFFFC24A, GOLD_B = 0xFFFFF0B8, SPEC = 0xFFFFFFFF;
    public static final int BODY_DEEP = 0xFFA85708, BODY_HI = 0xFFFFD97A;

    /** Quadratic bezier sampled into a polyline. */
    /** Edges of a stroke that tapers from wStart (tail) to wEnd (head). */
    static float[] ribbon(float[] p, float wStart, float wEnd, boolean left) {
        int n = p.length / 2;
        float[] o = new float[p.length];
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1) * 2, b = Math.min(n - 1, i + 1) * 2;
            float dx = p[b] - p[a], dy = p[b + 1] - p[a + 1];
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 0.001f) len = 1f;
            float hw = (wStart + (wEnd - wStart) * (i / (float) (n - 1))) / 2f;
            float off = left ? hw : -hw;
            o[i * 2] = p[i * 2] - dy / len * off;
            o[i * 2 + 1] = p[i * 2 + 1] + dx / len * off;
        }
        return o;
    }

    static float[] curve(float x0, float y0, float cx, float cy, float x1, float y1, int n) {
        float[] out = new float[(n + 1) * 2];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, u = 1f - t;
            out[i * 2] = u * u * x0 + 2 * u * t * cx + t * t * x1;
            out[i * 2 + 1] = u * u * y0 + 2 * u * t * cy + t * t * y1;
        }
        return out;
    }

    /** Shifts every point of a polyline sideways by off (positive = left of travel). */
    static float[] offset(float[] p, float off) {
        float[] o = new float[p.length];
        for (int i = 0; i + 1 < p.length; i += 2) {
            int a = Math.max(0, i - 2), b = Math.min(p.length - 2, i + 2);
            float dx = p[b] - p[a], dy = p[b + 1] - p[a + 1];
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 0.001f) len = 1f;
            o[i] = p[i] - dy / len * off;
            o[i + 1] = p[i + 1] + dx / len * off;
        }
        return o;
    }

    /**
     * Glossy gold tube: soft glow, dark rim, gold gradient body and a bright specular line along one edge.
     * w = tube width in px.
     */
    static void tube(List<P> l, float[] pts, float w, int alpha, int c0, int c1, float x0, float y0, float x1, float y1, float pulse, float[] specPts) {
        P glow = stroke(pts, w * 3.4f, (int) (alpha * (0.10f + 0.07f * pulse)));
        glow.tint(GOLD_A, GOLD_A);
        l.add(glow);

        P rim = stroke(pts, w, (int) (alpha * 0.95f));
        rim.tint(DEEP, DEEP);
        l.add(rim);

        P body = stroke(pts, w * 0.62f, alpha);
        body.tint(c0, c1).axis(x0, y0, x1, y1);
        l.add(body);

        P spec = stroke(specPts != null ? specPts : offset(pts, w * 0.17f), w * 0.20f, alpha);
        spec.tint(SPEC, SPEC);
        l.add(spec);
    }

    /**
     * Solid curved arrow in head-depth units: tip at the origin pointing +x, a curved shaft that flows
     * straight into a solid triangular head (barbs swept back), tapering to a point at the tail.
     */
    public static float[] arrowPath() {
        float hl = 1.0f;               // tip to the head's base on the axis
        float bw = 0.58f;              // barb half width
        float back = 0.20f;            // barbs swept behind the base
        float hw = 0.26f;              // shaft half width at the head
        float R = 0.90f;               // shaft arc radius
        float sweep = (float) Math.toRadians(120);
        int n = 40;

        float bx = -hl, by = 0f;
        float cx = bx, cy = by - R;    // arc centre sits above the base in screen coords
        float[] mid = new float[(n + 1) * 2];
        float[] nrm = new float[(n + 1) * 2];
        for (int i = 0; i <= n; i++) {
            float ang = (float) (Math.PI / 2) + sweep * (i / (float) n);
            mid[i * 2] = cx + R * (float) Math.cos(ang);
            mid[i * 2 + 1] = cy + R * (float) Math.sin(ang);
            nrm[i * 2] = (float) Math.cos(ang);        // outward normal
            nrm[i * 2 + 1] = (float) Math.sin(ang);
        }

        float[] p = new float[(2 * n + 14) * 2];
        int c = 0;
        p[c++] = mid[n * 2]; p[c++] = mid[n * 2 + 1];                     // tail point
        for (int i = n - 1; i >= 0; i--) {                                // outer edge back to the head
            float w = hw * (1f - i / (float) n);
            p[c++] = mid[i * 2] + nrm[i * 2] * w;
            p[c++] = mid[i * 2 + 1] + nrm[i * 2 + 1] * w;
        }
        p[c++] = bx - back; p[c++] = by + bw;                             // outer barb
        p[c++] = 0f; p[c++] = 0f;                                         // tip
        p[c++] = bx - back; p[c++] = by - bw;                             // inner barb
        for (int i = 0; i <= n - 1; i++) {                                // inner edge back out to the tail
            float w = hw * (1f - i / (float) n);
            p[c++] = mid[i * 2] - nrm[i * 2] * w;
            p[c++] = mid[i * 2 + 1] - nrm[i * 2 + 1] * w;
        }
        float[] out = new float[c];
        System.arraycopy(p, 0, out, 0, c);
        int i0 = (int) (n * 0.16f), i1 = (int) (n * 0.78f);
        HL = new float[(i1 - i0 + 1) * 2];
        for (int i = i0; i <= i1; i++) {
            float w = hw * (1f - i / (float) n) - 0.075f;
            if (w < 0.01f) w = 0.01f;
            HL[(i - i0) * 2] = mid[i * 2] + nrm[i * 2] * w;
            HL[(i - i0) * 2 + 1] = mid[i * 2 + 1] + nrm[i * 2 + 1] * w;
        }
        return out;
    }

    /** Gloss line along the light edge of the shaft, in the same units as arrowPath(). */
    public static float[] HL;

    public static List<P> arrow(float x, float y, float d, float bob, int alpha, boolean mirror, float pulse) {
        return arrow(x, y, d, bob, alpha, mirror, pulse, 135f);
    }

    /** Gold wire arrow with its tip at (x,y); rotDeg turns the whole shape so the head lands on the option. */
    public static List<P> arrow(float x, float y, float d, float bob, int alpha, boolean mirror, float pulse, float rotDeg) {
        List<P> l = new ArrayList<P>();
        float u = d * 0.68f;
        float ty = y + bob;
        float m = mirror ? -1f : 1f;
        float k = 19.0f * u;                      // one head-depth unit in px
        float w = 0.075f * k;                     // ribbon width
        float rot = (float) Math.toRadians(rotDeg);
        float ca = (float) Math.cos(rot), sa = (float) Math.sin(rot);

        float[] p = arrowPath();
        float[] hl = HL;
        float x0 = 1e9f, y0 = 1e9f, x1 = -1e9f, y1 = -1e9f;
        for (int pass = 0; pass < 2; pass++) {
            float[] a = pass == 0 ? p : hl;
            if (a == null) continue;
            for (int i = 0; i < a.length; i += 2) {
                float px = a[i], py = a[i + 1];
                float sx = x + m * k * (px * ca - py * sa);
                float sy = ty + k * (px * sa + py * ca);
                a[i] = sx; a[i + 1] = sy;
                if (pass == 0) {
                    if (sx < x0) x0 = sx;
                    if (sx > x1) x1 = sx;
                    if (sy < y0) y0 = sy;
                    if (sy > y1) y1 = sy;
                }
            }
        }
        // solid gold body: gradient fill, dark rim, specular along the light edge, soft glow behind
        P glow = stroke(p, w * 3.4f, (int) (alpha * (0.10f + 0.07f * pulse)));
        glow.tint(GOLD_A, GOLD_A);
        l.add(glow);

        P body = new P(PATH, 0, 0, 0, 0, 0, 0, alpha);
        body.pts = p;
        body.tint(BODY_DEEP, BODY_HI).axis(x0, y1, x1, y0);
        l.add(body);

        P rim = stroke(p, w * 0.55f, (int) (alpha * 0.95f));
        rim.tint(DEEP, DEEP);
        l.add(rim);

        // specular along the light edge of the shaft
        P sp = stroke(hl, w * 0.5f, alpha);
        sp.tint(SPEC, SPEC);
        l.add(sp);
        return l;
    }
}
