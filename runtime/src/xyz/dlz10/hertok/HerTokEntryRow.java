/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Injects an accessible HerTok Studio launch banner into TikTok's Settings screen (All Rights Reserved, @dlz10.xyz).
 */
public final class HerTokEntryRow {
    private static final String TAG_ENTRY_BANNER = "hertok_studio_entry_banner";

    private HerTokEntryRow() {}

    public static void attachIfEnabled(Activity activity) {
        if (activity == null) return;
        View root = activity.findViewById(android.R.id.content);
        if (!(root instanceof ViewGroup)) return;
        ViewGroup content = (ViewGroup) root;

        View existing = content.findViewWithTag(TAG_ENTRY_BANNER);
        if (!HerTokConfig.isStudioRowEnabled()) {
            if (existing != null) content.removeView(existing);
            return;
        }
        if (existing != null) {
            return;
        }

        content.post(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            if (content.findViewWithTag(TAG_ENTRY_BANNER) != null) return;
            View card = buildBannerCard(activity);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            int side = HerMaxShapes.dp(activity, 16);
            int bottom = HerMaxShapes.dp(activity, 20);
            lp.setMargins(side, 0, side, bottom);
            content.addView(card, lp);
        });
    }

    private static View buildBannerCard(Activity activity) {
        HerTokTheme theme = HerTokTheme.resolve(activity);
        LinearLayout row = new LinearLayout(activity);
        row.setTag(TAG_ENTRY_BANNER);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = HerMaxShapes.dp(activity, 14);
        int padV = HerMaxShapes.dp(activity, 12);
        row.setPadding(padH, padV, padH, padV);
        row.setElevation(HerMaxShapes.dpf(activity, 6));
        row.setBackground(HerMaxShapes.rippleSquircle(
                theme.surfaceElevated, theme.primaryContainer, theme.strokeSubtle, HerMaxShapes.dpf(activity, 22)));

        // Left 10-lobe scalloped badge with spark icon
        FrameLayout badgeWrap = new FrameLayout(activity);
        badgeWrap.setBackground(new HerMaxShapes.ScallopDrawable(theme.primaryAccent, 0, 10));
        ImageView icon = new ImageView(activity);
        icon.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.onPrimaryAccent));
        int icoPad = HerMaxShapes.dp(activity, 8);
        icon.setPadding(icoPad, icoPad, icoPad, icoPad);
        badgeWrap.addView(icon, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        int badgeSize = HerMaxShapes.dp(activity, 40);
        row.addView(badgeWrap, new LinearLayout.LayoutParams(badgeSize, badgeSize));

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.setMarginStart(HerMaxShapes.dp(activity, 12));

        TextView title = new TextView(activity);
        title.setText("HerTok Studio");
        title.setTextColor(theme.textPrimary);
        title.setTextSize(15f);
        title.setTypeface(Typeface.DEFAULT_BOLD);

        TextView sub = new TextView(activity);
        sub.setText("Оформление · Лента · Загрузки · @dlz10.xyz");
        sub.setTextColor(theme.textSecondary);
        sub.setTextSize(12f);

        textCol.addView(title);
        textCol.addView(sub);
        row.addView(textCol, textLp);

        TextView pill = new TextView(activity);
        pill.setText("Открыть");
        pill.setTextColor(theme.onPrimaryAccent);
        pill.setTextSize(12f);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        int pH = HerMaxShapes.dp(activity, 12);
        int pV = HerMaxShapes.dp(activity, 6);
        pill.setPadding(pH, pV, pH, pV);
        pill.setBackground(HerMaxShapes.squircleCard(theme.primaryAccent, 0, HerMaxShapes.dpf(activity, 14)));
        row.addView(pill);

        row.setOnClickListener(v -> openStudio(activity));
        return row;
    }

    public static void openStudio(Activity activity) {
        if (activity == null) return;
        try {
            Intent i = new Intent(activity, HerTokStudioActivity.class);
            activity.startActivity(i);
        } catch (Throwable ignored) {
        }
    }
}
