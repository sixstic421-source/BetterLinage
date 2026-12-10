package com.sixstic.customui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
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
    public static volatile float dozeAmount = 0f;

    private static final Interpolator IOS_EASE_OUT = new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);

    private static volatile long lastScanMs = 0L;
    private static volatile long lastPrefReloadMs = 0L;
    private static volatile boolean loggedFirstHit = false;

    private static final List<WeakReference<TextView>> clockPartRefs = new ArrayList<>();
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

    public static void hookDozeState(ClassLoader cl) {
        String[] dozeClasses = new String[]{
                "com.android.systemui.statusbar.SysuiStatusBarStateController",
                "com.android.systemui.statusbar.StatusBarStateControllerImpl",
                "com.android.systemui.statusbar.phone.StatusBarStateControllerImpl"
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
    }

    public static void hookClockAndSliceDirect(ClassLoader cl) {
        // 1. РџСЂСЏРјРѕР№ С…СѓРє РЅР° FlexClockTextView Рё РµРіРѕ СЂРѕРґРёС‚РµР»СЏ DigitalClockTextView
        String[] clockClasses = new String[]{
                "com.android.systemui.shared.clocks.view.FlexClockTextView",
                "com.android.systemui.customization.clocks.view.DigitalClockTextView",
                "com.android.systemui.shared.clocks.AnimatableClockView"
        };
        for (String clsName : clockClasses) {
            try {
                Class<?> cls = XposedHelpers.findClass(clsName, cl);
                XposedBridge.hookAllConstructors(cls, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof TextView) {
                            TextView tv = (TextView) param.thisObject;
                            XposedInit.ensureReceiverAndPrefs(tv.getContext());
                            registerClockPart(tv);
                            attachToRootFromChild(tv);
                        }
                    }
                });
                XposedBridge.hookAllMethods(cls, "onAttachedToWindow", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof TextView) {
                            TextView tv = (TextView) param.thisObject;
                            XposedInit.ensureReceiverAndPrefs(tv.getContext());
                            registerClockPart(tv);
                            attachToRootFromChild(tv);
                        }
                    }
                });
                XposedBridge.hookAllMethods(cls, "onDraw", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof TextView) {
                            TextView tv = (TextView) param.thisObject;
                            registerClockPart(tv);
                            attachToRootFromChild(tv);
                        }
                    }
                });
                XposedBridge.log("BetterLineage: Hooked clock class " + clsName);
            } catch (Throwable t) {
                XposedBridge.log("BetterLineage: Clock class skip " + clsName + ": " + t.getMessage());
            }
        }

        // 2. РџСЂСЏРјРѕР№ С…СѓРє РЅР° KeyguardSliceView Рё KeyguardSliceTextView
        try {
            Class<?> sliceViewCls = XposedHelpers.findClass("com.android.keyguard.KeyguardSliceView", cl);
            XposedBridge.hookAllMethods(sliceViewCls, "onFinishInflate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        attachToRootFromChild((View) param.thisObject);
                    }
                }
            });
            XposedBridge.hookAllMethods(sliceViewCls, "showSlice", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        attachToRootFromChild((View) param.thisObject);
                        lastScanMs = 0L;
                    }
                }
            });
            XposedBridge.log("BetterLineage: Hooked KeyguardSliceView");
        } catch (Throwable t) {
            XposedBridge.log("BetterLineage: KeyguardSliceView hook error: " + t.getMessage());
        }

        try {
            Class<?> sliceTvCls = XposedHelpers.findClass(
                    "com.android.keyguard.KeyguardSliceView$KeyguardSliceTextView", cl);

            XposedHelpers.findAndHookMethod(
                    sliceTvCls,
                    "setCompoundDrawablesRelative",
                    Drawable.class,
                    Drawable.class,
                    Drawable.class,
                    Drawable.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (XposedInit.hideDateIcon) {
                                param.args[0] = null;
                                param.args[1] = null;
                                param.args[2] = null;
                                param.args[3] = null;
                            }
                        }
                    }
            );

            XposedHelpers.findAndHookMethod(
                    sliceTvCls,
                    "updatePadding",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (XposedInit.hideDateIcon && param.thisObject instanceof TextView) {
                                TextView tv = (TextView) param.thisObject;
                                tv.setPadding(0, tv.getPaddingTop(), 0, tv.getPaddingBottom());
                                tv.setCompoundDrawablePadding(0);
                            }
                        }
                    }
            );
            XposedBridge.log("BetterLineage: Hooked KeyguardSliceTextView");
        } catch (Throwable t) {
            XposedBridge.log("BetterLineage: KeyguardSliceTextView hook error: " + t.getMessage());
        }
    }

    private static void registerClockPart(TextView tv) {
        if (tv == null) return;
        for (WeakReference<TextView> ref : clockPartRefs) {
            if (ref.get() == tv) return;
        }
        clockPartRefs.add(new WeakReference<>(tv));
        lastScanMs = 0L;
    }

    private static void attachToRootFromChild(View child) {
        if (child == null) return;
        View rootView = child.getRootView();
        if (rootView instanceof ViewGroup) {
            attachOptimizedSystemUi((ViewGroup) rootView);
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
        lastPrefReloadMs = 0L;
    }

    public static void attachOptimizedSystemUi(final ViewGroup root) {
        if (root == null || root.getContext() == null) return;
        if (!"com.android.systemui".equals(root.getContext().getPackageName())) return;
        if ("bl_attached".equals(root.getTag())) return;
        root.setTag("bl_attached");

        if (root.getClass().getName().contains("StatusBarWindowView")) {
            return;
        }

        XposedBridge.log("BetterLineage: Attached PreDrawListener to root=" + root.getClass().getName());

        final Context context = root.getContext();
        final float density = context.getResources().getDisplayMetrics().density;
        final float minClockSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 22f, context.getResources().getDisplayMetrics());
        final float statusBarLimitPx = 44f * density;
        final float sidePaddingPx = 24f * density;

        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                long now = System.currentTimeMillis();

                // РџРµСЂРёРѕРґРёС‡РµСЃРєРё РїРѕРґС‚СЏРіРёРІР°РµРј Р°РєС‚СѓР°Р»СЊРЅС‹Рµ РЅР°СЃС‚СЂРѕР№РєРё РёР· XSharedPreferences РЅР° СЃР»СѓС‡Р°Р№ РµСЃР»Рё broadcast РЅРµ РґРѕС€С‘Р»
                if (now - lastPrefReloadMs > 1500L) {
                    lastPrefReloadMs = now;
                    XposedInit.reloadXPrefs();
                }

                List<TextView> activeClocks = getActiveClockParts(statusBarLimitPx, context.getResources().getDisplayMetrics().heightPixels * 0.65f);
                TextView dateTv = primaryDateRef.get();

                boolean needRescan = activeClocks.isEmpty() || (dateTv == null || !dateTv.isAttachedToWindow());

                if ((needRescan && now - lastScanMs > 120L) || (now - lastScanMs > 600L)) {
                    lastScanMs = now;
                    scanKeyguardElements(root, context, density, minClockSizePx, statusBarLimitPx);
                    activeClocks = getActiveClockParts(statusBarLimitPx, context.getResources().getDisplayMetrics().heightPixels * 0.65f);
                    dateTv = primaryDateRef.get();
                }

                if (activeClocks.isEmpty()) return true;

                TextView leadClock = activeClocks.get(0);
                int screenWidth = context.getResources().getDisplayMetrics().widthPixels;

                if (!loggedFirstHit) {
                    loggedFirstHit = true;
                    XposedBridge.log("BetterLineage: Active clock found! count=" + activeClocks.size()
                            + " text=" + leadClock.getText() + " align=" + XposedInit.clockAlign
                            + " dateFound=" + (dateTv != null));
                }

                float effectiveDoze = dozeAmount;
                if (effectiveDoze <= 0.01f) {
                    if (leadClock.getScaleX() < 0.97f || leadClock.getScaleY() < 0.97f) {
                        effectiveDoze = 1.0f;
                    } else if (leadClock.getParent() instanceof View) {
                        View p = (View) leadClock.getParent();
                        if (p.getScaleX() < 0.97f || p.getAlpha() < 0.85f) {
                            effectiveDoze = 1.0f;
                        }
                    }
                }
                float aodFactor = Math.max(0f, Math.min(1f, 1f - effectiveDoze));

                float groupBaseLeft = Float.MAX_VALUE;
                float groupBaseRight = -Float.MAX_VALUE;
                int[] loc = new int[2];

                for (TextView part : activeClocks) {
                    part.getLocationOnScreen(loc);
                    float baseL = loc[0] - part.getTranslationX();
                    float glyphW = measureGlyphWidth(part);
                    float internalOff = Math.max(0f, (part.getWidth() - glyphW) / 2f);
                    float visualBaseL = baseL + internalOff;
                    float visualBaseR = visualBaseL + glyphW;

                    if (visualBaseL < groupBaseLeft) groupBaseLeft = visualBaseL;
                    if (visualBaseR > groupBaseRight) groupBaseRight = visualBaseR;
                }

                float totalClockWidth = groupBaseRight - groupBaseLeft;
                if (totalClockWidth <= 0f || groupBaseLeft < -screenWidth || groupBaseLeft > screenWidth * 2f) {
                    return true;
                }

                float desiredGroupLeft;
                if (XposedInit.clockAlign == 1) {
                    desiredGroupLeft = (screenWidth - totalClockWidth) / 2f;
                } else if (XposedInit.clockAlign == 2) {
                    desiredGroupLeft = screenWidth - sidePaddingPx - totalClockWidth;
                } else {
                    desiredGroupLeft = sidePaddingPx;
                }

                float groupDeltaX = (desiredGroupLeft - groupBaseLeft) * aodFactor;

                for (TextView part : activeClocks) {
                    part.setTag("ios8_main_clock");
                    disableParentClipping(part);
                    if (aodFactor > 0.05f) {
                        applyTranslationX(part, groupDeltaX);
                    }
                }

                float actualClockVisualLeft = groupBaseLeft + leadClock.getTranslationX();

                int paintColor = (leadClock.getPaint() != null) ? leadClock.getPaint().getColor() : leadClock.getCurrentTextColor();
                int liveColor = resolveLiveClockColor(context, paintColor);
                Typeface liveFont = leadClock.getTypeface();

                currentClockColor = liveColor;
                if (liveFont != null) currentClockFont = liveFont;

                syncDateAndIcons(dateTv, actualClockVisualLeft, totalClockWidth, aodFactor, screenWidth, liveColor, liveFont);
                return true;
            }
        });
    }

    private static List<TextView> getActiveClockParts(float statusBarLimitPx, float bottomLimitPx) {
        List<TextView> candidates = new ArrayList<>();
        float maxTextSize = 0f;
        int[] loc = new int[2];

        for (WeakReference<TextView> ref : clockPartRefs) {
            TextView tv = ref.get();
            if (tv == null || !tv.isAttachedToWindow() || !tv.isShown() || tv.getWidth() <= 0) continue;
            tv.getLocationOnScreen(loc);
            float topY = loc[1] - tv.getTranslationY();
            if (topY <= statusBarLimitPx || topY >= bottomLimitPx) continue;
            if (tv.getTextSize() > maxTextSize) {
                maxTextSize = tv.getTextSize();
            }
            candidates.add(tv);
        }

        List<TextView> result = new ArrayList<>();
        for (TextView tv : candidates) {
            if (Math.abs(tv.getTextSize() - maxTextSize) < 4f) {
                result.add(tv);
            }
        }
        return result;
    }

    private static void syncDateAndIcons(TextView primaryDate,
                                         float actualClockVisualLeft,
                                         float clockGlyphWidth,
                                         float aodFactor,
                                         int screenWidth,
                                         int liveColor,
                                         Typeface liveFont) {
        if (XposedInit.hideDateIcon) {
            for (WeakReference<ImageView> ref : dateIconRefs) {
                ImageView iv = ref.get();
                if (iv != null && iv.getVisibility() != View.GONE) {
                    iv.setTag("ios8_hidden_date_icon");
                    iv.setVisibility(View.GONE);
                }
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

        disableParentClipping(primaryDate);

        if (XposedInit.hideDateIcon) {
            if (primaryDate.getCompoundDrawablesRelative()[0] != null || primaryDate.getCompoundDrawables()[0] != null) {
                primaryDate.setCompoundDrawablesRelative(null, null, null, null);
                primaryDate.setCompoundDrawables(null, null, null, null);
                primaryDate.setCompoundDrawablePadding(0);
            }
            if (primaryDate.getPaddingLeft() != 0 || primaryDate.getPaddingStart() != 0) {
                primaryDate.setPadding(0, primaryDate.getPaddingTop(), 0, primaryDate.getPaddingBottom());
            }
        }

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

        View targetDateView = findKeyguardSliceContainer(primaryDate);
        float staticDateTextWidth = measureGlyphWidth(primaryDate);
        if (staticDateTextWidth <= 0f) return;

        int[] dLoc = new int[2];
        primaryDate.getLocationOnScreen(dLoc);
        float dateBaseLeft = dLoc[0] - targetDateView.getTranslationX();
        if (dateBaseLeft < -screenWidth || dateBaseLeft > screenWidth * 2f) return;

        float desiredDateVisualLeft;
        if (XposedInit.clockAlign == 1 || aodFactor <= 0.05f) {
            desiredDateVisualLeft = actualClockVisualLeft + (clockGlyphWidth - staticDateTextWidth) / 2f;
        } else if (XposedInit.clockAlign == 2) {
            desiredDateVisualLeft = (actualClockVisualLeft + clockGlyphWidth) - staticDateTextWidth;
        } else {
            desiredDateVisualLeft = actualClockVisualLeft;
        }

        float dateShiftX = desiredDateVisualLeft - dateBaseLeft;

        if (aodFactor > 0.05f) {
            applyTranslationX(targetDateView, dateShiftX);
        }
    }

    private static View findKeyguardSliceContainer(View dateTv) {
        ViewParent p = dateTv.getParent();
        int depth = 0;
        while (p instanceof View && depth < 3) {
            if (p.getClass().getName().endsWith("KeyguardSliceView")) {
                return (View) p;
            }
            p = p.getParent();
            depth++;
        }
        return dateTv;
    }

    private static void disableParentClipping(View v) {
        ViewParent p = v.getParent();
        int depth = 0;
        while (p instanceof ViewGroup && depth < 5) {
            ViewGroup vg = (ViewGroup) p;
            if (vg.getClipChildren()) vg.setClipChildren(false);
            if (vg.getClipToPadding()) vg.setClipToPadding(false);
            p = vg.getParent();
            depth++;
        }
    }

    private static void applyTranslationX(View v, float targetX) {
        if (Math.abs(v.getTranslationX() - targetX) > 0.25f) {
            v.setTranslationX(targetX);
        }
    }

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

        List<TextView> foundClockParts = new ArrayList<>();
        float maxTextSize = 0f;

        for (TextView tv : visibleTexts) {
            int[] loc = new int[2];
            tv.getLocationOnScreen(loc);
            float topY = loc[1] - tv.getTranslationY();
            if (topY <= statusBarLimitPx || topY >= bottomLimitPx) continue;

            String text = tv.getText() != null ? tv.getText().toString().trim() : "";
            String clsName = tv.getClass().getSimpleName();
            String resName = getResName(tv);

            boolean isClockClass = clsName.contains("FlexClock") || clsName.contains("DigitalClock") || clsName.contains("AnimatableClock");
            boolean isClockText = (text.contains(":") && text.length() <= 8) || (text.length() == 2 && TextUtilsIsDigits(text));
            if ((isClockClass || isClockText || (resName.contains("clock") && !resName.contains("status")))
                    && tv.getTextSize() >= minClockSizePx) {
                if (tv.getTextSize() > maxTextSize) {
                    maxTextSize = tv.getTextSize();
                }
                foundClockParts.add(tv);
            }
        }

        TextView primaryClock = null;
        for (TextView part : foundClockParts) {
            if (Math.abs(part.getTextSize() - maxTextSize) < 4f) {
                registerClockPart(part);
                if (primaryClock == null) primaryClock = part;
            }
        }

        if (primaryClock != null) {
            int[] cLoc = new int[2];
            primaryClock.getLocationOnScreen(cLoc);
            float clockBaseY = cLoc[1] - primaryClock.getTranslationY();
            float clockBottomY = clockBaseY + primaryClock.getHeight();
            float maxDateY = clockBottomY + (70f * density);

            TextView bestDate = null;
            TextView fallbackDate = null;
            List<WeakReference<TextView>> allCandidates = new ArrayList<>();

            for (TextView tv : visibleTexts) {
                if (Math.abs(tv.getTextSize() - maxTextSize) < 4f || tv.getTextSize() >= maxTextSize) continue;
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
                        && iv.getWidth() > 0 && iv.getWidth() < (36f * density)
                        && iv.getHeight() > 0 && iv.getHeight() < (36f * density)) {
                    dateIconRefs.add(new WeakReference<>(iv));
                }
            }
        }
    }

    private static boolean TextUtilsIsDigits(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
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
