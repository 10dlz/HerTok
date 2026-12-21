/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok SDK Example.
 */
package xyz.dlz10.example;

import android.app.Activity;
import java.util.Arrays;
import java.util.List;
import xyz.dlz10.hertok.api.HerHostApi;
import xyz.dlz10.hertok.api.HerModule;
import xyz.dlz10.hertok.api.HerSettingSpec;

public final class HelloPlugin extends HerModule {
    @Override
    public void onBoot(HerHostApi api) {
        String greeting = api.prefs().getString("greeting", "HerTok Plugin Platform v1 активна!");
        api.log("INFO", "HelloPlugin запущен: " + greeting);
        api.registerQuickAction(
                "hello_ping",
                "Привет от HelloPlugin",
                "Пример действия из внешнего .htp плагина",
                () -> api.showSheet("Hello HerTok (.htp)", api.prefs().getString("greeting", greeting)));
    }

    @Override
    public void onActivityResumed(Activity activity, String screenName) {
        if (host() != null && host().prefs().getBoolean("log_screens", false)) {
            host().log("INFO", "Экран: " + screenName);
        }
    }

    @Override
    public List<HerSettingSpec> describeSettings() {
        return Arrays.asList(
                HerSettingSpec.text("greeting", "Текст приветствия", "Отображается в окне быстрого действия", "HerTok Plugin Platform v1 активна!"),
                HerSettingSpec.toggle("log_screens", "Писать имена экранов в журнал", "Диагностика переходов Activity", false));
    }
}
