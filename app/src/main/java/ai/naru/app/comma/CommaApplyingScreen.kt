package ai.naru.app.comma

import ai.naru.app.comma.theme.CommaDimens
import ai.naru.app.comma.theme.CommaType
import ai.naru.app.ui.components.NaruIconCircle
import ai.naru.app.ui.components.naruShadow
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 공조 온도 요청이 차량 응답을 기다리는 동안 (vehicleControl.outcome == PENDING).
 * 피그마 "바꾸는 중"은 4개 항목을 하나씩 바꾸며 개수를 세지만, 지금 상태에는 공조 요청 하나의 대기만 있어서
 * 개수 대신 끝을 모르는 진행 막대로 보여준다 (docs/comma-design-todo.md).
 */
@Composable
internal fun CommaApplyingScreen(ui: RestUiState, onBack: () -> Unit = {}) {
    val target = ui.selectedClimateCelsius
    CommaDesignTheme {
        CommaFigmaScreen(
            title = "쉼표 설정",
            onBack = onBack,
            bottomBar = {
                val alarmWarning = ui.alarmTimingWarning
                CommaBottomBar(
                    if (alarmWarning != null) CommaNote(alarmWarning, CommaNoteKind.WARNING) else CommaNote(COMMA_RESTORE_NOTE),
                ) {}
            },
        ) {
            CommaTwoColumnBody(
                leftTop = { modifier ->
                    CommaNaruPanel(
                        label = "바꾸는 중",
                        headline = target?.let { "온도를 ${it.celsiusText()}°C로 바꾸고 있어요" } ?: "온도를 바꾸고 있어요",
                        modifier = modifier,
                    ) {
                        Text(
                            if (ui.active) "알람은 먼저 맞춰 뒀어요. 바꾸지 못하면 바로 알려 드려요."
                            else "차량이 실제로 바꿨는지 다시 확인한 뒤 알려 드려요.",
                            style = MaterialTheme.typography.labelMedium,
                            color = NaruTheme.colors.textTertiary,
                        )
                    }
                },
                leftFill = { modifier -> ApplyingProgressCard(ui, modifier) },
                rightTitle = "바꾸는 설정",
                rightRows = { rowModifier ->
                    val colors = NaruTheme.colors
                    CommaSettingRow(NaruIcons.Thermometer, "온도 ${target?.let { "${it.celsiusText()}°C" } ?: "확인 중"}",
                        "바꾸는 중", null, onClick = null, modifier = rowModifier, valueColor = colors.accent)
                    CommaSettingRow(NaruIcons.Screen, "화면 ${(ui.session.settings.brightness * 100).toInt()}%",
                        "앱 설정 준비", null, onClick = null, modifier = rowModifier, valueColor = colors.textTertiary)
                    CommaSettingRow(NaruIcons.Sound,
                        if (ui.session.settings.sound == RestSound.SILENT) "소리 없음" else "소리 ${soundLabel(ui.session.settings.sound)}",
                        "앱 설정 준비", null, onClick = null, modifier = rowModifier, valueColor = colors.textTertiary)
                    CommaSettingRow(NaruIcons.Light, "조명 ${(ui.session.settings.lighting * 100).toInt()}%",
                        "차량 지원 확인", null, onClick = null, modifier = rowModifier, valueColor = colors.textTertiary)
                },
            )
        }
    }
}

/** 왼쪽 카드: 휴식 시간 → 진행 막대 → 깨우는 시각 */
@Composable
private fun ApplyingProgressCard(ui: RestUiState, modifier: Modifier) {
    val colors = NaruTheme.colors
    // 휴식 중이면 이미 맞춘 알람(종료 예정) 시각, 시작 전이면 지금 시작할 때의 예정 시각
    val wakeMillis = if (ui.active) ui.session.expectedEndMillis
        else ui.nowMillis + ui.session.selectedMinutes * 60_000L
    Column(
        modifier.naruShadow(NaruShapes.card).clip(NaruShapes.card).background(colors.card).padding(CommaDimens.cardPadding),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(CommaDimens.itemGap)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NaruSpacing.small)) {
                NaruIconCircle(NaruIcons.Clock, size = CommaDimens.ICON_CHIP)
                Text("${ui.session.selectedMinutes}분 휴식", style = MaterialTheme.typography.titleMedium, color = colors.text)
            }
            Text("차량 응답을 기다리고 있어요", style = MaterialTheme.typography.titleLarge, color = colors.text)
            LinearProgressIndicator(
                Modifier.fillMaxWidth().height(CommaDimens.progressHeight).clip(NaruShapes.pill),
                color = colors.accent,
                trackColor = colors.track,
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(if (ui.active) "알람을 맞춰 뒀어요" else "이때 깨워 드려요",
                style = MaterialTheme.typography.bodyLarge, color = colors.textTertiary)
            Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(wakeMillis)),
                style = CommaType.clock, color = colors.text, maxLines = 1)
        }
    }
}

internal fun soundLabel(sound: RestSound): String = when (sound) {
    RestSound.SILENT -> "소리 없이"
    RestSound.SOFT_TONE -> "잔잔한 톤"
    RestSound.RAIN -> "잔잔한 빗소리"
    RestSound.OCEAN -> "해변"
    RestSound.FOREST -> "숲"
    RestSound.LAKE -> "호수"
}
