package local.kenny.t3widgets;

import android.os.Handler;
import android.os.Looper;
import org.json.JSONException;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

/** One encrypted event stream to the user's own T3 machine over the system VPN. */
final class DeviceStream {
    interface Listener {
        void receive(String snapshot);
        void disconnected();
    }
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Listener listener;
    private volatile HttpsURLConnection socket;
    private volatile boolean closed;
    private static final ExecutorService IO=Executors.newCachedThreadPool();

    private final String host;
    final boolean credits,agent,limits;
    DeviceStream(Listener listener,String host,boolean credits,boolean agent,boolean limits) {
        this.host=host;
        this.listener=listener;
        this.credits=credits;
        this.agent=agent;
        this.limits=limits;
    }
    void open() { IO.execute(this::read); }
    void close() {
        closed=true;
        HttpsURLConnection old=socket;
        if(old!=null) IO.execute(old::disconnect);
    }
    private void read() {
        try {
            URL events=new URL(new URL(Mac.endpoint(host)),"events");
            HttpsURLConnection c=(HttpsURLConnection)events.openConnection();
            socket=c;
            if(closed) return;
            c.setConnectTimeout(7000);
            c.setReadTimeout(120000); // 90-second idle heartbeat plus network jitter.
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept","text/event-stream");
            c.setRequestProperty("Accept-Encoding","identity");
            c.setRequestProperty("X-T3-Widgets","1");
            c.setRequestProperty("X-T3-Stream","efficient");
            if(credits) c.setRequestProperty("X-T3-Credits","1");
            if(limits) c.setRequestProperty("X-T3-Limits","1");
            if(agent) c.setRequestProperty("X-T3-Agent","1");
            if(c.getResponseCode()!=200 || !"text/event-stream".equals(c.getContentType()))
                throw new IOException("Mac stream unavailable");
            try(InputStream input=new BufferedInputStream(c.getInputStream())) {
                while(!closed) {
                    String data=readEvent(input);
                    if(data==null) continue; // Keepalives need no work on the UI thread.
                    Status.parse(data);
                    main.post(()->{ if(!closed) listener.receive(data); });
                }
            }
        } catch(IOException | JSONException | SecurityException ignored) {
            // All transport failures are handled by the same bounded reconnect loop.
        } finally {
            if(socket!=null) socket.disconnect();
            socket=null;
            main.post(()->{ if(!closed) listener.disconnected(); });
        }
    }
    // The bridge emits single-line UTF-8 JSON records and comment heartbeats.
    // Bound each record before decoding, including a truncated final record.
    static String readEvent(InputStream in) throws IOException {
        ByteArrayOutputStream line=new ByteArrayOutputStream(2048);
        while(line.size()<=65536) {
            int ch=in.read();
            if(ch<0) throw new EOFException();
            if(ch=='\r') continue;
            if(ch!='\n') { line.write(ch); continue; }
            if(line.size()==0) continue;
            String value=line.toString(StandardCharsets.UTF_8.name());
            if(value.equals(": alive")) return null;
            if(value.startsWith("data: ")) return value.substring(6);
            throw new IOException("Unknown event");
        }
        throw new IOException("Oversized event");
    }
}
