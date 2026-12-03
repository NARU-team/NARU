package ai.naru.app.ui.camping

import ai.naru.app.ui.components.naruShadow
import ai.naru.app.camping.AssistantState
import ai.naru.app.camping.CampingUiState
import ai.naru.app.camping.ControlKind
import ai.naru.app.ui.components.CardTone
import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.camping.bedtime.ControlResult
import ai.naru.app.camping.intent.TurnRole
import ai.naru.app.camping.night.NightThresholds
import ai.naru.app.camping.night.ThemeTimer
import ai.naru.app.ui.components.NaruBottomBar
import ai.naru.app.ui.components.NaruCard
import ai.naru.app.ui.components.NaruConfirmDialog
import ai.naru.app.ui.components.NaruIconCircle
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.NaruSecondaryButton
import ai.naru.app.ui.components.NaruSwitch
import ai.naru.app.ui.theme.FigmaFrame
import ai.naru.app.ui.theme.NaruIcons
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.naru.app.R
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.width
import ai.naru.app.ui.theme.Pretendard
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import ai.naru.app.ui.components.NaruStepHeader
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** 차박 중에서 누를 수 있는 동작 */
data class NightScreenActions(
    val onToggleSound: () -> Unit = {},
    val onEndNow: () -> Unit = {},
    /** 음성 안내 켜기/끄기 */
    val onToggleVoice: () -> Unit = {},
    val assistant: AssistantActions = AssistantActions(),
    /** 배터리 하한 경고 [확인] / [차박 종료] */
    val onDismissBatteryWarning: () -> Unit = {},
    val onEndForBattery: () -> Unit = {},
    /** 제어 실패 [한 번 더 시도] / [이대로 쉬기] */
    val onRetryControls: () -> Unit = {},
    val onDismissControlAlert: () -> Unit = {},
    /** 테마 끄기 / 다시 켜기 / 조명 칩 (피그마 v2 갱신 "테마 끄기와 종료 경로") */
    val onTurnThemeOff: () -> Unit = {},
    val onTurnThemeOn: () -> Unit = {},
    val onToggleLight: () -> Unit = {},
    /** 설정 온도 한 칸(0.5°C) 내리기/올리기: 누르면 바로 차량에 적용 (사용자가 직접 누른 값만) */
    val onAdjustTemperature: (Int) -> Unit = {},
)

