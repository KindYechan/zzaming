package com.example.jjamyechan.quest;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.jjamyechan.R;
import com.example.jjamyechan.databinding.ItemQuestBinding;

import java.util.List;

public class QuestAdapter extends RecyclerView.Adapter<QuestAdapter.QuestViewHolder> {

    public interface OnQuestCheckListener {
        void onQuestCheckedChanged(QuestProgress progress);
    }

    public interface OnQuestClickListener {
        void onQuestClick(Quest quest);
    }

    private final List<Quest> quests;
    private final List<QuestProgress> questProgresses;
    // 리스너 객체(익명함수 형태로 전해져옴) 받아옴
    private final OnQuestCheckListener checkListener;
    private final OnQuestClickListener clickListener;

    public QuestAdapter(List<Quest> quests, List<QuestProgress> questProgresses, OnQuestCheckListener checkListener, OnQuestClickListener clickListener) {
        this.quests = quests;
        this.questProgresses = questProgresses;
        this.checkListener = checkListener;
        this.clickListener = clickListener;
    }

    public static class QuestViewHolder extends RecyclerView.ViewHolder {
        private final ItemQuestBinding binding;

        public QuestViewHolder(@NonNull ItemQuestBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        private void bindQuestTitle(String questTitle) {
            binding.questItemTitle.setText(questTitle);
        }

        private void bindQuestDetail(Quest quest, QuestProgress progress) {
            if (progress.isCompleted()) {
                binding.questItemDetails.setText(itemView.getContext().getString(R.string.quest_editor_preview_done, Integer.toString(quest.getRewardXp())));
            } else {
                binding.questItemDetails.setText(itemView.getContext().getString(R.string.quest_item_reward_format, quest.getCategory().getName(), quest.getRewardXp()));
            }
        }

        private void bindQuestCheckBox(Quest quest, QuestProgress progress, OnQuestCheckListener listener) {
            // 리사이클 할 때 이전 없어진 리스너 재사용을 방지, 체크 형태도 현재 형태로
            binding.questItemCheck.setOnCheckedChangeListener(null);
            binding.questItemCheck.setChecked(progress.isCompleted());
            binding.questItemCheck.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(@NonNull CompoundButton compoundButton, boolean isChecked) {
                    progress.setCompleted(isChecked);
                    bindQuestDetail(quest, progress);
                    if (listener != null) {
                        listener.onQuestCheckedChanged(progress);
                    }
                }
            });
        }

        // 퀘스트 제목이나 > 문자 클릭했을 때 넘어가는 이벤트 할당 함수.
        private void clickQuestEvent(Quest quest, OnQuestClickListener listener) {
            View.OnClickListener clickEvent = new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    listener.onQuestClick(quest);
                }
            };

            binding.questItemTitle.setOnClickListener(clickEvent);
            binding.questRightIcon.setOnClickListener(clickEvent);
        }
    }

    @NonNull
    @Override
    public QuestViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemQuestBinding binding = ItemQuestBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        return new QuestViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull QuestViewHolder holder, int position) {
        Quest quest = quests.get(position);
        QuestProgress progress = questProgresses.get(position);

        holder.bindQuestTitle(quest.getTitle());
        holder.bindQuestDetail(quest, progress);
        holder.bindQuestCheckBox(quest, progress, checkListener);
        holder.clickQuestEvent(quest, clickListener);
    }

    @Override
    public int getItemCount() {
        return quests.size();
    }
}
