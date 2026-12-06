/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Genuine Google Material You 3 Expressive Settings Hub for HerTok v2.4.0.
 *
 * Works BOTH natively embedded inside TikTok Settings' "Настройки HerTok" tab
 * (`buildEmbeddedSettingsView`) AND as a standalone Activity (`launch`).
 *
 * Design principles (Pixel Android 16 Material 3 Expressive):
 * - Radial-glow Hero Bento containers + 2x2 Expressive Quick-Action Bento grid.
 * - Pure tonal container elevation (surface -> surfaceContainer -> surfaceContainerHigh).
 * - Segmented grouped list items (22dp outer / 5dp inner corners with 2.5dp gaps) + ExpressiveSlider.
 * - Live animated previews for Themes/All Colors, Material You Avatar Shapes,
 *   iPhone Liquid Glass Dock, and `dlz10.xyz` ("АГАНЕК!!") Auto-Streak Scheduler.
 */
public final class HerTokStudioActivity extends Activity {

    private static final int PAGE_HOME = 0;
    private static final int PAGE_THEME = 1;
    private static final int PAGE_DOCK = 2;
    private static final int PAGE_STREAKS = 3;
    private static final int PAGE_PROFILE = 4;
    private static final int PAGE_FEED = 5;
    private static final int PAGE_PLAYER = 6;
    private static final int PAGE_PRIVACY = 7;
    private static final int PAGE_SYSTEM = 8;

    private StudioHost host;

    public static void launch(Context ctx) {
        if (ctx == null) return;
        try {
            Intent i = new Intent(ctx, HerTokStudioActivity.class);
            if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Builds the full Material You 3 Expressive HerTok Settings UI embedded directly
     * inside TikTok's Settings screen ("Настройки HerTok" tab).
     */
    public static View buildEmbeddedSettingsView(Context ctx, Runnable onExitEmbedded) {
        StudioHost h = new StudioHost(ctx, true, onExitEmbedded);
        return h.root;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        HerTokConfig.ensureInit();
        host = new StudioHost(this, false, this::finish);
        setContentView(host.root);
        applyWindowBars();
    }

    private void applyWindowBars() {
        try {
            HerTokTheme t = HerTokTheme.resolve(this);
            Window w = getWindow();
            if (w == null) return;
            w.setStatusBarColor(t.bgCanvas);
            w.setNavigationBarColor(t.bgCanvas);
            if (Build.VERSION.SDK_INT >= 23) {
                View decor = w.getDecorView();
                int flags = decor.getSystemUiVisibility();
                if (t.isLight) {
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

    @Override
    public void onBackPressed() {
        if (host != null && host.handleBack()) return;
        super.onBackPressed();
    }

    // =========================================================================
    // Core Material You 3 Expressive Controller (Shared by Activity + Embedded)
    // =========================================================================

    private static final class StudioHost {
        final Context ctx;
        final Activity activity;
        final boolean embedded;
        final Runnable onExit;
        final float d;
        final Handler main = new Handler(Looper.getMainLooper());

        final LinearLayout root;
        final LinearLayout topBar;
        final ImageView backIcon;
        final ImageView themeQuickBtn;
        final TextView titleTv;
        final TextView subtitleTv;
        final ScrollView scroll;
        final LinearLayout body;

        HerTokTheme theme;
        int currentPage = PAGE_HOME;
        String searchQuery = "";
        String activeStickerFilter = "Все";
        final List<SearchEntry> searchIndex = new ArrayList<>();
        int catTapCount = 0;
        long catLastTapMs = 0L;

        StudioHost(Context ctx, boolean embedded, Runnable onExit) {
            this.ctx = ctx;
            this.activity = unwrapActivity(ctx);
            this.embedded = embedded;
            this.onExit = onExit;
            this.d = ctx.getResources().getDisplayMetrics().density;
            this.theme = HerTokTheme.resolve(ctx);

            root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(theme.bgCanvas);

            // Clean M3 Expressive Top App Bar (NO monospace slop, NO heavy border)
            topBar = new LinearLayout(ctx);
            topBar.setOrientation(LinearLayout.HORIZONTAL);
            topBar.setGravity(Gravity.CENTER_VERTICAL);
            int topInset = embedded ? Math.round(6 * d) : Math.round(12 * d);
            topBar.setPadding(Math.round(14 * d), topInset, Math.round(16 * d), Math.round(8 * d));

            backIcon = new ImageView(ctx);
            backIcon.setPadding(Math.round(10 * d), Math.round(10 * d), Math.round(10 * d), Math.round(10 * d));
            backIcon.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                if (!handleBack() && onExit != null) onExit.run();
            });
            topBar.addView(backIcon, new LinearLayout.LayoutParams(Math.round(42 * d), Math.round(42 * d)));

            LinearLayout titleCol = new LinearLayout(ctx);
            titleCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = Math.round(6 * d);

            titleTv = new TextView(ctx);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
            titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            titleTv.setSingleLine(true);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            titleCol.addView(titleTv);

            subtitleTv = new TextView(ctx);
            subtitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            subtitleTv.setSingleLine(true);
            subtitleTv.setEllipsize(TextUtils.TruncateAt.END);
            titleCol.addView(subtitleTv);
            topBar.addView(titleCol, tlp);

            // Quick Light / Dark / AMOLED polarity switcher pill in Top App Bar
            themeQuickBtn = new ImageView(ctx);
            themeQuickBtn.setPadding(Math.round(10 * d), Math.round(10 * d), Math.round(10 * d), Math.round(10 * d));
            HerMotion.touch(themeQuickBtn);
            themeQuickBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerMotion.selectBounce(themeQuickBtn);
                String cur = HerTokConfig.getThemeMode();
                String next;
                if ("dark".equals(cur)) {
                    next = "amoled";
                } else if ("amoled".equals(cur)) {
                    next = "light";
                } else {
                    next = "dark";
                }
                HerTokConfig.setString(HerTokConfig.KEY_THEME_MODE, next);
                Toast.makeText(ctx, "Тема: " + polarityLabel(next), Toast.LENGTH_SHORT).show();
                refreshThemeAndPage(true);
            });
            topBar.addView(themeQuickBtn, new LinearLayout.LayoutParams(Math.round(40 * d), Math.round(40 * d)));

            root.addView(topBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            scroll = new ScrollView(ctx);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setClipToPadding(false);
            body = new LinearLayout(ctx);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(Math.round(16 * d), Math.round(4 * d), Math.round(16 * d), Math.round(36 * d));
            scroll.addView(body, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            buildSearchIndex();
            renderPage(PAGE_HOME, 0f);
        }

        boolean handleBack() {
            if (currentPage != PAGE_HOME) {
                renderPage(PAGE_HOME, -1f);
                return true;
            }
            return false;
        }

        void refreshThemeAndPage(boolean animate) {
            theme = HerTokTheme.resolve(ctx);
            root.setBackgroundColor(theme.bgCanvas);
            if (!embedded && activity instanceof HerTokStudioActivity) {
                ((HerTokStudioActivity) activity).applyWindowBars();
            } else if (embedded) {
                HerTokEntryRow.refreshEmbeddedChrome();
            }
            if (animate) {
                HerMotion.change(root);
            }
            renderPage(currentPage, 0f);
        }

        void renderPage(int page, float dir) {
            currentPage = page;
            theme = HerTokTheme.resolve(ctx);
            root.setBackgroundColor(theme.bgCanvas);
            topBar.setBackgroundColor(theme.bgCanvas);

            boolean showBack = !embedded || page != PAGE_HOME;
            backIcon.setVisibility(showBack ? View.VISIBLE : View.GONE);
            backIcon.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_BACK, theme.textPrimary));
            backIcon.setBackground(HerMaxShapes.ripplePill(Color.TRANSPARENT, theme.ripple, 0, 0f));

            themeQuickBtn.setVisibility(page == PAGE_HOME ? View.VISIBLE : View.GONE);
            themeQuickBtn.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    theme.isDark ? HerMaxShapes.GlyphDrawable.ICON_SUN : HerMaxShapes.GlyphDrawable.ICON_MOON,
                    theme.primaryAccent));
            themeQuickBtn.setBackground(HerMaxShapes.ripplePill(theme.surfaceElevated, theme.ripple, 0, 0f));

            titleTv.setTextColor(theme.textPrimary);
            subtitleTv.setTextColor(theme.textSecondary);
            updateHeaderForPage(page);

            Runnable swap = () -> {
                body.removeAllViews();
                scroll.scrollTo(0, 0);
                switch (page) {
                    case PAGE_THEME: buildThemeAndAvatarsPage(); break;
                    case PAGE_DOCK: buildDockPage(); break;
                    case PAGE_STREAKS: buildStreaksPage(); break;
                    case PAGE_PROFILE: buildProfilePage(); break;
                    case PAGE_FEED: buildFeedPage(); break;
                    case PAGE_PLAYER: buildPlayerPage(); break;
                    case PAGE_PRIVACY: buildPrivacyPage(); break;
                    case PAGE_SYSTEM: buildSystemPage(); break;
                    case PAGE_HOME:
                    default: buildHomePage(); break;
                }
                if (dir != 0f) {
                    HerMotion.staggerChildren(body);
                }
            };

            if (dir != 0f) {
                HerMotion.navigate(body, dir, swap);
            } else {
                swap.run();
            }
        }

        private void updateHeaderForPage(int page) {
            String t;
            String s = "";
            switch (page) {
                case PAGE_THEME: t = "Оформление и цвета"; s = "Material You 3 · все цвета и формы аватарок"; break;
                case PAGE_DOCK: t = "Нижняя панель"; s = "iPhone Liquid Glass · стиль, высота и вкладки"; break;
                case PAGE_STREAKS: t = "Авто-огоньки и стикеры"; s = "Расписание, стикеры и превью dlz10.xyz"; break;
                case PAGE_PROFILE: t = "Профиль и значки"; s = "Облачные бейджи, рамки, ник и аватары"; break;
                case PAGE_FEED: t = "Лента и скачивание"; s = "Без водяного знака, выбор качества, AdBlock"; break;
                case PAGE_PLAYER: t = "Плеер и комфорт"; s = "120 Гц, скорость, перемотка и защита глаз"; break;
                case PAGE_PRIVACY: t = "Приватность Ghost"; s = "Невидимка в ЛС, историях, профилях и комментах"; break;
                case PAGE_SYSTEM: t = "Редактор, регион и система"; s = "Редактор экрана v3, 60+ стран и пресеты"; break;
                case PAGE_HOME:
                default: t = "Настройки HerTok"; s = "v" + HerTokUpdater.CURRENT_VERSION + " · Material You 3 Expressive"; break;
            }
            titleTv.setText(t);
            subtitleTv.setText(s);
            subtitleTv.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);
        }

        // =====================================================================
        // PAGE 0: HOME (Pixel Android 16 Material You 3 Settings Hub)
        // =====================================================================

