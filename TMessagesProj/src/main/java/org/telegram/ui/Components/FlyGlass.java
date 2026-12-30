package org.telegram.ui.Components;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import androidx.annotation.RequiresApi;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.ui.Components.blur3.LiquidGlassEffect;

import static org.telegram.messenger.AndroidUtilities.dp;

/** A small refracting surface. Keep the shader and its source local to the control. */
final class FlyGlass {
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final Matrix matrix = new Matrix();
    private Lens lens;
    private boolean failed;

    FlyGlass() {
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1, dp(1) * .65f));
        rim.setShader(new LinearGradient(0,0,.33f,1,
                new int[]{0xaaffffff,0x22ffffff,0x08ffffff,0x68ffffff},
                new float[]{0,.26f,.69f,1}, Shader.TileMode.CLAMP));
        sheen.setShader(new LinearGradient(0,0,0,1,0x32ffffff,0x00ffffff,Shader.TileMode.CLAMP));
    }

    static boolean enabled() {
        return LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS);
    }

    interface Content { void draw(Canvas canvas); }

    void draw(Canvas canvas, int w, int h, RectF bounds, float radius, float movement, Content content) {
        if (bounds.isEmpty() || w <= 0 || h <= 0 || !enabled()) {
            content.draw(canvas);
            return;
        }
        clip.rewind();
        clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
        boolean rendered = false;
        if (!failed && Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated()) {
            try {
                if (lens == null) lens = new Lens();
                lens.render(canvas, w, h, bounds, radius, clip, movement, content);
                rendered = true;
            } catch (RuntimeException e) {
                // Some Android drivers reject runtime shaders. Keep the control usable.
                failed = true;
                lens = null;
            }
        }
        if (!rendered) content.draw(canvas);
        matrix.setScale(bounds.width(), bounds.height());
        matrix.postTranslate(bounds.left, bounds.top);
        rim.getShader().setLocalMatrix(matrix);
        sheen.getShader().setLocalMatrix(matrix);
        sheen.setAlpha((int)(115 + 140 * movement));
        canvas.drawPath(clip, sheen);
        canvas.drawPath(clip, rim);
    }

    @RequiresApi(33)
    private static final class Lens {
        private final RenderNode source = new RenderNode("FlyGram tab content");
        private final RenderNode surface = new RenderNode("FlyGram refraction");
        private final LiquidGlassEffect effect = new LiquidGlassEffect(surface);

        void render(Canvas out, int w, int h, RectF r, float radius, Path clip, float movement, Content content) {
            source.setPosition(0, 0, w, h);
            surface.setPosition(0, 0, w, h);
            Canvas track = source.beginRecording();
            try { content.draw(track); } finally { source.endRecording(); }
            Canvas body = surface.beginRecording();
            try { body.drawRenderNode(source); } finally { surface.endRecording(); }
            float depth = Math.min(radius * .6f, dp(6) + movement * dp(5));
            effect.update(r.width(), r.height(), r.left, r.top, radius, radius, radius, radius,
                    depth, .16f + .28f * movement, 1.38f, 0, 0, 0, 1);
            int save = out.save();
            out.clipOutPath(clip);
            out.drawRenderNode(source);
            out.restoreToCount(save);
            save = out.save();
            out.clipPath(clip);
            out.drawRenderNode(surface);
            out.restoreToCount(save);
        }
    }

    // Freeze only the background behind a modal menu. Text and actions stay sharp.
    static Drawable menu(View source, int tint, int radius) {
        Drawable fallback = FlyPlayer.round(tint, radius);
        if (!enabled() || source.getWidth() == 0) return fallback;
        final Bitmap image;
        try { image = AndroidUtilities.makeBlurBitmap(source, 8f, 10); }
        catch (RuntimeException e) { return fallback; }
        if (image == null) return fallback;
        return new Drawable() {
            final FlyGlass glass = new FlyGlass();
            final Paint fill = new Paint(Paint.FILTER_BITMAP_FLAG);
            final RectF area = new RectF();
            final RectF backdrop = new RectF();
            final int[] root = new int[2];
            final int[] origin = new int[2];
            @Override public void draw(Canvas canvas) {
                Rect b = getBounds();
                if (!(getCallback() instanceof View) || b.isEmpty()) return;
                View target = (View) getCallback();
                source.getLocationOnScreen(root);
                target.getLocationOnScreen(origin);
                float x = root[0] - origin[0], y = root[1] - origin[1];
                backdrop.set(x, y, x + source.getWidth(), y + source.getHeight());
                area.set(b);
                float r = dp(radius);
                glass.draw(canvas, b.width(), b.height(), area, r, 0, c -> {
                    c.drawBitmap(image, null, backdrop, fill);
                    c.drawColor((tint & 0xffffff) | 0xb0000000);
                });
            }
            @Override public void getOutline(Outline outline) { outline.setRoundRect(getBounds(), dp(radius)); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
            @Override public void setAlpha(int a) { fill.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter f) { fill.setColorFilter(f); }
        };
    }
}
