package ai.naru.app.ui.camping

import ai.naru.app.ui.components.naruShadow
import ai.naru.app.camping.AssistantState
import ai.naru.app.camping.BedtimeState
import ai.naru.app.camping.TempForecast
import ai.naru.app.camping.bedtime.BedtimeTexts
import ai.naru.app.camping.bedtime.FeedbackRules
import ai.naru.app.camping.bedtime.WakeBasis
import ai.naru.app.camping.intent.TurnRole
import ai.naru.app.camping.night.NightThresholds
import ai.naru.app.ui.components.NaruBottomBar
import ai.naru.app.ui.components.NaruCard
import ai.naru.app.ui.components.NaruSkeleton
import ai.naru.app.ui.components.NaruSkeletonCard
import ai.naru.app.ui.components.NaruIconCircle
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.NaruStepHeader
import ai.naru.app.ui.components.NaruSwitch
import ai.naru.app.ui.theme.FigmaFrame
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import ai.naru.app.ui.theme.Pretendard
import ai.naru.app.camping.bedtime.SuggestionChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.LaunchedEffect
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** 취침 준비 2/3에서 누를 수 있는 동작 */
data class BedtimeScreenActions(
    val onBack: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onSetTemperature: (Float) -> Unit = {},
    val onSetSunriseWake: (Boolean) -> Unit = {},
    val onSetWakeTime: (LocalTime) -> Unit = {},
    val onNext: () -> Unit = {},
    /** 나루 제안 요청 버튼 (이슈 #92) */
    val onChip: (SuggestionChip) -> Unit = {},
    val assistant: AssistantActions = AssistantActions(),
)

private val hhmm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 피그마 v3 "취침 준비 2/3" (이슈 #37 → #92). 나루 제안 패널 → 온도 카드 + 기상 카드 → 하단.
 * 값은 피그마 px ÷ 2. 기록이 부족하면 예상 잔량 숫자 대신 "기록 부족" (AGENTS 5장).
 */
@Composable
fun BedtimeScreen(
    bedtime: BedtimeState?,
    minTempC: Float?,
    batteryPercent: Int?,
    cabinTempC: Float?,
    assistant: AssistantState,
    actions: BedtimeScreenActions,
    modifier: Modifier = Modifier,
) {
    FigmaFrame(modifier = modifier.fillMaxSize().background(NaruTheme.colors.background)) {
        Column(modifier = Modifier.fillMaxSize().padding(NaruSpacing.panel), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NaruStepHeader(title = "취침 준비 2/3", onBack = actions.onBack, onClose = actions.onClose)
            if (bedtime == null) {
                // 불러오는 중: 결과와 같은 배치(나루 제안 → 온도 카드 + 기상 카드)에 자리 표시
                Column(
                    modifier = Modifier.fillMaxWidth().naruShadow(NaruShapes.card).clip(NaruShapes.card).background(NaruTheme.colors.accentSurface)
                        .padding(PANEL_PADDING),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(text = "나루가 제안해요", style = SuggestLabelStyle, color = NaruTheme.colors.accent)
                    Text(text = "오늘 밤 날씨와 배터리로 추천 온도를 계산하고 있어요…", style = SuggestTextStyle, color = NaruTheme.colors.text)
                    NaruSkeleton(Modifier.width(320.dp).height(28.dp), NaruShapes.pill)
                }
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(CARD_GAP)) {
                    NaruSkeletonCard(Modifier.weight(TEMP_CARD_WEIGHT).fillMaxHeight())
                    NaruSkeletonCard(Modifier.weight(WAKE_CARD_WEIGHT).fillMaxHeight())
                }
                return@Column
            }
            SuggestionPanel(bedtime, minTempC, batteryPercent, assistant, actions)
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(CARD_GAP)) {
                TemperatureCard(bedtime, cabinTempC, actions.onSetTemperature, Modifier.weight(TEMP_CARD_WEIGHT).fillMaxHeight())
                WakeCard(bedtime, actions, Modifier.weight(WAKE_CARD_WEIGHT).fillMaxHeight())
            }
            // 피그마: 예상이 있으면 ✓ + 안내, 기록 부족이면 기록 안내만
            NaruBottomBar(
                note = if (bedtime.forecast != null) "예상한 값은 실제와 다를 수 있어요. 이번 기록은 다음 예상에 반영돼요."
                else "이번 차박을 기록하면 다음부터 아침 배터리를 알려 드려요",
                noteIcon = if (bedtime.forecast != null) NaruIcons.Check else null,
            ) {
                NaruPrimaryButton(text = "밤 분위기 고르기", onClick = actions.onNext)
            }
        }
    }
}

