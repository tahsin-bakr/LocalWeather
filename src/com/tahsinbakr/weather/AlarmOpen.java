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
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.widget.Toast;
import java.util.List;

/** Invisible hop from the widget's clock to the phone's clock app. Never crashes; tries several routes (v2.31). */
public class AlarmOpen extends Activity {

    @Override protected void attachBaseContext(android.content.Context base) {
        android.content.res.Configuration c = new android.content.res.Configuration(base.getResources().getConfiguration());
        c.setLocale(java.util.Locale.ENGLISH);
        c.setLayoutDirection(java.util.Locale.ENGLISH);
        super.attachBaseContext(base.createConfigurationContext(c));
    }
    /** Known clock apps by maker: Honor/Huawei first (v2.30 missed them), then AOSP, Google, Samsung, Xiaomi, others. */
    static final String[] CLOCKS = {
        "com.hihonor.deskclock", "com.huawei.deskclock", "com.android.deskclock", "com.google.android.deskclock",
        "com.sec.android.app.clockpackage", "com.miui.clock", "com.xiaomi.clock", "com.coloros.alarmclock", "com.oplus.alarmclock",
        "com.oneplus.deskclock", "com.android.BBKClock", "com.vivo.alarmclock", "com.motorola.blur.alarmclock",
        "com.asus.deskclock", "com.lge.clock", "com.sonyericsson.organizer", "com.android.alarmclock", "com.htc.android.worldclock",
        "com.transsion.deskclock", "com.zte.alarmclock", "com.lenovo.deskclock", "com.nothing.deskclock"
    };
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        boolean ok = false;
        try { ok = open(); } catch (Throwable ignore) {}
        if (!ok) try { Toast.makeText(this, "Could not find the clock app", Toast.LENGTH_SHORT).show(); } catch (Throwable ignore) {}
        finish();
    }
    private boolean open() {
        PackageManager pm = getPackageManager();
        // 1. the standard "show alarms" request
        if (go(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))) return true;
        // 2. known clock apps (launcher intent of each)
        for (String pkg : CLOCKS) {
            try {
                Intent li = pm.getLaunchIntentForPackage(pkg);
                if (li != null && go(li)) return true;
            } catch (Throwable ignore) {}
        }
        // 3. resolver: any launcher app whose package or name looks like a clock/alarm app
        try {
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> l = pm.queryIntentActivities(main, 0);
            if (l != null) for (ResolveInfo ri : l) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName == null ? "" : ri.activityInfo.packageName.toLowerCase();
                String lab = "";
                try { CharSequence cs = ri.loadLabel(pm); if (cs != null) lab = cs.toString().toLowerCase(); } catch (Throwable ignore) {}
                if (pkg.equals(getPackageName())) continue;
                if (pkg.contains("deskclock") || pkg.contains("alarmclock") || pkg.contains("clockpackage") || lab.equals("clock") || lab.equals("alarm")) {
                    if (go(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                            .setClassName(ri.activityInfo.packageName, ri.activityInfo.name))) return true;
                }
            }
        } catch (Throwable ignore) {}
        // 4. old AOSP direct class
        return go(new Intent().setClassName("com.android.deskclock", "com.android.deskclock.AlarmClock"));
    }
    boolean go(Intent i) {
        try { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); return true; } catch (Throwable t) { return false; }
    }
}
