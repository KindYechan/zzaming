package com.example.jjamyechan.data;

import androidx.annotation.NonNull;

import com.example.jjamyechan.quest.Quest;
import com.example.jjamyechan.quest.QuestBundle;
import com.example.jjamyechan.quest.QuestProgress;
import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * QuestRepository 의 Firestore 구현체.
 *
 * - 부대 공용 경로: units/{unitCode}/questBundles, units/{unitCode}/quests, units/{unitCode}/questSettings/xpRules
 * - 개인 진행 경로: users/{uid}/questProgress/{questId}
 */
public class FirebaseQuestRepository implements QuestRepository {
    // 필드 db 불러오기
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    // 부대 컬렉션에서 부대코드에 해당하는 부대 도큐먼트 레퍼런스 가져오기
    private DocumentReference unitDoc(String unitCode) {
        return db.collection("units").document(safeUnitCode(unitCode));
    }

    // 부대코드 도큐먼트 내의 퀘스트 설정 컬렉션 안의 xp설정 도큐먼트 레퍼런스 가져오기
    private DocumentReference xpRulesDoc(String unitCode) {
        return unitDoc(unitCode).collection("questSettings").document("xpRules");
    }

    // 유저 컬렉션 내의 유저 아이디의 도큐먼트에서 퀘스트 진행사항 컬렉션 내의 퀘스트 아이디에 해당하는 진행사항 가져오기
    private DocumentReference progressDoc(String userKey, String questId) {
        return db.collection("users").document(safeUid(userKey)).collection("questProgress").document(questId);
    }

    private String safeUnitCode(String unitCode) {
        if (unitCode == null || unitCode.trim().isEmpty()) {
            return "none";
        } else {
            return unitCode.trim();
        }
    }

    private String safeUid(String userKey) {
        // FirebaseAuth 로그인 중이면 Firestore Security Rules(users/{uid})와 일치하도록 실제 uid 우선 사용
        FirebaseUser fbUser = FirebaseAuth.getInstance().getCurrentUser();
        if (fbUser != null) {
            return fbUser.getUid();
        }
        if (userKey == null || userKey.trim().isEmpty()) {
            return "guest";
        } else {
            return userKey.trim();
        }
    }

    // ----------------------- 홈 / 행정반 대응 load() ----------------------

    @Override
    public void load(String unitCode, String userKey, DataCallback<QuestData> callback) {
        loadAll(safeUnitCode(unitCode), safeUid(userKey), new DataCallback<QuestData>() {
            @Override
            public void onSuccess(QuestData result) {
                if (callback != null) {
                    if (result.bundles.isEmpty() && result.quests.isEmpty()) {
                        callback.onSuccess(null);
                    } else {
                        callback.onSuccess(result);
                    }
                }
            }

            @Override
            public void onFailure(Exception e) {
                if (callback != null) {
                    callback.onFailure(e);
                }
            }
        });
    }

    // ----------------------- 세분화 CRUD 메서드 ----------------------

    // 퀘스트 묶음 저장 메서드 (퀘스트 묶음 생성 액티비티에서 새롭게 생성했을 경우)
    @Override
    public void saveBundle(String unitCode, QuestBundle bundle, DataCallback<Void> callback) {
        DocumentReference questBundleDoc = unitDoc(unitCode).collection("questBundles").document(bundle.getBundleId());
        questBundleDoc.set(bundle)
                .addOnSuccessListener(new OnSuccessListener<Void>() {
                    @Override
                    public void onSuccess(Void unused) {
                        if (callback != null) {
                            callback.onSuccess(null);
                        }
                    }
                })
                .addOnFailureListener(new OnFailureListener() {
                    @Override
                    public void onFailure(@NonNull Exception e) {
                        if (callback != null) {
                            callback.onFailure(e);
                        }
                    }
                });
    }

