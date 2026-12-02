package ai.naru.app.comma

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 쉼표 종료 화면 "완료"를 눌렀을 때 submitFeedback으로 넘길 값 */
class FinishedFeedbackSubmitTest {
    @Test
    fun `온도와 만족도를 모두 고르면 그 값으로 저장한다`() {
        assertEquals(
            FinishedFeedback("session", 4, TemperatureFeedback.COMFORTABLE),
            finishedFeedbackToSubmit("session", true, 4, TemperatureFeedback.COMFORTABLE),
        )
    }

    @Test
    fun `만족도 경계값 1과 5는 저장하고 0과 6은 저장하지 않는다`() {
        assertEquals(1, finishedFeedbackToSubmit("s", true, 1, TemperatureFeedback.TOO_COLD)?.satisfaction)
        assertEquals(5, finishedFeedbackToSubmit("s", true, 5, TemperatureFeedback.TOO_WARM)?.satisfaction)
        assertNull(finishedFeedbackToSubmit("s", true, 0, TemperatureFeedback.TOO_COLD))
        assertNull(finishedFeedbackToSubmit("s", true, 6, TemperatureFeedback.TOO_COLD))
    }

    @Test
    fun `온도를 고르지 않으면 저장하지 않는다`() {
        assertNull(finishedFeedbackToSubmit("session", true, 3, null))
    }

    @Test
    fun `기록이 없으면 저장하지 않는다`() {
        assertNull(finishedFeedbackToSubmit(null, true, 3, TemperatureFeedback.COMFORTABLE))
    }

    @Test
    fun `피드백 줄이 숨겨진 경우(DEMO·Mock·이미 저장)는 저장하지 않는다`() {
        assertNull(finishedFeedbackToSubmit("session", false, 3, TemperatureFeedback.COMFORTABLE))
    }
}
