package ai.naru.app.camping.bedtime

import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.vehicle.AmbientLight
import ai.naru.app.vehicle.ControlTarget
import ai.naru.app.vehicle.ControlVerifier
import ai.naru.app.vehicle.FailureReason
import ai.naru.app.vehicle.VehicleGateway
import ai.naru.app.vehicle.VehicleResult
import java.time.LocalTime

/** 기상 시각을 정한 방식. */
enum class WakeBasis { MANUAL, SUNRISE }

/** 사용자가 취침 준비 단계에서 정한 오늘 밤 설정. */
data class BedtimeSettings(
    val targetTempC: Float,
    val wakeAt: LocalTime,
    val wakeBasis: WakeBasis,
    val theme: PlaceType,
    /** 테마(소리·조명)를 켜 둘 시간(분). [ai.naru.app.camping.night.ThemeTimer.OPTIONS] 중 하나 */
    val themeMinutes: Int = ai.naru.app.camping.night.ThemeTimer.DEFAULT_MINUTES,
)

/**
 * 세션 시작 전 원래 차량 설정 (설계 문서 VEHICLE_BACKUP).
 * 읽지 못했거나 미지원이면 null이고, 복구할 때 그 항목은 건너뛴다.
 */
data class VehicleBackup(
    val targetTempC: Float?,
    val ambient: AmbientLight?,
    /** 차박 전 공조 전원. 꺼져 있었으면 설정 온도를 적용하려고 켜고, 복구할 때 다시 끈다 */
    val hvacPowerOn: Boolean? = null,
)

/** 차량 제어 결과 (설정 온도, 조명 등 공통). */
sealed interface ControlResult {
    /** 요청은 전달됐고 실제 반영을 확인하는 중 (0.5초 간격 최대 3초 재조회) */
    data object Verifying : ControlResult

    /** 다시 조회한 실제 값이 요청값과 일치함 */
    data object Applied : ControlResult

    /** 요청은 전달됐지만 제한 시간 안에 실제 값이 요청값과 맞지 않음 (예: Virtual Console 비활성) */
    data object Unverified : ControlResult

    /** 차량이 이 제어를 지원하지 않음 */
    data object NotSupported : ControlResult

    /** 제어 요청 실패 */
    data class Failed(val reason: FailureReason) : ControlResult
}

/**
 * @property temperature 설정 온도 요청 결과. 요청이 전달됐으면 [ControlResult.Verifying]이고,
 * 반영 확인은 [NightPreparer.verifyTemperature]로 이어서 한다 (밤 화면을 기다리게 하지 않으려고 나눔)
 */
data class NightPreparation(
    val backup: VehicleBackup,
    val temperature: ControlResult,
)

/**
 * "차박 시작하기"를 누른 뒤의 차량 준비 (설계 문서 데이터 흐름의 취침 준비 구간).
 *
 * 1. 지원 여부 확인 → 2. 원래 설정 백업 → 3. 설정 온도 요청 → 4. 다시 조회해서 확인 ([verifyTemperature])
 * 실패해도 자동으로 다시 시도하지 않는다 (기획서: 제어 실패 시 자동 반복 제한, 직접 조작 안내).
 */
class NightPreparer(private val vehicle: VehicleGateway) {

    private val verifier = ControlVerifier(vehicle)

    suspend fun prepare(settings: BedtimeSettings): NightPreparation {
        val capabilities = vehicle.capabilities()
        val tempSupported = capabilities.targetTemperatureRange != null

        // 공조가 꺼져 있으면 설정 온도를 읽을 수도 바꿀 수도 없다 (에뮬레이터 확인: HVAC_TEMPERATURE_SET not available).
        // 원래 전원 상태를 백업하고 먼저 켠 뒤 원래 설정 온도를 읽는다
        val powerBefore = if (tempSupported) vehicle.getHvacPower().valueOrNull() else null
        if (powerBefore == false) turnHvacOn()

        val backup = VehicleBackup(
            targetTempC = vehicle.getTargetTemperature().valueOrNull(),
            ambient = if (capabilities.ambientBrightnessRange != null) vehicle.getAmbientLight().valueOrNull() else null,
            hvacPowerOn = powerBefore,
        )

        return NightPreparation(backup, requestTemperature(settings.targetTempC, tempSupported))
    }

    /**
     * 설정 온도 적용: 요청 → 다시 조회해서 확인. 결과는 [ControlResult.Verifying]이 아닌 최종 값이다.
     */
    suspend fun applyTemperature(celsius: Float, supported: Boolean? = null): ControlResult {
        val requested = requestTemperature(celsius, supported)
        return if (requested == ControlResult.Verifying) verifyTemperature(celsius) else requested
    }

    /**
     * 설정 온도 요청만 보낸다: 지원 확인 → (공조가 꺼져 있으면 켜기) → 요청.
     * 전달됐으면 [ControlResult.Verifying]. 밤 단계의 [◀][▶]·발화 해석 승인에도 쓴다 (이슈 #27).
     */
    suspend fun requestTemperature(celsius: Float, supported: Boolean? = null): ControlResult {
        val canControl = supported ?: (vehicle.capabilities().targetTemperatureRange != null)
        if (!canControl) return ControlResult.NotSupported
        // 밤사이 사용자가 공조를 껐으면 온도를 바꾸기 전에 다시 켠다 (사용자가 온도를 바꾼 경우에만 호출됨)
        if (vehicle.getHvacPower().valueOrNull() == false) {
            turnHvacOn()?.let { return it }
        }
        return when (val result = vehicle.setTargetTemperature(celsius)) {
            is VehicleResult.Failure -> ControlResult.Failed(result.reason)
            is VehicleResult.Success -> ControlResult.Verifying
        }
    }

    /** 요청한 설정 온도가 실제로 반영됐는지 최대 3초 동안 다시 조회한다 */
    suspend fun verifyTemperature(celsius: Float): ControlResult =
        if (verifier.awaitApplied(ControlTarget.Temperature(celsius))) ControlResult.Applied else ControlResult.Unverified

    /**
     * 공조를 켜고 실제로 켜졌는지 최대 3초 동안 확인한다. 꺼진 공조에서는 설정 온도를 읽을 수도 바꿀 수도 없다.
     * 요청이 실패하면 [ControlResult.Failed]. 켜짐을 확인하지 못해도 온도 요청은 이어서 해 본다 (기존 동작 유지).
     */
    private suspend fun turnHvacOn(): ControlResult? {
        (vehicle.setHvacPower(true) as? VehicleResult.Failure)?.let { return ControlResult.Failed(it.reason) }
        verifier.awaitApplied(ControlTarget.HvacPower(true))
        return null
    }

    private fun <T> VehicleResult<T>.valueOrNull(): T? = (this as? VehicleResult.Success)?.value
}
