package com.digit.aichat.utils;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.digit.aichat.config.AppConfig;
import com.digit.aichat.models.ChatMessage;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Exports a chat session into a valid Microsoft Word (.docx) file with RTL Arabic support.
 */
public final class DocxExporter {

    private static final String SCHEMA_BASE = "http" + "://schemas." + "openxmlformats" + ".org";

    private DocxExporter() {}

    public static String exportChatToDocx(Context context, String title, List<ChatMessage> messages) throws IOException {
        String safeTitle = (title == null || title.trim().isEmpty()) ? "DigitAI_Chat" : title.trim().replaceAll("[^a-zA-Z0-9\\u0600-\\u06FF_-]", "_");
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
        String fileName = safeTitle + "_" + timestamp + ".docx";

        String documentXml = buildDocumentXml(title, messages);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
            values.put(MediaStore.Downloads.MIME_TYPE, "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
            values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + AppConfig.EXPORT_FOLDER_NAME);

            ContentResolver resolver = context.getContentResolver();
            Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IOException("تعذر إنشاء الملف في مجلد التنزيلات.");
            try (OutputStream os = resolver.openOutputStream(uri)) {
                writeDocxZip(os, documentXml);
            }
            return "Downloads/" + AppConfig.EXPORT_FOLDER_NAME + "/" + fileName;
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), AppConfig.EXPORT_FOLDER_NAME);
            if (!dir.exists()) dir.mkdirs();
            File outFile = new File(dir, fileName);
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                writeDocxZip(fos, documentXml);
            }
            return outFile.getAbsolutePath();
        }
    }

    private static void writeDocxZip(OutputStream os, String documentXml) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(os)) {
            addZipEntry(zos, "[Content_Types].xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<Types xmlns=\"" + SCHEMA_BASE + "/package/2006/content-types\">" +
                    "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                    "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                    "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
                    "</Types>");

            addZipEntry(zos, "_rels/.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<Relationships xmlns=\"" + SCHEMA_BASE + "/package/2006/relationships\">" +
                    "<Relationship Id=\"rId1\" Type=\"" + SCHEMA_BASE + "/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
                    "</Relationships>");

            addZipEntry(zos, "word/document.xml", documentXml);
        }
    }

    private static void addZipEntry(ZipOutputStream zos, String name, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static String buildDocumentXml(String title, List<ChatMessage> messages) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<w:document xmlns:w=\"").append(SCHEMA_BASE).append("/wordprocessingml/2006/main\">");
        sb.append("<w:body>");

        appendParagraph(sb, title != null && !title.isEmpty() ? title : "محادثة DigitAI Chat", true);

        for (ChatMessage m : messages) {
            if ("system".equals(m.role)) continue;
            String sender = "user".equals(m.role) ? "أنت:" : ("المساعد (" + (m.model != null ? m.model : "AI") + "):");
            appendParagraph(sb, sender, true);
            for (String line : m.content.split("\n")) {
                appendParagraph(sb, line, false);
            }
            appendParagraph(sb, "", false);
        }

        sb.append("</w:body></w:document>");
        return sb.toString();
    }

    private static void appendParagraph(StringBuilder sb, String text, boolean bold) {
        sb.append("<w:p><w:pPr><w:bidi/></w:pPr><w:r><w:rPr><w:rtl/>");
        if (bold) sb.append("<w:b/>");
        sb.append("</w:rPr><w:t xml:space=\"preserve\">")
          .append(escapeXml(text))
          .append("</w:t></w:r></w:p>");
    }

    private static String escapeXml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
