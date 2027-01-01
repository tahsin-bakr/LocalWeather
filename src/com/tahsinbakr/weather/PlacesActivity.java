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
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class PlacesActivity extends Activity {

    @Override protected void attachBaseContext(android.content.Context base) {
        android.content.res.Configuration c = new android.content.res.Configuration(base.getResources().getConfiguration());
        c.setLocale(java.util.Locale.ENGLISH);
        c.setLayoutDirection(java.util.Locale.ENGLISH);
        super.attachBaseContext(base.createConfigurationContext(c));
    }
    Store store;
    LinearLayout list;
    EditText search;
    TextView count, msg;
    Handler ui = new Handler(Looper.getMainLooper());
    Runnable pending;
    List<Wx.Found> results = new ArrayList<>();
    String searchErr = "", lastQ = "";
    float dp;
    int top, bot;

    int dpi(float v) { return (int) (v * dp + 0.5f); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Fonts.init(this); MoonArt.init(this); Photos.init(this);
        dp = getResources().getDisplayMetrics().density;
        store = new Store(this);
        Fmt.init(this);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF0B1230, 0xFF1D2D5A});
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

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText("\u2039 Back"); back.setTextColor(0xFFFFFFFF); back.setTextSize(16); back.setTypeface(Fonts.regular);
        back.setPadding(dpi(8), dpi(8), dpi(16), dpi(8));
        back.setOnClickListener(v -> finish());
        count = new TextView(this);
        count.setTextColor(0xCCFFFFFF); count.setTextSize(14); count.setGravity(Gravity.RIGHT); count.setTypeface(Fonts.regular);
        TextView title = new TextView(this);
        title.setText("Places"); title.setTextColor(0xFFFFFFFF); title.setTextSize(22); title.setGravity(Gravity.CENTER);
        title.setTypeface(Fonts.medium);
        head.addView(back, new LinearLayout.LayoutParams(-2, -2));
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(count, new LinearLayout.LayoutParams(dpi(70), -2));
        root.addView(head, new LinearLayout.LayoutParams(-1, -2));

        search = new EditText(this);
        search.setHint("Search a city or country"); search.setTypeface(Fonts.regular);
        search.setHintTextColor(0x88FFFFFF); search.setTextColor(0xFFFFFFFF); search.setTextSize(16);
        search.setSingleLine(true); search.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        GradientDrawable sb = new GradientDrawable(); sb.setColor(0x33FFFFFF); sb.setCornerRadius(dpi(16));
        search.setBackground(sb);
        search.setPadding(dpi(16), dpi(10), dpi(16), dpi(10));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.setMargins(dpi(16), dpi(6), dpi(16), dpi(4));
        root.addView(search, sl);
        msg = new TextView(this);
        msg.setTextColor(0xFFFFD27A); msg.setTextSize(13); msg.setGravity(Gravity.LEFT); msg.setTypeface(Fonts.regular);
        msg.setPadding(dpi(20), 0, dpi(20), dpi(4));
        root.addView(msg, new LinearLayout.LayoutParams(-1, -2));

        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ScrollView.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        root.setOnApplyWindowInsetsListener((v, ins) -> {
            top = ins.getSystemWindowInsetTop(); bot = ins.getSystemWindowInsetBottom();
            root.setPadding(0, top, 0, 0);
            list.setPadding(0, 0, 0, bot + dpi(16));
            return ins;
        });
        setContentView(root);

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) {}
            public void onTextChanged(CharSequence s, int a, int b2, int c) {}
            public void afterTextChanged(Editable e) {
                if (pending != null) ui.removeCallbacks(pending);
                final String q = e.toString().trim();
                pending = () -> runSearch(q);
                ui.postDelayed(pending, 450);
                if (q.length() == 0) { results.clear(); searchErr = ""; }
                rebuild();
            }
        });
        rebuild();
    }

    void runSearch(final String q) {
        if (q.length() < 2) return;
        lastQ = q;
        new Thread(() -> {
            List<Wx.Found> r = null; String err = "";
            try { r = Wx.search(q); } catch (Exception e) { err = "Search failed. Check your internet connection."; }
            final List<Wx.Found> fr = r; final String fe = err;
            ui.post(() -> {
                if (!q.equals(search.getText().toString().trim())) return;
                results = fr == null ? new ArrayList<Wx.Found>() : fr; searchErr = fe;
                rebuild();
            });
        }).start();
    }

    TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s.toUpperCase()); t.setTextColor(0xAAFFFFFF); t.setTextSize(12); t.setGravity(Gravity.LEFT); t.setTypeface(Fonts.medium); t.setLetterSpacing(0.08f);
        t.setPadding(dpi(20), dpi(14), dpi(20), dpi(4));
        return t;
    }

    View row(String name, String sub, String right, View.OnClickListener click, View.OnClickListener del) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable g = new GradientDrawable(); g.setColor(0x26FFFFFF); g.setCornerRadius(dpi(16));
        r.setBackground(g);
        r.setPadding(dpi(16), dpi(10), dpi(14), dpi(10));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView n = new TextView(this);
        n.setText(name); n.setTextColor(0xFFFFFFFF); n.setTextSize(16); n.setGravity(Gravity.LEFT); n.setTypeface(Fonts.medium);
        n.setSingleLine(true); n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView s2 = new TextView(this);
        s2.setText(sub); s2.setTextColor(0xAAFFFFFF); s2.setTextSize(12); s2.setGravity(Gravity.LEFT); s2.setTypeface(Fonts.regular);
        s2.setSingleLine(true); s2.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(n, new LinearLayout.LayoutParams(-2, -2)); col.addView(s2, new LinearLayout.LayoutParams(-2, -2));
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        TextView rt = new TextView(this);
        rt.setText(right); rt.setTextColor(0xFFFFFFFF); rt.setTextSize(20); rt.setTypeface(Fonts.light);
        r.addView(rt, new LinearLayout.LayoutParams(-2, -2));
        if (del != null) {
            TextView x = new TextView(this);
            x.setText("\u2715"); x.setTextColor(0xFFFF8A8A); x.setTextSize(18); x.setPadding(dpi(14), dpi(6), dpi(4), dpi(6));
            x.setOnClickListener(del);
            r.addView(x, new LinearLayout.LayoutParams(-2, -2));
        }
        r.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dpi(16), dpi(4), dpi(16), dpi(4));
        r.setLayoutParams(lp);
        return r;
    }

    boolean tryAdd(Wx.Place p) {
        boolean ok = store.add(p);
        if (!ok) msg.setText("Limit reached: " + Store.MAX_PLACES + " places. Remove one to add another.");
        else {
            msg.setText("Added " + p.name);
            // jump to it
            List<Wx.Place> all = store.all();
            for (int i = 0; i < all.size(); i++) if (all.get(i).key().equals(p.key())) store.setSelected(i);
        }
        return ok;
    }

    void rebuild() {
        list.removeAllViews();
        List<Wx.Place> saved = store.saved();
        count.setText(saved.size() + "/" + Store.MAX_PLACES);
        String q = search.getText().toString().trim();
        Wx.Place gps = store.gps();
        int base = gps != null ? 1 : 0;
        if (q.length() == 0) {
            list.addView(label("Your places"));
            if (gps != null) list.addView(row(gps.title(), "Current location (not counted in the 10)", tempOf(gps), v -> { store.setSelected(0); finish(); }, null));
            for (int i = 0; i < saved.size(); i++) {
                final int idx = i; final Wx.Place p = saved.get(i);
                list.addView(row(p.name, p.sub, tempOf(p), v -> { store.setSelected(base + idx); finish(); }, v -> { store.remove(idx); store.setSelected(0); rebuild(); }));
            }
            if (saved.isEmpty() && gps == null) list.addView(label("No places yet. Search above or pick a country below."));
            list.addView(label("Add a country (its capital is shown)"));
            for (String[] c : Countries.SORTED) list.addView(countryRow(c));
        } else {
            boolean any = false;
            String ql = q.toLowerCase(Locale.ROOT);
            List<View> cs = new ArrayList<>();
            for (String[] c : Countries.SORTED)
                if (c[0].toLowerCase(Locale.ROOT).contains(ql) || c[1].toLowerCase(Locale.ROOT).contains(ql) || c[4].contains(q)) cs.add(countryRow(c));
            if (!cs.isEmpty()) { list.addView(label("Countries")); for (View v : cs) list.addView(v); any = true; }
            if (q.length() >= 2) {
                if (!results.isEmpty()) {
                    list.addView(label("Cities and places"));
                    for (final Wx.Found f : results)
                        list.addView(row(f.p.name, f.p.sub, "+", v -> { if (tryAdd(f.p)) { search.setText(""); finish(); } }, null));
                    any = true;
                } else if (searchErr.length() > 0) list.addView(label(searchErr));
                else if (!lastQ.equals(q)) list.addView(label("Searching..."));
                else if (!any) list.addView(label("No results"));
            }
        }
    }

    View countryRow(final String[] c) {
        final Wx.Place p = new Wx.Place();
        p.name = c[1]; p.sub = c[0]; p.lat = Double.parseDouble(c[2]); p.lon = Double.parseDouble(c[3]);
        return row(c[0], "Capital: " + c[1], "+", v -> { if (tryAdd(p)) finish(); else rebuild(); }, null);
    }

    String tempOf(Wx.Place p) {
        Wx.Weather w = store.cached(p);
        return w == null ? "" : Fmt.temp(w.temp);
    }
}
