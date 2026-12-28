/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Embeds a clean, native Material You 3 Expressive "Настройки HerTok" tab directly inside
 * TikTok's Settings screen (`SettingsComposeRvmpFragment.onCreateView`).
 *
 * Completely removes the old bottom floating plate — zero bottom overlay banners!
 */
public final class HerTokEntryRow {
    private static final int TAG_LEGACY_ROW = 0x7F108851;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile Runnable sActiveChromeRefresher;

    private HerTokEntryRow() {}

    public static void refreshEmbeddedChrome() {
        Runnable r = sActiveChromeRefresher;
        if (r != null) {
            MAIN.post(r);
        }
    }

    /**
     * Bytecode-hooked wrapper for `SettingsComposeRvmpFragment.onCreateView`.
     * Adds a sleek top segmented tab bar (`TikTok` | `Настройки HerTok`) directly
     * inside TikTok Settings — tapping `Настройки HerTok` switches smoothly into the
     * full Material You 3 HerTok Settings Hub without leaving the Settings screen!
     */
    public static View wrapSettingsView(Object fragment, View composeView) {
        if (composeView == null || !HerTokConfig.isStudioRowEnabled()) return composeView;
        try {
            Context ctx = composeView.getContext();
            Activity act = unwrapActivity(ctx);
            Context uiCtx = act != null ? act : ctx;
            HerTokTheme theme = HerTokTheme.resolve(uiCtx);
            float d = uiCtx.getResources().getDisplayMetrics().density;

            LinearLayout root = new LinearLayout(uiCtx);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(theme.bgCanvas);
            HerGlassEngine.markSkipAutoGlass(root);

            // Prevent double status-bar padding by handling top inset once on our root wrapper
            composeView.setFitsSystemWindows(false);

            // Clean Material You 3 Expressive top tab bar container
            LinearLayout tabHeader = new LinearLayout(uiCtx);
            tabHeader.setOrientation(LinearLayout.VERTICAL);
            tabHeader.setBackgroundColor(theme.bgCanvas);
            int topPadBase = Math.round(10 * d);
            int sidePad = Math.round(16 * d);
            int botPad = Math.round(8 * d);
            tabHeader.setPadding(sidePad, topPadBase + getStatusBarHeight(uiCtx), sidePad, botPad);

            if (Build.VERSION.SDK_INT >= 20) {
                root.setOnApplyWindowInsetsListener((v, insets) -> {
                    int st = insets.getSystemWindowInsetTop();
                    if (st > 0) {
                        tabHeader.setPadding(sidePad, st + Math.round(8 * d), sidePad, botPad);
                    }
                    // Consume top inset so TikTok's ComposeView doesn't add a duplicate status-bar gap
                    return insets.replaceSystemWindowInsets(
                            insets.getSystemWindowInsetLeft(),
                            0,
                            insets.getSystemWindowInsetRight(),
                            insets.getSystemWindowInsetBottom());
                });
            }

            // Segmented pill switcher: [ TikTok | HerTok ]
            LinearLayout segPill = new LinearLayout(uiCtx);
            segPill.setOrientation(LinearLayout.HORIZONTAL);
            segPill.setGravity(Gravity.CENTER_VERTICAL);
            float segRad = theme.isMinimal() ? 8 * d : (theme.isIosGlass() ? 11 * d : 999f);
            int segBg = theme.isIosGlass() ? (theme.isDark ? 0xFF1C1C1E : 0xFFE5E5EA) : theme.surfaceElevated;
            float segStroke = theme.isMinimal() ? Math.max(1f, 0.85f * d) : 0f;
            segPill.setBackground(HerMaxShapes.rounded(segBg, theme.strokeSubtle, segStroke, segRad));
            int segPad = Math.round((theme.isMaterialYou() ? 3.5f : 2.5f) * d);
            segPill.setPadding(segPad, segPad, segPad, segPad);

            TabItem tabTikTok = buildTabButton(uiCtx, "TikTok", 0, true, theme, d);
            TabItem tabHerTok = buildTabButton(uiCtx, "HerTok",
                    HerMaxShapes.GlyphDrawable.ICON_TUNE, false, theme, d);

            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    0, Math.round(38 * d), 1f);
            segPill.addView(tabTikTok.root, tLp);
            segPill.addView(tabHerTok.root, tLp);
            tabHeader.addView(segPill, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(tabHeader, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            View headerDivider = new View(uiCtx);
            headerDivider.setBackgroundColor(theme.hairline);
            root.addView(headerDivider, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(0.7f * d))));

            // Content container swapping seamlessly between TikTok Settings and Embedded HerTok Settings
            FrameLayout contentHost = new FrameLayout(uiCtx);
            contentHost.addView(composeView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            FrameLayout hertokPane = new FrameLayout(uiCtx);
            hertokPane.setVisibility(View.GONE);
            hertokPane.setBackgroundColor(theme.bgCanvas);
            hertokPane.setClickable(true);
            HerGlassEngine.markSkipAutoGlass(hertokPane);
            contentHost.addView(hertokPane, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            root.addView(contentHost, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            final boolean[] hertokBuilt = {false};
            final boolean[] onHerTok = {false};
            final HerTokTheme[] themeRef = {theme};

            Runnable applyChromeTheme = () -> {
                HerTokTheme t = HerTokTheme.resolve(uiCtx);
                themeRef[0] = t;
                // When showing native TikTok Settings, match TikTok's own light/dark system surface!
                int uiNight = uiCtx.getResources().getConfiguration().uiMode
                        & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
                boolean ttIsDark = (uiNight == android.content.res.Configuration.UI_MODE_NIGHT_YES);
                boolean useDarkBar = onHerTok[0] ? t.isDark : ttIsDark;
                int barCanvas = onHerTok[0] ? t.bgCanvas : (ttIsDark ? 0xFF121212 : 0xFFF8F8F8);
                int barDivider = onHerTok[0] ? t.hairline : (ttIsDark ? 0x1FFFFFFF : 0x14000000);
                int dynBg = useDarkBar
                        ? (t.isIosGlass() ? 0xFF1C1C1E : t.surfaceElevated)
                        : 0xFFE8E8ED;
                int dynFgActive = useDarkBar ? 0xFFFFFFFF : 0xFF161823;
                int dynFgIdle = useDarkBar ? 0xAAFFFFFF : 0x99161823;

                root.setBackgroundColor(barCanvas);
                tabHeader.setBackgroundColor(barCanvas);
                headerDivider.setBackgroundColor(barDivider);
                hertokPane.setBackgroundColor(t.bgCanvas);
                float dynRad = t.isMinimal() ? 8 * d : (t.isIosGlass() ? 11 * d : 999f);
                float dynStroke = t.isMinimal() ? Math.max(1f, 0.85f * d) : 0f;
                segPill.setBackground(HerMaxShapes.rounded(dynBg, t.strokeSubtle, dynStroke, dynRad));
                styleTabButtonAdaptive(tabTikTok, !onHerTok[0], t, useDarkBar, dynFgActive, dynFgIdle);
                styleTabButtonAdaptive(tabHerTok, onHerTok[0], t, useDarkBar, dynFgActive, dynFgIdle);
                applyEmbeddedWindowBars(act, onHerTok[0] ? t : null, !useDarkBar, barCanvas);
            };
            sActiveChromeRefresher = applyChromeTheme;
            applyChromeTheme.run();

            Runnable showTikTok = () -> {
                if (!onHerTok[0]) return;
                onHerTok[0] = false;
                applyChromeTheme.run();
                HerMotion.animateTogglePop(tabTikTok.root);
                hertokPane.setVisibility(View.GONE);
                composeView.setVisibility(View.VISIBLE);
                HerMotion.enter(composeView, -1f);
            };

            Runnable showHerTok = () -> {
                if (onHerTok[0]) return;
                onHerTok[0] = true;
                applyChromeTheme.run();
                HerMotion.animateTogglePop(tabHerTok.root);
                if (!hertokBuilt[0]) {
                    hertokBuilt[0] = true;
                    try {
                        View embedded = HerTokStudioActivity.buildEmbeddedSettingsView(uiCtx, showTikTok);
                        hertokPane.addView(embedded, new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    } catch (Throwable ignored) {
                        HerTokStudioActivity.launch(uiCtx);
                        showTikTok.run();
                        return;
                    }
                }
                composeView.setVisibility(View.GONE);
                hertokPane.setVisibility(View.VISIBLE);
                HerMotion.enter(hertokPane, 1f);
            };

            tabTikTok.root.setOnClickListener(v -> {
                if (HerTokConfig.isHapticsEnabled()) v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                showTikTok.run();
            });
            tabHerTok.root.setOnClickListener(v -> {
                if (HerTokConfig.isHapticsEnabled()) v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                showHerTok.run();
            });

            return root;
        } catch (Throwable ignored) {
            return composeView;
        }
    }

    private static final class TabItem {
        final LinearLayout root;
        final ImageView icon;
        final TextView label;
        final int iconType;
        TabItem(LinearLayout root, ImageView icon, TextView label, int iconType) {
            this.root = root;
            this.icon = icon;
            this.label = label;
            this.iconType = iconType;
        }
    }

    private static TabItem buildTabButton(
            Context ctx, String label, int iconType, boolean selected, HerTokTheme theme, float d) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        ImageView iv = null;
        if (iconType != 0) {
            iv = new ImageView(ctx);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(Math.round(15 * d), Math.round(15 * d));
            iLp.rightMargin = Math.round(6 * d);
            row.addView(iv, iLp);
        }
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setSingleLine(true);
        row.addView(tv);
        TabItem item = new TabItem(row, iv, tv, iconType);
        styleTabButton(item, selected, theme);
        return item;
    }

    private static void styleTabButtonAdaptive(
            TabItem item, boolean selected, HerTokTheme theme,
            boolean darkBar, int fgActive, int fgIdle) {
        item.label.setTextColor(selected ? fgActive : fgIdle);
        item.label.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
        if (selected) {
            float d = item.root.getResources().getDisplayMetrics().density;
            float rad = theme.isMinimal() ? 6 * d : (theme.isIosGlass() ? 8.5f * d : 999f);
            int selBg = darkBar
                    ? (theme.isIosGlass() ? 0xFF3A3A3C : theme.primaryContainer)
                    : 0xFFFFFFFF;
            int selStroke = darkBar ? 0x26FFFFFF : 0x14000000;
            item.root.setBackground(HerMaxShapes.rounded(selBg, selStroke, Math.max(1f, 0.7f * d), rad));
        } else {
            item.root.setBackground(null);
        }
        if (item.icon != null && item.iconType != 0) {
            int icCol = selected ? (darkBar ? theme.primaryAccent : 0xFF161823) : fgIdle;
            item.icon.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    item.iconType, icCol, !theme.isMinimal() && selected));
        }
    }

