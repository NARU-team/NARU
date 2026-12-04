package ai.naru.app.vehicle

import ai.pleos.playground.vehicle.Vehicle
import ai.pleos.playground.vehicle.api.model.area.SeatArea
import ai.pleos.playground.vehicle.api.model.capability.AccessType
import ai.pleos.playground.vehicle.constant.area.SeatValue
import ai.pleos.playground.vehicle.constant.control.LightSwitch
import ai.pleos.playground.vehicle.constant.unit.TemperatureUnit
import ai.pleos.playground.vehicle.constant.control.LightState
import ai.pleos.playground.vehicle.listener.AmbientLightBrightnessColorListener
import ai.pleos.playground.vehicle.listener.AmbientLightBrightnessListener
import ai.pleos.playground.vehicle.listener.EvBatteryStateOfChargeListener
import ai.pleos.playground.vehicle.listener.HvacPowerStateListener
import ai.pleos.playground.vehicle.listener.HvacTemperatureListener
import ai.pleos.playground.vehicle.listener.LightStateListener
import android.car.Car
import android.car.VehiclePropertyIds
import android.car.hardware.CarPropertyValue
import android.car.hardware.property.CarPropertyManager
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Pleos Connect 차량(에뮬레이터 포함)과 연결된 [VehicleGateway].
 *
 * - 기어: AAOS `CarPropertyManager`의 `GEAR_SELECTION` (Vehicle SDK Gear API는 Deprecated)
 * - 배터리·공조·조명: Pleos Vehicle SDK
 *
 * 영역(area)은 에뮬레이터 실측 결과를 따른다.
 * - 설정·실내 온도: 운전석 단독 영역
 * - 앰비언트: 좌석 묶음 영역 (capability가 알려주는 영역을 그대로 쓴다)
 */
class PleosVehicleGateway(context: Context) : VehicleGateway, ReadOnlyCarPropertyManagerProvider {

    private val appContext = context.applicationContext
    private val vehicle = Vehicle(appContext).apply { initialize() }
    private val hvac = vehicle.getHVAC()
    private val light = vehicle.getLight()
    private val evBattery = vehicle.getEvBattery()

    override val readOnlyCarPropertyManager: CarPropertyManager? by lazy {
        runCatching { Car.createCar(appContext).getCarManager(Car.PROPERTY_SERVICE) as CarPropertyManager }
            .onFailure { Log.w(TAG, "CarPropertyManager 연결 실패", it) }
            .getOrNull()
    }
    private val propertyManager: CarPropertyManager?
        get() = readOnlyCarPropertyManager

    /** capability 조회 후 채워진다. */
    private var cachedCapabilities: VehicleCapabilities? = null
    private var ambientArea: SeatArea? = null

    override val gear: Flow<Gear> = callbackFlow {
        val manager = propertyManager
        if (manager == null) {
            trySend(Gear.UNKNOWN)
            awaitClose { }
            return@callbackFlow
        }
        val callback = object : CarPropertyManager.CarPropertyEventCallback {
            override fun onChangeEvent(value: CarPropertyValue<*>) {
                trySend(PleosMapping.gearOf(value.value as? Int))
            }

            override fun onErrorEvent(propertyId: Int, areaId: Int) {
                trySend(Gear.UNKNOWN)
            }
        }
        // 구독 직후 현재 값을 한 번 보내고, 이후 변화는 콜백으로 받는다.
        runCatching { manager.getProperty<Int>(VehiclePropertyIds.GEAR_SELECTION, 0).value }
            .onSuccess { trySend(PleosMapping.gearOf(it)) }
            .onFailure { Log.w(TAG, "기어 조회 실패", it); trySend(Gear.UNKNOWN) }
        @Suppress("DEPRECATION")
        manager.registerCallback(callback, VehiclePropertyIds.GEAR_SELECTION, CarPropertyManager.SENSOR_RATE_ONCHANGE)
        awaitClose { manager.unregisterCallback(callback) }
    }.distinctUntilChanged()

    override val batteryPercent: Flow<Int?> = callbackFlow {
        val listener = object : EvBatteryStateOfChargeListener {
            override fun onEvBatteryStateOfChargeUpdated(value: Int?) {
                trySend(value)
            }

            override fun onFailed(e: Exception) {
                Log.w(TAG, "배터리 구독 실패", e)
                trySend(null)
            }
        }
        evBattery.getEvBatteryStateOfCharge(onComplete = { trySend(it) }, onFailed = { trySend(null) })
        evBattery.registerEvBatteryStateOfCharge(listener)
        awaitClose { evBattery.unregisterEvBatteryStateOfCharge(listener) }
    }.distinctUntilChanged()

