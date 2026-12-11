package com.example.jjamyechan.community;

import com.example.jjamyechan.R;
import com.example.jjamyechan.data.DataProvider;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.jjamyechan.databinding.ActivityCalendarBinding;
import com.example.jjamyechan.databinding.DialogScheduleAddBinding;
import com.example.jjamyechan.databinding.DialogScheduleDetailBinding;
import com.example.jjamyechan.community.model.ScheduleItem;
import com.google.android.material.bottomsheet.BottomSheetBehavior;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * 입대/전역일 복무 달력 동적 계산, 타임라인 일정 재배열 및 유저 권한별 상세 관리를 담당하는 메인 액티비티 클래스
 */
public class CalendarActivity extends AppCompatActivity {

    private ActivityCalendarBinding binding;
    private BottomSheetBehavior<View> bottomSheetBehavior;
    // 시트가 접혔을 때 목록 아래 여백. 시트는 화면 전체 높이인데 아래쪽만 보이니까,
    // 가려진 만큼 여백을 줘야 마지막 일정까지 스크롤돼요 (updateSheetPeek 에서 계산)
    private int collapsedListPaddingPx = 0;
    private List<ScheduleItem> scheduleList = new ArrayList<>();
    private List<ScheduleItem> allScheduleList = new ArrayList<>();
    private Calendar currentCalendar;
    private ScheduleAdapter scheduleAdapter;
    private List<String> serviceMonthList = new ArrayList<>();
    private int currentMonthIndex = 0;
    private String selectedDayNumber = "";
    private String selectedFullDate = "";
    private String currentFilter = "THIS_MONTH";
    private android.content.BroadcastReceiver dateChangeReceiver;

    // 유저 권한 및 복무 기간 타임스탬프 변수
    private String memberType = "병사"; // 기본값: "병사" ("병사" 또는 "간부")
    private long enlistmentMillis = 0;
    private long dischargeMillis = 0;

    // =============================================================================================
    // [그룹 1] 생명주기 및 기본 설정 메서드 (Lifecycle & Base Initialization)
    // =============================================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        binding = ActivityCalendarBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.calendarRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        String passedMemberType = getIntent().getStringExtra("memberType");
        if (passedMemberType != null) {
            memberType = passedMemberType;
        }

        binding.btnYear.setOnClickListener(v -> toggleYearView());
        binding.btnToday.setOnClickListener(v -> moveToToday());

        // 일정 시트 높이 및 하단 마감 바 16dp 상쇄 패딩 세밀 설정
        bottomSheetBehavior = BottomSheetBehavior.from(binding.scheduleSheet.getRoot());
        bottomSheetBehavior.setFitToContents(true);

