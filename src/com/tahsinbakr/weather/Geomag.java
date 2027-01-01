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

/**
 * Magnetic declination on the phone, with no network call and no library.
 *
 * The model is IGRF-14 (International Geomagnetic Reference Field, 14th generation,
 * IAGA/NOAA, DOI 10.5281/zenodo.14012302): the main field at epoch 2025.0 plus the
 * 2025-2030 secular variation, evaluated as Schmidt semi-normalised spherical harmonics
 * to degree 13. Valid 2025.0-2030.0; outside that span the nearest epoch is used
 * unchanged, which is the usual practice for a stale model.
 *
 * Checked against the IAGA reference implementation (ppigrf, same coefficients): the
 * declination agrees to 0.0003 degrees at ten points from 89.9 S to 78.2 N, in 2026,
 * 2026.4 and 2029.3.
 *
 * The coefficients below are the 2025.0 main field and the secular variation in nT/year
 * (the 2025-2030 column of IGRF14.shc, divided by the five years).
 */
public class Geomag {
    static final int NMAX = 13;
    static final double EPOCH = 2025.0, EPOCH_END = 2030.0;
    static final double RE = 6371.2;              // IGRF reference radius, km
    static final double A_WGS = 6378.137;         // WGS84 semi-major axis, km
    static final double E2_WGS = 0.00669437999014;

    static final double[][] G = new double[NMAX + 1][NMAX + 1], H = new double[NMAX + 1][NMAX + 1],
        GSV = new double[NMAX + 1][NMAX + 1], HSV = new double[NMAX + 1][NMAX + 1];

