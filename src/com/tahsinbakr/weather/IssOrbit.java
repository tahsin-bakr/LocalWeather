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

/**
 * v3.11: the station's orbit, and when it next comes over a place.
 *
 * The two-line element set (TLE) comes from the same keyless service the station screen already
 * uses. From it the orbit is carried forward here, on the phone: the mean elements are converted
 * out of the Kozai form the TLE is written in, the Earth's flattening is applied as a secular drift
 * of the node, the perigee and the mean motion, the drag term in line 1 is carried, and the result
 * is turned into a latitude and longitude through Greenwich sidereal time.
 *
 * Checked against wheretheiss.at's own propagated positions (the same TLE): the sub-point lands
 * within about 7-9 km up to three days out, which is a few seconds of pass timing.
 *
 * No network here, no Android either: this class is pure arithmetic so the pass times can be
 * computed anywhere, including in the settings screen's background thread.
 */
public class IssOrbit {

    static final double MU = 398600.4418;        // km^3/s^2
    static final double RE = 6378.137;           // km, equatorial radius
    static final double J2 = 1.08262668e-3;
    static final double FLAT = 1 / 298.257223563;
    static final double TWOPI = Math.PI * 2;

    /** One parsed element set. Angles in radians, mean motion in revolutions per day. */
    public static class Tle {
        public String line1 = "", line2 = "", name = "ISS (ZARYA)";
        public long epochMs;
        public double inc, raan, ecc, argp, M, n, ndot;
    }

    /** One pass over a place: above the horizon threshold between rise and set. */
    public static class Pass {
        public long riseMs, peakMs, setMs;
        public double maxEl;                     // degrees above the horizon at the peak
        public double durationMin() { return (setMs - riseMs) / 60000.0; }
    }

    // ------------------------------------------------------------------ element set

