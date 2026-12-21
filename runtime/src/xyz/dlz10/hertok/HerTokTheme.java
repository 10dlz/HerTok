/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import java.util.Locale;
import xyz.dlz10.hertok.plugins.HerStylePackManager;

/**
 * Dynamic Material You 3 color tokens supporting curated Expressive palettes,
 * Pixel-inspired tonal surfaces, custom RGB/HEX seeds, light/dark/AMOLED polarity,
 * and translucent Total Glass surfaces.
 */
public final class HerTokTheme {
    public final String id;
    public final String name;
    public final int bgCanvas;
    public final int surfaceCard;
    public final int surfaceElevated;
    public final int primaryContainer;
    public final int primaryAccent;
    public final int onPrimaryAccent;
    public final int secondarySoft;
    public final int textPrimary;
    public final int textSecondary;
    public final int badgeTint;
    public final int badgeBg;
    public final int dockBg;
    public final int dockPillBg;
    public final int strokeSubtle;
    public final int glassTint;
    public final int glassActivePill;
    public final int glassRimTop;
    public final int glassRimBottom;
    public final int seekAccent;
    public final boolean isDark;
    public final boolean isLight;
    public final int accent;
    public final int onPrimaryContainer;
    public final int secondaryContainer;
    public final int onSecondaryContainer;
    public final int ripple;
    public final int hairline;
    public final int success;

    // Expressive Material You 3 tokens
    public final int heroBg;
    public final int heroTextPrimary;
    public final int heroTextSecondary;
    public final int heroButtonBg;
    public final int heroButtonText;
    public final int dividerColor;
    public final int[] categoryBg;
    public final int[] categoryFg;
    public final String uiStyle;

    public static final String[] PRESET_IDS = {
        "system", "pixel", "sage", "blossom", "violet", "lavender",
        "ocean", "coral", "mint", "amber", "crimson", "teal", "indigo", "mono"
    };
    public static final String[] PRESET_NAMES = {
        "System You", "Pixel Blue", "Шалфей", "Сакура", "Фиолет", "Лаванда",
        "Океан", "Коралл", "Мята", "Янтарь", "Рубин", "Бирюза", "Индиго", "Моно"
    };
    public static final int[] PRESET_SWATCHES = {
        0xFF6750A4, 0xFF4C8DF6, 0xFF57A773, 0xFFE06D94, 0xFF9B7BFF, 0xFFB69DF8,
        0xFF00A8E8, 0xFFFF6F61, 0xFF2EC4B6, 0xFFE5A93C, 0xFFE63946, 0xFF009688,
        0xFF5C6BC0, 0xFF8E9199
    };

    private HerTokTheme(
            String id,
            String name,
            int bgCanvas,
            int surfaceCard,
            int surfaceElevated,
            int primaryContainer,
            int primaryAccent,
            int onPrimaryAccent,
            int secondarySoft,
            int textPrimary,
            int textSecondary,
            int badgeTint,
            int badgeBg,
            int dockBg,
            int dockPillBg,
            int strokeSubtle,
            int glassTint,
            int glassActivePill,
            int glassRimTop,
            int glassRimBottom,
            int seekAccent,
            boolean isDark,
            int heroBg,
            int heroTextPrimary,
            int heroTextSecondary,
            int heroButtonBg,
            int heroButtonText,
            int dividerColor,
            int[] categoryBg,
            int[] categoryFg) {
        this(id, name, bgCanvas, surfaceCard, surfaceElevated, primaryContainer, primaryAccent,
                onPrimaryAccent, secondarySoft, textPrimary, textSecondary, badgeTint, badgeBg,
                dockBg, dockPillBg, strokeSubtle, glassTint, glassActivePill, glassRimTop,
                glassRimBottom, seekAccent, isDark, heroBg, heroTextPrimary, heroTextSecondary,
                heroButtonBg, heroButtonText, dividerColor, categoryBg, categoryFg, "material_you");
    }

