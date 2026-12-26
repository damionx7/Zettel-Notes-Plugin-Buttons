package org.eu.thedoc.zettelnotes.plugins.alarm.database;

import androidx.lifecycle.LiveData;
import androidx.paging.PagingSource;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;
import java.util.List;

@Dao
public interface AlarmModelDao {

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  long insert(AlarmModel model);

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  List<Long> insert(List<AlarmModel> models);

  @Update
  int update(AlarmModel model);

  @Delete
  int delete(AlarmModel model);

  @Delete
  void delete(List<AlarmModel> models);

  @Query("DELETE FROM AlarmModel WHERE id = :id")
  void deleteById(int id);

  @Query("DELETE FROM AlarmModel WHERE category = :category AND fileUri = :fileUri")
  void delete(String category, String fileUri);

  @Query("DELETE FROM AlarmModel WHERE category = :category AND fileUri IN (:uris)")
  void delete(String category, List<String> uris);

  @Query("UPDATE AlarmModel SET nextTriggerMillis = :nextTriggerMillis WHERE id = :id")
  void updateNextTriggerMillis(int id, long nextTriggerMillis);

  @Query("UPDATE AlarmModel SET checked = :checked WHERE id = :id")
  void setChecked(int id, boolean checked);

  @Query("SELECT * FROM AlarmModel WHERE id = :id LIMIT 1")
  AlarmModel getById(int id);

  @Query("SELECT * FROM AlarmModel ORDER BY eventDate ASC, minuteOfDay ASC, nextTriggerMillis ASC")
  LiveData<List<AlarmModel>> observeAll();

  @Query("SELECT * FROM AlarmModel ORDER BY eventDate ASC, minuteOfDay ASC, nextTriggerMillis ASC")
  List<AlarmModel> getAll();

  @Query("SELECT * FROM AlarmModel WHERE checked = 0 AND nextTriggerMillis > :afterMillis ORDER BY nextTriggerMillis ASC")
  List<AlarmModel> getFutureUnchecked(long afterMillis);

  @Transaction
  @Query("SELECT * FROM AlarmModel ORDER BY nextTriggerMillis ASC, eventDate ASC, minuteOfDay ASC")
  PagingSource<Integer, AlarmModel> get();

  @Transaction
  @Query("SELECT * FROM AlarmModel WHERE id IN (:indexes) AND nextTriggerMillis >= :after AND checked = 0")
  List<AlarmModel> get(List<Long> indexes, long after);

  @Query("SELECT * FROM AlarmModel WHERE category = :category AND fileUri = :uri")
  List<AlarmModel> get(String category, String uri);

  @Query("SELECT * FROM AlarmModel WHERE category = :category AND fileUri IN (:uris)")
  List<AlarmModel> get(String category, List<String> uris);

  @Query("SELECT DISTINCT fileUri FROM AlarmModel WHERE fileUri IS NOT NULL AND fileUri != ''")
  List<String> getAllFileUris();

  @Query("SELECT COUNT(*) FROM AlarmModel WHERE fileUri = :fileUri")
  int countByFileUri(String fileUri);
}
