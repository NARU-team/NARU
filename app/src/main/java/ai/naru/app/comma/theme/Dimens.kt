package ai.naru.app.comma.theme

import androidx.compose.ui.unit.dp

/**
 * 쉼표 모드 간격·크기 (피그마 v3 "쉼표 모드", 단위 = 피그마 px ÷ 2, FigmaFrame 안에서 1dp = 1단위).
 * 나루 공통 값(NaruSpacing.panel 28, NaruSpacing.small 8)과 같은 것은 그쪽을 쓰고, 다른 값만 여기에 둔다.
 */
object CommaDimens {
    /** 쉼표 앱 영역 (피그마 naru_app 1700×1184px) */
    const val FRAME_WIDTH = 850f
    const val FRAME_HEIGHT = 592f

    /** 헤더 높이·뒤로 버튼 크기 (피그마 80px) */
    val headerHeight = 40.dp

    /** 뒤로 화살표 (피그마 56px) */
    val backIcon = 28.dp

    /** 화면 위아래 여백 (좌우는 NaruSpacing.panel) */
    val screenVertical = 24.dp

    /** 헤더 ↔ 본문, 본문 ↔ 하단 바 */
    val sectionGap = 14.dp

    /** 왼쪽 열 ↔ 오른쪽 열, 제안 패널 ↔ 휴식 시간 카드 */
    val columnGap = 12.dp

    /** 제안 패널 안쪽 여백 */
    val panelPadding = 14.dp

    /** 카드 안쪽 여백 */
    val cardPadding = 16.dp

    /** 아이콘 칩 ↔ 글자, 카드 안 묶음 사이 */
    val itemGap = 10.dp

    /** 알약 칩·제안 버튼 사이 */
    val chipGap = 6.dp

    /** 아이콘 칩 지름 (단위) */
    const val ICON_CHIP = 32

    /** 이름 ↔ 값 같은 위아래 글자 사이 */
    val textGap = 2.dp

    /** 아이콘 칩 안 아이콘 */
    val chipIcon = 18.dp

    /** 작은 아이콘 (하단 안내, 행 화살표) */
    val smallIcon = 16.dp

    /** 세그먼트 바깥 여백·칸 사이 */
    val segmentInset = 4.dp

    /** 세그먼트 칸 위아래 여백 (세그먼트 전체 높이가 피그마 50이 되게) */
    val segmentVertical = 10.dp

    /** 직접 설정 스테퍼 버튼 높이·최소 폭 */
    val stepButtonHeight = 32.dp

    /** 바꾸는 중 진행 막대 두께 (피그마 16px) */
    val progressHeight = 8.dp

    /** 소리 행 위아래 여백 (행 높이가 피그마 약 69가 되게) */
    val soundRowVertical = 14.dp

    /** 라디오 원 지름, 선택 점 지름, 꺼짐 테두리 두께 */
    val radioSize = 24.dp
    val radioDot = 10.dp
    val radioBorder = 1.5.dp

    /** 선택된 카드 테두리 두께 (피그마 3px) */
    val selectedBorder = 1.5.dp

    /** 휴식 시간 타임라인 막대 두께 */
    val timelineHeight = 5.dp

    /** 하단 바 버튼 높이 */
    val bottomButtonHeight = 50.dp

    /** 제안 패널 버튼 높이 */
    val panelButtonHeight = 40.dp

    /** 남은 시간 링 최대 지름·두께 (피그마 600px, 24px) */
    val ringMax = 300.dp
    val ringStroke = 12.dp

    /** 휴식 중 상태 카드 아이콘 원 (피그마 72px) */
    const val STATUS_CHIP = 36

    /** 휴식 중·알람 화면 왼쪽 링 카드 : 오른쪽 상태 카드 (522 : 260) */
    const val RESTING_LEFT_WEIGHT = 522f
    const val RESTING_RIGHT_WEIGHT = 260f

    /** 쉼표 종료 배너의 완료 원 (피그마 96px) */
    val doneCircle = 48.dp
    val doneIcon = 26.dp

    /** 설정 화면 왼쪽 열 : 오른쪽 열 (502 : 280) */
    const val SETTINGS_LEFT_WEIGHT = 502f
    const val SETTINGS_RIGHT_WEIGHT = 280f
}
