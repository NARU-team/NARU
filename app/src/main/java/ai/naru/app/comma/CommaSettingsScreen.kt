package ai.naru.app.comma

import ai.naru.app.comma.theme.CommaColors
import ai.naru.app.comma.theme.CommaDimens
import ai.naru.app.comma.theme.CommaType
import ai.naru.app.ui.components.CardTone
import ai.naru.app.ui.components.NaruCard
import ai.naru.app.ui.components.NaruChip
import ai.naru.app.ui.components.NaruIconCircle
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.NaruSecondaryButton
import ai.naru.app.ui.components.NaruSegmented
import ai.naru.app.ui.components.naruShadow
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** UI-only convenience; does not alter the timer's accepted 1..180-minute range. */
internal fun stepCommaMinutes(current: Int, direction: Int): Int {
    require(current in 1..180)
    require(direction == -1 || direction == 1)
    return (current + direction * 5).coerceIn(1,180)
}

private fun intentBeforeValue(ui: RestUiState, change: CommaProposedChange): String = when (change) {
    is CommaProposedChange.Duration -> "현재 ${ui.session.selectedMinutes}분 → ${change.minutes}분"
    is CommaProposedChange.TemperatureAbsolute ->
        "현재 ${ui.selectedClimateCelsius?.let { "$it°C" } ?: "추천값"} → ${change.celsius}°C"
    is CommaProposedChange.TemperatureDelta ->
        "현재 ${ui.selectedClimateCelsius?.let { "$it°C" } ?: "추천값"} → ${change.deltaCelsius}°C 조정"
    is CommaProposedChange.Sound -> "현재 ${soundLabel(ui.session.settings.sound)} → ${soundLabel(change.sound)}"
    is CommaProposedChange.Brightness ->
        "현재 ${(ui.session.settings.brightness * 100).toInt()}% → ${change.percent}%"
    is CommaProposedChange.AmbientLight ->
        "현재 ${(ui.session.settings.lighting * 100).toInt()}% → ${change.percent}%"
    is CommaProposedChange.Extension -> "현재 계획 ${ui.session.plannedMinutes}분 → ${change.minutes}분 연장"
}

