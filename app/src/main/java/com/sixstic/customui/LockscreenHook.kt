package com.sixstic.customui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import kotlin.math.abs

class LockscreenHook : IXposedHookLoadPackage {

    companion object {
        @Volatile private var currentClockColor: Int = Color.TRANSPARENT
        @Volatile private var currentClockFont: Typeface? = null

        @Volatile private var syncDateEnabled: Boolean = true
        @Volatile private var hideLockEnabled: Boolean = false
        @Volatile private var clockAlign: Int = 0 // 0 = Left, 1 = Center, 2 = Right
        @Volatile private var offsetXdp: Float = 0f
        @Volatile private var offsetYdp: Float = 0f

        private var receiverRegistered = false
        private val attachedRoots = ArrayList<ViewGroup>()

        fun reloadPrefs() {
            try {
                val prefs = XSharedPreferences("com.sixstic.customui", Prefs.PREFS_NAME)
                prefs.makeWorldReadable()
                prefs.reload()

                syncDateEnabled = prefs.getBoolean(Prefs.KEY_LS_SYNC_DATE, true)
                hideLockEnabled = prefs.getBoolean(Prefs.KEY_LS_HIDE_LOCK, false)
                clockAlign = prefs.getInt(Prefs.KEY_LS_CLOCK_ALIGN, 0)
                offsetXdp = prefs.getFloat(Prefs.KEY_LS_OFFSET_X, 0f)
                offsetYdp = prefs.getFloat(Prefs.KEY_LS_OFFSET_Y, 0f)

                for (r in attachedRoots) {
                    r.invalidate()
                }
            } catch (t: Throwable) {
                XposedBridge.log("BetterLinage Prefs Error: ${t.message}")
            }
        }
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != "com.android.systemui") return

        reloadPrefs()

