package com.example.jjamyechan;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.jjamyechan.data.DataCallback;
import com.example.jjamyechan.data.DataProvider;
import com.example.jjamyechan.databinding.ActivitySettingsBinding;


// 설정 버튼을 누르면 나오는 화면
// 유저 정보 수정, 행정반 나가기, 로그아웃, 탈퇴 기능만 구현되어있음
// Todo: 앞으로 기능 추가할 Notification 기능을 사용할 지 switch로 선택할 수 있도록

public class SettingActivity extends AppCompatActivity {
    private ActivitySettingsBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        binding.btnBack.setOnClickListener(view -> {
            finish();
        });

        showProfile();

        binding.rowEditProfile.setOnClickListener(view -> {
            startActivity(new Intent(this, EditProfileActivity.class));
        });

        // 로그아웃
        binding.rowLogout.setOnClickListener(view -> {
            new AlertDialog.Builder(this)
                    .setMessage(R.string.set_logout_confirm)
                    .setPositiveButton(R.string.set_confirm_yes, (dialog, which) -> {
                        UserManager.logout();
                        // FCM(알림) 구독 업데이트
                        PushManager.syncSubscription(this);
                        Intent intent = new Intent(this, LoginActivity.class);
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                    })
                    .setNegativeButton(R.string.set_confirm_no, null)   // null = 그냥 닫기
                    .show();
        });

        // 행정반 나가기
        // 문구를 로그아웃용(set_logout_confirm)에서 나가기용으로 바꿨어요
        // 행정반을 만든 사람이면 더 자세한 경고 문구를 보여 줘요
        binding.rowLeaveUnit.setOnClickListener(view -> {
            int message;
            if (UserManager.isUnitOwner()) {
                message = R.string.set_leave_owner_confirm;
            } else {
                message = R.string.set_leave_confirm;
            }
            new AlertDialog.Builder(this)
                    .setMessage(message)
                    .setPositiveButton(R.string.set_confirm_yes, (dialog, which) -> {
                        UserManager.leaveUnit();
                        // FCM(알림) 구독 업데이트
                        PushManager.syncSubscription(this);

                        showProfile();
                    })
                    .setNegativeButton(R.string.set_confirm_no, null)   // null = 그냥 닫기
                    .show();
        });

        // 알림 수신 초기상태 반영
        binding.swBroadcastAlert.setChecked(PushManager.isBroadcastEnabled(this));
        // 알림 수신 체크 리스너
        binding.swBroadcastAlert.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(@NonNull CompoundButton compoundButton, boolean isChecked) {
                PushManager.setBroadcastEnabled(SettingActivity.this, isChecked);
            }
        });

    }
    protected void onRestart() {
        super.onRestart();
        showProfile();
    }
    // 프로필카드, 행정반 묶음

    // 설정에
    private void showProfile() {
        User user = UserManager.getCurrentUser();
        binding.tvProfileName.setText(user.getName());
        // 간부면 전역일을 안보여줍니다.
        // 화면 문구("간부")가 아니라 저장된 값(memberType)으로 판정해요
        // → 나중에 문구를 바꿔도 판정이 깨지지 않아요
        if ("officer".equals(user.getMemberType()))
            binding.tvProfileSub.setVisibility(View.GONE);
        else
            binding.tvProfileSub.setVisibility(View.VISIBLE);
        binding.tvProfileSub.setText(User.rankToKorean(user.getRank()) + " · 전역일 " + user.getDischargeDate());

        if (user.getUnitCode() == null) {
            binding.groupUnit.setVisibility(View.GONE);
        } else {
            binding.groupUnit.setVisibility(View.VISIBLE);
            showUnitName(user.getUnitCode());
        }
    }

    // 행정반 줄 오른쪽 글자: 가입한 행정반 이름 (행정반 화면 제목과 같은 규칙: 호칭이 있으면 호칭, 없으면 부대 이름)
    private void showUnitName(String unitCode) {
        DataProvider.units().getUnit(unitCode, new DataCallback<AdminRoon>() {
            @Override
            public void onSuccess(AdminRoon unit) {
                if (isFinishing() || isDestroyed()) return;
                String name = unit.getNickname();
                if (name == null || name.isEmpty()) {
                    name = unit.getUnitName();
                }
                binding.tvUnitInfoValue.setText(getString(R.string.unit_name, name));
            }

            @Override
            public void onFailure(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                binding.tvUnitInfoValue.setText(unitCode);   // 못 읽어 오면 부대 코드라도
            }
        });
    }
}
