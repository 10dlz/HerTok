/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.ActionBar;
import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * HerTok Studio — Material You 3 Expressive Settings Center (Pixel-inspired grouped cards,
 * tonal hero header, vector GlyphDrawables, zero emojis, zero system white AlertDialogs).
 */
public final class HerTokStudioActivity extends Activity {
    private static final String KEY_TUTOR_SEEN = "ui_tutor_seen";

    private static final String SEC_PROFILE = "profile";
    private static final String SEC_THEME = "theme";
    private static final String SEC_DOCK = "dock";
    private static final String SEC_FEED = "feed";
    private static final String SEC_PLAYER = "player";
    private static final String SEC_STREAKS = "streaks";
    private static final String SEC_SYSTEM = "system";

    private HerTokTheme theme;
    private FrameLayout rootShell;
    private LinearLayout topBar;
    private FrameLayout backBtn;
    private TextView headerTitle;
    private TextView headerSub;
    private LinearLayout searchWrap;
    private EditText searchInput;
    private ScrollView mainScroll;
    private LinearLayout stageHost;
    private FrameLayout restartBar;

    private FrameLayout tutorBackdrop;
    private LinearLayout tutorCard;
    private int tutorStep = 0;

    private String currentSection = null; // null = Home Hub
    private String searchQuery = "";
    private boolean badgeCatalogExpanded = false;
    private int savedScrollY = 0;

    private static final class SearchEntry {
        final String sectionTitle;
        final String title;
        final String keywords;
        final View view;

        SearchEntry(String sectionTitle, String title, String keywords, View view) {
            this.sectionTitle = sectionTitle;
            this.title = title;
            this.keywords = (sectionTitle + " " + title + " " + keywords).toLowerCase(Locale.ROOT);
            this.view = view;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setTheme(android.R.style.Theme_Material_NoActionBar);
        super.onCreate(savedInstanceState);
        try {
            ActionBar ab = getActionBar();
            if (ab != null) ab.hide();
        } catch (Throwable ignored) {
        }

        HerTokConfig.init(getApplicationContext());
        HerTokBadges.initAndStartAutoSync(getApplicationContext());
        theme = HerTokTheme.resolve(this);
        buildShell();
        HerMotion.enter(stageHost, 1f);
        handleDeepLink(getIntent());

        if (!HerTokConfig.getBoolean(KEY_TUTOR_SEEN, false)) {
            stageHost.postDelayed(() -> openTutorial(0), 220L);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleDeepLink(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (currentSection == null && searchQuery.isEmpty() && stageHost != null) {
            renderStageImmediate(false);
        }
        refreshRestartBar();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (tutorBackdrop != null) {
            closeTutorial(true);
            return;
        }
        if (!searchQuery.isEmpty()) {
            searchInput.setText("");
            return;
        }
        if (currentSection != null) {
            navigateBackToHub();
            return;
        }
        super.onBackPressed();
    }

    private void handleDeepLink(Intent intent) {
        if (intent == null) return;
        Uri data = intent.getData();
        if (data == null) return;
        if ("preset".equalsIgnoreCase(data.getHost()) || data.getQueryParameter("data") != null || data.getQueryParameter("preset") != null) {
            String json = HerTokConfig.decodePresetPayload(data.toString());
            if (!json.isEmpty()) {
                showImportPresetLinkDialog(json);
                return;
            }
        }
        String code = data.getQueryParameter("code");
        if (code == null || code.isEmpty()) code = data.getQueryParameter("c");
        if (code == null || code.isEmpty()) code = data.getQueryParameter("redeem");
        String raw = code != null && !code.isEmpty() ? code : data.toString();
        String extracted = HerTokBadges.extractRedeemCode(raw);
        if (!extracted.isEmpty()) {
            HerTokBadges.showRedeemCodeDialogPrefilled(this, extracted, () -> renderStageImmediate(false));
        } else if (data.toString().contains("streaks")) {
            navigateToSection(SEC_STREAKS);
        }
    }

    // ---- Shell Chrome (Single Clean Header + Pixel Search Bar) ----

    private void buildShell() {
        theme = HerTokTheme.resolve(this);
        applyWindowColors();

        int prevY = mainScroll != null ? mainScroll.getScrollY() : savedScrollY;

        rootShell = new FrameLayout(this);
        rootShell.setBackgroundColor(theme.bgCanvas);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);

        // Single HerStore Top App Bar
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(16), dp(14), dp(16), dp(10));

        backBtn = makeCircleIconBtn(HerMaxShapes.GlyphDrawable.ICON_BACK, theme.textPrimary, theme.surfaceCard, v -> onBackPressed());
        topBar.addView(backBtn);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMargins(dp(12), 0, dp(6), 0);

        headerTitle = new TextView(this);
        headerTitle.setTextColor(theme.textPrimary);
        headerTitle.setTextSize(19f);
        headerTitle.setLetterSpacing(-0.015f);
        headerTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        headerTitle.setSingleLine(true);
        headerTitle.setEllipsize(TextUtils.TruncateAt.END);

        headerSub = new TextView(this);
        headerSub.setTextColor(theme.textSecondary);
        headerSub.setTextSize(11f);
        headerSub.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
        headerSub.setSingleLine(true);
        headerSub.setEllipsize(TextUtils.TruncateAt.END);

        titleCol.addView(headerTitle);
        titleCol.addView(headerSub);
        topBar.addView(titleCol, tlp);

        // Compact Icon Action Buttons (HerStore outlined squircles)
        FrameLayout codeBtn = makeCircleIconBtn(HerMaxShapes.GlyphDrawable.ICON_TAG, theme.primaryAccent, theme.surfaceCard,
                v -> HerTokBadges.showRedeemCodeDialogPrefilled(this, "", () -> renderStageImmediate(false)));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(38), dp(38));
        clp.rightMargin = dp(6);
        topBar.addView(codeBtn, clp);

        FrameLayout guideBtn = makeCircleIconBtn(HerMaxShapes.GlyphDrawable.ICON_BOOK, theme.textPrimary, theme.surfaceCard,
                v -> openTutorial(0));
        topBar.addView(guideBtn, new LinearLayout.LayoutParams(dp(38), dp(38)));
        outer.addView(topBar);

