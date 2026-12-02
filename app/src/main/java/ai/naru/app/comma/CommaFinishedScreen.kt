package ai.naru.app.comma

import ai.naru.app.comma.theme.CommaColors
import ai.naru.app.comma.theme.CommaDimens
import ai.naru.app.comma.theme.CommaType
import ai.naru.app.ui.components.NaruIconCircle
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.NaruSecondaryButton
import ai.naru.app.ui.components.naruShadow
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date
import java.util.Locale

/** Read-only completion projection. No finish/restore/save effects on composition or reentry. */
@Composable
internal fun CommaFinishedScreen(
    ui: RestUiState,
    onRetry: () -> Unit,
    onSubmitFeedback: (String, Int, TemperatureFeedback) -> Unit,
    onHome: () -> Unit,
    onNewRest: () -> Unit,
) {
    if (ui.session.phase != RestPhase.FINISHED) return
    val record = ui.session.completed
    val restoration = ui.session.restoration ?: RestorationReport()
    var satisfaction by rememberSaveable(record?.id) { mutableIntStateOf(0) }
    var temperatureFeedback by rememberSaveable(record?.id) { mutableStateOf<TemperatureFeedback?>(null) }
    var feedbackSubmitted by rememberSaveable(record?.id) { mutableStateOf(false) }
    var restorationExpanded by rememberSaveable(record?.id) { mutableStateOf(false) }
    val restorationItems = listOf(
        "공조 전원" to restoration.hvacPower,
        "공조 온도" to restoration.climateTemperature,
        "조명" to restoration.ambientLight,
        "화면 밝기" to restoration.screenBrightness,
        "자연음" to restoration.natureSound,
        "알람" to restoration.alarm,
    )
    val attention = restorationItems.filter { (_, outcome) ->
        outcome in setOf(RestorationOutcome.FAILURE, RestorationOutcome.UNKNOWN, RestorationOutcome.MANUAL_CHECK)
    }
    val saveIssue = ui.history.pendingCount > 0 || ui.history.error != null
    val excludedFromPersonalization = ui.isDemo || ui.isMock

    // 저장을 요청한 뒤 떠날 곳. null이면 아직 요청 전
    var pendingExit by rememberSaveable(record?.id) { mutableStateOf<FinishedExit?>(null) }
    var saveResult by rememberSaveable(record?.id) { mutableStateOf<Boolean?>(null) }
    val alreadySubmitted = feedbackSubmitted || record?.feedbackSubmittedAt != null
    val showFeedback = !excludedFromPersonalization && !alreadySubmitted
    val latestUi by rememberUpdatedState(ui)
    val leave: (FinishedExit) -> Unit = { if (it == FinishedExit.HOME) onHome() else onNewRest() }
    // 피그마처럼 따로 저장 버튼 없이, 화면을 떠나는 버튼을 누를 때 둘 다 골랐으면 저장한다.
    // 저장할 게 있으면 Room 갱신을 확인한 뒤 결과를 짧게 보여주고 떠난다.
    val exitWithFeedback: (FinishedExit) -> Unit = { exit ->
        val feedback = finishedFeedbackToSubmit(record?.id, showFeedback, satisfaction, temperatureFeedback)
        if (feedback == null) {
            leave(exit)
        } else {
            onSubmitFeedback(feedback.sessionId, feedback.satisfaction, feedback.temperature)
            feedbackSubmitted = true
            pendingExit = exit
        }
    }
    pendingExit?.let { exit ->
        LaunchedEffect(exit) {
            val id = record?.id
            if (saveResult == null && id != null) {
                saveResult = withTimeoutOrNull(FinishedFeedbackTiming.SAVE_WAIT_MILLIS) {
                    snapshotFlow { finishedFeedbackSaved(latestUi.history.records, id) }.first { it }
                } ?: false
            }
            delay(FinishedFeedbackTiming.NOTICE_MILLIS)
            leave(exit)
        }
    }
    val feedbackHint = if (showFeedback) finishedFeedbackHint(satisfaction, temperatureFeedback) else null

    CommaDesignTheme {
        CommaFigmaScreen(
            title = if (ui.isDemo) "[DEMO] 쉼표 종료" else "쉼표 종료",
            onBack = onHome,
            bottomBar = {
                val leaving = pendingExit != null
                val actions: @Composable RowScope.() -> Unit = {
                    val buttonModifier = Modifier.heightIn(min = CommaDimens.bottomButtonHeight)
                    NaruSecondaryButton("새로운 휴식 설정", { exitWithFeedback(FinishedExit.NEW_REST) }, buttonModifier,
                        enabled = !leaving)
                    NaruPrimaryButton("완료", { exitWithFeedback(FinishedExit.HOME) }, buttonModifier, enabled = !leaving)
                }
                if (showFeedback) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = CommaDimens.bottomButtonHeight),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(NaruSpacing.gap),
                    ) {
                        // 안내는 피드백 줄 바로 아래, 하단 안내 문구와 같은 톤으로
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CommaDimens.textGap)) {
                            FeedbackRow(
                                temperatureFeedback, { temperatureFeedback = it },
                                satisfaction, { satisfaction = it },
                                Modifier.fillMaxWidth(),
                            )
                            feedbackHint?.let { CommaNoteLine(CommaNote(it, CommaNoteKind.INFO)) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(NaruSpacing.small), content = actions)
                    }
                } else {
                    CommaBottomBar(
                        when {
                            // 저장 요청 후: Room 갱신을 확인하기 전에는 저장했다고 말하지 않는다
                            leaving && saveResult == null -> CommaNote("피드백을 저장하는 중이에요", CommaNoteKind.INFO)
                            leaving && saveResult == false ->
                                CommaNote("피드백을 저장하지 못했어요", CommaNoteKind.WARNING)
                            leaving || record?.feedbackSubmittedAt != null ||
                                (record != null && finishedFeedbackSaved(ui.history.records, record.id)) ->
                                CommaNote("피드백을 저장했어요", CommaNoteKind.CHECK)
                            else -> CommaNote("새 휴식은 설정 화면에서 시작해요. 저장 중인 이전 기록은 유지돼요",
                                CommaNoteKind.INFO)
                        },
                        actions,
                    )
                }
            },
            footnote = ui.demoVehicle?.let { virtual ->
                {
                    CommaFootnote(
                        "DEMO 가상 차량 복구: ${if (virtual.restored) "완료" else "대기"} · 실제 차량 아님 · " +
                            if (virtual.mode == DemoRestMode.ALARM_ONLY) "알람 전용 · 설정 변경 없음" else "가상 설정 적용 휴식",
                    )
                }
            },
        ) {
            FinishedBanner(record, ui.session.plannedMinutes, attention.size)
            val cards: @Composable (Modifier) -> Unit = { cardModifier ->
                TemperatureCard(record, cardModifier)
                BatteryCard(record, excludedFromPersonalization, cardModifier)
                RestorationCard(attention, { restorationExpanded = true }, cardModifier)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                if (maxHeight > maxWidth) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(CommaDimens.columnGap),
                    ) { cards(Modifier.fillMaxWidth()) }
                } else {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(CommaDimens.columnGap)) {
                        cards(Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            if (saveIssue) {
                // 기록 저장 문제는 하단 바 대신 카드 아래 한 줄 경고로 보여준다
                CommaBottomBar(
                    CommaNote(
                        "기록 저장을 확인하지 못했어요 · ${finishedSaveStatus(ui)}" +
                            if (ui.history.pendingCount > 0) " · 미저장 ${ui.history.pendingCount}개" else "",
                        CommaNoteKind.WARNING,
                    ),
                ) {
                    CommaTonalButton("다시 확인", onRetry, Modifier.heightIn(min = CommaDimens.panelButtonHeight))
                }
            }
        }
        if (restorationExpanded) {
            AlertDialog(
                onDismissRequest = { restorationExpanded = false },
                confirmButton = { TextButton(onClick = { restorationExpanded = false }) { Text("닫기") } },
                title = { Text("설정 복구 결과") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(CommaDimens.itemGap)) {
                        RestorationRow("공조 전원", restoration.hvacPower, "백업값 요청 후 실제 전원 상태 재조회 기준")
                        RestorationRow("공조 목표 온도", restoration.climateTemperature, "백업 온도 요청 후 실제 목표 온도 재조회 기준")
                        RestorationRow("차량 앰비언트 조명", restoration.ambientLight, "켜짐·밝기·색상 재조회 기준")
                        RestorationRow("화면 밝기", restoration.screenBrightness, "앱 창 원래 밝기 복구 상태")
                        RestorationRow("자연음", restoration.natureSound, "플레이어 중단과 오디오 자원 해제 상태")
                        RestorationRow("알람", restoration.alarm, "예약 취소·재생 중단·오디오 포커스 반환 상태")
                    }
                },
            )
        }
    }
}

