package ai.naru.app.ui.camping

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import ai.naru.app.camping.arrival.NearbyPlace
import ai.naru.app.camping.arrival.AlternativesState
import ai.naru.app.location.LatLng
import android.graphics.Bitmap
import ai.naru.app.camping.ArrivalState
import ai.naru.app.camping.NarrationState
import ai.naru.app.camping.arrival.ArrivalBadge
import ai.naru.app.camping.arrival.ArrivalCard
import ai.naru.app.camping.arrival.ArrivalPresenter
import ai.naru.app.camping.arrival.ArrivalStatus
import ai.naru.app.camping.arrival.CampingPermission
import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.camping.arrival.Site
import ai.naru.app.camping.narration.NarrationMoment
import ai.naru.app.ui.components.BadgeTone
import ai.naru.app.ui.components.CardTone
import ai.naru.app.ui.components.NaruBadge
import ai.naru.app.ui.components.NaruBottomBar
import ai.naru.app.ui.components.NaruCard
import ai.naru.app.ui.components.NaruChip
import ai.naru.app.ui.components.NaruSkeleton
import ai.naru.app.ui.components.NaruSkeletonCard
import ai.naru.app.ui.components.NaruIconCircle
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.NaruSecondaryButton
import ai.naru.app.ui.components.NaruStepHeader
import ai.naru.app.ui.theme.FigmaFrame
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ai.naru.app.ui.theme.Pretendard
import androidx.compose.ui.text.TextStyle
import ai.naru.app.ui.components.NaruInfoPill
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import ai.naru.app.R

/** 도착 안내에서 누를 수 있는 동작 */
data class ArrivalActions(
    val onBack: () -> Unit = {},
    val onSelectSite: (Site) -> Unit = {},
    val onRetrySites: () -> Unit = {},
    val onChangeSite: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    /** [현재 위치로 찾기]: 권한이 없으면 요청한 뒤 위치로 찾는다 */
    val onLocate: () -> Unit = {},
    val onChoosePlaceType: (PlaceType) -> Unit = {},
    /** 근처 야영장 고르기 (이슈 #46) */
    val onChoosePlace: (NearbyPlace) -> Unit = {},
    /** 이동 권장일 때 [다른 곳 찾기] (이슈 #72) */
    val onFindAlternatives: () -> Unit = {},
    /** 다른 곳 찾기 [그래도 여기서 쉴게요] */
    val onStayHere: () -> Unit = {},
    /** 다른 곳 찾기 [N번으로 안내받기] */
    val onGuideTo: (NearbyPlace) -> Unit = {},
    /** 다른 곳 찾기 지도 이미지 (중계 서버 → 네이버 Static Map). 실패하면 null */
    val loadMap: suspend (LatLng, Int, Int, Int) -> Bitmap? = { _, _, _, _ -> null },
)

