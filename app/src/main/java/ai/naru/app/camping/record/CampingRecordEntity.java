package ai.naru.app.camping.record;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * 차박 한 번의 기록 (SessionRecord, 이슈 #103). 쉼표 모드와 같은 RestDatabase에 있다.
 * 시각은 기기 시간대 기준 epoch millis. 장소 id·좌표는 "같은 장소 불러오기"용으로 미리 둔다.
 */
@Entity(tableName = "camping_records", indices = {@Index("nightStartedAt"), @Index("siteId")})
public class CampingRecordEntity {
    @PrimaryKey @NonNull public String id = "";
    public long nightStartedAt;
    public long nightEndedAt;
    public String siteId;
    @NonNull public String siteName = "";
    public Double latitude;
    public Double longitude;
    @NonNull public String placeType = "";
    public String grade;
    public Float minTempC;
    public float targetTempC;
    @NonNull public String theme = "";
    public Integer nightStartBattery;
    public Integer nightEndBattery;
    @NonNull public String endReason = "";
    public Integer predictedLowPercent;
    public Integer predictedHighPercent;
    public String feedback;
}
