package id.fisbot69.iosstatusbar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

class StatusBarHook : IXposedHookLoadPackage {

    private var moduleCtx: Context? = null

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
        hookImageViewDrawable(prefs)
    }

    private fun getModuleContext(sysUiCtx: Context): Context? {
        if (moduleCtx != null) return moduleCtx
        return try {
            moduleCtx = sysUiCtx.createPackageContext(
                "id.fisbot69.iosstatusbar",
                Context.CONTEXT_IGNORE_SECURITY
            )
            moduleCtx
        } catch (_: Throwable) {
            null
        }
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
                        applyNetSpeedAndMobileText(root, prefs)
                    } catch (t: Throwable) {
                        XposedBridge.log("iOSStatusBar: PhoneStatusBarView hook err: ${t.message}")
                    }
                }
            }
        )

        XposedHelpers.XposedBridge.hookAllMethods(targetClass, "onLayout", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                try {
                    prefs?.reload()
                    val root = param.thisObject as? ViewGroup ?: return
                    applyNetSpeedAndMobileText(root, prefs)
                } catch (_: Throwable) {
                }
            }
        })
    }

    private fun applyNetSpeedAndMobileText(root: ViewGroup, prefs: XSharedPreferences?) {
        val netEnabled = prefs?.getBoolean(PrefsKeys.NETSPEED_ENABLED, true) ?: true
        val netPos = prefs?.getString(PrefsKeys.NETSPEED_POS, "right_before_icons") ?: "right_before_icons"
        val netSizeSp = prefs?.getInt(PrefsKeys.NETSPEED_SIZE_SP, 11)?.toFloat() ?: 11f
        val custom4G = prefs?.getString(PrefsKeys.LABEL_4G_TEXT, "4G") ?: "4G"
        val label4GSizeSp = prefs?.getInt(PrefsKeys.LABEL_4G_SIZE_SP, 11)?.toFloat() ?: 11f

        walkViews(root) { v ->
            if (v is TextView) {
                val txt = v.text?.toString().orEmpty()
                if (txt.contains("B/s", ignoreCase = true)) {
                    v.visibility = if (!netEnabled || netPos == "hidden") View.GONE else View.VISIBLE
                    v.setTextSize(TypedValue.COMPLEX_UNIT_SP, netSizeSp)
                } else if (txt.contains("4G", ignoreCase = true) || txt.contains("LTE", ignoreCase = true)) {
                    if (txt != custom4G) v.text = custom4G
                    v.setTextSize(TypedValue.COMPLEX_UNIT_SP, label4GSizeSp)
                }
            }
        }
    }

    private fun hookImageViewDrawable(prefs: XSharedPreferences?) {
        XposedBridge.XposedBridge.hookAllMethods(ImageView::class.java, "setImageDrawable", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    val iv = param.thisObject as ImageView
                    val pkg = iv.context?.packageName ?: return
                    if (pkg != "com.android.systemui") return

                    val resName = safeResName(iv) ?: return
                    val mappedName = when {
                        resName.startsWith("stat_sys_wifi_signal_") ->
                            resName.replace("stat_sys_wifi_signal_", "ic_wifi_signal_")
                        resName.startsWith("ic_qs_wifi_") ->
                            resName.replace("ic_qs_wifi_", "ic_wifi_signal_")
                        resName.startsWith("stat_sys_signal_") ->
                            resName.replace("stat_sys_signal_", "ic_signal_cellular_")
                        else -> null
                    } ?: return

                    val modCtx = getModuleContext(iv.context) ?: return
                    val modResId = modCtx.resources.getIdentifier(mappedName, "drawable", "id.fisbot69.iosstatusbar")
                    if (modResId == 0) return

                    val replacement: Drawable = ContextCompat.getDrawable(modCtx, modResId)?.mutate() ?: return
                    val tintColor = iv.imageTintList?.defaultColor ?: Color.WHITE
                    replacement.setColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
                    param.args[0] = replacement
                } catch (_: Throwable) {
                }
            }
        })
    }

    private fun safeResName(view: View): String? {
        val id = view.id
        if (id == View.NO_ID || id <= 0) return null
        return try {
            view.resources.getResourceEntryName(id)
        } catch (_: Resources.NotFoundException) {
            null
        }
    }

    private fun walkViews(group: ViewGroup, action: (View) -> Unit) {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            action(child)
            if (child is ViewGroup) walkViews(child, action)
        }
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
