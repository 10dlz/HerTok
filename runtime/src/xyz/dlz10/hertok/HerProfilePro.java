/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Profile Pro Enhancements (hooked directly into TikTok 48.0.3's ProfileHeaderBioBaseComponent!):
 * - Renders directly inside the REAL Bio LinearLayout (Xr() / LLJLIL) above the Videos/Bookmarks tabs
 * - Shows "История просмотров" compact pill (on own profile), "В TikTok с [дата]" exact creation line,
 *   and the full-width sleek Profile Anthem pill player ([▶/⏸] track — artist [live audio bars])!
 */
public final class HerProfilePro {
    private static final int TAG_PRO_CONTAINER = 0x7F486401;
    private static final int TAG_PRO_SIG = 0x7F486402;
    private static final long MIN_TIKTOK_EPOCH_SEC = 1_451_606_400L; // 2016-01-01
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile WeakReference<Object> sLastBioComp = new WeakReference<>(null);
    private static volatile String sLastObservedUid = "";
    private static volatile String sLastObservedHandle = "";

    private HerProfilePro() {}

    public static void onProfileUserObserved(String uid, String handle) {
        if (uid != null && !uid.trim().isEmpty()) {
            sLastObservedUid = uid.trim();
            if (handle != null) sLastObservedHandle = handle.trim();
        }
    }

    public static void refreshActive() {
        final Object comp = sLastBioComp.get();
        if (comp != null) {
            MAIN.post(() -> onProfileBioBound(comp));
        }
    }

    /** Called by bytecode hook at the end of ProfileHeaderBioBaseComponent.Gb(ProfileComponents). */
    public static void onProfileBioBound(final Object bioComp) {
        if (bioComp == null) return;
        sLastBioComp = new WeakReference<>(bioComp);
        Runnable task = () -> {
            try {
                LinearLayout bioLayout = resolveBioLinearLayout(bioComp);
                if (bioLayout == null) return;
                String uid = resolveUidFromBioComponent(bioComp);
                if (uid.isEmpty()) {
                    // Own profile vs other profile fallback
                    String cls = bioComp.getClass().getName();
                    if (!cls.contains("Other")) {
                        uid = HerTokConfig.getCurUid();
                    }
                    if (uid.isEmpty()) uid = sLastObservedUid;
                }
                if (uid.isEmpty()) return;
                injectIntoBioContainer(bioLayout, uid);
            } catch (Throwable ignored) {
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
            MAIN.postDelayed(task, 240L);
        } else {
            MAIN.post(task);
        }
    }

    /** Legacy helper kept for HerTokBadges fallback call. */
    public static void attachNearProfileView(TextView anchorTv, String uid, String handle) {
        onProfileUserObserved(uid, handle);
        Object comp = sLastBioComp.get();
        if (comp != null) {
            MAIN.post(() -> onProfileBioBound(comp));
        }
    }

    private static LinearLayout resolveBioLinearLayout(Object bioComp) {
        try {
            Method xr = bioComp.getClass().getMethod("Xr");
            Object v = xr.invoke(bioComp);
            if (v instanceof LinearLayout) return (LinearLayout) v;
        } catch (Throwable ignored) {
        }
        try {
            Field f = findField(bioComp.getClass(), "LLJLIL");
            if (f != null) {
                Object v = f.get(bioComp);
                if (v instanceof LinearLayout) return (LinearLayout) v;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String resolveUidFromBioComponent(Object bioComp) {
        try {
            // Mirror ProfileHeaderBioBaseComponent.Gb: LX/034j.LJIIL(bioComp) -> LIZ(scope, IProfileBaseAbility.class, null) -> eh1() -> getUserProfileInfo()
            Class<?> c34j = Class.forName("X.034j");
            Class<?> iBase = Class.forName("com.ss.android.ugc.profile.platform.base.base.IProfileBaseAbility");
            Object scope = null;
            for (Method m : c34j.getMethods()) {
                if ("LJIIL".equals(m.getName()) && m.getParameterTypes().length == 1) {
                    try {
                        scope = m.invoke(null, bioComp);
                        if (scope != null) break;
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (scope != null) {
                Object ability = null;
                for (Method m : c34j.getMethods()) {
                    if ("LIZ".equals(m.getName()) && m.getParameterTypes().length == 3) {
                        try {
                            ability = m.invoke(null, scope, iBase, null);
                            if (ability != null) break;
                        } catch (Throwable ignored) {
                        }
                    }
                }
                if (ability != null) {
                    Object common = ability.getClass().getMethod("eh1").invoke(ability);
                    if (common != null) {
                        Object upi = common.getClass().getMethod("getUserProfileInfo").invoke(common);
                        if (upi != null) {
                            Object u = upi.getClass().getMethod("getUid").invoke(upi);
                            if (u instanceof String && !((String) u).trim().isEmpty()) {
                                return ((String) u).trim();
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    /** Decodes approximate account creation epoch seconds from TikTok 64-bit Snowflake UID. */
    public static long decodeAccountEpochSec(String uid) {
        if (uid == null) return 0L;
        String clean = uid.trim();
        if (clean.length() < 16 || clean.length() > 20) return 0L;
        try {
            long val = Long.parseLong(clean);
            long sec = val >>> 32;
            long nowSec = (System.currentTimeMillis() / 1000L) + 86400L;
            if (sec >= MIN_TIKTOK_EPOCH_SEC && sec <= nowSec) {
                return sec;
            }
        } catch (Throwable ignored) {
        }
        return 0L;
    }

    public static String formatAccountSinceFull(String uid) {
        long sec = decodeAccountEpochSec(uid);
        if (sec <= 0L) return "";
        try {
            boolean en = HerLang.isEn();
            Locale loc = en ? Locale.US : new Locale("ru");
            String pattern = en ? "MMM d, yyyy" : "d MMMM yyyy";
            String fmt = new SimpleDateFormat(pattern, loc).format(new Date(sec * 1000L));
            return HerLang.tr("В TikTok с ", "On TikTok since ") + fmt;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static void injectIntoBioContainer(final LinearLayout host, final String uid) {
        if (host == null || uid == null || uid.isEmpty()) return;
        boolean showAge = HerTokConfig.isShowAccountAge();
        boolean showHist = HerTokConfig.isProfileHistoryBtn();
        boolean showAnthem = HerTokConfig.isProfileAnthemBar();
        if (!showAge && !showHist && !showAnthem) {
            View old = host.findViewById(TAG_PRO_CONTAINER);
            if (old != null) host.removeView(old);
            return;
        }

        final Context ctx = host.getContext();
        if (ctx == null) return;
        String myUid = HerTokConfig.getCurUid();
        boolean isOwn = myUid != null && !myUid.isEmpty() && myUid.equals(uid.trim());

        String ageText = showAge ? formatAccountSinceFull(uid) : "";
        boolean wantHist = showHist && isOwn;

        HerMusicHub.MusicTrack anthem = null;
        if (showAnthem) {
            if (isOwn) {
                anthem = HerMusicHub.getOwnProfileAnthem();
            }
            if (anthem == null) {
                HerTokBadges.StyleRecord st = HerTokBadges.getStyleForUid(uid);
                if (st != null && st.anthemUrl != null && !st.anthemUrl.isEmpty()) {
                    anthem = new HerMusicHub.MusicTrack(
                            "cloud_" + uid,
                            st.anthemTitle,
                            st.anthemAuthor,
                            st.anthemUrl,
                            "",
                            st.anthemCover,
                            "",
                            st.ts * 1000L);
                }
            }
        }

        if (ageText.isEmpty() && !wantHist && anthem == null) {
            View old = host.findViewById(TAG_PRO_CONTAINER);
            if (old != null) host.removeView(old);
            return;
        }

        String sig = uid + "|" + HerLang.isEn() + "|" + ageText + "|" + wantHist + "|" + (anthem != null ? anthem.id + "|" + anthem.title + "|" + anthem.bestPlaybackSource() : "");
        View existing = host.findViewById(TAG_PRO_CONTAINER);
        if (existing != null && sig.equals(existing.getTag(TAG_PRO_SIG))) {
            return;
        }
        if (existing != null) {
            host.removeView(existing);
        }

        final HerTokTheme theme = HerTokTheme.resolve(ctx);
        final float d = ctx.getResources().getDisplayMetrics().density;
        boolean darkUi = (ctx.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;

        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setId(TAG_PRO_CONTAINER);
        wrap.setTag(TAG_PRO_SIG, sig);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.START);
        wrap.setPadding(0, Math.round(4 * d), Math.round(12 * d), Math.round(6 * d));

        // 1. Compact "История просмотров" chip (matching TikTok Studio pill in Video 1!)
        if (wantHist) {
            LinearLayout histPill = new LinearLayout(ctx);
            histPill.setOrientation(LinearLayout.HORIZONTAL);
            histPill.setGravity(Gravity.CENTER_VERTICAL);
            histPill.setPadding(Math.round(11 * d), Math.round(6 * d), Math.round(12 * d), Math.round(6 * d));
            histPill.setBackground(HerMaxShapes.ripplePill(
                    darkUi ? 0x1EFFFFFF : 0x10000000,
                    theme.primaryContainer, 0, 0f));

            ImageView hIco = new ImageView(ctx);
            hIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_HISTORY, theme.primaryAccent, false));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(14 * d), Math.round(14 * d));
            ilp.rightMargin = Math.round(6 * d);
            histPill.addView(hIco, ilp);

            TextView hTxt = new TextView(ctx);
            hTxt.setText(HerLang.tr("История просмотров", "Watch history"));
            hTxt.setTextSize(12.2f);
            hTxt.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            hTxt.setTextColor(darkUi ? 0xFFEAEAF0 : 0xFF161823);
            histPill.addView(hTxt);

            histPill.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerTokStudioActivity.launchHistory(ctx);
            });
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hlp.bottomMargin = Math.round(6 * d);
            wrap.addView(histPill, hlp);
        }

        // 2. Clean text line: "В TikTok с 15 июня 2023" (matching Video 1 00:07!)
        if (!ageText.isEmpty()) {
            TextView ageTv = new TextView(ctx);
            ageTv.setText(ageText);
            ageTv.setTextSize(12.2f);
            ageTv.setTextColor(darkUi ? 0xA6FFFFFF : 0x8C161823);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.bottomMargin = anthem != null ? Math.round(8 * d) : Math.round(2 * d);
            wrap.addView(ageTv, alp);
        }

        // 3. Full-width sleek Profile Anthem mini-player bar (matching Video 1 00:07-00:12!)
        if (anthem != null && !anthem.bestPlaybackSource().isEmpty()) {
            final HerMusicHub.MusicTrack track = anthem;
            final String playSrc = track.bestPlaybackSource();

            LinearLayout bar = new LinearLayout(ctx);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(12 * d), Math.round(8 * d));
            bar.setBackground(HerMaxShapes.rippleRounded(
                    darkUi ? 0xFF1F222C : 0xFFF1F2F6,
                    theme.primaryContainer,
                    darkUi ? 0x22FFFFFF : 0x16000000,
                    Math.max(1f, 0.75f * d),
                    14 * d));

            final PlayPauseIconView playIco = new PlayPauseIconView(ctx, darkUi ? Color.WHITE : 0xFF161823);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(Math.round(28 * d), Math.round(28 * d));
            plp.rightMargin = Math.round(10 * d);
            bar.addView(playIco, plp);

            TextView trackTv = new TextView(ctx);
            String label = track.title + (track.author.isEmpty() || track.title.toLowerCase(Locale.ROOT).contains(track.author.toLowerCase(Locale.ROOT))
                    ? "" : (" - " + track.author));
            trackTv.setText(label);
            trackTv.setTextSize(13.2f);
            trackTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            trackTv.setTextColor(darkUi ? Color.WHITE : 0xFF161823);
            trackTv.setSingleLine(true);
            trackTv.setEllipsize(TextUtils.TruncateAt.END);
            bar.addView(trackTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final MiniEqBarsView eqBars = new MiniEqBarsView(ctx, theme.primaryAccent);
            LinearLayout.LayoutParams eqlp = new LinearLayout.LayoutParams(Math.round(22 * d), Math.round(18 * d));
            eqlp.leftMargin = Math.round(10 * d);
            bar.addView(eqBars, eqlp);

            final Runnable syncVisual = () -> {
                boolean active = HerBackgroundAudio.isActiveUrl(playSrc) || HerBackgroundAudio.isActiveUrl(track.audioUrl);
                boolean playing = active && HerBackgroundAudio.isPlaying();
                playIco.setPlaying(playing);
                eqBars.setAnimating(playing);
            };
            syncVisual.run();

            bar.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) {
                    HerBackgroundAudio.addStateListener(syncVisual);
                    syncVisual.run();
                }
                @Override public void onViewDetachedFromWindow(View v) {
                    HerBackgroundAudio.removeStateListener(syncVisual);
                    eqBars.setAnimating(false);
                }
            });

            bar.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                boolean active = HerBackgroundAudio.isActiveUrl(playSrc) || HerBackgroundAudio.isActiveUrl(track.audioUrl);
                if (active) {
                    HerBackgroundAudio.stop(ctx);
                } else {
                    HerBackgroundAudio.startSingleTrack(
                            ctx, track.id, track.title, HerLang.tr("Трек профиля · ", "Profile anthem · ") + track.author, playSrc, track.audioUrl);
                }
                syncVisual.run();
            });
            bar.setOnLongClickListener(v -> {
                HerMotion.hapticTick(v);
                Activity a = HerMaxSheet.unwrapActivity(ctx);
                if (a != null) HerMusicHub.showMusicHubSheet(a);
                return true;
            });

            wrap.addView(bar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        host.addView(wrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static final class PlayPauseIconView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path tri = new android.graphics.Path();
        private final RectF rf = new RectF();
        private boolean playing = false;

        PlayPauseIconView(Context ctx, int color) {
            super(ctx);
            paint.setColor(color);
            paint.setStyle(Paint.Style.FILL);
        }

        void setPlaying(boolean p) {
            if (this.playing != p) {
                this.playing = p;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float r = Math.min(w, h) * 0.48f;
            // Subtle circular button backing
            int orig = paint.getColor();
            paint.setColor((orig & 0x00FFFFFF) | 0x1E000000);
            c.drawCircle(cx, cy, r, paint);
            paint.setColor(orig);
            if (playing) {
                float bw = r * 0.24f;
                float bh = r * 0.68f;
                float gap = r * 0.16f;
                rf.set(cx - gap - bw, cy - bh * 0.5f, cx - gap, cy + bh * 0.5f);
                c.drawRoundRect(rf, bw * 0.4f, bw * 0.4f, paint);
                rf.set(cx + gap, cy - bh * 0.5f, cx + gap + bw, cy + bh * 0.5f);
                c.drawRoundRect(rf, bw * 0.4f, bw * 0.4f, paint);
            } else {
                float s = r * 0.44f;
                tri.reset();
                tri.moveTo(cx - s * 0.45f, cy - s);
                tri.lineTo(cx + s * 0.95f, cy);
                tri.lineTo(cx - s * 0.45f, cy + s);
                tri.close();
                c.drawPath(tri, paint);
            }
        }
    }

    private static final class MiniEqBarsView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private boolean animating = false;

        MiniEqBarsView(Context ctx, int color) {
            super(ctx);
            paint.setColor(color);
            paint.setStyle(Paint.Style.FILL);
        }

        void setAnimating(boolean a) {
            if (this.animating != a) {
                this.animating = a;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float barW = w / 7f;
            float t = animating ? (SystemClock.uptimeMillis() % 1200L) / 1200f * (float) (Math.PI * 2.0) : 0f;
            float[] base = {0.38f, 0.78f, 0.55f, 0.90f};
            for (int i = 0; i < 4; i++) {
                float frac = animating
                        ? (0.25f + 0.72f * (float) Math.abs(Math.sin(t + i * 1.15)))
                        : base[i] * 0.45f;
                float bh = Math.max(barW, h * frac);
                float x = i * (barW * 1.85f);
                rf.set(x, (h - bh) * 0.5f, x + barW, (h + bh) * 0.5f);
                c.drawRoundRect(rf, barW * 0.5f, barW * 0.5f, paint);
            }
            if (animating) {
                postInvalidateDelayed(55L);
            }
        }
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
}