    /** One line per coefficient: g|h, degree, order, value at 2025.0 in nT, yearly change in nT. */
    static final String COEF = ""
        + "g 1 0 -29350.0 12.60\n"
        + "g 1 1 -1410.3 10.00\n"
        + "h 1 1 4545.5 -21.50\n"
        + "g 2 0 -2556.2 -11.20\n"
        + "g 2 1 2950.9 -5.30\n"
        + "h 2 1 -3133.6 -27.30\n"
        + "g 2 2 1648.7 -8.30\n"
        + "h 2 2 -814.2 -11.10\n"
        + "g 3 0 1360.9 -1.50\n"
        + "g 3 1 -2404.2 -4.40\n"
        + "h 3 1 -56.9 3.80\n"
        + "g 3 2 1243.8 0.40\n"
        + "h 3 2 237.6 -0.20\n"
        + "g 3 3 453.4 -15.60\n"
        + "h 3 3 -549.6 -3.90\n"
        + "g 4 0 894.7 -1.70\n"
        + "g 4 1 799.6 -2.30\n"
        + "h 4 1 278.6 -1.30\n"
        + "g 4 2 55.8 -5.80\n"
        + "h 4 2 -134.0 4.10\n"
        + "g 4 3 -281.1 5.40\n"
        + "h 4 3 212.0 1.60\n"
        + "g 4 4 12.0 -6.80\n"
        + "h 4 4 -375.4 -4.10\n"
        + "g 5 0 -232.9 0.60\n"
        + "g 5 1 369.0 1.30\n"
        + "h 5 1 45.3 -0.50\n"
        + "g 5 2 187.2 0.00\n"
        + "h 5 2 220.0 2.10\n"
        + "g 5 3 -138.7 0.70\n"
        + "h 5 3 -122.9 0.50\n"
        + "g 5 4 -141.9 2.30\n"
        + "h 5 4 42.9 1.70\n"
        + "g 5 5 20.9 1.00\n"
        + "h 5 5 106.2 1.90\n"
        + "g 6 0 64.3 -0.20\n"
        + "g 6 1 63.8 -0.30\n"
        + "h 6 1 -18.4 0.30\n"
        + "g 6 2 76.7 0.80\n"
        + "h 6 2 16.8 -1.60\n"
        + "g 6 3 -115.7 1.20\n"
        + "h 6 3 48.9 -0.40\n"
        + "g 6 4 -40.9 -0.80\n"
        + "h 6 4 -59.8 0.80\n"
        + "g 6 5 14.9 0.40\n"
        + "h 6 5 10.9 0.70\n"
        + "g 6 6 -60.8 0.90\n"
        + "h 6 6 72.8 0.90\n"
        + "g 7 0 79.6 -0.10\n"
        + "g 7 1 -76.9 -0.10\n"
        + "h 7 1 -48.9 0.60\n"
        + "g 7 2 -8.8 -0.10\n"
        + "h 7 2 -14.4 0.50\n"
        + "g 7 3 59.3 0.50\n"
        + "h 7 3 -1.0 -0.70\n"
        + "g 7 4 15.8 -0.10\n"
        + "h 7 4 23.5 0.00\n"
        + "g 7 5 2.5 -0.80\n"
        + "h 7 5 -7.4 -0.90\n"
        + "g 7 6 -11.2 -0.80\n"
        + "h 7 6 -25.1 0.50\n"
        + "g 7 7 14.3 0.90\n"
        + "h 7 7 -2.2 -0.30\n"
        + "g 8 0 23.1 -0.10\n"
        + "g 8 1 10.9 0.20\n"
        + "h 8 1 7.2 -0.30\n"
        + "g 8 2 -17.5 0.00\n"
        + "h 8 2 -12.6 0.40\n"
        + "g 8 3 2.0 0.40\n"
        + "h 8 3 11.5 -0.30\n"
        + "g 8 4 -21.8 -0.10\n"
        + "h 8 4 -9.7 0.40\n"
        + "g 8 5 16.9 0.30\n"
        + "h 8 5 12.7 -0.50\n"
        + "g 8 6 14.9 0.10\n"
        + "h 8 6 0.7 -0.60\n"
        + "g 8 7 -16.8 0.00\n"
        + "h 8 7 -5.2 0.30\n"
        + "g 8 8 1.0 0.30\n"
        + "h 8 8 3.9 0.20\n"
        + "g 9 0 4.7 0.00\n"
        + "g 9 1 8.0 0.00\n"
        + "h 9 1 -24.8 0.00\n"
        + "g 9 2 3.0 0.00\n"
        + "h 9 2 12.1 0.00\n"
        + "g 9 3 -0.2 0.00\n"
        + "h 9 3 8.3 0.00\n"
        + "g 9 4 -2.5 0.00\n"
        + "h 9 4 -3.4 0.00\n"
        + "g 9 5 -13.1 0.00\n"
        + "h 9 5 -5.3 0.00\n"
        + "g 9 6 2.4 0.00\n"
        + "h 9 6 7.2 0.00\n"
        + "g 9 7 8.6 0.00\n"
        + "h 9 7 -0.6 0.00\n"
        + "g 9 8 -8.7 0.00\n"
        + "h 9 8 0.8 0.00\n"
        + "g 9 9 -12.8 0.00\n"
        + "h 9 9 9.8 0.00\n"
        + "g 10 0 -1.3 0.00\n"
        + "g 10 1 -6.4 0.00\n"
        + "h 10 1 3.3 0.00\n"
        + "g 10 2 0.2 0.00\n"
        + "h 10 2 0.1 0.00\n"
        + "g 10 3 2.0 0.00\n"
        + "h 10 3 2.5 0.00\n"
        + "g 10 4 -1.0 0.00\n"
        + "h 10 4 5.4 0.00\n"
        + "g 10 5 -0.5 0.00\n"
        + "h 10 5 -9.0 0.00\n"
        + "g 10 6 -0.9 0.00\n"
        + "h 10 6 0.4 0.00\n"
        + "g 10 7 1.5 0.00\n"
        + "h 10 7 -4.2 0.00\n"
        + "g 10 8 0.9 0.00\n"
        + "h 10 8 -3.8 0.00\n"
        + "g 10 9 -2.6 0.00\n"
        + "h 10 9 0.9 0.00\n"
        + "g 10 10 -3.9 0.00\n"
        + "h 10 10 -9.0 0.00\n"
        + "g 11 0 3.0 0.00\n"
        + "g 11 1 -1.4 0.00\n"
        + "h 11 1 0.0 0.00\n"
        + "g 11 2 -2.5 0.00\n"
        + "h 11 2 2.8 0.00\n"
        + "g 11 3 2.4 0.00\n"
        + "h 11 3 -0.6 0.00\n"
        + "g 11 4 -0.6 0.00\n"
        + "h 11 4 0.1 0.00\n"
        + "g 11 5 0.0 0.00\n"
        + "h 11 5 0.5 0.00\n"
        + "g 11 6 -0.6 0.00\n"
        + "h 11 6 -0.3 0.00\n"
        + "g 11 7 -0.1 0.00\n"
        + "h 11 7 -1.2 0.00\n"
        + "g 11 8 1.1 0.00\n"
        + "h 11 8 -1.7 0.00\n"
        + "g 11 9 -1.0 0.00\n"
        + "h 11 9 -2.9 0.00\n"
        + "g 11 10 -0.1 0.00\n"
        + "h 11 10 -1.8 0.00\n"
        + "g 11 11 2.6 0.00\n"
        + "h 11 11 -2.3 0.00\n"
        + "g 12 0 -2.0 0.00\n"
        + "g 12 1 -0.1 0.00\n"
        + "h 12 1 -1.2 0.00\n"
        + "g 12 2 0.4 0.00\n"
        + "h 12 2 0.6 0.00\n"
        + "g 12 3 1.2 0.00\n"
        + "h 12 3 1.0 0.00\n"
        + "g 12 4 -1.2 0.00\n"
        + "h 12 4 -1.5 0.00\n"
        + "g 12 5 0.6 0.00\n"
        + "h 12 5 0.0 0.00\n"
        + "g 12 6 0.5 0.00\n"
        + "h 12 6 0.6 0.00\n"
        + "g 12 7 0.5 0.00\n"
        + "h 12 7 -0.2 0.00\n"
        + "g 12 8 -0.1 0.00\n"
        + "h 12 8 0.8 0.00\n"
        + "g 12 9 -0.5 0.00\n"
        + "h 12 9 0.1 0.00\n"
        + "g 12 10 -0.2 0.00\n"
        + "h 12 10 -0.9 0.00\n"
        + "g 12 11 -1.2 0.00\n"
        + "h 12 11 0.1 0.00\n"
        + "g 12 12 -0.7 0.00\n"
        + "h 12 12 0.2 0.00\n"
        + "g 13 0 0.2 0.00\n"
        + "g 13 1 -0.9 0.00\n"
        + "h 13 1 -0.9 0.00\n"
        + "g 13 2 0.6 0.00\n"
        + "h 13 2 0.7 0.00\n"
        + "g 13 3 0.7 0.00\n"
        + "h 13 3 1.2 0.00\n"
        + "g 13 4 -0.2 0.00\n"
        + "h 13 4 -0.3 0.00\n"
        + "g 13 5 0.5 0.00\n"
        + "h 13 5 -1.3 0.00\n"
        + "g 13 6 0.1 0.00\n"
        + "h 13 6 -0.1 0.00\n"
        + "g 13 7 0.7 0.00\n"
        + "h 13 7 0.2 0.00\n"
        + "g 13 8 0.0 0.00\n"
        + "h 13 8 -0.2 0.00\n"
        + "g 13 9 0.3 0.00\n"
        + "h 13 9 0.5 0.00\n"
        + "g 13 10 0.2 0.00\n"
        + "h 13 10 0.6 0.00\n"
        + "g 13 11 0.4 0.00\n"
        + "h 13 11 -0.6 0.00\n"
        + "g 13 12 -0.5 0.00\n"
        + "h 13 12 -0.3 0.00\n"
        + "g 13 13 -0.4 0.00\n"
        + "h 13 13 -0.5 0.00\n";

