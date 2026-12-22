package local.kenny.t3widgets;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowPackageManager;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class ActionsTest {
    private final Application app=RuntimeEnvironment.getApplication();
    @Test public void withoutT3OpensOfficialListing() {
        OpenT3.launch(app,OpenT3.NEW_CHAT);
        assertEquals(OpenT3.STORE,shadowOf(app).getNextStartedActivity().getDataString());
    }
    @Test public void opensExplicitT3Routes() throws Exception {
        String pkg="com.t3tools.t3code";
        ComponentName launcher=new ComponentName(pkg,pkg+".MainActivity");
        ShadowPackageManager pm=shadowOf(app.getPackageManager());
        pm.addActivityIfNotPresent(launcher).exported=true;
        IntentFilter f=new IntentFilter(Intent.ACTION_MAIN);
        f.addCategory(Intent.CATEGORY_LAUNCHER);
        pm.addIntentFilterForActivity(launcher,f);
        assertEquals(pkg,OpenT3.installed(app));
        for(String p:new String[]{OpenT3.NEW_CHAT,OpenT3.LIMITS,Widgets.destination(WidgetTest.sample(),"recent")}) {
            OpenT3.launch(app,p);
            Intent actual=shadowOf(app).getNextStartedActivity();
            assertEquals("t3code://"+p,actual.getDataString());
            assertEquals(pkg,actual.getPackage());
        }
        OpenT3.launch(app,OpenT3.HOME);
        assertEquals(launcher,shadowOf(app).getNextStartedActivity().getComponent());
    }
}
