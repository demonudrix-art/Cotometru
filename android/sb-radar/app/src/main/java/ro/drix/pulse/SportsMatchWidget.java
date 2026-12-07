package ro.drix.pulse;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import java.time.*;
import java.time.format.DateTimeFormatter;
public class SportsMatchWidget extends AppWidgetProvider{
  @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){refresh(c);}
  static void refresh(Context c){
    AppWidgetManager manager=AppWidgetManager.getInstance(c);
    if(manager==null)return;
    int[] ids=manager.getAppWidgetIds(new ComponentName(c,SportsMatchWidget.class));if(ids.length==0)return;
    SharedPreferences p=SportsLive.prefs(c);String event=p.getString("event",""),state=p.getString("state","");
    long t=p.getLong("observed",0);long age=System.currentTimeMillis()-t;
    String when=t>0?DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.ofEpochMilli(t)):"—";
    RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.sports_match_widget);
    v.setTextViewText(R.id.sports_widget_fixture,event.isEmpty()?"Alege un meci în SB Radar":p.getString("fixture","").replace("·"," — "));
    v.setTextViewText(R.id.sports_widget_score,event.isEmpty()?"—":p.getString("score","—"));
    v.setTextViewText(R.id.sports_widget_state,event.isEmpty()?"Deschide aplicația":("FINAL".equals(state)?"FINAL · "+when:"Ultima captură · "+when+((age>=180000||t==0)?" · neactualizată":"")));
    v.setOnClickPendingIntent(R.id.sports_widget_root,SportsLive.open(c,event));
    manager.updateAppWidget(ids,v);
  }
}