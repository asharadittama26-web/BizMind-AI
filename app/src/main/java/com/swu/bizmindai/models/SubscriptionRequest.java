package com.swu.bizmindai.models;

import com.google.firebase.Timestamp;

/** Permintaan langganan: subscription_requests/{id} */
public class SubscriptionRequest {
    public String id;
    public String uid;
    public String email;
    public String fullName;
    public String businessName;
    public String plan;
    public String status; // PENDING, CODE_SENT, REJECTED
    public String code;
    public Timestamp createdAt;

    public SubscriptionRequest() {
    }
}
