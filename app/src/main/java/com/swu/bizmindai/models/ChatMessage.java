package com.swu.bizmindai.models;

import com.google.firebase.firestore.Exclude;

/** Pesan chat Asisten AI: users/{uid}/chats/{id} */
public class ChatMessage {
    public String sender; // "USER" atau "AI"
    public String message;
    public String tag;
    public long timestamp;

    public ChatMessage() {
    }

    public ChatMessage(String sender, String message, String tag) {
        this.sender = sender;
        this.message = message;
        this.tag = tag;
        this.timestamp = System.currentTimeMillis();
    }

    @Exclude
    public boolean fromUser() {
        return "USER".equals(sender);
    }
}
