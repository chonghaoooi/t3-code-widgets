package local.kenny.t3widgets;

import static local.kenny.t3widgets.Artwork.*;
import android.app.PendingIntent;
import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONObject;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Lead with one thread. Taller instances add the two provider limits. */
final class DashboardView {
    private final Context c;
    private final Status status;
    private final int width,height;
    private final float scale,cellWidth;
    private float metricSize;
    private final boolean showDone,showLimits,saved;
    private final String focusTitle,focusState,focusPath,balance;
    private final int focusColor;
    private final JSONObject limits;

    DashboardView(Context c,Status s,int w,int h) {
        this.c=c;
        status=s;
        width=w>0?w:360;
        height=h>0?h:180;
        scale=Math.max(1,c.getResources().getConfiguration().fontScale);
        showDone=width>=28+235*scale;
        showLimits=height>=Math.max(252,175*scale) && width>=286*scale;
        JSONObject credits=s.data==null?null:s.data.optJSONObject("codexCredits");
        balance=Widgets.creditAmount(credits);
        saved=credits!=null && credits.optBoolean("stale");
        cellWidth=(width-30f)/(showDone?3:2)-8;
        limits=s.data==null?null:s.data.optJSONObject("limits");

        boolean inbox=s.item("inbox",0)!=null;
        JSONObject item=s.item(inbox?"inbox":"running",0);
        if(s.data==null) {
            focusState=s.offline?"Offline":"Connecting";
            focusTitle=s.offline?"Check Tailscale":"Waiting for your Mac";
            focusColor=s.offline?WARNING:MUTED;
            focusPath=null;
        } else if(item==null) {
            focusState=s.offline?"Offline · Saved":"All caught up";
            focusTitle="New chat  ↗";
            focusColor=s.offline?WARNING:MUTED;
            focusPath=OpenT3.NEW_CHAT;
        } else {
            String state=item.optString("state");
            String label="Question".equals(state)?"Needs input":"Approval".equals(state)?"Approval needed":state;
            if(inbox && s.count("inbox")>1) label=s.count("inbox")+" need you";
            String age=Widgets.age(item.optString(inbox?"waiting":"started"));
            focusState=s.offline?"Offline · "+label:label+(age.isEmpty()?"":"  ·  "+age);
            focusTitle=item.optString("title");
            focusColor=s.offline || inbox?WARNING:MUTED;
            focusPath=OpenT3.thread(s.data,item);
        }
    }

    // Skip redraws for changes to tool calls, text, other threads or raw credit precision.
    void addKey(List<Object> key) {
        Collections.addAll(key,focusState,focusTitle,focusColor,focusPath,status.offline,
                status.count("running"),balance,saved,
                Widgets.destination(status,"running"));
        if(showDone) key.add(status.days()[6]);
        if(showLimits) {
            for(String provider:new String[]{"codex","claude"}) {
                JSONObject window=window(provider);
                if(window==null) key.add(null);
                else Collections.addAll(key,window.optDouble("left"),resetLabel(window));
            }
        }
    }

    private RemoteViews view(int layout) { return new RemoteViews(c.getPackageName(),layout); }

    RemoteViews render() {
        RemoteViews card=view(R.layout.dashboard);
        PendingIntent refresh=Widgets.refreshIntent(c);
        card.setOnClickPendingIntent(R.id.card,status.data==null?refresh:OpenT3.action(c,OpenT3.HOME));
        card.setOnClickPendingIntent(R.id.icon,LiveSync.gallery(c));
        card.setOnClickPendingIntent(R.id.refresh,refresh);
        card.setOnClickPendingIntent(R.id.focusThread,focusPath==null?refresh:OpenT3.action(c,focusPath));
        float rowHeight=(height-11)/(showLimits?3.08f:2.08f);
        boolean compact=rowHeight<62 || width<285;
        card.setContentDescription(R.id.focusThread,focusTitle+", "+focusState);
        card.setTextViewTextSize(R.id.focusState,TypedValue.COMPLEX_UNIT_DIP,Math.min(compact?13:16,13*scale));
        card.setTextViewTextSize(R.id.focusTitle,TypedValue.COMPLEX_UNIT_DIP,Math.min(compact?16:23,(compact?15:19)*scale));
        card.setInt(R.id.focusTitle,"setMaxLines",rowHeight>=90?2:1);
        card.setTextViewText(R.id.focusTitle,focusTitle);
        card.setTextViewText(R.id.focusState,focusState);
        card.setTextColor(R.id.focusState,focusColor);
        card.setViewVisibility(R.id.icon,width>=240*scale?View.VISIBLE:View.GONE);
        card.setImageViewBitmap(R.id.refresh,icon("refresh",status.offline?WARNING:MUTED,false));
        card.removeAllViews(R.id.strip);
        float max=Math.min(26,Math.max(16,(rowHeight-23)/1.25f));
        metricSize=balance==null?max:Math.min(max,Math.max(18,fit(balance,cellWidth,max,true)));
        metric(card,"Running",count(status.count("running")),WHITE,Widgets.destination(status,"running"));
        if(showDone) metric(card,"Done today",count(status.days()[6]),WHITE,OpenT3.HOME);
        metric(card,saved?"Saved credits":"Codex credits",balance,saved?WARNING:WHITE,OpenT3.LIMITS);
        card.removeAllViews(R.id.limits);
        card.setViewVisibility(R.id.limits,showLimits?View.VISIBLE:View.GONE);
        if(showLimits) {
            gauge(card,"codex","Codex",true);
            gauge(card,"claude","Claude",false);
        }
        return card;
    }

