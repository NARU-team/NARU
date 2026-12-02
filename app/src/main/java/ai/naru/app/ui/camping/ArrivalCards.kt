package ai.naru.app.ui.camping

import ai.naru.app.camping.arrival.ArrivalCard
import ai.naru.app.camping.arrival.ArrivalCardDetail
import ai.naru.app.camping.arrival.ArrivalCardKind
import ai.naru.app.camping.arrival.ArrivalThresholds
import ai.naru.app.camping.arrival.Bar
import ai.naru.app.camping.arrival.TideEvent
import ai.naru.app.ui.components.CardTone
import ai.naru.app.ui.components.NaruCard
import ai.naru.app.ui.components.NaruIconCircle
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruTheme
import ai.naru.app.ui.theme.Pretendard
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos

private val hhmm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 도착 안내 카드 (피그마 v3 "도착 안내" card, 이슈 #87). 값은 피그마 px ÷ 2.
 * 아이콘 원 32 + 이름 → 큰 값 → 짧은 설명 → 그림(시간별 막대 / 물때 곡선·시간표 / 시설 목록) → 구분선 + 출처.
 * 주의·조회 실패 카드는 연분홍 바탕 + 빨간 테두리·이름·아이콘 ([CardTone.WARNING]).
 */
@Composable
fun ArrivalInfoCard(card: ArrivalCard, modifier: Modifier = Modifier) {
    val colors = NaruTheme.colors
    val tone = if (card.warning) CardTone.WARNING else CardTone.DEFAULT
    NaruCard(modifier = modifier, tone = tone, contentPadding = PaddingValues(16.dp)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NaruIconCircle(card.icon(), tone = tone)
                Text(text = card.label, style = CardLabelStyle, color = if (card.warning) colors.danger else colors.textSecondary)
            }
            Spacer(Modifier.height(8.dp))
            // 이용 정보는 문장이 길어 한 단계 작게 (피그마 52px 줄)
            Text(
                text = card.value,
                style = if (card.kind == ArrivalCardKind.USAGE) CardSentenceStyle else CardValueStyle,
                color = colors.text,
            )
            val detail = card.detail
            // 물때는 곡선·시간표가 설명을 대신한다 (피그마에 설명 줄 없음)
            if (card.description.isNotEmpty() && detail !is ArrivalCardDetail.Timeline && detail !is ArrivalCardDetail.Checklist) {
                Spacer(Modifier.height(8.dp))
                Text(text = card.description, style = MaterialTheme.typography.bodyMedium, color = colors.textDescription)
            }
            Spacer(Modifier.height(8.dp))
            val rest = Modifier.weight(1f).fillMaxWidth()
            when (detail) {
                is ArrivalCardDetail.Bars -> Bars(detail, rest)
                is ArrivalCardDetail.Timeline -> TideDetail(detail.events, rest)
                is ArrivalCardDetail.Checklist -> Checklist(detail, rest)
                null -> Spacer(rest)
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(DIVIDER))
            Spacer(Modifier.height(8.dp))
            Text(text = card.source, style = SourceStyle, color = colors.textDescription)
        }
    }
}

/** 시간별 막대 (피그마 hourly_chart): 위 값 15/18, 막대 폭 10·최대 92(아래 맞춤), 아래 시각 12/14 */
@Composable
private fun Bars(detail: ArrivalCardDetail.Bars, modifier: Modifier) {
    val colors = NaruTheme.colors
    val strong = if (detail.highlightWarning) colors.danger else colors.accent
    val weak = if (detail.highlightWarning) colors.warningIconCircle else BAR_WEAK
    // 카드가 낮아지면(안내 문장이 두 줄이 되는 등) 막대를 남은 높이에 맞춰 줄인다. 값·시각 글자 자리는 남긴다
    BoxWithConstraints(modifier = modifier) {
        val barMax = (maxHeight - BAR_TEXT_SPACE).coerceIn(BAR_MIN_HEIGHT, BAR_MAX_HEIGHT)
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            for (bar in detail.bars) {
                BarColumn(bar, if (bar.highlight) strong else weak, if (bar.highlight) strong else colors.text, barMax)
            }
        }
    }
}

