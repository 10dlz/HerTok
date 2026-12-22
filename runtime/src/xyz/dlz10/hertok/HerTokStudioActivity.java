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
        HerPluginManager.boot(this);
        host = new StudioHost(this, false, this::finish);
        setContentView(host.root);
        applyWindowBars();
        try {
            Uri data = getIntent() != null ? getIntent().getData() : null;
            if (data != null && ("plugin".equalsIgnoreCase(data.getHost()) || "plugins".equalsIgnoreCase(data.getHost()))) {
                host.renderPage(PAGE_PLUGINS, 0f);
            }
        } catch (Throwable ignored) {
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
                Toast.makeText(this, "Ошибка импорта: " + t.getMessage(), Toast.LENGTH_LONG).show();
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
        String historyQuery = "";
        int historyFilter = HerTokHistory.FILTER_ALL;
        String activeStickerFilter = "Все";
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
            root.setBackgroundColor(theme.bgCanvas);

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
            final int bodyPadH = Math.round(16 * d);
            final int bodyPadT = Math.round(4 * d);
            final int bodyPadBBase = Math.round(32 * d);
            body.setPadding(bodyPadH, bodyPadT, bodyPadH, bodyPadBBase);
            scroll.addView(body, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(scroll, new LinearLayout.LayoutParams(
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
                        } catch (Throwable ignored) {
                        }
                    }
                    if (!embedded) {
                        topBar.setPadding(Math.round(14 * d), topBarPadTBase + Math.max(0, topSys),
                                topBarPadH, topBarPadB);
                    }
                    body.setPadding(bodyPadH, bodyPadT, bodyPadH, bodyPadBBase + Math.max(0, botSys));
                    return insets;
                });
            }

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
            int backColor = theme.isIosGlass() ? theme.primaryAccent : theme.textPrimary;
            backIcon.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_BACK, backColor, false));
            backIcon.setBackground(HerMaxShapes.ripplePill(Color.TRANSPARENT, theme.ripple, 0, 0f));

            themeQuickBtn.setVisibility(page == PAGE_HOME ? View.VISIBLE : View.GONE);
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
                case PAGE_THEME: t = "Оформление"; s = "Три стиля, цвета и аватарки"; break;
                case PAGE_DOCK: t = "Нижняя панель"; s = "Стиль, высота и вкладки"; break;
                case PAGE_STREAKS: t = "Огоньки и стикеры"; s = "Расписание и автоотправка"; break;
                case PAGE_PROFILE: t = "Профиль и значки"; s = "Значки HerTok и форма аватара"; break;
                case PAGE_FEED: t = "Лента и загрузки"; s = "Без водяного знака и фильтры"; break;
                case PAGE_PLAYER: t = "Плеер и звук"; s = "120 Гц, скорость и тихий старт"; break;
                case PAGE_PRIVACY: t = "Приватность и чаты"; s = "Невидимка, звонки и комментарии"; break;
                case PAGE_SYSTEM: t = "Регион и система"; s = "Страна, безопасный вход, сброс и бэкап"; break;
                case PAGE_HISTORY: t = "История просмотров"; s = "Недавние ролики и скачивание"; break;
                case PAGE_PLUGINS: t = "Плагины HerTok"; s = "Модули .htp, скрипты .htjs и каталог"; break;
                case PAGE_HOME:
                default:
                    t = embedded ? ("Студия · v" + HerTokUpdater.CURRENT_VERSION) : "HerTok";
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
            LinearLayout searchBox = buildSearchBarView("Поиск настроек", searchQuery, q -> {});
            EditText searchInput = (EditText) searchBox.getChildAt(1);
            LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sbLp.bottomMargin = Math.round(12 * d);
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
                        addInfoCard(dynamicHost, "Ничего не найдено", "Попробуй запрос «стиль», «история», «котики», «панель» или «регион».");
                    } else {
                        for (int i = 0; i < hits.size(); i++) {
                            SearchEntry e = hits.get(i);
                            int pos = groupPos(i, hits.size());
                            addNavRow(dynamicHost, pos, e.icon, theme.catBg(e.catIdx), theme.catFg(e.catIdx),
                                    e.title, e.subtitle, () -> {
                                        if (e.page == PAGE_HOME) {
                                            searchQuery = "";
                                            renderPage(PAGE_HOME, 1f);
                                            if (e.icon == HerMaxShapes.GlyphDrawable.ICON_CLOCK) {
                                                showWellbeingSheet();
                                            } else {
                                                showCatsControlSheet();
                                            }
                                        } else {
                                            renderPage(e.page, 1f);
                                        }
                                    });
                        }
                    }
                    return;
                }

                // 1. Clean Profile Header Card (NO nested dock, NO truncated 3-column chips!)
                dynamicHost.addView(buildCompactLivePreviewCard(true));

                // 2. Instant 3-Style Switcher (Material You | iOS 26 | Минимал)
                addSectionHeader(dynamicHost, "Стиль интерфейса");
                String[] styleKeys = {"material_you", "ios_glass", "minimal"};
                String[] styleLabels = {"Material You", "iOS 26", "Минимал"};
                dynamicHost.addView(buildSegmentedPills(styleKeys, styleLabels, HerTokConfig.getUiStyle(), key -> {
                    HerTokConfig.applyUiStylePreset(key);
                    refreshThemeAndPage(true);
                }));

                // 3. Flagship 2x2 Quick Control Deck (Material Quick Settings / iOS 26 Control Center / Minimal Bento)
                addSectionHeader(dynamicHost, "Быстрое управление");
                addQuickControlDeck(dynamicHost);

                // 3.5. Clean-Room Plugin Platform Hub (Flagship v3.0.0)
                addSectionHeader(dynamicHost, "Плагины и модули");
                int pActive = HerPluginManager.activeCount();
                int pTotal = HerPluginManager.listAll().size();
                addNavRow(dynamicHost, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_CODE,
                        theme.catBg(0), theme.catFg(0),
                        "Центр плагинов (HerPlugins)",
                        "Встроенные модули, установка .htp / .htjs и каталог",
                        pActive + " / " + pTotal,
                        () -> renderPage(PAGE_PLUGINS, 1f));
                addNavRow(dynamicHost, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_EDIT,
                        theme.catBg(4), theme.catFg(4),
                        "Создать свой скрипт (.htjs)",
                        "Редактор плагинов прямо на телефоне без ПК",
                        "Редактор",
                        () -> HerPluginEditorActivity.launch(ctx, null));

                // 4. Appearance & Navigation
                addSectionHeader(dynamicHost, "Внешний вид");
                addNavRow(dynamicHost, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_PALETTE,
                        theme.catBg(1), theme.catFg(1),
                        "Оформление, 8 иконок и .htui",
                        "Иконка приложения, свои стили .htui, палитры и аватары",
                        polarityLabel(HerTokConfig.getThemeMode()),
                        () -> renderPage(PAGE_THEME, 1f));
                addNavRow(dynamicHost, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_DOCK,
                        theme.catBg(2), theme.catFg(2),
                        "Нижняя панель",
                        "Стиль дока, прозрачность, высота и вкладки",
                        dockModeLabel(HerTokConfig.getDesignMode()),
                        () -> renderPage(PAGE_DOCK, 1f));

                // 4. Feed, Watch History & Player
                addSectionHeader(dynamicHost, "Лента и плеер");
                addNavRow(dynamicHost, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                        theme.catBg(3), theme.catFg(3),
                        "Лента и загрузки",
                        "Скачивание без знака, выбор качества и фильтры",
                        HerTokConfig.isWatermarkFree() ? "Без знака" : null,
                        () -> renderPage(PAGE_FEED, 1f));
                int histCnt = HerTokHistory.count();
                addNavRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_HISTORY,
                        theme.catBg(5), theme.catFg(5),
                        "История просмотров",
                        "Просмотренные ролики с обложками и поиском",
                        histCnt > 0 ? String.valueOf(histCnt) : null,
                        () -> renderPage(PAGE_HISTORY, 1f));
                int todayMin = HerTokWellbeing.getTodayMinutes(ctx);
                int todayVids = HerTokWellbeing.getTodayVideos(ctx);
                int brk = HerTokConfig.getBreakReminderMinutes();
                addNavRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_CLOCK,
                        theme.catBg(0), theme.catFg(0),
                        "Экранное время и график",
                        "Сегодня: " + HerTokWellbeing.formatMinutesLabel(todayMin)
                                + " · " + todayVids + " видео"
                                + (brk > 0 ? (" · перерыв " + brk + "м") : ""),
                        todayMin > 0 ? HerTokWellbeing.formatMinutesLabel(todayMin) : "График",
                        this::showWellbeingSheet);
                addNavRow(dynamicHost, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_PLAY,
                        theme.catBg(4), theme.catFg(4),
                        "Плеер и звук",
                        "120 Гц, Ambilight, жесты, скорость и тихий старт",
                        HerTokConfig.isLockHighHz() ? "120 Гц" : null,
                        () -> renderPage(PAGE_PLAYER, 1f));

                // 5. Profile, Streaks & Privacy
                addSectionHeader(dynamicHost, "Аккаунт и общение");
                addNavRow(dynamicHost, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_BADGE,
                        theme.catBg(0), theme.catFg(0),
                        "Профиль и значки",
                        HerTokConfig.getCurHandle().isEmpty()
                                ? "Облачные значки HerTok и коды активации"
                                : ("@" + HerTokConfig.getCurHandle() + " · значки и стиль профиля"),
                        HerTokConfig.isBadgesEnabled() ? "Значки" : null,
                        () -> renderPage(PAGE_PROFILE, 1f));
                addNavRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_FIRE,
                        theme.catBg(5), theme.catFg(5),
                        "Огоньки и стикеры",
                        "Автоотправка стикеров по расписанию",
                        HerTokConfig.isStreakSchedEnabled() ? HerTokConfig.formatStreakSchedTime() : null,
                        () -> renderPage(PAGE_STREAKS, 1f));
                boolean ghostAny = HerTokConfig.isGhostRead() || HerTokConfig.isGhostTyping()
                        || HerTokConfig.isGhostStory() || HerTokConfig.isGhostProfile();
                addNavRow(dynamicHost, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_SHIELD,
                        theme.catBg(6), theme.catFg(6),
                        "Приватность и чаты",
                        "Невидимка, звонки, группы и комментарии",
                        ghostAny ? "Скрыто" : null,
                        () -> renderPage(PAGE_PRIVACY, 1f));

                // 6. Her-Cats, Region & System
                addSectionHeader(dynamicHost, "Фишки и система");
                addMascotNavRow(dynamicHost, HerMaxShapes.POS_TOP,
                        "Котики Her",
                        HerTokConfig.isCatsEnabled()
                                ? ("На экране: " + HerTokConfig.getCatsCount() + " шт. · физика и реакция на тряску")
                                : "Настоящие коты Her с физикой и реакцией на тряску",
                        HerTokConfig.isCatsEnabled() ? (HerTokConfig.getCatsCount() + " шт.") : "Выкл",
                        this::showCatsControlSheet);
                addNavRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_EDIT,
                        theme.catBg(2), theme.catFg(2),
                        "Редактор экрана",
                        "Скрыть или сдвинуть лишние кнопки в ленте",
                        null,
                        this::launchUiEditor);
                addNavRow(dynamicHost, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_GLOBE,
                        theme.catBg(3), theme.catFg(3),
                        "Регион и система",
                        "Выбор страны, безопасный вход, бэкап и обновления",
                        HerTokConfig.isRegionEnabled() ? HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT) : "Выкл",
                        () -> renderPage(PAGE_SYSTEM, 1f));
                addNavRow(dynamicHost, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_REFRESH,
                        theme.catBg(6), theme.catFg(6),
                        "Как оригинальный TikTok",
                        "Сбросить оформление, фильтры и плагины в 1 нажатие (бэкап сохранится)",
                        "Default",
                        this::confirmResetToStockTikTok);

                if (HerTokConfig.isPendingRestart()) {
                    addSpacer(dynamicHost, 12);
                    addActionButton(dynamicHost, "Перезапустить TikTok", true, this::restartApp);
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

        private LinearLayout buildSearchBarView(String hint, String initialText, StringConsumer onText) {
            LinearLayout searchBox = new LinearLayout(ctx);
            searchBox.setOrientation(LinearLayout.HORIZONTAL);
            searchBox.setGravity(Gravity.CENTER_VERTICAL);
            float rad = theme.isMinimal() ? 10 * d : (theme.isIosGlass() ? 11 * d : 999f);
            int bg = theme.isIosGlass()
                    ? (theme.isDark ? 0xFF1C1C1E : 0xFFE3E3E8)
                    : (theme.isMinimal() ? theme.bgCanvas : theme.surfaceCard);
            float strokeW = theme.isMinimal() ? Math.max(1f, 0.85f * d) : 0f;
            searchBox.setBackground(HerMaxShapes.rounded(bg, theme.strokeSubtle, strokeW, rad));
            int padV = theme.isIosGlass() ? Math.round(1.5f * d) : Math.round(3 * d);
            searchBox.setPadding(Math.round(14 * d), padV, Math.round(12 * d), padV);

            ImageView sIco = new ImageView(ctx);
            sIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_SEARCH, theme.textSecondary, false));
            int icoSz = Math.round((theme.isIosGlass() ? 16.5f : 19f) * d);
            searchBox.addView(sIco, new LinearLayout.LayoutParams(icoSz, icoSz));

            EditText searchInput = new EditText(ctx);
            searchInput.setHint(theme.isIosGlass() && "Поиск настроек".equals(hint) ? "Поиск" : hint);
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
            int avSz = Math.round((theme.isIosGlass() ? 54 : (theme.isMinimal() ? 42 : 48)) * d);
            top.addView(av, new LinearLayout.LayoutParams(avSz, avSz));

            LinearLayout meta = new LinearLayout(ctx);
            meta.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            mLp.leftMargin = Math.round(13 * d);
            mLp.rightMargin = Math.round(8 * d);

            TextView name = new TextView(ctx);
            name.setText(handle.isEmpty() ? "Аккаунт TikTok" : ("@" + handle));
            name.setTextColor(theme.textPrimary);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, theme.isIosGlass() ? 17f : 16f);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            meta.addView(name);

            String regPart = HerTokConfig.isRegionEnabled()
                    ? HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT)
                    : "SIM";
            TextView detail = new TextView(ctx);
            detail.setText(theme.isIosGlass()
                    ? ("Аккаунт HerTok · " + HerTokUpdater.CURRENT_VERSION + " · " + regPart)
                    : (uiStyleLabel(HerTokConfig.getUiStyle())
                            + " · " + HerAvatarShapes.labelFor(HerTokConfig.getAvatarShape())
                            + " · " + regPart));
            detail.setTextColor(theme.textSecondary);
            detail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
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
                    copyToClipboard("hertok_account", copyVal, "Скопировано: " + (!handle.isEmpty() ? "@" + handle : uid));
                });
                LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(Math.round(32 * d), Math.round(32 * d));
                cpLp.rightMargin = Math.round(4 * d);
                top.addView(copyBtn, cpLp);
            }

            if (theme.isIosGlass()) {
                ImageView chev = new ImageView(ctx);
                chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_CHEVRON, theme.textSecondary, false));
                top.addView(chev, new LinearLayout.LayoutParams(Math.round(13.5f * d), Math.round(13.5f * d)));
            } else {
                TextView pill = new TextView(ctx);
                pill.setText(HerTokUpdater.CURRENT_VERSION);
                pill.setTextColor(theme.isMinimal() ? theme.textPrimary : theme.onPrimaryContainer);
                pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                float pRad = theme.isMinimal() ? 7 * d : 999f;
                int pBg = theme.isMinimal() ? theme.surfaceElevated : theme.primaryContainer;
                float pStroke = theme.isMinimal() ? Math.max(1f, 0.8f * d) : 0f;
                pill.setBackground(HerMaxShapes.rippleRounded(pBg, theme.ripple, theme.strokeSubtle, pStroke, pRad));
                pill.setPadding(Math.round(10 * d), Math.round(5 * d), Math.round(10 * d), Math.round(5 * d));
                HerMotion.touch(pill);
                pill.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    showCatsControlSheet();
                });
                top.addView(pill);
            }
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

            // 2. Three UI Styles Switcher: Material You | iOS 26 | Минимал
            addSectionHeader(body, "Стиль интерфейса");
            String[] styleKeys = {"material_you", "ios_glass", "minimal"};
            String[] styleLabels = {"Material You", "iOS 26", "Минимал"};
            body.addView(buildSegmentedPills(styleKeys, styleLabels, HerTokConfig.getUiStyle(), key -> {
                HerTokConfig.applyUiStylePreset(key);
                refreshThemeAndPage(true);
            }));

            // 3. Polarity Segmented Pill: Светлая | Тёмная | AMOLED | Авто
            addSectionHeader(body, "Режим темы");
            String[] modeKeys = {"light", "dark", "amoled", "auto"};
            String[] modeLabels = {"Светлая", "Тёмная", "AMOLED", "Авто"};
            body.addView(buildSegmentedPills(modeKeys, modeLabels, HerTokConfig.getThemeMode(), key -> {
                HerTokConfig.setString(HerTokConfig.KEY_THEME_MODE, key);
                refreshThemeAndPage(true);
            }));

            // 4. Curated Palettes
            addSectionHeader(body, "Цветовые палитры");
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

            // 5. Approved 8 App Icon Varieties Picker
            addSectionHeader(body, "Иконка приложения");
            body.addView(HerPluginsHubView.buildAppIconVarietiesCard(ctx, theme, () -> refreshThemeAndPage(true)));

            // 5.2 Custom .htui Style Packs
            addSectionHeader(body, "Пакеты стилей (.htui)");
            body.addView(HerPluginsHubView.buildStylePacksCard(ctx, theme, makePluginsHostActions()));

            // 5.5 Avatar Shapes Picker
            addSectionHeader(body, "Форма аватарок");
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
            card.setBackground(makeStyledCardDrawable());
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
            prevLbl.setText("Превью панели · нажми или проведи по вкладкам");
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
            addSectionHeader(body, "Стиль нижней панели");
            String[] dKeys = {"ios_glass", "ios_split", "md3", "minimal", "compact"};
            String[] dLabels = {"Glass", "Split", "Material", "Минимал", "Компакт"};
            body.addView(buildSegmentedPills(dKeys, dLabels, HerNavStyler.normalizeMode(HerTokConfig.getDesignMode()), key -> {
                HerTokConfig.setString(HerTokConfig.KEY_DESIGN_MODE, key);
                refreshDockPreview.run();
                HerMotion.selectBounce(liveDock);
            }));

            addSectionHeader(body, "Где использовать liquid glass");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Лента (Главная)",
                    "Живое стекло и преломление видео на главной вкладке",
                    HerTokConfig.isGlassTabHomeEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_TAB_HOME, v);
                        refreshDockPreview.run();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Друзья",
                    "Живое стекло на вкладке видео друзей (выкл = непрозрачная панель, без захвата)",
                    HerTokConfig.isGlassTabFriendsEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_TAB_FRIENDS, v);
                        refreshDockPreview.run();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Входящие",
                    "Живое стекло над списком чатов и уведомлений (выкл = без захвата фона)",
                    HerTokConfig.isGlassTabInboxEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_TAB_INBOX, v);
                        refreshDockPreview.run();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Профиль",
                    "Живое стекло над сеткой роликов в профиле (выкл = без захвата фона)",
                    HerTokConfig.isGlassTabProfileEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_TAB_PROFILE, v);
                        refreshDockPreview.run();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Комментарии и всплывающие окна",
                    "Полупрозрачное стекло и размытие на шторках, комментариях и диалогах",
                    HerTokConfig.isGlassSheetsEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_SHEETS, v);
                        HerNavStyler.refreshActive();
                    });
            addToggleRow(body, HerMaxShapes.POS_BOT, "Капля активной вкладки",
                    "Стеклянная линза-капля, перетекающая при нажатии и свайпе по вкладкам",
                    HerTokConfig.isGlassActiveDropletEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GLASS_ACTIVE_DROPLET, v);
                        refreshDockPreview.run();
                    });

            addSectionHeader(body, "Оптика liquid glass");
            int curRainbow = HerTokConfig.getGlassRainbowPct();
            addSliderRow(body, HerMaxShapes.POS_TOP, "Сила радуги",
                    curRainbow == 0 ? "Выкл" : (curRainbow + "%"),
                    0, 100, curRainbow, val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_GLASS_RAINBOW, val);
                        refreshDockPreview.run();
                        return val == 0 ? "Выкл" : (val + "%");
                    });
            int curRefract = HerTokConfig.getGlassRefractionPct();
            addSliderRow(body, HerMaxShapes.POS_MID, "Сила преломления",
                    curRefract == 0 ? "Выкл" : (curRefract + "%"),
                    0, 100, curRefract, val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_GLASS_REFRACTION, val);
                        refreshDockPreview.run();
                        return val == 0 ? "Выкл" : (val + "%");
                    });
            int curBlur = HerTokConfig.getGlassBlurDp();
            addSliderRow(body, HerMaxShapes.POS_BOT, "Блюр",
                    curBlur == 0 ? "Выкл" : (curBlur + " dp"),
                    0, 24, curBlur, val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_GLASS_BLUR, val);
                        refreshDockPreview.run();
                        return val == 0 ? "Выкл" : (val + " dp");
                    });

            addSectionHeader(body, "Параметры панели");
            addToggleRow(body, HerMaxShapes.POS_TOP, "Включить кастомную панель",
                    "Плавающая капсула iPhone Liquid Glass вместо стандартной полосы TikTok",
                    HerTokConfig.isNavCapsule(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_NAV_CAPSULE, v);
                        HerNavStyler.refreshActive();
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Живой захват контента под панелью",
                    "Общий переключатель живого стекла (выкл — везде обычная панель, минимум нагрева)",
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
                        }
                        chatPreview.update(HerTokStreaks.getSelectedSticker(), false);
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

            addSectionHeader(body, "Рамка аватара, шрифт и вайб");
            body.addView(buildProfileStyleStudioCard(acc));

            addSectionHeader(body, "Форма аватарок");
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
            addActionRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_BADGE,
                    theme.catBg(4), theme.catFg(4),
                    "Каталог всех значков (24)",
                    "Просмотреть все векторные значки HerTok и статус открытия", "24 шт.",
                    () -> {
                        if (activity != null) HerTokBadges.showBadgeCatalogSheet(activity);
                    });
            addActionRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_TAG,
                    theme.catBg(0), theme.catFg(0),
                    "Активировать код или ссылку",
                    "Ввести выданный промокод или deep-link на значок", null,
                    () -> {
                        if (activity != null) {
                            HerTokBadges.showRedeemCodeDialog(activity, () -> renderPage(PAGE_PROFILE, 0f));
                        }
                    });
            addActionRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_FRIENDS,
                    theme.catBg(1), theme.catFg(1),
                    "Владельцы значков (" + HerTokBadges.activeHoldersCount() + ")",
                    "Поиск по всем подтверждённым аккаунтам со значками", null,
                    () -> {
                        if (activity != null) HerTokBadges.showActiveHoldersDialog(activity);
                    });
            addActionRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_CLOUD,
                    theme.catBg(3), theme.catFg(3),
                    "Загрузить стиль профиля в облако",
                    "Сохраняет рамку, шрифт ника и статус вайба для всех пользователей HerTok", null,
                    () -> {
                        HerMaxSheet.showFloatingBanner(ctx, "Облачный стиль профиля",
                                "Публикация в облако HerTok...", HerMaxShapes.GlyphDrawable.ICON_CLOUD, 35);
                        HerTokBadges.publishOwnStyleAsync((ok, msg, resolvedUid) ->
                                HerMaxSheet.showFloatingBanner(ctx,
                                        ok ? "Стиль профиля опубликован" : "Ошибка публикации",
                                        msg,
                                        ok ? HerMaxShapes.GlyphDrawable.ICON_CHECK : HerMaxShapes.GlyphDrawable.ICON_CLOSE,
                                        ok ? 100 : -1));
                    });

            addSpacer(body, 10);
            addActionButton(body, "Синхронизировать значки сейчас", false, () -> {
                HerMaxSheet.showFloatingBanner(ctx, "Синхронизация значков",
                        "Загрузка данных из облака...", HerMaxShapes.GlyphDrawable.ICON_REFRESH, 30);
                HerTokBadges.syncFromCloudAsync(true, (ok, msg, badges) -> {
                    HerMaxSheet.showFloatingBanner(ctx,
                            ok ? "Значки обновлены" : "Ошибка синхронизации",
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
                    : (!handle.isEmpty() ? ("@" + handle) : "Мой профиль HerTok");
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
                    } catch (Throwable ignored) {
                    }
                }
                nickPrevTv.setTextColor(nickCol);
                styleDescTv.setText(HerProfileDecor.shapeTitle(fr) + " · " + HerProfileDecor.colorTitle(fc));

                if (vb != null && !vb.isEmpty()) {
                    vibePillTv.setText("Вайб: " + vb);
                    vibePillTv.setBackground(HerMaxShapes.squircleCard(
                            theme.primaryContainer, 0, theme.isMinimal() ? 6 * d : 999f));
                } else {
                    vibePillTv.setText("Нажми ниже, чтобы задать статус вайба");
                    vibePillTv.setBackground(null);
                }
            };
            vibePillTv.setOnClickListener(v -> promptTextInput(
                    "Статус вайба (виден в профиле значков)",
                    "Например: В эфире / Чилл / HerTok Pro",
                    HerTokConfig.getProfVibe(),
                    val -> {
                        HerTokConfig.setString(HerTokConfig.KEY_PROF_VIBE, val);
                        syncPreview.run();
                    }));

            // Frame shape selector strip
            addStudioSubLabel(card, "Стиль рамки аватара");
            final String[] frameKeys = {"none", "ring", "squircle", "hex", "wave", "neon", "prism", "crown"};
            final String[] frameLabels = {"Без рамки", "Кольцо", "Сквиркл", "Кристалл", "Волна", "Неон", "Призма", "Корона"};
            card.addView(buildChipStrip(frameKeys, frameLabels, HerTokConfig.getProfFrame(), val -> {
                HerTokConfig.setString(HerTokConfig.KEY_PROF_FRAME, val);
                syncPreview.run();
            }));

            // Frame color selector strip
            addStudioSubLabel(card, "Цвет рамки");
            final String[] colKeys = {"theme", "mint", "gold", "coral", "cyan", "violet", "rose", "emerald", "ice"};
            final String[] colLabels = {"Как тема", "Мята", "Золото", "Коралл", "Голубой", "Фиолет", "Розовый", "Изумруд", "Лёд"};
            card.addView(buildChipStrip(colKeys, colLabels, HerTokConfig.getProfFrameColor(), val -> {
                HerTokConfig.setString(HerTokConfig.KEY_PROF_FRAME_COLOR, val);
                syncPreview.run();
            }));

            // Nickname font selector strip
            addStudioSubLabel(card, "Шрифт ника");
            final String[] fontKeys = {"normal", "bold", "mono", "serif"};
            final String[] fontLabels = {"Обычный", "Жирный", "Моно", "Антиква"};
            card.addView(buildChipStrip(fontKeys, fontLabels, HerTokConfig.getProfNickFont(), val -> {
                HerTokConfig.setString(HerTokConfig.KEY_PROF_NICK_FONT, val);
                syncPreview.run();
            }));

            // Nickname color selector strip
            addStudioSubLabel(card, "Оттенок ника");
            final String[] ncKeys = {"", "#FBBF24", "#34D399", "#38BDF8", "#FF6B8B", "#A78BFA"};
            final String[] ncLabels = {"Авто", "Золото", "Мята", "Небо", "Коралл", "Аметист"};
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
            addSectionHeader(body, "Скачивание без водяного знака");
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                    theme.catBg(3), theme.catFg(3),
                    "Без водяного знака TikTok",
                    "Убирает логотип и открывает скрытые загрузки",
                    HerTokConfig.isWatermarkFree(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WATERMARK_FREE, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_TUNE,
                    theme.catBg(1), theme.catFg(1),
                    "Меню выбора качества и MP3",
                    "При нажатии «Сохранить» показывает выбор разрешения, звук или кадр",
                    HerTokConfig.isDlChooserEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DL_CHOOSER, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Всегда макс. качество (HD)",
                    "Предпочитать максимальный битрейт и разрешение при скачивании",
                    HerTokConfig.isPreferMaxQuality(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_PREFER_MAX_QUALITY, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_MUSIC,
                    theme.catBg(6), theme.catFg(6),
                    "Разблокировать все загрузки и звук",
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
            addToggleRow(body, HerMaxShapes.POS_MID, "Сортировать в подпапки",
                    "Разделяет Video, Audio и Slides внутри папки HerTok",
                    HerTokConfig.isDlSubfolders(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DL_SUBFOLDERS, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Сохранять в Download/HerTok",
                    "Общая папка загрузок вместо системных Movies/Music",
                    HerTokConfig.isDlToDownloads(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DL_TO_DOWNLOADS, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Копировать @автора и описание",
                    "Автоматически помещает текст ролика в буфер обмена",
                    HerTokConfig.isDlCopyMeta(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DL_COPY_META, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, "Очищать трекинг в ссылках",
                    "Убирает хвосты слежки при копировании ссылок",
                    HerTokConfig.isCleanLinks(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_CLEAN_LINKS, v));

            addSectionHeader(body, "Фильтры ленты и чистота");
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_SHIELD,
                    theme.catBg(6), theme.catFg(6),
                    "Блокировка рекламы (AdBlock)",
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
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_CALENDAR,
                    theme.catBg(5), theme.catFg(5),
                    "Точная дата публикации", "Показывать дату загрузки и флаг страны в ленте",
                    HerTokConfig.isShowDates(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SHOW_DATES, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Скругление превью-карточек (8dp)",
                    "Аккуратные скруглённые углы плиток в сетках профиля и поиска",
                    HerTokConfig.isCardCorners(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_CARD_CORNERS, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_LAYERS,
                    theme.catBg(0), theme.catFg(0),
                    "Zen-режим (скрыть все кнопки справа)", "Минималистичная лента без правой панели кнопок",
                    HerTokConfig.isZenFeed(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_ZEN_FEED, v));
            addActionRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_TUNE,
                    theme.catBg(2), theme.catFg(2),
                    "Выборочно скрыть кнопки справа",
                    "Лайк, комментарии, избранное или репост по отдельности", null,
                    this::showRightRailSheet);

            addSectionHeader(body, "Умный фильтр контента");
            String[] blTokens = HerTokConfig.getBlacklistTokens();
            String blSub = blTokens.length == 0
                    ? "Слова, #хештеги и @авторы через запятую (сейчас пусто)"
                    : ("Активно слов: " + blTokens.length + " (" + HerTokConfig.getBlacklistRaw() + ")");
            addActionRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_CLOSE,
                    theme.catBg(4), theme.catFg(4),
                    "Чёрный список слов и хештегов",
                    blSub, blTokens.length > 0 ? String.valueOf(blTokens.length) : null,
                    () -> promptTextInput(
                            "Чёрный список ленты",
                            "Слова, #хештеги или ники через запятую",
                            HerTokConfig.getBlacklistRaw(),
                            val -> {
                                HerTokConfig.setString(HerTokConfig.KEY_BLACKLIST, val);
                                renderPage(PAGE_FEED, 0f);
                            }));

            int minLikesVal = Math.min(50000, Math.max(0, HerTokConfig.getMinLikes()));
            addSliderRow(body, HerMaxShapes.POS_MID, "Мин. лайков для показа",
                    minLikesVal == 0 ? "Выкл" : (minLikesVal >= 1000 ? ((minLikesVal / 1000) + "K") : String.valueOf(minLikesVal)),
                    0, 50, minLikesVal / 1000, val -> {
                        int actual = val * 1000;
                        HerTokConfig.setInt(HerTokConfig.KEY_MIN_LIKES, actual);
                        return actual == 0 ? "Выкл" : (val + "K");
                    });

            int maxAgeVal = Math.min(720, Math.max(0, HerTokConfig.getMaxAgeHours()));
            addSliderRow(body, HerMaxShapes.POS_MID, "Макс. возраст видео (свежесть)",
                    maxAgeVal == 0 ? "Любой" : (maxAgeVal >= 24 ? ((maxAgeVal / 24) + " дн.") : (maxAgeVal + " ч")),
                    0, 30, maxAgeVal / 24, val -> {
                        int hours = val * 24;
                        HerTokConfig.setInt(HerTokConfig.KEY_MAX_AGE_HOURS, hours);
                        return val == 0 ? "Любой" : (val + " дн.");
                    });

            int minDur = Math.min(60, Math.max(0, HerTokConfig.getMinDurationSec()));
            addSliderRow(body, HerMaxShapes.POS_BOT, "Мин. длительность видео",
                    minDur == 0 ? "Любая" : (minDur + " сек"),
                    0, 60, minDur, val -> {
                        int snapped = (val / 5) * 5;
                        HerTokConfig.setInt(HerTokConfig.KEY_MIN_DURATION_SEC, snapped);
                        return snapped == 0 ? "Любая" : (snapped + " сек");
                    });
        }

        private void showRightRailSheet() {
            if (activity == null || activity.isFinishing()) return;
            Dialog dlg = HerMaxSheet.createDialog(activity, true);
            LinearLayout sheet = HerMaxSheet.makeSheetSurface(activity, theme, true);
            HerMaxSheet.addHeader(sheet, theme, "Правая панель в ленте",
                    "Выбери кнопки, которые нужно скрыть с экрана видео");

            LinearLayout box = new LinearLayout(activity);
            box.setOrientation(LinearLayout.VERTICAL);
            addToggleRow(box, HerMaxShapes.POS_TOP, "Скрыть кнопку лайка",
                    "Убирает сердечко и счётчик лайков справа",
                    HerTokConfig.isHideDigg(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_DIGG, v));
            addToggleRow(box, HerMaxShapes.POS_MID, "Скрыть кнопку комментариев",
                    "Убирает иконку комментариев с правой панели",
                    HerTokConfig.isHideCommentBtn(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_COMMENT_BTN, v));
            addToggleRow(box, HerMaxShapes.POS_MID, "Скрыть кнопку избранного",
                    "Убирает закладку сохранения с правой панели",
                    HerTokConfig.isHideFavBtn(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_FAV_BTN, v));
            addToggleRow(box, HerMaxShapes.POS_BOT, "Скрыть кнопку «Поделиться»",
                    "Убирает стрелку репоста с правой панели",
                    HerTokConfig.isHideShareBtn(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_SHARE_BTN, v));
            sheet.addView(box);

            TextView closeBtn = HerMaxSheet.makePillBtn(activity, theme, "Готово", 1, v -> dlg.dismiss());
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
            addSectionHeader(body, "Плавность, Ambilight и перемотка");
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_BOLT,
                    theme.catBg(5), theme.catFg(5),
                    "Макс. частота 120 Гц",
                    "Фиксирует максимальную герцовку экрана в TikTok",
                    HerTokConfig.isLockHighHz(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_LOCK_HIGH_HZ, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_SPARK,
                    theme.catBg(0), theme.catFg(0),
                    "Живой Cinema Ambilight",
                    "Подсветка верхнего и нижнего края экрана живыми цветами видео",
                    HerTokConfig.isAmbientGlow(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_AMBIENT_GLOW, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Автоскролл после видео",
                    "Автоматически перелистывает ролик после окончания",
                    HerTokConfig.isAutoScroll(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_AUTO_SCROLL, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Всегда показывать полосу перемотки",
                    "Полоса прогресса видна даже на коротких видео",
                    HerTokConfig.isAlwaysSeekbar(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_ALWAYS_SEEKBAR, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_PLAY,
                    theme.catBg(4), theme.catFg(4),
                    "Волновая полоса плеер-бара",
                    "Выразительная анимированная волна перемотки в стиле выбранной темы",
                    HerTokConfig.isWavySeek(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WAVY_SEEK, v));

            addSectionHeader(body, "Скорость и авто-пропуск");
            int defSp = Math.round(HerTokConfig.getDefaultSpeed() * 100f);
            addSliderRow(body, HerMaxShapes.POS_TOP, "Скорость по умолчанию",
                    String.format(Locale.US, "%.2f×", HerTokConfig.getDefaultSpeed()),
                    75, 250, defSp, val -> {
                        float sp = Math.round(val / 5f) * 0.05f;
                        HerTokConfig.setFloat(HerTokConfig.KEY_DEFAULT_SPEED, sp);
                        return String.format(Locale.US, "%.2f×", sp);
                    });
            int holdSp = Math.round(HerTokConfig.getHoldSpeed() * 100f);
            addSliderRow(body, HerMaxShapes.POS_MID, "Скорость при удержании",
                    String.format(Locale.US, "%.2f×", HerTokConfig.getHoldSpeed()),
                    125, 400, holdSp, val -> {
                        float sp = Math.round(val / 25f) * 0.25f;
                        HerTokConfig.setFloat(HerTokConfig.KEY_HOLD_SPEED, sp);
                        return String.format(Locale.US, "%.2f×", sp);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Авто-пропуск интеграций и рекламы",
                    "Умно перематывает рекламные блоки внутри ролика по меткам",
                    HerTokConfig.isSponsorSkip(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SPONSOR_SKIP, v));
            int introSec = Math.min(15, Math.max(0, HerTokConfig.getSkipIntroSec()));
            addSliderRow(body, HerMaxShapes.POS_BOT, "Авто-пропуск начала ролика",
                    introSec == 0 ? "Выкл" : (introSec + " сек"),
                    0, 15, introSec, val -> {
                        HerTokConfig.setInt(HerTokConfig.KEY_SKIP_INTRO_SEC, val);
                        return val == 0 ? "Выкл" : (val + " сек");
                    });

            addSectionHeader(body, "Жесты и быстрые инструменты");
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_TUNE,
                    theme.catBg(3), theme.catFg(3),
                    "Плавающая кнопка меню в ленте",
                    "Быстрый доступ к X-Ray, скорости, замку, редактору и загрузчику",
                    HerTokConfig.isFloatingTool(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_FLOATING_TOOL, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Жесты яркости и громкости по краям",
                    "Свайп по узкому левому/правому краю меняет яркость и звук",
                    HerTokConfig.isEdgeSwipes(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_EDGE_SWIPES, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, "Двойной тап по краям (перемотка)",
                    "Двойное нажатие слева или справа перематывает видео",
                    HerTokConfig.isTouchZones(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_TOUCH_ZONES, v));

            addSpacer(body, 6);
            String[] seekKeys = {"5", "10", "15"};
            String[] seekLabels = {"Шаг 5 сек", "Шаг 10 сек", "Шаг 15 сек"};
            body.addView(buildSegmentedPills(seekKeys, seekLabels, String.valueOf(HerTokConfig.getDtapSeekSec()), k -> {
                try {
                    HerTokConfig.setInt(HerTokConfig.KEY_DTAP_SEEK_SEC, Integer.parseInt(k));
                } catch (Throwable ignored) {
                }
            }));

            addSectionHeader(body, "Звук и защита глаз");
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_VOLUME,
                    theme.catBg(1), theme.catFg(1),
                    "Тихий запуск TikTok",
                    "Выключать звук медиа при первом открытии приложения",
                    HerTokConfig.isMuteOnLaunch(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_MUTE_ON_LAUNCH, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Отключить слепящий HDR",
                    "Убирает резкие вспышки яркости экрана на HDR-роликах",
                    HerTokConfig.isDisableHdr(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_DISABLE_HDR, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Ограничитель громкости + мягкий старт",
                    "Защищает слух от резких скачков громкости в ленте",
                    HerTokConfig.isAudioLimiter(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_AUDIO_LIMITER, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_AUDIO_FADE_IN, v);
                    });
            int limPct = Math.max(25, Math.min(100, HerTokConfig.getAudioLimitPct()));
            addSliderRow(body, HerMaxShapes.POS_MID, "Потолок громкости",
                    limPct + "%", 25, 100, limPct, val -> {
                        int snapped = Math.round(val / 5f) * 5;
                        HerTokConfig.setInt(HerTokConfig.KEY_AUDIO_LIMIT_PCT, snapped);
                        return snapped + "%";
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_MOON,
                    theme.catBg(2), theme.catFg(2),
                    "Ночной фильтр глаз",
                    "Мягкое тёплое янтарное затемнение при просмотре в темноте",
                    HerTokConfig.isBurnEye(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_BURN_EYE, v);
                        if (activity != null) HerNightFilter.applyToActivity(activity);
                    });
            int warmLvl = Math.max(10, Math.min(75, HerTokConfig.getBurnEyeLevel()));
            addSliderRow(body, HerMaxShapes.POS_BOT, "Интенсивность тёплого фильтра",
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
            addSectionHeader(body, "Режим невидимки");
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_EYE,
                    theme.catBg(6), theme.catFg(6),
                    "Скрыть прочтение в ЛС",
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
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_LOCK,
                    theme.catBg(0), theme.catFg(0),
                    "Антиудаление сообщений",
                    "Сохраняет сообщения в чате серым со значком корзинки",
                    HerTokConfig.isKeepRecalled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_KEEP_RECALLED, v));
            int recCnt = HerTokGhost.recalledArchiveCount();
            addActionRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_TRASH,
                    theme.catBg(5), theme.catFg(5),
                    "Архив удалённых сообщений",
                    "Спасённые тексты ЛС с быстрым копированием",
                    recCnt > 0 ? (recCnt + " шт.") : "Пусто",
                    () -> {
                        Activity a = activity != null ? activity : HerMaxSheet.unwrapActivity(ctx);
                        if (a != null) HerPluginsHubView.showDeletedMessagesArchiveSheet(a, theme);
                    });

            addSectionHeader(body, "Комментарии");
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_INBOX,
                    theme.catBg(1), theme.catFg(1),
                    "Кастомное меню по удержанию",
                    "По умолчанию выключено, чтобы работало обычное меню TikTok",
                    HerTokConfig.isCommentCopy(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_COMMENT_COPY, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Сохранять фото и стикеры",
                    "Скачивание картинок и стикеров без водяного знака",
                    HerTokConfig.isSaveStickers(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SAVE_STICKERS, v));
            addToggleRow(body, HerMaxShapes.POS_BOT, "Голосовые и фото в комментариях",
                    "Включает расширенные функции комментариев",
                    HerTokConfig.isVoiceComments(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_VOICE_COMMENTS, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_COMMENT_PHOTOS, v);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_TRANSLATE_COMMENTS, v);
                    });

            addSectionHeader(body, "Звонки и группы");
            addToggleRow(body, HerMaxShapes.POS_SINGLE, HerMaxShapes.GlyphDrawable.ICON_FRIENDS,
                    theme.catBg(3), theme.catFg(3),
                    "Разблокировать звонки и группы",
                    "Включает аудио/видеозвонки и групповые чаты во всех регионах",
                    HerTokConfig.isUnlockCallsAndGroups(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_UNLOCK_CALLS_GROUPS, v));
        }

        // =====================================================================
        // PAGE 8: SCREEN EDITOR, REGION SPOOF & SYSTEM
        // =====================================================================

        private void buildSystemPage() {
            addSectionHeader(body, "Редактор экрана");
            addActionRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_EDIT,
                    theme.catBg(2), theme.catFg(2),
                    "Открыть редактор элементов",
                    "Скрытие, прозрачность, масштаб и сдвиг кнопок поверх ленты", null,
                    this::launchUiEditor);
            addActionRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_LAYERS,
                    theme.catBg(1), theme.catFg(1),
                    "Готовые наборы чистоты",
                    "Чистая лента, режим кино или сброс всех скрытий", null,
                    () -> {
                        if (activity != null) HerFeedGestures.showCleanlinessPresetsSheet(activity, theme, null);
                    });

            addSectionHeader(body, "Регион ленты");
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_GLOBE,
                    theme.catBg(3), theme.catFg(3),
                    "Включить смену региона",
                    "Обходит региональные ограничения ленты и рекомендаций",
                    HerTokConfig.isRegionEnabled(), v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_REGION_ENABLED, v);
                        renderPage(PAGE_SYSTEM, 0f);
                    });
            HerTokConfig.RegionPreset curReg = HerTokConfig.findRegionByIso(HerTokConfig.getRegionIso());
            String regTitle = curReg != null
                    ? (curReg.flag() + " · " + curReg.displayName() + " (" + curReg.carrierName + ")")
                    : HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT);
            addActionRow(body, HerMaxShapes.POS_BOT, "Страна: " + regTitle,
                    "Нажми для выбора страны (после смены перезапусти TikTok)",
                    this::showRegionPickerSheet);

            addSectionHeader(body, "Котики Her");
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_SPARK,
                    theme.catBg(5), theme.catFg(5),
                    "Котики поверх экрана",
                    "Настоящие коты Her с гравитацией — можно гладить и кидать",
                    HerTokConfig.isCatsEnabled(), v -> {
                        if (v) {
                            HerCatPlayground.summonCats(activity, Math.max(1, HerTokConfig.getCatsCount()));
                        } else {
                            HerCatPlayground.banishAll(activity);
                        }
                        renderPage(PAGE_SYSTEM, 0f);
                    });
            addToggleRow(body, HerMaxShapes.POS_MID, "Реакция на тряску телефона",
                    "При тряске и наклоне устройства коты физически трясутся и подпрыгивают",
                    HerTokConfig.isCatsShakeEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_SHAKE, v));
            addActionRow(body, HerMaxShapes.POS_BOT, "Настроить котов",
                    "Количество, размер, лунная гравитация и кнопка встряхивания",
                    this::showCatsControlSheet);

            addSectionHeader(body, "Система и резервные копии");
            addToggleRow(body, HerMaxShapes.POS_TOP, HerMaxShapes.GlyphDrawable.ICON_COG,
                    theme.catBg(0), theme.catFg(0),
                    "Вкладка HerTok в настройках TikTok",
                    "Встроенный переключатель TikTok / HerTok наверху настроек",
                    HerTokConfig.isStudioRowEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_STUDIO_ROW, v));
            addToggleRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_BELL,
                    theme.catBg(4), theme.catFg(4),
                    "Блокировать запрос уведомлений",
                    "Убирает навязчивые всплывающие окна о push-уведомлениях",
                    HerTokConfig.isBlockPushNag(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_BLOCK_PUSH_NAG, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Вход через Google в браузере",
                    "Отключает OneTap/Passkey и исправляет вход через Google",
                    HerTokConfig.isGoogleAuthFallback(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_GOOGLE_AUTH_FALLBACK, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Безопасный вход (авто-пауза региона)",
                    "Временно отключает подмену SIM на экранах входа в аккаунт",
                    HerTokConfig.isSafeLoginMode(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_SAFE_LOGIN_MODE, v));
            addActionRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_REFRESH,
                    theme.catBg(5), theme.catFg(5),
                    "Сбросить всё к оригинальному TikTok",
                    "Выключает док, акценты, фильтры и плагины (сохраняя бэкап в слот #1)",
                    "Default",
                    this::confirmResetToStockTikTok);
            addToggleRow(body, HerMaxShapes.POS_MID, "Тактильный отклик",
                    "Мягкая вибрация при переключении вкладок и тумблеров",
                    HerTokConfig.isHapticsEnabled(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_HAPTIC_ENGINE, v));
            addToggleRow(body, HerMaxShapes.POS_MID, "Экономия ресурсов",
                    "Отключает тяжёлые эффекты для слабых устройств",
                    HerTokConfig.isWeakPhoneMode(), v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WEAK_PHONE, v));
            addActionRow(body, HerMaxShapes.POS_MID, HerMaxShapes.GlyphDrawable.ICON_COPY,
                    theme.catBg(1), theme.catFg(1),
                    "Скопировать код настроек",
                    "Экспортировать все настройки в буфер обмена", null,
                    () -> {
                        String code = HerTokConfig.encodePresetUri("hertok");
                        copyToClipboard("hertok_preset", code, "Код настроек скопирован");
                    });
            addActionRow(body, HerMaxShapes.POS_BOT, HerMaxShapes.GlyphDrawable.ICON_REFRESH,
                    theme.catBg(6), theme.catFg(6),
                    "Центр обновлений HerTok",
                    "Версия HerTok " + HerTokUpdater.CURRENT_VERSION + " · Проверка и установка с SHA-256",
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
                            Toast.makeText(ctx, "Не удалось открыть выбор файла: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        // Opened from embedded TikTok Settings tab: launch full Studio directly on Plugins tab
                        Intent i = new Intent(ctx, HerTokStudioActivity.class);
                        i.setData(Uri.parse("hertok://plugins"));
                        if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        ctx.startActivity(i);
                        Toast.makeText(ctx, "Открыта полная студия для выбора файла", Toast.LENGTH_SHORT).show();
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
                Toast.makeText(ctx, "Настройки сброшены к оригинальному TikTok", Toast.LENGTH_LONG).show();
                refreshThemeAndPage(true);
                return;
            }
            HerMaxSheet.showMessageDialog(
                    a, theme,
                    "Сбросить к оригинальному TikTok?",
                    "Кастомный док, цвета, фильтры ленты и плагины будут выключены — TikTok станет как оригинал.\n\nТекущие настройки автоматически сохранятся в Пресет #1, чтобы ты мог вернуть их в любой момент.",
                    "Сбросить",
                    () -> {
                        HerTokConfig.resetToStockTikTok();
                        Toast.makeText(ctx, "Сброшено к оригиналу (бэкап в Пресет #1)", Toast.LENGTH_LONG).show();
                        refreshThemeAndPage(true);
                    },
                    "Отмена", null);
        }

        // =====================================================================
        // PAGE 9: WATCH HISTORY BROWSER (Thumbnails, Filter Chips, Download, Delete)
        // =====================================================================

        private void buildHistoryPage() {
            addToggleRow(body, HerMaxShapes.POS_SINGLE, "Сохранять историю просмотров",
                    "Запоминает просмотренные ролики локально с превью-обложками",
                    HerTokConfig.isWatchHistoryEnabled(),
                    v -> HerTokConfig.setBoolean(HerTokConfig.KEY_WATCH_HISTORY, v));

            addSpacer(body, 10);
            final LinearLayout listHost = new LinearLayout(ctx);
            listHost.setOrientation(LinearLayout.VERTICAL);

            final Runnable[] renderListRef = new Runnable[1];
            LinearLayout searchBox = buildSearchBarView("Поиск по автору, звуку или описанию", historyQuery, q -> {
                historyQuery = q;
                if (renderListRef[0] != null) renderListRef[0].run();
            });
            LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sbLp.bottomMargin = Math.round(8 * d);
            body.addView(searchBox, sbLp);

            // History filter chips: Все / Сегодня / Фото / Длинные
            String[] fKeys = {
                String.valueOf(HerTokHistory.FILTER_ALL),
                String.valueOf(HerTokHistory.FILTER_TODAY),
                String.valueOf(HerTokHistory.FILTER_PHOTOS),
                String.valueOf(HerTokHistory.FILTER_LONG)
            };
            String[] fLabels = {"Все", "Сегодня", "Фото", "> 30 сек"};
            View fBar = buildSegmentedPills(fKeys, fLabels, String.valueOf(historyFilter), k -> {
                try {
                    historyFilter = Integer.parseInt(k);
                } catch (Throwable ignored) {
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
                                    ? "История пока пуста"
                                    : "Ничего не найдено",
                            historyQuery.trim().isEmpty() && historyFilter == HerTokHistory.FILTER_ALL
                                    ? "Просмотренные ролики из ленты появятся здесь с обложками — их можно будет открыть заново или скачать без знака."
                                    : "Попробуй сменить фильтр или изменить текст поиска.");
                    return;
                }
                int limit = Math.min(items.size(), 90);
                addSectionHeader(listHost, "Недавние видео (" + items.size() + ")");
                SimpleDateFormat sdf = new SimpleDateFormat("dd.MM · HH:mm", Locale.getDefault());
                for (int i = 0; i < limit; i++) {
                    final HerTokHistory.Entry entry = items.get(i);
                    int pos = groupPos(i, limit);
                    final String who = !entry.handle.isEmpty()
                            ? ("@" + entry.handle)
                            : (!entry.author.isEmpty() ? entry.author : ("Видео " + entry.aid));
                    addHistoryThumbRow(listHost, pos, entry, who, sdf,
                            () -> showHistoryEntryActions(entry, who, () -> renderListRef[0].run()));
                }
                if (historyQuery.trim().isEmpty() && historyFilter == HerTokHistory.FILTER_ALL) {
                    addSpacer(listHost, 12);
                    addActionButton(listHost, "Очистить историю просмотров", false, () -> {
                        HerTokHistory.clear();
                        HerMaxSheet.showFloatingBanner(ctx, "История очищена",
                                "Локальный список просмотров удалён", HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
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
                        ? (entry.photoCount + "Ф")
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

            titles.add("Открыть ролик в TikTok");
            subs.add("Перейти к видео " + who);
            actions.add(() -> openAwemeInTikTok(entry.aid, shareUrl));

            if (!entry.videoUrl.isEmpty()) {
                titles.add("Скачать видео без водяного знака");
                subs.add("Сохранить MP4 в галерею");
                actions.add(() -> HerTokDownloader.downloadMediaAsync(ctx, entry.videoUrl, false, slug, null));
            }
            if (!entry.audioUrl.isEmpty()) {
                titles.add("Скачать звук");
                subs.add("Сохранить аудиодорожку ролика");
                actions.add(() -> HerTokDownloader.downloadMediaAsync(ctx, entry.audioUrl, true, slug + "_audio", null));
            }
            if (!entry.coverUrl.isEmpty()) {
                titles.add("Скачать обложку (HD JPG)");
                subs.add("Сохранить превью-кадр ролика");
                actions.add(() -> HerTokDownloader.downloadImageAsync(ctx, entry.coverUrl, slug + "_cover", null));
            }
            titles.add("Скопировать ссылку");
            subs.add(shareUrl);
            actions.add(() -> copyToClipboard("hertok_video_url", shareUrl, "Ссылка скопирована"));

            titles.add("Удалить из истории");
            subs.add("Убрать только этот ролик из списка");
            actions.add(() -> {
                HerTokHistory.remove(entry.aid);
                HerMaxSheet.showFloatingBanner(ctx, "Удалено из истории", who,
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
                } catch (Throwable ignored) {
                }
            }
            try {
                Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(fallbackWebUrl));
                if (!(ctx instanceof Activity)) web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(web);
            } catch (Throwable ignored) {
                Toast.makeText(ctx, "Не удалось открыть ролик", Toast.LENGTH_SHORT).show();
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
                        "Котики Her",
                        active
                                ? ("На экране: " + cnt + " шт. · перетаскивай их или потряси телефон")
                                : "Настоящие маскоты Her с гравитацией и реакцией на тряску");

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
                        active ? "+1 котик" : "Включить котов", 1, v -> {
                            HerCatPlayground.summonCats(activity, active ? 1 : Math.max(1, HerTokConfig.getCatsCount()));
                            if (refreshRef[0] != null) refreshRef[0].run();
                            renderPage(currentPage, 0f);
                        });
                LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f);
                b1.rightMargin = Math.round(5 * d);
                rowActions.addView(addBtn, b1);

                TextView fishBtn = HerMaxSheet.makePillBtn(activity, theme, "Рыбка", 0, v -> {
                    HerCatPlayground.dropFishTreat(activity);
                    if (refreshRef[0] != null) refreshRef[0].run();
                });
                LinearLayout.LayoutParams bf = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f);
                bf.rightMargin = Math.round(5 * d);
                rowActions.addView(fishBtn, bf);

                TextView tossBtn = HerMaxSheet.makePillBtn(activity, theme, "Встряхнуть", 0, v -> {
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

                // Shake & Gravity toggles row
                LinearLayout rowPhysics = new LinearLayout(activity);
                rowPhysics.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rpl = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rpl.bottomMargin = Math.round(8 * d);

                boolean shakeOn = HerTokConfig.isCatsShakeEnabled();
                TextView shakeBtn = HerMaxSheet.makePillBtn(activity, theme,
                        shakeOn ? "Тряска: Вкл" : "Тряска: Выкл",
                        shakeOn ? 1 : 2, v -> {
                            HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_SHAKE, !shakeOn);
                            if (refreshRef[0] != null) refreshRef[0].run();
                        });
                LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                sbLp.rightMargin = Math.round(6 * d);
                rowPhysics.addView(shakeBtn, sbLp);

                boolean zeroG = HerTokConfig.isCatsZeroG();
                TextView gravBtn = HerMaxSheet.makePillBtn(activity, theme,
                        zeroG ? "Гравитация: Луна" : "Гравитация: Земля",
                        zeroG ? 1 : 2, v -> {
                            HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_ZERO_G, !zeroG);
                            if (refreshRef[0] != null) refreshRef[0].run();
                        });
                LinearLayout.LayoutParams gbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                gbLp.leftMargin = Math.round(6 * d);
                rowPhysics.addView(gravBtn, gbLp);
                sheet.addView(rowPhysics, rpl);

                TextView hideBtn = HerMaxSheet.makePillBtn(activity, theme,
                        active ? "Выключить котов" : "Закрыть",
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

            HerMaxSheet.addHeader(sheet, theme, "Цифровое благополучие",
                    "Локальная статистика просмотра за 7 дней и напоминания");

            float cardRad = theme.isMinimal() ? 12 * d : (theme.isIosGlass() ? 18 * d : 22 * d);
            LinearLayout hero = new LinearLayout(activity);
            hero.setOrientation(LinearLayout.HORIZONTAL);
            hero.setGravity(Gravity.CENTER_VERTICAL);
            hero.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));
            hero.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, cardRad));

            addWbStatCol(hero, HerTokWellbeing.formatMinutesLabel(todayMin), "Сегодня");
            addWbStatCol(hero, todayVids + " шт.", "Роликов");
            addWbStatCol(hero, HerTokWellbeing.formatMinutesLabel(avgMin), "Среднее / д");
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
                    ? ("Сегодня (" + todayStat.shortLabel + "): " + todayStat.minutes + " мин · " + todayStat.videos + " видео")
                    : "Нет данных за неделю");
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
                                dayReadoutTv.setText((idx == days.size() - 1 ? "Сегодня" : "День")
                                        + " (" + ds.shortLabel + "): " + ds.minutes + " мин · " + ds.videos + " видео");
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
            remLbl.setText("Напоминание о перерыве");
            remLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            remLbl.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            remLbl.setTextColor(theme.textSecondary);
            remLbl.setPadding(Math.round(4 * d), 0, 0, Math.round(6 * d));
            sheet.addView(remLbl);

            String[] brKeys = {"0", "15", "30", "45", "60"};
            String[] brLabels = {"Выкл", "15 мин", "30 мин", "45 мин", "1 час"};
            View brBar = buildSegmentedPills(brKeys, brLabels,
                    String.valueOf(HerTokConfig.getBreakReminderMinutes()), k -> {
                        try {
                            HerTokConfig.setInt(HerTokConfig.KEY_BREAK_REMINDER_MIN, Integer.parseInt(k));
                            renderPage(currentPage, 0f);
                        } catch (Throwable ignored) {
                        }
                    });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.bottomMargin = Math.round(12 * d);
            sheet.addView(brBar, blp);

            LinearLayout btns = new LinearLayout(activity);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            TextView resetBtn = HerMaxSheet.makePillBtn(activity, theme, "Сбросить сегодня", 2, v -> {
                HerTokWellbeing.resetTodayStats(ctx);
                dlg.dismiss();
                HerMaxSheet.showFloatingBanner(ctx, "Статистика за сегодня сброшена",
                        "Счётчик времени и видео обнулён", HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
                renderPage(currentPage, 0f);
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            rlp.rightMargin = Math.round(8 * d);
            btns.addView(resetBtn, rlp);
            btns.addView(HerMaxSheet.makePillBtn(activity, theme, "Готово", 1, v -> dlg.dismiss()),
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
            HerMaxSheet.showBottomListSheet(activity, theme, "Выбери регион",
                    "После выбора перезапусти TikTok", null, titles, subs, activeIdx, idx -> {
                        HerTokConfig.applyRegionPreset(all.get(idx).iso);
                        Toast.makeText(ctx, "Регион изменён — перезапусти TikTok", Toast.LENGTH_LONG).show();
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
            float divInset = theme.isIosGlass() ? 60f : (theme.isMinimal() ? 48f : 16f);
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, divInset));
            int hPad = Math.round(15 * d);
            int vPad = theme.isIosGlass() ? Math.round(11.5f * d) : (theme.isMinimal() ? Math.round(12 * d) : Math.round(13.5f * d));
            row.setPadding(hPad, vPad, Math.round(14 * d), vPad);

            Bitmap catBmp = HerCatPlayground.getMascotPreviewBitmap(ctx, 0);
            if (theme.isMinimal()) {
                FrameLayout slot = new FrameLayout(ctx);
                ImageView iv = new ImageView(ctx);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if (catBmp != null) {
                    iv.setImageBitmap(catBmp);
                    slot.addView(iv, new FrameLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d), Gravity.CENTER));
                } else {
                    iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                            HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.primaryAccent, false));
                    slot.addView(iv, new FrameLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d), Gravity.CENTER));
                }
                row.addView(slot, new LinearLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d)));
            } else if (theme.isIosGlass()) {
                int boxSz = Math.round(32 * d);
                FrameLayout icoBox = new FrameLayout(ctx);
                icoBox.setBackground(HerMaxShapes.iosTileDrawable(0xFFFF9500));
                ImageView iv = new ImageView(ctx);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if (catBmp != null) {
                    iv.setImageBitmap(catBmp);
                    icoBox.addView(iv, new FrameLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d), Gravity.CENTER));
                } else {
                    iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                            HerMaxShapes.GlyphDrawable.ICON_SPARK, 0xFFFFFFFF, true));
                    icoBox.addView(iv, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
                }
                row.addView(icoBox, new LinearLayout.LayoutParams(boxSz, boxSz));
            } else {
                int boxSz = Math.round(42 * d);
                FrameLayout icoBox = new FrameLayout(ctx);
                icoBox.setBackground(HerMaxShapes.SoftEmblemDrawable.m3Scallop(theme.catBg(1), 0));
                ImageView iv = new ImageView(ctx);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if (catBmp != null) {
                    iv.setImageBitmap(catBmp);
                    icoBox.addView(iv, new FrameLayout.LayoutParams(Math.round(33 * d), Math.round(33 * d), Gravity.CENTER));
                } else {
                    iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                            HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.catFg(1), true));
                    icoBox.addView(iv, new FrameLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d), Gravity.CENTER));
                }
                row.addView(icoBox, new LinearLayout.LayoutParams(boxSz, boxSz));
            }

            populateNavRowContent(row, title, subtitle, statusChip, onClick);
            addGroupedChild(parent, row, pos);
        }

        private void addQuickControlDeck(LinearLayout parent) {
            LinearLayout grid = new LinearLayout(ctx);
            grid.setOrientation(LinearLayout.VERTICAL);

            LinearLayout r1 = new LinearLayout(ctx);
            r1.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            r1Lp.bottomMargin = Math.round(8 * d);

            boolean catsOn = HerTokConfig.isCatsEnabled();
            View catsTile = buildQuickDeckTile(
                    HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.catBg(5), theme.catFg(5),
                    "Котики Her",
                    catsOn ? ("Вкл · " + HerTokConfig.getCatsCount() + " шт.") : "Нажми, чтобы призвать",
                    catsOn,
                    () -> {
                        if (catsOn) {
                            HerCatPlayground.banishAll(activity);
                        } else {
                            HerCatPlayground.summonCats(activity, Math.max(1, HerTokConfig.getCatsCount()));
                        }
                        renderPage(PAGE_HOME, 0f);
                    },
                    this::showCatsControlSheet);

            boolean wmFree = HerTokConfig.isWatermarkFree();
            View dlTile = buildQuickDeckTile(
                    HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD, theme.catBg(3), theme.catFg(3),
                    "Без знака",
                    wmFree ? "Чистые видео HD" : "Водяной знак",
                    wmFree,
                    () -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_WATERMARK_FREE, !wmFree);
                        renderPage(PAGE_HOME, 0f);
                    },
                    () -> renderPage(PAGE_FEED, 1f));

            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            leftLp.rightMargin = Math.round(4 * d);
            LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            rightLp.leftMargin = Math.round(4 * d);
            r1.addView(catsTile, leftLp);
            r1.addView(dlTile, rightLp);
            grid.addView(r1, r1Lp);

            LinearLayout r2 = new LinearLayout(ctx);
            r2.setOrientation(LinearLayout.HORIZONTAL);

            boolean ghostOn = HerTokConfig.isGhostRead() || HerTokConfig.isGhostTyping()
                    || HerTokConfig.isGhostProfile() || HerTokConfig.isGhostStory();
            View ghostTile = buildQuickDeckTile(
                    HerMaxShapes.GlyphDrawable.ICON_EYE, theme.catBg(6), theme.catFg(6),
                    "Невидимка",
                    ghostOn ? "Скрытие активно" : "Обычный режим",
                    ghostOn,
                    () -> {
                        boolean next = !ghostOn;
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_READ, next);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_TYPING, next);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_PROFILE, next);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_GHOST_STORY, next);
                        renderPage(PAGE_HOME, 0f);
                    },
                    () -> renderPage(PAGE_PRIVACY, 1f));

            boolean hzOn = HerTokConfig.isLockHighHz();
            View hzTile = buildQuickDeckTile(
                    HerMaxShapes.GlyphDrawable.ICON_BOLT, theme.catBg(1), theme.catFg(1),
                    "Плавность 120 Гц",
                    hzOn ? "Макс. частота" : "Авто-частота",
                    hzOn,
                    () -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_LOCK_HIGH_HZ, !hzOn);
                        renderPage(PAGE_HOME, 0f);
                    },
                    () -> renderPage(PAGE_PLAYER, 1f));

            LinearLayout.LayoutParams leftLp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            leftLp2.rightMargin = Math.round(4 * d);
            LinearLayout.LayoutParams rightLp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            rightLp2.leftMargin = Math.round(4 * d);
            r2.addView(ghostTile, leftLp2);
            r2.addView(hzTile, rightLp2);
            grid.addView(r2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gridLp.bottomMargin = Math.round(4 * d);
            parent.addView(grid, gridLp);
        }

        private View buildQuickDeckTile(
                int iconType, int tileAccentBg, int tileAccentFg,
                String title, String sub, boolean active,
                Runnable onTap, Runnable onLongPress) {
            LinearLayout tile = new LinearLayout(ctx);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(Math.round(13 * d), Math.round(12 * d), Math.round(12 * d), Math.round(12 * d));

            if (theme.isIosGlass()) {
                int bg = active
                        ? ((tileAccentBg & 0x00FFFFFF) | (theme.isDark ? 0x3D000000 : 0x22000000))
                        : theme.surfaceCard;
                int st = active ? ((tileAccentBg & 0x00FFFFFF) | 0x70000000) : theme.strokeSubtle;
                tile.setBackground(HerMaxShapes.rippleRounded(bg, theme.ripple, st, Math.max(1f, 0.85f * d), 18 * d));
            } else if (theme.isMinimal()) {
                int bg = theme.surfaceCard;
                int st = active ? theme.primaryAccent : theme.strokeSubtle;
                tile.setBackground(HerMaxShapes.rippleRounded(bg, theme.ripple, st, Math.max(1f, (active ? 1.15f : 0.85f) * d), 11 * d));
            } else {
                int bg = active ? theme.primaryContainer : theme.surfaceCard;
                tile.setBackground(HerMaxShapes.rippleRounded(bg, theme.ripple, 0, 0f, 22 * d));
            }

            LinearLayout topRow = new LinearLayout(ctx);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            if (theme.isMinimal()) {
                ImageView iv = new ImageView(ctx);
                int pri = active ? theme.textPrimary : theme.textSecondary;
                int sec = active ? theme.primaryAccent : HerVectorIcons.deriveSecondary(theme.textSecondary, 0.55f);
                iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, pri, sec, false));
                topRow.addView(iv, new LinearLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d)));
                topRow.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
                View led = new View(ctx);
                led.setBackground(HerMaxShapes.rounded(
                        active ? theme.primaryAccent : Color.TRANSPARENT,
                        active ? 0 : theme.strokeSubtle, Math.max(1f, 1.0f * d), 999f));
                topRow.addView(led, new LinearLayout.LayoutParams(Math.round(8 * d), Math.round(8 * d)));
            } else if (theme.isIosGlass()) {
                FrameLayout emblem = new FrameLayout(ctx);
                int eBg = active ? tileAccentBg : (theme.isDark ? 0x33FFFFFF : 0x1A000000);
                emblem.setBackground(HerMaxShapes.iosTileDrawable(eBg));
                ImageView iv = new ImageView(ctx);
                iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        iconType, active ? 0xFFFFFFFF : theme.textSecondary, true));
                emblem.addView(iv, new FrameLayout.LayoutParams(Math.round(17 * d), Math.round(17 * d), Gravity.CENTER));
                topRow.addView(emblem, new LinearLayout.LayoutParams(Math.round(30 * d), Math.round(30 * d)));
                topRow.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
                TextView st = new TextView(ctx);
                st.setText(active ? "ВКЛ" : "ВЫКЛ");
                st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                st.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                st.setTextColor(active ? (theme.isDark ? 0xFFFFFFFF : tileAccentBg) : theme.textSecondary);
                topRow.addView(st);
            } else {
                FrameLayout emblem = new FrameLayout(ctx);
                emblem.setBackground(active
                        ? HerMaxShapes.SoftEmblemDrawable.m3Scallop(theme.primaryAccent, 0)
                        : HerMaxShapes.pill(tileAccentBg, 0, 0f));
                ImageView iv = new ImageView(ctx);
                iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        iconType, active ? theme.onPrimaryAccent : tileAccentFg, true));
                emblem.addView(iv, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
                topRow.addView(emblem, new LinearLayout.LayoutParams(Math.round(36 * d), Math.round(36 * d)));
            }
            tile.addView(topRow);

            TextView t = new TextView(ctx);
            t.setText(title);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            t.setTextColor(theme.isMaterialYou() && active ? theme.onPrimaryContainer : theme.textPrimary);
            t.setPadding(0, Math.round(9 * d), 0, Math.round(1.5f * d));
            tile.addView(t);

            TextView s = new TextView(ctx);
            s.setText(sub);
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            s.setTextColor(theme.isMaterialYou() && active ? theme.onPrimaryContainer : theme.textSecondary);
            if (theme.isMaterialYou() && active) s.setAlpha(0.78f);
            tile.addView(s);

            HerMotion.touch(tile);
            tile.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerMotion.selectBounce(tile);
                if (onTap != null) onTap.run();
            });
            if (onLongPress != null) {
                tile.setOnLongClickListener(v -> {
                    HerMotion.hapticTick(v);
                    onLongPress.run();
                    return true;
                });
            }
            return tile;
        }

        private View buildRowIconWell(int iconType, int badgeBg, int badgeFg) {
            if (theme.isMinimal()) {
                ImageView iv = new ImageView(ctx);
                iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        iconType, theme.textPrimary, theme.primaryAccent, false));
                iv.setLayoutParams(new LinearLayout.LayoutParams(Math.round(21 * d), Math.round(21 * d)));
                return iv;
            }
            if (theme.isIosGlass()) {
                int boxSz = Math.round(32 * d);
                FrameLayout icoBox = new FrameLayout(ctx);
                icoBox.setBackground(HerMaxShapes.iosTileDrawable(badgeBg));
                ImageView iv = new ImageView(ctx);
                iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, 0xFFFFFFFF, true));
                icoBox.addView(iv, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
                icoBox.setLayoutParams(new LinearLayout.LayoutParams(boxSz, boxSz));
                return icoBox;
            }
            boolean highlightShape = (iconType == HerMaxShapes.GlyphDrawable.ICON_PALETTE
                    || iconType == HerMaxShapes.GlyphDrawable.ICON_BADGE
                    || iconType == HerMaxShapes.GlyphDrawable.ICON_FIRE);
            int boxSz = Math.round(42 * d);
            FrameLayout icoCircle = new FrameLayout(ctx);
            icoCircle.setBackground(highlightShape
                    ? HerMaxShapes.SoftEmblemDrawable.m3Scallop(badgeBg, 0)
                    : HerMaxShapes.pill(badgeBg, 0, 0f));
            ImageView iv = new ImageView(ctx);
            iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, badgeFg, true));
            icoCircle.addView(iv, new FrameLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d), Gravity.CENTER));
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
            float divInset = theme.isIosGlass() ? 60f : (theme.isMinimal() ? 48f : 16f);
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, divInset));
            int vPad = theme.isIosGlass() ? Math.round(11.5f * d) : (theme.isMinimal() ? Math.round(12 * d) : Math.round(13.5f * d));
            row.setPadding(Math.round(15 * d), vPad, Math.round(14 * d), vPad);

            row.addView(buildRowIconWell(iconType, badgeBg, badgeFg));
            populateNavRowContent(row, title, subtitle, statusChip, onClick);
            addGroupedChild(parent, row, pos);
        }

        private void populateNavRowContent(
                LinearLayout row, String title, String subtitle, String statusChip, Runnable onClick) {
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.leftMargin = Math.round((theme.isIosGlass() ? 13f : (theme.isMinimal() ? 12f : 14f)) * d);
            clp.rightMargin = Math.round(8 * d);

            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, theme.isIosGlass() ? 15.8f : (theme.isMinimal() ? 14.8f : 15.4f));
            t.setTypeface(Typeface.create(theme.isIosGlass() ? "sans-serif" : "sans-serif-medium", Typeface.NORMAL));
            col.addView(t);

            if (subtitle != null && !subtitle.isEmpty()) {
                TextView s = new TextView(ctx);
                s.setText(subtitle);
                s.setTextColor(theme.textSecondary);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
                s.setMaxLines(theme.isIosGlass() ? 1 : 2);
                s.setEllipsize(TextUtils.TruncateAt.END);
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
                if (theme.isIosGlass()) {
                    chip.setTextColor(theme.textSecondary);
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.2f);
                    chip.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                    chLp.rightMargin = Math.round(5 * d);
                } else if (theme.isMinimal()) {
                    chip.setTextColor(theme.textSecondary);
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                    chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    chip.setBackground(HerMaxShapes.rounded(theme.surfaceElevated, theme.strokeSubtle, Math.max(1f, 0.8f * d), 6 * d));
                    chip.setPadding(Math.round(7.5f * d), Math.round(3 * d), Math.round(7.5f * d), Math.round(3 * d));
                    chLp.rightMargin = Math.round(7 * d);
                } else {
                    chip.setTextColor(theme.onPrimaryContainer);
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
                    chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    chip.setBackground(HerMaxShapes.rounded(theme.primaryContainer, 0, 0f, 999f));
                    chip.setPadding(Math.round(9 * d), Math.round(3.5f * d), Math.round(9 * d), Math.round(3.5f * d));
                    chLp.rightMargin = Math.round(6 * d);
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
                if (onClick != null) onClick.run();
            });
        }

        private interface BoolConsumer {
            void accept(boolean value);
        }

        private void addToggleRow(
                LinearLayout parent, int pos, String title, String subtitle,
                boolean initial, BoolConsumer onChange) {
            addToggleRow(parent, pos, 0, 0, 0, title, subtitle, initial, onChange);
        }

        private void addToggleRow(
                LinearLayout parent, int pos, int iconType, int badgeBg, int badgeFg,
                String title, String subtitle, boolean initial, BoolConsumer onChange) {
            boolean hasIcon = iconType > 0;
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            float divInset = hasIcon ? (theme.isIosGlass() ? 60f : (theme.isMinimal() ? 48f : 16f)) : 16f;
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, divInset));
            int vPad = theme.isIosGlass() ? Math.round(11.5f * d) : (theme.isMinimal() ? Math.round(12 * d) : Math.round(13.5f * d));
            row.setPadding(Math.round((hasIcon ? 15 : 16) * d), vPad, Math.round(14 * d), vPad);

            if (hasIcon) {
                row.addView(buildRowIconWell(iconType, badgeBg, badgeFg));
            }

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (hasIcon) {
                clp.leftMargin = Math.round((theme.isIosGlass() ? 13f : (theme.isMinimal() ? 12f : 14f)) * d);
            }
            clp.rightMargin = Math.round(12 * d);

            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, theme.isIosGlass() ? 15.5f : 15f);
            t.setTypeface(Typeface.create(theme.isIosGlass() ? "sans-serif" : "sans-serif-medium", Typeface.NORMAL));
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
            row.addView(sw, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            row.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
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
            float divInset = hasIcon ? (theme.isIosGlass() ? 60f : (theme.isMinimal() ? 48f : 16f)) : 16f;
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, divInset));
            int vPad = theme.isIosGlass() ? Math.round(12f * d) : (theme.isMinimal() ? Math.round(12 * d) : Math.round(13.5f * d));
            row.setPadding(Math.round((hasIcon ? 15 : 16) * d), vPad, Math.round(15 * d), vPad);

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
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, theme.isIosGlass() ? 15.5f : 15f);
            t.setTypeface(Typeface.create(theme.isIosGlass() ? "sans-serif" : "sans-serif-medium", Typeface.NORMAL));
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
            int chevColor = theme.isIosGlass()
                    ? (theme.isDark ? 0x6EFFFFFF : 0x523C3C43)
                    : theme.textSecondary;
            int chevSz = Math.round((theme.isIosGlass() ? 13 : (theme.isMinimal() ? 15 : 17)) * d);
            chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHEVRON, chevColor, false));
            row.addView(chev, new LinearLayout.LayoutParams(chevSz, chevSz));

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
            float outerRad = theme.isMinimal() ? 8 * d : (theme.isIosGlass() ? 10.5f * d : 999f);
            final float innerRad = theme.isMinimal() ? 6 * d : (theme.isIosGlass() ? 8.2f * d : 999f);
            int wrapBg = theme.isIosGlass()
                    ? (theme.isDark ? 0xFF1C1C1E : 0xFFE5E5EA)
                    : (theme.isMinimal() ? theme.bgCanvas : theme.surfaceCard);
            float wrapStroke = theme.isMinimal() ? Math.max(1f, 0.85f * d) : 0f;
            wrap.setBackground(HerMaxShapes.rounded(wrapBg, theme.strokeSubtle, wrapStroke, outerRad));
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
                    HerMotion.selectBounce(b);
                    for (int j = 0; j < btns.length; j++) {
                        styleSegmentOption(btns[j], j == idx, innerRad);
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
                selBg = theme.isDark ? 0xFF3A3A3C : 0xFFFFFFFF;
                selFg = theme.textPrimary;
                selStroke = theme.isDark ? 0x26FFFFFF : 0x12000000;
                strokeW = Math.max(1f, 0.6f * d);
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
                    ? Math.round(4 * d)
                    : HerMaxShapes.styleGroupGapPx(theme, d);
            parent.addView(child, lp);
        }

        private void copyToClipboard(String label, String text, String toastMsg) {
            try {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, text));
                if (toastMsg != null && !toastMsg.isEmpty()) {
                    Toast.makeText(ctx, toastMsg, Toast.LENGTH_SHORT).show();
                }
            } catch (Throwable ignored) {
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

        private static String uiStyleLabel(String style) {
            if ("ios_glass".equals(style)) return "iOS 26";
            if ("minimal".equals(style)) return "Минимал";
            return "Material You";
        }

        private static String dockModeLabel(String mode) {
            String m = HerNavStyler.normalizeMode(mode);
            if ("ios_split".equals(m)) return "Split";
            if ("md3".equals(m)) return "Material";
            if ("minimal".equals(m)) return "Минимал";
            if ("compact".equals(m)) return "Компакт";
            return "Glass";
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
            searchIndex.add(new SearchEntry("Оформление, три стиля и цвета", "Material You, iOS 26, Минимал, спектр и аватарки", "стиль цвет тема палитра amoled ios минимал аватар форма клевер", PAGE_THEME, HerMaxShapes.GlyphDrawable.ICON_PALETTE, 1));
            searchIndex.add(new SearchEntry("Нижняя панель", "Glass, Split, Material, Минимал, высота и вкладки", "панель док dock айфон iphone стекло вкладки", PAGE_DOCK, HerMaxShapes.GlyphDrawable.ICON_DOCK, 2));
            searchIndex.add(new SearchEntry("История просмотров", "Обложки, фильтры, поиск, открытие и удаление", "история просмотры недавние видео найти смотрел обложки", PAGE_HISTORY, HerMaxShapes.GlyphDrawable.ICON_HISTORY, 5));
            searchIndex.add(new SearchEntry("Экранное время и благополучие", "График за 7 дней, видео за день и таймер перерыва", "экранное время благополучие график статистика перерыв таймер", PAGE_HOME, HerMaxShapes.GlyphDrawable.ICON_CLOCK, 0));
            searchIndex.add(new SearchEntry("Огоньки и стикеры", "Расписание отправки, дни недели и твои стикеры", "огонек огоньки стикер стикеры streak расписание время автоотправка", PAGE_STREAKS, HerMaxShapes.GlyphDrawable.ICON_FIRE, 5));
            searchIndex.add(new SearchEntry("Лента, фильтры и чёрный список", "Скачивание без знака, подпапки, слова-фильтры и правые кнопки", "скачать загрузка водяной знак mp3 звук реклама adblock черный список фильтры лайки кнопки", PAGE_FEED, HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD, 3));
            searchIndex.add(new SearchEntry("Плеер, Ambilight, 120 Гц и жесты", "Живой Ambilight, скорость, свайпы по краям, авто-пропуск и фильтр глаз", "плеер скорость 120 гц амбилайт ambilight перемотка свайпы яркость громкость тепло ночной hdr фильтр глаза пропуск", PAGE_PLAYER, HerMaxShapes.GlyphDrawable.ICON_PLAY, 4));
            searchIndex.add(new SearchEntry("Приватность, звонки и комментарии", "Невидимка в ЛС, переводчик комментов, звонки и группы", "приватность невидимка прочтение комменты перевод звонки группы голосовые", PAGE_PRIVACY, HerMaxShapes.GlyphDrawable.ICON_SHIELD, 6));
            searchIndex.add(new SearchEntry("Профиль, рамки аватара и 24 значка", "Рамка аватара, шрифт ника, вайб, каталог значков и коды", "значки бейджи код ссылка профиль рамка вайб шрифт каталог", PAGE_PROFILE, HerMaxShapes.GlyphDrawable.ICON_BADGE, 0));
            searchIndex.add(new SearchEntry("Регион, редактор экрана и OTA-обновления", "Смена страны, скрытие кнопок, вход Google, бэкап и SHA-256 апдейт", "редактор скрыть регион страна пресет обновление ota", PAGE_SYSTEM, HerMaxShapes.GlyphDrawable.ICON_GLOBE, 3));
            searchIndex.add(new SearchEntry("Котики Her с физикой, рыбкой и тряской", "Настоящие коты Her, гравитация, трюки и угощение", "котики кот коты her физика тряска гравитация рыбка", PAGE_HOME, HerMaxShapes.GlyphDrawable.ICON_SPARK, 1));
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
