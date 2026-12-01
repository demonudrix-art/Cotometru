package ro.drix.pulse;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebView;
import android.webkit.WebSettings;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.widget.LinearLayout;
import android.widget.Button;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class CutremurArchiveActivity extends Activity {
  private WebView archiveView;
  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    LinearLayout root=new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(0xff0b1119);
    Button back=new Button(this);back.setText("Închide arhiva");back.setOnClickListener(v->finish());
    root.addView(back,new LinearLayout.LayoutParams(-1,-2));
    archiveView=new WebView(this);
    WebSettings settings=archiveView.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setAllowFileAccess(false);
    settings.setAllowContentAccess(false);
    settings.setBlockNetworkLoads(true);
    settings.setDomStorageEnabled(false);
    settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    archiveView.setWebViewClient(new WebViewClient(){
      @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request){return true;}
    });
    root.addView(archiveView,new LinearLayout.LayoutParams(-1,0,1f));
    setContentView(root);
    try(InputStream in=getAssets().open("cutremur_archive.html")){
      archiveView.loadDataWithBaseURL(null,new String(in.readAllBytes(),StandardCharsets.UTF_8),"text/html","UTF-8",null);
    }catch(Exception e){archiveView.loadDataWithBaseURL(null,"<p>Arhiva indisponibilă.</p>","text/html","UTF-8",null);}
  }
  @Override protected void onDestroy(){if(archiveView!=null){archiveView.destroy();archiveView=null;}super.onDestroy();}
}