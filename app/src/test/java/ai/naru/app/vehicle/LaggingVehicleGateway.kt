package ai.naru.app.vehicle

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * 테스트용: SDK 성공 응답은 바로 주지만 실제 반영은 [release]할 때까지 미루는 차량
 * (Virtual Console이 꺼진 Pleos 에뮬레이터 재현). 반영할 때 구독 알림([controlChanges])을 보낸다.
 */
class LaggingVehicleGateway(val inner: FakeVehicleGateway) : VehicleGateway by inner {

    /** true면 set 요청을 쌓아 두기만 한다 */
    var holding = false
    private val queued = mutableListOf<suspend () -> ControlProperty>()
    private val changes = MutableSharedFlow<ControlProperty>(extraBufferCapacity = 64)

    override val controlChanges: Flow<ControlProperty> = changes

    /** 현재 구독 중인 수집자 수 (등록·해제 확인용) */
    val subscribers: Int get() = changes.subscriptionCount.value

    override suspend fun setTargetTemperature(celsius: Float): VehicleResult<Unit> =
        enqueue(ControlProperty.TARGET_TEMPERATURE) { inner.setTargetTemperature(celsius) }

    override suspend fun setHvacPower(on: Boolean): VehicleResult<Unit> =
        enqueue(ControlProperty.HVAC_POWER) { inner.setHvacPower(on) }

    override suspend fun setAmbientLight(light: AmbientLight): VehicleResult<Unit> =
        enqueue(ControlProperty.AMBIENT_LIGHT) { inner.setAmbientLight(light) }

    private suspend fun enqueue(property: ControlProperty, apply: suspend () -> VehicleResult<Unit>): VehicleResult<Unit> {
        if (!holding) return apply().also { if (it is VehicleResult.Success) changes.tryEmit(property) }
        queued += { apply(); property }
        return VehicleResult.Success(Unit)
    }

    /** 쌓인 요청을 반영한다. [reversed]면 보낸 순서와 반대로 (SDK 반영 순서가 보장되지 않는 경우) */
    suspend fun release(reversed: Boolean = false) {
        holding = false
        val pending = if (reversed) queued.reversed() else queued.toList()
        queued.clear()
        for (apply in pending) changes.tryEmit(apply())
    }

    /** 쌓인 요청 중 [index]번째만 반영한다 */
    suspend fun releaseOnly(index: Int) {
        val apply = queued.removeAt(index)
        changes.tryEmit(apply())
    }

    val queuedCount: Int get() = queued.size
}