private val hhmm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 피그마 v2 "도착 안내 1/3" (이슈 #35). 장소를 고르기 전에는 시연 지역 고르기, 고른 뒤에는 판정 결과.
 * 판정·문구는 [ArrivalPresenter]가 정하고, 이 화면은 그리기만 한다.
 */
@Composable
fun ArrivalScreen(
    sites: List<Site>,
    sitesUnavailable: Boolean,
    loadingSite: Site?,
    arrival: ArrivalState?,
    narration: NarrationState?,
    actions: ArrivalActions,
    modifier: Modifier = Modifier,
    locating: Boolean = false,
    /** 시연 지역이 아닌 현재 위치: 장소 유형을 물어본다 */
    askPlaceType: Boolean = false,
    /** 현재 위치 근처의 실제 야영장. 있으면 장소 유형 대신 먼저 보여준다 */
    nearbyPlaces: List<NearbyPlace> = emptyList(),
    loadingPlace: NearbyPlace? = null,
    /** 다른 곳 찾기 화면 (이슈 #72) */
    alternatives: AlternativesState? = null,
) {
    // [지금 이 자리]를 누르면 근처 야영장 대신 장소 유형을 묻는다 (화면 안 상태)
    var stayHere by remember(nearbyPlaces) { mutableStateOf(false) }
    FigmaFrame(modifier = modifier.fillMaxSize().background(NaruTheme.colors.background)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = NaruSpacing.panel, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(ARRIVAL_SECTION_GAP),
        ) {
            // 피그마 v3 도착 안내 ivi_title: 뒤로 + 나루 로고 + 제목 (이슈 #85)
            NaruStepHeader(
                title = if (alternatives != null && arrival != null) "다른 곳 찾기" else "도착 안내 1/3",
                onBack = actions.onBack,
                showLogo = true,
            )
            val loadingName = (loadingSite?.name ?: loadingPlace?.name)?.removeSuffix(" (시연)")
            if (alternatives != null && arrival != null) {
                AlternativesContent(arrival, alternatives, actions, Modifier.weight(1f))
            } else if (locating) {
                ArrivalLoading("현재 위치를 확인하고 있어요", "차량 위치로 근처 장소와 오늘 밤 날씨, 물때를 찾아요.", Modifier.weight(1f))
            } else if (loadingName != null) {
                ArrivalLoading("$loadingName 정보를 불러오고 있어요", "오늘 밤 날씨, 물때, 이용 정보를 조회해요.", Modifier.weight(1f))
            } else if (askPlaceType && nearbyPlaces.isNotEmpty() && !stayHere) {
                NearbyPicker(nearbyPlaces, loadingPlace, actions, onStayHere = { stayHere = true }, Modifier.weight(1f))
            } else if (askPlaceType) {
                PlaceTypeQuestion(actions, Modifier.weight(1f))
            } else if (arrival == null) {
                SitePicker(sites, sitesUnavailable, loadingSite, actions, Modifier.weight(1f))
            } else {
                ArrivalResult(arrival, narration?.takeIf { it.moment == NarrationMoment.ARRIVAL }, actions, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ArrivalResult(arrival: ArrivalState, narration: NarrationState?, actions: ArrivalActions, modifier: Modifier) {
    val colors = NaruTheme.colors
    val p = ArrivalPresenter.present(arrival.site, arrival.conditions, arrival.assessment, arrival.retried, arrival.fetchedAt?.toLocalTime())
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NaruSpacing.gap)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(NaruIcons.Location, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
            val time = arrival.fetchedAt?.let { ", ${it.format(hhmm)}" } ?: ""
            Text(
                text = "${arrival.site.name.removeSuffix(" (시연)")}$time 조회",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textTertiary,
            )
            NaruChip(text = "장소 바꾸기", onClick = actions.onChangeSite)
        }
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = p.title, style = MaterialTheme.typography.headlineMedium, color = colors.text)
                // AI 안내가 보이면 같은 내용의 부제는 숨겨 카드(막대그래프) 높이를 지킨다. 조회 실패의 다시 시도 안내는 남긴다
                p.subtitle?.takeIf { narration == null || p.state == ArrivalStatus.LOOKUP_FAILED }?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                }
            }
            Badge(p.badge, p.badgeText)
        }
        narration?.let { NarrationLine(it) }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(NaruSpacing.gap)) {
            for (card in p.cards) ArrivalInfoCard(card, Modifier.weight(1f).fillMaxHeight())
        }
        NaruBottomBar(note = p.note) {
            if (p.buttons.confirmIsPrimary) {
                NaruPrimaryButton(text = p.buttons.confirmText, onClick = actions.onConfirm)
            } else {
                NaruSecondaryButton(text = p.buttons.confirmText, onClick = actions.onConfirm)
            }
            if (p.buttons.showRetry) NaruPrimaryButton(text = "한 번 더 불러오기", onClick = actions.onRetry)
            if (p.state == ArrivalStatus.MOVE) NaruPrimaryButton(text = "다른 곳 찾기", onClick = actions.onFindAlternatives)
        }
    }
}

/**
 * 불러오는 중: 결과 화면과 같은 배치(조회 줄 → 제목 → 카드 3장 → 하단 바)에 자리 표시를 보여 준다.
 * 결과가 오면 같은 자리에 내용만 채워져 화면이 튀지 않는다.
 */
