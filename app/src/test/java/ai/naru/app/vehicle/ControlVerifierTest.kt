package ai.naru.app.vehicle

import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlVerifierTest {

    private val light = AmbientLight(on = true, brightness = 30, colorRgb = 0x2F7DD1)

    // --- 비교 기준 (순수 함수) ---

    @Test
    fun `설정 온도는 0_25도 이내면 맞고 그보다 크면 다르다`() {
        val target = ControlTarget.Temperature(22f)
        assertTrue(ControlVerify.matches(target, 22f))
        assertTrue(ControlVerify.matches(target, 22.25f))
        assertTrue(ControlVerify.matches(target, 21.75f))
        assertFalse(ControlVerify.matches(target, 22.5f))
        assertFalse(ControlVerify.matches(target, 21.5f))
    }

    @Test
    fun `조명은 켜짐과 밝기를 비교하고 색을 보냈으면 색까지 비교한다`() {
        val withColor = ControlTarget.Light(light, checkColor = true)
        val noColor = ControlTarget.Light(light, checkColor = false)
        assertTrue(ControlVerify.matches(withColor, light))
        assertFalse(ControlVerify.matches(withColor, light.copy(colorRgb = 0xFFFFFF)))
        assertTrue(ControlVerify.matches(noColor, light.copy(colorRgb = 0xFFFFFF)))
        assertFalse(ControlVerify.matches(withColor, light.copy(brightness = 31)))
        assertFalse(ControlVerify.matches(withColor, light.copy(on = false)))
    }

    @Test
    fun `색은 RGB만 비교한다 (상위 알파 바이트 무시)`() {
        val target = ControlTarget.Light(light, checkColor = true)
        assertTrue(ControlVerify.matches(target, light.copy(colorRgb = 0xFF2F7DD1.toInt())))
    }

    @Test
    fun `끄는 요청은 기본으로 밝기까지 보고, checkWhenOff가 false면 꺼짐만 본다`() {
        val off = light.copy(on = false)
        assertFalse(ControlVerify.matches(ControlTarget.Light(off, checkColor = true), off.copy(brightness = 70)))
        assertTrue(ControlVerify.matches(ControlTarget.Light(off, checkColor = true, checkWhenOff = false), off.copy(brightness = 70)))
    }

    @Test
    fun `공조 전원은 값이 같아야 맞다`() {
        assertTrue(ControlVerify.matches(ControlTarget.HvacPower(true), true))
        assertFalse(ControlVerify.matches(ControlTarget.HvacPower(true), false))
    }

    // --- 0.5초 간격 최대 3초 재조회 ---

    @Test
    fun `반영이 2_4초 늦어도 3초 안이면 적용 완료`() = runTest {
        val vehicle = LaggingVehicleGateway(FakeVehicleGateway(targetTemperature = 21.5f)).apply { holding = true }
        vehicle.setTargetTemperature(22f)
        val verifier = ControlVerifier(vehicle)

        val result = async { verifier.awaitApplied(ControlTarget.Temperature(22f)) }
        advanceTimeBy(2_400) // 0~2.0초 조회에서는 아직 다름
        vehicle.release()
        runCurrent()
        assertFalse(result.isCompleted)
        advanceTimeBy(101) // 2.5초 조회에서 맞음
        runCurrent()
        assertTrue(result.isCompleted)
        assertTrue(result.await())
    }

    @Test
    fun `3초 동안 반영되지 않으면 실패로 끝나고 명령을 다시 보내지 않는다`() = runTest {
        val vehicle = LaggingVehicleGateway(FakeVehicleGateway(targetTemperature = 21.5f)).apply { holding = true }
        vehicle.setTargetTemperature(22f)
        val verifier = ControlVerifier(vehicle)

        val started = currentTime
        assertFalse(verifier.awaitApplied(ControlTarget.Temperature(22f)))
        assertEquals(ControlVerify.TIMEOUT_MS, currentTime - started)
        assertEquals(1, vehicle.queuedCount)
    }

    @Test
    fun `늦은 반영은 구독 알림으로 받고, 끝나면 구독을 해제한다`() = runTest {
        val vehicle = LaggingVehicleGateway(FakeVehicleGateway(targetTemperature = 21.5f)).apply { holding = true }
        vehicle.setTargetTemperature(22f)
        val verifier = ControlVerifier(vehicle)

        val done = launch { verifier.awaitLateApplied(ControlTarget.Temperature(22f)) }
        runCurrent()
        assertEquals(1, vehicle.subscribers)
        assertFalse(done.isCompleted)

        vehicle.release()
        runCurrent()
        assertTrue(done.isCompleted)
        assertEquals(0, vehicle.subscribers)
    }

    @Test
    fun `다른 값이 늦게 반영되면 계속 기다리고, 취소하면 구독을 해제한다`() = runTest {
        val vehicle = LaggingVehicleGateway(FakeVehicleGateway(targetTemperature = 21.5f)).apply { holding = true }
        vehicle.setTargetTemperature(23f)
        val verifier = ControlVerifier(vehicle)

        val waiting = launch { verifier.awaitLateApplied(ControlTarget.Temperature(22f)) }
        runCurrent()
        vehicle.release()
        runCurrent()
        assertFalse(waiting.isCompleted)

        waiting.cancel()
        runCurrent()
        assertEquals(0, vehicle.subscribers)
    }
}
