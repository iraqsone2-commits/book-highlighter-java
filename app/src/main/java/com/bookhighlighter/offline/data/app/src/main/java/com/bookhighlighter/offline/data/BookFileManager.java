package com.bookhighlighter.offline.data;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

public class BookFileManager {

    public static class ImportResult {
        public final DocumentEntity document;
        public final File localFile;
        public final boolean isExisting;

        public ImportResult(DocumentEntity document, File localFile, boolean isExisting) {
            this.document = document;
            this.localFile = localFile;
            this.isExisting = isExisting;
        }
    }

    public static class ImportException extends Exception {
        public ImportException(String message) {
            super(message);
        }
    }

    private final Context context;

    public BookFileManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public File getBooksDirectory() {
        File dir = new File(context.getFilesDir(), "books");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public ImportResult importFromUri(Uri uri, DocumentDao dao) throws ImportException {
        if (uri == null) {
            throw new ImportException("لم يتم استلام رابط ملف صالح");
        }

        ContentResolver resolver = context.getContentResolver();
        String displayName = resolveDisplayName(resolver, uri);
        String mimeType = resolver.getType(uri);

        File tempFile = new File(getBooksDirectory(), "tmp_" + System.currentTimeMillis() + ".bin");
        String sha256;
        long totalBytes = 0L;

        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) {
                throw new ImportException("تعذر فتح الملف من التطبيق الخارجي");
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[65536];
            try (FileOutputStream out = new FileOutputStream(tempFile)) {
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    digest.update(buffer, 0, read);
                    totalBytes += read;
                }
            }
            sha256 = toHex(digest.digest());
        } catch (IOException | SecurityException e) {
            deleteQuietly(tempFile);
            throw new ImportException("تعذر قراءة الملف — قد يكون مؤقتاً أو بدون صلاحية وصول");
        } catch (NoSuchAlgorithmException e) {
            deleteQuietly(tempFile);
            throw new ImportException("خطأ داخلي أثناء تجهيز الملف");
        }

        if (totalBytes <= 0L) {
            deleteQuietly(tempFile);
            throw new ImportException("الملف فارغ أو لم يكتمل نقله");
        }

