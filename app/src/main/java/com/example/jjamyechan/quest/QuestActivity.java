package com.example.jjamyechan.quest;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.jjamyechan.R;
import com.example.jjamyechan.User;
import com.example.jjamyechan.UserManager;
import com.example.jjamyechan.databinding.ActivityQuestBinding;
import com.example.jjamyechan.databinding.ItemQuestBundleBinding;

import java.util.ArrayList;
import java.util.List;

public class QuestActivity extends AppCompatActivity {
    boolean canEditQuest = false;   // onCreate 에서 Intent 값으로 정해요
    private List<Quest> quests;
    private List<QuestBundle> questBundles;
    private QuestRank rank;
    private List<QuestProgress> questProgresses;

    // 바인딩 및 런처 onCreate 말고 다른 함수에서도 불러올 수 있게 필드에 선언
    private ActivityQuestBinding binding;

    private ActivityResultLauncher<Intent> launcher;
    private ActivityResultLauncher<Intent> bundleCreateLauncher;
    private ActivityResultLauncher<Intent> bundleEditLauncher;
    private ActivityResultLauncher<Intent> xpLauncher;

    private QuestViewModel questViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        // 바인딩
        binding = ActivityQuestBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // 뒤로가기 버튼
        binding.questBack.setOnClickListener(view -> finish());

        // 편집 권한은 FeatureNavigator.openQuest 가 Intent 로 넘겨 줘요
        // 값이 없으면(false) 편집할 수 없는 일반 인원으로 봐요
        canEditQuest = getIntent().getBooleanExtra("canEditQuest", false);

        // 상단 카드 현재 계급 표시를 로그인한 유저에 맞춰 반영
        bindCurrentUserRankHeading();

        // 뷰 모델의 퀘스트, 진행사항, 묶음 가져오기(레퍼런스도 뷰모델꺼 사용)
        questViewModel = new ViewModelProvider(this).get(QuestViewModel.class);

        questBundles = questViewModel.getQuestBundles();
        quests = questViewModel.getQuests();
        questProgresses = questViewModel.getQuestProgresses();

        // 데이터 바뀌었을 경우도 반영 (서버 로드 완료, 생성/수정/삭제, XP 기준 변경)
        questViewModel.getDataVersion().observe(this, new Observer<Integer>() {
            @Override
            public void onChanged(Integer integer) {
                if (rank != null) {
                    showBundlesForRank(rank);
                }
            }
        });

        // 오류 메시지 즉각 출력(토스트로)
        questViewModel.getErrorMessage().observe(this, new Observer<String>() {
            @Override
            public void onChanged(String s) {
                if (s != null) {
                    Toast.makeText(QuestActivity.this, s, Toast.LENGTH_SHORT).show();
                }
            }
        });

        // 체크한 랭크 불러오기
        questViewModel.getSelectedRank().observe(this, new Observer<QuestRank>() {
            @Override
            public void onChanged(QuestRank questRank) {
                rank = questRank;
                switch (rank) {
                    case PRIVATE:
                        binding.questRankTabs.check(R.id.quest_rank_tab_private);
                        break;
                    case FIRST_CLASS:
                        binding.questRankTabs.check(R.id.quest_rank_tab_first_class);
                        break;
                    case CORPORAL:
                        binding.questRankTabs.check(R.id.quest_rank_tab_corporal);
                        break;
                    case SERGEANT:
                        binding.questRankTabs.check(R.id.quest_rank_tab_sergeant);
                        break;
                }
                showBundlesForRank(rank);
            }
        });

