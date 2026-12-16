package com.lehar.browser;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;

/** Keeps the app alive, with a progress notification, while something is downloading. */
public final class DownloadService extends Service {
    private final Handler handler = new Handler();

    static void start(Context c) {
        try {
            Intent i = new Intent(c, DownloadService.class);
            if (Build.VERSION.SDK_INT >= 26)
                Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i);
            else c.startService(i);
        } catch (Exception ignored) { }  // the download still runs while the app is open
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            Downloads d = Downloads.get(DownloadService.this);
            if (!d.active()) {
                stopForeground(true);
                stopSelf();
                return;
            }
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1, note());
            handler.postDelayed(this, 1000);
        }
    };

    private Notification note() {
        long done = 0, total = 0;
        int n = 0;
        boolean known = true;
        String name = "";
        for (Downloads.Item i : Downloads.get(this).snapshot()) {
            if (i.state != Downloads.RUNNING) continue;
            n++;
            name = i.name;
            done += i.done;
            if (i.total > 0) total += i.total;
            else known = false;
        }
        Notification.Builder b = new Notification.Builder(this)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(n > 1 ? n + " downloads" : name)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, total > 0 ? (int) (done * 100 / total) : 0, !known || total <= 0)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                        0x04000000 /* FLAG_IMMUTABLE */));
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                Class<?> ch = Class.forName("android.app.NotificationChannel");
                Object channel = ch.getConstructor(String.class, CharSequence.class, int.class)
                        .newInstance("downloads", "Downloads", 2 /* IMPORTANCE_LOW */);
                NotificationManager.class.getMethod("createNotificationChannel", ch)
                        .invoke(getSystemService(NOTIFICATION_SERVICE), channel);
                Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, "downloads");
            } catch (Exception ignored) { }
        }
        return b.build();
    }

    /** Android 15 limits a data-sync service to about six hours; stop cleanly instead of being killed. */
    public void onTimeout(int startId, int fgsType) {
        stopForeground(true);
        stopSelf();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, note());
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 1000);
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
