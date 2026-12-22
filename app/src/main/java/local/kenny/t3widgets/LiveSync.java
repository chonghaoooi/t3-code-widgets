package local.kenny.t3widgets;

import android.app.KeyguardManager;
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
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/** One visible, user-controlled sync session shared by every widget. */
public class LiveSync extends Service {
    static final long INTERVAL = 10_000L;
    private static final String CHANNEL = "widget_updates";
    private static final String STOP = "local.kenny.t3widgets.PAUSE";
    private static final int NOTICE = 10;
    private static boolean active;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean registered;
    private int idleTicks;
    private final Runnable tick = this::poll;
    private boolean scheduled;

    private void cancelPoll() {
        handler.removeCallbacks(tick);
        scheduled=false;
    }
    void requestStatus() {
        Status.refresh(this,()->{});
    }

    static boolean active() { return active; }
    static boolean enabled(Context c) { return Status.prefs(c).getBoolean("live",true); }
    static void setEnabled(Context c, boolean on) {
        Status.prefs(c).edit().putBoolean("live",on).apply();
        if(!on) c.stopService(new Intent(c,LiveSync.class));
    }
    // Only the foreground gallery starts a session. Android 15 resets its
    // dataSync budget when the user brings the gallery back to the foreground.
    static boolean startFromGallery(Context c) {
        if(!enabled(c)) return false;
        if(active) return true;
        try {
            return c.startForegroundService(new Intent(c,LiveSync.class))!=null;
        } catch(IllegalStateException | SecurityException ex) {
            return false;
        }
    }
    static PendingIntent gallery(Context c) {
        Intent intent = new Intent(c,Gallery.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c,0,intent,PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification notification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL,"Live widgets",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
        PendingIntent pause = PendingIntent.getService(this,0,
                new Intent(this,LiveSync.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL)
                .setSmallIcon(R.drawable.t3)
                .setContentTitle("T3 Widgets · Live")
                .setContentText("Checking every 10 seconds while unlocked")
                .setContentIntent(gallery(this))
                .setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder(null,"Turn off",pause).build())
                .build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent!=null && STOP.equals(intent.getAction())) {
            setEnabled(this,false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if(!enabled(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if(active) return START_NOT_STICKY;
        try {
            if(Build.VERSION.SDK_INT>=29)
                startForeground(NOTICE,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(NOTICE,notification());
        } catch(IllegalStateException | SecurityException ex) {
            stopSelf();
            return START_NOT_STICKY;
        }
        active=true;
        IntentFilter f=new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        if(Build.VERSION.SDK_INT>=33) registerReceiver(screen,f,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screen,f);
        registered=true;
        poll();
        return START_NOT_STICKY;
    }

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent intent) {
            if(Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) cancelPoll();
            else if(!scheduled) poll();
        }
    };

    private void poll() {
        cancelPoll();
        if(!active || !enabled(this)) return;
        if(!getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked()) return;

        // Allow time for the launcher to finish placing a newly pinned widget.
        if(!Status.galleryVisible() && !Widgets.hasDataWidgets(this)) {
            if(++idleTicks>=3) { stopSelf(); return; }
        } else {
            idleTicks=0;
            requestStatus();
        }
        scheduled=handler.postDelayed(tick,INTERVAL);
    }
    @Override public void onTimeout(int startId,int foregroundServiceType) {
        // Do not retry a timed-out foreground service in the background.
        cancelPoll();
        stopSelf();
    }
    @Override public void onDestroy() {
        cancelPoll();
        if(registered) unregisterReceiver(screen);
        active=false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
        Status.publish(getApplicationContext());
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
