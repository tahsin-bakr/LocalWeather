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

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * v3.11: the pass alarm's receiver.
 *
 * It fires the pass sound and screen, and it re-arms the alarm after a reboot, after the app is
 * updated, after the clock or the timezone changes, and on the six-hour self-heal ping. The element
 * set lives on the phone, so re-arming needs no network.
 */
public class IssReceiver extends BroadcastReceiver {

    @Override public void onReceive(Context c, Intent i) {
        String a = i == null ? null : i.getAction();
        if (IssPass.STOP.equals(a)) { IssPass.cancelNotification(c); return; }
        if (IssPass.ACT.equals(a)) IssPass.fire(c);
        if (IssPass.ACT_HB.equals(a)) IssPass.heartbeat(c);
        IssPass.schedule(c);
    }
}
