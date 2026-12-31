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

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;

/** Plays the Azan on the ALARM stream. v2.47: in every ringer mode the alarm volume is raised to max for the playback
 *  and the user's level (and mute state) is put back afterwards, including when Stop is pressed; a stored "pending"
 *  flag restores it on the next start after a crash or kill. Ringer mode itself is never touched. */
public class AzanPlayService extends Service {
    static final String STOP = "com.tahsinbakr.weather.AZAN_STOP";
    MediaPlayer mp; AudioManager am; AudioFocusRequest fr;
    final Handler h = new Handler(Looper.getMainLooper());
    final Runnable safety = this::finish;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && STOP.equals(i.getAction())) { finish(); return START_NOT_STICKY; }
        int idx = i == null ? -1 : i.getIntExtra("idx", -1), min = i == null ? -1 : i.getIntExtra("min", -1);
        try {
            Notification n = Azan.build(this, idx, min, Azan.QCH, true);
            int nid = 9000 + Math.max(0, idx);
            if (Build.VERSION.SDK_INT >= 29) startForeground(nid, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(nid, n);
        } catch (Exception e) {
            try { Azan.notifyError(this, idx, min, "Foreground setup", e); }
            finally { stopSelf(); }
            return START_NOT_STICKY;
        }
        if (mp != null) return START_NOT_STICKY;
        try { play(idx, min); }
        catch (Exception e) { fail(idx, min, "Playback setup/start", e); }
        return START_NOT_STICKY;
    }

    void fail(int idx, int min, String step, Exception e) {
        finish();
        Azan.notifyError(this, idx, min, step, e);
    }

    void play(int idx, int min) throws Exception {
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        restoreVolume(); // in case an earlier run was killed before it could restore
        SharedPreferences sp = getSharedPreferences("azanvol", 0);
        int cur = am.getStreamVolume(AudioManager.STREAM_ALARM), max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        boolean muted = Build.VERSION.SDK_INT >= 23 && am.isStreamMute(AudioManager.STREAM_ALARM);
        if (muted || cur < max) { // v2.47: maximum volume in every ringer mode, put back afterwards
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
        // v3.01: the sound comes from AzanSound, so the same code plays the bundled file when
        // it is part of the build and the phone's alarm tone when it is not. Attributes are set
        // before prepare, exactly like the create() call this replaces.
        android.net.Uri src = AzanSound.uri(this);
        if (src == null) throw new IllegalStateException("no azan sound and no system alarm tone");
        mp = new MediaPlayer();
        mp.setAudioAttributes(aa);
        mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
        mp.setDataSource(this, src);
        mp.setVolume(1f, 1f);
        mp.setOnCompletionListener(m -> finish());
        mp.setOnErrorListener((m, what, extra) -> {
            fail(idx, min, "Playback", new IllegalStateException("MediaPlayer error " + what + ", extra " + extra));
            return true;
        });
        mp.prepare();
        mp.start();
        h.postDelayed(safety, Math.max(60000, mp.getDuration() + 15000));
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
        if (finishing) return; finishing = true;
        h.removeCallbacks(safety);
        try { if (mp != null) { try { mp.stop(); } catch (Throwable ignore) {} mp.release(); mp = null; } } catch (Throwable ignore) {}
        try { if (fr != null && am != null) am.abandonAudioFocusRequest(fr); } catch (Throwable ignore) {}
        restoreVolume();
        try { stopForeground(Service.STOP_FOREGROUND_DETACH); } catch (Throwable ignore) {}
        stopSelf();
    }

    @Override public void onDestroy() {
        try { if (mp != null) { mp.release(); mp = null; } } catch (Throwable ignore) {}
        restoreVolume();
        super.onDestroy();
    }
}
