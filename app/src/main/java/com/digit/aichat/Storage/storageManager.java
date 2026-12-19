package com.digit.aichat.storage;

import android.content.Context;
import android.content.SharedPreferences;

import com.digit.aichat.models.AiModelItem;
import com.digit.aichat.models.ChatMessage;
import com.digit.aichat.models.ChatSession;
import com.digit.aichat.models.CustomProvider;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Handles all local persistence using SharedPreferences.
 */
public class StorageManager {

    private static final String PREFS_NAME = "api_keys";
    public static final String KEY_GROQ = "groq_api_key";
    public static final String KEY_GEMINI = "gemini_api_key";
    public static final String KEY_GITHUB = "github_api_key";

    private static final String KEY_CUSTOM_PROVIDERS = "custom_providers_json";
    private static final String KEY_SINGLE_MODELS = "single_models_json";
    private static final String KEY_FAVORITE_MODELS = "favorite_models_json";
    private static final String KEY_SELECTED_MODEL_RAW = "selected_model_raw";
    private static final String KEY_CHAT_HISTORY = "chat_history";
    private static final String KEY_ACTIVE_CHAT = "active_chat_id";

    private final SharedPreferences prefs;

    public StorageManager(Context context) {
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    // --- API Keys ---
    public String getApiKey(String providerKey) {
        return prefs.getString(providerKey, "").trim();
    }

    public void saveApiKey(String providerKey, String value) {
        prefs.edit().putString(providerKey, value == null ? "" : value.trim()).apply();
    }

    public boolean hasProviderKey(String providerName) {
        if ("Groq".equalsIgnoreCase(providerName)) return !getApiKey(KEY_GROQ).isEmpty();
        if ("Gemini".equalsIgnoreCase(providerName)) return !getApiKey(KEY_GEMINI).isEmpty();
        if ("GitHub Models".equalsIgnoreCase(providerName)) return !getApiKey(KEY_GITHUB).isEmpty();
        for (CustomProvider cp : getCustomProviders()) {
            if (cp.name.equalsIgnoreCase(providerName) && !cp.apiKey.isEmpty()) return true;
        }
        return false;
    }

    // --- Selected Model ---
    public String getSelectedModelRaw() {
        return prefs.getString(KEY_SELECTED_MODEL_RAW, "groq:openai/gpt-oss-120b");
    }

    public void setSelectedModelRaw(String rawId) {
        prefs.edit().putString(KEY_SELECTED_MODEL_RAW, rawId).apply();
    }

    // --- Favorite / Starred Models ---
    public Set<String> getFavoriteModelIds() {
        Set<String> set = new LinkedHashSet<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_FAVORITE_MODELS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                set.add(arr.getString(i));
            }
        } catch (JSONException ignored) {}
        return set;
    }

    public boolean isFavorite(String rawId) {
        return getFavoriteModelIds().contains(rawId);
    }

    public void toggleFavorite(String rawId) {
        Set<String> set = getFavoriteModelIds();
        if (set.contains(rawId)) {
            set.remove(rawId);
        } else {
            set.add(rawId);
        }
        JSONArray arr = new JSONArray();
        for (String id : set) arr.put(id);
        prefs.edit().putString(KEY_FAVORITE_MODELS, arr.toString()).apply();
    }

    // --- Custom Providers ---
    public List<CustomProvider> getCustomProviders() {
        List<CustomProvider> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_PROVIDERS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new CustomProvider(
                        o.optString("name", "مزود مخصص"),
                        o.optString("url", ""),
                        o.optString("key", ""),
                        o.optString("modelId", "")
                ));
            }
        } catch (JSONException ignored) {}
        return list;
    }

    public void addCustomProvider(CustomProvider provider) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_PROVIDERS, "[]"));
            JSONObject obj = new JSONObject();
            obj.put("name", provider.name);
            obj.put("url", provider.baseUrl);
            obj.put("key", provider.apiKey);
            obj.put("modelId", provider.manualModelId);
            arr.put(obj);
            prefs.edit().putString(KEY_CUSTOM_PROVIDERS, arr.toString()).apply();
        } catch (JSONException ignored) {}
    }

    // --- Standalone Single Models ---
    public List<AiModelItem> getSingleModels() {
        List<AiModelItem> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_SINGLE_MODELS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String rawId = o.optString("rawId", "");
                String label = o.optString("label", rawId);
                if (!rawId.isEmpty()) {
                    list.add(new AiModelItem("نماذج مفردة", rawId, label, true));
                }
            }
        } catch (JSONException ignored) {}
        return list;
    }

    public void addSingleModel(String rawId, String label) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_SINGLE_MODELS, "[]"));
            JSONObject obj = new JSONObject();
            obj.put("rawId", rawId);
            obj.put("label", label);
            arr.put(obj);
            prefs.edit().putString(KEY_SINGLE_MODELS, arr.toString()).apply();
        } catch (JSONException ignored) {}
    }

    // --- Chat History ---
    public List<ChatSession> loadAllChats() {
        List<ChatSession> list = new ArrayList<>();
        try {
            JSONArray history = new JSONArray(prefs.getString(KEY_CHAT_HISTORY, "[]"));
            for (int i = 0; i < history.length(); i++) {
                JSONObject saved = history.getJSONObject(i);
                ChatSession session = new ChatSession(saved.getString("id"));
                session.title = saved.optString("title", "");
                session.updatedAt = saved.optLong("updatedAt", 0);
                session.selectedModelRaw = saved.optString("selectedModelRaw", "");
                JSONArray savedMessages = saved.optJSONArray("messages");
                if (savedMessages != null) {
                    for (int j = 0; j < savedMessages.length(); j++) {
                        JSONObject m = savedMessages.getJSONObject(j);
                        session.messages.add(new ChatMessage(
                                m.getString("role"),
                                m.getString("content"),
                                m.optString("model", "")));
                    }
                }
                list.add(session);
            }
        } catch (JSONException ignored) {}
        return list;
    }

    public void persistAllChats(List<ChatSession> chats, String activeChatId) {
        JSONArray history = new JSONArray();
        try {
            for (ChatSession saved : chats) {
                JSONObject item = new JSONObject();
                item.put("id", saved.id);
                item.put("title", saved.title);
                item.put("updatedAt", saved.updatedAt);
                item.put("selectedModelRaw", saved.selectedModelRaw);
                JSONArray savedMessages = new JSONArray();
                for (ChatMessage m : saved.messages) {
                    savedMessages.put(new JSONObject()
                            .put("role", m.role)
                            .put("content", m.content)
                            .put("model", m.model));
                }
                item.put("messages", savedMessages);
                history.put(item);
            }
            prefs.edit()
                    .putString(KEY_CHAT_HISTORY, history.toString())
                    .putString(KEY_ACTIVE_CHAT, activeChatId)
                    .apply();
        } catch (JSONException ignored) {}
    }

    public String getActiveChatId() {
        return prefs.getString(KEY_ACTIVE_CHAT, "");
    }

    public void setActiveChatId(String id) {
        prefs.edit().putString(KEY_ACTIVE_CHAT, id).apply();
    }
}
