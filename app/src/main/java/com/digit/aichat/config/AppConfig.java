package com.digit.aichat.config;

import java.util.Arrays;
import java.util.List;

/**
 * Centralized configuration file for DigitAI Chat.
 * Buyers and developers can customize endpoints, default models,
 * timeouts, and filtering rules from this single file.
 */
public final class AppConfig {

    private AppConfig() {}

    // App Metadata
    public static final String APP_USER_AGENT = "DigitAIChat/2.0";
    public static final String EXPORT_FOLDER_NAME = "DigitAI";

    // Network Timeouts (in milliseconds)
    public static final int CONNECT_TIMEOUT_MS = 20000;
    public static final int READ_TIMEOUT_MS = 60000; // 60s for deep reasoning models

    // Context & Attachment Limits
    public static final int GROQ_MAX_HISTORY_MESSAGES = 6;
    public static final int GROQ_MAX_TOKENS = 2048;
    public static final int MAX_ATTACHMENT_CHARS = 18000;
    public static final int MAX_IMAGE_DIMENSION = 1024;
    public static final int MAX_VIDEO_BYTES = 8 * 1024 * 1024; // 8 MB

    // Provider Endpoints (Split with + to prevent copy/paste truncation)
    private static final String HTTPS = "https" + "://";

    public static final String GROQ_BASE_URL = HTTPS + "api." + "groq" + ".com/openai/v1";
    public static final String GROQ_MODELS_URL = GROQ_BASE_URL + "/models";
    public static final String GROQ_CHAT_URL = GROQ_BASE_URL + "/chat/completions";

    public static final String GEMINI_BASE_URL = HTTPS + "generativelanguage." + "googleapis" + ".com/v1beta/models";

    public static final String GITHUB_MODELS_CATALOG_URL = HTTPS + "models." + "github" + ".ai/catalog/models";
    public static final String GITHUB_CHAT_URL = HTTPS + "models." + "github" + ".ai/inference/chat/completions";

    // Fallback Chain for Gemini 503 High Demand
    public static final String GEMINI_VISION_DEFAULT = "gemini-robotics-er-2-preview";
    public static final List<String> GEMINI_FALLBACK_MODELS = Arrays.asList(
            "gemini-robotics-er-2-preview",
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite"
    );

    // Groq Blocked Keywords (Non-text / Audio / Guard models)
    public static final List<String> GROQ_BLOCKED_KEYWORDS = Arrays.asList(
            "orpheus", "whisper", "tts", "guard", "embed"
    );

    // Gemini Free-Tier Blocked Keywords (Deprecated, Quota-0, Media/Audio models)
    public static final List<String> GEMINI_BLOCKED_KEYWORDS = Arrays.asList(
            "pro", "carbon", "neon", "argon", "2.5", "2.0",
            "nano-banana", "image", "imagen", "tts", "audio",
            "live", "transcribe", "lyria", "omni", "genie",
            "computer-use", "embedding", "aqa"
    );

    // System Prompts
    public static final String DEFAULT_SYSTEM_PROMPT =
            "أجب باللغة العربية بأسلوب منظم وواضح. يُمنع منعاً باتاً اختراع أو تخمين روابط صور خارجية أو أكواد HTML للصور.";

    public static final String ROBOTICS_VISION_SYSTEM_PROMPT =
            "أنت خبير تحليل بصري وتخطيط مكاني (Gemini Robotics ER). حلل الصورة بدقة هندسية، اقرأ القياسات والأرقام بوضوح، وحدد مواقع العناصر والعلاقات المكانية، وقدم خطوات عملية مرتبة باللغة العربية.";
}
 
