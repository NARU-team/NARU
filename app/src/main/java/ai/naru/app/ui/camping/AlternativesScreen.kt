package ai.naru.app.ui.camping

import ai.naru.app.camping.ArrivalState
import ai.naru.app.camping.arrival.Alternatives
import ai.naru.app.camping.arrival.AlternativesState
import ai.naru.app.camping.arrival.NearbyPlace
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

/** 지도 요청 크기(px). 서버가 scale=2로 받아 두 배 해상도 이미지가 온다 */
private const val MAP_W = 560
private const val MAP_H = 440

/**
 * 피그마 v3 "다른 곳 찾기" (이슈 #72). 왼쪽 네이버 정적 지도, 오른쪽 후보 카드 3장.
 * 빠른 구현 우선: 점선 경로·바람 범위 원은 후속.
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
                    text = if (state.places.isEmpty() && !state.loading) "$reason 근처 등록 야영장 정보를 불러오지 못했어요." else "$reason 가까운 등록 야영장을 골랐어요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textTertiary,
                )
            }
            NaruBadge(badge, BadgeTone.WARNING, icon = NaruIcons.Wind)
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(NaruSpacing.gap)) {
            MapPanel(state, actions, Modifier.weight(1.3f).fillMaxHeight())
            Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(NaruSpacing.small)) {
                if (state.loading) {
                    repeat(3) { NaruSkeleton(Modifier.fillMaxWidth().weight(1f)) }
                } else {
                    state.places.forEachIndexed { i, place ->
                        PlaceCard(i + 1, place, selected == i, { selected = i }, Modifier.fillMaxWidth().weight(1f))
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
private fun MapPanel(state: AlternativesState, actions: ArrivalActions, modifier: Modifier) {
    val colors = NaruTheme.colors
    var bitmap by remember(state.origin, state.places) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(state.origin, state.places) {
        val origin: LatLng = state.origin ?: return@LaunchedEffect
        if (state.loading) return@LaunchedEffect
        bitmap = actions.loadMap(origin, state.places, MAP_W, MAP_H)
    }
    Box(modifier = modifier.clip(NaruShapes.card).background(colors.segment)) {
        bitmap?.let {
            Image(it.asImageBitmap(), contentDescription = "근처 후보 지도", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } ?: Text(
            text = if (state.loading) "지도를 불러오는 중…" else "지도 이미지 자리",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textTertiary,
            modifier = Modifier.align(Alignment.Center),
        )
        Text(
            text = "반경 20km 안에서 찾았어요",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(12.dp).clip(NaruShapes.pill).background(colors.card).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun PlaceCard(number: Int, place: NearbyPlace, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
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
