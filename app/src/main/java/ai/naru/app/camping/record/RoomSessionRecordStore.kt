package ai.naru.app.camping.record

import ai.naru.app.camping.EndReason
import ai.naru.app.camping.arrival.ArrivalGrade
import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.camping.bedtime.TempFeedback
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 차박 기록을 Room(쉼표 모드와 같은 RestDatabase의 camping_records)에 둔다 (이슈 #103).
 * 처음 읽을 때 예전 JSON 파일([legacyFile])이 있으면 한 번 옮기고 파일을 지운다.
 * 실패해도 세션은 계속하므로 예외를 밖으로 던지지 않는다.
 */
class RoomSessionRecordStore(
    private val dao: CampingDao,
    private val legacyFile: File? = null,
    private val warn: (String, Throwable) -> Unit = { message, e -> Log.w(TAG, message, e) },
) : SessionRecordStore {

    private val mutex = Mutex()
    private var migrated = false

    override suspend fun load(): List<SessionRecord> = mutex.withLock { io { migrateLegacy(); read() } }

    override suspend fun append(record: SessionRecord): List<SessionRecord> = mutex.withLock {
        io {
            migrateLegacy()
            try {
                dao.saveRecord(record.toEntity())
                dao.trimRecords(MAX_RECORDS)
            } catch (e: Exception) {
                warn("기록을 저장하지 못함", e)
            }
            read()
        }
    }

    override suspend fun clear() {
        mutex.withLock {
            io {
                migrateLegacy()
                try {
                    dao.clearRecords()
                } catch (e: Exception) {
                    warn("기록을 지우지 못함", e)
                }
            }
        }
    }

    private fun read(): List<SessionRecord> = try {
        dao.records().mapNotNull { it.toRecordOrNull() }
    } catch (e: Exception) {
        warn("기록을 읽지 못함", e)
        emptyList()
    }

    /** 예전 JSON 기록을 Room에 넣는다. 넣는 데 실패하면 파일을 지우지 않고 다음 실행에 다시 시도한다 */
    private fun migrateLegacy() {
        if (migrated) return
        migrated = true
        val file = legacyFile ?: return
        if (!file.exists()) return
        try {
            val records = SessionRecordJson.decode(file.readText())
            dao.saveRecords(records.map { it.toEntity() })
            file.delete()
        } catch (e: Exception) {
            warn("예전 기록 파일을 옮기지 못함", e)
        }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private companion object {
        const val TAG = "RoomSessionRecordStore"

        /** 오래된 기록부터 지운다 (파일 저장소와 같은 값) */
        const val MAX_RECORDS = 100
    }
}

internal fun LocalDateTime.toEpochMillis(): Long = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

internal fun Long.toLocalDateTime(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(this), ZoneId.systemDefault())

internal fun SessionRecord.toEntity() = CampingRecordEntity().also {
    it.id = id
    it.nightStartedAt = nightStartedAt.toEpochMillis()
    it.nightEndedAt = nightEndedAt.toEpochMillis()
    it.siteId = siteId
    it.siteName = siteName
    it.latitude = latitude
    it.longitude = longitude
    it.placeType = placeType.name
    it.grade = grade?.name
    it.minTempC = minTempC
    it.targetTempC = targetTempC
    it.theme = theme.name
    it.nightStartBattery = nightStartBattery
    it.nightEndBattery = nightEndBattery
    it.endReason = endReason.name
    it.predictedLowPercent = predictedLowPercent
    it.predictedHighPercent = predictedHighPercent
    it.feedback = feedback?.name
}

/** 모르는 이름(enum)이 들어 있는 행은 건너뛴다 */
internal fun CampingRecordEntity.toRecordOrNull(): SessionRecord? = try {
    SessionRecord(
        id = id,
        nightStartedAt = nightStartedAt.toLocalDateTime(),
        nightEndedAt = nightEndedAt.toLocalDateTime(),
        siteName = siteName,
        placeType = PlaceType.valueOf(placeType),
        grade = grade?.let { ArrivalGrade.valueOf(it) },
        minTempC = minTempC,
        targetTempC = targetTempC,
        theme = PlaceType.valueOf(theme),
        nightStartBattery = nightStartBattery,
        nightEndBattery = nightEndBattery,
        endReason = EndReason.valueOf(endReason),
        predictedLowPercent = predictedLowPercent,
        predictedHighPercent = predictedHighPercent,
        feedback = feedback?.let { TempFeedback.valueOf(it) },
        siteId = siteId,
        latitude = latitude,
        longitude = longitude,
    )
} catch (e: IllegalArgumentException) {
    null
}
