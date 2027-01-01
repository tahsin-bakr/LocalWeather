package shots;

import android.app.AlarmManager;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.os.PowerManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.tahsinbakr.weather.IssActivity;
import com.tahsinbakr.weather.MainActivity;
import com.tahsinbakr.weather.Store;
import com.tahsinbakr.weather.Wx;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.time.Duration;

import static org.robolectric.Shadows.shadowOf;

/**
 * Renders the real activities with the real Android framework at a Samsung A51's exact pixel size
 * (1080 x 2400, 411dp wide, 420dpi) and writes PNGs, so the layout can be looked at before it ships.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ShotsTest {

    static int W = 1080, H = 2400;
    static final File OUT = new File("/tmp/shots");

    // ---------------------------------------------------------------- helpers

    static Object field(Object o, String name) throws Exception {
        Class<?> c = o.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (NoSuchFieldException e) { c = c.getSuperclass(); }
        }
        return null;
    }

    static void callShadow(Object shadow, String method, Object arg) {
        try {
            Class<?> t = arg instanceof Boolean ? boolean.class : arg.getClass();
            shadow.getClass().getMethod(method, t).invoke(shadow, arg);
        } catch (Throwable ignore) {}
    }

    static void idleFor(long ms) {
        ShadowLooper sl = shadowOf(Looper.getMainLooper());
        sl.idleFor(Duration.ofMillis(ms));
    }

    static void setSize(int w, int h) { W = w; H = h; }

    static void layout(View decor) {
        decor.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                      View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, W, H);
    }

    static void save(View decor, String name) throws Exception {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        decor.draw(c);
        OUT.mkdirs();
        File f = new File(OUT, name);
        FileOutputStream o = new FileOutputStream(f);
        b.compress(Bitmap.CompressFormat.PNG, 100, o);
        o.close();
        System.out.println("wrote " + f + " " + f.length() + " bytes");
    }

    static String texts(View v) {
        StringBuilder b = new StringBuilder();
        if (v instanceof TextView) b.append(((TextView) v).getText()).append('\n');
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) b.append(texts(g.getChildAt(i)));
        }
        return b.toString();
    }

    static void prepare(Application app) throws Exception {
        shadowOf(app).grantPermissions("android.permission.POST_NOTIFICATIONS",
                "android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION");
        callShadow(shadowOf((AlarmManager) app.getSystemService(Context.ALARM_SERVICE)), "setCanScheduleExactAlarms", Boolean.TRUE);
        callShadow(shadowOf((PowerManager) app.getSystemService(Context.POWER_SERVICE)), "setIsIgnoringBatteryOptimizations", Boolean.TRUE);

        SharedPreferences sp = app.getSharedPreferences("wx", 0);
        sp.edit()
          .putInt("setupVc", 121)      // the setup sheet has been seen for this version
          .putInt("guideVc", 121)      // and so has the first-run tour
          .putBoolean("askedLoc", true)
          .putBoolean("notifAsked", true)
          .putBoolean("azanOn", true)
          .apply();

        // a real Open-Meteo forecast for the place the app shows by default (Cairo), cached exactly
        // where the app reads it, so the screen is the real thing and not a placeholder
        Store store = new Store(app);
        Wx.Place p = store.current();
        String raw = Wx.fetchRaw(p);
        sp.edit().putString("c_" + p.key(), raw).putLong("t_" + p.key(), System.currentTimeMillis()).apply();
        System.out.println("cached forecast for " + p.name + " (" + raw.length() + " bytes)");
        try {
            String aq = Wx.fetchAqRaw(p);
            sp.edit().putString("a_" + p.key(), aq).apply();
            System.out.println("cached air quality (" + aq.length() + " bytes)");
        } catch (Throwable t) { System.out.println("air quality fetch failed: " + t); }
    }

    // ---------------------------------------------------------------- shots

    @Test public void homeScreen() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        prepare(app);
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = ctl.get();
        idleFor(1200);
        View decor = a.getWindow().getDecorView();
        layout(decor);
        idleFor(200);
        save(decor, "home-top.png");

        ScrollView sv = (ScrollView) field(a, "scroll");
        LinearLayout content = (LinearLayout) field(a, "content");
        int y = -1, sunTop = -1;
        for (int i = 0; i < content.getChildCount(); i++) {
            View c = content.getChildAt(i);
            String t = texts(c);
            if (t.contains("SPACE STATION")) y = c.getTop();
            if (t.startsWith("SUN\n")) sunTop = c.getTop();
        }
        System.out.println("station card top = " + y + ", sun card top = " + sunTop);
        if (y >= 0 && sv != null) {
            sv.scrollTo(0, Math.max(0, (sunTop >= 0 ? sunTop : y) - 140));
            layout(decor);
            idleFor(200);
            save(decor, "home-station-card.png");
        }
    }

    @Test public void issScreen() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        prepare(app);
        ActivityController<IssActivity> ctl = Robolectric.buildActivity(IssActivity.class).setup();
        IssActivity a = ctl.get();
        boolean got = false;
        for (int i = 0; i < 60 && !got; i++) {
            Thread.sleep(250);
            idleFor(300);
            got = field(a, "fix") != null;
        }
        System.out.println("live fix: " + got);
        Object map = field(a, "map");
        boolean track = false;
        for (int i = 0; i < 40 && !track; i++) {
            Thread.sleep(250);
            idleFor(300);
            track = map != null && field(map, "track") != null;
        }
        System.out.println("ground track: " + track);
        View decor = a.getWindow().getDecorView();
        layout(decor);
        idleFor(200);
        save(decor, "iss-screen.png");
    }

    /** The map with no fix at all, and after a failure: it must still draw the world and say so. */
    @Test public void mapWaitingState() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        com.tahsinbakr.weather.IssMap m = new com.tahsinbakr.weather.IssMap(app);
        m.measure(View.MeasureSpec.makeMeasureSpec(1024, View.MeasureSpec.EXACTLY),
                  View.MeasureSpec.makeMeasureSpec(553, View.MeasureSpec.EXACTLY));
        m.layout(0, 0, 1024, 553);
        Bitmap b = Bitmap.createBitmap(1024, 553, Bitmap.Config.ARGB_8888);
        m.draw(new Canvas(b));
        OUT.mkdirs();
        FileOutputStream o = new FileOutputStream(new File(OUT, "map-waiting.png"));
        b.compress(Bitmap.CompressFormat.PNG, 100, o);
        o.close();
        System.out.println("wrote map-waiting.png");
    }

    /** The four sky states of the ISS screen, driven by real sub-solar data and synthetic positions. */
    @Test public void issStates() throws Exception {
        setSize(1080, 2400);
        Application app = RuntimeEnvironment.getApplication();
        prepare(app);
        ActivityController<IssActivity> ctl = Robolectric.buildActivity(IssActivity.class).setup();
        IssActivity a = ctl.get();
        boolean got = false;
        for (int i = 0; i < 60 && !got; i++) { Thread.sleep(250); idleFor(300); got = field(a, "fix") != null; }
        Object map = field(a, "map");
        for (int i = 0; i < 40; i++) { Thread.sleep(250); idleFor(300); if (map != null && field(map, "track") != null) break; }
        com.tahsinbakr.weather.Iss.Fix live = (com.tahsinbakr.weather.Iss.Fix) field(a, "fix");
        double sunLat, sunLon;
        if (live != null) { sunLat = live.solarLat; sunLon = live.solarLon; }
        else {
            // no live fix this run: work the sub-solar point out from the clock instead
            java.util.Calendar c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
            int doy = c.get(java.util.Calendar.DAY_OF_YEAR);
            sunLat = -23.44 * Math.cos(2 * Math.PI * (doy + 10) / 365.0);
            double utcH = c.get(java.util.Calendar.HOUR_OF_DAY) + c.get(java.util.Calendar.MINUTE) / 60.0;
            sunLon = ((12 - utcH) * 15 + 540) % 360 - 180;
        }
        System.out.println("live fix for the states: " + got + " solar " + sunLat + "," + sunLon);
        ctl.pause();          // stop the 2 s refresh so each synthetic position stays on screen
        idleFor(300);
        double slat = sunLat, slon = sunLon;
        java.lang.reflect.Method apply = IssActivity.class.getDeclaredMethod("apply", com.tahsinbakr.weather.Iss.Fix.class);
        apply.setAccessible(true);
        String[] names = {"day", "night", "dawn", "dusk"};
        for (String name : names) {
            com.tahsinbakr.weather.Iss.Fix f = new com.tahsinbakr.weather.Iss.Fix();
            if (name.equals("day")) { f.lat = slat; f.lon = slon; }
            else if (name.equals("night")) { f.lat = -slat; f.lon = ((slon + 180 + 540) % 360) - 180; }
            else if (name.equals("dawn")) { f.lat = 12.0; f.lon = ((slon - 90 + 540) % 360) - 180; }
            else { f.lat = 12.0; f.lon = ((slon + 90 + 540) % 360) - 180; }
            f.altKm = 428; f.velKmh = 27550; f.footprintKm = 4540;
            f.solarLat = slat; f.solarLon = slon;
            f.visibility = "daylight";
            f.ts = System.currentTimeMillis() / 1000;
            apply.invoke(a, f);
            if (map != null) {
                java.lang.reflect.Method st = map.getClass().getDeclaredMethod("setTrack", java.util.List.class);
                st.setAccessible(true);
                st.invoke(map, (Object) null);
            }
            idleFor(2600);
            View decor = a.getWindow().getDecorView();
            layout(decor);
            idleFor(150);
            save(decor, "iss-" + name + ".png");
            System.out.println("state " + name + " -> " + texts(decor).replace('\n', ' ').substring(0, Math.min(400, texts(decor).length())));
        }
    }

    /** A second screen ratio: 360 x 800 dp at 2x, a smaller 18:9 phone. */
    @Test @Config(sdk = 34, qualifiers = "w360dp-h800dp-xhdpi") public void secondRatio() throws Exception {
        setSize(720, 1600);
        Application app = RuntimeEnvironment.getApplication();
        prepare(app);
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = ctl.get();
        idleFor(1200);
        View decor = a.getWindow().getDecorView();
        layout(decor);
        idleFor(200);
        ScrollView sv = (ScrollView) field(a, "scroll");
        LinearLayout content = (LinearLayout) field(a, "content");
        int sunTop = -1;
        for (int i = 0; i < content.getChildCount(); i++) {
            View c = content.getChildAt(i);
            if (texts(c).startsWith("SUN\n")) { sunTop = c.getTop(); break; }
        }
        if (sunTop >= 0 && sv != null) { sv.scrollTo(0, Math.max(0, sunTop - 100)); layout(decor); idleFor(200); }
        save(decor, "small-home-card.png");

        ActivityController<IssActivity> ictl = Robolectric.buildActivity(IssActivity.class).setup();
        IssActivity b = ictl.get();
        boolean got = false;
        for (int i = 0; i < 60 && !got; i++) { Thread.sleep(250); idleFor(300); got = field(b, "fix") != null; }
        View d2 = b.getWindow().getDecorView();
        layout(d2);
        idleFor(200);
        save(d2, "small-iss.png");
    }
}
