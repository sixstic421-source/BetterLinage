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
     * РўРѕС‡РµС‡РЅС‹Рµ С…СѓРєРё РїРѕРґ Android 17 (FlexClockTextView + KeyguardSliceView + AOD State).
     */
    public static void hookDozeState(ClassLoader cl) {
        // 1. РќР°С…РѕРґРёРј СЂРµР°Р»СЊРЅС‹Р№ РєР»Р°СЃСЃ РєРѕРЅС‚СЂРѕР»Р»РµСЂР° Doze/AOD РІ Android 17
        String[] dozeClasses = new String[]{
                "com.android.systemui.statusbar.SysuiStatusBarStateController",
                "com.android.systemui.statusbar.StatusBarStateControllerImpl",
                "com.android.systemui.statusbar.phone.StatusBarStateControllerImpl",
                "com.android.systemui.keyguard.domain.interactor.KeyguardTransitionInteractor"
        };
        for (String clsName : dozeClasses) {
            try {
                Class<?> cls = XposedHelpers.findClass(clsName, cl);
                for (String method : new String[]{"setDozeAmountInternal", "setDozeAmount", "onDozeAmountChanged"}) {
                    try {
                        XposedBridge.hookAllMethods(cls, method, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (param.args.length > 0 && param.args[0] instanceof Float) {
                                    dozeAmount = (Float) param.args[0];
                                }
                            }
                        });
                    } catch (Throwable ignored) {}
                }
            } catch (Throwable ignored) {}
        }

        // 2. РҐСѓРєР°РµРј FlexClockTextView.onMeasure / setTextSize, С‡С‚РѕР±С‹ РѕС‚Р»Р°РІР»РёРІР°С‚СЊ РїРµСЂРµС…РѕРґ РІ AOD РїРѕ С€СЂРёС„С‚Сѓ/РјР°СЃС€С‚Р°Р±Сѓ
        try {
            Class<?> flexClockCls = XposedHelpers.findClass(
                    "com.android.systemui.shared.clocks.view.FlexClockTextView", cl);
            XposedBridge.hookAllMethods(flexClockCls, "onSetDozeAmount", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length > 0 && param.args[0] instanceof Float) {
                        dozeAmount = (Float) param.args[0];
                    }
                }
            });
        } catch (Throwable ignored) {}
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

    public static void attachOptimizedSystemUi(final ViewGroup root) {
        if (root == null || !"com.android.systemui".equals(root.getContext().getPackageName())) return;
        if ("bl_attached".equals(root.getTag())) return;
        root.setTag("bl_attached");

        // РРіРЅРѕСЂРёСЂСѓРµРј РѕС‚РґРµР»СЊРЅРѕРµ РѕРєРЅРѕ StatusBarWindowView вЂ” СЂР°Р±РѕС‚Р°РµРј РўРћР›Р¬РљРћ СЃ NotificationShadeWindowView (legacy_window_root)
        String rootName = getResName(root);
        if (root.getClass().getName().contains("StatusBarWindowView")) {
            return;
        }

        final Context context = root.getContext();
        final float density = context.getResources().getDisplayMetrics().density;
        final float minClockSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 22f, context.getResources().getDisplayMetrics());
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

                if ((needRescan && now - lastScanMs > 120L) || (now - lastScanMs > 600L)) {
                    lastScanMs = now;
                    scanKeyguardElements(root, context, density, minClockSizePx, statusBarLimitPx);
                    clockTv = clockRef.get();
                    dateTv = primaryDateRef.get();
                }

                if (clockTv == null || !clockTv.isShown() || clockTv.getWidth() <= 0) return true;

                int screenWidth = context.getResources().getDisplayMetrics().widthPixels;

                // РћРїСЂРµРґРµР»СЏРµРј СЂРµР°Р»СЊРЅС‹Р№ AOD РЅР° FlexClockTextView:
                // РќР° AOD FlexClockTextView Р»РёР±Рѕ РїРѕР»СѓС‡Р°РµС‚ dozeAmount > 0, Р»РёР±Рѕ СѓРјРµРЅСЊС€Р°РµС‚ scaleX,
                // Р»РёР±Рѕ РµРіРѕ СЂРѕРґРёС‚РµР»СЊ KeyguardRootView СѓС…РѕРґРёС‚ РІ С‚РµРјРЅС‹Р№ СЂРµР¶РёРј (alpha/doze)
                float effectiveDoze = dozeAmount;
                if (effectiveDoze <= 0.01f) {
                    if (clockTv.getScaleX() < 0.96f || clockTv.getScaleY() < 0.96f) {
                        effectiveDoze = 1.0f;
                    } else if (clockTv.getParent() instanceof View) {
                        View p = (View) clockTv.getParent();
                        if (p.getScaleX() < 0.96f || p.getAlpha() < 0.85f) {
                            effectiveDoze = 1.0f;
                        }
                    }
                }
                float aodFactor = Math.max(0f, Math.min(1f, 1f - effectiveDoze));

                // 1. Р§РђРЎР« (FlexClockTextView):
                // Р’РђР–РќРћ: РёР· Р»РѕРіР° РІРёРґРЅРѕ, С‡С‚Рѕ getWidth() Сѓ FlexClockTextView = 678px (РІРµСЃСЊ РєРѕРЅС‚РµР№РЅРµСЂ С‡Р°СЃРѕРІ),
                // Р° СЃР°Рј С‚РµРєСЃС‚ (12:42) РјРѕР¶РµС‚ Р±С‹С‚СЊ СѓР¶Рµ! РџРѕСЌС‚РѕРјСѓ СЃС‡РёС‚Р°РµРј СЂРµР°Р»СЊРЅСѓСЋ С€РёСЂРёРЅСѓ РіР»РёС„РѕРІ:
                float clockGlyphWidth = measureGlyphWidth(clockTv);
                int[] cLoc = new int[2];
                clockTv.getLocationOnScreen(cLoc);
                float clockBaseLeft = cLoc[0] - clockTv.getTranslationX();

                if (clockGlyphWidth <= 0f || clockBaseLeft < -screenWidth || clockBaseLeft > screenWidth * 2f) {
                    return true;
                }

                // РЎРјРµС‰РµРЅРёРµ С‚РµРєСЃС‚Р° РІРЅСѓС‚СЂРё СЃР°РјРѕРіРѕ FlexClockTextView (РµСЃР»Рё РєРѕРЅС‚РµР№РЅРµСЂ С€РёСЂРµ С‚РµРєСЃС‚Р° Рё С†РµРЅС‚СЂРёСЂРѕРІР°РЅ)
                float internalClockOffset = Math.max(0f, (clockTv.getWidth() - clockGlyphWidth) / 2f);

                float desiredClockVisualLeft;
                if (XposedInit.clockAlign == 1) {
                    desiredClockVisualLeft = (screenWidth - clockGlyphWidth) / 2f;
                } else if (XposedInit.clockAlign == 2) {
                    desiredClockVisualLeft = screenWidth - sidePaddingPx - clockGlyphWidth;
                } else {
                    desiredClockVisualLeft = sidePaddingPx;
                }

                // Р¦РµР»РµРІР°СЏ РєРѕРѕСЂРґРёРЅР°С‚Р° Р»РµРІРѕРіРѕ РєСЂР°СЏ View С‚Р°Рє, С‡С‚РѕР±С‹ РІРёР·СѓР°Р»СЊРЅС‹Рµ С†РёС„СЂС‹ РІСЃС‚Р°Р»Рё СЂРѕРІРЅРѕ РІ desiredClockVisualLeft
                float targetClockViewLeft = desiredClockVisualLeft - internalClockOffset;
                float rawClockShift = (targetClockViewLeft - clockBaseLeft) * aodFactor;
                effectiveClockShiftX = rawClockShift;

                clockTv.setTag("ios8_main_clock");
                // Р¤РРљРЎ Р‘РђР“Рђ #1 РР— Р›РћР“Рђ: РЅРµ РїР»СЋСЃСѓРµРј systemClockBurnInX РєРѕРіРґР° aodFactor == 1 (РЅРµ AOD),
                // РёРЅР°С‡Рµ СЃРѕР±СЃС‚РІРµРЅРЅС‹Р№ СЃРґРІРёРі РІ С…СѓРєРµ setTranslationX РЅР°РєР°РїР»РёРІР°РµС‚СЃСЏ РІРґРІРѕРµ (burnIn=599 -> tx=1197)!
                float appliedClockTx = (aodFactor < 0.99f) ? (systemClockBurnInX + rawClockShift) : rawClockShift;
                setSafeTranslationX(clockTv, appliedClockTx);

                int paintColor = (clockTv.getPaint() != null) ? clockTv.getPaint().getColor() : clockTv.getCurrentTextColor();
                int liveColor = resolveLiveClockColor(context, paintColor);
                Typeface liveFont = clockTv.getTypeface();

                currentClockColor = liveColor;
                if (liveFont != null) currentClockFont = liveFont;

                // 2. Р”РђРўРђ (KeyguardSliceView$KeyguardSliceTextView):
                // Р¤РРљРЎ Р‘РђР“Рђ #2 РР— Р›РћР“Рђ: РїСЂРё СЃРјРµРЅРµ С‚СЂРµРєР° С€РёСЂРёРЅСѓ (w) Р°РЅРёРјРёСЂСѓРµС‚ СЂРѕРґРёС‚РµР»СЊ KeyguardSliceView$Row,
                // РїРѕСЌС‚РѕРјСѓ dateTv.getWidth() РїР»Р°РІР°РµС‚ 272 -> 309px!
                // Р‘РµСЂС‘Рј STATIC С€РёСЂРёРЅСѓ СЃС‚СЂРѕРєРё С‡РµСЂРµР· Paint.measureText(text), РєРѕС‚РѕСЂР°СЏ РќР• Р·Р°РІРёСЃРёС‚ РѕС‚ Р°РЅРёРјР°С†РёРё РїР»РµРµСЂР°!
                syncDateAndIcons(dateTv, desiredClockVisualLeft, clockGlyphWidth, aodFactor, screenWidth, liveColor, liveFont);
                return true;
            }
        });
    }

    private static void syncDateAndIcons(TextView primaryDate,
                                         float desiredClockVisualLeft,
                                         float clockGlyphWidth,
                                         float aodFactor,
                                         int screenWidth,
                                         int liveColor,
                                         Typeface liveFont) {
        for (WeakReference<ImageView> ref : dateIconRefs) {
            ImageView iv = ref.get();
            if (iv != null && iv.getVisibility() != View.GONE) {
                iv.setTag("ios8_hidden_date_icon");
                iv.setVisibility(View.GONE);
            }
        }

        for (WeakReference<TextView> ref : extraDateTexts) {
            TextView extra = ref.get();
            if (extra != null && extra != primaryDate && extra.getVisibility() != View.GONE) {
                extra.setTag("ios8_hidden_alarm_text");
                extra.setVisibility(View.GONE);
            }
        }

        if (primaryDate == null || !primaryDate.isAttachedToWindow() || !primaryDate.isShown()) {
            return;
        }

        // РџСЂРёРјРµРЅСЏРµРј С€СЂРёС„С‚ Р”Рћ РёР·РјРµСЂРµРЅРёСЏ С€РёСЂРёРЅС‹ С‚РµРєСЃС‚Р°, С‡С‚РѕР±С‹ measureText РІРµСЂРЅСѓР» С‚РѕС‡РЅС‹Р№ СЂР°Р·РјРµСЂ!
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
            if (aodFactor > 0.9f && primaryDate.getAlpha() < 0.95f && primaryDate.getAlpha() > 0.2f) {
                primaryDate.setAlpha(1.0f);
            }
        } else if ("ios8_synced_date".equals(primaryDate.getTag())) {
            primaryDate.setTag(null);
        }

        // РЎС‚Р°С‚РёС‡РµСЃРєР°СЏ С€РёСЂРёРЅР° С‚РµРєСЃС‚Р° РґР°С‚С‹ РїРѕ РіР»РёС„Р°Рј (РќР• РїСЂС‹РіР°РµС‚ РїСЂРё Р°РЅРёРјР°С†РёРё С€РёСЂРёРЅС‹ KeyguardSliceView$Row!)
        float staticDateTextWidth = measureGlyphWidth(primaryDate);
        if (staticDateTextWidth <= 0f) return;

        int[] dLoc = new int[2];
        primaryDate.getLocationOnScreen(dLoc);
        float dateBaseLeft = dLoc[0] - primaryDate.getTranslationX();
        if (dateBaseLeft < -screenWidth || dateBaseLeft > screenWidth * 2f) return;

        // РЈС‡РёС‚С‹РІР°РµРј, РєР°Рє С‚РµРєСЃС‚ РІС‹СЂРѕРІРЅРµРЅ РІРЅСѓС‚СЂРё СЃР°РјРѕРіРѕ KeyguardSliceTextView (РѕР±С‹С‡РЅРѕ СЃР»РµРІР° СЃ paddingStart)
        float paddingLeft = primaryDate.getCompoundPaddingLeft();
        float visualDateOffset = paddingLeft;

        float desiredDateVisualLeft;
        if (XposedInit.clockAlign == 1) {
            desiredDateVisualLeft = (screenWidth - staticDateTextWidth) / 2f;
        } else if (XposedInit.clockAlign == 2) {
            // РџСЂР°РІС‹Р№ РєСЂР°Р№ С‚РµРєСЃС‚Р° РґР°С‚С‹ СЃС‚СЂРѕРіРѕ РїРѕРґ РїСЂР°РІС‹Рј РєСЂР°РµРј С†РёС„СЂ С‡Р°СЃРѕРІ!
            desiredDateVisualLeft = (desiredClockVisualLeft + clockGlyphWidth) - staticDateTextWidth;
        } else {
            // Р›РµРІС‹Р№ РєСЂР°Р№ С‚РµРєСЃС‚Р° РґР°С‚С‹ СЃС‚СЂРѕРіРѕ РїРѕРґ Р»РµРІС‹Рј РєСЂР°РµРј С†РёС„СЂ С‡Р°СЃРѕРІ!
            desiredDateVisualLeft = desiredClockVisualLeft;
        }

        float targetDateViewLeft = desiredDateVisualLeft - visualDateOffset;
        float rawDateShift = (targetDateViewLeft - dateBaseLeft) * aodFactor;
        effectiveDateShiftX = rawDateShift;

        float appliedDateTx = (aodFactor < 0.99f) ? (systemDateBurnInX + rawDateShift) : rawDateShift;
        setSafeTranslationX(primaryDate, appliedDateTx);
    }

    private static void setSafeTranslationX(View v, float targetX) {
        if (Math.abs(v.getTranslationX() - targetX) > 0.25f) {
            isInternalTranslation = true;
            try {
                v.setTranslationX(targetX);
            } finally {
                isInternalTranslation = false;
            }
        }
    }

    /**
     * РР·РјРµСЂСЏРµС‚ С‡РёСЃС‚СѓСЋ С€РёСЂРёРЅСѓ РіР»РёС„РѕРІ С‚РµРєСЃС‚Р° С‡РµСЂРµР· Paint.measureText,
     * РёРіРЅРѕСЂРёСЂСѓСЏ РїР»Р°РІР°СЋС‰СѓСЋ С€РёСЂРёРЅСѓ РєРѕРЅС‚РµР№РЅРµСЂР° View РїСЂРё Р°РЅРёРјР°С†РёРё РјРµРґРёР°РїР»РµРµСЂР°.
     */
    private static float measureGlyphWidth(TextView tv) {
        if (tv == null) return 0f;
        CharSequence cs = tv.getText();
        String textStr = (cs != null) ? cs.toString().trim() : "";
        if (textStr.isEmpty()) return tv.getWidth();

        float maxW = 0f;
        for (String line : textStr.split("\n")) {
            float w = (tv.getPaint() != null) ? tv.getPaint().measureText(line) : 0f;
            if (w > maxW) maxW = w;
        }
        return (maxW > 0f) ? maxW : tv.getWidth();
    }

    private static boolean looksLikeDateText(TextView tv) {
        String clsName = tv.getClass().getName();
        if (clsName.contains("KeyguardSliceTextView") || clsName.contains("Smartspace")) {
            return true;
        }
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
        if (text.length() < 4 || text.length() > 28 || text.contains(" - ") || text.contains("[") || text.contains("(")) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (Character.isDigit(text.charAt(i))) return true;
        }
        return false;
    }

    private static void scanKeyguardElements(ViewGroup root, Context context, float density, float minClockSizePx, float statusBarLimitPx) {
        float bottomLimitPx = context.getResources().getDisplayMetrics().heightPixels * 0.65f;

        List<TextView> visibleTexts = new ArrayList<>();
        List<ImageView> visibleIcons = new ArrayList<>();
        collectKeyguardElements(root, visibleTexts, visibleIcons);

        TextView foundClock = null;
        float maxTextSize = 0f;
        for (TextView tv : visibleTexts) {
            int[] loc = new int[2];
            tv.getLocationOnScreen(loc);
            float topY = loc[1] - tv.getTranslationY();
            if (topY <= statusBarLimitPx || topY >= bottomLimitPx) continue;

            String text = tv.getText() != null ? tv.getText().toString().trim() : "";
            String clsName = tv.getClass().getSimpleName();
            String resName = getResName(tv);

            boolean isClockClass = clsName.contains("FlexClock") || clsName.contains("AnimatableClock");
            if ((isClockClass || (text.contains(":") && text.length() <= 8) || (resName.contains("clock") && !resName.contains("status")))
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
            float maxDateY = clockBottomY + (55f * density);

            TextView bestDate = null;
            TextView fallbackDate = null;
            List<WeakReference<TextView>> allCandidates = new ArrayList<>();

            for (TextView tv : visibleTexts) {
                if (tv == foundClock || tv.getTextSize() >= foundClock.getTextSize()) continue;
                int[] loc = new int[2];
                tv.getLocationOnScreen(loc);
                float baseTopY = loc[1] - tv.getTranslationY();

                if (baseTopY > statusBarLimitPx && baseTopY >= (clockBaseY - 25f * density) && baseTopY <= maxDateY) {
                    allCandidates.add(new WeakReference<>(tv));
                    if (bestDate == null && looksLikeDateText(tv)) {
                        bestDate = tv;
                    } else if (fallbackDate == null) {
                        fallbackDate = tv;
                    }
                }
            }

            TextView chosenDate = (bestDate != null) ? bestDate : fallbackDate;
            if (chosenDate != null) {
                primaryDateRef = new WeakReference<>(chosenDate);
                extraDateTexts.clear();
                for (WeakReference<TextView> ref : allCandidates) {
                    if (ref.get() != chosenDate) {
                        extraDateTexts.add(ref);
                    }
                }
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
                if (baseTopY > statusBarLimitPx && baseTopY >= (clockBaseY - 25f * density) && baseTopY <= maxDateY
                        && iv.getWidth() > 0 && iv.getWidth() < (32f * density)
                        && iv.getHeight() > 0 && iv.getHeight() < (32f * density)) {
                    dateIconRefs.add(new WeakReference<>(iv));
                }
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

    private static void collectKeyguardElements(View v, List<TextView> textsOut, List<ImageView> iconsOut) {
        if (v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) return;
        String resName = getResName(v);
        if (!resName.isEmpty() && (resName.contains("notification") || resName.contains("qs_") || resName.contains("quick_settings")
                || resName.contains("bouncer") || resName.contains("pin_") || resName.contains("password") || resName.contains("pattern")
                || resName.contains("keyguard_message") || resName.contains("emergency") || resName.contains("volume")
                || resName.contains("media") || resName.contains("album") || resName.contains("artist") || resName.contains("header_title")
                || resName.contains("carousel") || resName.contains("shade_header")
                || resName.contains("device_entry") || resName.contains("lock_icon"))) {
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
                collectKeyguardElements(vg.getChildAt(i), textsOut, iconsOut);
            }
        }
    }
}
