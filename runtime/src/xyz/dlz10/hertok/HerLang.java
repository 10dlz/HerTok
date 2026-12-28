/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

/**
 * Lightweight bilingual UI helper (Russian / English) backed by HerTokConfig.isEnglishUi().
 * Automatically follows device/app locale on "auto", or can be switched explicitly in Settings.
 */
public final class HerLang {
    private HerLang() {}

    public static boolean isEn() {
        return HerTokConfig.isEnglishUi();
    }

    public static String tr(String ru, String en) {
        return HerTokConfig.isEnglishUi() ? en : ru;
    }

    public static String trFmt(String ruFmt, String enFmt, Object... args) {
        return String.format(java.util.Locale.US, HerTokConfig.isEnglishUi() ? enFmt : ruFmt, args);
    }
}
