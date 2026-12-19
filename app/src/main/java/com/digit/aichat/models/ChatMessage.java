package com.digit.aichat.models;

public class ChatMessage {
    public final String role;
    public String content;
    public final String model;

    public ChatMessage(String role, String content, String model) {
        this.role = role;
        this.content = content;
        this.model = model;
    }
}
