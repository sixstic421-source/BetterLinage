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
    public static volatile int clockAlign = 0; // 0 = СЃС‚Р°РЅРґР°СЂС‚, 1 = С†РµРЅС‚СЂ, 2 = РїСЂР°РІРѕ
    public static volatile boolean ios8StatusBarEnabled = false;
    public static volatile boolean iosDockEnabled = false;
    public static volatile int dateFontWeight = 0;
    private static volatile boolean receiverRegistered = false;

    public static void reloadPrefs() {
        try {
            XSharedPreferences prefs = new XSharedPreferences(PACKAGE_SELF, PREFS_NAME);
            prefs.makeWorldReadable();
            prefs.reload();
            syncDateEnabled = prefs.getBoolean("ls_sync_date", true);
            hideLockEnabled = prefs.getBoolean("ls_hide_lock", false);
            clockAlign = prefs.getInt("ls_clock_align", 0);
            dateFontWeight = prefs.getInt("ls_date_weight", 0);
            ios8StatusBarEnabled = prefs.getBoolean("sb_ios8_style", false);
            iosDockEnabled = prefs.getBoolean("dock_ios16", false);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        final String pkg = lpparam.packageName;
        final boolean isAndroid = "android".equals(pkg);
        final boolean isSystemUI = "com.android.systemui".equals(pkg);
        final boolean isLauncher = "com.android.launcher3".equals(pkg)
                || "com.google.android.apps.nexuslauncher".equals(pkg)
                || "org.lineageos.trebuchet".equals(pkg);

        if (!isAndroid && !isSystemUI && !isLauncher) return;

        if (isAndroid || isSystemUI) {
            try {
                UiHooks.hookSmoothAnimations(lpparam);
            } catch (Throwable ignored) {}
        }

        if (!isSystemUI && !isLauncher) return;

        XposedBridge.log("BetterLineage [Android 17]: Active in " + pkg);
        reloadPrefs();

        // РќР°РґС‘Р¶РЅС‹Р№ РїРµСЂРµС…РІР°С‚ РѕС‚СЂРёСЃРѕРІРєРё СЃ РјРіРЅРѕРІРµРЅРЅС‹Рј РІС‹С…РѕРґРѕРј РґР»СЏ СѓР¶Рµ РїСЂРёРІСЏР·Р°РЅРЅС‹С… РѕРєРѕРЅ (0% РЅР°РіСЂСѓР·РєРё РЅР° CPU)
        try {
            XposedBridge.hookAllMethods(TextView.class, "onDraw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof TextView)) return;
                    TextView tv = (TextView) param.thisObject;

                    if (!receiverRegistered) {
                        ensureReceiver(tv.getContext());
                    }

                    View root = tv.getRootView();
                    if (root instanceof ViewGroup && !"bl_attached".equals(root.getTag())) {
                        ViewGroup rootGroup = (ViewGroup) root;
                        if (isSystemUI) {
                            UiHooks.attachOptimizedSystemUi(rootGroup);
                        } else if (isLauncher) {
                            UiHooks.attachLauncherDockSync(rootGroup);
                        }
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BetterLineage: onDraw hook error: " + t);
        }

        if (isSystemUI) {
            try {
                UiHooks.hookDozeState(lpparam.classLoader);
            } catch (Throwable ignored) {}

            try {
                XposedBridge.hookAllMethods(TextView.class, "setTextColor", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof TextView) {
                            TextView tv = (TextView) param.thisObject;
                            if (syncDateEnabled && "ios8_synced_date".equals(tv.getTag())
                                    && UiHooks.currentClockColor != Color.TRANSPARENT) {
                                if (param.args.length == 1 && param.args[0] instanceof Integer) {
                                    param.args[0] = UiHooks.currentClockColor;
                                }
                            }
                        }
                    }
                });
            } catch (Throwable ignored) {}

            try {
                XposedBridge.hookAllMethods(TextView.class, "setTypeface", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof TextView) {
                            TextView tv = (TextView) param.thisObject;
                            if (syncDateEnabled && "ios8_synced_date".equals(tv.getTag())
                                    && UiHooks.currentClockFont != null) {
                                if (param.args.length >= 1) {
                                    param.args[0] = UiHooks.resolveDateTypeface(UiHooks.currentClockFont);
                                }
                            }
                        }
                    }
                });
            } catch (Throwable ignored) {}

            try {
                XposedBridge.hookAllMethods(View.class, "setTranslationX", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View && param.args.length == 1 && param.args[0] instanceof Float) {
                            View v = (View) param.thisObject;
                            Object tag = v.getTag();
                            float incomingX = (Float) param.args[0];

                            if ("ios8_main_clock".equals(tag)) {
                                if (!UiHooks.isInternalTranslation) {
                                    UiHooks.systemClockBurnInX = incomingX;
                                    param.args[0] = incomingX + UiHooks.effectiveClockShiftX;
                                }
                            } else if ("ios8_synced_date".equals(tag)) {
                                if (!UiHooks.isInternalTranslation) {
                                    UiHooks.systemDateBurnInX = incomingX;
                                    param.args[0] = incomingX + UiHooks.effectiveDateShiftX;
                                }
                            }
                        }
                    }
                });
            } catch (Throwable ignored) {}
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
                        dateFontWeight = intent.getIntExtra("ls_date_weight", dateFontWeight);
                        ios8StatusBarEnabled = intent.getBooleanExtra("sb_ios8_style", ios8StatusBarEnabled);
                        iosDockEnabled = intent.getBooleanExtra("dock_ios16", iosDockEnabled);
                    } else {
                        reloadPrefs();
                    }
                    UiHooks.forceRefreshNow();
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
