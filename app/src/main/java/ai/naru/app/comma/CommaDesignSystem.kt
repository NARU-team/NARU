package ai.naru.app.comma

import ai.naru.app.comma.theme.CommaColors
import ai.naru.app.comma.theme.CommaDimens
import ai.naru.app.comma.theme.CommaType
import ai.naru.app.ui.components.NaruCard
import ai.naru.app.ui.components.naruShadow
import ai.naru.app.ui.theme.FigmaFrame
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import java.util.Locale
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Figma-derived scoped tokens. System Sans and Canvas glyphs are explicit asset fallbacks. */
internal object CommaDesign {
    val Ink = Color(0xFF131417)
    val Muted = Ink.copy(alpha = 0.60f)
    val Blue = Color(0xFF0064FF)
    val Filled = Color(0xFF44464E)
    val Soft = Color(0xFFEDEEF2)
    val Suggestion = Color(0xFFF5F9FF)
    val Warm = Color(0xFFFBE6D2)
}

@Composable
internal fun CommaDesignTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(primary = CommaDesign.Blue, onPrimary = Color.White,
            background = Color.White, surface = Color.White, onSurface = CommaDesign.Ink,
            onBackground = CommaDesign.Ink, surfaceVariant = CommaDesign.Soft,
            onSurfaceVariant = CommaDesign.Muted),
        typography = Typography(
            headlineLarge = TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.Bold,fontSize=30.sp,lineHeight=38.sp),
            titleLarge = TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.Bold,fontSize=22.sp,lineHeight=30.sp),
            titleMedium = TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.Bold,fontSize=18.sp,lineHeight=26.sp),
            bodyLarge = TextStyle(fontFamily=FontFamily.SansSerif,fontSize=16.sp,lineHeight=24.sp),
            bodyMedium = TextStyle(fontFamily=FontFamily.SansSerif,fontSize=14.sp,lineHeight=21.sp),
            labelLarge = TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.Bold,fontSize=16.sp,lineHeight=22.sp)
        ), content = content)
}

@Composable
internal fun CommaPanel(modifier: Modifier = Modifier, tint: Color = Color.White, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, shape=RoundedCornerShape(22.dp), color=tint, shadowElevation=3.dp) {
        Column(Modifier.padding(20.dp), verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
    }
}

@Composable
internal fun CommaButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = false, enabled: Boolean = true) {
    Button(onClick, modifier.heightIn(min=52.dp), enabled=enabled, shape=RoundedCornerShape(20.dp),
        colors=ButtonDefaults.buttonColors(
            containerColor=if(filled) CommaDesign.Filled else CommaDesign.Ink.copy(alpha=0.05f),
            contentColor=if(filled) Color.White else CommaDesign.Ink,
            disabledContainerColor=CommaDesign.Soft.copy(alpha=0.55f), disabledContentColor=CommaDesign.Muted),
        contentPadding=PaddingValues(horizontal=20.dp,vertical=12.dp)) {
        Text(label,style=MaterialTheme.typography.labelLarge)
    }
}

internal enum class CommaGlyph { CLOCK, TEMPERATURE, SCREEN, SOUND, LIGHT, SPARK, BATTERY }

/** Native fallback line drawings, not the original Naru vectors. */
@Composable
internal fun CommaFallbackIcon(glyph: CommaGlyph, modifier: Modifier = Modifier, color: Color = CommaDesign.Blue) {
    Canvas(modifier.size(28.dp)) {
        val u=size.minDimension/24f
        val stroke=Stroke(1.5f*u,cap=StrokeCap.Round)
        fun line(x:Float,y:Float,x2:Float,y2:Float)=drawLine(color,Offset(x*u,y*u),Offset(x2*u,y2*u),1.5f*u,StrokeCap.Round)
        when(glyph) {
            CommaGlyph.CLOCK -> { drawCircle(color,9*u,Offset(12*u,12*u),style=stroke);line(12f,6f,12f,12f);line(12f,12f,16f,14f) }
            CommaGlyph.TEMPERATURE -> { drawRoundRect(color,Offset(10*u,3*u),Size(4*u,13*u),CornerRadius(2*u),style=stroke);drawCircle(color,4*u,Offset(12*u,17*u),style=stroke);line(12f,9f,12f,18f) }
            CommaGlyph.SCREEN -> { drawRoundRect(color,Offset(3*u,4*u),Size(18*u,13*u),CornerRadius(2*u),style=stroke);line(12f,17f,12f,21f);line(8f,21f,16f,21f) }
            CommaGlyph.SOUND -> for(i in 0..4) { val x=4f+i*4;val h=if(i%2==0) 6f else 12f;line(x,12-h/2,x,12+h/2) }
            CommaGlyph.LIGHT -> { drawCircle(color,6*u,Offset(12*u,9*u),style=stroke);line(9f,14f,10f,19f);line(15f,14f,14f,19f);line(10f,21f,14f,21f) }
            CommaGlyph.SPARK -> { line(12f,2f,12f,8f);line(12f,16f,12f,22f);line(2f,12f,8f,12f);line(16f,12f,22f,12f);line(7f,7f,9f,9f);line(15f,15f,17f,17f) }
            CommaGlyph.BATTERY -> { drawRoundRect(color,Offset(2*u,7*u),Size(18*u,10*u),CornerRadius(2*u),style=stroke);line(22f,10f,22f,14f);line(6f,10f,6f,14f);line(10f,10f,10f,14f);line(14f,10f,14f,14f) }
        }
    }
}

