package local.kenny.t3widgets;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** A single deferrable refresh for all widgets when Live is off. */
public final class RefreshJob extends JobService {
    static final int ID=11;
    private JobParameters running;

    static void configure(Context c) {
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        boolean scheduled=jobs.getPendingJob(ID)!=null;
        if(Mac.host(c)==null || LiveSync.active() || !Widgets.hasDataWidgets(c)) {
            if(scheduled) jobs.cancel(ID);
        } else if(!scheduled) {
            jobs.schedule(new JobInfo.Builder(ID,new ComponentName(c,RefreshJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(30*60*1000L).setPersisted(true).build());
        }
    }
    @Override public boolean onStartJob(JobParameters params) {
        if(Mac.host(this)==null || LiveSync.active() || !Widgets.hasDataWidgets(this)) return false;
        running=params;
        Status.refresh(this,()->{
            if(running==params) {
                running=null;
                jobFinished(params,false);
            }
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        running=null;
        return false;
    }
}
