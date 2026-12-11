package com.example.jjamyechan.community;

import com.example.jjamyechan.R;
import com.example.jjamyechan.data.DataProvider;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.jjamyechan.databinding.ActivityPostDetailBinding;
import com.example.jjamyechan.community.model.Comment;
import com.example.jjamyechan.community.model.User;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 게시글 본문 상세 조회, 좋아요 및 댓글 실시간 작성을 담당하는 액티비티 클래스
 */
public class PostDetailActivity extends AppCompatActivity {

    private ActivityPostDetailBinding binding;
    private int likeCount = 0;
    private boolean isLiked = false;
    private final List<Comment> commentList = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPostDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // 전달받은 게시글 정보 세팅
        Intent intent = getIntent();
        String postId = intent.getStringExtra("postId");
        String title = intent.getStringExtra("postTitle");
        String content = intent.getStringExtra("postContent");
        String author = intent.getStringExtra("postAuthor");
        String time = intent.getStringExtra("postTime");

        // 목록에서 받아 온 댓글로 먼저 바로 보여 주고, 아래에서 서버의 최신 댓글로 다시 채워요
        Serializable passedCommentsObj = intent.getSerializableExtra("postComments");
        if (passedCommentsObj instanceof List) {
            commentList.clear();
            commentList.addAll((List<Comment>) passedCommentsObj);
        }

        // 좋아요 수와 내가 눌렀는지 (게시판 목록에서 받아 와요)
        likeCount = intent.getIntExtra("postLikes", 0);
        isLiked = intent.getBooleanExtra("postLiked", false);

        binding.tvPostTitle.setText(title != null ? title : "게시글 제목");
        binding.tvPostBody.setText(content != null ? content : "본문 내용");
        binding.tvAuthorName.setText(author != null ? author : "작성자");
        binding.tvPostTime.setText(time != null ? time : "방금 전");

        if (author != null && !author.isEmpty()) {
            binding.tvAuthorAvatar.setText(author.substring(0, 1));
        }

        // 유저 권한 정보 및 게시글 삭제 권한 (간부 유저 또는 행정반/본인 작성자)
        String postAuthorUid = intent.getStringExtra("postAuthorUid");
        User currentUser = DataProvider.community().getCurrentUser();

        boolean isOfficer = "간부".equals(currentUser.getMemberType());
        boolean isMyPost = (postAuthorUid != null && postAuthorUid.equals(currentUser.getId()))
                || currentUser.getUserName().equals(author);
        boolean canDeletePost = isOfficer || isMyPost;

        if (canDeletePost) {
            binding.btnDeletePost.setVisibility(View.VISIBLE);
            binding.btnDeletePost.setOnClickListener(v -> {
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("게시글 삭제")
                        .setMessage("정말로 이 게시글을 삭제하시겠습니까?")
                        .setPositiveButton("삭제", (dialog, which) -> {
                            DataProvider.community().deletePost(postId, new CommunityRepository.OnCompleteListener() {
                                @Override
                                public void onSuccess() {
                                    Intent resultIntent = new Intent();
                                    resultIntent.putExtra("postId", postId);
                                    resultIntent.putExtra("isDeleted", true);
                                    setResult(RESULT_OK, resultIntent);
                                    Toast.makeText(PostDetailActivity.this, "게시글이 삭제되었습니다.", Toast.LENGTH_SHORT).show();
                                    finish();
                                }

                                @Override
                                public void onFailure(Exception e) {
                                    Toast.makeText(PostDetailActivity.this, "게시글 삭제 실패", Toast.LENGTH_SHORT).show();
                                }
                            });
                        })
                        .setNegativeButton("취소", null)
                        .show();
            });
        } else {
            binding.btnDeletePost.setVisibility(View.GONE);
        }

        // 뒤로가기
        binding.btnBack.setOnClickListener(v -> {
            Intent resultIntent = new Intent();
            resultIntent.putExtra("postId", postId);
            resultIntent.putExtra("updatedLikeCount", likeCount);
            resultIntent.putExtra("updatedCommentCount", commentList.size());
            resultIntent.putExtra("updatedComments", (Serializable) commentList);
            setResult(RESULT_OK, resultIntent);
            finish();
        });

        // 좋아요 버튼
        binding.btnLike.setText("좋아요 " + likeCount);
        updateLikeButtonUI();

        // 누르면 화면을 먼저 바꾸고 서버에 "나(id)를 누른 사람 목록에 넣기/빼기"를 저장해요
        // 저장에 실패하면 화면을 원래대로 되돌리고 알려 줘요
        binding.btnLike.setOnClickListener(v -> {
            boolean nowLiked = !isLiked;
            isLiked = nowLiked;
            likeCount = Math.max(likeCount + (nowLiked ? 1 : -1), 0);
            updateLikeButtonUI();
            binding.btnLike.setEnabled(false);   // 저장 끝날 때까지 연타 방지

            DataProvider.community().setPostLiked(postId, currentUser.getId(), nowLiked, likeCount,
                    new CommunityRepository.OnCompleteListener() {
                        @Override
                        public void onSuccess() {
                            binding.btnLike.setEnabled(true);
                        }

                        @Override
                        public void onFailure(Exception e) {
                            isLiked = !nowLiked;
                            likeCount = Math.max(likeCount + (nowLiked ? -1 : 1), 0);
                            updateLikeButtonUI();
                            binding.btnLike.setEnabled(true);
                            Toast.makeText(PostDetailActivity.this, "좋아요 저장에 실패했어요.", Toast.LENGTH_SHORT).show();
                        }
                    });
        });