@Composable
private fun ArrivalLoading(title: String, body: String, modifier: Modifier) {
    val colors = NaruTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NaruSpacing.gap)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(NaruIcons.Location, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
            NaruSkeleton(Modifier.width(160.dp).height(14.dp))
        }
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = title, style = ArrivalTitleStyle, color = colors.text)
                Text(text = body, style = MaterialTheme.typography.bodyMedium, color = colors.textDescription)
            }
            NaruSkeleton(Modifier.width(110.dp).height(32.dp), NaruShapes.pill)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(NaruIcons.Sparkle, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
            Text(text = "나루가 오늘 밤 정보를 모으고 있어요…", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(NaruSpacing.gap)) {
            repeat(3) { NaruSkeletonCard(Modifier.weight(1f).fillMaxHeight()) }
        }
        NaruBottomBar(note = "조회 시점의 정보예요. 장소의 안전과 이용 가능 여부는 직접 확인해 주세요.") {
            NaruSkeleton(Modifier.width(140.dp).height(48.dp))
        }
    }
}

/** 나루 AI 멘트 (판정은 위의 제목·배지가 규칙으로 정한 값) */
@Composable
private fun NarrationLine(narration: NarrationState) {
    val colors = NaruTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(NaruIcons.Sparkle, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
        Text(
            text = if (narration.pending) "나루가 안내를 다듬고 있어요…" else narration.text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            // 안내가 길어져도 카드 높이를 지키도록 두 줄까지 (전체 문장은 음성으로 읽는다)
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Badge(badge: ArrivalBadge, text: String) {
    when (badge) {
        ArrivalBadge.INFO -> NaruBadge(text, BadgeTone.INFO, icon = NaruIcons.Check)
        ArrivalBadge.CHECK -> NaruBadge(text, BadgeTone.NEUTRAL, icon = NaruIcons.Location)
        ArrivalBadge.MOVE -> NaruBadge(text, BadgeTone.WARNING, icon = NaruIcons.Wind)
    }
}

/**
 * 피그마에 없는 선택 화면의 제목 영역 (이슈 #85). v3 도착 결과 화면과 같은 구조:
 * 안내 줄(아이콘 16 + 12/14 검정 64%) 위에 큰 제목 28/36 Bold.
 */
@Composable
private fun ArrivalHeading(title: String, icon: ImageVector? = null, note: String? = null) {
    val colors = NaruTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null && note != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, contentDescription = null, tint = colors.text, modifier = Modifier.size(16.dp))
                Text(text = note, style = MaterialTheme.typography.bodyMedium, color = colors.textDescription)
            }
        }
        Text(text = title, style = ArrivalTitleStyle, color = colors.text)
    }
}

/** 선택 카드 아래 상태 알약. [accent]면 파랑(등록·인허가), 아니면 회색(확인 필요) */
private data class ChoicePill(val text: String, val accent: Boolean)

/**
 * 피그마에 없는 선택 카드 (이슈 #85). 내용이 적은 카드라 v3 홈 모드 카드 구조를 따른다:
 * 위 그림 띠 120(피그마 v3 밤 분위기 테마 그림) ·
 * 아래 여백 18 · 라벨 14/17 Medium 파랑 · 이름 18/24 Bold(최소 2줄) · 설명 12/14 · 맨 아래 상태 알약.
 * 카드 어디를 눌러도 고른 것으로 본다.
 */
