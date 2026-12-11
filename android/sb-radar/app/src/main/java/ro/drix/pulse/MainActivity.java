package ro.drix.pulse;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.*;
import android.webkit.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.net.*;
import java.io.*;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

public class MainActivity extends androidx.activity.ComponentActivity implements SensorEventListener {
  static final String BASE="https://ghost-equal-alert-v1.drix-beast-xray.workers.dev";
  static final String APP_VERSION=BuildConfig.VERSION_NAME;
  static final String PREF_NAME="drix_pulse";
  WebView web;
  TextView footer;
  LinearLayout root;
  SharedPreferences prefs;
  FrameLayout nativeSurface;
  androidx.compose.ui.platform.ComposeView nativeSportsView;
  private String nativeSportsSection="monitor",nativeSportsReturnSection=null;
  void reportSportsSection(String section){if(nativeSportsView!=null&&section!=null)nativeSportsSection=section;}
  int nativeHomeScroll=0;
  private androidx.compose.ui.platform.ComposeView nativeMatchView;
  private SportsMotion sportsMotion;
  LinearLayout nativeSplash;
  android.animation.AnimatorSet splashAnimator;
  LinearLayout nativeBottomTabs;
  MatchCenterView matchCenterView;
  boolean matchCenterShown=false;
  int routeGeneration=0;
  OrionResearchView orionResearchView;
  OrionWinterSleigh orionWinterSleigh;
  private boolean pendingOrionNotice;
  final LinearLayout[] nativeTabCells=new LinearLayout[6];
  final TextView[] nativeTabGlyphs=new TextView[6];
  final TextView[] nativeTabLabels=new TextView[6];
  static final String[] NATIVE_ROUTES={"cutremur","live","orion","slip","roi","profile"};
  static final String[] NATIVE_LABELS={"RADAR","DOSARE","ORION","SLIP","PORTOFEL","PROFIL"};
  static final String[] NATIVE_GLYPHS={"〽","▤","✧","▤","▱","♙"};
  boolean nativeTabsVisible=false;
  String nativeActiveRoute="cutremur";
  // Native gravity sensor: 3D radar moves from launch, without a screen tap.
  // Does not touch FCM, betting signals, the alert monitor, or the 2D view.
  private static volatile boolean appForeground=false;
  static boolean isAppForeground(){return appForeground;}
  final Handler pulseTimer=new Handler(Looper.getMainLooper());
  final Runnable pulseTick=new Runnable(){
    @Override public void run(){
      SystemPulse.heartbeat(MainActivity.this,true);
      pulseTimer.postDelayed(this,30000);
    }
  };
  SensorManager tiltSensorManager;
  Sensor gravitySensor;
  long lastTiltFrameMs;
  int tiltCalSamples=0;
  float tiltSumP, tiltSumW, tiltBaseP, tiltBaseW;
  float tiltFilteredP=Float.NaN, tiltFilteredW=Float.NaN;
  float tiltTargetP=48f, tiltTargetW=-12f;
  float tiltSmoothP=48f, tiltSmoothW=-12f;
  float tiltPublishedP=Float.NaN, tiltPublishedW=Float.NaN;

  // Exactly one camera writer on Android: native tilt. WebView sensor listeners are
  // still present as a fallback for browser users, but may not overwrite native tilt.
  static final String NATIVE_TILT_GUARD_SCRIPT=
    "(function(){try{if(window.__sbNativeTiltGuard||typeof setRadar3DCamera!=='function')return;"+
    "var camera=setRadar3DCamera;window.__sbNativeTiltGuard=true;"+
    "window.__sbNativeTiltSet=function(p,y){if(typeof radarMode==='undefined'||radarMode!=='3d')return;"+
    "var stage=document.querySelector('.radar3d-stage');if(!stage||stage.classList.contains('dragging'))return;"+
    "if(typeof radar3dMotionHoldUntil!=='undefined'&&Date.now()<radar3dMotionHoldUntil)return;"+
    "window.__sbNativeTiltWrite=true;try{camera(p,y);stage.classList.add('radar-sensor-active')}"+
    "finally{window.__sbNativeTiltWrite=false}};"+
    "window.setRadar3DCamera=function(p,y){"+
    "if(!window.__sbNativeTiltWrite&&!(typeof radar3dMotionHoldUntil!=='undefined'&&Date.now()<radar3dMotionHoldUntil))return;"+
    "return camera.apply(this,arguments)};"+
    "}catch(e){}})();";

