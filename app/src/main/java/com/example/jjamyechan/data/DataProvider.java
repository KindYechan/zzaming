package com.example.jjamyechan.data;

import android.content.Context;

import com.example.jjamyechan.community.CommunityRepository;
import com.example.jjamyechan.community.MockServerDataSource;

/**
 * 앱 전체에서 데이터 창구(Repository)를 꺼내 쓰는 곳.
 *
 * ★ USE_FIREBASE 값만 true / false 로 바꾸면 Firebase 서버 모드 ↔ 로컬 오프라인 모드를
 *   한 번에 전환할 수 있어요.
 */
public class DataProvider {

    /** true: Firebase 서버 사용 / false: 기기 내 로컬 저장소 사용 */
    public static final boolean USE_FIREBASE = true;

    private static UserRepository users;
    private static UnitRepository units;
    private static PromotionRuleRepository promotionRules;
    private static QuestRepository quests;
    private static CommunityRepository community;

    // JjamApp(앱이 켜질 때 가장 먼저 실행되는 클래스)에서 한 번 불러요
    public static void init(Context context) {
        Context app = context.getApplicationContext();

        if (USE_FIREBASE) {
            users = new FirebaseUserRepository(app);
            units = new FirebaseUnitRepository();
            promotionRules = new FirebasePromotionRuleRepository();
            quests = new FirebaseQuestRepository();
            community = new FirebaseCommunityRepository();
        } else {
            users = new LocalUserRepository(app);
            units = new LocalUnitRepository(app);
            promotionRules = new LocalPromotionRuleRepository(app);
            quests = new LocalQuestRepository(app);
            community = MockServerDataSource.getInstance(app);
        }
    }

    public static UserRepository users() {
        return users;
    }

    public static UnitRepository units() {
        return units;
    }

    public static PromotionRuleRepository promotionRules() {
        return promotionRules;
    }

    public static QuestRepository quests() {
        return quests;
    }

    public static CommunityRepository community() {
        return community;
    }
}
