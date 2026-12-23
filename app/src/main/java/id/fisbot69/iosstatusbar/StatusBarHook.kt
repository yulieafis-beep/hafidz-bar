package id.fisbot69.iosstatusbar

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

class StatusBarHook : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != "com.android.systemui") return

        val prefs = try {
            XSharedPreferences("id.fisbot69.iosstatusbar", PrefsKeys.PREFS_NAME).apply {
                makeWorldReadable()
                reload()
            }
        } catch (t: Throwable) {
            XposedBridge.log("iOSStatusBar: gagal baca prefs: ${t.message}")
            null
        }

        hookPhoneStatusBarView(lpparam, prefs)
        hookNetworkSpeedText(lpparam, prefs)
        hookMobileLabelText(lpparam, prefs)
    }

    private fun hookPhoneStatusBarView(
        lpparam: XC_LoadPackage.LoadPackageParam,
        prefs: XSharedPreferences?
    ) {
        val targetClass = XposedHelpers.findClassIfExists(
            "com.android.systemui.statusbar.phone.PhoneStatusBarView",
            lpparam.classLoader
        ) ?: return

        XposedHelpers.findAndHookMethod(
            targetClass,
            "onAttachedToWindow",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        prefs?.reload()
                        val view = param.thisObject as ViewGroup
                        val ctx = view.context ?: return

                        val cornerEnabled = prefs?.getBoolean(PrefsKeys.CORNER_ENABLED, true) ?: true
                        val cornerRadiusDp = prefs?.getInt(PrefsKeys.CORNER_RADIUS_DP, 18) ?: 18
                        val cornerTopOnly = prefs?.getBoolean(PrefsKeys.CORNER_TOP_ONLY, true) ?: true

                        if (cornerEnabled && cornerRadiusDp > 0) {
                            attachCornerOverlay(ctx, cornerRadiusDp, cornerTopOnly)
                        }

                        attachPillBattery(ctx, view, prefs)
                    } catch (t: Throwable) {
                        XposedBridge.log("iOSStatusBar: PhoneStatusBarView hook err: ${t.message}")
                    }
                }
            }
        )
    }

    private fun hookNetworkSpeedText(
        lpparam: XC_LoadPackage.LoadPackageParam,
        prefs: XSharedPreferences?
    ) {
        val netClasses = listOf(
            "com.android.systemui.statusbar.policy.NetworkTraffic",
            "com.android.systemui.statusbar.NetworkTrafficSB"
        )
        for (clsName in netClasses) {
            val cls = XposedHelpers.findClassIfExists(clsName, lpparam.classLoader) ?: continue
            XposedBridge.hookAllMethods(cls, "onAttachedToWindow", object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        prefs?.reload()
                        val tv = param.thisObject as? TextView ?: return
                        val enabled = prefs?.getBoolean(PrefsKeys.NETSPEED_ENABLED, true) ?: true
                        val pos = prefs?.getString(PrefsKeys.NETSPEED_POS, "right_before_icons") ?: "right_before_icons"
                        val sizeSp = prefs?.getInt(PrefsKeys.NETSPEED_SIZE_SP, 11)?.toFloat() ?: 11f

                        tv.visibility = if (!enabled || pos == "hidden") View.GONE else View.VISIBLE
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
                    } catch (t: Throwable) {
                        XposedBridge.log("iOSStatusBar: NetSpeed hook err: ${t.message}")
                    }
                }
            })
        }
    }

    private fun hookMobileLabelText(
        lpparam: XC_LoadPackage.LoadPackageParam,
        prefs: XSharedPreferences?
    ) {
        val cls = XposedHelpers.findClassIfExists(
            "com.android.systemui.statusbar.StatusBarMobileView",
            lpparam.classLoader
        ) ?: return

        XposedBridge.hookAllMethods(cls, "onLayout", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                try {
                    prefs?.reload()
                    val custom4G = prefs?.getString(PrefsKeys.LABEL_4G_TEXT, "4G") ?: "4G"
                    val sizeSp = prefs?.getInt(PrefsKeys.LABEL_4G_SIZE_SP, 11)?.toFloat() ?: 11f
                    val container = param.thisObject as? ViewGroup ?: return
                    applyCustom4GRecursive(container, custom4G, sizeSp)
                } catch (t: Throwable) {
                    XposedBridge.log("iOSStatusBar: 4G label hook err: ${t.message}")
                }
            }
        })
    }

    private fun applyCustom4GRecursive(group: ViewGroup, label: String, sizeSp: Float) {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child is TextView) {
                val txt = child.text?.toString().orEmpty()
                if (txt.contains("4G", ignoreCase = true) || txt.contains("LTE", ignoreCase = true)) {
                    child.text = label
                    child.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
                }
            } else if (child is ViewGroup) {
                applyCustom4GRecursive(child, label, sizeSp)
            }
        }
    }

    private fun attachPillBattery(
        ctx: Context,
        statusBarView: ViewGroup,
        prefs: XSharedPreferences?
    ) {
        val tag = "ios_pill_battery_view"
        if (statusBarView.findViewWithTag<View>(tag) != null) return

        val widthDp = prefs?.getInt(PrefsKeys.PILL_WIDTH_DP, 28) ?: 28
        val heightDp = prefs?.getInt(PrefsKeys.PILL_HEIGHT_DP, 15) ?: 15
        val animEnabled = prefs?.getBoolean(PrefsKeys.PILL_CHARGE_ANIM, true) ?: true

        val pill = TextView(ctx).apply {
            this.tag = tag
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            layoutParams = ViewGroup.LayoutParams(dp(ctx, widthDp), dp(ctx, heightDp))
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
                val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL

                val color = when {
                    pct <= 15 -> Color.parseColor("#E53935")
                    pct <= 20 -> Color.parseColor("#FBC02D")
                    else -> Color.parseColor("#2E7D32")
                }

                pill.text = if (isCharging && animEnabled) "⚡$pct" else "$pct"
                pill.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(ctx, heightDp / 2).toFloat()
                    setColor(color)
                }
                pill.alpha = if (isCharging && animEnabled) 0.85f else 1.0f
            }
        }

        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ctx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            ctx.registerReceiver(receiver, filter)
        }
        statusBarView.addView(pill)
    }

    private fun attachCornerOverlay(ctx: Context, radiusDp: Int, topOnly: Boolean) {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val tag = "ios_corner_overlay"
        val r = dp(ctx, radiusDp).toFloat()
        val radii = if (topOnly) {
            floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        } else {
            floatArrayOf(r, r, r, r, r, r, r, r)
        }

        val frame = FrameLayout(ctx).apply {
            this.tag = tag
            foreground = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = radii
                setStroke(dp(ctx, 2), Color.TRANSPARENT)
            }
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_SYSTEM_OVERLAY
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        try {
            wm.addView(frame, params)
        } catch (_: Throwable) {
            // Hindari crash jika overlay ditolak kebijakan window SystemUI
        }
    }

    private fun dp(ctx: Context, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            ctx.resources.displayMetrics
        ).toInt()
}
