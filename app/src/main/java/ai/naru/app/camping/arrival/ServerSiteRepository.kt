package ai.naru.app.camping.arrival

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import ai.naru.app.location.LatLng
import java.time.LocalTime

/**
 * 중계 서버(`server/`)에서 장소 정보를 가져온다. 외부 API 키는 서버에만 있다.
 *
 * - [sites]: 실패하면 [IOException]을 던진다. 화면은 "불러오지 못했어요"와 다시 시도를 보여준다.
 * - [conditions]: 실패하면 모든 항목을 null로 돌려준다. 판정 규칙이 "확인 필요"로 보수적으로 처리한다.
 *   Demo 값으로 몰래 대체하지 않는다 (AGENTS.md: 외부 API 실패 시 값을 추정해서 채우지 않는다).
 */
class ServerSiteRepository(private val baseUrl: String) : SiteRepository {

    override suspend fun sites(): List<Site> = ServerJson.parseSites(get("/api/sites"))

    override suspend fun conditions(site: Site): SiteConditions = try {
        ServerJson.parseConditions(get("/api/sites/${site.id}/conditions"))
    } catch (e: Exception) {
        Log.w(TAG, "오늘 밤 정보를 불러오지 못함: ${site.id}", e)
        SiteConditions(weather = null, highTides = null)
    }

    override suspend fun conditionsAt(location: LatLng): LocatedConditions? = try {
        ServerJson.parseLocated(get("/api/conditions?lat=${location.lat}&lon=${location.lon}"))
    } catch (e: Exception) {
        Log.w(TAG, "위치로 오늘 밤 정보를 불러오지 못함", e)
        null
    }

    override suspend fun nearby(location: LatLng): List<NearbyPlace>? = try {
        ServerJson.parseNearby(get("/api/nearby?lat=${location.lat}&lon=${location.lon}"))
    } catch (e: Exception) {
        Log.w(TAG, "근처 야영장을 불러오지 못함", e)
        null
    }

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        val connection = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code: $path")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TAG = "ServerSiteRepository"

        /** 서버는 외부 API를 7초 안에 포기하므로 그보다 조금 길게 기다린다 */
        const val TIMEOUT_MS = 12_000
    }
}

/** 서버 응답 JSON → 앱 모델. 순수 함수라 단위 테스트한다. 모르는 값은 null로 둔다. */
object ServerJson {

    fun parseSites(json: String): List<Site> {
        val array = JSONArray(json)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Site(
                id = o.getString("id"),
                name = o.getString("name"),
                placeType = PlaceType.valueOf(o.getString("placeType")),
                permission = CampingPermission.valueOf(o.getString("permission")),
                facilities = o.getJSONArray("facilities").let { f -> (0 until f.length()).map { f.getString(it) } },
            )
        }
    }

    /** `/api/nearby` 응답: { places, available }. 조회할 수 없었으면(available=false) null */
    fun parseNearby(json: String): List<NearbyPlace>? {
        val o = JSONObject(json)
        if (!o.optBoolean("available")) return null
        val a = o.getJSONArray("places")
        return (0 until a.length()).map { i ->
            val p = a.getJSONObject(i)
            NearbyPlace(
                id = p.getString("id"),
                name = p.getString("name"),
                kind = if (p.isNull("kind")) null else p.getString("kind"),
                placeType = if (p.isNull("placeType")) null else runCatching { PlaceType.valueOf(p.getString("placeType")) }.getOrNull(),
                permission = runCatching { CampingPermission.valueOf(p.getString("permission")) }.getOrDefault(CampingPermission.UNKNOWN),
                facilities = p.optJSONArray("facilities")?.let { f -> (0 until f.length()).map { f.getString(it) } } ?: emptyList(),
                distanceKm = p.getDouble("distanceKm"),
                lat = p.getDouble("lat"),
                lon = p.getDouble("lon"),
                // 이슈 #69 이전 서버 응답에는 없다 → 없으면 false
                licensed = p.optBoolean("licensed", false),
                address = if (p.isNull("address")) null else p.optString("address").ifBlank { null },
            )
        }
    }

    /** `/api/conditions?lat&lon` 응답: { site: 시연 지역 또는 null, conditions } */
    fun parseLocated(json: String): LocatedConditions {
        val o = JSONObject(json)
        val site = if (o.isNull("site")) null else parseSites("[${o.getJSONObject("site")}]").first()
        return LocatedConditions(site, parseConditions(o.getJSONObject("conditions").toString()))
    }

    fun parseConditions(json: String): SiteConditions {
        val o = JSONObject(json)
        return SiteConditions(
            weather = o.objectOrNull("weather")?.let {
                NightWeather(
                    minTempC = it.getDouble("minTempC").toFloat(),
                    precipitation = Precipitation.valueOf(it.getString("precipitation")),
                    strongWind = it.getBoolean("strongWind"),
                    maxWindMs = if (it.isNull("maxWindMs") || !it.has("maxWindMs")) null else it.getDouble("maxWindMs").toFloat(),
                    hourly = it.arrayOrNull("hourly")?.let { a ->
                        (0 until a.length()).map { i ->
                            val h = a.getJSONObject(i)
                            HourlyForecast(
                                time = LocalTime.parse(h.getString("time")),
                                tempC = if (h.isNull("tempC")) null else h.getDouble("tempC").toFloat(),
                                windMs = if (h.isNull("windMs")) null else h.getDouble("windMs").toFloat(),
                            )
                        }
                    } ?: emptyList(),
                )
            },
            highTides = o.arrayOrNull("highTides")?.let { a -> (0 until a.length()).map { LocalTime.parse(a.getString(it)) } },
            lowTides = if (o.has("lowTides")) o.arrayOrNull("lowTides")?.let { a -> (0 until a.length()).map { LocalTime.parse(a.getString(it)) } } else null,
            sunrise = o.stringOrNull("sunrise")?.let(LocalTime::parse),
            morningWeather = o.objectOrNull("morningWeather")?.let {
                MorningWeather(
                    tempC = it.getDouble("tempC").toFloat(),
                    sky = Sky.valueOf(it.getString("sky")),
                    dayMaxTempC = if (!it.has("dayMaxTempC") || it.isNull("dayMaxTempC")) null else it.getDouble("dayMaxTempC").toFloat(),
                    windMs = if (!it.has("windMs") || it.isNull("windMs")) null else it.getDouble("windMs").toFloat(),
                )
            },
        )
    }

    private fun JSONObject.objectOrNull(key: String): JSONObject? = if (isNull(key)) null else optJSONObject(key)
    private fun JSONObject.arrayOrNull(key: String): JSONArray? = if (isNull(key)) null else optJSONArray(key)
    private fun JSONObject.stringOrNull(key: String): String? = if (isNull(key)) null else optString(key)
}