        // 1. Защита цвета и шрифта даты от перезаписи системой
        XposedBridge.hookAllMethods(TextView::class.java, "setTextColor", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val tv = param.thisObject as? TextView ?: return
                if (syncDateEnabled && "ios8_synced_date" == tv.tag && currentClockColor != Color.TRANSPARENT) {
                    if (param.args.size == 1 && param.args[0] is Int) {
                        param.args[0] = currentClockColor
                    }
                }
            }
        })

        XposedBridge.hookAllMethods(TextView::class.java, "setTypeface", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val tv = param.thisObject as? TextView ?: return
                if (syncDateEnabled && "ios8_synced_date" == tv.tag && currentClockFont != null) {
                    if (param.args.isNotEmpty()) {
                        param.args[0] = currentClockFont
                    }
                }
            }
        })

        // 2. Защита скрытого замка от возврата в VISIBLE
        XposedBridge.hookAllMethods(View::class.java, "setVisibility", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val v = param.thisObject as? View ?: return
                if (hideLockEnabled && "ios8_hidden_lock" == v.tag && param.args[0] == View.VISIBLE) {
                    param.args[0] = View.INVISIBLE
                }
            }
        })

        // 3. Прямой перехват классов иконки замка
        val iconClasses = arrayOf(
            "com.android.systemui.keyguard.ui.view.DeviceEntryIconView",
            "com.android.keyguard.LockIconView"
        )
        for (clsName in iconClasses) {
            try {
                val clazz = XposedHelpers.findClass(clsName, lpparam.classLoader)
                XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        (param.thisObject as? View)?.let { handleLockIcon(it) }
                    }
                })
                XposedBridge.hookAllMethods(clazz, "onFinishInflate", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        (param.thisObject as? View)?.let { handleLockIcon(it) }
                    }
                })
            } catch (_: Throwable) {
            }
        }

        // 4. Хук на корневые контейнеры экрана блокировки
        val rootClasses = arrayOf(
            "com.android.systemui.keyguard.ui.view.KeyguardRootView",
            "com.android.systemui.shade.NotificationShadeWindowView"
        )
        for (clsName in rootClasses) {
            try {
                val clazz = XposedHelpers.findClass(clsName, lpparam.classLoader)
                XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val root = param.thisObject as? ViewGroup ?: return
                        registerLiveReceiver(root.context.applicationContext)
                        attachLockscreenHooks(root)
                    }
                })
            } catch (_: Throwable) {
            }
        }
    }

    private fun registerLiveReceiver(context: Context) {
        if (receiverRegistered) return
        receiverRegistered = true
        try {
            val filter = IntentFilter(Prefs.ACTION_SETTINGS_CHANGED)
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    reloadPrefs()
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        } catch (_: Throwable) {
        }
    }

    private fun attachLockscreenHooks(root: ViewGroup) {
        if ("betterlineage_ls_attached" == root.tag) return
        root.tag = "betterlineage_ls_attached"
        attachedRoots.add(root)

        val context = root.context
        val metrics = context.resources.displayMetrics
        val largeThresholdPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 32f, metrics)
        val statusBarLimitPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 42f, metrics)
        val sidePaddingPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24f, metrics)

        val newLockId = context.resources.getIdentifier("device_entry_icon_view", "id", "com.android.systemui")
        val oldLockId = context.resources.getIdentifier("lock_icon_view", "id", "com.android.systemui")

        // Системные ID контейнеров часов в AOSP / LineageOS 24
        val clockIds = intArrayOf(
            context.resources.getIdentifier("lockscreen_clock_view", "id", "com.android.systemui"),
            context.resources.getIdentifier("lockscreen_clock_view_large", "id", "com.android.systemui"),
            context.resources.getIdentifier("clock_view", "id", "com.android.systemui"),
            context.resources.getIdentifier("keyguard_clock_container", "id", "com.android.systemui")
        )

        root.viewTreeObserver.addOnPreDrawListener(ViewTreeObserver.OnPreDrawListener {
            // А. Управление иконкой замка
            if (newLockId != 0) root.findViewById<View>(newLockId)?.let { handleLockIcon(it) }
            if (oldLockId != 0) root.findViewById<View>(oldLockId)?.let { handleLockIcon(it) }

            // Б. Поиск всех видимых TextView (игнорируя ТОЛЬКО стек уведомлений)
            val screenWidth = metrics.widthPixels.toFloat()
            val screenHeight = metrics.heightPixels
            val bottomLimitPx = screenHeight * 0.85f

            val visibleTexts = ArrayList<TextView>()
            collectKeyguardTextViews(root, visibleTexts)

            var clockTv: TextView? = null
            var maxTextSize = 0f

            for (tv in visibleTexts) {
                if (tv.textSize > largeThresholdPx && tv.textSize > maxTextSize) {
                    maxTextSize = tv.textSize
                    clockTv = tv
                }
            }

            if (clockTv == null) return@OnPreDrawListener true

            val offsetXpx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, offsetXdp, metrics)
            val offsetYpx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, offsetYdp, metrics)

            // В. Находим целевой View часов (либо найденный TextView, либо системный контейнер часов)
            var targetClockView: View = clockTv
            for (cid in clockIds) {
                if (cid != 0) {
                    val found = root.findViewById<View>(cid)
                    if (found != null && found.visibility == View.VISIBLE && found.width > 0) {
                        targetClockView = found
                        break
                    }
                }
            }

            val clockShift = calculateViewShiftX(targetClockView, clockTv, clockAlign, offsetXpx, screenWidth, sidePaddingPx)
            targetClockView.translationX = clockShift
            targetClockView.translationY = offsetYpx
            // Г. Синхронизация и позиционирование ТОЛЬКО даты/Smartspace (исключая уведомления)
            val paintColor = clockTv.paint?.color ?: clockTv.currentTextColor
            val liveColor = resolveLiveClockColor(clockTv.context, paintColor)
            val liveFont = clockTv.typeface

            currentClockColor = liveColor
            if (liveFont != null) currentClockFont = liveFont

            for (tv in visibleTexts) {
                if (tv == clockTv || tv.textSize >= largeThresholdPx) continue
                if (isDescendantOf(tv, targetClockView)) continue

                val loc = IntArray(2)
                tv.getLocationOnScreen(loc)
                val baseTopY = loc[1] - tv.translationY

                if (baseTopY > statusBarLimitPx && baseTopY < bottomLimitPx) {
                    val dateShift = calculateViewShiftX(tv, tv, clockAlign, offsetXpx, screenWidth, sidePaddingPx)
                    tv.translationX = dateShift
                    tv.translationY = offsetYpx

                    if (syncDateEnabled) {
                        if ("ios8_synced_date" != tv.tag) tv.tag = "ios8_synced_date"
                        if (tv.currentTextColor != liveColor) tv.setTextColor(liveColor)
                        if (tv.paint != null && tv.paint.color != liveColor) tv.paint.color = liveColor
                        if (liveFont != null && tv.typeface != liveFont) tv.typeface = liveFont
                        tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
                        if (tv.alpha in 0.21f..0.94f) tv.alpha = 1.0f
                    }
                }
            }
            true
        })
    }

    private fun calculateViewShiftX(
        targetView: View,
        measureTv: TextView,
        align: Int,
        userOffsetX: Float,
        screenWidth: Float,
        sidePadding: Float
    ): Float {
        val loc = IntArray(2)
        targetView.getLocationOnScreen(loc)
        val baseLeft = loc[0] - targetView.translationX

        val textStr = measureTv.text?.toString() ?: ""
        val lines = textStr.split("\n")
        var measuredTextWidth = 0f
        for (line in lines) {
            val w = measureTv.paint?.measureText(line) ?: 0f
            if (w > measuredTextWidth) measuredTextWidth = w
        }
        val effectiveWidth = if (measuredTextWidth > 0f && measuredTextWidth < targetView.width) {
            measuredTextWidth
        } else {
            targetView.width.toFloat()
        }

        val alignShiftX = when (align) {
            1 -> ((screenWidth - effectiveWidth) / 2f) - baseLeft
            2 -> (screenWidth - sidePadding - effectiveWidth) - baseLeft
            else -> 0f
        }
        return alignShiftX + userOffsetX
    }

    private fun isDescendantOf(child: View, parent: View): Boolean {
        var curr: View? = child
        while (curr != null) {
            if (curr == parent) return true
            val p = curr.parent
            curr = if (p is View) p else null
        }
        return false
    }

    private fun isNotificationStack(v: View): Boolean {
        val clsName = v.javaClass.name
        return clsName.contains("NotificationStackScrollLayout") ||
                clsName.contains("ExpandableNotificationRow") ||
                clsName.contains("NotificationShelf")
    }

    private fun resolveLiveClockColor(ctx: Context, rawColor: Int): Int {
        val r = Color.red(rawColor)
        val g = Color.green(rawColor)
        val b = Color.blue(rawColor)
        if (abs(r - g) < 6 && abs(g - b) < 6 && r < 230) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    return ctx.getColor(android.R.color.system_accent1_100)
                } catch (_: Throwable) {
                }
            }
            val ta = ctx.obtainStyledAttributes(intArrayOf(android.R.attr.colorPrimary))
            val accent = ta.getColor(0, Color.WHITE)
            ta.recycle()
            return accent
        }
        return Color.argb(255, r, g, b)
    }

    private fun handleLockIcon(v: View) {
        if (hideLockEnabled) {
            if ("ios8_hidden_lock" != v.tag) v.tag = "ios8_hidden_lock"
            if (v.visibility == View.VISIBLE) v.visibility = View.INVISIBLE
            if (v.alpha != 0f) v.alpha = 0f
        } else if ("ios8_hidden_lock" == v.tag) {
            v.tag = null
            v.visibility = View.VISIBLE
            v.alpha = 1f
        }
    }

    private fun collectKeyguardTextViews(v: View?, out: java.util.ArrayList<TextView>) {
        if (v == null || v.visibility != View.VISIBLE || v.alpha <= 0.05f) return
        if (isNotificationStack(v)) return

        if (v is TextView) {
            if (!v.text.isNullOrBlank() && v.width > 0) {
                out.add(v)
            }
        } else if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                collectKeyguardTextViews(v.getChildAt(i), out)
            }
        }
    }
}
