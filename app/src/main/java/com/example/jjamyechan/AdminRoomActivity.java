package com.example.jjamyechan;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.jjamyechan.community.CommunityRepository;
import com.example.jjamyechan.community.model.Post;
import com.example.jjamyechan.community.model.ScheduleItem;
import com.example.jjamyechan.data.DataCallback;
import com.example.jjamyechan.data.DataProvider;
import com.example.jjamyechan.data.QuestRepository;
import com.example.jjamyechan.quest.Quest;
import com.example.jjamyechan.quest.QuestBundle;
import com.example.jjamyechan.quest.QuestProgress;
import com.example.jjamyechan.quest.QuestRank;
import com.example.jjamyechan.quest.QuestXp;
import com.example.jjamyechan.databinding.ActivityAdminRoomBinding;
import com.example.jjamyechan.databinding.DialogBroadcastBinding;
import com.example.jjamyechan.databinding.DialogLetterBinding;
import com.example.jjamyechan.databinding.PopupRoomMenuBinding;
import com.example.jjamyechan.databinding.SheetCreateStep1Binding;
import com.example.jjamyechan.databinding.SheetCreateStep2Binding;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// 실제 행정반 화면입니다. 각 기능들을 사용할 지 여부에 따라 화면 구성이 달라집니다.
// 사용 기능 켜고 끄기 → ≡ 메뉴의 "편집" (showEditSheet)
// Todo: 행정반 전파사항 노티피케이션

public class AdminRoomActivity extends AppCompatActivity {
    private ActivityAdminRoomBinding binding;

