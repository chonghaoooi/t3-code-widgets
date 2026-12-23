package local.kenny.t3widgets;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.AlertDialog;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import java.io.File;
import java.io.FileOutputStream;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="en-rUS-w390dp-h844dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ConnectionTest {
    private static final String HOST="studio.example.ts.net";
    private final Context c=RuntimeEnvironment.getApplication();

    @Test public void acceptsOnlyTailscaleNamesAndFixedRoutes() {
        for(String value:new String[]{HOST," Studio.Example.ts.net. ","https://"+HOST+":9453/connect",
                "https://"+HOST+":9453/", "https://"+HOST+":9453/T3-Widgets.apk"})
            assertEquals(HOST,Mac.address(value));
        assertEquals(HOST,Mac.link("t3widgets://connect/"+HOST));
        assertEquals("https://"+HOST+":9453/v1/status",Mac.endpoint(HOST));
        for(String value:new String[]{null,"","mac","https://127.0.0.1:9453","other.example.com",
                "https://me@"+HOST,"https://"+HOST+":9443","http://"+HOST,HOST+"/v1/status",
                HOST+"?a=b",HOST+"#abc",HOST+".example.org",HOST+"/connect/extra",
                "invalid..ts.net","-dash.foo.ts.net","space abc.foo.ts.net","mac.foo-.ts.net",
                "https://host/"+HOST,"local/../"+HOST,"evil\n"+HOST}) {
            assertNull(Mac.address(value));
            assertNull(Mac.link("t3widgets://connect/"+value));
        }
        assertNull(Mac.link("t3widgets://another/"+HOST));
        assertThrows(IllegalArgumentException.class,()->Mac.endpoint("https://"+HOST));
    }

    @Test public void noHostNoBackgroundWorkEvenWithPinnedWidget() throws Exception {
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        shadowOf(manager).bindAppWidgetId(57,Widgets.provider(c,Artwork.AGENT));
        Status.prefs(c).edit().putString("json",WidgetTest.sample().data.toString()).apply();
        assertNull(Status.cached(c).data);
        assertFalse(LiveSync.startIfEnabled(c));
        RefreshJob.configure(c);
        assertNull(c.getSystemService(JobScheduler.class).getPendingJob(RefreshJob.ID));
        final boolean[] done={false};
        Status.refresh(c,()->done[0]=true);
        assertTrue(done[0]);
        Gallery gallery=Robolectric.buildActivity(Gallery.class).create().get();
        assertTrue(gallery.isFinishing());
        assertEquals(ConnectMac.class.getName(),shadowOf(gallery).getNextStartedActivity().getComponent().getClassName());
    }

    @Test public void incomingLinkOnlyPrefillsAndInvalidAddressKeepsPreviousMac() throws Exception {
        Status.changeMac(c,"other.example.ts.net",WidgetTest.sample().data.toString());
        Intent link=new Intent(Intent.ACTION_VIEW,Uri.parse("t3widgets://connect/"+HOST));
        ConnectMac a=Robolectric.buildActivity(ConnectMac.class,link).setup().get();
        EditText field=a.findViewById(R.id.macAddress);
        assertEquals(HOST,field.getText().toString());
        assertEquals("other.example.ts.net",Mac.host(c));
        field.setText("bad-address");
        a.findViewById(R.id.connectButton).performClick();
        assertEquals(c.getString(R.string.invalid_mac),((TextView)a.findViewById(R.id.connectMessage)).getText().toString());
        assertEquals("other.example.ts.net",Mac.host(c));
        assertNotNull(Status.cached(c).data);
        assertFalse(LiveSync.active());
    }

    @Test public void changeAndForgetClearPreviousThreadsAndStopJobs() throws Exception {
        AppWidgetManager m=AppWidgetManager.getInstance(c);
        shadowOf(m).bindAppWidgetId(7,Widgets.provider(c,Artwork.AGENT));
        LiveSync.setEnabled(c,false);
        Status.changeMac(c,HOST,WidgetTest.sample().data.toString());
        assertTrue(Status.cached(c).data.has("agent"));
        assertNotNull(c.getSystemService(JobScheduler.class).getPendingJob(RefreshJob.ID));
        Status other=WidgetTest.sample();
        other.data.remove("agent");
        other.data.put("environment","other");
        Status.changeMac(c,"second.example.ts.net",other.data.toString());
        assertFalse(Status.cached(c).data.has("agent"));
        assertEquals("other",Status.cached(c).data.getString("environment"));
        assertFalse(LiveSync.enabled(c));
        ConnectMac a=Robolectric.buildActivity(ConnectMac.class).setup().get();
        a.findViewById(R.id.forgetMac).performClick();
        assertNotNull(Mac.host(c));
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertNull(Mac.host(c));
        assertNull(Status.cached(c).data);
        assertFalse(Status.prefs(c).contains("json"));
        assertNull(c.getSystemService(JobScheduler.class).getPendingJob(RefreshJob.ID));
        assertFalse(LiveSync.enabled(c));
    }

    @Test public void rendersConnectionScreen() throws Exception {
        ConnectMac a=Robolectric.buildActivity(ConnectMac.class).create().get();
        View v=a.findViewById(android.R.id.content);
        v.measure(View.MeasureSpec.makeMeasureSpec(1170,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2532,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1170,2532);
        Bitmap image=Bitmap.createBitmap(1170,2532,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(image);
        canvas.drawColor(0xFF0A0A0A);
        v.draw(canvas);
        File dir=new File(System.getProperty("outDir"));dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,"connect.png"))){
            assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
        }
        assertTrue(a.findViewById(R.id.connectButton).isEnabled());
        assertEquals(View.GONE,a.findViewById(R.id.forgetMac).getVisibility());
        assertNull(Mac.host(c));
    }
}
