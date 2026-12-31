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

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.*;
import android.location.Location;
import android.os.*;
import android.view.*;
import android.widget.*;

/**
 * v3.02: the compass.
 *
 * Two modes, both live from the phone's own sensors:
 *
 *  - True north. The rotation vector (or the accelerometer and magnetometer when the phone has no
 *    rotation vector) gives the direction the top of the phone points. That is magnetic north, so
 *    the magnetic declination for this position and this date is added to it. The declination comes
 *    from Geomag, which is the IGRF-14 model worked out on the phone with no network.
 *
 *  - Qibla. The great-circle initial bearing from the current position to the Kaaba, drawn as an
 *    arrow that turns with the phone; it lights up and buzzes when the phone is within two degrees.
 *
 * The heading is smoothed in the sine/cosine domain, so it does not jump around 0/360. Nothing is
 * faked: with no sensor the screen says so, and with no location the declination and the Qibla are
 * reported as unavailable rather than guessed.
 */
public class CompassActivity extends Activity implements SensorEventListener {

    /** The Kaaba, Makkah: 21.422487 N, 39.826206 E. */
    static final double KAABA_LAT = 21.422487, KAABA_LON = 39.826206;
    /** Earth mean radius for the distance, km. */
    static final double EARTH_KM = 6371.0088;

    Store store;
    final Handler ui = new Handler(Looper.getMainLooper());
    SensorManager sm;
    Sensor rotVec, magField, accel;

    Views.CompassDial dial;
    TextView modeTrue, modeQibla, headDeg, headCard, headLine, magLine, qibDeg, qibLine, qibStatus, accLine, locLine, footer;
    ViewGroup rootView;
    LinearLayout content;

    float dp;
    int top, bot;
    int mode;                       // 0 true north, 1 Qibla

    final float[] rmat = new float[9];
    final float[] orient = new float[3];
    final float[] accelV = new float[3], magV = new float[3];
    boolean haveAccel, haveMag, haveRot, haveHeading;
    float smoothSin = Float.NaN, smoothCos = Float.NaN;
    float magneticHeading = Float.NaN;
    int magAccuracy = -1;           // SensorManager.SENSOR_STATUS_*
    long lastUiAt;
    boolean alignedNow;
    boolean noSensors;

    double lat = Double.NaN, lon = Double.NaN;
    double altKm = 0;
    boolean deviceFix;
    float locAcc = -1;
    long locAt;
    String placeName = "";
    double declination = Double.NaN;
    double qiblaBearing = Double.NaN, qiblaKm = Double.NaN;

    int dpi(float v) { return (int) (v * dp + 0.5f); }

    @Override protected void attachBaseContext(android.content.Context base) {
        android.content.res.Configuration c = new android.content.res.Configuration(base.getResources().getConfiguration());
        c.setLocale(java.util.Locale.ENGLISH);
        c.setLayoutDirection(java.util.Locale.ENGLISH);
        super.attachBaseContext(base.createConfigurationContext(c));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Fonts.init(this); Fmt.init(this); MoonArt.init(this); Photos.init(this);
        dp = getResources().getDisplayMetrics().density;
        store = new Store(this);
        mode = getSharedPreferences("wx", 0).getInt("compassMode", 0);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        build();
        startLocation();
    }

    // ---------------------------------------------------------------- screen

