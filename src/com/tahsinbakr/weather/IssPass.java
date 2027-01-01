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

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * v3.11: the pass alarm.
 *
 * When the station comes up over the place the app is showing, the phone says so: the bundled
 * sound plays on the alarm channel - the alarm audio usage, at maximum alarm volume, so it is heard
 * with the phone on silent or on vibrate - and the station screen opens by itself through a
 * full-screen intent, over the lock screen, the way an alarm clock does.
 *
 * The times come from the orbit itself (IssOrbit), carried forward from a two-line element set that
 * is downloaded once and kept: offline, the last element set and the last computed pass stay in use
 * and the screens say so. Every alarm is an exact alarm, re-armed after a reboot, after the app is
 * updated, on a time or timezone change, and by a six-hour self-heal ping.
 */
public class IssPass {

    static final String PREFS = "iss";
    /** Alarm importance, and the app plays the sound itself on the alarm stream. */
    static final String CH = "iss_pass_v1";
    static final String ACT = "com.tahsinbakr.weather.ISS_PASS";
    static final String ACT_HB = "com.tahsinbakr.weather.ISS_HB";
    static final String STOP = "com.tahsinbakr.weather.ISS_STOP";

    static final String TLE_URL = "https://api.wheretheiss.at/v1/satellites/25544/tles";
    /** How high over the horizon the station has to be for this to count as a pass over the place. */
    static final double MIN_EL = 10.0;
    static final int DAYS = 3;

    static final int REQ_ALARM = 41, REQ_HB = 42;
    static final long HB_MS = 6 * 3600_000L;
    static final int NID = 9300;

    static SharedPreferences sp(Context c) { return c.getApplicationContext().getSharedPreferences(PREFS, 0); }

    // ------------------------------------------------------------------ on / off

    /** On by default: he asked for the pass alarm, so it works without hunting for a switch. */
    static boolean on(Context c) { return sp(c).getBoolean("on", true); }

    static void setOn(Context c, boolean on) {
        sp(c).edit().putBoolean("on", on).apply();
        if (on) schedule(c); else cancel(c);
    }

    // ------------------------------------------------------------------ the element set

    static IssOrbit.Tle cachedTle(Context c) {
        SharedPreferences p = sp(c);
        String l1 = p.getString("tle1", null), l2 = p.getString("tle2", null);
        if (l1 == null || l2 == null) return null;
        try { return IssOrbit.parse(l1, l2); } catch (Exception e) { return null; }
    }

    static void saveTle(Context c, String l1, String l2) {
        sp(c).edit().putString("tle1", l1).putString("tle2", l2).putLong("tleAt", System.currentTimeMillis()).apply();
    }

    static long tleAgeMs(Context c) { return System.currentTimeMillis() - sp(c).getLong("tleAt", 0); }

