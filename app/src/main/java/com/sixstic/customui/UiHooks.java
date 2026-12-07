package com.sixstic.customui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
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
    private static volatile WeakReference<TextView> clockRef = new WeakReference<>(null);
    private static final List<WeakReference<TextView>> dateRefs = new ArrayList<>();
    private static final List<WeakReference<ImageView>> dateIconRefs = new ArrayList<>();
    private static volatile WeakReference<View> lockRef = new WeakReference<>(null);
    private static volatile WeakReference<View> sbClockRef = new WeakReference<>(null);
    private static volatile WeakReference<View> sbLeftRef = new WeakReference<>(null);
    private static volatile WeakReference<View> sbWifiRef = new WeakReference<>(null);

    public static void forceRefreshNow() {
        lastScanMs = 0L;
    }

    public static void attachOptimizedSystemUi(final ViewGroup root) {
        if (root == null || !"com.android.systemui".equals(root.getContext().getPackageName())) return;
        if ("bl_attached".equals(root.getTag())) return;
        root.setTag("bl_attached");

        final Context context = root.getContext();
        final float density = context.getResources().getDisplayMetrics().density;
        final float minClockSizePx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 22f, context.getResources().getDisplayMetrics());
        final float statusBarLimitPx = 42f * density;
        final float sidePaddingPx = 24f * density;

        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                long now = System.currentTimeMillis();
                TextView clockTv = clockRef.get();

                if (now - lastScanMs > 350L) {
                    lastScanMs = now;
                    int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
                    float bottomLimitPx = screenHeight * 0.70f;

                    View foundLock = findLockIconInRoot(root, context);
                    lockRef = new WeakReference<>(foundLock);

                    View sb = findViewByResName(root, "status_bar");
                    View sbContainer = sb != null ? sb : root;
                    sbClockRef = new WeakReference<>(findViewByResName(sbContainer, "clock"));
                    sbLeftRef = new WeakReference<>(findViewByResName(sbContainer, "status_bar_left_side"));
                    View w = findViewByResName(sbContainer, "wifi_combo");
                    if (w == null) w = findViewByResName(sbContainer, "wifi_group");
                    sbWifiRef = new WeakReference<>(w);

                    List<TextView> visibleTexts = new ArrayList<>();
                    List<ImageView> visibleIcons = new ArrayList<>();
                    collectKeyguardElements(root, visibleTexts, visibleIcons, foundLock);

                    TextView foundClock = null;
                    float maxTextSize = 0f;

                    for (TextView tv : visibleTexts) {
                        int[] loc = new int[2];
                        tv.getLocationOnScreen(loc);
                        float topY = loc[1] - tv.getTranslationY();
                        if (topY <= statusBarLimitPx || topY >= bottomLimitPx) continue;

                        String text = tv.getText() != null ? tv.getText().toString().trim() : "";
                        String resName = getResName(tv);
                        boolean hasTimeColon = text.contains(":") && text.length() <= 8;
                        boolean isClockId = resName.contains("clock") && !resName.contains("status");

                        if ((hasTimeColon || isClockId) && tv.getTextSize() >= minClockSizePx && tv.getTextSize() > maxTextSize) {
                            maxTextSize = tv.getTextSize();
                            foundClock = tv;
                        }
                    }

                    clockRef = new WeakReference<>(foundClock);
                    dateRefs.clear();
                    dateIconRefs.clear();

                    if (foundClock != null) {
                        int[] cLoc = new int[2];
                        foundClock.getLocationOnScreen(cLoc);
                        float clockBaseY = cLoc[1] - foundClock.getTranslationY();

                        for (TextView tv : visibleTexts) {
                            if (tv == foundClock || tv.getTextSize() >= foundClock.getTextSize()) continue;
                            int[] loc = new int[2];
                            tv.getLocationOnScreen(loc);
                            float baseTopY = loc[1] - tv.getTranslationY();
                            if (baseTopY > statusBarLimitPx && Math.abs(baseTopY - clockBaseY) < (160f * density)) {
                                dateRefs.add(new WeakReference<>(tv));
                            }
                        }

                        // Ищем иконки рядом с датой (DND, будильник, погода и т.д.)
                        for (ImageView iv : visibleIcons) {
                            String resName = getResName(iv);
                            if (resName.contains("udfps") || resName.contains("fingerprint") || resName.contains("carrier")) {
                                continue;
                            }
                            int[] loc = new int[2];
                            iv.getLocationOnScreen(loc);
                            float baseTopY = loc[1] - iv.getTranslationY();
                            if (baseTopY > statusBarLimitPx
                                    && Math.abs(baseTopY - clockBaseY) < (160f * density)
                                    && iv.getWidth() > 0 && iv.getWidth() < (40f * density)
                                    && iv.getHeight() > 0 && iv.getHeight() < (40f * density)) {
                                dateIconRefs.add(new WeakReference<>(iv));
                            }
                        }
                    }
                    clockTv = foundClock;
                }

                updateStatusBarFast(root.getWidth(), density);

                View lockView = lockRef.get();
                if (lockView != null) {
                    applyLockState(lockView);
                }

                if (clockTv == null || !clockTv.isShown() || clockTv.getWidth() <= 0) return true;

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

                // Считаем ширину активных иконок заранее, чтобы при выравнивании по центру/справа сдвинуть дату
                float gapDateToIcon = 8f * density;
                float iconSpacing = 5f * density;
                List<ImageView> activeIcons = new ArrayList<>();
                float totalIconsBlockWidth = 0f;

                for (int i = 0; i < dateIconRefs.size(); i++) {
                    ImageView iv = dateIconRefs.get(i).get();
                    if (iv != null && iv.isShown() && iv.getWidth() > 0) {
                        activeIcons.add(iv);
                        totalIconsBlockWidth += iv.getWidth();
                    }
                }
                if (!activeIcons.isEmpty()) {
                    totalIconsBlockWidth += iconSpacing * (activeIcons.size() - 1) + gapDateToIcon;
                }

                TextView primaryDateTv = null;
                float primaryDateVisualRightX = 0f;
                float primaryDateCenterY = 0f;

                for (int i = 0; i < dateRefs.size(); i++) {
                    TextView tv = dateRefs.get(i).get();
                    if (tv == null || !tv.isShown()) continue;

                    float dateShiftX = calculateShiftX(tv, XposedInit.clockAlign, offsetXpx, screenWidth, sidePaddingPx);

                    // Если есть иконки напротив основной даты:
                    // При выравнивании по центру (1) сдвигаем дату чуть влево на половину ширины иконок, чтобы блок [Дата + Иконки] был ровно по центру.
                    // При выравнивании справа (2) сдвигаем дату влево на всю ширину иконок, чтобы иконки встали справа у края.
                    if (primaryDateTv == null && !activeIcons.isEmpty()) {
                        if (XposedInit.clockAlign == 1) {
                    // Если есть иконки напротив основной даты:
                    // При выравнивании по центру (1) сдвигаем дату чуть влево на половину ширины иконок, чтобы блок [Дата + Иконки] был ровно по центру.
                    // При выравнивании справа (2) сдвигаем дату влево на всю ширину иконок, чтобы иконки встали справа у края.
                    if (primaryDateTv == null && !activeIcons.isEmpty()) {
                        if (XposedInit.clockAlign == 1) {
                            dateShiftX -= (totalIconsBlockWidth / 2f);
                        } else if (XposedInit.clockAlign == 2) {
                            dateShiftX -= totalIconsBlockWidth;
                        }
                    }

                    applyTranslation(tv, dateShiftX, offsetYpx);

                    if (primaryDateTv == null) {
                        primaryDateTv = tv;
                        int[] dLoc = new int[2];
                        tv.getLocationOnScreen(dLoc);
                        float baseLeft = dLoc[0] - tv.getTranslationX();
                        float baseTop = dLoc[1] - tv.getTranslationY();
                        float textW = getEffectiveTextWidth(tv);

                        primaryDateVisualRightX = baseLeft + dateShiftX + textW;
                        primaryDateCenterY = baseTop + offsetYpx + (tv.getHeight() / 2f);
                    }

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

                // Выстраиваем иконки строго напротив даты по горизонтали и красим их
                if (primaryDateTv != null && !activeIcons.isEmpty()) {
                    positionAndTintDateIcons(activeIcons, primaryDateVisualRightX, primaryDateCenterY,
                            gapDateToIcon, iconSpacing, liveColor);
                }

                return true;
            }
        });
    }

    private static void positionAndTintDateIcons(List<ImageView> activeIcons,
                                                 float dateRightX, float dateCenterY,
                                                 float gapDateToIcon, float iconSpacing,
                                                 int liveColor) {
        float cursorX = dateRightX + gapDateToIcon;

        for (int i = 0; i < activeIcons.size(); i++) {
            ImageView iv = activeIcons.get(i);
            int[] loc = new int[2];
            iv.getLocationOnScreen(loc);
            float baseLeft = loc[0] - iv.getTranslationX();
            float baseTop = loc[1] - iv.getTranslationY();

            float targetShiftX = cursorX - baseLeft;
            float targetTop = dateCenterY - (iv.getHeight() / 2f);
            float targetShiftY = targetTop - baseTop;

            applyTranslation(iv, targetShiftX, targetShiftY);

            if (XposedInit.syncDateEnabled) {
                if (!"ios8_synced_icon".equals(iv.getTag())) {
                    iv.setTag("ios8_synced_icon");
                }
                iv.setColorFilter(liveColor, PorterDuff.Mode.SRC_IN);
                if (iv.getAlpha() < 0.95f && iv.getAlpha() > 0.2f) {
                    iv.setAlpha(1.0f);
                }
            } else if ("ios8_synced_icon".equals(iv.getTag())) {
                iv.setTag(null);
                iv.clearColorFilter();
            }

            cursorX += iv.getWidth() + iconSpacing;
        }
    }

    private static void updateStatusBarFast(float barWidth, float density) {
        View clockView = sbClockRef.get();
        View leftSide = sbLeftRef.get();
        View wifiView = sbWifiRef.get();

        if (!XposedInit.ios8StatusBarEnabled) {
            resetMovedView(clockView);
            resetMovedView(leftSide);
            resetMovedView(wifiView);
            return;
        }

        if (barWidth <= 0) return;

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

    public static void attachLauncherDockSync(final ViewGroup root) {
        if (root == null) return;
        if ("bl_attached".equals(root.getTag())) return;
        root.setTag("bl_attached");
        final float density = root.getContext().getResources().getDisplayMetrics().density;

        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            private long lastCheck = 0L;
            private WeakReference<View> hotseatRef = new WeakReference<>(null);

            @Override
            public boolean onPreDraw() {
                long now = System.currentTimeMillis();
                if (now - lastCheck > 500L) {
                    lastCheck = now;
                    hotseatRef = new WeakReference<>(findViewByResName(root, "hotseat"));
                }
                View hotseat = hotseatRef.get();
                if (hotseat == null) return true;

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

    private static float getEffectiveTextWidth(TextView tv) {
        CharSequence cs = tv.getText();
        String textStr = cs != null ? cs.toString() : "";
        String[] lines = textStr.split("\n");
        float measuredTextWidth = 0f;
        for (String line : lines) {
            float w = tv.getPaint() != null ? tv.getPaint().measureText(line) : 0f;
    private static float getEffectiveTextWidth(TextView tv) {
        CharSequence cs = tv.getText();
        String textStr = cs != null ? cs.toString() : "";
        String[] lines = textStr.split("\n");
        float measuredTextWidth = 0f;
        for (String line : lines) {
            float w = tv.getPaint() != null ? tv.getPaint().measureText(line) : 0f;
            if (w > measuredTextWidth) measuredTextWidth = w;
        }
        return (measuredTextWidth > 0f && measuredTextWidth < tv.getWidth())
                ? measuredTextWidth
                : tv.getWidth();
    }

    private static float calculateShiftX(TextView tv, int align, float userOffsetX, float screenWidth, float sidePadding) {
        int[] loc = new int[2];
        tv.getLocationOnScreen(loc);
        float baseLeft = loc[0] - tv.getTranslationX();
        float effectiveWidth = getEffectiveTextWidth(tv);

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

    private static boolean isExcludedContainer(View v) {
        String resName = getResName(v);
        if (resName.isEmpty()) return false;
        return resName.contains("notification")
                || resName.contains("qs_")
                || resName.contains("quick_settings")
                || resName.contains("bouncer")
                || resName.contains("pin_")
                || resName.contains("password")
                || resName.contains("pattern")
                || resName.contains("keyguard_message")
                || resName.contains("emergency")
                || resName.contains("volume");
    }

    private static void collectKeyguardElements(View v, List<TextView> textsOut, List<ImageView> iconsOut, View lockView) {
        if (v == null || v == lockView || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) return;
        if (isExcludedContainer(v)) return;
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            CharSequence cs = tv.getText();
            if (cs != null && tv.getWidth() > 0) {
                String s = cs.toString().trim();
                if (s.length() > 1) {
                    textsOut.add(tv);
                }
            }
        } else if (v instanceof ImageView) {
            ImageView iv = (ImageView) v;
            if (iv.getDrawable() != null && iv.getWidth() > 0) {
                iconsOut.add(iv);
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectKeyguardElements(vg.getChildAt(i), textsOut, iconsOut, lockView);
            }
        }
    }
}
