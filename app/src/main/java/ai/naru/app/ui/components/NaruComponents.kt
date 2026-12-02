package ai.naru.app.ui.components

import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import ai.naru.app.R
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * 나루 공통 컴포넌트 (피그마 v2, 이슈 #29). 화면은 색·모양을 직접 정하지 않고 이 컴포넌트를 조합한다.
 */

/**
 * 단계 헤더: 뒤로가기 + (나루 로고) + 제목("취침 준비 2/3") + 닫기(X, 선택).
 * 피그마 v3 ivi_title (이슈 #81): 높이 40, 왼쪽 여백 20, 화살표 28, 화살표와 제목 사이 12, 로고 40, 로고와 제목 사이 16,
 * 제목 20/26 SemiBold.
 */
@Composable
fun NaruStepHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    showLogo: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(40.dp).padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Icon(
                NaruIcons.Back,
                contentDescription = "뒤로",
                tint = NaruTheme.colors.text,
                modifier = Modifier.size(28.dp).clip(NaruShapes.pill).clickable(role = Role.Button, onClick = onBack),
            )
            Spacer(Modifier.width(12.dp))
        }
        if (showLogo) {
            Image(painter = painterResource(R.drawable.naru_logo), contentDescription = "나루", modifier = Modifier.size(40.dp))
            Spacer(Modifier.width(16.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = NaruTheme.colors.text,
            modifier = Modifier.weight(1f),
        )
        if (onClose != null) {
            IconButton(onClick = onClose) {
                Icon(NaruIcons.Close, contentDescription = "닫기", tint = NaruTheme.colors.text)
            }
        }
    }
}

/** 카드 분위기: 기본(흰색) / 주의(연한 빨강, 이동 권장·조회 실패) / 강조(선택됨) */
enum class CardTone { DEFAULT, WARNING, SELECTED }

/** 흰 카드 바탕. 선택되면 강조 테두리와 연한 파랑 바탕. */
@Composable
fun NaruCard(
    modifier: Modifier = Modifier,
    tone: CardTone = CardTone.DEFAULT,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(NaruSpacing.card),
    content: @Composable () -> Unit,
) {
    val colors = NaruTheme.colors
    val background = when (tone) {
        CardTone.DEFAULT -> colors.card
        CardTone.WARNING -> colors.warningCard
        CardTone.SELECTED -> colors.accentContainer
    }
    var m = modifier.naruShadow(NaruShapes.card).clip(NaruShapes.card).background(background)
    if (tone == CardTone.SELECTED) m = m.border(2.dp, colors.accent, NaruShapes.card)
    if (tone == CardTone.WARNING) m = m.border(2.dp, colors.danger, NaruShapes.card)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Box(modifier = m.padding(contentPadding)) { content() }
}

/**
 * 카드 그림자. 피그마 v3 Shadow/Light/Level1 (이슈 #81): 아래로 6px, 흐림 24px, 검정 8% → 피그마 단위로 y 3, 흐림 12.
 * Compose 1.7에는 흐림·이동을 정하는 그림자 함수가 없어(dropShadow는 1.9부터) 안드로이드 Paint.setShadowLayer로 그린다.
 * setShadowLayer의 radius는 흐림의 절반 정도로 보인다(피그마 blur = CSS blur ≈ 시그마 2배).
 */
fun Modifier.naruShadow(shape: Shape, y: Dp = SHADOW_Y, blur: Dp = SHADOW_BLUR): Modifier = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    drawIntoCanvas { canvas ->
        val paint = Paint()
        paint.asFrameworkPaint().apply {
            isAntiAlias = true
            color = android.graphics.Color.TRANSPARENT
            setShadowLayer((blur / 2).toPx(), 0f, y.toPx(), SHADOW_COLOR.toArgb())
        }
        canvas.drawPath(path, paint)
    }
}

private val SHADOW_Y = 3.dp
private val SHADOW_BLUR = 12.dp
private val SHADOW_COLOR = Color(0x14000000)

