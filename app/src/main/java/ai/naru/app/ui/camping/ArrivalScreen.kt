package ai.naru.app.ui.camping

import androidx.annotation.DrawableRes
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
import ai.naru.app.ui.components.CardTone
import ai.naru.app.ui.components.NaruBottomBar
import ai.naru.app.ui.components.NaruCard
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
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import ai.naru.app.R

/** 도착 안내에서 누를 수 있는 동작 */
data class ArrivalActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    /** [다시 찾기]: 권한이 없으면 요청한 뒤 차량 위치로 찾는다 */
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
 * 피그마 v3 "도착 안내 1/3" (이슈 #35 → #87). 차량 위치로 근처 장소를 찾아 판정 결과를 보여 준다.
 * 위치를 못 찾으면 [다시 찾기] 안내 (시연 지역 고르기는 없앰, 이슈 #89).
 * 판정·문구는 [ArrivalPresenter]가 정하고, 이 화면은 그리기만 한다.
 */
@Composable
fun ArrivalScreen(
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
                LocationFailed(actions, Modifier.weight(1f))
            } else {
                ArrivalResult(arrival, narration?.takeIf { it.moment == NarrationMoment.ARRIVAL }, actions, Modifier.weight(1f))
            }
        }
    }
}

/**
 * 도착 결과 (피그마 v3 "도착 안내 - 걱정 없음 / 현장 확인 / 이동 권장 / 불러오기 실패", 이슈 #87).
 * 📍 조회 줄 + 큰 제목 + 오른쪽 상태 알약 → (준비된 안내 문장) → 카드 3장 → 하단 안내 + 버튼.
 * 피그마에 없는 [장소 바꾸기]·회색 부제는 두지 않는다 (장소 바꾸기는 ← 뒤로). 안내 문장은 유저 결정으로 남김.
 */
@Composable
private fun ArrivalResult(arrival: ArrivalState, narration: NarrationState?, actions: ArrivalActions, modifier: Modifier) {
    val p = ArrivalPresenter.present(arrival.site, arrival.conditions, arrival.assessment, arrival.retried, arrival.fetchedAt?.toLocalTime())
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ARRIVAL_SECTION_GAP)) {
        val time = arrival.fetchedAt?.let { ", ${it.format(hhmm)}" } ?: ""
        ResultHeading(
            note = "${arrival.site.name.removeSuffix(" (시연)")}$time 확인",
            title = p.title,
            badge = p.badge,
            badgeText = p.badgeText,
        )
        narration?.let { NarrationLine(it) }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(ARRIVAL_CARD_GAP)) {
            for (card in p.cards) ArrivalInfoCard(card, Modifier.weight(1f).fillMaxHeight())
        }
        NaruBottomBar(note = p.note) {
            if (p.buttons.confirmIsPrimary) {
                NaruPrimaryButton(text = p.buttons.confirmText, onClick = actions.onConfirm)
            } else {
                NaruSecondaryButton(text = p.buttons.confirmText, onClick = actions.onConfirm)
            }
            if (p.buttons.showRetry) NaruPrimaryButton(text = "다시 불러오기", onClick = actions.onRetry)
            if (p.state == ArrivalStatus.MOVE) NaruPrimaryButton(text = "가까운 곳 찾기", onClick = actions.onFindAlternatives)
        }
    }
}

/** 결과 제목 영역: 왼쪽 📍 조회 줄 + 큰 제목, 오른쪽 아래 맞춤 상태 알약 (피그마 status 93×30) */
@Composable
private fun ResultHeading(note: String, title: String, badge: ArrivalBadge, badgeText: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f)) { ArrivalHeading(title, NaruIcons.Location, note) }
        StatusBadge(badge, badgeText)
    }
}

/**
 * 불러오는 중: 결과 화면과 같은 배치(조회 줄 → 제목 → 카드 3장 → 하단 바)에 자리 표시를 보여 준다.
 * 결과가 오면 같은 자리에 내용만 채워져 화면이 튀지 않는다.
 */
@Composable
private fun ArrivalLoading(title: String, body: String, modifier: Modifier) {
    val colors = NaruTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ARRIVAL_SECTION_GAP)) {
        // 결과 화면과 같은 배치: 📍 조회 줄 + 큰 제목, 오른쪽 상태 알약 자리
        Row(verticalAlignment = Alignment.Bottom) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(NaruIcons.Location, contentDescription = null, tint = colors.text, modifier = Modifier.size(16.dp))
                    Text(text = body, style = MaterialTheme.typography.bodyMedium, color = colors.textDescription)
                }
                Text(text = title, style = ArrivalTitleStyle, color = colors.text)
            }
            NaruSkeleton(Modifier.width(93.dp).height(30.dp), NaruShapes.pill)
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(ARRIVAL_CARD_GAP)) {
            repeat(3) { NaruSkeletonCard(Modifier.weight(1f).fillMaxHeight()) }
        }
        NaruBottomBar(note = "현장 상황은 직접 확인해 주세요") {
            NaruSkeleton(Modifier.width(140.dp).height(50.dp))
        }
    }
}

