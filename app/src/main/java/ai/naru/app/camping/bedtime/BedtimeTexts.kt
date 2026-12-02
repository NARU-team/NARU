package ai.naru.app.camping.bedtime

import ai.naru.app.camping.intent.IntentAction
import ai.naru.app.camping.intent.IntentProposal
import ai.naru.app.camping.record.MorningForecast
import java.time.LocalTime

/**
 * 취침 준비의 "나루 제안" 문장 (피그마 v2 "취침 준비 2/3", 이슈 #37). 규칙 결과를 문장으로 바꾼다.
 * 예상 잔량은 기록이 충분할 때만 범위로 말한다 (숫자를 지어내지 않음).
 */
object BedtimeTexts {

    fun suggestion(
        minTempC: Float?,
        recommendation: TemperatureRecommendation,
        forecast: MorningForecast?,
        feedback: FeedbackHint? = null,
    ): String {
        val temp = recommendation.celsius.formatTemp()
        val first = when {
            minTempC == null -> "날씨 정보가 없어 ${temp}°C를 기본으로 추천해요."
            feedback != null && RecommendationNote.FEEDBACK_APPLIED in recommendation.notes -> when (feedback.feedback) {
                TempFeedback.HOT -> "지난 비슷한 밤에 ${feedback.targetTempC.formatTemp()}°C가 더웠다고 하셔서 ${temp}°C를 추천해요."
                TempFeedback.COLD -> "지난 비슷한 밤에 ${feedback.targetTempC.formatTemp()}°C가 추웠다고 하셔서 ${temp}°C를 추천해요."
                TempFeedback.GOOD -> "지난 비슷한 밤에 ${feedback.targetTempC.formatTemp()}°C가 딱 좋았다고 하셔서 ${temp}°C를 추천해요."
            }
            RecommendationNote.LOW_BATTERY_SAVING in recommendation.notes ->
                "밤 최저 ${minTempC.formatTemp()}°C지만 배터리를 아끼려고 ${temp}°C를 추천해요."
            else -> "밤 최저 ${minTempC.formatTemp()}°C라 ${temp}°C를 추천해요."
        }
        val second = forecast?.let { " 아침까지 배터리는 ${it.lowPercent}~${it.highPercent}% 남을 거예요." } ?: ""
        return first + second
    }

    private fun Float.formatTemp(): String = if (this % 1f == 0f) toInt().toString() else "%.1f".format(this)

    /**
     * 나루 제안 요청 버튼 (피그마 v3 "더 따뜻하게 / 배터리 아끼기 / 7시에 깨워 줘", 이슈 #92).
     * 누르면 정해진 제안이 바로 승인 카드로 뜬다 (발화 해석 없이). 값 검사·범위 조정은 IntentRules.resolve.
     * - 배터리 아끼기: 공조를 덜 쓰는 쪽(바깥 온도 쪽)으로 1°C. 바깥이 더 추우면 내리고, 더 더우면 올린다
     * - 기상 버튼은 지금 설정과 겹치지 않게 고른다 (이미 7시면 "7시에 깨워 줘"는 바꿀 게 없음)
     */
    fun suggestionChips(settings: BedtimeSettings, sunrise: LocalTime?, outsideMinC: Float? = null): List<SuggestionChip> {
        val saveDelta = if (outsideMinC != null && outsideMinC > settings.targetTempC) STEP_C else -STEP_C
        val wake = when {
            sunrise != null && settings.wakeBasis != WakeBasis.SUNRISE -> SuggestionChip("일출에 깨워 줘", IntentProposal(IntentAction.WAKE_AT_SUNRISE))
            settings.wakeAt != LocalTime.of(7, 0) -> SuggestionChip("7시에 깨워 줘", IntentProposal(IntentAction.SET_WAKE_TIME, time = LocalTime.of(7, 0)))
            else -> SuggestionChip("6시 반에 깨워 줘", IntentProposal(IntentAction.SET_WAKE_TIME, time = LocalTime.of(6, 30)))
        }
        return listOf(
            SuggestionChip("더 따뜻하게", IntentProposal(IntentAction.ADJUST_TEMPERATURE, deltaC = STEP_C)),
            SuggestionChip("배터리 아끼기", IntentProposal(IntentAction.ADJUST_TEMPERATURE, deltaC = saveDelta)),
            wake,
        )
    }

    /** 요청 버튼 한 번에 바꾸는 온도 */
    private const val STEP_C = 1f
}

/** 나루 제안 요청 버튼: 화면 글자 + 누르면 낼 제안 */
data class SuggestionChip(val label: String, val proposal: IntentProposal)
