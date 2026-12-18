package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;
import org.telegram.ui.ActionBar.Theme;
import java.util.Random;

/** Decorative layer. Never intercept gestures or participate in accessibility. */
final class FlySnow extends View implements SharedPreferences.OnSharedPreferenceChangeListener {
    static final String PREFS = "flygram_winter";
    private final SharedPreferences prefs;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final float[] x = new float[160], y = new float[160], depth = new float[160];
    private final float dp;
    private final float[] sway = new float[12];
    private long last;
    private float speed, wind, phase;
    private int count;

    FlySnow(Context context) {
        super(context);
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        dp = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
        for (int i = 0; i < depth.length; i++) depth[i] = .35f + .65f * random.nextFloat();
        reload();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        prefs.registerOnSharedPreferenceChangeListener(this);
        reload();
    }
    @Override protected void onDetachedFromWindow() {
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        for (int i = 0; i < x.length; i++) {
            x[i] = random.nextFloat() * w;
            y[i] = random.nextFloat() * h;
        }
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) { reload(); }
    private void reload() {
        count = Math.min(x.length, Math.round(prefs.getInt("density", 45) * 1.6f));
        speed = 12 + prefs.getInt("speed", 35) * 1.35f;
        wind = prefs.getBoolean("wind", true) ? (prefs.getInt("drift", 65) - 50) * 2.7f : 0;
        setVisibility(prefs.getBoolean("enabled", false) && count > 0 ? VISIBLE : GONE);
        invalidate();
    }
    @Override protected void onDraw(Canvas canvas) {
        if (!isShown() || getWindowVisibility() != VISIBLE || getWidth() == 0 || getHeight() == 0) return;
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(50L, now - last) / 1000f;
        last = now;
        phase += dt;
        float breeze = wind * (1 + .32f * (float)Math.sin(phase * 1.8f));
        for (int j = 0; j < sway.length; j++) sway[j] = 9 * (float)Math.sin(phase * (.4f + j * .05f) + j * 2.4f);
        paint.setColor(Theme.isCurrentThemeDark() ? 0xffe7f7ff : 0xff78b6df);
        for (int i = 0; i < count; i++) {
            float d = depth[i], radius = dp * (0.45f + 1.65f * d * d);
            y[i] += dt * dp * speed * d;
            x[i] += dt * dp * d * (breeze + sway[i % sway.length]);
            if (y[i] > getHeight() + radius) { y[i] = -radius; x[i] = random.nextFloat() * getWidth(); }
            if (x[i] > getWidth() + radius) x[i] = -radius;
            if (x[i] < -radius) x[i] = getWidth() + radius;
            paint.setAlpha((int)(145 * d));
            canvas.drawCircle(x[i], y[i], radius, paint);
        }
        postInvalidateOnAnimation();
    }
}
