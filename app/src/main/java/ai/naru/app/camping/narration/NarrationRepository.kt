package ai.naru.app.camping.narration

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 멘트를 만드는 곳. 실패하면 null을 돌려주고, 호출하는 쪽이 준비된 문장을 쓴다. */
interface NarrationRepository {
    suspend fun narrate(moment: NarrationMoment, facts: Map<String, Any>): String?
}

/** 서버가 없는 개발 환경: 항상 준비된 문장을 쓴다. */
object TemplateOnlyNarration : NarrationRepository {
    override suspend fun narrate(moment: NarrationMoment, facts: Map<String, Any>): String? = null
}
