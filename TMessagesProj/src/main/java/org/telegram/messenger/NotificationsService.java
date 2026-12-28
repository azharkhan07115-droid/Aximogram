/*
 * This is the source code of Telegram for Android v. 1.3.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.messenger;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.core.app.NotificationCompat;


public class NotificationsService extends Service {

    private static final String CHANNEL = "axiom_push_silent_v1";
    static volatile boolean active;

    @Override public void onCreate() {
        super.onCreate();
        try {
            boolean resident = getSharedPreferences("nkmrcfg", MODE_PRIVATE)
                    .getBoolean("PushServiceTypeInAppDialog", false);
            String channelId = resident ? CHANNEL : CHANNEL + "_min";
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel = new NotificationChannel(channelId, "Push Service",
                        resident ? NotificationManager.IMPORTANCE_LOW : NotificationManager.IMPORTANCE_MIN);
                channel.setShowBadge(false);
                channel.setSound(null, null);
                channel.enableLights(false);
                channel.enableVibration(false);
                getSystemService(NotificationManager.class).createNotificationChannel(channel);
            }
            Notification notification = new NotificationCompat.Builder(this, channelId)
                    .setSmallIcon(R.drawable.exteraless_notification)
                    .setContentText("Listening for messages")
                    .setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true)
                    .setSilent(true).setPriority(resident ? NotificationCompat.PRIORITY_LOW : NotificationCompat.PRIORITY_MIN)
                    .setCategory(NotificationCompat.CATEGORY_SERVICE).build();
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(9999, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING);
            } else {
                startForeground(9999, notification);
            }
            active = true;
        } catch (RuntimeException error) {
            Log.w("TFOSS", "Unable to enter foreground", error);
            stopSelf();
            return;
        }
        ApplicationLoader.postInitApplication();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        return active ? START_STICKY : START_NOT_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        active = false;
        stopForeground(true);
        super.onDestroy();
    }
}
