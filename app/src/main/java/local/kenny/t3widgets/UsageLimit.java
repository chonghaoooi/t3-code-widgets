package local.kenny.t3widgets;

import static local.kenny.t3widgets.Artwork.*;
import org.json.JSONObject;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Shared validation and formatting for the two widgets that show provider limits. */
final class UsageLimit {
    static JSONObject window(JSONObject limits,String provider) {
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
    static String resetLabel(JSONObject window, boolean longLabel) {
        String kind="weekly".equals(window.optString("kind"))?"Weekly":"Session";
        if(window.has("savedAt")) {
            return kind+" · Saved "+DateTimeFormatter.ofPattern("HH:mm",Locale.ENGLISH)
                    .withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(window.optLong("savedAt")));
        }
        long reset=window.optLong("reset");
        if(reset==0) return kind;
        String time=DateTimeFormatter.ofPattern("EEE HH:mm",Locale.ENGLISH)
                .withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(reset));
        return kind+(longLabel?" · Resets ":" · ")+time;
    }
    static int color(JSONObject window) {
        if(window==null || window.has("savedAt")) return MUTED;
        double left=window.optDouble("left");
        return left<=5?ERROR:left<=20?WARNING:WHITE;
    }
    static String percent(JSONObject window) {
        if(window==null) return "—";
        double left=window.optDouble("left");
        return (left>0 && left<1?"<1":Integer.toString((int)left))+"%";
    }
}
