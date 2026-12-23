package local.kenny.t3widgets;

import static local.kenny.t3widgets.Artwork.*;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;

/** A single run, oldest update first. Only the app can choose the thread destination. */
final class AgentView {
    static boolean showWeek(boolean slim,int height,Status s) {
        return !slim && height>=288 && Widgets.weekly(s)>0;
    }

    static void idle(Context c,RemoteViews card,Status s) {
        RemoteViews body=new RemoteViews(c.getPackageName(),R.layout.agent_idle);
        int total=Widgets.weekly(s);
        card.setTextViewText(R.id.heading,"No active agent");
        body.setTextViewText(R.id.total,total+(total==1?" run":" runs"));
        body.setTextViewText(R.id.median,s.data.isNull("medianSeconds")?"Completed":
                Widgets.duration(s.data.optLong("medianSeconds"))+" median runtime");
        body.setImageViewBitmap(R.id.chart,chart(s.days(),s.data.optInt("weekday")));
        body.setContentDescription(R.id.chart,"Completed runs, oldest to today, "+java.util.Arrays.toString(s.days()));
        body.setOnClickPendingIntent(R.id.create,OpenT3.action(c,OpenT3.NEW_CHAT));
        card.addView(R.id.body,body);
    }

    static void bind(Context c,RemoteViews card,Status s,JSONObject agent,boolean slim,int width) {
        PendingIntent open=OpenT3.action(c,OpenT3.thread(s.data,agent));
        card.setOnClickPendingIntent(R.id.card,open);
        String state=agent.optString("state","Running");
        String phase=agent.optString("phase");
        boolean done="Completed".equals(state);
        boolean waiting="Question".equals(state) || "Approval".equals(state) || "Waiting".equals(state);
        int color=done?MUTED:waiting?WARNING:"Failed".equals(state)?ERROR:BLUE;
        String caption=done?"Finished":"Question".equals(state)?"Needs input":state;
        // Give the status priority over the model and the shortcut on a narrow home screen.
        float scale=c.getResources().getConfiguration().fontScale;
        card.setViewVisibility(R.id.agentIcon,slim && width<42+70*scale?View.GONE:View.VISIBLE);
        card.setViewVisibility(R.id.agentOpen,slim && width<68+70*scale?View.GONE:View.VISIBLE);
        card.setTextViewTextSize(R.id.agentState,TypedValue.COMPLEX_UNIT_SP,slim?11:12);
        card.setTextViewTextSize(R.id.latestUpdate,TypedValue.COMPLEX_UNIT_SP,slim?13:14);
        card.setImageViewBitmap(R.id.agentIcon,icon(done?"check":waiting?"input":"progress",color,false));
        card.setImageViewBitmap(R.id.agentOpen,icon("resume",MUTED,false));
        card.setTextViewText(R.id.agentState,caption);
        card.setTextColor(R.id.agentState,color);
        String model=Widgets.modelName(agent.optString("model"));
        card.setTextViewText(R.id.agentMeta,slim?"":phase.isEmpty()?model:phase+(model.isEmpty()?"":"  ·  "+model));
        JSONArray lines=agent.optJSONArray("lines");
        if(lines!=null && lines.length()>0 && Build.VERSION.SDK_INT>=31) {
            collection(c,card,open,lines,slim);
        } else {
            String latest=done?"Open the thread for details":waiting?"Waiting for your response":"Waiting for the first update…";
            if(lines!=null) for(int i=lines.length()-1;i>=0;i--) {
                JSONObject line=lines.optJSONObject(i);
                if(line==null) continue;
                if(line.has("text")) { latest=line.optString("text"); break; }
                if(i==lines.length()-1) latest=line.optString("activity",latest);
            }
            card.setViewVisibility(R.id.updates,View.GONE);
            card.setViewVisibility(R.id.latestUpdate,View.VISIBLE);
            card.setTextViewText(R.id.latestUpdate,latest);
        }
    }

    @android.annotation.TargetApi(31)
    private static void collection(Context c,RemoteViews card,PendingIntent open,JSONArray lines,boolean slim) {
        RemoteViews.RemoteCollectionItems.Builder rows=new RemoteViews.RemoteCollectionItems.Builder();
        for(int i=0;i<lines.length();i++) {
            JSONObject line=lines.optJSONObject(i);
            if(line==null) continue;
            boolean activity=line.has("activity");
            RemoteViews row=new RemoteViews(c.getPackageName(),R.layout.agent_line);
            row.setViewVisibility(R.id.activityIcon,activity && !slim?View.VISIBLE:View.GONE);
            if(activity && !slim) row.setImageViewBitmap(R.id.activityIcon,icon("hammer",FAINT,false));
            row.setTextViewText(R.id.updateText,line.optString(activity?"activity":"text"));
            row.setTextColor(R.id.updateText,activity?MUTED:WHITE);
            row.setTextViewTextSize(R.id.updateText,TypedValue.COMPLEX_UNIT_SP,(activity?12:14)-(slim?1:0));
            row.setOnClickFillInIntent(R.id.updateText,new Intent());
            rows.addItem(i,row);
        }
        card.setViewVisibility(R.id.latestUpdate,View.GONE);
        card.setViewVisibility(R.id.updates,View.VISIBLE);
        card.setPendingIntentTemplate(R.id.updates,open);
        card.setRemoteAdapter(R.id.updates,rows.build());
    }
}
