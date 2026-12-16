package ro.drix.pulse;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
import java.time.*;
import java.time.format.DateTimeFormatter;

/** Display-only projection of existing authenticated monitor and delivered notifications. */
final class SmartRadar {
 static final String PREF="sb_smart_widget_v1";
 static SharedPreferences p(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
 static long now(){return System.currentTimeMillis();}
 static String text(JSONObject r,String k){return r==null||r.isNull(k)?"":r.optString(k,"");}
 static String cap(String s,int max){return s==null?"":s.substring(0,Math.min(max,s.length()));}
 static long time(String v){return RadarSurface.time(v);}
 static boolean recent(long t,long limit){long age=now()-t;return t>0&&age>=-10000L&&age<limit;}
 static String clock(long t){return t<=0?"—":DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.ofEpochMilli(t));}
 static String fixture(JSONObject r){return text(r,"fixture").replace("·"," — ");}
 static String kickoffLabel(long t){
   if(t<=0)return "—";
   ZoneId zone=ZoneId.of("Europe/Bucharest");
   ZonedDateTime date=Instant.ofEpochMilli(t).atZone(zone);
   LocalDate today=Instant.ofEpochMilli(now()).atZone(zone).toLocalDate();
   String day=date.toLocalDate().equals(today)?"Azi":date.toLocalDate().equals(today.plusDays(1))?"Mâine":date.format(DateTimeFormatter.ofPattern("dd.MM"));
   return day+" "+date.format(DateTimeFormatter.ofPattern("HH:mm"));
 }
 static boolean validId(String id){return id.matches("[0-9]{1,16}");}
 static boolean isExtreme(JSONObject r){return r!=null&&"CUTREMUR_EXTREM".equals(r.optString("source","CUTREMUR_EXTREM"));}
 static JSONArray rows(Context c){try{return new JSONArray(p(c).getString("liveRows","[]"));}catch(Exception e){return new JSONArray();}}
 static JSONObject event(Context c){try{return new JSONObject(p(c).getString("event","{}"));}catch(Exception e){return new JSONObject();}}
 static final String[] SCORE_FIELDS={"live_utc","minute","period","home_score","away_score","corners_home","corners_away"};
 static final String[] STAT_FIELDS={"stats_utc","shots_home","shots_away","shots_on_home","shots_on_away"};
 static boolean sameMatch(JSONObject a,JSONObject b){
   long ko=time(text(a,"kickoff_utc"));
   return a!=null&&b!=null&&validId(text(a,"event_id"))&&text(a,"event_id").equals(text(b,"event_id"))&&ko>0&&ko==time(text(b,"kickoff_utc"));
 }
 static boolean validScore(JSONObject r){long t=time(text(r,"live_utc")),k=time(text(r,"kickoff_utc"));return r!=null&&!terminal(r)&&k>0&&t>=k&&t<=now()+10000L&&!"—".equals(num(r,"home_score"))&&!"—".equals(num(r,"away_score"));}
 static void copyFields(JSONObject to,JSONObject from,String[] keys)throws JSONException{for(String k:keys)to.put(k,from.has(k)?from.opt(k):JSONObject.NULL);}
 // The primary list owns membership, results and ticket metadata; merge only newer observed sports data.
 static JSONArray mergeScores(JSONArray primary,JSONArray other){
   JSONArray out=new JSONArray();
   for(int i=0;i<primary.length();i++){
     JSONObject r=primary.optJSONObject(i);if(r==null)continue;
     try{
       JSONObject z=new JSONObject(r.toString());
       if(!terminal(z))for(int j=0;j<other.length();j++){
         JSONObject b=other.optJSONObject(j);if(!sameMatch(z,b)||!validScore(b))continue;
         if(!validScore(z)||time(text(b,"live_utc"))>time(text(z,"live_utc")))copyFields(z,b,SCORE_FIELDS);
         long st=time(text(b,"stats_utc"));if(st>=time(text(z,"kickoff_utc"))&&st<=now()+10000L&&st>time(text(z,"stats_utc")))copyFields(z,b,STAT_FIELDS);
       }
       out.put(z);
     }catch(JSONException e){out.put(r);}
   }return out;
 }
 static synchronized JSONArray acceptRows(Context c,JSONArray rows){
   JSONArray filtered=new JSONArray();
   for(int i=0;i<Math.min(rows.length(),40);i++){JSONObject r=rows.optJSONObject(i);if(r!=null&&validId(text(r,"event_id")))filtered.put(r);}
   filtered=mergeScores(filtered,rows(c));
   p(c).edit().putString("liveRows",filtered.toString()).putLong("liveAt",now()).putBoolean("error",false).apply();
   return filtered;
 }
 static void acceptDnaScores(Context c,JSONArray scores){
   boolean changed;
   synchronized(SmartRadar.class){
     JSONArray old=rows(c),merged=mergeScores(old,scores);changed=!old.toString().equals(merged.toString());
     if(changed)p(c).edit().putString("liveRows",merged.toString()).apply();
   }
   if(changed){SportsMatchWidget.refresh(c);RadarSurface.publish(c);}
 }
 static boolean hasTicket(JSONObject r){String sel=text(r,"selection");return Arrays.asList("1","X","2").contains(sel)&&Double.isFinite(r.optDouble("odds",Double.NaN))&&r.optDouble("odds")>1&&Double.isFinite(r.optDouble("stake_lei",Double.NaN))&&r.optDouble("stake_lei")>0;}

