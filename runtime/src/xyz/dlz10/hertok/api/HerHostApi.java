/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.api;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;

/**
 * Host service interface exposed to every HerTok plugin module.
 * Provides isolated storage, account-scoped preferences, UI dialogs,
 * background task scheduling, HTTP/download helpers, and live diagnostics logging.
 */
public interface HerHostApi {
    /** Stable plugin API level supported by this HerTok build. */
    int API_VERSION = 1;

    interface DownloadListener {
        void onComplete(File file, boolean ok, String errorMessage);
    }

    /** Application context (safe to hold across activity transitions). */
    Context appContext();

    /** Currently resumed Activity, or null if backgrounded. Never retain permanently. */
    Activity currentActivity();

    /** Plugin identifier as declared in manifest. */
    String moduleId();

    /** Active TikTok UID if signed in, or empty string. */
    String accountId();

    /** Plugin-private device-wide SharedPreferences. */
    SharedPreferences prefs();

    /** Plugin-private per-account SharedPreferences (falls back to guest store when logged out). */
    SharedPreferences accountPrefs();

    /** Read-only unpacked directory of this plugin (or data directory for built-in/script modules). */
    File moduleDir();

    /** Writable private directory for plugin caches and exports. */
    File dataDir();

    /** Current resolved accent ARGB color from HerTokTheme. */
    int themeAccentColor();

    /** Post work safely onto the Android main thread. */
    void runOnUi(Runnable task);

    /** Run work on the shared HerTok plugin background thread pool with crash isolation. */
    void runBackground(String taskName, Runnable task);

    /** Synchronous GET fetch returning raw bytes, or null on network/IO failure. Call off main thread. */
    byte[] httpGet(String url);

    /** Download a URL asynchronously into Downloads/HerTok/<subDir>/<fileName> or app dir. */
    void downloadFile(String url, String subDir, String fileName, DownloadListener listener);

    /** Present a themed modal dialog on the current Activity. */
    void showSheet(String title, String message);

    /** Show a short toast notification safely on the main thread. */
    void showToast(String text);

    /** Update or show a floating progress banner scoped to this plugin's jobId. */
    void showProgress(String jobId, String label, int percent);

    /** Dismiss a previously shown floating progress banner. */
    void hideProgress(String jobId);

    /** Copy plain text to the system clipboard. */
    void copyText(String value);

    /** Register a quick action entry exposed inside Studio and quick menus. */
    void registerQuickAction(String actionId, String title, String subtitle, Runnable action);

    /** Remove a previously registered quick action. */
    void unregisterQuickAction(String actionId);

    /** Write a structured line to the HerTok live plugin diagnostics journal. */
    void log(String level, String message);
}
