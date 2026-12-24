package com.browsez.browser;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Pure 60fps native Canvas Opening & Closing Animation for BrowseZ v3.1.0.
 * True 3-Layer Geometry:
 *  - Layer 1 (topBase): Top Z horizontal bar -> slides UP & fades out
 *  - Layer 2 (birdBase): Complete Kingfisher bird (head + long beak + wing + tail) ->
 *      shifts White -> Electric Cyan -> Royal Indigo -> zips straight down super fast
 *      (zero flapping) into the Modern UC bottom navigation bar!
 *  - Layer 3 (bottomBase): Bottom Z horizontal bar -> slides DOWN & fades out
 * Closing (~340ms): Exact reverse snap back into monochrome Kingfisher-Z.
 */
public final class SplashMorphView extends View {

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint birdPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bottomPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint streakPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint capsulePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint capsuleStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path topBase = new Path();
    private final Path birdBase = new Path();
    private final Path bottomBase = new Path();
    private final Path workTop = new Path();
    private final Path workBird = new Path();
    private final Path workBottom = new Path();
    private final Matrix matrix = new Matrix();
    private final RectF capsuleRect = new RectF();
    private final ArgbEvaluator argb = new ArgbEvaluator();

    private ValueAnimator animator;
    private float progress = 0f;
    private boolean reverseMode = false;