/** Only settings/home are restyled in phase one; existing session screens stay intact. */
@Composable
fun CommaScreen(ui: RestUiState, actions: RestUiActions, onBack: () -> Unit,
    wakingActions: RestUiActions = actions,
    onFinishedHome: () -> Unit = onBack, onNewRest: () -> Unit = {}) {
    var settingsRequested by rememberSaveable { mutableStateOf(true) }
    var soundRequested by rememberSaveable { mutableStateOf(false) }
    var showIntentInput by rememberSaveable { mutableStateOf(false) }
    var utterance by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(ui.active) { if(ui.active) settingsRequested=false }
    Box(Modifier.fillMaxSize()) {
        when {
            ui.vehicleControl.outcome == ControlOutcome.PENDING -> CommaApplyingScreen(ui, onBack)
            soundRequested -> CommaSoundScreen(ui, actions) { soundRequested = false }
            commaDestination(ui, settingsRequested) == CommaDestination.SETTINGS ->
                CommaSettingsScreen(
                    ui, actions, onBack,
                    onChooseSound = { soundRequested = true },
                    onNaturalLanguage = { showIntentInput = true },
                )
            commaDestination(ui, settingsRequested) == CommaDestination.RESTING -> CommaRestingScreen(ui,actions,onBack)
            commaDestination(ui, settingsRequested) == CommaDestination.WAKING -> CommaWakingScreen(ui,wakingActions,onBack)
            commaDestination(ui, settingsRequested) == CommaDestination.FINISHED -> CommaFinishedScreen(ui,actions.retrySave,actions.submitFeedback,onFinishedHome,onNewRest)
            else -> Column(Modifier.fillMaxSize()) {
                if(!ui.active && !ui.isDemo) TextButton(onClick={settingsRequested=true}) { Text("휴식 설정으로 돌아가기") }
                Box(Modifier.weight(1f)) { LegacyCommaScreen(ui,actions,onBack) }
            }
        }
    }
    if (showIntentInput) {
        AlertDialog(
            onDismissRequest = { showIntentInput = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(28.dp),
            title = { Text("설정 변경 요청") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("연결된 쉼표 서버를 먼저 사용하고, 실패하면 로컬 규칙으로 제안합니다. Gleo AI 연동은 아닙니다.")
                OutlinedTextField(
                    value = utterance,
                    onValueChange = { utterance = it },
                    label = { Text("예: 20분만 쉬고 싶어") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = actions.startSpeechInput,
                        enabled = ui.speechStatus !in setOf(CommaSpeechStatus.LISTENING, CommaSpeechStatus.RECOGNIZING),
                    ) { Text("음성으로 말하기") }
                    if (ui.speechStatus in setOf(CommaSpeechStatus.LISTENING, CommaSpeechStatus.RECOGNIZING)) {
                        TextButton(onClick = actions.stopSpeechInput) { Text("음성 입력 취소") }
                    }
                }
                ui.speechText?.let {
                    Text("인식 중: $it", color = CommaDesign.Muted)
                    LaunchedEffect(it) { utterance = it }
                }
                ui.speechMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                ui.intentResultMessage?.let { Text(it, color = CommaDesign.Muted) }
            } },
            confirmButton = { TextButton(
                enabled = utterance.isNotBlank() && !ui.intentProcessing,
                onClick = { actions.proposeIntent(utterance); showIntentInput = false },
            ) { Text("제안 만들기") } },
            dismissButton = { TextButton(onClick = { showIntentInput = false }) { Text("취소") } },
        )
    }
    ui.pendingIntentProposal?.let { proposal ->
        AlertDialog(
            onDismissRequest = actions.cancelIntent,
            containerColor = Color.White,
            shape = RoundedCornerShape(28.dp),
            title = { Text("변경 내용을 확인하세요") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("요청: ${proposal.utterance}")
                Text("출처: ${when (proposal.source) {
                    CommaProposalSource.LLM_SERVER -> "쉼표 LLM 서버"
                    CommaProposalSource.LOCAL_RULE -> "로컬 규칙"
                    CommaProposalSource.GLEO -> "Gleo"
                    CommaProposalSource.UNAVAILABLE -> "사용 불가"
                }}", color = CommaDesign.Muted)
                Text("변경 예정: ${proposal.description}", fontWeight = FontWeight.Bold)
                proposal.changes.forEach { Text(intentBeforeValue(ui, it), color = CommaDesign.Muted) }
                Text("승인 시 현재 세션 상태와 차량 범위를 다시 검사합니다.")
            } },
            confirmButton = { TextButton(onClick = actions.approveIntent) { Text("승인하고 적용") } },
            dismissButton = { TextButton(onClick = actions.cancelIntent) { Text("취소") } },
        )
    }
}

