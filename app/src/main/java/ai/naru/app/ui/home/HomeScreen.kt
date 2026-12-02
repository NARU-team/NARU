package ai.naru.app.ui.home

import ai.naru.app.R
import ai.naru.app.camping.EndReason
import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.camping.bedtime.TempFeedback
import ai.naru.app.camping.morning.RestoreReport
import ai.naru.app.camping.record.SessionRecord
import ai.naru.app.ui.camping.RestoreSummary
import ai.naru.app.ui.components.NaruCard
import ai.naru.app.ui.components.NaruInfoPill
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.NaruSecondaryButton
import ai.naru.app.ui.components.NaruStatusPill
import ai.naru.app.ui.theme.FigmaFrame
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import ai.naru.app.ui.theme.Pretendard
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** 홈 화면이 그릴 내용 */
data class HomeState(
    val batteryPercent: Int? = null,
    val cabinTempC: Float? = null,
    val outsideTempC: Float? = null,
    /** 가장 최근 차박 기록 (차박 카드 칩) */
    val lastRecord: SessionRecord? = null,
    /** 시작을 거절한 이유 등 (예: P가 아님) */
    val message: String? = null,
    /** 방금 끝난 세션의 이유. 정상 종료·그만둔 경우는 표시하지 않는다 */
    val lastEndReason: EndReason? = null,
    /** 직접 확인이 필요한 복구 결과 */
    val restore: RestoreReport? = null,
)

/**
 * 피그마 v3 "v3/홈/메인" (이슈 #83, 이전 v2 이슈 #33): 목적(모드)을 고르면 온도·조명·소리·알람을 한 번에 맞춘다.
 * 값은 피그마 px ÷ 2 (나루 패널 1700×1184px → [FigmaFrame] 850×590).
 */
@Composable
fun HomeScreen(
    state: HomeState,
    onStartCamping: () -> Unit,
    onStartRest: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
    /** 홈이 보일 때마다 차량 상태 칩을 다시 읽는다 (앱 시작 직후에는 차량 서비스가 준비 전일 수 있음) */
    onShown: () -> Unit = {},
    /** "나루 ▾" 메뉴 → 권한 설정 (처음 시작하기 화면을 다시 연다, 이슈 #81) */
    onOpenSettings: () -> Unit = {},
) {
    val colors = NaruTheme.colors
    LaunchedEffect(Unit) { onShown() }
    FigmaFrame(modifier = modifier.fillMaxSize().background(colors.background)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = NaruSpacing.panel, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(SECTION_GAP),
        ) {
            HomeHeader(onOpenSettings)
            Text(text = "어떻게 쉬어 갈까요?", style = HomeTitleStyle, color = colors.text)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.batteryPercent?.let { NaruStatusPill("배터리 $it%", icon = NaruIcons.Battery) }
                state.cabinTempC?.let { NaruStatusPill("실내 ${it.roundToInt()}°C", icon = NaruIcons.Thermometer) }
                state.outsideTempC?.let { NaruStatusPill("실외 ${it.roundToInt()}°C", icon = NaruIcons.Wind) }
            }

            Notices(state, onDismissMessage)

            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModeCard(
                    art = R.drawable.home_art_rest,
                    label = "쉼표 모드",
                    title = "잠깐 쉬기",
                    description = "짧은 낮잠으로 휴식 시간을 가져봐요",
                    // 쉼표 기록이 없어 피그마 예시("지난번엔 30분 쉬었어요") 대신 고정 안내 (이슈 #83)
                    chip = "직접 설정해서 쉬기",
                    chipIcon = NaruIcons.Clock,
                    onStart = onStartRest,
                    modifier = Modifier.weight(1f),
                )
                ModeCard(
                    art = R.drawable.home_art_night,
                    label = "차박 모드",
                    title = "오늘 여기서 자기",
                    description = "장소 확인부터 기상까지 하룻밤을 쉬어봐요",
                    // 홈에서는 장소 유형을 아직 몰라 피그마 예시("지금 해변에 있어요") 대신 지난 차박 기록 (이슈 #83)
                    chip = lastCampingText(state.lastRecord),
                    chipIcon = NaruIcons.Clock,
                    onStart = onStartCamping,
                    modifier = Modifier.weight(1f),
                )
            }
            // 피그마 gleo_hint: Gleo에게 이렇게 말하면 된다는 예시 (누르는 동작 없음, Gleo 연동 PR #80)
            NaruInfoPill(text = "“나루, 20분만 쉬게 해 줘”", icon = NaruIcons.Gleo, iconSize = 14, iconTint = null)
        }
    }
}

/**
 * 피그마 v3 홈 ivi_title: 로고 40 + "나루 ▾"(20/26 SemiBold, 여백 8/4, 모서리 8, 화살표 14). 왼쪽 여백 20, 높이 40.
 * ▾를 누르면 메뉴가 열린다. 피그마엔 메뉴 내용이 없어 "권한 설정"만 둔다 (이슈 #81·#83).
 */
