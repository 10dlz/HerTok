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
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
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
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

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
    private static final int TAG_LOTTIE_HOOKED = 0x48544C54;
    private static final int TAG_DIGG_PREDRAW_HOOKED = 0x48544450;
    private static final int TAG_BOUND_AID = 0x48544241;
    private static final int TAG_BOUND_LIKED = 0x4854424C;
    private static final int ID_DIGG_VIEW = 0x7f0a21f2;
    private static volatile long sLastSweepMs = 0L;
    private static volatile Field sTuxIconCslField;
    private static volatile Field sTuxIconColorField;
    private static volatile Method sTuxIconTintMethod;
    private static volatile boolean sLottieInitDone = false;
    private static volatile Class<?> sLottieBaseCls;
    private static volatile Constructor<?> sKeyPathCtor;
    private static volatile Method sAddValueCallbackMethod;
    private static volatile Method sLottieCancelMethod;
    private static volatile Method sLottieIsAnimMethod;
    private static volatile Field sLottieAnimNameField;
    private static volatile Field sFrameStartField;
    private static volatile Field sFrameEndField;
    private static volatile Field sFrameProgField;
    private static volatile Object sLottieCallbackProxy;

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
        int target = ensureWhiteTextReadable(resolveAccentColor());
        return alpha | (target & 0x00FFFFFF);
    }

    /**
     * Darkens overly bright pastel Material You accents (like Pixel Lime #C8E86B) solely
     * when remapping TikTok's pink fills meant for white text ("Подписаться", "Закреплено"),
     * keeping the exact same hue while guaranteeing readable contrast.
     */
    private static int ensureWhiteTextReadable(int color) {
        float lum = HerTokTheme.luminance(color);
        if (lum <= 0.56f) return color;
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        float factor = 0.54f / lum;
        hsv[2] = Math.max(0.32f, Math.min(0.68f, hsv[2] * factor));
        hsv[1] = Math.min(0.88f, hsv[1] * 1.12f);
        return Color.HSVToColor(Color.alpha(color), hsv);
    }

    public static Integer remapColorObject(Integer argb) {
        if (argb == null || !HerTokConfig.isAccentEnabled()) return argb;
        int orig = argb.intValue();
        int remapped = remapColor(orig);
        return remapped == orig ? argb : Integer.valueOf(remapped);
    }

    public static Drawable tintLikedHeartDrawable(Drawable drawable) {
        if (drawable == null) return null;
        if (drawable instanceof AccentHeartDrawable) return drawable;
        try {
            return new AccentHeartDrawable(drawable.mutate());
        } catch (Throwable ignored) {
            try {
                if (HerTokConfig.isAccentEnabled()) {
                    Drawable d = drawable.mutate();
                    d.setColorFilter(new PorterDuffColorFilter(resolveAccentColor(), PorterDuff.Mode.SRC_IN));
                    return d;
                }
            } catch (Throwable ignored2) {
            }
            return drawable;
        }
    }

    /**
     * Wraps only the selected-state heart drawable so TikTok's
     * StateListDrawable resets in X.08uT.LJI cannot strip its accent filter
     * and the unselected state stays pure white with zero sticky ImageView filter.
     */
    private static final class AccentHeartDrawable extends DrawableWrapper {
        private int lastColor = 0;
        private PorterDuffColorFilter filter;

        AccentHeartDrawable(Drawable dr) {
            super(dr);
            syncFilter();
        }

        private void syncFilter() {
            Drawable inner = getDrawable();
            if (inner == null) return;
            if (!HerTokConfig.isAccentEnabled()) {
                if (filter != null) {
                    filter = null;
                    lastColor = 0;
                    inner.clearColorFilter();
                }
                return;
            }
            int c = resolveAccentColor();
            if (filter == null || lastColor != c) {
                lastColor = c;
                filter = new PorterDuffColorFilter(c, PorterDuff.Mode.SRC_IN);
            }
            inner.setColorFilter(filter);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            if (!HerTokConfig.isAccentEnabled()) {
                super.setColorFilter(colorFilter);
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public void setColorFilter(int color, PorterDuff.Mode mode) {
            if (!HerTokConfig.isAccentEnabled()) {
                super.setColorFilter(color, mode);
            }
        }

        @Override
        public void clearColorFilter() {
            if (!HerTokConfig.isAccentEnabled()) {
                super.clearColorFilter();
            }
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            syncFilter();
            super.draw(canvas);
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
        if (vg == null || depth > 10 || vg.getVisibility() == View.GONE) return;
        String cls = vg.getClass().getName();
        if (cls.startsWith("xyz.dlz10.hertok.")) return;
        // Skip dense profile/feed RecyclerView grids so opening profiles is instant
        if (depth >= 4 && cls.contains("RecyclerView")) return;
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
            if ("X.08uT".equals(iv.getClass().getName())) {
                Object bl = iv.getTag(TAG_BOUND_LIKED);
                boolean liked = (bl instanceof Boolean) ? (Boolean) bl : iv.isSelected();
                syncDiggHeartAccent(iv, liked);
                return;
            }
            tintLottieView(iv);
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
            int[] cols = gd.getColors();
            if (cols != null && cols.length >= 2) {
                boolean touched = false;
                int[] next = new int[cols.length];
                for (int i = 0; i < cols.length; i++) {
                    next[i] = remapColor(cols[i]);
                    if (next[i] != cols[i]) touched = true;
                }
                if (touched) {
                    ((GradientDrawable) gd.mutate()).setColors(next);
                    host.invalidate();
                }
            }
            return;
        }
        if (d instanceof LayerDrawable) {
            LayerDrawable ld = (LayerDrawable) d;
            for (int i = 0; i < ld.getNumberOfLayers(); i++) {
                tintPinkDrawable(ld.getDrawable(i), target, host);
            }
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && d instanceof DrawableWrapper) {
            Drawable inner = ((DrawableWrapper) d).getDrawable();
            if (inner != null && inner != d) {
                tintPinkDrawable(inner, target, host);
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

    public static void syncDiggHeartBind(Object assemObj, Object paramsObj) {
        ImageView iv = resolveDiggImageView(assemObj);
        if (iv == null) return;
        Object aweme = extractAweme(paramsObj);
        if (aweme == null) aweme = extractAwemeFromAssem(assemObj);
        String aid = extractAid(aweme);
        boolean liked = resolveAwemeLiked(aweme, false);
        Object prevAid = iv.getTag(TAG_BOUND_AID);
        boolean switched = !aid.isEmpty() && !aid.equals(prevAid);
        iv.setTag(TAG_BOUND_AID, aid);
        iv.setTag(TAG_BOUND_LIKED, Boolean.valueOf(liked));
        iv.setSelected(liked);
        if (!liked) {
            if (switched) cancelLottieIfPlaying(iv);
            if (iv.getColorFilter() != null) iv.clearColorFilter();
            if (iv.getImageTintList() != null) iv.setImageTintList(null);
        }
        syncDiggHeartAccent(iv, liked);
    }

    public static void syncDiggHeartToggle(Object assemObj) {
        ImageView iv = resolveDiggImageView(assemObj);
        if (iv == null) return;
        Object aweme = extractAwemeFromAssem(assemObj);
        if (aweme == null) return;
        String aid = extractAid(aweme);
        boolean liked = resolveAwemeLiked(aweme, iv.isSelected());
        if (!aid.isEmpty()) iv.setTag(TAG_BOUND_AID, aid);
        iv.setTag(TAG_BOUND_LIKED, Boolean.valueOf(liked));
        iv.setSelected(liked);
        if (!liked) {
            cancelLottieIfPlaying(iv);
            if (iv.getColorFilter() != null) iv.clearColorFilter();
        }
        syncDiggHeartAccent(iv, liked);
    }

    public static void syncDiggHeartAweme(Object viewObj, Object awemeObj) {
        if (!(viewObj instanceof ImageView)) return;
        ImageView iv = (ImageView) viewObj;
        String incomingAid = extractAid(awemeObj);
        Object boundAid = iv.getTag(TAG_BOUND_AID);
        if (boundAid instanceof String && !((String) boundAid).isEmpty()
                && !incomingAid.isEmpty() && !boundAid.equals(incomingAid)) {
            // Reject stale recycled animation callbacks (e.g. LX/19b9) holding the previous Aweme.
            Object bl = iv.getTag(TAG_BOUND_LIKED);
            boolean keepLiked = (bl instanceof Boolean) && (Boolean) bl;
            iv.setSelected(keepLiked);
            if (!keepLiked && iv.getColorFilter() != null) iv.clearColorFilter();
            syncDiggHeartAccent(iv, keepLiked);
            return;
        }
        boolean liked = awemeObj != null ? resolveAwemeLiked(awemeObj, iv.isSelected()) : iv.isSelected();
        if (!incomingAid.isEmpty()) iv.setTag(TAG_BOUND_AID, incomingAid);
        iv.setTag(TAG_BOUND_LIKED, Boolean.valueOf(liked));
        iv.setSelected(liked);
        syncDiggHeartAccent(iv, liked);
    }

    private static ImageView resolveDiggImageView(Object assemObj) {
        if (assemObj == null) return null;
        try {
            Method m = assemObj.getClass().getMethod("getContentView");
            Object cv = m.invoke(assemObj);
            if (cv instanceof View) {
                View v = ((View) cv).findViewById(ID_DIGG_VIEW);
                if (v instanceof ImageView) return (ImageView) v;
            }
        } catch (Throwable t) {
            HerLog.w("HerTokAccent", "resolveDiggImageView failed", t);
        }
        return null;
    }

    private static Object extractAwemeFromAssem(Object assemObj) {
        if (assemObj == null) return null;
        try {
            Field f = findField(assemObj.getClass(), "cellProxy");
            if (f != null) {
                Object proxy = f.get(assemObj);
                if (proxy != null) {
                    Field fLl = findField(proxy.getClass(), "LL");
                    if (fLl != null) return extractAweme(fLl.get(proxy));
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerTokAccent", "extractAwemeFromAssem failed", t);
        }
        return null;
    }

    private static Object extractAweme(Object paramsOrAweme) {
        if (paramsOrAweme == null) return null;
        if ("com.ss.android.ugc.aweme.feed.model.Aweme".equals(paramsOrAweme.getClass().getName())) {
            return paramsOrAweme;
        }
        try {
            Method m = paramsOrAweme.getClass().getMethod("getAweme");
            Object a = m.invoke(paramsOrAweme);
            if (a != null) return a;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String extractAid(Object awemeObj) {
        if (awemeObj == null) return "";
        try {
            Method m = awemeObj.getClass().getMethod("getAid");
            Object res = m.invoke(awemeObj);
            return res instanceof String ? (String) res : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean resolveAwemeLiked(Object awemeObj, boolean fallback) {
        if (awemeObj == null) return fallback;
        try {
            Method m = awemeObj.getClass().getMethod("getUserDigg");
            Object res = m.invoke(awemeObj);
            if (res instanceof Number) {
                return ((Number) res).intValue() == 1;
            }
        } catch (Throwable ignored) {
        }
        try {
            Method m = awemeObj.getClass().getMethod("isLike");
            Object res = m.invoke(awemeObj);
            if (res instanceof Boolean) return (Boolean) res;
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static Field findField(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static void cancelLottieIfPlaying(ImageView iv) {
        if (iv == null || !ensureLottieReflection(iv.getClass().getClassLoader())) return;
        if (sLottieBaseCls == null || !sLottieBaseCls.isInstance(iv)) return;
        try {
            boolean playing = sLottieIsAnimMethod != null
                    && Boolean.TRUE.equals(sLottieIsAnimMethod.invoke(iv));
            if (playing && sLottieCancelMethod != null) {
                sLottieCancelMethod.invoke(iv);
            }
        } catch (Throwable t) {
            HerLog.w("HerTokAccent", "cancelLottieIfPlaying failed", t);
        }
    }

    public static void syncDiggHeartAccent(Object viewObj, boolean liked) {
        if (!(viewObj instanceof ImageView)) return;
        final ImageView iv = (ImageView) viewObj;
        HerGlassEngine.onDiggHookState(iv, liked);
        if (HerGlassEngine.isRailGlassIconActiveFor(iv)) {
            if (iv.getColorFilter() != null) iv.clearColorFilter();
            return;
        }
        ensureDiggPreDrawGuard(iv);
        tintLottieView(iv);
        Drawable d = iv.getDrawable();
        if (!liked || !HerTokConfig.isAccentEnabled() || (d instanceof StateListDrawable) || isJsonLottieActive(iv)) {
            if (iv.getColorFilter() != null) {
                iv.clearColorFilter();
            }
            return;
        }
        iv.setColorFilter(new PorterDuffColorFilter(resolveAccentColor(), PorterDuff.Mode.SRC_IN));
    }

    private static boolean isJsonLottieActive(ImageView iv) {
        try {
            if (sLottieAnimNameField != null && sLottieBaseCls != null && sLottieBaseCls.isInstance(iv)) {
                Object raw = sLottieAnimNameField.get(iv);
                if (raw instanceof String && ((String) raw).endsWith(".json")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void ensureDiggPreDrawGuard(final ImageView iv) {
        if (iv == null || iv.getTag(TAG_DIGG_PREDRAW_HOOKED) != null) return;
        iv.setTag(TAG_DIGG_PREDRAW_HOOKED, Boolean.TRUE);
        iv.getViewTreeObserver().addOnPreDrawListener(() -> {
            if (iv.getColorFilter() != null) {
                Drawable dr = iv.getDrawable();
                boolean boundUnliked = Boolean.FALSE.equals(iv.getTag(TAG_BOUND_LIKED));
                if (boundUnliked || !HerTokConfig.isAccentEnabled() || (dr instanceof StateListDrawable) || isJsonLottieActive(iv)) {
                    iv.clearColorFilter();
                }
            }
            return true;
        });
    }

    public static void tintLottieView(Object viewObj) {
        if (!(viewObj instanceof ImageView)) return;
        ImageView iv = (ImageView) viewObj;
        if (HerGlassEngine.isRailGlassIconActiveFor(iv)) return;
        if (!HerTokConfig.isAccentEnabled()) return;
        if (!ensureLottieReflection(iv.getClass().getClassLoader())) return;
        if (sLottieBaseCls == null || !sLottieBaseCls.isInstance(iv)) return;
        if (iv.getTag(TAG_LOTTIE_HOOKED) != null) return;
        try {
            String animName = null;
            if (sLottieAnimNameField != null) {
                Object raw = sLottieAnimNameField.get(iv);
                if (raw instanceof String) animName = (String) raw;
            }
            String clsName = iv.getClass().getName();
            boolean isFeedAction = "X.08uS".equals(clsName) || "X.08uT".equals(clsName);
            boolean isNamedUi = animName != null && (animName.contains("follow")
                    || animName.contains("like") || animName.contains("digg") || animName.contains("heart"));
            if (!isFeedAction && !isNamedUi) return;

            Object kp = sKeyPathCtor.newInstance((Object) new String[]{"**"});
            sAddValueCallbackMethod.invoke(iv, kp, Integer.valueOf(1), sLottieCallbackProxy);
            sAddValueCallbackMethod.invoke(iv, kp, Integer.valueOf(2), sLottieCallbackProxy);
            iv.setTag(TAG_LOTTIE_HOOKED, Boolean.TRUE);
        } catch (Throwable ignored) {
        }
    }

    private static boolean ensureLottieReflection(ClassLoader cl) {
        if (sLottieInitDone) return sAddValueCallbackMethod != null;
        sLottieInitDone = true;
        if (cl == null) cl = HerTokAccent.class.getClassLoader();
        try {
            Class<?> base = Class.forName("X.01e3", false, cl);
            Class<?> kpCls = Class.forName("p8.e", false, cl);
            Class<?> cbCls = Class.forName("X.01KD", false, cl);
            Class<?> frameCls = Class.forName("X.01KA", false, cl);
            Constructor<?> kpCtor = kpCls.getConstructor(String[].class);
            Method addCb = base.getMethod("addValueCallback", kpCls, Object.class, cbCls);
            Field animField = base.getDeclaredField("animationName");
            animField.setAccessible(true);
            Field fStart = frameCls.getField("LIZJ");
            Field fEnd = frameCls.getField("LIZLLL");
            Field fProg = frameCls.getField("LJFF");
            Object proxy = Proxy.newProxyInstance(cl, new Class<?>[]{cbCls}, (p, m, args) -> {
                if (m.getDeclaringClass() == Object.class) {
                    String mn = m.getName();
                    if ("hashCode".equals(mn)) return System.identityHashCode(p);
                    if ("equals".equals(mn)) return Boolean.valueOf(args != null && args.length > 0 && p == args[0]);
                    if ("toString".equals(mn)) return "HerTokLottieAccentCb";
                }
                if (args == null || args.length == 0 || args[0] == null) return null;
                Object fi = args[0];
                Object sObj = fStart.get(fi);
                Object eObj = fEnd.get(fi);
                if (!(sObj instanceof Integer) || !(eObj instanceof Integer)) return sObj;
                int s = (Integer) sObj;
                int e = (Integer) eObj;
                int ms = remapColor(s);
                int me = remapColor(e);
                if (ms == s && me == e) {
                    return lerpColor(s, e, fProg.getFloat(fi));
                }
                return lerpColor(ms, me, fProg.getFloat(fi));
            });
            sLottieBaseCls = base;
            sKeyPathCtor = kpCtor;
            sAddValueCallbackMethod = addCb;
            try {
                sLottieCancelMethod = base.getMethod("cancelAnimation");
            } catch (Throwable ignored) {
            }
            try {
                sLottieIsAnimMethod = base.getMethod("isAnimating");
            } catch (Throwable ignored) {
            }
            sLottieAnimNameField = animField;
            sFrameStartField = fStart;
            sFrameEndField = fEnd;
            sFrameProgField = fProg;
            sLottieCallbackProxy = proxy;
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static int lerpColor(int s, int e, float t) {
        if (s == e || t <= 0f) return s;
        if (t >= 1f) return e;
        int a = Math.round(Color.alpha(s) + (Color.alpha(e) - Color.alpha(s)) * t);
        int r = Math.round(Color.red(s) + (Color.red(e) - Color.red(s)) * t);
        int g = Math.round(Color.green(s) + (Color.green(e) - Color.green(s)) * t);
        int b = Math.round(Color.blue(s) + (Color.blue(e) - Color.blue(s)) * t);
        return Color.argb(a, r, g, b);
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
