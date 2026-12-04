package ai.naru.app.comma

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommaIntentRulesTest {
    @Test
    fun `요청 예문을 구조화된 제안으로만 변환한다`() {
        assertEquals(CommaProposedChange.Duration(20),
            CommaIntentRules.interpretLocally("20분만 쉬고 싶어", RestPhase.READY)?.change)
        assertEquals(CommaProposedChange.TemperatureDelta(1f),
            CommaIntentRules.interpretLocally("조금 더 따뜻하게 해 줘", RestPhase.RESTING)?.change)
        assertEquals(CommaProposedChange.TemperatureAbsolute(25f),
            CommaIntentRules.interpretLocally("25도로 맞춰 줘", RestPhase.READY)?.change)
        assertEquals(CommaProposedChange.Sound(RestSound.RAIN),
            CommaIntentRules.interpretLocally("빗소리로 바꿔 줘", RestPhase.READY)?.change)
        assertEquals(CommaProposedChange.Sound(RestSound.SILENT),
            CommaIntentRules.interpretLocally("소리 없이 쉬고 싶어", RestPhase.READY)?.change)
        assertEquals(CommaProposedChange.Brightness(15),
            CommaIntentRules.interpretLocally("화면을 어둡게 해 줘", RestPhase.READY)?.change)
        assertEquals(CommaProposedChange.Extension(5),
            CommaIntentRules.interpretLocally("5분만 더 쉴래", RestPhase.WAKING)?.change)
    }

    @Test
    fun `시간과 자연음을 한 문장에서 함께 읽는다`() {
        assertEquals(
            listOf(CommaProposedChange.Duration(20), CommaProposedChange.Sound(RestSound.RAIN)),
            CommaIntentRules.interpretLocally("20분 휴식 빗소리 들을게", RestPhase.READY)?.changes,
        )
    }

    @Test
    fun `복합 요청은 한 승인 카드의 여러 변경으로 만든다`() {
        val proposal = CommaIntentRules.interpretLocally(
            "20분 동안 따뜻하게 빗소리 들으면서 쉴래",
            RestPhase.READY,
        )!!
        assertEquals(
            listOf(
                CommaProposedChange.Duration(20),
                CommaProposedChange.TemperatureDelta(1f),
                CommaProposedChange.Sound(RestSound.RAIN),
            ),
            proposal.changes,
        )
        assertEquals(CommaProposalSource.LOCAL_RULE, proposal.source)
    }

    @Test
    fun `현재 단계와 capability에서 허용되지 않은 제안은 거부한다`() {
        assertNull(CommaIntentRules.interpretLocally("20분만 쉬고 싶어", RestPhase.RESTING))
        assertNull(CommaIntentRules.interpretLocally("5분만 더 쉴래", RestPhase.READY))
        val unsupported = VehicleCapabilities()
        assertTrue(!CommaIntentRules.validate(
            listOf(CommaProposedChange.TemperatureAbsolute(25f)),
            RestPhase.READY,
            unsupported,
        ))
    }

}
