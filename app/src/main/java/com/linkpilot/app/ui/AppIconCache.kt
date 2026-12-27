package com.linkpilot.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections

object AppIconCache {

    private val cache = object : LruCache<String, Bitmap>(160) {}
    private val missing = Collections.synchronizedSet(mutableSetOf<String>())

    fun getCached(packageName: String): Bitmap? {
        if (packageName.isBlank()) return null
        return cache.get(packageName)
    }

    suspend fun loadIcon(context: Context, packageName: String): Bitmap? {
        if (packageName.isBlank()) return null
        cache.get(packageName)?.let { return it }
        if (packageName in missing) return null

        return withContext(Dispatchers.IO) {
            cache.get(packageName)?.let { return@withContext it }
            val loaded = runCatching {
                context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96, Bitmap.Config.ARGB_8888)
            }.getOrNull()
            if (loaded != null) {
                cache.put(packageName, loaded)
            } else {
                missing.add(packageName)
            }
            loaded
        }
    }
}
