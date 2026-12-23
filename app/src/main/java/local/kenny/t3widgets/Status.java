package local.kenny.t3widgets;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import javax.net.ssl.HttpsURLConnection;

/** One small private snapshot for all providers. */
final class Status {
    final JSONObject data;
    final long synced;
    final boolean offline;

    Status(JSONObject data, long synced, boolean offline) {
        this.data=data; this.synced=synced; this.offline=offline;
    }
    int count(String group) {
        return data==null?0:data.optJSONObject("counts").optInt(group);
    }
    JSONObject item(String group, int index) {
        JSONArray items=data==null?null:data.optJSONArray(group);
        return items==null?null:items.optJSONObject(index);
    }
    int[] days() {
        int[] values=new int[7];
        if(data!=null) for(int i=0;i<7;i++) values[i]=data.optJSONArray("week").optInt(i);
        return values;
    }
    static JSONObject parse(String body) throws JSONException {
        JSONObject json=new JSONObject(body);
        if(json.getInt("version")!=1 || json.getString("environment").isEmpty()
                || json.getJSONArray("week").length()!=7 || json.getInt("weekday")<0 || json.getInt("weekday")>6)
            throw new JSONException("Unexpected snapshot format");
        for (String group:new String[]{"running","inbox","recent"}) {
            JSONArray items=json.getJSONArray(group);
            if(items.length()!=Math.min(3,json.getJSONObject("counts").getInt(group)))
                throw new JSONException("Incomplete list");
            for(int i=0;i<items.length();i++) items.getJSONObject(i).getString("id");
        }
        // A cached snapshot or an older Mac may lack the compact lists.
        for(String group:new String[]{"finished","recentThreads"}) {
            if(!json.has(group)) continue;
            boolean recent=group.equals("recentThreads");
            JSONArray items=json.getJSONArray(group);
            if(items.length()!=Math.min(recent?8:5,json.getJSONObject("counts").getInt(group)))
                throw new JSONException("Incomplete "+group+" list");
            for(int i=0;i<items.length();i++) {
                JSONObject item=items.getJSONObject(i);
                item.getString("id");
                item.getString("title");
                item.getString(recent?"changed":"ended");
                if(recent) item.getString("state");
            }
        }
        return json;
    }
    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("snapshot", Context.MODE_PRIVATE);
    }
    // The stream validates on its worker thread. Reuse the read-only result
    // for cache lookups, clock ticks and all widget instances.
    private static String decodedBody;
    private static JSONObject decoded;
    static synchronized JSONObject decode(String body) throws JSONException {
        if(!body.equals(decodedBody)) {
            decoded=parse(body);
            decodedBody=body;
        }
        return decoded;
    }
    // The optional timeline lives in RAM only. Keep it out of the normal
    // disk cache and discard it when the last Agent widget is removed.
    private static JSONObject withAgent;
    static void clearAgent() { withAgent=null; }
    static Status cached(Context ctx) {
        if(Mac.host(ctx)==null) return new Status(null,0,false);
        SharedPreferences p=prefs(ctx);
        JSONObject data=withAgent;
        if(data==null) try { data=decode(p.getString("json","")); } catch(JSONException ignored) { }
        return new Status(data, p.getLong("at",0),p.getBoolean("failed",false));
    }
    static String fetch(String host,boolean credits,boolean agent,boolean limits) throws IOException, JSONException {
        HttpsURLConnection con=(HttpsURLConnection)new URL(Mac.endpoint(host)).openConnection();
        con.setConnectTimeout(3200);
        con.setReadTimeout(3200);
        con.setInstanceFollowRedirects(false);
        con.setRequestProperty("X-T3-Widgets","1");
        if(credits) con.setRequestProperty("X-T3-Credits","1");
        if(limits) con.setRequestProperty("X-T3-Limits","1");
        if(agent) con.setRequestProperty("X-T3-Agent","1");
        con.setUseCaches(false);
        try {
            int code=con.getResponseCode();
            if(code==403) throw new SecurityException("Different Tailscale account");
            if(code!=200) throw new IOException("Unavailable");
            try(InputStream input=con.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] buffer=new byte[4096];
                int n;
                while((n=input.read(buffer))!=-1) {
                    out.write(buffer,0,n);
                    if(out.size()>65536) throw new IOException("Oversized snapshot");
                }
                String body=new String(out.toByteArray(),StandardCharsets.UTF_8);
                parse(body);
                return body;
            }
        } finally { con.disconnect(); }
    }

    // Gallery only subscribes while it is visible. All listeners and the live
    // stream share the same coalesced request and the same published snapshot.
    interface Listener { void show(Status status); }
    private static Listener gallery;
    static void subscribe(Listener listener) { gallery=listener; }
    static void unsubscribe(Listener listener) { if(gallery==listener) gallery=null; }
    static boolean galleryVisible() { return gallery!=null; }
    static void publish(Context c) {
        Status status=cached(c);
        Widgets.updateAll(c,status);
        if(gallery!=null) gallery.show(status);
    }

    // Serialize writes on the main thread. A slow manual request must never
    // overwrite an event that arrived while that request was in flight.
    private static long revision;
    static void accept(Context c,String data) {
        revision++;
        SharedPreferences p=prefs(c);
        try {
            JSONObject received=decode(data);
            withAgent=null;
            if(received.has("agent")) {
                if(Widgets.wantsAgent(c)) withAgent=received;
                JSONObject publicStatus=new JSONObject(data);
                publicStatus.remove("agent");
                data=publicStatus.toString();
            }
        } catch(JSONException invalid) { return; }
        long now=System.currentTimeMillis();
        if(!LiveSync.connected() || p.getBoolean("failed",false) || !data.equals(p.getString("json",null))
                || now-p.getLong("at",0)>=60000) {
            p.edit().putString("json",data).putLong("at",now).putBoolean("failed",false).apply();
        }
        publish(c);
    }
    static void disconnected(Context c) {
        revision++;
        if(!prefs(c).getBoolean("failed",false)) {
            prefs(c).edit().putBoolean("failed",true).apply();
            publish(c);
        }
    }
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static List<Runnable> callbacks=new ArrayList<>();

    // Only switch after the candidate Mac has returned a valid snapshot.
    // Invalidate pending reads so an old response can never restore a previous Mac.
    static void changeMac(Context c,String host,String snapshot) {
        if(host!=null) Mac.endpoint(host);
        revision++;
        List<Runnable> previous=callbacks;
        callbacks=new ArrayList<>();
        withAgent=null;
        decoded=null;
        decodedBody=null;
        prefs(c).edit().clear().putBoolean("live",LiveSync.enabled(c)).putString(Mac.PREF,host).apply();
        Widgets.resetSession();
        LiveSync.macChanged();
        RefreshJob.configure(c);
        if(host!=null && snapshot!=null) accept(c,snapshot);
        else publish(c);
        for(Runnable callback:previous) callback.run();
    }
    static void refresh(Context c,Runnable done) {
        Context ctx=c.getApplicationContext();
        String host=Mac.host(ctx);
        if(host==null) { done.run(); return; }
        List<Runnable> request=callbacks;
        callbacks.add(done);
        if(callbacks.size()!=1) return;
        long start=revision;
        boolean credits=Widgets.wantsCredits(ctx), agent=Widgets.wantsAgent(ctx), limits=Widgets.wantsLimits(ctx);
        IO.execute(()->{
            String response=null;
            try { response=fetch(host,credits,agent,limits); }
            catch(IOException | JSONException | SecurityException ignored) {}
            String result=response;
            new Handler(Looper.getMainLooper()).post(()->{
                if(request!=callbacks) return;
                List<Runnable> completed=new ArrayList<>(callbacks);
                callbacks.clear();
                try {
                    if(start!=revision || (result==null && LiveSync.connected())) publish(ctx);
                    else if(result!=null) accept(ctx,result);
                    else { prefs(ctx).edit().putBoolean("failed",true).apply(); publish(ctx); }
                } finally { for(Runnable r:completed) r.run(); }
            });
        });
    }
}
