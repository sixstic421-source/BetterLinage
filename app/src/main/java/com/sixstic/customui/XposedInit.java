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
import de.robv.android.xposed.XposedHelpers;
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

        if ("com.android.systemui".equals(pkg)) {
            XposedBridge.log("BetterLinage: Active in SystemUI");
            reloadPrefs();
            hookSystemUI(lpparam.classLoader);
        } else if ("com.android.launcher3".equals(pkg)
                || "com.google.android.apps.nexuslauncher".equals(pkg)
                || "org.lineageos.trebuchet".equals(pkg)) {
            XposedBridge.log("BetterLinage: Active in Launcher (" + pkg + ")");
            reloadPrefs();
            hookLauncher(lpparam.classLoader);
        }
    }

    private void hookSystemUI(ClassLoader classLoader) {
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

        XposedBridge.hookAllMethods(View.class, "setVisibility", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.thisObject instanceof View) {
                    View v = (View) param.thisObject;
                    if (hideLockEnabled && "ios8_hidden_lock".equals(v.getTag()) && ((Integer) param.args[0]) == View.VISIBLE) {
                        param.args[0] = View.INVISIBLE;
                    }
                }
            }
        });

        String[] rootClasses = {
                "com.android.systemui.keyguard.ui.view.KeyguardRootView",
                "com.android.systemui.shade.NotificationShadeWindowView"
        };

        for (String clsName : rootClasses) {
            try {
                Class<?> clazz = XposedHelpers.findClass(clsName, classLoader);
                XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof ViewGroup) {
                            ViewGroup vg = (ViewGroup) param.thisObject;
                            ensureReceiver(vg.getContext());
                            UiHooks.attachDynamicDateSync(vg);
                        }
                    }
                });
                XposedBridge.log("BetterLinage: Hooked " + clsName);
            } catch (Throwable ignored) {
            }
        }

        String[] statusBarClasses = {
                "com.android.systemui.statusbar.phone.PhoneStatusBarView",
                "com.android.systemui.statusbar.window.StatusBarWindowView"
        };

        for (String clsName : statusBarClasses) {
            try {
                Class<?> clazz = XposedHelpers.findClass(clsName, classLoader);
                XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof ViewGroup) {
                            ViewGroup vg = (ViewGroup) param.thisObject;
                            ensureReceiver(vg.getContext());
                            UiHooks.attachStatusBarSync(vg);
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private void hookLauncher(ClassLoader classLoader) {
        try {
            Class<?> clazz = XposedHelpers.findClass("com.android.launcher3.Hotseat", classLoader);
            XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof ViewGroup) {
                        ViewGroup hotseat = (ViewGroup) param.thisObject;
                        ensureReceiver(hotseat.getContext());
                        UiHooks.attachLauncherDockSync(hotseat);
                    }
                }
            });
        } catch (Throwable ignored) {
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
                        XposedBridge.log("BetterLinage: Settings updated! align=" + clockAlign + " x=" + offsetXdp + " y=" + offsetYdp);
                    } else {
                        reloadPrefs();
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
            XposedBridge.log("BetterLinage Receiver error: " + t.getMessage());
        }
    }
}