/** 아이콘 원 (카드 이름 앞) */
@Composable
fun NaruIconCircle(icon: ImageVector, tone: CardTone = CardTone.DEFAULT, size: Int = 32) {
    // 피그마 v3 icon_chip (이슈 #81): 원 64px → 32, 아이콘 36px → 18 (원의 약 0.55배), 아이콘 색 #131417
    val colors = NaruTheme.colors
    val (bg, tint) = when (tone) {
        CardTone.WARNING -> colors.warningIconCircle to colors.warningIcon
        CardTone.SELECTED -> colors.accentSurface to colors.accent
        CardTone.DEFAULT -> colors.iconCircle to colors.text
    }
    Box(
        modifier = Modifier.size(size.dp).clip(NaruShapes.pill).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.55f).dp))
    }
}

/**
 * 정보 카드: 아이콘 원 + 이름 → 큰 값 → 설명 → (구분선) 출처.
 * 예: 도착 안내의 "오늘 밤 날씨 / 강한 바람 14m/s / 밤새 강한 바람이… / 기상청 단기예보"
 */
@Composable
fun NaruInfoCard(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    source: String? = null,
    tone: CardTone = CardTone.DEFAULT,
) {
    val colors = NaruTheme.colors
    NaruCard(modifier = modifier, tone = tone) {
        Column(verticalArrangement = Arrangement.spacedBy(NaruSpacing.small)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NaruSpacing.small)) {
                NaruIconCircle(icon, tone = if (tone == CardTone.WARNING) CardTone.WARNING else CardTone.DEFAULT)
                Text(text = label, style = MaterialTheme.typography.titleMedium, color = if (tone == CardTone.WARNING) colors.danger else colors.textSecondary)
            }
            Text(text = value, style = MaterialTheme.typography.headlineLarge, color = colors.text)
            description?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary) }
            source?.let {
                Spacer(Modifier.height(NaruSpacing.small))
                HorizontalDivider(color = colors.segment)
                Text(text = it, style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
            }
        }
    }
}

/** 정보 칩: 아이콘 + 짧은 글자 ("배터리 72%", "실외 최저 6°C") */
@Composable
fun NaruChip(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: (() -> Unit)? = null) {
    val colors = NaruTheme.colors
    var m = modifier.clip(NaruShapes.pill).background(if (onClick != null) colors.secondaryButton else colors.card)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(
        modifier = m.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp)) }
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = colors.text)
    }
}

/**
 * 상태 알약 (피그마 v3 홈 status pill, 이슈 #83): 흰 바탕 + 그림자(y3·흐림6·검정 8%), 여백 10/6, 아이콘 16, 글자 13/17 Medium 검정 84%.
 * 홈 위쪽의 "배터리 72%", "실내 26°C" 같은 차량 상태.
 */
@Composable
fun NaruStatusPill(text: String, icon: ImageVector, modifier: Modifier = Modifier) {
    val colors = NaruTheme.colors
    Row(
        modifier = modifier
            .naruShadow(NaruShapes.pill, y = 3.dp, blur = 6.dp)
            .clip(NaruShapes.pill)
            .background(colors.card)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.text, modifier = Modifier.size(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
            color = colors.textStrong,
        )
    }
}

/**
 * 정보 알약 (피그마 v3 홈 카드 pill·gleo_hint, 이슈 #83): 검정 5% 바탕, 여백 10/6, 아이콘 16, 글자 12/14 검정 84%.
 * [iconTint]가 null이면 아이콘 원래 색을 쓴다 (Gleo 앱 아이콘).
 */
@Composable
fun NaruInfoPill(
    text: String,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    iconSize: Int = 16,
    iconTint: Color? = NaruTheme.colors.text,
    /** 긍정 정보("인허가 등록", "등록된 차박 장소")는 연파랑 바탕 + 파란 글자 (이슈 #85, 피그마에 없는 화면용) */
    accent: Boolean = false,
) {
    val colors = NaruTheme.colors
    val background = if (accent) colors.accentContainer else colors.basicButton
    val content = if (accent) colors.accent else colors.textStrong
    Row(
        modifier = modifier.clip(NaruShapes.pill).background(background).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (iconTint == null) 5.dp else 6.dp),
    ) {
        icon?.let {
            val tint = when {
                iconTint == null -> Color.Unspecified
                accent -> colors.accent
                else -> iconTint
            }
            Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize.dp))
        }
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 배지 분위기 */
enum class BadgeTone { ACCENT, INFO, WARNING, NEUTRAL }

