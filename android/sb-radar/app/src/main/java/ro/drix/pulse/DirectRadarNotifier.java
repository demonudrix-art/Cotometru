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

/** Native operator identity notifications and widget; PUSH is informational only. */
final class DirectRadarNotifier {
 private static final String BASE="https://sb-radar-system-pulse-v1.drix-beast-xray.workers.dev/v1/direct/pipeline";
 private static final AtomicBoolean BUSY=new AtomicBoolean(false);
 private static volatile long last=0,lastHeartbeat=0;
 private static SharedPreferences p(Context c){return c.getSharedPreferences("sb_direct_rest_v1",Context.MODE_PRIVATE);}
 static long cachedAt(Context c){return p(c).getLong("at",0);}
 static boolean fresh(Context c){return SmartRadar.recent(cachedAt(c),180000L);}
 private static String text(JSONObject r,String k){return SmartRadar.text(r,k);}
 private static boolean sourceOK(String s){return "NESINE".equals(s)||"ELITBET".equals(s);}
 private static String name(String s){return "NESINE".equals(s)?"Nesine":"ElitBet";}
 private static String section(String s,boolean hit){return "direct-"+(hit?"extrem-":"")+s.toLowerCase(Locale.ROOT);}
 private static String key(JSONObject r){return text(r,"source")+"|"+text(r,"event_id")+"|"+r.optLong("kickoff_ms");}
 static boolean nativeIdentity(JSONObject r,String source){
  if(r==null||!sourceOK(source)||!source.equals(text(r,"source"))||!"PROVIDER_NATIVE_V1".equals(text(r,"identity_contract"))||!text(r,"event_id").matches("[0-9]{1,16}")||!text(r,"market_id").matches("[0-9]{1,16}")||r.optLong("kickoff_ms")<=0||text(r,"home").isEmpty()||text(r,"away").isEmpty())return false;
  String raw=text(r,"kickoff_raw"),proof=text(r,"time_proof");
  try{
   if("NESINE".equals(source))return "PROVIDER_EPOCH".equals(proof)&&raw.matches("[0-9]{13}")&&Long.parseLong(raw)==r.optLong("kickoff_ms");
   return "PROVIDER_EXPLICIT_OFFSET".equals(proof)&&java.time.OffsetDateTime.parse(raw).toInstant().toEpochMilli()==r.optLong("kickoff_ms");
  }catch(Exception e){return false;}
 }
 private static boolean identityOK(JSONObject r,String source){return nativeIdentity(r,source);}
 private static boolean valid(JSONObject r,String source){return r!=null&&sourceOK(source)&&source.equals(text(r,"source"))&&text(r,"event_id").matches("[0-9]{1,16}")&&r.optLong("kickoff_ms")>0&&identityOK(r,source)&&!text(r,"home").isEmpty()&&!text(r,"away").isEmpty()&&"REST_SNAPSHOT".equals(text(r,"transport"));}
 static boolean rankOK(JSONObject r,String source){
  if(r==null||!sourceOK(source)||!source.equals(text(r,"source"))||!text(r,"event_id").matches("[0-9]{1,16}")||r.optLong("kickoff_ms")<=0||!identityOK(r,source)||text(r,"home").isEmpty()||text(r,"away").isEmpty())return false;
  String transport=text(r,"transport");
  boolean rest="REST_SNAPSHOT".equals(transport),push="PUSH_PROVISIONAL".equals(text(r,"price_status"))&&("NESINE".equals(source)&&"WS_STATEFUL".equals(transport)||"ELITBET".equals(source)&&"SSE_STATEFUL".equals(transport));
  if(!rest&&!push)return false;
  if(push&&(r.optBoolean("alert_eligible")||r.optLong("push_received_ms")!=r.optLong("observed_ms")||r.optLong("rest_observed_ms")<=0||r.optLong("rest_observed_ms")>r.optLong("observed_ms")))return false;
  JSONArray q=r.optJSONArray("odds"),o=r.optJSONArray("first_odds");
  if(q==null||o==null||q.length()!=3||o.length()!=3||r.optLong("observed_ms")<=0||r.optLong("observed_ms")>=r.optLong("kickoff_ms"))return false;
  for(int i=0;i<3;i++){double x=q.optDouble(i),y=o.optDouble(i);if(!Double.isFinite(x)||!Double.isFinite(y)||x<=1||y<=1||x>1000||y>1000)return false;}
  double progress=r.optDouble("progress");return Double.isFinite(progress)&&progress>=0&&progress<=100&&r.optInt("rank")>=1&&r.optInt("rank")<=3;
 }
 private static boolean hitOK(JSONObject r,String source){return valid(r,source)&&(("AMPLIFICATION".equals(text(r,"signal_kind"))&&ExtremeKind.validDirectAmplification(r))||(!"AMPLIFICATION".equals(text(r,"signal_kind"))&&r.optBoolean("inverted")))&&r.optDouble("drop")>=50.0&&r.optDouble("rise")>=100.0&&r.optInt("stake_lei")==50&&r.optLong("detected_ms")>0&&r.optLong("detected_ms")<r.optLong("kickoff_ms")&&r.optDouble("odds_at_detection")>1&&Arrays.asList("HOME","AWAY").contains(text(r,"side"));}
 static String route(String s,Uri u){if(s!=null&&s.startsWith("direct-")&&u!=null){String e=u.getQueryParameter("direct_event_id"),ko=u.getQueryParameter("direct_kickoff_ms");if(e!=null&&e.matches("[0-9]{1,16}")){if(ko!=null&&ko.matches("[0-9]{13}"))return "direct-match:"+name(s.endsWith("nesine")?"NESINE":"ELITBET")+":"+e+":"+ko;return s+":"+e;}}return s;}
 static PendingIntent open(Context c,String source,boolean hit,String event,long kickoff){
  String url=MainActivity.BASE+"/app?tab=cutremur&section="+section(source,hit);
  if(event.matches("[0-9]{1,16}")){url+="&direct_event_id="+event;if(kickoff>0)url+="&direct_kickoff_ms="+kickoff;}
  Intent i=new Intent(c,MainActivity.class).setAction(Intent.ACTION_VIEW).setData(Uri.parse(url)).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  return PendingIntent.getActivity(c,(source+hit+event+"|"+kickoff).hashCode(),i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 }
 static PendingIntent openState(Context c,SmartRadar.State s){
  String src=s.section.endsWith("nesine")?"NESINE":"ELITBET";
  return open(c,src,s.section.startsWith("direct-extrem-"),s.id.replaceFirst("^[A-Z]+:",""),s.directKickoff);
 }
 static void poll(Context ctx){
  long t=android.os.SystemClock.elapsedRealtime();if(t-last<25000||!BUSY.compareAndSet(false,true))return;
  last=t;Context c=ctx.getApplicationContext();new Thread(()->{try{sync(c);}finally{BUSY.set(false);}},"SB-Radar-Direct").start();
 }
 // WorkManager owns the process lifetime for an FCM wake and retries network failures.
 static boolean wakeSync(Context c){
  if(!BUSY.compareAndSet(false,true))return false;
  last=android.os.SystemClock.elapsedRealtime();
  try{return sync(c.getApplicationContext());}finally{BUSY.set(false);}
 }
 private static boolean sync(Context c){
  try{
   String token=MainActivity.token(c);if(token==null||token.isEmpty())return false;
   long started=android.os.SystemClock.elapsedRealtime();
   JSONObject root=new JSONObject(MainActivity.readHttp(BASE,token,null));HomeRankCache.annotate(root,started);
   long at=root.optLong("now_ms");if(!root.optBoolean("ok")||!SmartRadar.recent(at,120000L))return false;
   JSONArray sources=root.optJSONArray("sources");if(sources==null)return false;
   p(c).edit().putString("root",root.toString()).putLong("at",at).apply();
   HomeRankCache.accept(c,HomeRankCache.DIRECT,root);
   notifyPushObservations(c,root.optJSONArray("native_push_observations"));notifyHits(c,sources);SportsMatchWidget.refresh(c);flushReceipts(c,token);heartbeat(c,token,sources,at);return true;
  }catch(Exception e){android.util.Log.w("SB_DirectRadar","REST pipeline temporarily unavailable");return false;}
 }

 private static boolean allowed(Context c,String src){
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  if(nm==null||!nm.areNotificationsEnabled()||(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED))return false;
  NotificationChannel ch=nm.getNotificationChannel("sb_direct_rest_"+src.toLowerCase(Locale.ROOT));
  return ch==null||ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;
 }
 private static boolean sendReceipt(String token,JSONObject data){
  try{return new JSONObject(MainActivity.readHttp(BASE.replace("/pipeline","/receipt"),token,data.toString())).optBoolean("ok");}
  catch(Exception ignored){return false;}
 }
 private static void heartbeat(Context c,String token,JSONArray sources,long at){
  long t=android.os.SystemClock.elapsedRealtime();if(lastHeartbeat>0&&t-lastHeartbeat<55000L)return;
  boolean ok=true;int count=0;
  for(int j=0;j<sources.length();j++){
   JSONObject src=sources.optJSONObject(j);String s=text(src,"source");if(!sourceOK(s))continue;
   try{count++;ok=sendReceipt(token,new JSONObject().put("kind","poll").put("source",s).put("api_ms",at).put("notifications_allowed",allowed(c,s)).put("app_version",BuildConfig.VERSION_NAME))&&ok;}catch(JSONException e){ok=false;}
  }
  if(ok&&count==2)lastHeartbeat=t;
 }
 private static void flushReceipts(Context c,String token){
  SharedPreferences pref=p(c);int attempted=0;
  for(Map.Entry<String,?> entry:pref.getAll().entrySet()){
   if(!entry.getKey().startsWith("ack_")||!(entry.getValue() instanceof String))continue;
   if(attempted++>=8)break;
   try{JSONObject data=new JSONObject((String)entry.getValue());if(System.currentTimeMillis()-data.optLong("posted_ms")>604800000L||sendReceipt(token,data))pref.edit().remove(entry.getKey()).apply();}catch(JSONException ignored){}
  }
 }
 private static void notifyPushObservations(Context c,JSONArray rows){
  if(rows==null)return;
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  if(nm==null||!nm.areNotificationsEnabled()||(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED))return;
  SharedPreferences pref=p(c);
  for(int i=0;i<rows.length();i++){
   JSONObject r=rows.optJSONObject(i);if(r==null)continue;
   String src=text(r,"source"),event=text(r,"event_id"),fixture=text(r,"fixture"),evidence=text(r,"evidence");
   long ko=r.optLong("kickoff_ms"),received=r.optLong("received_ms"),expires=r.optLong("expires_ms"),now=System.currentTimeMillis();
   String market=text(r,"market_id"),raw=text(r,"kickoff_raw");
   if(!nativeIdentity(r,src)||fixture.isEmpty()||fixture.length()>240||!"PUSH_UNCONFIRMED_OBSERVATION".equals(text(r,"status"))||!r.optBoolean("informational_only")||!r.has("alert_eligible")||r.optBoolean("alert_eligible")||!("NESINE".equals(src)?"NATIVE_WS_COMPLETE".equals(evidence):"NATIVE_SSE_COMPLETE".equals(evidence)))continue;
   if(received<=0||received>now||now>=expires||expires>ko||expires-received>180000L)continue;
   String key="native_push_info_"+src+"|"+event+"|"+market+"|"+raw,channel="sb_direct_push_info_"+src.toLowerCase(Locale.ROOT);
   if(pref.getBoolean(key,false))continue;
   if(nm.getNotificationChannel(channel)==null){
    NotificationChannel ch=new NotificationChannel(channel,"Observații PUSH · "+name(src),NotificationManager.IMPORTANCE_DEFAULT);
    ch.enableVibration(true);ch.setVibrationPattern(new long[]{0,180,120,180});ch.setSound(null,null);nm.createNotificationChannel(ch);
   }
   NotificationChannel actual=nm.getNotificationChannel(channel);if(actual==null||actual.getImportance()==NotificationManager.IMPORTANCE_NONE)continue;
   String body=fixture+" · 1X2 observat prin PUSH, neconfirmat REST la momentul capturii. Doar informativ.";
   Notification note=new Notification.Builder(c,channel).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("EXTREM PUSH · NECONFIRMAT · "+name(src)).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(open(c,src,false,event,ko)).setAutoCancel(true).setOnlyAlertOnce(true).setTimeoutAfter(expires-now).setVisibility(Notification.VISIBILITY_PRIVATE).build();
   try{
    nm.notify("sb_native_push_info_v1:"+src+":"+event+":"+market+":"+ko,1,note);
    JSONObject receipt=new JSONObject().put("kind","native_push_info_posted").put("source",src).put("event_id",event).put("market_id",market).put("kickoff_raw",raw).put("kickoff_ms",ko).put("received_ms",received).put("posted_ms",System.currentTimeMillis());
    pref.edit().putBoolean(key,true).putString("ack_"+key,receipt.toString()).commit();
   }catch(SecurityException|JSONException ignored){}
  }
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
    boolean hit="PENDING".equals(status)&&r.optBoolean("alert_eligible")&&age>=0&&age<=172800000L&&r.optLong("kickoff_ms")>now&&!pref.getBoolean(seen,false);
    boolean result=Arrays.asList("WIN","LOSS","VOID").contains(status)&&!pref.getBoolean(settled,false)&&r.optLong("settled_ms")>0&&now-r.optLong("settled_ms")>=0&&now-r.optLong("settled_ms")<=86400000;
    if(!hit&&!result)continue;
    String fixture=text(r,"home")+" – "+text(r,"away");
    JSONObject resultData=r.optJSONObject("result");JSONArray score=resultData==null?null:resultData.optJSONArray("score");String finalScore=score!=null&&score.length()==2?" · "+score.optInt(0)+" – "+score.optInt(1):"";
    String body=hit?fixture+" · "+String.format(Locale.ROOT,"−%.1f%% / +%.1f%%",r.optDouble("drop"),r.optDouble("rise"))+" · 50 lei virtuali"+(age>360000?" · detecție anterioară ("+SmartRadar.kickoffLabel(r.optLong("detected_ms"))+")":"")+(r.has("currently_extreme")&&!r.optBoolean("currently_extreme")?" · stare curentă neconfirmată":""):fixture+finalScore+" · "+("WIN".equals(status)?"Câștig virtual":"LOSS".equals(status)?"Pierdere virtuală":"Simulare anulată");
    int nid=0x5D000000|((key+"|"+(hit?"HIT":"SETTLEMENT")).hashCode()&0xffffff);
    Notification n=new Notification.Builder(c,channel).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle((hit?ExtremeKind.label(r)+" · ":"DECONTARE VIRTUALĂ · "+(ExtremeKind.amplification(r)?"AMPLIFICARE · ":""))+name(src)).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(open(c,src,true,text(r,"event_id"),r.optLong("kickoff_ms"))).setAutoCancel(true).setOnlyAlertOnce(hit).setVisibility(Notification.VISIBILITY_PRIVATE).build();
    try{nm.notify(nid,n);JSONObject receipt=new JSONObject().put("kind",nativeIdentity(r,src)?"native_posted":"posted").put("source",src).put("event_id",text(r,"event_id")).put("kickoff_ms",r.optLong("kickoff_ms")).put("stage",hit?"HIT":"SETTLEMENT").put("posted_ms",System.currentTimeMillis());if(nativeIdentity(r,src))receipt.put("market_id",text(r,"market_id")).put("kickoff_raw",text(r,"kickoff_raw"));pref.edit().putBoolean(hit?seen:settled,true).putString("ack_"+(hit?seen:settled),receipt.toString()).commit();}catch(SecurityException|JSONException ignored){}
   }
  }
 }
 static List<SmartRadar.State> states(Context c,boolean ranks){return states(c,ranks,false);}
 static List<SmartRadar.State> states(Context c,boolean ranks,boolean retainWidgetTickets){
  List<SmartRadar.State> out=new ArrayList<>();boolean cacheFresh=ranks?HomeRankCache.available(c,HomeRankCache.DIRECT):fresh(c);
  if(!cacheFresh&&(ranks||!retainWidgetTickets))return out;
  try{
   JSONObject root=ranks?HomeRankCache.snapshot(c,HomeRankCache.DIRECT):new JSONObject(p(c).getString("root","{}"));if(root==null)return out;JSONArray sources=root.optJSONArray("sources");if(sources==null)return out;
   long now=System.currentTimeMillis(),at=cachedAt(c);
   Set<String> detected=new HashSet<>();
   for(int j=0;j<sources.length();j++){
    JSONObject s=sources.optJSONObject(j);String src=text(s,"source");if(!sourceOK(src))continue;
    JSONArray hits=s.optJSONArray("detections");if(hits==null)continue;
    for(int i=0;i<hits.length();i++){JSONObject r=hits.optJSONObject(i);if(hitOK(r,src)&&"PENDING".equals(text(r,"settlement")))detected.add(key(r));}
   }
   for(int j=0;j<sources.length();j++){
    JSONObject s=sources.optJSONObject(j);String src=text(s,"source");if(!sourceOK(src))continue;
    JSONArray a=ranks?HomeRankCache.nativeRows(root,src,now):s.optJSONArray("detections");if(a==null)continue;
    for(int i=0;i<a.length();i++){
     JSONObject r=a.optJSONObject(i);if(ranks?!rankOK(r,src):!valid(r,src))continue;
     long ko=r.optLong("kickoff_ms");

     if(!ranks&&(!hitOK(r,src)||!"PENDING".equals(text(r,"settlement"))||(!retainWidgetTickets&&ko<now-14400000)))continue;
     SmartRadar.State x=new SmartRadar.State();x.id=src+":"+text(r,"event_id");x.directKickoff=ko;x.section=section(src,!ranks);x.fixture=text(r,"home")+" – "+text(r,"away");x.observed=ranks?r.optLong("observed_ms"):at;
     x.mode=ko>now?"SCHEDULED":"STALE";x.stamp=SmartRadar.kickoffLabel(ko);
     x.title=ranks?"TOP "+r.optInt("rank")+" · "+name(src):(ExtremeKind.amplification(r)?"AMPLIFICARE · ":"EXTREM · ")+name(src);
     double progress=ranks?HomeRankCache.progress(r):r.optDouble("progress",0);
     x.value=ranks?String.format(Locale.forLanguageTag("ro-RO"),"%.1f%%",progress):ko>now?SmartRadar.clock(ko):"—";
     x.valueLabel=ranks?"Progres":ko>now?"Start":"Rezultat neconfirmat";
     x.progress=(int)Math.round(Math.max(0,Math.min(100,progress)));x.bar=ranks;
     JSONArray q=r.optJSONArray("odds"),o=r.optJSONArray("first_odds");
     if(q!=null&&o!=null&&q.length()==3&&o.length()==3){
      double q1=q.optDouble(0),q2=q.optDouble(2),o1=o.optDouble(0),o2=o.optDouble(2);
      if(q1>1&&q2>1&&o1>1&&o2>1){x.homeOdds=String.format(Locale.ROOT,"%.2f",q1);x.awayOdds=String.format(Locale.ROOT,"%.2f",q2);x.homeMetric=String.format(Locale.ROOT,"%+.1f%%",100*(q1/o1-1));x.awayMetric=String.format(Locale.ROOT,"%+.1f%%",100*(q2/o2-1));}
     }
     x.contextLine=ranks&&"PUSH_PROVISIONAL".equals(text(r,"price_status"))?("NESINE".equals(src)?"WS + REST · cotă observată":"SSE + REST · cotă observată"):"REST · identitate verificată";
     if(!ranks){x.radarHit=r.optLong("detected_ms");x.radarDrop=r.optDouble("drop");x.radarRise=r.optDouble("rise");x.ticketLine="Bilet simulat · "+("HOME".equals(text(r,"side"))?"1":"2")+" @ "+String.format(Locale.ROOT,"%.2f",r.optDouble("odds_at_detection"))+" · "+r.optInt("stake_lei")+" lei";
      JSONObject l=r.optJSONObject("live");JSONArray score=l==null?null:l.optJSONArray("score");long t=l==null?0:l.optLong("observed_ms");
      boolean validLive=l!=null&&score!=null&&score.length()==2&&t>=ko&&t<=now+10000L&&score.optInt(0,-1)>=0&&score.optInt(1,-1)>=0&&("Superbet matched live".equals(text(l,"source"))&&!nativeIdentity(r,src)||"PROVIDER_NATIVE".equals(text(l,"source"))&&nativeIdentity(r,src))&&Arrays.asList("R1","R2","HT","1H","2H").contains(text(l,"period"));
      if(cacheFresh&&validLive&&SmartRadar.recent(t,120000L)){
       x.mode="LIVE";x.observed=t;x.value=score.optInt(0)+" – "+score.optInt(1);x.valueLabel="Scor";x.title=(ExtremeKind.amplification(r)?"AMPLIFICARE · ":"EXTREM · ")+name(src)+" · LIVE";int min=l.optInt("minute",-1);x.stamp="HT".equals(text(l,"period"))?"PAUZĂ":min>=0?min+"′":"LIVE";x.progress="HT".equals(text(l,"period"))?50:Math.max(0,Math.min(100,min*100/90));x.bar="HT".equals(text(l,"period"))||min>=0;x.contextLine=nativeIdentity(r,src)?"Scor nativ · cote "+name(src):"Scor Superbet asociat · cote "+name(src);
      }else if(retainWidgetTickets&&(!cacheFresh||ko<=now)){
       x.mode="STALE";x.title=(ExtremeKind.amplification(r)?"AMPLIFICARE · ":"EXTREM · ")+name(src)+" · DATE VECHI";x.bar=false;x.stats=false;
       x.value=validLive?score.optInt(0)+" – "+score.optInt(1):"—";
       x.valueLabel=validLive?"Ultimul scor":"Scor neconfirmat";x.stamp=validLive?SmartRadar.clock(t):SmartRadar.clock(at);
       x.contextLine="Decontare neconfirmată · ultima sincronizare "+SmartRadar.clock(at);
       // Never present expired odds or an old score as live.
       if(!cacheFresh){x.homeOdds="";x.awayOdds="";x.homeMetric="";x.awayMetric="";}
      }
     }
     out.add(x);
    }
   }
  }catch(Exception ignored){}
  return out;
 }
}