/**
 * 피그마 v3 쉼표 화면 틀: 850×592 프레임(1dp = 1 피그마 단위) 안에 헤더 → 본문 → 하단 바 → (Mock·DEMO 한 줄).
 * 본문은 Modifier.weight(1f)로 남은 높이를 채운다.
 */
@Composable
internal fun CommaFigmaScreen(
    title: String,
    onBack: () -> Unit,
    bottomBar: @Composable () -> Unit,
    footnote: (@Composable () -> Unit)? = null,
    /** 화면 바탕. 휴식 중·알람 화면은 앱 무드 조명 색을 섞어 넘긴다 */
    background: Color = NaruTheme.colors.background,
    content: @Composable ColumnScope.() -> Unit,
) {
    FigmaFrame(
        modifier = Modifier.fillMaxSize().background(background),
        designWidth = CommaDimens.FRAME_WIDTH,
        designHeight = CommaDimens.FRAME_HEIGHT,
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = NaruSpacing.panel, vertical = CommaDimens.screenVertical),
            verticalArrangement = Arrangement.spacedBy(CommaDimens.sectionGap),
        ) {
            CommaHeader(title = title, onBack = onBack)
            content()
            bottomBar()
            footnote?.invoke()
        }
    }
}

/** 헤더: ← + 제목 (피그마 높이 40, 화살표 28). 로고 SVG를 받으면 제목 앞에 넣는다. */
@Composable
internal fun CommaHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(CommaDimens.headerHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NaruSpacing.small),
    ) {
        Box(
            Modifier.size(CommaDimens.headerHeight).clip(NaruShapes.pill).clickable(onClick = onBack)
                .semantics { contentDescription = "뒤로"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            Icon(NaruIcons.Back, contentDescription = null, tint = NaruTheme.colors.text,
                modifier = Modifier.size(CommaDimens.backIcon))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = NaruTheme.colors.text)
    }
}

internal enum class CommaNoteKind { CHECK, INFO, WARNING }

/** 하단 바 왼쪽 안내 한 줄. WARNING은 빨간 글자. */
internal data class CommaNote(val text: String, val kind: CommaNoteKind = CommaNoteKind.CHECK)

/** 하단 바: 왼쪽 아이콘 + 안내 한 줄, 오른쪽 버튼 (피그마 높이 50) */
@Composable
internal fun CommaBottomBar(note: CommaNote?, actions: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = CommaDimens.bottomButtonHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NaruSpacing.gap),
    ) {
        Box(Modifier.weight(1f)) { note?.let { CommaNoteLine(it) } }
        Row(horizontalArrangement = Arrangement.spacedBy(NaruSpacing.small), content = actions)
    }
}

/** 하단 안내 한 줄 (아이콘 + 작은 회색 글자, WARNING은 빨강). 하단 바 밖에서도 같은 톤으로 쓴다. */
@Composable
internal fun CommaNoteLine(note: CommaNote, modifier: Modifier = Modifier) {
    val colors = NaruTheme.colors
    val tint = if (note.kind == CommaNoteKind.WARNING) colors.danger else colors.textTertiary
    Row(
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NaruSpacing.small),
    ) {
        Icon(
            when (note.kind) {
                CommaNoteKind.CHECK -> NaruIcons.Check
                CommaNoteKind.INFO -> NaruIcons.Info
                CommaNoteKind.WARNING -> NaruIcons.Warning
            },
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(CommaDimens.smallIcon),
        )
        Text(note.text, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 2)
    }
}

/** 화면 맨 아래 작은 한 줄 (Mock·DEMO 안내). 피그마에는 없고 시연 데이터임을 알리기 위해 남긴다. */
@Composable
internal fun CommaFootnote(text: String, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NaruSpacing.small),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = NaruTheme.colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        trailing?.invoke()
    }
}

