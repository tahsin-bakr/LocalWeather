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

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.widget.RemoteViews;
import java.util.Locale;

public class WidgetProvider extends AppWidgetProvider {
    /** Next automatic refresh in 3 hours (so old data gets its "Updated" mark on time) (inexact; re-armed by every update). */
    public static void schedule(Context c) {
        try { Azan.schedule(c); } catch (Throwable ignore) {} // backstop: re-arm prayer alarms every widget refresh
        try {
            Intent ai = new Intent(c, WidgetProvider.class).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
            ai.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, WidgetProvider.class)));
            ((android.app.AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).set(android.app.AlarmManager.RTC,
                System.currentTimeMillis() + 3L * 3600 * 1000,
                PendingIntent.getBroadcast(c, 2, ai, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } catch (Throwable ignore) {}
    }

    public static void refreshAll(Context c) {
        Intent i = new Intent(c, WidgetProvider.class).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, m.getAppWidgetIds(new ComponentName(c, WidgetProvider.class)));
        c.sendBroadcast(i);
    }

    public static final String ACT_REFRESH = "com.tahsinbakr.weather.WIDGET_REFRESH";

    @Override public void onReceive(Context c, Intent i) {
        if (ACT_REFRESH.equals(i.getAction())) {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            run(c, m, m.getAppWidgetIds(new ComponentName(c, WidgetProvider.class)), true);
        } else super.onReceive(c, i);
    }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle o) {
        run(c, m, new int[]{id}, false);
    }

    @Override public void onUpdate(final Context c, final AppWidgetManager m, final int[] ids) { run(c, m, ids, false); }

    void run(final Context c, final AppWidgetManager m, final int[] ids, final boolean force) {
        try {
            java.util.Calendar mid = java.util.Calendar.getInstance();
            mid.add(java.util.Calendar.DAY_OF_YEAR, 1);
            mid.set(java.util.Calendar.HOUR_OF_DAY, 0); mid.set(java.util.Calendar.MINUTE, 2); mid.set(java.util.Calendar.SECOND, 0);
            Intent ai = new Intent(c, WidgetProvider.class).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
            ai.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
            ((android.app.AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).set(android.app.AlarmManager.RTC, mid.getTimeInMillis(),
                PendingIntent.getBroadcast(c, 1, ai, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } catch (Throwable ignore) {}
        schedule(c);
        final PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                Store st = new Store(c);
                Wx.Place p = st.current();
                if (p.gps && (force || st.gpsAge() > 20 * 60 * 1000)) {
                    try { Wx.Place np = st.followGps(c, 2500); if (np != null) p = np; } catch (Throwable ignore) {}
                }
                Wx.Weather w = st.cached(p);
                // show what we have right away, then fetch
                if (w != null) for (int id : ids) m.updateAppWidget(id, build(c, p, w, m.getAppWidgetOptions(id)));
                if (w == null || force || System.currentTimeMillis() - w.fetchedAt > 3 * 60 * 1000) {
                    try { w = st.fetch(p); } catch (Exception ignore) {}
                }
                for (int id : ids) m.updateAppWidget(id, build(c, p, w, m.getAppWidgetOptions(id)));
            } catch (Throwable ignore) {
            } finally { pr.finish(); }
        }).start();
    }

    static RemoteViews build(Context c, Wx.Place p, Wx.Weather w, android.os.Bundle opt) {
        Fonts.init(c); Fmt.init(c); MoonArt.init(c);
        WidgetArt.hijriAdj = new Store(c).hijriAdj();
        Art.moonPhase = Moon.illumination(System.currentTimeMillis())[1];
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget);
        float den = c.getResources().getDisplayMetrics().density;
        boolean land = c.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        float Wd = 0, Hd = 0;
        if (opt != null) {
            Wd = opt.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            Hd = opt.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        }
        if (Wd < 120) Wd = 320;
        if (Hd < 50) Hd = 110;
        Wd = Math.min(Wd, 700); Hd = Math.min(Hd, 320);
        boolean h24 = Fmt.h24;
        String pn = p.title();
        WidgetArt.Lay L = WidgetArt.compose(den, Wd, Hd, w == null ? "Open the app" : pn, w == null ? "Open the app" : p.titleNoStreet(), w, h24, new java.util.Date());
        rv.setImageViewBitmap(R.id.wbg, L.bmp);
        rv.setTextViewTextSize(R.id.wtime, android.util.TypedValue.COMPLEX_UNIT_DIP, L.ck);
        rv.setTextViewTextSize(R.id.wpm, android.util.TypedValue.COMPLEX_UNIT_DIP, L.pmSize);
        rv.setViewPadding(R.id.wclk, (int) (L.pad * den), (int) ((L.ytop + 0.18f * L.cs - 0.9f * (L.ck - L.cs)) * den), 0, 0); // v2.27: bigger clock grows upward, baseline stays // +0.18cs: his launcher drew the clock about that much too high
        rv.setViewPadding(R.id.wpm, (int) (4 * den), 0, 0, (int) ((L.pmPad + 0.25f * (L.ck - L.cs)) * den));
        rv.setViewVisibility(R.id.wpm, h24 ? android.view.View.GONE : android.view.View.VISIBLE);
        Intent i = new Intent(c, MainActivity.class);
        PendingIntent open = PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        rv.setOnClickPendingIntent(R.id.wroot, open);
        rv.setOnClickPendingIntent(R.id.wright, open);
        // v2.31: the alarm hop sits on the whole clock block AND the left half, so a launcher that hit-tests the clock view itself still fires it
        Intent ai = new Intent(c, AlarmOpen.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent alarm = PendingIntent.getActivity(c, 4, ai, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        rv.setOnClickPendingIntent(R.id.wleft, alarm);
        rv.setOnClickPendingIntent(R.id.wclk, alarm);
        rv.setOnClickPendingIntent(R.id.wtime, alarm);
        rv.setOnClickPendingIntent(R.id.wpm, alarm);
        Intent ri = new Intent(c, WidgetProvider.class).setAction(ACT_REFRESH);
        rv.setOnClickPendingIntent(R.id.wref, PendingIntent.getBroadcast(c, 3, ri, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        return rv;
    }
}
