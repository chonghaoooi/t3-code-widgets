package local.kenny.t3widgets;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.content.Intent;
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
    @Test public void connectsOverTailscale() throws Exception {
        org.junit.Assume.assumeTrue("1".equals(System.getenv("T3_TEST_DEVICE")));
        Status.Listener visible=s->{};
        Status.subscribe(visible);
        ServiceController<LiveSync> controller=Robolectric.buildService(LiveSync.class).create();
        LiveSync service=controller.get();
        try {
            service.onStartCommand(new Intent(service,LiveSync.class),0,1);
            long end=System.currentTimeMillis()+12000;
            while(!LiveSync.connected() && System.currentTimeMillis()<end) {
                Thread.sleep(100);
                shadowOf(Looper.getMainLooper()).idle();
            }
            assertTrue("Expected authenticated Mac events",LiveSync.connected());
            Status s=Status.cached(service);
            assertFalse(s.offline);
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
