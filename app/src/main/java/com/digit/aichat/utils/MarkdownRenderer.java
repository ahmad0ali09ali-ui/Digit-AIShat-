package com.digit.aichat.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.view.View;

/**
 * Formats AI Markdown responses (headings, bold, inline code, code blocks)
 * and renders the subtle glowing background watermark.
 */
public final class MarkdownRenderer {

    private MarkdownRenderer() {}

    public static CharSequence formatMarkdown(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        SpannableStringBuilder builder = new SpannableStringBuilder();
        String[] lines = raw.split("\n", -1);
        boolean inCodeBlock = false;

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();

            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock;
                continue;
            }

            int start = builder.length();
            if (inCodeBlock) {
                builder.append("  ").append(line);
                int end = builder.length();
                builder.setSpan(new TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                builder.setSpan(new BackgroundColorSpan(Color.parseColor("#1E293B")), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                builder.setSpan(new ForegroundColorSpan(Color.parseColor("#38BDF8")), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (trimmed.startsWith("### ")) {
                builder.append(trimmed.substring(4));
                int end = builder.length();
                builder.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                builder.setSpan(new RelativeSizeSpan(1.12f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (trimmed.startsWith("## ")) {
                builder.append(trimmed.substring(3));
                int end = builder.length();
                builder.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                builder.setSpan(new RelativeSizeSpan(1.20f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (trimmed.startsWith("# ")) {
                builder.append(trimmed.substring(2));
                int end = builder.length();
                builder.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                builder.setSpan(new RelativeSizeSpan(1.28f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else {
                appendInlineFormatted(builder, line);
            }

            if (i < lines.length - 1) {
                builder.append('\n');
            }
        }
        return builder;
    }

    private static void appendInlineFormatted(SpannableStringBuilder builder, String line) {
        int i = 0;
        while (i < line.length()) {
            if (line.startsWith("**", i)) {
                int close = line.indexOf("**", i + 2);
                if (close > i + 2) {
                    int s = builder.length();
                    builder.append(line.substring(i + 2, close));
                    builder.setSpan(new StyleSpan(Typeface.BOLD), s, builder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = close + 2;
                    continue;
                }
            } else if (line.charAt(i) == '`') {
                int close = line.indexOf('`', i + 1);
                if (close > i + 1) {
                    int s = builder.length();
                    builder.append(line.substring(i + 1, close));
                    builder.setSpan(new TypefaceSpan("monospace"), s, builder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    builder.setSpan(new BackgroundColorSpan(Color.parseColor("#26334D")), s, builder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = close + 1;
                    continue;
                }
            }
            builder.append(line.charAt(i));
            i++;
        }
    }

    public static void applyWatermarkBackground(Context context, View targetView, String labelText) {
        if (targetView == null) return;
        int size = 540;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        glowPaint.setColor(Color.parseColor("#38BDF8"));
        glowPaint.setAlpha(28);
        canvas.drawCircle(size / 2f, size / 2f, 150f, glowPaint);

        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.parseColor("#94A3B8"));
        textPaint.setAlpha(35);
        textPaint.setTextSize(38f);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.CENTER);

        canvas.save();
        canvas.rotate(-22f, size / 2f, size / 2f);
        canvas.drawText(labelText, size / 2f, size / 2f, textPaint);
        canvas.restore();

        targetView.setBackground(new BitmapDrawable(context.getResources(), bmp));
    }
}
