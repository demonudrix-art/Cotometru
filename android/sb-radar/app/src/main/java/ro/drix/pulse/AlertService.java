package ro.drix.pulse;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import org.json.*;
import java.util.Locale;
import java.util.Calendar;
import java.util.TimeZone;

public class AlertService extends Service {
  static final String CH_MONITOR="sb_radar_monitor_v230";
  static final String CH_GOLD="sb_radar_golden_vibration_only_v240";
  static final String CH_ML="sb_radar_purple_vibration_only_v240";
  static final String CH_OCT31_ML="sb_radar_ml_logreg_vibration_only_v240";
  static final String CH_GAP="sb_radar_gap_navy_vibration_only_v255";
  static final String CH_NIGHT="sb_radar_vibration_night_v2315";
  static final String CH_WINS="sb_radar_wins_vibration_only_v240";
  static final int FOREGROUND_ID=1310;
  static final String SILENCE="SILENCE";
  private static volatile AlertService current;
  private static final Handler MAIN=new Handler(Looper.getMainLooper());
  private static Runnable ringTimeout;
  static boolean nightQuiet(){return false;} // Vibration-only alerts all day, respecting Android silent mode and DND.
  private Vibrator vibrator;
  volatile boolean running=false;
  Thread thread;

  @Override public void onCreate(){ super.onCreate();current=this;ensureChannels(); }
  @Override public IBinder onBind(Intent i){return null;}
  private void ensureChannels(){
    NotificationManager mgr=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
    NotificationChannel monitor=new NotificationChannel(CH_MONITOR,"SB Radar • Live Intelligence",NotificationManager.IMPORTANCE_LOW);
    monitor.setDescription("Serviciu Android pentru monitorizarea conexiunii și afișarea notificărilor SB Radar.");mgr.createNotificationChannel(monitor);
    ensureUrgentChannels(this);
    NotificationChannel wins=new NotificationChannel(CH_WINS,"Bilete câștigate",NotificationManager.IMPORTANCE_HIGH);
    wins.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);wins.enableVibration(true);wins.setSound(null,null);mgr.createNotificationChannel(wins);
  }
  // Android keeps prior channel settings; v240 uses new vibration-only, silent channel IDs.
  private static void ensureUrgentChannels(Context context){
    NotificationManager mgr=(NotificationManager)context.getSystemService(NOTIFICATION_SERVICE);
    NotificationChannel gold=new NotificationChannel(CH_GOLD,"🟡 Golden Classic 57′ • Vibrație",NotificationManager.IMPORTANCE_HIGH);
    gold.setDescription("Golden Classic 0–0 la 57′: vibrație și ecran de alertă, fără sunet.");
    gold.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    gold.enableVibration(true);
    gold.setVibrationPattern(new long[]{0,650,350,650,900});
    gold.setSound(null,null);
    mgr.createNotificationChannel(gold);
    // Owner retired ML completely. Remove the old app-owned notification channels
    // rather than re-registering them on every app/service startup.
    mgr.deleteNotificationChannel(CH_ML);
    mgr.deleteNotificationChannel(CH_OCT31_ML);
    NotificationChannel gap=new NotificationChannel(CH_GAP,"🔵 GAP NAVY • Vibrație fără sunet",NotificationManager.IMPORTANCE_HIGH);
    gap.setDescription("GAP NAVY 40→50: vibrație fără sunet și ecran de alertă.");
    gap.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    gap.enableVibration(true);gap.setVibrationPattern(new long[]{0,300,160,300});
    gap.setSound(null,null);mgr.createNotificationChannel(gap);
    NotificationChannel night=new NotificationChannel(CH_NIGHT,"SB Radar • Canal vibrație (compatibilitate)",NotificationManager.IMPORTANCE_HIGH);
    night.setDescription("Canal anterior de compatibilitate; setările utilizatorului sunt păstrate.");
    night.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    night.enableVibration(true);
    night.setVibrationPattern(new long[]{0,320,180,320,180,320});
    night.setSound(null,null);
    mgr.createNotificationChannel(night);
  }

  static PendingIntent open(Context ctx,int code,String path){
    Intent i=new Intent(ctx,MainActivity.class);
    i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    i.setData(Uri.parse(MainActivity.BASE+path));
    i.putExtra("sb_alert_id",code);
    return PendingIntent.getActivity(ctx,code,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  }
  static Notification.Builder builder(Context ctx,String channel){return new Notification.Builder(ctx,channel);}
  static void silence(Context context){
    AlertAttention.stop();
    AlertService s=current;
    if(s!=null)s.stopRinging();
  }
  // Mark before stopping to prevent a delayed FCM foreground-service start from re-ringing.
  static synchronized void dismiss(Context context,int notificationId){
    if(notificationId>0){
      context.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE).edit()
        .putBoolean("dismissed_alert_"+notificationId,true).commit();
    }
    silence(context);
    if(notificationId>0){
      ((NotificationManager)context.getSystemService(NOTIFICATION_SERVICE)).cancel(notificationId);
    }
  }
  private static boolean canRing(Context context,int id){
    if(id<=0||context.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE)
       .getBoolean("dismissed_alert_"+id,false))return false;
    try{
      NotificationManager manager=(NotificationManager)context.getSystemService(NOTIFICATION_SERVICE);
      for(android.service.notification.StatusBarNotification n:manager.getActiveNotifications()){
        if(n.getId()==id)return true;
      }
    }catch(Exception ignored){}
    return false;
  }
  private static synchronized void ringIfActive(Context context,int id){
    // FCM already started vibration and its one-shot nature tone directly.
    // Do NOT restart AlertAttention: doing so cancels the tone before it finishes.
    // Retain this call for legacy foreground wake compatibility only.
    if(!nightQuiet()&&canRing(context,id))return;
  }
  private static String signalTitle(boolean gold,String modelVersion){
    String normalized=modelVersion==null?"":modelVersion.toUpperCase(Locale.ROOT);
    if(normalized.contains("GAP_NAVY")||normalized.contains("SB_RADAR_GAP"))return "🔵 GAP NAVY • X 50′ • SB Radar";
    if(normalized.contains("SB_RADAR_ML_LOGREG_V1")||normalized.contains("ML_OCT31"))return "🧠 ML SELECT • X 2,05–2,09 · ↓ 5–7 pp • SB Radar";
    if(normalized.contains("SB_GOLDEN_CLASSIC_00_M57_1PP_V1"))return "🟡 GOLDEN CLASSIC • 57′ • SB Radar";
    if(normalized.contains("STRONG"))return "SB Radar • Filtru anterior";
    if(modelVersion!=null&&modelVersion.toUpperCase(Locale.ROOT).contains("GG_POWER"))return "⚡ GG POWER • 50 LEI • SB Radar";
    if(gold)return "🏆 GOLDEN TICKET • SB Radar";
    String v=modelVersion==null?"":modelVersion.toUpperCase(Locale.ROOT);
    if(v.contains("GOLD_RUSH"))return "💰 GOLD RUSH • SB Radar";
    if(v.isEmpty()||v.contains("SHADOW_HOURLY"))return "🧠 ML • ANTRENAT ORAR • SB Radar";
    if(v.contains("TREND_V2")||v.contains("GENVAR"))return "🧠 ML V2 • SB Radar";
    return "🧠 ML • MODEL NECUNOSCUT • SB Radar";
  }
  private synchronized void stopRinging(){AlertAttention.stop();}
  @Override public int onStartCommand(Intent intent,int flags,int startId){
    String action=intent==null?"START":intent.getAction();
    if(SILENCE.equals(action)){stopRinging();return START_STICKY;}
    if("STOP".equals(action)){stopSelf();return START_NOT_STICKY;}
    synchronized(this){
      Notification foreground=lastMonitorNotification;
      if(foreground==null)foreground=monitorNotification(null,null);
      startForeground(FOREGROUND_ID,foreground);
    }
    if("TEST_GOLD".equals(action)||"TEST_GAP".equals(action)){
      boolean golden="TEST_GOLD".equals(action);
      String category=golden?"GOLDEN TICKET":"GAP NAVY";
      String model=golden?"SB_GOLDEN_CLASSIC_00_M57_1PP_V1":"SB_RADAR_GAP_40_50_X50_V1 GAP_NAVY";
      showSignal(category,0,"TEST LOCAL • "+category,
        "Test vibrație fără sunet SB Radar. SIMULARE — nu reprezintă pariu real.", "/app?tab=live",model,true);
    }
    if("RING_FCM".equals(action)&&intent!=null)ringIfActive(this,intent.getIntExtra("notification_id",0));
    if(running)return START_STICKY;
    running=true;
    thread=new Thread(()->{
      try{ExternalExtremeNotifier.clearRetired(this);}catch(Exception ignored){}
      while(running){
        // Keep System Pulse fresh even when MainActivity is paused/backgrounded.
        // Uses the EXISTING foreground monitor; no new Android service or permission.
        try{SystemPulse.heartbeat(this,MainActivity.isAppForeground());}catch(Exception e){android.util.Log.w("SB_Radar","Heartbeat temporarily unavailable");}
        try{checkAlerts();}catch(Exception e){android.util.Log.w("SB_Radar","Monitor temporarily unavailable");}
        try{pollCutremurMonitor();}catch(Exception e){android.util.Log.w("SB_Radar","Cutremur monitor temporarily unavailable");}
        pollExternalMonitor();
        BetanoNotifier.poll(this);
        try{RegistaNotifier.poll(this);}catch(Exception e){android.util.Log.w("SB_Radar","Regista monitor temporarily unavailable");}
        try{RadarSurface.poll(this);}catch(Exception ignored){}
        try{Thread.sleep(25000);}catch(InterruptedException ignored){break;}
      }
    },"SB-Radar-monitor");
    thread.start();return START_STICKY;
  }
  private final long monitorStarted=System.currentTimeMillis();
  private long lastCutremurPoll=0L;
  private String lastCutremurText="";
  private Notification lastMonitorNotification;
  private static final int MON_IDLE=0,MON_SCHEDULED=1,MON_LIVE=2,MON_STALE=3;
  private static String eta(long millis){
    long m=Math.max(0L,(millis+59999L)/60000L);
    return m>=60L?(m/60L)+"h "+String.format(Locale.ROOT,"%02d",m%60L)+"m":m+" min";
  }
  private static String stat(JSONObject p,String key){
    if(!p.has(key)||p.isNull(key))return "—";
    double n=p.optDouble(key,Double.NaN);
    return Double.isFinite(n)&&n>=0&&n<=Integer.MAX_VALUE&&n==Math.floor(n)?String.valueOf((int)n):"—";
  }
  private static String statLine(JSONObject p,String label,String home,String away){
    String h=stat(p,home),a=stat(p,away);
    if("—".equals(h)&&"—".equals(a))return "";
    if("—".equals(h))return "\n"+label+" · Oaspeți "+a;
    if("—".equals(a))return "\n"+label+" · Gazde "+h;
    return "\n"+label+" · "+h+"–"+a;
  }
  private long monitorEventId=0L;
  private String monitorSource="";
  private Notification monitorNotification(String summary,String detail){
    return monitorNotification(summary,detail,MON_IDLE,-1,0L);
  }
  private Notification monitorNotification(String summary,String detail,int state,int minute,long kickoff){
    String body=detail==null?"Monitorizare conexiune și notificări.":detail;
    int icon=state==MON_LIVE?R.drawable.sbr_status_goalwatch:state==MON_SCHEDULED?R.drawable.sbr_status_ticket:state==MON_STALE?R.drawable.sbr_status_red:R.drawable.sbr_status_idle;
    int color=state==MON_LIVE?0xff39d98a:state==MON_SCHEDULED?0xffffc857:state==MON_STALE?0xffff9055:0xff6de7c7;
    String label=state==MON_LIVE?"LIVE":state==MON_SCHEDULED?"PROGRAMAT":state==MON_STALE?"AȘTEPTARE SCOR":"MONITOR ACTIV";
    String source="MARKET_DNA".equals(monitorSource)?"MARKET DNA":monitorSource.isEmpty()?"SB Radar":"CUTREMUR EXTREM";
    Notification.Builder b=builder(this,CH_MONITOR).setSmallIcon(icon)
      .setContentTitle(source+" · "+label)
      .setContentText(summary==null?"Monitorizare sportivă":summary)
      .setSubText("Simulări virtuale").setStyle(new Notification.BigTextStyle().bigText(body))
      .setCategory(Notification.CATEGORY_SERVICE).setColor(color)
      .setWhen(state==MON_SCHEDULED&&kickoff>0?kickoff:monitorStarted)
      .setUsesChronometer(state==MON_SCHEDULED&&kickoff>0).setShowWhen(state==MON_SCHEDULED&&kickoff>0).setChronometerCountDown(state==MON_SCHEDULED&&kickoff>0)
      .setOnlyAlertOnce(true)
      .setContentIntent(open(this,FOREGROUND_ID,"MARKET_DNA".equals(monitorSource)?"/app?tab=cutremur&section=dna":monitorEventId>0?"/app?tab=cutremur&cutremur=1&event_id="+monitorEventId:"/app?tab=cutremur"))
      .addAction(R.drawable.sbr_status_idle,"RADAR",open(this,FOREGROUND_ID+1,"/app?tab=cutremur"))
      .addAction(R.drawable.sbr_status_ticket,"SLIP",open(this,FOREGROUND_ID+2,"/app?tab=slip"))
      .setOngoing(true);
    if(state==MON_LIVE&&minute>=0)b.setProgress(90,Math.min(90,minute),false);
    return b.build();
  }
  private synchronized void updateCutremurMonitor(String summary,String detail){
    updateCutremurMonitor(summary,detail,MON_STALE,-1,0L);
  }
  private synchronized void updateCutremurMonitor(String summary,String detail,int state,int minute,long kickoff){
    if(!running||!notificationsAllowed())return;
    String key=summary+"\n"+detail+"|"+state+"|"+minute+"|"+kickoff+"|"+monitorEventId;
    if(key.equals(lastCutremurText))return;
    NotificationManager nm=getSystemService(NotificationManager.class);
    if(nm!=null){Notification updated=monitorNotification(summary,detail,state,minute,kickoff);nm.notify(FOREGROUND_ID,updated);lastMonitorNotification=updated;lastCutremurText=key;}
  }
  private long lastExternalPoll=0L;
  private volatile boolean externalBusy=false;
  private void pollExternalMonitor(){
    long now=System.currentTimeMillis();
    if(!running||externalBusy||now-lastExternalPoll<60000L)return;
    lastExternalPoll=now;externalBusy=true;
    Thread t=new Thread(()->{
      java.net.HttpURLConnection conn=null;
      try{
        conn=(java.net.HttpURLConnection)new java.net.URL("https://sb-cutremur-external-v1.drix-beast-xray.workers.dev/mobile/v1/widget").openConnection();
        conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(6000);conn.setReadTimeout(6000);conn.setRequestProperty("Accept","application/json");
        if(conn.getResponseCode()!=200)return;
        try(java.io.InputStream in=conn.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
          byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>262144)throw new java.io.IOException("External response too large");out.write(b,0,n);}
          if(running)SmartRadar.acceptExternal(this,new JSONObject(out.toString("UTF-8")));
        }
      }catch(Exception e){android.util.Log.w("SB_Radar_External","External feed unavailable");}
      finally{if(conn!=null)conn.disconnect();externalBusy=false;}
    },"SB-Radar-External");t.setDaemon(true);t.start();
  }
  private void pollCutremurMonitor(){
    long now=System.currentTimeMillis();
    if(now-lastCutremurPoll<60000L)return;
    lastCutremurPoll=now;
    monitorEventId=0L;monitorSource="";
    String token=MainActivity.token(this);
    if(token.isEmpty()){SmartRadar.unavailable(this);SportsMatchWidget.refresh(this);updateCutremurMonitor("CUTREMUR • Autentificare necesară","SNEAK PEEK · Date indisponibile");return;}
    try{
      JSONObject result;
      try{result=new JSONObject(MainActivity.readHttp(MainActivity.BASE+"/api/mobile/monitor-live",token,null));}catch(Exception e){result=new JSONObject(MainActivity.readHttp(MainActivity.BASE+"/api/mobile/cutremur-live",token,null));}
      JSONArray rows=result.optJSONArray("rows");
      if(!result.optBoolean("ok")||rows==null)throw new IllegalStateException("Data unavailable");
      try{rows=RadarSurface.acceptLive(this,rows);}catch(Exception ignored){}
      java.util.ArrayList<String> active=new java.util.ArrayList<>(),waiting=new java.util.ArrayList<>(),finished=new java.util.ArrayList<>(),stale=new java.util.ArrayList<>();
      int liveCount=0,focusMinute=-1;
      long nextKickoff=Long.MAX_VALUE,nextEventId=0L;
      String nextFixture="",nextSource="";
      for(int idx=0;idx<rows.length();idx++){
        JSONObject p=rows.optJSONObject(idx);if(p==null)continue;
        if(!SmartRadar.isExtreme(p))continue;
        String source=p.optString("source","CUTREMUR_EXTREM");
        String fixture=("MARKET_DNA".equals(source)?"DNA · ":"")+p.optString("fixture","Meci"),status=p.optString("event_status",""),period=p.optString("period","");
        long kickoff;try{kickoff=java.time.Instant.parse(p.getString("kickoff_utc")).toEpochMilli();}catch(Exception ignored){continue;}
        if("CANCELLED".equals(status)||"POSTPONED".equals(status)){finished.add(fixture+" · "+("CANCELLED".equals(status)?"Anulat":"Amânat"));continue;}
        if(p.optInt("verified",0)==1&&("FINISHED".equals(status)||"MARKET_SETTLED".equals(status))){
          if(now-kickoff<4*3600000L)finished.add(fixture+" · FINAL "+(!p.isNull("final_home")&&!p.isNull("final_away")?p.optInt("final_home")+"–"+p.optInt("final_away"):"—"));continue;}
        boolean hasScore=!p.isNull("home_score")&&!p.isNull("away_score");
        long observed=0;try{observed=java.time.Instant.parse(p.optString("live_utc","")).toEpochMilli();}catch(Exception ignored){}
        boolean fresh=hasScore&&observed>=kickoff&&now-observed>=0&&now-observed<120000L&&("R1".equals(period)||"R2".equals(period)||"HT".equals(period)||"1H".equals(period)||"2H".equals(period));
        if(fresh){
          liveCount++;
          int minute=p.isNull("minute")?-1:p.optInt("minute",-1);
          String phase="HT".equals(period)?"PAUZĂ":minute<0?"LIVE":minute+"′";
          String score=fixture+" · "+p.optInt("home_score")+"–"+p.optInt("away_score")+" · "+phase+" · "+SmartRadar.clock(observed);
          if(active.isEmpty()){focusMinute=minute;monitorEventId=p.optLong("event_id",0L);monitorSource=source;}
          active.add(score+statLine(p,"Șuturi","shots_home","shots_away")+statLine(p,"Șuturi pe poartă","shots_on_home","shots_on_away")+statLine(p,"Cornere","corners_home","corners_away"));
        }else if(now>=kickoff){
          stale.add(fixture+" · "+(hasScore?"ultimul scor "+p.optInt("home_score")+"–"+p.optInt("away_score")+" (neactualizat)":"așteptare scor LIVE"));
        }else{
          String time=java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm",Locale.ROOT).withZone(java.time.ZoneId.of("Europe/Bucharest")).format(java.time.Instant.ofEpochMilli(kickoff));
          waiting.add(fixture+" · "+time+" · începe în "+eta(kickoff-now));
          if(kickoff<nextKickoff){nextKickoff=kickoff;nextFixture=fixture;nextEventId=p.optLong("event_id",0L);nextSource=source;}
        }
      }
      java.util.ArrayList<String> ordered=new java.util.ArrayList<>();ordered.addAll(active);ordered.addAll(stale);ordered.addAll(waiting);ordered.addAll(finished);
      StringBuilder body=new StringBuilder();
      for(int idx=0;idx<Math.min(2,ordered.size());idx++){if(idx>0)body.append("\n\n");body.append(ordered.get(idx).replace("·"," · "));}
      if(ordered.size()>2)body.append("\n+").append(ordered.size()-2).append(" meciuri");
      if(ordered.isEmpty())body.append("Niciun meci de urmărit.");
      int state=liveCount>0?MON_LIVE:!stale.isEmpty()?MON_STALE:!waiting.isEmpty()?MON_SCHEDULED:MON_IDLE;
      String summary=state==MON_LIVE?active.get(0).split("\\n",2)[0]:state==MON_STALE?"Așteptare date LIVE":state==MON_SCHEDULED?nextFixture+" · ETA "+eta(nextKickoff-now):"Monitorizare";
      if(state==MON_SCHEDULED){monitorEventId=nextEventId;monitorSource=nextSource;}
      updateCutremurMonitor(summary,body.toString(),state,focusMinute,state==MON_SCHEDULED?nextKickoff:0L);
    }catch(Exception e){SmartRadar.unavailable(this);SportsMatchWidget.refresh(this);RadarSurface.publish(this);updateCutremurMonitor("CUTREMUR · Date indisponibile","SNEAK PEEK · Conexiune sau date indisponibile; scorurile nu sunt actualizate.");}
  }
  private boolean notificationsAllowed(){
    NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
    return (Build.VERSION.SDK_INT<33||checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
      &&manager!=null&&manager.areNotificationsEnabled();
  }
  // Acknowledgements are per actual phone + bet, not per fixture/event.
  // Retry even when local SharedPreferences already contains the WIN so the
  // server can recover from an earlier failed receipt without showing a duplicate.
  private void ackNativeWin(String token,long betId){
    if(betId<=0)return;
    try{
      JSONObject ack=new JSONObject();
      ack.put("stage","WIN");ack.put("bet_id",betId);
      MainActivity.readHttp(MainActivity.BASE+"/api/mobile/ack",token,ack.toString());
    }catch(Exception e){android.util.Log.w("SB_Radar","WIN receipt retry pending");}
  }
  private void showSignal(String category,int notificationId,String fixture,String body,String path,String modelVersion,boolean test){
    if(!notificationsAllowed())return;
    boolean classic=modelVersion!=null&&modelVersion.contains("SB_GOLDEN_CLASSIC_00_M57_1PP_V1");
    boolean purple=!classic&&(category.contains("STRONG + SILVER")||category.contains("STRONG_SILVER")||
      (modelVersion!=null&&(modelVersion.contains("STRONG_SILVER")||modelVersion.contains("STRONG + SILVER"))));
    boolean gold="GOLDEN TICKET".equals(category)||"STRONG".equals(category);
    boolean quiet=nightQuiet();
    boolean isGap="GAP NAVY".equals(category)||(modelVersion!=null&&modelVersion.contains("GAP_NAVY"));
    String channel=isGap?CH_GAP:"ML".equals(category)?CH_OCT31_ML:purple?CH_ML:CH_GOLD;
    String title=signalTitle(gold,(modelVersion==null?"":modelVersion)+" "+category);
    NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
    int id=notificationId==0?(gold?23201:23202):notificationId;
    Intent fs=new Intent(this,AlertScreenActivity.class);
    fs.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    fs.putExtra("title",title);fs.putExtra("body",body);fs.putExtra("path",path);fs.putExtra("notification_id",id);
    PendingIntent full=PendingIntent.getActivity(this,id+400000,fs,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    Intent dismiss=new Intent(this,AlertDismissReceiver.class).setAction("ro.drix.pulse.SILENCE");
    dismiss.putExtra("notification_id",id);
    PendingIntent silent=PendingIntent.getBroadcast(this,id,dismiss,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    Notification.Builder b=builder(this,channel)
      .setSmallIcon(isGap?R.drawable.sbr_alert_water:"ML".equals(category)?R.drawable.sbr_alert_wind:R.drawable.sbr_alert_bird)
       .setContentTitle(WinterNotice.title(WinterNotice.GIFT,title)).setContentText(fixture+" • EGAL (X)").setStyle(new Notification.BigTextStyle().bigText(body))
      .setContentIntent(full).setAutoCancel(true)
      .setPriority(Notification.PRIORITY_MAX).setVisibility(Notification.VISIBILITY_PUBLIC)
      .setCategory(Notification.CATEGORY_ALARM).setColor(isGap?0xff3679c0:"ML".equals(category)?0xffe35b68:0xffe9b655)
      .setDeleteIntent(silent).setOnlyAlertOnce(true)
      .addAction(android.R.drawable.ic_media_pause,"Închide alerta",silent);
    WinterNotice.decorate(b,WinterNotice.GIFT);
    if(!quiet&&(Build.VERSION.SDK_INT<34||manager.canUseFullScreenIntent()))b.setFullScreenIntent(full,true);
    getSharedPreferences(MainActivity.PREF_NAME,MODE_PRIVATE).edit().remove("dismissed_alert_"+id).commit();
    manager.notify(id,b.build());
    if(!quiet)AlertAttention.start(this); // OWNER VIBRATE-ONLY: no generated nature audio; respect dismissal and DND.
  }
   private void checkAlerts()throws Exception {
    if(!notificationsAllowed())return; // Never mark an alert delivered when notifications are blocked.
    String token=MainActivity.token(this);if(token.isEmpty())return;
    String json=MainActivity.readHttp(MainActivity.BASE+"/api/mobile/alerts",token,null);
    JSONArray arr=new JSONObject(json).optJSONArray("alerts");if(arr==null)return;
    SharedPreferences prefs=getSharedPreferences(MainActivity.PREF_NAME,MODE_PRIVATE);
    for(int i=0;i<arr.length();i++){
      JSONObject row=arr.optJSONObject(i);if(row==null)continue;
      long event=row.optLong("event_id",0);String stage=row.optString("stage","");
      boolean win="WIN".equals(stage)||row.optBoolean("native_win_compat",false);
      long betId=row.optLong("bet_id",0);
      if(event<=0||(!win&&!"BET_NOW".equals(stage))||(win&&betId<=0))continue;
      if("AWAY_57".equalsIgnoreCase(row.optString("signal_type","")))continue;
            String category=row.optString("signal_label",row.optString("signal_type","")).toUpperCase(Locale.ROOT).trim();
      JSONObject priority=row.optJSONObject("priority_category");
      String code=priority==null?"":priority.optString("code","");
      boolean purple="strong-silver".equals(code);
      boolean red="strong".equals(code);
      boolean gold="GOLDEN TICKET".equals(category);
      boolean power="GG POWER".equals(category)||row.optString("model_version","").contains("GG_POWER")||row.optBoolean("gg_power",false);
      boolean ml="ML".equals(category)&&"SB_RADAR_ML_LOGREG_V1".equals(row.optString("model_version",""));
      boolean gap=row.optBoolean("gap_pattern_match",false)||"GAP NAVY".equals(category)||row.optString("gap_model_version","").contains("SB_RADAR_GAP");
      if(ml&&!gap)continue; // ML SELECT and ML GENERAL are retired from user alerts; preserve D1 history.
      boolean rush="GOLD RUSH".equals(category);
      if(!win&&!gold&&!gap)continue; // OWNER POLICY: only Golden / GAP bet alerts, plus verified ticket WIN.
      String key="notified_"+event+"_"+(win?"win":"betnow");
      if(prefs.getBoolean(key,false)){
        if(win)ackNativeWin(token,betId); // Server receipt may have failed during initial delivery.
        continue;
      }
      String fixture=row.optString("fixture","Meci").replaceFirst("^\\[[^\\]]+\\]\\s*","");
      int min=row.optInt("minute",0);String score=row.optString("home_score","-")+"–"+row.optString("away_score","-");
      String category57=row.optString("gold_category_label","");
      String body=fixture+(win?" • Bilet #"+betId+" · "+row.optString("selection","")+" · cotă "+String.format(Locale.US,"%.2f",row.optDouble("px",0))+" · câștig "+String.format(Locale.US,"%.2f",row.optDouble("returned_lei",0))+" lei":"\nCATEGORIA GOLDEN X57: "+(category57.isEmpty()?"captură indisponibilă":category57)+"\n⏱ MINUTUL "+min+" • SCOR "+score+"\n🎯 PARIU EGAL (X) • COTĂ "+String.format(Locale.US,"%.2f",row.optDouble("px",0))+(power?"\n⚡ GG POWER • MIZĂ SUGERATĂ 50 LEI":rush?"\n💰 GOLD RUSH • MIZĂ SUGERATĂ 20 LEI":"")+"\nDESCHIDE SB RADAR ȘI VERIFICĂ PREȚUL");
      String path=win?"/app?tab=slip&bet_id="+row.optLong("bet_id",0):"/app?tab=live&event_id="+event;
      int id=(int)(Math.abs(event)%100000)+3000+(win?100000:0);
      if(win){
        NotificationManager winManager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel winChannel=winManager==null?null:winManager.getNotificationChannel(CH_WINS);
        if(winManager==null||(winChannel!=null&&winChannel.getImportance()==NotificationManager.IMPORTANCE_NONE))continue;
        Notification n=builder(this,CH_WINS).setSmallIcon(android.R.drawable.ic_dialog_info).setAutoCancel(true)
          .setContentTitle("SB Radar • Bilet câștigat").setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body))
          .setContentIntent(open(this,id,path)).setVisibility(Notification.VISIBILITY_PUBLIC).build();
        winManager.notify(id,n);
      }else showSignal(gap?"GAP NAVY":ml?"ML":purple?"STRONG + SILVER":red?"STRONG":power?"GG POWER":gold?"GOLDEN TICKET":"GOLD RUSH",
        id,fixture,gap?("🔵 GAP NAVY · X "+String.format(Locale.US,"%.2f",row.optDouble("px",0))+" · GAP +"+String.format(Locale.US,"%.2f",row.optDouble("gap50_pp",0))+" pp\n"+body):body,path,row.optString("model_version","")+" "+code+(gap?" GAP_NAVY":""),false);
      prefs.edit().putBoolean(key,true).apply();
      if(win)ackNativeWin(token,betId);
      else {try{
        JSONObject ack=new JSONObject();ack.put("event_id",event);ack.put("stage","BET_NOW");
        MainActivity.readHttp(MainActivity.BASE+"/api/mobile/ack",token,ack.toString());
      }catch(Exception ignored){}}
    }
  }

  // Data-only FCM: display immediately and preserve vibration-only attention.
  // Shared deduplication key prevents duplicate notifications from FCM and the 25-second polling fallback.
  static synchronized void postFromFcm(Context ctx,String category,long event,String fixture,String body,String path,boolean highPriority,String modelVersion){
    boolean strong=category!=null&&category.toUpperCase(Locale.ROOT).contains("STRONG");
    if(event<=0||!("GOLDEN TICKET".equals(category)||"GAP NAVY".equals(category)))return; // Fail closed: retired ML/Gold Rush/Strong are never an action alert.
    SharedPreferences prefs=ctx.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE);
    String key="notified_"+event+"_betnow";
    if(prefs.getBoolean(key,false))return;
    if(Build.VERSION.SDK_INT>=33&&ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
    int id=(int)(Math.abs(event)%100000)+3000;
    boolean classic=modelVersion!=null&&modelVersion.contains("SB_GOLDEN_CLASSIC_00_M57_1PP_V1");
    boolean purple=!classic&&(category.contains("STRONG + SILVER")||category.contains("STRONG_SILVER")||
      (modelVersion!=null&&(modelVersion.contains("STRONG_SILVER")||modelVersion.contains("STRONG + SILVER"))));
    String title=signalTitle("GOLDEN TICKET".equals(category)||strong, (modelVersion==null?"":modelVersion)+" "+category);
    boolean quiet=nightQuiet();
    boolean isGap="GAP NAVY".equals(category)||(modelVersion!=null&&modelVersion.contains("GAP_NAVY"));
    String channel=isGap?CH_GAP:"ML".equals(category)?CH_OCT31_ML:purple?CH_ML:CH_GOLD;
    ensureUrgentChannels(ctx); // Required when FCM wakes a process with no monitor service.
    NotificationManager mgr=(NotificationManager)ctx.getSystemService(NOTIFICATION_SERVICE);
    Intent fs=new Intent(ctx,AlertScreenActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    fs.putExtra("title",title);fs.putExtra("body",body);fs.putExtra("path",path);fs.putExtra("notification_id",id);
    PendingIntent full=PendingIntent.getActivity(ctx,id+400000,fs,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    Intent dismiss=new Intent(ctx,AlertDismissReceiver.class).setAction("ro.drix.pulse.SILENCE").putExtra("notification_id",id);
    PendingIntent silent=PendingIntent.getBroadcast(ctx,id,dismiss,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    Notification.Builder b=builder(ctx,channel).setSmallIcon(isGap?R.drawable.sbr_alert_water:"ML".equals(category)?R.drawable.sbr_alert_wind:R.drawable.sbr_alert_bird)
      .setContentTitle(WinterNotice.title(WinterNotice.GIFT,title)).setContentText(fixture+" • EGAL (X)").setStyle(new Notification.BigTextStyle().bigText(body))
      .setContentIntent(full).setAutoCancel(true).setCategory(Notification.CATEGORY_ALARM)
      .setVisibility(Notification.VISIBILITY_PUBLIC).setPriority(Notification.PRIORITY_MAX)
      .setDeleteIntent(silent).setOnlyAlertOnce(true)
      .addAction(android.R.drawable.ic_media_pause,"Închide alerta",silent);
    WinterNotice.decorate(b,WinterNotice.GIFT);
    if(!quiet&&(Build.VERSION.SDK_INT<34||mgr.canUseFullScreenIntent()))b.setFullScreenIntent(full,true);
    prefs.edit().remove("dismissed_alert_"+id).commit();
    mgr.notify(id,b.build());
    NotificationChannel activeChannel=mgr.getNotificationChannel(channel);
    prefs.edit().putBoolean("fcm_last_fsi_requested",!quiet&&(Build.VERSION.SDK_INT<34||mgr.canUseFullScreenIntent()))
      .putInt("fcm_last_channel_importance",activeChannel==null?0:activeChannel.getImportance()).apply();
    // Start repeating attention immediately after displaying the native notification;
    // getActiveNotifications() may lag by a frame on Samsung when FCM wakes the app.
    if(!quiet)AlertAttention.start(ctx); // OWNER VIBRATE-ONLY: repeating vibration only, no AudioTrack.
    prefs.edit().putBoolean(key,true).apply();
    // High-priority FCM may start a foreground service while the screen is off.
    // It preserves vibration-only attention beyond onMessageReceived().
    // If Android refuses background starts, direct vibration is the fallback.
    boolean started=false;
    if(highPriority&&!quiet) {
      try {
        Intent attention=new Intent(ctx,AlertService.class).setAction("RING_FCM").putExtra("notification_id",id);
        if(Build.VERSION.SDK_INT>=26)ctx.startForegroundService(attention);
        else ctx.startService(attention);
        started=true;
      }catch(Exception ignored){}
    }
    if(!started)ringIfActive(ctx,id);
  }

  static void testAlert(Context c,String kind){
    Intent i=new Intent(c,AlertService.class);
    i.setAction("GAP NAVY".equals(kind)?"TEST_GAP":("ML".equals(kind)||"GOLD RUSH".equals(kind))?"TEST_ML":"TEST_GOLD");
    try{c.startForegroundService(i);}catch(Exception ignored){}
  }
  @Override public void onDestroy(){running=false;if(thread!=null)thread.interrupt();stopRinging();current=null;super.onDestroy();}
}