/** 세그먼트 버튼. NaruSegmented와 같은 모양에 쉼표 전용 바탕(CommaColors.segment)을 쓴다. */
@Composable
internal fun <T> CommaSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NaruTheme.colors
    Row(
        modifier = modifier.clip(NaruShapes.button).background(CommaColors.segment).padding(CommaDimens.segmentInset),
        horizontalArrangement = Arrangement.spacedBy(CommaDimens.segmentInset),
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = option == selected
            // 피그마: 선택되지 않은 칸끼리 붙은 자리에만 짧은 세로 구분선
            val divider = index > 0 && !isSelected && options[index - 1] != selected
            Box(
                modifier = Modifier.weight(1f)
                    .drawBehind {
                        if (divider) {
                            val x = -CommaDimens.segmentInset.toPx() / 2
                            drawLine(CommaColors.segmentDivider, Offset(x, size.height * SEGMENT_DIVIDER_INSET),
                                Offset(x, size.height * (1 - SEGMENT_DIVIDER_INSET)), strokeWidth = 1.dp.toPx())
                        }
                    }
                    .clip(NaruShapes.button)
                    .background(if (isSelected) colors.card else Color.Transparent)
                    .clickable { onSelect(option) }
                    .padding(vertical = CommaDimens.segmentVertical),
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

/** 설정 행 아이콘 원: 쉼표 전용 연한 파랑(CommaColors.iconChip) 바탕 + 강조 파랑 아이콘 */
@Composable
internal fun CommaIconChip(icon: ImageVector) {
    Box(
        Modifier.size(CommaDimens.ICON_CHIP.dp).clip(NaruShapes.pill).background(CommaColors.iconChip),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = NaruTheme.colors.accent, modifier = Modifier.size(CommaDimens.chipIcon))
    }
}

/** 작은 스테퍼 버튼 (휴식 시간 −/분/+). 높이 32단위 = 시연 화면 약 60dp라 누르기에 충분하다. */
@Composable
internal fun CommaStepButton(text: String, onClick: () -> Unit, enabled: Boolean = true, description: String) {
    val colors = NaruTheme.colors
    Box(
        Modifier.heightIn(min = CommaDimens.stepButtonHeight).widthIn(min = CommaDimens.stepButtonHeight)
            .clip(NaruShapes.button)
            .background(if (enabled) colors.secondaryButton else colors.secondaryButton.copy(alpha = DISABLED_ALPHA))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description; role = Role.Button }
            .padding(horizontal = CommaDimens.itemGap),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge,
            color = if (enabled) colors.text else colors.textTertiary)
    }
}

private const val DISABLED_ALPHA = 0.5f

/** 세그먼트 구분선이 칸 위아래에서 비우는 비율 */
private const val SEGMENT_DIVIDER_INSET = 0.3f

/** 나루 패널 (연한 파랑): 파란 아이콘 칩 + 작은 파랑 라벨 + 문장, 아래로 content */
@Composable
internal fun CommaNaruPanel(
    label: String,
    headline: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val colors = NaruTheme.colors
    Column(
        modifier.naruShadow(NaruShapes.card).clip(NaruShapes.card)
            .background(colors.accentSurface).padding(CommaDimens.panelPadding),
        verticalArrangement = Arrangement.spacedBy(CommaDimens.itemGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CommaDimens.itemGap)) {
            Box(
                Modifier.size(CommaDimens.ICON_CHIP.dp).clip(NaruShapes.pill).background(colors.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(NaruIcons.Sparkle, contentDescription = null, tint = colors.onPrimaryButton,
                    modifier = Modifier.size(CommaDimens.chipIcon))
            }
            Column(verticalArrangement = Arrangement.spacedBy(CommaDimens.textGap)) {
                Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = colors.accent)
                Text(headline, style = CommaType.headline, color = colors.text, maxLines = 2)
            }
        }
        content()
    }
}

/**
 * 피그마 쉼표 본문 2열 (왼쪽 502 : 오른쪽 280).
 * 가로 창: 왼쪽은 leftTop 아래를 leftFill이 남은 높이만큼 채우고, 모자라면 왼쪽 열만 스크롤한다. 오른쪽 행은 높이를 나눠 갖는다.
 * 세로 창(예: 앱 창 840×1184): 1열 + 스크롤.
 */
