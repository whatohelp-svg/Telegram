package org.telegram.ui.Components;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import org.telegram.messenger.Emoji;

/** The server result remains legible while the animation files are loading. */
public final class DiceResultDrawable extends Drawable {
    private final Emoji.EmojiDrawable glyph;
    private final String result;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int alpha = 255;

    public DiceResultDrawable(String emoji, int value) {
        glyph = Emoji.getEmojiDrawable(emoji);
        result = value > 0 ? Integer.toString(value) : null;
        paint.setTextAlign(Paint.Align.CENTER);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        float size = Math.min(bounds.width(), bounds.height());
        float x = bounds.exactCenterX();
        float y = bounds.exactCenterY();
        if (glyph != null) {
            int half = Math.round(size * .28f);
            glyph.setAlpha(alpha);
            glyph.setBounds(Math.round(x) - half, Math.round(y - size * .07f) - half,
                    Math.round(x) + half, Math.round(y - size * .07f) + half);
            glyph.draw(canvas);
        }
        if (result != null) {
            paint.setColor(0xFF212C45);
            paint.setAlpha(alpha);
            canvas.drawCircle(x, y + size * .30f, size * .13f, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(alpha);
            paint.setTextSize(size * .16f);
            canvas.drawText(result, x, y + size * .30f - (paint.ascent() + paint.descent()) / 2, paint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
