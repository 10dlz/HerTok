/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.api;

/**
 * Declarative setting descriptor for HerTok plugins.
 * Studio automatically renders these descriptors in the active UI theme
 * (iOS 26 Liquid Glass, Material You 3, or Minimal) and persists values
 * into the plugin's isolated SharedPreferences.
 */
public final class HerSettingSpec {
    public static final int TYPE_TOGGLE = 1;
    public static final int TYPE_SLIDER = 2;
    public static final int TYPE_CHOICE = 3;
    public static final int TYPE_TEXT = 4;
    public static final int TYPE_ACTION = 5;
    public static final int TYPE_HEADER = 6;

    public final int type;
    public final String key;
    public final String title;
    public final String subtitle;
    public final boolean defaultBool;
    public final int defaultInt;
    public final int minInt;
    public final int maxInt;
    public final int stepInt;
    public final String unit;
    public final String defaultString;
    public final String[] choiceValues;
    public final String[] choiceLabels;
    public final Runnable action;

    private HerSettingSpec(
            int type,
            String key,
            String title,
            String subtitle,
            boolean defaultBool,
            int defaultInt,
            int minInt,
            int maxInt,
            int stepInt,
            String unit,
            String defaultString,
            String[] choiceValues,
            String[] choiceLabels,
            Runnable action) {
        this.type = type;
        this.key = key != null ? key : "";
        this.title = title != null ? title : "";
        this.subtitle = subtitle != null ? subtitle : "";
        this.defaultBool = defaultBool;
        this.defaultInt = defaultInt;
        this.minInt = minInt;
        this.maxInt = maxInt;
        this.stepInt = Math.max(1, stepInt);
        this.unit = unit != null ? unit : "";
        this.defaultString = defaultString != null ? defaultString : "";
        this.choiceValues = choiceValues != null ? choiceValues : new String[0];
        this.choiceLabels = choiceLabels != null ? choiceLabels : new String[0];
        this.action = action;
    }

    public static HerSettingSpec header(String title) {
        return new HerSettingSpec(TYPE_HEADER, "", title, "", false, 0, 0, 0, 1, "", "", null, null, null);
    }

    public static HerSettingSpec toggle(String key, String title, String subtitle, boolean def) {
        return new HerSettingSpec(TYPE_TOGGLE, key, title, subtitle, def, 0, 0, 0, 1, "", "", null, null, null);
    }

    public static HerSettingSpec slider(
            String key, String title, String subtitle, int min, int max, int step, int def, String unit) {
        return new HerSettingSpec(TYPE_SLIDER, key, title, subtitle, false, def, min, max, step, unit, "", null, null, null);
    }

    public static HerSettingSpec choice(
            String key, String title, String subtitle, String[] values, String[] labels, String def) {
        return new HerSettingSpec(TYPE_CHOICE, key, title, subtitle, false, 0, 0, 0, 1, "", def, values, labels, null);
    }

    public static HerSettingSpec text(String key, String title, String subtitle, String def) {
        return new HerSettingSpec(TYPE_TEXT, key, title, subtitle, false, 0, 0, 0, 1, "", def, null, null, null);
    }

    public static HerSettingSpec action(String key, String title, String subtitle, Runnable action) {
        return new HerSettingSpec(TYPE_ACTION, key, title, subtitle, false, 0, 0, 0, 1, "", "", null, null, action);
    }
}
