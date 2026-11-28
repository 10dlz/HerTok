/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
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

/**
 * Native Compose Settings List Integration (LX/0MUp; & LX/1Htf;) for TikTok 47.2.41
 * with crash-safe circuit breaker fallback to HerTokEntryRow (All Rights Reserved, @dlz10.xyz).
 */
public final class HerSettingsCell {
    private static final String ROWS_CLS = "X.0MUp";
    private static final String STATE_CLS = "X.0MUl";
    private static final String METHOD_COPY = "hertok";
    private static final String PREF_TRIED = "settings_cell_tried_v3";

    private static volatile Object sRowState;
    private static volatile Method sRowMethod;
    private static volatile Object sKotlinUnit;
    private static volatile boolean sBroken;
    private static volatile boolean sDrawn;
    private static volatile boolean sCounted;

    private HerSettingsCell() {}

    public static boolean isNativeRowDrawn() {
        return sDrawn;
    }

    public static void newScreen() {
        sDrawn = false;
    }

    public static String title() {
        return HerTokTheme.isRussian() ? "HerTok Studio" : "HerTok Studio";
    }

    public static boolean draw(boolean first, Object composer) {
        if (sBroken || composer == null || !HerTokConfig.isStudioRowEnabled()) return first;
        try {
            if (!sCounted) {
                sCounted = true;
                if (!mayTryNativeCell()) {
                    sBroken = true;
                    return first;
                }
            }
            Object state = resolveState();
            Method method = resolveRowMethod();
            method.invoke(null, state, first, false, composer, 0);
            sDrawn = true;
            return false;
        } catch (InvocationTargetException inner) {
            throw new RuntimeException(inner.getCause());
        } catch (Throwable ignored) {
            sBroken = true;
            return first;
        }
    }

    public static Object again(final Object state, final boolean first, final boolean last, final int changed) {
        try {
            Class<?> fn2 = Class.forName("kotlin.jvm.functions.Function2");
            return Proxy.newProxyInstance(fn2.getClassLoader(), new Class<?>[]{fn2}, (proxy, m, args) -> {
                String name = m.getName();
                if ("invoke".equals(name) && args != null && args.length == 2) {
                    try {
                        resolveRowMethod().invoke(null, state, first, last, args[0], changed | 1);
                    } catch (InvocationTargetException inner) {
                        throw inner.getCause();
                    }
                    return resolveKotlinUnit();
                }
                return handleObjectMethod(proxy, name, args);
            });
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object handleObjectMethod(Object proxy, String name, Object[] args) {
        if ("hashCode".equals(name)) return System.identityHashCode(proxy);
        if ("equals".equals(name)) return args != null && args.length == 1 && proxy == args[0];
        if ("toString".equals(name)) return "HerTokComposeRow";
        return null;
    }

    private static Method resolveRowMethod() throws Exception {
        Method cached = sRowMethod;
        if (cached != null) return cached;
        for (Method m : Class.forName(ROWS_CLS).getDeclaredMethods()) {
            if (METHOD_COPY.equals(m.getName()) && Modifier.isStatic(m.getModifiers())) {
                m.setAccessible(true);
                sRowMethod = m;
                return m;
            }
        }
        throw new NoSuchMethodException("HerTok compose copy absent");
    }

    private static Object resolveState() throws Exception {
        Object cached = sRowState;
        if (cached != null) return cached;
        Class<?> stateCls = Class.forName(STATE_CLS);
        Object instance = null;
        for (Constructor<?> ctor : stateCls.getDeclaredConstructors()) {
            if (ctor.getParameterTypes().length != 3) continue;
            ctor.setAccessible(true);
            instance = ctor.newInstance(null, null, null);
            break;
        }
        if (instance == null) throw new NoSuchMethodException("State constructor mismatch");

        Class<?> fn1 = Class.forName("kotlin.jvm.functions.Function1");
        Class<?> fn2 = Class.forName("kotlin.jvm.functions.Function2");
        Object clickProxy = Proxy.newProxyInstance(fn1.getClassLoader(), new Class<?>[]{fn1, fn2}, (p, m, args) -> {
            String name = m.getName();
            if ("invoke".equals(name)) {
                openStudioFromArgs(args);
                return resolveKotlinUnit();
            }
            return handleObjectMethod(p, name, args);
        });

        int assigned = 0;
        for (Field f : stateCls.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            if (f.getType() != fn1 && f.getType() != fn2) continue;
            f.setAccessible(true);
            f.set(instance, clickProxy);
            assigned++;
        }
        if (assigned == 0) throw new NoSuchFieldException("No click lambda field on row state");
        sRowState = instance;
        return instance;
    }

    private static void openStudioFromArgs(Object[] args) {
        try {
            Context from = HerTokProvider.getTopActivity();
            if (from == null && args != null) {
                for (Object arg : args) {
                    if (arg instanceof Context) {
                        from = (Context) arg;
                        break;
                    }
                    if (arg == null) continue;
                    for (Field f : arg.getClass().getDeclaredFields()) {
                        if (!Context.class.isAssignableFrom(f.getType())) continue;
                        f.setAccessible(true);
                        Object v = f.get(arg);
                        if (v instanceof Context) {
                            from = (Context) v;
                            break;
                        }
                    }
                    if (from != null) break;
                }
            }
            if (from == null) from = HerTokConfig.getAppContext();
            if (from == null) return;
            Intent intent = new Intent(from, HerTokStudioActivity.class);
            if (!(from instanceof Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            from.startActivity(intent);
        } catch (Throwable ignored) {
        }
    }

    private static Object resolveKotlinUnit() throws Exception {
        Object cached = sKotlinUnit;
        if (cached != null) return cached;
        Class<?> unitCls = Class.forName("kotlin.Unit");
        for (Field f : unitCls.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || f.getType() != unitCls) continue;
            f.setAccessible(true);
            Object v = f.get(null);
            if (v != null) {
                sKotlinUnit = v;
                return v;
            }
        }
        throw new NoSuchFieldException("kotlin.Unit.INSTANCE missing");
    }

    private static boolean mayTryNativeCell() {
        Context ctx = HerTokConfig.getAppContext();
        if (ctx == null) return false;
        final SharedPreferences prefs = ctx.getSharedPreferences("hertok_clean_prefs", Context.MODE_PRIVATE);
        int tries = prefs.getInt(PREF_TRIED, 0);
        if (tries >= 2) return false;
        prefs.edit().putInt(PREF_TRIED, tries + 1).commit();
        new Handler(Looper.getMainLooper()).postDelayed(() -> prefs.edit().remove(PREF_TRIED).apply(), 1500L);
        return true;
    }
}
