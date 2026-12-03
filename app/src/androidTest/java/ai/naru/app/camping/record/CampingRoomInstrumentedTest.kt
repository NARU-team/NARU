package ai.naru.app.camping.record

import ai.naru.app.camping.CampingStage
import ai.naru.app.camping.EndReason
import ai.naru.app.camping.arrival.ArrivalGrade
import ai.naru.app.camping.arrival.CampingPermission
import ai.naru.app.camping.arrival.MorningWeather
import ai.naru.app.camping.arrival.PlaceType
import ai.naru.app.camping.arrival.Sky
import ai.naru.app.camping.bedtime.BedtimeSettings
import ai.naru.app.camping.bedtime.TempFeedback
import ai.naru.app.camping.bedtime.VehicleBackup
import ai.naru.app.camping.bedtime.WakeBasis
import ai.naru.app.comma.RestDatabase
import ai.naru.app.location.LatLng
import ai.naru.app.vehicle.AmbientLight
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime

/** 차박 기록·진행 중 세션이 쉼표와 같은 RestDatabase(메모리 DB)에 저장되는지 (이슈 #103) */
@RunWith(AndroidJUnit4::class)
class CampingRoomInstrumentedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: RestDatabase
    private val noWarn: (String, Throwable) -> Unit = { _, _ -> }

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, RestDatabase::class.java).build()
    }

    @After
    fun tearDown() = database.close()

    private val start = LocalDateTime.of(2026, 12, 1, 22, 0)

    private fun record(id: String, daysAgo: Long) = SessionRecord(
        id = id,
        nightStartedAt = start.minusDays(daysAgo),
        nightEndedAt = start.minusDays(daysAgo).plusHours(8),
        siteName = "솔숲 오토캠핑장",
        placeType = PlaceType.FOREST,
        grade = ArrivalGrade.INFO,
        minTempC = 3f,
        targetTempC = 22f,
        theme = PlaceType.FOREST,
        nightStartBattery = 80,
        nightEndBattery = 70,
        endReason = EndReason.WAKE_TIME,
        predictedLowPercent = 68,
        predictedHighPercent = 72,
        feedback = TempFeedback.HOT,
        siteId = "camp-777",
        latitude = 37.51,
        longitude = 127.32,
    )

    @Test
    fun recordsRoundTripOldestFirst() = runBlocking {
        val store = RoomSessionRecordStore(database.campingDao(), warn = noWarn)
        store.append(record("new", 1))
        val all = store.append(record("old", 5))

        assertEquals(listOf("old", "new"), all.map { it.id })
        assertEquals(record("new", 1), all.last())
        assertEquals(2, database.campingDao().recordsAt("camp-777").size)

        store.clear()
        assertEquals(emptyList<SessionRecord>(), store.load())
    }

    @Test
    fun legacyJsonIsMovedOnceAndDeleted() = runBlocking {
        val file = File(context.cacheDir, "legacy_records_test.json")
        val legacy = record("legacy", 3).copy(siteId = null, latitude = null, longitude = null)
        file.writeText(SessionRecordJson.encode(listOf(legacy)))

        val store = RoomSessionRecordStore(database.campingDao(), legacyFile = file, warn = noWarn)
        assertEquals(listOf(legacy), store.load())
        assertFalse(file.exists())
        assertEquals(listOf(legacy), store.load())
    }

    @Test
    fun activeSessionRoundTripAndClear() = runBlocking {
        val store = RoomActiveCampingSessionStore(database.campingDao(), warn = noWarn)
        val session = ActiveCampingSession(
            stage = CampingStage.NIGHT,
            siteId = "camp-777",
            siteName = "솔숲 오토캠핑장",
            placeType = PlaceType.FOREST,
            permission = CampingPermission.ALLOWED,
            location = LatLng(37.51, 127.32),
            grade = ArrivalGrade.CHECK,
            minTempC = 3f,
            sunrise = LocalTime.of(7, 21),
            morningWeather = MorningWeather(4f, Sky.CLEAR, dayMaxTempC = 11f, windMs = 2f),
            settings = BedtimeSettings(23f, LocalTime.of(7, 9), WakeBasis.SUNRISE, PlaceType.FOREST, themeMinutes = 60),
            vehicleTempRange = 16f..30f,
            forecastLowPercent = 60,
            forecastHighPercent = 64,
            nightStartedAt = start,
            wakeDateTime = start.plusHours(9).plusMinutes(9),
            nightStartBattery = 78,
            soundOn = true,
            themeOn = true,
            lightOn = false,
            themeEndsAt = start.plusHours(1),
            nightEndedAt = null,
            nightEndBattery = null,
            morningReason = null,
            feedback = null,
            restoreStarted = false,
            backup = VehicleBackup(targetTempC = 21f, ambient = AmbientLight(true, 40, 0xFFFFFF), hvacPowerOn = false),
        )

        store.save(session)
        assertEquals(session, store.load())

        store.clear()
        assertNull(store.load())
    }
}
