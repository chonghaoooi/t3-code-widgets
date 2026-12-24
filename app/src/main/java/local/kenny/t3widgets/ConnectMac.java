package local.kenny.t3widgets;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.SSLException;
import org.json.JSONException;

/** Incoming links only fill the field. Never contact or save a Mac without a tap. */
public final class ConnectMac extends Activity {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final String GUIDE="https://github.com/chonghaoooi/t3-code-widgets/blob/main/docs/setup.md";
    private EditText address;
    private TextView message,button;
    private int attempt;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.connect_mac);
        findViewById(R.id.connectScroll).setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                    i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        findViewById(R.id.settingsButton).setOnClickListener(v->startActivity(new Intent(this,WidgetSettings.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP)));
        address=findViewById(R.id.macAddress);
        message=findViewById(R.id.connectMessage);
        button=findViewById(R.id.connectButton);
        button.setOnClickListener(v->connect());
        address.setOnEditorActionListener((v,action,e)->{
            if(action!=EditorInfo.IME_ACTION_DONE) return false;
            connect();
            return true;
        });
        findViewById(R.id.setupGuide).setOnClickListener(v->{
            try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(GUIDE))); }
            catch(ActivityNotFoundException unavailable) { note(GUIDE,false); }
        });
        findViewById(R.id.forgetMac).setOnClickListener(v->new AlertDialog.Builder(this)
                .setTitle(R.string.forget_question).setMessage(R.string.forget_detail)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.forget_mac,(dialog,which)->{
                    attempt++;
                    Status.changeMac(this,null,null);
                    setIntent(new Intent());
                    address.setText("");
                    configure();
                }).show());
        configure();
    }

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==ReleaseAlerts.REQUEST) ReleaseJob.configure(this);
    }
    @Override protected void onResume() {
        super.onResume();
        // A QR link should go straight to address review. Ask once the gallery opens.
        if(getIntent().getData()==null) ReleaseAlerts.onOpen(this);
    }
    @Override protected void onStop() {
        // A superseded pairing screen must not switch Macs in the background.
        attempt++;
        busy(false);
        super.onStop();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        attempt++;
        setIntent(intent);
        configure();
    }

    private void configure() {
        String current=Mac.host(this);
        ((TextView)findViewById(R.id.connectTitle)).setText(current==null?R.string.connect_mac:R.string.manage_mac);
        ((TextView)findViewById(R.id.connectSubtitle)).setText(current==null?
                getString(R.string.setup_subtitle):getString(R.string.saved_mac,current));
        findViewById(R.id.forgetMac).setVisibility(current==null?View.GONE:View.VISIBLE);
        busy(false);
        message.setVisibility(View.GONE);
        if(getIntent().getData()!=null) {
            String candidate=Mac.link(getIntent().getDataString());
            address.setText(candidate);
            note(getString(candidate==null?R.string.invalid_mac:R.string.review_mac),candidate==null);
        }
    }

    private void note(String text,boolean error) {
        message.setText(text);
        message.setTextColor(error?Artwork.ERROR:Artwork.MUTED);
        message.setVisibility(View.VISIBLE);
    }
    private void busy(boolean checking) {
        button.setEnabled(!checking);
        address.setEnabled(!checking);
        findViewById(R.id.forgetMac).setEnabled(!checking);
        button.setText(checking?R.string.connecting_mac:Mac.host(this)==null?R.string.connect:R.string.switch_mac);
    }
    private void connect() {
        if(!button.isEnabled()) return;
        String host=Mac.address(address.getText().toString());
        if(host==null) { note(getString(R.string.invalid_mac),true); return; }
        address.setText(host);
        message.setVisibility(View.GONE);
        busy(true);
        int ticket=++attempt;
        IO.execute(()->{
            String body=null;
            int problem=0;
            try { body=Status.fetch(host,false,false,false); }
            catch(SecurityException e) { problem=R.string.wrong_account; }
            catch(SSLException e) { problem=R.string.tls_error; }
            catch(JSONException e) { problem=R.string.bad_reply; }
            catch(IOException e) { problem=R.string.mac_unavailable; }
            String snapshot=body;
            int error=problem;
            runOnUiThread(()->{
                if(ticket!=attempt || isDestroyed() || isFinishing()) return;
                busy(false);
                if(error!=0) { note(getString(error),true); return; }
                Status.changeMac(this,host,snapshot);
                startActivity(new Intent(this,Gallery.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
                finish();
            });
        });
    }
}
