package com.digit.aichat.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.util.Xml;

import com.digit.aichat.config.AppConfig;

import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Utility class for reading, compressing, and extracting text/base64 from user attachments.
 */
public final class AttachmentHelper {

    private AttachmentHelper() {}

    public static class AttachmentData {
        public final String fileName;
        public final String mimeType;
        public final boolean isImage;
        public final String base64Data;
        public final String extractedText;

        public AttachmentData(String fileName, String mimeType, boolean isImage, String base64Data, String extractedText) {
            this.fileName = fileName;
            this.mimeType = mimeType;
            this.isImage = isImage;
            this.base64Data = base64Data;
            this.extractedText = extractedText;
        }
    }

    public static AttachmentData processUri(Context context, Uri uri) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        String fileName = queryFileName(resolver, uri);
        String mime = resolver.getType(uri);
        String lowerName = fileName.toLowerCase(Locale.US);

        if ((mime != null && mime.startsWith("image/")) || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".png") || lowerName.endsWith(".webp")) {
            String b64 = encodeResizedImage(resolver, uri);
            return new AttachmentData(fileName, "image/jpeg", true, b64, "");
        }

        if (lowerName.endsWith(".docx") || "application/vnd.openxmlformats-officedocument.wordprocessingml.document".equals(mime)) {
            String text = extractDocxText(resolver, uri);
            return new AttachmentData(fileName, mime, false, "", truncate(text));
        }

        String text = readPlainText(resolver, uri);
        return new AttachmentData(fileName, mime != null ? mime : "text/plain", false, "", truncate(text));
    }

    private static String encodeResizedImage(ContentResolver resolver, Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream is = resolver.openInputStream(uri)) {
            BitmapFactory.decodeStream(is, null, bounds);
        }

        int sampleSize = 1;
        while (bounds.outWidth / sampleSize > AppConfig.MAX_IMAGE_DIMENSION || bounds.outHeight / sampleSize > AppConfig.MAX_IMAGE_DIMENSION) {
            sampleSize *= 2;
        }

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sampleSize;
        Bitmap bmp;
        try (InputStream is = resolver.openInputStream(uri)) {
            bmp = BitmapFactory.decodeStream(is, null, opts);
        }
        if (bmp == null) throw new IOException("تعذر قراءة الصورة المرفقة.");

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos);
        bmp.recycle();
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
    }

    private static String extractDocxText(ContentResolver resolver, Uri uri) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = resolver.openInputStream(uri);
             ZipInputStream zis = new ZipInputStream(new BufferedInputStream(is))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if ("word/document.xml".equals(entry.getName())) {
                    XmlPullParser parser = Xml.newPullParser();
                    parser.setInput(zis, "UTF-8");
                    int event = parser.getEventType();
                    while (event != XmlPullParser.END_DOCUMENT) {
                        if (event == XmlPullParser.TEXT) {
                            sb.append(parser.getText());
                        } else if (event == XmlPullParser.END_TAG && "p".equals(parser.getName())) {
                            sb.append('\n');
                        }
                        event = parser.next();
                    }
                    break;
                }
            }
        } catch (Exception e) {
            throw new IOException("تعذر استخراج النص من ملف Word.");
        }
        return sb.toString().trim();
    }

    private static String readPlainText(ContentResolver resolver, Uri uri) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (InputStream is = resolver.openInputStream(uri)) {
            if (is == null) throw new IOException("تعذر فتح الملف.");
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) {
                baos.write(buf, 0, n);
                if (baos.size() > AppConfig.MAX_ATTACHMENT_CHARS * 2) break;
            }
        }
        return new String(baos.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String queryFileName(ContentResolver resolver, Uri uri) {
        try (Cursor c = resolver.query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) return c.getString(idx);
            }
        } catch (Exception ignored) {}
        return "attachment";
    }

    private static String truncate(String text) {
        if (text == null) return "";
        if (text.length() <= AppConfig.MAX_ATTACHMENT_CHARS) return text;
        return text.substring(0, AppConfig.MAX_ATTACHMENT_CHARS) + "\n...[تم اختصار باقي النص]";
    }
}
