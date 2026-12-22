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
    private static final int[] HEIGHTS={148,208,208,208,146,148,156,76,316,204,148};
    private static final int[] ORDER={RECENT,FINISHED,WORKSPACE,OVERVIEW,RUNNING,INBOX,MODELS,WEEK,ACTIONS,RESUME,NEW};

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
        t.setPadding(dp(16),0,dp(16),0); t.setMinHeight(dp(38));
        t.setBackground(rounded(WHITE,24));
        t.setOnClickListener(listener);
        return t;
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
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
        text(caption,"Live updates",16,WHITE,true,false);
        detail=text(caption,"Pauses while locked",13,MUTED,false,false);
        detail.setPadding(0,dp(3),0,0);
        live=new Switch(this);
        live.setContentDescription("Live updates from your Mac");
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
        sync=text(status,"Refresh",13,WHITE,true,false);
        sync.setMinHeight(dp(44));
        sync.setOnClickListener(v->reload());
        for(int k:ORDER) {
            FrameLayout slot=slots[k]=new FrameLayout(this);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(k==NEW?dp(76):k==RESUME?dp(158):-1,dp(HEIGHTS[k]));
            lp.topMargin=dp(k==ORDER[0]?4:22);
            root.addView(slot,lp);
            LinearLayout section=line(root,true,8);
            String size=k==NEW?"1 × 1":k==RESUME?"2 × 2":k==WORKSPACE?"4 × 4":HEIGHTS[k]>=185?"4 × 3":"4 × 2";
            String helper=k==FINISHED?"Finished threads":k==WORKSPACE?"Priority threads":k==MODELS?"Last 7 days":k==WEEK?"Daily completions":k==INBOX?"Approvals and questions":k==RUNNING?"Active runs":k==RECENT?"All statuses":k==OVERVIEW?"Today":k==ACTIONS?"Shortcuts":k==RESUME?"Last active thread":"Start a thread";
            text(section,size+"   ·   "+helper,12,MUTED,false,true).setPadding(dp(5),0,dp(4),0);
            button(section,"＋ Add",v->pin(k)).setContentDescription("Add "+names[k]);
        }
        TextView foot=text(line(root,false,28),
                "Keep Tailscale connected and your Mac awake. Live pauses when the screen turns off and catches up on unlock. If Android stops it, tap the T3 mark to reopen. Thread titles appear on the home screen.",
                13,MUTED,false,false);
        foot.setLineSpacing(dp(3),1);
        setContentView(scroll);
        show(Status.cached(this));
    }
    @Override protected void onStart(){
        super.onStart();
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
        if(!started && LiveSync.enabled(this)) detail.setText("Live paused by Android. Reopen to retry.");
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
        return Widgets.render(this,k,s,k==NEW?76:k==RESUME?158:320,HEIGHTS[k]);
    }
    @Override public void show(Status s) {
        if(isFinishing() || isDestroyed()) return;
        live.setChecked(LiveSync.enabled(this));
        detail.setText(!live.isChecked()?"Standard refresh · About 30 minutes":
                LiveSync.connected()?"Connected · Pauses while locked":s.offline?"Reconnecting to your Mac…":"Pauses while locked");
        connection.setText(s.offline?"Offline · Check Tailscale":s.data==null?"Connecting…":"Updated at "+Widgets.syncText(s));
        connection.setTextColor(s.offline?WARNING:MUTED);
        for(int k:ORDER) {
            FrameLayout slot=slots[k];
            java.util.List<Object> key=Widgets.displayKey(this,k,s,k==NEW?76:k==RESUME?158:320,HEIGHTS[k]);
            if(key.equals(previews.get(k))) continue;
            previews.put(k,key);
            slot.removeAllViews();
            View rendered=preview(k,s).apply(this,slot);
            if(k!=NEW) {
                rendered.findViewById(R.id.refresh).setOnClickListener(v->reload());
                rendered.findViewById(R.id.sync).setOnClickListener(v->reload());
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
            extras.putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW,preview(k,Status.cached(this)));
            if(m.requestPinAppWidget(Widgets.provider(this,k),extras,null)) return;
        }
        new AlertDialog.Builder(this).setTitle("Add "+names[k])
                .setMessage("Hold an empty space on your home screen. Tap Widgets, find T3 Widgets and drag “"+names[k]+"” onto your home screen.")
                .setPositiveButton("OK",null).show();
    }
}
