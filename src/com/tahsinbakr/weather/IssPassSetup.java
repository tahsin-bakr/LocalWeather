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
import android.app.AlarmManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * v3.11: the pass alarm's own screen.
 *
 * The switch, the next pass, and the four things the system can refuse - notifications, exact
 * alarms, battery, and full-screen alerts - each read live and each with one button that lands on
 * the exact system screen that fixes it. Nothing here changes a setting behind his back: it opens
 * the screen and tells him in plain words what to switch on and why.
 */
public class IssPassSetup extends Activity {

    static final int NOTIF = 0, EXACT = 1, BATT = 2, FULL = 3, ROWS = 4;

    Store store;
    float dp;
    LinearLayout content;
    TextView stateLine, nextLine, toggle;
    final TextView[] rowState = new TextView[ROWS];
    final TextView[] rowBtn = new TextView[ROWS];

    int dpi(float v) { return (int) (v * dp + 0.5f); }

    @Override protected void attachBaseContext(android.content.Context base) {
        android.content.res.Configuration c = new android.content.res.Configuration(base.getResources().getConfiguration());
        c.setLocale(Locale.ENGLISH);
        c.setLayoutDirection(Locale.ENGLISH);
        super.attachBaseContext(base.createConfigurationContext(c));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Fonts.init(this); Fmt.init(this);
        dp = getResources().getDisplayMetrics().density;
        store = new Store(this);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        build();
    }

