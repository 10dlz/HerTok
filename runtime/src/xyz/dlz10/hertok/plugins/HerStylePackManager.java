/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.json.JSONObject;
import xyz.dlz10.hertok.HerLang;
import xyz.dlz10.hertok.HerTokConfig;

/**
 * Safe code-free custom UI style packs (.htui).
 * Controls geometry, glass optics, motion spring, and base visual language
 * (glass / material / minimal) without executing any code.
 */
public final class HerStylePackManager {
    public static final int FORMAT_VERSION = 1;
    public static final int MAX_BYTES = 32 * 1024;
    private static final String DIR_NAME = "hertok_styles";

    public static final class StylePack {
        public final String id;
        public final String name;
        public final String author;
        public final String description;
        public final String base;       // "glass" | "material" | "minimal"
        public final int cornerCardDp;
        public final int cornerInnerDp;
        public final int cornerSheetDp;
        public final int cornerDockDp;  // -1 = full pill
        public final int groupGapDp;
        public final float glassBlur;        // 0..4
        public final float glassTintAlpha;   // 0..1
        public final float glassRefraction;  // 0..2
        public final float glassRimAlpha;    // 0..1
        public final int motionDurationMs;   // 60..800
        public final float motionBounce;     // 0..3
        public final float pressScale;       // 0.92..1.05
        public final boolean neutralSurface;

        public StylePack(
                String id, String name, String author, String description, String base,
                int cornerCardDp, int cornerInnerDp, int cornerSheetDp, int cornerDockDp,
                int groupGapDp, float glassBlur, float glassTintAlpha, float glassRefraction,
                float glassRimAlpha, int motionDurationMs, float motionBounce, float pressScale,
                boolean neutralSurface) {
            this.id = id;
            this.name = name;
            this.author = author;
            this.description = description;
            this.base = base;
            this.cornerCardDp = clampInt(cornerCardDp, 0, 36);
            this.cornerInnerDp = clampInt(cornerInnerDp, 0, 24);
            this.cornerSheetDp = clampInt(cornerSheetDp, 0, 40);
            this.cornerDockDp = cornerDockDp < 0 ? -1 : clampInt(cornerDockDp, 0, 40);
            this.groupGapDp = clampInt(groupGapDp, 0, 14);
            this.glassBlur = clampFloat(glassBlur, 0f, 4f);
            this.glassTintAlpha = clampFloat(glassTintAlpha, 0f, 1f);
            this.glassRefraction = clampFloat(glassRefraction, 0f, 2f);
            this.glassRimAlpha = clampFloat(glassRimAlpha, 0f, 1f);
            this.motionDurationMs = clampInt(motionDurationMs, 60, 800);
            this.motionBounce = clampFloat(motionBounce, 0f, 3f);
            this.pressScale = clampFloat(pressScale, 0.92f, 1.05f);
            this.neutralSurface = neutralSurface;
        }

        public JSONObject toJson() throws Exception {
            JSONObject root = new JSONObject();
            root.put("htui", FORMAT_VERSION);
            root.put("id", id);
            root.put("name", name);
            root.put("author", author);
            root.put("description", description);
            root.put("base", base);
            JSONObject c = new JSONObject();
            c.put("card", cornerCardDp);
            c.put("inner", cornerInnerDp);
            c.put("sheet", cornerSheetDp);
            c.put("dock", cornerDockDp);
            root.put("corners", c);
            root.put("gap", groupGapDp);
            JSONObject opt = new JSONObject();
            opt.put("blur", glassBlur);
            opt.put("tint", glassTintAlpha);
            opt.put("refraction", glassRefraction);
            opt.put("rim", glassRimAlpha);
            root.put("optics", opt);
            JSONObject m = new JSONObject();
            m.put("duration", motionDurationMs);
            m.put("bounce", motionBounce);
            m.put("press", pressScale);
            root.put("motion", m);
            root.put("neutral", neutralSurface);
            return root;
        }
    }

    private static volatile List<StylePack> sCache;
    private static volatile StylePack sActivePack;

