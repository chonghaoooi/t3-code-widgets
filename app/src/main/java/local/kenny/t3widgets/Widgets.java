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
import org.json.JSONArray;
import java.util.List;
import java.util.ArrayList;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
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
    public static final class Workspace extends Widgets { public Workspace(){super(WORKSPACE);} }
    public static final class Models extends Widgets { public Models(){super(MODELS);} }
    public static final class Finished extends Widgets { public Finished(){super(FINISHED);} }
    public static final class Credits extends Widgets { public Credits(){super(CREDITS);} }
    public static final class Agent extends Widgets { public Agent(){super(AGENT);} }
    public static final class Usage extends Widgets { public Usage(){super(USAGE);} }
    public static final class Dashboard extends Widgets { public Dashboard(){super(DASHBOARD);} }
    static final Class<?>[] types={Overview.class,Running.class,Inbox.class,Recent.class,
                                  Week.class,Actions.class,Resume.class,NewChat.class,Workspace.class,Models.class,Finished.class,Credits.class,Agent.class,Dashboard.class,Usage.class};
    private static final String SYNC="local.kenny.t3widgets.SYNC";
    private static final int[][] pinned=new int[types.length][];
    private static final android.util.SparseArray<List<Object>> drawn=new android.util.SparseArray<>();
    private final int kind;
    Widgets(int kind){ this.kind=kind; }

    static ComponentName provider(Context c,int k){ return new ComponentName(c,types[k]); }
    static PendingIntent refreshIntent(Context c) {
        return PendingIntent.getBroadcast(c,0,new Intent(c,Overview.class).setAction(SYNC),PendingIntent.FLAG_IMMUTABLE);
    }
    @Override public void onReceive(Context c,Intent i) {
        super.onReceive(c,i);
        if(Mac.host(c)==null) return;
        if (SYNC.equals(i.getAction()) || (kind!=NEW && AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(i.getAction())
                && !LiveSync.active() && LiveSync.unlocked(c))) {
            PendingResult pending=goAsync();
            Status.refresh(c,()->{ if(pending!=null) pending.finish(); });
        }
    }
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        widgetsChanged(c);
        for(int id:ids) drawn.remove(id);
        update(c,m,ids,kind,Status.cached(c));
    }
    @Override public void onDeleted(Context c,int[] ids) {
        for(int id:ids) drawn.remove(id);
        widgetsChanged(c);
    }
    @Override public void onDisabled(Context c) { widgetsChanged(c); }
    private void widgetsChanged(Context c) {
        pinned[kind]=null;
        if(kind==AGENT && !wantsAgent(c)) Status.clearAgent();
        if(kind==NEW) return;
        RefreshJob.configure(c);
        LiveSync.consumersChanged();
    }
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options) {
        drawn.remove(id);
        updateOne(c,m,id,kind,Status.cached(c),options);
    }
    private static int[] ids(Context c,AppWidgetManager m,int k) {
        if(pinned[k]==null) pinned[k]=m.getAppWidgetIds(provider(c,k));
        return pinned[k];
    }
    // The launcher can change or restore widgets between Live sessions.
    static void resetSession() {
        java.util.Arrays.fill(pinned,null);
        drawn.clear();
    }
    static boolean hasDataWidgets(Context c) {
        AppWidgetManager m=AppWidgetManager.getInstance(c.getApplicationContext());
        for(int k=0;k<types.length;k++) if(k!=NEW && m.getAppWidgetIds(provider(c,k)).length>0) return true;
        return false;
    }
    static boolean wantsAgent(Context c) {
        return AppWidgetManager.getInstance(c.getApplicationContext())
                .getAppWidgetIds(provider(c,AGENT)).length>0;
    }
    static boolean wantsLimits(Context c) {
        AppWidgetManager m=AppWidgetManager.getInstance(c.getApplicationContext());
        return Status.galleryVisible() || m.getAppWidgetIds(provider(c,USAGE)).length>0
                || m.getAppWidgetIds(provider(c,DASHBOARD)).length>0;
    }
    static boolean wantsCredits(Context c) {
        return wantsLimits(c) || AppWidgetManager.getInstance(c.getApplicationContext())
                .getAppWidgetIds(provider(c,CREDITS)).length>0;
    }
    static boolean needsClock(Context c) {
        if(Status.galleryVisible()) return true;
        AppWidgetManager m=AppWidgetManager.getInstance(c.getApplicationContext());
        for(int k:new int[]{RECENT,FINISHED,RUNNING,INBOX,RESUME,WORKSPACE,DASHBOARD,USAGE})
            if(ids(c,m,k).length>0) return true;
        return false;
    }
    static void updateAll(Context c,Status s) {
        AppWidgetManager m=AppWidgetManager.getInstance(c.getApplicationContext());
        if(!LiveSync.active()) java.util.Arrays.fill(pinned,null);
        for(int k=0;k<types.length;k++) if(k!=NEW) update(c,m,ids(c,m,k),k,s);
    }
    static void update(Context c,AppWidgetManager m,int[] ids,int k, Status s) {
        for(int id:ids) updateOne(c,m,id,k,s,m.getAppWidgetOptions(id));
    }
    private static void updateOne(Context c,AppWidgetManager m,int id,int k,Status s,Bundle opts) {
        if(k!=NEW && Mac.host(c)==null) {
            RemoteViews prompt=layout(c,R.layout.connect_widget);
            prompt.setOnClickPendingIntent(R.id.card,LiveSync.gallery(c));
            m.updateAppWidget(id,prompt);
            drawn.remove(id);
            return;
        }
        boolean landscape=c.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        int minHeight=opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT);
        int maxHeight=opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,minHeight);
        int height=landscape && minHeight>0?minHeight:maxHeight;
        int width=opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH));
        List<Object> key=displayKey(c,k,s,width,height);
        if(key.equals(drawn.get(id))) return;
        m.updateAppWidget(id,render(c,k,s,width,height));
        drawn.put(id,key);
    }
    private static RemoteViews layout(Context c, int layout){ return new RemoteViews(c.getPackageName(),layout); }
    private static void image(RemoteViews v,int id,String shape,int color) {
        v.setImageViewBitmap(id,icon(shape,color,false));
    }
    private static void click(Context c,RemoteViews v,int id,String path){
        v.setOnClickPendingIntent(id,OpenT3.action(c,path));
    }
    static String age(String iso) {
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
    private static String headerStamp(Status s,int kind,int width) {
        if(s.offline) return "Offline";
        if(kind==RESUME || (width>0 && width<255) || LiveSync.connected()) return "";
        return syncText(s);
    }
    static String destination(Status status,String group){
        return OpenT3.thread(status.data, status.item(group,0));
    }
    private static String compactGroup(Status s,int kind) {
        if(kind==FINISHED) return "finished";
        return s.data.has("recentThreads")?"recentThreads":"recent";
    }
    private static boolean twoColumns(Context c,int kind,int width) {
        return (kind==RECENT || kind==AGENT)
                && width<204*Math.max(1f,c.getResources().getConfiguration().fontScale);
    }
    private static boolean detailed(int kind,int width,int height) {
        return kind==RECENT && width>=250 && height>=244;
    }
    private static int recentRowHeight(Context c) {
        return Math.round(47*Math.max(1,Math.min(1.35f,c.getResources().getConfiguration().fontScale)));
    }
    private static int compactLimit(Context c,int kind,int width,int height) {
        boolean recent=kind==RECENT;
        int available=(height<=0?(recent?208:148):height)-51;
        if(detailed(kind,width,height)) {
            if(android.os.Build.VERSION.SDK_INT>=31 && !(c instanceof Gallery)) return 8;
            return Math.min(8,available/recentRowHeight(c));
        }
        int row=recent?32:30;
        if(twoColumns(c,kind,width))
            row=Math.max(40,Math.round(30*c.getResources().getConfiguration().fontScale)+10);
        return Math.max(1,Math.min(recent?8:5,available/row));
    }
    private static boolean narrow(Context c,int width) {
        return width>0 && width<265*c.getResources().getConfiguration().fontScale;
    }
    // Compare what a widget displays before allocating bitmaps, building
    // RemoteViews or asking the launcher to redraw. Include tap destinations.
    static List<Object> displayKey(Context c,int k,Status s,int w,int h) {
        List<Object> key=new ArrayList<>();
        java.util.Collections.addAll(key,k,w,h,c.getResources().getConfiguration().fontScale);
        if(k==NEW) return key;
        if(k==USAGE) {
            new UsageView(c,s,w,h).addKey(key);
            return key;
        }
        if(k==DASHBOARD) {
            new DashboardView(c,s,w,h).addKey(key);
            return key;
        }
        if(k==CREDITS) {
            JSONObject credits=s.data==null?null:s.data.optJSONObject("codexCredits");
            String amount=creditAmount(credits);
            java.util.Collections.addAll(key,amount,creditStatus(s,credits,amount));
            return key;
        }
        key.add(headerStamp(s,k,w));
        if(s.data==null) return key;
        key.add(s.data.optString("environment"));
        if(k==AGENT) {
            key.add(s.data.optString("agent"));
            if(s.data.isNull("agent") && AgentView.showWeek(twoColumns(c,k,w),h,s))
                java.util.Collections.addAll(key,s.data.optString("week"),s.data.optInt("weekday"),s.data.optString("medianSeconds"));
            return key;
        }
        if(k==RECENT || k==FINISHED) {
            String group=compactGroup(s,k);
            key.add(s.data.has(group));
            int limit=compactLimit(c,k,w,h);
            for(int i=0;i<limit;i++) {
                JSONObject item=s.item(group,i);
                if(item==null) break;
                java.util.Collections.addAll(key,item.optString("id"),item.optString("title"),item.optString("state"));
                if(k==FINISHED || detailed(k,w,h) || showRecentAge(c,w))
                    key.add(age(item.optString(k==FINISHED?"ended":"changed")));
            }
            return key;
        }
        if(k==WEEK || k==MODELS || k==WORKSPACE) key.add(s.data.optString("week"));
        if(k==WEEK) {
            java.util.Collections.addAll(key,s.data.optInt("weekday"),s.data.optString("previous"));
        } else if(k==MODELS) {
            java.util.Collections.addAll(key,s.data.optString("models"),s.data.optString("medianSeconds"));
        } else {
            if(k!=RESUME && k!=ACTIONS)
                java.util.Collections.addAll(key,s.count("running"),s.count("inbox"),s.days()[6]);
            if(k==WORKSPACE) key.add(s.data.optString("failedToday"));
            if(k==OVERVIEW) java.util.Collections.addAll(key,destination(s,"running"),destination(s,"inbox"));
            List<JSONObject> rows=new ArrayList<>();
            if(k==OVERVIEW || k==WORKSPACE) rows=priorities(s,k==OVERVIEW?1:3);
            else {
                String group=k==INBOX?"inbox":k==RUNNING?"running":"recent";
                int limit=k==ACTIONS || k==RESUME?1:3;
                for(int i=0;i<limit && s.item(group,i)!=null;i++) rows.add(s.item(group,i));
            }
            for(JSONObject item:rows) {
                java.util.Collections.addAll(key,item.optString("id"),item.optString("title"),item.optString("state"),label(item));
                if(k==ACTIONS || k==OVERVIEW) continue;
                java.util.Collections.addAll(key,describe(item),stamp(item),item.optString("tools"),
                        item.optString("started"),item.optString("ended"));
            }
        }
        return key;
    }
    static RemoteViews render(Context c,int k,Status s,int w,int h) {
        if(k==USAGE) return new UsageView(c,s,w,h).render();
        if(k==DASHBOARD) return new DashboardView(c,s,w,h).render();
        if(k==NEW) {
            RemoteViews tile=layout(c,R.layout.new_chat);
            image(tile,R.id.composeIcon,"plus",WHITE);
            if((w>0 && w<58)||(h>0 && h<48)) tile.setViewVisibility(R.id.composeLabel,View.GONE);
            click(c,tile,R.id.compose,OpenT3.NEW_CHAT);
            return tile;
        }
        JSONObject agent=k==AGENT && s.data!=null?s.data.optJSONObject("agent"):null;
        RemoteViews card=layout(c,agent!=null?R.layout.agent:k==RECENT?R.layout.recent:R.layout.widget);
        if(k==RECENT) {
            card.setViewVisibility(R.id.recentList,View.GONE);
            card.setViewVisibility(R.id.body,View.VISIBLE);
        }
        if(agent==null) card.removeAllViews(R.id.body);
        if(k==CREDITS) {
            credits(c,card,s,w,h);
            return card;
        }
        boolean slim=twoColumns(c,k,w) && !detailed(k,w,h);
        String heading=agent==null?names[k]:agent.optString("title",names[k]);
        if(k==RECENT || k==AGENT) {
            // Restore these values explicitly when a launcher reuses the view after a resize.
            float density=c.getResources().getDisplayMetrics().density;
            int side=Math.round((slim?10:15)*density);
            card.setViewPadding(R.id.card,side,Math.round(6*density),side,Math.round(9*density));
            card.setViewVisibility(R.id.icon,slim?View.GONE:View.VISIBLE);
            if(detailed(k,w,h)) {
                card.setTextViewTextSize(R.id.heading,android.util.TypedValue.COMPLEX_UNIT_DIP,
                        Math.min(18,16*c.getResources().getConfiguration().fontScale));
            } else card.setTextViewTextSize(R.id.heading,android.util.TypedValue.COMPLEX_UNIT_SP,slim?13:14);
            if(slim) {
                float scale=c.getResources().getConfiguration().fontScale;
                if(k==RECENT && w<66+88*scale) heading="Recent";
                if(s.offline) heading="Offline";
            }
        }
        if(k==RUNNING || k==INBOX) {
            int count=s.count(k==RUNNING?"running":"inbox");
            if(count>0) heading+="  ·  "+count;
        }
        card.setOnClickPendingIntent(R.id.icon,LiveSync.gallery(c));
        card.setTextViewText(R.id.heading,heading);
        // Clear the offline message as well as its visibility when the host
        // reapplies a connected snapshot to an existing widget.
        String stamp=headerStamp(s,k,w);
        card.setTextViewText(R.id.sync,stamp);
        card.setTextColor(R.id.sync,s.offline?WARNING:MUTED);
        card.setViewVisibility(R.id.sync,slim || k==RESUME || stamp.isEmpty()?View.GONE:View.VISIBLE);
        if(k==RESUME && s.offline) card.setTextViewText(R.id.heading,"Offline");
        card.setViewVisibility(R.id.heading,k==RESUME && w>0 && w<142?View.INVISIBLE:View.VISIBLE);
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
            } else if(slim) {
                empty(c,card,s.offline?"Tailscale":"Syncing…",s.offline?"Tap to retry":"Tap to refresh","refresh",MUTED,h);
            } else {
                empty(c,card,s.offline?"Check Tailscale":"Connecting…","Tap to refresh","refresh",MUTED,h);
            }
            card.setOnClickPendingIntent(R.id.card,refreshIntent(c));
        } else if(k==AGENT) {
            if(agent!=null) AgentView.bind(c,card,s,agent,slim,w);
            else {
                if(AgentView.showWeek(slim,h,s)) AgentView.idle(c,card,s);
                else if(slim) empty(c,card,"Idle","Tap to start","plus",MUTED,h);
                else empty(c,card,"No agents running","Start a thread in T3 Code","plus",MUTED,h);
                click(c,card,R.id.card,OpenT3.NEW_CHAT);
            }
        } else if(k==RECENT || k==FINISHED) {
            compactThreads(c,card,s,k,w,h);
        } else if(k==WORKSPACE) {
            workspace(c,card,s,w,h);
        } else if(k==MODELS) {
            models(c,card,s,w,h);
        } else if (k==OVERVIEW || k==ACTIONS) {
            RemoteViews strip=layout(c,R.layout.strip);
            strip.removeAllViews(R.id.strip);
            if(k==OVERVIEW) {
                int metricHeight=h>=134?h-29:h;
                cell(c,strip,"Running",s.count("running"),null,WHITE,destination(s,"running"),w,metricHeight);
                strip.addView(R.id.strip,layout(c,R.layout.rule));
                cell(c,strip,"Needs you",s.count("inbox"),null,WHITE,destination(s,"inbox"),w,metricHeight);
                strip.addView(R.id.strip,layout(c,R.layout.rule));
                cell(c,strip,"Done today",s.days()[6],null,WHITE,OpenT3.HOME,w,metricHeight);
            } else {
                cell(c,strip,"New",0,"plus",BLACK,OpenT3.NEW_CHAT,w,h);
                cell(c,strip,"Resume",0,"resume",WHITE,destination(s,"recent"),w,h);
                cell(c,strip,"Limits",0,"limits",WHITE,OpenT3.LIMITS,w,h);
                cell(c,strip,"Open T3",0,"home",WHITE,OpenT3.HOME,w,h);
            }
            card.addView(R.id.body,strip);
            if(h>=(k==ACTIONS?143:134) && s.data!=null) {
                JSONObject first=k==ACTIONS?s.item("recent",0):priorities(s,1).stream().findFirst().orElse(null);
                if(first!=null) priority(c,card,s,first,k==ACTIONS);
            }
        } else if(k==WEEK) {
            RemoteViews week=layout(c,R.layout.week);
            int[] days=s.days();
            int total=0;
            StringBuilder desc=new StringBuilder("Completed runs, oldest to today");
            for(int day:days){total+=day;desc.append(", ").append(day);}
            week.setTextViewText(R.id.total,String.valueOf(total));
            if(h>0 && h<126) week.setViewVisibility(R.id.comparison,View.GONE);
            else week.setTextViewText(R.id.comparison,change(s,total));
            if(h>0 && h<114) week.setTextViewTextSize(R.id.total,android.util.TypedValue.COMPLEX_UNIT_SP,24);
            week.setImageViewBitmap(R.id.chart,chart(days,s.data.optInt("weekday")));
            week.setContentDescription(R.id.chart,desc.toString());
            card.addView(R.id.body,week);
        } else if(k==RESUME) {
            RemoteViews body=layout(c,R.layout.resume);
            JSONObject r=s.item("recent",0);
            body.setTextViewText(R.id.latest,r==null?"Start a chat":r.optString("title"));
            body.setTextViewText(R.id.latestMeta,r==null?"T3 Code":describe(r));
            if(r!=null && (h==0 || h>=137)) {
                body.setViewVisibility(R.id.latestState,View.VISIBLE);
                body.setTextViewText(R.id.latestState,label(r)+"  ·  "+stamp(r));
                body.setTextColor(R.id.latestState,tint(r));
            }
            compactResume(body,h);
            if(r==null) click(c,card,R.id.card,OpenT3.NEW_CHAT);
            card.addView(R.id.body,body);
        } else {
            String group=k==RUNNING?"running":"inbox";
            if(s.count(group)==0) {
                String text=k==INBOX?"All caught up":"No threads running";
                String detail=k==INBOX?s.count("running")+" running  ·  "+s.days()[6]+" completed today":"Tap to start a chat";
                empty(c,card,text,detail,k==INBOX?"check":"plus",MUTED,h);
                if(k!=INBOX) click(c,card,R.id.card,OpenT3.NEW_CHAT);
            } else {
                int available=h<=0?152:h-51;
                int limit=Math.max(1,Math.min(3,available/40));
                List<JSONObject> rows=new ArrayList<>();
                for(int i=0;i<limit && s.item(group,i)!=null;i++) rows.add(s.item(group,i));
                boolean single=rows.size()==1 && available>=122;
                rows(c,card,s,rows,available-(single?39:0),w);
                if(single) {
                    JSONObject r=rows.get(0);
                    RemoteViews action=layout(c,R.layout.thread_action);
                    action.setTextViewText(R.id.actionNote,s.days()[6]+" completed today");
                    String text=k==INBOX?("Question".equals(r.optString("state"))?"Reply":"Review request"):"Open thread";
                    action.setTextViewText(R.id.threadLink,text+"  ↗");
                    click(c,action,R.id.threadLink,OpenT3.thread(s.data,r));
                    card.addView(R.id.body,action);
                }
            }
        }
        return card;
    }

    static String creditAmount(JSONObject credits) {
        if(credits==null) return null;
        if(credits.optBoolean("unlimited")) return "Unlimited";
        String raw=credits.optString("balance","");
        if(!raw.matches("-?[0-9]{1,15}(?:[.][0-9]{1,24})?")) return null;
        BigDecimal amount=new BigDecimal(raw);
        DecimalFormat format=new DecimalFormat("#,##0.##");
        format.setRoundingMode(RoundingMode.HALF_UP);
        BigDecimal cent=new BigDecimal("0.01");
        if(amount.signum()!=0 && amount.abs().compareTo(cent)<0)
            return (amount.signum()<0?">-":"<")+format.format(cent);
        return format.format(amount);
    }
    private static String creditStatus(Status s,JSONObject credits,String value) {
        if(s.offline) return "Offline";
        if(s.data==null) return "Syncing";
        if(credits==null) return "Tap to refresh";
        if(credits.optBoolean("stale")) return "Saved";
        if(value==null) return "Unavailable";
        return LiveSync.connected()?"":syncText(s);
    }
    private static void credits(Context c,RemoteViews card,Status s,int width,int height) {
        JSONObject credits=s.data==null?null:s.data.optJSONObject("codexCredits");
        String value=creditAmount(credits);
        String state=creditStatus(s,credits,value);
        boolean warning=s.offline || (credits!=null && credits.optBoolean("stale"));
        int w=width==0?158:width;
        boolean small=w<105+49*c.getResources().getConfiguration().fontScale;
        card.setViewVisibility(R.id.icon,small?View.GONE:View.VISIBLE);
        card.setOnClickPendingIntent(R.id.icon,LiveSync.gallery(c));
        card.setTextViewText(R.id.heading,"Codex");
        card.setViewVisibility(R.id.sync,View.GONE);
        image(card,R.id.refresh,"refresh",warning?WARNING:MUTED);
        card.setOnClickPendingIntent(R.id.refresh,refreshIntent(c));
        RemoteViews body=layout(c,R.layout.credits);
        String number=value==null?"—":value;
        body.setTextViewText(R.id.creditAmount,number);
        // RemoteViews can be drawn before an autosizing TextView gets another
        // layout pass. Size the complete amount up front on narrow launchers.
        android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.BOLD));
        paint.setTextSize(100);
        paint.setLetterSpacing(-0.04f);
        paint.setFontFeatureSettings("tnum");
        float maxSize=height>0 && height<118?23:33;
        float size=Math.min(maxSize,100f*(w-33)/paint.measureText(number));
        body.setTextViewTextSize(R.id.creditAmount,android.util.TypedValue.COMPLEX_UNIT_DIP,Math.max(8,size));
        String caption=state.isEmpty()?"Credits left":value==null?state:"Credits · "+state;
        body.setTextViewText(R.id.creditLabel,caption);
        body.setTextColor(R.id.creditLabel,warning?WARNING:MUTED);
        body.setContentDescription(R.id.creditAmount,value==null?"Credit balance unavailable":value+" Codex credits left");
        card.addView(R.id.body,body);
        card.setOnClickPendingIntent(R.id.card,value==null?refreshIntent(c):OpenT3.action(c,OpenT3.LIMITS));
    }

    private static String statusIcon(String state) {
        switch(state) {
            case "Completed": return "check";
            case "Running": case "Starting": case "Preparing": return "progress";
            case "Question": return "input";
            case "Approval": return "alert";
            case "Queued": case "Waiting": return "clock";
            case "Failed": case "Cancelled": case "Interrupted": return "cross";
            default: return "clock";
        }
    }
    private static boolean showRecentAge(Context c,int width) {
        if(!twoColumns(c,RECENT,width)) return !narrow(c,width);
        return width>=38+94*c.getResources().getConfiguration().fontScale;
    }
    private static void compactThreads(Context c,RemoteViews card,Status s,int kind,int width,int height) {
        boolean recent=kind==RECENT;
        boolean rich=detailed(kind,width,height);
        boolean stacked=!rich && twoColumns(c,kind,width);
        String group=compactGroup(s,kind);
        if(s.item(group,0)==null) {
            RemoteViews note=layout(c,R.layout.note);
            String text=stacked?"No threads":recent?"No recent threads":s.data.has(group)?"No finished threads yet":"Tap to refresh";
            note.setTextViewText(R.id.note,text);
            card.addView(R.id.body,note);
            if(recent) click(c,card,R.id.card,OpenT3.NEW_CHAT);
            else if(!s.data.has(group)) card.setOnClickPendingIntent(R.id.card,refreshIntent(c));
            return;
        }
        // Preserve the full title width by placing the age beside the status on stacked rows.
        int limit=compactLimit(c,kind,width,height);
        boolean showAge=rich || showRecentAge(c,width);
        boolean scroll=rich && android.os.Build.VERSION.SDK_INT>=31 && !(c instanceof Gallery)
                && s.item(group,(height-51)/recentRowHeight(c))!=null;
        List<RemoteViews> items=new ArrayList<>();
        for(int i=0;i<limit;i++) {
            JSONObject item=s.item(group,i);
            if(item==null) break;
            if(i>0 && !scroll) card.addView(R.id.body,layout(c,stacked || rich?R.layout.stacked_divider:R.layout.divider));
            RemoteViews row=layout(c,rich?R.layout.recent_row:stacked?R.layout.stacked_row:R.layout.compact_row);
            row.setTextViewText(R.id.title,item.optString("title"));
            if(recent) {
                String state=item.optString("state");
                String label="Question".equals(state)?"Needs input":"Completed".equals(state)?"Finished":state;
                boolean showIcon=!stacked || width>=42+61*c.getResources().getConfiguration().fontScale;
                row.setViewVisibility(R.id.dot,showIcon?View.VISIBLE:View.GONE);
                if(rich) {
                    float scale=recentRowHeight(c)/47f;
                    row.setImageViewBitmap(R.id.dot,icon(statusIcon(state),tint(item),true));
                    row.setTextViewTextSize(R.id.title,android.util.TypedValue.COMPLEX_UNIT_DIP,15*scale);
                    row.setTextViewTextSize(R.id.rowState,android.util.TypedValue.COMPLEX_UNIT_DIP,12*scale);
                    row.setTextViewTextSize(R.id.stamp,android.util.TypedValue.COMPLEX_UNIT_DIP,12*scale);
                } else if(showIcon) image(row,R.id.dot,statusIcon(state),tint(item));
                row.setViewVisibility(R.id.rowState,View.VISIBLE);
                row.setTextViewText(R.id.rowState,label);
                row.setTextColor(R.id.rowState,tint(item));
                int ageId=stacked?R.id.stackedAge:R.id.stamp;
                row.setViewVisibility(ageId,showAge?View.VISIBLE:View.GONE);
                if(showAge) row.setTextViewText(ageId,age(item.optString("changed")));
            } else {
                image(row,R.id.dot,"check",MUTED);
                String age=age(item.optString("ended"));
                row.setTextViewText(R.id.stamp,age.isEmpty() || "now".equals(age)?age:age+" ago");
            }
            String path=OpenT3.thread(s.data,item);
            if(scroll) {
                row.setOnClickFillInIntent(R.id.row,new Intent().putExtra(OpenT3.RECENT_PATH,path));
                items.add(row);
            } else {
                click(c,row,R.id.row,path);
                card.addView(R.id.body,row);
            }
        }
        if(scroll && android.os.Build.VERSION.SDK_INT>=31) scrollingThreads(c,card,items,height);
    }

    @android.annotation.TargetApi(31)
    private static void scrollingThreads(Context c,RemoteViews card,List<RemoteViews> items,int height) {
        int space=height-51;
        int rows=space/recentRowHeight(c);
        float rowHeight=(space+1f)/rows-1;
        RemoteViews.RemoteCollectionItems.Builder builder=new RemoteViews.RemoteCollectionItems.Builder();
        for(int i=0;i<items.size();i++) {
            RemoteViews item=items.get(i);
            // The launcher supplies its own LayoutParams for the list item root.
            item.setViewLayoutHeight(R.id.recentDetails,rowHeight,android.util.TypedValue.COMPLEX_UNIT_DIP);
            builder.addItem(i,item);
        }
        card.setViewVisibility(R.id.body,View.GONE);
        card.setViewVisibility(R.id.recentList,View.VISIBLE);
        card.setPendingIntentTemplate(R.id.recentList,OpenT3.recentTemplate(c));
        card.setRemoteAdapter(R.id.recentList,builder.build());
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

    static int weekly(Status s) {
        int total=0;
        for(int count:s.days()) total+=count;
        return total;
    }
    private static String change(Status s,int total) {
        if(!s.data.has("previous")) return "";
        int delta=total-s.data.optInt("previous");
        return delta==0?"No change":(delta>0?"+":"")+delta+" vs prior 7d";
    }
    static String modelName(String name) {
        if(name==null || name.isEmpty() || "default".equalsIgnoreCase(name)) return "";
        String id=name.substring(name.lastIndexOf('/')+1);
        if(id.startsWith("gpt-") && id.length()>4) {
            int separator=id.indexOf('-',4);
            return "GPT-"+(separator<0?id.substring(4):id.substring(4,separator));
        }
        if(id.startsWith("claude-")) {
            String[] parts=id.substring(7).split("-");
            if(parts.length>=3 && !parts[0].isEmpty())
                return Character.toUpperCase(parts[0].charAt(0))+parts[0].substring(1)+" "+parts[1]+"."+parts[2];
        }
        return id;
    }
    static String duration(long seconds) {
        if(seconds<60) return seconds+"s";
        if(seconds<3600) return seconds/60+"m"+(seconds%60==0?"":" "+seconds%60+"s");
        return seconds/3600+"h "+(seconds/60)%60+"m";
    }
    private static String stamp(JSONObject r) {
        if(r.has("waiting")) {
            String elapsed=age(r.optString("waiting"));
            return "now".equals(elapsed)?"just now":elapsed+" wait";
        }
        if(!r.has("ended") && r.has("started")) return age(r.optString("started"));
        return age(r.optString("ended",r.optString("changed")));
    }
    private static String describe(JSONObject r) {
        String model=modelName(r.optString("model"));
        return r.optString("project")+(model.isEmpty()?"":"  ·  "+model);
    }
    private static String label(JSONObject r) {
        String state=r.optString("state");
        if("Running".equals(state) && !r.optString("phase").isEmpty()) return r.optString("phase");
        return "Completed".equals(state)?"Done":state;
    }
    private static int tint(JSONObject r) {
        switch(r.optString("state")) {
            case "Running":case "Starting":case "Preparing":case "Queued": return BLUE;
            case "Question":case "Approval":case "Waiting": return WARNING;
            case "Failed":return ERROR;
            default:return MUTED;
        }
    }
    static List<JSONObject> priorities(Status s,int limit) {
        List<JSONObject> result=new ArrayList<>();
        java.util.Set<String> seen=new java.util.HashSet<>();
        for(String key:new String[]{"inbox","running","recent"}) {
            for(int i=0;i<3 && result.size()<limit;i++) {
                JSONObject r=s.item(key,i);
                if(r!=null && seen.add(r.optString("id"))) result.add(r);
            }
        }
        return result;
    }
    private static void priority(Context c,RemoteViews card,Status s,JSONObject r,boolean shortcut) {
        RemoteViews v=layout(c,R.layout.priority);
        image(v,R.id.dot,statusIcon(r.optString("state")),tint(r));
        image(v,R.id.chevron,"right",FAINT);
        v.setTextViewText(R.id.reason,shortcut?"Latest":label(r));
        v.setTextColor(R.id.reason,shortcut?MUTED:tint(r));
        v.setTextViewText(R.id.title,r.optString("title"));
        click(c,v,R.id.priority,OpenT3.thread(s.data,r));
        card.addView(R.id.body,v);
    }
    private static void rows(Context c,RemoteViews card,Status s,List<JSONObject> items,int available,int width) {
        if(items.isEmpty()) return;
        int height=available/items.size();
        int i=0;
        for(JSONObject r:items) {
            if(i++>0) card.addView(R.id.body,layout(c,R.layout.divider));
            RemoteViews row=layout(c,R.layout.row);
            int color=tint(r);
            image(row,R.id.dot,statusIcon(r.optString("state")),color);
            row.setTextViewText(R.id.title,r.optString("title"));
            row.setTextViewText(R.id.stamp,stamp(r));
            row.setTextViewText(R.id.rowState,label(r));
            row.setTextColor(R.id.rowState,color);
            String info=describe(r);
            String tools=r.optInt("tools")+(r.optInt("tools")==1?" tool call":" tool calls");
            if(height>=68 && r.has("tools")) {
                row.setViewVisibility(R.id.extra,View.VISIBLE);
                String extra=tools;
                try {
                    if(r.has("ended") && r.has("started")) {
                        long span=Instant.parse(r.getString("ended")).getEpochSecond()-Instant.parse(r.getString("started")).getEpochSecond();
                        if(span>=0) extra+="  ·  "+duration(span)+" runtime";
                    }
                } catch(DateTimeParseException | org.json.JSONException ignored) {}
                row.setTextViewText(R.id.extra,extra);
            } else if(r.optInt("tools")>0 && width>=290) {
                info+="  ·  "+r.optInt("tools")+(r.optInt("tools")==1?" call":" calls");
            }
            if(height>=91) row.setInt(R.id.title,"setMaxLines",2);
            row.setTextViewText(R.id.meta,info);
            click(c,row,R.id.row,OpenT3.thread(s.data,r));
            card.addView(R.id.body,row);
        }
    }
    private static void workspace(Context c,RemoteViews card,Status s,int w,int h) {
        if(h==0) h=316;
        RemoteViews bar=layout(c,R.layout.metrics);
        bar.removeAllViews(R.id.strip);
        boolean narrow=w>0 && w<290;
        cell(c,bar,narrow?"Active":"Running",s.count("running"),null,WHITE,destination(s,"running"),w,100);
        bar.addView(R.id.strip,layout(c,R.layout.rule));
        cell(c,bar,narrow?"Inbox":"Needs you",s.count("inbox"),null,s.count("inbox")>0?WARNING:WHITE,destination(s,"inbox"),w,100);
        bar.addView(R.id.strip,layout(c,R.layout.rule));
        cell(c,bar,narrow?"Done":"Done today",s.days()[6],null,WHITE,OpenT3.HOME,w,100);
        if(!narrow && s.data.has("failedToday")) {
            bar.addView(R.id.strip,layout(c,R.layout.rule));
            int failed=s.data.optInt("failedToday");
            cell(c,bar,"Failed",failed,null,failed>0?ERROR:WHITE,OpenT3.HOME,w,100);
        }
        card.addView(R.id.body,bar);
        boolean footer=h>=226;
        int space=h-51-64-(footer?42:0);
        int limit=Math.max(1,Math.min(3,space/43));
        List<JSONObject> items=priorities(s,limit);
        if(items.isEmpty()) {
            RemoteViews note=layout(c,R.layout.note);
            note.setTextViewText(R.id.note,"No recent threads");
            card.addView(R.id.body,note);
        } else rows(c,card,s,items,space,w);
        if(footer) {
            RemoteViews bottom=layout(c,R.layout.bottom);
            int total=weekly(s);
            bottom.setTextViewText(R.id.weekCount,total+(total==1?" run done":" runs done"));
            bottom.setImageViewBitmap(R.id.miniChart,trend(s.days()));
            bottom.setContentDescription(R.id.miniChart,"Daily completions "+java.util.Arrays.toString(s.days()));
            if(w>0 && w<265) bottom.setViewVisibility(R.id.miniChart,View.GONE);
            click(c,bottom,R.id.create,OpenT3.NEW_CHAT);
            card.addView(R.id.body,bottom);
        }
    }
    private static void models(Context c,RemoteViews card,Status s,int w,int h) {
        int total=weekly(s);
        JSONArray models=s.data.optJSONArray("models");
        if(models==null || total==0 || models.length()==0) {
            empty(c,card,models==null?"Update the Mac feed":"No completed runs","Last 7 days","limits",MUTED,h);
        } else {
            int limit=Math.max(1,Math.min(models.length(),((h==0?204:h)-76)/37));
            for(int i=0;i<limit;i++) {
                JSONObject model=models.optJSONObject(i);
                if(model==null) continue;
                String id=model.optString("model");
                String name=modelName(id);
                if(id.startsWith("gpt-") && id.indexOf('-',4)>0) {
                    String variant=id.substring(id.indexOf('-',4)+1);
                    if(!variant.isEmpty()) name+=" "+Character.toUpperCase(variant.charAt(0))+variant.substring(1);
                }
                int count=model.optInt("runs");
                RemoteViews v=layout(c,R.layout.model);
                v.setTextViewText(R.id.model,name.isEmpty()?"Default":name);
                v.setTextViewText(R.id.modelRuns,count+"  ·  "+Math.round(100f*count/total)+"%");
                v.setImageViewBitmap(R.id.modelShare,share(count,total,i==0?BLUE:i==1?WHITE:MUTED));
                card.addView(R.id.body,v);
            }
            RemoteViews note=layout(c,R.layout.note);
            String summary=total+" completed in 7d";
            if(w>=290 && !s.data.isNull("medianSeconds")) summary+="   ·   "+duration(s.data.optLong("medianSeconds"))+" median";
            note.setTextViewText(R.id.note,summary);
            card.addView(R.id.body,note);
        }
        click(c,card,R.id.card,OpenT3.LIMITS);
    }
}
