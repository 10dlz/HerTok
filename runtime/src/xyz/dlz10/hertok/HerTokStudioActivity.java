/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.LinearInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Modular Expressive Studio Settings UI for HerTok featuring interactive constellation mesh
 * backdrop, live glass/acrylic/MD3 surface switching, searchable 147-country region picker,
 * tactile spring navigation, and persistent restart prompt banner (All Rights Reserved, @dlz10.xyz).
 */
public final class HerTokStudioActivity extends Activity {
    private static final int PAGE_HOME = 0;
    private static final int PAGE_REGION = 1;
    private static final int PAGE_FEED = 2;
    private static final int PAGE_MEDIA = 3;
    private static final int PAGE_PRIVACY = 4;
    private static final int PAGE_APPEARANCE = 5;
    private static final int PAGE_PROFILE = 6;

    private HerTokTheme theme;
    private HerPlexusView plexus;
    private HerPlexusView.DispatchHost rootHost;
    private LinearLayout topBar;
    private TextView headerTitle;
    private ImageView backBtn;
    private ImageView emblemIcon;
    private FrameLayout pageStage;
    private LinearLayout restartBar;
    private TextView restartText;
    private TextView restartBtn;

    private int currentPage = PAGE_HOME;
    private String countryQuery = "";
    private LinearLayout countryListBox;
    private TextView regionLiveBadge;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        HerTokConfig.init(this);
        theme = HerTokTheme.resolve(this);
        buildShell();
        renderPage(PAGE_HOME, 0f, false);
        updateRestartBanner();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (plexus != null) plexus.setRunning(true);
        updateRestartBanner();
    }

    @Override
    protected void onPause() {
        if (plexus != null) plexus.setRunning(false);
        super.onPause();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (currentPage != PAGE_HOME) {
            navigateTo(PAGE_HOME, -1f);
            return;
        }
        super.onBackPressed();
    }

    // ---- Outer Shell (Plexus + Chrome + Page Stage + Restart Floating Bar) ----

    private void buildShell() {
        theme = HerTokTheme.resolve(this);
        applyWindowChrome();

        plexus = new HerPlexusView(this);
        rootHost = new HerPlexusView.DispatchHost(this, plexus);
        rootHost.setBackgroundColor(theme.bgCanvas);
        rootHost.addView(plexus, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);

        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        int hPad = dp(16);
        int topInset = resolveStatusBarHeight();
        topBar.setPadding(hPad, topInset + dp(10), hPad, dp(10));

        backBtn = new ImageView(this);
        int btnSz = dp(40);
        backBtn.setPadding(dp(9), dp(9), dp(9), dp(9));
        backBtn.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_BACK, theme.textPrimary));
        backBtn.setBackground(HerMaxShapes.rippleSquircle(
                theme.surfaceCard, (theme.primaryAccent & 0x00FFFFFF) | 0x2A000000, theme.strokeSubtle, dp(14)));
        backBtn.setClickable(true);
        backBtn.setOnClickListener(v -> onBackPressed());
        HerMotion.press(backBtn);
        topBar.addView(backBtn, new LinearLayout.LayoutParams(btnSz, btnSz));

        headerTitle = new TextView(this);
        headerTitle.setTextSize(20f);
        headerTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        headerTitle.setTextColor(theme.textPrimary);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.leftMargin = dp(14);
        topBar.addView(headerTitle, titleLp);

        FrameLayout emblemFrame = new FrameLayout(this);
        int embSz = dp(42);
        emblemFrame.setBackground(new HerMaxShapes.ScallopDrawable(theme.primaryContainer, theme.primaryAccent, 10));
        emblemIcon = new ImageView(this);
        emblemIcon.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.primaryAccent));
        emblemIcon.setPadding(dp(9), dp(9), dp(9), dp(9));
        emblemFrame.addView(emblemIcon, new FrameLayout.LayoutParams(embSz, embSz));
        emblemFrame.setClickable(true);
        emblemFrame.setOnClickListener(v -> {
            ObjectAnimator anim = ObjectAnimator.ofFloat(emblemIcon, View.ROTATION, 0f, 360f);
            anim.setDuration(640L);
            anim.setInterpolator(new LinearInterpolator());
            anim.start();
        });
        HerMotion.press(emblemFrame);
        topBar.addView(emblemFrame, new LinearLayout.LayoutParams(embSz, embSz));

        column.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        pageStage = new FrameLayout(this);
        column.addView(pageStage, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        rootHost.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Floating Restart Banner
        restartBar = new LinearLayout(this);
        restartBar.setOrientation(LinearLayout.HORIZONTAL);
        restartBar.setGravity(Gravity.CENTER_VERTICAL);
        restartBar.setPadding(dp(14), dp(10), dp(10), dp(10));
        restartBar.setBackground(HerMaxShapes.squircleCard(
                theme.primaryContainer, theme.primaryAccent, dp(22)));
        restartBar.setElevation(dp(8));

        restartText = new TextView(this);
        restartText.setText("Требуется перезапуск TikTok");
        restartText.setTextSize(13f);
        restartText.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        restartText.setTextColor(theme.textPrimary);
        restartBar.addView(restartText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        restartBtn = new TextView(this);
        restartBtn.setText("Перезапуск");
        restartBtn.setTextSize(12.5f);
        restartBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        restartBtn.setTextColor(theme.onPrimaryAccent);
        restartBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        restartBtn.setBackground(HerMaxShapes.rippleSquircle(
                theme.primaryAccent, 0x33FFFFFF, 0, dp(16)));
        restartBtn.setClickable(true);
        restartBtn.setOnClickListener(v -> restartApp());
        HerMotion.press(restartBtn);
        LinearLayout.LayoutParams rBtnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rBtnLp.leftMargin = dp(10);
        restartBar.addView(restartBtn, rBtnLp);

        FrameLayout.LayoutParams rBarLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        rBarLp.leftMargin = dp(16);
        rBarLp.rightMargin = dp(16);
        rBarLp.bottomMargin = dp(18) + resolveNavBarHeight();
        restartBar.setVisibility(View.GONE);
        rootHost.addView(restartBar, rBarLp);

        setContentView(rootHost);
    }

    private void applyWindowChrome() {
        Window w = getWindow();
        if (w == null) return;
        w.setStatusBarColor(theme.bgCanvas);
        w.setNavigationBarColor(theme.bgCanvas);
        if (Build.VERSION.SDK_INT >= 23) {
            View decor = w.getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (theme.isDark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                if (theme.isDark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    private void rethemeLive(int stayPage) {
        theme = HerTokTheme.resolve(this);
        buildShell();
        renderPage(stayPage, 0f, false);
        HerMotion.change(rootHost);
        updateRestartBanner();
    }

    private void navigateTo(int targetPage, float direction) {
        currentPage = targetPage;
        HerMotion.navigate(pageStage, direction, () -> renderPage(targetPage, direction, false));
    }

    private void renderPage(int page, float direction, boolean animateEnter) {
        currentPage = page;
        updateHeaderTitle(page);
        pageStage.removeAllViews();

        if (page == PAGE_REGION) {
            pageStage.addView(buildRegionPage(), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            ScrollView scroll = new ScrollView(this);
            scroll.setVerticalScrollBarEnabled(false);
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            int pad = dp(16);
            int extraBottom = dp(96) + resolveNavBarHeight();
            list.setPadding(pad, dp(4), pad, extraBottom);

            switch (page) {
                case PAGE_FEED:
                    buildFeedPage(list);
                    break;
                case PAGE_MEDIA:
                    buildMediaPage(list);
                    break;
                case PAGE_PRIVACY:
                    buildPrivacyPage(list);
                    break;
                case PAGE_APPEARANCE:
                    buildAppearancePage(list);
                    break;
                case PAGE_PROFILE:
                    buildProfilePage(list);
                    break;
                default:
                    buildHomePage(list);
                    break;
            }
            scroll.addView(list, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            pageStage.addView(scroll, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        if (animateEnter) {
            HerMotion.enter(pageStage, direction);
        }
    }

    private void updateHeaderTitle(int page) {
        switch (page) {
            case PAGE_REGION: headerTitle.setText("Регион и сеть"); break;
            case PAGE_FEED: headerTitle.setText("Лента и плеер"); break;
            case PAGE_MEDIA: headerTitle.setText("Загрузки и звук"); break;
            case PAGE_PRIVACY: headerTitle.setText("Приватность и чаты"); break;
            case PAGE_APPEARANCE: headerTitle.setText("Интерфейс и фичи"); break;
            case PAGE_PROFILE: headerTitle.setText("Профиль и бэкап"); break;
            default: headerTitle.setText("HerTok Studio"); break;
        }
    }

    private void updateRestartBanner() {
        if (restartBar == null) return;
        boolean need = HerTokConfig.hasPendingRestart();
        if (need && restartBar.getVisibility() != View.VISIBLE) {
            restartBar.setVisibility(View.VISIBLE);
            HerMotion.rise(restartBar);
        } else if (!need) {
            restartBar.setVisibility(View.GONE);
        }
    }

    // ---- Home Page (Hero + Quick Region + Bento Grid) ----

    private void buildHomePage(LinearLayout root) {
        // 1. Hero Expressive Card
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable heroBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{theme.primaryContainer, theme.surfaceCard});
        heroBg.setCornerRadius(dp(26));
        heroBg.setStroke(2, theme.strokeSubtle);
        hero.setBackground(heroBg);

        LinearLayout heroTop = new LinearLayout(this);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout logoMedallion = new FrameLayout(this);
        logoMedallion.setBackground(new HerMaxShapes.ScallopDrawable(theme.primaryAccent, 0, 10));
        ImageView heartIv = new ImageView(this);
        heartIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_HEART, theme.onPrimaryAccent));
        heartIv.setPadding(dp(12), dp(12), dp(12), dp(12));
        logoMedallion.addView(heartIv, new FrameLayout.LayoutParams(dp(48), dp(48)));
        heroTop.addView(logoMedallion, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout heroTextCol = new LinearLayout(this);
        heroTextCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams htLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        htLp.leftMargin = dp(14);

        TextView brandTv = new TextView(this);
        brandTv.setText("HerTok Studio");
        brandTv.setTextSize(19f);
        brandTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        brandTv.setTextColor(theme.textPrimary);
        heroTextCol.addView(brandTv);

        TextView subTv = new TextView(this);
        String nick = HerTokConfig.getCurNick();
        String uid = HerTokConfig.getCurUid();
        String subLine = "TikTok 47.2.41 · Стекло и Регион";
        if (!nick.isEmpty()) subLine = nick + (!uid.isEmpty() ? " · ID " + uid : "");
        else if (!uid.isEmpty()) subLine = "ID " + uid + " · 47.2.41";
        subTv.setText(subLine);
        subTv.setTextSize(12.5f);
        subTv.setTextColor(theme.textSecondary);
        heroTextCol.addView(subTv);
        heroTop.addView(heroTextCol, htLp);

        TextView badgePill = new TextView(this);
        badgePill.setText("v2.2.4");
        badgePill.setTextSize(11f);
        badgePill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badgePill.setTextColor(theme.badgeTint);
        badgePill.setPadding(dp(10), dp(5), dp(10), dp(5));
        badgePill.setBackground(HerMaxShapes.squircleCard(theme.badgeBg, 0, dp(12)));
        heroTop.addView(badgePill);
        hero.addView(heroTop);

        // Quick Surface Style Chips inside Hero
        hero.addView(spacer(dp(14)));
        TextView matLabel = sectionCaption("Стиль панели и интерфейса");
        hero.addView(matLabel);
        hero.addView(spacer(dp(8)));

        LinearLayout matRow = new LinearLayout(this);
        matRow.setOrientation(LinearLayout.HORIZONTAL);
        String curMode = HerTokConfig.getDesignMode();
        addChoiceChip(matRow, "Стекло", "glass".equalsIgnoreCase(curMode), () -> {
            HerTokConfig.setBoolean(HerTokConfig.KEY_NAV_GLASS, true);
            HerTokConfig.setString(HerTokConfig.KEY_DESIGN_MODE, "glass");
            rethemeLive(PAGE_HOME);
        }, true);
        addChoiceChip(matRow, "Fluent", "fluent".equalsIgnoreCase(curMode), () -> {
            HerTokConfig.setBoolean(HerTokConfig.KEY_NAV_GLASS, true);
            HerTokConfig.setString(HerTokConfig.KEY_DESIGN_MODE, "fluent");
            rethemeLive(PAGE_HOME);
        }, true);
        addChoiceChip(matRow, "MD3", "md3".equalsIgnoreCase(curMode), () -> {
            HerTokConfig.setBoolean(HerTokConfig.KEY_NAV_GLASS, false);
            HerTokConfig.setString(HerTokConfig.KEY_DESIGN_MODE, "md3");
            rethemeLive(PAGE_HOME);
        }, false);
        hero.addView(matRow);

        // Theme Mode & Accent Swatches Row
        hero.addView(spacer(dp(12)));
        LinearLayout polarRow = new LinearLayout(this);
        polarRow.setOrientation(LinearLayout.HORIZONTAL);
        polarRow.setGravity(Gravity.CENTER_VERTICAL);
        String tMode = HerTokConfig.getThemeMode();
        addChoiceChip(polarRow, "Тёмная", "dark".equals(tMode), () -> {
            HerTokConfig.setString(HerTokConfig.KEY_THEME_MODE, "dark");
            rethemeLive(PAGE_HOME);
        }, true);
        addChoiceChip(polarRow, "AMOLED", "amoled".equals(tMode), () -> {
            HerTokConfig.setString(HerTokConfig.KEY_THEME_MODE, "amoled");
            rethemeLive(PAGE_HOME);
        }, true);
        addChoiceChip(polarRow, "Светлая", "light".equals(tMode), () -> {
            HerTokConfig.setString(HerTokConfig.KEY_THEME_MODE, "light");
            rethemeLive(PAGE_HOME);
        }, false);
        hero.addView(polarRow);

        hero.addView(spacer(dp(12)));
        LinearLayout swatchRow = new LinearLayout(this);
        swatchRow.setOrientation(LinearLayout.HORIZONTAL);
        swatchRow.setGravity(Gravity.CENTER_VERTICAL);
        addSwatchPill(swatchRow, "Violet", "violet", 0xFF8F62E8);
        addSwatchPill(swatchRow, "Ocean", "ocean", 0xFF52B4FF);
        addSwatchPill(swatchRow, "Lavender", "lavender", 0xFFC79EFF);
        addSwatchPill(swatchRow, "Mono", "mono", 0xFFE2E2EA);
        hero.addView(swatchRow);

        root.addView(hero);
        root.addView(spacer(dp(14)));

        // 2. Quick Active Region Card right on Home
        HerTokConfig.RegionPreset curRegion = HerTokConfig.findRegionByIso(HerTokConfig.getRegionIso());
        String regTitle = curRegion != null
                ? (curRegion.flag() + " " + curRegion.displayName())
                : (HerTokConfig.flagEmoji(HerTokConfig.getRegionIso()) + " " + HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT));
        String regSub = HerTokConfig.isRegionEnabled()
                ? ("Активно: " + HerTokConfig.getRegionCarrier() + " · " + HerTokConfig.getRegionOperator() + " (нажми чтобы сменить)")
                : "Подмена отключена (используется SIM устройства)";

        LinearLayout regCard = new LinearLayout(this);
        regCard.setOrientation(LinearLayout.HORIZONTAL);
        regCard.setGravity(Gravity.CENTER_VERTICAL);
        regCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        regCard.setBackground(HerMaxShapes.rippleSquircle(
                theme.surfaceCard, (theme.primaryAccent & 0x00FFFFFF) | 0x22000000, theme.strokeSubtle, dp(22)));
        regCard.setClickable(true);
        regCard.setOnClickListener(v -> navigateTo(PAGE_REGION, 1f));
        HerMotion.press(regCard);

        LinearLayout regText = new LinearLayout(this);
        regText.setOrientation(LinearLayout.VERTICAL);
        TextView regTitleTv = new TextView(this);
        regTitleTv.setText(regTitle);
        regTitleTv.setTextSize(16f);
        regTitleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        regTitleTv.setTextColor(theme.textPrimary);
        regText.addView(regTitleTv);

        TextView regSubTv = new TextView(this);
        regSubTv.setText(regSub);
        regSubTv.setTextSize(12f);
        regSubTv.setTextColor(theme.textSecondary);
        regText.addView(regSubTv);
        regCard.addView(regText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        HerMaxSwitch regQuickSw = new HerMaxSwitch(this, theme, HerTokConfig.isRegionEnabled());
        regQuickSw.setOnToggleListener(on -> {
            HerTokConfig.setBoolean(HerTokConfig.KEY_REGION_ENABLED, on);
            regSubTv.setText(on
                    ? ("Активно: " + HerTokConfig.getRegionCarrier() + " · " + HerTokConfig.getRegionOperator())
                    : "Подмена отключена (используется SIM устройства)");
            updateRestartBanner();
        });
        regCard.addView(regQuickSw);
        root.addView(regCard);
        root.addView(spacer(dp(16)));

        // 3. Bento Grid (2 columns x 3 rows)
        TextView catHead = sectionCaption("Разделы настроек");
        root.addView(catHead);
        root.addView(spacer(dp(10)));

        root.addView(buildBentoPair(
                HerMaxShapes.GlyphDrawable.ICON_GLOBE,
                "Регион и сеть",
                HerTokConfig.REGION_PRESETS.size() + " стран · Freeze",
                PAGE_REGION,
                HerMaxShapes.GlyphDrawable.ICON_SPARK,
                "Лента и плеер",
                "Реклама, даты, 120 Гц",
                PAGE_FEED));
        root.addView(spacer(dp(10)));

        root.addView(buildBentoPair(
                HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                "Загрузки и звук",
                "Без знака, фото, ссылки",
                PAGE_MEDIA,
                HerMaxShapes.GlyphDrawable.ICON_SHIELD,
                "Приватность и чаты",
                "Призрак, удаления, серии",
                PAGE_PRIVACY));
        root.addView(spacer(dp(10)));

        root.addView(buildBentoPair(
                HerMaxShapes.GlyphDrawable.ICON_COG,
                "Интерфейс и фичи",
                "Капсула, профиль, A/B",
                PAGE_APPEARANCE,
                HerMaxShapes.GlyphDrawable.ICON_BADGE,
                "Профиль и бэкап",
                "Значки, JSON, система",
                PAGE_PROFILE));
    }

    private LinearLayout buildBentoPair(
            int icon1, String title1, String sub1, int page1,
            int icon2, String title2, String sub2, int page2) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout c1 = buildBentoTile(icon1, title1, sub1, page1);
        LinearLayout c2 = buildBentoTile(icon2, title2, sub2, page2);

        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = dp(5);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.leftMargin = dp(5);
        row.addView(c1, lp1);
        row.addView(c2, lp2);
        return row;
    }

    private LinearLayout buildBentoTile(int iconType, String title, String subtitle, int targetPage) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(HerMaxShapes.rippleSquircle(
                theme.surfaceCard, (theme.primaryAccent & 0x00FFFFFF) | 0x24000000, theme.strokeSubtle, dp(22)));
        card.setClickable(true);
        card.setOnClickListener(v -> navigateTo(targetPage, 1f));
        HerMotion.press(card);

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(new HerMaxShapes.ScallopDrawable(theme.primaryContainer, 0, 10));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, theme.primaryAccent));
        iv.setPadding(dp(8), dp(8), dp(8), dp(8));
        badge.addView(iv, new FrameLayout.LayoutParams(dp(38), dp(38)));
        card.addView(badge, new LinearLayout.LayoutParams(dp(38), dp(38)));

        card.addView(spacer(dp(12)));
        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextSize(15f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tTv.setTextColor(theme.textPrimary);
        card.addView(tTv);

        card.addView(spacer(dp(3)));
        TextView sTv = new TextView(this);
        sTv.setText(subtitle);
        sTv.setTextSize(11.5f);
        sTv.setTextColor(theme.textSecondary);
        card.addView(sTv);
        return card;
    }

    // ---- Page 1: Region Picker (Non-Destroying Sticky Search + 147 Countries) ----

    private View buildRegionPage() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);

        LinearLayout fixedHeader = new LinearLayout(this);
        fixedHeader.setOrientation(LinearLayout.VERTICAL);
        fixedHeader.setPadding(pad, dp(4), pad, dp(10));

        // Master Switch Card
        LinearLayout masterCard = new LinearLayout(this);
        masterCard.setOrientation(LinearLayout.VERTICAL);
        masterCard.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.strokeSubtle, dp(20)));
        masterCard.setPadding(dp(14), dp(12), dp(14), dp(12));

        addSwitchInside(masterCard,
                "Обход блокировок и регион SIM",
                "По умолчанию Нидерланды (NL / KPN) — решает проблему старого ленточного кэша",
                HerTokConfig.KEY_REGION_ENABLED,
                HerTokConfig.isRegionEnabled(),
                () -> {
                    updateRegionStatusBadge();
                    updateRestartBanner();
                });

        regionLiveBadge = new TextView(this);
        regionLiveBadge.setTextSize(11.5f);
        regionLiveBadge.setTextColor(theme.badgeTint);
        regionLiveBadge.setPadding(dp(10), dp(6), dp(10), dp(6));
        regionLiveBadge.setBackground(HerMaxShapes.squircleCard(theme.badgeBg, 0, dp(10)));
        updateRegionStatusBadge();
        LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lbLp.topMargin = dp(8);
        masterCard.addView(regionLiveBadge, lbLp);
        fixedHeader.addView(masterCard);

        fixedHeader.addView(spacer(dp(10)));

        // Sticky Search Input (NEVER destroyed on keystroke -> preserves keyboard & focus)
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(dp(14), dp(4), dp(10), dp(4));
        searchRow.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, dp(18)));

        EditText searchInput = new EditText(this);
        searchInput.setHint("Поиск по названию, коду (nl, us, kz) или оператору…");
        searchInput.setHintTextColor(theme.textSecondary);
        searchInput.setTextColor(theme.textPrimary);
        searchInput.setTextSize(14f);
        searchInput.setSingleLine(true);
        searchInput.setBackground(null);
        searchInput.setText(countryQuery);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                countryQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                populateCountryList();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        searchRow.addView(searchInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView customBtn = new TextView(this);
        customBtn.setText("Свой");
        customBtn.setTextSize(12f);
        customBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        customBtn.setTextColor(theme.onPrimaryAccent);
        customBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        customBtn.setBackground(HerMaxShapes.rippleSquircle(theme.primaryAccent, 0x33FFFFFF, 0, dp(12)));
        customBtn.setClickable(true);
        customBtn.setOnClickListener(v -> showCustomRegionDialog());
        HerMotion.press(customBtn);
        searchRow.addView(customBtn);
        fixedHeader.addView(searchRow);

        root.addView(fixedHeader);

        ScrollView scroller = new ScrollView(this);
        scroller.setVerticalScrollBarEnabled(false);
        countryListBox = new LinearLayout(this);
        countryListBox.setOrientation(LinearLayout.VERTICAL);
        countryListBox.setPadding(pad, dp(2), pad, dp(96) + resolveNavBarHeight());
        populateCountryList();
        scroller.addView(countryListBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroller, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private void updateRegionStatusBadge() {
        if (regionLiveBadge == null) return;
        String activeIso = HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT);
        String frozenIso = HerTokConfig.getFrozenRegionIso().toUpperCase(Locale.ROOT);
        if (!HerTokConfig.isRegionEnabled()) {
            regionLiveBadge.setText("Подмена выключена · Выбрана страна в кэше: " + activeIso);
        } else if (HerTokConfig.hasPendingRestart()) {
            regionLiveBadge.setText("Выбрано: " + HerTokConfig.flagEmoji(activeIso) + " " + activeIso
                    + " · В этом запуске ещё действует: " + frozenIso + " (нажмите Перезапуск)");
        } else {
            regionLiveBadge.setText("Действует сейчас: " + HerTokConfig.flagEmoji(frozenIso) + " "
                    + frozenIso + " · " + HerTokConfig.getFrozenRegionCarrier()
                    + " (" + HerTokConfig.getFrozenRegionOperator() + ")");
        }
    }

    private void populateCountryList() {
        if (countryListBox == null) return;
        countryListBox.removeAllViews();

        List<HerTokConfig.RegionPreset> sorted = new ArrayList<>(HerTokConfig.REGION_PRESETS);
        String selectedIso = HerTokConfig.getRegionIso();
        Collections.sort(sorted, (a, b) -> {
            boolean sa = a.iso.equalsIgnoreCase(selectedIso);
            boolean sb = b.iso.equalsIgnoreCase(selectedIso);
            if (sa != sb) return sa ? -1 : 1;
            return a.displayName().compareToIgnoreCase(b.displayName());
        });

        int shown = 0;
        for (HerTokConfig.RegionPreset p : sorted) {
            String localized = p.displayName();
            if (!countryQuery.isEmpty()) {
                boolean match = localized.toLowerCase(Locale.ROOT).contains(countryQuery)
                        || p.label.toLowerCase(Locale.ROOT).contains(countryQuery)
                        || p.iso.toLowerCase(Locale.ROOT).contains(countryQuery)
                        || p.carrierName.toLowerCase(Locale.ROOT).contains(countryQuery)
                        || p.operatorCode.contains(countryQuery);
                if (!match) continue;
            }
            boolean isChosen = HerTokConfig.isRegionEnabled() && p.iso.equalsIgnoreCase(selectedIso);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(14), dp(11), dp(14), dp(11));
            item.setBackground(HerMaxShapes.rippleSquircle(
                    isChosen ? theme.primaryContainer : theme.surfaceCard,
                    (theme.primaryAccent & 0x00FFFFFF) | 0x24000000,
                    isChosen ? theme.primaryAccent : theme.strokeSubtle,
                    dp(16)));
            item.setClickable(true);
            item.setOnClickListener(v -> {
                HerTokConfig.applyRegionPreset(p.iso);
                updateRegionStatusBadge();
                updateRestartBanner();
                populateCountryList();
                Toast.makeText(this, p.flag() + " " + p.displayName() + " — примените перезапуском", Toast.LENGTH_SHORT).show();
            });
            HerMotion.press(item);

            TextView flagTv = new TextView(this);
            flagTv.setText(p.flag());
            flagTv.setTextSize(22f);
            flagTv.setPadding(0, 0, dp(12), 0);
            item.addView(flagTv);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView nameTv = new TextView(this);
            nameTv.setText(localized);
            nameTv.setTextSize(14.5f);
            nameTv.setTypeface(Typeface.create("sans-serif-medium", isChosen ? Typeface.BOLD : Typeface.NORMAL));
            nameTv.setTextColor(theme.textPrimary);
            col.addView(nameTv);

            TextView metaTv = new TextView(this);
            metaTv.setText(p.iso.toUpperCase(Locale.ROOT) + " · " + p.carrierName + " · " + p.operatorCode);
            metaTv.setTextSize(11.5f);
            metaTv.setTextColor(theme.textSecondary);
            col.addView(metaTv);
            item.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (isChosen) {
                TextView checkTv = new TextView(this);
                checkTv.setText("✓");
                checkTv.setTextSize(14f);
                checkTv.setTypeface(Typeface.DEFAULT_BOLD);
                checkTv.setTextColor(theme.onPrimaryAccent);
                checkTv.setGravity(Gravity.CENTER);
                checkTv.setBackground(HerMaxShapes.squircleCard(theme.primaryAccent, 0, dp(12)));
                item.addView(checkTv, new LinearLayout.LayoutParams(dp(26), dp(26)));
            }

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            countryListBox.addView(item, lp);
            shown++;
        }

        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText("Страна не найдена по запросу «" + countryQuery + "»");
            empty.setTextColor(theme.textSecondary);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(32), dp(16), dp(32));
            countryListBox.addView(empty);
        }
    }

    private void showCustomRegionDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(10), dp(20), dp(10));

        EditText isoEt = new EditText(this);
        isoEt.setHint("ISO (2 буквы, напр. nl)");
        isoEt.setText(HerTokConfig.getRegionIso());
        form.addView(isoEt);

        EditText opEt = new EditText(this);
        opEt.setHint("MCC+MNC (напр. 20408)");
        opEt.setText(HerTokConfig.getRegionOperator());
        form.addView(opEt);

        EditText carEt = new EditText(this);
        carEt.setHint("Оператор (напр. KPN)");
        carEt.setText(HerTokConfig.getRegionCarrier());
        form.addView(carEt);

        new AlertDialog.Builder(this)
                .setTitle("Свой SIM / Оператор")
                .setView(form)
                .setPositiveButton("Сохранить", (d, w) -> {
                    HerTokConfig.setBoolean(HerTokConfig.KEY_REGION_ENABLED, true);
                    HerTokConfig.setString(HerTokConfig.KEY_REGION_ISO, isoEt.getText().toString().trim());
                    HerTokConfig.setString(HerTokConfig.KEY_REGION_OPERATOR, opEt.getText().toString().trim());
                    HerTokConfig.setString(HerTokConfig.KEY_REGION_CARRIER, carEt.getText().toString().trim());
                    updateRegionStatusBadge();
                    updateRestartBanner();
                    populateCountryList();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    // ---- Page 2: Feed, Rail, Dates, Speed & BurnEye ----

    private void buildFeedPage(LinearLayout root) {
        LinearLayout filterGroup = createGroupCard(root, "Фильтрация ленты и поиск");
        addSwitchInside(filterGroup, "Убрать всю рекламу", "Блокирует рекламные видео, баннеры, сплеш и поиск", HerTokConfig.KEY_AD_BLOCK, HerTokConfig.isAdBlockEnabled(), this::updateRestartBanner);
        addSwitchInside(filterGroup, "Скрывать прямые эфиры (LIVE)", "Убирает трансляции из рекомендаций", HerTokConfig.KEY_HIDE_LIVE, HerTokConfig.isHideLive(), null);
        addSwitchInside(filterGroup, "Скрывать фото-карусели", "Оставляет только видеоролики", HerTokConfig.KEY_HIDE_PHOTOS, HerTokConfig.isHidePhotos(), null);
        addSwitchInside(filterGroup, "Скрывать истории", "Убирает кружки и сторис из ленты", HerTokConfig.KEY_HIDE_STORIES, HerTokConfig.isHideStories(), null);
        addSwitchInside(filterGroup, "Скрывать репосты", "Убирает перепосты других людей", HerTokConfig.KEY_HIDE_REPOSTS, HerTokConfig.isHideReposts(), null);
        addAgeStepperInside(filterGroup);
        addActionInside(filterGroup, "Чёрный список слов и ников", blacklistSummary(), () -> showBlacklistDialog(filterGroup));

        LinearLayout uiGroup = createGroupCard(root, "Даты постов и боковая панель");
        addSwitchInside(uiGroup, "Дата публикации + флаг страны", "Неинвазивно в родной строке времени под автором (клик = подробности)", HerTokConfig.KEY_SHOW_DATES, HerTokConfig.isShowDates(), null);
        addSwitchInside(uiGroup, "Скруглять углы карточек", "8dp контур на обложках в сетке профиля", HerTokConfig.KEY_CARD_CORNERS, HerTokConfig.isCardCorners(), null);
        addSwitchInside(uiGroup, "Дзен-режим ленты (скрыть правый ряд)", "Чистое видео без кнопок справа", HerTokConfig.KEY_ZEN_FEED, HerTokConfig.isZenFeed(), null);
        addSwitchInside(uiGroup, "Скрыть кнопку Лайк", "Убирает иконку сердца", HerTokConfig.KEY_HIDE_DIGG, HerTokConfig.isHideDigg(), null);
        addSwitchInside(uiGroup, "Скрыть кнопку Комментарии", "Убирает облачко комментариев", HerTokConfig.KEY_HIDE_COMMENT_BTN, HerTokConfig.isHideCommentBtn(), null);
        addSwitchInside(uiGroup, "Скрыть кнопку Избранное", "Убирает закладку", HerTokConfig.KEY_HIDE_FAV_BTN, HerTokConfig.isHideFavBtn(), null);
        addSwitchInside(uiGroup, "Скрыть кнопку Поделиться", "Убирает стрелку пересылки", HerTokConfig.KEY_HIDE_SHARE_BTN, HerTokConfig.isHideShareBtn(), null);

        LinearLayout playGroup = createGroupCard(root, "Плеер, скорость и OLED-защита");
        addSwitchInside(playGroup, "Макс. герцовка экрана (120 Гц)", "Принудительно запрашивает максимальный DisplayMode", HerTokConfig.KEY_LOCK_HIGH_HZ, HerTokConfig.isLockHighHz(), null);
        addSwitchInside(playGroup, "Автопрокрутка ленты", "Переключает на следующее видео по окончании", HerTokConfig.KEY_AUTO_SCROLL, HerTokConfig.isAutoScroll(), null);
        addSwitchInside(playGroup, "Фиксация 2x (удержание + свайп)", "Включает нативный lock ускорения по удержанию", HerTokConfig.KEY_SPEED_LOCK, HerTokConfig.isSpeedLock(), this::updateRestartBanner);
        addFloatSliderInside(playGroup, "Скорость по умолчанию", HerTokConfig.KEY_DEFAULT_SPEED, HerTokConfig.getDefaultSpeed(), 0.5f, 3.0f, 0.25f, "x");
        addFloatSliderInside(playGroup, "Скорость при удержании", HerTokConfig.KEY_HOLD_SPEED, HerTokConfig.getHoldSpeed(), 1.25f, 4.0f, 0.25f, "x");
        addSwitchInside(playGroup, "Волнистый ползунок (Wavy Seek)", "Живая синусоида на полосе прогресса", HerTokConfig.KEY_WAVY_SEEK, HerTokConfig.isWavySeek(), null);
        addSwitchInside(playGroup, "Отключить HDR10 в плеере", "Снимает избыточную пиковую яркость экрана", HerTokConfig.KEY_DISABLE_HDR, HerTokConfig.isDisableHdr(), null);
        addSwitchInside(playGroup, "SponsorSkip (пропуск рекламы)", "Автопропуск интеграций и вступлений", HerTokConfig.KEY_SPONSOR_SKIP, HerTokConfig.isSponsorSkip(), null);
        addSwitchInside(playGroup, "Уведомление SponsorSkip", "Показывать плашку с кнопкой возврата", HerTokConfig.KEY_SPONSOR_TOAST, HerTokConfig.isSponsorToast(), null);
        addIntSliderInside(playGroup, "Пропуск интро (сек)", HerTokConfig.KEY_SKIP_INTRO_SEC, HerTokConfig.getSkipIntroSec(), 0, 20, "с");
        addSwitchInside(playGroup, "Защита OLED от выгорания (BurnEye)", "Приглушает статичный оверлей и панель навигации", HerTokConfig.KEY_BURN_EYE, HerTokConfig.isBurnEye(), null);
        addIntSliderInside(playGroup, "Уровень приглушения BurnEye", HerTokConfig.KEY_BURN_EYE_LEVEL, HerTokConfig.getBurnEyeLevel(), 10, 80, "%");
    }

    // ---- Page 3: Downloads & Media ----

    private void buildMediaPage(LinearLayout root) {
        LinearLayout card = createGroupCard(root, "Загрузки без водяных знаков и аудио");
        addSwitchInside(card, "Видео без водяного знака", "Выбирает оригинал или чистый H264/ByteVC1 поток", HerTokConfig.KEY_WATERMARK_FREE, HerTokConfig.isWatermarkFree(), null);
        addSwitchInside(card, "Разблокировать сохранение везде", "Снимает запреты автора, ACL и сервера на скачивание", HerTokConfig.KEY_UNLOCK_DOWNLOADS, HerTokConfig.isUnlockDownloads(), null);
        addSwitchInside(card, "Фото-слайдшоу без водяного знака", "Сохраняет чистые оригиналы фото", HerTokConfig.KEY_REMOVE_PHOTO_WM, HerTokConfig.isRemovePhotoWm(), null);
        addSwitchInside(card, "Картинки из комментариев без знака", "Очищает вложения комментариев", HerTokConfig.KEY_REMOVE_COMMENT_WM, HerTokConfig.isRemoveCommentWm(), null);
        addSwitchInside(card, "Разблокировать любую музыку", "Включает воспроизведение и использование ограниченных треков", HerTokConfig.KEY_UNLOCK_MUSIC, HerTokConfig.isUnlockMusic(), null);
        addSwitchInside(card, "Чистые ссылки при пересылке", "Удаляет UTM / tracking-параметры при копировании", HerTokConfig.KEY_CLEAN_LINKS, HerTokConfig.isCleanLinks(), null);
    }

    // ---- Page 4: Privacy & Comments ----

    private void buildPrivacyPage(LinearLayout root) {
        LinearLayout ghostCard = createGroupCard(root, "Приватность и режим призрака");
        addSwitchInside(ghostCard, "Скрыть чтение сообщений", "Не отправляет отчёт Прочитано в ЛС", HerTokConfig.KEY_GHOST_READ, HerTokConfig.isGhostRead(), null);
        addSwitchInside(ghostCard, "Скрыть статус «Печатает…»", "Не передаёт индикатор набора текста", HerTokConfig.KEY_GHOST_TYPING, HerTokConfig.isGhostTyping(), null);
        addSwitchInside(ghostCard, "Скрыть просмотры профилей", "Не оставляет след в истории гостей профиля", HerTokConfig.KEY_GHOST_PROFILE, HerTokConfig.isGhostProfile(), null);
        addSwitchInside(ghostCard, "Анонимный просмотр историй", "Не отправляет счётчик просмотра сторис", HerTokConfig.KEY_GHOST_STORY, HerTokConfig.isGhostStory(), null);
        addSwitchInside(ghostCard, "Сохранять удалённые сообщения", "Перехватывает отзыв сообщения собеседником", HerTokConfig.KEY_KEEP_RECALLED, HerTokConfig.isKeepRecalled(), null);
        addSwitchInside(ghostCard, "Мониторинг серий огоньков", "Следит за статусом серий с друзьями", HerTokConfig.KEY_STREAKS_MONITOR, HerTokConfig.isStreaksMonitor(), null);

        LinearLayout cmtCard = createGroupCard(root, "Комментарии и взаимодействия");
        addSwitchInside(cmtCard, "Копирование текста комментариев", "Долгое нажатие копирует любой комментарий", HerTokConfig.KEY_COMMENT_COPY, HerTokConfig.isCommentCopy(), null);
        addSwitchInside(cmtCard, "Сохранение стикеров", "Позволяет сохранять стикеры из чатов и комментов", HerTokConfig.KEY_SAVE_STICKERS, HerTokConfig.isSaveStickers(), null);
        addSwitchInside(cmtCard, "Голосовые комментарии", "Открывает A/B эксперимент голосовых ответов", HerTokConfig.KEY_VOICE_COMMENTS, HerTokConfig.isVoiceComments(), this::updateRestartBanner);
        addSwitchInside(cmtCard, "Мульти-фото в комментариях", "Разрешает прикреплять фото к комментариям", HerTokConfig.KEY_COMMENT_PHOTOS, HerTokConfig.isCommentPhotos(), this::updateRestartBanner);
        addSwitchInside(cmtCard, "Репост комментариев", "Открывает кнопку репоста прямо для комментария", HerTokConfig.KEY_COMMENT_REPOST, HerTokConfig.isCommentRepost(), this::updateRestartBanner);
        addSwitchInside(cmtCard, "Автоперевод комментариев", "Добавляет кнопку перевода всех комментариев", HerTokConfig.KEY_TRANSLATE_COMMENTS, HerTokConfig.isTranslateComments(), this::updateRestartBanner);
    }

    // ---- Page 5: UI, Glass & Experiments ----

    private void buildAppearancePage(LinearLayout root) {
        LinearLayout glassCard = createGroupCard(root, "Нижняя панель и эффект стекла");
        addSwitchInside(glassCard, "Капсульная панель навигации", "Рисует обновлённую панель с Vector-иконками и аватаркой", HerTokConfig.KEY_NAV_CAPSULE, HerTokConfig.isNavCapsule(), null);
        addSwitchInside(glassCard, "Режим Liquid Glass (линза + перетаскивание)", "Перетаскивайте активную каплю пальцем по вкладкам", HerTokConfig.KEY_NAV_GLASS, HerTokConfig.isNavGlass(), () -> {
            HerTokConfig.setString(HerTokConfig.KEY_DESIGN_MODE, HerTokConfig.isNavGlass() ? "glass" : "md3");
            updateRestartBanner();
        });
        addSwitchInside(glassCard, "Живой фон RenderEffect (AGSL 12+)", "Нативное размытие видео и ленты в реальном времени под панелью", HerTokConfig.KEY_LIVE_GLASS, HerTokConfig.isLiveGlass(), this::updateRestartBanner);
        addSwitchInside(glassCard, "Не прятать панель при BurnEye", "Оставляет док видимым, не сдвигая при тусклом режиме", HerTokConfig.KEY_NAV_KEEP_DIMMED, HerTokConfig.isNavKeepDimmed(), null);
        addSwitchInside(glassCard, "Пункт HerTok Studio в настройках TikTok", "Интегрируется прямо внутрь Compose-списка настроек", HerTokConfig.KEY_STUDIO_ROW, HerTokConfig.isStudioRowEnabled(), this::updateRestartBanner);
        addSwitchInside(glassCard, "Акцентный цвет темы в элементах UI", "Красит элементы плеера и диалогов под выбранную тему", HerTokConfig.KEY_ACCENT_ENABLED, HerTokConfig.isAccentEnabled(), null);
        addSwitchInside(glassCard, "Красить системные бары", "Синхронизирует цвета статус- и нав-бара", HerTokConfig.KEY_SYS_BARS, HerTokConfig.isSysBars(), null);

        LinearLayout abCard = createGroupCard(root, "Профиль, авторизоция и эксперименты");
        addSwitchInside(abCard, "Новый дизайн профиля", "Выравнивание шапки профиля слева (A/B)", HerTokConfig.KEY_NEW_PROFILE, HerTokConfig.isNewProfile(), this::updateRestartBanner);
        addSwitchInside(abCard, "Обложка-баннер в профиле", "Открывает настройку фона шапки профиля", HerTokConfig.KEY_PROFILE_BANNER, HerTokConfig.isProfileBanner(), this::updateRestartBanner);
        addSwitchInside(abCard, "Свои репосты в профиле", "Включает self-repost флаг", HerTokConfig.KEY_SELF_REPOST, HerTokConfig.isSelfRepost(), this::updateRestartBanner);
        addSwitchInside(abCard, "Хештеги без ограничений", "Снимает лимит хештегов при публикации", HerTokConfig.KEY_HASHTAGS_UNLIMITED, HerTokConfig.isHashtagsUnlimited(), this::updateRestartBanner);
        addSwitchInside(abCard, "Скрывать запросы на Push", "Блокирует системный баннер включения уведомлений", HerTokConfig.KEY_BLOCK_PUSH_NAG, HerTokConfig.isBlockPushNag(), null);
        addSwitchInside(abCard, "Google Вход через браузер", "Безопасный OAuth fallback если GMS отклоняет подпись", HerTokConfig.KEY_GOOGLE_AUTH_FALLBACK, HerTokConfig.isGoogleAuthFallback(), null);
    }

    // ---- Page 6: Profile, Badges & JSON Backup ----

    private void buildProfilePage(LinearLayout root) {
        LinearLayout accCard = createGroupCard(root, "Аккаунт и статистика сессии");
        HerTokBadges.AccountSnapshot snap = HerTokBadges.resolveCurrentAccount();
        String uid = (snap.uid != null && !snap.uid.isEmpty()) ? snap.uid : HerTokConfig.getCurUid();
        String handle = (snap.handle != null && !snap.handle.isEmpty()) ? snap.handle : HerTokConfig.getCurHandle();
        String nick = (snap.nickname != null && !snap.nickname.isEmpty()) ? snap.nickname : HerTokConfig.getCurNick();
        addActionInside(accCard,
                nick.isEmpty() ? "Пользователь TikTok" : nick,
                "@" + (handle.isEmpty() ? "—" : handle) + " · UID: " + (uid.isEmpty() ? "не определён" : uid) + " (нажми чтобы скопировать)",
                () -> {
                    copyToClipboard("HerTok UID", uid.isEmpty() ? "0" : uid);
                    Toast.makeText(this, "UID скопирован", Toast.LENGTH_SHORT).show();
                });
        addActionInside(accCard,
                "Заблокировано рекламы в сессии: " + HerTokHooks.getBlockedAdsCount(),
                "Объекты рекламы в ленте, поиске и сплеш-скринах",
                null);

        HerTokBadges.ensureLoaded();
        HerTokBadges.GrantRecord myGrant = HerTokBadges.getValidGrantByTarget(uid.isEmpty() ? handle : uid);
        String myBadgesStr = myGrant != null
                ? ("Твои значки: " + HerTokBadges.formatMaskRussian(myGrant.mask))
                : "У текущего аккаунта значков пока нет";

        LinearLayout badgeCard = createGroupCard(root, "Значки HerTok (Живое облако)");
        addSwitchInside(badgeCard, "Показывать значки в TikTok", "Авто-синк каждые 45с · " + HerTokBadges.getLastSyncSummary(), HerTokConfig.KEY_BADGES_ENABLED, HerTokConfig.isBadgesEnabled(), null);
        addActionInside(badgeCard,
                "Обновить значки из облака",
                myBadgesStr + " · Активных в базе: " + HerTokBadges.activeHoldersCount(),
                () -> HerTokBadges.syncBadgesAsync(handle.isEmpty() ? uid : handle, (ok, msg, list) -> {
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                    renderPage(PAGE_PROFILE, 0f, false);
                }));
        String adminTitle = HerTokBadges.isAdminUnlocked()
                ? "Админ-панель значков (разблокировано)"
                : "Выдача значков (Вход для админа)";
        String adminSub = HerTokBadges.isAdminUnlocked()
                ? "Выдать, изменить или снять значки по @username или UID"
                : "Введи пароль владельца для управления значками с телефона";
        addActionInside(badgeCard,
                adminTitle,
                adminSub,
                () -> HerTokBadges.openAdminManagerOrUnlock(
                        this,
                        !uid.isEmpty() ? uid : handle,
                        () -> renderPage(PAGE_PROFILE, 0f, false)));

        LinearLayout bkCard = createGroupCard(root, "Резервная копия и диагностика");
        addActionInside(bkCard,
                "Экспортировать настройки (JSON)",
                "Копирует текущую конфигурацию в буфер обмена",
                () -> {
                    copyToClipboard("HerTok Settings JSON", HerTokConfig.exportSettingsJson());
                    Toast.makeText(this, "JSON скопирован в буфер", Toast.LENGTH_SHORT).show();
                });
        addActionInside(bkCard,
                "Импортировать настройки (JSON)",
                "Восстановить параметры из текста JSON",
                this::showImportJsonDialog);
        addActionInside(bkCard,
                "Принудительный перезапуск TikTok",
                "Завершить текущий процесс и открыть приложение заново",
                this::restartApp);
    }

    // ---- Reusable Expressive Components ----

    private LinearLayout createGroupCard(LinearLayout parent, String heading) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);

        TextView label = sectionCaption(heading);
        label.setPadding(dp(4), 0, 0, dp(8));
        wrapper.addView(label);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.strokeSubtle, dp(22)));
        box.setPadding(dp(14), dp(8), dp(14), dp(8));
        wrapper.addView(box);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(16);
        parent.addView(wrapper, lp);
        return box;
    }

    private TextView sectionCaption(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(theme.primaryAccent);
        return tv;
    }

    private void addChoiceChip(LinearLayout parent, String label, boolean selected, Runnable onClick, boolean gapRight) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        tv.setTextColor(selected ? theme.onPrimaryAccent : theme.textPrimary);
        tv.setBackground(HerMaxShapes.rippleSquircle(
                selected ? theme.primaryAccent : theme.surfaceElevated,
                0x30FFFFFF,
                selected ? 0 : theme.strokeSubtle,
                dp(14)));
        tv.setClickable(true);
        tv.setOnClickListener(v -> onClick.run());
        HerMotion.press(tv);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (gapRight) lp.rightMargin = dp(8);
        parent.addView(tv, lp);
    }

    private void addSwatchPill(LinearLayout parent, String name, String presetKey, int dotColor) {
        boolean active = presetKey.equals(HerTokConfig.getThemePreset());
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(8), dp(7), dp(8), dp(7));
        pill.setBackground(HerMaxShapes.rippleSquircle(
                active ? theme.primaryContainer : theme.surfaceElevated,
                0x28FFFFFF,
                active ? theme.primaryAccent : theme.strokeSubtle,
                dp(14)));
        pill.setClickable(true);
        pill.setOnClickListener(v -> {
            HerTokConfig.setString(HerTokConfig.KEY_THEME_PRESET, presetKey);
            rethemeLive(PAGE_HOME);
        });
        HerMotion.press(pill);

        View dot = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(dotColor);
        dot.setBackground(d);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(12), dp(12));
        dLp.rightMargin = dp(5);
        pill.addView(dot, dLp);

        TextView tv = new TextView(this);
        tv.setText(name);
        tv.setTextSize(11f);
        tv.setTextColor(theme.textPrimary);
        tv.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
        pill.addView(tv);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (!"mono".equals(presetKey)) lp.rightMargin = dp(6);
        parent.addView(pill, lp);
    }

    private void addSwitchInside(
            LinearLayout card, String title, String subtitle, String key, boolean initial, Runnable afterChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(10), dp(2), dp(10));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextSize(14.5f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tTv.setTextColor(theme.textPrimary);
        textCol.addView(tTv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sTv = new TextView(this);
            sTv.setText(subtitle);
            sTv.setTextSize(11.8f);
            sTv.setTextColor(theme.textSecondary);
            textCol.addView(sTv);
        }
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.rightMargin = dp(10);
        row.addView(textCol, tcLp);

        HerMaxSwitch sw = new HerMaxSwitch(this, theme, initial);
        sw.setOnToggleListener(on -> {
            HerTokConfig.setBoolean(key, on);
            if (afterChange != null) afterChange.run();
        });
        row.addView(sw);

        row.setClickable(true);
        row.setOnClickListener(v -> sw.toggle());
        HerMotion.touch(row);
        card.addView(row);
    }

    private void addActionInside(LinearLayout card, String title, String subtitle, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(4), dp(11), dp(4), dp(11));

        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextSize(14.5f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tTv.setTextColor(theme.textPrimary);
        row.addView(tTv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sTv = new TextView(this);
            sTv.setText(subtitle);
            sTv.setTextSize(11.8f);
            sTv.setTextColor(theme.textSecondary);
            row.addView(sTv);
        }
        if (action != null) {
            row.setClickable(true);
            row.setOnClickListener(v -> action.run());
            HerMotion.press(row);
        }
        card.addView(row);
    }

    private void addFloatSliderInside(
            LinearLayout card, String title, String key, float current, float min, float max, float step, String suffix) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(2), dp(10), dp(2), dp(10));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextSize(14.5f);
        tTv.setTextColor(theme.textPrimary);
        top.addView(tTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView vTv = new TextView(this);
        vTv.setText(String.format(Locale.US, "%.2f%s", current, suffix));
        vTv.setTextSize(13f);
        vTv.setTypeface(Typeface.DEFAULT_BOLD);
        vTv.setTextColor(theme.primaryAccent);
        top.addView(vTv);
        col.addView(top);

        SeekBar sb = new SeekBar(this);
        int steps = Math.max(1, Math.round((max - min) / step));
        sb.setMax(steps);
        sb.setProgress(Math.max(0, Math.min(steps, Math.round((current - min) / step))));
        sb.setProgressTintList(ColorStateList.valueOf(theme.primaryAccent));
        sb.setThumbTintList(ColorStateList.valueOf(theme.primaryAccent));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int p, boolean fromUser) {
                float val = min + p * step;
                vTv.setText(String.format(Locale.US, "%.2f%s", val, suffix));
                if (fromUser) HerTokConfig.setFloat(key, val);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        col.addView(sb);
        card.addView(col);
    }

    private void addIntSliderInside(
            LinearLayout card, String title, String key, int current, int min, int max, String suffix) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(2), dp(10), dp(2), dp(10));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextSize(14.5f);
        tTv.setTextColor(theme.textPrimary);
        top.addView(tTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView vTv = new TextView(this);
        vTv.setText(current + suffix);
        vTv.setTextSize(13f);
        vTv.setTypeface(Typeface.DEFAULT_BOLD);
        vTv.setTextColor(theme.primaryAccent);
        top.addView(vTv);
        col.addView(top);

        SeekBar sb = new SeekBar(this);
        sb.setMax(Math.max(1, max - min));
        sb.setProgress(Math.max(0, Math.min(max - min, current - min)));
        sb.setProgressTintList(ColorStateList.valueOf(theme.primaryAccent));
        sb.setThumbTintList(ColorStateList.valueOf(theme.primaryAccent));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int p, boolean fromUser) {
                int val = min + p;
                vTv.setText(val + suffix);
                if (fromUser) HerTokConfig.setInt(key, val);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        col.addView(sb);
        card.addView(col);
    }

    private void addAgeStepperInside(LinearLayout card) {
        final int[] options = {0, 6, 12, 24, 48, 72, 168};
        final String[] labels = {"Выкл", "6 ч", "12 ч", "24 ч", "48 ч", "3 дня", "7 дней"};
        addActionInside(card,
                "Фильтр свежести постов",
                "Текущий лимит: " + formatHours(HerTokConfig.getMaxAgeHours()),
                () -> {
                    int cur = HerTokConfig.getMaxAgeHours();
                    int checked = 0;
                    for (int i = 0; i < options.length; i++) {
                        if (options[i] == cur) checked = i;
                    }
                    new AlertDialog.Builder(this)
                            .setTitle("Максимальный возраст видео")
                            .setSingleChoiceItems(labels, checked, (d, which) -> {
                                HerTokConfig.setInt(HerTokConfig.KEY_MAX_AGE_HOURS, options[which]);
                                d.dismiss();
                                renderPage(PAGE_FEED, 0f, false);
                            })
                            .setNegativeButton("Закрыть", null)
                            .show();
                });
    }

    private static String formatHours(int h) {
        if (h <= 0) return "Выключено";
        if (h < 24) return h + " ч";
        return (h / 24) + " дн";
    }

    private String blacklistSummary() {
        String raw = HerTokConfig.getBlacklistRaw();
        if (raw == null || raw.trim().isEmpty()) return "Пусто (нажми чтобы добавить слова через запятую)";
        return "Фильтруется: " + raw;
    }

    private void showBlacklistDialog(LinearLayout refreshTarget) {
        EditText input = new EditText(this);
        input.setText(HerTokConfig.getBlacklistRaw());
        input.setHint("слово1, слово2, автор");
        new AlertDialog.Builder(this)
                .setTitle("Чёрный список ленты")
                .setView(input)
                .setPositiveButton("Сохранить", (d, w) -> {
                    HerTokConfig.setString(HerTokConfig.KEY_BLACKLIST, input.getText().toString().trim());
                    renderPage(PAGE_FEED, 0f, false);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showImportJsonDialog() {
        EditText input = new EditText(this);
        input.setHint("Вставьте JSON из бэкапа…");
        input.setMinLines(4);
        new AlertDialog.Builder(this)
                .setTitle("Импорт настроек")
                .setView(input)
                .setPositiveButton("Импортировать", (d, w) -> {
                    try {
                        int count = HerTokConfig.importSettingsJson(input.getText().toString());
                        Toast.makeText(this, "Применено параметров: " + count, Toast.LENGTH_SHORT).show();
                        rethemeLive(PAGE_PROFILE);
                    } catch (Exception e) {
                        Toast.makeText(this, "Ошибка JSON: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void copyToClipboard(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
        }
    }

    private void restartApp() {
        HerTokConfig.clearPendingRestart();
        Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (launch != null) {
            Intent restart = Intent.makeRestartActivityTask(launch.getComponent());
            startActivity(restart);
        }
        finishAffinity();
        Process.killProcess(Process.myPid());
    }

    // ---- Layout Helpers ----

    private View spacer(int heightPx) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx));
        return v;
    }

    private int dp(float dp) {
        return HerMaxShapes.dp(this, dp);
    }

    private int resolveStatusBarHeight() {
        int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return resId > 0 ? getResources().getDimensionPixelSize(resId) : dp(24);
    }

    private int resolveNavBarHeight() {
        int resId = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return resId > 0 ? getResources().getDimensionPixelSize(resId) : dp(16);
    }
}