 static synchronized void unavailable(Context c){p(c).edit().putBoolean("error",true).apply();}
 static void received(Context c,Map<String,String> d,String body){
   String stage=d.getOrDefault("stage",""),id=d.getOrDefault("event_id","");
   if(!validId(id))return;
   boolean paper="PAPER_WIN".equals(stage)||"PAPER_LOSS".equals(stage);
   if(paper&&(!"true".equals(d.get("paper_only"))||!"CUTREMUR".equals(d.get("filter_id"))))return;
   boolean dna="MARKET_DNA_INFO".equals(stage)&&"MARKET_DNA".equals(d.get("source"))&&"true".equals(d.get("paper_only"))&&"true".equals(d.get("no_auto_bet"));
   if(dna)return;
   if(!paper&&!"CUTREMUR_PREMATCH_INFO".equals(stage)&&!"CUTREMUR_MATCH_START".equals(stage))return;
   if("CUTREMUR_MATCH_START".equals(stage)&&!"true".equals(d.get("paper_only")))return;
   try{
     JSONObject obj=new JSONObject().put("stage",stage).put("id",id).put("at",now())
       .put("fixture",cap(d.getOrDefault("fixture",""),160)).put("body",cap(body,420))
       .put("phase",d.getOrDefault("delivery_phase","")).put("selection",d.getOrDefault("paper_selection",""));
     p(c).edit().putString("event",obj.toString()).apply();
     SportsMatchWidget.refresh(c);RadarSurface.publish(c);
   }catch(Exception ignored){}
 }
 static String num(JSONObject r,String key){
   if(r==null||r.isNull(key))return "—";
   double v=r.optDouble(key,Double.NaN);
   return Double.isFinite(v)&&v>=0&&v<=Integer.MAX_VALUE&&v==Math.floor(v)?String.valueOf((int)v):"—";
 }
 static String pair(JSONObject r,String h,String a){return num(r,h)+" – "+num(r,a);}
 static String ticket(JSONObject r){
   StringBuilder b=new StringBuilder("Bilet simulat");
   String selection=text(r,"selection");
   if("1".equals(selection)||"2".equals(selection)||"X".equals(selection))b.append(" · ").append(selection);
   double odds=r.optDouble("odds",Double.NaN),stake=r.optDouble("stake_lei",Double.NaN);
   if(Double.isFinite(odds)&&odds>1)b.append(" @ ").append(String.format(Locale.forLanguageTag("ro-RO"),"%.2f",odds));
   if(Double.isFinite(stake)&&stake>=0)b.append(" · ").append(String.format(Locale.forLanguageTag("ro-RO"),"%.0f lei",stake));
   return b.toString();
 }
 static boolean terminal(JSONObject r){
   return Arrays.asList("FINISHED","MARKET_SETTLED","CANCELLED","CANCELED","POSTPONED","ABANDONED").contains(text(r,"event_status"));
 }
 static boolean live(JSONObject r){
   return !terminal(r)&&recent(time(text(r,"live_utc")),120000L)&&time(text(r,"live_utc"))>=time(text(r,"kickoff_utc"))
     &&Arrays.asList("R1","R2","HT","1H","2H").contains(text(r,"period"))
     &&!"—".equals(num(r,"home_score"))&&!"—".equals(num(r,"away_score"));
 }
 static String eta(long t){long m=Math.max(0,(t-now()+59999)/60000);return m>=60?(m/60)+"h "+m%60+"m":m+" min";}
 static final class State{
   String mode="IDLE",title="SB RADAR",fixture="Niciun rezultat disponibil",value="—",detail="",stamp="—",id="",section="top3",shots="—",onTarget="—",corners="—";
   String ticketLine="",homeMetric="",awayMetric="",valueLabel="",contextLine="",contextEventId="",homeOdds="",awayOdds="",externalOperator="";
   int progress=0,extra=0;boolean bar=false,stats=false;long observed=0;double radarDrop=Double.NaN,radarRise=Double.NaN;long radarHit=0,directKickoff=0;
   String critical(){return "LIVE".equals(mode)?value.replace(" ",""):("IDLE".equals(mode)?value:"EXTREME".equals(mode)?"EXTREM":"DNA".equals(mode)?"DNA":"Radar");}
   String summary(){return fixture+" · "+value;}
 }
 static boolean externalValid(JSONObject r){
   return r!=null&&text(r,"match_id").matches("[A-Za-z0-9_-]{1,80}")&&text(r,"operator_id").matches("[0-9]{1,10}")&&!text(r,"home").isEmpty()&&!text(r,"away").isEmpty()&&r.optLong("kickoff",0)>0&&r.optLong("first_hit",0)>0;
 }
 static boolean externalSettlementValid(JSONObject r){
   if(!externalValid(r)||!"FINISHED".equals(text(r,"status"))||!Arrays.asList("WIN","LOSS").contains(text(r,"result_status"))||
     !Arrays.asList("SUPERBET_1X2_REGULATION_VERIFIED","ODDSPLOT_REGULATION_SCORE_VERIFIED").contains(text(r,"result_source")))return false;
   int h=r.optInt("result_home",-1),a=r.optInt("result_away",-1);
   String selection=text(r,"selection"),winner=h>a?"1":h<a?"2":"X";
   double net=r.optDouble("virtual_net_lei",Double.NaN),odds=r.optDouble("odds",Double.NaN);
   boolean win=selection.equals(winner);
   return h>=0&&a>=0&&Arrays.asList("1","2").contains(selection)&&r.optDouble("stake_lei")==50&&Double.isFinite(odds)&&odds>1&&Double.isFinite(net)&&Math.abs(net-(win?50*(odds-1):-50))<0.011&&text(r,"result_status").equals(win?"WIN":"LOSS");
 }
 static void acceptExternal(Context c,JSONObject payload){
   ExternalExtremeNotifier.flushReceipts(c);
   try{
     if(!"ODDSPLOT".equals(text(payload,"source")))return;
     long asOf=payload.optLong("as_of",0)*1000L;
     if(!recent(asOf,180000L))return;
     JSONArray input=payload.optJSONArray("rows");if(input==null)return;
     JSONArray accepted=new JSONArray();
     LinkedHashMap<String,JSONObject> earliest=new LinkedHashMap<>();
     for(int i=0;i<Math.min(100,input.length());i++){
       JSONObject r=input.optJSONObject(i);if(!externalValid(r))continue;
       accepted.put(r);
       String id=text(r,"match_id");JSONObject old=earliest.get(id);
       if(old==null||r.optLong("first_hit")<old.optLong("first_hit"))earliest.put(id,r);
     }
     p(c).edit().putString("externalRowsV2",accepted.toString()).putLong("externalAtV2",asOf).apply();
     if(payload.optBoolean("notifications_enabled",false)){
       long activated=payload.optLong("notification_activated_at",Long.MAX_VALUE);
       // Pick the first eligible discovery per fixture independently of the widget's
       // earliest historical capture, which may predate notification activation.
       Map<String,JSONObject> pending=new LinkedHashMap<>();
       for(int i=0;i<accepted.length();i++){
         JSONObject r=accepted.optJSONObject(i);
         if(r==null||r.optLong("discovered_at")<activated||r.optLong("kickoff")*1000L<=now())continue;
         String id=text(r,"match_id");JSONObject old=pending.get(id);
         if(old==null||r.optLong("first_hit")<old.optLong("first_hit"))pending.put(id,r);
       }
       for(JSONObject r:pending.values()){
         Map<String,String> d=new HashMap<>();
         d.put("stage","CUTREMUR_EXTERNAL_INFO");d.put("source","ODDSPLOT");d.put("information_only","true");
         d.put("external_match_id",text(r,"match_id"));d.put("operator_id",text(r,"operator_id"));d.put("operator",text(r,"operator"));
         d.put("first_hit",text(r,"first_hit"));d.put("discovered_at",text(r,"discovered_at"));d.put("kickoff",text(r,"kickoff"));
         d.put("body",cap(text(r,"home")+" – "+text(r,"away")+" · anomalie 1X2 documentată în D1 · "+clock(r.optLong("first_hit")*1000L)+" · OddsPlot",420));
         ExternalExtremeNotifier.post(c,d);
       }
     }
     JSONArray paper=payload.optJSONArray("paper");
     if(paper!=null){
       p(c).edit().putString("externalPaperV1",paper.toString()).apply();
       if(payload.optBoolean("notifications_enabled",false))ExternalExtremeNotifier.updateSettlements(c,paper);
     }
     ExternalExtremeNotifier.updateProgress(c,accepted);
     SportsMatchWidget.refresh(c);
   }catch(Exception e){android.util.Log.w("SB_Radar_External","External widget update unavailable",e);}
 }
 static List<State> externalStates(Context c){
   List<State> out=new ArrayList<>();
   try{
     SharedPreferences pref=p(c);long at=pref.getLong("externalAtV2",0);boolean fresh=recent(at,180000L);
     if(!recent(at,7200000L))return out;
     JSONArray a=new JSONArray(pref.getString("externalRowsV2","[]"));
     JSONArray paper=new JSONArray(pref.getString("externalPaperV1","[]"));
     Map<String,JSONObject> receipts=new HashMap<>();
     for(int i=0;i<paper.length();i++){JSONObject r=paper.optJSONObject(i);if(externalValid(r))receipts.put(text(r,"match_id"),r);}
     Map<String,JSONObject> first=new LinkedHashMap<>();Map<String,Integer> counts=new HashMap<>();
     for(int i=0;i<a.length();i++){
       JSONObject r=a.optJSONObject(i);if(!externalValid(r)||r.optLong("kickoff")*1000L<now()-14400000L||Arrays.asList("FINISHED","CANCELLED","CANCELED","POSTPONED","ABANDONED","MARKET_SETTLED").contains(text(r,"status"))||Arrays.asList("WIN","LOSS","VOID").contains(text(receipts.get(text(r,"match_id")),"result_status")))continue;
       String id=text(r,"match_id");counts.put(id,counts.getOrDefault(id,0)+1);
       JSONObject old=first.get(id);if(old==null||r.optLong("first_hit")<old.optLong("first_hit"))first.put(id,r);
     }
     List<JSONObject> ordered=new ArrayList<>(first.values());ordered.sort(Comparator.comparingLong(r->r.optLong("kickoff")));
     for(JSONObject r:ordered){
       State x=new State();x.section="external";x.id=text(r,"match_id");x.externalOperator=text(r,"operator_id");x.fixture=text(r,"home")+" – "+text(r,"away");x.observed=at;
       long ko=r.optLong("kickoff")*1000L;boolean pre=ko>now();
       x.mode=fresh&&pre?"SCHEDULED":"STALE";x.title="CUTREMUR EXTREM EXTERN · "+(!fresh?"DATE VECHI":pre?"PROGRAMAT":"AȘTEPTARE SCOR");
       x.value=fresh&&pre?clock(ko):"—";x.valueLabel=pre?"Start":"Stare";x.stamp=pre?kickoffLabel(ko):kickoffLabel(ko);
       long scoreAt=r.optLong("score_observed_at")*1000L;
       if(fresh&&"LIVE".equals(text(r,"status"))&&recent(scoreAt,180000L)&&scoreAt>=ko&&!"—".equals(num(r,"live_home"))&&!"—".equals(num(r,"live_away"))){
         x.mode="LIVE";x.title="CUTREMUR EXTREM EXTERN · LIVE";x.value=pair(r,"live_home","live_away");x.valueLabel="Scor";x.observed=scoreAt;
         boolean ht="HT".equals(text(r,"live_period"));int minute=r.optInt("live_minute",-1);
         x.stamp=ht?"PAUZĂ":minute>=0?minute+"′":"LIVE";x.bar=ht||minute>=0;x.progress=ht?50:Math.max(0,Math.min(100,minute*100/90));if(!r.isNull("live_corners_home")&&!r.isNull("live_corners_away")){x.stats=true;x.corners=pair(r,"live_corners_home","live_corners_away");}
       }
       x.detail=text(r,"operator")+" · "+clock(r.optLong("first_hit")*1000L)+" · "+counts.getOrDefault(x.id,1)+" confirmări";
       if(!fresh)x.detail="Ultima detecție stocată · "+x.detail;
       double a1=r.optDouble("p1",Double.NaN),a2=r.optDouble("p2",Double.NaN),o1=r.optDouble("opening_1",Double.NaN),o2=r.optDouble("opening_2",Double.NaN);
       if(Double.isFinite(a1)&&a1>1&&Double.isFinite(o1)&&o1>1){x.homeOdds=String.format(Locale.forLanguageTag("ro-RO"),"%.2f",a1);x.homeMetric=String.format(Locale.forLanguageTag("ro-RO"),"%+.1f%%",100*(a1/o1-1));}
       if(Double.isFinite(a2)&&a2>1&&Double.isFinite(o2)&&o2>1){x.awayOdds=String.format(Locale.forLanguageTag("ro-RO"),"%.2f",a2);x.awayMetric=String.format(Locale.forLanguageTag("ro-RO"),"%+.1f%%",100*(a2/o2-1));}
       if(Double.isFinite(a1)&&Double.isFinite(a2)&&o1>1&&o2>1){
         boolean home="HOME".equals(text(r,"side"));
         x.radarDrop=100*(1-(home?a1/o1:a2/o2));x.radarRise=100*((home?a2/o2:a1/o1)-1);x.radarHit=r.optLong("first_hit")*1000L;
       }
       JSONObject receipt=receipts.get(x.id);
       if(receipt!=null&&"PENDING".equals(text(receipt,"result_status"))&&Double.isFinite(receipt.optDouble("odds",Double.NaN))&&receipt.optDouble("stake_lei")==50)x.ticketLine="Virtual · "+text(receipt,"selection")+" @ "+String.format(Locale.forLanguageTag("ro-RO"),"%.2f",receipt.optDouble("odds"))+" · 50 lei";
       x.contextLine=x.detail+" · Cote OddsPlot"+("LIVE".equals(x.mode)?" · Scor "+text(r,"score_source"):"");out.add(x);
     }

   }catch(Exception ignored){}
   return out;
 }
 static List<State> widgetStates(Context c){
   List<JSONObject> eligible=new ArrayList<>();Set<String> seen=new HashSet<>();
   SharedPreferences pref=p(c);boolean fresh=recent(pref.getLong("liveAt",0),180000L)&&!pref.getBoolean("error",false);
   JSONArray a=rows(c);JSONObject notice=event(c);String stage=text(notice,"stage");
   for(int i=0;i<a.length();i++){JSONObject r=a.optJSONObject(i);if(!isExtreme(r)||Arrays.asList("WIN","LOSS","VOID").contains(text(r,"result_status"))||time(text(r,"kickoff_utc"))<=0)continue;
     if(terminal(r)&&!(hasTicket(r)&&"PENDING".equals(text(r,"result_status"))))continue;
     if(Arrays.asList("PAPER_WIN","PAPER_LOSS").contains(stage)&&text(notice,"id").equals(text(r,"event_id")))continue;
     if(seen.add(text(r,"event_id")+"|"+text(r,"kickoff_utc")+"|"+text(r,"source")))eligible.add(r);
   }
   eligible.sort(Comparator.comparingInt((JSONObject r)->fresh&&live(r)?0:time(text(r,"kickoff_utc"))<=now()?1:2).thenComparingLong(r->time(text(r,"kickoff_utc"))));
   List<State> states=new ArrayList<>();
   for(JSONObject r:eligible){
     State s=new State();boolean dna="MARKET_DNA".equals(text(r,"source"));String label=dna?"MARKET DNA":"CUTREMUR EXTREM";s.section=dna?"dna":"top3";s.id=text(r,"event_id");s.fixture=fixture(r);long ko=time(text(r,"kickoff_utc"));s.observed=pref.getLong("liveAt",0);
     if(hasTicket(r))s.ticketLine=ticket(r);
     if(terminal(r)){s.mode="STALE";s.title=label+" · DECONTARE";s.stamp=clock(s.observed);s.value="—";s.detail="Decontare neconfirmată";s.valueLabel="Rezultat în așteptare";}
     else if(!fresh){s.mode="STALE";s.title=label+" · DATE VECHI";s.observed=validScore(r)?time(text(r,"live_utc")):s.observed;s.stamp=clock(s.observed);s.value=validScore(r)?pair(r,"home_score","away_score"):"—";s.valueLabel=validScore(r)?"Ultimul scor":"Scor neconfirmat";s.detail="Sincronizare necesară";}
     else if(live(r)){s.mode="LIVE";s.title=label+" · LIVE";s.value=pair(r,"home_score","away_score");s.observed=time(text(r,"live_utc"));String minute=num(r,"minute");boolean ht="HT".equals(text(r,"period"));s.stamp=ht?"PAUZĂ":"—".equals(minute)?"LIVE":minute+"′";s.progress=ht?50:Math.min(100,Math.max(0,r.optInt("minute",0)*100/90));s.bar=ht||!"—".equals(minute);s.stats=true;s.corners=pair(r,"corners_home","corners_away");if(recent(time(text(r,"stats_utc")),120000L)&&time(text(r,"stats_utc"))>=ko){s.shots=pair(r,"shots_home","shots_away");s.onTarget=pair(r,"shots_on_home","shots_on_away");}}
     else if(ko>now()){s.mode="SCHEDULED";s.title=label+" · PROGRAMAT";s.value=clock(ko);s.stamp=kickoffLabel(ko);}
     else{s.mode="STALE";s.title=label+" · AȘTEPTARE SCOR";s.value=validScore(r)?pair(r,"home_score","away_score"):"—";s.stamp=clock(validScore(r)?time(text(r,"live_utc")):ko);s.valueLabel=validScore(r)?"Ultimul scor":"Scor neconfirmat";s.detail="Scor neconfirmat";}
     states.add(s);
   }
   int own=states.size();
   List<State> external=DirectRadarNotifier.states(c,false,true);states.addAll(external);
   // Widget shows live observations first, then scheduled observations and only upcoming ranking entries.
   states.sort(Comparator.comparingInt((State s)->"LIVE".equals(s.mode)?0:"SCHEDULED".equals(s.mode)?1:2));
   Set<String> existing=new HashSet<>();for(State x:states)existing.add(x.id);
   if(RadarSurface.fresh(c)){
     JSONArray ranks=RadarSurface.rows(c);int added=0;
     for(int i=0;i<ranks.length()&&added<3;i++){
       JSONObject row=ranks.optJSONObject(i);
       if(row==null||time(text(row,"kickoff"))<=now())continue;
       State x=topState(c,i);if(!x.id.isEmpty()&&existing.add(x.id)){states.add(x);added++;}
     }
   }
   for(State x:DirectRadarNotifier.states(c,true))if(existing.add(x.id))states.add(x);
   if(states.isEmpty()){
     State idle=new State();idle.mode="IDLE";idle.title="SB RADAR · MONITORIZARE";idle.fixture="Niciun meci activ";idle.value="—";idle.valueLabel="";idle.stamp="";idle.detail=fresh?"Monitorizare internă activă":"Sincronizare în așteptare";states.add(idle);
   }
   for(State x:states){if(!x.section.startsWith("direct-")&&!"external".equals(x.section)&&!"betano".equals(x.section))x.contextLine=(fresh&&own>0?"Extrem "+own:"")+(!external.isEmpty()?(fresh&&own>0?" · ":"")+"Extern "+external.size():"");if(x.valueLabel.isEmpty())x.valueLabel="LIVE".equals(x.mode)?"Scor":"SCHEDULED".equals(x.mode)?"Start":"Stare";}
   return states;
 }
 static State current(Context c){
   State s=new State();SharedPreferences pref=p(c);JSONArray arr=rows(c);JSONObject notice=event(c);
   String stage=text(notice,"stage"),noticeId=text(notice,"id");long at=notice.optLong("at",0);
   boolean monitorFresh=recent(pref.getLong("liveAt",0),180000L)&&!pref.getBoolean("error",false);
   boolean finalNotice=recent(at,1800000L)&&("PAPER_WIN".equals(stage)||"PAPER_LOSS".equals(stage));
   JSONObject focus=null;int rank=99,active=0;
   for(int i=0;i<arr.length();i++){
     JSONObject r=arr.optJSONObject(i);if(!isExtreme(r)||terminal(r)||(finalNotice&&noticeId.equals(text(r,"event_id"))))continue;
     long ko=time(text(r,"kickoff_utc"));if(ko<=0)continue;
     int q=monitorFresh&&live(r)?0:ko<=now()?1:2;
     active++;
     if(q<rank||(q==rank&&focus!=null&&ko<time(text(focus,"kickoff_utc")))){rank=q;focus=r;}
   }
   boolean newAlert=recent(at,600000L)&&"CUTREMUR_PREMATCH_INFO".equals(stage);
   boolean startNotice=recent(at,300000L)&&"CUTREMUR_MATCH_START".equals(stage);
   if(focus!=null&&rank==0){
     boolean dna="MARKET_DNA".equals(text(focus,"source"));s.mode="LIVE";s.title=dna?"MARKET DNA · LIVE":"CUTREMUR · LIVE";if(dna)s.section="dna";s.fixture=fixture(focus);s.id=text(focus,"event_id");s.extra=Math.max(0,active-1);
     s.value=pair(focus,"home_score","away_score");s.observed=time(text(focus,"live_utc"));String minute=num(focus,"minute");
     boolean ht="HT".equals(text(focus,"period"));s.stamp=ht?"PAUZĂ":"—".equals(minute)?"LIVE":minute+"′";
     s.progress=ht?50:Math.min(100,Math.max(0,focus.optInt("minute",0)*100/90));s.bar=ht||!"—".equals(minute);
     s.stats=true;s.corners=pair(focus,"corners_home","corners_away");
     if(recent(time(text(focus,"stats_utc")),120000L)&&time(text(focus,"stats_utc"))>=time(text(focus,"kickoff_utc"))){s.shots=pair(focus,"shots_home","shots_away");s.onTarget=pair(focus,"shots_on_home","shots_on_away");}
     s.ticketLine=hasTicket(focus)?ticket(focus):"";s.detail=(s.ticketLine.isEmpty()?"Observație fără simulare":s.ticketLine)+" · "+clock(s.observed)+(s.extra>0?" · +"+s.extra+" meciuri":"");return s;
   }
   if((newAlert||startNotice)&&(focus==null||!noticeId.equals(text(focus,"event_id")))){
     s.mode="EXTREME";s.title=newAlert?"CUTREMUR EXTREM · NOU":"CUTREMUR · START";s.id=noticeId;s.fixture=text(notice,"fixture");if(s.fixture.isEmpty())s.fixture="Detecție #"+noticeId;
     s.value=newAlert?"EXTREM":"START";s.stamp=clock(at);s.detail=text(notice,"body");s.observed=at;return s;
   }
   if(focus!=null){
     boolean dna="MARKET_DNA".equals(text(focus,"source"));if(dna)s.section="dna";String label=dna?"MARKET DNA":"CUTREMUR";s.id=text(focus,"event_id");s.fixture=fixture(focus);s.extra=Math.max(0,active-1);
     long ko=time(text(focus,"kickoff_utc"));s.observed=pref.getLong("liveAt",0);
     if(!monitorFresh){s.mode="STALE";s.title=label+" · DATE VECHI";s.value="—";s.stamp=clock(s.observed);s.detail="Ultima stare cunoscută · sincronizare necesară";return s;}
     if(ko>now()){
       s.mode="SCHEDULED";s.title=label+" · PROGRAMAT";s.value=eta(ko);s.stamp=clock(ko);s.ticketLine=hasTicket(focus)?ticket(focus):"";s.detail=(s.ticketLine.isEmpty()?"Observație fără simulare":s.ticketLine)+(s.extra>0?" · +"+s.extra+" meciuri":"");return s;
     }
     s.mode="STALE";s.title=label+" · AȘTEPTARE SCOR";s.value="—";s.stamp=clock(time(text(focus,"live_utc")));s.detail="Date live neconfirmate";return s;
   }
   if(finalNotice){
     s.mode="FINAL";s.title="PAPER_WIN".equals(stage)?"REZULTAT SIMULAT · WIN":"REZULTAT SIMULAT · LOSS";
     s.id=noticeId;s.fixture=text(notice,"fixture");if(s.fixture.isEmpty())s.fixture="Meci #"+noticeId;
     s.value="FINAL";s.stamp=clock(at);s.detail=text(notice,"body");s.observed=at;return s;
   }
   return topState(c);
 }
 static State topState(Context c){return topState(c,0);}
 static State topState(Context c,int index){
   State s=new State();JSONObject top=RadarSurface.rows(c).optJSONObject(index);s.observed=RadarSurface.prefs(c).getLong("rankAt",0);
   s.title=RadarSurface.fresh(c)?"SB RADAR · PRIMA POZIȚIE":"SB RADAR · DATE VECHI";
   s.stamp=clock(s.observed)+" · 6h";s.detail=RadarSurface.pulse(c);
   if(top!=null){s.fixture=fixture(top);s.id=text(top,"id");boolean fresh=RadarSurface.fresh(c);s.value=fresh?RadarSurface.percent(top):"—";s.progress=Math.max(0,Math.min(100,(int)top.optDouble("extreme",0)));s.bar=fresh&&top.has("extreme");s.title=fresh?"TOP "+(index+1)+" · SUPERBET":"SB RADAR · DATE VECHI";s.valueLabel="Praguri Extrem";if(fresh&&top.has("aDelta")&&top.has("bDelta")){s.homeMetric=String.format(Locale.forLanguageTag("ro-RO"),"%+.1f%%",top.optDouble("aDelta"));s.awayMetric=String.format(Locale.forLanguageTag("ro-RO"),"%+.1f%%",top.optDouble("bDelta"));}long ko=time(text(top,"kickoff"));if(ko>now())s.stamp=kickoffLabel(ko);if(fresh&&top.has("aOdds")&&top.has("bOdds")&&top.has("xOdds")&&top.has("extreme")){s.homeOdds=String.format(Locale.forLanguageTag("ro-RO"),"%.2f",top.optDouble("aOdds"));s.awayOdds=String.format(Locale.forLanguageTag("ro-RO"),"%.2f",top.optDouble("bOdds"));s.detail=(top.optBoolean("reversal")?"Favorit inversat":"Favorit neschimbat")+" · X "+String.format(Locale.forLanguageTag("ro-RO"),"%.2f",top.optDouble("xOdds"))+" · "+clock(time(text(top,"confirmedUtc")));}else{s.detail=fresh?"Cote actuale neconfirmate":"Ultima actualizare "+clock(s.observed);}}
   return s;
 }
}