    /**
     * 공조·조명 변경 구독 (sdk-src Vehicle-2.3.2 HVAC.registerHvacTemperature·registerHvacPowerState,
     * Light.registerAmbientLight{Brightness,BrightnessColor,State}Listener). 수집이 끝나면 모두 해제한다.
     */
    override val controlChanges: Flow<ControlProperty> = callbackFlow {
        val hvacArea = requireHvacPowerArea()
        val lightArea = requireAmbientArea()
        val temperature = object : HvacTemperatureListener {
            override fun onHvacTemperatureUpdated(value: Float?) {
                Log.d(TAG, "구독 이벤트: 설정 온도 $value")
                trySend(ControlProperty.TARGET_TEMPERATURE)
            }
            override fun onFailed(e: Exception) = Log.w(TAG, "설정 온도 구독 실패", e).let { }
        }
        val power = object : HvacPowerStateListener {
            override fun onHvacPowerStateUpdated(value: Boolean?) {
                Log.d(TAG, "구독 이벤트: 공조 전원 $value")
                trySend(ControlProperty.HVAC_POWER)
            }
            override fun onFailed(e: Exception) = Log.w(TAG, "공조 전원 구독 실패", e).let { }
        }
        val brightness = object : AmbientLightBrightnessListener {
            override fun onBrightnessUpdated(value: Int?) {
                Log.d(TAG, "구독 이벤트: 조명 밝기 $value")
                trySend(ControlProperty.AMBIENT_LIGHT)
            }
            override fun onFailed(e: Exception) = Log.w(TAG, "조명 밝기 구독 실패", e).let { }
        }
        val color = object : AmbientLightBrightnessColorListener {
            override fun onBrightnessColorUpdated(value: Int?) {
                Log.d(TAG, "구독 이벤트: 조명 색 ${value?.let { Integer.toHexString(it) }}")
                trySend(ControlProperty.AMBIENT_LIGHT)
            }
            override fun onFailed(e: Exception) = Log.w(TAG, "조명 색 구독 실패", e).let { }
        }
        val state = object : LightStateListener {
            override fun onLightStateUpdated(value: LightState?) {
                Log.d(TAG, "구독 이벤트: 조명 상태 $value")
                trySend(ControlProperty.AMBIENT_LIGHT)
            }
            override fun onFailed(e: Exception) = Log.w(TAG, "조명 상태 구독 실패", e).let { }
        }
        hvac.registerHvacTemperature(DRIVER_AREA, temperature)
        hvacArea?.let { hvac.registerHvacPowerState(it, power) }
        lightArea?.let {
            light.registerAmbientLightBrightnessListener(it, brightness)
            light.registerAmbientLightBrightnessColorListener(it, color)
            light.registerAmbientLightStateListener(it, state)
        }
        Log.d(TAG, "공조·조명 구독 등록 (전원 영역=${hvacArea != null}, 조명 영역=${lightArea != null})")
        awaitClose {
            hvac.unregisterHvacTemperature(DRIVER_AREA, temperature)
            hvacArea?.let { hvac.unregisterHvacPowerState(it, power) }
            lightArea?.let {
                light.unregisterAmbientLightBrightnessListener(it, brightness)
                light.unregisterAmbientLightBrightnessColorListener(it, color)
                light.unregisterAmbientLightStateListener(it, state)
            }
            Log.d(TAG, "공조·조명 구독 해제")
        }
    }

    override suspend fun capabilities(): VehicleCapabilities {
        cachedCapabilities?.let { return it }

        val temperatureRange = awaitCallback { ok, fail ->
            hvac.checkHvacTemperatureCapabilities(
                onComplete = { config, bounds, _ ->
                    val range = bounds[DRIVER_AREA]?.takeIf { config.accessType.writable() }
                    ok(range?.let { it.minValue..it.maxValue })
                },
                onFailed = fail,
            )
        }.valueOrNull()

        val brightness = awaitCallback { ok, fail ->
            light.checkAmbientLightBrightnessCapabilities(
                onComplete = { config, bounds -> ok(bounds.entries.firstOrNull()?.takeIf { config.accessType.writable() }) },
                onFailed = fail,
            )
        }.valueOrNull()

        val colorSupported = awaitCallback { ok, fail ->
            light.checkAmbientLightBrightnessColorCapabilities(
                onComplete = { config, areas -> ok(config.accessType.writable() && areas.isNotEmpty()) },
                onFailed = fail,
            )
        }.valueOrNull() ?: false

        ambientArea = brightness?.key
        return VehicleCapabilities(
            targetTemperatureRange = temperatureRange,
            ambientBrightnessRange = brightness?.value?.let { it.minValue..it.maxValue },
            ambientColorSupported = colorSupported,
        ).also { cachedCapabilities = it }
    }

