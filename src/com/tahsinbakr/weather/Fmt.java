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

import android.content.Context;
import java.util.*;

public class Fmt {
    static final String[] DAYS = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    public static boolean h24 = true;
    /** v3.08: 0 = Celsius (what the feed sends), 1 = Fahrenheit. A mirror of Store.unit(); the saved
     *  value in Store stays the only place the choice lives. */
    public static int unit = 0;
    /** Reads the phone's 12/24-hour setting and the saved temperature unit for this process. */
    public static void init(Context c) {
        h24 = android.text.format.DateFormat.is24HourFormat(c);
        unit = new Store(c).unit();
    }
    public static void setUnit(int u) { unit = u == 1 ? 1 : 0; }
    public static String unitLabel() { return unit == 1 ? "\u00B0F" : "\u00B0C"; }
    /** Celsius in, the chosen unit out. */
    public static double conv(double t) { return unit == 1 ? t * 9.0 / 5.0 + 32.0 : t; }
    public static String temp(double t) { long r = Math.round(conv(t)); return (r < 0 ? "-" : "") + Math.abs(r) + "\u00B0"; }
    /** The same number without the degree sign, for cells that print their own unit next to it. */
    public static String tempNum(double t) { return String.valueOf(Math.round(conv(t))); }
    /** Clock time from L-seconds, following the phone's 12/24 hour setting. */
    public static String hm(long l) {
        if (l < 0) return "--:--";
        long s = ((l % 86400) + 86400) % 86400;
        long h = s / 3600, m = (s % 3600) / 60;
        if (h24) return String.format(Locale.US, "%02d:%02d", h, m);
        return String.format(Locale.US, "%d:%02d %s", h % 12 == 0 ? 12 : h % 12, m, h < 12 ? "AM" : "PM");
    }
    /** Short hour label for the hourly strip. */
    public static String hour(long l) {
        long s = ((l % 86400) + 86400) % 86400, h = s / 3600;
        if (h24) return String.format(Locale.US, "%02d:00", h);
        return (h % 12 == 0 ? 12 : h % 12) + (h < 12 ? " AM" : " PM");
    }
    public static String day(long dateL) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.setTimeInMillis(dateL * 1000);
        return DAYS[c.get(Calendar.DAY_OF_WEEK) - 1];
    }
    public static String dur(long sec) { return (sec / 3600) + " h " + ((sec % 3600) / 60) + " min"; }
}
