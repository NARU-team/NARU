package ai.naru.app.camping.arrival

import org.junit.Assert.assertEquals
import org.junit.Test

class AlternativesTest {

    private fun place(id: String, km: Double) = NearbyPlace(
        id = id, name = id, kind = null, placeType = null, permission = CampingPermission.ALLOWED,
        facilities = emptyList(), distanceKm = km, lat = 36.5, lon = 126.3,
    )

    @Test
    fun `지금 장소는 빼고 가까운 순 3곳`() {
        val picked = Alternatives.pick(listOf(place("a", 5.0), place("here", 0.1), place("b", 2.0), place("c", 9.0), place("d", 7.0)), "here")
        assertEquals(listOf("b", "a", "d"), picked.map { it.id })
    }

    @Test
    fun `날씨가 이유면 2_5km 안은 빼고, 차박 금지면 가까워도 된다`() {
        val places = listOf(place("a", 0.8), place("b", 1.2), place("c", 9.8), place("d", 3.0))
        val wind = ArrivalAssessment(ArrivalGrade.MOVE, listOf(ArrivalReason.StrongWind))
        val banned = ArrivalAssessment(ArrivalGrade.MOVE, listOf(ArrivalReason.Prohibited))
        assertEquals(listOf("d", "c"), Alternatives.pick(places, null, Alternatives.minDistanceKm(wind)).map { it.id })
        assertEquals(listOf("a", "b", "d"), Alternatives.pick(places, null, Alternatives.minDistanceKm(banned)).map { it.id })
    }

    @Test
    fun `강풍이 이유면 바람 약한 순, 모르는 곳은 약한 곳 뒤 강한 곳 앞`() {
        val pool = listOf(place("near", 3.0), place("calm", 9.0), place("windy", 4.0), place("unknown", 5.0), place("breeze", 7.0))
        fun w(ms: Float, strong: Boolean) = NightWeather(5f, Precipitation.NONE, strongWind = strong, maxWindMs = ms)
        val weather = mapOf("near" to w(9f, false), "calm" to w(3f, false), "windy" to w(15f, true), "unknown" to null, "breeze" to w(5f, false))
        assertEquals(listOf("calm", "breeze", "near"), Alternatives.rank(pool, weather, byWind = true).map { it.id })
        assertEquals(listOf("near", "windy", "unknown"), Alternatives.rank(pool, weather, byWind = false).map { it.id })
    }

    @Test
    fun `소요 시간 근사 - 4_2km는 9분, 아주 가까워도 1분`() {
        assertEquals(9, Alternatives.driveMinutes(4.2))
        assertEquals(1, Alternatives.driveMinutes(0.0))
    }

    @Test
    fun `바람 이유 문구에 최대 풍속`() {
        val conditions = SiteConditions(weather = NightWeather(5f, Precipitation.NONE, strongWind = true, maxWindMs = 14f), highTides = emptyList())
        val (badge, text) = Alternatives.reason(ArrivalAssessment(ArrivalGrade.MOVE, listOf(ArrivalReason.StrongWind)), conditions)
        assertEquals("바람 강함", badge)
        assertEquals("지금 있는 곳은 밤새 바람이 14m/s까지 불어요.", text)
    }
}
