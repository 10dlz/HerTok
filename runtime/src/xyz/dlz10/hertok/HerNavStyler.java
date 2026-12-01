/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * Customizable Liquid Glass, Pill, and Material You 3 bottom navigation dock for HerTok.
 * Supports hiding/reordering tabs, adjustable height & glass transparency, compact label mode,
 * live profile avatar + custom frame, and drag-lens physics.
 */
public final class HerNavStyler {
    private static final int HOME = 0;
    private static final int FRIENDS = 1;
    private static final int CREATE = 2;
    private static final int INBOX = 3;
    private static final int PROFILE = 4;
    private static final int OTHER = 5;

    private static final String[] FRIEND_WORDS = {"друзья", "friends", "друзі"};

    // Material Symbols Rounded vector outlines in standard 960x960 viewBox
    private static final String HOME_ON =
            "M160-200v-360q0-19 8.5-36t23.5-28l240-180q21-16 48-16t48 16l240 180q15 11 23.5 28t8.5 36v360q0 33-23"
                    + ".5 56.5T720-120H600q-17 0-28.5-11.5T560-160v-200q0-17-11.5-28.5T520-400h-80q-17 0-28.5 11.5T400-360v"
                    + "200q0 17-11.5 28.5T360-120H240q-33 0-56.5-23.5T160-200Z";
    private static final String HOME_OFF =
            "M240-200h120v-200q0-17 11.5-28.5T400-440h160q17 0 28.5 11.5T600-400v200h120v-360L480-740 240-560v360"
                    + "Zm-80 0v-360q0-19 8.5-36t23.5-28l240-180q21-16 48-16t48 16l240 180q15 11 23.5 28t8.5 36v360q0 33-23."
                    + "5 56.5T720-120H560q-17 0-28.5-11.5T520-160v-200h-80v200q0 17-11.5 28.5T400-120H240q-33 0-56.5-23.5T1"
                    + "60-200Zm320-270Z";
    private static final String FRIENDS_ON =
            "M40-272q0-34 17.5-62.5T104-378q62-31 126-46.5T360-440q66 0 130 15.5T616-378q29 15 46.5 43.5T680-272v"
                    + "32q0 33-23.5 56.5T600-160H120q-33 0-56.5-23.5T40-240v-32Zm698 112q11-18 16.5-38.5T760-240v-40q0-44-2"
                    + "4.5-84.5T666-434q51 6 96 20.5t84 35.5q36 20 55 44.5t19 53.5v40q0 33-23.5 56.5T840-160H738ZM360-480q-"
                    + "66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47Zm400-160q0 66-47 113t-"
                    + "113 47q-11 0-28-2.5t-28-5.5q27-32 41.5-71t14.5-81q0-42-14.5-81T544-792q14-5 28-6.5t28-1.5q66 0 113 4"
                    + "7t47 113Z";
    private static final String FRIENDS_OFF =
            "M40-272q0-34 17.5-62.5T104-378q62-31 126-46.5T360-440q66 0 130 15.5T616-378q29 15 46.5 43.5T680-272v"
                    + "32q0 33-23.5 56.5T600-160H120q-33 0-56.5-23.5T40-240v-32Zm800 112H738q11-18 16.5-38.5T760-240v-40q0-"
                    + "44-24.5-84.5T666-434q51 6 96 20.5t84 35.5q36 20 55 44.5t19 53.5v40q0 33-23.5 56.5T840-160ZM360-480q-"
                    + "66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47Zm400-160q0 66-47 113t-"
                    + "113 47q-11 0-28-2.5t-28-5.5q27-32 41.5-71t14.5-81q0-42-14.5-81T544-792q14-5 28-6.5t28-1.5q66 0 113 4"
                    + "7t47 113ZM120-240h480v-32q0-11-5.5-20T580-306q-54-27-109-40.5T360-360q-56 0-111 13.5T140-306q-9 5-14"
                    + ".5 14t-5.5 20v32Zm240-320q33 0 56.5-23.5T440-640q0-33-23.5-56.5T360-720q-33 0-56.5 23.5T280-640q0 33"
                    + " 23.5 56.5T360-560Zm0 320Zm0-400Z";
    private static final String INBOX_ON =
            "M160-160q-33 0-56.5-23.5T80-240v-480q0-33 23.5-56.5T160-800h640q33 0 56.5 23.5T880-720v480q0 33-23.5"
                    + " 56.5T800-160H160Zm320-287q5 0 10.5-1.5T501-453l283-177q8-5 12-12.5t4-16.5q0-20-17-30t-35 1L480-520 "
                    + "212-688q-18-11-35-.5T160-659q0 10 4 17.5t12 11.5l283 177q5 3 10.5 4.5T480-447Z";
    private static final String INBOX_OFF =
            "M160-160q-33 0-56.5-23.5T80-240v-480q0-33 23.5-56.5T160-800h640q33 0 56.5 23.5T880-720v480q0 33-23.5"
                    + " 56.5T800-160H160Zm640-480L501-453q-5 3-10.5 4.5T480-447q-5 0-10.5-1.5T459-453L160-640v400h640v-400Z"
                    + "M480-520l320-200H160l320 200ZM160-640v10-59 1-32 32-.5 58.5-10 400-400Z";
    private static final String PROFILE_ON =
            "M480-480q-66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47ZM160-240v-32"
                    + "q0-34 17.5-62.5T224-378q62-31 126-46.5T480-440q66 0 130 15.5T736-378q29 15 46.5 43.5T800-272v32q0 33"
                    + "-23.5 56.5T720-160H240q-33 0-56.5-23.5T160-240Z";
    private static final String PROFILE_OFF =
            "M480-480q-66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47ZM160-240v-32"
                    + "q0-34 17.5-62.5T224-378q62-31 126-46.5T480-440q66 0 130 15.5T736-378q29 15 46.5 43.5T800-272v32q0 33"
                    + "-23.5 56.5T720-160H240q-33 0-56.5-23.5T160-240Zm80 0h480v-32q0-11-5.5-20T700-306q-54-27-109-40.5T480"
                    + "-360q-56 0-111 13.5T260-306q-9 5-14.5 14t-5.5 20v32Zm240-320q33 0 56.5-23.5T560-640q0-33-23.5-56.5T4"
                    + "80-720q-33 0-56.5 23.5T400-640q0 33 23.5 56.5T480-560Zm0-80Zm0 400Z";

    private static final String[][] OUTLINES = {
        {HOME_OFF, HOME_ON},
        {FRIENDS_OFF, FRIENDS_ON},
        null,
        {INBOX_OFF, INBOX_ON},
        {PROFILE_OFF, PROFILE_ON},
        null
    };
    private static final Path[][] CACHED_PATHS = new Path[OUTLINES.length][2];

    private static final int CAPSULE_TAG = 0x48544E56;
    private static final int MAX_RETRIES = 20;
    private static final long RETRY_DELAY_MS = 600L;
    private static final long OPENING_MS = 240L;
    private static final long SAMPLE_INTERVAL_MS = 900L;
    private static final long PEEK_MS = 5000L;

    private static WeakReference<View> sPrimaryBar = new WeakReference<>(null);
    private static final WeakHashMap<View, Boolean> KNOWN_BARS = new WeakHashMap<>();
    private static WeakReference<ViewTreeObserver> sWatchedTree = new WeakReference<>(null);
    private static WeakReference<View> sScreenRoot = new WeakReference<>(null);
    private static long sLastLookAt;

