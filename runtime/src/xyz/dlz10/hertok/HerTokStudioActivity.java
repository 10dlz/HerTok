/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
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
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import xyz.dlz10.hertok.plugins.HerPluginEditorActivity;
import xyz.dlz10.hertok.plugins.HerPluginManager;
import xyz.dlz10.hertok.plugins.HerPluginsHubView;

/**
 * HerTok Settings Hub supporting three distinct UI styles:
 * Material You, iOS 26 Glass, and Minimal.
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
    private static final int PAGE_HISTORY = 9;
    private static final int PAGE_PLUGINS = 10;
    private static final int REQ_PICK_PLUGIN_FILE = 4803;

    private StudioHost host;

    public static void launch(Context ctx) {
        if (ctx == null) return;
        try {
            Intent i = new Intent(ctx, HerTokStudioActivity.class);
            if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable t) {
            HerLog.w("HerTokStudio", "launch failed", t);
        }
    }

    public static void launchHistory(Context ctx) {
        if (ctx == null) return;
        try {
            Intent i = new Intent(ctx, HerTokStudioActivity.class);
            i.putExtra("open_page", PAGE_HISTORY);
            if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable t) {
            HerLog.w("HerTokStudio", "launchHistory failed", t);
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
        HerPluginManager.boot(this);
        host = new StudioHost(this, false, this::finish);
        setContentView(host.root);
        applyWindowBars();
        try {
            int reqPage = getIntent() != null ? getIntent().getIntExtra("open_page", -1) : -1;
            if (reqPage >= 0) {
                host.renderPage(reqPage, 0f);
            } else {
                Uri data = getIntent() != null ? getIntent().getData() : null;
                if (data != null && ("plugin".equalsIgnoreCase(data.getHost()) || "plugins".equalsIgnoreCase(data.getHost()))) {
                    host.renderPage(PAGE_PLUGINS, 0f);
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerTokStudio", "onCreate intent parse failed", t);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_PLUGIN_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                byte[] bytes = HerPluginManager.readUriBytes(this, uri, 18L * 1024L * 1024L);
                String msg = HerPluginManager.installAutoBytes(this, bytes, uri.getLastPathSegment());
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                if (host != null) host.refreshThemeAndPage(true);
            } catch (Throwable t) {
                Toast.makeText(this, HerLang.tr("Ошибка импорта: ", "Import error: ") + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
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
        } catch (Throwable t) {
            HerLog.w("HerTokStudio", "applyWindowBars failed", t);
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
        final FrameLayout contentFrame;
        final ScrollView scroll;
        final LinearLayout body;
        final LinearLayout pinnedSearchBar;
        final EditText pinnedSearchInput;

        HerTokTheme theme;
        int currentPage = PAGE_HOME;
        String searchQuery = "";
        boolean searchExpanded = false;
        boolean suppressSearchWatcher = false;
        LinearLayout homeDynamicHost;
        int lastTopSys = 0;
        int lastBotSys = 0;
        String historyQuery = "";
        int historyFilter = HerTokHistory.FILTER_ALL;
        String activeStickerFilter = "ALL";
        final List<SearchEntry> searchIndex = new ArrayList<>();

        StudioHost(Context ctx, boolean embedded, Runnable onExit) {
            this.ctx = ctx;
            this.activity = unwrapActivity(ctx);
            this.embedded = embedded;
            this.onExit = onExit;
            this.d = ctx.getResources().getDisplayMetrics().density;
            this.theme = HerTokTheme.resolve(ctx);

            root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            HerGlassEngine.markSkipAutoGlass(root);
            applyRootBackground();

            // Clean M3 Expressive Top App Bar (compact utility strip on embedded Home so [TikTok|HerTok] doesn't double-stack)
            topBar = new LinearLayout(ctx);
            topBar.setOrientation(LinearLayout.HORIZONTAL);
            topBar.setGravity(Gravity.CENTER_VERTICAL);
            final int topBarPadH = Math.round(16 * d);
            final int topBarPadTBase = embedded ? Math.round(6 * d) : Math.round(12 * d);
            final int topBarPadB = embedded ? Math.round(4 * d) : Math.round(8 * d);
            topBar.setPadding(Math.round(14 * d), topBarPadTBase, topBarPadH, topBarPadB);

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
                Toast.makeText(ctx, HerLang.tr("Тема: ", "Theme: ") + polarityLabel(next), Toast.LENGTH_SHORT).show();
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
            final int bodyPadH = Math.round(14 * d);
            final int bodyPadT = Math.round(4 * d);
            final int bodyPadBBase = Math.round(28 * d);
            body.setPadding(bodyPadH, bodyPadT, bodyPadH, bodyPadBBase);
            scroll.addView(body, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            contentFrame = new FrameLayout(ctx);
            contentFrame.addView(scroll, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            pinnedSearchBar = HerBentoHome.buildPinnedBottomSearch(ctx, theme, d, new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (suppressSearchWatcher) return;
                    searchQuery = s == null ? "" : s.toString();
                    if (currentPage == PAGE_HOME && homeDynamicHost != null) {
                        renderSearchResultsOrHome(homeDynamicHost);
                    }
                }
                @Override public void afterTextChanged(Editable s) {}
            });
            pinnedSearchInput = (EditText) pinnedSearchBar.getTag();
            FrameLayout.LayoutParams psLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(46 * d), Gravity.BOTTOM);
            psLp.leftMargin = Math.round(14 * d);
            psLp.rightMargin = Math.round(14 * d);
            psLp.bottomMargin = Math.round(12 * d);
            contentFrame.addView(pinnedSearchBar, psLp);

            if (Build.VERSION.SDK_INT >= 23) {
                scroll.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                    if (pinnedSearchBar != null && pinnedSearchBar.getVisibility() == View.VISIBLE
                            && HerMotion.enabled(ctx)) {
                        int dy = scrollY - oldScrollY;
                        if (dy > 14 && scrollY > Math.round(40 * d)) {
                            pinnedSearchBar.animate()
                                    .translationY(76f * d)
                                    .alpha(0f)
                                    .setDuration(200L)
                                    .start();
                        } else if (dy < -10 || scrollY <= Math.round(16 * d)) {
                            pinnedSearchBar.animate()
                                    .translationY(0f)
                                    .alpha(1f)
                                    .setDuration(240L)
                                    .start();
                        }
                    }
                    if (!theme.isMinimal() && topBar.getVisibility() == View.VISIBLE) {
                        float elev = Math.min(6f * d, Math.max(0f, scrollY * 0.04f));
                        topBar.setElevation(elev);
                    } else {
                        topBar.setElevation(0f);
                    }
                });
            }

            root.addView(contentFrame, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            if (Build.VERSION.SDK_INT >= 20) {
                root.setOnApplyWindowInsetsListener((v, insets) -> {
                    int topSys = insets.getSystemWindowInsetTop();
                    int botSys = insets.getSystemWindowInsetBottom();
                    if (Build.VERSION.SDK_INT >= 30) {
                        try {
                            android.graphics.Insets sb = insets.getInsets(android.view.WindowInsets.Type.statusBars());
                            android.graphics.Insets nb = insets.getInsets(
                                    android.view.WindowInsets.Type.navigationBars() | android.view.WindowInsets.Type.ime());
                            if (!embedded) topSys = Math.max(topSys, sb.top);
                            botSys = Math.max(botSys, nb.bottom);
                        } catch (Throwable t) {
                            HerLog.w("HerTokStudio", "read system bars insets failed", t);
                        }
                    }
                    lastTopSys = Math.max(0, topSys);
                    lastBotSys = Math.max(0, botSys);
                    applyInsetsAndChrome(bodyPadH, topBarPadH, topBarPadTBase, topBarPadB, bodyPadBBase);
                    return insets;
                });
            }

            buildSearchIndex();
            renderPage(PAGE_HOME, 0f);
        }

        private void applyInsetsAndChrome(
                int bodyPadH, int topBarPadH, int topBarPadTBase, int topBarPadB, int bodyPadBBase) {
            boolean bentoHome = (currentPage == PAGE_HOME && !theme.isMinimal());
            if (!embedded) {
                topBar.setPadding(Math.round(14 * d), topBarPadTBase + lastTopSys, topBarPadH, topBarPadB);
            }
            int topPad;
            if (bentoHome) {
                topPad = embedded ? Math.round(6 * d) : (lastTopSys + Math.round(6 * d));
            } else {
                topPad = (embedded && currentPage == PAGE_HOME) ? Math.round(14 * d) : Math.round(4 * d);
            }
            body.setPadding(bodyPadH, topPad, bodyPadH, bodyPadBBase + lastBotSys);
            if (pinnedSearchBar != null && pinnedSearchBar.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) pinnedSearchBar.getLayoutParams();
                lp.bottomMargin = Math.round(12 * d) + lastBotSys;
                pinnedSearchBar.setLayoutParams(lp);
            }
        }

        private boolean initialRevealDone = false;
        private boolean skipNextHomeWave = false;

        private void refreshPinnedSearchAppearance() {
            if (pinnedSearchBar == null) return;
            boolean show = (currentPage == PAGE_HOME && !theme.isMinimal() && !searchExpanded);
            pinnedSearchBar.setVisibility(show ? View.VISIBLE : View.GONE);
            if (!show) return;
            pinnedSearchBar.animate().cancel();
            pinnedSearchBar.setTranslationY(0f);
            pinnedSearchBar.setAlpha(1f);
            int bgCol = theme.isDark ? 0xE616191E : 0xEBFFFFFF;
            int strokeCol = theme.isDark ? 0x1EFFFFFF : 0x18000000;
            pinnedSearchBar.setBackground(HerMaxShapes.rounded(bgCol, strokeCol, Math.max(1f, 0.9f * d), 999f));
            if (pinnedSearchInput != null) {
                pinnedSearchInput.setHint(HerLang.tr("Поиск по разделам HerTok...", "Search HerTok settings..."));
                pinnedSearchInput.setHintTextColor(theme.isDark ? 0xFF8C929C : 0xFF7B828E);
                pinnedSearchInput.setTextColor(theme.isDark ? 0xFFF4F6F8 : 0xFF101614);
            }
        }

        private Drawable makeAmbientPageDrawable() {
            if (currentPage == PAGE_HOME && !theme.isMinimal()) {
                return HerBentoHome.makeHomeWallDrawable(theme, d);
            }
            int bg = theme.bgCanvas | 0xFF000000;
            if (theme.isMinimal() || "amoled".equals(HerTokConfig.getThemeMode())) {
                return new android.graphics.drawable.ColorDrawable(bg);
            }
            int accent = theme.primaryAccent;
            android.graphics.drawable.GradientDrawable warm = new android.graphics.drawable.GradientDrawable();
            warm.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
            warm.setColors(new int[]{
                    (accent & 0x00FFFFFF) | (theme.isDark ? 0x24000000 : 0x1A000000),
                    (accent & 0x00FFFFFF)
            });
            warm.setGradientCenter(0.92f, 0.06f);
            warm.setGradientRadius(Math.max(420f, 340f * d));
            android.graphics.drawable.GradientDrawable cool = new android.graphics.drawable.GradientDrawable();
            cool.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
            int sec = theme.secondarySoft;
            cool.setColors(new int[]{
                    (sec & 0x00FFFFFF) | (theme.isDark ? 0x18000000 : 0x12000000),
                    (sec & 0x00FFFFFF)
            });
            cool.setGradientCenter(0.06f, 0.78f);
            cool.setGradientRadius(Math.max(380f, 300f * d));
            return new android.graphics.drawable.LayerDrawable(new Drawable[]{
                    new android.graphics.drawable.ColorDrawable(bg), warm, cool
            });
        }

        private void applyRootBackground() {
            root.setBackground(makeAmbientPageDrawable());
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
            applyRootBackground();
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
            applyRootBackground();
            boolean bentoHome = (page == PAGE_HOME && !theme.isMinimal());
            topBar.setBackgroundColor(Color.TRANSPARENT);
            topBar.setVisibility((bentoHome || (embedded && page == PAGE_HOME)) ? View.GONE : View.VISIBLE);
            applyInsetsAndChrome(
                    Math.round(bentoHome ? 14 * d : 16 * d),
                    Math.round(16 * d),
                    embedded ? Math.round(6 * d) : Math.round(12 * d),
                    embedded ? Math.round(4 * d) : Math.round(8 * d),
                    Math.round(28 * d));
            refreshPinnedSearchAppearance();

            boolean showBack = !embedded || page != PAGE_HOME;
            backIcon.setVisibility(showBack ? View.VISIBLE : View.GONE);
            int backColor = theme.isIosGlass() ? theme.primaryAccent : theme.textPrimary;
            backIcon.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_BACK, backColor, false));
            backIcon.setBackground(HerMaxShapes.ripplePill(Color.TRANSPARENT, theme.ripple, 0, 0f));

            themeQuickBtn.setVisibility((page == PAGE_HOME && !embedded) ? View.VISIBLE : View.GONE);
            themeQuickBtn.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    theme.isDark ? HerMaxShapes.GlyphDrawable.ICON_SUN : HerMaxShapes.GlyphDrawable.ICON_MOON,
                    theme.primaryAccent, !theme.isMinimal()));
            float qRad = theme.isMinimal() ? 8 * d : 999f;
            int qBg = theme.isIosGlass() ? theme.surfaceCard : theme.surfaceElevated;
            float qStroke = theme.isMaterialYou() ? 0f : Math.max(1f, 0.8f * d);
            themeQuickBtn.setBackground(HerMaxShapes.rippleRounded(
                    qBg, theme.ripple, theme.strokeSubtle, qStroke, qRad));

            float homeTitleSp = embedded
                    ? 15f
                    : (theme.isMinimal() ? 22f : 27f);
            float subTitleSp = theme.isIosGlass() ? 19f : (theme.isMinimal() ? 19.5f : 21.5f);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, page == PAGE_HOME ? homeTitleSp : subTitleSp);
            titleTv.setTextColor((embedded && page == PAGE_HOME) ? theme.textSecondary : theme.textPrimary);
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
                    case PAGE_HISTORY: buildHistoryPage(); break;
                    case PAGE_PLUGINS: buildPluginsPage(); break;
                    case PAGE_HOME:
                    default: buildHomePage(); break;
                }
                boolean shouldWaveHome = (page == PAGE_HOME && homeDynamicHost != null && !theme.isMinimal() && !skipNextHomeWave);
                if (dir != 0f || !initialRevealDone) {
                    initialRevealDone = true;
                    if (shouldWaveHome) {
                        HerMotion.staggerBentoWave(homeDynamicHost);
                        if (pinnedSearchBar != null && pinnedSearchBar.getVisibility() == View.VISIBLE) {
                            HerMotion.rise(pinnedSearchBar);
                        }
                    } else {
                        HerMotion.staggerChildren(body);
                    }
                } else if (shouldWaveHome && homeDynamicHost.getChildCount() > 0) {
                    HerMotion.change(homeDynamicHost);
                }
                skipNextHomeWave = false;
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
                case PAGE_THEME:
                    t = HerLang.tr("Оформление и язык", "Appearance & Language");
                    s = HerLang.tr("Стили, цвета, язык и аватарки", "Styles, colors, language & avatars");
                    break;
                case PAGE_DOCK:
                    t = HerLang.tr("Панели и Liquid Glass", "Dock & Liquid Glass");
                    s = HerLang.tr("Нижняя капсула, оптика и кнопки видео", "Floating dock, glass optics & rail icons");
                    break;
                case PAGE_STREAKS:
                    t = HerLang.tr("Огоньки и стикеры", "Streaks & Stickers");
                    s = HerLang.tr("Расписание и автоотправка", "Scheduler & auto-extend");
                    break;
                case PAGE_PROFILE:
                    t = HerLang.tr("Профиль и значки", "Profile & Badges");
                    s = HerLang.tr("Значки HerTok, трек и форма аватара", "Badges, anthem & avatar shapes");
                    break;
                case PAGE_FEED:
                    t = HerLang.tr("Лента, AdBlock и загрузки", "Feed, AdBlock & Saving");
                    s = HerLang.tr("Без водяного знака, реклама и фильтры", "No watermark, ad filters & downloads");
                    break;
                case PAGE_PLAYER:
                    t = HerLang.tr("Плеер и подкаст", "Player & Podcast");
                    s = HerLang.tr("Фоновый звук, 120 Гц и скорость", "Background audio, 120 Hz & speed");
                    break;
                case PAGE_PRIVACY:
                    t = HerLang.tr("Приватность и чаты", "Privacy & Chats");
                    s = HerLang.tr("Невидимка, антиудаление и звонки", "Ghost mode, anti-delete & calls");
                    break;
                case PAGE_SYSTEM:
                    t = HerLang.tr("Регион и система", "Region & System");
                    s = HerLang.tr("Страна, котики, вход Google и сброс", "Region, cats, Google login & reset");
                    break;
                case PAGE_HISTORY:
                    t = HerLang.tr("История и статистика", "History & Screen Time");
                    s = HerLang.tr("Просмотренные ролики и время экрана", "Watch history & daily wellbeing stats");
                    break;
                case PAGE_PLUGINS:
                    t = HerLang.tr("Плагины HerTok", "HerTok Plugins");
                    s = HerLang.tr("Модули .htp, скрипты .htjs и каталог", ".htp modules, .htjs scripts & catalog");
                    break;
                case PAGE_HOME:
                default:
                    t = "HerTok";
                    s = "";
                    break;
            }
            titleTv.setText(t);
            subtitleTv.setText(s);
            subtitleTv.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);
        }

        // =====================================================================
        // PAGE 0: HOME (Clean 3-Style Hub: Material You / iOS 26 / Minimal)
        // =====================================================================

        private void buildHomePage() {
            final LinearLayout dynamicHost = new LinearLayout(ctx);
            dynamicHost.setOrientation(LinearLayout.VERTICAL);
            this.homeDynamicHost = dynamicHost;

            boolean searchingLegacy = searchExpanded;
            if (searchingLegacy) {
                LinearLayout searchBox = buildSearchBarView(
                        HerLang.tr("Поиск настроек и функций", "Search settings & features"),
                        searchQuery, q -> {
                            searchQuery = q;
                            renderSearchResultsOrHome(dynamicHost);
                        });
                EditText searchInput = (EditText) searchBox.getChildAt(1);
                searchBox.addView(makeCloseSearchIcon(() -> {
                    searchQuery = "";
                    searchExpanded = false;
                    renderPage(PAGE_HOME, 0f);
                }));
                LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                sLp.bottomMargin = Math.round(10 * d);
                body.addView(searchBox, sLp);
                if (searchQuery.isEmpty()) {
                    searchInput.requestFocus();
                    searchInput.post(() -> {
                        try {
                            android.view.inputmethod.InputMethodManager imm =
                                    (android.view.inputmethod.InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
                            if (imm != null) {
                                imm.showSoftInput(searchInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                            }
                        } catch (Throwable t) {
                            HerLog.w("HerTokStudio", "showSoftInput failed", t);
                        }
                    });
                }
            } else if (theme.isMinimal() && !searchQuery.isEmpty()) {
                LinearLayout searchBox = buildSearchBarView(
                        HerLang.tr("Поиск настроек и функций", "Search settings & features"),
                        searchQuery, q -> {
                            searchQuery = q;
                            renderSearchResultsOrHome(dynamicHost);
                        });
                LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                sLp.bottomMargin = Math.round(10 * d);
                body.addView(searchBox, sLp);
            }

            body.addView(dynamicHost, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            renderSearchResultsOrHome(dynamicHost);
        }

        private View buildLanguageQuickPill() {
            TextView tv = new TextView(ctx);
            tv.setText(HerTokConfig.isEnglishUi() ? "EN" : "RU");
            tv.setTextColor(theme.isIosGlass() ? theme.textPrimary : theme.onPrimaryContainer);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(Math.round(10 * d), 0, Math.round(10 * d), 0);
            float rad = theme.isMinimal() ? 8 * d : 999f;
            int bg = theme.isIosGlass() ? theme.surfaceCard : theme.surfaceElevated;
            float st = theme.isMinimal() ? Math.max(1f, 0.85f * d) : (theme.isIosGlass() ? Math.max(1f, 0.7f * d) : 0f);
            tv.setBackground(HerMaxShapes.rippleRounded(bg, theme.ripple, theme.strokeSubtle, st, rad));
            HerMotion.touch(tv);
            tv.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                String next = HerTokConfig.isEnglishUi() ? "ru" : "en";
                HerTokConfig.setString(HerTokConfig.KEY_APP_LANG, next);
                searchIndex.clear();
                buildSearchIndex();
                HerNavStyler.refreshActive();
                HerTopBarStyler.refreshActive();
                Toast.makeText(ctx, HerLang.tr("Язык: Русский", "Language: English"), Toast.LENGTH_SHORT).show();
                refreshThemeAndPage(true);
            });
            return tv;
        }

        private View buildThemeCycleButton(int btnSz) {
            ImageView modeBtn = new ImageView(ctx);
            int mp = Math.round(7.5f * d);
            modeBtn.setPadding(mp, mp, mp, mp);
            float rad = theme.isMinimal() ? 8 * d : 999f;
            int bg = theme.isIosGlass() ? theme.surfaceCard : theme.surfaceElevated;
            float st = theme.isMinimal() ? Math.max(1f, 0.85f * d) : (theme.isIosGlass() ? Math.max(1f, 0.7f * d) : 0f);
            modeBtn.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    theme.isDark ? HerMaxShapes.GlyphDrawable.ICON_SUN : HerMaxShapes.GlyphDrawable.ICON_MOON,
                    theme.primaryAccent, !theme.isMinimal()));
            modeBtn.setBackground(HerMaxShapes.rippleRounded(bg, theme.ripple, theme.strokeSubtle, st, rad));
            HerMotion.touch(modeBtn);
            modeBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                String cur = HerTokConfig.getThemeMode();
                String next = "dark".equals(cur) ? "amoled" : ("amoled".equals(cur) ? "light" : "dark");
                HerTokConfig.setString(HerTokConfig.KEY_THEME_MODE, next);
                Toast.makeText(ctx, HerLang.tr("Тема: ", "Theme: ") + polarityLabel(next), Toast.LENGTH_SHORT).show();
                refreshThemeAndPage(true);
            });
            return modeBtn;
        }

        private View makeCloseSearchIcon(Runnable onClose) {
            ImageView xBtn = new ImageView(ctx);
            int p = Math.round(6 * d);
            xBtn.setPadding(p, p, p, p);
            xBtn.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_CLOSE, theme.textSecondary, false));
            HerMotion.touch(xBtn);
            xBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                if (onClose != null) onClose.run();
            });
            return xBtn;
        }

        private void renderSearchResultsOrHome(LinearLayout dynamicHost) {
            dynamicHost.removeAllViews();
            String q = searchQuery.trim().toLowerCase(Locale.ROOT);
            if (!q.isEmpty()) {
                List<SearchEntry> hits = new ArrayList<>();
                for (SearchEntry e : searchIndex) {
                    if (e.haystack.contains(q)) hits.add(e);
                }
                if (hits.isEmpty()) {
                    addInfoCard(dynamicHost,
                            HerLang.tr("Ничего не найдено", "No results"),
                            HerLang.tr("Попробуй: реклама, adblock, стекло, 120 гц, регион, лс",
                                    "Try: adblock, liquid glass, 120 hz, region, dm, podcast"));
                } else {
                    for (int i = 0; i < hits.size(); i++) {
                        SearchEntry e = hits.get(i);
                        int pos = groupPos(i, hits.size());
                        addNavRow(dynamicHost, pos, e.icon, theme.catBg(e.catIdx), theme.catFg(e.catIdx),
                                e.title, e.subtitle, () -> {
                                    if (e.directAction != null) {
                                        searchQuery = "";
                                        searchExpanded = false;
                                        if (pinnedSearchInput != null) {
                                            suppressSearchWatcher = true;
                                            pinnedSearchInput.setText("");
                                            suppressSearchWatcher = false;
                                        }
                                        renderPage(PAGE_HOME, 0f);
                                        e.directAction.run();
                                    } else {
                                        renderPage(e.page, 1f);
                                    }
                                });
                    }
                }
                if (!theme.isMinimal()) {
                    View sp = new View(ctx);
                    dynamicHost.addView(sp, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Math.round(68 * d)));
                }
                return;
            }

            if (!theme.isMinimal()) {
                HerBentoHome.buildHome(ctx, dynamicHost, theme, d, embedded, new HerBentoHome.HostCallbacks() {
                    @Override public void openPage(int page) { renderPage(page, 1f); }
                    @Override public void openCatsSheet() { showCatsControlSheet(); }
                    @Override public void openWatchLater() {
                        Activity a = activity != null ? activity : unwrapActivity(ctx);
                        if (a != null) HerWatchLater.showSheet(a);
                    }
                    @Override public void openDmFeed() {
                        Activity a = activity != null ? activity : unwrapActivity(ctx);
                        if (a != null) HerDmFeed.showSheet(a);
                    }
                    @Override public void openMusicHub() {
                        Activity a = activity != null ? activity : unwrapActivity(ctx);
                        if (a != null) HerMusicHub.showMusicHubSheet(a);
                    }
                    @Override public void toggleLanguage() {
                        String next = HerTokConfig.isEnglishUi() ? "ru" : "en";
                        HerTokConfig.setString(HerTokConfig.KEY_APP_LANG, next);
                        searchIndex.clear();
                        buildSearchIndex();
                        HerNavStyler.refreshActive();
                        HerTopBarStyler.refreshActive();
                        refreshThemeAndPage(true);
                    }
                    @Override public void toggleGlassBento() {
                        String next = theme.isIosGlass() ? "material_you" : "ios_glass";
                        HerTokConfig.applyUiStylePreset(next);
                        refreshThemeAndPage(true);
                    }
                    @Override public void applyBentoPalette(String paletteId) {
                        HerTokConfig.setBentoPalette(paletteId);
                        refreshThemeAndPage(true);
                    }
                    @Override public void restartApp() { StudioHost.this.restartApp(); }
                    @Override public void rebuildHomeNow() {
                        skipNextHomeWave = true;
                        renderPage(PAGE_HOME, 0f);
                    }
                });
                return;
            }

            // Minimal mode keeps the streamlined text-first layout
            dynamicHost.addView(buildCompactLivePreviewCard(true));

            // 2. Three-way UI Style Switcher (Material You | iOS 26 | Минимал)
            addSpacer(dynamicHost, 8);
            String[] styleKeys = {"material_you", "ios_glass", "minimal"};
            String[] styleLabels = {"Material You", "iOS 26", HerLang.tr("Минимал", "Minimal")};
            dynamicHost.addView(buildSegmentedPills(styleKeys, styleLabels, HerTokConfig.getUiStyle(), key -> {
                HerTokConfig.applyUiStylePreset(key);
                refreshThemeAndPage(true);
            }));

            // 3. Style-Distinct Quick Controls & 3-Chip Media Dock (Zero mid-word truncation!)
            if (theme.isMaterialYou()) {
                addSpacer(dynamicHost, 10);
                dynamicHost.addView(buildMaterialQuickSwitchGrid());
                addSpacer(dynamicHost, 8);
                dynamicHost.addView(buildMediaLaunchStrip());
            } else if (theme.isIosGlass()) {
                addSpacer(dynamicHost, 10);
                dynamicHost.addView(buildMediaLaunchStrip());
                addSectionHeader(dynamicHost, HerLang.tr("Быстрые переключатели", "Quick toggles"));
                addToggleRow(dynamicHost, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_SHIELD,
                        theme.catBg(6), theme.catFg(6),
                        "AdBlock", null,
                        HerTokConfig.isAdBlockEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_AD_BLOCK, v));
                addToggleRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                        theme.catBg(3), theme.catFg(3),
                        HerLang.tr("Без знака (HD)", "No Watermark (HD)"), null,
                        HerTokConfig.isWatermarkFree(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WATERMARK_FREE, v));
                addToggleRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_BOLT,
                        theme.catBg(5), theme.catFg(5),
                        HerLang.tr("Плавность 120 Гц", "Lock 120 Hz"), null,
                        HerTokConfig.isLockHighHz(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_LOCK_HIGH_HZ, v));
                addToggleRow(dynamicHost, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_VOLUME,
                        theme.catBg(1), theme.catFg(1),
                        HerLang.tr("Фоновый звук", "Background Audio"), null,
                        HerTokConfig.isBgAudioEnabled(), v -> {
                            HerTokConfig.setBoolean(HerTokConfig.KEY_BG_AUDIO, v);
                            if (!v) HerBackgroundAudio.stop(ctx);
                        });
            } else {
                // Minimal
                addSpacer(dynamicHost, 8);
                dynamicHost.addView(buildMediaLaunchStrip());
                addSectionHeader(dynamicHost, HerLang.tr("Быстро", "Quick"));
                addToggleRow(dynamicHost, HerMaxShapes.POS_TOP, "AdBlock", null,
                        HerTokConfig.isAdBlockEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_AD_BLOCK, v));
                addToggleRow(dynamicHost, HerMaxShapes.POS_MID, HerLang.tr("Без водяного знака", "No Watermark"), null,
                        HerTokConfig.isWatermarkFree(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WATERMARK_FREE, v));
                addToggleRow(dynamicHost, HerMaxShapes.POS_MID, HerLang.tr("120 Гц в TikTok", "Lock 120 Hz"), null,
                        HerTokConfig.isLockHighHz(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_LOCK_HIGH_HZ, v));
                addToggleRow(dynamicHost, HerMaxShapes.POS_BOT, HerLang.tr("Фоновый звук", "Background Audio"), null,
                        HerTokConfig.isBgAudioEnabled(), v -> {
                            HerTokConfig.setBoolean(HerTokConfig.KEY_BG_AUDIO, v);
                            if (!v) HerBackgroundAudio.stop(ctx);
                        });
            }

            // 4. Clean 3-Group Navigation (Calm hierarchy, single-line rows, subtle right badges)
            addSectionHeader(dynamicHost, HerLang.tr("Внешний вид", "Appearance"));
            addNavRow(dynamicHost, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_PALETTE,
                    theme.catBg(1), theme.catFg(1),
                    HerLang.tr("Оформление и язык", "Theme & Language"),
                    null,
                    polarityLabel(HerTokConfig.getThemeMode()),
                    () -> renderPage(PAGE_THEME, 1f));
            addNavRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_DOCK,
                    theme.catBg(2), theme.catFg(2),
                    HerLang.tr("Панели и Liquid Glass", "Dock & Liquid Glass"),
                    null,
                    dockModeLabel(HerTokConfig.getDesignMode()),
                    () -> renderPage(PAGE_DOCK, 1f));
            addNavRow(dynamicHost, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_BADGE,
                    theme.catBg(0), theme.catFg(0),
                    HerLang.tr("Профиль и значки", "Profile & Badges"),
                    null,
                    HerTokConfig.isBadgesEnabled() ? HerLang.tr("Значки", "Badges") : null,
                    () -> renderPage(PAGE_PROFILE, 1f));

            addSectionHeader(dynamicHost, HerLang.tr("TikTok и медиа", "TikTok & Media"));
            addNavRow(dynamicHost, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                    theme.catBg(3), theme.catFg(3),
                    HerLang.tr("Лента, AdBlock и загрузки", "Feed, Ads & Saving"),
                    null,
                    HerTokConfig.isAdBlockEnabled() ? "AdBlock" : null,
                    () -> renderPage(PAGE_FEED, 1f));
            addNavRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_PLAY,
                    theme.catBg(4), theme.catFg(4),
                    HerLang.tr("Плеер, подкаст и жесты", "Player, Audio & Gestures"),
                    null,
                    HerTokConfig.isBgAudioEnabled()
                            ? HerLang.tr("Подкаст", "Podcast")
                            : (HerTokConfig.isLockHighHz() ? "120 Hz" : null),
                    () -> renderPage(PAGE_PLAYER, 1f));
            boolean ghostAny = HerTokConfig.isGhostRead() || HerTokConfig.isGhostTyping()
                    || HerTokConfig.isGhostStory() || HerTokConfig.isGhostProfile();
            addNavRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_SHIELD,
                    theme.catBg(6), theme.catFg(6),
                    HerLang.tr("Приватность и чаты", "Privacy & Chats"),
                    null,
                    ghostAny ? HerLang.tr("Невидимка", "Ghost") : null,
                    () -> renderPage(PAGE_PRIVACY, 1f));
            addNavRow(dynamicHost, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_FIRE,
                    theme.catBg(5), theme.catFg(5),
                    HerLang.tr("Огоньки и стикеры", "Streaks & Stickers"),
                    null,
                    HerTokConfig.isStreakSchedEnabled() ? HerTokConfig.formatStreakSchedTime() : null,
                    () -> renderPage(PAGE_STREAKS, 1f));

            addSectionHeader(dynamicHost, HerLang.tr("Система", "System"));
            int histCnt = HerTokHistory.count();
            int todayMin = HerTokWellbeing.getTodayMinutes(ctx);
            String histBadge = todayMin > 0
                    ? HerTokWellbeing.formatMinutesLabel(todayMin)
                    : (histCnt > 0 ? String.valueOf(histCnt) : null);
            addNavRow(dynamicHost, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_HISTORY,
                    theme.catBg(5), theme.catFg(5),
                    HerLang.tr("История и экранное время", "History & Screen Time"),
                    null,
                    histBadge,
                    () -> renderPage(PAGE_HISTORY, 1f));
            int pActive = HerPluginManager.activeCount();
            int pTotal = HerPluginManager.listAll().size();
            addNavRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_CODE,
                    theme.catBg(0), theme.catFg(0),
                    HerLang.tr("Плагины и .htjs", "Plugins & .htjs"),
                    null,
                    pActive + " / " + pTotal,
                    () -> renderPage(PAGE_PLUGINS, 1f));
            addMascotNavRow(dynamicHost, HerMaxShapes.POS_MID,
                    HerLang.tr("Котики Her", "Her Cats"),
                    null,
                    HerTokConfig.isCatsEnabled()
                            ? (HerTokConfig.getCatsCount() + "x")
                            : HerLang.tr("Выкл", "Off"),
                    this::showCatsControlSheet);
            addNavRow(dynamicHost, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_GLOBE,
                    theme.catBg(3), theme.catFg(3),
                    HerLang.tr("Регион и система", "Region & System"),
                    null,
                    HerTokConfig.isRegionEnabled()
                            ? HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT)
                            : HerLang.tr("Выкл", "Off"),
                    () -> renderPage(PAGE_SYSTEM, 1f));

            if (HerTokConfig.isPendingRestart()) {
                addSpacer(dynamicHost, 12);
                addActionButton(dynamicHost, HerLang.tr("Перезапустить TikTok", "Restart TikTok"), true, this::restartApp);
            }
        }

        private View buildMaterialQuickSwitchGrid() {
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);

            LinearLayout r1 = new LinearLayout(ctx);
            r1.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            l1.rightMargin = Math.round(8 * d);
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            r1.addView(makeM3QuickSwitchPill(
                    HerMaxShapes.GlyphDrawable.ICON_SHIELD,
                    "AdBlock",
                    HerTokConfig.isAdBlockEnabled(),
                    val -> HerTokConfig.setBoolean(HerTokConfig.KEY_AD_BLOCK, val)), l1);
            r1.addView(makeM3QuickSwitchPill(
                    HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                    HerLang.tr("Без знака", "No Watermark"),
                    HerTokConfig.isWatermarkFree(),
                    val -> HerTokConfig.setBoolean(HerTokConfig.KEY_WATERMARK_FREE, val)), l2);

            LinearLayout r2 = new LinearLayout(ctx);
            r2.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            r2Lp.topMargin = Math.round(8 * d);
            r2.addView(makeM3QuickSwitchPill(
                    HerMaxShapes.GlyphDrawable.ICON_BOLT,
                    HerLang.tr("120 Гц", "120 Hz Lock"),
                    HerTokConfig.isLockHighHz(),
                    val -> HerTokConfig.setBoolean(HerTokConfig.KEY_LOCK_HIGH_HZ, val)),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ((LinearLayout.LayoutParams) r2.getChildAt(0).getLayoutParams()).rightMargin = Math.round(8 * d);
            r2.addView(makeM3QuickSwitchPill(
                    HerMaxShapes.GlyphDrawable.ICON_VOLUME,
                    HerLang.tr("Фон-звук", "Audio Mode"),
                    HerTokConfig.isBgAudioEnabled(),
                    val -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_BG_AUDIO, val);
                        if (!val) HerBackgroundAudio.stop(ctx);
                    }),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            col.addView(r1);
            col.addView(r2, r2Lp);
            return col;
        }

        private View makeM3QuickSwitchPill(int iconType, String label, boolean initial, BoolConsumer onToggle) {
            final boolean[] state = new boolean[]{initial};
            final LinearLayout tile = new LinearLayout(ctx);
            tile.setOrientation(LinearLayout.HORIZONTAL);
            tile.setGravity(Gravity.CENTER_VERTICAL);
            tile.setMinimumHeight(Math.round(54 * d));
            tile.setPadding(Math.round(13 * d), Math.round(11 * d), Math.round(13 * d), Math.round(11 * d));

            final ImageView ico = new ImageView(ctx);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(19 * d), Math.round(19 * d));
            ilp.rightMargin = Math.round(9 * d);
            tile.addView(ico, ilp);

            final TextView tv = new TextView(ctx);
            tv.setText(label);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tv.setMaxLines(2);
            tile.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final ImageView statusDot = new ImageView(ctx);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Math.round(14 * d), Math.round(14 * d));
            slp.leftMargin = Math.round(4 * d);
            tile.addView(statusDot, slp);

            Runnable applyVisual = () -> {
                boolean on = state[0];
                int bg = on ? theme.primaryContainer : theme.surfaceCard;
                int fg = on ? theme.onPrimaryContainer : theme.textPrimary;
                int icoCol = on ? theme.primaryAccent : theme.textSecondary;
                tile.setBackground(HerMaxShapes.rippleRounded(bg, theme.ripple, 0, 0f, 20 * d));
                ico.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, icoCol, on));
                tv.setTextColor(fg);
                if (on) {
                    statusDot.setVisibility(View.VISIBLE);
                    statusDot.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                            HerMaxShapes.GlyphDrawable.ICON_CHECK, theme.primaryAccent, true));
                } else {
                    statusDot.setVisibility(View.GONE);
                }
            };
            applyVisual.run();
            HerMotion.touch(tile);
            tile.setOnClickListener(v -> {
                state[0] = !state[0];
                HerMotion.hapticTick(v);
                HerMotion.selectBounce(tile);
                applyVisual.run();
                if (onToggle != null) onToggle.accept(state[0]);
            });
            return tile;
        }

        private View buildMediaLaunchStrip() {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);

            int dmCnt = HerDmFeed.count();
            int wlCnt = HerWatchLater.count();
            int musCnt = HerMusicHub.count();

            View c1 = makeQuickPillTile(
                    HerMaxShapes.GlyphDrawable.ICON_INBOX,
                    dmCnt > 0 ? (HerLang.tr("ЛС ", "DMs ") + dmCnt) : HerLang.tr("ЛС", "DMs"),
                    dmCnt > 0,
                    () -> {
                        Activity a = activity != null ? activity : unwrapActivity(ctx);
                        if (a != null) HerDmFeed.showSheet(a);
                    });
            View c2 = makeQuickPillTile(
                    HerMaxShapes.GlyphDrawable.ICON_CLOCK,
                    wlCnt > 0 ? (HerLang.tr("Позже ", "Later ") + wlCnt) : HerLang.tr("Позже", "Later"),
                    wlCnt > 0,
                    () -> {
                        Activity a = activity != null ? activity : unwrapActivity(ctx);
                        if (a != null) HerWatchLater.showSheet(a);
                    });
            View c3 = makeQuickPillTile(
                    HerMaxShapes.GlyphDrawable.ICON_MUSIC,
                    musCnt > 0 ? (HerLang.tr("Звук ", "Audio ") + musCnt) : HerLang.tr("Звук", "Music"),
                    false,
                    () -> {
                        Activity a = activity != null ? activity : unwrapActivity(ctx);
                        if (a != null) HerMusicHub.showMusicHubSheet(a);
                    });

            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, Math.round(42 * d), 1f);
            l1.rightMargin = Math.round(7 * d);
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, Math.round(42 * d), 1f);
            l2.rightMargin = Math.round(7 * d);
            LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(0, Math.round(42 * d), 1f);
            row.addView(c1, l1);
            row.addView(c2, l2);
            row.addView(c3, l3);
            return row;
        }

        private View makeQuickPillTile(int iconType, String label, boolean active, Runnable onTap) {
            LinearLayout pill = new LinearLayout(ctx);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(Math.round(8 * d), Math.round(6 * d), Math.round(8 * d), Math.round(6 * d));
            if (theme.isIosGlass()) {
                pill.setBackground(HerMaxShapes.iosGlassCorners(
                        active ? theme.primaryContainer : theme.surfaceCard,
                        theme.strokeSubtle, theme.isDark, d, 14 * d, 14 * d, 14 * d, 14 * d));
            } else if (theme.isMinimal()) {
                pill.setBackground(HerMaxShapes.rippleRounded(
                        active ? theme.primaryContainer : theme.surfaceCard,
                        theme.ripple, theme.strokeSubtle, Math.max(1f, 0.85f * d), 10 * d));
            } else {
                pill.setBackground(HerMaxShapes.rippleRounded(
                        active ? theme.primaryContainer : theme.surfaceCard,
                        theme.ripple, 0, 0f, 16 * d));
            }
            int fg = active ? theme.onPrimaryContainer : theme.textPrimary;

            ImageView iv = new ImageView(ctx);
            iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    iconType, active ? theme.primaryAccent : theme.textSecondary, active));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(15 * d), Math.round(15 * d));
            ilp.rightMargin = Math.round(5 * d);
            pill.addView(iv, ilp);

            TextView tv = new TextView(ctx);
            tv.setText(label);
            tv.setTextColor(fg);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tv.setSingleLine(true);
            pill.addView(tv);

            HerMotion.touch(pill);
            pill.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerMotion.selectBounce(pill);
                if (onTap != null) onTap.run();
            });
            return pill;
        }

        private LinearLayout buildSearchBarView(String hint, String initialText, StringConsumer onText) {
            LinearLayout searchBox = new LinearLayout(ctx);
            searchBox.setOrientation(LinearLayout.HORIZONTAL);
            searchBox.setGravity(Gravity.CENTER_VERTICAL);
            float rad = theme.isMinimal() ? 10 * d : (theme.isIosGlass() ? 12 * d : 999f);
            if (theme.isIosGlass()) {
                searchBox.setBackground(HerMaxShapes.iosGlassCorners(
                        theme.surfaceCard, theme.strokeSubtle, theme.isDark, d, rad, rad, rad, rad));
            } else {
                int bg = theme.isMinimal() ? theme.bgCanvas : theme.surfaceCard;
                float strokeW = theme.isMinimal() ? Math.max(1f, 0.85f * d) : 0f;
                searchBox.setBackground(HerMaxShapes.rounded(bg, theme.strokeSubtle, strokeW, rad));
            }
            int padV = theme.isIosGlass() ? Math.round(1.5f * d) : Math.round(3 * d);
            searchBox.setPadding(Math.round(14 * d), padV, Math.round(12 * d), padV);

            ImageView sIco = new ImageView(ctx);
            sIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_SEARCH, theme.textSecondary, false));
            int icoSz = Math.round((theme.isIosGlass() ? 16.5f : 19f) * d);
            searchBox.addView(sIco, new LinearLayout.LayoutParams(icoSz, icoSz));

            EditText searchInput = new EditText(ctx);
            searchInput.setHint(theme.isIosGlass()
                    ? HerLang.tr("Поиск", "Search")
                    : hint);
            searchInput.setHintTextColor(theme.textSecondary);
            searchInput.setTextColor(theme.textPrimary);
            searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, theme.isIosGlass() ? 15f : 14.5f);
            searchInput.setBackground(null);
            searchInput.setSingleLine(true);
            searchInput.setText(initialText);
            int edPadV = theme.isIosGlass() ? Math.round(7.5f * d) : Math.round(10 * d);
            searchInput.setPadding(Math.round(9 * d), edPadV, Math.round(8 * d), edPadV);
            searchBox.addView(searchInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (onText != null) {
                searchInput.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                        onText.accept(s == null ? "" : s.toString());
                    }
                    @Override public void afterTextChanged(Editable s) {}
                });
            }
            return searchBox;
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
        // Clean Profile Banner Card (Zero Clipped Chips, Zero Nested Dock!)
        // =====================================================================

        private View buildCompactLivePreviewCard(boolean clickableToProfile) {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            float cardRad = HerMaxShapes.styleCardRadiusPx(theme, d);
            if (theme.isMaterialYou()) {
                card.setBackground(HerMaxShapes.herStoreHeroDrawable(
                        ctx, theme.surfaceCard, theme.primaryAccent, theme.secondaryContainer, 0, cardRad));
            } else if (theme.isIosGlass()) {
                card.setBackground(HerMaxShapes.styleGroupItem(theme, HerMaxShapes.POS_SINGLE, d));
            } else {
                card.setBackground(HerMaxShapes.rounded(
                        theme.surfaceCard, theme.strokeSubtle, Math.max(1f, 0.85f * d), cardRad));
            }
            card.setPadding(Math.round(15 * d), Math.round(13 * d), Math.round(14 * d), Math.round(13 * d));
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.bottomMargin = Math.round(4 * d);
            card.setLayoutParams(cLp);

            if (clickableToProfile && !theme.isIosGlass()) {
                LinearLayout heroTopRow = new LinearLayout(ctx);
                heroTopRow.setOrientation(LinearLayout.HORIZONTAL);
                heroTopRow.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams htLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                htLp.bottomMargin = Math.round(10 * d);

                TextView verPill = new TextView(ctx);
                verPill.setText("HerTok v" + HerTokUpdater.CURRENT_VERSION);
                verPill.setTextColor(theme.textSecondary);
                verPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                verPill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                heroTopRow.addView(verPill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                int btnSz = Math.round(30 * d);
                View langBtn = buildLanguageQuickPill();
                LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, btnSz);
                lbLp.rightMargin = Math.round(6 * d);
                heroTopRow.addView(langBtn, lbLp);

                View themeBtn = buildThemeCycleButton(btnSz);
                LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(btnSz, btnSz);
                tbLp.rightMargin = Math.round(6 * d);
                heroTopRow.addView(themeBtn, tbLp);

                ImageView searchBtn = new ImageView(ctx);
                int sp = Math.round(7.5f * d);
                searchBtn.setPadding(sp, sp, sp, sp);
                float srRad = theme.isMinimal() ? 8 * d : 999f;
                float srSt = theme.isMinimal() ? Math.max(1f, 0.85f * d) : 0f;
                searchBtn.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_SEARCH, theme.textPrimary, false));
                searchBtn.setBackground(HerMaxShapes.rippleRounded(
                        theme.surfaceElevated, theme.ripple, theme.strokeSubtle, srSt, srRad));
                HerMotion.touch(searchBtn);
                searchBtn.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    searchExpanded = true;
                    renderPage(PAGE_HOME, 0f);
                });
                heroTopRow.addView(searchBtn, new LinearLayout.LayoutParams(btnSz, btnSz));
                card.addView(heroTopRow, htLp);
            }

            LinearLayout top = new LinearLayout(ctx);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            HerAvatarShapes.ShapedAvatarView av = new HerAvatarShapes.ShapedAvatarView(ctx);
            av.setShape(HerTokConfig.getAvatarShape());
            av.setFillColor(theme.isIosGlass() ? theme.primaryAccent : theme.primaryContainer);
            av.setLetterColor(theme.isIosGlass() ? 0xFFFFFFFF : theme.onPrimaryContainer);
            final String handle = HerTokConfig.getCurHandle();
            final String uid = HerTokConfig.getCurUid();
            av.setInitials(handle.isEmpty() ? "H" : handle.substring(0, 1).toUpperCase(Locale.ROOT));
            Bitmap cachedAv = HerNavStyler.getCachedProfileAvatar();
            if (cachedAv != null && !cachedAv.isRecycled()) {
                av.setBitmap(cachedAv);
            } else {
                HerTokStreaks.loadAvatarBitmapAsync(HerTokConfig.getCurAvatar(), av);
            }
            int avSz = Math.round((theme.isIosGlass() ? 50 : (theme.isMinimal() ? 42 : 46)) * d);
            top.addView(av, new LinearLayout.LayoutParams(avSz, avSz));

            LinearLayout meta = new LinearLayout(ctx);
            meta.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            mLp.leftMargin = Math.round(13 * d);
            mLp.rightMargin = Math.round(8 * d);

            TextView name = new TextView(ctx);
            String rawHandleLabel = handle.isEmpty() ? HerLang.tr("Аккаунт TikTok", "TikTok Account") : ("@" + handle);
            name.setText(handle.isEmpty() ? rawHandleLabel : HerTokBadges.processText(name, rawHandleLabel));
            name.setTextColor(theme.textPrimary);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, theme.isIosGlass() ? 17.5f : 16.5f);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            meta.addView(name);

            String regPart = HerTokConfig.isRegionEnabled()
                    ? (HerLang.tr("Регион ", "Region ") + HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT))
                    : HerLang.tr("Оригинал SIM", "Stock SIM");
            TextView detail = new TextView(ctx);
            detail.setText(regPart + " · v" + HerTokUpdater.CURRENT_VERSION);
            detail.setTextColor(theme.textSecondary);
            detail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
            detail.setSingleLine(true);
            detail.setEllipsize(TextUtils.TruncateAt.END);
            detail.setPadding(0, Math.round(2 * d), 0, 0);
            meta.addView(detail);
            top.addView(meta, mLp);

            if (!handle.isEmpty() || !uid.isEmpty()) {
                ImageView copyBtn = new ImageView(ctx);
                int pad = Math.round(7 * d);
                copyBtn.setPadding(pad, pad, pad, pad);
                copyBtn.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_COPY, theme.textSecondary, false));
                float cpRad = theme.isMinimal() ? 7 * d : 999f;
                int cpBg = theme.isIosGlass() ? Color.TRANSPARENT : theme.surfaceElevated;
                float cpStroke = theme.isMinimal() ? Math.max(1f, 0.8f * d) : 0f;
                copyBtn.setBackground(HerMaxShapes.rippleRounded(
                        cpBg, theme.ripple, theme.strokeSubtle, cpStroke, cpRad));
                HerMotion.touch(copyBtn);
                copyBtn.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    String copyVal = !handle.isEmpty()
                            ? ("@" + handle + (!uid.isEmpty() ? (" (UID: " + uid + ")") : ""))
                            : uid;
                    copyToClipboard("hertok_account", copyVal,
                            HerLang.tr("Скопировано: ", "Copied: ") + (!handle.isEmpty() ? "@" + handle : uid));
                });
                LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(Math.round(32 * d), Math.round(32 * d));
                cpLp.rightMargin = Math.round(4 * d);
                top.addView(copyBtn, cpLp);
            }

            ImageView chev = new ImageView(ctx);
            chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_CHEVRON, theme.textSecondary, false));
            top.addView(chev, new LinearLayout.LayoutParams(Math.round(14 * d), Math.round(14 * d)));
            card.addView(top);

            if (clickableToProfile) {
                top.setOnClickListener(v -> {
                    HerMotion.selectBounce(av);
                    renderPage(PAGE_PROFILE, 1f);
                });
            }
            return card;
        }

        // =====================================================================
        // PAGE 1: MATERIAL YOU 3 ALL COLORS + LIVE PREVIEW + AVATAR SHAPES
        // =====================================================================

        private void buildThemeAndAvatarsPage() {
            // 1. Clean Profile Preview Card
            final FrameLayout previewHolder = new FrameLayout(ctx);
            previewHolder.addView(buildCompactLivePreviewCard(false));
            body.addView(previewHolder);

            // 2. Three UI Styles Switcher: Pastel Bento | Liquid Glass | Minimal
            addSectionHeader(body, HerLang.tr("Стиль интерфейса", "Interface style"));
            String[] styleKeys = {"material_you", "ios_glass", "minimal"};
            String[] styleLabels = {"Pastel Bento", "Liquid Glass", HerLang.tr("Минимал", "Minimal")};
            body.addView(buildSegmentedPills(styleKeys, styleLabels, HerTokConfig.getUiStyle(), key -> {
                HerTokConfig.applyUiStylePreset(key);
                refreshThemeAndPage(true);
            }));

            // 2.2 Pastel Bento Card Palettes (Mint + Sand / Lagoon / Peach)
            addSectionHeader(body, HerLang.tr("Палитра Bento", "Bento palette"));
            String[] bentoKeys = {"mint", "lagoon", "peach"};
            String[] bentoLabels = {"Mint + Sand", "Lagoon", "Peach"};
            body.addView(buildSegmentedPills(bentoKeys, bentoLabels, HerTokConfig.getBentoPalette(), key -> {
                HerTokConfig.setBentoPalette(key);
                refreshThemeAndPage(true);
            }));

            // 2.5 Language Switcher: Auto | Русский | English
            addSectionHeader(body, HerLang.tr("Язык / Language", "Language / Язык"));
            String[] langKeys = {"auto", "ru", "en"};
            String[] langLabels = {HerLang.tr("Авто", "Auto"), "Русский", "English"};
            body.addView(buildSegmentedPills(langKeys, langLabels, HerTokConfig.getAppLang(), key -> {
                HerTokConfig.setString(HerTokConfig.KEY_APP_LANG, key);
                searchIndex.clear();
                buildSearchIndex();
                HerNavStyler.refreshActive();
                HerTopBarStyler.refreshActive();
                refreshThemeAndPage(true);
            }));

            // 3. Polarity Segmented Pill: Светлая | Тёмная | AMOLED | Авто
            addSectionHeader(body, HerLang.tr("Режим темы", "Theme mode"));
            String[] modeKeys = {"light", "dark", "amoled", "auto"};
            String[] modeLabels = {
                    HerLang.tr("Светлая", "Light"),
                    HerLang.tr("Тёмная", "Dark"),
                    "AMOLED",
                    HerLang.tr("Авто", "Auto")
            };
            body.addView(buildSegmentedPills(modeKeys, modeLabels, HerTokConfig.getThemeMode(), key -> {
                HerTokConfig.setString(HerTokConfig.KEY_THEME_MODE, key);
                refreshThemeAndPage(true);
            }));

            // 4. Curated Palettes
            addSectionHeader(body, HerLang.tr("Цветовые палитры", "Color palettes"));
            LinearLayout palCard = new LinearLayout(ctx);
            palCard.setOrientation(LinearLayout.VERTICAL);
            palCard.setBackground(makeStyledCardDrawable());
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
                float rRad = theme.isMinimal() ? 10 * d : (theme.isIosGlass() ? 14 * d : outerSz * 0.5f);
                ring.setBackground(HerMaxShapes.rounded(
                        active ? theme.primaryContainer : theme.surfaceElevated,
                        active ? theme.primaryAccent : (theme.isMinimal() ? theme.strokeSubtle : 0),
                        active ? 2.2f * d : (theme.isMinimal() ? Math.max(1f, 0.8f * d) : 0f), rRad));

                View dot = new View(ctx);
                int dotSz = Math.round(34 * d);
                dot.setBackground(theme.isIosGlass()
                        ? HerMaxShapes.iosTileDrawable(swCol)
                        : HerMaxShapes.rounded(swCol, 0, 0f, theme.isMinimal() ? 8 * d : 999f));
                ring.addView(dot, new FrameLayout.LayoutParams(dotSz, dotSz, Gravity.CENTER));

                if (active) {
                    ImageView chk = new ImageView(ctx);
                    chk.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHECK,
                            HerTokTheme.luminance(swCol) > 0.52f ? 0xFF14161A : 0xFFFFFFFF, false));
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
            specTitle.setText(HerLang.tr("Любой цвет спектра", "Custom spectrum color"));
            specTitle.setTextColor(theme.textPrimary);
            specTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            specTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            specTitle.setPadding(Math.round(4 * d), Math.round(14 * d), 0, Math.round(4 * d));
            palCard.addView(specTitle);

            TextView specSub = new TextView(ctx);
            specSub.setText(HerLang.tr(
                    "Потяни ползунок оттенка и насыщенности — вся палитра перестроится в реальном времени",
                    "Drag hue & saturation sliders to rebuild the palette live"));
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
            TextView applyColorBtn = HerMaxSheet.makePillBtn(ctx, theme, HerLang.tr("Применить цвет", "Apply color"), 1, v -> {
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

            // 5. Approved 8 App Icon Varieties Picker
            addSectionHeader(body, HerLang.tr("Иконка приложения", "App icon"));
            body.addView(HerPluginsHubView.buildAppIconVarietiesCard(ctx, theme, () -> refreshThemeAndPage(true)));

            // 5.2 Custom .htui Style Packs
            addSectionHeader(body, HerLang.tr("Пакеты стилей (.htui)", "Style packs (.htui)"));
            body.addView(HerPluginsHubView.buildStylePacksCard(ctx, theme, makePluginsHostActions()));

            // 5.5 Avatar Shapes Picker
            addSectionHeader(body, HerLang.tr("Форма аватарок", "Avatar shape"));
            body.addView(buildAvatarShapePickerCard(() -> {
                previewHolder.removeAllViews();
                previewHolder.addView(buildCompactLivePreviewCard(false));
                HerMotion.selectBounce(previewHolder);
            }));

            // 5.7 TikTok Loading Style Picker
            addSectionHeader(body, HerLang.tr("Стиль загрузки TikTok", "TikTok loading style"));
            body.addView(buildLoadingStylePickerCard());

            // 6. Additional Theme Tweaks
            addSectionHeader(body, HerLang.tr("Детали оформления", "Appearance details"));
            addToggleRow(body, HerMaxShapes.POS_TOP,
                    HerLang.tr("Акцентный цвет в TikTok", "Accent tint inside TikTok"),
                    HerLang.tr("Перекрашивать системные иконки и кнопки TikTok в твой цвет",
                            "Tint native TikTok buttons and controls with your accent"),
                    HerTokConfig.isAccentEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_ACCENT_ENABLED, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Скруглённые карточки роликов", "Rounded grid cards"),
                    HerLang.tr("Мягкие углы у видео-плиток в профиле и поиске",
                            "Smooth corners for profile and search video thumbnails"),
                    HerTokConfig.isCardCorners(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_CARD_CORNERS, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Тонировать системные бары", "Tint system bars"),
                    HerLang.tr("Адаптивные статус-бар и навигация под твою палитру",
                            "Match status and navigation bar tones to your palette"),
                    HerTokConfig.isSysBars(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SYS_BARS, v));
            addActionRow(body, HerMaxShapes.POS_BOT,
                    HerLang.tr("Сбросить свой цвет", "Reset custom color"),
                    HerLang.tr("Вернуться к системной палитре обоев Android",
                            "Return to system wallpaper Monet palette"),
                    () -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_ACCENT_RGB, 0);
                        HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_SURFACE_RGB, 0);
                        HerTokConfig.setString(HerTokConfig.KEY_THEME_PRESET, "system");
                        refreshThemeAndPage(true);
                    });
        }

        private View buildLoadingStylePickerCard() {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(makeStyledCardDrawable());
            card.setPadding(Math.round(14 * d), Math.round(14 * d), Math.round(14 * d), Math.round(14 * d));
            card.setClipChildren(false);
            card.setClipToPadding(false);

            TextView hint = new TextView(ctx);
            hint.setText(HerLang.tr(
                    "Заменяет стандартные шарики и спиннеры загрузки во всём TikTok",
                    "Replaces TikTok dual-ball & spinner loaders everywhere"));
            hint.setTextColor(theme.textSecondary);
            hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            hint.setPadding(Math.round(2 * d), 0, Math.round(2 * d), Math.round(10 * d));
            card.addView(hint);

            final String[] ids = {
                    HerLoadingRenderer.STYLE_M3_EXPRESSIVE,
                    HerLoadingRenderer.STYLE_M3_ORBIT,
                    HerLoadingRenderer.STYLE_M3_DOTS,
                    HerLoadingRenderer.STYLE_GLASS_DROP,
                    HerLoadingRenderer.STYLE_TIKTOK
            };
            final String[] titles = {
                    HerLang.tr("Morph M3", "M3 Morph"),
                    HerLang.tr("M3 Дуга", "M3 Arc"),
                    HerLang.tr("Точки M3", "M3 Dots"),
                    HerLang.tr("Стекло", "Glass"),
                    HerLang.tr("TikTok", "Stock")
            };
            final String[] subs = {
                    HerLang.tr("Фигуры", "Material 3"),
                    HerLang.tr("Плавная", "Progress"),
                    HerLang.tr("4 волны", "Bounce"),
                    HerLang.tr("Орбита", "Droplets"),
                    HerLang.tr("Обычный", "Original")
            };

            final String[] cur = {HerTokConfig.getLoadingStyle()};
            final FrameLayout[] tiles = new FrameLayout[ids.length];
            final TextView[] titleViews = new TextView[ids.length];

            LinearLayout row1 = new LinearLayout(ctx);
            row1.setOrientation(LinearLayout.HORIZONTAL);
            row1.setClipChildren(false);
            LinearLayout row2 = new LinearLayout(ctx);
            row2.setOrientation(LinearLayout.HORIZONTAL);
            row2.setClipChildren(false);

            for (int i = 0; i < ids.length; i++) {
                final int idx = i;
                final String id = ids[i];
                FrameLayout tile = new FrameLayout(ctx);
                tile.setClipChildren(false);

                LinearLayout col = new LinearLayout(ctx);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setGravity(Gravity.CENTER_HORIZONTAL);
                col.setPadding(Math.round(6 * d), Math.round(10 * d), Math.round(6 * d), Math.round(10 * d));

                View preview = HerLoadingRenderer.createPreviewView(ctx, id, theme);
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                        Math.round(44 * d), Math.round(44 * d));
                pLp.bottomMargin = Math.round(6 * d);
                col.addView(preview, pLp);

                TextView t = new TextView(ctx);
                t.setText(titles[i]);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
                t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                t.setGravity(Gravity.CENTER);
                col.addView(t);

                TextView s = new TextView(ctx);
                s.setText(subs[i]);
                s.setTextColor(theme.textSecondary);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                s.setSingleLine(true);
                s.setGravity(Gravity.CENTER);
                col.addView(s);

                tile.addView(col, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                tiles[i] = tile;
                titleViews[i] = t;

                HerMotion.touch(tile);
                tile.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    HerTokConfig.setLoadingStyle(id);
                    cur[0] = id;
                    for (int j = 0; j < ids.length; j++) {
                        boolean active = ids[j].equals(cur[0]);
                        int bg = active ? (theme.isIosGlass() ? theme.glassActivePill : theme.primaryContainer)
                                : theme.surfaceElevated;
                        int stroke = active ? theme.primaryAccent : theme.strokeSubtle;
                        float sw = active ? Math.max(2f, 1.8f * d) : Math.max(0.8f, 0.6f * d);
                        tiles[j].setBackground(HerMaxShapes.rounded(bg, stroke, sw, 16 * d));
                        titleViews[j].setTextColor(active
                                ? (theme.isIosGlass() ? theme.textPrimary : theme.onPrimaryContainer)
                                : theme.textPrimary);
                        float sc = active ? 1.03f : 1f;
                        tiles[j].animate().scaleX(sc).scaleY(sc).setDuration(220L).start();
                    }
                    HerMotion.selectBounce(tiles[idx]);
                });

                boolean active = id.equals(cur[0]);
                int bg = active ? (theme.isIosGlass() ? theme.glassActivePill : theme.primaryContainer)
                        : theme.surfaceElevated;
                int stroke = active ? theme.primaryAccent : theme.strokeSubtle;
                float sw = active ? Math.max(2f, 1.8f * d) : Math.max(0.8f, 0.6f * d);
                tile.setBackground(HerMaxShapes.rounded(bg, stroke, sw, 16 * d));
                t.setTextColor(active
                        ? (theme.isIosGlass() ? theme.textPrimary : theme.onPrimaryContainer)
                        : theme.textPrimary);
                if (active) {
                    tile.setScaleX(1.03f);
                    tile.setScaleY(1.03f);
                }

                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i < 3) {
                    if (i < 2) tLp.rightMargin = Math.round(7 * d);
                    row1.addView(tile, tLp);
                } else {
                    if (i == 3) tLp.rightMargin = Math.round(7 * d);
                    row2.addView(tile, tLp);
                }
            }

            LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            r1Lp.bottomMargin = Math.round(7 * d);
            card.addView(row1, r1Lp);
            card.addView(row2, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.bottomMargin = Math.round(8 * d);
            card.setLayoutParams(cLp);
            return card;
        }

        private View buildAvatarShapePickerCard(Runnable onShapeChanged) {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(makeStyledCardDrawable());
            card.setPadding(Math.round(12 * d), Math.round(14 * d), Math.round(12 * d), Math.round(14 * d));

            TextView hint = new TextView(ctx);
            hint.setText(HerLang.tr(
                    "Меняет форму всех аватарок в ленте, комментариях, ЛС, профиле и доке",
                    "Changes avatar shape across feed, comments, DMs, profile & dock"));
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
                float tRad = theme.isMinimal() ? 10 * d : (theme.isIosGlass() ? 15 * d : 20 * d);
                int tBg = active ? theme.primaryContainer : theme.surfaceElevated;
                int tSt = (active || theme.isMinimal() || theme.isIosGlass()) ? (active ? theme.primaryAccent : theme.strokeSubtle) : 0;
                float tSw = active && theme.isIosGlass() ? 1.4f * d : (theme.isMinimal() || theme.isIosGlass() ? Math.max(1f, 0.8f * d) : 0f);
                tile.setBackground(HerMaxShapes.rippleRounded(tBg, theme.ripple, tSt, tSw, tRad));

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
                        int nb = sel ? theme.primaryContainer : theme.surfaceElevated;
                        int nst = (sel || theme.isMinimal() || theme.isIosGlass()) ? (sel ? theme.primaryAccent : theme.strokeSubtle) : 0;
                        float nsw = sel && theme.isIosGlass() ? 1.4f * d : (theme.isMinimal() || theme.isIosGlass() ? Math.max(1f, 0.8f * d) : 0f);
                        t.setBackground(HerMaxShapes.rippleRounded(nb, theme.ripple, nst, nsw, tRad));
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
            prevCard.setBackground(makeStyledCardDrawable());
            prevCard.setPadding(Math.round(14 * d), Math.round(14 * d), Math.round(14 * d), Math.round(16 * d));

            TextView prevLbl = new TextView(ctx);
            prevLbl.setText(HerLang.tr("Превью панели · нажми или проведи по вкладкам",
                    "Dock preview · tap or swipe across tabs"));
            prevLbl.setTextColor(theme.textSecondary);
            prevLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            prevLbl.setPadding(Math.round(4 * d), 0, 0, Math.round(12 * d));
            prevCard.addView(prevLbl);

            final View liveDock = HerNavStyler.createInteractivePreview(ctx);
            HerMaxSheet.clipRoundedOutline(liveDock, 16 * d);
            final LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round((HerTokConfig.getDockHeightDp() + 12) * d));
            prevCard.addView(liveDock, dlp);

            LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pcLp.bottomMargin = Math.round(10 * d);
            body.addView(prevCard, pcLp);

            Runnable refreshDockPreview = () -> {
                dlp.height = Math.round((HerTokConfig.getDockHeightDp() + 12) * d);
                liveDock.setLayoutParams(dlp);
                liveDock.invalidate();
                HerNavStyler.refreshActive();
            };

            // Style selector
            addSectionHeader(body, HerLang.tr("Стиль нижней панели", "Bottom bar style"));
            String[] dKeys = {"ios_glass", "ios_split", "md3", "minimal", "compact"};
            String[] dLabels = {"Glass", "Split", "Material", HerLang.tr("Минимал", "Minimal"), HerLang.tr("Компакт", "Compact")};
            body.addView(buildSegmentedPills(dKeys, dLabels, HerNavStyler.normalizeMode(HerTokConfig.getDesignMode()), key -> {
                HerTokConfig.setString(HerTokConfig.KEY_DESIGN_MODE, key);
                refreshDockPreview.run();
                HerMotion.selectBounce(liveDock);
            }));

            addSectionHeader(body, HerLang.tr("Быстродействие и стекло", "Performance & Glass"));
            addToggleRowInfo(body, HerMaxShapes.POS_SINGLE, HerMaxShapes.GlyphDrawable.ICON_BOLT,
                    theme.catBg(5), theme.catFg(5),
                    HerLang.tr("Экономия ресурсов (без лагов)", "Low-power mode (60/120 FPS)"),
                    HerLang.tr("Отключает тяжёлые шейдеры и захват видео", "Uses lightweight blur instead of AGSL shaders"),
                    HerLang.tr("Включайте, если телефон греется или проседает FPS при свайпах: заменяет тяжелые AGSL-шейдеры на легкое стекло без потери дизайна.",
                            "Enable if your device warms up or drops frames on swipes: swaps heavy AGSL shaders for fast lightweight frosted surfaces."),
                    HerTokConfig.isWeakPhoneMode(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_WEAK_PHONE, v);
                        refreshDockPreview.run();
                    });

            addSectionHeader(body, HerLang.tr("Где использовать Liquid Glass", "Where to enable Liquid Glass"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerLang.tr("Лента (Главная)", "For You feed (Home)"),
                    HerLang.tr("Живое преломление видео за панелью", "Live glass refraction on the Home tab"),
                    HerTokConfig.isGlassTabHomeEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_TAB_HOME, v);
                        refreshDockPreview.run();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Друзья / Личка", "Friends / DM tab"),
                    HerLang.tr("Выкл = непрозрачная панель, без нагрева", "Off = solid bar, zero capture overhead"),
                    HerTokConfig.isGlassTabFriendsEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_TAB_FRIENDS, v);
                        refreshDockPreview.run();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Входящие", "Inbox"),
                    HerLang.tr("Живое стекло над чатами", "Live glass above Inbox lists"),
                    HerTokConfig.isGlassTabInboxEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_TAB_INBOX, v);
                        refreshDockPreview.run();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Профиль", "Profile"),
                    HerLang.tr("Живое стекло над сеткой видео", "Live glass above profile video grid"),
                    HerTokConfig.isGlassTabProfileEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_TAB_PROFILE, v);
                        refreshDockPreview.run();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Комментарии и шторки", "Comments & popups"),
                    HerLang.tr("Стекло на комментариях, шаринге и сортировке", "Translucent glass on sheets, comments & menus"),
                    HerTokConfig.isGlassSheetsEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_SHEETS, v);
                        HerNavStyler.refreshActive();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Стеклянные кнопки справа", "Crystal rail icons"),
                    HerLang.tr("Объёмное стекло на лайке, комментариях и репосте", "3D crystal lens look for right-rail video icons"),
                    HerTokConfig.isGlassFeedOrbsEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_FEED_ORBS, v);
                        HerTokFeedUI.refreshRailOrbGlass();
                        HerNavStyler.refreshActive();
                    });
            addToggleRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Капля активной вкладки", "Floating tab droplet"),
                    HerLang.tr("Стеклянная линза перетекает при нажатии и свайпе", "Optical droplet morphs between tabs on tap/drag"),
                    HerTokConfig.isGlassActiveDropletEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_ACTIVE_DROPLET, v);
                        refreshDockPreview.run();
                    });

            addSectionHeader(body, HerLang.tr("Оптика Liquid Glass", "Glass optics"));
            int curRainbow = HerTokConfig.getGlassRainbowPct();
            String offLbl = HerLang.tr("Выкл", "Off");
            addSliderRow(body, HerMaxShapes.POS_TOP, HerLang.tr("Сила радуги", "Dispersion"),
                    curRainbow == 0 ? offLbl : (curRainbow + "%"),
                    0, 100, curRainbow, val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_GLASS_RAINBOW, val);
                        refreshDockPreview.run();
                        return val == 0 ? offLbl : (val + "%");
                    });
            int curRefract = HerTokConfig.getGlassRefractionPct();
            addSliderRow(body, HerMaxShapes.POS_MID, HerLang.tr("Сила преломления", "Refraction"),
                    curRefract == 0 ? offLbl : (curRefract + "%"),
                    0, 100, curRefract, val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_GLASS_REFRACTION, val);
                        refreshDockPreview.run();
                        return val == 0 ? offLbl : (val + "%");
                    });
            int curBlur = HerTokConfig.getGlassBlurDp();
            addSliderRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Блюр", "Blur"),
                    curBlur == 0 ? offLbl : (curBlur + " dp"),
                    0, 24, curBlur, val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_GLASS_BLUR, val);
                        refreshDockPreview.run();
                        return val == 0 ? offLbl : (val + " dp");
                    });

            addSectionHeader(body, HerLang.tr("Параметры панели", "Dock settings"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerLang.tr("Включить кастомную панель", "Enable custom floating bar"),
                    HerLang.tr("Заменяет стандартную полосу TikTok на капсулу HerTok", "Replaces stock bottom bar with floating dock"),
                    HerTokConfig.isNavCapsule(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_NAV_CAPSULE, v);
                        HerNavStyler.refreshActive();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Живой захват контента", "Live backdrop capture"),
                    HerLang.tr("Преломление видео под панелью в реальном времени", "Real-time backdrop sampling behind dock"),
                    HerTokConfig.isLiveGlass(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_LIVE_GLASS, v);
                        refreshDockPreview.run();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Подписи под иконками", "Tab labels"),
                    HerLang.tr("Показывать названия вкладок под иконками", "Show Home / DMs / Inbox / Profile labels"),
                    HerTokConfig.isDockLabels(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_LABELS, v);
                        refreshDockPreview.run();
                    });
            addToggleRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Вкладка «Личка» вместо «Друзья»", "DM Feed tab instead of Friends"),
                    HerLang.tr("Открывает ленту видео из переписок в одно касание", "Quick fullscreen feed of shared DM videos"),
                    HerTokConfig.isDockDmTabEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_DM_TAB, v);
                        refreshDockPreview.run();
                    });

            addSectionHeader(body, HerLang.tr("Геометрия и прозрачность", "Size & Transparency"));
            addSliderRow(body, HerMaxShapes.POS_TOP, HerLang.tr("Высота панели", "Bar height"), HerTokConfig.getDockHeightDp() + " dp",
                    46, 68, HerTokConfig.getDockHeightDp(), val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_DOCK_HEIGHT, val);
                        refreshDockPreview.run();
                        return val + " dp";
                    });
            addSliderRow(body, HerMaxShapes.POS_MID, HerLang.tr("Прозрачность стекла", "Glass tint alpha"), HerTokConfig.getGlassAlpha() + "%",
                    25, 92, HerTokConfig.getGlassAlpha(), val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_GLASS_ALPHA, val);
                        refreshDockPreview.run();
                        return val + "%";
                    });
            addSliderRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скругление углов", "Corner radius"), HerTokConfig.getGlassRadiusDp() + " dp",
                    12, 34, HerTokConfig.getGlassRadiusDp(), val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_GLASS_RADIUS, val);
                        refreshDockPreview.run();
                        return val + " dp";
                    });
            addSliderRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Размер иконок", "Icon size"), HerTokConfig.getDockIconSizeDp() + " dp",
                    18, 28, HerTokConfig.getDockIconSizeDp(), val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_DOCK_ICON_SIZE, val);
                        refreshDockPreview.run();
                        return val + " dp";
                    });

            addSectionHeader(body, HerLang.tr("Нижняя панель: вкладки", "Bottom bar tabs"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerLang.tr("Убрать «Магазин» (везде)", "Hide Shop tab everywhere"),
                    HerLang.tr("Скрывает TikTok Shop сверху и снизу", "Hides TikTok Shop from both top and bottom bars"),
                    HerTokConfig.isDockTabHidden(HerNavStyler.TAB_OTHER) && HerTokConfig.isTopHideShop(),
                    v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_HIDE_OTHER, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_TOP_HIDE_SHOP, v);
                        HerNavStyler.refreshActive();
                        HerTopBarStyler.refreshActive();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрыть «Друзья / Личка»", "Hide Friends / DM tab"), null,
                    HerTokConfig.isDockTabHidden(HerNavStyler.TAB_FRIENDS),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_HIDE_FRIENDS, v); HerNavStyler.refreshActive(); });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрыть «+» (создать)", "Hide Create (+) button"), null,
                    HerTokConfig.isDockTabHidden(HerNavStyler.TAB_CREATE),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_HIDE_CREATE, v); HerNavStyler.refreshActive(); });
            addToggleRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Скрыть «Входящие»", "Hide Inbox tab"), null,
                    HerTokConfig.isDockTabHidden(HerNavStyler.TAB_INBOX),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_HIDE_INBOX, v); HerNavStyler.refreshActive(); });

            addSectionHeader(body, HerLang.tr("Верхняя панель «Рекомендаций»", "Top Feed Tabs"));
            String[] topStyleKeys = {"default", "glass", "pill", "compact"};
            String[] topStyleLabels = {
                    HerLang.tr("Стандарт", "Default"),
                    HerLang.tr("Стекло", "Glass"),
                    HerLang.tr("Капсула", "Pill"),
                    HerLang.tr("Компакт", "Compact")
            };
            body.addView(buildSegmentedPills(topStyleKeys, topStyleLabels, HerTokConfig.getTopBarStyle(), key -> {
                HerTokConfig.setString(HerTokConfig.KEY_TOP_BAR_STYLE, key);
                HerTopBarStyler.refreshActive();
            }));
            addSpacer(body, 8);
            addToggleRow(body, HerMaxShapes.POS_TOP, HerLang.tr("Скрыть «Обзор / Сообщество»", "Hide Explore tab"), null,
                    HerTokConfig.isTopHideExplore(),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_TOP_HIDE_EXPLORE, v); HerTopBarStyler.refreshActive(); });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрыть «Подписки»", "Hide Following tab"), null,
                    HerTokConfig.isTopHideFollowing(),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_TOP_HIDE_FOLLOWING, v); HerTopBarStyler.refreshActive(); });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрыть «Друзья» сверху", "Hide top Friends tab"), null,
                    HerTokConfig.isTopHideFriends(),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_TOP_HIDE_FRIENDS, v); HerTopBarStyler.refreshActive(); });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрыть «STEM»", "Hide STEM tab"), null,
                    HerTokConfig.isTopHideStem(),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_TOP_HIDE_STEM, v); HerTopBarStyler.refreshActive(); });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрыть LIVE (слева)", "Hide top-left LIVE icon"), null,
                    HerTokConfig.isTopHideLiveBtn(),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_TOP_HIDE_LIVE_BTN, v); HerTopBarStyler.refreshActive(); });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрыть Поиск (справа)", "Hide top-right Search icon"), null,
                    HerTokConfig.isTopHideSearchBtn(),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_TOP_HIDE_SEARCH_BTN, v); HerTopBarStyler.refreshActive(); });
            addToggleRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Быстрая кнопка «ЛС» сверху", "Quick DMs chip on feed"),
                    HerLang.tr("Тап — видео из ЛС, удержание — Посмотреть позже", "Tap = DM videos, Long press = Watch Later"),
                    HerTokConfig.isTopShowDmBtn(),
                    v -> { HerTokConfig.setBoolean(HerTokConfig.KEY_TOP_SHOW_DM_BTN, v); HerTopBarStyler.refreshActive(); });

            addSectionHeader(body, HerLang.tr("Чистота экрана и кнопки видео", "Cleanliness & Video Rail"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_LAYERS,
                    theme.catBg(0), theme.catFg(0),
                    HerLang.tr("Zen-режим (скрыть правую панель)", "Zen Mode (hide right rail)"),
                    HerLang.tr("Чистый полноэкранный просмотр видео", "Clean fullscreen feed without side buttons"),
                    HerTokConfig.isZenFeed(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_ZEN_FEED, v));
            addActionRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_TUNE,
                    theme.catBg(2), theme.catFg(2),
                    HerLang.tr("Выборочно скрыть кнопки справа", "Hide individual rail buttons"),
                    HerLang.tr("Лайк, комментарии, избранное или репост", "Toggle Like, Comments, Bookmark or Share"), null,
                    this::showRightRailSheet);
            addActionRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_EDIT,
                    theme.catBg(1), theme.catFg(1),
                    HerLang.tr("Редактор элементов на ленте", "Visual UI element editor"),
                    HerLang.tr("Скрытие, прозрачность, масштаб и сдвиг", "Hide, resize, fade or move feed overlays"), null,
                    this::launchUiEditor);
            addActionRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_SPARK,
                    theme.catBg(4), theme.catFg(4),
                    HerLang.tr("Готовые наборы чистоты", "Cleanliness presets"),
                    HerLang.tr("Кино-режим или сброс всех скрытий", "Cinema mode, minimal feed or reset"), null,
                    () -> {
                        if (activity != null) HerFeedGestures.showCleanlinessPresetsSheet(activity, theme, null);
                    });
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
            addSectionHeader(body, HerLang.tr("Параметры расписания", "Schedule settings"));
            String schedMode = HerTokConfig.getStreakSchedMode();
            boolean showExpiry = !"daily".equals(schedMode);
            if (showExpiry) {
                addSliderRow(body, HerMaxShapes.POS_TOP, HerLang.tr("Порог до сгорания", "Expiring threshold"),
                        HerTokConfig.getStreakExpiryHours() + HerLang.tr(" ч.", " h"),
                        2, 12, HerTokConfig.getStreakExpiryHours(), val -> {
                            HerTokConfig.setInt(HerTokConfig.KEY_STREAK_EXPIRY_HOURS, val);
                            return val + HerLang.tr(" ч.", " h");
                        });
            }
            addToggleRow(body, showExpiry ? HerMaxShapes.POS_MID : HerMaxShapes.POS_TOP,
                    HerLang.tr("Естественная задержка (+1–3 мин)", "Natural delay (+1–3 min)"),
                    HerLang.tr("Случайный сдвиг времени запуска, чтобы отправка выглядела естественно",
                            "Randomize send time slightly so streaks look natural"),
                    HerTokConfig.isStreakSchedJitter(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_SCHED_JITTER, v);
                        HerTokStreaks.syncScheduleAlarm(ctx);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Уведомление после отправки", "Post-send notification"),
                    HerLang.tr("Тихий отчёт в шторке о том, скольким друзьям отправлен огонёк",
                            "Silent notification summarizing sent streaks"),
                    HerTokConfig.isStreakSchedNotify(),
                    v -> HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_SCHED_NOTIFY, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Напоминать об истекающих огоньках", "Expiring streak reminder"),
                    HerLang.tr("Предупреждает при входе в TikTok, если огонёк скоро погаснет",
                            "Warn when opening TikTok if a streak is about to expire"),
                    HerTokConfig.isStreakRemind(),
                    v -> HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_REMIND, v));

            // 4. User's Own TikTok Stickers Showcase (with source filter chips + check badge!)
            addSectionHeader(body, HerLang.tr("Твои стикеры для авто-огонька", "Your auto-streak stickers"));
            final LinearLayout stickerCard = new LinearLayout(ctx);
            stickerCard.setOrientation(LinearLayout.VERTICAL);
            stickerCard.setBackground(makeStyledCardDrawable());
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
                        ? (autoSynced[0]
                                ? HerLang.tr("Стикеры не найдены в аккаунте", "No stickers found in account")
                                : HerLang.tr("Загружаем твои стикеры из TikTok...", "Loading your TikTok stickers..."))
                        : (HerLang.tr("Найдено твоих стикеров: ", "Your stickers found: ") + allStickers.size()));
                stTitle.setTextColor(theme.textPrimary);
                stTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                stTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                topRow.addView(stTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView refBtn = HerMaxSheet.makePillBtn(ctx, theme, HerLang.tr("Обновить", "Refresh"), 0, v -> {
                    stTitle.setText(HerLang.tr("Обновляем стикеры...", "Refreshing stickers..."));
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
                            ? (HerLang.tr(
                                    "Избранные стикеры и наборы не найдены. Добавь любой стикер в избранное в чате TikTok и нажми «Обновить».",
                                    "No favorite stickers or sets found. Favorite any sticker in TikTok chat and tap Refresh.")
                                    + (diag.isEmpty() ? "" : ("\n" + diag)))
                            : HerLang.tr(
                                    "Загружаем твои избранные стикеры и наборы из TikTok...",
                                    "Loading your favorite stickers & sets from TikTok..."));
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
                tags.add("ALL");
                for (HerTokStreaks.UserSticker s : allStickers) {
                    if (s.sourceTag != null && !s.sourceTag.trim().isEmpty()) {
                        tags.add(s.sourceTag.trim());
                    }
                }
                if (!tags.contains(activeStickerFilter)) {
                    activeStickerFilter = "ALL";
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
                        chip.setText("ALL".equals(tagName) ? HerLang.tr("Все", "All") : HerTokStreaks.localizeStickerTag(tagName));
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
                    if ("ALL".equals(activeStickerFilter) || activeStickerFilter.equals(s.sourceTag)) {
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
                    fb.setText(st.title.isEmpty() ? HerLang.tr("Стикер", "Sticker") : st.title);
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
                    tag.setText(HerTokStreaks.localizeStickerTag(st.sourceTag));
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
                        Toast.makeText(ctx, HerLang.tr("Выбран стикер: ", "Selected sticker: ") + st.title, Toast.LENGTH_SHORT).show();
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
                        }
                        chatPreview.update(HerTokStreaks.getSelectedSticker(), false);
                    });
                }
            };
            populateRef[0].run();

            // 5. Delivery Mode & Quick Send CTA
            addSectionHeader(body, HerLang.tr("Способ доставки", "Delivery method"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerLang.tr("Отправлять стикер (а не текст)", "Send sticker (instead of text)"),
                    HerLang.tr("Использует официальный IMStickerApi TikTok 48.0.3 с проверкой доставки",
                            "Uses native TikTok IMStickerApi with delivery check"),
                    HerTokConfig.isStreakUseSticker(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_USE_STICKER, v);
                        chatPreview.update(HerTokStreaks.getSelectedSticker(), true);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Автопродление при входе в TikTok", "Auto-extend on TikTok open"),
                    HerLang.tr("Проверяет истекающие огоньки каждый раз при открытии приложения",
                            "Checks expiring streaks whenever you open the app"),
                    HerTokConfig.isStreakAutoExtend(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_AUTO_EXTEND, v));
            addActionRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Резервный текст (если нет стикера)", "Fallback text (if no sticker)"),
                    HerLang.trFmt("Текущий текст: «%s»", "Current text: \"%s\"", HerTokConfig.getStreakMsg()), () -> promptTextInput(
                            HerLang.tr("Резервный текст", "Fallback text"),
                            HerLang.tr("Используется, если режим стикера выключен", "Used when sticker mode is disabled"),
                            HerTokConfig.getStreakMsg(),
                            val -> {
                                HerTokConfig.setString(HerTokConfig.KEY_STREAK_MSG, val);
                                chatPreview.update(HerTokStreaks.getSelectedSticker(), true);
                                renderPage(PAGE_STREAKS, 0f);
                            }));

            addSpacer(body, 10);
            addActionButton(body, HerLang.tr("Отправить сейчас всем due-огонькам", "Send now to all due streaks"), true, () -> {
                Toast.makeText(ctx, HerLang.tr("Отправляем огоньки через IM SDK…", "Sending streaks via IM SDK..."), Toast.LENGTH_SHORT).show();
                HerTokStreaks.extendAllDueAsync((sent, skipped, summary) -> {
                    Toast.makeText(ctx, summary, Toast.LENGTH_LONG).show();
                    renderPage(PAGE_STREAKS, 0f);
                });
            });

            // 6. Friends Auto-Send Targets (Daily Forever / 3-Day Starter) & Quick 1-Tap Send
            addSectionHeader(body, HerLang.tr("Друзья для авто-отправки и тест", "Auto-send friends & test"));
            List<HerTokStreaks.ThreeDayPlan> plans = HerTokStreaks.getThreeDayPlans();
            addActionRow(body, plans.isEmpty() ? HerMaxShapes.POS_SINGLE : HerMaxShapes.POS_TOP,
                    HerLang.tr("Выбрать друга из чатов ЛС", "Pick friend from DM chats"),
                    HerLang.tr("Добавить в автоотправку по расписанию или отправить стикер сейчас",
                            "Add to scheduled auto-send or test sticker now"),
                    () -> showFriendPickerSheet());

            for (int i = 0; i < plans.size(); i++) {
                final HerTokStreaks.ThreeDayPlan p = plans.get(i);
                int pos = (i == plans.size() - 1) ? HerMaxShapes.POS_BOT : HerMaxShapes.POS_MID;
                addFriendPlanRow(body, pos, p);
            }

            // 7. Tracked active streaks
            List<HerTokStreaks.StreakSnapshot> tracked = HerTokStreaks.getTrackedStreaks();
            if (!tracked.isEmpty()) {
                addSectionHeader(body, HerLang.tr("Отслеженные огоньки (", "Tracked streaks (") + tracked.size() + ")");
                for (int i = 0; i < tracked.size(); i++) {
                    final HerTokStreaks.StreakSnapshot s = tracked.get(i);
                    long left = s.hoursLeft();
                    String sub = HerLang.tr("Огонёк: ", "Streak: ") + s.count + HerLang.tr(" дн.", "d")
                            + (left >= 0 ? (HerLang.tr(" · осталось ~", " · ~") + left + HerLang.tr(" ч.", "h left")) : "");
                    addActionRow(body, groupPos(i, tracked.size()),
                            HerTokStreaks.formatConvDisplay(s.convId), sub,
                            () -> {
                                Toast.makeText(ctx, HerLang.tr("Отправка стикера…", "Sending sticker..."), Toast.LENGTH_SHORT).show();
                                HerTokStreaks.sendDmNowAsync(s.convId, "", "", HerTokConfig.getStreakMsg(),
                                        (ok, msg) -> Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show());
                            });
                }
            }
        }

        private View buildStreakScheduleCard(HerTokStreaks.StreakChatPreview chatPreview) {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            float cardRad = HerMaxShapes.styleCardRadiusPx(theme, d);
            if (theme.isMaterialYou()) {
                card.setBackground(HerMaxShapes.herStoreHeroDrawable(
                        ctx, theme.surfaceCard, theme.primaryAccent, theme.secondaryContainer, 0, cardRad));
            } else {
                card.setBackground(makeStyledCardDrawable());
            }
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

            if (theme.isMinimal()) {
                ImageView clockIv = new ImageView(ctx);
                clockIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_CLOCK, theme.textPrimary, theme.primaryAccent, false));
                hdr.addView(clockIv, new LinearLayout.LayoutParams(Math.round(22 * d), Math.round(22 * d)));
            } else {
                int cSz = Math.round((theme.isIosGlass() ? 32 : 40) * d);
                FrameLayout clockCircle = new FrameLayout(ctx);
                clockCircle.setBackground(theme.isIosGlass()
                        ? HerMaxShapes.iosTileDrawable(theme.catBg(5))
                        : HerMaxShapes.SoftEmblemDrawable.m3Scallop(theme.primaryContainer, 0));
                ImageView clockIv = new ImageView(ctx);
                clockIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_CLOCK,
                        theme.isIosGlass() ? 0xFFFFFFFF : theme.onPrimaryContainer, true));
                int icoSz = Math.round((theme.isIosGlass() ? 18 : 20) * d);
                clockCircle.addView(clockIv, new FrameLayout.LayoutParams(icoSz, icoSz, Gravity.CENTER));
                hdr.addView(clockCircle, new LinearLayout.LayoutParams(cSz, cSz));
            }

            LinearLayout hMeta = new LinearLayout(ctx);
            hMeta.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams hmLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            hmLp.leftMargin = Math.round(12 * d);
            hmLp.rightMargin = Math.round(10 * d);

            TextView hTitle = new TextView(ctx);
            hTitle.setText(HerLang.tr("Отправка по расписанию", "Scheduled sending"));
            hTitle.setTextColor(theme.textPrimary);
            hTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            hTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            hMeta.addView(hTitle);

            TextView hSub = new TextView(ctx);
            hSub.setText(HerLang.tr("Точное время запуска каждый день в фоне", "Exact daily background send time"));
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
            hdr.addView(masterSw, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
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
            float tbRad = theme.isMinimal() ? 10 * d : (theme.isIosGlass() ? 14 * d : 20 * d);
            int tbBg = schedEnabled ? theme.primaryContainer : theme.surfaceElevated;
            int tbSt = (schedEnabled || theme.isMinimal()) ? (schedEnabled ? theme.primaryAccent : theme.strokeSubtle) : 0;
            float tbSw = schedEnabled ? 1.2f * d : (theme.isMinimal() ? Math.max(1f, 0.85f * d) : 0f);
            timeBtn.setBackground(HerMaxShapes.rippleRounded(tbBg, theme.ripple, tbSt, tbSw, tbRad));
            timeBtn.setPadding(Math.round(18 * d), Math.round(10 * d), Math.round(18 * d), Math.round(10 * d));

            TextView timeBig = new TextView(ctx);
            timeBig.setText(HerTokConfig.formatStreakSchedTime());
            timeBig.setTextColor(schedEnabled ? theme.onPrimaryContainer : theme.textSecondary);
            timeBig.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f);
            timeBig.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            timeBtn.addView(timeBig);

            TextView timeHint = new TextView(ctx);
            timeHint.setText(HerLang.tr("Изменить время", "Change time"));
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
                                    HerLang.tr("Время отправки: ", "Send time: ") + HerTokConfig.formatStreakSchedTime(),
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
            nextLbl.setText(HerLang.tr("Ближайший запуск", "Next run"));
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
            final String[] dayNames = {
                    HerLang.tr("Пн", "Mo"),
                    HerLang.tr("Вт", "Tu"),
                    HerLang.tr("Ср", "We"),
                    HerLang.tr("Чт", "Th"),
                    HerLang.tr("Пт", "Fr"),
                    HerLang.tr("Сб", "Sa"),
                    HerLang.tr("Вс", "Su")
            };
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
                        Toast.makeText(ctx, HerLang.tr("Должен быть выбран хотя бы 1 день", "Select at least 1 day"), Toast.LENGTH_SHORT).show();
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
            String[] mLabels = {
                    HerLang.tr("По времени", "Daily time"),
                    HerLang.tr("До сгорания", "Expiring"),
                    HerLang.tr("Оба", "Both")
            };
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
                lrTv.setText(HerLang.tr("Последний запуск: ", "Last run: ") + lastRun);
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
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d));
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

            String modeStr = p.continuous
                    ? HerLang.tr("Каждый день", "Every day")
                    : (HerLang.tr("Старт ", "Starter ") + p.daysDone + "/3");
            String sub = p.lastStatus.isEmpty()
                    ? (modeStr + HerLang.tr(" · нажми для настроек", " · tap for options"))
                    : (modeStr + " · " + p.lastStatus);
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
            badge.setText(p.continuous ? HerLang.tr("Ежедн.", "Daily") : (p.daysDone + "/3"));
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
                Toast.makeText(ctx,
                        HerLang.trFmt("Отправляем стикер: %s…", "Sending sticker to %s...", p.displayName),
                        Toast.LENGTH_SHORT).show();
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
            titles[0] = HerLang.tr("+ Ввести @ник или UID вручную", "+ Enter @handle or UID manually");
            subs[0] = HerLang.tr("Для любого пользователя TikTok", "For any TikTok user");
            for (int i = 0; i < friends.size(); i++) {
                HerTokStreaks.FriendCandidate f = friends.get(i);
                titles[i + 1] = f.displayName;
                subs[i + 1] = f.streakCount > 0
                        ? HerLang.trFmt("Огонёк %d дн.", "Streak %dd", f.streakCount)
                        : HerLang.tr("Чат в ЛС", "DM chat");
            }
            HerMaxSheet.showBottomListSheet(activity, theme,
                    HerLang.tr("Выбери друга", "Pick a friend"),
                    HerLang.tr("Нажми на друга, чтобы добавить в расписание или протестировать стикер",
                            "Tap a friend to add to schedule or test sticker"),
                    null,
                    titles, subs, -1, idx -> {
                        if (idx == 0) {
                            promptTextInput(
                                    HerLang.tr("Ник или UID", "Handle or UID"),
                                    HerLang.tr("Например: dlz10.xyz", "Example: dlz10.xyz"),
                                    "", val -> {
                                HerTokStreaks.addManualThreeDayTarget(val);
                                renderPage(PAGE_STREAKS, 0f);
                            });
                        } else {
                            HerTokStreaks.FriendCandidate fc = friends.get(idx - 1);
                            HerTokStreaks.addOrUpdateThreeDayPlan(fc);
                            Toast.makeText(ctx,
                                    HerLang.trFmt("Добавлен: %s · отправляем…", "Added: %s · sending...", fc.displayName),
                                    Toast.LENGTH_SHORT).show();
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
                    ? HerLang.tr("Переключить на «Старт 3 дня»", "Switch to 3-Day Starter")
                    : HerLang.tr("Переключить на «Каждый день»", "Switch to Daily Forever");
            String toggleSub = p.continuous
                    ? HerLang.tr("Остановится после разжигания огонька (3 дня)", "Stops once streak is ignited (3 days)")
                    : HerLang.tr("Отправлять этому другу постоянно по расписанию", "Keep sending to this friend on schedule");
            String[] t = {
                    HerLang.tr("Отправить стикер сейчас", "Send sticker now"),
                    toggleTitle,
                    HerLang.tr("Удалить из списка", "Remove from list")
            };
            String[] s = {
                    HerLang.tr("Проверить реальную доставку в чат ", "Test delivery in chat with ") + p.displayName,
                    toggleSub,
                    HerLang.tr("Убрать автоотправку для этого друга", "Stop auto-sending to this friend")
            };
            HerMaxSheet.showBottomListSheet(activity, theme, p.displayName,
                    p.continuous
                            ? HerLang.tr("Режим: Каждый день", "Mode: Daily")
                            : (HerLang.tr("Режим: Старт ", "Mode: Starter ") + p.daysDone + "/3"),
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
                    myBadgesText = HerLang.tr("Мои значки: ", "My badges: ") + HerTokBadges.formatMaskRussian(m);
                }
            }
            String subInfo = (!uid.isEmpty() ? ("UID: " + uid + " · ") : HerLang.tr("Открой свой профиль в TikTok · ", "Open your TikTok profile · "))
                    + HerTokBadges.getLastSyncSummary()
                    + (myBadgesText.isEmpty() ? "" : ("\n" + myBadgesText));
            addInfoCard(body,
                    acc != null && !acc.handle.isEmpty() ? ("@" + acc.handle) : HerLang.tr("Аккаунт TikTok", "TikTok Account"),
                    subInfo);

            addSectionHeader(body, HerLang.tr("Рамка аватара, шрифт и вайб", "Avatar frame, nick font & vibe"));
            body.addView(buildProfileStyleStudioCard(acc));

            addSectionHeader(body, HerLang.tr("Форма аватарок", "Avatar shape"));
            body.addView(buildAvatarShapePickerCard(null));

            addSectionHeader(body, HerLang.tr("Облачные значки и декор", "Cloud badges & profile style"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerLang.tr("Показывать значки HerTok", "Show HerTok badges"),
                    HerLang.tr("Отображать подтверждённые значки пользователей HerTok",
                            "Display verified HerTok badges on profiles & comments"),
                    HerTokConfig.isBadgesEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_BADGES_ENABLED, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Новый стиль профиля", "New profile layout"),
                    HerLang.tr("Включить обновлённый интерфейс профиля TikTok",
                            "Enable refreshed TikTok profile UI"),
                    HerTokConfig.isNewProfile(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_NEW_PROFILE, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Баннер в шапке профиля", "Profile header banner"),
                    HerLang.tr("Включить поддержку обложки профиля",
                            "Enable profile cover banner support"),
                    HerTokConfig.isProfileBanner(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_PROFILE_BANNER, v));

            addSectionHeader(body, HerLang.tr("Профиль Pro и Трек в профиле", "Profile Pro & Profile Anthem"));
            HerMusicHub.MusicTrack ownAnthem = HerMusicHub.getOwnProfileAnthem();
            addActionRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_MUSIC,
                    theme.catBg(6), theme.catFg(6),
                    HerLang.tr("Трек в профиле (HerMusic)", "Profile Anthem (HerMusic)"),
                    ownAnthem != null ? (ownAnthem.title + " — " + ownAnthem.author)
                            : HerLang.tr("Выбери любимый звук — его увидят и смогут включить другие в HerTok",
                                    "Pick a favorite track for others to play on your profile"),
                    ownAnthem != null ? HerLang.tr("Активен", "Active") : HerLang.tr("Выбрать", "Choose"),
                    () -> {
                        Activity a = activity != null ? activity : unwrapActivity(ctx);
                        if (a != null) HerMusicHub.showMusicHubSheet(a);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Показывать «В TikTok с [дата]»", "Show \"Joined TikTok\" date"),
                    HerLang.tr("Определяет дату создания аккаунта в шапке профиля",
                            "Displays account registration date in profile bio"),
                    HerTokConfig.isShowAccountAge(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SHOW_ACCOUNT_AGE, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Кнопка «История» в профиле", "Profile \"History\" shortcut"),
                    HerLang.tr("Быстрый переход к истории просмотров прямо из своего профиля",
                            "Quick button to open watch history from your profile"),
                    HerTokConfig.isProfileHistoryBtn(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_PROFILE_HISTORY_BTN, v));
            addToggleRow(body, HerMaxShapes.POS_BOT,
                    HerLang.tr("Мини-плеер трека в профилях", "Mini anthem player on profiles"),
                    HerLang.tr("Показывать плеер трека профиля у себя и у других пользователей HerTok",
                            "Show profile track player on yours & other HerTok profiles"),
                    HerTokConfig.isProfileAnthemBar(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_PROFILE_ANTHEM_BAR, v));

            addSectionHeader(body, HerLang.tr("Управление значками", "Badge management"));
            addActionRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_BADGE,
                    theme.catBg(4), theme.catFg(4),
                    HerLang.tr("Каталог всех значков (24)", "All badges catalog (24)"),
                    HerLang.tr("Просмотреть все векторные значки HerTok и статус открытия",
                            "Browse all vector HerTok badges & unlock status"),
                    HerLang.tr("24 шт.", "24"),
                    () -> {
                        if (activity != null) HerTokBadges.showBadgeCatalogSheet(activity);
                    });
            addActionRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_TAG,
                    theme.catBg(0), theme.catFg(0),
                    HerLang.tr("Активировать код или ссылку", "Redeem promo code or link"),
                    HerLang.tr("Ввести выданный промокод или deep-link на значок",
                            "Enter a badge promo code or deep-link"),
                    null,
                    () -> {
                        if (activity != null) {
                            HerTokBadges.showRedeemCodeDialog(activity, () -> renderPage(PAGE_PROFILE, 0f));
                        }
                    });
            addActionRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_FRIENDS,
                    theme.catBg(1), theme.catFg(1),
                    HerLang.trFmt("Владельцы значков (%d)", "Badge holders (%d)", HerTokBadges.activeHoldersCount()),
                    HerLang.tr("Поиск по всем подтверждённым аккаунтам со значками",
                            "Search all verified accounts with badges"),
                    null,
                    () -> {
                        if (activity != null) HerTokBadges.showActiveHoldersDialog(activity);
                    });
            addActionRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_CLOUD,
                    theme.catBg(3), theme.catFg(3),
                    HerLang.tr("Загрузить стиль профиля в облако", "Publish profile style to cloud"),
                    HerLang.tr("Сохраняет рамку, шрифт ника и статус вайба для всех пользователей HerTok",
                            "Shares your frame, nick font & vibe status with all HerTok users"),
                    null,
                    () -> {
                        HerMaxSheet.showFloatingBanner(ctx,
                                HerLang.tr("Облачный стиль профиля", "Cloud profile style"),
                                HerLang.tr("Публикация в облако HerTok...", "Publishing to HerTok cloud..."),
                                HerMaxShapes.GlyphDrawable.ICON_CLOUD, 35);
                        HerTokBadges.publishOwnStyleAsync((ok, msg, resolvedUid) ->
                                HerMaxSheet.showFloatingBanner(ctx,
                                        ok ? HerLang.tr("Стиль профиля опубликован", "Profile style published")
                                                : HerLang.tr("Ошибка публикации", "Publish failed"),
                                        msg,
                                        ok ? HerMaxShapes.GlyphDrawable.ICON_CHECK : HerMaxShapes.GlyphDrawable.ICON_CLOSE,
                                        ok ? 100 : -1));
                    });

            addSpacer(body, 10);
            addActionButton(body, HerLang.tr("Синхронизировать значки сейчас", "Sync badges now"), false, () -> {
                HerMaxSheet.showFloatingBanner(ctx,
                        HerLang.tr("Синхронизация значков", "Syncing badges"),
                        HerLang.tr("Загрузка данных из облака...", "Fetching cloud data..."),
                        HerMaxShapes.GlyphDrawable.ICON_REFRESH, 30);
                HerTokBadges.syncFromCloudAsync(true, (ok, msg, badges) -> {
                    HerMaxSheet.showFloatingBanner(ctx,
                            ok ? HerLang.tr("Значки обновлены", "Badges updated")
                                    : HerLang.tr("Ошибка синхронизации", "Sync failed"),
                            msg,
                            ok ? HerMaxShapes.GlyphDrawable.ICON_CHECK : HerMaxShapes.GlyphDrawable.ICON_INFO,
                            ok ? 100 : -1);
                    renderPage(PAGE_PROFILE, 0f);
                });
            });
        }

        private View buildProfileStyleStudioCard(HerTokBadges.AccountSnapshot acc) {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(makeStyledCardDrawable());
            card.setPadding(Math.round(15 * d), Math.round(14 * d), Math.round(15 * d), Math.round(14 * d));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = Math.round(6 * d);
            card.setLayoutParams(cardLp);

            // Live Profile Frame + Nick Font + Color + Vibe Preview
            LinearLayout prevRow = new LinearLayout(ctx);
            prevRow.setOrientation(LinearLayout.HORIZONTAL);
            prevRow.setGravity(Gravity.CENTER_VERTICAL);
            prevRow.setPadding(Math.round(12 * d), Math.round(10 * d), Math.round(12 * d), Math.round(10 * d));
            prevRow.setBackground(HerMaxShapes.rounded(
                    theme.surfaceElevated, theme.strokeSubtle,
                    theme.isMinimal() ? Math.max(1f, 0.8f * d) : 0f,
                    theme.isMinimal() ? 10 * d : 16 * d));

            final int avBoxSz = Math.round(58 * d);
            final FrameLayout avWrap = new FrameLayout(ctx);
            final HerAvatarShapes.ShapedAvatarView av = new HerAvatarShapes.ShapedAvatarView(ctx);
            av.setShape(HerTokConfig.getAvatarShape());
            av.setFillColor(theme.primaryContainer);
            av.setLetterColor(theme.onPrimaryContainer);
            String handle = acc != null && acc.handle != null ? acc.handle : HerTokConfig.getCurHandle();
            String nickRaw = acc != null && acc.nickname != null && !acc.nickname.isEmpty() ? acc.nickname : HerTokConfig.getCurNick();
            av.setInitials(handle != null && !handle.isEmpty() ? handle.substring(0, 1).toUpperCase(Locale.ROOT) : "H");
            Bitmap cachedAv = HerNavStyler.getCachedProfileAvatar();
            if (cachedAv != null && !cachedAv.isRecycled()) {
                av.setBitmap(cachedAv);
            } else {
                HerTokStreaks.loadAvatarBitmapAsync(HerTokConfig.getCurAvatar(), av);
            }
            int avInner = Math.round(46 * d);
            avWrap.addView(av, new FrameLayout.LayoutParams(avInner, avInner, Gravity.CENTER));

            final ImageView frameOverlayIv = new ImageView(ctx);
            avWrap.addView(frameOverlayIv, new FrameLayout.LayoutParams(avBoxSz, avBoxSz, Gravity.CENTER));
            LinearLayout.LayoutParams awLp = new LinearLayout.LayoutParams(avBoxSz, avBoxSz);
            awLp.rightMargin = Math.round(12 * d);
            prevRow.addView(avWrap, awLp);

            LinearLayout textCol = new LinearLayout(ctx);
            textCol.setOrientation(LinearLayout.VERTICAL);

            LinearLayout nickLine = new LinearLayout(ctx);
            nickLine.setOrientation(LinearLayout.HORIZONTAL);
            nickLine.setGravity(Gravity.CENTER_VERTICAL);
            final TextView nickPrevTv = new TextView(ctx);
            String dispNick = (nickRaw != null && !nickRaw.isEmpty())
                    ? nickRaw
                    : (!handle.isEmpty() ? ("@" + handle) : HerLang.tr("Мой профиль HerTok", "My HerTok Profile"));
            nickPrevTv.setText(dispNick);
            nickPrevTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            nickPrevTv.setSingleLine(true);
            nickPrevTv.setEllipsize(TextUtils.TruncateAt.END);
            nickLine.addView(nickPrevTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            ImageView sampleBadgeIv = new ImageView(ctx);
            sampleBadgeIv.setImageDrawable(HerTokBadges.createPreviewDrawable(2, "", Math.round(18 * d)));
            LinearLayout.LayoutParams sbiLp = new LinearLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d));
            sbiLp.leftMargin = Math.round(6 * d);
            nickLine.addView(sampleBadgeIv, sbiLp);
            textCol.addView(nickLine);

            final TextView styleDescTv = new TextView(ctx);
            styleDescTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            styleDescTv.setTextColor(theme.textSecondary);
            styleDescTv.setPadding(0, Math.round(2 * d), 0, 0);
            textCol.addView(styleDescTv);

            final TextView vibePillTv = new TextView(ctx);
            vibePillTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
            vibePillTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            vibePillTv.setTextColor(theme.primaryAccent);
            vibePillTv.setPadding(Math.round(8 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));
            LinearLayout.LayoutParams vplp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vplp.topMargin = Math.round(5 * d);
            textCol.addView(vibePillTv, vplp);

            prevRow.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(prevRow);

            final Runnable syncPreview = () -> {
                String fr = HerTokConfig.getProfFrame();
                String fc = HerTokConfig.getProfFrameColor();
                String nf = HerTokConfig.getProfNickFont();
                String nc = HerTokConfig.getProfNickColor();
                String vb = HerTokConfig.getProfVibe();

                if ("none".equals(fr)) {
                    frameOverlayIv.setImageDrawable(null);
                } else {
                    Drawable dr = HerProfileDecor.buildAvatarFrameDrawable(ctx, fr, fc);
                    dr.setBounds(0, 0, avBoxSz, avBoxSz);
                    frameOverlayIv.setImageDrawable(dr);
                }
                if ("mono".equals(nf)) nickPrevTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                else if ("serif".equals(nf)) nickPrevTv.setTypeface(Typeface.SERIF, Typeface.BOLD);
                else if ("bold".equals(nf) || "soft".equals(nf)) nickPrevTv.setTypeface(Typeface.DEFAULT_BOLD);
                else nickPrevTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

                int nickCol = theme.textPrimary;
                if (nc != null && !nc.isEmpty()) {
                    try {
                        nickCol = Color.parseColor(nc.startsWith("#") ? nc : ("#" + nc));
                    } catch (Throwable t) {
                        HerLog.w("HerTokStudio", "parse nick color failed", t);
                    }
                }
                nickPrevTv.setTextColor(nickCol);
                styleDescTv.setText(HerProfileDecor.shapeTitle(fr) + " · " + HerProfileDecor.colorTitle(fc));

                if (vb != null && !vb.isEmpty()) {
                    vibePillTv.setText(HerLang.tr("Вайб: ", "Vibe: ") + vb);
                    vibePillTv.setBackground(HerMaxShapes.squircleCard(
                            theme.primaryContainer, 0, theme.isMinimal() ? 6 * d : 999f));
                } else {
                    vibePillTv.setText(HerLang.tr("Нажми ниже, чтобы задать статус вайба", "Tap to set vibe status"));
                    vibePillTv.setBackground(null);
                }
            };
            vibePillTv.setOnClickListener(v -> promptTextInput(
                    HerLang.tr("Статус вайба (виден в профиле значков)", "Vibe status (visible on badge profile)"),
                    HerLang.tr("Например: В эфире / Чилл / HerTok Pro", "Example: On Air / Chilling / HerTok Pro"),
                    HerTokConfig.getProfVibe(),
                    val -> {
                        HerTokConfig.setString(HerTokConfig.KEY_PROF_VIBE, val);
                        syncPreview.run();
                    }));

            // Frame shape selector strip
            addStudioSubLabel(card, HerLang.tr("Стиль рамки аватара", "Avatar frame style"));
            final String[] frameKeys = {"none", "ring", "squircle", "hex", "wave", "neon", "prism", "crown"};
            final String[] frameLabels = {
                    HerLang.tr("Без рамки", "None"),
                    HerLang.tr("Кольцо", "Ring"),
                    HerLang.tr("Сквиркл", "Squircle"),
                    HerLang.tr("Кристалл", "Crystal"),
                    HerLang.tr("Волна", "Wave"),
                    HerLang.tr("Неон", "Neon"),
                    HerLang.tr("Призма", "Prism"),
                    HerLang.tr("Корона", "Crown")
            };
            card.addView(buildChipStrip(frameKeys, frameLabels, HerTokConfig.getProfFrame(), val -> {
                HerTokConfig.setString(HerTokConfig.KEY_PROF_FRAME, val);
                syncPreview.run();
            }));

            // Frame color selector strip
            addStudioSubLabel(card, HerLang.tr("Цвет рамки", "Frame color"));
            final String[] colKeys = {"theme", "mint", "gold", "coral", "cyan", "violet", "rose", "emerald", "ice"};
            final String[] colLabels = {
                    HerLang.tr("Как тема", "Theme"),
                    HerLang.tr("Мята", "Mint"),
                    HerLang.tr("Золото", "Gold"),
                    HerLang.tr("Коралл", "Coral"),
                    HerLang.tr("Голубой", "Cyan"),
                    HerLang.tr("Фиолет", "Violet"),
                    HerLang.tr("Розовый", "Rose"),
                    HerLang.tr("Изумруд", "Emerald"),
                    HerLang.tr("Лёд", "Ice")
            };
            card.addView(buildChipStrip(colKeys, colLabels, HerTokConfig.getProfFrameColor(), val -> {
                HerTokConfig.setString(HerTokConfig.KEY_PROF_FRAME_COLOR, val);
                syncPreview.run();
            }));

            // Nickname font selector strip
            addStudioSubLabel(card, HerLang.tr("Шрифт ника", "Nickname font"));
            final String[] fontKeys = {"normal", "bold", "mono", "serif"};
            final String[] fontLabels = {
                    HerLang.tr("Обычный", "Regular"),
                    HerLang.tr("Жирный", "Bold"),
                    HerLang.tr("Моно", "Mono"),
                    HerLang.tr("Антиква", "Serif")
            };
            card.addView(buildChipStrip(fontKeys, fontLabels, HerTokConfig.getProfNickFont(), val -> {
                HerTokConfig.setString(HerTokConfig.KEY_PROF_NICK_FONT, val);
                syncPreview.run();
            }));

            // Nickname color selector strip
            addStudioSubLabel(card, HerLang.tr("Оттенок ника", "Nickname color"));
            final String[] ncKeys = {"", "#FBBF24", "#34D399", "#38BDF8", "#FF6B8B", "#A78BFA"};
            final String[] ncLabels = {
                    HerLang.tr("Авто", "Auto"),
                    HerLang.tr("Золото", "Gold"),
                    HerLang.tr("Мята", "Mint"),
                    HerLang.tr("Небо", "Sky"),
                    HerLang.tr("Коралл", "Coral"),
                    HerLang.tr("Аметист", "Amethyst")
            };
            card.addView(buildChipStrip(ncKeys, ncLabels, HerTokConfig.getProfNickColor(), val -> {
                HerTokConfig.setString(HerTokConfig.KEY_PROF_NICK_COLOR, val);
                syncPreview.run();
            }));

            syncPreview.run();
            return card;
        }

        private void addStudioSubLabel(LinearLayout parent, String label) {
            TextView tv = new TextView(ctx);
            tv.setText(label);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tv.setTextColor(theme.textSecondary);
            tv.setPadding(Math.round(2 * d), Math.round(10 * d), 0, Math.round(5 * d));
            parent.addView(tv);
        }

        private View buildChipStrip(
                final String[] keys, final String[] labels, String initialKey, final StringConsumer onPick) {
            HorizontalScrollView hsv = new HorizontalScrollView(ctx);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            final TextView[] pills = new TextView[keys.length];
            final float rad = theme.isMinimal() ? 8 * d : 999f;

            final Runnable[] refreshRef = new Runnable[1];
            final String[] selected = {initialKey == null ? "" : initialKey};
            refreshRef[0] = () -> {
                for (int i = 0; i < pills.length; i++) {
                    boolean active = keys[i].equalsIgnoreCase(selected[0]);
                    TextView b = pills[i];
                    b.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
                    b.setTextColor(active ? theme.onPrimaryAccent : theme.textPrimary);
                    b.setBackground(HerMaxShapes.rippleRounded(
                            active ? theme.primaryAccent : theme.surfaceElevated,
                            theme.primaryContainer,
                            active ? 0 : theme.strokeSubtle,
                            (!active && theme.isMinimal()) ? Math.max(1f, 0.8f * d) : 0f,
                            rad));
                }
            };

            for (int i = 0; i < keys.length; i++) {
                final int idx = i;
                TextView p = new TextView(ctx);
                p.setText(labels[i]);
                p.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                p.setSingleLine(true);
                p.setPadding(Math.round(12 * d), Math.round(7 * d), Math.round(12 * d), Math.round(7 * d));
                p.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    HerMotion.selectBounce(p);
                    selected[0] = keys[idx];
                    refreshRef[0].run();
                    if (onPick != null) onPick.accept(keys[idx]);
                });
                pills[i] = p;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.rightMargin = Math.round(6 * d);
                row.addView(p, lp);
            }
            refreshRef[0].run();
            hsv.addView(row);
            return hsv;
        }

        // =====================================================================
        // PAGE 5: FEED FILTERS & WATERMARK-FREE DOWNLOADER
        // =====================================================================

        private void buildFeedPage() {
            addSectionHeader(body, HerLang.tr("Реклама и спонсоры", "Ads & Sponsors"));
            addToggleRowInfo(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_SHIELD,
                    theme.catBg(6), theme.catFg(6),
                    HerLang.tr("AdBlock (лента и казино)", "AdBlock (feed & spam)"),
                    HerLang.tr("Реклама, TopView и промо-посты", "Strips TikTok ads, TopView & promo spam"),
                    HerLang.tr("Фильтрует рекламные ролики TikTok, рекламные баннеры, пометки erid/#реклама и спам казино/ставок.",
                            "Blocks sponsored videos, TopView ads, promo tags, and gambling/spam overlays."),
                    HerTokConfig.isAdBlockEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_AD_BLOCK, v));
            addToggleRowInfo(body, HerMaxShapes.POS_MID,
                    HerLang.tr("HerBlock (вставки в видео)", "HerBlock (in-video sponsors)"),
                    HerLang.tr("Автопропуск спонсорских сегментов", "Auto-skips sponsor segments inside videos"),
                    HerLang.tr("Умно перематывает или глушит встроенные рекламные интеграции внутри самого ролика через базу SponsorBlock.",
                            "Skips or mutes embedded sponsor segments inside videos via SponsorBlock segments."),
                    HerTokConfig.isSponsorSkip(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SPONSOR_SKIP, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Облачная база вставок HerBlock", "HerBlock cloud segments"),
                    HerLang.tr("Автозагрузка меток сообщества", "Fetch community sponsor markers"),
                    HerTokConfig.isSponsorCloud(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SPONSOR_CLOUD, v));
            int segCnt = HerSegmentSkip.localSegmentCount() + HerSegmentSkip.getBlockedSounds().size();
            addActionRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_SHIELD,
                    theme.catBg(6), theme.catFg(6),
                    HerLang.tr("Метки и звуки HerBlock", "HerBlock marks & muted sounds"),
                    HerLang.tr("Свои отрезки и заблокированные звуки", "Custom sponsor marks & blocked sounds"),
                    segCnt > 0 ? String.valueOf(segCnt) : null,
                    () -> {
                        Activity a = activity != null ? activity : unwrapActivity(ctx);
                        if (a != null) HerSegmentSkip.showManageSegmentsSheet(a);
                    });
            addSpacer(body, 6);
            String[] sbActKeys = {"skip", "mute", "prompt"};
            String[] sbActLabels = {
                    HerLang.tr("Пропуск", "Skip"),
                    HerLang.tr("Заглушать", "Mute"),
                    HerLang.tr("Кнопка", "Prompt")
            };
            body.addView(buildSegmentedPills(sbActKeys, sbActLabels, HerTokConfig.getSponsorAction(),
                    k -> HerTokConfig.setString(HerTokConfig.KEY_SPONSOR_ACTION, k)));

            addSectionHeader(body, HerLang.tr("Скачивание без знака", "Downloads (No Watermark)"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                    theme.catBg(3), theme.catFg(3),
                    HerLang.tr("Без водяного знака TikTok", "Watermark-free downloads"),
                    HerLang.tr("Убирает логотип и открывает скрытые загрузки", "Clean video saving without logo"),
                    HerTokConfig.isWatermarkFree(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WATERMARK_FREE, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_TUNE,
                    theme.catBg(1), theme.catFg(1),
                    HerLang.tr("Меню выбора качества и MP3", "Quality & MP3 picker sheet"),
                    HerLang.tr("Выбор разрешения, аудио или кадра при сохранении", "Pick HD resolution, audio or frame on save"),
                    HerTokConfig.isDlChooserEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DL_CHOOSER, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Всегда макс. качество (HD)", "Prefer max bitrate (HD)"),
                    HerLang.tr("Высшее доступное разрешение", "Always select highest resolution stream"),
                    HerTokConfig.isPreferMaxQuality(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_PREFER_MAX_QUALITY, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_MUSIC,
                    theme.catBg(6), theme.catFg(6),
                    HerLang.tr("Разблокировать загрузки и звук", "Unlock restricted downloads"),
                    HerLang.tr("Разрешать сохранение даже при запрете автора", "Save videos & audio even when locked"),
                    HerTokConfig.isUnlockDownloads(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_UNLOCK_DOWNLOADS, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_UNLOCK_MUSIC, v);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Фото и комменты без знака", "Clean slideshow photos"),
                    HerLang.tr("Оригиналы слайдшоу и фото в комментариях", "Save slideshow & comment images cleanly"),
                    HerTokConfig.isRemovePhotoWm(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_REMOVE_PHOTO_WM, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_REMOVE_COMMENT_WM, v);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Сортировать в подпапки", "Sort into subfolders"),
                    HerLang.tr("Video, Audio и Slides внутри HerTok", "Split Video, Audio & Slides folders"),
                    HerTokConfig.isDlSubfolders(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DL_SUBFOLDERS, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Сохранять в Download/HerTok", "Save into Download/HerTok"),
                    HerLang.tr("Общая папка загрузок Android", "Store files in Downloads instead of Movies"),
                    HerTokConfig.isDlToDownloads(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DL_TO_DOWNLOADS, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Копировать @автора и описание", "Copy @author & caption"),
                    HerLang.tr("Автоматически помещает текст в буфер", "Automatically copy caption when saving"),
                    HerTokConfig.isDlCopyMeta(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DL_COPY_META, v));
            addToggleRow(body, HerMaxShapes.POS_BOT,
                    HerLang.tr("Очищать трекинг в ссылках", "Strip link tracking"),
                    HerLang.tr("Убирает параметры слежки при копировании", "Clean tracking query params from shared URLs"),
                    HerTokConfig.isCleanLinks(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_CLEAN_LINKS, v));

            addSectionHeader(body, HerLang.tr("Фильтры ленты и чистота", "Feed Filters"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerLang.tr("Скрывать LIVE-эфиры", "Hide LIVE streams"),
                    HerLang.tr("Убирает прямые трансляции из рекомендаций", "Remove LIVE cards from For You feed"),
                    HerTokConfig.isHideLive(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_LIVE, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрывать фото-слайдшоу", "Hide photo carousels"),
                    HerLang.tr("Только видео-ролики в ленте", "Keep video posts only in feed"),
                    HerTokConfig.isHidePhotos(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_PHOTOS, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрывать сторис и репосты", "Hide Stories & Reposts"),
                    HerLang.tr("Убирает истории и чужие репосты", "Filter Stories and reposted videos"),
                    HerTokConfig.isHideStories(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_STORIES, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_REPOSTS, v);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Анти-повтор видео", "Anti-repeat feed"),
                    HerLang.tr("Не показывать уже просмотренные ролики", "Skip videos you have already watched"),
                    HerTokConfig.isAntiRepeat(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_ANTI_REPEAT, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_CALENDAR,
                    theme.catBg(5), theme.catFg(5),
                    HerLang.tr("Точная дата публикации", "Show exact post date & region"),
                    HerLang.tr("Показывать дату загрузки и флаг страны", "Display upload date badge & origin flag"),
                    HerTokConfig.isShowDates(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SHOW_DATES, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Скругление превью-карточек (8dp)", "Rounded grid cards (8dp)"),
                    HerLang.tr("Мягкие углы у плиток в профиле и поиске", "Smooth corners in profile & search grids"),
                    HerTokConfig.isCardCorners(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_CARD_CORNERS, v));

            addSectionHeader(body, HerLang.tr("Умный фильтр контента", "Keyword Blacklist"));
            String[] blTokens = HerTokConfig.getBlacklistTokens();
            String blSub = blTokens.length == 0
                    ? HerLang.tr("Слова, #хештеги и @авторы через запятую", "Blocked words, #tags or @handles")
                    : (HerLang.tr("Активно слов: ", "Active words: ") + blTokens.length + " (" + HerTokConfig.getBlacklistRaw() + ")");
            addActionRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_CLOSE,
                    theme.catBg(4), theme.catFg(4),
                    HerLang.tr("Чёрный список слов и хештегов", "Keyword & tag blacklist"),
                    blSub, blTokens.length > 0 ? String.valueOf(blTokens.length) : null,
                    () -> promptTextInput(
                            HerLang.tr("Чёрный список ленты", "Feed blacklist"),
                            HerLang.tr("Слова, #хештеги или ники через запятую", "Words, #tags or @handles separated by comma"),
                            HerTokConfig.getBlacklistRaw(),
                            val -> {
                                HerTokConfig.setString(HerTokConfig.KEY_BLACKLIST, val);
                                renderPage(PAGE_FEED, 0f);
                            }));

            int minLikesVal = Math.min(50000, Math.max(0, HerTokConfig.getMinLikes()));
            String offStr = HerLang.tr("Выкл", "Off");
            String anyStr = HerLang.tr("Любой", "Any");
            addSliderRow(body, HerMaxShapes.POS_MID, HerLang.tr("Мин. лайков для показа", "Minimum likes"),
                    minLikesVal == 0 ? offStr : (minLikesVal >= 1000 ? ((minLikesVal / 1000) + "K") : String.valueOf(minLikesVal)),
                    0, 50, minLikesVal / 1000, val -> {
                        int actual = val * 1000;
                        HerTokConfig.setInt(HerTokConfig.KEY_MIN_LIKES, actual);
                        return actual == 0 ? offStr : (val + "K");
                    });

            int maxAgeVal = Math.min(720, Math.max(0, HerTokConfig.getMaxAgeHours()));
            addSliderRow(body, HerMaxShapes.POS_MID, HerLang.tr("Макс. возраст видео", "Max video age"),
                    maxAgeVal == 0 ? anyStr : (maxAgeVal >= 24 ? ((maxAgeVal / 24) + HerLang.tr(" дн.", " d")) : (maxAgeVal + HerLang.tr(" ч", " h"))),
                    0, 30, maxAgeVal / 24, val -> {
                        int hours = val * 24;
                        HerTokConfig.setInt(HerTokConfig.KEY_MAX_AGE_HOURS, hours);
                        return val == 0 ? anyStr : (val + HerLang.tr(" дн.", " d"));
                    });

            int minDur = Math.min(60, Math.max(0, HerTokConfig.getMinDurationSec()));
            addSliderRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Мин. длительность видео", "Min duration"),
                    minDur == 0 ? HerLang.tr("Любая", "Any") : (minDur + HerLang.tr(" сек", " s")),
                    0, 60, minDur, val -> {
                        int snapped = (val / 5) * 5;
                        HerTokConfig.setInt(HerTokConfig.KEY_MIN_DURATION_SEC, snapped);
                        return snapped == 0 ? HerLang.tr("Любая", "Any") : (snapped + HerLang.tr(" сек", " s"));
                    });
        }

        private void showRightRailSheet() {
            if (activity == null || activity.isFinishing()) return;
            Dialog dlg = HerMaxSheet.createDialog(activity, true);
            LinearLayout sheet = HerMaxSheet.makeSheetSurface(activity, theme, true);
            HerMaxSheet.addHeader(sheet, theme,
                    HerLang.tr("Правая панель в ленте", "Right Video Rail"),
                    HerLang.tr("Выбери кнопки, которые нужно скрыть с экрана", "Select icons to hide from video overlay"));

            LinearLayout box = new LinearLayout(activity);
            box.setOrientation(LinearLayout.VERTICAL);
            addToggleRow(box, HerMaxShapes.POS_TOP, HerLang.tr("Скрыть лайк", "Hide Like button"),
                    null, HerTokConfig.isHideDigg(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_DIGG, v));
            addToggleRow(box, HerMaxShapes.POS_MID, HerLang.tr("Скрыть комментарии", "Hide Comments button"),
                    null, HerTokConfig.isHideCommentBtn(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_COMMENT_BTN, v));
            addToggleRow(box, HerMaxShapes.POS_MID, HerLang.tr("Скрыть избранное", "Hide Bookmark button"),
                    null, HerTokConfig.isHideFavBtn(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_FAV_BTN, v));
            addToggleRow(box, HerMaxShapes.POS_BOT, HerLang.tr("Скрыть «Поделиться»", "Hide Share button"),
                    null, HerTokConfig.isHideShareBtn(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_SHARE_BTN, v));
            sheet.addView(box);

            TextView closeBtn = HerMaxSheet.makePillBtn(activity, theme, HerLang.tr("Готово", "Done"), 1, v -> dlg.dismiss());
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = Math.round(10 * d);
            sheet.addView(closeBtn, clp);

            HerMotion.rise(sheet);
            HerMaxSheet.present(dlg, sheet, true);
        }

        // =====================================================================
        // PAGE 6: PLAYER, 120Hz, AMBILIGHT, GESTURES, SPEED & EYE COMFORT
        // =====================================================================

        private void buildPlayerPage() {
            addSectionHeader(body, HerLang.tr("Фоновый звук и Режим подкаста", "Background Audio & Podcast"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_VOLUME,
                    theme.catBg(3), theme.catFg(3),
                    HerLang.tr("Фоновое воспроизведение (Подкаст)", "Background playback (Podcast)"),
                    HerLang.tr("Звук роликов играет при сворачивании и с выключенным экраном",
                            "Keep audio playing in background and with screen off"),
                    HerTokConfig.isBgAudioEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_BG_AUDIO, v);
                        if (!v) HerBackgroundAudio.stop(ctx);
                    });
            addActionRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_MUSIC,
                    theme.catBg(6), theme.catFg(6),
                    HerLang.tr("Медиатека HerMusic (", "HerMusic Library (") + HerMusicHub.count() + ")",
                    HerBackgroundAudio.statusSummary(),
                    HerBackgroundAudio.isPlaying()
                            ? HerLang.tr("Играет", "Playing")
                            : HerLang.tr("Открыть", "Open"),
                    () -> {
                        Activity a = activity != null ? activity : unwrapActivity(ctx);
                        if (a != null) HerMusicHub.showMusicHubSheet(a);
                    });
            addActionRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_CLOCK,
                    theme.catBg(2), theme.catFg(2),
                    HerLang.tr("Очередь «Посмотреть позже» фоном", "Play Watch Later as podcast"),
                    HerLang.tr("В очереди роликов: ", "Queued items: ") + HerWatchLater.count(),
                    HerWatchLater.count() > 0 ? String.valueOf(HerWatchLater.count()) : null,
                    () -> {
                        Activity a = activity != null ? activity : unwrapActivity(ctx);
                        if (a != null) HerWatchLater.showSheet(a);
                    });

            addSectionHeader(body, HerLang.tr("Плавность, Ambilight и перемотка", "Refresh Rate, Ambilight & Seekbar"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_BOLT,
                    theme.catBg(5), theme.catFg(5),
                    HerLang.tr("Макс. частота 120 Гц", "Lock max display refresh (120 Hz)"),
                    HerLang.tr("Фиксирует максимальную герцовку экрана в TikTok",
                            "Force highest screen refresh rate inside TikTok"),
                    HerTokConfig.isLockHighHz(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_LOCK_HIGH_HZ, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_SPARK,
                    theme.catBg(0), theme.catFg(0),
                    HerLang.tr("Живой Cinema Ambilight", "Cinema Ambilight edges"),
                    HerLang.tr("Мягкая подсветка краёв экрана цветами видео",
                            "Soft edge lighting matched to current video colors"),
                    HerTokConfig.isAmbientGlow(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_AMBIENT_GLOW, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Автоскролл после видео", "Auto-scroll to next video"),
                    HerLang.tr("Автоматически перелистывает ролик по окончании",
                            "Automatically swipe next when video ends"),
                    HerTokConfig.isAutoScroll(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_AUTO_SCROLL, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Всегда показывать полосу перемотки", "Always show seekbar"),
                    HerLang.tr("Полоса прогресса видна даже на коротких видео",
                            "Display scrub bar even on short clips"),
                    HerTokConfig.isAlwaysSeekbar(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_ALWAYS_SEEKBAR, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_PLAY,
                    theme.catBg(4), theme.catFg(4),
                    HerLang.tr("Волновая полоса плеер-бара", "Animated wavy seekbar"),
                    HerLang.tr("Плавная волна прогресса в цветах темы",
                            "Smooth theme-colored wave seekbar overlay"),
                    HerTokConfig.isWavySeek(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WAVY_SEEK, v));

            addSectionHeader(body, HerLang.tr("Скорость и перемотка", "Playback Speed"));
            int defSp = Math.round(HerTokConfig.getDefaultSpeed() * 100f);
            addSliderRow(body, HerMaxShapes.POS_TOP, HerLang.tr("Скорость по умолчанию", "Default playback speed"),
                    String.format(Locale.US, "%.2f×", HerTokConfig.getDefaultSpeed()),
                    75, 250, defSp, val -> {
                        float sp = Math.round(val / 5f) * 0.05f;
                        HerTokConfig.setFloat(HerTokConfig.KEY_DEFAULT_SPEED, sp);
                        return String.format(Locale.US, "%.2f×", sp);
                    });
            int holdSp = Math.round(HerTokConfig.getHoldSpeed() * 100f);
            addSliderRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Скорость при удержании", "Long-press hold speed"),
                    String.format(Locale.US, "%.2f×", HerTokConfig.getHoldSpeed()),
                    125, 400, holdSp, val -> {
                        float sp = Math.round(val / 25f) * 0.25f;
                        HerTokConfig.setFloat(HerTokConfig.KEY_HOLD_SPEED, sp);
                        return String.format(Locale.US, "%.2f×", sp);
                    });

            addSectionHeader(body, HerLang.tr("Жесты и быстрые инструменты", "Gestures & Tools"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_TUNE,
                    theme.catBg(3), theme.catFg(3),
                    HerLang.tr("Плавающая кнопка меню в ленте", "Floating tool orb on feed"),
                    HerLang.tr("Быстрый доступ к скорости, X-Ray и загрузчику",
                            "Quick access to speed, X-Ray, lock & downloader"),
                    HerTokConfig.isFloatingTool(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_FLOATING_TOOL, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Жесты яркости и громкости по краям", "Edge brightness & volume swipes"),
                    HerLang.tr("Свайп по левому или правому краю экрана",
                            "Swipe vertically along screen edges"),
                    HerTokConfig.isEdgeSwipes(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_EDGE_SWIPES, v));
            addToggleRow(body, HerMaxShapes.POS_BOT,
                    HerLang.tr("Двойной тап по краям (перемотка)", "Double-tap edge seek"),
                    HerLang.tr("Двойное нажатие слева или справа перематывает видео",
                            "Double-tap left or right side to skip forward/back"),
                    HerTokConfig.isTouchZones(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_TOUCH_ZONES, v));

            addSpacer(body, 6);
            String[] seekKeys = {"5", "10", "15"};
            String[] seekLabels = {
                    HerLang.tr("Шаг 5 сек", "Step 5s"),
                    HerLang.tr("Шаг 10 сек", "Step 10s"),
                    HerLang.tr("Шаг 15 сек", "Step 15s")
            };
            body.addView(buildSegmentedPills(seekKeys, seekLabels, String.valueOf(HerTokConfig.getDtapSeekSec()), k -> {
                try {
                    HerTokConfig.setInt(HerTokConfig.KEY_DTAP_SEEK_SEC, Integer.parseInt(k));
                } catch (Throwable t) {
                    HerLog.w("HerTokStudio", "parse dtap seek sec failed", t);
                }
            }));

            addSectionHeader(body, HerLang.tr("Звук и защита глаз", "Audio & Eye Comfort"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_VOLUME,
                    theme.catBg(1), theme.catFg(1),
                    HerLang.tr("Тихий запуск TikTok", "Mute on app launch"),
                    HerLang.tr("Выключать звук медиа при открытии приложения",
                            "Start feed muted when opening TikTok"),
                    HerTokConfig.isMuteOnLaunch(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_MUTE_ON_LAUNCH, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Отключить слепящий HDR", "Disable bright HDR boost"),
                    HerLang.tr("Убирает резкие вспышки яркости на HDR-видео",
                            "Prevent sudden screen brightness spikes on HDR clips"),
                    HerTokConfig.isDisableHdr(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DISABLE_HDR, v));
            addToggleRow(body, HerMaxShapes.POS_MID,
                    HerLang.tr("Ограничитель громкости + мягкий старт", "Volume limiter + fade-in"),
                    HerLang.tr("Защищает слух от резких скачков звука",
                            "Cap loud bursts and fade volume in gently"),
                    HerTokConfig.isAudioLimiter(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_AUDIO_LIMITER, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_AUDIO_FADE_IN, v);
                    });
            int limPct = Math.max(25, Math.min(100, HerTokConfig.getAudioLimitPct()));
            addSliderRow(body, HerMaxShapes.POS_MID, HerLang.tr("Потолок громкости", "Max volume cap"),
                    limPct + "%", 25, 100, limPct, val -> {
                        int snapped = Math.round(val / 5f) * 5;
                        HerTokConfig.setInt(HerTokConfig.KEY_AUDIO_LIMIT_PCT, snapped);
                        return snapped + "%";
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_MOON,
                    theme.catBg(2), theme.catFg(2),
                    HerLang.tr("Ночной фильтр глаз", "Night eye-comfort tint"),
                    HerLang.tr("Мягкое тёплое янтарное затемнение в темноте",
                            "Warm amber overlay for comfortable dark viewing"),
                    HerTokConfig.isBurnEye(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_BURN_EYE, v);
                        if (activity != null) HerNightFilter.applyToActivity(activity);
                    });
            int warmLvl = Math.max(10, Math.min(75, HerTokConfig.getBurnEyeLevel()));
            addSliderRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Интенсивность тёплого фильтра", "Warm tint intensity"),
                    warmLvl + "%", 10, 75, warmLvl, val -> {
                        int snapped = Math.round(val / 5f) * 5;
                        HerTokConfig.setInt(HerTokConfig.KEY_BURN_EYE_LEVEL, snapped);
                        if (activity != null && HerTokConfig.isBurnEye()) {
                            HerNightFilter.applyToActivity(activity);
                        }
                        return snapped + "%";
                    });
        }

        // =====================================================================
        // PAGE 7: GHOST PRIVACY & COMMENTS
        // =====================================================================

        private void buildPrivacyPage() {
            // Live interactive Anti-Delete DM chat preview
            final HerTokGhost.AntiDeletePreview antiDelPreview = HerTokGhost.createAntiDeletePreview(ctx, theme);
            LinearLayout.LayoutParams adpLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            adpLp.bottomMargin = Math.round(10 * d);
            body.addView(antiDelPreview.root, adpLp);

            String[] recStyleKeys = {"gray_trash", "badge_red", "strike"};
            String[] recStyleLabels = {
                    HerLang.tr("Серый + корзинка", "Gray + trash"),
                    HerLang.tr("Красный тег", "Red badge"),
                    HerLang.tr("Зачёркнутый", "Strikethrough")
            };
            body.addView(buildSegmentedPills(recStyleKeys, recStyleLabels, HerTokConfig.getRecalledStyle(), key -> {
                HerTokConfig.setString(HerTokConfig.KEY_RECALLED_STYLE, key);
                antiDelPreview.update(true);
            }));
            addSpacer(body, 6);

            addSectionHeader(body, HerLang.tr("Режим невидимки и анти-отмена", "Ghost Mode & Anti-Unsend"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_EYE,
                    theme.catBg(6), theme.catFg(6),
                    HerLang.tr("Скрыть прочтение в ЛС", "Hide DM read receipts"),
                    HerLang.tr("Собеседник не увидит галочку «Прочитано»",
                            "Sender won't see when you read messages"),
                    HerTokConfig.isGhostRead(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_READ, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрыть «Печатает…»", "Hide typing indicator"),
                    HerLang.tr("Не отправлять статус набора сообщения",
                            "Don't send typing status in DMs"),
                    HerTokConfig.isGhostTyping(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_TYPING, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрыть просмотр профилей", "Hide profile views"),
                    HerLang.tr("Блокирует отправку визитов на чужие аккаунты",
                            "Block profile visit history signals"),
                    HerTokConfig.isGhostProfile(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_PROFILE, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Скрыть просмотр историй", "Hide story views"),
                    HerLang.tr("Смотри сторис незаметно для автора",
                            "Watch Stories anonymously"),
                    HerTokConfig.isGhostStory(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_STORY, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_LOCK,
                    theme.catBg(0), theme.catFg(0),
                    HerLang.tr("Анти-отмена сообщений", "Anti-unsend messages"),
                    HerLang.tr("Сохраняет сообщения после «Отменить отправку» в ЛС",
                            "Keep messages visible after Unsend in DMs"),
                    HerTokConfig.isKeepRecalled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_KEEP_RECALLED, v);
                        antiDelPreview.update(true);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Время отмены в сообщении", "Show unsend timestamp"),
                    HerLang.tr("Добавляет время, когда отменили отправку",
                            "Append exact time message was unsent"),
                    HerTokConfig.isRecalledShowTime(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_RECALLED_SHOW_TIME, v);
                        antiDelPreview.update(true);
                    });
            int recCnt = HerTokGhost.recalledArchiveCount();
            addActionRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_TRASH,
                    theme.catBg(5), theme.catFg(5),
                    HerLang.tr("Журнал отменённых сообщений", "Unsent messages archive"),
                    HerLang.tr("Спасённые тексты и медиа ЛС с быстрым копированием",
                            "Saved unsent DM texts & media with quick copy"),
                    recCnt > 0 ? String.valueOf(recCnt) : HerLang.tr("Пусто", "Empty"),
                    () -> {
                        Activity a = activity != null ? activity : HerMaxSheet.unwrapActivity(ctx);
                        if (a != null) HerPluginsHubView.showDeletedMessagesArchiveSheet(a, theme);
                    });

            addSectionHeader(body, HerLang.tr("Комментарии", "Comments"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_INBOX,
                    theme.catBg(1), theme.catFg(1),
                    HerLang.tr("Кастомное меню по удержанию", "Custom long-press menu"),
                    HerLang.tr("Выключено по умолчанию для нативного меню TikTok",
                            "Off by default to keep stock TikTok comment menu"),
                    HerTokConfig.isCommentCopy(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_COMMENT_COPY, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Сохранять фото и стикеры", "Save photos & stickers"),
                    HerLang.tr("Скачивание картинок без водяного знака",
                            "Download comment images and stickers cleanly"),
                    HerTokConfig.isSaveStickers(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SAVE_STICKERS, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Голосовые и фото в комментариях", "Voice & photo comments"),
                    HerLang.tr("Включает расширенные функции комментариев",
                            "Enable voice, image & translation comment options"),
                    HerTokConfig.isVoiceComments(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_VOICE_COMMENTS, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_COMMENT_PHOTOS, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_TRANSLATE_COMMENTS, v);
                    });

            addSectionHeader(body, HerLang.tr("Звонки и группы", "Calls & Group Chats"));
            addToggleRow(body, HerMaxShapes.POS_SINGLE, HerMaxShapes.GlyphDrawable.ICON_FRIENDS,
                    theme.catBg(3), theme.catFg(3),
                    HerLang.tr("Разблокировать звонки и группы", "Unlock calls & groups"),
                    HerLang.tr("Включает аудио/видеозвонки во всех регионах",
                            "Enable voice/video calls and group chats everywhere"),
                    HerTokConfig.isUnlockCallsAndGroups(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_UNLOCK_CALLS_GROUPS, v));
        }

        // =====================================================================
        // PAGE 8: SCREEN EDITOR, REGION SPOOF & SYSTEM
        // =====================================================================

        private void buildSystemPage() {
            addSectionHeader(body, HerLang.tr("Регион ленты", "Feed Region"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_GLOBE,
                    theme.catBg(3), theme.catFg(3),
                    HerLang.tr("Включить смену региона", "Enable region spoof"),
                    HerLang.tr("Обходит региональные ограничения ленты", "Bypass regional feed locks & SIM checks"),
                    HerTokConfig.isRegionEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_REGION_ENABLED, v);
                        renderPage(PAGE_SYSTEM, 0f);
                    });
            HerTokConfig.RegionPreset curReg = HerTokConfig.findRegionByIso(HerTokConfig.getRegionIso());
            String regTitle = curReg != null
                    ? (curReg.flag() + " · " + curReg.displayName() + " (" + curReg.carrierName + ")")
                    : HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT);
            addActionRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Страна: ", "Country: ") + regTitle,
                    HerLang.tr("Нажми для выбора страны (перезапуск TikTok)", "Tap to pick country (restart to apply)"),
                    this::showRegionPickerSheet);

            addSectionHeader(body, HerLang.tr("Котики Her", "Her Cats"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_SPARK,
                    theme.catBg(5), theme.catFg(5),
                    HerLang.tr("Котики поверх экрана", "Screen overlay cats"),
                    HerLang.tr("Физические котики с гравитацией", "Interactive cats with gravity & toss"),
                    HerTokConfig.isCatsEnabled(), v -> {
                        if (v) {
                            HerCatPlayground.summonCats(activity, Math.max(1, HerTokConfig.getCatsCount()));
                        } else {
                            HerCatPlayground.banishAll(activity);
                        }
                        renderPage(PAGE_SYSTEM, 0f);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Реакция на тряску телефона", "Shake reaction"),
                    HerLang.tr("Подпрыгивают при тряске устройства", "Bounce and react when phone shakes"),
                    HerTokConfig.isCatsShakeEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_SHAKE, v));
            addActionRow(body, HerMaxShapes.POS_BOT, HerLang.tr("Настроить котов", "Customize cats"),
                    HerLang.tr("Количество, размер и лунная гравитация", "Count, size & moon gravity"),
                    this::showCatsControlSheet);

            addSectionHeader(body, HerLang.tr("Система и резервные копии", "System & Backups"));
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_COG,
                    theme.catBg(0), theme.catFg(0),
                    HerLang.tr("Вкладка HerTok в настройках TikTok", "Show HerTok tab in Settings"),
                    HerLang.tr("Верхний переключатель TikTok / HerTok", "Embedded switcher at top of Settings"),
                    HerTokConfig.isStudioRowEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_STUDIO_ROW, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_BELL,
                    theme.catBg(4), theme.catFg(4),
                    HerLang.tr("Блокировать запрос уведомлений", "Block push prompt popups"),
                    HerLang.tr("Убирает навязчивые баннеры push-уведомлений", "Suppress nagging notification dialogs"),
                    HerTokConfig.isBlockPushNag(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_BLOCK_PUSH_NAG, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Вход через Google в браузере", "Browser Google Sign-In fallback"),
                    HerLang.tr("Отключает OneTap/Passkey для стабильного входа", "Fixes Google sign-in on modded APK"),
                    HerTokConfig.isGoogleAuthFallback(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_GOOGLE_AUTH_FALLBACK, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Безопасный вход (пауза региона)", "Safe login (auto-pause SIM spoof)"),
                    HerLang.tr("Временно отключает регион на экранах входа", "Pauses carrier spoof on login screens"),
                    HerTokConfig.isSafeLoginMode(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SAFE_LOGIN_MODE, v));
            addActionRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_REFRESH,
                    theme.catBg(5), theme.catFg(5),
                    HerLang.tr("Сбросить всё к оригинальному TikTok", "Reset everything to stock TikTok"),
                    HerLang.tr("Выключает док и фильтры с бэкапом в слот #1", "Disables tweaks while saving preset backup"),
                    "Stock",
                    this::confirmResetToStockTikTok);
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Тактильный отклик", "Haptic feedback"),
                    HerLang.tr("Мягкая вибрация при нажатиях", "Tactile click vibration on controls"),
                    HerTokConfig.isHapticsEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HAPTIC_ENGINE, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerLang.tr("Экономия ресурсов", "Low-power performance mode"),
                    HerLang.tr("Упрощает эффекты для слабых устройств", "Disables heavy shaders on older devices"),
                    HerTokConfig.isWeakPhoneMode(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WEAK_PHONE, v));
            addActionRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_COPY,
                    theme.catBg(1), theme.catFg(1),
                    HerLang.tr("Скопировать код настроек", "Copy settings backup code"),
                    HerLang.tr("Экспорт конфигурации в буфер обмена", "Export settings JSON preset to clipboard"), null,
                    () -> {
                        String code = HerTokConfig.encodePresetUri("hertok");
                        copyToClipboard("hertok_preset", code, HerLang.tr("Код настроек скопирован", "Settings code copied"));
                    });
            addActionRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_REFRESH,
                    theme.catBg(6), theme.catFg(6),
                    HerLang.tr("Центр обновлений HerTok", "HerTok Updates (OTA)"),
                    "HerTok " + HerTokUpdater.CURRENT_VERSION + " · SHA-256",
                    HerTokUpdater.CURRENT_VERSION,
                    () -> {
                        if (activity != null) {
                            HerTokUpdater.showUpdateSheet(activity);
                        }
                    });
        }

        // =====================================================================
        // PAGE 10: CLEAN-ROOM PLUGINS HUB (HerPlugins Platform)
        // =====================================================================

        private HerPluginsHubView.HostActions makePluginsHostActions() {
            return new HerPluginsHubView.HostActions() {
                @Override
                public void pickPluginFile() {
                    Activity a = activity != null ? activity : HerMaxSheet.unwrapActivity(ctx);
                    if (a instanceof HerTokStudioActivity) {
                        try {
                            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                            pick.addCategory(Intent.CATEGORY_OPENABLE);
                            pick.setType("*/*");
                            a.startActivityForResult(pick, REQ_PICK_PLUGIN_FILE);
                        } catch (Throwable t) {
                            Toast.makeText(ctx,
                                    HerLang.tr("Не удалось открыть выбор файла: ", "Could not open file picker: ") + t.getMessage(),
                                    Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        // Opened from embedded TikTok Settings tab: launch full Studio directly on Plugins tab
                        Intent i = new Intent(ctx, HerTokStudioActivity.class);
                        i.setData(Uri.parse("hertok://plugins"));
                        if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        ctx.startActivity(i);
                        Toast.makeText(ctx,
                                HerLang.tr("Открыта полная студия для выбора файла", "Opened full Studio to pick file"),
                                Toast.LENGTH_SHORT).show();
                    }
                }

                @Override
                public void refreshStudio() {
                    refreshThemeAndPage(true);
                }
            };
        }

        private void buildPluginsPage() {
            Activity a = activity != null ? activity : HerMaxSheet.unwrapActivity(ctx);
            HerPluginsHubView.buildPluginsPage(ctx, a, theme, body, makePluginsHostActions());
        }

        private void confirmResetToStockTikTok() {
            Activity a = activity != null ? activity : HerMaxSheet.unwrapActivity(ctx);
            if (a == null || a.isFinishing()) {
                HerTokConfig.resetToStockTikTok();
                Toast.makeText(ctx,
                        HerLang.tr("Настройки сброшены к оригинальному TikTok", "Reset to stock TikTok settings"),
                        Toast.LENGTH_LONG).show();
                refreshThemeAndPage(true);
                return;
            }
            HerMaxSheet.showMessageDialog(
                    a, theme,
                    HerLang.tr("Сбросить к оригинальному TikTok?", "Reset to stock TikTok?"),
                    HerLang.tr(
                            "Кастомный док, цвета, фильтры ленты и плагины будут выключены — TikTok станет как оригинал.\n\nТекущие настройки автоматически сохранятся в Пресет #1, чтобы ты мог вернуть их в любой момент.",
                            "Custom dock, colors, feed filters & plugins will be turned off so TikTok behaves like stock.\n\nCurrent settings are automatically backed up to Preset #1 so you can restore anytime."),
                    HerLang.tr("Сбросить", "Reset"),
                    () -> {
                        HerTokConfig.resetToStockTikTok();
                        Toast.makeText(ctx,
                                HerLang.tr("Сброшено к оригиналу (бэкап в Пресет #1)", "Reset to stock (backed up to Preset #1)"),
                                Toast.LENGTH_LONG).show();
                        refreshThemeAndPage(true);
                    },
                    HerLang.tr("Отмена", "Cancel"), null);
        }

        // =====================================================================
        // PAGE 9: WATCH HISTORY BROWSER (Thumbnails, Filter Chips, Download, Delete)
        // =====================================================================

        private void buildHistoryPage() {
            int wbMin = HerTokWellbeing.getTodayMinutes(ctx);
            int wbVid = HerTokWellbeing.getTodayVideos(ctx);
            addActionRow(body, HerMaxShapes.POS_SINGLE, HerMaxShapes.GlyphDrawable.ICON_CLOCK,
                    theme.catBg(0), theme.catFg(0),
                    HerLang.tr("Экранное время и таймер", "Screen Time & Break Timer"),
                    HerLang.tr("Сегодня: ", "Today: ") + HerTokWellbeing.formatMinutesLabel(wbMin)
                            + " · " + wbVid + HerLang.tr(" рол.", " vids"),
                    HerLang.tr("График", "Stats"),
                    this::showWellbeingSheet);

            addSpacer(body, 6);
            addToggleRow(body, HerMaxShapes.POS_SINGLE,
                    HerLang.tr("Сохранять историю просмотров", "Record watch history"),
                    HerLang.tr("Локальный журнал видео с обложками", "Save watched videos locally with thumbnails"),
                    HerTokConfig.isWatchHistoryEnabled(),
                    v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WATCH_HISTORY, v));

            addSpacer(body, 10);
            final LinearLayout listHost = new LinearLayout(ctx);
            listHost.setOrientation(LinearLayout.VERTICAL);

            final Runnable[] renderListRef = new Runnable[1];
            LinearLayout searchBox = buildSearchBarView(
                    HerLang.tr("Поиск по автору или тексту", "Search author, sound or caption"),
                    historyQuery, q -> {
                        historyQuery = q;
                        if (renderListRef[0] != null) renderListRef[0].run();
                    });
            LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sbLp.bottomMargin = Math.round(8 * d);
            body.addView(searchBox, sbLp);

            // History filter chips
            String[] fKeys = {
                String.valueOf(HerTokHistory.FILTER_ALL),
                String.valueOf(HerTokHistory.FILTER_TODAY),
                String.valueOf(HerTokHistory.FILTER_PHOTOS),
                String.valueOf(HerTokHistory.FILTER_LONG)
            };
            String[] fLabels = {
                    HerLang.tr("Все", "All"),
                    HerLang.tr("Сегодня", "Today"),
                    HerLang.tr("Фото", "Photos"),
                    HerLang.tr("> 30 сек", "> 30s")
            };
            View fBar = buildSegmentedPills(fKeys, fLabels, String.valueOf(historyFilter), k -> {
                try {
                    historyFilter = Integer.parseInt(k);
                } catch (Throwable t) {
                    HerLog.w("HerTokStudio", "parse historyFilter failed", t);
                }
                if (renderListRef[0] != null) renderListRef[0].run();
            });
            LinearLayout.LayoutParams fbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fbLp.bottomMargin = Math.round(10 * d);
            body.addView(fBar, fbLp);

            body.addView(listHost, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            renderListRef[0] = () -> {
                listHost.removeAllViews();
                List<HerTokHistory.Entry> items = HerTokHistory.getFiltered(historyQuery, historyFilter);
                if (items.isEmpty()) {
                    addInfoCard(listHost,
                            historyQuery.trim().isEmpty() && historyFilter == HerTokHistory.FILTER_ALL
                                    ? HerLang.tr("История пока пуста", "History is empty")
                                    : HerLang.tr("Ничего не найдено", "No matches"),
                            historyQuery.trim().isEmpty() && historyFilter == HerTokHistory.FILTER_ALL
                                    ? HerLang.tr("Просмотренные ролики из ленты появятся здесь — их можно пересмотреть или скачать без знака.",
                                            "Watched feed videos will appear here for re-opening or watermark-free download.")
                                    : HerLang.tr("Попробуй сменить фильтр или запрос.", "Try another filter or search term."));
                    return;
                }
                int limit = Math.min(items.size(), 90);
                addSectionHeader(listHost, HerLang.tr("Недавние видео (", "Recent videos (") + items.size() + ")");
                SimpleDateFormat sdf = new SimpleDateFormat("dd.MM · HH:mm", Locale.getDefault());
                for (int i = 0; i < limit; i++) {
                    final HerTokHistory.Entry entry = items.get(i);
                    int pos = groupPos(i, limit);
                    final String who = !entry.handle.isEmpty()
                            ? ("@" + entry.handle)
                            : (!entry.author.isEmpty() ? entry.author : (HerLang.tr("Видео ", "Video ") + entry.aid));
                    addHistoryThumbRow(listHost, pos, entry, who, sdf,
                            () -> showHistoryEntryActions(entry, who, () -> renderListRef[0].run()));
                }
                if (historyQuery.trim().isEmpty() && historyFilter == HerTokHistory.FILTER_ALL) {
                    addSpacer(listHost, 12);
                    addActionButton(listHost, HerLang.tr("Очистить историю просмотров", "Clear watch history"), false, () -> {
                        HerTokHistory.clear();
                        HerMaxSheet.showFloatingBanner(ctx,
                                HerLang.tr("История очищена", "History cleared"),
                                HerLang.tr("Локальный список удалён", "Local watch log cleared"),
                                HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
                        renderListRef[0].run();
                    });
                }
            };
            renderListRef[0].run();
        }

        private void addHistoryThumbRow(
                LinearLayout parent, int pos, final HerTokHistory.Entry entry, final String who,
                SimpleDateFormat sdf, final Runnable onOpen) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            float divInset = theme.isIosGlass() ? 70f : (theme.isMinimal() ? 66f : 16f);
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, divInset));
            row.setPadding(Math.round(13 * d), Math.round(10 * d), Math.round(13 * d), Math.round(10 * d));

            // 9:16 rounded cover thumbnail
            int tw = Math.round(44 * d);
            int th = Math.round(60 * d);
            float thumbRad = theme.isMinimal() ? 7 * d : (theme.isIosGlass() ? 10 * d : 12 * d);
            FrameLayout thumbBox = new FrameLayout(ctx);
            thumbBox.setBackground(HerMaxShapes.squircleCard(
                    theme.isDark ? 0xFF252730 : 0xFFE5E7EF, theme.strokeSubtle, thumbRad));

            ImageView ph = new ImageView(ctx);
            ph.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    entry.photoCount > 0 ? HerMaxShapes.GlyphDrawable.ICON_LAYERS : HerMaxShapes.GlyphDrawable.ICON_PLAY,
                    theme.primaryAccent, !theme.isMinimal()));
            thumbBox.addView(ph, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));

            ImageView coverIv = new ImageView(ctx);
            coverIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumbBox.addView(coverIv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (!entry.coverUrl.isEmpty()) {
                HerMaxSheet.loadRoundedThumbAsync(coverIv, entry.coverUrl, Math.round(130 * d), thumbRad);
            }

            if (entry.durationSec > 0 || entry.photoCount > 0) {
                TextView durTag = new TextView(ctx);
                durTag.setText(entry.photoCount > 0
                        ? (entry.photoCount + HerLang.tr("Ф", "P"))
                        : String.format(Locale.US, "%d:%02d", entry.durationSec / 60, entry.durationSec % 60));
                durTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
                durTag.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                durTag.setTextColor(0xFFFFFFFF);
                durTag.setPadding(Math.round(4 * d), Math.round(1.5f * d), Math.round(4 * d), Math.round(1.5f * d));
                durTag.setBackground(HerMaxShapes.squircleCard(0xB8000000, 0, 5 * d));
                FrameLayout.LayoutParams dtlp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.END);
                dtlp.rightMargin = Math.round(3 * d);
                dtlp.bottomMargin = Math.round(3 * d);
                thumbBox.addView(durTag, dtlp);
            }
            LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(tw, th);
            tbLp.rightMargin = Math.round(12 * d);
            row.addView(thumbBox, tbLp);

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);

            TextView titleTv = new TextView(ctx);
            titleTv.setText(who + (!entry.regionIso.isEmpty() ? ("  " + HerTokConfig.flagEmoji(entry.regionIso)) : ""));
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            titleTv.setSingleLine(true);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            titleTv.setTextColor(theme.textPrimary);
            col.addView(titleTv);

            String desc = entry.desc.trim();
            if (!desc.isEmpty()) {
                TextView dTv = new TextView(ctx);
                dTv.setText(desc);
                dTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
                dTv.setMaxLines(2);
                dTv.setEllipsize(TextUtils.TruncateAt.END);
                dTv.setTextColor(theme.textSecondary);
                dTv.setPadding(0, Math.round(1.5f * d), 0, 0);
                col.addView(dTv);
            }

            StringBuilder meta = new StringBuilder();
            if (entry.watchedAtMs > 0L) meta.append(sdf.format(new Date(entry.watchedAtMs)));
            if (entry.watchCount > 1) meta.append(" · ").append(entry.watchCount).append("×");
            if (!entry.musicTitle.isEmpty()) {
                if (meta.length() > 0) meta.append(" · ");
                meta.append(entry.musicTitle);
            }
            if (meta.length() > 0) {
                TextView mTv = new TextView(ctx);
                mTv.setText(meta.toString());
                mTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                mTv.setSingleLine(true);
                mTv.setEllipsize(TextUtils.TruncateAt.END);
                mTv.setTextColor(theme.primaryAccent);
                mTv.setPadding(0, Math.round(2 * d), 0, 0);
                col.addView(mTv);
            }
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (!entry.videoUrl.isEmpty()) {
                TextView hdBtn = new TextView(ctx);
                hdBtn.setText("HD");
                hdBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                hdBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                hdBtn.setTextColor(theme.primaryAccent);
                hdBtn.setPadding(Math.round(9 * d), Math.round(5 * d), Math.round(9 * d), Math.round(5 * d));
                hdBtn.setBackground(HerMaxShapes.rippleRounded(
                        theme.primaryContainer, theme.secondarySoft,
                        theme.isMinimal() ? theme.strokeSubtle : 0,
                        theme.isMinimal() ? Math.max(1f, 0.8f * d) : 0f,
                        theme.isMinimal() ? 6 * d : 999f));
                HerMotion.touch(hdBtn);
                hdBtn.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    String slug = (entry.handle.isEmpty() ? "video" : entry.handle) + "_" + entry.aid;
                    HerTokDownloader.downloadMediaAsync(ctx, entry.videoUrl, false, slug, null);
                });
                LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hlp.leftMargin = Math.round(8 * d);
                row.addView(hdBtn, hlp);
            }

            HerMotion.touch(row);
            row.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                if (onOpen != null) onOpen.run();
            });
            addGroupedChild(parent, row, pos);
        }

        private void showHistoryEntryActions(
                final HerTokHistory.Entry entry, String who, final Runnable onDeleted) {
            if (activity == null || entry == null) return;
            final String shareUrl = "https://www.tiktok.com/"
                    + (entry.handle.isEmpty() ? "tiktok" : ("@" + entry.handle))
                    + "/video/" + entry.aid;
            final String slug = (entry.handle.isEmpty() ? "video" : entry.handle) + "_" + entry.aid;
            List<String> titles = new ArrayList<>();
            List<String> subs = new ArrayList<>();
            List<Runnable> actions = new ArrayList<>();

            titles.add(HerLang.tr("Открыть ролик в TikTok", "Open video in TikTok"));
            subs.add(HerLang.tr("Перейти к видео ", "Go to video by ") + who);
            actions.add(() -> openAwemeInTikTok(entry.aid, shareUrl));

            if (!entry.videoUrl.isEmpty()) {
                titles.add(HerLang.tr("Скачать видео без водяного знака", "Download video (No Watermark)"));
                subs.add(HerLang.tr("Сохранить MP4 в галерею", "Save MP4 to gallery"));
                actions.add(() -> HerTokDownloader.downloadMediaAsync(ctx, entry.videoUrl, false, slug, null));
            }
            if (!entry.audioUrl.isEmpty()) {
                titles.add(HerLang.tr("Скачать звук", "Download audio"));
                subs.add(HerLang.tr("Сохранить аудиодорожку ролика", "Save video audio track"));
                actions.add(() -> HerTokDownloader.downloadMediaAsync(ctx, entry.audioUrl, true, slug + "_audio", null));
            }
            if (!entry.coverUrl.isEmpty()) {
                titles.add(HerLang.tr("Скачать обложку (HD JPG)", "Download cover (HD JPG)"));
                subs.add(HerLang.tr("Сохранить превью-кадр ролика", "Save video thumbnail frame"));
                actions.add(() -> HerTokDownloader.downloadImageAsync(ctx, entry.coverUrl, slug + "_cover", null));
            }
            titles.add(HerLang.tr("Скопировать ссылку", "Copy link"));
            subs.add(shareUrl);
            actions.add(() -> copyToClipboard("hertok_video_url", shareUrl, HerLang.tr("Ссылка скопирована", "Link copied")));

            titles.add(HerLang.tr("Удалить из истории", "Remove from history"));
            subs.add(HerLang.tr("Убрать только этот ролик из списка", "Remove only this video from list"));
            actions.add(() -> {
                HerTokHistory.remove(entry.aid);
                HerMaxSheet.showFloatingBanner(ctx, HerLang.tr("Удалено из истории", "Removed from history"), who,
                        HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
                if (onDeleted != null) onDeleted.run();
            });

            HerMaxSheet.showBottomListSheet(
                    activity, theme, who,
                    entry.desc.isEmpty() ? ("ID: " + entry.aid) : entry.desc,
                    null,
                    titles.toArray(new String[0]),
                    subs.toArray(new String[0]),
                    -1,
                    idx -> {
                        if (idx >= 0 && idx < actions.size()) actions.get(idx).run();
                    });
        }

        private void openAwemeInTikTok(String aid, String fallbackWebUrl) {
            if (aid == null || aid.isEmpty()) return;
            String pkg = ctx.getPackageName();
            String[] uris = {
                "snssdk1233://aweme/detail/" + aid,
                "snssdk1180://aweme/detail/" + aid,
                "tiktok://aweme/detail/" + aid,
                fallbackWebUrl
            };
            for (String u : uris) {
                if (u == null || u.isEmpty()) continue;
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                    i.setPackage(pkg);
                    if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(i);
                    return;
                } catch (Throwable t) {
                    HerLog.w("HerTokStudio", "openAweme deep link failed: " + u, t);
                }
            }
            try {
                Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(fallbackWebUrl));
                if (!(ctx instanceof Activity)) web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(web);
            } catch (Throwable t) {
                HerLog.w("HerTokStudio", "openAweme web fallback failed", t);
                Toast.makeText(ctx, HerLang.tr("Не удалось открыть ролик", "Could not open video"), Toast.LENGTH_SHORT).show();
            }
        }

        private void showCatsControlSheet() {
            if (activity == null || activity.isFinishing()) return;
            android.app.Dialog dlg = HerMaxSheet.createDialog(activity, true);
            LinearLayout sheet = HerMaxSheet.makeSheetSurface(activity, theme, true);
            Runnable[] refreshRef = new Runnable[1];
            refreshRef[0] = () -> {
                sheet.removeAllViews();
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
                        HerLang.tr("Котики Her", "Her Cats"),
                        active
                                ? HerLang.trFmt("На экране: %d шт. · перетаскивай их или потряси телефон",
                                        "On screen: %d · drag them or shake phone", cnt)
                                : HerLang.tr("Настоящие маскоты Her с гравитацией и реакцией на тряску",
                                        "Interactive Her mascots with gravity & shake reaction"));

                // Showcase strip with the 4 authentic Her-Cat mascots
                LinearLayout mascotStrip = new LinearLayout(activity);
                mascotStrip.setOrientation(LinearLayout.HORIZONTAL);
                mascotStrip.setGravity(Gravity.CENTER);
                float stripRad = theme.isMinimal() ? 10 * d : 18 * d;
                mascotStrip.setBackground(HerMaxShapes.rounded(
                        theme.surfaceElevated, theme.strokeSubtle, Math.max(1f, 0.8f * d), stripRad));
                mascotStrip.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(10 * d), Math.round(8 * d));
                String[] catLabels = {"HerTok", "HerMax", "HerGram", "Rainbow"};
                for (int i = 0; i < 4; i++) {
                    LinearLayout cell = new LinearLayout(activity);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setGravity(Gravity.CENTER_HORIZONTAL);
                    ImageView iv = new ImageView(activity);
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    Bitmap bmp = HerCatPlayground.getMascotPreviewBitmap(activity, i);
                    if (bmp != null) {
                        iv.setImageBitmap(bmp);
                    } else {
                        iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.primaryAccent));
                    }
                    cell.addView(iv, new LinearLayout.LayoutParams(Math.round(46 * d), Math.round(46 * d)));
                    TextView cap = new TextView(activity);
                    cap.setText(catLabels[i]);
                    cap.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                    cap.setTextColor(theme.textSecondary);
                    cap.setPadding(0, Math.round(2 * d), 0, 0);
                    cell.addView(cap);
                    mascotStrip.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
                LinearLayout.LayoutParams msLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                msLp.bottomMargin = Math.round(10 * d);
                sheet.addView(mascotStrip, msLp);

                LinearLayout rowActions = new LinearLayout(activity);
                rowActions.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams ral = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ral.bottomMargin = Math.round(8 * d);

                TextView addBtn = HerMaxSheet.makePillBtn(activity, theme,
                        active ? HerLang.tr("+1 котик", "+1 cat") : HerLang.tr("Включить котов", "Summon cats"), 1, v -> {
                            HerCatPlayground.summonCats(activity, active ? 1 : Math.max(1, HerTokConfig.getCatsCount()));
                            if (refreshRef[0] != null) refreshRef[0].run();
                            renderPage(currentPage, 0f);
                        });
                LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f);
                b1.rightMargin = Math.round(5 * d);
                rowActions.addView(addBtn, b1);

                TextView fishBtn = HerMaxSheet.makePillBtn(activity, theme, HerLang.tr("Рыбка", "Fish treat"), 0, v -> {
                    HerCatPlayground.dropFishTreat(activity);
                    if (refreshRef[0] != null) refreshRef[0].run();
                });
                LinearLayout.LayoutParams bf = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f);
                bf.rightMargin = Math.round(5 * d);
                rowActions.addView(fishBtn, bf);

                TextView tossBtn = HerMaxSheet.makePillBtn(activity, theme, HerLang.tr("Встряхнуть", "Toss"), 0, v -> {
                    if (!HerTokConfig.isCatsEnabled()) {
                        HerCatPlayground.summonCats(activity, Math.max(1, HerTokConfig.getCatsCount()));
                    }
                    HerCatPlayground.scatterCats(activity);
                    if (refreshRef[0] != null) refreshRef[0].run();
                });
                LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f);
                rowActions.addView(tossBtn, b2);
                sheet.addView(rowActions, ral);

                LinearLayout rowSize = new LinearLayout(activity);
                rowSize.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rsl = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rsl.bottomMargin = Math.round(8 * d);
                int curSize = HerTokConfig.getCatsSize();
                String[] szNames = {
                        HerLang.tr("Малыши", "Tiny"),
                        HerLang.tr("Средние", "Medium"),
                        HerLang.tr("Пухлые", "Chonky")
                };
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

                // Shake & Gravity toggles row
                LinearLayout rowPhysics = new LinearLayout(activity);
                rowPhysics.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rpl = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rpl.bottomMargin = Math.round(8 * d);

                boolean shakeOn = HerTokConfig.isCatsShakeEnabled();
                TextView shakeBtn = HerMaxSheet.makePillBtn(activity, theme,
                        shakeOn ? HerLang.tr("Тряска: Вкл", "Shake: On") : HerLang.tr("Тряска: Выкл", "Shake: Off"),
                        shakeOn ? 1 : 2, v -> {
                            HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_SHAKE, !shakeOn);
                            if (refreshRef[0] != null) refreshRef[0].run();
                        });
                LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                sbLp.rightMargin = Math.round(6 * d);
                rowPhysics.addView(shakeBtn, sbLp);

                boolean zeroG = HerTokConfig.isCatsZeroG();
                TextView gravBtn = HerMaxSheet.makePillBtn(activity, theme,
                        zeroG ? HerLang.tr("Гравитация: Луна", "Gravity: Moon") : HerLang.tr("Гравитация: Земля", "Gravity: Earth"),
                        zeroG ? 1 : 2, v -> {
                            HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_ZERO_G, !zeroG);
                            if (refreshRef[0] != null) refreshRef[0].run();
                        });
                LinearLayout.LayoutParams gbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                gbLp.leftMargin = Math.round(6 * d);
                rowPhysics.addView(gravBtn, gbLp);
                sheet.addView(rowPhysics, rpl);

                TextView hideBtn = HerMaxSheet.makePillBtn(activity, theme,
                        active ? HerLang.tr("Выключить котов", "Dismiss cats") : HerLang.tr("Закрыть", "Close"),
                        2, v -> {
                            if (active) {
                                HerCatPlayground.banishAll(activity);
                                renderPage(currentPage, 0f);
                            }
                            dlg.dismiss();
                        });
                sheet.addView(hideBtn, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            };
            refreshRef[0].run();
            HerMotion.rise(sheet);
            HerMaxSheet.present(dlg, sheet, true);
        }

        private void showWellbeingSheet() {
            if (activity == null || activity.isFinishing()) return;
            final Dialog dlg = HerMaxSheet.createDialog(activity, true);
            final LinearLayout sheet = HerMaxSheet.makeSheetSurface(activity, theme, true);
            final List<HerTokWellbeing.DayStat> days = HerTokWellbeing.getLast7Days(ctx);
            int todayMin = HerTokWellbeing.getTodayMinutes(ctx);
            int todayVids = HerTokWellbeing.getTodayVideos(ctx);
            int weekMin = 0;
            for (HerTokWellbeing.DayStat ds : days) weekMin += ds.minutes;
            int avgMin = Math.round(weekMin / 7f);

            HerMaxSheet.addHeader(sheet, theme,
                    HerLang.tr("Цифровое благополучие", "Digital Wellbeing"),
                    HerLang.tr("Локальная статистика просмотра за 7 дней и напоминания",
                            "Local 7-day watch time stats & break reminders"));

            float cardRad = theme.isMinimal() ? 12 * d : (theme.isIosGlass() ? 18 * d : 22 * d);
            LinearLayout hero = new LinearLayout(activity);
            hero.setOrientation(LinearLayout.HORIZONTAL);
            hero.setGravity(Gravity.CENTER_VERTICAL);
            hero.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));
            hero.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, cardRad));

            addWbStatCol(hero, HerTokWellbeing.formatMinutesLabel(todayMin), HerLang.tr("Сегодня", "Today"));
            addWbStatCol(hero, todayVids + HerLang.tr(" шт.", ""), HerLang.tr("Роликов", "Videos"));
            addWbStatCol(hero, HerTokWellbeing.formatMinutesLabel(avgMin), HerLang.tr("Среднее / д", "Avg / day"));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hlp.bottomMargin = Math.round(10 * d);
            sheet.addView(hero, hlp);

            // 7-day interactive custom Canvas Bar Chart card
            LinearLayout chartCard = new LinearLayout(activity);
            chartCard.setOrientation(LinearLayout.VERTICAL);
            chartCard.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));
            chartCard.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, cardRad));

            final TextView dayReadoutTv = new TextView(activity);
            HerTokWellbeing.DayStat todayStat = days.isEmpty() ? null : days.get(days.size() - 1);
            dayReadoutTv.setText(todayStat != null
                    ? HerLang.trFmt("Сегодня (%s): %d мин · %d видео",
                            "Today (%s): %d min · %d videos",
                            todayStat.shortLabel, todayStat.minutes, todayStat.videos)
                    : HerLang.tr("Нет данных за неделю", "No data for past 7 days"));
            dayReadoutTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            dayReadoutTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            dayReadoutTv.setTextColor(theme.primaryAccent);
            dayReadoutTv.setPadding(0, 0, 0, Math.round(8 * d));
            chartCard.addView(dayReadoutTv);

            final int[] selIdx = {Math.max(0, days.size() - 1)};
            final View chartView = new View(activity) {
                final Paint barP = new Paint(Paint.ANTI_ALIAS_FLAG);
                final Paint txtP = new Paint(Paint.ANTI_ALIAS_FLAG);
                final Paint valP = new Paint(Paint.ANTI_ALIAS_FLAG);
                final Paint lineP = new Paint(Paint.ANTI_ALIAS_FLAG);
                final RectF barRect = new RectF();

                {
                    txtP.setTextAlign(Paint.Align.CENTER);
                    txtP.setTextSize(11f * d);
                    txtP.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    valP.setTextAlign(Paint.Align.CENTER);
                    valP.setTextSize(10f * d);
                    valP.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    lineP.setColor((theme.textSecondary & 0x00FFFFFF) | 0x26000000);
                    lineP.setStrokeWidth(Math.max(1f, d));
                }

                @Override
                protected void onDraw(Canvas canvas) {
                    int w = getWidth();
                    int h = getHeight();
                    if (w <= 10 || h <= 20 || days.isEmpty()) return;
                    int maxMin = 15;
                    for (HerTokWellbeing.DayStat ds : days) {
                        if (ds.minutes > maxMin) maxMin = ds.minutes;
                    }
                    float topPad = 18f * d;
                    float botPad = 24f * d;
                    float chartH = Math.max(20f, h - topPad - botPad);
                    canvas.drawLine(0f, h - botPad, w, h - botPad, lineP);

                    float slotW = w / (float) days.size();
                    float barW = Math.min(28f * d, slotW * 0.56f);
                    float rad = theme.isMinimal() ? 4f * d : 8f * d;

                    for (int i = 0; i < days.size(); i++) {
                        HerTokWellbeing.DayStat ds = days.get(i);
                        boolean active = (i == selIdx[0]);
                        float frac = Math.max(0.06f, ds.minutes / (float) maxMin);
                        float bh = Math.max(8f * d, chartH * frac);
                        float cx = slotW * (i + 0.5f);
                        float top = h - botPad - bh;

                        barP.setColor(active ? theme.primaryAccent : theme.primaryContainer);
                        barRect.set(cx - barW * 0.5f, top, cx + barW * 0.5f, h - botPad);
                        canvas.drawRoundRect(barRect, rad, rad, barP);

                        if (active || ds.minutes > 0) {
                            valP.setColor(active ? theme.primaryAccent : theme.textSecondary);
                            canvas.drawText(String.valueOf(ds.minutes), cx, top - 4f * d, valP);
                        }
                        txtP.setColor(active ? theme.textPrimary : theme.textSecondary);
                        canvas.drawText(ds.shortLabel, cx, h - 6f * d, txtP);
                    }
                }

                @Override
                public boolean onTouchEvent(android.view.MotionEvent ev) {
                    if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN
                            || ev.getActionMasked() == android.view.MotionEvent.ACTION_MOVE) {
                        if (!days.isEmpty() && getWidth() > 0) {
                            int idx = Math.max(0, Math.min(days.size() - 1,
                                    (int) ((ev.getX() * days.size()) / getWidth())));
                            if (idx != selIdx[0]) {
                                selIdx[0] = idx;
                                HerMotion.hapticTick(this);
                                HerTokWellbeing.DayStat ds = days.get(idx);
                                dayReadoutTv.setText((idx == days.size() - 1
                                        ? HerLang.tr("Сегодня", "Today")
                                        : HerLang.tr("День", "Day"))
                                        + " (" + ds.shortLabel + "): " + ds.minutes
                                        + HerLang.tr(" мин · ", " min · ")
                                        + ds.videos + HerLang.tr(" видео", " videos"));
                                invalidate();
                            }
                        }
                        return true;
                    }
                    return super.onTouchEvent(ev);
                }
            };
            chartCard.addView(chartView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(138 * d)));

            LinearLayout.LayoutParams cclp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cclp.bottomMargin = Math.round(12 * d);
            sheet.addView(chartCard, cclp);

            TextView remLbl = new TextView(activity);
            remLbl.setText(HerLang.tr("Напоминание о перерыве", "Break reminder"));
            remLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            remLbl.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            remLbl.setTextColor(theme.textSecondary);
            remLbl.setPadding(Math.round(4 * d), 0, 0, Math.round(6 * d));
            sheet.addView(remLbl);

            String[] brKeys = {"0", "15", "30", "45", "60"};
            String[] brLabels = {
                    HerLang.tr("Выкл", "Off"),
                    HerLang.tr("15 мин", "15m"),
                    HerLang.tr("30 мин", "30m"),
                    HerLang.tr("45 мин", "45m"),
                    HerLang.tr("1 час", "1h")
            };
            View brBar = buildSegmentedPills(brKeys, brLabels,
                    String.valueOf(HerTokConfig.getBreakReminderMinutes()), k -> {
                        try {
                            HerTokConfig.setInt(HerTokConfig.KEY_BREAK_REMINDER_MIN, Integer.parseInt(k));
                            renderPage(currentPage, 0f);
                        } catch (Throwable t) {
                            HerLog.w("HerTokStudio", "parse break reminder failed", t);
                        }
                    });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.bottomMargin = Math.round(12 * d);
            sheet.addView(brBar, blp);

            LinearLayout btns = new LinearLayout(activity);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            TextView resetBtn = HerMaxSheet.makePillBtn(activity, theme, HerLang.tr("Сбросить сегодня", "Reset today"), 2, v -> {
                HerTokWellbeing.resetTodayStats(ctx);
                dlg.dismiss();
                HerMaxSheet.showFloatingBanner(ctx,
                        HerLang.tr("Статистика за сегодня сброшена", "Today's stats reset"),
                        HerLang.tr("Счётчик времени и видео обнулён", "Time and video counters cleared"),
                        HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
                renderPage(currentPage, 0f);
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            rlp.rightMargin = Math.round(8 * d);
            btns.addView(resetBtn, rlp);
            btns.addView(HerMaxSheet.makePillBtn(activity, theme, HerLang.tr("Готово", "Done"), 1, v -> dlg.dismiss()),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            sheet.addView(btns);

            HerMotion.rise(sheet);
            HerMaxSheet.present(dlg, sheet, true);
        }

        private void addWbStatCol(LinearLayout parent, String val, String label) {
            LinearLayout col = new LinearLayout(activity);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView vTv = new TextView(activity);
            vTv.setText(val);
            vTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            vTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            vTv.setTextColor(theme.textPrimary);
            col.addView(vTv);
            TextView lTv = new TextView(activity);
            lTv.setText(label);
            lTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
            lTv.setTextColor(theme.textSecondary);
            col.addView(lTv);
            parent.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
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
                titles[i] = rp.flag() + " · " + rp.displayName();
                subs[i] = rp.carrierName + " · " + rp.iso.toUpperCase(Locale.ROOT);
                if (rp.iso.equalsIgnoreCase(curIso)) activeIdx = i;
            }
            HerMaxSheet.showBottomListSheet(activity, theme,
                    HerLang.tr("Выбери регион", "Select region"),
                    HerLang.tr("После выбора перезапусти TikTok", "Restart TikTok to apply"),
                    null, titles, subs, activeIdx, idx -> {
                        HerTokConfig.applyRegionPreset(all.get(idx).iso);
                        Toast.makeText(ctx,
                                HerLang.tr("Регион изменён — перезапусти TikTok", "Region changed — restart TikTok"),
                                Toast.LENGTH_LONG).show();
                        renderPage(PAGE_SYSTEM, 0f);
                    });
        }

        // =====================================================================
        // Style-Aware UI Primitives (Material You / iOS 26 Glass / Minimal)
        // =====================================================================

        private Drawable makeStyledCardDrawable() {
            float rad = HerMaxShapes.styleCardRadiusPx(theme, d);
            if (theme.isIosGlass()) {
                return HerMaxShapes.iosGlassCorners(
                        theme.surfaceCard, theme.strokeSubtle, theme.isDark, d,
                        rad, rad, rad, rad);
            }
            return HerMaxShapes.rounded(theme.surfaceCard, theme.strokeSubtle,
                    theme.isMinimal() ? Math.max(1f, 0.9f * d) : 0f, rad);
        }

        private Drawable makeEmblemBackground(int badgeBg) {
            if (theme.isMinimal()) {
                return null;
            }
            if (theme.isIosGlass()) {
                return HerMaxShapes.iosTileDrawable(badgeBg);
            }
            return HerMaxShapes.pill(badgeBg, 0, 0f);
        }

        private void addSectionHeader(LinearLayout parent, String title) {
            TextView tv = new TextView(ctx);
            if (theme.isMinimal()) {
                tv.setText(title.toUpperCase(Locale.ROOT));
                tv.setTextColor(theme.textSecondary);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                tv.setLetterSpacing(0.08f);
                tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                tv.setPadding(Math.round(4 * d), Math.round(16 * d), Math.round(4 * d), Math.round(7 * d));
            } else if (theme.isIosGlass()) {
                tv.setText(title.toUpperCase(Locale.ROOT));
                tv.setTextColor(theme.textSecondary);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                tv.setLetterSpacing(0.03f);
                tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                tv.setPadding(Math.round(14 * d), Math.round(16 * d), Math.round(14 * d), Math.round(6 * d));
            } else {
                tv.setText(title);
                tv.setTextColor(theme.primaryAccent);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                tv.setPadding(Math.round(10 * d), Math.round(16 * d), Math.round(10 * d), Math.round(7 * d));
            }
            parent.addView(tv);
        }

        private void addInfoCard(LinearLayout parent, String title, String subtitle) {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            float rad = HerMaxShapes.styleCardRadiusPx(theme, d);
            int bg = theme.isMaterialYou() ? theme.primaryContainer : theme.surfaceCard;
            int fg = theme.isMaterialYou() ? theme.onPrimaryContainer : theme.textPrimary;
            int subFg = theme.isMaterialYou() ? theme.onPrimaryContainer : theme.textSecondary;
            card.setBackground(HerMaxShapes.rounded(bg, theme.strokeSubtle,
                    theme.isMinimal() ? Math.max(1f, 0.85f * d) : 0f, rad));
            card.setPadding(Math.round(16 * d), Math.round(14 * d), Math.round(16 * d), Math.round(14 * d));
            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(fg);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            card.addView(t);
            TextView s = new TextView(ctx);
            s.setText(subtitle);
            s.setTextColor(subFg);
            if (theme.isMaterialYou()) s.setAlpha(0.84f);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            s.setPadding(0, Math.round(3 * d), 0, 0);
            card.addView(s);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Math.round(8 * d);
            parent.addView(card, lp);
        }

        private void addMascotNavRow(
                LinearLayout parent, int pos, String title, String subtitle, String statusChip, Runnable onClick) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            float divInset = theme.isIosGlass() ? 54f : (theme.isMinimal() ? 44f : 16f);
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, divInset));
            int hPad = Math.round(14 * d);
            int vPad = theme.isIosGlass() ? Math.round(11 * d) : (theme.isMinimal() ? Math.round(11.5f * d) : Math.round(12 * d));
            row.setPadding(hPad, vPad, Math.round(14 * d), vPad);

            Bitmap catBmp = HerCatPlayground.getMascotPreviewBitmap(ctx, 0);
            if (theme.isMinimal()) {
                FrameLayout slot = new FrameLayout(ctx);
                ImageView iv = new ImageView(ctx);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if (catBmp != null) {
                    iv.setImageBitmap(catBmp);
                    slot.addView(iv, new FrameLayout.LayoutParams(Math.round(22 * d), Math.round(22 * d), Gravity.CENTER));
                } else {
                    iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                            HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.primaryAccent, false));
                    slot.addView(iv, new FrameLayout.LayoutParams(Math.round(19 * d), Math.round(19 * d), Gravity.CENTER));
                }
                row.addView(slot, new LinearLayout.LayoutParams(Math.round(22 * d), Math.round(22 * d)));
            } else if (theme.isIosGlass()) {
                int boxSz = Math.round(29 * d);
                FrameLayout icoBox = new FrameLayout(ctx);
                icoBox.setBackground(HerMaxShapes.iosTileDrawable(0xFFFF9500));
                ImageView iv = new ImageView(ctx);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if (catBmp != null) {
                    iv.setImageBitmap(catBmp);
                    icoBox.addView(iv, new FrameLayout.LayoutParams(Math.round(22 * d), Math.round(22 * d), Gravity.CENTER));
                } else {
                    iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                            HerMaxShapes.GlyphDrawable.ICON_SPARK, 0xFFFFFFFF, true));
                    icoBox.addView(iv, new FrameLayout.LayoutParams(Math.round(16 * d), Math.round(16 * d), Gravity.CENTER));
                }
                row.addView(icoBox, new LinearLayout.LayoutParams(boxSz, boxSz));
            } else {
                int boxSz = Math.round(32 * d);
                FrameLayout icoBox = new FrameLayout(ctx);
                icoBox.setBackground(HerMaxShapes.SoftEmblemDrawable.m3Scallop(theme.catBg(1), 0));
                ImageView iv = new ImageView(ctx);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if (catBmp != null) {
                    iv.setImageBitmap(catBmp);
                    icoBox.addView(iv, new FrameLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d), Gravity.CENTER));
                } else {
                    iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                            HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.catFg(1), true));
                    icoBox.addView(iv, new FrameLayout.LayoutParams(Math.round(17 * d), Math.round(17 * d), Gravity.CENTER));
                }
                row.addView(icoBox, new LinearLayout.LayoutParams(boxSz, boxSz));
            }

            populateNavRowContent(row, title, subtitle, statusChip, onClick);
            addGroupedChild(parent, row, pos);
        }

        private View buildRowIconWell(int iconType, int badgeBg, int badgeFg) {
            if (theme.isMinimal()) {
                ImageView iv = new ImageView(ctx);
                iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        iconType, theme.textPrimary, theme.primaryAccent, false));
                iv.setLayoutParams(new LinearLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d)));
                return iv;
            }
            if (theme.isIosGlass()) {
                int boxSz = Math.round(29 * d);
                FrameLayout icoBox = new FrameLayout(ctx);
                icoBox.setBackground(HerMaxShapes.iosTileDrawable(badgeBg));
                ImageView iv = new ImageView(ctx);
                iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, 0xFFFFFFFF, true));
                icoBox.addView(iv, new FrameLayout.LayoutParams(Math.round(16 * d), Math.round(16 * d), Gravity.CENTER));
                icoBox.setLayoutParams(new LinearLayout.LayoutParams(boxSz, boxSz));
                return icoBox;
            }
            boolean highlightShape = (iconType == HerMaxShapes.GlyphDrawable.ICON_PALETTE
                    || iconType == HerMaxShapes.GlyphDrawable.ICON_BADGE
                    || iconType == HerMaxShapes.GlyphDrawable.ICON_FIRE);
            int boxSz = Math.round(32 * d);
            FrameLayout icoCircle = new FrameLayout(ctx);
            icoCircle.setBackground(highlightShape
                    ? HerMaxShapes.SoftEmblemDrawable.m3Scallop(badgeBg, 0)
                    : HerMaxShapes.pill(badgeBg, 0, 0f));
            ImageView iv = new ImageView(ctx);
            iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, badgeFg, true));
            icoCircle.addView(iv, new FrameLayout.LayoutParams(Math.round(17 * d), Math.round(17 * d), Gravity.CENTER));
            icoCircle.setLayoutParams(new LinearLayout.LayoutParams(boxSz, boxSz));
            return icoCircle;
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
            float divInset = theme.isIosGlass() ? 54f : (theme.isMinimal() ? 44f : 16f);
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, divInset));
            int vPad = theme.isIosGlass() ? Math.round(11 * d) : (theme.isMinimal() ? Math.round(11.5f * d) : Math.round(12 * d));
            row.setPadding(Math.round(14 * d), vPad, Math.round(14 * d), vPad);

            row.addView(buildRowIconWell(iconType, badgeBg, badgeFg));
            populateNavRowContent(row, title, subtitle, statusChip, onClick);
            addGroupedChild(parent, row, pos);
        }

        private void populateNavRowContent(
                LinearLayout row, String title, String subtitle, String statusChip, Runnable onClick) {
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.leftMargin = Math.round(12 * d);
            clp.rightMargin = Math.round(6 * d);

            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, theme.isIosGlass() ? 15f : (theme.isMinimal() ? 14.5f : 14.8f));
            t.setTypeface(Typeface.create(theme.isIosGlass() ? "sans-serif" : "sans-serif-medium", Typeface.NORMAL));
            t.setMaxLines(3);
            col.addView(t);

            if (subtitle != null && !subtitle.isEmpty()) {
                TextView s = new TextView(ctx);
                s.setText(subtitle);
                s.setTextColor(theme.textSecondary);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                s.setMaxLines(4);
                s.setLineSpacing(0f, 1.15f);
                s.setPadding(0, Math.round(1.5f * d), 0, 0);
                col.addView(s);
            }
            row.addView(col, clp);

            if (statusChip != null && !statusChip.isEmpty()) {
                TextView chip = new TextView(ctx);
                chip.setText(statusChip);
                chip.setSingleLine(true);
                LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (theme.isMinimal()) {
                    chip.setTextColor(theme.textSecondary);
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                    chip.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                    chLp.rightMargin = Math.round(5 * d);
                } else {
                    chip.setTextColor(theme.textSecondary);
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                    chip.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                    chLp.rightMargin = Math.round(5 * d);
                }
                row.addView(chip, chLp);
            }

            ImageView chev = new ImageView(ctx);
            int chevColor = theme.isIosGlass()
                    ? (theme.isDark ? 0x6EFFFFFF : 0x523C3C43)
                    : theme.textSecondary;
            int chevSz = Math.round((theme.isIosGlass() ? 13 : (theme.isMinimal() ? 15 : 17)) * d);
            chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHEVRON, chevColor, false));
            row.addView(chev, new LinearLayout.LayoutParams(chevSz, chevSz));

            HerMotion.touch(row);
            row.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerMotion.rowPulse(row);
                if (onClick != null) onClick.run();
            });
        }

        private interface BoolConsumer {
            void accept(boolean value);
        }

        private void showFeatureInfo(String title, String explanation) {
            if (activity == null || activity.isFinishing()) return;
            TextView tv = new TextView(activity);
            tv.setText(explanation);
            tv.setTextColor(theme.textSecondary);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            tv.setLineSpacing(0f, 1.25f);
            HerMaxSheet.showCenterCard(activity, theme, title, tv, HerLang.tr("Понятно", "Got it"), null, null, null, null, null);
        }

        private void addToggleRowInfo(
                LinearLayout parent, int pos, String title, String subtitle, String infoText,
                boolean initial, BoolConsumer onChange) {
            addToggleRowInternal(parent, pos, 0, 0, 0, title, subtitle, infoText, initial, onChange);
        }

        private void addToggleRowInfo(
                LinearLayout parent, int pos, int iconType, int badgeBg, int badgeFg,
                String title, String subtitle, String infoText, boolean initial, BoolConsumer onChange) {
            addToggleRowInternal(parent, pos, iconType, badgeBg, badgeFg, title, subtitle, infoText, initial, onChange);
        }

        private void addToggleRow(
                LinearLayout parent, int pos, String title, String subtitle,
                boolean initial, BoolConsumer onChange) {
            addToggleRowInternal(parent, pos, 0, 0, 0, title, subtitle, null, initial, onChange);
        }

        private void addToggleRow(
                LinearLayout parent, int pos, int iconType, int badgeBg, int badgeFg,
                String title, String subtitle, boolean initial, BoolConsumer onChange) {
            addToggleRowInternal(parent, pos, iconType, badgeBg, badgeFg, title, subtitle, null, initial, onChange);
        }

        private void addToggleRowInternal(
                LinearLayout parent, int pos, int iconType, int badgeBg, int badgeFg,
                String title, String subtitle, String infoText, boolean initial, BoolConsumer onChange) {
            boolean hasIcon = iconType > 0;
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            float divInset = hasIcon ? (theme.isIosGlass() ? 54f : (theme.isMinimal() ? 44f : 16f)) : 16f;
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, divInset));
            int vPad = theme.isIosGlass() ? Math.round(11 * d) : (theme.isMinimal() ? Math.round(11.5f * d) : Math.round(12 * d));
            row.setPadding(Math.round((hasIcon ? 14 : 16) * d), vPad, Math.round(14 * d), vPad);

            if (hasIcon) {
                row.addView(buildRowIconWell(iconType, badgeBg, badgeFg));
            }

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (hasIcon) {
                clp.leftMargin = Math.round(12 * d);
            }
            clp.rightMargin = Math.round(8 * d);

            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, theme.isIosGlass() ? 15f : 14.6f);
            t.setTypeface(Typeface.create(theme.isIosGlass() ? "sans-serif" : "sans-serif-medium", Typeface.NORMAL));
            t.setMaxLines(3);
            col.addView(t);

            if (subtitle != null && !subtitle.isEmpty()) {
                TextView s = new TextView(ctx);
                s.setText(subtitle);
                s.setTextColor(theme.textSecondary);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                s.setMaxLines(4);
                s.setLineSpacing(0f, 1.15f);
                s.setPadding(0, Math.round(1.5f * d), 0, 0);
                col.addView(s);
            }
            row.addView(col, clp);

            if (infoText != null && !infoText.isEmpty()) {
                ImageView infoBtn = new ImageView(ctx);
                int ip = Math.round(5 * d);
                infoBtn.setPadding(ip, ip, ip, ip);
                infoBtn.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_INFO, theme.textSecondary, false));
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(28 * d), Math.round(28 * d));
                ilp.rightMargin = Math.round(6 * d);
                infoBtn.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    showFeatureInfo(title, infoText);
                });
                row.addView(infoBtn, ilp);
            }

            final HerMaxSwitch sw = new HerMaxSwitch(ctx, theme, initial);
            sw.setOnToggleListener(checked -> {
                if (onChange != null) onChange.accept(checked);
            });
            row.addView(sw, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            HerMotion.touch(row);
            row.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerMotion.rowPulse(row);
                HerMotion.selectBounce(sw);
                sw.toggle();
            });
            addGroupedChild(parent, row, pos);
        }

        private void addActionRow(
                LinearLayout parent, int pos, String title, String subtitle, Runnable onClick) {
            addActionRow(parent, pos, 0, 0, 0, title, subtitle, null, onClick);
        }

        private void addActionRow(
                LinearLayout parent, int pos, int iconType, int badgeBg, int badgeFg,
                String title, String subtitle, String statusChip, Runnable onClick) {
            boolean hasIcon = iconType > 0;
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            float divInset = hasIcon ? (theme.isIosGlass() ? 54f : (theme.isMinimal() ? 44f : 16f)) : 16f;
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, divInset));
            int vPad = theme.isIosGlass() ? Math.round(11 * d) : (theme.isMinimal() ? Math.round(11.5f * d) : Math.round(12 * d));
            row.setPadding(Math.round((hasIcon ? 14 : 16) * d), vPad, Math.round(14 * d), vPad);

            if (hasIcon) {
                row.addView(buildRowIconWell(iconType, badgeBg, badgeFg));
                populateNavRowContent(row, title, subtitle, statusChip, onClick);
                addGroupedChild(parent, row, pos);
                return;
            }

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, theme.isIosGlass() ? 15f : 14.6f);
            t.setTypeface(Typeface.create(theme.isIosGlass() ? "sans-serif" : "sans-serif-medium", Typeface.NORMAL));
            t.setMaxLines(3);
            col.addView(t);
            if (subtitle != null && !subtitle.isEmpty()) {
                TextView s = new TextView(ctx);
                s.setText(subtitle);
                s.setTextColor(theme.textSecondary);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                s.setMaxLines(4);
                s.setLineSpacing(0f, 1.15f);
                s.setPadding(0, Math.round(1.5f * d), 0, 0);
                col.addView(s);
            }
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            ImageView chev = new ImageView(ctx);
            int chevColor = theme.isIosGlass()
                    ? (theme.isDark ? 0x6EFFFFFF : 0x523C3C43)
                    : theme.textSecondary;
            int chevSz = Math.round((theme.isIosGlass() ? 13 : (theme.isMinimal() ? 15 : 17)) * d);
            chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHEVRON, chevColor, false));
            row.addView(chev, new LinearLayout.LayoutParams(chevSz, chevSz));

            HerMotion.touch(row);
            row.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerMotion.rowPulse(row);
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
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, 16f));
            row.setPadding(Math.round(16 * d), Math.round(13 * d), Math.round(16 * d), Math.round(10 * d));

            LinearLayout top = new LinearLayout(ctx);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            t.setTypeface(Typeface.create(theme.isIosGlass() ? "sans-serif" : "sans-serif-medium", Typeface.NORMAL));
            top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final TextView valTv = new TextView(ctx);
            valTv.setText(initialLabel);
            if (theme.isIosGlass()) {
                valTv.setTextColor(theme.textSecondary);
                valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                valTv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            } else if (theme.isMinimal()) {
                valTv.setTextColor(theme.textPrimary);
                valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                valTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                valTv.setBackground(HerMaxShapes.rounded(theme.surfaceElevated, theme.strokeSubtle, Math.max(1f, 0.8f * d), 6 * d));
                valTv.setPadding(Math.round(8 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));
            } else {
                valTv.setTextColor(theme.onPrimaryContainer);
                valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                valTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                valTv.setBackground(HerMaxShapes.rounded(theme.primaryContainer, 0, 0f, 999f));
                valTv.setPadding(Math.round(9 * d), Math.round(3 * d), Math.round(9 * d), Math.round(3 * d));
            }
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
            float outerRad = theme.isMinimal() ? 8 * d : (theme.isIosGlass() ? 12f * d : 999f);
            final float innerRad = theme.isMinimal() ? 6 * d : (theme.isIosGlass() ? 9.5f * d : 999f);
            if (theme.isIosGlass()) {
                int wrapBg = theme.isDark ? 0x441B1E28 : 0x62DFE4EE;
                wrap.setBackground(HerMaxShapes.iosGlassCorners(
                        wrapBg, theme.strokeSubtle, theme.isDark, d, outerRad, outerRad, outerRad, outerRad));
            } else {
                int wrapBg = theme.isMinimal() ? theme.bgCanvas : theme.surfaceCard;
                float wrapStroke = theme.isMinimal() ? Math.max(1f, 0.85f * d) : 0f;
                wrap.setBackground(HerMaxShapes.rounded(wrapBg, theme.strokeSubtle, wrapStroke, outerRad));
            }
            int pad = Math.round((theme.isMaterialYou() ? 3.5f : 2.5f) * d);
            wrap.setPadding(pad, pad, pad, pad);
            final TextView[] btns = new TextView[keys.length];
            for (int i = 0; i < keys.length; i++) {
                final String k = keys[i];
                boolean sel = k.equalsIgnoreCase(activeKey);
                TextView b = new TextView(ctx);
                b.setText(labels[i]);
                b.setGravity(Gravity.CENTER);
                b.setSingleLine(true);
                b.setEllipsize(TextUtils.TruncateAt.END);
                b.setPadding(Math.round(4 * d), 0, Math.round(4 * d), 0);
                b.setTextSize(TypedValue.COMPLEX_UNIT_SP, keys.length >= 5 ? 11f : (keys.length == 4 ? 11.8f : 12.8f));
                styleSegmentOption(b, sel, innerRad);
                btns[i] = b;
                final int idx = i;
                b.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    HerMotion.animateTogglePop(b);
                    for (int j = 0; j < btns.length; j++) {
                        boolean isSel = (j == idx);
                        styleSegmentOption(btns[j], isSel, innerRad);
                        if (isSel) {
                            btns[j].setAlpha(0.7f);
                            btns[j].animate().alpha(1f).setDuration(180L).start();
                        }
                    }
                    if (onPick != null) onPick.accept(k);
                });
                wrap.addView(b, new LinearLayout.LayoutParams(0, Math.round((theme.isIosGlass() ? 32 : 36) * d), 1f));
            }
            return wrap;
        }

        private void styleSegmentOption(TextView b, boolean sel, float innerRad) {
            int selBg;
            int selFg;
            int selStroke = 0;
            float strokeW = 0f;
            if (theme.isIosGlass()) {
                selBg = theme.isDark ? 0x6E424A5C : 0xE6FFFFFF;
                selFg = theme.textPrimary;
                selStroke = theme.isDark ? 0x48FFFFFF : 0x1E000000;
                b.setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
                b.setTextColor(sel ? selFg : theme.textSecondary);
                b.setBackground(sel
                        ? HerMaxShapes.iosGlassCorners(selBg, selStroke, theme.isDark, d, innerRad, innerRad, innerRad, innerRad)
                        : null);
                return;
            } else if (theme.isMinimal()) {
                selBg = theme.primaryAccent;
                selFg = theme.onPrimaryAccent;
            } else {
                selBg = theme.primaryContainer;
                selFg = theme.onPrimaryContainer;
            }
            b.setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
            b.setTextColor(sel ? selFg : theme.textSecondary);
            b.setBackground(sel ? HerMaxShapes.rounded(selBg, selStroke, strokeW, innerRad) : null);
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
                    ? Math.round(6 * d)
                    : (theme.isMaterialYou() ? Math.round(1.5f * d) : 0);
            parent.addView(child, lp);
        }

        private void copyToClipboard(String label, String text, String toastMsg) {
            try {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, text));
                if (toastMsg != null && !toastMsg.isEmpty()) {
                    Toast.makeText(ctx, toastMsg, Toast.LENGTH_SHORT).show();
                }
            } catch (Throwable t) {
                HerLog.w("HerTokStudio", "copyToClipboard failed", t);
            }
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
                    HerLang.tr("Сохранить", "Save"), v -> {
                        if (onSave != null) onSave.accept(et.getText().toString().trim());
                    },
                    HerLang.tr("Отмена", "Cancel"), null, null, null);
        }

        private void restartApp() {
            try {
                Intent i = ctx.getPackageManager().getLaunchIntentForPackage(ctx.getPackageName());
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    ctx.startActivity(i);
                }
                android.os.Process.killProcess(android.os.Process.myPid());
            } catch (Throwable t) {
                HerLog.w("HerTokStudio", "restartApp failed", t);
            }
        }

        private static int groupPos(int i, int total) {
            if (total <= 1) return HerMaxShapes.POS_SINGLE;
            if (i == 0) return HerMaxShapes.POS_TOP;
            if (i == total - 1) return HerMaxShapes.POS_BOT;
            return HerMaxShapes.POS_MID;
        }

        private static String polarityLabel(String mode) {
            if ("light".equals(mode)) return HerLang.tr("Светлая", "Light");
            if ("amoled".equals(mode)) return "AMOLED";
            if ("auto".equals(mode)) return HerLang.tr("Авто", "Auto");
            return HerLang.tr("Тёмная", "Dark");
        }

        private static String uiStyleLabel(String style) {
            if ("ios_glass".equals(style)) return "iOS 26";
            if ("minimal".equals(style)) return HerLang.tr("Минимал", "Minimal");
            return "Material You";
        }

        private static String dockModeLabel(String mode) {
            String m = HerNavStyler.normalizeMode(mode);
            if ("ios_split".equals(m)) return "Split";
            if ("md3".equals(m)) return "Material";
            if ("minimal".equals(m)) return HerLang.tr("Минимал", "Minimal");
            if ("compact".equals(m)) return HerLang.tr("Компакт", "Compact");
            return "Glass";
        }

        private static final class SearchEntry {
            final String title;
            final String subtitle;
            final String haystack;
            final int page;
            final int icon;
            final int catIdx;
            final Runnable directAction;
            SearchEntry(String title, String subtitle, String keywords, int page, int icon, int catIdx) {
                this(title, subtitle, keywords, page, icon, catIdx, null);
            }
            SearchEntry(String title, String subtitle, String keywords, int page, int icon, int catIdx, Runnable directAction) {
                this.title = title;
                this.subtitle = subtitle;
                this.haystack = (title + " " + subtitle + " " + keywords).toLowerCase(Locale.ROOT);
                this.page = page;
                this.icon = icon;
                this.catIdx = catIdx;
                this.directAction = directAction;
            }
        }

        private void buildSearchIndex() {
            if (!searchIndex.isEmpty()) return;
            Activity actRef = activity != null ? activity : unwrapActivity(ctx);

            // Appearance & Theme
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Стиль и язык: Material You, iOS 26, Минимал", "Style & Language: Material You, iOS 26, Minimal"),
                    HerLang.tr("Оформление, язык, тема, цвета", "Theme, RU/EN language, palettes, AMOLED"),
                    "стиль цвет тема палитра bento mint lagoon peach amoled светлая темная язык english russian language appearance palette", PAGE_THEME, HerMaxShapes.GlyphDrawable.ICON_PALETTE, 1));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Иконка приложения и пакеты .htui", "App icon & .htui style packs"),
                    HerLang.tr("Оформление: 8 вариантов иконок", "8 launcher icon styles & theme packs"),
                    "иконка ярлык лаунчер htui стиль пакет icon pack", PAGE_THEME, HerMaxShapes.GlyphDrawable.ICON_PALETTE, 1));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Форма аватарок", "Avatar shapes"),
                    HerLang.tr("Оформление / Профиль: круг, клевер, цветок", "Circle, clover, flower avatar shapes"),
                    "аватар форма клевер круг скругление рамка avatar shape", PAGE_THEME, HerMaxShapes.GlyphDrawable.ICON_PALETTE, 1));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Стиль загрузки TikTok (Material You / Дуга / Точки / Стекло)", "TikTok loading indicator style"),
                    HerLang.tr("Анимированные лоадеры вместо стандартного спиннера", "Material 3 morph, orbit arc, bouncing dots & glass orbs"),
                    "загрузка спиннер лоадер шарики анимация material you m3 loading spinner indicator morph orbit", PAGE_THEME, HerMaxShapes.GlyphDrawable.ICON_SPARK, 1));

            // Panels & Liquid Glass & UI Declutter
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Нижняя панель: Glass, Split, Material", "Floating Dock: Glass, Split, Material"),
                    HerLang.tr("Панели и экран: высота, подписи, прозрачность", "Height, labels, corner radius & tabs"),
                    "док dock панель нижняя вкладки подписи размер bottom bar tabs", PAGE_DOCK, HerMaxShapes.GlyphDrawable.ICON_DOCK, 2));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Liquid Glass, FPS и экономия ресурсов", "Liquid Glass, FPS & Low-power mode"),
                    HerLang.tr("Оптика, радуга, преломление и плавность", "Optics, dispersion, refraction, blur & performance"),
                    "liquid glass стекло радуга преломление блюр капля размытие экономия лаги fps refraction blur dispersion droplet", PAGE_DOCK, HerMaxShapes.GlyphDrawable.ICON_DOCK, 2));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Убрать «Магазин» (Shop) везде", "Hide TikTok Shop everywhere"),
                    HerLang.tr("Панели: верхняя и нижняя", "Top & bottom bars"),
                    "магазин shop реклама прочее скрыть вкладку hide shop", PAGE_DOCK, HerMaxShapes.GlyphDrawable.ICON_DOCK, 2));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Zen-режим и скрытие кнопок справа", "Zen Mode & Right Rail icons"),
                    HerLang.tr("Лайк, комменты, избранное, репост", "Toggle Like, Comments, Bookmark, Share"),
                    "zen дзен кнопки справа лайк комменты избранное репост редактор rail hide", PAGE_DOCK, HerMaxShapes.GlyphDrawable.ICON_TUNE, 2));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Верхняя панель: Подписки, Рекомендации, «ЛС»", "Top Tabs: Following, For You, DMs"),
                    HerLang.tr("Скрытие вкладок и LIVE/Поиск", "Top bar style & corner buttons"),
                    "верхняя рекомендации подписки stem live поиск лс кнопка top bar tabs", PAGE_DOCK, HerMaxShapes.GlyphDrawable.ICON_DOCK, 2));

            // Feed & Downloads
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Скачивание без водяного знака (HD)", "Watermark-free HD Downloads"),
                    HerLang.tr("Видео, фото и комменты без лого", "Videos, slideshows, audio MP3 & subfolders"),
                    "скачать загрузка водяной знак hd фото комменты папки download save mp3 watermark", PAGE_FEED, HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD, 3));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Блокировщик рекламы (AdBlock + казино)", "AdBlock (feed ads & spam)"),
                    HerLang.tr("Реклама, TopView, erid и промо", "TopView, sponsored cards & promo spam"),
                    "реклама adblock адблок баннер промо казино ads sponsor", PAGE_FEED, HerMaxShapes.GlyphDrawable.ICON_SHIELD, 3));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Фильтры ленты и чёрный список", "Feed Filters & Keyword Blacklist"),
                    HerLang.tr("LIVE, фото, сторис, репосты, мин. лайки", "Hide LIVE, photos, stories, reposts, min likes"),
                    "фильтр live фото слайдшоу сторис репост повтор blacklist слова теги filter", PAGE_FEED, HerMaxShapes.GlyphDrawable.ICON_CLOSE, 3));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Дата публикации и флаг страны под видео", "Exact upload date & origin flag"),
                    HerLang.tr("Лента и загрузки", "Show exact upload timestamp"),
                    "дата публикация число страна флаг date flag", PAGE_FEED, HerMaxShapes.GlyphDrawable.ICON_CALENDAR, 5));

            // Player & Podcast & HerBlock
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Фоновое воспроизведение и режим подкаста", "Background audio & Podcast mode"),
                    HerLang.tr("Звук с выключенным экраном", "Keep sound playing with screen off"),
                    "подкаст фон фоновый звук экран музыка очередь background audio podcast", PAGE_PLAYER, HerMaxShapes.GlyphDrawable.ICON_PLAY, 4));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Плавность 120 Гц, Ambilight и перемотка", "Lock 120 Hz, Ambilight & Wavy Seekbar"),
                    HerLang.tr("Плеер и звук", "Display refresh lock & seekbar effects"),
                    "120 гц герц фпс fps ambilight амбилайт бегунок перемотка полоса hz seekbar", PAGE_PLAYER, HerMaxShapes.GlyphDrawable.ICON_BOLT, 1));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Скорость 2x, удержание и автоскролл", "Playback speed, hold 2x & Auto-scroll"),
                    HerLang.tr("Плеер и звук", "Default speed & hands-free scrolling"),
                    "скорость 2x автоскролл перелистывание тихий старт speed scroll", PAGE_PLAYER, HerMaxShapes.GlyphDrawable.ICON_PLAY, 4));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("HerBlock: пропуск рекламных вставок в видео", "HerBlock: SponsorBlock segment skip"),
                    HerLang.tr("Лента и реклама: интеграции и звуки", "Skip or mute sponsor reads & sounds"),
                    "herblock спонсор пропуск интеграция казино вставки звуки sponsorblock", PAGE_FEED, HerMaxShapes.GlyphDrawable.ICON_SHIELD, 6));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Жесты яркости, громкости и двойной тап", "Edge brightness/volume swipes & gestures"),
                    HerLang.tr("Свайпы по краям и защита глаз HDR", "Edge gestures & eye comfort tint"),
                    "жесты свайпы яркость громкость двойной тап hdr фильтр глаза тепло gestures brightness volume", PAGE_PLAYER, HerMaxShapes.GlyphDrawable.ICON_SPARK, 2));

            // Privacy & Chats
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Режим невидимки (ЛС, печатает, истории)", "Ghost Mode (DMs, typing, stories, profile)"),
                    HerLang.tr("Приватность и антиудаление", "Hide read receipts, typing & profile visits"),
                    "невидимка призрак прочтение галочки печатает профиль история просмотр ghost privacy", PAGE_PRIVACY, HerMaxShapes.GlyphDrawable.ICON_EYE, 6));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Антиудаление сообщений + превью dlzher", "Anti-delete messages + preview"),
                    HerLang.tr("Спасённые удалённые ЛС и время", "Keep recalled DM messages & log"),
                    "антиудаление удаленные сообщения лс dlzher картошка корзинка архив delete recalled anti-delete antidelete", PAGE_PRIVACY, HerMaxShapes.GlyphDrawable.ICON_SHIELD, 6));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Комментарии: перевод, фото, голос и репост", "Comments: translate, photo, voice & copy"),
                    HerLang.tr("Приватность и чаты", "Enhanced comment controls"),
                    "комментарии комменты переводчик голосовые фото репост comments", PAGE_PRIVACY, HerMaxShapes.GlyphDrawable.ICON_EDIT, 2));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Разблокировка звонков и групповых чатов", "Unlock voice/video calls & group chats"),
                    HerLang.tr("Приватность и чаты", "Enable calls and groups in all regions"),
                    "звонки аудио видео группы чаты разблокировка calls groups", PAGE_PRIVACY, HerMaxShapes.GlyphDrawable.ICON_FRIENDS, 3));

            // Streaks & Profile & Tools & System
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Авто-огоньки и стикеры", "Auto-Streaks & Sticker scheduler"),
                    HerLang.tr("Расписание, друзья, превью", "Schedule daily streaks & messages"),
                    "огонек огоньки стикер стикеры streak расписание время автоотправка streaks auto-streak", PAGE_STREAKS, HerMaxShapes.GlyphDrawable.ICON_FIRE, 5));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Профиль Pro, трек профиля и 24 значка", "Profile Pro, Anthem & 24 Badges"),
                    HerLang.tr("Рамки, шрифт ника, вайб, коды", "Frames, fonts, music anthem & badges"),
                    "значки бейджи код ссылка профиль трек музыка дата регистрации рамка вайб badges profile anthem", PAGE_PROFILE, HerMaxShapes.GlyphDrawable.ICON_BADGE, 0));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Лента видео из ЛС", "DM Video Feed"),
                    HerLang.tr("Открыть ролики из переписок", "Watch videos shared inside chats"),
                    "лс сообщения чаты лента отправители видео dm feed", PAGE_HOME, HerMaxShapes.GlyphDrawable.ICON_INBOX, 1, () -> { if (actRef != null) HerDmFeed.showSheet(actRef); }));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Посмотреть позже (очередь)", "Watch Later queue"),
                    HerLang.tr("Открыть отложенные ролики", "Private saved video queue"),
                    "посмотреть позже очередь сохраненные закладки подкаст watch later", PAGE_HOME, HerMaxShapes.GlyphDrawable.ICON_CLOCK, 2, () -> { if (actRef != null) HerWatchLater.showSheet(actRef); }));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("HerMusic и трек профиля", "HerMusic & Profile Anthem"),
                    HerLang.tr("Открыть библиотеку музыки и звуков", "Audio library & saved tracks"),
                    "музыка трек профиль hermusic mp3 звуки music", PAGE_HOME, HerMaxShapes.GlyphDrawable.ICON_MUSIC, 6, () -> { if (actRef != null) HerMusicHub.showMusicHubSheet(actRef); }));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("История просмотров и статистика", "Watch History & Screen Time"),
                    HerLang.tr("Недавние ролики и время в приложении", "Recent videos & 7-day screen time stats"),
                    "история просмотры недавние видео статистика экранное время перерыв history screen time wellbeing", PAGE_HISTORY, HerMaxShapes.GlyphDrawable.ICON_HISTORY, 5));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Центр плагинов (.htp) и редактор .htjs", "Plugins (.htp) & .htjs editor"),
                    HerLang.tr("Плагины, каталог и свои скрипты", "Plugin catalog, scripts & permissions"),
                    "плагин плагины скрипт htjs htp каталог встроенные голосовые plugins", PAGE_PLUGINS, HerMaxShapes.GlyphDrawable.ICON_CODE, 0));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Котики Her на экране", "Her Screen Cats"),
                    HerLang.tr("Физика, количество, размер и тряска", "Physics cats count, size & shake"),
                    "котики кот коты her физика тряска гравитация cats", PAGE_HOME, HerMaxShapes.GlyphDrawable.ICON_SPARK, 1, this::showCatsControlSheet));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Регион TikTok, вход Google и безопасный вход", "Region spoof, Google Login & Safe Login"),
                    HerLang.tr("Выбор страны, OneTap фикс, экономия, OTA", "Country picker, Google browser login & updates"),
                    "регион страна nl us ru вход google гугл onetap пароль безопасный region country", PAGE_SYSTEM, HerMaxShapes.GlyphDrawable.ICON_GLOBE, 3));
            searchIndex.add(new SearchEntry(
                    HerLang.tr("Сбросить к оригиналу / обновления HerTok", "Reset to stock TikTok / Updates"),
                    HerLang.tr("Default пресет, экспорт кода и SHA-256", "Stock reset, preset backup & OTA"),
                    "сброс оригинал бэкап экспорт импорт обновление апдейт sha256 reset ota update", PAGE_SYSTEM, HerMaxShapes.GlyphDrawable.ICON_REFRESH, 6));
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
