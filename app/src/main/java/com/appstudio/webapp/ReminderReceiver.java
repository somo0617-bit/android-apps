package com.appstudio.webapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * 약 복용 시간 알림을 띄우는 리시버.
 * MainActivity 의 AppBridge.scheduleReminders(...) 가 AlarmManager 로 하루마다 이 리시버를 깨운다.
 * 알림을 누르면 앱이 열려 바로 복용 체크를 할 수 있다.
 */
public class ReminderReceiver extends BroadcastReceiver {

    public static final String CHANNEL_ID = "med_reminder";

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            String title = intent.getStringExtra("title");
            String body = intent.getStringExtra("body");
            if (title == null || title.trim().isEmpty()) title = "약 먹을 시간이에요";
            if (body == null || body.trim().isEmpty()) body = "약 드실 시간이에요. 눌러서 복용 체크 하세요.";

            NotificationManager nm =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, "약 복용 알림", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("정해 둔 시간에 약 복용을 알려 줍니다.");
                nm.createNotificationChannel(ch);
            }

            Intent open = new Intent(context, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(context, 0, open, flags);

            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                b = new Notification.Builder(context, CHANNEL_ID);
            } else {
                b = new Notification.Builder(context);
            }
            b.setSmallIcon(android.R.drawable.ic_dialog_info);
            b.setContentTitle(title);
            b.setContentText(body);
            b.setAutoCancel(true);
            b.setContentIntent(pi);
            if (Build.VERSION.SDK_INT < 26) {
                b.setPriority(Notification.PRIORITY_HIGH);
            }

            nm.notify((int) (System.currentTimeMillis() % 100000), b.build());
        } catch (Exception e) {
            // 알림을 못 띄워도 앱 동작에는 영향이 없도록 조용히 넘어간다.
        }
    }
}
