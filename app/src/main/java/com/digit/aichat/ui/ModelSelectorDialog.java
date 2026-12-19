package com.digit.aichat.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.digit.aichat.models.AiModelItem;
import com.digit.aichat.models.CustomProvider;
import com.digit.aichat.network.AiApiService;
import com.digit.aichat.storage.StorageManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 4-Section Model Selector Dialog:
 * 1. Starred / Favorite Models
 * 2. Providers (with Active/Inactive badges & expandable lists)
 * 3. Standalone Single Models
 * 4. Add New Provider / Single Model button
 */
public class ModelSelectorDialog {

    public interface OnModelActionListener {
        void onModelSelected(AiModelItem model);
        void onProvidersUpdated();
    }

    private final Context context;
    private final StorageManager storage;
    private final List<AiModelItem> allAvailableModels;
    private final OnModelActionListener listener;

    public ModelSelectorDialog(
            Context context,
            StorageManager storage,
            List<AiModelItem> allAvailableModels,
            OnModelActionListener listener
    ) {
        this.context = context;
        this.storage = storage;
        this.allAvailableModels = allAvailableModels;
        this.listener = listener;
    }

    public void show() {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("اختيار نموذج الذكاء الاصطناعي");

        ScrollView scrollView = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(36, 24, 36, 24);
        scrollView.addView(root);

        AlertDialog dialog = builder.setView(scrollView)
                .setNegativeButton("إغلاق", null)
                .create();

        List<AiModelItem> combined = new ArrayList<>(allAvailableModels);
        combined.addAll(storage.getSingleModels());

        Set<String> favorites = storage.getFavoriteModelIds();

        // --- SECTION 1: Starred Models ---
        addSectionHeader(root, "⭐ نماذج مختارة");
        List<AiModelItem> favList = new ArrayList<>();
        for (AiModelItem item : combined) {
            if (favorites.contains(item.rawId)) {
                favList.add(item);
            }
        }
        if (favList.isEmpty()) {
            addEmptyHint(root, "اضغط على أيقونة النجمة ☆ بجانب أي نموذج لتثبيته هنا.");
        } else {
            for (AiModelItem item : favList) {
                root.addView(createModelRow(item, true, dialog));
            }
        }

        // --- SECTION 2: Providers ---
        addSectionHeader(root, "🏢 المزودون");
        Map<String, List<AiModelItem>> grouped = new LinkedHashMap<>();
        grouped.put("Groq", new ArrayList<>());
        grouped.put("Gemini", new ArrayList<>());
        grouped.put("GitHub Models", new ArrayList<>());
        for (CustomProvider cp : storage.getCustomProviders()) {
            grouped.put(cp.name, new ArrayList<>());
        }

        for (AiModelItem item : allAvailableModels) {
            if (!item.isSingle) {
                grouped.computeIfAbsent(item.group, k -> new ArrayList<>()).add(item);
            }
        }

        for (Map.Entry<String, List<AiModelItem>> entry : grouped.entrySet()) {
            String providerName = entry.getKey();
            List<AiModelItem> models = entry.getValue();
            boolean isActive = storage.hasProviderKey(providerName) || !models.isEmpty();

            LinearLayout providerBox = new LinearLayout(context);
            providerBox.setOrientation(LinearLayout.VERTICAL);
            providerBox.setPadding(12, 8, 12, 8);

            TextView headerTv = new TextView(context);
            String statusBadge = isActive ? "🟢 نشط" : "🔴 غير مفعّل";
            headerTv.setText("▾ " + providerName + "   (" + statusBadge + " • " + models.size() + ")");
            headerTv.setTextSize(15f);
            headerTv.setTypeface(null, Typeface.BOLD);
            headerTv.setPadding(16, 18, 16, 18);
            headerTv.setBackgroundColor(Color.parseColor("#1E293B"));
            headerTv.setTextColor(Color.WHITE);

            LinearLayout subList = new LinearLayout(context);
            subList.setOrientation(LinearLayout.VERTICAL);
            subList.setVisibility(isActive ? View.VISIBLE : View.GONE);
            subList.setPadding(16, 4, 8, 8);

            if (models.isEmpty()) {
                addEmptyHint(subList, "لا توجد نماذج نشطة — أضف مفتاح API من الإعدادات.");
            } else {
                for (AiModelItem m : models) {
                    subList.addView(createModelRow(m, false, dialog));
                }
            }

            headerTv.setOnClickListener(v -> {
                boolean visible = subList.getVisibility() == View.VISIBLE;
                subList.setVisibility(visible ? View.GONE : View.VISIBLE);
                headerTv.setText((visible ? "▸ " : "▾ ") + providerName + "   (" + statusBadge + " • " + models.size() + ")");
            });

            providerBox.addView(headerTv);
            providerBox.addView(subList);
            root.addView(providerBox);
        }

        // --- SECTION 3: Standalone Single Models ---
        addSectionHeader(root, "🔹 نماذج مفردة");
        List<AiModelItem> singleModels = storage.getSingleModels();
        if (singleModels.isEmpty()) {
            addEmptyHint(root, "لم يتم تسجيل نماذج مفردة بعد.");
        } else {
            for (AiModelItem item : singleModels) {
                root.addView(createModelRow(item, false, dialog));
            }
        }

        // --- SECTION 4: Add Key / Provider Button ---
        TextView addBtn = new TextView(context);
        addBtn.setText("➕ إضافة مفتاح / مزود جديد");
        addBtn.setTextSize(15f);
        addBtn.setTypeface(null, Typeface.BOLD);
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setPadding(24, 28, 24, 28);
        addBtn.setTextColor(Color.WHITE);
        addBtn.setBackgroundColor(Color.parseColor("#0284C7"));
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnParams.setMargins(0, 32, 0, 12);
        addBtn.setLayoutParams(btnParams);
          private View createModelRow(AiModelItem item, boolean inStarredSection, AlertDialog parentDialog) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(16, 16, 16, 16);

        String currentRaw = storage.getSelectedModelRaw();
        boolean isSelected = item.rawId.equals(currentRaw);
        if (isSelected) {
            row.setBackgroundColor(Color.parseColor("#172554"));
        }

        TextView starBtn = new TextView(context);
        boolean isFav = storage.isFavorite(item.rawId);
        starBtn.setText(isFav ? "⭐" : "☆");
        starBtn.setTextSize(18f);
        starBtn.setPadding(12, 8, 20, 8);
        starBtn.setOnClickListener(v -> {
            storage.toggleFavorite(item.rawId);
            parentDialog.dismiss();
            show();
        });

        TextView labelTv = new TextView(context);
        labelTv.setText((isSelected ? "✓ " : "") + item.label);
        labelTv.setTextSize(14f);
        labelTv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        row.addView(labelTv);
        row.addView(starBtn);

        row.setOnClickListener(v -> {
            storage.setSelectedModelRaw(item.rawId);
            listener.onModelSelected(item);
            parentDialog.dismiss();
        });

        row.setOnLongClickListener(v -> {
            showModelContextMenu(item, inStarredSection, parentDialog);
            return true;
        });

        return row;
    }

