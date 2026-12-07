package ro.drix.pulse;
import android.appwidget.*;
import android.content.*;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import java.time.*;
import java.time.format.DateTimeFormatter;
import org.json.*;
public class SportsMatchWidget extends AppWidgetProvider{
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){refresh(c);}
 @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){render(c,m,id);}
 static void refresh(Context c){
   AppWidgetManager m=AppWidgetManager.getInstance(c);if(m==null)return;
   for(int id:m.getAppWidgetIds(new ComponentName(c,SportsMatchWidget.class)))render(c,m,id);
 }
 private static void render(Context c,AppWidgetManager m,int id){
   Bundle options=m.getAppWidgetOptions(id);
   boolean compact=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,180)<150;
   RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.sports_match_widget);
   v.setInt(R.id.radar_widget_root,"setBackgroundResource",RadarSurface.transparent(c)?android.R.color.transparent:R.drawable.sports_widget_bg);
   long t=RadarSurface.prefs(c).getLong("rankAt",0);
   String when=t>0?DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.ofEpochMilli(t)):"—";
   v.setTextViewText(R.id.radar_widget_stamp,(RadarSurface.fresh(c)?when:"Vechi "+when)+" · 6h");
   String pulse=RadarSurface.pulse(c).replace("CONNECTED","●").replace("OK","●");
   v.setTextViewText(R.id.radar_widget_pulse,pulse);
   v.setTextViewText(R.id.radar_widget_live,RadarSurface.live(c).replace("Meciuri urmărite: ",""));
   v.setViewVisibility(R.id.radar_widget_live,compact?View.GONE:View.VISIBLE);
   JSONArray a=RadarSurface.rows(c);
   int[] line={R.id.radar_widget_r1,R.id.radar_widget_r2,R.id.radar_widget_r3};
   int[] name={R.id.radar_widget_n1,R.id.radar_widget_n2,R.id.radar_widget_n3};
   int[] value={R.id.radar_widget_v1,R.id.radar_widget_v2,R.id.radar_widget_v3};
   int[] bar={R.id.radar_widget_b1,R.id.radar_widget_b2,R.id.radar_widget_b3};
   int[] note={R.id.radar_widget_s1,R.id.radar_widget_s2,R.id.radar_widget_s3};
   for(int i=0;i<3;i++){
     JSONObject r=a.optJSONObject(i);
     v.setTextViewText(name[i],r==null?(i==0?"Niciun rezultat disponibil":"—"):r.optString("fixture").replace("·"," — "));
     v.setTextViewText(value[i],r==null?"—":RadarSurface.percent(r));
     v.setProgressBar(bar[i],100,r==null?0:(int)Math.max(0,Math.min(100,r.optDouble("progress",0))),false);
     int n=r==null?0:r.optInt("news",0);
     v.setTextViewText(note[i],n>0?n+" știri":"");
     v.setViewVisibility(note[i],n>0&&!compact?View.VISIBLE:View.GONE);
     v.setOnClickPendingIntent(line[i],RadarSurface.open(c,"top3",r==null?"":r.optString("id")));
   }
   v.setOnClickPendingIntent(R.id.radar_widget_top,RadarSurface.open(c,"top3",""));
   v.setOnClickPendingIntent(R.id.radar_widget_radar,RadarSurface.open(c,"radar",""));
   v.setOnClickPendingIntent(R.id.radar_widget_news,RadarSurface.open(c,"breaking",""));
   m.updateAppWidget(id,v);
 }
}