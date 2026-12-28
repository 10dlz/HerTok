/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.widget.Toast;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Approved HerTok master icon + 8 curated material/color varieties bundled in assets/hertok_icons/.
 * Supports instant preview inside Studio and pinning adaptive launcher icons via ShortcutManager.
 */
public final class HerAppIcons {
    public static final class Variant {
        public final String id;
        public final String title;
        public final String subtitle;
        public final int accentSwatch;

        public Variant(String id, String title, String subtitle, int accentSwatch) {
            this.id = id;
            this.title = title;
            this.subtitle = subtitle;
            this.accentSwatch = accentSwatch;
        }

        public String getSubtitle() {
            String s = localizedSubtitle(id);
            return s.isEmpty() ? subtitle : s;
        }
    }

    public static String localizedSubtitle(String id) {
        if (id == null) return "";
        switch (id) {
            case "classic": return HerLang.tr("Оригинальный фиолетовый", "Original violet");
            case "liquid_glass": return HerLang.tr("Глубокий сапфир iOS 26", "Deep iOS 26 sapphire");
            case "titanium": return HerLang.tr("Матовый графит", "Matte graphite");
            case "crimson": return HerLang.tr("Бархатный кармин", "Velvet carmine");
            case "sunset": return HerLang.tr("Тёплая бронза", "Warm bronze");
            case "arctic": return HerLang.tr("Светлая керамика", "Light ceramic");
            case "neon_cyan": return HerLang.tr("Неоновый аквамарин", "Neon aquamarine");
            case "obsidian": return HerLang.tr("Чёрный обсидиан и золото", "Obsidian black & gold");
            default: return "";
        }
    }

    public static final Variant[] VARIANTS = new Variant[]{
            new Variant("classic", "Classic Violet", localizedSubtitle("classic"), 0xFF4D2378),
            new Variant("liquid_glass", "Liquid Sapphire", localizedSubtitle("liquid_glass"), 0xFF2860B8),
            new Variant("titanium", "Titanium Matte", localizedSubtitle("titanium"), 0xFF3E4452),
            new Variant("crimson", "Crimson Velvet", localizedSubtitle("crimson"), 0xFF9E224A),
            new Variant("sunset", "Sunset Bronze", localizedSubtitle("sunset"), 0xFFC45C2E),
            new Variant("arctic", "Arctic Ceramic", localizedSubtitle("arctic"), 0xFFD9E6F5),
            new Variant("neon_cyan", "Cyber Azure", localizedSubtitle("neon_cyan"), 0xFF1A91A8),
            new Variant("obsidian", "Obsidian Gold", localizedSubtitle("obsidian"), 0xFFC9A24B)
    };

    private static final Map<String, Bitmap> PREVIEW_CACHE = new ConcurrentHashMap<>();

    private HerAppIcons() {}

    public static Variant findById(String id) {
        if (id != null) {
            for (Variant v : VARIANTS) {
                if (v.id.equals(id)) return v;
            }
        }
        return VARIANTS[0];
    }

    public static Bitmap loadPreview(Context ctx, String id) {
        if (ctx == null) return null;
        Variant v = findById(id);
        Bitmap cached = PREVIEW_CACHE.get(v.id);
        if (cached != null && !cached.isRecycled()) return cached;
        try (InputStream is = ctx.getAssets().open("hertok_icons/" + v.id + ".png")) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bmp = BitmapFactory.decodeStream(is, null, opts);
            if (bmp != null) {
                PREVIEW_CACHE.put(v.id, bmp);
                return bmp;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * Saves chosen variant for Studio branding and offers pinning an adaptive launcher icon
     * directly onto the Android Home Screen (API 26+) without breaking package signatures or resources.arsc.
     */
    public static boolean pinLauncherIcon(Context ctx, String variantId) {
        if (ctx == null) return false;
        Variant v = findById(variantId);
        HerTokConfig.setAppIconVariant(v.id);
        Bitmap raw = loadPreview(ctx, v.id);
        if (raw == null) {
            Toast.makeText(ctx, HerLang.trFmt("Иконка «%s» применена в Studio", "Icon \"%s\" applied in Studio", v.title), Toast.LENGTH_SHORT).show();
            return false;
        }
        if (Build.VERSION.SDK_INT < 26) {
            Toast.makeText(ctx, HerLang.tr("Иконка применена в Studio (ярлык рабочего стола требует Android 8+)",
                    "Icon applied in Studio (home screen shortcut requires Android 8+)"), Toast.LENGTH_LONG).show();
            return false;
        }
        try {
            ShortcutManager sm = ctx.getSystemService(ShortcutManager.class);
            if (sm == null || !sm.isRequestPinShortcutSupported()) {
                Toast.makeText(ctx, HerLang.tr("Лаунчер не поддерживает установку ярлыков; иконка применена в Studio",
                        "Launcher does not support pinned shortcuts; icon applied in Studio"), Toast.LENGTH_LONG).show();
                return false;
            }
            Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(ctx.getPackageName());
            if (launch == null) {
                launch = new Intent(ctx, HerTokStudioActivity.class);
            }
            launch.setAction(Intent.ACTION_MAIN);
            launch.addCategory(Intent.CATEGORY_LAUNCHER);

            // Pad slightly inside 108dp adaptive safe zone so launcher masks never clip the medallion
            int sz = 256;
            Bitmap padded = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(padded);
            c.drawColor(v.accentSwatch);
            int pad = Math.round(sz * 0.14f);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(raw, null, new android.graphics.Rect(pad, pad, sz - pad, sz - pad), p);

            Icon icon = Icon.createWithAdaptiveBitmap(padded);
            ShortcutInfo info = new ShortcutInfo.Builder(ctx, "hertok_icon_" + v.id)
                    .setShortLabel("HerTok")
                    .setLongLabel("HerTok (" + v.title + ")")
                    .setIcon(icon)
                    .setIntent(launch)
                    .build();
            sm.requestPinShortcut(info, null);
            Toast.makeText(ctx, HerLang.trFmt("Подтвердите добавление иконки «%s» на рабочий стол",
                    "Confirm adding \"%s\" icon to home screen", v.title), Toast.LENGTH_LONG).show();
            return true;
        } catch (Throwable t) {
            Toast.makeText(ctx, HerLang.tr("Иконка выбрана в Studio: ", "Icon selected in Studio: ") + t.getMessage(), Toast.LENGTH_SHORT).show();
            return false;
        }
    }
}
