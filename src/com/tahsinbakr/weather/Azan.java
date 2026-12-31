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

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import java.time.*;
import java.util.*;

/** Prayer-time notifications with the user's own Azan sound (res/raw/azan.mp3).
 *  Times from Prayer (offline, Egyptian General Authority of Survey) for the selected place.
 *  One notification per prayer: Fajr, Dhuhr, Asr, Maghrib, Isha. */
public class Azan {
    /** Channel id is versioned: Android fixes a channel's sound at creation, so a new sound means a new id. */
    static final String CH = "azan_prayer_v1";
    /** Quiet channel for the silent-phone path: the service plays the sound itself on the alarm stream. */
    static final String QCH = "azan_quiet_v1";
    static final String[] NAMES = {"Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"};
    /** How long before the prayer time the alert fires. */
    static final long LEAD_MS = 3 * 60000L;
    static final int[] IDX = {Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA};

    public static void channel(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CH, "Prayer times", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(AzanSound.uri(c),
            new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
    }

    static void quietChannel(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(QCH, "Prayer times (silent phone)", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
    }

    /** Self-healing heartbeat: an inexact 6-hour repeating alarm that only re-runs schedule().
     *  It brings the prayer alarms back after a force-stop, an OEM cleanup or a missed boot/time
     *  broadcast, without waking the device (RTC, not RTC_WAKEUP). */
    static final int HB_REQ = 20;
    static final long HB_MS = 6 * 3600_000L;

    static PendingIntent hbPi(Context c) {
        Intent i = new Intent(c, AzanReceiver.class).setAction(AzanReceiver.ACT_HB);
        return PendingIntent.getBroadcast(c, HB_REQ, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void heartbeat(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        long first = System.currentTimeMillis() + HB_MS;
        try { am.setInexactRepeating(AlarmManager.RTC, first, HB_MS, hbPi(c)); }
        catch (Throwable e) { try { am.set(AlarmManager.RTC, first, hbPi(c)); } catch (Throwable ignore) {} }
    }

    static PendingIntent pi(Context c, int req, int idx, int min, long at) {
        Intent i = new Intent(AzanReceiver.ACT).setPackage(c.getPackageName())
            .putExtra("idx", idx).putExtra("min", min).putExtra("at", at);
        return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Recompute and schedule today's remaining prayers plus tomorrow's five (so a closed app still fires). */
    public static String schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        for (int i = 0; i < 10; i++) am.cancel(pi(c, i, i % 5, -1, 0));
        heartbeat(c);   // keep the self-heal chain alive even while alerts are off
        Store st = new Store(c);
        if (!st.azanOn()) return "off";
        List<Wx.Place> pl = st.all();
        if (pl.isEmpty()) return "noplace";
        Wx.Place p = pl.get(Math.max(0, Math.min(pl.size() - 1, st.selected())));
        channel(c);
        String mode = "exact"; int n = 0, nextI = -1, nextM = -1; long next = 0;
        int catchI = -1, catchM = -1; long catchAt = 0;   // nearest prayer we are inside the lead window of
        LocalDate today = LocalDate.now();
        long now = System.currentTimeMillis();
        for (int d = 0; d < 2; d++) {
            LocalDate day = today.plusDays(d);
            double[] t = Prayer.times(p.lat, p.lon, day.getYear(), day.getMonthValue(), day.getDayOfMonth(), utcOff(st, p) / 3600.0);
            for (int i = 0; i < 5; i++) {
                int m = Prayer.minutes(t[IDX[i]]); if (m < 0) continue;
                // Alert 3 minutes before the prayer time; the notification still shows the prayer time itself.
                long prayerAt = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + m * 60000L;
                long at = prayerAt - LEAD_MS;
                if (at <= now + 10_000) {
                    // Past the alert time: a prayer that already passed is skipped (the 10 s guard), but a
                    // prayer still ahead within 10 minutes alerts right now instead of being lost - which is
                    // what used to happen when the app was first opened inside the 3-minute lead window.
                    if (prayerAt > now && prayerAt - now <= 10 * 60000L && (catchAt == 0 || prayerAt < catchAt)) {
                        catchAt = prayerAt; catchI = i; catchM = m;
                    }
                    continue;
                }
                PendingIntent pi = pi(c, d * 5 + i, i, m, at);
                boolean can = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
                String how = null;
                if (can) {
                    try {
                        PendingIntent show = PendingIntent.getActivity(c, 702, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                        am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), pi); how = "exact";
                    } catch (Throwable e) {
                        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); how = "exact"; } catch (Throwable e2) {}
                    }
                }
                if (how == null) {
                    try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); how = "inexact"; }
                    catch (Throwable e3) { try { am.set(AlarmManager.RTC_WAKEUP, at, pi); how = "inexact"; } catch (Throwable e4) { how = "failed"; } }
                }
                if (how.equals("failed") || (how.equals("inexact") && !mode.equals("failed"))) mode = how;
                if (!how.equals("failed")) { n++; if (next == 0 || at < next) { next = at; nextI = i; nextM = m; } }
            }
        }
        if (n == 0 && !mode.equals("failed")) mode = "none";
        c.getSharedPreferences("azandiag", 0).edit().putString("mode", mode).putInt("n", n).putLong("next", next).putInt("nextI", nextI).putInt("nextM", nextM).putInt("catch", catchI).apply();
        if (catchI >= 0) {   // catch-up heads-up, recorded like a real fire (it will read as late)
            try { fired(c, catchI, catchM, catchAt - LEAD_MS); } catch (Throwable ignore) {}
            try { notifyNow(c, catchI, catchM); } catch (Throwable ignore) {}
        }
        return mode;
    }
