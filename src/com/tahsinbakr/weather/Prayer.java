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

/** Prayer times computed offline (no network): standard solar formulas as in the PrayTimes.org reference algorithm.
 *  Method: Egyptian General Authority of Survey (Fajr 19.5, Isha 17.5), Asr standard (shadow = 1 x object), Maghrib at sunset (0.833 deg). */
public class Prayer {
    public static final double FAJR_ANGLE = 19.5, ISHA_ANGLE = 17.5, SUN_ANGLE = 0.833;
    public static final int FAJR = 0, SUNRISE = 1, DHUHR = 2, ASR = 3, MAGHRIB = 4, ISHA = 5;

    static double rad(double d) { return Math.toRadians(d); }
    static double deg(double r) { return Math.toDegrees(r); }
    static double fixAngle(double a) { a = a % 360; return a < 0 ? a + 360 : a; }
    static double fixHour(double h) { h = h % 24; return h < 0 ? h + 24 : h; }
    static double julian(int y, int m, int d) {
        if (m <= 2) { y -= 1; m += 12; }
        double A = Math.floor(y / 100.0), B = 2 - A + Math.floor(A / 4);
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + B - 1524.5;
    }
    /** {declination degrees, equation of time hours} */
    static double[] sun(double jd) {
        double D = jd - 2451545.0;
        double g = fixAngle(357.529 + 0.98560028 * D), q = fixAngle(280.459 + 0.98564736 * D);
        double L = fixAngle(q + 1.915 * Math.sin(rad(g)) + 0.020 * Math.sin(rad(2 * g)));
        double e = 23.439 - 0.00000036 * D;
        double RA = fixHour(deg(Math.atan2(Math.cos(rad(e)) * Math.sin(rad(L)), Math.cos(rad(L)))) / 15);
        double eqt = q / 15 - RA;
        if (eqt > 12) eqt -= 24; if (eqt < -12) eqt += 24;
        return new double[]{deg(Math.asin(Math.sin(rad(e)) * Math.sin(rad(L)))), eqt};
    }
    static double midDay(double jd, double t) { return fixHour(12 - sun(jd + t)[1]); }
    static double angleTime(double jd, double lat, double angle, double t, int dir) {
        double decl = sun(jd + t)[0], noon = midDay(jd, t);
        double a = (-Math.sin(rad(angle)) - Math.sin(rad(decl)) * Math.sin(rad(lat))) / (Math.cos(rad(decl)) * Math.cos(rad(lat)));
        if (a < -1 || a > 1) return Double.NaN;
        return noon + dir * deg(Math.acos(a)) / 15;
    }
    static double asrTime(double jd, double lat, double factor, double t) {
        double decl = sun(jd + t)[0];
        double angle = -deg(Math.atan(1.0 / (factor + Math.tan(rad(Math.abs(lat - decl))))));
        return angleTime(jd, lat, angle, t, 1);
    }
    /** Local clock hours (0..24, NaN if the sun never reaches the angle) for {fajr, sunrise, dhuhr, asr, maghrib, isha}.
     *  tz = UTC offset of the place in hours. */
    public static double[] times(double lat, double lon, int y, int m, int d, double tz) {
        double jd = julian(y, m, d) - lon / (15 * 24.0);
        double adj = tz - lon / 15.0;
        double fajr = angleTime(jd, lat, FAJR_ANGLE, 5 / 24.0, -1);
        double rise = angleTime(jd, lat, SUN_ANGLE, 6 / 24.0, -1);
        double dhuhr = midDay(jd, 12 / 24.0);
        double asr = asrTime(jd, lat, 1, 13 / 24.0);
        double set = angleTime(jd, lat, SUN_ANGLE, 18 / 24.0, 1);
        double isha = angleTime(jd, lat, ISHA_ANGLE, 18 / 24.0, 1);
        return new double[]{fajr + adj, rise + adj, dhuhr + adj, asr + adj, set + adj, isha + adj};
    }
    /** Whole minutes after local midnight (rounded to nearest), or -1 if not computable. */
    public static int minutes(double hours) {
        if (Double.isNaN(hours)) return -1;
        return (int) Math.floor(hours * 60 + 0.5);
    }
}
