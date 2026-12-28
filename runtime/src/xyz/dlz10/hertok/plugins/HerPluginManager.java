/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import dalvik.system.DexClassLoader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import xyz.dlz10.hertok.HerLang;
import xyz.dlz10.hertok.HerMaxSheet;
import xyz.dlz10.hertok.HerTokConfig;
import xyz.dlz10.hertok.HerTokProvider;
import xyz.dlz10.hertok.HerTokTheme;
import xyz.dlz10.hertok.HerVectorIcons;
import xyz.dlz10.hertok.api.HerHostApi;
import xyz.dlz10.hertok.api.HerModule;
import xyz.dlz10.hertok.plugins.builtin.HerBuiltinModules;

/**
 * Clean-room plugin runtime manager for HerTok v3.0.0.
 * Handles discovery, validation, installation (.htp DEX / .htjs script / .htui style),
 * isolated DexClassLoader loading, lifecycle, circuit-breaker fault isolation,
 * quick actions registry, and persistence.
 */
public final class HerPluginManager {
    private static final String STATE_PREFS = "hertok_plugins_state";
    private static final String PLUGINS_ROOT = "hertok_plugins";
    private static final String DEX_OPT_ROOT = "hertok_plugins_opt";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Map<String, LoadedPlugin> REGISTRY = new LinkedHashMap<>();
    private static final List<QuickActionEntry> QUICK_ACTIONS = new CopyOnWriteArrayList<>();

    private static volatile Context sAppContext;
    private static volatile boolean sBooted = false;

    public static final class QuickActionEntry {
        public final String moduleId;
        public final String actionId;
        public final String title;
        public final String subtitle;
        public final Runnable action;

        public QuickActionEntry(String moduleId, String actionId, String title, String subtitle, Runnable action) {
            this.moduleId = moduleId;
            this.actionId = actionId;
            this.title = title;
            this.subtitle = subtitle;
            this.action = action;
        }
    }

    public static final class LoadedPlugin {
        public final HerPluginManifest manifest;
        public final File dir;
        public final Bitmap icon;
        public volatile HerModule instance;
        public volatile boolean enabled;
        public volatile boolean faulted;
        public volatile String faultReason = "";
        public volatile String scriptSource;

        LoadedPlugin(HerPluginManifest manifest, File dir, Bitmap icon, HerModule instance, String scriptSource) {
            this.manifest = manifest;
            this.dir = dir;
            this.icon = icon;
            this.instance = instance;
            this.scriptSource = scriptSource;
        }

        public boolean isRunning() {
            return enabled && !faulted && instance != null;
        }

        public void tripFault(String where, Throwable t) {
            faulted = true;
            faultReason = where + ": " + (t != null ? t.getClass().getSimpleName() + " " + t.getMessage() : "error");
            HerPluginLog.error(manifest.id, where, t);
            rebuildBusSnapshot();
        }
    }

    private HerPluginManager() {}

    public static void boot(Context ctx) {
        if (ctx == null || sBooted) return;
        synchronized (REGISTRY) {
            if (sBooted) return;
            sAppContext = ctx.getApplicationContext();
            sBooted = true;
            HerPluginLog.add("core", "INFO", HerLang.tr("Запуск HerPlugin Platform (API v", "Starting HerPlugin Platform (API v") + HerHostApi.API_VERSION + ")");

            // 1. Register built-in working modules first
            for (HerBuiltinModules.Spec spec : HerBuiltinModules.createAll()) {
                LoadedPlugin lp = new LoadedPlugin(spec.manifest, pluginDataDir(spec.manifest.id), null, spec.module, null);
                lp.enabled = isEnabledPref(spec.manifest.id, spec.manifest.defaultEnabled);
                REGISTRY.put(spec.manifest.id, lp);
            }

            // 2. Scan installed user plugins (.htp and .htjs) from files/hertok_plugins/
            scanDiskPluginsLocked();

            // 3. Start enabled plugins safely
            for (LoadedPlugin lp : REGISTRY.values()) {
                if (lp.enabled) {
                    startPluginLocked(lp);
                }
            }
            rebuildBusSnapshot();
        }
    }

    public static void runOnPool(String name, Runnable task) {
        POOL.execute(() -> {
            try {
                task.run();
            } catch (Throwable t) {
                HerPluginLog.error(name, "async", t);
            }
        });
    }