  // The four-tab navigation is rendered by Android. The radar and account
  // forms stay backed by the existing licensed web app and API.
  // If injection cannot initialize, the original web navigation remains visible.
  static final String NATIVE_NAV_SCRIPT=
    "(function(){try{if(window.__sbAndroidNavInstalled||typeof tab!=='function')return;"+
    "var nav=document.getElementById('nav');if(!nav)return;"+
    "window.__sbAndroidNavInstalled=true;"+
    "var style=document.createElement('style');style.id='sb-android-native-nav-css';"+
    "style.textContent='html.sb-android-native-nav #nav{display:none!important}';document.head.appendChild(style);"+
    "function sync(){var enabled=!nav.classList.contains('hidden');"+
    "document.documentElement.classList.toggle('sb-android-native-nav',enabled);"+
    "if(!window.DrixNative)return;DrixNative.setNativeTabsVisible(enabled);"+
    "var which=['live','slip','roi','profile'].find(function(n){var e=document.getElementById('tab-'+n);return e&&e.classList.contains('active')});"+
    "if(which)DrixNative.setNativeTabActive(which)}"+
    "var previous=tab;window.tab=function(){var value=previous.apply(this,arguments);sync();return value;};"+
    "new MutationObserver(sync).observe(nav,{attributes:true,attributeFilter:['class']});sync();"+
    "}catch(e){}})();";
  static final String NATIVE_ADMIN_ENTRY_SCRIPT="(function(){try{if(!window.DrixNative||typeof DrixNative.openAdminConsole!=='function')return;var profile=document.getElementById('profile');if(!profile||document.getElementById('sbNativeAdminEntry'))return;var b=document.createElement('button');b.id='sbNativeAdminEntry';b.textContent='🛡 ADMIN · LICENȚE';b.style.cssText='display:block;width:100%;margin:5px 0 15px;padding:14px;border:1px solid #87354d;border-radius:13px;background:#4b1830;color:white;font-weight:800;font-size:13px';b.addEventListener('click',function(){DrixNative.openAdminConsole()});profile.insertBefore(b,profile.firstChild);}catch(e){}})();";
  static final String NATIVE_UNIFIED_SCRIPT="(function(){try{\nif(!window.DrixNative||typeof tab!=='function'||document.getElementById('sbUnifiedNativeLayout'))return;\nconst css=document.createElement('style');css.id='sbUnifiedNativeLayout';css.textContent='.sb-portfolio-tabs{display:grid;grid-template-columns:1fr 1fr;gap:7px;margin:0 0 12px}.sb-portfolio-tabs button,.sb-settings-link{font:650 13px system-ui;color:#cbd5e1;background:#ffffff0b;border:1px solid #ffffff20;border-radius:12px;padding:12px;text-align:center;min-height:44px}.sb-portfolio-tabs button[aria-current=true]{background:#295346;color:white;border-color:#78cdb066}.sb-settings-link{width:100%;text-align:left;display:block;margin:7px 0}.sb-legacy-finance{border:1px solid #ffffff16;border-radius:14px;padding:12px;margin:10px 0}.sb-legacy-finance>summary{font:650 13px system-ui;color:#c5d2df;padding:5px 0 10px}.sb-legacy-finance>.panel{margin:8px 0!important}';document.head.append(css);\nfor(const id of ['roi','slip']){const screen=document.getElementById(id);if(!screen)continue;const nav=document.createElement('div');nav.className='sb-portfolio-tabs';nav.setAttribute('role','group');nav.setAttribute('aria-label','Portofel');for(const [target,label] of [['roi','Situație financiară'],['slip','Registru personal']]){const b=document.createElement('button');b.type='button';b.textContent=label;b.setAttribute('aria-current',String(target===id));b.onclick=()=>tab(target);nav.append(b)}screen.insertBefore(nav,screen.firstChild);const title=screen.querySelector(':scope > h2');if(title)title.textContent=id==='roi'?'Portofel':'Registru personal';}\nconst roi=document.getElementById('roi');if(roi){const archive=document.createElement('details');archive.className='sb-legacy-finance';const a=document.createElement('summary');a.textContent='Rapoarte istorice';archive.append(a);roi.append(archive);const move=()=>{const g=document.getElementById('sbLeagueIntel');if(g&&g.parentElement!==archive)archive.append(g)};new MutationObserver(move).observe(roi,{childList:true});move();const panels=[...roi.querySelectorAll(':scope > .panel')].filter(p=>{const s=p.querySelector(':scope > .sub');return s&&/RADAR INTELIGENT|EGAL \\+ FĂRĂ GOL/i.test(s.textContent)});if(panels.length){const fold=document.createElement('details'),head=document.createElement('summary');fold.className='sb-legacy-finance';head.textContent='Statistici istorice · metode vechi';fold.append(head);roi.insertBefore(fold,panels[0]);panels.forEach(p=>fold.append(p))}}\nconst profile=document.getElementById('profile');if(profile){const actions=document.createElement('div');const add=(label,fn)=>{const b=document.createElement('button');b.type='button';b.className='sb-settings-link';b.textContent=label;b.onclick=fn;actions.append(b)};add('Sănătatea sistemului și administrare ›',()=>DrixNative.openAdminConsole());add('ORION AI · cercetare editorială ›',()=>DrixNative.openOrionResearch());const old=document.createElement('details');old.className='sb-legacy-finance';const h=document.createElement('summary');h.textContent='Instrumente vechi';old.append(h);const b=document.createElement('button');b.type='button';b.className='sb-settings-link';b.textContent='Radar clasic · 2D / 3D și arhive ›';b.onclick=()=>tab('live');old.append(b);actions.append(old);const hero=profile.querySelector('.profile-hero');if(hero)hero.after(actions);else profile.append(actions);const oldAdmin=document.getElementById('sbNativeAdminEntry');if(oldAdmin)oldAdmin.remove();}\n}catch(e){}})();";
  static float tiltClamp(float v,float min,float max){return Math.max(min,Math.min(max,v));}
  static float tiltDeadZone(float v,float zone){
    return Math.abs(v)<=zone?0f:Math.copySign(Math.abs(v)-zone,v);
  }

