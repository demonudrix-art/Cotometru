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
   v.setInt(R.id.radar_widget_root,"setBackgroundResource",RadarSurface.transparent(c)?R.drawable.widget_ticket_glass:R.drawable.widget_ticket_solid);
   int accent="dna".equals(s.section)?0xff83d7ff:"EXTREME".equals(s.mode)?0xffff8f97:"STALE".equals(s.mode)||"SCHEDULED".equals(s.mode)?0xffffcb80:0xff9bebd6;
   v.setTextViewText(R.id.smart_title,s.title);v.setTextColor(R.id.smart_title,accent);
   v.setTextViewText(R.id.smart_stamp,s.stamp);
   v.setTextViewText(R.id.smart_fixture,s.fixture);v.setTextViewText(R.id.smart_value,s.value);v.setTextColor(R.id.smart_value,accent);
   v.setTextViewText(R.id.smart_detail,s.ticketLine.isEmpty()?s.detail.replaceFirst(" · \\+[0-9]+ meciuri$",""):s.ticketLine);
   v.setProgressBar(R.id.smart_progress,100,s.progress,false);v.setViewVisibility(R.id.smart_progress,s.bar?View.VISIBLE:View.GONE);
   v.setViewVisibility(R.id.smart_stats,s.stats?View.VISIBLE:View.GONE);
   v.setTextViewText(R.id.smart_shots,s.shots);v.setTextViewText(R.id.smart_ontarget,s.onTarget);v.setTextViewText(R.id.smart_corners,s.corners);
   v.setOnClickPendingIntent(R.id.smart_header,RadarSurface.open(c,s.section,""));
   v.setOnClickPendingIntent(R.id.smart_match,RadarSurface.open(c,s.section,s.id));
   v.setOnClickPendingIntent(R.id.smart_ticket_action,RadarSurface.open(c,s.section,s.id));
   m.updateAppWidget(id,v);
 }
}