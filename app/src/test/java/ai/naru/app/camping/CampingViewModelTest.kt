package ai.naru.app.camping

import ai.naru.app.camping.arrival.DemoSiteRepository
import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.camping.bedtime.ControlResult
import ai.naru.app.camping.morning.MorningAlarm
import ai.naru.app.camping.morning.RestoreReport
import ai.naru.app.camping.intent.IntentAction
import ai.naru.app.camping.arrival.LocatedConditions
import ai.naru.app.camping.ControlKind
import ai.naru.app.camping.arrival.NearbyPlace
import ai.naru.app.camping.arrival.SiteConditions
import ai.naru.app.camping.arrival.SiteRepository
import ai.naru.app.location.FakeLocationGateway
import ai.naru.app.location.LatLng
import ai.naru.app.camping.BedtimeStep
import ai.naru.app.camping.intent.IntentContext
import ai.naru.app.camping.intent.IntentProposal
import ai.naru.app.camping.intent.IntentReply
import ai.naru.app.camping.intent.IntentRepository
import ai.naru.app.camping.intent.ProposedChange
import ai.naru.app.camping.intent.SpeechEvent
import ai.naru.app.camping.intent.SpeechInput
import ai.naru.app.camping.intent.Turn
import ai.naru.app.camping.intent.TurnRole
import java.time.LocalTime
import ai.naru.app.camping.narration.NarrationMoment
import ai.naru.app.camping.narration.NarrationRepository
import ai.naru.app.camping.narration.VoiceGuide
import ai.naru.app.camping.night.NightSound
import ai.naru.app.camping.record.InMemoryActiveCampingSessionStore
import ai.naru.app.camping.record.InMemorySessionRecordStore
import java.time.LocalDateTime
import ai.naru.app.vehicle.AmbientLight
import ai.naru.app.vehicle.FakeVehicleGateway
import ai.naru.app.vehicle.LaggingVehicleGateway
import ai.naru.app.vehicle.Gear
import ai.naru.app.vehicle.VehicleGateway
import ai.naru.app.vehicle.VehicleResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 세션 흐름 통합 테스트. Fake 차량은 바로 응답하고, Unconfined 디스패처라 호출 즉시 끝까지 실행된다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CampingViewModelTest {

    private val originalAmbient = AmbientLight(on = true, brightness = 40, colorRgb = 0xFFFFFF)
    private val fake = FakeVehicleGateway(targetTemperature = 22f, ambientLight = originalAmbient)
    private val sound = RecordingSound()
    private val alarm = RecordingAlarm()
    private val narration = FakeNarration()
    private val voice = RecordingVoice()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val records = InMemorySessionRecordStore()
    private val intents = FakeIntents()
    private val speech = FakeSpeech()
    private var now = LocalDateTime.of(2026, 11, 13, 22, 0)

    private val locationFake = FakeLocationGateway(location = null, permitted = false)
    private var located: LocatedConditions? = null
    private var locateCalls = 0
    private var nearbyResult: List<NearbyPlace>? = null
    private val locatedAt = mutableListOf<LatLng>()
    private val sitesRepo = object : SiteRepository by DemoSiteRepository() {
        override suspend fun nearby(location: LatLng): List<NearbyPlace>? = nearbyResult
        override suspend fun conditionsAt(location: LatLng): LocatedConditions? {
            locateCalls++
            locatedAt += location
            return located
        }
    }

    private val activeStore = InMemoryActiveCampingSessionStore()

    private fun viewModel(vehicle: VehicleGateway = fake) =
        CampingViewModel(vehicle, sitesRepo, sound, alarm, narration, voice, records, intents, speech, locationFake, clock = { now }, activeSessionStore = activeStore)

    /**
     * 차량 위치가 시연 지역(서버가 알아보는 곳) 안에 있게 한다. 근처 야영장은 없음 → [start]하면 그 장소의 판정이 바로 나온다.
     * (장소 직접 고르기 화면은 없앴다, 이슈 #89)
     */
    private fun arriveAt(type: PlaceType) {
        val repo = DemoSiteRepository()
        val site = runBlocking { repo.sites() }.first { it.placeType == type }
        located = LocatedConditions(site, runBlocking { repo.conditions(site) })
        nearbyResult = emptyList()
        locationFake.location = LatLng(37.0, 127.0)
        locationFake.permitted = true
    }

    /** 숲 캠핑장에서 24°C로 밤을 시작하기 직전까지 진행한다. */
    private fun CampingViewModel.goToBedtime() {
        arriveAt(PlaceType.FOREST)
        start()
        confirmArrival()
        adjustTemperature(4) // 22 → 24°C (0.5 단위)
    }

    private fun vehicleState() = runBlocking { fake.getTargetTemperature() to fake.getAmbientLight() }

    // --- 진행 중 세션 저장·이어 가기 (이슈 #103) ---

    @Test
    fun `밤을 시작하면 원래 설정과 단계를 저장하고 세션이 끝나면 지운다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()

        val saved = activeStore.session!!
        assertEquals(CampingStage.NIGHT, saved.stage)
        assertEquals(24f, saved.settings.targetTempC)
        assertEquals(22f, saved.backup?.targetTempC)
        assertEquals(originalAmbient, saved.backup?.ambient)

        fake.setGear(Gear.DRIVE)
        assertEquals(null, activeStore.session)
    }

    @Test
    fun `밤 중에 앱이 다시 켜지면 이어 가고 기어를 바꾸면 저장된 백업으로 되돌린다`() {
        viewModel().run { goToBedtime(); startNight() }
        val siteName = activeStore.session!!.siteName

        // 앱이 꺼졌다 켜짐: 차량은 밤 설정(24°C, 테마 조명) 그대로, 원래 값은 저장분에만 있다
        val car = FakeVehicleGateway(targetTemperature = 24f, ambientLight = AmbientLight(on = true, brightness = 10, colorRgb = 0x123456))
        val resumed = viewModel(car)
        assertEquals(CampingStage.NIGHT, resumed.state.value.stage)
        assertEquals(siteName, resumed.state.value.arrival?.site?.name)

        car.setGear(Gear.DRIVE)
        assertEquals(CampingStage.IDLE, resumed.state.value.stage)
        assertEquals(VehicleResult.Success(22f), runBlocking { car.getTargetTemperature() })
        assertEquals(VehicleResult.Success(originalAmbient), runBlocking { car.getAmbientLight() })
        assertEquals(EndReason.GEAR_LEFT_PARK, records.let { runBlocking { it.load() } }.last().endReason)
        assertEquals(null, activeStore.session)
    }

    @Test
    fun `기상 시각이 지난 뒤에 앱이 다시 켜지면 아침으로 넘어간다`() {
        viewModel().run { goToBedtime(); startNight() }
        now = now.plusHours(12)

        val resumed = viewModel(FakeVehicleGateway(targetTemperature = 24f))
        assertEquals(CampingStage.MORNING, resumed.state.value.stage)
        assertEquals(CampingStage.MORNING, activeStore.session?.stage)
    }

    @Test
    fun `근처 야영장을 고르면 기록에 장소 id와 좌표가 남는다`() {
        nearbyResult = listOf(NEARBY_FOR_RECORD)
        located = LocatedConditions(null, runBlocking { DemoSiteRepository().conditions(runBlocking { DemoSiteRepository().sites() }.first()) })
        locationFake.location = LatLng(37.0, 127.0)
        locationFake.permitted = true
        val vm = viewModel()
        vm.start()
        vm.choosePlace(NEARBY_FOR_RECORD)
        vm.confirmArrival()
        vm.startNight()
        fake.setGear(Gear.DRIVE)

        val record = runBlocking { records.load() }.last()
        assertEquals("camp-" + NEARBY_FOR_RECORD.id, record.siteId)
        assertEquals(NEARBY_FOR_RECORD.lat, record.latitude!!, 0.0)
        assertEquals(NEARBY_FOR_RECORD.lon, record.longitude!!, 0.0)
    }

    @Test
    fun `밤에 기어가 P를 벗어나면 소리를 멈추고 설정을 복구한 뒤 끝낸다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        assertEquals(CampingStage.NIGHT, vm.state.value.stage)
        assertEquals(VehicleResult.Success(24f), vehicleState().first)

        fake.setGear(Gear.DRIVE)

        val state = vm.state.value
        assertEquals(CampingStage.IDLE, state.stage)
        assertEquals(EndReason.GEAR_LEFT_PARK, state.lastEndReason)
        assertEquals(RestoreReport(ControlResult.Applied, ControlResult.Applied), state.restore)
        assertEquals(VehicleResult.Success(22f) to VehicleResult.Success(originalAmbient), vehicleState())
        assertFalse(sound.playing)
    }

    @Test
    fun `요청 버튼은 승인 카드만 띄우고 바꾸기를 눌러야 온도가 바뀐다`() {
        val vm = viewModel()
        vm.goToBedtime() // 24°C
        val warmer = ai.naru.app.camping.bedtime.SuggestionChip(
            "더 따뜻하게",
            ai.naru.app.camping.intent.IntentProposal(ai.naru.app.camping.intent.IntentAction.ADJUST_TEMPERATURE, deltaC = 1f),
        )
        vm.proposeChip(warmer)
        assertEquals(listOf(ProposedChange.Temperature(24f, 25f)), vm.state.value.assistant.pending)
        assertEquals(24f, vm.state.value.bedtime?.settings?.targetTempC)

        vm.approveChanges()
        assertEquals(25f, vm.state.value.bedtime?.settings?.targetTempC)
    }

    // --- 테마 끄기 (피그마 v2 갱신) ---

    @Test
    fun `테마를 끄면 소리를 멈추고 조명만 원래대로, 공조와 밤은 그대로`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        assertTrue(sound.playing)
        assertEquals(now.plusMinutes(60), vm.state.value.themeEndsAt)

        vm.turnThemeOff()

        val state = vm.state.value
        assertEquals(CampingStage.NIGHT, state.stage)
        assertFalse(state.themeOn)
        assertFalse(sound.playing)
        assertEquals(VehicleResult.Success(24f) to VehicleResult.Success(originalAmbient), vehicleState())

        vm.turnThemeOn()
        assertTrue(vm.state.value.themeOn)
        assertTrue(sound.playing)
        assertTrue(vehicleState().second != VehicleResult.Success(originalAmbient))
    }

    @Test
    fun `테마 종료 시간은 30·60·90분 중에서 고르고 밤을 시작하면 그 시각에 꺼지게 잡는다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.goToThemeStep()
        vm.moveThemeMinutes(1)
        vm.moveThemeMinutes(1)
        assertEquals(90, vm.state.value.bedtime?.settings?.themeMinutes)
        vm.moveThemeMinutes(-2)
        assertEquals(30, vm.state.value.bedtime?.settings?.themeMinutes)
        vm.startNight()
        assertEquals(now.plusMinutes(30), vm.state.value.themeEndsAt)
    }

    @Test
    fun `조명 칩을 끄면 원래 조명으로, 다시 켜면 테마 조명으로`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        vm.toggleLight()
        assertFalse(vm.state.value.lightOn)
        assertEquals(VehicleResult.Success(originalAmbient), vehicleState().second)
        vm.toggleLight()
        assertTrue(vm.state.value.lightOn)
        assertTrue(vehicleState().second != VehicleResult.Success(originalAmbient))
    }

    @Test
    fun `밤에 주행을 시작하면 끝낸 뒤 안내 화면, P가 되면 홈으로 (다시 시작하지 않는다)`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        fake.setGear(Gear.DRIVE)
        assertTrue(vm.state.value.drivingEnded)
        assertFalse(vm.state.value.waitingForPark)

        fake.setGear(Gear.PARK)
        assertFalse(vm.state.value.drivingEnded)
        assertEquals(CampingStage.IDLE, vm.state.value.stage)
    }

    // --- 예외 화면 ---

    @Test
    fun `P가 아닐 때 시작하면 기다렸다가 P가 되면 바로 이어서 시작한다`() {
        fake.setGear(Gear.DRIVE)
        val vm = viewModel()
        vm.start()
        assertEquals(true, vm.state.value.waitingForPark)
        assertEquals(CampingStage.IDLE, vm.state.value.stage)
        assertEquals(null, vm.state.value.message)

        fake.setGear(Gear.PARK)
        assertEquals(false, vm.state.value.waitingForPark)
        assertEquals(CampingStage.ARRIVAL_CHECK, vm.state.value.stage)
    }

    @Test
    fun `P 기다리기를 취소하면 P가 돼도 시작하지 않는다`() {
        fake.setGear(Gear.DRIVE)
        val vm = viewModel()
        vm.start()
        vm.cancelWaitingForPark()
        fake.setGear(Gear.PARK)
        assertEquals(CampingStage.IDLE, vm.state.value.stage)
    }

    @Test
    fun `도착 안내 중 기어가 P를 벗어나면 P 기다리기 화면으로 간다`() {
        val vm = viewModel()
        vm.start()
        fake.setGear(Gear.DRIVE)
        assertEquals(CampingStage.IDLE, vm.state.value.stage)
        assertEquals(true, vm.state.value.waitingForPark)
        fake.setGear(Gear.PARK)
        assertEquals(CampingStage.ARRIVAL_CHECK, vm.state.value.stage)
    }

    @Test
    fun `배터리 하한이면 밤을 유지한 채 한 번 경고하고, 확인하면 계속 쉰다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        fake.setBatteryPercent(20)
        assertEquals(CampingStage.NIGHT, vm.state.value.stage)
        assertEquals(true, vm.state.value.batteryWarning)
        assertTrue(voice.spoken.last().contains("20퍼센트"))

        vm.dismissBatteryWarning()
        fake.setBatteryPercent(19)
        assertEquals(false, vm.state.value.batteryWarning) // 한 번만
        assertEquals(true, vm.state.value.batteryWarned)
        assertEquals(CampingStage.NIGHT, vm.state.value.stage)
    }

    @Test
    fun `배터리 하한 경고에서 차박 종료를 고르면 설정을 복구하고 끝낸다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        fake.setBatteryPercent(20)
        vm.endForBattery()
        val state = vm.state.value
        assertEquals(CampingStage.IDLE, state.stage)
        assertEquals(EndReason.BATTERY_LOW, state.lastEndReason)
        assertEquals(VehicleResult.Success(22f) to VehicleResult.Success(originalAmbient), vehicleState())
        assertFalse(sound.playing)
    }

    @Test
    fun `공조 제어가 실패하면 알리고 한 번만 다시 시도한다`() {
        val vm = viewModel()
        vm.goToBedtime()
        fake.nextFailure = ai.naru.app.vehicle.FailureReason.CONNECTION
        vm.startNight()
        assertEquals(setOf(ControlKind.TEMPERATURE), vm.state.value.controlAlert)

        fake.nextFailure = ai.naru.app.vehicle.FailureReason.CONNECTION
        vm.retryControls()
        assertEquals(true, vm.state.value.controlRetried)
        assertTrue(vm.state.value.temperatureApply is ControlResult.Failed)
        assertEquals(emptySet<ControlKind>(), vm.state.value.controlAlert) // 또 실패해도 팝업은 다시 띄우지 않는다
    }

    @Test
    fun `다시 시도해서 성공하면 반영된다`() {
        val vm = viewModel()
        vm.goToBedtime()
        fake.nextFailure = ai.naru.app.vehicle.FailureReason.CONNECTION
        vm.startNight()
        vm.retryControls()
        assertEquals(ControlResult.Applied, vm.state.value.temperatureApply)
        assertEquals(VehicleResult.Success(24f), vehicleState().first)
    }

    @Test
    fun `아침에 기어가 P를 벗어나면 알람을 멈추고 설정을 복구한 뒤 끝낸다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        vm.simulateWakeTime()
        assertEquals(CampingStage.MORNING, vm.state.value.stage)
        assertEquals(true, alarm.ringing)

        fake.setGear(Gear.DRIVE)

        assertEquals(CampingStage.IDLE, vm.state.value.stage)
        assertEquals(EndReason.GEAR_LEFT_PARK, vm.state.value.lastEndReason)
        assertEquals(VehicleResult.Success(22f) to VehicleResult.Success(originalAmbient), vehicleState())
        assertFalse(alarm.ringing)
    }

    @Test
    fun `아침에 일어나 복구하고 마치면 정상 종료된다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        vm.simulateWakeTime()

        vm.finishSession() // 복구 전에는 마칠 수 없다
        assertEquals(CampingStage.MORNING, vm.state.value.stage)

        vm.wakeUp()
        vm.finishSession()

        assertEquals(CampingStage.IDLE, vm.state.value.stage)
        assertEquals(EndReason.COMPLETED, vm.state.value.lastEndReason)
        assertEquals(VehicleResult.Success(22f) to VehicleResult.Success(originalAmbient), vehicleState())
    }

    @Test
    fun `차량을 준비하는 사이 기어가 바뀌면 바꾼 온도를 되돌린다`() {
        // 설정 온도를 적용하자마자 기어가 D로 바뀌는 차량
        val gearFlipping = object : VehicleGateway by fake {
            override suspend fun setTargetTemperature(celsius: Float): VehicleResult<Unit> =
                fake.setTargetTemperature(celsius).also { fake.setGear(Gear.DRIVE) }
        }
        val vm = viewModel(gearFlipping)
        vm.goToBedtime()

        vm.startNight()

        assertEquals(CampingStage.IDLE, vm.state.value.stage)
        assertEquals(EndReason.GEAR_LEFT_PARK, vm.state.value.lastEndReason)
        assertEquals(VehicleResult.Success(22f), vehicleState().first)
        assertFalse(sound.playing)
    }

    @Test
    fun `도착 판정 뒤 AI 멘트를 보여주고 읽는다`() {
        narration.reply = "숲 캠핑장은 정보 확인 단계예요."
        val vm = viewModel()
        arriveAt(PlaceType.FOREST)
        vm.start()

        val shown = vm.state.value.narration!!
        assertEquals(NarrationMoment.ARRIVAL, shown.moment)
        assertEquals("숲 캠핑장은 정보 확인 단계예요.", shown.text)
        assertEquals(true, shown.fromAi)
        assertEquals(listOf("숲 캠핑장은 정보 확인 단계예요."), voice.spoken)
        // LLM에는 규칙 엔진이 정한 등급이 사실로 넘어간다
        assertEquals("정보 확인", narration.lastFacts?.get("안내등급"))
    }

    @Test
    fun `AI 멘트가 실패하면 준비된 문장을 읽는다`() {
        narration.reply = null
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()

        val shown = vm.state.value.narration!!
        assertEquals(NarrationMoment.BEDTIME, shown.moment)
        assertEquals(false, shown.fromAi)
        assertEquals(true, shown.text.contains("24도"))
        assertEquals(listOf(shown.text), voice.spoken.takeLast(1))
    }

    @Test
    fun `음성 안내를 끄면 읽지 않는다`() {
        val vm = viewModel()
        vm.toggleVoice()
        vm.goToBedtime()
        vm.startNight()
        assertEquals(emptyList<String>(), voice.spoken.filter { it == vm.state.value.narration?.text })
    }

    @Test
    fun `일어나면 아침 브리핑 멘트를 읽는다`() {
        narration.reply = null
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        vm.simulateWakeTime()
        vm.wakeUp()

        val shown = vm.state.value.narration!!
        assertEquals(NarrationMoment.MORNING, shown.moment)
        assertEquals(true, shown.text.contains("바깥은"))
    }

    @Test
    fun `도착이나 취침 준비에서 그만두면 차량을 건드리지 않고 홈(대기)으로 간다`() {
        val vm = viewModel()
        vm.start()
        vm.cancel()
        assertEquals(CampingStage.IDLE, vm.state.value.stage)
        assertEquals(EndReason.CANCELED, vm.state.value.lastEndReason)

        vm.goToBedtime()
        vm.cancel()
        assertEquals(CampingStage.IDLE, vm.state.value.stage)
        assertEquals(VehicleResult.Success(22f), runBlocking { fake.getTargetTemperature() })
        assertEquals(emptyList<Any>(), vm.state.value.records)
    }

    @Test
    fun `차량 위치로 장소를 찾으면 조회 시각과 함께 판정을 보여준다`() {
        val vm = viewModel()
        arriveAt(PlaceType.FOREST)
        vm.start()
        assertEquals(now, vm.state.value.arrival?.fetchedAt)
        assertEquals(null, vm.state.value.loadingSite)
    }

    @Test
    fun `위치를 찾지 못하면 판정 없이 도착 단계에 머문다 (화면은 다시 찾기 안내)`() {
        val vm = viewModel()
        locationFake.permitted = true
        locationFake.location = LatLng(37.0, 127.0)
        located = null // 서버 실패
        vm.start()
        assertEquals(CampingStage.ARRIVAL_CHECK, vm.state.value.stage)
        assertEquals(false, vm.state.value.locating)
        assertEquals(null, vm.state.value.arrival)
    }

    @Test
    fun `다시 시도는 한 번만 한다`() {
        val vm = viewModel()
        arriveAt(PlaceType.FOREST)
        vm.start()
        vm.retryConditions()
        assertEquals(true, vm.state.value.arrival?.retried)
        now = now.plusMinutes(1)
        vm.retryConditions() // 무시됨
        assertEquals(now.minusMinutes(1), vm.state.value.arrival?.fetchedAt)
    }

    @Test
    fun `취침 준비 2-3 에서 밤 분위기 3-3 으로 가고, 뒤로가기로 한 단계씩 돌아간다`() {
        val vm = viewModel()
        vm.goToBedtime()
        assertEquals(BedtimeStep.SETTINGS, vm.state.value.bedtimeStep)
        vm.goToThemeStep()
        assertEquals(BedtimeStep.THEME, vm.state.value.bedtimeStep)
        vm.back()
        assertEquals(BedtimeStep.SETTINGS, vm.state.value.bedtimeStep)
        vm.back()
        assertEquals(CampingStage.ARRIVAL_CHECK, vm.state.value.stage)
        // 도착 판정은 그대로 남아 있다
        assertEquals(PlaceType.FOREST, vm.state.value.arrival?.site?.placeType)
    }

    @Test
    fun `슬라이더와 일출에 맞추기, 직접 설정`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.setTemperature(21.3f)
        assertEquals(21.5f, vm.state.value.bedtime?.settings?.targetTempC)

        val sunrise = vm.state.value.bedtime!!.sunrise!!
        vm.setSunriseWake(true)
        assertEquals(sunrise.minusMinutes(12), vm.state.value.bedtime?.settings?.wakeAt)
        assertEquals(ai.naru.app.camping.bedtime.WakeBasis.SUNRISE, vm.state.value.bedtime?.settings?.wakeBasis)

        vm.setWakeTime(LocalTime.of(6, 30))
        assertEquals(LocalTime.of(6, 30), vm.state.value.bedtime?.settings?.wakeAt)
        assertEquals(ai.naru.app.camping.bedtime.WakeBasis.MANUAL, vm.state.value.bedtime?.settings?.wakeBasis)
    }

    @Test
    fun `온도별 예상 배터리는 고른 온도 위아래 1도, 기록이 없으면 비어 있다`() {
        val vm = viewModel()
        vm.goToBedtime() // 24°C
        assertEquals(listOf(23f, 24f, 25f), vm.state.value.bedtime?.forecastRows?.map { it.celsius })
        assertEquals(true, vm.state.value.bedtime?.forecastRows?.all { it.forecast == null })
        vm.addSampleRecords()
        assertEquals(true, vm.state.value.bedtime?.forecastRows?.any { it.forecast != null })
    }

    @Test
    fun `밤에 차박 종료를 확인하면 소리를 끄고 설정을 복구한 뒤 홈으로 가고 기록을 남긴다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        assertEquals(true, sound.playing)
        now = now.plusHours(3)

        vm.endNow()

        assertEquals(CampingStage.IDLE, vm.state.value.stage)
        assertEquals(EndReason.USER_ENDED, vm.state.value.lastEndReason)
        assertFalse(sound.playing)
        assertEquals(VehicleResult.Success(22f) to VehicleResult.Success(originalAmbient), vehicleState())
        assertEquals(EndReason.USER_ENDED, vm.state.value.records.single().endReason)
    }

    @Test
    fun `밤을 시작하면 온도를 기록하고, 아침 피드백은 기록에 남아 다음 추천에 반영된다`() {
        val vm = viewModel()
        vm.goToBedtime() // 24°C로 올림
        vm.startNight()
        assertEquals(1, vm.state.value.nightTemps.size)
        assertEquals(19f, vm.state.value.nightTemps.first().cabinC)
        assertEquals(9f, vm.state.value.nightTemps.first().outsideC)

        vm.simulateWakeTime()
        vm.wakeUp()
        vm.setFeedback(ai.naru.app.camping.bedtime.TempFeedback.HOT)
        vm.finishSession()
        assertEquals(ai.naru.app.camping.bedtime.TempFeedback.HOT, vm.state.value.records.single().feedback)

        // 다음 차박: 같은 숲(최저 6°C) → 지난번 24°C가 더웠으니 23°C 추천
        vm.start()
        vm.confirmArrival()
        assertEquals(23f, vm.state.value.bedtime?.recommendation?.celsius)
        assertEquals(ai.naru.app.camping.bedtime.FeedbackHint(24f, ai.naru.app.camping.bedtime.TempFeedback.HOT), vm.state.value.bedtime?.feedbackHint)
    }

    // --- 차량 위치 (이슈 #44) ---

    private val hereConditions = SiteConditions(
        weather = ai.naru.app.camping.arrival.NightWeather(8f, ai.naru.app.camping.arrival.Precipitation.NONE, strongWind = false, maxWindMs = 2f),
        highTides = null,
        sunrise = LocalTime.of(7, 5),
    )

    @Test
    fun `위치 권한이 없으면 위치를 찾지 않고 다시 찾기 안내`() {
        val vm = viewModel()
        vm.start()
        assertEquals(0, locateCalls)
        assertEquals(false, vm.state.value.locating)
        assertEquals(null, vm.state.value.arrival)
    }

    @Test
    fun `시연 지역 근처면 바로 그 장소로 판정한다`() {
        locationFake.permitted = true
        locationFake.location = LatLng(36.5, 126.336)
        val vm = viewModel()
        val beach = runBlocking { DemoSiteRepository().sites() }.first { it.placeType == PlaceType.BEACH }
        located = LocatedConditions(beach, hereConditions)
        vm.start()
        assertEquals(beach.id, vm.state.value.arrival?.site?.id)
        assertEquals(now, vm.state.value.arrival?.fetchedAt)
    }

    @Test
    fun `시연 지역이 아니면 장소 유형을 묻고, 고르면 허용 여부 확인 필요로 판정한다`() {
        locationFake.permitted = true
        locationFake.location = LatLng(37.5665, 126.978)
        located = LocatedConditions(null, hereConditions)
        val vm = viewModel()
        vm.start()
        assertEquals(hereConditions, vm.state.value.hereConditions)
        assertEquals(null, vm.state.value.arrival)

        vm.choosePlaceType(PlaceType.FOREST)
        val arrival = vm.state.value.arrival!!
        assertEquals("현재 위치", arrival.site.name)
        assertEquals(ai.naru.app.camping.arrival.CampingPermission.UNKNOWN, arrival.site.permission)
        assertEquals(ai.naru.app.camping.arrival.ArrivalGrade.CHECK, arrival.assessment.grade)
        assertEquals(null, vm.state.value.hereConditions)
    }

    @Test
    fun `장소 유형을 고른 뒤 늦게 끝난 위치 조회는 화면을 덮어쓰지 않는다`() {
        locationFake.permitted = true
        locationFake.location = LatLng(37.5665, 126.978)
        located = LocatedConditions(null, hereConditions)
        // 두 번째 조회는 끝나지 않고 기다린다
        val gate = kotlinx.coroutines.CompletableDeferred<LocatedConditions?>()
        var calls = 0
        val repo = object : SiteRepository by DemoSiteRepository() {
            override suspend fun conditionsAt(location: LatLng): LocatedConditions? {
                calls++
                return if (calls == 2) gate.await() else located
            }
        }
        val vm = CampingViewModel(fake, repo, sound, alarm, narration, voice, records, intents, speech, locationFake, clock = { now })
        vm.start()
        vm.locate() // 두 번째 조회 시작 (기다리는 중)
        assertEquals(true, vm.state.value.locating)
        // 기다리는 동안 사용자가 근처 야영장을 고른다 (진행 중인 위치 조회는 취소된다)
        vm.choosePlace(NearbyPlace("p1", "솔숲 오토캠핑장", null, PlaceType.FOREST, ai.naru.app.camping.arrival.CampingPermission.ALLOWED, emptyList(), 1.0, 37.0, 127.0))
        val chosen = vm.state.value.arrival?.site?.id
        assertEquals(true, chosen != null)
        gate.complete(null) // 늦게 끝남
        assertEquals(chosen, vm.state.value.arrival?.site?.id)
        assertEquals(false, vm.state.value.locating)
    }

    private val NEARBY_FOR_RECORD = NearbyPlace("777", "솔숲 오토캠핑장", "자동차야영장", PlaceType.FOREST, ai.naru.app.camping.arrival.CampingPermission.ALLOWED, emptyList(), 1.0, 37.51, 127.32)

    private val camp = NearbyPlace("123", "가평 오토캠핑장", "자동차야영장", PlaceType.FOREST, ai.naru.app.camping.arrival.CampingPermission.ALLOWED, listOf("화장실"), 1.2, 37.6, 127.49)

    @Test
    fun `시연 지역이 아니면 근처 야영장을 보여주고, 고르면 그 좌표로 판정한다`() {
        locationFake.permitted = true
        locationFake.location = LatLng(37.58, 127.48)
        located = LocatedConditions(null, hereConditions)
        nearbyResult = listOf(camp)
        val vm = viewModel()
        vm.start()
        assertEquals(listOf(camp), vm.state.value.nearbyPlaces)

        vm.choosePlace(camp)
        val arrival = vm.state.value.arrival!!
        assertEquals(LatLng(37.6, 127.49), locatedAt.last())
        assertEquals("가평 오토캠핑장", arrival.site.name)
        assertEquals("camp-123", arrival.site.id)
        assertEquals(ai.naru.app.camping.arrival.CampingPermission.ALLOWED, arrival.site.permission)
        assertEquals(null, vm.state.value.loadingPlace)
    }

    @Test
    fun `근처 야영장 조회가 실패하면 장소 유형만 묻는다`() {
        locationFake.permitted = true
        locationFake.location = LatLng(37.58, 127.48)
        located = LocatedConditions(null, hereConditions)
        nearbyResult = null
        val vm = viewModel()
        vm.start()
        assertEquals(hereConditions, vm.state.value.hereConditions)
        assertEquals(emptyList<NearbyPlace>(), vm.state.value.nearbyPlaces)
    }

    @Test
    fun `위치를 못 받으면 시연 지역 고르기로 대체한다`() {
        locationFake.permitted = true
        locationFake.location = null
        val vm = viewModel()
        vm.start()
        assertEquals(0, locateCalls)
        assertEquals(false, vm.state.value.locating)
        assertEquals(null, vm.state.value.hereConditions)
        assertEquals(null, vm.state.value.arrival)
    }

    @Test
    fun `현재 위치에서 다시 시도하면 좌표로 다시 조회한다`() {
        locationFake.permitted = true
        locationFake.location = LatLng(37.5665, 126.978)
        located = LocatedConditions(null, SiteConditions(null, null))
        val vm = viewModel()
        vm.start()
        vm.choosePlaceType(PlaceType.LAKE)
        located = LocatedConditions(null, hereConditions)
        vm.retryConditions()
        assertEquals(2, locateCalls)
        assertEquals(true, vm.state.value.arrival?.retried)
        assertEquals(8f, vm.state.value.arrival?.conditions?.weather?.minTempC)
    }

    @Test
    fun `밤부터는 그만두기로 끝나지 않는다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        vm.cancel()
        assertEquals(CampingStage.NIGHT, vm.state.value.stage)
    }

    @Test
    fun `홈 칩용 실내·바깥 온도를 읽는다`() {
        val vm = viewModel()
        assertEquals(19f, vm.state.value.cabinTempC)
        assertEquals(9f, vm.state.value.outsideTempC)
    }

    @Test
    fun `밤을 지나 세션이 끝나면 기록을 남긴다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        now = now.plusHours(9)
        fake.setBatteryPercent(70)
        vm.simulateWakeTime()
        vm.wakeUp()
        vm.finishSession()

        val record = vm.state.value.records.single()
        assertEquals(80, record.nightStartBattery)
        assertEquals(70, record.nightEndBattery)
        assertEquals(9.0, record.nightHours, 0.01)
        assertEquals(24f, record.targetTempC)
        assertEquals(EndReason.WAKE_TIME, record.endReason)
        assertEquals(record, runBlocking { records.load() }.single())
    }

    @Test
    fun `밤 전에 끝난 세션은 기록하지 않는다`() {
        val vm = viewModel()
        vm.goToBedtime()
        fake.setGear(Gear.DRIVE)
        assertEquals(emptyList<Any>(), vm.state.value.records)
    }

    @Test
    fun `밤에 기어가 바뀌어 끝나도 기록하고 이유를 남긴다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        now = now.plusHours(3)
        fake.setGear(Gear.DRIVE)
        assertEquals(EndReason.GEAR_LEFT_PARK, vm.state.value.records.single().endReason)
    }

    @Test
    fun `비슷한 기록이 쌓이면 취침 준비에서 예상 잔량을 보여준다`() {
        val vm = viewModel()
        vm.goToBedtime()
        assertEquals(null, vm.state.value.bedtime?.forecast)

        vm.addSampleRecords()

        val forecast = vm.state.value.bedtime?.forecast
        assertEquals(4, forecast?.basedOn)
        assertEquals(true, forecast!!.lowPercent <= forecast.highPercent)
        vm.clearRecords()
        assertEquals(null, vm.state.value.bedtime?.forecast)
    }

    // --- 발화 해석 ---

    @Test
    fun `제안은 승인 전에는 아무것도 바꾸지 않고, 바꾸기를 누르면 적용한다`() {
        intents.replies += IntentReply("23도로 바꿀까요?", false, listOf(IntentProposal(IntentAction.ADJUST_TEMPERATURE, deltaC = 1f)))
        val vm = viewModel()
        vm.goToBedtime() // 24°C
        vm.ask("조금 더 따뜻하게")

        assertEquals(listOf(ProposedChange.Temperature(24f, 25f)), vm.state.value.assistant.pending)
        assertEquals(24f, vm.state.value.bedtime?.settings?.targetTempC)

        vm.approveChanges()
        assertEquals(25f, vm.state.value.bedtime?.settings?.targetTempC)
        assertEquals("바꿨어요.", vm.state.value.assistant.turns.last().text)
    }

    @Test
    fun `취소하면 그대로 둔다`() {
        intents.replies += IntentReply("숲 테마로 바꿀까요?", false, listOf(IntentProposal(IntentAction.SET_THEME, theme = PlaceType.LAKE)))
        val vm = viewModel()
        vm.goToBedtime()
        vm.ask("호수로")
        vm.rejectChanges()
        assertEquals(PlaceType.FOREST, vm.state.value.bedtime?.settings?.theme)
        assertEquals(emptyList<ProposedChange>(), vm.state.value.assistant.pending)
    }

    @Test
    fun `멀티턴 - 앞선 대화를 함께 보내고, 단계가 바뀌면 지운다`() {
        intents.replies += IntentReply("몇 시에 깨워 드릴까요?", true, emptyList())
        intents.replies += IntentReply("7시 반으로 바꿀까요?", false, listOf(IntentProposal(IntentAction.SET_WAKE_TIME, time = LocalTime.of(7, 30))))
        val vm = viewModel()
        vm.goToBedtime()
        vm.ask("깨워줘")
        vm.ask("7시 반")

        assertEquals(listOf(Turn(TurnRole.USER, "깨워줘"), Turn(TurnRole.ASSISTANT, "몇 시에 깨워 드릴까요?")), intents.histories.last())
        assertEquals(listOf(ProposedChange.WakeTime(LocalTime.of(7, 0), LocalTime.of(7, 30), sunrise = false)), vm.state.value.assistant.pending)

        vm.startNight()
        assertEquals(emptyList<Turn>(), vm.state.value.assistant.turns)
    }

    @Test
    fun `밤에 온도를 승인하면 차량에 적용하고 확인한다`() {
        intents.replies += IntentReply("25도로 바꿀까요?", false, listOf(IntentProposal(IntentAction.SET_TEMPERATURE, celsius = 25f)))
        val vm = viewModel()
        vm.goToBedtime()
        vm.startNight()
        vm.ask("좀 추워")
        vm.approveChanges()

        assertEquals(VehicleResult.Success(25f), runBlocking { fake.getTargetTemperature() })
        assertEquals(ai.naru.app.camping.bedtime.ControlResult.Applied, vm.state.value.temperatureApply)
    }

    @Test
    fun `제안이 규칙 검사에서 모두 걸러지면 바꿀까요라고 묻지 않는다`() {
        intents.replies += IntentReply("24도로 바꿀까요?", false, listOf(IntentProposal(IntentAction.SET_TEMPERATURE, celsius = 24f)))
        val vm = viewModel()
        vm.goToBedtime() // 이미 24°C
        vm.ask("24도로 해줘")
        assertEquals(emptyList<ProposedChange>(), vm.state.value.assistant.pending)
        assertEquals("지금 설정과 같거나 바꿀 수 없는 값이라 그대로 둘게요.", vm.state.value.assistant.turns.last().text)
    }

    @Test
    fun `해석에 실패하면 이해하지 못했다고 안내한다`() {
        val vm = viewModel()
        vm.goToBedtime()
        vm.ask("블라블라")
        assertEquals(true, vm.state.value.assistant.notice?.contains("이해하지 못했어요"))
    }

    @Test
    fun `음성으로 들은 문장을 그대로 해석한다`() {
        intents.replies += IntentReply("23도로 바꿀까요?", false, listOf(IntentProposal(IntentAction.SET_TEMPERATURE, celsius = 23f)))
        speech.result = SpeechEvent.Final("조금 시원하게")
        val vm = viewModel()
        vm.goToBedtime()
        vm.toggleListening()

        assertEquals(Turn(TurnRole.USER, "조금 시원하게"), vm.state.value.assistant.turns.first())
        assertEquals(false, vm.state.value.assistant.listening)
    }

    @Test
    fun `음성 입력을 못 쓰면 글로 입력하라고 안내한다`() {
        speech.result = SpeechEvent.Failed("MIC_ERROR")
        val vm = viewModel()
        vm.goToBedtime()
        vm.toggleListening()
        assertEquals(true, vm.state.value.assistant.notice?.contains("글로 입력"))
    }

    private class FakeIntents : IntentRepository {
        override val available = true
        val replies = ArrayDeque<IntentReply>()
        val histories = mutableListOf<List<Turn>>()
        override suspend fun interpret(utterance: String, history: List<Turn>, context: IntentContext): IntentReply? {
            histories += history
            return replies.removeFirstOrNull()
        }
    }

    private class FakeSpeech : SpeechInput {
        var result: SpeechEvent = SpeechEvent.Ended
        override fun listen(onEvent: (SpeechEvent) -> Unit) = onEvent(result)
        override fun stop() = Unit
        override fun release() = Unit
    }

    private class FakeNarration : NarrationRepository {
        var reply: String? = null
        var lastFacts: Map<String, Any>? = null
        override suspend fun narrate(moment: NarrationMoment, facts: Map<String, Any>): String? {
            lastFacts = facts
            return reply
        }
    }

    private class RecordingVoice : VoiceGuide {
        val spoken = mutableListOf<String>()
        override fun speak(text: String) { spoken += text }
        override fun stop() = Unit
        override fun release() = Unit
    }

    private class RecordingSound : NightSound {
        var playing = false
        override fun play(theme: PlaceType): Boolean { playing = true; return true }
        override fun stop() { playing = false }
    }

    private class RecordingAlarm : MorningAlarm {
        var ringing = false
        override fun start(): Boolean { ringing = true; return true }
        override fun stop() { ringing = false }
    }

    // --- 차량 제어 반영 확인 (fix/control-verify) ---

    /** 가상 시간을 직접 돌리는 디스패처. 0.5초 간격 재조회와 3초 제한을 시험한다 */
    private fun virtualTime(): TestCoroutineScheduler =
        TestCoroutineScheduler().also { Dispatchers.setMain(UnconfinedTestDispatcher(it)) }

    private fun TestCoroutineScheduler.pass(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    @Test
    fun `반영이 늦으면 확인 중, 3초가 지나면 반영 확인 필요, 늦게 반영되면 경고를 지운다`() {
        val time = virtualTime()
        val lag = LaggingVehicleGateway(fake)
        val vm = viewModel(lag)
        vm.goToBedtime()
        lag.holding = true
        vm.startNight()
        time.runCurrent()

        assertEquals(CampingStage.NIGHT, vm.state.value.stage)
        assertEquals(ControlResult.Verifying, vm.state.value.temperatureApply)
        assertEquals(ControlResult.Verifying, vm.state.value.lightApply)

        time.pass(3_100)
        assertEquals(ControlResult.Unverified, vm.state.value.temperatureApply)
        assertEquals(ControlResult.Unverified, vm.state.value.lightApply)
        assertEquals(2, lag.subscribers) // 온도·조명 늦은 반영 감시

        runBlocking { lag.release() }
        time.runCurrent()
        assertEquals(ControlResult.Applied, vm.state.value.temperatureApply)
        assertEquals(ControlResult.Applied, vm.state.value.lightApply)
        assertTrue(vm.state.value.controlAlert.isEmpty())
        assertEquals(0, lag.subscribers) // 반영을 확인하면 구독 해제
    }

    @Test
    fun `반영이 3초 안이면 확인 중을 거쳐 적용 완료`() {
        val time = virtualTime()
        val lag = LaggingVehicleGateway(fake)
        val vm = viewModel(lag)
        vm.goToBedtime()
        lag.holding = true
        vm.startNight()
        time.pass(1_200)
        assertEquals(ControlResult.Verifying, vm.state.value.temperatureApply)

        runBlocking { lag.release() }
        time.pass(500)
        assertEquals(ControlResult.Applied, vm.state.value.temperatureApply)
        assertEquals(0, lag.subscribers)
    }

    @Test
    fun `온도를 연달아 바꾸면 이전 요청이 늦게 반영돼도 최신 요청의 경고를 지우지 못한다`() {
        val time = virtualTime()
        val lag = LaggingVehicleGateway(fake)
        val vm = viewModel(lag)
        vm.goToBedtime()
        lag.holding = true
        vm.startNight() // 24°C (요청 0: 온도, 1: 조명)
        time.pass(3_100)
        vm.adjustNightTemperature(1) // 24.5°C (요청 2)
        time.runCurrent()
        assertEquals(ControlResult.Verifying, vm.state.value.temperatureApply)
        time.pass(3_100)
        assertEquals(ControlResult.Unverified, vm.state.value.temperatureApply)

        runBlocking { lag.releaseOnly(0) } // 이전 요청 24°C만 늦게 반영
        time.runCurrent()
        assertEquals(ControlResult.Unverified, vm.state.value.temperatureApply)

        runBlocking { lag.release() } // 최신 요청 24.5°C 반영
        time.runCurrent()
        assertEquals(ControlResult.Applied, vm.state.value.temperatureApply)
        assertEquals(VehicleResult.Success(24.5f), vehicleState().first)
    }

    @Test
    fun `복구 뒤 밤에 보낸 요청이 늦게 반영되어 값이 달라지면 복구 성공을 유지하지 않는다`() {
        val time = virtualTime()
        val lag = LaggingVehicleGateway(fake)
        val vm = viewModel(lag)
        vm.goToBedtime()
        lag.holding = true
        vm.startNight() // 24°C·테마 조명 요청이 차량에 쌓임 (아직 반영 안 됨)
        time.pass(3_100)

        vm.endNow() // 복구 요청 22°C·원래 조명. 차량 값은 아직 원래 값이라 바로 맞음
        time.runCurrent()
        assertEquals(CampingStage.IDLE, vm.state.value.stage)
        assertEquals(RestoreReport(ControlResult.Applied, ControlResult.Applied), vm.state.value.restore)
        assertEquals(1, lag.subscribers) // 밤 감시는 끝나고 복구 감시만 남음

        // SDK가 순서대로 반영한다고 가정하지 않는다: 복구 요청이 먼저, 밤 요청이 나중에 반영됨
        runBlocking { lag.release(reversed = true) }
        time.runCurrent()
        assertEquals(VehicleResult.Success(24f), vehicleState().first)
        val restore = vm.state.value.restore!!
        assertEquals(ControlResult.Unverified, restore.temperature)
        assertEquals(ControlResult.Unverified, restore.ambient)
        assertTrue(restore.needsManualCheck)

        vm.start() // 새 세션을 시작하면 복구 감시를 끝낸다
        time.runCurrent()
        assertEquals(0, lag.subscribers)
    }

    @Test
    fun `복구 감시는 제한 시간이 지나면 구독을 해제한다`() {
        val time = virtualTime()
        val lag = LaggingVehicleGateway(fake)
        val vm = viewModel(lag)
        vm.goToBedtime()
        vm.startNight()
        vm.endNow()
        time.runCurrent()
        assertEquals(1, lag.subscribers)
        time.pass(ai.naru.app.vehicle.ControlVerify.RESTORE_WATCH_MS + 1)
        assertEquals(0, lag.subscribers)
    }

    @Test
    fun `쉼표 모드가 시작되면 차박 복구 감시를 끝내 쉼표의 조명 변경을 복구 실패로 보지 않는다`() {
        val time = virtualTime()
        val lag = LaggingVehicleGateway(fake)
        val ownership = ai.naru.app.session.SessionOwnershipManager()
        val vm = CampingViewModel(lag, sitesRepo, sound, alarm, narration, voice, records, intents, speech, locationFake, clock = { now }, sessionOwnership = ownership, activeSessionStore = activeStore)
        vm.goToBedtime()
        vm.startNight()
        vm.endNow()
        time.runCurrent()
        assertEquals(1, lag.subscribers)

        assertTrue(ownership.acquire(ai.naru.app.session.SessionOwner.COMMA))
        time.runCurrent()
        assertEquals(0, lag.subscribers)
        runBlocking { lag.setAmbientLight(AmbientLight(on = true, brightness = 15, colorRgb = 0xFFFFFF)) }
        time.runCurrent()
        assertEquals(RestoreReport(ControlResult.Applied, ControlResult.Applied), vm.state.value.restore)
    }
}