/** 위 배너: "N분 쉬었어요" + 언제부터 언제까지 + 되돌리기 결과, 오른쪽 완료 체크 */
@Composable
private fun FinishedBanner(record: RestRecord?, plannedMinutes: Int, attentionCount: Int) {
    val colors = NaruTheme.colors
    val time = SimpleDateFormat("HH:mm", Locale.getDefault())
    val elapsed = record?.elapsedMillis?.coerceAtLeast(0)
    val title = elapsed?.let {
        val minutes = it / 60_000
        val seconds = it / 1000 % 60
        if (seconds == 0L) "${minutes}분 쉬었어요" else "${minutes}분 ${seconds}초 쉬었어요"
    } ?: "휴식 기록을 확인하지 못했어요"
    val restored = if (attentionCount == 0) "바꿨던 설정은 원래대로 되돌렸어요" else "확인이 필요한 설정이 ${attentionCount}개 있어요"
    val reason = record?.let {
        when (it.reason) {
            EndReason.TIMER -> "시간 종료"
            EndReason.MANUAL -> "직접 종료"
            EndReason.VIEWMODEL_CLEARED -> "화면 수명 종료"
            EndReason.DRIVING -> "주행 신호 확인으로 종료"
        }
    } ?: "종료 사유 확인 불가"
    Row(
        Modifier.fillMaxWidth().naruShadow(NaruShapes.card).clip(NaruShapes.card)
            .background(colors.card)
            .background(Brush.verticalGradient(listOf(colors.morningBanner, colors.morningBanner.copy(alpha = 0.4f))))
            .padding(horizontal = NaruSpacing.card, vertical = CommaDimens.cardPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CommaDimens.columnGap),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CommaDimens.textGap)) {
            Text(title, style = CommaType.bannerTitle, color = colors.text,
                modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite })
            Text(
                record?.let { "${time.format(Date(it.startedAt))}부터 ${time.format(Date(it.endedAt))}까지 쉬었고, $restored" } ?: restored,
                style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary,
            )
            Text("확인 대기 시간 제외 · 계획 ${record?.plannedMinutes ?: plannedMinutes}분(연장 포함) · $reason",
                style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
        }
        Box(Modifier.size(CommaDimens.doneCircle).clip(NaruShapes.pill).background(colors.card),
            contentAlignment = Alignment.Center) {
            Icon(NaruIcons.Check, contentDescription = null, tint = CommaColors.restDone,
                modifier = Modifier.size(CommaDimens.doneIcon))
        }
    }
}

