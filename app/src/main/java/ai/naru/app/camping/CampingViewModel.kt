package ai.naru.app.camping

import ai.naru.app.camping.night.NightThresholds
import ai.naru.app.camping.arrival.ArrivalAssessment
import ai.naru.app.camping.arrival.ArrivalGrade
import ai.naru.app.camping.arrival.ArrivalRules
import ai.naru.app.camping.arrival.Site
import ai.naru.app.camping.arrival.SiteConditions
import ai.naru.app.camping.arrival.NightWeather
import ai.naru.app.camping.arrival.Precipitation
import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.camping.arrival.SiteRepository
import ai.naru.app.camping.bedtime.BedtimeRules
import ai.naru.app.camping.bedtime.BedtimeTexts
import ai.naru.app.camping.bedtime.BedtimeSettings
import ai.naru.app.camping.bedtime.NightPreparer
import ai.naru.app.camping.bedtime.ControlResult
import ai.naru.app.camping.bedtime.TemperatureRecommendation
import ai.naru.app.camping.bedtime.VehicleBackup
import ai.naru.app.camping.bedtime.WakeBasis
import ai.naru.app.camping.morning.MorningAlarm
import ai.naru.app.camping.morning.MorningBriefing
import ai.naru.app.camping.morning.MorningLightApplier
import ai.naru.app.camping.morning.MorningRules
import ai.naru.app.camping.morning.RestoreReport
import ai.naru.app.camping.morning.SettingsRestorer
import ai.naru.app.camping.intent.DisabledIntent
import ai.naru.app.camping.intent.GleoCampingProposals
import ai.naru.app.camping.intent.IntentContext
import ai.naru.app.camping.intent.IntentProposal
import ai.naru.app.camping.intent.IntentRepository
import ai.naru.app.camping.intent.IntentRules
import ai.naru.app.camping.intent.ProposedChange
import ai.naru.app.camping.intent.SpeechEvent
import ai.naru.app.camping.intent.SpeechInput
import ai.naru.app.camping.intent.Turn
import ai.naru.app.camping.intent.TurnRole
import ai.naru.app.camping.narration.NarrationMoment
import ai.naru.app.camping.narration.NarrationRepository
import ai.naru.app.camping.narration.NarrationRequest
import ai.naru.app.camping.narration.NarrationScripts
import ai.naru.app.camping.narration.VoiceGuide
import ai.naru.app.camping.night.NightRules
import ai.naru.app.camping.night.NightTemps
import ai.naru.app.camping.night.TempSample
import ai.naru.app.camping.bedtime.FeedbackHint
import ai.naru.app.camping.bedtime.FeedbackRules
import ai.naru.app.camping.bedtime.TempFeedback
import ai.naru.app.camping.record.ActiveCampingSession
import ai.naru.app.camping.record.ActiveCampingSessionStore
import ai.naru.app.camping.record.BatteryForecast
import ai.naru.app.camping.record.InMemoryActiveCampingSessionStore
import ai.naru.app.camping.record.InMemorySessionRecordStore
import ai.naru.app.camping.record.MorningForecast
import ai.naru.app.camping.record.SampleRecords
import ai.naru.app.camping.record.SessionRecord
import ai.naru.app.camping.record.SessionRecordStore
import java.util.UUID
import ai.naru.app.camping.night.NightSound
import ai.naru.app.camping.night.ThemeLightApplier
import ai.naru.app.camping.night.ThemeTimer
import java.time.LocalDateTime
import java.time.LocalTime
import ai.naru.app.session.SessionOwner
import ai.naru.app.session.SessionOwnershipManager
import ai.naru.app.vehicle.ControlTarget
import ai.naru.app.vehicle.ControlVerifier
import ai.naru.app.vehicle.ControlVerify
import ai.naru.app.vehicle.Gear
import ai.naru.app.vehicle.VehicleGateway
import ai.naru.app.vehicle.VehicleResult
import android.util.Log
import ai.naru.app.camping.arrival.CampingPermission
import ai.naru.app.camping.arrival.NearbyPlace
import ai.naru.app.camping.arrival.Alternatives
import ai.naru.app.camping.arrival.AlternativesState
import ai.naru.app.navi.NoRouteLauncher
import ai.naru.app.navi.RouteDestination
import ai.naru.app.navi.RouteLauncher
import ai.naru.app.location.LatLng
import ai.naru.app.location.FakeLocationGateway
import ai.naru.app.location.LocationGateway
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 실패를 알릴 차량 제어 (피그마 v2 예외 "차량 제어 실패") */
enum class ControlKind { TEMPERATURE, LIGHT }

/** 차박 화면이 그릴 내용 전부. 화면은 이 값만 보고 그린다. */
data class CampingUiState(
    val stage: CampingStage = CampingStage.IDLE,
    /** 시작을 눌렀지만 P가 아니라 기다리는 중. P가 되면 바로 이어서 시작한다 (피그마 v2 예외 "주차(P) 상태가 아닐 때") */
    val waitingForPark: Boolean = false,
    /** 밤·아침에 주행을 시작해 차박을 끝냈다. P가 될 때까지 안내 화면을 보여 준다 (피그마 v2 예외 "주행 시작 시 자동 종료") */
    val drivingEnded: Boolean = false,
    /** 밤: 배터리 하한 경고 팝업을 보여 주는 중 */
    val batteryWarning: Boolean = false,
    /** 밤: 이번 밤에 하한 경고를 이미 했는지 (한 번만 알린다) */
    val batteryWarned: Boolean = false,
    /** 밤: 실패를 알릴 차량 제어. 비어 있으면 팝업 없음 */
    val controlAlert: Set<ControlKind> = emptySet(),
    /** 밤: 실패한 제어를 이미 한 번 다시 시도했는지 (자동 반복 제한, 기획서) */
    val controlRetried: Boolean = false,
    val gear: Gear = Gear.UNKNOWN,
    val batteryPercent: Int? = null,
    /** 홈 화면 칩: 실내·바깥 온도. 모르면 null (칩 숨김) */
    val cabinTempC: Float? = null,
    val outsideTempC: Float? = null,
    /** 마지막으로 아침으로 넘어가거나 세션이 끝난 이유 */
    val lastEndReason: EndReason? = null,
    /** 사용자에게 보여줄 안내 (예: P가 아니라 시작 불가) */
    val message: String? = null,
    /** 도착 단계: 고른 장소의 오늘 밤 정보를 불러오는 중 */
    val loadingSite: Site? = null,
    /** 도착 단계: 차량 위치로 장소를 찾는 중 (이슈 #44) */
    val locating: Boolean = false,
    /** 도착 단계: 시연 지역이 아닌 현재 위치의 오늘 밤 정보. 장소 유형을 고르면 판정한다 */
    val hereConditions: SiteConditions? = null,
    /** 도착 단계: [hereConditions]를 조회한 차량 위치 (기록의 장소 좌표, 이슈 #103) */
    val hereLocation: LatLng? = null,
    /** 도착 단계: 현재 위치 근처의 실제 야영장 (이슈 #46). 비어 있으면 장소 유형만 묻는다 */
    val nearbyPlaces: List<NearbyPlace> = emptyList(),
    /** 도착 단계: 고른 근처 야영장의 오늘 밤 정보를 불러오는 중 */
    val loadingPlace: NearbyPlace? = null,
    /** 도착 단계: 고른 장소와 그 판정 결과 */
    val arrival: ArrivalState? = null,
    /** 도착 단계: "다른 곳 찾기" 화면 (이슈 #72). null이면 판정 결과 화면 */
    val alternatives: AlternativesState? = null,
    /** 개발용: 실제 날씨와 상관없이 밤 바람 14m/s로 판정 (시연에서 다른 곳 찾기를 보여 주기 위함, 이슈 #72) */
    val forceStrongWind: Boolean = false,
    /** 취침 준비 단계: 오늘 밤 설정 */
    val bedtime: BedtimeState? = null,
    /** 세션 시작 전 원래 차량 설정. 기상 단계에서 복구에 쓴다. */
    val backup: VehicleBackup? = null,
    /** 설정 온도 적용 결과. 밤 화면에서 안내한다. */
    val temperatureApply: ControlResult? = null,
    /** 밤 단계: 테마 조명 적용 결과 */
    val lightApply: ControlResult? = null,
    /** 밤 단계: 사용자가 테마 소리를 켜 두었는지 */
    val soundOn: Boolean = true,
    /** 밤 단계: 실제로 소리가 나고 있는지 (오디오 포커스를 못 받으면 false) */
    val soundPlaying: Boolean = false,
    /** 밤 단계: 테마(소리·조명·밤 화면)가 켜져 있는지. 종료 시각이 되거나 [테마 끄기]를 누르면 false */
    val themeOn: Boolean = true,
    /** 밤 단계: 테마 조명을 켜 두었는지 (밤 화면 [조명] 칩) */
    val lightOn: Boolean = true,
    /** 밤 단계: 테마가 꺼질 시각 (피그마 v2 갱신 "N분 뒤 꺼져요") */
    val themeEndsAt: LocalDateTime? = null,
    /** 밤 단계: 아침으로 넘어갈 일시 */
    val wakeDateTime: LocalDateTime? = null,
    /** 밤을 시작할 때의 배터리 잔량. 아침 브리핑에서 밤사이 사용량을 구한다. */
    val nightStartBattery: Int? = null,
    /** 기상 단계 상태. 새 세션을 시작하면 지운다. */
    val morning: MorningState? = null,
    /** 차량 설정 복구 중인지 (아침 "일어났어요" 또는 기어 이탈) */
    val restoring: Boolean = false,
    /** 차량 설정 복구 결과. 세션이 끝난 뒤에도 남겨 두고(대기 화면 안내), 새 세션을 시작하면 지운다. */
    val restore: RestoreReport? = null,
    /** 가장 최근 멘트 (도착·잠들기 전·기상) */
    val narration: NarrationState? = null,
    /** 음성 안내 켜기/끄기 */
    val voiceOn: Boolean = true,
    /** 지난 차박 기록 (오래된 순) */
    val records: List<SessionRecord> = emptyList(),
    /** 이번 밤을 시작한 시각 */
    val nightStartedAt: LocalDateTime? = null,
    /** 이번 밤이 끝난 시각과 그때 배터리 (아침으로 넘어가거나 밤에서 끝날 때) */
    val nightEndedAt: LocalDateTime? = null,
    val nightEndBattery: Int? = null,
    /** 밤이 끝난 이유 (기상 시각·배터리 하한·기어 이탈). 기록에 남긴다 */
    val morningReason: EndReason? = null,
    /** 발화 해석 (취침 준비·밤 단계) */
    val assistant: AssistantState = AssistantState(),
    /** 취침 준비 단계 안의 화면 */
    val bedtimeStep: BedtimeStep = BedtimeStep.SETTINGS,
    /** 밤사이 실내·바깥 온도 기록 (10분 간격, 아침 브리핑 그래프) */
    val nightTemps: List<TempSample> = emptyList(),
    /** 아침 브리핑에서 고른 온도 느낌 (기록에 저장, 다음 추천에 반영) */
    val feedback: TempFeedback? = null,
)