/**
 * 나루 제안 (피그마 naru_panel): 파란 원 + "나루가 제안해요" + 추천 문장 → 알약 → 요청 버튼 3개 … [글레오에게 말하기].
 * 요청 버튼은 정해진 제안을 승인 카드로 띄우고, [바꾸기]를 눌러야 적용된다 (AGENTS 3장).
 */
@Composable
private fun SuggestionPanel(
    bedtime: BedtimeState,
    minTempC: Float?,
    batteryPercent: Int?,
    assistant: AssistantState,
    actions: BedtimeScreenActions,
) {
    val colors = NaruTheme.colors
    // [글레오에게 말하기]: 앱에서 Gleo를 여는 API가 문서에 없어 말하는 방법을 보여 준다 (TODO(확인 필요))
    var gleoHint by remember { mutableStateOf(false) }
    LaunchedEffect(assistant.turns.size, assistant.pending) { if (assistant.pending.isNotEmpty()) gleoHint = false }
    val lastReply = assistant.turns.lastOrNull { it.role == TurnRole.ASSISTANT }?.text
    val message = when {
        assistant.busy -> "생각하는 중…"
        assistant.notice != null -> assistant.notice
        assistant.pending.isNotEmpty() && lastReply != null -> lastReply
        gleoHint -> GLEO_HINT
        else -> BedtimeTexts.suggestion(minTempC, bedtime.recommendation, bedtime.forecast, bedtime.feedbackHint)
    }
    Column(
        modifier = Modifier.fillMaxWidth().naruShadow(NaruShapes.card).clip(NaruShapes.card).background(colors.accentSurface).padding(PANEL_PADDING),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(modifier = Modifier.size(32.dp).clip(NaruShapes.pill).background(colors.accent), contentAlignment = Alignment.Center) {
                Icon(NaruIcons.Sparkle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = "나루가 제안해요", style = SuggestLabelStyle, color = colors.accent)
                Text(
                    text = message,
                    style = SuggestTextStyle,
                    color = if (assistant.notice != null) colors.warningIcon else colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            minTempC?.let { InfoPill("실외 최저 ${it.roundToInt()}°C", NaruIcons.Moon) }
            bedtime.feedbackHint?.let { InfoPill(FeedbackRules.chipText(it), NaruIcons.Clock) }
            batteryPercent?.let { InfoPill("배터리 $it%", NaruIcons.Battery) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (assistant.pending.isNotEmpty()) {
                // 승인 카드: 바뀔 값 + [바꾸기] [취소]
                Text(
                    text = assistant.pending.joinToString(", ") { it.describe() },
                    style = SuggestTextStyle,
                    color = colors.text,
                    modifier = Modifier.weight(1f),
                )
                PanelButton("취소", onClick = actions.assistant.onReject)
                PanelButton("바꾸기", onClick = actions.assistant.onApprove, primary = true)
            } else {
                val chips = remember(bedtime.settings, bedtime.sunrise, minTempC) { BedtimeTexts.suggestionChips(bedtime.settings, bedtime.sunrise, minTempC) }
                for (chip in chips) PanelButton(chip.label, onClick = { actions.onChip(chip) })
                Spacer(Modifier.weight(1f))
                PanelButton("글레오에게 말하기", icon = NaruIcons.Gleo, onClick = { gleoHint = true })
            }
        }
    }
}

/** 피그마 pill: 흰 바탕 알약 28 높이, 아이콘 16 + 글자 14/14 */
@Composable
private fun InfoPill(text: String, icon: ImageVector) {
    val colors = NaruTheme.colors
    Row(
        modifier = Modifier.height(28.dp).clip(NaruShapes.pill).background(colors.card).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
        Text(text = text, style = PillStyle, color = colors.textSecondary)
    }
}

/** 피그마 ivi_basic_button (80px → 40): 회색 바탕, 글자 16/20 Medium. primary면 진회색 + 흰 글자 */
@Composable
private fun PanelButton(text: String, onClick: () -> Unit, icon: ImageVector? = null, primary: Boolean = false) {
    val colors = NaruTheme.colors
    Row(
        modifier = Modifier.height(40.dp).clip(RoundedCornerShape(12.dp))
            .background(if (primary) colors.primaryButton else colors.secondaryButton)
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(18.dp)) }
        Text(text = text, style = PanelButtonStyle, color = if (primary) colors.onPrimaryButton else colors.text)
    }
}

