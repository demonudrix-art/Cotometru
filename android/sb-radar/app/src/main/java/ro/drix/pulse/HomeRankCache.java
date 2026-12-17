package ro.drix.pulse;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import org.json.*;
import java.util.*;

/** One monotonic, provider-scoped snapshot for Home and launcher rankings.
 * Official alerts and ticket caches remain independent. Never re-rank locally. */
final class HomeRankCache {
 static final String SB_PATH="/api/mobile/cutremur-ranking?hours=6&mode=current";
 static final String SB="sb", DIRECT="direct";
 private static final long TTL=180000L;
 private static final Map<String,JSONObject> memory=new HashMap<>();
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("sb_home_rank_snapshot_v1",Context.MODE_PRIVATE);}
 static double progress(JSONObject r){for(String field:new String[]{"threshold_progress","progress_observed","progress"}){double x=r.optDouble(field,Double.NaN);if(Double.isFinite(x)&&x>=0&&x<=100)return x;}return Double.NaN;}
 private static long at(String kind,JSONObject r){return SB.equals(kind)?RadarSurface.time(r.optString("now")):r.optLong("now_ms");}
 private static boolean fresh(long t,long now){return t>0&&now-t>=-5000L&&now-t<TTL;}
 private static boolean eligible(String kind,JSONObject root,long now){return root!=null&&root.optBoolean("ok")&&fresh(at(kind,root),now)&&(SB.equals(kind)?"current".equals(root.optString("mode"))&&root.optJSONArray("rows")!=null:DIRECT.equals(kind)&&root.optJSONArray("sources")!=null);}
 static synchronized JSONObject snapshot(Context c,String kind){
  try{
   JSONObject r=memory.get(kind);
   if(r==null){r=new JSONObject(prefs(c).getString(kind,"{}"));}
   if(!eligible(kind,r,System.currentTimeMillis()))return null;
   return new JSONObject(r.toString());
  }catch(Exception e){return null;}
 }
 static boolean available(Context c,String kind){return snapshot(c,kind)!=null;}
 static boolean accept(Context c,String kind,JSONObject root){
  synchronized(HomeRankCache.class){
   try{
    long now=System.currentTimeMillis();if(!eligible(kind,root,now))return false;
    JSONObject saved=new JSONObject(root.toString());
    long old=prefs(c).getLong(kind+"_at",0),t=at(kind,saved);
    if(old>now+5000L)old=0;
    if(t<old)return false;
    JSONObject durable=new JSONObject(saved.toString());durable.remove("_local_received_elapsed_ms");durable.remove("_local_fetch_parse_ms");
    memory.put(kind,saved);
    prefs(c).edit().putString(kind,durable.toString()).putLong(kind+"_at",t).apply();
   }catch(Exception e){return false;}
  }
  return true;
 }
 static void publish(Context c,String kind,JSONObject root){
  if(accept(c,kind,root))SportsMatchWidget.refresh(c);
 }
 static void annotate(JSONObject r,long started){long t=SystemClock.elapsedRealtime();try{r.put("_local_received_elapsed_ms",t).put("_local_fetch_parse_ms",t-started);}catch(JSONException ignored){}}
 private static boolean odds(double v){return Double.isFinite(v)&&v>1&&v<=1000;}
 static JSONArray sbRows(JSONObject root,long now){
  JSONArray out=new JSONArray();if(!eligible(SB,root,now))return out;JSONArray a=root.optJSONArray("rows");
  Set<String> seen=new HashSet<>();
  for(int i=0;i<Math.min(3,a.length());i++){
   JSONObject r=a.optJSONObject(i);if(r==null)continue;String id=r.optString("sb_event_id");if(id.isEmpty())id=r.optString("event_id");
   long ko=RadarSurface.time(r.optString("kickoff_utc")),obs=RadarSurface.time(r.optString("observed_utc"));
   if(!id.matches("[0-9]{1,16}")||r.optString("fixture").isEmpty()||ko<=now||!fresh(obs,now)||!Double.isFinite(progress(r)))continue;
   boolean valid=true;for(String f:new String[]{"o1","ox","o2","current1","currentx","current2"})if(!odds(r.optDouble(f,Double.NaN)))valid=false;
   if(!valid||!seen.add(id+"|"+ko))continue;
   try{out.put(new JSONObject(r.toString()).put("_display_rank",i+1).put("sb_event_id",id));}catch(JSONException ignored){}
  }return out;
 }
 static JSONArray nativeRows(JSONObject root,String source,long now){
  JSONArray out=new JSONArray();if(!eligible(DIRECT,root,now))return out;JSONArray sources=root.optJSONArray("sources");Set<String> seen=new HashSet<>();
  for(int j=0;j<sources.length();j++){JSONObject s=sources.optJSONObject(j);if(s==null||!source.equals(s.optString("source"))||!s.optBoolean("native_rank_verified"))continue;JSONArray a=s.optJSONArray("top3");if(a==null)continue;
   for(int i=0;i<Math.min(3,a.length());i++){JSONObject r=a.optJSONObject(i);if(!DirectRadarNotifier.rankOK(r,source)||!Double.isFinite(progress(r)))continue;long t=r.optLong("observed_ms"),ko=r.optLong("kickoff_ms");if(ko<=now||t<=0||now-t>360000L||t>now+5000L||!seen.add(r.optString("event_id")+"|"+ko))continue;out.put(r);}
  }return out;
 }
}