/** The place's UTC offset in seconds, from the cached forecast; falls back to the phone's own timezone. */
    static double utcOff(Store st, Wx.Place p) {
        Wx.Weather w = st.cached(p);
        if (w != null) return w.utcOff;
        return TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000.0;
    }

    static Notification build(Context c, int idx, int min, String chan, boolean stopAction) {
        return build(c, idx, min, chan, stopAction, null);
    }

    static Notification build(Context c, int idx, int min, String chan, boolean stopAction, String error) {
        if (QCH.equals(chan)) quietChannel(c); else channel(c);
        String name = idx >= 0 && idx < 5 ? NAMES[idx] : "Prayer";
        PendingIntent pi = PendingIntent.getActivity(c, 700, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, chan)
            .setSmallIcon(R.drawable.icon)
            .setContentTitle(idx >= 0 ? name + " prayer" + (min >= 0 ? "  " + Fmt.hm(min * 60L) : "") : "Azan alert test")
            .setContentText(idx >= 0 && min >= 0 ? name + " prayer is in 3 minutes." : "This is how the prayer alert sounds.")
            .setContentIntent(pi).setAutoCancel(true);
        if (error != null) b.setContentText(error).setStyle(new Notification.BigTextStyle().bigText(error));
        if (stopAction) {
            PendingIntent sp = PendingIntent.getService(c, 701, new Intent(c, AzanPlayService.class).setAction(AzanPlayService.STOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            b.addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, R.drawable.icon), "Stop", sp).build());
        }
        return b.build();
    }

    /** Diagnostic fallback; use the existing prayer notification and make the reason expandable. */
    static void notifyError(Context c, int idx, int min, String step, Exception error) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        String message = error.getMessage();
        String text = step + ": " + error.getClass().getSimpleName();
        if (message != null && !message.isEmpty()) text += ": " + message;
        if (text.length() > 300) text = text.substring(0, 297) + "...";
        try {
            ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(
                9000 + Math.max(0, idx), build(c, idx, min, CH, false, text));
        } catch (RuntimeException e) {
            android.util.Log.e("Azan", "Could not post playback error notification", e);
        }
    }

    /** Post the Azan alert now. idx < 0 means the manual test button in the Prayer Times card.
     *  Phone on silent or vibrate: a foreground service plays the mp3 on the alarm stream at max volume, then restores it. */
    public static void notifyNow(Context c, int idx, int min) {
        try {
            SharedPreferences fp = c.getSharedPreferences("azanfire", 0);
            long now = System.currentTimeMillis();
            if (idx >= 0 && min >= 0 && fp.getInt("idx", -9) == idx && now - fp.getLong("ts", 0) < 5 * 60000L) return; // duplicate fire
            if (idx >= 0 && min >= 0) fp.edit().putInt("idx", idx).putLong("ts", now).commit();
            Intent si = new Intent(c, AzanPlayService.class).putExtra("idx", idx).putExtra("min", min);
            c.startForegroundService(si);
            return;
        } catch (Exception e) {
            notifyError(c, idx, min, "Service launch", e);
        }
    }

    /** v2.58: record that a real prayer alert fired, so he can tell from the phone whether it went off
     *  without being in the room. Test alerts from "Try the alert" never reach here (they carry min = -1).
     *  Keeps the newest LOG_MAX entries in prefs "azanlog", key "hist", as a JSON array of
     *  {i: prayer index, n: name, m: prayer minute, s: scheduled alert ms, f: actual fire ms}. */
    static final String LOG = "azanlog", LOGKEY = "hist";
    static final int LOG_MAX = 5;

    public static void fired(Context c, int idx, int min, long scheduledAt) {
        if (idx < 0 || idx > 4 || min < 0) return;   // never a test alert
        long now = System.currentTimeMillis();
        try {
            SharedPreferences sp = c.getSharedPreferences(LOG, 0);
            org.json.JSONArray a;
            try { a = new org.json.JSONArray(sp.getString(LOGKEY, "[]")); } catch (Throwable t) { a = new org.json.JSONArray(); }
            if (a.length() > 0) {   // the alarm and a catch-up for the same prayer are one fire
                org.json.JSONObject last = a.optJSONObject(a.length() - 1);
                if (last != null && last.optInt("i", -9) == idx && last.optInt("m", -9) == min
                        && now - last.optLong("f", 0) < 15 * 60000L) return;
            }
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("i", idx).put("n", NAMES[idx]).put("m", min).put("s", scheduledAt).put("f", now);
            org.json.JSONArray out = new org.json.JSONArray();
            for (int k = Math.max(0, a.length() - (LOG_MAX - 1)); k < a.length(); k++) out.put(a.optJSONObject(k));
            out.put(o);
            sp.edit().putString(LOGKEY, out.toString()).apply();
        } catch (Throwable ignore) {}
    }

    /** The fired history, oldest first. */
    public static org.json.JSONArray log(Context c) {
        try { return new org.json.JSONArray(c.getSharedPreferences(LOG, 0).getString(LOGKEY, "[]")); }
        catch (Throwable t) { return new org.json.JSONArray(); }
    }

    public static org.json.JSONObject lastFired(Context c) {
        org.json.JSONArray a = log(c);
        return a.length() == 0 ? null : a.optJSONObject(a.length() - 1);
    }

    /** One line for the "Try the alert" toast: whether the prayer alarms are really registered. */
    public static String status(Context c) {
        String mode = schedule(c);
        SharedPreferences dp = c.getSharedPreferences("azandiag", 0);
        if (mode.equals("off")) return "Azan alerts are OFF: switch them ON to set the prayer alarms";
        if (mode.equals("noplace")) return "Add a place first";
        if (mode.equals("failed") || dp.getInt("n", 0) == 0) return "Prayer alarms could NOT be set. Check Settings > Apps > Local Weather > Alarms & reminders";
        String nx = dp.getInt("nextI", -1) >= 0 ? " Next: " + NAMES[dp.getInt("nextI", 0)] + " " + Fmt.hm(dp.getInt("nextM", 0) * 60L) + "." : "";
        if (mode.equals("inexact")) return "Exact alarms are blocked, so alerts may be late. Allow Alarms & reminders for Local Weather in Settings." + nx;
        return "Prayer alarms set (" + dp.getInt("n", 0) + " scheduled)." + nx;
    }
}
