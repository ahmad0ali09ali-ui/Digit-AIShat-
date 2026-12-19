package com.digit.aichat;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.digit.aichat.config.AppConfig;
import com.digit.aichat.models.AiModelItem;
import com.digit.aichat.models.ChatMessage;
import com.digit.aichat.models.ChatSession;
import com.digit.aichat.network.AiApiService;
import com.digit.aichat.storage.StorageManager;
import com.digit.aichat.ui.ModelSelectorDialog;
import com.digit.aichat.utils.AttachmentHelper;
import com.digit.aichat.utils.DocxExporter;
import com.digit.aichat.utils.MarkdownRenderer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Main entry point for DigitAI Chat.
 * Clean, modular UI controller connecting StorageManager, AiApiService, and ModelSelectorDialog.
 */
public class MainActivity extends Activity {

    private static final int PICK_ATTACHMENT_REQ = 1001;

    private StorageManager storage;
    private AiApiService apiService;

    private LinearLayout chatContainer;
    private ScrollView chatScrollView;
    private EditText messageInput;
    private TextView modelSelectorBtn;
    private TextView attachmentBadge;
    private View sendBtn;

    private final List<ChatSession> allChats = new ArrayList<>();
    private ChatSession currentChat;
    private final List<AiModelItem> liveModels = new ArrayList<>();
    private AttachmentHelper.AttachmentData pendingAttachment;
    private boolean isGenerating = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        storage = new StorageManager(this);
        apiService = new AiApiService(storage);

