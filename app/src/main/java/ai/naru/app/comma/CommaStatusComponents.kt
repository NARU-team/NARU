package ai.naru.app.comma

import ai.naru.app.comma.theme.CommaColors
import ai.naru.app.comma.theme.CommaDimens
import ai.naru.app.comma.theme.CommaType
import ai.naru.app.ui.components.NaruIconCircle
import ai.naru.app.ui.components.naruShadow
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign

/** 휴식 중·알람과 연장 공통 본문: 가로 창은 링 카드 | 상태 카드 3개, 세로 창은 위아래로 쌓고 스크롤 */
@Composable
internal fun ColumnScope.CommaRingBody(
    ring: @Composable (Modifier) -> Unit,
    statusCards: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        if (maxHeight > maxWidth) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(CommaDimens.columnGap),
            ) {
                ring(Modifier.fillMaxWidth().aspectRatio(
                    CommaDimens.RESTING_LEFT_WEIGHT / (CommaDimens.FRAME_HEIGHT - 166f)))
                statusCards(Modifier)
            }
        } else {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(CommaDimens.columnGap)) {
                ring(Modifier.weight(CommaDimens.RESTING_LEFT_WEIGHT).fillMaxHeight())
                Column(
                    Modifier.weight(CommaDimens.RESTING_RIGHT_WEIGHT).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(NaruSpacing.small),
                ) { statusCards(Modifier.weight(1f)) }
            }
        }
    }
}

/** 링 카드: 바탕 링 + 파란 호(12시부터 시계 방향, fraction 비율) + 가운데 이름·큰 값·한 줄 */
@Composable
internal fun CommaRingCard(
    fraction: Float,
    label: String,
    value: String,
    caption: String,
    modifier: Modifier,
    ringSemantics: Modifier,
    captionModifier: Modifier = Modifier,
) {
    val colors = NaruTheme.colors
    BoxWithConstraints(
        modifier.naruShadow(NaruShapes.card).clip(NaruShapes.card).background(colors.card).padding(CommaDimens.cardPadding),
        contentAlignment = Alignment.Center,
    ) {
        val diameter = minOf(maxWidth, maxHeight).coerceAtMost(CommaDimens.ringMax)
        Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().then(ringSemantics)) {
                val stroke = CommaDimens.ringStroke.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(CommaColors.ringTrack, -90f, 360f, false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Butt))
                drawArc(colors.accent, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Butt))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(CommaDimens.chipGap)) {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.textTertiary)
                Text(value, style = CommaType.clock, color = colors.text, maxLines = 1)
                Text(caption, captionModifier, style = MaterialTheme.typography.titleMedium,
                    color = colors.textSecondary, textAlign = TextAlign.Center)
            }
        }
    }
}

/** 피그마 v3 상태 카드 (휴식 중·알람과 연장 오른쪽): 아이콘 원 + 이름 → 값 (→ 작은 안내) */
@Composable
internal fun CommaStatusCard(
    icon: ImageVector, label: String, value: String, modifier: Modifier, detail: String? = null,
) {
    val colors = NaruTheme.colors
    Row(
        modifier.fillMaxWidth().naruShadow(NaruShapes.card).clip(NaruShapes.card).background(colors.card)
            .padding(horizontal = CommaDimens.panelPadding, vertical = CommaDimens.itemGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CommaDimens.itemGap),
    ) {
        NaruIconCircle(icon, size = CommaDimens.STATUS_CHIP)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CommaDimens.textGap)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textTertiary, maxLines = 1)
            Text(value, style = CommaType.statusValue, color = colors.text, maxLines = 2)
            detail?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = colors.textTertiary, maxLines = 1) }
        }
    }
}
