package com.example.jjamyechan.community.model;

public class ScheduleItem {
    private String id;        // 일정 고유 ID (id)
    private String date;      // 날짜 (예: "2025-03-30")
    private String title;     // 일정 제목 (예: "야간 경계근무")
    private String startTime; // 시작 시간 (예: "19:00")
    private String endTime;   // 종료 시간 (예: "20:00")
    private String location;  // 장소 (예: "초소 A")
    private String type;      // 일정 유형 (예: "개인", "부대", "휴가")
    private String memo;      // 메모/비고 (예: "방한용품 착용")

    // 여러 날 일정(하루에 한 건씩 저장돼요)을 목록에 한 줄로 묶어 보여 줄 때만 쓰는 값. 서버에는 저장하지 않아요
    private transient String rangeEndDate = null;   // 마지막 날 (예: "2025-04-02")
    private transient int rangeDays = 1;            // 며칠짜리인지

    public ScheduleItem() {}

    public ScheduleItem(String id, String date, String title, String startTime, String endTime, String location, String type, String memo) {
        this.id = id;
        this.date = date;
        this.title = title;
        this.startTime = startTime;
        this.endTime = endTime;
        this.location = location;
        this.type = type;
        this.memo = memo;
    }

    public ScheduleItem(String date, String title, String startTime, String endTime, String location, String type, String memo) {
        this("sched_" + System.currentTimeMillis(), date, title, startTime, endTime, location, type, memo);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    // 리스트 표출용 시간 범위 반환 헬퍼 메서드 ("19:00 ~ 20:00")
    public String getTimeRange() {
        if (startTime != null && endTime != null && !endTime.isEmpty()) {
            return startTime + " ~ " + endTime;
        } else if (startTime != null) {
            return startTime;
        } else {
            return "";
        }
    }

    //Getter
    public String getDate() {
        return date;
    }

    public String getTitle() {
        return title;
    }

    public String getStartTime() {
        return startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public String getLocation() {
        return location;
    }

    public String getType() {
        return type;
    }

    public String getMemo() {
        return (memo != null) ? memo : "";
    }

    //Setter
    public void setDate(String date) {
        this.date = date;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setStartTime(String startTime) {
        this.startTime = startTime;
    }

    public void setEndTime(String endTime) {
        this.endTime = endTime;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public void setType(String type) {
        this.type = type;
    }

    public void setMemo(String memo) {
        this.memo = memo;
    }

    public String getRangeEndDate() {
        return rangeEndDate;
    }

    public int getRangeDays() {
        return rangeDays;
    }

    // 묶음 정보 넣기 (하루짜리면 end = null, days = 1)
    public void setRange(String rangeEndDate, int rangeDays) {
        this.rangeEndDate = rangeEndDate;
        this.rangeDays = rangeDays;
    }

    public boolean isMultiDay() {
        return rangeDays > 1 && rangeEndDate != null;
    }
}
