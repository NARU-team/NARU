package ai.naru.app.vehicle

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull
import kotlin.math.abs

/**
 * 차량 제어 반영 확인에 쓰는 값 (차박·쉼표 공통).
 *
 * SDK의 set 성공 콜백은 "요청이 전달됨"이지 실제 반영이 아니다.
 * Pleos Connect Emulator는 반영까지 시간이 걸리고, Virtual Console이 꺼져 있으면 켜질 때까지 반영하지 않는다
 * (2026-12-03 로그: 요청 20:26:52 → 콘솔 활성화 20:27:35에 반영).
 */
object ControlVerify {
    /** 다시 조회하는 간격 */
    const val INTERVAL_MS = 500L

    /** 다시 조회하는 최대 시간. 이 안에 맞지 않으면 "반영 확인 필요"로 본다 */
    const val TIMEOUT_MS = 3_000L

    /** 설정 온도 비교 허용 오차(°C). 차량이 0.5°C 단위로 돌려주므로 그보다 작게 둔다 */
    const val TEMPERATURE_TOLERANCE_C = 0.25f

    /** 차박 복구 뒤 늦게 들어온 변경을 지켜보는 최대 시간. 지나면 구독을 해제한다 */
    const val RESTORE_WATCH_MS = 30 * 60_000L

    /** 조회값이 요청값과 맞는지. 순수 함수라 단위 테스트한다 */
    fun matches(target: ControlTarget, actual: Any): Boolean = when (target) {
        is ControlTarget.Temperature -> actual is Float && abs(actual - target.celsius) <= TEMPERATURE_TOLERANCE_C
        is ControlTarget.HvacPower -> actual == target.on
        is ControlTarget.Light -> actual is AmbientLight && lightMatches(target, actual)
    }

    private fun lightMatches(target: ControlTarget.Light, actual: AmbientLight): Boolean {
        val requested = target.light
        if (actual.on != requested.on) return false
        // 끈 조명을 켜짐 여부만 보는 경우 (밤 테마 끄기: 원래 꺼져 있던 조명으로 되돌림)
        if (!requested.on && !target.checkWhenOff) return true
        if (actual.brightness != requested.brightness) return false
        return !target.checkColor || (actual.colorRgb and RGB_MASK) == (requested.colorRgb and RGB_MASK)
    }

    private const val RGB_MASK = 0xFFFFFF
}

/** 반영을 확인할 요청값 */
sealed interface ControlTarget {
    val property: ControlProperty

    data class Temperature(val celsius: Float) : ControlTarget {
        override val property get() = ControlProperty.TARGET_TEMPERATURE
    }

    data class HvacPower(val on: Boolean) : ControlTarget {
        override val property get() = ControlProperty.HVAC_POWER
    }

    /**
     * @property checkColor 색도 보냈는지. 게이트웨이는 차량이 색을 지원할 때만 색을 보낸다
     * @property checkWhenOff 끄는 요청에서도 밝기·색까지 비교할지
     */
    data class Light(
        val light: AmbientLight,
        val checkColor: Boolean,
        val checkWhenOff: Boolean = true,
    ) : ControlTarget {
        override val property get() = ControlProperty.AMBIENT_LIGHT
    }
}

/**
 * 요청한 값이 실제 차량에 반영됐는지 확인한다.
 * 제어 명령을 다시 보내지 않는다 (자동 재시도 금지). 읽기만 반복한다.
 */
class ControlVerifier(private val vehicle: VehicleGateway) {

    /** 지금 차량 값이 요청값과 맞으면 true, 다르면 false, 읽지 못하면 null */
    suspend fun isApplied(target: ControlTarget): Boolean? {
        val read: VehicleResult<Any> = when (target) {
            is ControlTarget.Temperature -> vehicle.getTargetTemperature()
            is ControlTarget.HvacPower -> vehicle.getHvacPower()
            is ControlTarget.Light -> vehicle.getAmbientLight()
        }
        return (read as? VehicleResult.Success)?.let { ControlVerify.matches(target, it.value) }
    }

    /** [ControlVerify.INTERVAL_MS] 간격으로 최대 [ControlVerify.TIMEOUT_MS] 동안 다시 조회한다. 맞으면 true */
    suspend fun awaitApplied(target: ControlTarget): Boolean {
        val attempts = (ControlVerify.TIMEOUT_MS / ControlVerify.INTERVAL_MS).toInt() + 1
        repeat(attempts) { attempt ->
            if (isApplied(target) == true) return true
            if (attempt < attempts - 1) delay(ControlVerify.INTERVAL_MS)
        }
        return false
    }

    /**
     * 늦은 반영을 기다린다: 차량 변경 구독([VehicleGateway.controlChanges])을 받을 때마다 다시 읽어
     * 요청값과 맞으면 돌아온다. 맞을 때까지 돌아오지 않으므로 호출한 쪽이 취소해서 끝낸다 (취소하면 구독도 해제된다).
     * 구독을 지원하지 않는 게이트웨이에서는 영영 돌아오지 않는다 (경고가 그대로 남는다).
     */
    suspend fun awaitLateApplied(target: ControlTarget) {
        vehicle.controlChanges
            .filter { it == target.property }
            .firstOrNull { isApplied(target) == true }
            ?: awaitCancellation()
    }
}
