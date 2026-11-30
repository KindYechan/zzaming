package com.example.jjamyechan.data;

import android.content.Context;

import com.example.jjamyechan.User;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * UserRepository 의 Firebase(Auth + Firestore) 구현체.
 *
 * - 인증: FirebaseAuth (이메일/비밀번호 로그인)
 *   ※ 현재 화면이 일반 아이디("test")를 받을 수도 있으므로 '@'가 없으면 내부적으로 "@zzaming.app"을 붙여 인증
 * - 프로필 저장 경로: Firestore "users/{uid}"
 * - 로그인 유지 캐시: LocalStore("jjam_firebase_user_cache")에 마지막 User 객체를 캐시해서
 *   JjamApp.onCreate()의 동기 getSavedLoginUser() 호출에서도 즉시 로그인 상태를 복원
 */
public class FirebaseUserRepository implements UserRepository {

    private static final String COLLECTION_USERS = "users";
    private static final String CACHE_PREF_NAME = "jjam_firebase_user_cache";
    private static final String CACHE_KEY_USER = "cached_user";
    private static final String AUTO_EMAIL_DOMAIN = "@zzaming.app";

    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final LocalStore cache;

    public FirebaseUserRepository(Context context) {
        this.cache = new LocalStore(context.getApplicationContext(), CACHE_PREF_NAME);
    }

    @Override
    public void signup(User user, String password, DataCallback<User> callback) {
        String authEmail = toAuthEmail(user.getEmail());

        auth.createUserWithEmailAndPassword(authEmail, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser fbUser = authResult.getUser();
                    if (fbUser == null) {
                        notifyFailure(callback, new Exception("회원가입 사용자 정보를 가져오지 못했어요"));
                        return;
                    }

                    String uid = fbUser.getUid();
                    db.collection(COLLECTION_USERS)
                            .document(uid)
                            .set(toMap(user))
                            .addOnSuccessListener(unused -> {
                                cache.put(CACHE_KEY_USER, user);
                                notifySuccess(callback, user);
                            })
                            .addOnFailureListener(e -> notifyFailure(callback, e));
                })
                .addOnFailureListener(e -> {
                    if (e instanceof FirebaseAuthUserCollisionException) {
                        notifyFailure(callback, new DuplicateException());
                    } else if (e instanceof FirebaseAuthWeakPasswordException) {
                        notifyFailure(callback, new Exception("비밀번호는 6자리 이상 입력해 주세요"));
                    } else {
                        notifyFailure(callback, e);
                    }
                });
    }

    @Override
    public void login(String email, String password, DataCallback<User> callback) {
        String authEmail = toAuthEmail(email);

        auth.signInWithEmailAndPassword(authEmail, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser fbUser = authResult.getUser();
                    if (fbUser == null) {
                        notifyFailure(callback, new Exception("로그인 사용자 정보를 가져오지 못했어요"));
                        return;
                    }

                    db.collection(COLLECTION_USERS)
                            .document(fbUser.getUid())
                            .get()
                            .addOnSuccessListener(doc -> {
                                if (!doc.exists()) {
                                    notifyFailure(callback, new Exception("서버에 저장된 유저 프로필이 없어요"));
                                    return;
                                }
                                User user = fromDoc(doc);
                                cache.put(CACHE_KEY_USER, user);
                                notifySuccess(callback, user);
                            })
                            .addOnFailureListener(e -> notifyFailure(callback, e));
                })
                .addOnFailureListener(e -> notifyFailure(callback, e));
    }

    @Override
    public void saveUser(User user, DataCallback<Void> callback) {
        FirebaseUser fbUser = auth.getCurrentUser();
        if (fbUser == null) {
            notifyFailure(callback, new Exception("로그인 상태가 아니에요"));
            return;
        }

        // 로컬 캐시 먼저 갱신 (앱 재시작 시에도 최신값 유지)
        cache.put(CACHE_KEY_USER, user);

        db.collection(COLLECTION_USERS)
                .document(fbUser.getUid())
                .set(toMap(user))
                .addOnSuccessListener(unused -> notifySuccess(callback, null))
                .addOnFailureListener(e -> notifyFailure(callback, e));
    }

    @Override
    public User getSavedLoginUser() {
        if (auth.getCurrentUser() == null) {
            cache.remove(CACHE_KEY_USER);
            return null;
        }
        return cache.get(CACHE_KEY_USER, User.class);
    }

    /**
     * 앱 시작 시 캐시로 먼저 로그인 복원한 뒤, 백그라운드에서 Firestore 최신 유저 정보를 다시 동기화할 때 호출.
     */
    public void refreshCurrentUser(DataCallback<User> callback) {
        FirebaseUser fbUser = auth.getCurrentUser();
        if (fbUser == null) {
            notifySuccess(callback, null);
            return;
        }

        db.collection(COLLECTION_USERS)
                .document(fbUser.getUid())
                .get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        User fresh = fromDoc(doc);
                        cache.put(CACHE_KEY_USER, fresh);
                        notifySuccess(callback, fresh);
                    } else {
                        notifySuccess(callback, getSavedLoginUser());
                    }
                })
                .addOnFailureListener(e -> notifyFailure(callback, e));
    }

    @Override
    public void logout() {
        auth.signOut();
        cache.remove(CACHE_KEY_USER);
    }

    // ───────── 내부 헬퍼 ─────────

    private static String toAuthEmail(String idOrEmail) {
        if (idOrEmail == null) return "";
        String trimmed = idOrEmail.trim().toLowerCase(Locale.ROOT);
        if (trimmed.contains("@")) {
            return trimmed;
        }
        return trimmed + AUTO_EMAIL_DOMAIN;
    }

    /**
     * User 클래스에 getLeftDays(), getServiceProgress() 같은 계산용 getter 가 많아서
     * Firestore 자동 직렬화 대신 필요한 필드만 명시적으로 Map 으로 변환해요.
     */
    private static Map<String, Object> toMap(User user) {
        Map<String, Object> map = new HashMap<>();
        map.put("email", user.getEmail());
        map.put("name", user.getName());
        map.put("memberType", user.getMemberType());
        map.put("rank", user.getRank());
        map.put("enlistmentDate", user.getEnlistmentDate());
        map.put("dischargeDate", user.getDischargeDate());
        map.put("unitCode", user.getUnitCode());
        map.put("role", user.getRole());
        map.put("pfcDate", user.getPfcDate());
        map.put("corporalDate", user.getCorporalDate());
        map.put("sergeantDate", user.getSergeantDate());
        return map;
    }

    private static User fromDoc(DocumentSnapshot doc) {
        User user = new User(
                doc.getString("email"),
                doc.getString("name"),
                doc.getString("memberType"),
                doc.getString("rank"),
                doc.getString("enlistmentDate"),
                doc.getString("dischargeDate")
        );
        user.setUnitCode(doc.getString("unitCode"));
        user.setRole(doc.getString("role"));
        user.setPfcDate(doc.getString("pfcDate"));
        user.setCorporalDate(doc.getString("corporalDate"));
        user.setSergeantDate(doc.getString("sergeantDate"));
        return user;
    }

    private static <T> void notifySuccess(DataCallback<T> callback, T result) {
        if (callback != null) callback.onSuccess(result);
    }

    private static void notifyFailure(DataCallback<?> callback, Exception e) {
        if (callback != null) callback.onFailure(e);
    }
}