        // 시트가 접혔을 때 높이는 고정값(380dp)이 아니라 "달력 아래 남은 공간"으로 계산해요
        // → 화면이 작거나 6주짜리 달이어도 일정 목록이 달력 아랫줄을 가리지 않아요
        bottomSheetBehavior.setPeekHeight((int) (380 * getResources().getDisplayMetrics().density));
        binding.scheduleSheet.rvSchedules.setClipToPadding(false);
        binding.scheduleSheet.rvSchedules.setPadding(0, 0, 0, collapsedListPaddingPx);
        // 달력 줄 수(5주/6주)나 화면 크기가 바뀌면 다시 계산
        binding.rvCalendarDays.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) binding.calendarContent.post(this::updateSheetPeek);
        });
        binding.calendarContent.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) binding.calendarContent.post(this::updateSheetPeek);
        });

        binding.scheduleSheet.btnScheduleHandle.setOnClickListener(v -> toggleScheduleSheet());

        bottomSheetBehavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@NonNull View bottomSheet, int newState) {
                if (newState == BottomSheetBehavior.STATE_EXPANDED) {
                    binding.scheduleSheet.btnAddSchedule.setVisibility(View.VISIBLE);
                    binding.scheduleSheet.rvSchedules.setPadding(0, 0, 0, 0);

                } else if (newState == BottomSheetBehavior.STATE_COLLAPSED) {
                    binding.dimOverlay.setVisibility(View.GONE);
                    binding.scheduleSheet.btnAddSchedule.setVisibility(View.GONE);

                    binding.scheduleSheet.rvSchedules.setClipToPadding(false);
                    binding.scheduleSheet.rvSchedules.setPadding(0, 0, 0, collapsedListPaddingPx);
                }
            }

            @Override
            public void onSlide(@NonNull View bottomSheet, float slideOffset) {
                if (slideOffset > 0) {
                    binding.dimOverlay.setVisibility(View.VISIBLE);
                    binding.dimOverlay.setAlpha(slideOffset);
                }
            }
        });

        binding.dimOverlay.setOnClickListener(v -> {
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        });
        binding.btnBack.setOnClickListener(v -> finish());

        // 버튼으로 일정 추가
        binding.scheduleSheet.btnAddSchedule.setOnClickListener(v -> showAddScheduleDialog());

        // 1. 더미 데이터 초기화
        initDummySchedules();

        // 1.5. 복무 기간 월 목록 자동 생성 (MainActivity에서 전달받은 값 또는 기본값 적용)
        // [수정 내역]
        // - 최초 원래 코드:
        //     Intent intent = getIntent();
        //     if (intent != null && intent.hasExtra("startYear") && intent.hasExtra("endYear")) { ... }
        //     (else 블록 없음 - Intent 인자 전달 안 될 시 복무 기간 미생성)
        // - 수정 의도: Intent 인자가 직접 전달되지 않아도 로그인된 유저 정보(UserManager)에서 입대일/전역일을 자동 판별하도록 보완
        // - 수정 내용: else 블록을 추가하여 UserManager.getCurrentUser()의 enlistmentDate/dischargeDate 파싱 후 generateServiceMonthList() 호출
        Intent intent = getIntent();
        if (intent != null && intent.hasExtra("startYear") && intent.hasExtra("endYear")) {
            int sYear = intent.getIntExtra("startYear", -1);
            int sMonth = intent.getIntExtra("startMonth", -1);
            int eYear = intent.getIntExtra("endYear", -1);
            int eMonth = intent.getIntExtra("endMonth", -1);

            if (sYear != -1 && eYear != -1) {
                generateServiceMonthList(sYear, sMonth, eYear, eMonth);
            }
        } else {
            // Intent 파라미터가 없더라도 유저 정보(입대일/전역일)에서 자동 로드
            com.example.jjamyechan.User user = com.example.jjamyechan.UserManager.getCurrentUser();
            if (user != null && user.getEnlistmentDate() != null && user.getDischargeDate() != null) {
                try {
                    String[] enlistParts = user.getEnlistmentDate().split("-");
                    String[] dischargeParts = user.getDischargeDate().split("-");
                    int sYear = Integer.parseInt(enlistParts[0]);
                    int sMonth = Integer.parseInt(enlistParts[1]) - 1;
                    int eYear = Integer.parseInt(dischargeParts[0]);
                    int eMonth = Integer.parseInt(dischargeParts[1]) - 1;
                    generateServiceMonthList(sYear, sMonth, eYear, eMonth);
                } catch (Exception ignored) {}
            }
        }

        // 2. 달력 시계 초기화
        currentCalendar = Calendar.getInstance();

        // 3. 탭 클릭 이벤트 연결
        setupTabListeners();
        initTodayViews();

        // 4. 어댑터 연결 및 클릭 리스너 설정
        scheduleAdapter = new ScheduleAdapter(scheduleList);
        scheduleAdapter.setOnItemClickListener(new ScheduleAdapter.OnItemClickListener() {
            @Override
            public void onItemSelectDate(ScheduleItem item) {
                if (item != null && item.getDate() != null && item.getDate().contains("-")) {
                    String[] parts = item.getDate().split("-");
                    if (parts.length == 3) {
                        try {
                            int y = Integer.parseInt(parts[0]);
                            int m = Integer.parseInt(parts[1]);
                            int d = Integer.parseInt(parts[2]);

                            String itemYM = String.format(Locale.KOREA, "%04d-%02d", y, m);
                            selectedFullDate = String.format(Locale.KOREA, "%04d-%02d-%02d", y, m, d);
                            selectedDayNumber = String.valueOf(d);

                            int targetMonthIndex = serviceMonthList.indexOf(itemYM);
                            if (targetMonthIndex != -1) {
                                currentMonthIndex = targetMonthIndex; // [핵심] 해당 일정의 연/월로 월 즉시 이동
                            }
                            updateCalendarView(); // 100% 해당 월 이동 및 유일한 FullDate 선택 강조
                        } catch (Exception ignored) {}
                    }
                }
            }

            @Override
            public void onItemDetailClick(ScheduleItem item) {
                // 3점 버튼(⋮) 클릭 시: 상세정보 팝업 활성화
                showScheduleDetailDialog(item);
            }
        });
        binding.scheduleSheet.rvSchedules.setLayoutManager(new LinearLayoutManager(this));
        binding.scheduleSheet.rvSchedules.setAdapter(scheduleAdapter);

        // ◀ 이전 달 버튼 클릭
        binding.btnPreviousMonth.setOnClickListener(v -> {
            if (!serviceMonthList.isEmpty() && currentMonthIndex > 0) {
                currentMonthIndex--;
                updateCalendarView();
            }
        });

        // ▶ 다음 달 버튼 클릭
        binding.btnNextMonth.setOnClickListener(v -> {
            if (!serviceMonthList.isEmpty() && currentMonthIndex < serviceMonthList.size() - 1) {
                currentMonthIndex++;
                updateCalendarView();
            }
        });

        // 5. 오늘이 포함된 월 및 오늘 날짜 자동 이동 및 선택
        moveToToday();

        // 6. 외부(메인 위젯 +n개 버튼)에서 특정 날짜 및 부대 탭 선택 요청 수신 처리
        if (getIntent() != null && getIntent().hasExtra("targetDate")) {
            String targetDate = getIntent().getStringExtra("targetDate");
            String targetFilter = getIntent().getStringExtra("targetFilter");

            if (targetDate != null && targetDate.contains("-")) {
                selectedFullDate = targetDate;
                String[] parts = targetDate.split("-");
                if (parts.length == 3) {
                    String itemYM = parts[0] + "-" + parts[1];
                    int targetMonthIndex = serviceMonthList.indexOf(itemYM);
                    if (targetMonthIndex != -1) {
                        currentMonthIndex = targetMonthIndex;
                    }
                }
            }

            if ("UNIT".equals(targetFilter)) {
                currentFilter = "UNIT";
                updateTabStyles();
            }
            updateCalendarView();
        }

        registerDateChangeReceiver();
    }

    @Override
    protected void onResume() {
        super.onResume();
        initTodayViews();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (dateChangeReceiver != null) {
            unregisterReceiver(dateChangeReceiver);
        }
    }

    /**
     * 자정 시점 시스템 날짜 변경 감지 브로드캐스트 리시버 등록 메서드
     */
    private void registerDateChangeReceiver() {
        android.content.IntentFilter filter = new android.content.IntentFilter();
        filter.addAction(android.content.Intent.ACTION_DATE_CHANGED);
        filter.addAction(android.content.Intent.ACTION_TIME_TICK);

        dateChangeReceiver = new android.content.BroadcastReceiver() {
            @Override
            public void onReceive(android.content.Context context, android.content.Intent intent) {
                initTodayViews();
                updateCalendarView();
            }
        };

        registerReceiver(dateChangeReceiver, filter);
    }

    // =============================================================================================
    // [그룹 2] 복무 기간 & 유저 타입 설정 메서드 (Service Period & User Type Setup)
    // =============================================================================================

    /**
     * 1차: 입대일 선택 다이얼로그
     */
    private void showEnlistmentDatePicker() {
        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    Calendar cal = Calendar.getInstance();
                    cal.set(year, month, dayOfMonth, 0, 0, 0);
                    enlistmentMillis = cal.getTimeInMillis();

                    String enlistDate = String.format(Locale.KOREA, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                    Toast.makeText(this, "입대일: " + enlistDate, Toast.LENGTH_SHORT).show();
                    showDischargeDatePicker(year, month, enlistDate);
                },
                2025, 5, 16
        );
        dialog.setTitle("입대일을 선택하세요");
        dialog.show();
    }

    /**
     * 2차: 전역일 선택 다이얼로그
     */
    private void showDischargeDatePicker(int startYear, int startMonth, String enlistDate) {
        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    Calendar cal = Calendar.getInstance();
                    cal.set(year, month, dayOfMonth, 23, 59, 59);
                    dischargeMillis = cal.getTimeInMillis();

                    String dischargeDate = String.format(Locale.KOREA, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                    Toast.makeText(this, "전역일: " + dischargeDate, Toast.LENGTH_SHORT).show();
                    generateServiceMonthList(startYear, startMonth, year, month);
                    showMemberTypeSelectionDialog();
                },
                startYear + 1, startMonth + 6, 15
        );
        dialog.setTitle("전역일을 선택하세요");
        dialog.show();
    }

    /**
     * 사용자 유형("병사" / "간부") 선택 다이얼로그
     */
    private void showMemberTypeSelectionDialog() {
        String[] options = {"병사", "간부"};
        new AlertDialog.Builder(this)
                .setTitle("사용자 유형을 선택하세요")
                .setSingleChoiceItems(options, "간부".equals(memberType) ? 1 : 0, (dialog, which) -> {
                    memberType = options[which];
                    Toast.makeText(this, "유저 타입: " + memberType + "(으)로 설정되었습니다.", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                    updateCalendarView();
                })
                .setCancelable(false)
                .show();
    }

    /**
     * '년' 버튼 클릭 시 축소된 복무 연도 전체 달력(year_view) 토글 전환 메서드
     */
    private void toggleYearView() {
        if (binding.yearView.getVisibility() == View.VISIBLE) {
            binding.yearView.setVisibility(View.GONE);
            binding.monthView.setVisibility(View.VISIBLE);
            binding.scheduleSheet.getRoot().setVisibility(View.VISIBLE);
            binding.btnYear.setSelected(false);
        } else {
            if (serviceMonthList == null || serviceMonthList.isEmpty()) {
                Toast.makeText(this, "입대일과 전역일을 먼저 설정해주세요.", Toast.LENGTH_SHORT).show();
                return;
            }

            binding.monthView.setVisibility(View.GONE);
            binding.scheduleSheet.getRoot().setVisibility(View.GONE);
            binding.yearView.setVisibility(View.VISIBLE);
            binding.btnYear.setSelected(true);

            setupYearViewAdapter();
        }
    }

    /**
     * 연도 전체 달력(year_view)에 2열 그리드 미니 월 카드 바인딩 메서드
     */
    private void setupYearViewAdapter() {
        binding.yearView.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 2));
        binding.yearView.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public androidx.recyclerview.widget.RecyclerView.ViewHolder onCreateViewHolder(@NonNull android.view.ViewGroup parent, int viewType) {
                com.example.jjamyechan.databinding.ItemYearMonthBinding monthBinding =
                        com.example.jjamyechan.databinding.ItemYearMonthBinding.inflate(getLayoutInflater(), parent, false);
                return new androidx.recyclerview.widget.RecyclerView.ViewHolder(monthBinding.getRoot()) {};
            }

            @Override
            public void onBindViewHolder(@NonNull androidx.recyclerview.widget.RecyclerView.ViewHolder holder, int position) {
                com.example.jjamyechan.databinding.ItemYearMonthBinding monthBinding =
                        com.example.jjamyechan.databinding.ItemYearMonthBinding.bind(holder.itemView);

                String ym = serviceMonthList.get(position);
                String[] parts = ym.split("-");
                monthBinding.btnYearMonth.setText(parts[0] + "년 " + Integer.parseInt(parts[1]) + "월 ›");

                //카드 전체 및 내부 텍스트 뷰 양쪽에 클릭 이벤트를 연결하여 터치 반응성 극대화
                View.OnClickListener clickListener = v -> {
                    int pos = holder.getBindingAdapterPosition();
                    if (pos != androidx.recyclerview.widget.RecyclerView.NO_POSITION) {
                        currentMonthIndex = pos;
                        toggleYearView();
                        updateCalendarView();
                    }
                };

                holder.itemView.setOnClickListener(clickListener);
                monthBinding.btnYearMonth.setOnClickListener(clickListener);
            }

            @Override
            public int getItemCount() {
                return (serviceMonthList != null) ? serviceMonthList.size() : 0;
            }
        });
    }

    /**
     * 입대월부터 전역월까지의 연/월 목록("2025-06") 자동 생성 메서드
     */
    private void generateServiceMonthList(int startYear, int startMonth, int endYear, int endMonth) {
        serviceMonthList.clear();

        Calendar startCal = Calendar.getInstance();
        startCal.set(startYear, startMonth, 1);

        Calendar endCal = Calendar.getInstance();
        endCal.set(endYear, endMonth, 1);

        while (!startCal.after(endCal)) {
            int y = startCal.get(Calendar.YEAR);
            int m = startCal.get(Calendar.MONTH) + 1;
            String yearMonth = String.format(Locale.KOREA, "%04d-%02d", y, m);
            serviceMonthList.add(yearMonth);
            startCal.add(Calendar.MONTH, 1);
        }

        // [수정 내역]
        // - 최초 원래 코드:
        //     currentMonthIndex = 0;
        //     Toast.makeText(this, "총 복무 달수: " + serviceMonthList.size() + "개월 생성 완료!", Toast.LENGTH_SHORT).show();
        //     updateCalendarView();
        // - 수정 의도: 캘린더 화면 진입 시마다 불필요하게 방해되던 팝업 토스트 메시지 제거
        // - 수정 내용: Toast.makeText(...) 구문 삭제
        currentMonthIndex = 0;
        updateCalendarView();
    }

    // =============================================================================================
    // [그룹 3] 달력 그리드 동기화 & 탭 필터링 메서드 (Calendar Sync & Tab Filtering)
    // =============================================================================================

    /**
     * 현재 선택된 복무 연/월에 맞춰 헤더, 달력 그리드, 일자별 어댑터, 일정 목록 동시 동기화 메서드
     */
    private void updateCalendarView() {
        if (serviceMonthList.isEmpty()) return;

        String currentYM = serviceMonthList.get(currentMonthIndex);
        String[] parts = currentYM.split("-");
        int year = Integer.parseInt(parts[0]);
        int month = Integer.parseInt(parts[1]) - 1;

        Calendar realToday = Calendar.getInstance();
        int realYear = realToday.get(Calendar.YEAR);
        int realMonth = realToday.get(Calendar.MONTH);
        int realDay = realToday.get(Calendar.DAY_OF_MONTH);

        String todayDayStr = (year == realYear && month == realMonth) ? String.valueOf(realDay) : "";
        String todayFullDateStr = String.format(Locale.KOREA, "%04d-%02d-%02d", realYear, realMonth + 1, realDay);

        // 1. 상단 연/월 헤더 텍스트 복원
        binding.tvYear.setText(year + "년");
        binding.tvMonth.setText((month + 1) + "월");

        // 2. 1일 시작 요일 및 해당 월 총 일수 자동 계산
        Calendar tempCal = Calendar.getInstance();
        tempCal.set(year, month, 1);
        int firstDayOfWeek = tempCal.get(Calendar.DAY_OF_WEEK) - 1;
        int maxDays = tempCal.getActualMaximum(Calendar.DAY_OF_MONTH);

        List<String> daysInMonth = new ArrayList<>();
        for (int i = 0; i < firstDayOfWeek; i++) {
            daysInMonth.add("");
        }
        for (int i = 1; i <= maxDays; i++) {
            daysInMonth.add(String.valueOf(i));
        }

        // 3. [복원] 달력 일자 그리드(rvCalendarDays) 어댑터 연결
        CalendarDayAdapter dayAdapter = new CalendarDayAdapter(
                daysInMonth, selectedFullDate, todayDayStr,
                allScheduleList, currentYM,
                new CalendarDayAdapter.OnDayClickListener() {
                    @Override
                    public void onDaySelect(String day) {
                        try {
                            int dayInt = Integer.parseInt(day);
                            selectedFullDate = String.format(Locale.KOREA, "%04d-%02d-%02d", year, month + 1, dayInt);
                            selectedDayNumber = day;
                        } catch (Exception ignored) {}
                        updateCalendarView();
                    }

                    @Override
                    public void onDayAddSchedule(String day) {
                        String fullDateStr = String.format(Locale.KOREA, "%04d-%02d-%02d", year, month + 1, Integer.parseInt(day));
                        showAddScheduleDialogForDate(fullDateStr);
                    }
                });

        binding.rvCalendarDays.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 7));
        binding.rvCalendarDays.setAdapter(dayAdapter);

        // 4. 오늘 및 선택 날짜 기준 소제목 타임라인 세팅
        if (scheduleAdapter != null) {
            scheduleAdapter.setCalendarContext(todayFullDateStr, currentYM, selectedFullDate);
        }

        List<ScheduleItem> monthSchedules = filterSchedules(year, month);
        scheduleList.clear();
        scheduleList.addAll(monthSchedules);

        if (scheduleAdapter != null) {
            scheduleAdapter.notifyDataSetChanged();
        }
    }

    /**
     * 일정 분류 탭 클릭 이벤트 연결 메서드
     */
    private void setupTabListeners() {
        binding.scheduleSheet.tabThisMonth.setOnClickListener(v -> applyFilter("THIS_MONTH"));
        binding.scheduleSheet.tabUnit.setOnClickListener(v -> applyFilter("UNIT"));
        binding.scheduleSheet.tabVacation.setOnClickListener(v -> applyFilter("VACATION"));
        binding.scheduleSheet.tabPersonal.setOnClickListener(v -> applyFilter("PERSONAL"));

        updateTabStyles();
    }

    /**
     * 카테고리 필터 변경 및 화면 재갱신 메서드
     */
    private void applyFilter(String filter) {
        this.currentFilter = filter;
        updateTabStyles();
        updateCalendarView();
    }

    /**
     * 선택된 탭 강조 스타일 정돈 메서드
     */
    private void updateTabStyles() {
        binding.scheduleSheet.tabThisMonth.setSelected("THIS_MONTH".equals(currentFilter));
        binding.scheduleSheet.tabUnit.setSelected("UNIT".equals(currentFilter));
        binding.scheduleSheet.tabVacation.setSelected("VACATION".equals(currentFilter));
        binding.scheduleSheet.tabPersonal.setSelected("PERSONAL".equals(currentFilter));
    }

    /**
     * 오늘 날짜 뷰 및 첫 탭("전체") 텍스트 고정 초기화 메서드
     */
    private void initTodayViews() {
        Calendar today = Calendar.getInstance();
        int todayMonth = today.get(Calendar.MONTH) + 1;
        int todayDay = today.get(Calendar.DAY_OF_MONTH);

        binding.tvTodayMonth.setText(todayMonth + "월");
        binding.tvTodayNumber.setText(String.valueOf(todayDay));
        binding.scheduleSheet.tabThisMonth.setText("전체");
    }

    /**
     * 오늘 날짜로 즉시 이동 메서드
     */
    private void moveToToday() {
        Calendar today = Calendar.getInstance();
        int todayYear = today.get(Calendar.YEAR);
        int todayMonth = today.get(Calendar.MONTH);
        int todayDay = today.get(Calendar.DAY_OF_MONTH);

        String targetYM = String.format(Locale.KOREA, "%04d-%02d", todayYear, todayMonth + 1);

        int foundIndex = -1;
        for (int i = 0; i < serviceMonthList.size(); i++) {
            if (serviceMonthList.get(i).equals(targetYM)) {
                foundIndex = i;
                break;
            }
        }

        if (foundIndex != -1) {
            currentMonthIndex = foundIndex;
            // [수정] 오늘 버튼 클릭 시 해당 월 이동과 동시에 오늘 날짜(selectedFullDate)를 유일 선택 상태로 강조
            selectedFullDate = String.format(Locale.KOREA, "%04d-%02d-%02d", todayYear, todayMonth + 1, todayDay);
            selectedDayNumber = String.valueOf(todayDay);
            updateCalendarView();
        } else {
            Toast.makeText(this, "오늘 날짜가 복무 기간에 포함되어 있지 않습니다.", Toast.LENGTH_SHORT).show();
        }
    }

    // =============================================================================================
    // [그룹 4] 일정 타임라인 분류 & 데이터 관리 메서드 (Schedule Timeline Sorting & Data)
    // =============================================================================================

    /**
     * 마스터 데이터(allScheduleList) 중 선택 날짜 일정을 최상단(1구역)에 두고 타임라인 순으로 재배열하는 메서드
     */
    // 여러 날 일정 묶음 이름. 저장할 때 id 를 "sched_시각_순번"으로 만들어서, 뒤의 순번만 떼면 같은 묶음이에요
    // 하루짜리 일정("sched_시각")이나 진급일·전역일 같은 일정은 null
    private static String multiDayKey(ScheduleItem item) {
        if (item == null || item.getId() == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(sched_\\d+)_\\d+$").matcher(item.getId());
        return m.matches() ? m.group(1) : null;
    }

    // 같은 묶음의 일정들 (하루짜리면 자기 자신만)
    private List<ScheduleItem> sameGroup(ScheduleItem item) {
        List<ScheduleItem> result = new ArrayList<>();
        String key = multiDayKey(item);
        if (key == null) {
            result.add(item);
            return result;
        }
        for (ScheduleItem other : allScheduleList) {
            if (key.equals(multiDayKey(other))) result.add(other);
        }
        return result;
    }

    private List<ScheduleItem> filterSchedules(int year, int month) {
        List<ScheduleItem> selectedDateSchedules = new ArrayList<>(); // 1구역: 선택한 날짜 일정 (최상단)
        List<ScheduleItem> todaySchedules = new ArrayList<>();        // 2구역: 오늘 일정
        List<ScheduleItem> monthSchedules = new ArrayList<>();        // 3구역: 이번 달 남은 일정
        List<ScheduleItem> futureSchedules = new ArrayList<>();       // 4구역: 미래 일정
        List<ScheduleItem> pastSchedules = new ArrayList<>();         // 5구역: 지난 일정

        Calendar today = Calendar.getInstance();
        String todayStr = String.format(Locale.KOREA, "%04d-%02d-%02d",
                today.get(Calendar.YEAR), today.get(Calendar.MONTH) + 1, today.get(Calendar.DAY_OF_MONTH));
        String currentYM = String.format(Locale.KOREA, "%04d-%02d", year, month + 1);

        // 여러 날 일정은 하루에 한 건씩 저장돼 있어요 (id: "sched_시각_0", "_1", ...)
        // 목록에는 첫날 한 줄만 보여 주고, 그 줄에 "마지막 날"과 "며칠짜리"를 적어 둬요 (달력의 날짜별 점은 그대로)
        java.util.Map<String, List<ScheduleItem>> groups = new java.util.HashMap<>();
        for (ScheduleItem item : allScheduleList) {
            String key = multiDayKey(item);
            if (key == null || item.getDate() == null) continue;
            List<ScheduleItem> group = groups.get(key);
            if (group == null) {
                group = new ArrayList<>();
                groups.put(key, group);
            }
            group.add(item);
        }

        for (ScheduleItem item : allScheduleList) {
            if (item.getDate() == null) continue;

            String type = (item.getType() != null) ? item.getType() : "";
            boolean matchesType = "THIS_MONTH".equals(currentFilter) ||
                    ("UNIT".equals(currentFilter) && "부대".equals(type)) ||
                    ("VACATION".equals(currentFilter) && "휴가".equals(type)) ||
                    ("PERSONAL".equals(currentFilter) && "개인".equals(type));

            if (!matchesType) continue;

            // 이 일정이 묶음의 첫날인지 보고, 첫날이 아니면 건너뛰기
            String start = item.getDate();
            String end = item.getDate();
            List<ScheduleItem> group = groups.get(multiDayKey(item));
            if (group != null && group.size() > 1) {
                for (ScheduleItem other : group) {
                    if (other.getDate().compareTo(start) < 0) start = other.getDate();
                    if (other.getDate().compareTo(end) > 0) end = other.getDate();
                }
                if (!item.getDate().equals(start)) continue;
                item.setRange(end, group.size());
            } else {
                item.setRange(null, 1);
            }

            // 구역 나누기: 여러 날 일정은 기간 안에 선택한 날·오늘이 들어 있으면 그 구역으로
            boolean coversSelected = selectedFullDate != null && !selectedFullDate.isEmpty()
                    && selectedFullDate.compareTo(start) >= 0 && selectedFullDate.compareTo(end) <= 0;
            boolean coversToday = todayStr.compareTo(start) >= 0 && todayStr.compareTo(end) <= 0;

            if (coversSelected) {
                selectedDateSchedules.add(item);
            } else if (coversToday) {
                todaySchedules.add(item);
            } else if (end.compareTo(todayStr) < 0) {
                pastSchedules.add(item);
            } else if (start.startsWith(currentYM)) {
                monthSchedules.add(item);
            } else {
                futureSchedules.add(item);
            }
        }

        // 구역 안에서는 날짜 → 시작 시간 순으로 정렬 (지난 일정은 최근 것이 위로)
        java.util.Comparator<ScheduleItem> byDateTime = (a, b) -> {
            int c = a.getDate().compareTo(b.getDate());
            if (c != 0) return c;
            String ta = (a.getStartTime() != null) ? a.getStartTime() : "";
            String tb = (b.getStartTime() != null) ? b.getStartTime() : "";
            return ta.compareTo(tb);
        };
        selectedDateSchedules.sort(byDateTime);
        todaySchedules.sort(byDateTime);
        monthSchedules.sort(byDateTime);
        futureSchedules.sort(byDateTime);
        pastSchedules.sort(byDateTime.reversed());

        List<ScheduleItem> result = new ArrayList<>();
        result.addAll(selectedDateSchedules);
        result.addAll(todaySchedules);
        result.addAll(monthSchedules);
        result.addAll(futureSchedules);
        result.addAll(pastSchedules);

        return result;
    }

    /**
     * 초기 테스트용 마스터 더미 일정 생성 메서드
     */
    /**
     * 초기 테스트용 마스터 더미 일정 및 더미 서버(MockServerDataSource) 수신 메서드
     */
    // [수정 내역]
    // - 최초 원래 코드: fetchServerSchedules onSuccess/onFailure 시 별도 특수 일정(전역일/진급일) 주입 없음
    // - 수정 의도: 로그인 유저의 전역일 및 진급일(일병, 상병, 병장)을 특수 카테고리 일정으로 달력 상에 자동 주입 및 표출
    // - 수정 내용: injectSpecialEvents() 호출하여 User 객체의 dischargeDate 및 promotionDate 데이터를 ScheduleItem(type="특수")으로 자동 포함
    private void initDummySchedules() {
        allScheduleList.clear();
        DataProvider.community().fetchServerSchedules(new CommunityRepository.OnScheduleLoadListener() {
            @Override
            public void onSuccess(List<ScheduleItem> scheduleList) {
                if (scheduleList != null) {
                    allScheduleList.addAll(scheduleList);
                }
                injectSpecialEvents();
                updateCalendarView();
            }

            @Override
            public void onFailure(Exception e) {
                injectSpecialEvents();
                updateCalendarView();
            }
        });
    }

    private void injectSpecialEvents() {
        com.example.jjamyechan.User user = com.example.jjamyechan.UserManager.getCurrentUser();
        if (user == null) return;

        // 간부는 계급 진급이 없어서 진급일은 빼고, 전역일만 넣어요
        boolean isOfficer = "officer".equals(user.getMemberType());

        // 1. 전역일 특수 일정 (시간은 비워 두면 목록과 상세에서 "종일"로 보여요)
        if (user.getDischargeDate() != null && !user.getDischargeDate().isEmpty()) {
            ScheduleItem dischargeEvent = new ScheduleItem(
                    user.getDischargeDate(),
                    "🎉 " + user.getName() + "님 전역일",
                    "",
                    "",
                    "부대",
                    "특수",
                    "전역을 축하합니다!"
            );
            if (!containsSpecialEvent(dischargeEvent)) {
                allScheduleList.add(dischargeEvent);
            }
        }

        // 2. 계급별 진급일 특수 일정 (일병, 상병, 병장)
        if (!isOfficer && user.getEnlistmentDate() != null && !user.getEnlistmentDate().isEmpty()) {
            try {
                String[] ranks = {"pfc", "corporal", "sergeant"};
                String[] rankNames = {"일병", "상병", "병장"};

                for (int i = 0; i < ranks.length; i++) {
                    java.time.LocalDate pDate = user.getPromotionDate(ranks[i]);
                    if (pDate != null) {
                        ScheduleItem promoEvent = new ScheduleItem(
                                pDate.toString(),
                                "🎖️ " + rankNames[i] + " 진급일",
                                "",
                                "",
                                "부대",
                                "특수",
                                rankNames[i] + " 진급"
                        );
                        if (!containsSpecialEvent(promoEvent)) {
                            allScheduleList.add(promoEvent);
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    private boolean containsSpecialEvent(ScheduleItem target) {
        for (ScheduleItem item : allScheduleList) {
            if (target.getDate().equals(item.getDate()) && target.getTitle().equals(item.getTitle())) {
                return true;
            }
        }
        return false;
    }

    // =============================================================================================
    // [그룹 5] 다이얼로그 팝업 & 바텀시트 제어 메서드 (Dialogs & BottomSheet Control)
    // =============================================================================================

    /**
     * 일정 바텀시트 접기/펼치기 토글 메서드
     */
    // 접힌 시트 높이 = 화면 아래쪽에서 달력 마지막 줄 바로 아래까지
    // (너무 작아지면 목록이 안 보이니 최소 120dp는 남겨요)
    private void updateSheetPeek() {
        if (binding == null || bottomSheetBehavior == null) return;
        int contentHeight = binding.calendarContent.getHeight();
        if (contentHeight == 0 || binding.rvCalendarDays.getHeight() == 0) return;

        int[] gridPos = new int[2];
        int[] contentPos = new int[2];
        binding.rvCalendarDays.getLocationInWindow(gridPos);
        binding.calendarContent.getLocationInWindow(contentPos);
        int gridBottom = gridPos[1] - contentPos[1] + binding.rvCalendarDays.getHeight();

        float density = getResources().getDisplayMetrics().density;
        int gap = (int) (8 * density);
        int minPeek = (int) (120 * density);
        int peek = Math.max(contentHeight - gridBottom - gap, minPeek);

        bottomSheetBehavior.setPeekHeight(peek);
        collapsedListPaddingPx = Math.max(contentHeight - peek, 0);
        if (bottomSheetBehavior.getState() == BottomSheetBehavior.STATE_COLLAPSED) {
            binding.scheduleSheet.rvSchedules.setPadding(0, 0, 0, collapsedListPaddingPx);
        }
    }

    private void toggleScheduleSheet() {
        if (bottomSheetBehavior.getState() == BottomSheetBehavior.STATE_EXPANDED) {
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        } else {
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        }
    }

    /**
     * 하단 시트 '+' 버튼 클릭 시 기본 일정 추가 다이얼로그 호출 메서드
     */
    private void showAddScheduleDialog() {
        DialogScheduleAddBinding dialogBinding = DialogScheduleAddBinding.inflate(getLayoutInflater());

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogBinding.getRoot())
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        Calendar today = Calendar.getInstance();
        int year = today.get(Calendar.YEAR);
        int month = today.get(Calendar.MONTH) + 1;
        int day = today.get(Calendar.DAY_OF_MONTH);

        if (!serviceMonthList.isEmpty() && currentMonthIndex < serviceMonthList.size()) {
            String currentYM = serviceMonthList.get(currentMonthIndex);
            String[] parts = currentYM.split("-");
            year = Integer.parseInt(parts[0]);
            month = Integer.parseInt(parts[1]);
        }

        if (selectedDayNumber != null && !selectedDayNumber.isEmpty()) {
            try {
                day = Integer.parseInt(selectedDayNumber);
            } catch (Exception ignored) {}
        }

        String targetDate = String.format(Locale.KOREA, "%04d-%02d-%02d", year, month, day);
        setupScheduleAddForm(dialogBinding, targetDate, dialog);
        dialog.show();
    }

    /**
     * 달력 날짜 2회 클릭 시 해당 날짜 지정 일정 추가 다이얼로그 호출 메서드
     */
    private void showAddScheduleDialogForDate(String targetDate) {
        DialogScheduleAddBinding dialogBinding = DialogScheduleAddBinding.inflate(getLayoutInflater());

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogBinding.getRoot())
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        setupScheduleAddForm(dialogBinding, targetDate, dialog);
        dialog.show();
    }

    /**
     * 일정 추가 다이얼로그의 권한별 유형 스피너 및 휴가 선택 시 동적 폼 변환 세팅
     */
    private void setupScheduleAddForm(DialogScheduleAddBinding dialogBinding, String targetDate, AlertDialog dialog) {
        dialogBinding.inputStartDate.setText(targetDate);
        dialogBinding.inputEndDate.setText(targetDate);

        dialogBinding.inputStartDate.setOnClickListener(v -> {
            String[] parts = dialogBinding.inputStartDate.getText().toString().split("-");
            int y = (parts.length == 3) ? Integer.parseInt(parts[0]) : 2026;
            int m = (parts.length == 3) ? Integer.parseInt(parts[1]) - 1 : 9;
            int d = (parts.length == 3) ? Integer.parseInt(parts[2]) : 16;

            new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
                String pickedDate = String.format(Locale.KOREA, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                dialogBinding.inputStartDate.setText(pickedDate);
            }, y, m, d).show();
        });

        dialogBinding.inputEndDate.setOnClickListener(v -> {
            String[] parts = dialogBinding.inputEndDate.getText().toString().split("-");
            int y = (parts.length == 3) ? Integer.parseInt(parts[0]) : 2026;
            int m = (parts.length == 3) ? Integer.parseInt(parts[1]) - 1 : 9;
            int d = (parts.length == 3) ? Integer.parseInt(parts[2]) : 16;

            new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
                String pickedDate = String.format(Locale.KOREA, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                dialogBinding.inputEndDate.setText(pickedDate);
            }, y, m, d).show();
        });

        // [수정 내역]
        // - 최초 원래 코드: inputStartTime 및 inputEndTime에 대해 키보드 텍스트 직접 입력 방식
        // - 수정 의도: 큰 아날로그 시계 팝업 대신 깔끔한 스피너(휠) 시간 다이얼로그로 시작/종료 시간 선택하도록 개선
        // - 수정 내용: inputStartTime / inputEndTime 클릭 시 Theme_Holo_Light_Dialog 스피너 TimePickerDialog 호출
        dialogBinding.inputStartTime.setFocusable(false);
        dialogBinding.inputStartTime.setClickable(true);
        dialogBinding.inputStartTime.setOnClickListener(v -> showSpinnerTimePickerDialog(dialogBinding.inputStartTime, "09:00"));

        dialogBinding.inputEndTime.setFocusable(false);
        dialogBinding.inputEndTime.setClickable(true);
        dialogBinding.inputEndTime.setOnClickListener(v -> showSpinnerTimePickerDialog(dialogBinding.inputEndTime, "18:00"));

        List<String> types = new ArrayList<>();
        if ("간부".equals(memberType)) {
            types.add("부대");
        }
        types.add("개인");
        types.add("휴가");

        android.widget.ArrayAdapter<String> spinnerAdapter = new android.widget.ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, types
        );
        dialogBinding.spinnerAddType.setAdapter(spinnerAdapter);

        dialogBinding.spinnerAddType.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                String selectedType = types.get(position);
                if ("휴가".equals(selectedType)) {
                    dialogBinding.layoutTimeContainer.setVisibility(View.GONE);
                    dialogBinding.inputLocation.setVisibility(View.GONE);
                } else {
                    dialogBinding.layoutTimeContainer.setVisibility(View.VISIBLE);
                    dialogBinding.inputLocation.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        dialogBinding.btnSaveSchedule.setOnClickListener(v -> {
            String title = dialogBinding.inputScheduleTitle.getText().toString().trim();
            String selectedType = (String) dialogBinding.spinnerAddType.getSelectedItem();
            String memo = dialogBinding.inputScheduleMemo.getText().toString().trim();
            String startDate = dialogBinding.inputStartDate.getText().toString().trim();

            if (title.isEmpty()) {
                dialogBinding.inputScheduleTitle.setError("일정 제목을 입력해 주세요.");
                return;
            }
            if (startDate.isEmpty()) startDate = targetDate;
            String endDate = dialogBinding.inputEndDate.getText().toString().trim();
            if (endDate.isEmpty()) endDate = startDate;

            // 여러 날에 걸친 일정: 시작일 ~ 종료일의 하루하루를 일정 하나씩으로 저장해요
            // → 달력과 홈 위젯에서 모든 날짜에 점이 찍혀요 (일정 한 건 = 날짜 하나 구조라서)
            java.time.LocalDate start;
            java.time.LocalDate end;
            try {
                start = java.time.LocalDate.parse(startDate);
                end = java.time.LocalDate.parse(endDate);
            } catch (Exception e) {
                Toast.makeText(this, "날짜 형식이 올바르지 않습니다.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (end.isBefore(start)) {
                Toast.makeText(this, "종료 날짜가 시작 날짜보다 빠릅니다.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (java.time.temporal.ChronoUnit.DAYS.between(start, end) > 60) {
                Toast.makeText(this, "일정은 최대 60일까지 등록할 수 있습니다.", Toast.LENGTH_SHORT).show();
                return;
            }

            String startTime;
            String endTime;
            String location;
            if ("휴가".equals(selectedType)) {
                startTime = "00:00";
                endTime = "23:59";
                location = "자택";
            } else {
                startTime = dialogBinding.inputStartTime.getText().toString().trim();
                endTime = dialogBinding.inputEndTime.getText().toString().trim();
                location = dialogBinding.inputLocation.getText().toString().trim();
            }

            // id 가 겹치면 서버에서 서로 덮어써서, 같은 시각 + 순번으로 만들어요
            List<ScheduleItem> newItems = new ArrayList<>();
            String baseId = "sched_" + System.currentTimeMillis();
            int index = 0;
            for (java.time.LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
                newItems.add(new ScheduleItem(baseId + "_" + index, day.toString(), title,
                        startTime, endTime, location, selectedType, memo));
                index++;
            }

            if ("부대".equals(selectedType)) {
                new AlertDialog.Builder(this)
                        .setTitle("부대 공유 일정 등록")
                        .setMessage("등록한 일정은 부대의 모든 대원에게 공유됩니다.\n등록하시겠습니까?")
                        .setPositiveButton("등록", (confirmDialog, which) -> {
                            saveScheduleItemsAndRefresh(newItems, dialog);
                        })
                        .setNegativeButton("취소", null)
                        .show();
            } else {
                saveScheduleItemsAndRefresh(newItems, dialog);
            }
        });
    }

    // 여러 건을 차례로 저장하고, 마지막 저장이 끝나면 화면을 새로 그려요
    private void saveScheduleItemsAndRefresh(List<ScheduleItem> items, AlertDialog dialog) {
        if (items.isEmpty()) return;
        if (items.size() == 1) {
            saveScheduleItemAndRefresh(items.get(0), dialog);
            return;
        }
        final int[] remaining = {items.size()};
        for (ScheduleItem item : items) {
            DataProvider.community().publishSchedule(item, new CommunityRepository.OnCompleteListener() {
                @Override
                public void onSuccess() {
                    finishOne();
                }

                @Override
                public void onFailure(Exception e) {
                    finishOne();
                }

                private void finishOne() {
                    allScheduleList.add(item);
                    remaining[0]--;
                    if (remaining[0] == 0) {
                        updateCalendarView();
                        if (dialog != null && dialog.isShowing()) dialog.dismiss();
                    }
                }
            });
        }
    }

    private void saveScheduleItemAndRefresh(ScheduleItem newItem, AlertDialog dialog) {
        DataProvider.community().publishSchedule(newItem, new CommunityRepository.OnCompleteListener() {
            @Override
            public void onSuccess() {
                allScheduleList.add(0, newItem);
                updateCalendarView();
                if (dialog != null && dialog.isShowing()) dialog.dismiss();
            }

            @Override
            public void onFailure(Exception e) {
                allScheduleList.add(0, newItem);
                updateCalendarView();
                if (dialog != null && dialog.isShowing()) dialog.dismiss();
            }
        });
    }

    private void showSpinnerTimePickerDialog(android.widget.EditText targetEditText, String defaultTime) {
        String currentText = targetEditText.getText().toString().trim();
        if (currentText.isEmpty()) currentText = defaultTime;

        int hour = 9;
        int minute = 0;
        if (currentText.contains(":")) {
            try {
                String[] parts = currentText.split(":");
                hour = Integer.parseInt(parts[0]);
                minute = Integer.parseInt(parts[1]);
            } catch (Exception ignored) {}
        }

        android.app.TimePickerDialog timePicker = new android.app.TimePickerDialog(
                this,
                android.R.style.Theme_Holo_Light_Dialog,
                (view, hourOfDay, minuteOfHour) -> {
                    String timeStr = String.format(Locale.KOREA, "%02d:%02d", hourOfDay, minuteOfHour);
                    targetEditText.setText(timeStr);
                },
                hour,
                minute,
                true
        );

        if (timePicker.getWindow() != null) {
            timePicker.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        timePicker.setTitle("시간 선택");
        timePicker.show();
    }

    /**
     * 일정 상세정보 조회(깔끔한 독서 모드) 및 수정 모드 전환 다이얼로그
     */
    private void showScheduleDetailDialog(ScheduleItem item) {
        if (item == null) return;

        DialogScheduleDetailBinding dialogBinding = DialogScheduleDetailBinding.inflate(getLayoutInflater());

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogBinding.getRoot())
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        boolean isOfficer = "간부".equals(memberType);
        // 진급일·전역일(특수)은 내 정보에서 계산한 값이라 여기서 수정·삭제하지 않아요
        boolean isSpecial = "특수".equals(item.getType());
        boolean canEdit = !isSpecial && (!"부대".equals(item.getType()) || isOfficer);

        String typeStr = (item.getType() != null) ? item.getType() : "";
        dialogBinding.tvDetailCategory.setText(typeStr + " 일정 상세");

        int catColorRes = "부대".equals(typeStr) ? R.color.forest_700 :
                ("휴가".equals(typeStr) ? R.color.vacation_text : R.color.personal);
        dialogBinding.tvDetailCategory.setTextColor(ContextCompat.getColor(this, catColorRes));

        // 1. 조회 모드 데이터 바인딩 (상자 없는 깔끔한 보기)
        dialogBinding.tvReadTitle.setText(item.getTitle() != null ? item.getTitle() : "");
        // 시간이 비어 있으면 "()" 대신 "(종일)"
        String timeRange = item.getTimeRange();
        if (timeRange == null || timeRange.isEmpty()) {
            timeRange = "종일";
        }
        // 여러 날 일정이면 "2026-12-14 ~ 2026-12-16 (3일)"처럼 기간을 보여 줘요
        String dateText = (item.getDate() != null ? item.getDate() : "");
        if (item.isMultiDay()) {
            dateText = dateText + " ~ " + item.getRangeEndDate() + " (" + item.getRangeDays() + "일)";
        }
        dialogBinding.tvReadTime.setText("일시: " + dateText + " (" + timeRange + ")");
        dialogBinding.tvReadLocation.setText("장소: " + (item.getLocation() != null && !item.getLocation().isEmpty() ? item.getLocation() : "-"));
        dialogBinding.tvReadMemo.setText("메모: " + (item.getMemo() != null && !item.getMemo().isEmpty() ? item.getMemo() : "-"));

        dialogBinding.layoutReadView.setVisibility(View.VISIBLE);
        dialogBinding.layoutEditForm.setVisibility(View.GONE);

        if (canEdit) {
            dialogBinding.btnEditMode.setVisibility(View.VISIBLE);
            dialogBinding.btnEditMode.setOnClickListener(v -> {
                dialogBinding.layoutReadView.setVisibility(View.GONE);
                dialogBinding.layoutEditForm.setVisibility(View.VISIBLE);
                dialogBinding.btnEditMode.setVisibility(View.GONE);

                // 수정 폼 데이터 세팅
                dialogBinding.inputDetailTitle.setText(item.getTitle() != null ? item.getTitle() : "");
                dialogBinding.inputDetailStartTime.setText(item.getStartTime() != null ? item.getStartTime() : "");
                dialogBinding.inputDetailEndTime.setText(item.getEndTime() != null ? item.getEndTime() : "");
                dialogBinding.inputDetailLocation.setText(item.getLocation() != null ? item.getLocation() : "");
                dialogBinding.inputDetailMemo.setText(item.getMemo() != null ? item.getMemo() : "");
            });
        } else {
            dialogBinding.btnEditMode.setVisibility(View.GONE);
        }

        // 수정 취소 버튼
        dialogBinding.btnCancelEdit.setOnClickListener(v -> {
            dialogBinding.layoutReadView.setVisibility(View.VISIBLE);
            dialogBinding.layoutEditForm.setVisibility(View.GONE);
            if (canEdit) {
                dialogBinding.btnEditMode.setVisibility(View.VISIBLE);
            }
        });

        // 수정할 때도 시간은 키보드 대신 시간 선택 창으로 (일정 추가 창과 같은 방식)
        dialogBinding.inputDetailStartTime.setFocusable(false);
        dialogBinding.inputDetailStartTime.setClickable(true);
        dialogBinding.inputDetailStartTime.setOnClickListener(v -> showSpinnerTimePickerDialog(dialogBinding.inputDetailStartTime, "09:00"));
        dialogBinding.inputDetailEndTime.setFocusable(false);
        dialogBinding.inputDetailEndTime.setClickable(true);
        dialogBinding.inputDetailEndTime.setOnClickListener(v -> showSpinnerTimePickerDialog(dialogBinding.inputDetailEndTime, "18:00"));

        dialogBinding.btnCloseDetail.setOnClickListener(v -> dialog.dismiss());

        // 수정사항 저장
        dialogBinding.btnSaveSchedule.setOnClickListener(v -> {
            String newTitle = dialogBinding.inputDetailTitle.getText().toString().trim();
            String newStart = dialogBinding.inputDetailStartTime.getText().toString().trim();
            String newEnd = dialogBinding.inputDetailEndTime.getText().toString().trim();
            String newLocation = dialogBinding.inputDetailLocation.getText().toString().trim();
            String newMemo = dialogBinding.inputDetailMemo.getText().toString().trim();

            if (newTitle.isEmpty()) {
                dialogBinding.inputDetailTitle.setError("일정 제목을 입력해 주세요.");
                return;
            }

            // 여러 날 일정은 목록에 한 줄로 묶여 있으니, 수정도 그 기간의 모든 날에 똑같이 적용해요
            List<ScheduleItem> group = sameGroup(item);
            for (ScheduleItem day : group) {
                day.setTitle(newTitle);
                day.setStartTime(newStart);
                day.setEndTime(newEnd);
                day.setLocation(newLocation);
                day.setMemo(newMemo);
            }

            dialogBinding.btnSaveSchedule.setEnabled(false);   // 저장 끝날 때까지 연타 방지
            final int[] remaining = {group.size()};
            final boolean[] failed = {false};
            for (ScheduleItem day : group) {
                DataProvider.community().publishSchedule(day, new CommunityRepository.OnCompleteListener() {
                    @Override
                    public void onSuccess() {
                        finishOne();
                    }

                    @Override
                    public void onFailure(Exception e) {
                        failed[0] = true;
                        finishOne();
                    }

                    // 모든 날의 저장이 끝나면 한 번만 결과 알려 주기
                    private void finishOne() {
                        remaining[0]--;
                        if (remaining[0] > 0) return;
                        dialogBinding.btnSaveSchedule.setEnabled(true);
                        if (failed[0]) {
                            Toast.makeText(CalendarActivity.this, "일정 수정 실패", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        Toast.makeText(CalendarActivity.this, "일정 수정 사항이 저장되었습니다.", Toast.LENGTH_SHORT).show();
                        updateCalendarView();
                        dialog.dismiss();
                    }
                });
            }
        });

        // 일정 삭제 (수정 모드 안에서만 노출)
        dialogBinding.btnDeleteSchedule.setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("일정 삭제")
                    .setMessage("정말로 이 일정을 삭제하시겠습니까?")
                    .setPositiveButton("삭제", (confirmDialog, which) -> {
                        List<ScheduleItem> group = sameGroup(item);
                        dialogBinding.btnDeleteSchedule.setEnabled(false);

                        DataProvider.community().deleteSchedules(group, new CommunityRepository.OnCompleteListener() {
                            @Override
                            public void onSuccess() {
                                allScheduleList.removeAll(group);
                                Toast.makeText(CalendarActivity.this, "일정이 삭제되었습니다.", Toast.LENGTH_SHORT).show();
                                updateCalendarView();
                                dialog.dismiss();
                            }

                            @Override
                            public void onFailure(Exception e) {
                                dialogBinding.btnDeleteSchedule.setEnabled(true);
                                Toast.makeText(CalendarActivity.this, "일정 삭제에 실패했습니다.", Toast.LENGTH_SHORT).show();
                            }
                        });
                    })
                    .setNegativeButton("취소", null)
                    .show();
        });

        dialog.show();
    }
}