package ai.naru.app.comma;

import ai.naru.app.camping.record.ActiveCampingSessionEntity;
import ai.naru.app.camping.record.CampingDao;
import ai.naru.app.camping.record.CampingRecordEntity;
import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * 앱 로컬 DB 하나에 모드별 테이블을 둔다: 쉼표(rest_records, active_rest_session),
 * 차박(camping_records, active_camping_session — 버전 7, 이슈 #103). 이름은 스키마 기록 경로 때문에 그대로 둔다.
 */
@Database(entities = {RestRecordEntity.class, ActiveRestSessionEntity.class, CampingRecordEntity.class, ActiveCampingSessionEntity.class}, version = 7, exportSchema = true)
public abstract class RestDatabase extends RoomDatabase {
    public abstract RestDao restDao();

    public abstract CampingDao campingDao();

    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE rest_records ADD COLUMN startBatteryPercent INTEGER DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN endBatteryPercent INTEGER DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN startIndoorCelsius REAL DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN endIndoorCelsius REAL DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN outdoorCelsius REAL DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN targetClimateCelsius REAL DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN screenBrightness REAL DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN lightingBrightness REAL DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN sound TEXT DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN feedback INTEGER DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN restoreSucceeded INTEGER DEFAULT NULL");
        }
    };

    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE rest_records ADD COLUMN temperatureFeedback TEXT DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN feedbackSubmittedAt INTEGER DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN source TEXT NOT NULL DEFAULT 'UNKNOWN'");
        }
    };

    public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS active_rest_session (singletonKey TEXT NOT NULL, sessionId TEXT NOT NULL, owner TEXT NOT NULL, phase TEXT NOT NULL, startedAtWallMillis INTEGER NOT NULL, endAtWallMillis INTEGER NOT NULL, startedAtElapsedMillis INTEGER NOT NULL, deadlineElapsedMillis INTEGER NOT NULL, savedAtWallMillis INTEGER NOT NULL, savedAtElapsedMillis INTEGER NOT NULL, selectedMinutes INTEGER NOT NULL, plannedMinutes INTEGER NOT NULL, extensionMinutes INTEGER NOT NULL, approvedBrightness REAL NOT NULL, approvedLighting REAL NOT NULL, sound TEXT NOT NULL, approvedClimateCelsius REAL DEFAULT NULL, backupHvacPower INTEGER DEFAULT NULL, backupClimateCelsius REAL DEFAULT NULL, backupAmbientOn INTEGER DEFAULT NULL, backupAmbientBrightness INTEGER DEFAULT NULL, backupAmbientColor INTEGER DEFAULT NULL, restoreState TEXT NOT NULL, source TEXT NOT NULL, alarmIssued INTEGER NOT NULL, completionRecorded INTEGER NOT NULL, PRIMARY KEY(singletonKey))");
        }
    };

    public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE rest_records ADD COLUMN hvacPowerRestore TEXT NOT NULL DEFAULT 'UNKNOWN'");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN climateTemperatureRestore TEXT NOT NULL DEFAULT 'UNKNOWN'");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN ambientLightRestore TEXT NOT NULL DEFAULT 'UNKNOWN'");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN screenBrightnessRestore TEXT NOT NULL DEFAULT 'UNKNOWN'");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN natureSoundRestore TEXT NOT NULL DEFAULT 'UNKNOWN'");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN alarmRestore TEXT NOT NULL DEFAULT 'UNKNOWN'");
        }
    };

    public static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE rest_records ADD COLUMN chargingStateAtStart TEXT NOT NULL DEFAULT 'UNKNOWN'");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN chargingStateAtEnd TEXT NOT NULL DEFAULT 'UNKNOWN'");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN chargePortConnectedDuringRest INTEGER DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN chargingDetectedDuringRest INTEGER DEFAULT NULL");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN chargingObservationComplete INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE rest_records ADD COLUMN energyDataQuality TEXT NOT NULL DEFAULT 'UNKNOWN'");
        }
    };

    public static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `camping_records` (`id` TEXT NOT NULL, `nightStartedAt` INTEGER NOT NULL, `nightEndedAt` INTEGER NOT NULL, `siteId` TEXT, `siteName` TEXT NOT NULL, `latitude` REAL, `longitude` REAL, `placeType` TEXT NOT NULL, `grade` TEXT, `minTempC` REAL, `targetTempC` REAL NOT NULL, `theme` TEXT NOT NULL, `nightStartBattery` INTEGER, `nightEndBattery` INTEGER, `endReason` TEXT NOT NULL, `predictedLowPercent` INTEGER, `predictedHighPercent` INTEGER, `feedback` TEXT, PRIMARY KEY(`id`))");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_camping_records_nightStartedAt` ON `camping_records` (`nightStartedAt`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_camping_records_siteId` ON `camping_records` (`siteId`)");
            database.execSQL("CREATE TABLE IF NOT EXISTS `active_camping_session` (`singletonKey` TEXT NOT NULL, `stage` TEXT NOT NULL, `siteId` TEXT NOT NULL, `siteName` TEXT NOT NULL, `placeType` TEXT NOT NULL, `permission` TEXT NOT NULL, `latitude` REAL, `longitude` REAL, `grade` TEXT, `minTempC` REAL, `sunrise` TEXT, `morningTempC` REAL, `morningSky` TEXT, `morningDayMaxC` REAL, `morningWindMs` REAL, `targetTempC` REAL NOT NULL, `wakeAt` TEXT NOT NULL, `wakeBasis` TEXT NOT NULL, `theme` TEXT NOT NULL, `themeMinutes` INTEGER NOT NULL, `vehicleTempMin` REAL, `vehicleTempMax` REAL, `forecastLowPercent` INTEGER, `forecastHighPercent` INTEGER, `nightStartedAt` INTEGER NOT NULL, `wakeDateTime` INTEGER NOT NULL, `nightStartBattery` INTEGER, `soundOn` INTEGER NOT NULL, `themeOn` INTEGER NOT NULL, `lightOn` INTEGER NOT NULL, `themeEndsAt` INTEGER, `nightEndedAt` INTEGER, `nightEndBattery` INTEGER, `morningReason` TEXT, `feedback` TEXT, `restoreStarted` INTEGER NOT NULL, `backupTargetTempC` REAL, `backupHvacPowerOn` INTEGER, `backupAmbientOn` INTEGER, `backupAmbientBrightness` INTEGER, `backupAmbientColor` INTEGER, `savedAt` INTEGER NOT NULL, PRIMARY KEY(`singletonKey`))");
        }
    };
}
