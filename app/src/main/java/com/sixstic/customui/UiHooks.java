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
import android.view.ViewTreeObserver;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

public class UiHooks {

    public static volatile int currentClockColor = Color.TRANSPARENT;
    public static volatile Typeface currentClockFont = null;
    public static volatile float targetClockX = 0f;
    public static volatile float targetClockY = 0f;

    private static volatile long lastScanMs = 0L;
    private static volatile WeakReference<TextView> cachedClockRef = new WeakReference<>(null);
    private static final List<WeakReference<TextView>> cachedDateRefs = new ArrayList<>();
    private static volatile WeakReference<View> cachedLockRef = new WeakReference<>(null);

    public static void forceRefreshNow() {
        lastScanMs = 0L;
    }

    public static void attachDynamicDateSync(final ViewGroup root) {
        if ("syncdate_attached".equals(root.getTag())) return;
        root.setTag("syncdate_attached");
        final Context context = root.getContext();

        final float density = context.getResources().getDisplayMetrics().density;
        final float minClockSizePx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 22f, context.getResources().getDisplayMetrics());
        final float statusBarLimitPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 42f, context.getResources().getDisplayMetrics());
        final float sidePaddingPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 24f, context.getResources().getDisplayMetrics());

        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                long now = System.currentTimeMillis();
                TextView clockTv = cachedClockRef.get();

                // Полный обход дерева делаем не чаще 1 раза в 250 мс (или сразу при смене настроек)
                if (clockTv == null || !clockTv.isShown() || (now - lastScanMs > 250L)) {
                    lastScanMs = now;
                    int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
                    float bottomLimitPx = screenHeight * 0.85f;

                    cachedLockRef = new WeakReference<>(findLockIconInRoot(root, context));

                    List<TextView> visibleTexts = new ArrayList<>();
                    collectVisibleTextViews(root, visibleTexts);

                    TextView foundClock = null;
                    float maxTextSize = 0f;

                    for (TextView tv : visibleTexts) {
                        int[] loc = new int[2];
                        tv.getLocationOnScreen(loc);
                        float topY = loc[1] - tv.getTranslationY();
                        if (topY <= statusBarLimitPx || topY >= bottomLimitPx) continue;

                        String resName = getResName(tv);
                        boolean isClockId = resName.contains("clock") && !resName.contains("status");

                        if ((tv.getTextSize() >= minClockSizePx || isClockId) && tv.getTextSize() > maxTextSize) {
                            maxTextSize = tv.getTextSize();
                            foundClock = tv;
                        }
                    }

                    cachedClockRef = new WeakReference<>(foundClock);
                    cachedDateRefs.clear();

                    if (foundClock != null) {
                        for (TextView tv : visibleTexts) {
                            if (tv == foundClock || tv.getTextSize() >= foundClock.getTextSize()) continue;
                            int[] loc = new int[2];
                            tv.getLocationOnScreen(loc);
                            float baseTopY = loc[1] - tv.getTranslationY();
                            if (baseTopY > statusBarLimitPx && baseTopY < bottomLimitPx) {
                                cachedDateRefs.add(new WeakReference<>(tv));
                            }
                        }
                    }
                    clockTv = foundClock;
                }

                // Скрытие замка без нагрузки
                View lockView = cachedLockRef.get();
                if (lockView != null) {
                    applyLockState(lockView);
                }

                if (clockTv == null || !clockTv.isShown()) return true;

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
                int liveColor = resolveLiveClockColor(clockTv.getContext(), paintColor);
                Typeface liveFont = clockTv.getTypeface();

                currentClockColor = liveColor;
                if (liveFont != null) currentClockFont = liveFont;

                for (int i = 0; i < cachedDateRefs.size(); i++) {
                    TextView tv = cachedDateRefs.get(i).get();
                    if (tv == null || !tv.isShown()) continue;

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
                return true;
            }
        });
    }
    public static void attachStatusBarSync(final ViewGroup statusBarRoot) {
        if ("ios8_sb_attached".equals(statusBarRoot.getTag())) return;
        statusBarRoot.setTag("ios8_sb_attached");
        final Context context = statusBarRoot.getContext();
        final float density = context.getResources().getDisplayMetrics().density;

        statusBarRoot.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            private long lastSbScan = 0L;
            private WeakReference<View> clockRef = new WeakReference<>(null);
            private WeakReference<View> leftRef = new WeakReference<>(null);
            private WeakReference<View> wifiRef = new WeakReference<>(null);

            @Override
            public boolean onPreDraw() {
                long now = System.currentTimeMillis();
                if (now - lastSbScan > 500L) {
                    lastSbScan = now;
                    clockRef = new WeakReference<>(findViewByResName(statusBarRoot, "clock"));
                    leftRef = new WeakReference<>(findViewByResName(statusBarRoot, "status_bar_left_side"));
                    View w = findViewByResName(statusBarRoot, "wifi_combo");
                    if (w == null) w = findViewByResName(statusBarRoot, "wifi_group");
                    wifiRef = new WeakReference<>(w);
                }

                View clockView = clockRef.get();
                View leftSide = leftRef.get();
                View wifiView = wifiRef.get();

                if (!XposedInit.ios8StatusBarEnabled) {
                    resetMovedView(clockView);
                    resetMovedView(leftSide);
                    resetMovedView(wifiView);
                    return true;
                }

                float barWidth = statusBarRoot.getWidth();
                if (barWidth <= 0) return true;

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
                return true;
            }
        });
    }

    public static void attachLauncherDockSync(final ViewGroup hotseat) {
        if ("ios16_dock_attached".equals(hotseat.getTag())) return;
        hotseat.setTag("ios16_dock_attached");
        final float density = hotseat.getContext().getResources().getDisplayMetrics().density;

        hotseat.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!XposedInit.iosDockEnabled) {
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

    private static void collectVisibleTextViews(View v, List<TextView> out) {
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
