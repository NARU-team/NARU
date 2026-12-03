package ai.naru.app.camping.record

import ai.naru.app.camping.CampingStage
import ai.naru.app.camping.EndReason
import ai.naru.app.camping.arrival.ArrivalGrade
import ai.naru.app.camping.arrival.CampingPermission
import ai.naru.app.camping.arrival.MorningWeather
import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.camping.arrival.Sky
import ai.naru.app.camping.bedtime.BedtimeSettings
import ai.naru.app.camping.bedtime.TempFeedback
import ai.naru.app.camping.bedtime.VehicleBackup
import ai.naru.app.camping.bedtime.WakeBasis
import ai.naru.app.location.LatLng
import ai.naru.app.vehicle.AmbientLight
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 진행 중인 차박 세션 (밤·아침, 이슈 #103). 앱이 꺼졌다 켜지면 이 값으로 단계를 이어 가고,
 * [backup]으로 원래 차량 설정을 되돌린다. 차량 설정을 바꾸기 전인 도착·취침 준비 단계는 저장하지 않는다.
 *
 * @property restoreStarted 아침에 설정 복구를 이미 시작했는지 (켜졌을 때 알람을 다시 울리지 않고 복구만 마친다)
 */
data class ActiveCampingSession(
    val stage: CampingStage,
    val siteId: String,
    val siteName: String,
    val placeType: PlaceType,
    val permission: CampingPermission,
    val location: LatLng?,
    val grade: ArrivalGrade?,
    val minTempC: Float?,
    val sunrise: LocalTime?,
    val morningWeather: MorningWeather?,
    val settings: BedtimeSettings,
    val vehicleTempRange: ClosedFloatingPointRange<Float>?,
    val forecastLowPercent: Int?,
    val forecastHighPercent: Int?,
    val nightStartedAt: LocalDateTime,
    val wakeDateTime: LocalDateTime,
    val nightStartBattery: Int?,
    val soundOn: Boolean,
    val themeOn: Boolean,
    val lightOn: Boolean,
    val themeEndsAt: LocalDateTime?,
    val nightEndedAt: LocalDateTime?,
    val nightEndBattery: Int?,
    val morningReason: EndReason?,
    val feedback: TempFeedback?,
    val restoreStarted: Boolean,
    val backup: VehicleBackup?,
)

/** 진행 중 세션 저장소. 실패해도 세션은 계속하므로 예외를 밖으로 던지지 않는다. */
interface ActiveCampingSessionStore {
    suspend fun load(): ActiveCampingSession?
    suspend fun save(session: ActiveCampingSession)
    suspend fun clear()
}

/** 테스트·미리보기용 */
class InMemoryActiveCampingSessionStore(var session: ActiveCampingSession? = null) : ActiveCampingSessionStore {
    override suspend fun load(): ActiveCampingSession? = session
    override suspend fun save(session: ActiveCampingSession) {
        this.session = session
    }
    override suspend fun clear() {
        session = null
    }
}

class RoomActiveCampingSessionStore(
    private val dao: CampingDao,
    private val warn: (String, Throwable) -> Unit = { message, e -> Log.w(TAG, message, e) },
) : ActiveCampingSessionStore {

    override suspend fun load(): ActiveCampingSession? = withContext(Dispatchers.IO) {
        try {
            dao.getActiveSession()?.toSession()
        } catch (e: Exception) {
            warn("진행 중 차박 세션을 읽지 못함", e)
            null
        }
    }

    override suspend fun save(session: ActiveCampingSession) {
        withContext(Dispatchers.IO) {
            try {
                dao.saveActiveSession(session.toEntity(System.currentTimeMillis()))
            } catch (e: Exception) {
                warn("진행 중 차박 세션을 저장하지 못함", e)
            }
        }
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) {
            try {
                dao.deleteActiveSession()
            } catch (e: Exception) {
                warn("진행 중 차박 세션을 지우지 못함", e)
            }
        }
    }

    private companion object {
        const val TAG = "ActiveCampingSession"
    }
}

