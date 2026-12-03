package ai.naru.app.camping.morning

import ai.naru.app.camping.arrival.MorningWeather
import ai.naru.app.camping.arrival.Sky
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class MorningPresenterTest {

    @Test
    fun `일출 문장`() {
        assertEquals("12분 뒤 07:02에 해가 떠요.", MorningPresenter.sunriseSentence(LocalTime.of(6, 50), LocalTime.of(7, 2)))
        assertEquals("07:02에 해가 떴어요.", MorningPresenter.sunriseSentence(LocalTime.of(7, 30), LocalTime.of(7, 2)))
        assertEquals("07:02, 12분 뒤", MorningPresenter.sunriseCard(LocalTime.of(6, 50), LocalTime.of(7, 2)))
        assertEquals("07:02에 뜰 거예요", MorningPresenter.sunriseCard(LocalTime.of(7, 30), LocalTime.of(7, 2)))
        assertEquals("07:02에 해가 뜰 거예요.", MorningPresenter.sunriseSentence(LocalTime.of(7, 30), LocalTime.of(7, 2), wake = true))
        assertNull(MorningPresenter.sunriseSentence(LocalTime.of(6, 50), null))
    }

    @Test
    fun `머문 시간`() {
        assertEquals("7시간 40분 머물렀어요", MorningPresenter.staySentence(LocalDateTime.of(2026, 11, 13, 23, 10), LocalDateTime.of(2026, 11, 14, 6, 50)))
    }

    @Test
    fun `배터리 사용량과 예상 범위 비교`() {
        assertEquals("밤새 11% 썼어요", MorningPresenter.batteryUsed(61, 72))
        assertNull(MorningPresenter.batteryUsed(61, null))
        assertEquals("예상 58~63% 안이에요", MorningPresenter.batteryVsForecast(61, 58, 63))
        assertEquals("예상(58~63%)보다 많이 썼어요", MorningPresenter.batteryVsForecast(52, 58, 63))
        assertNull(MorningPresenter.batteryVsForecast(67, null, null))
    }

    @Test
    fun `실내 범위와 실외 줄`() {
        assertEquals("20~22°C", MorningPresenter.cabinRange(20f..22f))
        assertEquals("21°C", MorningPresenter.cabinRange(21f..21f))
        assertEquals("실외 최저 4°C", MorningPresenter.outsideLine(4f, 6f))
        assertEquals("예보 최저 6°C", MorningPresenter.outsideLine(null, 6f))
    }

    @Test
    fun `아침 날씨`() {
        val w = MorningWeather(4f, Sky.CLEAR, dayMaxTempC = 13f, windMs = 2f)
        assertEquals("4°C 맑음", MorningPresenter.weatherValue(w))
        assertEquals("일출 07:02, 낮 최고 13°C", MorningPresenter.weatherDetail(w, java.time.LocalTime.of(7, 2)))
        assertEquals("낮 최고 13°C", MorningPresenter.weatherDetail(w))
        assertNull(MorningPresenter.weatherDetail(MorningWeather(4f, Sky.CLEAR)))
    }
}
