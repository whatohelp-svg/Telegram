package org.telegram.ui;

import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.os.PowerManager;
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
    private final float[] x = new float[202], y = new float[202], depth = new float[202];
    private final float dp;
    private final float[] sway = new float[12];
    private long last;
    private int frameLimit;
    private final Runnable nextFrame = () -> {
        if (activeForFrame()) invalidate();
    };
    private boolean activeForFrame() {
        return active && isShown() && getWindowVisibility()==VISIBLE;
    }
    static int fps(SharedPreferences prefs) {
        int v = prefs.getInt("fps", 30);
        return v==60 || v==90 || v==120 ? v : 30;
    }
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
        last = 0;
        removeCallbacks(nextFrame);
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
        frameLimit = fps(prefs);
        if (FlyTestRoom.available() && FlyTestActivity.previewTrades) chatEffect = prefs.getInt("test_chat",-1);
        boolean useGlobal = chatEffect < 0 || chatEffect > 3;
        snow = useGlobal ? prefs.getBoolean("enabled", false) : chatEffect == 1;
        aurora = useGlobal ? prefs.getBoolean("aurora", false) : chatEffect == 2;
        stars = useGlobal ? prefs.getBoolean("stars", false) : chatEffect == 3;
        int cap = SharedConfig.getDevicePerformanceClass() == SharedConfig.PERFORMANCE_CLASS_LOW ? 60 : 160;
        count = Math.max(0, Math.min(cap, Math.round(prefs.getInt("density", 45) * 1.6f)));
        if (!useGlobal && snow && count == 0) count = Math.min(cap, 72);
        speed = 12 + prefs.getInt("speed", 35) * 1.35f;
        wind = prefs.getBoolean("wind", true) ? (prefs.getInt("drift", 50) - 50) * 2.7f : 0;
        last = 0;
        updateVisibility();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (prefs != null) updateVisibility();
    }

    private void updateVisibility() {
        boolean hasEffect = (snow && count > 0) || aurora || stars;
        active = hasEffect && (powerManager == null || !powerManager.isPowerSaveMode()) && !LiteMode.isPowerSaverApplied();
        int visibility = active ? VISIBLE : GONE;
        if (getVisibility() != visibility) setVisibility(visibility);
        if (active && getWindowVisibility() == VISIBLE) invalidate();
        else last = 0;
    }
    @Override protected void onDraw(Canvas canvas) {
        if (!active || !isShown() || getWindowVisibility() != VISIBLE || getWidth() == 0 || getHeight() == 0) return;
        long now = SystemClock.uptimeMillis();
        float dt = last == 0 ? 0 : Math.min(100L, now - last) / 1000f;
        last = now;
        phase += dt;
        if (aurora && green != null) drawAurora(canvas);
        if (stars) drawStars(canvas);
        if (snow) drawSnow(canvas, dt);
        removeCallbacks(nextFrame);
        float hz = getDisplay() == null ? 60f : getDisplay().getRefreshRate();
        long delay = Math.max(0L, Math.round(1000f/frameLimit - 1000f/Math.max(1f,hz)));
        postOnAnimationDelayed(nextFrame, delay);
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