        bindViews();
        injectQuickActionBar();
        initChats();
        updateModelButtonText();
        refreshLiveModelsSilently();
    }

    private void bindViews() {
        chatContainer = findViewById(R.id.chatContainer);
        chatScrollView = findViewById(R.id.chatScrollView);
        messageInput = findViewById(R.id.messageInput);
        modelSelectorBtn = findViewById(R.id.modelSelectorBtn);
        attachmentBadge = findViewById(R.id.attachmentBadge);
        sendBtn = findViewById(R.id.sendBtn);

        View attachBtn = findViewById(R.id.attachBtn);
        View settingsBtn = findViewById(R.id.settingsBtn);
        View newChatBtn = findViewById(R.id.newChatBtn);
        View historyBtn = findViewById(R.id.historyBtn);
        View exportBtn = findViewById(R.id.exportBtn);

        if (chatScrollView != null) {
            MarkdownRenderer.applyWatermarkBackground(this, chatScrollView, "DigitAI Chat");
        }

        if (modelSelectorBtn != null) {
            modelSelectorBtn.setOnClickListener(v -> openModelSelector());
        }
        if (sendBtn != null) {
            sendBtn.setOnClickListener(v -> sendMessage());
        }
        if (attachBtn != null) {
            attachBtn.setOnClickListener(v -> pickAttachment());
        }
        if (attachmentBadge != null) {
            attachmentBadge.setOnClickListener(v -> clearAttachment());
        }
        if (settingsBtn != null) {
            settingsBtn.setOnClickListener(v -> showApiKeysDialog());
        }
        if (newChatBtn != null) {
            newChatBtn.setOnClickListener(v -> startNewChat());
        }
        if (historyBtn != null) {
            historyBtn.setOnClickListener(v -> showChatHistoryDialog());
        }
        if (exportBtn != null) {
            exportBtn.setOnClickListener(v -> exportCurrentChat());
        }
    }

    /**
     * Dynamically injects the 3 Quick Action Buttons (Robotics Vision, Step-by-Step Planner, UI/UX Audit)
     * right above the message input bar without requiring XML layout changes.
     */
    private void injectQuickActionBar() {
        if (messageInput == null || !(messageInput.getParent() instanceof ViewGroup)) return;
        ViewGroup inputRow = (ViewGroup) messageInput.getParent();
        if (!(inputRow.getParent() instanceof LinearLayout)) return;
        LinearLayout outerParent = (LinearLayout) inputRow.getParent();

        HorizontalScrollView hScroll = new HorizontalScrollView(this);
        hScroll.setHorizontalScrollBarEnabled(false);
        hScroll.setPadding(16, 8, 16, 8);

        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        hScroll.addView(chipRow);

        addQuickActionChip(chipRow, "🔧 تحليل بصري وهندسي", () -> {
            storage.setSelectedModelRaw("gemini:" + AppConfig.GEMINI_VISION_DEFAULT);
            updateModelButtonText();
            messageInput.setText("حلل هذه الصورة هندسياً ومكانياً، واقرأ أي قياسات أو مكونات، وحدد خطوات الإصلاح بالترتيب الفيزيائي: ");
            messageInput.setSelection(messageInput.getText().length());
            if (pendingAttachment == null) pickAttachment();
        });

        addQuickActionChip(chipRow, "📋 مخطط المهام خطوة بخطوة", () -> {
            messageInput.setText("قم بتقسيم هذا المشروع إلى خطوات تنفيذية متسلسلة مع نقاط تحقق واكتشاف الأخطاء المحتملة: ");
            messageInput.setSelection(messageInput.getText().length());
        });

        addQuickActionChip(chipRow, "🎨 فحص وتدقيق الواجهات (UI/UX)", () -> {
            storage.setSelectedModelRaw("gemini:" + AppConfig.GEMINI_VISION_DEFAULT);
            updateModelButtonText();
            messageInput.setText("افحص لقطة الشاشة هذه وحلل توزيع العناصر والمسافات والألوان، واقترح تحسينات عملية لتجربة المستخدم (UI/UX): ");
            messageInput.setSelection(messageInput.getText().length());
            if (pendingAttachment == null) pickAttachment();
        });

        int index = outerParent.indexOfChild(inputRow);
        outerParent.addView(hScroll, Math.max(0, index));
    }

    private void addQuickActionChip(LinearLayout parent, String title, Runnable action) {
        TextView chip = new TextView(this);
        chip.setText(title);
        chip.setTextSize(12.5f);
        chip.setTextColor(Color.parseColor("#E0F2FE"));
        chip.setBackgroundColor(Color.parseColor("#1E293B"));
        chip.setPadding(24, 12, 24, 12);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(8, 0, 8, 0);
        chip.setLayoutParams(params);
        chip.setOnClickListener(v -> action.run());
        parent.addView(chip);
    }

    private void openModelSelector() {
        new ModelSelectorDialog(this, storage, liveModels, new ModelSelectorDialog.OnModelActionListener() {
            @Override
            public void onModelSelected(AiModelItem model) {
                if (currentChat != null) {
                    currentChat.selectedModelRaw = model.rawId;
                    storage.persistAllChats(allChats, currentChat.id);
                }
                updateModelButtonText();
            }

            @Override
            public void onProvidersUpdated() {
                refreshLiveModelsSilently();
            }
        }).show();
    }

    private void refreshLiveModelsSilently() {
        apiService.fetchAllModels((models, summary) -> {
            liveModels.clear();
            liveModels.addAll(models);
            updateModelButtonText();
        });
    }

    private void updateModelButtonText() {
        if (modelSelectorBtn == null) return;
        String raw = storage.getSelectedModelRaw();
        for (AiModelItem item : liveModels) {
            if (item.rawId.equals(raw)) {
                modelSelectorBtn.setText("🤖 " + item.label + " ▾");
                return;
            }
        }
        for (AiModelItem item : storage.getSingleModels()) {
            if (item.rawId.equals(raw)) {
                modelSelectorBtn.setText("🤖 " + item.label + " ▾");
                return;
            }
        }
        String cleanName = raw.contains(":") ? raw.substring(raw.indexOf(':') + 1) : raw;
        modelSelectorBtn.setText("🤖 " + cleanName + " ▾");
    }

    // --- Chat Lifecycle & Messaging ---
    private void initChats() {
        allChats.clear();
        allChats.addAll(storage.loadAllChats());
        String activeId = storage.getActiveChatId();

        for (ChatSession s : allChats) {
            if (s.id.equals(activeId)) {
                currentChat = s;
                break;
            }
        }
        if (currentChat == null) {
            if (!allChats.isEmpty()) {
                currentChat = allChats.get(0);
            } else {
                startNewChat();
                return;
            }
        }
        renderCurrentChat();
    }

    private void startNewChat() {
        ChatSession session = new ChatSession(UUID.randomUUID().toString());
        session.updatedAt = System.currentTimeMillis();
        session.selectedModelRaw = storage.getSelectedModelRaw();
        allChats.add(0, session);
        currentChat = session;
        storage.persistAllChats(allChats, currentChat.id);
        renderCurrentChat();
    }

    private void renderCurrentChat() {
        if (chatContainer == null || currentChat == null) return;
        chatContainer.removeAllViews();
        for (ChatMessage msg : currentChat.messages) {
            if ("system".equals(msg.role)) continue;
            addMessageBubble(msg);
        }
        scrollToBottom();
    }

    private void sendMessage() {
        if (isGenerating || messageInput == null) return;
        String userText = messageInput.getText().toString().trim();
        if (userText.isEmpty() && pendingAttachment == null) return;

        String imageB64 = null;
        String imageMime = null;
        StringBuilder finalPromptBuilder = new StringBuilder(userText);

        // Automatic Visual Routing to Gemini Robotics ER 2 when an image is attached
        if (pendingAttachment != null) {
            if (pendingAttachment.isImage) {
                imageB64 = pendingAttachment.base64Data;
                imageMime = pendingAttachment.mimeType;
                String currentRaw = storage.getSelectedModelRaw();
                if (!currentRaw.contains("robotics-er-2")) {
                    String roboticsRaw = "gemini:" + AppConfig.GEMINI_VISION_DEFAULT;
                    storage.setSelectedModelRaw(roboticsRaw);
                    currentChat.selectedModelRaw = roboticsRaw;
                    updateModelButtonText();
                    Toast.makeText(this, "👁️ تم التوجيه البصري التلقائي إلى Gemini Robotics ER 2", Toast.LENGTH_SHORT).show();
                }
            } else if (!pendingAttachment.extractedText.isEmpty()) {
                finalPromptBuilder.append("\n\n[مرفق: ").append(pendingAttachment.fileName).append("]\n")
                        .append(pendingAttachment.extractedText);
            }
        }

        String fullUserContent = finalPromptBuilder.toString().trim();
        if (fullUserContent.isEmpty()) fullUserContent = "حلل هذه الصورة بالتفصيل.";

        if (currentChat.title.isEmpty()) {
            currentChat.title = fullUserContent.length() > 32 ? fullUserContent.substring(0, 32) + "..." : fullUserContent;
        }

        String activeModelRaw = storage.getSelectedModelRaw();
        String systemPrompt = (imageB64 != null || activeModelRaw.contains("robotics-er-2"))
                ? AppConfig.ROBOTICS_VISION_SYSTEM_PROMPT
                : AppConfig.DEFAULT_SYSTEM_PROMPT;

        ChatMessage userMsg = new ChatMessage("user", fullUserContent, "");
        currentChat.messages.add(userMsg);
        addMessageBubble(userMsg);

        ChatMessage assistantMsg = new ChatMessage("assistant", "⏳ جاري التفكير...", activeModelRaw);
        currentChat.messages.add(assistantMsg);
        TextView assistantBubbleTv = addMessageBubble(assistantMsg);

        messageInput.setText("");
        clearAttachment();
        isGenerating = true;
        scrollToBottom();

        List<ChatMessage> historySnapshot = new ArrayList<>(currentChat.messages.subList(0, currentChat.messages.size() - 1));

        apiService.sendMessageStream(activeModelRaw, historySnapshot, systemPrompt, imageB64, imageMime,
                new AiApiService.StreamCallback() {
                    @Override
                    public void onChunk(String partialText) {
                        assistantMsg.content = partialText;
                        assistantBubbleTv.setText(MarkdownRenderer.formatMarkdown(partialText));
                        scrollToBottom();
                    }

                    @Override
                    public void onModelSwitched(String fallbackNotice) {
                        Toast.makeText(MainActivity.this, fallbackNotice, Toast.LENGTH_LONG).show();
                    }

                    @Override
                    public void onComplete(String fullText) {
                        isGenerating = false;
                        assistantMsg.content = fullText.isEmpty() ? "لم يتم استلام رد من النموذج." : fullText;
                        assistantBubbleTv.setText(MarkdownRenderer.formatMarkdown(assistantMsg.content));
                        currentChat.updatedAt = System.currentTimeMillis();
                        storage.persistAllChats(allChats, currentChat.id);
                        scrollToBottom();
                    }

                    @Override
                    public void onError(String errorMessage) {
                        isGenerating = false;
                        assistantMsg.content = "❌ " + errorMessage;
                        assistantBubbleTv.setText(assistantMsg.content);
                        currentChat.updatedAt = System.currentTimeMillis();
                        storage.persistAllChats(allChats, currentChat.id);
                        scrollToBottom();
                    }
                });
    }
    private TextView addMessageBubble(ChatMessage msg) {
        boolean isUser = "user".equals(msg.role);

        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(24, 18, 24, 18);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(16, 10, 16, 10);
        wrapper.setLayoutParams(params);
        wrapper.setBackgroundColor(Color.parseColor(isUser ? "#1E3A8A" : "#0F172A"));

        TextView bodyTv = new TextView(this);
        bodyTv.setTextColor(Color.WHITE);
        bodyTv.setTextSize(15f);
        bodyTv.setTextIsSelectable(true);
        bodyTv.setText(isUser ? msg.content : MarkdownRenderer.formatMarkdown(msg.content));
        wrapper.addView(bodyTv);

        if (!isUser) {
            TextView copyBtn = new TextView(this);
            copyBtn.setText("📋 نسخ الرد");
            copyBtn.setTextSize(12f);
            copyBtn.setTextColor(Color.parseColor("#38BDF8"));
            copyBtn.setPadding(0, 14, 0, 0);
            copyBtn.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("DigitAI Reply", msg.content));
                    Toast.makeText(this, "تم نسخ الرد", Toast.LENGTH_SHORT).show();
                }
            });
            wrapper.addView(copyBtn);
        }

        chatContainer.addView(wrapper);
        return bodyTv;
    }

    private void scrollToBottom() {
        if (chatScrollView != null) {
            chatScrollView.post(() -> chatScrollView.fullScroll(View.FOCUS_DOWN));
        }
    }

    // --- Attachments, Settings, History & Export ---
    private void pickAttachment() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, PICK_ATTACHMENT_REQ);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_ATTACHMENT_REQ && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            new Thread(() -> {
                try {
                    AttachmentHelper.AttachmentData parsed = AttachmentHelper.processUri(this, uri);
                    runOnUiThread(() -> {
                        pendingAttachment = parsed;
                        if (attachmentBadge != null) {
                            attachmentBadge.setVisibility(View.VISIBLE);
                            attachmentBadge.setText("📎 " + parsed.fileName + "  ✕");
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, "خطأ في قراءة المرفق: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                }
            }).start();
        }
    }

    private void clearAttachment() {
        pendingAttachment = null;
        if (attachmentBadge != null) {
            attachmentBadge.setVisibility(View.GONE);
            attachmentBadge.setText("");
        }
    }

    private void showApiKeysDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 24, 40, 12);

        EditText groqEt = new EditText(this);
        groqEt.setHint("Groq API Key (gsk_...)");
        groqEt.setText(storage.getApiKey(StorageManager.KEY_GROQ));

        EditText geminiEt = new EditText(this);
        geminiEt.setHint("Google Gemini API Key (AIza...)");
        geminiEt.setText(storage.getApiKey(StorageManager.KEY_GEMINI));

        EditText githubEt = new EditText(this);
        githubEt.setHint("GitHub Token (ghp_... بصلاحية models:read)");
        githubEt.setText(storage.getApiKey(StorageManager.KEY_GITHUB));

        layout.addView(groqEt);
        layout.addView(geminiEt);
        layout.addView(githubEt);

        new AlertDialog.Builder(this)
                .setTitle("إدارة مفاتيح المزودين")
                .setView(layout)
                .setPositiveButton("حفظ وتحديث النماذج", (d, w) -> {
                    storage.saveApiKey(StorageManager.KEY_GROQ, groqEt.getText().toString());
                    storage.saveApiKey(StorageManager.KEY_GEMINI, geminiEt.getText().toString());
                    storage.saveApiKey(StorageManager.KEY_GITHUB, githubEt.getText().toString());
                    apiService.fetchAllModels((models, summary) -> {
                        liveModels.clear();
                        liveModels.addAll(models);
                        updateModelButtonText();
                        Toast.makeText(this, summary, Toast.LENGTH_LONG).show();
                    });
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void showChatHistoryDialog() {
        if (allChats.isEmpty()) return;
        String[] titles = new String[allChats.size()];
        for (int i = 0; i < allChats.size(); i++) {
            String t = allChats.get(i).title;
            titles[i] = t.isEmpty() ? "محادثة جديدة" : t;
        }
        new AlertDialog.Builder(this)
                .setTitle("سجل المحادثات")
                .setItems(titles, (d, which) -> {
                    currentChat = allChats.get(which);
                    storage.setActiveChatId(currentChat.id);
                    renderCurrentChat();
                })
                .show();
    }

    private void exportCurrentChat() {
        if (currentChat == null || currentChat.messages.isEmpty()) {
            Toast.makeText(this, "لا توجد رسائل لتصديرها", Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(() -> {
            try {
                String path = DocxExporter.exportChatToDocx(this, currentChat.title, currentChat.messages);
                runOnUiThread(() -> Toast.makeText(this, "تم التصدير إلى: " + path, Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "فشل التصدير: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }
}
