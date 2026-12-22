package com.swu.bizmindai.data;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.swu.bizmindai.BuildConfig;
import com.swu.bizmindai.models.Plan;
import com.swu.bizmindai.models.UserProfile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Akun & profil user (users/{uid}). */
public class UserRepository {

    private static UserRepository instance;
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private UserProfile cached;

    public static synchronized UserRepository get() {
        if (instance == null) instance = new UserRepository();
        return instance;
    }

    public FirebaseUser user() {
        return auth.getCurrentUser();
    }

    public String email() {
        FirebaseUser u = auth.getCurrentUser();
        return (u != null && u.getEmail() != null) ? u.getEmail().toLowerCase(Locale.ROOT) : "";
    }

    /** Eksklusif hanya bernilai true jika akun login adalah DEVELOPER_EMAIL yang sudah terverifikasi. */
    public boolean isDeveloper() {
        FirebaseUser u = auth.getCurrentUser();
        return u != null && u.isEmailVerified() && email().equalsIgnoreCase(BuildConfig.DEVELOPER_EMAIL);
    }

    public UserProfile cached() {
        return cached;
    }

    DocumentReference doc() {
        return db.collection("users").document(auth.getCurrentUser().getUid());
    }

    /**
     * Membuat profil awal saat pendaftaran.
     * businessType hanya ditulis satu kali saat akun dibuat dan dikunci permanen setelahnya.
     */
    public void createProfile(String fullName, String businessName, String businessType, String phone, ResultCallback<Void> cb) {
        UserProfile p = new UserProfile();
        p.fullName = fullName;
        p.businessName = businessName;
        if (UserProfile.TYPE_FNB.equalsIgnoreCase(businessType)) {
            p.businessType = UserProfile.TYPE_FNB;
        } else if (UserProfile.TYPE_SERVICE.equalsIgnoreCase(businessType)) {
            p.businessType = UserProfile.TYPE_SERVICE;
        } else {
            p.businessType = UserProfile.TYPE_RETAIL;
        }
        p.phone = phone;
        p.email = email();
        p.plan = Plan.FREE;
        p.createdAt = Timestamp.now();
        doc().set(p)
                .addOnSuccessListener(v -> {
                    cached = p;
                    cb.onSuccess(null);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    public void loadProfile(ResultCallback<UserProfile> cb) {
        doc().get()
                .addOnSuccessListener(snap -> {
                    cached = snap.exists() ? snap.toObject(UserProfile.class) : null;
                    cb.onSuccess(cached);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    /**
     * Memperbarui informasi profil dasar TANPA mengubah businessType (jenis usaha permanen).
     */
    public void updateBasicInfo(String fullName, String businessName, String phone, ResultCallback<Void> cb) {
        Map<String, Object> m = new HashMap<>();
        m.put("fullName", fullName);
        m.put("businessName", businessName);
        m.put("phone", phone);
        doc().update(m)
                .addOnSuccessListener(v -> {
                    if (cached != null) {
                        cached.fullName = fullName;
                        cached.businessName = businessName;
                        cached.phone = phone;
                    }
                    cb.onSuccess(null);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    /** Khusus Developer Dashboard (dijaga oleh firestore.rules isDev()). */
    public void loadAllUsersForDeveloper(ResultCallback<List<UserProfile>> cb) {
        if (!isDeveloper()) {
            cb.onError("Akses ditolak.");
            return;
        }
        db.collection("users").get()
                .addOnSuccessListener(qs -> {
                    List<UserProfile> list = new ArrayList<>();
                    for (QueryDocumentSnapshot d : qs) {
                        list.add(d.toObject(UserProfile.class));
                    }
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    public void signOut() {
        cached = null;
        auth.signOut();
    }
}
