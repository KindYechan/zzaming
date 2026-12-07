package com.example.jjamyechan.quest;

public class QuestProgress {
    private String questId;
    private boolean completed;

    public QuestProgress() {
    }

    public QuestProgress(String questId) {
        this.questId = questId;
        this.completed = false;
    }

    public QuestProgress(String questId, boolean completed) {
        this.questId = questId;
        this.completed = completed;
    }

    public String getQuestId() {
        return questId;
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setQuestId(String questId) {
        this.questId = questId;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }
}
