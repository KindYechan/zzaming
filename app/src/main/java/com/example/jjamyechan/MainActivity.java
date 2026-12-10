package com.example.jjamyechan;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.jjamyechan.community.CommunityRepository;
import com.example.jjamyechan.community.model.ScheduleItem;
import com.example.jjamyechan.data.DataCallback;
import com.example.jjamyechan.data.DataProvider;
import com.example.jjamyechan.data.QuestRepository;
import com.example.jjamyechan.databinding.ActivityMainBinding;
import com.example.jjamyechan.quest.Quest;
import com.example.jjamyechan.quest.QuestBundle;
import com.example.jjamyechan.quest.QuestProgress;
import com.example.jjamyechan.quest.QuestRank;
import com.example.jjamyechan.quest.QuestXp;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;

    //-------------------- 알림 권한 런처------------------------
    private final ActivityResultLauncher<String> notificationPermissionLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), new ActivityResultCallback<Boolean>() {
        @Override
        public void onActivityResult(Boolean o) {

        }
    });
    //-------------------- 알림 권한 런처 끝------------------------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 로그인 안 된 상태 -> 로그인 화면
        if (!UserManager.isLoggedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        WindowCompat.enableEdgeToEdge(getWindow());
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);
            return insets;
        });

        User currentUser = UserManager.getCurrentUser();
        // 카드에 값 넣기는 onResume 에서 해요 (onCreate 다음에 항상 onResume 이 불려요)

        // 설정 화면 들어가기
        binding.topBar.btnSettings.setOnClickListener(view -> {
            Intent intent = new Intent(this, SettingActivity.class);
            startActivity(intent);
        });

        // 팀원 화면으로 가기
        // FeatureNavigator.java을 통해서 각자가 구현한 화면으로 이동한다

        binding.btnCalendarAll.setOnClickListener(view -> FeatureNavigator.openCalendar(this));
        binding.btnQuestAll.setOnClickListener(view -> FeatureNavigator.openQuest(this));

        // 바텀 네비게이션
        BottomNavigationView nav = binding.bottomNav.getRoot();
        nav.setSelectedItemId(R.id.nav_home);
        nav.setOnItemSelectedListener(item -> {
            if (item.getItemId() == R.id.nav_admin) {
                if (currentUser.getUnitCode() == null) {
                    Intent intent = new Intent(this, AdminEntryActivity.class);
                    startActivity(intent);
                    finish();
                    return true;
                } else {
                    Intent intent = new Intent(this, AdminRoomActivity.class);
                    startActivity(intent);
                    finish();
                    return true;
                }
            }
            return true;
        });

        // 알림 권한 체크 함수 ---------------------
        requestNotificationPermission();
    }
    // 화면이 보일 때마다 (처음 열 때 + 다른 화면에서 돌아올 때) 최신 값으로 다시 그려요.
    // 캘린더에서 일정을 추가하거나 퀘스트를 완료하고 돌아오면 바로 반영돼요.

    // 앱이 resume상태가 되면 다시 카드를 수정해야 됨
    // 예를 들어 user정보가 바뀌었다거나
    // 퀘스트 혹은 캘린더에 수정이 일어났으면 이를 바로 업데이트 하기 위함
    @Override
    protected void onResume() {
        super.onResume();
        showUserCard();
        showWeekCalendar();
        showQuestCard();
        hideDisabledCards();
    }

    // 행정반에서 끈 기능(캘린더, 퀘스트)은 홈 카드도 숨겨요
    // 행정반 정보는 저장소(나중에는 서버)에서 오니까, 숨기기도 onSuccess 안에서 해요
    private void hideDisabledCards() {
        User user = UserManager.getCurrentUser();

        // 행정반이 없으면 두 카드 모두 보여요 ("행정반에 들어가 주세요" 안내가 나오는 카드)
        if (user.getUnitCode() == null) {
            binding.cardSchedule.setVisibility(View.VISIBLE);
            binding.cardQuest.setVisibility(View.VISIBLE);
            return;
        }

        DataProvider.units().getUnit(user.getUnitCode(), new DataCallback<AdminRoon>() {
            @Override
            public void onSuccess(AdminRoon unit) {
                // 순서: (캘린더, 퀘스트, 진급계산, 게시판, 전파사항, 마편)
                boolean[] features = unit.getFeatures();
                binding.cardSchedule.setVisibility(features[0] ? View.VISIBLE : View.GONE);
                binding.cardQuest.setVisibility(features[1] ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(Exception e) {
                // 행정반 정보를 못 읽으면 그냥 다 보여 줘요
                binding.cardSchedule.setVisibility(View.VISIBLE);
                binding.cardQuest.setVisibility(View.VISIBLE);
            }
        });
    }

    private void showUserCard() {
        // User 카드 설정
        User currentUser = UserManager.getCurrentUser();
        binding.tvRank.setText(User.rankToKorean(currentUser.getRank()));   // "pfc" → "일병"
        binding.tvName.setText(currentUser.getName());
        binding.tvDaysLeft.setText(Long.toString(currentUser.getLeftDays()));
        binding.tvDischargeDate.setText("전역일 " + currentUser.getDischargeDate());

        binding.tvPromotionPercent.setText(Double.toString(currentUser.getServiceProgress()) + '%');
        binding.progressPromotion.setProgress((int) (currentUser.getServiceProgress() * 10));
        binding.tvNextPromotion.setText(getNextPromotionText(currentUser));

        // 월급 / 적금 카드는 병사 봉급표로 계산해서, 간부에게는 맞지 않아요 → 간부면 줄째로 숨기기
        if ("officer".equals(currentUser.getMemberType())) {
            binding.rowMoney.setVisibility(View.GONE);
        } else {
            binding.rowMoney.setVisibility(View.VISIBLE);
            binding.tvSalaryValue.setText(String.format(Locale.KOREA, "%,d", currentUser.getCurrentSalary()));
            binding.tvSalarySub.setText(getString(R.string.home_salary_dday, currentUser.getSalaryDay()));
            binding.tvSavingValue.setText(String.format(Locale.KOREA, "%,d", currentUser.getTotalSalary()));
            binding.tvSavingSub.setText(getString(R.string.home_saving_progress, currentUser.getSavingAccountPercent()));
        }
    }

    // 유저 카드의 진행 막대 왼쪽 글자
    // 병사: "다음 진급일 2027. 03. 01"
    // 간부, 병장(다음 진급 없음): "복무 진행률" (오른쪽 %와 막대는 원래 복무율이라 이름만 바꿔요)
    private String getNextPromotionText(User user) {
        if ("officer".equals(user.getMemberType())) {
            return getString(R.string.home_service_progress);
        }

        // 다음 계급 찾기 (진급일이 이미 저장된 계급은 건너뛰기 — 행정반 진급 카드와 같은 방식)
        String next = User.nextRank(user.getRank());
        while (next != null && user.isPromotedTo(next)) {
            next = User.nextRank(next);
        }
        if (next == null) {
            return getString(R.string.home_service_progress);
        }

        LocalDate date = user.getPromotionDate(next);
        String dateText = date.format(DateTimeFormatter.ofPattern("yyyy. MM. dd"));
        return getString(R.string.home_next_promotion_format, dateText);
    }

    // ───────────── ④ 이번 주 캘린더 카드 ─────────────

    // 요일 칸 7개에 이번 주 날짜를 쓰고, 오늘 칸만 진하게 칠해요

    // 행정반에 들어갔을 경우, 들어가지 않았을 경우를 나눠서 구현
    //
    private void showWeekCalendar() {
        // 행정반이 없으면 보이는 화면
        boolean hasUnit = FeatureNavigator.hasUnit();
        binding.noUnitCalendar.getRoot().setVisibility(hasUnit ? View.GONE : View.VISIBLE);
        binding.weekRow.setVisibility(hasUnit ? View.VISIBLE : View.GONE);
        binding.itemTodaySchedule.setVisibility(hasUnit ? View.VISIBLE : View.GONE);
        if (!hasUnit) {
            binding.noUnitCalendar.tvNoUnitDesc.setText(R.string.no_unit_desc_calendar);
            binding.noUnitCalendar.btnGoUnit.setOnClickListener(view -> FeatureNavigator.openUnitEntry(this));
            return;   // 여기서 끝나기 때문에 화면 보여주지 않음
        }

        // 칸 7개를 배열로 묶어 두면 반복문 하나로 처리할 수 있어요 (월 ~ 일 순서)
        // Layout이랑 view들을 배열로 묶어서 관리를 용이하게 한다.
        LinearLayout[] cells = {binding.weekMon, binding.weekTue, binding.weekWed, binding.weekThu,
                binding.weekFri, binding.weekSat, binding.weekSun};
        TextView[] labels = {binding.tvWeekMonLabel, binding.tvWeekTueLabel, binding.tvWeekWedLabel, binding.tvWeekThuLabel,
                binding.tvWeekFriLabel, binding.tvWeekSatLabel, binding.tvWeekSunLabel};
        TextView[] dates = {binding.tvWeekMonDate, binding.tvWeekTueDate, binding.tvWeekWedDate, binding.tvWeekThuDate,
                binding.tvWeekFriDate, binding.tvWeekSatDate, binding.tvWeekSunDate};
        View[] dots = {binding.dotWeekMonEvent, binding.dotWeekTueEvent, binding.dotWeekWedEvent, binding.dotWeekThuEvent,
                binding.dotWeekFriEvent, binding.dotWeekSatEvent, binding.dotWeekSunEvent};

        LocalDate today = LocalDate.now();
        LocalDate monday = getMonday(today);

        // Todo: 각각의 cell들, 즉 요일을 누르면 해당 요일의 일정이 보이는 방식으로 바꿉시다.
        for (int i = 0; i < 7; i++) {
            LocalDate day = monday.plusDays(i);   // 월요일 + i일
            dates[i].setText(String.valueOf(day.getDayOfMonth()));

            if (day.equals(today)) {
                // 오늘: 진한 배경 + 흰 글자
                cells[i].setBackgroundResource(R.drawable.bg_week_today);
                labels[i].setTextColor(ContextCompat.getColor(this, R.color.today_sub));
                dates[i].setTextColor(ContextCompat.getColor(this, R.color.on_dark));
                dots[i].setBackgroundResource(R.drawable.bg_dot_event_today);
            } else {
                // 다른 날: 배경 없음 + 기본 글자색
                cells[i].setBackground(null);
                labels[i].setTextColor(ContextCompat.getColor(this, R.color.text_muted));
                dates[i].setTextColor(ContextCompat.getColor(this, R.color.text_primary));
                dots[i].setBackgroundResource(R.drawable.bg_dot_event);
            }
            // 점은 일정을 읽어 온 뒤에 켜요. 일단 숨기기 (INVISIBLE = 자리는 남기고 안 보이게)
            dots[i].setVisibility(View.INVISIBLE);
        }

        // 일정 읽어 오기. 결과는 onSuccess 로 와요 → 화면 그리기는 꼭 그 안에서!
        DataProvider.community().fetchServerSchedules(new CommunityRepository.OnScheduleLoadListener() {
            @Override
            public void onSuccess(List<ScheduleItem> scheduleList) {
                // 이번 주 각 날짜에 일정이 하나라도 있으면 점 켜기
                for (int i = 0; i < 7; i++) {
                    String day = monday.plusDays(i).toString();   // "2026-11-27" 모양
                    if (hasScheduleOn(scheduleList, day)) {
                        dots[i].setVisibility(View.VISIBLE);
                    }
                }
                showTodaySchedule(scheduleList, today.toString());
            }

            @Override
            public void onFailure(Exception e) {
                showTodaySchedule(new ArrayList<>(), today.toString());
            }
        });
    }

    // 그 주의 월요일 구하기. 예) 목요일이면 3일 전
    private LocalDate getMonday(LocalDate day) {
        int daysFromMonday = day.getDayOfWeek().getValue() - 1;   // 월=1 … 일=7 이라서 1을 빼요
        return day.minusDays(daysFromMonday);
    }

    // 목록에 그 날짜("yyyy-MM-dd") 일정이 있는지
    private boolean hasScheduleOn(List<ScheduleItem> list, String date) {
        for (ScheduleItem item : list) {
            if (date.equals(item.getDate())) {
                return true;
            }
        }
        return false;
    }

    // 카드 아래쪽 칸: 오늘 일정 하나 보여 주기 (없으면 안내 문구)
    private void showTodaySchedule(List<ScheduleItem> list, String today) {
        ScheduleItem todayItem = null;
        for (ScheduleItem item : list) {
            if (today.equals(item.getDate())) {
                todayItem = item;
                break;   // 첫 번째 것만 쓰고 반복 끝내기
            }
        }

        if (todayItem == null) {
            binding.tvScheduleTime.setVisibility(View.GONE);
            binding.tvScheduleTitle.setText(R.string.home_schedule_empty_title);
            binding.tvScheduleDesc.setText(R.string.home_schedule_empty_desc);
            return;
        }

        // 시작 시간이 비어 있으면 "종일"
        String time = todayItem.getStartTime();
        if (time == null || time.isEmpty()) {
            time = getString(R.string.home_schedule_all_day);
        }
        binding.tvScheduleTime.setVisibility(View.VISIBLE);
        binding.tvScheduleTime.setText(time);
        binding.tvScheduleTitle.setText(todayItem.getTitle());
        binding.tvScheduleDesc.setText(todayItem.getLocation());
    }

    // ───────────── ⑤ 퀘스트 카드 ─────────────

    // 경험치 줄 + 아직 안 한 퀘스트 2개 보여 주기
    private void showQuestCard() {
        // 퀘스트와 마찬가지로 행정반이 존재할때만
        boolean hasUnit = FeatureNavigator.hasUnit();
        binding.noUnitQuest.getRoot().setVisibility(hasUnit ? View.GONE : View.VISIBLE);
        binding.xpPerview.getRoot().setVisibility(hasUnit ? View.VISIBLE : View.GONE);
        binding.listQuest.setVisibility(hasUnit ? View.VISIBLE : View.GONE);
        if (!hasUnit) {
            binding.noUnitQuest.tvNoUnitDesc.setText(R.string.no_unit_desc_quest);
            binding.noUnitQuest.btnGoUnit.setOnClickListener(view -> FeatureNavigator.openUnitEntry(this));
            return;
        }

        User user = UserManager.getCurrentUser();
        if (user == null) return;

        // [서버 연동] 저장소(Firestore)에서 비동기로 퀘스트와 진행도를 읽어 온 뒤 카드 그리기
        DataProvider.quests().loadAll(user.getUnitCode(), user.getEmail(), new DataCallback<QuestRepository.QuestData>() {
            @Override
            public void onSuccess(QuestRepository.QuestData loaded) {
                if (isFinishing() || isDestroyed()) return;
                QuestRepository.QuestData data = (loaded != null) ? loaded : new QuestRepository.QuestData();
                bindQuestCard(data, user);
            }

            @Override
            public void onFailure(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                bindQuestCard(new QuestRepository.QuestData(), user);
            }
        });
    }

    private void bindQuestCard(QuestRepository.QuestData data, User user) {
        // 1. 경험치 줄 (layout_xp_preview.xml) — 퀘스트 화면과 동일한 구간별 레벨업 기준으로 계산
        long completedXp = QuestXp.getCompletedXp(data);
        QuestXp.XpState xpState = QuestXp.calculate(completedXp, data.levelRequirements);
        binding.xpPerview.tvLevel.setText(String.valueOf(xpState.level));
        binding.xpPerview.tvXpName.setText(getString(R.string.xp_name_format, user.getName(), User.rankToKorean(user.getRank())));
        binding.xpPerview.tvXpValue.setText(getString(R.string.xp_value_format, xpState.currentXp, (long) xpState.nextLevelXp));
        binding.xpPerview.progressXp.setMax(xpState.nextLevelXp);
        binding.xpPerview.progressXp.setProgress((int) Math.min(xpState.currentXp, xpState.nextLevelXp));

        // 2. 아직 안 한 퀘스트 고르기 (내 계급 퀘스트만. 간부는 전부)
        QuestRank myRank = QuestXp.toQuestRank(user.getRank());
        List<Quest> todo = new ArrayList<>();
        for (Quest quest : data.quests) {
            QuestBundle bundle = QuestXp.findBundle(data, quest);
            boolean rightRank = (myRank == null) || (bundle != null && bundle.getRank() == myRank);
            if (rightRank && !QuestXp.isCompleted(data, quest)) {
                todo.add(quest);
            }
        }

        // 3. 줄 두 개에 채우기
        // 퀘스트 미리보기는 두 개 까지 보여줍니다.
        LinearLayout[] rows = {binding.rowQuest1, binding.rowQuest2};
        View[] checks = {binding.checkQuest1, binding.checkQuest2};
        TextView[] titles = {binding.tvQuest1Title, binding.tvQuest2Title};
        TextView[] dues = {binding.tvQuest1Due, binding.tvQuest2Due};
        TextView[] xps = {binding.tvQuest1Xp, binding.tvQuest2Xp};

        for (int i = 0; i < 2; i++) {
            if (i >= todo.size()) {
                rows[i].setVisibility(View.GONE);   // 보여 줄 퀘스트가 모자라면 줄 숨기기
                continue;                           // 아래는 건너뛰고 다음 줄로
            }

            Quest quest = todo.get(i);
            QuestBundle bundle = QuestXp.findBundle(data, quest);
            rows[i].setVisibility(View.VISIBLE);
            checks[i].setVisibility(View.VISIBLE);
            dues[i].setVisibility(View.VISIBLE);
            xps[i].setVisibility(View.VISIBLE);
            titles[i].setText(quest.getTitle());
            dues[i].setText(bundle != null ? bundle.getName() : "");   // 마감일 자리에 묶음 이름
            xps[i].setText(getString(R.string.quest_xp_reward_format, quest.getRewardXp()));

            // 동그라미를 누르면 완료 → 해당 퀘스트 진행도 1건만 즉시 서버 저장 → 카드 다시 그리기
            checks[i].setOnClickListener(view -> {
                QuestXp.setCompleted(data, quest, true);
                DataProvider.quests().saveProgress(
                        user.getEmail(),
                        new QuestProgress(quest.getQuestId(), true),
                        null
                );
                Toast.makeText(this, getString(R.string.home_quest_done, quest.getRewardXp()), Toast.LENGTH_SHORT).show();
                bindQuestCard(data, user);
            });
            rows[i].setOnClickListener(view -> FeatureNavigator.openQuest(this));
        }

        // 할 퀘스트가 하나도 없으면 첫 줄에 안내 문구만
        if (todo.isEmpty()) {
            binding.rowQuest1.setVisibility(View.VISIBLE);
            binding.checkQuest1.setVisibility(View.GONE);
            binding.tvQuest1Due.setVisibility(View.GONE);
            binding.tvQuest1Xp.setVisibility(View.GONE);
            binding.tvQuest1Title.setText(R.string.home_quest_empty);
            binding.rowQuest1.setOnClickListener(view -> FeatureNavigator.openQuest(this));
        }
    }

    // -------------------- 알림권한 확인 -------------------------
    private void requestNotificationPermission() {
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) { //체크한번 함, checkSelfPermission, 리턴값이, PackageManager.PERMISSION_GRANTED, 상수로 되어있음
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }
    // --------------------- 알림권한 확인 끝 ----------------------
}