    private HerTokTheme(
            String id,
            String name,
            int bgCanvas,
            int surfaceCard,
            int surfaceElevated,
            int primaryContainer,
            int primaryAccent,
            int onPrimaryAccent,
            int secondarySoft,
            int textPrimary,
            int textSecondary,
            int badgeTint,
            int badgeBg,
            int dockBg,
            int dockPillBg,
            int strokeSubtle,
            int glassTint,
            int glassActivePill,
            int glassRimTop,
            int glassRimBottom,
            int seekAccent,
            boolean isDark,
            int heroBg,
            int heroTextPrimary,
            int heroTextSecondary,
            int heroButtonBg,
            int heroButtonText,
            int dividerColor,
            int[] categoryBg,
            int[] categoryFg,
            String uiStyle) {
        this.id = id;
        this.name = name;
        this.bgCanvas = bgCanvas;
        this.surfaceCard = surfaceCard;
        this.surfaceElevated = surfaceElevated;
        this.primaryContainer = primaryContainer;
        this.primaryAccent = primaryAccent;
        this.onPrimaryAccent = onPrimaryAccent;
        this.secondarySoft = secondarySoft;
        this.textPrimary = textPrimary;
        this.textSecondary = textSecondary;
        this.badgeTint = badgeTint;
        this.badgeBg = badgeBg;
        this.dockBg = dockBg;
        this.dockPillBg = dockPillBg;
        this.strokeSubtle = strokeSubtle;
        this.glassTint = glassTint;
        this.glassActivePill = glassActivePill;
        this.glassRimTop = glassRimTop;
        this.glassRimBottom = glassRimBottom;
        this.seekAccent = seekAccent;
        this.isDark = isDark;
        this.isLight = !isDark;
        this.accent = primaryAccent;
        this.onPrimaryContainer = luminance(primaryContainer) > 0.48f ? 0xFF14161A : 0xFFF4F6FA;
        this.secondaryContainer = isDark
                ? blend(primaryContainer, surfaceElevated, 0.35f)
                : blend(primaryContainer, surfaceCard, 0.25f);
        this.onSecondaryContainer = luminance(this.secondaryContainer) > 0.48f ? 0xFF14161A : 0xFFF2F4F8;
        this.ripple = (primaryAccent & 0x00FFFFFF) | 0x26000000;
        this.hairline = dividerColor;
        this.success = isDark ? 0xFF81C995 : 0xFF188038;
        this.heroBg = heroBg;
        this.heroTextPrimary = heroTextPrimary;
        this.heroTextSecondary = heroTextSecondary;
        this.heroButtonBg = heroButtonBg;
        this.heroButtonText = heroButtonText;
        this.dividerColor = dividerColor;
        this.categoryBg = categoryBg;
        this.categoryFg = categoryFg;
        this.uiStyle = uiStyle == null || uiStyle.isEmpty() ? "material_you" : uiStyle;
    }

    public boolean isMaterialYou() {
        return "material_you".equals(uiStyle);
    }

    public boolean isIosGlass() {
        return "ios_glass".equals(uiStyle);
    }

    public boolean isMinimal() {
        return "minimal".equals(uiStyle);
    }

    public int catBg(int index) {
        if (categoryBg == null || categoryBg.length == 0) return primaryContainer;
        return categoryBg[Math.abs(index) % categoryBg.length];
    }

    public int catFg(int index) {
        if (categoryFg == null || categoryFg.length == 0) return primaryAccent;
        return categoryFg[Math.abs(index) % categoryFg.length];
    }

    private static volatile String sCacheKey = "";
    private static volatile HerTokTheme sCachedTheme = null;

