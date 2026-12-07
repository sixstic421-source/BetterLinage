package com.sixstic.customui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class XposedInit implements IXposedHookLoadPackage {

    private static final String PACKAGE_SELF = "com.sixstic.customui";
    private static final String PREFS_NAME = "sixstic_lineage_prefs";
    private static final String ACTION_SETTINGS = "com.sixstic.customui.SETTINGS_CHANGED";
    private static final String ACTION_REQUEST_SETTINGS = "com.sixstic.customui.REQUEST_SETTINGS";

    private static volatile int currentClockColor = Color.TRANSPARENT;
    private static volatile Typeface currentClockFont = null;

    // Настройки модуля
    private static volatile boolean syncDateEnabled = true;
    private static volatile boolean hideLockEnabled = false;
    private static volatile int clockAlign = 0; // 0 = Слева, 1 = По центру, 2 = Справа
    private static volatile float offsetXdp = 0f;
    private static volatile float offsetYdp = 0f;
    private static volatile boolean ios8StatusBarEnabled = false;
    private static volatile boolean iosDockEnabled = false;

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
            XposedBridge.log("BetterLinage: Active in SystemUI (SyncDateHook base)");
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
        // 1. Блокируем перезапись цвета и шрифта у даты (из оригинального SyncDateHook)
        XposedBridge.hookAllMethods(TextView.class, "setTextColor", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.thisObject instanceof TextView) {
                    TextView tv = (TextView) param.thisObject;
                    if (syncDateEnabled && "ios8_synced_date".equals(tv.getTag()) && currentClockColor != Color.TRANSPARENT) {
                        if (param.args.length == 1 && param.args[0] instanceof Integer) {
                            param.args[0] = currentClockColor;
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
                    if (syncDateEnabled && "ios8_synced_date".equals(tv.getTag()) && currentClockFont != null) {
                        if (param.args.length >= 1) {
                            param.args[0] = currentClockFont;
                        }
                    }
                }
            }
        });

        // 2. Защита скрытой иконки замка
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

        // 3. Хук на экран блокировки (рабочие XML-классы из SyncDateHook)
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
                            if (!receiverRegistered && vg.getContext() != null) {
                                registerReceiver(vg.getContext().getApplicationContext());
                            }
                            attachDynamicDateSync(vg);
                        }
                    }
                });
                XposedBridge.log("BetterLinage: Hooked " + clsName);
            } catch (Throwable t) {
                XposedBridge.log("BetterLinage: Skip " + clsName + " (" + t.getMessage() + ")");
            }
        }

        // 4. Хук на статус-бар (XML-классы статус-бара не обфусцируются R8)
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
                            if (!receiverRegistered && vg.getContext() != null) {
                                registerReceiver(vg.getContext().getApplicationContext());
                            }
                            attachStatusBarSync(vg);
                        }
                    }
                });
                XposedBridge.log("BetterLinage: Hooked " + clsName);
            } catch (Throwable ignored) {
            }
        }
    }

    private void hookLauncher(ClassLoader classLoader) {
        String[] hotseatClasses = {
                "com.android.launcher3.Hotseat"
        };

        for (String clsName : hotseatClasses) {
            try {
                Class<?> clazz = XposedHelpers.findClass(clsName, classLoader);
                XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof ViewGroup) {
                            ViewGroup hotseat = (ViewGroup) param.thisObject;
                            if (!receiverRegistered && hotseat.getContext() != null) {
                                registerReceiver(hotseat.getContext().getApplicationContext());
                            }
                            attachLauncherDockSync(hotseat);
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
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
                        XposedBridge.log("BetterLinage: Live settings received! align=" + clockAlign + " x=" + offsetXdp + " y=" + offsetYdp);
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

            Intent req = new Intent(ACTION_REQUEST_SETTINGS);
            req.setPackage(PACKAGE_SELF);
            context.sendBroadcast(req);
        } catch (Throwable t) {
            receiverRegistered = false;
            XposedBridge.log("BetterLinage Receiver error: " + t.getMessage());
        }
    }

    private void attachDynamicDateSync(final ViewGroup root) {
        if ("syncdate_attached".equals(root.getTag())) return;
        root.setTag("syncdate_attached");
        final Context context = root.getContext();

        final float density = context.getResources().getDisplayMetrics().density;
        final float largeThresholdPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 32f, context.getResources().getDisplayMetrics());
        final float statusBarLimitPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 42f, context.getResources().getDisplayMetrics());
        final float sidePaddingPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 24f, context.getResources().getDisplayMetrics());

        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
                int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
                float bottomLimitPx = screenHeight * 0.85f;

                handleLockIconInRoot(root, context);

                List<TextView> visibleTexts = new ArrayList<>();
                collectVisibleTextViews(root, visibleTexts);

                TextView clockTv = null;
                float maxTextSize = 0f;

                for (TextView tv : visibleTexts) {
                    if (tv.getTextSize() > largeThresholdPx && tv.getTextSize() > maxTextSize) {
                        maxTextSize = tv.getTextSize();
                        clockTv = tv;
                    }
                }

                if (clockTv == null) return true;

                float offsetXpx = offsetXdp * density;
                float offsetYpx = offsetYdp * density;

                float clockShiftX = calculateShiftX(clockTv, clockAlign, offsetXpx, screenWidth, sidePaddingPx);
                applyTranslation(clockTv, clockShiftX, offsetYpx);

                int paintColor = (clockTv.getPaint() != null) ? clockTv.getPaint().getColor() : clockTv.getCurrentTextColor();
                int liveColor = resolveLiveClockColor(clockTv.getContext(), paintColor);
                Typeface liveFont = clockTv.getTypeface();

                currentClockColor = liveColor;
                if (liveFont != null) {
                    currentClockFont = liveFont;
                }

                for (TextView tv : visibleTexts) {
                    if (tv == clockTv) continue;
                    if (tv.getTextSize() >= largeThresholdPx) continue;

                    int[] loc = new int[2];
                    tv.getLocationOnScreen(loc);
                    float baseTopY = loc[1] - tv.getTranslationY();

                    if (baseTopY > statusBarLimitPx && baseTopY < bottomLimitPx) {
                        float dateShiftX = calculateShiftX(tv, clockAlign, offsetXpx, screenWidth, sidePaddingPx);
                        applyTranslation(tv, dateShiftX, offsetYpx);

                        if (syncDateEnabled) {
                            if (!"ios8_synced_date".equals(tv.getTag())) {
                                tv.setTag("ios8_synced_date");
                            }
                            if (tv.getCurrentTextColor() != liveColor) {
                                tv.setTextColor(liveColor);
                            }
                            if (tv.getPaint() != null && tv.getPaint().getColor() != liveColor) {
                                tv.getPaint().setColor(liveColor);
                            }
                            if (liveFont != null && tv.getTypeface() != liveFont) {
                                tv.setTypeface(liveFont);
                            }
                            tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
                            if (tv.getAlpha() < 0.95f && tv.getAlpha() > 0.2f) {
                                tv.setAlpha(1.0f);
                            }
                        } else if ("ios8_synced_date".equals(tv.getTag())) {
                            tv.setTag(null);
                        }
                    }
                }
                return true;
            }
        });
    }

    private void attachStatusBarSync(final ViewGroup statusBarRoot) {
        if ("ios8_sb_attached".equals(statusBarRoot.getTag())) return;
        statusBarRoot.setTag("ios8_sb_attached");
        final Context context = statusBarRoot.getContext();
        final float density = context.getResources().getDisplayMetrics().density;

        statusBarRoot.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                View clockView = findViewByResName(statusBarRoot, "clock");
                View leftSide = findViewByResName(statusBarRoot, "status_bar_left_side");
                View wifiView = findViewByResName(statusBarRoot, "wifi_combo");
                if (wifiView == null) wifiView = findViewByResName(statusBarRoot, "wifi_group");

                if (!ios8StatusBarEnabled) {
                    resetMovedView(clockView);
                    resetMovedView(leftSide);
                    resetMovedView(wifiView);
                    return true;
                }

                float barWidth = statusBarRoot.getWidth();
                if (barWidth <= 0) return true;

                if (clockView != null && clockView.getVisibility() == View.VISIBLE && clockView.getWidth() > 0) {
                    clockView.setTag("ios8_sb_moved");
                    int[] loc = new int[2];
                    clockView.getLocationOnScreen(loc);
                    float baseLeft = loc[0] - clockView.getTranslationX();
                    float centerShift = ((barWidth - clockView.getWidth()) / 2f) - baseLeft;
                    applyTranslation(clockView, centerShift, 0f);
                }

                if (wifiView != null && wifiView.getVisibility() == View.VISIBLE && wifiView.getWidth() > 0) {
                    wifiView.setTag("ios8_sb_moved");
                    int[] wifiLoc = new int[2];
                    wifiView.getLocationOnScreen(wifiLoc);
                    float wifiBaseLeft = wifiLoc[0] - wifiView.getTranslationX();
                    float targetLeft = 14f * density;
                    applyTranslation(wifiView, targetLeft - wifiBaseLeft, 0f);

                    if (leftSide != null && leftSide != clockView) {
                        leftSide.setTag("ios8_sb_moved");
                        float notifShift = wifiView.getWidth() + (6f * density);
                        applyTranslation(leftSide, notifShift, 0f);
                    }
                }
                return true;
            }
        });
    }

    private void attachLauncherDockSync(final ViewGroup hotseat) {
        if ("ios16_dock_attached".equals(hotseat.getTag())) return;
        hotseat.setTag("ios16_dock_attached");
        final float density = hotseat.getContext().getResources().getDisplayMetrics().density;

        hotseat.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!iosDockEnabled) {
                    if (hotseat.getBackground() instanceof GradientDrawable) {
                        hotseat.setBackground(null);
                    }
                    return true;
                }

                if (!(hotseat.getBackground() instanceof GradientDrawable)) {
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
                return true;
            }
        });
    }

    private void handleLockIconInRoot(ViewGroup root, Context context) {
        String[] lockIds = {"device_entry_icon_view", "lock_icon_view"};
        for (String name : lockIds) {
            int id = context.getResources().getIdentifier(name, "id", "com.android.systemui");
            if (id != 0) {
                View lockView = root.findViewById(id);
                if (lockView != null) {
                    if (hideLockEnabled) {
                        if (!"ios8_hidden_lock".equals(lockView.getTag())) lockView.setTag("ios8_hidden_lock");
                        if (lockView.getVisibility() == View.VISIBLE) lockView.setVisibility(View.INVISIBLE);
                        if (lockView.getAlpha() != 0f) lockView.setAlpha(0f);
                    } else if ("ios8_hidden_lock".equals(lockView.getTag())) {
                        lockView.setTag(null);
                        lockView.setVisibility(View.VISIBLE);
                        lockView.setAlpha(1f);
                    }
                }
            }
        }
    }

    private static void resetMovedView(View v) {
        if (v != null && "ios8_sb_moved".equals(v.getTag())) {
            v.setTag(null);
            applyTranslation(v, 0f, 0f);
        }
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

    private static View findViewByResName(View root, String resName) {
        if (root == null) return null;
        Context ctx = root.getContext();
        int id = ctx.getResources().getIdentifier(resName, "id", ctx.getPackageName());
        return id != 0 ? root.findViewById(id) : null;
    }

    private int resolveLiveClockColor(Context ctx, int rawColor) {
        int r = Color.red(rawColor);
        int g = Color.green(rawColor);
        int b = Color.blue(rawColor);
        if (Math.abs(r - g) < 6 && Math.abs(g - b) < 6 && r < 230) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    return ctx.getColor(android.R.color.system_accent1_100);
                } catch (Throwable ignored) {
                }
            }
            TypedArray ta = ctx.obtainStyledAttributes(new int[]{android.R.attr.colorPrimary});
            int accent = ta.getColor(0, Color.WHITE);
            ta.recycle();
            return accent;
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

    private void collectVisibleTextViews(View v, List<TextView> out) {
        if (v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) return;
        if (isNotificationOrQs(v)) return;

        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            if (tv.getText() != null && tv.getText().toString().trim().length() > 0 && tv.getWidth() > 0) {
                out.add(tv);
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectVisibleTextViews(vg.getChildAt(i), out);
            }
        }
    }
}