    /** Downloads the current element set. Blocking; call from a worker thread. True when it landed. */
    static boolean refreshTle(Context c) {
        try {
            JSONObject o = new JSONObject(Wx.get(TLE_URL, 9000));
            String l1 = o.optString("line1", ""), l2 = o.optString("line2", "");
            IssOrbit.parse(l1, l2);                  // never store something that is not a TLE
            saveTle(c, l1, l2);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ the next pass

    /** The place the app is showing: the same one the weather and the prayer times use. */
    static Wx.Place place(Context c) {
        try { return new Store(c).current(); } catch (Throwable t) { return null; }
    }

    /**
     * Works out the next pass from the element set already on the phone and stores it.
     * Blocking and arithmetic-only, so it runs on a worker thread. Returns null without an element set.
     */
    static IssOrbit.Pass computeNext(Context c) {
        IssOrbit.Tle t = cachedTle(c);
        Wx.Place p = place(c);
        if (t == null || p == null) return null;
        IssOrbit.Pass pass = IssOrbit.nextPass(t, p.lat, p.lon, System.currentTimeMillis() + 1000L, DAYS, MIN_EL);
        SharedPreferences.Editor e = sp(c).edit();
        if (pass == null) {
            e.remove("rise").remove("peak").remove("set").remove("max").remove("place").putLong("computedAt", System.currentTimeMillis()).apply();
            return null;
        }
        e.putLong("rise", pass.riseMs).putLong("peak", pass.peakMs).putLong("set", pass.setMs)
            .putFloat("max", (float) pass.maxEl).putString("place", p.name == null ? "" : p.name)
            .putLong("computedAt", System.currentTimeMillis()).apply();
        return pass;
    }

    /**
     * Refreshes the element set when it is more than half a day old, works out the next pass, sets the
     * alarm and calls back on the main thread. Used when the app comes to the front.
     */
    static void refreshAsync(final Context c, final Runnable done) {
        final Context app = c.getApplicationContext();
        new Thread(new Runnable() {
            public void run() {
                if (on(app) && tleAgeMs(app) > 12 * 3600_000L) refreshTle(app);
                computeNext(app);
                schedule(app);
                if (done != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(done);
            }
        }, "iss-pass").start();
    }

    // ------------------------------------------------------------------ scheduling

    static PendingIntent pi(Context c) {
        Intent i = new Intent(c, IssReceiver.class).setAction(ACT);
        return PendingIntent.getBroadcast(c, REQ_ALARM, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent hbPi(Context c) {
        Intent i = new Intent(c, IssReceiver.class).setAction(ACT_HB);
        return PendingIntent.getBroadcast(c, REQ_HB, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void cancel(Context c) {
        try { ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pi(c)); } catch (Throwable ignore) {}
    }

    /**
     * Sets the alarm for the next pass. "off", "notle" (no element set on the phone yet), "nopass"
     * (none in the window), "ok" or "inexact" (exact alarms refused, so it may be late).
     */
    static String schedule(Context c) {
        cancel(c);
        if (!on(c)) return "off";
        heartbeat(c);
        IssOrbit.Tle t = cachedTle(c);
        Wx.Place p = place(c);
        if (t == null || p == null) return "notle";
        long now = System.currentTimeMillis();
        IssOrbit.Pass pass = IssOrbit.nextPass(t, p.lat, p.lon, now + 1000L, DAYS, MIN_EL);
        if (pass == null) return "nopass";
        sp(c).edit().putLong("rise", pass.riseMs).putLong("peak", pass.peakMs).putLong("set", pass.setMs)
            .putFloat("max", (float) pass.maxEl).putString("place", p.name == null ? "" : p.name)
            .putLong("computedAt", now).apply();
        long at = Math.max(pass.riseMs, now + 3000L);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        boolean can = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        if (can) {
            try {
                PendingIntent show = PendingIntent.getActivity(c, 432, new Intent(c, IssActivity.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), pi(c));
                return "ok";
            } catch (Throwable ignore) {}
            try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c)); return "ok"; } catch (Throwable ignore) {}
        }
        try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c)); return "inexact"; } catch (Throwable ignore) {}
        try { am.set(AlarmManager.RTC_WAKEUP, at, pi(c)); return "inexact"; } catch (Throwable ignore) {}
        return "failed";
    }