    public static HerTokTheme resolve(Context ctx) {
        String preset = HerTokConfig.getThemePreset();
        String mode = HerTokConfig.getThemeMode();
        boolean amoled = "amoled".equals(mode);
        boolean dark = amoled || isDarkResolved(ctx, mode);
        int customAccent = HerTokConfig.getCustomAccentRgb();
        int customSurf = HerTokConfig.getCustomSurfaceRgb();
        int customTxt = HerTokConfig.getCustomTextAccentRgb();
        int seekClr = HerTokConfig.getCustomSeekRgb();
        String contrast = HerTokConfig.getTonalContrast();
        String uiStyle = HerTokConfig.getUiStyle();
        HerStylePackManager.StylePack stylePack = HerStylePackManager.getActive(ctx);
        if (stylePack != null) {
            if ("glass".equals(stylePack.base)) uiStyle = "ios_glass";
            else if ("minimal".equals(stylePack.base)) uiStyle = "minimal";
            else uiStyle = "material_you";
        }
        boolean totalGlass = HerTokConfig.isTotalGlass();
        int glassAlpha = totalGlass ? HerTokConfig.getGlassAlpha() : 0;
        int sysSeed = "system".equals(preset) ? resolveSystemSeedColor(ctx, dark) : 0;
        String packId = stylePack != null ? stylePack.id : "";

        String cacheKey = preset + "|" + mode + "|" + dark + "|" + customAccent + "|" + customSurf
                + "|" + customTxt + "|" + seekClr + "|" + contrast + "|" + totalGlass + "|" + glassAlpha
                + "|" + sysSeed + "|" + uiStyle + "|" + packId;
        HerTokTheme cached = sCachedTheme;
        if (cached != null && cacheKey.equals(sCacheKey)) {
            return cached;
        }

        HerTokTheme base;
        boolean iosDefaultSeed = "ios_glass".equals(uiStyle) && customAccent == 0
                && ("system".equals(preset) || "pixel".equals(preset) || preset.isEmpty());
        if (customAccent != 0 && "custom".equals(preset)) {
            base = fromAccentSeed("custom", "Свой цвет", customAccent, dark);
        } else if (iosDefaultSeed) {
            base = fromAccentSeed("pixel", "iOS Blue", dark ? 0xFF0A84FF : 0xFF007AFF, dark);
        } else if ("system".equals(preset)) {
            base = fromSystemMonet(ctx, sysSeed, dark);
        } else if ("coral".equals(preset)) {
            base = fromAccentSeed("coral", "Коралл", 0xFFFF6F61, dark);
        } else if ("mint".equals(preset)) {
            base = fromAccentSeed("mint", "Мята", 0xFF2EC4B6, dark);
        } else if ("crimson".equals(preset)) {
            base = fromAccentSeed("crimson", "Рубин", 0xFFE63946, dark);
        } else if ("teal".equals(preset)) {
            base = fromAccentSeed("teal", "Бирюза", 0xFF009688, dark);
        } else if ("indigo".equals(preset)) {
            base = fromAccentSeed("indigo", "Индиго", 0xFF5C6BC0, dark);
        } else if ("herstore".equals(preset)) {
            base = fromAccentSeed("pixel", "Pixel Blue", 0xFF4C8DF6, dark);
        } else if ("blossom".equals(preset) || "rose".equals(preset)) {
            base = dark ? blossomDark() : blossomLight();
        } else if ("ocean".equals(preset)) {
            base = dark ? oceanDark() : oceanLight();
        } else if ("lavender".equals(preset)) {
            base = dark ? lavenderDark() : lavenderLight();
        } else if ("sage".equals(preset) || "emerald".equals(preset)) {
            base = dark ? sageDark() : sageLight();
        } else if ("amber".equals(preset)) {
            base = dark ? amberDark() : amberLight();
        } else if ("violet".equals(preset)) {
            base = dark ? violetDark() : violetLight();
        } else if ("mono".equals(preset)) {
            base = dark ? monoDark() : monoLight();
        } else {
            base = dark ? pixelDark() : pixelLight();
        }

        if (customAccent != 0 && !"custom".equals(preset)) {
            base = fromAccentSeed(base.id, base.name, customAccent, dark);
        }

        int bg = base.bgCanvas;
        int card = base.surfaceCard;
        int elev = base.surfaceElevated;
        if (customSurf != 0) {
            int opaque = customSurf | 0xFF000000;
            bg = blend(opaque, dark ? 0xFF000000 : 0xFFFFFFFF, 0.28f);
            card = opaque;
            elev = blend(opaque, dark ? 0xFFFFFFFF : 0xFF000000, 0.10f);
        } else if (amoled) {
            bg = 0xFF000000;
            card = 0xFF101114;
            elev = 0xFF1B1D22;
        }

        int txtPri = base.textPrimary;
        if (customTxt != 0) {
            txtPri = customTxt | 0xFF000000;
        }

        int resolvedSeek = seekClr == 0 ? base.primaryAccent : (seekClr | 0xFF000000);
        int divider = base.dividerColor;
        int[] catBg = base.categoryBg != null ? base.categoryBg.clone() : defaultCatBg(dark);
        int[] catFg = base.categoryFg != null ? base.categoryFg.clone() : defaultCatFg(dark);

        int stroke = 0x00000000;
        if ("ios_glass".equals(uiStyle)) {
            if (customSurf == 0) {
                bg = dark ? 0xFF000000 : 0xFFF2F2F7;
                int baseCard = dark ? 0xFF1C1C1E : 0xFFFFFFFF;
                int baseElev = dark ? 0xFF2C2C2E : 0xFFE9E9EE;
                if (totalGlass) {
                    int cAlpha = Math.min(242, Math.max(120, Math.round(glassAlpha * 2.55f) + 46));
                    card = (baseCard & 0x00FFFFFF) | (cAlpha << 24);
                    elev = (baseElev & 0x00FFFFFF) | (Math.min(246, cAlpha + 12) << 24);
                } else {
                    card = baseCard;
                    elev = baseElev;
                }
            }
            stroke = dark ? 0x20FFFFFF : 0x10000000;
            divider = dark ? 0x3D545458 : 0x293C3C43;
            int[] appleTiles = {
                0xFFAF52DE, // Purple (Badges/Profile)
                0xFF007AFF, // System Blue (Palette/System)
                0xFF5856D6, // Indigo (Dock/Editor)
                0xFF32ADE6, // Cyan (Feed/Globe)
                0xFFFF2D55, // Pink (Player/Sound)
                0xFFFF9500, // Orange (Streaks/Cats)
                0xFF34C759, // System Green (Privacy/Shield)
                0xFF30B0C7  // Teal (Extras)
            };
            for (int i = 0; i < catBg.length; i++) {
                catBg[i] = appleTiles[i % appleTiles.length];
            }
            for (int i = 0; i < catFg.length; i++) {
                catFg[i] = 0xFFFFFFFF;
            }
        } else if ("minimal".equals(uiStyle)) {
            if (customSurf == 0) {
                bg = dark ? 0xFF000000 : 0xFFFFFFFF;
                card = dark ? 0xFF0B0C10 : 0xFFFBFBFC;
                elev = dark ? 0xFF161820 : 0xFFF0F2F6;
            }
            stroke = dark ? 0x28FFFFFF : 0x18000000;
            divider = dark ? 0x1EFFFFFF : 0x14000000;
            for (int i = 0; i < catBg.length; i++) {
                catBg[i] = 0x00000000;
            }
            for (int i = 0; i < catFg.length; i++) {
                catFg[i] = (i == 0 || i == 1) ? base.primaryAccent : (dark ? 0xFFE8ECF4 : 0xFF151820);
            }
        } else {
            // Material You: warm tonal surfaces without harsh card borders
            if ("soft".equals(contrast)) {
                card = blend(card, bg, 0.22f);
                elev = blend(elev, card, 0.20f);
                stroke = 0x00000000;
            } else if ("high".equals(contrast)) {
                elev = blend(elev, dark ? 0xFFFFFFFF : 0xFF000000, 0.08f);
                stroke = (base.primaryAccent & 0x00FFFFFF) | (dark ? 0x44000000 : 0x38000000);
            }
        }

        if (totalGlass && !"ios_glass".equals(uiStyle)) {
            int alphaByte = Math.round(glassAlpha * 2.55f);
            card = (card & 0x00FFFFFF) | (Math.min(238, Math.max(96, alphaByte + 42)) << 24);
            elev = (elev & 0x00FFFFFF) | (Math.min(242, Math.max(115, alphaByte + 58)) << 24);
        }

        HerTokTheme built = new HerTokTheme(
                base.id, base.name,
                bg, card, elev,
                base.primaryContainer, base.primaryAccent, base.onPrimaryAccent, base.secondarySoft,
                txtPri, base.textSecondary, base.badgeTint, base.badgeBg,
                amoled ? 0xD208090B : base.dockBg, base.dockPillBg, stroke,
                base.glassTint, base.glassActivePill, base.glassRimTop, base.glassRimBottom,
                resolvedSeek, dark,
                base.heroBg, base.heroTextPrimary, base.heroTextSecondary,
                base.heroButtonBg, base.heroButtonText,
                divider, catBg, catFg, uiStyle);
        sCacheKey = cacheKey;
        sCachedTheme = built;
        return built;
    }

