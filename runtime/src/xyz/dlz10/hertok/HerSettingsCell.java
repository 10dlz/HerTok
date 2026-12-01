/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Интеграция нативной строки HerTok Studio в экран настроек TikTok Compose (`X.0MUp;`).
 * Содержит независимый мост создания Compose-состояния и автоматический предохранитель
 * с откатом к накладному пункту HerTokEntryRow при сбое.
 */
public final class HerSettingsCell {
    private static final String COMPOSE_ROWS_CLASS = "X.0MUp";
    private static final String COMPOSE_STATE_CLASS = "X.0MUl";
    private static final String HOOKED_METHOD_NAME = "hertok";
    private static final String GUARD_PREF_KEY = "compose_cell_guard_v1";

    private static final AtomicBoolean sRowRendered = new AtomicBoolean(false);
    private static final AtomicBoolean sCircuitOpen = new AtomicBoolean(false);
    private static final AtomicBoolean sGuardChecked = new AtomicBoolean(false);
    private static volatile ComposeBridge sBridge;

    private HerSettingsCell() {}

    public static boolean isNativeRowDrawn() {
        return sRowRendered.get();
    }

    public static void newScreen() {
        sRowRendered.set(false);
    }

    public static String title() {
        return "HerTok Studio";
    }

    public static boolean draw(boolean isFirstRow, Object composer) {
        if (composer == null || sCircuitOpen.get() || !HerTokConfig.isStudioRowEnabled()) {
            return isFirstRow;
        }
        if (sGuardChecked.compareAndSet(false, true) && !consumeBootAllowance()) {
            sCircuitOpen.set(true);
            return isFirstRow;
        }
        try {
            ComposeBridge bridge = ensureBridge();
            bridge.renderRow(isFirstRow, false, composer, 0);
            sRowRendered.set(true);
            return false;
        } catch (InvocationTargetException ite) {
            throw new RuntimeException(ite.getCause());
        } catch (Throwable ignored) {
            sCircuitOpen.set(true);
            return isFirstRow;
        }
    }

    public static Object again(Object stateObj, boolean first, boolean last, int flags) {
        try {
            Class<?> fn2Class = Class.forName("kotlin.jvm.functions.Function2");
            final Object unitObj = kotlinUnitInstance();
            return Proxy.newProxyInstance(
                    fn2Class.getClassLoader(),
                    new Class<?>[]{fn2Class},
                    (proxy, method, args) -> {
                        String mName = method.getName();
                        if ("invoke".equals(mName) && args != null && args.length >= 1) {
                            try {
                                ensureBridge().renderWithState(stateObj, first, last, args[0], flags | 1);
                            } catch (InvocationTargetException ite) {
                                throw ite.getCause();
                            }
                            return unitObj;
                        }
                        if ("hashCode".equals(mName)) return System.identityHashCode(proxy);
                        if ("equals".equals(mName)) return args != null && args.length == 1 && proxy == args[0];
                        return "HerTokComposeLambda";
                    });
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static synchronized ComposeBridge ensureBridge() throws Exception {
        if (sBridge != null) return sBridge;

        // Locate static injected method `X.0MUp.hertok`
        Method rowMethod = null;
        for (Method m : Class.forName(COMPOSE_ROWS_CLASS).getDeclaredMethods()) {
            if (HOOKED_METHOD_NAME.equals(m.getName()) && Modifier.isStatic(m.getModifiers())) {
                m.setAccessible(true);
                rowMethod = m;
                break;
            }
        }
        if (rowMethod == null) throw new NoSuchMethodException(HOOKED_METHOD_NAME);

        // Allocate `X.0MUl` state container via 3-arg constructor and wire Kotlin click proxy
        Class<?> stateClass = Class.forName(COMPOSE_STATE_CLASS);
        Object stateBean = null;
        for (Constructor<?> ctor : stateClass.getDeclaredConstructors()) {
            if (ctor.getParameterTypes().length == 3) {
                ctor.setAccessible(true);
                stateBean = ctor.newInstance(null, null, null);
                break;
            }
        }
        if (stateBean == null) throw new IllegalStateException("Compose state constructor missing");

        Class<?> fn1Class = Class.forName("kotlin.jvm.functions.Function1");
        Class<?> fn2Class = Class.forName("kotlin.jvm.functions.Function2");
        final Object unitObj = kotlinUnitInstance();
        Object clickHandler = Proxy.newProxyInstance(
                fn1Class.getClassLoader(),
                new Class<?>[]{fn1Class, fn2Class},
                (proxy, method, args) -> {
                    String mName = method.getName();
                    if ("invoke".equals(mName)) {
                        launchStudioActivity(args);
                        return unitObj;
                    }
                    if ("hashCode".equals(mName)) return System.identityHashCode(proxy);
                    if ("equals".equals(mName)) return args != null && args.length == 1 && proxy == args[0];
                    return "HerTokClickProxy";
                });

        int wiredFields = 0;
        for (Field f : stateClass.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) && (f.getType() == fn1Class || f.getType() == fn2Class)) {
                f.setAccessible(true);
                f.set(stateBean, clickHandler);
                wiredFields++;
            }
        }
        if (wiredFields == 0) throw new IllegalStateException("Click field absent");

        sBridge = new ComposeBridge(rowMethod, stateBean);
        return sBridge;
    }

    private static final class ComposeBridge {
        private final Method composeMethod;
        private final Object defaultState;

        ComposeBridge(Method composeMethod, Object defaultState) {
            this.composeMethod = composeMethod;
            this.defaultState = defaultState;
        }

        void renderRow(boolean first, boolean last, Object composer, int flags) throws Exception {
            composeMethod.invoke(null, defaultState, first, last, composer, flags);
        }

        void renderWithState(Object state, boolean first, boolean last, Object composer, int flags) throws Exception {
            composeMethod.invoke(null, state != null ? state : defaultState, first, last, composer, flags);
        }
    }

    private static void launchStudioActivity(Object[] callbackArgs) {
        try {
            Context ctx = HerTokProvider.getTopActivity();
            if (ctx == null && callbackArgs != null) {
                for (Object arg : callbackArgs) {
                    if (arg instanceof Context) {
                        ctx = (Context) arg;
                        break;
                    }
                }
            }
            if (ctx == null) ctx = HerTokConfig.getAppContext();
            if (ctx == null) return;
            Intent intent = new Intent(ctx, HerTokStudioActivity.class);
            if (!(ctx instanceof Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
        } catch (Throwable ignored) {
        }
    }

    private static Object kotlinUnitInstance() throws Exception {
        Class<?> cls = Class.forName("kotlin.Unit");
        Field instanceField = cls.getDeclaredField("INSTANCE");
        instanceField.setAccessible(true);
        return instanceField.get(null);
    }

    private static boolean consumeBootAllowance() {
        Context ctx = HerTokConfig.getAppContext();
        if (ctx == null) return false;
        SharedPreferences prefs = ctx.getSharedPreferences("hertok_clean_prefs", Context.MODE_PRIVATE);
        int failCount = prefs.getInt(GUARD_PREF_KEY, 0);
        if (failCount >= 2) return false;
        prefs.edit().putInt(GUARD_PREF_KEY, failCount + 1).commit();
        new Handler(Looper.getMainLooper()).postDelayed(
                () -> prefs.edit().remove(GUARD_PREF_KEY).apply(), 1500L);
        return true;
    }
}
