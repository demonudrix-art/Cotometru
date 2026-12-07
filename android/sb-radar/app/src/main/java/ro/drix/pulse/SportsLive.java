package ro.drix.pulse;
import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import org.json.*;
import java.time.Instant;

final class SportsLive {
  static final String PREF="sb_sports_follow_v1";
  static final String CHANNEL="sb_sports_live_v1";
  static final int ID=82417;
  static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
  static boolean isFollowing(Context c,String id){return id.equals(prefs(c).getString("event",""));}
  static synchronized void follow(Context c,JSONObject d){
    JSONObject m=d.optJSONObject("match");if(m==null)return;
    String id=m.optString("event_id");if(!id.matches("[0-9]{1,16}"))return;
    prefs(c).edit().clear().putString("event",id).putString("fixture",m.optString("fixture")).putString("kickoff",m.optString("kickoff_utc")).apply();
    acceptDetail(c,d);
  }
  static synchronized void stop(Context c){
    prefs(c).edit().clear().apply();
    NotificationManager n=c.getSystemService(NotificationManager.class);if(n!=null)n.cancel(ID);
    SportsMatchWidget.refresh(c);
  }
  static long time(String v){try{return Instant.parse(v).toEpochMilli();}catch(Exception e){return 0;}}
  static synchronized void acceptDetail(Context c,JSONObject d){
    JSONObject m=d.optJSONObject("match"),h=d.optJSONObject("header");if(m==null||h==null)return;
    if(!isFollowing(c,m.optString("event_id"))||time(m.optString("kickoff_utc"))!=time(prefs(c).getString("kickoff","")))return;
    String state=h.optString("status","UNKNOWN");
    JSONArray score=h.optJSONArray("score");String s=score!=null&&score.length()==2?score.optString(0)+"–"+score.optString(1):"—";
    long observed=time(h.optString("checked_utc"));int minute=h.optInt("minute",-1);
    apply(c,state,s,minute,observed);
  }
  static synchronized void acceptRows(Context c,JSONArray rows){
    String id=prefs(c).getString("event","");if(id.isEmpty())return;
    for(int i=0;i<rows.length();i++){
      JSONObject r=rows.optJSONObject(i);if(r==null||!id.equals(r.optString("event_id"))||time(r.optString("kickoff_utc"))!=time(prefs(c).getString("kickoff","")))continue;
      String status=r.optString("event_status"),period=r.optString("period");
      if("FINISHED".equals(status)&&r.optInt("verified")==1&&!r.isNull("final_home")&&!r.isNull("final_away")){
        apply(c,"FINAL",r.optString("final_home")+"–"+r.optString("final_away"),-1,System.currentTimeMillis());return;
      }
      if(java.util.Arrays.asList("CANCELLED","CANCELED","POSTPONED","ABANDONED","SUSPENDED").contains(status)){apply(c,status,"—",-1,System.currentTimeMillis());return;}
      long t=time(r.optString("live_utc"));long now=System.currentTimeMillis();
      if(t>=time(prefs(c).getString("kickoff",""))&&now-t>=0&&now-t<120000&&!r.isNull("home_score")&&!r.isNull("away_score")&&java.util.Arrays.asList("R1","R2","HT","1H","2H").contains(period)){
        apply(c,"HT".equals(period)?"HALFTIME":"LIVE",r.optString("home_score")+"–"+r.optString("away_score"),r.optInt("minute",-1),t);return;
      }
      break;
    }
    // No extra background requests. Missing or stale row never means a live score.
    if(System.currentTimeMillis()-prefs(c).getLong("observed",0)>180000){
      NotificationManager n=c.getSystemService(NotificationManager.class);if(n!=null)n.cancel(ID);
      SportsMatchWidget.refresh(c);
    }
  }
  static synchronized void apply(Context c,String state,String score,int minute,long observed){
    SharedPreferences p=prefs(c);
    if(p.getString("event","").isEmpty())return;
    p.edit().putString("state",state).putString("score",score).putInt("minute",minute).putLong("observed",observed).apply();
    SportsMatchWidget.refresh(c);
    NotificationManager n=c.getSystemService(NotificationManager.class);if(n==null)return;
    long age=System.currentTimeMillis()-observed;
    if(!("LIVE".equals(state)||"HALFTIME".equals(state))||observed<=0||age<0||age>=180000||!n.areNotificationsEnabled()){n.cancel(ID);return;}
    if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
    NotificationChannel ch=new NotificationChannel(CHANNEL,"Meci urmărit · Live Updates",NotificationManager.IMPORTANCE_LOW);
    ch.setDescription("Doar meciul selectat explicit");ch.setShowBadge(false);ch.setSound(null,null);n.createNotificationChannel(ch);
    String fixture=p.getString("fixture","Meci"),id=p.getString("event","");
    String phase="HALFTIME".equals(state)?"Pauză":minute>=0?minute+"′":"Live";
    Intent stop=new Intent(c,SportsLiveStopReceiver.class);
    PendingIntent cancel=PendingIntent.getBroadcast(c,ID,stop,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    Notification.Builder b=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.sbr_status_goalwatch)
      .setContentTitle(fixture.replace("·"," — ")).setContentText(score+" · "+phase)
      .setStyle(new Notification.BigTextStyle().bigText(score+" · "+phase+" · captură verificată"))
      .setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_STATUS)
      .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open(c,id))
      .setWhen(observed).setShowWhen(true).setTimeoutAfter(Math.max(1000,180000-age))
      .addAction(R.drawable.sbr_status_idle,"Oprește",cancel);
    if(Build.VERSION.SDK_INT>=36){
      try{Notification.Builder.class.getMethod("setRequestPromotedOngoing",boolean.class).invoke(b,true);}catch(ReflectiveOperationException ignored){}
    }
    try{n.notify(ID,b.build());}catch(SecurityException ignored){}
  }
  static PendingIntent open(Context c,String id){
    Intent i=new Intent(c,MainActivity.class).setAction(Intent.ACTION_VIEW).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    if(id.matches("[0-9]{1,16}"))i.setData(Uri.parse(MainActivity.BASE+"/app?tab=cutremur&cutremur=1&event_id="+id));
    return PendingIntent.getActivity(c,ID,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  }
}