        String lowerName = displayName.toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(".txt") || (mimeType != null && mimeType.equalsIgnoreCase("text/plain"))) {
            deleteQuietly(tempFile);
            throw new ImportException("صيغة TXT غير مدعومة — الصيغ المدعومة: PDF وEPUB وFB2 وMOBI/AZW3 وZIP");
        }

        String detectedType = detectFormat(tempFile, displayName, mimeType);
        if ("rar".equals(detectedType)) {
            deleteQuietly(tempFile);
            throw new ImportException("أرشيف RAR غير مدعوم حالياً — استخرج الكتاب أو استخدم أرشيف ZIP");
        }
        if ("unsupported".equals(detectedType)) {
            deleteQuietly(tempFile);
            throw new ImportException("صيغة «" + displayName + "» غير مدعومة — الصيغ المدعومة: PDF وEPUB وFB2 وMOBI/AZW3 وZIP");
        }

        String docId = "doc_" + sha256.substring(0, 16);
        DocumentEntity existing = dao.findByHash(sha256);
        if (existing == null) {
            existing = dao.getById(docId);
        }

        File targetFile = new File(getBooksDirectory(), docId + "." + detectedType);
        if (existing != null) {
            File oldFile = new File(existing.filePath);
            if (oldFile.exists() && oldFile.length() > 0L) {
                deleteQuietly(tempFile);
                existing.updatedAt = System.currentTimeMillis();
                dao.upsert(existing);
                return new ImportResult(existing, oldFile, true);
            }
        }

        if (targetFile.exists()) {
            targetFile.delete();
        }
        if (!tempFile.renameTo(targetFile)) {
            try (FileInputStream in = new FileInputStream(tempFile);
                 FileOutputStream out = new FileOutputStream(targetFile)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                }
            } catch (IOException e) {
                deleteQuietly(tempFile);
                throw new ImportException("تعذر حفظ نسخة من الكتاب داخل التطبيق");
            }
            deleteQuietly(tempFile);
        }

        long now = System.currentTimeMillis();
        DocumentEntity entity = existing != null ? existing : new DocumentEntity();
        entity.id = existing != null ? existing.id : docId;
        entity.name = displayName;
        entity.filePath = targetFile.getAbsolutePath();
        entity.type = detectedType;
        entity.fileSize = totalBytes;
        entity.contentHash = sha256;
        if (entity.createdAt == 0L) {
            entity.createdAt = now;
        }
        entity.updatedAt = now;
        dao.upsert(entity);

        return new ImportResult(entity, targetFile, existing != null);
    }

    public void deleteBookFile(DocumentEntity entity) {
        if (entity == null || entity.filePath.isEmpty()) {
            return;
        }
        File file = new File(entity.filePath);
        deleteQuietly(file);
    }

    public void deleteAllBookFiles() {
        File dir = getBooksDirectory();
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            deleteQuietly(f);
        }
    }

    private String resolveDisplayName(ContentResolver resolver, Uri uri) {
        String name = null;
        if (ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) {
                        name = cursor.getString(idx);
                    }
                }
            } catch (Exception ignored) {
                name = null;
            }
        }
        if (name == null || name.trim().isEmpty()) {
            String segment = uri.getLastPathSegment();
            if (segment != null && !segment.trim().isEmpty()) {
                int slash = segment.lastIndexOf('/');
                name = slash >= 0 ? segment.substring(slash + 1) : segment;
            }
        }
        if (name == null || name.trim().isEmpty()) {
            name = "book_" + System.currentTimeMillis() + ".pdf";
        }
        return name.trim();
    }

    private String detectFormat(File file, String displayName, String mimeType) {
        byte[] header = new byte[128];
        int bytesRead = 0;
        try (FileInputStream in = new FileInputStream(file)) {
            bytesRead = in.read(header);
        } catch (IOException ignored) {
            bytesRead = 0;
        }

        String lowerName = displayName.toLowerCase(Locale.ROOT);
        String lowerMime = mimeType == null ? "" : mimeType.toLowerCase(Locale.ROOT);

        if (bytesRead >= 5) {
            String start = new String(header, 0, Math.min(bytesRead, 32), StandardCharsets.US_ASCII);
            if (start.contains("%PDF-")) {
                return "pdf";
            }
            if (start.startsWith("Rar!")) {
                return "rar";
            }
            if (header[0] == 0x50 && header[1] == 0x4B && header[2] == 0x03 && header[3] == 0x04) {
                if (lowerName.endsWith(".epub") || lowerMime.contains("epub")) {
                    return "epub";
                }
                if (lowerName.endsWith(".fb2.zip")) {
                    return "fb2";
                }
                return "zip";
            }
        }

        if (bytesRead >= 68) {
            String mobiMagic = new String(header, 60, 8, StandardCharsets.US_ASCII);
            if ("BOOKMOBI".equals(mobiMagic) || "TEXtREAd".equals(mobiMagic)) {
                return "mobi";
            }
        }

        if (bytesRead > 10) {
            String sample = new String(header, 0, bytesRead, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            if (sample.contains("<fictionbook")) {
                return "fb2";
            }
        }

        if (lowerName.endsWith(".pdf") || lowerMime.contains("pdf")) {
            return "pdf";
        }
        if (lowerName.endsWith(".epub") || lowerMime.contains("epub")) {
            return "epub";
        }
        if (lowerName.endsWith(".fb2")) {
            return "fb2";
        }
        if (lowerName.endsWith(".mobi") || lowerName.endsWith(".azw3") || lowerName.endsWith(".azw") || lowerName.endsWith(".prc")) {
            return "mobi";
        }
        if (lowerName.endsWith(".zip") || lowerMime.contains("zip")) {
            return "zip";
        }
        if (lowerName.endsWith(".rar") || lowerMime.contains("rar")) {
            return "rar";
        }
        return "unsupported";
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        }
        return sb.toString();
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            file.delete();
        }
    }
}