private val hhmm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 피그마 v3 "차박 중", "테마 끈 뒤", "끝내기 확인", "배터리 알림" (이슈 #39 → #97). 값은 피그마 px ÷ 2.
 * 왼쪽 밤 그림 카드(1044px) + 오른쪽 상태 카드 3장(520px) → 하단 [테마 끄기] [차박 끝내기].
 */
@Composable
fun NightScreen(state: CampingUiState, voiceInputAvailable: Boolean, actions: NightScreenActions, modifier: Modifier = Modifier) {
    val colors = NaruTheme.colors
    var confirming by remember { mutableStateOf(false) }
    val settings = state.bedtime?.settings
    FigmaFrame(modifier = modifier.fillMaxSize().background(colors.background)) {
        Column(modifier = Modifier.fillMaxSize().padding(NaruSpacing.panel), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // 피그마: ‹ 차박 중. 뒤로는 차박을 끝낼지 묻는다 (밤에는 돌아갈 앞 단계가 없음)
            NaruStepHeader(title = "차박 중", onBack = { if (!state.restoring) confirming = true })
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NightCard(
                    wakeAt = state.wakeDateTime,
                    sunrise = state.bedtime?.sunrise?.format(hhmm),
                    theme = settings?.theme ?: PlaceType.BEACH,
                    themeOn = state.themeOn,
                    modifier = Modifier.weight(1044f).fillMaxHeight(),
                )
                Column(modifier = Modifier.weight(520f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SideCard(
                        icon = NaruIcons.Thermometer,
                        // 피그마: 실내 / 21°C로 맞춰 뒀어요. 한 칸 내리기·올리기 버튼은 기존 기능이라 오른쪽에 남긴다
                        label = "실내",
                        value = settings?.let { "${it.targetTempC.formatTemp()}°C로 맞춰 뒀어요" } ?: "-",
                        note = state.temperatureApply?.problem("온도"),
                        modifier = Modifier.weight(1f),
                        trailing = if (settings != null && state.temperatureApply != ControlResult.NotSupported) {
                            {
                                TempStepButton(NaruIcons.ChevronLeft, "온도 내리기", enabled = !state.restoring) { actions.onAdjustTemperature(-1) }
                                TempStepButton(NaruIcons.ChevronRight, "온도 올리기", enabled = !state.restoring) { actions.onAdjustTemperature(1) }
                            }
                        } else {
                            null
                        },
                    )
                    ThemeSideCard(state, actions, Modifier.weight(1f))
                    SideCard(
                        icon = NaruIcons.Battery,
                        label = "배터리",
                        value = if (state.batteryWarned) {
                            "${NightThresholds.BATTERY_LIMIT_PERCENT}%까지 내려왔어요"
                        } else {
                            "${state.batteryPercent?.let { "$it%" } ?: "알 수 없음"} (${NightThresholds.BATTERY_LIMIT_PERCENT}%에서 알려요)"
                        },
                        note = null,
                        modifier = Modifier.weight(1f),
                        warning = state.batteryWarned,
                    )
                }
            }
            AssistantStrip(state.assistant, actions.assistant)
            NaruBottomBar(note = if (state.restoring) "차량 설정을 원래대로 되돌리는 중이에요…" else null) {
                if (state.assistant.available && voiceInputAvailable) {
                    NaruSecondaryButton(
                        text = if (state.assistant.listening) "그만 듣기" else "나루에게 말하기",
                        onClick = actions.assistant.onToggleListening,
                        enabled = !state.assistant.busy,
                    )
                }
                Text(text = "음성 안내", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary, modifier = Modifier.align(Alignment.CenterVertically))
                NaruSwitch(checked = state.voiceOn, onCheckedChange = { actions.onToggleVoice() }, modifier = Modifier.align(Alignment.CenterVertically))
                if (state.themeOn) NaruSecondaryButton(text = "테마 끄기", onClick = actions.onTurnThemeOff, enabled = !state.restoring)
                NaruPrimaryButton(text = "차박 끝내기", onClick = { confirming = true }, enabled = !state.restoring)
            }
        }
        // 팝업은 피그마 프레임 안에서 열어야 1dp = 1 피그마 단위 밀도가 팝업으로 이어진다
        // 한 번에 하나만: 종료 확인 > 배터리 하한 > 제어 실패
        if (!confirming && state.batteryWarning) {
            val temps = listOfNotNull(
                state.cabinTempC?.let { "실내 ${it.formatTemp()}°C" },
                state.outsideTempC?.let { "실외 ${it.formatTemp()}°C" },
            ).joinToString(", ")
            NaruConfirmDialog(
                title = "배터리가 ${NightThresholds.BATTERY_LIMIT_PERCENT}%까지 내려왔어요",
                message = "온도를 계속 맞춰 두면 아침에 쓸 수 있는 배터리가 더 줄어요." + if (temps.isNotEmpty()) " 지금 ${temps}예요." else "",
                confirmText = "차박 끝내기",
                dismissText = "확인",
                onConfirm = actions.onEndForBattery,
                onDismiss = actions.onDismissBatteryWarning,
                warning = true,
            )
        } else if (!confirming && state.controlAlert.isNotEmpty()) {
            val subject = when {
                state.controlAlert.size > 1 -> "공조와 조명을"
                ControlKind.TEMPERATURE in state.controlAlert -> "공조를"
                else -> "조명을"
            }
            val where = if (ControlKind.TEMPERATURE in state.controlAlert) "하단 바의 공조에서" else "차량 설정에서"
            NaruConfirmDialog(
                title = "$subject 바꾸지 못했어요",
                message = "나루 화면, 소리, 알람은 적용됐어요. 한 번 더 시도해도 안 되면 $where 직접 맞춰 주세요.",
                confirmText = "한 번 더 시도",
                dismissText = "이대로 쉬기",
                onConfirm = actions.onRetryControls,
                onDismiss = actions.onDismissControlAlert,
                warning = true,
            )
        }
        if (confirming) {
            NaruConfirmDialog(
                title = "차박을 끝낼까요?",
                message = "온도, 조명, 소리를 원래대로 되돌리고 ${settings?.wakeAt?.format(hhmm) ?: ""} 알람을 꺼요.",
                confirmText = "차박 끝내기",
                dismissText = "계속 자기",
                onConfirm = {
                    confirming = false
                    actions.onEndNow()
                },
                onDismiss = { confirming = false },
            )
        }
    }
}

/**
 * 큰 밤 카드 (피그마 night_art 1044 × 852px): 밤하늘 그라데이션 · 별 · 달과 달무리 · 수평선 구름 · 바다와 물결 · 모래.
 * 숲은 바다 대신 언덕과 나무, 호수는 모래 없이 물. 테마를 끄면 같은 그림을 어둡게 덮고 달을 회색으로 (피그마 "테마 끈 뒤").
 */
@Composable
private fun NightCard(wakeAt: LocalDateTime?, sunrise: String?, theme: PlaceType, themeOn: Boolean, modifier: Modifier) {
    // 남은 시간은 30초마다 다시 계산한다
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(30_000)
            value = LocalDateTime.now()
        }
    }
    Box(modifier = modifier.naruShadow(NaruShapes.card).clip(NaruShapes.card)) {
        if (theme == PlaceType.BEACH) {
            // 해변은 피그마 night_art 그림을 그대로 쓴다 (켜짐 / 테마 끈 뒤 두 장, 유저가 내보냄)
            Image(
                painter = painterResource(if (themeOn) R.drawable.night_art_beach else R.drawable.night_art_beach_off),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // 숲·호수는 피그마 그림이 없어 같은 색으로 그린다
            NightArt(theme, themeOn, Modifier.fillMaxSize())
        }
        Column(modifier = Modifier.padding(36.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = "기상 알람", style = NightLabelStyle, color = Color.White.copy(alpha = if (themeOn) 0.8f else 0.6f))
            Text(text = wakeAt?.format(hhmm) ?: "--:--", style = NightTimeStyle, color = Color.White.copy(alpha = if (themeOn) 1f else 0.7f))
            wakeAt?.let {
                val left = Duration.between(now, it).coerceAtLeast(Duration.ZERO)
                val hours = left.toHours()
                val minutes = left.toMinutes() % 60
                val leftText = if (hours > 0) "${hours}시간 ${minutes}분" else "${minutes}분"
                Text(
                    text = "$leftText 뒤에 깨워 드려요${sunrise?.let { s -> " (일출 $s)" } ?: ""}",
                    style = NightSubStyle,
                    color = Color.White.copy(alpha = if (themeOn) 0.85f else 0.6f),
                )
            }
        }
    }
}

