package com.digit.aichat.utils;

import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Renders original DigitAI neon styling:
 * - Dynamic glowing geometric watermark (Gemini star, DeepSeek rings, Groq lightning)
 * - Neon rounded boxes (green for user, gold for assistant)
 * - Formatted Markdown headings, bold gold highlights, lists, and horizontal tables
 */
public final class MarkdownRenderer {

    private MarkdownRenderer() {}

    public static GradientDrawable createNeonBox(int bgColor, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(28f);
        gd.setColor(bgColor);
        gd.setStroke(2, strokeColor);
        return gd;
    }

    public static void buildFormattedAssistantViews(Context context, LinearLayout parent, String text) {
        if (text == null || text.isEmpty()) return;
        String[] lines = text.split("\n");
        SpannableStringBuilder currentParagraph = new SpannableStringBuilder();
        List<String> tableBuffer = new ArrayList<>();

        for (String rawLine : lines) {
            String trimmed = rawLine.trim();
            if (trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.length() > 2) {
                if (currentParagraph.length() > 0) {
                    addParagraphTextView(context, parent, currentParagraph);
                    currentParagraph = new SpannableStringBuilder();
                }
                tableBuffer.add(trimmed);
            } else {
                if (!tableBuffer.isEmpty()) {
                    addMarkdownTableView(context, parent, tableBuffer);
                    tableBuffer.clear();
                }
                appendFormattedLineToBuffer(currentParagraph, rawLine);
            }
        }

        if (!tableBuffer.isEmpty()) {
            addMarkdownTableView(context, parent, tableBuffer);
        }
        if (currentParagraph.length() > 0) {
            addParagraphTextView(context, parent, currentParagraph);
        }
    }

    private static void addParagraphTextView(Context context, LinearLayout parent, SpannableStringBuilder sb) {
        while (sb.length() > 0 && sb.charAt(sb.length() - 1) == '\n') {
            sb.delete(sb.length() - 1, sb.length());
        }
        if (sb.length() == 0) return;

        TextView tv = new TextView(context);
        tv.setText(sb);
        tv.setTextColor(Color.parseColor("#FFF8E1"));
        tv.setTextSize(15.5f);
        tv.setTypeface(Typeface.SANS_SERIF);
        tv.setLineSpacing(8f, 1.12f);
        tv.setTextIsSelectable(true);
        tv.setPadding(4, 4, 4, 8);
        parent.addView(tv);
    }

