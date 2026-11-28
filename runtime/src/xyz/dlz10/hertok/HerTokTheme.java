/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

/**
 * HerMax Material You 3 Duotone & Glassmorphism color tokens (Violet, Ocean, Lavender, Mono)
 * with adaptive Light / Dark polarity (All Rights Reserved, @dlz10.xyz).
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
    public final boolean isDark;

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
            boolean isDark) {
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
        this.isDark = isDark;
    }

    public static HerTokTheme resolve(Context ctx) {
        String preset = HerTokConfig.getThemePreset();
        String mode = HerTokConfig.getThemeMode();
        boolean amoled = "amoled".equals(mode);
        boolean dark = amoled || isDarkResolved(ctx, mode);
        HerTokTheme base;
        if ("ocean".equals(preset)) base = dark ? oceanDark() : oceanLight();
        else if ("lavender".equals(preset)) base = dark ? lavenderDark() : lavenderLight();
        else if ("mono".equals(preset)) base = dark ? monoDark() : monoLight();
        else base = dark ? violetDark() : violetLight();
        if (amoled) {
            return new HerTokTheme(
                    base.id, base.name,
                    0xFF000000, 0xFF100E16, 0xFF1B1726,
                    base.primaryContainer, base.primaryAccent, base.onPrimaryAccent, base.secondarySoft,
                    base.textPrimary, base.textSecondary, base.badgeTint, base.badgeBg,
                    0xCC06050A, base.dockPillBg, base.strokeSubtle,
                    0x8808070E, base.glassActivePill, base.glassRimTop, base.glassRimBottom, true);
        }
        return base;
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

    public static HerTokTheme violetDark() {
        return new HerTokTheme(
                "violet", "Violet",
                0xFF110E19, 0xFF1C162B, 0xFF281F40,
                0xFF312257, 0xFF8F62E8, 0xFF130B24, 0xFFCDBAF8,
                0xFFF5EFFC, 0xFFAAA0C2,
                0xFFE7D8FF, 0xFF432F73,
                0xB8181227, 0x558F62E8, 0x33A886F4,
                0x66161026, 0x72593B9E, 0x80FFFFFF, 0x38C79EFF, true);
    }

    public static HerTokTheme violetLight() {
        return new HerTokTheme(
                "violet", "Violet",
                0xFFF6F2FC, 0xFFECE4F8, 0xFFE3D7F5,
                0xFFD8C6F2, 0xFF6B3FD1, 0xFFFFFFFF, 0xFF4C3384,
                0xFF1A1229, 0xFF5D5275,
                0xFF4B289B, 0xFFDFD0FA,
                0xD0F1EBF9, 0xFFD9C7F5, 0x336B3FD1,
                0x88F3ECFF, 0x666B3FD1, 0xCCFFFFFF, 0x446B3FD1, false);
    }

    public static HerTokTheme oceanDark() {
        return new HerTokTheme(
                "ocean", "Ocean",
                0xFF0C141D, 0xFF152230, 0xFF1D2F43,
                0xFF1D3E5E, 0xFF52B4FF, 0xFF071B2E, 0xFFB8E1FF,
                0xFFEFF7FF, 0xFF93ADC7,
                0xFFD2ECFF, 0xFF1E4466,
                0xB8101B27, 0x5552B4FF, 0x3352B4FF,
                0x660E1B28, 0x721C4E78, 0x80FFFFFF, 0x3852B4FF, true);
    }

    public static HerTokTheme oceanLight() {
        return new HerTokTheme(
                "ocean", "Ocean",
                0xFFF1F7FC, 0xFFE3EFF9, 0xFFD5E6F5,
                0xFFC4DFF6, 0xFF1A73B8, 0xFFFFFFFF, 0xFF184C78,
                0xFF0E1B26, 0xFF4A637B,
                0xFF155C96, 0xFFCDE4F8,
                0xD0EAF2FA, 0xFFC3DDF5, 0x331A73B8,
                0x88EAF4FC, 0x661A73B8, 0xCCFFFFFF, 0x441A73B8, false);
    }

    public static HerTokTheme lavenderDark() {
        return new HerTokTheme(
                "lavender", "Lavender",
                0xFF14101D, 0xFF211A30, 0xFF2C2340,
                0xFF3D2E5E, 0xFFC79EFF, 0xFF1A0F2E, 0xFFEAD9FF,
                0xFFFAF6FF, 0xFFB7A8CE,
                0xFFF1E5FF, 0xFF4D3878,
                0xB81B1528, 0x55C79EFF, 0x33C79EFF,
                0x661B1528, 0x7265469B, 0x80FFFFFF, 0x38EAD9FF, true);
    }

    public static HerTokTheme lavenderLight() {
        return new HerTokTheme(
                "lavender", "Lavender",
                0xFFFBF8FF, 0xFFF2EBFA, 0xFFE8DCF7,
                0xFFDFCCF5, 0xFF7D4AC4, 0xFFFFFFFF, 0xFF57338C,
                0xFF1D152B, 0xFF66587C,
                0xFF5D329E, 0xFFE5D7F8,
                0xD0F4EEFB, 0xFFDECFF6, 0x337D4AC4,
                0x88F9F3FF, 0x667D4AC4, 0xCCFFFFFF, 0x447D4AC4, false);
    }

    public static HerTokTheme monoDark() {
        return new HerTokTheme(
                "mono", "Mono",
                0xFF0E0E11, 0xFF1A1A1F, 0xFF25252C,
                0xFF2F2F38, 0xFFE2E2EA, 0xFF121216, 0xFFC0C0CC,
                0xFFF5F5F8, 0xFF9E9EA9,
                0xFFFFFFFF, 0xFF33333C,
                0xB815151A, 0x55FFFFFF, 0x33D4D4DC,
                0x66121216, 0x6640404C, 0x88FFFFFF, 0x38D4D4DC, true);
    }

    public static HerTokTheme monoLight() {
        return new HerTokTheme(
                "mono", "Mono",
                0xFFF6F6F8, 0xFFECECF0, 0xFFE1E1E7,
                0xFFD4D4DD, 0xFF232329, 0xFFFFFFFF, 0xFF454550,
                0xFF141418, 0xFF5E5E68,
                0xFF222228, 0xFFDDDDE4,
                0xD0EFEFF3, 0xFFD4D4DD, 0x33232329,
                0x88F4F4F7, 0x55232329, 0xCCFFFFFF, 0x44232329, false);
    }
}
