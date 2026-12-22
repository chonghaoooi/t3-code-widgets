package local.kenny.t3widgets;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
        int sessions;
        @Override void watchNetwork() {}
        @Override void openStream(DeviceStream transport) { sessions++; }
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
    }
    @After public void tearDown() {
        Status.unsubscribe(listener);
        controller.destroy();
    }
    private int start() { return service.onStartCommand(new Intent(c,LiveSync.class),0,1); }

    @Test public void connectionSurvivesSimulatedDayAndScreenLock() throws Exception {
        assertTrue(LiveSync.enabled(c));
        assertEquals(Service.START_STICKY,start());
        start();
        service.receive(WidgetTest.sample().data.toString());
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,service.getForegroundServiceType());
        assertTrue(LiveSync.connected());
        c.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        for(int i=0;i<25*60*3;i++) {
            advance(20);
            service.receive(null);
        }
        assertEquals(1,service.sessions);
        assertFalse(shadowOf(service).isStoppedBySelf());
        assertTrue(LiveSync.connected());
    }
    @Test public void reconnectPreservesCacheAndReappliesHeader() throws Exception {
        start();
        Status s=WidgetTest.sample();
        service.receive(s.data.toString());
        RemoteViews rv=Widgets.render(c,Artwork.OVERVIEW,s,330,140);
        View root=rv.apply(c,new FrameLayout(c));
        assertEquals(View.VISIBLE,root.findViewById(R.id.indicator).getVisibility());
        service.disconnected();
        assertTrue(Status.cached(c).offline);
        assertEquals(2,Status.cached(c).count("running"));
        Widgets.render(c,Artwork.OVERVIEW,Status.cached(c),330,140).reapply(c,root);
        assertEquals(View.GONE,root.findViewById(R.id.indicator).getVisibility());
        advance(1);
        assertEquals(1,service.sessions);
        advance(1);
        assertEquals(2,service.sessions);
        service.disconnected();
        advance(4);
        assertEquals(3,service.sessions);
        service.receive(s.data.toString());
        assertFalse(Status.cached(c).offline);
        advance(50);
        c.sendBroadcast(new Intent(Intent.ACTION_USER_PRESENT));
        advance(1);
        assertTrue(service.sessions>=4);
    }
    @Test public void noConsumerStopsService() {
        Status.unsubscribe(listener);
        start();
        advance(30);
        assertTrue(shadowOf(service).isStoppedBySelf());
    }
    @Test public void disabledStaysOffAfterRestart() {
        LiveSync.setEnabled(c,false);
        assertEquals(Service.START_NOT_STICKY,start());
        assertEquals(0,service.sessions);
    }
    @Test public void readsOnlyCompleteBoundedEvents() throws Exception {
        String sample="data: "+WidgetTest.sample().data+"\n\n: alive\n\n";
        ByteArrayInputStream in=new ByteArrayInputStream(sample.getBytes(StandardCharsets.UTF_8));
        assertEquals(1,Status.parse(DeviceStream.readEvent(in)).getInt("version"));
        assertNull(DeviceStream.readEvent(in));
        assertThrows(IOException.class,()->DeviceStream.readEvent(in));
        assertThrows(IOException.class,()->DeviceStream.readEvent(new ByteArrayInputStream(new byte[65538])));
    }
}