@Composable
internal fun ColumnScope.CommaTwoColumnBody(
    leftTop: @Composable (Modifier) -> Unit,
    leftFill: @Composable (Modifier) -> Unit,
    rightTitle: String,
    rightRows: @Composable (Modifier) -> Unit,
) {
    val title: @Composable () -> Unit = {
        Text(rightTitle, style = MaterialTheme.typography.titleMedium, color = NaruTheme.colors.text)
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        if (maxHeight > maxWidth) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(CommaDimens.columnGap),
            ) {
                leftTop(Modifier.fillMaxWidth())
                leftFill(Modifier.fillMaxWidth())
                title()
                rightRows(Modifier)
            }
        } else {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(CommaDimens.columnGap)) {
                BoxWithConstraints(Modifier.weight(CommaDimens.SETTINGS_LEFT_WEIGHT).fillMaxHeight()) {
                    val viewport = maxHeight
                    val density = LocalDensity.current
                    var topHeight by remember { mutableStateOf(0.dp) }
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(CommaDimens.columnGap),
                    ) {
                        leftTop(Modifier.fillMaxWidth().onSizeChanged { topHeight = with(density) { it.height.toDp() } })
                        leftFill(Modifier.fillMaxWidth().heightIn(
                            min = (viewport - topHeight - CommaDimens.columnGap).coerceAtLeast(0.dp)))
                    }
                }
                Column(
                    Modifier.weight(CommaDimens.SETTINGS_RIGHT_WEIGHT).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(NaruSpacing.small),
                ) {
                    title()
                    rightRows(Modifier.weight(1f))
                }
            }
        }
    }
}

/** 오른쪽 설정 행: 아이콘 칩 + 이름/값(+ 미지원 안내) + ›. onClick이 없으면 › 없이 표시만 한다. */
@Composable
internal fun CommaSettingRow(
    icon: ImageVector, label: String, value: String, detail: String?,
    onClick: (() -> Unit)?, modifier: Modifier,
    /** 값 글자색. 지정하지 않으면 본문색 (바꾸는 중은 강조 파랑) */
    valueColor: Color = Color.Unspecified,
) {
    val colors = NaruTheme.colors
    NaruCard(modifier.fillMaxWidth(), onClick = onClick,
        contentPadding = PaddingValues(horizontal = CommaDimens.panelPadding, vertical = CommaDimens.itemGap)) {
        Row(
            Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CommaDimens.itemGap),
        ) {
            CommaIconChip(icon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CommaDimens.textGap)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
                Text(value, style = CommaType.value,
                    color = if (valueColor == Color.Unspecified) colors.text else valueColor, maxLines = 1)
                detail?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = colors.textTertiary, maxLines = 1)
                }
            }
            if (onClick != null) {
                Icon(NaruIcons.ChevronRight, contentDescription = null, tint = CommaColors.chevron,
                    modifier = Modifier.size(CommaDimens.smallIcon))
            }
        }
    }
}


/** 23.0 → "23", 26.4 → "26.4" */
internal fun Float.celsiusText(): String =
    if (this % 1f == 0f) toInt().toString() else String.format(Locale.getDefault(), "%.1f", this)

/** 하단 바 기본 안내: 복구는 하되, 확인하지 못한 항목은 완료 화면에서 알린다 (복구를 보장하지 않는다) */
internal const val COMMA_RESTORE_NOTE = "끝나면 원래대로 되돌리고, 확인하지 못한 항목은 완료 화면에서 알려 드려요"

/** 옅은 버튼 ("미리 듣기"): 본문색 5% 바탕이라 흰 행·파란 행 어디서나 피그마와 같은 톤이 된다 */
@Composable
internal fun CommaTonalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = NaruTheme.colors
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = NaruShapes.button,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.text.copy(alpha = CommaColors.TONAL_BUTTON_ALPHA),
            contentColor = colors.text,
        ),
        contentPadding = PaddingValues(horizontal = NaruSpacing.card, vertical = CommaDimens.itemGap),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** 라디오 표시 (소리 고르기). 선택: 파란 원 + 흰 점, 꺼짐: 회색 테두리 흰 원. 누르기는 행 전체가 맡는다. */
@Composable
internal fun CommaRadio(selected: Boolean) {
    val colors = NaruTheme.colors
    Box(Modifier.size(CommaDimens.ICON_CHIP.dp), contentAlignment = Alignment.Center) {
        if (selected) {
            Box(Modifier.size(CommaDimens.radioSize).clip(NaruShapes.pill).background(colors.accent),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(CommaDimens.radioDot).clip(NaruShapes.pill).background(colors.card))
            }
        } else {
            Box(Modifier.size(CommaDimens.radioSize).clip(NaruShapes.pill).background(colors.card)
                .border(CommaDimens.radioBorder, CommaColors.radioOff, NaruShapes.pill))
        }
    }
}

/** 앱 무드 조명을 섞은 화면 바탕 (조명 0 → 기본 바탕, 1 → 따뜻한 색 25%) */
@Composable
internal fun commaMoodBackground(lighting: Float): Color =
    androidx.compose.ui.graphics.lerp(NaruTheme.colors.background, CommaColors.moodLight,
        lighting.coerceIn(0f, 1f) * CommaColors.MOOD_LIGHT_STRENGTH)
