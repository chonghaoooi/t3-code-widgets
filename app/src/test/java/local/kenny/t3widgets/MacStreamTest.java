package local.kenny.t3widgets;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.content.Intent;
import android.content.Context;
import android.net.ConnectivityManager;
import android.os.Looper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

/** Opt-in end-to-end test against your own Mac. No snapshot data is logged. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@LooperMode(LooperMode.Mode.PAUSED)
public class MacStreamTest {
    private void waitForLive() throws Exception {
        long end=System.currentTimeMillis()+12000;
        while(!LiveSync.connected() && System.currentTimeMillis()<end) {
            Thread.sleep(100);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue("Expected authenticated Mac events",LiveSync.connected());
    }
    @Test public void connectsOverTailscale() throws Exception {
        org.junit.Assume.assumeTrue("1".equals(System.getenv("T3_TEST_DEVICE")));
        String host=Mac.address(System.getenv("T3_WIDGET_HOST"));
        assertNotNull("Expected a Tailscale machine name",host);
        Context c=org.robolectric.RuntimeEnvironment.getApplication();
        Intent link=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("t3widgets://connect/"+host));
        ConnectMac screen=Robolectric.buildActivity(ConnectMac.class,link).setup().get();
        assertNull(Mac.host(c));
        screen.findViewById(R.id.connectButton).performClick();
        long until=System.currentTimeMillis()+12000;
        while(!screen.isFinishing() && System.currentTimeMillis()<until) {
            Thread.sleep(100);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue("Expected verified Mac connection",host.equals(Mac.host(c)));
        assertNotNull(Status.cached(c).data);
        assertEquals(Gallery.class.getName(),shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
        Status.Listener visible=s->{};
        Status.subscribe(visible);
        ServiceController<LiveSync> controller=Robolectric.buildService(LiveSync.class).create();
        LiveSync service=controller.get();
        try {
            org.robolectric.shadows.ShadowConnectivityManager network=
                    shadowOf(service.getSystemService(ConnectivityManager.class));
            int baseline=network.getNetworkCallbacks().size();
            shadowOf(android.appwidget.AppWidgetManager.getInstance(service.getApplicationContext()))
                    .bindAppWidgetId(111,Widgets.provider(service,Artwork.AGENT));
            service.onStartCommand(new Intent(service,LiveSync.class),0,1);
            waitForLive();
            assertEquals(baseline+1,network.getNetworkCallbacks().size());
            service.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(LiveSync.connected());
            assertEquals(baseline,network.getNetworkCallbacks().size());
            service.sendBroadcast(new Intent(Intent.ACTION_USER_PRESENT));
            shadowOf(Looper.getMainLooper()).idle();
            waitForLive();
            assertEquals(baseline+1,network.getNetworkCallbacks().size());
            Status s=Status.cached(service);
            assertFalse(s.offline);
            assertTrue(s.data.has("agent"));
            assertFalse(Status.parse(Status.prefs(service).getString("json","")).has("agent"));
            assertNotNull(s.data.optJSONObject("codexCredits"));
            assertNotNull(s.data.optJSONObject("limits"));
            assertNotNull(s.data.getJSONArray("models"));
            assertEquals(7,s.days().length);
            assertNotNull(s.data.getJSONArray("finished"));
            assertEquals(Math.min(s.count("finished"),5),s.data.getJSONArray("finished").length());
            assertEquals(Math.min(s.count("recentThreads"),8),s.data.getJSONArray("recentThreads").length());
            assertEquals(Math.min(s.count("recent"),3),s.data.getJSONArray("recent").length());
        } finally {
            Status.unsubscribe(visible);
            controller.destroy();
        }
    }
}
