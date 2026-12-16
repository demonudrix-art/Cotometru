package ro.drix.pulse;
import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.os.Bundle;
import android.graphics.*;
import android.view.View;
import android.widget.RemoteViews;
import java.util.*;
public class SportsMatchWidget extends AppWidgetProvider{
 private static final String PAGE="ro.drix.pulse.WIDGET_PAGE",STYLE="ro.drix.pulse.WIDGET_STYLE";
 private static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("sb_widget_pages_v2",Context.MODE_PRIVATE);}
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){refresh(c);}
 @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){render(c,m,id);}
 @Override public void onDeleted(Context c,int[] ids){for(int id:ids)prefs(c).edit().remove("page"+id).remove("style"+id).remove("active"+id).apply();}
 @Override public void onReceive(Context c,Intent i){
   super.onReceive(c,i);
   if(!PAGE.equals(i.getAction())&&!STYLE.equals(i.getAction()))return;
   int id=i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);AppWidgetManager m=AppWidgetManager.getInstance(c);
   if(id<0||m.getAppWidgetInfo(id)==null)return;
   if(STYLE.equals(i.getAction())){prefs(c).edit().putInt("style"+id,(prefs(c).getInt("style"+id,0)+1)%4).putInt("page"+id,0).apply();}
   else{
     int n=SmartRadar.widgetStates(c).size(),count=Math.max(1,capacity(c,m,id));int pages=Math.max(1,(n+count-1)/count);
     prefs(c).edit().putInt("page"+id,Math.floorMod(prefs(c).getInt("page"+id,0)+i.getIntExtra("delta",1),pages)).apply();
   }
   render(c,m,id);
 }
 static void refresh(Context c){AppWidgetManager m=AppWidgetManager.getInstance(c);if(m==null)return;for(int id:m.getAppWidgetIds(new ComponentName(c,SportsMatchWidget.class)))render(c,m,id);}
 private static int height(AppWidgetManager m,int id){Bundle b=m.getAppWidgetOptions(id);return b.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,150);}
 private static int style(Context c,AppWidgetManager m,int id){int v=prefs(c).getInt("style"+id,0);if(v!=0)return v;int h=height(m,id);return h>=390?3:h>=200?2:1;}
 private static int capacity(Context c,AppWidgetManager m,int id){
   int h=height(m,id),style=style(c,m,id),available=h-34-(style==3?94:0);
   if(style==3&&available<88)return 0;
   boolean ranksOnly=true;for(SmartRadar.State s:SmartRadar.widgetStates(c)){if(!s.title.startsWith("TOP ")){ranksOnly=false;break;}}
   int perCard=ranksOnly?88:style==2?156:136;
   return Math.max(1,Math.min(ranksOnly?6:3,available/perCard));
 }
 private static PendingIntent styleClick(Context c,int id){Intent i=new Intent(c,SportsMatchWidget.class).setAction(STYLE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);return PendingIntent.getBroadcast(c,0x64000000|id,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
 private static PendingIntent openExternal(Context c,int id){Intent i=new Intent(c,ExternalExtremeActivity.class).setData(android.net.Uri.parse("sbradar://external/radar")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);return PendingIntent.getActivity(c,0x65000000|id,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
 private static Bitmap miniRadar(List<SmartRadar.State> states){
   Bitmap bitmap=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);
   Canvas canvas=new Canvas(bitmap);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);float center=128f,outer=108f;
   paint.setStyle(Paint.Style.FILL);paint.setColor(0x50214965);canvas.drawCircle(center,center,outer,paint);
   paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.5f);
   for(int i=1;i<=4;i++){paint.setColor(i==2?0xffe6c482:0xcc83cbe9);canvas.drawCircle(center,center,outer*i/4f,paint);}
   paint.setColor(0x9a81b8d2);
   for(int i=0;i<8;i++){double angle=i*Math.PI/4;canvas.drawLine(center,center,center+(float)Math.cos(angle)*outer,center+(float)Math.sin(angle)*outer,paint);}
   paint.setStyle(Paint.Style.FILL);paint.setColor(0xff75d4fb);canvas.drawCircle(center,center,4,paint);
   for(SmartRadar.State s:states){
     if(s.title.startsWith("TOP ")||s.radarHit<=0||!Double.isFinite(s.radarDrop)||s.radarDrop<0||!Double.isFinite(s.radarRise)||s.radarRise<0)continue;
     java.time.ZonedDateTime t=java.time.Instant.ofEpochMilli(s.radarHit).atZone(java.time.ZoneId.of("Europe/Bucharest"));
     double angle=(t.getHour()+t.getMinute()/60.0)*Math.PI/12-Math.PI/2;
     float r=(float)Math.min(1,s.radarDrop/100)*outer;
     float px=center+r*(float)Math.cos(angle),py=center+r*(float)Math.sin(angle);
     int tint=s.section.endsWith("nesine")?0xffffd000:s.section.endsWith("elitbet")?0xffa0c040:0xffff3449;paint.setColor((tint&0x00ffffff)|0x44000000);canvas.drawCircle(px,py,12,paint);paint.setColor(tint);canvas.drawCircle(px,py,5,paint);
   }
   return bitmap;
 }
 private static PendingIntent arrow(Context c,int id,int delta){Intent i=new Intent(c,SportsMatchWidget.class).setAction(PAGE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).putExtra("delta",delta);return PendingIntent.getBroadcast(c,id*31+delta,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
 private static String[] teams(String f){String[] a=f.split("\\s*[·–—]\\s*|\\s+-\\s+",2);return a.length==2?a:new String[]{f,""};}
 private static String initials(String s){StringBuilder b=new StringBuilder();for(String t:s.trim().split("\\s+")){if(!t.isEmpty()&&b.length()<3)b.append(t.substring(0,1).toUpperCase(Locale.ROOT));}return b.length()==0?"—":b.toString();}
 private static RemoteViews card(Context c,SmartRadar.State s,boolean compact,boolean collection){
   RemoteViews v=new RemoteViews(c.getPackageName(),compact?R.layout.sports_widget_compact_card:R.layout.sports_widget_score_card);
   boolean live="LIVE".equals(s.mode),dna="dna".equals(s.section),scheduled="SCHEDULED".equals(s.mode),hasTicket=!s.ticketLine.isEmpty();
   // The child layout owns the translucent contrast surface.
   boolean external="external".equals(s.section),betano="betano".equals(s.section);
   boolean finalWin="FINAL_WIN".equals(s.mode),finalLoss="FINAL_LOSS".equals(s.mode);int accent=finalWin?0xff8df5cb:finalLoss?0xffffa9b4:s.section.endsWith("nesine")?0xffffd000:s.section.endsWith("elitbet")?0xffa0c040:external?0xff75d4fb:betano?0xffff7900:live?0xffa4efcf:scheduled?0xffffdfaa:0xfff0f7ff;
   v.setTextViewText(R.id.score_title,s.title);v.setTextColor(R.id.score_title,accent);
   v.setTextViewText(R.id.score_stamp,live?s.stamp+" · "+SmartRadar.clock(s.observed):s.stamp);
   String[] names=teams(s.fixture);
   v.setTextViewText(R.id.score_home,names[0]);v.setTextViewText(R.id.score_away,names[1]);
   boolean idle="IDLE".equals(s.mode);
   v.setTextViewText(R.id.score_home_mark,initials(names[0]));v.setTextViewText(R.id.score_away_mark,initials(names[1]));
   v.setViewVisibility(R.id.score_home_mark,idle?View.GONE:View.VISIBLE);v.setViewVisibility(R.id.score_away_mark,names[1].isEmpty()?View.GONE:View.VISIBLE);v.setViewVisibility(R.id.score_away_group,names[1].isEmpty()?View.GONE:View.VISIBLE);
   v.setTextViewText(R.id.score_value,s.value);v.setTextColor(R.id.score_value,s.title.startsWith("TOP ")?(s.section.endsWith("nesine")?0xffffd000:s.section.endsWith("elitbet")?0xffa0c040:0xffff3449):0xffffffff);
   v.setTextViewText(R.id.score_value_label,s.valueLabel);v.setTextViewText(R.id.score_home_odds,s.homeOdds);v.setTextViewText(R.id.score_away_odds,s.awayOdds);v.setViewVisibility(R.id.score_home_odds,s.homeOdds.isEmpty()?View.GONE:View.VISIBLE);v.setViewVisibility(R.id.score_away_odds,s.awayOdds.isEmpty()?View.GONE:View.VISIBLE);v.setTextViewText(R.id.score_home_metric,s.homeMetric);v.setTextViewText(R.id.score_away_metric,s.awayMetric);
   v.setTextColor(R.id.score_home_metric,s.homeMetric.startsWith("-")?0xff8df5cb:0xffffa9b4);v.setTextColor(R.id.score_away_metric,s.awayMetric.startsWith("-")?0xff8df5cb:0xffffa9b4);
   v.setViewVisibility(R.id.score_home_metric,s.homeMetric.isEmpty()?View.GONE:View.VISIBLE);v.setViewVisibility(R.id.score_away_metric,s.awayMetric.isEmpty()?View.GONE:View.VISIBLE);
   v.setTextViewText(R.id.score_context,s.contextLine);v.setViewVisibility(R.id.score_context,s.contextLine.isEmpty()||(compact&&s.title.startsWith("TOP "))?View.GONE:View.VISIBLE);
   v.setProgressBar(R.id.score_progress,100,s.progress,false);v.setViewVisibility(R.id.score_progress_row,idle||(compact&&!live&&!hasTicket&&s.title.startsWith("TOP "))?View.GONE:View.VISIBLE);v.setViewVisibility(R.id.score_progress,s.bar?View.VISIBLE:View.GONE);
   String stats="Cornere "+s.corners;if(s.stats&&!"—".equals(s.shots)&&!"— – —".equals(s.shots))stats+="  ·  Șuturi "+s.shots;if(s.stats&&!"—".equals(s.onTarget)&&!"— – —".equals(s.onTarget))stats+="  ·  Pe poartă "+s.onTarget;
   v.setTextViewText(R.id.score_stats,stats);v.setViewVisibility(R.id.score_stats,s.stats?View.VISIBLE:View.GONE);
   v.setViewVisibility(R.id.score_perforation,hasTicket?View.VISIBLE:View.GONE);v.setTextViewText(R.id.score_ticket,hasTicket?s.ticketLine:!s.detail.isEmpty()?s.detail:"Observație fără simulare");v.setTextColor(R.id.score_ticket,finalWin?0xff8df5cb:finalLoss?0xffffa9b4:hasTicket?0xffddf8e9:0xffe7eff8);
   PendingIntent open;
   if(s.section.startsWith("direct-")){open=DirectRadarNotifier.openState(c,s);}
   else if(external){
     Intent i=new Intent(c,ExternalExtremeActivity.class).setData(android.net.Uri.parse("sbradar://external/"+s.id+"/"+s.externalOperator)).putExtra("external_match_id",s.id).putExtra("operator_id",s.externalOperator).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
     open=PendingIntent.getActivity(c,0x5E000000|(s.id.hashCode()&0x00ffffff),i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
   }else if(betano)open=BetanoDiagnostic.open(c,s.id,0x5F000000|(s.id.hashCode()&0xffffff));else open=RadarSurface.open(c,s.section,s.id);
   if(collection){v.setOnClickFillInIntent(R.id.score_card,matchIntent(s));}
   else{v.setOnClickPendingIntent(R.id.score_card,open);if(!s.contextEventId.isEmpty())v.setOnClickPendingIntent(R.id.score_context,RadarSurface.open(c,"dna",s.contextEventId));}return v;
 }
 // Collection clicks use the same event routes as RadarSurface and DirectRadarNotifier.
 private static Intent matchIntent(SmartRadar.State s){
   String url=MainActivity.BASE+"/app?tab=cutremur&section="+s.section;
   if(s.section.startsWith("direct-")){
     String e=s.id.replaceFirst("^[A-Z]+:","");
     if(e.matches("[0-9]{1,16}")){url+="&direct_event_id="+e;if(s.directKickoff>0)url+="&direct_kickoff_ms="+s.directKickoff;}
   }else if("dna".equals(s.section)){
     if(s.id.matches("[0-9]{1,16}"))url+="&dna_event_id="+s.id;
   }else if(s.id.matches("[0-9]{1,16}")){
     url=MainActivity.BASE+"/app?tab=cutremur&cutremur=1&event_id="+s.id;
   }
   return new Intent().setData(android.net.Uri.parse(url));
 }
 private static int provider(SmartRadar.State s){
   return s.section.endsWith("nesine")?1:s.section.endsWith("elitbet")?2:0;
 }
 private static boolean rank(SmartRadar.State s){return s.title.startsWith("TOP ");}
 private static int priority(SmartRadar.State s){
   if(!s.ticketLine.isEmpty())return "LIVE".equals(s.mode)?0:1;
   if(!rank(s)&&!"IDLE".equals(s.mode))return 2;
   return rank(s)?3:4;
 }
 private static RemoteViews rankRow(Context c,SmartRadar.State s,boolean collection){
   RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.sports_widget_rank_row);
   int p=provider(s),color=p==1?0xffffd000:p==2?0xffa0c040:0xffff3449;
   String n=s.title.replaceFirst("^TOP ([0-9]+).*$","$1");
   String time=s.stamp.replaceFirst(".*?([0-9]{2}:[0-9]{2}).*","$1");
   if(!time.matches("[0-9]{2}:[0-9]{2}"))time="—";
   v.setTextViewText(R.id.adaptive_rank_source,(p==1?"NES":p==2?"ELT":"SB")+" "+n+(s.stamp.contains("COMUN TOP 3")?" ↔":"")+"\n"+time);
   v.setTextColor(R.id.adaptive_rank_source,color);
   String[] names=teams(s.fixture);
   v.setTextViewText(R.id.adaptive_rank_home,names[0]);v.setTextViewText(R.id.adaptive_rank_away,names[1]);
   v.setTextViewText(R.id.adaptive_rank_home_odds,s.homeOdds.isEmpty()?"—":s.homeOdds);
   v.setTextViewText(R.id.adaptive_rank_away_odds,s.awayOdds.isEmpty()?"—":s.awayOdds);
   v.setTextViewText(R.id.adaptive_rank_home_metric,s.homeMetric.isEmpty()?"—":s.homeMetric);
   v.setTextViewText(R.id.adaptive_rank_away_metric,s.awayMetric.isEmpty()?"—":s.awayMetric);
   v.setTextColor(R.id.adaptive_rank_home_metric,s.homeMetric.isEmpty()?0xffd5e6f2:s.homeMetric.startsWith("-")?0xff8df5cb:0xffffa9b4);
   v.setTextColor(R.id.adaptive_rank_away_metric,s.awayMetric.isEmpty()?0xffd5e6f2:s.awayMetric.startsWith("-")?0xff8df5cb:0xffffa9b4);
   v.setContentDescription(R.id.adaptive_rank_row,s.title+" · "+s.fixture+" · "+s.stamp+" · "+s.homeOdds+" "+s.homeMetric+" · "+s.awayOdds+" "+s.awayMetric);
   if(collection)v.setOnClickFillInIntent(R.id.adaptive_rank_row,matchIntent(s));
   else v.setOnClickPendingIntent(R.id.adaptive_rank_row,s.section.startsWith("direct-")?DirectRadarNotifier.openState(c,s):RadarSurface.open(c,s.section,s.id));
   return v;
 }
 private static String stableKey(SmartRadar.State s){return s.section+"|"+s.id+"|"+s.directKickoff;}
 private static void render(Context c,AppWidgetManager m,int id){
   List<SmartRadar.State> states=new ArrayList<>(SmartRadar.widgetStates(c));
   states.sort(Comparator.comparingInt(SportsMatchWidget::priority).thenComparingInt(SportsMatchWidget::provider));
   int ranks=0,active=0;Set<String> activeKeys=new HashSet<>();
   for(SmartRadar.State s:states){if(rank(s))ranks++;else if(!"IDLE".equals(s.mode)){active++;activeKeys.add(stableKey(s));}}
   boolean fresh=RadarSurface.fresh(c)&&DirectRadarNotifier.fresh(c);
   RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.sports_widget_adaptive);
   String label="SB RADAR · "+ranks+" TOP"+(active>0?" · "+active+" active":"")+(!fresh?" · SINCRONIZARE":"");
   v.setTextViewText(R.id.adaptive_header,label);
   v.setOnClickPendingIntent(R.id.adaptive_header,RadarSurface.open(c,"top3",""));
   if(android.os.Build.VERSION.SDK_INT>=31){
     v.setViewVisibility(R.id.adaptive_list,View.VISIBLE);
     v.setViewVisibility(R.id.adaptive_fallback,View.GONE);
     RemoteViews.RemoteCollectionItems.Builder items=new RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(2).setHasStableIds(true);
     Set<Long> used=new HashSet<>();
     for(SmartRadar.State s:states){
       String key=stableKey(s);long stable=((long)key.hashCode()<<32)|(key.length()&0xffffffffL);while(!used.add(stable))stable++;
       items.addItem(stable,rank(s)?rankRow(c,s,true):card(c,s,true,true));
     }
     v.setRemoteAdapter(R.id.adaptive_list,items.build());
     Intent template=new Intent(c,MainActivity.class).setAction(Intent.ACTION_VIEW).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
     v.setPendingIntentTemplate(R.id.adaptive_list,PendingIntent.getActivity(c,0x6a000000|id,template,PendingIntent.FLAG_MUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
     Set<String> previous=prefs(c).getStringSet("active"+id,Collections.emptySet());
     if(!previous.containsAll(activeKeys))v.setScrollPosition(R.id.adaptive_list,0);
     prefs(c).edit().putStringSet("active"+id,new HashSet<>(activeKeys)).apply();
   }else{
     // Older launchers: keep the active card first; open the large header for any overflow.
     v.setViewVisibility(R.id.adaptive_list,View.GONE);
     v.setViewVisibility(R.id.adaptive_fallback,View.VISIBLE);
     v.removeAllViews(R.id.adaptive_fallback);
     int available=Math.max(0,height(m,id)-34),shown=0;
     for(SmartRadar.State s:states){int cost=rank(s)?36:140;if(shown>0&&available<cost)break;
       v.addView(R.id.adaptive_fallback,rank(s)?rankRow(c,s,false):card(c,s,true,false));available-=cost;shown++;}
     if(shown<states.size())v.setTextViewText(R.id.adaptive_header,label+" · +"+(states.size()-shown));
   }
   m.updateAppWidget(id,v);
 }
}
