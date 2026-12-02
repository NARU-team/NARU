package ai.naru.app.camping.intent

import ai.naru.app.camping.arrival.PlaceType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class GleoCampingProposalsTest {

    @Test
    fun `차박 항목을 제안으로 바꾼다`() {
        val proposals = GleoCampingProposals.from(
            mapOf("targetTemperatureCelsius" to 22, "wakeTime" to "6:30", "campingTheme" to "LAKE", "soundOn" to false),
        )
        assertEquals(
            listOf(
                IntentProposal(IntentAction.SET_TEMPERATURE, celsius = 22f),
                IntentProposal(IntentAction.SET_WAKE_TIME, time = LocalTime.of(6, 30)),
                IntentProposal(IntentAction.SET_THEME, theme = PlaceType.LAKE),
                IntentProposal(IntentAction.SET_SOUND, on = false),
            ),
            proposals,
        )
    }

    @Test
    fun `쉼표 소리는 차박 테마나 소리 끄기로 받는다`() {
        assertEquals(listOf(IntentProposal(IntentAction.SET_THEME, theme = PlaceType.BEACH)), GleoCampingProposals.from(mapOf("restSound" to "OCEAN")))
        assertEquals(listOf(IntentProposal(IntentAction.SET_SOUND, on = false)), GleoCampingProposals.from(mapOf("restSound" to "SILENT")))
    }

    @Test
    fun `잘못된 시각은 버린다`() {
        assertEquals(emptyList<IntentProposal>(), GleoCampingProposals.from(mapOf("wakeTime" to "아침")))
    }
}
