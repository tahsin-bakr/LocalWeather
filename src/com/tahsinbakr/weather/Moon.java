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

/** Low-precision moon position, phase, rise and set (port of the well-known SunCalc formulas). */
public class Moon {
    static final double RAD = Math.PI / 180, DAY_MS = 86400000.0, J1970 = 2440588, J2000 = 2451545, E = RAD * 23.4397;

    static double toDays(long utcMs) { return utcMs / DAY_MS - 0.5 + J1970 - J2000; }
    static double rightAscension(double l, double b) { return Math.atan2(Math.sin(l) * Math.cos(E) - Math.tan(b) * Math.sin(E), Math.cos(l)); }
    static double declination(double l, double b) { return Math.asin(Math.sin(b) * Math.cos(E) + Math.cos(b) * Math.sin(E) * Math.sin(l)); }
    static double siderealTime(double d, double lw) { return RAD * (280.16 + 360.9856235 * d) - lw; }
    static double altitude(double H, double phi, double dec) { return Math.asin(Math.sin(phi) * Math.sin(dec) + Math.cos(phi) * Math.cos(dec) * Math.cos(H)); }

    static double[] moonCoords(double d) {
        double L = RAD * (218.316 + 13.176396 * d), M = RAD * (134.963 + 13.064993 * d), F = RAD * (93.272 + 13.229350 * d);
        double l = L + RAD * 6.289 * Math.sin(M), b = RAD * 5.128 * Math.sin(F), dt = 385001 - 20905 * Math.cos(M);
        return new double[]{rightAscension(l, b), declination(l, b), dt};
    }

    public static double altitudeDeg(long utcMs, double lat, double lon) {
        double lw = RAD * -lon, phi = RAD * lat, d = toDays(utcMs);
        double[] c = moonCoords(d);
        double H = siderealTime(d, lw) - c[0];
        double h = altitude(H, phi, c[1]);
        return h / RAD;
    }

    /** [fraction lit 0..1, phase 0..1 (0 new, .5 full), waxing?] */
    public static double[] illumination(long utcMs) {
        double d = toDays(utcMs);
        double sdist = 149598000, M = RAD * (357.5291 + 0.98560028 * d);
        double C = RAD * (1.9148 * Math.sin(M) + 0.02 * Math.sin(2 * M) + 0.0003 * Math.sin(3 * M));
        double P = RAD * 102.9372, L = M + C + P + Math.PI;
        double sdec = declination(L, 0), sra = rightAscension(L, 0);
        double[] m = moonCoords(d);
        double phi = Math.acos(Math.sin(sdec) * Math.sin(m[1]) + Math.cos(sdec) * Math.cos(m[1]) * Math.cos(sra - m[0]));
        double inc = Math.atan2(sdist * Math.sin(phi), m[2] - sdist * Math.cos(phi));
        double angle = Math.atan2(Math.cos(sdec) * Math.sin(sra - m[0]), Math.sin(sdec) * Math.cos(m[1]) - Math.cos(sdec) * Math.sin(m[1]) * Math.cos(sra - m[0]));
        double phase = 0.5 + 0.5 * inc * (angle < 0 ? -1 : 1) / Math.PI;
        return new double[]{(1 + Math.cos(inc)) / 2, phase, phase < 0.5 ? 1 : 0};
    }

    public static String phaseName(double phase) {
        if (phase < 0.03 || phase >= 0.97) return "New moon";
        if (phase < 0.22) return "Waxing crescent";
        if (phase < 0.28) return "First quarter";
        if (phase < 0.47) return "Waxing gibbous";
        if (phase < 0.53) return "Full moon";
        if (phase < 0.72) return "Waning gibbous";
        if (phase < 0.78) return "Last quarter";
        return "Waning crescent";
    }

    /** Rise and set as L-seconds for the local day starting at dayStartL (local midnight as L-seconds). -1 when none that day. */
    public static long[] riseSet(long dayStartL, int utcOff, double lat, double lon) {
        long startUtcMs = (dayStartL - utcOff) * 1000L;
        double h0 = 0.133, prev = altitudeDeg(startUtcMs, lat, lon) - h0;
        long rise = -1, set = -1;
        for (int i = 1; i <= 48; i++) { // 30 min steps with linear crossing
            long t = startUtcMs + i * 1800000L;
            double cur = altitudeDeg(t, lat, lon) - h0;
            if (prev < 0 && cur >= 0 && rise < 0) rise = cross(t - 1800000L, prev, cur, utcOff);
            if (prev >= 0 && cur < 0 && set < 0) set = cross(t - 1800000L, prev, cur, utcOff);
            prev = cur;
        }
        return new long[]{rise, set};
    }

    private static long cross(long t0, double a, double b, int utcOff) {
        double f = a / (a - b);
        return (long) ((t0 + f * 1800000L) / 1000) + utcOff;
    }
}