@Composable
private fun HomeHeader(onOpenSettings: () -> Unit) {
    val colors = NaruTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().height(40.dp).padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(painter = painterResource(R.drawable.naru_logo), contentDescription = "나루 로고", modifier = Modifier.size(40.dp))
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.DropdownList) { menuOpen = true }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "나루",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.text,
                )
                Icon(NaruIcons.CaretDown, contentDescription = "메뉴", tint = colors.text, modifier = Modifier.size(14.dp))
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                shape = NaruShapes.card,
                containerColor = colors.card,
            ) {
                DropdownMenuItem(
                    text = { Text("권한 설정", style = MaterialTheme.typography.titleMedium, color = colors.text) },
                    onClick = {
                        menuOpen = false
                        onOpenSettings()
                    },
                )
            }
        }
    }
}

/** 시작 거절 안내, 지난 세션 결과, 직접 확인할 복구 항목 */
@Composable
private fun Notices(state: HomeState, onDismissMessage: () -> Unit) {
    val colors = NaruTheme.colors
    state.message?.let { message ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(NaruIcons.Car, contentDescription = null, tint = colors.warningIcon)
            Text(text = message, style = MaterialTheme.typography.bodyLarge, color = colors.text)
            NaruSecondaryButton(text = "확인", onClick = onDismissMessage)
        }
    }
    val endNote = when (state.lastEndReason) {
        EndReason.GEAR_LEFT_PARK -> "지난 차박은 기어가 P를 벗어나 설정을 되돌리고 끝냈어요."
        EndReason.BATTERY_LOW -> "지난 차박은 배터리가 하한에 닿아 일찍 끝냈어요."
        else -> null
    }
    endNote?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary) }
    state.restore?.takeIf { it.needsManualCheck }?.let { RestoreSummary(it) }
}

/**
 * 피그마 v3 홈 card: 흰 카드(모서리 16) · 위 그림 120(피그마 렌더링 PNG) · 아래 여백 18.
 * 라벨 14/17 Medium 파랑 · 제목 28/36 Bold · 설명 12/14 · 아래 정보 알약 + [시작].
 */
@Composable
private fun ModeCard(
    @DrawableRes art: Int,
    label: String,
    title: String,
    description: String,
    chip: String?,
    chipIcon: ImageVector,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NaruTheme.colors
    NaruCard(modifier = modifier.fillMaxHeight(), contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 그림은 노이즈·흐림 필터가 있어 벡터로 못 옮기고 피그마에서 렌더링한 PNG(782×240px)를 쓴다
            Image(
                painter = painterResource(art),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(ART_HEIGHT),
            )
            Column(
                modifier = Modifier.weight(1f).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(text = label, style = CardLabelStyle, color = colors.accent)
                Text(text = title, style = CardTitleStyle, color = Color.Black)
                Text(text = description, style = MaterialTheme.typography.bodyMedium, color = colors.textDescription)
                Spacer(Modifier.weight(1f))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    chip?.let { NaruInfoPill(it, icon = chipIcon) }
                    Spacer(Modifier.weight(1f))
                    NaruPrimaryButton(text = "시작", onClick = onStart)
                }
            }
        }
    }
}

/** 차박 카드 칩: 지난 차박의 장소·온도·온도 평가 (피그마 쉼표 카드 "지난번 30분, 23°C"와 같은 형식). 기록이 없으면 첫 차박 안내 */
internal fun lastCampingText(record: SessionRecord?): String {
    if (record == null) return "아직 차박 기록이 없어요"
    val feeling = when (record.feedback) {
        TempFeedback.COLD -> " 추웠음"
        TempFeedback.GOOD -> " 좋았음"
        TempFeedback.HOT -> " 더웠음"
        null -> ""
    }
    return "지난번 ${record.siteName.removeSuffix(" (시연)")}, ${record.targetTempC.formatTemp()}°C$feeling"
}

private fun Float.formatTemp(): String = if (this % 1f == 0f) toInt().toString() else "%.1f".format(this)

/** 헤더·제목·상태·카드·Gleo 예시 사이 (피그마 28px) */
private val SECTION_GAP = 14.dp

/** 카드 위 그림 높이 (피그마 240px) */
private val ART_HEIGHT = 120.dp

/** 홈 큰 제목 (피그마 60/80px Bold) */
private val HomeTitleStyle = TextStyle(fontFamily = Pretendard, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)

/** 카드 라벨 "쉼표 모드" (피그마 28/34px Medium) */
private val CardLabelStyle = TextStyle(fontFamily = Pretendard, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)

/** 카드 제목 "잠깐 쉬기" (피그마 56/72px Bold) */
private val CardTitleStyle = TextStyle(fontFamily = Pretendard, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)

@Preview(widthDp = 850, heightDp = 590)
@Composable
private fun HomeScreenPreview() {
    NaruTheme {
        HomeScreen(
            state = HomeState(
                batteryPercent = 72,
                cabinTempC = 26f,
                outsideTempC = 9f,
                lastRecord = SessionRecord(
                    id = "p",
                    nightStartedAt = LocalDateTime.of(2026, 11, 12, 22, 0),
                    nightEndedAt = LocalDateTime.of(2026, 11, 13, 7, 0),
                    siteName = "가평 숲 캠핑장 (시연)",
                    placeType = PlaceType.FOREST,
                    grade = null,
                    minTempC = 6f,
                    targetTempC = 22f,
                    theme = PlaceType.FOREST,
                    nightStartBattery = 80,
                    nightEndBattery = 70,
                    endReason = EndReason.WAKE_TIME,
                ),
            ),
            onStartCamping = {},
            onStartRest = {},
            onDismissMessage = {},
        )
    }
}
