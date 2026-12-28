/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Shared diagnostic logger replacing silent catch blocks across HerTok.
 * Keeps a compact bounded in-memory ring buffer alongside Android Logcat output
 * and persists the last uncaught crash stack trace for non-destructive diagnostics.
 */
public final class HerLog {
    private static final String LOG_TAG = "HerTok";
    private static final String PREF_NAME = "hertok_diag";
    private static final String KEY_LAST_CRASH = "last_crash_trace";
    private static final int MAX_ENTRIES = 80;
    private static final ArrayDeque<String> RING = new ArrayDeque<>(MAX_ENTRIES + 4);
    private static volatile long sLastSameKeyMs = 0L;
    private static volatile String sLastSameKey = "";
    private static volatile Context sCrashContext;
    private static volatile boolean sCrashInstalled = false;

    private HerLog() {}

    public static void installUncaughtHandler(Context ctx) {
        if (ctx != null) {
            Context app = ctx.getApplicationContext();
            sCrashContext = app != null ? app : ctx;
        }
        if (sCrashInstalled) return;
        sCrashInstalled = true;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            recordCrashSync(thread, throwable);
            if (prev != null) {
                prev.uncaughtException(thread, throwable);
            }
        });
    }

    private static void recordCrashSync(Thread thread, Throwable throwable) {
        try {
            String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            String trace = ts + " [" + (thread != null ? thread.getName() : "?") + "]\n"
                    + Log.getStackTraceString(throwable);
            Log.e(LOG_TAG, "Uncaught crash:\n" + trace);
            Context c = sCrashContext;
            if (c != null) {
                SharedPreferences sp = c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
                sp.edit().putString(KEY_LAST_CRASH, trace).commit();
                File dir = c.getExternalFilesDir(null);
                if (dir != null) {
                    File f = new File(dir, "hertok_last_crash.txt");
                    try (FileOutputStream fos = new FileOutputStream(f, false)) {
                        fos.write(trace.getBytes(StandardCharsets.UTF_8));
                        fos.getFD().sync();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void i(String component, String msg) {
        String line = format("I", component, msg, null);
        try {
            Log.i(LOG_TAG, line);
        } catch (Throwable ignored) {
        }
        push(line);
    }

    public static void w(String component, String msg, Throwable t) {
        long now = System.currentTimeMillis();
        String key = component + "|" + msg + "|" + (t != null ? t.getClass().getSimpleName() : "");
        if (key.equals(sLastSameKey) && now - sLastSameKeyMs < 2000L) {
            return;
        }
        sLastSameKey = key;
        sLastSameKeyMs = now;
        String line = format("W", component, msg, t);
        try {
            Log.w(LOG_TAG, line, t);
        } catch (Throwable ignored) {
        }
        push(line);
    }

    public static List<String> snapshot() {
        synchronized (RING) {
            return new ArrayList<>(RING);
        }
    }

    public static String getLastCrashText() {
        try {
            Context c = sCrashContext;
            if (c == null) return "";
            return c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_LAST_CRASH, "");
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static String exportText() {
        List<String> lines = snapshot();
        String crash = getLastCrashText();
        if (lines.isEmpty() && (crash == null || crash.isEmpty())) {
            return HerLang.tr("Ошибок не зафиксировано.", "No errors recorded.");
        }
        StringBuilder sb = new StringBuilder(lines.size() * 64 + (crash != null ? crash.length() + 32 : 0));
        if (crash != null && !crash.isEmpty()) {
            sb.append("=== LAST CRASH ===\n").append(crash).append("\n=== LOGS ===\n");
        }
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(lines.get(i));
        }
        return sb.toString();
    }

    private static void push(String line) {
        synchronized (RING) {
            if (RING.size() >= MAX_ENTRIES) {
                RING.removeFirst();
            }
            RING.addLast(line);
        }
    }

    private static String format(String lvl, String component, String msg, Throwable t) {
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss", Locale.US);
        String ts = fmt.format(new Date());
        String err = "";
        if (t != null) {
            String em = t.getMessage();
            err = " [" + t.getClass().getSimpleName() + (em != null && !em.isEmpty() ? (": " + em) : "") + "]";
        }
        return ts + " " + lvl + "/" + (component == null ? "core" : component)
                + ": " + (msg == null ? "" : msg) + err;
    }
}