    public static HerTokTheme fromAccentSeed(String id, String name, int seedColor, boolean dark) {
        int accent = seedColor | 0xFF000000;
        float[] hsv = new float[3];
        Color.colorToHSV(accent, hsv);

        int[] catBg = defaultCatBg(dark);
        int[] catFg = defaultCatFg(dark);

        if (dark) {
            int pastelAcc = Color.HSVToColor(new float[]{hsv[0], Math.min(0.56f, Math.max(0.28f, hsv[1] * 0.65f)), 0.92f});
            int bg = Color.HSVToColor(new float[]{hsv[0], Math.min(0.10f, hsv[1] * 0.14f), 0.08f});
            int card = Color.HSVToColor(new float[]{hsv[0], Math.min(0.12f, hsv[1] * 0.16f), 0.125f});
            int elev = Color.HSVToColor(new float[]{hsv[0], Math.min(0.14f, hsv[1] * 0.18f), 0.175f});
            int cont = Color.HSVToColor(new float[]{hsv[0], Math.min(0.45f, hsv[1] * 0.55f), 0.27f});
            int hero = Color.HSVToColor(new float[]{hsv[0], Math.min(0.62f, Math.max(0.32f, hsv[1] * 0.72f)), 0.89f});
            int onHero = luminance(hero) > 0.52f ? 0xFF151812 : 0xFFFFFFFF;
            int onHeroSub = blend(onHero, hero, 0.28f);
            int onAcc = luminance(pastelAcc) > 0.54f ? 0xFF141612 : 0xFFFFFFFF;
            int soft = blend(pastelAcc, 0xFFFFFFFF, 0.42f);
            catBg[1] = cont;
            catFg[1] = pastelAcc;
            return new HerTokTheme(
                    id, name, bg, card, elev, cont, pastelAcc, onAcc, soft,
                    0xFFEAECEF, 0xFFA1A6B0,
                    pastelAcc, cont,
                    (card & 0x00FFFFFF) | 0xDA000000, (pastelAcc & 0x00FFFFFF) | 0x45000000, 0x26FFFFFF,
                    (bg & 0x00FFFFFF) | 0x72000000, (pastelAcc & 0x00FFFFFF) | 0x62000000,
                    0x60FFFFFF, (pastelAcc & 0x00FFFFFF) | 0x32000000, pastelAcc, true,
                    hero, onHero, onHeroSub, onHero, hero, 0x1AFFFFFF, catBg, catFg);
        } else {
            int deepAcc = Color.HSVToColor(new float[]{hsv[0], Math.min(0.76f, Math.max(0.42f, hsv[1])), Math.min(0.56f, Math.max(0.36f, hsv[2] * 0.68f))});
            int bg = Color.HSVToColor(new float[]{hsv[0], Math.min(0.06f, hsv[1] * 0.08f), 0.985f});
            int card = Color.HSVToColor(new float[]{hsv[0], Math.min(0.09f, hsv[1] * 0.12f), 0.945f});
            int elev = Color.HSVToColor(new float[]{hsv[0], Math.min(0.12f, hsv[1] * 0.16f), 0.905f});
            int cont = Color.HSVToColor(new float[]{hsv[0], Math.min(0.26f, hsv[1] * 0.30f), 0.91f});
            int hero = Color.HSVToColor(new float[]{hsv[0], Math.min(0.34f, hsv[1] * 0.42f), 0.93f});
            int onHero = 0xFF191B1E;
            catBg[1] = cont;
            catFg[1] = deepAcc;
            return new HerTokTheme(
                    id, name, bg, card, elev, cont, deepAcc, 0xFFFFFFFF, blend(deepAcc, 0xFF14161A, 0.25f),
                    0xFF1A1B1E, 0xFF5D6068,
                    deepAcc, cont,
                    (card & 0x00FFFFFF) | 0xE6000000, cont, 0x22000000,
                    (card & 0x00FFFFFF) | 0x90000000, (deepAcc & 0x00FFFFFF) | 0x44000000,
                    0xCCFFFFFF, (deepAcc & 0x00FFFFFF) | 0x36000000, deepAcc, false,
                    hero, onHero, 0xFF474A50, deepAcc, 0xFFFFFFFF, 0x16000000, catBg, catFg);
        }
    }

