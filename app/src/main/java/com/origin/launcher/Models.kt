package com.origin.launcher

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.UserHandle

enum class IconShape { CIRCLE, ROUNDED }

data class AppInfo(
    val packageName: String,
    val className: String,
    val label: String,
    val icon: android.graphics.Bitmap,
    val dominantColor: Int,
    val user: UserHandle
) {
    val component: ComponentName get() = ComponentName(packageName, className)
    val key: String get() = "$packageName/$className"
}

fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

fun isDefaultLauncher(context: Context): Boolean {
    val rm = context.getSystemService(RoleManager::class.java)
    if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
        return rm.isRoleHeld(RoleManager.ROLE_HOME)
    }
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val ri = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
    return ri?.activityInfo?.packageName == context.packageName
}
