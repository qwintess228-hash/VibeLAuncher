package com.origin.launcher

import org.json.JSONArray
import org.json.JSONObject

data class Folder(val id: String, val name: String, val keys: List<String>)

data class HomeLayout(
    val initialized: Boolean = false,
    val dock: List<String> = emptyList(),
    val pages: List<String> = emptyList(),
    val folders: List<Folder> = emptyList()
) {
    fun toJson(): String {
        val o = JSONObject()
        o.put("init", initialized)
        o.put("dock", JSONArray(dock))
        o.put("pages", JSONArray(pages))
        val fa = JSONArray()
        for (f in folders) {
            val fo = JSONObject()
            fo.put("id", f.id)
            fo.put("name", f.name)
            fo.put("keys", JSONArray(f.keys))
            fa.put(fo)
        }
        o.put("folders", fa)
        return o.toString()
    }

    companion object {
        private fun arr(a: JSONArray): List<String> = List(a.length()) { a.getString(it) }

        fun fromJson(s: String?): HomeLayout {
            if (s == null) return HomeLayout()
            return try {
                val o = JSONObject(s)
                val fa = o.getJSONArray("folders")
                val folders = List(fa.length()) { i ->
                    val fo = fa.getJSONObject(i)
                    Folder(fo.getString("id"), fo.getString("name"), arr(fo.getJSONArray("keys")))
                }
                HomeLayout(o.optBoolean("init"), arr(o.getJSONArray("dock")), arr(o.getJSONArray("pages")), folders)
            } catch (e: Exception) {
                HomeLayout()
            }
        }
    }
}

sealed interface HomeItem {
    val key: String

    data class AppItem(val app: AppInfo) : HomeItem {
        override val key: String get() = app.key
    }

    data class FolderItem(val folder: Folder, val apps: List<AppInfo>) : HomeItem {
        override val key: String get() = "folder:" + folder.id
    }
}

class Resolved(val dock: List<AppInfo>, val items: List<HomeItem>)

fun resolveLayout(apps: List<AppInfo>, layout: HomeLayout): Resolved {
    val map = apps.associateBy { it.key }
    val folderKeys = layout.folders.flatMap { it.keys }.toSet()
    val dock = layout.dock.mapNotNull { map[it] }
    val dockKeys = dock.map { it.key }.toSet()
    val fmap = layout.folders.associateBy { "folder:" + it.id }
    val items = ArrayList<HomeItem>()
    val used = HashSet<String>()
    for (k in layout.pages) {
        val f = fmap[k]
        if (f != null) {
            val fa = f.keys.mapNotNull { map[it] }
            if (fa.isNotEmpty()) items.add(HomeItem.FolderItem(f, fa))
            used.add(k)
        } else {
            val a = map[k]
            if (a != null && k !in dockKeys && k !in folderKeys) items.add(HomeItem.AppItem(a))
            used.add(k)
        }
    }
    for (a in apps) {
        if (a.key !in used && a.key !in dockKeys && a.key !in folderKeys) items.add(HomeItem.AppItem(a))
    }
    return Resolved(dock, items)
}