internal fun ActiveCampingSession.toEntity(savedAt: Long) = ActiveCampingSessionEntity().also {
    it.stage = stage.name
    it.siteId = siteId
    it.siteName = siteName
    it.placeType = placeType.name
    it.permission = permission.name
    it.latitude = location?.lat
    it.longitude = location?.lon
    it.grade = grade?.name
    it.minTempC = minTempC
    it.sunrise = sunrise?.toString()
    it.morningTempC = morningWeather?.tempC
    it.morningSky = morningWeather?.sky?.name
    it.morningDayMaxC = morningWeather?.dayMaxTempC
    it.morningWindMs = morningWeather?.windMs
    it.targetTempC = settings.targetTempC
    it.wakeAt = settings.wakeAt.toString()
    it.wakeBasis = settings.wakeBasis.name
    it.theme = settings.theme.name
    it.themeMinutes = settings.themeMinutes
    it.vehicleTempMin = vehicleTempRange?.start
    it.vehicleTempMax = vehicleTempRange?.endInclusive
    it.forecastLowPercent = forecastLowPercent
    it.forecastHighPercent = forecastHighPercent
    it.nightStartedAt = nightStartedAt.toEpochMillis()
    it.wakeDateTime = wakeDateTime.toEpochMillis()
    it.nightStartBattery = nightStartBattery
    it.soundOn = soundOn
    it.themeOn = themeOn
    it.lightOn = lightOn
    it.themeEndsAt = themeEndsAt?.toEpochMillis()
    it.nightEndedAt = nightEndedAt?.toEpochMillis()
    it.nightEndBattery = nightEndBattery
    it.morningReason = morningReason?.name
    it.feedback = feedback?.name
    it.restoreStarted = restoreStarted
    it.backupTargetTempC = backup?.targetTempC
    it.backupHvacPowerOn = backup?.hvacPowerOn
    it.backupAmbientOn = backup?.ambient?.on
    it.backupAmbientBrightness = backup?.ambient?.brightness
    it.backupAmbientColor = backup?.ambient?.colorRgb
    it.savedAt = savedAt
}

/** 모르는 이름(enum)·시각 형식이면 null (이어 가지 않는다) */
internal fun ActiveCampingSessionEntity.toSession(): ActiveCampingSession? = try {
    val lat = latitude
    val lon = longitude
    val tempMin = vehicleTempMin
    val tempMax = vehicleTempMax
    val ambientOn = backupAmbientOn
    val ambientBrightness = backupAmbientBrightness
    val ambientColor = backupAmbientColor
    val morningTemp = morningTempC
    val sky = morningSky
    ActiveCampingSession(
        stage = CampingStage.valueOf(stage),
        siteId = siteId,
        siteName = siteName,
        placeType = PlaceType.valueOf(placeType),
        permission = CampingPermission.valueOf(permission),
        location = if (lat != null && lon != null) LatLng(lat, lon) else null,
        grade = grade?.let { ArrivalGrade.valueOf(it) },
        minTempC = minTempC,
        sunrise = sunrise?.let { LocalTime.parse(it) },
        morningWeather = if (morningTemp != null && sky != null) MorningWeather(morningTemp, Sky.valueOf(sky), morningDayMaxC, morningWindMs) else null,
        settings = BedtimeSettings(
            targetTempC = targetTempC,
            wakeAt = LocalTime.parse(wakeAt),
            wakeBasis = WakeBasis.valueOf(wakeBasis),
            theme = PlaceType.valueOf(theme),
            themeMinutes = themeMinutes,
        ),
        vehicleTempRange = if (tempMin != null && tempMax != null) tempMin..tempMax else null,
        forecastLowPercent = forecastLowPercent,
        forecastHighPercent = forecastHighPercent,
        nightStartedAt = nightStartedAt.toLocalDateTime(),
        wakeDateTime = wakeDateTime.toLocalDateTime(),
        nightStartBattery = nightStartBattery,
        soundOn = soundOn,
        themeOn = themeOn,
        lightOn = lightOn,
        themeEndsAt = themeEndsAt?.toLocalDateTime(),
        nightEndedAt = nightEndedAt?.toLocalDateTime(),
        nightEndBattery = nightEndBattery,
        morningReason = morningReason?.let { EndReason.valueOf(it) },
        feedback = feedback?.let { TempFeedback.valueOf(it) },
        restoreStarted = restoreStarted,
        backup = VehicleBackup(
            targetTempC = backupTargetTempC,
            ambient = if (ambientOn != null && ambientBrightness != null && ambientColor != null) AmbientLight(ambientOn, ambientBrightness, ambientColor) else null,
            hvacPowerOn = backupHvacPowerOn,
        ),
    )
} catch (e: RuntimeException) {
    null
}
