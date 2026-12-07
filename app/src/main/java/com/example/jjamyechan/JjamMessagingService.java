package com.example.jjamyechan;


import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

public class JjamMessagingService extends FirebaseMessagingService {
    private static final String TAG = "LGG";

//    @Override
//    public void onMessageReceived(@NonNull RemoteMessage message) {
//        String title;
//        String body;
//        RemoteMessage.Notification notification = message.getNotification();
//        if(notification == null || notification.getTitle().isEmpty()) {
//            title = "행정반 전파사항";
//            body = "";
//        } else {
//            title = notification.getTitle();
//            body = notification.getBody();
//        }
//
//        Log.d(TAG, "메시지 수신: " + title + " / " + body);
//        BroadcastNotifier.show(this, title, body);
//
//    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage message) {
        super.onMessageReceived(message);

        RemoteMessage.Notification notification = message.getNotification();

        String title = "행정반 전파사항";
        String body = "";

        if (notification != null) {
            if (notification.getTitle() != null && !notification.getTitle().isEmpty()) {
                title = notification.getTitle();
            }
            if (notification.getBody() != null) {
                body = notification.getBody();
            }
        }

        Log.d(TAG, "메시지 수신: " + title + " / " + body);
        BroadcastNotifier.show(this, title, body);
    }

    // deprecated 됐지만 로그캣 한번 찍어보려고(FCM연동 정상인지 확인 용도)
    @Override
    public void onNewToken(@NonNull String token) {
        super.onNewToken(token);
        Log.d(TAG, "FCM 토큰: " + token);
    }
}
