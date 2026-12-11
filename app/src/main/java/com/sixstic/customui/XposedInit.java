package com.sixstic.customui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.ViewGroup;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class XposedInit implements IXposedHookLoadPackage {

    public static final String MODULE_PACKAGE = "com.sixstic.customui";
    public static final String SYSTEMUI_PACKAGE = "com.android.systemui";

    public static volatile boolean legacyStatusBar = false;
    public static volatile boolean hideBottomLock = false;
    public static volatile boolean syncDateEnabled = true;
    public static volatile int clockAlign = 0;

    public static volatile boolean iosDockEnabled = false;
    public static volatile int dockColorMode = 1; // 0 - Default, 1 - Monet, 2 - Custom
    public static volatile String dockCustomColor = "#202124";
    public static volatile int dockAlpha = 45; // 0..100%
    public static volatile int dockRadius = 28; // dp
    public static volatile int dockPaddingV = 10; // dp
    public static volatile int dockOffsetH = 0; // dp

    private static XSharedPreferences xPrefs;
    private static volatile boolean receiverRegistered = false;

    public static void reloadXPrefs() {
        try {
            if (xPrefs == null) {
                xPrefs = new XSharedPreferences(MODULE_PACKAGE, Prefs.PREFS_NAME);
            }
            xPrefs.reload();
            legacyStatusBar = xPrefs.getBoolean(Prefs.KEY_SB_IOS8_STYLE, legacyStatusBar);
            hideBottomLock = xPrefs.getBoolean(Prefs.KEY_LS_HIDE_LOCK, hideBottomLock);
            syncDateEnabled = xPrefs.getBoolean(Prefs.KEY_LS_SYNC_DATE, syncDateEnabled);
            clockAlign = xPrefs.getInt(Prefs.KEY_LS_CLOCK_ALIGN, clockAlign);

            iosDockEnabled = xPrefs.getBoolean(Prefs.KEY_DOCK_IOS16, iosDockEnabled);
            dockColorMode = xPrefs.getInt(Prefs.KEY_DOCK_COLOR_MODE, dockColorMode);
            String savedHex = xPrefs.getString(Prefs.KEY_DOCK_CUSTOM_COLOR, dockCustomColor);
            if (savedHex != null && !savedHex.isEmpty()) dockCustomColor = savedHex;
            dockAlpha = xPrefs.getInt(Prefs.KEY_DOCK_ALPHA, dockAlpha);
            dockRadius = xPrefs.getInt(Prefs.KEY_DOCK_RADIUS, dockRadius);
            dockPaddingV = xPrefs.getInt(Prefs.KEY_DOCK_PADDING_V, dockPaddingV);
            dockOffsetH = xPrefs.getInt(Prefs.KEY_DOCK_OFFSET_H, dockOffsetH);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (SYSTEMUI_PACKAGE.equals(lpparam.packageName)) {
            reloadXPrefs();
            hookApplicationCreate(lpparam);
            UiHooks.initLegacyStatusBarHooks(lpparam.classLoader);
            return;
        }

        if (lpparam.packageName != null && (lpparam.packageName.contains("launcher") || lpparam.packageName.contains("trebuchet"))) {
            reloadXPrefs();
            hookLauncherWindowAttach(lpparam.classLoader);
        }
    }

    private void hookApplicationCreate(final XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            Class<?> appClass = XposedHelpers.findClass("android.app.Application", lpparam.classLoader);
            XposedBridge.hookAllMethods(appClass, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Context ctx = (Context) param.thisObject;
                    if (ctx != null && SYSTEMUI_PACKAGE.equals(ctx.getPackageName())) {
                        loadPrefsFromContext(ctx);
                        registerSettingsReceiver(ctx);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BetterLineage: hookApplicationCreate error: " + t);
        }
    }

    private void hookLauncherWindowAttach(ClassLoader cl) {
        try {
            Class<?> viewGroupCls = XposedHelpers.findClass("android.view.ViewGroup", cl);
            XposedBridge.hookAllMethods(viewGroupCls, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    ViewGroup vg = (ViewGroup) param.thisObject;
                    if (vg.getParent() == null && vg.getContext() != null) {
                        loadPrefsFromContext(vg.getContext());
                        registerSettingsReceiver(vg.getContext());
                        UiHooks.attachLauncherDockSync(vg);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BetterLineage: hookLauncherWindowAttach error: " + t);
        }
    }

    public static void ensureReceiverAndPrefs(Context ctx) {
        if (ctx == null) return;
        loadPrefsFromContext(ctx);
        registerSettingsReceiver(ctx);
    }

    private static void registerSettingsReceiver(final Context ctx) {
        if (receiverRegistered || ctx == null) return;
        try {
            Context appCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            IntentFilter filter = new IntentFilter(Prefs.ACTION_SETTINGS_CHANGED);
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent != null) {
                        applyIntentExtras(intent);
                    }
                    loadPrefsFromContext(appCtx);
                    UiHooks.onSettingsUpdated();
                }
            };
            if (Build.VERSION.SDK_INT >= 33) {
                appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                appCtx.registerReceiver(receiver, filter);
            }
            receiverRegistered = true;
        } catch (Throwable t) {
            XposedBridge.log("BetterLineage: registerSettingsReceiver error: " + t);
        }
    }

    private static void applyIntentExtras(Intent intent) {
        if (intent.hasExtra(Prefs.KEY_SB_IOS8_STYLE)) {
            legacyStatusBar = intent.getBooleanExtra(Prefs.KEY_SB_IOS8_STYLE, legacyStatusBar);
        }
        if (intent.hasExtra(Prefs.KEY_LS_HIDE_LOCK)) {
            hideBottomLock = intent.getBooleanExtra(Prefs.KEY_LS_HIDE_LOCK, hideBottomLock);
        }
        if (intent.hasExtra(Prefs.KEY_LS_SYNC_DATE)) {
            syncDateEnabled = intent.getBooleanExtra(Prefs.KEY_LS_SYNC_DATE, syncDateEnabled);
        }
        if (intent.hasExtra(Prefs.KEY_LS_CLOCK_ALIGN)) {
            clockAlign = intent.getIntExtra(Prefs.KEY_LS_CLOCK_ALIGN, clockAlign);
        }
        if (intent.hasExtra(Prefs.KEY_DOCK_IOS16)) {
            iosDockEnabled = intent.getBooleanExtra(Prefs.KEY_DOCK_IOS16, iosDockEnabled);
        }
        if (intent.hasExtra(Prefs.KEY_DOCK_COLOR_MODE)) {
            dockColorMode = intent.getIntExtra(Prefs.KEY_DOCK_COLOR_MODE, dockColorMode);
        }
        if (intent.hasExtra(Prefs.KEY_DOCK_CUSTOM_COLOR)) {
            String hex = intent.getStringExtra(Prefs.KEY_DOCK_CUSTOM_COLOR);
            if (hex != null && !hex.isEmpty()) dockCustomColor = hex;
        }
        if (intent.hasExtra(Prefs.KEY_DOCK_ALPHA)) {
            dockAlpha = intent.getIntExtra(Prefs.KEY_DOCK_ALPHA, dockAlpha);
        }
        if (intent.hasExtra(Prefs.KEY_DOCK_RADIUS)) {
            dockRadius = intent.getIntExtra(Prefs.KEY_DOCK_RADIUS, dockRadius);
        }
        if (intent.hasExtra(Prefs.KEY_DOCK_PADDING_V)) {
            dockPaddingV = intent.getIntExtra(Prefs.KEY_DOCK_PADDING_V, dockPaddingV);
        }
        if (intent.hasExtra(Prefs.KEY_DOCK_OFFSET_H)) {
            dockOffsetH = intent.getIntExtra(Prefs.KEY_DOCK_OFFSET_H, dockOffsetH);
        }
    }

    public static void loadPrefsFromContext(Context ctx) {
        reloadXPrefs();
        if (ctx == null) return;
        try {
            Context moduleCtx = ctx.createPackageContext(MODULE_PACKAGE, Context.CONTEXT_IGNORE_SECURITY);
            SharedPreferences prefs = moduleCtx.getSharedPreferences(Prefs.PREFS_NAME, Context.MODE_PRIVATE);
            legacyStatusBar = prefs.getBoolean(Prefs.KEY_SB_IOS8_STYLE, legacyStatusBar);
            hideBottomLock = prefs.getBoolean(Prefs.KEY_LS_HIDE_LOCK, hideBottomLock);
            syncDateEnabled = prefs.getBoolean(Prefs.KEY_LS_SYNC_DATE, syncDateEnabled);
            clockAlign = prefs.getInt(Prefs.KEY_LS_CLOCK_ALIGN, clockAlign);

            iosDockEnabled = prefs.getBoolean(Prefs.KEY_DOCK_IOS16, iosDockEnabled);
            dockColorMode = prefs.getInt(Prefs.KEY_DOCK_COLOR_MODE, dockColorMode);
            String savedHex = prefs.getString(Prefs.KEY_DOCK_CUSTOM_COLOR, dockCustomColor);
            if (savedHex != null && !savedHex.isEmpty()) dockCustomColor = savedHex;
            dockAlpha = prefs.getInt(Prefs.KEY_DOCK_ALPHA, dockAlpha);
            dockRadius = prefs.getInt(Prefs.KEY_DOCK_RADIUS, dockRadius);
            dockPaddingV = prefs.getInt(Prefs.KEY_DOCK_PADDING_V, dockPaddingV);
            dockOffsetH = prefs.getInt(Prefs.KEY_DOCK_OFFSET_H, dockOffsetH);
        } catch (Throwable ignored) {
        }
    }
}
