package ai.naru.app.camping.morning

import ai.naru.app.camping.bedtime.ControlResult
import ai.naru.app.camping.bedtime.VehicleBackup
import ai.naru.app.vehicle.AmbientLight
import ai.naru.app.vehicle.ControlProperty
import ai.naru.app.vehicle.ControlTarget
import ai.naru.app.vehicle.LaggingVehicleGateway
import ai.naru.app.vehicle.FailureReason
import ai.naru.app.vehicle.FakeVehicleGateway
import ai.naru.app.vehicle.VehicleCapabilities
import ai.naru.app.vehicle.VehicleResult
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRestorerTest {

    private val original = VehicleBackup(
        targetTempC = 22f,
        ambient = AmbientLight(on = false, brightness = 100, colorRgb = 0xFFFFFF),
    )

    /** 밤 설정이 적용된 상태의 차량 */
    private fun nightVehicle(capabilities: VehicleCapabilities? = null) = FakeVehicleGateway(
        targetTemperature = 25f,
        ambientLight = AmbientLight(on = true, brightness = 30, colorRgb = 0x2E8B57),
        capabilities = capabilities ?: VehicleCapabilities(15f..30f, 0..100, true),
    )

    @Test
    fun `백업한 온도와 조명을 되돌리고 반영을 확인한다`() = runBlocking {
        val fake = nightVehicle()
        val report = SettingsRestorer(fake).restore(original)

        assertEquals(RestoreReport(ControlResult.Applied, ControlResult.Applied), report)
        assertFalse(report.needsManualCheck)
        assertEquals(VehicleResult.Success(22f), fake.getTargetTemperature())
        // 끄는 복구여도 밤 조명의 밝기·색이 남지 않는다
        assertEquals(VehicleResult.Success(original.ambient!!), fake.getAmbientLight())
    }

    @Test
    fun `한 항목이 실패해도 나머지는 계속 복구한다`() = runBlocking {
        val fake = nightVehicle()
        fake.nextFailure = FailureReason.CONNECTION // 첫 제어(온도)만 실패

        val report = SettingsRestorer(fake).restore(original)

        assertEquals(ControlResult.Failed(FailureReason.CONNECTION), report.temperature)
        assertEquals(ControlResult.Applied, report.ambient)
        assertTrue(report.needsManualCheck)
    }

    @Test
    fun `백업하지 못한 항목은 건너뛴다`() = runBlocking {
        val report = SettingsRestorer(nightVehicle()).restore(VehicleBackup(targetTempC = 22f, ambient = null))
        assertEquals(RestoreReport(ControlResult.Applied, null), report)
    }

    @Test
    fun `백업이 없으면 아무것도 하지 않는다`() = runBlocking {
        val fake = nightVehicle()
        assertEquals(RestoreReport(null, null), SettingsRestorer(fake).restore(null))
        assertEquals(VehicleResult.Success(25f), fake.getTargetTemperature())
    }

    @Test
    fun `지원하지 않는 제어는 시도하지 않는다`() = runBlocking {
        val fake = nightVehicle(VehicleCapabilities(targetTemperatureRange = null, ambientBrightnessRange = null, ambientColorSupported = false))
        val report = SettingsRestorer(fake).restore(original)
        assertEquals(RestoreReport(ControlResult.NotSupported, ControlResult.NotSupported), report)
        assertTrue(report.needsManualCheck)
    }

    @Test
    fun `차박 전에 꺼져 있던 공조는 온도를 되돌린 뒤 다시 끈다`() = runBlocking {
        val fake = FakeVehicleGateway(targetTemperature = 24f)
        val report = SettingsRestorer(fake).restore(VehicleBackup(targetTempC = 22f, ambient = null, hvacPowerOn = false))
        assertEquals(ControlResult.Applied, report.temperature)
        assertEquals(ControlResult.Applied, report.hvacPower)
        assertEquals(false, fake.hvacPowerOn)
    }

    @Test
    fun `복구 요청이 3초 안에 반영되지 않으면 반영 확인 필요로 남긴다`() = runTest {
        val vehicle = LaggingVehicleGateway(nightVehicle()).apply { holding = true }
        val report = SettingsRestorer(vehicle).restore(original)
        assertEquals(ControlResult.Unverified, report.temperature)
        assertEquals(ControlResult.Unverified, report.ambient)
        assertTrue(report.needsManualCheck)
    }

    @Test
    fun `복구 뒤 늦게 반영되면 성공으로 고친다`() = runTest {
        val vehicle = LaggingVehicleGateway(nightVehicle()).apply { holding = true }
        val restorer = SettingsRestorer(vehicle)
        val report = restorer.restore(original)
        vehicle.release()

        val fixed = restorer.recheck(original, restorer.recheck(original, report, ControlProperty.TARGET_TEMPERATURE), ControlProperty.AMBIENT_LIGHT)
        assertEquals(RestoreReport(ControlResult.Applied, ControlResult.Applied), fixed)
        assertFalse(fixed.needsManualCheck)
    }

    @Test
    fun `복구 뒤 밤에 보낸 요청이 늦게 반영되어 값이 달라지면 성공을 유지하지 않는다`() = runBlocking {
        val fake = nightVehicle()
        val restorer = SettingsRestorer(fake)
        val report = restorer.restore(original)
        assertEquals(ControlResult.Applied, report.temperature)

        fake.setTargetTemperature(25f) // 밤에 보낸 25°C가 복구 뒤에 반영됨
        val nightRequests = listOf(ControlTarget.Temperature(25f))
        val after = restorer.recheck(original, report, ControlProperty.TARGET_TEMPERATURE, nightRequests)
        assertEquals(ControlResult.Unverified, after.temperature)
        assertTrue(after.needsManualCheck)
    }

    @Test
    fun `복구 뒤 세션 요청과 상관없는 값으로 바뀌면 복구 실패로 바꾸지 않는다`() = runBlocking {
        val fake = nightVehicle()
        val restorer = SettingsRestorer(fake)
        val report = restorer.restore(original)

        fake.setTargetTemperature(19f) // 사용자가 직접 바꿈 (세션에서 요청한 적 없는 값)
        val after = restorer.recheck(original, report, ControlProperty.TARGET_TEMPERATURE, listOf(ControlTarget.Temperature(25f)))
        assertEquals(ControlResult.Applied, after.temperature)
    }

    @Test
    fun `복구 뒤 값을 읽지 못하면 결과를 바꾸지 않고, 실패·미지원 항목은 다시 보지 않는다`() = runBlocking {
        val fake = nightVehicle()
        val restorer = SettingsRestorer(fake)
        val report = RestoreReport(temperature = ControlResult.Applied, ambient = ControlResult.Failed(FailureReason.CONNECTION))
        fake.setHvacPower(false) // 꺼진 공조에서는 설정 온도를 읽지 못한다
        assertEquals(report, restorer.recheck(original, report, ControlProperty.TARGET_TEMPERATURE))
        assertEquals(report, restorer.recheck(original, report, ControlProperty.AMBIENT_LIGHT))
    }
}