    private void showModelContextMenu(AiModelItem item, boolean inStarredSection, AlertDialog parentDialog) {
        String favOption = storage.isFavorite(item.rawId) ? "إزالة من النماذج المختارة" : "إضافة إلى النماذج المختارة ⭐";
        String[] options = {"فتح النموذج والبدء", favOption, "تعيين كنموذج افتراضي"};

        new AlertDialog.Builder(context)
                .setTitle(item.label)
                .setItems(options, (d, which) -> {
                    if (which == 0 || which == 2) {
                        storage.setSelectedModelRaw(item.rawId);
                        listener.onModelSelected(item);
                        parentDialog.dismiss();
                        if (which == 2) {
                            Toast.makeText(context, "تم تعيين النموذج كافتراضي", Toast.LENGTH_SHORT).show();
                        }
                    } else if (which == 1) {
                        storage.toggleFavorite(item.rawId);
                        parentDialog.dismiss();
                        show();
                    }
                })
                .show();
    }

    private void showAddProviderOrModelChoice() {
        String[] choices = {
                "🏢 تسجيل مزود نماذج كامل (رابط + مفتاح + جلب آلي)",
                "🔹 تسجيل نموذج مفرد مستقل"
        };
        new AlertDialog.Builder(context)
                .setTitle("إضافة مزود أو نموذج")
                .setItems(choices, (d, which) -> {
                    if (which == 0) {
                        showAddCustomProviderDialog();
                    } else {
                        showAddSingleModelDialog();
                    }
                })
                .show();
    }

