package ai.naru.app.camping.morning

import ai.naru.app.camping.bedtime.ControlResult
import ai.naru.app.vehicle.ControlTarget
import ai.naru.app.vehicle.ControlVerifier
import ai.naru.app.vehicle.VehicleGateway
import ai.naru.app.vehicle.VehicleResult

/**
 * 기상 조명 점등. 밤 테마 조명을 밝은 햇살색으로 바꾼다.
 * 지원 여부 확인 → 요청 → 다시 조회해서 확인(최대 3초). 실패해도 다시 시도하지 않는다.
 * 원래 조명은 [SettingsRestorer]가 사용자가 일어난 뒤 되돌린다.
 */
class MorningLightApplier(private val vehicle: VehicleGateway) {

    private val verifier = ControlVerifier(vehicle)

    /** 요청 → 확인까지 한 번에. 결과는 최종 값이다 */
    suspend fun apply(): ControlResult {
        val requested = request()
        return if (requested == ControlResult.Verifying) verify(target()) else requested
    }

    /** 아침 조명 요청만 보낸다. 전달됐으면 [ControlResult.Verifying] */
    suspend fun request(): ControlResult {
        if (vehicle.capabilities().ambientBrightnessRange == null) return ControlResult.NotSupported
        return when (val result = vehicle.setAmbientLight(MorningRules.morningLight)) {
            is VehicleResult.Failure -> ControlResult.Failed(result.reason)
            is VehicleResult.Success -> ControlResult.Verifying
        }
    }

    /** 아침 조명의 확인 기준: 켜짐·밝기, 그리고 색을 보냈으면 색까지 */
    suspend fun target(): ControlTarget.Light =
        ControlTarget.Light(MorningRules.morningLight, checkColor = vehicle.capabilities().ambientColorSupported)

    suspend fun verify(target: ControlTarget): ControlResult =
        if (verifier.awaitApplied(target)) ControlResult.Applied else ControlResult.Unverified
}
