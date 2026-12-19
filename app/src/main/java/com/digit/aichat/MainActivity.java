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
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class MainActivity extends Activity {

    private static final int ATTACH_FILE_REQUEST = 42;

    private StorageManager storage;
    private AiApiService apiService;

    private Spinner modelSpinner;
    private Button sendButton;
    private EditText messageInput;
    private LinearLayout chatContainer;
    private LinearLayout attachmentBar;
    private TextView attachedFileName;
    private ScrollView chatScroll;
    private View topBar;
    private View bottomBar;
    private ImageButton fullScreenButton;

    private final List<ChatSession> savedChats = new ArrayList<>();
    private ChatSession currentChat;
    private final List<AiModelItem> liveModels = new ArrayList<>();
    private AttachmentHelper.AttachmentData pendingAttachment;

    private boolean controlsHidden = false;
    private boolean isGenerating = false;
    private int conversationId = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setContentView(R.layout.activity_main);

        storage = new StorageManager(this);
        apiService = new AiApiService(storage);

        bindViews();
        injectQuickActionBar();
        initChats();
        updateModelSpinnerDisplay();
        refreshLiveModelsSilently();
    }

    private void bindViews() {
        modelSpinner = findViewById(R.id.modelSpinner);
        sendButton = findViewById(R.id.sendButton);
        messageInput = findViewById(R.id.messageInput);
        chatContainer = findViewById(R.id.chatContainer);
        attachmentBar = findViewById(R.id.attachmentBar);
        attachedFileName = findViewById(R.id.attachedFileName);
        chatScroll = findViewById(R.id.chatScroll);
        topBar = findViewById(R.id.topBar);
        bottomBar = findViewById(R.id.bottomBar);
        fullScreenButton = findViewById(R.id.fullScreenButton);

        modelSpinner.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                openModelSelector();
            }
            return true;
        });

        findViewById(R.id.keysButton).setOnClickListener(v -> showApiKeyDialog());
        findViewById(R.id.newButton).setOnClickListener(v -> startNewConversation());
        findViewById(R.id.chatsButton).setOnClickListener(v -> showSavedChats());
        findViewById(R.id.exportButton).setOnClickListener(v -> promptExportFileName());
        findViewById(R.id.aboutButton).setOnClickListener(v -> showAboutDialog());
        findViewById(R.id.attachButton).setOnClickListener(v -> chooseAttachment());
        findViewById(R.id.clearAttachmentBtn).setOnClickListener(v -> clearAttachment());
        sendButton.setOnClickListener(v -> sendMessage());
        fullScreenButton.setOnClickListener(v -> setControlsHidden(!controlsHidden));
    }

    private void injectQuickActionBar() {
        if (!(bottomBar instanceof LinearLayout)) return;
        LinearLayout bottomLayout = (LinearLayout) bottomBar;

        HorizontalScrollView hScroll = new HorizontalScrollView(this);
        hScroll.setHorizontalScrollBarEnabled(false);
        hScroll.setPadding(6, 2, 6, 6);

        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        hScroll.addView(chipRow);

        addNeonChip(chipRow, "🔧 تحليل بصري وهندسي", "#00E5FF", () -> {
            storage.setSelectedModelRaw("gemini:" + AppConfig.GEMINI_VISION_DEFAULT);
            updateModelSpinnerDisplay();
            messageInput.setText("حلل هذه الصورة هندسياً ومكانياً، واقرأ أي قياسات أو مكونات، وحدد خطوات الإصلاح بالترتيب الفيزيائي: ");
            messageInput.setSelection(messageInput.getText().length());
            if (pendingAttachment == null) chooseAttachment();
        });

        addNeonChip(chipRow, "📋 مخطط المهام", "#39FF14", () -> {
            messageInput.setText("قم بتقسيم هذا المشروع إلى خطوات تنفيذية متسلسلة مع نقاط تحقق واكتشاف الأخطاء المحتملة: ");
            messageInput.setSelection(messageInput.getText().length());
        });

        addNeonChip(chipRow, "🎨 فحص UI/UX", "#FFD54F", () -> {
            storage.setSelectedModelRaw("gemini:" + AppConfig.GEMINI_VISION_DEFAULT);
            updateModelSpinnerDisplay();
            messageInput.setText("افحص لقطة الشاشة هذه وحلل توزيع العناصر والمسافات والألوان، واقترح تحسينات عملية لتجربة المستخدم: ");
            messageInput.setSelection(messageInput.getText().length());
            if (pendingAttachment == null) chooseAttachment();
        });

        bottomLayout.addView(hScroll, 0);
    }

    private void addNeonChip(LinearLayout parent, String text, String strokeHex, Runnable onClick) {
        TextView chip = new TextView(this);
        chip.setText(text);
        chip.setTextColor(Color.parseColor(strokeHex));
        chip.setTextSize(11.5f);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setBackground(MarkdownRenderer.createNeonBox(Color.parseColor("#111827"), Color.parseColor(strokeHex)));
        chip.setPadding(20, 8, 20, 8);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(6, 0, 6, 0);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(v -> onClick.run());
        parent.addView(chip);
    }
    private void openModelSelector() {
        new ModelSelectorDialog(this, storage, liveModels, new ModelSelectorDialog.OnModelActionListener() {
            @Override
            public void onModelSelected(AiModelItem model) {
                if (currentChat != null) {
                    currentChat.selectedModelRaw = model.rawId;
                    storage.persistAllChats(savedChats, currentChat.id);
                }
                updateModelSpinnerDisplay();
            }
    private void addUserNeonBox(String text) {
        LinearLayout qBox = new LinearLayout(this);
        qBox.setOrientation(LinearLayout.HORIZONTAL);
        qBox.setBackground(MarkdownRenderer.createNeonBox(Color.parseColor("#2A004D25"), Color.parseColor("#39FF14")));
        qBox.setPadding(24, 18, 24, 18);
        LinearLayout.LayoutParams qParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qParams.setMargins(0, 12, 0, 8);
        qBox.setLayoutParams(qParams);

        TextView penIcon = new TextView(this);
        penIcon.setText("✒️ ");
        penIcon.setTextColor(Color.parseColor("#39FF14"));
        penIcon.setTextSize(16f);

        TextView qText = new TextView(this);
        qText.setText(text);
        qText.setTextColor(Color.parseColor("#40C4FF"));
        qText.setTextSize(15.5f);
        qText.setTypeface(Typeface.SERIF, Typeface.BOLD);
        qText.setLineSpacing(6f, 1.05f);
        qText.setTextIsSelectable(true);
        qText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        qBox.addView(penIcon);
        qBox.addView(qText);
        chatContainer.addView(qBox);
    }

    private LinearLayout addAssistantNeonBox(ChatMessage msg) {
        LinearLayout aBox = new LinearLayout(this);
        aBox.setOrientation(LinearLayout.VERTICAL);
        aBox.setBackground(MarkdownRenderer.createNeonBox(Color.parseColor("#18FFD700"), Color.parseColor("#EEFF41")));
        aBox.setPadding(24, 18, 24, 14);
        LinearLayout.LayoutParams aParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aParams.setMargins(0, 4, 0, 14);
        aBox.setLayoutParams(aParams);

        TextView badgeView = new TextView(this);
        badgeView.setText(getModelBadge(msg.model));
        badgeView.setTextColor(Color.parseColor("#FFD700"));
        badgeView.setTextSize(13f);
        badgeView.setTypeface(Typeface.DEFAULT_BOLD);
        badgeView.setPadding(0, 0, 0, 8);
        aBox.addView(badgeView);

        LinearLayout contentHolder = new LinearLayout(this);
        contentHolder.setOrientation(LinearLayout.VERTICAL);
        MarkdownRenderer.buildFormattedAssistantViews(this, contentHolder, msg.content);
        aBox.addView(contentHolder);

        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.END);
        actionsRow.setPadding(0, 12, 0, 0);

        TextView quoteBtn = new TextView(this);
        quoteBtn.setText("💬 اقتباس");
        quoteBtn.setTextColor(Color.parseColor("#80D8FF"));
        quoteBtn.setTextSize(12.5f);
        quoteBtn.setPadding(18, 8, 18, 8);
        quoteBtn.setOnClickListener(v -> {
            String currentReply = msg.content != null ? msg.content : "";
            String snippet = currentReply.length() > 140 ? currentReply.substring(0, 140) + "..." : currentReply;
            messageInput.setText("«" + snippet + "»\n\n");
            messageInput.setSelection(messageInput.getText().length());
            messageInput.requestFocus();
        });

        TextView saveBtn = new TextView(this);
        saveBtn.setText("💾 حفظ النص");
        saveBtn.setTextColor(Color.parseColor("#EEFF41"));
        saveBtn.setTextSize(12.5f);
        saveBtn.setPadding(18, 8, 18, 8);
        saveBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("DigitAI Reply", msg.content));
                Toast.makeText(this, "تم حفظ ونسخ نص الإجابة.", Toast.LENGTH_SHORT).show();
            }
        });

        actionsRow.addView(quoteBtn);
        actionsRow.addView(saveBtn);
        aBox.addView(actionsRow);

        chatContainer.addView(aBox);
        return contentHolder;
    }

    private String getModelBadge(String modelId) {
        if (modelId == null) return "🤖 AI";
        String m = modelId.toLowerCase(Locale.US);
        if (m.contains("robotics")) return "👁️ Gemini Robotics ER 2";
        if (m.contains("gemini")) return "✨ Gemini";
        if (m.contains("deepseek")) return "🐋 DeepSeek";
        if (m.contains("qwen")) return "⚡ Qwen";
        if (m.contains("gpt-4")) return "🤖 GPT-4o";
        if (m.contains("gpt")) return "⚡ GPT OSS";
        return "⚡ AI";
    }

    private void scrollToBottom() {
        if (chatScroll != null) {
            chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
        }
    }

    private void setControlsHidden(boolean hidden) {
        controlsHidden = hidden;
        int vis = hidden ? View.GONE : View.VISIBLE;
        topBar.setVisibility(vis);
        bottomBar.setVisibility(vis);
        fullScreenButton.setImageResource(hidden
                ? android.R.drawable.arrow_down_float
                : android.R.drawable.arrow_up_float);
    }

    // --- Attachments, Settings, History, Export & About ---
    private void chooseAttachment() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "image/*", "video/*", "text/*", "application/pdf",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        });
        startActivityForResult(intent, ATTACH_FILE_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != ATTACH_FILE_REQUEST || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        new Thread(() -> {
            try {
                AttachmentHelper.AttachmentData parsed = AttachmentHelper.processUri(this, uri);
                runOnUiThread(() -> {
                    pendingAttachment = parsed;
                    attachedFileName.setText((parsed.isImage ? "🖼️ صورة مرفقة: " : "📎 ملف مرفق: ") + parsed.fileName);
                    attachmentBar.setVisibility(View.VISIBLE);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "تعذر قراءة المرفق: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void clearAttachment() {
        pendingAttachment = null;
        if (attachedFileName != null) attachedFileName.setText("");
        if (attachmentBar != null) attachmentBar.setVisibility(View.GONE);
    }

    private void showApiKeyDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(40, 24, 40, 10);

        EditText groqInput = createDarkEditText("مفتاح Groq API (gsk_...)", storage.getApiKey(StorageManager.KEY_GROQ));
        EditText geminiInput = createDarkEditText("مفتاح Google Gemini API (AIza...)", storage.getApiKey(StorageManager.KEY_GEMINI));
        EditText githubInput = createDarkEditText("مفتاح GitHub Models (github_pat_...)", storage.getApiKey(StorageManager.KEY_GITHUB));

        form.addView(groqInput);
        form.addView(geminiInput);
        form.addView(githubInput);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("🔑 إدارة مفاتيح المزودين")
                .setView(form)
                .setNeutralButton("➕ مزود مخصص", (d, w) -> openModelSelector())
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ وتحديث", (d, w) -> {
                    storage.saveApiKey(StorageManager.KEY_GROQ, groqInput.getText().toString());
                    storage.saveApiKey(StorageManager.KEY_GEMINI, geminiInput.getText().toString());
                    storage.saveApiKey(StorageManager.KEY_GITHUB, githubInput.getText().toString());
                    apiService.fetchAllModels((models, summary) -> {
                        liveModels.clear();
                        liveModels.addAll(models);
                        updateModelSpinnerDisplay();
                        Toast.makeText(this, summary, Toast.LENGTH_LONG).show();
                    });
                })
                .create();
        styleDarkDialog(dialog);
        dialog.show();
    }

    private EditText createDarkEditText(String hint, String value) {
        EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setHint(hint);
        et.setText(value);
        et.setTextColor(Color.WHITE);
        et.setHintTextColor(Color.LTGRAY);
        return et;
    }

    private void showSavedChats() {
        if (savedChats.isEmpty()) {
            Toast.makeText(this, "السجل فارغ حالياً.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] titles = new String[savedChats.size()];
        for (int i = 0; i < savedChats.size(); i++) {
            String t = savedChats.get(i).title;
            titles[i] = (t == null || t.trim().isEmpty()) ? "محادثة محفوظة" : t;
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("📂 السجل (اختر محادثة)")
                .setItems(titles, (d, which) -> showChatOptionsDialog(savedChats.get(which)))
                .setNegativeButton("إغلاق", null)
                .create();
        styleDarkDialog(dialog);
        dialog.show();
    }
    private void showChatOptionsDialog(ChatSession session) {
        String title = (session.title == null || session.title.isEmpty()) ? "محادثة محفوظة" : session.title;
        String[] options = {"📖 فتح المحادثة", "✏️ تغيير الاسم", "🗑️ حذف"};

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(options, (d, action) -> {
                    if (action == 0) {
                        conversationId++;
                        currentChat = session;
                        if (session.selectedModelRaw != null && !session.selectedModelRaw.isEmpty()) {
                            storage.setSelectedModelRaw(session.selectedModelRaw);
                            updateModelSpinnerDisplay();
                        }
                        clearAttachment();
                        storage.setActiveChatId(currentChat.id);
                        renderFullConversation();
                    } else if (action == 1) {
                        promptRenameChat(session);
                    } else if (action == 2) {
                        savedChats.remove(session);
                        storage.persistAllChats(savedChats, currentChat != null ? currentChat.id : "");
                        if (currentChat != null && session.id.equals(currentChat.id)) startNewConversation();
                        Toast.makeText(this, "تم حذف المحادثة.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .create();
        styleDarkDialog(dialog);
        dialog.show();
    }

    private void promptRenameChat(ChatSession session) {
        EditText input = createDarkEditText("اكتب الاسم الجديد للمحادثة", session.title);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("✏️ تغيير اسم المحادثة")
                .setView(input)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ الاسم", (d, w) -> {
                    String newName = input.getText().toString().trim();
                    if (!newName.isEmpty()) {
                        session.title = newName;
                        storage.persistAllChats(savedChats, currentChat != null ? currentChat.id : "");
                        Toast.makeText(this, "تم تغيير الاسم إلى: " + newName, Toast.LENGTH_SHORT).show();
                    }
                })
                .create();
        styleDarkDialog(dialog);
        dialog.show();
    }

    private void promptExportFileName() {
        if (currentChat == null || currentChat.messages.isEmpty()) {
            Toast.makeText(this, "المحادثة فارغة، لا يوجد شيء لحفظه.", Toast.LENGTH_SHORT).show();
            return;
        }
        String defaultName = "DigitAI_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
        EditText input = createDarkEditText("اكتب اسم ملف الوورد", defaultName);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("📄 حفظ كملف وورد (Downloads/DigitAI)")
                .setView(input)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ", (d, w) -> {
                    String rawName = input.getText().toString().trim();
                    if (rawName.isEmpty()) rawName = defaultName;
                    String finalName = rawName;
                    new Thread(() -> {
                        try {
                            String path = DocxExporter.exportChatToDocx(this, finalName, currentChat.messages);
                            runOnUiThread(() -> Toast.makeText(this, "✅ تم الحفظ في:\n" + path, Toast.LENGTH_LONG).show());
                        } catch (Exception e) {
                            runOnUiThread(() -> Toast.makeText(this, "فشل حفظ الملف: " + e.getMessage(), Toast.LENGTH_LONG).show());
                        }
                    }).start();
                })
                .create();
        styleDarkDialog(dialog);
        dialog.show();
    }

    private void showAboutDialog() {
        String aboutText = "📱 تطبيق Digit AI Chat\n\n"
                + "🔹 نبذة عن التطبيق:\n"
                + "تطبيق محادثة ذكي فائق الخفة والسرعة، صُمم للعمل بكفاءة عالية على الهواتف بواجهة مريحة للعين وبدون استهلاك للذاكرة.\n\n"
                + "🔹 طريقة الاستخدام:\n"
                + "1. اضغط على أيقونة المفتاح 🔑 وأدخل مفتاح واحد أو أكثر (Groq أو Gemini أو GitHub Models أو أي مزود خارجي).\n"
                + "2. اختر النموذج المناسب من القائمة العلوية المقسمة (المفضلة، المزودون، النماذج المفردة).\n"
                + "3. اكتب سؤالك أو أرفق صورة أو ملف (PDF / Word / نص) لتحليله فوراً.\n"
                + "4. يمكنك اقتباس أي إجابة للرد عليها أو حفظها في السجل أو تصدير المحادثة كملف Word.";

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("ℹ️ حول تطبيق Digit AI Chat")
                .setMessage(aboutText)
                .setPositiveButton("تم", null)
                .create();
        styleDarkDialog(dialog);
        dialog.show();
    }

    private void styleDarkDialog(AlertDialog dialog) {
        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(android.R.color.black);
            TextView msgView = dialog.findViewById(android.R.id.message);
            if (msgView != null) {
                msgView.setTextColor(Color.parseColor("#FFF59D"));
                msgView.setTextSize(14f);
            }
            if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#FFD54F"));
            if (dialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null)
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(Color.parseColor("#39FF14"));
            if (dialog.getButton(AlertDialog.BUTTON_NEGATIVE) != null)
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.WHITE);
        });
    }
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
            updateModelSpinnerDisplay();
        });
    }

    private void updateModelSpinnerDisplay() {
        String raw = storage.getSelectedModelRaw();
        String label = raw.contains(":") ? raw.substring(raw.indexOf(':') + 1) : raw;

        for (AiModelItem item : liveModels) {
            if (item.rawId.equals(raw)) {
                label = item.group + " · " + item.label;
                break;
            }
        }
        for (AiModelItem item : storage.getSingleModels()) {
            if (item.rawId.equals(raw)) {
                label = "🔹 " + item.label;
                break;
            }
        }

        List<String> singleDisplay = Collections.singletonList(label);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, singleDisplay) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextColor(Color.parseColor("#FFD54F"));
                tv.setTextSize(12.5f);
                tv.setSingleLine(true);
                return tv;
            }
        };
        modelSpinner.setAdapter(adapter);
        MarkdownRenderer.applyDynamicWatermark(chatScroll, raw);
    }

    // --- Chat Lifecycle & Streaming Messaging ---
    private void initChats() {
        savedChats.clear();
        savedChats.addAll(storage.loadAllChats());
        String activeId = storage.getActiveChatId();

        for (ChatSession s : savedChats) {
            if (s.id.equals(activeId)) {
                currentChat = s;
                break;
            }
        }
        if (currentChat == null) {
            if (!savedChats.isEmpty()) {
                currentChat = savedChats.get(0);
            } else {
                startNewConversation();
                return;
            }
        }
        if (currentChat.selectedModelRaw != null && !currentChat.selectedModelRaw.isEmpty()) {
            storage.setSelectedModelRaw(currentChat.selectedModelRaw);
        }
        renderFullConversation();
    }

    private void startNewConversation() {
        conversationId++;
        isGenerating = false;
        sendButton.setEnabled(true);
        ChatSession session = new ChatSession(UUID.randomUUID().toString());
        session.updatedAt = System.currentTimeMillis();
        session.selectedModelRaw = storage.getSelectedModelRaw();
        savedChats.add(0, session);
        currentChat = session;
        clearAttachment();
        storage.persistAllChats(savedChats, currentChat.id);
        renderFullConversation();
    }

    private void renderFullConversation() {
        chatContainer.removeAllViews();
        if (currentChat == null) return;
        for (ChatMessage msg : currentChat.messages) {
            if ("system".equals(msg.role)) continue;
            if ("user".equals(msg.role)) {
                addUserNeonBox(msg.content);
            } else {
                addAssistantNeonBox(msg);
            }
        }
        scrollToBottom();
    }

    private void sendMessage() {
        if (isGenerating) return;
        String prompt = messageInput.getText().toString().trim();
        if (prompt.isEmpty() && pendingAttachment == null) return;

        String mediaB64 = null;
        String mediaMime = null;
        String attachedLabel = "";
        StringBuilder fullPrompt = new StringBuilder(prompt);

        if (pendingAttachment != null) {
            attachedLabel = pendingAttachment.fileName;
            if (pendingAttachment.isImage) {
                mediaB64 = pendingAttachment.base64Data;
                mediaMime = pendingAttachment.mimeType;
                String currentRaw = storage.getSelectedModelRaw();
                if (!currentRaw.contains("robotics-er-2")) {
                    String roboticsRaw = "gemini:" + AppConfig.GEMINI_VISION_DEFAULT;
                    storage.setSelectedModelRaw(roboticsRaw);
                    currentChat.selectedModelRaw = roboticsRaw;
                    updateModelSpinnerDisplay();
                    Toast.makeText(this, "👁️ تم التوجيه البصري التلقائي إلى Gemini Robotics ER 2", Toast.LENGTH_SHORT).show();
                }
            } else if (!pendingAttachment.extractedText.isEmpty()) {
                fullPrompt.append("\n\nمحتوى الملف المرفق (").append(attachedLabel).append("):\n")
                        .append(pendingAttachment.extractedText);
            }
        }

        String finalPrompt = fullPrompt.toString().trim();
        if (finalPrompt.isEmpty()) finalPrompt = "قم بتحليل هذا المرفق بالتفصيل باللغة العربية.";

        String displayPrompt = (mediaB64 == null) ? finalPrompt : finalPrompt + "\n[مرفق: " + attachedLabel + "]";
        if (currentChat.title.isEmpty()) {
            String clean = displayPrompt.replace('\n', ' ');
            currentChat.title = clean.length() > 32 ? clean.substring(0, 32) + "..." : clean;
        }

        String activeModelRaw = storage.getSelectedModelRaw();
        String systemPrompt = (mediaB64 != null || activeModelRaw.contains("robotics-er-2"))
                ? AppConfig.ROBOTICS_VISION_SYSTEM_PROMPT
                : AppConfig.DEFAULT_SYSTEM_PROMPT;

        ChatMessage userMsg = new ChatMessage("user", displayPrompt, "user");
        currentChat.messages.add(userMsg);
        addUserNeonBox(displayPrompt);

        ChatMessage assistantMsg = new ChatMessage("assistant", "✨ جاري التفكير وصياغة الإجابة ● ● ●", activeModelRaw);
        currentChat.messages.add(assistantMsg);
        LinearLayout contentHolder = addAssistantNeonBox(assistantMsg);

        messageInput.setText("");
        clearAttachment();
        isGenerating = true;
        sendButton.setEnabled(false);
        scrollToBottom();

        int reqId = conversationId;
        List<ChatMessage> historySnapshot = new ArrayList<>(currentChat.messages.subList(0, currentChat.messages.size() - 1));

        apiService.sendMessageStream(activeModelRaw, historySnapshot, systemPrompt, mediaB64, mediaMime,
                new AiApiService.StreamCallback() {
                    @Override
                    public void onChunk(String partialText) {
                        if (reqId != conversationId) return;
                        assistantMsg.content = partialText;
                        contentHolder.removeAllViews();
                        MarkdownRenderer.buildFormattedAssistantViews(MainActivity.this, contentHolder, partialText);
                        scrollToBottom();
                    }

                    @Override
                    public void onModelSwitched(String fallbackNotice) {
                        if (reqId != conversationId) return;
                        Toast.makeText(MainActivity.this, fallbackNotice, Toast.LENGTH_LONG).show();
                    }

                    @Override
                    public void onComplete(String fullText) {
                        if (reqId != conversationId) return;
                        isGenerating = false;
                        sendButton.setEnabled(true);
                        assistantMsg.content = fullText.isEmpty() ? "لم يتم استلام رد من النموذج." : fullText;
                        contentHolder.removeAllViews();
                        MarkdownRenderer.buildFormattedAssistantViews(MainActivity.this, contentHolder, assistantMsg.content);
                        currentChat.updatedAt = System.currentTimeMillis();
                        storage.persistAllChats(savedChats, currentChat.id);
                        setControlsHidden(true);
                        scrollToBottom();
                    }

                    @Override
                    public void onError(String errorMessage) {
                        if (reqId != conversationId) return;
                        isGenerating = false;
                        sendButton.setEnabled(true);
                        assistantMsg.content = "⚠️ خطأ: " + errorMessage;
                        contentHolder.removeAllViews();
                        MarkdownRenderer.buildFormattedAssistantViews(MainActivity.this, contentHolder, assistantMsg.content);
                        currentChat.updatedAt = System.currentTimeMillis();
                        storage.persistAllChats(savedChats, currentChat.id);
                        scrollToBottom();
                    }
                });
    }