/**
 * 발화 해석 대화.
 * @property turns 같은 단계 안의 대화 (멀티턴). 단계가 바뀌면 지운다
 * @property pending 승인을 기다리는 변경. [바꾸기]를 눌러야 규칙 코드로 실행된다
 */
data class AssistantState(
    val available: Boolean = false,
    val turns: List<Turn> = emptyList(),
    val pending: List<ProposedChange> = emptyList(),
    val busy: Boolean = false,
    val listening: Boolean = false,
    /** 음성 인식 중간 결과 */
    val partial: String? = null,
    /** 이해하지 못했거나 음성 입력을 쓸 수 없을 때 안내 */
    val notice: String? = null,
)

/** 멘트 하나. AI 멘트를 기다리는 동안에는 준비된 문장을 먼저 보여준다. */
data class NarrationState(
    val moment: NarrationMoment,
    val text: String,
    /** AI가 만든 문장인지 (false면 준비된 문장) */
    val fromAi: Boolean,
    /** AI 멘트를 기다리는 중 */
    val pending: Boolean,
)

data class MorningState(
    /** 알람이 울리는 중인지 */
    val alarmRinging: Boolean = false,
    /** 알람을 울리지 못했는지 (포커스·알람음 없음). 화면 안내용 */
    val alarmUnavailable: Boolean = false,
    /** 아침 조명 결과. 적용 전이면 null */
    val lightApply: ControlResult? = null,
    /** 아침 브리핑. 만들기 전이면 null */
    val briefing: MorningBriefing? = null,
)

data class BedtimeState(
    val settings: BedtimeSettings,
    val recommendation: TemperatureRecommendation,
    val sunrise: LocalTime?,
    val vehicleTempRange: ClosedFloatingPointRange<Float>?,
    /** 차박 시작하기를 누른 뒤 차량 준비 중 */
    val preparing: Boolean = false,
    /** 아침 예상 잔량. 비슷한 기록이 부족하면 null */
    val forecast: MorningForecast? = null,
    /** 온도별 아침 예상 배터리 (고른 온도 −1/0/+1). 기록이 부족한 온도는 forecast가 null */
    val forecastRows: List<TempForecast> = emptyList(),
    /** 추천에 반영한 지난 비슷한 밤의 피드백 ("지난 차박 22°C는 더웠음") */
    val feedbackHint: FeedbackHint? = null,
    /** 차량이 조명 제어를 지원하는지. 미지원이면 테마는 "화면" 색으로만 보여 준다 (피그마 v2 "제어 미지원 차량") */
    val lightSupported: Boolean = true,
)

data class TempForecast(val celsius: Float, val forecast: MorningForecast?)

/** 취침 준비 단계 안의 화면: 취침 준비 2/3 → 밤 분위기 3/3 (피그마 v2, 이슈 #37) */
enum class BedtimeStep { SETTINGS, THEME }

data class ArrivalState(
    val site: Site,
    val conditions: SiteConditions,
    val assessment: ArrivalAssessment,
    /** 조회 시각 ("16:20에 조회했어요") */
    val fetchedAt: LocalDateTime? = null,
    /** 조회 실패 후 다시 시도를 썼는지 (한 번만) */
    val retried: Boolean = false,
    /** 장소 좌표. 기록에 남겨 "같은 장소 불러오기"에 쓴다 (이슈 #103). 시연 지역은 null */
    val location: LatLng? = null,
)

/**
 * 차박 세션을 진행하는 ViewModel.
 *
 * 차량 게이트웨이에서 기어·배터리를 구독하고, 사용자 동작과 차량 변화를 사건으로 바꿔
 * [CampingSessionRules]에 넘긴다. 단계 판단은 규칙이 하고, 여기서는 결과를 상태에 반영만 한다.
 */
