package com.deolnureum.aod;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

/** 알람 시각이 되면 울리는 화면을 띄움 */
public class AlarmReceiver extends BroadcastReceiver {
    static final String CH = "alarm_ring";
    static final int RING_ID = 3;

    @Override public void onReceive(Context c, Intent i) {
        long now = System.currentTimeMillis();
        if (Prefs.napAt(c) != 0 && Prefs.napAt(c) <= now + 2000) Prefs.get(c).edit().putLong(Prefs.NAP_AT, 0).apply();
        if (Prefs.snoozeAt(c) != 0 && Prefs.snoozeAt(c) <= now + 2000) Prefs.get(c).edit().putLong(Prefs.SNOOZE_AT, 0).apply();
        ring(c);
        Alarm.schedule(c);   // 다음 알람 예약
    }

    static void ring(Context c) {
        Intent a = new Intent(c, AlarmActivity.class);
        a.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        if (Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(c)) {
            try { c.startActivity(a); } catch (RuntimeException ignored) {}
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "알람", NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(null, null); ch.enableVibration(false);
            nm.createNotificationChannel(ch);
        }
        PendingIntent pi = PendingIntent.getActivity(c, 12, a, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, CH)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("덜누름 알람")
                .setContentText("눌러서 알람 화면 열기")
                .setCategory(Notification.CATEGORY_ALARM)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        nm.notify(RING_ID, n);
    }
}