/**
 * 피그마 온도 card (1124 × 514px): 제목 줄 + 지금 실내 알약 → 왼쪽(나루 추천 배지, 슬라이더, 범위) | 세로선 | 오른쪽 온도별 아침 배터리.
 */
@Composable
private fun TemperatureCard(bedtime: BedtimeState, cabinTempC: Float?, onSetTemperature: (Float) -> Unit, modifier: Modifier) {
    val colors = NaruTheme.colors
    val range = bedtime.vehicleTempRange ?: (15f..30f)
    NaruCard(modifier = modifier, contentPadding = PaddingValues(16.dp)) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NaruIconCircle(NaruIcons.Thermometer, tone = ai.naru.app.ui.components.CardTone.SELECTED)
                Text(text = "밤새 유지할 온도", style = CardTitleStyle, color = colors.text, modifier = Modifier.weight(1f))
                cabinTempC?.let {
                    Text(
                        text = "지금 실내 ${it.roundToInt()}°C",
                        style = PillStyle,
                        color = colors.textSecondary,
                        modifier = Modifier.clip(NaruShapes.pill).background(INDOOR_PILL).padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(529f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "나루 추천 ${bedtime.recommendation.celsius.formatTemp()}°C",
                        style = BadgeStyle,
                        color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(colors.accent).padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                    TempSlider(bedtime.settings.targetTempC, range, onSetTemperature)
                    Row {
                        Text(text = "${range.start.formatTemp()}°C", style = RangeStyle, color = colors.textTertiary)
                        Spacer(Modifier.weight(1f))
                        Text(text = "${range.endInclusive.formatTemp()}°C", style = RangeStyle, color = colors.textTertiary)
                    }
                }
                Spacer(Modifier.width(20.dp))
                VerticalDivider(thickness = 1.dp, color = colors.segment, modifier = Modifier.fillMaxHeight())
                Spacer(Modifier.width(20.dp))
                ForecastColumn(bedtime, Modifier.weight(449f))
            }
        }
    }
}

