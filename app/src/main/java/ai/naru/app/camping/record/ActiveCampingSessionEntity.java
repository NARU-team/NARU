package ai.naru.app.camping.record;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * 진행 중인 차박 세션 1건 (밤·아침, 이슈 #103). 앱이 꺼졌다 켜지면 이 값으로 이어 가고, 원래 차량 설정을 되돌린다.
 * 시각은 epoch millis, 기상 시각·일출은 "HH:mm" 문자열.
 */
@Entity(tableName = "active_camping_session")
public class ActiveCampingSessionEntity {
    @PrimaryKey @NonNull public String singletonKey = "camping";
    @NonNull public String stage = "NIGHT";
    // 장소와 판정
    @NonNull public String siteId = "";
    @NonNull public String siteName = "";
    @NonNull public String placeType = "";
    @NonNull public String permission = "UNKNOWN";
    public Double latitude;
    public Double longitude;
    public String grade;
    public Float minTempC;
    public String sunrise;
    public Float morningTempC;
    public String morningSky;
    public Float morningDayMaxC;
    public Float morningWindMs;
    // 오늘 밤 설정
    public float targetTempC;
    @NonNull public String wakeAt = "07:00";
    @NonNull public String wakeBasis = "MANUAL";
    @NonNull public String theme = "";
    public int themeMinutes;
    public Float vehicleTempMin;
    public Float vehicleTempMax;
    public Integer forecastLowPercent;
    public Integer forecastHighPercent;
    // 밤 진행 상태
    public long nightStartedAt;
    public long wakeDateTime;
    public Integer nightStartBattery;
    public boolean soundOn;
    public boolean themeOn;
    public boolean lightOn;
    public Long themeEndsAt;
    // 아침
    public Long nightEndedAt;
    public Integer nightEndBattery;
    public String morningReason;
    public String feedback;
    public boolean restoreStarted;
    // 차량 원래 설정 (VEHICLE_BACKUP)
    public Float backupTargetTempC;
    public Boolean backupHvacPowerOn;
    public Boolean backupAmbientOn;
    public Integer backupAmbientBrightness;
    public Integer backupAmbientColor;
    public long savedAt;
}
