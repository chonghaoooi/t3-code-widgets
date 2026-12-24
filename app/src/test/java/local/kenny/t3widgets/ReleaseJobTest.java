package local.kenny.t3widgets;

import static android.Manifest.permission.POST_NOTIFICATIONS;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.Intent;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Switch;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@LooperMode(LooperMode.Mode.PAUSED)
public class ReleaseJobTest {
    private final Application app=RuntimeEnvironment.getApplication();
    private final JobScheduler jobs=app.getSystemService(JobScheduler.class);
    private final NotificationManager manager=app.getSystemService(NotificationManager.class);

    public static class Probe extends ReleaseJob {
        CompletableFuture<GitHubRelease> future;
        @Override CompletableFuture<GitHubRelease> lookup() {
            return future=new CompletableFuture<>();
        }
    }
    @Before public void allowed() {
        shadowOf(app).grantPermissions(POST_NOTIFICATIONS);
        shadowOf(manager).setNotificationsEnabled(true);
    }
    private Notification alert() { return shadowOf(manager).getNotification(ReleaseAlerts.NOTICE); }
    private GitHubRelease release(String version,boolean uploaded) throws Exception {
        String tag="v"+version;
        String url="https://github.com/chonghaoooi/t3-code-widgets/releases/download/"+tag+"/T3-Widgets.apk";
        JSONObject apk=new JSONObject().put("name","T3-Widgets.apk").put("size",935000)
                .put("browser_download_url",url).put("state",uploaded?"uploaded":"starter");
        return GitHubRelease.parse(new JSONObject().put("tag_name",tag).put("draft",false)
                .put("prerelease",false).put("assets",new JSONArray().put(apk)).toString());
    }

    @Test public void dailyJobSurvivesRebootAndDoesNotDependOnWidgetsOrMac() {
        assertNull(Mac.host(app));
        LiveSync.setEnabled(app,false);
        new LiveSync.Restore().onReceive(app,new Intent(Intent.ACTION_BOOT_COMPLETED));
        JobInfo job=jobs.getPendingJob(ReleaseJob.ID);
        assertNotNull(job);
        assertEquals(ReleaseJob.class.getName(),job.getService().getClassName());
        assertEquals(TimeUnit.DAYS.toMillis(1),job.getIntervalMillis());
        assertTrue(job.isPeriodic());
        assertTrue(job.isPersisted());
        assertTrue(job.isRequireBatteryNotLow());
        assertEquals(JobInfo.NETWORK_TYPE_ANY,job.getNetworkType());
        assertTrue(ReleaseJob.configure(app));
        assertEquals(1,jobs.getAllPendingJobs().size());
        assertNull(jobs.getPendingJob(RefreshJob.ID));
        assertFalse(LiveSync.active());
    }

