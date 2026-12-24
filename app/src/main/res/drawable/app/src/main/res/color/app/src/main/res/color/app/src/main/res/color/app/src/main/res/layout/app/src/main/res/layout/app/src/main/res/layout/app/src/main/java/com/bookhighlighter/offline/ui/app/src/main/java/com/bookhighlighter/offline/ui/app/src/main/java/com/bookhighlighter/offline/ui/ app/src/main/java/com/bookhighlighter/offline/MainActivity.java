package com.bookhighlighter.offline;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.ColorMatrixColorFilter;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bookhighlighter.offline.data.AppDatabase;
import com.bookhighlighter.offline.data.BookFileManager;
import com.bookhighlighter.offline.data.DocumentDao;
import com.bookhighlighter.offline.data.DocumentEntity;
import com.bookhighlighter.offline.data.SettingsStore;
import com.bookhighlighter.offline.engine.PdfPageEngine;
import com.bookhighlighter.offline.ui.PageColorFilterHelper;
import com.bookhighlighter.offline.ui.PdfPageAdapter;
import com.bookhighlighter.offline.ui.RecentBooksAdapter;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private final Gson gson = new Gson();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private AppDatabase database;
    private DocumentDao documentDao;
    private SettingsStore settings;
    private BookFileManager fileManager;
    private PdfPageEngine pdfEngine;

    private PdfPageAdapter pageAdapter;
    private RecentBooksAdapter homeRecentAdapter;
    private RecentBooksAdapter popoverRecentAdapter;
    private LinearLayoutManager pagesLayoutManager;

    private DocumentEntity currentDoc;
    private List<DocumentEntity> allDocs = new ArrayList<>();
    private final Map<String, String> currentPageNotes = new HashMap<>();
    private final List<Map<String, Object>> currentBookmarks = new ArrayList<>();

    private int currentPage = 1;
    private float currentScrollOffsetRatio = 0f;
    private long activeReadingSeconds = 0L;
    private boolean focusMode = false;
    private boolean confirmClearHistory = false;
    private String openPopover = "none";
    private boolean progressFrameQueued = false;
    private long lastProgressDbSaveMs = 0L;

    private View headerContainer;
    private View headerBrand;
    private View headerSpacer;
    private View docInfoRow;
    private View progressTrack;
    private View progressFill;
    private View bottomNavDock;
    private View popoverScrim;
    private View loadingOverlay;
    private TextView tvToast;
    private TextView btnExitFocus;

    private ImageButton btnBooksMenu;
    private ImageButton btnBookmark;
    private ImageButton btnWakeLock;
    private ImageButton btnFocusMode;
    private ImageButton btnReadingMenu;
    private ImageButton btnAppearanceMenu;

    private TextView tvDocTitle;
    private TextView tvPageCounter;
    private TextView tvReadingTime;
    private TextView tvRecentHeader;
    private TextView tvPopoverBooksTitle;
    private TextView btnClearHistory;
    private TextView tvPopoverEmpty;
    private EditText etBooksSearch;

    private RecyclerView rvPages;
    private RecyclerView rvRecentBooks;
    private RecyclerView rvPopoverBooks;
    private NestedScrollView emptyStateView;

    private LinearLayout popoverBooks;
    private ScrollView popoverAppearance;
    private LinearLayout popoverReading;

    private Switch swDarkMode;
    private Switch swNightInvert;
    private Switch swEnhanceInk;
    private SeekBar sbContrast;
    private SeekBar sbWarmth;
    private TextView tvContrastLabel;
    private TextView tvWarmthLabel;
    private TextView btnToneAuto, btnToneWhite, btnToneCream, btnToneAged, btnToneGray;

    private final Runnable hideToastRunnable = () -> {
        if (tvToast != null) {
            tvToast.setVisibility(View.GONE);
        }
    };

    private final Runnable readingTimerRunnable = new Runnable() {
        @Override
        public void run() {
            if (currentDoc != null && !isFinishing()) {
                activeReadingSeconds++;
                tvReadingTime.setText(RecentBooksAdapter.formatDuration(activeReadingSeconds));
                long now = System.currentTimeMillis();
                if (now - lastProgressDbSaveMs >= 5000L) {
                    saveProgressAsync(false);
                }
                mainHandler.postDelayed(this, 1000L);
            }
        }
    };

    private final ActivityResultLauncher<String[]> openFileLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    try {
                        getContentResolver().takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                        );
                    } catch (SecurityException ignored) {
                    }
                    importAndOpenUri(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        database = AppDatabase.getInstance(this);
        documentDao = database.documentDao();
        settings = new SettingsStore(this);
        fileManager = new BookFileManager(this);
        pdfEngine = new PdfPageEngine();

        bindViews();
        setupAdapters();
        setupListeners();
        applyWakeLockFlag();
        syncAppearanceControls();
        refreshSavedBooks(null);

        if (!handleIncomingIntent(getIntent())) {
            String lastId = settings.getLastOpenedDocId();
            if (lastId != null && !lastId.isEmpty()) {
                AppDatabase.IO_EXECUTOR.execute(() -> {
                    DocumentEntity lastDoc = documentDao.getById(lastId);
                    if (lastDoc != null) {
                        mainHandler.post(() -> openDocumentEntity(lastDoc, true));
                    }
                });
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    @Override
    protected void onPause() {
        super.onPause();
        mainHandler.removeCallbacks(readingTimerRunnable);
        if (currentDoc != null) {
            saveProgressAsync(true);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (currentDoc != null) {
            mainHandler.removeCallbacks(readingTimerRunnable);
            mainHandler.postDelayed(readingTimerRunnable, 1000L);
        }
        applyWakeLockFlag();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacksAndMessages(null);
        pdfEngine.shutdown();
    }

    private void bindViews() {
        headerContainer = findViewById(R.id.headerContainer);
        headerBrand = findViewById(R.id.headerBrand);
        headerSpacer = findViewById(R.id.headerSpacer);
        docInfoRow = findViewById(R.id.docInfoRow);
        progressTrack = findViewById(R.id.progressTrack);
        progressFill = findViewById(R.id.progressFill);
        bottomNavDock = findViewById(R.id.bottomNavDock);
        popoverScrim = findViewById(R.id.popoverScrim);
        loadingOverlay = findViewById(R.id.loadingOverlay);
        tvToast = findViewById(R.id.tvToast);
        btnExitFocus = findViewById(R.id.btnExitFocus);

        btnBooksMenu = findViewById(R.id.btnBooksMenu);
        btnBookmark = findViewById(R.id.btnBookmark);
        btnWakeLock = findViewById(R.id.btnWakeLock);
        btnFocusMode = findViewById(R.id.btnFocusMode);
        btnReadingMenu = findViewById(R.id.btnReadingMenu);
        btnAppearanceMenu = findViewById(R.id.btnAppearanceMenu);

        tvDocTitle = findViewById(R.id.tvDocTitle);
        tvPageCounter = findViewById(R.id.tvPageCounter);
        tvReadingTime = findViewById(R.id.tvReadingTime);
        tvRecentHeader = findViewById(R.id.tvRecentHeader);
        tvPopoverBooksTitle = findViewById(R.id.tvPopoverBooksTitle);
        btnClearHistory = findViewById(R.id.btnClearHistory);
        tvPopoverEmpty = findViewById(R.id.tvPopoverEmpty);
        etBooksSearch = findViewById(R.id.etBooksSearch);

        rvPages = findViewById(R.id.rvPages);
        rvRecentBooks = findViewById(R.id.rvRecentBooks);
        rvPopoverBooks = findViewById(R.id.rvPopoverBooks);
        emptyStateView = findViewById(R.id.emptyStateView);

        popoverBooks = findViewById(R.id.popoverBooks);
        popoverAppearance = findViewById(R.id.popoverAppearance);
        popoverReading = findViewById(R.id.popoverReading);

        swDarkMode = findViewById(R.id.swDarkMode);
        swNightInvert = findViewById(R.id.swNightInvert);
        swEnhanceInk = findViewById(R.id.swEnhanceInk);
        sbContrast = findViewById(R.id.sbContrast);
        sbWarmth = findViewById(R.id.sbWarmth);
        tvContrastLabel = findViewById(R.id.tvContrastLabel);
        tvWarmthLabel = findViewById(R.id.tvWarmthLabel);
        btnToneAuto = findViewById(R.id.btnToneAuto);
        btnToneWhite = findViewById(R.id.btnToneWhite);
        btnToneCream = findViewById(R.id.btnToneCream);
        btnToneAged = findViewById(R.id.btnToneAged);
        btnToneGray = findViewById(R.id.btnToneGray);
    }

    private void setupAdapters() {
        pagesLayoutManager = new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false);
        rvPages.setLayoutManager(pagesLayoutManager);
        rvPages.setItemAnimator(null);
        pageAdapter = new PdfPageAdapter(pdfEngine, this::showPageNoteDialog);
        rvPages.setAdapter(pageAdapter);

        RecentBooksAdapter.Listener bookListener = new RecentBooksAdapter.Listener() {
            @Override
            public void onBookClicked(DocumentEntity book) {
                closePopovers();
                openDocumentEntity(book, false);
            }

            @Override
            public void onDeleteClicked(DocumentEntity book) {
                confirmDeleteBook(book);
            }
        };

        homeRecentAdapter = new RecentBooksAdapter(bookListener);
        rvRecentBooks.setLayoutManager(new LinearLayoutManager(this));
        rvRecentBooks.setAdapter(homeRecentAdapter);

        popoverRecentAdapter = new RecentBooksAdapter(bookListener);
        rvPopoverBooks.setLayoutManager(new LinearLayoutManager(this));
        rvPopoverBooks.setAdapter(popoverRecentAdapter);
    }

    private void setupListeners() {
        View.OnClickListener openPicker = v -> {
            closePopovers();
            openFileLauncher.launch(new String[]{
                    "application/pdf",
                    "application/epub+zip",
                    "application/x-fictionbook+xml",
                    "application/x-mobipocket-ebook",
                    "application/zip",
                    "application/x-zip-compressed",
                    "application/octet-stream"
            });
        };
        findViewById(R.id.btnOpen).setOnClickListener(openPicker);
        findViewById(R.id.btnHeroOpen).setOnClickListener(openPicker);

        btnBooksMenu.setOnClickListener(v -> {
            confirmClearHistory = false;
            btnClearHistory.setText(R.string.clear_history);
            btnClearHistory.setBackgroundResource(R.drawable.bg_btn_danger);
            btnClearHistory.setTextColor(getColor(R.color.danger_fg));
            togglePopover("books");
        });

        btnAppearanceMenu.setOnClickListener(v -> togglePopover("appearance"));
        btnReadingMenu.setOnClickListener(v -> togglePopover("reading"));
        popoverScrim.setOnClickListener(v -> closePopovers());

        btnBookmark.setOnClickListener(v -> toggleCurrentPageBookmark());

        btnWakeLock.setOnClickListener(v -> {
            boolean next = !settings.isKeepScreenAwake();
            settings.setKeepScreenAwake(next);
            applyWakeLockFlag();
            showToast(next ? "تم تفعيل منع انطفاء الشاشة أثناء القراءة" : "تم إيقاف منع انطفاء الشاشة");
        });

        btnFocusMode.setOnClickListener(v -> setFocusMode(true));
        btnExitFocus.setOnClickListener(v -> setFocusMode(false));

        btnClearHistory.setOnClickListener(v -> {
            if (!confirmClearHistory) {
                confirmClearHistory = true;
                btnClearHistory.setText(R.string.confirm_clear);
                btnClearHistory.setBackgroundResource(R.drawable.bg_btn_confirm);
                btnClearHistory.setTextColor(getColor(R.color.active_fg));
                return;
            }
            confirmClearHistory = false;
            closePopovers();
            AppDatabase.IO_EXECUTOR.execute(() -> {
                documentDao.deleteAll();
                fileManager.deleteAllBookFiles();
                settings.setLastOpenedDocId("");
                mainHandler.post(() -> {
                    closeCurrentBook();
                    refreshSavedBooks(null);
                    showToast("تم مسح سجل الكتب بالكامل");
                });
            });
        });

        etBooksSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterPopoverBooks(s == null ? "" : s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        findViewById(R.id.btnJumpToPage).setOnClickListener(v -> {
            closePopovers();
            showJumpToPageDialog();
        });

        findViewById(R.id.btnCloseBook).setOnClickListener(v -> {
            closePopovers();
            closeCurrentBook();
        });

        rvPages.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (currentDoc == null || currentDoc.pageCount <= 0) {
                    return;
                }
                int firstPos = pagesLayoutManager.findFirstVisibleItemPosition();
                if (firstPos >= 0) {
                    View firstView = pagesLayoutManager.findViewByPosition(firstPos);
                    if (firstView != null && firstView.getHeight() > 0) {
                        float ratio = Math.max(0f, Math.min(1f, (-firstView.getTop()) / (float) firstView.getHeight()));
                        currentScrollOffsetRatio = ratio;
                    }
                    int visiblePage = Math.min(currentDoc.pageCount, firstPos + 1);
                    if (visiblePage != currentPage) {
                        currentPage = visiblePage;
                        updateHeaderCounters();
                        updateBookmarkIconState();
                    }
                    queueProgressBarUpdate();
                }
            }

            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE && currentDoc != null) {
                    saveProgressAsync(false);
                }
            }
        });

        swDarkMode.setOnCheckedChangeListener((btn, checked) -> {
            if (!btn.isPressed()) return;
            settings.setTheme(checked ? "dark" : "light");
            AppCompatDelegate.setDefaultNightMode(checked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        });

        swNightInvert.setOnCheckedChangeListener((btn, checked) -> {
            if (!btn.isPressed()) return;
            settings.setNightInvertPage(checked);
            applyColorFilter();
        });

        swEnhanceInk.setOnCheckedChangeListener((btn, checked) -> {
            if (!btn.isPressed()) return;
            settings.setEnhanceInk(checked);
            applyColorFilter();
        });

        sbContrast.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int val = 60 + progress;
                tvContrastLabel.setText("التباين (" + val + "%)");
                if (fromUser) {
                    settings.setPageContrast(val);
                    applyColorFilter();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        sbWarmth.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                tvWarmthLabel.setText("الدفء (" + progress + "%)");
                if (fromUser) {
                    settings.setPageWarmth(progress);
                    applyColorFilter();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        btnToneAuto.setOnClickListener(v -> selectPaperTone("auto"));
        btnToneWhite.setOnClickListener(v -> selectPaperTone("white"));
        btnToneCream.setOnClickListener(v -> selectPaperTone("cream"));
        btnToneAged.setOnClickListener(v -> selectPaperTone("aged"));
        btnToneGray.setOnClickListener(v -> selectPaperTone("gray"));

        findViewById(R.id.btnResetAppearance).setOnClickListener(v -> {
            settings.setEnhanceInk(false);
            settings.setPageContrast(100);
            settings.setPageWarmth(0);
            settings.setPaperTonePreset("auto");
            syncAppearanceControls();
            applyColorFilter();
            showToast("تمت إعادة ضبط إعدادات الإضاءة");
        });

        findViewById(R.id.navHighlight).setOnClickListener(v ->
                showToast("طبقة التظليل والرسم الحر جاهزة في المرحلة الثالثة"));
        findViewById(R.id.navSearch).setOnClickListener(v ->
                showToast("البحث السريع جاهز في المرحلة الثالثة"));
        findViewById(R.id.navReview).setOnClickListener(v ->
                showToast("قائمة المراجعة والعلامات جاهزة في المرحلة الثالثة"));
        findViewById(R.id.navCrop).setOnClickListener(v ->
                showToast("قص الهوامش جاهز في المرحلة الثالثة"));
        findViewById(R.id.navOcr).setOnClickListener(v ->
                showToast("OCR العربي أوفلاين جاهز في المرحلة الرابعة"));
        findViewById(R.id.navTools).setOnClickListener(v ->
                showToast("الأدوات المتقدمة جاهزة في المرحلة الرابعة"));
    }

    private boolean handleIncomingIntent(Intent intent) {
        if (intent == null) {
            return false;
        }
        String action = intent.getAction();
        Uri uri = null;
        if (Intent.ACTION_VIEW.equals(action)) {
            uri = intent.getData();
        } else if (Intent.ACTION_SEND.equals(action)) {
            uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (uri == null && intent.getClipData() != null && intent.getClipData().getItemCount() > 0) {
                uri = intent.getClipData().getItemAt(0).getUri();
            }
        }
        if (uri != null) {
            intent.setAction(Intent.ACTION_MAIN);
            importAndOpenUri(uri);
            return true;
        }
        return false;
    }

    private void importAndOpenUri(Uri uri) {
        loadingOverlay.setVisibility(View.VISIBLE);
        AppDatabase.IO_EXECUTOR.execute(() -> {
            try {
                BookFileManager.ImportResult result = fileManager.importFromUri(uri, documentDao);
                mainHandler.post(() -> {
                    loadingOverlay.setVisibility(View.GONE);
                    if (!"pdf".equals(result.document.type)) {
                        refreshSavedBooks(null);
                        showToast("تم حفظ الكتاب («" + result.document.type.toUpperCase(Locale.ROOT) + "») — عرض هذه الصيغة يُضاف في المرحلة الرابعة");
                        return;
                    }
                    openDocumentEntity(result.document, false);
                    refreshSavedBooks(null);
                });
            } catch (BookFileManager.ImportException e) {
                mainHandler.post(() -> {
                    loadingOverlay.setVisibility(View.GONE);
                    showToast(e.getMessage());
                });
            }
        });
    }

    private void openDocumentEntity(DocumentEntity doc, boolean silentRestore) {
        if (doc == null || !"pdf".equals(doc.type)) {
            if (doc != null) {
                showToast("عرض صيغة «" + doc.type.toUpperCase(Locale.ROOT) + "» يُضاف في المرحلة الرابعة");
            }
            return;
        }

        File file = new File(doc.filePath);
        if (!file.exists()) {
            showToast("ملف الكتاب غير موجود — أعد فتحه من الجهاز");
            return;
        }

        loadingOverlay.setVisibility(View.VISIBLE);
        AppDatabase.IO_EXECUTOR.execute(() -> {
            try {
                int count = pdfEngine.open(file);
                doc.pageCount = count;
                doc.lastPage = Math.max(1, Math.min(count, doc.lastPage));
                doc.updatedAt = System.currentTimeMillis();
                documentDao.upsert(doc);
                settings.setLastOpenedDocId(doc.id);

                mainHandler.post(() -> {
                    loadingOverlay.setVisibility(View.GONE);
                    currentDoc = doc;
                    currentPage = doc.lastPage;
                    currentScrollOffsetRatio = Math.max(0f, Math.min(1f, doc.lastScrollOffsetRatio));
                    activeReadingSeconds = Math.max(0L, doc.readingSeconds);

                    parseDocMetadata(doc);
                    updateUiForOpenBook(true);

                    int viewportW = rvPages.getWidth() > 0 ? rvPages.getWidth() - dp(16) : getResources().getDisplayMetrics().widthPixels - dp(16);
                    Set<Integer> notedPages = new HashSet<>();
                    for (String k : currentPageNotes.keySet()) {
                        try {
                            notedPages.add(Integer.parseInt(k));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    pageAdapter.setColorFilter(buildCurrentColorFilter());
                    pageAdapter.setDocument(count, viewportW, notedPages);

                    int targetPos = Math.max(0, currentPage - 1);
                    rvPages.post(() -> {
                        pagesLayoutManager.scrollToPositionWithOffset(targetPos, 0);
                        rvPages.post(() -> {
                            View pageView = pagesLayoutManager.findViewByPosition(targetPos);
                            if (pageView != null && currentScrollOffsetRatio > 0.01f) {
                                int offsetPx = -Math.round(pageView.getHeight() * currentScrollOffsetRatio);
                                pagesLayoutManager.scrollToPositionWithOffset(targetPos, offsetPx);
                            }
                            queueProgressBarUpdate();
                        });
                    });

                    mainHandler.removeCallbacks(readingTimerRunnable);
                    mainHandler.postDelayed(readingTimerRunnable, 1000L);

                    if (!silentRestore && currentPage > 1) {
                        showToast("تم الرجوع تلقائياً إلى الصفحة " + currentPage);
                    }
                });
            } catch (PdfPageEngine.PdfOpenException e) {
                mainHandler.post(() -> {
                    loadingOverlay.setVisibility(View.GONE);
                    showToast(e.getMessage());
                });
            }
        });
    }

    private void closeCurrentBook() {
        if (currentDoc != null) {
            saveProgressAsync(true);
        }
        mainHandler.removeCallbacks(readingTimerRunnable);
        pdfEngine.closeDocumentOnly();
        pageAdapter.clear();
        currentDoc = null;
        currentPage = 1;
        currentScrollOffsetRatio = 0f;
        currentPageNotes.clear();
        currentBookmarks.clear();
        settings.setLastOpenedDocId("");
        setFocusMode(false);
        updateUiForOpenBook(false);
        refreshSavedBooks(null);
    }

    private void updateUiForOpenBook(boolean hasBook) {
        headerBrand.setVisibility(hasBook ? View.GONE : View.VISIBLE);
        headerSpacer.setVisibility(hasBook ? View.VISIBLE : View.GONE);
        btnBookmark.setVisibility(hasBook ? View.VISIBLE : View.GONE);
        btnWakeLock.setVisibility(hasBook ? View.VISIBLE : View.GONE);
        btnFocusMode.setVisibility(hasBook ? View.VISIBLE : View.GONE);
        btnReadingMenu.setVisibility(hasBook ? View.VISIBLE : View.GONE);
        docInfoRow.setVisibility(hasBook && !focusMode ? View.VISIBLE : View.GONE);
        progressTrack.setVisibility(hasBook ? View.VISIBLE : View.GONE);
        bottomNavDock.setVisibility(hasBook && !focusMode ? View.VISIBLE : View.GONE);
        emptyStateView.setVisibility(hasBook ? View.GONE : View.VISIBLE);
        rvPages.setVisibility(hasBook ? View.VISIBLE : View.GONE);

        if (hasBook && currentDoc != null) {
            tvDocTitle.setText(currentDoc.name);
            updateHeaderCounters();
            updateBookmarkIconState();
            applyWakeLockFlag();
            queueProgressBarUpdate();
        }
    }

    private void updateHeaderCounters() {
        if (currentDoc == null || currentDoc.pageCount <= 0) {
            return;
        }
        int pct = Math.min(100, Math.round((currentPage * 100f) / currentDoc.pageCount));
        tvPageCounter.setText(String.format(Locale.ROOT, "ص %d/%d (%d%%)", currentPage, currentDoc.pageCount, pct));
        tvReadingTime.setText(RecentBooksAdapter.formatDuration(activeReadingSeconds));
    }

    private void queueProgressBarUpdate() {
        if (progressFrameQueued || currentDoc == null || currentDoc.pageCount <= 0) {
            return;
        }
        progressFrameQueued = true;
        progressFill.postOnAnimation(() -> {
            progressFrameQueued = false;
            if (currentDoc == null || currentDoc.pageCount <= 0) {
                return;
            }
            float progress = Math.max(0f, Math.min(1f, ((currentPage - 1) + currentScrollOffsetRatio) / Math.max(1f, currentDoc.pageCount)));
            int w = progressTrack.getWidth();
            if (w > 0) {
                progressFill.setPivotX(w);
                progressFill.setScaleX(progress);
            }
        });
    }

    private void setFocusMode(boolean enabled) {
        focusMode = enabled;
        headerContainer.setVisibility(enabled ? View.GONE : View.VISIBLE);
        bottomNavDock.setVisibility(!enabled && currentDoc != null ? View.VISIBLE : View.GONE);
        btnExitFocus.setVisibility(enabled ? View.VISIBLE : View.GONE);
    }

    private void togglePopover(String name) {
        if (openPopover.equals(name)) {
            closePopovers();
            return;
        }
        openPopover = name;
        popoverScrim.setVisibility(View.VISIBLE);
        popoverBooks.setVisibility("books".equals(name) ? View.VISIBLE : View.GONE);
        popoverAppearance.setVisibility("appearance".equals(name) ? View.VISIBLE : View.GONE);
        popoverReading.setVisibility("reading".equals(name) ? View.VISIBLE : View.GONE);

        btnBooksMenu.setSelected("books".equals(name));
        btnAppearanceMenu.setSelected("appearance".equals(name) || isDarkTheme());
        btnReadingMenu.setSelected("reading".equals(name));

        if ("books".equals(name)) {
            refreshSavedBooks(etBooksSearch.getText().toString());
        }
    }

    private void closePopovers() {
        openPopover = "none";
        popoverScrim.setVisibility(View.GONE);
        popoverBooks.setVisibility(View.GONE);
        popoverAppearance.setVisibility(View.GONE);
        popoverReading.setVisibility(View.GONE);
        btnBooksMenu.setSelected(false);
        btnReadingMenu.setSelected(false);
        btnAppearanceMenu.setSelected(isDarkTheme());
    }

    private void refreshSavedBooks(String filter) {
        AppDatabase.IO_EXECUTOR.execute(() -> {
            List<DocumentEntity> docs = documentDao.getAllOrderedByUpdatedDesc();
            mainHandler.post(() -> {
                allDocs = docs;
                homeRecentAdapter.setItems(docs);
                tvRecentHeader.setVisibility(docs.isEmpty() ? View.GONE : View.VISIBLE);
                tvPopoverBooksTitle.setText("الكتب المحفوظة (" + docs.size() + ")");
                btnClearHistory.setVisibility(docs.isEmpty() ? View.GONE : View.VISIBLE);
                filterPopoverBooks(filter == null ? "" : filter);
            });
        });
    }

    private void filterPopoverBooks(String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<DocumentEntity> filtered = new ArrayList<>();
        for (DocumentEntity d : allDocs) {
            if (q.isEmpty() || d.name.toLowerCase(Locale.ROOT).contains(q)) {
                filtered.add(d);
            }
        }
        popoverRecentAdapter.setItems(filtered);
        tvPopoverEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void confirmDeleteBook(DocumentEntity book) {
        new AlertDialog.Builder(this)
                .setTitle("حذف الكتاب")
                .setMessage("هل تريد حذف «" + book.name + "» من المكتبة المحفوظة؟")
                .setPositiveButton(R.string.delete, (d, w) -> AppDatabase.IO_EXECUTOR.execute(() -> {
                    documentDao.deleteById(book.id);
                    fileManager.deleteBookFile(book);
                    mainHandler.post(() -> {
                        if (currentDoc != null && currentDoc.id.equals(book.id)) {
                            closeCurrentBook();
                        }
                        refreshSavedBooks(etBooksSearch.getText().toString());
                        showToast("تم حذف الكتاب");
                    });
                }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showJumpToPageDialog() {
        if (currentDoc == null) {
            return;
        }
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("1 - " + currentDoc.pageCount);
        input.setText(String.valueOf(currentPage));
        input.setSelection(input.getText().length());

        FrameLayout wrap = new FrameLayout(this);
        int pad = dp(20);
        wrap.setPadding(pad, dp(8), pad, 0);
        wrap.addView(input);

        new AlertDialog.Builder(this)
                .setTitle(R.string.jump_to_page)
                .setView(wrap)
                .setPositiveButton("انتقال", (d, w) -> {
                    try {
                        int p = Integer.parseInt(input.getText().toString().trim());
                        p = Math.max(1, Math.min(currentDoc.pageCount, p));
                        currentPage = p;
                        currentScrollOffsetRatio = 0f;
                        pagesLayoutManager.scrollToPositionWithOffset(p - 1, 0);
                        updateHeaderCounters();
                        queueProgressBarUpdate();
                        saveProgressAsync(false);
                    } catch (NumberFormatException ignored) {
                        showToast("أدخل رقم صفحة صحيح");
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showPageNoteDialog(int pageNumber) {
        if (currentDoc == null) {
            return;
        }
        String key = String.valueOf(pageNumber);
        EditText input = new EditText(this);
        input.setHint(R.string.page_note_hint);
        input.setMinLines(3);
        input.setText(currentPageNotes.containsKey(key) ? currentPageNotes.get(key) : "");

        FrameLayout wrap = new FrameLayout(this);
        int pad = dp(20);
        wrap.setPadding(pad, dp(8), pad, 0);
        wrap.addView(input);

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.page_note_title) + " " + pageNumber)
                .setView(wrap)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String text = input.getText().toString().trim();
                    if (text.isEmpty()) {
                        currentPageNotes.remove(key);
                        pageAdapter.setPageNotePresence(pageNumber, false);
                    } else {
                        currentPageNotes.put(key, text);
                        pageAdapter.setPageNotePresence(pageNumber, true);
                    }
                    String json = gson.toJson(currentPageNotes);
                    currentDoc.pageNotesJson = json;
                    String docId = currentDoc.id;
                    AppDatabase.IO_EXECUTOR.execute(() -> documentDao.updatePageNotes(docId, json, System.currentTimeMillis()));
                    showToast(text.isEmpty() ? "تم حذف ملاحظة الصفحة" : "تم حفظ ملاحظة الصفحة " + pageNumber);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void toggleCurrentPageBookmark() {
        if (currentDoc == null) {
            return;
        }
        int existingIndex = -1;
        for (int i = 0; i < currentBookmarks.size(); i++) {
            Object p = currentBookmarks.get(i).get("page");
            if (p instanceof Number && ((Number) p).intValue() == currentPage) {
                existingIndex = i;
                break;
            }
        }
        if (existingIndex >= 0) {
            currentBookmarks.remove(existingIndex);
            showToast("تمت إزالة العلامة المرجعية من ص " + currentPage);
        } else {
            Map<String, Object> bm = new HashMap<>();
            bm.put("id", "bm_" + System.currentTimeMillis());
            bm.put("page", currentPage);
            bm.put("title", "صفحة " + currentPage);
            bm.put("createdAt", System.currentTimeMillis());
            currentBookmarks.add(bm);
            showToast("تم حفظ علامة مرجعية عند ص " + currentPage);
        }
        String json = gson.toJson(currentBookmarks);
        currentDoc.bookmarksJson = json;
        String docId = currentDoc.id;
        AppDatabase.IO_EXECUTOR.execute(() -> documentDao.updateBookmarks(docId, json, System.currentTimeMillis()));
        updateBookmarkIconState();
    }

    private void updateBookmarkIconState() {
        boolean marked = false;
        for (Map<String, Object> bm : currentBookmarks) {
            Object p = bm.get("page");
            if (p instanceof Number && ((Number) p).intValue() == currentPage) {
                marked = true;
                break;
            }
        }
        btnBookmark.setSelected(marked);
    }

    private void parseDocMetadata(DocumentEntity doc) {
        currentPageNotes.clear();
        currentBookmarks.clear();
        try {
            Type noteMapType = new TypeToken<Map<String, String>>() {}.getType();
            Map<String, String> parsedNotes = gson.fromJson(doc.pageNotesJson, noteMapType);
            if (parsedNotes != null) {
                currentPageNotes.putAll(parsedNotes);
            }
        } catch (Exception ignored) {
        }
        try {
            Type bmListType = new TypeToken<List<Map<String, Object>>>() {}.getType();
            List<Map<String, Object>> parsedBm = gson.fromJson(doc.bookmarksJson, bmListType);
            if (parsedBm != null) {
                currentBookmarks.addAll(parsedBm);
            }
        } catch (Exception ignored) {
        }
    }

    private void saveProgressAsync(boolean immediate) {
        if (currentDoc == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!immediate && now - lastProgressDbSaveMs < 1500L) {
            return;
        }
        lastProgressDbSaveMs = now;
        String docId = currentDoc.id;
        int p = currentPage;
        float r = currentScrollOffsetRatio;
        long sec = activeReadingSeconds;
        currentDoc.lastPage = p;
        currentDoc.lastScrollOffsetRatio = r;
        currentDoc.readingSeconds = sec;
        currentDoc.updatedAt = now;
        AppDatabase.IO_EXECUTOR.execute(() -> documentDao.updateReadingProgress(docId, p, r, sec, now));
    }

    private void applyWakeLockFlag() {
        boolean awake = settings.isKeepScreenAwake();
        if (awake) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        btnWakeLock.setSelected(awake);
    }

    private void selectPaperTone(String tone) {
        settings.setPaperTonePreset(tone);
        syncAppearanceControls();
        applyColorFilter();
    }

    private void syncAppearanceControls() {
        swDarkMode.setChecked(isDarkTheme());
        swNightInvert.setChecked(settings.isNightInvertPage());
        swEnhanceInk.setChecked(settings.isEnhanceInk());
        int contrast = settings.getPageContrast();
        sbContrast.setProgress(Math.max(0, Math.min(120, contrast - 60)));
        tvContrastLabel.setText("التباين (" + contrast + "%)");
        int warmth = settings.getPageWarmth();
        sbWarmth.setProgress(Math.max(0, Math.min(100, warmth)));
        tvWarmthLabel.setText("الدفء (" + warmth + "%)");

        String tone = settings.getPaperTonePreset();
        btnToneAuto.setSelected("auto".equals(tone));
        btnToneWhite.setSelected("white".equals(tone));
        btnToneCream.setSelected("cream".equals(tone));
        btnToneAged.setSelected("aged".equals(tone));
        btnToneGray.setSelected("gray".equals(tone));
        btnAppearanceMenu.setSelected("appearance".equals(openPopover) || isDarkTheme());
    }

    private ColorMatrixColorFilter buildCurrentColorFilter() {
        return PageColorFilterHelper.buildFilter(
                isDarkTheme(),
                settings.isNightInvertPage(),
                settings.isEnhanceInk(),
                settings.getPageContrast(),
                settings.getPageWarmth(),
                settings.getPaperTonePreset()
        );
    }

    private void applyColorFilter() {
        pageAdapter.setColorFilter(buildCurrentColorFilter());
    }

    private boolean isDarkTheme() {
        int nightModeFlags = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return nightModeFlags == Configuration.UI_MODE_NIGHT_YES || "dark".equals(settings.getTheme());
    }

    private void showToast(String message) {
        if (message == null || message.trim().isEmpty()) {
            return;
        }
        mainHandler.removeCallbacks(hideToastRunnable);
        tvToast.setText(message);
        tvToast.setVisibility(View.VISIBLE);
        mainHandler.postDelayed(hideToastRunnable, 2800L);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
