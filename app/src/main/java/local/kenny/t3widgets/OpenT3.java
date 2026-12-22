package local.kenny.t3widgets;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import org.json.JSONObject;

/** Narrow, explicit intents prevent token or thread links reaching unrelated apps. */
public final class OpenT3 extends Activity {
    private static final String PACKAGE = "com.t3tools.t3code";
    static final String NEW_CHAT = "new", LIMITS = "settings/usage?tab=limits", HOME = "home";
    static final String STORE = "https://play.google.com/store/apps/details?id=" + PACKAGE;
    static String thread(JSONObject status, JSONObject item) {
        if (item==null || status==null || item.optString("id").isEmpty()) return HOME;
        return "threads/" + Uri.encode(status.optString("environment")) + "/" + Uri.encode(item.optString("id"));
    }
    static PendingIntent action(Context ctx, String path) {
        Intent i = new Intent(ctx, OpenT3.class).setData(Uri.parse("t3widget://open/"+path));
        return PendingIntent.getActivity(ctx,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static String installed(Context c) {
        for(String suffix : new String[]{"", ".preview", ".dev"}) {
            if(c.getPackageManager().getLaunchIntentForPackage(PACKAGE+suffix)!=null) return PACKAGE+suffix;
        }
        return null;
    }
    static void launch(Context ctx, String path) {
        String pkg = installed(ctx);
        if(pkg!=null) {
            String scheme = pkg.equals(PACKAGE)?"t3code":"t3code-"+pkg.substring(PACKAGE.length()+1);
            try {
                if(!HOME.equals(path)) {
                    ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(scheme+"://"+path))
                            .setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return;
                }
            } catch(ActivityNotFoundException ignored) { }
            Intent main = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
            if(main!=null) { ctx.startActivity(main); return; }
        }
        try {
            ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(STORE)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch(ActivityNotFoundException ignored) {
            Toast.makeText(ctx,"Install T3 Code from Google Play",Toast.LENGTH_LONG).show();
        }
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        String prefix = "t3widget://open/";
        String data = getIntent().getDataString();
        if(data!=null && data.startsWith(prefix)) launch(this,data.substring(prefix.length()));
        finish();
    }
}