/** 쉼표 종료 화면을 떠나는 곳 */
private enum class FinishedExit { HOME, NEW_REST }

/** 결과 카드 공통 틀: 아이콘 + 이름 → 큰 값 → (내용) … 아래 한 줄 */
@Composable
private fun FinishedCard(
    icon: @Composable () -> Unit,
    label: String,
    value: String,
    bottom: String?,
    modifier: Modifier,
    attention: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val colors = NaruTheme.colors
    var m = modifier.naruShadow(NaruShapes.card).clip(NaruShapes.card)
        .background(if (attention) colors.warningCard else colors.card)
    if (attention) m = m.border(CommaDimens.selectedBorder, colors.danger, NaruShapes.card)
    Column(m.padding(CommaDimens.cardPadding), verticalArrangement = Arrangement.SpaceBetween) {
        Column(verticalArrangement = Arrangement.spacedBy(CommaDimens.itemGap)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NaruSpacing.small)) {
                icon()
                Text(label, style = MaterialTheme.typography.titleMedium,
                    color = if (attention) colors.danger else colors.text)
            }
            Text(value, style = CommaType.bigValue, color = colors.text)
            content()
        }
        bottom?.let {
            Spacer(Modifier.height(CommaDimens.itemGap))
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
    }
}

/** 실내 온도: 시작·끝 두 값만 기록되므로 그래프 없이 두 값만 보인다 (docs/comma-design-todo.md) */
@Composable
private fun TemperatureCard(record: RestRecord?, modifier: Modifier) {
    val start = record?.startIndoorCelsius
    val end = record?.endIndoorCelsius
    FinishedCard(
        icon = { CommaIconChip(NaruIcons.Thermometer) },
        label = "실내 온도",
        value = if (start != null && end != null) "${start.celsiusText()} → ${end.celsiusText()}°C" else "측정 정보 없음",
        bottom = if (start != null && end != null) "휴식 시작과 끝에 잰 값이에요" else null,
        modifier = modifier,
    ) {
        record?.targetClimateCelsius?.let {
            Text("목표 ${it.celsiusText()}°C", style = MaterialTheme.typography.labelMedium,
                color = NaruTheme.colors.textTertiary)
        }
    }
}

