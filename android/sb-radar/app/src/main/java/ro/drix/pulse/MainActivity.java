package ro.drix.pulse;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.net.*;
import java.io.*;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.*;
import kotlinx.coroutines.flow.MutableStateFlow;
import kotlinx.coroutines.flow.StateFlowKt;

/** Personal native shell. No WebView, commercial account or JavaScript bridge. */
public class MainActivity extends androidx.activity.ComponentActivity {
 static final String BASE="https://ghost-equal-alert-v1.drix-beast-xray.workers.dev";
 static final String APP_VERSION=BuildConfig.VERSION_NAME;
 static final String PREF_NAME="drix_pulse";
 private static final String ACCESS="https://sb-radar-system-pulse-v1.drix-beast-xray.workers.dev/v1/personal/access";
 private static volatile boolean appForeground=false;
 static boolean isAppForeground(){return appForeground;}
 static String token(Context c){return c.getSharedPreferences(PREF_NAME,MODE_PRIVATE).getString("token","");}
 static String readHttp(String url,String token,String payload)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
  try{
   c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(12000);c.setUseCaches(false);
   c.setRequestProperty("Accept","application/json");
   if(token!=null&&!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);
   if(payload!=null){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream os=c.getOutputStream()){os.write(payload.getBytes("UTF-8"));}}
   int status=c.getResponseCode();if(status<200||status>=300)throw new IOException("HTTP "+status);
   try(InputStream is=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
    byte[] b=new byte[4096];int n;while((n=is.read(b))!=-1){if(out.size()+n>10000000)throw new IOException("response limit");out.write(b,0,n);}return out.toString("UTF-8");
   }
  }finally{c.disconnect();}
 }
 final MutableStateFlow<String> routeRequest=StateFlowKt.MutableStateFlow("monitor");
 int nativeHomeScroll=0;
 private final Handler timer=new Handler(Looper.getMainLooper());
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private SharedPreferences prefs;
 private FrameLayout content;
 private LinearLayout tabs;
 private androidx.compose.ui.platform.ComposeView nativeHome;
 private final TextView[] tabViews=new TextView[4];
 private final String[] routes={"monitor","extrem","aisi","system"};
 private final String[] labels={"Radar","Extrem","AISI","System Pulse"};
 private final ImageView[] tabIcons=new ImageView[4];
 private FrameLayout navFrame;
 private View navIndicator;
 private String selected="",pairCode="";
 private long pairExpires=0;
 private boolean authorized=false,busy=false,claimed=false;
 private final Runnable tick=new Runnable(){public void run(){
  if(!appForeground||isFinishing()||isDestroyed())return;
  if(authorized){SystemPulse.heartbeat(MainActivity.this,true);timer.postDelayed(this,30000);}
  else{checkAccess(false);timer.postDelayed(this,5000);}
 }};
 private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 private boolean alive(){return !isFinishing()&&!isDestroyed();}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  getWindow().setStatusBarColor(0xff0b1018);getWindow().setNavigationBarColor(0xff0b1018);
  prefs=getSharedPreferences(PREF_NAME,MODE_PRIVATE);
  if(prefs.getString("device_id","").isEmpty()||token(this).isEmpty()){
   byte[] v=new byte[32];new SecureRandom().nextBytes(v);
   prefs.edit().putString("device_id",UUID.randomUUID().toString()).putString("token",Base64.getUrlEncoder().withoutPadding().encodeToString(v)).commit();
  }
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff0b1018);
  content=new FrameLayout(this);root.addView(content,new LinearLayout.LayoutParams(-1,0,1f));
  tabs=new LinearLayout(this);tabs.setGravity(Gravity.CENTER);tabs.setPadding(dp(6),0,dp(6),0);tabs.setBackgroundColor(0xff111a26);
  navFrame=new FrameLayout(this);navFrame.setBackgroundColor(0xff111a26);
  navFrame.addView(tabs,new FrameLayout.LayoutParams(-1,-1));
  navIndicator=new View(this);android.graphics.drawable.GradientDrawable pill=new android.graphics.drawable.GradientDrawable();pill.setColor(0xff7be5b9);pill.setCornerRadius(dp(3));navIndicator.setBackground(pill);
  FrameLayout.LayoutParams marker=new FrameLayout.LayoutParams(dp(26),dp(3),Gravity.TOP|Gravity.LEFT);navFrame.addView(navIndicator,marker);
  for(int i=0;i<routes.length;i++){
   final int k=i;LinearLayout cell=new LinearLayout(this);cell.setOrientation(LinearLayout.VERTICAL);cell.setGravity(Gravity.CENTER);cell.setContentDescription(labels[i]);cell.setClickable(true);cell.setFocusable(true);
   ImageView iv=new ImageView(this);iv.setImageDrawable(new NavGlyph(i,0xff9aaabd));cell.addView(iv,new LinearLayout.LayoutParams(dp(23),dp(23)));tabIcons[i]=iv;
   TextView v=new TextView(this);v.setText(labels[i]);v.setTextSize(10);v.setGravity(Gravity.CENTER);v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);v.setPadding(0,dp(4),0,0);cell.addView(v,new LinearLayout.LayoutParams(-1,-2));tabViews[i]=v;
   tabs.addView(cell,new LinearLayout.LayoutParams(0,-1,1f));
   cell.setOnClickListener(z->{if(authorized){z.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);routeRequest.setValue(routes[k]);}});
  }
  navFrame.addOnLayoutChangeListener((v,l,t,r,bt,ol,ot,orr,obt)->{if(r-l!=orr-ol)positionIndicator(false);});
  root.addView(navFrame,new LinearLayout.LayoutParams(-1,dp(58)));navFrame.setVisibility(View.GONE);
  setContentView(root);showStartup();checkAccess(true);
 }
 private JSONObject access(String body)throws Exception{return new JSONObject(readHttp(ACCESS,token(this),body));}
 private String newCode(){byte[] bytes=new byte[8];new SecureRandom().nextBytes(bytes);StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02X",b&255));return s.toString();}
 private void checkAccess(boolean force){
  if(busy||authorized||!alive())return;busy=true;
  io.execute(()->{
   try{
    if(!claimed||force){
     JSONObject j=new JSONObject().put("device_id",prefs.getString("device_id","")).put("token",token(this)).put("model",Build.MANUFACTURER+" "+Build.MODEL).put("os_version",Build.VERSION.RELEASE).put("app_version",APP_VERSION);
     JSONObject claim=new JSONObject(readHttp(BASE+"/api/mobile/claim",null,j.toString()));if(!claim.optBoolean("ok"))throw new IOException("claim");
     claimed=true;
    }
    JSONObject r=access(null);String state=r.optString("state");
    if("AUTHORIZED".equals(state)){
     runOnUiThread(()->{if(alive()){busy=false;openAuthorized();}});return;
    }
    if("PAIR_REQUIRED".equals(state)){
     if(pairCode.isEmpty()||System.currentTimeMillis()>=pairExpires){
      pairCode=newCode();JSONObject p=access(new JSONObject().put("action","request").put("code",pairCode).toString());pairExpires=p.optLong("expires_ms");
      if("AUTHORIZED".equals(p.optString("state"))){runOnUiThread(()->{if(alive()){busy=false;openAuthorized();}});return;}
      if(!p.optBoolean("ok")||pairExpires<=System.currentTimeMillis())throw new IOException("pair request");
     }
     runOnUiThread(()->{if(alive()){busy=false;showAccess("Asociază acest telefon",true);}});return;
    }
    runOnUiThread(()->{if(alive()){busy=false;showAccess("Accesul dispozitivului necesită verificare.",false);}});
   }catch(Exception e){runOnUiThread(()->{if(alive()){busy=false;showAccess("Conexiune sau autorizare indisponibilă. Reîncearcă.",false);}});}
  });
 }
 private void showStartup(){
  if(authorized||!alive())return;navFrame.setVisibility(View.GONE);content.removeAllViews();
  LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);col.setGravity(Gravity.CENTER);col.setPadding(dp(28),dp(28),dp(28),dp(28));col.setBackgroundColor(0xff0b1018);
  ImageView icon=new ImageView(this);icon.setImageResource(getApplicationInfo().icon);icon.setContentDescription("SB Radar");col.addView(icon,new LinearLayout.LayoutParams(dp(70),dp(70)));
  TextView title=new TextView(this);title.setText("SB Radar");title.setTextColor(Color.WHITE);title.setTextSize(28);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setGravity(Gravity.CENTER);title.setPadding(0,dp(16),0,dp(4));col.addView(title);
  TextView status=new TextView(this);status.setText("Se sincronizează radarul");status.setTextColor(0xffaebac7);status.setTextSize(13);status.setGravity(Gravity.CENTER);col.addView(status);
  ProgressBar progress=new ProgressBar(this);progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0xff7be5b9));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(26),dp(26));lp.topMargin=dp(24);col.addView(progress,lp);
  content.addView(col,new FrameLayout.LayoutParams(-1,-1));
 }
 private void showAccess(String message,boolean pair){
  if(authorized||!alive())return;navFrame.setVisibility(View.GONE);content.removeAllViews();
  LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);col.setGravity(Gravity.CENTER);col.setPadding(dp(26),dp(28),dp(26),dp(28));
  TextView title=new TextView(this);title.setText("SB RADAR");title.setTextColor(Color.WHITE);title.setTextSize(30);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setGravity(Gravity.CENTER);col.addView(title);
  TextView status=new TextView(this);status.setText(message);status.setTextColor(0xffbac8d6);status.setTextSize(16);status.setGravity(Gravity.CENTER);status.setPadding(0,dp(16),0,dp(16));col.addView(status);
  if(pair){
   TextView code=new TextView(this);code.setText(pairCode.replaceAll("(.{4})(?!$)","$1 "));code.setTextColor(0xff7be5b9);code.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);code.setTextSize(21);code.setTextIsSelectable(true);code.setGravity(Gravity.CENTER);col.addView(code);
   TextView help=new TextView(this);help.setText("Pe telefonul principal: System Pulse → Asociază telefon. Introdu codul și confirmă modelul. Codul expiră în 5 minute. Nu este necesar cont sau licență introdusă manual.");help.setTextColor(0xffbac8d6);help.setTextSize(13);help.setGravity(Gravity.CENTER);help.setPadding(0,dp(12),0,dp(12));col.addView(help);
  }
  Button retry=new Button(this);retry.setText(pair?"Verifică asocierea":"Reîncearcă");retry.setOnClickListener(v->checkAccess(!pair));col.addView(retry);
  content.addView(col,new FrameLayout.LayoutParams(-1,-1));
 }
 private void openAuthorized(){
  if(authorized||!alive())return;authorized=true;pairCode="";pairExpires=0;content.removeAllViews();
  routeRequest.setValue(intentRoute(getIntent()));nativeHome=SportsNativeHome.create(this,s->routeRequest.setValue(s),()->routeRequest.setValue("monitor"),routeRequest.getValue());
  content.addView(nativeHome,new FrameLayout.LayoutParams(-1,-1));navFrame.setVisibility(View.VISIBLE);reportSportsSection(routeRequest.getValue());
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);
  startRadar();FirebaseBootstrap.onClaimReady(this);SystemPulse.heartbeat(this,appForeground);
 }
 void approveDevice(){
  if(!authorized||!alive())return;
  EditText input=new EditText(this);input.setSingleLine(true);input.setTextColor(Color.WHITE);input.setHint("Codul telefonului secundar");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
  new AlertDialog.Builder(this).setTitle("Asociază telefon").setMessage("Introdu codul afișat pe telefonul secundar. Verifică modelul înainte de confirmare.").setView(input).setNegativeButton("Renunță",null).setPositiveButton("Verifică",(d,w)->{
   String code=input.getText().toString().toUpperCase(Locale.ROOT).replaceAll("[ -]","");if(!code.matches("[0-9A-F]{16}")){Toast.makeText(this,"Cod invalid",Toast.LENGTH_SHORT).show();return;}
   io.execute(()->{try{
    JSONObject p=access(new JSONObject().put("action","preview").put("code",code).toString());String model=p.optString("model","Android");
    runOnUiThread(()->{if(alive())new AlertDialog.Builder(this).setTitle("Confirmă dispozitivul").setMessage(model+"\nAutorizezi accesul acestui telefon la SB Radar?").setNegativeButton("Renunță",null).setPositiveButton("Autorizează",(d2,w2)->io.execute(()->{
     try{JSONObject a=access(new JSONObject().put("action","approve").put("code",code).toString());runOnUiThread(()->{if(alive())Toast.makeText(this,a.optBoolean("ok")?"Telefon autorizat":"Asociere neconfirmată",Toast.LENGTH_LONG).show();});}
     catch(Exception e){runOnUiThread(()->{if(alive())Toast.makeText(this,"Asociere indisponibilă sau cod expirat",Toast.LENGTH_LONG).show();});}
    })).show();});
   }catch(Exception e){runOnUiThread(()->{if(alive())Toast.makeText(this,"Cod invalid, expirat sau acces indisponibil",Toast.LENGTH_LONG).show();});}});
  }).show();
 }
 void reportSportsSection(String section){
  if(section==null||tabs==null)return;String group=section;
  if(section.startsWith("sb-match:")||section.startsWith("direct-match:"))return;
  if(section.startsWith("direct-extrem")||"extrem".equals(section))group="extrem";
  else if(section.startsWith("direct-")||section.startsWith("inventory-")||"top3".equals(section))group="monitor";
  if(group.equals(selected))return;selected=group;
  for(int i=0;i<routes.length;i++){boolean on=routes[i].equals(group);int tint=on?0xff7be5b9:0xff9aaabd;tabViews[i].setTextColor(tint);tabIcons[i].setImageDrawable(new NavGlyph(i,tint));tabs.getChildAt(i).setSelected(on);}positionIndicator(true);
 }
 private void positionIndicator(boolean animate){
  if(navFrame==null||navIndicator==null)return;
  int i=java.util.Arrays.asList(routes).indexOf(selected);if(i<0)i=0;
  View child=tabs.getChildAt(i);if(child==null||child.getWidth()==0)return;
  float x=child.getLeft()+child.getWidth()/2f-dp(13);
  navIndicator.animate().cancel();if(animate&&appForeground&&SportsMotion.enabled(this))navIndicator.animate().translationX(x).setDuration(220).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();else navIndicator.setTranslationX(x);
 }
 private final class NavGlyph extends android.graphics.drawable.Drawable{
  final int type,tint;final android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
  NavGlyph(int type,int tint){this.type=type;this.tint=tint;}
  @Override public void draw(android.graphics.Canvas c){
   c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/24f,getBounds().height()/24f);p.setColor(tint);p.setStyle(android.graphics.Paint.Style.STROKE);p.setStrokeWidth(1.7f);p.setStrokeCap(android.graphics.Paint.Cap.ROUND);p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
   if(type==0){c.drawCircle(12,12,9,p);c.drawCircle(12,12,5,p);c.drawLine(12,12,19,5,p);p.setStyle(android.graphics.Paint.Style.FILL);c.drawCircle(12,12,1.6f,p);}
   else if(type==1){android.graphics.Path q=new android.graphics.Path();q.moveTo(2,12);q.lineTo(7,12);q.lineTo(10,4);q.lineTo(14,20);q.lineTo(17,12);q.lineTo(22,12);c.drawPath(q,p);}
   else if(type==2){c.drawLine(4,4,4,20,p);c.drawLine(4,20,21,20,p);p.setStyle(android.graphics.Paint.Style.FILL);c.drawCircle(8,15,1.8f,p);c.drawCircle(12,12,1.8f,p);c.drawCircle(17,7,2.1f,p);c.drawCircle(20,10,1.5f,p);}
   else{android.graphics.Path q=new android.graphics.Path();q.moveTo(12,3);q.lineTo(20,6);q.lineTo(20,12);q.quadTo(20,18,12,22);q.quadTo(4,18,4,12);q.lineTo(4,6);q.close();c.drawPath(q,p);c.drawLine(8,12,11,15,p);c.drawLine(11,15,16,9,p);}
   c.restore();
  }
  @Override public void setAlpha(int a){p.setAlpha(a);}
  @Override public void setColorFilter(android.graphics.ColorFilter f){p.setColorFilter(f);}
  @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
 }
 private String intentRoute(Intent intent){
  if(intent==null)return "monitor";Uri u=intent.getData();String section="",id="",view="live";
  if(u!=null){
   if(!"https".equals(u.getScheme())||!"ghost-equal-alert-v1.drix-beast-xray.workers.dev".equals(u.getHost())||!"/app".equals(u.getPath()))return "monitor";
   section=u.getQueryParameter("section");id=u.getQueryParameter("event_id");view=u.getQueryParameter("view");
   if(section!=null&&section.startsWith("direct-")){
    String de=u.getQueryParameter("direct_event_id"),ko=u.getQueryParameter("direct_kickoff_ms");String src=section.endsWith("nesine")?"Nesine":section.endsWith("elitbet")?"ElitBet":"";
    if(!src.isEmpty()&&de!=null&&de.matches("[0-9]{1,16}")&&ko!=null&&ko.matches("[0-9]{13}"))return "direct-match:"+src+":"+de+":"+ko;
    if(java.util.Arrays.asList("direct-nesine","direct-elitbet","direct-extrem-nesine","direct-extrem-elitbet").contains(section))return section;
   }
   if("slip".equals(u.getQueryParameter("tab")))return "extrem";
  }else{
   String stage=intent.getStringExtra("stage");
   if(stage!=null&&!java.util.Arrays.asList("CUTREMUR_PREMATCH_INFO","CUTREMUR_MATCH_START","CUTREMUR_CAUSE_CONFIRMED","PAPER_WIN","PAPER_LOSS").contains(stage))return "monitor";
   id=intent.getStringExtra("event_id");
  }
  if(id!=null&&id.matches("[0-9]{1,16}"))return "sb-match:"+id+":"+(java.util.Arrays.asList("chart","replay","timeline").contains(view)?view:"live");
  if("radar".equals(section)||"archive".equals(section)||"extrem".equals(section))return "extrem";
  return "top3".equals(section)?"top3":"monitor";
 }
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);if(authorized){int n=i.getIntExtra("sb_alert_id",0);if(n>0)AlertService.dismiss(this,n);else AlertService.silence(this);routeRequest.setValue(intentRoute(i));}}
 @Override protected void onResume(){super.onResume();appForeground=true;timer.removeCallbacks(tick);timer.post(tick);}
 @Override protected void onPause(){appForeground=false;timer.removeCallbacks(tick);if(authorized)SystemPulse.heartbeat(this,false);super.onPause();}
 @Override protected void onDestroy(){timer.removeCallbacksAndMessages(null);io.shutdownNow();if(nativeHome!=null)nativeHome.disposeComposition();super.onDestroy();}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(authorized&&r==1)startRadar();}
 private void startRadar(){prefs.edit().putBoolean("monitor",true).apply();Intent i=new Intent(this,AlertService.class).setAction("START");try{startForegroundService(i);}catch(Exception e){Toast.makeText(this,"Monitorul Android nu a pornit. Verifică permisiunile.",Toast.LENGTH_LONG).show();}}
}
