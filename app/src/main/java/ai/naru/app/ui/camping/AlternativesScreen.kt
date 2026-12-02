package ai.naru.app.ui.camping

import ai.naru.app.camping.ArrivalState
import ai.naru.app.camping.arrival.Alternatives
import ai.naru.app.camping.arrival.AlternativesState
import ai.naru.app.camping.arrival.NearbyPlace
import ai.naru.app.camping.arrival.NightWeather
import ai.naru.app.camping.arrival.MapProjection
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import ai.naru.app.location.LatLng
import ai.naru.app.ui.components.NaruBottomBar
import ai.naru.app.ui.components.NaruCard
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.NaruSecondaryButton
import ai.naru.app.ui.components.NaruSkeleton
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruTheme
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.naru.app.ui.theme.Pretendard
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues

/**
 * 피그마 v3 "다른 곳 찾기" (이슈 #72 → 겉 디자인 #89). 왼쪽 네이버 정적 지도, 오른쪽 후보 카드 3장.
 * 지도는 중심·레벨을 고정해 받고, 마커·점선(직선)·바람 원은 앱이 그린다. 값은 피그마 px ÷ 2.
 */
@Composable
internal fun AlternativesContent(
    arrival: ArrivalState,
    state: AlternativesState,
    actions: ArrivalActions,
    modifier: Modifier = Modifier,
) {
    val colors = NaruTheme.colors
    val (badge, reason) = remember(arrival) { Alternatives.reason(arrival.assessment, arrival.conditions) }
    var selected by remember(state.places) { mutableIntStateOf(0) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ALT_SECTION_GAP)) {
        // head: 📍 조회 줄 → 제목 26/31 Bold → 이유 13/16, 오른쪽 주황 배지 (피그마 head·badge_warn)
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(NaruIcons.Location, contentDescription = null, tint = colors.text, modifier = Modifier.size(12.dp))
                    val time = arrival.fetchedAt?.let { ", ${it.format(altHhmm)}" } ?: ""
                    Text(text = "${arrival.site.name.removeSuffix(" (시연)")}$time 확인", style = MaterialTheme.typography.bodyMedium, color = colors.textDescription)
                }
                val title = when {
                    state.loading -> "가까운 곳을 찾고 있어요"
                    state.places.isEmpty() -> "가까운 곳을 찾지 못했어요"
                    else -> "가까운 곳 ${state.places.size}곳을 찾았어요"
                }
                Text(text = title, style = AltTitleStyle, color = colors.text)
                val detail = when {
                    state.places.isEmpty() && !state.loading -> "근처 등록 야영장 정보를 불러오지 못했어요"
                    state.sortedByWind -> "바람이 덜 부는 곳을 먼저 골랐어요"
                    Alternatives.minDistanceKm(arrival.assessment) > 0 -> "같은 예보 범위(2.5km) 밖에서 가까운 등록 야영장을 골랐어요"
                    else -> "가까운 등록 야영장을 골랐어요"
                }
                Text(text = "$reason $detail", style = AltSubtitleStyle, color = colors.textDescription)
            }
            WarnBadge(badge)
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MapPanel(state, selected, "$badge 지역", actions, Modifier.weight(962f).fillMaxHeight())
            Column(modifier = Modifier.weight(618f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.loading) {
                    repeat(3) { NaruSkeleton(Modifier.fillMaxWidth().weight(1f), NaruShapes.card) }
                } else {
                    state.places.forEachIndexed { i, place ->
                        PlaceCard(i + 1, place, state.weather[place.id], selected == i, { selected = i }, Modifier.fillMaxWidth().weight(1f))
                    }
                    repeat(3 - state.places.size.coerceAtMost(3)) { Spacer(Modifier.weight(1f)) }
                }
                Text(text = "한국관광공사 고캠핑 정보 · 지도 ⓒ NAVER Corp.", style = AltSourceStyle, color = colors.textDescription)
            }
        }
        NaruBottomBar(note = "추천한 곳도 현장 상황은 직접 확인해 주세요") {
            NaruSecondaryButton(text = "그래도 여기서 쉴게요", onClick = actions.onStayHere)
            val target = state.places.getOrNull(selected)
            if (target != null) {
                NaruPrimaryButton(text = "${selected + 1}번으로 안내받기", onClick = { actions.onGuideTo(target) })
            }
        }
    }
}

/** 피그마 badge_warn: 연주황 바탕 + 주황 점 6 + 13/16 글자 */
@Composable
private fun WarnBadge(text: String) {
    Row(
        modifier = Modifier.height(26.dp).clip(NaruShapes.pill).background(WARN_BADGE_BG).padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(WARN_BADGE_DOT))
        Text(text = text, style = AltSubtitleStyle.copy(fontWeight = FontWeight.Medium), color = WARN_BADGE_TEXT)
    }
}

