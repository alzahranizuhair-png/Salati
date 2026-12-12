package com.salati.app.ui.setup

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Phone makers such as Huawei, Honor and Xiaomi stop background apps and their alarms
 * unless the user allows "auto-launch / run in background". These helpers open the
 * right system screen when it exists, falling back to the app's details page.
 */
object OemSettings {

    enum class Brand { HUAWEI, HONOR, XIAOMI, SAMSUNG, OPPO_REALME, VIVO, OTHER }

    val brand: Brand
        get() {
            val m = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
            return when {
                "honor" in m -> Brand.HONOR
                "huawei" in m -> Brand.HUAWEI
                "xiaomi" in m || "redmi" in m || "poco" in m -> Brand.XIAOMI
                "samsung" in m -> Brand.SAMSUNG
                "oppo" in m || "realme" in m || "oneplus" in m -> Brand.OPPO_REALME
                "vivo" in m || "iqoo" in m -> Brand.VIVO
                else -> Brand.OTHER
            }
        }

    /** True when the brand is known to kill alarms without an extra "auto-launch" setting. */
    val needsAutoStartSetting: Boolean
        get() = brand in setOf(Brand.HUAWEI, Brand.HONOR, Brand.XIAOMI, Brand.OPPO_REALME, Brand.VIVO)

    private val autoStartComponents: Map<Brand, List<ComponentName>> = mapOf(
        Brand.HUAWEI to listOf(
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
        ),
        Brand.HONOR to listOf(
            ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"),
        ),
        Brand.XIAOMI to listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        ),
        Brand.OPPO_REALME to listOf(
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
        ),
        Brand.VIVO to listOf(
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
        ),
    )

    /** Opens the auto-launch manager; returns false if only the app details page could be shown. */
    fun openAutoStart(context: Context): Boolean {
        for (component in autoStartComponents[brand].orEmpty()) {
            val intent = Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        openAppDetails(context)
        return false
    }

    /** Direct system dialog "Allow app to always run in background?" (one tap for the user). */
    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizations(context: Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(direct) }.isFailure) {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { openAppDetails(context) }
        }
    }

    fun openAppDetails(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