        // 댓글 리사이클러뷰 연결
        CommentAdapter commentAdapter = new CommentAdapter(commentList);

        commentAdapter.setOnCommentDeleteListener((position, comment) -> {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("댓글 삭제")
                    .setMessage("댓글을 삭제하시겠습니까?")
                    .setPositiveButton("삭제", (dialog, which) -> {
                        if (position >= 0 && position < commentList.size()) {
                            Comment targetComment = commentList.get(position);
                            commentList.remove(position);
                            commentAdapter.notifyItemRemoved(position);
                            binding.tvCommentTotal.setText(String.valueOf(commentList.size()));
                            DataProvider.community().deleteCommentFromPost(postId, targetComment.getId(), new CommunityRepository.OnCompleteListener() {
                                
                                public void onSuccess() {}

                                // 서버에서 못 지웠으면 화면에 다시 돌려놓고 알려 줘요
                                @Override
                                public void onFailure(Exception e) {
                                    commentList.add(Math.min(position, commentList.size()), targetComment);
                                    commentAdapter.notifyDataSetChanged();
                                    binding.tvCommentTotal.setText(String.valueOf(commentList.size()));
                                    Toast.makeText(PostDetailActivity.this, "댓글 삭제에 실패했어요.", Toast.LENGTH_SHORT).show();
                                }
                            });
                            Toast.makeText(this, "댓글이 삭제되었습니다.", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("취소", null)
                    .show();
        });

        binding.rvComments.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(this));
        binding.rvComments.setAdapter(commentAdapter);
        binding.tvCommentTotal.setText(String.valueOf(commentList.size()));

        // 댓글 등록 버튼
        binding.btnSendComment.setOnClickListener(v -> {
            String commentText = binding.inputComment.getText().toString().trim();
            if (commentText.isEmpty()) {
                binding.inputComment.setError("댓글을 입력해주세요.");
                return;
            }

            Comment newComment = new Comment("c_" + System.currentTimeMillis(), postId, currentUser.getId(), currentUser.getUserName(), commentText, "방금 전");
            binding.btnSendComment.setEnabled(false);   // 저장 끝날 때까지 연타(중복 댓글) 방지

            // 서버 저장이 끝난 뒤에 화면에 붙여요 → 실패하면 입력한 글을 그대로 두고 알려 줘요
            DataProvider.community().addCommentToPost(postId, newComment, new CommunityRepository.OnCompleteListener() {
                @Override
                public void onSuccess() {
                    // 서버에서 최신 댓글을 불러오는 중에 이미 들어왔을 수 있어서, 같은 id 가 없을 때만 붙여요
                    boolean already = false;
                    for (Comment c : commentList) {
                        if (newComment.getId().equals(c.getId())) { already = true; break; }
                    }
                    if (!already) {
                        commentList.add(newComment);
                        commentAdapter.notifyItemInserted(commentList.size() - 1);
                    }
                    binding.tvCommentTotal.setText(String.valueOf(commentList.size()));
                    binding.inputComment.setText("");
                    binding.btnSendComment.setEnabled(true);
                    Toast.makeText(PostDetailActivity.this, "댓글이 등록되었습니다.", Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onFailure(Exception e) {
                    binding.btnSendComment.setEnabled(true);
                    Toast.makeText(PostDetailActivity.this, "댓글 저장에 실패했어요. 다시 시도해 주세요.", Toast.LENGTH_SHORT).show();
                }
            });
        });

        // 서버의 최신 댓글로 다시 채우기 (다른 사람이 단 댓글, 방금 단 댓글까지)
        DataProvider.community().fetchCommentsForPost(postId, new CommunityRepository.OnCommentLoadListener() {
            @Override
            public void onSuccess(List<Comment> comments) {
                commentList.clear();
                if (comments != null) commentList.addAll(comments);
                commentAdapter.notifyDataSetChanged();
                binding.tvCommentTotal.setText(String.valueOf(commentList.size()));
            }

            @Override
            public void onFailure(Exception e) {
                // 못 불러오면 목록에서 받아 온 댓글을 그대로 보여 줘요
            }
        });
    }

    private void updateLikeButtonUI() {
        binding.btnLike.setSelected(isLiked);
        binding.btnLike.setText((isLiked ? "◆ 좋아요 " : "◇ 좋아요 ") + likeCount);
        int colorRes = isLiked ? R.color.personal : R.color.cm_text_secondary;
        binding.btnLike.setTextColor(androidx.core.content.ContextCompat.getColor(this, colorRes));
    }
}
