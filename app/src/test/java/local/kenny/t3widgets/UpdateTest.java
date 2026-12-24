package local.kenny.t3widgets;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.widget.Switch;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="en-rUS-w390dp-h844dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UpdateTest {
    private static final String BASE="https://github.com/chonghaoooi/t3-code-widgets/releases";
    private final Context c=RuntimeEnvironment.getApplication();

    public static class Screen extends WidgetSettings {
        int requests;
        boolean official=true;
        CompletableFuture<GitHubRelease> response;
        @Override CompletableFuture<GitHubRelease> lookup() {
            requests++;
            return response=new CompletableFuture<>();
        }
        @Override boolean officialBuild() { return official; }
        String label(int id) { return ((TextView)findViewById(id)).getText().toString(); }
        void check() { findViewById(R.id.checkUpdates).performClick(); }
        void finishCheck(GitHubRelease release) {
            response.complete(release);
            shadowOf(Looper.getMainLooper()).idle();
        }
    }

    private JSONObject release(String tag) throws Exception {
        JSONObject apk=new JSONObject().put("name","T3-Widgets.apk").put("size",935000).put("state","uploaded")
                .put("browser_download_url",BASE+"/download/"+tag+"/T3-Widgets.apk");
        return new JSONObject().put("tag_name",tag).put("draft",false).put("prerelease",false)
                .put("assets",new JSONArray().put(new JSONObject().put("name","T3-Widgets-Mac.zip")).put(apk));
    }

    @Test public void comparesNumbersAndIgnoresMissingPatch() throws Exception {
        GitHubRelease ten=GitHubRelease.parse(release("v1.10").toString());
        assertTrue(ten.compareToInstalled("1.9")>0);
        assertTrue(ten.compareToInstalled("1.11")<0);
        assertEquals(0,ten.compareToInstalled("1.10.0"));
        assertTrue(GitHubRelease.parse(release("1.10.1").toString()).compareToInstalled("1.10")>0);
        assertTrue(GitHubRelease.parse(release("v2.0").toString()).compareToInstalled("1.99.9")>0);
        assertThrows(IOException.class,()->ten.compareToInstalled("unknown"));
    }

    @Test public void acceptsOnlyStableTagsAndExactUploadedReleaseApk() throws Exception {
        for(String tag:new String[]{"v1.2-rc1","../untrusted","2.0.1/","v1..0","v999999999999.0","latest"})
            assertThrows(IOException.class,()->GitHubRelease.parse(release(tag).toString()));
        for(String flag:new String[]{"draft","prerelease"}) {
            assertThrows(IOException.class,()->GitHubRelease.parse(release("v1.15").put(flag,true).toString()));
            JSONObject invalid=release("v1.15");
            invalid.remove(flag);
            assertThrows(IOException.class,()->GitHubRelease.parse(invalid.toString()));
        }
        assertThrows(IOException.class,()->GitHubRelease.parse("<html>oops</html>"));
        JSONObject data=release("v2.0");
        for(String url:new String[]{"https://example.org/T3-Widgets.apk",BASE+"/download/v1.10/T3-Widgets.apk",
                BASE+"/latest/download/T3-Widgets.apk",BASE+"/download/v2.0/T3-Widgets.apk?redirect=true"}) {
            data.getJSONArray("assets").getJSONObject(1).put("browser_download_url",url);
            assertNull(GitHubRelease.parse(data.toString()).download);
        }
        for(String key:new String[]{"size","state","name","browser_download_url"}) {
            data=release("v2.0");
            data.getJSONArray("assets").getJSONObject(1).remove(key);
            assertNull(GitHubRelease.parse(data.toString()).download);
        }
    }

    @Test public void settingsFromGalleryOrSetupNeverChecksAutomatically() throws Exception {
        ConnectMac setup=Robolectric.buildActivity(ConnectMac.class).create().get();
        setup.findViewById(R.id.settingsButton).performClick();
        assertEquals(WidgetSettings.class.getName(),shadowOf(setup).getNextStartedActivity().getComponent().getClassName());
        Screen settings=Robolectric.buildActivity(Screen.class).setup().get();
        assertEquals(0,settings.requests);
        assertEquals(View.GONE,settings.findViewById(R.id.widgetOptions).getVisibility());
        assertTrue(settings.label(R.id.installedVersion).contains(GitHubRelease.installedVersion(c)));
        assertNull(Mac.host(c));
        Status.prefs(c).edit().putString(Mac.PREF,"studio.example.ts.net").apply();
        Gallery gallery=Robolectric.buildActivity(Gallery.class).create().get();
        gallery.findViewById(R.id.settingsButton).performClick();
        assertEquals(WidgetSettings.class.getName(),shadowOf(gallery).getNextStartedActivity().getComponent().getClassName());
    }

    @Test public void newerVersionNeedsSecondTapAndOpensPinnedAsset() throws Exception {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        Status.prefs(c).edit().putString(Mac.PREF,"studio.example.ts.net").apply();
        Screen a=Robolectric.buildActivity(Screen.class).setup().get();
        draw(a,"settings");
        assertEquals(0,a.requests);
        a.check();
        assertEquals(1,a.requests);
        assertFalse(a.findViewById(R.id.checkUpdates).isEnabled());
        a.check();
        assertEquals(1,a.requests);
        a.finishCheck(GitHubRelease.parse(release("v2.0").toString()));
        assertTrue(a.label(R.id.updateStatus).contains("v2.0"));
        assertTrue(a.label(R.id.checkUpdates).contains("Download"));
        assertNull(shadowOf(a).getNextStartedActivity());
        draw(a,"settings-download");
        a.check();
        Intent download=shadowOf(a).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW,download.getAction());
        assertEquals(BASE+"/download/v2.0/T3-Widgets.apk",download.getDataString());
        a.findViewById(R.id.releaseNotes).performClick();
        assertEquals(BASE+"/tag/v2.0",shadowOf(a).getNextStartedActivity().getDataString());
        assertEquals(1,a.requests);
        Switch refresh=a.findViewById(R.id.automaticRefresh);
        assertTrue(refresh.isChecked());
        refresh.performClick();
        assertFalse(LiveSync.enabled(c));
        assertEquals(1,a.requests);
    }

    @Test public void retriesOfflineAndHandlesCurrentAheadMissingAndCustomBuilds() throws Exception {
        Screen a=Robolectric.buildActivity(Screen.class).setup().get();
        a.check();
        a.response.completeExceptionally(new IOException("offline"));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(c.getString(R.string.update_problem),a.label(R.id.updateStatus));
        assertTrue(a.findViewById(R.id.checkUpdates).isEnabled());
        a.check();
        a.response.completeExceptionally(new GitHubRelease.RateLimited());
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(c.getString(R.string.update_limit),a.label(R.id.updateStatus));
        a.check();
        a.finishCheck(GitHubRelease.parse(release("v"+GitHubRelease.installedVersion(c)).toString()));
        assertEquals(c.getString(R.string.current_release),a.label(R.id.updateStatus));
        a.check();
        a.finishCheck(GitHubRelease.parse(release("v1.10").toString()));
        assertEquals(c.getString(R.string.ahead_release,"1.10"),a.label(R.id.updateStatus));
        a.check();
        a.finishCheck(GitHubRelease.parse(release("v2.0").put("assets",new JSONArray()).toString()));
        assertEquals(c.getString(R.string.release_waiting,"2.0"),a.label(R.id.updateStatus));
        a.official=false;
        a.check();
        a.finishCheck(GitHubRelease.parse(release("v2.0").toString()));
        assertEquals(c.getString(R.string.custom_build,"2.0"),a.label(R.id.updateStatus));
        assertEquals(c.getString(R.string.check_updates),a.label(R.id.checkUpdates));
        assertNull(shadowOf(a).getNextStartedActivity());
        assertFalse(GitHubRelease.officialBuild(c));
    }

    @Test public void rotationReusesOneRequest() throws Exception {
        org.robolectric.android.controller.ActivityController<Screen> activity=Robolectric.buildActivity(Screen.class).setup();
        Screen original=activity.get();
        original.check();
        activity.recreate();
        Screen current=activity.get();
        assertEquals(0,current.requests);
        assertFalse(current.findViewById(R.id.checkUpdates).isEnabled());
        original.finishCheck(GitHubRelease.parse(release("v2.0").toString()));
        assertTrue(current.label(R.id.checkUpdates).contains("Download"));
        assertTrue(current.findViewById(R.id.checkUpdates).isEnabled());
    }

    @Test public void realPublicReleaseHasAndroidAsset() throws Exception {
        Assume.assumeTrue("1".equals(System.getenv("T3_TEST_GITHUB")));
        GitHubRelease latest=GitHubRelease.latest();
        assertTrue(latest.bytes>0);
        assertTrue(latest.download.startsWith(BASE+"/download/"));
        latest.compareToInstalled(GitHubRelease.installedVersion(c));
    }

    private void draw(Screen a,String name) throws Exception {
        View root=a.findViewById(android.R.id.content);
        root.measure(View.MeasureSpec.makeMeasureSpec(1170,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2532,View.MeasureSpec.EXACTLY));
        root.layout(0,0,1170,2532);
        Bitmap image=Bitmap.createBitmap(1170,2532,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(image);
        canvas.drawColor(0xFF0A0A0A);
        root.draw(canvas);
        File dir=new File(System.getProperty("outDir"));dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){
            assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
        }
    }
}
