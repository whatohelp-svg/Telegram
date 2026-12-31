package org.telegram.ui.Components;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.style.ReplacementSpan;
import org.telegram.messenger.AndroidUtilities;

/** Preserve the original text and link span for selection, copying and accessibility. */
public final class FlyUsernameSpan extends ReplacementSpan {
    private final int tint;
    private final int pad = AndroidUtilities.dp(6);
    public FlyUsernameSpan(int color) { tint = color; }

    @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
        if (fm != null) paint.getFontMetricsInt(fm);
        return (int)Math.ceil(paint.measureText(text, start, end)) + 2 * pad;
    }

    @Override public void draw(Canvas canvas, CharSequence text, int start, int end,
            float x, int top, int y, int bottom, Paint paint) {
        int old = paint.getColor();
        paint.setColor((tint & 0xffffff) | 0x26000000);
        canvas.drawRoundRect(x, y + paint.ascent(), x + getSize(paint,text,start,end,null),
                y + paint.descent(), pad, pad, paint);
        paint.setColor(tint);
        canvas.drawText(text, start, end, x + pad, y, paint);
        paint.setColor(old);
    }
}
