package ai.naru.app.camping.record;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import java.util.List;

@Dao
public interface CampingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void saveRecord(CampingRecordEntity record);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void saveRecords(List<CampingRecordEntity> records);

    /** 오래된 순 */
    @Query("SELECT * FROM camping_records ORDER BY nightStartedAt ASC")
    List<CampingRecordEntity> records();

    /** 같은 장소의 지난 기록 (최근 순) */
    @Query("SELECT * FROM camping_records WHERE siteId = :siteId ORDER BY nightStartedAt DESC")
    List<CampingRecordEntity> recordsAt(String siteId);

    /** 오래된 기록부터 지워 [keep]건만 남긴다 */
    @Query("DELETE FROM camping_records WHERE id NOT IN (SELECT id FROM camping_records ORDER BY nightStartedAt DESC LIMIT :keep)")
    int trimRecords(int keep);

    @Query("DELETE FROM camping_records")
    int clearRecords();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void saveActiveSession(ActiveCampingSessionEntity session);

    @Query("SELECT * FROM active_camping_session WHERE singletonKey = 'camping' LIMIT 1")
    ActiveCampingSessionEntity getActiveSession();

    @Query("DELETE FROM active_camping_session WHERE singletonKey = 'camping'")
    int deleteActiveSession();
}