    private static int[] defaultCatBg(boolean dark) {
        if (dark) {
            return new int[]{
                    0xFF342C4A, // Profile - Soft Plum
                    0xFF493230, // Themes - Warm Blossom
                    0xFF283C26, // Dock/Editor - Pixel Sage
                    0xFF21364A, // Feed - Slate Sky
                    0xFF1E3B3B, // Player - Deep Teal
                    0xFF473322, // Streaks - Amber Peach
                    0xFF2C313D  // System - Steel Indigo
            };
        }
        return new int[]{
                0xFFEBE1FB,
                0xFFFCDCD9,
                0xFFDFF3D6,
                0xFFD5E9FC,
                0xFFD0F0EE,
                0xFFFFE5CC,
                0xFFE1E5F2
        };
    }

    private static int[] defaultCatFg(boolean dark) {
        if (dark) {
            return new int[]{
                    0xFFD5C4FF,
                    0xFFF6BCB8,
                    0xFFBBE89B,
                    0xFF9ACFFF,
                    0xFF8BE2DC,
                    0xFFF7C389,
                    0xFFB4C5EE
            };
        }
        return new int[]{
                0xFF5B3B96,
                0xFF8D3E3A,
                0xFF396523,
                0xFF1C5C96,
                0xFF136863,
                0xFF8E5015,
                0xFF3B4E7E
        };
    }

    public static int accentColor() {
        return resolve(HerTokConfig.getAppContext()).primaryAccent;
    }

    public static boolean isDark() {
        Context ctx = HerTokConfig.getAppContext();
        String mode = HerTokConfig.getThemeMode();
        return "amoled".equals(mode) || isDarkResolved(ctx, mode);
    }

    public static boolean isRussian() {
        String lang = Locale.getDefault().getLanguage();
        return "ru".equals(lang) || "be".equals(lang) || "uk".equals(lang);
    }

    public static boolean isDarkResolved(Context ctx, String mode) {
        if ("light".equals(mode)) return false;
        if ("dark".equals(mode)) return true;
        if (ctx != null && ctx.getResources() != null) {
            int night = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return night != Configuration.UI_MODE_NIGHT_NO;
        }
        return true;
    }

    private static int blend(int c1, int c2, float t) {
        float k = Math.max(0f, Math.min(1f, t));
        int r = Math.round(Color.red(c1) + (Color.red(c2) - Color.red(c1)) * k);
        int g = Math.round(Color.green(c1) + (Color.green(c2) - Color.green(c1)) * k);
        int b = Math.round(Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * k);
        return Color.rgb(r, g, b);
    }

