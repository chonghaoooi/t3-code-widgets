package local.kenny.t3widgets;

import static org.junit.Assert.*;
import static local.kenny.t3widgets.Artwork.*;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.File;
import java.io.FileOutputStream;
import java.time.Instant;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="en-rUS-w390dp-h844dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WidgetTest {
    final Context c=RuntimeEnvironment.getApplication();
    static Status sample() throws Exception {
        JSONObject s=new JSONObject().put("version",1).put("environment","mac")
                .put("weekday",1).put("week",new JSONArray("[4,8,3,11,7,4,9]"));
        JSONObject counts=new JSONObject();
        for(String group:new String[]{"running","inbox","recent"}){
            JSONArray items=new JSONArray();
            int count=group.equals("running")?2:group.equals("inbox")?1:3;
            counts.put(group,count);
            String[] titles={"Polish the settings page","Add CSV export","Update docs for v2"};
            for(int i=0;i<count;i++){
                items.put(new JSONObject().put("id",group+":"+i).put("project",i==0?"Studio":"Workspace")
                        .put("state",group.equals("inbox")?"Approval":group.equals("running")?"Running":"Completed")
                        .put("title",group.equals("inbox")?"Review the release build":titles[i])
                        .put("changed",Instant.now().minusSeconds(180+i*540).toString()));
            }
            s.put(group,items);
        }
        s.put("counts",counts);
        return new Status(Status.parse(s.toString()),System.currentTimeMillis(),false);
    }
    View draw(int k,Status s,int w,int h,String suffix) throws Exception {
        View v=Widgets.render(c,k,s,w,h).apply(c,new FrameLayout(c));
        int px=Math.round(c.getResources().getDisplayMetrics().density);
        v.measure(View.MeasureSpec.makeMeasureSpec(w*px,View.MeasureSpec.EXACTLY),
                  View.MeasureSpec.makeMeasureSpec(h*px,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w*px,h*px);
        Bitmap b=Bitmap.createBitmap(w*px,h*px,Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir=new File(System.getProperty("outDir")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,k+suffix+".png"))) {
            assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
        }
        assertTrue(v.hasOnClickListeners());
        return v;
    }
    @Test public void renderAllSizes() throws Exception {
        Status s=sample();
        for(int k=0;k<8;k++) {
            boolean list=k>=RUNNING && k<=RECENT;
            draw(k,s,k==NEW?76:k==RESUME?158:330,k==NEW?76:list?196:140,"");
            draw(k,s,k==NEW?44:k==RESUME?102:216,k==NEW?44:list?132:100,"-small");
            draw(k,new Status(null,0,true),k==NEW?76:k==RESUME?158:330,k==NEW?76:list?196:140,"-offline");
        }
        View v=draw(RECENT,s,330,192,"-check");
        assertEquals(5,((ViewGroup)v.findViewById(R.id.body)).getChildCount());
        assertEquals("Polish the settings page",((TextView)v.findViewById(R.id.title)).getText().toString());
        assertTrue(v.findViewById(R.id.row).hasOnClickListeners());
        assertTrue(v.findViewById(R.id.refresh).hasOnClickListeners());
        assertEquals("threads/mac/recent%3A0",Widgets.destination(s,"recent"));
        assertEquals("t3widget://open/settings/usage?tab=limits",
                org.robolectric.Shadows.shadowOf(OpenT3.action(c,OpenT3.LIMITS)).getSavedIntent().getDataString());
    }
    @Test public void emptyLists() throws Exception {
        Status s=sample();
        s.data.put("inbox",new JSONArray()); s.data.getJSONObject("counts").put("inbox",0);
        View v=draw(INBOX,s,330,196,"-empty");
        assertEquals("All caught up",((TextView)v.findViewById(R.id.emptyTitle)).getText().toString());
        assertEquals(OpenT3.HOME,Widgets.destination(s,"inbox"));
    }
    @Test(expected=org.json.JSONException.class) public void rejectIncompleteSnapshot() throws Exception {
        JSONObject s=sample().data;
        s.remove("recent");
        Status.parse(s.toString());
    }
}
