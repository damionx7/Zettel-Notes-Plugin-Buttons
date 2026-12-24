package org.eu.thedoc.zettelnotes.plugins.alarm.database;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

@Database(entities = {AlarmModel.class}, version = 6)
public abstract class AppDatabase
    extends RoomDatabase {

  public static final Migration MIGRATION_5_6 = new Migration(5, 6) {
    @Override
    public void migrate(@NonNull SupportSQLiteDatabase db) {
      db.execSQL("ALTER TABLE `AlarmModel` ADD COLUMN `displayText` TEXT");
      db.execSQL("ALTER TABLE `AlarmModel` ADD COLUMN `rawBlock` TEXT");
      db.execSQL("ALTER TABLE `AlarmModel` ADD COLUMN `eventDate` INTEGER NOT NULL DEFAULT 0");
      db.execSQL("ALTER TABLE `AlarmModel` ADD COLUMN `minuteOfDay` INTEGER NOT NULL DEFAULT -1");
      db.execSQL("ALTER TABLE `AlarmModel` ADD COLUMN `allDay` INTEGER NOT NULL DEFAULT 0");
      db.execSQL("ALTER TABLE `AlarmModel` ADD COLUMN `nextTriggerMillis` INTEGER NOT NULL DEFAULT 0");
      db.execSQL("ALTER TABLE `AlarmModel` ADD COLUMN `lineStart` INTEGER NOT NULL DEFAULT 0");
      db.execSQL("ALTER TABLE `AlarmModel` ADD COLUMN `lineEnd` INTEGER NOT NULL DEFAULT 0");

      db.execSQL("""
          UPDATE `AlarmModel`
          SET
            `displayText` = COALESCE(`text`, ''),
            `rawBlock` = COALESCE(`text`, ''),
            `nextTriggerMillis` = COALESCE(`calendar`, 0),
            `eventDate` = CASE WHEN `calendar` IS NOT NULL AND `calendar` > 0
              THEN CAST(strftime('%Y%m%d', `calendar` / 1000, 'unixepoch', 'localtime') AS INTEGER)
              ELSE 0 END,
            `minuteOfDay` = CASE WHEN `calendar` IS NOT NULL AND `calendar` > 0
              THEN CAST(strftime('%H', `calendar` / 1000, 'unixepoch', 'localtime') AS INTEGER) * 60
                 + CAST(strftime('%M', `calendar` / 1000, 'unixepoch', 'localtime') AS INTEGER)
              ELSE -1 END
          """);

      db.execSQL("CREATE INDEX IF NOT EXISTS `index_AlarmModel_fileUri` ON `AlarmModel` (`fileUri`)");
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_AlarmModel_eventDate` ON `AlarmModel` (`eventDate`)");
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_AlarmModel_nextTriggerMillis` ON `AlarmModel` (`nextTriggerMillis`)");
    }
  };

  public static final Migration[] MIGRATIONS = new Migration[]{MIGRATION_5_6};

  public abstract AlarmModelDao mAlarmModelDao();
}
