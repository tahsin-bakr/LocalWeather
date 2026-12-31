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

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.HashSet;

/**
 * v2.62 setup assistant. A sheet in the app's own visual language (not a system dialog) that lists only
 * the checks that are still missing, one row each: what it is, why it matters for the azan, and one button
 * that lands on the exact system screen. Every row is re-read live when the app comes back, so a row flips
 * to a tick by itself; the sheet closes as soon as nothing is missing. Nothing here changes a setting - it
 * only opens the right screen, and the state is always the real one.
 *
 * Arabic text uses the system font on purpose: the bundled Poppins cut has no Arabic glyphs, the same
 * reason the existing Arabic line in the prayer card sets Typeface.DEFAULT.
 */
public class Setup extends FrameLayout {
    /** Row ids, answered by MainActivity.setupMissing(id) / setupAct(id). */
    static final int PLACE = 0, NOTIF = 1, EXACT = 2, BATT = 3, AUTO = 4;
    static final int ROWS = 5;

    static final String T_TITLE = "Turn on the azan alert";
    static final String T_SUB = "Every step is one tap";
    static final String T_CLOSE = "Close";
    static final String T_TICK = "\u2713";
    static final String T_DOT = "\u25CB";
    static final String[] T_NAME = {
        "Location",
        "Notifications",
        "Exact alarms",
        "Battery",
        "Autostart"
    };
    static final String[] T_WHY = {
        "The prayer times need a place to be worked out from",
        "Without it the alert never appears on screen",
        "So the azan fires at the exact minute",
        "So the system does not stop the alert while it is in your pocket",
        "Open Local Weather from the list so the alert comes back after a restart"
    };
    static final String[] T_ACT = {
        "Choose the place",
        "Allow",
        "Allow",
        "Allow",
        "Open settings"
    };

    final MainActivity a;
    final LinearLayout card, rows;
    final HashSet<Integer> prev = new HashSet<>();
    final HashSet<Integer> justDone = new HashSet<>();
    final Runnable autoHide = new Runnable() { public void run() { hide(); } };

    public Setup(MainActivity a) {
        super(a);
        this.a = a;
        setBackgroundColor(0xC0000000);   // scrim, so the page behind stays visible but dimmed
        setClickable(true);               // a tap outside the card must not reach the page
        setSoundEffectsEnabled(false);
        setVisibility(GONE);
        card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF101828);
        g.setCornerRadius(a.dpi(22));
        g.setStroke(Math.max(1, a.dpi(0.8f)), 0x33FFFFFF);
        card.setBackground(g);
        card.setPadding(a.dpi(20), a.dpi(18), a.dpi(20), a.dpi(12));
        // The card scrolls if it ever gets taller than the screen (large system font, five rows on a small
        // phone), so the close button can never be pushed off the bottom.
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(card, new ScrollView.LayoutParams(-1, -2));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2);
        lp.gravity = Gravity.CENTER;
        lp.leftMargin = a.dpi(18); lp.rightMargin = a.dpi(18);
        addView(sv, lp);

        TextView title = new TextView(a);
        title.setText(T_TITLE); title.setTextSize(17); title.setTextColor(0xFFFFFFFF);
        title.setTypeface(Typeface.DEFAULT); title.setGravity(Gravity.CENTER);
        card.addView(title);

        TextView sub = new TextView(a);
        sub.setText(T_SUB); sub.setTextSize(12); sub.setTextColor(0x99FFFFFF);
        sub.setTypeface(Typeface.DEFAULT); sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, a.dpi(6), 0, 0);
        card.addView(sub);

        rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = a.dpi(8);
        card.addView(rows, rl);

        TextView close = new TextView(a);
        close.setText(T_CLOSE); close.setTextSize(13); close.setTextColor(0xCCFFFFFF);
        close.setTypeface(Fonts.thin); close.setGravity(Gravity.CENTER);
        close.setPadding(0, a.dpi(12), 0, a.dpi(2));
        close.setOnClickListener(new OnClickListener() { public void onClick(View v) { a.setupDismiss(); } });
        card.addView(close);
    }

    /** Re-read every check and rebuild the list. Called on show, on every resume and after a button tap. */
    void refresh() {
        HashSet<Integer> now = new HashSet<>();
        for (int id = 0; id < ROWS; id++) if (a.setupMissing(id)) now.add(id);
        for (Integer id : prev) if (!now.contains(id)) justDone.add(id);
        prev.clear(); prev.addAll(now);
        build(now);
    }

    void build(HashSet<Integer> missing) {
        rows.removeAllViews();
        boolean any = false;
        for (int id = 0; id < ROWS; id++) {
            boolean miss = missing.contains(id);
            boolean just = !miss && justDone.contains(id);
            if (!miss && !just) continue;
            if (any) rows.addView(divider());
            rows.addView(row(id, just));
            any = true;
        }
        if (!any) { hide(); return; }
        removeCallbacks(autoHide);
        if (missing.isEmpty()) postDelayed(autoHide, 1200);   // nothing left: show the ticks, then close
    }

    View divider() {
        View v = new View(a);
        v.setBackgroundColor(0x1AFFFFFF);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, a.dpi(0.8f))));
        return v;
    }

    View row(final int id, boolean done) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, a.dpi(11), 0, a.dpi(11));

        TextView mark = new TextView(a);
        mark.setText(done ? T_TICK : T_DOT);
        mark.setTextSize(16);
        mark.setTextColor(done ? 0xFF7BE08A : 0x66FFFFFF);
        mark.setTypeface(Typeface.DEFAULT);
        mark.setWidth(a.dpi(26));
        r.addView(mark);

        LinearLayout txt = new LinearLayout(a);
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(a);
        name.setText(T_NAME[id]); name.setTextSize(14); name.setTextColor(0xFFFFFFFF);
        name.setTypeface(Typeface.DEFAULT);
        TextView why = new TextView(a);
        why.setText(T_WHY[id]); why.setTextSize(11.5f); why.setTextColor(0x99FFFFFF);
        why.setTypeface(Typeface.DEFAULT);
        why.setPadding(0, a.dpi(3), 0, 0);
        txt.addView(name); txt.addView(why);
        r.addView(txt, new LinearLayout.LayoutParams(0, -2, 1f));

        if (!done) {
            TextView act = new TextView(a);
            act.setText(T_ACT[id]); act.setTextSize(13); act.setTextColor(0xFFFFC83D);
            act.setTypeface(Fonts.thin);
            act.setPadding(a.dpi(12), a.dpi(6), a.dpi(2), a.dpi(6));
            act.setOnClickListener(new OnClickListener() { public void onClick(View v) { a.setupAct(id); } });
            r.addView(act);
        }
        return r;
    }

    /** Show the sheet if there is anything to ask. Returns false when nothing is missing. */
    boolean show() {
        refresh();
        if (rows.getChildCount() == 0) return false;
        setVisibility(VISIBLE);
        a.updateBanner();
        return true;
    }

    void hide() {
        removeCallbacks(autoHide);
        setVisibility(GONE);
        justDone.clear();
        a.updateBanner();
    }
}
