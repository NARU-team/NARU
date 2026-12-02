package ai.naru.app.comma.theme

import ai.naru.app.ui.theme.Pretendard
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Set of Material typography styles to start with
val Typography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    )
    /* Other default text styles to override
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
    */
)

/**
 * 쉼표 모드 글자 중 나루 글자 계층(Theme.kt naruTypography)에 없는 크기만 둔다. 크기는 피그마 단위다 (FigmaFrame 안에서 사용).
 * 나머지는 MaterialTheme.typography(titleLarge 20, titleMedium 15, bodyLarge 14, labelMedium 12)를 쓴다.
 */
object CommaType {
    /** 제안 문장 ("30분 동안 23°C로 맞춰 둘게요") */
    val headline = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)

    /** 설정 행 값 ("26 → 23°C", "빗소리") */
    val value = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)

    /** 휴식 중 상태 카드 값 ("23°C로 맞춰 뒀어요", "71%") */
    val statusValue = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 22.sp)

    /** 쉼표 종료 배너 제목 ("30분 쉬었어요"), 카드 큰 값 ("26 → 23°C") */
    val bannerTitle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp)
    val bigValue = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp)

    /** 깨우는 시각 ("16:42") */
    val clock = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Bold, fontSize = 56.sp, lineHeight = 56.sp)
}