    override suspend fun getTargetTemperature(): VehicleResult<Float> = awaitCallback<Float?> { ok, fail ->
        hvac.getHvacTemperature(DRIVER_AREA, TemperatureUnit.CELSIUS, ok, fail)
    }.requireValue()

    /**
     * 바깥 온도: Pleos Vehicle SDK에 없어 AAOS 표준 속성 ENV_OUTSIDE_TEMPERATURE(°C, 전역 영역)를 쓴다 (이슈 #33).
     * 권한 android.car.permission.CAR_EXTERIOR_ENVIRONMENT. 지원하지 않거나 권한이 없으면 실패 → 홈 칩을 숨긴다.
     */
    override suspend fun getOutsideTemperature(): VehicleResult<Float> {
        val manager = propertyManager ?: return VehicleResult.Failure(FailureReason.CONNECTION)
        return runCatching { manager.getProperty<Float>(VehiclePropertyIds.ENV_OUTSIDE_TEMPERATURE, 0).value }
            .fold(
                onSuccess = { value -> value?.let { VehicleResult.Success(it) } ?: VehicleResult.Failure(FailureReason.UNKNOWN, "값 없음") },
                onFailure = { e ->
                    Log.w(TAG, "바깥 온도 조회 실패", e)
                    val reason = if (e is SecurityException) FailureReason.PERMISSION else FailureReason.NOT_SUPPORTED
                    VehicleResult.Failure(reason, e.message)
                },
            )
    }

    override suspend fun getCabinTemperature(): VehicleResult<Float> = awaitCallback<Float?> { ok, fail ->
        hvac.getHvacTemperatureCurrent(DRIVER_AREA, TemperatureUnit.CELSIUS, ok, fail)
    }.requireValue()

    override suspend fun setTargetTemperature(celsius: Float): VehicleResult<Unit> = awaitCallback { ok, fail ->
        hvac.setHvacTemperature(DRIVER_AREA, celsius, TemperatureUnit.CELSIUS, { _, _ -> ok(Unit) }, fail)
    }

    /** 공조 전원: HVAC.getHvacPowerState / setHvacPower (sdk-src Vehicle-2.3.2 HVAC.kt). 영역은 capability가 알려 준 첫 영역 */
    override suspend fun getHvacPower(): VehicleResult<Boolean> {
        val area = requireHvacPowerArea() ?: return VehicleResult.Failure(FailureReason.NOT_SUPPORTED)
        return awaitCallback<Boolean?> { ok, fail -> hvac.getHvacPowerState(area, ok, fail) }.requireValue()
    }

    override suspend fun setHvacPower(on: Boolean): VehicleResult<Unit> {
        val area = requireHvacPowerArea() ?: return VehicleResult.Failure(FailureReason.NOT_SUPPORTED)
        return awaitCallback { ok, fail -> hvac.setHvacPower(area, on, { _, _ -> ok(Unit) }, fail) }
    }

    private var hvacPowerArea: SeatArea? = null

    private suspend fun requireHvacPowerArea(): SeatArea? {
        hvacPowerArea?.let { return it }
        return awaitCallback<SeatArea?> { ok, fail ->
            hvac.checkHvacPowerCapabilities(
                onComplete = { config, areas -> ok(areas.firstOrNull()?.takeIf { config.accessType.writable() }) },
                onFailed = fail,
            )
        }.valueOrNull()?.also { hvacPowerArea = it }
    }

    override suspend fun getAmbientLight(): VehicleResult<AmbientLight> {
        val area = requireAmbientArea() ?: return VehicleResult.Failure(FailureReason.NOT_SUPPORTED)
        val switch = awaitCallback<LightSwitch?> { ok, fail -> light.getAmbientLightSwitch(area, ok, fail) }
            .requireValue().onFailure { return it }
        val brightness = awaitCallback<Int?> { ok, fail -> light.getAmbientLightBrightness(area, ok, fail) }
            .requireValue().onFailure { return it }
        val color = awaitCallback<Int?> { ok, fail -> light.getAmbientLightBrightnessColor(area, ok, fail) }
            .requireValue().onFailure { return it }
        Log.d(TAG, "앰비언트 조회: switch=$switch brightness=$brightness color=${Integer.toHexString(color)}")
        return VehicleResult.Success(AmbientLight(on = switch == LightSwitch.ON, brightness = brightness, colorRgb = color))
    }

