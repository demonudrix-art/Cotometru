package ro.drix.pulse;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import java.time.ZoneId;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** External informational observation only. No Superbet ack, ticket, fullscreen or call. */
public final class ExternalExtremeNotifier {
  private static final String CHANNEL="sb_radar_extrem_extern_v1";
  private static final String ACK_URL="https://sb-cutremur-external-v1.drix-beast-xray.workers.dev/mobile/v1/notification-ack";
  private static final String ACK_PREFIX="extrem_extern_pending_ack_v2_";
  private static final java.util.concurrent.atomic.AtomicBoolean ACK_BUSY=new java.util.concurrent.atomic.AtomicBoolean(false);
  private static final java.util.concurrent.ExecutorService ACK_EXEC=java.util.concurrent.Executors.newSingleThreadExecutor();
  private static volatile long lastAckAttempt=0L;
  private ExternalExtremeNotifier(){}
  // Acknowledgements are separate from notification delivery; retries never call notify().
  static void flushReceipts(Context ctx){flushReceipts(ctx,false);}
  private static void flushReceipts(Context ctx,boolean immediate){
    Context c=ctx.getApplicationContext();
    SharedPreferences p=c.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE);
    String token=MainActivity.token(c);
    if(token==null||token.isEmpty())return;
    boolean pending=false;
    for(String k:p.getAll().keySet())if(k.startsWith(ACK_PREFIX)){pending=true;break;}
    if(!pending)return;
    long now=android.os.SystemClock.elapsedRealtime();
    if(!immediate&&lastAckAttempt>0&&now-lastAckAttempt<30000L)return;
    if(!ACK_BUSY.compareAndSet(false,true))return;
    lastAckAttempt=now;
    ACK_EXEC.execute(()->{
      try{
        int sent=0;
        for(Map.Entry<String,?> entry:p.getAll().entrySet()){
          String k=entry.getKey();
          if(!k.startsWith(ACK_PREFIX)||!(entry.getValue() instanceof String))continue;
          if(sent++>=20)break;
          String body=(String)entry.getValue();
          try{
            org.json.JSONObject receipt=new org.json.JSONObject(body);
            if(!receipt.optString("local_device_id").equals(p.getString("device_id","")))continue;
            receipt.remove("local_device_id");
            String result=MainActivity.readHttp(ACK_URL,token,receipt.toString());
            if(new org.json.JSONObject(result).optBoolean("ok",false)&&body.equals(p.getString(k,"")))p.edit().remove(k).apply();
          }catch(Exception e){android.util.Log.w("SB_Radar_External","External receipt pending retry");}
        }
      }finally{ACK_BUSY.set(false);}
    });
  }
  // Preserve the RC65 cleanup hook; never clear the new OddsPlot channel.
  static void clearRetired(Context ctx){
    NotificationManager nm=ctx.getSystemService(NotificationManager.class);
    String retired="sb_external_extreme_editorial_v1";
    if(nm!=null){
      for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications()){
        if(n.getNotification()!=null&&retired.equals(n.getNotification().getChannelId()))nm.cancel(n.getTag(),n.getId());
      }
      nm.deleteNotificationChannel(retired);
    }
    SmartRadar.p(ctx).edit().remove("externalRows").remove("externalAt").apply();
    SportsMatchWidget.refresh(ctx);
    RadarSurface.publish(ctx);
  }
  public static void ensureChannel(Context c){
    flushReceipts(c);
    NotificationManager nm=c.getSystemService(NotificationManager.class);
    if(nm==null||nm.getNotificationChannel(CHANNEL)!=null)return;
    NotificationChannel ch=new NotificationChannel(CHANNEL,"Cutremur Extrem Extern",NotificationManager.IMPORTANCE_HIGH);
    ch.setDescription("Observații confirmate OddsPlot; sursa și operatorul sunt afișate.");
    ch.enableVibration(true);
    ch.setVibrationPattern(new long[]{0,320,180,320,180,320});
    ch.setSound(null,null);
    nm.createNotificationChannel(ch);
  }
  static synchronized void updateProgress(Context c,org.json.JSONArray rows){
    NotificationManager nm=c.getSystemService(NotificationManager.class);
    if(nm==null||!nm.areNotificationsEnabled())return;
    if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
    String channel="sb_external_match_progress_v1";
    NotificationChannel ch=new NotificationChannel(channel,"Cutremur extern · Parcurs LIVE",NotificationManager.IMPORTANCE_LOW);
    ch.setDescription("Scor și progres pentru observațiile externe confirmate");ch.setSound(null,null);ch.enableVibration(false);nm.createNotificationChannel(ch);
    java.util.Set<Integer> active=new java.util.HashSet<>();
    long now=System.currentTimeMillis();
    for(int k=0;k<rows.length();k++){
      org.json.JSONObject r=rows.optJSONObject(k);if(r==null||!SmartRadar.externalValid(r)||!"LIVE".equals(r.optString("status")))continue;
      long t=r.optLong("score_observed_at")*1000L,age=now-t;
      if(t<r.optLong("kickoff")*1000L||age<0||age>=180000L||r.isNull("live_home")||r.isNull("live_away"))continue;
      String id=r.optString("match_id"),book=r.optString("operator_id");int nid=0x5F000000|(id.hashCode()&0x00ffffff);active.add(nid);
      boolean ht="HT".equals(r.optString("live_period"));int minute=r.optInt("live_minute",-1);
      String phase=ht?"PAUZĂ":minute>=0?minute+"′ LIVE":"LIVE",score=r.optString("live_home")+" – "+r.optString("live_away");
      Intent i=new Intent(c,ExternalExtremeActivity.class).setData(android.net.Uri.parse("sbradar://external/"+id+"/"+book)).putExtra("external_match_id",id).putExtra("operator_id",book).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
      PendingIntent pi=PendingIntent.getActivity(c,nid,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
      Notification.Builder b=new Notification.Builder(c,channel).setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(r.optString("home")+" – "+r.optString("away")).setContentText(score+" · "+phase)
        .setSubText("Extrem extern · OddsPlot / "+r.optString("score_source")).setContentIntent(pi)
        .setCategory(Notification.CATEGORY_STATUS).setVisibility(Notification.VISIBILITY_PRIVATE)
        .setOnlyAlertOnce(true).setOngoing(true).setShowWhen(true).setWhen(t).setTimeoutAfter(180000L-age);
      if(ht||minute>=0)b.setProgress(100,ht?50:Math.min(100,Math.max(0,minute*100/90)),false);
      if(Build.VERSION.SDK_INT>=36){try{Notification.Builder.class.getMethod("setRequestPromotedOngoing",boolean.class).invoke(b,true);}catch(ReflectiveOperationException ignored){}}
      try{nm.notify(nid,b.build());}catch(SecurityException ignored){}
    }
    for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications()){
      if(channel.equals(n.getNotification().getChannelId())&&!active.contains(n.getId()))nm.cancel(n.getId());
    }
  }
  // Receipts come only from the verified external paper ledger. No real wager or inferred FT.
  static synchronized void updateSettlements(Context c,org.json.JSONArray paper){
    NotificationManager nm=c.getSystemService(NotificationManager.class);
    if(nm==null||!nm.areNotificationsEnabled())return;
    if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
    String channel="sb_external_paper_result_v1";
    if(nm.getNotificationChannel(channel)==null){
      NotificationChannel ch=new NotificationChannel(channel,"Cutremur extern · Decontări virtuale",NotificationManager.IMPORTANCE_HIGH);
      ch.enableVibration(true);ch.setVibrationPattern(new long[]{0,250,100,250});ch.setSound(null,null);nm.createNotificationChannel(ch);
    }
    NotificationChannel ch=nm.getNotificationChannel(channel);
    if(ch==null||ch.getImportance()==NotificationManager.IMPORTANCE_NONE)return;
    SharedPreferences p=c.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE);
    for(int k=0;k<paper.length();k++){
      org.json.JSONObject r=paper.optJSONObject(k);
      if(!SmartRadar.externalSettlementValid(r))continue;
      String id=r.optString("match_id"),book=r.optString("operator_id"),result=r.optString("result_status");
      long now=System.currentTimeMillis()/1000L;
      if(r.optLong("kickoff")<now-86400L||r.optLong("kickoff")>now)continue;
      long t=r.optLong("score_observed_at",0);
      if(t>0&&(t<r.optLong("kickoff")||t>now+10||now-t>86400L))continue;
      String key="ext_paper_settled_v1_"+id+"_"+book+"_"+r.optLong("first_hit");
      if(p.getBoolean(key,false))continue;
      boolean win="WIN".equals(result);
      String score=r.optInt("result_home")+" – "+r.optInt("result_away");
      double net=r.optDouble("virtual_net_lei");
      int nid=0x5D000000|(id.hashCode()&0x00ffffff);
      Intent i=new Intent(c,ExternalExtremeActivity.class).setData(android.net.Uri.parse("sbradar://external/"+id+"/"+book)).putExtra("external_match_id",id).putExtra("operator_id",book).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
      PendingIntent pi=PendingIntent.getActivity(c,nid,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
      String body=r.optString("home")+" – "+r.optString("away")+"  "+score+"\n50 lei virtuali · "+String.format(java.util.Locale.forLanguageTag("ro-RO"),"%+.2f lei",net)+" · "+r.optString("operator");
      Notification n=new Notification.Builder(c,channel).setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle("EXTREM EXTERN · "+result+" · SIMULARE").setContentText(body)
        .setStyle(new Notification.BigTextStyle().bigText(body)).setColor(win?0xff36c98a:0xffed6578)
        .setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
        .setCategory(Notification.CATEGORY_STATUS).build();
      try{nm.notify(nid,n);p.edit().putBoolean(key,true).commit();}catch(SecurityException ignored){}
    }
  }
  private static String timestamp(long t){
    return DateTimeFormatter.ofPattern("dd.MM HH:mm:ss").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.ofEpochSecond(t));
  }
  private static void audit(Context c,String id,String status){
    c.getSharedPreferences("sb_external_notification_audit_v1",Context.MODE_PRIVATE).edit()
      .putString("last_status_"+id,status).putLong("last_at_"+id,System.currentTimeMillis()).apply();
    android.util.Log.i("SB_Radar_External",id+" "+status);
  }
  public static synchronized void post(Context c,Map<String,String> d){
    try{
      if(!"CUTREMUR_EXTERNAL_INFO".equals(d.get("stage"))||!"ODDSPLOT".equals(d.get("source"))||!"true".equals(d.get("information_only")))return;
      String id=d.getOrDefault("external_match_id","");
      String operator=d.getOrDefault("operator","").trim();
      String book=d.getOrDefault("operator_id","");
      if(!id.matches("[A-Za-z0-9_-]{1,80}")||!book.matches("[0-9]{1,10}")||operator.isEmpty()||operator.length()>70)return;
      long now=System.currentTimeMillis()/1000L;
      long hit=Long.parseLong(d.getOrDefault("first_hit","0")),found=Long.parseLong(d.getOrDefault("discovered_at","0")),kickoff=Long.parseLong(d.getOrDefault("kickoff","0"));
      // A late historical discovery is still a new verified observation.
      // No app-specific quiet hours or age expiry; never alert for an already started match.
      if(hit<=0||found<hit||hit>now+60||found>now+60||hit>=kickoff||kickoff<=now){audit(c,id,"INVALID_OR_STARTED");return;}
      boolean delayed=found-hit>1200;
      boolean early=kickoff-hit>36000L;
      if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){audit(c,id,"PERMISSION_BLOCKED");return;}
      NotificationManager nm=c.getSystemService(NotificationManager.class);
      if(nm==null||!nm.areNotificationsEnabled()){audit(c,id,"SYSTEM_NOTIFICATIONS_BLOCKED");return;}
      ensureChannel(c);
      NotificationChannel ch=nm.getNotificationChannel(CHANNEL);
      if(ch==null||ch.getImportance()==NotificationManager.IMPORTANCE_NONE){audit(c,id,"CHANNEL_BLOCKED");return;}
      SharedPreferences p=c.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE);
      String key="extrem_extern_seen_v1_"+id;
      if(p.getBoolean(key,false))return;
      int nid=0x5E000000|(id.hashCode()&0x00ffffff);
      Intent i=new Intent(c,ExternalExtremeActivity.class);
      i.putExtra("external_match_id",id);i.putExtra("operator_id",book);
      i.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
      PendingIntent pi=PendingIntent.getActivity(c,nid,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
      String body=d.getOrDefault("body","Observație 1X2 confirmată · OddsPlot");
      if(body.length()>250)body=body.substring(0,250);
      if(early)body="⛔ DETECTAT >10h · "+((kickoff-hit)/3600L)+"h "+(((kickoff-hit)/60L)%60L)+"m înainte de start\n"+body;
      body+="\nAnomalie: "+timestamp(hit)+" · Descoperire: "+timestamp(found);
      if(delayed)body+="\nDescoperire tardivă · istoric verificat";
      Notification n=new Notification.Builder(c,CHANNEL)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle((early?"⛔ ":"")+"CUTREMUR EXTREM EXTERN · "+operator+(delayed?" · TARDIV":""))
        .setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body))
        .setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(true)
        .setColor(0xff53c6ef).setCategory(Notification.CATEGORY_STATUS)
        .setVisibility(Notification.VISIBILITY_PRIVATE).build();
      org.json.JSONObject receipt=new org.json.JSONObject();
      receipt.put("match_id",id);
      receipt.put("operator_id",Long.parseLong(book));
      receipt.put("first_hit",hit);
      receipt.put("local_device_id",p.getString("device_id",""));
      boolean vibration=ch.shouldVibrate();
      receipt.put("status",vibration?"APP_POSTED_VIBRATION_CONFIGURED":"APP_POSTED_VIBRATION_DISABLED");
      nm.notify(nid,n);
      // Persist the dedup marker and receipt in the same preference transaction.
      boolean saved=p.edit().putBoolean(key,true).putString(ACK_PREFIX+id,receipt.toString()).commit();
      if(!saved)android.util.Log.w("SB_Radar_External","External receipt persistence failed");
      audit(c,id,vibration?"POSTED_VIBRATION_CONFIGURED":"POSTED_VIBRATION_DISABLED");
      flushReceipts(c,true);
    }catch(Exception e){android.util.Log.w("SB_Radar_External","External notification ignored",e);}
  }
}