    // 저장소에서 읽어 온 내 행정반 (편집할 때 이 값을 고쳐서 다시 저장해요)
    private AdminRoon currentUnit;
    private String shownQuestId;   // 행정반 퀘스트 카드에 지금 보여 주는 퀘스트 (체크해도 카드가 바뀌지 않게 기억)
    private LocalDate selectedMiniDay;   // 캘린더 카드에서 고른 날 (처음에는 오늘)
    // 기능 사용 여부 (캘린더, 퀘스트, 진급계산, 게시판, 전파사항, 마편)
    // 메뉴를 열 때 꺼진 기능을 숨기려고 기억해 둬요. 읽어 오기 전에는 전부 켜짐
    private boolean[] features = {true, true, true, true, true, true};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        binding = ActivityAdminRoomBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);
            return insets;
        });

        // 행정반 이름과 기능 켜고 끄기 (저장소에서 읽어 온 뒤에 그려요)
        showUnitInfo();

        // 행정반 전파사항
        binding.cardBroadcast.setOnClickListener(view -> {
            // 전파사항은 관리자만 보낼 수 있어요. 대원이 누르면 안내만 하고 끝
            if (!UserManager.canManageUnit()) {
                Toast.makeText(this, R.string.room_only_manager, Toast.LENGTH_SHORT).show();
                return;
            }

            // dialog 생성부
            Dialog dialog = new Dialog(this);
            DialogBroadcastBinding dialogBinding = DialogBroadcastBinding.inflate(getLayoutInflater());
            dialog.setContentView(dialogBinding.getRoot());
            // dialog 배경 투명색으로, 크기 xml파일에 맞추기
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dialog.show();

            // x, 취소 버튼 누르면
            dialogBinding.btnClose.setOnClickListener(view2 -> {
                dialog.dismiss();
            });
            dialogBinding.btnCancel.setOnClickListener(view2 -> {
                dialog.dismiss();
            });

            // 제출 버튼 누르면 (노티피케이션을 구현합시다!)
            dialogBinding.btnSubmit.setOnClickListener(view2 -> {
                String broadcast = dialogBinding.etBroadcast.getText().toString().trim();
                int broadcastType = dialogBinding.rgBroadcastType.getCheckedRadioButtonId();
                if (broadcast.isEmpty()) {
                    dialogBinding.etBroadcast.setError("전파 사항을 입력해주세요");
                    return;
                }


                String type;
                String title;
                String toastMsg;
                // 식사의 경우
                if (broadcastType == R.id.rb_type_meal) {
                    type = "meal";
                    title = "[식사] 행정반 전파사항";
                    toastMsg = "대원들에게 식사 알림을 전파하였습니다";
                }
                // 호출의 경우
                else if (broadcastType == R.id.rb_type_call) {
                    type = "call";
                    title = "[호출] 행정반 전파사항";
                    toastMsg = "대원들에게 호출 알림을 전파하였습니다";
                }
                // 긴급의 경우
                else {
                    type = "urgent";
                    title = "[긴급] 행정반 전파사항";
                    toastMsg = "대원들에게 긴급 알림을 전파하였습니다";
                }

                //-------------------- 알림 FCM 추가 ------------------------
                User me = UserManager.getCurrentUser();
                String unitCode = (me != null) ? me.getUnitCode() : null;

                // 연타(중복 발송) 방지
                dialogBinding.btnSubmit.setEnabled(false);

                // 알림 보내기(Firestore 이용)
                PushManager.sendBroadcast(unitCode, type, title, broadcast, new DataCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        Toast.makeText(AdminRoomActivity.this, toastMsg, Toast.LENGTH_LONG).show();
                        dialog.dismiss();
                    }

                    @Override
                    public void onFailure(Exception e) {
                        dialogBinding.btnSubmit.setEnabled(true);
                        String msg = (e != null && e.getMessage() != null) ? e.getMessage() : "알 수 없는 오류";
                        Toast.makeText(AdminRoomActivity.this, "전파 전송 실패: " + msg, Toast.LENGTH_SHORT).show();
                    }
                });
            });
        });

        // 진급계산기
        binding.cardPromotion.setOnClickListener(view -> {
            Intent intent = new Intent(this, PromotionActivity.class);
            startActivity(intent);
        });

        // 마음의 편지
        binding.cardLetter.setOnClickListener(view -> {
            showLettetDialog();
        });

        // 팝업 햄버거버튼
        binding.btnRoomMenu.setOnClickListener(view -> {
            // 팝업 생성부
            PopupRoomMenuBinding menuBinding = PopupRoomMenuBinding.inflate(getLayoutInflater());
            // 화면이 먹어서 dimen에 있는 width를 불러와서 화면에 적용
            int width = getResources().getDimensionPixelSize(R.dimen.popup_menu_width);
            PopupWindow popup = new PopupWindow(menuBinding.getRoot(), width, ViewGroup.LayoutParams.WRAP_CONTENT, true);
            // 그림자
            popup.setElevation(16);
            popup.showAsDropDown(binding.btnRoomMenu);

            // 편집은 관리자 메뉴라서 대원에게는 안 보여요
            if (UserManager.canManageUnit()) {
                menuBinding.menuItemEdit.setVisibility(View.VISIBLE);
            } else {
                menuBinding.menuItemEdit.setVisibility(View.GONE);
            }
            // 로그 기능은 이번 버전에서 빼기로 해서 누구에게나 숨겨요
            menuBinding.menuItemLog.setVisibility(View.GONE);

            // 행정반에서 끈 기능은 메뉴에서도 숨겨요
            // 순서: features = (캘린더, 퀘스트, 진급계산, 게시판, 전파사항, 마편)
            menuBinding.menuItemCalendar.setVisibility(features[0] ? View.VISIBLE : View.GONE);
            menuBinding.menuItemQuest.setVisibility(features[1] ? View.VISIBLE : View.GONE);
            menuBinding.menuItemCalculator.setVisibility(features[2] ? View.VISIBLE : View.GONE);
            menuBinding.menuItemBoard.setVisibility(features[3] ? View.VISIBLE : View.GONE);
            menuBinding.menuItemLetter.setVisibility(features[5] ? View.VISIBLE : View.GONE);

            // 편집: 행정반 정보와 사용할 기능을 다시 고르기
            menuBinding.menuItemEdit.setOnClickListener(view2 -> {
                popup.dismiss();
                showEditSheet();
            });

            menuBinding.menuItemLetter.setOnClickListener(view2 -> {
                popup.dismiss();
                showLettetDialog();
            });
            // 팀원 화면 연결
            // FeatureNavigator 에 구현된 메소드로 이동
            menuBinding.menuItemQuest.setOnClickListener(view2 -> {
                popup.dismiss();
                FeatureNavigator.openQuest(this);
            });
            menuBinding.menuItemCalendar.setOnClickListener(view2 -> {
                popup.dismiss();
                FeatureNavigator.openCalendar(this);
            });
            menuBinding.menuItemBoard.setOnClickListener(view2 -> {
                popup.dismiss();
                FeatureNavigator.openBoard(this);
            });
            menuBinding.menuItemCalculator.setOnClickListener(view2 -> {
                popup.dismiss();
                startActivity(new Intent(this, PromotionActivity.class));
            });
        });

        // FeatureNavigator.java에서 구현해두었습니다
        // 카드에서 팀원 화면으로 가기
        binding.btnQuestDetail.setOnClickListener(view -> FeatureNavigator.openQuest(this));
        binding.btnCalendarDetail.setOnClickListener(view -> FeatureNavigator.openCalendar(this));
        binding.cardBoard.setOnClickListener(view -> FeatureNavigator.openBoard(this));
        binding.btnUnreadNotice.setOnClickListener(view -> FeatureNavigator.openBoard(this));

        // 바텀 네비게이션
        BottomNavigationView nav = binding.bottomNav.getRoot();
        nav.setSelectedItemId(R.id.nav_admin);
        nav.setOnItemSelectedListener(item -> {
            if (item.getItemId() == R.id.nav_home) {
                Intent intent = new Intent(this, MainActivity.class);
                startActivity(intent);
                finish();
                return true;
            }
            return true;
        });
    }

    // 화면이 보일 때마다 (처음 + 다른 화면에서 돌아올 때) 최신 값으로 다시 그려요
    @Override
    protected void onResume() {
        super.onResume();
        showSummaryDate();
        showMiniWeek();
        showRoomQuests();
        showBoardInfo();
        showPromotionInfo();
    }

    // ───────────── 행정반 이름 + 기능 켜고 끄기 ─────────────

    // 가입한 행정반을 저장소(나중에는 서버)에서 읽어 와서 그려요.
    // 결과는 onSuccess 로 오니까, 화면 그리기(applyUnit)도 그 안에서 불러요.
    private void showUnitInfo() {
        User user = UserManager.getCurrentUser();

        // 가입 정보가 없으면 (예전 방식) Intent 로 받은 값으로 그리기
        if (user.getUnitCode() == null) {
            applyUnit(getIntent().getStringExtra("unit_name"), getIntent().getBooleanArrayExtra("feature"));
            return;
        }

        DataProvider.units().getUnit(user.getUnitCode(), new DataCallback<AdminRoon>() {
            @Override
            public void onSuccess(AdminRoon unit) {
                currentUnit = unit;   // 편집할 때 쓰려고 기억

                // 닉네임이 있으면 닉네임, 없으면 부대 이름
                String name = unit.getNickname();
                if (name == null || name.isEmpty()) {
                    name = unit.getUnitName();
                }
                applyUnit(name, unit.getFeatures());
                showUnitCode(unit);
            }

            @Override
            public void onFailure(Exception e) {
                applyUnit(getIntent().getStringExtra("unit_name"), getIntent().getBooleanArrayExtra("feature"));
            }
        });
    }

    // 제목, 카드 보이기/숨기기
    // feature 순서: (캘린더, 퀘스트, 진급계산, 게시판, 전파사항, 마편)
    private void applyUnit(String unitName, boolean[] feature) {
        if (feature == null) {
            feature = new boolean[]{true, true, true, true, true, true};
        }
        features = feature;   // 메뉴를 열 때 쓰려고 기억
        binding.tvRoomTitle.setText(getString(R.string.unit_name, unitName));
        binding.btnUnreadNotice.setVisibility(feature[3] ? View.VISIBLE : View.GONE);
        binding.btnUrgentQuest.setVisibility(feature[1] ? View.VISIBLE : View.GONE);

        // 캘린더 카드 보이게할지
        binding.cardRoomCalendar.setVisibility(feature[0] ? View.VISIBLE : View.GONE);
        // 퀘스트 카드 보이게할지
        binding.cardRoomQuest.setVisibility(feature[1] ? View.VISIBLE : View.GONE);
        // 진급 카드 보이게할지
        binding.cardPromotion.setVisibility(feature[2] ? View.VISIBLE : View.GONE);
        // 게시판 카드 보이게할지
        binding.cardBoard.setVisibility(feature[3] ? View.VISIBLE : View.GONE);
        // 전파사항 카드 보이게할지
        binding.cardBroadcast.setVisibility(feature[4] ? View.VISIBLE : View.GONE);
        // 마음의 편지 카드 보이게할지
        binding.cardLetter.setVisibility(feature[5] ? View.VISIBLE : View.GONE);
    }

    // 머리의 작은 글자: "제3보병사단 · 부대 코드 A7K2QX"
    // 누르면 코드가 복사돼서, 대원들에게 메신저로 바로 보낼 수 있어요
    private void showUnitCode(AdminRoon unit) {
        // 끝에 내 역할도 붙여요: "제3보병사단 · 부대 코드 A7K2QX · 관리자"
        String myRole;
        if (UserManager.canManageUnit()) {
            myRole = getString(R.string.role_manager);
        } else {
            myRole = getString(R.string.role_member);
        }
        binding.tvRoomUnit.setText(getString(R.string.room_unit_with_code_role, unit.getUnitName(), unit.getUnitCode(), myRole));
        binding.tvRoomUnit.setOnClickListener(view -> {
            // ClipboardManager = 폰의 "복사하기/붙여넣기" 저장 공간
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("unit code", unit.getUnitCode()));
            Toast.makeText(this, R.string.room_code_copied, Toast.LENGTH_SHORT).show();
        });
    }

    // ───────────── 요약 카드: 오늘 날짜와 시간 ─────────────

    private void showSummaryDate() {
        // "M월 d일 EEEE" → "11월 27일 금요일" (EEEE = 요일 전체 이름)
        DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN);
        DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm");
        binding.tvSummaryDate.setText(LocalDate.now().format(dateFormat));
        binding.tvSummaryTime.setText(LocalTime.now().format(timeFormat));
    }

    // ───────────── 캘린더 카드: 이번 주 월~금 ─────────────

    private void showMiniWeek() {
        LinearLayout[] cells = {binding.miniMon, binding.miniTue, binding.miniWed, binding.miniThu, binding.miniFri};
        TextView[] labels = {binding.tvMiniMonLabel, binding.tvMiniTueLabel, binding.tvMiniWedLabel, binding.tvMiniThuLabel, binding.tvMiniFriLabel};
        TextView[] dates = {binding.tvMiniMonDate, binding.tvMiniTueDate, binding.tvMiniWedDate, binding.tvMiniThuDate, binding.tvMiniFriDate};

        LocalDate today = LocalDate.now();
        LocalDate monday = today.minusDays(today.getDayOfWeek().getValue() - 1);   // 월=1 … 일=7

        // 고른 날이 없거나 지난주 날짜면 오늘로 (주말이면 오늘 칸이 없어서 아무 칸도 칠해지지 않아요)
        if (selectedMiniDay == null || selectedMiniDay.isBefore(monday) || selectedMiniDay.isAfter(monday.plusDays(6))) {
            selectedMiniDay = today;
        }

        for (int i = 0; i < 5; i++) {
            LocalDate day = monday.plusDays(i);
            dates[i].setText(String.valueOf(day.getDayOfMonth()));

            if (day.equals(selectedMiniDay)) {
                // 고른 날: 진한 칸
                cells[i].setBackgroundResource(R.drawable.bg_mini_week_active);
                labels[i].setTextColor(ContextCompat.getColor(this, R.color.mini_week_sub));
                dates[i].setTextColor(ContextCompat.getColor(this, R.color.on_dark));
            } else {
                cells[i].setBackground(null);
                labels[i].setTextColor(ContextCompat.getColor(this, R.color.text_muted));
                // 다른 날을 골랐을 때도 오늘이 어디인지 보이게 오늘 숫자만 초록색
                dates[i].setTextColor(ContextCompat.getColor(this, day.equals(today) ? R.color.forest_500 : R.color.text_primary));
            }

            // 요일 칸을 누르면 그날 일정으로 바꿔 보여 주기
            cells[i].setOnClickListener(view -> {
                selectedMiniDay = day;
                showMiniWeek();
            });
        }

        showTodaySchedules(selectedMiniDay.toString());
    }

    // 캘린더 카드 아래 두 칸: 고른 날의 일정을 두 개까지 보여 줘요 (홈의 showTodaySchedule 과 같은 방식)
    private void showTodaySchedules(String today) {
        DataProvider.community().fetchServerSchedules(new CommunityRepository.OnScheduleLoadListener() {
            @Override
            public void onSuccess(List<ScheduleItem> scheduleList) {
                if (isFinishing() || isDestroyed()) return;
                // 서버 응답을 기다리는 사이 다른 요일을 눌렀으면 이 결과는 버리기 (늦게 온 응답이 덮어쓰지 않게)
                if (selectedMiniDay != null && !today.equals(selectedMiniDay.toString())) return;
                List<ScheduleItem> todayList = new ArrayList<>();
                for (ScheduleItem item : scheduleList) {
                    if (today.equals(item.getDate())) {
                        todayList.add(item);
                    }
                }
                // 추가한 순서가 아니라 시작 시간이 빠른 순서로 (시간 없는 종일 일정이 맨 앞)
                todayList.sort((a, b) -> {
                    String ta = (a.getStartTime() != null) ? a.getStartTime() : "";
                    String tb = (b.getStartTime() != null) ? b.getStartTime() : "";
                    return ta.compareTo(tb);
                });
                bindTodaySchedules(todayList);
            }

            @Override
            public void onFailure(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                bindTodaySchedules(new ArrayList<>());
            }
        });
    }

    private void bindTodaySchedules(List<ScheduleItem> todayList) {
        View[] items = {binding.itemEvent1, binding.itemEvent2};
        TextView[] times = {binding.tvEvent1Time, binding.tvEvent2Time};
        TextView[] titles = {binding.tvEvent1Title, binding.tvEvent2Title};
        TextView[] places = {binding.tvEvent1Place, binding.tvEvent2Place};

        // 오늘 일정이 없으면 첫 칸에 안내 문구, 둘째 칸은 숨기기
        if (todayList.isEmpty()) {
            items[0].setVisibility(View.VISIBLE);
            times[0].setVisibility(View.GONE);
            boolean isToday = selectedMiniDay == null || selectedMiniDay.equals(LocalDate.now());
            titles[0].setText(isToday ? R.string.home_schedule_empty_title : R.string.room_schedule_empty_day);
            places[0].setText(R.string.home_schedule_empty_desc);
            items[1].setVisibility(View.GONE);
            return;
        }

        for (int i = 0; i < 2; i++) {
            if (i >= todayList.size()) {
                items[i].setVisibility(View.GONE);
                continue;
            }
            ScheduleItem item = todayList.get(i);
            String time = item.getStartTime();
            if (time == null || time.isEmpty()) {
                time = getString(R.string.home_schedule_all_day);   // 시작 시간이 없으면 "종일"
            }
            items[i].setVisibility(View.VISIBLE);
            times[i].setVisibility(View.VISIBLE);
            times[i].setText(time);
            titles[i].setText(item.getTitle());
            places[i].setText(item.getLocation());
        }
    }

    // ───────────── 퀘스트: 요약 카드의 "긴박한 퀘스트" + 퀘스트 카드 ─────────────

    private void showRoomQuests() {
        User user = UserManager.getCurrentUser();
        if (user == null) return;

        // [서버 연동] 저장소(Firestore)에서 비동기로 퀘스트를 읽어 온 뒤 그리기
        DataProvider.quests().loadAll(user.getUnitCode(), user.getEmail(), new DataCallback<QuestRepository.QuestData>() {
            @Override
            public void onSuccess(QuestRepository.QuestData loaded) {
                if (isFinishing() || isDestroyed()) return;
                QuestRepository.QuestData data = (loaded != null) ? loaded : new QuestRepository.QuestData();
                bindRoomQuests(data);
            }

            @Override
            public void onFailure(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                bindRoomQuests(new QuestRepository.QuestData());
            }
        });
    }

    private void bindRoomQuests(QuestRepository.QuestData data) {
        // 경험치 줄 (layout_xp_preview.xml) — 홈 화면(MainActivity.bindQuestCard)과 같은 계산
        // 아래 "남은 퀘스트가 없으면 return" 보다 먼저 그려야, 퀘스트를 다 끝낸 사람도 내 경험치가 보여요
        User user = UserManager.getCurrentUser();
        if (user != null) {
            long completedXp = QuestXp.getCompletedXp(data);
            QuestXp.XpState xpState = QuestXp.calculate(completedXp, data.levelRequirements);
            binding.xpPerview.tvLevel.setText(String.valueOf(xpState.level));
            binding.xpPerview.tvXpName.setText(getString(R.string.xp_name_format, user.getName(), User.rankToKorean(user.getRank())));
            binding.xpPerview.tvXpValue.setText(getString(R.string.xp_value_format, xpState.currentXp, (long) xpState.nextLevelXp));
            binding.xpPerview.progressXp.setMax(xpState.nextLevelXp);
            binding.xpPerview.progressXp.setProgress((int) Math.min(xpState.currentXp, xpState.nextLevelXp));
        }

        // 카드에 보여 줄 퀘스트 고르기
        // 1) 방금 체크한 퀘스트가 있으면 그대로 둬요 → 카드가 바뀌지 않아서, 잘못 눌러도 다시 눌러 취소할 수 있어요
        // 2) 없으면 아직 완료하지 않은 첫 번째 퀘스트 (내 계급 퀘스트만. 간부는 전부 — 홈의 퀘스트 카드와 같은 기준)
        QuestRank myRank = (user != null) ? QuestXp.toQuestRank(user.getRank()) : null;
        Quest next = null;
        for (Quest quest : data.quests) {
            if (quest.getQuestId().equals(shownQuestId)) {
                next = quest;
                break;
            }
        }
        if (next == null) {
            for (Quest quest : data.quests) {
                QuestBundle bundle = QuestXp.findBundle(data, quest);
                boolean rightRank = (myRank == null) || (bundle != null && bundle.getRank() == myRank);
                if (rightRank && !QuestXp.isCompleted(data, quest)) {
                    next = quest;
                    break;
                }
            }
        }


        // 카드 줄이나 요약 카드의 "다음 퀘스트"를 누르면 퀘스트 화면으로
        binding.rowRoomQuest.setOnClickListener(view -> FeatureNavigator.openQuest(this));
        binding.btnUrgentQuest.setOnClickListener(view -> FeatureNavigator.openQuest(this));

        if (next == null) {
            binding.tvUrgentQuest.setText(R.string.room_quest_empty);
            binding.tvRoomQuestName.setText(R.string.room_quest_empty);
            binding.tvRoomQuestDesc.setText("");
            binding.tvRoomQuestReward.setText("");
            binding.checkRoomQuest.setVisibility(View.GONE);   // 할 퀘스트가 없으면 동그라미도 숨기기
            return;
        }

        boolean completed = QuestXp.isCompleted(data, next);
        binding.checkRoomQuest.setVisibility(View.VISIBLE);
        binding.checkRoomQuest.setBackgroundResource(completed ? R.drawable.bg_quest_check_done : R.drawable.bg_quest_check);
        binding.tvRoomQuestName.setAlpha(completed ? 0.5f : 1f);   // 완료한 퀘스트는 흐리게
        binding.tvUrgentQuest.setText(next.getTitle());
        binding.tvRoomQuestName.setText(next.getTitle());
        binding.tvRoomQuestDesc.setText(next.getDescription());
        binding.tvRoomQuestReward.setText(getString(R.string.quest_xp_reward_format, next.getRewardXp()));

        // 동그라미를 누를 때마다 완료 ↔ 취소 → 그 퀘스트 진행도 1건만 서버에 저장 → 카드 다시 그리기
        // 다시 그려도 같은 퀘스트가 남아 있고 (shownQuestId), 동그라미 모양과 경험치 줄만 바뀌어요
        final Quest shown = next;
        binding.checkRoomQuest.setOnClickListener(view -> {
            boolean nowCompleted = !QuestXp.isCompleted(data, shown);
            shownQuestId = shown.getQuestId();
            QuestXp.setCompleted(data, shown, nowCompleted);
            DataProvider.quests().saveProgress(
                    user.getEmail(),
                    new QuestProgress(shown.getQuestId(), nowCompleted),
                    null
            );
            if (nowCompleted) {
                Toast.makeText(this, getString(R.string.home_quest_done, shown.getRewardXp()), Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, R.string.room_quest_undo, Toast.LENGTH_SHORT).show();
            }
            bindRoomQuests(data);
        });
    }

    // ───────────── 게시판: 공지 수 (전체 글 수는 마음의 편지 수가 드러나서 안 보여요) ─────────────

    private void showBoardInfo() {
        DataProvider.community().fetchServerPosts(new CommunityRepository.OnPostLoadListener() {
            @Override
            public void onSuccess(List<Post> postList) {
                // 공지 글만 세기
                int noticeCount = 0;
                for (Post post : postList) {
                    if ("공지".equals(post.getCategory())) {
                        noticeCount++;
                    }
                }
                // 누가 무엇을 읽었는지는 아직 저장하지 않아서, "미확인"이 아니라 공지 전체 수예요
                binding.tvUnreadCount.setText(getString(R.string.room_unread_count_format, noticeCount));
                binding.tvBoardSub.setText(getString(R.string.room_board_sub_format, noticeCount));
            }

            @Override
            public void onFailure(Exception e) {
                binding.tvUnreadCount.setText(getString(R.string.room_unread_count_format, 0));
                binding.tvBoardSub.setText(getString(R.string.room_board_sub_format, 0));
            }
        });
    }

    // ───────────── 진급계산기 카드: 다음 진급까지 D-day ─────────────

    private void showPromotionInfo() {
        User user = UserManager.getCurrentUser();

        // 간부는 계급 진급이 없어서 안내 문구만
        if ("officer".equals(user.getMemberType())) {
            binding.tvPromotionSub.setText(R.string.room_promotion_sub_officer);
            return;
        }

        LocalDate today = LocalDate.now();
        String next = User.nextRank(user.getRank());
        // 진급일이 이미 저장된 계급은 건너뛰기 (예: 계급은 이병인데 일병 진급일이 저장돼 있으면 → 상병)
        while (next != null && user.isPromotedTo(next)) {
            next = User.nextRank(next);
        }

        // 병장이면 다음 진급이 없으니 전역까지
        if (next == null) {
            long daysLeft = ChronoUnit.DAYS.between(today, LocalDate.parse(user.getDischargeDate()));
            binding.tvPromotionSub.setText(getString(R.string.room_promotion_sub_discharge, daysLeft));
            return;
        }

        long days = ChronoUnit.DAYS.between(today, user.getPromotionDate(next));
        if (days < 0) {
            days = 0;   // 예정일이 지났는데 진급일이 저장 안 된 경우 (진급 누락) → D-0 으로
        }
        binding.tvPromotionSub.setText(getString(R.string.room_promotion_sub_format, User.rankToKorean(next), days));
    }

    // ───────────── 행정반 편집 (≡ 메뉴 → 편집) ─────────────

    // 행정반을 만들 때 쓴 바텀시트 두 장(AdminEntryActivity)을 그대로 다시 써요.
    // 다른 점은 딱 두 가지:
    //   1. 칸들을 지금 저장된 값으로 미리 채워 둬요
    //   2. 마지막에 createUnit(새로 만들기) 대신 saveUnit(덮어쓰기)을 불러요
    private void showEditSheet() {
        // 아직 행정반 정보를 못 읽었으면 편집할 것이 없어요
        if (currentUnit == null) {
            return;
        }

        // ── 1단계: 부대 정보 ──
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        SheetCreateStep1Binding step1 = SheetCreateStep1Binding.inflate(getLayoutInflater());
        sheet.setContentView(step1.getRoot());

        step1.tvSheetKicker.setText(R.string.room_edit_kicker_step1);
        step1.etUnitName.setText(currentUnit.getUnitName());
        step1.etUnitNickname.setText(currentUnit.getNickname());
        step1.etUnitDesc.setText(currentUnit.getDescription());
        // 스피너는 글자가 아니라 "몇 번째 칸"으로 골라요 → 저장된 글자가 몇 번째인지 찾기
        step1.spUnitType.setSelection(findIndex(R.array.unit_types, currentUnit.getUnitType()));
        sheet.show();

        step1.btnClose.setOnClickListener(view -> sheet.dismiss());

        step1.btnNext.setOnClickListener(view -> {
            String unitName = step1.etUnitName.getText().toString().trim();
            if (unitName.isEmpty()) {
                step1.etUnitName.setError("부대명을 입력해주세요");
                return;
            }

            // ── 2단계: 기능 + 관리 설정 ──
            sheet.dismiss();
            BottomSheetDialog sheet2 = new BottomSheetDialog(this);
            SheetCreateStep2Binding step2 = SheetCreateStep2Binding.inflate(getLayoutInflater());
            sheet2.setContentView(step2.getRoot());

            step2.tvSheetKicker.setText(R.string.room_edit_kicker_step2);
            step2.btnSubmit.setText(R.string.room_edit_submit);
            // 지금 켜져 있는 기능에 체크 (순서: 캘린더, 퀘스트, 진급계산, 게시판, 전파사항, 마편)
            boolean[] now = currentUnit.getFeatures();
            step2.cbFeatureCalendar.setChecked(now[0]);
            step2.cbFeatureQuest.setChecked(now[1]);
            step2.cbFeaturePromotion.setChecked(now[2]);
            step2.cbFeatureNotice.setChecked(now[3]);
            step2.cbFeatureAlert.setChecked(now[4]);
            step2.cbFeatureLetter.setChecked(now[5]);
            step2.spEditPermission.setSelection(findIndex(R.array.edit_permissions, currentUnit.getEditPermission()));
            step2.swActivityLog.setChecked(currentUnit.isActivityLog());
            sheet2.show();

            step2.btnClose.setOnClickListener(view2 -> sheet2.dismiss());
            step2.btnPrev.setOnClickListener(view2 -> {
                sheet2.dismiss();
                sheet.show();
            });

            // 저장하기
            step2.btnSubmit.setOnClickListener(view2 -> {
                boolean[] newFeatures = new boolean[6];
                newFeatures[0] = step2.cbFeatureCalendar.isChecked();
                newFeatures[1] = step2.cbFeatureQuest.isChecked();
                newFeatures[2] = step2.cbFeaturePromotion.isChecked();
                newFeatures[3] = step2.cbFeatureNotice.isChecked();
                newFeatures[4] = step2.cbFeatureAlert.isChecked();
                newFeatures[5] = step2.cbFeatureLetter.isChecked();

                // currentUnit 을 고친 다음 통째로 다시 저장 (부대 코드, 인원 수, 생성자는 그대로)
                currentUnit.setUnitName(unitName);
                currentUnit.setNickname(step1.etUnitNickname.getText().toString().trim());
                currentUnit.setUnitType(step1.spUnitType.getSelectedItem().toString());
                currentUnit.setDescription(step1.etUnitDesc.getText().toString().trim());
                currentUnit.setFeatures(newFeatures);
                currentUnit.setEditPermission(step2.spEditPermission.getSelectedItem().toString());
                currentUnit.setActivityLog(step2.swActivityLog.isChecked());

                DataProvider.units().saveUnit(currentUnit, new DataCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        sheet2.dismiss();
                        Toast.makeText(AdminRoomActivity.this, R.string.room_edit_saved, Toast.LENGTH_SHORT).show();
                        showUnitInfo();   // 바뀐 이름과 기능으로 화면 다시 그리기
                    }

                    @Override
                    public void onFailure(Exception e) {
                        Toast.makeText(AdminRoomActivity.this, e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
            });
        });
    }

    // 배열(arrays_admin.xml)에서 value 가 몇 번째 칸인지 찾기. 없으면 0번째
    private int findIndex(int arrayId, String value) {
        String[] items = getResources().getStringArray(arrayId);
        for (int i = 0; i < items.length; i++) {
            if (items[i].equals(value)) {
                return i;
            }
        }
        return 0;
    }

    // 마음의 편지 창 띄우기 (카드, 메뉴 팝업 두 곳에서 사용)
    private void showLettetDialog() {
        // dialog 생성부
        Dialog dialog = new Dialog(this);
        DialogLetterBinding dialogBinding = DialogLetterBinding.inflate(getLayoutInflater());
        dialog.setContentView(dialogBinding.getRoot());
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dialog.show();

        // 몇 시간 후 예약전송할지 고르는거
        RadioButton[] delays = {dialogBinding.rbDelayNow, dialogBinding.rbDelay1h, dialogBinding.rbDelay3h,
                dialogBinding.rbDelay6h, dialogBinding.rbDelay1d, dialogBinding.rbDelayCustom};
        // 위 버튼 순서와 같은 순서로, 몇 시간 뒤에 보낼지 (지금 바로 = 0, 사용자 설정 = 따로 고른 시각)
        int[] delayHours = {0, 1, 3, 6, 24, 0};
        // 람다 안에서 값을 바꿔야 해서 길이 1짜리 배열에 담아 둬요
        int[] selected = {0};                  // 지금 고른 버튼 번호
        LocalDateTime[] customAt = {null};     // 사용자 설정으로 고른 시각
        DateTimeFormatter letterTime = DateTimeFormatter.ofPattern(getString(R.string.letter_time_format), Locale.KOREAN);

        // for문 돌면서
        for (int i = 0; i < delays.length; i++) {
            final int index = i;
            RadioButton delay = delays[i];
            delay.setOnClickListener(view2 -> {
                for (RadioButton allDelay : delays) {
                    allDelay.setChecked(false);
                }
                delay.setChecked(true);
                selected[0] = index;

                // 사용자 지정시간 뷰 보여줌
                if (delay.equals(dialogBinding.rbDelayCustom)) {
                    dialogBinding.tvCustomTime.setVisibility(ViewGroup.VISIBLE);
                } else {
                    dialogBinding.tvCustomTime.setVisibility(ViewGroup.GONE);
                }

                // OO시간 후 예약전송 메세지 세팅
                if (delay.equals(dialogBinding.rbDelayNow)) {
                    dialogBinding.btnSubmit.setText(getString(R.string.letter_submit));
                } else if (delay.equals(dialogBinding.rbDelayCustom)) {
                    if (customAt[0] != null) {
                        dialogBinding.btnSubmit.setText(getString(R.string.letter_submit_at, customAt[0].format(letterTime)));
                    } else {
                        dialogBinding.btnSubmit.setText(getString(R.string.letter_submit));
                    }
                } else {
                    dialogBinding.btnSubmit.setText(getString(R.string.letter_submit_later, delay.getText()));
                }
            });
        }

        // "날짜와 시간을 선택해주세요"를 누르면 날짜 → 시간 순서로 고르기
        dialogBinding.tvCustomTime.setOnClickListener(view2 -> {
            LocalDateTime base = (customAt[0] != null) ? customAt[0] : LocalDateTime.now().plusHours(1);
            new DatePickerDialog(this, (picker, year, month, day) -> {
                new TimePickerDialog(this, (timePicker, hour, minute) -> {
                    LocalDateTime picked = LocalDateTime.of(year, month + 1, day, hour, minute);
                    if (!picked.isAfter(LocalDateTime.now())) {
                        Toast.makeText(this, R.string.letter_pick_future, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    customAt[0] = picked;
                    String text = picked.format(letterTime);
                    dialogBinding.tvCustomTime.setText(text);
                    dialogBinding.btnSubmit.setText(getString(R.string.letter_submit_at, text));
                }, base.getHour(), base.getMinute(), true).show();
            }, base.getYear(), base.getMonthValue() - 1, base.getDayOfMonth()).show();
        });

        // x버튼 누르면
        dialogBinding.btnClose.setOnClickListener(view2 -> {
            dialog.dismiss();
        });

        // [수정 내역]
        // - 최초 원래 코드:
        //     dialogBinding.btnSubmit.setOnClickListener(view2 -> {
        //         String letter = dialogBinding.etLetter.getText().toString().trim();
        //         if (letter.isEmpty()) { dialogBinding.etLetter.setError("내용을 입력해주세요"); return; }
        //         Toast.makeText(this, letter, Toast.LENGTH_LONG).show();
        //         dialog.dismiss();
        //     });
        // - 수정 의도: 마음의 편지 간편 작성 다이얼로그 제출 시 단순히 토스트만 띄우던 초기 로직을 실제 DB 및 간부 수신함으로 저장되도록 연동
        // - 수정 내용: Post 객체 생성 후 DataProvider.community().publishPost()를 통한 익명 게시글 실제 등록 로직으로 교체
        dialogBinding.btnSubmit.setOnClickListener(view2 -> {
            String letter = dialogBinding.etLetter.getText().toString().trim();
            if (letter.isEmpty()) {
                dialogBinding.etLetter.setError("내용을 입력해주세요");
                return;
            }

            String title = letter.length() > 20 ? letter.substring(0, 20) + "..." : letter;
            if (title.contains("\n")) {
                title = title.substring(0, title.indexOf("\n"));
            }

            // 언제 보낼지 정하기 (null = 지금 바로)
            LocalDateTime sendAt = null;
            if (delays[selected[0]].equals(dialogBinding.rbDelayCustom)) {
                if (customAt[0] == null) {
                    Toast.makeText(this, R.string.letter_pick_first, Toast.LENGTH_SHORT).show();
                    return;
                }
                if (!customAt[0].isAfter(LocalDateTime.now())) {
                    Toast.makeText(this, R.string.letter_pick_future, Toast.LENGTH_SHORT).show();
                    return;
                }
                sendAt = customAt[0];
            } else if (delayHours[selected[0]] > 0) {
                sendAt = LocalDateTime.now().plusHours(delayHours[selected[0]]);
            }
            long sendAtMillis = (sendAt != null)
                    ? sendAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    : System.currentTimeMillis();

            // 글 번호에도 보낼 시각을 써요 (쓴 시각이 번호로 드러나지 않게)
            Post newPost = new Post(
                    "p_" + sendAtMillis,
                    title,
                    letter,
                    "",
                    "익명",
                    "방금 전",
                    new java.util.ArrayList<>(),
                    "마음의 편지"
            );
            newPost.setSendAtMillis(sendAtMillis);

            final String sendAtText = (sendAt != null) ? sendAt.format(letterTime) : null;
            dialogBinding.btnSubmit.setEnabled(false);   // 연타(중복 전송) 방지
            DataProvider.community().publishPost(newPost, new CommunityRepository.OnCompleteListener() {
                @Override
                public void onSuccess() {
                    if (sendAtText == null) {
                        Toast.makeText(AdminRoomActivity.this, R.string.letter_sent, Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(AdminRoomActivity.this, getString(R.string.letter_scheduled, sendAtText), Toast.LENGTH_LONG).show();
                    }
                    dialog.dismiss();
                }

                @Override
                public void onFailure(Exception e) {
                    dialogBinding.btnSubmit.setEnabled(true);
                    Toast.makeText(AdminRoomActivity.this, R.string.letter_send_failed, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }
}
