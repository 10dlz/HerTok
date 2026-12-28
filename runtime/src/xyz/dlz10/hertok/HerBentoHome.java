/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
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
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

import xyz.dlz10.hertok.plugins.HerPluginManager;

/**
 * Pastel Bento & Liquid Glass home hub for HerTok Studio.
 * Zero emojis, zero allocations during draw(), direct wiring into real HerTokConfig keys.
 */
final class HerBentoHome {

    interface HostCallbacks {
        void openPage(int page);
        void openCatsSheet();
        void openWatchLater();
        void openDmFeed();
        void openMusicHub();
        void toggleLanguage();
        void toggleGlassBento();
        void applyBentoPalette(String paletteId);
        void restartApp();
        void rebuildHomeNow();
    }

    static final int PAGE_HOME = 0;
    static final int PAGE_THEME = 1;
    static final int PAGE_DOCK = 2;
    static final int PAGE_STREAKS = 3;
    static final int PAGE_PROFILE = 4;
    static final int PAGE_FEED = 5;
    static final int PAGE_PLAYER = 6;
    static final int PAGE_PRIVACY = 7;
    static final int PAGE_SYSTEM = 8;
    static final int PAGE_HISTORY = 9;
    static final int PAGE_PLUGINS = 10;

    private static final int SHAPE_NORM = 0;
    private static final int SHAPE_LEAF = 1;
    private static final int SHAPE_DROP = 2;
    private static final int SHAPE_SOFT = 3;

    private static final int ART_GHOST = 1;
    private static final int ART_SHIELD = 2;
    private static final int ART_DL = 3;
    private static final int ART_WAVE = 4;
    private static final int ART_FEED = 5;
    private static final int ART_GLOBE = 6;
    private static final int ART_PUZZLE = 7;
    private static final int ART_FLAME = 8;
    private static final int ART_PALETTE = 9;

    private static final int INK_LIGHT = 0xFFF4F6F8;
    private static final int INK_DARK = 0xFF101614;

    private static final String[] QUICK_ICON_IDS = {
            "liquid_glass", "arctic", "neon_cyan", "sunset"
    };

    private static final class BentoPalette {
        final int mintTop, mintBot;
        final int skyTop, skyBot;
        final int sandTop, sandBot;
        final int deepSeaTop, deepSeaBot;
        final int deepPineTop, deepPineBot;
        final int deepChocTop, deepChocBot;
        final int deepSlateTop, deepSlateBot;
        final int darkSwitchOn;

        BentoPalette(
                int mintTop, int mintBot,
                int skyTop, int skyBot,
                int sandTop, int sandBot,
                int deepSeaTop, int deepSeaBot,
                int deepPineTop, int deepPineBot,
                int deepChocTop, int deepChocBot,
                int deepSlateTop, int deepSlateBot,
                int darkSwitchOn) {
            this.mintTop = mintTop;
            this.mintBot = mintBot;
            this.skyTop = skyTop;
            this.skyBot = skyBot;
            this.sandTop = sandTop;
            this.sandBot = sandBot;
            this.deepSeaTop = deepSeaTop;
            this.deepSeaBot = deepSeaBot;
            this.deepPineTop = deepPineTop;
            this.deepPineBot = deepPineBot;
            this.deepChocTop = deepChocTop;
            this.deepChocBot = deepChocBot;
            this.deepSlateTop = deepSlateTop;
            this.deepSlateBot = deepSlateBot;
            this.darkSwitchOn = darkSwitchOn;
        }

        static BentoPalette forId(String palId) {
            if ("lagoon".equals(palId)) {
                return new BentoPalette(
                        0xFFB8F1EC, 0xFF8DE0D9,
                        0xFFD6E4FF, 0xFFB1CBFF,
                        0xFFF8E4C8, 0xFFEEC996,
                        0xFF173347, 0xFF0F2230,
                        0xFF183638, 0xFF102426,
                        0xFF2F2A22, 0xFF1F1B16,
                        0xFF1F2A3C, 0xFF141C29,
                        0xFF8DE0D9);
            }
            if ("peach".equals(palId)) {
                return new BentoPalette(
                        0xFFD7F2D0, 0xFFB6E3A8,
                        0xFFD2ECFF, 0xFFA9D5F8,
                        0xFFFFDBB8, 0xFFF5BC86,
                        0xFF27323C, 0xFF192128,
                        0xFF243423, 0xFF172216,
                        0xFF3B271C, 0xFF271911,
                        0xFF282733, 0xFF191922,
                        0xFFF5BC86);
            }
            return new BentoPalette(
                    0xFFC6F6DE, 0xFF9CE8C2,
                    0xFFCCE8FF, 0xFFA2D2FC,
                    0xFFFFE5C2, 0xFFF7CB92,
                    0xFF1B3A42, 0xFF11272D,
                    0xFF1A372A, 0xFF10241B,
                    0xFF33271E, 0xFF221A14,
                    0xFF212836, 0xFF151A24,
                    0xFFA2D2FC);
        }
    }

    private HerBentoHome() {}

    static Drawable makeHomeWallDrawable(HerTokTheme theme, float d) {
        if (theme.isIosGlass()) {
            if (!theme.isDark) {
                return new ColorDrawable(0xFFEEF3FA);
            }
            GradientDrawable g1 = new GradientDrawable();
            g1.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            g1.setGradientCenter(0.18f, 0.14f);
            g1.setGradientRadius(240f * d);
            g1.setColors(new int[]{0x3DA2D2FC, 0x00A2D2FC});

            GradientDrawable g2 = new GradientDrawable();
            g2.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            g2.setGradientCenter(0.86f, 0.36f);
            g2.setGradientRadius(260f * d);
            g2.setColors(new int[]{0x339CE8C2, 0x009CE8C2});

            GradientDrawable g3 = new GradientDrawable();
            g3.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            g3.setGradientCenter(0.26f, 0.78f);
            g3.setGradientRadius(260f * d);
            g3.setColors(new int[]{0x29F7CB92, 0x00F7CB92});

            return new LayerDrawable(new Drawable[]{
                    new ColorDrawable(0xFF070A0D), g1, g2, g3
            });
        }
        return new ColorDrawable(theme.isDark ? 0xFF000000 : theme.bgCanvas);
    }

