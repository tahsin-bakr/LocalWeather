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
import android.graphics.Typeface;

/** Poppins (SIL Open Font License 1.1), bundled in res/font. */
public class Fonts {
    public static Typeface clockBold = Typeface.DEFAULT, clock = Typeface.DEFAULT, thin = Typeface.DEFAULT, light = Typeface.DEFAULT, regular = Typeface.DEFAULT, medium = Typeface.DEFAULT, semi = Typeface.DEFAULT;
    static boolean done;
    /** Self-check: false if any bundled Poppins file failed to load and a system font is being used instead. */
    public static boolean ok;
    public static void init(Context c) {
        if (done) return;
        try {
            thin = c.getResources().getFont(R.font.poppins_extralight);
            light = c.getResources().getFont(R.font.poppins_light);
            regular = c.getResources().getFont(R.font.poppins_regular);
            medium = c.getResources().getFont(R.font.poppins_medium);
            semi = c.getResources().getFont(R.font.poppins_semibold);
            clockBold = Typeface.create("sans-serif", Typeface.BOLD);
            clock = Typeface.create("sans-serif-light", Typeface.NORMAL); // same as the TextClock in widget.xml (resource fonts are not applied there by the launcher)
            ok = thin != Typeface.DEFAULT && light != Typeface.DEFAULT && regular != Typeface.DEFAULT && medium != Typeface.DEFAULT && semi != Typeface.DEFAULT;
            done = true;
        } catch (Throwable ignore) {}
    }
}