/** 숲·호수 밤 그림. 색은 피그마 해변 그림에서 뽑았다 */
@Composable
private fun NightArt(theme: PlaceType, themeOn: Boolean, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val horizon = h * HORIZON
        // 하늘: 남색 → 보라 → 수평선 분홍
        drawRect(Brush.verticalGradient(0f to SKY_TOP, 0.6f to SKY_MID, 0.88f to SKY_LOW, 1f to SKY_HORIZON, startY = 0f, endY = horizon), size = Size(w, horizon))
        for ((fx, fy) in STARS) drawCircle(Color.White.copy(alpha = 0.7f), radius = 2.5f, center = Offset(w * fx, h * fy))
        // 달무리 + 달
        val moonCenter = Offset(w * 0.766f, h * 0.2f)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), center = moonCenter, radius = w * 0.2f), radius = w * 0.2f, center = moonCenter)
        drawCircle(MOON, radius = w * 0.063f, center = moonCenter)
        // 수평선 근처 분홍 구름
        drawOval(CLOUD, topLeft = Offset(w * 0.06f, horizon - h * 0.07f), size = Size(w * 0.2f, h * 0.035f))
        drawOval(CLOUD.copy(alpha = 0.35f), topLeft = Offset(w * 0.25f, horizon - h * 0.11f), size = Size(w * 0.14f, h * 0.025f))
        when (theme) {
            PlaceType.FOREST -> {
                // 언덕 두 겹 + 나무 그림자
                drawRect(HILL_FAR, topLeft = Offset(0f, horizon), size = Size(w, h - horizon))
                drawOval(HILL_NEAR, topLeft = Offset(-w * 0.2f, horizon + h * 0.1f), size = Size(w * 0.9f, h * 0.5f))
                drawOval(HILL_NEAR, topLeft = Offset(w * 0.4f, horizon + h * 0.16f), size = Size(w * 0.9f, h * 0.5f))
                for ((cx, top) in TREES) {
                    val tw = w * 0.07f
                    val base = horizon + h * 0.2f
                    drawPath(
                        Path().apply {
                            moveTo(w * cx, h * top)
                            lineTo(w * cx - tw / 2, base)
                            lineTo(w * cx + tw / 2, base)
                            close()
                        },
                        TREE,
                    )
                }
            }
            else -> {
                drawRect(Brush.verticalGradient(listOf(SEA_TOP, SEA_BOTTOM), startY = horizon, endY = h), topLeft = Offset(0f, horizon), size = Size(w, h - horizon))
                for (row in if (theme == PlaceType.BEACH) listOf(0.66f, 0.79f) else listOf(0.7f)) {
                    val y = h * row
                    val waves = 6
                    val step = w / waves
                    val path = Path().apply {
                        moveTo(0f, y)
                        for (k in 0 until waves) {
                            relativeQuadraticTo(step / 4, -h * 0.025f, step / 2, 0f)
                            relativeQuadraticTo(step / 4, h * 0.025f, step / 2, 0f)
                        }
                    }
                    drawPath(path, WAVE, style = Stroke(width = 2.dp.toPx()))
                }
                // 해변: 아래쪽 둥근 모래톱
                if (theme == PlaceType.BEACH) drawOval(SAND, topLeft = Offset(-w * 0.25f, h * 0.87f), size = Size(w * 1.5f, h * 0.3f))
            }
        }
        // 테마를 끄면 어둡게 덮고 달은 회색
        if (!themeOn) {
            drawRect(THEME_OFF_SHADE)
            drawCircle(MOON_OFF, radius = w * 0.063f, center = moonCenter)
        }
    }
}

