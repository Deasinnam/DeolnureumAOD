package com.deolnureum.aod;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;

/** 화면 꺼짐을 지켜보다가 시계를 띄우는 상주 서비스 */
public class AodService extends Service {
    private static final String CH = "aod";
    static final String CH_SHOW = "aod_show";
    static final int SHOW_ID = 2;
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!Intent.ACTION_SCREEN_OFF.equals(i.getAction())) return;
            if (!Prefs.enabled(c)) return;
            if (Prefs.onlyCharging(c) && !Battery.charging(c)) return;
            Intent a = new Intent(c, AodActivity.class);
            a.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            // 1) '다른 앱 위에 표시' 권한으로 바로 띄우기
            if (Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(c)) {
                try { c.startActivity(a); } catch (RuntimeException ignored) {}
            }
            // 2) 알람 앱처럼 '전체 화면 알림'으로도 띄우기 (화면이 꺼진 잠금 상태에서 가장 확실)
            PendingIntent pi = PendingIntent.getActivity(c, 2, a, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n = new Notification.Builder(c, CH_SHOW)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("덜누름 AOD")
                    .setCategory(Notification.CATEGORY_ALARM)
                    .setFullScreenIntent(pi, true)
                    .setAutoCancel(true)
                    .setTimeoutAfter(15_000)
                    .build();
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null) nm.notify(SHOW_ID, n);
        }
    };

    static void start(Context c) {
        Intent i = new Intent(c, AodService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }
    static void stop(Context c) { c.stopService(new Intent(c, AodService.class)); }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && nm != null)
        {
            nm.createNotificationChannel(new NotificationChannel(CH, "덜누름 AOD 실행 중", NotificationManager.IMPORTANCE_MIN));
            NotificationChannel show = new NotificationChannel(CH_SHOW, "시계 띄우기", NotificationManager.IMPORTANCE_HIGH);
            show.setSound(null, null); show.enableVibration(false);
            nm.createNotificationChannel(show);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, SettingsActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(this, CH)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("덜누름 AOD")
                .setContentText("화면이 꺼지면 레트로 시계를 띄워요")
                .setContentIntent(open)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
        registerReceiver(screen, new IntentFilter(Intent.ACTION_SCREEN_OFF));
    }

    @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }
    @Override public void onDestroy() { try { unregisterReceiver(screen); } catch (IllegalArgumentException ignored) {} super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
