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
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.*;

/** Data layer: Open-Meteo forecast + geocoding. All "L-times" are local wall-clock seconds stored as if UTC. */
public class Wx {
    public static class Place {
        public String name = "", sub = "", street = "", dist = "";
        /** Name shown to the user: "Street, Area" when a street is known (GPS place only), else the area. */
        /** v2.28: every part of the place name, untruncated, one per line, no repeats. Shown when the user taps the name in the app. */
        public String fullName() {
            java.util.LinkedHashSet<String> parts = new java.util.LinkedHashSet<String>();
            String[] raw = {street, name, dist, sub};
            for (String r : raw) {
                if (r == null) continue;
                String t = r.replaceAll("\\s+", " ").trim();
                if (t.length() == 0 || "null".equals(t)) continue;
                boolean dup = false;
                for (String q : parts) if (q.equalsIgnoreCase(t)) dup = true;
                if (!dup) parts.add(t);
            }
            StringBuilder b = new StringBuilder();
            for (String q : parts) { if (b.length() > 0) b.append('\n'); b.append(q); }
            return b.length() == 0 ? "My location" : b.toString();
        }
        /** App main title: the area, plus the district when there is no street line to show it. */
        public String appTitle() {
            String a = gps ? Store.clean(name) : name;
            if (a == null) a = "My location";
            if (!gps) return a;
            String d = dist == null ? null : Store.clean(dist);
            if ((street == null || street.length() == 0) && d != null && !d.equalsIgnoreCase(a) && (a + ", " + d).length() <= 34) return a + ", " + d;
            return a;
        }
        /** App line under the title for the GPS place: the street only, else null (the caller shows the region and country). */
        public String appSub() {
            if (!gps || street == null || street.length() == 0) return null;
            String d = dist == null ? null : Store.clean(dist);
            return street;
        }
        /** The widget title without the street: "Area, District" or "Area". */
        public String titleNoStreet() {
            String a = gps ? Store.clean(name) : name;
            if (a == null) a = "My location";
            if (!gps) return a;
            String d = dist == null ? null : Store.clean(dist);
            if (d != null && !d.equalsIgnoreCase(a) && (a + ", " + d).length() <= 34) return a + ", " + d;
            return a;
        }
        /** Widget and list title: "St, Area" or "Area, District". */
        public String title() {
            String a = gps ? Store.clean(name) : name;
            if (a == null) a = "My location";
            if (!gps) return a;
            if (street != null && street.length() > 0) return street.replaceAll("\\bStreet\\b", "St").replaceAll("\\bRoad\\b", "Rd").replaceAll("\\bAvenue\\b", "Ave") + ", " + a;
            String d = dist == null ? null : Store.clean(dist);
            if (d != null && !d.equalsIgnoreCase(a) && (a + ", " + d).length() <= 34) return a + ", " + d;
            return a;
        }
        public double lat, lon;
        public boolean gps;
        public String key() { return gps ? "gps" : String.format(Locale.US, "%.2f,%.2f", lat, lon); }
        public JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("n", name); o.put("s", sub); o.put("la", lat); o.put("lo", lon); o.put("g", gps);
            return o;
        }
        public static Place fromJson(JSONObject o) {
            Place p = new Place();
            p.name = o.optString("n"); p.sub = o.optString("s");
            p.lat = o.optDouble("la"); p.lon = o.optDouble("lo"); p.gps = o.optBoolean("g");
            return p;
        }
    }

    public static class Weather {
        public int utcOff;
        public String tz = "";
        public double temp, feels, wind, windDir, pressure, precip, dew, uvNow;
        public int cloud;
        public Aq aq;
        public int hum, code, isDay;
        public long nowL;                 // local "now" in L-seconds (from the API's current time)
        public long fetchedAt;            // System.currentTimeMillis of the download
        public long[] hTime; public double[] hTemp; public int[] hCode, hPop, hDay;
        public long[] dDate, dRise, dSet; public double[] dMax, dMin, dUv; public int[] dCode, dPop;
        public double lat, lon;
    }

    public static class Aq {
        public double cur = -1; public long[] t = new long[0]; public double[] v = new double[0];
    }
    public static String aqUrl(double lat, double lon) {
        return String.format(Locale.US, "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.4f&longitude=%.4f&current=us_aqi&hourly=us_aqi&timezone=auto&forecast_days=1", lat, lon);
    }
    public static String fetchAqRaw(Place p) throws IOException { return get(aqUrl(p.lat, p.lon), 10000); }
    /**
     * v2.91: is the feed blank around now? A model with no data for a place answers with zeros
     * rather than nulls: on 15 Dec Cairo's default CAMS domain gave current 0, two real values
     * at the start of the day and zeros from 02:00 on, which the card read as a real "0 Good".
     * A zero is only believed when it stands alone: three or more blank hours in a row across
     * the current hour means the model has nothing here, while an isolated zero inside a real
     * series, and every positive reading, is left alone.
     */
    public static boolean aqBlankNow(Aq a, long nowSec) {
        if (a == null) return true;
        if (a.cur > 0) return false;
        int n = a.v.length;
        if (n == 0) return true;
        int nh = (int) ((((nowSec % 86400) + 86400) % 86400) / 3600);
        if (nh >= n) nh = n - 1;
        int run = 0;
        for (int i = nh; i >= 0 && a.v[i] <= 0; i--) run++;
        for (int i = nh + 1; i < n && a.v[i] <= 0; i++) run++;
        return run >= 3;
    }

    public static Aq parseAq(String raw) throws Exception {
        JSONObject o = new JSONObject(raw);
        Aq a = new Aq();
        JSONObject c = o.optJSONObject("current");
        if (c != null && !c.isNull("us_aqi")) a.cur = c.optDouble("us_aqi", -1);
        JSONObject h = o.optJSONObject("hourly");
        if (h != null) {
            JSONArray t = h.getJSONArray("time"), v = h.getJSONArray("us_aqi");
            a.t = new long[t.length()]; a.v = new double[t.length()];
            for (int i = 0; i < t.length(); i++) { a.t[i] = parseL(t.getString(i)); a.v[i] = v.isNull(i) ? -1 : v.optDouble(i, -1); }
        }
        return a;
    }
    public static String aqName(double a) {
        return a < 0 ? "--" : a <= 50 ? "Good" : a <= 100 ? "Moderate" : a <= 150 ? "Unhealthy for sensitive groups" : a <= 200 ? "Unhealthy" : a <= 300 ? "Very unhealthy" : "Hazardous";
    }
    public static int aqColor(double a) {
        return a < 0 ? 0x44FFFFFF : a <= 50 ? 0xFF4CAF50 : a <= 100 ? 0xFFB5B33A : a <= 150 ? 0xFFE8892B : a <= 200 ? 0xFFD9534F : a <= 300 ? 0xFF9C4FB5 : 0xFF8B2A3A;
    }
    public static String compass(double d) {
        String[] n = {"N","NNE","NE","ENE","E","ESE","SE","SSE","S","SSW","SW","WSW","W","WNW","NW","NNW"};
        return n[(int) Math.round(((d % 360) + 360) % 360 / 22.5) % 16];
    }

    static long parseL(String s) throws Exception {
        SimpleDateFormat f = new SimpleDateFormat(s.length() > 10 ? "yyyy-MM-dd'T'HH:mm" : "yyyy-MM-dd", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.parse(s).getTime() / 1000;
    }

    public static String get(String url, int timeoutMs) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeoutMs); c.setReadTimeout(timeoutMs);
        c.setRequestProperty("User-Agent", "TahsinWeather/1.0 (personal app)");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder(); String l;
            while ((l = r.readLine()) != null) sb.append(l);
            r.close();
            return sb.toString();
        } finally { c.disconnect(); }
    }

    public static String forecastUrl(double lat, double lon) {
        return String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
            + "&current=temperature_2m,apparent_temperature,relative_humidity_2m,is_day,weather_code,wind_speed_10m,wind_direction_10m,surface_pressure,precipitation,cloud_cover,dew_point_2m,uv_index"
            + "&hourly=temperature_2m,weather_code,precipitation_probability,is_day"
            + "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,precipitation_probability_max,uv_index_max"
            + "&timezone=auto&forecast_days=8&wind_speed_unit=kmh", lat, lon);
    }

    public static String fetchRaw(Place p) throws IOException { return get(forecastUrl(p.lat, p.lon), 15000); }

    public static Weather parse(String raw) throws Exception {
        JSONObject o = new JSONObject(raw);
        Weather w = new Weather();
        w.utcOff = o.optInt("utc_offset_seconds");
        w.tz = o.optString("timezone");
        w.lat = o.optDouble("latitude"); w.lon = o.optDouble("longitude");
        JSONObject c = o.getJSONObject("current");
        w.temp = c.optDouble("temperature_2m"); w.feels = c.optDouble("apparent_temperature");
        w.hum = c.optInt("relative_humidity_2m"); w.isDay = c.optInt("is_day", 1);
        w.code = c.optInt("weather_code"); w.wind = c.optDouble("wind_speed_10m");
        w.windDir = c.optDouble("wind_direction_10m"); w.pressure = c.optDouble("surface_pressure");
        w.precip = c.optDouble("precipitation", 0); w.cloud = c.optInt("cloud_cover"); w.dew = c.optDouble("dew_point_2m"); w.uvNow = c.optDouble("uv_index", 0);
        w.nowL = parseL(c.getString("time"));
        JSONObject h = o.getJSONObject("hourly");
        JSONArray ht = h.getJSONArray("time");
        int n = ht.length();
        w.hTime = new long[n]; w.hTemp = new double[n]; w.hCode = new int[n]; w.hPop = new int[n]; w.hDay = new int[n];
        for (int i = 0; i < n; i++) {
            w.hTime[i] = parseL(ht.getString(i));
            w.hTemp[i] = h.getJSONArray("temperature_2m").optDouble(i);
            w.hCode[i] = h.getJSONArray("weather_code").optInt(i);
            w.hPop[i] = h.getJSONArray("precipitation_probability").optInt(i);
            w.hDay[i] = h.getJSONArray("is_day").optInt(i, 1);
        }
        JSONObject d = o.getJSONObject("daily");
        JSONArray dt = d.getJSONArray("time");
        int m = dt.length();
        w.dDate = new long[m]; w.dRise = new long[m]; w.dSet = new long[m];
        w.dMax = new double[m]; w.dMin = new double[m]; w.dUv = new double[m]; w.dCode = new int[m]; w.dPop = new int[m];
        for (int i = 0; i < m; i++) {
            w.dDate[i] = parseL(dt.getString(i));
            w.dRise[i] = parseL(d.getJSONArray("sunrise").getString(i));
            w.dSet[i] = parseL(d.getJSONArray("sunset").getString(i));
            w.dMax[i] = d.getJSONArray("temperature_2m_max").optDouble(i);
            w.dMin[i] = d.getJSONArray("temperature_2m_min").optDouble(i);
            w.dUv[i] = d.getJSONArray("uv_index_max").optDouble(i);
            w.dCode[i] = d.getJSONArray("weather_code").optInt(i);
            w.dPop[i] = d.getJSONArray("precipitation_probability_max").optInt(i);
        }
        return w;
    }

    /** Current local time in L-seconds for the place: the phone clock plus the place's UTC offset.
     *  v2.61: this used to be the API's own "current.time" advanced by the age of the download, but the API
     *  reports that time on a 15-minute grid, so the app's clock ran up to 15 minutes behind the phone - the
     *  prayer countdown and the gold tile sat on a prayer that had already passed. The phone clock is exact,
     *  and utcOff still turns it into the place's local time, so a place in another zone stays correct. */
    public static long nowL(Weather w) {
        int off = w.utcOff;
        if (off == 0) off = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000;
        return System.currentTimeMillis() / 1000 + off;
    }

    public static class Found { public Place p = new Place(); public String country = ""; }

    public static List<Found> search(String q) throws Exception {
        String url = "https://geocoding-api.open-meteo.com/v1/search?count=10&language=en&format=json&name=" + java.net.URLEncoder.encode(q, "UTF-8");
        JSONObject o = new JSONObject(get(url, 12000));
        List<Found> out = new ArrayList<>();
        JSONArray r = o.optJSONArray("results");
        if (r == null) return out;
        for (int i = 0; i < r.length(); i++) {
            JSONObject x = r.getJSONObject(i);
            Found f = new Found();
            f.p.name = x.optString("name");
            String a1 = x.optString("admin1", ""), co = x.optString("country", "");
            f.p.sub = (a1.length() > 0 && !a1.equals(f.p.name) ? a1 + ", " : "") + co;
            f.p.lat = x.optDouble("latitude"); f.p.lon = x.optDouble("longitude");
            f.country = co;
            out.add(f);
        }
        return out;
    }

    /** WMO weather code -> 0 clear,1 partly,2 cloudy,3 fog,4 drizzle/rain,5 heavy rain,6 snow,7 storm,8 ice (freezing rain/drizzle). */
    public static int kind(int code) {
        if (code == 0) return 0;
        if (code == 1 || code == 2) return 1;
        if (code == 3) return 2;
        if (code == 45 || code == 48) return 3;
        if (code == 56 || code == 57 || code == 66 || code == 67) return 8; // freezing drizzle / freezing rain = ice
        if (code >= 51 && code <= 55) return 4;
        if (code == 61 || code == 63 || code == 80 || code == 81) return 4;
        if (code == 65 || code == 82) return 5;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return 6;
        if (code >= 95) return 7;
        return 2;
    }

    public static String label(int code) {
        switch (code) {
            case 0: return "Clear sky";
            case 1: return "Mostly clear";
            case 2: return "Partly cloudy";
            case 3: return "Overcast";
            case 45: case 48: return "Fog";
            case 51: case 53: case 55: return "Drizzle";
            case 56: case 57: return "Freezing drizzle";
            case 61: return "Light rain";
            case 63: return "Rain";
            case 65: return "Heavy rain";
            case 66: case 67: return "Freezing rain";
            case 71: case 73: case 75: case 77: return "Snow";
            case 80: return "Light showers";
            case 81: return "Rain showers";
            case 82: return "Heavy showers";
            case 85: case 86: return "Snow showers";
            case 95: return "Thunderstorm";
            case 96: case 99: return "Thunderstorm with hail";
        }
        return "Cloudy";
    }

    public static String windDirName(double d) {
        String[] n = {"from the north", "from the north-east", "from the east", "from the south-east", "from the south", "from the south-west", "from the west", "from the north-west"};
        return n[(int) Math.round(((d % 360) + 360) % 360 / 45.0) % 8];
    }
}
