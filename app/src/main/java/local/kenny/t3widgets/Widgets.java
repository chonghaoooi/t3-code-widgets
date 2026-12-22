package local.kenny.t3widgets;

import static local.kenny.t3widgets.Artwork.*;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONObject;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

public abstract class Widgets extends AppWidgetProvider {
    public static final class Overview extends Widgets { public Overview(){super(OVERVIEW);} }
    public static final class Running extends Widgets { public Running(){super(RUNNING);} }
    public static final class Inbox extends Widgets { public Inbox(){super(INBOX);} }
    public static final class Recent extends Widgets { public Recent(){super(RECENT);} }
    public static final class Week extends Widgets { public Week(){super(WEEK);} }
    public static final class Actions extends Widgets { public Actions(){super(ACTIONS);} }
    public static final class Resume extends Widgets { public Resume(){super(RESUME);} }
    public static final class NewChat extends Widgets { public NewChat(){super(NEW);} }
    static final Class<?>[] types={Overview.class,Running.class,Inbox.class,Recent.class,
                                  Week.class,Actions.class,Resume.class,NewChat.class};
    private static final String SYNC="local.kenny.t3widgets.SYNC";
    private final int kind;
    Widgets(int kind){ this.kind=kind; }

    static ComponentName provider(Context c,int k){ return new ComponentName(c,types[k]); }
    private static PendingIntent refreshIntent(Context c) {
        return PendingIntent.getBroadcast(c,0,new Intent(c,Overview.class).setAction(SYNC),PendingIntent.FLAG_IMMUTABLE);
    }
    @Override public void onReceive(Context c,Intent i) {
        super.onReceive(c,i);
        if (SYNC.equals(i.getAction()) || (kind!=NEW && AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(i.getAction()))) {
            PendingResult pending=goAsync();
            Status.refresh(c,()->{ if(pending!=null) pending.finish(); });
        }
    }
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        update(c,m,ids,kind,Status.cached(c));
    }
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options) {
        update(c,m,new int[]{id},kind,Status.cached(c));
    }
    static boolean hasDataWidgets(Context c) {
        AppWidgetManager m=AppWidgetManager.getInstance(c);
        for(int k=0;k<NEW;k++) if(m.getAppWidgetIds(provider(c,k)).length>0) return true;
        return false;
    }
    static void updateAll(Context c,Status s) {
        AppWidgetManager m=AppWidgetManager.getInstance(c);
        for(int k=0;k<NEW;k++) update(c,m,m.getAppWidgetIds(provider(c,k)),k,s);
    }
    static void update(Context c,AppWidgetManager m,int[] ids,int k, Status s) {
        for(int id:ids) {
            Bundle opts=m.getAppWidgetOptions(id);
            int height=opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,0);
            int width=opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,0);
            m.updateAppWidget(id,render(c,k,s,width,height));
        }
    }
    private static RemoteViews layout(Context c, int layout){ return new RemoteViews(c.getPackageName(),layout); }
    private static void image(RemoteViews v,int id,String shape,int color) {
        v.setImageViewBitmap(id,icon(shape,color,false));
    }
    private static void click(Context c,RemoteViews v,int id,String path){
        v.setOnClickPendingIntent(id,OpenT3.action(c,path));
    }
    private static String age(String iso) {
        try {
            long mins=Math.max(0,(System.currentTimeMillis()-Instant.parse(iso).toEpochMilli())/60000);
            return mins<1?"now":mins<60?mins+"m":mins<1440?mins/60+"h":mins/1440+"d";
        } catch(DateTimeParseException ignored){ return ""; }
    }
    static String syncText(Status s) {
        if(s.offline) return "Offline";
        if(s.data==null) return "Syncing";
        return DateTimeFormatter.ofPattern(System.currentTimeMillis()-s.synced>86400000L?"MMM d":LiveSync.active()?"HH:mm:ss":"HH:mm", Locale.getDefault())
                .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(s.synced));
    }
    static String destination(Status status,String group){
        return OpenT3.thread(status.data, status.item(group,0));
    }
    static RemoteViews render(Context c,int k,Status s,int w,int h) {
        if(k==NEW) {
            RemoteViews tile=layout(c,R.layout.new_chat);
            image(tile,R.id.composeIcon,"plus",WHITE);
            if((w>0 && w<58)||(h>0 && h<48)) tile.setViewVisibility(R.id.composeLabel,View.GONE);
            click(c,tile,R.id.compose,OpenT3.NEW_CHAT);
            return tile;
        }
        RemoteViews card=layout(c,R.layout.widget);
        card.removeAllViews(R.id.body);
        String heading=names[k];
        if(k==RUNNING || k==INBOX) {
            int count=s.count(k==RUNNING?"running":"inbox");
            if(count>0) heading+="  ·  "+count;
        }
        card.setOnClickPendingIntent(R.id.icon,LiveSync.gallery(c));
        card.setTextViewText(R.id.heading,heading);
        String stamp=syncText(s);
        card.setTextViewText(R.id.sync,stamp);
        boolean live=LiveSync.active() && s.data!=null && !s.offline;
        // Launchers may reapply a new RemoteViews to the previous layout.
        // Reset conditional header values when going offline or leaving Live.
        card.setTextColor(R.id.sync,s.offline?WARNING:MUTED);
        card.setViewVisibility(R.id.sync,View.VISIBLE);
        card.setViewVisibility(R.id.indicator,View.GONE);
        card.setViewVisibility(R.id.heading,View.VISIBLE);
        if(k==RESUME) {
            card.setViewVisibility(R.id.sync,View.GONE);
            if(s.offline) card.setTextViewText(R.id.heading,"Offline");
            if(w>0 && w<142) card.setViewVisibility(R.id.heading,View.INVISIBLE);
        } else if(live && (w==0 || w>=255)) {
            image(card,R.id.indicator,"dot",BLUE);
            card.setContentDescription(R.id.indicator,"Live • 10 seconds");
            card.setViewVisibility(R.id.indicator,View.VISIBLE);
        } else if(w>0 && w<255 && live) {
            card.setViewVisibility(R.id.sync,View.GONE);
            image(card,R.id.indicator,"dot",BLUE);
            card.setContentDescription(R.id.indicator,"Live • "+stamp);
            card.setViewVisibility(R.id.indicator,View.VISIBLE);
        }
        image(card,R.id.refresh,"refresh",s.offline?WARNING:MUTED);
        card.setOnClickPendingIntent(R.id.refresh,refreshIntent(c));
        card.setOnClickPendingIntent(R.id.sync,refreshIntent(c));
        click(c,card,R.id.card,k==RESUME?destination(s,"recent"):OpenT3.HOME);
        if(s.data==null && k!=ACTIONS) {
            if(k==RESUME) {
                RemoteViews body=layout(c,R.layout.resume);
                body.setTextViewText(R.id.latest,s.offline?"Check Tailscale":"Connecting…");
                body.setTextViewText(R.id.latestMeta,"Tap to retry");
                compactResume(body,h);
                card.addView(R.id.body,body);
            } else {
                empty(c,card,s.offline?"Check Tailscale":"Connecting…","Tap to refresh","refresh",MUTED,h);
            }
            card.setOnClickPendingIntent(R.id.card,refreshIntent(c));
        } else if (k==OVERVIEW || k==ACTIONS) {
            RemoteViews strip=layout(c,R.layout.strip);
            strip.removeAllViews(R.id.strip);
            if(k==OVERVIEW) {
                cell(c,strip,"Running",s.count("running"),null,WHITE,destination(s,"running"),w,h);
                strip.addView(R.id.strip,layout(c,R.layout.rule));
                cell(c,strip,"Needs you",s.count("inbox"),null,WHITE,destination(s,"inbox"),w,h);
                strip.addView(R.id.strip,layout(c,R.layout.rule));
                cell(c,strip,"Done today",s.days()[6],null,WHITE,OpenT3.HOME,w,h);
            } else {
                cell(c,strip,"New",0,"plus",BLACK,OpenT3.NEW_CHAT,w,h);
                cell(c,strip,"Resume",0,"resume",WHITE,destination(s,"recent"),w,h);
                cell(c,strip,"Limits",0,"limits",WHITE,OpenT3.LIMITS,w,h);
                cell(c,strip,"Open T3",0,"home",WHITE,OpenT3.HOME,w,h);
            }
            card.addView(R.id.body,strip);
        } else if(k==WEEK) {
            RemoteViews week=layout(c,R.layout.week);
            int[] days=s.days();
            int total=0;
            StringBuilder desc=new StringBuilder("Completed runs, oldest to today");
            for(int day:days){total+=day;desc.append(", ").append(day);}
            week.setTextViewText(R.id.total,String.valueOf(total));
            week.setImageViewBitmap(R.id.chart,chart(days,s.data.optInt("weekday")));
            week.setContentDescription(R.id.chart,desc.toString());
            card.addView(R.id.body,week);
        } else if(k==RESUME) {
            RemoteViews body=layout(c,R.layout.resume);
            JSONObject r=s.item("recent",0);
            body.setTextViewText(R.id.latest,r==null?"Start a chat":r.optString("title"));
            body.setTextViewText(R.id.latestMeta,r==null?"T3 Code":r.optString("project"));
            compactResume(body,h);
            if(r==null) click(c,card,R.id.card,OpenT3.NEW_CHAT);
            card.addView(R.id.body,body);
        } else {
            String group=k==RUNNING?"running":k==INBOX?"inbox":"recent";
            if(s.count(group)==0) {
                String text=k==INBOX?"All caught up":k==RUNNING?"No threads running":"No recent chats";
                empty(c,card,text,k==INBOX?"No pending requests":"Tap to start a chat",k==INBOX?"check":"plus",MUTED,h);
                if(k!=INBOX) click(c,card,R.id.card,OpenT3.NEW_CHAT);
            } else {
                int limit=h<=0?3:Math.max(1,Math.min(3,(h-48)/40));
                for(int i=0;i<limit;i++){
                    JSONObject r=s.item(group,i);
                    if(r==null) break;
                    if(i>0) card.addView(R.id.body,layout(c,R.layout.divider));
                    RemoteViews row=layout(c,R.layout.row);
                    String state=r.optString("state");
                    int color;
                    switch(state) {
                        case "Running":case "Starting":case "Preparing":case "Queued": color=BLUE; break;
                        case "Question":case "Approval":case "Waiting": color=WARNING; break;
                        case "Failed": color=ERROR; break;
                        default:color=FAINT;
                    }
                    image(row,R.id.dot,"dot",color);
                    image(row,R.id.chevron,"right",FAINT);
                    row.setTextViewText(R.id.title,r.optString("title"));
                    row.setTextViewText(R.id.meta,state+"  ·  "+r.optString("project"));
                    row.setTextViewText(R.id.stamp,age(r.optString("changed")));
                    click(c,row,R.id.row,OpenT3.thread(s.data,r));
                    card.addView(R.id.body,row);
                }
            }
        }
        return card;
    }
    private static void compactResume(RemoteViews body,int height) {
        if(height>0 && height<118) body.setViewVisibility(R.id.latestMeta,View.GONE);
    }
    private static void cell(Context c,RemoteViews strip,String caption,int n,String symbol,int color,String path,int w,int h) {
        RemoteViews cell=layout(c,R.layout.cell);
        cell.setTextViewText(R.id.caption,caption);
        if(w>0 && w<255) cell.setTextViewTextSize(R.id.caption,android.util.TypedValue.COMPLEX_UNIT_SP,10);
        if(symbol==null) {
            cell.setViewVisibility(R.id.symbol,View.GONE);
            cell.setTextViewText(R.id.number,String.valueOf(n));
            cell.setTextColor(R.id.number,color);
            if(h>0 && h<114) cell.setTextViewTextSize(R.id.number,android.util.TypedValue.COMPLEX_UNIT_SP,24);
        } else {
            cell.setViewVisibility(R.id.number,View.GONE);
            cell.setImageViewBitmap(R.id.symbol,icon(symbol,color,true));
        }
        click(c,cell,R.id.cell,path);
        strip.addView(R.id.strip,cell);
    }
    private static void empty(Context c,RemoteViews card,String title,String detail,String symbol,int color,int h) {
        RemoteViews body=layout(c,R.layout.empty);
        image(body,R.id.emptyIcon,symbol,color);
        if(h>0 && h<133) body.setViewVisibility(R.id.emptyIcon,View.GONE);
        body.setTextViewText(R.id.emptyTitle,title);
        body.setTextViewText(R.id.emptyDetail,detail);
        card.addView(R.id.body,body);
    }
}
