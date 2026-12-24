package local.kenny.t3widgets;

import static local.kenny.t3widgets.Artwork.*;
import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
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
import android.widget.TextView;

public final class Gallery extends Activity implements Status.Listener {
    private final FrameLayout[] slots=new FrameLayout[names.length];
    private final android.util.SparseArray<java.util.List<Object>> previews=new android.util.SparseArray<>();
    private TextView connection, open, sync;
    private boolean busy;
    private LinearLayout more;
    private final int[] heights={148,208,208,292,146,148,156,76,316,204,148,148,300,182,236};
    private int boardWidth;
    private static final int[] FEATURED={USAGE,RECENT};
    private static final int[] MORE={CREDITS,WEEK,MODELS,DASHBOARD,AGENT,FINISHED,WORKSPACE,OVERVIEW,RUNNING,INBOX,ACTIONS,RESUME,NEW};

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
        return k==NEW?76:compact(k)?158:k==AGENT?155:boardWidth;
    }
    private void section(LinearLayout root,int k,boolean featured) {
        int width=previewWidth(k);
        LinearLayout heading=line(root,true,featured?12:20);
        text(heading,names[k],featured?17:15,WHITE,true,true);
        if(!featured) {
            String size=k==NEW?"1 × 1":compact(k)?"2 × 2":k==AGENT?"2 × 3":k==DASHBOARD?"5 × 2":
                    k==WORKSPACE?"4 × 4":heights[k]>=185?"4 × 3":"4 × 2";
            text(heading,size,12,MUTED,false,false).setPadding(0,0,dp(12),0);
        }
        button(heading,"＋ Add",v->pin(k)).setContentDescription("Add "+names[k]);
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(width),dp(heights[k]));
        size.topMargin=dp(8);
        size.gravity=Gravity.CENTER_HORIZONTAL;
        FrameLayout slot=slots[k]=new FrameLayout(this);
        root.addView(slot,size);
        if(k==AGENT) {
            ImageView sample=new ImageView(this);
            sample.setImageResource(R.drawable.agent_example);
            sample.setContentDescription("Agent example");
            slot.addView(sample,-1,-1);
            text(line(root,false,8),"Sample replies. Pin Agent to show real replies on your home screen.",
                    13,MUTED,false,false);
        }
    }
    private void featuredWidgets(LinearLayout root) {
        boardWidth=Math.max(216,Math.min(420,getResources().getConfiguration().screenWidthDp-36));
        if(boardWidth<280) heights[USAGE]=150;
        for(int k:FEATURED) section(root,k,true);
        text(line(root,false,12),"Add both widgets, then hold and drag their edges to fill the screen width. Make Usage taller for a seven-day chart.",
                13,MUTED,false,false).setLineSpacing(dp(2),1);
    }
    private void moreWidgets(LinearLayout root) {
        TextView toggle=text(line(root,false,12),"More widgets  ＋",16,WHITE,true,false);
        toggle.setMinHeight(dp(48));
        more=line(root,false,0);
        more.setVisibility(View.GONE);
        toggle.setOnClickListener(v->{
            boolean expand=more.getVisibility()!=View.VISIBLE;
            if(expand && more.getChildCount()==0) for(int k:MORE) section(more,k,false);
            more.setVisibility(expand?View.VISIBLE:View.GONE);
            toggle.setText(expand?"Fewer widgets  −":"More widgets  ＋");
            if(expand) show(Status.cached(this));
        });
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if(Mac.host(this)==null) {
            startActivity(new Intent(this,ConnectMac.class));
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

        getLayoutInflater().inflate(R.layout.settings_button,bar,true);
        bar.findViewById(R.id.settingsButton).setOnClickListener(v->startActivity(new Intent(this,WidgetSettings.class)));
        featuredWidgets(root);
        LinearLayout status=line(root,true,3);
        connection=text(status,"Connecting…",13,MUTED,false,true);
        TextView mac=text(status,"Mac",13,WHITE,true,false);
        mac.setContentDescription("Manage Mac connection");
        mac.setMinHeight(dp(48));
        mac.setPadding(dp(12),0,dp(18),0);
        mac.setOnClickListener(v->startActivity(new Intent(this,ConnectMac.class)));
        sync=text(status,"Refresh",13,WHITE,true,false);
        sync.setMinHeight(dp(44));
        sync.setOnClickListener(v->reload());
        moreWidgets(root);
        TextView foot=text(line(root,false,28),
                "Keep Tailscale connected and your Mac awake. Thread titles and account balances appear on your home screen.",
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
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==ReleaseAlerts.REQUEST) ReleaseJob.configure(this);
    }
    @Override protected void onResume() {
        super.onResume();
        ReleaseAlerts.onOpen(this);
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
        if(!started && LiveSync.enabled(this)) connection.setText(R.string.refresh_paused);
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
        connection.setText(s.offline?"Offline · Check Tailscale":s.data==null?"Connecting…":"Updated at "+Widgets.syncText(s));
        connection.setTextColor(s.offline?WARNING:MUTED);
        renderPreviews(FEATURED,s);
        if(more.getVisibility()==View.VISIBLE) renderPreviews(MORE,s);
    }
    private void renderPreviews(int[] kinds,Status s) {
        for(int k:kinds) {
            if(k==AGENT) continue; // Only show sample replies in the gallery.
            FrameLayout slot=slots[k];
            java.util.List<Object> key=Widgets.displayKey(this,k,s,previewWidth(k),heights[k]);
            if(key.equals(previews.get(k))) continue;
            previews.put(k,key);
            slot.removeAllViews();
            View rendered=preview(k,s).apply(this,slot);
            if(k!=NEW) {
                rendered.findViewById(R.id.refresh).setOnClickListener(v->reload());
                if(k!=DASHBOARD && k!=USAGE) rendered.findViewById(R.id.sync).setOnClickListener(v->reload());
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