/** 피그마 ivi_slider_centered: 테두리 상자(50 높이) 안에 값 21.0 + 파랑→빨강 그라데이션 막대 + 진회색 손잡이 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TempSlider(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val colors = NaruTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().height(50.dp).clip(NaruShapes.button).border(1.dp, SLIDER_BORDER, NaruShapes.button)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = buildAnnotatedString {
                append(value.toInt().toString())
                withStyle(SpanStyle(fontSize = 16.sp)) { append(".${((value % 1f) * 10).roundToInt()}") }
            },
            style = SliderValueStyle,
            color = colors.text,
            modifier = Modifier.width(60.dp),
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = (((range.endInclusive - range.start) / 0.5f).roundToInt() - 1).coerceAtLeast(0),
            thumb = {
                Box(Modifier.size(22.dp).clip(NaruShapes.pill).background(Color.White).padding(2.dp).clip(NaruShapes.pill).background(SLIDER_THUMB))
            },
            track = {
                Box(Modifier.fillMaxWidth().height(4.dp).clip(NaruShapes.pill).background(Brush.horizontalGradient(listOf(SLIDER_COLD, SLIDER_HOT))))
            },
            modifier = Modifier.weight(1f),
        )
    }
}

/** 피그마 오른쪽: 🔋 온도별 아침 배터리 → 온도 줄 3개 → "20%까지 줄면 알려 드려요" */
@Composable
private fun ForecastColumn(bedtime: BedtimeState, modifier: Modifier) {
    val colors = NaruTheme.colors
    Column(modifier = modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(NaruIcons.Battery, contentDescription = null, tint = colors.text, modifier = Modifier.size(18.dp))
            Text(text = "온도별 아침 배터리", style = ForecastTitleStyle, color = colors.text)
        }
        // 온도 줄이 많으면 이 목록만 스크롤하고, 아래 안내는 잘리지 않게 항상 남긴다
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (row in bedtime.forecastRows) ForecastRow(row, selected = row.celsius == bedtime.settings.targetTempC)
        }
        Text(
            text = "${NightThresholds.BATTERY_LIMIT_PERCENT}%까지 줄면 알려 드려요",
            style = RangeStyle.copy(fontSize = 12.sp, lineHeight = 14.sp),
            color = colors.textTertiary,
        )
    }
}

/** 온도 한 줄 (피그마 forecast 68px → 34): 온도 / 막대 65×8 / 범위 또는 "기록 부족". 고른 줄은 연파랑 바탕 + 굵게 */
@Composable
private fun ForecastRow(row: TempForecast, selected: Boolean) {
    val colors = NaruTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.accentContainer else Color.Transparent).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${row.celsius.formatTemp()}°C",
            style = if (selected) ForecastStrongStyle.copy(fontSize = 16.sp) else ForecastValueStyle,
            color = colors.text,
            // "22.5°C"(굵게 16)도 한 줄에 들어가는 폭. 0.5 단위 온도에서 줄이 바뀌었음 (이슈 #95)
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(TEMP_LABEL_WIDTH),
        )
        Box(modifier = Modifier.width(65.dp).height(8.dp).clip(NaruShapes.pill).background(BAR_TRACK)) {
            row.forecast?.let { f ->
                Box(
                    modifier = Modifier.fillMaxHeight().fillMaxWidth(f.highPercent / 100f).clip(NaruShapes.pill)
                        .background(if (selected) colors.accent else BAR_OTHER),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = row.forecast?.let { "${it.lowPercent}~${it.highPercent}%" } ?: "기록 부족",
            style = if (selected && row.forecast != null) ForecastStrongStyle else ForecastValueStyle,
            color = when {
                row.forecast?.belowLimit == true -> colors.warningIcon
                row.forecast == null -> colors.textTertiary
                else -> colors.text
            },
        )
    }
}

/**
 * 피그마 기상 card (440 × 514px): 제목 → 06:50 (큰 글자) → 일출에 맞추기 스위치 → 일출 안내 → [직접 정하기] (아래).
 * 일출 기상이면 "일출 07:02 / 해 뜨기 12분 전에 깨워 드려요", 아니면 일출 알약만.
 */