    // 퀘스트 저장, 수정 메서드 (퀘스트 편집(and 생성모드) 액티비티에서 생성/수정했을 경우)
    @Override
    public void saveQuest(String unitCode, Quest quest, DataCallback<Void> callback) {
        DocumentReference questDoc = unitDoc(unitCode).collection("quests").document(quest.getQuestId());
        questDoc.set(quest)
                .addOnSuccessListener(new OnSuccessListener<Void>() {
                    @Override
                    public void onSuccess(Void unused) {
                        if (callback != null) {
                            callback.onSuccess(null);
                        }
                    }
                })
                .addOnFailureListener(new OnFailureListener() {
                    @Override
                    public void onFailure(@NonNull Exception e) {
                        if (callback != null) {
                            callback.onFailure(e);
                        }
                    }
                });
    }

    // 퀘스트 데이터 전체 가져오기 (퀘스트 액티비티 실행시)
    @Override
    public void loadAll(String unitCode, String userKey, DataCallback<QuestData> callback) {
        String resolvedUid = safeUid(userKey);

        // 퀘스트 묶음 태스크 가져오기
        Task<QuerySnapshot> bundlesTask = unitDoc(unitCode)
                .collection("questBundles")
                .orderBy("order")
                .get();

        // 퀘스트 태스크 가져오기
        Task<QuerySnapshot> questsTask = unitDoc(unitCode)
                .collection("quests")
                .orderBy("order")
                .get();

        // 레벨 구간 세팅 가져오기 (도큐먼트 가져옴)
        Task<DocumentSnapshot> xpRulesTask = xpRulesDoc(unitCode)
                .get();

        // 퀘스트 진행사항 가져오기
        Task<QuerySnapshot> progressTask = db
                .collection("users")
                .document(resolvedUid)
                .collection("questProgress")
                .get();

        // 태스크들 전체 성공/실패 리스너 붙이기
        Tasks.whenAll(bundlesTask, questsTask, xpRulesTask, progressTask)
                .addOnSuccessListener(new OnSuccessListener<Void>() {
                    @Override
                    public void onSuccess(Void unused) {
                        // 데이터 전달할 객체 생성
                        QuestData data = new QuestData();

                        // 퀘스트 묶음 도큐먼트들에서 데이터 추출
                        for (QueryDocumentSnapshot doc : bundlesTask.getResult()) {
                            QuestBundle bundle = doc.toObject(QuestBundle.class);
                            if (bundle.getDescription() == null) {
                                bundle.setDescription("");
                            }
                            data.bundles.add(bundle);
                        }

                        // 퀘스트 도큐먼트들에서 데이터 추출
                        for (QueryDocumentSnapshot doc : questsTask.getResult()) {
                            data.quests.add(doc.toObject(Quest.class));
                        }

                        // 퀘스트 진행사항 도큐먼트들에서 데이터 추출
                        for (QueryDocumentSnapshot doc : progressTask.getResult()) {
                            data.progresses.add(doc.toObject(QuestProgress.class));
                        }

                        // xp설정 도큐먼트에서 데이터 추출
                        DocumentSnapshot xpDoc = xpRulesTask.getResult();
                        if (xpDoc != null && xpDoc.exists()) {
                            Object raw = xpDoc.get("levelRequirements");
                            if (raw instanceof List<?>) {
                                for (Object item : (List<?>) raw) {
                                    if (item instanceof Number) {
                                        data.levelRequirements.add(((Number) item).intValue());
                                    }
                                }
                            }
                        }

                        // 데이터 전달
                        if (callback != null) {
                            callback.onSuccess(data);
                        }
                    }
                })
                .addOnFailureListener(new OnFailureListener() {
                    @Override
                    public void onFailure(@NonNull Exception e) {
                        if (callback != null) {
                            callback.onFailure(e);
                        }
                    }
                });
    }

    // 퀘스트 진행사항 반영 메서드 (체크박스 체크/체크해제시)
    @Override
    public void saveProgress(String userKey, QuestProgress progress, DataCallback<Void> callback) {
        progressDoc(userKey, progress.getQuestId())
                .set(progress)
                .addOnSuccessListener(new OnSuccessListener<Void>() {
                    @Override
                    public void onSuccess(Void unused) {
                        if (callback != null) {
                            callback.onSuccess(null);
                        }
                    }
                })
                .addOnFailureListener(new OnFailureListener() {
                    @Override
                    public void onFailure(@NonNull Exception e) {
                        if (callback != null) {
                            callback.onFailure(e);
                        }
                    }
                });
    }