    TextView tv(String s, float sp, int color, int style) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        t.setTypeface(style == 1 ? Fonts.thin : style == 2 ? Fonts.medium : style == 3 ? Fonts.light : Fonts.regular);
        return t;
    }

    LinearLayout card(String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x40101828); g.setCornerRadius(dpi(22)); g.setStroke(Math.max(1, dpi(0.8f)), 0x26FFFFFF);
        c.setBackground(g);
        TextView t = tv(title, 13, 0xBBFFFFFF, 2);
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

    void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xFF08101F, 0xFF0A1730, 0xFF04070F});
        root.setBackground(bg);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = tv("\u2039 Back", 16, 0xFFFFFFFF, 0);
        back.setPadding(dpi(8), dpi(8), dpi(16), dpi(8));
        back.setOnClickListener(v -> finish());
        TextView title = tv("Pass alarm", 22, 0xFFFFFFFF, 2);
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

        // ---- the switch
        LinearLayout sc = card("Space station pass");
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpi(16), dpi(2), dpi(16), dpi(14));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = tv("Alarm when it passes over", 16, 0xFFFFFFFF, 0);
        TextView t2 = tv("Plays the sound on the alarm channel, even on silent", 12.5f, 0xAAFFFFFF, 0);
        t2.setPadding(0, dpi(3), 0, 0);
        col.addView(t1, new LinearLayout.LayoutParams(-1, -2));
        col.addView(t2, new LinearLayout.LayoutParams(-1, -2));
        toggle = tv("ON", 13, 0xFF08131F, 2);
        toggle.setGravity(Gravity.CENTER);
        toggle.setAllCaps(true);
        toggle.setLetterSpacing(0.08f);
        toggle.setPadding(dpi(16), dpi(9), dpi(16), dpi(9));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(toggle, new LinearLayout.LayoutParams(-2, -2));
        row.setOnClickListener(v -> flip());
        sc.addView(row, new LinearLayout.LayoutParams(-1, -2));

        nextLine = tv("", 13.5f, 0xFFE7ECF5, 0);
        nextLine.setPadding(dpi(16), 0, dpi(16), dpi(4));
        sc.addView(nextLine, new LinearLayout.LayoutParams(-1, -2));
        stateLine = tv("", 12, 0x99FFFFFF, 0);
        stateLine.setPadding(dpi(16), 0, dpi(16), dpi(14));
        sc.addView(stateLine, new LinearLayout.LayoutParams(-1, -2));
        addCard(sc);

        // ---- the checks
        LinearLayout cc = card("Before it can work");
        String[] name = {"Notifications", "Exact alarms", "Battery", "Full-screen alerts"};
        String[] why = {
            "Without it the station screen cannot open over the lock screen",
            "So the alarm fires at the minute the pass starts",
            "So the system does not hold the alarm while the phone is idle",
            "Android 14 and later: lets the alarm open the station screen by itself"
        };
        for (int id = 0; id < ROWS; id++) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dpi(16), dpi(10), dpi(16), dpi(id == ROWS - 1 ? 14 : 10));
            LinearLayout l = new LinearLayout(this);
            l.setOrientation(LinearLayout.VERTICAL);
            TextView n = tv(name[id], 15, 0xFFFFFFFF, 0);
            TextView w = tv(why[id], 12, 0x99FFFFFF, 0);
            w.setPadding(0, dpi(2), 0, 0);
            l.addView(n, new LinearLayout.LayoutParams(-1, -2));
            l.addView(w, new LinearLayout.LayoutParams(-1, -2));
            rowState[id] = tv("", 12, 0xFFFFE08A, 2);
            rowState[id].setGravity(Gravity.RIGHT);
            rowBtn[id] = tv("Allow", 13, 0xFF08131F, 2);
            rowBtn[id].setGravity(Gravity.CENTER);
            rowBtn[id].setPadding(dpi(14), dpi(8), dpi(14), dpi(8));
            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(dpi(14));
            pill.setColor(0xFFFFE08A);
            rowBtn[id].setBackground(pill);
            final int rid = id;
            rowBtn[id].setOnClickListener(v -> fix(rid));
            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            right.setGravity(Gravity.RIGHT);
            right.addView(rowState[id], new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
            bl.topMargin = dpi(6);
            right.addView(rowBtn[id], bl);
            r.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(right, new LinearLayout.LayoutParams(-2, -2));
            cc.addView(r, new LinearLayout.LayoutParams(-1, -2));
        }
        addCard(cc);

        // ---- try it
        LinearLayout tc = card("Try it now");
        TextView tryT = tv("Play the pass alarm", 16, 0xFFFFFFFF, 0);
        tryT.setPadding(dpi(16), dpi(2), dpi(16), dpi(4));
        tc.addView(tryT, new LinearLayout.LayoutParams(-1, -2));
        TextView tryS = tv("The sound starts and the station screen opens, exactly as it will at the pass.", 12.5f, 0xAAFFFFFF, 0);
        tryS.setPadding(dpi(16), 0, dpi(16), dpi(12));
        tc.addView(tryS, new LinearLayout.LayoutParams(-1, -2));
        TextView tryBtn = tv("Play it", 15, 0xFF08131F, 2);
        tryBtn.setGravity(Gravity.CENTER);
        tryBtn.setPadding(dpi(16), dpi(12), dpi(16), dpi(12));
        GradientDrawable gb = new GradientDrawable();
        gb.setCornerRadius(dpi(16));
        gb.setColor(0xFFFFE08A);
        tryBtn.setBackground(gb);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.setMargins(dpi(16), 0, dpi(16), dpi(14));
        tryBtn.setOnClickListener(v -> {
            // The test path: the sound and the screen straight away, whatever the switch says,
            // so he can hear it and see it before trusting it with a 3 a.m. pass.
            try { startService(new Intent(this, IssPlayService.class)); } catch (Throwable ignore) {}
            try { startActivity(new Intent(this, IssActivity.class).putExtra("alarm", true)); } catch (Throwable ignore) {}
        });
        tc.addView(tryBtn, tl);
        addCard(tc);

        TextView foot = tv("Pass times are worked out on the phone from the station's element set "
            + "(wheretheiss.at, free and keyless). Offline the last set on the phone is used and the line above says so.\n"
            + "Tahsin Bakr \u00B7 tahsinbakr@protonmail.com", 11.5f, 0x88FFFFFF, 0);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(dpi(20), dpi(16), dpi(20), dpi(10));
        content.addView(foot, new LinearLayout.LayoutParams(-1, -2));

        root.setOnApplyWindowInsetsListener((v, ins) -> {
            int top = ins.getSystemWindowInsetTop(), bot = ins.getSystemWindowInsetBottom();
            int cut = 0;
            if (Build.VERSION.SDK_INT >= 28 && ins.getDisplayCutout() != null) cut = ins.getDisplayCutout().getSafeInsetTop();
            head.setPadding(0, Math.max(top, cut), 0, 0);
            content.setPadding(0, dpi(4), 0, bot + dpi(12));
            return ins;
        });
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        IssPass.refreshAsync(this, () -> { if (!isFinishing()) refresh(); });
    }

    void refresh() {
        boolean on = IssPass.on(this);
        toggle.setText(on ? "ON" : "OFF");
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dpi(14));
        g.setColor(on ? 0xFFFFE08A : 0x33FFFFFF);
        toggle.setBackground(g);
        toggle.setTextColor(on ? 0xFF08131F : 0xCCFFFFFF);
        nextLine.setText(IssPass.nextLine(this));
        String st;
        if (!on) st = "Off. Nothing plays when the station passes.";
        else if (!IssPass.canNotify(this)) st = "Notifications are blocked, so the screen will not open by itself.";
        else if (!IssPass.canExact(this)) st = "Exact alarms are blocked, so the alarm may be late.";
        else if (!IssPass.batteryOk(this)) st = "Battery optimisation is on: the alarm can be delayed while the phone sleeps.";
        else if (!IssPass.fullScreenAllowed(this)) st = "Full-screen alerts are off, so the station screen will not open by itself.";
        else st = "Set. The sound plays on the alarm channel and the station screen opens over the lock screen.";
        stateLine.setText(st);
        for (int id = 0; id < ROWS; id++) {
            boolean ok = check(id);
            rowState[id].setText(ok ? "\u2713 Set" : "\u25CB Not set");
            rowState[id].setTextColor(ok ? 0xFF9CE8B0 : 0xFFFFB74D);
            rowBtn[id].setVisibility(ok ? View.GONE : View.VISIBLE);
            if (id == FULL && Build.VERSION.SDK_INT < 34) { rowState[id].setText("Not needed here"); rowState[id].setTextColor(0xFF9CE8B0); rowBtn[id].setVisibility(View.GONE); }
        }
    }

    boolean check(int id) {
        switch (id) {
            case NOTIF: return IssPass.canNotify(this);
            case EXACT: return IssPass.canExact(this);
            case BATT: return IssPass.batteryOk(this);
            case FULL: return IssPass.fullScreenAllowed(this);
        }
        return true;
    }

    void flip() {
        boolean on = !IssPass.on(this);
        IssPass.setOn(this, on);
        if (on) {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 91); } catch (Throwable ignore) {}
            }
            IssPass.refreshAsync(this, () -> { if (!isFinishing()) refresh(); });
        } else {
            IssPass.cancel(this);
        }
        refresh();
    }

    void fix(int id) {
        try {
            switch (id) {
                case NOTIF:
                    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 91);
                    } else {
                        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                    }
                    break;
                case EXACT: {
                    Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()));
                    try { startActivity(i); } catch (Throwable t) {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
                    }
                    break;
                }
                case BATT: {
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()));
                    boolean ok = false;
                    try { if (i.resolveActivity(getPackageManager()) != null) { startActivity(i); ok = true; } } catch (Throwable ignore) {}
                    if (!ok) { try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Throwable ignore) {} }
                    break;
                }
                case FULL: {
                    // Android 14 and later: this access is granted by the user, never by the app.
                    Intent i = new Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", Uri.parse("package:" + getPackageName()));
                    boolean ok = false;
                    try { if (i.resolveActivity(getPackageManager()) != null) { startActivity(i); ok = true; } } catch (Throwable ignore) {}
                    if (!ok) { try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); } catch (Throwable ignore) {} }
                    break;
                }
            }
        } catch (Throwable ignore) {}
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] g) { refresh(); }
}
