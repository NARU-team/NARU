package ai.naru.app.comma

import ai.naru.app.comma.theme.CommaDimens
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.NaruSecondaryButton
import ai.naru.app.ui.theme.NaruIcons
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** RESTING only. All time and cabin values come from the existing ViewModel snapshot. */
@Composable
internal fun CommaRestingScreen(ui: RestUiState, actions: RestUiActions, onBack: () -> Unit) {
    if (ui.session.phase != RestPhase.RESTING) return
    val alarmOnly = ui.isDemo && ui.demoVehicle?.mode == DemoRestMode.ALARM_ONLY
    val indoor = ui.vehicle.indoorCelsius?.let { "${it.celsiusText()}°C" }
    val target = ui.selectedClimateCelsius
    // "맞춰 뒀어요"는 차량 응답으로 적용을 확인했을 때만 쓴다 (공조 유지 성공을 뜻하지는 않는다)
    val climateApplied = ui.vehicleControl.outcome == ControlOutcome.SUCCESS && target != null
    val footnote: (@Composable () -> Unit)? = when {
        ui.isDemo -> { { CommaFootnote("DEMO · 가상 시간 시연 · 실제 기록 저장 없음") } }
        ui.isMock -> { { CommaFootnote("모의 차량 데이터 · 실제 공조·차량 조명 제어 없음") } }
        else -> null
    }
    CommaDesignTheme {
        CommaFigmaScreen(
            title = if (ui.isDemo) "[DEMO] 휴식 중" else "휴식 중",
            onBack = onBack,
            background = commaMoodBackground(ui.cabin.lighting),
            bottomBar = {
                CommaBottomBar(
                    CommaNote(
                        if (alarmOnly) "알람 전용: 앱 밝기·음향 및 가상 공조·조명을 변경하지 않습니다."
                        else "끝나기 30초 전부터 화면이 밝아지고, 끝나면 원래 설정으로 되돌려요",
                        CommaNoteKind.INFO,
                    ),
                ) {
                    val buttonModifier = Modifier.heightIn(min = CommaDimens.bottomButtonHeight)
                    NaruSecondaryButton("5분 더", { actions.extend(5) }, buttonModifier)
                    NaruPrimaryButton("그만 쉬기", actions.finishResting, buttonModifier)
                }
            },
            footnote = footnote,
        ) {
            val statusCards: @Composable (Modifier) -> Unit = { cardModifier ->
                CommaStatusCard(
                    NaruIcons.Thermometer,
                    label = if (target != null) indoor?.let { "실내 $it" } ?: "실내" else "실내",
                    value = when {
                        climateApplied -> "${target!!.celsiusText()}°C로 맞춰 뒀어요"
                        target != null -> "${target.celsiusText()}°C로 맞춰 두는 중"
                        else -> indoor ?: "정보 없음"
                    },
                    // 적용을 확인했어도 쉬는 동안 유지되는지는 확인하지 않는다 (기존 안내 유지)
                    detail = "공조 유지 여부 미확인",
                    modifier = cardModifier,
                )
                CommaStatusCard(NaruIcons.Sound, "소리", soundLabel(ui.cabin.sound), cardModifier)
                CommaStatusCard(NaruIcons.Battery, "배터리",
                    ui.vehicle.batteryPercent?.let { "$it%" } ?: "정보 없음", cardModifier)
            }
            CommaRingBody(ring = { RestingTimer(ui, it) }, statusCards = statusCards)
        }
    }
}

/** 남은 시간 링: 남은 비율만큼 파란 호 + 남은 시간 */
@Composable
private fun RestingTimer(ui: RestUiState, modifier: Modifier) {
    val fraction = restingRemainingFraction(ui.session)
    val seconds = (ui.session.remainingMillis.coerceAtLeast(0) + 999) / 1000
    val remaining = String.format(Locale.getDefault(), "%02d:%02d", seconds / 60, seconds % 60)
    val end = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ui.session.expectedEndMillis))
    CommaRingCard(
        fraction = fraction,
        label = "남은 시간",
        value = remaining,
        caption = "${if (ui.isDemo) "가상 " else ""}${end}에 깨워 드려요",
        modifier = modifier,
        ringSemantics = Modifier.semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            contentDescription = "남은 휴식 시간 $remaining"
        },
    )
}

private val restingPreviewState = RestUiState(
    session=RestSession(phase=RestPhase.RESTING,selectedMinutes=30,plannedMinutes=30,
        remainingMillis=1_104_000,expectedEndMillis=1_794_700_800_000),
    vehicle=VehicleState(28f,32f,true,75))
private val restingPreviewActions = RestUiActions({}, {}, {}, {}, {}, {}, {})

@Preview(name="Resting landscape",widthDp=1100,heightDp=780)
@Preview(name="Resting split",widthDp=560,heightDp=790)
@Preview(name="Resting phone",widthDp=360,heightDp=800)
@Composable
internal fun CommaRestingPreview() {
    CommaRestingScreen(restingPreviewState,restingPreviewActions,{})
}