        // 퀘스트 편집, 생성 액티비티 런처 등록
        launcher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), new ActivityResultCallback<ActivityResult>() {
            @Override
            public void onActivityResult(ActivityResult o) {
                Log.d("LEE", "onActivityResult() to launcher");

                if (o.getResultCode() == RESULT_OK && o.getData() != null) {
                    String categoryName = o.getData().getStringExtra("questCategory");
                    QuestCategory category = (categoryName != null) ? QuestCategory.valueOf(categoryName) : null;
                    String title = o.getData().getStringExtra("questTitle");
                    String description = o.getData().getStringExtra("questDescription");
                    int rewardXp = o.getData().getIntExtra("questXp", 0);

                    if (o.getData().getBooleanExtra("isCreateMode", false)) {
                        String bundleId = o.getData().getStringExtra("bundleId");
                        questViewModel.createQuest(bundleId, title, description, rewardXp, category);
                    } else {
                        questViewModel.updateQuest(o.getData().getStringExtra("questId"), title, description, rewardXp, category);
                    }
                }
            }
        });

        // 묶음 추가 버튼 누를시 런처 등록
        bundleCreateLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), new ActivityResultCallback<ActivityResult>() {
            @Override
            public void onActivityResult(ActivityResult o) {
                Intent data = o.getData();
                if (o.getResultCode() == RESULT_OK && data != null) {
                    String newBundleName = data.getStringExtra("bundleName");
                    String newBundleDescription = data.getStringExtra("bundleDescription");
                    QuestRank newBundleRank = QuestRank.valueOf(data.getStringExtra("rank"));

                    questViewModel.createBundle(newBundleName, newBundleDescription, newBundleRank);
                }
            }
        });

        // 묶음 편집 버튼 누를시 런처 등록
        bundleEditLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), new ActivityResultCallback<ActivityResult>() {
            @Override
            public void onActivityResult(ActivityResult o) {
                Intent data = o.getData();
                if ((o.getResultCode() == RESULT_OK) && (data != null)) {
                    String changedBundleName = data.getStringExtra("bundleName");
                    String changedBundleId = data.getStringExtra("bundleId");
                    String changedBundleDescription = data.getStringExtra("bundleDescription");

                    QuestBundle selectedQuestBundle = null;
                    for (QuestBundle bundle : questBundles) {
                        if (bundle.getBundleId().equals(changedBundleId)) {
                            selectedQuestBundle = bundle;
                            break;
                        }
                    }

                    if (selectedQuestBundle != null) {
                        // 만약 번들 지우라는 값이 true라면 번들 및 퀘스트 삭제
                        if (data.getBooleanExtra("deleteBundle", false)) {
                            questViewModel.deleteBundle(changedBundleId);
                            return;
                        }
                        ArrayList<String> deletedQuestIds = data.getStringArrayListExtra("deletedQuestIds");
                        ArrayList<String> orderedQuestIds = data.getStringArrayListExtra("orderedQuestIds");

                        questViewModel.updateBundle(changedBundleId, changedBundleName, changedBundleDescription, deletedQuestIds, orderedQuestIds);
                    }
                }
            }
        });

        // XP 상세 / 레벨업 기준 설정 런처 등록
        xpLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), new ActivityResultCallback<ActivityResult>() {
            @Override
            public void onActivityResult(ActivityResult o) {
                Intent data = o.getData();
                if (o.getResultCode() != RESULT_OK || data == null) {
                    return;
                }

                ArrayList<Integer> changed = data.getIntegerArrayListExtra("levelRequirements");
                if (changed == null || changed.isEmpty()) {
                    return;
                }

                questViewModel.setLevelRequirements(changed);
                updateXpCard();
            }
        });

        // 계급 바꾸면 해야할 것 표시
        binding.questRankTabs.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(@NonNull RadioGroup radioGroup, int checkedId) {
                if (checkedId == R.id.quest_rank_tab_private) {
                    questViewModel.setSelectedRank(QuestRank.PRIVATE);
                } else if (checkedId == R.id.quest_rank_tab_first_class) {
                    questViewModel.setSelectedRank(QuestRank.FIRST_CLASS);
                } else if (checkedId == R.id.quest_rank_tab_corporal) {
                    questViewModel.setSelectedRank(QuestRank.CORPORAL);
                } else if (checkedId == R.id.quest_rank_tab_sergeant) {
                    questViewModel.setSelectedRank(QuestRank.SERGEANT);
                }
            }
        });

        // 편집 권한에 따라 보이는 요소들 처리
        if (canEditQuest) {
            binding.questBundleAdd.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    bundleCreateLauncher.launch(new Intent(QuestActivity.this, QuestBundleCreateActivity.class)
                            .putExtra("rank", rank.name())
                    );
                }
            });
        } else {
            binding.questBundleAdd.setVisibility(View.GONE);
        }

        // XP 텍스트 리스너 (XP 상세 내용 액티비티 접근)
        binding.questXpSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent xpIntent = new Intent(QuestActivity.this, QuestXpDetailActivity.class)
                        .putExtra("totalXp", questViewModel.getCompletedQuestXp())
                        .putExtra("totalQuestRewardXp", questViewModel.getTotalQuestRewardXp())
                        .putIntegerArrayListExtra("levelRequirements", questViewModel.getLevelRequirements())
                        .putExtra("canEditQuest", canEditQuest);
                xpLauncher.launch(xpIntent);
            }
        });
    }

    private void bindCurrentUserRankHeading() {
        User currentUser = UserManager.getCurrentUser();
        if (currentUser == null) return;

        boolean isOfficer = "officer".equals(currentUser.getMemberType());
        QuestRank userRank = isOfficer ? null : QuestXp.toQuestRank(currentUser.getRank());
        if (userRank == QuestRank.PRIVATE) {
            binding.questCurrentRank.setText(getString(R.string.quest_current_rank_private, currentUser.getName()));
            binding.questRankMark.setImageResource(R.drawable.quest_rank_mark_private);
        } else if (userRank == QuestRank.FIRST_CLASS) {
            binding.questCurrentRank.setText(getString(R.string.quest_current_rank_first_class, currentUser.getName()));
            binding.questRankMark.setImageResource(R.drawable.quest_rank_mark_first_class);
        } else if (userRank == QuestRank.CORPORAL) {
            binding.questCurrentRank.setText(getString(R.string.quest_current_rank_corporal, currentUser.getName()));
            binding.questRankMark.setImageResource(R.drawable.quest_rank_mark_corporal);
        } else if (userRank == QuestRank.SERGEANT) {
            binding.questCurrentRank.setText(getString(R.string.quest_current_rank_sergeant, currentUser.getName()));
            binding.questRankMark.setImageResource(R.drawable.quest_rank_mark_sergeant);
        } else {
            binding.questCurrentRank.setText(User.rankToKorean(currentUser.getRank()) + " " + currentUser.getName());
            binding.questRankMark.setImageResource(R.drawable.quest_rank_mark_officer);
        }
    }

    private void updateQuestCount(ItemQuestBundleBinding card, List<QuestProgress> questProgresses) {
        int totalQuestCount = questProgresses.size();
        int totalQuestCompleted = countCompleted(questProgresses);
        card.questBundleProgress.setText(getString(R.string.quest_bundle_progress_format, totalQuestCompleted, totalQuestCount));
    }

    // 클릭시 할 일, 퀘스트를 받아서 인텐트 객체를 만든다음 extra값에 퀘스트 정보를 넣음
    private void clickQuest(Quest quest) {
        if (this.canEditQuest) {
            launcher.launch(new Intent(QuestActivity.this, QuestEditorActivity.class)
                    .putExtra("questId", quest.getQuestId())
                    .putExtra("questCategory", quest.getCategory().name())
                    .putExtra("questTitle", quest.getTitle())
                    .putExtra("questDescription", quest.getDescription())
                    .putExtra("questXp", quest.getRewardXp())
            );
        } else {
            startActivity(new Intent(QuestActivity.this, QuestDetailActivity.class)
                    .putExtra("questTitle", quest.getTitle())
                    .putExtra("questDescription", quest.getDescription())
                    .putExtra("questXp", quest.getRewardXp())
            );
        }
    }

    private void showBundlesForRank(QuestRank rank) {
        if (rank == QuestRank.PRIVATE) {
            binding.questRankHeading.setText(getString(R.string.quest_rank_heading_private));
        } else if (rank == QuestRank.FIRST_CLASS) {
            binding.questRankHeading.setText(getString(R.string.quest_rank_heading_first_class));
        } else if (rank == QuestRank.CORPORAL) {
            binding.questRankHeading.setText(getString(R.string.quest_rank_heading_corporal));
        } else if (rank == QuestRank.SERGEANT) {
            binding.questRankHeading.setText(getString(R.string.quest_rank_heading_sergeant));
        }

        List<QuestProgress> rankProgresses = new ArrayList<>();

        binding.questBundleContainer.removeAllViews();
        for (QuestBundle bundle : questBundles) {
            if (bundle.getRank() != rank) {
                continue;
            }

            ItemQuestBundleBinding card = ItemQuestBundleBinding.inflate(getLayoutInflater(), binding.questBundleContainer, false);

            card.questBundleName.setText(bundle.getName());
            if (bundle.getDescription() == null || bundle.getDescription().isEmpty()) {
                card.questBundleDescription.setVisibility(View.GONE);
            } else {
                card.questBundleDescription.setVisibility(View.VISIBLE);
                card.questBundleDescription.setText(bundle.getDescription());
            }

            List<Quest> bundleQuests = new ArrayList<>();
            List<QuestProgress> bundleProgresses = new ArrayList<>();

            for (Quest quest : quests) {
                if (!bundle.getBundleId().equals(quest.getBundleId())) {
                    continue;
                }

                for (QuestProgress progress : questProgresses) {
                    if (quest.getQuestId().equals(progress.getQuestId())) {
                        bundleQuests.add(quest);
                        bundleProgresses.add(progress);
                        break;
                    }
                }
            }

            rankProgresses.addAll(bundleProgresses);

            QuestAdapter adapter = new QuestAdapter(
                    bundleQuests,
                    bundleProgresses,
                    (progress) -> {
                        questViewModel.saveProgress(progress);
                        updateQuestCount(card, bundleProgresses);
                        binding.questRankProgress.setText(getString(R.string.quest_rank_progress_format, countCompleted(rankProgresses), rankProgresses.size()));
                        updateXpCard();
                    },
                    quest -> clickQuest(quest)
            );

            card.questRowRecycler.setLayoutManager(new LinearLayoutManager(this));
            card.questRowRecycler.setAdapter(adapter);
            updateQuestCount(card, bundleProgresses);

            binding.questBundleContainer.addView(card.getRoot());

            if (this.canEditQuest) {
                card.questAddToBundle.setVisibility(View.VISIBLE);
                card.questAddToBundle.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        launcher.launch(new Intent(QuestActivity.this, QuestEditorActivity.class)
                                .putExtra("isCreateMode", true)
                                .putExtra("bundleId", bundle.getBundleId())
                                .putExtra("bundleName", bundle.getName())
                        );
                    }
                });

                card.questBundleEdit.setVisibility(View.VISIBLE);
                card.questBundleEdit.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        ArrayList<Bundle> questItems = new ArrayList<>();
                        for (int i = 0; i < bundleQuests.size(); i++) {
                            Quest quest = bundleQuests.get(i);
                            QuestProgress progress = bundleProgresses.get(i);

                            Bundle item = new Bundle();
                            item.putString("questId", quest.getQuestId());
                            item.putString("title", quest.getTitle());
                            item.putBoolean("completed", progress.isCompleted());

                            questItems.add(item);
                        }

                        bundleEditLauncher.launch(new Intent(QuestActivity.this, QuestBundleEditorActivity.class)
                                .putExtra("bundleId", bundle.getBundleId())
                                .putExtra("bundleName", bundle.getName())
                                .putExtra("bundleDescription", bundle.getDescription())
                                .putExtra("bundleRank", bundle.getRank().name())
                                .putParcelableArrayListExtra("questItems", questItems)
                        );
                    }
                });
            } else {
                card.questAddToBundle.setVisibility(View.GONE);
                card.questBundleEdit.setVisibility(View.GONE);
            }
        }

        updateXpCard();
        binding.questRankProgress.setText(getString(R.string.quest_rank_progress_format, countCompleted(rankProgresses), rankProgresses.size()));
    }

    // 퀘스트 진행 리스트에서 완료한 개수 세기
    private int countCompleted(List<QuestProgress> progresses) {
        int count = 0;
        for (QuestProgress progress : progresses) {
            if (progress.isCompleted()) {
                count++;
            }
        }
        return count;
    }

    // 상단 xp 및 레벨 카드 업데이트 showBundlesForRank 맨 마지막에, checkedClickListener 마지막부분에 쓰임
    private void updateXpCard() {
        QuestXp.XpState xpState = QuestXp.calculate(
                questViewModel.getCompletedQuestXp(),
                questViewModel.getLevelRequirements()
        );

        if (xpState.isMaxLevel) {
            binding.questLevel.setText(R.string.quest_xp_detail_max_level);
        } else {
            binding.questLevel.setText(getString(R.string.quest_xp_current_level_format, xpState.level));
        }

        binding.questXpSettings.setText(getString(R.string.quest_xp_current_xp_format, xpState.currentXp, xpState.nextLevelXp));
        binding.questXpProgress.setMax(xpState.nextLevelXp);
        binding.questXpProgress.setProgressCompat((int) Math.min(xpState.currentXp, xpState.nextLevelXp), true);
    }
}
