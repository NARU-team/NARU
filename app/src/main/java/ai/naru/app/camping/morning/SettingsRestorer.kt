package ai.naru.app.camping.morning

import ai.naru.app.camping.bedtime.ControlResult
import ai.naru.app.camping.bedtime.VehicleBackup
import ai.naru.app.vehicle.AmbientLight
import ai.naru.app.vehicle.ControlProperty
import ai.naru.app.vehicle.ControlTarget
import ai.naru.app.vehicle.ControlVerifier
import ai.naru.app.vehicle.VehicleGateway
import ai.naru.app.vehicle.VehicleResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * 설정 복구 결과. 항목이 null이면 백업이 없어(읽지 못했거나 미지원) 건너뛴 것이다.
 */
data class RestoreReport(
    val temperature: ControlResult?,
    val ambient: ControlResult?,
    /** 차박 전에 꺼져 있던 공조를 다시 끈 결과. 원래 켜져 있었으면 null */
    val hvacPower: ControlResult? = null,
) {
    /** 직접 확인이 필요한 항목이 있는지 (반영을 확인하지 못했거나 실패) */
    val needsManualCheck: Boolean
        get() = listOfNotNull(temperature, ambient, hvacPower).any { it != ControlResult.Applied }
}

/**
 * 취침 준비 때 백업한 원래 차량 설정을 되돌린다 (설계 문서 데이터 흐름의 기상 구간).
 *
 * 항목마다 지원 여부 확인 → 요청 → 다시 조회해서 확인(최대 3초).
 * 한 항목이 실패해도 나머지는 계속 진행하고, 자동으로 다시 시도하지 않는다.
 * 복구 뒤에도 밤에 보낸 요청이 늦게 반영될 수 있어 [recheck]로 실제 값을 다시 맞춰 본다.
 */
class SettingsRestorer(private val vehicle: VehicleGateway) {

    private val verifier = ControlVerifier(vehicle)

    suspend fun restore(backup: VehicleBackup?): RestoreReport {
        if (backup == null) return RestoreReport(temperature = null, ambient = null)
        val capabilities = vehicle.capabilities()

        // 1. 온도·조명 요청을 보낸다
        val temperatureSent = backup.targetTempC?.let { original ->
            if (capabilities.targetTemperatureRange == null) {
                ControlResult.NotSupported
            } else {
                when (val result = vehicle.setTargetTemperature(original)) {
                    is VehicleResult.Failure -> ControlResult.Failed(result.reason)
                    is VehicleResult.Success -> ControlResult.Verifying
                }
            }
        }
        val ambientSent = backup.ambient?.let { original ->
            if (capabilities.ambientBrightnessRange == null) {
                ControlResult.NotSupported
            } else {
                when (val result = vehicle.setAmbientLight(original)) {
                    is VehicleResult.Failure -> ControlResult.Failed(result.reason)
                    is VehicleResult.Success -> ControlResult.Verifying
                }
            }
        }

        // 2. 두 항목의 반영을 함께 확인한다 (각각 최대 3초)
        val (temperature, ambient) = coroutineScope {
            val t = async { temperatureSent?.let { verifyIfSent(it, temperatureTarget(backup)) } }
            val a = async { ambientSent?.let { verifyIfSent(it, ambientTarget(backup)) } }
            t.await() to a.await()
        }

        // 3. 온도를 되돌린 뒤에 공조를 끈다 (꺼진 상태에서는 온도를 바꿀 수 없음)
        val hvacPower = if (backup.hvacPowerOn == false) {
            when (val result = vehicle.setHvacPower(false)) {
                is VehicleResult.Failure -> ControlResult.Failed(result.reason)
                is VehicleResult.Success -> verifyIfSent(ControlResult.Verifying, ControlTarget.HvacPower(false))
            }
        } else {
            null
        }

        return RestoreReport(temperature, ambient, hvacPower)
    }

    /**
     * 복구 뒤 차량 값이 바뀌었다는 알림([property])을 받으면 그 항목을 다시 읽어 결과를 고친다.
     * - 백업 값과 같아졌으면 [ControlResult.Applied] (복구 요청이 늦게 반영됨)
     * - 이번 세션에 보낸 요청값([sessionRequests], 밤 온도·테마 조명 등)과 같아졌으면 [ControlResult.Unverified]
     *   (이전 요청이 복구 뒤에 늦게 반영되어 복구값과 달라짐)
     * - 그 밖의 값(사용자가 직접 바꿈, 다른 모드가 바꿈)이면 그대로 둔다. 복구 실패로 몰지 않는다
     * 확인 결과가 있던 항목(Applied·Unverified)만 고치고, 읽지 못하면 그대로 둔다 (꺼진 공조의 온도 등).
     */
    suspend fun recheck(
        backup: VehicleBackup,
        report: RestoreReport,
        property: ControlProperty,
        sessionRequests: List<ControlTarget> = emptyList(),
    ): RestoreReport {
        val stale = sessionRequests.filter { it.property == property }
        return when (property) {
            ControlProperty.TARGET_TEMPERATURE ->
                report.copy(temperature = recheckItem(report.temperature, temperatureTarget(backup), stale))
            ControlProperty.AMBIENT_LIGHT ->
                report.copy(ambient = recheckItem(report.ambient, ambientTarget(backup), stale))
            ControlProperty.HVAC_POWER ->
                report.copy(hvacPower = recheckItem(report.hvacPower, ControlTarget.HvacPower(false).takeIf { backup.hvacPowerOn == false }, stale))
        }
    }

    private suspend fun recheckItem(current: ControlResult?, target: ControlTarget?, stale: List<ControlTarget>): ControlResult? {
        if (target == null || (current != ControlResult.Applied && current != ControlResult.Unverified)) return current
        return when (verifier.isApplied(target)) {
            true -> ControlResult.Applied
            null -> current
            false -> if (stale.any { verifier.isApplied(it) == true }) ControlResult.Unverified else current
        }
    }

    private suspend fun verifyIfSent(sent: ControlResult, target: ControlTarget?): ControlResult {
        if (sent != ControlResult.Verifying || target == null) return sent
        return if (verifier.awaitApplied(target)) ControlResult.Applied else ControlResult.Unverified
    }

    private fun temperatureTarget(backup: VehicleBackup): ControlTarget? = backup.targetTempC?.let { ControlTarget.Temperature(it) }

    /** 켜짐 여부와 밝기, 그리고 색을 보냈으면 색까지 비교한다. 꺼진 조명도 밝기·색을 되돌리므로 함께 본다 */
    private suspend fun ambientTarget(backup: VehicleBackup): ControlTarget? = backup.ambient?.let { original: AmbientLight ->
        ControlTarget.Light(original, checkColor = vehicle.capabilities().ambientColorSupported)
    }
}
