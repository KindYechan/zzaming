package com.example.jjamyechan;

import android.app.Activity;
import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;

import com.example.jjamyechan.databinding.DialogNotificationsBinding;
import com.example.jjamyechan.databinding.ItemNotificationBinding;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// 상단바 종(🔔) 버튼 → "지난 알림" 창
// 알림 기록은 따로 저장하지 않고, 전파사항을 보낼 때 쌓이는 broadcasts 컬렉션에서 내 부대 것만 읽어 와요
// → 앱이 꺼져 있을 때 받은 알림이나, 알림을 꺼 둔 동안의 전파사항도 여기서 다시 볼 수 있어요
public class NotificationHistoryDialog {
    private static final int MAX_ITEMS = 30;   // 최근 30개까지만

    public static void show(Activity activity) {
        Dialog dialog = new Dialog(activity);
        DialogNotificationsBinding binding = DialogNotificationsBinding.inflate(activity.getLayoutInflater());
        dialog.setContentView(binding.getRoot());
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dialog.show();

        binding.btnClose.setOnClickListener(view -> dialog.dismiss());

        // 행정반에 안 들어갔으면 받을 전파사항도 없어요
        User user = UserManager.getCurrentUser();
        String unitCode = (user != null && user.getUnitCode() != null) ? user.getUnitCode().trim() : "";
        if (unitCode.isEmpty()) {
            binding.tvNotifState.setText(R.string.notif_no_unit);
            return;
        }

        // 내 부대 전파사항만 가져와서 최신순 정렬 (정렬은 앱에서 해요 → Firestore 복합 색인이 필요 없어요)
        FirebaseFirestore.getInstance()
                .collection("broadcasts")
                .whereEqualTo("unitCode", unitCode)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (activity.isFinishing() || !dialog.isShowing()) return;

                    List<DocumentSnapshot> docs = new ArrayList<>(snapshot.getDocuments());
                    docs.sort((a, b) -> Long.compare(millisOf(b), millisOf(a)));

                    if (docs.isEmpty()) {
                        binding.tvNotifState.setText(R.string.notif_empty);
                        return;
                    }

                    binding.tvNotifState.setVisibility(View.GONE);
                    binding.scrollNotif.setVisibility(View.VISIBLE);
                    for (int i = 0; i < docs.size() && i < MAX_ITEMS; i++) {
                        DocumentSnapshot doc = docs.get(i);
                        ItemNotificationBinding item = ItemNotificationBinding.inflate(
                                activity.getLayoutInflater(), binding.listNotif, false);
                        String title = doc.getString("title");
                        item.tvNotifTitle.setText(title != null ? title : activity.getString(R.string.notif_kicker));
                        String body = doc.getString("body");
                        item.tvNotifBody.setText(body != null ? body : "");
                        item.tvNotifTime.setText(timeText(millisOf(doc)));
                        binding.listNotif.addView(item.getRoot());
                    }

                    // 알림이 많으면 창이 화면을 넘지 않게, 목록 높이를 화면의 60%로 제한
                    int maxHeight = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.6);
                    binding.scrollNotif.post(() -> {
                        if (binding.scrollNotif.getHeight() > maxHeight) {
                            ViewGroup.LayoutParams params = binding.scrollNotif.getLayoutParams();
                            params.height = maxHeight;
                            binding.scrollNotif.setLayoutParams(params);
                        }
                    });
                })
                .addOnFailureListener(e -> {
                    if (activity.isFinishing() || !dialog.isShowing()) return;
                    binding.tvNotifState.setText(R.string.notif_failed);
                });
    }

    // createdAt(서버 시각)을 밀리초로. 막 보낸 직후라 아직 값이 없으면 0
    private static long millisOf(DocumentSnapshot doc) {
        Timestamp createdAt = doc.getTimestamp("createdAt");
        return (createdAt != null) ? createdAt.toDate().getTime() : 0;
    }

    // 오늘 보낸 건 "14:05", 그 전 건 "12월 9일 14:05"
    private static String timeText(long millis) {
        if (millis == 0) return "";
        LocalDateTime time = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
        String pattern = time.toLocalDate().equals(LocalDate.now()) ? "HH:mm" : "M월 d일 HH:mm";
        return time.format(DateTimeFormatter.ofPattern(pattern, Locale.KOREAN));
    }
}
