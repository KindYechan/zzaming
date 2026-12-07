package com.example.jjamyechan;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.example.jjamyechan.data.DataCallback;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.HashMap;
import java.util.Map;

public class PushManager {
    private static final String TAG = "LGG";
    private static final String PREF_NAME = "jjam_push_prefs";
    private static final String KEY_ENABLED = "broadcast_alert_enabled";
    private static final String KEY_SUBSCRIBED_UNIT = "subscribed_unit_code";

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    // -설정 화면의 '전파사항 알림' 스위치 상태 읽기 (기본값 true)
    public static boolean isBroadcastEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, true);
    }

    // - 스위치 상태 저장 + 즉시 FCM 토픽 구독/해제 동기화
    public static void setBroadcastEnabled(Context context, boolean enabled) {
        prefs(context).edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply();
        syncSubscription(context);
    }

    // - 현재 유저·부대·스위치 상태에 맞춰 FCM 토픽(unit_부대코드) 구독 상태 맞추기
    public static void syncSubscription(Context context) {
        SharedPreferences sp = prefs(context);
        User user = UserManager.getCurrentUser();

        // 목표 부대코드 계산 (로그인 + 부대 가입 + 알림 스위치 ON 일 때만 값 존재)
        String targetUnit = null;
        if (user != null && user.getUnitCode() != null && isBroadcastEnabled(context)) {
            String trimmed = user.getUnitCode().trim();
            if (!trimmed.isEmpty()) {
                targetUnit = trimmed;
            }
        }

        // 직전까지 구독하고 있던 부대코드
        String currentUnit = sp.getString(KEY_SUBSCRIBED_UNIT, null);

        // 이전 부대가 있고 목표와 달라졌으면 기존 토픽 구독 해제
        if (currentUnit != null && !currentUnit.equals(targetUnit)) {
            FirebaseMessaging.getInstance()
                    .unsubscribeFromTopic("unit_" + currentUnit)
                    .addOnSuccessListener(unused -> Log.d(TAG, "토픽 해제 성공: unit_" + currentUnit))
                    .addOnFailureListener(e -> Log.e(TAG, "토픽 해제 실패", e));
        }

        // 목표 부대가 있으면 해당 토픽 구독
        if (targetUnit != null) {
            final String subscribeUnit = targetUnit;
            FirebaseMessaging.getInstance()
                    .subscribeToTopic("unit_" + subscribeUnit)
                    .addOnSuccessListener(unused -> Log.d(TAG, "토픽 구독 성공: unit_" + subscribeUnit))
                    .addOnFailureListener(e -> Log.e(TAG, "토픽 구독 실패", e));
        }

        // 현재 구독 상태 기록 갱신
        SharedPreferences.Editor editor = sp.edit();
        if (targetUnit == null) {
            editor.remove(KEY_SUBSCRIBED_UNIT);
        } else {
            editor.putString(KEY_SUBSCRIBED_UNIT, targetUnit);
        }
        editor.apply();
    }

    public static void sendBroadcast(String unitCode, String type, String title, String body, DataCallback<Void> callback) {
        if (unitCode == null || unitCode.trim().isEmpty()) {
            if (callback != null) {
                callback.onFailure(new Exception("소속 부대가 없어요"));
            }
            return;
        }

        User user = UserManager.getCurrentUser();
        String senderName = (user != null && user.getName() != null) ? user.getName() : "";

        // 하던 데로 맵에 넣고 set으로 도큐먼트 데이터 넣기
        Map<String, Object> doc = new HashMap<>();
        doc.put("unitCode", unitCode.trim());
        doc.put("type", type);
        doc.put("title", title);
        doc.put("body", body);
        doc.put("sent", false);
        doc.put("senderName", senderName);
        doc.put("createdAt", FieldValue.serverTimestamp());

        FirebaseFirestore.getInstance()
                .collection("broadcasts")
                .add(doc)
                .addOnSuccessListener(docRef -> {
                    Log.d(TAG, "전파 요청 등록 성공: " + docRef.getId());
                    if (callback != null) {
                        callback.onSuccess(null);
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "전파 요청 등록 실패", e);
                    if (callback != null) {
                        callback.onFailure(e);
                    }
                });
    }
}
