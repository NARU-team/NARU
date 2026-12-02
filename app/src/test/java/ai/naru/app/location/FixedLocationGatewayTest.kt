package ai.naru.app.location

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FixedLocationGatewayTest {

    @Test
    fun `권한이 있으면 실제 위치 대신 고정 위치를 준다`() = runBlocking {
        val gateway = FixedLocationGateway(FakeLocationGateway(LatLng(37.59, 129.09), permitted = true), FixedLocationGateway.MONGSANPO)
        assertEquals(FixedLocationGateway.MONGSANPO, gateway.lastKnown())
    }

    @Test
    fun `권한이 없으면 실제처럼 위치를 주지 않는다`() = runBlocking {
        val gateway = FixedLocationGateway(FakeLocationGateway(LatLng(37.59, 129.09), permitted = false), FixedLocationGateway.MONGSANPO)
        assertFalse(gateway.hasPermission())
        assertNull(gateway.lastKnown())
    }
}
