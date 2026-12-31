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
import android.content.SharedPreferences;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * v3.09: one anonymous "the app was opened" count a day, with no switch and no visible line.
 *
 * It sends nothing about the person or the phone: no advertising id, no android
 * id, no model, no location, no install id, no cookie, no user agent of our own.
 * The only thing that leaves the device is the request itself, and the only
 * thing the site keeps is a count.
 *
 * Rules it follows, in order of importance:
 *  - it never blocks the first screen: everything happens on a daemon thread
 *    that is started after the screen is built;
 *  - it never crashes and never logs: every failure, including no network at
 *    all, ends in a silent catch;
 *  - at most one ping per launch, and at most one per local day per install.
 *    The day is remembered on the device and is never sent, so repeated opens
 *    on the same day cannot inflate the number, and no identifier is needed to
 *    deduplicate.
 *
 * TEST_BUILD is the single difference between the test build and the shipped
 * one: the test build's ping is tagged so the site counts it in its own bucket
 * and the real number is untouched.
 */
final class OpenPing {

    private static final String ENDPOINT = "https://local-weather-bhl.pages.dev/api/open";
    private static final String PREFS = "wx";
    private static final String KEY_DAY = "openPingDay";
    private static final boolean TEST_BUILD = false;

    private OpenPing() {}

    /** Fire and forget. Safe to call from onCreate; returns immediately. */
    static void maybePing(final Context ctx) {
        if (ctx == null) return;
        final Context app;
        try {
            app = ctx.getApplicationContext();
        } catch (Throwable t) {
            return;
        }
        if (app == null) return;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    SharedPreferences sp = app.getSharedPreferences(PREFS, 0);
                    String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                    if (today.equals(sp.getString(KEY_DAY, ""))) return;
                    // Remembered before the request: a slow or dead network must
                    // never turn into a second attempt on the same day.
                    sp.edit().putString(KEY_DAY, today).apply();
                    post();
                } catch (Throwable ignore) {
                    // offline, refused, bad clock, anything: silent by design.
                }
            }
        }, "open-ping");
        t.setDaemon(true);
        try {
            t.start();
        } catch (Throwable ignore) {}
    }

    private static void post() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(ENDPOINT).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setUseCaches(false);
            c.setRequestMethod("POST");
            c.setRequestProperty("x-lw-app", TEST_BUILD ? "1-test" : "1");
            c.setRequestProperty("content-type", "text/plain; charset=utf-8");
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(0);
            OutputStream out = c.getOutputStream();
            out.close();
            c.getResponseCode();   // drained so the connection closes cleanly
        } catch (Throwable ignore) {
            // silent: a failed ping must never be visible to the user.
        } finally {
            try {
                if (c != null) c.disconnect();
            } catch (Throwable ignore) {}
        }
    }
}
