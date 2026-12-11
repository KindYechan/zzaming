package com.example.jjamyechan.community;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.jjamyechan.FeatureNavigator;
import com.example.jjamyechan.R;
import com.example.jjamyechan.User;
import com.example.jjamyechan.UserManager;
import com.example.jjamyechan.community.model.ScheduleItem;
import com.example.jjamyechan.data.DataProvider;
import com.example.jjamyechan.databinding.CardScheduleBinding;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 메인 홈 화면의 주간 캘린더 카드 위젯(card_schedule.xml)을 제어하는 컨트롤러 클래스.
 * 요일 선택, 일자별 일정 표시, 이벤트 점(Dot) 표출 및 상세 캘린더 이동 연동을 담당합니다.
 */
public class WeeklyScheduleWidgetController {

    private final AppCompatActivity activity;
    private final CardScheduleBinding binding;

    private final String[] weekDates = new String[7]; // "YYYY-MM-DD"
    private final List<ScheduleItem> unitSchedules = new ArrayList<>();
    private String selectedFullDate = "";
    private String todayFullDate = "";

    public WeeklyScheduleWidgetController(AppCompatActivity activity, CardScheduleBinding binding) {
        this.activity = activity;
        this.binding = binding;
    }

    public void setupWidget() {
        if (binding == null) return;

        // 전체보기 버튼 클릭 시 캘린더 액티비티 이동
        binding.btnCalendarAll.setOnClickListener(v -> FeatureNavigator.openCalendar(activity));

        // 오늘 기준 주간(월~일) 날짜 계산
        Calendar cal = Calendar.getInstance();
        cal.setFirstDayOfWeek(Calendar.MONDAY);
        int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
        int diffToMon = (dayOfWeek == Calendar.SUNDAY) ? -6 : (Calendar.MONDAY - dayOfWeek);
        cal.add(Calendar.DAY_OF_MONTH, diffToMon);

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.KOREA);
        todayFullDate = sdf.format(new Date());
        selectedFullDate = todayFullDate;

        LinearLayout[] dayCells = new LinearLayout[]{
                binding.weekMon, binding.weekTue, binding.weekWed,
                binding.weekThu, binding.weekFri, binding.weekSat, binding.weekSun
        };

        TextView[] labelViews = new TextView[]{
                binding.tvWeekMonLabel, binding.tvWeekTueLabel, binding.tvWeekWedLabel,
                binding.tvWeekThuLabel, binding.tvWeekFriLabel, binding.tvWeekSatLabel, binding.tvWeekSunLabel
        };

        TextView[] dateViews = new TextView[]{
                binding.tvWeekMonDate, binding.tvWeekTueDate, binding.tvWeekWedDate,
                binding.tvWeekThuDate, binding.tvWeekFriDate, binding.tvWeekSatDate, binding.tvWeekSunDate
        };

        for (int i = 0; i < 7; i++) {
            weekDates[i] = sdf.format(cal.getTime());
            int dateNum = cal.get(Calendar.DAY_OF_MONTH);
            dateViews[i].setText(String.valueOf(dateNum));

            final int dayIndex = i;
            dayCells[i].setOnClickListener(v -> {
                selectedFullDate = weekDates[dayIndex];
                updateSelectedDayHighlight(dayCells, labelViews, dateViews, dayIndex);
                displayScheduleForSelectedDate();
            });

            cal.add(Calendar.DAY_OF_MONTH, 1);
        }

