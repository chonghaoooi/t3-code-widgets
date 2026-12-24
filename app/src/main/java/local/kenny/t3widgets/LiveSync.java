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
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/** Shares one Mac connection while the phone is interactive and unlocked. */
public class LiveSync extends Service implements DeviceStream.Listener {
    private static final String CHANNEL="widget_updates";
    private static final String STOP="local.kenny.t3widgets.PAUSE";
    private static final int NOTICE=10;
    private static LiveSync instance;
    private boolean connected, awake;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable retry=this::connect;
    private final Runnable tick=this::updateAges;
    private final Runnable check=this::checkConsumers;
    private long delay=2000;
    private DeviceStream stream;
    private boolean registered;
    private ConnectivityManager.NetworkCallback routes;
    private ConnectivityManager connectivity;

    static boolean active() { return instance!=null; }
    static boolean connected() { return active() && instance.connected; }
    static boolean enabled(Context c) { return Status.prefs(c).getBoolean("live",true); }
    static void setEnabled(Context c,boolean on) {
        Status.prefs(c).edit().putBoolean("live",on).apply();
        if(!on) c.stopService(new Intent(c,LiveSync.class));
    }
    static boolean startIfEnabled(Context c) {
        if(Mac.host(c)==null || !enabled(c)) return false;
        if(active()) return true;
        try { return c.startForegroundService(new Intent(c,LiveSync.class))!=null; }
        catch(IllegalStateException | SecurityException ex) { return false; }
    }
    public static final class Restore extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent i) {
            if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) &&
                    !Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) return;
            if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction()))
                c.getSystemService(NotificationManager.class).cancel(ReleaseAlerts.NOTICE);
            ReleaseJob.configure(c);
            // Old versions only knew a compile-time host. Clear stale launcher data on upgrade.
            if(Mac.host(c)==null) { Status.changeMac(c,null,null); return; }
            if(Widgets.hasDataWidgets(c) && !startIfEnabled(c)) RefreshJob.configure(c);
        }
    }

    static PendingIntent gallery(Context c) {
        Intent i=new Intent(c,Gallery.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c,0,i,PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification notification() {
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Widget updates",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
        PendingIntent pause=PendingIntent.getService(this,0,
                new Intent(this,LiveSync.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.t3)
                .setContentTitle("T3 Widgets").setContentText("Updates while your phone is unlocked")
                .setContentIntent(gallery(this)).setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder(null,"Turn off",pause).build()).build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent!=null && STOP.equals(intent.getAction())) setEnabled(this,false);
        if(Mac.host(this)==null || !enabled(this)) { stopSelf(); return START_NOT_STICKY; }
        if(active()) return START_STICKY;
        try {
            if(Build.VERSION.SDK_INT>=29)
                startForeground(NOTICE,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            else startForeground(NOTICE,notification());
        } catch(IllegalStateException | SecurityException ex) {
            stopSelf();
            return START_NOT_STICKY;
        }
        instance=this;
        Widgets.resetSession();
        RefreshJob.configure(this);
        IntentFilter filter=new IntentFilter(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        if(Build.VERSION.SDK_INT>=33) registerReceiver(display,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(display,filter);
        registered=true;
        consumersChanged();
        if(unlocked(this)) resumeUpdates();
        return START_STICKY;
    }

    static boolean unlocked(Context c) {
        return c.getSystemService(PowerManager.class).isInteractive()
                && !c.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    private final BroadcastReceiver display=new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent i) {
            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())) pauseUpdates();
            else if(unlocked(c)) resumeUpdates();
        }
    };
    static void macChanged() {
        LiveSync service=instance;
        if(service==null) return;
        service.pauseUpdates();
        if(Mac.host(service)==null) service.stopSelf();
        else if(unlocked(service)) service.resumeUpdates();
    }
    private void resumeUpdates() {
        if(awake || instance!=this || !enabled(this) || Mac.host(this)==null) return;
        awake=true;
        delay=2000;
        watchNetwork();
        connect();
    }
    private void pauseUpdates() {
        awake=false;
        closeStream();
        if(routes!=null) {
            connectivity.unregisterNetworkCallback(routes);
            routes=null;
        }
    }

    // Watch Android's chosen route without asking it to keep a radio active.
    void watchNetwork() {
        connectivity=getSystemService(ConnectivityManager.class);
        routes=new ConnectivityManager.NetworkCallback(){
            private Network current;
            @Override public void onAvailable(Network network) {
                if(this!=routes || !awake) return;
                if(current!=null && !network.equals(current)) closeStream();
                current=network;
                if(stream==null) {
                    delay=2000;
                    main.removeCallbacks(retry);
                    connect();
                }
            }
            @Override public void onLost(Network network) {
                if(this!=routes || !awake || !network.equals(current)) return;
                current=null;
                closeStream();
                Status.disconnected(LiveSync.this);
                // Android will call onAvailable when there is a route again.
            }
        };
        try { connectivity.registerDefaultNetworkCallback(routes,main); }
        catch(SecurityException | IllegalArgumentException | IllegalStateException ignored) {
            routes=null; // Fall back to stream errors and bounded retries.
        }
    }
    // Called when the gallery closes or the last widget of a type goes away.
    // Leave enough time for a launcher to finish pinning a new widget.
    static void consumersChanged() {
        if(!active()) return;
        // Subscribe immediately when the gallery opens or a new data source is pinned.
        // Defer dropping it to avoid a reconnect while the launcher pins it.
        DeviceStream current=instance.stream;
        if(current!=null && ((!current.credits && Widgets.wantsCredits(instance))
                || (!current.limits && Widgets.wantsLimits(instance))
                || current.agent!=Widgets.wantsAgent(instance))) {
            instance.closeStream();
            instance.connect();
        }
        instance.main.removeCallbacks(instance.check);
        instance.main.postDelayed(instance.check,30000);
        if(connected()) instance.scheduleClock();
    }
    private void checkConsumers() {
        if(!enabled(this) || (!Status.galleryVisible() && !Widgets.hasDataWidgets(this))) stopSelf();
        else if(stream!=null && ((stream.credits && !Widgets.wantsCredits(this))
                || (stream.limits && !Widgets.wantsLimits(this)))) {
            closeStream();
            connect();
        }
    }
    private void updateAges() {
        if(!awake || !connected) return;
        Status.publish(this);
        scheduleClock();
    }
    private void scheduleClock() {
        main.removeCallbacks(tick);
        if(Widgets.needsClock(this)) main.postDelayed(tick,60000);
    }
    private void closeStream() {
        main.removeCallbacks(retry);
        main.removeCallbacks(tick);
        if(stream!=null) stream.close();
        stream=null;
        connected=false;
    }
    void openStream(DeviceStream transport) { transport.open(); }
    private void connect() {
        if(!awake || !enabled(this) || stream!=null) return;
        if(routes!=null && connectivity.getActiveNetwork()==null) {
            Status.disconnected(this);
            return;
        }
        stream=new DeviceStream(this,Mac.host(this),Widgets.wantsCredits(this),Widgets.wantsAgent(this),Widgets.wantsLimits(this));
        openStream(stream);
    }
    @Override public void receive(String data) {
        if(!awake || stream==null || !enabled(this) || data==null) return;
        delay=2000;
        connected=true;
        Status.accept(this,data);
        scheduleClock();
    }
    @Override public void disconnected() {
        if(!awake || stream==null) return;
        closeStream();
        Status.disconnected(this);
        main.postDelayed(retry,delay);
        delay=Math.min(300000,delay*2);
    }
    @Override public void onDestroy() {
        if(instance==this) instance=null;
        pauseUpdates();
        main.removeCallbacksAndMessages(null);
        if(registered) unregisterReceiver(display);
        stopForeground(STOP_FOREGROUND_REMOVE);
        RefreshJob.configure(this);
        Status.publish(getApplicationContext());
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