    public static float luminance(int c) {
        return (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f;
    }

    /** Crisp HerStore website Rose-Plum & Violet signature palette (matching herstore.pages.dev). */
    public static HerTokTheme herStoreDark() {
        return new HerTokTheme(
                "herstore", "HerStore",
                0xFF0E0D12, 0xFF18161E, 0xFF231F2C,
                0xFF492D40, 0xFFF3B1CE, 0xFF2B1020, 0xFFD0BCFF,
                0xFFF5F2F8, 0xFFB0A8BC,
                0xFFD0BCFF, 0xFF392B52,
                0xE615131B, 0x52F3B1CE, 0x24FFFFFF,
                0x7815131B, 0x5AF3B1CE, 0x54FFFFFF, 0x36D0BCFF, 0xFFF3B1CE, true,
                0xFF1F1A25, 0xFFF7F4FA, 0xFFB5ACC2, 0xFFF3B1CE, 0xFF2B1020,
                0x1AFFFFFF, defaultCatBg(true), defaultCatFg(true));
    }

    public static HerTokTheme herStoreLight() {
        return new HerTokTheme(
                "herstore", "HerStore",
                0xFFFAF9FB, 0xFFFFFFFF, 0xFFF3EFF5,
                0xFFF8E2EC, 0xFF955476, 0xFFFFFFFF, 0xFF6750A4,
                0xFF1A181F, 0xFF625C6C,
                0xFF6750A4, 0xFFEDE4FA,
                0xEEFDFBFD, 0xFFF8E2EC, 0x1A1D1924,
                0x94FFFFFF, 0x38955476, 0xCCFFFFFF, 0x266750A4, 0xFF955476, false,
                0xFFFBF3F7, 0xFF1B171F, 0xFF5D5366, 0xFF955476, 0xFFFFFFFF,
                0x141D1924, defaultCatBg(false), defaultCatFg(false));
    }

    /** Pixel Material You 3 default preset (neutral matte + lime expressive hero + multi-tone icons). */
    public static HerTokTheme pixelDark() {
        return new HerTokTheme(
                "pixel", "Pixel Lime",
                0xFF121316, 0xFF1C1E22, 0xFF282A30,
                0xFF374719, 0xFFC8E86B, 0xFF1B2404, 0xFFE3F5AA,
                0xFFECEEF2, 0xFFA2A6AE,
                0xFFDFF49B, 0xFF324016,
                0xDC181A1E, 0x44C8E86B, 0x28FFFFFF,
                0x74181A1E, 0x5EC8E86B, 0x58FFFFFF, 0x30C8E86B, 0xFFC8E86B, true,
                0xFFCBE96B, 0xFF1A2203, 0xFF3D4B16, 0xFF1B2304, 0xFFE8FA9C,
                0x1AFFFFFF, defaultCatBg(true), defaultCatFg(true));
    }

    public static HerTokTheme pixelLight() {
        return new HerTokTheme(
                "pixel", "Pixel Lime",
                0xFFFBF9F5, 0xFFF2F0EA, 0xFFE7E4DC,
                0xFFDFF39C, 0xFF4C6600, 0xFFFFFFFF, 0xFF374A00,
                0xFF1A1C18, 0xFF5D6057,
                0xFF3B5100, 0xFFE5F6A8,
                0xE8F3F1EB, 0xFFD9EE90, 0x20000000,
                0x8CF4F2EC, 0x444C6600, 0xCCFFFFFF, 0x334C6600, 0xFF4C6600, false,
                0xFFDDF68A, 0xFF192202, 0xFF425317, 0xFF2B3B00, 0xFFF0FFBA,
                0x15000000, defaultCatBg(false), defaultCatFg(false));
    }

    /** Blossom Terracotta & Cream — Material You Android 12 signature style. */
    public static HerTokTheme blossomDark() {
        return new HerTokTheme(
                "blossom", "Blossom",
                0xFF161213, 0xFF211B1C, 0xFF2D2526,
                0xFF5A3535, 0xFFF2B8B5, 0xFF3E1918, 0xFFF6D9B2,
                0xFFF5ECEC, 0xFFB8A9A9,
                0xFFFFDAD8, 0xFF583333,
                0xDC1C1718, 0x44F2B8B5, 0x28F2B8B5,
                0x741C1718, 0x5EF2B8B5, 0x58FFFFFF, 0x30F2B8B5, 0xFFF2B8B5, true,
                0xFFF2B8B5, 0xFF331413, 0xFF57302E, 0xFF331413, 0xFFFFE5E3,
                0x1AF5E5E5, defaultCatBg(true), defaultCatFg(true));
    }

    public static HerTokTheme blossomLight() {
        return new HerTokTheme(
                "blossom", "Blossom",
                0xFFFFF8F7, 0xFFF9EEEC, 0xFFF1E2E0,
                0xFFFFDAD8, 0xFF8C4A47, 0xFFFFFFFF, 0xFF705829,
                0xFF231919, 0xFF6B5958,
                0xFF733330, 0xFFFFDAD8,
                0xE8FBF1F0, 0xFFFCDAD8, 0x208C4A47,
                0x8CFCF3F2, 0x448C4A47, 0xCCFFFFFF, 0x338C4A47, 0xFF8C4A47, false,
                0xFFFAD8D5, 0xFF3A1816, 0xFF643B39, 0xFF7A3835, 0xFFFFF3F2,
                0x15000000, defaultCatBg(false), defaultCatFg(false));
    }

    public static HerTokTheme oceanDark() {
        return new HerTokTheme(
                "ocean", "Ocean",
                0xFF10141A, 0xFF192028, 0xFF242D38,
                0xFF1E3D5E, 0xFF8CC4FF, 0xFF0A213B, 0xFFB8DEFF,
                0xFFEAF1FA, 0xFF98A8BC,
                0xFFCBE5FF, 0xFF234263,
                0xDC151C24, 0x448CC4FF, 0x288CC4FF,
                0x74151C24, 0x5E8CC4FF, 0x58FFFFFF, 0x308CC4FF, 0xFF8CC4FF, true,
                0xFFA4D1FF, 0xFF07213B, 0xFF204366, 0xFF0B2745, 0xFFD9EDFF,
                0x1AFFFFFF, defaultCatBg(true), defaultCatFg(true));
    }

    public static HerTokTheme oceanLight() {
        return new HerTokTheme(
                "ocean", "Ocean",
                0xFFF6F9FD, 0xFFECF2F9, 0xFFE1E9F4,
                0xFFCBE4FF, 0xFF1B64A6, 0xFFFFFFFF, 0xFF24527A,
                0xFF121A24, 0xFF536377,
                0xFF14528A, 0xFFD5E9FF,
                0xE8EEF4FB, 0xFFCBE4FF, 0x201B64A6,
                0x8CF2F6FB, 0x441B64A6, 0xCCFFFFFF, 0x331B64A6, 0xFF1B64A6, false,
                0xFFCFE6FF, 0xFF0B2947, 0xFF284F78, 0xFF155794, 0xFFFFFFFF,
                0x15000000, defaultCatBg(false), defaultCatFg(false));
    }

    public static HerTokTheme sageDark() {
        return new HerTokTheme(
                "emerald", "Sage",
                0xFF101513, 0xFF19211D, 0xFF232E29,
                0xFF1F4738, 0xFF80DFBA, 0xFF07281C, 0xFFBDEFD9,
                0xFFEBF5F0, 0xFF96ADA3,
                0xFFC3F4DF, 0xFF1F4536,
                0xDC151D19, 0x4480DFBA, 0x2880DFBA,
                0x74151D19, 0x5E80DFBA, 0x58FFFFFF, 0x3080DFBA, 0xFF80DFBA, true,
                0xFF93E7C5, 0xFF07291C, 0xFF1E4C39, 0xFF0B3022, 0xFFD9FFF0,
                0x1AFFFFFF, defaultCatBg(true), defaultCatFg(true));
    }

    public static HerTokTheme sageLight() {
        return new HerTokTheme(
                "emerald", "Sage",
                0xFFF6FAF7, 0xFFEBF3EE, 0xFFE0EBE4,
                0xFFC2EED9, 0xFF1B6C4E, 0xFFFFFFFF, 0xFF235643,
                0xFF131D18, 0xFF50645B,
                0xFF14583F, 0xFFCCF2DF,
                0xE8EDF5F0, 0xFFC2EED9, 0x201B6C4E,
                0x8CF2F8F4, 0x441B6C4E, 0xCCFFFFFF, 0x331B6C4E, 0xFF1B6C4E, false,
                0xFFC7F2DC, 0xFF0A2E20, 0xFF255441, 0xFF166146, 0xFFFFFFFF,
                0x15000000, defaultCatBg(false), defaultCatFg(false));
    }

    public static HerTokTheme lavenderDark() {
        return new HerTokTheme(
                "lavender", "Lavender",
                0xFF131317, 0xFF1D1D23, 0xFF282831,
                0xFF3D315C, 0xFFD0BCFF, 0xFF26174B, 0xFFEADDFF,
                0xFFEFEBF7, 0xFFA49EB3,
                0xFFEADDFF, 0xFF3E325D,
                0xDC191820, 0x44D0BCFF, 0x28D0BCFF,
                0x74191820, 0x5ED0BCFF, 0x58FFFFFF, 0x30D0BCFF, 0xFFD0BCFF, true,
                0xFFD4C4FF, 0xFF241645, 0xFF473770, 0xFF2B1C52, 0xFFF1EBFF,
                0x1AFFFFFF, defaultCatBg(true), defaultCatFg(true));
    }

    public static HerTokTheme lavenderLight() {
        return new HerTokTheme(
                "lavender", "Lavender",
                0xFFFBF9FE, 0xFFF2EEF9, 0xFFE8E2F3,
                0xFFE5DAFB, 0xFF6247AA, 0xFFFFFFFF, 0xFF4E398A,
                0xFF1B1922, 0xFF5E5A6C,
                0xFF4E3494, 0xFFEADDFF,
                0xE8F4F1FA, 0xFFE3D7FA, 0x206247AA,
                0x8CF8F5FD, 0x446247AA, 0xCCFFFFFF, 0x336247AA, 0xFF6247AA, false,
                0xFFE7DDFF, 0xFF241546, 0xFF4D3C7A, 0xFF573EA0, 0xFFFFFFFF,
                0x15000000, defaultCatBg(false), defaultCatFg(false));
    }

    public static HerTokTheme violetDark() {
        return new HerTokTheme(
                "violet", "Violet",
                0xFF131317, 0xFF1D1D23, 0xFF272730,
                0xFF3F2E6B, 0xFFB89DF8, 0xFF211245, 0xFFDFD1FF,
                0xFFEFEBF9, 0xFFA49EB4,
                0xFFE5DBFF, 0xFF3B2B63,
                0xDC18181F, 0x44B89DF8, 0x28B89DF8,
                0x7418181F, 0x5EB89DF8, 0x58FFFFFF, 0x30B89DF8, 0xFFB89DF8, true,
                0xFFCBB8FC, 0xFF211342, 0xFF42316B, 0xFF25154B, 0xFFF2ECFF,
                0x1AFFFFFF, defaultCatBg(true), defaultCatFg(true));
    }

    public static HerTokTheme violetLight() {
        return lavenderLight();
    }

    public static HerTokTheme amberDark() {
        return new HerTokTheme(
                "amber", "Gold",
                0xFF151310, 0xFF201C17, 0xFF2C2720,
                0xFF4D3B19, 0xFFF4C56A, 0xFF2F2004, 0xFFFBE1AC,
                0xFFF5F0E6, 0xFFB0A695,
                0xFFFFE7B8, 0xFF4B3917,
                0xDC1B1813, 0x44F4C56A, 0x28F4C56A,
                0x741B1813, 0x5EF4C56A, 0x58FFFFFF, 0x30F4C56A, 0xFFF4C56A, true,
                0xFFF5CA76, 0xFF2B1C03, 0xFF533C13, 0xFF332204, 0xFFFFEFC7,
                0x1AFFFFFF, defaultCatBg(true), defaultCatFg(true));
    }

    public static HerTokTheme amberLight() {
        return new HerTokTheme(
                "amber", "Gold",
                0xFFFDFBF6, 0xFFF5F0E5, 0xFFEBE4D4,
                0xFFFFE4AE, 0xFF8C5D00, 0xFFFFFFFF, 0xFF6B4800,
                0xFF211C13, 0xFF665D4E,
                0xFF704A00, 0xFFFFE8BB,
                0xE8F6F1E8, 0xFFFFE4AE, 0x208C5D00,
                0x8CFAF6EE, 0x448C5D00, 0xCCFFFFFF, 0x338C5D00, 0xFF8C5D00, false,
                0xFFFFE5B2, 0xFF2D1E00, 0xFF5D4210, 0xFF7E5400, 0xFFFFFFFF,
                0x15000000, defaultCatBg(false), defaultCatFg(false));
    }

    public static HerTokTheme monoDark() {
        return new HerTokTheme(
                "mono", "Mono",
                0xFF101113, 0xFF1A1B1E, 0xFF26272B,
                0xFF32343A, 0xFFE3E5EA, 0xFF141518, 0xFFC8CAD1,
                0xFFF4F5F7, 0xFF9EA1AA,
                0xFFFFFFFF, 0xFF303238,
                0xDC16171A, 0x44FFFFFF, 0x26D8DAE0,
                0x74141518, 0x55FFFFFF, 0x66FFFFFF, 0x30D8DAE0, 0xFFE3E5EA, true,
                0xFFE1E3E8, 0xFF151618, 0xFF3E4046, 0xFF17181B, 0xFFF4F5F7,
                0x1AFFFFFF, defaultCatBg(true), defaultCatFg(true));
    }

    public static HerTokTheme monoLight() {
        return new HerTokTheme(
                "mono", "Mono",
                0xFFFAFAFB, 0xFFF0F1F4, 0xFFE4E6EB,
                0xFFD8DBE2, 0xFF222429, 0xFFFFFFFF, 0xFF454850,
                0xFF141518, 0xFF5D6068,
                0xFF222429, 0xFFDFE2E8,
                0xE8F1F2F5, 0xFFD9DCE3, 0x20222429,
                0x8CF5F6F8, 0x44222429, 0xCCFFFFFF, 0x33222429, 0xFF222429, false,
                0xFFE3E5EC, 0xFF16171A, 0xFF464950, 0xFF24262B, 0xFFFFFFFF,
                0x15000000, defaultCatBg(false), defaultCatFg(false));
    }

    public static boolean isSystemYouSupported() {
        return Build.VERSION.SDK_INT >= 31;
    }

    public static int getSystemAccentPreview(Context ctx) {
        return resolveSystemSeedColor(ctx, true);
    }

    @SuppressWarnings("deprecation")
    private static int readAndroidColor(Context ctx, String resName, int fallback) {
        if (ctx == null || Build.VERSION.SDK_INT < 31) return fallback;
        try {
            int id = ctx.getResources().getIdentifier(resName, "color", "android");
            if (id != 0) {
                int c = ctx.getColor(id);
                if ((c & 0x00FFFFFF) != 0) return c | 0xFF000000;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    /** True Android 12+ Material You (Monet) palette pulling neutral + accent1 + accent2 directly from system wallpaper. */
    private static HerTokTheme fromSystemMonet(Context ctx, int seedColor, boolean dark) {
        HerTokTheme base = fromAccentSeed("system", "System You", seedColor, dark);
        if (ctx == null || Build.VERSION.SDK_INT < 31) return base;
        int acc = readAndroidColor(ctx, dark ? "system_accent1_200" : "system_accent1_600", base.primaryAccent);
        int bg = readAndroidColor(ctx, dark ? "system_neutral1_900" : "system_neutral1_10", base.bgCanvas);
        int card = readAndroidColor(ctx, dark ? "system_neutral1_800" : "system_neutral1_50", base.surfaceCard);
        int elev = readAndroidColor(ctx, dark ? "system_neutral2_800" : "system_neutral2_100", base.surfaceElevated);
        int cont = readAndroidColor(ctx, dark ? "system_accent1_700" : "system_accent1_100", base.primaryContainer);
        if (dark) {
            bg = blend(bg, 0xFF0C0D10, 0.35f);
            card = blend(card, bg, 0.45f);
            elev = blend(elev, card, 0.35f);
        }
        int onAcc = luminance(acc) > 0.54f ? 0xFF141612 : 0xFFFFFFFF;
        return new HerTokTheme(
                "system", "Material You (Обои)",
                bg, card, elev,
                cont, acc, onAcc, base.secondarySoft,
                base.textPrimary, base.textSecondary,
                acc, cont,
                (card & 0x00FFFFFF) | 0xE6000000, cont, base.strokeSubtle,
                (bg & 0x00FFFFFF) | 0x76000000, (acc & 0x00FFFFFF) | 0x5A000000,
                base.glassRimTop, base.glassRimBottom,
                acc, dark,
                dark ? acc : cont, dark ? onAcc : 0xFF191B1E,
                dark ? blend(onAcc, acc, 0.25f) : 0xFF474A50,
                dark ? onAcc : acc, dark ? acc : 0xFFFFFFFF,
                base.dividerColor, base.categoryBg, base.categoryFg);
    }

    @SuppressWarnings("deprecation")
    public static int resolveSystemSeedColor(Context ctx, boolean dark) {
        if (ctx != null && Build.VERSION.SDK_INT >= 31) {
            String[] names = dark
                    ? new String[]{"system_accent1_200", "system_accent1_300", "system_accent1_400"}
                    : new String[]{"system_accent1_600", "system_accent1_500", "system_accent1_400"};
            for (String resName : names) {
                try {
                    int id = ctx.getResources().getIdentifier(resName, "color", "android");
                    if (id != 0) {
                        int c = ctx.getColor(id);
                        if ((c & 0x00FFFFFF) != 0) return c | 0xFF000000;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return dark ? 0xFFCBE96B : 0xFF4C6700;
    }
}