/** 배터리: 끝난 시점 실측 잔량과 시작 대비 변화 (예측이 아닌 실측값) */
@Composable
private fun BatteryCard(record: RestRecord?, excluded: Boolean, modifier: Modifier) {
    val colors = NaruTheme.colors
    val start = record?.startBatteryPercent
    val end = record?.endBatteryPercent
    FinishedCard(
        icon = { NaruIconCircle(NaruIcons.Battery, size = CommaDimens.ICON_CHIP) },
        label = "배터리",
        value = end?.let { "$it%" } ?: "측정 정보 없음",
        bottom = when {
            excluded -> "DEMO·Mock 기록은 개인화 추천에서 제외합니다."
            start != null && end != null -> "다음에 추천할 때 참고할게요"
            else -> null
        },
        modifier = modifier,
    ) {
        if (end != null) {
            LinearProgressIndicator(
                progress = { end.coerceIn(0, 100) / 100f },
                modifier = Modifier.fillMaxWidth().height(CommaDimens.progressHeight).clip(NaruShapes.pill),
                color = colors.accent, trackColor = colors.track,
            )
        }
        if (start != null && end != null) {
            val minutes = (record.elapsedMillis.coerceAtLeast(0) / 60_000)
            val diff = start - end
            Text(
                when {
                    diff > 0 -> "${minutes}분 동안 ${diff}% 썼어요 ($start → $end%)"
                    diff < 0 -> "${minutes}분 동안 ${-diff}% 늘었어요 ($start → $end%)"
                    else -> "${minutes}분 동안 변화 없음 ($start → $end%)"
                },
                style = MaterialTheme.typography.labelMedium, color = colors.textTertiary,
            )
        }
    }
}

