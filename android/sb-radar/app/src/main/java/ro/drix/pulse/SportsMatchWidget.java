package ro.drix.pulse;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import java.time.*;
import java.time.format.DateTimeFormatter;
import org.json.*;
public class SportsMatchWidget extends AppWidgetProvider{
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){refresh(c);}
 static void refresh(Context c){
   AppWidgetManager m=AppWidgetManager.getInstance(c);if(m==null)return;
   int[] ids=m.getAppWidgetIds(new ComponentName(c,SportsMatchWidget.class));if(ids.length==0)return;
   RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.sports_match_widget);
   long t=RadarSurface.prefs(c).getLong("rankAt",0);
   String when=t>0?DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.ofEpochMilli(t)):"—";
   v.setTextViewText(R.id.radar_widget_stamp,(RadarSurface.fresh(c)?"Captură ":"Neactualizat · ultima captură ")+when+" · 6h");
   v.setTextViewText(R.id.radar_widget_pulse,RadarSurface.pulse(c));
   v.setTextViewText(R.id.radar_widget_live,RadarSurface.live(c));
   JSONArray a=RadarSurface.rows(c);int[] lines={R.id.radar_widget_r1,R.id.radar_widget_r2,R.id.radar_widget_r3};
   for(int i=0;i<3;i++){JSONObject r=a.optJSONObject(i);v.setTextViewText(lines[i],r==null?(i==0?"— Niciun rezultat disponibil":"—"):(i+1)+". "+r.optString("fixture").replace("·"," — ")+" · "+RadarSurface.percent(r));v.setOnClickPendingIntent(lines[i],RadarSurface.open(c,"top3",r==null?"":r.optString("id")));}
   v.setOnClickPendingIntent(R.id.radar_widget_top,RadarSurface.open(c,"top3",""));
   v.setOnClickPendingIntent(R.id.radar_widget_radar,RadarSurface.open(c,"radar",""));
   v.setOnClickPendingIntent(R.id.radar_widget_news,RadarSurface.open(c,"breaking",""));
   m.updateAppWidget(ids,v);
 }
}