@Composable
private fun WakeCard(bedtime: BedtimeState, actions: BedtimeScreenActions, modifier: Modifier) {
    val colors = NaruTheme.colors
    var picking by remember { mutableStateOf(false) }
    val settings = bedtime.settings
    NaruCard(modifier = modifier, contentPadding = PaddingValues(16.dp)) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NaruIconCircle(NaruIcons.Sunrise, tone = ai.naru.app.ui.components.CardTone.SELECTED)
                Text(text = "기상 시각", style = CardTitleStyle, color = colors.text)
            }
            Text(text = settings.wakeAt.format(hhmm), style = WakeTimeStyle, color = colors.text)
            bedtime.sunrise?.let { sunrise ->
                val sunriseOn = settings.wakeBasis == WakeBasis.SUNRISE
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "일출에 맞추기", style = WakeRowStyle, color = colors.text, modifier = Modifier.weight(1f))
                    NaruSwitch(checked = sunriseOn, onCheckedChange = actions.onSetSunriseWake)
                }
                if (sunriseOn) {
                    val before = java.time.Duration.between(settings.wakeAt, sunrise).toMinutes()
                    Text(
                        text = "일출 ${sunrise.format(hhmm)}" + if (before > 0) "\n해 뜨기 ${before}분 전에 깨워 드려요" else "",
                        style = PillStyle,
                        color = colors.textSecondary,
                    )
                } else {
                    InfoPill("일출 ${sunrise.format(hhmm)}", NaruIcons.Sunrise)
                }
            }
            Spacer(Modifier.weight(1f))
            PanelButton("직접 정하기", onClick = { picking = true })
        }
    }
    if (picking) {
        WakeTimePickerDialog(
            initial = settings.wakeAt,
            sunrise = bedtime.sunrise,
            onConfirm = {
                actions.onSetWakeTime(it)
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/** 나루 제안 패널의 Gleo 안내 (이슈 #79) */
internal const val GLEO_HINT = "Gleo에게 \"나루, 1도 올려 줘\"처럼 말하면 여기서 바꿀지 물어볼게요."

private val PANEL_PADDING = PaddingValues(14.dp)
private val CARD_GAP = 12.dp

/** 온도별 아침 배터리 줄의 온도 칸 폭 */
private val TEMP_LABEL_WIDTH = 60.dp

/** 피그마 카드 폭 1124 : 440 */
private const val TEMP_CARD_WEIGHT = 1124f
private const val WAKE_CARD_WEIGHT = 440f

private val INDOOR_PILL = Color(0xFFF3F3F3)
private val SLIDER_BORDER = Color(0xFFD0D0D1)
private val SLIDER_THUMB = Color(0xFF313236)
private val SLIDER_COLD = Color(0xFF0064FF)
private val SLIDER_HOT = Color(0xFFF03E3E)
private val BAR_TRACK = Color(0xFFDEE6F1)
private val BAR_OTHER = Color(0xFFBCBCBD)

/** "나루가 제안해요" 피그마 28/34px */
private val SuggestLabelStyle = TextStyle(fontFamily = Pretendard, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)

/** 추천 문장 32/40px SemiBold */
private val SuggestTextStyle = TextStyle(fontFamily = Pretendard, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)

/** 알약 글자 24/28px */
private val PillStyle = TextStyle(fontFamily = Pretendard, fontSize = 12.sp, lineHeight = 14.sp)

/** 요청 버튼 28/34px Medium */
private val PanelButtonStyle = TextStyle(fontFamily = Pretendard, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)

/** 카드 제목 32/38px Medium */
private val CardTitleStyle = TextStyle(fontFamily = Pretendard, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)

/** 나루 추천 배지 28/34px Medium */
private val BadgeStyle = TextStyle(fontFamily = Pretendard, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)

/** 슬라이더 값 정수부 */
private val SliderValueStyle = TextStyle(fontFamily = Pretendard, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)

/** 15°C / 30°C 20/24px */
private val RangeStyle = TextStyle(fontFamily = Pretendard, fontSize = 10.sp, lineHeight = 12.sp)

/** 온도별 아침 배터리 30/36px Medium */
private val ForecastTitleStyle = TextStyle(fontFamily = Pretendard, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)

/** 온도·범위 28/36px */
private val ForecastValueStyle = TextStyle(fontFamily = Pretendard, fontSize = 13.sp, lineHeight = 18.sp)

/** 고른 줄 범위 34/40px SemiBold */
private val ForecastStrongStyle = TextStyle(fontFamily = Pretendard, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)

/** 06:50 피그마 134px 줄 높이 → 크게, 줄 간격은 좁게 */
private val WakeTimeStyle = TextStyle(fontFamily = Pretendard, fontSize = 52.sp, lineHeight = 58.sp, fontWeight = FontWeight.Bold)

/** 일출에 맞추기 30/36px */
private val WakeRowStyle = TextStyle(fontFamily = Pretendard, fontSize = 15.sp, lineHeight = 18.sp)
