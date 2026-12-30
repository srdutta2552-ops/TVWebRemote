package com.tvwebremote.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SavedSite(
    val title: String,
    val url: String
)

data class LoginProfile(
    val siteName: String,
    val url: String,
    val username: String,
    val password: String
)

class StorageManager(context: Context) {

    private val prefs = context.getSharedPreferences("tv_web_remote_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_LAST_URL = "last_url"
        private const val KEY_DESKTOP_UA = "desktop_ua"
        private const val KEY_SPATIAL_MODE = "spatial_mode"
        private const val KEY_BOOKMARKS = "bookmarks_json"
        private const val KEY_LOGINS = "logins_json"
        const val DEFAULT_URL = "https://www.google.com"
    }

    var lastUrl: String
        get() = prefs.getString(KEY_LAST_URL, DEFAULT_URL) ?: DEFAULT_URL
        set(value) = prefs.edit().putString(KEY_LAST_URL, value).apply()

    var useDesktopUserAgent: Boolean
        get() = prefs.getBoolean(KEY_DESKTOP_UA, true)
        set(value) = prefs.edit().putBoolean(KEY_DESKTOP_UA, value).apply()

    var isSpatialMode: Boolean
        get() = prefs.getBoolean(KEY_SPATIAL_MODE, true)
        set(value) = prefs.edit().putBoolean(KEY_SPATIAL_MODE, value).apply()

    fun getBookmarks(): MutableList<SavedSite> {
        val raw = prefs.getString(KEY_BOOKMARKS, null)
        if (raw.isNullOrBlank()) {
            return mutableListOf(
                SavedSite("Google", "https://www.google.com"),
                SavedSite("YouTube", "https://www.youtube.com"),
                SavedSite("GitHub", "https://github.com")
            )
        }
        val list = mutableListOf<SavedSite>()
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(SavedSite(obj.optString("title"), obj.optString("url")))
        }
        return list
    }

    fun addBookmark(site: SavedSite) {
        val list = getBookmarks().filterNot { it.url.equals(site.url, ignoreCase = true) }.toMutableList()
        list.add(0, site)
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("title", it.title).put("url", it.url))
        }
        prefs.edit().putString(KEY_BOOKMARKS, arr.toString()).apply()
    }

    fun getLoginProfiles(): MutableList<LoginProfile> {
        val raw = prefs.getString(KEY_LOGINS, null) ?: return mutableListOf()
        val list = mutableListOf<LoginProfile>()
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                LoginProfile(
                    siteName = obj.optString("siteName"),
                    url = obj.optString("url"),
                    username = obj.optString("username"),
                    password = obj.optString("password")
                )
            )
        }
        return list
    }

    fun saveLoginProfile(profile: LoginProfile) {
        val list = getLoginProfiles().filterNot {
            it.siteName.equals(profile.siteName, ignoreCase = true) &&
                it.username.equals(profile.username, ignoreCase = true)
        }.toMutableList()
        list.add(0, profile)
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("siteName", it.siteName)
                    .put("url", it.url)
                    .put("username", it.username)
                    .put("password", it.password)
            )
        }
        prefs.edit().putString(KEY_LOGINS, arr.toString()).apply()
    }

    fun clearAllLogins() {
        prefs.edit().remove(KEY_LOGINS).apply()
    }
}
