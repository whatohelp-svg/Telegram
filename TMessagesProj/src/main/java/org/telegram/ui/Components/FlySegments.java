package org.telegram.ui.Components;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import androidx.core.graphics.ColorUtils;
import static org.telegram.messenger.AndroidUtilities.dp;

/** The thumb follows the actual child bounds, including RTL and unequal label widths. */
public final class FlySegments extends LinearLayout {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int first, second;
    private float position;
    private int selection = -1;
    private ValueAnimator slide;

    public FlySegments(Context context, int first, int second) {
        super(context);
        this.first = first;
        this.second = second;
    }

    public void select(boolean right) {
        int target = right ? 1 : 0;
        if (target == selection) return;
        if (slide != null) slide.cancel();
        boolean animate = selection >= 0 && isShown() && getWidth() > 0;
        selection = target;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setSelected(i == target);
        if (!animate) {
            position = target;
            invalidate();
            return;
        }
        slide = ValueAnimator.ofFloat(position, target);
        slide.setDuration(325);
        slide.setInterpolator(new PathInterpolator(.2f, .84f, .3f, 1.065f));
        slide.addUpdateListener(a -> {
            position = (float) a.getAnimatedValue();
            invalidate();
        });
        slide.start();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        if (selection >= 0 && getChildCount() == 2) {
            View a = getChildAt(0), b = getChildAt(1);
            float t = Math.min(1f, Math.max(0f, position));
            float stretch = dp(9) * 4 * t * (1 - t);
            float left = a.getLeft() + (b.getLeft() - a.getLeft()) * position - stretch;
            float right = a.getRight() + (b.getRight() - a.getRight()) * position + stretch;
            float inset = stretch * .12f;
            paint.setColor(ColorUtils.blendARGB(first, second, t));
            canvas.drawRoundRect(left, a.getTop() + inset, right, a.getBottom() - inset, dp(30), dp(30), paint);
        }
        super.dispatchDraw(canvas);
    }

    @Override protected void onDetachedFromWindow() {
        if (slide != null) slide.end();
        super.onDetachedFromWindow();
    }

    public static void reveal(View view, boolean forward) {
        if (view == null || !view.isAttachedToWindow()) return;
        view.animate().cancel();
        view.setAlpha(.28f);
        view.setTranslationX(dp(22) * (forward ? 1 : -1) * (view.getLayoutDirection() == LAYOUT_DIRECTION_RTL ? -1 : 1));
        view.setScaleX(.98f);
        view.setScaleY(.98f);
        view.animate().alpha(1).translationX(0).scaleX(1).scaleY(1)
                .setDuration(290).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
    }
}
