package ai.naru.app.comma

/** The single real-session completion path, including ViewModel disposal. */
class RestSessionLifecycle(
    private val manager: RestSessionManager,
    private val history: RestHistoryStore,
    private val decorateRecord: (RestRecord) -> RestRecord = { it },
) {
    fun tick() { manager.tick()?.let(::complete) }
    fun finish() { manager.finish()?.let(::complete) }
    fun finishForDriving() { manager.finish(EndReason.DRIVING)?.let(::complete) }
    fun close() { manager.finish(EndReason.VIEWMODEL_CLEARED)?.let(::complete) }

    /**
     * 측정값(시작·끝 배터리, 실내 온도, 적용 온도 등)을 붙인 기록을 저장하고, 종료 화면이 보는 완료 기록에도 같은 값을 넣는다.
     * 예전에는 저장 기록에만 붙어 종료 화면이 "측정 정보 없음"으로 보였다.
     */
    private fun complete(record: RestRecord) {
        val decorated = decorateRecord(record)
        manager.attachCompletedDetails(decorated)
        history.enqueue(decorated)
    }
}
