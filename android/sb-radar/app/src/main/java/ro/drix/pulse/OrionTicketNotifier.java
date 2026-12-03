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
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Map;
import org.json.JSONArray;

/** Read-only, data-only ORION notification. Never links outside the app. */
final class OrionTicketNotifier {
  static final String STAGE="ORION_NEW_SIM_TICKET";
  static final String OPTED_AT="orion_notices_opted_at_v1";
  static final String PENDING_DISABLE="orion_notices_pending_disable_v1";
  private static final String SEEN="orion_notices_seen_v1";
  private static final String CHANNEL="sb_orion_sim_vibration_v1";
  private static final ZoneId BUCHAREST=ZoneId.of("Europe/Bucharest");
  private static final long FRESH_MS=15L*60*1000;
  private static final long CLOCK_ALLOWANCE_MS=2L*60*1000;

  private OrionTicketNotifier(){}

  static boolean enabled(SharedPreferences prefs){return prefs.getLong(OPTED_AT,0)>0;}

  static boolean canNotify(Context c){
    if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
    NotificationManager manager=c.getSystemService(NotificationManager.class);
    if(manager==null||!manager.areNotificationsEnabled())return false;
    NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
    return channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
  }

  static boolean quietAt(Instant when){
    int hour=when.atZone(BUCHAREST).getHour();
    return hour>=22||hour<5;
  }

  static synchronized void post(Context context,Map<String,String> payload){
    try{
      if(!STAGE.equals(payload.get("stage"))||!"ORION_AI".equals(payload.get("source"))||
          !"true".equals(payload.get("simulation_only"))||!"true".equals(payload.get("paper_only")))return;
      String id=payload.getOrDefault("ticket_id","");
      if(!id.matches("[A-Za-z0-9_-]{1,80}"))return;
      String fixture=payload.getOrDefault("fixture","").trim().replaceAll("[\\p{Cntrl}\\p{Cf}]"," ");
      if(fixture.isEmpty())return;
      if(fixture.length()>140)fixture=fixture.substring(0,139)+"…";
      String stamp=payload.getOrDefault("created_at","");
      if(stamp.isEmpty()||stamp.length()>48)return;
      long made=Instant.parse(stamp).toEpochMilli();
      Instant now=Instant.now();
      long nowMs=now.toEpochMilli();
      if(made<nowMs-FRESH_MS||made>nowMs+CLOCK_ALLOWANCE_MS||quietAt(now))return;
      SharedPreferences prefs=context.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE);
      long enabledAt=prefs.getLong(OPTED_AT,0L);
      if(enabledAt<=0||made<=enabledAt||!canNotify(context))return;
      ArrayList<String> seen=new ArrayList<>();
      try{
        JSONArray stored=new JSONArray(prefs.getString(SEEN,"[]"));
        for(int i=Math.max(0,stored.length()-64);i<stored.length();i++)seen.add(stored.getString(i));
      }catch(Exception ignored){}
      if(seen.contains(id))return;
      NotificationManager manager=context.getSystemService(NotificationManager.class);
      if(manager==null)return;
      NotificationChannel channel=new NotificationChannel(CHANNEL,"ORION AI · Simulări noi",NotificationManager.IMPORTANCE_DEFAULT);
      channel.setSound(null,null);channel.enableVibration(true);
      channel.setVibrationPattern(new long[]{0,180,120,180});
      channel.setDescription("Simulări ORION informative, fără sunet sau alerte în timpul nopții.");
      manager.createNotificationChannel(channel);
      if(!canNotify(context))return;
      int notificationId=0x5e000000|(id.hashCode()&0x00ffffff);
      Intent open=new Intent(context,MainActivity.class)
          .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP)
          .putExtra("stage",STAGE).putExtra("tab","orion");
      PendingIntent click=PendingIntent.getActivity(context,notificationId,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
      String body="Simulare nouă în registru: "+fixture+".";
      Notification n=new Notification.Builder(context,CHANNEL)
          .setContentTitle("ORION AI · Simulare nouă").setContentText(body)
          .setStyle(new Notification.BigTextStyle().bigText(body))
          .setSmallIcon(android.R.drawable.ic_dialog_info).setColor(0xffaa98ff)
          .setCategory(Notification.CATEGORY_STATUS).setVisibility(Notification.VISIBILITY_PRIVATE)
          .setAutoCancel(true).setOnlyAlertOnce(true).setContentIntent(click).build();
      manager.notify(notificationId,n);
      seen.add(id);
      prefs.edit().putString(SEEN,new JSONArray(seen.subList(Math.max(0,seen.size()-64),seen.size())).toString()).apply();
    }catch(Exception ignored){
      // Drop malformed or unavailable messages without falling into any legacy alert/transaction path.
    }
  }
}
