package ai.naru.app.comma.theme

import androidx.compose.ui.graphics.Color

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)

/**
 * 쉼표 모드 전용 색 (피그마 v3 "쉼표 모드" PNG에서 뽑은 값).
 * 공통 색(바탕, 카드, 글자, 강조 파랑, 버튼)은 NaruTheme.colors(NaruTokens.kt)를 쓰고, 거기에 없는 색만 여기에 둔다.
 */
object CommaColors {
    /** 설정 행 오른쪽 › 화살표 */
    val chevron = Color(0xFF8B95A1)

    /** 세그먼트 바탕 (나루 공통 segment #EBECEE보다 밝다) */
    val segment = Color(0xFFF3F3F3)

    /** 세그먼트에서 선택되지 않은 칸 사이 구분선 */
    val segmentDivider = Color(0xFFD0D0D1)

    /** 설정 행 아이콘 원 (나루 공통 accentSurface #F4F8FF보다 진하다) */
    val iconChip = Color(0xFFE5EFFF)

    /** 라디오 버튼 꺼짐 테두리 (소리 고르기) */
    val radioOff = Color(0xFFD0D0D1)

    /** 미리 듣기·내 노래 듣기 같은 옅은 버튼: 본문색을 이 투명도로 깐다 (흰 행에서 #F3F3F3, 파란 행에서 #EAEDF3) */
    const val TONAL_BUTTON_ALPHA = 0.05f

    /** 남은 시간 링 바탕 (나루 공통 track #E3E5E9보다 조금 진하다) */
    val ringTrack = Color(0xFFE0E1E6)

    /** 앱 무드 조명: 화면 바탕에 섞는 따뜻한 색과 최대 세기 (조명 100%일 때 25%) */
    val moodLight = Color(0xFFFFC580)
    const val MOOD_LIGHT_STRENGTH = 0.25f

    /** 쉼표 종료 배너의 완료 체크 (따뜻한 갈색) */
    val restDone = Color(0xFFB5651D)

    /** 휴식 시간 타임라인 막대 시작 쪽 강조 파랑 투명도 (끝은 불투명 강조 파랑) */
    const val TIMELINE_START_ALPHA = 0.4f
}
