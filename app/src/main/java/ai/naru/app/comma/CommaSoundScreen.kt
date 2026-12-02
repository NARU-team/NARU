package ai.naru.app.comma

import ai.naru.app.comma.theme.CommaDimens
import ai.naru.app.comma.theme.CommaType
import ai.naru.app.ui.components.NaruPrimaryButton
import ai.naru.app.ui.components.naruShadow
import ai.naru.app.ui.theme.NaruShapes
import ai.naru.app.ui.theme.NaruSpacing
import ai.naru.app.ui.theme.NaruTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role

private data class SoundChoice(
    val sound: RestSound,
    val title: String,
    val detail: String,
    val previewable: Boolean,
)

private val figmaSoundChoices = listOf(
    SoundChoice(RestSound.RAIN, "잔잔한 빗소리", "차분하게 고른 소리", true),
    SoundChoice(RestSound.OCEAN, "해변", "낮은 파도 소리", true),
    SoundChoice(RestSound.FOREST, "숲", "풀벌레와 바람 소리", true),
    SoundChoice(RestSound.LAKE, "호수", "잔물결 소리", true),
    SoundChoice(RestSound.SILENT, "소리 없이", "알람만 울려요", false),
)

/** 소리 고르기 (피그마 v3 "소리 고르기"). "내 노래 듣기"는 연결할 이벤트가 없어 뺐다 (docs/comma-design-todo.md). */
@Composable
internal fun CommaSoundScreen(
    ui: RestUiState,
    actions: RestUiActions,
    onBack: () -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(ui.session.settings.sound) }
    var previewing by remember { mutableStateOf<RestSound?>(null) }
    var previewFailed by remember { mutableStateOf(false) }
    val previous = ui.history.records.firstOrNull { it.source == RecordSource.REAL }?.sound

    DisposableEffect(previewing) {
        previewFailed = previewing?.let { !RestAudioCoordinator.playNature(it) } ?: false
        onDispose { RestAudioCoordinator.stopNature() }
    }

    CommaDesignTheme {
        CommaFigmaScreen(
            title = "소리 고르기",
            onBack = onBack,
            bottomBar = {
                CommaBottomBar(
                    if (previewFailed) CommaNote("소리를 재생하지 못했습니다. 선택은 적용할 수 있습니다.", CommaNoteKind.WARNING)
                    else CommaNote("다음 휴식에는 지난번에 고른 소리를 표시해 드려요"),
                ) {
                    NaruPrimaryButton("이 소리로 정하기", onClick = {
                        previewing = null
                        actions.configure(ui.session.settings.copy(sound = selected))
                        onBack()
                    }, modifier = Modifier.heightIn(min = CommaDimens.bottomButtonHeight))
                }
            },
        ) {
            Text("어떤 소리와 쉴까요?", style = MaterialTheme.typography.headlineMedium, color = NaruTheme.colors.text)
            val rows: @Composable (Modifier) -> Unit = { rowModifier ->
                figmaSoundChoices.forEach { choice ->
                    SoundRow(
                        choice = choice,
                        selected = selected == choice.sound,
                        lastChosen = previous == choice.sound,
                        previewing = previewing == choice.sound,
                        onSelect = {
                            selected = choice.sound
                            if (!choice.previewable) previewing = null
                        },
                        onPreview = { previewing = if (previewing == choice.sound) null else choice.sound },
                        modifier = rowModifier,
                    )
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                if (maxHeight > maxWidth) {
                    // 세로 창: 행은 제 높이대로, 넘치면 스크롤
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(NaruSpacing.small),
                    ) { rows(Modifier) }
                } else {
                    // 가로 창: 피그마처럼 5행이 남은 높이를 나눠 가져 선택한 행까지 한 화면에 보인다
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(NaruSpacing.small),
                    ) { rows(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 소리 한 줄: 라디오 + 이름/설명 + (미리 듣기). 선택되면 연한 파랑 바탕과 파란 테두리. */
@Composable
private fun SoundRow(
    choice: SoundChoice,
    selected: Boolean,
    lastChosen: Boolean,
    previewing: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NaruTheme.colors
    var m = modifier.fillMaxWidth().naruShadow(NaruShapes.card).clip(NaruShapes.card)
        .background(if (selected) colors.accentSurface else colors.card)
    if (selected) m = m.border(CommaDimens.selectedBorder, colors.accent, NaruShapes.card)
    Row(
        m.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = CommaDimens.cardPadding, vertical = CommaDimens.soundRowVertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CommaDimens.columnGap),
    ) {
        CommaRadio(selected)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CommaDimens.textGap)) {
            Text(choice.title, style = CommaType.value, color = colors.text)
            Text(if (lastChosen) "지난번에 고른 소리" else choice.detail,
                style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
        }
        if (choice.previewable) {
            CommaTonalButton(if (previewing) "미리 듣기 중" else "미리 듣기", onPreview,
                Modifier.heightIn(min = CommaDimens.panelButtonHeight))
        }
    }
}
