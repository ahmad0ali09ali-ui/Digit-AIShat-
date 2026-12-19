package com.digit.aichat.models;

public class AiModelItem {
    public final String group;      // e.g., "Groq", "Gemini", "GitHub Models", Custom Name, or "Single"
    public final String rawId;      // e.g., "groq:openai/gpt-oss-120b", "gemini:gemini-3.8-flash", "ext:0:model"
    public final String label;      // Display title & description
    public final boolean isSingle;  // True if added as a standalone single model

    public AiModelItem(String group, String rawId, String label, boolean isSingle) {
        this.group = group;
        this.rawId = rawId;
        this.label = label;
        this.isSingle = isSingle;
    }
}
