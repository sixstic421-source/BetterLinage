package com.sixstic.customui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

public class UiHooks {

    public static volatile int currentClockColor = Color.TRANSPARENT;
    public static volatile Typeface currentClockFont = null;
    public static volatile float targetClockX = 0f;
    public static volatile float targetClockY = 0f;

    private static volatile WeakReference<TextView> clockRef = new WeakReference<>(null);
    private static final List<WeakReference<TextView>> dateRefs = new ArrayList<>();
    private static volatile WeakReference<View> lockRef = new WeakReference<>(null);
    private static volatile WeakReference<ViewGroup> statusBarRef = new WeakReference<>(null);
    private static volatile WeakReference<ViewGroup> hotseatRef = new WeakReference<>(null);

    public static void applyAllCachedNow() {
        TextView clock = clockRef.get();
        if (clock != null) {
            clock.post(new Runnable() {
                @Override
                public void run() {
                    updateLockscreenElements();
                }
            });
        }
        ViewGroup sb = statusBarRef.get();
        if (sb != null) {
            sb.post(new Runnable() {
                @Override
                public void run() {
                    updateStatusBarElements();
                }
            });
        }
        ViewGroup hs = hotseatRef.get();
        if (hs != null) {
            hs.post(new Runnable() {
                @Override
                public void run() {
                    updateLauncherDock();
                }
            });
        }
    }

    public static void onSystemUiTextLayout(TextView tv) {
        if (tv == null || tv.getWidth() <= 0 || tv.getVisibility() != View.VISIBLE) return;
        Context ctx = tv.getContext();
        if (ctx == null || !"com.android.systemui".equals(ctx.getPackageName())) return;

        String resName = getResName(tv);

        // 1. Часы статус-бара
        if ("clock".equals(resName)) {
            View root = tv.getRootView();
            if (root instanceof ViewGroup) {
                View sb = findViewByResName(root, "status_bar");
                statusBarRef = new WeakReference<>(sb instanceof ViewGroup ? (ViewGroup) sb : (ViewGroup) root);
                updateStatusBarElements();
            }
            return;
        }

        // 2. Отсекаем клавиатуру PIN, уведомления и шторку
        if (isExcludedTree(tv)) return;

        CharSequence cs = tv.getText();
        if (cs == null) return;
        String text = cs.toString().trim();
        if (text.length() <= 1) return;

        float density = ctx.getResources().getDisplayMetrics().density;
        float minClockSizePx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 22f, ctx.getResources().getDisplayMetrics());
        float statusBarLimitPx = 42f * density;
        float bottomLimitPx = ctx.getResources().getDisplayMetrics().heightPixels * 0.70f;

        int[] loc = new int[2];
        tv.getLocationOnScreen(loc);
        float baseTopY = loc[1] - tv.getTranslationY();
        if (baseTopY <= statusBarLimitPx || baseTopY >= bottomLimitPx) return;

        boolean hasTimeColon = text.contains(":") && text.length() <= 8;
        boolean isClockId = resName.contains("clock") && !resName.contains("status");

        // Если это главные часы локскрина
        if ((hasTimeColon || isClockId) && tv.getTextSize() >= minClockSizePx) {
            clockRef = new WeakReference<>(tv);
            View root = tv.getRootView();
            if (root instanceof ViewGroup) {
                View lock = findLockIconInRoot((ViewGroup) root, ctx);
                if (lock != null) lockRef = new WeakReference<>(lock);
            }
            updateLockscreenElements();
            return;
        }