    private static volatile Bitmap sPortraitBitmap;
    private static volatile String sPortraitUrl;
    private static String sLastAskedUrl;
    private static long sLastAskedAt;

    private HerNavStyler() {}

    private static final ViewTreeObserver.OnPreDrawListener EVERY_FRAME = () -> {
        try {
            boolean on = HerTokConfig.isNavCapsule();
            boolean any = false;
            View fast = KNOWN_BARS.size() <= 1 ? sPrimaryBar.get() : null;
            CapsuleDrawable fastCap = fast != null && fast.isAttachedToWindow() ? capsuleOf(fast) : null;
            if (fastCap != null) {
                any = true;
                if (on) fastCap.settle((ViewGroup) fast);
                else fastCap.leave((ViewGroup) fast);
            } else if (!KNOWN_BARS.isEmpty()) {
                for (View bar : KNOWN_BARS.keySet()) {
                    CapsuleDrawable cap = bar != null ? capsuleOf(bar) : null;
                    if (cap == null || !bar.isAttachedToWindow()) continue;
                    any = true;
                    sPrimaryBar = new WeakReference<>(bar);
                    if (on) cap.settle((ViewGroup) bar);
                    else cap.leave((ViewGroup) bar);
                }
            }
            View root = sScreenRoot.get();
            long now = SystemClock.uptimeMillis();
            if (on && !any && root != null && now - sLastLookAt > 2000L) {
                sLastLookAt = now;
                lookForBar(root, MAX_RETRIES);
            }
        } catch (Throwable ignored) {
        }
        return true;
    };

    public static void attachToMainActivity(Activity activity) {
        if (activity == null) return;
        try {
            if (!HerTokConfig.isNavCapsule()) return;
            View decor = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
            if (decor != null) {
                lookForBar(decor, 0);
            }
        } catch (Throwable ignored) {
        }
    }

    private static CapsuleDrawable capsuleOf(View bar) {
        Object tag = bar == null ? null : bar.getTag(CAPSULE_TAG);
        return tag instanceof CapsuleDrawable ? (CapsuleDrawable) tag : null;
    }

    private static void lookForBar(final View root, final int attempt) {
        try {
            ViewGroup bar = findBottomBar(root, root, 0);
            if (bar != null) {
                if (capsuleOf(bar) == null) {
                    bar.setTag(CAPSULE_TAG, new CapsuleDrawable(bar.getResources().getDisplayMetrics().density));
                    KNOWN_BARS.put(bar, Boolean.TRUE);
                    sPrimaryBar = new WeakReference<>(bar);
                }
                sScreenRoot = new WeakReference<>(root);
                ViewTreeObserver next = root.getViewTreeObserver();
                ViewTreeObserver old = sWatchedTree.get();
                if (next != old && next != null && next.isAlive()) {
                    if (old != null && old.isAlive()) {
                        old.removeOnPreDrawListener(EVERY_FRAME);
                    }
                    next.addOnPreDrawListener(EVERY_FRAME);
                    sWatchedTree = new WeakReference<>(next);
                }
                bar.invalidate();
            } else if (attempt < MAX_RETRIES) {
                root.postDelayed(() -> lookForBar(root, attempt + 1), RETRY_DELAY_MS);
            }
        } catch (Throwable ignored) {
        }
    }

