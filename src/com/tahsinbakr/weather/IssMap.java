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
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * v3.10 test build: the world under the station.
 *
 * An equirectangular map drawn from Natural Earth's 1:110m land polygons (public domain, from
 * res/raw/world.bin), with the station's sub-point, the ground track it has just flown and the
 * track it is about to fly, and the day/night edge worked out from the sub-solar point that comes
 * in the same position response.
 *
 * With no fix yet the map still draws the world and says it is waiting; it never goes blank.
 */
public class IssMap extends View {

    Iss.Fix fix;
    List<Iss.TrackPoint> track;
    boolean retrying;
    long updatedMs, trackMs;

    static ArrayList<float[]> rings;
    static Path landPath;
    static int landW, landH;

    public IssMap(Context c) { super(c); }

    void setFix(Iss.Fix f) { fix = f; retrying = false; updatedMs = System.currentTimeMillis(); invalidate(); }
    void setTrack(List<Iss.TrackPoint> t) { track = t; trackMs = System.currentTimeMillis(); invalidate(); }
    void setRetrying() { retrying = true; invalidate(); }
    long trackAge() { return track == null ? -1 : System.currentTimeMillis() - trackMs; }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        if (w <= 0) w = 1000;
        setMeasuredDimension(w, Math.round(w * 0.54f));
    }

    // ------------------------------------------------------------------ projection

    float px(double lon, int W) { return (float) ((lon + 180.0) / 360.0 * W); }
    float py(double lat, int H) { return (float) ((90.0 - lat) / 180.0 * H); }

    // ------------------------------------------------------------------ land geometry

    static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream(24576);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toByteArray();
    }

    static ArrayList<float[]> rings(Context c) {
        if (rings != null) return rings;
        ArrayList<float[]> out = new ArrayList<float[]>();
        try {
            byte[] b = readAll(c.getResources().openRawResource(R.raw.world));
            ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
            bb.get(); bb.get(); bb.get();                      // "LW1"
            int rc = bb.getShort() & 0xFFFF;
            for (int i = 0; i < rc; i++) {
                int n = bb.getShort() & 0xFFFF;
                float[] pts = new float[n * 2];
                for (int k = 0; k < n; k++) {
                    pts[k * 2] = bb.getShort() / 100f;          // latitude
                    pts[k * 2 + 1] = bb.getShort() / 100f;      // longitude
                }
                out.add(pts);
            }
        } catch (Throwable ignore) {}
        rings = out;
        return out;
    }

    Path land(int W, int H) {
        if (landPath != null && landW == W && landH == H) return landPath;
        Path p = new Path();
        for (float[] pts : rings(getContext())) {
            for (int k = 0; k < pts.length; k += 2) {
                float x = px(pts[k + 1], W), y = py(pts[k], H);
                if (k == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
            p.close();
        }
        landPath = p; landW = W; landH = H;
        return p;
    }

    // ------------------------------------------------------------------ drawing

    @Override protected void onDraw(Canvas c) {
        int W = getWidth(), H = getHeight();
        if (W <= 0 || H <= 0) return;
        float d = getResources().getDisplayMetrics().density;

        Path clip = new Path();
        clip.addRoundRect(new RectF(0, 0, W, H), 12 * d, 12 * d, Path.Direction.CW);
        c.save();
        c.clipPath(clip);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, H, 0xFF0C1B30, 0xFF06101D, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);

        drawGrid(c, W, H, d);
        drawLand(c, W, H, d);

        if (fix != null) {
            drawNight(c, W, H);
            drawFootprint(c, W, H, d);
            drawTrack(c, W, H, d);
            drawStation(c, W, H, d);
        } else {
            Paint t = Views.tp(13 * d, 0x99FFFFFF, false);
            t.setTextAlign(Paint.Align.CENTER);
            c.drawText(retrying ? "Reconnecting to the station feed" : "Waiting for the station's signal", W / 2f, H / 2f, t);
        }
        c.restore();
    }

    /** The night side: everything on the far side of the terminator from the sub-solar point. */
    void drawNight(Canvas c, int W, int H) {
        double dec = Math.toRadians(fix.solarLat), slon = fix.solarLon;
        double td = Math.tan(dec);
        if (Math.abs(td) < 1e-6) td = (td < 0 ? -1 : 1) * 1e-6;
        int steps = 240;
        Path path = new Path();
        Path edge = new Path();
        for (int i = 0; i <= steps; i++) {
            double lon = -180.0 + 360.0 * i / steps;
            double dl = Math.toRadians(lon - slon);
            double latT = Math.toDegrees(Math.atan(-Math.cos(dl) / td));
            if (Double.isNaN(latT)) latT = 0;
            float x = px(lon, W), y = py(latT, H);
            if (i == 0) { path.moveTo(x, y); edge.moveTo(x, y); }
            else { path.lineTo(x, y); edge.lineTo(x, y); }
        }
        if (fix.solarLat >= 0) { path.lineTo(W, H); path.lineTo(0, H); }
        else { path.lineTo(W, 0); path.lineTo(0, 0); }
        path.close();

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x7A04091A);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density * 0.8f));
        p.setColor(0x1FFFFFFF);
        c.drawPath(edge, p);
    }

    void drawGrid(Canvas c, int W, int H, float d) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, 0.6f * d));
        p.setColor(0x12FFFFFF);
        for (int lon = -150; lon < 180; lon += 30) { float x = px(lon, W); c.drawLine(x, 0, x, H, p); }
        for (int lat = -60; lat <= 60; lat += 30) { if (lat == 0) continue; float y = py(lat, H); c.drawLine(0, y, W, y, p); }
        p.setColor(0x22FFFFFF);
        float eq = py(0, H);
        c.drawLine(0, eq, W, eq, p);
    }

    void drawLand(Canvas c, int W, int H, float d) {
        Path lp = land(W, H);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF1E2E45);
        c.drawPath(lp, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, 0.7f * d));
        p.setColor(0x707FA0C4);
        c.drawPath(lp, p);
    }

    /** The circle on the ground the station can see at this moment. */
    void drawFootprint(Canvas c, int W, int H, float d) {
        if (fix.footprintKm <= 0) return;
        double rDeg = (fix.footprintKm / 2.0) / 111.32;
        float rx = (float) (rDeg / 360.0 * W), ry = (float) (rDeg / 180.0 * H);
        float cx = px(fix.lon, W), cy = py(fix.lat, H);
        RectF r = new RectF(cx - rx, cy - ry, cx + rx, cy + ry);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x1FFFD08A);
        c.drawOval(r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, 0.7f * d));
        p.setColor(0x55FFC83D);
        p.setPathEffect(new DashPathEffect(new float[]{3 * d, 4 * d}, 0));
        c.drawOval(r, p);
    }

    /** The ground track: dim and dashed behind the station, solid gold ahead of it. */
    void drawTrack(Canvas c, int W, int H, float d) {
        if (fix == null || track == null || track.size() < 2) return;
        ArrayList<float[]> pts = new ArrayList<float[]>();
        for (Iss.TrackPoint t : track) {
            if (t.ts == fix.ts) continue;
            pts.add(new float[]{(float) t.lon, (float) t.lat, t.ts});
        }
        pts.add(new float[]{(float) fix.lon, (float) fix.lat, fix.ts});
        java.util.Collections.sort(pts, new java.util.Comparator<float[]>() {
            public int compare(float[] a, float[] b) { return Float.compare(a[2], b[2]); }
        });

        Paint past = new Paint(Paint.ANTI_ALIAS_FLAG);
        past.setStyle(Paint.Style.STROKE);
        past.setStrokeWidth(1.5f * d);
        past.setColor(0x66FFC83D);
        past.setStrokeCap(Paint.Cap.ROUND);
        past.setPathEffect(new DashPathEffect(new float[]{2.4f * d, 3.4f * d}, 0));

        Paint future = new Paint(Paint.ANTI_ALIAS_FLAG);
        future.setStyle(Paint.Style.STROKE);
        future.setStrokeWidth(2.1f * d);
        future.setColor(0xFFFFC83D);
        future.setStrokeCap(Paint.Cap.ROUND);
        future.setStrokeJoin(Paint.Join.ROUND);

        Path pa = new Path(), fu = new Path();
        float prevLon = Float.NaN;
        boolean aOpen = false, fOpen = false;
        for (float[] q : pts) {
            float x = px(q[0], W), y = py(q[1], H);
            boolean wrap = !Float.isNaN(prevLon) && Math.abs(q[0] - prevLon) > 180f;
            if (q[2] <= fix.ts) {
                if (!aOpen || wrap) { pa.moveTo(x, y); aOpen = true; } else pa.lineTo(x, y);
            } else {
                if (!fOpen || wrap) { fu.moveTo(x, y); fOpen = true; } else fu.lineTo(x, y);
            }
            prevLon = q[0];
        }
        c.drawPath(pa, past);
        c.drawPath(fu, future);
    }

    void drawStation(Canvas c, int W, int H, float d) {
        float x = px(fix.lon, W), y = py(fix.lat, H);
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(new RadialGradient(x, y, 20 * d, 0x99FFC83D, 0x00FFC83D, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, 20 * d, g);
        g.setShader(null);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.4f * d);
        p.setColor(0xFFFFC83D);
        c.drawCircle(x, y, 8.5f * d, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(x, y, 3.2f * d, p);
        Paint t = Views.tp(10 * d, 0xFFFFE08A, true);
        t.setTextAlign(Paint.Align.LEFT);
        float tx = Math.min(x + 13 * d, W - t.measureText("ISS") - 6 * d);
        c.drawText("ISS", tx, Math.max(y - 11 * d, 12 * d), t);
    }
}
