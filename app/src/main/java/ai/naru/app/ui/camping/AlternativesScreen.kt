package ai.naru.app.ui.camping

import ai.naru.app.camping.ArrivalState
import ai.naru.app.camping.arrival.Alternatives
import ai.naru.app.camping.arrival.AlternativesState
import ai.naru.app.camping.arrival.NearbyPlace
import ai.naru.app.camping.arrival.NightWeather
import kotlin.math.roundToInt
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
import ai.naru.app.ui.components.BadgeTone
import ai.naru.app.ui.components.NaruBadge
import ai.naru.app.ui.components.NaruBottomBar
import ai.naru.app.ui.components.NaruCard
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.NaruSecondaryButton
import ai.naru.app.ui.components.NaruSkeleton
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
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

/**
 * 피그마 v3 "다른 곳 찾기" (이슈 #72). 왼쪽 네이버 정적 지도, 오른쪽 후보 카드 3장.
 * 지도는 중심·레벨을 고정해 받고, 마커·점선(직선)·바람 원은 앱이 그린다.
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
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NaruSpacing.gap)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val title = when {
                    state.loading -> "가까운 곳을 찾고 있어요"
                    state.places.isEmpty() -> "가까운 곳을 찾지 못했어요"
                    else -> "가까운 곳 ${state.places.size}곳을 찾았어요"
                }
                Text(text = title, style = MaterialTheme.typography.headlineMedium, color = colors.text)
                Text(
                    text = if (state.places.isEmpty() && !state.loading) "$reason 근처 등록 야영장 정보를 불러오지 못했어요." else if (state.sortedByWind) "$reason 바람이 덜 부는 곳을 먼저 골랐어요." else if (Alternatives.minDistanceKm(arrival.assessment) > 0) "$reason 같은 예보 범위(2.5km) 밖에서 가까운 등록 야영장을 골랐어요." else "$reason 가까운 등록 야영장을 골랐어요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textTertiary,
                )
            }
            NaruBadge(badge, BadgeTone.WARNING, icon = NaruIcons.Wind)
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(NaruSpacing.gap)) {
            MapPanel(state, selected, "$badge 지역", actions, Modifier.weight(1.3f).fillMaxHeight())
            Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(NaruSpacing.small)) {
                if (state.loading) {
                    repeat(3) { NaruSkeleton(Modifier.fillMaxWidth().weight(1f)) }
                } else {
                    state.places.forEachIndexed { i, place ->
                        PlaceCard(i + 1, place, state.weather[place.id], selected == i, { selected = i }, Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }
        NaruBottomBar(note = "추천한 곳도 현장 상황은 직접 확인해 주세요. 출처: 한국관광공사 고캠핑, 지도 ⓒ NAVER Corp.") {
            NaruSecondaryButton(text = "그래도 여기서 쉴게요", onClick = actions.onStayHere)
            val target = state.places.getOrNull(selected)
            if (target != null) {
                NaruPrimaryButton(text = "${selected + 1}번으로 안내받기", onClick = { actions.onGuideTo(target) })
            }
        }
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
        LaunchedEffect(origin, level, w, h, state.loading) {
            if (origin == null || level == null || state.loading) return@LaunchedEffect
            bitmap = actions.loadMap(origin, level, w, h)
        }
        bitmap?.let {
            Image(it.asImageBitmap(), contentDescription = "근처 후보 지도", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        } ?: Text(
            text = if (state.loading) "지도를 불러오는 중…" else "지도를 불러오지 못했어요",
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
                    if (isSelected) {
                        val minutes = Alternatives.driveMinutes(place.distanceKm)
                        val wind = state.weather[place.id]?.maxWindMs?.let { " · ${it.roundToInt()}m/s" } ?: ""
                        MapLabel("${place.name} ${minutes}분$wind", accent)
                    }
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

@Composable
private fun PlaceCard(number: Int, place: NearbyPlace, weather: NightWeather?, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = NaruTheme.colors
    NaruCard(
        modifier = if (selected) modifier.border(BorderStroke(2.dp, colors.accent), NaruShapes.card) else modifier,
        onClick = onClick,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.size(22.dp).clip(CircleShape).background(if (selected) colors.accent else colors.primaryButton),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "$number", style = MaterialTheme.typography.labelMedium, color = colors.onPrimaryButton)
                }
                Text(text = place.name, style = MaterialTheme.typography.titleMedium, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = "%.1fkm, 차로 약 %d분".format(place.distanceKm, Alternatives.driveMinutes(place.distanceKm)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            Alternatives.windLabel(weather)?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (weather?.strongWind == true) colors.warningIcon else colors.accent,
                    modifier = Modifier.clip(NaruShapes.pill)
                        .background(if (weather?.strongWind == true) colors.warningBadge else colors.accentContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            val tags = listOfNotNull(nearbyPermissionText(place)) + place.facilities.take(2)
            Text(
                text = tags.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