        private void buildHomePage() {
            // Pill Search Bar (genuine Android 15/16 Pixel Settings search bar)
            LinearLayout searchBox = new LinearLayout(ctx);
            searchBox.setOrientation(LinearLayout.HORIZONTAL);
            searchBox.setGravity(Gravity.CENTER_VERTICAL);
            searchBox.setBackground(HerMaxShapes.pill(theme.surfaceElevated, 0, 0f));
            searchBox.setPadding(Math.round(16 * d), Math.round(4 * d), Math.round(14 * d), Math.round(4 * d));

            ImageView sIco = new ImageView(ctx);
            sIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_SEARCH, theme.textSecondary));
            searchBox.addView(sIco, new LinearLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d)));

            EditText searchInput = new EditText(ctx);
            searchInput.setHint("Поиск по настройкам HerTok");
            searchInput.setHintTextColor(theme.textSecondary);
            searchInput.setTextColor(theme.textPrimary);
            searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            searchInput.setBackground(null);
            searchInput.setSingleLine(true);
            searchInput.setText(searchQuery);
            searchInput.setPadding(Math.round(10 * d), Math.round(10 * d), Math.round(8 * d), Math.round(10 * d));
            searchBox.addView(searchInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sbLp.bottomMargin = Math.round(14 * d);
            body.addView(searchBox, sbLp);

            final LinearLayout dynamicHost = new LinearLayout(ctx);
            dynamicHost.setOrientation(LinearLayout.VERTICAL);
            body.addView(dynamicHost, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            Runnable renderHomeContent = () -> {
                dynamicHost.removeAllViews();
                String q = searchQuery.trim().toLowerCase(Locale.ROOT);
                if (!q.isEmpty()) {
                    List<SearchEntry> hits = new ArrayList<>();
                    for (SearchEntry e : searchIndex) {
                        if (e.haystack.contains(q)) hits.add(e);
                    }
                    if (hits.isEmpty()) {
                        addInfoCard(dynamicHost, "Ничего не найдено", "Попробуй другой запрос — например «стикер», «панель», «цвет» или «регион».");
                    } else {
                        for (int i = 0; i < hits.size(); i++) {
                            SearchEntry e = hits.get(i);
                            int pos = groupPos(i, hits.size());
                            addNavRow(dynamicHost, pos, e.icon, theme.catBg(e.catIdx), theme.catFg(e.catIdx),
                                    e.title, e.subtitle, () -> {
                                        if (e.page == PAGE_HOME) {
                                            searchQuery = "";
                                            renderPage(PAGE_HOME, 1f);
                                            if (HerTokConfig.isCatsUnlocked()) showCatsControlSheet();
                                        } else {
                                            renderPage(e.page, 1f);
                                        }
                                    });
                        }
                    }
                    return;
                }

                // Flagship Radial-Glow Material You Hero Card + Live Dock Preview
                dynamicHost.addView(buildCompactLivePreviewCard(true));

                // 2x2 Expressive Quick-Action Bento Grid
                addSectionHeader(dynamicHost, "Быстрый доступ");
                addHomeBentoGrid(dynamicHost);

                // Group 1: Core TikTok Modules (with live status pills)
                addSectionHeader(dynamicHost, "Функции и персонализация");
                addNavRow(dynamicHost, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_BADGE,
                        theme.catBg(0), theme.catFg(0),
                        "Профиль, значки и рамки",
                        HerTokConfig.getCurHandle().isEmpty() ? "Облачные значки и декор профиля" : "@" + HerTokConfig.getCurHandle(),
                        HerTokConfig.isBadgesEnabled() ? "Значки" : null,
                        () -> renderPage(PAGE_PROFILE, 1f));
                addNavRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                        theme.catBg(3), theme.catFg(3),
                        "Лента, фильтры и скачивание",
                        "Без водяного знака, выбор качества/MP3, AdBlock",
                        HerTokConfig.isWatermarkFree() ? "Без знака" : null,
                        () -> renderPage(PAGE_FEED, 1f));
                addNavRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_PLAY,
                        theme.catBg(4), theme.catFg(4),
                        "Плеер, 120 Гц и комфорт глаз",
                        "Скорость, автоскролл, волновая полоса, HDR",
                        HerTokConfig.isLockHighHz() ? "120 Гц" : null,
                        () -> renderPage(PAGE_PLAYER, 1f));
                boolean ghostAny = HerTokConfig.isGhostRead() || HerTokConfig.isGhostTyping()
                        || HerTokConfig.isGhostStory() || HerTokConfig.isGhostProfile();
                addNavRow(dynamicHost, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_SHIELD,
                        theme.catBg(6), theme.catFg(6),
                        "Приватность Ghost и комментарии",
                        "Скрыть прочтение, набор, визиты и антиудаление",
                        ghostAny ? "Ghost" : null,
                        () -> renderPage(PAGE_PRIVACY, 1f));

                // Group 2: Region, Presets & System
                addSectionHeader(dynamicHost, "Регион и система");
                addNavRow(dynamicHost, HerMaxShapes.POS_SINGLE, HerMaxShapes.GlyphDrawable.ICON_TUNE,
                        theme.catBg(2), theme.catFg(2),
                        "Редактор экрана v3, регион и пресеты",
                        "Страна, бэкап настроек, обновления и слабый телефон",
                        HerTokConfig.isRegionEnabled() ? HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT) : "Выкл",
                        () -> renderPage(PAGE_SYSTEM, 1f));

                if (HerTokConfig.isPendingRestart()) {
                    addSpacer(dynamicHost, 12);
                    addActionButton(dynamicHost, "Перезапустить TikTok для применения региона", true, () -> restartApp());
                }
            };

            searchInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    searchQuery = s == null ? "" : s.toString();
                    renderHomeContent.run();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
            renderHomeContent.run();
        }

        private void addHomeBentoGrid(LinearLayout parent) {
            LinearLayout row1 = new LinearLayout(ctx);
            row1.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            r1Lp.bottomMargin = Math.round(8 * d);

            String streakSub = HerTokConfig.isStreakSchedEnabled()
                    ? ("В " + HerTokConfig.formatStreakSchedTime() + " · " + HerTokStreaks.formatSelectedDaysShort())
                    : (HerTokConfig.isStreakAutoExtend() ? "Автопродление активно" : "Выбрать время и стикер");
            View tileStreaks = buildBentoTile(
                    true, HerMaxShapes.GlyphDrawable.ICON_FIRE,
                    theme.primaryAccent, theme.onPrimaryAccent,
                    "Авто-огоньки", streakSub,
                    () -> renderPage(PAGE_STREAKS, 1f));
            View tileTheme = buildBentoTile(
                    false, HerMaxShapes.GlyphDrawable.ICON_PALETTE,
                    theme.catBg(1), theme.catFg(1),
                    "Темы и цвета",
                    polarityLabel(HerTokConfig.getThemeMode()) + " · " + HerAvatarShapes.labelFor(HerTokConfig.getAvatarShape()),
                    () -> renderPage(PAGE_THEME, 1f));

            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            leftLp.rightMargin = Math.round(4 * d);
            LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            rightLp.leftMargin = Math.round(4 * d);
            row1.addView(tileStreaks, leftLp);
            row1.addView(tileTheme, rightLp);
            parent.addView(row1, r1Lp);

            LinearLayout row2 = new LinearLayout(ctx);
            row2.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            r2Lp.bottomMargin = Math.round(4 * d);

            View tileDock = buildBentoTile(
                    false, HerMaxShapes.GlyphDrawable.ICON_DOCK,
                    theme.catBg(2), theme.catFg(2),
                    "Панель iPhone",
                    dockModeLabel(HerTokConfig.getDesignMode()) + " · " + HerTokConfig.getDockHeightDp() + " dp",
                    () -> renderPage(PAGE_DOCK, 1f));
            View tileEditor = buildBentoTile(
                    false, HerMaxShapes.GlyphDrawable.ICON_EDIT,
                    theme.catBg(5), theme.catFg(5),
                    "Редактор UI v3",
                    "Скрыть и двигать элементы",
                    this::launchUiEditor);

            LinearLayout.LayoutParams leftLp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            leftLp2.rightMargin = Math.round(4 * d);
            LinearLayout.LayoutParams rightLp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            rightLp2.leftMargin = Math.round(4 * d);
            row2.addView(tileDock, leftLp2);
            row2.addView(tileEditor, rightLp2);
            parent.addView(row2, r2Lp);
        }

        private View buildBentoTile(
                boolean featured, int iconType, int icoBg, int icoFg,
                String title, String subtitle, Runnable onClick) {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            int bg = featured ? theme.primaryContainer : theme.surfaceCard;
            card.setBackground(HerMaxShapes.rippleRounded(bg, theme.ripple, 0, 0f, 22 * d));
            card.setPadding(Math.round(14 * d), Math.round(14 * d), Math.round(14 * d), Math.round(14 * d));

            FrameLayout icoBox = new FrameLayout(ctx);
            icoBox.setBackground(HerMaxShapes.pill(icoBg, 0, 0f));
            ImageView iv = new ImageView(ctx);
            iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, icoFg));
            icoBox.addView(iv, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(Math.round(38 * d), Math.round(38 * d));
            iLp.bottomMargin = Math.round(10 * d);
            card.addView(icoBox, iLp);

            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(featured ? theme.onPrimaryContainer : theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(t);

            TextView s = new TextView(ctx);
            s.setText(subtitle);
            s.setTextColor(featured ? theme.onPrimaryContainer : theme.textSecondary);
            if (featured) s.setAlpha(0.82f);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setPadding(0, Math.round(3 * d), 0, 0);
            card.addView(s);

            HerMotion.touch(card);
            card.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                if (onClick != null) onClick.run();
            });
            return card;
        }

        private void launchUiEditor() {
            if (activity != null) {
                HerFeedGestures.requestEditModeFromStudio(embedded ? null : activity);
                if (embedded && onExit != null) onExit.run();
                main.postDelayed(() -> {
                    Activity top = HerTokProvider.getTopActivity();
                    if (top != null) HerFeedGestures.mountEditModeOverlay(top);
                }, 350L);
            }
        }

        // =====================================================================
        // Live Material You 3 + Avatar Shape + Interactive Dock Preview Card
        // =====================================================================

        private View buildCompactLivePreviewCard(boolean clickableToTheme) {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(HerMaxShapes.herStoreHeroDrawable(
                    ctx, theme.surfaceCard, theme.primaryAccent, theme.secondaryContainer, theme.strokeSubtle, 28 * d));
            card.setPadding(Math.round(16 * d), Math.round(16 * d), Math.round(16 * d), Math.round(14 * d));
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.bottomMargin = Math.round(6 * d);
            card.setLayoutParams(cLp);

            // Top mini-profile row with expressive shaped avatar + version pill
            LinearLayout top = new LinearLayout(ctx);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            HerAvatarShapes.ShapedAvatarView av = new HerAvatarShapes.ShapedAvatarView(ctx);
            av.setShape(HerTokConfig.getAvatarShape());
            av.setFillColor(theme.primaryContainer);
            av.setLetterColor(theme.onPrimaryContainer);
            String handle = HerTokConfig.getCurHandle();
            av.setInitials(handle.isEmpty() ? "H" : handle.substring(0, 1).toUpperCase(Locale.ROOT));
            android.graphics.Bitmap cachedAv = HerNavStyler.getCachedProfileAvatar();
            if (cachedAv != null && !cachedAv.isRecycled()) {
                av.setBitmap(cachedAv);
            } else {
                HerTokStreaks.loadAvatarBitmapAsync(HerTokConfig.getCurAvatar(), av);
            }
            top.addView(av, new LinearLayout.LayoutParams(Math.round(52 * d), Math.round(52 * d)));

            LinearLayout meta = new LinearLayout(ctx);
            meta.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            mLp.leftMargin = Math.round(12 * d);
            mLp.rightMargin = Math.round(8 * d);

            TextView name = new TextView(ctx);
            name.setText(handle.isEmpty() ? "HerTok Studio" : ("@" + handle));
            name.setTextColor(theme.textPrimary);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            meta.addView(name);

            TextView detail = new TextView(ctx);
            detail.setText(theme.name + " · " + HerAvatarShapes.labelFor(HerTokConfig.getAvatarShape())
                    + " · " + polarityLabel(HerTokConfig.getThemeMode()));
            detail.setTextColor(theme.textSecondary);
            detail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            detail.setSingleLine(true);
            detail.setEllipsize(TextUtils.TruncateAt.END);
            meta.addView(detail);
            top.addView(meta, mLp);

            // Version tonal pill (5 taps unlocks interactive physics cats Easter egg!)
            TextView pill = new TextView(ctx);
            pill.setText(HerTokConfig.isCatsEnabled()
                    ? ("v" + HerTokUpdater.CURRENT_VERSION + " · Мяу")
                    : ("v" + HerTokUpdater.CURRENT_VERSION));
            pill.setTextColor(theme.onPrimaryContainer);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            pill.setBackground(HerMaxShapes.ripplePill(theme.primaryContainer, theme.ripple, 0, 0f));
            pill.setPadding(Math.round(11 * d), Math.round(5 * d), Math.round(11 * d), Math.round(5 * d));
            HerMotion.touch(pill);
            pill.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                if (HerTokConfig.isCatsUnlocked()) {
                    if (!HerTokConfig.isCatsEnabled()) {
                        HerCatPlayground.summonCats(activity, Math.max(1, HerTokConfig.getCatsCount()));
                    }
                    showCatsControlSheet();
                    return;
                }
                long now = android.os.SystemClock.uptimeMillis();
                if (now - catLastTapMs > 1800L) {
                    catTapCount = 0;
                }
                catLastTapMs = now;
                catTapCount++;
                if (catTapCount == 3) {
                    Toast.makeText(ctx, "Кто-то шуршит в коробке...", Toast.LENGTH_SHORT).show();
                } else if (catTapCount == 4) {
                    Toast.makeText(ctx, "Ещё одно нажатие...", Toast.LENGTH_SHORT).show();
                } else if (catTapCount >= 5) {
                    catTapCount = 0;
                    HerCatPlayground.summonCats(activity, 3);
                    pill.setText("v" + HerTokUpdater.CURRENT_VERSION + " · Мяу");
                    Toast.makeText(ctx, "Пасхалка открыта: котики с физикой!", Toast.LENGTH_SHORT).show();
                    showCatsControlSheet();
                }
            });
            top.addView(pill);
            card.addView(top);

            if (clickableToTheme) {
                // 3-Tile Live Status Bento Strip inside Hero Card
                LinearLayout statStrip = new LinearLayout(ctx);
                statStrip.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams ssLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ssLp.topMargin = Math.round(14 * d);

                String streakStat = HerTokConfig.isStreakSchedEnabled()
                        ? HerTokConfig.formatStreakSchedTime()
                        : (HerTokConfig.isStreakAutoExtend() ? "Авто" : "Выкл");
                String regStat = HerTokConfig.isRegionEnabled()
                        ? HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT)
                        : "Выкл";

                statStrip.addView(buildHeroStatChip(HerMaxShapes.GlyphDrawable.ICON_FIRE, "Огоньки", streakStat,
                        () -> renderPage(PAGE_STREAKS, 1f)), makeStatChipLp(0, 4));
                statStrip.addView(buildHeroStatChip(HerMaxShapes.GlyphDrawable.ICON_PALETTE, "Стиль", theme.name,
                        () -> renderPage(PAGE_THEME, 1f)), makeStatChipLp(4, 4));
                statStrip.addView(buildHeroStatChip(HerMaxShapes.GlyphDrawable.ICON_GLOBE, "Регион", regStat,
                        () -> renderPage(PAGE_SYSTEM, 1f)), makeStatChipLp(4, 0));
                card.addView(statStrip, ssLp);
            }

            // Embedded live interactive dock preview (tap or drag tabs right here!)
            View dockPreview = HerNavStyler.createInteractivePreview(ctx);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(HerTokConfig.getDockHeightDp() * d));
            dLp.topMargin = Math.round(12 * d);
            card.addView(dockPreview, dLp);

            if (clickableToTheme) {
                top.setOnClickListener(v -> {
                    HerMotion.selectBounce(av);
                    renderPage(PAGE_THEME, 1f);
                });
            }
            return card;
        }

        private LinearLayout.LayoutParams makeStatChipLp(int leftDp, int rightDp) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = Math.round(leftDp * d);
            lp.rightMargin = Math.round(rightDp * d);
            return lp;
        }

        private View buildHeroStatChip(int iconType, String label, String value, Runnable onClick) {
            LinearLayout chip = new LinearLayout(ctx);
            chip.setOrientation(LinearLayout.VERTICAL);
            chip.setBackground(HerMaxShapes.rippleRounded(theme.surfaceElevated, theme.ripple, 0, 0f, 16 * d));
            chip.setPadding(Math.round(10 * d), Math.round(9 * d), Math.round(10 * d), Math.round(9 * d));

            LinearLayout top = new LinearLayout(ctx);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            ImageView iv = new ImageView(ctx);
            iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, theme.primaryAccent));
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(Math.round(14 * d), Math.round(14 * d));
            iLp.rightMargin = Math.round(5 * d);
            top.addView(iv, iLp);

            TextView lTv = new TextView(ctx);
            lTv.setText(label);
            lTv.setTextColor(theme.textSecondary);
            lTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            lTv.setSingleLine(true);
            lTv.setEllipsize(TextUtils.TruncateAt.END);
            top.addView(lTv);
            chip.addView(top);

            TextView vTv = new TextView(ctx);
            vTv.setText(value);
            vTv.setTextColor(theme.textPrimary);
            vTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            vTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            vTv.setSingleLine(true);
            vTv.setEllipsize(TextUtils.TruncateAt.END);
            vTv.setPadding(0, Math.round(3 * d), 0, 0);
            chip.addView(vTv);

            HerMotion.touch(chip);
            chip.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                if (onClick != null) onClick.run();
            });
            return chip;
        }

        // =====================================================================
        // PAGE 1: MATERIAL YOU 3 ALL COLORS + LIVE PREVIEW + AVATAR SHAPES
        // =====================================================================

        private void buildThemeAndAvatarsPage() {
            // 1. Live Interactive Preview Card (updates instantly with smooth bounce!)
            final FrameLayout previewHolder = new FrameLayout(ctx);
            previewHolder.addView(buildCompactLivePreviewCard(false));
            body.addView(previewHolder);

            // 2. Polarity Segmented Pill: Светлая | Тёмная | AMOLED | Авто
            addSectionHeader(body, "Режим темы");
            String[] modeKeys = {"light", "dark", "amoled", "auto"};
            String[] modeLabels = {"Светлая", "Тёмная", "AMOLED", "Авто"};
            body.addView(buildSegmentedPills(modeKeys, modeLabels, HerTokConfig.getThemeMode(), key -> {
                HerTokConfig.setString(HerTokConfig.KEY_THEME_MODE, key);
                refreshThemeAndPage(true);
            }));

            // 3. Curated Material You 3 Expressive Palettes (ALL 14 presets!)
            addSectionHeader(body, "Палитры Material You");
            LinearLayout palCard = new LinearLayout(ctx);
            palCard.setOrientation(LinearLayout.VERTICAL);
            palCard.setBackground(HerMaxShapes.rounded(theme.surfaceCard, 0, 0f, 24 * d));
            palCard.setPadding(Math.round(14 * d), Math.round(14 * d), Math.round(14 * d), Math.round(14 * d));

            HorizontalScrollView hsv = new HorizontalScrollView(ctx);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout swatchRow = new LinearLayout(ctx);
            swatchRow.setOrientation(LinearLayout.HORIZONTAL);
            String curPreset = HerTokConfig.getThemePreset();
            int customRgb = HerTokConfig.getCustomAccentRgb();

            for (int i = 0; i < HerTokTheme.PRESET_IDS.length; i++) {
                final String pid = HerTokTheme.PRESET_IDS[i];
                final String pname = HerTokTheme.PRESET_NAMES[i];
                int swCol = "system".equals(pid)
                        ? HerTokTheme.getSystemAccentPreview(ctx)
                        : HerTokTheme.PRESET_SWATCHES[i];
                boolean active = pid.equals(curPreset) && customRgb == 0;

                LinearLayout item = new LinearLayout(ctx);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER_HORIZONTAL);
                item.setPadding(Math.round(7 * d), Math.round(6 * d), Math.round(7 * d), Math.round(6 * d));

                FrameLayout ring = new FrameLayout(ctx);
                int outerSz = Math.round(52 * d);
                ring.setBackground(HerMaxShapes.rounded(
                        active ? theme.primaryContainer : theme.surfaceElevated,
                        active ? theme.primaryAccent : 0, active ? 2.2f * d : 0f, outerSz * 0.5f));

                View dot = new View(ctx);
                int dotSz = Math.round(34 * d);
                dot.setBackground(HerMaxShapes.pill(swCol, 0, 0f));
                ring.addView(dot, new FrameLayout.LayoutParams(dotSz, dotSz, Gravity.CENTER));

                if (active) {
                    ImageView chk = new ImageView(ctx);
                    chk.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHECK,
                            HerTokTheme.luminance(swCol) > 0.52f ? 0xFF14161A : 0xFFFFFFFF));
                    ring.addView(chk, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
                }
                item.addView(ring, new LinearLayout.LayoutParams(outerSz, outerSz));

                TextView lbl = new TextView(ctx);
                lbl.setText(pname);
                lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                lbl.setTextColor(active ? theme.primaryAccent : theme.textSecondary);
                lbl.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
                lbl.setPadding(0, Math.round(5 * d), 0, 0);
                item.addView(lbl);

                item.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    HerMotion.selectBounce(ring);
                    HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_ACCENT_RGB, 0);
                    HerTokConfig.setString(HerTokConfig.KEY_THEME_PRESET, pid);
                    main.postDelayed(() -> refreshThemeAndPage(true), 120L);
                });
                swatchRow.addView(item);
            }
            hsv.addView(swatchRow);
            palCard.addView(hsv);

            // 4. Full-Spectrum Interactive Color Picker ("все цвета")
            TextView specTitle = new TextView(ctx);
            specTitle.setText("Любой цвет спектра");
            specTitle.setTextColor(theme.textPrimary);
            specTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            specTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            specTitle.setPadding(Math.round(4 * d), Math.round(14 * d), 0, Math.round(4 * d));
            palCard.addView(specTitle);

            TextView specSub = new TextView(ctx);
            specSub.setText("Потяни ползунок оттенка и насыщенности — вся палитра перестроится в реальном времени");
            specSub.setTextColor(theme.textSecondary);
            specSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            specSub.setPadding(Math.round(4 * d), 0, 0, Math.round(8 * d));
            palCard.addView(specSub);

            int startColor = customRgb != 0 ? (customRgb | 0xFF000000) : theme.primaryAccent;
            final HerMaxShapes.ColorSpectrumBar hueBar = new HerMaxShapes.ColorSpectrumBar(ctx, false);
            final HerMaxShapes.ColorSpectrumBar satBar = new HerMaxShapes.ColorSpectrumBar(ctx, true);
            hueBar.setColor(startColor);
            satBar.setColor(startColor);

            final LinearLayout previewRow = new LinearLayout(ctx);
            previewRow.setOrientation(LinearLayout.HORIZONTAL);
            previewRow.setGravity(Gravity.CENTER_VERTICAL);
            previewRow.setPadding(Math.round(4 * d), Math.round(6 * d), Math.round(4 * d), Math.round(2 * d));

            final View liveSwatch = new View(ctx);
            liveSwatch.setBackground(HerMaxShapes.pill(startColor, 0, 0f));
            previewRow.addView(liveSwatch, new LinearLayout.LayoutParams(Math.round(28 * d), Math.round(28 * d)));

            final TextView hexTv = new TextView(ctx);
            hexTv.setText(String.format(Locale.US, "#%06X", startColor & 0x00FFFFFF));
            hexTv.setTextColor(theme.textPrimary);
            hexTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            hexTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            hLp.leftMargin = Math.round(10 * d);
            previewRow.addView(hexTv, hLp);

            final int[] pendingColor = {startColor};
            TextView applyColorBtn = HerMaxSheet.makePillBtn(ctx, theme, "Применить цвет", 1, v -> {
                HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_ACCENT_RGB, pendingColor[0] & 0x00FFFFFF);
                HerTokConfig.setString(HerTokConfig.KEY_THEME_PRESET, "custom");
                refreshThemeAndPage(true);
            });
            applyColorBtn.setTextSize(12f);
            applyColorBtn.setPadding(Math.round(14 * d), Math.round(7 * d), Math.round(14 * d), Math.round(7 * d));
            previewRow.addView(applyColorBtn);

            hueBar.setOnColorPicked((argb, isFinal) -> {
                pendingColor[0] = argb;
                float[] hv = new float[3];
                Color.colorToHSV(argb, hv);
                satBar.setHueOnly(hv[0]);
                liveSwatch.setBackground(HerMaxShapes.pill(argb, 0, 0f));
                hexTv.setText(String.format(Locale.US, "#%06X", argb & 0x00FFFFFF));
                if (isFinal) {
                    HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_ACCENT_RGB, argb & 0x00FFFFFF);
                    HerTokConfig.setString(HerTokConfig.KEY_THEME_PRESET, "custom");
                    refreshThemeAndPage(true);
                }
            });
            satBar.setOnColorPicked((argb, isFinal) -> {
                pendingColor[0] = argb;
                liveSwatch.setBackground(HerMaxShapes.pill(argb, 0, 0f));
                hexTv.setText(String.format(Locale.US, "#%06X", argb & 0x00FFFFFF));
                if (isFinal) {
                    HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_ACCENT_RGB, argb & 0x00FFFFFF);
                    HerTokConfig.setString(HerTokConfig.KEY_THEME_PRESET, "custom");
                    refreshThemeAndPage(true);
                }
            });

            palCard.addView(hueBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(38 * d)));
            palCard.addView(satBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(38 * d)));
            palCard.addView(previewRow);
            body.addView(palCard);

            // 5. Material You Expressive Avatar Shapes Picker (with smooth bounce & live preview!)
            addSectionHeader(body, "Форма аватарок (Material You)");
            body.addView(buildAvatarShapePickerCard(() -> {
                previewHolder.removeAllViews();
                previewHolder.addView(buildCompactLivePreviewCard(false));
                HerMotion.selectBounce(previewHolder);
            }));

            // 6. Additional Theme Tweaks
            addSectionHeader(body, "Детали оформления");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Акцентный цвет в TikTok",
                    "Перекрашивать системные иконки и кнопки TikTok в твой цвет",
                    HerTokConfig.isAccentEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_ACCENT_ENABLED, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Скруглённые карточки роликов",
                    "Мягкие углы у видео-плиток в профиле и поиске",
                    HerTokConfig.isCardCorners(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_CARD_CORNERS, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Тонировать системные бары",
                    "Адаптивные статус-бар и навигация под твою палитру",
                    HerTokConfig.isSysBars(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SYS_BARS, v));
            addActionRow(body, HerMaxShapes.POS_BOT, "Сбросить свой цвет",
                    "Вернуться к системной палитре обоев Android",
                    () -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_ACCENT_RGB, 0);
                        HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_SURFACE_RGB, 0);
                        HerTokConfig.setString(HerTokConfig.KEY_THEME_PRESET, "system");
                        refreshThemeAndPage(true);
                    });
        }

        private View buildAvatarShapePickerCard(Runnable onShapeChanged) {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(HerMaxShapes.rounded(theme.surfaceCard, 0, 0f, 24 * d));
            card.setPadding(Math.round(12 * d), Math.round(14 * d), Math.round(12 * d), Math.round(14 * d));

            TextView hint = new TextView(ctx);
            hint.setText("Меняет форму всех аватарок в ленте, комментариях, ЛС, профиле и доке");
            hint.setTextColor(theme.textSecondary);
            hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            hint.setPadding(Math.round(6 * d), 0, Math.round(6 * d), Math.round(10 * d));
            card.addView(hint);

            HorizontalScrollView hsv = new HorizontalScrollView(ctx);
            hsv.setHorizontalScrollBarEnabled(false);
            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            String curShape = HerTokConfig.getAvatarShape();
            String initLetter = HerTokConfig.getCurHandle().isEmpty()
                    ? "H" : HerTokConfig.getCurHandle().substring(0, 1).toUpperCase(Locale.ROOT);

            final List<LinearLayout> tiles = new ArrayList<>();
            for (int i = 0; i < HerAvatarShapes.ALL_KEYS.length; i++) {
                final String sk = HerAvatarShapes.ALL_KEYS[i];
                final String sl = HerAvatarShapes.ALL_LABELS[i];
                boolean active = sk.equals(curShape);

                LinearLayout tile = new LinearLayout(ctx);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER_HORIZONTAL);
                tile.setPadding(Math.round(10 * d), Math.round(10 * d), Math.round(10 * d), Math.round(10 * d));
                tile.setBackground(HerMaxShapes.rippleRounded(
                        active ? theme.primaryContainer : theme.surfaceElevated,
                        theme.ripple, 0, 0f, 20 * d));

                HerAvatarShapes.ShapedAvatarView av = new HerAvatarShapes.ShapedAvatarView(ctx);
                av.setShape(sk);
                av.setFillColor(active ? theme.primaryAccent : theme.secondaryContainer);
                av.setLetterColor(active ? theme.onPrimaryAccent : theme.onSecondaryContainer);
                av.setInitials(initLetter);
                android.graphics.Bitmap shapeAv = HerNavStyler.getCachedProfileAvatar();
                if (shapeAv != null && !shapeAv.isRecycled()) {
                    av.setBitmap(shapeAv);
                } else {
                    HerTokStreaks.loadAvatarBitmapAsync(HerTokConfig.getCurAvatar(), av);
                }
                tile.addView(av, new LinearLayout.LayoutParams(Math.round(48 * d), Math.round(48 * d)));

                TextView tv = new TextView(ctx);
                tv.setText(sl);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                tv.setTextColor(active ? theme.onPrimaryContainer : theme.textSecondary);
                tv.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
                tv.setPadding(0, Math.round(6 * d), 0, 0);
                tile.addView(tv);

                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                        Math.round(80 * d), ViewGroup.LayoutParams.WRAP_CONTENT);
                tlp.rightMargin = Math.round(8 * d);
                tiles.add(tile);

                final int idx = i;
                tile.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    HerMotion.selectBounce(tile);
                    HerTokConfig.setString(HerTokConfig.KEY_AVATAR_SHAPE, sk);
                    // Update tile styles smoothly in-place
                    for (int j = 0; j < tiles.size(); j++) {
                        LinearLayout t = tiles.get(j);
                        boolean sel = (j == idx);
                        t.setBackground(HerMaxShapes.rippleRounded(
                                sel ? theme.primaryContainer : theme.surfaceElevated,
                                theme.ripple, 0, 0f, 20 * d));
                        HerAvatarShapes.ShapedAvatarView sav = (HerAvatarShapes.ShapedAvatarView) t.getChildAt(0);
                        sav.setFillColor(sel ? theme.primaryAccent : theme.secondaryContainer);
                        sav.setLetterColor(sel ? theme.onPrimaryAccent : theme.onSecondaryContainer);
                        TextView l = (TextView) t.getChildAt(1);
                        l.setTextColor(sel ? theme.onPrimaryContainer : theme.textSecondary);
                        l.setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
                    }
                    if (onShapeChanged != null) onShapeChanged.run();
                });
                row.addView(tile, tlp);
            }
            hsv.addView(row);
            card.addView(hsv);
            return card;
        }

        // =====================================================================
        // PAGE 2: AUTHENTIC IPHONE LIQUID GLASS DOCK CUSTOMIZER
        // =====================================================================

        private void buildDockPage() {
            // Interactive live preview card (you can tap & drag across tabs right inside Settings!)
            LinearLayout prevCard = new LinearLayout(ctx);
            prevCard.setOrientation(LinearLayout.VERTICAL);
            prevCard.setBackground(HerMaxShapes.rounded(theme.surfaceCard, 0, 0f, 26 * d));
            prevCard.setPadding(Math.round(14 * d), Math.round(14 * d), Math.round(14 * d), Math.round(16 * d));

            TextView prevLbl = new TextView(ctx);
            prevLbl.setText("Живое превью · нажми или проведи пальцем по вкладкам");
            prevLbl.setTextColor(theme.textSecondary);
            prevLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            prevLbl.setPadding(Math.round(4 * d), 0, 0, Math.round(12 * d));
            prevCard.addView(prevLbl);

            final View liveDock = HerNavStyler.createInteractivePreview(ctx);
            final LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(HerTokConfig.getDockHeightDp() * d));
            prevCard.addView(liveDock, dlp);

            LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pcLp.bottomMargin = Math.round(10 * d);
            body.addView(prevCard, pcLp);

            Runnable refreshDockPreview = () -> {
                dlp.height = Math.round(HerTokConfig.getDockHeightDp() * d);
                liveDock.setLayoutParams(dlp);
                liveDock.invalidate();
                HerNavStyler.refreshActive();
            };

            // Style selector
            addSectionHeader(body, "Стиль нижней панели");
            String[] dKeys = {"ios_glass", "ios_split", "md3", "compact"};
            String[] dLabels = {"iPhone Glass", "iPhone Split", "Material 3", "Компакт"};
            body.addView(buildSegmentedPills(dKeys, dLabels, HerNavStyler.normalizeMode(HerTokConfig.getDesignMode()), key -> {
                HerTokConfig.setString(HerTokConfig.KEY_DESIGN_MODE, key);
                refreshDockPreview.run();
                HerMotion.selectBounce(liveDock);
            }));

            addSectionHeader(body, "Параметры панели");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Включить кастомную панель",
                    "Плавающая капсула iPhone Liquid Glass вместо стандартной полосы TikTok",
                    HerTokConfig.isNavCapsule(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_NAV_CAPSULE, v);
                        HerNavStyler.refreshActive();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Живое преломление видео",
                    "Отражает цвета текущего ролика сквозь матовое стекло",
                    HerTokConfig.isLiveGlass(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_LIVE_GLASS, v);
                        refreshDockPreview.run();
                    });
            addToggleRow(body, HerMaxShapes.POS_BOT, "Подписи под иконками",
                    "Показывать названия вкладок («Главная», «Друзья», «Входящие», «Профиль»)",
                    HerTokConfig.isDockLabels(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_LABELS, v);
                        refreshDockPreview.run();
                    });

            addSectionHeader(body, "Геометрия и прозрачность");
            addSliderRow(body, HerMaxShapes.POS_TOP, "Высота панели", HerTokConfig.getDockHeightDp() + " dp",
                    46, 68, HerTokConfig.getDockHeightDp(), val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_DOCK_HEIGHT, val);
                        refreshDockPreview.run();
                        return val + " dp";
                    });
            addSliderRow(body, HerMaxShapes.POS_MID, "Прозрачность стекла", HerTokConfig.getGlassAlpha() + "%",
                    25, 92, HerTokConfig.getGlassAlpha(), val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_GLASS_ALPHA, val);
                        refreshDockPreview.run();
                        return val + "%";
                    });
            addSliderRow(body, HerMaxShapes.POS_MID, "Скругление углов", HerTokConfig.getGlassRadiusDp() + " dp",
                    12, 34, HerTokConfig.getGlassRadiusDp(), val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_GLASS_RADIUS, val);
                        refreshDockPreview.run();
                        return val + " dp";
                    });
            addSliderRow(body, HerMaxShapes.POS_BOT, "Размер иконок", HerTokConfig.getDockIconSizeDp() + " dp",
                    18, 28, HerTokConfig.getDockIconSizeDp(), val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_DOCK_ICON_SIZE, val);
                        refreshDockPreview.run();
                        return val + " dp";
                    });

            addSectionHeader(body, "Скрытие вкладок");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Скрыть «Друзья»", "Убрать вкладку друзей с панели",
                    HerTokConfig.isDockTabHidden(HerNavStyler.TAB_FRIENDS),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_HIDE_FRIENDS, v); HerNavStyler.refreshActive(); });
            addToggleRow(body, HerMaxShapes.POS_MID, "Скрыть «+» (создать)", "Убрать кнопку публикации видео",
                    HerTokConfig.isDockTabHidden(HerNavStyler.TAB_CREATE),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_HIDE_CREATE, v); HerNavStyler.refreshActive(); });
            addToggleRow(body, HerMaxShapes.POS_MID, "Скрыть «Входящие»", "Убрать кнопку личных сообщений",
                    HerTokConfig.isDockTabHidden(HerNavStyler.TAB_INBOX),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_HIDE_INBOX, v); HerNavStyler.refreshActive(); });
            addToggleRow(body, HerMaxShapes.POS_BOT, "Скрыть «Магазин / Прочее»", "Убрать лишние вкладки",
                    HerTokConfig.isDockTabHidden(HerNavStyler.TAB_OTHER),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_HIDE_OTHER, v); HerNavStyler.refreshActive(); });
        }

        // =====================================================================
        // PAGE 3: AUTO-STREAK SCHEDULER + USER'S STICKERS + `dlz10.xyz` PREVIEW
        // =====================================================================

        private void buildStreaksPage() {
            // 1. Live Interactive Chat Preview (`dlz10.xyz`: "АГАНЕК!!" -> user's selected sticker + time!)
            final HerTokStreaks.StreakChatPreview chatPreview = HerTokStreaks.createChatPreview(ctx, theme);
            LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cpLp.bottomMargin = Math.round(12 * d);
            body.addView(chatPreview.root, cpLp);

            // 2. Expressive Time & Schedule Hero Card
            body.addView(buildStreakScheduleCard(chatPreview));

            // 3. Schedule Fine-Tuning Parameters
            addSectionHeader(body, "Параметры расписания");
            String schedMode = HerTokConfig.getStreakSchedMode();
            boolean showExpiry = !"daily".equals(schedMode);
            if (showExpiry) {
                addSliderRow(body, HerMaxShapes.POS_TOP, "Порог до сгорания",
                        HerTokConfig.getStreakExpiryHours() + " ч.",
                        2, 12, HerTokConfig.getStreakExpiryHours(), val -> {
                            HerTokConfig.setInt(HerTokConfig.KEY_STREAK_EXPIRY_HOURS, val);
                            return val + " ч.";
                        });
            }
            addToggleRow(body, showExpiry ? HerMaxShapes.POS_MID : HerMaxShapes.POS_TOP,
                    "Естественная задержка (+1–3 мин)",
                    "Случайный сдвиг времени запуска, чтобы отправка выглядела естественно",
                    HerTokConfig.isStreakSchedJitter(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_SCHED_JITTER, v);
                        HerTokStreaks.syncScheduleAlarm(ctx);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Уведомление после отправки",
                    "Тихий отчёт в шторке о том, скольким друзьям отправлен огонёк",
                    HerTokConfig.isStreakSchedNotify(),
                    v -> HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_SCHED_NOTIFY, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, "Напоминать об истекающих огоньках",
                    "Предупреждает при входе в TikTok, если огонёк скоро погаснет",
                    HerTokConfig.isStreakRemind(),
                    v -> HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_REMIND, v));

            // 4. User's Own TikTok Stickers Showcase (with source filter chips + check badge!)
            addSectionHeader(body, "Твои стикеры для авто-огонька");
            final LinearLayout stickerCard = new LinearLayout(ctx);
            stickerCard.setOrientation(LinearLayout.VERTICAL);
            stickerCard.setBackground(HerMaxShapes.rounded(theme.surfaceCard, 0, 0f, 24 * d));
            stickerCard.setPadding(Math.round(14 * d), Math.round(14 * d), Math.round(14 * d), Math.round(14 * d));
            body.addView(stickerCard);

            final boolean[] autoSynced = {false};
            final Runnable[] populateRef = new Runnable[1];
            populateRef[0] = () -> {
                stickerCard.removeAllViews();
                List<HerTokStreaks.UserSticker> allStickers = HerTokStreaks.loadUserStickers();
                HerTokStreaks.UserSticker selected = HerTokStreaks.getSelectedSticker();

                LinearLayout topRow = new LinearLayout(ctx);
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView stTitle = new TextView(ctx);
                stTitle.setText(allStickers.isEmpty()
                        ? (autoSynced[0] ? "Стикеры не найдены в аккаунте" : "Загружаем твои стикеры из TikTok...")
                        : ("Найдено твоих стикеров: " + allStickers.size()));
                stTitle.setTextColor(theme.textPrimary);
                stTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                stTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                topRow.addView(stTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView refBtn = HerMaxSheet.makePillBtn(ctx, theme, "Обновить", 0, v -> {
                    stTitle.setText("Обновляем стикеры...");
                    HerTokStreaks.refreshStickersAsync(true, refreshed -> {
                        autoSynced[0] = true;
                        populateRef[0].run();
                        chatPreview.update(HerTokStreaks.getSelectedSticker(), true);
                    });
                });
                refBtn.setTextSize(11.5f);
                refBtn.setPadding(Math.round(12 * d), Math.round(6 * d), Math.round(12 * d), Math.round(6 * d));
                topRow.addView(refBtn);
                stickerCard.addView(topRow);

                if (allStickers.isEmpty()) {
                    TextView empty = new TextView(ctx);
                    String diag = HerTokStreaks.getLastStickerDiag();
                    empty.setText(autoSynced[0]
                            ? ("Избранные стикеры и наборы не найдены. Добавь любой стикер в избранное в чате TikTok и нажми «Обновить»."
                                    + (diag.isEmpty() ? "" : ("\n" + diag)))
                            : "Загружаем твои избранные стикеры и наборы из TikTok...");
                    empty.setTextColor(theme.textSecondary);
                    empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
                    empty.setPadding(0, Math.round(8 * d), 0, Math.round(4 * d));
                    stickerCard.addView(empty);
                    if (!autoSynced[0]) {
                        autoSynced[0] = true;
                        HerTokStreaks.refreshStickersAsync(true, refreshed -> {
                            populateRef[0].run();
                            chatPreview.update(HerTokStreaks.getSelectedSticker(), true);
                        });
                    }
                    return;
                }

                // Collect distinct source tags for filter chips
                Set<String> tags = new LinkedHashSet<>();
                tags.add("Все");
                for (HerTokStreaks.UserSticker s : allStickers) {
                    if (s.sourceTag != null && !s.sourceTag.trim().isEmpty()) {
                        tags.add(s.sourceTag.trim());
                    }
                }
                if (!tags.contains(activeStickerFilter)) {
                    activeStickerFilter = "Все";
                }
                if (tags.size() > 2) {
                    HorizontalScrollView fHsv = new HorizontalScrollView(ctx);
                    fHsv.setHorizontalScrollBarEnabled(false);
                    LinearLayout fRow = new LinearLayout(ctx);
                    fRow.setOrientation(LinearLayout.HORIZONTAL);
                    fRow.setPadding(0, Math.round(10 * d), 0, Math.round(2 * d));
                    for (final String tagName : tags) {
                        boolean sel = tagName.equals(activeStickerFilter);
                        TextView chip = new TextView(ctx);
                        chip.setText(tagName);
                        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                        chip.setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
                        chip.setTextColor(sel ? theme.onPrimaryAccent : theme.textSecondary);
                        chip.setBackground(HerMaxShapes.ripplePill(
                                sel ? theme.primaryAccent : theme.surfaceElevated, theme.ripple, 0, 0f));
                        chip.setPadding(Math.round(12 * d), Math.round(6 * d), Math.round(12 * d), Math.round(6 * d));
                        HerMotion.touch(chip);
                        chip.setOnClickListener(v -> {
                            HerMotion.hapticTick(v);
                            activeStickerFilter = tagName;
                            populateRef[0].run();
                        });
                        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        fLp.rightMargin = Math.round(6 * d);
                        fRow.addView(chip, fLp);
                    }
                    fHsv.addView(fRow);
                    stickerCard.addView(fHsv);
                }

                List<HerTokStreaks.UserSticker> visibleStickers = new ArrayList<>();
                for (HerTokStreaks.UserSticker s : allStickers) {
                    if ("Все".equals(activeStickerFilter) || activeStickerFilter.equals(s.sourceTag)) {
                        visibleStickers.add(s);
                    }
                }

                HorizontalScrollView hsv = new HorizontalScrollView(ctx);
                hsv.setHorizontalScrollBarEnabled(false);
                LinearLayout grid = new LinearLayout(ctx);
                grid.setOrientation(LinearLayout.HORIZONTAL);
                grid.setPadding(0, Math.round(10 * d), 0, Math.round(2 * d));

                final List<LinearLayout> cells = new ArrayList<>();
                final List<TextView> cellTags = new ArrayList<>();
                final List<FrameLayout> cellChecks = new ArrayList<>();
                for (int i = 0; i < visibleStickers.size(); i++) {
                    final HerTokStreaks.UserSticker st = visibleStickers.get(i);
                    boolean active = selected != null && st.key.equals(selected.key);

                    LinearLayout cell = new LinearLayout(ctx);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setGravity(Gravity.CENTER_HORIZONTAL);
                    cell.setPadding(Math.round(8 * d), Math.round(8 * d), Math.round(8 * d), Math.round(8 * d));
                    cell.setBackground(HerMaxShapes.rippleRounded(
                            active ? theme.primaryContainer : theme.surfaceElevated,
                            theme.ripple, active ? theme.primaryAccent : 0, active ? 1.5f * d : 0f, 18 * d));

                    FrameLayout imgBox = new FrameLayout(ctx);
                    ImageView iv = new ImageView(ctx);
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    TextView fb = new TextView(ctx);
                    fb.setGravity(Gravity.CENTER);
                    fb.setTextSize(11f);
                    fb.setTextColor(theme.textSecondary);
                    fb.setText(st.title.isEmpty() ? "Стикер" : st.title);
                    imgBox.addView(iv, new FrameLayout.LayoutParams(Math.round(66 * d), Math.round(66 * d), Gravity.CENTER));
                    imgBox.addView(fb, new FrameLayout.LayoutParams(Math.round(66 * d), Math.round(66 * d), Gravity.CENTER));
                    if (!st.thumbUrls.isEmpty()) {
                        HerTokStreaks.loadBitmapInto(st.thumbUrls, iv, fb, st.title);
                    } else {
                        iv.setVisibility(View.GONE);
                    }

                    // Crisp corner check badge on selected sticker
                    FrameLayout chkBadge = new FrameLayout(ctx);
                    chkBadge.setBackground(HerMaxShapes.pill(theme.primaryAccent, 0, 0f));
                    ImageView chkIv = new ImageView(ctx);
                    chkIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                            HerMaxShapes.GlyphDrawable.ICON_CHECK, theme.onPrimaryAccent));
                    chkBadge.addView(chkIv, new FrameLayout.LayoutParams(Math.round(11 * d), Math.round(11 * d), Gravity.CENTER));
                    chkBadge.setVisibility(active ? View.VISIBLE : View.GONE);
                    imgBox.addView(chkBadge, new FrameLayout.LayoutParams(
                            Math.round(18 * d), Math.round(18 * d), Gravity.TOP | Gravity.END));

                    cell.addView(imgBox, new LinearLayout.LayoutParams(Math.round(70 * d), Math.round(70 * d)));

                    TextView tag = new TextView(ctx);
                    tag.setText(st.sourceTag);
                    tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                    tag.setTextColor(active ? theme.onPrimaryContainer : theme.textSecondary);
                    tag.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
                    tag.setPadding(0, Math.round(5 * d), 0, 0);
                    cell.addView(tag);

                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                            Math.round(88 * d), ViewGroup.LayoutParams.WRAP_CONTENT);
                    clp.rightMargin = Math.round(8 * d);
                    cells.add(cell);
                    cellTags.add(tag);
                    cellChecks.add(chkBadge);
                    final int idx = i;
                    cell.setOnClickListener(v -> {
                        HerMotion.hapticTick(v);
                        HerMotion.selectBounce(cell);
                        HerTokStreaks.selectSticker(st);
                        chatPreview.update(st, true);
                        for (int j = 0; j < cells.size(); j++) {
                            boolean sel = (j == idx);
                            cells.get(j).setBackground(HerMaxShapes.rippleRounded(
                                    sel ? theme.primaryContainer : theme.surfaceElevated,
                                    theme.ripple, sel ? theme.primaryAccent : 0, sel ? 1.5f * d : 0f, 18 * d));
                            cellTags.get(j).setTextColor(sel ? theme.onPrimaryContainer : theme.textSecondary);
                            cellTags.get(j).setTypeface(Typeface.create("sans-serif-medium",
                                    sel ? Typeface.BOLD : Typeface.NORMAL));
                            cellChecks.get(j).setVisibility(sel ? View.VISIBLE : View.GONE);
                        }
                        Toast.makeText(ctx, "Выбран стикер: " + st.title, Toast.LENGTH_SHORT).show();
                    });
                    grid.addView(cell, clp);
                }
                hsv.addView(grid);
                stickerCard.addView(hsv);
                if (!autoSynced[0]) {
                    autoSynced[0] = true;
                    final int prevCount = allStickers.size();
                    HerTokStreaks.refreshStickersAsync(false, refreshed -> {
                        if (refreshed != null && refreshed.size() > prevCount) {
                            populateRef[0].run();
                            chatPreview.update(HerTokStreaks.getSelectedSticker(), false);
                        }
                    });
                }
            };
            populateRef[0].run();

            // 5. Delivery Mode & Quick Send CTA
            addSectionHeader(body, "Способ доставки");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Отправлять стикер (а не текст)",
                    "Использует официальный IMStickerApi TikTok 48.0.3 с проверкой доставки",
                    HerTokConfig.isStreakUseSticker(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_USE_STICKER, v);
                        chatPreview.update(HerTokStreaks.getSelectedSticker(), true);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Автопродление при входе в TikTok",
                    "Проверяет истекающие огоньки каждый раз при открытии приложения",
                    HerTokConfig.isStreakAutoExtend(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_AUTO_EXTEND, v));
            addActionRow(body, HerMaxShapes.POS_BOT, "Резервный текст (если нет стикера)",
                    "Текущий текст: «" + HerTokConfig.getStreakMsg() + "»", () -> promptTextInput(
                            "Резервный текст", "Используется, если режим стикера выключен", HerTokConfig.getStreakMsg(),
                            val -> {
                                HerTokConfig.setString(HerTokConfig.KEY_STREAK_MSG, val);
                                chatPreview.update(HerTokStreaks.getSelectedSticker(), true);
                                renderPage(PAGE_STREAKS, 0f);
                            }));

            addSpacer(body, 10);
            addActionButton(body, "Отправить сейчас всем due-огонькам", true, () -> {
                Toast.makeText(ctx, "Отправляем огоньки через IM SDK…", Toast.LENGTH_SHORT).show();
                HerTokStreaks.extendAllDueAsync((sent, skipped, summary) -> {
                    Toast.makeText(ctx, summary, Toast.LENGTH_LONG).show();
                    renderPage(PAGE_STREAKS, 0f);
                });
            });

            // 6. Friends Auto-Send Targets (Daily Forever / 3-Day Starter) & Quick 1-Tap Send
            addSectionHeader(body, "Друзья для авто-отправки и тест");
            List<HerTokStreaks.ThreeDayPlan> plans = HerTokStreaks.getThreeDayPlans();
            addActionRow(body, plans.isEmpty() ? HerMaxShapes.POS_SINGLE : HerMaxShapes.POS_TOP,
                    "Выбрать друга из чатов ЛС",
                    "Добавить в автоотправку по расписанию или отправить стикер сейчас",
                    () -> showFriendPickerSheet());

            for (int i = 0; i < plans.size(); i++) {
                final HerTokStreaks.ThreeDayPlan p = plans.get(i);
                int pos = (i == plans.size() - 1) ? HerMaxShapes.POS_BOT : HerMaxShapes.POS_MID;
                addFriendPlanRow(body, pos, p);
            }

            // 7. Tracked active streaks
            List<HerTokStreaks.StreakSnapshot> tracked = HerTokStreaks.getTrackedStreaks();
            if (!tracked.isEmpty()) {
                addSectionHeader(body, "Отслеженные огоньки (" + tracked.size() + ")");
                for (int i = 0; i < tracked.size(); i++) {
                    final HerTokStreaks.StreakSnapshot s = tracked.get(i);
                    long left = s.hoursLeft();
                    String sub = "Огонёк: " + s.count + " дн." + (left >= 0 ? (" · осталось ~" + left + " ч.") : "");
                    addActionRow(body, groupPos(i, tracked.size()),
                            HerTokStreaks.formatConvDisplay(s.convId), sub,
                            () -> {
                                Toast.makeText(ctx, "Отправка стикера…", Toast.LENGTH_SHORT).show();
                                HerTokStreaks.sendDmNowAsync(s.convId, "", "", HerTokConfig.getStreakMsg(),
                                        (ok, msg) -> Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show());
                            });
                }
            }
        }

        private View buildStreakScheduleCard(HerTokStreaks.StreakChatPreview chatPreview) {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(HerMaxShapes.herStoreHeroDrawable(
                    ctx, theme.surfaceCard, theme.primaryAccent, theme.secondaryContainer, theme.strokeSubtle, 26 * d));
            card.setPadding(Math.round(16 * d), Math.round(16 * d), Math.round(16 * d), Math.round(16 * d));
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.bottomMargin = Math.round(6 * d);
            card.setLayoutParams(cLp);

            boolean schedEnabled = HerTokConfig.isStreakSchedEnabled();

            // Header row: Clock emblem + title + master toggle
            LinearLayout hdr = new LinearLayout(ctx);
            hdr.setOrientation(LinearLayout.HORIZONTAL);
            hdr.setGravity(Gravity.CENTER_VERTICAL);

            FrameLayout clockCircle = new FrameLayout(ctx);
            clockCircle.setBackground(HerMaxShapes.pill(theme.primaryContainer, 0, 0f));
            ImageView clockIv = new ImageView(ctx);
            clockIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_CLOCK, theme.onPrimaryContainer));
            clockCircle.addView(clockIv, new FrameLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d), Gravity.CENTER));
            hdr.addView(clockCircle, new LinearLayout.LayoutParams(Math.round(40 * d), Math.round(40 * d)));

            LinearLayout hMeta = new LinearLayout(ctx);
            hMeta.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams hmLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            hmLp.leftMargin = Math.round(12 * d);
            hmLp.rightMargin = Math.round(10 * d);

            TextView hTitle = new TextView(ctx);
            hTitle.setText("Отправка по расписанию");
            hTitle.setTextColor(theme.textPrimary);
            hTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            hTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            hMeta.addView(hTitle);

            TextView hSub = new TextView(ctx);
            hSub.setText("Точное время запуска каждый день в фоне");
            hSub.setTextColor(theme.textSecondary);
            hSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.8f);
            hMeta.addView(hSub);
            hdr.addView(hMeta, hmLp);

            final HerMaxSwitch masterSw = new HerMaxSwitch(ctx, theme, schedEnabled);
            masterSw.setOnToggleListener(checked -> {
                HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_SCHED_ENABLED, checked);
                HerTokStreaks.syncScheduleAlarm(ctx);
                chatPreview.update(HerTokStreaks.getSelectedSticker(), false);
                renderPage(PAGE_STREAKS, 0f);
            });
            hdr.addView(masterSw, new LinearLayout.LayoutParams(Math.round(52 * d), Math.round(32 * d)));
            card.addView(hdr);

            // Big Interactive Time Pill + Live Next-Run Countdown
            LinearLayout timeRow = new LinearLayout(ctx);
            timeRow.setOrientation(LinearLayout.HORIZONTAL);
            timeRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            trLp.topMargin = Math.round(14 * d);

            LinearLayout timeBtn = new LinearLayout(ctx);
            timeBtn.setOrientation(LinearLayout.VERTICAL);
            timeBtn.setGravity(Gravity.CENTER);
            timeBtn.setBackground(HerMaxShapes.rippleRounded(
                    schedEnabled ? theme.primaryContainer : theme.surfaceElevated,
                    theme.ripple, schedEnabled ? theme.primaryAccent : 0, schedEnabled ? 1.2f * d : 0f, 20 * d));
            timeBtn.setPadding(Math.round(18 * d), Math.round(10 * d), Math.round(18 * d), Math.round(10 * d));

            TextView timeBig = new TextView(ctx);
            timeBig.setText(HerTokConfig.formatStreakSchedTime());
            timeBig.setTextColor(schedEnabled ? theme.onPrimaryContainer : theme.textSecondary);
            timeBig.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f);
            timeBig.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            timeBtn.addView(timeBig);

            TextView timeHint = new TextView(ctx);
            timeHint.setText("Изменить время");
            timeHint.setTextColor(schedEnabled ? theme.onPrimaryContainer : theme.textSecondary);
            timeHint.setAlpha(0.8f);
            timeHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
            timeBtn.addView(timeHint);

            HerMotion.touch(timeBtn);
            timeBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                if (activity == null) return;
                HerMaxSheet.showTimePickerSheet(
                        activity, theme,
                        HerTokConfig.getStreakSchedHour(),
                        HerTokConfig.getStreakSchedMinute(),
                        (h, m) -> {
                            HerTokConfig.setInt(HerTokConfig.KEY_STREAK_SCHED_HOUR, h);
                            HerTokConfig.setInt(HerTokConfig.KEY_STREAK_SCHED_MINUTE, m);
                            HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_SCHED_ENABLED, true);
                            HerTokConfig.setString(HerTokConfig.KEY_STREAK_LAST_RUN_YMD, "");
                            HerTokStreaks.syncScheduleAlarm(ctx);
                            Toast.makeText(ctx,
                                    "Время отправки: " + HerTokConfig.formatStreakSchedTime(),
                                    Toast.LENGTH_SHORT).show();
                            renderPage(PAGE_STREAKS, 0f);
                        });
            });
            timeRow.addView(timeBtn, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout nextCol = new LinearLayout(ctx);
            nextCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams ncLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ncLp.leftMargin = Math.round(14 * d);

            TextView nextLbl = new TextView(ctx);
            nextLbl.setText("Ближайший запуск");
            nextLbl.setTextColor(theme.textSecondary);
            nextLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            nextCol.addView(nextLbl);

            final TextView nextVal = new TextView(ctx);
            nextVal.setText(HerTokStreaks.formatNextScheduledRun());
            nextVal.setTextColor(schedEnabled ? theme.textPrimary : theme.textSecondary);
            nextVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            nextVal.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            nextVal.setPadding(0, Math.round(2 * d), 0, Math.round(4 * d));
            nextCol.addView(nextVal);

            final TextView daysVal = new TextView(ctx);
            daysVal.setText(HerTokStreaks.formatSelectedDaysShort());
            daysVal.setTextColor(theme.primaryAccent);
            daysVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            daysVal.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            nextCol.addView(daysVal);

            timeRow.addView(nextCol, ncLp);
            card.addView(timeRow, trLp);

            // 7-Day Interactive Weekday Chips (Пн - Вс)
            final String[] dayNames = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
            LinearLayout daysRow = new LinearLayout(ctx);
            daysRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams drLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            drLp.topMargin = Math.round(14 * d);

            final TextView[] dayBtns = new TextView[7];
            for (int i = 0; i < 7; i++) {
                final int dayIdx = i;
                boolean on = HerTokConfig.isStreakSchedDayEnabled(dayIdx);
                TextView db = new TextView(ctx);
                db.setText(dayNames[dayIdx]);
                db.setGravity(Gravity.CENTER);
                db.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                db.setTypeface(Typeface.create("sans-serif-medium", on ? Typeface.BOLD : Typeface.NORMAL));
                db.setTextColor(on ? theme.onPrimaryAccent : theme.textSecondary);
                db.setBackground(HerMaxShapes.rippleRounded(
                        on ? theme.primaryAccent : theme.surfaceElevated, theme.ripple, 0, 0f, 12 * d));
                dayBtns[i] = db;
                db.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    HerMotion.selectBounce(db);
                    int mask = HerTokConfig.getStreakSchedDays() & 127;
                    if (mask == 0) mask = 127;
                    int toggled = mask ^ (1 << dayIdx);
                    if (toggled == 0) {
                        Toast.makeText(ctx, "Должен быть выбран хотя бы 1 день", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    HerTokConfig.setInt(HerTokConfig.KEY_STREAK_SCHED_DAYS, toggled);
                    HerTokStreaks.syncScheduleAlarm(ctx);
                    for (int j = 0; j < 7; j++) {
                        boolean isOn = (toggled & (1 << j)) != 0;
                        dayBtns[j].setTextColor(isOn ? theme.onPrimaryAccent : theme.textSecondary);
                        dayBtns[j].setTypeface(Typeface.create("sans-serif-medium", isOn ? Typeface.BOLD : Typeface.NORMAL));
                        dayBtns[j].setBackground(HerMaxShapes.rippleRounded(
                                isOn ? theme.primaryAccent : theme.surfaceElevated, theme.ripple, 0, 0f, 12 * d));
                    }
                    nextVal.setText(HerTokStreaks.formatNextScheduledRun());
                    daysVal.setText(HerTokStreaks.formatSelectedDaysShort());
                });
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, Math.round(36 * d), 1f);
                if (i > 0) dlp.leftMargin = Math.round(4 * d);
                daysRow.addView(db, dlp);
            }
            card.addView(daysRow, drLp);

            // 3-Mode Segmented Switcher: По времени | До сгорания | Оба
            String[] mKeys = {"daily", "expiring", "both"};
            String[] mLabels = {"По времени", "До сгорания", "Оба"};
            View modeBar = buildSegmentedPills(mKeys, mLabels, HerTokConfig.getStreakSchedMode(), key -> {
                HerTokConfig.setString(HerTokConfig.KEY_STREAK_SCHED_MODE, key);
                HerTokStreaks.syncScheduleAlarm(ctx);
                renderPage(PAGE_STREAKS, 0f);
            });
            modeBar.setBackground(HerMaxShapes.pill(theme.surfaceElevated, 0, 0f));
            LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mbLp.topMargin = Math.round(12 * d);
            card.addView(modeBar, mbLp);

            // Last Run Status Strip (if any)
            String lastRun = HerTokConfig.getStreakLastRunSummary();
            if (!lastRun.isEmpty()) {
                LinearLayout lrRow = new LinearLayout(ctx);
                lrRow.setOrientation(LinearLayout.HORIZONTAL);
                lrRow.setGravity(Gravity.CENTER_VERTICAL);
                lrRow.setBackground(HerMaxShapes.rounded(theme.surfaceElevated, 0, 0f, 14 * d));
                lrRow.setPadding(Math.round(10 * d), Math.round(7 * d), Math.round(12 * d), Math.round(7 * d));
                ImageView lrIco = new ImageView(ctx);
                lrIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_CHECK, theme.success));
                LinearLayout.LayoutParams liLp = new LinearLayout.LayoutParams(Math.round(14 * d), Math.round(14 * d));
                liLp.rightMargin = Math.round(7 * d);
                lrRow.addView(lrIco, liLp);
                TextView lrTv = new TextView(ctx);
                lrTv.setText("Последний запуск: " + lastRun);
                lrTv.setTextColor(theme.textSecondary);
                lrTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                lrTv.setSingleLine(true);
                lrTv.setEllipsize(TextUtils.TruncateAt.END);
                lrRow.addView(lrTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                LinearLayout.LayoutParams lrLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lrLp.topMargin = Math.round(10 * d);
                card.addView(lrRow, lrLp);
            }
            return card;
        }

        private void addFriendPlanRow(LinearLayout parent, int pos, HerTokStreaks.ThreeDayPlan p) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(HerMaxShapes.m3GroupItem(theme.surfaceCard, theme.ripple, pos, d));
            row.setPadding(Math.round(16 * d), Math.round(12 * d), Math.round(12 * d), Math.round(12 * d));

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.rightMargin = Math.round(8 * d);

            TextView t = new TextView(ctx);
            t.setText(p.displayName);
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(t);

            String modeStr = p.continuous ? "Каждый день" : ("Старт " + p.daysDone + "/3");
            String sub = p.lastStatus.isEmpty() ? (modeStr + " · нажми для настроек") : (modeStr + " · " + p.lastStatus);
            TextView s = new TextView(ctx);
            s.setText(sub);
            s.setTextColor(theme.textSecondary);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setPadding(0, Math.round(2 * d), 0, 0);
            col.addView(s);
            row.addView(col, clp);

            // Mode tonal pill
            TextView badge = new TextView(ctx);
            badge.setText(p.continuous ? "Ежедн." : (p.daysDone + "/3"));
            badge.setTextColor(theme.onPrimaryContainer);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
            badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            badge.setBackground(HerMaxShapes.pill(theme.primaryContainer, 0, 0f));
            badge.setPadding(Math.round(9 * d), Math.round(4 * d), Math.round(9 * d), Math.round(4 * d));
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bLp.rightMargin = Math.round(8 * d);
            row.addView(badge, bLp);

            // 1-tap instant send button
            ImageView sendBtn = new ImageView(ctx);
            sendBtn.setPadding(Math.round(9 * d), Math.round(9 * d), Math.round(9 * d), Math.round(9 * d));
            sendBtn.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_SEND, theme.onPrimaryAccent));
            sendBtn.setBackground(HerMaxShapes.ripplePill(theme.primaryAccent, theme.ripple, 0, 0f));
            HerMotion.touch(sendBtn);
            sendBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerMotion.selectBounce(sendBtn);
                Toast.makeText(ctx, "Отправляем стикер: " + p.displayName + "…", Toast.LENGTH_SHORT).show();
                HerTokStreaks.sendDmNowAsync(p.convId, p.peerUid, p.peerSecUid, HerTokConfig.getStreakMsg(),
                        (ok, msg) -> Toast.makeText(ctx, p.displayName + ": " + msg, Toast.LENGTH_LONG).show());
            });
            row.addView(sendBtn, new LinearLayout.LayoutParams(Math.round(36 * d), Math.round(36 * d)));

            HerMotion.touch(row);
            row.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                showPlanOptions(p);
            });
            addGroupedChild(parent, row, pos);
        }

        private void showFriendPickerSheet() {
            if (activity == null) return;
            List<HerTokStreaks.FriendCandidate> friends = HerTokStreaks.loadFriendCandidates();
            String[] titles = new String[friends.size() + 1];
            String[] subs = new String[friends.size() + 1];
            titles[0] = "+ Ввести @ник или UID вручную";
            subs[0] = "Для любого пользователя TikTok";
            for (int i = 0; i < friends.size(); i++) {
                HerTokStreaks.FriendCandidate f = friends.get(i);
                titles[i + 1] = f.displayName;
                subs[i + 1] = f.streakCount > 0 ? ("Огонёк " + f.streakCount + " дн.") : "Чат в ЛС";
            }
            HerMaxSheet.showBottomListSheet(activity, theme, "Выбери друга",
                    "Нажми на друга, чтобы добавить в расписание или протестировать стикер", null,
                    titles, subs, -1, idx -> {
                        if (idx == 0) {
                            promptTextInput("Ник или UID", "Например: dlz10.xyz", "", val -> {
                                HerTokStreaks.addManualThreeDayTarget(val);
                                renderPage(PAGE_STREAKS, 0f);
                            });
                        } else {
                            HerTokStreaks.FriendCandidate fc = friends.get(idx - 1);
                            HerTokStreaks.addOrUpdateThreeDayPlan(fc);
                            Toast.makeText(ctx, "Добавлен: " + fc.displayName + " · отправляем…", Toast.LENGTH_SHORT).show();
                            HerTokStreaks.sendDmNowAsync(fc.convId, fc.peerUid, fc.peerSecUid, HerTokConfig.getStreakMsg(),
                                    (ok, msg) -> {
                                        Toast.makeText(ctx, fc.displayName + ": " + msg, Toast.LENGTH_LONG).show();
                                        renderPage(PAGE_STREAKS, 0f);
                                    });
                        }
                    });
        }

        private void showPlanOptions(HerTokStreaks.ThreeDayPlan p) {
            if (activity == null) return;
            String toggleTitle = p.continuous
                    ? "Переключить на «Старт 3 дня»"
                    : "Переключить на «Каждый день»";
            String toggleSub = p.continuous
                    ? "Остановится после разжигания огонька (3 дня)"
                    : "Отправлять этому другу постоянно по расписанию";
            String[] t = {"Отправить стикер сейчас", toggleTitle, "Удалить из списка"};
            String[] s = {"Проверить реальную доставку в чат " + p.displayName, toggleSub, "Убрать автоотправку для этого друга"};
            HerMaxSheet.showBottomListSheet(activity, theme, p.displayName,
                    p.continuous ? "Режим: Каждый день" : ("Режим: Старт " + p.daysDone + "/3"),
                    null, t, s, -1, idx -> {
                        if (idx == 0) {
                            HerTokStreaks.sendDmNowAsync(p.convId, p.peerUid, p.peerSecUid, HerTokConfig.getStreakMsg(),
                                    (ok, msg) -> Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show());
                        } else if (idx == 1) {
                            HerTokStreaks.togglePlanMode(p.key);
                            renderPage(PAGE_STREAKS, 0f);
                        } else {
                            HerTokStreaks.removeThreeDayPlan(p.key);
                            renderPage(PAGE_STREAKS, 0f);
                        }
                    });
        }

        // =====================================================================
        // PAGE 4: PROFILE, AVATAR SHAPES & CLOUD BADGES
        // =====================================================================

        private void buildProfilePage() {
            HerTokBadges.AccountSnapshot acc = HerTokBadges.resolveCurrentAccount();
            String uid = (acc != null && acc.uid != null) ? acc.uid.trim() : "";
            String myBadgesText = "";
            if (!uid.isEmpty() || (acc != null && !acc.handle.isEmpty())) {
                String target = !uid.isEmpty() ? uid : ("@" + acc.handle);
                List<HerTokBadges.BadgeItem> mine = HerTokBadges.getBadgeItemsForTarget(target);
                if (!mine.isEmpty()) {
                    long m = 0L;
                    for (HerTokBadges.BadgeItem bi : mine) m |= bi.bit;
                    myBadgesText = "Мои значки: " + HerTokBadges.formatMaskRussian(m);
                }
            }
            String subInfo = (!uid.isEmpty() ? ("UID: " + uid + " · ") : "Открой свой профиль в TikTok · ")
                    + HerTokBadges.getLastSyncSummary()
                    + (myBadgesText.isEmpty() ? "" : ("\n" + myBadgesText));
            addInfoCard(body,
                    acc != null && !acc.handle.isEmpty() ? ("@" + acc.handle) : "Аккаунт TikTok",
                    subInfo);

            addSectionHeader(body, "Форма аватарок (Material You)");
            body.addView(buildAvatarShapePickerCard(null));

            addSectionHeader(body, "Облачные значки и декор");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Показывать значки HerTok",
                    "Отображать подтверждённые значки пользователей HerTok",
                    HerTokConfig.isBadgesEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_BADGES_ENABLED, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Новый стиль профиля",
                    "Включить обновлённый интерфейс профиля TikTok",
                    HerTokConfig.isNewProfile(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_NEW_PROFILE, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, "Баннер в шапке профиля",
                    "Включить поддержку обложки профиля",
                    HerTokConfig.isProfileBanner(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_PROFILE_BANNER, v));

            addSectionHeader(body, "Управление значками");
            addActionRow(body, HerMaxShapes.POS_TOP, "Активировать код или ссылку",
                    "Ввести выданный промокод или deep-link на значок",
                    () -> {
                        if (activity != null) {
                            HerTokBadges.showRedeemCodeDialog(activity, () -> renderPage(PAGE_PROFILE, 0f));
                        }
                    });
            addActionRow(body, HerMaxShapes.POS_MID,
                    "Владельцы значков (" + HerTokBadges.activeHoldersCount() + ")",
                    "Список всех подтверждённых аккаунтов со значками",
                    () -> {
                        if (activity != null) HerTokBadges.showActiveHoldersDialog(activity);
                    });
            addActionRow(body, HerMaxShapes.POS_BOT, "Загрузить стиль профиля в облако",
                    "Синхронизирует рамку и декор профиля для других пользователей",
                    () -> {
                        Toast.makeText(ctx, "Отправка стиля в облако…", Toast.LENGTH_SHORT).show();
                        HerTokBadges.publishOwnStyleAsync((ok, msg, resolvedUid) ->
                                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show());
                    });

            addSpacer(body, 10);
            addActionButton(body, "Синхронизировать значки сейчас", false, () -> {
                Toast.makeText(ctx, "Обновление облачных значков…", Toast.LENGTH_SHORT).show();
                HerTokBadges.syncFromCloudAsync(true, (ok, msg, badges) -> {
                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show();
                    renderPage(PAGE_PROFILE, 0f);
                });
            });
        }

        // =====================================================================
        // PAGE 5: FEED FILTERS & WATERMARK-FREE DOWNLOADER
        // =====================================================================

        private void buildFeedPage() {
            addSectionHeader(body, "Скачивание без водяного знака");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Без водяного знака TikTok",
                    "Убирает логотип и открывает скрытые загрузки",
                    HerTokConfig.isWatermarkFree(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WATERMARK_FREE, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Меню выбора качества и MP3",
                    "При нажатии «Сохранить» показывает выбор разрешения, только звук или кадр",
                    HerTokConfig.isDlChooserEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DL_CHOOSER, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Всегда макс. качество (HD)",
                    "Предпочитать максимальный битрейт и разрешение при скачивании",
                    HerTokConfig.isPreferMaxQuality(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_PREFER_MAX_QUALITY, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Разблокировать все загрузки и звук",
                    "Разрешать скачивание даже если автор запретил",
                    HerTokConfig.isUnlockDownloads(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_UNLOCK_DOWNLOADS, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_UNLOCK_MUSIC, v);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Фото и комменты без знака",
                    "Чистые оригиналы слайдшоу и картинок из комментариев",
                    HerTokConfig.isRemovePhotoWm(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_REMOVE_PHOTO_WM, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_REMOVE_COMMENT_WM, v);
                    });
            addToggleRow(body, HerMaxShapes.POS_BOT, "Очищать трекинг в ссылках",
                    "Убирает хвосты слежки при копировании ссылок",
                    HerTokConfig.isCleanLinks(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_CLEAN_LINKS, v));

            addSectionHeader(body, "Фильтры ленты и чистота");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Блокировка рекламы (AdBlock)",
                    "Вырезает рекламные и спонсорские ролики из ленты",
                    HerTokConfig.isAdBlockEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_AD_BLOCK, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Скрывать LIVE-эфиры", "Убирает прямые трансляции из рекомендаций",
                    HerTokConfig.isHideLive(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_LIVE, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Скрывать фото-слайдшоу", "Только видео-ролики в ленте",
                    HerTokConfig.isHidePhotos(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_PHOTOS, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Скрывать сторис и репосты", "Убирает истории и чужие репосты",
                    HerTokConfig.isHideStories(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_STORIES, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_REPOSTS, v);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Анти-повтор видео", "Не показывать уже просмотренные ролики",
                    HerTokConfig.isAntiRepeat(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_ANTI_REPEAT, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Точная дата публикации", "Показывать дату загрузки видео в ленте",
                    HerTokConfig.isShowDates(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SHOW_DATES, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, "Zen-режим (чистый экран)", "Минималистичная лента без лишних кнопок",
                    HerTokConfig.isZenFeed(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_ZEN_FEED, v));
        }

        // =====================================================================
        // PAGE 6: PLAYER, 120Hz, SPEED & EYE COMFORT
        // =====================================================================

        private void buildPlayerPage() {
            addSectionHeader(body, "Плавность и воспроизведение");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Макс. частота 120 Гц",
                    "Фиксирует максимальную герцовку экрана в TikTok",
                    HerTokConfig.isLockHighHz(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_LOCK_HIGH_HZ, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Автоскролл после видео",
                    "Автоматически перелистывает ролик после окончания",
                    HerTokConfig.isAutoScroll(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_AUTO_SCROLL, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Всегда показывать полосу перемотки",
                    "Полоса прогресса видна даже на коротких видео",
                    HerTokConfig.isAlwaysSeekbar(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_ALWAYS_SEEKBAR, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, "Волновая полоса Material You",
                    "Выразительная анимированная волна перемотки в цвете темы",
                    HerTokConfig.isWavySeek(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WAVY_SEEK, v));

            addSectionHeader(body, "Скорость воспроизведения");
            int defSp = Math.round(HerTokConfig.getDefaultSpeed() * 100f);
            addSliderRow(body, HerMaxShapes.POS_TOP, "Скорость по умолчанию",
                    String.format(Locale.US, "%.2f×", HerTokConfig.getDefaultSpeed()),
                    75, 250, defSp, val -> {
                        float sp = Math.round(val / 5f) * 0.05f;
                        HerTokConfig.setFloat(HerTokConfig.KEY_DEFAULT_SPEED, sp);
                        return String.format(Locale.US, "%.2f×", sp);
                    });
            int holdSp = Math.round(HerTokConfig.getHoldSpeed() * 100f);
            addSliderRow(body, HerMaxShapes.POS_BOT, "Скорость при удержании",
                    String.format(Locale.US, "%.1f×", HerTokConfig.getHoldSpeed()),
                    125, 400, holdSp, val -> {
                        float sp = Math.round(val / 25f) * 0.25f;
                        HerTokConfig.setFloat(HerTokConfig.KEY_HOLD_SPEED, sp);
                        return String.format(Locale.US, "%.2f×", sp);
                    });

            addSectionHeader(body, "Жесты, звук и защита глаз");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Двойной тап по краям (±10 сек)",
                    "Удобная перемотка как в YouTube",
                    HerTokConfig.isTouchZones(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_TOUCH_ZONES, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Отключить слепящий HDR",
                    "Убирает резкие вспышки яркости экрана на HDR-роликах",
                    HerTokConfig.isDisableHdr(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DISABLE_HDR, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Ограничитель громкости + мягкий старт",
                    "Защищает слух от слишком громких роликов",
                    HerTokConfig.isAudioLimiter(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_AUDIO_LIMITER, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_AUDIO_FADE_IN, v);
                    });
            addToggleRow(body, HerMaxShapes.POS_BOT, "Ночной фильтр глаз",
                    "Мягкое тёплое затемнение при просмотре в темноте",
                    HerTokConfig.isBurnEye(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_BURN_EYE, v));
        }

        // =====================================================================
        // PAGE 7: GHOST PRIVACY & COMMENTS
        // =====================================================================

        private void buildPrivacyPage() {
            addSectionHeader(body, "Режим невидимки (Ghost · 48.0.3)");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Скрыть прочтение в ЛС",
                    "Собеседник не увидит галочку «Прочитано»",
                    HerTokConfig.isGhostRead(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_READ, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Скрыть «Печатает…»",
                    "Не отправлять статус набора сообщения",
                    HerTokConfig.isGhostTyping(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_TYPING, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Скрыть просмотр профилей",
                    "Блокирует отправку визитов на чужие аккаунты",
                    HerTokConfig.isGhostProfile(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_PROFILE, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Скрыть просмотр историй",
                    "Смотри сторис незаметно для автора",
                    HerTokConfig.isGhostStory(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_STORY, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, "Антиудаление сообщений",
                    "Сохраняет сообщения в чате, даже если собеседник их отозвал",
                    HerTokConfig.isKeepRecalled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_KEEP_RECALLED, v));

            addSectionHeader(body, "Комментарии");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Копировать текст и автора",
                    "Удержание комментария открывает чистое Material You меню",
                    HerTokConfig.isCommentCopy(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_COMMENT_COPY, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Сохранять фото и стикеры",
                    "Скачивание картинок и стикеров прямо из комментариев",
                    HerTokConfig.isSaveStickers(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SAVE_STICKERS, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, "Голосовые и фото в комментариях",
                    "Включает расширенные флаги комментариев TikTok",
                    HerTokConfig.isVoiceComments(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_VOICE_COMMENTS, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_COMMENT_PHOTOS, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_TRANSLATE_COMMENTS, v);
                    });

            addSectionHeader(body, "Звонки, голосовые и группы (все регионы)");
            addToggleRow(body, HerMaxShapes.POS_SINGLE, "Разблокировать звонки и группы",
                    "Включает звонки 1 на 1, голосовые и групповые чаты без региональных ограничений",
                    HerTokConfig.isUnlockCallsAndGroups(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_UNLOCK_CALLS_GROUPS, v));
        }

        // =====================================================================
        // PAGE 8: VISUAL UI EDITOR v3, REGION SPOOF & SYSTEM
        // =====================================================================

        private void buildSystemPage() {
            addSectionHeader(body, "Визуальный редактор интерфейса v3");
            addActionRow(body, HerMaxShapes.POS_TOP, "Открыть Редактор экрана v3",
                    "Скрытие, прозрачность, масштаб, сдвиг X/Y и Undo прямо поверх TikTok",
                    this::launchUiEditor);
            addActionRow(body, HerMaxShapes.POS_BOT, "Пресеты чистоты UI",
                    "Чистая лента / Режим кино / Сброс всех скрытий",
                    () -> {
                        if (activity != null) HerFeedGestures.showCleanlinessPresetsSheet(activity, theme, null);
                    });

            addSectionHeader(body, "Подмена региона (60+ стран)");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Включить смену региона",
                    "Обходит региональные ограничения ленты",
                    HerTokConfig.isRegionEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_REGION_ENABLED, v);
                        renderPage(PAGE_SYSTEM, 0f);
                    });
            HerTokConfig.RegionPreset curReg = HerTokConfig.findRegionByIso(HerTokConfig.getRegionIso());
            String regTitle = curReg != null
                    ? (curReg.flag() + "  " + curReg.displayName() + " (" + curReg.carrierName + ")")
                    : HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT);
            addActionRow(body, HerMaxShapes.POS_BOT, "Страна: " + regTitle,
                    "Нажми для выбора страны (требуется перезапуск TikTok)",
                    () -> showRegionPickerSheet());

            addSectionHeader(body, "Система, вход и резервные копии");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Вкладка HerTok в настройках TikTok",
                    "Встроенная вкладка «Настройки HerTok» без нижней плашки",
                    HerTokConfig.isStudioRowEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_STUDIO_ROW, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Убрать окно «Включить уведомления»",
                    "Блокирует навязчивые запросы push-уведомлений TikTok",
                    HerTokConfig.isBlockPushNag(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_BLOCK_PUSH_NAG, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Вход через Google в браузере",
                    "Исправляет ошибку входа Google на модифицированных сборках",
                    HerTokConfig.isGoogleAuthFallback(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_GOOGLE_AUTH_FALLBACK, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Виброотклик (Haptics)",
                    "Тактильная отдача при переключении вкладок и тумблеров",
                    HerTokConfig.isHapticsEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HAPTIC_ENGINE, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Режим слабого телефона",
                    "Отключает тяжёлую графику и анимации ради макс. FPS",
                    HerTokConfig.isWeakPhoneMode(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WEAK_PHONE, v));
            addActionRow(body, HerMaxShapes.POS_MID, "Скопировать код моих настроек",
                    "Сохранить пресет для переноса или обмена",
                    () -> {
                        String code = HerTokConfig.encodePresetUri("hertok");
                        try {
                            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("hertok_preset", code));
                            Toast.makeText(ctx, "Код настроек скопирован", Toast.LENGTH_SHORT).show();
                        } catch (Throwable ignored) {
                        }
                    });
            addActionRow(body, HerMaxShapes.POS_BOT, "Проверить обновления HerTok",
                    "Текущая версия: v" + HerTokUpdater.CURRENT_VERSION,
                    () -> {
                        Toast.makeText(ctx, "Проверяем обновления HerTok…", Toast.LENGTH_SHORT).show();
                        HerTokUpdater.checkForUpdatesAsync(res -> {
                            if (res == null || !res.ok) {
                                Toast.makeText(ctx, "Не удалось проверить обновления", Toast.LENGTH_SHORT).show();
                            } else if (res.hasUpdate) {
                                Toast.makeText(ctx, "Доступна HerTok v" + res.latestVersion + " — открываем загрузку", Toast.LENGTH_LONG).show();
                                HerTokUpdater.openDownloadUrl(ctx, res.downloadUrl);
                            } else {
                                Toast.makeText(ctx, "У вас актуальная версия HerTok v" + HerTokUpdater.CURRENT_VERSION, Toast.LENGTH_SHORT).show();
                            }
                        });
                    });

            if (HerTokConfig.isCatsUnlocked()) {
                addSectionHeader(body, "Пасхалка: котики с физикой");
                addActionRow(body, HerMaxShapes.POS_SINGLE, "Котики поверх роликов",
                        HerTokConfig.isCatsEnabled()
                                ? ("Активно: " + HerTokConfig.getCatsCount() + " шт. · нажми для управления")
                                : "Отключены · нажми, чтобы призвать котиков",
                        () -> {
                            if (!HerTokConfig.isCatsEnabled()) {
                                HerCatPlayground.summonCats(activity, Math.max(1, HerTokConfig.getCatsCount()));
                            }
                            showCatsControlSheet();
                        });
            }
        }

        private void showCatsControlSheet() {
            if (activity == null || activity.isFinishing()) return;
            android.app.Dialog dlg = HerMaxSheet.createDialog(activity, true);
            LinearLayout sheet = HerMaxSheet.makeSheetSurface(activity, theme, true);
            Runnable[] refreshRef = new Runnable[1];
            refreshRef[0] = () -> {
                sheet.removeAllViews();
                // Recreate handle
                View handle = new View(activity);
                android.graphics.drawable.GradientDrawable hg = new android.graphics.drawable.GradientDrawable();
                hg.setColor((theme.textSecondary & 0x00FFFFFF) | 0x66000000);
                hg.setCornerRadius(Math.round(3 * d));
                handle.setBackground(hg);
                LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Math.round(38 * d), Math.round(4 * d));
                hlp.gravity = Gravity.CENTER_HORIZONTAL;
                hlp.bottomMargin = Math.round(14 * d);
                sheet.addView(handle, hlp);

                boolean active = HerTokConfig.isCatsEnabled();
                int cnt = HerCatPlayground.getActiveCatCount() > 0 ? HerCatPlayground.getActiveCatCount() : HerTokConfig.getCatsCount();
                HerMaxSheet.addHeader(sheet, theme,
                        "Котики с физикой",
                        active
                                ? ("Призвано: " + cnt + " шт. Тапай, таскай и кидай их поверх роликов!")
                                : "Котики сейчас спят — нажми «Призвать»");

                // Primary row: Summon +1 / Scatter / Toggle
                LinearLayout rowActions = new LinearLayout(activity);
                rowActions.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams ral = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ral.bottomMargin = Math.round(8 * d);

                TextView addBtn = HerMaxSheet.makePillBtn(activity, theme, "+1 котик", 1, v -> {
                    HerCatPlayground.summonCats(activity, 1);
                    if (refreshRef[0] != null) refreshRef[0].run();
                });
                LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                b1.rightMargin = Math.round(6 * d);
                rowActions.addView(addBtn, b1);

                TextView tossBtn = HerMaxSheet.makePillBtn(activity, theme, "Подбросить!", 0, v -> {
                    HerCatPlayground.scatterCats(activity);
                    if (refreshRef[0] != null) refreshRef[0].run();
                });
                LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                b2.leftMargin = Math.round(6 * d);
                rowActions.addView(tossBtn, b2);
                sheet.addView(rowActions, ral);

                // Size selector row
                LinearLayout rowSize = new LinearLayout(activity);
                rowSize.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rsl = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rsl.bottomMargin = Math.round(8 * d);
                int curSize = HerTokConfig.getCatsSize();
                String[] szNames = {"Малыши", "Средние", "Пухлые"};
                for (int i = 0; i < szNames.length; i++) {
                    final int idx = i;
                    TextView pill = HerMaxSheet.makePillBtn(activity, theme, szNames[i],
                            idx == curSize ? 1 : 2, v -> {
                                HerTokConfig.setInt(HerTokConfig.KEY_CATS_SIZE, idx);
                                HerCatPlayground.syncNow(activity);
                                if (refreshRef[0] != null) refreshRef[0].run();
                            });
                    LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    if (i > 0) sp.leftMargin = Math.round(6 * d);
                    rowSize.addView(pill, sp);
                }
                sheet.addView(rowSize, rsl);

                // Physics & Enable toggles row
                LinearLayout rowBottom = new LinearLayout(activity);
                rowBottom.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rbl = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rbl.topMargin = Math.round(2 * d);

                boolean zeroG = HerTokConfig.isCatsZeroG();
                TextView gravBtn = HerMaxSheet.makePillBtn(activity, theme,
                        zeroG ? "Гравитация: Луна" : "Гравитация: Земля",
                        zeroG ? 1 : 2, v -> {
                            HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_ZERO_G, !zeroG);
                            if (refreshRef[0] != null) refreshRef[0].run();
                        });
                LinearLayout.LayoutParams gbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                gbLp.rightMargin = Math.round(6 * d);
                rowBottom.addView(gravBtn, gbLp);

                TextView hideBtn = HerMaxSheet.makePillBtn(activity, theme,
                        active ? "Убрать всех" : "Закрыть",
                        2, v -> {
                            if (active) {
                                HerCatPlayground.banishAll(activity);
                                renderPage(currentPage, 0f);
                            }
                            dlg.dismiss();
                        });
                LinearLayout.LayoutParams hbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                hbLp.leftMargin = Math.round(6 * d);
                rowBottom.addView(hideBtn, hbLp);
                sheet.addView(rowBottom, rbl);
            };
            refreshRef[0].run();
            HerMotion.rise(sheet);
            HerMaxSheet.present(dlg, sheet, true);
        }

        private void showRegionPickerSheet() {
            if (activity == null) return;
            List<HerTokConfig.RegionPreset> all = HerTokConfig.REGION_PRESETS;
            String[] titles = new String[all.size()];
            String[] subs = new String[all.size()];
            int activeIdx = -1;
            String curIso = HerTokConfig.getRegionIso();
            for (int i = 0; i < all.size(); i++) {
                HerTokConfig.RegionPreset rp = all.get(i);
                titles[i] = rp.flag() + "  " + rp.displayName();
                subs[i] = rp.carrierName + " · " + rp.iso.toUpperCase(Locale.ROOT);
                if (rp.iso.equalsIgnoreCase(curIso)) activeIdx = i;
            }
            HerMaxSheet.showBottomListSheet(activity, theme, "Выбери регион",
                    "После выбора перезапусти TikTok", null, titles, subs, activeIdx, idx -> {
                        HerTokConfig.applyRegionPreset(all.get(idx).iso);
                        Toast.makeText(ctx, "Регион изменён — перезапусти TikTok", Toast.LENGTH_LONG).show();
                        renderPage(PAGE_SYSTEM, 0f);
                    });
        }

        // =====================================================================
        // Authentic Material You 3 Expressive UI Primitives (Zero Slop!)
        // =====================================================================

        private void addSectionHeader(LinearLayout parent, String title) {
            TextView tv = new TextView(ctx);
            tv.setText(title);
            tv.setTextColor(theme.primaryAccent);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tv.setPadding(Math.round(12 * d), Math.round(18 * d), Math.round(12 * d), Math.round(8 * d));
            parent.addView(tv);
        }

        private void addInfoCard(LinearLayout parent, String title, String subtitle) {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(HerMaxShapes.rounded(theme.primaryContainer, 0, 0f, 22 * d));
            card.setPadding(Math.round(16 * d), Math.round(14 * d), Math.round(16 * d), Math.round(14 * d));
            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(theme.onPrimaryContainer);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            card.addView(t);
            TextView s = new TextView(ctx);
            s.setText(subtitle);
            s.setTextColor(theme.onPrimaryContainer);
            s.setAlpha(0.82f);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            s.setPadding(0, Math.round(3 * d), 0, 0);
            card.addView(s);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Math.round(8 * d);
            parent.addView(card, lp);
        }

        private void addNavRow(
                LinearLayout parent, int pos, int iconType, int badgeBg, int badgeFg,
                String title, String subtitle, Runnable onClick) {
            addNavRow(parent, pos, iconType, badgeBg, badgeFg, title, subtitle, null, onClick);
        }

        private void addNavRow(
                LinearLayout parent, int pos, int iconType, int badgeBg, int badgeFg,
                String title, String subtitle, String statusChip, Runnable onClick) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(HerMaxShapes.m3GroupItem(theme.surfaceCard, theme.ripple, pos, d));
            row.setPadding(Math.round(16 * d), Math.round(14 * d), Math.round(14 * d), Math.round(14 * d));

            FrameLayout icoCircle = new FrameLayout(ctx);
            icoCircle.setBackground(HerMaxShapes.pill(badgeBg, 0, 0f));
            ImageView iv = new ImageView(ctx);
            iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, badgeFg));
            icoCircle.addView(iv, new FrameLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d), Gravity.CENTER));
            row.addView(icoCircle, new LinearLayout.LayoutParams(Math.round(42 * d), Math.round(42 * d)));

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.leftMargin = Math.round(14 * d);
            clp.rightMargin = Math.round(8 * d);

            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            col.addView(t);

            if (subtitle != null && !subtitle.isEmpty()) {
                TextView s = new TextView(ctx);
                s.setText(subtitle);
                s.setTextColor(theme.textSecondary);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                s.setPadding(0, Math.round(2 * d), 0, 0);
                col.addView(s);
            }
            row.addView(col, clp);

            if (statusChip != null && !statusChip.isEmpty()) {
                TextView chip = new TextView(ctx);
                chip.setText(statusChip);
                chip.setTextColor(theme.onPrimaryContainer);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                chip.setBackground(HerMaxShapes.pill(theme.primaryContainer, 0, 0f));
                chip.setPadding(Math.round(9 * d), Math.round(4 * d), Math.round(9 * d), Math.round(4 * d));
                LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                chLp.rightMargin = Math.round(6 * d);
                row.addView(chip, chLp);
            }

            ImageView chev = new ImageView(ctx);
            chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHEVRON, theme.textSecondary));
            row.addView(chev, new LinearLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d)));

            HerMotion.touch(row);
            row.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                if (onClick != null) onClick.run();
            });
            addGroupedChild(parent, row, pos);
        }

        private interface BoolConsumer {
            void accept(boolean value);
        }

        private void addToggleRow(
                LinearLayout parent, int pos, String title, String subtitle,
                boolean initial, BoolConsumer onChange) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(HerMaxShapes.m3GroupItem(theme.surfaceCard, theme.ripple, pos, d));
            row.setPadding(Math.round(18 * d), Math.round(14 * d), Math.round(14 * d), Math.round(14 * d));

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.rightMargin = Math.round(12 * d);

            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            col.addView(t);

            if (subtitle != null && !subtitle.isEmpty()) {
                TextView s = new TextView(ctx);
                s.setText(subtitle);
                s.setTextColor(theme.textSecondary);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
                s.setPadding(0, Math.round(2 * d), 0, 0);
                col.addView(s);
            }
            row.addView(col, clp);

            final HerMaxSwitch sw = new HerMaxSwitch(ctx, theme, initial);
            sw.setOnToggleListener(checked -> {
                if (onChange != null) onChange.accept(checked);
            });
            row.addView(sw, new LinearLayout.LayoutParams(Math.round(52 * d), Math.round(32 * d)));

            row.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                sw.toggle();
            });
            addGroupedChild(parent, row, pos);
        }

        private void addActionRow(
                LinearLayout parent, int pos, String title, String subtitle, Runnable onClick) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(HerMaxShapes.m3GroupItem(theme.surfaceCard, theme.ripple, pos, d));
            row.setPadding(Math.round(18 * d), Math.round(14 * d), Math.round(16 * d), Math.round(14 * d));

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            col.addView(t);
            if (subtitle != null && !subtitle.isEmpty()) {
                TextView s = new TextView(ctx);
                s.setText(subtitle);
                s.setTextColor(theme.textSecondary);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
                s.setPadding(0, Math.round(2 * d), 0, 0);
                col.addView(s);
            }
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            ImageView chev = new ImageView(ctx);
            chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHEVRON, theme.textSecondary));
            row.addView(chev, new LinearLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d)));

            HerMotion.touch(row);
            row.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                if (onClick != null) onClick.run();
            });
            addGroupedChild(parent, row, pos);
        }

        private interface IntLabelFn {
            String apply(int value);
        }

        private void addSliderRow(
                LinearLayout parent, int pos, String title, String initialLabel,
                int min, int max, int current, IntLabelFn onChanged) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(HerMaxShapes.m3GroupItem(theme.surfaceCard, Color.TRANSPARENT, pos, d));
            row.setPadding(Math.round(18 * d), Math.round(13 * d), Math.round(18 * d), Math.round(10 * d));

            LinearLayout top = new LinearLayout(ctx);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final TextView valTv = new TextView(ctx);
            valTv.setText(initialLabel);
            valTv.setTextColor(theme.onPrimaryContainer);
            valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
            valTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            valTv.setBackground(HerMaxShapes.pill(theme.primaryContainer, 0, 0f));
            valTv.setPadding(Math.round(10 * d), Math.round(3 * d), Math.round(10 * d), Math.round(3 * d));
            top.addView(valTv);
            row.addView(top);

            HerMaxShapes.ExpressiveSlider slider = new HerMaxShapes.ExpressiveSlider(ctx, theme, min, max, current);
            slider.setOnValueChange(val -> {
                if (onChanged != null) {
                    valTv.setText(onChanged.apply(val));
                }
            });
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(38 * d));
            sLp.topMargin = Math.round(6 * d);
            row.addView(slider, sLp);
            addGroupedChild(parent, row, pos);
        }

        private interface StringConsumer {
            void accept(String value);
        }

        private View buildSegmentedPills(
                String[] keys, String[] labels, String activeKey, StringConsumer onPick) {
            LinearLayout wrap = new LinearLayout(ctx);
            wrap.setOrientation(LinearLayout.HORIZONTAL);
            wrap.setBackground(HerMaxShapes.pill(theme.surfaceCard, 0, 0f));
            int pad = Math.round(4 * d);
            wrap.setPadding(pad, pad, pad, pad);
            final TextView[] btns = new TextView[keys.length];
            for (int i = 0; i < keys.length; i++) {
                final String k = keys[i];
                boolean sel = k.equalsIgnoreCase(activeKey);
                TextView b = new TextView(ctx);
                b.setText(labels[i]);
                b.setGravity(Gravity.CENTER);
                b.setSingleLine(true);
                b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                b.setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
                b.setTextColor(sel ? theme.onPrimaryContainer : theme.textSecondary);
                b.setBackground(sel ? HerMaxShapes.pill(theme.primaryContainer, 0, 0f) : null);
                btns[i] = b;
                final int idx = i;
                b.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    HerMotion.selectBounce(b);
                    for (int j = 0; j < btns.length; j++) {
                        boolean s = (j == idx);
                        btns[j].setTextColor(s ? theme.onPrimaryContainer : theme.textSecondary);
                        btns[j].setTypeface(Typeface.create("sans-serif-medium", s ? Typeface.BOLD : Typeface.NORMAL));
                        btns[j].setBackground(s ? HerMaxShapes.pill(theme.primaryContainer, 0, 0f) : null);
                    }
                    if (onPick != null) onPick.accept(k);
                });
                wrap.addView(b, new LinearLayout.LayoutParams(0, Math.round(38 * d), 1f));
            }
            return wrap;
        }

        private void addActionButton(LinearLayout parent, String label, boolean primary, Runnable click) {
            TextView btn = HerMaxSheet.makePillBtn(ctx, theme, label, primary ? 1 : 0, v -> {
                if (click != null) click.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Math.round(8 * d);
            parent.addView(btn, lp);
        }

        private void addGroupedChild(LinearLayout parent, View child, int pos) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (pos == HerMaxShapes.POS_BOT || pos == HerMaxShapes.POS_SINGLE)
                    ? Math.round(4 * d)
                    : Math.round(2.5f * d);
            parent.addView(child, lp);
        }

        private void addSpacer(LinearLayout parent, int dpVal) {
            View v = new View(ctx);
            parent.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(dpVal * d)));
        }

        private void promptTextInput(String title, String hint, String initial, StringConsumer onSave) {
            if (activity == null) return;
            EditText et = new EditText(activity);
            et.setHint(hint);
            et.setText(initial);
            et.setTextColor(theme.textPrimary);
            et.setHintTextColor(theme.textSecondary);
            et.setBackground(HerMaxShapes.rounded(theme.surfaceElevated, 0, 0f, 16 * d));
            et.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));
            HerMaxSheet.showCenterCard(activity, theme, title, et,
                    "Сохранить", v -> {
                        if (onSave != null) onSave.accept(et.getText().toString().trim());
                    },
                    "Отмена", null, null, null);
        }

        private void restartApp() {
            try {
                Intent i = ctx.getPackageManager().getLaunchIntentForPackage(ctx.getPackageName());
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    ctx.startActivity(i);
                }
                android.os.Process.killProcess(android.os.Process.myPid());
            } catch (Throwable ignored) {
            }
        }

        private static int groupPos(int i, int total) {
            if (total <= 1) return HerMaxShapes.POS_SINGLE;
            if (i == 0) return HerMaxShapes.POS_TOP;
            if (i == total - 1) return HerMaxShapes.POS_BOT;
            return HerMaxShapes.POS_MID;
        }

        private static String polarityLabel(String mode) {
            if ("light".equals(mode)) return "Светлая";
            if ("amoled".equals(mode)) return "AMOLED";
            if ("auto".equals(mode)) return "Авто";
            return "Тёмная";
        }

        private static String dockModeLabel(String mode) {
            String m = HerNavStyler.normalizeMode(mode);
            if ("ios_split".equals(m)) return "iPhone Split (+)";
            if ("md3".equals(m)) return "Material You 3";
            if ("compact".equals(m)) return "Компакт";
            return "iPhone Liquid Glass";
        }

        private static final class SearchEntry {
            final String title;
            final String subtitle;
            final String haystack;
            final int page;
            final int icon;
            final int catIdx;
            SearchEntry(String title, String subtitle, String keywords, int page, int icon, int catIdx) {
                this.title = title;
                this.subtitle = subtitle;
                this.haystack = (title + " " + subtitle + " " + keywords).toLowerCase(Locale.ROOT);
                this.page = page;
                this.icon = icon;
                this.catIdx = catIdx;
            }
        }

        private void buildSearchIndex() {
            searchIndex.add(new SearchEntry("Темы и все цвета Material You", "Спектр, System You, Светлая/Тёмная/AMOLED", "цвет тема палитра amoled белый черный", PAGE_THEME, HerMaxShapes.GlyphDrawable.ICON_PALETTE, 1));
            searchIndex.add(new SearchEntry("Форма аватарок (Волны, Клевер, Цветок)", "10 форм Material You Expressive", "аватар форма волны клевер цветок звезда", PAGE_THEME, HerMaxShapes.GlyphDrawable.ICON_SPARK, 1));
            searchIndex.add(new SearchEntry("Нижняя панель iPhone Liquid Glass", "iOS 26 стекло, Split, высота, вкладки", "панель док dock айфон iphone стекло вкладки", PAGE_DOCK, HerMaxShapes.GlyphDrawable.ICON_DOCK, 2));
            searchIndex.add(new SearchEntry("Авто-огоньки, расписание и стикеры", "Выбор времени HH:MM, дни недели, превью dlz10.xyz (АГАНЕК!!)", "огонек огоньки стикер стикеры аганек dlz10 streak расписание время будильник часы таймер автоотправка", PAGE_STREAKS, HerMaxShapes.GlyphDrawable.ICON_FIRE, 5));
            searchIndex.add(new SearchEntry("Скачивание без водяного знака", "Выбор качества, MP3 звук, фото, AdBlock", "скачать загрузка водяной знак mp3 звук реклама adblock", PAGE_FEED, HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD, 3));
            searchIndex.add(new SearchEntry("Плеер, 120 Гц и скорость", "Волновая полоса, HDR, автоскролл", "плеер скорость 120 гц перемотка hdr глаза", PAGE_PLAYER, HerMaxShapes.GlyphDrawable.ICON_PLAY, 4));
            searchIndex.add(new SearchEntry("Приватность Ghost, звонки и группы", "Скрыть прочтение, звонки 1 на 1, группы, комменты", "приватность ghost невидимка прочтение комменты звонки группы голосовые", PAGE_PRIVACY, HerMaxShapes.GlyphDrawable.ICON_SHIELD, 6));
            searchIndex.add(new SearchEntry("Облачные значки и форма аватарок", "Значки, промокод, список владельцев, форма аватара", "значки бейджи код ссылка профиль аватар стиль", PAGE_PROFILE, HerMaxShapes.GlyphDrawable.ICON_BADGE, 6));
            searchIndex.add(new SearchEntry("Редактор экрана v3 и Регион", "Скрытие, прозрачность, масштаб, 60+ стран", "редактор скрыть регион страна vpn пресет", PAGE_SYSTEM, HerMaxShapes.GlyphDrawable.ICON_TUNE, 2));
            searchIndex.add(new SearchEntry("Пасхалка с котиками", "Нажми 5 раз на значок версии в карточке вверху!", "пасхалка котики кот котята физика", PAGE_HOME, HerMaxShapes.GlyphDrawable.ICON_SPARK, 1));
        }

        private static Activity unwrapActivity(Context c) {
            while (c instanceof ContextWrapper) {
                if (c instanceof Activity) return (Activity) c;
                c = ((ContextWrapper) c).getBaseContext();
            }
            return null;
        }
    }
}
