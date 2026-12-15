package ro.drix.pulse;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.*;
import java.util.*;

// Display-only TipBot CZ observations. Never sends a wager or asserts a verified result.
final class BetanoDiagnostic {
 static final String CHANNEL="sb_betano_cz_diagnostic_v1", UPCOMING="sb_betano_cz_upcoming_v1";
 static final int UPCOMING_ID=0x5CFE0001;
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("sb_betano_cz_widget_v1",Context.MODE_PRIVATE);}
 private static String text(JSONObject r,String k){return SmartRadar.text(r,k);}
 private static long time(String v){return SmartRadar.time(v);}
 private static boolean eligibleTicket(JSONObject r){
  if(r==null||!r.optBoolean("paper_only")||!"TIPBOT".equals(text(r,"source"))||!"CZ".equals(text(r,"region"))||!text(r,"event_id").matches("cz-[0-9]{1,15}")||r.optDouble("stake_lei")!=40.0)return false;
  double odds=r.optDouble("odds",Double.NaN);
  return Double.isFinite(odds)&&odds>1&&Arrays.asList("1","2").contains(text(r,"selection"))&&r.optDouble("drop")>=50&&r.optDouble("rise")>=100&&time(text(r,"kickoff_utc"))>System.currentTimeMillis()&&"PENDING".equals(text(r,"result_status"));
 }
 private static String fmt(double v){return String.format(Locale.forLanguageTag("ro-RO"),"%.2f",v);}
 private static String ticket(JSONObject r){return "Virtual · "+text(r,"selection")+" @ "+fmt(r.optDouble("odds"))+" · 40 lei";}
 static PendingIntent open(Context c,String id,int request){
  Intent i=new Intent(c,BetanoRadarActivity.class).setData(android.net.Uri.parse("sbradar://betano/"+id)).putExtra("section","extrem").putExtra("event_id",id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  return PendingIntent.getActivity(c,request,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 }
 static void clear(Context c){
  prefs(c).edit().clear().apply();
  NotificationManager nm=c.getSystemService(NotificationManager.class);if(nm!=null)nm.cancel(UPCOMING_ID);
  SportsMatchWidget.refresh(c);
 }
 static void poll(Context c,String token){
  try{
   JSONObject root=new JSONObject(MainActivity.readHttp("https://betano-radar-mobile-v1.drix-beast-xray.workers.dev/mobile/v1/tipbot?view=overview",token,null));
   if(!"TIPBOT".equals(text(root,"source"))||!"Betano".equals(text(root,"operator"))||!"CZ".equals(text(root,"region")))return;
   long clock=System.currentTimeMillis(), last=time(text(root,"last_success_utc"));
   boolean fresh=root.optBoolean("active")&&SmartRadar.recent(last,180000);
   JSONArray input=root.optJSONArray("paperTickets"), tickets=new JSONArray();
   JSONObject next=null;
   if(input!=null)for(int j=0;j<input.length();j++){
    JSONObject r=input.optJSONObject(j);if(!eligibleTicket(r))continue;
    tickets.put(r);
    if(next==null||time(text(r,"kickoff_utc"))<time(text(next,"kickoff_utc")))next=r;
   }
   JSONArray top=root.optJSONArray("top3");
   prefs(c).edit().putString("tickets",tickets.toString()).putString("top",fresh&&top!=null?top.toString():"[]").putLong("observed",fresh?last:0).putLong("received",clock).apply();
   SportsMatchWidget.refresh(c);
   NotificationManager nm=c.getSystemService(NotificationManager.class);
   if(nm==null||!nm.areNotificationsEnabled()||(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED))return;
   if(nm.getNotificationChannel(CHANNEL)==null){
    NotificationChannel ch=new NotificationChannel(CHANNEL,"Betano CZ · observații Extrem",NotificationManager.IMPORTANCE_HIGH);
    ch.setDescription("Observații statistice și simulări fără miză reală");ch.enableVibration(true);ch.setVibrationPattern(new long[]{0,320,180,320,180,320});ch.setSound(null,null);nm.createNotificationChannel(ch);
   }
   if(nm.getNotificationChannel(UPCOMING)==null){
    NotificationChannel ch=new NotificationChannel(UPCOMING,"Betano CZ · meci programat",NotificationManager.IMPORTANCE_LOW);
    ch.setDescription("Numărătoare inversă pentru următoarea simulare virtuală");ch.setSound(null,null);ch.enableVibration(false);nm.createNotificationChannel(ch);
   }
   SharedPreferences p=prefs(c);
   if(fresh&&root.optBoolean("diagnostic_notifications_enabled")&&nm.getNotificationChannel(CHANNEL).getImportance()!=NotificationManager.IMPORTANCE_NONE){
    for(int j=0;j<tickets.length();j++){
     JSONObject r=tickets.optJSONObject(j);if(!r.optBoolean("diagnostic_notice_eligible"))continue;
     long age=clock-time(text(r,"detected_utc"));if(age<0||age>300000)continue;
     String id=text(r,"event_id"),key="seen_"+id+"_"+text(r,"kickoff_utc");
     if(p.getBoolean(key,false))continue;
     int nid=0x5D000000|(id.hashCode()&0xffffff);
     String body=text(r,"fixture")+" · "+ticket(r)+" · Start "+SmartRadar.kickoffLabel(time(text(r,"kickoff_utc")))+" · cote observate, nu ofertă live verificată";
     Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.sbr_status_ticket).setColor(0xffff6b00).setContentTitle("BETANO CZ · OBSERVAȚIE EXTREM").setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(open(c,id,nid)).setAutoCancel(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).build();
     nm.notify(nid,n);p.edit().putBoolean(key,true).commit();
    }
   }
   if(next==null||!fresh||nm.getNotificationChannel(UPCOMING).getImportance()==NotificationManager.IMPORTANCE_NONE){nm.cancel(UPCOMING_ID);return;}
   long ko=time(text(next,"kickoff_utc"));String id=text(next,"event_id");
   String body=text(next,"fixture")+" · "+ticket(next)+" · "+SmartRadar.kickoffLabel(ko);
   Notification n=new Notification.Builder(c,UPCOMING).setSmallIcon(R.drawable.sbr_status_ticket).setColor(0xffff6b00).setContentTitle("BETANO CZ · URMEAZĂ MECIUL").setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(open(c,id,UPCOMING_ID)).setCategory(Notification.CATEGORY_STATUS).setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).setWhen(ko).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true).setTimeoutAfter(Math.max(1000,ko-clock)).build();
   nm.notify(UPCOMING_ID,n);
  }catch(Exception e){
   android.util.Log.w("SB_Radar_Betano","CZ observations unavailable");
   if(!SmartRadar.recent(prefs(c).getLong("observed",0),180000)){NotificationManager nm=c.getSystemService(NotificationManager.class);if(nm!=null)nm.cancel(UPCOMING_ID);SportsMatchWidget.refresh(c);}
  }
 }
 static List<SmartRadar.State> states(Context c,boolean ranking){
  List<SmartRadar.State> out=new ArrayList<>();
  try{
   SharedPreferences p=prefs(c);long at=p.getLong("observed",0),received=p.getLong("received",0);
   boolean fresh=SmartRadar.recent(at,180000);
   if(!SmartRadar.recent(received,7200000)||ranking&&!fresh)return out;
   JSONArray a=new JSONArray(p.getString(ranking?"top":"tickets","[]"));
   for(int j=0;j<a.length()&&j<(ranking?3:40);j++){
    JSONObject r=a.optJSONObject(j);if(r==null)continue;
    String id=text(r,"event_id");long ko=time(text(r,"kickoff_utc"));
    if(!id.matches("cz-[0-9]{1,15}")||ko<=System.currentTimeMillis()||!"TIPBOT".equals(text(r,"source"))||!"CZ".equals(text(r,"region")))continue;
    if(!ranking&&!eligibleTicket(r))continue;
    SmartRadar.State x=new SmartRadar.State();x.section="betano";x.id=id;x.fixture=SmartRadar.fixture(r);x.observed=at;
    x.mode=fresh?"SCHEDULED":"STALE";x.stamp=SmartRadar.kickoffLabel(ko);x.contextLine="Betano CZ · TipBot · "+(fresh?"observat":"date vechi");
    if(ranking){
     double progress=r.optDouble("threshold_progress",Double.NaN);x.title="TOP "+(j+1)+" · BETANO CZ";x.value=Double.isFinite(progress)?fmt(progress)+"%":"—";x.valueLabel="Praguri Extrem";
     x.progress=Double.isFinite(progress)?(int)Math.max(0,Math.min(100,progress)):0;x.bar=Double.isFinite(progress);x.detail="Valori observate · fără simulare";
     double a1=r.optDouble("current1"),a2=r.optDouble("current2");if(Double.isFinite(a1)&&a1>1)x.homeOdds=fmt(a1);if(Double.isFinite(a2)&&a2>1)x.awayOdds=fmt(a2);
    }else{
     x.title="BETANO CZ · "+(fresh?"PROGRAMAT":"DATE VECHI");x.value=fresh?SmartRadar.eta(ko):"—";x.valueLabel="Start";x.ticketLine=ticket(r);x.detail="Fără miză reală";
     double a1=r.optDouble("p1"),a2=r.optDouble("p2");if(Double.isFinite(a1)&&a1>1)x.homeOdds=fmt(a1);if(Double.isFinite(a2)&&a2>1)x.awayOdds=fmt(a2);
    }
    out.add(x);
   }
  }catch(Exception ignored){}
  return out;
 }
}