@Composable
private fun ArrivalChoiceCard(
    type: PlaceType,
    label: String,
    name: String,
    lines: List<String>,
    pill: ChoicePill?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    val colors = NaruTheme.colors
    NaruCard(modifier = modifier.fillMaxHeight(), onClick = onClick, contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.fillMaxSize()) {
            PlaceArt(type)
            Column(modifier = Modifier.weight(1f).padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = label, style = ChoiceLabelStyle, color = colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // 장소 이름은 줄이지 않는다. 최소 두 줄 자리를 잡아 짧은 이름도 같은 높이, 더 길면 그대로 다 보인다
                Text(text = name, style = ChoiceNameStyle, color = colors.text, minLines = 2)
                Spacer(Modifier.weight(1f))
                // 시설·상태·버튼은 카드 아래에 붙여 이름 길이와 상관없이 세 카드에서 같은 위치에 둔다
                for (line in lines) {
                    Text(text = line, style = MaterialTheme.typography.bodyMedium, color = colors.textDescription)
                }
                // 카드 전체가 버튼이라 [고르기]는 두지 않는다. 고른 뒤 불러오는 동안은 상태 알약 자리에 표시
                val shown = if (loading) ChoicePill("불러오는 중…", accent = true) else pill
                shown?.let {
                    Spacer(Modifier.height(4.dp))
                    NaruInfoPill(text = it.text, icon = if (it.accent) NaruIcons.Check else NaruIcons.Location, accent = it.accent)
                }
            }
        }
    }
}

/**
 * 카드 위 그림 띠. 피그마 v3 "차박 모드/밤 분위기" 테마 카드 그림(theme_art/해변·숲·호수, 511×240px)을
 * 그대로 쓴다 (유저가 카드째 내보낸 PNG에서 그림 부분만 잘라 냄). 카드 모서리는 [NaruCard]가 둥글게 자른다.
 */
@Composable
private fun PlaceArt(type: PlaceType) {
    val art = when (type) {
        PlaceType.BEACH -> R.drawable.place_art_beach
        PlaceType.FOREST -> R.drawable.place_art_forest
        PlaceType.LAKE -> R.drawable.place_art_lake
    }
    Image(
        painter = painterResource(art),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().height(PLACE_ART_HEIGHT),
    )
}

/** 제목과 카드 사이 추가 여백 (섹션 간격 14에 더함) */
private val HEADING_EXTRA_GAP = 12.dp

/** 선택 카드 높이 (피그마 v3 밤 분위기 테마 카드 584px). 화면을 다 채우면 길쭉해 보여 고정 */
private val CHOICE_CARD_HEIGHT = 292.dp

/** 그림 띠 높이 (피그마 theme_art 240px) */
private val PLACE_ART_HEIGHT = 120.dp

