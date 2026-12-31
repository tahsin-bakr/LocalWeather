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

import android.content.*;

/** Fires the Azan notification at a prayer time, and re-arms the alarms (after a fire, boot, or time change). */
public class AzanReceiver extends BroadcastReceiver {
    static final String ACT = "com.tahsinbakr.weather.AZAN";
    /** 6-hour self-heal ping: it only re-runs schedule(), it never plays the azan. */
    static final String ACT_HB = "com.tahsinbakr.weather.HEARTBEAT";
    @Override public void onReceive(Context c, Intent i) {
        if (i != null && ACT.equals(i.getAction())) {
            Azan.fired(c, i.getIntExtra("idx", -1), i.getIntExtra("min", -1), i.getLongExtra("at", 0));
            Azan.notifyNow(c, i.getIntExtra("idx", -1), i.getIntExtra("min", -1));
        }
        Azan.schedule(c);
    }
}
