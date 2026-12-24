package com.bookhighlighter.offline.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "documents")
public class DocumentEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    public String name = "";

    @NonNull
    public String filePath = "";

    @NonNull
    public String type = "pdf";

    public long fileSize = 0L;

    @NonNull
    public String contentHash = "";

    public int pageCount = 0;
    public int lastPage = 1;
    public float lastScrollOffsetRatio = 0f;
    public int maxPageRead = 1;
    public long readingSeconds = 0L;

    @NonNull
    public String splitDoublePage = "off";

    @NonNull
    public String dewarpMode = "off";

    public int dewarpStrength = 35;

    @NonNull
    public String dewarpCurveDir = "auto";

    public boolean dewarpBrightenGutter = true;

    @NonNull
    public String highlightsJson = "[]";

    @NonNull
    public String bookmarksJson = "[]";

    @NonNull
    public String pageNotesJson = "{}";

    @NonNull
    public String cropGlobalJson = "";

    @NonNull
    public String cropByPageJson = "{}";

    @NonNull
    public String ocrByPageJson = "{}";

    @NonNull
    public String readingSessionsJson = "[]";

    @NonNull
    public String quoteBracketsJson = "[]";

    @NonNull
    public String returnPinJson = "";

    @NonNull
    public String prevReadMarkerJson = "";

    public long createdAt = 0L;
    public long updatedAt = 0L;

    public DocumentEntity() {
    }
}
