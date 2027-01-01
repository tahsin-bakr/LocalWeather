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
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * v3.10 test build: the International Space Station, live.
 *
 * The station's sub-point on a world map with the ground track behind and ahead of it, its ground
 * speed, altitude, latitude and longitude, whether it is in sunlight or in the Earth's shadow, how
 * much of the ground it can see, and how far it is from the place the app is showing.
 *
 * The position is re-read every two seconds while this screen is in front. A failed request never
 * blanks the map and never freezes the screen: the last fix stays up and the state chip says it is
 * reconnecting. The ground track is re-read every five minutes.
 */
public class IssActivity extends Activity {

    Store store;
    final Handler ui = new Handler(Looper.getMainLooper());
    ExecutorService io;

    Iss.Fix fix;
    long trackAt;
    boolean inFlight, trackInFlight;
    int fails;

    IssMap map;
    TextView speed, unit, state, under, altV, latV, lonV, visV, footV, distV, distLbl, mapLine, belowLine, footer;
    /** v3.16: when the station is next over the place the app is set to. */
    TextView passLine;
    long passAt;
    /** The colour of the ground under the station, cross-faded between four palettes. */
    final int[] pal = {0xFF08101F, 0xFF0A1730, 0xFF04070F};
    final int[] want = {0xFF08101F, 0xFF0A1730, 0xFF04070F};
    int limb = 0x4A67B6F0, limbWant = 0x4A67B6F0;
    float stars = 1f, starsWant = 1f;
    LinearLayout root, content, head;
    float dp;
    int top, bot;

    int dpi(float v) { return (int) (v * dp + 0.5f); }

    @Override protected void attachBaseContext(android.content.Context base) {
        android.content.res.Configuration c = new android.content.res.Configuration(base.getResources().getConfiguration());
        c.setLocale(Locale.ENGLISH);
        c.setLayoutDirection(Locale.ENGLISH);
        super.attachBaseContext(base.createConfigurationContext(c));
    }

