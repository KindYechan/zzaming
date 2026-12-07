package com.example.jjamyechan.quest;

public class Quest {
    private String questId;
    private String bundleId;
    private String title;
    private String description;
    private int rewardXp;
    private QuestCategory category;
    private int order;

    public Quest() {
    }

    public Quest(String questId, String bundleId, String title, String description, int rewardXp, QuestCategory category) {
        this(questId, bundleId, title, description, rewardXp, category, 0);
    }

    public Quest(String questId, String bundleId, String title, String description, int rewardXp, QuestCategory category, int order) {
        this.questId = questId;
        this.bundleId = bundleId;
        this.title = title;
        this.description = description;
        this.rewardXp = rewardXp;
        this.category = category;
        this.order = order;
    }

    public String getQuestId() {
        return questId;
    }

    public String getBundleId() {
        return bundleId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public int getRewardXp() {
        return rewardXp;
    }

    public QuestCategory getCategory() {
        return category;
    }

    public int getOrder() {
        return order;
    }

    public void setQuestId(String questId) {
        this.questId = questId;
    }

    public void setBundleId(String bundleId) {
        this.bundleId = bundleId;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setRewardXp(int rewardXp) {
        this.rewardXp = rewardXp;
    }

    public void setCategory(QuestCategory category) {
        this.category = category;
    }

    public void setOrder(int order) {
        this.order = order;
    }
}
