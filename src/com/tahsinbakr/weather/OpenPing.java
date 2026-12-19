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
 * v2.80: one anonymous "the app was opened" ping, and since v3.01 only when the user opts in.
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
    private static final String KEY_ON = "openPingOn";
    private static final boolean TEST_BUILD = false;

    private OpenPing() {}

    /**
     * v3.01: opt-in. Off unless the user turns it on from the line in the footer, so nothing
     * leaves the phone by default. Nothing else about the ping changes.
     */
    static boolean enabled(Context ctx) {
        try { return ctx.getSharedPreferences(PREFS, 0).getBoolean(KEY_ON, false); }
        catch (Throwable t) { return false; }
    }

    static void setEnabled(Context ctx, boolean on) {
        try { ctx.getSharedPreferences(PREFS, 0).edit().putBoolean(KEY_ON, on).apply(); }
        catch (Throwable t) {}
    }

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
        if (!enabled(app)) return;   // v3.01: opt-in, off by default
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