@Composable
private fun SideCard(
    icon: ImageVector,
    label: String,
    value: String,
    note: String?,
    modifier: Modifier,
    warning: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = NaruTheme.colors
    val tone = if (warning) CardTone.WARNING else CardTone.DEFAULT
    // 테마 카드와 같은 배치: 위 줄(아이콘 + 이름/값) → 아래 버튼 줄. 버튼을 값 옆에 두면 "21°C로 맞춰 뒀어요"가 잘렸다
    NaruCard(modifier = modifier.fillMaxWidth(), tone = tone, contentPadding = PaddingValues(horizontal = 14.dp)) {
        Column(modifier = Modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NaruIconCircle(icon, tone = tone, size = 36)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    // 실패 안내는 이름 줄 옆에 붙여 줄 수를 늘리지 않는다 (카드 높이가 고정이라 줄이 늘면 잘림)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(text = label, style = SideLabelStyle, color = colors.textTertiary, maxLines = 1)
                        note?.let { Text(text = "· $it", style = SideLabelStyle, color = colors.warningIcon, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    Text(text = value, style = SideValueStyle, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            trailing?.let { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { it() } }
        }
    }
}

/** 설정 온도 한 칸 버튼 */
@Composable
private fun TempStepButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = NaruTheme.colors
    // [소리] [조명]과 같은 크기의 버튼 (60 × 40)
    Box(
        modifier = Modifier.height(40.dp).width(60.dp).clip(RoundedCornerShape(12.dp)).background(TOGGLE_OFF)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = if (enabled) colors.text else colors.textTertiary, modifier = Modifier.size(20.dp))
    }
}

/** 테마 카드: "해변 테마 · 42분 뒤 꺼져요 · [소리][조명]", 끄면 "꺼짐 · [다시 켜기]" */
@Composable
private fun ThemeSideCard(state: CampingUiState, actions: NightScreenActions, modifier: Modifier) {
    val colors = NaruTheme.colors
    // 종료 시각이 바뀌면(다시 켜기) 지금 시각을 바로 다시 읽는다. 15초 전 시각으로 계산하면 "61분"으로 올림된다 (이슈 #105)
    val now by produceState(LocalDateTime.now(), state.themeEndsAt) {
        value = LocalDateTime.now()
        while (true) {
            delay(15_000)
            value = LocalDateTime.now()
        }
    }
    val settings = state.bedtime?.settings
    val value = when {
        !state.themeOn -> "꺼 뒀어요"
        state.themeEndsAt != null -> "${ThemeTimer.minutesLeft(now, state.themeEndsAt)}분 뒤 꺼져요"
        else -> "켜져 있어요"
    }
    val note = when {
        !state.themeOn -> null
        state.soundOn && !state.soundPlaying -> "다른 소리 재생 중"
        state.lightOn -> state.lightApply?.problem("조명")
        else -> null
    }
    // 피그마: 위 줄(아이콘 + 해변 테마 / 42분 뒤 꺼져요) → 아래 [소리] [조명] (아이콘과 같은 왼쪽 선)
    NaruCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp)) {
        Column(modifier = Modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NaruIconCircle(NaruIcons.Tide, size = 36)
                Column {
                    // 실패 안내를 따로 한 줄 더 쓰면 아래 소리·조명 버튼이 카드 밖으로 밀려 잘린다
                    // → 테마 이름 줄 옆에 붙여 줄 수를 늘리지 않는다 (길면 말줄임)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(text = "${settings?.theme?.themeLabel() ?: ""} 테마", style = SideLabelStyle, color = colors.textTertiary, maxLines = 1)
                        note?.let { Text(text = "· $it", style = SideLabelStyle, color = colors.warningIcon, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    Text(text = value, style = SideValueStyle, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.themeOn) {
                    ToggleChip("소리", state.soundOn, actions.onToggleSound)
                    if (state.bedtime?.lightSupported != false) ToggleChip("조명", state.lightOn, actions.onToggleLight)
                } else {
                    ToggleChip("다시 켜기", on = false, onClick = actions.onTurnThemeOn, enabled = !state.restoring)
                }
            }
        }
    }
}

/** 켜짐/꺼짐 칩: 켜지면 흰 바탕 테두리, 꺼지면 회색 바탕에 흐린 글자 */
@Composable
private fun ToggleChip(text: String, on: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
    val colors = NaruTheme.colors
    // 피그마 ivi_toggle_button (120 × 80px → 60 × 40): 켜짐 흰 바탕 + 테두리, 꺼짐 연회색 바탕
    Box(
        modifier = Modifier.height(40.dp).defaultMinSize(minWidth = 60.dp).clip(RoundedCornerShape(12.dp))
            .background(if (on) colors.card else TOGGLE_OFF)
            .border(1.dp, if (on) colors.segment else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = ToggleStyle, color = if (on) colors.text else colors.textSecondary)
    }
}

/** 나루에게 말하기 결과: 대화 중일 때만 하단 위에 나타나는 줄 (답변 + 승인 카드) */
@Composable
private fun AssistantStrip(assistant: AssistantState, actions: AssistantActions) {
    val colors = NaruTheme.colors
    val lastReply = assistant.turns.lastOrNull { it.role == TurnRole.ASSISTANT }?.text
    val message = when {
        assistant.listening -> assistant.partial?.let { "듣는 중: $it" } ?: "듣고 있어요. 말씀해 주세요."
        assistant.busy -> "생각하는 중…"
        assistant.notice != null -> assistant.notice
        lastReply != null && assistant.pending.isNotEmpty() -> lastReply
        else -> null
    } ?: return
    Row(
        modifier = Modifier.fillMaxWidth().naruShadow(NaruShapes.card).clip(NaruShapes.card).background(colors.accentSurface).padding(horizontal = NaruSpacing.card, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = message, style = MaterialTheme.typography.titleMedium, color = if (assistant.notice != null) colors.warningIcon else colors.text)
            for (change in assistant.pending) Text(text = change.describe(), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        }
        if (assistant.pending.isNotEmpty()) {
            NaruPrimaryButton(text = "바꾸기", onClick = actions.onApprove)
            NaruSecondaryButton(text = "취소", onClick = actions.onReject)
        }
    }
}

/** 차량 제어 결과 중 사용자에게 알려야 할 문제 (정상 반영이면 null) */
/** 옆 카드 안내 한 줄: 카드 폭이 좁아 짧게 쓴다 (자세한 안내는 제어 실패 팝업이 맡는다) */
private fun ControlResult.problem(subject: String): String? = when (this) {
    ControlResult.Applied -> null
    ControlResult.Unverified -> "$subject 반영 확인 필요"
    ControlResult.NotSupported -> "$subject 미지원 차량"
    is ControlResult.Failed -> "$subject 변경 실패"
}

/** 수평선 높이 (피그마 바다 시작 479 / 852px) */
private const val HORIZON = 0.562f
private val SKY_TOP = Color(0xFF1F2559)
private val SKY_MID = Color(0xFF3D3B7E)
private val SKY_LOW = Color(0xFF5A4D90)
private val SKY_HORIZON = Color(0xFF826394)
private val MOON = Color(0xFFFFF1D0)
private val MOON_OFF = Color(0xFF85807A)
private val CLOUD = Color(0x99D69AB4)
private val SEA_TOP = Color(0xFF5467AD)
private val SEA_BOTTOM = Color(0xFF2C346B)
private val WAVE = Color(0x99A9B2DA)
private val SAND = Color(0xFFA88A80)
private val HILL_FAR = Color(0xFF2E3A6E)
private val HILL_NEAR = Color(0xFF243058)
private val TREE = Color(0xFF1B2448)
/** 테마 끈 뒤: 그림을 덮는 남색 그늘 (피그마 PNG 밝기 비교로 약 45%) */
private val THEME_OFF_SHADE = Color(0x7A0B0E2A)
private val TOGGLE_OFF = Color(0xFFF3F3F3)
private val STARS = listOf(0.05f to 0.06f, 0.22f to 0.05f, 0.39f to 0.04f, 0.47f to 0.16f, 0.58f to 0.12f, 0.9f to 0.3f, 0.71f to 0.27f, 0.3f to 0.2f)
private val TREES = listOf(0.12f to 0.48f, 0.2f to 0.44f, 0.72f to 0.5f, 0.82f to 0.46f, 0.9f to 0.52f)

/** "기상 알람" 30/36px */
private val NightLabelStyle = TextStyle(fontFamily = Pretendard, fontSize = 15.sp, lineHeight = 18.sp)

/** 06:50 피그마 134px 줄 높이 */
private val NightTimeStyle = TextStyle(fontFamily = Pretendard, fontSize = 60.sp, lineHeight = 67.sp, fontWeight = FontWeight.Bold)

/** "7시간 12분 뒤에 깨워 드려요" 32/38px */
private val NightSubStyle = TextStyle(fontFamily = Pretendard, fontSize = 16.sp, lineHeight = 19.sp)

/** 상태 카드 이름 24/28px */
private val SideLabelStyle = TextStyle(fontFamily = Pretendard, fontSize = 12.sp, lineHeight = 14.sp)

/** 상태 카드 값 36/44px SemiBold */
private val SideValueStyle = TextStyle(fontFamily = Pretendard, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)

/** 소리·조명 버튼 28/34px Medium */
private val ToggleStyle = TextStyle(fontFamily = Pretendard, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)
