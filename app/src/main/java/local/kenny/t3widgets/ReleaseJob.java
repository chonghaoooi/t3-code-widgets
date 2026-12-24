package local.kenny.t3widgets;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** One persisted, deferrable check. Android can batch it with other network activity. */
public class ReleaseJob extends JobService {
    static final int ID=12;
    private CompletableFuture<GitHubRelease> running;

    static boolean configure(Context c) {
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        boolean scheduled=jobs.getPendingJob(ID)!=null;
        if(!ReleaseAlerts.enabled(c) || !ReleaseAlerts.allowed(c)) {
            if(scheduled) jobs.cancel(ID);
            return false;
        }
        if(scheduled) return true;
        JobInfo daily=new JobInfo.Builder(ID,new ComponentName(c,ReleaseJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(true)
                .setPeriodic(TimeUnit.DAYS.toMillis(1),TimeUnit.HOURS.toMillis(4))
                .setPersisted(true).build();
        return jobs.schedule(daily)==JobScheduler.RESULT_SUCCESS;
    }

    CompletableFuture<GitHubRelease> lookup() { return GitHubRelease.lookup(); }

    @Override public boolean onStartJob(JobParameters params) {
        if(!ReleaseAlerts.enabled(this) || !ReleaseAlerts.allowed(this)) return false;
        CompletableFuture<GitHubRelease> request=lookup();
        running=request;
        request.whenComplete((release,error)->new Handler(Looper.getMainLooper()).post(()->{
            if(running!=request) return;
            running=null;
            try {
                if(error==null) ReleaseAlerts.notifyIfNew(this,release);
            } finally {
                // A failed check can wait until the next period. Never wake the phone for retries.
                jobFinished(params,false);
            }
        }));
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        CompletableFuture<GitHubRelease> request=running;
        running=null;
        if(request!=null) request.cancel(false);
        return false;
    }
}