    static void buildHome(
            Context ctx,
            LinearLayout parent,
            HerTokTheme theme,
            float d,
            boolean embedded,
            HostCallbacks cb) {
        final boolean glass = theme.isIosGlass();
        final BentoPalette pal = BentoPalette.forId(HerTokConfig.getBentoPalette());

        // 1. Compact Header Bar (Active icon + HerTok 3.2 + Glass/Bento & RU/EN pills)
        parent.addView(buildTopBar(ctx, theme, glass, d, cb));

        // 2. Hero Island (@handle, TikTok version badge, diagonal wave, peeking kitty H, pills)
        parent.addView(buildHeroIsland(ctx, theme, glass, pal, d, cb));

        // 3. Row 1 (7 / 5 split): Ghost Mode (Mint) | HerBlock (Sand)
        boolean ghostOn = HerTokConfig.isGhostRead() || HerTokConfig.isGhostTyping()
                || HerTokConfig.isGhostStory() || HerTokConfig.isGhostProfile();
        View cardGhost = buildToggleCard(
                ctx, theme, glass, d,
                SHAPE_LEAF, true, pal.mintTop, pal.mintBot, pal.darkSwitchOn,
                ART_GHOST,
                HerLang.tr("Невидимка", "Ghost Mode"),
                HerLang.tr("Сторис и ЛС без следа", "Stealth stories & DMs"),
                ghostOn,
                on -> {
                    HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_READ, on);
                    HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_TYPING, on);
                    HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_STORY, on);
                    HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_PROFILE, on);
                },
                () -> cb.openPage(PAGE_PRIVACY));

        View cardAdBlock = buildToggleCard(
                ctx, theme, glass, d,
                SHAPE_DROP, true, pal.sandTop, pal.sandBot, pal.darkSwitchOn,
                ART_SHIELD,
                "AdBlock",
                HerLang.tr("Без рекламы", "No ads"),
                HerTokConfig.isAdBlockEnabled(),
                on -> HerTokConfig.setBoolean(HerTokConfig.KEY_AD_BLOCK, on),
                () -> cb.openPage(PAGE_FEED));
        addSplitRow(parent, d, cardGhost, 7f, cardAdBlock, 5f);

        // 4. Row 2 (5 / 7 split): No Watermark (Sky) | Podcast + 120 Hz (Deep Sea)
        View cardNoMark = buildToggleCard(
                ctx, theme, glass, d,
                SHAPE_NORM, true, pal.skyTop, pal.skyBot, pal.darkSwitchOn,
                ART_DL,
                HerLang.tr("Без знака", "No Mark"),
                "HD 1080p",
                HerTokConfig.isWatermarkFree(),
                on -> HerTokConfig.setBoolean(HerTokConfig.KEY_WATERMARK_FREE, on),
                () -> cb.openPage(PAGE_FEED));

        boolean podOrHz = HerTokConfig.isBgAudioEnabled() || HerTokConfig.isLockHighHz();
        View cardPodcast = buildToggleCard(
                ctx, theme, glass, d,
                SHAPE_SOFT, false, pal.deepSeaTop, pal.deepSeaBot, pal.darkSwitchOn,
                ART_WAVE,
                HerLang.tr("Подкаст + 120 Гц", "Podcast + 120 Hz"),
                HerLang.tr("Фоновый звук выкл. экрана", "Screen-off audio & 120 Hz"),
                podOrHz,
                on -> {
                    HerTokConfig.setBoolean(HerTokConfig.KEY_BG_AUDIO, on);
                    HerTokConfig.setBoolean(HerTokConfig.KEY_LOCK_HIGH_HZ, on);
                    if (!on) HerBackgroundAudio.stop(ctx);
                },
                () -> cb.openPage(PAGE_PLAYER));
        addSplitRow(parent, d, cardNoMark, 5f, cardPodcast, 7f);

        // 5. Row 3 (7 / 5 split): Dock & Top (Sky) | Palette (Deep Slate)
        View cardDock = buildDockPreviewCard(ctx, theme, glass, d, pal, cb);
        View cardPalette = buildPaletteCard(ctx, theme, glass, d, pal, cb);
        addSplitRow(parent, d, cardDock, 7f, cardPalette, 5f);

        // 6. Row 4 (12 full width): Anti-Delete DMs (Deep Pine)
        addFullRow(parent, d, buildAntiDeleteCard(ctx, theme, glass, d, pal, cb));

        // 6b. Row 4b (6 / 6 split): Dedicated Auto-Streak | Dedicated HerBlock (SponsorSkip)
        String streakTimeStr = HerTokConfig.formatStreakSchedTime();
        String streakSub = HerTokConfig.isStreakSchedEnabled()
                ? HerLang.tr("По расписанию · ", "Scheduled · ") + streakTimeStr
                : HerLang.tr("По расписанию · нажми", "Auto timer · tap");
        View cardAutoStreak = buildToggleCard(
                ctx, theme, glass, d,
                SHAPE_LEAF, true, pal.sandTop, pal.sandBot, pal.darkSwitchOn,
                ART_FLAME,
                HerLang.tr("Авто-огонёк", "Auto-Streak"),
                streakSub,
                HerTokConfig.isStreakSchedEnabled(),
                on -> {
                    HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_SCHED_ENABLED, on);
                    HerTokStreaks.syncScheduleAlarm(ctx);
                },
                () -> cb.openPage(PAGE_STREAKS));

        View cardSponsorBlock = buildToggleCard(
                ctx, theme, glass, d,
                SHAPE_DROP, false, pal.deepSlateTop, pal.deepSlateBot, pal.darkSwitchOn,
                ART_SHIELD,
                "HerBlock",
                HerLang.tr("SponsorSkip · вставки и скам", "SponsorSkip · skip promos"),
                HerTokConfig.isSponsorSkip(),
                on -> HerTokConfig.setBoolean(HerTokConfig.KEY_SPONSOR_SKIP, on),
                () -> HerSegmentSkip.showManageSegmentsSheet(
                        ctx instanceof android.app.Activity ? (android.app.Activity) ctx : HerTokProvider.getTopActivity()));
        addSplitRow(parent, d, cardAutoStreak, 6f, cardSponsorBlock, 6f);

        // 7. Row 5 (6 / 6 split): Feed (Sand) | Region (Deep Sea)
        int wlCount = HerWatchLater.count();
        String feedSub = wlCount > 0
                ? HerLang.tr("Посмотреть позже · ", "Watch Later · ") + wlCount
                : HerLang.tr("Очередь · ЛС · фильтры", "Queue · DMs · filters");
        View cardFeed = buildSimpleCard(
                ctx, theme, glass, d,
                SHAPE_NORM, true, pal.sandTop, pal.sandBot,
                ART_FEED,
                HerLang.tr("Лента", "Feed"),
                feedSub,
                () -> cb.openPage(PAGE_FEED));

        String iso = HerTokConfig.getRegionIso();
        String isoUp = (iso == null || iso.isEmpty()) ? "NL" : iso.toUpperCase(Locale.ROOT);
        View cardRegion = buildToggleCard(
                ctx, theme, glass, d,
                SHAPE_DROP, false, pal.deepSeaTop, pal.deepSeaBot, pal.darkSwitchOn,
                ART_GLOBE,
                HerLang.tr("Регион · ", "Region · ") + isoUp,
                HerLang.tr("Смена страны + вход", "Region + Safe Login"),
                HerTokConfig.isRegionEnabled(),
                on -> HerTokConfig.setBoolean(HerTokConfig.KEY_REGION_ENABLED, on),
                () -> cb.openPage(PAGE_SYSTEM));
        addSplitRow(parent, d, cardFeed, 6f, cardRegion, 6f);

        // 8. Row 6 (7 / 5 split): App Icon (Mint) | Plugins (Deep Choc)
        View cardIcons = buildIconsCard(ctx, theme, glass, d, pal, cb);
        int pActive = HerPluginManager.activeCount();
        int pTotal = HerPluginManager.listAll().size();
        View cardPlugins = buildSimpleCard(
                ctx, theme, glass, d,
                SHAPE_NORM, false, pal.deepChocTop, pal.deepChocBot,
                ART_PUZZLE,
                HerLang.tr("Плагины", "Plugins"),
                pActive + " / " + pTotal + " · .htjs",
                () -> cb.openPage(PAGE_PLUGINS));
        addSplitRow(parent, d, cardIcons, 7f, cardPlugins, 5f);

        // 9. Row 7 (12 full width): TikTok Loading Style with live interactive preview orb
        addFullRow(parent, d, buildLoadingCard(ctx, theme, glass, d, pal, cb));

        // 10. Row 8 (12 full width): Her Cats (Sand)
        addFullRow(parent, d, buildCatsCard(ctx, theme, glass, d, pal, cb));

        // 11. Clean compact footer strip for one-tap access to remaining tools (Watch Later / DMs / History / Profile)
        parent.addView(buildQuickUtilityStrip(ctx, theme, glass, d, cb));

        if (HerTokConfig.isPendingRestart()) {
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.topMargin = Math.round(6 * d);
            rLp.bottomMargin = Math.round(6 * d);
            TextView restartBtn = HerMaxSheet.makePillBtn(ctx, theme,
                    HerLang.tr("Перезапустить TikTok", "Restart TikTok"), 1,
                    v -> cb.restartApp());
            parent.addView(restartBtn, rLp);
        }

        // Bottom clearance so scrolled content stays clear of pinned search bar
        View botSpace = new View(ctx);
        parent.addView(botSpace, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(68 * d)));
    }

    static LinearLayout buildPinnedBottomSearch(
            Context ctx,
            HerTokTheme theme,
            float d,
            android.text.TextWatcher watcher) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(Math.round(15 * d), 0, Math.round(10 * d), 0);

        int bgCol = theme.isDark ? 0xE616191E : 0xEBFFFFFF;
        int strokeCol = theme.isDark ? 0x1EFFFFFF : 0x18000000;
        box.setBackground(HerMaxShapes.rounded(bgCol, strokeCol, Math.max(1f, 0.9f * d), 999f));

        ImageView ico = new ImageView(ctx);
        ico.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                HerMaxShapes.GlyphDrawable.ICON_SEARCH, theme.isDark ? 0xFF8C929C : 0xFF6B7280, false));
        int icoSz = Math.round(16 * d);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(icoSz, icoSz);
        iLp.rightMargin = Math.round(9 * d);
        box.addView(ico, iLp);

        android.widget.EditText ed = new android.widget.EditText(ctx);
        ed.setHint(HerLang.tr("Поиск по разделам HerTok...", "Search HerTok settings..."));
        ed.setHintTextColor(theme.isDark ? 0xFF8C929C : 0xFF7B828E);
        ed.setTextColor(theme.isDark ? INK_LIGHT : INK_DARK);
        ed.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        ed.setBackground(null);
        ed.setSingleLine(true);
        ed.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        ed.setPadding(0, Math.round(10 * d), Math.round(6 * d), Math.round(10 * d));
        if (watcher != null) ed.addTextChangedListener(watcher);
        box.addView(ed, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final ImageView clr = new ImageView(ctx);
        int cp = Math.round(6 * d);
        clr.setPadding(cp, cp, cp, cp);
        clr.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                HerMaxShapes.GlyphDrawable.ICON_CLOSE, theme.isDark ? 0xFF8C929C : 0xFF6B7280, false));
        clr.setVisibility(View.GONE);
        clr.setOnClickListener(v -> ed.setText(""));
        box.addView(clr, new LinearLayout.LayoutParams(Math.round(28 * d), Math.round(28 * d)));

        ed.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                clr.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        box.setTag(ed);
        return box;
    }

    private static View buildTopBar(
            Context ctx, HerTokTheme theme, boolean glass, float d, HostCallbacks cb) {
        LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Math.round(2 * d), Math.round(4 * d), Math.round(2 * d), Math.round(12 * d));

        // Left: Active HerTok icon + HerTok 3.2
        LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.HORIZONTAL);
        left.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout icoFrame = new FrameLayout(ctx);
        int icoSz = Math.round(34 * d);
        icoFrame.setBackground(HerMaxShapes.rounded(
                theme.isDark ? 0xFF17191F : 0xFFE5E9F0, 0, 0f, 11f * d));
        icoFrame.setClipToOutline(true);
        icoFrame.setOutlineProvider(roundedOutlineProvider(11f * d));

        ImageView brandIv = new ImageView(ctx);
        brandIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap activeBmp = HerAppIcons.loadPreview(ctx, HerTokConfig.getAppIconVariant());
        if (activeBmp != null && !activeBmp.isRecycled()) {
            brandIv.setImageBitmap(activeBmp);
        } else {
            brandIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.primaryAccent, true));
        }
        icoFrame.addView(brandIv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(icoSz, icoSz);
        iLp.rightMargin = Math.round(9 * d);
        left.addView(icoFrame, iLp);

        TextView brandT = new TextView(ctx);
        brandT.setText("HerTok");
        brandT.setTextColor(theme.isDark ? INK_LIGHT : INK_DARK);
        brandT.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        brandT.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        brandT.setLetterSpacing(-0.02f);
        left.addView(brandT);

        TextView brandV = new TextView(ctx);
        String ver = HerTokUpdater.CURRENT_VERSION;
        if (ver.length() > 3 && ver.indexOf('.') != ver.lastIndexOf('.')) {
            ver = ver.substring(0, ver.lastIndexOf('.'));
        }
        brandV.setText(ver);
        brandV.setTextColor(theme.isDark ? 0xFF8C929C : 0xFF6B7280);
        brandV.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        brandV.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        brandV.setPadding(Math.round(5 * d), Math.round(2 * d), 0, 0);
        left.addView(brandV);

        HerMotion.touch(left);
        left.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            cb.openPage(PAGE_THEME);
        });
        bar.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Right: Glass/Bento pill + RU/EN pill
        LinearLayout tools = new LinearLayout(ctx);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setGravity(Gravity.CENTER_VERTICAL);

        View glassBtn = makeTopToolPill(
                ctx, theme, glass, d,
                glass ? "Bento" : "Glass",
                glass,
                () -> cb.toggleGlassBento());
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.rightMargin = Math.round(6 * d);
        tools.addView(glassBtn, glp);

        View langBtn = makeTopToolPill(
                ctx, theme, glass, d,
                HerTokConfig.isEnglishUi() ? "EN" : "RU",
                false,
                () -> cb.toggleLanguage());
        tools.addView(langBtn);

        bar.addView(tools);
        return bar;
    }

    private static TextView makeTopToolPill(
            Context ctx, HerTokTheme theme, boolean glass, float d,
            String label, boolean active, Runnable onClick) {
        TextView btn = new TextView(ctx);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btn.setSingleLine(true);
        btn.setPadding(Math.round(12 * d), Math.round(7 * d), Math.round(12 * d), Math.round(7 * d));

        int fg = theme.isDark ? 0xFFE6EAEF : INK_DARK;
        int bg;
        int stroke = 0;
        if (glass) {
            bg = active ? 0x2EFFFFFF : 0x1AFFFFFF;
            stroke = 0x26FFFFFF;
        } else if (theme.isDark) {
            bg = active ? 0xFF262B34 : 0xFF17191F;
        } else {
            bg = active ? 0xFFD9E1EB : 0xFFEAEFF5;
        }
        btn.setTextColor(fg);
        btn.setBackground(HerMaxShapes.rippleRounded(
                bg, theme.ripple, stroke, stroke == 0 ? 0f : Math.max(1f, 0.8f * d), 999f));
        HerMotion.touch(btn);
        btn.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            HerMotion.selectBounce(btn);
            if (onClick != null) onClick.run();
        });
        return btn;
    }

    private static View buildHeroIsland(
            Context ctx, HerTokTheme theme, boolean glass, BentoPalette pal, float d, HostCallbacks cb) {
        FrameLayout card = new FrameLayout(ctx);
        float rad = 30f * d;
        card.setClipToOutline(true);
        card.setOutlineProvider(roundedOutlineProvider(rad));
        card.setBackground(makeCardBackground(glass, pal.skyTop, pal.skyBot, SHAPE_NORM, d, theme.ripple));

        LinearLayout.LayoutParams outerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        outerLp.bottomMargin = Math.round(10 * d);
        card.setLayoutParams(outerLp);

        // 1. Diagonal translucent wave (matching hero-wave) with gentle ambient drift
        View wave = new View(ctx);
        wave.setBackground(HerMaxShapes.rounded(glass ? 0x1CFFFFFF : 0x57FFFFFF, 0, 0f, 48f * d));
        wave.setRotation(18f);
        FrameLayout.LayoutParams wLp = new FrameLayout.LayoutParams(Math.round(170 * d), Math.round(170 * d));
        wLp.gravity = Gravity.TOP | Gravity.END;
        wLp.rightMargin = Math.round(-24 * d);
        wLp.topMargin = Math.round(-26 * d);
        card.addView(wave, wLp);

        // 2. Peeking Hero Mascot Kitty holding H (cat_1.webp) with playful breathing motion
        Bitmap heroCat = HerCatPlayground.getMascotPreviewBitmap(ctx, 1);
        final ImageView heroCatIv;
        if (heroCat != null && !heroCat.isRecycled()) {
            ImageView catIv = new ImageView(ctx);
            catIv.setImageBitmap(heroCat);
            catIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams cLp = new FrameLayout.LayoutParams(
                    Math.round(114 * d), Math.round(114 * d));
            cLp.gravity = Gravity.BOTTOM | Gravity.END;
            cLp.rightMargin = Math.round(4 * d);
            cLp.bottomMargin = Math.round(-6 * d);
            card.addView(catIv, cLp);
            HerMotion.animateAmbientFloat(catIv, 4.5f, 0.025f, 2.5f, 3200L, 220L);
            heroCatIv = catIv;
        } else {
            heroCatIv = null;
        }

        // 3. User Info & Links Column
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Math.round(16 * d), Math.round(16 * d), Math.round(16 * d), Math.round(14 * d));
        content.setMinimumHeight(Math.round(142 * d));

        String rawHandle = HerTokConfig.getCurHandle();
        String handleText = (rawHandle == null || rawHandle.trim().isEmpty())
                ? "@dlzher"
                : (rawHandle.startsWith("@") ? rawHandle : ("@" + rawHandle));

        int ink = glass ? INK_LIGHT : INK_DARK;
        int inkSub = glass ? 0xC8F4F6F8 : 0xB8101614;

        TextView nickTv = new TextView(ctx);
        nickTv.setText(handleText);
        nickTv.setTextColor(ink);
        nickTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f);
        nickTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nickTv.setLetterSpacing(-0.02f);
        nickTv.setSingleLine(true);
        nickTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nLp.rightMargin = Math.round(110 * d);
        content.addView(nickTv, nLp);

        String regPart = HerTokConfig.isRegionEnabled()
                ? (" · " + HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT))
                : "";
        TextView metaTv = new TextView(ctx);
        metaTv.setText("TikTok 48.0.3 · HerTok Pro" + regPart);
        metaTv.setTextColor(inkSub);
        metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        metaTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        metaTv.setSingleLine(true);
        metaTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mLp.topMargin = Math.round(3 * d);
        mLp.rightMargin = Math.round(110 * d);
        content.addView(metaTv, mLp);

        View spacer = new View(ctx);
        content.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));

        LinearLayout pills = new LinearLayout(ctx);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pRowLp.topMargin = Math.round(14 * d);

        TextView tgPill = makeHeroPill(ctx, glass, d, "@HerT0k", true,
                () -> openExternalUrl(ctx, "https://t.me/HerT0k"));
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.rightMargin = Math.round(6 * d);
        pills.addView(tgPill, tLp);

        TextView storePill = makeHeroPill(ctx, glass, d, "HerStore", false,
                () -> openExternalUrl(ctx, "https://herstore.fun"));
        pills.addView(storePill);

        content.addView(pills, pRowLp);
        card.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        HerMotion.touch(card);
        card.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            if (heroCatIv != null) HerMotion.selectBounce(heroCatIv);
            cb.openPage(PAGE_PROFILE);
        });
        return card;
    }

    private static TextView makeHeroPill(
            Context ctx, boolean glass, float d, String text, boolean solid, Runnable onClick) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setSingleLine(true);
        tv.setPadding(Math.round(12 * d), Math.round(7 * d), Math.round(12 * d), Math.round(7 * d));

        int bg;
        int fg;
        if (glass) {
            bg = solid ? 0xFFFFFFFF : 0x24FFFFFF;
            fg = solid ? 0xFF0E1116 : 0xFFFFFFFF;
        } else {
            bg = solid ? INK_DARK : 0x1F101614;
            fg = solid ? INK_LIGHT : INK_DARK;
        }
        tv.setTextColor(fg);
        tv.setBackground(HerMaxShapes.rippleRounded(bg, 0x28000000, 0, 0f, 999f));
        HerMotion.touch(tv);
        tv.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            if (onClick != null) onClick.run();
        });
        return tv;
    }

    private static View buildToggleCard(
            Context ctx,
            HerTokTheme theme,
            boolean glass,
            float d,
            int shape,
            boolean lightCard,
            int gradTop,
            int gradBot,
            int darkSwitchAccent,
            int artType,
            String title,
            String subtitle,
            boolean initialState,
            BoolAction onToggle,
            Runnable onCardClick) {
        FrameLayout card = createCardShell(ctx, theme, glass, d, shape, gradTop, gradBot);
        boolean darkSurface = glass || !lightCard;
        addCornerWatermark(card, artType, darkSurface, d);

        LinearLayout inner = createCardColumn(ctx, d, 92);

        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        int ink = glass ? INK_LIGHT : (lightCard ? INK_DARK : INK_LIGHT);
        int subInk = glass ? 0xB8F4F6F8 : (lightCard ? 0xB8101614 : 0xB8F4F6F8);

        TextView titleTv = makeCardTitle(ctx, title, ink, 15.5f);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.rightMargin = Math.round(6 * d);
        topRow.addView(titleTv, tLp);

        HerMaxSwitch sw = createBentoSwitch(ctx, theme, glass, lightCard, darkSwitchAccent, initialState);
        sw.setOnToggleListener(checked -> {
            HerMotion.animateTogglePop(card);
            if (onToggle != null) onToggle.accept(checked);
        });
        topRow.addView(sw);

        inner.addView(topRow);

        View flexGap = new View(ctx);
        inner.addView(flexGap, new LinearLayout.LayoutParams(0, Math.round(6 * d), 1f));

        TextView subTv = makeCardSubtitle(ctx, subtitle, subInk);
        inner.addView(subTv);

        card.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        HerMotion.touch(card);
        card.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            if (onCardClick != null) {
                onCardClick.run();
            } else {
                sw.toggle();
            }
        });
        return card;
    }

    private static View buildSimpleCard(
            Context ctx,
            HerTokTheme theme,
            boolean glass,
            float d,
            int shape,
            boolean lightCard,
            int gradTop,
            int gradBot,
            int artType,
            String title,
            String subtitle,
            Runnable onClick) {
        FrameLayout card = createCardShell(ctx, theme, glass, d, shape, gradTop, gradBot);
        boolean darkSurface = glass || !lightCard;
        addCornerWatermark(card, artType, darkSurface, d);

        LinearLayout inner = createCardColumn(ctx, d, 92);

        int ink = glass ? INK_LIGHT : (lightCard ? INK_DARK : INK_LIGHT);
        int subInk = glass ? 0xB8F4F6F8 : (lightCard ? 0xB8101614 : 0xB8F4F6F8);

        inner.addView(makeCardTitle(ctx, title, ink, 15.5f));
        View flexGap = new View(ctx);
        inner.addView(flexGap, new LinearLayout.LayoutParams(0, Math.round(6 * d), 1f));
        inner.addView(makeCardSubtitle(ctx, subtitle, subInk));

        card.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        HerMotion.touch(card);
        card.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            if (onClick != null) onClick.run();
        });
        return card;
    }

    private static View buildDockPreviewCard(
            Context ctx, HerTokTheme theme, boolean glass, float d, BentoPalette pal, HostCallbacks cb) {
        FrameLayout card = createCardShell(ctx, theme, glass, d, SHAPE_NORM, pal.skyTop, pal.skyBot);
        LinearLayout inner = createCardColumn(ctx, d, 98);

        // Mini Frosted Bottom Capsule preview inside card
        LinearLayout miniBar = new LinearLayout(ctx);
        miniBar.setOrientation(LinearLayout.HORIZONTAL);
        miniBar.setGravity(Gravity.CENTER_VERTICAL);
        miniBar.setPadding(Math.round(6 * d), Math.round(4 * d), Math.round(6 * d), Math.round(4 * d));
        int barBg = glass ? 0x1AFFFFFF : 0x29101614;
        int barStroke = glass ? 0x48FFFFFF : 0x7AFFFFFF;
        miniBar.setBackground(HerMaxShapes.rounded(barBg, barStroke, Math.max(1f, 0.85f * d), 999f));

        TextView dropPill = new TextView(ctx);
        dropPill.setText(HerLang.tr("Главная", "Home"));
        dropPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        dropPill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        dropPill.setTextColor(glass ? 0xFFFFFFFF : INK_DARK);
        dropPill.setSingleLine(true);
        dropPill.setPadding(Math.round(9 * d), Math.round(3.5f * d), Math.round(9 * d), Math.round(3.5f * d));
        dropPill.setBackground(HerMaxShapes.pill(glass ? 0x47FFFFFF : 0x8FFFFFFF, 0, 0f));
        miniBar.addView(dropPill);

        int lblCol = glass ? 0xCCFFFFFF : 0xBF101614;
        String[] miniItems = {HerLang.tr("Друзья", "Friends"), "+", HerLang.tr("Профиль", "Profile")};
        for (String s : miniItems) {
            TextView tv = new TextView(ctx);
            tv.setText(s);
            tv.setTextColor(lblCol);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            tv.setSingleLine(true);
            tv.setGravity(Gravity.CENTER);
            miniBar.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(36 * d));
        mbLp.bottomMargin = Math.round(10 * d);
        inner.addView(miniBar, mbLp);

        int ink = glass ? INK_LIGHT : INK_DARK;
        int subInk = glass ? 0xB8F4F6F8 : 0xB8101614;
        inner.addView(makeCardTitle(ctx, HerLang.tr("Панель и верх", "Bars & Top"), ink, 15.5f));
        String dockMode = HerNavStyler.normalizeMode(HerTokConfig.getDesignMode());
        String dockName = "ios_split".equals(dockMode) ? "Split"
                : ("md3".equals(dockMode) ? "Material"
                : ("compact".equals(dockMode) ? "Compact"
                : ("minimal".equals(dockMode) ? "Minimal" : "Glass")));
        inner.addView(makeCardSubtitle(ctx, dockName + " · " + HerLang.tr("верх ленты", "Top Tabs"), subInk));

        card.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        HerMotion.touch(card);
        card.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            cb.openPage(PAGE_DOCK);
        });
        return card;
    }

    private static View buildPaletteCard(
            Context ctx, HerTokTheme theme, boolean glass, float d, BentoPalette pal, HostCallbacks cb) {
        FrameLayout card = createCardShell(
                ctx, theme, glass, d, SHAPE_LEAF, pal.deepSlateTop, pal.deepSlateBot);
        addCornerWatermark(card, ART_PALETTE, true, d);

        LinearLayout inner = createCardColumn(ctx, d, 98);

        // 3 Live Clickable Palette Circles (mint, lagoon, peach)
        LinearLayout dots = new LinearLayout(ctx);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams dRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dRowLp.bottomMargin = Math.round(10 * d);

        String activePal = HerTokConfig.getBentoPalette();
        String[] palIds = {"mint", "lagoon", "peach"};
        int[] palHex = {0xFF9CE8C2, 0xFF8DE0D9, 0xFFF5BC86};
        int dotSz = Math.round(28 * d);
        for (int i = 0; i < palIds.length; i++) {
            final String pid = palIds[i];
            boolean on = pid.equals(activePal);
            View dot = new View(ctx);
            dot.setBackground(HerMaxShapes.rounded(
                    palHex[i],
                    on ? 0xFFFFFFFF : 0x59FFFFFF,
                    (on ? 2.2f : 1.4f) * d,
                    999f));
            if (on) {
                dot.setScaleX(1.09f);
                dot.setScaleY(1.09f);
            }
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dotSz, dotSz);
            if (i < palIds.length - 1) dlp.rightMargin = Math.round(7 * d);
            dot.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerMotion.selectBounce(dot);
                cb.applyBentoPalette(pid);
            });
            dots.addView(dot, dlp);
        }
        inner.addView(dots, dRowLp);

        View flexGap = new View(ctx);
        inner.addView(flexGap, new LinearLayout.LayoutParams(0, 0, 1f));

        inner.addView(makeCardTitle(ctx, HerLang.tr("Палитра", "Palette"), INK_LIGHT, 15.5f));
        inner.addView(makeCardSubtitle(ctx, glass ? "Liquid Glass" : "Pastel Bento", 0xB8F4F6F8));

        card.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        HerMotion.touch(card);
        card.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            cb.openPage(PAGE_THEME);
        });
        return card;
    }

    private static View buildAntiDeleteCard(
            Context ctx, HerTokTheme theme, boolean glass, float d, BentoPalette pal, HostCallbacks cb) {
        FrameLayout card = createCardShell(
                ctx, theme, glass, d, SHAPE_NORM, pal.deepPineTop, pal.deepPineBot);
        addCornerWatermark(card, ART_FLAME, true, d);

        LinearLayout inner = createCardColumn(ctx, d, 0);

        // Header Row + Master Anti-Delete Switch
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout meta = new LinearLayout(ctx);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.addView(makeCardTitle(ctx,
                HerLang.tr("Анти-отмена ЛС", "Anti-Unsend DMs"),
                INK_LIGHT, 15.5f));

        TextView sub = makeCardSubtitle(ctx,
                "@dlzher · " + HerLang.tr("сохраняет отменённые в ЛС", "preserves unsent DMs"),
                0xC0EEFBF5);
        sub.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            cb.openPage(PAGE_PRIVACY);
        });
        meta.addView(sub);
        top.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final HerMaxSwitch sw = createBentoSwitch(
                ctx, theme, glass, false, pal.darkSwitchOn, HerTokConfig.isKeepRecalled());
        top.addView(sw);
        inner.addView(top);

        // Inline Anti-Unsend Preview Bubbles (@dlzher examples matching user requirement)
        LinearLayout bubCol = new LinearLayout(ctx);
        bubCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bColLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bColLp.topMargin = Math.round(9 * d);

        boolean keepOn = HerTokConfig.isKeepRecalled();

        // Unsent example bubble: [trash] Сервак картошка + [Отменено] badge
        final LinearLayout bDel = new LinearLayout(ctx);
        bDel.setOrientation(LinearLayout.HORIZONTAL);
        bDel.setGravity(Gravity.CENTER_VERTICAL);
        bDel.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(6 * d));
        bDel.setBackground(makeDashedBubbleDrawable(d));
        bDel.setAlpha(keepOn ? 1f : 0.52f);

        final ImageView bDelTrash = new ImageView(ctx);
        bDelTrash.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                HerMaxShapes.GlyphDrawable.ICON_TRASH, 0xFFFECACA, false));
        bDelTrash.setVisibility(keepOn ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(Math.round(13.5f * d), Math.round(13.5f * d));
        trLp.rightMargin = Math.round(5 * d);
        bDel.addView(bDelTrash, trLp);

        final TextView bDelTxt = new TextView(ctx);
        bDelTxt.setText(keepOn ? HerLang.tr("Сервак картошка", "Potato server") : HerLang.tr("Отправка отменена", "Message unsent"));
        bDelTxt.setTextColor(0xB8EEFBF5);
        bDelTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        bDel.addView(bDelTxt);

        final TextView tag = new TextView(ctx);
        tag.setText(keepOn ? HerLang.tr("Отменено", "Unsent") : HerLang.tr("Выкл", "Off"));
        tag.setTextColor(0xFFFECACA);
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        tag.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tag.setPadding(Math.round(6 * d), Math.round(1.5f * d), Math.round(6 * d), Math.round(1.5f * d));
        tag.setBackground(HerMaxShapes.pill(0x3DF87171, 0, 0f));
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tagLp.leftMargin = Math.round(7 * d);
        bDel.addView(tag, tagLp);

        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.bottomMargin = Math.round(5 * d);
        bubCol.addView(bDel, dLp);

        // Normal example bubble: Сервак не картошка
        final TextView bNorm = new TextView(ctx);
        bNorm.setText(HerLang.tr("Сервак не картошка", "Not potato server"));
        bNorm.setTextColor(0xFFEEFBF5);
        bNorm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        bNorm.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(6 * d));
        bNorm.setBackground(HerMaxShapes.rounded(0x1FFFFFFF, 0, 0f, 13f * d));
        bubCol.addView(bNorm, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        sw.setOnToggleListener(on -> {
            HerTokConfig.setBoolean(HerTokConfig.KEY_KEEP_RECALLED, on);
            bDelTrash.setVisibility(on ? View.VISIBLE : View.GONE);
            bDelTxt.setText(on ? HerLang.tr("Сервак картошка", "Potato server") : HerLang.tr("Отправка отменена", "Message unsent"));
            tag.setText(on ? HerLang.tr("Отменено", "Unsent") : HerLang.tr("Выкл", "Off"));
            bDel.animate().alpha(on ? 1f : 0.52f).setDuration(200L).start();
            HerMotion.selectBounce(bDel);
            HerMotion.selectBounce(bNorm);
        });

        inner.addView(bubCol, bColLp);

        card.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        HerMotion.touch(card);
        card.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            cb.openPage(PAGE_PRIVACY);
        });
        return card;
    }

    private static View buildIconsCard(
            Context ctx, HerTokTheme theme, boolean glass, float d, BentoPalette pal, HostCallbacks cb) {
        FrameLayout card = createCardShell(ctx, theme, glass, d, SHAPE_NORM, pal.mintTop, pal.mintBot);
        LinearLayout inner = createCardColumn(ctx, d, 92);

        LinearLayout strip = new LinearLayout(ctx);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = Math.round(10 * d);

        String activeVariant = HerTokConfig.getAppIconVariant();
        int boxSz = Math.round(38 * d);
        for (int i = 0; i < QUICK_ICON_IDS.length; i++) {
            final String vid = QUICK_ICON_IDS[i];
            boolean on = vid.equals(activeVariant) || (i == 0 && "classic".equals(activeVariant));

            FrameLayout tile = new FrameLayout(ctx);
            tile.setClipToOutline(true);
            tile.setOutlineProvider(roundedOutlineProvider(11f * d));
            int ringColor = on ? (glass ? 0xFFFFFFFF : INK_DARK) : 0x00000000;
            tile.setForeground(on
                    ? HerMaxShapes.rounded(0x00000000, ringColor, 2.2f * d, 11f * d)
                    : null);
            if (on) {
                tile.setScaleX(1.07f);
                tile.setScaleY(1.07f);
            }

            ImageView iv = new ImageView(ctx);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Bitmap bmp = HerAppIcons.loadPreview(ctx, vid);
            if (bmp != null && !bmp.isRecycled()) {
                iv.setImageBitmap(bmp);
            } else {
                iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.primaryAccent, true));
            }
            tile.addView(iv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(boxSz, boxSz);
            if (i < QUICK_ICON_IDS.length - 1) tLp.rightMargin = Math.round(6 * d);
            tile.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerMotion.selectBounce(tile);
                HerAppIcons.pinLauncherIcon(ctx, vid);
                cb.rebuildHomeNow();
            });
            strip.addView(tile, tLp);
        }
        inner.addView(strip, sLp);

        View flexGap = new View(ctx);
        inner.addView(flexGap, new LinearLayout.LayoutParams(0, 0, 1f));
        inner.addView(makeCardTitle(ctx, HerLang.tr("Иконка HerTok", "App Icon"), glass ? INK_LIGHT : INK_DARK, 15.5f));

        card.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        HerMotion.touch(card);
        card.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            cb.openPage(PAGE_THEME);
        });
        return card;
    }

    static String loadingStyleLabel(String styleId) {
        String s = HerTokConfig.normalizeLoadingStyle(styleId);
        if (HerLoadingRenderer.STYLE_M3_ORBIT.equals(s)) {
            return HerLang.tr("Material 3 · Дуга", "Material 3 · Arc");
        }
        if (HerLoadingRenderer.STYLE_M3_DOTS.equals(s)) {
            return HerLang.tr("Material You · Точки", "Material You · Dots");
        }
        if (HerLoadingRenderer.STYLE_GLASS_DROP.equals(s)) {
            return HerLang.tr("Жидкое стекло · Орбита", "Liquid Glass · Orbs");
        }
        if (HerLoadingRenderer.STYLE_TIKTOK.equals(s)) {
            return HerLang.tr("Обычный TikTok", "TikTok Stock");
        }
        return HerLang.tr("Material You · Фигуры", "Material 3 · Morph");
    }

    private static View buildLoadingCard(
            Context ctx, HerTokTheme theme, boolean glass, float d, BentoPalette pal, HostCallbacks cb) {
        FrameLayout card = createCardShell(
                ctx, theme, glass, d, SHAPE_LEAF, pal.deepSeaTop, pal.deepSeaBot);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));

        LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(makeCardTitle(ctx,
                HerLang.tr("Стиль загрузки TikTok", "TikTok Loading Style"),
                INK_LIGHT, 16f));

        final TextView sub = makeCardSubtitle(ctx,
                loadingStyleLabel(HerTokConfig.getLoadingStyle())
                        + " · " + HerLang.tr("нажми превью", "tap preview"),
                0xC4F4F6F8);
        sub.setPadding(0, Math.round(3 * d), 0, 0);
        left.addView(sub);

        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lLp.rightMargin = Math.round(12 * d);
        row.addView(left, lLp);

        final FrameLayout previewWell = new FrameLayout(ctx);
        int wellSz = Math.round(52 * d);
        previewWell.setBackground(HerMaxShapes.rounded(
                glass ? 0x26FFFFFF : 0x28000000,
                glass ? 0x3CFFFFFF : 0x24FFFFFF,
                Math.max(1f, 0.9f * d), 18f * d));
        previewWell.addView(
                HerLoadingRenderer.createPreviewView(ctx, HerTokConfig.getLoadingStyle(), theme),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final String[] cycleOrder = {
                HerLoadingRenderer.STYLE_M3_EXPRESSIVE,
                HerLoadingRenderer.STYLE_M3_ORBIT,
                HerLoadingRenderer.STYLE_M3_DOTS,
                HerLoadingRenderer.STYLE_GLASS_DROP,
                HerLoadingRenderer.STYLE_TIKTOK
        };
        HerMotion.touch(previewWell);
        previewWell.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            String cur = HerTokConfig.getLoadingStyle();
            int nextIdx = 0;
            for (int i = 0; i < cycleOrder.length; i++) {
                if (cycleOrder[i].equals(cur)) {
                    nextIdx = (i + 1) % cycleOrder.length;
                    break;
                }
            }
            String next = cycleOrder[nextIdx];
            HerTokConfig.setLoadingStyle(next);
            previewWell.removeAllViews();
            previewWell.addView(
                    HerLoadingRenderer.createPreviewView(ctx, next, theme),
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            sub.setText(loadingStyleLabel(next) + " · " + HerLang.tr("нажми превью", "tap preview"));
            HerMotion.selectBounce(previewWell);
            HerMotion.change(sub);
        });
        row.addView(previewWell, new LinearLayout.LayoutParams(wellSz, wellSz));

        card.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        HerMotion.touch(card);
        card.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            cb.openPage(PAGE_THEME);
        });
        return card;
    }

    private static View buildCatsCard(
            Context ctx, HerTokTheme theme, boolean glass, float d, BentoPalette pal, HostCallbacks cb) {
        FrameLayout card = createCardShell(ctx, theme, glass, d, SHAPE_SOFT, pal.sandTop, pal.sandBot);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));

        LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        int ink = glass ? INK_LIGHT : INK_DARK;
        int subInk = glass ? 0xB8F4F6F8 : 0xB8101614;

        left.addView(makeCardTitle(ctx, HerLang.tr("Котики Her", "Her Cats"), ink, 17.5f));
        TextView sub = makeCardSubtitle(ctx,
                HerTokConfig.isCatsEnabled()
                        ? (HerLang.tr("На экране: ", "Active: ") + HerTokConfig.getCatsCount() + "x · " + HerLang.tr("скины и физика", "skins & physics"))
                        : HerLang.tr("Интерактивный питомец на экране · скины", "Interactive buddy on screen · skins"),
                subInk);
        sub.setPadding(0, Math.round(4 * d), 0, 0);
        left.addView(sub);

        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lLp.rightMargin = Math.round(10 * d);
        row.addView(left, lLp);

        Bitmap noteCat = HerCatPlayground.getMascotPreviewBitmap(ctx, 0);
        if (noteCat != null && !noteCat.isRecycled()) {
            ImageView catIv = new ImageView(ctx);
            catIv.setImageBitmap(noteCat);
            catIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            row.addView(catIv, new LinearLayout.LayoutParams(Math.round(74 * d), Math.round(74 * d)));
        }

        card.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        HerMotion.touch(card);
        card.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            cb.openCatsSheet();
        });
        return card;
    }

    private static View buildQuickUtilityStrip(
            Context ctx, HerTokTheme theme, boolean glass, float d, HostCallbacks cb) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = Math.round(2 * d);
        rLp.bottomMargin = Math.round(4 * d);
        row.setLayoutParams(rLp);

        int dmCnt = HerDmFeed.count();
        int wlCnt = HerWatchLater.count();
        int todayMin = HerTokWellbeing.getTodayMinutes(ctx);
        String histLabel = todayMin > 0
                ? HerTokWellbeing.formatMinutesLabel(todayMin)
                : HerLang.tr("История", "History");

        String[] labels = {
                HerLang.tr("Позже", "Later") + (wlCnt > 0 ? " · " + wlCnt : ""),
                HerLang.tr("ЛС", "DMs") + (dmCnt > 0 ? " · " + dmCnt : ""),
                HerLang.tr("Огоньки", "Streaks"),
                histLabel
        };
        Runnable[] actions = {
                cb::openWatchLater,
                cb::openDmFeed,
                () -> cb.openPage(PAGE_STREAKS),
                () -> cb.openPage(PAGE_HISTORY)
        };

        for (int i = 0; i < labels.length; i++) {
            final Runnable act = actions[i];
            TextView pill = new TextView(ctx);
            pill.setText(labels[i]);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setEllipsize(TextUtils.TruncateAt.END);
            pill.setPadding(Math.round(6 * d), Math.round(9 * d), Math.round(6 * d), Math.round(9 * d));

            int bg = glass ? 0x16FFFFFF : (theme.isDark ? 0xFF14171D : 0xFFEAEFF5);
            int fg = glass ? 0xFFE6EAEF : (theme.isDark ? 0xFFD4DBE4 : INK_DARK);
            int stroke = glass ? 0x24FFFFFF : 0x00000000;
            pill.setTextColor(fg);
            pill.setBackground(HerMaxShapes.rippleRounded(
                    bg, theme.ripple, stroke, stroke == 0 ? 0f : Math.max(1f, 0.7f * d), 999f));
            HerMotion.touch(pill);
            pill.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                if (act != null) act.run();
            });

            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < labels.length - 1) pLp.rightMargin = Math.round(6 * d);
            row.addView(pill, pLp);
        }
        return row;
    }

    private static void addSplitRow(
            LinearLayout parent, float d, View leftCard, float leftWeight, View rightCard, float rightWeight) {
        LinearLayout row = new LinearLayout(parent.getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = Math.round(8 * d);

        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, leftWeight);
        lLp.rightMargin = Math.round(8 * d);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, rightWeight);
        row.addView(leftCard, lLp);
        row.addView(rightCard, rLp);
        parent.addView(row, rowLp);
    }

    private static void addFullRow(LinearLayout parent, float d, View card) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(8 * d);
        parent.addView(card, lp);
    }

    private static FrameLayout createCardShell(
            Context ctx, HerTokTheme theme, boolean glass, float d, int shape, int gradTop, int gradBot) {
        FrameLayout card = new FrameLayout(ctx);
        float[] radii = shapeRadii(shape, d);
        card.setClipToOutline(true);
        card.setOutlineProvider(cornersOutlineProvider(radii));
        card.setBackground(makeCardBackground(glass, gradTop, gradBot, shape, d, theme.ripple));
        return card;
    }

    private static LinearLayout createCardColumn(Context ctx, float d, int minHeightDp) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Math.round(14 * d), Math.round(14 * d), Math.round(14 * d), Math.round(14 * d));
        if (minHeightDp > 0) col.setMinimumHeight(Math.round(minHeightDp * d));
        return col;
    }

    private static TextView makeCardTitle(Context ctx, String text, int color, float sp) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setLetterSpacing(-0.01f);
        tv.setLineSpacing(0f, 1.12f);
        tv.setMaxLines(2);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        return tv;
    }

    private static TextView makeCardSubtitle(Context ctx, String text, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setMaxLines(2);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        return tv;
    }

    private static HerMaxSwitch createBentoSwitch(
            Context ctx, HerTokTheme theme, boolean glass, boolean lightCard, int darkAccent, boolean initial) {
        HerMaxSwitch sw = new HerMaxSwitch(ctx, theme, initial);
        if (glass) {
            sw.setBentoColors(0x2EFFFFFF, 0xFF30D158, 0xFFFFFFFF, 0xFFFFFFFF);
        } else if (lightCard) {
            sw.setBentoColors(0x33101614, INK_DARK, 0xFFFFFFFF, 0xFFFFFFFF);
        } else {
            sw.setBentoColors(0x29FFFFFF, darkAccent, 0xFFFFFFFF, 0xFF0E161D);
        }
        return sw;
    }

    private static float[] shapeRadii(int shape, float d) {
        float big = 28f * d;
        float norm = 26f * d;
        float pinch = 12f * d;
        switch (shape) {
            case SHAPE_LEAF:
                return new float[]{big, big, pinch, pinch, big, big, big, big};
            case SHAPE_DROP:
                return new float[]{pinch, pinch, big, big, big, big, big, big};
            case SHAPE_SOFT:
                return new float[]{big, big, big, big, pinch, pinch, big, big};
            case SHAPE_NORM:
            default:
                return new float[]{norm, norm, norm, norm, norm, norm, norm, norm};
        }
    }

    private static Drawable makeCardBackground(
            boolean glass, int topCol, int botCol, int shape, float d, int rippleCol) {
        float[] radii = shapeRadii(shape, d);
        if (glass) {
            return HerMaxShapes.iosGlassCorners(
                    0x16FFFFFF, 0x28FFFFFF, true, d,
                    radii[0], radii[2], radii[4], radii[6]);
        }
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{topCol, botCol});
        grad.setCornerRadii(radii);
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(rippleCol & 0x26FFFFFF), grad, null);
    }

    private static Drawable makeDashedBubbleDrawable(float d) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(0x47000000);
        gd.setCornerRadius(13f * d);
        gd.setStroke(Math.max(1, Math.round(1f * d)), 0x3DFFFFFF, 4f * d, 3f * d);
        return gd;
    }

    private static ViewOutlineProvider roundedOutlineProvider(final float r) {
        return new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        };
    }

    private static ViewOutlineProvider cornersOutlineProvider(final float[] radii) {
        return new ViewOutlineProvider() {
            private final Path clipPath = new Path();
            private final RectF rf = new RectF();
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                int w = view.getWidth();
                int h = view.getHeight();
                if (w <= 0 || h <= 0) return;
                if (Math.abs(radii[0] - radii[2]) < 0.5f && Math.abs(radii[0] - radii[4]) < 0.5f) {
                    outline.setRoundRect(0, 0, w, h, radii[0]);
                    return;
                }
                rf.set(0f, 0f, w, h);
                clipPath.reset();
                clipPath.addRoundRect(rf, radii, Path.Direction.CW);
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    outline.setPath(clipPath);
                } else if (clipPath.isConvex()) {
                    outline.setConvexPath(clipPath);
                } else {
                    outline.setRoundRect(0, 0, w, h, Math.min(radii[0], radii[4]));
                }
            }
        };
    }

    private static void addCornerWatermark(FrameLayout card, int artType, boolean darkSurface, float d) {
        ImageView wm = new ImageView(card.getContext());
        wm.setImageDrawable(new BentoWatermarkDrawable(artType, darkSurface));
        int sz = artType == ART_WAVE ? Math.round(88 * d) : Math.round(74 * d);
        int hSz = artType == ART_WAVE ? Math.round(62 * d) : sz;
        FrameLayout.LayoutParams wLp = new FrameLayout.LayoutParams(sz, hSz);
        wLp.gravity = Gravity.BOTTOM | Gravity.END;
        wLp.rightMargin = Math.round(-10 * d);
        wLp.bottomMargin = Math.round(-10 * d);
        card.addView(wm, 0, wLp);
    }

    private static void openExternalUrl(Context ctx, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable t) {
            HerLog.w("HerBentoHome", "Failed to open external link: " + url, t);
            Toast.makeText(ctx, url, Toast.LENGTH_SHORT).show();
        }
    }

    interface BoolAction {
        void accept(boolean value);
    }

    /**
     * Chunky multi-layer filled silhouette watermarks anchored at card corners.
     * Precomputes paths only on bounds change; zero allocations during draw().
     */
    private static final class BentoWatermarkDrawable extends Drawable {
        private final int artType;
        private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint midP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cutoutP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path pMain = new Path();
        private final Path pSub = new Path();
        private final RectF rf = new RectF();
        private int lastW = -1, lastH = -1;

        BentoWatermarkDrawable(int artType, boolean darkSurface) {
            this.artType = artType;
            int fg = darkSurface ? 0xFFFFFFFF : INK_DARK;
            int baseAlpha = darkSurface ? 41 : 46; // ~0.16 / ~0.18
            fillP.setColor((fg & 0x00FFFFFF) | (baseAlpha << 24));
            fillP.setStyle(Paint.Style.FILL);

            midP.setColor((fg & 0x00FFFFFF) | (Math.round(baseAlpha * 0.6f) << 24));
            midP.setStyle(Paint.Style.FILL);

            cutoutP.setColor(darkSurface ? 0x38000000 : 0x62FFFFFF);
            cutoutP.setStyle(Paint.Style.STROKE);
            cutoutP.setStrokeCap(Paint.Cap.ROUND);
            cutoutP.setStrokeJoin(Paint.Join.ROUND);
        }

        private void rebuildGeometry(float w, float h) {
            pMain.reset();
            pSub.reset();
            float s = Math.min(w, h) / 64f;

            switch (artType) {
                case ART_GHOST: {
                    pMain.moveTo(32f * s, 6f * s);
                    pMain.cubicTo(19.8f * s, 6f * s, 10f * s, 15.8f * s, 10f * s, 28f * s);
                    pMain.lineTo(10f * s, 54f * s);
                    pMain.lineTo(17.5f * s, 48.5f * s);
                    pMain.lineTo(24.5f * s, 54f * s);
                    pMain.lineTo(32f * s, 48.5f * s);
                    pMain.lineTo(39.5f * s, 54f * s);
                    pMain.lineTo(46.5f * s, 48.5f * s);
                    pMain.lineTo(54f * s, 54f * s);
                    pMain.lineTo(54f * s, 28f * s);
                    pMain.cubicTo(54f * s, 15.8f * s, 44.2f * s, 6f * s, 32f * s, 6f * s);
                    pMain.close();

                    pSub.addCircle(24.5f * s, 27f * s, 3.6f * s, Path.Direction.CW);
                    pSub.addCircle(39.5f * s, 27f * s, 3.6f * s, Path.Direction.CW);
                    break;
                }
                case ART_SHIELD: {
                    pMain.moveTo(32f * s, 6f * s);
                    pMain.lineTo(10f * s, 15.5f * s);
                    pMain.lineTo(10f * s, 30.5f * s);
                    pMain.cubicTo(10f * s, 44.3f * s, 19.2f * s, 55.9f * s, 32f * s, 59.5f * s);
                    pMain.cubicTo(44.8f * s, 55.9f * s, 54f * s, 44.3f * s, 54f * s, 30.5f * s);
                    pMain.lineTo(54f * s, 15.5f * s);
                    pMain.close();

                    pSub.moveTo(22f * s, 32f * s);
                    pSub.lineTo(29f * s, 39f * s);
                    pSub.lineTo(42f * s, 25f * s);
                    cutoutP.setStrokeWidth(5.5f * s);
                    break;
                }
                case ART_DL: {
                    rf.set(12f * s, 45f * s, 52f * s, 54f * s);
                    pMain.addRoundRect(rf, 4.5f * s, 4.5f * s, Path.Direction.CW);

                    pSub.moveTo(32f * s, 9f * s);
                    pSub.lineTo(32f * s, 35f * s);
                    pSub.moveTo(21f * s, 24f * s);
                    pSub.lineTo(32f * s, 35f * s);
                    pSub.lineTo(43f * s, 24f * s);
                    cutoutP.setStrokeWidth(8.2f * s);
                    break;
                }
                case ART_WAVE: {
                    float xs = w / 90f;
                    float ys = h / 64f;
                    float[] bx = {6f, 21f, 36f, 51f, 66f};
                    float[] by = {24f, 12f, 20f, 8f, 18f};
                    float[] bh = {20f, 44f, 28f, 50f, 32f};
                    for (int i = 0; i < bx.length; i++) {
                        rf.set(bx[i] * xs, by[i] * ys, (bx[i] + 9f) * xs, (by[i] + bh[i]) * ys);
                        pMain.addRoundRect(rf, 4.5f * xs, 4.5f * xs, Path.Direction.CW);
                    }
                    break;
                }
                case ART_FEED: {
                    rf.set(8f * s, 8f * s, 30f * s, 36f * s);
                    pMain.addRoundRect(rf, 7f * s, 7f * s, Path.Direction.CW);
                    rf.set(34f * s, 31f * s, 56f * s, 56f * s);
                    pMain.addRoundRect(rf, 7f * s, 7f * s, Path.Direction.CW);

                    rf.set(34f * s, 8f * s, 56f * s, 27f * s);
                    pSub.addRoundRect(rf, 6f * s, 6f * s, Path.Direction.CW);
                    rf.set(8f * s, 40f * s, 30f * s, 56f * s);
                    pSub.addRoundRect(rf, 6f * s, 6f * s, Path.Direction.CW);
                    break;
                }
                case ART_GLOBE: {
                    pMain.addCircle(32f * s, 32f * s, 24f * s, Path.Direction.CW);
                    rf.set(21f * s, 8f * s, 43f * s, 56f * s);
                    pSub.addOval(rf, Path.Direction.CW);
                    pSub.moveTo(9f * s, 32f * s);
                    pSub.lineTo(55f * s, 32f * s);
                    pSub.moveTo(14f * s, 21f * s);
                    pSub.lineTo(50f * s, 21f * s);
                    pSub.moveTo(14f * s, 43f * s);
                    pSub.lineTo(50f * s, 43f * s);
                    cutoutP.setStrokeWidth(3.2f * s);
                    break;
                }
                case ART_PUZZLE: {
                    rf.set(11f * s, 14f * s, 51f * s, 54f * s);
                    pMain.addRoundRect(rf, 6f * s, 6f * s, Path.Direction.CW);
                    pMain.addCircle(31f * s, 12f * s, 6.5f * s, Path.Direction.CW);
                    pMain.addCircle(53f * s, 34f * s, 6.5f * s, Path.Direction.CW);
                    break;
                }
                case ART_FLAME: {
                    pMain.moveTo(34f * s, 6f * s);
                    pMain.cubicTo(35.5f * s, 15.5f * s, 28f * s, 20.5f * s, 28f * s, 27.5f * s);
                    pMain.cubicTo(28f * s, 31.5f * s, 30.8f * s, 34.5f * s, 34.8f * s, 34.5f * s);
                    pMain.cubicTo(39.4f * s, 34.5f * s, 42.2f * s, 30.5f * s, 41.8f * s, 25.3f * s);
                    pMain.cubicTo(48.6f * s, 29.7f * s, 52f * s, 36.5f * s, 52f * s, 43.1f * s);
                    pMain.cubicTo(52f * s, 54.1f * s, 43f * s, 62.1f * s, 32f * s, 62.1f * s);
                    pMain.cubicTo(21f * s, 62.1f * s, 12f * s, 54.1f * s, 12f * s, 43.1f * s);
                    pMain.cubicTo(12f * s, 33.3f * s, 18f * s, 25.9f * s, 24.6f * s, 20.1f * s);
                    pMain.cubicTo(27.1f * s, 17.8f * s, 30.8f * s, 12.6f * s, 34f * s, 6f * s);
                    pMain.close();
                    break;
                }
                case ART_PALETTE:
                default: {
                    float cx = w * 0.5f;
                    float cy = h * 0.5f;
                    float baseR = Math.min(w, h) * 0.36f;
                    float waveR = Math.min(w, h) * 0.09f;
                    int lobes = 12;
                    for (int i = 0; i <= 72; i++) {
                        double ang = (i / 72.0) * Math.PI * 2.0;
                        float r = baseR + waveR * (float) Math.cos(ang * lobes);
                        float px = cx + r * (float) Math.cos(ang);
                        float py = cy + r * (float) Math.sin(ang);
                        if (i == 0) pMain.moveTo(px, py);
                        else pMain.lineTo(px, py);
                    }
                    pMain.close();
                    break;
                }
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            if (b.width() != lastW || b.height() != lastH) {
                lastW = b.width();
                lastH = b.height();
                rebuildGeometry(b.width(), b.height());
            }
            int saved = canvas.save();
            canvas.translate(b.left, b.top);
            if (artType == ART_DL) {
                canvas.drawPath(pMain, fillP);
                cutoutP.setColor(fillP.getColor());
                canvas.drawPath(pSub, cutoutP);
            } else if (artType == ART_SHIELD || artType == ART_GLOBE) {
                canvas.drawPath(pMain, fillP);
                canvas.drawPath(pSub, cutoutP);
            } else if (artType == ART_GHOST) {
                canvas.drawPath(pMain, fillP);
                cutoutP.setStyle(Paint.Style.FILL);
                canvas.drawPath(pSub, cutoutP);
                cutoutP.setStyle(Paint.Style.STROKE);
            } else if (artType == ART_FEED) {
                canvas.drawPath(pMain, fillP);
                canvas.drawPath(pSub, midP);
            } else {
                canvas.drawPath(pMain, fillP);
            }
            canvas.restoreToCount(saved);
        }

        @Override public void setAlpha(int alpha) { fillP.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { fillP.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
