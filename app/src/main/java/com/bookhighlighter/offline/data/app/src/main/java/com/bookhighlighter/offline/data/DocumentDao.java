package com.bookhighlighter.offline.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface DocumentDao {

    @Query("SELECT * FROM documents ORDER BY updatedAt DESC")
    List<DocumentEntity> getAllOrderedByUpdatedDesc();

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    DocumentEntity getById(String id);

    @Query("SELECT * FROM documents WHERE contentHash = :hash AND contentHash != '' LIMIT 1")
    DocumentEntity findByHash(String hash);

    @Query("SELECT * FROM documents WHERE name = :name AND fileSize = :fileSize LIMIT 1")
    DocumentEntity findByNameAndSize(String name, long fileSize);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(DocumentEntity entity);

    @Query("UPDATE documents SET lastPage = :lastPage, lastScrollOffsetRatio = :offsetRatio, maxPageRead = CASE WHEN :lastPage > maxPageRead THEN :lastPage ELSE maxPageRead END, readingSeconds = :readingSeconds, updatedAt = :updatedAt WHERE id = :id")
    void updateReadingProgress(String id, int lastPage, float offsetRatio, long readingSeconds, long updatedAt);

    @Query("UPDATE documents SET highlightsJson = :highlightsJson, updatedAt = :updatedAt WHERE id = :id")
    void updateHighlights(String id, String highlightsJson, long updatedAt);

    @Query("UPDATE documents SET bookmarksJson = :bookmarksJson, updatedAt = :updatedAt WHERE id = :id")
    void updateBookmarks(String id, String bookmarksJson, long updatedAt);

    @Query("UPDATE documents SET pageNotesJson = :pageNotesJson, updatedAt = :updatedAt WHERE id = :id")
    void updatePageNotes(String id, String pageNotesJson, long updatedAt);

    @Query("UPDATE documents SET cropGlobalJson = :cropGlobalJson, cropByPageJson = :cropByPageJson, updatedAt = :updatedAt WHERE id = :id")
    void updateCrops(String id, String cropGlobalJson, String cropByPageJson, long updatedAt);

    @Query("DELETE FROM documents WHERE id = :id")
    void deleteById(String id);

    @Query("DELETE FROM documents")
    void deleteAll();
}
