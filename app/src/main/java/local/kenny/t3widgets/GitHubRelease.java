package local.kenny.t3widgets;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.net.ssl.HttpsURLConnection;

/** Anonymous release metadata shared by manual and scheduled checks. Never use the private Mac connection for releases. */
final class GitHubRelease {
    private static final String REPO="chonghaoooi/t3-code-widgets";
    private static final String ENDPOINT="https://api.github.com/repos/"+REPO+"/releases/latest";
    private static final String RELEASES="https://github.com/"+REPO+"/releases";
    static final String LATEST=RELEASES+"/latest";
    private static final String APK="T3-Widgets.apk";
    private static final int MAX_JSON=256*1024;
    private static final String VERSION="[0-9]{1,9}(?:\\.[0-9]{1,9}){1,2}";
    // Public signing certificate fingerprint. A self-built APK needs its original signing key.
    private static final String CERT="edfd0c7d3b975a28f29d507b1fbcb129bb3aefdca1aaa30391a5b63d42bb03f3";

    final String version,notes,download;
    final long bytes;

    private GitHubRelease(String tag,long bytes) {
        version=tag.startsWith("v")?tag.substring(1):tag;
        notes=RELEASES+"/tag/"+tag;
        download=bytes>0?assetUrl(tag):null;
        this.bytes=bytes;
    }
    private static String assetUrl(String tag) {
        return RELEASES+"/download/"+tag+"/"+APK;
    }

    static String installedVersion(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName; }
        catch(PackageManager.NameNotFoundException impossible) { throw new IllegalStateException(impossible); }
    }
    @SuppressWarnings("deprecation")
    static boolean officialBuild(Context c) {
        PackageManager pm=c.getPackageManager();
        try {
            PackageInfo info=pm.getPackageInfo(c.getPackageName(),Build.VERSION.SDK_INT>=28?
                    PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES);
            Signature[] signers=Build.VERSION.SDK_INT>=28?
                    (info.signingInfo==null?null:info.signingInfo.getApkContentsSigners()):info.signatures;
            if(signers==null || signers.length!=1) return false;
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray());
            for(int i=0;i<digest.length;i++)
                if((digest[i]&255)!=Integer.parseInt(CERT.substring(i*2,i*2+2),16)) return false;
            return true;
        } catch(PackageManager.NameNotFoundException | NoSuchAlgorithmException e) {
            return false;
        }
    }

    // Releases use vMAJOR.MINOR or vMAJOR.MINOR.PATCH. Compare each number separately.
    int compareToInstalled(String installed) throws IOException {
        if(installed==null || !installed.matches(VERSION)) throw new IOException("Unknown installed version");
        String[] next=version.split("\\."),current=installed.split("\\.");
        for(int i=0;i<3;i++) {
            int a=i<next.length?Integer.parseInt(next[i]):0;
            int b=i<current.length?Integer.parseInt(current[i]):0;
            if(a!=b) return Integer.compare(a,b);
        }
        return 0;
    }

    static GitHubRelease parse(String json) throws IOException {
        try {
            JSONObject release=new JSONObject(json);
            String tag=release.getString("tag_name");
            if(!Boolean.FALSE.equals(release.get("draft")) || !Boolean.FALSE.equals(release.get("prerelease"))
                    || !tag.matches("v?"+VERSION)) throw new IOException("Expected a stable release");
            JSONArray assets=release.getJSONArray("assets");
            for(int i=0;i<assets.length();i++) {
                JSONObject a=assets.getJSONObject(i);
                if(APK.equals(a.optString("name")) && "uploaded".equals(a.optString("state"))
                        && assetUrl(tag).equals(a.optString("browser_download_url")) && a.optLong("size")>0)
                    return new GitHubRelease(tag,a.getLong("size"));
            }
            // The release can appear briefly before the APK upload finishes.
            return new GitHubRelease(tag,0);
        } catch(JSONException bad) { throw new IOException("Invalid release metadata",bad); }
    }

    static final class RateLimited extends IOException {}

    static CompletableFuture<GitHubRelease> lookup() {
        return CompletableFuture.supplyAsync(()->{
            try { return latest(); }
            catch(IOException e) { throw new CompletionException(e); }
        });
    }

    static GitHubRelease latest() throws IOException {
        HttpsURLConnection con=(HttpsURLConnection)new URL(ENDPOINT).openConnection();
        try {
            con.setRequestProperty("User-Agent","T3-Widgets-Android");
            con.setRequestProperty("Accept","application/vnd.github+json");
            con.setConnectTimeout(5000);
            con.setReadTimeout(7000);
            con.setUseCaches(false);
            con.setInstanceFollowRedirects(false);
            int code=con.getResponseCode();
            if(code==429 || code==403 && ("0".equals(con.getHeaderField("X-RateLimit-Remaining"))
                    || con.getHeaderField("Retry-After")!=null)) throw new RateLimited();
            if(code!=200) throw new IOException("GitHub returned "+code);
            try(InputStream input=con.getInputStream(); ByteArrayOutputStream buffer=new ByteArrayOutputStream()) {
                byte[] block=new byte[4096];
                int n;
                while((n=input.read(block))!=-1) {
                    if(buffer.size()+n>MAX_JSON) throw new IOException("Response too large");
                    buffer.write(block,0,n);
                }
                return parse(new String(buffer.toByteArray(),StandardCharsets.UTF_8));
            }
        } finally { con.disconnect(); }
    }
}
