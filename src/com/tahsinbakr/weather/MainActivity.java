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

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.*;
import android.location.Location;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.List;

public class MainActivity extends Activity {

    @Override protected void attachBaseContext(android.content.Context base) {
        android.content.res.Configuration c = new android.content.res.Configuration(base.getResources().getConfiguration());
        c.setLocale(java.util.Locale.ENGLISH);
        c.setLayoutDirection(java.util.Locale.ENGLISH);
        super.attachBaseContext(base.createConfigurationContext(c));
    }
    Store store;
    Views.SkyView sky;
    ScrollView scroll;
    LinearLayout content, hero;
    TextView city, sub, temp, cond, hilo, status, feels;
    /** v3.08: the C/F control, drawn as part of the temperature row. */
    TextView unitBtn;
    LinearLayout tempRow;
    Views.Dots dots;
    Views.HourlyStrip hourly;
    Views.PrayerCard prayer;
    Views.DailyList daily;
    Views.MoonCard moon;
    Views.SunCard sun;
    Views.NowGrid tiles; Views.AirCard air;
    TextView footer;
    String footerBase = "";
    TextView azanTog, azanTry, azanLast;
    /** v2.62: setup assistant sheet and the slim banner that replaces it after he closes it. */
    Setup setup;
    TextView banner;
    FrameLayout rootView;
    Guide guide;
    /** v3.03: the live rose on the compass card under the prayer times. */
    Views.MiniCompass mini;
    TextView cmpSub;
    /** v3.11: the pass alarm's line inside the space station card. */
    TextView issPassSub, issPassPill;
    /** v3.13: the one-time nudge on the station card, and its caption. */
    LinearLayout issCard;
    GradientDrawable issCardBg;
    TextView issHint;
    android.animation.ValueAnimator issPulse;
    boolean issPulseDone;
    SensorManager smMini;
    Sensor rotMini;
    float miniDecl = Float.NaN;
    float miniSin = Float.NaN, miniCos = Float.NaN;
    long miniAt;
    final float[] miniR = new float[9], miniO = new float[3];
    final android.hardware.SensorEventListener miniListener = new android.hardware.SensorEventListener() {
        public void onSensorChanged(android.hardware.SensorEvent e) {
            SensorManager.getRotationMatrixFromVector(miniR, e.values);
            SensorManager.getOrientation(miniR, miniO);
            float s = (float) Math.sin(miniO[0]), co = (float) Math.cos(miniO[0]);
            if (Float.isNaN(miniSin)) { miniSin = s; miniCos = co; }
            else { miniSin = miniSin * 0.85f + s * 0.15f; miniCos = miniCos * 0.85f + co * 0.15f; }
            float mag = (float) Math.toDegrees(Math.atan2(miniSin, miniCos));
            float h = ((mag + (Float.isNaN(miniDecl) ? 0f : miniDecl)) % 360f + 360f) % 360f;
            if (mini != null) {
                mini.heading = h;
                long now = SystemClock.uptimeMillis();
                if (now - miniAt > 150) { miniAt = now; mini.invalidate(); if (cmpSub != null) cmpSub.setText(Math.round(h) + "\u00B0 " + cardinal(h) + " \u00B7 true north"); }
            }
        }
        public void onAccuracyChanged(Sensor s, int a) {}
    };

    static String cardinal(float deg) {
        String[] n = {"N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"};
        return n[Math.round((((deg % 360f) + 360f) % 360f) / 22.5f) % 16];
    }

    /** v2.57: the place whose content is on screen, so only a real change of place starts the page at the top. */
    String shownKey;
    /** v2.57: scroll position held across an in-place change (toggle, test alert, guide dismiss, resume). */
    int holdY = -1;
    int topInset, botInset;
    Wx.Weather cur;
    Handler ui = new Handler(Looper.getMainLooper());
    boolean loading;
    GestureDetector gd;
    float dp;