    private void showAddCustomProviderDialog() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 24, 40, 12);

        EditText nameEt = new EditText(context);
        nameEt.setHint("اسم المزود (مثلاً: HuggingFace أو OpenRouter)");

        EditText urlEt = new EditText(context);
        urlEt.setHint("رابط الـ API (مثل: huggingface.co)");

        EditText keyEt = new EditText(context);
        keyEt.setHint("مفتاح API Key");

        EditText manualModelEt = new EditText(context);
        manualModelEt.setHint("اسم نموذج يدوي احتياطي (اختياري، مثل: Qwen/Qwen2.5-72B-Instruct)");

        layout.addView(nameEt);
        layout.addView(urlEt);
        layout.addView(keyEt);
        layout.addView(manualModelEt);

        new AlertDialog.Builder(context)
                .setTitle("تسجيل مزود مخصص")
                .setView(layout)
                .setPositiveButton("حفظ وتحديث النماذج", (d, w) -> {
                    String name = nameEt.getText().toString().trim();
                    String url = AiApiService.normalizeBaseUrl(urlEt.getText().toString());
                    String key = keyEt.getText().toString().trim();
                    String manualModel = manualModelEt.getText().toString().trim();

                    if (name.isEmpty() || url.isEmpty()) {
                        Toast.makeText(context, "يرجى إدخال اسم المزود والرابط", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    storage.addCustomProvider(new CustomProvider(name, url, key, manualModel));
                    Toast.makeText(context, "تم حفظ المزود وتوحيد الرابط تلقائياً", Toast.LENGTH_SHORT).show();
                    listener.onProvidersUpdated();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void showAddSingleModelDialog() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 24, 40, 12);

        EditText rawIdEt = new EditText(context);
        rawIdEt.setHint("معرّف النموذج (مثل: groq:openai/gpt-oss-120b أو gemini:gemini-3.8-flash)");

        EditText labelEt = new EditText(context);
        labelEt.setHint("الاسم المعروض في القائمة");

        layout.addView(rawIdEt);
        layout.addView(labelEt);

        new AlertDialog.Builder(context)
                .setTitle("تسجيل نموذج مفرد")
                .setView(layout)
                .setPositiveButton("إضافة", (d, w) -> {
                    String rawId = rawIdEt.getText().toString().trim();
                    String label = labelEt.getText().toString().trim();
                    if (rawId.isEmpty()) {
                        Toast.makeText(context, "يرجى إدخال معرّف النموذج", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    storage.addSingleModel(rawId, label.isEmpty() ? rawId : label);
                    Toast.makeText(context, "تمت إضافة النموذج المفرد", Toast.LENGTH_SHORT).show();
                    show();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void addSectionHeader(LinearLayout parent, String title) {
        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTextSize(16f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(Color.parseColor("#38BDF8"));
        tv.setPadding(8, 24, 8, 12);
        parent.addView(tv);
    }

    private void addEmptyHint(LinearLayout parent, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(13f);
        tv.setTextColor(Color.GRAY);
        tv.setPadding(16, 8, 16, 12);
        parent.addView(tv);
    }
}


        addBtn.setOnClickListener(v -> {
            dialog.dismiss();
            showAddProviderOrModelChoice();
        });
        root.addView(addBtn);

        dialog.show();
    }
