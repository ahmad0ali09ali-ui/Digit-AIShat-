package com.digit.aichat.models;

public class CustomProvider {
    public final String name;
    public final String baseUrl;
    public final String apiKey;
    public final String manualModelId;

    public CustomProvider(String name, String baseUrl, String apiKey, String manualModelId) {
        this.name = name;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.manualModelId = manualModelId;
    }
}
