package ro.drix.pulse;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import org.json.*;
import java.time.Instant;

final class ExternalExtremeNotifier {
  private static final String CHANNEL="sb_external_extreme_editorial_v1";
  private static long lastPoll=0L;
  private static final long LAUNCH=Instant.parse("2026-12-10T03:58:47Z").toEpochMilli();
  static synchronized void poll(Context ctx) throws Exception {
    long now=System.currentTimeMillis();
    if(now-lastPoll<120000L)return;
    lastPoll=now;
    String token=MainActivity.token(ctx);
    if(token.isEmpty())return;
    if(Build.VERSION.SDK_INT>=33&&ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
    NotificationManager nm=ctx.getSystemService(NotificationManager.class);
    if(nm==null||!nm.areNotificationsEnabled())return;
    NotificationChannel ch=new NotificationChannel(CHANNEL,"Cutremur Extrem · Extern",NotificationManager.IMPORTANCE_HIGH);
    ch.setDescription("Observații editoriale externe confirmate, separate de detectorul Superbet.");
    ch.enableVibration(true);ch.setVibrationPattern(new long[]{0,250,160,250});ch.setSound(null,null);nm.createNotificationChannel(ch);
    if(nm.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE)return;
    JSONArray rows=new JSONObject(MainActivity.readHttp(MainActivity.BASE+"/api/mobile/external-extreme",token,null)).optJSONArray("rows");
    if(rows==null)return;
    SmartRadar.acceptExternal(ctx,rows);
    SharedPreferences p=ctx.getSharedPreferences("sb_external_notice_v1",Context.MODE_PRIVATE);
    for(int i=0;i<rows.length();i++){
      JSONObject r=rows.optJSONObject(i);if(r==null||!"PREMATCH".equals(r.optString("phase")))continue;
      String id=r.optString("event_id"),ko=r.optString("kickoff_utc");
      if(!id.matches("[0-9]{1,16}"))continue;
      long kickoff,seen;try{kickoff=Instant.parse(ko).toEpochMilli();seen=Instant.parse(r.optString("recorded_utc")).toEpochMilli();}catch(Exception e){continue;}
      if(kickoff<=now||seen<LAUNCH||seen>now+60000L||now-seen>21600000L)continue;
      String key=id+"|"+ko;
      if(p.getBoolean(key,false))continue;
      int nid=0x5E000000|(key.hashCode()&0x00FFFFFF);
      Intent intent=new Intent(ctx,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).setData(Uri.parse(MainActivity.BASE+"/app?tab=cutremur&section=external"));
      intent.putExtra("stage","EXTERNAL_EXTREME_INFO");
      PendingIntent pi=PendingIntent.getActivity(ctx,nid,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
      String body=r.optString("fixture").replace('·','–')+" · "+r.optString("bookmaker")+" · observație externă verificată";
      Notification n=new Notification.Builder(ctx,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("CUTREMUR EXTREM · EXTERN").setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(true).setColor(0xff9aafff).build();
      nm.notify(nid,n);p.edit().putBoolean(key,true).apply();
    }
  }
}