/** 배지: "나루 추천 21°C"(강조), "이동 권장"(주의), "현장 확인 필요"(보통) */
@Composable
fun NaruBadge(text: String, tone: BadgeTone, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val colors = NaruTheme.colors
    val (bg, fg) = when (tone) {
        BadgeTone.ACCENT -> colors.accent to Color.White
        BadgeTone.INFO -> colors.accentContainer to colors.accent
        BadgeTone.WARNING -> colors.warningBadge to colors.danger
        BadgeTone.NEUTRAL -> colors.secondaryButton to colors.text
    }
    Row(
        modifier = modifier.clip(if (tone == BadgeTone.ACCENT) NaruShapes.button else NaruShapes.pill).background(bg)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = if (tone == BadgeTone.WARNING) colors.danger else fg, modifier = Modifier.size(16.dp)) }
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}

/** 주요 버튼 (진회색): 화면마다 하나, 다음 단계로 가는 동작 */
@Composable
fun NaruPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        modifier = modifier.height(BUTTON_HEIGHT).defaultMinSize(minWidth = BUTTON_MIN_WIDTH),
        enabled = enabled,
        shape = NaruShapes.button,
        colors = ButtonDefaults.buttonColors(
            containerColor = NaruTheme.colors.primaryButton,
            contentColor = NaruTheme.colors.onPrimaryButton,
        ),
        contentPadding = BUTTON_PADDING,
    ) { Text(text = text, style = MaterialTheme.typography.labelLarge) }
}

/** 보조 버튼 (검정 5%): "나중에", "그래도 준비하기", "더 따뜻하게", "직접 설정" */
@Composable
fun NaruSecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        modifier = modifier.height(BUTTON_HEIGHT).defaultMinSize(minWidth = BUTTON_MIN_WIDTH),
        enabled = enabled,
        shape = NaruShapes.button,
        colors = ButtonDefaults.buttonColors(
            containerColor = NaruTheme.colors.basicButton,
            contentColor = NaruTheme.colors.text,
        ),
        contentPadding = BUTTON_PADDING,
    ) { Text(text = text, style = MaterialTheme.typography.labelLarge) }
}

/** 피그마 v3 ivi_basic_button large (이슈 #81): 높이 100px, 최소 폭 140px, 좌우 여백 40px → ÷2 */
private val BUTTON_HEIGHT = 50.dp
private val BUTTON_MIN_WIDTH = 70.dp
private val BUTTON_PADDING = PaddingValues(horizontal = 20.dp, vertical = 0.dp)

/** 세그먼트 버튼: "30분 후 / 60분 후 / 90분 후" */
@Composable
fun <T> NaruSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NaruTheme.colors
    Row(
        modifier = modifier.clip(NaruShapes.button).background(colors.segment).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (option in options) {
            val isSelected = option == selected
            Box(
                modifier = Modifier.weight(1f).clip(NaruShapes.button)
                    .background(if (isSelected) colors.card else Color.Transparent)
                    .clickable { onSelect(option) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(option),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isSelected) colors.text else colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** 토글 (켜짐 초록) */
@Composable
fun NaruSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    // 피그마 v3 ivi_switch medium (이슈 #81): 80×48px, 모서리 16, 안쪽 여백 8, 흰 손잡이 32px·모서리 8 → ÷2.
    // Material 스위치(알약 모양)와 생김새가 달라 직접 그린다. 꺼짐 색은 피그마 switch/off(검정 30%).
    val colors = NaruTheme.colors
    val knobX by animateDpAsState(if (checked) SWITCH_WIDTH - SWITCH_PADDING * 2 - SWITCH_KNOB else 0.dp, label = "knob")
    val trackColor by animateColorAsState(if (checked) colors.toggleOn else colors.toggleOff, label = "track")
    Box(
        modifier = modifier
            .size(SWITCH_WIDTH, SWITCH_HEIGHT)
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) trackColor else trackColor.copy(alpha = 0.4f))
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(SWITCH_PADDING),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobX)
                .size(SWITCH_KNOB)
                .naruShadow(RoundedCornerShape(4.dp))
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White),
        )
    }
}

private val SWITCH_WIDTH = 40.dp
private val SWITCH_HEIGHT = 24.dp
private val SWITCH_PADDING = 4.dp
private val SWITCH_KNOB = 16.dp

