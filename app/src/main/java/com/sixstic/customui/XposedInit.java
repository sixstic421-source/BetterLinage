package com.sixstic.customui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class XposedInit implements IXposedHookLoadPackage {

    public static final String MODULE_PACKAGE = "com.sixstic.customui";
    public static final String SYSTEMUI_PACKAGE = "com.android.systemui";
    public static final String PREFS_NAME = "customui_prefs";
    public static final String ACTION_SETTINGS_CHANGED = "com.sixstic.customui.ACTION_SETTINGS_CHANGED";

    public static volatile int clockAlign = 0; // 0 = left/default, 1 = center, 2 = right
    public static volatile int clockFontStyle = 0;
    public static volatile int clockFontWeight = 400;
    public static volatile int clockColorMode = 0;
    public static volatile int clockCustomColor = Color.WHITE;
    public static volatile float clockScale = 1.0f;
    public static volatile float clockOffsetY = 0f;
    public static volatile float clockOffsetX = 0f;

    public static volatile boolean syncDateEnabled = true;
    public static volatile int dateFontWeight = 500;
    public static volatile int dateColorMode = 0;
    public static volatile int dateCustomColor = Color.WHITE;
    public static volatile float dateScale = 1.0f;
    public static volatile float dateOffsetY = 0f;
    public static volatile boolean hideDateIcon = true;

    public static volatile boolean iosDockEnabled = false;
    public static volatile int iosDockRadiusDp = 28;
    public static volatile int iosDockAlpha = 140;
    public static volatile int iosDockBottomMarginDp = 16;

    public static volatile boolean glassPlayerEnabled = false;

    private static volatile boolean receiverRegistered = false;

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if ("android".equals(lpparam.packageName)) {
            UiHooks.hookSmoothAnimations(lpparam);
            return;
        }

        if (SYSTEMUI_PACKAGE.equals(lpparam.packageName)) {
            XposedBridge.log("BetterLineage: Hooking SystemUI");
            hookApplicationCreate(lpparam);
            UiHooks.hookSmoothAnimations(lpparam);
            UiHooks.hookDozeState(lpparam.classLoader);
            hookSystemUiWindowAttach(lpparam.classLoader);
            return;
        }

        if (lpparam.packageName != null && lpparam.packageName.contains("launcher")) {
            hookLauncherWindowAttach(lpparam.classLoader);
        }
    }

    private void hookSystemUiWindowAttach(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod(
                    View.class,
                    "onAttachedToWindow",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!(param.thisObject instanceof ViewGroup)) return;
                            ViewGroup vg = (ViewGroup) param.thisObject;
                            if (vg.getParent() == null || vg.getClass().getName().contains("NotificationShadeWindowView")) {
                                Context ctx = vg.getContext();
                                if (ctx != null && SYSTEMUI_PACKAGE.equals(ctx.getPackageName())) {
                                    loadPrefsFromContext(ctx);
                                    registerSettingsReceiver(ctx);
                                    UiHooks.attachOptimizedSystemUi(vg);
                                }
                            }
                        }
                    }
            );
        } catch (Throwable t) {
            XposedBridge.log("BetterLineage: hookSystemUiWindowAttach error: " + t);
        }
    }

    private void hookLauncherWindowAttach(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod(
                    View.class,
                    "onAttachedToWindow",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!(param.thisObject instanceof ViewGroup)) return;
                            ViewGroup vg = (ViewGroup) param.thisObject;
                            if (vg.getParent() == null && vg.getContext() != null) {
                                loadPrefsFromContext(vg.getContext());
                                registerSettingsReceiver(vg.getContext());
                                UiHooks.attachLauncherDockSync(vg);
                            }
                        }
                    }
            );
        } catch (Throwable t) {
            XposedBridge.log("BetterLineage: hookLauncherWindowAttach error: " + t);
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

    private static void registerSettingsReceiver(final Context ctx) {
        if (receiverRegistered || ctx == null) return;
        try {
            Context appCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            IntentFilter filter = new IntentFilter(ACTION_SETTINGS_CHANGED);
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent != null) {
                        applyIntentExtras(intent);
                    }
                    loadPrefsFromContext(appCtx);
                    UiHooks.forceRefreshNow();
                }
            };
            if (Build.VERSION.SDK_INT >= 33) {
                appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                appCtx.registerReceiver(receiver, filter);
            }
            receiverRegistered = true;
            XposedBridge.log("BetterLineage: Settings receiver registered");
        } catch (Throwable t) {
            XposedBridge.log("BetterLineage: registerSettingsReceiver error: " + t);
        }
    }

    private static void applyIntentExtras(Intent intent) {
        if (intent.hasExtra("clock_align")) {
            clockAlign = intent.getIntExtra("clock_align", clockAlign);
        }
        if (intent.hasExtra("clock_font_style")) {
            clockFontStyle = intent.getIntExtra("clock_font_style", clockFontStyle);
        }
        if (intent.hasExtra("clock_font_weight")) {
            clockFontWeight = intent.getIntExtra("clock_font_weight", clockFontWeight);
        }
        if (intent.hasExtra("clock_color_mode")) {
            clockColorMode = intent.getIntExtra("clock_color_mode", clockColorMode);
        }
        if (intent.hasExtra("clock_custom_color")) {
            clockCustomColor = intent.getIntExtra("clock_custom_color", clockCustomColor);
        }
        if (intent.hasExtra("clock_scale")) {
            clockScale = intent.getFloatExtra("clock_scale", clockScale);
        }
        if (intent.hasExtra("clock_offset_y")) {
            clockOffsetY = intent.getFloatExtra("clock_offset_y", clockOffsetY);
        }
        if (intent.hasExtra("clock_offset_x")) {
            clockOffsetX = intent.getFloatExtra("clock_offset_x", clockOffsetX);
        }
        if (intent.hasExtra("sync_date_enabled")) {
            syncDateEnabled = intent.getBooleanExtra("sync_date_enabled", syncDateEnabled);
        }
        if (intent.hasExtra("date_font_weight")) {
            dateFontWeight = intent.getIntExtra("date_font_weight", dateFontWeight);
        }
        if (intent.hasExtra("date_color_mode")) {
            dateColorMode = intent.getIntExtra("date_color_mode", dateColorMode);
        }
        if (intent.hasExtra("date_custom_color")) {
            dateCustomColor = intent.getIntExtra("date_custom_color", dateCustomColor);
        }
        if (intent.hasExtra("date_scale")) {
            dateScale = intent.getFloatExtra("date_scale", dateScale);
        }
        if (intent.hasExtra("date_offset_y")) {
            dateOffsetY = intent.getFloatExtra("date_offset_y", dateOffsetY);
        }
        if (intent.hasExtra("hide_date_icon")) {
            hideDateIcon = intent.getBooleanExtra("hide_date_icon", hideDateIcon);
        }
        if (intent.hasExtra("ios_dock_enabled")) {
            iosDockEnabled = intent.getBooleanExtra("ios_dock_enabled", iosDockEnabled);
        }
        if (intent.hasExtra("ios_dock_radius_dp")) {
            iosDockRadiusDp = intent.getIntExtra("ios_dock_radius_dp", iosDockRadiusDp);
        }
        if (intent.hasExtra("ios_dock_alpha")) {
            iosDockAlpha = intent.getIntExtra("ios_dock_alpha", iosDockAlpha);
        }
        if (intent.hasExtra("ios_dock_bottom_margin_dp")) {
            iosDockBottomMarginDp = intent.getIntExtra("ios_dock_bottom_margin_dp", iosDockBottomMarginDp);
        }
        if (intent.hasExtra("glass_player_enabled")) {
            glassPlayerEnabled = intent.getBooleanExtra("glass_player_enabled", glassPlayerEnabled);
        }
    }

    public static void loadPrefsFromContext(Context ctx) {
        if (ctx == null) return;
        try {
            Context moduleCtx = ctx.createPackageContext(MODULE_PACKAGE, Context.CONTEXT_IGNORE_SECURITY);
            SharedPreferences prefs = moduleCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            clockAlign = prefs.getInt("clock_align", clockAlign);
            clockFontStyle = prefs.getInt("clock_font_style", clockFontStyle);
            clockFontWeight = prefs.getInt("clock_font_weight", clockFontWeight);
            clockColorMode = prefs.getInt("clock_color_mode", clockColorMode);
            clockCustomColor = prefs.getInt("clock_custom_color", clockCustomColor);
            clockScale = prefs.getFloat("clock_scale", clockScale);
            clockOffsetY = prefs.getFloat("clock_offset_y", clockOffsetY);
            clockOffsetX = prefs.getFloat("clock_offset_x", clockOffsetX);

            syncDateEnabled = prefs.getBoolean("sync_date_enabled", syncDateEnabled);
            dateFontWeight = prefs.getInt("date_font_weight", dateFontWeight);
            dateColorMode = prefs.getInt("date_color_mode", dateColorMode);
            dateCustomColor = prefs.getInt("date_custom_color", dateCustomColor);
            dateScale = prefs.getFloat("date_scale", dateScale);
            dateOffsetY = prefs.getFloat("date_offset_y", dateOffsetY);
            hideDateIcon = prefs.getBoolean("hide_date_icon", hideDateIcon);

            iosDockEnabled = prefs.getBoolean("ios_dock_enabled", iosDockEnabled);
            iosDockRadiusDp = prefs.getInt("ios_dock_radius_dp", iosDockRadiusDp);
            iosDockAlpha = prefs.getInt("ios_dock_alpha", iosDockAlpha);
            iosDockBottomMarginDp = prefs.getInt("ios_dock_bottom_margin_dp", iosDockBottomMarginDp);

            glassPlayerEnabled = prefs.getBoolean("glass_player_enabled", glassPlayerEnabled);
        } catch (Throwable ignored) {
        }
    }

    public static int resolveClockColor(Context ctx, int defaultColor) {
        switch (clockColorMode) {
            case 1:
                return Color.WHITE;
            case 2:
                try {
                    if (Build.VERSION.SDK_INT >= 31 && ctx != null) {
                        return ctx.getColor(android.R.color.system_accent1_100);
                    }
                } catch (Throwable ignored) {
                }
                return Color.parseColor("#D0BCFF");
            case 3:
                return clockCustomColor;
            default:
                return defaultColor;
        }
    }

    public static Typeface resolveTypeface(Typeface base) {
        switch (clockFontStyle) {
            case 1:
                return Typeface.create("sans-serif-thin", Typeface.NORMAL);
            case 2:
                return Typeface.create("sans-serif-black", Typeface.BOLD);
            case 3:
                return Typeface.create("monospace", Typeface.NORMAL);
            default:
                return base;
        }
    }

    public static void applyAlignmentToTextView(TextView tv) {
        if (tv == null) return;
        int gravity;
        int textAlign;
        switch (clockAlign) {
            case 1:
                gravity = Gravity.START | Gravity.CENTER_VERTICAL;
                textAlign = View.TEXT_ALIGNMENT_VIEW_START;
                break;
            case 2:
                gravity = Gravity.END | Gravity.CENTER_VERTICAL;
                textAlign = View.TEXT_ALIGNMENT_VIEW_END;
                break;
            default:
                gravity = Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL;
                textAlign = View.TEXT_ALIGNMENT_CENTER;
                break;
        }
        if (tv.getGravity() != gravity) {
            tv.setGravity(gravity);
        }
        if (tv.getTextAlignment() != textAlign) {
            tv.setTextAlignment(textAlign);
        }
    }

    public static void applyAlignmentToLinearLayout(LinearLayout ll) {
        if (ll == null) return;
        int gravity;
        switch (clockAlign) {
            case 1:
                gravity = Gravity.START;
                break;
            case 2:
                gravity = Gravity.END;
                break;
            default:
                gravity = Gravity.CENTER_HORIZONTAL;
                break;
        }
        if (ll.getGravity() != gravity) {
            ll.setGravity(gravity);
        }
    }

    public static void setHorizontalMargins(View v, int startMarginPx, int endMarginPx) {
        if (v == null) return;
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            if (mlp.getMarginStart() != startMarginPx || mlp.getMarginEnd() != endMarginPx) {
                mlp.setMarginStart(startMarginPx);
                mlp.setMarginEnd(endMarginPx);
                v.setLayoutParams(mlp);
            }
        }
    }
}