    private static void styleTabButton(TabItem item, boolean selected, HerTokTheme theme) {
        int fg = selected
                ? (theme.isIosGlass() ? theme.textPrimary : theme.onPrimaryContainer)
                : theme.textSecondary;
        item.label.setTextColor(fg);
        item.label.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
        if (selected) {
            float d = item.root.getResources().getDisplayMetrics().density;
            float rad = theme.isMinimal() ? 6 * d : (theme.isIosGlass() ? 8.5f * d : 999f);
            int selBg;
            int selStroke = 0;
            if (theme.isIosGlass()) {
                selBg = theme.isDark ? 0xFF3A3A3C : 0xFFFFFFFF;
                selStroke = theme.isDark ? 0x26FFFFFF : 0x12000000;
            } else if (theme.isMinimal()) {
                selBg = theme.primaryAccent;
            } else {
                selBg = theme.primaryContainer;
            }
            item.root.setBackground(HerMaxShapes.rounded(selBg, selStroke, Math.max(1f, 0.7f * d), rad));
            if (theme.isMinimal()) {
                item.label.setTextColor(theme.onPrimaryAccent);
            }
        } else {
            item.root.setBackground(null);
        }
        if (item.icon != null && item.iconType != 0) {
            int icCol = selected
                    ? (theme.isMinimal() ? theme.onPrimaryAccent : theme.primaryAccent)
                    : theme.textSecondary;
            item.icon.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    item.iconType, icCol, !theme.isMinimal() && selected));
        }
    }

    /**
     * Kept for ActivityLifecycle compatibility — NO floating bottom plate is ever added!
     * For legacy (non-Compose) Settings activities only, inserts a native top row if needed.
     */
    public static void attachIfEnabled(Activity activity) {
        onActivityResumed(activity);
    }

    public static void onActivityResumed(Activity activity) {
        if (activity == null || !HerTokConfig.isStudioRowEnabled()) return;
        String cls = activity.getClass().getName();
        if (cls.contains("HerTokStudio")) return;
        // SettingContainerActivity hosts SettingsComposeRvmpFragment (handled cleanly by wrapSettingsView!)
        if (cls.contains("SettingContainerActivity")) return;
        if (!cls.contains("SettingNewVersionActivity")) return;
        MAIN.postDelayed(() -> injectLegacySettingsRow(activity), 220L);
    }

    private static void injectLegacySettingsRow(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        View decor = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
        if (!(decor instanceof ViewGroup)) return;
        if (decor.findViewWithTag(TAG_LEGACY_ROW) != null) return;
        LinearLayout targetList = findScrollLinearLayout((ViewGroup) decor, 0);
        if (targetList == null) return;

        HerTokTheme theme = HerTokTheme.resolve(activity);
        float d = activity.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(activity);
        row.setTag(TAG_LEGACY_ROW);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(HerMaxShapes.rippleRounded(theme.primaryContainer, theme.ripple, 0, 0f, 20 * d));
        row.setPadding(Math.round(16 * d), Math.round(14 * d), Math.round(16 * d), Math.round(14 * d));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(Math.round(16 * d), Math.round(8 * d), Math.round(16 * d), Math.round(8 * d));

        LinearLayout txtCol = new LinearLayout(activity);
        txtCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(activity);
        title.setText(HerLang.tr("Настройки HerTok", "HerTok Settings"));
        title.setTextColor(theme.onPrimaryContainer);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        txtCol.addView(title);

        TextView sub = new TextView(activity);
        sub.setText(HerLang.tr("Лента, плеер, стили интерфейса и приватность", "Feed, player, UI styles & privacy"));
        sub.setTextColor(theme.textSecondary);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        txtCol.addView(sub);

        row.addView(txtCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView chev = new ImageView(activity);
        chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                HerMaxShapes.GlyphDrawable.ICON_CHEVRON, theme.onPrimaryContainer));
        row.addView(chev, new LinearLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d)));

        row.setOnClickListener(v -> HerTokStudioActivity.launch(activity));
        targetList.addView(row, 0, rlp);
    }

    private static LinearLayout findScrollLinearLayout(ViewGroup vg, int depth) {
        if (vg == null || depth > 10) return null;
        if (vg instanceof LinearLayout && ((LinearLayout) vg).getOrientation() == LinearLayout.VERTICAL
                && vg.getChildCount() >= 4) {
            return (LinearLayout) vg;
        }
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            if (ch instanceof ViewGroup) {
                LinearLayout hit = findScrollLinearLayout((ViewGroup) ch, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static int getStatusBarHeight(Context ctx) {
        try {
            int resId = ctx.getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (resId > 0) return ctx.getResources().getDimensionPixelSize(resId);
        } catch (Throwable ignored) {
        }
        return Math.round(28 * ctx.getResources().getDisplayMetrics().density);
    }

    private static void applyEmbeddedWindowBars(Activity act, HerTokTheme t, boolean lightBars, int barColor) {
        if (act == null) return;
        try {
            Window w = act.getWindow();
            if (w == null) return;
            w.setStatusBarColor(barColor);
            if (Build.VERSION.SDK_INT >= 21) {
                w.setNavigationBarColor(t != null ? t.bgCanvas : barColor);
            }
            if (Build.VERSION.SDK_INT >= 23) {
                View decor = w.getDecorView();
                int flags = decor.getSystemUiVisibility();
                if (lightBars) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                } else {
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    if (Build.VERSION.SDK_INT >= 26) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
                decor.setSystemUiVisibility(flags);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Activity unwrapActivity(Context ctx) {
        while (ctx instanceof ContextWrapper) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return null;
    }
}