    // 퀘스트 묶음 수정사항 반영 메서드 (묶음 이름, 설명, 퀘스트 위치, 퀘스트 삭제)
    @Override
    public void updateBundleEdits(String unitCode, QuestBundle bundle,
                                  List<String> deletedQuestIds, List<Quest> orderedQuests,
                                  DataCallback<Void> callback) {
        // 배치 생성 (장바구니)
        WriteBatch batch = db.batch();

        // 묶음 도큐먼트 수정
        DocumentReference bundleRef = unitDoc(unitCode)
                .collection("questBundles")
                .document(bundle.getBundleId());
        batch.set(bundleRef, bundle);

        // 퀘스트 삭제 반영
        if (deletedQuestIds != null) {
            for (String questId : deletedQuestIds) {
                DocumentReference questRef = unitDoc(unitCode)
                        .collection("quests")
                        .document(questId);
                batch.delete(questRef);
            }
        }

        // 퀘스트 순서 변경 반영
        if (orderedQuests != null) {
            for (int i = 0; i < orderedQuests.size(); i++) {
                Quest quest = orderedQuests.get(i);
                quest.setOrder(i);
                DocumentReference questRef = unitDoc(unitCode)
                        .collection("quests")
                        .document(quest.getQuestId());
                batch.set(questRef, quest);
            }
        }

        // 수정사항 커밋
        batch.commit()
                .addOnSuccessListener(new OnSuccessListener<Void>() {
                    @Override
                    public void onSuccess(Void unused) {
                        if (callback != null) {
                            callback.onSuccess(null);
                        }
                    }
                })
                .addOnFailureListener(new OnFailureListener() {
                    @Override
                    public void onFailure(@NonNull Exception e) {
                        if (callback != null) {
                            callback.onFailure(e);
                        }
                    }
                });
    }

    // 퀘스트 묶음 삭제 메서드 (퀘스트 묶음 편집 액티비티에서 삭제했을 경우)
    @Override
    public void deleteBundle(String unitCode, String bundleId, List<String> questIdsInBundle, DataCallback<Void> callback) {
        WriteBatch batch = db.batch();

        // 퀘스트 묶음 도큐먼트 삭제
        DocumentReference bundleRef = unitDoc(unitCode)
                .collection("questBundles")
                .document(bundleId);
        batch.delete(bundleRef);

        // 퀘스트 묶음 내 퀘스트들 삭제
        if (questIdsInBundle != null) {
            for (String questId : questIdsInBundle) {
                DocumentReference questRef = unitDoc(unitCode)
                        .collection("quests")
                        .document(questId);
                batch.delete(questRef);
            }
        }

        // 수정사항 커밋
        batch.commit()
                .addOnSuccessListener(new OnSuccessListener<Void>() {
                    @Override
                    public void onSuccess(Void unused) {
                        if (callback != null) {
                            callback.onSuccess(null);
                        }
                    }
                })
                .addOnFailureListener(new OnFailureListener() {
                    @Override
                    public void onFailure(@NonNull Exception e) {
                        if (callback != null) {
                            callback.onFailure(e);
                        }
                    }
                });
    }

    // 레벨 조건 변경 메서드 (레벨 조건 변경 액티비티에서 xp기준을 변경했을 경우)
    @Override
    public void saveLevelRequirements(String unitCode, List<Integer> levelRequirements, DataCallback<Void> callback) {
        Map<String, Object> body = new HashMap<>();
        body.put("levelRequirements", levelRequirements);

        xpRulesDoc(unitCode).set(body)
                .addOnSuccessListener(new OnSuccessListener<Void>() {
                    @Override
                    public void onSuccess(Void unused) {
                        if (callback != null) {
                            callback.onSuccess(null);
                        }
                    }
                })
                .addOnFailureListener(new OnFailureListener() {
                    @Override
                    public void onFailure(@NonNull Exception e) {
                        if (callback != null) {
                            callback.onFailure(e);
                        }
                    }
                });
    }
}
