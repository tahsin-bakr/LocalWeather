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

import android.content.*;
import android.location.*;
import org.json.*;
import java.util.*;

public class Store {
    public static final int MAX_PLACES = 10;
    final SharedPreferences sp;

    /** Manual Hijri date correction, -2..+2 days (gear icon in the Prayer Times card). */
    /** Azan prayer-time notifications on/off (toggle in the Prayer Times card). */
    /** Prayer alerts on/off. A fresh install starts ON as soon as a real place exists, so the alarms
     *  are set on the first open without hunting for the switch. all() falls back to Cairo, so ask
     *  gps()/saved() for a real place here. An explicit on/off by the user always wins. */
    public boolean azanOn() {
        if (sp.contains("azanOn")) return sp.getBoolean("azanOn", false);
        return gps() != null || !saved().isEmpty();   // sideload build: ON as soon as a real place exists
    }
    public void setAzanOn(boolean on) { sp.edit().putBoolean("azanOn", on).apply(); }
    public int hijriAdj() { return Math.max(-2, Math.min(2, sp.getInt("hijAdj", 0))); }
    public void setHijriAdj(int a) { sp.edit().putInt("hijAdj", Math.max(-2, Math.min(2, a))).apply(); }
    /** v3.08: temperature unit, 0 = Celsius, 1 = Fahrenheit. The one stored copy of the choice. */
    public int unit() { return sp.getInt("unit", 0) == 1 ? 1 : 0; }
    public void setUnit(int u) { sp.edit().putInt("unit", u == 1 ? 1 : 0).apply(); }
    public Store(Context c) { sp = c.getApplicationContext().getSharedPreferences("wx", Context.MODE_PRIVATE); }

    public List<Wx.Place> saved() {
        List<Wx.Place> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("places", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(Wx.Place.fromJson(a.getJSONObject(i)));
        } catch (Exception ignore) {}
        return out;
    }

    public void saveAll(List<Wx.Place> l) {
        try {
            JSONArray a = new JSONArray();
            for (Wx.Place p : l) a.put(p.toJson());
            sp.edit().putString("places", a.toString()).apply();
        } catch (Exception ignore) {}
    }

    public boolean add(Wx.Place p) {
        List<Wx.Place> l = saved();
        for (Wx.Place q : l) if (q.key().equals(p.key())) return true;
        if (l.size() >= MAX_PLACES) return false;
        l.add(p);
        saveAll(l);
        return true;
    }

    public void remove(int i) {
        List<Wx.Place> l = saved();
        if (i >= 0 && i < l.size()) { l.remove(i); saveAll(l); }
    }

    /** The GPS place (kept separate: it does not count toward the 10). null if never located. */
    public Wx.Place gps() {
        if (!sp.contains("gpsLat") || !sp.getBoolean("gpsEn", false)) return null; // names saved by older builds were Arabic: re-locate
        Wx.Place p = new Wx.Place();
        p.gps = true; p.lat = Double.longBitsToDouble(sp.getLong("gpsLat", 0)); p.lon = Double.longBitsToDouble(sp.getLong("gpsLon", 0));
        String cn = clean(sp.getString("gpsName", "My location")); p.name = cn != null ? cn : "My location"; p.sub = clean(sp.getString("gpsSub", "")) != null ? sp.getString("gpsSub", "") : "";
        p.street = sp.getString("gpsStreet", ""); p.dist = sp.getString("gpsDist", "");
        return p;
    }

    public void setGps(Wx.Place p) {
        sp.edit().putLong("gpsLat", Double.doubleToLongBits(p.lat)).putLong("gpsLon", Double.doubleToLongBits(p.lon))
            .putString("gpsName", p.name).putString("gpsSub", p.sub).putString("gpsStreet", p.street == null ? "" : p.street).putString("gpsDist", p.dist == null ? "" : p.dist).putString("gpsDbg", dbg).putFloat("gpsAcc", lastAcc).putBoolean("gpsEn", true).putLong("gpsT", System.currentTimeMillis()).apply();
    }

    public float gpsAcc() { return sp.getFloat("gpsAcc", -1f); }
    public String gpsDbg() { return sp.getString("gpsDbg", ""); }
    public long gpsAge() { return System.currentTimeMillis() - sp.getLong("gpsT", 0); }

    /** Selected place is the GPS place (the one that follows the user). */
    public boolean followsGps() { return gps() != null && selected() == 0; }

