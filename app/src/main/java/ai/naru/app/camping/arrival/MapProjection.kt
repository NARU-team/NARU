package ai.naru.app.camping.arrival

import ai.naru.app.location.LatLng
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/**
 * 웹 메르카토르 투영 (이슈 #72 후속). 정적 지도를 [center]·[level]로 받으면
 * 좌표 → 지도 이미지 안 위치(이미지 w·h 단위)를 계산해 마커·점선·원을 직접 그릴 수 있다.
 * 레벨 L에서 세계 전체 폭 = 256 × 2^L (scale=1 기준, scale=2는 같은 범위를 두 배 픽셀로)
 */
object MapProjection {
    private const val TILE = 256.0

    /** 지도 아래쪽 여백까지 포함해 후보가 다 들어오는 레벨을 찾을 때의 범위 */
    const val MIN_LEVEL = 8
    const val MAX_LEVEL = 15

    private fun worldSize(level: Int) = TILE * 2.0.pow(level)

    private fun worldX(lon: Double, level: Int) = (lon + 180.0) / 360.0 * worldSize(level)

    private fun worldY(lat: Double, level: Int): Double {
        val r = Math.toRadians(lat)
        return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * worldSize(level)
    }

    /** 중심에서 [point]까지의 이미지 단위 거리 (오른쪽·아래가 +) */
    fun offset(center: LatLng, point: LatLng, level: Int): Pair<Double, Double> =
        (worldX(point.lon, level) - worldX(center.lon, level)) to (worldY(point.lat, level) - worldY(center.lat, level))

    /** 이미지 한 단위가 몇 m인지 (원의 반경 계산용) */
    fun metersPerUnit(lat: Double, level: Int): Double =
        2 * PI * 6_378_137.0 * cos(Math.toRadians(lat)) / worldSize(level)

    /** 모든 점이 가장자리 [margin] 안쪽에 들어오는 가장 큰(가장 확대된) 레벨 */
    fun fitLevel(center: LatLng, points: List<LatLng>, width: Int, height: Int, margin: Int): Int {
        for (level in MAX_LEVEL downTo MIN_LEVEL) {
            val fits = points.all { p ->
                val (dx, dy) = offset(center, p, level)
                abs(dx) <= width / 2.0 - margin && abs(dy) <= height / 2.0 - margin
            }
            if (fits) return level
        }
        return MIN_LEVEL
    }
}