@Composable
private fun BarColumn(bar: Bar, barColor: Color, valueColor: Color, barMax: Dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = bar.valueText, style = BarValueStyle, color = valueColor)
        Spacer(Modifier.height(4.dp))
        // 피그마 막대는 가장 낮은 값도 최대의 약 0.7배라 아주 낮게 줄이지 않는다
        Box(
            modifier = Modifier.width(10.dp).height(barMax * bar.fraction.coerceIn(0.3f, 1f))
                .clip(NaruShapes.pill).background(barColor),
        )
        Spacer(Modifier.height(4.dp))
        Text(text = bar.label, style = MaterialTheme.typography.bodyMedium, color = NaruTheme.colors.textDescription)
    }
}

/** 물때: 위 물높이 곡선(피그마 tide_curve 224×96), 아래 시간표(tide_flow) */
@Composable
private fun TideDetail(events: List<TideEvent>, modifier: Modifier) {
    // 시간표는 항상 다 보이게 먼저 자리를 잡고, 곡선은 남는 높이만큼만 (최대 96). 카드가 낮아져도 아래가 잘리지 않는다
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TideCurve(events, Modifier.fillMaxWidth().weight(1f, fill = false).height(TIDE_CURVE_HEIGHT))
        TideTimeline(events)
    }
}

/**
 * 물높이 곡선. 조석표는 만조·간조 시각만 주므로 그 사이를 코사인으로 잇는다 (반일주조 약 6시간 12분 간격).
 * 가로축은 시간표의 첫 줄(보통 "지금")부터 마지막 줄까지. 밤 시간대(22~07시)를 "자는 동안" 띠로 칠한다.
 * 그림일 뿐 수치를 읽는 용도가 아니다 (정확한 시각은 아래 시간표).
 */
@Composable
private fun TideCurve(events: List<TideEvent>, modifier: Modifier) {
    val colors = NaruTheme.colors
    val accent = colors.accent
    val curve = remember(events) { tideCurve(events) } ?: return
    BoxWithConstraints(modifier = modifier) {
        val widthPx = constraints.maxWidth.toFloat()
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun x(min: Float) = w * min / curve.spanMin
            fun y(level: Float) = h * (CURVE_HIGH_Y + (CURVE_LOW_Y - CURVE_HIGH_Y) * (1f - level))
            curve.night?.let { (from, to) -> drawRect(accent.copy(alpha = 0.07f), Offset(x(from), 0f), Size(x(to) - x(from), h)) }
            val line = Path()
            val fill = Path()
            val steps = 96
            for (i in 0..steps) {
                val t = curve.spanMin * i / steps
                val px = x(t)
                val py = y(curve.level(t))
                if (i == 0) {
                    line.moveTo(px, py); fill.moveTo(px, h); fill.lineTo(px, py)
                } else {
                    line.lineTo(px, py); fill.lineTo(px, py)
                }
            }
            fill.lineTo(w, h); fill.close()
            drawPath(fill, accent.copy(alpha = 0.12f))
            drawPath(line, accent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            for (p in curve.points) {
                val c = Offset(x(p.min), y(curve.level(p.min)))
                if (p.highlight) {
                    drawCircle(Color.White, radius = 6.5.dp.toPx(), center = c)
                    drawCircle(accent, radius = 5.dp.toPx(), center = c)
                } else {
                    drawCircle(Color.White, radius = 5.dp.toPx(), center = c)
                    drawCircle(DOT_GRAY, radius = 3.5.dp.toPx(), center = c)
                }
            }
        }
        curve.night?.let { (from, _) ->
            val left = with(LocalDensity.current) { (widthPx * from / curve.spanMin).toDp() }
            Text(
                text = "자는 동안",
                style = TagStyle,
                color = accent,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = left + 6.dp, bottom = 5.dp),
            )
        }
    }
}

