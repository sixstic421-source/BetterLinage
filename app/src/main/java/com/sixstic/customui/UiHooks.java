package com.sixstic.customui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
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

    private static final HashMap<String, Integer> ID_CACHE = new HashMap<>();

    public static void initLegacyStatusBarHooks(ClassLoader classLoader) {
        // 1. РћСЃРЅРѕРІРЅРѕР№ СЃС‚Р°С‚СѓСЃ-Р±Р°СЂ (СЂР°Р±РѕС‡РёР№ СЃС‚РѕР» / РїСЂРёР»РѕР¶РµРЅРёСЏ)
        hookViewInflate(classLoader,
                "com.android.systemui.statusbar.phone.PhoneStatusBarView",
                root -> {
                    phoneStatusBarRef = new WeakReference<>(root);
                    XposedInit.ensureReceiverAndPrefs(root.getContext());
                    if (XposedInit.legacyStatusBar) {
                        applyMainStatusBar(root);
                    }
                });

        // 2. Р­РєСЂР°РЅ Р±Р»РѕРєРёСЂРѕРІРєРё (СЃРµС‚СЊ/Wi-Fi СЃР»РµРІР° + Р·Р°РјРѕРє РїРѕ С†РµРЅС‚СЂСѓ СЃС‚Р°С‚СѓСЃ-Р±Р°СЂР°)
        hookViewInflate(classLoader,
                "com.android.systemui.statusbar.phone.KeyguardStatusBarView",
                root -> {
                    keyguardStatusBarRef = new WeakReference<>(root);
                    XposedInit.ensureReceiverAndPrefs(root.getContext());
                    if (XposedInit.legacyStatusBar) {
                        applyKeyguardStatusBar(root);
                    }
                });

        // 3. РџРѕР»РЅРѕРµ СЃРєСЂС‹С‚РёРµ РЅРёР¶РЅРµРіРѕ Р·Р°РјРєР° РЅР° СЌРєСЂР°РЅРµ Р±Р»РѕРєРёСЂРѕРІРєРё (РїРѕ РЅР°СЃС‚СЂРѕР№РєРµ KEY_LS_HIDE_LOCK)
        hookBottomLockIcon(classLoader);

        // 4. РќР°РјРµСЂС‚РІРѕ Р±Р»РѕРєРёСЂСѓРµРј СѓРІРµР»РёС‡РµРЅРёРµ С€СЂРёС„С‚Р° Рё РјР°СЃС€С‚Р°Р±Р° (scaleX/scaleY) С‡Р°СЃРѕРІ РІ С€С‚РѕСЂРєРµ
        hookShadeClockTextSize();
        hookShadeClockScale();

        // 5. РћС‚РєСЂС‹С‚Р°СЏ Рё РєРѕРјРїР°РєС‚РЅР°СЏ С€С‚РѕСЂРєР°: РґР°С‚Р° СЃР»РµРІР°, С‡Р°СЃС‹ СЃС‚СЂРѕРіРѕ РїРѕ С†РµРЅС‚СЂСѓ РІ СЂСЏРґ СЃ РґР°С‚РѕР№
        hookShadeHeader(classLoader);
    }

    public static void onSettingsUpdated() {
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
                        XposedBridge.log("BetterLineage [РћС€РёР±РєР° " + className + "]: " + inner);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BetterLineage [РљР»Р°СЃСЃ РЅРµ РЅР°Р№РґРµРЅ " + className + "]: " + t.getMessage());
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
                            XposedBridge.log("BetterLineage [РћС€РёР±РєР° ShadeHeader]: " + inner);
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