    private static File pluginsRootDir() {
        File d = new File(sAppContext.getFilesDir(), PLUGINS_ROOT);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File pluginDataDir(String id) {
        File d = new File(sAppContext.getFilesDir(), "hertok_plugin_data/" + HerPluginManifest.sanitizeId(id));
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File dexOptDir(String id) {
        File d = new File(sAppContext.getCodeCacheDir(), DEX_OPT_ROOT + "/" + HerPluginManifest.sanitizeId(id));
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static SharedPreferences statePrefs() {
        return sAppContext.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
    }

    private static boolean isEnabledPref(String id, boolean defVal) {
        if (sAppContext == null) return defVal;
        return statePrefs().getBoolean("en_" + id, defVal);
    }

    private static void saveEnabledPref(String id, boolean enabled) {
        if (sAppContext == null) return;
        statePrefs().edit().putBoolean("en_" + id, enabled).apply();
    }

    private static void scanDiskPluginsLocked() {
        File root = pluginsRootDir();
        File[] dirs = root.listFiles();
        if (dirs == null) return;
        for (File dir : dirs) {
            if (!dir.isDirectory()) continue;
            try {
                File scriptFile = new File(dir, "script.htjs");
                File manifestFile = new File(dir, "plugin.json");
                if (scriptFile.isFile()) {
                    String raw = readTextFile(scriptFile, HerPluginManifest.MAX_SCRIPT_BYTES);
                    HerPluginManifest m = HerPluginManifest.parseJson(raw, HerPluginManifest.KIND_SCRIPT);
                    HerScriptEngine engine = new HerScriptEngine(raw);
                    Bitmap ico = loadIconSafe(new File(dir, "icon.png"));
                    LoadedPlugin lp = new LoadedPlugin(m, dir, ico, engine, raw);
                    lp.enabled = isEnabledPref(m.id, false);
                    REGISTRY.put(m.id, lp);
                } else if (manifestFile.isFile()) {
                    String raw = readTextFile(manifestFile, HerPluginManifest.MAX_MANIFEST_BYTES);
                    HerPluginManifest m = HerPluginManifest.parseJson(raw, HerPluginManifest.KIND_DEX);
                    Bitmap ico = loadIconSafe(new File(dir, "icon.png"));
                    LoadedPlugin lp = new LoadedPlugin(m, dir, ico, null, null);
                    lp.enabled = isEnabledPref(m.id, false);
                    REGISTRY.put(m.id, lp);
                }
            } catch (Throwable t) {
                HerPluginLog.error(dir.getName(), "scan", t);
            }
        }
    }

    private static void startPluginLocked(LoadedPlugin lp) {
        if (lp == null) return;
        lp.faulted = false;
        lp.faultReason = "";
        try {
            if (lp.instance == null && lp.manifest.kind == HerPluginManifest.KIND_DEX) {
                File dex = new File(lp.dir, "module.dex");
                if (!dex.isFile()) {
                    throw new IllegalStateException(HerLang.tr("Файл module.dex не найден", "module.dex file not found"));
                }
                // Android 14+ SAFER_DYNAMIC_CODE_LOADING requires read-only DEX files
                try { dex.setWritable(false, false); } catch (Throwable ignored) {}
                File opt = dexOptDir(lp.manifest.id);
                DexClassLoader loader = new DexClassLoader(
                        dex.getAbsolutePath(),
                        opt.getAbsolutePath(),
                        null,
                        HerModule.class.getClassLoader());
                Class<?> cls = loader.loadClass(lp.manifest.entryClass);
                if (!HerModule.class.isAssignableFrom(cls)) {
                    throw new IllegalStateException(HerLang.trFmt("Класс %s не наследует HerModule", "Class %s does not extend HerModule", lp.manifest.entryClass));
                }
                lp.instance = (HerModule) cls.getDeclaredConstructor().newInstance();
            }
            if (lp.instance != null) {
                HostApiImpl api = new HostApiImpl(lp.manifest.id, lp.dir, pluginDataDir(lp.manifest.id));
                lp.instance.attachHost(api);
                lp.instance.onBoot(api);
                HerPluginLog.add(lp.manifest.id, "INFO", HerLang.tr("Модуль активирован (", "Module activated (") + lp.manifest.kindBadge() + ")");
            }
        } catch (Throwable t) {
            lp.tripFault("onBoot", t);
        }
    }

    private static void stopPluginLocked(LoadedPlugin lp) {
        if (lp == null) return;
        try {
            if (lp.instance != null) {
                lp.instance.onShutdown();
            }
        } catch (Throwable t) {
            HerPluginLog.error(lp.manifest.id, "onShutdown", t);
        }
        removeQuickActionsFor(lp.manifest.id);
        HerPluginLog.add(lp.manifest.id, "INFO", HerLang.tr("Модуль остановлен", "Module stopped"));
    }

    private static void rebuildBusSnapshot() {
        List<LoadedPlugin> active = new ArrayList<>();
        synchronized (REGISTRY) {
            for (LoadedPlugin lp : REGISTRY.values()) {
                if (lp.isRunning()) active.add(lp);
            }
        }
        HerPluginBus.updateActiveSnapshot(active);
    }

    public static List<LoadedPlugin> listAll() {
        if (!sBooted && HerTokConfig.getAppContext() != null) {
            boot(HerTokConfig.getAppContext());
        }
        synchronized (REGISTRY) {
            return Collections.unmodifiableList(new ArrayList<>(REGISTRY.values()));
        }
    }

    public static List<LoadedPlugin> listByKind(boolean builtinOnly) {
        List<LoadedPlugin> out = new ArrayList<>();
        for (LoadedPlugin lp : listAll()) {
            boolean isB = lp.manifest.kind == HerPluginManifest.KIND_BUILTIN;
            if (builtinOnly == isB) out.add(lp);
        }
        return out;
    }

    public static int activeCount() {
        int n = 0;
        for (LoadedPlugin lp : listAll()) {
            if (lp.isRunning()) n++;
        }
        return n;
    }

    public static LoadedPlugin findById(String id) {
        if (id == null) return null;
        synchronized (REGISTRY) {
            return REGISTRY.get(id);
        }
    }

    public static void setEnabled(String id, boolean enable) {
        synchronized (REGISTRY) {
            LoadedPlugin lp = REGISTRY.get(id);
            if (lp == null) return;
            lp.enabled = enable;
            saveEnabledPref(id, enable);
            if (enable) {
                startPluginLocked(lp);
            } else {
                lp.faulted = false;
                lp.faultReason = "";
                stopPluginLocked(lp);
            }
            rebuildBusSnapshot();
        }
    }

    public static void disableAllForStockReset() {
        synchronized (REGISTRY) {
            for (LoadedPlugin lp : REGISTRY.values()) {
                if (lp.enabled) {
                    lp.enabled = false;
                    saveEnabledPref(lp.manifest.id, false);
                    stopPluginLocked(lp);
                }
            }
            rebuildBusSnapshot();
        }
    }

    public static boolean uninstall(String id) {
        synchronized (REGISTRY) {
            LoadedPlugin lp = REGISTRY.get(id);
            if (lp == null || lp.manifest.kind == HerPluginManifest.KIND_BUILTIN) return false;
            lp.enabled = false;
            saveEnabledPref(id, false);
            stopPluginLocked(lp);
            REGISTRY.remove(id);
            deleteRecursive(lp.dir);
            deleteRecursive(dexOptDir(id));
            rebuildBusSnapshot();
            HerPluginLog.add(id, "INFO", HerLang.tr("Плагин удалён", "Plugin uninstalled"));
            return true;
        }
    }

    /** Install or update a script module (.htjs) directly from JSON text. */
    public static LoadedPlugin installScript(Context ctx, String rawJson, boolean autoEnable) throws Exception {
        if (!sBooted) boot(ctx);
        HerPluginManifest m = HerPluginManifest.parseJson(rawJson, HerPluginManifest.KIND_SCRIPT);
        HerScriptEngine engine = new HerScriptEngine(rawJson);

        File dir = new File(pluginsRootDir(), m.id);
        deleteRecursive(dir);
        dir.mkdirs();
        File scriptFile = new File(dir, "script.htjs");
        try (FileOutputStream fos = new FileOutputStream(scriptFile)) {
            fos.write(rawJson.getBytes(StandardCharsets.UTF_8));
        }

        synchronized (REGISTRY) {
            LoadedPlugin prev = REGISTRY.get(m.id);
            boolean shouldEnable = autoEnable || (prev != null && prev.enabled);
            if (prev != null && prev.enabled) stopPluginLocked(prev);
            LoadedPlugin lp = new LoadedPlugin(m, dir, null, engine, rawJson);
            lp.enabled = shouldEnable;
            saveEnabledPref(m.id, shouldEnable);
            REGISTRY.put(m.id, lp);
            if (shouldEnable) startPluginLocked(lp);
            rebuildBusSnapshot();
            return lp;
        }
    }

    /** Install or update a compiled DEX plugin (.htp ZIP archive) from raw bytes. */
    public static LoadedPlugin installHtpBytes(Context ctx, byte[] zipBytes) throws Exception {
        if (!sBooted) boot(ctx);
        if (zipBytes == null || zipBytes.length < 32) {
            throw new IllegalArgumentException(HerLang.tr("Файл .htp пуст или повреждён", ".htp file is empty or corrupted"));
        }
        byte[] manifestBytes = null;
        byte[] dexBytes = null;
        byte[] iconBytes = null;

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (name.contains("/") || name.contains("\\") || name.contains("..")) {
                    throw new IllegalArgumentException(HerLang.tr("Запрещённые вложенные пути в архиве: ", "Disallowed nested paths in archive: ") + name);
                }
                if ("plugin.json".equals(name) || "manifest.json".equals(name)) {
                    if (manifestBytes != null) throw new IllegalArgumentException(HerLang.tr("Дублирующийся манифест", "Duplicate manifest"));
                    manifestBytes = readLimited(zis, HerPluginManifest.MAX_MANIFEST_BYTES);
                } else if ("module.dex".equals(name) || "classes.dex".equals(name)) {
                    if (dexBytes != null) throw new IllegalArgumentException(HerLang.tr("Дублирующийся DEX", "Duplicate DEX"));
                    dexBytes = readLimited(zis, HerPluginManifest.MAX_DEX_BYTES);
                } else if ("icon.png".equals(name)) {
                    if (iconBytes != null) throw new IllegalArgumentException(HerLang.tr("Дублирующаяся иконка", "Duplicate icon"));
                    iconBytes = readLimited(zis, HerPluginManifest.MAX_ICON_BYTES);
                } else {
                    throw new IllegalArgumentException(HerLang.tr("Недопустимый файл в .htp: ", "Disallowed file in .htp: ") + name);
                }
            }
        }
        if (manifestBytes == null) throw new IllegalArgumentException(HerLang.tr("В архиве отсутствует plugin.json", "Missing plugin.json in archive"));
        if (dexBytes == null) throw new IllegalArgumentException(HerLang.tr("В архиве отсутствует module.dex", "Missing module.dex in archive"));

        String manifestStr = new String(manifestBytes, StandardCharsets.UTF_8);
        HerPluginManifest m = HerPluginManifest.parseJson(manifestStr, HerPluginManifest.KIND_DEX);

        File dir = new File(pluginsRootDir(), m.id);
        deleteRecursive(dir);
        deleteRecursive(dexOptDir(m.id));
        dir.mkdirs();

        writeBytes(new File(dir, "plugin.json"), manifestBytes);
        File dexFile = new File(dir, "module.dex");
        writeBytes(dexFile, dexBytes);
        try { dexFile.setWritable(false, false); } catch (Throwable ignored) {}
        Bitmap icon = null;
        if (iconBytes != null) {
            writeBytes(new File(dir, "icon.png"), iconBytes);
            icon = BitmapFactory.decodeByteArray(iconBytes, 0, iconBytes.length);
        }

        synchronized (REGISTRY) {
            LoadedPlugin prev = REGISTRY.get(m.id);
            if (prev != null && prev.enabled) stopPluginLocked(prev);
            // Newly installed external DEX plugins arrive switched OFF by default for safety
            LoadedPlugin lp = new LoadedPlugin(m, dir, icon, null, null);
            lp.enabled = false;
            saveEnabledPref(m.id, false);
            REGISTRY.put(m.id, lp);
            rebuildBusSnapshot();
            HerPluginLog.add(m.id, "INFO", HerLang.trFmt("Установлен .htp v%s (выключен до активации)", "Installed .htp v%s (disabled until enabled)", m.version));
            return lp;
        }
    }

    /** Auto-detect format (.htp / .htjs / .htui) from raw bytes and install. Returns human summary. */
    public static String installAutoBytes(Context ctx, byte[] data, String hintName) throws Exception {
        if (data == null || data.length == 0) throw new IllegalArgumentException(HerLang.tr("Пустой файл", "Empty file"));
        boolean isZip = data.length >= 4 && data[0] == 'P' && data[1] == 'K';
        if (isZip) {
            LoadedPlugin lp = installHtpBytes(ctx, data);
            return HerLang.trFmt("Плагин %s v%s установлен (включите в разделе Плагины)", "Plugin %s v%s installed (enable it in Plugins)", lp.manifest.name, lp.manifest.version);
        }
        String text = new String(data, StandardCharsets.UTF_8).trim();
        if (text.startsWith("{")) {
            if ((hintName != null && hintName.toLowerCase().endsWith(".htui"))
                    || text.contains("\"htui\"")) {
                HerStylePackManager.StylePack pack = HerStylePackManager.install(ctx, text);
                HerStylePackManager.applyPack(ctx, pack);
                return HerLang.trFmt("Стиль %s (.htui) установлен и применён", "Style %s (.htui) installed and applied", pack.name);
            }
            LoadedPlugin lp = installScript(ctx, text, true);
            return HerLang.trFmt("Скрипт %s (.htjs) установлен и запущен", "Script %s (.htjs) installed and started", lp.manifest.name);
        }
        throw new IllegalArgumentException(HerLang.tr("Неподдерживаемый формат файла. Поддерживаются .htp, .htjs и .htui", "Unsupported file format. Supported: .htp, .htjs and .htui"));
    }

    public static byte[] readUriBytes(Context ctx, Uri uri, long maxBytes) throws Exception {
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) throw new IllegalArgumentException(HerLang.tr("Не удалось открыть файл", "Failed to open file"));
            return readLimited(is, maxBytes);
        }
    }

    public static List<QuickActionEntry> getQuickActions() {
        return Collections.unmodifiableList(QUICK_ACTIONS);
    }

    private static void removeQuickActionsFor(String moduleId) {
        for (QuickActionEntry e : QUICK_ACTIONS) {
            if (moduleId.equals(e.moduleId)) {
                QUICK_ACTIONS.remove(e);
            }
        }
    }

    private static byte[] readLimited(InputStream is, long limit) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long total = 0;
        int n;
        while ((n = is.read(buf)) > 0) {
            total += n;
            if (total > limit) throw new IllegalArgumentException(HerLang.tr("Превышен лимит размера файла", "File size limit exceeded"));
            baos.write(buf, 0, n);
        }
        return baos.toByteArray();
    }

    private static String readTextFile(File f, long limit) throws Exception {
        if (f.length() > limit) throw new IllegalArgumentException(HerLang.tr("Файл слишком велик", "File is too large"));
        try (FileInputStream fis = new FileInputStream(f)) {
            return new String(readLimited(fis, limit), StandardCharsets.UTF_8);
        }
    }

    private static void writeBytes(File f, byte[] data) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(data);
        }
    }

    private static Bitmap loadIconSafe(File f) {
        if (f == null || !f.isFile() || f.length() > HerPluginManifest.MAX_ICON_BYTES) return null;
        try {
            return BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        try { f.delete(); } catch (Throwable ignored) {}
    }

    // ---- Concrete HerHostApi implementation per loaded module ----

    private static final class HostApiImpl implements HerHostApi {
        private final String moduleId;
        private final File moduleDir;
        private final File dataDir;

        HostApiImpl(String moduleId, File moduleDir, File dataDir) {
            this.moduleId = moduleId;
            this.moduleDir = moduleDir;
            this.dataDir = dataDir;
        }

        @Override public Context appContext() { return sAppContext; }
        @Override public Activity currentActivity() { return HerTokProvider.getTopActivity(); }
        @Override public String moduleId() { return moduleId; }
        @Override public String accountId() { return HerTokConfig.getCurrentUid(); }

        @Override
        public SharedPreferences prefs() {
            return sAppContext.getSharedPreferences("htp_" + moduleId, Context.MODE_PRIVATE);
        }

        @Override
        public SharedPreferences accountPrefs() {
            String uid = accountId();
            String suffix = (uid == null || uid.isEmpty()) ? "guest" : HerPluginManifest.sanitizeId(uid);
            return sAppContext.getSharedPreferences("htp_" + moduleId + "_u_" + suffix, Context.MODE_PRIVATE);
        }

        @Override public File moduleDir() { return moduleDir; }
        @Override public File dataDir() { return dataDir; }

        @Override
        public int themeAccentColor() {
            return HerTokTheme.resolve(sAppContext).primaryAccent;
        }

        @Override
        public void runOnUi(Runnable task) {
            if (task == null) return;
            MAIN.post(() -> {
                try { task.run(); } catch (Throwable t) { HerPluginLog.error(moduleId, "ui", t); }
            });
        }

        @Override
        public void runBackground(String taskName, Runnable task) {
            if (task == null) return;
            POOL.execute(() -> {
                try {
                    task.run();
                } catch (Throwable t) {
                    HerPluginLog.error(moduleId, "bg:" + taskName, t);
                }
            });
        }

        @Override
        public byte[] httpGet(String url) {
            return HerPluginCatalog.httpGetBytes(url, 8 * 1024 * 1024);
        }

        @Override
        public void downloadFile(String url, String subDir, String fileName, DownloadListener listener) {
            runBackground("dl_" + fileName, () -> {
                try {
                    String safeName = sanitizeFilename(fileName);
                    byte[] data = HerPluginCatalog.httpGetBytes(url, 64 * 1024 * 1024);
                    if (data == null || data.length == 0) {
                        notifyDownload(listener, null, false, HerLang.tr("Сервер не вернул файл", "Server returned empty file"));
                        return;
                    }
                    File base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    File targetDir = new File(base, "HerTok/" + sanitizeFilename(subDir));
                    if (!targetDir.exists() && !targetDir.mkdirs()) {
                        targetDir = new File(dataDir, sanitizeFilename(subDir));
                        targetDir.mkdirs();
                    }
                    File out = new File(targetDir, safeName);
                    try (FileOutputStream fos = new FileOutputStream(out)) {
                        fos.write(data);
                    }
                    notifyDownload(listener, out, true, null);
                } catch (Throwable t) {
                    notifyDownload(listener, null, false, t.getMessage());
                }
            });
        }

        private void notifyDownload(DownloadListener l, File f, boolean ok, String err) {
            if (l == null) return;
            runOnUi(() -> l.onComplete(f, ok, err));
        }

        private String sanitizeFilename(String raw) {
            if (raw == null || raw.trim().isEmpty()) return "file.bin";
            String clean = raw.replaceAll("[^a-zA-Z0-9._-]", "_");
            while (clean.startsWith(".")) clean = clean.substring(1);
            if (clean.isEmpty()) clean = "file.bin";
            return clean.length() > 80 ? clean.substring(0, 80) : clean;
        }

        @Override
        public void showSheet(String title, String message) {
            runOnUi(() -> {
                Activity act = currentActivity();
                if (act == null || act.isFinishing()) {
                    Toast.makeText(sAppContext, title + ": " + message, Toast.LENGTH_LONG).show();
                    return;
                }
                HerMaxSheet.showMessageDialog(
                        act, HerTokTheme.resolve(act), title, message, HerLang.tr("Понятно", "Got it"), null, null, null);
            });
        }

        @Override
        public void showToast(String text) {
            runOnUi(() -> Toast.makeText(sAppContext, text, Toast.LENGTH_SHORT).show());
        }

        @Override
        public void showProgress(String jobId, String label, int percent) {
            runOnUi(() -> HerMaxSheet.showFloatingBanner(
                    sAppContext, label, moduleId, HerVectorIcons.ICON_DOWNLOAD, percent));
        }

        @Override
        public void hideProgress(String jobId) {
            runOnUi(() -> HerMaxSheet.showFloatingBanner(
                    sAppContext, HerLang.tr("Готово", "Done"), moduleId, HerVectorIcons.ICON_CHECK, 100));
        }

        @Override
        public void copyText(String value) {
            runOnUi(() -> {
                try {
                    ClipboardManager cm = (ClipboardManager) sAppContext.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("HerTok", value != null ? value : ""));
                } catch (Throwable ignored) {
                }
            });
        }

        @Override
        public void registerQuickAction(String actionId, String title, String subtitle, Runnable action) {
            unregisterQuickAction(actionId);
            QUICK_ACTIONS.add(new QuickActionEntry(moduleId, actionId, title, subtitle, action));
        }

        @Override
        public void unregisterQuickAction(String actionId) {
            for (QuickActionEntry e : QUICK_ACTIONS) {
                if (moduleId.equals(e.moduleId) && actionId.equals(e.actionId)) {
                    QUICK_ACTIONS.remove(e);
                }
            }
        }

        @Override
        public void log(String level, String message) {
            HerPluginLog.add(moduleId, level, message);
        }
    }
}
