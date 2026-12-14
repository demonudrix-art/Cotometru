package ro.drix.pulse;
import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import java.util.*;
public class SportsMatchWidget extends AppWidgetProvider{
 private static final String PAGE="ro.drix.pulse.WIDGET_PAGE";
 private static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("sb_widget_pages_v2",Context.MODE_PRIVATE);}
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){refresh(c);}
 @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){render(c,m,id);}
 @Override public void onDeleted(Context c,int[] ids){for(int id:ids)prefs(c).edit().remove("page"+id).apply();}
 @Override public void onReceive(Context c,Intent i){super.onReceive(c,i);if(PAGE.equals(i.getAction())){int id=i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);AppWidgetManager m=AppWidgetManager.getInstance(c);if(id<0||m.getAppWidgetInfo(id)==null)return;int n=SmartRadar.widgetStates(c).size(),count=capacity(m,id);int pages=Math.max(1,(n+count-1)/count);int old=prefs(c).getInt("page"+id,0);prefs(c).edit().putInt("page"+id,Math.floorMod(old+i.getIntExtra("delta",1),pages)).apply();render(c,m,id);}}
 static void refresh(Context c){AppWidgetManager m=AppWidgetManager.getInstance(c);if(m==null)return;for(int id:m.getAppWidgetIds(new ComponentName(c,SportsMatchWidget.class)))render(c,m,id);}
 private static int capacity(AppWidgetManager m,int id){int h=m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,150);return h>=480?3:h>=320?2:1;}
 private static PendingIntent arrow(Context c,int id,int delta){Intent i=new Intent(c,SportsMatchWidget.class).setAction(PAGE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).putExtra("delta",delta);return PendingIntent.getBroadcast(c,id*31+delta,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
 private static String[] teams(String f){String[] a=f.split("\\s*[·–—]\\s*|\\s+-\\s+",2);return a.length==2?a:new String[]{f,""};}
 private static String initials(String s){StringBuilder b=new StringBuilder();for(String t:s.trim().split("\\s+")){if(!t.isEmpty()&&b.length()<3)b.append(t.substring(0,1).toUpperCase(Locale.ROOT));}return b.length()==0?"—":b.toString();}
 private static RemoteViews card(Context c,SmartRadar.State s,boolean compact){
   RemoteViews v=new RemoteViews(c.getPackageName(),compact?R.layout.sports_widget_compact_card:R.layout.sports_widget_score_card);
   boolean live="LIVE".equals(s.mode),dna="dna".equals(s.section),scheduled="SCHEDULED".equals(s.mode),hasTicket=!s.ticketLine.isEmpty();
   int bg=live?R.drawable.widget_score_live:dna?R.drawable.widget_score_dna:R.drawable.widget_score_extrem;
   if(!RadarSurface.transparent(c))bg=R.drawable.widget_score_solid;
   v.setInt(R.id.score_card,"setBackgroundResource",bg);
   boolean external="external".equals(s.section);
   boolean finalWin="FINAL_WIN".equals(s.mode),finalLoss="FINAL_LOSS".equals(s.mode);int accent=finalWin?0xff80dfc3:finalLoss?0xfff18a95:external?0xff75d4fb:live?0xffa4efcf:scheduled?0xffffdfaa:0xffc7dcf3;
   v.setTextViewText(R.id.score_title,s.title);v.setTextColor(R.id.score_title,accent);
   v.setTextViewText(R.id.score_stamp,live?s.stamp+" · "+SmartRadar.clock(s.observed):s.stamp);
   String[] names=teams(s.fixture);
   v.setTextViewText(R.id.score_home,names[0]);v.setTextViewText(R.id.score_away,names[1]);
   v.setTextViewText(R.id.score_home_mark,initials(names[0]));v.setTextViewText(R.id.score_away_mark,initials(names[1]));v.setViewVisibility(R.id.score_home_mark,View.VISIBLE);v.setViewVisibility(R.id.score_away_mark,View.VISIBLE);
   boolean idle="IDLE".equals(s.mode);v.setViewVisibility(R.id.score_home_mark,idle?View.GONE:View.VISIBLE);v.setViewVisibility(R.id.score_away_group,names[1].isEmpty()?View.GONE:View.VISIBLE);
   v.setTextViewText(R.id.score_value,s.value);v.setTextColor(R.id.score_value,s.title.startsWith("TOP ")?0xffffd383:0xffffffff);
   v.setTextViewText(R.id.score_value_label,s.valueLabel);v.setTextViewText(R.id.score_home_odds,s.homeOdds);v.setTextViewText(R.id.score_away_odds,s.awayOdds);v.setViewVisibility(R.id.score_home_odds,s.homeOdds.isEmpty()?View.GONE:View.VISIBLE);v.setViewVisibility(R.id.score_away_odds,s.awayOdds.isEmpty()?View.GONE:View.VISIBLE);v.setTextViewText(R.id.score_home_metric,s.homeMetric);v.setTextViewText(R.id.score_away_metric,s.awayMetric);
   v.setTextColor(R.id.score_home_metric,s.homeMetric.startsWith("-")?0xff80dfc3:0xfff18a95);v.setTextColor(R.id.score_away_metric,s.awayMetric.startsWith("-")?0xff80dfc3:0xfff18a95);
   v.setViewVisibility(R.id.score_home_metric,s.homeMetric.isEmpty()?View.GONE:View.VISIBLE);v.setViewVisibility(R.id.score_away_metric,s.awayMetric.isEmpty()?View.GONE:View.VISIBLE);
   v.setTextViewText(R.id.score_context,s.contextLine);v.setViewVisibility(R.id.score_context,s.contextLine.isEmpty()?View.GONE:View.VISIBLE);
   v.setProgressBar(R.id.score_progress,100,s.progress,false);v.setViewVisibility(R.id.score_progress_row,idle?View.GONE:View.VISIBLE);v.setViewVisibility(R.id.score_progress,s.bar?View.VISIBLE:View.GONE);
   String stats="Cornere "+s.corners;if(s.stats&&!"—".equals(s.shots)&&!"— – —".equals(s.shots))stats+="  ·  Șuturi "+s.shots;if(s.stats&&!"—".equals(s.onTarget)&&!"— – —".equals(s.onTarget))stats+="  ·  Pe poartă "+s.onTarget;
   v.setTextViewText(R.id.score_stats,stats);v.setViewVisibility(R.id.score_stats,s.stats?View.VISIBLE:View.GONE);
   v.setViewVisibility(R.id.score_perforation,hasTicket?View.VISIBLE:View.GONE);v.setTextViewText(R.id.score_ticket,hasTicket?s.ticketLine:!s.detail.isEmpty()?s.detail:"Observație fără simulare");v.setTextColor(R.id.score_ticket,finalWin?0xff80dfc3:finalLoss?0xfff18a95:hasTicket?0xffddf8e9:0xffb6c8d8);
   PendingIntent open;
   if(external){
     Intent i=new Intent(c,ExternalExtremeActivity.class).setData(android.net.Uri.parse("sbradar://external/"+s.id+"/"+s.externalOperator)).putExtra("external_match_id",s.id).putExtra("operator_id",s.externalOperator).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
     open=PendingIntent.getActivity(c,0x5E000000|(s.id.hashCode()&0x00ffffff),i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
   }else open=RadarSurface.open(c,s.section,s.id);
   v.setOnClickPendingIntent(R.id.score_card,open);if(!s.contextEventId.isEmpty())v.setOnClickPendingIntent(R.id.score_context,RadarSurface.open(c,"dna",s.contextEventId));return v;
 }
 private static void render(Context c,AppWidgetManager m,int id){
   List<SmartRadar.State> states=SmartRadar.widgetStates(c);int count=capacity(m,id),pages=Math.max(1,(states.size()+count-1)/count);
   int height=m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,150);
   boolean compact=height<235||count>1;
   int page=Math.max(0,Math.min(pages-1,prefs(c).getInt("page"+id,0)));prefs(c).edit().putInt("page"+id,page).apply();
   int start=page*count,end=Math.min(start+count,states.size());
   RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.sports_match_widget);v.removeAllViews(R.id.widget_cards);
   for(int i=start;i<end;i++)v.addView(R.id.widget_cards,card(c,states.get(i),compact));
   v.setTextViewText(R.id.widget_page_label,states.size()>1?(start+1)+(end>start+1?"–"+end:"")+" / "+states.size()+" meciuri":"SB Radar");
   v.setViewVisibility(R.id.widget_pages,pages>1?View.VISIBLE:View.GONE);
   v.setOnClickPendingIntent(R.id.widget_prev,arrow(c,id,-1));v.setOnClickPendingIntent(R.id.widget_next,arrow(c,id,1));m.updateAppWidget(id,v);
 }
}