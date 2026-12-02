package ai.naru.app.camping.arrival

import ai.naru.app.location.LatLng
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * 중계 서버 `/api/staticmap`에서 지도 이미지를 받는다 (네이버 Static Map, 이슈 #72). 키는 서버에만 있다.
 * 실패하면 null → 화면은 지도 없이 카드만 보여 준다.
 */
class StaticMapLoader(private val baseUrl: String) {

    /** [origin] 중심, [level] 고정. 마커는 앱이 그린다 ([MapProjection]) */
    suspend fun load(origin: LatLng, level: Int, width: Int, height: Int): Bitmap? =
        if (baseUrl.isBlank()) null else withContext(Dispatchers.IO) {
            val url = "${baseUrl.trimEnd('/')}/api/staticmap?lat=${origin.lat}&lon=${origin.lon}" +
                "&level=$level&w=$width&h=$height"
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = TIMEOUT_MS
                    c.readTimeout = TIMEOUT_MS
                    if (c.responseCode !in 200..299) null else c.inputStream.use(BitmapFactory::decodeStream)
                } finally {
                    c.disconnect()
                }
            } catch (e: Exception) {
                Log.w("StaticMapLoader", "지도를 불러오지 못함", e)
                null
            }
        }

    private companion object {
        const val TIMEOUT_MS = 8_000
    }
}