        // HerStore Outlined Search Bar
        searchWrap = new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setPadding(dp(14), dp(6), dp(10), dp(6));
        searchWrap.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, cardStroke(), dp(16)));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMargins(dp(16), dp(2), dp(16), dp(12));

        ImageView searchIcon = new ImageView(this);
        searchIcon.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                HerMaxShapes.GlyphDrawable.ICON_SEARCH, theme.textSecondary));
        searchWrap.addView(searchIcon, new LinearLayout.LayoutParams(dp(18), dp(18)));

        searchInput = new EditText(this);
        searchInput.setHint("Поиск по настройкам...");
        searchInput.setHintTextColor(theme.textSecondary);
        searchInput.setTextColor(theme.textPrimary);
        searchInput.setTextSize(14.5f);
        searchInput.setBackground(null);
        searchInput.setSingleLine(true);
        searchInput.setPadding(dp(12), dp(6), dp(8), dp(6));
        searchInput.setText(searchQuery);
        if (!searchQuery.isEmpty()) searchInput.setSelection(searchQuery.length());
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String next = s == null ? "" : s.toString().trim();
                if (!next.equals(searchQuery)) {
                    searchQuery = next;
                    renderStageImmediate(true);
                }
            }
        });
        searchWrap.addView(searchInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout clearBtn = new FrameLayout(this);
        clearBtn.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
        ImageView clearIco = new ImageView(this);
        clearIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CLOSE, theme.textSecondary));
        clearBtn.addView(clearIco, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        clearBtn.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            searchInput.setText("");
        });
        searchWrap.addView(clearBtn, new LinearLayout.LayoutParams(dp(32), dp(32)));
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                clearBtn.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
            }
        });
        outer.addView(searchWrap, slp);

        // Main Scroll Stage
        mainScroll = new ScrollView(this);
        mainScroll.setVerticalScrollBarEnabled(false);
        stageHost = new LinearLayout(this);
        stageHost.setOrientation(LinearLayout.VERTICAL);
        stageHost.setPadding(dp(16), dp(2), dp(16), dp(96));
        mainScroll.addView(stageHost);

        outer.addView(mainScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        rootShell.addView(outer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        restartBar = buildFloatingRestartBar();
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        rlp.setMargins(dp(16), dp(8), dp(16), dp(16));
        rootShell.addView(restartBar, rlp);

        setContentView(rootShell);
        renderStageImmediate(false);
        refreshRestartBar();
        if (prevY > 0) {
            final int targetY = prevY;
            mainScroll.post(() -> mainScroll.scrollTo(0, targetY));
        }
    }

    private int cardStroke() {
        return theme.strokeSubtle;
    }

    private void restyleKeepingScroll() {
        savedScrollY = mainScroll != null ? mainScroll.getScrollY() : 0;
        buildShell();
    }

    private void navigateToSection(String sectionId) {
        if (sectionId == null) {
            navigateBackToHub();
            return;
        }
        HerMotion.hapticTick(rootShell);
        if (!searchQuery.isEmpty()) {
            searchQuery = "";
            searchInput.setText("");
        }
        currentSection = sectionId;
        savedScrollY = 0;
        HerMotion.navigate(stageHost, 1f, () -> {
            renderStageImmediate(false);
            if (mainScroll != null) mainScroll.scrollTo(0, 0);
        });
    }

    private void navigateBackToHub() {
        HerMotion.hapticTick(rootShell);
        currentSection = null;
        HerMotion.navigate(stageHost, -1f, () -> {
            renderStageImmediate(false);
            if (mainScroll != null) mainScroll.scrollTo(0, 0);
        });
    }

    private void renderStageImmediate(boolean animateSearch) {
        if (stageHost == null) return;
        stageHost.removeAllViews();

        if (!searchQuery.isEmpty()) {
            updateHeaderText("Поиск", "Найдено по запросу «" + searchQuery + "»");
            renderSearchResults(searchQuery);
            if (animateSearch) HerMotion.change(stageHost);
            return;
        }

        if (currentSection == null) {
            updateHeaderText("HerTok Studio",
                    "HerTok v" + HerTokUpdater.CURRENT_VERSION
                            + (HerTokConfig.isWeakPhoneMode() ? " · Эко" : " · " + theme.name));
            renderHomeHub();
            HerMotion.staggerChildren(stageHost);
        } else {
            updateHeaderText(sectionTitle(currentSection), "HerTok Studio");
            renderSectionDetail(currentSection);
            HerMotion.staggerChildren(stageHost);
        }
    }

    private void updateHeaderText(String title, String sub) {
        if (headerTitle != null) headerTitle.setText(title);
        if (headerSub != null) headerSub.setText(sub);
    }

    // ---- Level 1: Expressive Material You Hero + Clean Grouped Pixel Settings Hub ----

    private void renderHomeHub() {
        // 1. Vibrant Expressive Hero Profile Card
        stageHost.addView(buildHeroCard());

        // 2. Group 1: Appearance & Personalization
        addSectionHeaderLabel("Оформление и профиль");
        LinearLayout lookGroup = makeHubGroupContainer();

        HerTokBadges.AccountSnapshot me = HerTokBadges.resolveCurrentAccount();
        String uidOrHandle = me != null && !me.uid.isEmpty() ? me.uid : HerTokConfig.getCurUid();
        List<HerTokBadges.BadgeItem> myBadges = HerTokBadges.getBadgeItemsForTarget(uidOrHandle);
        int badgeCnt = myBadges != null ? myBadges.size() : 0;

        addHubRow(lookGroup, 0, SEC_PROFILE, HerMaxShapes.GlyphDrawable.ICON_BADGE,
                "Профиль и значки",
                badgeCnt > 0
                        ? (formatCountRu(badgeCnt, "значок", "значка", "значков") + " · Рамка, шрифт и стиль")
                        : "Рамка аватара, цвет ника и 24 значка");
        addGroupDivider(lookGroup);

        addHubRow(lookGroup, 1, SEC_THEME, HerMaxShapes.GlyphDrawable.ICON_PALETTE,
                "Темы и палитра",
                theme.name + " · " + (HerTokConfig.isTotalGlass() ? "Стекло вкл" : "Чистые тона")
                        + " · " + HerTokConfig.getUiZoomPct() + "%");
        addGroupDivider(lookGroup);

        int hiddenCount = parseHiddenRules().size();
        addHubRow(lookGroup, 2, SEC_DOCK, HerMaxShapes.GlyphDrawable.ICON_DOCK,
                "Панель и редактор",
                "Капсула, вкладки и скрытие" + (hiddenCount > 0 ? (" · Скрыто: " + hiddenCount) : ""));
        stageHost.addView(lookGroup);

        // 3. Group 2: Feed, Player, Streaks, Region
        addSectionHeaderLabel("Лента, плеер и система");
        LinearLayout featGroup = makeHubGroupContainer();

        int feedAct = countActiveFeedFilters();
        addHubRow(featGroup, 3, SEC_FEED, HerMaxShapes.GlyphDrawable.ICON_TUNE,
                "Лента и фильтры",
                "Реклама, типы постов, стоп-слова · " + feedAct);
        addGroupDivider(featGroup);

        addHubRow(featGroup, 4, SEC_PLAYER, HerMaxShapes.GlyphDrawable.ICON_PLAY,
                "Плеер и загрузки",
                (HerTokConfig.isLockHighHz() ? "120 Гц · " : "") + "MP4/MP3 без знака и история");
        addGroupDivider(featGroup);

        int stCnt = HerTokStreaks.getTrackedStreaks().size();
        int planCnt = HerTokStreaks.getThreeDayPlans().size();
        addHubRow(featGroup, 5, SEC_STREAKS, HerMaxShapes.GlyphDrawable.ICON_FIRE,
                "Огоньки и приватность",
                "Серии: " + stCnt + (planCnt > 0 ? (" · План 3 дн: " + planCnt) : "") + " · Невидимка ЛС");
        addGroupDivider(featGroup);

        addHubRow(featGroup, 6, SEC_SYSTEM, HerMaxShapes.GlyphDrawable.ICON_GLOBE,
                "Регион и система",
                HerTokConfig.flagEmoji(HerTokConfig.getRegionIso()) + " (" + HerTokConfig.getRegionCarrier() + ") · Профили и OTA");
        addGroupDivider(featGroup);

        int wbMin = HerTokWellbeing.getTodayMinutes(this);
        int wbVids = HerTokWellbeing.getTodayVideos(this);
        int wbLimit = HerTokConfig.getBreakReminderMinutes();
        addHubCustomRow(featGroup, 4, HerMaxShapes.GlyphDrawable.ICON_CLOCK,
                "Цифровое благополучие",
                "Сегодня: " + HerTokWellbeing.formatMinutesLabel(wbMin) + " · " + wbVids + " видео"
                        + (wbLimit > 0 ? (" · Пауза: " + wbLimit + " мин") : ""),
                v -> showDigitalWellbeingDialog());
        stageHost.addView(featGroup);
    }

    private void addHubCustomRow(LinearLayout parent, int catIndex, int iconType, String title, String subtitle, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(12), dp(12), dp(12));
        row.setBackground(HerMaxShapes.rippleSquircle(Color.TRANSPARENT, theme.primaryContainer, 0, dp(18)));

        FrameLayout emblem = new FrameLayout(this);
        emblem.setBackground(new HerMaxShapes.SoftEmblemDrawable(theme.catBg(catIndex), theme.strokeSubtle, false));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, theme.catFg(catIndex)));
        emblem.addView(iv, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        row.addView(emblem, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = dp(13);
        mlp.rightMargin = dp(8);

        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextColor(theme.textPrimary);
        tTv.setTextSize(15f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tTv.setMaxLines(2);

        TextView dTv = new TextView(this);
        dTv.setText(subtitle);
        dTv.setTextColor(theme.textSecondary);
        dTv.setTextSize(12.2f);
        dTv.setMaxLines(2);
        dTv.setEllipsize(TextUtils.TruncateAt.END);
        dTv.setPadding(0, dp(2), 0, 0);

        mid.addView(tTv);
        mid.addView(dTv);
        row.addView(mid, mlp);

        ImageView chev = new ImageView(this);
        chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHEVRON, theme.textSecondary));
        row.addView(chev, new LinearLayout.LayoutParams(dp(16), dp(16)));

        HerMotion.touch(row);
        row.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            if (click != null) click.onClick(v);
        });
        parent.addView(row);
    }

    private LinearLayout makeHubGroupContainer() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(4), dp(6), dp(4), dp(6));
        box.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, cardStroke(), dp(22)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        box.setLayoutParams(lp);
        return box;
    }

    private void addSectionHeaderLabel(String title) {
        TextView lbl = new TextView(this);
        lbl.setText(title.toUpperCase(Locale.ROOT));
        lbl.setTextColor(theme.textSecondary);
        lbl.setTextSize(10.5f);
        lbl.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        lbl.setLetterSpacing(0.08f);
        lbl.setPadding(dp(6), dp(4), dp(8), dp(7));
        stageHost.addView(lbl);
    }

    private void addGroupDivider(LinearLayout box) {
        View line = new View(this);
        line.setBackgroundColor(theme.dividerColor);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.75f)));
        lp.leftMargin = dp(69);
        lp.rightMargin = dp(14);
        box.addView(line, lp);
    }

    private void addHubRow(LinearLayout parent, int catIndex, String secId, int iconType, String title, String subtitle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(12), dp(12), dp(12));
        row.setBackground(HerMaxShapes.rippleSquircle(Color.TRANSPARENT, theme.primaryContainer, 0, dp(18)));

        FrameLayout emblem = new FrameLayout(this);
        emblem.setBackground(new HerMaxShapes.SoftEmblemDrawable(theme.catBg(catIndex), theme.strokeSubtle, false));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, theme.catFg(catIndex)));
        emblem.addView(iv, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        row.addView(emblem, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = dp(13);
        mlp.rightMargin = dp(8);

        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextColor(theme.textPrimary);
        tTv.setTextSize(15f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tTv.setMaxLines(2);

        TextView dTv = new TextView(this);
        dTv.setText(subtitle);
        dTv.setTextColor(theme.textSecondary);
        dTv.setTextSize(12.2f);
        dTv.setMaxLines(2);
        dTv.setEllipsize(TextUtils.TruncateAt.END);
        dTv.setPadding(0, dp(2), 0, 0);

        mid.addView(tTv);
        mid.addView(dTv);
        row.addView(mid, mlp);

        ImageView chev = new ImageView(this);
        chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHEVRON, theme.textSecondary));
        row.addView(chev, new LinearLayout.LayoutParams(dp(16), dp(16)));

        HerMotion.touch(row);
        row.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            navigateToSection(secId);
        });
        parent.addView(row);
    }

    // ---- HerStore Studio Hero Card (.detail-hero-card style) ----

    private LinearLayout buildHeroCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(16));
        card.setBackground(HerMaxShapes.herStoreHeroDrawable(
                this, theme.heroBg, theme.primaryAccent, theme.secondarySoft, theme.strokeSubtle, dp(24)));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(14);
        card.setLayoutParams(clp);

        // Top eyebrow row (matches HerStore detail-hero-card badge strip)
        LinearLayout eyebrowRow = new LinearLayout(this);
        eyebrowRow.setOrientation(LinearLayout.HORIZONTAL);
        eyebrowRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ewlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ewlp.bottomMargin = dp(12);

        TextView verPill = makeHeroMetaChip("HERTOK STUDIO · V" + HerTokUpdater.CURRENT_VERSION, true);
        eyebrowRow.addView(verPill);
        View spacer = new View(this);
        eyebrowRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView regPill = makeHeroMetaChip(
                theme.name.toUpperCase(Locale.ROOT) + " · " + HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT),
                false);
        eyebrowRow.addView(regPill);
        card.addView(eyebrowRow, ewlp);

        HerTokBadges.AccountSnapshot me = HerTokBadges.resolveCurrentAccount();
        String uid = me != null && !me.uid.isEmpty() ? me.uid : HerTokConfig.getCurUid();
        String handle = me != null && !me.handle.isEmpty() ? me.handle : HerTokConfig.getCurHandle();
        String rawNick = me != null && !me.nickname.isEmpty() ? me.nickname : HerTokConfig.getCurNick();
        String nick = cleanDisplayText(rawNick);
        if (nick.isEmpty()) nick = handle.isEmpty() ? "Профиль HerTok" : "@" + handle;
        String handleLabel = handle.isEmpty()
                ? (uid.isEmpty() ? "Открой профиль TikTok" : "ID " + uid)
                : ("@" + handle);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout avWrap = new FrameLayout(this);
        int avSize = dp(56);
        FrameLayout avInner = new FrameLayout(this);
        avInner.setBackground(new HerMaxShapes.SoftEmblemDrawable(theme.heroButtonBg, theme.strokeSubtle, false));

        TextView avLetter = new TextView(this);
        String firstChar = nick.isEmpty() ? "H" : nick.substring(0, 1).toUpperCase(Locale.ROOT);
        avLetter.setText(firstChar);
        avLetter.setTextSize(21f);
        avLetter.setTextColor(theme.heroButtonText);
        avLetter.setGravity(Gravity.CENTER);
        avLetter.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        avInner.addView(avLetter, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int pad = dp(4);
        avWrap.addView(avInner, new FrameLayout.LayoutParams(avSize - pad * 2, avSize - pad * 2, Gravity.CENTER));
        Drawable frameDr = HerProfileDecor.buildAvatarFrameDrawable(
                this, HerTokConfig.getProfFrame(), HerTokConfig.getProfFrameColor());
        if (frameDr != null && !"none".equals(HerTokConfig.getProfFrame())) {
            View frameOverlay = new View(this);
            frameOverlay.setBackground(frameDr);
            avWrap.addView(frameOverlay, new FrameLayout.LayoutParams(avSize, avSize));
        }
        topRow.addView(avWrap, new LinearLayout.LayoutParams(avSize, avSize));

        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.leftMargin = dp(13);

        TextView nameTv = new TextView(this);
        nameTv.setText(nick);
        nameTv.setTextSize(18f);
        nameTv.setLetterSpacing(-0.01f);
        applyFontPreview(nameTv, HerTokConfig.getProfNickFont());
        nameTv.setTextColor(theme.heroTextPrimary);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        infoCol.addView(nameTv);

        TextView subTv = new TextView(this);
        String vibe = cleanDisplayText(HerTokConfig.getProfVibe());
        subTv.setText(vibe.isEmpty() ? handleLabel : (handleLabel + " · " + vibe));
        subTv.setTextColor(theme.heroTextSecondary);
        subTv.setTextSize(12.5f);
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        infoCol.addView(subTv);

        List<HerTokBadges.BadgeItem> owned = HerTokBadges.getBadgeItemsForTarget(uid.isEmpty() ? handle : uid);
        if ((owned == null || owned.isEmpty()) && !handle.isEmpty()) {
            owned = HerTokBadges.getBadgeItemsForTarget(handle);
        }
        if (owned != null && !owned.isEmpty()) {
            LinearLayout badgesStrip = new LinearLayout(this);
            badgesStrip.setOrientation(LinearLayout.HORIZONTAL);
            badgesStrip.setGravity(Gravity.CENTER_VERTICAL);
            badgesStrip.setPadding(0, dp(6), 0, 0);
            int max = Math.min(owned.size(), 8);
            final String fUid = uid.isEmpty() ? handle : uid;
            final String fNick = nick;
            for (int i = 0; i < max; i++) {
                HerTokBadges.BadgeItem b = owned.get(i);
                ImageView iv = new ImageView(this);
                int bSz = dp(20);
                iv.setImageDrawable(HerTokBadges.createPreviewDrawable(b.index, b.colorHex, bSz));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(bSz, bSz);
                blp.rightMargin = dp(5);
                iv.setOnClickListener(v -> {
                    HerMotion.touch(v);
                    HerTokBadges.showHolderDialog(this, fUid, fNick, b.index);
                });
                badgesStrip.addView(iv, blp);
            }
            infoCol.addView(badgesStrip);
        }
        topRow.addView(infoCol, ilp);
        card.addView(topRow);

        // HerStore 4-column Detail Stats Strip (.detail-stats)
        LinearLayout statsBar = new LinearLayout(this);
        statsBar.setOrientation(LinearLayout.HORIZONTAL);
        statsBar.setGravity(Gravity.CENTER_VERTICAL);
        statsBar.setPadding(dp(6), dp(9), dp(6), dp(9));
        statsBar.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.strokeSubtle, dp(16)));
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sblp.topMargin = dp(12);

        int bCnt = owned != null ? owned.size() : 0;
        addHeroStatCell(statsBar, "ЗНАЧКИ", String.valueOf(bCnt));
        addHeroStatDivider(statsBar);
        addHeroStatCell(statsBar, "СКРЫТО", String.valueOf(parseHiddenRules().size()));
        addHeroStatDivider(statsBar);
        addHeroStatCell(statsBar, "ФИЛЬТРЫ", String.valueOf(countActiveFeedFilters()));
        addHeroStatDivider(statsBar);
        addHeroStatCell(statsBar, "РЕГИОН", HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT));
        card.addView(statsBar, sblp);

        // HerStore Action Row (Primary + Outlined + Icon Tile)
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(0, dp(12), 0, 0);

        TextView pubBtn = makeHeroPill("Сохранить стиль", true, v -> publishStyle());
        LinearLayout.LayoutParams alp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        alp1.rightMargin = dp(8);
        actions.addView(pubBtn, alp1);

        TextView editBtn = makeHeroPill("Редактор UI", false, v -> HerFeedGestures.requestEditModeFromStudio(this));
        LinearLayout.LayoutParams alp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp2.rightMargin = dp(8);
        actions.addView(editBtn, alp2);

        FrameLayout syncBtn = new FrameLayout(this);
        int sSz = dp(40);
        syncBtn.setBackground(HerMaxShapes.rippleSquircle(
                theme.surfaceCard, theme.primaryContainer, theme.strokeSubtle, dp(14)));
        ImageView syncIco = new ImageView(this);
        syncIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_REFRESH, theme.textPrimary));
        syncBtn.addView(syncIco, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        HerMotion.touch(syncBtn);
        syncBtn.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            Toast.makeText(this, "Синхронизация профиля...", Toast.LENGTH_SHORT).show();
            HerTokBadges.syncFromCloudAsync(true, (ok, msg, list) -> {
                renderStageImmediate(false);
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            });
        });
        actions.addView(syncBtn, new LinearLayout.LayoutParams(sSz, sSz));

        card.addView(actions);
        return card;
    }

    private TextView makeHeroMetaChip(String label, boolean accent) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(10f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setLetterSpacing(0.05f);
        tv.setTextColor(accent ? theme.primaryAccent : theme.textSecondary);
        tv.setPadding(dp(8), dp(4), dp(8), dp(4));
        tv.setBackground(HerMaxShapes.squircleCard(
                accent ? theme.primaryContainer : theme.surfaceCard,
                theme.strokeSubtle,
                dp(8)));
        return tv;
    }

    private void addHeroStatCell(LinearLayout row, String label, String value) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView lTv = new TextView(this);
        lTv.setText(label);
        lTv.setTextSize(9.5f);
        lTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        lTv.setLetterSpacing(0.06f);
        lTv.setTextColor(theme.textSecondary);
        TextView vTv = new TextView(this);
        vTv.setText(value);
        vTv.setTextSize(14f);
        vTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        vTv.setTextColor(theme.textPrimary);
        vTv.setPadding(0, dp(2), 0, 0);
        cell.addView(lTv);
        cell.addView(vTv);
        row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void addHeroStatDivider(LinearLayout row) {
        View div = new View(this);
        div.setBackgroundColor(theme.dividerColor);
        row.addView(div, new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(24)));
    }

    private TextView makeHeroPill(String label, boolean filled, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(13f);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        if (filled) {
            tv.setTextColor(theme.heroButtonText);
            tv.setBackground(HerMaxShapes.rippleSquircle(theme.heroButtonBg, theme.primaryContainer, 0, dp(14)));
        } else {
            tv.setTextColor(theme.textPrimary);
            tv.setBackground(HerMaxShapes.rippleSquircle(
                    theme.surfaceCard, theme.primaryContainer, theme.strokeSubtle, dp(14)));
        }
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        HerMotion.touch(tv);
        tv.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            click.onClick(v);
        });
        return tv;
    }

    // ---- Level 2: Section Detail Renderer ----

    private void renderSectionDetail(String sec) {
        if (SEC_PROFILE.equals(sec)) {
            stageHost.addView(buildHeroCard());
            renderSubCards(buildProfileGroups(null));
        } else if (SEC_THEME.equals(sec)) {
            stageHost.addView(buildThemeSwatchPreviewCard());
            renderSubCards(buildThemeGroups(null));
        } else if (SEC_DOCK.equals(sec)) {
            renderSubCards(buildDockGroups(null));
        } else if (SEC_FEED.equals(sec)) {
            renderSubCards(buildFeedGroups(null));
        } else if (SEC_PLAYER.equals(sec)) {
            renderSubCards(buildPlayerGroups(null));
        } else if (SEC_STREAKS.equals(sec)) {
            renderSubCards(buildStreaksGroups(null));
        } else if (SEC_SYSTEM.equals(sec)) {
            renderSubCards(buildSystemGroups(null));
        }
    }

    /** Expressive Wallpaper & Style swatch selector with System You + live mini preview. */
    private LinearLayout buildThemeSwatchPreviewCard() {
        LinearLayout card = makeGroupCard("Быстрый выбор палитры", "HerStore Сайт · System You берёт цвет обоев Android 12+");

        int sysColor = HerTokTheme.getSystemAccentPreview(this);
        String[] keys = {"herstore", "system", "pixel", "blossom", "ocean", "emerald", "lavender", "violet", "amber", "mono"};
        String[] labels = {"HerStore", "System", "Lime", "Blossom", "Ocean", "Sage", "Lavender", "Violet", "Gold", "Mono"};
        int[] swatches = {theme.isDark ? 0xFFF3B1CE : 0xFF955476, sysColor, 0xFFC8E86B, 0xFFF2B8B5, 0xFF8CC4FF, 0xFF80DFBA, 0xFFD0BCFF, 0xFFB89DF8, 0xFFF4C56A, 0xFFE3E5EA};
        String cur = HerTokConfig.getThemePreset();

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(2), dp(6), dp(2), dp(4));

        for (int i = 0; i < keys.length; i++) {
            final String k = keys[i];
            boolean sel = k.equals(cur);

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(dp(8), dp(8), dp(8), dp(8));
            item.setBackground(HerMaxShapes.rippleSquircle(
                    sel ? theme.primaryContainer : theme.surfaceElevated,
                    theme.primaryContainer,
                    sel ? theme.primaryAccent : theme.strokeSubtle,
                    dp(16)));

            View circle = new View(this);
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.RECTANGLE);
            gd.setCornerRadius(dp(11));
            gd.setColor(swatches[i]);
            gd.setStroke(dp(1.5f), sel ? theme.textPrimary : theme.strokeSubtle);
            circle.setBackground(gd);
            item.addView(circle, new LinearLayout.LayoutParams(dp(34), dp(34)));

            TextView lbl = new TextView(this);
            lbl.setText(labels[i]);
            lbl.setTextSize(11.5f);
            lbl.setTextColor(sel ? theme.primaryAccent : theme.textSecondary);
            lbl.setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
            lbl.setPadding(0, dp(5), 0, 0);
            item.addView(lbl);

            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(74), ViewGroup.LayoutParams.WRAP_CONTENT);
            ilp.rightMargin = dp(8);
            HerMotion.touch(item);
            item.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerTokConfig.setString(HerTokConfig.KEY_THEME_PRESET, k);
                HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_ACCENT_RGB, 0);
                refreshRestartBar();
                restyleKeepingScroll();
            });
            row.addView(item, ilp);
        }
        hsv.addView(row);
        card.addView(hsv);

        // Live HerStore Mini Preview strip inside Theme card
        LinearLayout previewBox = new LinearLayout(this);
        previewBox.setOrientation(LinearLayout.HORIZONTAL);
        previewBox.setGravity(Gravity.CENTER_VERTICAL);
        previewBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        previewBox.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, dp(16)));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(10);

        TextView pBadge = new TextView(this);
        pBadge.setText(theme.name);
        pBadge.setTextSize(11.5f);
        pBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pBadge.setTextColor(theme.heroTextPrimary);
        pBadge.setBackground(HerMaxShapes.squircleCard(theme.heroBg, theme.strokeSubtle, dp(10)));
        pBadge.setPadding(dp(10), dp(5), dp(10), dp(5));
        previewBox.addView(pBadge);

        TextView pMid = new TextView(this);
        pMid.setText("Контраст · " + HerTokConfig.getTonalContrast().toUpperCase(Locale.ROOT));
        pMid.setTextSize(11.5f);
        pMid.setTextColor(theme.textSecondary);
        pMid.setPadding(dp(10), 0, dp(10), 0);
        previewBox.addView(pMid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        HerMaxSwitch demoSw = new HerMaxSwitch(this, theme, true);
        demoSw.setClickable(false);
        previewBox.addView(demoSw);
        card.addView(previewBox, plp);
        return card;
    }

    private void renderSubCards(List<LinearLayout> cards) {
        for (LinearLayout card : cards) {
            if (card != null) stageHost.addView(card);
        }
    }

    // ---- Search Results Across All Sections ----

    private void renderSearchResults(String query) {
        String q = query.toLowerCase(Locale.ROOT);
        List<SearchEntry> matches = new ArrayList<>();
        buildProfileGroups(matches);
        buildThemeGroups(matches);
        buildDockGroups(matches);
        buildFeedGroups(matches);
        buildPlayerGroups(matches);
        buildStreaksGroups(matches);
        buildSystemGroups(matches);

        int shown = 0;
        LinearLayout card = makeGroupCard("Результаты поиска", "Запрос «" + query + "»");
        for (SearchEntry e : matches) {
            if (e.keywords.contains(q)) {
                if (shown > 0) addDivider(card);
                TextView tag = new TextView(this);
                tag.setText(e.sectionTitle);
                tag.setTextColor(theme.primaryAccent);
                tag.setTextSize(11f);
                tag.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                tag.setPadding(dp(2), dp(6), 0, 0);
                card.addView(tag);

                if (e.view.getParent() instanceof ViewGroup) {
                    ((ViewGroup) e.view.getParent()).removeView(e.view);
                }
                card.addView(e.view);
                shown++;
            }
        }

        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText("Ничего не нашлось по запросу «" + query + "».\nПопробуй: тема, стекло, значки, свайпы, 120 Гц, регион.");
            empty.setTextColor(theme.textSecondary);
            empty.setTextSize(14f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(28), dp(16), dp(28));
            stageHost.addView(empty);
        } else {
            stageHost.addView(card);
        }
    }

    // ---- Grouped Builders ----

    private List<LinearLayout> buildProfileGroups(List<SearchEntry> collector) {
        List<LinearLayout> cards = new ArrayList<>();

        LinearLayout styleCard = makeGroupCard("Внешний вид в HerTok", "Стиль ника, рамка аватара и подпись");
        addSwitch(styleCard, collector, "Профиль", "Показывать значки и стили",
                "Отображать значки, рамки и цвета ников пользователей в ленте и комментариях",
                HerTokConfig.KEY_BADGES_ENABLED, HerTokConfig.isBadgesEnabled(), "значки профиль рамка", null);
        addDivider(styleCard);
        addCustom(styleCard, collector, "Профиль", "Шрифт ника", "шрифт ника фонт normal bold serif mono",
                makeChoiceRow("Шрифт отображения ника",
                        new String[]{"Обычный", "Жирный", "Serif", "Mono", "Мягкий"},
                        new String[]{"normal", "bold", "serif", "mono", "soft"},
                        HerTokConfig.getProfNickFont(),
                        val -> {
                            HerTokConfig.setString(HerTokConfig.KEY_PROF_NICK_FONT, val);
                            restyleKeepingScroll();
                        }));
        addDivider(styleCard);
        addAction(styleCard, collector, "Профиль", "Цвет ника",
                HerTokConfig.getProfNickColor().isEmpty() ? "Стандартный" : HerTokConfig.getProfNickColor(),
                "цвет ника текст", v -> showColorPickerDialog("Цвет ника (виден всем)",
                        parseHexSafe(HerTokConfig.getProfNickColor(), theme.primaryAccent), true, c -> {
                            HerTokConfig.setString(HerTokConfig.KEY_PROF_NICK_COLOR,
                                    c == 0 ? "" : String.format(Locale.US, "#%06X", c & 0xFFFFFF));
                            restyleKeepingScroll();
                        }));
        addDivider(styleCard);
        addCustom(styleCard, collector, "Профиль", "Рамка вокруг аватара", "рамка аватара кольцо волна сквиркл гекс",
                makeChoiceRow("Форма рамки вокруг аватара",
                        new String[]{"Нет", "Кольцо", "Волна", "Сквиркл", "Гекс"},
                        new String[]{"none", "ring", "wave", "squircle", "hex"},
                        HerTokConfig.getProfFrame(),
                        val -> {
                            HerTokConfig.setString(HerTokConfig.KEY_PROF_FRAME, val);
                            restyleKeepingScroll();
                        }));
        addDivider(styleCard);
        addCustom(styleCard, collector, "Профиль", "Цвет рамки аватара", "цвет рамки mint gold coral cyan",
                makeChoiceRow("Цвет рамки аватара",
                        new String[]{"По теме", "Mint", "Gold", "Coral", "Cyan", "Свой"},
                        new String[]{"theme", "mint", "gold", "coral", "cyan", "violet"},
                        HerTokConfig.getProfFrameColor().startsWith("#") ? "violet" : HerTokConfig.getProfFrameColor(),
                        val -> {
                            if ("violet".equals(val)) {
                                int init = HerProfileDecor.resolveFrameColor(HerTokConfig.getProfFrameColor(), theme);
                                showColorPickerDialog("Цвет рамки аватара", init, false, c -> {
                                    HerTokConfig.setString(HerTokConfig.KEY_PROF_FRAME_COLOR,
                                            String.format(Locale.US, "#%06X", c & 0xFFFFFF));
                                    restyleKeepingScroll();
                                });
                            } else {
                                HerTokConfig.setString(HerTokConfig.KEY_PROF_FRAME_COLOR, val);
                                restyleKeepingScroll();
                            }
                        }));
        addDivider(styleCard);
        addAction(styleCard, collector, "Профиль", "Статус-вайб под ником",
                HerTokConfig.getProfVibe().isEmpty() ? "Не задан (нажми чтобы написать)" : HerTokConfig.getProfVibe(),
                "вайб статус подпись", v -> showTextPrompt("Статус-вайб", "Например: listening to music",
                        HerTokConfig.getProfVibe(), val -> {
                            HerTokConfig.setString(HerTokConfig.KEY_PROF_VIBE, val);
                            restyleKeepingScroll();
                        }));
        cards.add(styleCard);

        LinearLayout badgesCard = makeGroupCard("Значки и активация", "Промокоды, ссылки и каталог 24 значков");
        addAction(badgesCard, collector, "Профиль", "Активировать промокод или ссылку",
                "Введи код вида ABCD_123FHG456 или ссылку от @HerDlz",
                "промокод ссылка значок саппортер", v ->
                        HerTokBadges.showRedeemCodeDialogPrefilled(this, "", this::restyleKeepingScroll));
        addDivider(badgesCard);

        LinearLayout catalogBox = new LinearLayout(this);
        catalogBox.setOrientation(LinearLayout.VERTICAL);
        catalogBox.setPadding(0, dp(8), 0, dp(2));
        TextView toggleCatalog = makeActionChip(
                (badgeCatalogExpanded ? "Свернуть каталог значков" : "Открыть каталог всех 24 значков"),
                false, v -> {
                    badgeCatalogExpanded = !badgeCatalogExpanded;
                    restyleKeepingScroll();
                });
        catalogBox.addView(toggleCatalog);

        if (badgeCatalogExpanded || collector != null) {
            List<HerTokBadges.BadgeItem> all = HerTokBadges.getAllCatalogBadges();
            HerTokBadges.AccountSnapshot me = HerTokBadges.resolveCurrentAccount();
            HerTokBadges.GrantRecord myGrant = HerTokBadges.getValidGrant(
                    me != null && !me.uid.isEmpty() ? me.uid : HerTokConfig.getCurUid());
            long myMask = myGrant != null ? myGrant.mask : 0L;

            for (HerTokBadges.BadgeItem item : all) {
                LinearLayout bRow = new LinearLayout(this);
                bRow.setOrientation(LinearLayout.HORIZONTAL);
                bRow.setGravity(Gravity.CENTER_VERTICAL);
                bRow.setPadding(dp(12), dp(9), dp(12), dp(9));
                boolean owned = (myMask & item.bit) != 0L;
                bRow.setBackground(HerMaxShapes.rippleSquircle(
                        owned ? theme.primaryContainer : theme.surfaceElevated,
                        theme.secondarySoft,
                        0, dp(16)));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.topMargin = dp(6);

                ImageView icon = new ImageView(this);
                int iconSz = dp(28);
                icon.setImageDrawable(HerTokBadges.createPreviewDrawable(item.index, item.colorHex, iconSz));
                bRow.addView(icon, new LinearLayout.LayoutParams(iconSz, iconSz));

                LinearLayout bText = new LinearLayout(this);
                bText.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams btlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                btlp.leftMargin = dp(10);

                TextView bt = new TextView(this);
                bt.setText(item.title + (owned ? " · Активен" : ""));
                bt.setTextColor(owned ? theme.primaryAccent : theme.textPrimary);
                bt.setTextSize(13.5f);
                bt.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

                TextView bd = new TextView(this);
                bd.setText(item.description);
                bd.setTextColor(theme.textSecondary);
                bd.setTextSize(12f);

                bText.addView(bt);
                bText.addView(bd);
                bRow.addView(bText, btlp);
                bRow.setOnClickListener(v -> showSingleBadgeInfoDialog(item, owned));

                if (collector != null) {
                    collector.add(new SearchEntry("Значки", item.title, item.id + " " + item.description + " значок", bRow));
                } else {
                    catalogBox.addView(bRow, blp);
                }
            }
        }
        badgesCard.addView(catalogBox);
        cards.add(badgesCard);
        return cards;
    }

    private List<LinearLayout> buildThemeGroups(List<SearchEntry> collector) {
        List<LinearLayout> cards = new ArrayList<>();

        LinearLayout paletteCard = makeGroupCard("Режим фона и свои RGB-цвета", "Тёмная, светлая, AMOLED и точечная перекраска");
        addCustom(paletteCard, collector, "Темы", "Режим темы", "режим авто темная amoled светлая",
                makeChoiceRow("Режим фона",
                        new String[]{"Авто", "Тёмная", "AMOLED", "Светлая"},
                        new String[]{"auto", "dark", "amoled", "light"},
                        HerTokConfig.getThemeMode(),
                        val -> {
                            HerTokConfig.setString(HerTokConfig.KEY_THEME_MODE, val);
                            restyleKeepingScroll();
                        }));
        addDivider(paletteCard);
        addCustom(paletteCard, collector, "Темы", "Контрастность карточек", "контраст мягкий стандарт контрастный tonal",
                makeChoiceRow("Тональный контраст",
                        new String[]{"Мягкий", "Стандарт", "Контраст"},
                        new String[]{"soft", "standard", "high"},
                        HerTokConfig.getTonalContrast(),
                        val -> {
                            HerTokConfig.setString(HerTokConfig.KEY_TONAL_CONTRAST, val);
                            restyleKeepingScroll();
                        }));
        addDivider(paletteCard);
        addAction(paletteCard, collector, "Темы", "Свой цвет акцента (кнопки и иконки)",
                formatCustomColor(HerTokConfig.getCustomAccentRgb(), "Из палитры"),
                "цвет акцент rgb hex", v -> showColorPickerDialog(
                        "Цвет акцента",
                        HerTokConfig.getCustomAccentRgb() != 0 ? HerTokConfig.getCustomAccentRgb() : theme.primaryAccent,
                        true, c -> {
                            HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_ACCENT_RGB, c);
                            if (c != 0) HerTokConfig.setString(HerTokConfig.KEY_THEME_PRESET, "custom");
                            restyleKeepingScroll();
                        }));
        addDivider(paletteCard);
        addAction(paletteCard, collector, "Темы", "Свой цвет фона и карточек",
                formatCustomColor(HerTokConfig.getCustomSurfaceRgb(), "Авто по теме"),
                "цвет фон карточки rgb", v -> showColorPickerDialog(
                        "Цвет фона и карточек",
                        HerTokConfig.getCustomSurfaceRgb() != 0 ? HerTokConfig.getCustomSurfaceRgb() : theme.surfaceCard,
                        true, c -> {
                            HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_SURFACE_RGB, c);
                            restyleKeepingScroll();
                        }));
        addDivider(paletteCard);
        addAction(paletteCard, collector, "Темы", "Свой цвет полосы прогресса плеера",
                formatCustomColor(HerTokConfig.getCustomSeekRgb(), "Как акцент"),
                "цвет полоса прогресса сикбар", v -> showColorPickerDialog(
                        "Цвет полосы видео",
                        HerTokConfig.getCustomSeekRgb() != 0 ? HerTokConfig.getCustomSeekRgb() : theme.seekAccent,
                        true, c -> {
                            HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_SEEK_RGB, c);
                            HerSeekBar.invalidateThemeCache();
                            restyleKeepingScroll();
                        }));
        addDivider(paletteCard);
        addAction(paletteCard, collector, "Темы", "Свой цвет текста",
                formatCustomColor(HerTokConfig.getCustomTextAccentRgb(), "Авто по теме"),
                "цвет текст шрифт rgb", v -> showColorPickerDialog(
                        "Цвет основного текста",
                        HerTokConfig.getCustomTextAccentRgb() != 0 ? HerTokConfig.getCustomTextAccentRgb() : theme.textPrimary,
                        true, c -> {
                            HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_TEXT_ACCENT_RGB, c);
                            restyleKeepingScroll();
                        }));
        cards.add(paletteCard);

        LinearLayout glassCard = makeGroupCard("Стеклянный режим и эффекты", "Опциональная полупрозрачность и радиусы");
        addSwitch(glassCard, collector, "Темы", "Тотальное стекло (Total Glass)",
                "Полупрозрачные карточки и окна поверх контента (выкл по умолчанию ради чёткости)",
                HerTokConfig.KEY_TOTAL_GLASS, HerTokConfig.isTotalGlass(),
                "стекло total glass прозрачность", this::restyleKeepingScroll);
        addDivider(glassCard);
        addSwitch(glassCard, collector, "Темы", "Живое размытие панели (LiveGlass)",
                "Размывает видео позади нижней панели на Android 12+",
                HerTokConfig.KEY_LIVE_GLASS, HerTokConfig.getBoolean(HerTokConfig.KEY_LIVE_GLASS, true),
                "размытие live glass blur", null);
        addDivider(glassCard);
        addSlider(glassCard, collector, "Темы", "Прозрачность стекла", 15, 92,
                HerTokConfig.getGlassAlpha(), "%", "прозрачность стекло alpha",
                val -> {
                    HerTokConfig.setInt(HerTokConfig.KEY_GLASS_ALPHA, val);
                    if (HerTokConfig.isTotalGlass()) restyleKeepingScroll();
                });
        addDivider(glassCard);
        addSlider(glassCard, collector, "Темы", "Скругление капсул и окон", 8, 36,
                HerTokConfig.getGlassRadiusDp(), " dp", "радиус скругление углы",
                val -> HerTokConfig.setInt(HerTokConfig.KEY_GLASS_RADIUS, val));
        cards.add(glassCard);

        LinearLayout comfortCard = makeGroupCard("Масштаб, комфорт и тактильность", "Защита глаз и размер интерфейса");
        addSlider(comfortCard, collector, "Темы", "Масштаб интерфейса (UI Zoom)", 75, 130,
                HerTokConfig.getUiZoomPct(), "%", "масштаб zoom размер",
                val -> {
                    HerTokConfig.setInt(HerTokConfig.KEY_UI_ZOOM, val);
                    restyleKeepingScroll();
                });
        addDivider(comfortCard);
        addSwitch(comfortCard, collector, "Темы", "Тактильный отклик (Haptics)",
                "Лёгкая вибрация при переключениях",
                HerTokConfig.KEY_HAPTIC_ENGINE, HerTokConfig.getBoolean(HerTokConfig.KEY_HAPTIC_ENGINE, true),
                "вибрация тактильный haptics", null);
        addDivider(comfortCard);
        addSwitch(comfortCard, collector, "Темы", "Отключить слепящий HDR в видео",
                "Не даёт видео выкручивать яркость экрана на максимум ночью",
                HerTokConfig.KEY_DISABLE_HDR, HerTokConfig.isDisableHdr(), "hdr яркость ночь", null);
        addDivider(comfortCard);
        addSwitch(comfortCard, collector, "Темы", "Тёплый ночной фильтр экрана",
                "Мягкое затемнение с защитой глаз от синего света",
                HerTokConfig.KEY_BURN_EYE, HerTokConfig.isBurnEye(), "ночной фильтр защита глаз", null);
        addDivider(comfortCard);
        addSlider(comfortCard, collector, "Темы", "Сила ночного фильтра", 5, 85,
                HerTokConfig.getBurnEyeLevel(), "%", "сила ночной фильтр затемнение",
                val -> HerTokConfig.setInt(HerTokConfig.KEY_BURN_EYE_LEVEL, val));
        cards.add(comfortCard);
        return cards;
    }

    private List<LinearLayout> buildDockGroups(List<SearchEntry> collector) {
        List<LinearLayout> cards = new ArrayList<>();

        LinearLayout editorCard = makeGroupCard("Визуальный редактор экрана v2", "Хлебные крошки иерархии, подсветка скрытых и 1-тап пресеты");
        LinearLayout edBtnRow = new LinearLayout(this);
        edBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView enterEdit = makeActionChip("Запустить редактор", true, v ->
                HerFeedGestures.requestEditModeFromStudio(this));
        LinearLayout.LayoutParams e1lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        e1lp.rightMargin = dp(8);
        edBtnRow.addView(enterEdit, e1lp);
        TextView presetChip = makeActionChip("Пресеты чистоты", false, v ->
                HerFeedGestures.showCleanlinessPresetsSheet(this, theme, this::restyleKeepingScroll));
        edBtnRow.addView(presetChip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addCustom(editorCard, collector, "Редактор", "Редактор UI v2 и пресеты чистоты", "режим правки удалить скрыть элемент пресеты чистоты", edBtnRow);

        List<String[]> hiddenRules = parseHiddenRules();
        if (!hiddenRules.isEmpty()) {
            addDivider(editorCard);
            LinearLayout hrWrap = new LinearLayout(this);
            hrWrap.setOrientation(LinearLayout.VERTICAL);
            hrWrap.setPadding(0, dp(6), 0, 0);
            for (String[] r : hiddenRules) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(8), dp(10), dp(8));
                row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, 0, dp(14)));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(6);

                TextView lbl = new TextView(this);
                lbl.setText(r[1]);
                lbl.setTextColor(theme.textPrimary);
                lbl.setTextSize(13f);
                row.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView restore = makeMiniBtn("Вернуть", true, v -> {
                    HerTokConfig.removeHiddenViewRule(r[0]);
                    Toast.makeText(this, "Элемент восстановлен", Toast.LENGTH_SHORT).show();
                    restyleKeepingScroll();
                });
                row.addView(restore);
                hrWrap.addView(row, rlp);
            }
            addCustom(editorCard, collector, "Редактор", "Скрытые элементы", "скрытые элементы вернуть показать", hrWrap);
        }
        cards.add(editorCard);

        LinearLayout dockCard = makeGroupCard("Дизайн нижней панели", "Форма, размер и системные цвета");
        addCustom(dockCard, collector, "Панель", "Стиль панели", "дизайн панель glass fluent md3",
                makeChoiceRow("Внешний вид нижней панели",
                        new String[]{"Liquid Glass", "Fluent", "MD3 Капсула"},
                        new String[]{"glass", "fluent", "md3"},
                        HerTokConfig.getDesignMode(),
                        val -> HerTokConfig.setString(HerTokConfig.KEY_DESIGN_MODE, val)));
        addDivider(dockCard);
        addSlider(dockCard, collector, "Панель", "Высота панели", 44, 74,
                HerTokConfig.getDockHeightDp(), " dp", "высота нижней панели",
                val -> HerTokConfig.setInt(HerTokConfig.KEY_DOCK_HEIGHT, val));
        addDivider(dockCard);
        addSwitch(dockCard, collector, "Панель", "Показывать подписи под иконками",
                "Выключи для чистого минимализма только из значков",
                HerTokConfig.KEY_DOCK_LABELS, HerTokConfig.isDockLabels(), "подписи вкладки компактно", null);
        addDivider(dockCard);
        addSwitch(dockCard, collector, "Панель", "Не затемнять панель на видео",
                "Сохраняет чёткость иконок при прокрутке ленты",
                HerTokConfig.KEY_NAV_KEEP_DIMMED, HerTokConfig.isNavKeepDimmed(), "затемнение панель", null);
        addDivider(dockCard);
        addSwitch(dockCard, collector, "Панель", "Красить статус-бар и панель жестов",
                "Системные бары в тон темы HerTok",
                HerTokConfig.KEY_SYS_BARS, HerTokConfig.isSysBars(), "системные бары статус", null);
        addDivider(dockCard);
        addSwitch(dockCard, collector, "Панель", "Перекрашивать акценты TikTok",
                "Меняет стандартный красно-розовый цвет TikTok на твой акцент",
                HerTokConfig.KEY_ACCENT_ENABLED, HerTokConfig.isAccentEnabled(), "красить акценты тикток", null);
        addDivider(dockCard);
        addSwitch(dockCard, collector, "Панель", "Карточка HerTok Studio в настройках TikTok",
                "Быстрый вход из стандартных настроек аккаунта",
                HerTokConfig.KEY_STUDIO_ROW, HerTokConfig.isStudioRowEnabled(), "строка вход настройки", null);
        cards.add(dockCard);

        LinearLayout tabsCard = makeGroupCard("Вкладки и их порядок", "Скрытие лишних вкладок и перестановка");
        addSwitch(tabsCard, collector, "Панель", "Скрыть вкладку «Друзья»", "", HerTokConfig.KEY_DOCK_HIDE_FRIENDS, HerTokConfig.getBoolean(HerTokConfig.KEY_DOCK_HIDE_FRIENDS, false), "скрыть друзья", null);
        addDivider(tabsCard);
        addSwitch(tabsCard, collector, "Панель", "Скрыть кнопку «Создать (+)»", "", HerTokConfig.KEY_DOCK_HIDE_CREATE, HerTokConfig.getBoolean(HerTokConfig.KEY_DOCK_HIDE_CREATE, false), "скрыть создать плюс", null);
        addDivider(tabsCard);
        addSwitch(tabsCard, collector, "Панель", "Скрыть вкладку «Входящие»", "", HerTokConfig.KEY_DOCK_HIDE_INBOX, HerTokConfig.getBoolean(HerTokConfig.KEY_DOCK_HIDE_INBOX, false), "скрыть входящие", null);
        addDivider(tabsCard);
        addSwitch(tabsCard, collector, "Панель", "Скрыть лишние вкладки (Магазин / LIVE)", "", HerTokConfig.KEY_DOCK_HIDE_OTHER, HerTokConfig.getBoolean(HerTokConfig.KEY_DOCK_HIDE_OTHER, false), "скрыть магазин прочие", null);
        addDivider(tabsCard);

        LinearLayout orderBox = new LinearLayout(this);
        orderBox.setOrientation(LinearLayout.VERTICAL);
        orderBox.setPadding(0, dp(8), 0, 0);
        List<String> orderList = parseDockOrderList(HerTokConfig.getDockOrder());
        for (int i = 0; i < orderList.size(); i++) {
            final int idx = i;
            String key = orderList.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(8), dp(8), dp(8));
            row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, 0, dp(14)));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);

            TextView name = new TextView(this);
            name.setText((idx + 1) + ". " + dockTabLabel(key));
            name.setTextColor(theme.textPrimary);
            name.setTextSize(13.5f);
            row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(makeMiniIconBtn(HerMaxShapes.GlyphDrawable.ICON_UP, idx > 0, v -> swapOrderAndSave(orderList, idx, idx - 1)));
            row.addView(makeMiniIconBtn(HerMaxShapes.GlyphDrawable.ICON_DOWN, idx < orderList.size() - 1, v -> swapOrderAndSave(orderList, idx, idx + 1)));
            orderBox.addView(row, rlp);
        }
        addCustom(tabsCard, collector, "Панель", "Порядок вкладок", "порядок вкладок переместить вверх вниз", orderBox);
        cards.add(tabsCard);
        return cards;
    }

    private List<LinearLayout> buildFeedGroups(List<SearchEntry> collector) {
        List<LinearLayout> cards = new ArrayList<>();

        LinearLayout blockCard = makeGroupCard("Что убирать из ленты", "Чистые рекомендации без лишнего");
        addSwitch(blockCard, collector, "Лента", "Блокировать рекламу в ленте и поиске",
                "Вырезает рекламные ролики и спонсорские карточки",
                HerTokConfig.KEY_AD_BLOCK, HerTokConfig.isAdBlockEnabled(), "реклама блок adblock", null);
        addDivider(blockCard);
        addSwitch(blockCard, collector, "Лента", "Анти-повтор просмотренных видео",
                "Пропускает видео, которые ты уже смотрел ранее",
                HerTokConfig.KEY_ANTI_REPEAT, HerTokConfig.isAntiRepeat(), "антиповтор дубли история", null);
        addDivider(blockCard);
        addSwitch(blockCard, collector, "Лента", "Скрывать прямые эфиры (LIVE)", "", HerTokConfig.KEY_HIDE_LIVE, HerTokConfig.isHideLive(), "скрыть live эфиры", null);
        addDivider(blockCard);
        addSwitch(blockCard, collector, "Лента", "Скрывать фото-посты (слайдшоу)", "", HerTokConfig.KEY_HIDE_PHOTOS, HerTokConfig.isHidePhotos(), "скрыть фото слайдшоу", null);
        addDivider(blockCard);
        addSwitch(blockCard, collector, "Лента", "Скрывать истории (Stories)", "", HerTokConfig.KEY_HIDE_STORIES, HerTokConfig.isHideStories(), "скрыть истории", null);
        addDivider(blockCard);
        addSwitch(blockCard, collector, "Лента", "Скрывать репосты друзей", "", HerTokConfig.KEY_HIDE_REPOSTS, HerTokConfig.isHideReposts(), "скрыть репосты", null);
        cards.add(blockCard);

        LinearLayout smartCard = makeGroupCard("Умные критерии фильтрации", "Длительность, лайки и чёрный список");
        addSlider(smartCard, collector, "Лента", "Мин. длительность (0 = любая)", 0, 180,
                HerTokConfig.getMinDurationSec(), " сек", "длительность минимум фильтр",
                val -> HerTokConfig.setInt(HerTokConfig.KEY_MIN_DURATION_SEC, val));
        addDivider(smartCard);
        addSlider(smartCard, collector, "Лента", "Макс. длительность (0 = любая)", 0, 600,
                HerTokConfig.getMaxDurationSec(), " сек", "длительность максимум фильтр",
                val -> HerTokConfig.setInt(HerTokConfig.KEY_MAX_DURATION_SEC, val));
        addDivider(smartCard);
        addAction(smartCard, collector, "Лента", "Минимум лайков для показа",
                HerTokConfig.getMinLikes() <= 0 ? "Выкл (показывать все)" : ("От " + HerTokConfig.getMinLikes() + " лайков"),
                "лайки минимум фильтр", v -> showTextPrompt("Минимум лайков", "Например: 1000 (или 0 для отключения)",
                        String.valueOf(HerTokConfig.getMinLikes()), val -> {
                            HerTokConfig.setInt(HerTokConfig.KEY_MIN_LIKES, parseIntSafe(val, 0));
                            restyleKeepingScroll();
                        }));
        addDivider(smartCard);
        addAction(smartCard, collector, "Лента", "Стоп-слова и @авторы (через запятую)",
                HerTokConfig.getBlacklistRaw().isEmpty() ? "Список пуст" : HerTokConfig.getBlacklistRaw(),
                "стоп слова бан фильтр автор", v -> showTextPrompt("Стоп-слова", "Например: казино, спойлер, @user",
                        HerTokConfig.getBlacklistRaw(), val -> {
                            HerTokConfig.setString(HerTokConfig.KEY_BLACKLIST, val);
                            restyleKeepingScroll();
                        }));
        cards.add(smartCard);

        LinearLayout lookCard = makeGroupCard("Оформление ленты", "Даты публикаций, Zen-режим и уведомления");
        addSwitch(lookCard, collector, "Лента", "Показывать дату и код региона на видео",
                "Нажми на дату под роликом, чтобы открыть меню и X-Ray",
                HerTokConfig.KEY_SHOW_DATES, HerTokConfig.isShowDates(), "дата страна код", null);
        addDivider(lookCard);
        addSwitch(lookCard, collector, "Лента", "Zen-лента (скрыть правую панель кнопок)",
                "Убирает лайки/комменты/стрелку с экрана для чистого просмотра",
                HerTokConfig.KEY_ZEN_FEED, HerTokConfig.isZenFeed(), "zen лента скрыть кнопки", null);
        addDivider(lookCard);
        addSwitch(lookCard, collector, "Лента", "Скруглённые карточки в профиле и поиске", "", HerTokConfig.KEY_CARD_CORNERS, HerTokConfig.isCardCorners(), "углы карточки", null);
        addDivider(lookCard);
        addSwitch(lookCard, collector, "Лента", "Блокировать всплывающие окна уведомлений", "", HerTokConfig.KEY_BLOCK_PUSH_NAG, HerTokConfig.isBlockPushNag(), "пуш окна уведомления", null);
        cards.add(lookCard);
        return cards;
    }

    private List<LinearLayout> buildPlayerGroups(List<SearchEntry> collector) {
        List<LinearLayout> cards = new ArrayList<>();

        LinearLayout toolsCard = makeGroupCard("История и быстрая загрузка", "Просмотренные ролики, MP4, MP3 и слайды");
        addAction(toolsCard, collector, "Плеер", "История просмотров (" + HerTokHistory.count() + ")",
                "Найти недавно просмотренное видео и скачать повторно",
                "история просмотров поиск", v -> showWatchHistoryDialog());
        addDivider(toolsCard);
        addAction(toolsCard, collector, "Плеер", "Недавнее медиа и X-Ray (" + HerTokDownloader.getRecentMedia().size() + ")",
                "Скачать MP4 без знака, MP3, слайды или посмотреть статистику",
                "скачать mp4 mp3 фото x-ray", v -> showRecentDownloadsDialog());
        cards.add(toolsCard);

        LinearLayout ctrlCard = makeGroupCard("Управление плеером и жесты", "Узкие свайпы, ползунок, 120 Гц и скорости");
        addSwitch(ctrlCard, collector, "Плеер", "Свайпы яркости / громкости по самым краям",
                "Выкл по умолчанию, чтобы не мешать скроллу. Работает только у тонкой 5% кромки",
                HerTokConfig.KEY_EDGE_SWIPES, HerTokConfig.isEdgeSwipes(), "жесты яркость громкость свайпы", null);
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Защита верхних 18% и нижних 15% экрана",
                "Исключает случайные свайпы яркости и громкости у шапки и панели",
                HerTokConfig.KEY_EDGE_SAFE_ZONE, HerTokConfig.isEdgeSafeZone(), "защита края зона", null);
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Конструктор зон: двойной тап по краям (±сек)",
                "Перемотка назад/вперёд двойным нажатием слева или справа",
                HerTokConfig.KEY_TOUCH_ZONES, HerTokConfig.isTouchZones(), "двойной тап перемотка зоны касания", null);
        addDivider(ctrlCard);
        addCustom(ctrlCard, collector, "Плеер", "Шаг перемотки двойным тапом", "шаг перемотка секунды 5 10 15",
                makeChoiceRow("Сколько секунд перематывать",
                        new String[]{"5 сек", "10 сек", "15 сек"},
                        new String[]{"5", "10", "15"},
                        String.valueOf(HerTokConfig.getDtapSeekSec()),
                        val -> HerTokConfig.setInt(HerTokConfig.KEY_DTAP_SEEK_SEC, parseIntSafe(val, 10))));
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Ночной лимитер громкости (Анти-шок)",
                "Автоматически ограничивает слишком громкую дорожку ролика",
                HerTokConfig.KEY_AUDIO_LIMITER, HerTokConfig.isAudioLimiter(), "лимитер громкость звук ночь", null);
        addDivider(ctrlCard);
        addSlider(ctrlCard, collector, "Плеер", "Потолок громкости ночью", 25, 100,
                HerTokConfig.getAudioLimitPct(), "%", "потолок громкость звук процент",
                val -> HerTokConfig.setInt(HerTokConfig.KEY_AUDIO_LIMIT_PCT, val));
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Плавный старт звука (Fade-in)",
                "Мягко поднимает громкость при перелистывании видео",
                HerTokConfig.KEY_AUDIO_FADE_IN, HerTokConfig.isAudioFadeIn(), "fade in плавный звук старт", null);
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Отдельная кнопка действий на видео",
                "Выкл по умолчанию (меню всегда доступно по нажатию на дату ролика). Только в ленте",
                HerTokConfig.KEY_FLOATING_TOOL, HerTokConfig.isFloatingTool(), "плавающая кнопка меню x-ray", null);
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Всегда показывать ползунок (даже <15 сек)",
                "Удобная перемотка на самых коротких роликах",
                HerTokConfig.KEY_ALWAYS_SEEKBAR, HerTokConfig.isAlwaysSeekbar(), "ползунок короткие перемотка", null);
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Фигурный ползунок в цвете акцента",
                "Рисует плавную волну при перемотке видео",
                HerTokConfig.KEY_WAVY_SEEK, HerTokConfig.getBoolean(HerTokConfig.KEY_WAVY_SEEK, true), "волнистый ползунок", null);
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Ambilight подсветка краёв",
                "Мягкое сияние сверху и снизу под цвет темы",
                HerTokConfig.KEY_AMBIENT_GLOW, HerTokConfig.getBoolean(HerTokConfig.KEY_AMBIENT_GLOW, false), "ambilight подсветка края", null);
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Разблокировать 90 / 120 Гц",
                "Включает максимальную частоту обновления дисплея",
                HerTokConfig.KEY_LOCK_HIGH_HZ, HerTokConfig.isLockHighHz(), "120hz 90hz герц частота", null);
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Авто-листание следующего видео", "", HerTokConfig.KEY_AUTO_SCROLL, HerTokConfig.isAutoScroll(), "автопрокрутка автолистание", null);
        addDivider(ctrlCard);
        addSlider(ctrlCard, collector, "Плеер", "Скорость при удержании края", 15, 40,
                Math.round(HerTokConfig.getHoldSpeed() * 10f), "x0.1", "удержание скорость 2x 3x",
                val -> HerTokConfig.setFloat(HerTokConfig.KEY_HOLD_SPEED, val / 10f));
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Автопропуск вступления / интро", "", HerTokConfig.KEY_SPONSOR_SKIP, HerTokConfig.isSponsorSkip(), "пропуск интро", null);
        addDivider(ctrlCard);
        addSlider(ctrlCard, collector, "Плеер", "Пропускать начало ролика (сек)", 0, 20,
                HerTokConfig.getSkipIntroSec(), " сек", "пропуск начало секунды",
                val -> HerTokConfig.setInt(HerTokConfig.KEY_SKIP_INTRO_SEC, val));
        cards.add(ctrlCard);

        LinearLayout dlCard = makeGroupCard("Загрузки, ссылки и комментарии", "Без водяного знака и трекеров");
        addSwitch(dlCard, collector, "Загрузки", "Выбор качества, MP3 и кадра при скачивании",
                "При нажатии на «Сохранить» показывает выбор разрешения 1080p/720p, звук и слайдшоу",
                HerTokConfig.KEY_DL_CHOOSER, HerTokConfig.isDlChooserEnabled(), "качество выбор звук mp3 окно модалка", null);
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Видео без водяного знака", "", HerTokConfig.KEY_WATERMARK_FREE, HerTokConfig.isWatermarkFree(), "водяной знак видео", null);
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Разблокировать скачивание закрытых видео", "", HerTokConfig.KEY_UNLOCK_DOWNLOADS, HerTokConfig.isUnlockDownloads(), "скачивание запрет", null);
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Фотопосты и коммент-фото без знака", "", HerTokConfig.KEY_REMOVE_PHOTO_WM, HerTokConfig.isRemovePhotoWm(), "фото без знака", null);
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Сортировать в подпапки Video / Audio / Slides",
                "Разделяет видео, MP3-треки и слайдшоу по отдельным папкам",
                HerTokConfig.KEY_DL_SUBFOLDERS, HerTokConfig.isDlSubfolders(), "папки сортировка video audio slides", null);
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Сохранять в Download/HerTok (Android 10+)",
                "Все загрузки попадают в общую папку Загрузки вместо Галереи",
                HerTokConfig.KEY_DL_TO_DOWNLOADS, HerTokConfig.isDlToDownloads(), "папка downloads загрузки", null);
        addDivider(dlCard);
        addCustom(dlCard, collector, "Загрузки", "Шаблон имён файлов", "шаблон имя файла автор id дата",
                makeChoiceRow("Формат имени при скачивании",
                        new String[]{"@автор_ID", "@автор_дата", "Классический"},
                        new String[]{"author_id", "author_date", "classic"},
                        HerTokConfig.getDlNameTemplate(),
                        val -> HerTokConfig.setString(HerTokConfig.KEY_DL_NAME_TEMPLATE, val)));
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Копировать @автора и описание при загрузке",
                "Автоматически кладёт описание и ник автора в буфер обмена",
                HerTokConfig.KEY_DL_COPY_META, HerTokConfig.isDlCopyMeta(), "копировать описание трек автор", null);
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Записывать историю просмотров локально", "", HerTokConfig.KEY_WATCH_HISTORY, HerTokConfig.isWatchHistoryEnabled(), "история просмотров запись", null);
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Убирать трекинг-хвосты при копировании ссылок", "", HerTokConfig.KEY_CLEAN_LINKS, HerTokConfig.isCleanLinks(), "ссылки очистка", null);
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Копирование текста комментариев по удержанию", "", HerTokConfig.KEY_COMMENT_COPY, HerTokConfig.isCommentCopy(), "комментарии копировать", null);
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Сохранение стикеров из комментариев", "", HerTokConfig.KEY_SAVE_STICKERS, HerTokConfig.isSaveStickers(), "стикеры сохранить", null);
        cards.add(dlCard);
        return cards;
    }

    private List<LinearLayout> buildStreaksGroups(List<SearchEntry> collector) {
        List<LinearLayout> cards = new ArrayList<>();

        LinearLayout streakCard = makeGroupCard("Центр огоньков (Streaks + Авто 3 дня)", "Удерживай серии и зажигай новые с друзьями");
        addSwitch(streakCard, collector, "Огоньки", "Мониторинг текущих огоньков",
                "Запоминает серии в диалогах и считает оставшиеся часы",
                HerTokConfig.KEY_STREAKS_MONITOR, HerTokConfig.isStreaksMonitor(), "огоньки монитор", null);
        addDivider(streakCard);
        addSwitch(streakCard, collector, "Огоньки", "Автопродление серий в фоне",
                "Автоматически шлёт ЛС, если до потери огонька осталось мало времени",
                HerTokConfig.KEY_STREAK_AUTO_EXTEND, HerTokConfig.isStreakAutoExtend(), "автопродление огоньки", null);
        addDivider(streakCard);
        addSwitch(streakCard, collector, "Огоньки", "Умное напоминание до сгорания",
                "Показывает подсказку при заходе в TikTok, если серия вот-вот сгорит",
                HerTokConfig.KEY_STREAK_REMIND, HerTokConfig.isStreakRemind(), "напоминание огонёк", null);
        addDivider(streakCard);
        addAction(streakCard, collector, "Огоньки", "Текст авто-сообщения",
                "Сейчас отправляется: «" + HerTokConfig.getStreakMsg() + "»",
                "текст автосообщение огонь", v -> showTextPrompt("Текст для автопродления", "Например: + или привет",
                        HerTokConfig.getStreakMsg(), val -> {
                            HerTokConfig.setString(HerTokConfig.KEY_STREAK_MSG, val.isEmpty() ? "+" : val);
                            restyleKeepingScroll();
                        }));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(10), 0, dp(4));
        TextView extBtn = makeActionChip("Продлить все сейчас", true, v -> {
            Toast.makeText(this, "Проверяем и отправляем...", Toast.LENGTH_SHORT).show();
            HerTokStreaks.extendAllDueAsync((sent, skip, summary) -> {
                Toast.makeText(this, summary, Toast.LENGTH_LONG).show();
                restyleKeepingScroll();
            });
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = dp(8);
        btnRow.addView(extBtn, lp1);

        TextView pickBtn = makeActionChip("Авто 3 дня: выбрать", false, v -> showPickStreakFriendDialog());
        btnRow.addView(pickBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addCustom(streakCard, collector, "Огоньки", "Выбрать друга (Авто 3 дня)",
                "авто 3 дня выбрать друга продлить сейчас", btnRow);

        List<HerTokStreaks.ThreeDayPlan> plans = HerTokStreaks.getThreeDayPlans();
        if (!plans.isEmpty()) {
            addDivider(streakCard);
            LinearLayout planBox = new LinearLayout(this);
            planBox.setOrientation(LinearLayout.VERTICAL);
            planBox.setPadding(0, dp(6), 0, 0);
            for (HerTokStreaks.ThreeDayPlan p : plans) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(8), dp(8), dp(8));
                row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, 0, dp(14)));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(6);

                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView name = new TextView(this);
                name.setText(p.displayName + " · День " + p.daysDone + "/3");
                name.setTextColor(theme.textPrimary);
                name.setTextSize(13.5f);
                name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

                TextView status = new TextView(this);
                status.setText(p.lastStatus == null || p.lastStatus.isEmpty() ? "Готово к отправке" : p.lastStatus);
                status.setTextColor(theme.textSecondary);
                status.setTextSize(12f);

                col.addView(name);
                col.addView(status);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(makeMiniBtn("Шли", true, v ->
                        HerTokStreaks.sendDmNowAsync(p.convId, p.peerUid, p.peerSecUid, HerTokConfig.getStreakMsg(), (ok, msg) -> {
                            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                            restyleKeepingScroll();
                        })));
                row.addView(makeMiniIconBtn(HerMaxShapes.GlyphDrawable.ICON_CLOSE, true, v -> {
                    HerTokStreaks.removeThreeDayPlan(p.key);
                    restyleKeepingScroll();
                }));
                planBox.addView(row, rlp);
            }
            addCustom(streakCard, collector, "Огоньки", "Активные планы 3 дня", "план 3 дня друзья", planBox);
        }

        List<HerTokStreaks.StreakSnapshot> snaps = HerTokStreaks.getTrackedStreaks();
        if (!snaps.isEmpty()) {
            addDivider(streakCard);
            LinearLayout sBox = new LinearLayout(this);
            sBox.setOrientation(LinearLayout.VERTICAL);
            sBox.setPadding(0, dp(6), 0, 0);
            for (HerTokStreaks.StreakSnapshot s : snaps) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(8), dp(10), dp(8));
                row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, 0, dp(14)));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(5);

                long left = s.hoursLeft();
                TextView tv = new TextView(this);
                tv.setText("Серия " + s.count + " дн. · " + HerTokStreaks.formatConvDisplay(s.convId)
                        + (left >= 0 ? (" · ~" + left + " ч") : ""));
                tv.setTextColor(theme.textPrimary);
                tv.setTextSize(13f);
                row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(makeMiniBtn("Продлить", true, v ->
                        HerTokStreaks.sendDmNowAsync(s.convId, "", "", HerTokConfig.getStreakMsg(), (ok, msg) ->
                                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show())));
                sBox.addView(row, rlp);
            }
            addCustom(streakCard, collector, "Огоньки", "Отслеживаемые диалоги", "активные огоньки список", sBox);
        }
        cards.add(streakCard);

        LinearLayout ghostCard = makeGroupCard("Режим призрака и анти-удаление", "Читай, смотри и сохраняй скрытно");
        addSwitch(ghostCard, collector, "Приватность", "Невидимка (читать без отметки «Прочитано»)", "", HerTokConfig.KEY_GHOST_READ, HerTokConfig.isGhostRead(), "невидимка прочтение", null);
        addDivider(ghostCard);
        addSwitch(ghostCard, collector, "Приватность", "Скрывать статус «печатает...»", "", HerTokConfig.KEY_GHOST_TYPING, HerTokConfig.isGhostTyping(), "печатает статус", null);
        addDivider(ghostCard);
        addSwitch(ghostCard, collector, "Приватность", "Скрывать визиты в профили", "", HerTokConfig.KEY_GHOST_PROFILE, HerTokConfig.isGhostProfile(), "визиты гости профиль", null);
        addDivider(ghostCard);
        addSwitch(ghostCard, collector, "Приватность", "Анонимный просмотр историй", "", HerTokConfig.KEY_GHOST_STORY, HerTokConfig.isGhostStory(), "истории анонимно", null);
        addDivider(ghostCard);
        addSwitch(ghostCard, collector, "Приватность", "Анти-удаление сообщений в ЛС",
                "Не даёт собеседнику незаметно удалить сообщение",
                HerTokConfig.KEY_KEEP_RECALLED, HerTokConfig.isKeepRecalled(), "антиудаление удаленные", null);
        addDivider(ghostCard);
        addAction(ghostCard, collector, "Приватность",
                "Архив спасённых сообщений (" + HerTokGhost.recalledArchiveCount() + ")",
                HerTokGhost.summaryStats(), "архив удаленные призрак", v -> showRecalledArchiveDialog());
        cards.add(ghostCard);
        return cards;
    }

    private List<LinearLayout> buildSystemGroups(List<SearchEntry> collector) {
        List<LinearLayout> cards = new ArrayList<>();

        LinearLayout regCard = makeGroupCard("Регион и SIM-спуфинг", "Смена ленты и рекомендаций без VPN");
        addSwitch(regCard, collector, "Система", "Подмена региона и SIM-карты",
                "Текущий: " + HerTokConfig.flagEmoji(HerTokConfig.getRegionIso()) + " · "
                        + HerTokConfig.localizedCountryName(HerTokConfig.getRegionIso(), HerTokConfig.getRegionIso())
                        + " (" + HerTokConfig.getRegionCarrier() + ")",
                HerTokConfig.KEY_REGION_ENABLED, HerTokConfig.isRegionEnabled(), "регион страна sim оператор", null);
        addDivider(regCard);
        addAction(regCard, collector, "Система", "Выбрать страну из списка",
                HerTokConfig.flagEmoji(HerTokConfig.getRegionIso()) + " · "
                        + HerTokConfig.localizedCountryName(HerTokConfig.getRegionIso(), HerTokConfig.getRegionIso())
                        + " (" + HerTokConfig.getRegionCarrier() + ")",
                "страна выбор пресет", v -> showRegionPickerDialog());
        cards.add(regCard);

        LinearLayout wbCard = makeGroupCard("Цифровое благополучие",
                "Сегодня: " + HerTokWellbeing.formatMinutesLabel(HerTokWellbeing.getTodayMinutes(this))
                        + " · Просмотрено видео: " + HerTokWellbeing.getTodayVideos(this));
        addAction(wbCard, collector, "Система", "Статистика и график за 7 дней",
                "Время в ленте по дням и сброс счётчика (только локально)",
                "статистика экранное время график благополучие", v -> showDigitalWellbeingDialog());
        addDivider(wbCard);
        addCustom(wbCard, collector, "Система", "Мягкое напоминание о перерыве", "таймер перерыв пауза благополучие",
                makeChoiceRow("Напоминать через",
                        new String[]{"Выкл", "15м", "30м", "45м", "60м"},
                        new String[]{"0", "15", "30", "45", "60"},
                        String.valueOf(HerTokConfig.getBreakReminderMinutes()),
                        val -> HerTokConfig.setInt(HerTokConfig.KEY_BREAK_REMINDER_MIN, parseIntSafe(val, 0))));
        cards.add(wbCard);

        LinearLayout presetsCard = makeGroupCard("Быстрые профили настроек", "3 слота переключения и обмен по ссылке hertok://preset");
        for (int slot = 1; slot <= 3; slot++) {
            final int fSlot = slot;
            if (slot > 1) addDivider(presetsCard);
            LinearLayout slotRow = new LinearLayout(this);
            slotRow.setOrientation(LinearLayout.HORIZONTAL);
            slotRow.setGravity(Gravity.CENTER_VERTICAL);
            slotRow.setPadding(dp(2), dp(6), dp(2), dp(6));

            LinearLayout sCol = new LinearLayout(this);
            sCol.setOrientation(LinearLayout.VERTICAL);
            TextView sTitle = new TextView(this);
            sTitle.setText(HerTokConfig.getPresetSlotTitle(fSlot));
            sTitle.setTextColor(theme.textPrimary);
            sTitle.setTextSize(14f);
            sTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            TextView sSub = new TextView(this);
            sSub.setText(HerTokConfig.hasPresetSlot(fSlot) ? "Сохранена ваша конфигурация" : "Встроенный готовый шаблон");
            sSub.setTextColor(theme.textSecondary);
            sSub.setTextSize(11.5f);
            sCol.addView(sTitle);
            sCol.addView(sSub);
            slotRow.addView(sCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView saveBtn = makeMiniBtn("Сохр.", false, v -> {
                HerTokConfig.savePresetSlot(fSlot, "");
                Toast.makeText(this, "Сохранено в Слот " + fSlot, Toast.LENGTH_SHORT).show();
                restyleKeepingScroll();
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.rightMargin = dp(6);
            slotRow.addView(saveBtn, slp);

            TextView applyBtn = makeMiniBtn("Вкл.", true, v -> {
                try {
                    int cnt = HerTokConfig.applyPresetSlot(fSlot);
                    Toast.makeText(this, "Применён Слот " + fSlot + " (" + cnt + " парам.)", Toast.LENGTH_SHORT).show();
                    restyleKeepingScroll();
                } catch (Throwable e) {
                    Toast.makeText(this, "Ошибка профиля", Toast.LENGTH_SHORT).show();
                }
            });
            slotRow.addView(applyBtn);
            addCustom(presetsCard, collector, "Профили", HerTokConfig.getPresetSlotTitle(fSlot), "профиль слот пресет настройки", slotRow);
        }
        addDivider(presetsCard);
        addAction(presetsCard, collector, "Профили", "Скопировать ссылку hertok://preset",
                "Поделиться своей сборкой тем, фильтров и дока в 1 клик",
                "ссылка пресет hertok preset поделиться", v -> {
                    String link = HerTokConfig.encodePresetUri("Мой пресет");
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("HerTok Preset", link));
                    Toast.makeText(this, "Ссылка hertok://preset скопирована", Toast.LENGTH_SHORT).show();
                });
        addDivider(presetsCard);
        addAction(presetsCard, collector, "Профили", "Применить ссылку hertok://preset",
                "Вставить готовую ссылку конфигурации из буфера",
                "импорт ссылка пресет применить", v -> showTextPrompt("Импорт hertok://preset", "Вставь ссылку hertok://preset?data=...", "", raw -> {
                    String decoded = HerTokConfig.decodePresetPayload(raw);
                    if (decoded.isEmpty()) {
                        Toast.makeText(this, "Не удалось распознать ссылку пресета", Toast.LENGTH_SHORT).show();
                    } else {
                        showImportPresetLinkDialog(decoded);
                    }
                }));
        cards.add(presetsCard);

        LinearLayout perfCard = makeGroupCard("Производительность и батарея", "Для слабых устройств и экономии заряда");
        addSwitch(perfCard, collector, "Система", "Оптимизация под слабые телефоны",
                "Отключает тяжёлые анимации, размытие стекла и волновой ползунок ради плавных 60 FPS",
                HerTokConfig.KEY_WEAK_PHONE, HerTokConfig.isWeakPhoneMode(),
                "слабый телефон оптимизация батарея лаги fps", this::restyleKeepingScroll);
        cards.add(perfCard);

        LinearLayout otaCard = makeGroupCard("Обновления и резервная копия", "HerTok v" + HerTokUpdater.CURRENT_VERSION);
        addAction(otaCard, collector, "Система", "Проверить обновления HerTok",
                "Установлена v" + HerTokUpdater.CURRENT_VERSION + " · Проверить на HerStore и GitHub",
                "обновление ota версия скачать", v -> checkUpdatesDialog());
        addDivider(otaCard);
        addAction(otaCard, collector, "Система", "Экспорт всех настроек (JSON в буфер)",
                "Перенос цветов, вкладок и фильтров на другое устройство",
                "экспорт бекап json копия", v -> {
                    try {
                        String json = HerTokConfig.exportSettingsJson();
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("HerTok Backup", json));
                        Toast.makeText(this, "JSON-настройки скопированы в буфер", Toast.LENGTH_SHORT).show();
                    } catch (Throwable t) {
                        Toast.makeText(this, "Ошибка экспорта", Toast.LENGTH_SHORT).show();
                    }
                });
        addDivider(otaCard);
        addAction(otaCard, collector, "Система", "Импорт настроек из JSON",
                "Восстановить сохранённую конфигурацию",
                "импорт восстановить json", v -> showTextPrompt("Импорт JSON", "Вставь текст резервной копии", "", val -> {
                    try {
                        int cnt = HerTokConfig.importSettingsJson(val);
                        Toast.makeText(this, "Восстановлено ключей: " + cnt, Toast.LENGTH_SHORT).show();
                        restyleKeepingScroll();
                    } catch (Throwable e) {
                        Toast.makeText(this, "Ошибка JSON: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }));
        addDivider(otaCard);
        addAction(otaCard, collector, "Система", "Перезапустить TikTok сейчас",
                "Полный перезапуск процесса для применения системных хуков",
                "перезапуск рестарт", v -> restartAppNow());
        cards.add(otaCard);

        LinearLayout flagsCard = makeGroupCard("Экспериментальные флаги TikTok", "Скрытые серверные функции (A/B)");
        addSwitch(flagsCard, collector, "Система", "Новый интерфейс профиля", "", HerTokConfig.KEY_NEW_PROFILE, HerTokConfig.isNewProfile(), "новый профиль флаг", null);
        addDivider(flagsCard);
        addSwitch(flagsCard, collector, "Система", "Шапка (баннер) в профиле", "", HerTokConfig.KEY_PROFILE_BANNER, HerTokConfig.isProfileBanner(), "баннер профиль", null);
        addDivider(flagsCard);
        addSwitch(flagsCard, collector, "Система", "Голосовые комментарии", "", HerTokConfig.KEY_VOICE_COMMENTS, HerTokConfig.isVoiceComments(), "голосовые комменты", null);
        addDivider(flagsCard);
        addSwitch(flagsCard, collector, "Система", "Фото в комментариях", "", HerTokConfig.KEY_COMMENT_PHOTOS, HerTokConfig.isCommentPhotos(), "фото комментарии", null);
        addDivider(flagsCard);
        addSwitch(flagsCard, collector, "Система", "Репост в комментарии и Свои репосты", "", HerTokConfig.KEY_COMMENT_REPOST, HerTokConfig.isCommentRepost(), "репост комментарии", null);
        addDivider(flagsCard);
        addSwitch(flagsCard, collector, "Система", "Перевод комментариев", "", HerTokConfig.KEY_TRANSLATE_COMMENTS, HerTokConfig.isTranslateComments(), "перевод комментов", null);
        addDivider(flagsCard);
        addSwitch(flagsCard, collector, "Система", "Безлимитные хэштеги", "", HerTokConfig.KEY_HASHTAGS_UNLIMITED, HerTokConfig.isHashtagsUnlimited(), "хэштеги лимит", null);
        addDivider(flagsCard);
        addSwitch(flagsCard, collector, "Система", "Google-вход через системный браузер", "", HerTokConfig.KEY_GOOGLE_AUTH_FALLBACK, HerTokConfig.isGoogleAuthFallback(), "google вход авторизация", null);
        cards.add(flagsCard);
        return cards;
    }

    // ---- Interactive Animated 5-Step Tutorial Modal ----

    private void openTutorial(int startStep) {
        if (rootShell == null) return;
        closeTutorial(false);
        tutorStep = Math.max(0, Math.min(4, startStep));

        tutorBackdrop = new FrameLayout(this);
        tutorBackdrop.setBackgroundColor(0xA607060B);
        tutorBackdrop.setClickable(true);
        tutorBackdrop.setOnClickListener(v -> closeTutorial(true));

        tutorCard = new LinearLayout(this);
        tutorCard.setOrientation(LinearLayout.VERTICAL);
        tutorCard.setPadding(dp(20), dp(20), dp(20), dp(18));
        tutorCard.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.strokeSubtle, dp(28)));
        tutorCard.setClickable(true);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        clp.setMargins(dp(20), dp(20), dp(20), dp(20));

        tutorBackdrop.addView(tutorCard, clp);
        rootShell.addView(tutorBackdrop, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        renderTutorialSlide(0);
        HerMotion.popIn(tutorCard, tutorBackdrop);
    }

    private void renderTutorialSlide(int direction) {
        if (tutorCard == null) return;
        Runnable buildSlide = () -> {
            tutorCard.removeAllViews();

            String[] titles = {
                    "Добро пожаловать в HerTok Studio",
                    "Палитры Material You и цвета",
                    "Нижняя панель и редактор UI",
                    "Профиль, значки и промокоды",
                    "Загрузки, X-Ray и серии 3 дня"
            };
            String[] bodies = {
                    "Все настройки разложены по понятным группам Material You. Сверху всегда работает мгновенный поиск по любому пункту.",
                    "Переключай готовые палитры Pixel Lime, Blossom, Ocean, Sage или задавай свои цвета акцента, полосы прогресса и текста.",
                    "В разделе панели можно скрывать вкладки, менять их порядок, а через «Редактор элементов» выделять рамкой и убирать лишние кнопки TikTok.",
                    "Выбери рамку аватара, цвет и шрифт ника, статус-вайб и сохраняй в облако. Промокоды вводятся через иконку бирки в шапке.",
                    "Нажми на дату любого видео, чтобы открыть меню скачивания (MP4/MP3/слайды), чистый кадр или X-Ray. Свайпы краёв включаются вручную в разделе Плеера."
            };
            int[] icons = {
                    HerMaxShapes.GlyphDrawable.ICON_INFO,
                    HerMaxShapes.GlyphDrawable.ICON_PALETTE,
                    HerMaxShapes.GlyphDrawable.ICON_DOCK,
                    HerMaxShapes.GlyphDrawable.ICON_BADGE,
                    HerMaxShapes.GlyphDrawable.ICON_PLAY
            };
            String[] jumpSecs = {null, SEC_THEME, SEC_DOCK, SEC_PROFILE, SEC_STREAKS};
            String[] jumpLabels = {null, "Открыть Темы", "Открыть Редактор", "Открыть Профиль", "Открыть Огоньки"};

            LinearLayout dotsRow = new LinearLayout(this);
            dotsRow.setOrientation(LinearLayout.HORIZONTAL);
            dotsRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView stepTxt = new TextView(this);
            stepTxt.setText("Шаг " + (tutorStep + 1) + " из 5");
            stepTxt.setTextColor(theme.primaryAccent);
            stepTxt.setTextSize(12.5f);
            stepTxt.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            dotsRow.addView(stepTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            for (int i = 0; i < 5; i++) {
                View dot = new View(this);
                boolean active = (i == tutorStep);
                GradientDrawable gd = new GradientDrawable();
                gd.setCornerRadius(dp(4));
                gd.setColor(active ? theme.primaryAccent : theme.surfaceElevated);
                dot.setBackground(gd);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(active ? dp(20) : dp(7), dp(7));
                dlp.leftMargin = dp(4);
                dotsRow.addView(dot, dlp);
            }
            tutorCard.addView(dotsRow);

            FrameLayout emblem = makeEmblemCircle(icons[tutorStep], theme.catFg(tutorStep), theme.catBg(tutorStep));
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(64), dp(64));
            elp.gravity = Gravity.CENTER_HORIZONTAL;
            elp.topMargin = dp(16);
            elp.bottomMargin = dp(14);
            tutorCard.addView(emblem, elp);

            TextView tTv = new TextView(this);
            tTv.setText(titles[tutorStep]);
            tTv.setTextColor(theme.textPrimary);
            tTv.setTextSize(18f);
            tTv.setGravity(Gravity.CENTER);
            tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tutorCard.addView(tTv);

            TextView bTv = new TextView(this);
            bTv.setText(bodies[tutorStep]);
            bTv.setTextColor(theme.textSecondary);
            bTv.setTextSize(13.5f);
            bTv.setLineSpacing(0f, 1.28f);
            bTv.setPadding(0, dp(10), 0, dp(14));
            tutorCard.addView(bTv);

            if (jumpSecs[tutorStep] != null) {
                final String targetSec = jumpSecs[tutorStep];
                TextView jumpBtn = makeActionChip(jumpLabels[tutorStep], false, v -> {
                    closeTutorial(true);
                    navigateToSection(targetSec);
                });
                LinearLayout.LayoutParams jlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                jlp.bottomMargin = dp(10);
                tutorCard.addView(jumpBtn, jlp);
            }

            LinearLayout navRow = new LinearLayout(this);
            navRow.setOrientation(LinearLayout.HORIZONTAL);
            navRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView leftBtn = makeActionChip(tutorStep == 0 ? "Пропустить" : "Назад", false, v -> {
                if (tutorStep == 0) {
                    closeTutorial(true);
                } else {
                    tutorStep--;
                    renderTutorialSlide(-1);
                }
            });
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            llp.rightMargin = dp(8);
            navRow.addView(leftBtn, llp);

            TextView rightBtn = makeActionChip(tutorStep == 4 ? "Готово" : "Дальше", true, v -> {
                if (tutorStep < 4) {
                    tutorStep++;
                    renderTutorialSlide(1);
                } else {
                    closeTutorial(true);
                }
            });
            navRow.addView(rightBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));
            tutorCard.addView(navRow);
        };

        if (direction == 0) {
            buildSlide.run();
        } else {
            HerMotion.navigate(tutorCard, direction, buildSlide);
        }
    }

    private void closeTutorial(boolean markSeen) {
        if (markSeen) {
            HerTokConfig.setBoolean(KEY_TUTOR_SEEN, true);
        }
        if (tutorBackdrop == null) return;
        final FrameLayout bd = tutorBackdrop;
        final LinearLayout card = tutorCard;
        tutorBackdrop = null;
        tutorCard = null;
        HerMotion.popOut(card, bd, () -> {
            try {
                if (bd.getParent() instanceof ViewGroup) ((ViewGroup) bd.getParent()).removeView(bd);
            } catch (Throwable ignored) {
            }
        });
    }

    // ---- Material You 3 Modal Sheets / Dialogs (Zero White System AlertDialogs) ----

    private void showSingleBadgeInfoDialog(HerTokBadges.BadgeItem item, boolean owned) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(4), dp(8), dp(4), dp(4));

        ImageView iv = new ImageView(this);
        int sz = dp(56);
        iv.setImageDrawable(HerTokBadges.createPreviewDrawable(item.index, item.colorHex, sz));
        box.addView(iv, new LinearLayout.LayoutParams(sz, sz));

        TextView title = new TextView(this);
        title.setText(item.title);
        title.setTextSize(18f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(theme.textPrimary);
        title.setPadding(0, dp(10), 0, dp(4));
        box.addView(title);

        TextView badgeCode = new TextView(this);
        badgeCode.setText("ID: " + item.id + " · Статус: " + (owned ? "Активен" : "Не выдан"));
        badgeCode.setTextSize(12f);
        badgeCode.setTextColor(theme.primaryAccent);
        box.addView(badgeCode);

        TextView desc = new TextView(this);
        desc.setText(item.description + "\n\nВыдаётся через код активации или ссылку от @HerDlz.");
        desc.setTextSize(13.5f);
        desc.setTextColor(theme.textSecondary);
        desc.setGravity(Gravity.CENTER);
        desc.setPadding(0, dp(10), 0, 0);
        box.addView(desc);

        HerMaxSheet.showCenterCard(
                this, theme, "", box,
                "Понятно", null,
                "Ввести код", v -> HerTokBadges.showRedeemCodeDialogPrefilled(this, "", this::restyleKeepingScroll),
                null, null);
    }

    private void showColorPickerDialog(String title, int initialArgb, boolean allowReset, IntConsumer onPick) {
        int curColor = (initialArgb & 0xFFFFFF) | 0xFF000000;
        final int[] rgb = {Color.red(curColor), Color.green(curColor), Color.blue(curColor)};

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout previewRow = new LinearLayout(this);
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewRow.setGravity(Gravity.CENTER_VERTICAL);

        View swatch = new View(this);
        GradientDrawable swatchBg = new GradientDrawable();
        swatchBg.setShape(GradientDrawable.OVAL);
        swatchBg.setColor(curColor);
        swatchBg.setStroke(dp(2), theme.strokeSubtle);
        swatch.setBackground(swatchBg);
        previewRow.addView(swatch, new LinearLayout.LayoutParams(dp(44), dp(44)));

        EditText hexEt = HerMaxSheet.makeMaterialInput(this, theme, "#RRGGBB",
                String.format(Locale.US, "#%06X", curColor & 0xFFFFFF));
        hexEt.setSingleLine(true);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hlp.leftMargin = dp(12);
        previewRow.addView(hexEt, hlp);
        root.addView(previewRow);

        int[] palette = {
                0xFFC8E86B, 0xFFF2B8B5, 0xFF8CC4FF, 0xFF80DFBA, 0xFFD0BCFF, 0xFFF4C56A,
                0xFFFF7A9E, 0xFF38BDF8, 0xFFA3E635, 0xFFFB7185, 0xFF141518, 0xFFF4F5F7
        };
        LinearLayout palRow1 = new LinearLayout(this);
        palRow1.setOrientation(LinearLayout.HORIZONTAL);
        palRow1.setPadding(0, dp(12), 0, dp(6));

        SeekBar[] bars = new SeekBar[3];
        final boolean[] updating = {false};

        Runnable syncUi = () -> {
            updating[0] = true;
            int c = Color.rgb(rgb[0], rgb[1], rgb[2]);
            swatchBg.setColor(c);
            hexEt.setText(String.format(Locale.US, "#%06X", c & 0xFFFFFF));
            for (int k = 0; k < 3; k++) {
                if (bars[k] != null && bars[k].getProgress() != rgb[k]) bars[k].setProgress(rgb[k]);
            }
            updating[0] = false;
        };

        for (int col : palette) {
            View dot = new View(this);
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            gd.setColor(col);
            gd.setStroke(dp(1), theme.strokeSubtle);
            dot.setBackground(gd);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(26), dp(26));
            dlp.rightMargin = dp(7);
            dot.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                rgb[0] = Color.red(col);
                rgb[1] = Color.green(col);
                rgb[2] = Color.blue(col);
                syncUi.run();
            });
            palRow1.addView(dot, dlp);
        }
        HorizontalScrollView palScroll = new HorizontalScrollView(this);
        palScroll.setHorizontalScrollBarEnabled(false);
        palScroll.addView(palRow1);
        root.addView(palScroll);

        String[] chLabels = {"R (Красный)", "G (Зелёный)", "B (Синий)"};
        int[] chTints = {0xFFEF5350, 0xFF66BB6A, 0xFF42A5F5};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView lbl = new TextView(this);
            lbl.setText(chLabels[i]);
            lbl.setTextColor(theme.textSecondary);
            lbl.setTextSize(12f);
            lbl.setPadding(0, dp(8), 0, 0);
            root.addView(lbl);

            SeekBar sb = new SeekBar(this);
            sb.setMax(255);
            sb.setProgress(rgb[i]);
            tintSeekBar(sb, chTints[i]);
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
                @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                    if (fromUser && !updating[0]) {
                        rgb[idx] = p;
                        syncUi.run();
                    }
                }
            });
            bars[i] = sb;
            root.addView(sb);
        }

        hexEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (updating[0] || s == null) return;
                String raw = s.toString().trim();
                if (!raw.startsWith("#")) raw = "#" + raw;
                if (raw.length() == 7 || raw.length() == 9) {
                    try {
                        int c = Color.parseColor(raw);
                        rgb[0] = Color.red(c);
                        rgb[1] = Color.green(c);
                        rgb[2] = Color.blue(c);
                        updating[0] = true;
                        swatchBg.setColor(Color.rgb(rgb[0], rgb[1], rgb[2]));
                        for (int k = 0; k < 3; k++) bars[k].setProgress(rgb[k]);
                        updating[0] = false;
                    } catch (Throwable ignored) {
                    }
                }
            }
        });

        HerMaxSheet.showCenterCard(
                this, theme, title, root,
                "Применить", v -> onPick.accept(Color.rgb(rgb[0], rgb[1], rgb[2])),
                "Отмена", null,
                allowReset ? "Сбросить" : null, allowReset ? v -> onPick.accept(0) : null);
    }

    private void showPickStreakFriendDialog() {
        List<HerTokStreaks.FriendCandidate> list = HerTokStreaks.loadFriendCandidates();
        List<HerTokStreaks.FriendCandidate> sorted = new ArrayList<>(list);
        Collections.sort(sorted, (a, b) -> {
            boolean aHas = a.streakCount > 0;
            boolean bHas = b.streakCount > 0;
            if (aHas != bHas) return aHas ? 1 : -1;
            return a.displayName.compareToIgnoreCase(b.displayName);
        });

        final Dialog[] dlgRef = new Dialog[1];
        TextView manualBtn = HerMaxSheet.makePillBtn(this, theme, "Ввести @username или UID вручную", 1, v -> {
            if (dlgRef[0] != null) dlgRef[0].dismiss();
            showTextPrompt("Добавить друга для «Авто 3 дня»", "Например: @friend или числовой UID", "", val -> {
                if (!val.isEmpty()) {
                    HerTokStreaks.addManualThreeDayTarget(val);
                    Toast.makeText(this, "Добавлено в план 3 дня", Toast.LENGTH_SHORT).show();
                    restyleKeepingScroll();
                }
            });
        });

        if (sorted.isEmpty()) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.addView(manualBtn, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView empty = new TextView(this);
            empty.setText("Диалоги ещё не прогружены. Откройте вкладку «Входящие» в TikTok или введите @username вручную.");
            empty.setTextColor(theme.textSecondary);
            empty.setTextSize(13f);
            empty.setPadding(0, dp(12), 0, 0);
            box.addView(empty);
            dlgRef[0] = HerMaxSheet.showCenterCard(this, theme, "Авто 3 дня — выбрать друга",
                    box, "Закрыть", null, null, null, null, null);
            return;
        }

        String[] titles = new String[sorted.size()];
        String[] subs = new String[sorted.size()];
        for (int i = 0; i < sorted.size(); i++) {
            HerTokStreaks.FriendCandidate f = sorted.get(i);
            titles[i] = f.displayName;
            subs[i] = f.streakCount > 0 ? ("Текущая серия: " + f.streakCount + " дн.") : "Без серии — запустится за 3 дня";
        }
        dlgRef[0] = HerMaxSheet.showBottomListSheet(
                this, theme, "Авто 3 дня — выбрать друга",
                "Выберите друга или добавьте вручную по @username",
                manualBtn, titles, subs, -1, idx -> {
                    HerTokStreaks.FriendCandidate f = sorted.get(idx);
                    HerTokStreaks.addOrUpdateThreeDayPlan(f);
                    Toast.makeText(this, "План «Авто 3 дня» добавлен: " + f.displayName, Toast.LENGTH_SHORT).show();
                    restyleKeepingScroll();
                });
    }

    private void showWatchHistoryDialog() {
        List<HerTokHistory.Entry> items = HerTokHistory.getAll("");
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        if (items.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("История пока пуста.");
            tv.setTextColor(theme.textSecondary);
            wrap.addView(tv);
        } else {
            ScrollView sv = new ScrollView(this);
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            SimpleDateFormat fmt = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
            for (int i = 0; i < Math.min(items.size(), 60); i++) {
                HerTokHistory.Entry e = items.get(i);
                TextView row = new TextView(this);
                String who = !e.handle.isEmpty() ? "@" + e.handle : (e.author.isEmpty() ? e.aid : e.author);
                String desc = e.desc == null || e.desc.isEmpty() ? "(без описания)" : e.desc;
                if (desc.length() > 64) desc = desc.substring(0, 64) + "…";
                row.setText(who + " · " + fmt.format(new Date(e.watchedAtMs)) + "\n" + desc);
                row.setTextColor(theme.textPrimary);
                row.setTextSize(12.5f);
                row.setPadding(dp(12), dp(10), dp(12), dp(10));
                row.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceElevated, theme.secondarySoft, 0, dp(14)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(6);
                row.setOnClickListener(v -> {
                    if (e.videoUrl != null && !e.videoUrl.isEmpty()) {
                        HerTokDownloader.downloadMediaAsync(this, e.videoUrl, false, "history_" + e.aid, (ok, msg) ->
                                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
                    }
                });
                list.addView(row, lp);
            }
            sv.addView(list);
            wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));
        }

        HerMaxSheet.showCenterCard(
                this, theme, "История просмотров (" + items.size() + ")", wrap,
                "Закрыть", null,
                null, null,
                items.isEmpty() ? null : "Очистить",
                items.isEmpty() ? null : v -> {
                    HerTokHistory.clear();
                    restyleKeepingScroll();
                });
    }

    private void showRecentDownloadsDialog() {
        List<HerTokDownloader.CapturedMedia> recent = HerTokDownloader.getRecentMedia();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        if (recent.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("Посмотрите хотя бы одно видео в ленте, чтобы перехватить ссылки без водяного знака.");
            tv.setTextColor(theme.textSecondary);
            wrap.addView(tv);
        } else {
            ScrollView sv = new ScrollView(this);
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < Math.min(recent.size(), 20); i++) {
                HerTokDownloader.CapturedMedia m = recent.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(dp(12), dp(10), dp(12), dp(10));
                row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, 0, dp(14)));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(8);

                TextView t = new TextView(this);
                t.setText((m.handle.isEmpty() ? m.author : "@" + m.handle)
                        + (m.durationSec > 0 ? (" · " + m.durationSec + "с") : "")
                        + (m.photoUrls != null && !m.photoUrls.isEmpty() ? (" · " + m.photoUrls.size() + " фото") : ""));
                t.setTextColor(theme.textPrimary);
                t.setTextSize(13f);
                t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                row.addView(t);

                LinearLayout btns = new LinearLayout(this);
                btns.setOrientation(LinearLayout.HORIZONTAL);
                btns.setPadding(0, dp(6), 0, 0);

                if (!m.videoUrl.isEmpty()) {
                    btns.addView(makeMiniBtn("MP4", true, v ->
                            HerTokDownloader.downloadMediaAsync(this, m.videoUrl, false, "hertok_" + m.aid, (ok, msg) ->
                                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show())));
                }
                if (!m.audioUrl.isEmpty()) {
                    btns.addView(makeMiniBtn("MP3", true, v ->
                            HerTokDownloader.downloadMediaAsync(this, m.audioUrl, true, "audio_" + m.aid, (ok, msg) ->
                                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show())));
                }
                if (m.photoUrls != null && !m.photoUrls.isEmpty()) {
                    btns.addView(makeMiniBtn("Фото (" + m.photoUrls.size() + ")", true, v ->
                            HerTokDownloader.downloadAllPhotosAsync(this, m, (ok, msg) ->
                                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show())));
                }
                btns.addView(makeMiniBtn("X-Ray", true, v -> HerFeedGestures.showXRayDialog(this, m)));
                row.addView(btns);
                list.addView(row, rlp);
            }
            sv.addView(list);
            wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));
        }

        HerMaxSheet.showCenterCard(this, theme, "Недавнее медиа (" + recent.size() + ")", wrap, "Закрыть", null, null, null, null, null);
    }

    private void showRecalledArchiveDialog() {
        List<HerTokGhost.RecalledItem> items = HerTokGhost.getRecalledArchive();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        if (items.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("Пока не перехвачено ни одного удалённого сообщения.");
            tv.setTextColor(theme.textSecondary);
            wrap.addView(tv);
        } else {
            ScrollView sv = new ScrollView(this);
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            SimpleDateFormat fmt = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
            for (HerTokGhost.RecalledItem it : items) {
                TextView row = new TextView(this);
                row.setText(it.sender + " · " + fmt.format(new Date(it.savedAtMs)) + "\n" + it.preview);
                row.setTextColor(theme.textPrimary);
                row.setTextSize(13f);
                row.setPadding(dp(12), dp(10), dp(12), dp(10));
                row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, 0, dp(14)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(6);
                list.addView(row, lp);
            }
            sv.addView(list);
            wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(300)));
        }

        HerMaxSheet.showCenterCard(
                this, theme, "Архив удалённых ЛС", wrap,
                "Закрыть", null,
                null, null,
                items.isEmpty() ? null : "Очистить",
                items.isEmpty() ? null : v -> {
                    HerTokGhost.clearRecalledArchive();
                    restyleKeepingScroll();
                });
    }

    private void showRegionPickerDialog() {
        List<HerTokConfig.RegionPreset> presets = HerTokConfig.REGION_PRESETS;
        String[] titles = new String[presets.size()];
        String[] subs = new String[presets.size()];
        int curIdx = 0;
        String curIso = HerTokConfig.getRegionIso();
        for (int i = 0; i < presets.size(); i++) {
            HerTokConfig.RegionPreset p = presets.get(i);
            titles[i] = HerTokConfig.localizedCountryName(p.iso, p.label) + " (" + p.iso.toUpperCase(Locale.ROOT) + ")";
            subs[i] = "Оператор SIM: " + p.carrierName + " (" + p.operatorCode + ")";
            if (p.iso.equalsIgnoreCase(curIso)) curIdx = i;
        }
        HerMaxSheet.showBottomListSheet(
                this, theme, "Выбор региона и оператора",
                "После смены перезапустите TikTok для применения ленты",
                null, titles, subs, curIdx, which -> {
                    HerTokConfig.applyRegionPreset(presets.get(which).iso);
                    HerTokConfig.setBoolean(HerTokConfig.KEY_REGION_ENABLED, true);
                    restyleKeepingScroll();
                    refreshRestartBar();
                });
    }

    private void checkUpdatesDialog() {
        Toast.makeText(this, "Проверяем HerStore и GitHub...", Toast.LENGTH_SHORT).show();
        HerTokUpdater.checkForUpdatesAsync(res -> {
            if (!res.ok) {
                Toast.makeText(this, res.error, Toast.LENGTH_LONG).show();
                return;
            }
            if (res.hasUpdate) {
                LinearLayout body = new LinearLayout(this);
                body.setOrientation(LinearLayout.VERTICAL);

                TextView meta = new TextView(this);
                String metaText = "Установлена: v" + res.currentVersion + "  ->  Новая: v" + res.latestVersion;
                if (!res.sizeMb.isEmpty()) metaText += "\nРазмер: " + res.sizeMb;
                if (!res.publishedAt.isEmpty()) metaText += " · " + res.publishedAt;
                meta.setText(metaText);
                meta.setTextSize(13f);
                meta.setTextColor(theme.primaryAccent);
                meta.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                meta.setPadding(0, 0, 0, dp(10));
                body.addView(meta);

                StringBuilder desc = new StringBuilder();
                if (!res.changelogItems.isEmpty()) {
                    for (String item : res.changelogItems) {
                        desc.append("• ").append(item).append("\n");
                    }
                } else if (!res.notes.isEmpty()) {
                    desc.append(res.notes);
                } else {
                    desc.append("Доступна новая сборка на HerStore / GitHub Releases.");
                }
                if (!res.sha256.isEmpty()) {
                    desc.append("\n\nSHA-256:\n").append(res.sha256);
                }

                TextView notesTv = new TextView(this);
                notesTv.setText(desc.toString().trim());
                notesTv.setTextSize(13f);
                notesTv.setTextColor(theme.textSecondary);
                body.addView(notesTv);

                HerMaxSheet.showCenterCard(
                        this, theme,
                        "Доступен HerTok v" + res.latestVersion,
                        body,
                        "Скачать и проверить", v -> startVerifiedOtaDownloadDialog(res),
                        "Открыть сайт", v -> HerTokUpdater.openDownloadUrl(this, res.downloadUrl),
                        null, null);
            } else {
                String shaLine = res.sha256.isEmpty() ? "" : ("\n\nАктуальный SHA-256:\n" + res.sha256);
                HerMaxSheet.showMessageDialog(
                        this, theme,
                        "Версия актуальна",
                        "У вас установлена последняя версия HerTok v" + res.currentVersion + "." + shaLine,
                        "Отлично", null, null, null);
            }
        });
    }

    private void startVerifiedOtaDownloadDialog(HerTokUpdater.UpdateResult res) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        TextView statusTv = new TextView(this);
        statusTv.setText("Подготовка загрузки HerTok v" + res.latestVersion + "...");
        statusTv.setTextColor(theme.textPrimary);
        statusTv.setTextSize(13.5f);
        statusTv.setPadding(0, 0, 0, dp(10));
        box.addView(statusTv);

        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(0);
        pb.getProgressDrawable().setColorFilter(theme.primaryAccent, PorterDuff.Mode.SRC_IN);
        box.addView(pb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));

        final Uri[] readyUri = new Uri[1];
        Dialog dlg = HerMaxSheet.createDialog(this, false);
        LinearLayout card = HerMaxSheet.makeSheetSurface(this, theme, false);
        HerMaxSheet.addHeader(card, theme, "Загрузка и проверка SHA-256",
                res.sizeMb.isEmpty() ? "Download/HerTok" : ("Ожидаемый размер: " + res.sizeMb));
        card.addView(box);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brlp.topMargin = dp(14);

        TextView actionBtn = HerMaxSheet.makePillBtn(this, theme, "Фоном", 2, v -> {
            if (readyUri[0] != null) {
                dlg.dismiss();
                HerTokUpdater.launchApkInstaller(this, readyUri[0], res.downloadUrl);
            } else {
                dlg.dismiss();
            }
        });
        btnRow.addView(actionBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(btnRow, brlp);
        HerMaxSheet.present(dlg, card, false);

        HerTokUpdater.downloadAndVerifyApkAsync(this, res, new HerTokUpdater.DownloadProgressCb() {
            @Override
            public void onProgress(int pct, String status) {
                pb.setProgress(pct);
                statusTv.setText(status);
            }

            @Override
            public void onDone(boolean ok, String message, Uri apkUri, String computedSha) {
                statusTv.setText(message);
                if (ok) {
                    pb.setProgress(100);
                    readyUri[0] = apkUri;
                    actionBtn.setText("Установить APK");
                    actionBtn.setTextColor(theme.onPrimaryAccent);
                    actionBtn.setBackground(HerMaxShapes.rippleSquircle(theme.primaryAccent, theme.primaryContainer, 0, dp(22)));
                } else {
                    actionBtn.setText("Открыть в браузере");
                    actionBtn.setOnClickListener(v -> {
                        dlg.dismiss();
                        HerTokUpdater.openDownloadUrl(HerTokStudioActivity.this, res.downloadUrl);
                    });
                }
            }
        });
    }

    private void showImportPresetLinkDialog(String json) {
        String name = "Профиль настроек";
        try {
            JSONObject obj = new JSONObject(json);
            String n = obj.optString("name", "").trim();
            if (!n.isEmpty()) name = n;
        } catch (Throwable ignored) {
        }
        HerMaxSheet.showMessageDialog(
                this, theme,
                "Применить профиль?",
                "Найден пресет «" + name + "» по ссылке hertok://preset.\n\nОбновить темы, фильтры и панель?",
                "Применить", () -> {
                    try {
                        int cnt = HerTokConfig.importSettingsJson(json);
                        Toast.makeText(this, "Применено настроек: " + cnt, Toast.LENGTH_SHORT).show();
                        restyleKeepingScroll();
                    } catch (Throwable e) {
                        Toast.makeText(this, "Ошибка профиля: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                },
                "Отмена", null);
    }

    private void showDigitalWellbeingDialog() {
        List<HerTokWellbeing.DayStat> days = HerTokWellbeing.getLast7Days(this);
        int todayMin = HerTokWellbeing.getTodayMinutes(this);
        int todayVids = HerTokWellbeing.getTodayVideos(this);
        int maxMin = 15;
        for (HerTokWellbeing.DayStat ds : days) {
            if (ds.minutes > maxMin) maxMin = ds.minutes;
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        TextView sumTv = new TextView(this);
        sumTv.setText("Сегодня: " + HerTokWellbeing.formatMinutesLabel(todayMin)
                + " · Видео: " + todayVids
                + "\nТаймер паузы: " + (HerTokConfig.getBreakReminderMinutes() <= 0
                ? "выключен"
                : ("каждые " + HerTokConfig.getBreakReminderMinutes() + " мин")));
        sumTv.setTextSize(13.5f);
        sumTv.setTextColor(theme.textPrimary);
        sumTv.setPadding(0, 0, 0, dp(14));
        box.addView(sumTv);

        LinearLayout chart = new LinearLayout(this);
        chart.setOrientation(LinearLayout.HORIZONTAL);
        chart.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        chart.setPadding(dp(10), dp(12), dp(10), dp(10));
        chart.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, dp(18)));

        for (int i = 0; i < days.size(); i++) {
            HerTokWellbeing.DayStat ds = days.get(i);
            boolean isToday = (i == days.size() - 1);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);

            TextView mTv = new TextView(this);
            mTv.setText(ds.minutes > 0 ? String.valueOf(ds.minutes) : "");
            mTv.setTextSize(10f);
            mTv.setTextColor(isToday ? theme.primaryAccent : theme.textSecondary);
            col.addView(mTv);

            int barH = Math.max(dp(6), Math.round(dp(74) * (ds.minutes / (float) maxMin)));
            View bar = new View(this);
            GradientDrawable bd = new GradientDrawable();
            bd.setCornerRadius(dp(6));
            bd.setColor(isToday ? theme.primaryAccent : theme.primaryContainer);
            bar.setBackground(bd);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(16), barH);
            blp.topMargin = dp(4);
            blp.bottomMargin = dp(6);
            col.addView(bar, blp);

            TextView dTv = new TextView(this);
            dTv.setText(ds.shortLabel);
            dTv.setTextSize(11f);
            dTv.setTypeface(Typeface.create("sans-serif-medium", isToday ? Typeface.BOLD : Typeface.NORMAL));
            dTv.setTextColor(isToday ? theme.textPrimary : theme.textSecondary);
            col.addView(dTv);

            chart.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        box.addView(chart);

        HerMaxSheet.showCenterCard(
                this, theme,
                "Цифровое благополучие",
                box,
                "Закрыть", null,
                "Сбросить сегодня", v -> {
                    HerTokWellbeing.resetTodayStats(this);
                    Toast.makeText(this, "Счётчик за сегодня сброшен", Toast.LENGTH_SHORT).show();
                    if (currentSection == null) renderStageImmediate(false);
                    else restyleKeepingScroll();
                },
                null, null);
    }

    private void showTextPrompt(String title, String hint, String currentVal, StringConsumer onSave) {
        EditText et = HerMaxSheet.makeMaterialInput(this, theme, hint, currentVal);
        HerMaxSheet.showCenterCard(
                this, theme, title, et,
                "Сохранить", v -> onSave.accept(et.getText() == null ? "" : et.getText().toString().trim()),
                "Отмена", null, null, null);
    }

    // ---- Shared Card & Row Builders ----

    private LinearLayout makeGroupCard(String title, String subtitle) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(12));
        card.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, cardStroke(), dp(22)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(theme.textPrimary);
        t.setTextSize(15.5f);
        t.setLetterSpacing(-0.01f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextColor(theme.textSecondary);
        s.setTextSize(12f);
        s.setPadding(0, dp(2), 0, dp(7));

        card.addView(t);
        card.addView(s);
        return card;
    }

    private void addDivider(LinearLayout card) {
        View line = new View(this);
        line.setBackgroundColor(theme.dividerColor);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.75f)));
        lp.topMargin = dp(2);
        lp.bottomMargin = dp(2);
        card.addView(line, lp);
    }

    private void addCustom(LinearLayout card, List<SearchEntry> collector, String secTitle,
            String title, String kw, View row) {
        if (collector != null) {
            collector.add(new SearchEntry(secTitle, title, kw, row));
        } else {
            card.addView(row);
        }
    }

    private void addSwitch(LinearLayout card, List<SearchEntry> collector, String secTitle,
            String title, String subtitle, String prefKey, boolean initial, String kw, Runnable afterChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(10), dp(2), dp(10));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = dp(12);

        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextColor(theme.textPrimary);
        tTv.setTextSize(14.5f);
        col.addView(tTv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sTv = new TextView(this);
            sTv.setText(subtitle);
            sTv.setTextColor(theme.textSecondary);
            sTv.setTextSize(12f);
            sTv.setPadding(0, dp(2), 0, 0);
            col.addView(sTv);
        }
        row.addView(col, clp);

        HerMaxSwitch sw = new HerMaxSwitch(this, theme, initial);
        sw.setOnToggleListener(checked -> {
            HerMotion.hapticTick(sw);
            HerTokConfig.setBoolean(prefKey, checked);
            refreshRestartBar();
            if (afterChange != null) afterChange.run();
        });
        row.addView(sw);
        row.setOnClickListener(v -> sw.toggle());
        addCustom(card, collector, secTitle, title, subtitle + " " + kw, row);
    }

    private void addAction(LinearLayout card, List<SearchEntry> collector, String secTitle,
            String title, String value, String kw, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(11), dp(6), dp(11));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(theme.textPrimary);
        t.setTextSize(14.5f);

        TextView vTv = new TextView(this);
        vTv.setText(value);
        vTv.setTextColor(theme.textSecondary);
        vTv.setTextSize(12f);
        vTv.setPadding(0, dp(2), 0, 0);

        col.addView(t);
        col.addView(vTv);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView arrow = new ImageView(this);
        arrow.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHEVRON, theme.primaryAccent));
        row.addView(arrow, new LinearLayout.LayoutParams(dp(16), dp(16)));

        HerMotion.touch(row);
        row.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            onClick.onClick(v);
        });
        addCustom(card, collector, secTitle, title, value + " " + kw, row);
    }

    private void addSlider(LinearLayout card, List<SearchEntry> collector, String secTitle,
            String title, int min, int max, int initial, String suffix, String kw, IntConsumer onChange) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(2), dp(9), dp(2), dp(9));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextColor(theme.textPrimary);
        tTv.setTextSize(14f);
        hdr.addView(tTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView vTv = new TextView(this);
        vTv.setText(initial + suffix);
        vTv.setTextColor(theme.primaryAccent);
        vTv.setTextSize(12.5f);
        vTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        vTv.setPadding(dp(8), dp(2), dp(8), dp(2));
        vTv.setBackground(HerMaxShapes.squircleCard(theme.primaryContainer, 0, dp(10)));
        hdr.addView(vTv);
        wrap.addView(hdr);

        SeekBar sb = new SeekBar(this);
        int span = Math.max(1, max - min);
        sb.setMax(span);
        sb.setProgress(Math.max(0, Math.min(span, initial - min)));
        tintSeekBar(sb, theme.primaryAccent);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            int val = initial;
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                val = min + progress;
                vTv.setText(val + suffix);
            }
            @Override public void onStopTrackingTouch(SeekBar s) {
                HerMotion.hapticTick(s);
                onChange.accept(val);
                refreshRestartBar();
            }
        });
        wrap.addView(sb);
        addCustom(card, collector, secTitle, title, kw, wrap);
    }

    private View makeChoiceRow(String label, String[] titles, String[] values, String activeVal, StringConsumer onSelect) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, dp(8), 0, dp(6));

        TextView lTv = new TextView(this);
        lTv.setText(label);
        lTv.setTextColor(theme.textSecondary);
        lTv.setTextSize(12.5f);
        lTv.setPadding(0, 0, 0, dp(8));
        wrap.addView(lTv);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        final TextView[] chips = new TextView[titles.length];
        for (int i = 0; i < titles.length; i++) {
            final int idx = i;
            boolean sel = values[i].equals(activeVal);
            TextView tv = new TextView(this);
            tv.setText(titles[i]);
            tv.setTextSize(13f);
            tv.setTextColor(sel ? theme.onPrimaryAccent : theme.textPrimary);
            tv.setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
            tv.setPadding(dp(14), dp(8), dp(14), dp(8));
            tv.setBackground(HerMaxShapes.rippleSquircle(
                    sel ? theme.primaryAccent : theme.surfaceElevated,
                    theme.secondarySoft,
                    0, dp(16)));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(8);
            chips[i] = tv;
            HerMotion.touch(tv);
            tv.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                for (int k = 0; k < chips.length; k++) {
                    boolean active = (k == idx);
                    chips[k].setTextColor(active ? theme.onPrimaryAccent : theme.textPrimary);
                    chips[k].setBackground(HerMaxShapes.rippleSquircle(
                            active ? theme.primaryAccent : theme.surfaceElevated,
                            theme.secondarySoft,
                            0, dp(16)));
                }
                onSelect.accept(values[idx]);
                refreshRestartBar();
            });
            row.addView(tv, clp);
        }
        hsv.addView(row);
        wrap.addView(hsv);
        return wrap;
    }

    private FrameLayout makeEmblemCircle(int iconType, int fg, int bg) {
        FrameLayout emblem = new FrameLayout(this);
        emblem.setBackground(new HerMaxShapes.SoftEmblemDrawable(bg, theme.strokeSubtle, false));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, fg));
        emblem.addView(iv, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        return emblem;
    }

    private FrameLayout makeCircleIconBtn(int iconType, int color, int bgCol, View.OnClickListener onClick) {
        FrameLayout fl = new FrameLayout(this);
        int sz = dp(40);
        fl.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        fl.setBackground(HerMaxShapes.rippleSquircle(bgCol, theme.primaryContainer, cardStroke(), dp(14)));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, color));
        fl.addView(iv, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        HerMotion.touch(fl);
        fl.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            onClick.onClick(v);
        });
        return fl;
    }

    private TextView makeActionChip(String text, boolean primary, View.OnClickListener onClick) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(13.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(primary ? theme.onPrimaryAccent : theme.textPrimary);
        tv.setPadding(dp(14), dp(11), dp(14), dp(11));
        tv.setBackground(HerMaxShapes.rippleSquircle(
                primary ? theme.primaryAccent : theme.surfaceElevated,
                theme.primaryContainer, primary ? 0 : theme.strokeSubtle, dp(14)));
        HerMotion.touch(tv);
        tv.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            onClick.onClick(v);
        });
        return tv;
    }

    private TextView makeMiniBtn(String text, boolean enabled, View.OnClickListener onClick) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12.5f);
        tv.setTextColor(enabled ? theme.primaryAccent : theme.textSecondary);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(dp(11), dp(6), dp(11), dp(6));
        tv.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceCard, theme.primaryContainer, 0, dp(12)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(5);
        tv.setLayoutParams(lp);
        tv.setEnabled(enabled);
        if (enabled) {
            tv.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                onClick.onClick(v);
            });
        }
        return tv;
    }

    private FrameLayout makeMiniIconBtn(int iconType, boolean enabled, View.OnClickListener onClick) {
        FrameLayout fl = new FrameLayout(this);
        int sz = dp(32);
        fl.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceCard, theme.primaryContainer, 0, dp(10)));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, enabled ? theme.primaryAccent : theme.textSecondary));
        fl.addView(iv, new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
        lp.leftMargin = dp(5);
        fl.setLayoutParams(lp);
        fl.setEnabled(enabled);
        if (enabled) {
            fl.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                onClick.onClick(v);
            });
        }
        return fl;
    }

    private FrameLayout buildFloatingRestartBar() {
        FrameLayout fl = new FrameLayout(this);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(dp(16), dp(11), dp(12), dp(11));
        fl.setBackground(HerMaxShapes.herStoreHeroDrawable(
                this, theme.surfaceCard, theme.primaryAccent, theme.secondarySoft, theme.strokeSubtle, dp(20)));
        fl.setElevation(dp(8));

        TextView msg = new TextView(this);
        msg.setText("Есть изменения — нужен перезапуск");
        msg.setTextColor(theme.textPrimary);
        msg.setTextSize(13f);
        msg.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        inner.addView(msg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inner.addView(makeHeroPill("Перезапуск", true, v -> restartAppNow()));
        fl.addView(inner);
        return fl;
    }

    private void refreshRestartBar() {
        if (restartBar == null) return;
        boolean show = HerTokConfig.hasPendingRestart();
        if (show && restartBar.getVisibility() != View.VISIBLE) {
            restartBar.setVisibility(View.VISIBLE);
            HerMotion.rise(restartBar);
        } else if (!show) {
            restartBar.setVisibility(View.GONE);
        }
    }

    private void publishStyle() {
        HerMotion.hapticTick(rootShell);
        HerTokBadges.publishOwnStyleAsync((ok, msg, resolvedUid) -> {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            restyleKeepingScroll();
        });
    }

    private void restartAppNow() {
        try {
            HerTokConfig.clearPendingRestart();
            Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(launch);
            }
            finishAffinity();
            Runtime.getRuntime().exit(0);
        } catch (Throwable ignored) {
            finish();
        }
    }

    private void applyWindowColors() {
        try {
            Window w = getWindow();
            if (w != null) {
                w.setStatusBarColor(theme.bgCanvas);
                w.setNavigationBarColor(theme.bgCanvas);
                if (Build.VERSION.SDK_INT >= 23) {
                    View decor = w.getDecorView();
                    int flags = decor.getSystemUiVisibility();
                    if (!theme.isDark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    decor.setSystemUiVisibility(flags);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void applyFontPreview(TextView tv, String fontKey) {
        if ("bold".equals(fontKey)) tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        else if ("serif".equals(fontKey)) tv.setTypeface(Typeface.SERIF, Typeface.BOLD);
        else if ("mono".equals(fontKey)) tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        else if ("soft".equals(fontKey)) tv.setTypeface(Typeface.create("sans-serif-light", Typeface.BOLD));
        else tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
    }

    private void tintSeekBar(SeekBar sb, int color) {
        try {
            if (sb.getProgressDrawable() != null) sb.getProgressDrawable().setColorFilter(color, PorterDuff.Mode.SRC_IN);
            if (sb.getThumb() != null) sb.getThumb().setColorFilter(color, PorterDuff.Mode.SRC_IN);
        } catch (Throwable ignored) {
        }
    }

    private int countActiveFeedFilters() {
        int n = 0;
        if (HerTokConfig.isAdBlockEnabled()) n++;
        if (HerTokConfig.isHideLive()) n++;
        if (HerTokConfig.isHidePhotos()) n++;
        if (HerTokConfig.isHideStories()) n++;
        if (HerTokConfig.isHideReposts()) n++;
        if (HerTokConfig.isAntiRepeat()) n++;
        if (HerTokConfig.getMinDurationSec() > 0 || HerTokConfig.getMaxDurationSec() > 0) n++;
        if (HerTokConfig.getMinLikes() > 0) n++;
        if (!HerTokConfig.getBlacklistRaw().isEmpty()) n++;
        return n;
    }

    private static String sectionTitle(String sec) {
        if (SEC_PROFILE.equals(sec)) return "Профиль и значки";
        if (SEC_THEME.equals(sec)) return "Темы и палитра";
        if (SEC_DOCK.equals(sec)) return "Панель и редактор";
        if (SEC_FEED.equals(sec)) return "Лента и фильтры";
        if (SEC_PLAYER.equals(sec)) return "Плеер и загрузки";
        if (SEC_STREAKS.equals(sec)) return "Огоньки и приватность";
        if (SEC_SYSTEM.equals(sec)) return "Регион и система";
        return "HerTok Studio";
    }

    private List<String[]> parseHiddenRules() {
        List<String[]> out = new ArrayList<>();
        try {
            String raw = HerTokConfig.getHiddenViewsJson();
            if (raw == null || raw.trim().isEmpty()) return out;
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String k = o.optString("k", "");
                String l = o.optString("l", k);
                if (!k.isEmpty()) out.add(new String[]{k, l});
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private List<String> parseDockOrderList(String raw) {
        List<String> defaults = Arrays.asList("home", "friends", "create", "inbox", "profile");
        List<String> out = new ArrayList<>();
        if (raw != null && !raw.trim().isEmpty()) {
            for (String s : raw.split(",")) {
                String t = s.trim();
                if (!t.isEmpty() && defaults.contains(t) && !out.contains(t)) out.add(t);
            }
        }
        for (String d : defaults) {
            if (!out.contains(d)) out.add(d);
        }
        return out;
    }

    private void swapOrderAndSave(List<String> list, int a, int b) {
        if (a < 0 || b < 0 || a >= list.size() || b >= list.size()) return;
        String tmp = list.get(a);
        list.set(a, list.get(b));
        list.set(b, tmp);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(list.get(i));
        }
        HerTokConfig.setString(HerTokConfig.KEY_DOCK_ORDER, sb.toString());
        refreshRestartBar();
        restyleKeepingScroll();
    }

    private static String dockTabLabel(String key) {
        if ("home".equals(key)) return "Главная";
        if ("friends".equals(key)) return "Друзья";
        if ("create".equals(key)) return "Создать (+)";
        if ("inbox".equals(key)) return "Входящие";
        if ("profile".equals(key)) return "Профиль";
        return key;
    }

    /** Strips private-use / missing glyph boxes (e.g. U+E000..U+F8FF, U+FFFD, format chars) from display names. */
    private static String cleanDisplayText(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); ) {
            int cp = raw.codePointAt(i);
            i += Character.charCount(cp);
            int type = Character.getType(cp);
            if (cp == 0xFFFD || cp == 0xFFFC
                    || type == Character.PRIVATE_USE
                    || type == Character.SURROGATE
                    || type == Character.UNASSIGNED
                    || type == Character.OTHER_SYMBOL) {
                continue;
            }
            sb.appendCodePoint(cp);
        }
        return sb.toString().trim();
    }

    private static String formatCountRu(int n, String one, String few, String many) {
        int m100 = Math.abs(n) % 100;
        int m10 = m100 % 10;
        if (m100 >= 11 && m100 <= 14) return n + " " + many;
        if (m10 == 1) return n + " " + one;
        if (m10 >= 2 && m10 <= 4) return n + " " + few;
        return n + " " + many;
    }

    private static String formatCustomColor(int rgb, String defLabel) {
        return rgb == 0 ? defLabel : String.format(Locale.US, "#%06X", rgb & 0xFFFFFF);
    }

    private static int parseHexSafe(String hex, int def) {
        if (hex == null || hex.trim().isEmpty()) return def;
        try {
            String s = hex.trim();
            if (!s.startsWith("#")) s = "#" + s;
            return Color.parseColor(s);
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static int parseIntSafe(String raw, int def) {
        if (raw == null || raw.trim().isEmpty()) return def;
        try {
            return Integer.parseInt(raw.trim());
        } catch (Throwable ignored) {
            return def;
        }
    }

    private int dp(float v) {
        return HerMaxShapes.dp(this, v);
    }

    private interface IntConsumer {
        void accept(int val);
    }

    private interface StringConsumer {
        void accept(String val);
    }
}