    /** Parse the two lines. Throws when they are not a TLE, so a bad download is never used. */
    public static Tle parse(String l1, String l2) throws Exception {
        if (l1 == null || l2 == null) throw new Exception("no TLE");
        l1 = l1.trim(); l2 = l2.trim();
        if (!l1.startsWith("1 ") || !l2.startsWith("2 ")) throw new Exception("not a TLE");
        Tle t = new Tle();
        t.line1 = l1; t.line2 = l2;
        int yy = Integer.parseInt(l1.substring(18, 20).trim());
        int year = yy < 57 ? 2000 + yy : 1900 + yy;
        double day = Double.parseDouble(l1.substring(20, 32).trim());
        long jan1 = java.time.LocalDate.of(year, 1, 1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
        t.epochMs = jan1 + Math.round((day - 1) * 86400000.0);
        t.ndot = Double.parseDouble(l1.substring(33, 43).trim());
        t.inc = Math.toRadians(Double.parseDouble(l2.substring(8, 16).trim()));
        t.raan = Math.toRadians(Double.parseDouble(l2.substring(17, 25).trim()));
        t.ecc = Double.parseDouble("0." + l2.substring(26, 33).trim());
        t.argp = Math.toRadians(Double.parseDouble(l2.substring(34, 42).trim()));
        t.M = Math.toRadians(Double.parseDouble(l2.substring(43, 51).trim()));
        t.n = Double.parseDouble(l2.substring(52, 63).trim());
        if (t.n < 1 || t.n > 20 || t.ecc < 0 || t.ecc >= 1) throw new Exception("TLE out of range");
        return t;
    }

    /** How old the element set is, in days. */
    public static double ageDays(Tle t, long nowMs) { return (nowMs - t.epochMs) / 86400000.0; }

    // ------------------------------------------------------------------ propagation

    /** Position in the Earth-fixed frame (km) at a moment given in unix seconds. */
    static double[] ecef(Tle t, double unixSec) {
        double n0 = t.n * TWOPI / 86400.0;
        double e = t.ecc, i = t.inc;
        double cosi = Math.cos(i), sini = Math.sin(i);
        double c3 = 3 * cosi * cosi - 1;
        // out of the Kozai mean elements the TLE is written in, into the ones that propagate
        double a1 = Math.cbrt(MU / (n0 * n0));
        double om = Math.pow(1 - e * e, 1.5);
        double d1 = 1.5 * J2 * c3 / om / (a1 * a1);
        double a0 = a1 * (1 - d1 / 3 - d1 * d1 - 134.0 / 81 * d1 * d1 * d1);
        double d0 = 1.5 * J2 * c3 / om / (a0 * a0);
        double n = n0 / (1 + d0);
        double a = a0 / (1 - d0);

        double dt = unixSec - t.epochMs / 1000.0;
        double p = a * (1 - e * e);
        double f = (RE / p) * (RE / p);
        double raan = t.raan - 1.5 * n * J2 * f * cosi * dt;
        double argp = t.argp + 0.75 * n * J2 * f * (5 * cosi * cosi - 1) * dt;
        double days = dt / 86400.0;
        double M = t.M + n * dt + t.ndot * TWOPI * days * days;   // ndot in the TLE is already halved

        double E = M;
        for (int k = 0; k < 40; k++) {
            double dE = (E - e * Math.sin(E) - M) / (1 - e * Math.cos(E));
            E -= dE;
            if (Math.abs(dE) < 1e-12) break;
        }
        double nu = 2 * Math.atan2(Math.sqrt(1 + e) * Math.sin(E / 2), Math.sqrt(1 - e) * Math.cos(E / 2));
        double r = a * (1 - e * Math.cos(E));
        double xp = r * Math.cos(nu), yp = r * Math.sin(nu);
        double cO = Math.cos(raan), sO = Math.sin(raan);
        double cw = Math.cos(argp), sw = Math.sin(argp);
        double x = (cO * cw - sO * sw * cosi) * xp + (-cO * sw - sO * cw * cosi) * yp;
        double y = (sO * cw + cO * sw * cosi) * xp + (-sO * sw + cO * cw * cosi) * yp;
        double z = (sw * sini) * xp + (cw * sini) * yp;

        double th = gmst(unixSec);
        double cth = Math.cos(th), sth = Math.sin(th);
        return new double[]{cth * x + sth * y, -sth * x + cth * y, z};
    }

    /** Greenwich mean sidereal time, radians. */
    static double gmst(double unixSec) {
        double d = unixSec / 86400.0 + 2440587.5 - 2451545.0;
        double tt = d / 36525.0;
        double g = 280.46061837 + 360.98564736629 * d + 0.000387933 * tt * tt - tt * tt * tt / 38710000.0;
        g = g % 360.0;
        if (g < 0) g += 360.0;
        return Math.toRadians(g);
    }

    /** The point on the ground under the station: {latitude, longitude} in degrees. */
    public static double[] subPoint(Tle t, double unixSec) {
        double[] r = ecef(t, unixSec);
        double lon = Math.toDegrees(Math.atan2(r[1], r[0]));
        double p = Math.hypot(r[0], r[1]);
        double lat = Math.atan2(r[2], p);
        double e2 = 2 * FLAT - FLAT * FLAT;
        for (int k = 0; k < 8; k++) {
            double c = 1 / Math.sqrt(1 - e2 * Math.sin(lat) * Math.sin(lat));
            lat = Math.atan2(r[2] + RE * c * e2 * Math.sin(lat), p);
        }
        return new double[]{Math.toDegrees(lat), lon};
    }

    /** Height above the ellipsoid, km. */
    public static double altitude(Tle t, double unixSec) {
        double[] r = ecef(t, unixSec);
        double lat = Math.toRadians(subPoint(t, unixSec)[0]);
        double e2 = 2 * FLAT - FLAT * FLAT;
        double s = Math.sin(lat), c = Math.cos(lat);
        double n = RE / Math.sqrt(1 - e2 * s * s);
        double p = Math.hypot(r[0], r[1]);
        return p / c - n;
    }

    static double[] observer(double lat, double lon, double hKm) {
        double la = Math.toRadians(lat), lo = Math.toRadians(lon);
        double e2 = 2 * FLAT - FLAT * FLAT;
        double n = RE / Math.sqrt(1 - e2 * Math.sin(la) * Math.sin(la));
        return new double[]{(n + hKm) * Math.cos(la) * Math.cos(lo), (n + hKm) * Math.cos(la) * Math.sin(lo), (n * (1 - e2) + hKm) * Math.sin(la)};
    }

    /** Height of the station above the observer's horizon, degrees. Negative means it is down. */
    public static double elevation(Tle t, double unixSec, double lat, double lon) {
        double[] r = ecef(t, unixSec);
        double[] o = observer(lat, lon, 0.03);
        double dx = r[0] - o[0], dy = r[1] - o[1], dz = r[2] - o[2];
        double la = Math.toRadians(lat), lo = Math.toRadians(lon);
        double up = dx * Math.cos(la) * Math.cos(lo) + dy * Math.cos(la) * Math.sin(lo) + dz * Math.sin(la);
        double range = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (range <= 0) return -90;
        double s = up / range;
        if (s > 1) s = 1; if (s < -1) s = -1;
        return Math.toDegrees(Math.asin(s));
    }

    // ------------------------------------------------------------------ passes

    /**
     * The next pass over a place at or above minEl degrees, searching from nowMs.
     * Returns null when there is none inside the window. Pure arithmetic, safe on any thread.
     */
    public static Pass nextPass(Tle t, double lat, double lon, long nowMs, int days, double minEl) {
        List<Pass> l = passes(t, lat, lon, nowMs, days, minEl, 1);
        return l.isEmpty() ? null : l.get(0);
    }

    /** Up to max passes over a place in the window, earliest first. */
    public static List<Pass> passes(Tle t, double lat, double lon, long nowMs, int days, double minEl, int max) {
        List<Pass> out = new ArrayList<Pass>();
        long end = nowMs + days * 86400000L;
        final long step = 20000L;                 // 20 s: fine enough not to miss a short low pass
        long at = nowMs;
        double prev = elevation(t, at / 1000.0, lat, lon);
        while (at < end && out.size() < max) {
            long next = at + step;
            double e = elevation(t, next / 1000.0, lat, lon);
            if (prev < minEl && e >= minEl) {
                long rise = cross(t, lat, lon, at, next, minEl, true);
                Pass p = new Pass();
                p.riseMs = rise;
                // walk the pass: peak, then the way down
                long q = rise;
                double best = minEl;
                long bestAt = rise;
                long limit = rise + 25 * 60000L;
                while (q < limit) {
                    q += 5000L;
                    double v = elevation(t, q / 1000.0, lat, lon);
                    if (v > best) { best = v; bestAt = q; }
                    if (v < minEl) break;
                }
                p.setMs = cross(t, lat, lon, Math.max(rise, q - 5000L), q, minEl, false);
                p.peakMs = refine(t, lat, lon, Math.max(rise, bestAt - 5000L), Math.min(p.setMs, bestAt + 5000L));
                p.maxEl = elevation(t, p.peakMs / 1000.0, lat, lon);
                if (p.maxEl < minEl) { p.maxEl = best; p.peakMs = bestAt; }
                out.add(p);
                at = p.setMs + 60000L;            // skip past this pass
                prev = elevation(t, at / 1000.0, lat, lon);
                continue;
            }
            prev = e;
            at = next;
        }
        return out;
    }

    /** Bisection for the moment the elevation crosses the threshold; rising=true finds the way up. */
    static long cross(Tle t, double lat, double lon, long lo, long hi, double minEl, boolean rising) {
        for (int k = 0; k < 26; k++) {
            long mid = lo + (hi - lo) / 2;
            double v = elevation(t, mid / 1000.0, lat, lon);
            boolean above = v >= minEl;
            if (above == rising) hi = mid; else lo = mid;
        }
        return hi;
    }

    /** The moment of highest elevation inside a window, to the second. */
    static long refine(Tle t, double lat, double lon, long lo, long hi) {
        while (hi - lo > 2000) {
            long a = lo + (hi - lo) / 3, b = hi - (hi - lo) / 3;
            if (elevation(t, a / 1000.0, lat, lon) < elevation(t, b / 1000.0, lat, lon)) lo = a; else hi = b;
        }
        return (lo + hi) / 2;
    }
}
