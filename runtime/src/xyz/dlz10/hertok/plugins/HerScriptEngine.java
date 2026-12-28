/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.Window;
import android.view.WindowManager;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import xyz.dlz10.hertok.HerLang;
import xyz.dlz10.hertok.api.HerHostApi;
import xyz.dlz10.hertok.api.HerModule;
import xyz.dlz10.hertok.api.HerSettingSpec;

/**
 * Clean-room declarative script engine for .htjs modules editable directly on device.
 * Supports A/B flag overrides, region overrides, feed keyword filtering, text replacements,
 * color remaps, window FLAG_SECURE clearing, custom Studio settings, and interactive actions
 * (dialog, toast, copy, open_url, http_get, log) with zero external compiler required.
 */
public final class HerScriptEngine extends HerModule {
    private final String rawJson;
    private final Map<String, Object> flagOverrides = new HashMap<>();
    private final Map<String, String> regionOverrides = new HashMap<>();
    private final List<String[]> textReplacements = new ArrayList<>();
    private final List<int[]> colorRemaps = new ArrayList<>();
    private final List<String> feedBlockedWords = new ArrayList<>();
    private final List<ScriptAction> actions = new ArrayList<>();
    private final List<HerSettingSpec> settings = new ArrayList<>();
    private boolean clearSecureFlag = false;
    private String onStartToast = "";
    private String onStartLog = "";

    private static final class ScriptAction {
        final String id;
        final String title;
        final String subtitle;
        final String type;
        final String value;
        final String titleArg;

        ScriptAction(String id, String title, String subtitle, String type, String value, String titleArg) {
            this.id = id;
            this.title = title;
            this.subtitle = subtitle;
            this.type = type;
            this.value = value;
            this.titleArg = titleArg;
        }
    }

    public HerScriptEngine(String rawJson) throws IllegalArgumentException {
        this.rawJson = rawJson != null ? rawJson : "{}";
        parseDefinition(this.rawJson);
    }

    public String getRawJson() {
        return rawJson;
    }

    private void parseDefinition(String json) throws IllegalArgumentException {
        try {
            JSONObject root = new JSONObject(json);

            // 1. Optional rules object
            JSONObject rules = root.optJSONObject("rules");
            if (rules != null) {
                clearSecureFlag = rules.optBoolean("allow_screenshots", false);
                onStartToast = rules.optString("on_start_toast", "").trim();
                onStartLog = rules.optString("on_start_log", "").trim();

                JSONObject flags = rules.optJSONObject("flags");
                if (flags != null) {
                    Iterator<String> it = flags.keys();
                    while (it.hasNext()) {
                        String k = it.next();
                        Object v = flags.opt(k);
                        if (v != null && v != JSONObject.NULL) {
                            flagOverrides.put(k, v);
                        }
                    }
                }

                JSONObject reg = rules.optJSONObject("region");
                if (reg != null) {
                    Iterator<String> it = reg.keys();
                    while (it.hasNext()) {
                        String k = it.next();
                        String v = reg.optString(k, "").trim();
                        if (!v.isEmpty()) regionOverrides.put(k, v);
                    }
                }

                JSONArray txtArr = rules.optJSONArray("text_replace");
                if (txtArr != null) {
                    for (int i = 0; i < txtArr.length(); i++) {
                        JSONObject item = txtArr.optJSONObject(i);
                        if (item == null) continue;
                        String from = item.optString("from", "");
                        String to = item.optString("to", "");
                        if (!from.isEmpty()) textReplacements.add(new String[]{from, to});
                    }
                }

                JSONArray colArr = rules.optJSONArray("color_remap");
                if (colArr != null) {
                    for (int i = 0; i < colArr.length(); i++) {
                        JSONObject item = colArr.optJSONObject(i);
                        if (item == null) continue;
                        try {
                            int from = Color.parseColor(item.optString("from", ""));
                            int to = Color.parseColor(item.optString("to", ""));
                            colorRemaps.add(new int[]{from, to});
                        } catch (Throwable ignored) {
                        }
                    }
                }

                JSONArray kwArr = rules.optJSONArray("block_feed_words");
                if (kwArr != null) {
                    for (int i = 0; i < kwArr.length(); i++) {
                        String w = kwArr.optString(i, "").trim().toLowerCase(Locale.ROOT);
                        if (!w.isEmpty()) feedBlockedWords.add(w);
                    }
                }
            }

            // 2. Interactive action buttons
            JSONArray actArr = root.optJSONArray("actions");
            if (actArr != null) {
                for (int i = 0; i < actArr.length(); i++) {
                    JSONObject a = actArr.optJSONObject(i);
                    if (a == null) continue;
                    String title = a.optString("title", HerLang.tr("Действие ", "Action ") + (i + 1)).trim();
                    String sub = a.optString("subtitle", "").trim();
                    String type = a.optString("type", "dialog").trim().toLowerCase(Locale.US);
                    String val = a.optString("value", "");
                    String heading = a.optString("heading", title);
                    String aid = a.optString("id", "act_" + i);
                    actions.add(new ScriptAction(aid, title, sub, type, val, heading));
                }
            }

            // 3. Optional user settings schema
            JSONArray setArr = root.optJSONArray("settings");
            if (setArr != null) {
                for (int i = 0; i < setArr.length(); i++) {
                    JSONObject s = setArr.optJSONObject(i);
                    if (s == null) continue;
                    String stype = s.optString("type", "toggle").toLowerCase(Locale.US);
                    String key = s.optString("key", "opt_" + i);
                    String title = s.optString("title", key);
                    String sub = s.optString("subtitle", "");
                    if ("toggle".equals(stype)) {
                        settings.add(HerSettingSpec.toggle(key, title, sub, s.optBoolean("default", false)));
                    } else if ("slider".equals(stype)) {
                        settings.add(HerSettingSpec.slider(
                                key, title, sub,
                                s.optInt("min", 0), s.optInt("max", 100),
                                s.optInt("step", 1), s.optInt("default", 50),
                                s.optString("unit", "")));
                    } else if ("text".equals(stype)) {
                        settings.add(HerSettingSpec.text(key, title, sub, s.optString("default", "")));
                    }
                }
            }
        } catch (Throwable t) {
            throw new IllegalArgumentException(HerLang.tr("Неверный формат .htjs: ", "Invalid .htjs format: ") + t.getMessage());
        }
    }

