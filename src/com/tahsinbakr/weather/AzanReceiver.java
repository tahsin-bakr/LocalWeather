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
