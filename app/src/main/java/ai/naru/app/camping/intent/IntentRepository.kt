package ai.naru.app.camping.intent

import ai.naru.app.camping.arrival.PlaceType
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** 발화를 제안으로 바꾸는 곳. 실패하면 null. */
interface IntentRepository {
    /** 서버가 없으면 false → 화면에서 발화 해석을 숨긴다 */
    val available: Boolean

    suspend fun interpret(utterance: String, history: List<Turn>, context: IntentContext): IntentReply?
}

object DisabledIntent : IntentRepository {
    override val available = false
    override suspend fun interpret(utterance: String, history: List<Turn>, context: IntentContext): IntentReply? = null
}