    private String count(int n) { return status.data==null?null:Integer.toString(n); }

    private void metric(RemoteViews card,String label,String value,int color,String path) {
        RemoteViews cell=view(R.layout.cell);
        cell.setViewVisibility(R.id.symbol,View.GONE);
        String number=value==null?"—":value;
        cell.setTextViewText(R.id.number,number);
        cell.setTextColor(R.id.number,value==null?MUTED:color);
        cell.setTextViewText(R.id.caption,label);
        cell.setTextViewTextSize(R.id.number,TypedValue.COMPLEX_UNIT_DIP,fit(number,cellWidth,metricSize,true));
        cell.setTextViewTextSize(R.id.caption,TypedValue.COMPLEX_UNIT_DIP,fit(label,cellWidth,Math.min(15,13*scale),false));
        cell.setContentDescription(R.id.cell,label+", "+(value==null?"unavailable":value));
        cell.setOnClickPendingIntent(R.id.cell,status.data==null?Widgets.refreshIntent(c):OpenT3.action(c,path));
        card.addView(R.id.strip,cell);
    }

    private static float fit(String text,float space,float max,boolean bold) {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        p.setTextSize(100);
        return Math.max(8,Math.min(max,100*space/p.measureText(text)));
    }

    private JSONObject window(String provider) {
        JSONObject window=limits==null?null:limits.optJSONObject(provider);
        if(window==null) return null;
        double left=window.optDouble("left");
        long reset=window.optLong("reset");
        long savedAt=window.optLong("savedAt");
        long now=Instant.now().getEpochSecond();
        if(window.has("savedAt") && (savedAt<=now-86400 || savedAt>now)) return null;
        String kind=window.optString("kind");
        if(!(left>=0 && left<=100) || !("weekly".equals(kind) || "session".equals(kind))) return null;
        if(reset!=0 && (reset<=now || reset>253402300799L)) return null;
        return window;
    }
    private String resetLabel(JSONObject window) {
        String kind="weekly".equals(window.optString("kind"))?"Weekly":"Session";
        if(window.has("savedAt")) {
            return kind+" · Saved "+DateTimeFormatter.ofPattern("HH:mm",Locale.ENGLISH)
                    .withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(window.optLong("savedAt")));
        }
        long reset=window.optLong("reset");
        if(reset==0) return kind;
        String time=DateTimeFormatter.ofPattern("EEE HH:mm",Locale.ENGLISH)
                .withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(reset));
        return kind+(width>=350*scale?" · Resets ":" · ")+time;
    }
    private void gauge(RemoteViews card,String provider,String name,boolean first) {
        RemoteViews row=view(R.layout.dashboard_limit);
        int gap=Math.round(10*c.getResources().getDisplayMetrics().density);
        row.setViewPadding(R.id.bucket,first?0:gap,0,first?gap:0,0);
        JSONObject window=window(provider);
        double left=window==null?0:window.optDouble("left");
        int color=window==null || window.has("savedAt")?MUTED:left<=5?ERROR:left<=20?WARNING:WHITE;
        String percent=window==null?"—":(left>0 && left<1?"<1":Integer.toString((int)left))+"%";
        String detail=window==null?"Unavailable":resetLabel(window);
        String label=window==null?percent:percent+" left";
        row.setTextViewText(R.id.providerName,name);
        row.setTextViewText(R.id.remaining,label);
        row.setTextColor(R.id.remaining,color);
        row.setTextViewText(R.id.resetTime,detail);
        row.setImageViewBitmap(R.id.limitBar,share((int)Math.round(10*left),1000,color));
        row.setViewVisibility(R.id.limitBar,window==null?View.INVISIBLE:View.VISIBLE);
        row.setContentDescription(R.id.bucket,name+", "+(window==null?detail:percent+" left, "+detail));
        row.setOnClickPendingIntent(R.id.bucket,OpenT3.action(c,OpenT3.LIMITS));
        card.addView(R.id.limits,row);
    }
}