    /** Self-heal: an inexact six-hour ping that only re-runs schedule(), so a lost alarm comes back. */
    static void heartbeat(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            long first = System.currentTimeMillis() + HB_MS;
            am.setInexactRepeating(AlarmManager.RTC, first, HB_MS, hbPi(c));
        } catch (Throwable ignore) {}
    }

    // ------------------------------------------------------------------ firing

    /** Starts the sound and the screen. The receiver has already checked that the alarm is on. */
    static void fire(Context c) {
        if (!on(c)) return;
        SharedPreferences p = sp(c);
        long now = System.currentTimeMillis();
        if (now - p.getLong("firedAt", 0) < 4 * 60000L) return;   // one fire per pass, even if the alarm repeats
        p.edit().putLong("firedAt", now).apply();
        try {
            Intent i = new Intent(c, IssPlayService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Throwable t) {
            try { android.util.Log.e("IssPass", "could not start the pass sound", t); } catch (Throwable ignore) {}
        }
    }

    // ------------------------------------------------------------------ the notification

    /** Takes the pass notification away, and the sound with it. */
    static void cancelNotification(Context c) {
        try { ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NID); } catch (Throwable ignore) {}
        try { c.stopService(new Intent(c, IssPlayService.class)); } catch (Throwable ignore) {}
    }

    static void channel(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CH, "Space station pass", NotificationManager.IMPORTANCE_HIGH);
        // The app plays the bundled sound itself on the alarm stream (IssPlayService), so the channel
        // stays silent: a channel sound would play twice and at notification volume, not alarm volume.
        ch.setSound(null, null);
        ch.enableVibration(true);
        ch.setVibrationPattern(new long[]{0, 400, 200, 400});
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        ch.setBypassDnd(false);
        nm.createNotificationChannel(ch);
    }

    static PendingIntent openIntent(Context c) {
        Intent i = new Intent(c, IssActivity.class).putExtra("alarm", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 433, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static Notification build(Context c) { return build(c, true); }

    /** v3.18: after the sound stops the same notification is re-posted not ongoing, so he can swipe it. */
    static Notification build(Context c, boolean ongoing) {
        channel(c);
        PendingIntent open = openIntent(c);
        // v3.18: Stop cancels the notification itself, whether or not the sound service is still alive.
        PendingIntent stop = PendingIntent.getBroadcast(c, 434,
            new Intent(c, IssReceiver.class).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String where = sp(c).getString("place", "");
        if (where == null || where.trim().length() == 0) {
            Wx.Place p = place(c);
            where = p == null || p.name == null ? "your area" : p.name;
        }
        String line = "Passing over " + where + " right now";
        Notification.Builder b = new Notification.Builder(c, CH)
            .setSmallIcon(R.drawable.icon)
            .setContentTitle("Space station overhead")
            .setContentText(line)
            .setStyle(new Notification.BigTextStyle().bigText(line + "\nTap to see where it is, and how long it stays up."))
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true);
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        b.addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, R.drawable.icon), "Stop", stop).build());
        return b.build();
    }

    // ------------------------------------------------------------------ what the screens say

    /** One line for the station card: the next pass, or why there is none. */
    static String nextLine(Context c) {
        if (!on(c)) return "Pass alarm is off";
        long rise = sp(c).getLong("rise", 0);
        if (rise == 0) {
            return cachedTle(c) == null ? "Tap to set up the pass alarm" : "Working out the next pass";
        }
        if (rise < System.currentTimeMillis() - 60000L) return "Working out the next pass";
        String when = when(rise);
        int max = Math.round(sp(c).getFloat("max", 0));
        String place = sp(c).getString("place", "");
        return "Next pass " + when + " \u00B7 " + max + "\u00B0 high" + (place == null || place.length() == 0 ? "" : " \u00B7 " + place);
    }

    /** "today 21:10", "tomorrow 05:20" or "Sat 20:22". */
    static String when(long ms) {
        Calendar now = Calendar.getInstance(), at = Calendar.getInstance();
        at.setTimeInMillis(ms);
        String hm = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms));
        if (sameDay(now, at)) return "today " + hm;
        now.add(Calendar.DAY_OF_YEAR, 1);
        if (sameDay(now, at)) return "tomorrow " + hm;
        return new SimpleDateFormat("EEE HH:mm", Locale.US).format(new Date(ms));
    }

    static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    // ------------------------------------------------------------------ the checks the system can refuse

    static boolean canNotify(Context c) {
        return Build.VERSION.SDK_INT < 33 || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
    }

    static boolean canExact(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            return am != null && am.canScheduleExactAlarms();
        } catch (Throwable t) { return false; }
    }

    static boolean batteryOk(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isIgnoringBatteryOptimizations(c.getPackageName());
        } catch (Throwable t) { return true; }
    }

    /** Android 14 and later: the user grants this in system settings, and it can be taken back. */
    static boolean fullScreenAllowed(Context c) {
        if (Build.VERSION.SDK_INT < 34) return true;
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.canUseFullScreenIntent();
        } catch (Throwable t) { return true; }
    }

    static boolean needsAttention(Context c) {
        return !canNotify(c) || !canExact(c) || !batteryOk(c) || !fullScreenAllowed(c);
    }
}
