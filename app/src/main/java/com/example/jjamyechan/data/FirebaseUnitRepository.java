package com.example.jjamyechan.data;

import com.example.jjamyechan.AdminRoon;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * UnitRepository 의 Firestore 구현체.
 *
 * - 저장 경로: Firestore "units/{unitCode}"
 * - AdminRoon 의 getFeatures()가 boolean[] 를 반환해 Firestore 자동 직렬화 시 오류가 나므로,
 *   toMap() / fromDoc() 으로 명시적으로 변환해 AdminRoon.java 수정 없이 안전하게 저장
 */
public class FirebaseUnitRepository implements UnitRepository {

    private static final String COLLECTION_UNITS = "units";
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int MAX_CODE_RETRY = 5;

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final Random random = new Random();

    @Override
    public void createUnit(AdminRoon unit, DataCallback<AdminRoon> callback) {
        tryCreateWithUniqueCode(unit, 0, callback);
    }

    private void tryCreateWithUniqueCode(AdminRoon unit, int attempt, DataCallback<AdminRoon> callback) {
        if (attempt >= MAX_CODE_RETRY) {
            notifyFailure(callback, new Exception("부대 코드 생성에 실패했어요. 다시 시도해 주세요"));
            return;
        }

        String candidateCode = generateRandomCode();
        db.collection(COLLECTION_UNITS)
                .document(candidateCode)
                .get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        tryCreateWithUniqueCode(unit, attempt + 1, callback);
                        return;
                    }

                    unit.setUnitCode(candidateCode);
                    unit.setMemberCount(1);

                    db.collection(COLLECTION_UNITS)
                            .document(candidateCode)
                            .set(toMap(unit))
                            .addOnSuccessListener(unused -> notifySuccess(callback, unit))
                            .addOnFailureListener(e -> notifyFailure(callback, e));
                })
                .addOnFailureListener(e -> notifyFailure(callback, e));
    }

    @Override
    public void getUnit(String unitCode, DataCallback<AdminRoon> callback) {
        if (unitCode == null || unitCode.trim().isEmpty()) {
            notifyFailure(callback, new Exception("부대 코드가 비어 있어요"));
            return;
        }

        db.collection(COLLECTION_UNITS)
                .document(unitCode.trim())
                .get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) {
                        notifyFailure(callback, new Exception("행정반 정보를 찾을 수 없어요"));
                        return;
                    }
                    notifySuccess(callback, fromDoc(doc));
                })
                .addOnFailureListener(e -> notifyFailure(callback, e));
    }

    @Override
    public void saveUnit(AdminRoon unit, DataCallback<Void> callback) {
        if (unit == null || unit.getUnitCode() == null) {
            notifyFailure(callback, new Exception("저장할 행정반 코드가 없어요"));
            return;
        }

        db.collection(COLLECTION_UNITS)
                .document(unit.getUnitCode())
                .set(toMap(unit))
                .addOnSuccessListener(unused -> notifySuccess(callback, null))
                .addOnFailureListener(e -> notifyFailure(callback, e));
    }

    /**
     * 여러 대원이 동시에 가입/탈퇴해도 인원 수가 꼬이지 않도록 서버에서 원자적으로 증감시키는 헬퍼.
     * 예) 가입 시 delta = +1, 탈퇴 시 delta = -1
     */
    public void incrementMemberCount(String unitCode, int delta, DataCallback<Void> callback) {
        if (unitCode == null || unitCode.trim().isEmpty()) {
            notifySuccess(callback, null);
            return;
        }

        db.collection(COLLECTION_UNITS)
                .document(unitCode.trim())
                .update("memberCount", FieldValue.increment(delta))
                .addOnSuccessListener(unused -> notifySuccess(callback, null))
                .addOnFailureListener(e -> notifyFailure(callback, e));
    }

    // ───────── 내부 헬퍼 ─────────

    private String generateRandomCode() {
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }

    private static Map<String, Object> toMap(AdminRoon unit) {
        boolean[] features = unit.getFeatures();
        Map<String, Object> map = new HashMap<>();
        map.put("unitCode", unit.getUnitCode());
        map.put("unitName", unit.getUnitName());
        map.put("nickname", unit.getNickname());
        map.put("unitType", unit.getUnitType());
        map.put("description", unit.getDescription());
        map.put("editPermission", unit.getEditPermission());
        map.put("ownerId", unit.getOwnerId());
        map.put("useCalendar", features[0]);
        map.put("useQuest", features[1]);
        map.put("usePromotion", features[2]);
        map.put("useNotice", features[3]);
        map.put("useBroadcast", features[4]);
        map.put("useLetter", features[5]);
        map.put("memberCount", unit.getMemberCount());
        map.put("activityLog", unit.isActivityLog());
        return map;
    }

    private static AdminRoon fromDoc(DocumentSnapshot doc) {
        AdminRoon unit = new AdminRoon(
                doc.getString("unitName"),
                doc.getString("nickname"),
                doc.getString("unitType"),
                doc.getString("description"),
                doc.getString("editPermission"),
                doc.getString("ownerId"),
                getBool(doc, "useCalendar", true),
                getBool(doc, "useQuest", true),
                getBool(doc, "usePromotion", true),
                getBool(doc, "useNotice", true),
                getBool(doc, "useBroadcast", true),
                getBool(doc, "useLetter", true)
        );
        String code = doc.getString("unitCode");
        unit.setUnitCode(code != null ? code : doc.getId());

        Long count = doc.getLong("memberCount");
        unit.setMemberCount(count != null ? count.intValue() : 1);
        unit.setActivityLog(getBool(doc, "activityLog", false));
        return unit;
    }

    private static boolean getBool(DocumentSnapshot doc, String field, boolean defaultValue) {
        Boolean value = doc.getBoolean(field);
        return value != null ? value : defaultValue;
    }

    private static <T> void notifySuccess(DataCallback<T> callback, T result) {
        if (callback != null) callback.onSuccess(result);
    }

    private static void notifyFailure(DataCallback<?> callback, Exception e) {
        if (callback != null) callback.onFailure(e);
    }
}