@Composable
internal fun CommaSettingsScreen(
    ui: RestUiState,
    actions: RestUiActions,
    onBack: () -> Unit,
    onChooseSound: () -> Unit = {},
    onNaturalLanguage: () -> Unit = {},
) {
    var direct by rememberSaveable { mutableStateOf(ui.session.selectedMinutes !in listOf(15,30,45)) }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var previewSound by remember { mutableStateOf<RestSound?>(null) }
    DisposableEffect(previewSound) {
        previewSound?.let(RestAudioCoordinator::playNature)
        onDispose(RestAudioCoordinator::stopNature)
    }
    LaunchedEffect(previewSound) {
        if (previewSound != null) {
            delay(3_000)
            previewSound = null
        }
    }
    val recommendation = recommendClimate(ui.vehicle, ui.history.records)
    val lastRealTemperature = ui.history.records.firstOrNull {
        it.source == RecordSource.REAL && it.targetClimateCelsius != null
    }?.targetClimateCelsius
    val energyForecast = forecastEnergy(
        ui.vehicle.batteryPercent,
        ui.session.selectedMinutes,
        ui.history.records,
        currentOutdoorCelsius = ui.vehicle.outdoorCelsius,
        targetClimateCelsius = recommendation.targetCelsius,
    )
    val select: (Int) -> Unit = { actions.selectMinutes(it) }
    val footnote: (@Composable () -> Unit)? = when {
        ui.isDemo -> {
            {
                CommaFootnote("DEMO 알람 전용: 앱 밝기·음향·가상 공조·조명 변경 없이 타이머만 시작합니다.") {
                    TextButton(onClick = { showHistory = true }) {
                        Text("휴식 기록 ${ui.history.records.size}개 보기", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        ui.isMock -> { { CommaFootnote("모의 차량 데이터 · 실제 공조·차량 조명 제어 없음") } }
        else -> null
    }
    CommaDesignTheme {
        CommaFigmaScreen(
            title = "쉼표 설정",
            onBack = onBack,
            bottomBar = {
                CommaBottomBar(settingsNote(ui)) {
                    if (ui.isDemo) {
                        NaruSecondaryButton("알람만 맞추기", actions.startAlarmOnly,
                            Modifier.heightIn(min = CommaDimens.bottomButtonHeight), enabled = ui.canStartRest)
                    }
                    NaruPrimaryButton("이 설정으로 쉬기", actions.start,
                        Modifier.heightIn(min = CommaDimens.bottomButtonHeight), enabled = ui.canStartRest)
                }
            },
            footnote = footnote,
        ) {
            val panel: @Composable (Modifier) -> Unit = { modifier ->
                CommaSuggestionPanel(
                    ui = ui,
                    headline = recommendation.targetCelsius?.takeIf {
                        ui.capabilities.climate == ControlSupport.SUPPORTED
                    }?.let { "${ui.session.selectedMinutes}분 동안 ${it.celsiusText()}°C로 맞춰 둘게요" }
                        ?: "${ui.session.selectedMinutes}분 휴식 · " + (recommendation.targetCelsius
                            ?.let { "${it.celsiusText()}°C 공조 권장" } ?: recommendation.message),
                    lastRealTemperature = lastRealTemperature,
                    batteryText = when {
                        ui.charging.state == ChargingState.CHARGING -> "현재 충전 중 · 방전 예측과 분리"
                        ui.charging.portConnected == true -> "충전 포트 연결 · 방전 예측과 분리"
                        energyForecast?.confidence == EnergyForecastConfidence.HIGH ->
                            "쉬고 나면 배터리 ${energyForecast.minimumEndPercent}~${energyForecast.maximumEndPercent}%"
                        energyForecast != null ->
                            "참고 · 쉬고 나면 ${energyForecast.minimumEndPercent}~${energyForecast.maximumEndPercent}%"
                        else -> "배터리 예측 기록 부족"
                    },
                    // 배터리를 범위로 보여주는 근거 (실측 횟수와 한계). 예측이 없으면 칩("배터리 예측 기록 부족")만으로
                    // 충분해서 줄을 넣지 않는다: 이 줄 때문에 휴식 시간 카드가 아래로 밀려 잘렸다
                    forecastDetail = energyForecast?.let {
                        val prefix = if (it.confidence == EnergyForecastConfidence.HIGH) "고신뢰도" else "제한적 참고"
                        "$prefix 실측 ${it.sampleCount}회 기준 종료 예상 ${it.minimumEndPercent}~${it.maximumEndPercent}% · ${it.limitation}"
                    },
                    onWarmer = {
                        val range = ui.capabilities.climateTemperatureRange
                        val base = ui.selectedClimateCelsius ?: recommendation.targetCelsius
                        if (range != null && base != null) {
                            actions.selectClimateTarget((base + 1f).coerceAtMost(range.endInclusive))
                        }
                    },
                    onSilent = { actions.configure(ui.session.settings.copy(sound = RestSound.SILENT)) },
                    on45 = { direct = false; select(45) },
                    onNaturalLanguage = onNaturalLanguage,
                    modifier = modifier,
                )
            }
            val timeCard: @Composable (Modifier) -> Unit = { modifier ->
                CommaTimeCard(ui, direct,
                    onPreset = { direct = false; select(it) },
                    onDirect = { direct = true },
                    onStep = { select(stepCommaMinutes(ui.session.selectedMinutes, it)) },
                    onInput = { draft = ui.session.selectedMinutes.toString(); editor = "time" },
                    modifier = modifier)
            }
            val settingRows: @Composable (Modifier) -> Unit = { rowModifier ->
                val climateTarget = ui.selectedClimateCelsius ?: recommendation.targetCelsius
                CommaSettingRow(
                    icon = NaruIcons.Thermometer,
                    label = if (ui.selectedClimateCelsius != null && ui.climateSelectionIsManual) "온도 · 직접 선택" else "온도",
                    value = climateTarget?.let { target ->
                        ui.vehicle.indoorCelsius?.let { "${it.celsiusText()} → ${target.celsiusText()}°C" }
                            ?: "${target.celsiusText()}°C"
                    } ?: "추천 없음",
                    detail = if (ui.isDemo) "DEMO 가상 목표 설정" else when (ui.capabilities.climate) {
                        ControlSupport.SUPPORTED -> null
                        ControlSupport.UNSUPPORTED -> "차량 미지원 · 앱 휴식 계속"
                        ControlSupport.UNKNOWN -> "지원 여부 확인 필요"
                    },
                    onClick = if (ui.capabilities.climate != ControlSupport.UNSUPPORTED) ({ editor = "climate" }) else null,
                    modifier = rowModifier,
                )
                CommaSettingRow(
                    icon = NaruIcons.Screen,
                    label = "화면",
                    value = "${(ui.session.settings.brightness * 100).toInt()}%",
                    detail = null,
                    onClick = { editor = "brightness" },
                    modifier = rowModifier,
                )
                CommaSettingRow(
                    icon = NaruIcons.Sound,
                    label = "소리",
                    value = when (ui.session.settings.sound) {
                        RestSound.SILENT -> "소리 없이"
                        RestSound.SOFT_TONE -> "잔잔한 톤"
                        RestSound.RAIN -> "빗소리"
                        RestSound.OCEAN -> "파도 소리"
                        RestSound.FOREST -> "숲 소리"
                        RestSound.LAKE -> "잔물결 소리"
                    },
                    detail = null,
                    onClick = onChooseSound,
                    modifier = rowModifier,
                )
                CommaSettingRow(
                    icon = NaruIcons.Light,
                    label = "조명",
                    value = "${(ui.session.settings.lighting * 100).toInt()}%",
                    detail = when (ui.capabilities.lighting) {
                        ControlSupport.SUPPORTED -> null
                        ControlSupport.UNSUPPORTED -> "앱 화면만 적용 · 차량 미지원"
                        ControlSupport.UNKNOWN -> "앱 화면 적용 · 차량 지원 확인 필요"
                    },
                    onClick = { editor = "lighting" },
                    modifier = rowModifier,
                )
            }
            CommaTwoColumnBody(
                leftTop = panel,
                leftFill = timeCard,
                rightTitle = "쉬는 동안만 바꿔요",
                rightRows = settingRows,
            )
        }
        if (showHistory) {
            AlertDialog(
                onDismissRequest = { showHistory = false },
                containerColor = Color.White,
                shape = RoundedCornerShape(28.dp),
                text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                    RestHistoryCard(ui.history, true, actions.retrySave)
                } },
                confirmButton = { TextButton(onClick = { showHistory = false }) { Text("닫기") } },
            )
        }
        if(editor!=null) {
            val input=draft.toIntOrNull()
            AlertDialog(
                onDismissRequest={editor=null},
                containerColor = Color.White,
                shape = RoundedCornerShape(28.dp),
                title={Text(when(editor) {"time"->"휴식 시간 직접 입력";"climate"->"공조 온도 선택";"brightness"->"앱 화면 밝기";"lighting"->"앱 무드 조명";else->"앱 사운드"})},
                text={
                    when(editor) {
                        "time" -> OutlinedTextField(draft,{draft=it.filter(Char::isDigit).take(3)},
                            label={Text("1~180분")},singleLine=true,isError=input==null||input !in 1..180,
                            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),
                            supportingText={Text("스테퍼 외에도 1분 단위로 직접 입력할 수 있습니다.")})
                        "climate" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val range = ui.capabilities.climateTemperatureRange
                            val target = ui.selectedClimateCelsius
                                ?: recommendation.targetCelsius
                                ?: range?.start
                            Text("실내 ${ui.vehicle.indoorCelsius?.let { "$it°C" } ?: "정보 없음"} · 외부 ${ui.vehicle.outdoorCelsius?.let { "$it°C" } ?: "정보 없음"}")
                            Text(recommendation.targetCelsius?.let { "규칙 기반 추천 $it°C" } ?: "추천 온도 없음")
                            if (range == null || target == null) {
                                Text("차량이 지원하는 공조 온도 범위를 확인할 수 없습니다.")
                            } else {
                                Text("${if (ui.climateSelectionIsManual) "직접 선택" else "추천 선택"} ${target}°C · 지원 ${range.start}~${range.endInclusive}°C")
                                Slider(
                                    value = target.coerceIn(range.start, range.endInclusive),
                                    onValueChange = { actions.selectClimateTarget((it * 2f).toInt() / 2f) },
                                    valueRange = range,
                                )
                                TextButton(onClick = { actions.selectClimateTarget(null) }) {
                                    Text("추천 온도로 되돌리기")
                                }
                                Text("확인을 누르기 전에는 차량을 제어하지 않습니다.", color = CommaDesign.Muted)
                            }
                        }
                        "brightness" -> Column {
                            Text("${(ui.session.settings.brightness*100).toInt()}% · 휴식 시작 시 앱 창에 적용")
                            Slider(ui.session.settings.brightness,{actions.configure(ui.session.settings.copy(brightness=it))},valueRange=0.05f..1f)
                        }
                        "lighting" -> Column {
                            Text("${(ui.session.settings.lighting*100).toInt()}% · 앱 배경색만 변경")
                            Slider(ui.session.settings.lighting,{actions.configure(ui.session.settings.copy(lighting=it))})
                        }
                        else -> Column {
                            Text("자연음을 선택하면 3초 동안 미리 들려드려요.")
                            listOf(
                                RestSound.SILENT to "소리 없이",
                                RestSound.RAIN to "빗소리",
                                RestSound.OCEAN to "파도 소리",
                                RestSound.FOREST to "숲 소리",
                                RestSound.LAKE to "잔물결 소리",
                                RestSound.SOFT_TONE to "15초 간격의 짧은 톤",
                            ).forEach { (sound, label) ->
                                TextButton(onClick = {
                                    actions.configure(ui.session.settings.copy(sound = sound))
                                    previewSound = sound.takeIf {
                                        it == RestSound.RAIN || it == RestSound.OCEAN || it == RestSound.FOREST ||
                                            it == RestSound.LAKE
                                    }
                                }) {
                                    Text("${if (ui.session.settings.sound == sound) "✓ " else ""}$label")
                                }
                            }
                        }
                    }
                },
                confirmButton={TextButton(
                    enabled = when (editor) {
                        "time" -> input != null && input in 1..180
                        "climate" -> ui.capabilities.climateTemperatureRange != null &&
                            (ui.selectedClimateCelsius ?: recommendation.targetCelsius) != null
                        else -> true
                    },
                    onClick={
                        if(editor=="time"&&input!=null&&input in 1..180) select(input)
                        if(editor=="climate") {
                            if (ui.selectedClimateCelsius == null) actions.selectClimateTarget(null)
                            actions.applySelectedClimate()
                        }
                        editor=null
                    }) {Text(if(editor=="climate") "승인하고 적용" else "확인")}},
                dismissButton={TextButton(onClick={editor=null}) {Text("닫기")}})
        }
    }
}

/** 하단 바 안내: 경고가 있으면 경고를, 없으면 복구 안내를 한 줄로 보여준다. */
private fun settingsNote(ui: RestUiState): CommaNote {
    val alarmWarning = ui.alarmTimingWarning
    return when {
        alarmWarning != null -> CommaNote(alarmWarning, CommaNoteKind.WARNING)
        !ui.canStartRest -> CommaNote(parkingLabel(ui.vehicle.parkingStatus) + " · 상단의 연동/주차 상태 확인을 이용하세요.", CommaNoteKind.INFO)
        !ui.isDemo && (ui.history.pendingCount > 0 || ui.history.error != null) ->
            CommaNote("일부 휴식 기록 저장을 확인해야 합니다.", CommaNoteKind.WARNING)
        else -> CommaNote(COMMA_RESTORE_NOTE)
    }
}

/** 나루 제안 패널: 아이콘 칩 + 제안 문장 → 근거 칩 → 빠른 변경 버튼 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommaSuggestionPanel(
    ui: RestUiState,
    headline: String,
    lastRealTemperature: Float?,
    batteryText: String,
    forecastDetail: String?,
    onWarmer: () -> Unit,
    onSilent: () -> Unit,
    on45: () -> Unit,
    onNaturalLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NaruTheme.colors
    CommaNaruPanel(label = "나루가 제안해요", headline = headline, modifier = modifier) {
        // 근거 칩과 예측 상세 문장은 한 묶음 (칩 사이 간격으로 붙인다)
        Column(verticalArrangement = Arrangement.spacedBy(CommaDimens.chipGap)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(CommaDimens.chipGap),
                verticalArrangement = Arrangement.spacedBy(CommaDimens.chipGap),
            ) {
                ui.vehicle.outdoorCelsius?.let { NaruChip("실외 ${it.celsiusText()}°C", icon = NaruIcons.Wind) }
                lastRealTemperature?.let { NaruChip("지난번 ${it.celsiusText()}°C", icon = NaruIcons.Clock) }
                NaruChip(batteryText, icon = NaruIcons.Battery)
            }
            // 피그마에는 없지만 배터리 범위의 근거라 작은 회색 글자로 남긴다. 휴식 시간 카드가 밀리지 않게 한 줄로 줄인다.
            forecastDetail?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = colors.textTertiary, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CommaDimens.chipGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val buttonModifier = Modifier.heightIn(min = CommaDimens.panelButtonHeight)
            NaruSecondaryButton("더 따뜻하게", onWarmer, buttonModifier,
                enabled = ui.capabilities.climate == ControlSupport.SUPPORTED)
            NaruSecondaryButton("소리 없이", onSilent, buttonModifier)
            NaruSecondaryButton("45분으로", on45, buttonModifier)
            Spacer(Modifier.weight(1f))
            NaruSecondaryButton(if (ui.intentProcessing) "제안 확인 중" else "설정 말하기", onNaturalLanguage,
                buttonModifier, enabled = !ui.intentProcessing)
        }
        ui.intentResultMessage?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
        }
    }
}

/** 휴식 시간 카드: 세그먼트 → 타임라인 → (직접 설정 스테퍼) → 깨우는 시각 */
@Composable
private fun CommaTimeCard(
    ui: RestUiState, direct: Boolean, onPreset: (Int) -> Unit,
    onDirect: () -> Unit, onStep: (Int) -> Unit, onInput: () -> Unit, modifier: Modifier,
) {
    val colors = NaruTheme.colors
    val minutes = ui.session.selectedMinutes
    // NaruCard 대신 카드 모양을 Column에 직접 입힌다: 바깥에서 준 최소 높이가 Column에 닿아야 시각이 바닥에 붙는다
    Column(
        modifier.naruShadow(NaruShapes.card).clip(NaruShapes.card).background(colors.card).padding(CommaDimens.cardPadding),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(CommaDimens.itemGap)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NaruSpacing.small)) {
                NaruIconCircle(NaruIcons.Clock, size = CommaDimens.ICON_CHIP)
                Text("휴식 시간", style = MaterialTheme.typography.titleMedium, color = colors.text)
            }
            // 0 = 직접 설정
            CommaSegmented(
                options = listOf(15, 30, 45, 0),
                selected = if (direct) 0 else minutes,
                label = { if (it == 0) "직접 정하기 ›" else "${it}분" },
                onSelect = { if (it == 0) onDirect() else onPreset(it) },
                modifier = Modifier.fillMaxWidth(),
            )
            Column(verticalArrangement = Arrangement.spacedBy(CommaDimens.chipGap)) {
                Box(
                    Modifier.fillMaxWidth().height(CommaDimens.timelineHeight).clip(NaruShapes.pill)
                        .background(Brush.horizontalGradient(listOf(
                            colors.accent.copy(alpha = CommaColors.TIMELINE_START_ALPHA), colors.accent))),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    // 직접 설정일 때는 스테퍼 사용법을 이 자리에 보여준다 (카드 높이를 늘리지 않으려고)
                    Text(if (direct) "±5분 조절 · 시간을 누르면 1~180분 직접 입력" else "지금 쉬기 시작",
                        style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
                    Text("${minutes}분 뒤 깨워 드려요", style = MaterialTheme.typography.labelMedium, color = colors.accent)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            // 직접 설정 스테퍼는 깨우는 시각 왼쪽 빈자리에 둔다: 가로 창에서도 시각이 스크롤 없이 보이게
            Column(verticalArrangement = Arrangement.spacedBy(CommaDimens.chipGap)) {
                if (direct) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CommaDimens.chipGap)) {
                        CommaStepButton("−", { onStep(-1) }, enabled = minutes > 1, description = "휴식 시간 5분 줄이기")
                        CommaStepButton("${minutes}분", onInput, description = "휴식 시간 직접 입력")
                        CommaStepButton("+", { onStep(1) }, enabled = minutes < 180, description = "휴식 시간 5분 늘리기")
                    }
                }
                Text("이때 깨워 드려요", style = MaterialTheme.typography.bodyLarge, color = colors.textTertiary)
            }
            Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ui.nowMillis + minutes * 60_000L)),
                style = CommaType.clock, color = colors.text, maxLines = 1)
        }
    }
}

