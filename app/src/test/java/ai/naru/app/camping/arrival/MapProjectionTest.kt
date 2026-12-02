package ai.naru.app.camping.arrival

import ai.naru.app.location.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapProjectionTest {
    private val center = LatLng(37.6, 129.11)

    @Test
    fun `중심은 0, 동쪽은 +x, 북쪽은 -y`() {
        assertEquals(0.0 to 0.0, MapProjection.offset(center, center, 12))
        val (ex, _) = MapProjection.offset(center, LatLng(37.6, 129.2), 12)
        val (_, ny) = MapProjection.offset(center, LatLng(37.7, 129.11), 12)
        assertTrue(ex > 0)
        assertTrue(ny < 0)
    }

    @Test
    fun `레벨이 하나 오르면 거리는 두 배`() {
        val p = LatLng(37.65, 129.15)
        val (x12, _) = MapProjection.offset(center, p, 12)
        val (x13, _) = MapProjection.offset(center, p, 13)
        assertEquals(x12 * 2, x13, 1e-6)
    }

    @Test
    fun `후보가 다 들어오는 가장 확대된 레벨`() {
        val far = LatLng(37.6, 129.21) // 약 8.8km 동쪽
        val level = MapProjection.fitLevel(center, listOf(far), 400, 300, 40)
        val (dx, _) = MapProjection.offset(center, far, level)
        assertTrue(dx <= 160)
        val (dxNext, _) = MapProjection.offset(center, far, level + 1)
        assertTrue(dxNext > 160)
    }
}
