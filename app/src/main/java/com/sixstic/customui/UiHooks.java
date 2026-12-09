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
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class UiHooks {

    public static volatile int currentClockColor = Color.TRANSPARENT;
    public static volatile Typeface currentClockFont = null;

    // Р РµР°Р»СЊРЅС‹Рµ РІС‹С‡РёСЃР»РµРЅРЅС‹Рµ СЃРґРІРёРіРё (СЃ СѓС‡С‘С‚РѕРј РїР»Р°РІРЅРѕРіРѕ РїРµСЂРµС…РѕРґР° РЅР° AOD)
    public static volatile float effectiveClockShiftX = 0f;
    public static volatile float effectiveDateShiftX = 0f;

    // РЎРёСЃС‚РµРјРЅС‹Рµ СЃРґРІРёРіРё Р·Р°С‰РёС‚С‹ РѕС‚ РІС‹РіРѕСЂР°РЅРёСЏ (Burn-In) РЅР° AOD
    public static volatile float systemClockBurnInX = 0f;
    public static volatile float systemDateBurnInX = 0f;
    public static volatile boolean isInternalTranslation = false;

    // РЎРѕСЃС‚РѕСЏРЅРёРµ AOD (0.0f = РѕР±С‹С‡РЅС‹Р№ Р»РѕРєСЃРєСЂРёРЅ, 1.0f = РїРѕР»РЅС‹Р№ AOD)
    public static volatile float dozeAmount = 0f;

    private static final Interpolator IOS_EASE_OUT = new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);

    private static volatile long lastScanMs = 0L;
    private static volatile WeakReference<TextView> clockRef = new WeakReference<>(null);
    private static volatile WeakReference<TextView> primaryDateRef = new WeakReference<>(null);
    private static final List<WeakReference<TextView>> extraDateTexts = new ArrayList<>();
    private static final List<WeakReference<ImageView>> dateIconRefs = new ArrayList<>();

    private static volatile WeakReference<View> lockRef = new WeakReference<>(null);
    private static volatile WeakReference<View> sbClockRef = new WeakReference<>(null);
    private static volatile WeakReference<View> sbLeftRef = new WeakReference<>(null);
    private static volatile WeakReference<View> sbWifiRef = new WeakReference<>(null);

    private static final android.util.SparseArray<String> NAME_CACHE = new android.util.SparseArray<>();
    private static final java.util.HashMap<String, Integer> ID_CACHE = new java.util.HashMap<>();

    public static void hookSmoothAnimations(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"android".equals(lpparam.packageName) && !"com.android.systemui".equals(lpparam.packageName)) return;
        try {
            XposedHelpers.findAndHookMethod(
                    "android.view.animation.AnimationUtils",
                    lpparam.classLoader,
                    "loadInterpolator",
                    Context.class,
                    int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            Object r = param.getResult();
                            if (r instanceof android.view.animation.LinearInterpolator
                                    || r instanceof android.view.animation.CycleInterpolator) return;
                            param.setResult(IOS_EASE_OUT);
                        }
                    }
            );
        } catch (Throwable ignored) {}
    }

    /**
     * РҐСѓРєР°РµРј СЃС‚Р°С‚СѓСЃ AOD (Doze) РІ Android 17 SystemUI, С‡С‚РѕР±С‹ РЅР° AOD С‡Р°СЃС‹ Рё РґР°С‚Р°
     * РїР»Р°РІРЅРѕ РІРѕР·РІСЂР°С‰Р°Р»РёСЃСЊ РІ С†РµРЅС‚СЂ Рё РЅРµ Р»РѕРјР°Р»РёСЃСЊ РѕС‚ Burn-in СЃРґРІРёРіРѕРІ.
     */
    public static void hookDozeState(ClassLoader cl) {
        String[] candidates = new String[]{
                "com.android.systemui.statusbar.StatusBarStateControllerImpl",
                "com.android.systemui.doze.DozeTriggers",
                "com.android.systemui.keyguard.KeyguardViewMediator"
        };
        for (String clsName : candidates) {
            try {
                Class<?> cls = XposedHelpers.findClass(clsName, cl);
                if (clsName.endsWith("StatusBarStateControllerImpl")) {
                    XposedBridge.hookAllMethods(cls, "setDozeAmountInternal", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (param.args.length > 0 && param.args[0] instanceof Float) {
                                dozeAmount = (Float) param.args[0];
                            }
                        }
                    });
                }
            } catch (Throwable ignored) {}
        }
    }

    public static Typeface resolveDateTypeface(Typeface baseFont) {
        if (baseFont == null) return null;
        int weight = XposedInit.dateFontWeight;
        if (weight >= 100 && weight <= 900 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return Typeface.create(baseFont, weight, baseFont.isItalic());
        }
        return baseFont;
    }

    public static void forceRefreshNow() {
        lastScanMs = 0L;
    }

    public static void attachOptimizedSystemUi(final ViewGroup root, final ClassLoader cl) {
        if (root == null || !"com.android.systemui".equals(root.getContext().getPackageName())) return;
        if ("bl_attached".equals(root.getTag())) return;
        root.setTag("bl_attached");

        final Context context = root.getContext();
        final float density = context.getResources().getDisplayMetrics().density;
        final float minClockSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 24f, context.getResources().getDisplayMetrics());
        final float statusBarLimitPx = 44f * density;
        final float sidePaddingPx = 24f * density;

        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                long now = System.currentTimeMillis();
                TextView clockTv = clockRef.get();
                TextView dateTv = primaryDateRef.get();

                boolean needRescan = (clockTv == null || !clockTv.isAttachedToWindow())
                        || (dateTv == null || !dateTv.isAttachedToWindow());

                // РЎРєР°РЅРёСЂСѓРµРј РґРµСЂРµРІРѕ СЂРµР¶Рµ Рё РўРћР›Р¬РљРћ РµСЃР»Рё СЌР»РµРјРµРЅС‚С‹ СЂРµР°Р»СЊРЅРѕ РїРѕС‚РµСЂСЏРЅС‹ РёР»Рё СЂР°Р· РІ 600 РјСЃ
                // РќРµ РїРµСЂРµСЃРєР°РЅРёСЂСѓРµРј РїСЂРё СЃРјРµРЅРµ С‚СЂРµРєР° РІ РїР»РµРµСЂРµ!
                if ((needRescan && now - lastScanMs > 120L) || (now - lastScanMs > 600L)) {
                    lastScanMs = now;
                    scanKeyguardAndStatusBar(root, context, density, minClockSizePx, statusBarLimitPx);
                    clockTv = clockRef.get();
                    dateTv = primaryDateRef.get();
                }

                updateStatusBarFast(root.getWidth(), density);

                View lockView = lockRef.get();
                if (lockView != null) applyLockState(lockView);

                if (clockTv == null || !clockTv.isShown() || clockTv.getWidth() <= 0) return true;

                int screenWidth = context.getResources().getDisplayMetrics().widthPixels;

                // РћРїСЂРµРґРµР»СЏРµРј РєРѕСЌС„С„РёС†РёРµРЅС‚ AOD: РµСЃР»Рё СЃРёСЃС‚РµРјР° РІ AOD (dozeAmount > 0 РёР»Рё С‡Р°СЃС‹ СѓРјРµРЅСЊС€РµРЅС‹ СЃРєРµР№Р»РѕРј AOD)
                float effectiveDoze = dozeAmount;
                if (effectiveDoze <= 0.01f && clockTv.getScaleX() < 0.96f) {
                    // Р¤РѕР»Р»Р±СЌРє РґР»СЏ Android 17 Flexiglass AOD, РµСЃР»Рё StatusBarStateController РЅРµ РІС‹Р·РІР°Р»СЃСЏ
                    effectiveDoze = 1.0f;
                }
                // РќР° AOD (effectiveDoze -> 1.0) РїР»Р°РІРЅРѕ СѓРІРѕРґРёРј РєР°СЃС‚РѕРјРЅС‹Р№ СЃРґРІРёРі РІ 0 (РёРґРµР°Р»СЊРЅС‹Р№ С†РµРЅС‚СЂ AOD)
                float aodFactor = Math.max(0f, Math.min(1f, 1f - effectiveDoze));

                // 1. Р’С‹С‡РёСЃР»СЏРµРј Р±Р°Р·РѕРІС‹Р№ (РЅРµС‚СЂРѕРЅСѓС‚С‹Р№) Р»РµРІС‹Р№ РєСЂР°Р№ С‡Р°СЃРѕРІ Р±РµР· РЅР°С€РёС… С‚СЂР°РЅСЃР»СЏС†РёР№
                int[] cLoc = new int[2];
                clockTv.getLocationOnScreen(cLoc);
                float clockCurrentX = clockTv.getTranslationX();
                float clockBaseLeft = cLoc[0] - clockCurrentX;
                float clockVisualWidth = getEffectiveTextWidth(clockTv);

                if (clockVisualWidth <= 0f || clockBaseLeft < -screenWidth || clockBaseLeft > screenWidth * 2f) {
                    return true;
                }

                float desiredClockLeft;
                if (XposedInit.clockAlign == 1) {
                    desiredClockLeft = (screenWidth - clockVisualWidth) / 2f;
                } else if (XposedInit.clockAlign == 2) {
                    desiredClockLeft = screenWidth - sidePaddingPx - clockVisualWidth;
                } else {
                    desiredClockLeft = sidePaddingPx;
                }

                float rawClockShift = (desiredClockLeft - clockBaseLeft) * aodFactor;
                effectiveClockShiftX = rawClockShift;

                clockTv.setTag("ios8_main_clock");
                // Р’РђР–РќРћ: РќРµ РјРµРЅСЏРµРј Gravity Сѓ clockTv! РњРµРЅСЏРµРј С‚РѕР»СЊРєРѕ translationX СЃ СЃРѕС…СЂР°РЅРµРЅРёРµРј BurnIn
                setSafeTranslationX(clockTv, systemClockBurnInX + rawClockShift);

                // 2. РџРѕР»СѓС‡Р°РµРј Р°РєС‚СѓР°Р»СЊРЅС‹Р№ С†РІРµС‚ Рё С€СЂРёС„С‚ С‡Р°СЃРѕРІ
                int paintColor = (clockTv.getPaint() != null) ? clockTv.getPaint().getColor() : clockTv.getCurrentTextColor();
                int liveColor = resolveLiveClockColor(context, paintColor);
                Typeface liveFont = clockTv.getTypeface();

                currentClockColor = liveColor;
                if (liveFont != null) currentClockFont = liveFont;

                // 3. Р’С‹СЂР°РІРЅРёРІР°РµРј РґР°С‚Сѓ СЃС‚СЂРѕРіРѕ РѕС‚РЅРѕСЃРёС‚РµР»СЊРЅРѕ С†РµР»РµРІРѕР№ РїРѕР·РёС†РёРё С‡Р°СЃРѕРІ (РёРґРµР°Р»СЊРЅРѕ СЂРѕРІРЅРѕ, Р±РµР· СЃРєР°С‡РєРѕРІ РѕС‚ РїР»РµРµСЂР°)
                syncDateAndIcons(dateTv, desiredClockLeft, clockVisualWidth, aodFactor, screenWidth, liveColor, liveFont);
                return true;
            }
        });
    }

    private static void syncDateAndIcons(TextView primaryDate,
                                         float desiredClockLeft,
                                         float clockVisualWidth,
                                         float aodFactor,
                                         int screenWidth,
                                         int liveColor,
                                         Typeface liveFont) {
        // РЎРєСЂС‹РІР°РµРј Р»РёС€РЅРёРµ РёРєРѕРЅРєРё (Р±СѓРґРёР»СЊРЅРёРє Рё С‚.Рґ.) СЂСЏРґРѕРј СЃ РґР°С‚РѕР№
        for (WeakReference<ImageView> ref : dateIconRefs) {
            ImageView iv = ref.get();
            if (iv != null && iv.getVisibility() != View.GONE) {
                iv.setTag("ios8_hidden_date_icon");
                iv.setVisibility(View.GONE);
            }
        }

        // РЎРєСЂС‹РІР°РµРј РґСѓР±Р»РёСЂСѓСЋС‰РёРµ С‚РµРєСЃС‚РѕРІС‹Рµ Р±Р»РѕРєРё РІ СЃС‚СЂРѕРєРµ РґР°С‚С‹ (РЅР°РїСЂРёРјРµСЂ, С‚РµРєСЃС‚ Р±СѓРґРёР»СЊРЅРёРєР°)
        for (WeakReference<TextView> ref : extraDateTexts) {
            TextView extra = ref.get();
            if (extra != null && extra != primaryDate && extra.getVisibility() != View.GONE) {
                extra.setTag("ios8_hidden_alarm_text");
                extra.setVisibility(View.GONE);
            }
        }

        if (primaryDate == null || !primaryDate.isAttachedToWindow() || !primaryDate.isShown() || primaryDate.getWidth() <= 0) {
            return;
        }

        int[] dLoc = new int[2];
        primaryDate.getLocationOnScreen(dLoc);
        float dateBaseLeft = dLoc[0] - primaryDate.getTranslationX();
        float dateVisualWidth = getEffectiveTextWidth(primaryDate);

        if (dateVisualWidth <= 0f || dateBaseLeft < -screenWidth || dateBaseLeft > screenWidth * 2f) {
            return;
        }

        // РџСЂРёРІСЏР·С‹РІР°РµРј РґР°С‚Сѓ СЃС‚СЂРѕРіРѕ Рє РІРёР·СѓР°Р»СЊРЅРѕРјСѓ РєСЂР°СЋ С‡Р°СЃРѕРІ!
        float desiredDateLeft;
        if (XposedInit.clockAlign == 1) {
            // РџРѕ С†РµРЅС‚СЂСѓ СЌРєСЂР°РЅР° / РїРѕРґ С†РµРЅС‚СЂРѕРј С‡Р°СЃРѕРІ
            desiredDateLeft = (screenWidth - dateVisualWidth) / 2f;
        } else if (XposedInit.clockAlign == 2) {
            // РџРѕ РїСЂР°РІРѕРјСѓ РєСЂР°СЋ С‡Р°СЃРѕРІ (РїРёРєСЃРµР»СЊ РІ РїРёРєСЃРµР»СЊ СЃ РїРѕСЃР»РµРґРЅРµР№ С†РёС„СЂРѕР№ С‡Р°СЃРѕРІ)
            desiredDateLeft = (desiredClockLeft + clockVisualWidth) - dateVisualWidth;
        } else {
            // РџРѕ Р»РµРІРѕРјСѓ РєСЂР°СЋ С‡Р°СЃРѕРІ (РїРёРєСЃРµР»СЊ РІ РїРёРєСЃРµР»СЊ СЃ РїРµСЂРІРѕР№ С†РёС„СЂРѕР№ С‡Р°СЃРѕРІ)
            desiredDateLeft = desiredClockLeft;
        }

        float rawDateShift = (desiredDateLeft - dateBaseLeft) * aodFactor;
        effectiveDateShiftX = rawDateShift;
        setSafeTranslationX(primaryDate, systemDateBurnInX + rawDateShift);

        if (XposedInit.syncDateEnabled) {
            if (!"ios8_synced_date".equals(primaryDate.getTag())) {
                primaryDate.setTag("ios8_synced_date");
                primaryDate.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            }
            if (primaryDate.getCurrentTextColor() != liveColor) {
                primaryDate.setTextColor(liveColor);
            }
            if (primaryDate.getPaint() != null && primaryDate.getPaint().getColor() != liveColor) {
                primaryDate.getPaint().setColor(liveColor);
            }
            Typeface targetFont = resolveDateTypeface(liveFont);
            if (targetFont != null && primaryDate.getTypeface() != targetFont) {
                primaryDate.setTypeface(targetFont);
            }
            // РќР° AOD СЃРёСЃС‚РµРјР° СЃР°РјР° СѓРїСЂР°РІР»СЏРµС‚ Р°Р»СЊС„РѕР№ (0.7-1.0), РїРѕСЌС‚РѕРјСѓ РЅРµ РїРµСЂРµР±РёРІР°РµРј Р°Р»СЊС„Сѓ РІ СЂРµР¶РёРјРµ AOD
            if (aodFactor > 0.9f && primaryDate.getAlpha() < 0.95f && primaryDate.getAlpha() > 0.2f) {
                primaryDate.setAlpha(1.0f);
            }
        } else if ("ios8_synced_date".equals(primaryDate.getTag())) {
            primaryDate.setTag(null);
        }
    }

    private static void setSafeTranslationX(View v, float targetX) {
        if (Math.abs(v.getTranslationX() - targetX) > 0.5f) {
            isInternalTranslation = true;
            try {
                v.setTranslationX(targetX);
            } finally {
                isInternalTranslation = false;
            }
        }
    }

    private static boolean looksLikeDateText(TextView tv) {
        String resName = getResName(tv);
        if (resName.contains("title") || resName.contains("artist") || resName.contains("track")
                || resName.contains("subtitle") || resName.contains("song") || resName.contains("album")
                || resName.contains("carrier") || resName.contains("battery") || resName.contains("charging")) {
            return false;
        }
        if (resName.contains("date") || resName.contains("clock_date") || resName.contains("smartspace")) {
            return true;
        }

        String text = tv.getText() != null ? tv.getText().toString().trim() : "";
        if (text.length() < 4 || text.length() > 26 || text.contains(" - ") || text.contains("[") || text.contains("(")) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (Character.isDigit(text.charAt(i))) return true;
        }
        return false;
    }

    private static void scanKeyguardAndStatusBar(ViewGroup root, Context context, float density, float minClockSizePx, float statusBarLimitPx) {
        float bottomLimitPx = context.getResources().getDisplayMetrics().heightPixels * 0.55f;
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
            if (((text.contains(":") && text.length() <= 8) || (resName.contains("clock") && !resName.contains("status")))
                    && tv.getTextSize() >= minClockSizePx && tv.getTextSize() > maxTextSize) {
                maxTextSize = tv.getTextSize();
                foundClock = tv;
            }
        }

        if (foundClock != null) {
            clockRef = new WeakReference<>(foundClock);
            int[] cLoc = new int[2];
            foundClock.getLocationOnScreen(cLoc);
            float clockBaseY = cLoc[1] - foundClock.getTranslationY();
            float clockBottomY = clockBaseY + foundClock.getHeight();
            float maxDateY = clockBottomY + (52f * density);

            TextView bestDate = null;
            List<WeakReference<TextView>> extras = new ArrayList<>();

            for (TextView tv : visibleTexts) {
                if (tv == foundClock || tv.getTextSize() >= foundClock.getTextSize()) continue;
                int[] loc = new int[2];
                tv.getLocationOnScreen(loc);
                float baseTopY = loc[1] - tv.getTranslationY();

                if (baseTopY > statusBarLimitPx && baseTopY >= (clockBaseY - 20f * density) && baseTopY <= maxDateY) {
                    if (bestDate == null && looksLikeDateText(tv)) {
                        bestDate = tv;
                    } else {
                        extras.add(new WeakReference<>(tv));
                    }
                }
            }

            if (bestDate != null) {
                primaryDateRef = new WeakReference<>(bestDate);
                extraDateTexts.clear();
                extraDateTexts.addAll(extras);
            }

            dateIconRefs.clear();
            for (ImageView iv : visibleIcons) {
                String resName = getResName(iv);
                if (resName.contains("udfps") || resName.contains("fingerprint") || resName.contains("carrier")
                        || resName.contains("media") || resName.contains("album") || resName.contains("play")
                        || resName.contains("pause") || resName.contains("next") || resName.contains("prev")) continue;
                int[] loc = new int[2];
                iv.getLocationOnScreen(loc);
                float baseTopY = loc[1] - iv.getTranslationY();
                if (baseTopY > statusBarLimitPx && baseTopY >= (clockBaseY - 20f * density) && baseTopY <= maxDateY
                        && iv.getWidth() > 0 && iv.getWidth() < (30f * density)
                        && iv.getHeight() > 0 && iv.getHeight() < (30f * density)) {
                    dateIconRefs.add(new WeakReference<>(iv));
                }
            }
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
            clockView.setTag("ios8_sb_moved");
            int[] loc = new int[2];
            clockView.getLocationOnScreen(loc);
            setSafeTranslationX(clockView, ((barWidth - clockView.getWidth()) / 2f) - (loc[0] - clockView.getTranslationX()));
        }
        if (wifiView != null && wifiView.getVisibility() == View.VISIBLE && wifiView.getWidth() > 0) {
            wifiView.setTag("ios8_sb_moved");
            int[] wifiLoc = new int[2];
            wifiView.getLocationOnScreen(wifiLoc);
            setSafeTranslationX(wifiView, (14f * density) - (wifiLoc[0] - wifiView.getTranslationX()));
            if (leftSide != null && leftSide != clockView) {
                leftSide.setTag("ios8_sb_moved");
                setSafeTranslationX(leftSide, wifiView.getWidth() + (6f * density));
            }
        }
    }

    public static void attachLauncherDockSync(final ViewGroup root) {
        if (root == null || "bl_attached".equals(root.getTag())) return;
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
                    if (hotseat.getBackground() instanceof GradientDrawable) hotseat.setBackground(null);
                    return true;
                }
                if (!(hotseat.getBackground() instanceof GradientDrawable)) {
                    GradientDrawable dockBg = new GradientDrawable();
                    dockBg.setShape(GradientDrawable.RECTANGLE);
                    dockBg.setCornerRadius(28f * density);
                    dockBg.setColor(Color.argb(95, 255, 255, 255));
                    dockBg.setStroke((int) (1f * density), Color.argb(60, 255, 255, 255));
                    hotseat.setPadding((int) (12f * density), (int) (6f * density), (int) (12f * density), (int) (6f * density));
                    hotseat.setBackground(dockBg);
                }
                return true;
            }
        });
    }

    private static View findLockIconInRoot(ViewGroup root, Context context) {
        for (String name : new String[]{"device_entry_icon_view", "lock_icon_view"}) {
            int id = context.getResources().getIdentifier(name, "id", "com.android.systemui");
            if (id != 0 && root.findViewById(id) != null) return root.findViewById(id);
        }
        return null;
    }

    private static void applyLockState(View lockView) {
        if (XposedInit.hideLockEnabled) {
            lockView.setTag("ios8_hidden_lock");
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
            setSafeTranslationX(v, 0f);
        }
    }

    private static float getEffectiveTextWidth(TextView tv) {
        String textStr = tv.getText() != null ? tv.getText().toString() : "";
        float maxW = 0f;
        for (String line : textStr.split("\n")) {
            float w = tv.getPaint() != null ? tv.getPaint().measureText(line) : 0f;
            if (w > maxW) maxW = w;
        }
        return (maxW > 0f && maxW < tv.getWidth()) ? maxW : tv.getWidth();
    }

    private static String getResName(View v) {
        int id = v.getId();
        if (id == View.NO_ID || id <= 0) return "";
        String n = NAME_CACHE.get(id);
        if (n == null) {
            try {
                n = v.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
            } catch (Throwable ignored) {
                n = "";
            }
            NAME_CACHE.put(id, n);
        }
        return n;
    }

    private static View findViewByResName(View root, String resName) {
        if (root == null) return null;
        Integer id = ID_CACHE.get(resName);
        if (id == null) {
            Context c = root.getContext();
            id = c.getResources().getIdentifier(resName, "id", c.getPackageName());
            ID_CACHE.put(resName, id);
        }
        return id != 0 ? root.findViewById(id) : null;
    }

    private static int resolveLiveClockColor(Context ctx, int rawColor) {
        int r = Color.red(rawColor), g = Color.green(rawColor), b = Color.blue(rawColor);
        if (Math.abs(r - g) < 6 && Math.abs(g - b) < 6 && r < 230) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    return ctx.getColor(android.R.color.system_accent1_100);
                } catch (Throwable ignored) {}
            }
            TypedArray ta = ctx.obtainStyledAttributes(new int[]{android.R.attr.colorPrimary});
            int accent = ta.getColor(0, Color.WHITE);
            ta.recycle();
            return accent;
        }
        return Color.argb(255, r, g, b);
    }

    private static boolean isInsideIgnoredContainer(View v) {
        ViewParent p = v.getParent();
        int depth = 0;
        while (p instanceof View && depth < 14) {
            String name = getResName((View) p);
            if (!name.isEmpty() && (name.contains("media") || name.contains("notification")
                    || name.contains("qs_") || name.contains("quick_settings")
                    || name.contains("bouncer") || name.contains("carousel")
                    || name.contains("shade_header"))) {
                return true;
            }
            p = p.getParent();
            depth++;
        }
        return false;
    }

    private static void collectKeyguardElements(View v, List<TextView> textsOut, List<ImageView> iconsOut, View lockView) {
        if (v == null || v == lockView || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) return;
        String resName = getResName(v);
        if (!resName.isEmpty() && (resName.contains("notification") || resName.contains("qs_") || resName.contains("quick_settings")
                || resName.contains("bouncer") || resName.contains("pin_") || resName.contains("password") || resName.contains("pattern")
                || resName.contains("keyguard_message") || resName.contains("emergency") || resName.contains("volume")
                || resName.contains("media") || resName.contains("album") || resName.contains("artist") || resName.contains("header_title")
                || resName.contains("carousel") || resName.contains("shade_header"))) {
            return;
        }
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            if (tv.getText() != null && tv.getWidth() > 0 && tv.getText().toString().trim().length() > 1 && !isInsideIgnoredContainer(tv)) {
                textsOut.add(tv);
            }
        } else if (v instanceof ImageView) {
            ImageView iv = (ImageView) v;
            if (iv.getDrawable() != null && iv.getWidth() > 0 && !isInsideIgnoredContainer(iv)) {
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