    int dpi(float v) { return (int) (v * dp + 0.5f); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        Fonts.init(this); Fmt.init(this); MoonArt.init(this); Photos.init(this);
        store = new Store(this);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        build();
        gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onFling(MotionEvent a, MotionEvent e, float vx, float vy) {
                if (a == null || e == null) return false;
                float dx = e.getX() - a.getX(), dy = e.getY() - a.getY();
                if (Math.abs(dx) > dpi(90) && Math.abs(dx) > Math.abs(dy) * 2.2f) { step(dx < 0 ? 1 : -1); return true; }
                return false;
            }
        });
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
            && !getSharedPreferences("wx", 0).getBoolean("askedLoc", false)) {
            getSharedPreferences("wx", 0).edit().putBoolean("askedLoc", true).apply();
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 7);
        }
        // v3.09: one anonymous "opened" count a day, no switch and no visible line.
        // It runs on its own daemon thread after the screen is built, so a slow or dead
        // network cannot delay or disturb the first frame, and a failure is silent.
        OpenPing.maybePing(this);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) { gd.onTouchEvent(ev); return super.dispatchTouchEvent(ev); }

    void step(int d) {
        List<Wx.Place> l = store.all();
        int i = store.selected() + d;
        if (i < 0 || i >= l.size()) return;
        store.setSelected(i);
        showPlace(true);
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] g) { if (rc == 7) locateAndRefresh(); }

    TextView tv(String s, float sp, int color, int style) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color); t.setGravity(Gravity.CENTER);
        t.setTypeface(style == 1 ? Fonts.thin : style == 2 ? Fonts.medium : style == 3 ? Fonts.light : Fonts.regular);
        t.setShadowLayer(dpi(6), 0, dpi(1), 0x55000000);
        return t;
    }


    /** Prayer Times card toggle: Azan notifications on/off, right under the times. */
    void toggleAzan(TextView t) {
        holdScroll();                        // v2.57: the page must not move when the switch is flipped
        if (guide != null) guide.finish();   // end the tour if it is still up; the tap itself only dismisses
        boolean on = !store.azanOn();
        store.setAzanOn(on);
        t.setText(on ? "Azan alerts: ON" : "Azan alerts: OFF");
        if (on) {
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 77);
        }
        String mode = Azan.schedule(this);
        tickTimeViews();
        if (on && !mode.equals("exact")) {
            try { android.widget.Toast.makeText(this, Azan.status(this), android.widget.Toast.LENGTH_LONG).show(); } catch (Throwable ignore) {}
            if (Build.VERSION.SDK_INT >= 31 && !((android.app.AlarmManager) getSystemService(ALARM_SERVICE)).canScheduleExactAlarms()) {
                try { startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + getPackageName()))); } catch (Throwable ignore) {}
            }
        }
    }
    /** Which prayer comes next today (for the test button's label), -1 if the day is done. */
    int nextPrayerIdx() {
        try {
            java.util.List<Wx.Place> pl = store.all();
            Wx.Place p = pl.get(Math.max(0, Math.min(pl.size() - 1, store.selected())));
            java.time.LocalDate d = java.time.LocalDate.now();
            double[] t = Prayer.times(p.lat, p.lon, d.getYear(), d.getMonthValue(), d.getDayOfMonth(), Azan.utcOff(store, p) / 3600.0);
            long sod = java.time.LocalTime.now().toSecondOfDay();
            for (int i = 0; i < 5; i++) { int m = Prayer.minutes(t[Azan.IDX[i]]); if (m >= 0 && m * 60L > sod) return i; }
        } catch (Throwable ignore) {}
        return -1;
    }
    LinearLayout card(String title, View body, boolean pad) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x40101828); g.setCornerRadius(dpi(22)); g.setStroke(Math.max(1, dpi(0.8f)), 0x26FFFFFF);
        c.setBackground(g);
        TextView t = tv(title, 13, 0xBBFFFFFF, 2);
        t.setGravity(Gravity.LEFT);
        t.setShadowLayer(0, 0, 0, 0);
        t.setAllCaps(true); t.setLetterSpacing(0.08f);
        t.setPadding(dpi(16), dpi(14), dpi(16), dpi(4));
        c.addView(t, new LinearLayout.LayoutParams(-1, -2));
        if (pad) body.setPadding(0, 0, 0, dpi(6));
        c.addView(body, new LinearLayout.LayoutParams(-1, -2));
        return c;
    }

    void build() {
        FrameLayout root = new FrameLayout(this);
        rootView = root;
        root.setBackgroundColor(0xFF050A1C);
        sky = new Views.SkyView(this);
        root.addView(sky, new FrameLayout.LayoutParams(-1, -1));

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        int hp = dpi(14);
        // hero
        hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        city = tv("", 30, 0xFFFFFFFF, 3);
        sub = tv("", 13, 0xCCFFFFFF, 0);
        dots = new Views.Dots(this);
        temp = tv("", 100, 0xFFFFFFFF, 1);
        temp.setIncludeFontPadding(false);
        cond = tv("", 21, 0xFFFFFFFF, 2);
        hilo = tv("", 17, 0xEEFFFFFF, 0);
        feels = tv("", 14, 0xBBFFFFFF, 0);
        status = tv("", 12, 0xAAFFFFFF, 0);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.setMargins(dpi(28), 0, dpi(28), 0);
        city.setSingleLine(true); city.setMaxLines(1); city.setEllipsize(android.text.TextUtils.TruncateAt.END);
        city.setAutoSizeTextTypeUniformWithConfiguration(16, 30, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        sub.setSingleLine(true); sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        View.OnClickListener fullName = v -> {
            List<Wx.Place> pl = store.all();
            Wx.Place cur = pl.get(Math.max(0, Math.min(pl.size() - 1, store.selected())));
            new android.app.AlertDialog.Builder(this).setTitle("Place").setMessage(cur.fullName()).setPositiveButton("OK", null).show();
        };
        city.setOnClickListener(fullName); sub.setOnClickListener(fullName);   // v2.28: the full name, untruncated
        hero.addView(city, nl);
        hero.addView(sub, nl);
        hero.addView(dots, new LinearLayout.LayoutParams(dpi(120), dpi(18)));
        // v3.08: the unit button and the big figure are one row, so the control reads as part of the
        // temperature and never floats off on its own. The row is centred as a unit.
        temp.setSingleLine(true);
        temp.setGravity(Gravity.CENTER);
        temp.setAutoSizeTextTypeUniformWithConfiguration(48, 100, 2, android.util.TypedValue.COMPLEX_UNIT_SP);
        unitBtn = tv(Fmt.unitLabel(), 16, 0xFFFFFFFF, 2);
        unitBtn.setSingleLine(true);
        unitBtn.setGravity(Gravity.CENTER);
        unitBtn.setIncludeFontPadding(false);
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        pill.setCornerRadius(dpi(16));
        pill.setColor(0x38FFFFFF);
        pill.setStroke(dpi(1), 0x70FFFFFF);
        unitBtn.setBackground(pill);
        unitBtn.setOnClickListener(v -> {
            int u = store.unit() == 1 ? 0 : 1;
            store.setUnit(u);
            Fmt.setUnit(u);
            applyUnit();
        });
        tempRow = new LinearLayout(this);
        tempRow.setOrientation(LinearLayout.HORIZONTAL);
        tempRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.CENTER_HORIZONTAL);
        tempRow.addView(unitBtn, new LinearLayout.LayoutParams(dpi(48), dpi(32)));
        // v3.14: the C/F switch sits 4 mm further from the temperature. A translation, not a margin:
        // the box stays where it was in the row, so the figure beside it and the row's centring do not
        // move at all - only the chip does, on the same baseline and at the same size.
        unitBtn.setTranslationX(-Math.round(4f / 25.4f * getResources().getDisplayMetrics().densityDpi));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.leftMargin = dpi(14);
        tempRow.addView(temp, tlp);
        // the widest case (a minus and three Fahrenheit digits) has to stay on one line beside the
        // button at 360dp, so the figure is bounded by the space that is actually left for it
        temp.setMaxWidth(getResources().getDisplayMetrics().widthPixels - dpi(24) - dpi(48) - dpi(14) - dpi(10));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = dpi(10);
        hero.addView(tempRow, tl);
        hero.addView(cond, wl);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2);
        hl.topMargin = dpi(4);
        hero.addView(hilo, hl);
        hero.addView(feels, wl);
        hero.addView(status, wl);
        // v3.13: he asked for the card list to sit 5 mm higher. The hero block is what holds the cards
        // down, so it gives up exactly 5 mm of its own height and every card below moves up by that
        // much; nothing inside the hero moves, and no card is touched.
        int up10mm = Math.round(10f / 25.4f * getResources().getDisplayMetrics().densityDpi);
        content.addView(hero, new LinearLayout.LayoutParams(-1, getResources().getDisplayMetrics().heightPixels * 62 / 100 - up10mm));


        hourly = new Views.HourlyStrip(this);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(hourly);
        addCard(card("HOURLY FORECAST", hs, false));
        prayer = new Views.PrayerCard(this);
        prayer.adj = store.hijriAdj();
        LinearLayout pcard = card("PRAYER TIMES", prayer, false);
        // v2.94: the gear leaves the date area and sits on the card's own title line, level with
        // "PRAYER TIMES", so the two date lines can move up and the icons get their room.
        android.view.View pTitle = pcard.getChildAt(0);
        pcard.removeViewAt(0);
        // v2.94: the title's own padding is made symmetrical top to bottom (12/12 instead of
        // 14/4) so that a gear centred in this row is centred on the title text itself, at any
        // system font scale. The title is still the first thing in the card.
        pTitle.setPadding(dpi(16), dpi(12), dpi(8), dpi(12));
        LinearLayout pRow = new LinearLayout(this);
        pRow.setOrientation(LinearLayout.HORIZONTAL);
        pRow.setGravity(Gravity.CENTER_VERTICAL);
        pRow.addView(pTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        Views.GearBtn gearBtn = new Views.GearBtn(this);
        gearBtn.setOnClickListener(v -> {   // manual Hijri day adjustment: +2, +1, 0 (automatic), -1, -2 top to bottom
            final String[] items = {"+2 days", "+1 day", "0  (automatic)", "-1 day", "-2 days"};
            new android.app.AlertDialog.Builder(this).setTitle("Hijri date adjustment")
                .setSingleChoiceItems(items, 2 - store.hijriAdj(), (dlg, which) -> {
                    int n = 2 - which;
                    store.setHijriAdj(n); prayer.adj = n; prayer.invalidate();
                    WidgetProvider.refreshAll(this);
                    dlg.dismiss();
                }).setNegativeButton("Cancel", null).show();
        });
        pRow.addView(gearBtn, new LinearLayout.LayoutParams(dpi(36), dpi(36)));
        pcard.addView(pRow, 0, new LinearLayout.LayoutParams(-1, -2));
        azanTog = tv(store.azanOn() ? "Azan alerts: ON" : "Azan alerts: OFF", 13, 0xCCFFFFFF, 1);
        azanTog.setTag("azanTog");
        azanTry = tv("Try the alert", 13, 0xCCFFFFFF, 1);
        azanTry.setGravity(Gravity.RIGHT); azanTry.setTag("azanTry");
        // v2.59: the switch and the test button sit together as one centered group instead of being pushed
        // to the two edges. Both are wrap_content, so each tap target stays exactly on its visible text, and
        // the row keeps the same height (both are 13sp on one line) so the card does not grow.
        LinearLayout prow = new LinearLayout(this);
        prow.setOrientation(LinearLayout.HORIZONTAL);
        prow.setGravity(Gravity.CENTER);
        prow.setPadding(dpi(16), 0, dpi(16), dpi(12));
        LinearLayout.LayoutParams lpAzan = new LinearLayout.LayoutParams(-2, -2);
        lpAzan.rightMargin = dpi(48);   // v2.60: wider gap between the switch and the test button
        prow.addView(azanTog, lpAzan);
        prow.addView(azanTry, new LinearLayout.LayoutParams(-2, -2));
        pcard.addView(prow);
        // v2.58: quiet status line, always present so the card height never changes under him.
        azanLast = tv("", 12, 0x99FFFFFF, 1);
        azanLast.setSingleLine(true);
        azanLast.setEllipsize(android.text.TextUtils.TruncateAt.END);
        azanLast.setPadding(dpi(16), 0, dpi(16), dpi(8));
        azanLast.setOnClickListener(v -> showAzanLog());
        pcard.addView(azanLast);
        updateAzanLast();
        TextView lead = tv("Azan alert 3 minutes before the prayer time", 11, 0x88FFFFFF, 0);
        lead.setGravity(Gravity.CENTER);
        lead.setTypeface(android.graphics.Typeface.DEFAULT); // bundled fonts lack Arabic glyphs
        lead.setPadding(dpi(16), 0, dpi(16), dpi(10));
        pcard.addView(lead);
        // v2.62: slim one-line banner above the prayer card, only when a check is still missing after he
        // closed the sheet. GONE by default, so the page is unchanged when everything is set up.
        banner = tv("Alerts are not working - tap to set up", 12, 0xFFFFE08A, 0);
        banner.setTypeface(android.graphics.Typeface.DEFAULT);
        banner.setSingleLine(true);
        banner.setEllipsize(android.text.TextUtils.TruncateAt.END);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x33FFC83D);
        bg.setCornerRadius(dpi(14));
        bg.setStroke(Math.max(1, dpi(0.8f)), 0x66FFC83D);
        banner.setBackground(bg);
        banner.setPadding(dpi(14), dpi(9), dpi(14), dpi(9));
        banner.setVisibility(View.GONE);
        banner.setOnClickListener(v -> openSetup());
        addCard(banner);
        addCard(pcard);
        // v3.03: the compass card sits right under the prayer times - a live rose showing which way
        // the phone points, and the way into the compass screen.
        LinearLayout cmpRow = new LinearLayout(this);
        cmpRow.setOrientation(LinearLayout.HORIZONTAL);
        cmpRow.setGravity(Gravity.CENTER_VERTICAL);
        cmpRow.setPadding(dpi(16), dpi(2), dpi(14), dpi(14));
        mini = new Views.MiniCompass(this);
        cmpRow.addView(mini, new LinearLayout.LayoutParams(dpi(48), dpi(48)));
        LinearLayout cmpCol = new LinearLayout(this);
        cmpCol.setOrientation(LinearLayout.VERTICAL);
        TextView cmpT = tv("True north and Qibla", 16, 0xFFFFFFFF, 0);
        cmpT.setGravity(Gravity.LEFT);
        cmpSub = tv("Live from the phone's compass", 12.5f, 0xAAFFFFFF, 0);
        cmpSub.setGravity(Gravity.LEFT);
        cmpCol.addView(cmpT, new LinearLayout.LayoutParams(-2, -2));
        cmpCol.addView(cmpSub, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams cmpLp = new LinearLayout.LayoutParams(0, -2, 1f);
        cmpLp.leftMargin = dpi(14);
        cmpRow.addView(cmpCol, cmpLp);
        cmpRow.addView(tv("\u203A", 24, 0xCCFFFFFF, 3), new LinearLayout.LayoutParams(-2, -2));
        cmpRow.setOnClickListener(v -> startActivity(new Intent(this, CompassActivity.class)));
        addCard(card("COMPASS", cmpRow, false));
        azanTog.setOnClickListener(v -> toggleAzan((TextView) v));
        azanTry.setOnClickListener(v -> {
            holdScroll();
            if (guide != null) guide.finish();
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                try { requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 77); } catch (Throwable ignore) {}
                try { android.widget.Toast.makeText(this, "Open Local Weather from the app list", android.widget.Toast.LENGTH_LONG).show(); } catch (Throwable ignore) {}
            }
            try { android.widget.Toast.makeText(this, Azan.status(this), android.widget.Toast.LENGTH_LONG).show(); } catch (Throwable ignore) {}
            try { tickTimeViews(); Azan.notifyNow(this, nextPrayerIdx(), -1); }
            catch (Throwable t) { try { android.widget.Toast.makeText(this, "Alert failed: " + t, android.widget.Toast.LENGTH_LONG).show(); } catch (Throwable ignore) {} }
        });
        daily = new Views.DailyList(this);
        addCard(card("NEXT DAYS", daily, true));
        moon = new Views.MoonCard(this);
        addCard(card("MOON", moon, false));
        sun = new Views.SunCard(this);
        addCard(card("SUN", sun, false));
        // v3.10 test build: the station card, its own card under the sun card
        LinearLayout issRow = new LinearLayout(this);
        issRow.setOrientation(LinearLayout.HORIZONTAL);
        issRow.setGravity(Gravity.CENTER_VERTICAL);
        issRow.setPadding(dpi(16), dpi(2), dpi(14), dpi(14));
        issRow.addView(new Views.IssGlyph(this), new LinearLayout.LayoutParams(dpi(48), dpi(48)));
        LinearLayout issCol = new LinearLayout(this);
        issCol.setOrientation(LinearLayout.VERTICAL);
        TextView issT = tv("Space station", 16, 0xFFFFFFFF, 0);
        issT.setGravity(Gravity.LEFT);
        TextView issS = tv("Live position, speed and ground track", 12.5f, 0xAAFFFFFF, 0);
        issS.setGravity(Gravity.LEFT);
        issCol.addView(issT, new LinearLayout.LayoutParams(-2, -2));
        issCol.addView(issS, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams issLp = new LinearLayout.LayoutParams(0, -2, 1f);
        issLp.leftMargin = dpi(14);
        issRow.addView(issCol, issLp);
        issRow.addView(tv("\u203A", 24, 0xCCFFFFFF, 3), new LinearLayout.LayoutParams(-2, -2));
        issRow.setOnClickListener(v -> { dismissIssHint(); startActivity(new Intent(this, IssActivity.class)); });
        // v3.11: the pass alarm, on its own row inside the same card, so it is found where the
        // station is and not buried in a settings list.
        LinearLayout issBody = new LinearLayout(this);
        issBody.setOrientation(LinearLayout.VERTICAL);
        issBody.addView(issRow, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout passRow = new LinearLayout(this);
        passRow.setOrientation(LinearLayout.HORIZONTAL);
        passRow.setGravity(Gravity.CENTER_VERTICAL);
        passRow.setPadding(dpi(16), 0, dpi(14), dpi(14));
        LinearLayout passCol = new LinearLayout(this);
        passCol.setOrientation(LinearLayout.VERTICAL);
        TextView passT = tv("Pass alarm", 15, 0xFFFFFFFF, 0);
        passT.setGravity(Gravity.LEFT);
        issPassSub = tv("", 12.5f, 0xAAFFFFFF, 0);
        issPassSub.setGravity(Gravity.LEFT);
        issPassSub.setPadding(0, dpi(2), 0, 0);
        passCol.addView(passT, new LinearLayout.LayoutParams(-1, -2));
        passCol.addView(issPassSub, new LinearLayout.LayoutParams(-1, -2));
        issPassPill = tv("ON", 11, 0xFF08131F, 2);
        issPassPill.setGravity(Gravity.CENTER);
        issPassPill.setAllCaps(true);
        issPassPill.setLetterSpacing(0.08f);
        issPassPill.setPadding(dpi(13), dpi(6), dpi(13), dpi(6));
        passRow.addView(passCol, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(-2, -2);
        pillLp.leftMargin = dpi(10);
        passRow.addView(issPassPill, pillLp);
        passRow.setOnClickListener(v -> { dismissIssHint(); startActivity(new Intent(this, IssPassSetup.class)); });
        issBody.addView(passRow, new LinearLayout.LayoutParams(-1, -2));
        // v3.13: the one line of guidance under the card's rows, shown on the first launch only.
        issHint = tv("Tap here to open the station - the pass alarm is on this card", 11.5f, 0x88FFFFFF, 0);
        issHint.setGravity(Gravity.CENTER);
        issHint.setPadding(dpi(16), dpi(2), dpi(16), dpi(12));
        issHint.setVisibility(View.GONE);
        issBody.addView(issHint, new LinearLayout.LayoutParams(-1, -2));
        // The card is built here rather than by card() so its own background is in reach: the one-time
        // pulse brightens exactly that stroke and fill, in the same two colours, and puts them back.
        issCard = new LinearLayout(this);
        issCard.setOrientation(LinearLayout.VERTICAL);
        issCardBg = new GradientDrawable();
        issCardBg.setColor(0x40101828);
        issCardBg.setCornerRadius(dpi(22));
        issCardBg.setStroke(Math.max(1, dpi(0.8f)), 0x26FFFFFF);
        issCard.setBackground(issCardBg);
        TextView issTitle = tv("SPACE STATION", 13, 0xBBFFFFFF, 2);
        issTitle.setGravity(Gravity.LEFT);
        issTitle.setShadowLayer(0, 0, 0, 0);
        issTitle.setAllCaps(true);
        issTitle.setLetterSpacing(0.08f);
        issTitle.setPadding(dpi(16), dpi(14), dpi(16), dpi(4));
        issCard.addView(issTitle, new LinearLayout.LayoutParams(-1, -2));
        issCard.addView(issBody, new LinearLayout.LayoutParams(-1, -2));
        issCard.setOnClickListener(v -> { dismissIssHint(); startActivity(new Intent(this, IssActivity.class)); });
        addCard(issCard);
        // v3.13: the pass row is filled from what is already on the phone, so the ON pill and the next
        // pass are there on the very first frame instead of waiting for the background refresh.
        updateIssPass();
        tiles = new Views.NowGrid(this);
        addCard(card("Current weather", tiles, false));
        air = new Views.AirCard(this);
        addCard(card("Air quality", air, false));
        footer = tv("", 11, 0x99FFFFFF, 0);
        footer.setShadowLayer(0, 0, 0, 0);
        footer.setPadding(dpi(20), dpi(18), dpi(20), dpi(10));
        content.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        // top buttons (kept above the scroll)
        Views.IconBtn places = new Views.IconBtn(this, 0), refresh = new Views.IconBtn(this, 1);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(dpi(42), dpi(42), Gravity.TOP | Gravity.LEFT);
        FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(dpi(42), dpi(42), Gravity.TOP | Gravity.RIGHT);
        pl.setMargins(dpi(14), dpi(8), 0, 0); rl.setMargins(0, dpi(8), dpi(14), 0);
        root.addView(places, pl); root.addView(refresh, rl);
        places.setOnClickListener(v -> startActivity(new Intent(this, PlacesActivity.class)));
        refresh.setOnClickListener(v -> { v.animate().rotationBy(360).setDuration(600).start(); locateAndRefresh(); });
        final float[] y0 = {-1};
        final int thr = dpi(90);
        scroll.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: holdY = -1; y0[0] = scroll.getScrollY() == 0 ? e.getRawY() : -1; break;
                case MotionEvent.ACTION_MOVE:
                    if (y0[0] < 0 && scroll.getScrollY() == 0) y0[0] = e.getRawY();
                    if (y0[0] >= 0) {
                        float dy = e.getRawY() - y0[0];
                        if (dy > 0 && scroll.getScrollY() == 0) {
                            content.setTranslationY(Math.min(dy * 0.4f, dpi(70)));
                            if (dy > thr) status.setText("Release to update"); 
                        } else content.setTranslationY(0);
                    }
                    break;
                case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                    if (y0[0] >= 0) {
                        float dy = e.getRawY() - y0[0];
                        content.animate().translationY(0).setDuration(200).start();
                        if (e.getActionMasked() == MotionEvent.ACTION_UP && dy > thr && scroll.getScrollY() == 0) {
                            if (!loading) refresh(store.current()); 
                        } else if (dy > thr) status.setText("");
                    }
                    y0[0] = -1; break;
            }
            return false;
        });

        root.setOnApplyWindowInsetsListener((v, ins) -> {
            topInset = ins.getSystemWindowInsetTop(); botInset = ins.getSystemWindowInsetBottom();
            hero.setPadding(0, topInset + dpi(50), 0, dpi(20));
            footer.setPadding(dpi(20), dpi(18), dpi(20), botInset + dpi(18));
            pl.topMargin = topInset + dpi(8); rl.topMargin = topInset + dpi(8);
            places.setLayoutParams(pl); refresh.setLayoutParams(rl);
            return ins;
        });
        setContentView(root);
        maybeSetup();
        maybeGuide(root);
        askNotifWhenIdle();
        // v3.13: the nudge is spent only when the card is really on screen, so it can never burn
        // itself off while the card is below the fold.
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> maybePulseIss());
        scroll.postDelayed(this::maybePulseIss, 900);
    }

    /** v2.62: is this check still missing? Read live, so the sheet and the banner always tell the truth. */
    boolean setupMissing(int id) {
        try {
            switch (id) {
                case Setup.PLACE: return store.all().isEmpty();
                case Setup.NOTIF: return Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED;
                case Setup.EXACT: {
                    if (Build.VERSION.SDK_INT < 31) return false;
                    android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
                    return am != null && !am.canScheduleExactAlarms();
                }
                case Setup.BATT: {
                    if (Build.VERSION.SDK_INT < 23) return false;
                    android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
                    return pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName());
                }
                case Setup.AUTO: {
                    String m = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase(java.util.Locale.US);
                    if (!(m.contains("xiaomi") || m.contains("redmi") || m.contains("poco"))) return false;
                    return !getSharedPreferences("wx", 0).getBoolean("setupAuto", false);
                }
            }
        } catch (Throwable ignore) {}
        return false;
    }

    boolean anySetupMissing() {
        for (int id = 0; id < Setup.ROWS; id++) if (setupMissing(id)) return true;
        return false;
    }

    /** v2.62: one button per row, each landing on the exact system screen for that check. */
    void setupAct(int id) {
        try {
            switch (id) {
                case Setup.PLACE:
                    startActivity(new Intent(this, PlacesActivity.class));
                    break;
                case Setup.NOTIF:
                    if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 78);
                    break;
                case Setup.EXACT: {
                    Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + getPackageName()));
                    try { startActivity(i); }
                    catch (Throwable t) { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); }
                    break;
                }
                case Setup.BATT: {
                    // One-tap "allow background" dialog; some ROMs do not resolve it, so fall back to the list.
                    Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + getPackageName()));
                    boolean ok = false;
                    try { if (i.resolveActivity(getPackageManager()) != null) { startActivity(i); ok = true; } } catch (Throwable ignore) {}
                    if (!ok) { try { startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Throwable ignore) {} }
                    break;
                }
                case Setup.AUTO: {
                    // Undetectable on MIUI/HyperOS: opening the screen counts as handled, and the row says so.
                    getSharedPreferences("wx", 0).edit().putBoolean("setupAuto", true).apply();
                    boolean ok = false;
                    try {
                        Intent i = new Intent().setComponent(new android.content.ComponentName(
                                "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"));
                        if (i.resolveActivity(getPackageManager()) != null) { startActivity(i); ok = true; }
                    } catch (Throwable ignore) {}
                    if (!ok) { try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); } catch (Throwable ignore) {} }
                    try { android.widget.Toast.makeText(this, "Open Local Weather from the app list", android.widget.Toast.LENGTH_LONG).show(); } catch (Throwable ignore) {}
                    break;
                }
            }
        } catch (Throwable ignore) {}
    }

    /** v2.62: he closed the sheet. It never comes back as a modal for this versionCode; the banner does. */
    void setupDismiss() {
        try { getSharedPreferences("wx", 0).edit().putInt("setupVc", getPackageManager().getPackageInfo(getPackageName(), 0).versionCode).apply(); } catch (Throwable ignore) {}
        if (setup != null) setup.hide();
        updateBanner();
    }

    void openSetup() { if (setup != null && setup.show()) updateBanner(); }

    /** v2.62: the slim banner is only there while a check is really missing and the sheet is not up. */
    void updateBanner() {
        if (banner == null) return;
        boolean show = anySetupMissing() && (setup == null || setup.getVisibility() != View.VISIBLE);
        banner.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    /** v2.62: show the assistant on the first launch after an install or update, and whenever a check is
     *  still missing and he has not closed it yet for this versionCode. */
    void maybeSetup() {
        if (rootView == null) return;
        if (setup == null) {
            setup = new Setup(this);
            rootView.addView(setup, new FrameLayout.LayoutParams(-1, -1));
        }
        int vc = 0;
        try { vc = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (Throwable ignore) {}
        boolean dismissed = getSharedPreferences("wx", 0).getInt("setupVc", 0) == vc;
        updateBanner();
        if (dismissed || !anySetupMissing()) return;
        if (setup.show()) updateBanner();
    }

    @Override public void onBackPressed() {
        if (setup != null && setup.getVisibility() == View.VISIBLE) { setupDismiss(); return; }
        super.onBackPressed();
    }

    /** v2.47: show the two-step guidance once per installed versionCode. */
    void maybeGuide(final FrameLayout root) {
        if (setup != null && setup.getVisibility() == View.VISIBLE) return;   // v2.62: the sheet comes first
        final int vc;
        try { vc = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (Exception e) { return; }
        if (getSharedPreferences("wx", 0).getInt("guideVc", 0) == vc) return;
        if (azanTog == null || azanTry == null || scroll == null) return;
        guide = new Guide(this, scroll, azanTog, azanTry, new Runnable() { public void run() {
            getSharedPreferences("wx", 0).edit().putInt("guideVc", vc).apply();
            syncAzanLabel();
            guide = null;
            holdScrollPost();   // v2.57: the tour's own scroll is kept; dismissing it must not jump the page
        }});
        root.addView(guide, new FrameLayout.LayoutParams(-1, -1));
        guide.post(new Runnable() { public void run() { if (guide != null) guide.start(); } });
    }

    /** v2.54: ask for POST_NOTIFICATIONS on first launch, not only when the switch is flipped -
     *  a fresh install had it denied, so a scheduled alert could not show anything. */
    void maybeAskNotif() {
        if (setup != null && setup.getVisibility() == View.VISIBLE) return;   // v2.62: the sheet's own row asks
        if (Build.VERSION.SDK_INT < 33) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        SharedPreferences wx = getSharedPreferences("wx", 0);
        if (wx.getBoolean("notifAsked", false)) return;
        wx.edit().putBoolean("notifAsked", true).apply();
        try { requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 78); } catch (Throwable ignore) {}
    }

    /** Ask once the first-run guide is out of the way, so the dialog never covers the animation. */
    void askNotifWhenIdle() {
        ui.postDelayed(new Runnable() { public void run() {
            if (guide != null) { ui.postDelayed(this, 700); return; }
            maybeAskNotif();
        } }, 700);
    }

    void syncAzanLabel() { if (azanTog != null) azanTog.setText(store.azanOn() ? "Azan alerts: ON" : "Azan alerts: OFF"); }

    void addCard(View c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dpi(14), dpi(10), dpi(14), 0);
        content.addView(c, lp);
    }

    /** v3.03: the compass card's rose listens only while this screen is in front. */
    void startMiniCompass() {
        try {
            smMini = (SensorManager) getSystemService(SENSOR_SERVICE);
            if (smMini == null || mini == null) return;
            rotMini = smMini.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            if (rotMini == null) rotMini = smMini.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR);
            if (rotMini == null) return;
            try {
                Wx.Place p = store.current();
                if (p != null) miniDecl = (float) Geomag.declination(p.lat, p.lon, 0, CompassActivity.decimalYear(System.currentTimeMillis()));
            } catch (Throwable ignore) {}
            smMini.registerListener(miniListener, rotMini, SensorManager.SENSOR_DELAY_UI);
        } catch (Throwable ignore) {}
    }

    void stopMiniCompass() {
        try { if (smMini != null) smMini.unregisterListener(miniListener); } catch (Throwable ignore) {}
    }

    @Override protected void onResume() {
        super.onResume();
        Fmt.init(this);
        startMiniCompass();
        showPlace(false);
        if (store.followsGps() && Store.hasLoc(this) && store.gpsAge() > 2 * 60 * 1000) locateAndRefresh();
        WidgetProvider.schedule(this);
        Azan.schedule(this);
        IssPass.refreshAsync(this, this::updateIssPass);
        ui.removeCallbacks(auto);
        ui.postDelayed(auto, 4L * 3600 * 1000);
        tickTimeViews();
        if (setup != null) setup.refresh();   // v2.62: rows flip to a tick when he comes back from a system screen
        updateBanner();
        ui.removeCallbacks(minute);
        ui.postDelayed(minute, 60000L - (System.currentTimeMillis() % 60000L) + 20L);
    }

    /** Render the selected place from cache, refresh if stale. */
    void showPlace(boolean forceFetch) {
        List<Wx.Place> l = store.all();
        int i = Math.max(0, Math.min(l.size() - 1, store.selected()));
        Wx.Place p = l.get(i);
        city.setText(p.appTitle());
        String ss = p.sub == null ? "" : p.sub;
        if (ss.length() > 40) ss = ss.substring(0, 40);
        ss = ss.trim();
        String as = p.appSub();
        if (as != null) sub.setText(as); // v2.26: street only, no "Current location"
        else sub.setText(ss);
        dots.n = l.size(); dots.sel = i; dots.invalidate();
        Wx.Weather w = store.cached(p);
        // v2.57: this used to be an unconditional scrollTo(0, 0), so the page jumped to the very top every
        // time the activity resumed - which is exactly what happened after tapping the azan row, because the
        // notification-permission dialog (and the exact-alarm settings screen) pauses and resumes it.
        // Now only a real change of place starts at the top; everything else keeps the exact scroll position.
        String key = i + "|" + p.key();
        boolean moved = !key.equals(shownKey);
        shownKey = key;
        // Never fight the tour: while the guide is up it scrolls the azan row into view on purpose.
        if (moved) scroll.scrollTo(0, 0); else if (guide == null) holdScrollPost();
        if (w != null) render(p, w);
        else { cur = null; sky.w = null; temp.setText("--°"); cond.setText("Loading..."); hilo.setText(""); feels.setText("");
               }
        boolean stale = w == null || System.currentTimeMillis() - w.fetchedAt > 15 * 60 * 1000;
        if (forceFetch || stale) refresh(p);
        if (p.gps == false && store.gps() == null && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED && !locTried) locateAndRefresh();
    }

    boolean locTried;
    /** v3.09: the credits block, then the owner line. Nothing about the open counter. */
    void applyFooter() {
        footer.setText(footerBase + "\n\nTahsin Bakr \u00B7 tahsinbakr@protonmail.com\n"
            + "2027 \u00B7 Local Weather v" + ver());
    }

    String ver() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }

    /**
     * v3.13: the first launch after install. The station card pulses three times, in its own two
     * colours, and a single muted line says what tapping it does. It runs once, only when the card
     * is actually on screen, and it stops the moment he taps the card.
     */
    void maybePulseIss() {
        if (issCard == null || issPulse != null || issPulseDone) return;
        if (getSharedPreferences("wx", 0).getBoolean("issPulseSeen", false)) { if (issHint != null) issHint.setVisibility(View.GONE); return; }
        if (!issCardOnScreen()) return;
        issPulseDone = true;
        getSharedPreferences("wx", 0).edit().putBoolean("issPulseSeen", true).apply();
        if (issHint != null) issHint.setVisibility(View.VISIBLE);
        issPulse = android.animation.ValueAnimator.ofFloat(0f, 1f);
        issPulse.setDuration(420);
        issPulse.setRepeatCount(5);
        issPulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        issPulse.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        issPulse.addUpdateListener(a -> {
            float t = (Float) a.getAnimatedValue();
            int stroke = (int) (0x26 + (0xC6 - 0x26) * t);
            int fill = (int) (0x40 + (0x66 - 0x40) * t);
            if (issCardBg == null) return;
            issCardBg.setStroke(Math.max(1, dpi(0.8f)), (stroke << 24) | 0x00FFFFFF);
            issCardBg.setColor((fill << 24) | 0x00101828);
        });
        issPulse.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) { stopIssPulse(); }
        });
        issPulse.start();
    }

    /** Ends the pulse and puts the card back exactly as it was. The caption stays until he taps. */
    void stopIssPulse() {
        try { if (issPulse != null) { issPulse.cancel(); issPulse = null; } } catch (Throwable ignore) {}
        if (issCardBg != null) {
            issCardBg.setStroke(Math.max(1, dpi(0.8f)), 0x26FFFFFF);
            issCardBg.setColor(0x40101828);
        }
    }

    /** He tapped the card: the nudge is done for good. */
    void dismissIssHint() {
        stopIssPulse();
        if (issHint != null) issHint.setVisibility(View.GONE);
    }

    /** Is any useful part of the station card inside the window right now? */
    boolean issCardOnScreen() {
        try {
            if (issCard == null || scroll == null || issCard.getHeight() <= 0) return false;
            int[] loc = new int[2];
            issCard.getLocationInWindow(loc);
            int h = getResources().getDisplayMetrics().heightPixels;
            return loc[1] + issCard.getHeight() > dpi(90) && loc[1] < h - dpi(140);
        } catch (Throwable t) { return false; }
    }

    /** v3.11: the pass alarm line on the station card, always read from what is really scheduled. */
    void updateIssPass() {
        if (issPassSub == null) return;
        issPassSub.setText(IssPass.nextLine(this));
        boolean on = IssPass.on(this);
        if (issPassPill != null) {
            issPassPill.setText(on ? "ON" : "OFF");
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dpi(12));
            g.setColor(on ? 0xFFFFE08A : 0x33FFFFFF);
            issPassPill.setBackground(g);
            issPassPill.setTextColor(on ? 0xFF08131F : 0xCCFFFFFF);
        }
    }
    /** v2.55: one tick a minute while the screen is visible, so the next-prayer line, the gold highlight on
     *  the strip and every other clock-dependent view roll over on their own instead of freezing at the
     *  moment the screen was first drawn. */
    final Runnable minute = new Runnable() { public void run() {
        tickTimeViews();
        ui.postDelayed(this, 60000L - (System.currentTimeMillis() % 60000L) + 20L);
    } };

    void tickTimeViews() {
        updateAzanLast();
        if (prayer != null) prayer.invalidate();
        if (hourly != null) hourly.invalidate();
        if (daily != null) daily.invalidate();
        if (sun != null) sun.invalidate();
        if (moon != null) moon.invalidate();
        if (tiles != null) tiles.invalidate();
        if (air != null) air.invalidate();
    }

    final Runnable auto = new Runnable() { public void run() {
        if (!loading) refresh(store.current());
        ui.postDelayed(this, 4L * 3600 * 1000);
    } };
    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(auto); ui.removeCallbacks(minute); if (guide != null) { guide.cancel(); guide = null; } stopMiniCompass(); }

    void refresh(final Wx.Place p) {
        if (loading) return;
        loading = true;
        status.setText("Updating...");
        new Thread(() -> {
            String err = null; Wx.Weather w = null;
            try { w = store.fetch(p); } catch (Exception e) { err = "Could not update. Showing the last saved data."; }
            final Wx.Weather fw = w; final String fe = err;
            ui.post(() -> {
                loading = false;
                if (fw != null && store.current().key().equals(p.key())) render(p, fw);
                else if (fw == null) { if (cur == null) { cond.setText("No internet connection"); } status.setText(fe); }
                if (fw != null) WidgetProvider.refreshAll(this);
            });
        }).start();
    }

    void locateAndRefresh() {
        locTried = true;
        final boolean granted = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!granted) { Toast.makeText(this, "Allow location access to find your area", Toast.LENGTH_LONG).show(); Wx.Place p = store.current(); refresh(p); return; }
        status.setText("Finding your location...");
        new Thread(() -> {
            Wx.Place g = store.followGps(this, 6000);
            if (g != null) {
                ui.post(() -> { store.setSelected(0); loading = false; showPlace(true); });
            } else ui.post(() -> { status.setText("Could not get your location. Turn on GPS and try again."); refresh(store.current()); });
        }).start();
    }

    /** Local clock label for an epoch millisecond, in the same 12/24 h style as the rest of the card. */
    String clock(long ms) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(ms);
        return Fmt.hm((c.get(java.util.Calendar.HOUR_OF_DAY) * 60L + c.get(java.util.Calendar.MINUTE)) * 60L);
    }

    /** v2.58: the last alert that really fired, or a plain note that none has yet. Never a warning. */
    void updateAzanLast() {
        if (azanLast == null) return;
        org.json.JSONObject o = Azan.lastFired(this);
        if (o == null) { azanLast.setText("No alert has fired yet"); return; }
        int i = Math.max(0, Math.min(4, o.optInt("i", 0))), m = o.optInt("m", 0);
        long sch = o.optLong("s", 0), f = o.optLong("f", 0);
        long late = sch > 0 ? f - sch : 0;
        if (late > 2 * 60000L) azanLast.setText("Last alert: " + Azan.NAMES[i] + " " + clock(f) + " (" + Math.round(late / 60000.0) + " min late)");
        else azanLast.setText("Last alert: " + Azan.NAMES[i] + " " + Fmt.hm(m * 60L));
    }

    /** v2.58: the last 5 fired alerts, newest first. */
    void showAzanLog() {
        holdScroll();
        org.json.JSONArray a = Azan.log(this);
        StringBuilder b = new StringBuilder();
        if (a.length() == 0) b.append("No alert has fired yet.");
        for (int k = a.length() - 1; k >= 0; k--) {
            org.json.JSONObject o = a.optJSONObject(k);
            if (o == null) continue;
            int i = Math.max(0, Math.min(4, o.optInt("i", 0))), m = o.optInt("m", 0);
            long sch = o.optLong("s", 0), f = o.optLong("f", 0);
            long late = sch > 0 ? f - sch : 0;
            b.append(Azan.NAMES[i]).append("   scheduled ").append(m >= 0 ? Fmt.hm(m * 60L) : "--:--")
             .append("   fired ").append(clock(f));
            if (late > 2 * 60000L) b.append("   (").append(Math.round(late / 60000.0)).append(" min late)");
            if (k > 0) b.append("\n");
        }
        try {
            new android.app.AlertDialog.Builder(this).setTitle("Last alerts").setMessage(b.toString())
                .setPositiveButton("OK", null).show();
        } catch (Throwable ignore) {}
    }

    /** v2.57: remember where the page is, then put it back after the next layout pass. */
    void holdScroll() { holdY = scroll.getScrollY(); holdScrollPost(); }

    /** Restore the held (or current) scroll position once the pending layout has run, so nothing moves a pixel. */
    void holdScrollPost() {
        final int y = holdY >= 0 ? holdY : scroll.getScrollY();
        scroll.post(new Runnable() { public void run() {
            if (scroll.getScrollY() != y) scroll.scrollTo(0, y);
            holdY = -1;
        } });
    }

    /** v3.08: repaint every temperature on the screen after the unit changes, without a refetch. */
    void applyUnit() {
        unitBtn.setText(Fmt.unitLabel());
        if (cur == null) return;
        temp.setText(Fmt.temp(cur.temp));
        hilo.setText("H " + Fmt.temp(cur.dMax[0]) + "   \u00B7   L " + Fmt.temp(cur.dMin[0]));
        feels.setText("Feels like " + Fmt.temp(cur.feels));
        hourly.invalidate(); daily.invalidate(); tiles.invalidate();
    }

    void render(Wx.Place p, Wx.Weather w) {
        cur = w;
        sky.w = w;
        Art.moonPhase = Moon.illumination(System.currentTimeMillis())[1];
        temp.setText(Fmt.temp(w.temp));
        cond.setText(Wx.label(w.code));
        hilo.setText("H " + Fmt.temp(w.dMax[0]) + "   \u00B7   L " + Fmt.temp(w.dMin[0]));
        feels.setText("Feels like " + Fmt.temp(w.feels));
        long age = (System.currentTimeMillis() - w.fetchedAt) / 60000;
        status.setText("");
        status.setOnClickListener(null);
        if (Store.hasLoc(this) && !Store.hasBg(this) && !getSharedPreferences("wx", 0).getBoolean("askedBg", false)) {
            status.setText("Tap here: allow location \"all the time\" so the widget follows you");
            status.setOnClickListener(v -> {
                try {
                    getSharedPreferences("wx", 0).edit().putBoolean("askedBg", true).apply();
                    status.setText("");
                    requestPermissions(new String[]{"android.permission.ACCESS_BACKGROUND_LOCATION"}, 8);
                } catch (Throwable t) {
                    try { startActivity(new android.content.Intent("android.settings.APPLICATION_DETAILS_SETTINGS", android.net.Uri.parse("package:" + getPackageName()))); } catch (Throwable ignore) {}
                }
            });
        }
        if (status.getText().length() == 0 && p.gps && store.gpsAcc() > 150f) {
            status.setText("Location is approximate (about " + Math.round(store.gpsAcc()) + " m). Tap to allow Precise location for the street name");
            status.setOnClickListener(v -> { try { startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); } catch (Throwable ignore) {} });
        }
        if (status.getText().length() == 0 && age > 180) status.setText("Showing older data (" + (age / 60) + " h old). Tap refresh when you are online");
        hourly.set(w); prayer.set(w); daily.set(w); moon.set(w); sun.set(w); tiles.set(w); air.set(w);
        long loc = Wx.nowL(w);
        footerBase = "Weather data: Open-Meteo.com (ECMWF, DWD ICON, NOAA GFS, M\u00E9t\u00E9o-France models)\nAir quality: Open-Meteo.com / CAMS (Copernicus Atmosphere Monitoring Service), US AQI, model data\nUpdated " + Fmt.hm(loc) + " local time" + (age > 30 ? " \u00B7 data may be out of date" : "") + (store.gpsDbg().length() > 0 ? "\n" + store.gpsDbg() : "") + "\nStreet names (when shown): device geocoder or OpenStreetMap contributors (ODbL)\nMoon map: NASA Scientific Visualization Studio (LRO/LROC)\nSky photos from Wikimedia Commons (67). CC BY: 4300streetcar (4.0), AS Photography (4.0), Alexander Kurilov (4.0), Anil Öztas (4.0), BLM Alaska (2.0), Benjamin Inouye (4.0), Brucewaters (4.0), Christian Ferrer (4.0), Dreamy Pixel (4.0), ESO/B. Tafreshi (4.0), ESO/P. Horalek (4.0), Jakub Hałun (4.0), Kenny Muir (2.0), Navicore (3.0), Photoneill (4.0), Rollingskyphoto (4.0), Simrun Basuita (3.0), Thank you for visiting my page from Canada (2.0), Thomas Bresson (4.0), Thomas Heins (4.0), Tournasol7 (4.0), Trougnouf (4.0), Vasily Iakovlev (4.0), Vyacheslav Argenberg (4.0), W.carter (4.0), Ximonic (3.0), oliwok (4.0), Hamid Kashfi (3.0), Pseudopanax (4.0), Rachel Kramer (2.0), darosenbauer (2.0). CC0: Bernard Gagnon, Cole Mader, Darakshanehaluddin, DimiTalen, Emma Liang, Jean Beaufort, Red Morley Hewitt, W.carter, jhvanwa. Public domain: George Chernilevsky, Joshua Tree National Park, NPS Santa Monica Mountains, NPS/Jim Peaco, NPS/Patrick Myers, Ryan Hagerty, USFWSAlaska" + (Fonts.ok ? "" : "\nFont check: a bundled font failed to load, using the system font");
        applyFooter();
        footer.setGravity(Gravity.CENTER);
    }
}
