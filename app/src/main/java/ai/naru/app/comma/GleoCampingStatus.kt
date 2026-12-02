package ai.naru.app.comma

import org.json.JSONObject

/**
 * Gleo 상태 조회(NARU_COMMA_GET_STATUS)에 답할 차박 상태 (이슈 #79).
 * 차박 화면(MainActivity)이 바뀔 때마다 넣고, 차박이 아니면 null. Gleo 진입 Activity가 읽는다.
 */
object GleoCampingStatus {
    @Volatile
    var snapshot: JSONObject? = null
}
