package ro.drix.pulse;
import android.appwidget.*;
import android.content.*;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
public class SportsMatchWidget extends AppWidgetProvider{
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){refresh(c);}
 @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){render(c,m,id);}
 static void refresh(Context c){
   AppWidgetManager m=AppWidgetManager.getInstance(c);if(m==null)return;
   for(int id:m.getAppWidgetIds(new ComponentName(c,SportsMatchWidget.class)))render(c,m,id);
 }
 private static void render(Context c,AppWidgetManager m,int id){
   SmartRadar.State s=SmartRadar.current(c);RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.sports_match_widget);
   v.setInt(R.id.radar_widget_root,"setBackgroundResource",RadarSurface.transparent(c)?android.R.color.transparent:R.drawable.sports_widget_bg);
   int accent="EXTREME".equals(s.mode)?0xffff8f97:"STALE".equals(s.mode)||"SCHEDULED".equals(s.mode)?0xffffcb80:0xff9bebd6;
   v.setTextViewText(R.id.smart_title,s.title);v.setTextColor(R.id.smart_title,accent);
   v.setTextViewText(R.id.smart_stamp,s.stamp);
   v.setTextViewText(R.id.smart_fixture,s.fixture);v.setTextViewText(R.id.smart_value,s.value);v.setTextColor(R.id.smart_value,accent);
   v.setTextViewText(R.id.smart_detail,s.detail);
   boolean idle="IDLE".equals(s.mode);
   org.json.JSONObject top=RadarSurface.rows(c).optJSONObject(0);
   boolean hero=idle&&top!=null&&RadarSurface.fresh(c)&&s.bar;
   v.setViewVisibility(R.id.smart_idle_hero,hero?View.VISIBLE:View.GONE);
   v.setViewVisibility(R.id.smart_value,hero?View.GONE:View.VISIBLE);
   v.setProgressBar(R.id.smart_progress,100,s.progress,false);v.setViewVisibility(R.id.smart_progress,s.bar&&!hero?View.VISIBLE:View.GONE);
   if(hero){
     v.setImageViewBitmap(R.id.smart_ring,WidgetPolish.ring(c,s.value,s.progress));
     long ko=RadarSurface.time(top.optString("kickoff"));
     String when=ko>0?java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(java.time.ZoneId.of("Europe/Bucharest")).format(java.time.Instant.ofEpochMilli(ko)):"—";
     v.setTextViewText(R.id.smart_kickoff,ko>System.currentTimeMillis()?"Start "+when+" · "+SmartRadar.eta(ko):"Start "+when);
     v.setTextViewText(R.id.smart_prices,WidgetPolish.prices(top));
     android.graphics.Bitmap mini=WidgetPolish.spark(c,top);
     v.setViewVisibility(R.id.smart_spark,mini!=null?View.VISIBLE:View.GONE);
     v.setViewVisibility(R.id.smart_spark_label,mini!=null?View.VISIBLE:View.GONE);
     if(mini!=null)v.setImageViewBitmap(R.id.smart_spark,mini);
   }
   String sse=RadarSurface.prefs(c).getString("sse","—"),rest=RadarSurface.prefs(c).getString("rest","—");
   boolean fresh=RadarSurface.fresh(c);
   v.setTextColor(R.id.smart_sse,fresh&&"CONNECTED".equals(sse)?0xff9bebd6:0xffffcb80);
   v.setTextColor(R.id.smart_rest,fresh&&"OK".equals(rest)?0xff9bebd6:0xffffcb80);
   v.setTextViewText(R.id.smart_sse,"SSE ●");v.setTextViewText(R.id.smart_rest,"REST ●");
   if(hero)v.setTextViewText(R.id.smart_detail,"Indicator de mișcare · fereastra 6h");
   v.setViewVisibility(R.id.smart_stats,s.stats?View.VISIBLE:View.GONE);
   v.setTextViewText(R.id.smart_shots,s.shots);v.setTextViewText(R.id.smart_ontarget,s.onTarget);v.setTextViewText(R.id.smart_corners,s.corners);
   v.setOnClickPendingIntent(R.id.smart_header,RadarSurface.open(c,"top3",""));
   v.setOnClickPendingIntent(R.id.smart_match,RadarSurface.open(c,s.section,s.id));
   v.setOnClickPendingIntent(R.id.smart_radar,RadarSurface.open(c,"radar",""));
   v.setOnClickPendingIntent(R.id.smart_news,RadarSurface.open(c,"breaking",""));
   m.updateAppWidget(id,v);
 }
}