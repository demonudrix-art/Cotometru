package ro.drix.pulse;
import org.json.*;
/** Classification at the original detection, never on a later price alone. */
final class ExtremeKind {
 private ExtremeKind(){}
 static boolean amplification(JSONObject r) {
  if(r==null)return false;
  String k=r.optString("signal_kind","");
  if("AMPLIFICATION".equals(k))return true;
  if(!k.isEmpty()||!r.has("opening_1")||!r.has("opening_2"))return false;
  double a=r.optDouble("opening_1"),b=r.optDouble("opening_2");
  return Double.isFinite(a)&&Double.isFinite(b)&&a>1&&b>1&&(("HOME".equals(r.optString("side"))&&a<b)||("AWAY".equals(r.optString("side"))&&b<a));
 }
 static boolean validDirectAmplification(JSONObject r){
  if(r==null||!"AMPLIFICATION".equals(r.optString("signal_kind"))||r.optBoolean("inverted")||!r.optBoolean("no_prior_inversion")||!r.optBoolean("paper_only"))return false;
  JSONArray o=r.optJSONArray("first_odds"),q=r.optJSONArray("odds");
  if(o==null||q==null||o.length()!=3||q.length()!=3)return false;
  for(int j=0;j<3;j++){double a=o.optDouble(j),b=q.optDouble(j);if(!Double.isFinite(a)||!Double.isFinite(b)||a<=1||b<=1||a>1000||b>1000)return false;}
  int i="HOME".equals(r.optString("side"))?0:"AWAY".equals(r.optString("side"))?2:-1;
  long lead=r.optLong("kickoff_ms")-r.optLong("detected_ms");
  return i>=0&&lead>0&&lead<36000000L&&o.optDouble(i)<o.optDouble(2-i)&&q.optDouble(i)<q.optDouble(2-i)&&q.optDouble(i)<=o.optDouble(i)*.5&&q.optDouble(2-i)>=o.optDouble(2-i)*2;
 }
 static String label(JSONObject r){return amplification(r)?"CUTREMUR EXTREM · AMPLIFICARE":"CUTREMUR EXTREM";}
}