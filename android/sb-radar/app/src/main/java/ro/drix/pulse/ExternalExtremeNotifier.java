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
  private ExternalExtremeNotifier(){}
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
    NotificationManager nm=c.getSystemService(NotificationManager.class);
    if(nm==null||nm.getNotificationChannel(CHANNEL)!=null)return;
    NotificationChannel ch=new NotificationChannel(CHANNEL,"Cutremur Extrem Extern",NotificationManager.IMPORTANCE_HIGH);
    ch.setDescription("Observații confirmate OddsPlot; sursa și operatorul sunt afișate.");
    ch.enableVibration(true);
    ch.setVibrationPattern(new long[]{0,320,180,320,180,320});
    ch.setSound(null,null);
    nm.createNotificationChannel(ch);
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
      nm.notify(nid,n);
      p.edit().putBoolean(key,true).apply();
      audit(c,id,ch.shouldVibrate()?"POSTED_VIBRATION_CONFIGURED":"POSTED_VIBRATION_DISABLED");
    }catch(Exception e){android.util.Log.w("SB_Radar_External","External notification ignored",e);}
  }
}