    private static void appendFormattedLineToBuffer(SpannableStringBuilder sb, String line) {
        String trimmed = line.trim();
        if (trimmed.startsWith("```")) return;

        if (trimmed.startsWith("#")) {
            String cleanHeader = trimmed.replaceAll("^#+\\s*", "").replace("**", "");
            int start = sb.length();
            sb.append(cleanHeader).append("\n");
            int end = sb.length();
            sb.setSpan(new ForegroundColorSpan(Color.parseColor("#38BDF8")), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new RelativeSizeSpan(1.16f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new UnderlineSpan(), start, end - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return;
        }

        int baseColor = Color.parseColor("#FFF8E1");
        if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
            line = "  • " + trimmed.substring(2);
            baseColor = Color.parseColor("#FFE082");
        }

        String[] parts = line.split("\\*\\*");
        for (int p = 0; p < parts.length; p++) {
            String part = parts[p];
            if (part.isEmpty()) continue;
            int pStart = sb.length();
            sb.append(part);
            int pEnd = sb.length();
            boolean isBold = (p % 2 == 1);
            sb.setSpan(new ForegroundColorSpan(isBold ? Color.parseColor("#FFD54F") : baseColor),
                    pStart, pEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (isBold) {
                sb.setSpan(new StyleSpan(Typeface.BOLD), pStart, pEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        sb.append("\n");
    }
    private static void addMarkdownTableView(Context context, LinearLayout parent, List<String> rows) {
        HorizontalScrollView hScroll = new HorizontalScrollView(context);
        hScroll.setHorizontalScrollBarEnabled(true);
        LinearLayout.LayoutParams hsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hsParams.setMargins(0, 10, 0, 12);
        hScroll.setLayoutParams(hsParams);

        TableLayout table = new TableLayout(context);
        table.setBackgroundColor(Color.parseColor("#111827"));

        boolean isFirstDataRow = true;
        for (String row : rows) {
            if (row.matches("^\\|[\\s\\-:|]+\\|$")) continue;

            String inner = row.substring(1, row.length() - 1);
            String[] cells = inner.split("\\|");

            TableRow tr = new TableRow(context);
            tr.setBackgroundColor(isFirstDataRow ? Color.parseColor("#1E3A5F") : Color.parseColor("#0F172A"));

            for (String cell : cells) {
                TextView tv = new TextView(context);
                tv.setText(cell.trim().replace("**", ""));
                tv.setTextColor(isFirstDataRow ? Color.parseColor("#38BDF8") : Color.parseColor("#E0F2FE"));
                tv.setTextSize(13.5f);
                if (isFirstDataRow) tv.setTypeface(Typeface.DEFAULT_BOLD);
                tv.setPadding(20, 14, 20, 14);
                tv.setBackgroundResource(android.R.drawable.editbox_background_normal);
                tv.getBackground().setAlpha(40);
                tr.addView(tv);
            }
            table.addView(tr);
            isFirstDataRow = false;
        }

        hScroll.addView(table);
        parent.addView(hScroll);
    }

    public static void applyDynamicWatermark(View targetView, String modelRaw) {
        if (targetView == null) return;
        String raw = modelRaw == null ? "" : modelRaw.toLowerCase(Locale.US);
        final String type;
        if (raw.startsWith("gemini:") || raw.contains("gemini")) {
            type = "gemini";
        } else if (raw.startsWith("github:") || raw.startsWith("gh:") || raw.contains("deepseek") || raw.contains("gpt-4o")) {
            type = "deepseek";
        } else {
            type = "groq";
        }

        targetView.setBackground(new Drawable() {
            @Override
            public void draw(Canvas canvas) {
                canvas.drawColor(Color.BLACK);
                int w = getBounds().width();
                int h = getBounds().height();
                float size = Math.min(w, h) * 0.56f;
                float cx = w / 2f;
                float cy = h / 2f;
                float half = size / 2f;

                int glowColor;
                if ("gemini".equals(type)) glowColor = Color.parseColor("#38BDF8");
                else if ("deepseek".equals(type)) glowColor = Color.parseColor("#39FF14");
                else glowColor = Color.parseColor("#FFD54F");

                Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                glowPaint.setColor(glowColor);
                glowPaint.setAlpha(45);
                glowPaint.setMaskFilter(new BlurMaskFilter(32f, BlurMaskFilter.Blur.NORMAL));

                Paint corePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                corePaint.setColor(glowColor);
                corePaint.setAlpha(68);
                corePaint.setStyle(Paint.Style.FILL);

                Path path = new Path();
                if ("gemini".equals(type)) {
                    path.moveTo(cx, cy - half);
                    path.quadTo(cx, cy, cx + half, cy);
                    path.quadTo(cx, cy, cx, cy + half);
                    path.quadTo(cx, cy, cx - half, cy);
                    path.quadTo(cx, cy, cx, cy - half);
                    path.close();
                    canvas.drawPath(path, glowPaint);
                    canvas.drawPath(path, corePaint);
                } else if ("deepseek".equals(type)) {
                    glowPaint.setStyle(Paint.Style.STROKE);
                    glowPaint.setStrokeWidth(size * 0.09f);
                    canvas.drawCircle(cx, cy, half * 0.72f, glowPaint);

                    corePaint.setStyle(Paint.Style.STROKE);
                    corePaint.setStrokeWidth(size * 0.07f);
                    canvas.drawCircle(cx, cy, half * 0.72f, corePaint);
                    corePaint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx, cy, half * 0.26f, corePaint);
                } else {
                    path.moveTo(cx + half * 0.1f, cy - half);
                    path.lineTo(cx - half * 0.65f, cy + half * 0.1f);
                    path.lineTo(cx - half * 0.05f, cy + half * 0.1f);
                    path.lineTo(cx - half * 0.15f, cy + half);
                    path.lineTo(cx + half * 0.65f, cy - half * 0.1f);
                    path.lineTo(cx + half * 0.05f, cy - half * 0.1f);
                    path.close();
                    canvas.drawPath(path, glowPaint);
                    canvas.drawPath(path, corePaint);
                }
            }

            @Override
            public void setAlpha(int alpha) {}

            @Override
            public void setColorFilter(ColorFilter colorFilter) {}

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        });
    }
}
