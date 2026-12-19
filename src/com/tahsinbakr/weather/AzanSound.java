package com.tahsinbakr.weather;

import android.content.Context;
import android.media.RingtoneManager;
import android.net.Uri;

/**
 * v3.01: the azan sound. The bundled res/raw/azan.mp3 is used when it is part of the build;
 * when it is not, the phone's own alarm tone is used instead. Resolved by resource name so the
 * source compiles either way, which lets a distribution leave the audio file out.
 */
final class AzanSound {

    private AzanSound() {}

    static int rawId(Context c) {
        try { return c.getResources().getIdentifier("azan", "raw", c.getPackageName()); }
        catch (Throwable t) { return 0; }
    }

    static Uri uri(Context c) {
        int id = rawId(c);
        if (id != 0) return Uri.parse("android.resource://" + c.getPackageName() + "/" + id);
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
    }
}
