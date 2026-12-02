package ai.naru.app.comma

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** 쉼표 종료 "완료" → submitFeedback → Room rest_records에 피드백이 한 번만 저장되는지 (메모리 DB) */
@RunWith(AndroidJUnit4::class)
class RestFeedbackRoomInstrumentedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: RestDatabase
    private lateinit var repository: RoomRestHistoryRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, RestDatabase::class.java).build()
        repository = RoomRestHistoryRepository(database.restDao())
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun feedbackIsSavedOnceInRoom() = runBlocking {
        repository.save(RestRecord("session", 0, 60_000, 15, 60_000, EndReason.MANUAL))

        assertTrue(repository.submitFeedback("session", 4, TemperatureFeedback.COMFORTABLE, 100L))
        assertFalse(repository.submitFeedback("session", 1, TemperatureFeedback.TOO_WARM, 200L))

        val saved = repository.recent().single()
        assertEquals(4, saved.feedback)
        assertEquals(TemperatureFeedback.COMFORTABLE, saved.temperatureFeedback)
        assertEquals(100L, saved.feedbackSubmittedAt)
    }

    @Test
    fun feedbackForMissingRecordIsNotSaved() = runBlocking {
        assertFalse(repository.submitFeedback("missing", 4, TemperatureFeedback.COMFORTABLE, 100L))
    }
}