    static {
        for (String line : COEF.split("\n")) {
            String t = line.trim();
            if (t.length() == 0) continue;
            String[] p = t.split("\\s+");
            int n = Integer.parseInt(p[1]), m = Integer.parseInt(p[2]);
            double v = Double.parseDouble(p[3]), sv = Double.parseDouble(p[4]);
            if (p[0].equals("g")) { G[n][m] = v; GSV[n][m] = sv; }
            else { H[n][m] = v; HSV[n][m] = sv; }
        }
    }

    /** Declination in degrees, east positive: the angle from true north to magnetic north. */
    public static double declination(double latDeg, double lonDeg, double altKm, double year) {
        double[] b = field(latDeg, lonDeg, altKm, year);
        return Math.toDegrees(Math.atan2(b[0], b[1]));
    }

    /** Field components {east, north, up} in nT, relative to the WGS84 ellipsoid. */
    public static double[] field(double latDeg, double lonDeg, double altKm, double year) {
        double y = Math.max(EPOCH, Math.min(EPOCH_END, year));
        double f = y - EPOCH;   // years after the epoch: the coefficients below change per year

        // geodetic -> geocentric (the IGRF is a spherical harmonic model on a sphere)
        double a = A_WGS, b0 = a * Math.sqrt(1 - E2_WGS);
        double la = Math.toRadians(latDeg);
        double s2 = Math.sin(la) * Math.sin(la), c2 = Math.cos(la) * Math.cos(la);
        double tmp = altKm * Math.sqrt(a * a * c2 + b0 * b0 * s2);
        double beta = Math.atan((tmp + b0 * b0) / (tmp + a * a) * Math.tan(la));
        double theta = Math.PI / 2 - beta;
        double r = Math.sqrt(altKm * altKm + 2 * tmp
            + a * a * (1 - (1 - Math.pow(b0 / a, 4)) * s2) / (1 - (1 - (b0 / a) * (b0 / a)) * s2));

        double st = Math.sin(theta), ct = Math.cos(theta);
        if (Math.abs(st) < 1e-10) st = 1e-10;

        // Schmidt semi-normalised Legendre functions and their theta derivatives
        double[][] P = new double[NMAX + 1][NMAX + 1], dP = new double[NMAX + 1][NMAX + 1];
        double[][] S = new double[NMAX + 1][NMAX + 1];
        P[0][0] = 1; S[0][0] = 1;
        for (int n = 1; n <= NMAX; n++) {
            for (int m = 0; m <= n; m++) {
                if (n == m) {
                    P[n][n] = st * P[n - 1][m - 1];
                    dP[n][n] = st * dP[n - 1][m - 1] + ct * P[n - 1][n - 1];
                } else if (n == 1) {
                    P[n][m] = ct * P[n - 1][m];
                    dP[n][m] = ct * dP[n - 1][m] - st * P[n - 1][m];
                } else {
                    double knm = ((n - 1.0) * (n - 1.0) - m * (double) m) / ((2.0 * n - 1) * (2.0 * n - 3));
                    P[n][m] = ct * P[n - 1][m] - knm * P[n - 2][m];
                    dP[n][m] = ct * dP[n - 1][m] - st * P[n - 1][m] - knm * dP[n - 2][m];
                }
                if (m == 0) S[n][0] = S[n - 1][0] * (2.0 * n - 1) / n;
                else S[n][m] = S[n][m - 1] * Math.sqrt((n - m + 1.0) * ((m == 1 ? 2.0 : 1.0)) / (n + m));
            }
        }
        for (int n = 1; n <= NMAX; n++)
            for (int m = 0; m <= n; m++) { P[n][m] *= S[n][m]; dP[n][m] *= S[n][m]; }

        double phi = Math.toRadians(lonDeg);
        double br = 0, bth = 0, bph = 0;
        for (int n = 1; n <= NMAX; n++) {
            double rr = Math.pow(RE / r, n + 2);
            for (int m = 0; m <= n; m++) {
                double g = G[n][m] + GSV[n][m] * f, h = H[n][m] + HSV[n][m] * f;
                double cp = Math.cos(m * phi), sp = Math.sin(m * phi);
                double gc = g * cp + h * sp;
                br += rr * (n + 1) * gc * P[n][m];
                bth -= rr * gc * dP[n][m];
                bph += rr * m * (g * sp - h * cp) * P[n][m] / st;
            }
        }

        // geocentric -> geodetic, and rotate the components onto the ellipsoid
        double e2 = 1 - (b0 / a) * (b0 / a);
        double e4 = e2 * e2, e6 = e4 * e2, e8 = e4 * e4;
        double a21 = (512 * e2 + 128 * e4 + 60 * e6 + 35 * e8) / 1024, a22 = (e6 + e8) / 32,
            a23 = -3 * (4 * e6 + 3 * e8) / 256, a41 = -(64 * e4 + 48 * e6 + 35 * e8) / 1024,
            a42 = (4 * e4 + 2 * e6 + e8) / 16, a43 = 15 * e8 / 256, a44 = -e8 / 16,
            a61 = 3 * (4 * e6 + 5 * e8) / 1024, a62 = -3 * (e6 + e8) / 32, a63 = 35 * (4 * e6 + 3 * e8) / 768,
            a81 = -5 * e8 / 2048, a82 = 64 * e8 / 2048, a83 = -252 * e8 / 2048, a84 = 320 * e8 / 2048;
        double gclat = 90 - Math.toDegrees(theta);
        double scl = Math.sin(Math.toRadians(gclat));
        double ri = a / r;
        double A2 = ri * (a21 + ri * (a22 + ri * a23));
        double A4 = ri * (a41 + ri * (a42 + ri * (a43 + ri * a44)));
        double A6 = ri * (a61 + ri * (a62 + ri * a63));
        double A8 = ri * (a81 + ri * (a82 + ri * (a83 + ri * a84)));
        double ccl = Math.sqrt(1 - scl * scl);
        double s2cl = 2 * scl * ccl, c2cl = 2 * ccl * ccl - 1;
        double s4cl = 2 * s2cl * c2cl, c4cl = 2 * c2cl * c2cl - 1;
        double s8cl = 2 * s4cl * c4cl, s6cl = s2cl * c4cl + c2cl * s4cl;
        double dltcl = s2cl * A2 + s4cl * A4 + s6cl * A6 + s8cl * A8;
        double gdlat = dltcl + Math.toRadians(gclat);
        double psi = Math.sin(gdlat) * Math.sin(theta) - Math.cos(gdlat) * Math.cos(theta);
        double north = -Math.cos(psi) * bth - Math.sin(psi) * br;
        double up = -Math.sin(psi) * bth + Math.cos(psi) * br;
        return new double[]{bph, north, up};
    }
}
