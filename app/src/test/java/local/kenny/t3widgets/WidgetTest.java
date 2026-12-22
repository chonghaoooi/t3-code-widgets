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
                .put("failedToday",1).put("previous",35).put("medianSeconds",137)
                .put("models",new JSONArray("[{model:'gpt-6.3-astra',runs:25},{model:'claude-opus-5-5',runs:15},{model:'gpt-6.2-sol',runs:6}]"))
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
                        .put("model",i==0?"gpt-6.3-astra":"claude-opus-5-5")
                        .put("tools",i==0?7:15)
                        .put("phase",group.equals("running") && i==1?"Editing":"")
                        .put("started",Instant.now().minusSeconds(180+i*540).toString())
                        .put("waiting",group.equals("inbox")?Instant.now().minusSeconds(240).toString():null)
                        .put("changed",Instant.now().minusSeconds(180+i*540).toString()));
            }
            s.put(group,items);
        }
        JSONArray finished=new JSONArray();
        String[] done={"Fix sign-in on mobile","Update the dashboard","Export weekly report","Clean up navigation","Add search shortcuts"};
        int[] minutes={3,18,120,185,300};
        for(int i=0;i<done.length;i++) finished.put(new JSONObject().put("id","done:"+i)
                .put("title",done[i]).put("ended",Instant.now().minusSeconds(60L*minutes[i]).toString()));
        s.put("finished",finished);
        counts.put("finished",done.length);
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
        org.robolectric.android.controller.ServiceController<LiveSyncTest.Probe> controller=
                org.robolectric.Robolectric.buildService(LiveSyncTest.Probe.class).create();
        controller.get().onStartCommand(new android.content.Intent(c,LiveSync.class),0,1);
        controller.get().receive(s.data.toString());
        try {
            renderPreviews(s);
        } finally { controller.destroy(); }
        View v=draw(RECENT,s,330,192,"-check");
        assertEquals(5,((ViewGroup)v.findViewById(R.id.body)).getChildCount());
        assertEquals("Polish the settings page",((TextView)v.findViewById(R.id.title)).getText().toString());
        assertTrue(v.findViewById(R.id.row).hasOnClickListeners());
        assertTrue(v.findViewById(R.id.refresh).hasOnClickListeners());
        assertEquals("threads/mac/recent%3A0",Widgets.destination(s,"recent"));
        assertEquals("t3widget://open/settings/usage?tab=limits",
                org.robolectric.Shadows.shadowOf(OpenT3.action(c,OpenT3.LIMITS)).getSavedIntent().getDataString());
    }
    private void renderPreviews(Status s) throws Exception {
        for(int k=0;k<names.length;k++) {
            boolean list=k>=RUNNING && k<=RECENT || k==MODELS;
            draw(k,s,k==NEW?76:k==RESUME?158:330,k==NEW?76:k==WORKSPACE?316:k==RESUME?156:list?208:148,"");
            draw(k,s,k==NEW?44:k==RESUME?102:216,k==NEW?44:k==WORKSPACE?180:list?132:100,"-small");
            draw(k,new Status(null,0,true),k==NEW?76:k==RESUME?158:330,k==NEW?76:k==WORKSPACE?316:k==RESUME?156:list?208:148,"-offline");
        }
    }
    @Test public void finishedIsCompactAndOpensTheCorrectThread() throws Exception {
        Status s=sample();
        View root=draw(FINISHED,s,330,148,"-check");
        ViewGroup body=root.findViewById(R.id.body);
        assertEquals(5,body.getChildCount());
        assertEquals("Fix sign-in on mobile",((TextView)body.getChildAt(0).findViewById(R.id.title)).getText().toString());
        assertEquals("3m ago",((TextView)body.getChildAt(0).findViewById(R.id.stamp)).getText().toString());
        assertNull(root.findViewById(R.id.meta));
        assertTrue(body.getChildAt(2).hasOnClickListeners());
        assertEquals("threads/mac/done%3A1",OpenT3.thread(s.data,s.item("finished",1)));
        View expanded=draw(FINISHED,s,330,245,"-expanded");
        assertEquals(9,((ViewGroup)expanded.findViewById(R.id.body)).getChildCount());
        s.data.put("finished",new JSONArray());
        s.data.getJSONObject("counts").put("finished",0);
        View empty=draw(FINISHED,s,330,148,"-empty");
        assertEquals("No finished threads yet",((TextView)empty.findViewById(R.id.note)).getText().toString());
        s.data.remove("finished");
        s.data.getJSONObject("counts").remove("finished");
        Status old=new Status(Status.parse(s.data.toString()),s.synced,false);
        assertNull(old.item("finished",0));
        assertNotNull(draw(FINISHED,old,330,148,"-old").findViewById(R.id.note));
    }
    @Test public void detailedViews() throws Exception {
        Status s=sample();
        assertEquals("Approval",Widgets.priorities(s,3).get(0).getString("state"));
        assertEquals("Running",Widgets.priorities(s,3).get(1).getString("state"));
        assertEquals("Opus 5.5",Widgets.modelName("anthropic/claude-opus-5-5"));
        View workspace=draw(WORKSPACE,s,345,312,"-check");
        assertTrue(workspace.findViewById(R.id.create).hasOnClickListeners());
        assertTrue(((TextView)workspace.findViewById(R.id.weekCount)).getText().toString().contains("46"));
        View models=draw(MODELS,s,348,200,"-check");
        assertEquals("GPT-6.3 Astra",((TextView)models.findViewById(R.id.model)).getText().toString());
        assertTrue(((TextView)models.findViewById(R.id.note)).getText().toString().contains("2m 17s"));
        s.data.put("running",new JSONArray().put(s.item("running",0)));
        s.data.getJSONObject("counts").put("running",1);
        draw(RUNNING,s,330,208,"-single");
        s.data.put("inbox",new JSONArray()).put("running",new JSONArray());
        s.data.getJSONObject("counts").put("inbox",0).put("running",0);
        draw(WORKSPACE,s,330,308,"-quiet");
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
