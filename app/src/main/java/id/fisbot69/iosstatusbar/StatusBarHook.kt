package id.fisbot69.iosstatusbar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RelativeLayout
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
                        val root = param.thisObject as ViewGroup
                        val ctx = root.context ?: return

                        val targetContainer = findRightContainer(root) ?: root
                        attachPillBattery(ctx, root, targetContainer, prefs)
                    } catch (t: Throwable) {
                        XposedBridge.log("iOSStatusBar: PhoneStatusBarView hook err: ${t.message}")
                    }
                }
            }
        )
    }

    private fun findRightContainer(root: ViewGroup): ViewGroup? {
        val candidates = listOf(
            "status_bar_end_side_container",
            "system_icon_area",
            "right_layout",
            "statusIcons"
        )
        for (name in candidates) {
            val id = root.resources.getIdentifier(name, "id", "com.android.systemui")
            if (id != 0) {
                val found = root.findViewById<View>(id) as? ViewGroup
                if (found != null) return found
            }
        }
        return null
    }

    private fun attachPillBattery(
        ctx: Context,
        root: ViewGroup,
        container: ViewGroup,
        prefs: XSharedPreferences?
    ) {
        val tag = "ios_pill_battery_view"
        if (root.findViewWithTag<View>(tag) != null) return

        val widthDp = prefs?.getInt(PrefsKeys.PILL_WIDTH_DP, 28) ?: 28
        val heightDp = prefs?.getInt(PrefsKeys.PILL_HEIGHT_DP, 15) ?: 15
        val animEnabled = prefs?.getBoolean(PrefsKeys.PILL_CHARGE_ANIM, true) ?: true

        val pill = TextView(ctx).apply {
            this.tag = tag
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            layoutParams = when (container) {
                is LinearLayout -> LinearLayout.LayoutParams(dp(ctx, widthDp), dp(ctx, heightDp)).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    marginStart = dp(ctx, 6)
                }
                is RelativeLayout -> RelativeLayout.LayoutParams(dp(ctx, widthDp), dp(ctx, heightDp)).apply {
                    addRule(RelativeLayout.ALIGN_PARENT_END)
                    addRule(RelativeLayout.CENTER_VERTICAL)
                }
                is FrameLayout -> FrameLayout.LayoutParams(dp(ctx, widthDp), dp(ctx, heightDp)).apply {
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    marginEnd = dp(ctx, 8)
                }
                else -> ViewGroup.MarginLayoutParams(dp(ctx, widthDp), dp(ctx, heightDp)).apply {
                    marginStart = dp(ctx, 6)
                }
            }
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
        container.addView(pill)
    }

    private fun dp(ctx: Context, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            ctx.resources.displayMetrics
        ).toInt()
}