        // Если это дата рядом с часами
        TextView currentClock = clockRef.get();
        if (currentClock != null && currentClock.isShown() && tv != currentClock && tv.getTextSize() < currentClock.getTextSize()) {
            int[] cLoc = new int[2];
            currentClock.getLocationOnScreen(cLoc);
            float clockBaseY = cLoc[1] - currentClock.getTranslationY();
            if (Math.abs(baseTopY - clockBaseY) < (160f * density)) {
                addDateRefIfAbsent(tv);
                updateLockscreenElements();
            }
        }
    }

    private static void addDateRefIfAbsent(TextView tv) {
        for (int i = dateRefs.size() - 1; i >= 0; i--) {
            TextView existing = dateRefs.get(i).get();
            if (existing == null) {
                dateRefs.remove(i);
            } else if (existing == tv) {
                return;
            }
        }
        dateRefs.add(new WeakReference<>(tv));
    }

    private static void updateLockscreenElements() {
        View lockView = lockRef.get();
        if (lockView != null) {
            applyLockState(lockView);
        }

        TextView clockTv = clockRef.get();
        if (clockTv == null || !clockTv.isShown() || clockTv.getWidth() <= 0) return;

        Context context = clockTv.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        float sidePaddingPx = 24f * density;
        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;

        float offsetXpx = XposedInit.offsetXdp * density;
        float offsetYpx = XposedInit.offsetYdp * density;

        float clockShiftX = calculateShiftX(clockTv, XposedInit.clockAlign, offsetXpx, screenWidth, sidePaddingPx);
        targetClockX = clockShiftX;
        targetClockY = offsetYpx;
        if (!"ios8_main_clock".equals(clockTv.getTag())) {
            clockTv.setTag("ios8_main_clock");
        }
        applyTranslation(clockTv, clockShiftX, offsetYpx);

        int paintColor = (clockTv.getPaint() != null) ? clockTv.getPaint().getColor() : clockTv.getCurrentTextColor();
        int liveColor = resolveLiveClockColor(context, paintColor);
        Typeface liveFont = clockTv.getTypeface();

        currentClockColor = liveColor;
        if (liveFont != null) currentClockFont = liveFont;

        for (int i = dateRefs.size() - 1; i >= 0; i--) {
            TextView tv = dateRefs.get(i).get();
            if (tv == null) {
                dateRefs.remove(i);
                continue;
            }
            if (!tv.isShown()) continue;

            float dateShiftX = calculateShiftX(tv, XposedInit.clockAlign, offsetXpx, screenWidth, sidePaddingPx);
            applyTranslation(tv, dateShiftX, offsetYpx);

            if (XposedInit.syncDateEnabled) {
                if (!"ios8_synced_date".equals(tv.getTag())) {
                    tv.setTag("ios8_synced_date");
                    tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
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
                if (tv.getAlpha() < 0.95f && tv.getAlpha() > 0.2f) {
                    tv.setAlpha(1.0f);
                }
            } else if ("ios8_synced_date".equals(tv.getTag())) {
                tv.setTag(null);
            }
        }
    }
    private static void updateStatusBarElements() {
        ViewGroup sb = statusBarRef.get();
        if (sb == null || sb.getWidth() <= 0) return;

        View clockView = findViewByResName(sb, "clock");
        View leftSide = findViewByResName(sb, "status_bar_left_side");
        View wifiView = findViewByResName(sb, "wifi_combo");
        if (wifiView == null) wifiView = findViewByResName(sb, "wifi_group");

        if (!XposedInit.ios8StatusBarEnabled) {
            resetMovedView(clockView);
            resetMovedView(leftSide);
            resetMovedView(wifiView);
            return;
        }

        float barWidth = sb.getWidth();
        float density = sb.getContext().getResources().getDisplayMetrics().density;

        if (clockView != null && clockView.getVisibility() == View.VISIBLE && clockView.getWidth() > 0) {
            if (!"ios8_sb_moved".equals(clockView.getTag())) clockView.setTag("ios8_sb_moved");
            int[] loc = new int[2];
            clockView.getLocationOnScreen(loc);
            float baseLeft = loc[0] - clockView.getTranslationX();
            float centerShift = ((barWidth - clockView.getWidth()) / 2f) - baseLeft;
            applyTranslation(clockView, centerShift, 0f);
        }

        if (wifiView != null && wifiView.getVisibility() == View.VISIBLE && wifiView.getWidth() > 0) {
            if (!"ios8_sb_moved".equals(wifiView.getTag())) wifiView.setTag("ios8_sb_moved");
            int[] wifiLoc = new int[2];
            wifiView.getLocationOnScreen(wifiLoc);
            float wifiBaseLeft = wifiLoc[0] - wifiView.getTranslationX();
            float targetLeft = 14f * density;
            applyTranslation(wifiView, targetLeft - wifiBaseLeft, 0f);

            if (leftSide != null && leftSide != clockView) {
                if (!"ios8_sb_moved".equals(leftSide.getTag())) leftSide.setTag("ios8_sb_moved");
                float notifShift = wifiView.getWidth() + (6f * density);
                applyTranslation(leftSide, notifShift, 0f);
            }
        }
    }

    public static void onLauncherTextLayout(TextView tv) {
        if (tv == null) return;
        View root = tv.getRootView();
        if (root instanceof ViewGroup) {
            View hs = findViewByResName(root, "hotseat");
            if (hs instanceof ViewGroup) {
                hotseatRef = new WeakReference<>((ViewGroup) hs);
                updateLauncherDock();
            }
        }
    }

    private static void updateLauncherDock() {
        ViewGroup hotseat = hotseatRef.get();
        if (hotseat == null) return;

        if (!XposedInit.iosDockEnabled) {
            if (hotseat.getBackground() instanceof GradientDrawable) {
                hotseat.setBackground(null);
            }
            return;
        }

        if (!(hotseat.getBackground() instanceof GradientDrawable)) {
            float density = hotseat.getContext().getResources().getDisplayMetrics().density;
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

    private static View findLockIconInRoot(ViewGroup root, Context context) {
        String[] lockIds = {"device_entry_icon_view", "lock_icon_view"};
        for (String name : lockIds) {
            int id = context.getResources().getIdentifier(name, "id", "com.android.systemui");
            if (id != 0) {
                View lockView = root.findViewById(id);
                if (lockView != null) return lockView;
            }
        }
        return null;
    }

    private static void applyLockState(View lockView) {
        if (XposedInit.hideLockEnabled) {
            if (!"ios8_hidden_lock".equals(lockView.getTag())) lockView.setTag("ios8_hidden_lock");
            if (lockView.getVisibility() == View.VISIBLE) lockView.setVisibility(View.INVISIBLE);
            if (lockView.getAlpha() != 0f) lockView.setAlpha(0f);
        } else if ("ios8_hidden_lock".equals(lockView.getTag())) {
            lockView.setTag(null);
            lockView.setVisibility(View.VISIBLE);
            lockView.setAlpha(1f);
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

    private static String getResName(View v) {
        int id = v.getId();
        if (id == View.NO_ID || id <= 0) return "";
        try {
            return v.getResources().getResourceEntryName(id);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static View findViewByResName(View root, String resName) {
        if (root == null) return null;
        Context ctx = root.getContext();
        int id = ctx.getResources().getIdentifier(resName, "id", ctx.getPackageName());
        return id != 0 ? root.findViewById(id) : null;
    }

    private static int resolveLiveClockColor(Context ctx, int rawColor) {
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

    private static boolean isExcludedTree(View v) {
        View curr = v;
        int depth = 0;
        while (curr != null && depth < 8) {
            String resName = getResName(curr);
            if (!resName.isEmpty()) {
                if (resName.contains("notification")
                        || resName.contains("qs_")
                        || resName.contains("quick_settings")
                        || resName.contains("bouncer")
                        || resName.contains("pin_")
                        || resName.contains("password")
                        || resName.contains("pattern")
                        || resName.contains("keyguard_message")
                        || resName.contains("emergency")
                        || resName.contains("volume")) {
                    return true;
                }
            }
            if (curr.getParent() instanceof View) {
                curr = (View) curr.getParent();
                depth++;
            } else {
                break;
            }
        }
        return false;
    }
}