    TextView tv(String s, float sp, int color, int style) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        t.setTypeface(style == 1 ? Fonts.thin : style == 2 ? Fonts.medium : style == 3 ? Fonts.light : Fonts.regular);
        return t;
    }

    /** The card frame every other screen uses: rounded dark panel with a small upper-case title. */
    LinearLayout card(String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x40101828); g.setCornerRadius(dpi(22)); g.setStroke(Math.max(1, dpi(0.8f)), 0x26FFFFFF);
        c.setBackground(g);
        TextView t = tv(title, 13, 0xBBFFFFFF, 2);
        t.setGravity(Gravity.LEFT);
        t.setAllCaps(true); t.setLetterSpacing(0.08f);
        t.setPadding(dpi(16), dpi(14), dpi(16), dpi(4));
        c.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return c;
    }

    void build() {
        // v3.03: a vertical root - header first, then the scrolling content - so the header can never
        // sit on top of the content, and the status bar inset pushes both down instead of overlapping
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        rootView = root;
        root.setBackground(new android.graphics.drawable.Drawable() {
            public void draw(Canvas cv) {
                Rect r = getBounds();
                Wx.Weather w = store.cached(store.current());
                cv.save(); cv.translate(r.left, r.top);
                Art.moonPhase = Moon.illumination(System.currentTimeMillis())[1];
                if (w == null) Art.sky(cv, r.width(), r.height(), 0, 12 * 3600, 6 * 3600, 18 * 3600, 8f);
                else {
                    int i = 0; long now = Wx.nowL(w);
                    for (int d = 0; d < w.dDate.length; d++) if (now >= w.dDate[d]) i = d;
                    Art.sky(cv, r.width(), r.height(), w.code, now, w.dRise[i], w.dSet[i], 8f);
                }
                cv.restore();
            }
            public void setAlpha(int a) {}
            public void setColorFilter(ColorFilter f) {}
            public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
        });

        // header, fixed above the scroll
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = tv("\u2039 Back", 16, 0xFFFFFFFF, 0);
        back.setPadding(dpi(8), dpi(8), dpi(16), dpi(8));
        back.setOnClickListener(v -> finish());
        TextView title = tv("Compass", 22, 0xFFFFFFFF, 2);
        title.setGravity(Gravity.CENTER);
        head.addView(back, new LinearLayout.LayoutParams(-2, -2));
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(new View(this), new LinearLayout.LayoutParams(dpi(70), 1));
        root.addView(head, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);   // the rose is narrower than the page: keep it centred
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        // mode switch
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable segBg = new GradientDrawable();
        segBg.setColor(0x33000000); segBg.setCornerRadius(dpi(20)); segBg.setStroke(Math.max(1, dpi(0.8f)), 0x33FFFFFF);
        seg.setBackground(segBg);
        seg.setPadding(dpi(4), dpi(4), dpi(4), dpi(4));
        modeTrue = tv("True north", 14, 0xFFFFFFFF, 2);
        modeQibla = tv("Qibla", 14, 0xFFFFFFFF, 2);
        modeTrue.setGravity(Gravity.CENTER); modeQibla.setGravity(Gravity.CENTER);
        modeTrue.setPadding(0, dpi(9), 0, dpi(9)); modeQibla.setPadding(0, dpi(9), 0, dpi(9));
        seg.addView(modeTrue, new LinearLayout.LayoutParams(0, -2, 1));
        seg.addView(modeQibla, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams segl = new LinearLayout.LayoutParams(-1, -2);
        segl.setMargins(dpi(16), dpi(8), dpi(16), dpi(4));
        content.addView(seg, segl);
        modeTrue.setOnClickListener(v -> setMode(0));
        modeQibla.setOnClickListener(v -> setMode(1));

        // the rose
        // the rose measures itself: 70% of the width it is given, square, centred by the content gravity
        dial = new Views.CompassDial(this);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.setMargins(dpi(8), dpi(6), dpi(8), dpi(2));
        content.addView(dial, dl);

        // heading card
        LinearLayout hc = card("Heading");
        LinearLayout hrow = new LinearLayout(this);
        hrow.setOrientation(LinearLayout.HORIZONTAL);
        hrow.setGravity(Gravity.BOTTOM);
        hrow.setPadding(dpi(16), 0, dpi(16), dpi(2));
        headDeg = tv("--\u00B0", 40, 0xFFFFFFFF, 3);
        headDeg.setIncludeFontPadding(false);
        headDeg.setSingleLine(true);
        headCard = tv("", 16, 0xFFB8C2D6, 2);
        LinearLayout.LayoutParams hcl = new LinearLayout.LayoutParams(0, -2, 1f);
        hcl.leftMargin = dpi(10); hcl.bottomMargin = dpi(6);
        hrow.addView(headDeg, new LinearLayout.LayoutParams(-2, -2));
        hrow.addView(headCard, hcl);
        hc.addView(hrow);
        headLine = tv("", 13, 0xCCFFFFFF, 0);
        headLine.setPadding(dpi(16), dpi(2), dpi(16), dpi(2));
        hc.addView(headLine);
        magLine = tv("", 13, 0xCCFFFFFF, 0);
        magLine.setPadding(dpi(16), dpi(2), dpi(16), dpi(12));
        hc.addView(magLine);
        addCard(hc);

        // qibla card
        LinearLayout qc = card("Qibla");
        LinearLayout qrow = new LinearLayout(this);
        qrow.setOrientation(LinearLayout.HORIZONTAL);
        qrow.setGravity(Gravity.BOTTOM);
        qrow.setPadding(dpi(16), 0, dpi(16), dpi(2));
        qibDeg = tv("--\u00B0", 40, 0xFFFFFFFF, 3);
        qibDeg.setIncludeFontPadding(false);
        qibDeg.setSingleLine(true);
        qibLine = tv("", 13, 0xFFB8C2D6, 0);
        LinearLayout.LayoutParams qcl = new LinearLayout.LayoutParams(0, -2, 1f);
        qcl.leftMargin = dpi(10); qcl.bottomMargin = dpi(6);
        qrow.addView(qibDeg, new LinearLayout.LayoutParams(-2, -2));
        qrow.addView(qibLine, qcl);
        qc.addView(qrow);
        qibStatus = tv("", 14, 0xFFFFE08A, 2);
        qibStatus.setPadding(dpi(16), dpi(2), dpi(16), dpi(12));
        qc.addView(qibStatus);
        addCard(qc);

        // sensor + location card
        LinearLayout sc = card("Sensor and position");
        accLine = tv("", 13, 0xFFFFFFFF, 0);
        accLine.setPadding(dpi(16), dpi(2), dpi(16), dpi(2));
        sc.addView(accLine);
        locLine = tv("", 13, 0xCCFFFFFF, 0);
        locLine.setPadding(dpi(16), dpi(2), dpi(16), dpi(12));
        sc.addView(locLine);
        addCard(sc);

        footer = tv("", 11.5f, 0x99FFFFFF, 0);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dpi(20), dpi(16), dpi(20), dpi(10));
        content.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        root.setOnApplyWindowInsetsListener((v, ins) -> {
            // v3.03: the header clears the status bar and any display cutout; the footer clears the
            // navigation bar. Nothing is placed at a fixed offset from the top of the screen.
            top = ins.getSystemWindowInsetTop(); bot = ins.getSystemWindowInsetBottom();
            int cut = 0;
            if (Build.VERSION.SDK_INT >= 28 && ins.getDisplayCutout() != null) cut = ins.getDisplayCutout().getSafeInsetTop();
            head.setPadding(0, Math.max(top, cut), 0, 0);
            content.setPadding(0, dpi(4), 0, bot + dpi(12));
            return ins;
        });
        setContentView(root);
        applyModeColors();
        updateTexts(true);
        footer.setText("Magnetic declination: IGRF-14 (IAGA/NOAA), computed on the phone for this position and date.\n"
            + "Qibla: great-circle bearing to the Kaaba (21.4225\u00B0 N, 39.8262\u00B0 E).\n"
            + "Tahsin Bakr \u00B7 tahsinbakr@protonmail.com\nLocal Weather v" + ver());
    }

    void addCard(View c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dpi(14), dpi(10), dpi(14), 0);
        content.addView(c, lp);
    }

    String ver() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }

    void setMode(int m) {
        mode = m;
        getSharedPreferences("wx", 0).edit().putInt("compassMode", m).apply();
        dial.mode = m;
        dial.invalidate();
        applyModeColors();
        updateTexts(true);
    }

    void applyModeColors() {
        GradientDrawable a = new GradientDrawable();
        a.setColor(mode == 0 ? 0x40FFC83D : 0x00000000); a.setCornerRadius(dpi(16));
        if (mode == 0) a.setStroke(Math.max(1, dpi(1)), 0x66FFC83D);
        GradientDrawable b = new GradientDrawable();
        b.setColor(mode == 1 ? 0x40FFC83D : 0x00000000); b.setCornerRadius(dpi(16));
        if (mode == 1) b.setStroke(Math.max(1, dpi(1)), 0x66FFC83D);
        modeTrue.setBackground(a);
        modeQibla.setBackground(b);
        modeTrue.setTextColor(mode == 0 ? 0xFFFFE08A : 0xCCFFFFFF);
        modeQibla.setTextColor(mode == 1 ? 0xFFFFE08A : 0xCCFFFFFF);
    }

    // ---------------------------------------------------------------- position

    void startLocation() {
        Wx.Place g = store.gps();
        if (g != null) {
            long age = store.gpsAge();
            if (age < 30L * 60000L) setPos(g.lat, g.lon, store.gpsAcc(), age, true, 0);
        }
        if (!Store.hasLoc(this)) {
            if (Double.isNaN(lat)) usePlace();
            return;
        }
        new Thread(() -> {
            final Location l = Store.locate(CompassActivity.this, 6000);
            ui.post(() -> {
                if (l != null) {
                    setPos(l.getLatitude(), l.getLongitude(), l.hasAccuracy() ? l.getAccuracy() : -1,
                        Math.max(0, System.currentTimeMillis() - l.getTime()), true,
                        l.hasAltitude() ? l.getAltitude() / 1000.0 : 0);
                } else if (Double.isNaN(lat)) usePlace();
            });
        }).start();
    }

    /** No device fix at all: fall back to the place the app is showing, and say so plainly. */
    void usePlace() {
        Wx.Place p = store.current();
        if (p == null) return;
        placeName = p.appTitle();
        setPos(p.lat, p.lon, -1, -1, false, 0);
    }

    void setPos(double la, double lo, float acc, long ageMs, boolean device, double altitudeKm) {
        lat = la; lon = lo; locAcc = acc; locAt = System.currentTimeMillis() - Math.max(0, ageMs);
        deviceFix = device; altKm = altitudeKm;
        if (!device) {
            Wx.Place p = store.current();
            if (p != null) placeName = p.appTitle();
        }
        double year = decimalYear(System.currentTimeMillis());
        declination = Geomag.declination(lat, lon, altKm, year);
        qiblaBearing = initialBearing(lat, lon, KAABA_LAT, KAABA_LON);
        qiblaKm = distanceKm(lat, lon, KAABA_LAT, KAABA_LON);
        dial.declination = (float) declination;
        dial.qibla = (float) qiblaBearing;
        updateTexts(true);
    }

    static double decimalYear(long ms) {
        java.util.Calendar c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        c.setTimeInMillis(ms);
        int y = c.get(java.util.Calendar.YEAR);
        java.util.Calendar s = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        s.clear(); s.set(y, 0, 1);
        java.util.Calendar e = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        e.clear(); e.set(y + 1, 0, 1);
        return y + (ms - s.getTimeInMillis()) / (double) (e.getTimeInMillis() - s.getTimeInMillis());
    }

    /** Great-circle initial bearing, degrees clockwise from true north. */
    static double initialBearing(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2), dl = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dl) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }

    static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_KM * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    // ---------------------------------------------------------------- sensors

    @Override protected void onResume() {
        super.onResume();
        startSensors();
    }

    @Override protected void onPause() {
        super.onPause();
        try { if (sm != null) sm.unregisterListener(this); } catch (Throwable ignore) {}
    }

    void startSensors() {
        sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sm == null) { noSensors = true; updateTexts(true); return; }
        rotVec = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rotVec == null) rotVec = sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR);
        accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magField = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        if (rotVec != null) {
            haveRot = sm.registerListener(this, rotVec, SensorManager.SENSOR_DELAY_UI);
        } else if (accel != null && magField != null) {
            sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI);
            sm.registerListener(this, magField, SensorManager.SENSOR_DELAY_UI);
        }
        // the magnetic field sensor is also the one that reports how well the compass is calibrated
        if (magField != null && rotVec != null) sm.registerListener(this, magField, SensorManager.SENSOR_DELAY_UI);
        noSensors = rotVec == null && (accel == null || magField == null);
        updateTexts(true);
    }

    @Override public void onSensorChanged(SensorEvent e) {
        int t = e.sensor.getType();
        if (t == Sensor.TYPE_ROTATION_VECTOR || t == Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rmat, e.values);
            SensorManager.getOrientation(rmat, orient);
            onOrientation((float) Math.toDegrees(orient[0]), (float) Math.toDegrees(orient[1]), (float) Math.toDegrees(orient[2]));
        } else if (t == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(e.values, 0, accelV, 0, 3); haveAccel = true;
            if (rotVec == null && haveMag) fallbackOrientation();
        } else if (t == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(e.values, 0, magV, 0, 3); haveMag = true;
            if (rotVec == null && haveAccel) fallbackOrientation();
        }
    }

    /** No rotation vector on this phone: accelerometer + magnetometer, tilt compensated the same way. */
    void fallbackOrientation() {
        if (!SensorManager.getRotationMatrix(rmat, null, accelV, magV)) return;
        SensorManager.getOrientation(rmat, orient);
        onOrientation((float) Math.toDegrees(orient[0]), (float) Math.toDegrees(orient[1]), (float) Math.toDegrees(orient[2]));
    }

    @Override public void onAccuracyChanged(Sensor s, int accuracy) {
        if (s != null && s.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            magAccuracy = accuracy;
            updateTexts(true);
        }
    }

    /** One orientation sample: smooth the angle, add the declination, redraw. */
    void onOrientation(float azimuthDeg, float pitchDeg, float rollDeg) {
        double r = Math.toRadians(azimuthDeg);
        float s = (float) Math.sin(r), co = (float) Math.cos(r);
        if (Float.isNaN(smoothSin)) { smoothSin = s; smoothCos = co; }
        else { smoothSin = smoothSin * 0.82f + s * 0.18f; smoothCos = smoothCos * 0.82f + co * 0.18f; }
        float mag = (float) Math.toDegrees(Math.atan2(smoothSin, smoothCos));
        float decl = Double.isNaN(declination) ? 0f : (float) declination;
        float heading = ((mag + decl) % 360f + 360f) % 360f;
        haveHeading = true;
        magneticHeading = ((mag % 360f) + 360f) % 360f;
        dial.heading = heading;
        dial.tilt = (float) Math.sqrt(pitchDeg * pitchDeg + rollDeg * rollDeg);
        boolean aligned = false;
        if (mode == 1 && !Double.isNaN(qiblaBearing)) {
            float rel = (float) (((qiblaBearing - heading) + 540) % 360 - 180);
            aligned = Math.abs(rel) <= 2f;
        }
        if (aligned != alignedNow) {
            if (aligned) buzz();
            alignedNow = aligned;
        }
        dial.aligned = aligned;
        long now = SystemClock.uptimeMillis();
        if (now - lastUiAt > 80) { lastUiAt = now; dial.invalidate(); updateTexts(false); }
    }

    void buzz() {
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE));
            else v.vibrate(40);
        } catch (Throwable ignore) {}
    }

    // ---------------------------------------------------------------- text

    static String cardinal(float deg) {
        String[] n = {"N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"};
        return n[Math.round((((deg % 360f) + 360f) % 360f) / 22.5f) % 16];
    }

    void updateTexts(boolean all) {
        if (dial == null) return;
        // the rose already shows the true heading in its centre, so this card carries the magnetic
        // heading and the difference between the two - the three numbers he asked for
        if (haveHeading) {
            // each number carries its own sixteen-point letter, taken from the same value it is
            // printed next to, so a degree reading and its letter can never disagree
            headDeg.setText(Math.round(magneticHeading) + "\u00B0");
            headCard.setText(cardinal(magneticHeading) + " \u00B7 magnetic");
        } else {
            headDeg.setText("--\u00B0");
            headCard.setText("");
        }
        if (!Double.isNaN(declination) && haveHeading) {
            String side = declination >= 0 ? "east of" : "west of";
            headLine.setText("True north " + Math.round(dial.heading) + "\u00B0 " + cardinal(dial.heading)
                + "  \u00B7  magnetic north " + String.format(java.util.Locale.US, "%.1f", Math.abs(declination))
                + "\u00B0 " + side + " true north here");
            magLine.setText("Declination " + String.format(java.util.Locale.US, "%+.1f", declination)
                + "\u00B0 from the IGRF-14 model, worked out on the phone for this position and date. Tilt compensated.");
        } else if (Double.isNaN(declination)) {
            headLine.setText("True north is not available without a position: the declination is unknown here.");
            magLine.setText("Allow location so the magnetic declination can be worked out for this spot.");
        } else {
            headLine.setText("Waiting for the compass sensor.");
            magLine.setText("Declination " + String.format(java.util.Locale.US, "%+.1f", declination) + "\u00B0 (IGRF-14).");
        }
        if (!Double.isNaN(qiblaBearing)) {
            qibDeg.setText(Math.round(qiblaBearing) + "\u00B0");
            qibLine.setText("from true north \u00B7 Makkah " + Math.round(qiblaKm) + " km away");
            if (haveHeading) {
                float rel = (float) (((qiblaBearing - dial.heading) + 540) % 360 - 180);
                if (Math.abs(rel) <= 2f) qibStatus.setText("Facing the Qibla");
                else qibStatus.setText("Turn " + (rel > 0 ? "right " : "left ") + Math.round(Math.abs(rel)) + "\u00B0 to face it");
            } else qibStatus.setText("Waiting for the compass sensor");
        } else {
            qibDeg.setText("--\u00B0");
            qibLine.setText("");
            qibStatus.setText("The Qibla needs your position: allow location.");
        }
        // sensor line
        if (noSensors) {
            accLine.setText("This phone reports no compass sensor, so the heading cannot be read.");
            accLine.setTextColor(0xFFFFB0A0);
        } else if (magAccuracy == SensorManager.SENSOR_STATUS_UNRELIABLE || magAccuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW) {
            accLine.setText("Magnetic accuracy: " + (magAccuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ? "unreliable" : "low")
                + " \u00B7 move the phone in a figure 8 to calibrate");
            accLine.setTextColor(0xFFFFD27A);
        } else if (magAccuracy == SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) {
            accLine.setText("Magnetic accuracy: medium \u00B7 a figure 8 will improve it");
            accLine.setTextColor(0xFFFFE08A);
        } else if (magAccuracy == SensorManager.SENSOR_STATUS_ACCURACY_HIGH) {
            accLine.setText("Magnetic accuracy: high");
            accLine.setTextColor(0xFFFFFFFF);
        } else {
            accLine.setText("Magnetic accuracy: reading the sensor...");
            accLine.setTextColor(0xCCFFFFFF);
        }
        if (dial.tilt > 30f && haveHeading) accLine.append("  \u00B7  hold the phone flat (" + Math.round(dial.tilt) + "\u00B0 tilted)");
        // position line
        if (Double.isNaN(lat)) {
            locLine.setText("Position: not available \u00B7 allow location for the declination and the Qibla");
            locLine.setTextColor(0xFFFFD27A);
        } else if (deviceFix) {
            long age = Math.max(0, System.currentTimeMillis() - locAt);
            String when = age < 60000 ? "just now" : age < 3600000 ? (age / 60000) + " min old" : (age / 3600000) + " h old";
            String acc = locAcc > 0 ? " \u00B1" + Math.round(locAcc) + " m" : "";
            locLine.setText("Position: device location" + acc + " \u00B7 " + when
                + (age > 10 * 60000 ? " \u00B7 older fix, so the declination and Qibla are less precise" : ""));
            locLine.setTextColor(0xCCFFFFFF);
        } else {
            locLine.setText("Position: " + (placeName.length() > 0 ? placeName : "the selected place")
                + " \u00B7 not your device position, so the Qibla and declination are for that place");
            locLine.setTextColor(0xFFFFD27A);
        }
    }
}
