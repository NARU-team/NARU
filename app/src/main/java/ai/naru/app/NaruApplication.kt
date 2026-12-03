package ai.naru.app

import ai.naru.app.camping.arrival.DemoSiteRepository
import ai.naru.app.camping.arrival.ServerSiteRepository
import ai.naru.app.camping.arrival.SiteRepository
import ai.naru.app.camping.morning.AndroidMorningAlarm
import ai.naru.app.camping.intent.DisabledIntent
import ai.naru.app.camping.intent.IntentRepository
import ai.naru.app.camping.intent.PleosSpeechInput
import ai.naru.app.camping.intent.SpeechInput
import ai.naru.app.camping.morning.MorningAlarm
import ai.naru.app.location.FixedLocationGateway
import ai.naru.app.location.LocationGateway
import ai.naru.app.location.PleosLocationGateway
import ai.naru.app.camping.narration.NarrationRepository
import ai.naru.app.camping.narration.PleosVoiceGuide
import ai.naru.app.camping.narration.TemplateOnlyNarration
import ai.naru.app.camping.narration.VoiceGuide
import ai.naru.app.camping.night.AndroidNightSound
import ai.naru.app.camping.record.ActiveCampingSessionStore
import ai.naru.app.camping.record.RoomActiveCampingSessionStore
import ai.naru.app.camping.record.RoomSessionRecordStore
import ai.naru.app.comma.RestApplicationServices
import ai.naru.app.camping.record.SessionRecordStore
import java.io.File
import ai.naru.app.camping.night.NightSound
import ai.naru.app.comma.AaosCommaChargingSource
import ai.naru.app.comma.CommaChargingSource
import ai.naru.app.comma.GatewayCommaVehicleRepository
import ai.naru.app.comma.VehicleRepository
import ai.naru.app.session.SessionOwnershipManager
import ai.naru.app.vehicle.FakeVehicleGateway
import ai.naru.app.vehicle.PleosVehicleGateway
import ai.naru.app.vehicle.ReadOnlyCarPropertyManagerProvider
import ai.naru.app.vehicle.UserFeatureVehicleGateway
import ai.naru.app.vehicle.UserFeatures
import ai.naru.app.vehicle.VehicleGateway
import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 앱 전체에서 하나만 있어야 하는 객체를 들고 있는 곳.
 *
 * 차량 게이트웨이는 화면마다 새로 만들면 안 된다. 기어·배터리 상태가 화면마다 달라지기 때문이다.
 */
class NaruApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val sessionOwnership = SessionOwnershipManager()

    /**
     * Pleos 차량 서비스가 있으면(Pleos 에뮬레이터·실차) 실제 차량, 없으면(일반 에뮬레이터·기기) Fake를 쓴다.
     */
    /** 감싸기 전 차량 연결. 디버그 패널(Fake 조작)과 AAOS 직접 읽기에만 쓴다 */
    val rawVehicleGateway: VehicleGateway by lazy {
        if (PleosVehicleGateway.isAvailable(this)) PleosVehicleGateway(this) else FakeVehicleGateway()
    }

    /** 처음 시작하기에서 사용자가 끈 기능(온도·조명)은 "미지원"처럼 보이게 감싼다 (이슈 #81). 차박·쉼표 모두 이걸 쓴다 */
    val vehicleGateway: VehicleGateway by lazy { UserFeatureVehicleGateway(rawVehicleGateway) { userFeatures } }

    /** 쉼표 모드가 차박 모드와 같은 실제/Fake 차량 연결을 사용하도록 하는 어댑터. */
    val commaVehicleRepository: VehicleRepository by lazy {
        GatewayCommaVehicleRepository(vehicleGateway, applicationScope)
    }

    /** 기존 AAOS 연결을 소유하지 않고 쉼표 충전 상태를 읽기만 한다. */
    val commaChargingSource: CommaChargingSource by lazy {
        AaosCommaChargingSource(
            manager = (rawVehicleGateway as? ReadOnlyCarPropertyManagerProvider)
                ?.readOnlyCarPropertyManager,
            applicationScope = applicationScope,
        )
    }

    /** 서버 주소(local.properties의 naru.serverUrl)가 있으면 중계 서버, 없으면 내장 샘플 데이터. */
    val siteRepository: SiteRepository by lazy {
        if (BuildConfig.SERVER_URL.isNotBlank()) ServerSiteRepository(BuildConfig.SERVER_URL) else DemoSiteRepository()
    }

    /** 다른 곳 찾기 지도 (이슈 #72). 서버가 없으면 지도 없이 카드만 */
    val staticMapLoader: ai.naru.app.camping.arrival.StaticMapLoader by lazy {
        ai.naru.app.camping.arrival.StaticMapLoader(BuildConfig.SERVER_URL)
    }

    /** 목적지를 Pleos 내비에 넘긴다 (이슈 #72) */
    val routeLauncher: ai.naru.app.navi.RouteLauncher by lazy { ai.naru.app.navi.PleosRouteLauncher(this) }

    val nightSound: NightSound by lazy { AndroidNightSound(this) }

    val morningAlarm: MorningAlarm by lazy { AndroidMorningAlarm(this) }

    /** 안내 멘트는 준비된 문장만 쓴다 (OpenAI 제거, 이슈 #79) */
    val narrationRepository: NarrationRepository = TemplateOnlyNarration

    val voiceGuide: VoiceGuide by lazy { PleosVoiceGuide(this) }

    /** 앱 안 발화 해석은 쓰지 않는다. 말 해석은 Gleo가 하고 앱은 제안만 받는다 (이슈 #79) */
    val intentRepository: IntentRepository = DisabledIntent


    /**
     * 차량 위치 (Pleos FusedLocation, 이슈 #44).
     * 디버그 빌드는 시연 위치(몽산포)로 고정한다 (이슈 #88). `-PdemoLocation=false`면 실제 위치, 릴리스는 항상 실제 위치
     */
    val locationGateway: LocationGateway by lazy {
        val real = PleosLocationGateway(this)
        if (BuildConfig.DEMO_LOCATION) FixedLocationGateway(real, FixedLocationGateway.MONGSANPO) else real
    }

    /** 처음 시작하기(권한 동의)를 봤는지. 앱 설정 저장소에 둔다 */
    var onboardingDone: Boolean
        get() = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_ONBOARDING, false)
        set(value) = getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ONBOARDING, value).apply()

    /** 처음 시작하기 토글 (온도·실내 조명·배터리 알림). 처음엔 모두 켜짐 */
    var userFeatures: UserFeatures
        get() = getSharedPreferences(PREFS, MODE_PRIVATE).run {
            UserFeatures(
                temperature = getBoolean(KEY_FEATURE_TEMPERATURE, true),
                light = getBoolean(KEY_FEATURE_LIGHT, true),
                batteryAlert = getBoolean(KEY_FEATURE_BATTERY_ALERT, true),
            )
        }
        set(value) = getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_FEATURE_TEMPERATURE, value.temperature)
            .putBoolean(KEY_FEATURE_LIGHT, value.light)
            .putBoolean(KEY_FEATURE_BATTERY_ALERT, value.batteryAlert)
            .apply()

    private companion object {
        const val PREFS = "naru_prefs"
        const val KEY_ONBOARDING = "onboarding_done"
        const val KEY_FEATURE_TEMPERATURE = "feature_temperature"
        const val KEY_FEATURE_LIGHT = "feature_light"
        const val KEY_FEATURE_BATTERY_ALERT = "feature_battery_alert"
    }

    /**
     * 차박 기록. 쉼표 모드와 같은 Room DB(comma-rest.db)의 camping_records (이슈 #103).
     * 예전 JSON 파일(session_records.json)이 있으면 처음 읽을 때 옮기고 지운다
     */
    val recordStore: SessionRecordStore by lazy {
        RoomSessionRecordStore(RestApplicationServices.campingDao(this), legacyFile = File(filesDir, "session_records.json"))
    }

    /** 진행 중(밤·아침) 차박 세션. 앱이 꺼졌다 켜지면 이어 간다 (이슈 #103) */
    val activeCampingSessionStore: ActiveCampingSessionStore by lazy {
        RoomActiveCampingSessionStore(RestApplicationServices.campingDao(this))
    }
}
