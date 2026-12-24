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
        JSONArray threads=new JSONArray();
        String[] titles={"Polish the settings page","Choose a login flow","Fix mobile navigation","Deploy the API",
                         "Sync calendar events","Run integration tests","Import contacts","Review the release"};
        String[] states={"Running","Question","Completed","Approval","Queued","Failed","Cancelled","Interrupted"};
        int[] ages={0,2,8,14,28,45,65,150};
        for(int i=0;i<states.length;i++) threads.put(new JSONObject().put("id","thread:"+i)
                .put("title",titles[i]).put("state",states[i])
                .put("changed",Instant.now().minusSeconds(60L*ages[i]).toString()));
        s.put("recentThreads",threads);
        counts.put("recentThreads",threads.length());
        s.put("counts",counts);
        JSONArray lines=new JSONArray();
        lines.put(new JSONObject().put("activity","Ran 4 commands · 1 search"));
        lines.put(new JSONObject().put("text","I found the cause of the sign-in error. I’ll update the account picker and check that cancelling leaves your files untouched."));
        lines.put(new JSONObject().put("activity","Ran 3 commands · 2 file changes"));
        lines.put(new JSONObject().put("text","The fix passed the tests. I’m checking the layout on a smaller screen before building the Android update."));
        lines.put(new JSONObject().put("activity","Ran 2 commands"));
        s.put("agent",new JSONObject().put("id","thread:1").put("title","Fix sign-in on mobile")
                .put("model","gpt-6.3-astra").put("state","Running").put("phase","Testing").put("lines",lines));
        s.put("limits",new JSONObject()
                .put("codex",new JSONObject().put("kind","weekly").put("left",14).put("reset",Instant.now().plusSeconds(172800).getEpochSecond()))
                .put("claude",new JSONObject().put("kind","session").put("left",86).put("reset",Instant.now().plusSeconds(7200).getEpochSecond())));
        s.put("codexCredits",new JSONObject().put("balance","2486.72519"));
        return new Status(Status.parse(s.toString()),System.currentTimeMillis(),false);
    }
    View draw(int k,Status s,int w,int h,String suffix) throws Exception {
        android.appwidget.AppWidgetHostView host=new android.appwidget.AppWidgetHostView(c);
        View v=Widgets.render(c,k,s,w,h).apply(c,host);
        host.addView(v);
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
    private void checkQuietHeader(View root) {
        if(root instanceof TextView) assertFalse(((TextView)root).getText().toString().contains("Live"));
        if(root.getContentDescription()!=null) assertFalse(root.getContentDescription().toString().contains("Live"));
        if(root instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)root;
            for(int i=0;i<g.getChildCount();i++) checkQuietHeader(g.getChildAt(i));
        }
    }
    @Test public void renderAllSizes() throws Exception {
        Status.prefs(c).edit().putString(Mac.PREF,"studio.example.ts.net").apply();
        Status s=sample();
        org.robolectric.android.controller.ServiceController<LiveSyncTest.Probe> controller=
                org.robolectric.Robolectric.buildService(LiveSyncTest.Probe.class).create();
        controller.get().onStartCommand(new android.content.Intent(c,LiveSync.class),0,1);
        controller.get().receive(s.data.toString());
        try {
            renderPreviews(s);
        } finally { controller.destroy(); }
        View v=draw(RECENT,s,330,192,"-check");
        assertEquals(7,((ViewGroup)v.findViewById(R.id.body)).getChildCount());
        assertEquals("Polish the settings page",((TextView)v.findViewById(R.id.title)).getText().toString());
        assertTrue(v.findViewById(R.id.row).hasOnClickListeners());
        assertTrue(v.findViewById(R.id.refresh).hasOnClickListeners());
        assertEquals("threads/mac/recent%3A0",Widgets.destination(s,"recent"));
        assertEquals("t3widget://open/settings/usage?tab=limits",
                org.robolectric.Shadows.shadowOf(OpenT3.action(c,OpenT3.LIMITS)).getSavedIntent().getDataString());
    }
    @Test public void bothProvidersStartAtTwoColumnsAndAllowResizing() throws Exception {
        for(int xml:new int[]{R.xml.agent,R.xml.recent}) {
            try(android.content.res.XmlResourceParser p=c.getResources().getXml(xml)) {
                int event;
                do { event=p.next(); } while(event!=p.START_TAG && event!=p.END_DOCUMENT);
                assertEquals("appwidget-provider",p.getName());
                String androidNs="http://schemas.android.com/apk/res/android";
                assertEquals(2,p.getAttributeIntValue(androidNs,"targetCellWidth",0));
                assertEquals(3,p.getAttributeIntValue(androidNs,"targetCellHeight",0));
                assertEquals(android.appwidget.AppWidgetProviderInfo.RESIZE_BOTH,
                        p.getAttributeIntValue(androidNs,"resizeMode",0));
                android.content.res.TypedArray a=c.obtainStyledAttributes(p,new int[]{
                        android.R.attr.minWidth,android.R.attr.minResizeWidth});
                try {
                    float density=c.getResources().getDisplayMetrics().density;
                    assertTrue(a.getDimension(0,Float.MAX_VALUE)<=110*density);
                    assertTrue(a.getDimension(1,Float.MAX_VALUE)<=96*density);
                } finally { a.recycle(); }
            }
        }
    }
    @Test public void sideBySideKeepsStatusesScrollingAndTapTargets() throws Exception {
        Status s=sample();
        for(int w:new int[]{96,110,144,158,180}) {
            View recent=draw(RECENT,s,w,240,"-side"+w);
            ViewGroup rows=recent.findViewById(R.id.body);
            assertEquals(7,rows.getChildCount());
            View row=rows.getChildAt(2);
            TextView title=row.findViewById(R.id.title), state=row.findViewById(R.id.rowState);
            assertEquals("Needs input",state.getText().toString());
            assertEquals(0,state.getLayout().getEllipsisCount(0));
            assertTrue(title.getWidth()>=(w-21)*c.getResources().getDisplayMetrics().density);
            assertTrue(row.performClick());
            assertEquals("t3widget://open/threads/mac/thread%3A1",
                    org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity().getDataString());
            View agent=draw(AGENT,s,w,240,"-side"+w);
            android.widget.ListView updates=agent.findViewById(R.id.updates);
            assertEquals(5,updates.getCount());
            assertTrue(updates.canScrollVertically(-1));
            assertEquals("",((TextView)agent.findViewById(R.id.agentMeta)).getText().toString());
            assertTrue(agent.findViewById(R.id.refresh).hasOnClickListeners());
            assertTrue(agent.performClick());
            assertEquals("t3widget://open/threads/mac/thread%3A1",
                    org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity().getDataString());
        }
    }
    @Test public void expandingAndShrinkingReusesTheLauncherView() throws Exception {
        Status s=sample();
        View recent=draw(RECENT,s,144,240,"-before-resize");
        View agent=draw(AGENT,s,144,240,"-before-resize");
        for(int w:new int[]{330,144,330}) {
            boolean wide=w==330;
            Widgets.render(c,RECENT,s,w,240).reapply(c,recent);
            Widgets.render(c,AGENT,s,w,240).reapply(c,agent);
            assertEquals(wide?View.VISIBLE:View.GONE,recent.findViewById(R.id.icon).getVisibility());
            assertEquals(wide?View.VISIBLE:View.GONE,agent.findViewById(R.id.icon).getVisibility());
            assertEquals(wide?"Recent threads":"Recent",((TextView)recent.findViewById(R.id.heading)).getText().toString());
            assertEquals(wide?9:7,((ViewGroup)recent.findViewById(R.id.body)).getChildCount());
            assertEquals(wide,recent.findViewById(R.id.stamp)!=null);
            assertEquals(wide,((TextView)agent.findViewById(R.id.agentMeta)).getText().toString().contains("GPT-6.3"));
        }
        s.data.put("agent",JSONObject.NULL);
        View idle=draw(AGENT,s,144,320,"-idle-side");
        assertEquals("Idle",((TextView)idle.findViewById(R.id.emptyTitle)).getText().toString());
    }
    @Test public void recentScrollsWithValidatedThreadDestinations() throws Exception {
        Status s=sample();
        View v=draw(RECENT,s,330,320,"-scroll");
        android.widget.ListView list=v.findViewById(R.id.recentList);
        assertEquals(8,list.getCount());
        assertEquals(0,list.getFirstVisiblePosition());
        assertTrue(list.canScrollVertically(1));
        assertEquals(5,list.getChildCount());
        assertTrue(list.getChildAt(4).getBottom()<=list.getHeight()+1);
        for(int i:new int[]{0,1,7}) {
            if(i==7) list.scrollListBy(list.getHeight());
            View row=list.getChildAt(i-list.getFirstVisiblePosition());
            assertNotNull(row);
            assertEquals(s.item("recentThreads",i).optString("title"),((TextView)row.findViewById(R.id.title)).getText().toString());
            assertTrue(list.performItemClick(row,i,list.getItemIdAtPosition(i)));
            android.content.Intent intent=org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
            assertEquals(OpenT3.class.getName(),intent.getComponent().getClassName());
            assertEquals("threads/mac/thread%3A"+i,OpenT3.recentPath(s,intent.getStringExtra(OpenT3.RECENT_PATH)));
        }
        assertEquals(OpenT3.HOME,OpenT3.recentPath(s,"threads/other/thread%3A0"));
        assertEquals(OpenT3.HOME,OpenT3.recentPath(s,OpenT3.NEW_CHAT));
        assertEquals(OpenT3.HOME,OpenT3.recentPath(new Status(null,0,true),"threads/mac/thread%3A0"));
        Widgets.render(c,RECENT,s,158,240).reapply(c,v);
        assertEquals(View.GONE,list.getVisibility());
        assertEquals(View.VISIBLE,v.findViewById(R.id.body).getVisibility());
        Widgets.render(c,RECENT,s,330,320).reapply(c,v);
        assertEquals(View.VISIBLE,list.getVisibility());
        assertEquals(View.GONE,v.findViewById(R.id.body).getVisibility());
        Widgets.render(c,RECENT,new Status(null,0,true),330,320).reapply(c,v);
        assertEquals(View.GONE,list.getVisibility());
        assertEquals(View.VISIBLE,v.findViewById(R.id.emptyTitle).getVisibility());
    }
    @Test public void usageFitsMinimumAndAccessibleSizes() throws Exception {
        Status s=sample();
        float original=c.getResources().getConfiguration().fontScale;
        try {
            for(float scale:new float[]{1,1.6f,2}) {
                RuntimeEnvironment.setFontScale(scale);
                for(int w:new int[]{216,260,300,354,384}) {
                    int h=w==216?110:w==260?126:w==300?145:w==354?236:204;
                    View v=draw(USAGE,s,w,h,"-size"+w+"-"+scale);
                    assertFits(v.findViewById(R.id.creditAmount));
                    assertFits(v.findViewById(R.id.creditLabel));
                    ViewGroup meters=v.findViewById(R.id.limits);
                    assertEquals(2,meters.getChildCount());
                    for(int i=0;i<2;i++) {
                        View meter=meters.getChildAt(i);
                        assertFits(meter.findViewById(R.id.providerName));
                        assertFits(meter.findViewById(R.id.remaining));
                        assertFits(meter.findViewById(R.id.resetTime));
                    }
                }
            }
        } finally { RuntimeEnvironment.setFontScale(original); }
    }
    @Test public void usageSeparatesLimitsCreditsAndHistory() throws Exception {
        Status s=sample();
        View v=draw(USAGE,s,330,148,"-usage");
        assertOpens(v,OpenT3.LIMITS);
        assertEquals("2,486.73",((TextView)v.findViewById(R.id.creditAmount)).getText().toString());
        assertEquals("Codex credits",((TextView)v.findViewById(R.id.creditLabel)).getText().toString());
        assertEquals(View.GONE,v.findViewById(R.id.usageWeek).getVisibility());
        ViewGroup meters=v.findViewById(R.id.limits);
        assertOpens(meters.getChildAt(0),OpenT3.LIMITS);
        assertOpens(meters.getChildAt(1),OpenT3.LIMITS);
        assertEquals("14% left",((TextView)meters.getChildAt(0).findViewById(R.id.remaining)).getText().toString());
        assertEquals("86% left",((TextView)meters.getChildAt(1).findViewById(R.id.remaining)).getText().toString());
        assertEquals(WARNING,((TextView)v.findViewById(R.id.remaining)).getCurrentTextColor());
        Widgets.render(c,USAGE,s,384,260).reapply(c,v);
        assertEquals(2,meters.getChildCount());
        assertEquals(View.VISIBLE,v.findViewById(R.id.usageWeek).getVisibility());
        assertEquals("46 runs",((TextView)v.findViewById(R.id.weekCount)).getText().toString());
        JSONObject credits=s.data.getJSONObject("codexCredits");
        credits.put("balance","0");
        JSONObject codex=s.data.getJSONObject("limits").getJSONObject("codex");
        codex.put("left",0);
        Widgets.render(c,USAGE,s,330,148).reapply(c,v);
        assertEquals(View.GONE,v.findViewById(R.id.usageWeek).getVisibility());
        assertEquals("0",((TextView)v.findViewById(R.id.creditAmount)).getText().toString());
        assertEquals("0% left",((TextView)v.findViewById(R.id.remaining)).getText().toString());
        assertEquals(View.VISIBLE,v.findViewById(R.id.limitBar).getVisibility());
        assertEquals(ERROR,((TextView)v.findViewById(R.id.remaining)).getCurrentTextColor());
        credits.put("stale",true);
        codex.put("savedAt",Instant.now().minusSeconds(1000).getEpochSecond());
        Widgets.render(c,USAGE,s,330,148).reapply(c,v);
        assertEquals("Saved credits",((TextView)v.findViewById(R.id.creditLabel)).getText().toString());
        assertTrue(((TextView)v.findViewById(R.id.resetTime)).getText().toString().contains("Saved"));
        codex.put("reset",Instant.now().minusSeconds(1).getEpochSecond());
        s.data.remove("codexCredits");
        Widgets.render(c,USAGE,s,330,148).reapply(c,v);
        assertEquals("—",((TextView)v.findViewById(R.id.creditAmount)).getText().toString());
        assertEquals("—",((TextView)v.findViewById(R.id.remaining)).getText().toString());
        assertEquals(View.INVISIBLE,v.findViewById(R.id.limitBar).getVisibility());
        Widgets.render(c,USAGE,new Status(s.data,s.synced,true),330,148).reapply(c,v);
        assertTrue(((TextView)v.findViewById(R.id.creditLabel)).getText().toString().contains("Offline"));
        Widgets.render(c,USAGE,new Status(null,0,true),330,148).reapply(c,v);
        assertEquals("Offline · Check Tailscale",((TextView)v.findViewById(R.id.note)).getText().toString());
        assertNull(v.findViewById(R.id.limitBar));
        Widgets.render(c,USAGE,sample(),330,148).reapply(c,v);
        assertEquals(View.VISIBLE,v.findViewById(R.id.creditLabel).getVisibility());
        assertEquals(2,meters.getChildCount());
    }
    @Test public void usageRedrawsOnlyForVisibleReadings() throws Exception {
        Status s=sample();
        java.util.List<Object> base=Widgets.displayKey(c,USAGE,s,330,148);
        java.util.List<Object> tall=Widgets.displayKey(c,USAGE,s,330,270);
        s.item("recentThreads",0).put("state","Failed");
        s.data.getJSONObject("codexCredits").put("balance","2486.729");
        assertEquals(tall,Widgets.displayKey(c,USAGE,s,330,270));
        s.data.getJSONArray("week").put(6,10);
        assertEquals(base,Widgets.displayKey(c,USAGE,s,330,148));
        assertNotEquals(tall,Widgets.displayKey(c,USAGE,s,330,270));
        s.data.getJSONObject("limits").getJSONObject("codex").put("left",15);
        assertNotEquals(base,Widgets.displayKey(c,USAGE,s,330,148));
        s.data.getJSONObject("limits").getJSONObject("codex").put("left",14);
        s.data.getJSONObject("codexCredits").put("balance","5");
        assertNotEquals(base,Widgets.displayKey(c,USAGE,s,330,148));
    }
    @Test public void recentShowsMixedStatesAndOpensEachThread() throws Exception {
        Status s=sample();
        View expanded=draw(RECENT,s,330,430,"-expanded");
        ViewGroup body=expanded.findViewById(R.id.body);
        assertEquals(15,body.getChildCount());
        assertNull(expanded.findViewById(R.id.meta));
        assertNull(expanded.findViewById(R.id.extra));
        String[] labels={"Running","Needs input","Finished","Approval","Queued","Failed","Cancelled","Interrupted"};
        int[] colors={BLUE,WARNING,MUTED,WARNING,BLUE,ERROR,MUTED,MUTED};
        for(int i=0;i<labels.length;i++) {
            View row=body.getChildAt(i*2);
            TextView state=row.findViewById(R.id.rowState);
            assertEquals(labels[i],state.getText().toString());
            assertEquals(colors[i],state.getCurrentTextColor());
            assertTrue(row.performClick());
            assertEquals("t3widget://open/threads/mac/thread%3A"+i,
                    org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity().getDataString());
        }
        assertEquals("8m",((TextView)body.getChildAt(4).findViewById(R.id.stamp)).getText().toString());
        View small=draw(RECENT,s,216,132,"-narrow");
        assertEquals(3,((ViewGroup)small.findViewById(R.id.body)).getChildCount());
        assertEquals(View.GONE,small.findViewById(R.id.stamp).getVisibility());
        assertEquals(View.VISIBLE,small.findViewById(R.id.rowState).getVisibility());
        s.item("recentThreads",0).put("state","Completed");
        Widgets.render(c,RECENT,s,330,208).reapply(c,expanded);
        assertEquals("Finished",((TextView)expanded.findViewById(R.id.rowState)).getText().toString());
        assertEquals(7,body.getChildCount());
    }
    @Test public void recentSupportsOlderSnapshotsAndEmptyLists() throws Exception {
        Status s=sample();
        s.data.remove("recentThreads");
        s.data.getJSONObject("counts").remove("recentThreads");
        s.item("recent",0).put("state","Question");
        Status old=new Status(Status.parse(s.data.toString()),s.synced,true);
        View legacy=draw(RECENT,old,330,208,"-legacy");
        assertEquals(5,((ViewGroup)legacy.findViewById(R.id.body)).getChildCount());
        assertEquals("Needs input",((TextView)legacy.findViewById(R.id.rowState)).getText().toString());
        assertEquals("Offline",((TextView)legacy.findViewById(R.id.sync)).getText().toString());
        s.data.put("recentThreads",new JSONArray());
        s.data.getJSONObject("counts").put("recentThreads",0);
        View empty=draw(RECENT,s,330,208,"-empty");
        assertEquals("No recent threads",((TextView)empty.findViewById(R.id.note)).getText().toString());
    }
    @Test public void recentRejectsMissingStatesAndPartialLists() throws Exception {
        JSONObject data=sample().data;
        data.getJSONArray("recentThreads").getJSONObject(0).remove("state");
        assertThrows(org.json.JSONException.class,()->Status.parse(data.toString()));
        data.put("recentThreads",new JSONArray());
        assertThrows(org.json.JSONException.class,()->Status.parse(data.toString()));
    }
    @Test public void onlyVisibleChangesInvalidateRecentWidget() throws Exception {
        Status s=sample();
        java.util.List<Object> before=Widgets.displayKey(c,RECENT,s,330,208);
        java.util.List<Object> finished=Widgets.displayKey(c,FINISHED,s,330,148);
        s.item("recent",0).put("tools",100);
        s.item("recentThreads",0).put("changed",Instant.now().minusSeconds(5).toString());
        s.item("recentThreads",7).put("title","Outside the visible list");
        assertEquals(before,Widgets.displayKey(c,RECENT,s,330,208));
        s.item("recentThreads",0).put("state","Question");
        assertNotEquals(before,Widgets.displayKey(c,RECENT,s,330,208));
        assertEquals(finished,Widgets.displayKey(c,FINISHED,s,330,148));
        s.item("recentThreads",0).put("state","Running").put("id","different");
        assertNotEquals(before,Widgets.displayKey(c,RECENT,s,330,208));
        java.util.List<Object> narrow=Widgets.displayKey(c,RECENT,s,216,132);
        java.util.List<Object> wide=Widgets.displayKey(c,RECENT,s,330,208);
        s.item("recentThreads",0).put("changed",Instant.now().minusSeconds(125).toString());
        assertEquals(narrow,Widgets.displayKey(c,RECENT,s,216,132));
        assertNotEquals(wide,Widgets.displayKey(c,RECENT,s,330,208));
    }
    private void renderPreviews(Status s) throws Exception {
        Status home=sample();
        JSONObject agent=home.data.getJSONObject("agent").put("title","Fix sign-in").put("id","thread:0");
        agent.getJSONArray("lines").put(new JSONObject().put("text","The new sign-in screen fits. I’ll check it in dark mode too."));
        home.item("running",0).put("id","thread:0").put("title","Fix sign-in");
        home.item("inbox",0).put("id","thread:1").put("title","Publish the release");
        home.item("recentThreads",0).put("title","Fix sign-in");
        home.item("recentThreads",1).put("title","Publish the release").put("state","Approval")
                .put("changed",home.item("inbox",0).getString("waiting"));
        home.item("recentThreads",2).put("title","Mobile navigation");
        home.item("recentThreads",3).put("state","Completed");
        home.item("recentThreads",4).put("title","Add CSV export");
        home.item("recentThreads",5).put("title","Integration tests");
        home.item("recentThreads",7).put("title","Update docs");
        home.data.put("weekday",java.time.LocalDate.now().getDayOfWeek().getValue()-1);
        draw(USAGE,home,384,204,"-home");
        draw(USAGE,home,384,286,"-tall");
        draw(RECENT,home,384,430,"-full");
        draw(RECENT,s,384,348,"-wide");
        draw(DASHBOARD,home,384,204,"-home");
        draw(DASHBOARD,home,384,316,"-tall");
        draw(AGENT,home,222,430,"-home");
        draw(RECENT,home,142,430,"-home");
        for(int k:new int[]{RECENT,AGENT}) {
            draw(k,s,158,240,"-pair");
            draw(k,s,144,320,"-galaxy");
            draw(k,s,96,132,"-minimum");
        }
        Status idle=home;
        idle.data.put("agent",JSONObject.NULL).put("inbox",new JSONArray()).put("running",new JSONArray());
        idle.data.getJSONObject("counts").put("inbox",0).put("running",0);
        for(int i=0;i<8;i++) idle.item("recentThreads",i).put("state","Completed");
        draw(DASHBOARD,idle,384,204,"-home-idle");
        draw(AGENT,idle,222,430,"-home-idle");
        draw(RECENT,idle,142,430,"-home-idle");
        for(int k=0;k<names.length;k++) {
            boolean list=k>=RUNNING && k<=RECENT || k==MODELS;
            View connected=draw(k,s,k==NEW?76:k==RESUME || k==CREDITS?158:330,k==NEW?76:k==WORKSPACE || k==AGENT?316:k==RESUME?156:list?208:148,"");
            checkQuietHeader(connected);
            if(k!=NEW && k!=DASHBOARD && k!=USAGE) assertEquals(View.GONE,connected.findViewById(R.id.sync).getVisibility());
            draw(k,s,k==NEW?44:k==RESUME?102:k==CREDITS?110:216,k==NEW?44:k==WORKSPACE || k==AGENT?180:list?132:100,"-small");
            draw(k,new Status(null,0,true),k==NEW?76:k==RESUME || k==CREDITS?158:330,k==NEW?76:k==WORKSPACE || k==AGENT?316:k==RESUME?156:list?208:148,"-offline");
        }
    }
    private void assertOpens(View v,String path) {
        assertTrue(v.performClick());
        assertEquals("t3widget://open/"+path,
                org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity().getDataString());
    }
    private void assertFits(TextView t) {
        assertTrue(t.getText().toString(),t.getLayout().getLineCount()>0);
        assertEquals(t.getText().toString(),0,t.getLayout().getEllipsisCount(0));
        assertTrue(t.getText().toString(),t.getLayout().getHeight()<=t.getHeight()+1);
    }
    @Test public void dashboardUsesAvailableSpaceWithLargeSystemText() throws Exception {
        float original=c.getResources().getConfiguration().fontScale;
        try {
            for(float scale:new float[]{1.3f,1.6f,2f}) {
                RuntimeEnvironment.setFontScale(scale);
                View root=draw(DASHBOARD,sample(),384,204,"-font"+scale);
                assertFits(root.findViewById(R.id.focusState));
                assertFits(root.findViewById(R.id.focusTitle));
                ViewGroup metrics=root.findViewById(R.id.strip);
                for(int i=0;i<metrics.getChildCount();i++) {
                    assertFits(metrics.getChildAt(i).findViewById(R.id.number));
                    assertFits(metrics.getChildAt(i).findViewById(R.id.caption));
                }
            }
        } finally { RuntimeEnvironment.setFontScale(original); }
    }
    @Test public void dashboardPriorityAndTapsTrackState() throws Exception {
        Status s=sample();
        View root=draw(DASHBOARD,s,384,204,"-priority");
        TextView state=root.findViewById(R.id.focusState);
        assertEquals("Approval needed  ·  4m",state.getText().toString());
        assertEquals(WARNING,state.getCurrentTextColor());
        assertOpens(root.findViewById(R.id.focusThread),"threads/mac/inbox%3A0");
        ViewGroup metrics=root.findViewById(R.id.strip);
        assertEquals(3,metrics.getChildCount());
        assertOpens(metrics.getChildAt(0),"threads/mac/running%3A0");
        assertOpens(metrics.getChildAt(1),OpenT3.HOME);
        assertOpens(metrics.getChildAt(2),OpenT3.LIMITS);
        assertEquals("2,486.73",((TextView)metrics.getChildAt(2).findViewById(R.id.number)).getText().toString());
        ViewGroup limits=root.findViewById(R.id.limits);
        assertEquals(View.GONE,limits.getVisibility());
        assertEquals(0,limits.getChildCount());
        Widgets.render(c,DASHBOARD,s,384,316).reapply(c,root);
        assertEquals(View.VISIBLE,limits.getVisibility());
        assertEquals(2,limits.getChildCount());
        assertOpens(limits.getChildAt(0),OpenT3.LIMITS);
        assertOpens(limits.getChildAt(1),OpenT3.LIMITS);
        assertEquals("14% left",((TextView)limits.findViewById(R.id.remaining)).getText().toString());
        assertTrue(((TextView)limits.findViewById(R.id.resetTime)).getText().toString().startsWith("Weekly · Resets "));
        s.item("inbox",0).put("state","Question");
        Widgets.render(c,DASHBOARD,s,384,204).reapply(c,root);
        assertEquals("Needs input  ·  4m",state.getText().toString());
        assertEquals(View.GONE,limits.getVisibility());
        assertEquals(0,limits.getChildCount());
        s.data.getJSONObject("counts").put("inbox",2);
        Widgets.render(c,DASHBOARD,s,384,204).reapply(c,root);
        assertEquals("2 need you  ·  4m",state.getText().toString());
        assertOpens(root.findViewById(R.id.focusThread),"threads/mac/inbox%3A0");
        s.data.put("inbox",new JSONArray()).getJSONObject("counts").put("inbox",0);
        Widgets.render(c,DASHBOARD,s,384,204).reapply(c,root);
        assertEquals("Running  ·  3m",state.getText().toString());
        assertEquals(MUTED,state.getCurrentTextColor());
        assertOpens(root.findViewById(R.id.focusThread),"threads/mac/running%3A0");
        s.data.put("running",new JSONArray()).getJSONObject("counts").put("running",0);
        Widgets.render(c,DASHBOARD,s,384,204).reapply(c,root);
        assertEquals("All caught up",state.getText().toString());
        assertOpens(root.findViewById(R.id.focusThread),OpenT3.NEW_CHAT);
        assertEquals(3,metrics.getChildCount());
    }
    @Test public void dashboardReflowsAndDoesNotInventMissingReadings() throws Exception {
        Status s=sample();
        for(int[] size:new int[][]{{216,110},{260,144},{300,170},{320,148},{330,148},{354,188},{384,204},{420,240},{286,252},{384,316}}) {
            int w=size[0],h=size[1];
            View v=draw(DASHBOARD,s,w,h,"-size"+w);
            ViewGroup metrics=v.findViewById(R.id.strip);
            assertEquals(w<263?2:3,metrics.getChildCount());
            for(int i=0;i<metrics.getChildCount();i++) {
                assertFits(metrics.getChildAt(i).findViewById(R.id.number));
                assertFits(metrics.getChildAt(i).findViewById(R.id.caption));
            }
            ViewGroup limits=v.findViewById(R.id.limits);
            assertEquals(h<252?0:2,limits.getChildCount());
            for(int i=0;i<limits.getChildCount();i++) {
                View limit=limits.getChildAt(i);
                assertFits(limit.findViewById(R.id.providerName));
                assertFits(limit.findViewById(R.id.remaining));
                TextView reset=limit.findViewById(R.id.resetTime);
                if(reset.getVisibility()==View.VISIBLE) assertFits(reset);
            }
        }
        s.data.getJSONObject("limits").getJSONObject("codex").put("left",0);
        View root=draw(DASHBOARD,s,384,316,"-zero");
        TextView left=root.findViewById(R.id.remaining);
        assertEquals("0% left",left.getText().toString());
        assertEquals(ERROR,left.getCurrentTextColor());
        JSONObject cached=s.data.getJSONObject("limits").getJSONObject("claude");
        cached.put("savedAt",Instant.now().minusSeconds(1200).getEpochSecond());
        root=draw(DASHBOARD,s,384,316,"-cached");
        ViewGroup limits=root.findViewById(R.id.limits);
        assertTrue(((TextView)limits.getChildAt(1).findViewById(R.id.resetTime)).getText().toString().startsWith("Session · Saved "));
        Widgets.render(c,DASHBOARD,s,330,148).reapply(c,root);
        assertEquals(0,limits.getChildCount());
        s.data.getJSONObject("limits").getJSONObject("codex").put("reset",Instant.now().getEpochSecond()-60);
        s.data.remove("codexCredits");
        root=draw(DASHBOARD,new Status(s.data,s.synced,true),384,316,"-saved");
        assertEquals("Unavailable",((TextView)root.findViewById(R.id.resetTime)).getText().toString());
        assertTrue(((TextView)root.findViewById(R.id.focusState)).getText().toString().contains("Offline"));
        ViewGroup strip=root.findViewById(R.id.strip);
        assertEquals("—",((TextView)strip.getChildAt(2).findViewById(R.id.number)).getText().toString());
        Widgets.render(c,DASHBOARD,s,216,110).reapply(c,root);
        assertEquals(View.GONE,root.findViewById(R.id.limits).getVisibility());
        Widgets.render(c,DASHBOARD,s,384,316).reapply(c,root);
        assertEquals(View.VISIBLE,root.findViewById(R.id.limits).getVisibility());
        assertEquals(3,strip.getChildCount());
    }
    @Test public void onlyVisibleDashboardAndRecentChangesRedraw() throws Exception {
        Status s=sample();
        java.util.List<Object> dashboard=Widgets.displayKey(c,DASHBOARD,s,384,204);
        java.util.List<Object> recent=Widgets.displayKey(c,RECENT,s,142,430);
        java.util.List<Object> tiny=Widgets.displayKey(c,RECENT,s,110,240);
        s.data.getJSONObject("agent").getJSONArray("lines").put(new JSONObject().put("text","Next"));
        s.item("running",0).put("tools",900);
        s.item("recentThreads",2).put("changed",Instant.now().minusSeconds(3*3600).toString());
        assertEquals(dashboard,Widgets.displayKey(c,DASHBOARD,s,384,204));
        assertNotEquals(recent,Widgets.displayKey(c,RECENT,s,142,430));
        assertEquals(tiny,Widgets.displayKey(c,RECENT,s,110,240));
        View v=draw(RECENT,s,142,430,"-age");
        View row=((ViewGroup)v.findViewById(R.id.body)).getChildAt(4);
        assertEquals("3h",((TextView)row.findViewById(R.id.stackedAge)).getText().toString());
        assertOpens(row,"threads/mac/thread%3A2");
        java.util.List<Object> expanded=Widgets.displayKey(c,DASHBOARD,s,384,316);
        s.data.getJSONObject("limits").getJSONObject("codex").put("left",5);
        assertEquals(dashboard,Widgets.displayKey(c,DASHBOARD,s,384,204));
        assertNotEquals(expanded,Widgets.displayKey(c,DASHBOARD,s,384,316));
        dashboard=Widgets.displayKey(c,DASHBOARD,s,384,204);
        s.item("inbox",0).put("id","another");
        assertNotEquals(dashboard,Widgets.displayKey(c,DASHBOARD,s,384,204));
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
    @Test public void codexBalanceFitsAndOpensLimits() throws Exception {
        Status s=sample();
        for(int width:new int[]{110,132,158,290}) {
            View v=draw(CREDITS,s,width,width<150?100:148,"-w"+width);
            TextView amount=v.findViewById(R.id.creditAmount);
            assertEquals("2,486.73",amount.getText().toString());
            assertEquals(0,amount.getLayout().getEllipsisCount(0));
            assertTrue(amount.getLayout().getLineWidth(0)<=amount.getWidth());
            assertTrue(v.performClick());
            assertEquals("t3widget://open/settings/usage?tab=limits",
                    org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity().getDataString());
        }
        java.util.List<Object> key=Widgets.displayKey(c,CREDITS,s,158,148);
        s.data.put("agent",JSONObject.NULL);
        s.data.getJSONObject("codexCredits").put("balance","2486.729");
        assertEquals(key,Widgets.displayKey(c,CREDITS,s,158,148));
        s.data.getJSONObject("codexCredits").put("balance","2486.1");
        assertNotEquals(key,Widgets.displayKey(c,CREDITS,s,158,148));
    }

    @Test public void distinguishUnavailableStaleAndZeroCredits() throws Exception {
        Status s=sample();
        JSONObject credits=s.data.getJSONObject("codexCredits");
        assertEquals("0",Widgets.creditAmount(credits.put("balance","0.00")));
        assertEquals("<0.01",Widgets.creditAmount(credits.put("balance","0.00003")));
        assertEquals("Unlimited",Widgets.creditAmount(credits.put("unlimited",true)));
        credits.remove("unlimited");
        assertNull(Widgets.creditAmount(credits.put("balance","NaN")));
        assertNull(Widgets.creditAmount(credits.put("balance",JSONObject.NULL)));
        View v=draw(CREDITS,s,158,148,"-no-balance");
        assertEquals("Unavailable",((TextView)v.findViewById(R.id.creditLabel)).getText().toString());
        credits.put("balance","125.00").put("stale",true);
        Widgets.render(c,CREDITS,s,158,148).reapply(c,v);
        assertEquals("Credits · Saved",((TextView)v.findViewById(R.id.creditLabel)).getText().toString());
        assertEquals("125",((TextView)v.findViewById(R.id.creditAmount)).getText().toString());
        Widgets.render(c,CREDITS,new Status(s.data,s.synced,true),158,148).reapply(c,v);
        assertEquals("Credits · Offline",((TextView)v.findViewById(R.id.creditLabel)).getText().toString());
        s.data.remove("codexCredits");
        Widgets.render(c,CREDITS,s,158,148).reapply(c,v);
        assertEquals("Tap to refresh",((TextView)v.findViewById(R.id.creditLabel)).getText().toString());
    }

    @Test public void agentListScrollsAndOpensCurrentThread() throws Exception {
        Status s=sample();
        JSONObject agent=s.data.getJSONObject("agent");
        JSONArray lines=agent.getJSONArray("lines");
        for(int i=0;i<24;i++) lines.put(new JSONObject().put("text","Update "+i+" from the current run."));
        View v=draw(AGENT,s,330,316,"-full");
        android.widget.ListView list=v.findViewById(R.id.updates);
        assertEquals(lines.length(),list.getCount());
        assertEquals(lines.length()-1,list.getLastVisiblePosition());
        assertTrue(list.canScrollVertically(-1));
        TextView last=list.getChildAt(list.getChildCount()-1).findViewById(R.id.updateText);
        assertEquals("Update 23 from the current run.",last.getText().toString());
        assertTrue(last.performClick());
        assertEquals("t3widget://open/threads/mac/thread%3A1",
                org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity().getDataString());
        java.util.List<Object> before=Widgets.displayKey(c,AGENT,s,330,316);
        s.data.getJSONObject("codexCredits").put("balance","1.3");
        assertEquals(before,Widgets.displayKey(c,AGENT,s,330,316));
        lines.put(new JSONObject().put("text","All done."));
        assertNotEquals(before,Widgets.displayKey(c,AGENT,s,330,316));
        agent.put("state","Completed").put("phase","").put("id","other");
        Widgets.render(c,AGENT,s,330,316).reapply(c,v);
        assertEquals("Finished",((TextView)v.findViewById(R.id.agentState)).getText().toString());
        assertEquals(lines.length(),list.getAdapter().getCount());
        assertTrue(v.performClick());
        assertEquals("t3widget://open/threads/mac/other",
                org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity().getDataString());
        agent.put("lines",new JSONArray()).put("state","Running");
        Widgets.render(c,AGENT,s,330,316).reapply(c,v);
        assertEquals(View.VISIBLE,v.findViewById(R.id.latestUpdate).getVisibility());
        assertEquals(View.GONE,list.getVisibility());
        s.data.put("agent",JSONObject.NULL);
        v=draw(AGENT,s,330,316,"-idle");
        assertEquals("No active agent",((TextView)v.findViewById(R.id.heading)).getText().toString());
        assertEquals("46 runs",((TextView)v.findViewById(R.id.total)).getText().toString());
        assertTrue(((TextView)v.findViewById(R.id.median)).getText().toString().contains("2m 17s"));
        assertTrue(v.findViewById(R.id.create).performClick());
        assertEquals("t3widget://open/new",
                org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity().getDataString());
        java.util.List<Object> idle=Widgets.displayKey(c,AGENT,s,330,316);
        s.data.put("medianSeconds",79);
        assertNotEquals(idle,Widgets.displayKey(c,AGENT,s,330,316));
        v=draw(AGENT,s,330,220,"-short-idle");
        assertEquals("No agents running",((TextView)v.findViewById(R.id.emptyTitle)).getText().toString());
    }
}
