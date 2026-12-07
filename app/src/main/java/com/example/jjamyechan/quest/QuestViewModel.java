package com.example.jjamyechan.quest;

import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.jjamyechan.User;
import com.example.jjamyechan.UserManager;
import com.example.jjamyechan.data.DataCallback;
import com.example.jjamyechan.data.DataProvider;
import com.example.jjamyechan.data.QuestRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 퀘스트 화면(QuestActivity)의 상태와 서버 연동을 관리하는 ViewModel.
 *
 * - 변경이 일어날 때마다 바뀐 항목만 즉시 DataProvider.quests()로 저장해요.
 *   (onPause() 전체 저장 없음 → 이중 저장·권한 충돌 방지)
 */
public class QuestViewModel extends ViewModel {
    private static final String TAG = "LGG";

    private final List<QuestBundle> questBundles = new ArrayList<>();
    private final List<Quest> quests = new ArrayList<>();
    private final List<QuestProgress> questProgresses = new ArrayList<>();
    private ArrayList<Integer> levelRequirements = new ArrayList<>();

    private final MutableLiveData<QuestRank> selectedRank = new MutableLiveData<>(QuestRank.FIRST_CLASS);
    private final MutableLiveData<Integer> dataVersion = new MutableLiveData<>(0);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();

    private boolean isLoaded = false;

    public QuestViewModel() {
        User currentUser = UserManager.getCurrentUser();
        QuestRank initialRank = (currentUser != null) ? QuestXp.toQuestRank(currentUser.getRank()) : null;
        if (initialRank != null) {
            selectedRank.setValue(initialRank);
        }

        setDefaultLevelRequirements();
        loadFromServer();
    }

    public void reload() {
        isLoaded = false;
        loadFromServer();
    }

    private void loadFromServer() {
        if (isLoaded) return;

        DataProvider.quests().loadAll(unitCode(), userEmail(), new DataCallback<QuestRepository.QuestData>() {
            @Override
            public void onSuccess(QuestRepository.QuestData result) {
                isLoaded = true;

                questBundles.clear();
                quests.clear();
                questProgresses.clear();

                for (QuestBundle bundle : result.bundles) {
                    if (bundle.getDescription() == null) {
                        bundle.setDescription("");
                    }
                }
                questBundles.addAll(result.bundles);
                quests.addAll(result.quests);
                questProgresses.addAll(result.progresses);

                ensureProgressForAllQuests();

                if (result.levelRequirements != null && !result.levelRequirements.isEmpty()) {
                    levelRequirements.clear();
                    levelRequirements.addAll(result.levelRequirements);
                } else {
                    setDefaultLevelRequirements();
                }

                notifyDataChanged();
            }

            @Override
            public void onFailure(Exception e) {
                errorMessage.setValue("퀘스트 불러오기 실패: " + e.getMessage());
            }
        });
    }

    // ───────── 데이터 변경 메서드 (로컬 즉시 반영 + 서버 비동기 저장) ─────────