/** 차량 위치 연동 전: 시연 지역 3곳 중에서 고른다 (피그마에 없는 화면, 이슈 #85) */
@Composable
private fun SitePicker(sites: List<Site>, unavailable: Boolean, loading: Site?, actions: ArrivalActions, modifier: Modifier) {
    val colors = NaruTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ARRIVAL_SECTION_GAP)) {
        // 제목+카드 묶음을 헤더와 하단 바 사이 세로 가운데에 (위아래 남는 공간을 반씩)
        Spacer(Modifier.weight(1f))
        ArrivalHeading("어디에 도착했나요?", NaruIcons.Location, "현재 위치로 장소를 찾지 못했어요")
        // 제목을 카드에서 조금 띄워 위로 (가운데 정렬은 유지)
        Spacer(Modifier.height(HEADING_EXTRA_GAP))
        if (unavailable && sites.isEmpty()) {
            Text(text = "장소 정보를 불러오지 못했어요. 네트워크 연결을 확인해 주세요.", style = MaterialTheme.typography.bodyLarge, color = colors.text)
            NaruSecondaryButton(text = "다시 불러오기", onClick = actions.onRetrySites)
            return
        }
        Row(modifier = Modifier.height(CHOICE_CARD_HEIGHT), horizontalArrangement = Arrangement.spacedBy(ARRIVAL_CARD_GAP)) {
            for (site in sites) {
                ArrivalChoiceCard(
                    type = site.placeType,
                    label = site.placeType.title(),
                    name = site.name.removeSuffix(" (시연)"),
                    lines = listOfNotNull(site.facilities.takeIf { it.isNotEmpty() }?.let { "시설: ${it.joinToString(", ")}" }),
                    pill = ChoicePill(site.permission.text(), accent = site.permission == CampingPermission.ALLOWED),
                    onClick = { if (loading == null) actions.onSelectSite(site) },
                    loading = loading == site,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        NaruBottomBar(note = "고른 장소의 오늘 밤 날씨와 물때를 조회해요.", noteIcon = NaruIcons.Check) {
            NaruSecondaryButton(text = "현재 위치로 찾기", onClick = actions.onLocate)
        }
    }
}

/**
 * 시연 지역이 아닌 곳: 좌표만으로는 해변·숲·호수를 알 수 없어 한 번 묻는다 (테마·물때 판단에 필요).
 * 허용 여부·시설 데이터가 없어 판정은 "현장 확인 필요" 쪽으로 보수적으로 나온다. (피그마에 없는 화면, 이슈 #85)
 */
@Composable
private fun PlaceTypeQuestion(actions: ArrivalActions, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ARRIVAL_SECTION_GAP)) {
        // 제목+카드 묶음을 헤더와 하단 바 사이 세로 가운데에 (위아래 남는 공간을 반씩)
        Spacer(Modifier.weight(1f))
        ArrivalHeading("어떤 곳인가요?")
        // 제목을 카드에서 조금 띄워 위로 (가운데 정렬은 유지)
        Spacer(Modifier.height(HEADING_EXTRA_GAP))
        Row(modifier = Modifier.height(CHOICE_CARD_HEIGHT), horizontalArrangement = Arrangement.spacedBy(ARRIVAL_CARD_GAP)) {
            for (type in PlaceType.entries) {
                ArrivalChoiceCard(
                    type = type,
                    label = "장소 유형",
                    name = type.title(),
                    lines = listOf(type.hint()),
                    pill = null,
                    onClick = { actions.onChoosePlaceType(type) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        NaruBottomBar(note = "등록된 차박 장소가 아니라 허용 여부는 현장에서 확인해 주세요.", noteIcon = NaruIcons.Check) {}
    }
}

/** 근처 실제 야영장 (한국관광공사 고캠핑, 거리순 가까운 3곳). 피그마에 없는 화면 (이슈 #85) */
@Composable
private fun NearbyPicker(
    places: List<NearbyPlace>,
    loadingPlace: NearbyPlace?,
    actions: ArrivalActions,
    onStayHere: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ARRIVAL_SECTION_GAP)) {
        // 제목+카드 묶음을 헤더와 하단 바 사이 세로 가운데에 (위아래 남는 공간을 반씩)
        Spacer(Modifier.weight(1f))
        ArrivalHeading("근처 차박 장소")
        // 제목을 카드에서 조금 띄워 위로 (가운데 정렬은 유지)
        Spacer(Modifier.height(HEADING_EXTRA_GAP))
        Row(modifier = Modifier.height(CHOICE_CARD_HEIGHT), horizontalArrangement = Arrangement.spacedBy(ARRIVAL_CARD_GAP)) {
            for (place in places.take(NEARBY_SHOWN)) {
                ArrivalChoiceCard(
                    type = place.placeType ?: PlaceType.FOREST,
                    label = listOfNotNull("%.1fkm".format(place.distanceKm), place.kind?.split(",")?.firstOrNull()?.trim()).joinToString(" · "),
                    name = place.name,
                    lines = listOfNotNull(place.facilities.takeIf { it.isNotEmpty() }?.let { "시설: ${it.take(3).joinToString(", ")}" }),
                    pill = nearbyPill(place),
                    onClick = { if (loadingPlace == null) actions.onChoosePlace(place) },
                    loading = loadingPlace == place,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        NaruBottomBar(note = NEARBY_SOURCE_NOTE, noteIcon = NaruIcons.Check) {
            NaruSecondaryButton(text = "지금 이 자리", onClick = onStayHere)
        }
    }
}

/** 근처 야영장 알약: 인허가 등록(파랑) > 자동차야영장(파랑) > 확인 필요(회색). 등록 사실만 말한다 (AGENTS 5장) */
private fun nearbyPill(place: NearbyPlace): ChoicePill = when {
    place.licensed -> ChoicePill("인허가 등록", accent = true)
    place.permission == CampingPermission.ALLOWED -> ChoicePill("자동차야영장", accent = true)
    else -> ChoicePill("차박 가능 여부 확인 필요", accent = false)
}

/** 화면 섹션 사이 (피그마 v3 28px) */
private val ARRIVAL_SECTION_GAP = 14.dp

/** 카드 사이 (피그마 v3 도착 카드 24px) */
private val ARRIVAL_CARD_GAP = 12.dp

/** 화면 큰 제목 (피그마 v3 도착 안내 56/72px Bold) */
private val ArrivalTitleStyle = TextStyle(fontFamily = Pretendard, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)

/** 선택 카드 라벨 (v3 홈 카드 라벨 "쉼표 모드" 28/34px Medium) */
private val ChoiceLabelStyle = TextStyle(fontFamily = Pretendard, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)

/** 선택 카드 이름. 장소 이름이 길어 v3 titleLarge(20)보다 한 단계 작게 (피그마에 없는 화면) */
private val ChoiceNameStyle = TextStyle(fontFamily = Pretendard, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)

private const val NEARBY_SHOWN = 3

private fun PlaceType.title() = when (this) {
    PlaceType.BEACH -> "해변"
    PlaceType.FOREST -> "숲"
    PlaceType.LAKE -> "호수"
}

private fun PlaceType.hint() = when (this) {
    PlaceType.BEACH -> "바닷가, 해수욕장"
    PlaceType.FOREST -> "산, 캠핑장, 휴양림"
    PlaceType.LAKE -> "호숫가, 강가, 저수지"
}

@Composable
private fun PlaceType.icon(): ImageVector = when (this) {
    PlaceType.BEACH -> NaruIcons.Tide
    PlaceType.FOREST -> NaruIcons.Tent
    PlaceType.LAKE -> NaruIcons.Moon
}

/** 근처 야영장 출처 (고캠핑 + 인허가 영업상태, 이슈 #69) */
internal const val NEARBY_SOURCE_NOTE =
    "출처: 한국관광공사 고캠핑 정보, 행정안전부 지방행정 인허가 데이터. 오늘 밤 이용 가능 여부는 현장에서 확인해 주세요."

/**
 * 근처 야영장 카드의 허용 표시. 인허가 영업 중 > 고캠핑 업종이 자동차야영장 > 확인 필요.
 * "차박해도 됩니다" 같은 보장 표현은 쓰지 않는다 (AGENTS 5장): 등록 사실만 말한다
 */
internal fun nearbyPermissionText(place: NearbyPlace): String = when {
    place.licensed -> "인허가 등록 자동차야영장"
    place.permission == CampingPermission.ALLOWED -> "자동차야영장"
    else -> "차박 가능 여부 확인 필요"
}

private fun CampingPermission.text() = when (this) {
    CampingPermission.ALLOWED -> "등록된 차박 장소"
    CampingPermission.UNKNOWN -> "차박 허용 여부 확인 필요"
    CampingPermission.PROHIBITED -> "차박 금지 장소"
}

@Preview(widthDp = 850, heightDp = 590)
@Composable
private fun ArrivalScreenMovePreview() {
    val site = Site("demo-beach", "태안 꽃지해수욕장 (시연)", PlaceType.BEACH, CampingPermission.UNKNOWN, listOf("화장실"))
    val conditions = ai.naru.app.camping.arrival.SiteConditions(
        weather = ai.naru.app.camping.arrival.NightWeather(3f, ai.naru.app.camping.arrival.Precipitation.NONE, strongWind = true, maxWindMs = 14f),
        highTides = listOf(LocalTime.of(2, 14)),
        lowTides = listOf(LocalTime.of(8, 31)),
    )
    val assessment = ai.naru.app.camping.arrival.ArrivalRules.assess(site, conditions)
    NaruTheme {
        ArrivalScreen(
            sites = listOf(site),
            sitesUnavailable = false,
            loadingSite = null,
            arrival = ArrivalState(site, conditions, assessment, fetchedAt = LocalDateTime.of(2026, 11, 13, 16, 20)),
            narration = null,
            actions = ArrivalActions(),
        )
    }
}
