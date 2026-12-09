package com.origin.launcher

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val sp = app.getSharedPreferences("origin", 0)

    var shape by mutableStateOf(
        try { IconShape.valueOf(sp.getString("shape", "ROUNDED") ?: "ROUNDED") } catch (e: Exception) { IconShape.ROUNDED }
    )
        private set

    var autoTint by mutableStateOf(sp.getBoolean("tint", true))
        private set

    var layout by mutableStateOf(HomeLayout.fromJson(sp.getString("layout", null)))
        private set

    private val repo = AppRepository(app, shape, autoTint)
    val apps = repo.apps

    fun update(newShape: IconShape = shape, newTint: Boolean = autoTint) {
        if (newShape == shape && newTint == autoTint) return
        shape = newShape
        autoTint = newTint
        sp.edit().putString("shape", newShape.name).putBoolean("tint", newTint).apply()
        repo.setStyle(newShape, newTint)
    }

    private fun save(l: HomeLayout) {
        layout = l
        sp.edit().putString("layout", l.toJson()).apply()
    }

    fun ensureLayout(list: List<AppInfo>) {
        if (!layout.initialized && list.isNotEmpty()) {
            save(HomeLayout(true, list.take(4).map { it.key }, list.drop(4).map { it.key }, emptyList()))
        }
    }

    private fun materialized(): HomeLayout {
        val r = resolveLayout(apps.value, layout)
        return layout.copy(dock = r.dock.map { it.key }, pages = r.items.map { it.key })
    }

    private fun clean(l: HomeLayout): HomeLayout {
        val dead = l.folders.filter { it.keys.isEmpty() }.map { "folder:" + it.id }.toSet()
        return l.copy(folders = l.folders.filter { it.keys.isNotEmpty() }, pages = l.pages.filter { it !in dead })
    }

    fun addToFolder(appKey: String, folderId: String?) {
        val l = materialized()
        val pages = l.pages.toMutableList()
        val idx = pages.indexOf(appKey)
        if (idx >= 0) pages.removeAt(idx)
        var folders = l.folders.map { it.copy(keys = it.keys - appKey) }
        if (folderId == null) {
            val id = System.currentTimeMillis().toString()
            folders = folders + Folder(id, "Папка", listOf(appKey))
            pages.add(if (idx >= 0) idx else pages.size, "folder:$id")
        } else {
            folders = folders.map { if (it.id == folderId) it.copy(keys = it.keys + appKey) else it }
        }
        save(clean(l.copy(dock = l.dock - appKey, pages = pages, folders = folders)))
    }

    fun removeFromFolder(appKey: String) {
        val l = materialized()
        val folders = l.folders.map { it.copy(keys = it.keys - appKey) }
        save(clean(l.copy(pages = l.pages + appKey, folders = folders)))
    }

    fun dissolve(id: String) {
        val l = materialized()
        val f = l.folders.firstOrNull { it.id == id } ?: return
        val pages = l.pages.toMutableList()
        val idx = pages.indexOf("folder:$id")
        if (idx >= 0) {
            pages.removeAt(idx)
            pages.addAll(idx, f.keys)
        } else {
            pages.addAll(f.keys)
        }
        save(clean(l.copy(pages = pages, folders = l.folders.filter { it.id != id })))
    }

    fun rename(id: String, name: String) {
        save(layout.copy(folders = layout.folders.map { if (it.id == id) it.copy(name = name) else it }))
    }
}
