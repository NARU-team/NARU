package ai.naru.app.camping.intent

import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.comma.GleoCommaContract

/**
 * Gleo 설정 제안 파라미터 → 차박 제안 목록 (이슈 #79). 값 검사·범위 조정은 [IntentRules.resolve]가 한다.
 * - 쉼표용 restSound도 받는다: OCEAN→해변, FOREST→숲, LAKE→호수 테마, SILENT→소리 끄기
 */
object GleoCampingProposals {

    fun from(p: Map<String, Any?>): List<IntentProposal> = buildList {
        (p["targetTemperatureCelsius"] as? Number)?.let { add(IntentProposal(IntentAction.SET_TEMPERATURE, celsius = it.toFloat())) }
        (p["temperatureDeltaCelsius"] as? Number)?.let { add(IntentProposal(IntentAction.ADJUST_TEMPERATURE, deltaC = it.toFloat())) }
        (p["wakeTime"] as? String)?.let(GleoCommaContract::parseWakeTime)?.let { add(IntentProposal(IntentAction.SET_WAKE_TIME, time = it)) }
        if (p["wakeAtSunrise"] == true) add(IntentProposal(IntentAction.WAKE_AT_SUNRISE))
        val theme = (p["campingTheme"] as? String)?.let { runCatching { PlaceType.valueOf(it) }.getOrNull() }
            ?: when (p["restSound"]) {
                "OCEAN" -> PlaceType.BEACH
                "FOREST" -> PlaceType.FOREST
                "LAKE" -> PlaceType.LAKE
                else -> null
            }
        theme?.let { add(IntentProposal(IntentAction.SET_THEME, theme = it)) }
        val soundOn = (p["soundOn"] as? Boolean) ?: if (p["restSound"] == "SILENT") false else null
        soundOn?.let { add(IntentProposal(IntentAction.SET_SOUND, on = it)) }
    }
}