    @Override
    public void onBoot(HerHostApi api) {
        if (!onStartLog.isEmpty()) api.log("INFO", onStartLog);
        if (!onStartToast.isEmpty()) api.showToast(onStartToast);
        for (final ScriptAction a : actions) {
            api.registerQuickAction(a.id, a.title, a.subtitle, () -> executeAction(a));
        }
    }

    @Override
    public void onShutdown() {
        HerHostApi api = host();
        if (api != null) {
            for (ScriptAction a : actions) {
                api.unregisterQuickAction(a.id);
            }
        }
    }

    @Override
    public void onActivityResumed(Activity activity, String screenName) {
        if (clearSecureFlag && activity != null) {
            try {
                Window w = activity.getWindow();
                if (w != null) w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public Object onFlagResolve(String key) {
        return flagOverrides.isEmpty() ? null : flagOverrides.get(key);
    }

    @Override
    public String onRegionQuery(String key, String currentValue) {
        if (regionOverrides.isEmpty()) return currentValue;
        String ov = regionOverrides.get(key);
        return (ov != null && !ov.isEmpty()) ? ov : currentValue;
    }

    @Override
    public int onColorRemap(int argb) {
        if (colorRemaps.isEmpty()) return argb;
        int rgb = argb & 0x00FFFFFF;
        for (int i = 0; i < colorRemaps.size(); i++) {
            int[] pair = colorRemaps.get(i);
            if ((pair[0] & 0x00FFFFFF) == rgb) {
                return (argb & 0xFF000000) | (pair[1] & 0x00FFFFFF);
            }
        }
        return argb;
    }

    @Override
    public CharSequence onTextFormat(CharSequence text) {
        if (text == null || textReplacements.isEmpty()) return text;
        String s = text.toString();
        String modified = s;
        for (int i = 0; i < textReplacements.size(); i++) {
            String[] pair = textReplacements.get(i);
            if (modified.contains(pair[0])) {
                modified = modified.replace(pair[0], pair[1]);
            }
        }
        return modified.equals(s) ? text : modified;
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public List onFeedPage(List items) {
        if (items == null || items.isEmpty() || feedBlockedWords.isEmpty()) return items;
        List out = null;
        for (int i = 0; i < items.size(); i++) {
            Object item = items.get(i);
            if (item == null) continue;
            String desc = extractDescSafe(item).toLowerCase(Locale.ROOT);
            boolean block = false;
            for (int k = 0; k < feedBlockedWords.size(); k++) {
                if (desc.contains(feedBlockedWords.get(k))) {
                    block = true;
                    break;
                }
            }
            if (block) {
                if (out == null) {
                    out = new ArrayList(items.subList(0, i));
                }
            } else if (out != null) {
                out.add(item);
            }
        }
        return out != null ? out : items;
    }

    private static String extractDescSafe(Object aweme) {
        try {
            Object v = aweme.getClass().getMethod("getDesc").invoke(aweme);
            return v != null ? String.valueOf(v) : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    @Override
    public List<HerSettingSpec> describeSettings() {
        List<HerSettingSpec> list = new ArrayList<>(settings);
        if (!actions.isEmpty()) {
            list.add(HerSettingSpec.header(HerLang.tr("Действия скрипта", "Script actions")));
            for (final ScriptAction a : actions) {
                list.add(HerSettingSpec.action(a.id, a.title, a.subtitle, () -> executeAction(a)));
            }
        }
        return list;
    }

    private void executeAction(final ScriptAction a) {
        final HerHostApi api = host();
        if (api == null) return;
        if ("toast".equals(a.type)) {
            api.showToast(a.value);
        } else if ("copy".equals(a.type)) {
            api.copyText(a.value);
            api.showToast(HerLang.tr("Скопировано в буфер обмена", "Copied to clipboard"));
        } else if ("log".equals(a.type)) {
            api.log("INFO", a.value);
            api.showToast(HerLang.tr("Записано в журнал плагинов", "Written to plugin logs"));
        } else if ("open_url".equals(a.type)) {
            api.runOnUi(() -> {
                try {
                    Activity act = api.currentActivity();
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(a.value));
                    if (act != null) {
                        act.startActivity(i);
                    } else {
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        api.appContext().startActivity(i);
                    }
                } catch (Throwable t) {
                    api.log("ERR", "open_url: " + t.getMessage());
                }
            });
        } else if ("http_get".equals(a.type)) {
            api.showToast(HerLang.tr("Запрос...", "Requesting..."));
            api.runBackground("script_http_" + a.id, () -> {
                byte[] data = api.httpGet(a.value);
                if (data == null) {
                    api.showSheet(a.titleArg, HerLang.tr("Не удалось получить ответ от сервера.", "Failed to receive response from server."));
                } else {
                    String preview = new String(data, StandardCharsets.UTF_8);
                    if (preview.length() > 1400) preview = preview.substring(0, 1400) + "...";
                    api.showSheet(a.titleArg, preview);
                }
            });
        } else {
            api.showSheet(a.titleArg, a.value);
        }
    }

    public static String sampleTemplate(String id, String name) {
        return "{\n"
                + "  \"id\": \"" + id + "\",\n"
                + "  \"name\": \"" + name + "\",\n"
                + "  \"version\": \"1.0.0\",\n"
                + "  \"author\": \"HerTok User\",\n"
                + "  \"category\": \"script\",\n"
                + "  \"description\": \"" + HerLang.tr("Пользовательский скрипт-модуль HerTok (.htjs)", "Custom HerTok script module (.htjs)") + "\",\n"
                + "  \"rules\": {\n"
                + "    \"allow_screenshots\": false,\n"
                + "    \"on_start_log\": \"" + HerLang.tr("Скрипт запущен", "Script started") + "\",\n"
                + "    \"flags\": {},\n"
                + "    \"block_feed_words\": [],\n"
                + "    \"text_replace\": []\n"
                + "  },\n"
                + "  \"actions\": [\n"
                + "    {\n"
                + "      \"id\": \"ping\",\n"
                + "      \"title\": \"" + HerLang.tr("Проверить скрипт", "Test script") + "\",\n"
                + "      \"subtitle\": \"" + HerLang.tr("Показать окно подтверждения", "Show confirmation dialog") + "\",\n"
                + "      \"type\": \"dialog\",\n"
                + "      \"value\": \"" + HerLang.tr("Скрипт HerTok работает прямо на телефоне без пересборки APK.", "HerTok script runs directly on device without rebuilding the APK.") + "\"\n"
                + "    }\n"
                + "  ]\n"
                + "}\n";
    }
}
