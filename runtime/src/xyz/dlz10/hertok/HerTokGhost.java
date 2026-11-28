/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Ghost & Privacy Suite: suppresses read receipts (`MarkConversationRead`), typing indicators
 * (`TypingStatusSenderTimer`), profile view telemetry (`ProfileViewerApiService.reportView`),
 * story view reporting, and preserves incoming recalled messages (`RecallMessageUpdater`)
 * with live counters (All Rights Reserved, @dlz10.xyz).
 */
public final class HerTokGhost {
    private static final AtomicInteger BLOCKED_READS = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_TYPING = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_PROFILE_VIEWS = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_STORY_VIEWS = new AtomicInteger(0);
    private static final AtomicInteger SAVED_RECALLS = new AtomicInteger(0);

    private HerTokGhost() {}

    public static boolean shouldGhostRead() {
        if (!HerTokConfig.isGhostRead()) return false;
        BLOCKED_READS.incrementAndGet();
        return true;
    }

    public static boolean shouldGhostTyping() {
        if (!HerTokConfig.isGhostTyping()) return false;
        BLOCKED_TYPING.incrementAndGet();
        return true;
    }

    public static boolean shouldGhostProfile() {
        if (!HerTokConfig.isGhostProfile()) return false;
        BLOCKED_PROFILE_VIEWS.incrementAndGet();
        return true;
    }

    public static boolean shouldGhostStoryView(int awemeType) {
        if (!HerTokConfig.isGhostStory()) return false;
        // Story aweme_type == 40 in TikTok 47.2.41; allow regular feed stats unless story view
        if (awemeType == 40) {
            BLOCKED_STORY_VIEWS.incrementAndGet();
            return true;
        }
        return false;
    }

    public static boolean shouldGhostStoryStats(Object statsReq) {
        if (!HerTokConfig.isGhostStory() || statsReq == null) return false;
        try {
            java.lang.reflect.Method m = statsReq.getClass().getMethod("LIZ");
            Object mapObj = m.invoke(statsReq);
            if (mapObj instanceof java.util.Map<?, ?>) {
                java.util.Map<?, ?> map = (java.util.Map<?, ?>) mapObj;
                if ("40".equals(String.valueOf(map.get("aweme_type")))
                        || map.containsKey("story_consumption_type")
                        || map.containsKey("user_story_version")) {
                    BLOCKED_STORY_VIEWS.incrementAndGet();
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean shouldKeepRecalled() {
        return HerTokConfig.isKeepRecalled();
    }

    public static void recordRecallSuppressed(Object messageBody) {
        if (messageBody != null) {
            SAVED_RECALLS.incrementAndGet();
        }
    }

    public static String summaryStats() {
        return "Прочтений скрыто: " + BLOCKED_READS.get()
                + " · Набор скрыт: " + BLOCKED_TYPING.get()
                + " · Профили/Истории: " + (BLOCKED_PROFILE_VIEWS.get() + BLOCKED_STORY_VIEWS.get())
                + " · Спасено удалённых: " + SAVED_RECALLS.get();
    }
}
