package com.splitledger.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/**
 * Native Android liquid-glass surface and ambient aurora backdrop engine.
 * Works cleanly on API 24-35 with zero extra dependencies.
 */
final class LiquidGlass {
    private LiquidGlass() {}

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, alpha))) << 24);
    }

    static int dp(Context c, float v) {
        return (int) (c.getResources().getDisplayMetrics().density * v + 0.5f);
    }

    /** Ambient multi-orb mesh backdrop behind translucent glass panels. */
    static final class BackdropView extends View {
        private final boolean dark;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float phase;
        private ValueAnimator drift;

        BackdropView(Context context, boolean dark) {
            super(context);
            this.dark = dark;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()) {
                if (drift == null) {
                    drift = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2.0));
                    drift.setDuration(24000L);
                    drift.setRepeatCount(ValueAnimator.INFINITE);
                    drift.addUpdateListener(a -> {
                        phase = (float) a.getAnimatedValue();
                        invalidate();
                    });
                    drift.start();
                }
            }
        }

        @Override protected void onDetachedFromWindow() {
            if (drift != null) {
                drift.cancel();
                drift = null;
            }
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;

            // Base atmospheric gradient matched to the SplitLedger sapphire glass logo
            int top = dark ? 0xFF0A0F1F : 0xFFEDF2FA;
            int mid = dark ? 0xFF0F172D : 0xFFF3F6FD;
            int bot = dark ? 0xFF090D1A : 0xFFE8EEF8;
            paint.setShader(new LinearGradient(0, 0, w, h, new int[]{top, mid, bot}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);

            float dx = (float) Math.sin(phase) * w * 0.04f;
            float dy = (float) Math.cos(phase) * h * 0.03f;

            // Top-left luminous sapphire aurora orb
            drawOrb(canvas, w * 0.14f + dx, h * 0.12f + dy, Math.max(w, h) * 0.54f,
                    dark ? 0x55436BFF : 0x446388FF);
            // Top-right soft warm champagne-silver glint (mirrors logo edge highlight)
            drawOrb(canvas, w * 0.90f - dx * 0.8f, h * 0.22f - dy * 0.6f, Math.max(w, h) * 0.44f,
                    dark ? 0x2AE8D8C2 : 0x35F2DFC6);
            // Center-left cool indigo refraction orb
            drawOrb(canvas, w * 0.10f - dy * 0.5f, h * 0.60f + dx * 0.7f, Math.max(w, h) * 0.50f,
                    dark ? 0x3A2E52C4 : 0x387FA2FF);
            // Bottom-right periwinkle-violet orb
            drawOrb(canvas, w * 0.86f + dx * 0.6f, h * 0.86f - dy * 0.9f, Math.max(w, h) * 0.56f,
                    dark ? 0x4A5E7CE8 : 0x3C8A9CF2);

            paint.setShader(null);
        }

        private void drawOrb(Canvas canvas, float cx, float cy, float radius, int color) {
            paint.setShader(new RadialGradient(cx, cy, radius, new int[]{color, withAlpha(color, 0)},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, radius, paint);
        }
    }

    /** Translucent frosted glass rounded rect with specular sweep and hairline rim. */
    static final class GlassDrawable extends Drawable {
        private final boolean dark;
        private final int tint;
        private final float radius;
        private final float strokeWidth;
        private final float glossAlpha;
        private final int accentRim;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint innerShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path clip = new Path();
        private boolean shadersDirty = true;

        GlassDrawable(boolean dark, int tint, float radiusPx, float strokePx, float glossAlpha, int accentRim) {
            this.dark = dark;
            this.tint = tint;
            this.radius = radiusPx;
            this.strokeWidth = strokePx;
            this.glossAlpha = glossAlpha;
            this.accentRim = accentRim;
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(strokePx);
            innerShadowPaint.setStyle(Paint.Style.STROKE);
            innerShadowPaint.setStrokeWidth(strokePx * 1.4f);
        }

        @Override protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            shadersDirty = true;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float inset = strokeWidth * 0.5f;
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);

            if (shadersDirty) {
                shadersDirty = false;
                // Frosted body gradient (brighter top, deeper bottom)
                int bodyTop = blendWithWhite(tint, dark ? 0.08f : 0.30f);
                int bodyBot = tint;
                fillPaint.setShader(new LinearGradient(rect.left, rect.top, rect.right * 0.7f, rect.bottom,
                        bodyTop, bodyBot, Shader.TileMode.CLAMP));

                // Diagonal specular lens sweep across upper-left
                int specTop = withAlpha(Color.WHITE, (int) ((dark ? 38 : 115) * glossAlpha));
                int specMid = withAlpha(Color.WHITE, (int) ((dark ? 10 : 34) * glossAlpha));
                int specEnd = withAlpha(Color.WHITE, 0);
                glossPaint.setShader(new LinearGradient(rect.left, rect.top, rect.right * 0.65f, rect.top + rect.height() * 0.6f,
                        new int[]{specTop, specMid, specEnd}, new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));

                // Rim light (strong top-left specular edge, subtle sapphire bottom-right)
                int rimTop = accentRim != 0 ? accentRim : withAlpha(Color.WHITE, dark ? 115 : 230);
                int rimMid = withAlpha(dark ? 0xFFCFE0FF : 0xFFFFFFFF, dark ? 42 : 120);
                int rimBot = withAlpha(dark ? 0xFF7FA6FF : 0xFF3B62E6, dark ? 68 : 42);
                rimPaint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                        new int[]{rimTop, rimMid, rimBot}, new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));

                innerShadowPaint.setColor(withAlpha(Color.BLACK, dark ? 42 : 12));
            }

            clip.reset();
            clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
            canvas.drawRoundRect(rect, radius, radius, fillPaint);

            int saved = canvas.save();
            canvas.clipPath(clip);
            canvas.drawRect(rect.left, rect.top, rect.right, rect.top + rect.height() * 0.58f, glossPaint);
            canvas.restoreToCount(saved);

            // Hairline inner bottom bevel for thickness
            if (strokeWidth > 0f) {
                canvas.drawRoundRect(rect.left + strokeWidth, rect.top + strokeWidth,
                        rect.right - strokeWidth, rect.bottom - strokeWidth,
                        Math.max(0f, radius - strokeWidth), Math.max(0f, radius - strokeWidth), innerShadowPaint);
                canvas.drawRoundRect(rect, radius, radius, rimPaint);
            }
        }

        private static int blendWithWhite(int color, float amount) {
            int a = Color.alpha(color);
            int r = (int) (Color.red(color) + (255 - Color.red(color)) * amount);
            int g = (int) (Color.green(color) + (255 - Color.green(color)) * amount);
            int b = (int) (Color.blue(color) + (255 - Color.blue(color)) * amount);
            return Color.argb(a, Math.min(255, r), Math.min(255, g), Math.min(255, b));
        }

        @Override public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            glossPaint.setAlpha(alpha);
            rimPaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
            glossPaint.setColorFilter(colorFilter);
            rimPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    static Drawable card(Context c, ThemeColors colors, int radiusDp) {
        int tint = colors.dark ? withAlpha(0xFF151E36, 184) : withAlpha(0xFFFFFFFF, 186);
        return new GlassDrawable(colors.dark, tint, dp(c, radiusDp), dp(c, 1), 1.0f, 0);
    }

    static Drawable cardRipple(Context c, ThemeColors colors, int radiusDp) {
        Drawable base = card(c, colors, radiusDp);
        GlassDrawable mask = new GlassDrawable(colors.dark, Color.WHITE, dp(c, radiusDp), 0f, 0f, 0);
        return new RippleDrawable(ColorStateList.valueOf(colors.ripple), base, mask);
    }

    static Drawable tintedRipple(Context c, ThemeColors colors, int tintArgb, int radiusDp, int accentRim) {
        Drawable base = new GlassDrawable(colors.dark, tintArgb, dp(c, radiusDp), dp(c, 1), 1.15f, accentRim);
        GlassDrawable mask = new GlassDrawable(colors.dark, Color.WHITE, dp(c, radiusDp), 0f, 0f, 0);
        return new RippleDrawable(ColorStateList.valueOf(colors.ripple), base, mask);
    }

    static Drawable primaryButton(Context c, ThemeColors colors, int radiusDp) {
        int fill = withAlpha(colors.primary, colors.dark ? 226 : 232);
        int rim = withAlpha(Color.WHITE, colors.dark ? 120 : 185);
        return tintedRipple(c, colors, fill, radiusDp, rim);
    }

    static Drawable navDock(Context c, ThemeColors colors) {
        int tint = colors.dark ? withAlpha(0xFF121A30, 214) : withAlpha(0xFFFFFFFF, 212);
        return new GlassDrawable(colors.dark, tint, dp(c, 26), dp(c, 1), 1.1f, 0);
    }

    static Drawable activeTabPill(Context c, ThemeColors colors) {
        int tint = colors.dark ? withAlpha(colors.accent, 58) : withAlpha(colors.primary, 36);
        int rim = withAlpha(colors.accent, colors.dark ? 140 : 110);
        return tintedRipple(c, colors, tint, 20, rim);
    }

    static Drawable inputField(Context c, ThemeColors colors, int radiusDp) {
        int tint = colors.dark ? withAlpha(0xFF1B2642, 182) : withAlpha(0xFFF3F6FD, 195);
        return new GlassDrawable(colors.dark, tint, dp(c, radiusDp), dp(c, 1), 0.7f, 0);
    }

    static Drawable dialogSurface(Context c, ThemeColors colors, int radiusDp) {
        int tint = colors.dark ? withAlpha(0xFF121A30, 244) : withAlpha(0xFFF8FAFF, 246);
        return new GlassDrawable(colors.dark, tint, dp(c, radiusDp), dp(c, 1.2f), 1.0f, 0);
    }

    static Drawable chip(Context c, ThemeColors colors, boolean selected, int radiusDp) {
        int tint = selected
                ? withAlpha(colors.primary, colors.dark ? 228 : 235)
                : (colors.dark ? withAlpha(0xFF1E2945, 178) : withAlpha(0xFFFFFFFF, 175));
        int rim = selected ? withAlpha(Color.WHITE, 165) : 0;
        return tintedRipple(c, colors, tint, radiusDp, rim);
    }

    /** Tactile fingertip pressed-glass spring feedback. */
    static void applyPressFeedback(View view) {
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.968f).scaleY(0.968f).setDuration(90)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(180)
                            .setInterpolator(new OvershootInterpolator(1.6f)).start();
                    break;
            }
            return false;
        });
    }
}
