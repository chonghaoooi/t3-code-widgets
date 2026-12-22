package local.kenny.t3widgets;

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
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

/** Maintains a single connection to the physical Mac for all pinned widgets. */
public class LiveSync extends Service implements DeviceStream.Listener {
    private static final String CHANNEL="widget_updates";
    private static final String STOP="local.kenny.t3widgets.PAUSE";
    private static final int NOTICE=10;
    private static boolean active, connected;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable retry=this::connect;
    private final Runnable check=this::checkSession;
    private long lastPacket, lastDraw, delay=2000;
    private DeviceStream stream;
    private boolean registered, requested, watching;
    private ConnectivityManager connectivity;

    static boolean active() { return active; }
    static boolean connected() { return active && connected; }
    static boolean enabled(Context c) { return Status.prefs(c).getBoolean("live",true); }
    static void setEnabled(Context c,boolean on) {
        Status.prefs(c).edit().putBoolean("live",on).apply();
        if(!on) c.stopService(new Intent(c,LiveSync.class));
    }
    static boolean startIfEnabled(Context c) {
        if(!enabled(c)) return false;
        if(active) return true;
        try { return c.startForegroundService(new Intent(c,LiveSync.class))!=null; }
        catch(IllegalStateException | SecurityException ex) { return false; }
    }
    public static final class Restore extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent i) {
            if((Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) ||
                    Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) && Widgets.hasDataWidgets(c))
                startIfEnabled(c);
        }
    }

    static PendingIntent gallery(Context c) {
        Intent i=new Intent(c,Gallery.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c,0,i,PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification notification() {
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Live widgets",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
        PendingIntent pause=PendingIntent.getService(this,0,
                new Intent(this,LiveSync.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.t3)
                .setContentTitle("T3 Widgets").setContentText("Monitoring your Mac over Tailscale")
                .setContentIntent(gallery(this)).setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder(null,"Turn off",pause).build()).build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent!=null && STOP.equals(intent.getAction())) setEnabled(this,false);
        if(!enabled(this)) { stopSelf(); return START_NOT_STICKY; }
        if(active) return START_STICKY;
        try {
            if(Build.VERSION.SDK_INT>=29)
                startForeground(NOTICE,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            else startForeground(NOTICE,notification());
        } catch(IllegalStateException | SecurityException ex) {
            stopSelf();
            return START_NOT_STICKY;
        }
        active=true;
        IntentFilter filter=new IntentFilter(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        if(Build.VERSION.SDK_INT>=33) registerReceiver(wake,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(wake,filter);
        registered=true;
        watchNetwork();
        connect();
        main.postDelayed(check,30000);
        return START_STICKY;
    }

    // Request an Internet bearer for the Mac session. This request is never
    // used to bind sockets. HTTPS must follow the user's normal Tailscale route.
    private final ConnectivityManager.NetworkCallback bearer=new ConnectivityManager.NetworkCallback(){};
    private final ConnectivityManager.NetworkCallback routes=new ConnectivityManager.NetworkCallback(){
        private Network previous;
        @Override public void onAvailable(Network network) {
            if(previous!=null && !previous.equals(network)) restart();
            previous=network;
        }
        @Override public void onLost(Network network) {
            if(network.equals(previous)) restart();
        }
    };
    void watchNetwork() {
        connectivity=getSystemService(ConnectivityManager.class);
        try {
            connectivity.registerDefaultNetworkCallback(routes,main);
            watching=true;
            NetworkRequest request=new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build();
            connectivity.requestNetwork(request,bearer,main);
            requested=true;
        } catch(SecurityException | IllegalArgumentException | IllegalStateException ignored) {
            // Default routing and stream-level reconnects are still available.
        }
    }
    private final BroadcastReceiver wake=new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent i) {
            if(!active) return;
            if(!connected || SystemClock.elapsedRealtime()-lastPacket>35000) restart();
            else Status.publish(c);
        }
    };
    private void checkSession() {
        if(!active) return;
        if(!enabled(this) || (!Status.galleryVisible() && !Widgets.hasDataWidgets(this))) {
            stopSelf();
            return;
        }
        long now=SystemClock.elapsedRealtime();
        if(stream!=null && now-lastPacket>45000) restart();
        else if(connected && now-lastDraw>=55000) { Status.publish(this); lastDraw=now; }
        main.postDelayed(check,30000);
    }
    private void restart() {
        if(!active) return;
        closeStream();
        main.removeCallbacks(retry);
        main.postDelayed(retry,400);
    }
    private void closeStream() {
        if(stream!=null) stream.close();
        stream=null;
        connected=false;
    }
    void openStream(DeviceStream transport) { transport.open(); }
    private void connect() {
        if(!active || !enabled(this) || stream!=null) return;
        lastPacket=SystemClock.elapsedRealtime();
        stream=new DeviceStream(this);
        openStream(stream);
    }
    @Override public void receive(String data) {
        if(!active || stream==null || !enabled(this)) return;
        lastPacket=SystemClock.elapsedRealtime();
        if(data==null) return;
        delay=2000;
        connected=true;
        lastDraw=lastPacket;
        Status.accept(this,data);
    }
    @Override public void disconnected() {
        if(!active) return;
        closeStream();
        Status.disconnected(this);
        main.removeCallbacks(retry);
        main.postDelayed(retry,delay);
        delay=Math.min(60000,delay*2);
    }
    @Override public void onDestroy() {
        active=false;
        closeStream();
        main.removeCallbacksAndMessages(null);
        if(registered) unregisterReceiver(wake);
        if(requested) connectivity.unregisterNetworkCallback(bearer);
        if(watching) connectivity.unregisterNetworkCallback(routes);
        stopForeground(STOP_FOREGROUND_REMOVE);
        Status.publish(getApplicationContext());
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