/**
 * 아이콘 버튼. 피그마 v3 ivi_icon_button (Basic, Medium): 80×80px·모서리 20·아이콘 56px → ÷2 (이슈 #81).
 */
@Composable
fun NaruIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = NaruTheme.colors.text, modifier = Modifier.size(28.dp))
    }
}

/** 하단 줄: 왼쪽 안내 문구(아이콘) + 오른쪽 버튼들 */
@Composable
fun NaruBottomBar(
    note: String?,
    modifier: Modifier = Modifier,
    noteIcon: ImageVector? = null,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = NaruTheme.colors
    // 피그마 v3 하단 Frame (이슈 #81): 위쪽 정렬, 간격 16px → 8, 안내 아이콘 32px → 16, 안내 글자 24/28px → 12/14 검정 64%
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            noteIcon?.let { Icon(it, contentDescription = null, tint = colors.text, modifier = Modifier.size(16.dp)) }
            note?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium, color = colors.textDescription) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
    }
}

/**
 * 나루 팝업 틀. 팝업은 별도 창이라 피그마 프레임의 밀도(1dp = 1 피그마 단위)가 이어지지 않아 글자가 작아지고,
 * 시스템 기본 폭 때문에 화면 가득 늘어났다 (실측). 부른 쪽의 밀도·글자 크기를 그대로 넘기고 폭은 직접 정한다.
 */
@Composable
fun NaruDialog(onDismiss: () -> Unit, width: Dp = DIALOG_WIDTH, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    val colorScheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalDensity provides density) {
            MaterialTheme(colorScheme = colorScheme, typography = typography) {
                Box(modifier = Modifier.width(width)) { content() }
            }
        }
    }
}

/** 피그마 "차박 종료 확인" 팝업 폭 (단위) */
val DIALOG_WIDTH = 560.dp

/** 확인 팝업: "차박을 끝낼까요?" 왼쪽 주요(실행) / 오른쪽 보조(취소) — 피그마 배치 */
@Composable
fun NaruConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    /** 경고 팝업이면 제목 위에 빨간 느낌표 (피그마 v2 갱신: 배터리 하한, 제어 실패) */
    warning: Boolean = false,
) {
    NaruDialog(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().clip(NaruShapes.panel).background(NaruTheme.colors.card).padding(NaruSpacing.panel),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NaruSpacing.gap),
        ) {
            if (warning) {
                Box(
                    modifier = Modifier.size(40.dp).clip(NaruShapes.pill).background(NaruTheme.colors.danger),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "!", style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
            }
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = NaruTheme.colors.text)
            Text(text = message, style = MaterialTheme.typography.bodyLarge, color = NaruTheme.colors.textSecondary, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NaruPrimaryButton(text = confirmText, onClick = onConfirm, modifier = Modifier.weight(1f))
                NaruSecondaryButton(text = dismissText, onClick = onDismiss, modifier = Modifier.weight(1f))
            }
        }
    }
}

/**
 * 불러오는 중 자리 표시 (스켈레톤). 실제 카드와 같은 자리·모양에 연회색 막대가 천천히 깜빡인다.
 * 로딩 화면이 결과 화면과 같은 배치로 보이게 해서 화면이 튀지 않게 한다.
 */
@Composable
fun NaruSkeleton(modifier: Modifier = Modifier, shape: Shape = NaruShapes.button) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(SKELETON_PULSE_MS),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    Box(modifier = modifier.clip(shape).background(NaruTheme.colors.track.copy(alpha = alpha)))
}

/** 스켈레톤 카드: 아이콘 원 + 이름 줄 + 큰 값 줄 + 설명 줄 */
@Composable
fun NaruSkeletonCard(modifier: Modifier = Modifier) {
    NaruCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NaruSkeleton(Modifier.size(36.dp), NaruShapes.pill)
                NaruSkeleton(Modifier.width(96.dp).height(16.dp))
            }
            NaruSkeleton(Modifier.width(150.dp).height(32.dp))
            NaruSkeleton(Modifier.fillMaxWidth(0.8f).height(14.dp))
            NaruSkeleton(Modifier.fillMaxWidth(0.55f).height(14.dp))
        }
    }
}

private const val SKELETON_PULSE_MS = 700
