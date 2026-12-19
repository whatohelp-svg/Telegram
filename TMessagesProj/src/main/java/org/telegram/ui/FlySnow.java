package org.telegram.ui;

import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.os.PowerManager;
import android.view.Choreographer;
import android.view.Display;
import android.view.ViewTreeObserver;
import androidx.core.content.ContextCompat;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import org.telegram.ui.ActionBar.Theme;
import java.util.Random;

/** Decorative layer. Never intercept gestures or participate in accessibility. */
final class FlySnow extends View implements SharedPreferences.OnSharedPreferenceChangeListener {
    static final String PREFS = "flygram_winter";
    private final SharedPreferences prefs;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final float[] x = new float[202], y = new float[202], depth = new float[202];
    private final float dp;
    private final float[] sway = new float[12];
    private long lastDrawNanos, displayCheckedNanos;
    private boolean framePosted, lowPerformance;
    private int frameRatePreference;
    private float displayHz = 60;
    private final FlyWinterFrameRate.Pacer framePacer = new FlyWinterFrameRate.Pacer();
    private final Choreographer.FrameCallback animationFrame = this::onAnimationFrame;
    private float speed, wind, phase;
    private int count;
    private int chatEffect = -1;
    private long chatOwner;
    private long chatId;
    private boolean snow, aurora, stars, active, receiverRegistered;
    private final PowerManager powerManager;
    private final Paint glow = new Paint();
    private LinearGradient green, violet;
    private final ViewTreeObserver.OnGlobalLayoutListener updateChat = this::updateChat;
    private final Utilities.Callback<Boolean> saverListener = value -> updateVisibility();
    private final BroadcastReceiver powerMode = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            updateVisibility();
        }
    };

    static int readFrameRatePreference(SharedPreferences prefs) {
        try {
            return FlyWinterFrameRate.sanitize(prefs.getInt(FlyWinterFrameRate.PREF_KEY, FlyWinterFrameRate.AUTO));
        } catch (ClassCastException ignored) {
            return FlyWinterFrameRate.AUTO;
        }
    }

    static String chatKey(long owner, long dialogId) {
        return "chat_effect_" + owner + "_" + dialogId;
    }

    FlySnow(Context context) {
        super(context);
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        powerManager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        dp = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
        for (int i = 0; i < depth.length; i++) depth[i] = .35f + .65f * random.nextFloat();
        reload();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        prefs.registerOnSharedPreferenceChangeListener(this);
        getViewTreeObserver().addOnGlobalLayoutListener(updateChat);
        LiteMode.addOnPowerSaverAppliedListener(saverListener);
        ContextCompat.registerReceiver(getContext(), powerMode, new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED);
        receiverRegistered = true;
        updateChat();
        reload();
    }
    @Override protected void onDetachedFromWindow() {
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        if (getViewTreeObserver().isAlive()) getViewTreeObserver().removeOnGlobalLayoutListener(updateChat);
        LiteMode.removeOnPowerSaverAppliedListener(saverListener);
        if (receiverRegistered) {
            getContext().unregisterReceiver(powerMode);
            receiverRegistered = false;
        }
        stopAnimation();
        super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (h > 0) {
            green = new LinearGradient(0, 0, 0, h * .64f, new int[]{0x004CF7C2, 0x554CF7C2, 0x004CF7C2}, null, Shader.TileMode.CLAMP);
            violet = new LinearGradient(0, 0, 0, h * .66f, new int[]{0x009C65FF, 0x489C65FF, 0x009C65FF}, null, Shader.TileMode.CLAMP);
        }
        for (int i = 0; i < x.length; i++) {
            x[i] = random.nextFloat() * w;
            y[i] = random.nextFloat() * h;
        }
        updateAnimation();
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) { reload(); }
    private void updateChat() {
        BaseFragment fragment = LaunchActivity.getLastFragment();
        ChatActivity chat = fragment instanceof ChatActivity && fragment.getParentActivity() == getContext()
            ? (ChatActivity) fragment : null;
        long owner = chat == null ? 0 : UserConfig.getInstance(chat.getCurrentAccount()).getClientUserId();
        long id = chat == null ? 0 : chat.getDialogId();
        if (chatOwner != owner || chatId != id) {
            chatOwner = owner;
            chatId = id;
            reload();
        }
    }

    private void reload() {
        chatEffect = chatOwner == 0 || chatId == 0 ? -1 : prefs.getInt(chatKey(chatOwner, chatId), -1);
        boolean useGlobal = chatEffect < 0 || chatEffect > 3;
        snow = useGlobal ? prefs.getBoolean("enabled", false) : chatEffect == 1;
        aurora = useGlobal ? prefs.getBoolean("aurora", false) : chatEffect == 2;
        stars = useGlobal ? prefs.getBoolean("stars", false) : chatEffect == 3;
        frameRatePreference = readFrameRatePreference(prefs);
        lowPerformance = SharedConfig.getDevicePerformanceClass() == SharedConfig.PERFORMANCE_CLASS_LOW;
        int cap = lowPerformance ? 60 : 160;
        count = Math.max(0, Math.min(cap, Math.round(prefs.getInt("density", 45) * 1.6f)));
        if (!useGlobal && snow && count == 0) count = Math.min(cap, 72);
        speed = 12 + prefs.getInt("speed", 35) * 1.35f;
        wind = prefs.getBoolean("wind", true) ? (prefs.getInt("drift", 65) - 50) * 2.7f : 0;
        lastDrawNanos = 0;
        updateVisibility();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (prefs != null) updateVisibility();
    }

    static int readPowerBlockers(PowerManager powerManager) {
        return FlyWinterPowerPolicy.blockers(powerManager != null && powerManager.isPowerSaveMode(),
                LiteMode.isPowerSaverApplied());
    }

    private void updateVisibility() {
        final boolean hasEffect = FlyWinterPowerPolicy.hasEffect(snow, count, aurora, stars);
        final int blockers = hasEffect ? readPowerBlockers(powerManager) : FlyWinterPowerPolicy.NONE;
        active = FlyWinterPowerPolicy.shouldAnimate(hasEffect, blockers);
        int visibility = active ? VISIBLE : GONE;
        if (getVisibility() != visibility) setVisibility(visibility);
        updateAnimation();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (prefs != null) updateAnimation();
    }

    private boolean canAnimate() {
        return active && isAttachedToWindow() && isShown() && getWindowVisibility() == VISIBLE
            && getWidth() > 0 && getHeight() > 0;
    }

    private void updateAnimation() {
        if (!canAnimate()) {
            stopAnimation();
        } else if (!framePosted) {
            invalidate();
            postAnimationFrame();
        }
    }

    private void postAnimationFrame() {
        framePosted = true;
        Choreographer.getInstance().postFrameCallback(animationFrame);
    }

    private void stopAnimation() {
        if (framePosted) {
            Choreographer.getInstance().removeFrameCallback(animationFrame);
            framePosted = false;
        }
        lastDrawNanos = 0;
        displayCheckedNanos = 0;
        framePacer.reset();
    }

    private void onAnimationFrame(long frameTimeNanos) {
        framePosted = false;
        if (!canAnimate()) {
            stopAnimation();
            return;
        }
        // Read the current panel mode periodically so variable refresh, rotation, and
        // external display changes are reflected without polling display state on every vsync.
        if (displayCheckedNanos == 0 || frameTimeNanos - displayCheckedNanos >= 1_000_000_000L) {
            Display display = getDisplay();
            displayHz = display == null ? 60 : display.getRefreshRate();
            displayCheckedNanos = frameTimeNanos;
        }
        float target = FlyWinterFrameRate.target(frameRatePreference, displayHz,
                lowPerformance || !isHardwareAccelerated());
        if (framePacer.shouldDraw(frameTimeNanos, target)) invalidate();
        postAnimationFrame();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!canAnimate()) return;
        long now = System.nanoTime();
        float dt = lastDrawNanos == 0 ? 0 : Math.min(100_000_000L, now - lastDrawNanos) / 1_000_000_000f;
        lastDrawNanos = now;
        phase += dt;
        if (aurora && green != null) drawAurora(canvas);
        if (stars) drawStars(canvas);
        if (snow) drawSnow(canvas, dt);
    }

    private void drawAurora(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        int save = canvas.save();
        canvas.translate(0, -.18f * h);
        canvas.rotate(10 + 4 * (float) Math.sin(phase * .45f), w * .5f, h * .2f);
        glow.setShader(green);
        canvas.drawRect(-w * .4f, 0, w * 1.4f, h * .64f, glow);
        canvas.rotate(-22, w * .5f, h * .2f);
        glow.setShader(violet);
        canvas.drawRect(-w * .4f, 0, w * 1.4f, h * .66f, glow);
        canvas.restoreToCount(save);
    }

    private void drawStars(Canvas canvas) {
        paint.setColor(Theme.isCurrentThemeDark() ? 0xfff1f4ff : 0xff6e8cbf);
        for (int i = 0; i < 42; i++) {
            float wave = .65f + .35f * (float) Math.sin(phase * (1 + depth[i]) + i);
            paint.setAlpha((int) (200 * wave * depth[i]));
            canvas.drawCircle(x[i], y[i], dp * (.55f + 1.25f * depth[i]), paint);
        }
    }

    private void drawSnow(Canvas canvas, float dt) {
        float breeze = wind * (1 + .32f * (float)Math.sin(phase * 1.8f));
        for (int j = 0; j < sway.length; j++) sway[j] = 9 * (float)Math.sin(phase * (.4f + j * .05f) + j * 2.4f);
        paint.setColor(Theme.isCurrentThemeDark() ? 0xffe7f7ff : 0xff78b6df);
        for (int i = 42; i < count + 42; i++) {
            float d = depth[i], radius = dp * (0.45f + 1.65f * d * d);
            y[i] += dt * dp * speed * d;
            x[i] += dt * dp * d * (breeze + sway[i % sway.length]);
            if (y[i] > getHeight() + radius) { y[i] = -radius; x[i] = random.nextFloat() * getWidth(); }
            if (x[i] > getWidth() + radius) x[i] = -radius;
            if (x[i] < -radius) x[i] = getWidth() + radius;
            paint.setAlpha((int)(145 * d));
            canvas.drawCircle(x[i], y[i], radius, paint);
        }
    }
}
