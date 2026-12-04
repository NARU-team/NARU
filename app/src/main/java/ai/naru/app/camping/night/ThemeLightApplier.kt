package ai.naru.app.camping.night

import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.camping.bedtime.ControlResult
import ai.naru.app.vehicle.AmbientLight
import ai.naru.app.vehicle.ControlTarget
import ai.naru.app.vehicle.ControlVerifier
import ai.naru.app.vehicle.VehicleGateway
import ai.naru.app.vehicle.VehicleResult

/**
 * 밤 테마 조명 적용. 원래 조명은 취침 준비 단계에서 이미 백업했다.
 * 지원 여부 확인 → 요청 → 다시 조회해서 확인(최대 3초). 실패해도 다시 시도하지 않는다.
 */
class ThemeLightApplier(private val vehicle: VehicleGateway) {

    private val verifier = ControlVerifier(vehicle)

    /** 요청 → 확인까지 한 번에. 결과는 최종 값이다 */
    suspend fun apply(theme: PlaceType): ControlResult {
        val requested = request(theme)
        return if (requested == ControlResult.Verifying) verify(target(theme)) else requested
    }

    /** 테마 조명 요청만 보낸다. 전달됐으면 [ControlResult.Verifying] */
    suspend fun request(theme: PlaceType): ControlResult {
        if (vehicle.capabilities().ambientBrightnessRange == null) return ControlResult.NotSupported
        return when (val result = vehicle.setAmbientLight(NightThemes.ambientFor(theme))) {
            is VehicleResult.Failure -> ControlResult.Failed(result.reason)
            is VehicleResult.Success -> ControlResult.Verifying
        }
    }

    /** 테마 조명의 확인 기준: 켜짐·밝기, 그리고 색을 보냈으면 색까지 */
    suspend fun target(theme: PlaceType): ControlTarget.Light =
        ControlTarget.Light(NightThemes.ambientFor(theme), checkColor = vehicle.capabilities().ambientColorSupported)

    suspend fun verify(target: ControlTarget): ControlResult =
        if (verifier.awaitApplied(target)) ControlResult.Applied else ControlResult.Unverified

    /** 테마 끄기: 취침 준비 때 백업한 원래 조명으로 되돌린다. 백업이 없으면 건드리지 않는다 */
    suspend fun turnOff(original: AmbientLight?): ControlResult {
        if (vehicle.capabilities().ambientBrightnessRange == null) return ControlResult.NotSupported
        if (original == null) return ControlResult.Unverified
        return when (val result = vehicle.setAmbientLight(original)) {
            is VehicleResult.Failure -> ControlResult.Failed(result.reason)
            // 원래 꺼져 있던 조명이면 꺼짐만 확인한다 (기존 기준 유지)
            is VehicleResult.Success -> verify(
                ControlTarget.Light(original, checkColor = vehicle.capabilities().ambientColorSupported, checkWhenOff = false),
            )
        }
    }
}
