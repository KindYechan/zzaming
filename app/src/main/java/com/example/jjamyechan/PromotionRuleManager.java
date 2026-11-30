package com.example.jjamyechan;

import com.example.jjamyechan.data.DataCallback;
import com.example.jjamyechan.data.DataProvider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class PromotionRuleManager {
    // 계급 → 규칙 (지금 로그인한 사람의 행정반 것)
    private static final HashMap<String, PromotionRule> rules = new HashMap<>();
    // rules 가 어느 행정반 것인지. 다른 행정반이 되면 저장소에서 다시 읽어요
    private static String loadedUnit = null;
    private static boolean loaded = false;

    // [병합 시 추가] 규칙은 행정반마다 저장소(나중에는 서버)에 저장돼요
    private static String currentUnit() {
        User user = UserManager.getCurrentUser();
        return (user == null) ? null : user.getUnitCode();
    }

    /**
     * [서버 연동] 서버에서 현재 행정반의 진급 규칙을 비동기로 먼저 불러온 뒤 callback 을 실행해요.
     * 이미 같은 행정반 규칙을 불러왔다면 즉시 callback.onSuccess(null) 을 호출해요.
     */
    public static void ensureLoaded(DataCallback<Void> callback) {
        String unit = currentUnit();
        if (loaded && Objects.equals(unit, loadedUnit)) {
            if (callback != null) callback.onSuccess(null);
            return;
        }

        rules.clear();
        DataProvider.promotionRules().loadRules(unit, new DataCallback<Map<String, PromotionRule>>() {
            @Override
            public void onSuccess(Map<String, PromotionRule> result) {
                rules.clear();
                if (result != null) {
                    rules.putAll(result);
                }
                loadedUnit = unit;
                loaded = true;
                if (callback != null) callback.onSuccess(null);
            }

            @Override
            public void onFailure(Exception e) {
                loadedUnit = unit;
                loaded = false;
                if (callback != null) callback.onFailure(e);
            }
        });
    }

    /** 다른 부대로 바뀌거나 로그아웃 시 캐시 초기화 */
    public static void invalidateCache() {
        loaded = false;
        loadedUnit = null;
        rules.clear();
    }

    // 계급의 규칙 가져오기 (없으면 기본 규칙을 만들어 보관)
    public static PromotionRule getRule(String rank) {
        PromotionRule rule = rules.get(rank);
        if (rule == null) {
            rule = makeDefaultRule(rank);
            rules.put(rank, rule);
        }
        return rule;
    }

    public static void saveRule(String rank, PromotionRule rule) {
        String unit = currentUnit();
        rules.put(rank, rule);
        loadedUnit = unit;
        loaded = true;
        DataProvider.promotionRules().saveRule(unit, rank, rule, null);
    }

    // 기본 템플릿 (진급 기준 설정의 "기본 템플릿으로 되돌리기"에서도 사용)
    public static PromotionRule makeDefaultRule(String rank) {
        boolean isSergeant = rank.equals("sergeant");
        PromotionRule rule = new PromotionRule();

        // 상병: 평균 / 병장: 전부 통과
        if (isSergeant) {
            rule.setMode("all");
        } else {
            rule.setMode("average");
        }
        rule.setAverageThreshold(2);    // 평균 기준 2급

        List<PromotionItem> items = new ArrayList<>();
        // (이름, 입력 방식, 기준 등급 점수, 필수 여부)
        items.add(new PromotionItem("3km 달리기",    "grade", 2, !isSergeant));
        items.add(new PromotionItem("팔굽혀펴기",    "grade", 2, false));
        items.add(new PromotionItem("윗몸일으키기",  "grade", 2, false));
        items.add(new PromotionItem("개인화기 사격", "grade", 2, !isSergeant));
        items.add(new PromotionItem("정신전력",      "grade", 2, false));
        items.add(new PromotionItem("TCCC",          "pass",  2, true));
        items.add(new PromotionItem("MOPP",          "pass",  2, isSergeant));

        rule.setItems(items);
        return rule;
    }
}
