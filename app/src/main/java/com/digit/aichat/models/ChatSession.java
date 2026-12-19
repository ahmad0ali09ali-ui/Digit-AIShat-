package com.digit.aichat.models;

import java.util.ArrayList;
import java.util.List;

public class ChatSession {
    public final String id;
    public String title = "";
    public long updatedAt;
    public String selectedModelRaw = "";
    public final List<ChatMessage> messages = new ArrayList<>();

    public ChatSession(String id) {
        this.id = id;
    }
}