/** 물때 시간표 (피그마 tide_flow): 점(작은 회색 8 / 강조 파랑 12)과 세로선, 시각, 이름, (자는 동안) 꼬리표 */
@Composable
private fun TideTimeline(events: List<TideEvent>) {
    val colors = NaruTheme.colors
    Column {
        events.forEachIndexed { index, event ->
            if (index > 0) {
                Box(modifier = Modifier.padding(start = 5.5.dp).width(1.dp).height(8.dp).background(DOT_GRAY))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.width(12.dp), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier.size(if (event.highlight) 10.dp else 7.dp).clip(NaruShapes.pill)
                            .background(if (event.highlight) colors.accent else DOT_GRAY),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = event.time.format(hhmm),
                    style = if (event.highlight) TideTimeStrongStyle else TideTimeStyle,
                    color = if (event.highlight) colors.accent else colors.text,
                )
                Spacer(Modifier.width(6.dp))
                Text(text = event.label, style = MaterialTheme.typography.bodyMedium, color = colors.textDescription)
                event.tag?.let {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = it,
                        style = TagStyle,
                        color = colors.accent,
                        modifier = Modifier.clip(NaruShapes.pill).background(colors.accentContainer).padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

/** 시설 목록 (피그마 facility_list): 체크 16 + 15/18, 줄 간격 7 / 회색 알약(📍 14 + 12/14) */
@Composable
private fun Checklist(detail: ArrivalCardDetail.Checklist, modifier: Modifier) {
    val colors = NaruTheme.colors
    // 시설이 많으면 카드 높이를 넘으므로 목록만 스크롤한다 (출처 줄은 카드 아래에 고정)
    Column(modifier = modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (item in detail.items) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(NaruIcons.Check, contentDescription = null, tint = colors.text, modifier = Modifier.size(14.dp))
                Text(text = item, style = BarValueStyle, color = colors.text)
            }
        }
        detail.pill?.let {
            Row(
                modifier = Modifier.clip(NaruShapes.pill).background(colors.basicButton).padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(NaruIcons.Location, contentDescription = null, tint = colors.text, modifier = Modifier.size(14.dp))
                Text(text = it, style = MaterialTheme.typography.bodyMedium, color = colors.textStrong)
            }
        }
    }
}

/** 피그마 v3 카드 아이콘: 날씨는 달(강한 바람이면 바람), 물때는 물결, 이용 정보는 텐트 */
@Composable
private fun ArrivalCard.icon(): ImageVector = when (kind) {
    ArrivalCardKind.WEATHER -> if ((detail as? ArrivalCardDetail.Bars)?.highlightWarning == true) NaruIcons.Wind else NaruIcons.Moon
    ArrivalCardKind.TIDE -> NaruIcons.Tide
    ArrivalCardKind.SUNRISE -> NaruIcons.Sunrise
    ArrivalCardKind.USAGE -> NaruIcons.Tent
}

/** 곡선 위 점 (시간표의 각 줄) */
internal data class CurvePoint(val min: Float, val highlight: Boolean)

/**
 * 물높이 곡선 계산 결과. 분 단위는 시간표 첫 줄 시각부터 흐른 시간.
 * @property night 밤 시간대(자는 동안) 구간. 곡선 범위와 겹치지 않으면 null
 */
internal class TideCurveModel(
    val spanMin: Float,
    val points: List<CurvePoint>,
    val night: Pair<Float, Float>?,
    private val extremes: List<Pair<Float, Float>>,
) {
    /** 0(간조)~1(만조). 이웃한 만조·간조 사이를 코사인으로 잇는다 */
    fun level(min: Float): Float {
        val i = extremes.indexOfLast { it.first <= min }.coerceIn(0, extremes.size - 2)
        val (t0, l0) = extremes[i]
        val (t1, l1) = extremes[i + 1]
        val f = ((min - t0) / (t1 - t0)).coerceIn(0f, 1f)
        return l0 + (l1 - l0) * (1f - cos(PI * f).toFloat()) / 2f
    }
}

/** 만조·간조 사이 평균 간격 (반일주조 12시간 25분의 절반) */
private const val HALF_TIDE_MIN = 372f

internal fun tideCurve(events: List<TideEvent>): TideCurveModel? {
    if (events.isEmpty()) return null
    val origin = events.first().time
    fun minutesOf(t: LocalTime) = Math.floorMod(t.toSecondOfDay() - origin.toSecondOfDay(), 24 * 3600) / 60f
    val known = events.mapNotNull { e ->
        when (e.label) {
            "만조" -> minutesOf(e.time) to 1f
            "간조" -> minutesOf(e.time) to 0f
            else -> null
        }
    }.sortedBy { it.first }
    if (known.isEmpty()) return null
    var span = events.maxOf { minutesOf(it.time) }
    if (span < 120f) span = known.last().first + HALF_TIDE_MIN / 2
    // 알려진 만조·간조 앞뒤로 같은 간격의 반대 물때를 이어 붙여 곡선이 범위 전체를 덮게 한다
    val extremes = known.toMutableList()
    while (extremes.first().first > 0f) extremes.add(0, (extremes.first().first - HALF_TIDE_MIN) to (1f - extremes.first().second))
    while (extremes.last().first < span) extremes.add((extremes.last().first + HALF_TIDE_MIN) to (1f - extremes.last().second))
    val nightFrom = minutesOf(ArrivalThresholds.NIGHT_START)
    val nightTo = minutesOf(ArrivalThresholds.NIGHT_END)
    val night = if (nightFrom < nightTo) {
        (nightFrom.coerceIn(0f, span) to nightTo.coerceIn(0f, span)).takeIf { it.second - it.first > 1f }
    } else {
        // 지금이 이미 밤 시간대 안이면 처음부터 칠한다
        (0f to nightTo.coerceAtMost(span)).takeIf { it.second > 1f }
    }
    return TideCurveModel(span, events.map { CurvePoint(minutesOf(it.time), it.highlight) }, night, extremes)
}

private val BAR_WEAK = Color(0xFFD6E6FF)
private val DOT_GRAY = Color(0xFFC7C9CE)
private val DIVIDER = Color(0xFFECECEC)

/** 막대 최대 높이 (피그마 184px) */
private val BAR_MAX_HEIGHT = 92.dp

/** 막대가 아무리 낮아져도 남길 높이 */
private val BAR_MIN_HEIGHT = 24.dp

/** 막대 위 값(16) + 아래 시각(14) + 간격(4+4) */
private val BAR_TEXT_SPACE = 38.dp

/** 물높이 곡선 높이 (피그마 192px) */
private val TIDE_CURVE_HEIGHT = 96.dp

/** 곡선의 만조·간조 높이 (그림 높이 대비, 피그마 곡선 위치에 맞춤) */
private const val CURVE_HIGH_Y = 0.14f
private const val CURVE_LOW_Y = 0.8f

/** 카드 이름 (피그마 30/36px Medium → 화면이 좁아 한 단계 작게, 유저 요청) */
private val CardLabelStyle = TextStyle(fontFamily = Pretendard, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)

/** 카드 큰 값 (피그마 56/72px Bold → 한 단계 작게) */
private val CardValueStyle = TextStyle(fontFamily = Pretendard, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)

/** 이용 정보 문장 (피그마 42/52px Bold) */
private val CardSentenceStyle = TextStyle(fontFamily = Pretendard, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold)

/** 막대 값·시설 이름 (피그마 30/36px) */
private val BarValueStyle = TextStyle(fontFamily = Pretendard, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)

/** 물때 시각 (피그마 30/36px SemiBold), 강조 (40/44px Bold) */
private val TideTimeStyle = TextStyle(fontFamily = Pretendard, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
private val TideTimeStrongStyle = TextStyle(fontFamily = Pretendard, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)

/** "자는 동안" 꼬리표 (피그마 20/24px) */
private val TagStyle = TextStyle(fontFamily = Pretendard, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium)

/** 출처 (피그마 20/24px) */
private val SourceStyle = TextStyle(fontFamily = Pretendard, fontSize = 10.sp, lineHeight = 12.sp)
