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

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/**
 * v3.11: plays the bundled station-pass sound on the ALARM stream.
 *
 * The same proven path the adhan uses: a foreground service raises the alarm volume to maximum for
 * the playback and puts it back afterwards, in every ringer mode, so the sound is heard with the
 * phone on silent or on vibrate. The sound loops until he dismisses it, with a five-minute cap so a
 * forgotten screen cannot ring for ever.
 */
public class IssPlayService extends Service {

    static final String STOP = IssPass.STOP;
    /** v3.18: the pass sound lasts five seconds and then stops on its own. */
    static final long SOUND_MS = 5000L;
    MediaPlayer mp;
    AudioManager am;
    AudioFocusRequest fr;
    final Handler h = new Handler(Looper.getMainLooper());
    long startedAt;
    final Runnable stopSound = new Runnable() { public void run() { cutSound(); } };
    final Runnable safety = new Runnable() { public void run() { finish(); } };

    /** The bundled sound, resolved by name so a build without it still compiles and runs. */
    static Uri sound(Context c) {
        try {
            int id = c.getResources().getIdentifier("iss_pass", "raw", c.getPackageName());
            if (id != 0) return Uri.parse("android.resource://" + c.getPackageName() + "/" + id);
        } catch (Throwable ignore) {}
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && STOP.equals(i.getAction())) { finish(); return START_NOT_STICKY; }
        try {
            Notification n = IssPass.build(this);
            if (Build.VERSION.SDK_INT >= 29) startForeground(IssPass.NID, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(IssPass.NID, n);
        } catch (Throwable e) {
            try { android.util.Log.e("IssPass", "foreground setup failed", e); } catch (Throwable ignore) {}
            stopSelf();
            return START_NOT_STICKY;
        }
        if (mp != null) return START_NOT_STICKY;
        try { play(); } catch (Throwable e) {
            try { android.util.Log.e("IssPass", "playback failed", e); } catch (Throwable ignore) {}
            finish();
        }
        return START_NOT_STICKY;
    }

    void play() throws Exception {
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        restoreVolume();
        SharedPreferences sp = getSharedPreferences("azanvol", 0);
        int cur = am.getStreamVolume(AudioManager.STREAM_ALARM), max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        boolean muted = Build.VERSION.SDK_INT >= 23 && am.isStreamMute(AudioManager.STREAM_ALARM);
        if (muted || cur < max) {
            sp.edit().putInt("prev", cur).putBoolean("muted", muted).putBoolean("pending", true).commit();
            try { if (muted) am.adjustStreamVolume(AudioManager.STREAM_ALARM, AudioManager.ADJUST_UNMUTE, 0); } catch (Throwable ignore) {}
            try { am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0); } catch (Throwable ignore) {}
        }
        AudioAttributes aa = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        try {
            fr = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(aa).build();
            am.requestAudioFocus(fr);
        } catch (Throwable ignore) {}
        Uri src = sound(this);
        if (src == null) throw new IllegalStateException("no pass sound");
        mp = new MediaPlayer();
        mp.setAudioAttributes(aa);
        mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
        mp.setDataSource(this, src);
        mp.setVolume(1f, 1f);
        mp.setLooping(false);            // v3.18: one pass of the sound, cut at five seconds
        mp.setOnErrorListener((m, what, extra) -> { finish(); return true; });
        mp.prepare();
        mp.start();
        startedAt = android.os.SystemClock.elapsedRealtime();
        h.postDelayed(stopSound, SOUND_MS);
        h.postDelayed(safety, 5 * 60000L);
    }

    /**
     * v3.18: five seconds, then silence. The sound is cut at the deadline to the millisecond and the
     * player is released; the notification stays, re-posted as a normal one so it can be swiped away,
     * and the foreground service ends instead of holding the phone awake with nothing to play.
     */
    void cutSound() {
        long late = android.os.SystemClock.elapsedRealtime() - startedAt;
        if (late < SOUND_MS - 20) { h.postDelayed(stopSound, SOUND_MS - late); return; }
        try { if (mp != null) { try { mp.stop(); } catch (Throwable ignore) {} mp.release(); mp = null; } } catch (Throwable ignore) {}
        try { if (fr != null && am != null) am.abandonAudioFocusRequest(fr); } catch (Throwable ignore) {}
        fr = null;
        restoreVolume();
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.notify(IssPass.NID, IssPass.build(this, false));
        } catch (Throwable ignore) {}
        try { stopForeground(Service.STOP_FOREGROUND_DETACH); } catch (Throwable ignore) {}
        h.removeCallbacks(safety);
        stopSelf();
    }

    void restoreVolume() {
        try {
            SharedPreferences sp = getSharedPreferences("azanvol", 0);
            if (!sp.getBoolean("pending", false)) return;
            if (am == null) am = (AudioManager) getSystemService(AUDIO_SERVICE);
            try { am.setStreamVolume(AudioManager.STREAM_ALARM, sp.getInt("prev", 0), 0); } catch (Throwable ignore) {}
            try { if (sp.getBoolean("muted", false)) am.adjustStreamVolume(AudioManager.STREAM_ALARM, AudioManager.ADJUST_MUTE, 0); } catch (Throwable ignore) {}
            sp.edit().putBoolean("pending", false).commit();
        } catch (Throwable ignore) {}
    }

    boolean finishing;

    void finish() {
        if (finishing) return;
        finishing = true;
        h.removeCallbacks(safety);
        try { if (mp != null) { try { mp.stop(); } catch (Throwable ignore) {} mp.release(); mp = null; } } catch (Throwable ignore) {}
        try { if (fr != null && am != null) am.abandonAudioFocusRequest(fr); } catch (Throwable ignore) {}
        restoreVolume();
        try { stopForeground(Service.STOP_FOREGROUND_REMOVE); } catch (Throwable ignore) {}
        stopSelf();
    }

    @Override public void onDestroy() {
        try { if (mp != null) { mp.release(); mp = null; } } catch (Throwable ignore) {}
        restoreVolume();
        super.onDestroy();
    }
}
