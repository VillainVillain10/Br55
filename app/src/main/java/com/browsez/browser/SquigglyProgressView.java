package com.browsez.browser;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * Thermal-safe Android 13-16 Squiggly Horizontal Progress Wave.
 * - Strictly stops all redraws when hidden (!isShown()) or idle/complete (zero background GPU heat).
 * - Adapts frame rate & wave complexity to DeviceOptimizer tier (Lite = flat bar, Balanced = 30fps, Ultra = 60fps).
 * - Uses default software/display-list layer instead of persistent LAYER_TYPE_HARDWARE.
 */
public class SquigglyProgressView extends View {

    public static final int STATE_ACTIVE = 0;
    public static final int STATE_PAUSED = 1;
    public static final int STATE_COMPLETE = 2;
    public static final int STATE_ERROR = 3;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wavePath = new Path();
    private final Path arrowPath = new Path();

    private float targetProgress = 0f;
    private float displayProgress = 0f;
    private float wavePhase = 0f;
    private float waveAmp = 0f;
    private int state = STATE_COMPLETE; // Idle by default — zero background spin!
    private boolean compact = false;
    private boolean flatMode = false;
    private long frameIntervalMs = 33L; // 30fps default for cool thermal profile
    private long lastFrameMs = 0L;
    private int lastW = 0;
    private final Runnable nextFrameRunnable = this::invalidate;

    public SquigglyProgressView(Context ctx) {
        this(ctx, false);
    }

    public SquigglyProgressView(Context ctx, boolean compact) {
        super(ctx);
        this.compact = compact;
        float d = ctx.getResources().getDisplayMetrics().density;

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setStrokeWidth((compact ? 2.2f : 2.8f) * d);
        trackPaint.setColor(0x3094A3B8);

        wavePaint.setStyle(Paint.Style.STROKE);
        wavePaint.setStrokeCap(Paint.Cap.ROUND);
        wavePaint.setStrokeJoin(Paint.Join.ROUND);
        wavePaint.setStrokeWidth((compact ? 2.8f : 3.4f) * d);

        arrowPaint.setStyle(Paint.Style.FILL);
        arrowPaint.setColor(0xFF38BDF8);
    }

    public void setPerformanceProfile(boolean flat, long minFrameIntervalMs) {
        this.flatMode = flat;
        this.frameIntervalMs = Math.max(16L, minFrameIntervalMs);
        if (isShown()) invalidate();
    }

    public void setCompactMode(boolean compact) {
        this.compact = compact;
        float d = getResources().getDisplayMetrics().density;
        trackPaint.setStrokeWidth((compact ? 2.2f : 2.8f) * d);
        wavePaint.setStrokeWidth((compact ? 2.8f : 3.4f) * d);
        if (isShown()) invalidate();
    }

    public void setProgressPercent(int pct, boolean active) {
        this.targetProgress = Math.max(0f, Math.min(100f, pct));
        if (!active && pct >= 100) {
            this.state = STATE_COMPLETE;
        } else if (active) {
            this.state = STATE_ACTIVE;
        } else {
            this.state = STATE_PAUSED;
        }
        if (isShown()) {
            removeCallbacks(nextFrameRunnable);
            invalidate();
        }
    }

    public void setProgress(float pct) {
        this.targetProgress = Math.max(0f, Math.min(100f, pct));
        if (this.targetProgress >= 100f && state != STATE_ERROR) {
            state = STATE_COMPLETE;
        }
        if (isShown()) {
            removeCallbacks(nextFrameRunnable);
            invalidate();
        }
    }

    public void setState(int newState) {
        this.state = newState;
        if (isShown()) {
            removeCallbacks(nextFrameRunnable);
            invalidate();
        }
    }

    public void setError(boolean isError) {
        this.state = isError ? STATE_ERROR : STATE_ACTIVE;
        if (isShown()) {
            removeCallbacks(nextFrameRunnable);
            invalidate();
        }
    }

    public void reset() {
        removeCallbacks(nextFrameRunnable);
        this.targetProgress = 0f;
        this.displayProgress = 0f;
        this.waveAmp = 0f;
        this.state = STATE_COMPLETE;
        this.lastFrameMs = 0L;
        invalidate();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) {
            removeCallbacks(nextFrameRunnable);
        } else if (state == STATE_ACTIVE) {
            lastFrameMs = 0L;
            invalidate();
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) {
            removeCallbacks(nextFrameRunnable);
        } else if (state == STATE_ACTIVE && isShown()) {
            lastFrameMs = 0L;
            invalidate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(nextFrameRunnable);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || !isShown()) return;