        // +n개 일정 버튼 클릭 시 캘린더 해당 날짜로 이동 (탭은 "전체" 그대로 — 개인·휴가 일정도 같이 보이게)
        binding.tvTodayScheduleMore.setOnClickListener(v -> {
            Intent intent = new Intent(activity, CalendarActivity.class);
            String memberType = UserManager.canManageUnit() ? "간부" : "병사";
            intent.putExtra("memberType", memberType);

            User user = UserManager.getCurrentUser();
            if (user != null && user.getEnlistmentDate() != null && user.getDischargeDate() != null) {
                try {
                    String[] enlistParts = user.getEnlistmentDate().split("-");
                    String[] dischargeParts = user.getDischargeDate().split("-");
                    intent.putExtra("startYear", Integer.parseInt(enlistParts[0]));
                    intent.putExtra("startMonth", Integer.parseInt(enlistParts[1]) - 1);
                    intent.putExtra("endYear", Integer.parseInt(dischargeParts[0]));
                    intent.putExtra("endMonth", Integer.parseInt(dischargeParts[1]) - 1);
                } catch (Exception ignored) {}
            }

            intent.putExtra("targetDate", selectedFullDate);
            activity.startActivity(intent);
        });

        int todayIndex = 0;
        for (int i = 0; i < 7; i++) {
            if (weekDates[i].equals(todayFullDate)) {
                todayIndex = i;
                break;
            }
        }
        updateSelectedDayHighlight(dayCells, labelViews, dateViews, todayIndex);
        loadWeeklySchedules();
    }

    private void updateSelectedDayHighlight(LinearLayout[] dayCells, TextView[] labelViews, TextView[] dateViews, int selectedIndex) {
        for (int i = 0; i < 7; i++) {
            boolean isSelected = (i == selectedIndex);
            boolean isToday = weekDates[i].equals(todayFullDate);

            if (isToday && isSelected) {
                dayCells[i].setBackgroundResource(R.drawable.bg_day_today_selected);
                labelViews[i].setTextColor(ContextCompat.getColor(activity, R.color.forest_700));
                dateViews[i].setTextColor(ContextCompat.getColor(activity, R.color.forest_900));
            } else if (isSelected) {
                dayCells[i].setBackgroundResource(R.drawable.bg_day_selected);
                labelViews[i].setTextColor(ContextCompat.getColor(activity, R.color.forest_700));
                dateViews[i].setTextColor(ContextCompat.getColor(activity, R.color.forest_900));
            } else if (isToday) {
                dayCells[i].setBackgroundResource(R.drawable.bg_day_today);
                labelViews[i].setTextColor(ContextCompat.getColor(activity, R.color.forest_700));
                dateViews[i].setTextColor(ContextCompat.getColor(activity, R.color.forest_700));
            } else {
                dayCells[i].setBackground(null);
                labelViews[i].setTextColor(ContextCompat.getColor(activity, R.color.text_secondary));
                dateViews[i].setTextColor(ContextCompat.getColor(activity, R.color.text_primary));
            }
        }
    }

    // [수정 내역]
    // - 최초 원래 코드:
    //     public void loadWeeklySchedules() { DataProvider.community().fetchServerSchedules(...); }
    //     (onResume 시점에 주간 날짜 재계산 없이 일정 데이터만 로드)
    // - 수정 의도: 앱 재진입/날짜 변경 시 오늘 날짜(예: 3월 7일) 및 주간 요일 숫자가 실시간으로 즉시 갱신되도록 보장
    // - 수정 내용: refreshDatesAndWidget()을 통해 현재 시스템 날짜 기준 주간 일자를 재계산한 후 일정 동기화
    public void loadWeeklySchedules() {
        refreshDatesAndWidget();
        DataProvider.community().fetchServerSchedules(new CommunityRepository.OnScheduleLoadListener() {
            @Override
            public void onSuccess(List<ScheduleItem> scheduleList) {
                unitSchedules.clear();
                if (scheduleList != null) {
                    unitSchedules.addAll(scheduleList);
                }
                updateEventDots();
                displayScheduleForSelectedDate();
            }

            @Override
            public void onFailure(Exception e) {
                displayScheduleForSelectedDate();
            }
        });
    }

    public void refreshDatesAndWidget() {
        if (binding == null) return;

        Calendar cal = Calendar.getInstance();
        cal.setFirstDayOfWeek(Calendar.MONDAY);
        int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
        int diffToMon = (dayOfWeek == Calendar.SUNDAY) ? -6 : (Calendar.MONDAY - dayOfWeek);
        cal.add(Calendar.DAY_OF_MONTH, diffToMon);

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.KOREA);
        todayFullDate = sdf.format(new Date());
        if (selectedFullDate == null || selectedFullDate.isEmpty()) {
            selectedFullDate = todayFullDate;
        }

        LinearLayout[] dayCells = new LinearLayout[]{
                binding.weekMon, binding.weekTue, binding.weekWed,
                binding.weekThu, binding.weekFri, binding.weekSat, binding.weekSun
        };

        TextView[] labelViews = new TextView[]{
                binding.tvWeekMonLabel, binding.tvWeekTueLabel, binding.tvWeekWedLabel,
                binding.tvWeekThuLabel, binding.tvWeekFriLabel, binding.tvWeekSatLabel, binding.tvWeekSunLabel
        };

        TextView[] dateViews = new TextView[]{
                binding.tvWeekMonDate, binding.tvWeekTueDate, binding.tvWeekWedDate,
                binding.tvWeekThuDate, binding.tvWeekFriDate, binding.tvWeekSatDate, binding.tvWeekSunDate
        };

        int selectedIndex = 0;
        for (int i = 0; i < 7; i++) {
            weekDates[i] = sdf.format(cal.getTime());
            int dateNum = cal.get(Calendar.DAY_OF_MONTH);
            dateViews[i].setText(String.valueOf(dateNum));

            if (weekDates[i].equals(selectedFullDate)) {
                selectedIndex = i;
            }
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }

        updateSelectedDayHighlight(dayCells, labelViews, dateViews, selectedIndex);
    }

    private void updateEventDots() {
        if (binding == null) return;

        View[] dots1 = new View[]{
                binding.dotWeekMon1, binding.dotWeekTue1, binding.dotWeekWed1,
                binding.dotWeekThu1, binding.dotWeekFri1, binding.dotWeekSat1, binding.dotWeekSun1
        };
        View[] dots2 = new View[]{
                binding.dotWeekMon2, binding.dotWeekTue2, binding.dotWeekWed2,
                binding.dotWeekThu2, binding.dotWeekFri2, binding.dotWeekSat2, binding.dotWeekSun2
        };
        View[] dots3 = new View[]{
                binding.dotWeekMon3, binding.dotWeekTue3, binding.dotWeekWed3,
                binding.dotWeekThu3, binding.dotWeekFri3, binding.dotWeekSat3, binding.dotWeekSun3
        };

        // 점 색은 일정 목록의 왼쪽 색 막대와 같게: 부대 초록, 개인 빨강, 휴가 노랑, 진급일·전역일 남색
        int unitColor = ContextCompat.getColor(activity, R.color.forest_500);
        int personalColor = ContextCompat.getColor(activity, R.color.personal);
        int vacationColor = ContextCompat.getColor(activity, R.color.vacation);
        int specialColor = ContextCompat.getColor(activity, R.color.special_schedule);

        for (int i = 0; i < 7; i++) {
            String dateStr = weekDates[i];
            List<Integer> dotColorList = new ArrayList<>();

            if (dateStr != null) {
                List<Integer> unitList = new ArrayList<>();
                List<Integer> personalList = new ArrayList<>();

                for (ScheduleItem item : unitSchedules) {
                    if (dateStr.equals(item.getDate())) {
                        String type = (item.getType() != null) ? item.getType() : "";
                        if ("부대".equals(type)) {
                            unitList.add(unitColor);
                        } else if ("휴가".equals(type)) {
                            personalList.add(vacationColor);
                        } else if ("특수".equals(type)) {
                            unitList.add(0, specialColor);   // 진급일·전역일은 맨 앞에
                        } else {
                            personalList.add(personalColor);
                        }
                    }
                }
                dotColorList.addAll(unitList);
                dotColorList.addAll(personalList);
            }

            dots1[i].setVisibility(!dotColorList.isEmpty() ? View.VISIBLE : View.INVISIBLE);
            if (!dotColorList.isEmpty()) {
                dots1[i].setBackgroundTintList(ColorStateList.valueOf(dotColorList.get(0)));
            }

            dots2[i].setVisibility(dotColorList.size() >= 2 ? View.VISIBLE : View.INVISIBLE);
            if (dotColorList.size() >= 2) {
                dots2[i].setBackgroundTintList(ColorStateList.valueOf(dotColorList.get(1)));
            }

            dots3[i].setVisibility(dotColorList.size() >= 3 ? View.VISIBLE : View.INVISIBLE);
            if (dotColorList.size() >= 3) {
                dots3[i].setBackgroundTintList(ColorStateList.valueOf(dotColorList.get(2)));
            }
        }
    }

    // [수정 내역]
    // - 최초 원래 코드:
    //     for (ScheduleItem item : unitSchedules) {
    //         if (selectedFullDate != null && selectedFullDate.equals(item.getDate())) {
    //             matchedItems.add(item);
    //         }
    //     }
    // - 수정 의도: 선택한 날짜에 부대 일정과 개인 일정이 함께 존재할 때 '부대 일정'을 1순위로 위젯 카드 상단에 노출 보장
    // - 수정 내용: "부대" 일정을 먼저 리스트에 추가한 뒤 기타 일정을 추가하도록 2단계 순서 정렬 적용
    private void displayScheduleForSelectedDate() {
        if (binding == null) return;

        List<ScheduleItem> matchedItems = new ArrayList<>();
        // 1순위: 부대 일정 우선 추가
        for (ScheduleItem item : unitSchedules) {
            if (selectedFullDate != null && selectedFullDate.equals(item.getDate()) && "부대".equals(item.getType())) {
                matchedItems.add(item);
            }
        }
        // 2순위: 기타 일정(개인/휴가) 추가
        for (ScheduleItem item : unitSchedules) {
            if (selectedFullDate != null && selectedFullDate.equals(item.getDate()) && !"부대".equals(item.getType())) {
                matchedItems.add(item);
            }
        }

        // 같은 날 안에서는 시작 시간이 빠른 순서로 (시간 없는 종일 일정이 맨 앞)
        matchedItems.sort((a, b) -> {
            String ta = (a.getStartTime() != null) ? a.getStartTime() : "";
            String tb = (b.getStartTime() != null) ? b.getStartTime() : "";
            return ta.compareTo(tb);
        });

        if (!matchedItems.isEmpty()) {
            ScheduleItem firstItem = matchedItems.get(0);

            String time = firstItem.getStartTime();
            if (time == null || time.isEmpty()) {
                time = activity.getString(R.string.home_schedule_all_day);
            }
            binding.tvTodayScheduleTime.setVisibility(View.VISIBLE);
            binding.tvTodayScheduleTime.setText(time);
            binding.tvTodayScheduleTitle.setText(firstItem.getTitle());

            String desc = (firstItem.getLocation() != null) ? firstItem.getLocation() : "";
            if (firstItem.getMemo() != null && !firstItem.getMemo().isEmpty()) {
                if (!desc.isEmpty()) desc += " · ";
                desc += firstItem.getMemo();
            }
            binding.tvTodayScheduleDesc.setText(desc);

            if (matchedItems.size() > 1) {
                int extraCount = matchedItems.size() - 1;
                binding.tvTodayScheduleMore.setText("+" + extraCount + "개 일정");
                binding.tvTodayScheduleMore.setVisibility(View.VISIBLE);
            } else {
                binding.tvTodayScheduleMore.setVisibility(View.GONE);
            }
        } else {
            binding.tvTodayScheduleTime.setVisibility(View.GONE);
            binding.tvTodayScheduleTitle.setText("일정 없음");
            binding.tvTodayScheduleDesc.setText("선택한 날짜에 예정된 일정이 없습니다.");
            binding.tvTodayScheduleMore.setVisibility(View.GONE);
        }
    }
}
