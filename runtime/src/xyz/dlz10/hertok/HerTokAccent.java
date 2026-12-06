/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Dynamic accent color mapping across icons, buttons, tags, hearts, switches,
 * inflated XML drawables, Tux color tokens, and system bars.
 */
public final class HerTokAccent {
    private static final int TIKTOK_PINK = 0xFFFE2C55;
    private static final int TIKTOK_CRIMSON = 0xFFEA284E;
    private static final int TIKTOK_MAGENTA = 0xFFFF004F;
    private static final int TIKTOK_ROSE = 0xFFFF1764;
    private static final int TIKTOK_CORAL = 0xFFFF3B5C;
    private static final int TIKTOK_VERMILION = 0xFFFF4C3A;
    private static final int TIKTOK_SCARLET = 0xFFE92747;
    private static final int TIKTOK_CANDY = 0xFFFF2D55;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int TAG_LAST_ACCENT = 0x48544143;
    private static volatile long sLastSweepMs = 0L;
    private static volatile Field sTuxIconCslField;
    private static volatile Field sTuxIconColorField;
    private static volatile Method sTuxIconTintMethod;

    private HerTokAccent() {}

    public static int resolveAccentColor() {
        if (!HerTokConfig.isAccentEnabled()) return TIKTOK_PINK;
        HerTokTheme t = HerTokTheme.resolve(HerTokConfig.getAppContext());
        return t.primaryAccent;
    }

    public static int remapColor(int argb) {
        if (!HerTokConfig.isAccentEnabled()) return argb;
        int alpha = argb & 0xFF000000;
        if (alpha == 0) return argb;
        if (!isTikTokBrandPink(argb)) return argb;
        int target = resolveAccentColor();
        return alpha | (target & 0x00FFFFFF);
    }

    public static Integer remapColorObject(Integer argb) {
        if (argb == null || !HerTokConfig.isAccentEnabled()) return argb;
        int orig = argb.intValue();
        int remapped = remapColor(orig);
        return remapped == orig ? argb : Integer.valueOf(remapped);
    }

    public static Drawable tintLikedHeartDrawable(Drawable drawable) {
        if (drawable == null || !HerTokConfig.isAccentEnabled()) return drawable;
        try {
            int target = resolveAccentColor();
            Drawable d = drawable.mutate();
            d.setColorFilter(new PorterDuffColorFilter(target, PorterDuff.Mode.SRC_IN));
            return d;
        } catch (Throwable ignored) {
            return drawable;
        }
    }

