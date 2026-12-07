package com.sixstic.customui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class XposedInit implements IXposedHookLoadPackage {

    public static final String PACKAGE_SELF = "com.sixstic.customui";
    public static final String PREFS_NAME = "sixstic_lineage_prefs";
    public static final String ACTION_SETTINGS = "com.sixstic.customui.SETTINGS_CHANGED";
    public static final String ACTION_REQUEST_SETTINGS = "com.sixstic.customui.REQUEST_SETTINGS";

    public static volatile boolean syncDateEnabled = true;
    public static volatile boolean hideLockEnabled = false;
    public static volatile int clockAlign = 0;
    public static volatile float offsetXdp = 0f;
    public static volatile float offsetYdp = 0f;
    public static volatile boolean ios8StatusBarEnabled = false;
    public static volatile boolean iosDockEnabled = false;

    private static volatile boolean receiverRegistered = false;

    public static void reloadPrefs() {
        try {
            XSharedPreferences prefs = new XSharedPreferences(PACKAGE_SELF, PREFS_NAME);
            prefs.makeWorldReadable();
            prefs.reload();
            syncDateEnabled = prefs.getBoolean("ls_sync_date", true);
            hideLockEnabled = prefs.getBoolean("ls_hide_lock", false);
            clockAlign = prefs.getInt("ls_clock_align", 0);
            offsetXdp = prefs.getFloat("ls_offset_x", 0f);
            offsetYdp = prefs.getFloat("ls_offset_y", 0f);
            ios8StatusBarEnabled = prefs.getBoolean("sb_ios8_style", false);
            iosDockEnabled = prefs.getBoolean("dock_ios16", false);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        final String pkg = lpparam.packageName;
        final boolean isSystemUI = "com.android.systemui".equals(pkg);
        final boolean isLauncher = "com.android.launcher3".equals(pkg)
                || "com.google.android.apps.nexuslauncher".equals(pkg)
                || "org.lineageos.trebuchet".equals(pkg);

        if (!isSystemUI && !isLauncher) return;

        XposedBridge.log("BetterLinage: Active in " + pkg);
        reloadPrefs();

        // Цепляемся за TextView.onAttachedToWindow (вызывается 1 раз при появлении View, а не 120 раз в секунду!)
        XposedBridge.hookAllMethods(TextView.class, "onAttachedToWindow", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!(param.thisObject instanceof TextView)) return;
                TextView tv = (TextView) param.thisObject;
                ensureReceiver(tv.getContext());

                View root = tv.getRootView();
                if (root instanceof ViewGroup) {
                    ViewGroup rootGroup = (ViewGroup) root;
                    if (isSystemUI) {
                        UiHooks.attachDynamicDateSync(rootGroup);
                        UiHooks.attachStatusBarSync(rootGroup);
                    } else if (isLauncher) {
                        UiHooks.attachLauncherDockSync(rootGroup);
                    }
                }
            }
        });

        if (isSystemUI) {
            XposedBridge.hookAllMethods(TextView.class, "setTextColor", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof TextView) {
                        TextView tv = (TextView) param.thisObject;
                        if (syncDateEnabled && "ios8_synced_date".equals(tv.getTag()) && UiHooks.currentClockColor != Color.TRANSPARENT) {
                            if (param.args.length == 1 && param.args[0] instanceof Integer) {
                                param.args[0] = UiHooks.currentClockColor;
                            }
                        }
                    }
                }
            });

            XposedBridge.hookAllMethods(TextView.class, "setTypeface", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof TextView) {
                        TextView tv = (TextView) param.thisObject;
                        if (syncDateEnabled && "ios8_synced_date".equals(tv.getTag()) && UiHooks.currentClockFont != null) {
                            if (param.args.length >= 1) {
                                param.args[0] = UiHooks.currentClockFont;
                            }
                        }
                    }
                }
            });

            try {
                XposedBridge.hookAllMethods(View.class, "setTranslationX", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View) {
                            View v = (View) param.thisObject;
                            if ("ios8_main_clock".equals(v.getTag()) && param.args.length == 1 && param.args[0] instanceof Float) {
                                param.args[0] = UiHooks.targetClockX;
                            }
                        }
                    }
                });

                XposedBridge.hookAllMethods(View.class, "setTranslationY", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View) {
                            View v = (View) param.thisObject;
                            if ("ios8_main_clock".equals(v.getTag()) && param.args.length == 1 && param.args[0] instanceof Float) {
                                param.args[0] = UiHooks.targetClockY;
                            }
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private static void ensureReceiver(Context ctx) {
        if (receiverRegistered || ctx == null) return;
        Context appCtx = ctx.getApplicationContext();
        if (appCtx == null) return;
        receiverRegistered = true;

        try {
            IntentFilter filter = new IntentFilter(ACTION_SETTINGS);
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    if (intent != null && intent.hasExtra("ls_clock_align")) {
                        syncDateEnabled = intent.getBooleanExtra("ls_sync_date", syncDateEnabled);
                        hideLockEnabled = intent.getBooleanExtra("ls_hide_lock", hideLockEnabled);
                        clockAlign = intent.getIntExtra("ls_clock_align", clockAlign);
                        offsetXdp = intent.getFloatExtra("ls_offset_x", offsetXdp);
                        offsetYdp = intent.getFloatExtra("ls_offset_y", offsetYdp);
                        ios8StatusBarEnabled = intent.getBooleanExtra("sb_ios8_style", ios8StatusBarEnabled);
                        iosDockEnabled = intent.getBooleanExtra("dock_ios16", iosDockEnabled);
                        UiHooks.forceRefreshNow();
                    } else {
                        reloadPrefs();
                        UiHooks.forceRefreshNow();
                    }
                }
            };
            if (Build.VERSION.SDK_INT >= 33) {
                appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                appCtx.registerReceiver(receiver, filter);
            }

            Intent req = new Intent(ACTION_REQUEST_SETTINGS);
            req.setPackage(PACKAGE_SELF);
            appCtx.sendBroadcast(req);
        } catch (Throwable t) {
            receiverRegistered = false;
        }
    }
}