class CampingViewModel(
    private val vehicle: VehicleGateway,
    private val siteRepository: SiteRepository,
    private val sound: NightSound,
    private val alarm: MorningAlarm,
    private val narration: NarrationRepository,
    private val voice: VoiceGuide,
    private val recordStore: SessionRecordStore = InMemorySessionRecordStore(),
    private val intents: IntentRepository = DisabledIntent,
    private val speech: SpeechInput? = null,
    /** 차량 위치. 기본값은 위치 없음(시연 지역 고르기) */
    private val location: LocationGateway = FakeLocationGateway(location = null, permitted = false),
    /** 지금 시각. 테스트에서 바꿔 끼운다. */
    private val clock: () -> LocalDateTime = LocalDateTime::now,
    private val sessionOwnership: SessionOwnershipManager = SessionOwnershipManager(),
    /** 목적지를 차량 내비에 넘긴다 (이슈 #72) */
    private val routeLauncher: RouteLauncher = NoRouteLauncher,
    /** 처음 시작하기의 배터리 알림 토글. 끄면 하한 경고도 하지 않는다 (이슈 #81, 유저 결정) */
    private val batteryAlertEnabled: () -> Boolean = { true },
    /** 디버그 시연: 기록이 없으면 취침 준비에 들어갈 때 시연 기록을 넣는다 (BuildConfig.DEMO_RECORDS, 이슈 #92) */
    private val seedDemoRecords: Boolean = false,
    /** 진행 중(밤·아침) 세션 저장. 앱이 꺼졌다 켜지면 이어 간다 (이슈 #103) */
    private val activeSessionStore: ActiveCampingSessionStore = InMemoryActiveCampingSessionStore(),
) : ViewModel() {

    private val nightPreparer = NightPreparer(vehicle)
    private val themeLightApplier = ThemeLightApplier(vehicle)
    private val morningLightApplier = MorningLightApplier(vehicle)
    private val settingsRestorer = SettingsRestorer(vehicle)
    private val controlVerifier = ControlVerifier(vehicle)

    /** 밤 설정 온도·밤 테마 조명·아침 조명의 반영 확인 (요청 번호와 확인 작업) */
    private val temperatureControl = ControlSlot(ControlKind.TEMPERATURE) { result ->
        if (_state.value.stage == CampingStage.NIGHT) _state.update { it.copy(temperatureApply = result) }
    }
    private val themeLightControl = ControlSlot(ControlKind.LIGHT) { result ->
        if (_state.value.stage == CampingStage.NIGHT) _state.update { it.copy(lightApply = result) }
    }
    private val morningLightControl = ControlSlot(alertKind = null) { result ->
        if (_state.value.stage == CampingStage.MORNING) updateMorning { it.copy(lightApply = result) }
    }

    /** 복구 뒤 차량 값 변경을 지켜보는 작업 (구독). 새 세션·쉼표 모드를 시작하거나 제한 시간이 지나면 끝낸다 */
    private var restoreWatchJob: Job? = null

    /** 이번 세션에 차량에 보낸 요청값. 복구 뒤에 이 값이 늦게 반영되면 복구 결과를 "직접 확인"으로 바꾼다 */
    private val sessionRequests = mutableListOf<ControlTarget>()

    /** 밤 단계 동안만 도는 기상 시각 확인. 밤을 벗어나거나 복구를 시작하면 취소한다. */
    private var nightJob: Job? = null

    /** 밤 테마 조명 적용. 복구는 이 작업이 끝난 뒤에 한다 (복구 후 테마 조명이 덮어쓰지 않게). */
    private var themeLightJob: Job? = null

    /** 기상 단계 준비 작업 (조명, 브리핑). 복구는 이 작업이 끝난 뒤에 한다. */
    private var morningJob: Job? = null

    /** 설정 복구 작업. 한 번만 돈다. */
    private var restoreJob: Job? = null

    /**
     * 위치로 장소 찾기. 새로 찾거나 사용자가 다른 선택(장소 유형·시연 지역·장소 바꾸기)을 하면 취소한다.
     * 늦게 도착한 이전 결과가 화면을 덮어쓰지 않게 하기 위함 (에뮬레이터에서 장소 유형을 고른 뒤 고르기 화면으로 돌아간 실측)
     */
    private var locateJob: Job? = null

    /** 멘트 요청. 새 멘트가 오면 이전 요청은 취소한다. */
    private var narrationJob: Job? = null

    /** 복구가 끝나면 이 이유로 세션을 끝낸다 (아침에 기어가 P를 벗어난 경우). */
    private var pendingEndReason: EndReason? = null

    /** 발화 해석 요청·음성 인식 제한 시간 작업 */
    private var assistantJob: Job? = null
    private var listenTimeoutJob: Job? = null

    private val _state = MutableStateFlow(CampingUiState(assistant = AssistantState(available = true)))
    val state: StateFlow<CampingUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            vehicle.gear.collect { gear ->
                _state.update { it.copy(gear = gear) }
                dispatch(CampingEvent.GearChanged(gear))
                if (gear == Gear.PARK && _state.value.drivingEnded) _state.update { it.copy(drivingEnded = false) }
                // P를 기다리던 중이면 여기서 바로 이어서 시작한다
                if (gear == Gear.PARK && _state.value.waitingForPark && _state.value.stage == CampingStage.IDLE) {
                    _state.update { it.copy(waitingForPark = false) }
                    start()
                }
            }
        }
        viewModelScope.launch {
            vehicle.batteryPercent.collect { percent ->
                _state.update { it.copy(batteryPercent = percent) }
                checkBatteryLimit()
            }
        }
        refreshHomeStatus()
        viewModelScope.launch {
            val records = recordStore.load()
            _state.update { it.copy(records = records) }
        }
        viewModelScope.launch {
            // 저장된 세션을 먼저 이어 간 뒤에 저장을 시작한다 (먼저 시작하면 대기 상태가 저장분을 지운다)
            resumeActiveSession()
            _state.map { it.toActiveSession() }.distinctUntilChanged().collect { session ->
                if (session != null) activeSessionStore.save(session) else activeSessionStore.clear()
            }
        }
    }

    /** 홈 화면 칩용 실내·바깥 온도를 다시 읽는다 (앱 시작, 세션 종료 후 홈으로 돌아올 때). */
    fun refreshHomeStatus() {
        viewModelScope.launch {
            val cabin = (vehicle.getCabinTemperature() as? VehicleResult.Success)?.value
            val outside = (vehicle.getOutsideTemperature() as? VehicleResult.Success)?.value
            _state.update { it.copy(cabinTempC = cabin, outsideTempC = outside) }
        }
    }

    // --- 사용자 동작 ---

    fun start() {
        val state = _state.value
        if (state.stage == CampingStage.IDLE && state.gear != Gear.PARK) {
            // 거절 문구 대신 P를 기다리는 화면을 보여 준다
            _state.update { it.copy(waitingForPark = true, message = null) }
            return
        }
        if (!sessionOwnership.acquire(SessionOwner.CAMPING)) {
            _state.update { it.copy(message = "쉼표 모드가 진행 중이라 차박 모드를 시작할 수 없습니다.") }
            return
        }
        dispatch(CampingEvent.Start(state.gear))
        if (_state.value.stage == CampingStage.ARRIVAL_CHECK) locate()
        else sessionOwnership.release(SessionOwner.CAMPING)
    }

    /**
     * 차량 위치로 도착 장소를 찾는다 (기획서 "위치와 장소 유형… 조회", 이슈 #44).
     * - 근처 실제 야영장(고캠핑)이 있으면 가까운 3곳을 먼저 보여 준다 ([지금 이 자리] → 장소 유형)
     * - 없으면 시연 지역 근처는 바로 판정, 아니면 현재 위치의 날씨·일출·물때를 받아 두고 장소 유형을 묻는다
     * - 권한 없음·미지원·위치 없음·서버 실패면 "위치를 확인하지 못했어요" + [다시 찾기] (시연 지역 고르기는 없앰, 이슈 #89)
     */
    fun locate() {
        if (_state.value.stage != CampingStage.ARRIVAL_CHECK || !location.hasPermission()) return
        locateJob?.cancel()
        _state.update { it.copy(locating = true, arrival = null, hereConditions = null) }
        locateJob = viewModelScope.launch {
            val here = location.lastKnown()
            val located = here?.let { siteRepository.conditionsAt(it) }
            if (_state.value.stage != CampingStage.ARRIVAL_CHECK) return@launch
            if (located == null) {
                _state.update { it.copy(locating = false) }
                logWarning("위치로 장소를 찾지 못함 (위치 없음 또는 서버 실패)")
                return@launch
            }
            // 시연 지역 근처여도 먼저 근처 실제 야영장 3곳을 보여 준다 (사용자 피드백 2026-11-15).
            // 근처 야영장 조회가 끝날 때까지 로딩 화면을 유지한다 (중간에 실패 화면이 잠깐 보이지 않게)
            val nearby = siteRepository.nearby(here).orEmpty()
            if (_state.value.stage != CampingStage.ARRIVAL_CHECK) return@launch
            when {
                nearby.isNotEmpty() -> _state.update { it.copy(locating = false, hereConditions = located.conditions, hereLocation = here, nearbyPlaces = nearby) }
                located.site != null -> {
                    _state.update { it.copy(locating = false) }
                    showArrival(located.site, located.conditions, retried = false, location = here)
                }
                else -> _state.update { it.copy(locating = false, hereConditions = located.conditions, hereLocation = here, nearbyPlaces = emptyList()) }
            }
        }
    }

    /**
     * 근처 야영장을 고르면 그 좌표로 오늘 밤 정보를 조회해 판정한다.
     * 허용 여부는 자동차야영장만 등록된 장소로 보고, 장소 유형을 모르면 숲(기본 테마)으로 둔다.
     */
    fun choosePlace(place: NearbyPlace) {
        locateJob?.cancel()
        _state.update { it.copy(loadingPlace = place, locating = false) }
        viewModelScope.launch {
            val located = siteRepository.conditionsAt(LatLng(place.lat, place.lon))
            if (_state.value.stage != CampingStage.ARRIVAL_CHECK || _state.value.loadingPlace != place) return@launch
            _state.update { it.copy(hereConditions = null, loadingPlace = null) }
            showArrival(place.toSite(), located?.conditions ?: SiteConditions(weather = null, highTides = null), retried = false, location = LatLng(place.lat, place.lon))
        }
    }

    private fun NearbyPlace.toSite() = Site(
        id = CAMP_SITE_PREFIX + id,
        name = name,
        placeType = placeType ?: PlaceType.FOREST,
        permission = permission,
        facilities = facilities,
    )

    /** 현재 위치의 장소 유형 ("어떤 곳인가요?"). 허용 여부·시설 데이터가 없어 확인 필요로 판정한다 */
    fun choosePlaceType(type: PlaceType) {
        val conditions = _state.value.hereConditions ?: return
        locateJob?.cancel()
        val site = Site(id = HERE_SITE_ID, name = "현재 위치", placeType = type, permission = CampingPermission.UNKNOWN, facilities = emptyList())
        val here = _state.value.hereLocation
        _state.update { it.copy(hereConditions = null) }
        showArrival(site, conditions, retried = false, location = here)
    }

    private fun showArrival(site: Site, rawConditions: SiteConditions, retried: Boolean, location: LatLng? = null) {
        val conditions = if (_state.value.forceStrongWind) rawConditions.withDemoStrongWind() else rawConditions
        val assessment = ArrivalRules.assess(site, conditions)
        _state.update { it.copy(arrival = ArrivalState(site, conditions, assessment, fetchedAt = clock(), retried = retried, location = location), loadingSite = null) }
        narrate(NarrationScripts.arrival(site, conditions, assessment))
    }

    /** 밤 전(도착·취침 준비)에 그만두고 홈으로. 밤부터는 처리하지 않는다 (차박 종료는 복구가 필요). */
    fun cancel() = dispatch(CampingEvent.Cancel)

    /** 밤에 [차박 종료] 확인: 소리·알람을 끄고 설정을 복구한 뒤 홈으로 (이슈 #39) */
    fun endNow() = dispatch(CampingEvent.EndNow)

    /** P 기다리기 화면에서 ← : 홈으로 */
    fun cancelWaitingForPark() = _state.update { it.copy(waitingForPark = false, drivingEnded = false) }

    /** 배터리 하한 경고 [확인]: 그대로 계속 쉰다 */
    fun dismissBatteryWarning() = _state.update { it.copy(batteryWarning = false) }

    /** 배터리 하한 경고 [차박 종료]: 설정을 복구하고 끝낸다 */
    fun endForBattery() {
        _state.update { it.copy(batteryWarning = false) }
        dispatch(CampingEvent.BatteryLow)
    }

    /** 제어 실패 [이대로 쉬기] */
    fun dismissControlAlert() = _state.update { it.copy(controlAlert = emptySet()) }

    /** 제어 실패 [한 번 더 시도]: 실패한 제어만 한 번 더. 또 실패하면 카드에만 안내한다 */
    fun retryControls() {
        val kinds = _state.value.controlAlert
        val settings = _state.value.bedtime?.settings ?: return
        _state.update { it.copy(controlAlert = emptySet(), controlRetried = true) }
        if (ControlKind.TEMPERATURE in kinds) applyNightTemperature(settings.targetTempC)
        if (ControlKind.LIGHT in kinds) applyThemeLight(settings.theme)
    }

    /** 제어가 실패했으면(미지원 제외) 아직 다시 시도하지 않았을 때 팝업으로 알린다 */
    private fun noteControl(kind: ControlKind, result: ControlResult?) {
        if (result is ControlResult.Failed && !_state.value.controlRetried) {
            _state.update { it.copy(controlAlert = it.controlAlert + kind) }
        }
    }

    /** 조회 실패일 때 한 번만 다시 불러온다 (피그마: "다시 시도는 한 번만 해요") */
    fun retryConditions() {
        val arrival = _state.value.arrival ?: return
        if (arrival.retried) return
        val campPlace = _state.value.nearbyPlaces.firstOrNull { CAMP_SITE_PREFIX + it.id == arrival.site.id }
        if (arrival.site.id == HERE_SITE_ID || campPlace != null) {
            // 현재 위치·근처 야영장은 좌표로 다시 조회한다 (장소 유형은 그대로)
            viewModelScope.launch {
                val where = campPlace?.let { LatLng(it.lat, it.lon) } ?: location.lastKnown()
                val located = where?.let { siteRepository.conditionsAt(it) }
                if (_state.value.stage != CampingStage.ARRIVAL_CHECK) return@launch
                showArrival(arrival.site, located?.conditions ?: arrival.conditions, retried = true, location = arrival.location ?: where)
            }
            return
        }
        loadConditions(arrival.site, retried = true)
    }

    /**
     * 판정 결과 [다른 곳 찾기] (이슈 #72): 차량 위치 근처 야영장 중 지금 장소를 뺀 가까운 3곳.
     * 위치를 모르면 근처 야영장으로 고른 장소의 좌표를 기준으로 쓴다.
     */
    fun findAlternatives() {
        val arrival = _state.value.arrival ?: return
        if (_state.value.stage != CampingStage.ARRIVAL_CHECK) return
        _state.update { it.copy(alternatives = AlternativesState(loading = true)) }
        viewModelScope.launch {
            val campPlace = _state.value.nearbyPlaces.firstOrNull { CAMP_SITE_PREFIX + it.id == arrival.site.id }
            val origin = (if (location.hasPermission()) location.lastKnown() else null)
                ?: campPlace?.let { LatLng(it.lat, it.lon) }
            val places = origin?.let { siteRepository.nearby(it) }.orEmpty()
            if (_state.value.stage != CampingStage.ARRIVAL_CHECK || _state.value.alternatives == null) return@launch
            val pool = Alternatives.pick(
                places, arrival.site.id.removePrefix(CAMP_SITE_PREFIX), Alternatives.minDistanceKm(arrival.assessment), Alternatives.CANDIDATE_POOL,
            )
            // 후보마다 밤 날씨를 함께 조회한다 (바람 약한 순 정렬·표시, 이슈 #77)
            val weather = coroutineScope {
                pool.map { p -> async { p.id to siteRepository.conditionsAt(LatLng(p.lat, p.lon))?.conditions?.weather } }.awaitAll().toMap()
            }
            if (_state.value.stage != CampingStage.ARRIVAL_CHECK || _state.value.alternatives == null) return@launch
            val byWind = Alternatives.sortByWind(arrival.assessment)
            val picked = Alternatives.rank(pool, weather, byWind)
            _state.update {
                it.copy(alternatives = AlternativesState(loading = false, origin = origin, places = picked, weather = weather, sortedByWind = byWind))
            }
        }
    }

    /** 다른 곳 찾기 ← : 판정 결과로 돌아간다 */
    fun closeAlternatives() = _state.update { it.copy(alternatives = null) }

    /** [그래도 여기서 쉴게요]: 지금 장소로 취침 준비를 이어 간다 */
    fun stayDespiteAlternatives() {
        _state.update { it.copy(alternatives = null) }
        confirmArrival()
    }

    /**
     * [N번으로 안내받기]: 내비에 목적지를 넘기고, 그 장소의 오늘 밤 정보를 미리 판정해 보여 준다.
     * 내비 안내 시작 여부와 상관없이 도착 판정은 규칙으로 다시 한다.
     */
    fun guideTo(place: NearbyPlace) {
        routeLauncher.route(RouteDestination(place.id, place.name, place.lat, place.lon, place.address))
        _state.update { it.copy(alternatives = null, nearbyPlaces = (it.nearbyPlaces + place).distinctBy { p -> p.id }) }
        choosePlace(place)
    }

    /** 개발용 "바람 강함" 판정 켜기/끄기 */
    fun toggleForceStrongWind() = _state.update { it.copy(forceStrongWind = !it.forceStrongWind) }

    private fun SiteConditions.withDemoStrongWind(): SiteConditions = copy(
        weather = (weather ?: NightWeather(minTempC = DEMO_MIN_TEMP_C, precipitation = Precipitation.NONE, strongWind = true))
            .copy(strongWind = true, maxWindMs = DEMO_WIND_MS),
    )

    private fun loadConditions(site: Site, retried: Boolean) {
        _state.update { it.copy(loadingSite = site) }
        viewModelScope.launch {
            val conditions = siteRepository.conditions(site)
            if (_state.value.stage != CampingStage.ARRIVAL_CHECK || _state.value.loadingSite != site) return@launch
            showArrival(site, conditions, retried)
        }
    }

    /** 판정 결과를 확인한 뒤에만 다음 단계로 넘어간다. 넘어가면 오늘 밤 설정의 추천값을 만든다. */
    fun confirmArrival() {
        val arrival = _state.value.arrival ?: return
        dispatch(CampingEvent.ConfirmArrival)
        if (_state.value.stage != CampingStage.BEDTIME_PREP) return
        viewModelScope.launch {
            val capabilities = vehicle.capabilities()
            val range = capabilities.targetTemperatureRange
            val lightSupported = capabilities.ambientBrightnessRange != null
            val minTemp = arrival.conditions.weather?.minTempC
            // 디버그 시연: 기록이 없으면 오늘 밤 최저기온에 맞춘 시연 기록을 넣는다 (실제 측정값 아님, 이슈 #92).
            // 에뮬레이터의 밤은 몇 분이라 실제 기록으로는 아침 예상 배터리가 나오지 않는다
            if (seedDemoRecords && _state.value.records.isEmpty()) replaceWithDemoRecords(minTemp ?: DEMO_MIN_TEMP_C)
            val hint = FeedbackRules.hint(_state.value.records, minTemp)
            val recommendation = BedtimeRules.recommendTemperature(
                minTempC = minTemp,
                batteryPercent = _state.value.batteryPercent,
                vehicleRange = range,
                feedback = hint,
            )
            val settings = BedtimeSettings(
                targetTempC = recommendation.celsius,
                wakeAt = DEFAULT_WAKE_AT,
                wakeBasis = WakeBasis.MANUAL,
                theme = arrival.site.placeType,
            )
            _state.update {
                it.copy(bedtime = withForecast(it, BedtimeState(settings, recommendation, arrival.conditions.sunrise, range, feedbackHint = hint, lightSupported = lightSupported)))
            }
            speakSuggestion()
        }
    }

    /** 취침 준비 2/3의 나루 제안(규칙으로 만든 추천 문장)을 읽어 준다. 도착 멘트는 멈춘다 */
    private fun speakSuggestion() {
        val state = _state.value
        val bedtime = state.bedtime ?: return
        if (state.stage != CampingStage.BEDTIME_PREP) return
        stopNarration()
        val text = BedtimeTexts.suggestion(state.arrival?.conditions?.weather?.minTempC, bedtime.recommendation, bedtime.forecast, bedtime.feedbackHint)
        if (state.voiceOn) voice.speak(text)
    }

    // --- 취침 준비 단계 ---

    fun adjustTemperature(steps: Int) = updateBedtime { bedtime ->
        val next = BedtimeRules.adjustTemperature(bedtime.settings.targetTempC, steps, bedtime.vehicleTempRange)
        bedtime.copy(settings = bedtime.settings.copy(targetTempC = next))
    }

    /**
     * 차박 중 [◀][▶]: 설정 온도를 한 칸 바꾸고 바로 차량에 적용한다.
     * 사용자가 직접 누른 값만 적용한다 (자동 조정 아님). 지원 확인 → 적용 → 다시 조회, 실패해도 다시 시도하지 않는다.
     */
    fun adjustNightTemperature(steps: Int) {
        if (_state.value.stage != CampingStage.NIGHT || _state.value.restoring) return
        val bedtime = _state.value.bedtime ?: return
        val next = BedtimeRules.adjustTemperature(bedtime.settings.targetTempC, steps, bedtime.vehicleTempRange)
        if (next == bedtime.settings.targetTempC) return
        updateBedtime { it.copy(settings = it.settings.copy(targetTempC = next)) }
        applyNightTemperature(next)
    }

    /** 밤 단계 설정 온도 요청 → 반영 확인. 새 요청이 오면 이전 확인은 화면을 바꾸지 못한다 */
    private fun applyNightTemperature(celsius: Float) {
        runControl(temperatureControl, ControlTarget.Temperature(celsius)) { nightPreparer.requestTemperature(celsius) }
    }

    fun adjustWakeTime(minutes: Long) = updateBedtime { bedtime ->
        val next = bedtime.settings.wakeAt.plusMinutes(minutes)
        bedtime.copy(settings = bedtime.settings.copy(wakeAt = next, wakeBasis = WakeBasis.MANUAL))
    }

    fun wakeAtSunrise() = setSunriseWake(true)

    /** 온도 슬라이더 */
    fun setTemperature(celsius: Float) = updateBedtime { bedtime ->
        bedtime.copy(settings = bedtime.settings.copy(targetTempC = BedtimeRules.setTemperature(celsius, bedtime.vehicleTempRange)))
    }

    /** [일출에 맞추기] 토글: 켜면 일출 12분 전, 끄면 지금 시각을 직접 설정으로 둔다 */
    fun setSunriseWake(on: Boolean) = updateBedtime { bedtime ->
        val sunrise = bedtime.sunrise
        if (on && sunrise != null) {
            bedtime.copy(settings = bedtime.settings.copy(wakeAt = BedtimeRules.sunriseWakeTime(sunrise), wakeBasis = WakeBasis.SUNRISE))
        } else {
            bedtime.copy(settings = bedtime.settings.copy(wakeBasis = WakeBasis.MANUAL))
        }
    }

    /** [직접 설정] 시각 고르기 팝업 */
    fun setWakeTime(time: LocalTime) = updateBedtime { bedtime ->
        bedtime.copy(settings = bedtime.settings.copy(wakeAt = time, wakeBasis = WakeBasis.MANUAL))
    }

    /** [밤 분위기 고르기] → 밤 분위기 3/3 */
    fun goToThemeStep() {
        if (_state.value.stage == CampingStage.BEDTIME_PREP && _state.value.bedtime != null) _state.update { it.copy(bedtimeStep = BedtimeStep.THEME) }
    }

    /** 단계 헤더 ← : 밤 분위기 → 취침 준비, 취침 준비 → 도착 안내 */
    fun back() {
        val state = _state.value
        when {
            state.stage == CampingStage.BEDTIME_PREP && state.bedtimeStep == BedtimeStep.THEME ->
                _state.update { it.copy(bedtimeStep = BedtimeStep.SETTINGS) }
            state.stage == CampingStage.BEDTIME_PREP -> dispatch(CampingEvent.BackToArrival)
            state.stage == CampingStage.ARRIVAL_CHECK && state.alternatives != null -> closeAlternatives()
            state.stage == CampingStage.ARRIVAL_CHECK -> cancel()
        }
    }

    fun selectTheme(theme: PlaceType) = updateBedtime { bedtime ->
        bedtime.copy(settings = bedtime.settings.copy(theme = theme))
    }

    /** 밤 분위기 3/3 "테마 종료" 화살표: 30·60·90분 */
    fun moveThemeMinutes(step: Int) = updateBedtime { bedtime ->
        bedtime.copy(settings = bedtime.settings.copy(themeMinutes = ThemeTimer.move(bedtime.settings.themeMinutes, step)))
    }

    /**
     * 사용자 승인. 원래 설정을 백업하고 설정 온도를 적용한 뒤 밤 단계로 넘어간다.
     * 제어가 실패해도 세션은 계속한다 (화면·음향·알람 중심으로 제공).
     */
    fun startNight() {
        val bedtime = _state.value.bedtime ?: return
        if (bedtime.preparing) return
        _state.update { it.copy(bedtime = bedtime.copy(preparing = true)) }
        viewModelScope.launch {
            val preparation = nightPreparer.prepare(bedtime.settings)
            if (_state.value.stage != CampingStage.BEDTIME_PREP) {
                // 차량을 준비하는 사이 세션이 끝났다 (기어 이탈). 이미 바꾼 설정을 되돌린다.
                val report = settingsRestorer.restore(preparation.backup)
                _state.update { it.copy(restore = report, bedtime = it.bedtime?.copy(preparing = false)) }
                return@launch
            }
            _state.update {
                it.copy(
                    backup = preparation.backup,
                    temperatureApply = preparation.temperature,
                    nightStartBattery = it.batteryPercent,
                    bedtime = it.bedtime?.copy(preparing = false),
                )
            }
            dispatch(CampingEvent.StartNight)
            // 요청은 prepare에서 보냈다. 여기서는 반영 확인만 이어 간다 (밤 화면에는 "확인 중")
            runControl(temperatureControl, ControlTarget.Temperature(bedtime.settings.targetTempC)) { preparation.temperature }
            if (_state.value.stage == CampingStage.NIGHT) {
                val state = _state.value
                narrate(NarrationScripts.bedtime(bedtime.settings, bedtime.sunrise, state.batteryPercent, state.bedtime?.forecast))
            }
        }
    }

    /** 설정을 바꿀 때마다 예상 잔량도 다시 계산한다 (온도·기상 시각이 바뀌면 달라짐). */
    private fun updateBedtime(transform: (BedtimeState) -> BedtimeState) {
        _state.update { state -> state.bedtime?.let { state.copy(bedtime = withForecast(state, transform(it))) } ?: state }
    }

    private fun withForecast(state: CampingUiState, bedtime: BedtimeState): BedtimeState {
        val now = clock()
        val forecast = BatteryForecast.forecast(
            records = state.records,
            currentBattery = state.batteryPercent,
            targetTempC = bedtime.settings.targetTempC,
            minTempC = state.arrival?.conditions?.weather?.minTempC,
            now = now,
            wakeAt = NightRules.nextWakeDateTime(now, bedtime.settings.wakeAt),
        )
        val rows = BedtimeRules.forecastTemps(bedtime.settings.targetTempC, bedtime.vehicleTempRange).map { temp ->
            TempForecast(
                temp,
                BatteryForecast.forecast(
                    records = state.records,
                    currentBattery = state.batteryPercent,
                    targetTempC = temp,
                    minTempC = state.arrival?.conditions?.weather?.minTempC,
                    now = now,
                    wakeAt = NightRules.nextWakeDateTime(now, bedtime.settings.wakeAt),
                ),
            )
        }
        return bedtime.copy(forecast = forecast, forecastRows = rows)
    }

    // --- 기록 ---

    /** 밤 단계를 거친 세션이 끝나면 기록을 남긴다. 저장에 실패해도 세션에는 영향이 없다. */
    private fun saveRecord(reason: EndReason) {
        val state = _state.value
        val startedAt = state.nightStartedAt ?: return
        val arrival = state.arrival ?: return
        val settings = state.bedtime?.settings ?: return
        val record = SessionRecord(
            id = UUID.randomUUID().toString(),
            nightStartedAt = startedAt,
            nightEndedAt = state.nightEndedAt ?: clock(),
            siteName = arrival.site.name,
            placeType = arrival.site.placeType,
            grade = arrival.assessment.grade,
            minTempC = arrival.conditions.weather?.minTempC,
            targetTempC = settings.targetTempC,
            theme = settings.theme,
            nightStartBattery = state.nightStartBattery,
            nightEndBattery = state.nightEndBattery ?: state.batteryPercent,
            // 아침에서 정상 종료하면 아침으로 넘어간 이유(기상 시각·배터리 하한)를 남긴다
            endReason = if (reason == EndReason.COMPLETED) state.lastEndReasonBeforeMorning() else reason,
            predictedLowPercent = state.bedtime.forecast?.lowPercent,
            predictedHighPercent = state.bedtime.forecast?.highPercent,
            feedback = state.feedback,
            siteId = arrival.site.id,
            latitude = arrival.location?.lat,
            longitude = arrival.location?.lon,
        )
        viewModelScope.launch {
            val records = recordStore.append(record)
            _state.update { it.copy(records = records) }
        }
    }

    private fun CampingUiState.lastEndReasonBeforeMorning(): EndReason = morningReason ?: EndReason.COMPLETED

    /** 아침 브리핑 "온도는 어땠나요?" */
    fun setFeedback(feedback: TempFeedback) {
        if (_state.value.stage == CampingStage.MORNING) _state.update { it.copy(feedback = feedback) }
    }

    /** 밤사이 실내·바깥 온도를 한 번 읽어 기록한다 (그래프용, 실패한 값은 null) */
    private fun sampleTemps() {
        viewModelScope.launch {
            val cabin = (vehicle.getCabinTemperature() as? VehicleResult.Success)?.value
            val outside = (vehicle.getOutsideTemperature() as? VehicleResult.Success)?.value
            _state.update { it.copy(nightTemps = it.nightTemps + TempSample(clock(), cabin, outside)) }
        }
    }

    /** 개발용: 지금 조건과 비슷한 샘플 기록을 더한다 (실제 측정값 아님). */
    fun addSampleRecords() {
        viewModelScope.launch {
            val state = _state.value
            val minTemp = state.arrival?.conditions?.weather?.minTempC ?: 5f
            val target = state.bedtime?.settings?.targetTempC ?: 22f
            var records = state.records
            for (sample in SampleRecords.generate(clock(), minTemp, target)) records = recordStore.append(sample)
            _state.update { it.copy(records = records) }
            updateBedtime { it }
        }
    }

    /**
     * 개발용: 데모 영상용 지난 기록으로 바꾼다 (기존 기록은 지움). 홈에서 누른다.
     * 오늘 밤 최저기온을 아직 모르면 데모 지역(태안)의 11월 밤 기온 근처인 [DEMO_MIN_TEMP_C]로 만든다.
     */
    fun loadDemoRecords() {
        viewModelScope.launch {
            replaceWithDemoRecords(_state.value.arrival?.conditions?.weather?.minTempC ?: DEMO_MIN_TEMP_C)
            updateBedtime { it }
        }
    }

    /** 기존 기록을 지우고 시연 기록 4건으로 바꾼다 (실제 측정값 아님) */
    private suspend fun replaceWithDemoRecords(minTemp: Float) {
        recordStore.clear()
        var records = emptyList<SessionRecord>()
        for (record in SampleRecords.demo(clock(), minTemp)) records = recordStore.append(record)
        _state.update { it.copy(records = records) }
    }

    /** 개발용: 기록을 모두 지운다. */
    fun clearRecords() {
        viewModelScope.launch {
            recordStore.clear()
            _state.update { it.copy(records = emptyList()) }
            updateBedtime { it }
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    // --- 개발용: 알람과 배터리 감시가 생기기 전까지 사건을 손으로 발생시킨다 ---

    fun simulateWakeTime() = dispatch(CampingEvent.WakeTimeReached)

    // --- 밤 단계 ---

    /** 테마 소리 켜기/끄기 */
    fun toggleSound() {
        val turnOn = !_state.value.soundOn
        _state.update { it.copy(soundOn = turnOn) }
        if (_state.value.stage != CampingStage.NIGHT) return
        if (turnOn) playThemeSound() else stopThemeSound()
    }

    private fun onEnterNight() {
        val settings = _state.value.bedtime?.settings ?: return
        val wakeDateTime = NightRules.nextWakeDateTime(clock(), settings.wakeAt)
        _state.update {
            it.copy(
                wakeDateTime = wakeDateTime,
                nightStartedAt = clock(),
                themeOn = true,
                lightOn = true,
                themeEndsAt = ThemeTimer.endsAt(clock(), settings.themeMinutes),
            )
        }
        if (_state.value.soundOn) playThemeSound()
        checkBatteryLimit()
        sampleTemps()

        applyThemeLight(settings.theme, alertOnFailure = true)

        startNightLoop(wakeDateTime)
    }

    /** 밤 동안 온도 기록·테마 종료·기상 시각을 확인한다. 기상 시각이 이미 지났으면 바로 아침으로 넘어간다 */
    private fun startNightLoop(wakeDateTime: LocalDateTime) {
        nightJob = viewModelScope.launch {
            // 앱이 켜져 있는 동안 기상 시각을 확인한다. TODO(미확정): Suspend 상태에서의 알람
            while (isActive) {
                if (NightTemps.isSampleDue(_state.value.nightTemps.lastOrNull()?.at, clock())) sampleTemps()
                if (_state.value.themeOn && ThemeTimer.isOver(clock(), _state.value.themeEndsAt)) turnThemeOff()
                if (NightRules.isWakeTimeReached(clock(), wakeDateTime)) {
                    dispatch(CampingEvent.WakeTimeReached)
                    break
                }
                delay(WAKE_CHECK_INTERVAL_MS)
            }
        }
    }

    private fun onLeaveNight() {
        _state.update { it.copy(nightEndedAt = clock(), nightEndBattery = it.batteryPercent, morningReason = it.lastEndReason) }
        nightJob?.cancel()
        nightJob = null
        themeLightJob = null
        temperatureControl.cancel()
        themeLightControl.cancel()
        _state.update { it.copy(batteryWarning = false, controlAlert = emptySet()) }
        stopThemeSound()
    }

    /** 밤 단계에서 배터리가 하한에 닿으면 경고와 함께 아침으로 넘긴다. */
    private fun checkBatteryLimit() {
        val state = _state.value
        if (!batteryAlertEnabled()) return
        if (state.stage == CampingStage.NIGHT && !state.batteryWarned && NightRules.isBatteryAtLimit(state.batteryPercent)) {
            // 경고만 하고 계속 쉴지는 사용자가 고른다 (기획서 "배터리 하한 도달 시 경고", 피그마 v2 예외).
            // 자는 중일 수 있어 음성 안내도 한다 (네트워크·LLM 없이 고정 문장)
            _state.update { it.copy(batteryWarning = true, batteryWarned = true) }
            refreshHomeStatus()
            if (state.voiceOn) voice.speak(BATTERY_WARNING_SPEECH.format(NightThresholds.BATTERY_LIMIT_PERCENT))
        }
    }

    /** [테마 끄기] 또는 종료 시각: 소리를 멈추고 조명을 원래대로. 공조·알람은 그대로 */
    fun turnThemeOff() {
        if (_state.value.stage != CampingStage.NIGHT || !_state.value.themeOn) return
        val lightWasOn = _state.value.lightOn
        _state.update { it.copy(themeOn = false, themeEndsAt = null) }
        stopThemeSound()
        if (lightWasOn) restoreThemeLight()
    }

    /** [다시 켜기]: 고른 시간만큼 다시 켠다 */
    fun turnThemeOn() {
        val settings = _state.value.bedtime?.settings ?: return
        if (_state.value.stage != CampingStage.NIGHT || _state.value.themeOn) return
        _state.update { it.copy(themeOn = true, lightOn = true, themeEndsAt = ThemeTimer.endsAt(clock(), settings.themeMinutes)) }
        if (_state.value.soundOn) playThemeSound()
        applyThemeLight(settings.theme)
    }

    /** 밤 화면 [조명] 칩: 테마 조명만 켜고 끈다 */
    fun toggleLight() {
        val settings = _state.value.bedtime?.settings ?: return
        if (_state.value.stage != CampingStage.NIGHT || !_state.value.themeOn) return
        val turnOn = !_state.value.lightOn
        _state.update { it.copy(lightOn = turnOn) }
        if (turnOn) applyThemeLight(settings.theme) else restoreThemeLight()
    }

    /** @param alertOnFailure 실패하면 팝업으로 알릴지. 밤 시작 때만 알리고, [조명] 칩·다시 켜기는 카드 안내만 한다 (기존 동작) */
    private fun applyThemeLight(theme: PlaceType, alertOnFailure: Boolean = false) {
        themeLightJob = runControl(themeLightControl, { themeLightApplier.target(theme) }, alertOnFailure) { themeLightApplier.request(theme) }
    }

    private fun restoreThemeLight() {
        val original = _state.value.backup?.ambient
        // 켜는 요청의 확인·늦은 반영 감시를 멈춘다 (이전 요청이 끈 뒤의 화면을 바꾸지 못하게)
        themeLightControl.cancel()
        themeLightJob = viewModelScope.launch {
            val result = themeLightApplier.turnOff(original)
            if (result is ControlResult.Failed) logWarning("테마 조명 끄기 실패: $result")
        }
    }

    private fun playThemeSound() {
        val theme = _state.value.bedtime?.settings?.theme ?: return
        val playing = sound.play(theme)
        _state.update { it.copy(soundPlaying = playing) }
    }

    private fun stopThemeSound() {
        sound.stop()
        _state.update { it.copy(soundPlaying = false) }
    }

    // --- 기상 단계 ---

    /** "일어났어요": 알람을 끄고 원래 차량 설정을 되돌린다. */
    fun wakeUp() {
        if (_state.value.stage != CampingStage.MORNING) return
        stopAlarm()
        startRestore()
        viewModelScope.launch {
            morningJob?.join()
            val state = _state.value
            if (state.stage == CampingStage.MORNING) state.morning?.briefing?.let { narrate(NarrationScripts.morning(it)) }
        }
    }

    // --- 발화 해석 (P1) ---

    /**
     * 사용자 요청을 서버(LLM)로 해석해 제안을 받는다. 제안은 규칙으로 다시 검사하고, 승인 전에는 아무것도 바꾸지 않는다.
     * 최근 대화를 함께 보내 "아니 1도 더" 같은 고쳐 말하기와 되묻기에 답할 수 있다.
     */
    fun ask(utterance: String) {
        val text = utterance.trim().take(MAX_UTTERANCE)
        val state = _state.value
        if (text.isEmpty() || !state.assistant.available || state.stage !in IntentRules.STAGES || state.assistant.busy) return
        val history = state.assistant.turns.takeLast(MAX_HISTORY_TURNS)
        val context = intentContext(state)
        updateAssistant { it.copy(turns = it.turns + Turn(TurnRole.USER, text), busy = true, partial = null, notice = null, pending = emptyList()) }
        assistantJob = viewModelScope.launch {
            val reply = intents.interpret(text, history, context)
            val now = _state.value
            if (now.stage != context.stage) return@launch // 기다리는 사이 단계가 바뀜
            if (reply == null) {
                updateAssistant { it.copy(busy = false, notice = NOT_UNDERSTOOD) }
                return@launch
            }
            val changes = IntentRules.resolve(reply.proposals, intentContext(now))
            // 제안이 있었지만 규칙 검사 후 바꿀 것이 없으면 "바꿀까요?"라고 묻지 않는다 (예: 지금과 같은 값)
            val text = if (reply.proposals.isNotEmpty() && changes.isEmpty()) NOTHING_TO_CHANGE else reply.reply
            updateAssistant { it.copy(turns = it.turns + Turn(TurnRole.ASSISTANT, text), pending = changes, busy = false) }
            if (now.voiceOn) voice.speak(text)
        }
    }

    /** [바꾸기]: 승인한 변경을 기존 규칙 코드로 실행한다. */
    fun approveChanges() {
        val changes = _state.value.assistant.pending
        if (changes.isEmpty()) return
        updateAssistant { it.copy(pending = emptyList()) }
        viewModelScope.launch {
            for (change in changes) apply(change)
            reply(DONE)
        }
    }

    /** [취소]: 아무것도 바꾸지 않는다. */
    fun rejectChanges() {
        if (_state.value.assistant.pending.isEmpty()) return
        updateAssistant { it.copy(pending = emptyList()) }
        reply(KEPT)
    }

    /** 마이크 버튼: 한 문장을 듣고 그대로 [ask]한다. 실패하면 글로 입력하라고 안내한다. */
    fun toggleListening() {
        val input = speech ?: return
        if (_state.value.assistant.listening) {
            stopListening()
            return
        }
        voice.stop()
        updateAssistant { it.copy(listening = true, partial = null, notice = null) }
        listenTimeoutJob = viewModelScope.launch {
            delay(LISTEN_TIMEOUT_MS)
            stopListening()
        }
        input.listen { event ->
            when (event) {
                SpeechEvent.Listening -> Unit
                is SpeechEvent.Partial -> updateAssistant { it.copy(partial = event.text) }
                is SpeechEvent.Final -> {
                    stopListening()
                    ask(event.text)
                }
                is SpeechEvent.Failed -> {
                    stopListening()
                    updateAssistant { it.copy(notice = VOICE_UNAVAILABLE) }
                }
                SpeechEvent.Ended -> stopListening()
            }
        }
    }

    private fun stopListening() {
        listenTimeoutJob?.cancel()
        listenTimeoutJob = null
        speech?.stop()
        updateAssistant { it.copy(listening = false, partial = null) }
    }

    private suspend fun apply(change: ProposedChange) {
        when (change) {
            is ProposedChange.Temperature -> {
                updateBedtime { it.copy(settings = it.settings.copy(targetTempC = change.to)) }
                // 밤에는 차량에 바로 적용한다 (지원 확인 → 적용 → 다시 조회, 실패해도 다시 시도하지 않음)
                if (_state.value.stage == CampingStage.NIGHT) applyNightTemperature(change.to)
            }
            is ProposedChange.WakeTime -> updateBedtime {
                it.copy(settings = it.settings.copy(wakeAt = change.to, wakeBasis = if (change.sunrise) WakeBasis.SUNRISE else WakeBasis.MANUAL))
            }
            is ProposedChange.Theme -> updateBedtime { it.copy(settings = it.settings.copy(theme = change.to)) }
            is ProposedChange.Sound -> if (_state.value.soundOn != change.on) toggleSound()
            is ProposedChange.Voice -> if (_state.value.voiceOn != change.on) toggleVoice()
        }
    }

    /**
     * Gleo(차량 음성비서)가 보낸 설정 제안 (이슈 #79). 말 해석은 Gleo가 했고, 앱은 값을 규칙으로 다시 검사해
     * 나루 제안 패널에 "바꿀까요?"로 보여 준다. [바꾸기]를 눌러야 실행한다.
     * 쉼표 항목(restSound)이 와도 차박 테마·소리로 바꿔 받는다.
     * @return 제안을 띄웠으면 true
     */
    fun proposeFromGleo(parameters: Map<String, Any?>): Boolean = propose(GleoCampingProposals.from(parameters), GLEO_ASK)

    /** 나루 제안 요청 버튼 (이슈 #92): 정해진 제안을 승인 카드로 띄운다. [바꾸기]를 눌러야 적용 */
    fun proposeChip(chip: ai.naru.app.camping.bedtime.SuggestionChip) {
        propose(listOf(chip.proposal), CHIP_ASK)
    }

    /** 제안을 규칙으로 검사해 승인 카드로 띄운다. 바꿀 것이 없으면 그대로 둔다고 알린다 */
    private fun propose(proposals: List<IntentProposal>, ask: String): Boolean {
        val state = _state.value
        if (state.stage !in IntentRules.STAGES) return false
        val changes = IntentRules.resolve(proposals, intentContext(state))
        if (changes.isEmpty()) {
            updateAssistant { it.copy(notice = NOTHING_TO_CHANGE, pending = emptyList()) }
            return false
        }
        updateAssistant { it.copy(turns = it.turns + Turn(TurnRole.ASSISTANT, ask), pending = changes, notice = null, busy = false) }
        return true
    }

    private fun reply(text: String) {
        updateAssistant { it.copy(turns = it.turns + Turn(TurnRole.ASSISTANT, text)) }
        if (_state.value.voiceOn) voice.speak(text)
    }

    private fun intentContext(state: CampingUiState): IntentContext {
        val bedtime = state.bedtime
        return IntentContext(
            stage = state.stage,
            targetTempC = bedtime?.settings?.targetTempC,
            vehicleTempRange = bedtime?.vehicleTempRange,
            wakeAt = bedtime?.settings?.wakeAt,
            sunrise = bedtime?.sunrise,
            theme = bedtime?.settings?.theme,
            soundOn = state.soundOn,
            voiceOn = state.voiceOn,
            outsideMinTempC = state.arrival?.conditions?.weather?.minTempC,
        )
    }

    private fun updateAssistant(transform: (AssistantState) -> AssistantState) {
        _state.update { it.copy(assistant = transform(it.assistant)) }
    }

    /** 단계가 바뀌면 대화를 지운다 (멀티턴은 같은 단계 안에서만) */
    private fun resetAssistant() {
        assistantJob?.cancel()
        if (_state.value.assistant.listening) stopListening()
        _state.update { it.copy(assistant = AssistantState(available = true)) }
    }

    // --- 멘트와 음성 안내 ---

    fun toggleVoice() {
        val on = !_state.value.voiceOn
        _state.update { it.copy(voiceOn = on) }
        if (!on) voice.stop()
    }

    /**
     * 준비된 문장을 먼저 보여주고, AI 멘트가 오면 바꾼다. AI가 실패하면 준비된 문장을 그대로 쓴다.
     * 음성은 최종 문장이 정해진 뒤 한 번만 읽는다. AI 멘트는 화면·음성에만 쓰고 차량 제어로 이어지지 않는다.
     */
    private fun narrate(request: NarrationRequest) {
        narrationJob?.cancel()
        voice.stop()
        _state.update { it.copy(narration = NarrationState(request.moment, request.template, fromAi = false, pending = true)) }
        narrationJob = viewModelScope.launch {
            val ai = narration.narrate(request.moment, request.facts)
            val text = ai ?: request.template
            _state.update { it.copy(narration = NarrationState(request.moment, text, fromAi = ai != null, pending = false)) }
            if (_state.value.voiceOn) voice.speak(text)
        }
    }

    private fun stopNarration() {
        narrationJob?.cancel()
        narrationJob = null
        voice.stop()
    }

    /** "차박 마치기": 복구가 끝난 뒤에만 세션을 정상 종료한다. */
    fun finishSession() {
        if (_state.value.restore == null) return
        dispatch(CampingEvent.Restored())
    }

    private fun onEnterMorning() {
        val playing = alarm.start()
        _state.update { it.copy(morning = MorningState(alarmRinging = playing, alarmUnavailable = !playing)) }

        morningJob = viewModelScope.launch {
            // 요청 전송까지만 기다린다. 반영 확인은 이어서 따로 돈다 (브리핑을 늦추지 않게)
            runControl(morningLightControl, { morningLightApplier.target() }, alertOnFailure = false) { morningLightApplier.request() }.join()

            val state = _state.value
            val cabin = (vehicle.getCabinTemperature() as? VehicleResult.Success)?.value
            val briefing = MorningRules.briefing(
                reason = state.lastEndReason,
                weather = state.arrival?.conditions?.morningWeather,
                batteryAtNightStart = state.nightStartBattery,
                batteryNow = state.batteryPercent,
                cabinTempC = cabin,
            )
            updateMorning { it.copy(briefing = briefing) }
        }
    }

    private fun onLeaveMorning() {
        morningJob?.cancel()
        morningJob = null
        morningLightControl.cancel()
        stopAlarm()
    }

    /**
     * 밤·아침에 기어가 P를 벗어났다. 소리·알람과 기상 시각 확인을 멈추고, 복구를 먼저 마친 뒤 [reason]으로 끝낸다.
     * 복구가 끝날 때까지 다른 사건(배터리 하한, 기상 시각)은 받지 않는다 ([dispatch] 참고).
     */
    private fun endAfterRestore(reason: EndReason) {
        stopNarration()
        stopAlarm()
        stopThemeSound()
        nightJob?.cancel()
        nightJob = null
        if (_state.value.restore != null) {
            dispatch(CampingEvent.Restored(reason))
            return
        }
        pendingEndReason = reason
        startRestore()
    }

    private fun startRestore() {
        if (restoreJob != null || _state.value.restore != null) return
        _state.update { it.copy(restoring = true) }
        restoreJob = viewModelScope.launch {
            // 테마·아침 조명을 켜는 중이면 끝난 뒤에 되돌린다. 순서가 바뀌면 그 조명이 남는다.
            themeLightJob?.join()
            morningJob?.join()
            // 밤·아침에 보낸 요청의 확인 작업은 멈춘다. 이미 차량에 보낸 명령은 취소되지 않으므로 복구 뒤에도 지켜본다 ([watchAfterRestore])
            temperatureControl.cancel()
            themeLightControl.cancel()
            morningLightControl.cancel()
            val backup = _state.value.backup
            val report = settingsRestorer.restore(backup)
            _state.update { it.copy(restoring = false, restore = report) }
            restoreJob = null
            if (backup != null) watchAfterRestore(backup)
            pendingEndReason?.let { reason ->
                pendingEndReason = null
                dispatch(CampingEvent.Restored(reason))
            }
        }
    }

    private fun stopAlarm() {
        alarm.stop()
        updateMorning { it.copy(alarmRinging = false) }
    }

    // --- 진행 중 세션 저장·이어 가기 (이슈 #103) ---

    /** 밤·아침이면 앱이 꺼져도 이어 갈 값을 만든다. 그 밖의 단계는 null (저장분을 지운다) */
    private fun CampingUiState.toActiveSession(): ActiveCampingSession? {
        if (stage != CampingStage.NIGHT && stage != CampingStage.MORNING) return null
        val arrival = arrival ?: return null
        val bedtime = bedtime ?: return null
        val startedAt = nightStartedAt ?: return null
        val wake = wakeDateTime ?: return null
        return ActiveCampingSession(
            stage = stage,
            siteId = arrival.site.id,
            siteName = arrival.site.name,
            placeType = arrival.site.placeType,
            permission = arrival.site.permission,
            location = arrival.location,
            grade = arrival.assessment.grade,
            minTempC = arrival.conditions.weather?.minTempC,
            sunrise = bedtime.sunrise,
            morningWeather = arrival.conditions.morningWeather,
            settings = bedtime.settings,
            vehicleTempRange = bedtime.vehicleTempRange,
            forecastLowPercent = bedtime.forecast?.lowPercent,
            forecastHighPercent = bedtime.forecast?.highPercent,
            nightStartedAt = startedAt,
            wakeDateTime = wake,
            nightStartBattery = nightStartBattery,
            soundOn = soundOn,
            themeOn = themeOn,
            lightOn = lightOn,
            themeEndsAt = themeEndsAt,
            nightEndedAt = nightEndedAt,
            nightEndBattery = nightEndBattery,
            morningReason = morningReason,
            feedback = feedback,
            restoreStarted = restoring || restore != null,
            backup = backup,
        )
    }

    /**
     * 앱이 밤·아침 중에 꺼졌다 켜졌으면 저장해 둔 단계로 이어 간다.
     * - 밤: 테마 소리·조명을 다시 켜고 기상 시각 확인을 이어 간다. 기상 시각이 지났으면 바로 아침으로
     * - 아침: 알람부터 다시. 이미 복구를 시작했으면 알람 없이 복구만 마친다
     * - 지금 기어가 P가 아니면 저장된 백업으로 설정을 되돌리고 끝낸다
     * 도착 판정 이유·밤사이 온도 그래프는 저장하지 않아 이어 간 세션에서는 비어 있다.
     */
    private suspend fun resumeActiveSession() {
        val saved = activeSessionStore.load() ?: return
        if (_state.value.stage != CampingStage.IDLE) return
        if (!sessionOwnership.acquire(SessionOwner.CAMPING)) {
            // TODO(미확정): 쉼표 모드가 먼저 켜진 경우. 저장분은 다음 대기 상태에서 지워진다
            logWarning("쉼표 모드가 진행 중이라 차박 세션을 이어 가지 못함")
            return
        }
        val site = Site(id = saved.siteId, name = saved.siteName, placeType = saved.placeType, permission = saved.permission, facilities = emptyList())
        val conditions = SiteConditions(
            weather = saved.minTempC?.let { NightWeather(minTempC = it, precipitation = Precipitation.NONE, strongWind = false) },
            highTides = null,
            sunrise = saved.sunrise,
            morningWeather = saved.morningWeather,
        )
        val low = saved.forecastLowPercent
        val high = saved.forecastHighPercent
        val forecast = if (low != null && high != null) {
            MorningForecast(low, high, basedOn = 0, belowLimit = low < NightThresholds.BATTERY_LIMIT_PERCENT)
        } else {
            null
        }
        _state.update {
            it.copy(
                stage = saved.stage,
                arrival = ArrivalState(site, conditions, ArrivalAssessment(saved.grade ?: ArrivalGrade.CHECK, emptyList()), location = saved.location),
                bedtime = BedtimeState(
                    settings = saved.settings,
                    recommendation = TemperatureRecommendation(saved.settings.targetTempC, emptyList()),
                    sunrise = saved.sunrise,
                    vehicleTempRange = saved.vehicleTempRange,
                    forecast = forecast,
                ),
                backup = saved.backup,
                nightStartedAt = saved.nightStartedAt,
                wakeDateTime = saved.wakeDateTime,
                nightStartBattery = saved.nightStartBattery,
                soundOn = saved.soundOn,
                themeOn = saved.themeOn,
                lightOn = saved.lightOn,
                themeEndsAt = saved.themeEndsAt,
                nightEndedAt = saved.nightEndedAt,
                nightEndBattery = saved.nightEndBattery,
                morningReason = saved.morningReason,
                lastEndReason = saved.morningReason,
                feedback = saved.feedback,
            )
        }
        when (saved.stage) {
            CampingStage.NIGHT -> {
                if (saved.themeOn && saved.soundOn) playThemeSound()
                if (saved.themeOn && saved.lightOn) applyThemeLight(saved.settings.theme)
                checkBatteryLimit()
                startNightLoop(saved.wakeDateTime)
            }
            CampingStage.MORNING -> {
                onEnterMorning()
                if (saved.restoreStarted) {
                    stopAlarm()
                    startRestore()
                }
            }
            else -> Unit
        }
        val gear = _state.value.gear
        if (gear != Gear.UNKNOWN && gear != Gear.PARK) dispatch(CampingEvent.GearChanged(gear))
    }

    private fun updateMorning(transform: (MorningState) -> MorningState) {
        _state.update { state -> state.morning?.let { state.copy(morning = transform(it)) } ?: state }
    }

    override fun onCleared() {
        sound.stop()
        alarm.stop()
        voice.release()
        speech?.release()
        sessionOwnership.release(SessionOwner.CAMPING)
    }

    private fun dispatch(event: CampingEvent) {
        // 기어 이탈로 복구하는 중에는 복구 완료만 받는다. 그사이 배터리 하한·기상 시각으로 아침에 넘어가지 않게 한다.
        if (pendingEndReason != null && event !is CampingEvent.Restored) return
        val previous = _state.value.stage
        when (val result = CampingSessionRules.next(previous, event)) {
            is CampingTransition.MoveTo -> {
                // 새 세션을 시작하면 지난 복구 결과를 지우므로 그 감시도 끝낸다 (구독 해제)
                if (event is CampingEvent.Start) {
                    stopRestoreWatch()
                    sessionRequests.clear()
                }
                applyMove(event, result)
                if (previous != CampingStage.NIGHT && result.stage == CampingStage.NIGHT) onEnterNight()
                if (previous == CampingStage.NIGHT && result.stage != CampingStage.NIGHT) onLeaveNight()
                if (previous != CampingStage.MORNING && result.stage == CampingStage.MORNING) onEnterMorning()
                if (previous == CampingStage.MORNING && result.stage != CampingStage.MORNING) onLeaveMorning()
                if (result.stage == CampingStage.IDLE) {
                    sessionOwnership.release(SessionOwner.CAMPING)
                    stopNarration()
                    refreshHomeStatus()
                    // 도착·취침 준비 중 기어가 P를 벗어나면 P 기다리기 화면으로 (다시 P가 되면 처음부터 이어서)
                    if (result.reason == EndReason.GEAR_LEFT_PARK && previous in setOf(CampingStage.ARRIVAL_CHECK, CampingStage.BEDTIME_PREP)) {
                        _state.update { it.copy(waitingForPark = true) }
                    }
                    // 밤·아침에 주행을 시작하면 설정을 되돌리고 끝낸 뒤 안내 화면 (다시 P가 되면 홈으로)
                    if (result.reason == EndReason.GEAR_LEFT_PARK && previous in setOf(CampingStage.NIGHT, CampingStage.MORNING) && _state.value.gear != Gear.PARK) {
                        _state.update { it.copy(drivingEnded = true) }
                    }
                }
                if (result.stage != previous) resetAssistant()
                if (result.stage == CampingStage.IDLE && previous in setOf(CampingStage.NIGHT, CampingStage.MORNING)) {
                    saveRecord(result.reason ?: EndReason.COMPLETED)
                }
            }
            is CampingTransition.RestoreThenEnd -> endAfterRestore(result.reason)
            is CampingTransition.Rejected -> {
                // 사용자가 직접 누른 시작만 거절 이유를 보여준다.
                // 기어 변경 같은 차량 사건의 거절은 "해당 없음"이라 조용히 무시한다.
                if (event is CampingEvent.Start) {
                    _state.update { it.copy(message = result.why) }
                }
            }
        }
    }

    private fun applyMove(event: CampingEvent, result: CampingTransition.MoveTo) {
        _state.update {
                it.copy(
                    stage = result.stage,
                    waitingForPark = false,
                    drivingEnded = if (event is CampingEvent.Start) false else it.drivingEnded,
                    batteryWarned = if (event is CampingEvent.Start) false else it.batteryWarned,
                    controlRetried = if (event is CampingEvent.Start) false else it.controlRetried,
                    // 새 세션을 시작하면 지난 종료 이유는 지운다.
                    lastEndReason = if (event is CampingEvent.Start) null else result.reason ?: it.lastEndReason,
                    message = null,
                    // 새 세션을 시작하면 지난 세션의 판정·설정·백업은 지운다.
                    arrival = if (event is CampingEvent.Start) null else it.arrival,
                    loadingSite = null,
                    locating = false,
                    hereConditions = null,
                    nearbyPlaces = if (event is CampingEvent.Start) emptyList() else it.nearbyPlaces,
                    loadingPlace = null,
                    alternatives = null,
                    bedtime = if (event is CampingEvent.Start) null else it.bedtime,
                    backup = if (event is CampingEvent.Start) null else it.backup,
                    temperatureApply = if (event is CampingEvent.Start) null else it.temperatureApply,
                    lightApply = if (event is CampingEvent.Start) null else it.lightApply,
                    themeOn = if (event is CampingEvent.Start) true else it.themeOn,
                    lightOn = if (event is CampingEvent.Start) true else it.lightOn,
                    themeEndsAt = if (event is CampingEvent.Start) null else it.themeEndsAt,
                    wakeDateTime = if (event is CampingEvent.Start) null else it.wakeDateTime,
                    nightStartBattery = if (event is CampingEvent.Start) null else it.nightStartBattery,
                    morning = if (event is CampingEvent.Start) null else it.morning,
                    restoring = if (event is CampingEvent.Start) false else it.restoring,
                    restore = if (event is CampingEvent.Start) null else it.restore,
                    // 단계가 바뀌면 취침 준비 안의 화면은 처음(2/3)부터
                    bedtimeStep = BedtimeStep.SETTINGS,
                    narration = if (event is CampingEvent.Start) null else it.narration,
                    nightTemps = if (event is CampingEvent.Start) emptyList() else it.nightTemps,
                    feedback = if (event is CampingEvent.Start) null else it.feedback,
                    nightStartedAt = if (event is CampingEvent.Start) null else it.nightStartedAt,
                    nightEndedAt = if (event is CampingEvent.Start) null else it.nightEndedAt,
                    nightEndBattery = if (event is CampingEvent.Start) null else it.nightEndBattery,
                    morningReason = if (event is CampingEvent.Start) null else it.morningReason,
                )
            }
    }

    // --- 차량 제어 반영 확인 ---

    /**
     * 한 가지 제어(설정 온도·테마 조명·아침 조명)의 요청 번호와 확인 작업.
     * 새 요청·끄기·단계 이탈·복구에서 [cancel]하면 번호가 바뀌어, 이전 요청의 확인 결과는 화면을 바꾸지 못한다.
     * 이미 SDK로 보낸 차량 명령은 취소되지 않는다 (차량에서 늦게 반영될 수 있음).
     */
    private inner class ControlSlot(val alertKind: ControlKind?, val publish: (ControlResult) -> Unit) {
        var requestId = 0
        var verifyJob: Job? = null

        fun cancel() {
            requestId++
            verifyJob?.cancel()
            verifyJob = null
        }
    }

    private fun runControl(slot: ControlSlot, target: ControlTarget, request: suspend () -> ControlResult): Job =
        runControl(slot, { target }, alertOnFailure = true, request)

    /**
     * 제어 요청을 보내고 반영을 확인한다. 돌려주는 Job은 요청 전송까지만이다 (복구가 순서를 맞추려고 기다린다).
     * 1. 요청 결과를 바로 보여 준다 (전달됐으면 "확인 중")
     * 2. 0.5초 간격 최대 3초 다시 조회 → 맞으면 적용 완료, 아니면 "반영 확인 필요"
     * 3. 반영 확인 필요면 차량 변경 구독으로 늦은 반영을 기다리고, 맞는 값이 들어오면 경고를 지운다
     */
    private fun runControl(
        slot: ControlSlot,
        target: suspend () -> ControlTarget,
        alertOnFailure: Boolean,
        request: suspend () -> ControlResult,
    ): Job {
        slot.cancel()
        val id = slot.requestId
        return viewModelScope.launch {
            val sent = request()
            if (slot.requestId != id) return@launch
            slot.publish(sent)
            if (alertOnFailure) slot.alertKind?.let { noteControl(it, sent) }
            if (sent != ControlResult.Verifying) return@launch
            val checkTarget = target()
            sessionRequests += checkTarget
            slot.verifyJob = viewModelScope.launch {
                val applied = controlVerifier.awaitApplied(checkTarget)
                if (slot.requestId != id) return@launch
                slot.publish(if (applied) ControlResult.Applied else ControlResult.Unverified)
                if (applied) return@launch
                logInfo("반영 확인 필요: $checkTarget. 차량 변경 구독으로 늦은 반영을 기다린다")
                controlVerifier.awaitLateApplied(checkTarget)
                if (slot.requestId != id) return@launch
                logInfo("늦게 반영됨: $checkTarget")
                slot.publish(ControlResult.Applied)
            }
        }
    }

    /**
     * 복구 뒤 차량 값이 바뀌면 다시 읽어 복구 결과를 고친다.
     * 밤에 보낸 요청이 복구 뒤에 반영되면 백업 값과 달라지므로 "직접 확인"으로 바꾼다. 반대로 늦게 맞으면 성공으로 바꾼다.
     */
    private fun watchAfterRestore(backup: VehicleBackup) {
        stopRestoreWatch()
        val requests = sessionRequests.toList()
        restoreWatchJob = viewModelScope.launch {
            // 쉼표 모드가 차량을 쓰기 시작하면 그 변경은 차박 복구와 상관없으므로 감시를 끝낸다
            val otherMode = launch {
                val owner = sessionOwnership.owner.first { it != SessionOwner.NONE && it != SessionOwner.CAMPING }
                logInfo("$owner 모드가 시작돼 복구 감시를 끝낸다")
                stopRestoreWatch()
            }
            withTimeoutOrNull(ControlVerify.RESTORE_WATCH_MS) {
                vehicle.controlChanges.collect { property ->
                    val current = _state.value.restore ?: return@collect
                    val updated = settingsRestorer.recheck(backup, current, property, requests)
                    if (updated != current && _state.value.restore == current) {
                        logInfo("복구 뒤 차량 값 변경($property): $current → $updated")
                        _state.update { it.copy(restore = updated) }
                    }
                }
            }
            otherMode.cancel()
        }
    }

    private fun stopRestoreWatch() {
        restoreWatchJob?.cancel()
        restoreWatchJob = null
    }

    private fun logInfo(message: String) {
        try {
            Log.i(TAG, message)
        } catch (_: RuntimeException) {
            // 단위 테스트의 Log 스텁. 진단용이라 무시한다
        }
    }

    private fun logWarning(message: String, error: Throwable? = null) {
        // Local JVM unit tests ship an android.util.Log stub that throws. Logging must not
        // escape a lifecycle coroutine or leak into the following test.
        try {
            if (error == null) Log.w(TAG, message) else Log.w(TAG, message, error)
        } catch (_: RuntimeException) {
            // Logging is diagnostic only; the user-visible fallback state was already updated.
        }
    }

    private companion object {
        const val TAG = "CampingViewModel"

        /** 시연 지역이 아닌 현재 위치의 장소 id */
        const val HERE_SITE_ID = "here"

        /** 근처 야영장 장소 id 앞붙이 (고캠핑 contentId) */
        const val CAMP_SITE_PREFIX = "camp-"
        const val MAX_UTTERANCE = 100
        const val MAX_HISTORY_TURNS = 6
        const val LISTEN_TIMEOUT_MS = 10_000L
        const val GLEO_ASK = "Gleo 요청이에요. 이렇게 바꿀까요?"
        const val CHIP_ASK = "이렇게 바꿀까요?"
        const val NOT_UNDERSTOOD = "이해하지 못했어요. 아래 예시처럼 말해 주세요."
        /** 데모 기록의 기준 밤 최저기온 (태안 11월 밤 기온 근처). 오늘 최저와 ±5°C 안이면 비슷한 밤으로 쓰인다 */
        const val DEMO_MIN_TEMP_C = 7f
        /** 개발용 "바람 강함" 판정의 밤 최대 풍속 (피그마 v3 예시값) */
        const val DEMO_WIND_MS = 14f

        const val VOICE_UNAVAILABLE = "음성 입력을 쓸 수 없어요. 글로 입력해 주세요."
        const val DONE = "바꿨어요."
        const val KEPT = "그대로 둘게요."
        const val NOTHING_TO_CHANGE = "지금 설정과 같거나 바꿀 수 없는 값이라 그대로 둘게요."
        val DEFAULT_WAKE_AT: LocalTime = LocalTime.of(7, 0)
        const val WAKE_CHECK_INTERVAL_MS = 15_000L
        const val BATTERY_WARNING_SPEECH = "배터리가 %d퍼센트까지 내려왔어요. 화면에서 계속 쉴지 차박을 끝낼지 골라 주세요."
    }
}