    private HerStylePackManager() {}

    public static StylePack parse(String rawJson) throws IllegalArgumentException {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            throw new IllegalArgumentException(HerLang.tr("Пустой файл стиля .htui", "Empty .htui style file"));
        }
        if (rawJson.length() > MAX_BYTES) {
            throw new IllegalArgumentException(HerLang.tr("Файл .htui превышает лимит 32 КБ", ".htui file exceeds 32 KB limit"));
        }
        try {
            JSONObject o = new JSONObject(rawJson);
            int ver = o.optInt("htui", 1);
            if (ver > FORMAT_VERSION) {
                throw new IllegalArgumentException(HerLang.tr("Требуется более новая версия HerTok для .htui v", "Newer HerTok version required for .htui v") + ver);
            }
            String name = o.optString("name", "").trim();
            if (name.isEmpty()) throw new IllegalArgumentException(HerLang.tr("В .htui отсутствует поле name", "Missing name field in .htui"));
            if (name.length() > 40) name = name.substring(0, 40);
            String base = o.optString("base", "glass").trim().toLowerCase();
            if (!"glass".equals(base) && !"material".equals(base) && !"minimal".equals(base)) {
                throw new IllegalArgumentException(HerLang.tr("Неизвестная основа стиля: ", "Unknown style base: ") + base);
            }
            String id = HerPluginManifest.sanitizeId(o.optString("id", "style." + name));
            if (id.isEmpty()) id = "style.custom";
            String author = o.optString("author", "HerTok").trim();
            String desc = o.optString("description", "").trim();

            boolean isGlass = "glass".equals(base);
            boolean isMin = "minimal".equals(base);
            JSONObject c = o.optJSONObject("corners");
            JSONObject opt = o.optJSONObject("optics");
            JSONObject m = o.optJSONObject("motion");

            int card = c != null ? c.optInt("card", isGlass ? 24 : (isMin ? 14 : 20)) : (isGlass ? 24 : (isMin ? 14 : 20));
            int inner = c != null ? c.optInt("inner", isGlass ? 8 : 6) : (isGlass ? 8 : 6);
            int sheet = c != null ? c.optInt("sheet", 28) : 28;
            int dock = c != null ? c.optInt("dock", -1) : -1;
            int gap = o.optInt("gap", isGlass ? 1 : 2);

            float blur = opt != null ? (float) opt.optDouble("blur", isGlass ? 1.8 : 0.0) : (isGlass ? 1.8f : 0f);
            float tint = opt != null ? (float) opt.optDouble("tint", isGlass ? 0.34 : 0.96) : (isGlass ? 0.34f : 0.96f);
            float refr = opt != null ? (float) opt.optDouble("refraction", isGlass ? 1.0 : 0.0) : (isGlass ? 1.0f : 0f);
            float rim = opt != null ? (float) opt.optDouble("rim", isGlass ? 0.62 : 0.14) : (isGlass ? 0.62f : 0.14f);

            int dur = m != null ? m.optInt("duration", isGlass ? 280 : 210) : (isGlass ? 280 : 210);
            float bounce = m != null ? (float) m.optDouble("bounce", isGlass ? 1.2 : 0.0) : (isGlass ? 1.2f : 0f);
            float press = m != null ? (float) m.optDouble("press", isGlass ? 1.02 : 0.98) : (isGlass ? 1.02f : 0.98f);
            boolean neutral = o.optBoolean("neutral", isMin);

            return new StylePack(id, name, author, desc, base, card, inner, sheet, dock, gap,
                    blur, tint, refr, rim, dur, bounce, press, neutral);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalArgumentException(HerLang.tr("Ошибка JSON в .htui: ", "JSON error in .htui: ") + t.getMessage());
        }
    }

    private static File stylesDir(Context ctx) {
        File d = new File(ctx.getFilesDir(), DIR_NAME);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static StylePack install(Context ctx, String rawJson) throws Exception {
        StylePack pack = parse(rawJson);
        File f = new File(stylesDir(ctx), pack.id + ".htui");
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(pack.toJson().toString(2).getBytes(StandardCharsets.UTF_8));
        }
        sCache = null;
        HerPluginLog.add("style.htui", "INFO", HerLang.trFmt("Установлен стиль %s (%s)", "Installed style %s (%s)", pack.name, pack.base));
        return pack;
    }

    public static boolean remove(Context ctx, String styleId) {
        if (ctx == null || styleId == null) return false;
        File f = new File(stylesDir(ctx), HerPluginManifest.sanitizeId(styleId) + ".htui");
        boolean ok = f.exists() && f.delete();
        if (styleId.equals(HerTokConfig.getActiveStylePackId())) {
            HerTokConfig.setActiveStylePackId("");
            sActivePack = null;
        }
        sCache = null;
        return ok;
    }

    public static List<StylePack> listInstalled(Context ctx) {
        if (ctx == null) return Collections.emptyList();
        List<StylePack> cached = sCache;
        if (cached != null) return cached;
        List<StylePack> list = new ArrayList<>();
        File dir = stylesDir(ctx);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.isFile() || !f.getName().endsWith(".htui") || f.length() > MAX_BYTES) continue;
                try {
                    byte[] buf = new byte[(int) f.length()];
                    try (FileInputStream fis = new FileInputStream(f)) {
                        int n = fis.read(buf);
                        if (n > 0) list.add(parse(new String(buf, 0, n, StandardCharsets.UTF_8)));
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        Collections.sort(list, Comparator.comparing(a -> a.name.toLowerCase()));
        sCache = Collections.unmodifiableList(list);
        return sCache;
    }

    public static StylePack getActive(Context ctx) {
        String id = HerTokConfig.getActiveStylePackId();
        if (id == null || id.isEmpty()) {
            sActivePack = null;
            return null;
        }
        StylePack cur = sActivePack;
        if (cur != null && id.equals(cur.id)) return cur;
        for (StylePack p : listInstalled(ctx)) {
            if (id.equals(p.id)) {
                sActivePack = p;
                return p;
            }
        }
        return null;
    }

    public static void applyPack(Context ctx, StylePack pack) {
        if (pack == null) {
            HerTokConfig.setActiveStylePackId("");
            sActivePack = null;
            return;
        }
        HerTokConfig.setActiveStylePackId(pack.id);
        HerTokConfig.setUiStyle(pack.base);
        HerTokConfig.setDesignMode("glass".equals(pack.base) ? "glass" : ("minimal".equals(pack.base) ? "minimal" : "material"));
        HerTokConfig.setGlassAlpha(Math.round(pack.glassTintAlpha * 100f));
        HerTokConfig.setGlassRadiusDp(pack.cornerCardDp);
        sActivePack = pack;
    }

    public static String exportCurrentAsHtuiJson(String styleName) {
        String base = HerTokConfig.getUiStyle();
        boolean isGlass = "glass".equalsIgnoreCase(base);
        StylePack snap = new StylePack(
                "custom." + HerPluginManifest.sanitizeId(styleName),
                styleName,
                "HerTok User",
                HerLang.tr("Экспорт текущего оформления HerTok v3.2.1", "Exported current HerTok v3.2.1 theme"),
                isGlass ? "glass" : ("minimal".equalsIgnoreCase(base) ? "minimal" : "material"),
                HerTokConfig.getGlassRadiusDp(),
                isGlass ? 8 : 6,
                28,
                -1,
                isGlass ? 1 : 2,
                isGlass ? 1.8f : 0f,
                HerTokConfig.getGlassAlpha() / 100f,
                isGlass ? 1.0f : 0f,
                isGlass ? 0.65f : 0.14f,
                isGlass ? 280 : 210,
                isGlass ? 1.2f : 0f,
                isGlass ? 1.02f : 0.98f,
                "minimal".equalsIgnoreCase(base));
        try {
            return snap.toJson().toString(2);
        } catch (Throwable ignored) {
            return "{}";
        }
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float clampFloat(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
