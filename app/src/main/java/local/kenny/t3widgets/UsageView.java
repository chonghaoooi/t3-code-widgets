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
import java.util.Collections;
import java.util.List;

/** Balance and remaining limits are different units. Keep them visually separate. */
final class UsageView {
    private final Context c;
    private final Status status;
    private final int width,height;
    private final float scale;
    private final String amount,caption;
    private final boolean warning,showWeek;
    private final JSONObject codex,claude;

    UsageView(Context c,Status s,int w,int h) {
        this.c=c;
        status=s;
        width=w>0?w:330;
        height=h>0?h:148;
        scale=Math.max(1,c.getResources().getConfiguration().fontScale);
        JSONObject credits=s.data==null?null:s.data.optJSONObject("codexCredits");
        amount=Widgets.creditAmount(credits);
        boolean saved=credits!=null && credits.optBoolean("stale");
        warning=saved || s.offline;
        caption=s.data==null?"Usage & credits":s.offline?"Credits · Offline":
                saved?"Saved credits":amount==null?"Credits unavailable":"Codex credits";
        JSONObject limits=s.data==null?null:s.data.optJSONObject("limits");
        codex=UsageLimit.window(limits,"codex");
        claude=UsageLimit.window(limits,"claude");
        showWeek=s.data!=null && height>=228 && width>=280;
    }

    void addKey(List<Object> key) {
        Collections.addAll(key,amount,caption,warning,status.data!=null);
        for(JSONObject window:new JSONObject[]{codex,claude}) {
            if(window==null) key.add(null);
            else Collections.addAll(key,window.optDouble("left"),detail(window),window.has("savedAt"));
        }
        if(showWeek) Collections.addAll(key,status.data.optString("week"),status.data.optInt("weekday"));
    }

    private String detail(JSONObject window) {
        if(window==null) return "Unavailable";
        return UsageLimit.resetLabel(window,width>=370 && scale<=1.1f);
    }

    private static float measure(String value,boolean number) {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create(number?"sans-serif-medium":"sans-serif",number?Typeface.BOLD:Typeface.NORMAL));
        p.setTextSize(100);
        p.setFontFeatureSettings("tnum");
        if(number) p.setLetterSpacing(-.04f);
        return p.measureText(value)/100;
    }
    private static void text(RemoteViews v,int id,String value,float size) {
        v.setTextViewText(id,value);
        v.setTextViewTextSize(id,TypedValue.COMPLEX_UNIT_DIP,Math.max(8,size));
    }

    RemoteViews render() {
        RemoteViews card=new RemoteViews(c.getPackageName(),R.layout.usage);
        PendingIntent refresh=Widgets.refreshIntent(c);
        PendingIntent usage=status.data==null?refresh:OpenT3.action(c,OpenT3.LIMITS);
        card.setOnClickPendingIntent(R.id.card,usage);
        card.setOnClickPendingIntent(R.id.icon,LiveSync.gallery(c));
        card.setOnClickPendingIntent(R.id.refresh,refresh);
        card.setImageViewBitmap(R.id.refresh,icon("refresh",warning?WARNING:MUTED,false));

        card.removeAllViews(R.id.limits);
        card.setViewVisibility(R.id.usageWeek,showWeek?View.VISIBLE:View.GONE);
        card.setViewVisibility(R.id.creditLabel,status.data==null?View.INVISIBLE:View.VISIBLE);
        if(status.data==null) {
            card.setViewVisibility(R.id.icon,View.VISIBLE);
            text(card,R.id.creditAmount,caption,Math.min(17,(width-110)/measure(caption,true)));
            card.setTextColor(R.id.creditAmount,WHITE);
            card.setContentDescription(R.id.creditAmount,caption);
            RemoteViews message=new RemoteViews(c.getPackageName(),R.layout.note);
            text(message,R.id.note,status.offline?"Offline · Check Tailscale":"Connecting to your Mac…",Math.min(15,13*scale));
            message.setTextColor(R.id.note,status.offline?WARNING:MUTED);
            card.addView(R.id.limits,message);
            return card;
        }
        String value=amount==null?"—":amount;
        float numberWidth=measure(value,true),labelWidth=measure(caption,false);
        boolean logo=width>=260 && width>=118+numberWidth*21+labelWidth*11;
        card.setViewVisibility(R.id.icon,logo?View.VISIBLE:View.GONE);
        float space=width-76-(logo?39:0);
        float labelSize=Math.min(Math.min(17,14*scale),space*.5f/labelWidth);
        float numberSize=Math.min(height<128?25:Math.min(36,31*scale),(space-labelSize*labelWidth)/numberWidth);
        text(card,R.id.creditAmount,value,numberSize);
        text(card,R.id.creditLabel,caption,labelSize);
        card.setTextColor(R.id.creditAmount,amount==null?MUTED:WHITE);
        card.setTextColor(R.id.creditLabel,warning?WARNING:MUTED);
        card.setContentDescription(R.id.creditAmount,amount==null?"Codex credit balance unavailable":value+" Codex credits left");

        meter(card,"Codex",codex,true,usage);
        meter(card,"Claude",claude,false,usage);
        if(showWeek) {
            int total=Widgets.weekly(status);
            text(card,R.id.weekCount,total+(total==1?" run":" runs"),Math.min(20,16*scale));
            text(card,R.id.weekNote,"Last 7 days",Math.min(15,12*scale));
            card.setImageViewBitmap(R.id.chart,chart(status.days(),status.data.optInt("weekday")));
            card.setContentDescription(R.id.chart,"Completed runs, oldest to today, "+java.util.Arrays.toString(status.days()));
            card.setOnClickPendingIntent(R.id.usageWeek,usage);
        }
        return card;
    }

    private void meter(RemoteViews card,String provider,JSONObject window,boolean first,PendingIntent action) {
        RemoteViews meter=new RemoteViews(c.getPackageName(),R.layout.usage_meter);
        int padding=width<290?6:11;
        int gap=Math.round(padding*c.getResources().getDisplayMetrics().density);
        meter.setViewPadding(R.id.bucket,first?0:gap,0,first?gap:0,0);
        float space=(width-30)*.5f-padding-2;
        String percent=UsageLimit.percent(window);
        String remaining=window!=null && space>=111?percent+" left":percent;
        String detail=detail(window);
        float maxSize=height<126?12:Math.min(18,14*scale);
        float size=Math.min(maxSize,(space-6)/(measure(provider,false)+measure(remaining,false)+.3f));
        text(meter,R.id.providerName,provider,size);
        text(meter,R.id.remaining,remaining,size);
        int color=UsageLimit.color(window);
        meter.setTextColor(R.id.remaining,color);
        text(meter,R.id.resetTime,detail,Math.min(Math.min(height<126?10:15,12*scale),space/measure(detail,false)));
        meter.setViewVisibility(R.id.limitBar,window==null?View.INVISIBLE:View.VISIBLE);
        if(window!=null) meter.setImageViewBitmap(R.id.limitBar,Artwork.meter(window.optDouble("left"),color));
        meter.setContentDescription(R.id.bucket,provider+", "+(window==null?detail:percent+" left, "+UsageLimit.resetLabel(window,true)));
        meter.setOnClickPendingIntent(R.id.bucket,action);
        card.addView(R.id.limits,meter);
    }
}