    private static ViewGroup findBottomBar(View view, View root, int depth) {
        if (!(view instanceof ViewGroup) || depth > 30 || view.getVisibility() != View.VISIBLE) {
            return null;
        }
        ViewGroup group = (ViewGroup) view;
        if (isBottomBar(group, root)) return group;
        for (int i = 0; i < group.getChildCount(); i++) {
            ViewGroup found = findBottomBar(group.getChildAt(i), root, depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean isBottomBar(ViewGroup group, View root) {
        int wide = group.getWidth();
        int tall = group.getHeight();
        if (tall <= 0 || wide < root.getWidth() * 0.9f || tall > root.getHeight() * 0.15f) return false;
        int[] at = new int[2];
        int[] origin = new int[2];
        group.getLocationOnScreen(at);
        root.getLocationOnScreen(origin);
        if (at[1] - origin[1] < root.getHeight() * 0.8f) return false;

        int tabs = 0;
        int named = 0;
        int selected = 0;
        int width = -1;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (!(child instanceof ViewGroup) || !child.isClickable()) return false;
            if (width < 0) width = child.getWidth();
            else if (Math.abs(child.getWidth() - width) > 2) return false;
            tabs++;
            if (readTabName((ViewGroup) child) != null) named++;
            if (child.isSelected()) selected++;
        }
        return tabs >= 3 && tabs <= 6 && named >= 2 && selected == 1 && width > 0;
    }

    // ---- Tab Inspection Helpers ----

    private static int parseTabCount(CharSequence text) {
        if (text == null) return 0;
        String s = text.toString().trim();
        if (s.endsWith("+") && s.length() > 1 && isAllDigits(s.substring(0, s.length() - 1))) {
            return 100;
        }
        if (s.length() > 3 || !isAllDigits(s)) return 0;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static boolean isAllDigits(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static String readTabName(ViewGroup tab) {
        for (int i = 0; i < tab.getChildCount(); i++) {
            View child = tab.getChildAt(i);
            if (!(child instanceof TextView)) continue;
            CharSequence text = ((TextView) child).getText();
            if (text == null || text.length() == 0 || text.length() > 24) continue;
            if (parseTabCount(text) == 0) return text.toString();
        }
        return null;
    }

    private static TextView findNameView(ViewGroup tab) {
        for (int i = 0; i < tab.getChildCount(); i++) {
            View child = tab.getChildAt(i);
            if (!(child instanceof TextView)) continue;
            CharSequence text = ((TextView) child).getText();
            if (text != null && text.length() > 0 && parseTabCount(text) == 0) {
                return (TextView) child;
            }
        }
        return null;
    }

    private static String readUnreadCount(ViewGroup tab) {
        for (int i = 0; i < tab.getChildCount(); i++) {
            View child = tab.getChildAt(i);
            if (!(child instanceof TextView) || child.getVisibility() != View.VISIBLE) continue;
            if (child.getAlpha() < 0.05f || child.getWidth() == 0) continue;
            CharSequence text = ((TextView) child).getText();
            if (parseTabCount(text) > 0) return text.toString().trim();
        }
        return null;
    }

    private static boolean hasUnreadDot(ViewGroup tab, float density) {
        for (int i = 1; i < tab.getChildCount(); i++) {
            View child = tab.getChildAt(i);
            if (!(child instanceof ImageView) || child.getVisibility() != View.VISIBLE) continue;
            if (child.getAlpha() < 0.05f) continue;
            if (child.getWidth() > 0 && child.getWidth() <= 16f * density && child.getHeight() <= 16f * density) {
                return true;
            }
        }
        return false;
    }

    private static int classifyTab(ViewGroup tab, int index, int count) {
        String name = readTabName(tab);
        if (name == null && count % 2 == 1 && index == count / 2) return CREATE;
        if (index == 0) return HOME;
        if (index == count - 1) return PROFILE;
        if (index == count - 2 && count >= 4) return INBOX;
        if (name != null) {
            String lower = name.trim().toLowerCase(Locale.ROOT);
            for (String w : FRIEND_WORDS) {
                if (w.equals(lower)) return FRIENDS;
            }
        }
        return OTHER;
    }

    private static Bitmap fetchPortraitAsync(final View bar) {
        final String address = HerTokConfig.getCurAvatar();
        if (address == null || !address.startsWith("https://")) return null;
        if (address.equals(sPortraitUrl)) return sPortraitBitmap;
        long now = SystemClock.uptimeMillis();
        if (address.equals(sLastAskedUrl) && now - sLastAskedAt < 60000L) return sPortraitBitmap;
        sLastAskedUrl = address;
        sLastAskedAt = now;

        Thread t = new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(address).openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(8000);
                conn.setInstanceFollowRedirects(true);
                if (conn.getResponseCode() != 200) return;
                byte[] raw;
                try (InputStream is = conn.getInputStream()) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int r;
                    while ((r = is.read(buf)) != -1) bos.write(buf, 0, r);
                    raw = bos.toByteArray();
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
                opts.inSampleSize = 1;
                while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 256) {
                    opts.inSampleSize *= 2;
                }
                opts.inJustDecodeBounds = false;
                Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
                if (bmp != null) {
                    sPortraitBitmap = bmp;
                    sPortraitUrl = address;
                    bar.postInvalidate();
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "HerTok-NavAvatar");
        t.setDaemon(true);
        t.start();
        return sPortraitBitmap;
    }

    // ---- Surface Luminance Under Bar ----

    private static int sampleSurfaceUnder(View view) {
        try {
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            int x = at[0] + view.getWidth() / 2;
            int y = at[1] + view.getHeight() / 2;
            int[] budget = {600, Math.round(view.getWidth() * 0.8f)};
            View child = view;
            Object parent = view.getParent();
            for (int level = 0; level < 28 && parent instanceof ViewGroup; level++) {
                ViewGroup group = (ViewGroup) parent;
                for (int i = group.indexOfChild(child) - 1; i >= 0; i--) {
                    int found = findPaintedColor(group.getChildAt(i), x, y, 0, budget, at);
                    if (found != 0) return found;
                }
                Drawable back = group.getBackground();
                if (back instanceof ColorDrawable) {
                    int c = ((ColorDrawable) back).getColor();
                    if (Color.alpha(c) == 255) return c;
                }
                child = group;
                parent = group.getParent();
            }
        } catch (Throwable ignored) {
        }
        return HerTokTheme.isDark() ? 0xFF0E0B18 : 0xFFF5F3FF;
    }

    private static int findPaintedColor(View v, int x, int y, int depth, int[] budget, int[] scratch) {
        if (v == null || depth > 24 || budget[0]-- <= 0) return 0;
        if (v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.9f || v.getWidth() == 0) return 0;
        v.getLocationOnScreen(scratch);
        if (x < scratch[0] || y < scratch[1]
                || x >= scratch[0] + v.getWidth()
                || y >= scratch[1] + v.getHeight()) {
            return 0;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                int found = findPaintedColor(g.getChildAt(i), x, y, depth + 1, budget, scratch);
                if (found != 0) return found;
            }
        }
        Drawable back = v.getBackground();
        if (v.getWidth() >= budget[1] && back instanceof ColorDrawable) {
            int c = ((ColorDrawable) back).getColor();
            if (Color.alpha(c) == 255) return c;
        }
        return 0;
    }

    // ---- SVG Vector Path Outline Builder ----

    private static Path getTabIconPath(int kind, boolean selected) {
        if (OUTLINES[kind] == null) return null;
        int idx = selected ? 1 : 0;
        Path cached = CACHED_PATHS[kind][idx];
        if (cached != null) return cached;
        Path built = new Path();
        parseSvgPath(OUTLINES[kind][idx], built);
        CACHED_PATHS[kind][idx] = built;
        return built;
    }

    private static void parseSvgPath(String data, Path out) {
        int at = 0;
        int len = data.length();
        char cmd = 0;
        float x = 0f, y = 0f, sx = 0f, sy = 0f, bx = 0f, by = 0f;
        boolean bent = false, bowed = false;
        float[] args = new float[6];
        while (true) {
            while (at < len && (data.charAt(at) == ' ' || data.charAt(at) == ',')) at++;
            if (at >= len) return;
            char ch = data.charAt(at);
            if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')) {
                cmd = ch;
                at++;
                if (cmd == 'z' || cmd == 'Z') {
                    out.close();
                    x = sx;
                    y = sy;
                    bent = false;
                    bowed = false;
                }
                continue;
            }
            int want = svgArgCount(cmd);
            if (want == 0) return;
            for (int i = 0; i < want; i++) {
                while (at < len && (data.charAt(at) == ' ' || data.charAt(at) == ',')) at++;
                int start = at;
                if (at < len && (data.charAt(at) == '-' || data.charAt(at) == '+')) at++;
                boolean dot = false;
                while (at < len) {
                    char c = data.charAt(at);
                    if (c >= '0' && c <= '9') at++;
                    else if (c == '.' && !dot) {
                        dot = true;
                        at++;
                    } else break;
                }
                if (at == start) return;
                try {
                    args[i] = Float.parseFloat(data.substring(start, at));
                } catch (NumberFormatException e) {
                    return;
                }
            }
            boolean rel = cmd >= 'a';
            float rx = rel ? x : 0f;
            float ry = rel ? y : 0f;
            char op = rel ? (char) (cmd - 32) : cmd;
            if (op == 'Q' || op == 'T') {
                float cx = op == 'Q' ? rx + args[0] : (bowed ? 2f * x - bx : x);
                float cy = op == 'Q' ? ry + args[1] : (bowed ? 2f * y - by : y);
                float tx = rx + args[op == 'Q' ? 2 : 0];
                float ty = ry + args[op == 'Q' ? 3 : 1];
                out.cubicTo(
                        x + (cx - x) * 2f / 3f,
                        y + (cy - y) * 2f / 3f,
                        tx + (cx - tx) * 2f / 3f,
                        ty + (cy - ty) * 2f / 3f,
                        tx,
                        ty);
                bx = cx;
                by = cy;
                x = tx;
                y = ty;
                bowed = true;
                bent = false;
                continue;
            }
            bowed = false;
            switch (op) {
                case 'M':
                    x = rx + args[0];
                    y = ry + args[1];
                    out.moveTo(x, y);
                    sx = x;
                    sy = y;
                    cmd = rel ? 'l' : 'L';
                    bent = false;
                    break;
                case 'L':
                    x = rx + args[0];
                    y = ry + args[1];
                    out.lineTo(x, y);
                    bent = false;
                    break;
                case 'H':
                    x = rx + args[0];
                    out.lineTo(x, y);
                    bent = false;
                    break;
                case 'V':
                    y = ry + args[0];
                    out.lineTo(x, y);
                    bent = false;
                    break;
                case 'C':
                    bx = rx + args[2];
                    by = ry + args[3];
                    out.cubicTo(rx + args[0], ry + args[1], bx, by, rx + args[4], ry + args[5]);
                    x = rx + args[4];
                    y = ry + args[5];
                    bent = true;
                    break;
                default: // S
                    float f1x = bent ? 2f * x - bx : x;
                    float f1y = bent ? 2f * y - by : y;
                    bx = rx + args[0];
                    by = ry + args[1];
                    out.cubicTo(f1x, f1y, bx, by, rx + args[2], ry + args[3]);
                    x = rx + args[2];
                    y = ry + args[3];
                    bent = true;
                    break;
            }
        }
    }

    private static int svgArgCount(char cmd) {
        switch (cmd) {
            case 'M': case 'm': case 'L': case 'l': case 'T': case 't': return 2;
            case 'H': case 'h': case 'V': case 'v': return 1;
            case 'C': case 'c': return 6;
            case 'S': case 's': case 'Q': case 'q': return 4;
            default: return 0;
        }
    }

    private static float[] computeExpandedEdges(float room, float[] open, float[] extra, float minWidth) {
        int n = open.length;
        float[] edges = new float[n + 1];
        if (n == 0) return edges;
        float totalExtra = 0f;
        for (int i = 0; i < n; i++) totalExtra += open[i] * extra[i];
        float each = (room - totalExtra) / n;
        float scale = 1f;
        if (each < minWidth && totalExtra > 0f) {
            each = Math.min(minWidth, room / n);
            scale = Math.max(0f, (room - each * n) / totalExtra);
        }
        for (int i = 0; i < n; i++) {
            edges[i + 1] = edges[i] + each + open[i] * extra[i] * scale;
        }
        edges[n] = room;
        return edges;
    }

    private static final class Tab {
        ViewGroup view;
        int kind;
        String name;
        String shownName;
        String count;
        boolean dot;
        float shown = 1f;
        float nameWide;
        float shownWide;
        float open;
        float from;
        float to;
        long since;
        float left;
        float right;
    }

    private static final class CapsuleDrawable extends Drawable {
        private WeakReference<View> barRef = new WeakReference<>(null);
        private final HerGlassEngine.SurfaceGlass glass = new HerGlassEngine.SurfaceGlass();
        private final Rect EMPTY_CLIP = new Rect(-2, -2, -1, -1);
        private final PathInterpolator mdEase = new PathInterpolator(0.2f, 0f, 0f, 1f);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint words = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint facePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Matrix faceMatrix = new Matrix();
        private final RectF box = new RectF();
        private final RectF body = new RectF();
        private final float unit;

        private Tab[] tabs = new Tab[0];
        private boolean worn;
        private boolean placed;
        private boolean animates = true;
        private long readAt;
        private long sampledAt;
        private int ground = Color.BLACK;
        private int accent;
        private Drawable originalBg;
        private boolean originalBgKept;
        private Bitmap face;
        private BitmapShader faceShader;
        private int wide;
        private int tall;
        private float glassLabelAscent;

        // Interactive Liquid Glass Drag Lens state
        private boolean dragging;
        private boolean dragMoved;
        private long dragTouched;
        private float dragX;
        private float dragDownX;
        private Tab dragFrom;
        private float dropX = Float.NaN;
        private float hold;
        private long dropAt;

        // Burn-in / touch peek state
        private long peekUntil;
        private boolean listening;
        private float away;
        private float awayFrom;
        private float awayTo;
        private long awaySince;

        CapsuleDrawable(float unit) {
            this.unit = unit;
            line.setStyle(Paint.Style.STROKE);
            words.setTextSize(13f * unit);
            badgePaint.setTextSize(10.5f * unit);
            badgePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            badgePaint.setTextAlign(Paint.Align.CENTER);
        }

        private boolean isGlassMode() {
            String dm = HerTokConfig.getDesignMode();
            return "glass".equalsIgnoreCase(dm) || ("md3".equalsIgnoreCase(dm) ? false : HerTokConfig.isNavGlass());
        }

        private boolean isFrostedStyle() {
            String dm = HerTokConfig.getDesignMode();
            return "glass".equalsIgnoreCase(dm) || "fluent".equalsIgnoreCase(dm);
        }

        void settle(ViewGroup bar) {
            barRef = new WeakReference<>(bar);
            long now = SystemClock.uptimeMillis();
            boolean changed = gatherTabs(bar);
            boolean moving = false;
            boolean read = changed || now - readAt >= 500L;
            if (read) {
                readAt = now;
                animates = HerMotion.enabled(bar.getContext());
            }

            for (Tab tab : tabs) {
                float target = tab.view.isSelected() ? 1f : 0f;
                if (target != tab.to) {
                    tab.from = tab.open;
                    tab.to = target;
                    tab.since = now;
                    sampledAt = 0L;
                    read = true;
                    readAt = now;
                }
                if (tab.open != tab.to) {
                    float p = animates && worn ? (now - tab.since) / (float) OPENING_MS : 1f;
                    tab.open = p >= 1f
                            ? tab.to
                            : tab.from + (tab.to - tab.from) * mdEase.getInterpolation(Math.max(0f, p));
                    changed = true;
                    if (tab.open != tab.to) moving = true;
                }
                if (!read) {
                    float shown = Math.max(0f, Math.min(1f, tab.view.getAlpha()));
                    if (Math.abs(shown - tab.shown) > 0.004f) {
                        tab.shown = shown;
                        changed = true;
                    }
                    continue;
                }
                String nm = readTabName(tab.view);
                if (nm == null && tab.kind != CREATE) {
                    CharSequence cd = tab.view.getContentDescription();
                    if (cd != null && cd.length() > 0 && cd.length() <= 24) nm = cd.toString();
                }
                if (nm == null ? tab.name != null : !nm.equals(tab.name)) {
                    tab.name = nm;
                    TextView tv = findNameView(tab.view);
                    words.setTypeface(tv != null && tv.getTypeface() != null
                            ? tv.getTypeface()
                            : Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    tab.nameWide = nm == null ? 0f : words.measureText(nm);
                    changed = true;
                }
                String cnt = readUnreadCount(tab.view);
                if (cnt == null ? tab.count != null : !cnt.equals(tab.count)) {
                    tab.count = cnt;
                    changed = true;
                }
                boolean dot = cnt == null && hasUnreadDot(tab.view, unit);
                if (dot != tab.dot) {
                    tab.dot = dot;
                    changed = true;
                }
                float shown = Math.max(0f, Math.min(1f, tab.view.getAlpha()));
                if (Math.abs(shown - tab.shown) > 0.004f) {
                    tab.shown = shown;
                    changed = true;
                }
            }

            boolean dimmed = false;
            for (Tab t : tabs) {
                if (t.shown < 0.99f) {
                    dimmed = true;
                    break;
                }
            }
            float wantAway = dimmed && HerTokConfig.isBurnEye() && !HerTokConfig.isNavKeepDimmed() && now >= peekUntil
                    ? 1f
                    : 0f;
            if (!listening) {
                listening = true;
                bar.setOnTouchListener((v, ev) -> {
                    if (awayTo < 1f || ev.getActionMasked() != MotionEvent.ACTION_DOWN) return false;
                    peekUntil = SystemClock.uptimeMillis() + PEEK_MS;
                    v.invalidate();
                    v.postDelayed(v::invalidate, PEEK_MS + 50L);
                    return true;
                });
            }
            if (wantAway != awayTo) {
                awayFrom = away;
                awayTo = wantAway;
                awaySince = now;
            }
            if (away != awayTo) {
                float p = animates && worn ? (now - awaySince) / 200f : 1f;
                away = p >= 1f ? awayTo : awayFrom + (awayTo - awayFrom) * Math.max(0f, p);
                changed = true;
                if (away != awayTo) moving = true;
            }

            if (read || dragging) {
                Drawable bg = bar.getBackground();
                if (bg != null) {
                    originalBg = bg;
                    originalBgKept = true;
                    bar.setBackground(null);
                    changed = true;
                }
                Bitmap pic = fetchPortraitAsync(bar);
                if (pic != face) {
                    face = pic;
                    faceShader = pic == null
                            ? null
                            : new BitmapShader(pic, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    changed = true;
                }
                if (now - sampledAt >= SAMPLE_INTERVAL_MS || sampledAt == 0L) {
                    sampledAt = now;
                    int nextGround = sampleSurfaceUnder(bar) | 0xFF000000;
                    if (nextGround != ground) {
                        ground = nextGround;
                        changed = true;
                    }
                }
                int nextAccent = HerTokTheme.accentColor();
                if (nextAccent != accent) {
                    accent = nextAccent;
                    changed = true;
                }
            }

            if (bar.getWidth() != wide || bar.getHeight() != tall) {
                wide = bar.getWidth();
                tall = bar.getHeight();
                setBounds(0, 0, wide, tall);
                changed = true;
            }
            if (!worn) {
                bar.getOverlay().add(this);
                worn = true;
                changed = true;
            }
            if (changed) {
                arrangeTabs();
                placed = false;
            }
            if (!placed || moving || (tabs.length > 0 && tabs[0].view.getClipBounds() == null)) {
                placeTabs();
                placed = true;
            }
            if (changed || moving) bar.invalidate();
        }

        void leave(ViewGroup bar) {
            if (!worn) return;
            worn = false;
            placed = false;
            bar.getOverlay().remove(this);
            for (Tab t : tabs) releaseTab(t.view);
            tabs = new Tab[0];
            if (listening) bar.setOnTouchListener(null);
            listening = false;
            if (originalBgKept && bar.getBackground() == null) bar.setBackground(originalBg);
            originalBg = null;
            originalBgKept = false;
            bar.invalidate();
        }

        private void releaseTab(View v) {
            v.setTranslationX(0f);
            v.setScaleX(1f);
            v.setClipBounds(null);
            v.setOnTouchListener(null);
        }

        private boolean gatherTabs(ViewGroup bar) {
            int count = 0;
            boolean same = true;
            for (int i = 0; i < bar.getChildCount(); i++) {
                View c = bar.getChildAt(i);
                if (c.getVisibility() != View.VISIBLE || !(c instanceof ViewGroup)) continue;
                int guessedKind = classifyTab((ViewGroup) c, i, bar.getChildCount());
                if (HerTokConfig.isDockTabHidden(guessedKind)) continue;
                if (count >= tabs.length || tabs[count].view != c) same = false;
                count++;
            }
            if (same && count == tabs.length) return false;
            for (Tab old : tabs) releaseTab(old.view);
            Tab[] next = new Tab[count];
            int at = 0;
            int totalCh = bar.getChildCount();
            for (int i = 0; i < totalCh; i++) {
                View c = bar.getChildAt(i);
                if (c.getVisibility() != View.VISIBLE || !(c instanceof ViewGroup)) continue;
                int guessedKind = classifyTab((ViewGroup) c, i, totalCh);
                if (HerTokConfig.isDockTabHidden(guessedKind)) {
                    c.setTranslationX(9999f);
                    c.setClipBounds(EMPTY_CLIP);
                    continue;
                }
                Tab t = new Tab();
                t.view = (ViewGroup) c;
                t.kind = guessedKind;
                t.open = t.from = t.to = c.isSelected() ? 1f : 0f;
                bindDragHandler(t, bar);
                next[at++] = t;
            }
            // Reorder tabs according to user configured dock order (home,friends,create,inbox,profile)
            String orderRaw = HerTokConfig.getDockOrder();
            if (orderRaw != null && !orderRaw.isEmpty() && next.length > 1) {
                final String[] orderTokens = orderRaw.split(",");
                java.util.Arrays.sort(next, (a, b) -> {
                    int pa = tabOrderIndex(a.kind, orderTokens);
                    int pb = tabOrderIndex(b.kind, orderTokens);
                    return Integer.compare(pa, pb);
                });
            }
            tabs = next;
            return true;
        }

        private static int tabOrderIndex(int kind, String[] tokens) {
            String key = kind == HOME ? "home"
                    : (kind == FRIENDS ? "friends"
                    : (kind == CREATE ? "create"
                    : (kind == INBOX ? "inbox"
                    : (kind == PROFILE ? "profile" : "other"))));
            for (int i = 0; i < tokens.length; i++) {
                if (key.equals(tokens[i].trim())) return i;
            }
            return 99 + kind;
        }

        private void bindDragHandler(final Tab tab, final ViewGroup bar) {
            final int slop = ViewConfiguration.get(bar.getContext()).getScaledTouchSlop();
            tab.view.setOnTouchListener((touched, ev) -> {
                if (!isGlassMode() || tab.kind == CREATE) return false;
                int[] loc = new int[2];
                bar.getLocationOnScreen(loc);
                float x = ev.getRawX() - loc[0];
                dragTouched = SystemClock.uptimeMillis();
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        if (tab.open < 0.5f) return false;
                        dragging = true;
                        dragMoved = false;
                        dragFrom = tab;
                        dragX = dragDownX = x;
                        if (bar.getParent() != null) bar.getParent().requestDisallowInterceptTouchEvent(true);
                        bar.invalidate();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!dragging) return false;
                        if (Math.abs(x - dragDownX) > slop) dragMoved = true;
                        dragX = Math.max(body.left, Math.min(body.right, x));
                        bar.invalidate();
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!dragging) return false;
                        dragging = false;
                        Tab target = findTabAt(dragX);
                        if (!dragMoved || target == null || target == dragFrom) dragFrom.view.performClick();
                        else if (target.kind != CREATE) target.view.performClick();
                        bar.invalidate();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        dragging = false;
                        bar.invalidate();
                        return true;
                }
                return dragging;
            });
        }

        private Tab findTabAt(float x) {
            for (Tab t : tabs) {
                if (x >= t.left && x < t.right) return t;
            }
            return null;
        }

        private boolean settleDropPhysics() {
            if (dragging && SystemClock.uptimeMillis() - dragTouched > 4000L) dragging = false;
            Tab selected = null;
            for (Tab t : tabs) {
                if (t.view.isSelected() && t.kind != CREATE) {
                    selected = t;
                    break;
                }
            }
            float goal = dragging ? dragX : (selected != null ? (selected.left + selected.right) / 2f : dropX);
            long now = SystemClock.uptimeMillis();
            float dt = dropAt == 0L ? 16f : Math.min(32f, now - dropAt);
            dropAt = now;
            if (Float.isNaN(dropX)) dropX = goal;
            if (Float.isNaN(goal)) return false;

            float k = 1f - (float) Math.exp(-dt / (dragging ? 34f : 72f));
            dropX += (goal - dropX) * k;
            float h = 1f - (float) Math.exp(-dt / 60f);
            hold += ((dragging ? 1f : 0f) - hold) * h;

            boolean moving = Math.abs(goal - dropX) > 0.9f || Math.abs((dragging ? 1f : 0f) - hold) > 0.015f;
            if (!moving) {
                dropX = goal;
                hold = dragging ? 1f : 0f;
            }
            View host = barRef.get();
            if (host != null && hold > 0.01f) {
                Object up = host.getParent();
                for (int i = 0; i < 2 && up instanceof ViewGroup; i++) {
                    ViewGroup vg = (ViewGroup) up;
                    if (vg.getClipChildren()) vg.setClipChildren(false);
                    up = vg.getParent();
                }
            }
            return moving;
        }

        private void arrangeTabs() {
            if (tabs.length == 0) return;
            float top = tabs[0].view.getTop();
            float bottom = tabs[0].view.getBottom();
            if (bottom <= top) {
                top = 0f;
                bottom = tall;
            }
            boolean glassMode = isGlassMode();
            float customH = HerTokConfig.getDockHeightDp() * unit;
            float room = Math.min(bottom - top - 4f * unit, glassMode ? customH : Math.max(46f * unit, customH - 4f * unit));
            float mid = (top + bottom) / 2f;
            float side = (glassMode ? 14f : 8f) * unit;
            body.set(side, mid - room / 2f, wide - side, mid + room / 2f);
            float inset = 4f * unit;
            float left = body.left + inset;
            float right = body.right - inset;

            if (glassMode) {
                float each = (right - left) / tabs.length;
                words.setTextSize(10.5f * unit);
                glassLabelAscent = words.getFontMetrics().ascent;
                float ellipW = words.measureText("\u2026");
                boolean showLabels = HerTokConfig.isDockLabels();
                for (int i = 0; i < tabs.length; i++) {
                    tabs[i].left = left + each * i;
                    tabs[i].right = left + each * (i + 1);
                    String nm = showLabels ? tabs[i].name : null;
                    if (nm != null && !nm.isEmpty()) {
                        float avail = (tabs[i].right - tabs[i].left) - 4f * unit;
                        if (words.measureText(nm) > avail) {
                            int keep = words.breakText(nm, true, Math.max(0f, avail - ellipW), null);
                            nm = nm.substring(0, Math.max(0, keep)) + "\u2026";
                        }
                        tabs[i].shownName = nm;
                        tabs[i].shownWide = words.measureText(nm);
                    } else {
                        tabs[i].shownName = null;
                        tabs[i].shownWide = 0f;
                    }
                }
                words.setTextSize(13f * unit);
                return;
            }

            int midIdx = tabs.length / 2;
            if (tabs.length % 2 == 1 && tabs[midIdx].kind == CREATE) {
                float half = Math.min(32f * unit, (right - left) / tabs.length / 2f);
                tabs[midIdx].left = body.centerX() - half;
                tabs[midIdx].right = body.centerX() + half;
                distributeMd3(0, midIdx, left, tabs[midIdx].left);
                distributeMd3(midIdx + 1, tabs.length, tabs[midIdx].right, right);
            } else {
                distributeMd3(0, tabs.length, left, right);
            }
        }

        private void distributeMd3(int from, int to, float left, float right) {
            float[] open = new float[to - from];
            float[] extra = new float[to - from];
            for (int i = from; i < to; i++) {
                open[i - from] = tabs[i].open;
                extra[i - from] = (tabs[i].name == null || tabs[i].kind == CREATE)
                        ? 0f
                        : tabs[i].nameWide + 8f * unit + badgeWidth(tabs[i]);
            }
            float[] edges = computeExpandedEdges(right - left, open, extra, 36f * unit);
            for (int i = from; i < to; i++) {
                tabs[i].left = left + edges[i - from];
                tabs[i].right = left + edges[i - from + 1];
            }
        }

        private void placeTabs() {
            for (int i = 0; i < tabs.length; i++) {
                Tab t = tabs[i];
                View v = t.view;
                if (v.getWidth() <= 0) continue;
                float l = i == 0 ? 0f : t.left;
                float r = i == tabs.length - 1 ? wide : t.right;
                float shift = (l + r) / 2f - (v.getLeft() + v.getWidth() / 2f);
                if (awayTo >= 1f) shift += wide * 3f;
                float stretch = (r - l) / v.getWidth();
                if (Math.abs(v.getPivotX() - v.getWidth() / 2f) > 0.5f) v.setPivotX(v.getWidth() / 2f);
                if (Math.abs(v.getTranslationX() - shift) > 0.5f) v.setTranslationX(shift);
                if (Math.abs(v.getScaleX() - stretch) > 0.002f) v.setScaleX(stretch);
                if (v.getClipBounds() == null) v.setClipBounds(EMPTY_CLIP);
            }
        }

        @Override
        public void draw(Canvas canvas) {
            if (HerGlassEngine.isRecording()) return;
            if (tabs.length == 0 || body.isEmpty() || away >= 1f) return;

            int veil = away > 0f
                    ? canvas.saveLayerAlpha(
                            body.left - unit,
                            body.top - 8f * unit,
                            body.right + unit,
                            body.bottom + unit,
                            Math.round(255f * (1f - away)))
                    : -1;

            int ink = surfaceInk(ground);
            int shell = mixColors(ground, ink, 0.07f);
            int edge = mixColors(ground, ink, 0.15f);
            int pill = mixColors(shell, accent | 0xFF000000, 0.30f);
            int lit = mixColors(accent | 0xFF000000, ink, 0.40f);
            int quiet = mixColors(shell, ink, 0.80f);

            if (isGlassMode()) {
                boolean moving = settleDropPhysics();
                boolean liveGlass = HerTokConfig.isLiveGlass();
                float maxR = body.height() / 2f;
                float cfgR = Math.min(maxR, HerMaxShapes.rawDp(barRef.get() != null ? barRef.get().getContext() : HerTokConfig.getAppContext(), HerTokConfig.getGlassRadiusDp()));
                float round = liveGlass ? cfgR : Math.min(cfgR, maxR);

                if (liveGlass) {
                    glass.drawPanel(canvas, barRef.get(), body, round, round, shell, true, hold);
                } else {
                    drawDuotoneDock(canvas, round, ink);
                }

                if (liveGlass && hold > 0.01f && tabs.length > 0
                        && HerGlassEngine.isLiveGlassAvailable() && canvas.isHardwareAccelerated()) {
                    Canvas nodeCanvas = glass.beginBarNode(wide, tall);
                    if (nodeCanvas != null) {
                        drawGlassContent(nodeCanvas, ink, shell, lit);
                        glass.endAndDrawBarNode(canvas);

                        float each = (body.width() - 8f * unit) / tabs.length;
                        float restW = each / 2f - 2f * unit;
                        float restH = body.height() / 2f - 4f * unit;
                        float heldW = each / 2f + 10f * unit;
                        float heldH = body.height() / 2f + 12f * unit;
                        float halfW = restW + (heldW - restW) * hold;
                        float halfH = restH + (heldH - restH) * hold;
                        box.set(dropX - halfW, body.centerY() - halfH, dropX + halfW, body.centerY() + halfH);
                        glass.drawBubble(canvas, box, 1f + 0.06f * hold, unit, hold);
                    } else {
                        drawGlassContent(canvas, ink, shell, lit);
                    }
                } else {
                    drawGlassContent(canvas, ink, shell, lit);
                }

                if (moving) {
                    View host = barRef.get();
                    if (host != null) host.postInvalidateOnAnimation();
                }
                if (veil >= 0) canvas.restoreToCount(veil);
                return;
            }

            // Fluent / Material You 3 Expressive Expanding Capsule
            boolean fluent = "fluent".equalsIgnoreCase(HerTokConfig.getDesignMode());
            float round = fluent ? Math.min(14f * unit, body.height() / 2f) : body.height() / 2f;
            if (isFrostedStyle() && HerTokConfig.isLiveGlass()) {
                glass.drawPanel(canvas, barRef.get(), body, round, round, shell, false, 0f);
            } else {
                fill.setColor(shell);
                canvas.drawRoundRect(body, round, round, fill);
                line.setStrokeWidth(unit);
                line.setColor(edge);
                box.set(body);
                box.inset(unit / 2f, unit / 2f);
                canvas.drawRoundRect(box, round, round, line);
            }

            float mid = body.centerY();
            float icon = 24f * unit;
            float gap = 6f * unit;
            boolean peeking = SystemClock.uptimeMillis() < peekUntil;

            for (Tab t : tabs) {
                int saved = -1;
                float seen = peeking ? 1f : t.shown;
                if (seen < 0.99f) {
                    saved = canvas.saveLayerAlpha(t.left, body.top, t.right, body.bottom, Math.round(seen * 255f));
                }
                float cx = (t.left + t.right) / 2f;
                if (t.kind == CREATE) {
                    drawCreateButton(canvas, cx, mid);
                } else {
                    if (t.open > 0.01f) {
                        float half = (t.right - t.left) / 2f * (0.6f + 0.4f * t.open);
                        box.set(cx - half, body.top + 4f * unit, cx + half, body.bottom - 4f * unit);
                        fill.setColor(isFrostedStyle() ? ((pill & 0x00FFFFFF) | 0x66000000) : pill);
                        if (!isFrostedStyle()) fill.setAlpha(Math.round(255f * Math.min(1f, t.open * 1.5f)));
                        float r = isFrostedStyle() ? Math.min(12f * unit, box.height() / 2f) : box.height() / 2f;
                        canvas.drawRoundRect(box, r, r, fill);
                        fill.setAlpha(255);
                    }
                    float bw = badgeWidth(t);
                    float room = Math.max(0f, t.right - t.left - 16f * unit - icon - gap - bw);
                    float shrink = (t.name == null || t.nameWide <= room) ? 1f : Math.max(0.82f, room / t.nameWide);
                    float textW = t.name == null ? 0f : Math.min(t.nameWide * shrink, room);
                    float contentW = icon + t.open * (gap + textW + bw);
                    float start = cx - contentW / 2f;
                    int color = mixColors(quiet, lit, t.open);
                    drawTabEmblem(canvas, t, start, mid - icon / 2f, icon, color);
                    if (t.name != null && t.open > 0.05f && textW > 0f) {
                        int clip = canvas.save();
                        canvas.clipRect(start + icon, body.top, Math.min(start + icon + gap + textW, t.right), body.bottom);
                        words.setTextSize(13f * unit * shrink);
                        words.setColor(color);
                        words.setAlpha(Math.round(255f * t.open));
                        Paint.FontMetrics fm = words.getFontMetrics();
                        canvas.drawText(t.name, start + icon + gap, mid - (fm.ascent + fm.descent) / 2f, words);
                        words.setTextSize(13f * unit);
                        words.setAlpha(255);
                        canvas.restoreToCount(clip);
                    }
                    if (t.count != null) {
                        float high = 16f * unit;
                        float sL = start + icon - 9f * unit;
                        float sU = Math.max(body.top + unit, mid - icon / 2f - 5f * unit);
                        float oL = start + icon + gap + textW + 4f * unit;
                        float oU = mid - high / 2f;
                        drawBadge(canvas, t.count, sL + (oL - sL) * t.open, sU + (oU - sU) * t.open, mixColors(shell, pill, t.open));
                    } else if (t.dot) {
                        drawDot(canvas, start + icon - 2f * unit, mid - icon / 2f + 3f * unit, shell);
                    }
                }
                if (saved >= 0) canvas.restoreToCount(saved);
            }
            if (veil >= 0) canvas.restoreToCount(veil);
        }

        private void drawDuotoneDock(Canvas canvas, float round, int ink) {
            boolean dark = luma(ground) < 0.5f;
            int solidAccent = accent | 0xFF000000;
            int dockBase = mixColors(dark ? 0xFF130E22 : 0xFFF7F2FF, solidAccent, dark ? 0.14f : 0.09f);
            int dockAlpha = Math.max(90, Math.min(245, Math.round(HerTokConfig.getGlassAlpha() * 2.55f) + 45));
            box.set(body);
            box.offset(0f, 1.5f * unit);
            fill.setColor(dark ? 0x3C05030D : 0x1E1F1238);
            canvas.drawRoundRect(box, round, round, fill);

            fill.setColor((dockBase & 0x00FFFFFF) | (dockAlpha << 24));
            canvas.drawRoundRect(body, round, round, fill);

            box.set(body);
            box.inset(0.6f * unit, 0.6f * unit);
            float rimR = Math.max(0f, round - 0.6f * unit);
            line.setStrokeWidth(Math.max(1f, 1.1f * unit));
            line.setShader(new LinearGradient(
                    body.left, body.top, body.right, body.bottom,
                    new int[]{
                        (solidAccent & 0x00FFFFFF) | (dark ? 0x72000000 : 0x56000000),
                        (ink & 0x00FFFFFF) | (dark ? 0x26000000 : 0x1E000000),
                        (solidAccent & 0x00FFFFFF) | (dark ? 0x42000000 : 0x30000000)
                    },
                    null,
                    Shader.TileMode.CLAMP));
            canvas.drawRoundRect(box, rimR, rimR, line);
            line.setShader(null);
        }

        private void drawGlassContent(Canvas canvas, int ink, int shell, int lit) {
            boolean dark = luma(ground) < 0.5f;
            int solidAccent = accent | 0xFF000000;
            int activeInk = dark ? mixColors(solidAccent, 0xFFFFFFFF, 0.52f) : mixColors(solidAccent, 0xFF140D26, 0.25f);
            int quiet = mixColors(dark ? 0xFF161126 : 0xFFF3EEFD, ink, dark ? 0.64f : 0.60f);
            float icon = 22f * unit;
            float label = 10f * unit;
            boolean peeking = SystemClock.uptimeMillis() < peekUntil;

            if (!Float.isNaN(dropX) && tabs.length > 0 && hold < 0.99f) {
                float each = (body.width() - 10f * unit) / tabs.length;
                float halfW = Math.min(each / 2f - 2f * unit, 36f * unit);
                float halfH = body.height() / 2f - 5f * unit;
                float squircleR = Math.min(15f * unit, halfH);
                box.set(dropX - halfW, body.centerY() - halfH, dropX + halfW, body.centerY() + halfH);
                int pillFill = mixColors(dark ? 0xFF281F44 : 0xFFEBE2FF, solidAccent, 0.26f);
                fill.setColor((pillFill & 0x00FFFFFF) | (Math.round((dark ? 165f : 195f) * (1f - hold)) << 24));
                canvas.drawRoundRect(box, squircleR, squircleR, fill);
                line.setStrokeWidth(Math.max(1f, 0.9f * unit));
                line.setColor((solidAccent & 0x00FFFFFF) | (Math.round((dark ? 115f : 90f) * (1f - hold)) << 24));
                canvas.drawRoundRect(box, squircleR, squircleR, line);

                float barHalfW = 9f * unit;
                float barHalfH = 1.6f * unit;
                box.set(
                        dropX - barHalfW,
                        body.bottom - 5.2f * unit - barHalfH,
                        dropX + barHalfW,
                        body.bottom - 5.2f * unit + barHalfH);
                fill.setColor((solidAccent & 0x00FFFFFF) | (Math.round(235f * (1f - hold)) << 24));
                canvas.drawRoundRect(box, barHalfH, barHalfH, fill);
            }

            for (Tab t : tabs) {
                int saved = -1;
                float seen = peeking ? 1f : t.shown;
                if (seen < 0.99f) {
                    saved = canvas.saveLayerAlpha(t.left, body.top, t.right, body.bottom, Math.round(seen * 255f));
                }
                float cx = (t.left + t.right) / 2f;
                if (t.kind == CREATE) {
                    drawCreateButton(canvas, cx, body.centerY());
                    if (saved >= 0) canvas.restoreToCount(saved);
                    continue;
                }
                float lift = Float.isNaN(dropX)
                        ? t.open
                        : Math.max(0f, 1f - Math.abs(cx - dropX) / Math.max(1f, t.right - t.left));
                int color = mixColors(quiet, activeInk, lift);
                boolean named = t.shownName != null && !t.shownName.isEmpty();
                float iconTop = named
                        ? body.centerY() - (icon + 1.5f * unit + label) / 2f - 1.5f * unit
                        : body.centerY() - icon / 2f;
                float iconSize = icon * (1f + 0.08f * lift);
                float iconShift = (iconSize - icon) / 2f;
                drawTabEmblem(canvas, t, cx - iconSize / 2f, iconTop - iconShift, iconSize, color);
                if (named) {
                    words.setTextSize(label);
                    words.setColor(color);
                    words.setAlpha(Math.round(190f + 65f * lift));
                    if (glassLabelAscent == 0f) glassLabelAscent = words.getFontMetrics().ascent;
                    canvas.drawText(t.shownName, cx - t.shownWide / 2f, iconTop + icon + 1f * unit - glassLabelAscent, words);
                    words.setTextSize(13f * unit);
                    words.setAlpha(255);
                }
                if (t.count != null) drawBadge(canvas, t.count, cx + icon / 2f - 6f * unit, iconTop - 4f * unit, shell);
                else if (t.dot) drawDot(canvas, cx + icon / 2f - 2f * unit, iconTop + 3f * unit, shell);
                if (saved >= 0) canvas.restoreToCount(saved);
            }
        }

        private void drawTabEmblem(Canvas canvas, Tab tab, float left, float top, float size, int color) {
            Path path = getTabIconPath(tab.kind, tab.open > 0.5f);
            int saved = canvas.save();
            if (tab.kind == PROFILE && faceShader != null && face != null) {
                float r = size * 0.54f;
                float cx = left + size / 2f;
                float cy = top + size / 2f;
                if (tab.open > 0.01f) {
                    fill.setColor(color);
                    canvas.drawCircle(cx, cy, r + 2f * unit * tab.open, fill);
                }
                canvas.translate(cx, cy);
                float side = Math.min(face.getWidth(), face.getHeight());
                faceMatrix.setTranslate(-face.getWidth() / 2f, -face.getHeight() / 2f);
                faceMatrix.postScale(2f * r / side, 2f * r / side);
                faceShader.setLocalMatrix(faceMatrix);
                facePaint.setShader(faceShader);
                canvas.drawCircle(0f, 0f, r, facePaint);
            } else if (path != null) {
                canvas.translate(left, top);
                canvas.scale(size / 960f, size / 960f);
                canvas.translate(0f, 960f);
                fill.setColor(color);
                canvas.drawPath(path, fill);
            } else if (tab.view.getChildCount() > 0) {
                View nativeIcon = tab.view.getChildAt(0);
                if (nativeIcon.getWidth() > 0 && nativeIcon.getHeight() > 0) {
                    float scale = size * 1.25f / nativeIcon.getHeight();
                    canvas.translate(
                            left + size / 2f - nativeIcon.getWidth() * scale / 2f,
                            top + size / 2f - nativeIcon.getHeight() * scale / 2f);
                    canvas.scale(scale, scale);
                    try {
                        nativeIcon.draw(canvas);
                    } catch (Throwable ignored) {
                    }
                }
            }
            canvas.restoreToCount(saved);
        }

        private void drawCreateButton(Canvas canvas, float cx, float cy) {
            float r = 18f * unit;
            int solidAccent = accent | 0xFF000000;
            float corner = 7.5f * unit;
            box.set(cx - r * 1.15f, cy - r * 0.92f, cx + r * 1.15f, cy + r * 0.92f);
            fill.setColor((solidAccent & 0x00FFFFFF) | 0x38000000);
            box.inset(-2f * unit, -2f * unit);
            canvas.drawRoundRect(box, corner + 2f * unit, corner + 2f * unit, fill);
            box.inset(2f * unit, 2f * unit);
            fill.setColor(solidAccent);
            canvas.drawRoundRect(box, corner, corner, fill);

            line.setStrokeWidth(2.4f * unit);
            line.setColor(luma(accent) >= 0.55f ? 0xFF140D26 : 0xFFFFFFFF);
            line.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(cx - 6f * unit, cy, cx + 6f * unit, cy, line);
            canvas.drawLine(cx, cy - 6f * unit, cx, cy + 6f * unit, line);
            line.setStrokeCap(Paint.Cap.BUTT);
        }

        private float badgeWidth(Tab t) {
            return t.count == null ? 0f : Math.max(16f * unit, badgePaint.measureText(t.count) + 8f * unit) + 4f * unit;
        }

        private void drawBadge(Canvas canvas, String count, float left, float top, int around) {
            float high = 16f * unit;
            float across = Math.max(high, badgePaint.measureText(count) + 8f * unit);
            box.set(left - 1.5f * unit, top - 1.5f * unit, left + across + 1.5f * unit, top + high + 1.5f * unit);
            fill.setColor(around);
            canvas.drawRoundRect(box, box.height() / 2f, box.height() / 2f, fill);
            box.set(left, top, left + across, top + high);
            fill.setColor(accent | 0xFF000000);
            canvas.drawRoundRect(box, high / 2f, high / 2f, fill);
            badgePaint.setColor(luma(accent) < 0.6f ? 0xFFFFFFFF : 0xFF161823);
            Paint.FontMetrics fm = badgePaint.getFontMetrics();
            canvas.drawText(count, box.centerX(), box.centerY() - (fm.ascent + fm.descent) / 2f, badgePaint);
        }

        private void drawDot(Canvas canvas, float x, float y, int around) {
            fill.setColor(around);
            canvas.drawCircle(x, y, 5.5f * unit, fill);
            fill.setColor(accent | 0xFF000000);
            canvas.drawCircle(x, y, 4f * unit, fill);
        }

        @Override
        public void setAlpha(int alpha) {}

        @Override
        public void setColorFilter(ColorFilter colorFilter) {}

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static int surfaceInk(int ground) {
        return luma(ground) < 0.5f ? 0xFFFFFFFF : 0xFF161823;
    }

    private static float luma(int color) {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f;
    }

    private static int mixColors(int from, int to, float ratio) {
        if (ratio <= 0f) return from;
        if (ratio >= 1f) return to;
        return Color.argb(
                255,
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * ratio),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * ratio),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * ratio));
    }
}
