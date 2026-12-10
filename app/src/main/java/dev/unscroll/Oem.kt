package dev.unscroll

/**
 * Phone makers that kill background apps on top of stock Android, and where their setting lives.
 * Screens are "package/activity"; they move between OS versions, so each is tried in order and
 * App info is the fallback.
 */
object Oem {
    class Brand(val steps: String, val screens: List<String>)

    private val XIAOMI = Brand(
        "Turn on Autostart for Unscroll, and set its Battery saver to \"No restrictions\".",
        listOf(
            "com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity",
            "com.miui.powerkeeper/com.miui.powerkeeper.ui.HiddenAppsConfigActivity",
        ),
    )
    private val SAMSUNG = Brand(
        "In Battery, make sure Unscroll isn't in \"Sleeping apps\" or \"Deep sleeping apps\". Add it to \"Never sleeping apps\".",
        listOf(
            "com.samsung.android.lool/com.samsung.android.sm.battery.ui.BatteryActivity",
            "com.samsung.android.lool/com.samsung.android.sm.ui.battery.BatteryActivity",
            "com.samsung.android.sm_cn/com.samsung.android.sm.ui.battery.BatteryActivity",
        ),
    )
    private val COLOROS = Brand(
        "Allow Auto launch for Unscroll, and in its Battery settings allow background activity.",
        listOf(
            "com.coloros.safecenter/com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter/com.coloros.safecenter.startupapp.StartupAppListActivity",
            "com.oppo.safe/com.oppo.safe.permission.startup.StartupAppListActivity",
            "com.oneplus.security/com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
        ),
    )
    private val VIVO = Brand(
        "Allow Unscroll to auto-start and to run in the background (\"High background power consumption\").",
        listOf(
            "com.vivo.permissionmanager/com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.iqoo.secure/com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
        ),
    )
    private val HUAWEI = Brand(
        "In App launch, switch Unscroll to \"Manage manually\" and turn on all three options.",
        listOf(
            "com.huawei.systemmanager/com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager/com.huawei.systemmanager.optimize.process.ProtectActivity",
        ),
    )

    private val byMaker = mapOf(
        "xiaomi" to XIAOMI, "redmi" to XIAOMI, "poco" to XIAOMI,
        "samsung" to SAMSUNG,
        "oppo" to COLOROS, "realme" to COLOROS, "oneplus" to COLOROS,
        "vivo" to VIVO, "iqoo" to VIVO,
        "huawei" to HUAWEI, "honor" to HUAWEI,
    )

    /** Pass Build.MANUFACTURER. Null for phones without an extra app killer (Pixel, Motorola, …). */
    fun brandFor(manufacturer: String): Brand? = byMaker[manufacturer.trim().lowercase()]
}
