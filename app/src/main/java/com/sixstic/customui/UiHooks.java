package com.sixstic.customui;

import android.appwidget.AppWidgetHostView;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.HashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public class UiHooks {

    private static WeakReference<ViewGroup> phoneStatusBarRef = new WeakReference<>(null);
    private static WeakReference<ViewGroup> keyguardStatusBarRef = new WeakReference<>(null);
    private static WeakReference<ViewGroup> shadeHeaderRef = new WeakReference<>(null);
    private static WeakReference<View> bottomLockRef = new WeakReference<>(null);
    private static WeakReference<ViewGroup> launcherRootRef = new WeakReference<>(null);

    private static volatile boolean dockNeedsRefresh = true;
    private static final HashMap<String, Integer> ID_CACHE = new HashMap<>();

    public static void initLegacyStatusBarHooks(ClassLoader classLoader) {
        hookViewInflate(classLoader,
                "com.android.systemui.statusbar.phone.PhoneStatusBarView",
                root -> {
                    phoneStatusBarRef = new WeakReference<>(root);
                    XposedInit.ensureReceiverAndPrefs(root.getContext());
                    if (XposedInit.legacyStatusBar) {
                        applyMainStatusBar(root);
                    }
                });

        hookViewInflate(classLoader,
                "com.android.systemui.statusbar.phone.KeyguardStatusBarView",
                root -> {
                    keyguardStatusBarRef = new WeakReference<>(root);
                    XposedInit.ensureReceiverAndPrefs(root.getContext());
                    if (XposedInit.legacyStatusBar) {
                        applyKeyguardStatusBar(root);
                    }
                });

        hookBottomLockIcon(classLoader);
        hookShadeClockTextSize();
        hookShadeClockScale();
        hookShadeHeader(classLoader);
    }

    public static void onSettingsUpdated() {
        dockNeedsRefresh = true;

        ViewGroup launcherRoot = launcherRootRef.get();
        if (launcherRoot != null && launcherRoot.isAttachedToWindow()) {
            launcherRoot.post(() -> {
                View hotseat = findViewByResName(launcherRoot, "hotseat");
                if (hotseat != null) {
                    updateDockAppearance(launcherRoot, hotseat, true);
                }
            });
        }

        ViewGroup mainSb = phoneStatusBarRef.get();
        if (mainSb != null && mainSb.isAttachedToWindow()) {
            mainSb.post(() -> {
                if (XposedInit.legacyStatusBar) {
                    applyMainStatusBar(mainSb);
                } else {
                    restoreMainStatusBar(mainSb);
                }
            });
        }

        ViewGroup kgSb = keyguardStatusBarRef.get();
        if (kgSb != null && kgSb.isAttachedToWindow()) {
            kgSb.post(() -> {
                if (XposedInit.legacyStatusBar) {
                    applyKeyguardStatusBar(kgSb);
                } else {
                    restoreKeyguardStatusBar(kgSb);
                }
            });
        }

        ViewGroup header = shadeHeaderRef.get();
        if (header != null && header.isAttachedToWindow()) {
            header.post(() -> {
                if (XposedInit.legacyStatusBar) {
                    applyShadeClockCenter(header);
                } else {
                    restoreShadeHeader(header);
                }
            });
        }

        View lock = bottomLockRef.get();
        if (lock != null && lock.isAttachedToWindow()) {
            lock.post(() -> {
                if (XposedInit.hideBottomLock) {
                    lock.setVisibility(View.GONE);
                    lock.setAlpha(0f);
                } else {
                    lock.setVisibility(View.VISIBLE);
                    lock.setAlpha(1f);
                    lock.setScaleX(1f);
                    lock.setScaleY(1f);
                }
            });
        }
    }

    private interface ViewAction {
        void run(ViewGroup root);
    }

    private static void hookViewInflate(ClassLoader classLoader, String className, ViewAction action) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, classLoader);
            XposedBridge.hookAllMethods(clazz, "onFinishInflate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof ViewGroup) {
                            action.run((ViewGroup) param.thisObject);
                        }
                    } catch (Throwable inner) {
                        XposedBridge.log("BetterLineage [Error " + className + "]: " + inner);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BetterLineage [Not found " + className + "]: " + t.getMessage());
        }
    }

    private static void hookShadeClockScale() {
        try {
            XposedBridge.hookAllMethods(View.class, "setScaleX", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (XposedInit.legacyStatusBar && param.thisObject instanceof View
                            && "ios8_shade_clock".equals(((View) param.thisObject).getTag())) {
                        param.args[0] = 1.0f;
                    }
                }
            });
            XposedBridge.hookAllMethods(View.class, "setScaleY", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (XposedInit.legacyStatusBar && param.thisObject instanceof View
                            && "ios8_shade_clock".equals(((View) param.thisObject).getTag())) {
                        param.args[0] = 1.0f;
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void hookShadeClockTextSize() {
        try {
            XposedBridge.hookAllMethods(TextView.class, "setTextSize", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!XposedInit.legacyStatusBar || !(param.thisObject instanceof TextView)) return;
                    TextView tv = (TextView) param.thisObject;
                    if (!"ios8_shade_clock".equals(tv.getTag())) return;

                    Context ctx = tv.getContext();
                    float maxPx = dpToPx(ctx, 14.5f);
                    if (param.args.length == 1 && param.args[0] instanceof Float) {
                        float sp = (Float) param.args[0];
                        if (sp > 14.5f) param.args[0] = 14f;
                    } else if (param.args.length == 2 && param.args[0] instanceof Integer && param.args[1] instanceof Float) {
                        int unit = (Integer) param.args[0];
                        float val = (Float) param.args[1];
                        float px = TypedValue.applyDimension(unit, val, ctx.getResources().getDisplayMetrics());
                        if (px > maxPx) {
                            param.args[0] = TypedValue.COMPLEX_UNIT_PX;
                            param.args[1] = maxPx;
                        }
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void hookBottomLockIcon(ClassLoader classLoader) {
        String[] lockViewClasses = {
                "com.android.keyguard.LockIconView",
                "com.android.systemui.keyguard.ui.view.DeviceEntryIconView"
        };
        for (String clsName : lockViewClasses) {
            try {
                Class<?> clazz = XposedHelpers.findClass(clsName, classLoader);
                XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View) {
                            attachLockVisibilityGuard((View) param.thisObject);
                        }
                    }
                });
                XposedBridge.hookAllMethods(clazz, "onFinishInflate", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View) {
                            attachLockVisibilityGuard((View) param.thisObject);
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private static void attachLockVisibilityGuard(final View v) {
        bottomLockRef = new WeakReference<>(v);
        if ("bl_lock_guarded".equals(v.getTag())) return;
        v.setTag("bl_lock_guarded");

        if (XposedInit.hideBottomLock) {
            v.setVisibility(View.GONE);
            v.setAlpha(0f);
            v.setScaleX(0f);
            v.setScaleY(0f);
        }

        v.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (XposedInit.hideBottomLock) {
                    if (v.getVisibility() != View.GONE) v.setVisibility(View.GONE);
                    if (v.getAlpha() != 0f) v.setAlpha(0f);
                    if (v.getScaleX() != 0f) v.setScaleX(0f);
                    if (v.getScaleY() != 0f) v.setScaleY(0f);
                }
                return true;
            }
        });
    }

    private static void hookShadeHeader(ClassLoader classLoader) {
        String[] candidates = {
                "com.android.systemui.shade.ShadeHeaderController",
                "com.android.systemui.shade.LargeScreenShadeHeaderController"
        };
        for (String className : candidates) {
            try {
                Class<?> clazz = XposedHelpers.findClass(className, classLoader);
                XposedBridge.hookAllMethods(clazz, "onViewAttached", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Object viewObj = findFieldRecursive(param.thisObject, "mView");
                            if (viewObj instanceof ViewGroup) {
                                ViewGroup header = (ViewGroup) viewObj;
                                shadeHeaderRef = new WeakReference<>(header);
                                XposedInit.ensureReceiverAndPrefs(header.getContext());
                                if (XposedInit.legacyStatusBar) {
                                    applyShadeClockCenter(header);
                                }
                            }
                        } catch (Throwable inner) {
                            XposedBridge.log("BetterLineage [Error ShadeHeader]: " + inner);
                        }
                    }
                });
                return;
            } catch (Throwable ignored) {
            }
        }
    }

    private static Object findFieldRecursive(Object target, String fieldName) throws Exception {
        Class<?> current = target.getClass();
        while (current != null) {
            try {
                java.lang.reflect.Field f = current.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException e) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private static int dpToPx(Context context, float dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    private static void applyMainStatusBar(ViewGroup statusBar) {
        View existing = statusBar.findViewWithTag("ios8_main");
        if (existing != null) {
            existing.setVisibility(View.VISIBLE);
            return;
        }
        Context context = statusBar.getContext();

        View clock = findByName(statusBar, context, "clock");
        View statusIcons = findByName(statusBar, context, "statusIcons");
        View notifArea = findByName(statusBar, context, "notification_icon_area");

        if (clock == null || statusIcons == null) return;
        if (notifArea != null) notifArea.setVisibility(View.GONE);

        removeFromParent(clock);
        removeFromParent(statusIcons);

        FrameLayout overlay = new FrameLayout(context);
        overlay.setTag("ios8_main");

        LinearLayout leftBox = new LinearLayout(context);
        leftBox.setOrientation(LinearLayout.HORIZONTAL);
        leftBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        leftBox.setPadding(dpToPx(context, 10), 0, 0, 0);
        leftBox.addView(statusIcons);

        FrameLayout centerBox = new FrameLayout(context);
        centerBox.addView(clock, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        overlay.addView(leftBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
        overlay.addView(centerBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        statusBar.addView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private static void restoreMainStatusBar(ViewGroup statusBar) {
        View overlay = statusBar.findViewWithTag("ios8_main");
        if (overlay != null) {
            overlay.setVisibility(View.GONE);
        }
        View notifArea = findByName(statusBar, statusBar.getContext(), "notification_icon_area");
        if (notifArea != null) {
            notifArea.setVisibility(View.VISIBLE);
        }
    }

    private static void applyKeyguardStatusBar(ViewGroup keyguardBar) {
        View existingLock = keyguardBar.findViewWithTag("ios8_kg_lock_holder");
        if (existingLock != null) {
            existingLock.setVisibility(View.VISIBLE);
        }
        if ("ios8_kg_done".equals(keyguardBar.getTag())) return;
        keyguardBar.setTag("ios8_kg_done");

        final Context context = keyguardBar.getContext();
        final View statusIcons = findByName(keyguardBar, context, "statusIcons");
        final View carrierText = findByName(keyguardBar, context, "keyguard_carrier_text");

        ImageView topLock = new ImageView(context);
        int lockResId = context.getResources().getIdentifier("ic_lock_lock", "drawable", "android");
        if (lockResId != 0) {
            Drawable d = context.getDrawable(lockResId);
            if (d != null) {
                d = d.mutate();
                d.setTint(Color.WHITE);
                topLock.setImageDrawable(d);
            }
        }
        int iconSize = dpToPx(context, 14);
        FrameLayout centerLockHolder = new FrameLayout(context);
        centerLockHolder.setTag("ios8_kg_lock_holder");
        centerLockHolder.addView(topLock, new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER));
        keyguardBar.addView(centerLockHolder, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (statusIcons == null) return;
        keyguardBar.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!XposedInit.legacyStatusBar) {
                    if (statusIcons.getTranslationX() != 0f) statusIcons.setTranslationX(0f);
                    if (carrierText != null && carrierText.getVisibility() == View.GONE) {
                        carrierText.setVisibility(View.VISIBLE);
                    }
                    return true;
                }
                if (carrierText != null && carrierText.getVisibility() != View.GONE) {
                    carrierText.setVisibility(View.GONE);
                }
                int[] loc = new int[2];
                statusIcons.getLocationOnScreen(loc);
                float currentX = loc[0] - statusIcons.getTranslationX();
                float targetX = dpToPx(context, 10);
                if (currentX > 0) {
                    statusIcons.setTranslationX(targetX - currentX);
                }
                return true;
            }
        });
    }

    private static void restoreKeyguardStatusBar(ViewGroup keyguardBar) {
        View lockHolder = keyguardBar.findViewWithTag("ios8_kg_lock_holder");
        if (lockHolder != null) {
            lockHolder.setVisibility(View.GONE);
        }
        Context context = keyguardBar.getContext();
        View statusIcons = findByName(keyguardBar, context, "statusIcons");
        if (statusIcons != null) statusIcons.setTranslationX(0f);
        View carrierText = findByName(keyguardBar, context, "keyguard_carrier_text");
        if (carrierText != null) carrierText.setVisibility(View.VISIBLE);
    }

    private static void applyShadeClockCenter(final ViewGroup header) {
        final Context context = header.getContext();
        final View clockView = findByName(header, context, "clock");
        final View dateView = findByName(header, context, "date");
        final View carrierGroup = findByName(header, context, "carrier_group");
        final View systemIcons = findByName(header, context, "shade_header_system_icons");

        if (clockView != null) {
            clockView.setTag("ios8_shade_clock");
            clockView.setScaleX(1.0f);
            clockView.setScaleY(1.0f);
            if (clockView instanceof TextView && dateView instanceof TextView) {
                float datePx = ((TextView) dateView).getTextSize();
                if (datePx > 0f) {
                    ((TextView) clockView).setTextSize(TypedValue.COMPLEX_UNIT_PX, datePx);
                }
            }
        }

        if ("ios8_qs_done".equals(header.getTag())) return;
        header.setTag("ios8_qs_done");

        header.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!XposedInit.legacyStatusBar) {
                    if (dateView != null && dateView.getTranslationX() != 0f) dateView.setTranslationX(0f);
                    if (clockView != null) {
                        if (clockView.getTranslationX() != 0f) clockView.setTranslationX(0f);
                        if (clockView.getTranslationY() != 0f) clockView.setTranslationY(0f);
                    }
                    return true;
                }

                int screenWidth = context.getResources().getDisplayMetrics().widthPixels;

                if (dateView != null && dateView.getWidth() > 0) {
                    if (dateView.getVisibility() == View.GONE) {
                        dateView.setVisibility(View.VISIBLE);
                    }
                    int[] dateLoc = new int[2];
                    dateView.getLocationOnScreen(dateLoc);
                    float rawDateLeftX = dateLoc[0] - dateView.getTranslationX();
                    float leftMarginPx = dpToPx(context, 16);
                    dateView.setTranslationX(leftMarginPx - rawDateLeftX);
                }

                if (clockView != null && clockView.getWidth() > 0) {
                    float syncAlpha = header.getAlpha();
                    if (systemIcons != null && systemIcons.getAlpha() < syncAlpha) {
                        syncAlpha = systemIcons.getAlpha();
                    }
                    if (dateView != null && dateView.getAlpha() < syncAlpha) {
                        syncAlpha = dateView.getAlpha();
                    }
                    clockView.setAlpha(syncAlpha);

                    int[] clockLoc = new int[2];
                    clockView.getLocationOnScreen(clockLoc);
                    float rawLeftX = clockLoc[0] - clockView.getTranslationX();
                    float centerTargetX = (screenWidth - clockView.getWidth()) / 2f;
                    clockView.setTranslationX(centerTargetX - rawLeftX);

                    View refView = (dateView != null && dateView.getHeight() > 0) ? dateView : carrierGroup;
                    if (refView != null && refView.getHeight() > 0) {
                        int[] refLoc = new int[2];
                        refView.getLocationOnScreen(refLoc);
                        float rawTopY = clockLoc[1] - clockView.getTranslationY();
                        float targetCenterY = refLoc[1] + (refView.getHeight() - clockView.getHeight()) / 2f;
                        clockView.setTranslationY(targetCenterY - rawTopY);
                    }
                }
                return true;
            }
        });
    }

    private static void restoreShadeHeader(ViewGroup header) {
        Context context = header.getContext();
        View clockView = findByName(header, context, "clock");
        View dateView = findByName(header, context, "date");
        if (dateView != null) dateView.setTranslationX(0f);
        if (clockView != null) {
            clockView.setTag(null);
            clockView.setTranslationX(0f);
            clockView.setTranslationY(0f);
            clockView.setAlpha(1f);
        }
    }

    // =========================================================================
    // РР”Р•РђР›Р¬РќРћР• Р’Р«Р РђР’РќРР’РђРќРР• Р”РћРљ-РџРђРќР•Р›Р РџРћ Р’РР”Р–Р•РўРЈ GOOGLE + MONET / CUSTOM Р¦Р’Р•Рў
    // =========================================================================

    public static void attachLauncherDockSync(final ViewGroup root) {
        if (root == null) return;
        launcherRootRef = new WeakReference<>(root);
        if ("bl_attached".equals(root.getTag())) return;
        root.setTag("bl_attached");

        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            private long lastCheck = 0L;
            private WeakReference<View> hotseatRef = new WeakReference<>(null);
            private String lastSignature = "";

            @Override
            public boolean onPreDraw() {
                long now = System.currentTimeMillis();
                View hotseat = hotseatRef.get();
                if (hotseat == null || now - lastCheck > 400L) {
                    lastCheck = now;
                    hotseat = findViewByResName(root, "hotseat");
                    hotseatRef = new WeakReference<>(hotseat);
                }
                if (hotseat == null || hotseat.getWidth() <= 0 || hotseat.getHeight() <= 0) {
                    return true;
                }

                if (!XposedInit.iosDockEnabled) {
                    if (hotseat.getBackground() instanceof LayerDrawable || hotseat.getBackground() instanceof GradientDrawable) {
                        hotseat.setBackground(null);
                        lastSignature = "";
                    }
                    return true;
                }

                String sig = buildDockSignature(root, hotseat);
                if (dockNeedsRefresh || !sig.equals(lastSignature) || !(hotseat.getBackground() instanceof LayerDrawable)) {
                    dockNeedsRefresh = false;
                    lastSignature = sig;
                    updateDockAppearance(root, hotseat, false);
                }
                return true;
            }
        });
    }

    private static String buildDockSignature(ViewGroup root, View hotseat) {
        int[] hsLoc = new int[2];
        hotseat.getLocationOnScreen(hsLoc);
        View widget = findGoogleSearchWidget(root);
        int wLeft = widget != null ? getScreenLeft(widget) : -1;
        int wRight = widget != null ? (wLeft + widget.getWidth()) : -1;
        return XposedInit.dockColorMode + "|" + XposedInit.dockCustomColor + "|"
                + XposedInit.dockAlpha + "|" + XposedInit.dockRadius + "|"
                + XposedInit.dockPaddingV + "|" + XposedInit.dockOffsetH + "|"
                + hsLoc[0] + "|" + hsLoc[1] + "|" + hotseat.getWidth() + "|" + hotseat.getHeight()
                + "|" + wLeft + "|" + wRight;
    }

    private static void updateDockAppearance(ViewGroup root, View hotseat, boolean force) {
        Context ctx = hotseat.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;

        int[] hsLoc = new int[2];
        hotseat.getLocationOnScreen(hsLoc);
        int hsLeft = hsLoc[0];
        int hsTop = hsLoc[1];
        int hsWidth = hotseat.getWidth();
        int hsHeight = hotseat.getHeight();
        if (hsWidth <= 0 || hsHeight <= 0) return;

        // 1. РќР°С…РѕРґРёРј СЂРµР°Р»СЊРЅС‹Рµ РіСЂР°РЅРёС†С‹ РёРєРѕРЅРѕРє РІРЅСѓС‚СЂРё hotseat (С‡С‚РѕР±С‹ РІРµСЂС… Рё РЅРёР· Р±С‹Р»Рё СЃС‚СЂРѕРіРѕ СЃРёРјРјРµС‚СЂРёС‡РЅС‹)
        int[] iconsBounds = new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        collectDockIconBounds(hotseat, iconsBounds);

        int padV = Math.round(XposedInit.dockPaddingV * density);
        int insetTop;
        int insetBottom;

        if (iconsBounds[1] != Integer.MAX_VALUE && iconsBounds[3] > iconsBounds[1]) {
            int desiredTopScreen = iconsBounds[1] - padV;
            int desiredBottomScreen = iconsBounds[3] + padV;
            insetTop = Math.max(0, desiredTopScreen - hsTop);
            insetBottom = Math.max(0, (hsTop + hsHeight) - desiredBottomScreen);
        } else {
            insetTop = Math.max(0, hotseat.getPaddingTop() - padV);
            insetBottom = Math.max(0, hotseat.getPaddingBottom() - padV);
        }

        // 2. РРґРµР°Р»СЊРЅРѕРµ РІС‹СЂР°РІРЅРёРІР°РЅРёРµ Р»РµРІРѕРіРѕ Рё РїСЂР°РІРѕРіРѕ РєСЂР°СЏ РїРѕ РІРёРґР¶РµС‚Сѓ Google (РёР»Рё СЃРµС‚РєРµ Workspace)
        View targetRef = findGoogleSearchWidget(root);
        if (targetRef == null) {
            targetRef = findWorkspaceCellLayout(root);
        }

        int fineOffsetPx = Math.round(XposedInit.dockOffsetH * density);
        int insetLeft;
        int insetRight;

        if (targetRef != null && targetRef.getWidth() > 0) {
            int[] refLoc = new int[2];
            targetRef.getLocationOnScreen(refLoc);
            int targetLeft = refLoc[0] + targetRef.getPaddingLeft();
            int targetRight = refLoc[0] + targetRef.getWidth() - targetRef.getPaddingRight();

            insetLeft = Math.max(0, (targetLeft - hsLeft) - fineOffsetPx);
            insetRight = Math.max(0, ((hsLeft + hsWidth) - targetRight) - fineOffsetPx);
        } else {
            int defaultSide = Math.round(16f * density) - fineOffsetPx;
            insetLeft = Math.max(0, defaultSide);
            insetRight = Math.max(0, defaultSide);
        }

        // Р—Р°С‰РёС‚Р° РѕС‚ СЃС…Р»РѕРїС‹РІР°РЅРёСЏ
        if (insetLeft + insetRight >= hsWidth - Math.round(40f * density)) {
            insetLeft = Math.round(12f * density);
            insetRight = Math.round(12f * density);
        }
        if (insetTop + insetBottom >= hsHeight - Math.round(24f * density)) {
            insetTop = 0;
            insetBottom = 0;
        }

        // 3. Р’С‹С‡РёСЃР»СЏРµРј РёС‚РѕРіРѕРІС‹Р№ С†РІРµС‚ (Default / Monet / Custom) Рё Р°Р»СЊС„Р°-РєР°РЅР°Р»
        int baseColor = resolveDockBaseColor(ctx);
        int alpha255 = Math.max(0, Math.min(255, Math.round((XposedInit.dockAlpha / 100f) * 255f)));
        int finalFillColor = (baseColor & 0x00FFFFFF) | (alpha255 << 24);

        int strokeAlpha = Math.min(90, Math.round(alpha255 * 0.45f) + 18);
        int strokeColor = isDarkTheme(ctx)
                ? Color.argb(strokeAlpha, 255, 255, 255)
                : Color.argb(strokeAlpha, 255, 255, 255);

        GradientDrawable pill = new GradientDrawable();
        pill.setShape(GradientDrawable.RECTANGLE);
        pill.setCornerRadius(XposedInit.dockRadius * density);
        pill.setColor(finalFillColor);
        pill.setStroke(Math.max(1, Math.round(1f * density)), strokeColor);

        LayerDrawable layer = new LayerDrawable(new Drawable[]{pill});
        layer.setLayerInset(0, insetLeft, insetTop, insetRight, insetBottom);
        hotseat.setBackground(layer);
    }

    private static int resolveDockBaseColor(Context ctx) {
        int mode = XposedInit.dockColorMode;
        boolean dark = isDarkTheme(ctx);

        if (mode == 1) { // Monet (Material You)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    int resId = dark
                            ? android.R.color.system_neutral1_800
                            : android.R.color.system_accent1_100;
                    return ctx.getColor(resId);
                } catch (Throwable ignored) {
                }
            }
            return dark ? Color.rgb(32, 33, 36) : Color.rgb(240, 244, 249);
        } else if (mode == 2) { // Custom HEX
            try {
                String hex = XposedInit.dockCustomColor.trim();
                if (!hex.startsWith("#")) hex = "#" + hex;
                return Color.parseColor(hex);
            } catch (Throwable ignored) {
                return Color.rgb(32, 33, 36);
            }
        }

        // Default (0)
        return dark ? Color.rgb(28, 28, 30) : Color.rgb(255, 255, 255);
    }

    private static boolean isDarkTheme(Context ctx) {
        int nightModeFlags = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return nightModeFlags == Configuration.UI_MODE_NIGHT_YES;
    }

    private static void collectDockIconBounds(View v, int[] outBounds) {
        if (v == null || v.getVisibility() != View.VISIBLE) return;
        String clsName = v.getClass().getName();
        if (v instanceof TextView || clsName.contains("BubbleTextView") || clsName.contains("FolderIcon")) {
            if (v.getWidth() > 0 && v.getHeight() > 0) {
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                if (loc[0] < outBounds[0]) outBounds[0] = loc[0];
                if (loc[1] < outBounds[1]) outBounds[1] = loc[1];
                if (loc[0] + v.getWidth() > outBounds[2]) outBounds[2] = loc[0] + v.getWidth();
                if (loc[1] + v.getHeight() > outBounds[3]) outBounds[3] = loc[1] + v.getHeight();
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectDockIconBounds(vg.getChildAt(i), outBounds);
            }
        }
    }

    private static View findGoogleSearchWidget(View v) {
        if (v == null || v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof AppWidgetHostView) {
            AppWidgetHostView host = (AppWidgetHostView) v;
            if (host.getAppWidgetInfo() != null && host.getAppWidgetInfo().provider != null) {
                String pkg = host.getAppWidgetInfo().provider.getPackageName();
                if ("com.google.android.googlequicksearchbox".equals(pkg) && host.getWidth() > 0) {
                    return host;
                }
            }
        }
        String clsName = v.getClass().getName();
        if ((clsName.contains("SearchContainerView") || clsName.contains("QsbContainerView")) && v.getWidth() > 0) {
            return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findGoogleSearchWidget(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View findWorkspaceCellLayout(View v) {
        if (v == null || v.getVisibility() != View.VISIBLE) return null;
        String clsName = v.getClass().getName();
        if (clsName.endsWith("CellLayout") && v.getParent() != null
                && v.getParent().getClass().getName().endsWith("Workspace") && v.getWidth() > 0) {
            return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findWorkspaceCellLayout(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static int getScreenLeft(View v) {
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        return loc[0];
    }

    private static View findByName(View root, Context context, String name) {
        int id = context.getResources().getIdentifier(name, "id", "com.android.systemui");
        return id != 0 ? root.findViewById(id) : null;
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

    private static void removeFromParent(View view) {
        if (view != null && view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }
}
