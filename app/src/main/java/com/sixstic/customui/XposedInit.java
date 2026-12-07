package com.sixstic.customui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class XposedInit implements IXposedHookLoadPackage {

    private static final String PACKAGE_SELF = "com.sixstic.customui";
    private static final String PREFS_NAME = "sixstic_lineage_prefs";
    private static final String ACTION_SETTINGS = "com.sixstic.customui.SETTINGS_CHANGED";

    private static volatile int currentClockColor = Color.TRANSPARENT;
    private static volatile Typeface currentClockFont = null;

    // Настройки локскрина
    private static volatile boolean syncDateEnabled = true;
    private static volatile boolean hideLockEnabled = false;
    private static volatile int clockAlign = 0; // 0 = Left, 1 = Center, 2 = Right
    private static volatile float offsetXdp = 0f;
    private static volatile float offsetYdp = 0f;

    // Настройки статус-бара и дока
    private static volatile boolean ios8StatusBarEnabled = false;
    private static volatile boolean iosDockEnabled = false;

    private static volatile boolean receiverRegistered = false;
    private static final List<WeakReference<ViewGroup>> trackedRoots = new ArrayList<>();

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
        } catch (Throwable t) {
            XposedBridge.log("BetterLinage Prefs err: " + t.getMessage());
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        final String pkg = lpparam.packageName;
        boolean isSystemUI = "com.android.systemui".equals(pkg);
        boolean isLauncher = "com.android.launcher3".equals(pkg)
                || "com.google.android.apps.nexuslauncher".equals(pkg)
                || "org.lineageos.trebuchet".equals(pkg);

        if (!isSystemUI && !isLauncher) return;

        XposedBridge.log("BetterLinage: Active in " + pkg);
        reloadPrefs();

        if (isSystemUI) {
            installSystemUiHooks();
        }

        // Общий перехват корневых окон без зависимости от R8-обфускации
        XposedBridge.hookAllMethods(ViewGroup.class, "dispatchAttachedToWindow", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                ViewGroup vg = (ViewGroup) param.thisObject;
                if (vg.getRootView() != vg) return;

                Context ctx = vg.getContext();
                if (ctx == null) return;

                if (!receiverRegistered) {
                    registerReceiver(ctx.getApplicationContext());
                }

                attachRootObserver(vg, isSystemUI, isLauncher);
            }
        });
    }

    private static void installSystemUiHooks() {
        // 1. Защита цвета даты на локскрине
        XposedBridge.hookAllMethods(TextView.class, "setTextColor", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                TextView tv = (TextView) param.thisObject;
                if (syncDateEnabled && "ios8_synced_date".equals(tv.getTag()) && currentClockColor != Color.TRANSPARENT) {
                    if (param.args.length == 1 && param.args[0] instanceof Integer) {
                        param.args[0] = currentClockColor;
                    }
                }
            }
        });

        // 2. Защита шрифта даты на локскрине
        XposedBridge.hookAllMethods(TextView.class, "setTypeface", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                TextView tv = (TextView) param.thisObject;
                if (syncDateEnabled && "ios8_synced_date".equals(tv.getTag()) && currentClockFont != null) {
                    if (param.args.length > 0) {
                        param.args[0] = currentClockFont;
                    }
                }
            }
        });

        // 3. Защита скрытого замка
        XposedBridge.hookAllMethods(View.class, "setVisibility", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View v = (View) param.thisObject;
                if (hideLockEnabled && "ios8_hidden_lock".equals(v.getTag()) && ((Integer) param.args[0]) == View.VISIBLE) {
                    param.args[0] = View.INVISIBLE;
                }
            }
        });
    }

    private static void attachRootObserver(final ViewGroup root, final boolean isSystemUI, final boolean isLauncher) {
        if ("betterlinage_root_hooked".equals(root.getTag())) return;
        root.setTag("betterlinage_root_hooked");

        synchronized (trackedRoots) {
            trackedRoots.add(new WeakReference<>(root));
        }

        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                try {
                    if (root.getVisibility() != View.VISIBLE || root.getWidth() <= 0) return true;

                    if (isSystemUI) {
                        processLockscreen(root);
                        processStatusBar(root);
                    } else if (isLauncher) {
                        processLauncherDock(root);
                    }
                } catch (Throwable ignored) {
                }
                return true;
            }
        });
    }

    private static void registerReceiver(Context context) {
        if (receiverRegistered || context == null) return;
        receiverRegistered = true;
        try {
            IntentFilter filter = new IntentFilter(ACTION_SETTINGS);
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    if (intent != null && intent.hasExtra("ls_clock_align")) {
                        syncDateEnabled = intent.getBooleanExtra("ls_sync_date", syncDateEnabled);
                        hideLockEnabled = intent.getBooleanExtra("ls_hide_lock", hideLockEnabled);
                        clockAlign = intent.getIntExtra("ls_clock_align", clockAlign);
                        offsetXdp = intent.getFloatExtra("ls_offset_x", offsetXdp);
                        offsetYdp = intent.getFloatExtra("ls_offset_y", offsetYdp);
                        ios8StatusBarEnabled = intent.getBooleanExtra("sb_ios8_style", ios8StatusBarEnabled);
                        iosDockEnabled = intent.getBooleanExtra("dock_ios16", iosDockEnabled);
                    } else {
                        reloadPrefs();
                    }

                    synchronized (trackedRoots) {
                        for (int i = trackedRoots.size() - 1; i >= 0; i--) {
                            ViewGroup root = trackedRoots.get(i).get();
                            if (root == null) {
                                trackedRoots.remove(i);
                            } else {
                                root.postInvalidate();
                            }
                        }
                    }
                }
            };
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(receiver, filter);
            }
        } catch (Throwable t) {
            receiverRegistered = false;
            XposedBridge.log("BetterLinage Receiver error: " + t.getMessage());
        }
    }

    // ==================== 1. ЛОКСКРИН ====================

    private static void processLockscreen(ViewGroup root) {
        Context context = root.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        float scaledDensity = context.getResources().getDisplayMetrics().scaledDensity;

        float largeThresholdPx = 32f * scaledDensity;
        float statusBarLimitPx = 42f * density;
        float sidePaddingPx = 24f * density;
        float screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        float bottomLimitPx = context.getResources().getDisplayMetrics().heightPixels * 0.85f;

        // Скрытие замка
        View newLock = findViewByResName(root, "device_entry_icon_view");
        if (newLock != null) handleLockIcon(newLock);

        View oldLock = findViewByResName(root, "lock_icon_view");
        if (oldLock != null) handleLockIcon(oldLock);

        // Сбор текстовых элементов локскрина
        ArrayList<TextView> visibleTexts = new ArrayList<>();
        collectKeyguardTextViews(root, visibleTexts);

TextView clockTv = null;
float maxTextSize = 0f;
for (TextView tv : visibleTexts) {
if (tv.getTextSize() > largeThresholdPx && tv.getTextSize() > maxTextSize) {
maxTextSize = tv.getTextSize();
clockTv = tv;
}
}
if (clockTv == null) return;
float offsetXpx = offsetXdp * density;
float offsetYpx = offsetYdp * density;
// Позиционирование главных часов
float clockShift = calculateShiftX(clockTv, clockAlign, offsetXpx, screenWidth, sidePaddingPx);
applyTranslation(clockTv, clockShift, offsetYpx);
// Синхронизация и позиционирование даты
int paintColor = clockTv.getPaint() != null ? clockTv.getPaint().getColor() : clockTv.getCurrentTextColor();
int liveColor = resolveLiveClockColor(context, paintColor);
Typeface liveFont = clockTv.getTypeface();
currentClockColor = liveColor;
if (liveFont != null) currentClockFont = liveFont;
for (TextView tv : visibleTexts) {
if (tv == clockTv || tv.getTextSize() >= largeThresholdPx) continue;
int[] loc = new int[2];
tv.getLocationOnScreen(loc);
float baseTopY = loc[1] - tv.getTranslationY();
if (baseTopY > statusBarLimitPx && baseTopY < bottomLimitPx) {
float dateShift = calculateShiftX(tv, clockAlign, offsetXpx, screenWidth, sidePaddingPx);
applyTranslation(tv, dateShift, offsetYpx);
if (syncDateEnabled) {
if (!"ios8_synced_date".equals(tv.getTag())) tv.setTag("ios8_synced_date");
if (tv.getCurrentTextColor() != liveColor) tv.setTextColor(liveColor);
if (tv.getPaint() != null && tv.getPaint().getColor() != liveColor) tv.getPaint().setColor(liveColor);
if (liveFont != null && tv.getTypeface() != liveFont) tv.setTypeface(liveFont);
tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
if (tv.getAlpha() > 0.2f && tv.getAlpha() < 0.95f) tv.setAlpha(1.0f);
} else if ("ios8_synced_date".equals(tv.getTag())) {
tv.setTag(null);
}
}
}
}
// ==================== 2. СТАТУС-БАР (iPhone 8) ====================
private static void processStatusBar(ViewGroup root) {
View statusBar = findViewByResName(root, "status_bar");
if (statusBar == null || statusBar.getWidth() <= 0) return;
View clockView = findViewByResName(statusBar, "clock");
View leftSide = findViewByResName(statusBar, "status_bar_left_side");
View wifiView = findViewByResName(statusBar, "wifi_combo");
if (wifiView == null) wifiView = findViewByResName(statusBar, "wifi_group");
if (!ios8StatusBarEnabled) {
if (clockView != null && "ios8_sb_moved".equals(clockView.getTag())) {
clockView.setTag(null);
applyTranslation(clockView, 0f, 0f);
}
if (leftSide != null && "ios8_sb_moved".equals(leftSide.getTag())) {
leftSide.setTag(null);
applyTranslation(leftSide, 0f, 0f);
}
if (wifiView != null && "ios8_sb_moved".equals(wifiView.getTag())) {
wifiView.setTag(null);
applyTranslation(wifiView, 0f, 0f);
}
return;
}
float screenWidth = statusBar.getWidth();
float density = root.getContext().getResources().getDisplayMetrics().density;
// 1. Часы строго по центру статус-бара
if (clockView != null && clockView.getVisibility() == View.VISIBLE && clockView.getWidth() > 0) {
clockView.setTag("ios8_sb_moved");
int[] loc = new int[2];
clockView.getLocationOnScreen(loc);
float baseLeft = loc[0] - clockView.getTranslationX();
float centerShift = ((screenWidth - clockView.getWidth()) / 2f) - baseLeft;
applyTranslation(clockView, centerShift, 0f);
}
// 2. Перенос Wi-Fi в левую часть статус-бара
if (wifiView != null && wifiView.getVisibility() == View.VISIBLE && wifiView.getWidth() > 0) {
wifiView.setTag("ios8_sb_moved");
int[] wifiLoc = new int[2];
wifiView.getLocationOnScreen(wifiLoc);
float wifiBaseLeft = wifiLoc[0] - wifiView.getTranslationX();
float targetLeft = 14f * density;
applyTranslation(wifiView, targetLeft - wifiBaseLeft, 0f);
// Сдвигаем иконки уведомлений правее Wi-Fi
if (leftSide != null && leftSide != clockView) {
leftSide.setTag("ios8_sb_moved");
float notifShift = wifiView.getWidth() + (6f * density);
applyTranslation(leftSide, notifShift, 0f);
}
}
}
// ==================== 3. ДОК-ПАНЕЛЬ (iOS 16) ====================
private static void processLauncherDock(ViewGroup root) {
View hotseat = findViewByResName(root, "hotseat");
if (hotseat == null) return;
if (!iosDockEnabled) {
if ("ios16_dock_styled".equals(hotseat.getTag())) {
hotseat.setTag(null);
hotseat.setBackground(null);
}
return;
}
if (!"ios16_dock_styled".equals(hotseat.getTag())) {
hotseat.setTag("ios16_dock_styled");
float density = root.getContext().getResources().getDisplayMetrics().density;
GradientDrawable dockBg = new GradientDrawable();
dockBg.setShape(GradientDrawable.RECTANGLE);
dockBg.setCornerRadius(28f * density);
dockBg.setColor(Color.argb(95, 255, 255, 255));
dockBg.setStroke((int) (1f * density), Color.argb(60, 255, 255, 255));
int padH = (int) (12f * density);
int padV = (int) (6f * density);
hotseat.setPadding(padH, padV, padH, padV);
hotseat.setBackground(dockBg);
}
}
// ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================
private static View findViewByResName(View root, String resName) {
if (root == null) return null;
Context ctx = root.getContext();
int id = ctx.getResources().getIdentifier(resName, "id", ctx.getPackageName());
if (id != 0) {
View found = root.findViewById(id);
if (found != null) return found;
}
return null;
}
private static void applyTranslation(View v, float targetX, float targetY) {
if (Math.abs(v.getTranslationX() - targetX) > 0.5f) {
v.setTranslationX(targetX);
}
if (Math.abs(v.getTranslationY() - targetY) > 0.5f) {
v.setTranslationY(targetY);
}
}
private static float calculateShiftX(TextView tv, int align, float userOffsetX, float screenWidth, float sidePadding) {
int[] loc = new int[2];
tv.getLocationOnScreen(loc);
float baseLeft = loc[0] - tv.getTranslationX();
CharSequence cs = tv.getText();
String textStr = cs != null ? cs.toString() : "";
String[] lines = textStr.split("\n");
float measuredTextWidth = 0f;
for (String line : lines) {
float w = tv.getPaint() != null ? tv.getPaint().measureText(line) : 0f;
if (w > measuredTextWidth) measuredTextWidth = w;
}
float effectiveWidth = (measuredTextWidth > 0f && measuredTextWidth < tv.getWidth())
? measuredTextWidth
: tv.getWidth();
float alignShiftX = 0f;
if (align == 1) {
alignShiftX = ((screenWidth - effectiveWidth) / 2f) - baseLeft;
} else if (align == 2) {
alignShiftX = (screenWidth - sidePadding - effectiveWidth) - baseLeft;
}
return alignShiftX + userOffsetX;
}
private static void handleLockIcon(View v) {
if (hideLockEnabled) {
if (!"ios8_hidden_lock".equals(v.getTag())) v.setTag("ios8_hidden_lock");
if (v.getVisibility() == View.VISIBLE) v.setVisibility(View.INVISIBLE);
if (v.getAlpha() != 0f) v.setAlpha(0f);
} else if ("ios8_hidden_lock".equals(v.getTag())) {
v.setTag(null);
v.setVisibility(View.VISIBLE);
v.setAlpha(1f);
}
}
private static int resolveLiveClockColor(Context ctx, int rawColor) {
int r = Color.red(rawColor);
int g = Color.green(rawColor);
int b = Color.blue(rawColor);
if (Math.abs(r - g) < 6 && Math.abs(g - b) < 6 && r < 230) {
if (Build.VERSION.SDK_INT >= 31) {
try {
return ctx.getColor(android.R.color.system_accent1_100);
} catch (Throwable ignored) {}
}
}
return Color.argb(255, r, g, b);
}
private static boolean isNotificationOrQs(View v) {
int id = v.getId();
if (id != View.NO_ID && id > 0) {
try {
String resName = v.getResources().getResourceEntryName(id);
if ("notification_stack_scroller".equals(resName) ||
"expandableNotificationRow".equals(resName) ||
"notification_shelf".equals(resName) ||
"quick_settings_panel".equals(resName) ||
"qs_frame".equals(resName)) {
return true;
}
} catch (Throwable ignored) {}
}
return false;
}
private static void collectKeyguardTextViews(View v, ArrayList out) {
if (v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) return;
if (isNotificationOrQs(v)) return;
if (v instanceof TextView) {
TextView tv = (TextView) v;
if (tv.getText() != null && tv.getText().length() > 0 && tv.getWidth() > 0) {
out.add(tv);
}
} else if (v instanceof ViewGroup) {
ViewGroup vg = (ViewGroup) v;
for (int i = 0; i < vg.getChildCount(); i++) {
collectKeyguardTextViews(vg.getChildAt(i), out);
}
}
}
}