    public static ColorStateList remapColorStateList(ColorStateList csl) {
        if (csl == null || !HerTokConfig.isAccentEnabled()) return csl;
        try {
            int def = csl.getDefaultColor();
            if (!csl.isStateful() && isTikTokBrandPink(def)) {
                return ColorStateList.valueOf(remapColor(def));
            }
            Field colorsField = ColorStateList.class.getDeclaredField("mColors");
            colorsField.setAccessible(true);
            Object raw = colorsField.get(csl);
            if (raw instanceof int[]) {
                int[] orig = (int[]) raw;
                boolean changed = false;
                int[] updated = new int[orig.length];
                for (int i = 0; i < orig.length; i++) {
                    updated[i] = remapColor(orig[i]);
                    if (updated[i] != orig[i]) changed = true;
                }
                if (changed) {
                    Field statesField = ColorStateList.class.getDeclaredField("mStateSpecs");
                    statesField.setAccessible(true);
                    Object specsRaw = statesField.get(csl);
                    if (specsRaw instanceof int[][]) {
                        return new ColorStateList((int[][]) specsRaw, updated);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return isTikTokBrandPink(csl.getDefaultColor())
                ? ColorStateList.valueOf(remapColor(csl.getDefaultColor()))
                : csl;
    }

    public static ColorStateList valueOfColorStateList(int color) {
        return ColorStateList.valueOf(remapColor(color));
    }

    public static boolean isTikTokBrandPink(int argb) {
        int rgb = argb | 0xFF000000;
        if (rgb == TIKTOK_PINK || rgb == TIKTOK_CRIMSON || rgb == TIKTOK_MAGENTA || rgb == TIKTOK_ROSE
                || rgb == TIKTOK_CORAL || rgb == TIKTOK_VERMILION || rgb == TIKTOK_SCARLET || rgb == TIKTOK_CANDY) {
            return true;
        }
        int r = Color.red(argb);
        int g = Color.green(argb);
        int b = Color.blue(argb);
        return r >= 210 && g <= 108 && b >= 45 && b <= 170 && (r - g) >= 115;
    }

    public static void applyActivityAccentDebounced(Activity activity) {
        if (activity == null || activity.isFinishing() || !HerTokConfig.isAccentEnabled()) return;
        String cls = activity.getClass().getName();
        if (cls.contains("HerTokStudioActivity") || HerGlassEngine.isLiveActivityName(cls)) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastSweepMs < 400L) return;
        sLastSweepMs = now;
        final WeakReference<Activity> ref = new WeakReference<>(activity);
        MAIN.post(() -> {
            Activity a = ref.get();
            if (a != null && !a.isFinishing()) applyScreenAccent(a);
        });
        MAIN.postDelayed(() -> {
            Activity a = ref.get();
            if (a != null && !a.isFinishing()) applyScreenAccent(a);
        }, 420L);
    }

    public static void applyScreenAccent(Activity activity) {
        if (activity == null || activity.isFinishing() || !HerTokConfig.isAccentEnabled()) return;
        try {
            View root = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
            if (!(root instanceof ViewGroup)) return;
            int target = HerTokTheme.resolve(activity).primaryAccent;
            tintTreeRecursive((ViewGroup) root, target, 0);
        } catch (Throwable ignored) {
        }
    }

    private static void tintTreeRecursive(ViewGroup vg, int target, int depth) {
        if (vg == null || depth > 26 || vg.getVisibility() == View.GONE) return;
        if (vg.getClass().getName().startsWith("xyz.dlz10.hertok.")) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            if (ch == null || ch.getVisibility() == View.GONE) continue;
            if (ch.getClass().getName().startsWith("xyz.dlz10.hertok.")) continue;

            try {
                tintViewSingle(ch, target);
            } catch (Throwable ignored) {
            }

            if (ch instanceof ViewGroup) {
                tintTreeRecursive((ViewGroup) ch, target, depth + 1);
            }
        }
    }

    private static void tintViewSingle(View v, int target) {
        Drawable bg = v.getBackground();
        if (bg != null) {
            tintPinkDrawable(bg, target, v);
        }
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            ColorStateList csl = tv.getTextColors();
            if (csl != null && isTikTokBrandPink(tv.getCurrentTextColor())) {
                ColorStateList remapped = remapColorStateList(csl);
                if (remapped != csl) {
                    tv.setTextColor(remapped);
                } else {
                    tv.setTextColor(remapColor(tv.getCurrentTextColor()));
                }
            }
        }
        if (v instanceof ImageView) {
            ImageView iv = (ImageView) v;
            ColorStateList imgTint = iv.getImageTintList();
            if (imgTint != null && isTikTokBrandPink(imgTint.getDefaultColor())) {
                ColorStateList remapped = remapColorStateList(imgTint);
                if (remapped != imgTint) iv.setImageTintList(remapped);
            }
            Drawable d = iv.getDrawable();
            if (d != null) {
                tintPinkDrawable(d, target, iv);
            }
        }
        if (v instanceof ProgressBar) {
            ProgressBar pb = (ProgressBar) v;
            if (Build.VERSION.SDK_INT >= 21) {
                ColorStateList pt = pb.getProgressTintList();
                if (pt != null && isTikTokBrandPink(pt.getDefaultColor())) {
                    pb.setProgressTintList(ColorStateList.valueOf(target));
                }
            }
        }
    }

    private static void tintPinkDrawable(Drawable d, int target, View host) {
        if (d == null) return;
        String dName = d.getClass().getName();
        if ("com.bytedance.tux.drawable.TuxIconDrawable".equals(dName)) {
            tintTuxIconDrawable(d, target);
            return;
        }
        if (d instanceof ColorDrawable) {
            int col = ((ColorDrawable) d).getColor();
            if (isTikTokBrandPink(col) && (col & 0x00FFFFFF) != (target & 0x00FFFFFF)) {
                ((ColorDrawable) d.mutate()).setColor((col & 0xFF000000) | (target & 0x00FFFFFF));
                host.invalidate();
            }
            return;
        }
        if (d instanceof GradientDrawable && Build.VERSION.SDK_INT >= 24) {
            GradientDrawable gd = (GradientDrawable) d;
            ColorStateList solid = gd.getColor();
            if (solid != null && isTikTokBrandPink(solid.getDefaultColor())) {
                ((GradientDrawable) gd.mutate()).setColor(remapColorStateList(solid));
                host.invalidate();
            }
            return;
        }
        if (d instanceof StateListDrawable) {
            Drawable cur = d.getCurrent();
            if (cur != null && cur != d) {
                tintPinkDrawable(cur, target, host);
            }
        }
    }

    private static void tintTuxIconDrawable(Drawable d, int target) {
        try {
            if (sTuxIconColorField == null) {
                try {
                    Field f = d.getClass().getField("LJIILL");
                    f.setAccessible(true);
                    sTuxIconColorField = f;
                } catch (Throwable ignored) {
                }
            }
            if (sTuxIconCslField == null) {
                try {
                    Field f = d.getClass().getField("LJIIIZ");
                    f.setAccessible(true);
                    sTuxIconCslField = f;
                } catch (Throwable ignored) {
                }
            }
            if (sTuxIconTintMethod == null) {
                try {
                    Method m = d.getClass().getMethod("LJFF", int.class);
                    sTuxIconTintMethod = m;
                } catch (Throwable ignored) {
                }
            }
            if (sTuxIconColorField != null) {
                Object val = sTuxIconColorField.get(d);
                if (val instanceof Integer && isTikTokBrandPink((Integer) val)) {
                    int remapped = remapColor((Integer) val);
                    if (remapped != (Integer) val && sTuxIconTintMethod != null) {
                        sTuxIconTintMethod.invoke(d, remapped);
                    }
                }
            }
            if (sTuxIconCslField != null) {
                Object cslObj = sTuxIconCslField.get(d);
                if (cslObj instanceof ColorStateList) {
                    ColorStateList csl = (ColorStateList) cslObj;
                    if (isTikTokBrandPink(csl.getDefaultColor())) {
                        sTuxIconCslField.set(d, remapColorStateList(csl));
                        d.invalidateSelf();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    public static void applySystemBars(Activity activity) {
        if (activity == null || !HerTokConfig.isSysBars()) return;
        try {
            Window w = activity.getWindow();
            if (w == null) return;
            HerTokTheme t = HerTokTheme.resolve(activity);
            String cls = activity.getClass().getName();
            if (cls.contains("HerTokStudioActivity")) {
                w.setStatusBarColor(t.bgCanvas);
                w.setNavigationBarColor(t.bgCanvas);
                View decor = w.getDecorView();
                if (decor != null && Build.VERSION.SDK_INT >= 23) {
                    int flags = decor.getSystemUiVisibility();
                    if (!t.isDark) {
                        flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    } else {
                        flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        if (Build.VERSION.SDK_INT >= 26) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                    decor.setSystemUiVisibility(flags);
                }
            } else {
                w.setNavigationBarColor(Color.TRANSPARENT);
                if (Build.VERSION.SDK_INT >= 29) {
                    w.setNavigationBarContrastEnforced(false);
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
