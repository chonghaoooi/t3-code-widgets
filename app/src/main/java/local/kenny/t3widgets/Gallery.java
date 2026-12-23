package local.kenny.t3widgets;

import static local.kenny.t3widgets.Artwork.*;
import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RemoteViews;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

public final class Gallery extends Activity implements Status.Listener {
    private final FrameLayout[] slots=new FrameLayout[names.length];
    private final android.util.SparseArray<java.util.List<Object>> previews=new android.util.SparseArray<>();
    private TextView connection, open, sync, detail;
    private Switch live;
    private boolean busy;
    private final int[] heights={148,208,208,240,146,148,156,76,316,204,148,148,240,182};
    private int boardWidth,agentWidth,recentWidth;
    private static final int[] ORDER={DASHBOARD,RECENT,CREDITS,FINISHED,WORKSPACE,OVERVIEW,RUNNING,INBOX,MODELS,WEEK,ACTIONS,RESUME,NEW};

    private static boolean compact(int k) { return k==RESUME || k==CREDITS; }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout line(LinearLayout to,boolean horizontal,int gap) {
        LinearLayout line=new LinearLayout(this);
        line.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=dp(gap);
        to.addView(line,params);
        return line;
    }
    private TextView text(LinearLayout to,String value,int size,int color,boolean bold,boolean expand) {
        TextView t=new TextView(this);
        t.setText(value); t.setTextColor(color); t.setTextSize(size);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);
        to.addView(t,expand?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-2,-2));
        return t;
    }
    private GradientDrawable rounded(int fill,int radius) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(fill); bg.setCornerRadius(dp(radius));
        return bg;
    }
    private TextView button(LinearLayout to,String value,View.OnClickListener listener) {
        TextView t=text(to,value,14,BLACK,true,false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(16),0,dp(16),0); t.setMinHeight(dp(48));
        t.setBackground(rounded(WHITE,24));
        t.setOnClickListener(listener);
        return t;
    }
    private int previewWidth(int k) {
        return k==RECENT?recentWidth:k==AGENT?agentWidth:k==DASHBOARD?boardWidth:k==NEW?76:compact(k)?158:320;
    }
    private void dashboardPreviews(LinearLayout root) {
        boardWidth=Math.max(216,Math.min(420,getResources().getConfiguration().screenWidthDp-36));
        recentWidth=Math.round((boardWidth+12)*.4f)-12;
        agentWidth=boardWidth-12-recentWidth;
        heights[DASHBOARD]=Math.max(154,Math.round(boardWidth*.53f));
        heights[RECENT]=heights[AGENT]=Math.round(agentWidth*430f/222);
        LinearLayout top=line(root,true,6);
        text(top,"Dashboard   5 × 2",16,WHITE,true,true);
        button(top,"＋ Add",v->pin(DASHBOARD)).setContentDescription("Add Dashboard");
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(boardWidth),dp(heights[DASHBOARD]));
        size.topMargin=dp(10);
        size.gravity=Gravity.CENTER_HORIZONTAL;
        root.addView(slots[DASHBOARD]=new FrameLayout(this),size);
        LinearLayout pair=line(root,true,12);
        pair.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        for(int k:new int[]{AGENT,RECENT}) {
            LinearLayout column=line(pair,false,0);
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(previewWidth(k)),-2);
            if(k==RECENT) params.setMarginStart(dp(12));
            column.setLayoutParams(params);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout slot=slots[k]=new FrameLayout(this);
            column.addView(slot,-1,dp(heights[k]));
            if(k==AGENT) {
                // The gallery never requests real agent replies for a preview.
                ImageView sample=new ImageView(this);
                sample.setImageResource(R.drawable.agent_example);
                sample.setContentDescription("Agent example");
                slot.addView(sample,-1,-1);
            }
            text(column,names[k],14,WHITE,true,false).setPadding(0,dp(10),0,dp(2));
            text(column,k==AGENT?"3 × 4":"2 × 4",12,MUTED,false,false).setPadding(0,0,0,dp(8));
            button(column,"＋ Add",v->pin(k)).setContentDescription("Add "+names[k]);
        }
        text(line(root,false,16),"For a five-column home screen, add each widget separately. Hold and drag the edges of the two lower widgets to resize them from 2 × 3. The agent preview uses sample replies.",
                13,MUTED,false,false).setLineSpacing(dp(2),1);
        text(line(root,false,12),"Tap Codex credits to see usage limits in T3 Code, or stretch Dashboard to three rows to show the limits here. Figures use your Mac’s default accounts.",
                13,MUTED,false,false).setLineSpacing(dp(2),1);
        text(line(root,false,26),"More widgets",17,WHITE,true,false);
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if(Mac.host(this)==null) {
            startActivity(new android.content.Intent(this,ConnectMac.class));
            finish();
            return;
        }
        ScrollView scroll=new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(16),dp(18),dp(32));
        scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        LinearLayout bar=line(root,true,0);
        ImageView mark=new ImageView(this);
        mark.setImageResource(R.drawable.t3);
        bar.addView(mark,dp(40),dp(30));
        text(bar,"Widgets",23,WHITE,true,true).setPadding(dp(6),0,0,0);
        open=text(bar,"Open T3 Code  ↗",13,MUTED,true,false);
        open.setMinHeight(dp(44));
        open.setOnClickListener(v->OpenT3.launch(this,OpenT3.HOME));

        LinearLayout panel=line(root,true,15);
        panel.setPadding(dp(16),dp(14),dp(12),dp(14));
        panel.setBackground(rounded(0xFF191919,17));
        LinearLayout caption=line(panel,false,0);
        caption.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        text(caption,"Automatic updates",16,WHITE,true,false);
        detail=text(caption,"Pauses while locked",13,MUTED,false,false);
        detail.setPadding(0,dp(3),0,0);
        live=new Switch(this);
        live.setContentDescription("Automatic updates from your Mac");
        live.setChecked(LiveSync.enabled(this));
        live.setThumbTintList(ColorStateList.valueOf(WHITE));
        live.setTrackTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked},{}}, new int[]{PRIMARY,0xFF4B4B4B}));
        panel.addView(live,-2,-2);
        panel.setOnClickListener(v->live.toggle());
        live.setOnCheckedChangeListener((v,on)->{
            if(on==LiveSync.enabled(this)) return;
            LiveSync.setEnabled(this,on);
            if(on) startSession();
            else show(Status.cached(this));
        });

        LinearLayout status=line(root,true,3);
        connection=text(status,"Connecting…",13,MUTED,false,true);
        TextView mac=text(status,"Mac",13,WHITE,true,false);
        mac.setContentDescription("Manage Mac connection");
        mac.setMinHeight(dp(48));
        mac.setPadding(dp(12),0,dp(18),0);
        mac.setOnClickListener(v->startActivity(new android.content.Intent(this,ConnectMac.class)));
        sync=text(status,"Refresh",13,WHITE,true,false);
        sync.setMinHeight(dp(44));
        sync.setOnClickListener(v->reload());
        dashboardPreviews(root);
        for(int k:ORDER) {
            if(k==RECENT || k==DASHBOARD) continue;
            FrameLayout slot=slots[k]=new FrameLayout(this);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(k==NEW?dp(76):compact(k)?dp(158):-1,dp(heights[k]));
            lp.topMargin=dp(22);
            root.addView(slot,lp);
            LinearLayout section=line(root,true,8);
            String size=k==NEW?"1 × 1":compact(k)?"2 × 2":k==WORKSPACE?"4 × 4":heights[k]>=185?"4 × 3":"4 × 2";
            String helper=k==CREDITS?"Codex credits":k==FINISHED?"Finished threads":k==WORKSPACE?"Priority threads":k==MODELS?"Last 7 days":k==WEEK?"Daily completions":k==INBOX?"Approvals and questions":k==RUNNING?"Active runs":k==OVERVIEW?"Today":k==ACTIONS?"Shortcuts":k==RESUME?"Last active thread":"Start a thread";
            text(section,size+"   ·   "+helper,12,MUTED,false,true).setPadding(dp(5),0,dp(4),0);
            button(section,"＋ Add",v->pin(k)).setContentDescription("Add "+names[k]);
        }
        TextView foot=text(line(root,false,28),
                "Keep Tailscale connected and your Mac awake. Updates pause while locked and resume on unlock. If Android pauses updates, tap the T3 mark to reopen. Thread titles appear on the home screen.",
                13,MUTED,false,false);
        foot.setLineSpacing(dp(3),1);
        setContentView(scroll);
        show(Status.cached(this));
    }
    @Override protected void onStart(){
        super.onStart();
        if(isFinishing() || Mac.host(this)==null) { finish(); return; }
        show(Status.cached(this));
        Status.subscribe(this);
        LiveSync.consumersChanged();
        open.setText(OpenT3.installed(this)==null?"Get T3 Code  ↗":"Open T3 Code  ↗");
        startSession();
    }
    @Override protected void onStop(){
        Status.unsubscribe(this);
        LiveSync.consumersChanged();
        super.onStop();
    }
    private void startSession() {
        boolean alreadyRunning=LiveSync.active();
        boolean started=LiveSync.startIfEnabled(this);
        if(!started) reload();
        else if(alreadyRunning) show(Status.cached(this));
        if(!started && LiveSync.enabled(this)) detail.setText("Android paused updates. Reopen to retry.");
    }
    private void reload() {
        if(busy) return;
        busy=true;
        connection.setText(R.string.checking);connection.setTextColor(MUTED);
        sync.setEnabled(false);
        Status.refresh(this,()->{
            busy=false;
            if(!isDestroyed()) sync.setEnabled(true);
        });
    }
    private RemoteViews preview(int k,Status s){
        return Widgets.render(this,k,s,previewWidth(k),heights[k]);
    }
    @Override public void show(Status s) {
        if(isFinishing() || isDestroyed() || Mac.host(this)==null) return;
        live.setChecked(LiveSync.enabled(this));
        detail.setText(!live.isChecked()?"Standard refresh · About 30 minutes":
                LiveSync.connected()?"Connected · Pauses while locked":s.offline?"Reconnecting to your Mac…":"Pauses while locked");
        connection.setText(s.offline?"Offline · Check Tailscale":s.data==null?"Connecting…":"Updated at "+Widgets.syncText(s));
        connection.setTextColor(s.offline?WARNING:MUTED);
        for(int k:ORDER) {
            FrameLayout slot=slots[k];
            java.util.List<Object> key=Widgets.displayKey(this,k,s,previewWidth(k),heights[k]);
            if(key.equals(previews.get(k))) continue;
            previews.put(k,key);
            slot.removeAllViews();
            View rendered=preview(k,s).apply(this,slot);
            if(k!=NEW) {
                rendered.findViewById(R.id.refresh).setOnClickListener(v->reload());
                if(k!=DASHBOARD) rendered.findViewById(R.id.sync).setOnClickListener(v->reload());
                rendered.findViewById(R.id.icon).setOnClickListener(v->reload());
                if(s.data==null && k!=ACTIONS) rendered.setOnClickListener(v->reload());
            }
            slot.addView(rendered);
        }
    }
    private void pin(int k) {
        AppWidgetManager m=AppWidgetManager.getInstance(this);
        if(m.isRequestPinAppWidgetSupported()) {
            Bundle extras=new Bundle();
            if(k!=AGENT) extras.putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW,preview(k,Status.cached(this)));
            if(m.requestPinAppWidget(Widgets.provider(this,k),extras,null)) return;
        }
        new AlertDialog.Builder(this).setTitle("Add "+names[k])
                .setMessage("Hold an empty space on your home screen. Tap Widgets, find T3 Widgets and drag “"+names[k]+"” onto your home screen.")
                .setPositiveButton("OK",null).show();
    }
}
