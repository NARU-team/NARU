package ai.naru.app.comma

import ai.naru.app.comma.theme.CommaDimens
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.NaruSecondaryButton
import ai.naru.app.ui.theme.NaruIcons
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Presentation only: CabinEffects remains owned by CommaRoute, outside this screen. */
@Composable
internal fun CommaWakingScreen(ui: RestUiState, actions: RestUiActions, onBack: () -> Unit) {
    if (ui.session.phase != RestPhase.WAKING) return
    val confirmation = wakingConfirmationSeconds(ui.session)
    val canAct = confirmation > 0
    val alarmOnly = ui.isDemo && ui.demoVehicle?.mode == DemoRestMode.ALARM_ONLY
    val countdown = "${confirmation}초 뒤 자동으로 끝나고 원래 설정으로 되돌려요"
    // 알람 경고가 하단 안내 자리를 차지하면 자동 종료 안내는 맨 아래 작은 줄로 옮긴다
    val footnoteText = listOfNotNull(
        countdown.takeIf { ui.alarmTimingWarning != null },
        when {
            ui.isDemo -> "DEMO · 가상 시간 시연 · 실제 휴식 기록 저장 없음"
            ui.isMock -> "모의 차량 데이터 사용 · 배터리 변화량이나 예측을 표시하지 않습니다."
            else -> null
        },
    ).joinToString(" · ")
    val footnote: (@Composable () -> Unit)? =
        if (footnoteText.isEmpty()) null else { { CommaFootnote(footnoteText) } }
    CommaDesignTheme {
        CommaFigmaScreen(
            title = if (ui.isDemo) "[DEMO] 휴식 끝" else "휴식 끝",
            onBack = onBack,
            background = commaMoodBackground(ui.cabin.lighting),
            bottomBar = {
                val warning = ui.alarmTimingWarning
                CommaBottomBar(
                    if (warning != null) CommaNote(warning, CommaNoteKind.WARNING)
                    else CommaNote("더 쉬고 싶으면 늘려 보세요 · $countdown",
                        CommaNoteKind.INFO),
                ) {
                    val buttonModifier = Modifier.heightIn(min = CommaDimens.bottomButtonHeight)
                    NaruSecondaryButton("5분 더", { actions.extend(5) }, buttonModifier, enabled = canAct)
                    NaruSecondaryButton("10분 더", { actions.extend(10) }, buttonModifier, enabled = canAct)
                    NaruPrimaryButton("다 쉬기", actions.finish, buttonModifier, enabled = canAct)
                }
            },
            footnote = footnote,
        ) {
            CommaRingBody(
                ring = { modifier ->
                    // expectedEndMillis is the planned deadline, not nowMillis or the UI entry time.
                    val end = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ui.session.expectedEndMillis))
                    CommaRingCard(
                        fraction = 1f,
                        label = "알람",
                        value = end,
                        caption = "쉴 시간이 끝났어요",
                        modifier = modifier,
                        ringSemantics = Modifier.clearAndSetSemantics {},
                        captionModifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                },
                statusCards = { cardModifier ->
                    CommaStatusCard(NaruIcons.Screen, "화면",
                        if (alarmOnly) "변경 없음" else "천천히 밝아지고 있어요", cardModifier,
                        detail = if (alarmOnly) "알람 전용 · 밝기 변경 안 함" else null)
                    CommaStatusCard(NaruIcons.Alarm, "알람", "울리고 있어요", cardModifier,
                        detail = "기기 알람 음량 설정에 따름")
                    // 모의 데이터에서는 변화량을 보여주지 않는다 (기존 안내 문구와 맞춤)
                    val start = ui.sessionStartBatteryPercent.takeUnless { ui.isMock }
                    val now = ui.vehicle.batteryPercent
                    CommaStatusCard(NaruIcons.Battery,
                        if (start != null && now != null) "${ui.session.plannedMinutes}분 쉬는 동안" else "배터리",
                        when {
                            start != null && now != null -> "배터리 $start → $now%"
                            now != null -> "$now%"
                            else -> "정보 없음"
                        },
                        cardModifier, detail = "실제 SOC 조회값".takeIf { now != null })
                },
            )
        }
    }
}

private val wakingPreview = RestUiState(
    session=RestSession(phase=RestPhase.WAKING,selectedMinutes=30,plannedMinutes=30,
        expectedEndMillis=1_794_700_800_000,confirmationRemainingMillis=25_000),
    vehicle=VehicleState(28f,32f,true,75),cabin=CabinSettings(0.7f,0.15f))
private val wakingPreviewActions=RestUiActions({}, {}, {}, {}, {}, {}, {})

@Preview(name="Waking landscape",widthDp=1100,heightDp=780)
@Preview(name="Waking split",widthDp=560,heightDp=790)
@Preview(name="Waking phone",widthDp=360,heightDp=800)
@Composable
internal fun CommaWakingPreview() { CommaWakingScreen(wakingPreview,wakingPreviewActions,{}) }