@Composable
private fun MapPanel(state: AlternativesState, selected: Int, legend: String, actions: ArrivalActions, modifier: Modifier) {
    val colors = NaruTheme.colors
    BoxWithConstraints(modifier = modifier.clip(NaruShapes.card).background(colors.segment)) {
        // FigmaFrame 안이라 1dp = 1 지도 단위로 요청한다 (이미지와 그림 좌표가 1:1)
        val w = maxWidth.value.toInt().coerceIn(1, 1024)
        val h = maxHeight.value.toInt().coerceIn(1, 1024)
        val origin = state.origin
        val level = remember(origin, state.places, w, h) {
            origin?.let { o -> MapProjection.fitLevel(o, state.places.map { LatLng(it.lat, it.lon) }, w, h, MAP_MARGIN) }
        }
        var bitmap by remember(origin, level, w, h) { mutableStateOf<Bitmap?>(null) }
        // 요청이 끝나기 전에는 실패로 보지 않는다 (예전엔 이미지가 오기 전부터 "불러오지 못했어요"가 떴음, 이슈 #89)
        var mapFailed by remember(origin, level, w, h) { mutableStateOf(false) }
        LaunchedEffect(origin, level, w, h, state.loading) {
            if (origin == null || level == null || state.loading) return@LaunchedEffect
            mapFailed = false
            for (attempt in 0 until MAP_ATTEMPTS) {
                bitmap = actions.loadMap(origin, level, w, h)
                if (bitmap != null) return@LaunchedEffect
                kotlinx.coroutines.delay(MAP_RETRY_DELAY_MS * (attempt + 1))
            }
            // 여러 번 시도해도 못 받으면 사실대로 알린다 (값을 지어내지 않음, AGENTS 5장)
            mapFailed = true
        }
        bitmap?.let {
            Image(it.asImageBitmap(), contentDescription = "근처 후보 지도", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        } ?: Text(
            text = if (mapFailed && !state.loading) "지도를 불러오지 못했어요" else "지도를 불러오는 중…",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textTertiary,
            modifier = Modifier.align(Alignment.Center),
        )
        if (origin != null && level != null && !state.loading) {
            val cx = w / 2f
            val cy = h / 2f
            fun pos(p: NearbyPlace): Pair<Float, Float> {
                val (dx, dy) = MapProjection.offset(origin, LatLng(p.lat, p.lon), level)
                return (cx + dx).toFloat() to (cy + dy).toFloat()
            }
            val windRadius = (Alternatives.WIND_AREA_RADIUS_M / MapProjection.metersPerUnit(origin.lat, level)).toFloat()
            val warning = colors.warningIcon
            val accent = colors.accent
            val target = state.places.getOrNull(selected)?.let(::pos)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val u = size.width / w // dp → px
                val c = Offset(cx * u, cy * u)
                drawCircle(warning.copy(alpha = 0.18f), radius = windRadius * u, center = c)
                drawCircle(
                    warning, radius = windRadius * u, center = c,
                    style = Stroke(width = 1.5f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * u, 5f * u))),
                )
                target?.let { (tx, ty) ->
                    drawLine(
                        accent, start = c, end = Offset(tx * u, ty * u), strokeWidth = 3f * u, cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * u, 7f * u)),
                    )
                }
                drawCircle(Color.White, radius = 9f * u, center = c)
                drawCircle(warning, radius = 6f * u, center = c)
            }
            MapLabel("지금 여기", null, Modifier.offset(x = (cx - 30).dp, y = (cy - 40).dp))
            val spots = spreadMarkers(state.places.map(::pos))
            state.places.forEachIndexed { i, place ->
                val (x, y) = spots[i]
                val isSelected = i == selected
                Row(
                    modifier = Modifier.offset(x = (x - 14).dp, y = (y - 14).dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier.size(28.dp).clip(CircleShape).background(Color.White).padding(2.dp)
                            .clip(CircleShape).background(if (isSelected) accent else colors.primaryButton),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "${i + 1}", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                    // 칩은 선택한 후보에만 (후보끼리 가까우면 칩이 겹쳐 읽을 수 없었음)
                    // 캡슐에는 장소 이름만 (거리·바람은 오른쪽 카드에 있음, 유저 요청)
                    if (isSelected) MapLabel(place.name, accent)
                }
            }
        }
        Text(
            text = "반경 20km 안에서 찾았어요",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(12.dp).clip(NaruShapes.pill).background(colors.card).padding(horizontal = 10.dp, vertical = 4.dp),
        )
        Row(
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).clip(NaruShapes.pill).background(colors.card)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(10.dp).border(1.5.dp, colors.warningIcon, CircleShape))
            Text(text = legend, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
    }
}

