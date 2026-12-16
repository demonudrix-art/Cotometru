package ro.drix.pulse;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import org.json.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** REST verified-subset notifications and widget, no real betting action. */
final class DirectRadarNotifier {
 private static final String BASE="https://sb-radar-system-pulse-v1.drix-beast-xray.workers.dev/v1/direct/pipeline";
 private static final AtomicBoolean BUSY=new AtomicBoolean(false);
 private static volatile long last=0;
 private static SharedPreferences p(Context c){return c.getSharedPreferences("sb_direct_rest_v1",Context.MODE_PRIVATE);}
 static long cachedAt(Context c){return p(c).getLong("at",0);}
 static boolean fresh(Context c){return SmartRadar.recent(cachedAt(c),180000L);}
 private static String text(JSONObject r,String k){return SmartRadar.text(r,k);}
 private static boolean sourceOK(String s){return "NESINE".equals(s)||"ELITBET".equals(s);}
 private static String name(String s){return "NESINE".equals(s)?"Nesine":"ElitBet";}
 private static String section(String s,boolean hit){return "direct-"+(hit?"extrem-":"")+s.toLowerCase(Locale.ROOT);}
 private static String key(JSONObject r){return text(r,"source")+"|"+text(r,"event_id")+"|"+r.optLong("kickoff_ms");}
 private static boolean valid(JSONObject r,String source){return r!=null&&sourceOK(source)&&source.equals(text(r,"source"))&&text(r,"event_id").matches("[0-9]{1,16}")&&r.optLong("kickoff_ms")>0&&r.optLong("sb_event_id")>0&&!text(r,"home").isEmpty()&&!text(r,"away").isEmpty()&&"REST_SNAPSHOT".equals(text(r,"transport"));}
 private static boolean hitOK(JSONObject r,String source){return valid(r,source)&&r.optBoolean("inverted")&&r.optDouble("drop")>=50.0&&r.optDouble("rise")>=100.0&&r.optInt("stake_lei")==50&&r.optLong("detected_ms")>0&&r.optLong("detected_ms")<r.optLong("kickoff_ms")&&r.optDouble("odds_at_detection")>1&&Arrays.asList("HOME","AWAY").contains(text(r,"side"));}
 static String route(String s,Uri u){if(s!=null&&s.startsWith("direct-")&&u!=null){String e=u.getQueryParameter("direct_event_id");if(e!=null&&e.matches("[0-9]{1,16}"))return s+":"+e;}return s;}
 static PendingIntent open(Context c,String source,boolean hit,String event){
  String url=MainActivity.BASE+"/app?tab=cutremur&section="+section(source,hit);
  if(event.matches("[0-9]{1,16}"))url+="&direct_event_id="+event;
  Intent i=new Intent(c,MainActivity.class).setAction(Intent.ACTION_VIEW).setData(Uri.parse(url)).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  return PendingIntent.getActivity(c,(source+hit+event).hashCode(),i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 }
 static PendingIntent openState(Context c,SmartRadar.State s){
  String src=s.section.endsWith("nesine")?"NESINE":"ELITBET";
  return open(c,src,s.section.startsWith("direct-extrem-"),s.id.replaceFirst("^[A-Z]+:",""));
 }
 static void poll(Context ctx){
  long t=android.os.SystemClock.elapsedRealtime();if(t-last<25000||!BUSY.compareAndSet(false,true))return;
  last=t;Context c=ctx.getApplicationContext();
  new Thread(()->{
   try{
    String token=MainActivity.token(c);if(token==null||token.isEmpty())return;
    JSONObject root=new JSONObject(MainActivity.readHttp(BASE,token,null));
    long at=root.optLong("now_ms");if(!root.optBoolean("ok")||!SmartRadar.recent(at,120000L))return;
    JSONArray sources=root.optJSONArray("sources");if(sources==null)return;
    p(c).edit().putString("root",root.toString()).putLong("at",at).apply();
    SportsMatchWidget.refresh(c);notifyHits(c,sources);
   }catch(Exception e){android.util.Log.w("SB_DirectRadar","REST pipeline temporarily unavailable");}
   finally{BUSY.set(false);}
  },"SB-Radar-Direct").start();
 }
 private static void notifyHits(Context c,JSONArray sources){
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  if(nm==null||!nm.areNotificationsEnabled()||(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED))return;
  long now=System.currentTimeMillis();SharedPreferences pref=p(c);
  for(int j=0;j<sources.length();j++){
   JSONObject s=sources.optJSONObject(j);String src=text(s,"source");if(!sourceOK(src))continue;
   JSONArray hits=s.optJSONArray("detections");if(hits==null)continue;
   String channel="sb_direct_rest_"+src.toLowerCase(Locale.ROOT);
   if(nm.getNotificationChannel(channel)==null){
    NotificationChannel ch=new NotificationChannel(channel,"Cutremur Extrem REST · "+name(src),NotificationManager.IMPORTANCE_HIGH);
    ch.enableVibration(true);ch.setVibrationPattern(new long[]{0,320,180,320,180,320});ch.setSound(null,null);nm.createNotificationChannel(ch);
   }
   if(nm.getNotificationChannel(channel).getImportance()==NotificationManager.IMPORTANCE_NONE)continue;
   for(int i=0;i<hits.length();i++){
    JSONObject r=hits.optJSONObject(i);if(!hitOK(r,src))continue;
    String key=key(r),seen="hit_"+key,settled="settled_"+key,status=text(r,"settlement");
    long age=now-r.optLong("detected_ms");
    boolean hit="PENDING".equals(status)&&r.optBoolean("alert_eligible")&&age>=0&&age<=360000&&r.optLong("kickoff_ms")>now&&!pref.getBoolean(seen,false);
    boolean result=Arrays.asList("WIN","LOSS","VOID").contains(status)&&pref.getBoolean(seen,false)&&!pref.getBoolean(settled,false)&&r.optLong("settled_ms")>0&&now-r.optLong("settled_ms")>=0&&now-r.optLong("settled_ms")<=86400000;
    if(!hit&&!result)continue;
    String fixture=text(r,"home")+" – "+text(r,"away");
    String body=hit?fixture+" · "+String.format(Locale.ROOT,"−%.1f%% / +%.1f%%",r.optDouble("drop"),r.optDouble("rise"))+" · 50 lei virtuali":fixture+" · "+status+" · simulare virtuală";
    int nid=0x5D000000|(key.hashCode()&0xffffff);
    Notification n=new Notification.Builder(c,channel).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle((hit?"CUTREMUR EXTREM · ":"DECONTARE VIRTUALĂ · ")+name(src)).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(open(c,src,true,text(r,"event_id"))).setAutoCancel(true).setOnlyAlertOnce(hit).setVisibility(Notification.VISIBILITY_PRIVATE).build();
    try{nm.notify(nid,n);pref.edit().putBoolean(hit?seen:settled,true).commit();}catch(SecurityException ignored){}
   }
  }
 }
 static List<SmartRadar.State> states(Context c,boolean ranks){
  List<SmartRadar.State> out=new ArrayList<>();if(!fresh(c))return out;
  try{
   JSONObject root=new JSONObject(p(c).getString("root","{}"));JSONArray sources=root.optJSONArray("sources");if(sources==null)return out;
   long now=System.currentTimeMillis(),at=cachedAt(c);
   Set<String> detected=new HashSet<>();
   for(int j=0;j<sources.length();j++){
    JSONObject s=sources.optJSONObject(j);String src=text(s,"source");if(!sourceOK(src))continue;
    JSONArray hits=s.optJSONArray("detections");if(hits==null)continue;
    for(int i=0;i<hits.length();i++){JSONObject r=hits.optJSONObject(i);if(hitOK(r,src)&&"PENDING".equals(text(r,"settlement")))detected.add(key(r));}
   }
   for(int j=0;j<sources.length();j++){
    JSONObject s=sources.optJSONObject(j);String src=text(s,"source");if(!sourceOK(src))continue;
    JSONArray a=s.optJSONArray(ranks?"top3":"detections");if(a==null)continue;
    for(int i=0;i<a.length();i++){
     JSONObject r=a.optJSONObject(i);if(!valid(r,src))continue;
     long ko=r.optLong("kickoff_ms");
     if(ranks&&(ko<=now||now-r.optLong("observed_ms")>360000||r.optLong("observed_ms")>now+5000||detected.contains(key(r))))continue;
     if(!ranks&&(!hitOK(r,src)||!"PENDING".equals(text(r,"settlement"))||ko<now-14400000))continue;
     SmartRadar.State x=new SmartRadar.State();x.id=src+":"+text(r,"event_id");x.section=section(src,!ranks);x.fixture=text(r,"home")+" – "+text(r,"away");x.observed=at;
     x.mode=ko>now?"SCHEDULED":"STALE";x.stamp=SmartRadar.kickoffLabel(ko);
     x.title=ranks?"TOP "+r.optInt("rank")+" · "+name(src):"EXTREM · "+name(src);
     x.value=ranks?String.format(Locale.ROOT,"%.1f%%",r.optDouble("progress",0)):ko>now?SmartRadar.clock(ko):"—";
     x.valueLabel=ranks?"Progres":ko>now?"Start":"Rezultat neconfirmat";
     x.progress=(int)Math.round(Math.max(0,Math.min(100,r.optDouble("progress",0))));x.bar=ranks;
     JSONArray q=r.optJSONArray("odds"),o=r.optJSONArray("first_odds");
     if(q!=null&&o!=null&&q.length()==3&&o.length()==3){
      double q1=q.optDouble(0),q2=q.optDouble(2),o1=o.optDouble(0),o2=o.optDouble(2);
      if(q1>1&&q2>1&&o1>1&&o2>1){x.homeOdds=String.format(Locale.ROOT,"%.2f",q1);x.awayOdds=String.format(Locale.ROOT,"%.2f",q2);x.homeMetric=String.format(Locale.ROOT,"%+.1f%%",100*(q1/o1-1));x.awayMetric=String.format(Locale.ROOT,"%+.1f%%",100*(q2/o2-1));}
     }
     x.contextLine="REST · identitate verificată";
     if(!ranks){x.radarHit=r.optLong("detected_ms");x.radarDrop=r.optDouble("drop");x.radarRise=r.optDouble("rise");x.ticketLine="Virtual · "+String.format(Locale.ROOT,"%.2f",r.optDouble("odds_at_detection"))+" · 50 lei";}
     else {
      JSONArray pairs=root.optJSONArray("pairs");
      if(pairs!=null)for(int z=0;z<pairs.length();z++){JSONObject pair=pairs.optJSONObject(z);if(pair!=null&&pair.optBoolean("common_top3")&&pair.optLong("sb_event_id")==r.optLong("sb_event_id")&&pair.optLong("kickoff_ms")==ko){x.stamp+=" · COMUN TOP 3";break;}}
     }
     out.add(x);
    }
   }
  }catch(Exception ignored){}
  return out;
 }
}
