package org.telegram.ui.Components;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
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
    private final FlyGlass glass = new FlyGlass();
    private final RectF thumb = new RectF();
    private float downX;
    private boolean dragging;
    private final FlyGlass.Content content = this::drawTrack;

    public FlySegments(Context context, int first, int second) {
        super(context);
        this.first = first;
        this.second = second;
    }

    public void select(boolean right) {
        int target = right ? 1 : 0;
        if (target == selection && position == target) return;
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
        slide.setDuration(390);
        slide.setInterpolator(new PathInterpolator(.22f, .9f, .28f, 1.09f));
        slide.addUpdateListener(a -> {
            position = (float) a.getAnimatedValue();
            invalidate();
        });
        slide.start();
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            dragging = false;
        } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE && getChildCount() == 2 &&
                Math.abs(event.getX() - downX) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
            if (slide != null) slide.cancel();
            dragging = true;
            getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
        return super.onInterceptTouchEvent(event);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!dragging) return super.onTouchEvent(event);
        View a = getChildAt(0), b = getChildAt(1);
        float start = a.getLeft() + a.getWidth() / 2f;
        float end = b.getLeft() + b.getWidth() / 2f;
        if (start != end) position = Math.max(0, Math.min(1, (event.getX() - start) / (end - start)));
        invalidate();
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            dragging = false;
            getParent().requestDisallowInterceptTouchEvent(false);
            int next = position >= .5f ? 1 : 0;
            if (action == MotionEvent.ACTION_UP && selection != next) getChildAt(next).performClick();
            else select(selection == 1);
        }
        return true;
    }

    private void drawTrack(Canvas canvas) {
        canvas.drawRoundRect(thumb, dp(30), dp(30), paint);
        super.dispatchDraw(canvas);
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
            thumb.set(left, a.getTop() + inset, right, a.getBottom() - inset);
            glass.draw(canvas, getWidth(), getHeight(), thumb, thumb.height() / 2, 4 * t * (1-t), content);
            return;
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
