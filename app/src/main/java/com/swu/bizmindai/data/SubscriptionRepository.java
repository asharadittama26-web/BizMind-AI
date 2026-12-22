package com.swu.bizmindai.data;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.WriteBatch;
import com.swu.bizmindai.models.Plan;
import com.swu.bizmindai.models.SubscriptionRequest;
import com.swu.bizmindai.models.UserProfile;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Alur langganan:
 * 1. User mengajukan paket  -> subscription_requests (PENDING) + email ke developer.
 * 2. Developer membuat kode -> activation_codes/{kode} untuk email user tsb.
 * 3. User memasukkan kode   -> paket aktif (kode hanya bisa dipakai sekali).
 */
public class SubscriptionRepository {

    private static SubscriptionRepository instance;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final SecureRandom random = new SecureRandom();

    public static synchronized SubscriptionRepository get() {
        if (instance == null) instance = new SubscriptionRepository();
        return instance;
    }

    // ================= Sisi user =================

    public void submitRequest(String plan, ResultCallback<Void> cb) {
        UserRepository users = UserRepository.get();
        UserProfile p = users.cached();
        Map<String, Object> m = new HashMap<>();
        m.put("uid", users.user().getUid());
        m.put("email", users.email());
        m.put("fullName", p != null ? p.fullName : "");
        m.put("businessName", p != null ? p.businessName : "");
        m.put("plan", plan);
        m.put("status", "PENDING");
        m.put("createdAt", Timestamp.now());
        db.collection("subscription_requests").add(m)
                .addOnSuccessListener(r -> cb.onSuccess(null))
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    /** Permintaan terakhir milik user (null jika belum pernah mengajukan). */
    public void loadMyLatestRequest(ResultCallback<SubscriptionRequest> cb) {
        db.collection("subscription_requests")
                .whereEqualTo("uid", UserRepository.get().user().getUid())
                .get()
                .addOnSuccessListener(qs -> {
                    SubscriptionRequest latest = null;
                    for (QueryDocumentSnapshot d : qs) {
                        SubscriptionRequest r = d.toObject(SubscriptionRequest.class);
                        r.id = d.getId();
                        if (latest == null || (r.createdAt != null && latest.createdAt != null
                                && r.createdAt.compareTo(latest.createdAt) > 0)) {
                            latest = r;
                        }
                    }
                    cb.onSuccess(latest);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    public void redeemCode(String rawCode, ResultCallback<String> cb) {
        String code = rawCode.trim().toUpperCase(Locale.ROOT);
        UserRepository users = UserRepository.get();
        String uid = users.user().getUid();
        DocumentReference codeRef = db.collection("activation_codes").document(code);

        codeRef.get()
                .addOnSuccessListener(snap -> {
                    if (!snap.exists()) {
                        cb.onError("Kode aktivasi tidak valid.");
                        return;
                    }
                    Boolean used = snap.getBoolean("used");
                    String plan = snap.getString("plan");
                    Long days = snap.getLong("durationDays");
                    if (Boolean.TRUE.equals(used)) {
                        cb.onError("Kode ini sudah pernah dipakai.");
                        return;
                    }
                    if (plan == null) {
                        cb.onError("Kode aktivasi tidak valid.");
                        return;
                    }
                    int d = days != null ? days.intValue() : Plan.DURATION_DAYS;
                    Timestamp expires = new Timestamp(new Date(System.currentTimeMillis() + d * 86_400_000L));

                    Map<String, Object> userUpdate = new HashMap<>();
                    userUpdate.put("plan", plan);
                    userUpdate.put("planExpiresAt", expires);
                    userUpdate.put("activationCode", code);

                    Map<String, Object> codeUpdate = new HashMap<>();
                    codeUpdate.put("used", true);
                    codeUpdate.put("usedBy", uid);
                    codeUpdate.put("usedAt", FieldValue.serverTimestamp());

                    WriteBatch batch = db.batch();
                    batch.update(users.doc(), userUpdate);
                    batch.update(codeRef, codeUpdate);
                    batch.commit()
                            .addOnSuccessListener(v -> {
                                UserProfile p = users.cached();
                                if (p != null) {
                                    p.plan = plan;
                                    p.planExpiresAt = expires;
                                    p.activationCode = code;
                                }
                                cb.onSuccess(plan);
                            })
                            .addOnFailureListener(e -> cb.onError("Gagal mengaktifkan: " + BizUtils.readable(e)));
                })
                // Kode milik email lain / tidak ada -> ditolak oleh rules
                .addOnFailureListener(e -> cb.onError("Kode aktivasi tidak valid untuk akun ini."));
    }

    // ================= Sisi developer (admin) =================

    public void loadPendingRequests(ResultCallback<List<SubscriptionRequest>> cb) {
        db.collection("subscription_requests")
                .whereEqualTo("status", "PENDING")
                .get()
                .addOnSuccessListener(qs -> {
                    List<SubscriptionRequest> list = new ArrayList<>();
                    for (QueryDocumentSnapshot d : qs) {
                        SubscriptionRequest r = d.toObject(SubscriptionRequest.class);
                        r.id = d.getId();
                        list.add(r);
                    }
                    Collections.sort(list, (a, b) -> {
                        if (a.createdAt == null || b.createdAt == null) return 0;
                        return a.createdAt.compareTo(b.createdAt);
                    });
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    /** Membuat kode aktivasi. requestId boleh null (kode manual). Hasil: kode. */
    public void createActivationCode(String email, String plan, String requestId, ResultCallback<String> cb) {
        String code = generateCode();
        Map<String, Object> m = new HashMap<>();
        m.put("email", email.trim().toLowerCase(Locale.ROOT));
        m.put("plan", plan);
        m.put("durationDays", Plan.DURATION_DAYS);
        m.put("used", false);
        m.put("createdAt", Timestamp.now());
        if (requestId != null) m.put("requestId", requestId);

        WriteBatch batch = db.batch();
        batch.set(db.collection("activation_codes").document(code), m);
        if (requestId != null) {
            Map<String, Object> req = new HashMap<>();
            req.put("status", "CODE_SENT");
            req.put("code", code);
            batch.update(db.collection("subscription_requests").document(requestId), req);
        }
        batch.commit()
                .addOnSuccessListener(v -> cb.onSuccess(code))
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    public void rejectRequest(String requestId, ResultCallback<Void> cb) {
        db.collection("subscription_requests").document(requestId)
                .update("status", "REJECTED")
                .addOnSuccessListener(v -> cb.onSuccess(null))
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    /** Format BZM-XXXX-XXXX tanpa huruf yang mirip (0/O, 1/I). */
    private String generateCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder("BZM-");
        for (int i = 0; i < 8; i++) {
            if (i == 4) sb.append('-');
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
