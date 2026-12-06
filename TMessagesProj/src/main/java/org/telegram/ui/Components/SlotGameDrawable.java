package org.telegram.ui.Components;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;

import java.io.DataInputStream;
import java.io.IOException;

/** Frames sampled at 60 fps from the Telegram slot-machine layers, on a 256px canvas. */
public final class SlotGameDrawable extends Drawable {
    private static final int[] SYMBOLS = {2, 3, 4, 1};
    private static Bitmap atlas, rightAtlas;
    private static int[][] frames;
    private final View owner;
    private final Runnable redraw;
    private final MessageObject message;
    private final Runnable jackpot;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect source = new Rect();
    private final Rect destination = new Rect();
    private long start;
    private int value = -1;
    private boolean animate;
    private boolean revealed;

    public SlotGameDrawable(View owner, MessageObject message, Runnable jackpot) {
        this.owner = owner;
        redraw = owner::invalidate;
        this.message = message;
        this.jackpot = jackpot;
        loadFrames(owner.getResources());
        update();
    }

    private static synchronized void loadFrames(Resources resources) {
        if (frames != null) return;
        int[][] layers = new int[21][];
        try (DataInputStream in = new DataInputStream(resources.openRawResource(R.raw.slot_frames_index))) {
            for (int i = 0; i < layers.length; i++) {
                layers[i] = new int[in.readUnsignedShort() * 6];
                for (int j = 0; j < layers[i].length; j++) layers[i][j] = in.readUnsignedShort();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Invalid bundled slot frame index", e);
        }
        atlas = BitmapFactory.decodeResource(resources, R.drawable.slot_frames);
        rightAtlas = BitmapFactory.decodeResource(resources, R.drawable.slot_frames_right);
        frames = layers;
    }

    public boolean belongsTo(MessageObject object) { return message == object; }
    public boolean isRevealed() { return revealed; }

    public void update() {
        int next = message.getDiceValue();
        if (next < 0 || next > 64) next = 0;
        if (value == next) return;
        animate = next == 0 || value == 0 || message.wasUnread || message.isSending();
        value = next;
        start = SystemClock.uptimeMillis();
        revealed = next > 0 && !animate;
        owner.invalidate();
    }

    private void layer(Canvas canvas, int id, int tick) {
        int[] data = frames[id];
        int offset = Math.min(data.length / 6 - 1, tick) * 6;
        int w = data[offset + 2], h = data[offset + 3];
        source.set(data[offset], data[offset + 1], data[offset] + w, data[offset + 1] + h);
        destination.set(data[offset + 4], data[offset + 5], data[offset + 4] + w, data[offset + 5] + h);
        canvas.drawBitmap(id < 11 ? atlas : rightAtlas, source, destination, paint);
    }

    @Override public void draw(Canvas canvas) {
        update();
        int tick = (int) Math.min(Integer.MAX_VALUE, (SystemClock.uptimeMillis() - start) * 60 / 1000);
        boolean spinning = value == 0 || animate && tick < frames[8].length / 6;
        int stop = animate ? Math.max(0, tick - frames[8].length / 6) : Integer.MAX_VALUE;
        Rect bounds = getBounds();
        canvas.save();
        canvas.translate(bounds.left, bounds.top);
        canvas.scale(bounds.width() / 256f, bounds.height() / 256f);
        boolean win = value == 64 && !spinning && stop >= frames[3].length / 6 - frames[1].length / 6;
        layer(canvas, win ? 1 : 0, win ? stop - (frames[3].length / 6 - frames[1].length / 6) : 0);
        boolean finished = !spinning;
        for (int reel = 0; reel < 3; reel++) {
            int id = spinning ? 8 + 6 * reel : 3 + 6 * reel + (value == 64 ? 0 : SYMBOLS[((value - 1) >> (2 * reel)) & 3]);
            int count = frames[id].length / 6;
            layer(canvas, id, spinning ? tick % count : stop);
            finished &= stop >= count - 1;
        }
        layer(canvas, 2, animate ? tick : Integer.MAX_VALUE);
        canvas.restore();
        if (finished && !revealed) {
            revealed = true;
            message.wasUnread = false;
            if (value == 64 && animate && message.isOut()) jackpot.run();
        }
        if (!finished) {
            owner.removeCallbacks(redraw);
            owner.postOnAnimation(redraw);
        }
    }

    @Override public int getIntrinsicWidth() { return 256; }
    @Override public int getIntrinsicHeight() { return 256; }
    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