        long now = SystemClock.uptimeMillis();
        float dt = (lastFrameMs == 0L) ? 16f : Math.min(64f, Math.max(1f, now - lastFrameMs));
        lastFrameMs = now;

        float lerp = 1f - (float) Math.exp(-dt * 0.018);
        displayProgress += (targetProgress - displayProgress) * lerp;
        if (Math.abs(targetProgress - displayProgress) < 0.35f) displayProgress = targetProgress;

        float targetAmp = (state == STATE_ACTIVE && !flatMode) ? 1f : 0f;
        waveAmp += (targetAmp - waveAmp) * (1f - (float) Math.exp(-dt * 0.015));
        if (Math.abs(targetAmp - waveAmp) < 0.03f) waveAmp = targetAmp;

        if (state == STATE_ACTIVE && !flatMode) {
            wavePhase += dt * 0.0075f;
        }

        float d = getResources().getDisplayMetrics().density;
        float pad = (compact ? 4f : 7f) * d;
        float cy = h * 0.5f;
        float fillX = pad + (w - pad * 2f) * Math.max(0f, Math.min(1f, displayProgress / 100f));

        // 1. Flat remaining track
        c.drawLine(pad, cy, w - pad, cy, trackPaint);

        // 2. Color-coded stroke shader
        if (state == STATE_ERROR) {
            wavePaint.setShader(null);
            wavePaint.setColor(0xFFF43F5E);
            arrowPaint.setColor(0xFFFB7185);
        } else if (state == STATE_PAUSED) {
            wavePaint.setShader(null);
            wavePaint.setColor(0xFFF59E0B);
            arrowPaint.setColor(0xFFFBBF24);
        } else if (state == STATE_COMPLETE) {
            wavePaint.setShader(null);
            wavePaint.setColor(0xFF10B981);
            arrowPaint.setColor(0xFF34D399);
        } else {
            if (lastW != w || wavePaint.getShader() == null) {
                lastW = w;
                wavePaint.setShader(new LinearGradient(
                        0, 0, w, 0,
                        new int[]{0xFF38BDF8, 0xFF6366F1, 0xFF38BDF8},
                        null, Shader.TileMode.CLAMP));
            }
            arrowPaint.setColor(0xFF7DD3FC);
        }

        // 3. Flat bar (Lite tier) or flowing squiggly sine wave (Balanced/Ultra)
        float ampPx = (compact ? 2.4f : 3.2f) * d * waveAmp;
        float freq = (compact ? 0.24f : 0.19f) / Math.max(0.5f, d);
        if (fillX > pad) {
            if (ampPx < 0.25f) {
                c.drawLine(pad, cy, fillX, cy, wavePaint);
            } else {
                wavePath.reset();
                boolean first = true;
                float step = 3.2f * d;
                for (float x = pad; x <= fillX; x += step) {
                    float y = cy + (float) Math.sin((x - pad) * freq - wavePhase) * ampPx;
                    if (first) { wavePath.moveTo(x, y); first = false; }
                    else wavePath.lineTo(x, y);
                }
                wavePath.lineTo(fillX, cy);
                c.drawPath(wavePath, wavePaint);
            }
        }

        // 4. Forward Arrow Tip
        if (fillX > pad + 2f * d && state == STATE_ACTIVE) {
            float tipY = (ampPx < 0.25f) ? cy : cy + (float) Math.sin((fillX - pad) * freq - wavePhase) * ampPx * 0.45f;
            float aSize = (compact ? 3.5f : 4.4f) * d;
            arrowPath.reset();
            arrowPath.moveTo(fillX - aSize * 0.8f, tipY - aSize * 0.78f);
            arrowPath.lineTo(fillX + aSize * 1.0f, tipY);
            arrowPath.lineTo(fillX - aSize * 0.8f, tipY + aSize * 0.78f);
            arrowPath.close();
            c.drawPath(arrowPath, arrowPaint);
        }

        // Only schedule next frame if strictly visible AND actively animating/easing
        boolean needsNext = (state == STATE_ACTIVE && !flatMode)
                || Math.abs(targetProgress - displayProgress) >= 0.35f
                || Math.abs(targetAmp - waveAmp) >= 0.03f;
        if (needsNext && isShown()) {
            removeCallbacks(nextFrameRunnable);
            if (frameIntervalMs <= 18L) {
                postInvalidateOnAnimation();
            } else {
                postDelayed(nextFrameRunnable, frameIntervalMs);
            }
        }
    }
}
