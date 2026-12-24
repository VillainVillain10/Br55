package com.browsez.browser;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.widget.SwitchCompat;

/**
 * Figma 2026 8pt Grid & Subtle Liquid Glass UI primitives for BrowseZ v2.0.
 */
public final class UiDrawables {

    private UiDrawables() {}

    public static int dp(Context ctx, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics()));
    }

    public static int withAlpha(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)), Color.red(color), Color.green(color), Color.blue(color));
    }

    public static GradientDrawable roundRect(int fillColor, float radiusPx, int strokeWidthPx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0) gd.setStroke(strokeWidthPx, strokeColor);
        return gd;
    }

    public static GradientDrawable topRoundRect(int fillColor, float topRadiusPx, int strokeWidthPx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadii(new float[]{topRadiusPx, topRadiusPx, topRadiusPx, topRadiusPx, 0f, 0f, 0f, 0f});
        if (strokeWidthPx > 0) gd.setStroke(strokeWidthPx, strokeColor);
        return gd;
    }

    public static GradientDrawable gradientPill(int startColor, int endColor, float radiusPx) {
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{startColor, endColor});
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    public static GradientDrawable circle(int fillColor, int strokeWidthPx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(fillColor);
        if (strokeWidthPx > 0) gd.setStroke(strokeWidthPx, strokeColor);
        return gd;
    }

    public static Drawable ripple(Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, content);
    }

    public static Drawable rippleRound(Context ctx, int fillColor, float radiusDp, int strokeColor, boolean isLight) {
        GradientDrawable bg = roundRect(fillColor, dp(ctx, radiusDp), strokeColor == 0 ? 0 : dp(ctx, 1), strokeColor);
        int rc = isLight ? Color.argb(24, 15, 23, 42) : Color.argb(36, 255, 255, 255);
        return ripple(bg, rc);
    }

    public static Drawable rippleCircle(Context ctx, int fillColor, int strokeColor, boolean isLight) {
        GradientDrawable bg = circle(fillColor, strokeColor == 0 ? 0 : dp(ctx, 1), strokeColor);
        int rc = isLight ? Color.argb(24, 15, 23, 42) : Color.argb(36, 255, 255, 255);
        return ripple(bg, rc);
    }

    public static View makeDragPill(Context ctx, Prefs.Palette pal) {
        View pill = new View(ctx);
        pill.setBackground(roundRect(withAlpha(pal.textSecondary, 90), dp(ctx, 2), 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(ctx, 36), dp(ctx, 4));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(ctx, 8);
        lp.bottomMargin = dp(ctx, 12);
        pill.setLayoutParams(lp);
        return pill;
    }

    public static void styleSwitch(SwitchCompat sw, Prefs.Palette pal) {
        int[][] states = new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}};
        int[] thumbColors = new int[]{Color.WHITE, pal.isLight ? Color.parseColor("#F8FAFC") : Color.parseColor("#94A3B8")};
        int[] trackColors = new int[]{pal.accent, pal.isLight ? Color.parseColor("#CBD5E1") : Color.parseColor("#273042")};
        sw.setThumbTintList(new ColorStateList(states, thumbColors));
        sw.setTrackTintList(new ColorStateList(states, trackColors));
    }

    public static TextView makeLabel(Context ctx, String text, float spSize, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, spSize);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    public static TextView makePillButton(Context ctx, String text, boolean primary, Prefs.Palette pal) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 16), dp(ctx, 10));
        if (primary) {
            tv.setTextColor(pal.isLight ? Color.WHITE : Color.parseColor("#050608"));
            Drawable bg = roundRect(pal.accent, dp(ctx, 22), 0, 0);
            tv.setBackground(ripple(bg, Color.argb(48, 255, 255, 255)));
        } else {
            tv.setTextColor(pal.textPrimary);
            tv.setBackground(rippleRound(ctx, pal.surfaceElevated, 22f, pal.border, pal.isLight));
        }
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    public static TextView makeChip(Context ctx, String text, int bgColor, int textColor, int borderColor) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(textColor);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(ctx, 12), dp(ctx, 6), dp(ctx, 12), dp(ctx, 6));
        tv.setBackground(roundRect(bgColor, dp(ctx, 16), borderColor == 0 ? 0 : dp(ctx, 1), borderColor));
        return tv;
    }

    public static ImageView makeIconBtn(Context ctx, int resId, int tint, int sizeDp, int padDp, String desc) {
        ImageView iv = new ImageView(ctx);
        iv.setImageResource(resId);
        iv.setColorFilter(tint);
        int p = dp(ctx, padDp);
        iv.setPadding(p, p, p, p);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setContentDescription(desc);
        int s = dp(ctx, sizeDp);
        iv.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        iv.setClickable(true);
        iv.setFocusable(true);
        return iv;
    }

    public static View makeDivider(Context ctx, Prefs.Palette pal, int vMarginDp) {
        View v = new View(ctx);
        v.setBackgroundColor(pal.border);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(ctx, 0.7f)));
        lp.topMargin = dp(ctx, vMarginDp);
        lp.bottomMargin = dp(ctx, vMarginDp);
        v.setLayoutParams(lp);
        return v;
    }

    public static GradientDrawable auroraGlowPill(Context ctx, boolean isLight) {
        int[] colors = isLight
                ? new int[]{Color.argb(54, 56, 189, 248), Color.argb(46, 99, 102, 241), Color.argb(44, 168, 85, 247)}
                : new int[]{Color.argb(66, 56, 189, 248), Color.argb(56, 99, 102, 241), Color.argb(54, 168, 85, 247)};
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors);
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(dp(ctx, 32));
        return gd;
    }
}