/** 되돌리기: 확인이 필요한 항목이 있으면 빨간 카드로 이름을 보여주고, 상세는 다이얼로그 */
@Composable
private fun RestorationCard(
    attention: List<Pair<String, RestorationOutcome>>,
    onDetail: () -> Unit,
    modifier: Modifier,
) {
    val colors = NaruTheme.colors
    val needsCheck = attention.isNotEmpty()
    FinishedCard(
        icon = {
            if (needsCheck) {
                Box(Modifier.size(CommaDimens.ICON_CHIP.dp).clip(NaruShapes.pill).background(colors.warningIconCircle),
                    contentAlignment = Alignment.Center) {
                    Icon(NaruIcons.Light, contentDescription = null, tint = colors.danger,
                        modifier = Modifier.size(CommaDimens.chipIcon))
                }
            } else CommaIconChip(NaruIcons.Light)
        },
        label = "되돌리기",
        value = when (attention.size) {
            0 -> "모두 되돌렸어요"
            1 -> "${attention[0].first} 확인이 필요해요"
            else -> "${attention.size}개 확인이 필요해요"
        },
        bottom = if (needsCheck) "차량에서 직접 확인해 주세요" else null,
        modifier = modifier,
        attention = needsCheck,
    ) {
        attention.forEach { (name, outcome) ->
            Text("$name · ${restorationLabel(outcome)}", style = MaterialTheme.typography.labelMedium,
                color = if (outcome == RestorationOutcome.FAILURE) colors.danger else colors.textSecondary)
        }
        TextButton(onClick = onDetail, contentPadding = PaddingValues(0.dp)) {
            Text("상세 보기", style = MaterialTheme.typography.labelMedium, color = colors.accent)
        }
    }
}

/** 하단 피드백: 온도 3단계 + 만족도 1~5 (만족도는 submitFeedback에 필요해서 남김). 저장은 하단 버튼이 맡는다. */
@Composable
private fun FeedbackRow(
    temperature: TemperatureFeedback?,
    onTemperature: (TemperatureFeedback?) -> Unit,
    satisfaction: Int,
    onSatisfaction: (Int) -> Unit,
    modifier: Modifier,
) {
    val colors = NaruTheme.colors
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CommaDimens.itemGap),
    ) {
        Text("온도는 어땠나요?", style = MaterialTheme.typography.bodyLarge, color = colors.text, maxLines = 1)
        CommaSegmented(
            options = listOf<TemperatureFeedback?>(
                TemperatureFeedback.TOO_COLD, TemperatureFeedback.COMFORTABLE, TemperatureFeedback.TOO_WARM),
            selected = temperature,
            label = {
                when (it) {
                    TemperatureFeedback.TOO_COLD -> "추웠어요"
                    TemperatureFeedback.COMFORTABLE -> "딱 좋았어요"
                    TemperatureFeedback.TOO_WARM -> "더웠어요"
                    null -> ""
                }
            },
            onSelect = onTemperature,
            modifier = Modifier.weight(3f),
        )
        Text("만족도", style = MaterialTheme.typography.bodyLarge, color = colors.text, maxLines = 1)
        CommaSegmented(
            options = (1..5).toList(),
            selected = satisfaction,
            label = { "$it" },
            onSelect = onSatisfaction,
            modifier = Modifier.weight(2f),
        )
    }
}

@Composable
private fun RestorationRow(title: String, outcome: RestorationOutcome, detail: String) {
    val colors = NaruTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(CommaDimens.textGap)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.text)
        Text(restorationLabel(outcome), fontWeight = FontWeight.Bold,
            color = if (outcome == RestorationOutcome.FAILURE) colors.danger else colors.text)
        Text(detail, style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
    }
    HorizontalDivider(color = colors.track)
}

private val finishedPreview=RestUiState(
    session=RestSession(phase=RestPhase.FINISHED,selectedMinutes=30,plannedMinutes=30,
        completed=RestRecord("preview",1_794_700_800_000,1_794_702_600_000,30,1_800_000,EndReason.TIMER),
        restoration=RestorationReport(appSettings=RestorationOutcome.SUCCESS)),
    history=RestHistoryState(pendingCount=1))

@Preview(name="Finished landscape",widthDp=1100,heightDp=780)
@Preview(name="Finished split",widthDp=560,heightDp=790)
@Preview(name="Finished phone",widthDp=360,heightDp=800)
@Composable
internal fun CommaFinishedPreview() {CommaFinishedScreen(finishedPreview,{},{ _, _, _ -> },{},{})}
