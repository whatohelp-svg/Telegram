package org.telegram.ui.Components;

import android.content.res.AssetManager;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Bundled Telegram game clips. Server values select the result, including when binding history offline. */
public final class GameRollDrawable extends Drawable {
    private static final int SIDE = 160;
    private static final LruCache<String, Clip> clips = new LruCache<String, Clip>(16 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Clip clip) { return clip.bitmap.getByteCount(); }
    };
    private static final LruCache<String, Bitmap> stills = new LruCache<>(48);
    private final View owner;
    private final Runnable redraw;
    private final MessageObject message;
    private final Runnable onSuccess;
    private final String game;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect src = new Rect(), dst = new Rect();
    private int value = -1;
    private long phaseStart;
    private Clip clip;
    private Bitmap still, opening;
    private String requested;
    private boolean revealed;

    private static final class Clip {
        final Bitmap bitmap;
        final int[] rects;
        Clip(AssetManager assets, String key) throws IOException {
            try (DataInputStream in = new DataInputStream(assets.open(key + ".idx"))) {
                rects = new int[in.readUnsignedShort() * 6];
                for (int i = 0; i < rects.length; i++) rects[i] = in.readUnsignedShort();
            }
            bitmap = readBitmap(assets, key + ".webp");
        }
    }

    private static Bitmap readBitmap(AssetManager assets, String file) throws IOException {
        try (InputStream in = assets.open(file)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in);
            if (bitmap == null) throw new IOException(file);
            return bitmap;
        }
    }

    public static String game(String emoji) {
        switch (emoji) {
            case "🎲": return "normal";
            case "🎯": return "dart";
            case "🏀": return "basketball";
            case "⚽": return "football";
            case "🎳": return "bowling";
            default: return null;
        }
    }

    public GameRollDrawable(View owner, MessageObject message, String game, Runnable onSuccess) {
        this.owner = owner;
        this.redraw = owner::invalidate;
        this.message = message;
        this.game = game;
        this.onSuccess = onSuccess;
        update();
    }

    public boolean belongsTo(MessageObject object) { return message == object; }
    public boolean isRevealed() { return revealed; }

    public void update() {
        int next = message.getDiceValue();
        int max = game.equals("football") || game.equals("basketball") ? 5 : 6;
        if (next < 0 || next > max) next = 0;
        if (next == value) return;
        boolean play = next == 0 || value == 0 || message.wasUnread || message.isSending();
        value = next;
        revealed = !play;
        String key = "game_rolls/" + game + "_" + next;
        requested = key;
        AssetManager assets = owner.getResources().getAssets();
        try {
            opening = stills.get(game);
            if (play && opening == null) {
                opening = readBitmap(assets, "game_rolls/" + game + "_start.webp");
                stills.put(game, opening);
            }
            still = stills.get(key);
            if (still == null) {
                still = readBitmap(assets, key + "_end.webp");
                stills.put(key, still);
            }
        } catch (IOException e) { FileLog.e(e); }
        clip = play ? clips.get(key) : null;
        phaseStart = SystemClock.uptimeMillis();
        if (play && clip == null) {
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    Clip loaded = clips.get(key);
                    if (loaded == null) {
                        loaded = new Clip(assets, key);
                        clips.put(key, loaded);
                    }
                    final Clip ready = loaded;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (key.equals(requested)) {
                            clip = ready;
                            phaseStart = SystemClock.uptimeMillis();
                            owner.invalidate();
                        }
                    });
                } catch (IOException e) {
                    FileLog.e(e);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (key.equals(requested) && value > 0) { revealed = true; owner.invalidate(); }
                    });
                }
            });
        }
        owner.invalidate();
    }

    @Override public void draw(Canvas canvas) {
        update();
        if (clip == null) {
            Bitmap image = revealed ? still : opening;
            if (image != null) canvas.drawBitmap(image, null, getBounds(), paint);
            return;
        }
        int count = clip.rects.length / 6;
        long tick = (SystemClock.uptimeMillis() - phaseStart) * 60 / 1000;
        int frame = value == 0 ? (int)(tick % count) : (int)Math.min(tick, count - 1);
        int i = frame * 6;
        int[] r = clip.rects;
        src.set(r[i], r[i+1], r[i]+r[i+2], r[i+1]+r[i+3]);
        dst.set(r[i+4], r[i+5], r[i+4]+r[i+2], r[i+5]+r[i+3]);
        Rect b = getBounds();
        canvas.save();
        canvas.translate(b.left, b.top);
        canvas.scale(b.width() / (float) SIDE, b.height() / (float) SIDE);
        canvas.drawBitmap(clip.bitmap, src, dst, paint);
        canvas.restore();
        if (value > 0 && frame == count - 1) {
            revealed = true;
            message.wasUnread = false;
            clip = null;
            MessagesController.DiceFrameSuccess success = MessagesController.getInstance(message.currentAccount).diceSuccess.get(message.getDiceEmoji());
            if (message.isOut() && success != null && success.num == value) onSuccess.run();
        } else {
            owner.removeCallbacks(redraw);
            owner.postOnAnimation(redraw);
        }
    }
    @Override public int getIntrinsicWidth() { return SIDE; }
    @Override public int getIntrinsicHeight() { return SIDE; }
    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
