package ai.naru.app.navi

import ai.pleos.playground.navi.constants.RouteOption
import ai.pleos.playground.navi.data.RouteInfo
import ai.pleos.playground.navi.helper.NaviHelper
import android.content.Context
import android.util.Log

/** 목적지를 차량 내비에 넘긴다 (이슈 #72 [N번으로 안내받기]) */
interface RouteLauncher {
    fun route(destination: RouteDestination)
}

data class RouteDestination(val id: String, val name: String, val lat: Double, val lon: Double, val address: String?)

object NoRouteLauncher : RouteLauncher {
    override fun route(destination: RouteDestination) = Unit
}

/**
 * Pleos NaviHelper(3.0.5, 신청 불필요). requestRoute → 내비가 경로 3개를 보여 준 뒤 자동 안내 (2026-11-25 실험).
 * 첫 요청 때 연결하고, 연결이 끝나면 그 요청을 보낸다.
 */
class PleosRouteLauncher(private val context: Context) : RouteLauncher {
    private var navi: NaviHelper? = null
    private var connected = false
    private var pending: RouteDestination? = null

    override fun route(destination: RouteDestination) {
        val helper = navi
        if (helper != null && connected) {
            send(helper, destination)
            return
        }
        pending = destination
        if (helper != null) return // 연결 중
        val created = runCatching { NaviHelper(context.applicationContext) }.getOrElse {
            Log.w(TAG, "NaviHelper 생성 실패", it)
            return
        }
        navi = created
        created.initialize(
            {
                connected = true
                pending?.let { send(created, it) }
                pending = null
            },
            {
                Log.w(TAG, "NaviHelper 연결 실패 $it")
                navi = null
            },
        )
    }

    private fun send(helper: NaviHelper, d: RouteDestination) {
        runCatching {
            helper.requestRoute(
                RouteInfo(
                    latitude = d.lat,
                    longitude = d.lon,
                    displayLatitude = null,
                    displayLongitude = null,
                    poiName = d.name,
                    poiId = d.id,
                    address = d.address ?: d.name,
                    poiSubId = "0",
                    routeOption = RouteOption.RECOMMENDED,
                ),
            )
        }.onFailure { Log.w(TAG, "requestRoute 실패", it) }
    }

    private companion object {
        const val TAG = "PleosRouteLauncher"
    }
}
