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

    // 규칙은 행정반마다 저장소(나중에는 서버)에 저장돼요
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

    /**
     * 서버에서 최신 규칙을 다시 받아 오기 (진급 계산기를 열 때마다 호출).
     * 간부가 다른 폰에서 기준을 바꿔도 바로 보이게 하려고 캐시를 무시하고 매번 읽어요.
     * 실패하면(인터넷 끊김 등) 갖고 있던 규칙을 그대로 써서 화면이 기본 규칙으로 바뀌지 않게 해요.
     */
    public static void refresh(DataCallback<Void> callback) {
        String unit = currentUnit();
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
                if (!Objects.equals(unit, loadedUnit)) {
                    rules.clear();      // 다른 부대 규칙이 남아 있으면 쓰면 안 됨
                }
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

    /**
     * 상병·병장 규칙을 함께 서버에 저장.
     * 두 개 모두 서버 저장이 끝났을 때만 이 폰의 규칙도 바꾸고 성공을 알려요.
     * 하나라도 실패하면 이 폰의 규칙은 그대로 두고 실패를 알려요 (저장된 것처럼 보이는 문제 방지).
     */
    public static void saveRules(PromotionRule corporal, PromotionRule sergeant, DataCallback<Void> callback) {
        String unit = currentUnit();
        final int[] remaining = {2};
        final boolean[] failed = {false};

        DataCallback<Void> each = new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (failed[0]) return;
                remaining[0]--;
                if (remaining[0] == 0) {
                    rules.put("corporal", corporal);
                    rules.put("sergeant", sergeant);
                    loadedUnit = unit;
                    loaded = true;
                    if (callback != null) callback.onSuccess(null);
                }
            }

            @Override
            public void onFailure(Exception e) {
                if (failed[0]) return;   // 실패 알림은 한 번만
                failed[0] = true;
                if (callback != null) callback.onFailure(e);
            }
        };

        DataProvider.promotionRules().saveRule(unit, "corporal", corporal, each);
        DataProvider.promotionRules().saveRule(unit, "sergeant", sergeant, each);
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