    @Test public void asksOnceThenSchedulesAfterPermissionAndOffersSystemSettings() {
        shadowOf(app).denyPermissions(POST_NOTIFICATIONS);
        ConnectMac first=Robolectric.buildActivity(ConnectMac.class).setup().get();
        assertArrayEquals(new String[]{POST_NOTIFICATIONS},shadowOf(first).getLastRequestedPermission().requestedPermissions);
        assertNull(jobs.getPendingJob(ReleaseJob.ID));
        ConnectMac next=Robolectric.buildActivity(ConnectMac.class).setup().get();
        assertNull(shadowOf(next).getLastRequestedPermission());
        WidgetSettings settings=Robolectric.buildActivity(WidgetSettings.class).setup().get();
        Switch alerts=settings.findViewById(R.id.releaseAlerts);
        assertFalse(alerts.isChecked());
        alerts.performClick();
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS,shadowOf(settings).getNextStartedActivity().getAction());
        assertNull(jobs.getPendingJob(ReleaseJob.ID));
        shadowOf(app).grantPermissions(POST_NOTIFICATIONS);
        first.onRequestPermissionsResult(ReleaseAlerts.REQUEST,new String[]{POST_NOTIFICATIONS},
                new int[]{android.content.pm.PackageManager.PERMISSION_GRANTED});
        assertNotNull(jobs.getPendingJob(ReleaseJob.ID));
    }

    @Test public void postsOncePerNewVersionAndReviewDoesNotDownload() throws Exception {
        ReleaseAlerts.notifyIfNew(app,release(GitHubRelease.installedVersion(app),true));
        ReleaseAlerts.notifyIfNew(app,release("1.10",true));
        ReleaseAlerts.notifyIfNew(app,release("2.0",false));
        assertNull(alert());
        ReleaseAlerts.notifyIfNew(app,release("2.0",true));
        Notification n=alert();
        assertNotNull(n);
        assertEquals(ReleaseAlerts.CHANNEL,n.getChannelId());
        assertTrue(n.extras.getString(Notification.EXTRA_TITLE).contains("v2.0"));
        assertTrue((n.flags & Notification.FLAG_AUTO_CANCEL)!=0);
        assertTrue(n.contentIntent.isImmutable());
        n.contentIntent.send();
        Intent intent=shadowOf(app).getNextStartedActivity();
        assertEquals(WidgetSettings.class.getName(),intent.getComponent().getClassName());
        assertEquals(ReleaseAlerts.REVIEW,intent.getAction());
        UpdateTest.Screen settings=Robolectric.buildActivity(UpdateTest.Screen.class,intent).setup().get();
        assertEquals(1,settings.requests);
        settings.finishCheck(release("2.0",true));
        assertTrue(settings.label(R.id.checkUpdates).contains("Download"));
        assertNull(shadowOf(settings).getNextStartedActivity());
        settings.onNewIntent(intent);
        assertEquals(2,settings.requests);
        settings.finishCheck(release(GitHubRelease.installedVersion(app),true));
        assertEquals(app.getString(R.string.current_release),settings.label(R.id.updateStatus));
        assertEquals(app.getString(R.string.check_updates),settings.label(R.id.checkUpdates));

        manager.cancel(ReleaseAlerts.NOTICE);
        Status.changeMac(app,"studio.example.ts.net",null);
        Status.changeMac(app,null,null);
        ReleaseAlerts.notifyIfNew(app,release("2.0",true));
        ReleaseAlerts.notifyIfNew(app,release("2.0.0",true));
        ReleaseAlerts.notifyIfNew(app,release("1.99",true));
        assertNull(alert());
        ReleaseAlerts.notifyIfNew(app,release("2.0.1",true));
        assertTrue(alert().extras.getString(Notification.EXTRA_TITLE).contains("v2.0.1"));
        new LiveSync.Restore().onReceive(app,new Intent(Intent.ACTION_MY_PACKAGE_REPLACED));
        assertNull(alert());
        assertNotNull(jobs.getPendingJob(ReleaseJob.ID));
    }

    @Test public void switchCancelsPendingWorkAndAlertsWithoutChangingWidgetRefresh() throws Exception {
        WidgetSettings a=Robolectric.buildActivity(WidgetSettings.class).setup().get();
        Switch alerts=a.findViewById(R.id.releaseAlerts);
        assertTrue(alerts.isChecked());
        ReleaseAlerts.notifyIfNew(app,release("2.0",true));
        assertNotNull(alert());
        Probe job=Robolectric.buildService(Probe.class).create().get();
        assertTrue(job.onStartJob(null));
        alerts.performClick();
        assertFalse(alerts.isChecked());
        assertFalse(ReleaseAlerts.enabled(app));
        assertTrue(LiveSync.enabled(app));
        assertNull(alert());
        assertNull(jobs.getPendingJob(ReleaseJob.ID));
        job.future.complete(release("2.1",true));
        shadowOf(Looper.getMainLooper()).idle();
        assertNull(alert());
        assertFalse(job.onStartJob(null));
        new LiveSync.Restore().onReceive(app,new Intent(Intent.ACTION_BOOT_COMPLETED));
        assertNull(jobs.getPendingJob(ReleaseJob.ID));
        alerts.performClick();
        assertNotNull(jobs.getPendingJob(ReleaseJob.ID));
        assertTrue(job.onStartJob(null));
        job.future.complete(release("2.1",true));
        shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(alert());
    }

    @Test public void permissionAndChannelBlocksSkipChecksAndDoNotConsumeAnAlert() throws Exception {
        Probe job=Robolectric.buildService(Probe.class).create().get();
        shadowOf(app).denyPermissions(POST_NOTIFICATIONS);
        assertFalse(job.onStartJob(null));
        assertNull(job.future);
        ReleaseAlerts.notifyIfNew(app,release("2.1",true));
        assertNull(alert());
        shadowOf(app).grantPermissions(POST_NOTIFICATIONS);
        shadowOf(manager).setNotificationsEnabled(false);
        assertFalse(job.onStartJob(null));
        shadowOf(manager).setNotificationsEnabled(true);
        ReleaseAlerts.notifyIfNew(app,release("2.1",true));
        assertNotNull(alert());
        manager.createNotificationChannel(new NotificationChannel(ReleaseAlerts.CHANNEL,
                "Release alerts",NotificationManager.IMPORTANCE_NONE));
        assertFalse(job.onStartJob(null));
        WidgetSettings a=Robolectric.buildActivity(WidgetSettings.class).setup().get();
        a.findViewById(R.id.releaseAlerts).performClick();
        Intent channel=shadowOf(a).getNextStartedActivity();
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS,channel.getAction());
        assertEquals(ReleaseAlerts.CHANNEL,channel.getStringExtra(Settings.EXTRA_CHANNEL_ID));
    }

    @Test public void failedAndStoppedJobsDoNotPostOrRetryImmediately() throws Exception {
        Probe job=Robolectric.buildService(Probe.class).create().get();
        assertTrue(job.onStartJob(null));
        job.future.completeExceptionally(new IOException("offline"));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(shadowOf(job).getIsJobFinished());
        assertFalse(shadowOf(job).getIsRescheduleNeeded());
        assertNull(alert());
        assertTrue(job.onStartJob(null));
        job.future.complete(release("2.0",true));
        assertFalse(job.onStopJob(null));
        shadowOf(Looper.getMainLooper()).idle();
        assertNull(alert());
    }
}
