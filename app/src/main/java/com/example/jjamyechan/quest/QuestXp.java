package com.example.jjamyechan.quest;

import com.example.jjamyechan.data.QuestRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * 퀘스트 경험치(XP)와 레벨 계산을 한 곳에 모은 클래스.
 *
 * 퀘스트 화면(QuestActivity), XP 상세(QuestXpDetailActivity), 홈의 퀘스트 카드(MainActivity)가
 * 모두 동일한 구간별 레벨업 기준(levelRequirements)으로 계산해요.
 */
public class QuestXp {

    /** 구간별 레벨업 기준을 이용해 계산한 현재 레벨/XP 상태 */
    public static class XpState {
        public final long totalXp;
        public final int level;
        public final long currentXp;
        public final int nextLevelXp;
        public final long needXp;
        public final boolean isMaxLevel;

        public XpState(long totalXp, int level, long currentXp, int nextLevelXp, long needXp, boolean isMaxLevel) {
            this.totalXp = totalXp;
            this.level = level;
            this.currentXp = currentXp;
            this.nextLevelXp = nextLevelXp;
            this.needXp = needXp;
            this.isMaxLevel = isMaxLevel;
        }
    }

    /** 기본 레벨업 구간 XP 목록 (저장된 설정이 없을 때 사용) */
    public static ArrayList<Integer> defaultLevelRequirements() {
        ArrayList<Integer> defaults = new ArrayList<>();
        defaults.add(100);
        defaults.add(200);
        defaults.add(300);
        defaults.add(500);
        defaults.add(700);
        return defaults;
    }

    /** 누적 XP와 구간별 필요 XP 목록으로 현재 레벨/진행도를 계산 */
    public static XpState calculate(long totalXp, List<Integer> levelRequirements) {
        List<Integer> rules = (levelRequirements != null && !levelRequirements.isEmpty())
                ? levelRequirements
                : defaultLevelRequirements();

        long currentXp = totalXp;
        int level = 1;
        long needXp = 0;
        int nextLevelXp = 0;
        boolean isMaxLevel = true;

        for (int levelRequirement : rules) {
            if (levelRequirement > currentXp) {
                nextLevelXp = levelRequirement;
                needXp = levelRequirement - currentXp;
                isMaxLevel = false;
                break;
            }
            currentXp -= levelRequirement;
            level++;
        }

        if (isMaxLevel && !rules.isEmpty()) {
            nextLevelXp = rules.get(rules.size() - 1);
            currentXp += nextLevelXp;
        }

        return new XpState(totalXp, level, currentXp, nextLevelXp, needXp, isMaxLevel);
    }

    // 완료한 퀘스트의 보상 XP 를 전부 더하기
    public static long getCompletedXp(QuestRepository.QuestData data) {
        long sum = 0;
        for (Quest quest : data.quests) {
            if (isCompleted(data, quest)) {
                sum += quest.getRewardXp();
            }
        }
        return sum;
    }

    // 그 퀘스트를 완료했는지 (완료 기록이 없으면 아직 안 한 것)
    public static boolean isCompleted(QuestRepository.QuestData data, Quest quest) {
        for (QuestProgress progress : data.progresses) {
            if (progress.getQuestId().equals(quest.getQuestId())) {
                return progress.isCompleted();
            }
        }
        return false;
    }

    // 완료 표시 바꾸기 (기록이 없으면 새로 만들어요)
    public static void setCompleted(QuestRepository.QuestData data, Quest quest, boolean completed) {
        for (QuestProgress progress : data.progresses) {
            if (progress.getQuestId().equals(quest.getQuestId())) {
                progress.setCompleted(completed);
                return;
            }
        }
        data.progresses.add(new QuestProgress(quest.getQuestId(), completed));
    }

    // 퀘스트가 들어 있는 묶음 찾기 (못 찾으면 null)
    public static QuestBundle findBundle(QuestRepository.QuestData data, Quest quest) {
        for (QuestBundle bundle : data.bundles) {
            if (bundle.getBundleId().equals(quest.getBundleId())) {
                return bundle;
            }
        }
        return null;
    }

    // 유저의 계급 코드 → 퀘스트 화면에서 쓰는 계급 (간부 등은 null)
    public static QuestRank toQuestRank(String rank) {
        if (rank == null) return null;
        switch (rank) {
            case "private":             return QuestRank.PRIVATE;
            case "pfc":
            case "private-first-class": return QuestRank.FIRST_CLASS;
            case "corporal":            return QuestRank.CORPORAL;
            case "sergeant":            return QuestRank.SERGEANT;
            default:                    return null;
        }
    }
}