  static String token(Context ctx){return ctx.getSharedPreferences(PREF_NAME,Context.MODE_PRIVATE).getString("token","");}
  static String readHttp(String url,String token,String payload)throws Exception{
    HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
    c.setConnectTimeout(12000);c.setReadTimeout(12000);
    c.setRequestProperty("Accept","application/json");
    if(token!=null&&!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);
    if(payload!=null){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream os=c.getOutputStream()){os.write(payload.getBytes("UTF-8"));}}
    int status=c.getResponseCode();
    if(status<200||status>=300){c.disconnect();throw new IOException("request unavailable");}
    try(InputStream is=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
      byte[] b=new byte[4096];int n;while((n=is.read(b))!=-1)out.write(b,0,n);
      c.disconnect();return out.toString("UTF-8");
    }
  }
  @Override public void onCreate(Bundle b){
    super.onCreate(b);
    ExternalExtremeNotifier.ensureChannel(this);
    // Remove previously posted research notifications, without touching other channels.
    try{android.app.NotificationManager nm=getSystemService(android.app.NotificationManager.class);if(nm!=null)for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications()){String ch=n.getNotification().getChannelId();if("sb_market_dna_alerts_v1".equals(ch)||"sb_puls_v5_research_v1".equals(ch))nm.cancel(n.getTag(),n.getId());}}catch(Exception ignored){}
    getWindow().setStatusBarColor(Color.rgb(12,19,26));getWindow().setNavigationBarColor(Color.rgb(12,19,26));
    prefs=getSharedPreferences(PREF_NAME,MODE_PRIVATE);
    tiltSensorManager=(SensorManager)getSystemService(SENSOR_SERVICE);
    if(tiltSensorManager!=null){
      gravitySensor=tiltSensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY);
      if(gravitySensor==null)gravitySensor=tiltSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    }
    if(prefs.getString("device_id","").isEmpty()){
      byte[] v=new byte[32];new SecureRandom().nextBytes(v);
      prefs.edit().putString("device_id",UUID.randomUUID().toString()).putString("token",Base64.getUrlEncoder().withoutPadding().encodeToString(v)).apply();
    }
    root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff101719);
    web=new WebView(this);web.setBackgroundColor(0xff101719);
    web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setAllowFileAccess(false);
    web.getSettings().setAllowContentAccess(false);web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    WebView.setWebContentsDebuggingEnabled(false);
    web.addJavascriptInterface(new NativeBridge(),"DrixNative");
    web.setWebChromeClient(new WebChromeClient());
    web.setWebViewClient(new WebViewClient(){
      @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest r){
        Uri u=r.getUrl();if("https".equals(u.getScheme())&&"ghost-equal-alert-v1.drix-beast-xray.workers.dev".equals(u.getHost())){
          if(r.isForMainFrame()&&isAppWebPage(u.toString())&&"cutremur".equals(u.getQueryParameter("tab"))&&u.getQueryParameter("event_id")==null&&!"1".equals(u.getQueryParameter("native_classic"))&&prefs.getBoolean("native_home_v24",true)&&!token(MainActivity.this).isEmpty()){
            String section=u.getQueryParameter("section");if(section==null||"external".equals(section)||"news-intelligence".equals(section))section="monitor";if("radar".equals(section)||"archive".equals(section))section="extrem";if(java.util.Arrays.asList("monitor","dna","top3","extrem","calendar").contains(section)){closeComposeCutremur();showComposeCutremur(null,section);return true;}
          }
          if(r.isForMainFrame()&&isAppWebPage(u.toString())&&!u.toString().equals(view.getUrl())&&sportsMotion!=null)
            sportsMotion.begin(view,1);
          return false;
        }
        if("http".equals(u.getScheme())||"https".equals(u.getScheme())||"whatsapp".equals(u.getScheme())){
          try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception ignored){}return true;
        }
        return true;
      }
      @Override public void onPageCommitVisible(WebView view,String url){
        super.onPageCommitVisible(view,url);
        if(sportsMotion!=null&&isAppWebPage(url)&&nativeSportsView==null&&!matchCenterShown)sportsMotion.reveal(view);
      }
      @Override public void onPageFinished(WebView view,String url){
        super.onPageFinished(view,url);
        if(matchCenterShown)return;
        if(isAppWebPage(url)){
          if(orionWinterSleigh==null)orionWinterSleigh=new OrionWinterSleigh(nativeSurface);
          orionWinterSleigh.capture(view);
          view.evaluateJavascript(SportsMotion.WEB_SCRIPT,null);
          if(sportsMotion!=null&&nativeSportsView==null)sportsMotion.reveal(view);
        }
        if(isCutremurPage(url)){
          nativeActiveRoute="cutremur";renderNativeTabState();showNativeTabs(true);
        }else if(url!=null&&url.startsWith(BASE+"/app")){
          if(gravitySensor!=null)view.evaluateJavascript(NATIVE_TILT_GUARD_SCRIPT,null);
          view.evaluateJavascript(NATIVE_NAV_SCRIPT,null);
          view.evaluateJavascript(NATIVE_UNIFIED_SCRIPT,null);
          // A slow page may finish its JS setup after the HTML load event.
          view.postDelayed(()->{
            if(!isFinishing()&&web==view&&!matchCenterShown){view.evaluateJavascript(NATIVE_NAV_SCRIPT,null);view.evaluateJavascript(NATIVE_UNIFIED_SCRIPT,null);}
          },380);
          view.postDelayed(()->{
            if(!isFinishing()&&web==view&&!matchCenterShown){view.evaluateJavascript(NATIVE_NAV_SCRIPT,null);view.evaluateJavascript(NATIVE_UNIFIED_SCRIPT,null);}
          },1150);
          // If native navigation arrived from Admin, the destination document is
          // new. Its tab handler must select the requested screen after load.
          String requested=null;
          try{requested=Uri.parse(url).getQueryParameter("tab");}catch(Exception ignored){}
          String destination=null;
          for(String option:NATIVE_ROUTES)if(option.equals(requested)){destination=option;break;}
          if(destination!=null){
            final String selected=destination;final int generation=routeGeneration;
            view.postDelayed(()->{
              if(!isFinishing()&&web==view&&!matchCenterShown&&generation==routeGeneration&&url.equals(view.getUrl())&&isAppWebPage(view.getUrl())){
                view.evaluateJavascript("try{if(typeof tab==='function')tab('"+selected+"')}catch(e){}",null);
              }
            },450);
          }
        }
        hideNativeSplash();
      }
      @Override public void onReceivedError(WebView view,WebResourceRequest req,WebResourceError e){if(req.isForMainFrame())showOffline();}
      @Override public void onReceivedHttpError(WebView view,WebResourceRequest req,WebResourceResponse resp){if(req.isForMainFrame()&&resp.getStatusCode()>=500)showOffline();}
    });
    nativeSurface=new FrameLayout(this);
    nativeSurface.setBackgroundColor(0xff101719);
    nativeSurface.addView(web,new FrameLayout.LayoutParams(-1,-1));
    sportsMotion=new SportsMotion(this,nativeSurface);
    buildNativeSplash();
    root.addView(nativeSurface,new LinearLayout.LayoutParams(-1,0,1f));
    buildNativeTabs();
    footer=new TextView(this);footer.setText("APK v"+APP_VERSION+"  •  Server v—");
    footer.setTextSize(10);footer.setTextColor(0xff97a5b4);footer.setPadding(14,5,12,7);footer.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
    root.addView(footer,new LinearLayout.LayoutParams(-1,-2));
    setContentView(root);
    if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
      requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);
    acknowledgeAlert(getIntent()); // Opening via a notification stops sound/vibration, including a delayed FCM start.
    startRadar(); // Native monitor is enabled whenever the user opens the app.
    offerFullScreenPermission();
    FirebaseBootstrap.init(this); // Optional FCM; never interferes with the existing login or slip.
    enrollAndOpen();
  }
  private void offerFullScreenPermission(){
    if(Build.VERSION.SDK_INT<34)return;
    android.app.NotificationManager m=(android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE);
    if(m.canUseFullScreenIntent()||prefs.getBoolean("fsi_prompted_v237",false))return;
    prefs.edit().putBoolean("fsi_prompted_v237",true).apply();
    new android.app.AlertDialog.Builder(this).setTitle("Alerte pe ecranul blocat")
      .setMessage("Pentru 🟣 Strong + Silver și 🔴 Strong, permite afișarea alertelor fullscreen pe ecranul blocat. Fără această permisiune, Android poate afișa doar notificarea obișnuită.")
      .setPositiveButton("Deschide setările",(d,w)->openFullScreenSettings())
      .setNegativeButton("Mai târziu",null).show();
  }
  private void openFullScreenSettings(){
    if(Build.VERSION.SDK_INT<34)return;
    try{Intent i=new Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
      Uri.parse("package:"+getPackageName()));startActivity(i);}catch(Exception ignored){}
  }
  @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){
    super.onRequestPermissionsResult(requestCode,permissions,results);
    if(requestCode==1&&results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)startRadar();
  }
  private void enrollAndOpen(){
    new Thread(()->{
      try{
        JSONObject j=new JSONObject();
        j.put("device_id",prefs.getString("device_id",""));j.put("token",token(this));
        j.put("model",Build.MANUFACTURER+" "+Build.MODEL);j.put("os_version",Build.VERSION.RELEASE);j.put("app_version",APP_VERSION);
        readHttp(BASE+"/api/mobile/claim",null,j.toString());
        FirebaseBootstrap.onClaimReady(this);
        final String v;
        String value="—";try{value=new JSONObject(readHttp(BASE+"/api/mobile/version",token(this),null)).optString("server_version","—");}catch(Exception ignored){}
        v=value;runOnUiThread(()->{footer.setText("APK v"+APP_VERSION+"  •  Server v"+v);openIntent(getIntent());});
      }catch(Exception e){runOnUiThread(this::showOffline);}
    }).start();
  }
  private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}

  private GradientDrawable nativeBackground(int fill,int outline,int radius){
    GradientDrawable bg=new GradientDrawable();
    bg.setColor(fill);
    bg.setCornerRadius(dp(radius));
    if(outline!=0)bg.setStroke(dp(1),outline);
    return bg;
  }

  private void buildNativeSplash(){
    nativeSplash=new LinearLayout(this);
    nativeSplash.setOrientation(LinearLayout.VERTICAL);
    nativeSplash.setGravity(Gravity.CENTER);
    nativeSplash.setBackgroundColor(0xff0c111a);
    TextView symbol=new TextView(this);
    symbol.setText("◎");symbol.setTextSize(56);
    symbol.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
    symbol.setTextColor(0xfff12c53);
    symbol.setGravity(Gravity.CENTER);
    nativeSplash.addView(symbol,new LinearLayout.LayoutParams(-1,dp(72)));
    TextView title=new TextView(this);
    title.setText("SB RADAR");
    title.setTextSize(25);title.setLetterSpacing(.13f);
    title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
    title.setTextColor(0xfff7f2f5);title.setGravity(Gravity.CENTER);
    nativeSplash.addView(title,new LinearLayout.LayoutParams(-1,dp(46)));
    TextView subtitle=new TextView(this);
    subtitle.setText("GOLDEN CLASSIC 57′  •  ML LOGREG V1 57′–59′");
    subtitle.setTextSize(10);subtitle.setLetterSpacing(.11f);
    subtitle.setTextColor(0xffbbaebc);subtitle.setGravity(Gravity.CENTER);
    nativeSplash.addView(subtitle,new LinearLayout.LayoutParams(-1,dp(27)));
    ProgressBar spinner=new ProgressBar(this,null,android.R.attr.progressBarStyleSmall);
    spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0xfff13f62));
    LinearLayout.LayoutParams spin=new LinearLayout.LayoutParams(dp(26),dp(26));
    spin.topMargin=dp(24);spin.gravity=Gravity.CENTER_HORIZONTAL;
    nativeSplash.addView(spinner,spin);
    TextView progressCaption=new TextView(this);
    progressCaption.setText("LIVE INTELLIGENCE  •  CONECTARE");
    progressCaption.setTextSize(10);progressCaption.setLetterSpacing(.12f);
    progressCaption.setTextColor(0xff83eacb);progressCaption.setGravity(Gravity.CENTER);
    nativeSplash.addView(progressCaption,new LinearLayout.LayoutParams(-1,dp(34)));
    android.animation.ObjectAnimator scaleX=android.animation.ObjectAnimator.ofFloat(symbol,View.SCALE_X,.82f,1.18f,.82f);
    android.animation.ObjectAnimator scaleY=android.animation.ObjectAnimator.ofFloat(symbol,View.SCALE_Y,.82f,1.18f,.82f);
    android.animation.ObjectAnimator flash=android.animation.ObjectAnimator.ofFloat(symbol,View.ALPHA,.62f,1f,.62f);
    for(android.animation.ObjectAnimator a:new android.animation.ObjectAnimator[]{scaleX,scaleY,flash}){
      a.setDuration(1500);a.setRepeatCount(android.animation.ValueAnimator.INFINITE);
      a.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
    }
    splashAnimator=new android.animation.AnimatorSet();splashAnimator.playTogether(scaleX,scaleY,flash);splashAnimator.start();
    title.setAlpha(0f);title.setTranslationY(dp(12));
    title.animate().alpha(1f).translationY(0f).setDuration(600).start();
    subtitle.setAlpha(0f);subtitle.animate().alpha(1f).setStartDelay(160).setDuration(700).start();
    nativeSurface.addView(nativeSplash,new FrameLayout.LayoutParams(-1,-1));
  }

  private void hideNativeSplash(){
    if(nativeSplash==null||nativeSplash.getVisibility()!=View.VISIBLE)return;
    LinearLayout splash=nativeSplash;
    if(splashAnimator!=null){splashAnimator.cancel();splashAnimator=null;}
    splash.animate().cancel();
    splash.animate().alpha(0f).setDuration(350)
      .setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(()->{
      if(splash==nativeSplash)splash.setVisibility(View.GONE);
    }).start();
  }

  private void buildNativeTabs(){
    nativeBottomTabs=new LinearLayout(this);
    nativeBottomTabs.setOrientation(LinearLayout.HORIZONTAL);
    nativeBottomTabs.setGravity(Gravity.CENTER_VERTICAL);
    nativeBottomTabs.setPadding(dp(8),dp(5),dp(8),dp(5));
    nativeBottomTabs.setBackgroundColor(0xff101923);
    for(int i=0;i<NATIVE_ROUTES.length;i++){
      final int n=i;
      if("orion".equals(NATIVE_ROUTES[i])||"slip".equals(NATIVE_ROUTES[i]))continue;
      LinearLayout cell=new LinearLayout(this);
      cell.setOrientation(LinearLayout.VERTICAL);
      cell.setGravity(Gravity.CENTER);
      cell.setPadding(dp(2),dp(5),dp(2),dp(5));
      cell.setClickable(true);cell.setFocusable(true);
      cell.setContentDescription(NATIVE_LABELS[i]);
      TextView symbol=new TextView(this);
      symbol.setText(NATIVE_GLYPHS[i]);
      symbol.setTextSize(24);symbol.setGravity(Gravity.CENTER);
      cell.addView(symbol,new LinearLayout.LayoutParams(-1,dp(29)));
      TextView label=new TextView(this);
      label.setText(NATIVE_LABELS[i]);
      label.setTextSize(i==1?8:9);label.setLetterSpacing(0f);
      label.setTypeface(Typeface.DEFAULT,Typeface.BOLD);label.setGravity(Gravity.CENTER);
      cell.addView(label,new LinearLayout.LayoutParams(-1,dp(20)));
      LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(60),1f);
      cp.setMargins(dp(2),0,dp(2),0);
      nativeBottomTabs.addView(cell,cp);
      nativeTabCells[i]=cell;nativeTabGlyphs[i]=symbol;nativeTabLabels[i]=label;
      cell.setOnTouchListener((v,e)->{SportsMotion.press(v,e.getActionMasked());return false;});
      cell.setOnClickListener(v->{
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if("live".equals(NATIVE_ROUTES[n]))showMatchCenter();else selectNativeTab(NATIVE_ROUTES[n]);
      });
      if("cutremur".equals(NATIVE_ROUTES[n]))cell.setOnLongClickListener(v->{
        if(!nativeTabsVisible)return false;
        boolean active=prefs.getBoolean("native_home_v24",true);
        new android.app.AlertDialog.Builder(this).setTitle("SB Radar · Home nativ")
          .setMessage(active?"Revino la monitorul clasic Sports Pro?":"Activează Home-ul nativ în aceeași aplicație. Fișele și celelalte secțiuni rămân cele existente.")
          .setNegativeButton("Renunță",null).setPositiveButton(active?"Monitor clasic":"Activează",(d,w)->{
            prefs.edit().putBoolean("native_home_v24",!active).apply();
            if(active)openLegacyCutremur(null);else showComposeCutremur(null);
          }).show();
        return true;
      });
    }
    nativeBottomTabs.setVisibility(View.GONE);
    root.addView(nativeBottomTabs,new LinearLayout.LayoutParams(-1,dp(70)));
    renderNativeTabState();
  }

  private void renderNativeTabState(){
    for(int i=0;i<NATIVE_ROUTES.length;i++){
      boolean active=NATIVE_ROUTES[i].equals(nativeActiveRoute)||("roi".equals(NATIVE_ROUTES[i])&&"slip".equals(nativeActiveRoute));
      if(nativeTabCells[i]==null)continue;
      boolean changed=nativeTabCells[i].isSelected()!=active;
      nativeTabCells[i].setBackground(nativeBackground(active?0xff20374a:0xff101923,
          active?0xff7fbcdf:0,14));
      nativeTabCells[i].setElevation(active?dp(5):0f);
      int tint=active?0xffe5f4ff:0xffa4afbf;
      nativeTabGlyphs[i].setTextColor(tint);
      nativeTabLabels[i].setTextColor(tint);
      nativeTabCells[i].setSelected(active);
      if(changed){
        TextView glyph=nativeTabGlyphs[i];
        glyph.animate().cancel();glyph.setScaleX(active?.72f:1f);glyph.setScaleY(active?.72f:1f);
        glyph.setTranslationY(active?dp(6):0f);
        glyph.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(active?420:240)
          .setInterpolator(new android.view.animation.OvershootInterpolator(active?.85f:.2f)).start();
      }
    }
  }

  private boolean isCutremurPage(String url){
    if(!isAppWebPage(url))return false;
    try{Uri u=Uri.parse(url);return "cutremur".equals(u.getQueryParameter("tab"))||"1".equals(u.getQueryParameter("cutremur"))||("live".equals(u.getQueryParameter("tab"))&&"0".equals(u.getQueryParameter("bet_id")));}catch(Exception e){return false;}
  }
  private boolean isAppWebPage(String url){
    if(url==null)return false;
    try{
      Uri u=Uri.parse(url);
      return "https".equals(u.getScheme())&&
        "ghost-equal-alert-v1.drix-beast-xray.workers.dev".equals(u.getHost())&&
        "/app".equals(u.getPath());
    }catch(Exception ignored){return false;}
  }

  /**
   * Always route native tabs to the SB Radar app. Admin /chrome-bridge and
   * /admin are separate HTML documents and do not define window.tab(...).
   * Simply calling tab() on them changes the native highlight but not the
   * WebView page, leaving Admin stuck over Radar/Slip/ROI.
   */
  private void selectNativeTab(String route){
    boolean valid=false;
    for(String candidate:NATIVE_ROUTES)if(candidate.equals(route)){valid=true;break;}
    if(!valid||web==null)return;
    nativeSportsReturnSection=null;
    routeGeneration++;
    closeNativeMatch();
    closeMatchCenter();
    if("cutremur".equals(route)&&prefs.getBoolean("native_home_v24",true)&&!token(this).isEmpty()){
      if(orionWinterSleigh!=null&&isAppWebPage(web.getUrl()))orionWinterSleigh.capture(web);
      closeComposeCutremur();showComposeCutremur(null);return;
    }
    boolean fromNative=nativeSportsView!=null;
    if(sportsMotion!=null&&(fromNative||!route.equals(nativeActiveRoute)||isCutremurPage(web.getUrl())))
      sportsMotion.begin(fromNative?nativeSportsView:web,1);
    closeComposeCutremur();
    nativeActiveRoute=route;
    renderNativeTabState();
    if("orion".equals(route)){
      if(orionResearchView==null){orionResearchView=new OrionResearchView(this);nativeSurface.addView(orionResearchView,new FrameLayout.LayoutParams(-1,-1));}
      orionResearchView.setVisibility(View.VISIBLE);
      orionResearchView.setPollingActive(isAppForeground());
      if(orionWinterSleigh==null)orionWinterSleigh=new OrionWinterSleigh(nativeSurface);
      if(isAppForeground())orionWinterSleigh.start(web);
      return;
    }
    if(orionWinterSleigh!=null)orionWinterSleigh.stop();
    if(orionResearchView!=null){orionResearchView.setPollingActive(false);orionResearchView.setVisibility(View.GONE);}
    if("cutremur".equals(route)||isCutremurPage(web.getUrl())||!isAppWebPage(web.getUrl())){
      // A real navigation restores the entire radar document and its listeners.
      web.loadUrl(BASE+"/app?tab="+route);
      return;
    }
    // Normal in-app transitions stay instant and do not reload WebView.
    web.evaluateJavascript(
      "try{if(typeof tab==='function'){tab('"+route+"')}"+
      "else{location.assign('/app?tab="+route+"')}}catch(e){location.assign('/app?tab="+route+"')}",value->{
        if(sportsMotion!=null)sportsMotion.reveal(web);
      });
  }

  private void showMatchCenter(){
    if(isFinishing()||nativeSurface==null||token(this).isEmpty())return;
    if(matchCenterShown)return;
    routeGeneration++;
    closeNativeMatch();
    if(sportsMotion!=null)sportsMotion.clear();
    closeComposeCutremur();
    if(orionWinterSleigh!=null)orionWinterSleigh.stop();
    if(orionResearchView!=null){orionResearchView.setPollingActive(false);orionResearchView.setVisibility(View.GONE);}
    matchCenterShown=true;nativeActiveRoute="live";renderNativeTabState();
    web.setVisibility(View.GONE);web.onPause();
    if(matchCenterView==null){matchCenterView=new MatchCenterView(this);nativeSurface.addView(matchCenterView,new FrameLayout.LayoutParams(-1,-1));}
    matchCenterView.setVisibility(View.VISIBLE);matchCenterView.bringToFront();matchCenterView.setActive(isAppForeground());showNativeTabs(true);
    if(orionWinterSleigh==null)orionWinterSleigh=new OrionWinterSleigh(nativeSurface);
    orionWinterSleigh.setCompact(true);if(isAppForeground())orionWinterSleigh.start(web);
    hideNativeSplash();
  }
  private void closeMatchCenter(){
    if(!matchCenterShown)return;
    matchCenterShown=false;if(orionWinterSleigh!=null){orionWinterSleigh.stop();orionWinterSleigh.setCompact(false);}if(matchCenterView!=null){matchCenterView.setActive(false);matchCenterView.setVisibility(View.GONE);}
    if(web!=null){web.setVisibility(View.VISIBLE);web.onResume();}
  }
  private void showComposeCutremur(String eventId){showComposeCutremur(eventId,"monitor");}
  private void showComposeCutremur(String eventId,String initialSection){
    closeNativeMatch();
    if(nativeSurface==null||isFinishing()||token(this).isEmpty())return;
    if(orionWinterSleigh!=null)orionWinterSleigh.stop();
    if(orionResearchView!=null){orionResearchView.setPollingActive(false);orionResearchView.setVisibility(View.GONE);}
    if(nativeSportsView!=null)return;
    nativeSportsSection=initialSection;
    if(sportsMotion!=null)sportsMotion.clear();
    nativeActiveRoute="cutremur";renderNativeTabState();
    web.stopLoading();web.loadUrl("about:blank");web.setVisibility(View.GONE);web.onPause();
    // The parking document is deliberately not a navigation destination.
    hideNativeSplash();
    nativeSportsView=SportsNativeHome.create(this,section->openSportsSection(section),()->{
      openLegacyCutremur(null);
    },initialSection);
    nativeSurface.addView(nativeSportsView,new FrameLayout.LayoutParams(-1,-1));
    nativeSportsView.setAlpha(1f);nativeSportsView.setTranslationX(0f);nativeSportsView.bringToFront();
    showNativeTabs(true);
    if(orionWinterSleigh==null)orionWinterSleigh=new OrionWinterSleigh(nativeSurface);if(isAppForeground())orionWinterSleigh.startCached();
  }
  private void closeComposeCutremur(){
    if(nativeSportsView==null)return;
    if(orionWinterSleigh!=null)orionWinterSleigh.stop();
    androidx.compose.ui.platform.ComposeView old=nativeSportsView;nativeSportsView=null;
    old.disposeComposition();nativeSurface.removeView(old);
    web.setVisibility(View.VISIBLE);web.onResume();
  }
  private void showNativeMatch(String id,String deck){showNativeMatch(id,deck,"chart");}
  private void showNativeMatch(String id,String deck,String initialView){
    if(isFinishing()||nativeMatchView!=null||matchCenterShown||token(this).isEmpty())return;
    if(nativeSportsView==null&&!isCutremurPage(web.getUrl()))return;
    if(id==null||!id.matches("[0-9]{1,16}"))return;
    java.util.ArrayList<String> ids=new java.util.ArrayList<>();
    if(deck!=null&&deck.length()<100)for(String d:deck.split(","))if(d.matches("[0-9]{1,16}")&&!ids.contains(d)&&ids.size()<3)ids.add(d);
    if(!ids.contains(id)){ids.clear();ids.add(id);}
    final boolean fromNative=nativeSportsView!=null;
    if(sportsMotion!=null)sportsMotion.begin(fromNative?nativeSportsView:web,1);
    if(fromNative)nativeSportsView.setVisibility(View.INVISIBLE);
    web.setVisibility(View.INVISIBLE);web.onPause();
    nativeMatchView=NativeSports.createMatch(this,id,ids,()->closeNativeMatch(),selected->{
      closeNativeMatch();
      if(selected!=null&&selected.matches("[0-9]{1,16}")){
        if(nativeSportsView!=null){nativeSportsReturnSection=nativeSportsSection;closeComposeCutremur();}
        web.loadUrl(BASE+"/app?tab=cutremur&cutremur=1&event_id="+selected+"&native_classic=1");
      }
    },initialView);
    nativeSurface.addView(nativeMatchView,new FrameLayout.LayoutParams(-1,-1));
    if(sportsMotion!=null){sportsMotion.raiseCover();final View next=nativeMatchView;next.post(()->{if(next==nativeMatchView)sportsMotion.reveal(next);});}
    if(orionWinterSleigh==null)orionWinterSleigh=new OrionWinterSleigh(nativeSurface);if(isAppForeground()){if(fromNative)orionWinterSleigh.startCached();else orionWinterSleigh.start(web);}
  }
  private void closeNativeMatch(){
    if(nativeMatchView==null)return;
    if(orionWinterSleigh!=null)orionWinterSleigh.stop();
    androidx.compose.ui.platform.ComposeView old=nativeMatchView;nativeMatchView=null;
    if(sportsMotion!=null&&!isFinishing())sportsMotion.begin(old,-1);
    old.disposeComposition();nativeSurface.removeView(old);
    if(nativeSportsView!=null){
      web.setVisibility(View.GONE);
      nativeSportsView.setVisibility(View.VISIBLE);nativeSportsView.bringToFront();
      if(sportsMotion!=null){sportsMotion.raiseCover();sportsMotion.reveal(nativeSportsView);}
      if(orionWinterSleigh!=null&&isAppForeground())orionWinterSleigh.startCached();
    }else{
      web.setVisibility(View.VISIBLE);web.onResume();
      if(sportsMotion!=null)sportsMotion.reveal(web);
    }
  }
  private void openSportsSection(String section){
    if(section==null)return;
    String path;
    if(section.startsWith("event:")){String[] target=section.substring(6).split(":",2);if(!target[0].matches("[0-9]{1,16}"))return;String view=target.length>1&&java.util.Arrays.asList("live","chart","news","replay").contains(target[1])?target[1]:"live";path="/app?tab=cutremur&cutremur=1&event_id="+target[0]+"&native_classic=1&view="+view;}
    else{String target=section.startsWith("legacy:")?section.substring(7):section;if(!java.util.Arrays.asList("top3","breaking","news","radar","archive","extrem","dna","calendar").contains(target))return;path="/app?tab=cutremur&section="+target+"&native_classic=1";}
    if(nativeSportsView!=null)nativeSportsReturnSection=nativeSportsSection;
    if(sportsMotion!=null)sportsMotion.begin(nativeSportsView,1);
    closeComposeCutremur();nativeActiveRoute="cutremur";renderNativeTabState();web.loadUrl(BASE+path);
  }
  private void openLegacyCutremur(String eventId){
    if(nativeSportsView!=null)nativeSportsReturnSection=nativeSportsSection;
    if(sportsMotion!=null)sportsMotion.begin(nativeSportsView!=null?nativeSportsView:web,-1);
    closeComposeCutremur();nativeActiveRoute="cutremur";renderNativeTabState();
    String path="/app?tab=cutremur&native_classic=1";
    if(eventId!=null&&eventId.matches("[0-9]{1,16}"))path+="&cutremur=1&event_id="+eventId;
    web.loadUrl(BASE+path);
  }
  private void showNativeTabs(boolean enabled){
    if(matchCenterShown&&!enabled)return;
    nativeTabsVisible=enabled;
    if(!enabled&&orionWinterSleigh!=null)orionWinterSleigh.stop();
    if(!enabled&&orionResearchView!=null){orionResearchView.setPollingActive(false);orionResearchView.setVisibility(View.GONE);}
    if(nativeBottomTabs!=null)
      nativeBottomTabs.setVisibility(enabled?View.VISIBLE:View.GONE);
    if(enabled&&pendingOrionNotice){pendingOrionNotice=false;selectNativeTab("orion");}
  }

  private void selectNativeTabFromWeb(String route){
    if(matchCenterShown)return;
    if(orionResearchView!=null&&orionResearchView.getVisibility()==View.VISIBLE)return;
    for(String candidate:NATIVE_ROUTES)if(candidate.equals(route)){
      nativeActiveRoute=route;renderNativeTabState();return;
    }
  }

  private void showOffline(){
    if(matchCenterShown)return;
    closeNativeMatch();
    if(sportsMotion!=null)sportsMotion.clear();
    closeComposeCutremur();
    String page="<!doctype html><html lang='ro'><meta name='viewport' content='width=device-width,initial-scale=1'><body style='background:#101719;color:#f3f4f7;font:16px system-ui;padding:34px;text-align:center'><div style='font-size:50px'>📡</div><h2>SB Radar este offline</h2><p>Nu putem încărca datele acum. Verifică Wi-Fi sau datele mobile.</p><button style='padding:13px 25px;border:0;border-radius:12px;background:#ed2944;color:white' onclick='DrixNative.retry()'>Reîncearcă</button></body></html>";
    showNativeTabs(false);
    hideNativeSplash();
    web.loadDataWithBaseURL(BASE+"/app",page,"text/html","UTF-8",null);
  }
  private void openIntent(Intent intent){
    nativeSportsReturnSection=null;
    routeGeneration++;closeNativeMatch();closeMatchCenter();
    pendingOrionNotice=intent!=null&&OrionTicketNotifier.STAGE.equals(intent.getStringExtra("stage"))
        &&"orion".equals(intent.getStringExtra("tab"));
    if(pendingOrionNotice&&nativeTabsVisible){pendingOrionNotice=false;selectNativeTab("orion");return;}
    String tab="cutremur",id=null,bet=null;
    Uri u=intent==null?null:intent.getData();
    if(intent!=null&&"PULS_V5_INFO".equals(intent.getStringExtra("stage"))&&!token(this).isEmpty()){closeComposeCutremur();showComposeCutremur(null,"puls");return;}
    boolean dnaIntent=(intent!=null&&"MARKET_DNA_INFO".equals(intent.getStringExtra("stage")))||(u!=null&&isAppWebPage(u.toString())&&"dna".equals(u.getQueryParameter("section")));
    if(dnaIntent&&!token(this).isEmpty()){String focus=u!=null?u.getQueryParameter("dna_event_id"):intent.getStringExtra("event_id");closeComposeCutremur();showComposeCutremur(null,focus!=null&&focus.matches("[0-9]{1,16}")?"dna:"+focus:"dna");return;}
    if(u!=null&&isAppWebPage(u.toString())&&"cutremur".equals(u.getQueryParameter("tab"))&&u.getQueryParameter("event_id")==null&&!"1".equals(u.getQueryParameter("native_classic"))&&!token(this).isEmpty()&&prefs.getBoolean("native_home_v24",true)){String section=u.getQueryParameter("section");if(section==null||"external".equals(section)||"news-intelligence".equals(section))section="monitor";if("radar".equals(section)||"archive".equals(section))section="extrem";if(java.util.Arrays.asList("monitor","top3","extrem","calendar").contains(section)){closeComposeCutremur();showComposeCutremur(null,section);return;}}
    if(u!=null){tab="cutremur".equals(u.getQueryParameter("tab"))||"1".equals(u.getQueryParameter("cutremur"))?"cutremur":"slip".equals(u.getQueryParameter("tab"))?"slip":"live";id=u.getQueryParameter("event_id");bet=u.getQueryParameter("bet_id");}
    else if(intent!=null){
      // FCM notification payloads from Android's system tray have extras, not a URI.
      String stage=intent.getStringExtra("stage");
      String requestedTab=intent.getStringExtra("tab");
      id=intent.getStringExtra("event_id");
      bet=intent.getStringExtra("bet_id");
      if(stage!=null||requestedTab!=null||id!=null||bet!=null)tab="CUTREMUR_PREMATCH_INFO".equals(stage)||"cutremur".equals(requestedTab)?"cutremur":"BET_WON".equals(stage)||"slip".equals(requestedTab)?"slip":"live";
    }
    String path="/app?tab="+tab;
    if(u!=null&&"cutremur".equals(tab)&&id==null){
      String section=u.getQueryParameter("section");
      if(section!=null&&java.util.Arrays.asList("top3","breaking","news","radar","archive","extrem","dna").contains(section))path+="&section="+section;
    }
    if(id!=null&&id.matches("[0-9]{1,16}"))path+="&event_id="+id;
    if("cutremur".equals(tab)&&id!=null&&id.matches("[0-9]{1,16}"))path+="&cutremur=1";
    else if(bet!=null&&bet.matches("[0-9]{1,16}"))path+="&bet_id="+bet;
    if("cutremur".equals(tab)&&id==null&&u==null&&bet==null
        &&(intent==null||(intent.getStringExtra("stage")==null&&intent.getStringExtra("tab")==null))
        &&prefs.getBoolean("native_home_v24",true)&&!token(this).isEmpty()){
      showComposeCutremur(null);return;
    }
    if(sportsMotion!=null&&nativeTabsVisible)sportsMotion.begin(nativeSportsView!=null?nativeSportsView:web,1);
    closeComposeCutremur();showNativeTabs(false);
    web.loadUrl(BASE+path);
  }
  private void acknowledgeAlert(Intent i){
    if(i!=null&&(OrionTicketNotifier.STAGE.equals(i.getStringExtra("stage"))||"EXTERNAL_EXTREME_INFO".equals(i.getStringExtra("stage"))))return;
    int id=i==null?0:i.getIntExtra("sb_alert_id",0);
    if(id>0)AlertService.dismiss(this,id);
    else AlertService.silence(this);
  }
  @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);acknowledgeAlert(i);if(web!=null)openIntent(i);}
  @Override public void onBackPressed(){
    if(matchCenterShown){if(matchCenterView!=null&&matchCenterView.back())return;selectNativeTab("cutremur");return;}
    if(nativeMatchView!=null){closeNativeMatch();return;}
    if(nativeSportsView!=null){
      if(getOnBackPressedDispatcher().hasEnabledCallbacks())getOnBackPressedDispatcher().onBackPressed();
      else if(!"monitor".equals(nativeSportsSection)){closeComposeCutremur();showComposeCutremur(null,"monitor");}
      else moveTaskToBack(true);
      return;
    }
    if(nativeSportsReturnSection!=null&&prefs.getBoolean("native_home_v24",true)&&!token(this).isEmpty()){
      String destination=nativeSportsReturnSection;nativeSportsReturnSection=null;routeGeneration++;
      if(sportsMotion!=null)sportsMotion.clear();web.stopLoading();showComposeCutremur(null,destination);return;
    }
    if(web!=null&&"about:blank".equals(web.getUrl())&&!token(this).isEmpty()){selectNativeTab("cutremur");return;}
    if(orionResearchView!=null&&orionResearchView.getVisibility()==View.VISIBLE){selectNativeTab("live");return;}
    if(web!=null&&web.getUrl()!=null&&web.getUrl().startsWith(BASE)&&!isAppWebPage(web.getUrl())){
      // Android back from Chrome/Admin returns to the profile in the SB Radar app.
      selectNativeTab("profile");
    }else if(web!=null&&isCutremurPage(web.getUrl())&&prefs.getBoolean("native_home_v24",true)){
      web.evaluateJavascript("(function(){try{return !!document.querySelector('.sb-sheet')||new URLSearchParams(location.search).has('event_id')}catch(e){return true}})()",value->{
        if(nativeSportsView!=null||isFinishing())return;
        if("false".equals(value)||!token(this).isEmpty())showComposeCutremur(null);
        else openLegacyCutremur(null);
      });
    }else if(web!=null&&web.canGoBack()){
      android.webkit.WebBackForwardList history=web.copyBackForwardList();int prev=history.getCurrentIndex()-1;
      if(prev>=0&&"about:blank".equals(history.getItemAtIndex(prev).getUrl())&&!token(this).isEmpty())selectNativeTab("cutremur");
      else web.goBack();
    }else super.onBackPressed();
  }
  @Override protected void onResume(){
    super.onResume();
    appForeground=true;
    if(matchCenterShown&&matchCenterView!=null){matchCenterView.setActive(true);if(orionWinterSleigh!=null)orionWinterSleigh.start(web);}
    if((nativeSportsView!=null||nativeMatchView!=null)&&orionWinterSleigh!=null)orionWinterSleigh.startCached();
    if(orionResearchView!=null&&orionResearchView.getVisibility()==View.VISIBLE){
      orionResearchView.setPollingActive(true);
      if(orionWinterSleigh!=null)orionWinterSleigh.start(web);
    }
    pulseTimer.removeCallbacks(pulseTick);
    pulseTimer.post(pulseTick);
    tiltCalSamples=0;tiltSumP=0;tiltSumW=0;
    tiltFilteredP=Float.NaN;tiltFilteredW=Float.NaN;
    tiltTargetP=48f;tiltTargetW=-12f;
    tiltSmoothP=48f;tiltSmoothW=-12f;
    tiltPublishedP=Float.NaN;tiltPublishedW=Float.NaN;lastTiltFrameMs=0;
    if(tiltSensorManager!=null&&gravitySensor!=null)
      tiltSensorManager.registerListener(this,gravitySensor,SensorManager.SENSOR_DELAY_GAME);
  }
  @Override protected void onPause(){
    appForeground=false;
    if(matchCenterView!=null)matchCenterView.setActive(false);
    if(orionWinterSleigh!=null)orionWinterSleigh.stop();
    if(orionResearchView!=null)orionResearchView.setPollingActive(false);
    pulseTimer.removeCallbacks(pulseTick);
    SystemPulse.heartbeat(this,false);
    if(tiltSensorManager!=null)tiltSensorManager.unregisterListener(this);
    super.onPause();
  }
  @Override protected void onDestroy(){
    if(matchCenterView!=null)matchCenterView.dispose();
    closeNativeMatch();
    if(sportsMotion!=null)sportsMotion.clear();
    closeComposeCutremur();
    if(orionWinterSleigh!=null){orionWinterSleigh.destroy();orionWinterSleigh=null;}
    super.onDestroy();
  }
  @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
  @Override public void onSensorChanged(SensorEvent e){
    if(e.sensor!=gravitySensor||web==null||e.values.length<3||!web.isShown())return;
    if(nativeTabsVisible&&!"live".equals(nativeActiveRoute))return;
    long now=SystemClock.elapsedRealtime();
    if(now-lastTiltFrameMs<65)return; // Cap work to ~15fps when visible.
    lastTiltFrameMs=now;
    float x=e.values[0],y=e.values[1],z=e.values[2];
    if(!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(z))return;
    float p=(float)Math.toDegrees(Math.atan2(-y,Math.max(1.0,Math.abs(z))));
    float w=(float)Math.toDegrees(Math.atan2(x,Math.max(1.0,Math.hypot(y,z))));

    // Allow gravity/accelerometer to settle before establishing the neutral pose.
    if(tiltCalSamples<8){
      tiltSumP+=p;tiltSumW+=w;tiltCalSamples++;
      if(tiltCalSamples==8){
        tiltBaseP=tiltSumP/8f;tiltBaseW=tiltSumW/8f;
        tiltFilteredP=tiltBaseP;tiltFilteredW=tiltBaseW;
      }
      return;
    }

    // Two filters: suppress raw sensor noise, then smooth the camera.
    tiltFilteredP+=(p-tiltFilteredP)*0.13f;
    tiltFilteredW+=(w-tiltFilteredW)*0.13f;
    float nextP=tiltClamp(48f+tiltDeadZone(tiltFilteredP-tiltBaseP,1.7f)*0.40f,30f,56f);
    float nextW=tiltClamp(-12f+tiltDeadZone(tiltFilteredW-tiltBaseW,1.6f)*0.72f,-34f,34f);
    // Hysteresis prevents camera jumps even if the phone is held perfectly still.
    if(Math.abs(nextP-tiltTargetP)>0.60f)tiltTargetP=nextP;
    if(Math.abs(nextW-tiltTargetW)>0.60f)tiltTargetW=nextW;
    tiltSmoothP+=(tiltTargetP-tiltSmoothP)*0.17f;
    tiltSmoothW+=(tiltTargetW-tiltSmoothW)*0.17f;
    if(Math.abs(tiltSmoothP-tiltTargetP)<0.08f)tiltSmoothP=tiltTargetP;
    if(Math.abs(tiltSmoothW-tiltTargetW)<0.08f)tiltSmoothW=tiltTargetW;
    if(Float.isFinite(tiltPublishedP)&&Float.isFinite(tiltPublishedW)&&
        Math.abs(tiltSmoothP-tiltPublishedP)<0.13f&&Math.abs(tiltSmoothW-tiltPublishedW)<0.13f)return;
    tiltPublishedP=tiltSmoothP;tiltPublishedW=tiltSmoothW;
    // Never write CSS from both native and browser sensor listeners.
    String js="try{if(!document.hidden&&window.__sbNativeTiltSet)window.__sbNativeTiltSet("+
      Float.toString(tiltSmoothP)+","+Float.toString(tiltSmoothW)+");}catch(e){}";
    web.evaluateJavascript(js,null);
  }
  private void startRadar(){
    prefs.edit().putBoolean("monitor",true).apply();
    Intent i=new Intent(this,AlertService.class);i.setAction("START");
    try{if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}catch(Exception e){Toast.makeText(this,"Monitorul nu a pornit. Verifică permisiunile.",Toast.LENGTH_LONG).show();}
  }
  private void stopRadar(){prefs.edit().putBoolean("monitor",false).apply();stopService(new Intent(this,AlertService.class));}
  public class NativeBridge{
    @JavascriptInterface public void setNativeTabsVisible(boolean enabled){
      runOnUiThread(()->showNativeTabs(enabled));
    }
    @JavascriptInterface public void setNativeTabActive(String route){
      runOnUiThread(()->selectNativeTabFromWeb(route));
    }
    @JavascriptInterface public boolean sportsMatch(String id,String deck){
      if(id==null||!id.matches("[0-9]{1,16}")||token(MainActivity.this).isEmpty())return false;
      // Only accept the existing authenticated app document; no external URLs or commands.
      runOnUiThread(()->showNativeMatch(id,deck));
      return true;
    }
    @JavascriptInterface public void sportsHome(){
      runOnUiThread(()->{
        if(isCutremurPage(web.getUrl())&&prefs.getBoolean("native_home_v24",true)){Uri u=Uri.parse(web.getUrl());if(u.getQueryParameter("event_id")==null&&!"1".equals(u.getQueryParameter("native_classic"))){String section=u.getQueryParameter("section");if(section==null||"external".equals(section)||"news-intelligence".equals(section))section="monitor";if(java.util.Arrays.asList("monitor","dna","top3","extrem","calendar").contains(section))showComposeCutremur(null,section);}}
      });
    }
    @JavascriptInterface public String getToken(){return token(MainActivity.this);}
    @JavascriptInterface public String getAppVersion(){return APP_VERSION;}
    @JavascriptInterface public String getFcmStatus(){return FirebaseBootstrap.status(MainActivity.this);}
    @JavascriptInterface public String getFullscreenDiagnostics(){
      try{
        android.app.NotificationManager n=(android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        JSONObject j=new JSONObject();
        j.put("apk",APP_VERSION);
        j.put("fsi_permission",Build.VERSION.SDK_INT<34||n.canUseFullScreenIntent());
        j.put("last_fcm_ms",prefs.getLong("fcm_last_received_ms",0));
        j.put("last_fcm_priority",prefs.getString("fcm_last_priority",""));
        j.put("last_fsi_requested",prefs.getBoolean("fcm_last_fsi_requested",false));
        j.put("last_notification_importance",prefs.getInt("fcm_last_channel_importance",0));
        j.put("last_fcm_label",prefs.getString("fcm_last_signal",""));
        return j.toString();
      }catch(Exception e){return "{}";}
    }
    @JavascriptInterface public String isMonitoring(){return prefs.getBoolean("monitor",false)?"true":"false";}
    @JavascriptInterface public void startMonitor(){runOnUiThread(()->startRadar());}
    @JavascriptInterface public void stopMonitor(){runOnUiThread(()->stopRadar());}
    @JavascriptInterface public void retry(){runOnUiThread(()->enrollAndOpen());}
    @JavascriptInterface public void testNotification(){runOnUiThread(()->AlertService.testAlert(MainActivity.this,"GOLDEN TICKET"));}
    @JavascriptInterface public void testGoldenAlert(){runOnUiThread(()->AlertService.testAlert(MainActivity.this,"GOLDEN TICKET"));}
    @JavascriptInterface public void testMlAlert(){runOnUiThread(()->AlertService.testAlert(MainActivity.this,"ML"));}
    @JavascriptInterface public void testGapAlert(){runOnUiThread(()->AlertService.testAlert(MainActivity.this,"GAP NAVY"));}
    @JavascriptInterface public void openOrionResearch(){runOnUiThread(()->{if(isAppWebPage(web.getUrl()))selectNativeTab("orion");});}
    @JavascriptInterface public void openAdminConsole(){runOnUiThread(()->startActivity(new Intent(MainActivity.this,AdminConsoleActivity.class)));}
    @JavascriptInterface public void autoTicketPlaced(String ticketId,String fixture,double stake){runOnUiThread(()->AutoTicketNotifier.post(MainActivity.this,ticketId,fixture,"",stake));}
    @JavascriptInterface public void setupFullScreenAlerts(){runOnUiThread(()->openFullScreenSettings());}
  }
}