    public static boolean hasBg(Context c) {
        return android.os.Build.VERSION.SDK_INT < 29 || c.checkSelfPermission("android.permission.ACCESS_BACKGROUND_LOCATION") == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
    public static boolean hasLoc(Context c) {
        return c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    /** Takes a fresh (or last known) fix and updates the GPS place: renames only after a move of 1.5 km or more. Returns the new place, or null if no fix. */
    public Wx.Place followGps(Context c, int waitMs) {
        final boolean allowOsm = waitMs > 3000; // the app may call OpenStreetMap; the short widget path only reuses a saved result
        if (!hasLoc(c)) return null;
        Location l = locate(c, waitMs);
        if (l == null) return null;
        Wx.Place old = gps();
        Wx.Place g = new Wx.Place();
        g.gps = true; g.lat = l.getLatitude(); g.lon = l.getLongitude();
        float[] r = new float[1];
        if (old != null) Location.distanceBetween(old.lat, old.lon, g.lat, g.lon, r);
        boolean accurate = good(l);
        boolean hadStreet = old != null && old.street != null && old.street.length() > 0;
        // an accurate fix is always re-named; a rough fix keeps the old name unless we moved 1.5 km or more
        if (old == null || accurate || r[0] >= 1500) {
            String[] nm = nameFor(c, g.lat, g.lon, accurate, allowOsm);
            if (accurate && nm[2].length() == 0 && hadStreet && r[0] < 100f && !nm[0].equals("My location")) nm[2] = old.street; // same spot: keep the street we already know
            if (nm[0].equals("My location") && old != null) { g.name = old.name; g.sub = old.sub; g.dist = old.dist; g.street = hadStreet && r[0] < 1500 ? old.street : ""; }
            else { g.name = nm[0]; g.sub = nm[1].length() > 40 ? "" : nm[1]; g.street = nm[2]; g.dist = nm[3]; }
        } else { g.name = old.name; g.sub = old.sub; g.street = old.street; g.dist = old.dist; dbg = dbgPart + " | rough fix, name kept"; }
        setGps(g);
        return g;
    }

    public void clearGps() { sp.edit().remove("gpsLat").remove("gpsLon").apply(); }

    /** All places shown to the user: GPS first (if any), then saved. */
    public List<Wx.Place> all() {
        List<Wx.Place> l = new ArrayList<>();
        Wx.Place g = gps();
        if (g != null) l.add(g);
        l.addAll(saved());
        if (l.isEmpty()) {
            Wx.Place cairo = new Wx.Place();
            cairo.name = "Cairo"; cairo.sub = "Egypt"; cairo.lat = 30.0444; cairo.lon = 31.2357;
            l.add(cairo);
        }
        return l;
    }

    public int selected() { return sp.getInt("sel", 0); }
    public void setSelected(int i) { sp.edit().putInt("sel", i).apply(); }

    public Wx.Place current() {
        List<Wx.Place> l = all();
        int i = Math.max(0, Math.min(l.size() - 1, selected()));
        return l.get(i);
    }

    public void putCache(Wx.Place p, String raw) {
        sp.edit().putString("c_" + p.key(), raw).putLong("t_" + p.key(), System.currentTimeMillis()).apply();
    }

    /** Parsed cached forecast or null. */
    public Wx.Weather cached(Wx.Place p) {
        String raw = sp.getString("c_" + p.key(), null);
        if (raw == null) return null;
        try {
            Wx.Weather w = Wx.parse(raw);
            // the "gps" cache is shared by every GPS position: drop a forecast that belongs to somewhere else (the API snaps to a grid, so allow 30 km)
            if (!Double.isNaN(w.lat) && !Double.isNaN(w.lon) && !Double.isNaN(p.lat) && !Double.isNaN(p.lon)) {
                float[] dd = new float[1];
                Location.distanceBetween(p.lat, p.lon, w.lat, w.lon, dd);
                if (dd[0] > 30000f) return null;
            }
            w.fetchedAt = sp.getLong("t_" + p.key(), 0);
            try { String a = sp.getString("a_" + p.key(), null); if (a != null) w.aq = Wx.parseAq(a); } catch (Exception ignore) {}
            return w;
        } catch (Exception e) { return null; }
    }

    public Wx.Weather fetch(Wx.Place p) throws Exception {
        String raw = Wx.fetchRaw(p);
        Wx.Weather w = Wx.parse(raw);
        w.fetchedAt = System.currentTimeMillis();
        putCache(p, raw);
        try { String a = Wx.fetchAqRaw(p); w.aq = Wx.parseAq(a); sp.edit().putString("a_" + p.key(), a).apply(); } catch (Exception e) {
            try { String a = sp.getString("a_" + p.key(), null); if (a != null) w.aq = Wx.parseAq(a); } catch (Exception ignore) {}
        }
        return w;
    }

    // ---- GPS + naming ----
    public static Location lastKnown(Context c) {
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        Location best = null;
        try {
            for (String pr : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(pr);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignore) {}
        return best;
    }

    public static String dbg = "";
    /** A fix is good when it is accurate to 150 m or better and at most 2 minutes old. */
    public static boolean good(Location l) {
        return l != null && l.hasAccuracy() && l.getAccuracy() <= 150f && System.currentTimeMillis() - l.getTime() <= 120000L;
    }

    /** Names a point: {area, "district, region, country", street, district}. Device geocoder (up to 5 results) first, then BigDataCloud. */
    public static String[] nameFor(Context c, double lat, double lon, boolean showStreet, boolean allowOsm) {
        String[] r = nameFor0(c, lat, lon, showStreet);
        if (showStreet && r[2].length() == 0 && !r[0].equals("My location")) {
            String st = osmStreet(c, lat, lon, allowOsm);
            if (st.length() > 0) { r[2] = st; dbg = dbg + " | street: OpenStreetMap"; }
        }
        return r;
    }

    /** Street from OpenStreetMap Nominatim (English names), used only when the device geocoder gave none. One lookup per 40 m: the last result is reused. */
    static String osmStreet(Context c, double lat, double lon, boolean allowNet) {
        android.content.SharedPreferences p = c.getApplicationContext().getSharedPreferences("wx", Context.MODE_PRIVATE);
        try {
            if (p.contains("osmLat")) {
                float[] dd = new float[1];
                Location.distanceBetween(lat, lon, Double.longBitsToDouble(p.getLong("osmLat", 0)), Double.longBitsToDouble(p.getLong("osmLon", 0)), dd);
                if (dd[0] < 40f && System.currentTimeMillis() - p.getLong("osmT", 0) < 24L * 3600000) return p.getString("osmStreet", "");
            }
            if (!allowNet) return "";
            JSONObject o = new JSONObject(Wx.get(String.format(Locale.US,
                "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&addressdetails=1&accept-language=en&lat=%.6f&lon=%.6f", lat, lon), 3500));
            JSONObject ad = o.optJSONObject("address");
            String st = ad == null ? "" : street(ad.optString("road", ""));
            p.edit().putLong("osmLat", Double.doubleToLongBits(lat)).putLong("osmLon", Double.doubleToLongBits(lon)).putLong("osmT", System.currentTimeMillis()).putString("osmStreet", st).apply();
            return st;
        } catch (Exception e) { return ""; }
    }

    static String[] nameFor0(Context c, double lat, double lon, boolean showStreet) {
        String geo = "none";
        try {
            if (Geocoder.isPresent()) {
                List<Address> l = new Geocoder(c, Locale.ENGLISH).getFromLocation(lat, lon, 5);
                if (l != null && !l.isEmpty()) {
                    Address a = l.get(0);
                    String n = first(a.getSubLocality(), a.getLocality(), a.getSubAdminArea(), a.getAdminArea());
                    // district = the parent of the area: locality, else sub-admin, from the first result that has one different from the area
                    String dist = null;
                    for (Address x : l) {
                        String d = first(x.getLocality(), x.getSubAdminArea(), null, null);
                        if (d != null && !d.equalsIgnoreCase(n)) { dist = d; break; }
                    }
                    String region = first(a.getAdminArea(), null, null, null);
                    String co = a.getCountryName() == null ? "" : a.getCountryName();
                    String sub = (dist != null ? dist + ", " : "") + (region != null && !region.equals(dist) && !region.equals(n) ? region + ", " : "") + co;
                    // street: the nearest result that has a usable Latin street name, within 80 m
                    String street = "";
                    if (showStreet) {
                        float best = 80f;
                        for (Address x : l) {
                            String st = street(x.getThoroughfare());
                            if (st.length() == 0 || !x.hasLatitude()) continue;
                            float[] dd = new float[1];
                            Location.distanceBetween(lat, lon, x.getLatitude(), x.getLongitude(), dd);
                            if (dd[0] < best) { best = dd[0]; street = st; }
                        }
                    }
                    if (n != null) { geo = "device"; dbg = dbgPart + " | geocoder: device" + (street.length() > 0 ? ", street" : ", no street"); return new String[]{n, sub, street, dist == null ? "" : dist}; }
                }
            }
        } catch (Exception ignore) {}
        try {
            JSONObject o = new JSONObject(Wx.get(String.format(Locale.US,
                "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=%.4f&longitude=%.4f&localityLanguage=en", lat, lon), 4000));
            String n = first(o.optString("locality", null), o.optString("city", null), o.optString("principalSubdivision", null), null);
            String city = first(o.optString("city", null), null, null, null);
            if (n != null) {
                geo = "BigDataCloud"; dbg = dbgPart + " | geocoder: BigDataCloud, no street";
                String dist = city != null && !city.equalsIgnoreCase(n) ? city : "";
                return new String[]{n, (dist.length() > 0 ? dist + ", " : "") + first(o.optString("principalSubdivision", null), "", null, null) + (o.optString("countryName", "").length() > 0 ? ", " + o.optString("countryName") : ""), "", dist};
            }
        } catch (Exception ignore) {}
        dbg = dbgPart + " | geocoder: failed";
        return new String[]{"My location", "", "", ""};
    }
    static String dbgPart = "";
    public static float lastAcc = -1f;

    /** Street name from the geocoder: Latin letters and digits only (English UI), short, no "Unnamed Road". Empty when unusable. */
    public static String street(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((Character.isLetter(c) && Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN) || Character.isDigit(c) || c == ' ' || c == '\'' || c == '.' || c == '-') b.append(c);
            else if (Character.isLetter(c)) return ""; // Arabic or other script: not shown
        }
        String x = b.toString().replaceAll("\\s+", " ").trim();
        if (x.length() < 3 || x.length() > 40 || x.toLowerCase(Locale.US).startsWith("unnamed")) return "";
        return x;
    }

    /** A short place name only: drops bracketed notes, keeps the part before a comma or dash, rejects long or odd strings. */
    public static String clean(String s) {
        if (s == null || s.indexOf('(') >= 0 || s.indexOf(')') >= 0 || s.indexOf('[') >= 0) return null;
        s = s.replaceAll("\\([^)]*\\)", " ").replaceAll("\\[[^\\]]*\\]", " ");
        s = s.replace("(", " ").replace(")", " ");
        String[] parts = s.replace(" - ", ",").split("[,\u060C;:\\n\u2013\u2014/|]");
        s = parts.length > 0 ? parts[0] : s;
        s = onlyLetters(s);
        s = s.replaceAll("\\s+", " ").trim();
        if (s.isEmpty() || s.equals("null") || s.length() > 32) return null;
        int digits = 0;
        for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) digits++;
        if (digits > 2) return null;
        return s;
    }

    /** Keeps Arabic letters and spaces. Latin letters are kept only when the text has no Arabic at all (and only plain a-z). Everything else, accents and marks included, is dropped. */
    /** Keeps Latin letters (accents allowed), digits, spaces, apostrophes, dots and hyphens. Everything else is dropped. */
    static String onlyLetters(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c) && Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN) b.append(c);
            else if ((c >= '0' && c <= '9') || c == ' ' || c == '\'' || c == '.' || c == '-') b.append(c);
        }
        return b.toString();
    }

    static String first(String a, String b, String c, String d) {
        for (String s : new String[]{a, b, c, d}) { String x = clean(s); if (x != null) return x; }
        return null;
    }

    /** Blocking: listens to GPS and network together and keeps the most accurate fix. Stops early at 100 m or better,
     *  never waits longer than waitMs, then falls back to the last known fix. */
    public static Location locate(Context c, int waitMs) {
        final LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        final Location[] best = new Location[1];
        LocationListener ll = new LocationListener() {
            public void onLocationChanged(Location l) {
                synchronized (best) { if (best[0] == null || (l.hasAccuracy() && (!best[0].hasAccuracy() || l.getAccuracy() <= best[0].getAccuracy()))) best[0] = l; }
            }
            public void onStatusChanged(String s, int i, android.os.Bundle b) {}
            public void onProviderEnabled(String s) {}
            public void onProviderDisabled(String s) {}
        };
        try {
            boolean any = false;
            for (String pr : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
                try { if (lm.isProviderEnabled(pr)) { lm.requestLocationUpdates(pr, 0, 0, ll, android.os.Looper.getMainLooper()); any = true; } } catch (Throwable ignore) {}
            }
            if (any) {
                long end = System.currentTimeMillis() + waitMs;
                while (System.currentTimeMillis() < end) {
                    Thread.sleep(150);
                    Location b; synchronized (best) { b = best[0]; }
                    if (b != null && b.hasAccuracy() && b.getAccuracy() <= 100f) break;
                }
            }
        } catch (Throwable ignore) {}
        try { lm.removeUpdates(ll); } catch (Throwable ignore) {}
        Location r; synchronized (best) { r = best[0]; }
        boolean fresh = r != null;
        if (r == null) r = lastKnown(c);
        lastAcc = r != null && r.hasAccuracy() ? r.getAccuracy() : -1f;
        if (r != null) dbgPart = "Location: " + (r.getProvider() == null ? "?" : r.getProvider()) + ", " + (r.hasAccuracy() ? "+-" + Math.round(r.getAccuracy()) + " m" : "accuracy unknown")
            + ", " + Math.max(0, (System.currentTimeMillis() - r.getTime()) / 1000) + " s old" + (fresh ? "" : " (last known)");
        else dbgPart = "Location: no fix";
        return r;
    }
}
