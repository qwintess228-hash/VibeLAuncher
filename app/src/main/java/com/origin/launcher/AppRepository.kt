package com.origin.launcher

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest

class AppRepository(ctx: Context, initShape: IconShape, initTint: Boolean) {
    private class Cached(val bmp: Bitmap, val color: Int)

    private val appCtx = ctx.applicationContext
    private val la: LauncherApps = appCtx.getSystemService(LauncherApps::class.java)
    private val processor = IconProcessor()
    private val mem = LruCache<String, Cached>(400)
    private val dir = File(appCtx.cacheDir, "icons").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    @Volatile private var shape: IconShape = initShape
    @Volatile private var tint: Boolean = initTint

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) { changed(packageName) }
        override fun onPackageAdded(packageName: String?, user: UserHandle?) { changed(packageName) }
        override fun onPackageChanged(packageName: String?, user: UserHandle?) { changed(packageName) }
        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            packageNames?.forEach { invalidate(it) }
            refresh()
        }
        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            packageNames?.forEach { invalidate(it) }
            refresh()
        }
    }

    init {
        la.registerCallback(callback, Handler(Looper.getMainLooper()))
        refresh()
    }

    private fun changed(pkg: String?) {
        if (pkg != null) invalidate(pkg)
        refresh()
    }

    private fun invalidate(pkg: String) {
        val keys = mem.snapshot().keys.filter { it.startsWith("$pkg/") }
        keys.forEach { mem.remove(it) }
        dir.listFiles()?.filter { it.name.startsWith(pkg + "_") }?.forEach { it.delete() }
    }

    fun setStyle(newShape: IconShape, newTint: Boolean) {
        shape = newShape
        tint = newTint
        clearCache()
        refresh()
    }

    fun clearCache() {
        mem.evictAll()
        dir.listFiles()?.forEach { it.delete() }
    }

    fun refresh() {
        job?.cancel()
        job = scope.launch {
            val list = la.getActivityList(null, Process.myUserHandle())
                .filter { it.componentName.packageName != appCtx.packageName }
            val out = ArrayList<AppInfo>(list.size)
            for (info in list) {
                ensureActive()
                val c = cached(info)
                out.add(
                    AppInfo(
                        info.componentName.packageName, info.componentName.className,
                        info.label.toString(), c.bmp, c.color, info.user
                    )
                )
            }
            _apps.value = out.sortedBy { it.label.lowercase() }
        }
    }

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun cached(info: LauncherActivityInfo): Cached {
        val pkg = info.componentName.packageName
        val key = info.componentName.flattenToString() + "|" + shape + "|" + tint
        val memKey = "$pkg/$key"
        val hit = mem.get(memKey)
        if (hit != null) return hit
        val name = pkg + "_" + md5(key)
        val png = File(dir, "$name.png")
        val col = File(dir, "$name.col")
        if (png.exists() && col.exists()) {
            try {
                val b = BitmapFactory.decodeFile(png.path)
                if (b != null) {
                    val c = Cached(b, col.readText().trim().toInt())
                    mem.put(memKey, c)
                    return c
                }
            } catch (e: Exception) {
            }
        }
        val rendered = processor.render(info.getBadgedIcon(0), shape, tint)
        try {
            png.outputStream().use { rendered.first.compress(Bitmap.CompressFormat.PNG, 100, it) }
            col.writeText(rendered.second.toString())
        } catch (e: Exception) {
        }
        val c = Cached(rendered.first, rendered.second)
        mem.put(memKey, c)
        return c
    }
}
