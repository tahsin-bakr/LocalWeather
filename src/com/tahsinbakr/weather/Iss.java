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

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * v3.10 test build: the International Space Station, live.
 *
 * Position, altitude, ground speed, footprint and the sub-solar point come from wheretheiss.at, a
 * free public service that needs no key and no account (https://wheretheiss.at/w/developer).
 * The sub-solar point in the same response is what the day/night edge on the map is drawn from.
 *
 * Nothing is invented when the network is down: the caller keeps the last fix it had and says so.
 */
public class Iss {

    static final String BASE = "https://api.wheretheiss.at/v1/satellites/25544";
    static final double EARTH_KM = 6371.0088;

    /** One live fix of the station. */
    public static class Fix {
        public double lat, lon;             // degrees, sub-point on the ground
        public double altKm;                // km above the ellipsoid
        public double velKmh;               // ground speed, km/h
        public double footprintKm;          // diameter of the area it can see, km
        public double solarLat, solarLon;   // sub-solar point, for the day/night edge
        public String visibility = "";      // "daylight" or "eclipsed"
        public long ts;                     // unix seconds, as the API reports it
    }

    /** One sample of the ground track. */
    public static class TrackPoint {
        public final double lat, lon;
        public final long ts;
        public TrackPoint(double lat, double lon, long ts) { this.lat = lat; this.lon = lon; this.ts = ts; }
    }

    /** Longitude folded into -180..180: the feed sometimes reports 0..360, which would plot off the map. */
    static double norm(double lon) {
        double x = ((lon + 540.0) % 360.0 + 360.0) % 360.0 - 180.0;
        return x;
    }

    static Fix parse(JSONObject o) {
        Fix f = new Fix();
        f.lat = o.optDouble("latitude");
        f.lon = norm(o.optDouble("longitude"));
        f.altKm = o.optDouble("altitude");
        f.velKmh = o.optDouble("velocity");
        f.footprintKm = o.optDouble("footprint");
        f.solarLat = o.optDouble("solar_lat");
        f.solarLon = norm(o.optDouble("solar_lon"));
        f.visibility = o.optString("visibility", "");
        f.ts = o.optLong("timestamp");
        return f;
    }

    /** Where the station is right now. Throws on a network or parse failure. */
    public static Fix now() throws Exception {
        return parse(new JSONObject(Wx.get(BASE, 8000)));
    }

    /**
     * Ground track around now: backMin behind, aheadMin ahead, one sample every stepMin minutes.
     * The endpoint takes a list of timestamps; a long list is split if it refuses one.
     */
    public static List<TrackPoint> track(long nowSec, int backMin, int aheadMin, int stepMin) throws Exception {
        List<Long> stamps = new ArrayList<Long>();
        long from = nowSec - backMin * 60L, to = nowSec + aheadMin * 60L;
        for (long t = from; t <= to; t += stepMin * 60L) stamps.add(t);
        List<TrackPoint> out = new ArrayList<TrackPoint>();
        try {
            out.addAll(positions(stamps));
        } catch (Exception oneShot) {
            out.clear();
            for (int i = 0; i < stamps.size(); i += 10) {
                if (i > 0) { try { Thread.sleep(1100); } catch (InterruptedException ignore) {} }
                out.addAll(positions(stamps.subList(i, Math.min(stamps.size(), i + 10))));
            }
        }
        Collections.sort(out, new Comparator<TrackPoint>() {
            public int compare(TrackPoint a, TrackPoint b) { return Long.compare(a.ts, b.ts); }
        });
        return out;
    }

    static List<TrackPoint> positions(List<Long> stamps) throws Exception {
        StringBuilder u = new StringBuilder(BASE).append("/positions?timestamps=");
        for (int i = 0; i < stamps.size(); i++) { if (i > 0) u.append(','); u.append(stamps.get(i)); }
        JSONArray a = new JSONArray(Wx.get(u.toString(), 12000));
        List<TrackPoint> out = new ArrayList<TrackPoint>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            out.add(new TrackPoint(o.optDouble("latitude"), norm(o.optDouble("longitude")), o.optLong("timestamp")));
        }
        return out;
    }

    /** Great-circle distance in km. */
    public static double km(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_KM * Math.asin(Math.min(1, Math.sqrt(a)));
    }
}
