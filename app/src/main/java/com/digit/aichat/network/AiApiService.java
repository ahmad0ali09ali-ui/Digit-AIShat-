package com.digit.aichat.network;

import android.os.Handler;
import android.os.Looper;

import com.digit.aichat.config.AppConfig;
import com.digit.aichat.models.AiModelItem;
import com.digit.aichat.models.ChatMessage;
import com.digit.aichat.models.CustomProvider;
import com.digit.aichat.storage.StorageManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Handles all AI API communications:
 * - Live model discovery with strict filtering
 * - Smart URL normalization for custom providers
 * - Real-time Server-Sent Events (SSE) streaming
 * - Context window trimming & 503 auto-fallback recovery
 */
public class AiApiService {

    public interface StreamCallback {
        void onChunk(String partialText);
        void onModelSwitched(String fallbackNotice);
        void onComplete(String fullText);
        void onError(String errorMessage);
    }

    public interface ModelsCallback {
        void onModelsLoaded(List<AiModelItem> models, String statusSummary);
    }

    private final StorageManager storage;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public AiApiService(StorageManager storage) {
        this.storage = storage;
    }

    // --- Smart URL Normalizer for Custom Providers ---
    public static String normalizeBaseUrl(String rawUrl) {
        if (rawUrl == null) return "";
        String url = rawUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        if (url.endsWith("/chat/completions")) {
            url = url.substring(0, url.length() - "/chat/completions".length());
        } else if (url.endsWith("/models")) {
            url = url.substring(0, url.length() - "/models".length());
        }
        if (!url.endsWith("/v1") && !url.contains("/v1/")) {
            url = url + "/v1";
        }
        return url;
    }

    // --- Live Model Discovery & Filtering ---
    public void fetchAllModels(ModelsCallback callback) {
        new Thread(() -> {
            List<AiModelItem> result = new ArrayList<>();
            int activeProviders = 0;

            String groqKey = storage.getApiKey(StorageManager.KEY_GROQ);
            if (!groqKey.isEmpty()) {
                List<AiModelItem> groqModels = fetchGroqModels(groqKey);
                if (!groqModels.isEmpty()) {
                    result.addAll(groqModels);
                    activeProviders++;
                }
            }

            String geminiKey = storage.getApiKey(StorageManager.KEY_GEMINI);
            if (!geminiKey.isEmpty()) {
                List<AiModelItem> geminiModels = fetchGeminiModels(geminiKey);
                if (!geminiModels.isEmpty()) {
                    result.addAll(geminiModels);
                    activeProviders++;
                }
            }

            String githubKey = storage.getApiKey(StorageManager.KEY_GITHUB);
            if (!githubKey.isEmpty()) {
                List<AiModelItem> ghModels = fetchGitHubModels(githubKey);
                if (!ghModels.isEmpty()) {
                    result.addAll(ghModels);
                    activeProviders++;
                }
            }

            List<CustomProvider> customProviders = storage.getCustomProviders();
            for (int i = 0; i < customProviders.size(); i++) {
                CustomProvider cp = customProviders.get(i);
                List<AiModelItem> cpModels = fetchCustomProviderModels(i, cp);
                if (!cpModels.isEmpty()) {
                    result.addAll(cpModels);
                    activeProviders++;
                }
            }

            String summary = "تم تحديث " + result.size() + " نموذج من " + activeProviders + " مزود نشط";
            mainHandler.post(() -> callback.onModelsLoaded(result, summary));
        }).start();
    }