    public SplashMorphView(Context ctx) {
        super(ctx);
        setClickable(true);
        setFocusable(true);
        bgPaint.setStyle(Paint.Style.FILL);
        bgPaint.setColor(Color.parseColor("#0A0A0C"));

        topPaint.setStyle(Paint.Style.FILL);
        topPaint.setColor(Color.WHITE);

        birdPaint.setStyle(Paint.Style.FILL);
        birdPaint.setColor(Color.WHITE);

        bottomPaint.setStyle(Paint.Style.FILL);
        bottomPaint.setColor(Color.WHITE);

        streakPaint.setStyle(Paint.Style.STROKE);
        streakPaint.setStrokeCap(Paint.Cap.ROUND);

        capsulePaint.setStyle(Paint.Style.FILL);
        capsuleStrokePaint.setStyle(Paint.Style.STROKE);
        capsuleStrokePaint.setStrokeWidth(dp(1.4f));

        buildVectorPaths();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private void buildVectorPaths() {
        // Coordinates normalized on 108x108 grid centered at (54, 54)
        // Layer 1: Top horizontal Z bar
        topBase.reset();
        topBase.moveTo(24f, 26f);
        topBase.lineTo(80f, 26f);
        topBase.cubicTo(83f, 26f, 84f, 29f, 81f, 31f);
        topBase.lineTo(73f, 35f);
        topBase.lineTo(27f, 35f);
        topBase.cubicTo(23f, 35f, 21f, 31f, 24f, 26f);
        topBase.close();

        // Layer 2: Complete Kingfisher Bird (crested head + sharp beak + swept diving wing + tail)
        birdBase.reset();
        birdBase.moveTo(56f, 40f);
        birdBase.cubicTo(60f, 37f, 66f, 37f, 70f, 40f);
        birdBase.lineTo(85f, 42f);
        birdBase.lineTo(70f, 46f);
        birdBase.cubicTo(67f, 50f, 63f, 55f, 57f, 60f);
        birdBase.cubicTo(50f, 65f, 41f, 68f, 29f, 70f);
        birdBase.cubicTo(36f, 63f, 44f, 56f, 50f, 49f);
        birdBase.cubicTo(44f, 50f, 38f, 52f, 33f, 54f);
        birdBase.cubicTo(40f, 46f, 49f, 42f, 56f, 40f);
        birdBase.close();

        // Layer 3: Bottom horizontal Z bar
        bottomBase.reset();
        bottomBase.moveTo(35f, 73f);
        bottomBase.lineTo(81f, 73f);
        bottomBase.cubicTo(85f, 73f, 87f, 77f, 84f, 82f);
        bottomBase.lineTo(28f, 82f);
        bottomBase.cubicTo(25f, 82f, 24f, 79f, 27f, 77f);
        bottomBase.lineTo(35f, 73f);
        bottomBase.close();
    }

    public void playOpening(final Runnable onDone) {
        cancelAnim();
        reverseMode = false;
        progress = 0f;
        setVisibility(VISIBLE);
        setAlpha(1f);

        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(720L);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                setVisibility(GONE);
                if (onDone != null) onDone.run();
            }
        });
        animator.start();
    }

    public void playClosing(final Runnable onDone) {
        cancelAnim();
        reverseMode = true;
        progress = 1f;
        setVisibility(VISIBLE);
        setAlpha(1f);

        animator = ValueAnimator.ofFloat(1f, 0f);
        animator.setDuration(340L);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (onDone != null) onDone.run();
            }
        });
        animator.start();
    }

    public void cancelAnim() {
        if (animator != null) {
            animator.removeAllListeners();
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnim();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w * 0.5f;
        float cy = h * 0.46f;
        float targetBottomY = h - dp(48f);
        float logoSize = dp(126f);
        float scale = logoSize / 108f;

        float bgAlpha = progress < 0.78f ? 1f : Math.max(0f, 1f - (progress - 0.78f) / 0.22f);
        if (reverseMode && progress < 0.14f) {
            bgAlpha = Math.max(0f, progress / 0.14f);
        }
        bgPaint.setAlpha((int) (bgAlpha * 255f));
        canvas.drawRect(0f, 0f, w, h, bgPaint);

        // Beat 1 (0.00 -> 0.22): Clean monochrome Kingfisher-Z hold
        // Beat 2 (0.22 -> 0.50): Top & bottom Z bars split apart & fade; center Kingfisher bird turns Cyan -> Indigo
        float splitT = clamp01((progress - 0.22f) / 0.28f);
        float easeSplit = splitT * splitT * (3f - 2f * splitT);

        if (easeSplit < 0.99f) {
            int partAlpha = (int) ((1f - easeSplit) * 255f);
            float splitDist = dp(72f) * easeSplit;

            topPaint.setAlpha(partAlpha);
            matrix.reset();
            matrix.postTranslate(-54f, -54f);
            matrix.postScale(scale, scale);
            matrix.postTranslate(cx, cy - splitDist);
            topBase.transform(matrix, workTop);
            canvas.drawPath(workTop, topPaint);

            bottomPaint.setAlpha(partAlpha);
            matrix.reset();
            matrix.postTranslate(-54f, -54f);
            matrix.postScale(scale, scale);
            matrix.postTranslate(cx, cy + splitDist);
            bottomBase.transform(matrix, workBottom);
            canvas.drawPath(workBottom, bottomPaint);
        }

        // Beat 3 (0.48 -> 0.78): Kingfisher bird zips straight down super fast (zero flapping)
        float dropT = clamp01((progress - 0.48f) / 0.30f);
        float fastDrop = (float) Math.pow(dropT, 2.4);

        int birdColor;
        if (splitT <= 0.5f) {
            birdColor = (int) argb.evaluate(splitT * 2f, Color.WHITE, Color.parseColor("#38BDF8"));
        } else {
            birdColor = (int) argb.evaluate((splitT - 0.5f) * 2f, Color.parseColor("#38BDF8"), Color.parseColor("#6366F1"));
        }

        // Smooth nose-down rotation (0 deg -> +90 deg) so beak aims straight down at bottom bar!
        float rotT = clamp01((progress - 0.24f) / 0.24f);
        float easeRot = rotT * rotT * (3f - 2f * rotT);
        float birdAngleDeg = 90f * easeRot;

        float birdY = cy + (targetBottomY - cy) * fastDrop;
        float birdPop = 1f + 0.14f * (float) Math.sin(splitT * Math.PI);
        float birdScaleX = scale * birdPop * (1f + 0.20f * fastDrop); // stretch along dive axis (local X after +90 deg rot)
        float birdScaleY = scale * birdPop * (1f - 0.14f * fastDrop);

        if (dropT > 0.04f && dropT < 0.96f) {
            float streakLen = dp(92f) * (float) Math.sin(dropT * Math.PI);
            streakPaint.setStrokeWidth(dp(4.5f));
            streakPaint.setShader(new LinearGradient(
                    cx, birdY - streakLen, cx, birdY,
                    Color.TRANSPARENT, Color.argb(200, 56, 189, 248), Shader.TileMode.CLAMP));
            canvas.drawLine(cx, birdY - streakLen, cx, birdY, streakPaint);
        }

        // Beat 4 (0.76 -> 1.00): Morph into Modern UC Bottom Capsule Bar
        float morphT = clamp01((progress - 0.76f) / 0.24f);
        if (morphT < 0.85f) {
            int birdAlpha = (int) ((1f - clamp01(morphT / 0.85f)) * 255f);
            birdPaint.setColor(birdColor);
            birdPaint.setAlpha(birdAlpha);
            matrix.reset();
            matrix.postTranslate(-54f, -54f);
            matrix.postScale(birdScaleX, birdScaleY);
            matrix.postRotate(birdAngleDeg);
            matrix.postTranslate(cx, birdY);
            birdBase.transform(matrix, workBird);
            canvas.drawPath(workBird, birdPaint);
        }

        if (morphT > 0.02f) {
            float spring = 1f - (float) Math.pow(1f - morphT, 3.0);
            float capW = Math.max(dp(48f), (w - dp(28f)) * spring);
            float capH = dp(54f) * (0.62f + 0.38f * spring);
            float capAlpha = (1f - clamp01((morphT - 0.65f) / 0.35f));

            capsuleRect.set(cx - capW * 0.5f, targetBottomY - capH * 0.5f,
                    cx + capW * 0.5f, targetBottomY + capH * 0.5f);
            capsulePaint.setColor(Color.argb((int) (225 * capAlpha), 17, 20, 28));
            capsuleStrokePaint.setColor(Color.argb((int) (190 * capAlpha), 56, 189, 248));
            float radius = capH * 0.5f;
            canvas.drawRoundRect(capsuleRect, radius, radius, capsulePaint);
            canvas.drawRoundRect(capsuleRect, radius, radius, capsuleStrokePaint);
        }
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}