@Composable
private fun MapLabel(text: String, tint: Color?, modifier: Modifier = Modifier) {
    val colors = NaruTheme.colors
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = tint ?: colors.text,
        maxLines = 1,
        modifier = modifier.clip(NaruShapes.pill).background(Color.White).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/**
 * 마커가 [MARKER_GAP]보다 가까우면 뒤 마커를 위아래로 번갈아 비켜 놓는다 (실제로 수백 m 떨어진 후보가 한 점에 겹쳤음).
 * 위치가 조금 어긋나는 대신 번호를 모두 읽을 수 있다.
 */
private fun spreadMarkers(points: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
    val out = mutableListOf<Pair<Float, Float>>()
    for ((x, y) in points) {
        var p = x to y
        var step = 1
        while (out.any { (ox, oy) -> kotlin.math.hypot(ox - p.first, oy - p.second) < MARKER_GAP } && step < 8) {
            val dir = if (step % 2 == 1) 1 else -1
            p = x to y + dir * MARKER_GAP * ((step + 1) / 2)
            step++
        }
        out += p
    }
    return out
}

private const val MARKER_GAP = 32f

/** 지도 가장자리 여백. 번호 마커·칩이 잘리지 않게 */
private const val MAP_MARGIN = 56

/**
 * 피그마 place_card: 흰 카드(선택이면 파란 테두리 2) · 여백 13 · 번호 원 20(선택 파랑 / 나머지 진회색) + 이름 15/18 SemiBold ·
 * "4.2km, 차로 9분" 12/14 · 꼬리표(바람 약함 파랑, 시설 회색) 19 높이
 */
@Composable
private fun PlaceCard(number: Int, place: NearbyPlace, weather: NightWeather?, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = NaruTheme.colors
    NaruCard(
        modifier = if (selected) modifier.border(BorderStroke(2.dp, colors.accent), NaruShapes.card) else modifier,
        onClick = onClick,
        contentPadding = PaddingValues(13.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(
                    modifier = Modifier.size(20.dp).clip(CircleShape).background(if (selected) colors.accent else NUM_GRAY),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "$number", style = AltNumStyle, color = Color.White)
                }
                Text(text = place.name, style = AltNameStyle, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = "%.1fkm, 차로 %d분".format(place.distanceKm, Alternatives.driveMinutes(place.distanceKm)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textTertiary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Alternatives.windLabel(weather)?.let { label ->
                    val strong = weather?.strongWind == true
                    Tag(label, if (strong) colors.danger else colors.accent, if (strong) colors.warningBadge else TAG_BLUE)
                }
                for (facility in place.facilities.take(2)) Tag(facility, colors.textTertiary, TAG_GRAY)
            }
        }
    }
}

@Composable
private fun Tag(text: String, fg: Color, bg: Color) {
    Text(
        text = text,
        style = AltTagStyle,
        color = fg,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

private val altHhmm: java.time.format.DateTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm")

/** 지도 이미지 요청 횟수와 다시 시도 간격 (1초, 2초 …) */
private const val MAP_ATTEMPTS = 3
private const val MAP_RETRY_DELAY_MS = 1000L

private val ALT_SECTION_GAP = 14.dp
private val WARN_BADGE_BG = Color(0xFFFFF1E6)
private val WARN_BADGE_DOT = Color(0xFFF2711C)
private val WARN_BADGE_TEXT = Color(0xFFD9480F)
private val NUM_GRAY = Color(0xFF4E5968)
private val TAG_BLUE = Color(0xFFE8F3FF)
private val TAG_GRAY = Color(0xFFF2F4F6)

/** 피그마 "가까운 곳 3곳을 찾았어요" 52/62px Bold */
private val AltTitleStyle = TextStyle(fontFamily = Pretendard, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold)

/** 이유 줄·배지 26/31px */
private val AltSubtitleStyle = TextStyle(fontFamily = Pretendard, fontSize = 13.sp, lineHeight = 16.sp)

/** 후보 이름 30/36px SemiBold */
private val AltNameStyle = TextStyle(fontFamily = Pretendard, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)

/** 번호 원 글자 */
private val AltNumStyle = TextStyle(fontFamily = Pretendard, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold)

/** 꼬리표 22/26px */
private val AltTagStyle = TextStyle(fontFamily = Pretendard, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium)

/** 출처 20/24px */
private val AltSourceStyle = TextStyle(fontFamily = Pretendard, fontSize = 10.sp, lineHeight = 12.sp)