    /** v3.11: launched by the pass alarm instead of by a tap. Same screen, plus the wake-up behaviour. */
    boolean alarm;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Fonts.init(this); Fmt.init(this); MoonArt.init(this); Photos.init(this);
        dp = getResources().getDisplayMetrics().density;
        store = new Store(this);
        alarm = getIntent() != null && getIntent().getBooleanExtra("alarm", false);
        if (alarm) wakeUp();
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        build();
    }

    /**
     * The alarm behaviour: the screen comes on by itself and this screen sits over the lock screen,
     * the way an alarm clock does. Nothing is dismissed behind his back: the keyguard stays until he
     * unlocks, and the station data is on top of it either way.
     */
    void wakeUp() {
        try {
            if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        } catch (Throwable ignore) {}
    }

    /** Stop the sound and land in the app, which is what dismissing an alarm should do. */
    void dismiss() {
        try { startService(new Intent(this, IssPlayService.class).setAction(IssPass.STOP)); } catch (Throwable ignore) {}
        try { startActivity(new Intent(this, MainActivity.class)); } catch (Throwable ignore) {}
        finish();
    }

    // ------------------------------------------------------------------ screen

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

    void addCard(View c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dpi(14), dpi(10), dpi(14), 0);
        content.addView(c, lp);
    }

    /** One telemetry line: label on the left, value on the right. */
    TextView row(LinearLayout card, String label, String value, boolean last) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dpi(16), dpi(9), dpi(16), dpi(last ? 14 : 9));
        TextView l = tv(label, 13, 0x99FFFFFF, 0);
        TextView v = tv(value, 15, 0xFFFFFFFF, 2);
        v.setGravity(Gravity.RIGHT);
        r.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(v, new LinearLayout.LayoutParams(-2, -2));
        card.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }

    void build() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // This screen is about orbit, not weather, so it sits on space rather than on a sky photo:
        // a night gradient, stars, and the glow of the Earth's limb at the bottom. It also keeps the
        // cards readable in daylight, which a bright sky photograph does not.
        root.setBackground(new android.graphics.drawable.Drawable() {
            public void draw(Canvas cv) {
                android.graphics.Rect r = getBounds();
                cv.save(); cv.translate(r.left, r.top);
                space(cv, r.width(), r.height());
                cv.restore();
            }
            public void setAlpha(int a) {}
            public void setColorFilter(android.graphics.ColorFilter f) {}
            public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
        });

        head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = tv(alarm ? "Dismiss" : "\u2039 Back", 16, 0xFFFFFFFF, 0);
        back.setPadding(dpi(8), dpi(8), dpi(16), dpi(8));
        back.setOnClickListener(v -> { if (alarm) dismiss(); else finish(); });
        TextView title = tv(alarm ? "Pass overhead" : "Space Station", 22, 0xFFFFFFFF, 2);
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
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        if (alarm) addCard(passBanner());

        // ---- speed
        LinearLayout sc = card("International Space Station");
        LinearLayout srow = new LinearLayout(this);
        srow.setOrientation(LinearLayout.HORIZONTAL);
        srow.setGravity(Gravity.BOTTOM);
        srow.setPadding(dpi(16), 0, dpi(16), 0);
        speed = tv("--", 42, 0xFFFFFFFF, 3);
        speed.setIncludeFontPadding(false);
        speed.setSingleLine(true);
        speed.setAutoSizeTextTypeUniformWithConfiguration(24, 42, 2, android.util.TypedValue.COMPLEX_UNIT_SP);
        unit = tv("km/h", 15, 0xFFB8C2D6, 2);
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, -2);
        ul.leftMargin = dpi(8); ul.bottomMargin = dpi(7);
        state = tv("LIVE", 11, 0xFFFFE08A, 2);
        state.setAllCaps(true); state.setLetterSpacing(0.10f);
        state.setGravity(Gravity.CENTER);
        state.setPadding(dpi(10), dpi(5), dpi(10), dpi(5));
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(dpi(12));
        pill.setColor(0x2EFFC83D);
        pill.setStroke(Math.max(1, dpi(0.8f)), 0x66FFC83D);
        state.setBackground(pill);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.bottomMargin = dpi(9);
        srow.addView(speed, new LinearLayout.LayoutParams(-2, -2));
        srow.addView(unit, ul);
        srow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        srow.addView(state, sl);
        sc.addView(srow);
        under = tv("Ground speed", 12.5f, 0x99FFFFFF, 0);
        under.setPadding(dpi(16), dpi(2), dpi(16), dpi(6));
        sc.addView(under);
        // v3.16: the next pass over the place the app is set to, worked out on the phone from the
        // same element set the pass alarm uses, so it is there offline too.
        // v3.17: green, in the same family as the LIVE pill's accent and the app's own "set" green,
        // so it reads as a live fact about his place on the dark card. Same size and weight as before.
        passLine = tv("Working out the next pass\u2026", 13, 0xFF9CE8B0, 0);
        passLine.setPadding(dpi(16), 0, dpi(16), dpi(14));
        sc.addView(passLine);
        addCard(sc);

        // ---- map
        LinearLayout mc = card("Position over Earth");
        map = new IssMap(this);
        mc.addView(map, new LinearLayout.LayoutParams(-1, -2));
        mapLine = tv("Reading the station's orbit\u2026", 12.5f, 0x99FFFFFF, 0);
        mapLine.setPadding(dpi(16), dpi(8), dpi(16), dpi(0));
        mc.addView(mapLine);
        belowLine = tv("", 12.5f, 0xCCFFFFFF, 0);
        belowLine.setPadding(dpi(16), dpi(4), dpi(16), dpi(14));
        mc.addView(belowLine);
        addCard(mc);

        // ---- telemetry
        LinearLayout tc = card("Telemetry");
        altV = row(tc, "Altitude", "--", false);
        latV = row(tc, "Latitude", "--", false);
        lonV = row(tc, "Longitude", "--", false);
        visV = row(tc, "Sunlight", "--", false);
        footV = row(tc, "Area in view", "--", false);
        String city = "your place";
        try {
            Wx.Place p = store.current();
            if (p != null && p.name != null && p.name.trim().length() > 0) city = p.name.trim();
        } catch (Throwable ignore) {}
        distLbl = row(tc, "Distance from " + city, "--", true);
        distV = distLbl;
        addCard(tc);

        footer = tv("", 11.5f, 0x99FFFFFF, 0);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dpi(20), dpi(16), dpi(20), dpi(10));
        content.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        root.setOnApplyWindowInsetsListener((v, ins) -> {
            top = ins.getSystemWindowInsetTop(); bot = ins.getSystemWindowInsetBottom();
            int cut = 0;
            if (Build.VERSION.SDK_INT >= 28 && ins.getDisplayCutout() != null) cut = ins.getDisplayCutout().getSafeInsetTop();
            head.setPadding(0, Math.max(top, cut), 0, 0);
            content.setPadding(0, dpi(4), 0, bot + dpi(12));
            return ins;
        });
        setContentView(root);
        footer.setText("Position and track: wheretheiss.at, free and keyless \u00B7 Map: Natural Earth, public domain\n"
            + "Tahsin Bakr \u00B7 tahsinbakr@protonmail.com\n"
            + "2027 \u00B7 Local Weather v" + ver());
    }


    /** The wake-up card at the top of the alarm screen: where it is passing, how high, how long. */
    LinearLayout passBanner() {
        LinearLayout c = card("Pass alarm");
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dpi(16), dpi(2), dpi(16), dpi(6));

        String place = "your area";
        try {
            Wx.Place p = store.current();
            if (p != null && p.name != null && p.name.trim().length() > 0) place = p.name.trim();
        } catch (Throwable ignore) {}
        TextView head = tv("Over " + place, 24, 0xFFFFFFFF, 3);
        head.setIncludeFontPadding(false);
        body.addView(head, new LinearLayout.LayoutParams(-1, -2));

        TextView detail = tv(passDetail(), 14, 0xCCFFFFFF, 0);
        detail.setPadding(0, dpi(6), 0, dpi(10));
        body.addView(detail, new LinearLayout.LayoutParams(-1, -2));

        TextView stop = tv("Dismiss", 16, 0xFF08131F, 2);
        stop.setGravity(Gravity.CENTER);
        stop.setAllCaps(true);
        stop.setLetterSpacing(0.06f);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFFFE08A);
        g.setCornerRadius(dpi(16));
        stop.setBackground(g);
        stop.setPadding(dpi(16), dpi(13), dpi(16), dpi(13));
        stop.setOnClickListener(v -> dismiss());
        body.addView(stop, new LinearLayout.LayoutParams(-1, -2));

        String hintText = passMax() > 0
            ? "Highest " + Math.round(passMax()) + "\u00B0 above the horizon \u00B7 the sound stops when you dismiss"
            : "The sound stops when you dismiss";
        TextView hint = tv(hintText, 11.5f, 0x99FFFFFF, 0);
        hint.setPadding(0, dpi(9), 0, dpi(4));
        body.addView(hint, new LinearLayout.LayoutParams(-1, -2));

        c.addView(body, new LinearLayout.LayoutParams(-1, -2));
        return c;
    }

    double passMax() {
        try { return getSharedPreferences(IssPass.PREFS, 0).getFloat("max", 0); } catch (Throwable t) { return 0; }
    }

    /** "Highest 61 degrees at 21:13, leaving about 21:17." Straight from the scheduled pass. */
    String passDetail() {
        try {
            android.content.SharedPreferences p = getSharedPreferences(IssPass.PREFS, 0);
            long peak = p.getLong("peak", 0), set = p.getLong("set", 0);
            if (peak == 0) return "The station is passing over you now.";
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm", Locale.US);
            long left = set - System.currentTimeMillis();
            String when = left > 0 ? " \u00B7 about " + Math.max(1, Math.round(left / 60000f)) + " min to go" : "";
            return "Highest at " + f.format(new java.util.Date(peak)) + ", out of view about " + f.format(new java.util.Date(set)) + when;
        } catch (Throwable t) { return "The station is passing over you now."; }
    }

    /** Deep space behind the whole screen: a night gradient, stars, and the Earth's limb below. */
    void space(Canvas c, int w, int h) {
        if (w <= 0 || h <= 0) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, 0, h,
            new int[]{pal[0], pal[1], pal[2]}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        java.util.Random r = new java.util.Random(29);
        float ref = w / 1080f;
        for (int i = 0; i < 180; i++) {
            float x = r.nextFloat() * w, y = r.nextFloat() * h * 0.92f;
            float s = (0.6f + r.nextFloat() * 1.6f) * (ref + 0.5f);
            int a = (int) ((30 + r.nextInt(115)) * stars);
            p.setColor((a << 24) | 0x00FFFFFF);
            c.drawCircle(x, y, s, p);
        }
        for (int i = 0; i < 9; i++) {
            float x = r.nextFloat() * w, y = r.nextFloat() * h * 0.85f;
            float s = (1.6f + r.nextFloat() * 1.3f) * (ref + 0.5f);
            p.setColor((((int) (0xAA * stars)) << 24) | 0xFFFFFF);
            c.drawCircle(x, y, s, p);
            p.setShader(new android.graphics.RadialGradient(x, y, s * 5, (((int) (0x55 * stars)) << 24) | 0xFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, s * 5, p);
            p.setShader(null);
        }

        // the Earth's limb: a thin arc of daylight at the bottom edge
        float cx = w / 2f, cy = h + h * 0.62f, rr = h * 0.70f;
        p.setShader(new android.graphics.RadialGradient(cx, cy, rr,
            new int[]{0x00000000, 0x00000000, (limb & 0x00FFFFFF) | 0x26000000, limb, 0x00000000},
            new float[]{0f, 0.90f, 0.955f, 0.985f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    String ver() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }

    // ------------------------------------------------------------------ live updates

    /**
     * v3.15: the marker is driven by the orbit on the phone, not by the network.
     *
     * The feed is asked for a fix every 15 seconds and that fix is the correction, not the motion.
     * Between fixes the station's element set is carried forward on the phone and the sub-point is
     * recomputed for the current second twenty times a second, so the marker moves continuously
     * instead of stepping once per request. The ground track is regenerated from the same orbit
     * once a second, so it keeps up with the marker. With no element set on the phone the marker
     * dead-reckons along the last known course at the station's own ground speed, and a failing
     * network slows the correction down instead of retrying in a tight loop.
     */
    static final long FRAME_MS = 50;              // 20 frames a second
    static final int FETCH_MIN = 15000, FETCH_MAX = 120000;
    int fetchMs = FETCH_MIN;
    IssOrbit.Tle tle;
    Iss.Fix prevFix;
    double skewSec;                               // the feed's clock minus ours
    double corrLat, corrLon;                      // the model's own error at the last fix, degrees
    long lastReadout, lastTrack;

    final Runnable frame = new Runnable() {
        public void run() {
            if (io == null || io.isShutdown()) return;
            paintLive();
            ui.postDelayed(this, FRAME_MS);
        }
    };

    final Runnable poll = new Runnable() {
        public void run() {
            if (io == null || io.isShutdown()) return;
            fetch();
        }
    };

    @Override protected void onResume() {
        super.onResume();
        io = Executors.newSingleThreadExecutor();
        if (tle == null) tle = IssPass.cachedTle(this);
        ui.post(frame);
        ui.post(poll);
        ui.postDelayed(this::refreshPass, 400);
        if (tle == null) {
            io.execute(() -> {
                try { IssPass.refreshTle(IssActivity.this); } catch (Throwable ignore) {}
                final IssOrbit.Tle t = IssPass.cachedTle(IssActivity.this);
                ui.post(() -> { if (t != null) tle = t; });
            });
        }
    }

    @Override protected void onPause() {
        ui.removeCallbacks(frame);
        ui.removeCallbacks(poll);
        if (io != null) { io.shutdownNow(); io = null; }
        super.onPause();
    }

    /**
     * v3.16: the next pass over the place the app is set to. Same arithmetic as the pass alarm, on the
     * same element set, on a worker thread; the line says when, how high and how long, or says there
     * is none in the window instead of showing something stale.
     */
    void refreshPass() {
        final IssOrbit.Tle t = tle != null ? tle : IssPass.cachedTle(this);
        final Wx.Place p = place();
        if (t == null || p == null) {
            if (passLine != null) passLine.setText("Next pass: the station's orbit is not on the phone yet");
            return;
        }
        if (io == null || io.isShutdown()) return;
        final long now = System.currentTimeMillis();
        io.execute(() -> {
            final IssOrbit.Pass pass = IssOrbit.nextPass(t, p.lat, p.lon, now + 1000L, IssPass.DAYS, IssPass.MIN_EL);
            ui.post(() -> {
                if (passLine == null) return;
                String where = p.name == null || p.name.trim().length() == 0 ? "your place" : p.name.trim();
                if (pass == null) {
                    passLine.setText("No pass over " + where + " in the next " + IssPass.DAYS + " days");
                } else {
                    passLine.setText("Over " + where + ": " + IssPass.when(pass.riseMs) + " \u00B7 "
                        + Math.round(pass.maxEl) + "\u00B0 high \u00B7 "
                        + String.format(Locale.US, "%.1f", pass.durationMin()) + " min");
                }
                passAt = System.currentTimeMillis();
            });
        });
    }

    /** The place the app is showing, named the way the weather card names it. */
    Wx.Place place() {
        try { return store.current(); } catch (Throwable t) { return null; }
    }

    /** One frame: move the marker, and once a second refresh the figures and the ground track. */
    void paintLive() {
        Iss.Fix f = liveFix();
        if (f == null) return;
        if (map != null) map.setFix(f);
        long now = System.currentTimeMillis();
        if (now - lastReadout >= 1000) {
            lastReadout = now;
            readouts(f);
            if (tle != null && map != null) { lastTrack = now; map.setTrack(trackFromTle()); updateMapLine(); }
        }
    }

    /** Where the station is at this second: the orbit carried forward, corrected by the last fix. */
    Iss.Fix liveFix() {
        if (fix == null) return null;
        double t = System.currentTimeMillis() / 1000.0 + skewSec;
        Iss.Fix out = new Iss.Fix();
        out.velKmh = fix.velKmh;
        out.footprintKm = fix.footprintKm;
        out.solarLat = fix.solarLat;
        out.solarLon = fix.solarLon;
        out.visibility = fix.visibility;
        out.altKm = fix.altKm;
        out.ts = Math.round(t);
        if (tle != null) {
            double[] p = IssOrbit.subPoint(tle, t);
            out.lat = p[0] + corrLat;
            out.lon = Iss.norm(p[1] + corrLon);
            try { double a = IssOrbit.altitude(tle, t); if (a > 100 && a < 600) out.altKm = a; } catch (Throwable ignore) {}
        } else {
            // no element set: carry the last fix forward along the course it was flying
            double dt = t - fix.ts;
            double km = Math.max(0, fix.velKmh / 3600.0 * dt);
            double brg = course();
            out.lat = fix.lat + Math.toDegrees(km * Math.cos(brg) / 111.32);
            double cos = Math.cos(Math.toRadians(Math.max(-80, Math.min(80, out.lat))));
            out.lon = Iss.norm(fix.lon + Math.toDegrees(km * Math.sin(brg) / (111.32 * Math.max(0.02, cos))));
        }
        return out;
    }

    /** Course over the ground from the last two fixes, radians from north; due east when unknown. */
    double course() {
        if (prevFix == null) return Math.PI / 2;
        double p1 = Math.toRadians(prevFix.lat), p2 = Math.toRadians(fix.lat);
        double dl = Math.toRadians(Iss.norm(fix.lon - prevFix.lon));
        double y = Math.sin(dl) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        return Math.atan2(y, x);
    }

    /** The ground track around the marker, straight from the orbit: 36 min behind, 40 min ahead. */
    List<Iss.TrackPoint> trackFromTle() {
        List<Iss.TrackPoint> out = new ArrayList<Iss.TrackPoint>();
        long now = Math.round(System.currentTimeMillis() / 1000.0 + skewSec);
        for (int i = -36; i <= 40; i++) {
            long t = now + i * 60L;
            double[] p = IssOrbit.subPoint(tle, t);
            out.add(new Iss.TrackPoint(p[0] + corrLat, Iss.norm(p[1] + corrLon), t));
        }
        return out;
    }

    void fetch() {
        if (inFlight || io == null || io.isShutdown()) return;
        inFlight = true;
        io.execute(() -> {
            Iss.Fix f = null;
            try { f = Iss.now(); } catch (Throwable ignore) {}
            final Iss.Fix got = f;
            ui.post(() -> {
                inFlight = false;
                apply(got);
                // the next correction comes sooner when the feed is healthy, much later when it is not
                fetchMs = got == null ? Math.min(FETCH_MAX, Math.max(FETCH_MIN, fetchMs * 2)) : FETCH_MIN;
                if (io != null && !io.isShutdown()) ui.postDelayed(poll, fetchMs);
            });
        });
    }

    /** The track from the feed, used only when the phone has no element set to draw it from. */
    void fetchTrack() {
        if (trackInFlight || io == null || io.isShutdown()) return;
        trackInFlight = true;
        final long base = System.currentTimeMillis() / 1000L;
        io.execute(() -> {
            List<Iss.TrackPoint> t = null;
            try { t = Iss.track(base, 36, 40, 4); } catch (Throwable ignore) {}
            final List<Iss.TrackPoint> got = t;
            ui.post(() -> {
                trackInFlight = false;
                if (got != null && got.size() > 1 && map != null) {
                    trackAt = System.currentTimeMillis();
                    map.setTrack(got);
                    updateMapLine();
                }
            });
        });
    }

    void apply(Iss.Fix got) {
        if (got == null) {
            fails++;
            if (map != null) map.setRetrying();
            if (state != null) {
                state.setText(fix == null ? "CONNECTING" : "RECONNECTING");
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(dpi(12));
                g.setColor(0x2EFFB74D);
                g.setStroke(Math.max(1, dpi(0.8f)), 0x66FFB74D);
                state.setBackground(g);
                state.setTextColor(0xFFFFCC80);
            }
            if (fix == null && under != null) under.setText("No signal yet \u2014 the last known position stays on the map");
            return;
        }
        fails = 0;
        prevFix = fix;
        fix = got;
        skewSec = got.ts - System.currentTimeMillis() / 1000.0;
        if (tle != null) {
            try {
                double[] p = IssOrbit.subPoint(tle, got.ts);
                corrLat = got.lat - p[0];
                corrLon = Iss.norm(got.lon - p[1]);
            } catch (Throwable ignore) { corrLat = 0; corrLon = 0; }
        }
        if (state != null) {
            state.setText("LIVE");
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dpi(12));
            g.setColor(0x2EFFC83D);
            g.setStroke(Math.max(1, dpi(0.8f)), 0x66FFC83D);
            state.setBackground(g);
            state.setTextColor(0xFFFFE08A);
        }
        readouts(got);
        skyFor(got);
        updateMapLine();
        if (tle == null) fetchTrack();
        if (passAt == 0) refreshPass();
    }

    /** The figures beside the map. Called once a second, from the live position, not from the feed. */
    void readouts(Iss.Fix got) {
        speed.setText(num(got.velKmh));
        altV.setText(num(got.altKm) + " km");
        latV.setText(coord(got.lat, "N", "S"));
        lonV.setText(coord(got.lon, "E", "W"));
        visV.setText("eclipsed".equalsIgnoreCase(got.visibility) ? "In Earth\u2019s shadow" : "Daylight");
        footV.setText(num(got.footprintKm) + " km across");
        try {
            Wx.Place p = store.current();
            if (p != null) distV.setText(num(Iss.km(p.lat, p.lon, got.lat, got.lon)) + " km");
        } catch (Throwable ignore) {}
        if (under != null) under.setText("Ground speed \u00B7 updated " + clock(got.ts));
    }

    // ------------------------------------------------------------------ the colour of the ground below

    /** Sun elevation in degrees at a point, from the sub-solar point in the same API response. */
    static double sunElevation(double lat, double lon, double solarLat, double solarLon) {
        double p = Math.toRadians(lat), d = Math.toRadians(solarLat), h = Math.toRadians(lon - solarLon);
        double s = Math.sin(p) * Math.sin(d) + Math.cos(p) * Math.cos(d) * Math.cos(h);
        return Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, s))));
    }

    /** Hours of local solar time from noon, in degrees: negative means the sun is still rising there. */
    static double hourAngle(double lon, double solarLon) {
        double h = ((lon - solarLon) % 360 + 540) % 360 - 180;
        return h;
    }

    /**
     * Four states of the ground the station is over: day, night, and the low sun split into dawn and
     * dusk by whether the sun is rising or setting at that point, never by our clock. The palette
     * fades to the new one over about a second and a half instead of snapping.
     */
    void skyFor(Iss.Fix f) {
        double el = sunElevation(f.lat, f.lon, f.solarLat, f.solarLon);
        boolean rising = hourAngle(f.lon, f.solarLon) < 0;
        String word;
        if (el >= 8) { word = "day"; setSky(0xFF0E3252, 0xFF17496E, 0xFF092237, 0x55A8D4F5, 0f); }
        else if (el <= -6) { word = "night"; setSky(0xFF08101F, 0xFF0A1730, 0xFF04070F, 0x4A67B6F0, 1f); }
        else if (rising) { word = "dawn"; setSky(0xFF10142A, 0xFF332A47, 0xFF5F3B45, 0x55E8A0A8, 0.35f); }
        else { word = "dusk"; setSky(0xFF1E1329, 0xFF55302F, 0xFF8A4C2C, 0x66FFB27A, 0.15f); }
        if (belowLine != null) {
            String sun = Math.abs(el) < 0.7 ? "sun on the horizon"
                : "sun " + Math.round(Math.abs(el)) + "\u00B0 " + (el > 0 ? "up" : "below the horizon");
            belowLine.setText("Below the station: " + word + " \u00B7 " + sun);
        }
    }

    void setSky(int top, int mid, int bot, int limbColor, float starAlpha) {
        want[0] = top; want[1] = mid; want[2] = bot;
        limbWant = limbColor; starsWant = starAlpha;
        if (!fading) { fading = true; ui.post(fade); }
    }

    boolean fading;

    static int lerp(int a, int b, float t) {
        int aa = (int) (((a >>> 24) & 0xFF) + ((((b >>> 24) & 0xFF) - ((a >>> 24) & 0xFF)) * t));
        int rr = (int) (((a >> 16) & 0xFF) + ((((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t));
        int gg = (int) (((a >> 8) & 0xFF) + ((((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t));
        int bb = (int) ((a & 0xFF) + (((b & 0xFF) - (a & 0xFF)) * t));
        return (aa << 24) | (rr << 16) | (gg << 8) | bb;
    }

    static boolean near(int a, int b) {
        return Math.abs(((a >>> 24) & 0xFF) - ((b >>> 24) & 0xFF)) <= 2
            && Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) <= 2
            && Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) <= 2
            && Math.abs((a & 0xFF) - (b & 0xFF)) <= 2;
    }

    /** One step of the cross-fade, about 40 ms apart, so a change of state takes roughly 1.5 s. */
    final Runnable fade = new Runnable() {
        public void run() {
            boolean more = false;
            for (int i = 0; i < 3; i++) {
                pal[i] = lerp(pal[i], want[i], 0.13f);
                if (!near(pal[i], want[i])) more = true;
            }
            limb = lerp(limb, limbWant, 0.13f);
            if (!near(limb, limbWant)) more = true;
            stars += (starsWant - stars) * 0.13f;
            if (Math.abs(starsWant - stars) > 0.01f) more = true;
            if (root != null) root.invalidate();
            if (more) ui.postDelayed(this, 40); else fading = false;
        }
    };

    void updateMapLine() {
        if (mapLine == null) return;
        if (map == null || map.trackAge() < 0) { mapLine.setText("Drawing the ground track\u2026"); return; }
        mapLine.setText("Track: 36 min behind and 40 min ahead");
    }

    static String num(double v) { return String.format(Locale.US, "%,.0f", v); }

    static String coord(double v, String pos, String neg) {
        long total = Math.round(Math.abs(v) * 60.0);
        long deg = total / 60, min = total % 60;
        return String.format(Locale.US, "%d\u00B0%02d' %s", deg, min, v >= 0 ? pos : neg);
    }

    static String clock(long unixSec) {
        java.util.Date d = new java.util.Date(unixSec * 1000L);
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm:ss", Locale.US);
        return f.format(d);
    }
}
