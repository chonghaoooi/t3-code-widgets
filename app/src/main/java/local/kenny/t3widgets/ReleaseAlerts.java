package local.kenny.t3widgets;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import java.io.IOException;

/** App release preferences survive Mac switches and are independent of widget refresh. */
final class ReleaseAlerts {
    static final String CHANNEL="app_releases";
    static final String REVIEW="local.kenny.t3widgets.REVIEW_RELEASE";
    static final int NOTICE=12;
    static final int REQUEST=121;
    private static final String LAST="notified";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("release_alerts",Context.MODE_PRIVATE);
    }
    static boolean enabled(Context c) { return prefs(c).getBoolean("enabled",true); }
    private static boolean needsPermission(Context c) {
        return Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                !=PackageManager.PERMISSION_GRANTED;
    }
    static boolean allowed(Context c) {
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(needsPermission(c) || !manager.areNotificationsEnabled()) return false;
        NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
        return channel==null || channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }

    static void onOpen(Activity screen) {
        if(screen.isFinishing()) return;
        ReleaseJob.configure(screen);
        if(enabled(screen) && needsPermission(screen) && !prefs(screen).getBoolean("asked",false))
            requestPermission(screen);
    }
    private static void requestPermission(Activity screen) {
        if(Build.VERSION.SDK_INT>=33) {
            prefs(screen).edit().putBoolean("asked",true).apply();
            screen.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},REQUEST);
        }
    }

    static void setEnabled(Activity screen,boolean on) {
        prefs(screen).edit().putBoolean("enabled",on).apply();
        if(!on) {
            screen.getSystemService(NotificationManager.class).cancel(NOTICE);
        } else if(!allowed(screen)) {
            if(Build.VERSION.SDK_INT>=33 && needsPermission(screen) &&
                    (!prefs(screen).getBoolean("asked",false) ||
                            screen.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
                requestPermission(screen);
            } else {
                NotificationManager manager=screen.getSystemService(NotificationManager.class);
                boolean channelOnly=manager.areNotificationsEnabled() && !needsPermission(screen);
                Intent settings=new Intent(channelOnly?Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS:
                        Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,screen.getPackageName());
                if(channelOnly) settings.putExtra(Settings.EXTRA_CHANNEL_ID,CHANNEL);
                try { screen.startActivity(settings); }
                catch(ActivityNotFoundException | SecurityException unavailable) {
                    Toast.makeText(screen,R.string.notification_settings_missing,Toast.LENGTH_LONG).show();
                }
            }
        }
        ReleaseJob.configure(screen);
    }

    static void notifyIfNew(Context c,GitHubRelease release) {
        if(!enabled(c) || !allowed(c) || release.download==null) return;
        String installed=GitHubRelease.installedVersion(c);
        try {
            if(release.compareToInstalled(installed)<=0 ||
                    release.compareToInstalled(prefs(c).getString(LAST,installed))<=0) return;
        } catch(IOException invalidVersion) { return; }
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,c.getString(R.string.release_alerts),
                NotificationManager.IMPORTANCE_DEFAULT));
        Intent review=new Intent(c,WidgetSettings.class).setAction(REVIEW)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap=PendingIntent.getActivity(c,NOTICE,review,PendingIntent.FLAG_IMMUTABLE);
        Notification notification=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.t3)
                .setContentTitle(c.getString(R.string.release_title,release.version))
                .setContentText(c.getString(R.string.release_detail))
                .setContentIntent(tap).setAutoCancel(true).setCategory(Notification.CATEGORY_STATUS).build();
        try {
            // Permission can be revoked while a check is running. Record only posted alerts.
            manager.notify(NOTICE,notification);
            prefs(c).edit().putString(LAST,release.version).apply();
        } catch(SecurityException revoked) { /* Recheck permission on the next app open. */ }
    }
}
