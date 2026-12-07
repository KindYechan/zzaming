package com.example.jjamyechan.quest;

public class QuestBundle {
    private String bundleId;
    private String name;
    private String description;
    private QuestRank rank;
    private int order;

    public QuestBundle() {
    }

    public QuestBundle(String bundleId, String name, String description, QuestRank rank) {
        this(bundleId, name, description, rank, 0);
    }

    public QuestBundle(String bundleId, String name, String description, QuestRank rank, int order) {
        this.bundleId = bundleId;
        this.name = name;
        this.description = description;
        this.rank = rank;
        this.order = order;
    }

    public String getBundleId() {
        return bundleId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public QuestRank getRank() {
        return rank;
    }

    public int getOrder() {
        return order;
    }

    public void setBundleId(String bundleId) {
        this.bundleId = bundleId;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setRank(QuestRank rank) {
        this.rank = rank;
    }

    public void setOrder(int order) {
        this.order = order;
    }
}
