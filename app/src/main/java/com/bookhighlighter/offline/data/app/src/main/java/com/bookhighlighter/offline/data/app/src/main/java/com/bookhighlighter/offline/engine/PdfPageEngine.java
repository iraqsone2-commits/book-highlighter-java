package com.bookhighlighter.offline.engine;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PdfPageEngine {

    public static class PdfOpenException extends Exception {
        public PdfOpenException(String message) {
            super(message);
        }
    }

    public interface RenderCallback {
        void onRendered(int pageIndex, Bitmap bitmap);
        void onError(int pageIndex, String message);
    }

    private static final float[] SCALE_RETRY_LADDER = new float[]{1.0f, 0.78f, 0.6f, 0.45f};

    private final Object rendererLock = new Object();
    private final ExecutorService renderExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LruCache<Integer, Bitmap> pageCache;

    private ParcelFileDescriptor fileDescriptor;
    private PdfRenderer pdfRenderer;
    private int pageCount = 0;
    private int generation = 0;

    public PdfPageEngine() {
        int maxMemoryKb = (int) (Runtime.getRuntime().maxMemory() / 1024L);
        int cacheSizeKb = Math.max(8192, Math.min(49152, maxMemoryKb / 5));
        this.pageCache = new LruCache<Integer, Bitmap>(cacheSizeKb) {
            @Override
            protected int sizeOf(Integer key, Bitmap bitmap) {
                return bitmap.getByteCount() / 1024;
            }
        };
    }

    public int open(File pdfFile) throws PdfOpenException {
        if (pdfFile == null || !pdfFile.exists() || pdfFile.length() == 0L) {
            throw new PdfOpenException("ملف PDF غير موجود أو فارغ");
        }
        closeDocumentOnly();
        synchronized (rendererLock) {
            try {
                fileDescriptor = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
                pdfRenderer = new PdfRenderer(fileDescriptor);
                pageCount = pdfRenderer.getPageCount();
                if (pageCount <= 0) {
                    throw new PdfOpenException("ملف PDF لا يحتوي على صفحات قابلة للعرض");
                }
                generation++;
                return pageCount;
            } catch (SecurityException e) {
                closeDocumentOnly();
                throw new PdfOpenException("هذا الكتاب محمي بكلمة مرور ولا يمكن فتحه مباشرة");
            } catch (IOException | RuntimeException e) {
                closeDocumentOnly();
                throw new PdfOpenException("ملف PDF تالف أو غير مدعوم");
            }
        }
    }

    public int getPageCount() {
        synchronized (rendererLock) {
            return pageCount;
        }
    }

    public Bitmap getCachedPage(int pageIndex) {
        Bitmap bmp = pageCache.get(pageIndex);
        if (bmp != null && !bmp.isRecycled()) {
            return bmp;
        }
        return null;
    }

    public float getPageAspectRatio(int pageIndex) {
        synchronized (rendererLock) {
            if (pdfRenderer == null || pageIndex < 0 || pageIndex >= pageCount) {
                return 1.414f;
            }
            PdfRenderer.Page page = null;
            try {
                page = pdfRenderer.openPage(pageIndex);
                float w = Math.max(1f, page.getWidth());
                float h = Math.max(1f, page.getHeight());
                return h / w;
            } catch (Exception e) {
                return 1.414f;
            } finally {
                if (page != null) {
                    try {
                        page.close();
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }

    public void renderPageAsync(final int pageIndex, final int requestedWidthPx, final RenderCallback callback) {
        Bitmap cached = getCachedPage(pageIndex);
        if (cached != null) {
            callback.onRendered(pageIndex, cached);
            return;
        }

        final int requestGen;
        synchronized (rendererLock) {
            if (pdfRenderer == null || pageIndex < 0 || pageIndex >= pageCount) {
                mainHandler.post(() -> callback.onError(pageIndex, "الصفحة غير متوفرة"));
                return;
            }
            requestGen = generation;
        }

        renderExecutor.execute(() -> {
            Bitmap rendered = null;
            String errorMsg = null;

            synchronized (rendererLock) {
                if (pdfRenderer == null || requestGen != generation) {
                    return;
                }
                Bitmap existing = getCachedPage(pageIndex);
                if (existing != null) {
                    rendered = existing;
                } else {
                    PdfRenderer.Page page = null;
                    try {
                        page = pdfRenderer.openPage(pageIndex);
                        int pageW = Math.max(1, page.getWidth());
                        int pageH = Math.max(1, page.getHeight());
                        float baseWidth = Math.max(360, Math.min(2048, requestedWidthPx));

                        for (float factor : SCALE_RETRY_LADDER) {
                            int targetW = Math.max(240, Math.round(baseWidth * factor));
                            int targetH = Math.max(240, Math.round(targetW * ((float) pageH / (float) pageW)));
                            Bitmap candidate = null;
                            try {
                                candidate = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
                                candidate.eraseColor(Color.WHITE);
                                page.render(candidate, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                                rendered = candidate;
                                break;
                            } catch (OutOfMemoryError oom) {
                                if (candidate != null && !candidate.isRecycled()) {
                                    candidate.recycle();
                                }
                                pageCache.trimToSize(Math.max(0, pageCache.size() / 2));
                            }
                        }

                        if (rendered != null) {
                            pageCache.put(pageIndex, rendered);
                        } else {
                            errorMsg = "الذاكرة غير كافية لرسم الصفحة " + (pageIndex + 1);
                        }
                    } catch (SecurityException e) {
                        errorMsg = "الصفحة " + (pageIndex + 1) + " محمية بكلمة مرور";
                    } catch (Exception e) {
                        errorMsg = "تعذر رسم الصفحة " + (pageIndex + 1);
                    } finally {
                        if (page != null) {
                            try {
                                page.close();
                            } catch (Exception ignored) {
                            }
                        }
                    }
                }
            }

            final Bitmap finalBitmap = rendered;
            final String finalError = errorMsg;
            mainHandler.post(() -> {
                if (requestGen != generation) {
                    return;
                }
                if (finalBitmap != null && !finalBitmap.isRecycled()) {
                    callback.onRendered(pageIndex, finalBitmap);
                } else {
                    callback.onError(pageIndex, finalError != null ? finalError : "تعذر رسم الصفحة");
                }
            });
        });
    }

    public void clearCache() {
        pageCache.evictAll();
    }

    public void closeDocumentOnly() {
        synchronized (rendererLock) {
            generation++;
            pageCache.evictAll();
            pageCount = 0;
            if (pdfRenderer != null) {
                try {
                    pdfRenderer.close();
                } catch (Exception ignored) {
                }
                pdfRenderer = null;
            }
            if (fileDescriptor != null) {
                try {
                    fileDescriptor.close();
                } catch (Exception ignored) {
                }
                fileDescriptor = null;
            }
        }
    }

    public void shutdown() {
        closeDocumentOnly();
        renderExecutor.shutdownNow();
    }
}
