/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.AlertDialog;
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
 * HerTok Studio — двухуровневый центр управления в стиле Material You 3 / HerMax.
 * Чистый главный хаб из 7 понятных разделов, плавные переходы Shared-Axis,
 * пошаговый интерактивный тутор, быстрый поиск и обновление темы без потери скролла.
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
        super.onCreate(savedInstanceState);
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

    // ---- Shell Chrome ----

    private void buildShell() {
        theme = HerTokTheme.resolve(this);
        applyWindowColors();

        int prevY = mainScroll != null ? mainScroll.getScrollY() : savedScrollY;

        rootShell = new FrameLayout(this);
        rootShell.setBackgroundColor(theme.bgCanvas);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);

        // Top App Bar
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(16), dp(14), dp(16), dp(8));

        backBtn = makeCircleIconBtn(HerMaxShapes.GlyphDrawable.ICON_BACK, theme.primaryAccent, v -> onBackPressed());
        topBar.addView(backBtn);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMargins(dp(12), 0, dp(8), 0);

        headerTitle = new TextView(this);
        headerTitle.setTextColor(theme.textPrimary);
        headerTitle.setTextSize(19.5f);
        headerTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        headerTitle.setSingleLine(true);
        headerTitle.setEllipsize(TextUtils.TruncateAt.END);

        headerSub = new TextView(this);
        headerSub.setTextColor(theme.textSecondary);
        headerSub.setTextSize(12f);
        headerSub.setSingleLine(true);

        titleCol.addView(headerTitle);
        titleCol.addView(headerSub);
        topBar.addView(titleCol, tlp);

        // Quick Guide (?) button
        FrameLayout guideBtn = makePillButton("Гайд", HerMaxShapes.GlyphDrawable.ICON_SPARK, v -> openTutorial(0));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.rightMargin = dp(6);
        topBar.addView(guideBtn, glp);

        // Quick Promo Redeem button
        FrameLayout codeBtn = makePillButton("Код", HerMaxShapes.GlyphDrawable.ICON_BADGE, v ->
                HerTokBadges.showRedeemCodeDialogPrefilled(this, "", () -> renderStageImmediate(false)));
        topBar.addView(codeBtn);
        outer.addView(topBar);

        // Search Bar
        searchWrap = new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setPadding(dp(14), dp(6), dp(12), dp(6));
        searchWrap.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, dp(20)));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMargins(dp(16), dp(2), dp(16), dp(10));

        ImageView searchIcon = new ImageView(this);
        searchIcon.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                HerMaxShapes.GlyphDrawable.ICON_SEARCH, theme.textSecondary));
        searchWrap.addView(searchIcon, new LinearLayout.LayoutParams(dp(18), dp(18)));

        searchInput = new EditText(this);
        searchInput.setHint("Найти: стекло, 120 Гц, огонёк, значки...");
        searchInput.setHintTextColor(theme.textSecondary);
        searchInput.setTextColor(theme.textPrimary);
        searchInput.setTextSize(14f);
        searchInput.setBackground(null);
        searchInput.setSingleLine(true);
        searchInput.setPadding(dp(10), dp(4), dp(8), dp(4));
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

        TextView clearBtn = new TextView(this);
        clearBtn.setText("✕");
        clearBtn.setTextColor(theme.textSecondary);
        clearBtn.setTextSize(15f);
        clearBtn.setPadding(dp(8), dp(4), dp(6), dp(4));
        clearBtn.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            searchInput.setText("");
        });
        searchWrap.addView(clearBtn);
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

        // Floating Restart Bar
        restartBar = buildFloatingRestartBar();
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        rlp.setMargins(dp(16), dp(8), dp(16), dp(14));
        rootShell.addView(restartBar, rlp);

        setContentView(rootShell);
        renderStageImmediate(false);
        refreshRestartBar();
        if (prevY > 0) {
            final int targetY = prevY;
            mainScroll.post(() -> mainScroll.scrollTo(0, targetY));
        }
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
            updateHeaderText("Поиск по настройкам", "Найдено по запросу «" + searchQuery + "»");
            renderSearchResults(searchQuery);
            if (animateSearch) HerMotion.change(stageHost);
            return;
        }

        if (currentSection == null) {
            updateHeaderText("HerTok Studio",
                    "HerMax v" + HerTokUpdater.CURRENT_VERSION
                            + (HerTokConfig.isWeakPhoneMode() ? " · Эко режим" : " · По разделам"));
            renderHomeHub();
            HerMotion.staggerChildren(stageHost);
        } else {
            updateHeaderText(sectionTitle(currentSection), "HerTok Studio · Нажми ← для всех разделов");
            renderSectionDetail(currentSection);
            HerMotion.staggerChildren(stageHost);
        }
    }

    private void updateHeaderText(String title, String sub) {
        if (headerTitle != null) headerTitle.setText(title);
        if (headerSub != null) headerSub.setText(sub);
    }

    // ---- Level 1: Home Hub (Profile Card + Tour Banner + 7 Clean Section Cards) ----

    private void renderHomeHub() {
        // 1. Live Profile Summary Card
        stageHost.addView(buildProfileSummaryCard());

        // 2. Onboarding Tour Quick Card
        LinearLayout tourBanner = new LinearLayout(this);
        tourBanner.setOrientation(LinearLayout.HORIZONTAL);
        tourBanner.setGravity(Gravity.CENTER_VERTICAL);
        tourBanner.setPadding(dp(14), dp(12), dp(14), dp(12));
        tourBanner.setBackground(HerMaxShapes.rippleSquircle(
                theme.primaryContainer, theme.secondarySoft, theme.primaryAccent, dp(20)));
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tblp.bottomMargin = dp(12);

        FrameLayout tEmblem = makeEmblemCircle(HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.primaryAccent, theme.surfaceCard);
        tourBanner.addView(tEmblem, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout tText = new LinearLayout(this);
        tText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ttlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ttlp.leftMargin = dp(12);

        TextView tt = new TextView(this);
        tt.setText("Как здесь всё устроено? (Тутор за 30 сек)");
        tt.setTextColor(theme.textPrimary);
        tt.setTextSize(14f);
        tt.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

        TextView ts = new TextView(this);
        ts.setText("Понятный гайд по темам, стеклу, редактору экрана, значкам и огонькам");
        ts.setTextColor(theme.textSecondary);
        ts.setTextSize(12f);

        tText.addView(tt);
        tText.addView(ts);
        tourBanner.addView(tText, ttlp);

        TextView goTv = new TextView(this);
        goTv.setText("Старт ›");
        goTv.setTextColor(theme.primaryAccent);
        goTv.setTextSize(13.5f);
        goTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tourBanner.addView(goTv);

        tourBanner.setOnClickListener(v -> {
            HerMotion.touch(v);
            HerMotion.hapticTick(v);
            openTutorial(0);
        });
        stageHost.addView(tourBanner, tblp);

        // 3. Clean Hub Label
        TextView hubLbl = new TextView(this);
        hubLbl.setText("Разделы настроек");
        hubLbl.setTextColor(theme.textSecondary);
        hubLbl.setTextSize(13f);
        hubLbl.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        hubLbl.setPadding(dp(4), dp(2), 0, dp(8));
        stageHost.addView(hubLbl);

        // 4. Seven Clean Section Cards
        HerTokBadges.AccountSnapshot me = HerTokBadges.resolveCurrentAccount();
        String uidOrHandle = me != null && !me.uid.isEmpty() ? me.uid : HerTokConfig.getCurUid();
        List<HerTokBadges.BadgeItem> myBadges = HerTokBadges.getBadgeItemsForTarget(uidOrHandle);
        int badgeCnt = myBadges != null ? myBadges.size() : 0;

        addSectionHubCard(
                SEC_PROFILE,
                "Профиль и 32 значка",
                "Рамка аватара, шрифт и цвет ника, статус-вайб, промокод и все значки",
                HerMaxShapes.GlyphDrawable.ICON_BADGE,
                badgeCnt > 0 ? (badgeCnt + " значков") : "Стиль профиля");

        addSectionHubCard(
                SEC_THEME,
                "Темы, Свои цвета и Стекло",
                "Тотальное стекло, 7 палитр, выбор RGB-цвета для всего, масштаб и ночной экран",
                HerMaxShapes.GlyphDrawable.ICON_PALETTE,
                HerTokConfig.isTotalGlass() ? "Стекло ВКЛ" : theme.name);

        int hiddenCount = parseHiddenRules().size();
        addSectionHubCard(
                SEC_DOCK,
                "Нижняя панель и Редактор",
                "Скрытие и порядок вкладок внизу + режим удаления лишних кнопок с экрана",
                HerMaxShapes.GlyphDrawable.ICON_EDIT,
                hiddenCount > 0 ? ("Скрыто: " + hiddenCount) : HerTokConfig.getDesignMode().toUpperCase(Locale.ROOT));

        int feedAct = countActiveFeedFilters();
        addSectionHubCard(
                SEC_FEED,
                "Лента и Умные фильтры",
                "Убрать рекламу, LIVE и репосты, анти-повтор, длина видео, мин. лайки, стоп-слова",
                HerMaxShapes.GlyphDrawable.ICON_SPARK,
                feedAct + " активных");

        addSectionHubCard(
                SEC_PLAYER,
                "Плеер, Свайпы и Загрузки",
                "Яркость и громкость свайпами, 120 Гц, MP4/MP3/слайды без знака, X-Ray и история",
                HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                HerTokConfig.isLockHighHz() ? "120 Гц · Без знака" : "Медиа и Плеер");

        int stCnt = HerTokStreaks.getTrackedStreaks().size();
        int planCnt = HerTokStreaks.getThreeDayPlans().size();
        addSectionHubCard(
                SEC_STREAKS,
                "Огоньки и Невидимка",
                "Автопродление серий, «Авто 3 дня» для друзей без огонька и архив удалённых ЛС",
                HerMaxShapes.GlyphDrawable.ICON_FIRE,
                "🔥 " + stCnt + (planCnt > 0 ? (" · План " + planCnt) : ""));

        addSectionHubCard(
                SEC_SYSTEM,
                "Регион, Батарея и Система",
                "Смена страны/SIM, режим слабого телефона, обновления, бэкап JSON и флаги",
                HerMaxShapes.GlyphDrawable.ICON_GLOBE,
                HerTokConfig.isWeakPhoneMode() ? "Эко ВКЛ" : HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT));
    }

    private void addSectionHubCard(String secId, String title, String desc, int iconType, String pillText) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceCard, theme.secondarySoft, theme.strokeSubtle, dp(22)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);

        FrameLayout emblem = makeEmblemCircle(iconType, theme.primaryAccent, theme.primaryContainer);
        card.addView(emblem, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = dp(13);
        mlp.rightMargin = dp(8);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextColor(theme.textPrimary);
        tTv.setTextSize(15.5f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        topRow.addView(tTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView pill = new TextView(this);
        pill.setText(pillText);
        pill.setTextColor(theme.primaryAccent);
        pill.setTextSize(11f);
        pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pill.setPadding(dp(8), dp(3), dp(8), dp(3));
        pill.setBackground(HerMaxShapes.squircleCard(theme.primaryContainer, 0, dp(10)));
        topRow.addView(pill);

        TextView dTv = new TextView(this);
        dTv.setText(desc);
        dTv.setTextColor(theme.textSecondary);
        dTv.setTextSize(12.5f);
        dTv.setPadding(0, dp(3), 0, 0);

        mid.addView(topRow);
        mid.addView(dTv);
        card.addView(mid, mlp);

        TextView chev = new TextView(this);
        chev.setText("›");
        chev.setTextColor(theme.primaryAccent);
        chev.setTextSize(22f);
        card.addView(chev);

        HerMotion.touch(card);
        card.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            navigateToSection(secId);
        });
        stageHost.addView(card, lp);
    }

    // ---- Live Profile Preview Card ----

    private LinearLayout buildProfileSummaryCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.strokeSubtle, dp(22)));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(10);
        card.setLayoutParams(clp);

        HerTokBadges.AccountSnapshot me = HerTokBadges.resolveCurrentAccount();
        String uid = me != null && !me.uid.isEmpty() ? me.uid : HerTokConfig.getCurUid();
        String handle = me != null && !me.handle.isEmpty() ? me.handle : HerTokConfig.getCurHandle();
        String nick = me != null && !me.nickname.isEmpty() ? me.nickname : HerTokConfig.getCurNick();
        if (nick == null || nick.isEmpty()) nick = handle.isEmpty() ? "Мой профиль HerTok" : "@" + handle;
        String handleLabel = handle.isEmpty() ? (uid.isEmpty() ? "Открой профиль TikTok" : "ID " + uid) : ("@" + handle);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout avWrap = new FrameLayout(this);
        int avSize = dp(56);
        FrameLayout avInner = new FrameLayout(this);
        GradientDrawable avBg = new GradientDrawable();
        avBg.setShape(GradientDrawable.OVAL);
        avBg.setColor(theme.primaryContainer);
        avInner.setBackground(avBg);

        TextView avLetter = new TextView(this);
        String firstChar = nick.trim().isEmpty() ? "H" : nick.trim().substring(0, 1).toUpperCase(Locale.ROOT);
        avLetter.setText(firstChar);
        avLetter.setTextSize(21f);
        avLetter.setTextColor(theme.primaryAccent);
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
        ilp.leftMargin = dp(12);

        TextView nameTv = new TextView(this);
        nameTv.setText(nick);
        nameTv.setTextSize(16.5f);
        applyFontPreview(nameTv, HerTokConfig.getProfNickFont());
        nameTv.setTextColor(parseHexSafe(HerTokConfig.getProfNickColor(), theme.textPrimary));
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        infoCol.addView(nameTv);

        TextView subTv = new TextView(this);
        String vibe = HerTokConfig.getProfVibe();
        subTv.setText(vibe.isEmpty() ? handleLabel : (handleLabel + " · «" + vibe + "»"));
        subTv.setTextColor(theme.textSecondary);
        subTv.setTextSize(12f);
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        infoCol.addView(subTv);

        List<HerTokBadges.BadgeItem> owned = HerTokBadges.getBadgeItemsForTarget(uid.isEmpty() ? handle : uid);
        if ((owned == null || owned.isEmpty()) && !handle.isEmpty()) {
            owned = HerTokBadges.getBadgeItemsForTarget(handle);
        }
        LinearLayout badgesStrip = new LinearLayout(this);
        badgesStrip.setOrientation(LinearLayout.HORIZONTAL);
        badgesStrip.setGravity(Gravity.CENTER_VERTICAL);
        badgesStrip.setPadding(0, dp(5), 0, 0);

        if (owned != null && !owned.isEmpty()) {
            int max = Math.min(owned.size(), 9);
            final String fUid = uid.isEmpty() ? handle : uid;
            final String fNick = nick;
            for (int i = 0; i < max; i++) {
                HerTokBadges.BadgeItem b = owned.get(i);
                ImageView iv = new ImageView(this);
                int bSz = dp(21);
                iv.setImageDrawable(HerTokBadges.createPreviewDrawable(b.index, b.colorHex, bSz));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(bSz, bSz);
                blp.rightMargin = dp(5);
                iv.setOnClickListener(v -> {
                    HerMotion.touch(v);
                    HerTokBadges.showHolderDialog(this, fUid, fNick, b.index);
                });
                badgesStrip.addView(iv, blp);
            }
        } else {
            TextView noBadges = new TextView(this);
            noBadges.setText("Нет активных значков · введи промокод или настрой стиль");
            noBadges.setTextColor(theme.textSecondary);
            noBadges.setTextSize(11.5f);
            badgesStrip.addView(noBadges);
        }
        infoCol.addView(badgesStrip);
        topRow.addView(infoCol, ilp);
        card.addView(topRow);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(10), 0, 0);

        TextView pubBtn = makeActionChip("Опубликовать стиль в облако", true, v -> publishStyle());
        LinearLayout.LayoutParams alp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        alp1.rightMargin = dp(8);
        actions.addView(pubBtn, alp1);

        TextView syncBtn = makeActionChip("Обновить", false, v -> {
            Toast.makeText(this, "Синхронизация с облаком...", Toast.LENGTH_SHORT).show();
            HerTokBadges.syncFromCloudAsync(true, (ok, msg, list) -> {
                renderStageImmediate(false);
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            });
        });
        actions.addView(syncBtn);
        card.addView(actions);
        return card;
    }

    // ---- Level 2: Section Detail Renderer & Grouped Sub-Cards ----

    private void renderSectionDetail(String sec) {
        if (SEC_PROFILE.equals(sec)) {
            stageHost.addView(buildGuideCard("Профиль и Значки",
                    "Здесь настраивается твой внешний вид, который увидят все остальные пользователи HerTok: рамка аватара, шрифт/цвет ника, подпись-вайб и значки. После настройки нажми «Опубликовать стиль в облако»."));
            stageHost.addView(buildProfileSummaryCard());
            renderSubCards(buildProfileGroups(null));
        } else if (SEC_THEME.equals(sec)) {
            stageHost.addView(buildGuideCard("Темы, Свои цвета и Тотальное стекло",
                    "Включи «Сделать всё стеклянным» для полупрозрачного интерфейса или перекрась любой элемент в свой RGB/HEX-цвет. Масштаб интерфейса подстраивает размер всех карточек и иконок."));
            renderSubCards(buildThemeGroups(null));
        } else if (SEC_DOCK.equals(sec)) {
            stageHost.addView(buildGuideCard("Нижняя панель и Редактор экрана",
                    "Убери ненужные вкладки снизу и поменяй их порядок. А чтобы удалить любую лишнюю кнопку прямо на видео TikTok — нажми «Войти в режим редактирования экрана» и тапни по ней!"));
            renderSubCards(buildDockGroups(null));
        } else if (SEC_FEED.equals(sec)) {
            stageHost.addView(buildGuideCard("Умные фильтры ленты",
                    "Настрой ленту под себя: вырезай рекламу, прямые эфиры, фото-слайды, слишком короткие или непопулярные ролики и скрывай уже просмотренные видео."));
            renderSubCards(buildFeedGroups(null));
        } else if (SEC_PLAYER.equals(sec)) {
            stageHost.addView(buildGuideCard("Плеер, Свайпы и Загрузки",
                    "Свайпай по левому/правовому краю видео для яркости и громкости. Используй плавающую кнопку ✦ на видео, чтобы скачать ролик без знака, вытащить MP3, сохранить все слайды или открыть X-Ray."));
            renderSubCards(buildPlayerGroups(null));
        } else if (SEC_STREAKS.equals(sec)) {
            stageHost.addView(buildGuideCard("Огоньки (Streaks) и Режим призрака",
                    "Включи автопродление, чтобы не потерять текущие серии. В «Авто 3 дня» выбери друга даже БЕЗ огонька — HerTok сам отправит ему сообщение раз в день на протяжении 3 дней, пока огонёк не появится!"));
            renderSubCards(buildStreaksGroups(null));
        } else if (SEC_SYSTEM.equals(sec)) {
            stageHost.addView(buildGuideCard("Система, Оптимизация и Регион",
                    "На недорогих телефонах включи «Оптимизацию под слабые телефоны» — тяжёлые эффекты отключатся для плавной работы и экономии заряда. Здесь же проверяются обновления и делается резервная копия JSON."));
            renderSubCards(buildSystemGroups(null));
        }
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
        LinearLayout card = makeGroupCard("Результаты поиска", "Настройки по запросу «" + query + "»");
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
            empty.setText("Ничего не нашлось по запросу «" + query + "».\nПопробуй: стекло, значки, огонёк, свайпы, 120 Гц, регион.");
            empty.setTextColor(theme.textSecondary);
            empty.setTextSize(14f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(28), dp(16), dp(28));
            stageHost.addView(empty);
        } else {
            stageHost.addView(card);
        }
    }

    // ---- Grouped Builders (Reusable for Both Detail Page & Global Search) ----

    private List<LinearLayout> buildProfileGroups(List<SearchEntry> collector) {
        List<LinearLayout> cards = new ArrayList<>();

        LinearLayout styleCard = makeGroupCard("Внешний вид в HerTok", "Стиль ника, рамка аватара и подпись");
        addSwitch(styleCard, collector, "Профиль", "Показывать значки и стили у пользователей",
                "Отображать значки, рамки и цвета ников других пользователей в ленте, профиле и комментах",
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
                "вайб статус подпись", v -> showTextPrompt("Статус-вайб", "Например: listening to music 🎧",
                        HerTokConfig.getProfVibe(), val -> {
                            HerTokConfig.setString(HerTokConfig.KEY_PROF_VIBE, val);
                            restyleKeepingScroll();
                        }));
        cards.add(styleCard);

        LinearLayout badgesCard = makeGroupCard("Значки и Активация", "Промокоды, ссылки и каталог 32 значков");
        addAction(badgesCard, collector, "Профиль", "Активировать промокод или ссылку",
                "Введи код вида ABCD_123FHG456 или ссылку от админа (@dlz10)",
                "промокод ссылка значок саппортер", v ->
                        HerTokBadges.showRedeemCodeDialogPrefilled(this, "", this::restyleKeepingScroll));
        addDivider(badgesCard);

        LinearLayout catalogBox = new LinearLayout(this);
        catalogBox.setOrientation(LinearLayout.VERTICAL);
        catalogBox.setPadding(0, dp(8), 0, dp(2));
        TextView toggleCatalog = makeActionChip(
                (badgeCatalogExpanded ? "Свернуть" : "Открыть") + " каталог всех 32 значков (нажми на любой для описания)",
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
                bRow.setPadding(dp(10), dp(8), dp(10), dp(8));
                boolean owned = (myMask & item.bit) != 0L;
                bRow.setBackground(HerMaxShapes.rippleSquircle(
                        owned ? theme.primaryContainer : theme.surfaceElevated,
                        theme.secondarySoft,
                        owned ? theme.primaryAccent : theme.strokeSubtle, dp(14)));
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
                bt.setText(item.title + (owned ? " · твой ✓" : ""));
                bt.setTextColor(theme.textPrimary);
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

        LinearLayout glassCard = makeGroupCard("Стеклянный интерфейс", "Полупрозрачные карточки, меню и размытие");
        addSwitch(glassCard, collector, "Темы", "Сделать всё стеклянным (Total Glass)",
                "Превращает карточки Студии, комменты, меню «Поделиться» и окна TikTok в полупрозрачное стекло",
                HerTokConfig.KEY_TOTAL_GLASS, HerTokConfig.isTotalGlass(),
                "стекло total glass прозрачность", this::restyleKeepingScroll);
        addDivider(glassCard);
        addSwitch(glassCard, collector, "Темы", "Живое размытие панели (LiveGlass)",
                "Размывает видео прямо позади нижней панели (выключается в режиме слабого телефона)",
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
        addSlider(glassCard, collector, "Темы", "Радиус скругления углов", 8, 36,
                HerTokConfig.getGlassRadiusDp(), " dp", "радиус скругление углы",
                val -> HerTokConfig.setInt(HerTokConfig.KEY_GLASS_RADIUS, val));
        cards.add(glassCard);

        LinearLayout paletteCard = makeGroupCard("Палитра и Свои RGB-цвета", "Готовые темы Monet или полная перекраска");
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
        addCustom(paletteCard, collector, "Темы", "Пресет палитры", "палитра тема цвет violet ocean coral mint gold",
                makeChoiceRow("Готовая палитра Monet",
                        new String[]{"Violet", "Ocean", "Lavender", "Coral", "Mint", "Gold", "Mono"},
                        new String[]{"violet", "ocean", "lavender", "rose", "emerald", "amber", "mono"},
                        HerTokConfig.getThemePreset(),
                        val -> {
                            HerTokConfig.setString(HerTokConfig.KEY_THEME_PRESET, val);
                            HerTokConfig.setInt(HerTokConfig.KEY_CUSTOM_ACCENT_RGB, 0);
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

        LinearLayout comfortCard = makeGroupCard("Ночной режим, Масштаб и Тактильность", "Защита глаз и размер интерфейса");
        addSlider(comfortCard, collector, "Темы", "Масштаб интерфейса (UI Zoom)", 75, 130,
                HerTokConfig.getUiZoomPct(), "%", "масштаб zoom размер",
                val -> {
                    HerTokConfig.setInt(HerTokConfig.KEY_UI_ZOOM, val);
                    restyleKeepingScroll();
                });
        addDivider(comfortCard);
        addSwitch(comfortCard, collector, "Темы", "Тактильный отклик (Haptics)",
                "Приятная лёгкая вибрация при нажатиях и переключениях",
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

        LinearLayout editorCard = makeGroupCard("Визуальный редактор экрана", "Скрывай любые лишние кнопки прямо в TikTok");
        TextView enterEdit = makeActionChip("Войти в режим редактирования экрана", true, v ->
                HerFeedGestures.requestEditModeFromStudio(this));
        addCustom(editorCard, collector, "Редактор", "Войти в режим редактирования", "режим правки удалить скрыть элемент", enterEdit);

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
                row.setPadding(dp(10), dp(7), dp(10), dp(7));
                row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, dp(12)));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(5);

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
        addSwitch(dockCard, collector, "Панель", "Строка HerTok Studio в настройках TikTok",
                "Быстрый вход прямо из стандартных настроек аккаунта",
                HerTokConfig.KEY_STUDIO_ROW, HerTokConfig.isStudioRowEnabled(), "строка вход настройки", null);
        cards.add(dockCard);

        LinearLayout tabsCard = makeGroupCard("Вкладки и их порядок", "Скрывай ненужные и меняй местами");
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
            row.setPadding(dp(12), dp(7), dp(8), dp(7));
            row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, dp(12)));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(5);

            TextView name = new TextView(this);
            name.setText((idx + 1) + ". " + dockTabLabel(key));
            name.setTextColor(theme.textPrimary);
            name.setTextSize(13.5f);
            row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(makeMiniBtn("↑", idx > 0, v -> swapOrderAndSave(orderList, idx, idx - 1)));
            row.addView(makeMiniBtn("↓", idx < orderList.size() - 1, v -> swapOrderAndSave(orderList, idx, idx + 1)));
            orderBox.addView(row, rlp);
        }
        addCustom(tabsCard, collector, "Панель", "Порядок вкладок", "порядок вкладок переместить вверх вниз", orderBox);
        cards.add(tabsCard);
        return cards;
    }

    private List<LinearLayout> buildFeedGroups(List<SearchEntry> collector) {
        List<LinearLayout> cards = new ArrayList<>();

        LinearLayout blockCard = makeGroupCard("Что убирать из ленты", "Чистые рекомендации без мусора");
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
        addSwitch(lookCard, collector, "Лента", "Показывать точную дату публикации и флаг",
                "Нажми на дату под видео чтобы открыть X-Ray и быстрое меню",
                HerTokConfig.KEY_SHOW_DATES, HerTokConfig.isShowDates(), "дата страна флаг", null);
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

        LinearLayout toolsCard = makeGroupCard("История и Быстрая загрузка", "Просмотренные ролики, MP4, MP3 и слайды");
        addAction(toolsCard, collector, "Плеер", "История просмотров (" + HerTokHistory.count() + ")",
                "Найти недавно просмотренное видео и скачать его повторно",
                "история просмотров поиск", v -> showWatchHistoryDialog());
        addDivider(toolsCard);
        addAction(toolsCard, collector, "Плеер", "Недавние медиа и X-Ray (" + HerTokDownloader.getRecentMedia().size() + ")",
                "Скачать MP4 без вотермарки, звук MP3, все фото или посмотреть инфо",
                "скачать mp4 mp3 фото x-ray", v -> showRecentDownloadsDialog());
        cards.add(toolsCard);

        LinearLayout ctrlCard = makeGroupCard("Управление плеером и Жесты", "Свайпы яркости, ползунок, 120 Гц и скорости");
        addSwitch(ctrlCard, collector, "Плеер", "Жесты по краям экрана (Яркость / Громкость)",
                "Проведи вверх/вниз у левого края для яркости, у правого — для звука",
                HerTokConfig.KEY_EDGE_SWIPES, HerTokConfig.isEdgeSwipes(), "жесты яркость громкость свайпы", null);
        addDivider(ctrlCard);
        addSwitch(ctrlCard, collector, "Плеер", "Плавающая кнопка действий ✦ на видео",
                "Открывает меню: MP4, MP3, все фото, чистый кадр, X-Ray и правка UI",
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

        LinearLayout dlCard = makeGroupCard("Загрузки, Ссылки и Комментарии", "Без водяного знака и трекеров");
        addSwitch(dlCard, collector, "Загрузки", "Видео без водяного знака", "", HerTokConfig.KEY_WATERMARK_FREE, HerTokConfig.isWatermarkFree(), "водяной знак видео", null);
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Разблокировать скачивание закрытых видео", "", HerTokConfig.KEY_UNLOCK_DOWNLOADS, HerTokConfig.isUnlockDownloads(), "скачивание запрет", null);
        addDivider(dlCard);
        addSwitch(dlCard, collector, "Загрузки", "Фотопосты и коммент-фото без знака", "", HerTokConfig.KEY_REMOVE_PHOTO_WM, HerTokConfig.isRemovePhotoWm(), "фото без знака", null);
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
                "Показывает подсказку при заходе в TikTok, если огонёк вот-вот сгорит",
                HerTokConfig.KEY_STREAK_REMIND, HerTokConfig.isStreakRemind(), "напоминание огонёк", null);
        addDivider(streakCard);
        addAction(streakCard, collector, "Огоньки", "Текст авто-сообщения",
                "Сейчас отправляется: «" + HerTokConfig.getStreakMsg() + "»",
                "текст автосообщение огонь", v -> showTextPrompt("Текст для автопродления", "Например: 🔥",
                        HerTokConfig.getStreakMsg(), val -> {
                            HerTokConfig.setString(HerTokConfig.KEY_STREAK_MSG, val.isEmpty() ? "🔥" : val);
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

        TextView pickBtn = makeActionChip("Авто 3 дня: выбрать друга", false, v -> showPickStreakFriendDialog());
        btnRow.addView(pickBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addCustom(streakCard, collector, "Огоньки", "Выбрать друга без огонька (Авто 3 дня)",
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
                row.setPadding(dp(10), dp(8), dp(8), dp(8));
                row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, dp(14)));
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
                row.addView(makeMiniBtn("✕", true, v -> {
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
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, dp(14)));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(5);

                long left = s.hoursLeft();
                TextView tv = new TextView(this);
                tv.setText("🔥 " + s.count + " · " + HerTokStreaks.formatConvDisplay(s.convId)
                        + (left >= 0 ? (" · ~" + left + " ч") : ""));
                tv.setTextColor(theme.textPrimary);
                tv.setTextSize(13f);
                row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(makeMiniBtn("🔥", true, v ->
                        HerTokStreaks.sendDmNowAsync(s.convId, "", "", HerTokConfig.getStreakMsg(), (ok, msg) ->
                                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show())));
                sBox.addView(row, rlp);
            }
            addCustom(streakCard, collector, "Огоньки", "Отслеживаемые диалоги", "активные огоньки список", sBox);
        }
        cards.add(streakCard);

        LinearLayout ghostCard = makeGroupCard("Режим призрака и Анти-удаление", "Читай, смотри и сохраняй скрытно");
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
                "Текущий: " + HerTokConfig.flagEmoji(HerTokConfig.getRegionIso()) + " "
                        + HerTokConfig.localizedCountryName(HerTokConfig.getRegionIso(), HerTokConfig.getRegionIso())
                        + " (" + HerTokConfig.getRegionCarrier() + ")",
                HerTokConfig.KEY_REGION_ENABLED, HerTokConfig.isRegionEnabled(), "регион страна sim оператор", null);
        addDivider(regCard);
        addAction(regCard, collector, "Система", "Выбрать страну из списка",
                HerTokConfig.flagEmoji(HerTokConfig.getRegionIso()) + " "
                        + HerTokConfig.getRegionIso().toUpperCase(Locale.ROOT) + " · " + HerTokConfig.getRegionCarrier(),
                "страна выбор пресет", v -> showRegionPickerDialog());
        cards.add(regCard);

        LinearLayout perfCard = makeGroupCard("Производительность и Батарея", "Для слабых устройств и экономии заряда");
        addSwitch(perfCard, collector, "Система", "Оптимизация под слабые телефоны",
                "Отключает тяжёлые анимации, размытие стекла и волновой ползунок ради плавных 60 FPS",
                HerTokConfig.KEY_WEAK_PHONE, HerTokConfig.isWeakPhoneMode(),
                "слабый телефон оптимизация батарея лаги fps", this::restyleKeepingScroll);
        cards.add(perfCard);

        LinearLayout otaCard = makeGroupCard("Обновления и Резервная копия", "Версия " + HerTokUpdater.CURRENT_VERSION);
        addAction(otaCard, collector, "Система", "Проверить обновления HerTok",
                "Установлена v" + HerTokUpdater.CURRENT_VERSION + " · Нажми для проверки новой сборки",
                "обновление ota версия скачать", v -> checkUpdatesDialog());
        addDivider(otaCard);
        addAction(otaCard, collector, "Система", "Экспорт всех настроек (JSON в буфер)",
                "Удобно перенести свои цвета, вкладки и фильтры на другое устройство",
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

    // ---- Interactive Animated 5-Step Tutorial Modal ("Тутор") ----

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
        tutorCard.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.primaryAccent, dp(26)));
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
                    "Добро пожаловать в HerTok!",
                    "Свои цвета и Тотальное стекло",
                    "Редактор экрана и Нижняя панель",
                    "Профиль, Значки и Промокоды",
                    "Свайпы, X-Ray и Огоньки «3 дня»"
            };
            String[] bodies = {
                    "Все возможности разделены по 7 понятным разделам.\n\nСверху всегда есть поиск — просто введи нужное слово (например «стекло» или «120 Гц»), а если внизу появится кнопка «Рестарт», нажми её один раз для применения изменений.",
                    "Можешь перекрасить буквально всё: кнопки, фон, полосу прогресса видео и даже текст.\n\nВключи «Сделать всё стеклянным» и отрегулируй прозрачность ползунком.",
                    "Хочешь убрать мешающую иконку прямо с экрана видео или перестроить нижнюю панель?\n\nОткрой «Нижняя панель и Редактор» → «Войти в режим редактирования экрана» → нажми на любой лишний объект в TikTok!",
                    "Выбери рамку вокруг аватара, шрифт, цвет ника и статус-вайб. Нажми «Опубликовать в облако» — их увидят все пользователи HerTok.\n\nЗначки можно нажимать в профилях и комментах, а коды и ссылки вводятся кнопкой «Код».",
                    "• Проведи по левому краю видео — яркость, по правому — громкость.\n• Кнопка ✦ на видео качает MP4, MP3, все фото слайдшоу и показывает X-Ray.\n• В «Огоньках» выбери друга даже БЕЗ огонька и поставь «Авто 3 дня» — серия запустится сама!"
            };
            int[] icons = {
                    HerMaxShapes.GlyphDrawable.ICON_SPARK,
                    HerMaxShapes.GlyphDrawable.ICON_PALETTE,
                    HerMaxShapes.GlyphDrawable.ICON_EDIT,
                    HerMaxShapes.GlyphDrawable.ICON_BADGE,
                    HerMaxShapes.GlyphDrawable.ICON_FIRE
            };
            String[] jumpSecs = {null, SEC_THEME, SEC_DOCK, SEC_PROFILE, SEC_STREAKS};
            String[] jumpLabels = {null, "Открыть Темы и Стекло ›", "Открыть Редактор экрана ›", "Открыть Профиль и Значки ›", "Открыть Огоньки ›"};

            // Step Dots Row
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
                gd.setColor(active ? theme.primaryAccent : theme.strokeSubtle);
                dot.setBackground(gd);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(active ? dp(20) : dp(7), dp(7));
                dlp.leftMargin = dp(4);
                dotsRow.addView(dot, dlp);
            }
            tutorCard.addView(dotsRow);

            // Big Icon Illustration
            FrameLayout emblem = makeEmblemCircle(icons[tutorStep], theme.primaryAccent, theme.primaryContainer);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(64), dp(64));
            elp.gravity = Gravity.CENTER_HORIZONTAL;
            elp.topMargin = dp(16);
            elp.bottomMargin = dp(14);
            tutorCard.addView(emblem, elp);

            TextView tTv = new TextView(this);
            tTv.setText(titles[tutorStep]);
            tTv.setTextColor(theme.textPrimary);
            tTv.setTextSize(18.5f);
            tTv.setGravity(Gravity.CENTER);
            tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tutorCard.addView(tTv);

            TextView bTv = new TextView(this);
            bTv.setText(bodies[tutorStep]);
            bTv.setTextColor(theme.textSecondary);
            bTv.setTextSize(13.5f);
            bTv.setLineSpacing(0f, 1.25f);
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

            // Bottom Navigation Buttons
            LinearLayout navRow = new LinearLayout(this);
            navRow.setOrientation(LinearLayout.HORIZONTAL);
            navRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView leftBtn = makeActionChip(tutorStep == 0 ? "Пропустить" : "‹ Назад", false, v -> {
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

            TextView rightBtn = makeActionChip(tutorStep == 4 ? "Готово ✓" : "Дальше ›", true, v -> {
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

    // ---- Modal Dialogs (Color Picker, Badges Info, Friend Picker, History, Downloads, Recalled, Region, OTA) ----

    private void showSingleBadgeInfoDialog(HerTokBadges.BadgeItem item, boolean owned) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(20), dp(18), dp(20), dp(10));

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
        badgeCode.setText("ID: " + item.id + " · Статус: " + (owned ? "активен у тебя ✓" : "не выдан"));
        badgeCode.setTextSize(12f);
        badgeCode.setTextColor(theme.primaryAccent);
        box.addView(badgeCode);

        TextView desc = new TextView(this);
        desc.setText(item.description + "\n\nВыдаётся автором @dlz10 через ПК-панель или одноразовую ссылку-приглашение.");
        desc.setTextSize(13.5f);
        desc.setTextColor(theme.textSecondary);
        desc.setGravity(Gravity.CENTER);
        desc.setPadding(0, dp(10), 0, 0);
        box.addView(desc);

        themedAlertBuilder()
                .setView(box)
                .setPositiveButton("Понятно", null)
                .setNeutralButton("Ввести код", (d, w) ->
                        HerTokBadges.showRedeemCodeDialogPrefilled(this, "", this::restyleKeepingScroll))
                .show();
    }

    private void showColorPickerDialog(String title, int initialArgb, boolean allowReset, IntConsumer onPick) {
        int curColor = (initialArgb & 0xFFFFFF) | 0xFF000000;
        final int[] rgb = {Color.red(curColor), Color.green(curColor), Color.blue(curColor)};

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(8));

        LinearLayout previewRow = new LinearLayout(this);
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewRow.setGravity(Gravity.CENTER_VERTICAL);

        View swatch = new View(this);
        GradientDrawable swatchBg = new GradientDrawable();
        swatchBg.setShape(GradientDrawable.OVAL);
        swatchBg.setColor(curColor);
        swatchBg.setStroke(dp(2), theme.strokeSubtle);
        swatch.setBackground(swatchBg);
        previewRow.addView(swatch, new LinearLayout.LayoutParams(dp(42), dp(42)));

        EditText hexEt = new EditText(this);
        hexEt.setTextColor(theme.textPrimary);
        hexEt.setHintTextColor(theme.textSecondary);
        hexEt.setText(String.format(Locale.US, "#%06X", curColor & 0xFFFFFF));
        hexEt.setSingleLine(true);
        hexEt.setTextSize(15f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hlp.leftMargin = dp(12);
        previewRow.addView(hexEt, hlp);
        root.addView(previewRow);

        int[] palette = {
                0xFF9F7AEA, 0xFF38BDF8, 0xFFF472B6, 0xFF34D399, 0xFFFBBF24, 0xFFFF5C8A,
                0xFF6366F1, 0xFF22D3EE, 0xFFFB7185, 0xFFA3E635, 0xFF14131B, 0xFFF2F2F7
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
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(24), dp(24));
            dlp.rightMargin = dp(6);
            dot.setOnClickListener(v -> {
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
        int[] chTints = {0xFFEF4444, 0xFF10B981, 0xFF3B82F6};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView lbl = new TextView(this);
            lbl.setText(chLabels[i]);
            lbl.setTextColor(theme.textSecondary);
            lbl.setTextSize(12f);
            lbl.setPadding(0, dp(6), 0, 0);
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

        AlertDialog.Builder b = themedAlertBuilder()
                .setTitle(title)
                .setView(root)
                .setPositiveButton("Применить", (d, w) -> onPick.accept(Color.rgb(rgb[0], rgb[1], rgb[2])))
                .setNegativeButton("Отмена", null);
        if (allowReset) {
            b.setNeutralButton("Сбросить", (d, w) -> onPick.accept(0));
        }
        b.show();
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

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(16), dp(10), dp(16), dp(8));

        TextView hint = new TextView(this);
        hint.setText("Выбери любого друга (даже без огонька) — HerTok будет отправлять по 1 сообщению в день 3 дня подряд:");
        hint.setTextColor(theme.textSecondary);
        hint.setTextSize(12.5f);
        hint.setPadding(0, 0, 0, dp(8));
        wrap.addView(hint);

        AlertDialog[] holder = new AlertDialog[1];
        TextView manualBtn = makeActionChip("Ввести @username или UID вручную", true, v -> {
            if (holder[0] != null) holder[0].dismiss();
            showTextPrompt("Добавить друга для «Авто 3 дня»", "Например: @friend или числовой UID", "", val -> {
                if (!val.isEmpty()) {
                    HerTokStreaks.addManualThreeDayTarget(val);
                    Toast.makeText(this, "Добавлено в план 3 дня", Toast.LENGTH_SHORT).show();
                    restyleKeepingScroll();
                }
            });
        });
        wrap.addView(manualBtn);

        ScrollView sv = new ScrollView(this);
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(0, dp(10), 0, 0);

        if (sorted.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Диалоги ещё не прогружены. Открой вкладку «Входящие» в TikTok или введи @username вручную выше.");
            empty.setTextColor(theme.textSecondary);
            empty.setTextSize(13f);
            rows.addView(empty);
        } else {
            for (HerTokStreaks.FriendCandidate f : sorted) {
                TextView tv = new TextView(this);
                String tag = f.streakCount > 0 ? ("🔥 " + f.streakCount) : "без огонька";
                tv.setText(f.displayName + " · " + tag);
                tv.setTextColor(theme.textPrimary);
                tv.setTextSize(13.5f);
                tv.setPadding(dp(12), dp(10), dp(12), dp(10));
                tv.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceElevated, theme.secondarySoft, theme.strokeSubtle, dp(12)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(6);
                tv.setOnClickListener(v -> {
                    HerTokStreaks.addOrUpdateThreeDayPlan(f);
                    if (holder[0] != null) holder[0].dismiss();
                    Toast.makeText(this, "План «Авто 3 дня» добавлен: " + f.displayName, Toast.LENGTH_SHORT).show();
                    restyleKeepingScroll();
                });
                rows.addView(tv, lp);
            }
        }
        sv.addView(rows);
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(280)));

        holder[0] = themedAlertBuilder()
                .setTitle("Авто 3 дня — выбрать друга")
                .setView(wrap)
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void showWatchHistoryDialog() {
        List<HerTokHistory.Entry> items = HerTokHistory.getAll("");
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(16), dp(10), dp(16), dp(8));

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
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceElevated, theme.secondarySoft, theme.strokeSubtle, dp(12)));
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

        AlertDialog.Builder b = themedAlertBuilder()
                .setTitle("История просмотров (" + items.size() + ")")
                .setView(wrap)
                .setPositiveButton("Закрыть", null);
        if (!items.isEmpty()) {
            b.setNeutralButton("Очистить", (d, w) -> {
                HerTokHistory.clear();
                restyleKeepingScroll();
            });
        }
        b.show();
    }

    private void showRecentDownloadsDialog() {
        List<HerTokDownloader.CapturedMedia> recent = HerTokDownloader.getRecentMedia();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(16), dp(10), dp(16), dp(8));

        if (recent.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("Посмотри хотя бы одно видео в ленте, чтобы перехватить ссылки без водяного знака.");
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
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, dp(12)));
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

        themedAlertBuilder()
                .setTitle("Недавнее медиа (" + recent.size() + ")")
                .setView(wrap)
                .setPositiveButton("Закрыть", null)
                .show();
    }

    private void showRecalledArchiveDialog() {
        List<HerTokGhost.RecalledItem> items = HerTokGhost.getRecalledArchive();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(16), dp(10), dp(16), dp(8));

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
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, dp(12)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(6);
                list.addView(row, lp);
            }
            sv.addView(list);
            wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(300)));
        }

        AlertDialog.Builder b = themedAlertBuilder()
                .setTitle("Архив удалённых ЛС")
                .setView(wrap)
                .setPositiveButton("Закрыть", null);
        if (!items.isEmpty()) {
            b.setNeutralButton("Очистить", (d, w) -> {
                HerTokGhost.clearRecalledArchive();
                restyleKeepingScroll();
            });
        }
        b.show();
    }

    private void showRegionPickerDialog() {
        List<HerTokConfig.RegionPreset> presets = HerTokConfig.REGION_PRESETS;
        String[] labels = new String[presets.size()];
        for (int i = 0; i < presets.size(); i++) {
            HerTokConfig.RegionPreset p = presets.get(i);
            labels[i] = HerTokConfig.flagEmoji(p.iso) + " "
                    + HerTokConfig.localizedCountryName(p.iso, p.label) + " (" + p.carrierName + ")";
        }
        themedAlertBuilder()
                .setTitle("Выбор страны и оператора")
                .setItems(labels, (d, which) -> {
                    HerTokConfig.applyRegionPreset(presets.get(which).iso);
                    HerTokConfig.setBoolean(HerTokConfig.KEY_REGION_ENABLED, true);
                    restyleKeepingScroll();
                    refreshRestartBar();
                })
                .show();
    }

    private void checkUpdatesDialog() {
        Toast.makeText(this, "Проверяем обновления...", Toast.LENGTH_SHORT).show();
        HerTokUpdater.checkForUpdatesAsync(res -> {
            if (!res.ok) {
                Toast.makeText(this, res.error, Toast.LENGTH_LONG).show();
                return;
            }
            if (res.hasUpdate) {
                themedAlertBuilder()
                        .setTitle("Доступен HerTok v" + res.latestVersion)
                        .setMessage("Установлена: " + res.currentVersion + "\n\n"
                                + (res.notes.isEmpty() ? "Доступна новая сборка на HerStore / GitHub." : res.notes))
                        .setPositiveButton("Скачать обновление", (d, w) ->
                                HerTokUpdater.openDownloadUrl(this, res.downloadUrl))
                        .setNegativeButton("Позже", null)
                        .show();
            } else {
                themedAlertBuilder()
                        .setTitle("Версия актуальна")
                        .setMessage("У тебя последняя версия HerTok v" + res.currentVersion + ".")
                        .setPositiveButton("OK", null)
                        .show();
            }
        });
    }

    private void showTextPrompt(String title, String hint, String currentVal, StringConsumer onSave) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setText(currentVal == null ? "" : currentVal);
        et.setTextColor(theme.textPrimary);
        et.setHintTextColor(theme.textSecondary);
        et.setSelection(et.getText().length());

        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(12), dp(20), dp(4));
        wrap.addView(et);

        themedAlertBuilder()
                .setTitle(title)
                .setView(wrap)
                .setPositiveButton("Сохранить", (d, w) -> onSave.accept(
                        et.getText() == null ? "" : et.getText().toString().trim()))
                .setNegativeButton("Отмена", null)
                .show();
    }

    // ---- Shared Card & Row Builders ----

    private LinearLayout buildGuideCard(String title, String text) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(HerMaxShapes.squircleCard(theme.primaryContainer, theme.primaryAccent, dp(18)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        TextView t = new TextView(this);
        t.setText("ⓘ " + title);
        t.setTextColor(theme.primaryAccent);
        t.setTextSize(13.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

        TextView b = new TextView(this);
        b.setText(text);
        b.setTextColor(theme.textPrimary);
        b.setTextSize(12.5f);
        b.setPadding(0, dp(4), 0, 0);

        card.addView(t);
        card.addView(b);
        return card;
    }

    private LinearLayout makeGroupCard(String title, String subtitle) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(12));
        card.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.strokeSubtle, dp(22)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(theme.textPrimary);
        t.setTextSize(15.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextColor(theme.textSecondary);
        s.setTextSize(12f);
        s.setPadding(0, dp(2), 0, dp(6));

        card.addView(t);
        card.addView(s);
        return card;
    }

    private void addDivider(LinearLayout card) {
        View line = new View(this);
        int divCol = (theme.strokeSubtle & 0x00FFFFFF) | 0x26000000;
        line.setBackgroundColor(divCol);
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
        row.setPadding(dp(2), dp(9), dp(2), dp(9));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = dp(12);

        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextColor(theme.textPrimary);
        tTv.setTextSize(14f);
        col.addView(tTv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sTv = new TextView(this);
            sTv.setText(subtitle);
            sTv.setTextColor(theme.textSecondary);
            sTv.setTextSize(11.5f);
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
        row.setPadding(dp(8), dp(10), dp(6), dp(10));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(theme.textPrimary);
        t.setTextSize(14f);

        TextView vTv = new TextView(this);
        vTv.setText(value);
        vTv.setTextColor(theme.textSecondary);
        vTv.setTextSize(12f);
        vTv.setPadding(0, dp(2), 0, 0);

        col.addView(t);
        col.addView(vTv);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextColor(theme.primaryAccent);
        arrow.setTextSize(20f);
        row.addView(arrow);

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
        wrap.setPadding(dp(2), dp(8), dp(2), dp(8));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextColor(theme.textPrimary);
        tTv.setTextSize(13.5f);
        hdr.addView(tTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView vTv = new TextView(this);
        vTv.setText(initial + suffix);
        vTv.setTextColor(theme.primaryAccent);
        vTv.setTextSize(13f);
        vTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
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
        lTv.setTextSize(12f);
        lTv.setPadding(0, 0, 0, dp(6));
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
            tv.setTextSize(12.5f);
            tv.setTextColor(sel ? theme.onPrimaryAccent : theme.textPrimary);
            tv.setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
            tv.setPadding(dp(12), dp(7), dp(12), dp(7));
            tv.setBackground(HerMaxShapes.rippleSquircle(
                    sel ? theme.primaryAccent : theme.surfaceElevated,
                    theme.secondarySoft,
                    sel ? theme.primaryAccent : theme.strokeSubtle, dp(14)));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(7);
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
                            active ? theme.primaryAccent : theme.strokeSubtle, dp(14)));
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
        emblem.setBackground(new HerMaxShapes.SoftEmblemDrawable(bg, theme.strokeSubtle));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, fg));
        emblem.addView(iv, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        return emblem;
    }

    private FrameLayout makeCircleIconBtn(int iconType, int color, View.OnClickListener onClick) {
        FrameLayout fl = new FrameLayout(this);
        int sz = dp(38);
        fl.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        fl.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceCard, theme.secondarySoft, theme.strokeSubtle, sz / 2f));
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

    private FrameLayout makePillButton(String label, int iconType, View.OnClickListener onClick) {
        FrameLayout wrap = new FrameLayout(this);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(dp(11), dp(7), dp(11), dp(7));
        wrap.setBackground(HerMaxShapes.rippleSquircle(theme.primaryContainer, theme.secondarySoft, theme.strokeSubtle, dp(18)));

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, theme.primaryAccent));
        inner.addView(iv, new LinearLayout.LayoutParams(dp(15), dp(15)));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(theme.primaryAccent);
        tv.setTextSize(12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(dp(5), 0, 0, 0);
        inner.addView(tv);
        wrap.addView(inner);

        HerMotion.touch(wrap);
        wrap.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            onClick.onClick(v);
        });
        return wrap;
    }

    private TextView makeActionChip(String text, boolean primary, View.OnClickListener onClick) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(13f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(primary ? theme.onPrimaryAccent : theme.primaryAccent);
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        tv.setBackground(HerMaxShapes.rippleSquircle(
                primary ? theme.primaryAccent : theme.primaryContainer,
                theme.secondarySoft, theme.strokeSubtle, dp(16)));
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
        tv.setPadding(dp(10), dp(5), dp(10), dp(5));
        tv.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceCard, theme.secondarySoft, theme.strokeSubtle, dp(10)));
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

    private FrameLayout buildFloatingRestartBar() {
        FrameLayout fl = new FrameLayout(this);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(dp(16), dp(10), dp(12), dp(10));
        fl.setBackground(HerMaxShapes.squircleCard(theme.primaryContainer, theme.primaryAccent, dp(20)));

        TextView msg = new TextView(this);
        msg.setText("Есть изменения — нужен перезапуск");
        msg.setTextColor(theme.textPrimary);
        msg.setTextSize(13f);
        inner.addView(msg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inner.addView(makeActionChip("Рестарт", true, v -> restartAppNow()));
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

    private AlertDialog.Builder themedAlertBuilder() {
        int styleId = theme.isDark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
        return new AlertDialog.Builder(this, styleId);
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
        if (SEC_PROFILE.equals(sec)) return "Профиль и 32 значка";
        if (SEC_THEME.equals(sec)) return "Темы, Цвета и Стекло";
        if (SEC_DOCK.equals(sec)) return "Нижняя панель и Редактор";
        if (SEC_FEED.equals(sec)) return "Лента и Умные фильтры";
        if (SEC_PLAYER.equals(sec)) return "Плеер, Свайпы и Загрузки";
        if (SEC_STREAKS.equals(sec)) return "Огоньки и Приватность";
        if (SEC_SYSTEM.equals(sec)) return "Регион, Батарея и Система";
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
        if ("home".equals(key)) return "Главная (Home)";
        if ("friends".equals(key)) return "Друзья";
        if ("create".equals(key)) return "Создать (+)";
        if ("inbox".equals(key)) return "Входящие";
        if ("profile".equals(key)) return "Профиль";
        return key;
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
