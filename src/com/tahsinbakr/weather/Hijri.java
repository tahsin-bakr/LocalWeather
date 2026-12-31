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

import java.time.LocalDate;
import java.time.chrono.HijrahChronology;
import java.time.chrono.HijrahDate;

/** Hijri date, Umm al-Qura calendar (java.time HijrahChronology), offline. adj = manual -1/0/+1 day for moon-sighting differences. */
public class Hijri {
    public static final String[] AR = {"\u0645\u062D\u0631\u0645", "\u0635\u0641\u0631", "\u0631\u0628\u064A\u0639 \u0627\u0644\u0623\u0648\u0644", "\u0631\u0628\u064A\u0639 \u0627\u0644\u0622\u062E\u0631",
        "\u062C\u0645\u0627\u062F\u0649 \u0627\u0644\u0623\u0648\u0644\u0649", "\u062C\u0645\u0627\u062F\u0649 \u0627\u0644\u0622\u062E\u0631\u0629", "\u0631\u062C\u0628", "\u0634\u0639\u0628\u0627\u0646",
        "\u0631\u0645\u0636\u0627\u0646", "\u0634\u0648\u0627\u0644", "\u0630\u0648 \u0627\u0644\u0642\u0639\u062F\u0629", "\u0630\u0648 \u0627\u0644\u062D\u062C\u0629"};
    public static final String[] EN = {"Muharram", "Safar", "Rabi' al-Awwal", "Rabi' al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
        "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah"};
    /** {day, month 1..12, year} or null if out of range. */
    public static int[] of(long epochDay, int adj) {
        try {
            HijrahDate h = HijrahChronology.INSTANCE.date(LocalDate.ofEpochDay(epochDay + adj));
            return new int[]{h.get(java.time.temporal.ChronoField.DAY_OF_MONTH), h.get(java.time.temporal.ChronoField.MONTH_OF_YEAR), h.get(java.time.temporal.ChronoField.YEAR)};
        } catch (Throwable t) { return null; }
    }
    /** Arabic script, Western digits: "22 \u062C\u0645\u0627\u062F\u0649 \u0627\u0644\u0622\u062E\u0631\u0629 1448 \u0647\u0640". */
    public static String ar(long epochDay, int adj) {
        int[] h = of(epochDay, adj);
        return h == null ? "" : h[0] + " " + AR[h[1] - 1] + " " + h[2] + " \u0647\u0640";
    }
    public static String en(long epochDay, int adj) {
        int[] h = of(epochDay, adj);
        return h == null ? "" : h[0] + " " + EN[h[1] - 1] + " " + h[2] + " AH";
    }

    /**
     * v2.78: the two lines the app screen always shows, in this order: the English Hijri date first,
     * the Arabic one under it. Both are built here on every call, so nothing about them can be cached stale.
     * Empty array only when the date falls outside the Umm al-Qura table.
     */
    public static String[] lines(long epochDay, int adj) {
        String e = en(epochDay, adj), a = ar(epochDay, adj);
        return (e.length() == 0 || a.length() == 0) ? new String[0] : new String[]{e, a};
    }
}
