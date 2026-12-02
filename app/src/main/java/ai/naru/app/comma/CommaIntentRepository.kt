package ai.naru.app.comma

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

enum class CommaProposalSource { GLEO, LLM_SERVER, LOCAL_RULE, UNAVAILABLE }

data class CommaIntentContext(
    val phase: RestPhase,
    val sessionId: String?,
    val selectedMinutes: Int,
    val remainingMinutes: Int?,
    val currentTempC: Float?,
    val recommendedTempC: Float?,
    val temperatureRange: ClosedFloatingPointRange<Float>?,
    val climateSupported: Boolean,
    val ambientLightSupported: Boolean,
    val sound: RestSound,
    val screenBrightnessPercent: Int,
    val recentPreferenceSummary: String?,
)

data class CommaServerIntentResult(
    val requestId: String,
    val reply: String,
    val needsClarification: Boolean,
    val changes: List<CommaProposedChange>,
)

interface CommaIntentRepository {
    val available: Boolean
    suspend fun interpret(requestId: String, utterance: String, context: CommaIntentContext): CommaServerIntentResult?
}

object DisabledCommaIntentRepository : CommaIntentRepository {
    override val available = false
    override suspend fun interpret(requestId: String, utterance: String, context: CommaIntentContext) = null
}
