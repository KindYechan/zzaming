package com.example.jjamyechan;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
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
import com.example.jjamyechan.quest.QuestRank;
import com.example.jjamyechan.quest.QuestViewModel;
import com.example.jjamyechan.quest.QuestXp;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.example.jjamyechan.community.WeeklyScheduleWidgetController;

public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    private WeeklyScheduleWidgetController weeklyScheduleWidgetController;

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

        // [수정 내역]
        // - 최초 원래 코드: binding.btnCalendarAll.setOnClickListener(view -> FeatureNavigator.openCalendar(this));
        // - 수정 의도: 주간 캘린더 위젯 전용 컨트롤러(WeeklyScheduleWidgetController) 초기화 및 클릭/표시 이벤트 통합 바인딩
        // - 수정 내용: weeklyScheduleWidgetController 생성 및 setupWidget() 호출 로직으로 수정
        weeklyScheduleWidgetController = new WeeklyScheduleWidgetController(this, binding.includeCardSchedule);
        weeklyScheduleWidgetController.setupWidget();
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
        if (weeklyScheduleWidgetController != null) {
            weeklyScheduleWidgetController.loadWeeklySchedules();
        }
    }

    // [추가] 행정반에서 끈 기능(캘린더, 퀘스트)은 홈 카드도 숨겨요
    // 행정반 정보는 저장소(나중에는 서버)에서 오니까, 숨기기도 onSuccess 안에서 해요
    private void hideDisabledCards() {
        User user = UserManager.getCurrentUser();

        // [수정 내역]
        // - 원래 코드: binding.cardSchedule.setVisibility(...)
        // - 수정 의도: include_card_schedule 위젯 뷰 가시성(Visibility) 제어
        // - 수정 내용: binding.includeCardSchedule.getRoot() 로 참조 경로 변경
        if (user.getUnitCode() == null) {
            binding.includeCardSchedule.getRoot().setVisibility(View.VISIBLE);
            binding.cardQuest.setVisibility(View.VISIBLE);
            return;
        }

        DataProvider.units().getUnit(user.getUnitCode(), new DataCallback<AdminRoon>() {
            @Override
            public void onSuccess(AdminRoon unit) {
                // 순서: (캘린더, 퀘스트, 진급계산, 게시판, 전파사항, 마편)
                boolean[] features = unit.getFeatures();
                binding.includeCardSchedule.getRoot().setVisibility(features[0] ? View.VISIBLE : View.GONE);
                binding.cardQuest.setVisibility(features[1] ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(Exception e) {
                // 행정반 정보를 못 읽으면 그냥 다 보여 줘요
                binding.includeCardSchedule.getRoot().setVisibility(View.VISIBLE);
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

        // 월급 / 적금 카드
        binding.tvSalaryValue.setText(String.format(Locale.KOREA, "%,d", currentUser.getCurrentSalary()));
        binding.tvSalarySub.setText(getString(R.string.home_salary_dday, currentUser.getSalaryDay()));
        binding.tvSavingValue.setText(String.format(Locale.KOREA, "%,d", currentUser.getTotalSalary()));
        binding.tvSavingSub.setText(getString(R.string.home_saving_progress, currentUser.getSavingAccountPercent()));
    }

    // ───────────── ④ 이번 주 캘린더 카드 ─────────────

    // [수정 내역]
    // - 최초 원래 코드:
    //     for (int i = 0; i < 7; i++) {
    //         if (day.equals(today)) {
    //             cells[i].setBackgroundResource(R.drawable.bg_week_today);
    //             labels[i].setTextColor(ContextCompat.getColor(this, R.color.today_sub));
    //             dates[i].setTextColor(ContextCompat.getColor(this, R.color.on_dark));
    //         } ...
    //     }
    // - 수정 의도: onResume() 시점마다 cells[i].setBackgroundResource(R.drawable.bg_week_today)로 꽉 찬 녹색 배경을 강제 적용하여 컨트롤러의 얇은 테두리(bg_day_today)가 덮어씌워지는 현상 해결
    // - 수정 내용: 중복 렌더링 루프 코드를 제거하고 행정반 가입 여부 제어 후 weeklyScheduleWidgetController.loadWeeklySchedules()만 호출하도록 변경
    private void showWeekCalendar() {
        // [수정 내역]
        // - 최초 원래 코드: showWeekCalendar()에서 cells[i].setBackgroundResource(R.drawable.bg_week_today)로 진한 녹색 배경을 강제 칠하던 로직
        // - 수정 의도: WeeklyScheduleWidgetController에서 얇은 테두리(bg_day_today) 방식으로 렌더링한 스타일을 MainActivity가 덮어씌우는 문제 방지
        // - 수정 내용: 행정반 가입 상태(noUnitCalendar) 제어 및 주간 위젯 렌더링을 컨트롤러(weeklyScheduleWidgetController)로 이관
        boolean hasUnit = FeatureNavigator.hasUnit();
        binding.includeCardSchedule.noUnitCalendar.getRoot().setVisibility(hasUnit ? View.GONE : View.VISIBLE);
        binding.includeCardSchedule.weekRow.setVisibility(hasUnit ? View.VISIBLE : View.GONE);
        binding.includeCardSchedule.itemTodaySchedule.setVisibility(hasUnit ? View.VISIBLE : View.GONE);
        if (!hasUnit) {
            binding.includeCardSchedule.noUnitCalendar.tvNoUnitDesc.setText(R.string.no_unit_desc_calendar);
            binding.includeCardSchedule.noUnitCalendar.btnGoUnit.setOnClickListener(view -> FeatureNavigator.openUnitEntry(this));
            return;   // 여기서 끝나기 때문에 화면 보여주지 않음
        }

        if (weeklyScheduleWidgetController != null) {
            weeklyScheduleWidgetController.loadWeeklySchedules();
        }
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

        // 퀘스트 화면이 쓰는 QuestViewModel 을 그대로 써요.
        // 만들 때 저장소에서 읽어 오고, 처음이면 예시 퀘스트를 채워 줘요.
        QuestViewModel questModel = new QuestViewModel();
        QuestRepository.QuestData data = questModel.getData();
        User user = UserManager.getCurrentUser();

        // 1. 경험치 줄 (layout_xp_preview.xml)
        long totalXp = QuestXp.getTotalXp(QuestXp.getCompletedXp(data));
        binding.xpPerview.tvLevel.setText(String.valueOf(QuestXp.getLevel(totalXp)));
        binding.xpPerview.tvXpName.setText(getString(R.string.xp_name_format, user.getName(), User.rankToKorean(user.getRank())));
        binding.xpPerview.tvXpValue.setText(getString(R.string.xp_value_format, QuestXp.getXpInLevel(totalXp), QuestXp.XP_PER_LEVEL));
        binding.xpPerview.progressXp.setMax((int) QuestXp.XP_PER_LEVEL);
        binding.xpPerview.progressXp.setProgress((int) QuestXp.getXpInLevel(totalXp));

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
        TextView[] ddays = {binding.tvQuest1Dday, binding.tvQuest2Dday};
        TextView[] xps = {binding.tvQuest1Xp, binding.tvQuest2Xp};

        for (int i = 0; i < 2; i++) {
            // 퀘스트에는 마감일이 아직 없어서 D-day 배지는 숨겨요
            ddays[i].setVisibility(View.GONE);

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

            // 동그라미를 누르면 완료 → 저장 → 카드 다시 그리기

            // Todo: 여기서 그냥 버튼 누르면 완료되는 방식이 너무 심심하니깐, 효과 혹은 dialog를 추가해보자요~
            checks[i].setOnClickListener(view -> {
                QuestXp.setCompleted(data, quest, true);
                questModel.save();
                Toast.makeText(this, getString(R.string.home_quest_done, quest.getRewardXp()), Toast.LENGTH_SHORT).show();
                showQuestCard();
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
}
