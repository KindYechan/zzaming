package com.example.jjamyechan.data;

import com.example.jjamyechan.UserManager;
import com.example.jjamyechan.community.CommunityRepository;
import com.example.jjamyechan.community.model.Comment;
import com.example.jjamyechan.community.model.Post;
import com.example.jjamyechan.community.model.ScheduleItem;
import com.example.jjamyechan.community.model.User;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CommunityRepository (캘린더 일정 · 게시판 글 · 댓글) 의 Firestore 구현체.
 *
 * 저장 경로:
 * - 부대 공유 일정 ("부대"):   units/{unitCode}/schedules/{scheduleId}
 * - 개인 일정 ("개인"/"휴가"): users/{uid}/schedules/{scheduleId}
 * - 부대 게시글:               units/{unitCode}/posts/{postId}
 * - 게시글 댓글:               units/{unitCode}/posts/{postId}/comments/{commentId}
 */
public class FirebaseCommunityRepository implements CommunityRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    // ───────── 현재 로그인 유저 변환 ─────────

    @Override
    public User getCurrentUser() {
        com.example.jjamyechan.User me = UserManager.getCurrentUser();
        if (me == null) {
            return new User("guest", "게스트", "병사", "none", "이병", "", "");
        }
        // 게시판·캘린더 화면의 "간부" = 행정반 관리 권한 (FeatureNavigator / MockServerDataSource 와 동일 기준)
        boolean canManage = UserManager.canManageUnit();
        return new User(
                currentUidOrEmail(),
                me.getName(),
                canManage ? "간부" : "병사",
                me.getUnitCode(),
                com.example.jjamyechan.User.rankToKorean(me.getRank()),
                me.getEnlistmentDate(),
                me.getDischargeDate()
        );
    }

    // ───────── 일정 (부대 공유 + 개인 일정 분리 저장) ─────────

    @Override
    public void fetchServerSchedules(OnScheduleLoadListener listener) {
        Task<QuerySnapshot> unitTask = unitSchedulesCol().get();
        Task<QuerySnapshot> personalTask = personalSchedulesCol().get();

        Tasks.whenAll(unitTask, personalTask)
                .addOnSuccessListener(unused -> {
                    List<ScheduleItem> merged = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : unitTask.getResult()) {
                        merged.add(scheduleFromDoc(doc));
                    }
                    for (QueryDocumentSnapshot doc : personalTask.getResult()) {
                        merged.add(scheduleFromDoc(doc));
                    }
                    if (listener != null) listener.onSuccess(merged);
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }

    @Override
    public void fetchServerUnitSchedules(OnScheduleLoadListener listener) {
        unitSchedulesCol()
                .get()
                .addOnSuccessListener(snapshots -> {
                    List<ScheduleItem> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snapshots) {
                        list.add(scheduleFromDoc(doc));
                    }
                    if (listener != null) listener.onSuccess(list);
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }

    @Override
    public void publishSchedule(ScheduleItem schedule, OnCompleteListener listener) {
        if (schedule == null) {
            if (listener != null) listener.onSuccess();
            return;
        }
        if (schedule.getId() == null || schedule.getId().isEmpty()) {
            schedule.setId("sched_" + System.currentTimeMillis());
        }

        // "부대" 일정은 부대 공용 경로에, "개인"/"휴가" 일정은 개인 경로에 저장
        CollectionReference targetCol = "부대".equals(schedule.getType())
                ? unitSchedulesCol()
                : personalSchedulesCol();

        targetCol.document(schedule.getId())
                .set(scheduleToMap(schedule))
                .addOnSuccessListener(unused -> {
                    if (listener != null) listener.onSuccess();
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }

    // ───────── 게시판 (글) ─────────

    @Override
    public void fetchServerPosts(OnPostLoadListener listener) {
        postsCol()
                .orderBy("createdAtMillis", Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener(postSnapshots -> {
                    List<Post> posts = new ArrayList<>();
                    List<Task<QuerySnapshot>> commentTasks = new ArrayList<>();

                    long now = System.currentTimeMillis();
                    for (QueryDocumentSnapshot doc : postSnapshots) {
                        // 예약 전송 시각이 아직 안 된 글(마음의 편지)은 건너뛰어요
                        Long sendAt = doc.getLong("createdAtMillis");
                        if (sendAt != null && sendAt > now) {
                            continue;
                        }
                        Post post = postFromDoc(doc);
                        posts.add(post);
                        commentTasks.add(
                                commentsCol(post.getId())
                                        .orderBy("createdAtMillis", Query.Direction.ASCENDING)
                                        .get()
                        );
                    }

                    if (posts.isEmpty()) {
                        if (listener != null) listener.onSuccess(posts);
                        return;
                    }

                    // 각 게시글의 댓글 목록도 병렬로 함께 불러와 Post.comments 에 채워줌
                    Tasks.whenAll(commentTasks)
                            .addOnSuccessListener(unused -> {
                                for (int i = 0; i < posts.size(); i++) {
                                    List<Comment> comments = new ArrayList<>();
                                    for (QueryDocumentSnapshot cDoc : commentTasks.get(i).getResult()) {
                                        comments.add(commentFromDoc(cDoc, posts.get(i).getId()));
                                    }
                                    posts.get(i).setComments(comments);
                                }
                                if (listener != null) listener.onSuccess(posts);
                            })
                            .addOnFailureListener(e -> {
                                // 댓글 로드 실패 시에도 게시글 자체는 표시
                                if (listener != null) listener.onSuccess(posts);
                            });
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }

    @Override
    public void publishPost(Post post, OnCompleteListener listener) {
        if (post == null) {
            if (listener != null) listener.onSuccess();
            return;
        }
        if (post.getId() == null || post.getId().isEmpty()) {
            post.setId("p_" + System.currentTimeMillis());
        }

        WriteBatch batch = db.batch();
        DocumentReference postRef = postsCol().document(post.getId());
        batch.set(postRef, postToMap(post));

        if (post.getComments() != null) {
            for (Comment comment : post.getComments()) {
                comment.setPostId(post.getId());
                String cId = (comment.getId() != null && !comment.getId().isEmpty())
                        ? comment.getId()
                        : "c_" + System.currentTimeMillis();
                comment.setId(cId);
                batch.set(commentsCol(post.getId()).document(cId), commentToMap(comment));
            }
        }

        batch.commit()
                .addOnSuccessListener(unused -> {
                    if (listener != null) listener.onSuccess();
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }

    @Override
    public void deletePost(String postId, OnCompleteListener listener) {
        if (postId == null || postId.isEmpty()) {
            if (listener != null) listener.onSuccess();
            return;
        }

        // Firestore 는 상위 문서를 지워도 서브컬렉션이 자동 삭제되지 않으므로 댓글까지 함께 배치 삭제
        commentsCol(postId)
                .get()
                .addOnSuccessListener(commentSnapshots -> {
                    WriteBatch batch = db.batch();
                    for (QueryDocumentSnapshot cDoc : commentSnapshots) {
                        batch.delete(cDoc.getReference());
                    }
                    batch.delete(postsCol().document(postId));

                    batch.commit()
                            .addOnSuccessListener(unused -> {
                                if (listener != null) listener.onSuccess();
                            })
                            .addOnFailureListener(e -> {
                                if (listener != null) listener.onFailure(e);
                            });
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }

    @Override
    public void updatePostLikes(String postId, int newLikes, OnCompleteListener listener) {
        if (postId == null || postId.isEmpty()) {
            if (listener != null) listener.onSuccess();
            return;
        }

        postsCol().document(postId)
                .update("likes", newLikes)
                .addOnSuccessListener(unused -> {
                    if (listener != null) listener.onSuccess();
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }

    // 내 좋아요 누르기/취소
    // 여러 사람이 동시에 눌러도 숫자가 꼬이지 않게, 트랜잭션으로 "최신 글을 읽고 → 목록 고치고 → 저장"을 한 번에 해요
    // 좋아요 수는 누른 사람 목록의 길이로 다시 계산해서, 같은 사람이 두 번 세어지지 않아요
    @Override
    public void setPostLiked(String postId, String userId, boolean liked, int newLikes, OnCompleteListener listener) {
        if (postId == null || postId.isEmpty() || userId == null || userId.isEmpty()) {
            if (listener != null) listener.onSuccess();
            return;
        }
        DocumentReference postRef = postsCol().document(postId);
        db.runTransaction(transaction -> {
                    DocumentSnapshot snap = transaction.get(postRef);
                    List<String> ids = new ArrayList<>();
                    Object saved = snap.get("likedBy");
                    if (saved instanceof List) {
                        for (Object id : (List<?>) saved) {
                            if (id != null) ids.add(id.toString());
                        }
                    }
                    ids.remove(userId);
                    if (liked) ids.add(userId);

                    Map<String, Object> changes = new HashMap<>();
                    changes.put("likedBy", ids);
                    changes.put("likes", ids.size());
                    transaction.update(postRef, changes);
                    return null;
                })
                .addOnSuccessListener(unused -> {
                    if (listener != null) listener.onSuccess();
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }

    // ───────── 댓글 ─────────

    @Override
    public void fetchCommentsForPost(String postId, OnCommentLoadListener listener) {
        if (postId == null || postId.isEmpty()) {
            if (listener != null) listener.onSuccess(new ArrayList<>());
            return;
        }

        commentsCol(postId)
                .orderBy("createdAtMillis", Query.Direction.ASCENDING)
                .get()
                .addOnSuccessListener(snapshots -> {
                    List<Comment> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snapshots) {
                        list.add(commentFromDoc(doc, postId));
                    }
                    if (listener != null) listener.onSuccess(list);
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }

    @Override
    public void addCommentToPost(String postId, Comment comment, OnCompleteListener listener) {
        if (postId == null || comment == null) {
            if (listener != null) listener.onSuccess();
            return;
        }
        comment.setPostId(postId);
        if (comment.getId() == null || comment.getId().isEmpty()) {
            comment.setId("c_" + System.currentTimeMillis());
        }

        commentsCol(postId)
                .document(comment.getId())
                .set(commentToMap(comment))
                .addOnSuccessListener(unused -> {
                    if (listener != null) listener.onSuccess();
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }

    @Override
    public void deleteCommentFromPost(String postId, String commentId, OnCompleteListener listener) {
        if (postId == null || commentId == null) {
            if (listener != null) listener.onSuccess();
            return;
        }

        commentsCol(postId)
                .document(commentId)
                .delete()
                .addOnSuccessListener(unused -> {
                    if (listener != null) listener.onSuccess();
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }

    @Override
    public void deleteSchedules(List<ScheduleItem> schedules, OnCompleteListener listener) {
        if (schedules == null || schedules.isEmpty()) {
            if (listener != null) listener.onSuccess();
            return;
        }

        WriteBatch batch = db.batch();
        for (ScheduleItem schedule : schedules) {
            if (schedule == null || schedule.getId() == null || schedule.getId().isEmpty()) {
                continue;
            }
            CollectionReference targetCol = "부대".equals(schedule.getType())
                    ? unitSchedulesCol()
                    : personalSchedulesCol();
            batch.delete(targetCol.document(schedule.getId()));
        }

        batch.commit()
                .addOnSuccessListener(unused -> {
                    if (listener != null) listener.onSuccess();
                })
                .addOnFailureListener(e -> {
                    if (listener != null) listener.onFailure(e);
                });
    }



    // ───────── 경로 헬퍼 ─────────

    private String currentUnitCode() {
        com.example.jjamyechan.User me = UserManager.getCurrentUser();
        if (me == null || me.getUnitCode() == null || me.getUnitCode().trim().isEmpty()) {
            return "none";
        }
        return me.getUnitCode().trim();
    }

    private String currentUidOrEmail() {
        FirebaseUser fbUser = FirebaseAuth.getInstance().getCurrentUser();
        if (fbUser != null) return fbUser.getUid();
        com.example.jjamyechan.User me = UserManager.getCurrentUser();
        return (me != null && me.getEmail() != null) ? me.getEmail() : "guest";
    }

    private CollectionReference unitSchedulesCol() {
        return db.collection("units").document(currentUnitCode()).collection("schedules");
    }

    private CollectionReference personalSchedulesCol() {
        return db.collection("users").document(currentUidOrEmail()).collection("schedules");
    }

    private CollectionReference postsCol() {
        return db.collection("units").document(currentUnitCode()).collection("posts");
    }

    private CollectionReference commentsCol(String postId) {
        return postsCol().document(postId).collection("comments");
    }

    // ───────── 직렬화 / 역직렬화 헬퍼 ─────────

    private static Map<String, Object> scheduleToMap(ScheduleItem item) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", item.getId());
        map.put("date", item.getDate());
        map.put("title", item.getTitle());
        map.put("startTime", item.getStartTime());
        map.put("endTime", item.getEndTime());
        map.put("location", item.getLocation());
        map.put("type", item.getType());
        map.put("memo", item.getMemo());
        return map;
    }

    private static ScheduleItem scheduleFromDoc(DocumentSnapshot doc) {
        return new ScheduleItem(
                str(doc, "id", doc.getId()),
                str(doc, "date", ""),
                str(doc, "title", ""),
                str(doc, "startTime", ""),
                str(doc, "endTime", ""),
                str(doc, "location", ""),
                str(doc, "type", "부대"),
                str(doc, "memo", "")
        );
    }

    private static Map<String, Object> postToMap(Post post) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", post.getId());
        map.put("title", post.getTitle());
        map.put("content", post.getContent());
        map.put("authorUid", post.getAuthorUid());
        map.put("authorName", post.getAuthorName());
        map.put("createdAt", post.getCreatedAt());
        // 예약 전송한 글(마음의 편지)은 보낼 시각을 저장 시각으로 써요 → 그 시각 전에는 목록에 안 보이고, 쓴 시각도 드러나지 않아요
        long sendAt = post.getSendAtMillis() > 0 ? post.getSendAtMillis() : System.currentTimeMillis();
        map.put("createdAtMillis", sendAt);
        map.put("likes", post.getLikes());
        map.put("likedBy", post.getLikedBy());
        map.put("category", post.getCategory());
        return map;
    }

    private static Post postFromDoc(DocumentSnapshot doc) {
        Post post = new Post(
                str(doc, "id", doc.getId()),
                str(doc, "title", ""),
                str(doc, "content", ""),
                str(doc, "authorUid", ""),
                str(doc, "authorName", ""),
                timeText(doc),
                new ArrayList<>(),
                str(doc, "category", "자유")
        );
        Long likes = doc.getLong("likes");
        post.setLikes(likes != null ? likes.intValue() : 0);
        // 좋아요 누른 사람 목록 (예전 글엔 없을 수 있어요)
        Object likedBy = doc.get("likedBy");
        if (likedBy instanceof List) {
            List<String> ids = new ArrayList<>();
            for (Object id : (List<?>) likedBy) {
                if (id != null) ids.add(id.toString());
            }
            post.setLikedBy(ids);
        }
        return post;
    }

    private static Map<String, Object> commentToMap(Comment comment) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", comment.getId());
        map.put("postId", comment.getPostId());
        map.put("authorUid", comment.getAuthorUid());
        map.put("authorName", comment.getAuthorName());
        map.put("content", comment.getContent());
        map.put("createdAt", comment.getCreatedAt());
        map.put("createdAtMillis", System.currentTimeMillis());
        return map;
    }

    private static Comment commentFromDoc(DocumentSnapshot doc, String postId) {
        return new Comment(
                str(doc, "id", doc.getId()),
                str(doc, "postId", postId),
                str(doc, "authorUid", ""),
                str(doc, "authorName", ""),
                str(doc, "content", ""),
                timeText(doc)
        );
    }

    // 글·댓글 시간 표시. 저장된 "방금 전" 글자 대신, 저장 시각(createdAtMillis)으로 매번 다시 계산해요
    // 예) 30초 전 → "방금 전", 5분 전 → "5분 전", 3시간 전 → "3시간 전", 그보다 오래되면 "12.08"
    private static String timeText(DocumentSnapshot doc) {
        Long millis = doc.getLong("createdAtMillis");
        if (millis == null) {
            return str(doc, "createdAt", "");   // 예전 글은 저장된 글자 그대로
        }
        long diffMinutes = (System.currentTimeMillis() - millis) / 60000;
        if (diffMinutes < 1) return "방금 전";
        if (diffMinutes < 60) return diffMinutes + "분 전";
        if (diffMinutes < 60 * 24) return (diffMinutes / 60) + "시간 전";
        if (diffMinutes < 60 * 24 * 7) return (diffMinutes / (60 * 24)) + "일 전";
        return new java.text.SimpleDateFormat("MM.dd", java.util.Locale.KOREA).format(new java.util.Date(millis));
    }

    private static String str(DocumentSnapshot doc, String field, String def) {
        String value = doc.getString(field);
        return value != null ? value : def;
    }
}
