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
