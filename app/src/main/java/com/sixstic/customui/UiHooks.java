package com.sixstic.customui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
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

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class UiHooks {

    public static volatile int currentClockColor = Color.TRANSPARENT;
    public static volatile Typeface currentClockFont = null;
    public static volatile float targetClockX = 0f;
    public static volatile float targetDateX = 0f;

    private static final Interpolator IOS_EASE_OUT = new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);

    private static volatile long lastScanMs = 0L;
    private static volatile WeakReference<TextView> clockRef = new WeakReference<>(null);
    private static final List<WeakReference<TextView>> dateRefs = new ArrayList<>();
    private static final List<WeakReference<ImageView>> dateIconRefs = new ArrayList<>();
    private static volatile WeakReference<View> lockRef = new WeakReference<>(null);
    private static volatile WeakReference<View> sbClockRef = new WeakReference<>(null);
    private static final android.util.SparseArray<String> NAME_CACHE = new android.util.SparseArray<>();
    private static final java.util.HashMap<String, Integer> ID_CACHE = new java.util.HashMap<>();
    private static volatile WeakReference<View> sbLeftRef = new WeakReference<>(null);
    private static volatile WeakReference<View> sbWifiRef = new WeakReference<>(null);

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
    
    public static void interceptEarlyView(View v) {
        if (v == null || !XposedInit.syncDateEnabled || currentClockColor == Color.TRANSPARENT) return;
        if ("ios8_synced_date".equals(v.getTag()) || "ios8_main_clock".equals(v.getTag())) return;

        TextView clockTv = clockRef.get();
        if (clockTv == null || !clockTv.isShown() || v == clockTv) return;

        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            if (tv.getTextSize() >= clockTv.getTextSize()) return;
            if (isInsideMediaOrNotification(tv)) return;

            int[] cLoc = new int[2];
            clockTv.getLocationOnScreen(cLoc);
            float clockBaseY = cLoc[1] - clockTv.getTranslationY();
            float maxDateY = clockBaseY + clockTv.getHeight() + (55f * tv.getResources().getDisplayMetrics().density);

            int[] loc = new int[2];
            tv.getLocationOnScreen(loc);
            float topY = loc[1] - tv.getTranslationY();

            if (topY >= (clockBaseY - 25f * tv.getResources().getDisplayMetrics().density) && topY <= maxDateY) {
                tv.setTag("ios8_synced_date");
                tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
                tv.setTextColor(currentClockColor);
                if (currentClockFont != null) tv.setTypeface(currentClockFont);
                // Запускаем немедленный пересчёт позиции строки в этом же кадре
                lastScanMs = 0L;
            }
        }
    }

    public static void attachOptimizedSystemUi(final ViewGroup root) {
        if (root == null || !"com.android.systemui".equals(root.getContext().getPackageName())) return;
        if ("bl_attached".equals(root.getTag())) return;
        root.setTag("bl_attached");

        final Context context = root.getContext();
        final float density = context.getResources().getDisplayMetrics().density;
        final float minClockSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 22f, context.getResources().getDisplayMetrics());
        final float statusBarLimitPx = 42f * density;
        final float sidePaddingPx = 24f * density;

        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                long now = System.currentTimeMillis();
                TextView clockTv = clockRef.get();

                            boolean needRescan = (clockTv == null || !clockTv.isAttachedToWindow() || !clockTv.isShown());
                if (!needRescan) {
                    for (WeakReference<TextView> ref : dateRefs) {
                        TextView d = ref.get();
                        if (d == null || !d.isShown()) {
                            needRescan = true;
                            break;
                        }
                    }
                }

                if ((needRescan && now - lastScanMs > 60L) || (now - lastScanMs > 200L)) {
                    lastScanMs = now;
                    scanKeyguardAndStatusBar(root, context, density, minClockSizePx, statusBarLimitPx);
                    clockTv = clockRef.get();
                }

                updateStatusBarFast(root.getWidth(), density);

                View lockView = lockRef.get();
                if (lockView != null) applyLockState(lockView);

                if (clockTv == null || !clockTv.isShown() || clockTv.getWidth() <= 0) return true;

                int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
                float clockShiftX = calculateAlignShiftX(clockTv, XposedInit.clockAlign, screenWidth, sidePaddingPx);

                targetClockX = clockShiftX;
                clockTv.setTag("ios8_main_clock");
                applyAlignGravity(clockTv, XposedInit.clockAlign);
                applyTranslationX(clockTv, clockShiftX);

                int paintColor = (clockTv.getPaint() != null) ? clockTv.getPaint().getColor() : clockTv.getCurrentTextColor();
                int liveColor = resolveLiveClockColor(context, paintColor);
                Typeface liveFont = clockTv.getTypeface();

                currentClockColor = liveColor;
                if (liveFont != null) currentClockFont = liveFont;

                syncDateAndIcons(density, screenWidth, sidePaddingPx, liveColor, liveFont);
                return true;
            }
        });
    }
    private static boolean looksLikeDateText(TextView tv) {
        String resName = getResName(tv).toLowerCase();
        if (resName.contains("title") || resName.contains("artist") || resName.contains("track")
                || resName.contains("subtitle") || resName.contains("song") || resName.contains("album")) {
            return false;
        }
        if (resName.contains("date") || resName.contains("clock_date")) return true;

        String text = tv.getText() != null ? tv.getText().toString().trim() : "";
        // Дата всегда короткая (обычно 6-20 символов) и не содержит длинных тире/скобок как треки
        if (text.length() < 4 || text.length() > 24 || text.contains(" - ") || text.contains("[") || text.contains("(")) {
            return false;
        }
        // Должна содержать хотя бы одну цифру (число месяца)
        for (int i = 0; i < text.length(); i++) {
            if (Character.isDigit(text.charAt(i))) return true;
        }
        return false;
    }

           private static void scanKeyguardAndStatusBar(ViewGroup root, Context context, float density, float minClockSizePx, float statusBarLimitPx) {
        float bottomLimitPx = context.getResources().getDisplayMetrics().heightPixels * 0.65f;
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
            if ((text.contains(":") && text.length() <= 8 || (resName.contains("clock") && !resName.contains("status")))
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

            List<WeakReference<TextView>> newDates = new ArrayList<>();
            for (TextView tv : visibleTexts) {
                if (tv == foundClock || tv.getTextSize() >= foundClock.getTextSize()) continue;
                int[] loc = new int[2];
                tv.getLocationOnScreen(loc);
                float baseTopY = loc[1] - tv.getTranslationY();
                if (baseTopY > statusBarLimitPx && baseTopY >= (clockBaseY - 25f * density) && baseTopY <= maxDateY) {
                    newDates.add(new WeakReference<>(tv));
                }
            }
            if (!newDates.isEmpty()) {
                dateRefs.clear();
                dateRefs.addAll(newDates);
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

 private static void syncDateAndIcons(float density, int screenWidth, float sidePaddingPx,
                                      int liveColor, Typeface liveFont) {
     // 1. Скрываем все лишние иконки в области даты (будильник, "Не беспокоить" и т.д.)
     for (WeakReference<ImageView> ref : dateIconRefs) {
         ImageView iv = ref.get();
         if (iv != null && iv.getVisibility() != View.GONE) {
             iv.setTag("ios8_hidden_date_icon");
             iv.setVisibility(View.GONE);
         }
     }

     // 2. Собираем ТОЛЬКО реально видимые в данный момент текстовые элементы под часами
     List<TextView> activeTexts = new ArrayList<>();
     for (WeakReference<TextView> ref : dateRefs) {
         TextView tv = ref.get();
         if (tv != null && tv.isAttachedToWindow() && tv.isShown() && tv.getAlpha() > 0.05f && tv.getWidth() > 0) {
             activeTexts.add(tv);
         }
     }
     if (activeTexts.isEmpty()) return;

     List<TextView> processed = new ArrayList<>();
     for (TextView anchor : activeTexts) {
         if (processed.contains(anchor)) continue;

         int[] aLoc = new int[2];
         anchor.getLocationOnScreen(aLoc);
         float anchorY = (aLoc[1] - anchor.getTranslationY()) + (anchor.getHeight() / 2f);

         List<TextView> sameRow = new ArrayList<>();
         for (TextView item : activeTexts) {
             int[] loc = new int[2];
             item.getLocationOnScreen(loc);
             float itemY = (loc[1] - item.getTranslationY()) + (item.getHeight() / 2f);
             if (Math.abs(itemY - anchorY) <= 14f * density) {
                 sameRow.add(item);
                 processed.add(item);
             }
         }

         if (sameRow.isEmpty()) continue;

         TextView primaryTv = sameRow.get(0);
         float minBaseLeft = Float.MAX_VALUE;
         for (TextView tv : sameRow) {
             int[] loc = new int[2];
             tv.getLocationOnScreen(loc);
             float bLeft = loc[0] - tv.getTranslationX();
             if (bLeft < minBaseLeft) {
                 minBaseLeft = bLeft;
                 primaryTv = tv;
             }
         }

         for (TextView tv : sameRow) {
             if (tv != primaryTv) {
                 if (tv.getVisibility() != View.GONE) {
                     tv.setTag("ios8_hidden_alarm_text");
                     tv.setVisibility(View.GONE);
                 }
                 continue;
             }

             float textWidth = getEffectiveTextWidth(tv);
             float targetLeft;
             if (XposedInit.clockAlign == 1) {
                 targetLeft = (screenWidth - textWidth) / 2f;
             } else if (XposedInit.clockAlign == 2) {
                 targetLeft = screenWidth - sidePaddingPx - textWidth;
             } else {
                 targetLeft = sidePaddingPx;
             }

             float deltaX = targetLeft - minBaseLeft;
             targetDateX = deltaX;
             applyTranslationX(tv, deltaX);

             if (XposedInit.syncDateEnabled) {
                 if (!"ios8_synced_date".equals(tv.getTag())) {
                     tv.setTag("ios8_synced_date");
                     tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
                 }
                 if (tv.getCurrentTextColor() != liveColor) tv.setTextColor(liveColor);
                 if (tv.getPaint() != null && tv.getPaint().getColor() != liveColor) tv.getPaint().setColor(liveColor);
                 if (liveFont != null && tv.getTypeface() != liveFont) tv.setTypeface(liveFont);
                 if (tv.getAlpha() < 0.95f && tv.getAlpha() > 0.2f) tv.setAlpha(1.0f);
             } else if ("ios8_synced_date".equals(tv.getTag())) {
                 tv.setTag(null);
             }
         }
     }
 }

        private static float calculateAlignShiftX(TextView tv, int align, float screenWidth, float sidePadding) {
        // Не пересчитываем позицию, пока View находится в процессе системной анимации или перехода в AOD
        if (tv.isLayoutRequested() || Math.abs(tv.getScaleX() - 1.0f) > 0.02f) {
            return targetClockX;
        }

        int[] loc = new int[2];
        tv.getLocationOnScreen(loc);
        float baseLeft = loc[0] - tv.getTranslationX();
        float effectiveWidth = getEffectiveTextWidth(tv);

        // Защита от некорректных координат во время переключения экранов
        if (effectiveWidth <= 0f || baseLeft < -screenWidth * 0.5f || baseLeft > screenWidth * 1.5f) {
            return targetClockX;
        }

        if (align == 1) return ((screenWidth - effectiveWidth) / 2f) - baseLeft;
        if (align == 2) return (screenWidth - sidePadding - effectiveWidth) - baseLeft;
        return sidePadding - baseLeft;
    }

private static void applyAlignGravity(TextView tv, int align) {
int desiredHoriz = (align == 1) ? Gravity.CENTER_HORIZONTAL : (align == 2 ? Gravity.END : Gravity.START);
int current = tv.getGravity();
if ((current & Gravity.HORIZONTAL_GRAVITY_MASK) != desiredHoriz) {
tv.setGravity((current & ~Gravity.HORIZONTAL_GRAVITY_MASK) | desiredHoriz);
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
applyTranslationX(clockView, ((barWidth - clockView.getWidth()) / 2f) - (loc[0] - clockView.getTranslationX()));
}
if (wifiView != null && wifiView.getVisibility() == View.VISIBLE && wifiView.getWidth() > 0) {
wifiView.setTag("ios8_sb_moved");
int[] wifiLoc = new int[2];
wifiView.getLocationOnScreen(wifiLoc);
applyTranslationX(wifiView, (14f * density) - (wifiLoc[0] - wifiView.getTranslationX()));
if (leftSide != null && leftSide != clockView) {
leftSide.setTag("ios8_sb_moved");
applyTranslationX(leftSide, wifiView.getWidth() + (6f * density));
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
applyTranslationX(v, 0f);
}
}
private static void applyTranslationX(View v, float targetX) {
if (Math.abs(v.getTranslationX() - targetX) > 1.0f) {
v.setTranslationX(targetX);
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
            n = v.getResources().getResourceEntryName(id).toLowerCase(java.util.Locale.ROOT);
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
private static boolean isInsideMediaOrNotification(View v) {
ViewParent p = v.getParent();
int depth = 0;
while (p instanceof View && depth < 12) {
String name = getResName((View) p);
if (!name.isEmpty() && (name.contains("media") || name.contains("notification")
|| name.contains("qs_") || name.contains("bouncer") || name.contains("carousel"))) {
return true;
}
p = p.getParent();
depth++;
}
return false;
}
private static void collectKeyguardElements(View v, List textsOut, List iconsOut, View lockView) {
if (v == null || v == lockView || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) return;
String resName = getResName(v);
if (!resName.isEmpty() && (resName.contains("notification") || resName.contains("qs_") || resName.contains("quick_settings")
|| resName.contains("bouncer") || resName.contains("pin_") || resName.contains("password") || resName.contains("pattern")
|| resName.contains("keyguard_message") || resName.contains("emergency") || resName.contains("volume")
|| resName.contains("media") || resName.contains("album") || resName.contains("artist") || resName.contains("header_title")
|| resName.contains("carousel"))) return;
if (v instanceof TextView) {
TextView tv = (TextView) v;
if (tv.getText() != null && tv.getWidth() > 0 && tv.getText().toString().trim().length() > 1 && !isInsideMediaOrNotification(tv)) {
textsOut.add(tv);
}
} else if (v instanceof ImageView) {
ImageView iv = (ImageView) v;
if (iv.getDrawable() != null && iv.getWidth() > 0 && !isInsideMediaOrNotification(iv)) {
iconsOut.add(iv);
}
} else if (v instanceof ViewGroup) {
ViewGroup vg = (ViewGroup) v;
for (int i = 0; i < vg.getChildCount(); i++) collectKeyguardElements(vg.getChildAt(i), textsOut, iconsOut, lockView);
}
}
}
