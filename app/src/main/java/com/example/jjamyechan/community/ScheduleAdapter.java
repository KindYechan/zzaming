package com.example.jjamyechan.community;

import com.example.jjamyechan.R;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.jjamyechan.databinding.ItemScheduleBinding;
import com.example.jjamyechan.databinding.ItemVacationScheduleBinding;
import com.example.jjamyechan.community.model.ScheduleItem;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 일반 일정 및 휴가 일정을 표출하고 지난 일정을 회색 처리하며 구역 경계선 및 클릭 이벤트를 제어하는 어댑터 클래스
 */
public class ScheduleAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface OnItemClickListener {
        void onItemSelectDate(ScheduleItem item); // 카드 클릭: 해당 일자 및 월로 달력 이동
        void onItemDetailClick(ScheduleItem item); // 점 3개 클릭: 상세정보 팝업 활성화
    }

    private static final int TYPE_SCHEDULE = 0;
    private static final int TYPE_VACATION = 1;

    private List<ScheduleItem> scheduleList;
    private OnItemClickListener listener;
    private String todayStr = "";
    private String currentYM = "";
    private String selectedFullDate = "";

    public ScheduleAdapter(List<ScheduleItem> scheduleList) {
        this.scheduleList = scheduleList;
    }

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    public void setCalendarContext(String todayStr, String currentYM, String selectedFullDate) {
        this.todayStr = (todayStr != null) ? todayStr : "";
        this.currentYM = (currentYM != null) ? currentYM : "";
        this.selectedFullDate = (selectedFullDate != null) ? selectedFullDate : "";
    }

    public void setCalendarContext(String todayStr, String currentYM) {
        setCalendarContext(todayStr, currentYM, "");
    }

    @Override
    public int getItemViewType(int position) {
        ScheduleItem item = scheduleList.get(position);
        if (item != null && "휴가".equals(item.getType())) {
            return TYPE_VACATION;
        }
        return TYPE_SCHEDULE;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == TYPE_VACATION) {
            ItemVacationScheduleBinding binding = ItemVacationScheduleBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false
            );
            return new VacationViewHolder(binding);
        } else {
            ItemScheduleBinding binding = ItemScheduleBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false
            );
            return new ScheduleViewHolder(binding);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ScheduleItem item = scheduleList.get(position);
        if (item == null) return;

        boolean isSectionChanged = false;
        if (position > 0) {
            ScheduleItem previousItem = scheduleList.get(position - 1);
            isSectionChanged = !getSection(item).equals(getSection(previousItem));
        } else {
            isSectionChanged = true;
        }

        boolean isPast = "PAST".equals(getSection(item));
        holder.itemView.setAlpha(isPast ? 0.55f : 1.0f);

        // 카드 터치 시 상세정보 및 수정 다이얼로그 즉시 팝업 리스너
        View.OnClickListener itemDetailListener = v -> {
            if (listener != null) {
                listener.onItemDetailClick(item);
            }
        };

        holder.itemView.setOnClickListener(itemDetailListener);

        if (holder instanceof ScheduleViewHolder) {
            ScheduleViewHolder scheduleHolder = (ScheduleViewHolder) holder;
            bindScheduleItem(scheduleHolder, item, isSectionChanged);
            scheduleHolder.binding.scheduleItem.setOnClickListener(itemDetailListener);
        } else if (holder instanceof VacationViewHolder) {
            VacationViewHolder vacationHolder = (VacationViewHolder) holder;
            bindVacationItem(vacationHolder, item, isSectionChanged);
            vacationHolder.binding.vacationItem.setOnClickListener(itemDetailListener);
        }
    }

    private void bindScheduleItem(ScheduleViewHolder holder, ScheduleItem item, boolean isSectionChanged) {
        if (isSectionChanged) {
            holder.binding.layoutSectionHeader.setVisibility(View.VISIBLE);
            holder.binding.tvSectionTitle.setText(getSectionTitle(getSection(item), item));
        } else {
            holder.binding.layoutSectionHeader.setVisibility(View.GONE);
        }

        holder.binding.tvScheduleTitle.setText(item.getTitle());

        if (item.getLocation() != null && !item.getLocation().isEmpty()) {
            holder.binding.tvLocation.setVisibility(View.VISIBLE);
            holder.binding.tvLocation.setText(item.getLocation());
        } else {
            holder.binding.tvLocation.setVisibility(View.GONE);
        }

        // [수정 내역]
        // - 최초 원래 코드: int colorRes = "부대".equals(type) ? R.color.forest_700 : ("휴가".equals(type) ? R.color.vacation_text : R.color.personal);
        // - 수정 의도: 전역일 및 진급일 등 특수 일정 타입("특수") 표출 시 칙칙한 파란색(#3B5870) 스펙 적용
        // - 수정 내용: "특수" 타입 조건 분기를 추가하여 R.color.special_schedule 색상 매핑
        String type = (item.getType() != null) ? item.getType() : "";
        int colorRes;
        int barColorRes;
        if ("부대".equals(type)) {
            colorRes = R.color.forest_700;
            barColorRes = R.color.forest_500;
        } else if ("특수".equals(type)) {
            colorRes = R.color.special_schedule;
            barColorRes = R.color.special_schedule;
        } else if ("휴가".equals(type)) {
            colorRes = R.color.vacation_text;
            barColorRes = R.color.vacation;
        } else {
            colorRes = R.color.personal;
            barColorRes = R.color.personal;
        }

        int textColor = ContextCompat.getColor(holder.itemView.getContext(), colorRes);
        int barColor = ContextCompat.getColor(holder.itemView.getContext(), barColorRes);

        holder.binding.categoryBar.setBackgroundColor(barColor);
        holder.binding.tvScheduleTitle.setTextColor(textColor);
        holder.binding.tvStartDate.setTextColor(textColor);
        holder.binding.tvWeekdayTime.setTextColor(textColor);
        holder.binding.tvLocation.setTextColor(textColor);

        if (item.getDate() != null && item.getDate().contains("-")) {
            try {
                SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.KOREA);
                Date date = inputFormat.parse(item.getDate());

                SimpleDateFormat dateFormat = new SimpleDateFormat("MM.dd", Locale.KOREA);
                holder.binding.tvStartDate.setText(dateFormat.format(date));

                SimpleDateFormat dayFormat = new SimpleDateFormat("E", Locale.KOREA);
                String weekday = dayFormat.format(date);
                String startTime = (item.getStartTime() != null) ? item.getStartTime() : "";
                if (startTime.isEmpty()) {
                    startTime = "종일";   // 진급일·전역일처럼 시간이 없는 일정
                }
                // 올해가 아닌 일정은 연도를 붙여서, 순서가 헷갈리지 않게 해요 (예: "'28 수 종일", 칸이 좁아서 두 자리로)
                String year = item.getDate().substring(0, 4);
                String thisYear = String.valueOf(java.time.LocalDate.now().getYear());
                String yearPrefix = year.equals(thisYear) ? "" : "'" + year.substring(2) + " ";
                if (item.isMultiDay()) {
                    // 여러 날 일정: 시간 대신 마지막 날을 보여 줘요 (예: "월 ~ 12.16")
                    Date endDate = inputFormat.parse(item.getRangeEndDate());
                    holder.binding.tvWeekdayTime.setText(yearPrefix + weekday + " ~ " + dateFormat.format(endDate));
                } else {
                    holder.binding.tvWeekdayTime.setText(yearPrefix + weekday + " " + startTime);
                }
            } catch (Exception e) {
                holder.binding.tvStartDate.setText(item.getDate());
                holder.binding.tvWeekdayTime.setText(item.getTimeRange());
            }
        }
    }

    private void bindVacationItem(VacationViewHolder holder, ScheduleItem item, boolean isSectionChanged) {
        if (isSectionChanged) {
            holder.binding.layoutSectionHeader.setVisibility(View.VISIBLE);
            holder.binding.tvSectionTitle.setText(getSectionTitle(getSection(item), item));
        } else {
            holder.binding.layoutSectionHeader.setVisibility(View.GONE);
        }

        holder.binding.tvVacationTitle.setText(item.getTitle());
        // 기간 뱃지: 여러 날 휴가는 실제 일수, 하루짜리는 1일
        holder.binding.tvVacationDurationBadge.setText(item.getRangeDays() + "일");

        if (item.getDate() != null && item.getDate().contains("-")) {
            try {
                SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.KOREA);
                Date date = inputFormat.parse(item.getDate());
                // 마지막 날 (하루짜리면 첫날과 같아요)
                Date endDate = item.isMultiDay() ? inputFormat.parse(item.getRangeEndDate()) : date;

                SimpleDateFormat dateFormat = new SimpleDateFormat("MM.dd", Locale.KOREA);
                String startStr = dateFormat.format(date);
                String endStr = dateFormat.format(endDate);
                holder.binding.tvVacationStart.setText(startStr);
                holder.binding.tvVacationEndSub.setText("~ " + endStr);

                SimpleDateFormat dayFormat = new SimpleDateFormat("E", Locale.KOREA);
                String weekday = dayFormat.format(date);
                String endWeekday = dayFormat.format(endDate);
                holder.binding.tvVacationFlowSub.setText(startStr + "(" + weekday + ") 출발 · " + endStr + "(" + endWeekday + ") 복귀 예정");
            } catch (Exception e) {
                holder.binding.tvVacationStart.setText(item.getDate());
                holder.binding.tvVacationEndSub.setText("~ " + item.getDate());
                holder.binding.tvVacationFlowSub.setText(item.getDate() + " 출발");
            }
        }
    }

    private String getSection(ScheduleItem item) {
        if (item == null || item.getDate() == null) return "UNKNOWN";

        String date = item.getDate();

        if (selectedFullDate != null && !selectedFullDate.isEmpty() && date.equals(selectedFullDate)) {
            return "SELECTED_DATE";
        } else if (todayStr != null && !todayStr.isEmpty() && date.equals(todayStr)) {
            return "THIS_MONTH";
        } else if (todayStr != null && !todayStr.isEmpty() && date.compareTo(todayStr) < 0) {
            return "PAST";
        } else if (currentYM != null && !currentYM.isEmpty() && date.startsWith(currentYM)) {
            return "THIS_MONTH";
        } else {
            return "FUTURE";
        }
    }

    private String getSectionTitle(String sectionKey, ScheduleItem item) {
        switch (sectionKey) {
            case "SELECTED_DATE":
                if (item != null && todayStr != null && todayStr.equals(item.getDate())) {
                    return "오늘 일정";
                }
                return "선택한 날짜 일정";
            case "THIS_MONTH":
                return "이번 달 남은 일정";
            case "FUTURE":
                return "다가오는 일정";
            case "PAST":
                return "지난 일정";
            default:
                return "일정";
        }
    }

    @Override
    public int getItemCount() {
        return (scheduleList != null) ? scheduleList.size() : 0;
    }

    public static class ScheduleViewHolder extends RecyclerView.ViewHolder {
        ItemScheduleBinding binding;

        public ScheduleViewHolder(@NonNull ItemScheduleBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }

    public static class VacationViewHolder extends RecyclerView.ViewHolder {
        ItemVacationScheduleBinding binding;

        public VacationViewHolder(@NonNull ItemVacationScheduleBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
