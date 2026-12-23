package local.kenny.t3widgets;

import android.content.Context;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only an owner-approved machine name is persisted. Paths and ports are fixed here. */
final class Mac {
    static final String PREF="macHost";
    private static final String LABEL="[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";
    private static final String DNS=LABEL+"\\."+LABEL+"\\.ts\\.net";
    private static final Pattern ADDRESS=Pattern.compile(
            "(?:https://)?("+DNS+")\\.?(?::9453)?(?:/|/connect/?|/t3-widgets\\.apk)?");
    private static final Pattern LINK=Pattern.compile("t3widgets://connect/("+DNS+")");

    static String address(String text) { return match(ADDRESS,text); }
    static String link(String text) { return match(LINK,text); }
    private static String match(Pattern pattern,String text) {
        if(text==null || text.length()>256) return null;
        Matcher m=pattern.matcher(text.trim().toLowerCase(Locale.ROOT));
        return m.matches()?m.group(1):null;
    }
    static String host(Context c) { return Status.prefs(c).getString(PREF,null); }
    static String endpoint(String host) {
        if(host==null || !host.equals(address(host))) throw new IllegalArgumentException("Invalid Mac");
        return "https://"+host+":9453/v1/status";
    }
}
