package io.meridian.geotz.ui.map

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.meridian.geotz.core.model.AppSettings
import io.meridian.geotz.core.network.OkHttpFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

enum class TileStyle {
    VOYAGER,
    DARK_MATTER,
    DARK_REFERENCE
}

class SlippyTileCache(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val memoryCache = object : LruCache<String, ImageBitmap>(96) {}
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val failedRecently = ConcurrentHashMap<String, Long>()

    @Volatile
    private var client: OkHttpClient = OkHttpFactory.buildTileClient(context, AppSettings())

    var invalidationTick by mutableIntStateOf(0)
        private set

    fun updateClientSettings(settings: AppSettings) {
        client = OkHttpFactory.buildTileClient(context, settings)
        failedRecently.clear()
    }

    fun getOrFetchTile(style: TileStyle, z: Int, x: Int, y: Int): ImageBitmap? {
        val maxTiles = 1 shl z
        if (y < 0 || y >= maxTiles) return null
        val wrappedX = ((x % maxTiles) + maxTiles) % maxTiles
        val key = "${style.name}/$z/$wrappedX/$y"

        memoryCache.get(key)?.let { return it }

        val lastFail = failedRecently[key]
        if (lastFail != null && System.currentTimeMillis() - lastFail < 30_000L) {
            return null
        }

        if (inFlight.add(key)) {
            scope.launch {
                try {
                    val url = when (style) {
                        TileStyle.VOYAGER ->
                            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$wrappedX"
                        TileStyle.DARK_MATTER ->
                            "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/$z/$y/$wrappedX"
                        TileStyle.DARK_REFERENCE ->
                            "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/$z/$y/$wrappedX"
                    }
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36")
                        .build()
                    client.newCall(req).execute().use { res ->
                        if (res.isSuccessful) {
                            val bytes = res.body?.bytes()
                            if (bytes != null && bytes.isNotEmpty()) {
                                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bmp != null) {
                                    memoryCache.put(key, bmp.asImageBitmap())
                                    invalidationTick++
                                } else {
                                    failedRecently[key] = System.currentTimeMillis()
                                }
                            } else {
                                failedRecently[key] = System.currentTimeMillis()
                            }
                        } else {
                            failedRecently[key] = System.currentTimeMillis()
                        }
                    }
                } catch (_: Throwable) {
                    failedRecently[key] = System.currentTimeMillis()
                } finally {
                    inFlight.remove(key)
                }
            }
        }
        return null
    }
}