/** 나루 안내 문장 (준비된 문장, 판정은 위의 제목·알약이 규칙으로 정한 값) */
@Composable
private fun NarrationLine(narration: NarrationState) {
    val colors = NaruTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // 준비된 문장을 음성으로도 읽어 준다 (AI 생성 아님, #79) → ✨ 대신 소리 아이콘
        Icon(NaruIcons.Sound, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
        Text(
            text = if (narration.pending) "나루가 안내를 준비하고 있어요…" else narration.text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textStrong,
            // 안내가 길어져도 카드 높이를 지키도록 두 줄까지 (전체 문장은 음성으로 읽는다)
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 피그마 v3 상태 알약: 정보 확인(파랑 ✓) / 현장 확인 필요(회색 📍) / 이동 권장(빨강 ❗). 높이 30, 글자 13/18 Medium */
@Composable
private fun StatusBadge(badge: ArrivalBadge, text: String) {
    val colors = NaruTheme.colors
    val (bg, fg, icon) = when (badge) {
        ArrivalBadge.INFO -> Triple(colors.accent.copy(alpha = 0.1f), colors.accent, NaruIcons.Check)
        ArrivalBadge.CHECK -> Triple(colors.basicButton, colors.text, NaruIcons.Location)
        ArrivalBadge.MOVE -> Triple(colors.danger.copy(alpha = 0.12f), colors.danger, NaruIcons.Error)
    }
    Row(
        modifier = Modifier.height(30.dp).clip(NaruShapes.pill).background(bg).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // 이동 권장 아이콘은 피그마에서 검정 원(빨간 글자와 대비)
        Icon(icon, contentDescription = null, tint = if (badge == ArrivalBadge.MOVE) colors.text else fg, modifier = Modifier.size(16.dp))
        Text(text = text, style = StatusBadgeStyle, color = fg)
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
    /** 장소 사진. 없으면 장소 유형 그림 */
    @DrawableRes photo: Int? = null,
) {
    val colors = NaruTheme.colors
    NaruCard(modifier = modifier.fillMaxHeight(), onClick = onClick, contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.fillMaxSize()) {
            PlaceArt(type, photo = photo)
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
 * 카드 위 그림 띠. 피그마 v3 "밤 분위기" 테마 카드 그림(해변·숲·호수)을 쓴다.
 * 2026-12-03 새 그림으로 교체(이슈 #111): 유저가 보낸 화면 캡처에서 그림 부분만 잘라 냄(약 384×172px).
 * 카드 모서리는 [NaruCard]가 둥글게 자른다.
 */
@Composable
internal fun PlaceArt(
    type: PlaceType,
    modifier: Modifier = Modifier.fillMaxWidth().height(PLACE_ART_HEIGHT),
    @DrawableRes photo: Int? = null,
) {
    val art = photo ?: when (type) {
        PlaceType.BEACH -> R.drawable.place_art_beach
        PlaceType.FOREST -> R.drawable.place_art_forest
        PlaceType.LAKE -> R.drawable.place_art_lake
    }
    Image(
        painter = painterResource(art),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

/** 제목과 카드 사이 추가 여백 (섹션 간격 14에 더함) */
private val HEADING_EXTRA_GAP = 12.dp

/** 선택 카드 높이 (피그마 v3 밤 분위기 테마 카드 584px). 화면을 다 채우면 길쭉해 보여 고정 */
private val CHOICE_CARD_HEIGHT = 292.dp

/** 그림 띠 높이 (피그마 theme_art 240px) */
private val PLACE_ART_HEIGHT = 120.dp

/**
 * 차량 위치로 장소를 찾지 못함: 위치 권한 없음·위치 없음·서버 실패 (이슈 #89, 시연 지역 고르기 대신).
 * 값을 추정하지 않고 다시 찾기만 제안한다 (AGENTS 5장).
 */
@Composable
private fun LocationFailed(actions: ArrivalActions, modifier: Modifier) {
    val colors = NaruTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ARRIVAL_SECTION_GAP)) {
        Spacer(Modifier.weight(1f))
        ArrivalHeading("차량 위치를 확인하지 못했어요")
        Text(
            text = "위치 권한이 꺼져 있거나 네트워크 연결이 불안정할 수 있어요.\n위치를 찾으면 근처 차박 장소와 오늘 밤 날씨, 물때를 알려 드려요.",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textDescription,
        )
        Spacer(Modifier.weight(1f))
        NaruBottomBar(note = "위치 권한은 홈 ▾ 메뉴의 권한 설정에서도 켤 수 있어요") {
            NaruPrimaryButton(text = "다시 찾기", onClick = actions.onLocate)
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
                    photo = DemoPlacePhotos.of(place.id),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        NaruBottomBar(note = NEARBY_SOURCE_NOTE, noteIcon = NaruIcons.Check) {
            NaruSecondaryButton(text = "지금 이 자리", onClick = onStayHere)
        }
    }
}

/**
 * 시연 위치(몽산포) 근처 야영장의 실제 사진 (이슈 #107, 유저 제공). 고캠핑 contentId로 찾는다.
 * 사진이 없는 장소는 장소 유형 그림을 쓴다. 3번 사진 출처: 한국관광공사
 */
internal object DemoPlacePhotos {
    private val PHOTOS = mapOf(
        "6984" to R.drawable.place_photo_6984, // 몽산포자동차야영장
        "101581" to R.drawable.place_photo_101581, // 몽산포해변캠핑장
        "1095" to R.drawable.place_photo_1095, // 몽산포 홀리데이파크
    )

    @DrawableRes
    fun of(placeId: String): Int? = PHOTOS[placeId]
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

/** 상태 알약 글자 (피그마 26/36px Medium) */
private val StatusBadgeStyle = TextStyle(fontFamily = Pretendard, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)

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
            loadingSite = null,
            arrival = ArrivalState(site, conditions, assessment, fetchedAt = LocalDateTime.of(2026, 11, 13, 16, 20)),
            narration = null,
            actions = ArrivalActions(),
        )
    }
}
