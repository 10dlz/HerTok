/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * In-memory ring buffer journal for HerTok plugins diagnostics and crash isolation traces.
 */
public final class HerPluginLog {
    private static final int MAX_LINES = 300;
    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("HH:mm:ss", Locale.US);

    public static final class Entry {
        public final long timeMs;
        public final String moduleId;
        public final String level;
        public final String message;

        public Entry(long timeMs, String moduleId, String level, String message) {
            this.timeMs = timeMs;
            this.moduleId = moduleId;
            this.level = level;
            this.message = message;
        }

        public String formatLine() {
            String ts;
            synchronized (TIME_FMT) {
                ts = TIME_FMT.format(new Date(timeMs));
            }
            return "[" + ts + "] [" + level + "] " + moduleId + ": " + message;
        }
    }

    private HerPluginLog() {}

    public static void add(String moduleId, String level, String message) {
        if (message == null) return;
        String id = (moduleId == null || moduleId.isEmpty()) ? "core" : moduleId;
        String lv = (level == null || level.isEmpty()) ? "INFO" : level.toUpperCase(Locale.US);
        String msg = message.length() > 600 ? message.substring(0, 600) + "..." : message;
        synchronized (ENTRIES) {
            ENTRIES.add(0, new Entry(System.currentTimeMillis(), id, lv, msg));
            while (ENTRIES.size() > MAX_LINES) {
                ENTRIES.remove(ENTRIES.size() - 1);
            }
        }
    }

    public static void error(String moduleId, String where, Throwable t) {
        String detail = (t == null) ? "unknown error"
                : (t.getClass().getSimpleName() + ": " + (t.getMessage() != null ? t.getMessage() : ""));
        add(moduleId, "ERR", where + " -> " + detail);
    }

    public static List<Entry> snapshot() {
        synchronized (ENTRIES) {
            return Collections.unmodifiableList(new ArrayList<>(ENTRIES));
        }
    }

    public static String exportPlainText() {
        StringBuilder sb = new StringBuilder();
        List<Entry> list = snapshot();
        for (int i = list.size() - 1; i >= 0; i--) {
            sb.append(list.get(i).formatLine()).append('\n');
        }
        return sb.toString();
    }

    public static void clear() {
        synchronized (ENTRIES) {
            ENTRIES.clear();
        }
    }
}
