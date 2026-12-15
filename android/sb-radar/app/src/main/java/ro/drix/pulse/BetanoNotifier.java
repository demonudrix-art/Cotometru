package ro.drix.pulse;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.*;
import java.time.Instant;

final class BetanoNotifier {
 private static final String CHANNEL="sb_betano_extreme_v1";
 private static final java.util.concurrent.atomic.AtomicBoolean BUSY=new java.util.concurrent.atomic.AtomicBoolean(false);
 private static volatile long last=0;
 static void poll(Context ctx){
  long now=android.os.SystemClock.elapsedRealtime();
  if(now-last<60000||!BUSY.compareAndSet(false,true))return;
  last=now;Context c=ctx.getApplicationContext();
  new Thread(()->{
   try{
    String token=MainActivity.token(c);if(token==null||token.isEmpty()){BetanoDiagnostic.clear(c);return;}
    BetanoDiagnostic.poll(c,token);
    JSONObject root=new JSONObject(MainActivity.readHttp("https://betano-radar-mobile-v1.drix-beast-xray.workers.dev/mobile/v1/overview",token,null));
    if(!"TOTALCORNER".equals(root.optString("source"))||!"Betano".equals(root.optString("operator"))||!root.optBoolean("alerts_enabled"))return;
    JSONArray points=root.optJSONArray("points");if(points==null)return;
    NotificationManager nm=c.getSystemService(NotificationManager.class);
    if(nm==null||!nm.areNotificationsEnabled()||(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED))return;
    if(nm.getNotificationChannel(CHANNEL)==null){
     NotificationChannel ch=new NotificationChannel(CHANNEL,"Cutremur Extrem · Betano",NotificationManager.IMPORTANCE_HIGH);
     ch.enableVibration(true);ch.setVibrationPattern(new long[]{0,320,180,320,180,320});ch.setSound(null,null);nm.createNotificationChannel(ch);
    }
    if(nm.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE)return;
    SharedPreferences p=c.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE);
    long clock=System.currentTimeMillis();
    for(int k=0;k<points.length();k++){
     JSONObject r=points.optJSONObject(k);if(r==null||!r.optBoolean("alert_eligible")||r.optBoolean("archive_only",true))continue;
     String id=r.optString("event_id"),hit=r.optString("detected_utc"),kick=r.optString("kickoff_utc");
     if(!id.matches("[0-9]{1,15}")||r.optDouble("drop")<50||r.optDouble("rise")<100)continue;
     long age=clock-Instant.parse(hit).toEpochMilli();if(age<0||age>300000||Instant.parse(kick).toEpochMilli()<=clock)continue;
     String key="betano_extreme_seen_v1_"+id+"_"+kick;if(p.getBoolean(key,false))continue;
     int nid=0x5C000000|(id.hashCode()&0xffffff);
     Intent i=new Intent(c,BetanoRadarActivity.class).setData(android.net.Uri.parse("sbradar://betano/"+id)).putExtra("section","extrem").putExtra("event_id",id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
     PendingIntent pi=PendingIntent.getActivity(c,nid,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
     String body=r.optString("fixture")+" · −"+String.format(java.util.Locale.US,"%.1f",r.optDouble("drop"))+"% / +"+String.format(java.util.Locale.US,"%.1f",r.optDouble("rise"))+"%";
     Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("CUTREMUR EXTREM · BETANO"+(root.optBoolean("trial_active")?" · TRIAL":"")).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).build();
     nm.notify(nid,n);p.edit().putBoolean(key,true).commit();
    }
   }catch(Exception e){android.util.Log.w("SB_Radar_Betano","Betano feed unavailable");}finally{BUSY.set(false);}
  },"SB-Radar-Betano").start();
 }
}