    private List<AiModelItem> fetchGroqModels(String apiKey) {
        List<AiModelItem> list = new ArrayList<>();
        try {
            String jsonStr = httpGet(AppConfig.GROQ_MODELS_URL, "Bearer " + apiKey);
            JSONArray data = new JSONObject(jsonStr).optJSONArray("data");
            if (data != null) {
                for (int i = 0; i < data.length(); i++) {
                    String id = data.getJSONObject(i).optString("id", "");
                    String lower = id.toLowerCase(Locale.US);
                    if (id.isEmpty() || containsBlocked(lower, AppConfig.GROQ_BLOCKED_KEYWORDS)) {
                        continue;
                    }
                    list.add(new AiModelItem("Groq", "groq:" + id, formatModelLabel(id, "Groq"), false));
                }
            }
        } catch (Exception ignored) {}

        if (list.isEmpty()) {
            list.add(new AiModelItem("Groq", "groq:openai/gpt-oss-120b", "GPT-OSS 120B — استدلال عميق فائق السرعة", false));
            list.add(new AiModelItem("Groq", "groq:openai/gpt-oss-20b", "GPT-OSS 20B — سريع وخفيف للمهام اليومية", false));
            list.add(new AiModelItem("Groq", "groq:qwen/qwen3.8-27b", "Qwen 3.8 27B — ممتاز للغة العربية والبرمجة", false));
        }
        return list;
    }
    private List<AiModelItem> fetchGeminiModels(String apiKey) {
        List<AiModelItem> list = new ArrayList<>();
        try {
            String url = AppConfig.GEMINI_BASE_URL + "?key=" + apiKey;
            String jsonStr = httpGet(url, null);
            JSONArray models = new JSONObject(jsonStr).optJSONArray("models");
            if (models != null) {
                for (int i = 0; i < models.length(); i++) {
                    JSONObject m = models.getJSONObject(i);
                    String fullName = m.optString("name", "");
                    String id = fullName.replace("models/", "");
                    String lower = id.toLowerCase(Locale.US);

                    JSONArray methods = m.optJSONArray("supportedGenerationMethods");
                    boolean supportsGenerate = methods != null && methods.toString().contains("generateContent");

                    if (!supportsGenerate || id.isEmpty() || containsBlocked(lower, AppConfig.GEMINI_BLOCKED_KEYWORDS)) {
                        continue;
                    }
                    list.add(new AiModelItem("Gemini", "gemini:" + id, formatGeminiLabel(id), false));
                }
            }
        } catch (Exception ignored) {}

        if (list.isEmpty()) {
            list.add(new AiModelItem("Gemini", "gemini:gemini-robotics-er-2-preview", "Gemini Robotics ER 2 — خبير التحليل البصري والتخطيط المكاني", false));
            list.add(new AiModelItem("Gemini", "gemini:gemini-3.8-flash", "Gemini 3.8 Flash — استجابة فائقة السرعة ومجاني", false));
            list.add(new AiModelItem("Gemini", "gemini:gemini-3.5-flash-lite", "Gemini 3.5 Flash Lite — اقتصادي ومستقر", false));
        }
        return list;
    }

    private List<AiModelItem> fetchGitHubModels(String apiKey) {
        List<AiModelItem> list = new ArrayList<>();
        try {
            String jsonStr = httpGet(AppConfig.GITHUB_MODELS_CATALOG_URL, "Bearer " + apiKey);
            JSONArray arr = new JSONArray(jsonStr);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.getJSONObject(i);
                String id = item.optString("id", "");
                String publisher = item.optString("publisher", "");
                String name = item.optString("name", id);
                if (id.isEmpty()) continue;

                String formattedId = id.contains("/") ? id : (publisher.isEmpty() ? id : publisher + "/" + id);
                String lower = formattedId.toLowerCase(Locale.US);
                if (lower.contains("embed") || lower.contains("tts") || lower.contains("whisper")) continue;

                list.add(new AiModelItem("GitHub Models", "github:" + formattedId, name + " (" + formattedId + ")", false));
            }
        } catch (Exception ignored) {}

