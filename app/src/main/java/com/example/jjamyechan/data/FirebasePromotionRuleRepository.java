package com.example.jjamyechan.data;

import com.example.jjamyechan.PromotionItem;
import com.example.jjamyechan.PromotionRule;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * PromotionRuleRepository 의 Firestore 구현체.
 *
 * - 저장 경로: Firestore "units/{unitCode}/promotionRules/{rank}"
 *   예) units/A7K2QX/promotionRules/corporal
 *       units/A7K2QX/promotionRules/sergeant
 */
public class FirebasePromotionRuleRepository implements PromotionRuleRepository {

    private static final String COLLECTION_UNITS = "units";
    private static final String COLLECTION_RULES = "promotionRules";

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    @Override
    public void loadRules(String unitCode, DataCallback<Map<String, PromotionRule>> callback) {
        if (unitCode == null || unitCode.trim().isEmpty()) {
            notifySuccess(callback, new HashMap<>());
            return;
        }

        db.collection(COLLECTION_UNITS)
                .document(unitCode.trim())
                .collection(COLLECTION_RULES)
                .get()
                .addOnSuccessListener(snapshots -> {
                    Map<String, PromotionRule> result = new HashMap<>();
                    for (QueryDocumentSnapshot doc : snapshots) {
                        result.put(doc.getId(), fromDoc(doc));
                    }
                    notifySuccess(callback, result);
                })
                .addOnFailureListener(e -> notifyFailure(callback, e));
    }

    @Override
    public void saveRule(String unitCode, String rank, PromotionRule rule, DataCallback<Void> callback) {
        if (unitCode == null || unitCode.trim().isEmpty() || rank == null || rule == null) {
            notifySuccess(callback, null);
            return;
        }

        db.collection(COLLECTION_UNITS)
                .document(unitCode.trim())
                .collection(COLLECTION_RULES)
                .document(rank)
                .set(toMap(rule))
                .addOnSuccessListener(unused -> notifySuccess(callback, null))
                .addOnFailureListener(e -> notifyFailure(callback, e));
    }

    // ───────── 직렬화 / 역직렬화 헬퍼 ─────────

    private static Map<String, Object> toMap(PromotionRule rule) {
        Map<String, Object> map = new HashMap<>();
        map.put("mode", rule.getMode());
        map.put("averageThreshold", rule.getAverageThreshold());

        List<Map<String, Object>> itemMaps = new ArrayList<>();
        if (rule.getItems() != null) {
            for (PromotionItem item : rule.getItems()) {
                Map<String, Object> itemMap = new HashMap<>();
                itemMap.put("name", item.getName());
                itemMap.put("inputType", item.getInputType());
                itemMap.put("threshold", item.getThreshold());
                itemMap.put("required", item.isRequired());
                itemMaps.add(itemMap);
            }
        }
        map.put("items", itemMaps);
        return map;
    }

    private static PromotionRule fromDoc(DocumentSnapshot doc) {
        PromotionRule rule = new PromotionRule();
        String mode = doc.getString("mode");
        rule.setMode(mode != null ? mode : "average");

        Long avgThreshold = doc.getLong("averageThreshold");
        rule.setAverageThreshold(avgThreshold != null ? avgThreshold.intValue() : 2);

        List<PromotionItem> items = new ArrayList<>();
        Object rawItems = doc.get("items");
        if (rawItems instanceof List<?>) {
            for (Object entry : (List<?>) rawItems) {
                if (entry instanceof Map<?, ?>) {
                    Map<?, ?> itemMap = (Map<?, ?>) entry;
                    String name = str(itemMap.get("name"), "");
                    String inputType = str(itemMap.get("inputType"), "grade");
                    int threshold = intVal(itemMap.get("threshold"), 2);
                    boolean required = boolVal(itemMap.get("required"), false);
                    items.add(new PromotionItem(name, inputType, threshold, required));
                }
            }
        }
        rule.setItems(items);
        return rule;
    }

    private static String str(Object obj, String def) {
        return obj instanceof String ? (String) obj : def;
    }

    private static int intVal(Object obj, int def) {
        return obj instanceof Number ? ((Number) obj).intValue() : def;
    }

    private static boolean boolVal(Object obj, boolean def) {
        return obj instanceof Boolean ? (Boolean) obj : def;
    }

    private static <T> void notifySuccess(DataCallback<T> callback, T result) {
        if (callback != null) callback.onSuccess(result);
    }

    private static void notifyFailure(DataCallback<?> callback, Exception e) {
        if (callback != null) callback.onFailure(e);
    }
}