    /**
     * 켤 때는 스위치 → 밝기 → 색, 끌 때는 밝기 → 색 → 스위치 순서로 보낸다.
     * 끌 때도 밝기·색을 되돌리는 이유: 설정 복구에서 "꺼짐"으로 되돌릴 때 스위치만 끄면 밤·아침 조명의 밝기·색이 남는다.
     * 에뮬레이터에서는 SDK의 스위치 값과 Virtual Console의 Mode가 서로 반영되지 않아 (2026-11-13 확인, 이슈 #17)
     * 스위치만 보내면 화면상 조명이 그대로 남는다.
     */
    override suspend fun setAmbientLight(light: AmbientLight): VehicleResult<Unit> {
        val area = requireAmbientArea() ?: return VehicleResult.Failure(FailureReason.NOT_SUPPORTED)
        val switch = if (light.on) LightSwitch.ON else LightSwitch.OFF
        if (light.on) {
            awaitCallback { ok, fail -> this.light.setAmbientLightSwitch(area, switch, { _, _ -> ok(Unit) }, fail) }
                .onFailure { return it }
        }
        awaitCallback { ok, fail -> this.light.setAmbientLightBrightness(area, light.brightness, { _, _ -> ok(Unit) }, fail) }
            .onFailure { return it }
        if (cachedCapabilities?.ambientColorSupported == true) {
            awaitCallback { ok, fail -> this.light.setAmbientLightBrightnessColor(area, light.colorRgb, { _, _ -> ok(Unit) }, fail) }
                .onFailure { return it }
        }
        if (!light.on) {
            awaitCallback { ok, fail -> this.light.setAmbientLightSwitch(area, switch, { _, _ -> ok(Unit) }, fail) }
                .onFailure { return it }
        }
        return VehicleResult.Success(Unit)
    }

    private suspend fun requireAmbientArea(): SeatArea? {
        if (ambientArea == null) capabilities()
        return ambientArea
    }

    /**
     * SDK의 onComplete/onFailed 콜백을 suspend 함수로 바꾼다.
     * 서비스가 응답하지 않으면 [TIMEOUT_MS] 뒤 CONNECTION 실패로 처리한다.
     */
    private suspend fun <T> awaitCallback(
        call: (ok: (T) -> Unit, fail: (Exception) -> Unit) -> Unit,
    ): VehicleResult<T> = withTimeoutOrNull(TIMEOUT_MS) {
        suspendCancellableCoroutine { continuation ->
            call(
                { value -> if (continuation.isActive) continuation.resume(VehicleResult.Success(value)) },
                { error ->
                    Log.w(TAG, "차량 호출 실패", error)
                    if (continuation.isActive) {
                        continuation.resume(VehicleResult.Failure(PleosMapping.failureReasonOf(error), error.message))
                    }
                },
            )
        }
    } ?: VehicleResult.Failure(FailureReason.CONNECTION, "차량 응답 시간 초과")

    private fun <T> VehicleResult<T?>.requireValue(): VehicleResult<T> = when (this) {
        is VehicleResult.Success -> value?.let { VehicleResult.Success(it) }
            ?: VehicleResult.Failure(FailureReason.UNKNOWN, "값 없음")
        is VehicleResult.Failure -> this
    }

    private fun <T> VehicleResult<T>.valueOrNull(): T? = (this as? VehicleResult.Success)?.value

    private inline fun <T> VehicleResult<T>.onFailure(block: (VehicleResult.Failure) -> Nothing): T = when (this) {
        is VehicleResult.Success -> value
        is VehicleResult.Failure -> block(this)
    }

    private fun AccessType.writable() = this == AccessType.READ_WRITE || this == AccessType.WRITE

    companion object {
        private const val TAG = "PleosVehicleGateway"
        private const val TIMEOUT_MS = 5_000L
        private const val VEHICLE_SERVICE_PACKAGE = "ai.pleos.playground.service.vehicle"
        private val DRIVER_AREA = SeatArea(SeatValue.ROW_1_LEFT)

        /** Pleos 차량 서비스가 설치된 기기(Pleos 에뮬레이터·실차)인지 확인한다. */
        fun isAvailable(context: Context): Boolean = try {
            context.packageManager.getPackageInfo(VEHICLE_SERVICE_PACKAGE, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }
}
