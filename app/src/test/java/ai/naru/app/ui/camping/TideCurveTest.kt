package ai.naru.app.ui.camping

import ai.naru.app.camping.arrival.TideEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class TideCurveTest {

    private val events = listOf(
        TideEvent(LocalTime.of(16, 20), "지금", highlight = false),
        TideEvent(LocalTime.of(2, 14), "만조", highlight = true, tag = "자는 동안"),
        TideEvent(LocalTime.of(8, 31), "간조", highlight = false),
    )

    @Test
    fun `가로축은 지금부터 마지막 줄까지이고 자정을 넘긴다`() {
        val curve = tideCurve(events)!!
        assertEquals((16 * 60 + 11).toFloat(), curve.spanMin, 0.01f) // 16:20 → 다음 날 08:31
        assertEquals(listOf(0f, (9 * 60 + 54).toFloat(), (16 * 60 + 11).toFloat()), curve.points.map { it.min })
    }

    @Test
    fun `만조에서 가장 높고 간조에서 가장 낮다`() {
        val curve = tideCurve(events)!!
        assertEquals(1f, curve.level(curve.points[1].min), 0.001f)
        assertEquals(0f, curve.level(curve.points[2].min), 0.001f)
        assertTrue(curve.level(curve.points[0].min) in 0f..1f)
    }

    @Test
    fun `밤 22시부터 07시까지 자는 동안 띠`() {
        val night = tideCurve(events)!!.night
        assertNotNull(night)
        assertEquals((5 * 60 + 40).toFloat(), night!!.first, 0.01f) // 16:20 → 22:00
        assertEquals((14 * 60 + 40).toFloat(), night.second, 0.01f) // 16:20 → 07:00
    }

    @Test
    fun `만조 간조가 없으면 그리지 않는다`() {
        assertNull(tideCurve(listOf(TideEvent(LocalTime.of(16, 20), "지금", highlight = false))))
        assertNull(tideCurve(emptyList()))
    }
}
