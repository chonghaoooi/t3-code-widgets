package local.kenny.t3widgets;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Looper;
import android.os.PowerManager;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.RemoteViews;
import java.time.Duration;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@LooperMode(LooperMode.Mode.PAUSED)
public class LiveSyncTest {
    public static class Probe extends LiveSync {
        int requests;
        @Override void requestStatus() { requests++; }
    }
    private final Context c=RuntimeEnvironment.getApplication();
    private final Status.Listener listener=s->{};
    private ServiceController<Probe> controller;
    private Probe service;
    private void advance(int seconds) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds));
    }
    @Before public void setup() {
        controller=Robolectric.buildService(Probe.class).create();
        service=controller.get();
        Status.subscribe(listener);
        shadowOf(c.getSystemService(PowerManager.class)).setIsInteractive(true);
        shadowOf(c.getSystemService(KeyguardManager.class)).setKeyguardLocked(false);
    }
    @After public void tearDown() {
        Status.unsubscribe(listener);
        if(controller!=null) controller.destroy();
    }
    private void start() {
        service.onStartCommand(new Intent(c,LiveSync.class),0,1);
    }
    @Test public void tenSecondCadenceAndScreenLock() {
        assertTrue(LiveSync.enabled(c));
        start();
        start();
        assertTrue(LiveSync.active());
        assertFalse(shadowOf(service).isForegroundStopped());
        assertEquals(1,service.requests);
        advance(9);
        assertEquals(1,service.requests);
        advance(1);
        assertEquals(2,service.requests);
        advance(20);
        assertEquals(4,service.requests);
        shadowOf(c.getSystemService(PowerManager.class)).setIsInteractive(false);
        c.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        advance(35);
        assertEquals(4,service.requests);
        shadowOf(c.getSystemService(KeyguardManager.class)).setKeyguardLocked(true);
        shadowOf(c.getSystemService(PowerManager.class)).setIsInteractive(true);
        c.sendBroadcast(new Intent(Intent.ACTION_SCREEN_ON));
        advance(20);
        assertEquals(4,service.requests);
        shadowOf(c.getSystemService(KeyguardManager.class)).setKeyguardLocked(false);
        c.sendBroadcast(new Intent(Intent.ACTION_USER_PRESENT));
        advance(0);
        assertEquals(5,service.requests);
        advance(10);
        assertEquals(6,service.requests);
        LiveSync.setEnabled(c,false);
        advance(20);
        assertEquals(6,service.requests);
    }
    @Test public void timeoutAndHeaderReset() throws Exception {
        start();
        Status s=WidgetTest.sample();
        RemoteViews rv=Widgets.render(c,Artwork.OVERVIEW,s,330,140);
        View root=rv.apply(c,new FrameLayout(c));
        assertEquals(View.VISIBLE,root.findViewById(R.id.indicator).getVisibility());
        assertEquals(8,((TextView)root.findViewById(R.id.sync)).getText().length());
        service.onTimeout(1,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        assertTrue(shadowOf(service).isStoppedBySelf());
        advance(30);
        assertEquals(1,service.requests);
        controller.destroy();
        controller=null;
        assertFalse(LiveSync.active());
        Widgets.render(c,Artwork.OVERVIEW,s,330,140).reapply(c,root);
        assertEquals(View.GONE,root.findViewById(R.id.indicator).getVisibility());
        assertEquals(5,((TextView)root.findViewById(R.id.sync)).getText().length());
    }
    @Test public void noConsumerStopsService() {
        Status.unsubscribe(listener);
        start();
        advance(30);
        assertTrue(shadowOf(service).isStoppedBySelf());
        assertEquals(0,service.requests);
    }
}
