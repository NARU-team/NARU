package ai.naru.app.camping.arrival

import ai.naru.app.location.LatLng
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * "다른 곳 찾기" (이슈 #72): 도착 판정이 주의·이동 권장일 때 가까운 대안 장소 3곳.
 * [origin]은 지도 중심(차량 위치). 못 구하면 null → 지도 없이 카드만.
 */
data class AlternativesState(
    val loading: Boolean = true,
    val origin: LatLng? = null,
    val places: List<NearbyPlace> = emptyList(),
    /** 후보 id → 그곳의 밤 날씨 (기상청 단기예보). 조회 실패면 null (이슈 #77) */
    val weather: Map<String, NightWeather?> = emptyMap(),
    /** 바람 약한 순으로 골랐는지 (이동 사유가 강풍일 때) */
    val sortedByWind: Boolean = false,
)

object Alternatives {
    const val MAX_PLACES = 3

    /** 직선거리 → 도로 거리 보정 (제안값, 실제 경로 API 없이 근사) */
    const val ROAD_FACTOR = 1.3

    /** 근사 평균 속도 km/h (제안값) */
    const val AVERAGE_KMH = 40.0

    /** 지도의 바람(이동 사유) 범위 원 반경. 기상청 단기예보 격자(5km)의 절반 — 그 격자 하나의 예보라는 뜻 */
    const val WIND_AREA_RADIUS_M = 2_500.0

    /** 이 풍속(m/s) 이하면 "바람 약함" (제안값). 강풍은 아니지만 그보다 세면 숫자만 */
    const val CALM_WIND_MS = 4

    /** 바람을 조회해 볼 후보 수. 이 중에서 3곳을 고른다 */
    const val CANDIDATE_POOL = 5

    /** 지금 장소(근처 야영장으로 고른 곳이면 그 id)와 [minDistanceKm] 안쪽은 빼고 가까운 순 [limit]곳 */
    fun pick(places: List<NearbyPlace>, currentPlaceId: String?, minDistanceKm: Double = 0.0, limit: Int = MAX_PLACES): List<NearbyPlace> =
        places.filter { it.id != currentPlaceId && it.distanceKm > minDistanceKm }.sortedBy { it.distanceKm }.take(limit)

    /** 이동 사유가 강풍이면 바람 약한 순으로 고른다 */
    fun sortByWind(assessment: ArrivalAssessment): Boolean =
        assessment.reasons.firstOrNull { it.grade == ArrivalGrade.MOVE } == ArrivalReason.StrongWind

    /**
     * 후보 중 3곳. [byWind]면 강풍 아님 → 모름 → 강풍 순, 같은 그룹은 풍속 낮은 순, 그다음 가까운 순.
     * 아니면 가까운 순 그대로.
     */
    fun rank(pool: List<NearbyPlace>, weather: Map<String, NightWeather?>, byWind: Boolean): List<NearbyPlace> {
        if (!byWind) return pool.sortedBy { it.distanceKm }.take(MAX_PLACES)
        return pool.sortedWith(
            compareBy<NearbyPlace>(
                { p -> weather[p.id]?.let { if (it.strongWind) 2 else 0 } ?: 1 },
                // 화면에 보이는 반올림 값으로 비교한다 (2.1과 2.3이 둘 다 2m/s로 보이는데 순서가 갈리지 않게)
                { p -> weather[p.id]?.maxWindMs?.roundToInt() ?: Int.MAX_VALUE },
                { p -> p.distanceKm },
            ),
        ).take(MAX_PLACES)
    }

    /** 카드·지도용 바람 표시. 모르면 null */
    fun windLabel(weather: NightWeather?): String? {
        val w = weather ?: return null
        val ms = w.maxWindMs?.roundToInt()
        val prefix = when {
            w.strongWind -> "바람 강함"
            ms != null && ms <= CALM_WIND_MS -> "바람 약함"
            else -> "바람"
        }
        return if (ms != null) "$prefix ${ms}m/s" else prefix
    }

    /**
     * 날씨(바람·비·추위·만조)가 이유면 같은 예보 범위 안은 같은 날씨라 뺀다. 차박 금지는 장소 문제라 가까워도 된다.
     */
    fun minDistanceKm(assessment: ArrivalAssessment): Double =
        if (assessment.reasons.firstOrNull { it.grade == ArrivalGrade.MOVE } == ArrivalReason.Prohibited) 0.0
        else WIND_AREA_RADIUS_M / 1000

    /** 차로 걸리는 시간(분) 근사. 최소 1분 */
    fun driveMinutes(distanceKm: Double): Int =
        ceil(distanceKm * ROAD_FACTOR / AVERAGE_KMH * 60).toInt().coerceAtLeast(1)

    /** 화면 위쪽 배지와 이유 한 줄. 판정 이유 중 가장 앞의 이동 권장 사유를 쓴다 */
    fun reason(assessment: ArrivalAssessment, conditions: SiteConditions): Pair<String, String> {
        val r = assessment.reasons.firstOrNull { it.grade == ArrivalGrade.MOVE }
        return when (r) {
            ArrivalReason.StrongWind -> {
                val ms = conditions.weather?.maxWindMs?.roundToInt()
                "바람 강함" to (if (ms != null) "지금 있는 곳은 밤새 바람이 ${ms}m/s까지 불어요." else "지금 있는 곳은 밤새 바람이 강해요.")
            }
            ArrivalReason.HeavyRain -> "비 많음" to "지금 있는 곳은 밤사이 비가 많이 와요."
            is ArrivalReason.ExtremeCold -> "강추위" to "지금 있는 곳은 밤 최저 ${r.minTempC.roundToInt()}°C까지 내려가요."
            is ArrivalReason.NightHighTide -> "밤 만조" to "지금 있는 곳은 밤 ${r.at}에 만조예요."
            ArrivalReason.Prohibited -> "차박 금지" to "지금 있는 곳은 차박 금지 장소예요."
            else -> "이동 권장" to "오늘 밤 지금 있는 곳은 권하지 않아요."
        }
    }
}
