package local.kenny.t3widgets;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.Formatter;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class WidgetSettings extends Activity {
    private TextView status;
    private Button check;
    private String installed;
    private String notes=GitHubRelease.LATEST;
    private String download;
    private CompletableFuture<GitHubRelease> task;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.settings);
        findViewById(R.id.settingsScroll).setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                    i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        ImageButton back=findViewById(R.id.back);
        back.setImageBitmap(Artwork.icon("right",Artwork.WHITE,false));
        back.setOnClickListener(v->finish());

        installed=GitHubRelease.installedVersion(this);
        ((TextView)findViewById(R.id.installedVersion)).setText(getString(R.string.installed_version,installed));
        status=findViewById(R.id.updateStatus);
        check=findViewById(R.id.checkUpdates);
        check.setOnClickListener(v->{
            if(download!=null) open(download);
            else if(check.isEnabled()) observe(lookup());
        });
        findViewById(R.id.releaseNotes).setOnClickListener(v->open(notes));
        // A rotation must not trigger another request or lose a result.
        @SuppressWarnings("unchecked")
        CompletableFuture<GitHubRelease> existing=(CompletableFuture<GitHubRelease>)getLastNonConfigurationInstance();
        if(existing!=null) observe(existing);
        else if(ReleaseAlerts.REVIEW.equals(getIntent().getAction())) observe(lookup());

        Switch alerts=findViewById(R.id.releaseAlerts);
        alerts.setOnClickListener(v->{
            ReleaseAlerts.setEnabled(this,alerts.isChecked());
            showAlerts();
        });

        Switch refresh=findViewById(R.id.automaticRefresh);
        refresh.setOnCheckedChangeListener((v,on)->{
            if(LiveSync.enabled(this)==on) return;
            LiveSync.setEnabled(this,on);
            boolean blocked=on && !LiveSync.startIfEnabled(this);
            if(!on || blocked) RefreshJob.configure(this);
            refreshDetail(blocked);
        });
        TextView mac=findViewById(R.id.manageConnection);
        mac.setCompoundDrawablesRelativeWithIntrinsicBounds(null,null,
                new android.graphics.drawable.BitmapDrawable(getResources(),Artwork.icon("right",Artwork.MUTED,false)),null);
        mac.setOnClickListener(v->startActivity(new Intent(this,ConnectMac.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)));
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if(ReleaseAlerts.REVIEW.equals(intent.getAction()) && (task==null || task.isDone())) observe(lookup());
    }

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==ReleaseAlerts.REQUEST) showAlerts();
    }
    @Override protected void onResume() {
        super.onResume();
        showAlerts();
    }
    private void showAlerts() {
        boolean scheduled=ReleaseJob.configure(this);
        ((Switch)findViewById(R.id.releaseAlerts)).setChecked(scheduled);
        int message=!ReleaseAlerts.allowed(this)?R.string.alerts_blocked:
                ReleaseAlerts.enabled(this) && !scheduled?R.string.alerts_unavailable:R.string.alerts_detail;
        ((TextView)findViewById(R.id.alertsDetail)).setText(message);
    }

    @Override protected void onStart() {
        super.onStart();
        boolean connected=Mac.host(this)!=null;
        findViewById(R.id.widgetOptions).setVisibility(connected?View.VISIBLE:View.GONE);
        if(connected) {
            ((Switch)findViewById(R.id.automaticRefresh)).setChecked(LiveSync.enabled(this));
            refreshDetail(false);
        }
    }
    private void refreshDetail(boolean blocked) {
        ((TextView)findViewById(R.id.refreshDetail)).setText(blocked?R.string.refresh_paused:
                LiveSync.enabled(this)?R.string.refresh_on:R.string.refresh_off);
    }

    @Override public Object onRetainNonConfigurationInstance() { return task; }

    CompletableFuture<GitHubRelease> lookup() { return GitHubRelease.lookup(); }
    boolean officialBuild() { return GitHubRelease.officialBuild(this); }

    private void observe(CompletableFuture<GitHubRelease> request) {
        task=request;
        download=null;
        check.setText(R.string.check_updates);
        notes=GitHubRelease.LATEST;
        check.setEnabled(false);
        check.setAlpha(.55f);
        status.setText(R.string.checking_updates);
        status.setTextColor(Artwork.MUTED);
        request.whenComplete((release,error)->runOnUiThread(()->{
            if(isDestroyed() || isFinishing() || task!=request) return;
            check.setEnabled(true);
            check.setAlpha(1f);
            if(error!=null) {
                Throwable reason=error instanceof CompletionException?error.getCause():error;
                problem(reason instanceof GitHubRelease.RateLimited?R.string.update_limit:R.string.update_problem);
                return;
            }
            try {
                int comparison=release.compareToInstalled(installed);
                notes=release.notes;
                if(comparison==0) status.setText(R.string.current_release);
                else if(comparison<0) status.setText(getString(R.string.ahead_release,release.version));
                else if(release.download==null) status.setText(getString(R.string.release_waiting,release.version));
                else if(!officialBuild()) status.setText(getString(R.string.custom_build,release.version));
                else {
                    download=release.download;
                    status.setTextColor(Artwork.WHITE);
                    status.setText(getString(R.string.available_release,release.version,
                            Formatter.formatShortFileSize(this,release.bytes)));
                    check.setText(getString(R.string.download_update,release.version));
                }
            } catch(IOException invalid) { problem(R.string.update_problem); }
        }));
    }
    private void problem(int message) {
        status.setTextColor(Artwork.WARNING);
        status.setText(message);
    }
    private void open(String url) {
        // Let the user's browser download the APK and Android confirm the signed update.
        try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)); }
        catch(ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(this,R.string.browser_missing,Toast.LENGTH_LONG).show();
        }
    }
}