@Composable
internal fun CommaHomeScreen(ui:RestUiState,onEnter:()->Unit) {
    CommaDesignTheme {
        Column(Modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement=Arrangement.spacedBy(20.dp)) {
            Text(if(ui.isDemo)"[DEMO] 나루" else "나루",style=MaterialTheme.typography.titleLarge)
            Text("어떻게 쉬어 갈까요?",style=MaterialTheme.typography.headlineLarge)
            Text("${if(ui.isDemo) "DEMO 가상 차량" else "모의 차량 데이터"} · 배터리 ${ui.vehicle.batteryPercent?.let{"$it%"}?:"정보 없음"}",
                color=CommaDesign.Muted)
            Surface(Modifier.widthIn(max=760.dp).fillMaxWidth(),
                shape=RoundedCornerShape(24.dp),color=Color.White,shadowElevation=3.dp) {
                Column {
                    Box(Modifier.fillMaxWidth().height(160.dp).background(CommaDesign.Warm),
                        contentAlignment=Alignment.Center) {
                        CommaFallbackIcon(CommaGlyph.CLOCK,Modifier.size(88.dp),CommaDesign.Ink)
                    }
                    Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        Text("쉼표 모드",style=MaterialTheme.typography.labelLarge)
                        Text("잠깐 쉬기",style=MaterialTheme.typography.headlineLarge)
                        Text("15분에서 45분, 짧은 낮잠과 대기 시간 · 직접 설정 가능")
                        ui.history.records.firstOrNull()?.let {
                            Text("최근 휴식 ${it.elapsedMillis/60_000}분",color=CommaDesign.Muted)
                        }
                        CommaButton("쉼표 모드 시작하기",onEnter,Modifier.align(Alignment.End),filled=true)
                    }
                }
            }
            Text("현재는 앱 화면·무드 조명·톤만 적용합니다. 실제 차량은 제어하지 않습니다.",color=CommaDesign.Muted)
        }
    }
}
