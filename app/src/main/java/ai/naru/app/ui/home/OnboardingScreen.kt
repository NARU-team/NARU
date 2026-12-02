package ai.naru.app.ui.home

import ai.naru.app.ui.components.NaruBottomBar
import ai.naru.app.ui.components.NaruCard
import ai.naru.app.ui.components.NaruIconCircle
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.NaruSecondaryButton
import ai.naru.app.ui.components.NaruStepHeader
import ai.naru.app.ui.components.NaruSwitch
import ai.naru.app.ui.theme.FigmaFrame
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import ai.naru.app.vehicle.UserFeatures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 피그마 v3 "v3/홈/처음 시작하기" (이슈 #81, 이전 v2 이슈 #44). 처음 한 번만 보여준다.
 *
 * 각 줄의 토글:
 * - 위치: 안드로이드 런타임 권한(FUSED_LOCATION). 켜면 권한 요청 창을 띄우고, 결과는 [locationGranted]로 돌아온다.
 *   이미 허용됐으면 켜진 채로 두고 끌 수 없다(앱이 권한을 회수할 수 없음).
 * - 온도·실내 조명·배터리 알림: 나루가 그 기능을 쓸지. 끄면 해당 차량 제어나 하한 경고를 건너뛴다 ([UserFeatures]).
 *
 * 레이아웃 값은 피그마 px ÷ 2 (나루 패널 1700×1184px → [FigmaFrame] 850×590).
 */
@Composable
fun OnboardingScreen(
    locationGranted: Boolean,
    onRequestLocation: () -> Unit,
    onLater: () -> Unit,
    onContinue: (UserFeatures) -> Unit,
    modifier: Modifier = Modifier,
    initialFeatures: UserFeatures = UserFeatures(),
    /** 처음엔 "처음 시작하기", 홈 더보기로 다시 열면 "권한 설정" */
    title: String = "처음 시작하기",
) {
    val colors = NaruTheme.colors
    var temperature by rememberSaveable { mutableStateOf(initialFeatures.temperature) }
    var light by rememberSaveable { mutableStateOf(initialFeatures.light) }
    var batteryAlert by rememberSaveable { mutableStateOf(initialFeatures.batteryAlert) }

    FigmaFrame(modifier = modifier.fillMaxSize().background(colors.background)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = NaruSpacing.panel, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(SECTION_GAP),
        ) {
            NaruStepHeader(title = title, onBack = onLater, showLogo = true)
            Text(text = "쉬는 동안 차를 맞춰 드리려면 권한이 필요해요", style = MaterialTheme.typography.headlineMedium, color = colors.text)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rowModifier = Modifier.weight(1f)
                PermissionRow(
                    icon = NaruIcons.Location,
                    title = "위치",
                    description = "도착한 곳의 날씨, 물때, 시설 정보를 찾아요",
                    checked = locationGranted,
                    onCheckedChange = { on -> if (on && !locationGranted) onRequestLocation() },
                    modifier = rowModifier,
                )
                PermissionRow(NaruIcons.Thermometer, "온도", "쉬는 동안 실내 온도를 맞추고 끝나면 되돌려요", temperature, { temperature = it }, rowModifier)
                PermissionRow(NaruIcons.Light, "실내 조명", "테마에 맞는 조명을 켜고 끝나면 되돌려요", light, { light = it }, rowModifier)
                PermissionRow(NaruIcons.Battery, "배터리 정보", "배터리가 정해 둔 만큼 줄면 알려 드려요", batteryAlert, { batteryAlert = it }, rowModifier)
            }
            NaruBottomBar(note = "허용하지 않아도 화면, 소리, 알람으로 쉴 수 있어요", noteIcon = NaruIcons.Check) {
                NaruSecondaryButton(text = "나중에", onClick = onLater)
                NaruPrimaryButton(
                    text = "계속",
                    onClick = { onContinue(UserFeatures(temperature = temperature, light = light, batteryAlert = batteryAlert)) },
                )
            }
        }
    }
}

/** 피그마 v3 sound_row: 흰 카드(모서리 16) · 아이콘 원 32 · 이름 15/19 SemiBold · 설명 12/14 · 토글 */
@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NaruTheme.colors
    NaruCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NaruIconCircle(icon)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium.copy(lineHeight = 19.sp), color = colors.text)
                Text(text = description, style = MaterialTheme.typography.bodyMedium, color = colors.textDescription)
            }
            NaruSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

/** 헤더·제목·목록·하단 바 사이 (피그마 28px) */
private val SECTION_GAP = 14.dp

@Preview(widthDp = 850, heightDp = 590)
@Composable
private fun OnboardingScreenPreview() {
    NaruTheme {
        OnboardingScreen(locationGranted = false, onRequestLocation = {}, onLater = {}, onContinue = {})
    }
}
