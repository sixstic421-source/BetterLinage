package com.sixstic.customui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.ArrayList;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class XposedInit implements IXposedHookLoadPackage {

    private static volatile int currentClockColor = Color.TRANSPARENT;
    private static volatile Typeface currentClockFont = null;

    private static volatile boolean syncDateEnabled = true;
    private static volatile boolean hideLockEnabled = false;
    private static volatile int clockAlign = 0; // 0 = Left, 1 = Center, 2 = Right
    private static volatile float offsetXdp = 0f;
    private static volatile float offsetYdp = 0f;

    private static boolean receiverRegistered = false;

    public static void reloadPrefs() {
        try {
            XSharedPreferences prefs = new XSharedPreferences("com.sixstic.customui", "sixstic_lineage_prefs");
            prefs.makeWorldReadable();
            prefs.reload();
            syncDateEnabled = prefs.getBoolean("ls_sync_date", true);
            hideLockEnabled = prefs.getBoolean("ls_hide_lock", false);
            clockAlign = prefs.getInt("ls_clock_align", 0);
            offsetXdp = prefs.getFloat("ls_offset_x", 0f);
            offsetYdp = prefs.getFloat("ls_offset_y", 0f);
        } catch (Throwable t) {
            XposedBridge.log("BetterLinage Prefs err: " + t.getMessage());
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (!"com.android.systemui".equals(lpparam.packageName)) return;

        XposedBridge.log("BetterLinage: Java XposedInit active in SystemUI!");
        reloadPrefs();

        // 1. Защита цвета и шрифта даты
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

        // 2. Защита скрытого замка
        XposedBridge.hookAllMethods(View.class, "setVisibility", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View v = (View) param.thisObject;
                if (hideLockEnabled && "ios8_hidden_lock".equals(v.getTag()) && ((Integer) param.args[0]) == View.VISIBLE) {
                    param.args[0] = View.INVISIBLE;
                }
            }
        });

        // 3. Главный хук отрисовки корневого контейнера (100% обход R8 и ART)
        XposedBridge.hookAllMethods(ViewGroup.class, "dispatchDraw", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                ViewGroup vg = (ViewGroup) param.thisObject;
                // Работаем только на самом верхнем корневом контейнере окна
                if (vg.getParent() instanceof ViewGroup) return;

                Context ctx = vg.getContext();
                if (ctx == null) return;

                if (!receiverRegistered) {
                    registerReceiver(ctx.getApplicationContext());
                }

                processLockscreen(vg);
            }
        });
    }

    private static void registerReceiver(Context context) {
        if (receiverRegistered || context == null) return;
        receiverRegistered = true;
        try {
            IntentFilter filter = new IntentFilter("com.sixstic.customui.SETTINGS_CHANGED");
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    if (intent != null && intent.hasExtra("ls_clock_align")) {
                        syncDateEnabled = intent.getBooleanExtra("ls_sync_date", syncDateEnabled);
                        hideLockEnabled = intent.getBooleanExtra("ls_hide_lock", hideLockEnabled);
                        clockAlign = intent.getIntExtra("ls_clock_align", clockAlign);
                        offsetXdp = intent.getFloatExtra("ls_offset_x", offsetXdp);
                        offsetYdp = intent.getFloatExtra("ls_offset_y", offsetYdp);
                        XposedBridge.log("BetterLinage: Live update received! Align=" + clockAlign);
                    } else {
                        reloadPrefs();
                    }
                }
            };
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(receiver, filter);
            }
            XposedBridge.log("BetterLinage: Receiver registered successfully!");
        } catch (Throwable t) {
            XposedBridge.log("BetterLinage Receiver error: " + t.getMessage());
        }
    }

    private static void processLockscreen(ViewGroup root) {
        Context context = root.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        float scaledDensity = context.getResources().getDisplayMetrics().scaledDensity;

        float largeThresholdPx = 32f * scaledDensity;
        float statusBarLimitPx = 42f * density;
        float sidePaddingPx = 24f * density;
        float screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        float bottomLimitPx = context.getResources().getDisplayMetrics().heightPixels * 0.85f;

        // 1. Скрытие замка
        int newLockId = context.getResources().getIdentifier("device_entry_icon_view", "id", "com.android.systemui");
        int oldLockId = context.getResources().getIdentifier("lock_icon_view", "id", "com.android.systemui");
        if (newLockId != 0) {
            View v = root.findViewById(newLockId);
            if (v != null) handleLockIcon(v);
        }
        if (oldLockId != 0) {
            View v = root.findViewById(oldLockId);
            if (v != null) handleLockIcon(v);
        }

        // 2. Сбор текстов локскрина (игнорируя уведомления)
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

        // 3. Двигаем часы
        float clockShift = calculateShiftX(clockTv, clockAlign, offsetXpx, screenWidth, sidePaddingPx);
        if (Math.abs(clockTv.getTranslationX() - clockShift) > 0.5f) {
            clockTv.setTranslationX(clockShift);
        }
        if (Math.abs(clockTv.getTranslationY() - offsetYpx) > 0.5f) {
            clockTv.setTranslationY(offsetYpx);
        }

        // 4. Синхронизация и движение даты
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
                if (Math.abs(tv.getTranslationX() - dateShift) > 0.5f) {
                    tv.setTranslationX(dateShift);
                }
                if (Math.abs(tv.getTranslationY() - offsetYpx) > 0.5f) {
                    tv.setTranslationY(offsetYpx);
                }

                if (syncDateEnabled) {
                    if (!"ios8_synced_date".equals(tv.getTag())) tv.setTag("ios8_synced_date");
                    if (tv.getCurrentTextColor() != liveColor) tv.setTextColor(liveColor);
                    if (tv.getPaint() != null && tv.getPaint().getColor() != liveColor) tv.getPaint().setColor(liveColor);
                    if (liveFont != null && tv.getTypeface() != liveFont) tv.setTypeface(liveFont);
tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
if (tv.getAlpha() > 0.2f && tv.getAlpha() < 0.95f) tv.setAlpha(1.0f);
}
}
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
