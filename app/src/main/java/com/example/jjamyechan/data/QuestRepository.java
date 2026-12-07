package com.example.jjamyechan.data;

import com.example.jjamyechan.quest.Quest;
import com.example.jjamyechan.quest.QuestBundle;
import com.example.jjamyechan.quest.QuestProgress;

import java.util.ArrayList;
import java.util.List;

/**
 * 퀘스트(묶음, 퀘스트, 완료 여부, XP 레벨업 기준)를 주고받는 창구.
 *
 * - 변경이 일어날 때마다 바뀐 항목만 즉시 저장하는 세분화 메서드로 구성되어 있어요.
 *   (이중 저장 방지 + 간부/병사 권한 충돌 방지 + 다른 간부 작업 덮어쓰기 방지)
 * - 저장 경로:
 *   - 공용 (관리자 편집 / 부대원 읽기): "units/{unitCode}/questBundles", "units/{unitCode}/quests", "units/{unitCode}/questSettings/xpRules"
 *   - 개인 (본인 읽기/쓰기):            "users/{uid}/questProgress"
 */
public interface QuestRepository {

    /** 저장된 묶음·퀘스트가 하나도 없으면 null 을 돌려줘요 */
    void load(String unitCode, String userKey, DataCallback<QuestData> callback);

    /** 전체 데이터 로드 (비어 있어도 빈 QuestData 반환) */
    void loadAll(String unitCode, String userKey, DataCallback<QuestData> callback);

    /** 개인 퀘스트 진행도 1건 저장 (체크박스 토글 시) */
    void saveProgress(String userKey, QuestProgress progress, DataCallback<Void> callback);

    /** 퀘스트 묶음 생성/수정 */
    void saveBundle(String unitCode, QuestBundle bundle, DataCallback<Void> callback);

    /** 개별 퀘스트 생성/수정 */
    void saveQuest(String unitCode, Quest quest, DataCallback<Void> callback);

    /** 묶음 편집(이름/설명 + 퀘스트 삭제 + 순서 변경) 일괄 저장 */
    void updateBundleEdits(
            String unitCode,
            QuestBundle bundle,
            List<String> deletedQuestIds,
            List<Quest> orderedQuests,
            DataCallback<Void> callback
    );

    /** 묶음 + 소속 퀘스트 일괄 삭제 */
    void deleteBundle(
            String unitCode,
            String bundleId,
            List<String> questIdsInBundle,
            DataCallback<Void> callback
    );

    /** 레벨업 기준 XP 배열 저장 */
    void saveLevelRequirements(
            String unitCode,
            List<Integer> levelRequirements,
            DataCallback<Void> callback
    );

    /** 한 번에 주고받는 퀘스트 데이터 묶음 */
    class QuestData {
        public List<QuestBundle> bundles = new ArrayList<>();
        public List<Quest> quests = new ArrayList<>();
        public List<QuestProgress> progresses = new ArrayList<>();
        public ArrayList<Integer> levelRequirements = new ArrayList<>();
    }
}