        if (list.isEmpty()) {
            list.add(new AiModelItem("GitHub Models", "github:openai/gpt-4o", "GPT-4o — متعدد المهام (GitHub)", false));
            list.add(new AiModelItem("GitHub Models", "github:deepseek/DeepSeek-R1", "DeepSeek R1 — تحليل منطقي وبرمجي", false));
        }
        return list;
    }

    private List<AiModelItem> fetchCustomProviderModels(int index, CustomProvider cp) {
        List<AiModelItem> list = new ArrayList<>();
        String baseUrl = normalizeBaseUrl(cp.baseUrl);
        if (!baseUrl.isEmpty()) {
            try {
                String jsonStr = httpGet(baseUrl + "/models", cp.apiKey.isEmpty() ? null : "Bearer " + cp.apiKey);
                JSONArray data = new JSONObject(jsonStr).optJSONArray("data");
                if (data != null) {
                    for (int i = 0; i < data.length(); i++) {
                        String id = data.getJSONObject(i).optString("id", "");
                        if (!id.isEmpty()) {
                            list.add(new AiModelItem(cp.name, "ext:" + index + ":" + id, id, false));
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        if (list.isEmpty() && cp.manualModelId != null && !cp.manualModelId.trim().isEmpty()) {
            String mId = cp.manualModelId.trim();
            list.add(new AiModelItem(cp.name, "ext:" + index + ":" + mId, mId + " (يدوي)", false));
        }
        return list;
    }

    // --- Streaming Chat Execution with Auto-Fallback ---
    public void sendMessageStream(
            String selectedModelRaw,
            List<ChatMessage> history,
            String systemPrompt,
            String imageBase64,
            String imageMime,
            StreamCallback callback
    ) {
        new Thread(() -> {
            try {
                if (selectedModelRaw.startsWith("gemini:")) {
                    String modelId = selectedModelRaw.substring("gemini:".length());
                    executeGeminiWithFallback(modelId, history, systemPrompt, imageBase64, imageMime, callback);
                } else if (selectedModelRaw.startsWith("groq:")) {
                    String modelId = selectedModelRaw.substring("groq:".length());
                    String key = storage.getApiKey(StorageManager.KEY_GROQ);
                    if (key.isEmpty()) throw new IOException("يرجى إدخال مفتاح Groq API أولاً.");
                    streamOpenAiCompatible(AppConfig.GROQ_CHAT_URL, key, modelId, history, systemPrompt, true, callback);
                } else if (selectedModelRaw.startsWith("github:")) {
                    String modelId = selectedModelRaw.substring("github:".length());
                    String key = storage.getApiKey(StorageManager.KEY_GITHUB);
                    if (key.isEmpty()) throw new IOException("يرجى إدخال مفتاح GitHub Token (بصلاحية models:read) أولاً.");
                    streamOpenAiCompatible(AppConfig.GITHUB_CHAT_URL, key, modelId, history, systemPrompt, false, callback);
                } else if (selectedModelRaw.startsWith("ext:")) {
                    String[] parts = selectedModelRaw.split(":", 3);
                    int idx = Integer.parseInt(parts[1]);
                    String modelId = parts[2];
                    List<CustomProvider> providers = storage.getCustomProviders();
                    if (idx < 0 || idx >= providers.size()) throw new IOException("المزود المخصص غير موجود.");
                    CustomProvider cp = providers.get(idx);
                    String chatUrl = normalizeBaseUrl(cp.baseUrl) + "/chat/completions";
                    streamOpenAiCompatible(chatUrl, cp.apiKey, modelId, history, systemPrompt, false, callback);
                } else {
                    throw new IOException("صيغة النموذج غير معروفة: " + selectedModelRaw);
                }
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError(e.getMessage() != null ? e.getMessage() : "حدث خطأ غير متوقع في الاتصال."));
            }
        }).start();
    }
    private void executeGeminiWithFallback(
            String primaryModel,
            List<ChatMessage> history,
            String systemPrompt,
            String imageBase64,
            String imageMime,
            StreamCallback callback
    ) throws Exception {
        String apiKey = storage.getApiKey(StorageManager.KEY_GEMINI);
        if (apiKey.isEmpty()) throw new IOException("يرجى إدخال مفتاح Google Gemini API أولاً.");

        List<String> candidates = new ArrayList<>();
        candidates.add(primaryModel);
        for (String fb : AppConfig.GEMINI_FALLBACK_MODELS) {
            if (!candidates.contains(fb)) candidates.add(fb);
        }

        Exception lastException = null;
        for (int i = 0; i < candidates.size(); i++) {
            String currentModel = candidates.get(i);
            try {
                if (i > 0) {
                    String notice = "⚡ الخادم مزدحم (503) — تم التحويل تلقائياً إلى: " + currentModel;
                    mainHandler.post(() -> callback.onModelSwitched(notice));
                }
                streamGemini(apiKey, currentModel, history, systemPrompt, imageBase64, imageMime, callback);
                return;
            } catch (HttpStatusException httpEx) {
                lastException = httpEx;
                if (httpEx.statusCode == 503 && i < candidates.size() - 1) {
                    Thread.sleep(900);
                    continue;
                }
                throw httpEx;
            }
        }
        if (lastException != null) throw lastException;
    }

    private void streamGemini(
            String apiKey,
            String modelId,
            List<ChatMessage> history,
            String systemPrompt,
            String imageBase64,
            String imageMime,
            StreamCallback callback
    ) throws Exception {
        String urlStr = AppConfig.GEMINI_BASE_URL + "/" + modelId + ":streamGenerateContent?alt=sse&key=" + apiKey;
        HttpURLConnection conn = openPostConnection(urlStr, null);

        JSONObject payload = new JSONObject();
        JSONObject sysObj = new JSONObject();
        sysObj.put("parts", new JSONArray().put(new JSONObject().put("text", systemPrompt)));
        payload.put("systemInstruction", sysObj);

        JSONArray contents = new JSONArray();
        for (int i = 0; i < history.size(); i++) {
            ChatMessage msg = history.get(i);
            if ("system".equals(msg.role)) continue;
            String geminiRole = "assistant".equals(msg.role) ? "model" : "user";
            JSONArray parts = new JSONArray();
            parts.put(new JSONObject().put("text", msg.content));

            if (i == history.size() - 1 && "user".equals(msg.role) && imageBase64 != null && !imageBase64.isEmpty()) {
                JSONObject inlineData = new JSONObject();
                inlineData.put("mimeType", imageMime != null ? imageMime : "image/jpeg");
                inlineData.put("data", imageBase64);
                parts.put(new JSONObject().put("inlineData", inlineData));
            }
            contents.put(new JSONObject().put("role", geminiRole).put("parts", parts));
        }
        payload.put("contents", contents);

        writeJsonBody(conn, payload.toString());
        int code = conn.getResponseCode();
        if (code != 200) {
            String err = readStream(conn.getErrorStream());
            throw new HttpStatusException(code, parseCleanError(code, err));
        }

        StringBuilder fullResponse = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("data: ")) {
                    String dataJson = line.substring(6).trim();
                    if (dataJson.isEmpty() || "[DONE]".equals(dataJson)) continue;
                    try {
                        JSONObject chunkObj = new JSONObject(dataJson);
                        JSONArray candidates = chunkObj.optJSONArray("candidates");
                        if (candidates != null && candidates.length() > 0) {
                            JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
                            if (content != null) {
                                JSONArray parts = content.optJSONArray("parts");
                                if (parts != null && parts.length() > 0) {
                                    String delta = parts.getJSONObject(0).optString("text", "");
                                    if (!delta.isEmpty()) {
                                        fullResponse.append(delta);
                                        String snapshot = fullResponse.toString();
                                        mainHandler.post(() -> callback.onChunk(snapshot));
                                    }
                                }
                            }
                        }
                    } catch (JSONException ignored) {}
                }
            }
        }
        String finalResult = fullResponse.toString();
        mainHandler.post(() -> callback.onComplete(finalResult));
    }

    private void streamOpenAiCompatible(
            String endpointUrl,
            String apiKey,
            String modelId,
            List<ChatMessage> history,
            String systemPrompt,
            boolean isGroq,
            StreamCallback callback
    ) throws Exception {
        HttpURLConnection conn = openPostConnection(endpointUrl, (apiKey != null && !apiKey.isEmpty()) ? "Bearer " + apiKey : null);

        JSONObject payload = new JSONObject();
        payload.put("model", modelId);
        payload.put("stream", true);
        if (isGroq) {
            payload.put("max_tokens", AppConfig.GROQ_MAX_TOKENS);
        }

        JSONArray messagesArr = new JSONArray();
        messagesArr.put(new JSONObject().put("role", "system").put("content", systemPrompt));

        // Context Window Trimming for Groq (last 6 messages)
        int startIndex = 0;
        if (isGroq && history.size() > AppConfig.GROQ_MAX_HISTORY_MESSAGES) {
            startIndex = history.size() - AppConfig.GROQ_MAX_HISTORY_MESSAGES;
        }
        for (int i = startIndex; i < history.size(); i++) {
            ChatMessage m = history.get(i);
            if ("system".equals(m.role)) continue;
            messagesArr.put(new JSONObject().put("role", m.role).put("content", m.content));
        }
        payload.put("messages", messagesArr);

        writeJsonBody(conn, payload.toString());
        int code = conn.getResponseCode();
        if (code != 200) {
            String err = readStream(conn.getErrorStream());
            throw new HttpStatusException(code, parseCleanError(code, err));
        }

        StringBuilder fullResponse = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("data: ")) {
                    String dataJson = line.substring(6).trim();
                    if ("[DONE]".equals(dataJson)) break;
                    if (dataJson.isEmpty()) continue;
                    try {
                        JSONObject obj = new JSONObject(dataJson);
                        JSONArray choices = obj.optJSONArray("choices");
                        if (choices != null && choices.length() > 0) {
                            JSONObject deltaObj = choices.getJSONObject(0).optJSONObject("delta");
                            if (deltaObj != null) {
                                String content = deltaObj.optString("content", "");
                                if (!content.isEmpty()) {
                                    fullResponse.append(content);
                                    String snapshot = fullResponse.toString();
                                    mainHandler.post(() -> callback.onChunk(snapshot));
                                }
                            }
                        }
                    } catch (JSONException ignored) {}
                }
            }
        }
        String finalResult = fullResponse.toString();
        mainHandler.post(() -> callback.onComplete(finalResult));
    }

    // --- HTTP Helpers ---
    private String httpGet(String urlStr, String authHeader) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(AppConfig.CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(AppConfig.READ_TIMEOUT_MS);
        conn.setRequestProperty("User-Agent", AppConfig.APP_USER_AGENT);
        conn.setRequestProperty("Accept", "application/json");
        if (authHeader != null) conn.setRequestProperty("Authorization", authHeader);

        int code = conn.getResponseCode();
        if (code != 200) throw new IOException("HTTP " + code);
        return readStream(conn.getInputStream());
    }

    private HttpURLConnection openPostConnection(String urlStr, String authHeader) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(AppConfig.CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(AppConfig.READ_TIMEOUT_MS);
        conn.setRequestProperty("User-Agent", AppConfig.APP_USER_AGENT);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("Accept", "text/event-stream, application/json");
        if (authHeader != null) conn.setRequestProperty("Authorization", authHeader);
        return conn;
    }

    private void writeJsonBody(HttpURLConnection conn, String body) throws IOException {
        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.getBytes(StandardCharsets.UTF_8));
        }
    }

    private String readStream(InputStream is) throws IOException {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        }
        return sb.toString();
    }

    private boolean containsBlocked(String target, List<String> blockedList) {
        for (String kw : blockedList) {
            if (target.contains(kw)) return true;
        }
        return false;
    }

    private String formatModelLabel(String id, String provider) {
        if (id.contains("gpt-oss-120b")) return "GPT-OSS 120B — استدلال عميق فائق السرعة";
        if (id.contains("gpt-oss-20b")) return "GPT-OSS 20B — سريع وخفيف للمهام اليومية";
        if (id.contains("qwen3.8")) return "Qwen 3.8 27B — ممتاز للغة العربية والبرمجة";
        return id + " (" + provider + ")";
    }

    private String formatGeminiLabel(String id) {
        if (id.contains("robotics-er-2")) return "Gemini Robotics ER 2 — خبير التحليل البصري والتخطيط المكاني";
        if (id.contains("3.8-flash")) return "Gemini 3.8 Flash — فائق السرعة ومجاني";
        if (id.contains("3.5-flash-lite")) return "Gemini 3.5 Flash Lite — خفيف ومستقر";
        if (id.contains("4-helium")) return "Gemini 4 Helium — استدلال متقدم";
        if (id.contains("4-hydrogen")) return "Gemini 4 Hydrogen — ذكاء شامل وسريع";
        return id + " (Gemini)";
    }

    private String parseCleanError(int code, String rawBody) {
        if (rawBody == null || rawBody.trim().isEmpty()) {
            return "خطأ من الخادم برمز: " + code;
        }
        if (rawBody.trim().startsWith("<")) {
            return "رد غير متوقع من الخادم (HTML " + code + "). تحقق من صحة الرابط أو صلاحيات المفتاح (مثل models:read في GitHub).";
        }
        try {
            JSONObject obj = new JSONObject(rawBody);
            if (obj.has("error")) {
                Object err = obj.get("error");
                if (err instanceof JSONObject) {
                    return "خطأ (" + code + "): " + ((JSONObject) err).optString("message", rawBody);
                }
                return "خطأ (" + code + "): " + err.toString();
            }
        } catch (JSONException ignored) {}
        return "خطأ (" + code + "): " + rawBody;
    }

    private static class HttpStatusException extends IOException {
        final int statusCode;
        HttpStatusException(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }
    }
}
