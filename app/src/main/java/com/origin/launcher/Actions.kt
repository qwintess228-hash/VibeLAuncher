package com.origin.launcher

import android.app.ActivityOptions
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.provider.Settings

fun launchApp(ctx: Context, app: AppInfo) {
    try {
        val la = ctx.getSystemService(LauncherApps::class.java)
        val opts = ActivityOptions.makeCustomAnimation(ctx, 0, 0).toBundle()
        la.startMainActivity(app.component, app.user, null, opts)
    } catch (e: Exception) {
    }
}

fun expandNotifications(ctx: Context) {
    try {
        val sm = ctx.getSystemService("statusbar")
        Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sm)
    } catch (e: Exception) {
    }
}

fun openHomeSettings(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
    }
}

fun buildRoleIntent(ctx: Context): Intent? {
    return try {
        val rm = ctx.getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) rm.createRequestRoleIntent(RoleManager.ROLE_HOME) else null
    } catch (e: Exception) {
        null
    }
}

fun launchShortcuts(ctx: Context, app: AppInfo): List<ShortcutInfo> {
    return try {
        val la = ctx.getSystemService(LauncherApps::class.java)
        val q = LauncherApps.ShortcutQuery()
            .setPackage(app.packageName)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
        la.getShortcuts(q, app.user) ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }
}

fun startShortcut(ctx: Context, s: ShortcutInfo) {
    try {
        ctx.getSystemService(LauncherApps::class.java).startShortcut(s, null, null)
    } catch (e: Exception) {
    }
}

fun openAppInfo(ctx: Context, app: AppInfo) {
    try {
        ctx.getSystemService(LauncherApps::class.java).startAppDetailsActivity(app.component, app.user, null, null)
    } catch (e: Exception) {
    }
}
