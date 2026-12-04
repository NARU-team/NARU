package ai.naru.app.comma

import ai.naru.app.NaruApplication
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONTokener
import java.util.UUID

/**
 * Official Gleo action entry point. It only validates and creates a proposal.
 * Vehicle and app settings are changed by RestViewModel only after explicit approval.
 */
class CommaGleoActivity : ComponentActivity() {
    private val callback by lazy { GleoCallbackSender(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        // Gleo는 "ai.naru.app.NARU_COMMA_..."처럼 패키지명을 붙여 보낸다. schema의 function 이름으로 맞춘다
        val action = intent?.action?.removePrefix("$packageName.")
        if (action !in SUPPORTED_ACTIONS) {
            finishWithFailure(action ?: "UNKNOWN", "The requested function is not supported.")
            return
        }
        val functionName = requireNotNull(action)
        if (functionName == GleoCommaContract.ACTION_GET_STATUS) {
            lifecycleScope.launch { respondWithStatus() }
            return
        }
        val raw = intent.getStringExtra(GleoCommaContract.ACTION_PARAM_EXTRA)
        if (raw != null && raw.length > GleoCommaContract.MAX_ACTION_PARAM_LENGTH) {
            finishWithFailure(functionName, "The action parameters are too large.")
            return
        }
        val parameters = parseParameters(raw)?.let(GleoCommaContract::normalize)
        if (parameters == null || !GleoCommaContract.isValidEnvelope(functionName, parameters)) {
            finishWithFailure(functionName, "The action parameters are invalid.")
            return
        }
        // Gleo는 requestId를 보내지 않는다. 내용 해시로 만들면 같은 말("20분 쉴게")을 다시 하면
        // 중복으로 거절되므로, requestId가 없으면 호출마다 새 ID를 쓴다 (에뮬레이터 로그 2026-12-04)
        val requestId = (parameters["requestId"] as? String)
            ?.takeIf { it.length in 1..100 }
            ?: (functionName + ":" + UUID.randomUUID())
        val accepted = GleoCommaActionStore.accept(
            GleoCommaAction(functionName, requestId, parameters),
        )
        callback.send(
            GleoCallback(
                functionName = functionName,
                status = if (accepted) GleoCallbackStatus.ASKING else GleoCallbackStatus.FAIL,
                message = if (accepted) {
                    // 승인은 앱 화면 버튼으로만 받는다. Gleo가 "적용해도 될까요?"라고 되묻고
                    // 음성 대답을 받으면 앱과 어긋나므로, 화면에서 누르라고만 안내하게 한다
                    GLEO_ASKING_MESSAGE
                } else {
                    "This action request was already received."
                },
            ),
        )
        if (accepted) {
            packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }?.let(::startActivity)
        }
        finish()
    }

    private suspend fun respondWithStatus() {
        // 차박 중이면 차박 상태로 답한다 (이슈 #79)
        GleoCampingStatus.snapshot?.let { camping ->
            callback.send(
                GleoCallback(
                    functionName = GleoCommaContract.ACTION_GET_STATUS,
                    status = GleoCallbackStatus.SUCCESS,
                    message = "The current car camping night status was retrieved.",
                    data = "[$camping]",
                ),
            )
            finish()
            return
        }
        val stored = RestApplicationServices.activeSession(applicationContext).load()
        val charging = (application as NaruApplication).commaChargingSource.state.value
        val data = JSONObject().apply {
            put("active", stored != null)
            put("phase", stored?.phase?.name ?: RestPhase.READY.name)
            put("chargingState", charging.state.name)
            put("chargePortConnected", charging.portConnected)
            put("chargingAvailability", charging.availability.name)
            stored?.let {
                put("remainingMillis", (it.endAtWallMillis - System.currentTimeMillis()).coerceAtLeast(0L))
            }
        }.toString()
        callback.send(
            GleoCallback(
                functionName = GleoCommaContract.ACTION_GET_STATUS,
                status = GleoCallbackStatus.SUCCESS,
                message = if (stored == null) {
                    "There is no active rest session."
                } else {
                    "The current rest session status was retrieved."
                },
                data = "[$data]",
            ),
        )
        finish()
    }

    private fun finishWithFailure(functionName: String, message: String) {
        callback.send(GleoCallback(functionName, GleoCallbackStatus.FAIL, message))
        finish()
    }

    private fun parseParameters(raw: String?): Map<String, Any?>? = runCatching {
        val first = JSONTokener(raw ?: "{}").nextValue()
        val json = when (first) {
            is JSONObject -> first
            is String -> JSONObject(first)
            else -> return null
        }
        // Gleo는 schema에 "component"(activity)를 자동으로 붙인다. 설정 값이 아니므로 뺀다
        json.keys().asSequence().filterNot { it == GLEO_COMPONENT_KEY }.associateWith { key ->
            json.opt(key).takeUnless { it === JSONObject.NULL }
        }
    }.getOrNull()

    private companion object {
        const val GLEO_COMPONENT_KEY = "component"
        const val GLEO_ASKING_MESSAGE =
            "The requested changes are now shown on the NARU screen and have not been applied yet. " +
                "Simply tell the user to check them on the NARU screen and press the approve button there. " +
                "Do not ask the user a question and do not say that anything was applied."
        val SUPPORTED_ACTIONS = setOf(
            GleoCommaContract.ACTION_PROPOSE_SETTINGS,
            GleoCommaContract.ACTION_EXTEND_REST,
            GleoCommaContract.ACTION_GET_STATUS,
        )
    }
}