    public void saveProgress(QuestProgress progress) {
        DataProvider.quests().saveProgress(userEmail(), progress, new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                Log.d(TAG, "진행사항 저장 성공");
            }

            @Override
            public void onFailure(Exception e) {
                Log.d(TAG, "진행사항 저장 실패", e);
                errorMessage.setValue("진행사항 저장 실패: " + e.getMessage());
            }
        });
    }

    public void createQuest(String bundleId, String title, String description, int rewardXp, QuestCategory category) {
        Quest newQuest = new Quest(
                UUID.randomUUID().toString(),
                bundleId,
                title,
                description != null ? description : "",
                rewardXp,
                category,
                quests.size()
        );
        quests.add(newQuest);
        questProgresses.add(new QuestProgress(newQuest.getQuestId()));
        notifyDataChanged();

        DataProvider.quests().saveQuest(unitCode(), newQuest, new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                Log.d(TAG, "퀘스트 저장 성공");
            }

            @Override
            public void onFailure(Exception e) {
                Log.d(TAG, "퀘스트 저장 실패", e);
                errorMessage.setValue("퀘스트 저장 실패: " + e.getMessage());
            }
        });
    }

    public void updateQuest(String questId, String title, String description, int rewardXp, QuestCategory category) {
        for (Quest quest : quests) {
            if (quest.getQuestId().equals(questId)) {
                if (title != null) quest.setTitle(title);
                if (description != null) quest.setDescription(description);
                if (rewardXp > 0) quest.setRewardXp(rewardXp);
                if (category != null) quest.setCategory(category);

                notifyDataChanged();

                DataProvider.quests().saveQuest(unitCode(), quest, new DataCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        Log.d(TAG, "퀘스트 업데이트 성공");
                    }

                    @Override
                    public void onFailure(Exception e) {
                        Log.d(TAG, "퀘스트 업데이트 실패", e);
                        errorMessage.setValue("퀘스트 업데이트 실패: " + e.getMessage());
                    }
                });
                break;
            }
        }
    }

    public void createBundle(String name, String description, QuestRank rank) {
        QuestBundle newBundle = new QuestBundle(
                UUID.randomUUID().toString(),
                name,
                description != null ? description : "",
                rank,
                questBundles.size()
        );
        questBundles.add(newBundle);
        notifyDataChanged();

        DataProvider.quests().saveBundle(unitCode(), newBundle, new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                Log.d(TAG, "묶음 생성 성공");
            }

            @Override
            public void onFailure(Exception e) {
                Log.d(TAG, "묶음 생성 실패", e);
                errorMessage.setValue("묶음 생성 실패: " + e.getMessage());
            }
        });
    }

    public void updateBundle(String bundleId, String name, String description, List<String> deletedQuestIds, List<String> orderedQuestIds) {
        // 1. 삭제된 퀘스트 제거
        if (deletedQuestIds != null && !deletedQuestIds.isEmpty()) {
            for (int i = quests.size() - 1; i >= 0; i--) {
                Quest quest = quests.get(i);
                String questId = quest.getQuestId();
                if (bundleId.equals(quest.getBundleId()) && deletedQuestIds.contains(questId)) {
                    quests.remove(i);
                    questProgresses.removeIf(progress -> questId.equals(progress.getQuestId()));
                }
            }
        }

        // 2. 퀘스트 순서 변경 반영
        List<Integer> positions = new ArrayList<>();
        Map<String, Quest> questsById = new HashMap<>();
        for (int i = 0; i < quests.size(); i++) {
            Quest quest = quests.get(i);
            if (bundleId.equals(quest.getBundleId())) {
                positions.add(i);
                questsById.put(quest.getQuestId(), quest);
            }
        }

        if (orderedQuestIds != null
                && orderedQuestIds.size() == positions.size()
                && questsById.keySet().equals(new HashSet<>(orderedQuestIds))) {
            for (int i = 0; i < positions.size(); i++) {
                Quest quest = questsById.get(orderedQuestIds.get(i));
                quests.set(positions.get(i), quest);
            }
        }

        // 3. 묶음 정보 수정 + 일괄 저장
        for (QuestBundle bundle : questBundles) {
            if (bundle.getBundleId().equals(bundleId)) {
                if (name != null) bundle.setName(name);
                if (description != null) bundle.setDescription(description);

                List<Quest> orderedQuests = new ArrayList<>();
                for (Quest q : quests) {
                    if (bundleId.equals(q.getBundleId())) {
                        orderedQuests.add(q);
                    }
                }

                notifyDataChanged();

                DataProvider.quests().updateBundleEdits(unitCode(), bundle, deletedQuestIds, orderedQuests, new DataCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        Log.d(TAG, "묶음 업데이트 성공");
                    }

                    @Override
                    public void onFailure(Exception e) {
                        Log.d(TAG, "묶음 업데이트 실패", e);
                        errorMessage.setValue("묶음 업데이트 실패: " + e.getMessage());
                    }
                });
                break;
            }
        }
    }

    public void deleteBundle(String bundleId) {
        List<String> questIds = new ArrayList<>();
        for (Quest quest : quests) {
            if (bundleId.equals(quest.getBundleId())) {
                questIds.add(quest.getQuestId());
            }
        }

        for (int i = quests.size() - 1; i >= 0; i--) {
            Quest quest = quests.get(i);
            String questId = quest.getQuestId();
            if (bundleId.equals(quest.getBundleId()) && questIds.contains(questId)) {
                quests.remove(i);
                questProgresses.removeIf(progress -> questId.equals(progress.getQuestId()));
            }
        }

        for (QuestBundle bundle : questBundles) {
            if (bundle.getBundleId().equals(bundleId)) {
                questBundles.remove(bundle);
                break;
            }
        }

        notifyDataChanged();

        DataProvider.quests().deleteBundle(unitCode(), bundleId, questIds, new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                Log.d(TAG, "묶음 지우기 성공");
            }

            @Override
            public void onFailure(Exception e) {
                Log.d(TAG, "묶음 지우기 실패", e);
                errorMessage.setValue("묶음 지우기 실패: " + e.getMessage());
            }
        });
    }

    public void setLevelRequirements(ArrayList<Integer> changed) {
        this.levelRequirements = new ArrayList<>(changed);
        notifyDataChanged();

        DataProvider.quests().saveLevelRequirements(unitCode(), this.levelRequirements, new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                Log.d(TAG, "레벨 조건 저장 성공");
            }

            @Override
            public void onFailure(Exception e) {
                Log.d(TAG, "레벨 조건 저장 실패", e);
                errorMessage.setValue("레벨 조건 저장 실패: " + e.getMessage());
            }
        });
    }

    // ───────── Getter & 계산 메서드 ─────────

    public List<QuestBundle> getQuestBundles() {
        return questBundles;
    }

    public List<Quest> getQuests() {
        return quests;
    }

    public List<QuestProgress> getQuestProgresses() {
        return questProgresses;
    }

    public ArrayList<Integer> getLevelRequirements() {
        return levelRequirements;
    }

    public LiveData<QuestRank> getSelectedRank() {
        return selectedRank;
    }

    public LiveData<Integer> getDataVersion() {
        return dataVersion;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public void setSelectedRank(QuestRank selectedRank) {
        if (this.selectedRank.getValue() == selectedRank) return;
        this.selectedRank.setValue(selectedRank);
    }

    public long getCompletedQuestXp() {
        long completedQuestXp = 0L;
        for (Quest quest : quests) {
            for (QuestProgress questProgress : questProgresses) {
                if (quest.getQuestId().equals(questProgress.getQuestId())) {
                    if (questProgress.isCompleted()) {
                        completedQuestXp += quest.getRewardXp();
                    }
                    break;
                }
            }
        }
        return completedQuestXp;
    }

    public long getTotalQuestRewardXp() {
        long totalRewardXp = 0L;
        for (Quest quest : quests) {
            totalRewardXp += quest.getRewardXp();
        }
        return totalRewardXp;
    }

    // ───────── 내부 헬퍼 ─────────

    private void notifyDataChanged() {
        Integer current = dataVersion.getValue();
        dataVersion.setValue((current == null ? 0 : current) + 1);
    }

    private void setDefaultLevelRequirements() {
        levelRequirements.clear();
        levelRequirements.addAll(QuestXp.defaultLevelRequirements());
    }

    private void ensureProgressForAllQuests() {
        for (Quest quest : quests) {
            boolean found = false;
            for (QuestProgress progress : questProgresses) {
                if (quest.getQuestId().equals(progress.getQuestId())) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                questProgresses.add(new QuestProgress(quest.getQuestId()));
            }
        }
    }

    private static String unitCode() {
        User user = UserManager.getCurrentUser();
        return (user == null) ? null : user.getUnitCode();
    }

    private static String userEmail() {
        User user = UserManager.getCurrentUser();
        return (user == null) ? "guest" : user.getEmail();
    }
}
