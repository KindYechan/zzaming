package com.example.jjamyechan.data;

import android.content.Context;

import com.example.jjamyechan.quest.Quest;
import com.example.jjamyechan.quest.QuestBundle;
import com.example.jjamyechan.quest.QuestProgress;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 서버 대신 기기 안에 퀘스트를 저장하는 로컬 구현체.
 * (DataProvider.USE_FIREBASE = false 로 오프라인 테스트할 때도 세분화 QuestRepository 인터페이스가
 *  그대로 동작하도록 맞춰 둔 버전.)
 */
public class LocalQuestRepository implements QuestRepository {
    private final LocalStore store;

    public LocalQuestRepository(Context context) {
        store = new LocalStore(context, "jjam_quests");
    }

    @Override
    public void load(String unitCode, String userKey, DataCallback<QuestData> callback) {
        loadAll(unitCode, userKey, new DataCallback<QuestData>() {
            @Override
            public void onSuccess(QuestData data) {
                if (callback == null) return;
                if (data.bundles.isEmpty() && data.quests.isEmpty()) {
                    callback.onSuccess(null);
                } else {
                    callback.onSuccess(data);
                }
            }

            @Override
            public void onFailure(Exception e) {
                if (callback != null) callback.onFailure(e);
            }
        });
    }

    @Override
    public void loadAll(String unitCode, String userKey, DataCallback<QuestData> callback) {
        List<QuestBundle> bundles = readBundles(unitCode);
        List<Quest> quests = readQuests(unitCode);
        List<QuestProgress> progresses = readProgresses(userKey);
        ArrayList<Integer> xpRules = readXpRules(unitCode);

        bundles.sort(Comparator.comparingInt(QuestBundle::getOrder));
        quests.sort(Comparator.comparingInt(Quest::getOrder));

        QuestData data = new QuestData();
        data.bundles.addAll(bundles);
        data.quests.addAll(quests);
        data.progresses.addAll(progresses);
        data.levelRequirements.addAll(xpRules);

        if (callback != null) callback.onSuccess(data);
    }

    @Override
    public void saveProgress(String userKey, QuestProgress progress, DataCallback<Void> callback) {
        List<QuestProgress> list = readProgresses(userKey);
        boolean updated = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getQuestId().equals(progress.getQuestId())) {
                list.set(i, progress);
                updated = true;
                break;
            }
        }
        if (!updated) {
            list.add(progress);
        }
        store.put(progressKey(userKey), list);
        if (callback != null) callback.onSuccess(null);
    }

    @Override
    public void saveBundle(String unitCode, QuestBundle bundle, DataCallback<Void> callback) {
        List<QuestBundle> list = readBundles(unitCode);
        boolean updated = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getBundleId().equals(bundle.getBundleId())) {
                list.set(i, bundle);
                updated = true;
                break;
            }
        }
        if (!updated) {
            list.add(bundle);
        }
        store.put(bundlesKey(unitCode), list);
        if (callback != null) callback.onSuccess(null);
    }

    @Override
    public void saveQuest(String unitCode, Quest quest, DataCallback<Void> callback) {
        List<Quest> list = readQuests(unitCode);
        boolean updated = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getQuestId().equals(quest.getQuestId())) {
                list.set(i, quest);
                updated = true;
                break;
            }
        }
        if (!updated) {
            list.add(quest);
        }
        store.put(questsKey(unitCode), list);
        if (callback != null) callback.onSuccess(null);
    }

    @Override
    public void updateBundleEdits(
            String unitCode,
            QuestBundle bundle,
            List<String> deletedQuestIds,
            List<Quest> orderedQuests,
            DataCallback<Void> callback
    ) {
        saveBundle(unitCode, bundle, null);

        List<Quest> quests = readQuests(unitCode);
        if (deletedQuestIds != null && !deletedQuestIds.isEmpty()) {
            quests.removeIf(q -> bundle.getBundleId().equals(q.getBundleId()) && deletedQuestIds.contains(q.getQuestId()));
        }
        if (orderedQuests != null) {
            Map<String, Quest> updatedMap = new HashMap<>();
            for (int i = 0; i < orderedQuests.size(); i++) {
                Quest q = orderedQuests.get(i);
                q.setOrder(i);
                updatedMap.put(q.getQuestId(), q);
            }
            for (int i = 0; i < quests.size(); i++) {
                Quest replaced = updatedMap.get(quests.get(i).getQuestId());
                if (replaced != null) {
                    quests.set(i, replaced);
                }
            }
        }
        store.put(questsKey(unitCode), quests);
        if (callback != null) callback.onSuccess(null);
    }

    @Override
    public void deleteBundle(
            String unitCode,
            String bundleId,
            List<String> questIdsInBundle,
            DataCallback<Void> callback
    ) {
        List<QuestBundle> bundles = readBundles(unitCode);
        bundles.removeIf(b -> bundleId.equals(b.getBundleId()));
        store.put(bundlesKey(unitCode), bundles);

        List<Quest> quests = readQuests(unitCode);
        quests.removeIf(q -> bundleId.equals(q.getBundleId()));
        store.put(questsKey(unitCode), quests);

        if (callback != null) callback.onSuccess(null);
    }

    @Override
    public void saveLevelRequirements(String unitCode, List<Integer> levelRequirements, DataCallback<Void> callback) {
        store.put(xpRulesKey(unitCode), new ArrayList<>(levelRequirements));
        if (callback != null) callback.onSuccess(null);
    }

    // ───────── 내부 헬퍼 ─────────

    private List<QuestBundle> readBundles(String unitCode) {
        List<QuestBundle> list = store.get(bundlesKey(unitCode), new TypeToken<List<QuestBundle>>() {}.getType());
        return (list != null) ? list : new ArrayList<>();
    }

    private List<Quest> readQuests(String unitCode) {
        List<Quest> list = store.get(questsKey(unitCode), new TypeToken<List<Quest>>() {}.getType());
        return (list != null) ? list : new ArrayList<>();
    }

    private List<QuestProgress> readProgresses(String userKey) {
        List<QuestProgress> list = store.get(progressKey(userKey), new TypeToken<List<QuestProgress>>() {}.getType());
        return (list != null) ? list : new ArrayList<>();
    }

    private ArrayList<Integer> readXpRules(String unitCode) {
        ArrayList<Integer> list = store.get(xpRulesKey(unitCode), new TypeToken<ArrayList<Integer>>() {}.getType());
        return (list != null) ? list : new ArrayList<>();
    }

    private String unit(String unitCode) {
        return (unitCode == null || unitCode.trim().isEmpty()) ? "none" : unitCode.trim();
    }

    private String user(String userKey) {
        return (userKey == null || userKey.trim().isEmpty()) ? "guest" : userKey.trim();
    }

    private String bundlesKey(String unitCode) {
        return "bundles_" + unit(unitCode);
    }

    private String questsKey(String unitCode) {
        return "quests_" + unit(unitCode);
    }

    private String xpRulesKey(String unitCode) {
        return "xp_rules_" + unit(unitCode);
    }

    private String progressKey(String userKey) {
        return "progress_" + user(userKey);
    }
}
