package tests.flywinter;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Signed-out UI fixture for a disposable, radio-isolated Android emulator only. */
public final class WinterSmoke extends Instrumentation {
    private Activity intro;
    private FrameLayout host;
    private View overlay;
    private TextView note;
    private Method setLiteThreshold;
    private Field liteApplied;
    private int originalLiteThreshold;
    private boolean restoreThreshold;
    private Throwable failure;

    private Class<?> type(String name) throws ClassNotFoundException {
        return getTargetContext().getClassLoader().loadClass(name);
    }

    private interface Step {
        void run() throws Exception;
    }

    private void ui(Step step) throws Throwable {
        failure = null;
        runOnMainSync(() -> {
            try { step.run(); } catch (Throwable problem) { failure = problem; }
        });
        if (failure != null) throw failure;
    }

    private void shell(String cmd) throws Exception {
        try (InputStream stdout = new ParcelFileDescriptor.AutoCloseInputStream(
                getUiAutomation().executeShellCommand(cmd))) {
            byte[] buf = new byte[256];
            while (stdout.read(buf) != -1) { /* bounded command response */ }
        }
    }

    private void expectState(final boolean system, final boolean app, String label) throws Throwable {
        final boolean[] good = {false};
        for (int attempt = 0; attempt < 32; attempt++) {
            ui(() -> {
                final PowerManager pm = (PowerManager) intro.getSystemService(Context.POWER_SERVICE);
                // Read observed state without forcing LiteMode to notify the view.
                final boolean appOn = liteApplied.getBoolean(null);
                final boolean paused = system || app;
                final String why = system && app ? "Android and FlyGram"
                        : system ? "Android Battery Saver" : "FlyGram power saving";
                good[0] = pm != null && pm.isPowerSaveMode() == system && appOn == app
                        && overlay.getWidth() > 0 && overlay.getHeight() > 0
                        && overlay.getVisibility() == (paused ? View.GONE : View.VISIBLE)
                        && note.getVisibility() == (paused ? View.VISIBLE : View.GONE)
                        && (!paused || note.getText().toString().contains(why));
            });
            if (good[0]) {
                sendStatus(0, note("winter-check: " + label));
                return;
            }
            SystemClock.sleep(150);
        }
        throw new AssertionError("No observed UI/overlay transition: " + label);
    }

    private Bundle note(String text) {
        Bundle b = new Bundle();
        b.putString("stream", text + "\n");
        return b;
    }

    private Activity openSignedOutHost() throws Throwable {
        final Application app = (Application) getTargetContext().getApplicationContext();
        final Activity[] found = {null};
        final CountDownLatch resumed = new CountDownLatch(1);
        final Application.ActivityLifecycleCallbacks listener = new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle state) { }
            @Override public void onActivityStarted(Activity a) { }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle state) { }
            @Override public void onActivityDestroyed(Activity a) { }
            @Override public void onActivityResumed(Activity a) {
                if ("org.telegram.ui.LaunchActivity".equals(a.getClass().getName())) {
                    found[0] = a;
                    resumed.countDown();
                }
            }
        };
        final Intent intent = new Intent().setClassName(getTargetContext(), "org.telegram.ui.LaunchActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        sendStatus(0, note("winter-check: launching signed-out host asynchronously"));
        ui(() -> {
            app.registerActivityLifecycleCallbacks(listener);
            try {
                app.startActivity(intent);
            } catch (RuntimeException failure) {
                app.unregisterActivityLifecycleCallbacks(listener);
                throw failure;
            }
        });
        try {
            if (!resumed.await(15, TimeUnit.SECONDS)) {
                throw new AssertionError("Signed-out host did not resume within 15 seconds");
            }
            return found[0];
        } finally {
            ui(() -> app.unregisterActivityLifecycleCallbacks(listener));
        }
    }

    private void assertNonemptyFrame() throws Throwable {
        ui(() -> {
            final Bitmap frame = Bitmap.createBitmap(overlay.getWidth(), overlay.getHeight(), Bitmap.Config.ARGB_8888);
            try {
                overlay.draw(new Canvas(frame));
                final int[] row = new int[frame.getWidth()];
                for (int y = 0; y < frame.getHeight(); y++) {
                    frame.getPixels(row, 0, row.length, 0, y, row.length, 1);
                    for (int pixel : row) if ((pixel >>> 24) > 0) return;
                }
                throw new AssertionError("No visible overlay pixels returned after both savers clear");
            } finally {
                frame.recycle();
            }
        });
    }

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        int code = Activity.RESULT_CANCELED;
        try {
            shell("dumpsys battery unplug");
            shell("cmd power set-mode 0");
            intro = openSignedOutHost();
            sendStatus(0, note("winter-check: signed-out host resumed"));
            ui(() -> {
                type("org.telegram.messenger.ApplicationLoader").getMethod("postInitApplication").invoke(null);
                Class<?> lite = type("org.telegram.messenger.LiteMode");
                setLiteThreshold = lite.getMethod("setPowerSaverLevel", int.class);
                liteApplied = lite.getDeclaredField("lastPowerSaverApplied");
                liteApplied.setAccessible(true);
                originalLiteThreshold = (Integer) lite.getMethod("getPowerSaverLevel").invoke(null);
                restoreThreshold = true;
                setLiteThreshold.invoke(null, 0);

                Class<?> snow = type("org.telegram.ui.FlySnow");
                Field key = snow.getDeclaredField("PREFS");
                key.setAccessible(true);
                SharedPreferences prefs = intro.getSharedPreferences((String) key.get(null), Context.MODE_PRIVATE);
                prefs.edit().putBoolean("enabled", true).putInt("density", 75).putBoolean("stars", true).commit();
                Constructor<?> overlayFactory = snow.getDeclaredConstructor(Context.class);
                overlayFactory.setAccessible(true);
                overlay = (View) overlayFactory.newInstance(intro);
                Class<?> status = type("org.telegram.ui.FlyWinterActivity$PowerStatusView");
                Constructor<?> banner = status.getDeclaredConstructor(Context.class, SharedPreferences.class, boolean.class);
                banner.setAccessible(true);
                note = (TextView) banner.newInstance(intro, prefs, false);
                host = new FrameLayout(intro);
                ViewGroup surface = intro.findViewById(android.R.id.content);
                surface.addView(host, -1, -1);
                host.addView(overlay, -1, -1);
                host.addView(note, -1, -2);
            });
            expectState(false, false, "snow and stars enabled");
            assertNonemptyFrame();
            shell("cmd power set-mode 1");
            expectState(true, false, "Android saver listener paused the overlay and showed the banner");
            ui(() -> setLiteThreshold.invoke(null, 100));
            expectState(true, true, "combined reasons shown");
            shell("cmd power set-mode 0");
            expectState(false, true, "FlyGram saver still blocks after Android saver stops");
            ui(() -> setLiteThreshold.invoke(null, 0));
            expectState(false, false, "observers resumed and withdrew the banner");
            assertNonemptyFrame();
            result = note("winter_emulator_ok=true");
            code = Activity.RESULT_OK;
        } catch (Throwable problem) {
            result = note(android.util.Log.getStackTraceString(problem));
        } finally {
            try {
                ui(() -> {
                    if (host != null && host.getParent() instanceof ViewGroup) {
                        ((ViewGroup) host.getParent()).removeView(host);
                    }
                    if (restoreThreshold) setLiteThreshold.invoke(null, originalLiteThreshold);
                });
                shell("cmd power set-mode 0");
                shell("dumpsys battery reset");
            } catch (Throwable ignored) { /* disposable emulator */ }
        }
        finish(code, result);
    }
}
