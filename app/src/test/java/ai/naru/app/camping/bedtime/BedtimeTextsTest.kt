package ai.naru.app.camping.bedtime

import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.camping.intent.IntentAction
import ai.naru.app.camping.intent.IntentProposal
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class BedtimeTextsTest {

    private fun settings(wakeAt: LocalTime, basis: WakeBasis) =
        BedtimeSettings(targetTempC = 22f, wakeAt = wakeAt, wakeBasis = basis, theme = PlaceType.FOREST)

    @Test
    fun `일출을 알고 아직 일출 기상이 아니면 일출 버튼`() {
        assertEquals(listOf("더 따뜻하게", "배터리 아끼기", "일출에 깨워 줘"),
            BedtimeTexts.suggestionChips(settings(LocalTime.of(7, 0), WakeBasis.MANUAL), LocalTime.of(7, 12)).map { it.label })
    }

    @Test
    fun `이미 7시면 7시 버튼 대신 다른 시각`() {
        val half = BedtimeTexts.suggestionChips(settings(LocalTime.of(7, 0), WakeBasis.MANUAL), null)[2]
        assertEquals("6시 반에 깨워 줘", half.label)
        assertEquals(IntentProposal(IntentAction.SET_WAKE_TIME, time = LocalTime.of(6, 30)), half.proposal)
        assertEquals("7시에 깨워 줘", BedtimeTexts.suggestionChips(settings(LocalTime.of(6, 52), WakeBasis.SUNRISE), LocalTime.of(7, 12))[2].label)
    }

    @Test
    fun `배터리 아끼기는 바깥 온도 쪽으로 1도`() {
        val s = settings(LocalTime.of(7, 0), WakeBasis.MANUAL) // 22°C
        assertEquals(-1f, BedtimeTexts.suggestionChips(s, null, outsideMinC = 6f)[1].proposal.deltaC)
        assertEquals(-1f, BedtimeTexts.suggestionChips(s, null, outsideMinC = null)[1].proposal.deltaC)
        assertEquals(1f, BedtimeTexts.suggestionChips(s, null, outsideMinC = 26f)[1].proposal.deltaC)
        assertEquals(1f, BedtimeTexts.suggestionChips(s, null)[0].proposal.deltaC)
    }
}
