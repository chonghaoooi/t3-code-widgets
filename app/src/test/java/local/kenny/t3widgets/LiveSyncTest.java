package local.kenny.t3widgets;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.Service;
import android.app.KeyguardManager;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Looper;
import android.os.PowerManager;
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
        DeviceStream current;
        @Override void watchNetwork() {}
        @Override void openStream(DeviceStream transport) { current=transport; sessions++; }
    }
    private final Context c=RuntimeEnvironment.getApplication();
    private int publishes;
    private final Status.Listener listener=s->publishes++;
    private ServiceController<Probe> controller;
    private Probe service;
    private void advance(int seconds) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds));
    }
    @Before public void setup() {
        Status.prefs(c).edit().putString(Mac.PREF,"studio.example.ts.net").apply();
        controller=Robolectric.buildService(Probe.class).create();
        service=controller.get();
        Status.subscribe(listener);
    }
    @After public void tearDown() {
        Status.unsubscribe(listener);
        controller.destroy();
    }
    private int start() { return service.onStartCommand(new Intent(c,LiveSync.class),0,1); }

    private void screen(boolean on,boolean locked) {
        shadowOf(c.getSystemService(PowerManager.class)).setIsInteractive(on);
        shadowOf(c.getSystemService(KeyguardManager.class)).setKeyguardLocked(locked);
        c.sendBroadcast(new Intent(on?Intent.ACTION_SCREEN_ON:Intent.ACTION_SCREEN_OFF));
        shadowOf(Looper.getMainLooper()).idle();
    }
    private void unlock() {
        shadowOf(c.getSystemService(KeyguardManager.class)).setKeyguardLocked(false);
        c.sendBroadcast(new Intent(Intent.ACTION_USER_PRESENT));
        shadowOf(Looper.getMainLooper()).idle();
    }
    @Test public void liveSurvivesDayButSleepsUntilUnlock() throws Exception {
        assertTrue(LiveSync.enabled(c));
        assertEquals(Service.START_STICKY,start());
        start();
        service.receive(WidgetTest.sample().data.toString());
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,service.getForegroundServiceType());
        assertTrue(LiveSync.connected());
        advance(25*60*60);
        assertEquals(1,service.sessions);
        assertFalse(shadowOf(service).isStoppedBySelf());
        assertTrue(LiveSync.connected());
        screen(false,true);
        int before=publishes;
        assertFalse(LiveSync.connected());
        assertFalse(Status.cached(c).offline);
        service.disconnected();
        advance(8*60*60);
        assertEquals(before,publishes);
        assertEquals(1,service.sessions);
        screen(true,true);
        advance(60);
        assertEquals(1,service.sessions);
        unlock();
        unlock();
        assertEquals(2,service.sessions);
        service.receive(WidgetTest.sample().data.toString());
        assertTrue(LiveSync.connected());
        assertEquals(before+1,publishes);
    }
    @Test public void lockedStartupAndRetryWaitForScreen() throws Exception {
        screen(false,true);
        start();
        advance(600);
        assertEquals(0,service.sessions);
        screen(true,false);
        assertEquals(1,service.sessions);
        service.disconnected();
        screen(false,true);
        advance(900);
        assertEquals(1,service.sessions);
        screen(true,false);
        assertEquals(2,service.sessions);
    }
    @Test public void standardRefreshUsesOneJobAndStopsDuringLive() {
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        shadowOf(manager).bindAppWidgetId(1,Widgets.provider(c,Artwork.RECENT));
        shadowOf(manager).bindAppWidgetId(2,Widgets.provider(c,Artwork.INBOX));
        RefreshJob.configure(c);
        RefreshJob.configure(c);
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        assertEquals(1,jobs.getAllPendingJobs().size());
        JobInfo job=jobs.getPendingJob(RefreshJob.ID);
        assertEquals(30*60*1000L,job.getIntervalMillis());
        assertEquals(JobInfo.NETWORK_TYPE_ANY,job.getNetworkType());
        assertTrue(job.isPersisted());
        start();
        assertNull(jobs.getPendingJob(RefreshJob.ID));
    }
    @Test public void noClockOrUpdatesForStaticWidget() throws Exception {
        Status.unsubscribe(listener);
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        shadowOf(manager).bindAppWidgetId(4,Widgets.provider(c,Artwork.WEEK));
        assertTrue(Widgets.hasDataWidgets(c));
        assertFalse(Widgets.needsClock(c));
        start();
        Status s=WidgetTest.sample();
        service.receive(s.data.toString());
        long first=Status.cached(c).synced;
        advance(15);
        service.receive(s.data.toString());
        assertEquals(first,Status.cached(c).synced);
        advance(900);
        assertFalse(shadowOf(service).isStoppedBySelf());
    }
    @Test public void reconnectPreservesCacheAndReappliesHeader() throws Exception {
        start();
        Status s=WidgetTest.sample();
        service.receive(s.data.toString());
        RemoteViews rv=Widgets.render(c,Artwork.OVERVIEW,s,330,140);
        View root=rv.apply(c,new FrameLayout(c));
        assertEquals(View.GONE,root.findViewById(R.id.sync).getVisibility());
        service.disconnected();
        assertTrue(Status.cached(c).offline);
        assertEquals(2,Status.cached(c).count("running"));
        Widgets.render(c,Artwork.OVERVIEW,Status.cached(c),330,140).reapply(c,root);
        assertEquals(View.VISIBLE,root.findViewById(R.id.sync).getVisibility());
        assertEquals("Offline",((android.widget.TextView)root.findViewById(R.id.sync)).getText().toString());
        advance(1);
        assertEquals(1,service.sessions);
        advance(1);
        assertEquals(2,service.sessions);
        service.disconnected();
        advance(4);
        assertEquals(3,service.sessions);
        service.receive(s.data.toString());
        assertFalse(Status.cached(c).offline);
        Widgets.render(c,Artwork.OVERVIEW,Status.cached(c),330,140).reapply(c,root);
        assertEquals(View.GONE,root.findViewById(R.id.sync).getVisibility());
        assertEquals("",((android.widget.TextView)root.findViewById(R.id.sync)).getText().toString());
        advance(50);
        c.sendBroadcast(new Intent(Intent.ACTION_USER_PRESENT));
        advance(1);
        assertEquals(3,service.sessions);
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
    @Test public void usageOnlyRequestsBalanceAndLimitsWithoutAssistantReplies() throws Exception {
        Status.unsubscribe(listener);
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        shadowOf(manager).bindAppWidgetId(45,Widgets.provider(c,Artwork.USAGE));
        start();
        assertTrue(service.current.credits);
        assertTrue(service.current.limits);
        assertFalse(service.current.agent);
        service.receive(WidgetTest.sample().data.toString());
        advance(65);
        assertEquals(1,service.sessions);
        assertFalse(Status.cached(c).data.has("agent"));
        assertTrue(Widgets.needsClock(c));
    }
    @Test public void dashboardSharesOneStreamWithoutRequestingAgentText() throws Exception {
        Status.unsubscribe(listener);
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        shadowOf(manager).bindAppWidgetId(43,Widgets.provider(c,Artwork.DASHBOARD));
        shadowOf(manager).bindAppWidgetId(44,Widgets.provider(c,Artwork.RECENT));
        start();
        assertTrue(service.current.credits);
        assertTrue(service.current.limits);
        assertFalse(service.current.agent);
        assertTrue(Widgets.needsClock(c));
        service.receive(WidgetTest.sample().data.toString());
        advance(120);
        assertEquals(1,service.sessions);
        assertFalse(Status.cached(c).data.has("agent"));
        screen(false,true);
        advance(300);
        assertEquals(1,service.sessions);
        screen(true,true);
        assertEquals(1,service.sessions);
        unlock();
        assertEquals(2,service.sessions);
        assertTrue(service.current.limits);
    }
    @Test public void privateFeedOnlyWhilePinnedAndNoTimelineInPreferences() throws Exception {
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        start();
        assertTrue(service.current.credits);
        assertFalse(service.current.agent);
        Status s=WidgetTest.sample();
        service.receive(s.data.toString());
        assertFalse(Status.cached(c).data.has("agent"));
        shadowOf(manager).bindAppWidgetId(34,Widgets.provider(c,Artwork.AGENT));
        LiveSync.consumersChanged();
        assertTrue(service.current.agent);
        assertEquals(2,service.sessions);
        service.receive(s.data.toString());
        assertEquals("thread:1",Status.cached(c).data.getJSONObject("agent").getString("id"));
        String disk=Status.prefs(c).getString("json","");
        assertFalse(disk.contains("account picker"));
        assertFalse(Status.parse(disk).has("agent"));
        Status.unsubscribe(listener);
        LiveSync.consumersChanged();
        advance(31);
        assertTrue(service.current.agent);
        assertFalse(service.current.credits);
        assertFalse(service.current.limits);
        assertFalse(Widgets.needsClock(c));
        shadowOf(manager).bindAppWidgetId(35,Widgets.provider(c,Artwork.CREDITS));
        LiveSync.consumersChanged();
        assertTrue(service.current.credits);
        assertFalse(service.current.limits);
        assertTrue(service.current.agent);
        screen(false,true);
        assertFalse(LiveSync.connected());
        unlock();
        assertTrue(service.current.credits);
        assertFalse(service.current.limits);
        assertTrue(service.current.agent);
    }
}
