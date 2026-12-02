package ai.naru.app.camping.arrival

import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 도착 안내 화면에 보여줄 문구 (피그마 v3 "도착 안내 1/3" 4가지, 이슈 #35 → v3 #87).
 * 카드 라벨에 "(주의)" 같은 꼬리를 붙이지 않는다: 주의·실패는 카드 색([ArrivalCard.warning])으로 보여 준다 (v3).
 * 판정(등급·근거)은 [ArrivalRules]가 정하고, 여기서는 그 결과를 제목·배지·버튼·카드 문구로 바꾸기만 한다.
 * 규칙 기반 순수 함수라 단위 테스트한다. 장소의 안전이나 이용 가능을 보장하는 표현은 쓰지 않는다.
 */
enum class ArrivalStatus {
    /** 정보 확인: 특이사항 없음 */
    INFO,

    /** 현장 확인 필요 */
    CHECK,

    /** 주의·이동 권장 */
    MOVE,

    /** 조회 실패: 날씨(또는 해변의 물때)를 불러오지 못함 */
    LOOKUP_FAILED,
}

enum class ArrivalBadge { INFO, CHECK, MOVE }

/** 카드 아이콘 종류 (화면이 아이콘으로 바꾼다) */
enum class ArrivalCardKind { WEATHER, TIDE, SUNRISE, USAGE }

data class ArrivalCard(
    val kind: ArrivalCardKind,
    val label: String,
    val value: String,
    val description: String,
    val source: String,
    /** 주의 색 (연한 빨강) */
    val warning: Boolean,
    /** 카드 아래쪽 그림 (피그마 v2 갱신: 시간별 막대, 물때 시간표, 시설 목록). 없으면 설명만 */
    val detail: ArrivalCardDetail? = null,
)

/** 카드 아래쪽에 그리는 정보 */
sealed interface ArrivalCardDetail {
    /** 시간별 막대그래프. [highlightWarning]이면 강조 막대를 빨강으로 (강한 바람) */
    data class Bars(val bars: List<Bar>, val highlightWarning: Boolean) : ArrivalCardDetail

    /** 물때 시간표: 지금 → 만조 → 간조 (시간 순서) */
    data class Timeline(val events: List<TideEvent>) : ArrivalCardDetail

    /** 시설 목록(체크)과 확인 안내 한 줄 */
    data class Checklist(val items: List<String>, val pill: String?) : ArrivalCardDetail
}

/** 막대 하나: 아래 이름("18시"), 위 값("9°"), 높이 비율(0~1), 강조 여부 */
data class Bar(val label: String, val valueText: String, val fraction: Float, val highlight: Boolean)

/** 시간표 한 줄: "02:14 만조 [자는 동안]" */
data class TideEvent(val time: LocalTime, val label: String, val highlight: Boolean, val tag: String? = null)

/** 버튼: 주요(진회색) / 보조(연회색). 다시 시도 버튼은 조회 실패일 때 한 번만 */
data class ArrivalButtons(
    val confirmText: String,
    val confirmIsPrimary: Boolean,
    val showRetry: Boolean,
)

data class ArrivalPresentation(
    val state: ArrivalStatus,
    val title: String,
    val subtitle: String?,
    val badge: ArrivalBadge,
    val badgeText: String,
    val cards: List<ArrivalCard>,
    val buttons: ArrivalButtons,
    val note: String,
)

object ArrivalPresenter {

    private val hhmm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    const val SOURCE_WEATHER = "기상청 단기예보"
    const val SOURCE_TIDE = "국립해양조사원 조석예보"
    const val SOURCE_SUNRISE = "좌표로 계산한 일출 시각"

    /** 이용 정보 출처: 시연 지역은 내장 값, 근처 야영장은 관광공사 고캠핑 (출처를 사실대로 적는다) */
    const val SOURCE_USAGE = "시연 지역 내장 정보"
    const val SOURCE_GOCAMPING = "한국관광공사 고캠핑 정보"
    const val SOURCE_HERE = "등록된 장소 정보 없음"

    /**
     * @param retried 다시 시도를 이미 썼는지 (한 번만 허용)
     * @param now 조회 시각. 물때 시간표의 "지금" 줄에 쓴다 (모르면 줄을 뺀다)
     */
    fun present(site: Site, conditions: SiteConditions, assessment: ArrivalAssessment, retried: Boolean, now: LocalTime? = null): ArrivalPresentation {
        val reasons = assessment.reasons
        val weatherFailed = conditions.weather == null
        val tideFailed = site.placeType == PlaceType.BEACH && conditions.highTides == null
        // 이동 권장 근거가 있으면 조회 실패보다 먼저 보여준다 (보수적으로)
        val state = when {
            assessment.grade == ArrivalGrade.MOVE -> ArrivalStatus.MOVE
            weatherFailed || tideFailed -> ArrivalStatus.LOOKUP_FAILED
            assessment.grade == ArrivalGrade.CHECK -> ArrivalStatus.CHECK
            else -> ArrivalStatus.INFO
        }

        val (title, subtitle) = when (state) {
            ArrivalStatus.MOVE -> "오늘 밤은 다른 곳을 권해요" to null
            ArrivalStatus.LOOKUP_FAILED -> "일부 정보를 불러오지 못했어요" to
                (if (retried) "다시 불러와도 받지 못했어요. 현장에서 직접 확인해 주세요" else "${if (weatherFailed) "날씨" else "물때"}는 한 번 더 불러올 수 있어요")
            ArrivalStatus.CHECK -> checkTitle(reasons)
            ArrivalStatus.INFO -> "조회한 정보에 특이사항이 없어요" to null
        }

        val badge = when (state) {
            ArrivalStatus.INFO -> ArrivalBadge.INFO
            ArrivalStatus.MOVE -> ArrivalBadge.MOVE
            else -> ArrivalBadge.CHECK
        }
        val badgeText = when (badge) {
            ArrivalBadge.INFO -> "정보 확인"
            ArrivalBadge.CHECK -> "현장 확인 필요"
            ArrivalBadge.MOVE -> "이동 권장"
        }

        val buttons = when (state) {
            ArrivalStatus.INFO -> ArrivalButtons("취침 준비하기", confirmIsPrimary = true, showRetry = false)
            ArrivalStatus.CHECK -> ArrivalButtons("현장 확인 후 계속", confirmIsPrimary = true, showRetry = false)
            // 이동 권장이어도 일부 조회가 실패했으면 다시 시도를 한 번 준다
            ArrivalStatus.MOVE -> ArrivalButtons("그래도 준비하기", confirmIsPrimary = false, showRetry = (weatherFailed || tideFailed) && !retried)
            ArrivalStatus.LOOKUP_FAILED -> ArrivalButtons("취침 준비하기", confirmIsPrimary = retried, showRetry = !retried)
        }

        // 피그마 v3 하단 문구. 불러오기 실패 화면은 피그마에 문구가 없지만 다시 시도가 한 번뿐임을 알린다
        val note = when (state) {
            ArrivalStatus.INFO, ArrivalStatus.CHECK -> "현장 상황은 직접 확인해 주세요"
            ArrivalStatus.MOVE -> "여기서 쉴지는 직접 정해 주세요"
            ArrivalStatus.LOOKUP_FAILED -> if (retried) "현장 상황은 직접 확인해 주세요" else "다시 불러오기는 한 번만 할 수 있어요"
        }

        val cards = listOf(
            weatherCard(conditions.weather, reasons),
            if (site.placeType == PlaceType.BEACH) tideCard(conditions, reasons, now) else sunriseCard(conditions.sunrise),
            usageCard(site),
        )
        return ArrivalPresentation(state, title, subtitle, badge, badgeText, cards, buttons, note)
    }

    /** 현장 확인 필요: 가장 앞선 근거로 제목을 정한다 */
    private fun checkTitle(reasons: List<ArrivalReason>): Pair<String, String?> = when (reasons.firstOrNull { it.grade == ArrivalGrade.CHECK }) {
        ArrivalReason.PermissionUnknown -> "차박 허용 여부를 확인해 주세요" to "현장 안내판에서 확인할 수 있어요"
        is ArrivalReason.Cold -> "밤에 영하로 내려가요" to "방한 준비를 확인해 주세요"
        ArrivalReason.Rain -> "밤사이 비 소식이 있어요" to "주변 지형과 물 빠짐을 확인해 주세요"
        else -> "현장에서 한 번 더 확인해 주세요" to null
    }

    private fun weatherCard(weather: NightWeather?, reasons: List<ArrivalReason>): ArrivalCard {
        if (weather == null) {
            return ArrivalCard(ArrivalCardKind.WEATHER, "오늘 밤 날씨", "못 불러왔어요", "", SOURCE_WEATHER, warning = true)
        }
        val temp = weather.minTempC.formatTemp()
        val wind = weather.maxWindMs?.let { "바람 ${it.formatTemp()}m/s" }
        val rainText = when (weather.precipitation) {
            Precipitation.NONE -> "비 소식 없음"
            Precipitation.RAIN -> "비 예보가 있어요"
            Precipitation.HEAVY_RAIN -> "강한 비 예보가 있어요"
        }
        val warn = reasons.any { it is ArrivalReason.StrongWind || it is ArrivalReason.HeavyRain || it is ArrivalReason.ExtremeCold }
        val label = "오늘 밤 날씨"
        return when {
            weather.strongWind -> ArrivalCard(
                ArrivalCardKind.WEATHER, label,
                weather.maxWindMs?.let { "강한 바람 ${it.formatTemp()}m/s" } ?: "강한 바람",
                "최저 ${temp}°C", SOURCE_WEATHER, warn,
                detail = windBars(weather.hourly),
            )
            weather.precipitation == Precipitation.HEAVY_RAIN -> ArrivalCard(
                ArrivalCardKind.WEATHER, label, "강한 비", "밤새 강한 비가 예보돼 있어요. 최저 ${temp}°C예요", SOURCE_WEATHER, warn,
                detail = tempBars(weather.hourly),
            )
            else -> ArrivalCard(
                ArrivalCardKind.WEATHER, label, "최저 ${temp}°C", listOfNotNull(wind, rainText).joinToString(", "), SOURCE_WEATHER, warn,
                detail = tempBars(weather.hourly),
            )
        }
    }

    /** 시간별 기온 막대: 가장 낮은 시각을 강조한다 (예보가 2개 미만이면 그리지 않는다) */
    internal fun tempBars(hourly: List<HourlyForecast>): ArrivalCardDetail.Bars? {
        val points = hourly.mapNotNull { h -> h.tempC?.let { h.time to it } }
        if (points.size < 2) return null
        val lo = points.minOf { it.second }
        val hi = points.maxOf { it.second }
        return ArrivalCardDetail.Bars(
            points.map { (time, t) -> Bar(hourLabel(time), "${t.formatTemp()}°", scale(t, lo, hi), highlight = t == lo) },
            highlightWarning = false,
        )
    }

    /** 시간별 풍속 막대: 가장 센 시각을 빨강으로 강조한다 */
    internal fun windBars(hourly: List<HourlyForecast>): ArrivalCardDetail.Bars? {
        val points = hourly.mapNotNull { h -> h.windMs?.let { h.time to it } }
        if (points.size < 2) return null
        val lo = points.minOf { it.second }
        val hi = points.maxOf { it.second }
        return ArrivalCardDetail.Bars(
            points.map { (time, w) -> Bar(hourLabel(time), "${w.formatTemp()}m/s", scale(w, lo, hi), highlight = w == hi) },
            highlightWarning = true,
        )
    }

    /** 가장 낮은 값도 막대가 보이게 0.35~1 사이로 */
    private fun scale(v: Float, lo: Float, hi: Float): Float = if (hi - lo < 0.01f) 0.6f else 0.35f + 0.65f * (v - lo) / (hi - lo)

    private fun hourLabel(time: LocalTime) = "%02d시".format(time.hour)

    private fun tideCard(conditions: SiteConditions, reasons: List<ArrivalReason>, now: LocalTime?): ArrivalCard {
        val highs = conditions.highTides
            ?: return ArrivalCard(ArrivalCardKind.TIDE, "내일 새벽 물때", "못 불러왔어요", "", SOURCE_TIDE, warning = true)
        val nightHigh = reasons.filterIsInstance<ArrivalReason.NightHighTide>().firstOrNull()?.at
        val shown = nightHigh ?: highs.firstOrNull()
            ?: return ArrivalCard(ArrivalCardKind.TIDE, "내일 새벽 물때", "만조 없음", "밤사이 만조가 없어요", SOURCE_TIDE, warning = false)
        val lowTime = conditions.lowTides?.firstOrNull()
        val low = lowTime?.let { "간조는 ${it.format(hhmm)}이에요" }
        val desc = listOfNotNull(if (nightHigh != null) "자는 동안 물이 가장 높아져요" else null, low).joinToString("\n")
        val events = listOfNotNull(
            now?.let { TideEvent(it, "지금", highlight = false) },
            TideEvent(shown, "만조", highlight = true, tag = if (nightHigh != null) "자는 동안" else null),
            lowTime?.let { TideEvent(it, "간조", highlight = false) },
        )
        // 지금부터 흘러가는 순서로 (자정을 넘기면 다음 날)
        val origin = now ?: LocalTime.of(NIGHT_ORIGIN_HOUR, 0)
        val ordered = events.sortedBy { Math.floorMod(it.time.toSecondOfDay() - origin.toSecondOfDay(), 24 * 3600) }
        return ArrivalCard(
            ArrivalCardKind.TIDE,
            "내일 새벽 물때",
            "만조 ${shown.format(hhmm)}",
            desc,
            SOURCE_TIDE,
            warning = nightHigh != null,
            detail = ArrivalCardDetail.Timeline(ordered),
        )
    }

    /** "지금"을 모를 때 시간표를 정렬할 기준 (저녁) */
    private const val NIGHT_ORIGIN_HOUR = 12

    private fun sunriseCard(sunrise: LocalTime?): ArrivalCard = ArrivalCard(
        ArrivalCardKind.SUNRISE,
        "내일 일출",
        sunrise?.format(hhmm) ?: "알 수 없음",
        if (sunrise != null) "일출에 맞춰 깨워 드릴 수 있어요" else "일출 시각을 계산하지 못했어요",
        SOURCE_SUNRISE,
        warning = false,
    )

    private fun usageCard(site: Site): ArrivalCard {
        val facilities = if (site.facilities.isEmpty()) null else site.facilities.joinToString(", ").let { "$it${subjectParticle(it)} 있어요" }
        val camp = site.id.startsWith("camp-")
        val source = when {
            camp -> SOURCE_GOCAMPING
            site.id == "here" -> SOURCE_HERE
            else -> SOURCE_USAGE
        }
        return when (site.permission) {
            CampingPermission.ALLOWED -> ArrivalCard(
                ArrivalCardKind.USAGE, "이용 정보", if (camp) "등록된 자동차야영장" else "등록된 차박 장소",
                listOfNotNull(facilities, "오늘 밤 이용 가능 여부는 현장에서 확인해 주세요").joinToString("\n"), source, warning = false,
                detail = ArrivalCardDetail.Checklist(site.facilities, "오늘 밤 이용은 현장에서 확인"),
            )
            CampingPermission.UNKNOWN -> ArrivalCard(
                ArrivalCardKind.USAGE, "이용 정보", if (camp) "차박 가능 여부를 확인해 주세요" else "차박해도 되는지 찾지 못했어요",
                listOfNotNull(if (camp) "등록된 야영장이지만 자동차야영장은 아니에요" else "현장 안내판을 확인해 주세요", facilities).joinToString("\n"),
                source, warning = false,
                detail = ArrivalCardDetail.Checklist(
                    site.facilities,
                    if (camp) "자동차야영장이 아니라 현장 확인 필요" else "안내판에서 차박 가능 여부 확인",
                ),
            )
            CampingPermission.PROHIBITED -> ArrivalCard(
                ArrivalCardKind.USAGE, "이용 정보", "차박 금지 장소예요",
                "다른 장소로 이동해 주세요", source, warning = true,
            )
        }
    }
}

/** 주격 조사: 마지막 글자에 받침이 있으면 "이", 없으면 "가" (예: 샤워장이, 개수대가) */
internal fun subjectParticle(word: String): String {
    val last = word.lastOrNull() ?: return "이"
    if (last !in '가'..'힣') return "이"
    return if ((last - '가') % 28 != 0) "이" else "가"
}
