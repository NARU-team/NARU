package ai.naru.app.vehicle

/**
 * 처음 시작하기(권한 동의) 화면에서 사용자가 켜고 끈 기능 (피그마 v3, 이슈 #81).
 * 위치는 안드로이드 런타임 권한이 따로 있어 여기 두지 않는다.
 */
data class UserFeatures(
    /** 쉬는 동안 실내 온도를 맞추고 끝나면 되돌린다 */
    val temperature: Boolean = true,
    /** 테마에 맞는 조명을 켜고 끝나면 되돌린다 */
    val light: Boolean = true,
    /** 배터리가 하한에 닿으면 알린다. 끄면 하한 경고도 하지 않는다 (유저 결정, AGENTS.md 예외로 기록) */
    val batteryAlert: Boolean = true,
)

/**
 * 사용자가 끈 기능을 "차량 미지원"처럼 보이게 하는 게이트웨이 (데코레이터).
 *
 * 세션 코드는 이미 [VehicleCapabilities]가 null이면 그 제어를 건너뛰고 계속 진행한다.
 * 그래서 끈 기능도 같은 길로 보내면 차박·쉼표 세션 코드를 고치지 않아도 된다.
 * 읽기(실내·바깥 온도, 배터리 잔량, 기어)는 기록·안내에 쓰이므로 그대로 둔다.
 *
 * @param features 매번 최신 설정을 읽도록 함수로 받는다 (차박 중간에 설정이 바뀌어도 다음 제어부터 반영)
 */
class UserFeatureVehicleGateway(
    private val delegate: VehicleGateway,
    private val features: () -> UserFeatures,
) : VehicleGateway by delegate {

    override suspend fun capabilities(): VehicleCapabilities {
        val real = delegate.capabilities()
        val f = features()
        return real.copy(
            targetTemperatureRange = if (f.temperature) real.targetTemperatureRange else null,
            ambientBrightnessRange = if (f.light) real.ambientBrightnessRange else null,
            ambientColorSupported = f.light && real.ambientColorSupported,
        )
    }

    override suspend fun getTargetTemperature(): VehicleResult<Float> =
        if (features().temperature) delegate.getTargetTemperature() else turnedOff()

    override suspend fun setTargetTemperature(celsius: Float): VehicleResult<Unit> =
        if (features().temperature) delegate.setTargetTemperature(celsius) else turnedOff()

    override suspend fun getHvacPower(): VehicleResult<Boolean> =
        if (features().temperature) delegate.getHvacPower() else turnedOff()

    override suspend fun setHvacPower(on: Boolean): VehicleResult<Unit> =
        if (features().temperature) delegate.setHvacPower(on) else turnedOff()

    override suspend fun getAmbientLight(): VehicleResult<AmbientLight> =
        if (features().light) delegate.getAmbientLight() else turnedOff()

    override suspend fun setAmbientLight(light: AmbientLight): VehicleResult<Unit> =
        if (features().light) delegate.setAmbientLight(light) else turnedOff()

    private fun turnedOff() = VehicleResult.Failure(FailureReason.NOT_SUPPORTED, "사용자가 처음 시작하기에서 끈 기능")
}
