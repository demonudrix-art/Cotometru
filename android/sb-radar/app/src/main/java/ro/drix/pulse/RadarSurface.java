package ro.drix.pulse;
import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import org.json.*;
import java.time.Instant;
import java.util.Locale;

final class RadarSurface{
 static final String PREF="sb_radar_surface_v1",CHANNEL="sb_radar_live_v2";
 static final int ID=82418;
 private static long lastAttempt=0L;
 private static String lastPublished="";
 static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
 static boolean enabled(Context c){
   SharedPreferences p=prefs(c);
   return p.getBoolean("enabled",false)&&p.getLong("sessionUntil",0)>System.currentTimeMillis();
 }
 static boolean transparent(Context c){return prefs(c).getBoolean("transparent",true);}
 static void setTransparent(Context c,boolean v){prefs(c).edit().putBoolean("transparent",v).apply();SportsMatchWidget.refresh(c);}
 static String diagnostic(Context c){
   if(Build.VERSION.SDK_INT<36)return "Android 16+ necesar";
   NotificationManager n=c.getSystemService(NotificationManager.class);
   if(n==null||!n.areNotificationsEnabled())return "Notificări dezactivate";
   try{
     if(!Boolean.TRUE.equals(NotificationManager.class.getMethod("canPostPromotedNotifications").invoke(n)))return "Live Updates nepermise în setări";
     for(android.service.notification.StatusBarNotification s:n.getActiveNotifications()){
       if(s.getId()!=ID)continue;
       Notification no=s.getNotification();
       int flag=Notification.class.getField("FLAG_PROMOTED_ONGOING").getInt(null);
       if((no.flags&flag)!=0)return "Promovată de Android";
       if(!Boolean.TRUE.equals(Notification.class.getMethod("hasPromotableCharacteristics").invoke(no)))return "Notificare neeligibilă";
       return "Eligibilă · decizia Samsung";
     }
     return enabled(c)?"Sesiune activă · așteaptă date":"Pornește sesiunea Radar Live";
   }catch(Exception e){return "Diagnostic API indisponibil";}
 }
 static void openSettings(Context c){
   try{
     String action=(String)android.provider.Settings.class.getField("ACTION_MANAGE_APP_PROMOTED_NOTIFICATIONS").get(null);
     Intent i=new Intent(action).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,c.getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
     c.startActivity(i);
   }catch(Exception e){
     try{c.startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,c.getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(Exception ignored){}
   }
 }
 static synchronized void setEnabled(Context c,boolean v){
   prefs(c).edit().putBoolean("enabled",v).putLong("sessionUntil",v?System.currentTimeMillis()+7200000L:0L).apply();
   NotificationManager n=c.getSystemService(NotificationManager.class);
   if(n!=null){n.cancel(SportsLive.ID);if(!v)n.cancel(ID);}
   if(v)lastAttempt=0L;
   SportsMatchWidget.refresh(c);
 }
 static boolean hasWidget(Context c){
   AppWidgetManager m=AppWidgetManager.getInstance(c);
   return m!=null&&m.getAppWidgetIds(new ComponentName(c,SportsMatchWidget.class)).length>0;
 }
 static long time(String v){try{return Instant.parse(v).toEpochMilli();}catch(Exception e){return 0L;}}
 static synchronized JSONArray acceptLive(Context c,JSONArray rows){
   rows=SmartRadar.acceptRows(c,rows);
   int live=0,waiting=0;long now=System.currentTimeMillis();
   for(int i=0;i<rows.length();i++){
     JSONObject r=rows.optJSONObject(i);if(!SmartRadar.isExtreme(r))continue;
     long ko=time(r.optString("kickoff_utc")),t=time(r.optString("live_utc"));String period=r.optString("period"),status=r.optString("event_status");
     if(ko<=0||java.util.Arrays.asList("FINISHED","MARKET_SETTLED","CANCELLED","CANCELED","POSTPONED","ABANDONED").contains(status))continue;
     if(ko>now)waiting++;
     else if(t>=ko&&now>=t&&now-t<120000L&&java.util.Arrays.asList("R1","R2","HT","1H","2H").contains(period))live++;
   }
   prefs(c).edit().putInt("live",live).putInt("waiting",waiting).putLong("liveAt",now).apply();
   SportsMatchWidget.refresh(c);publish(c);return rows;
 }
 static void poll(Context c){
   if(!enabled(c)&&prefs(c).getBoolean("enabled",false))setEnabled(c,false);
   if(!enabled(c)&&!hasWidget(c))return;
   long now=System.currentTimeMillis();
   synchronized(RadarSurface.class){if(now-lastAttempt<120000L)return;lastAttempt=now;}
   String token=MainActivity.token(c);
   if(token.isEmpty())return;
   try{
     JSONObject d=new JSONObject(MainActivity.readHttp(MainActivity.BASE+"/api/mobile/cutremur-ranking?hours=6",token,null));
     JSONArray rows=d.optJSONArray("rows");
     long serverTime=time(d.optString("now"));
     if(!d.optBoolean("ok")||rows==null||serverTime<=0||Math.abs(now-serverTime)>300000L)throw new IllegalStateException("Data unavailable");
     JSONArray clean=new JSONArray();
     for(int i=0;i<Math.min(3,rows.length());i++){
       JSONObject r=rows.optJSONObject(i);if(r==null)continue;
       String id=r.optString("sb_event_id");double progress=r.optDouble("progress",Double.NaN);
       if(!id.matches("[0-9]{1,16}")||!Double.isFinite(progress)||r.optString("fixture").isEmpty())continue;
       double a=r.optDouble("o1"),x=r.optDouble("ox"),b=r.optDouble("o2"),ca=r.optDouble("current1"),cx=r.optDouble("currentx"),cb=r.optDouble("current2");
       boolean valid=Double.isFinite(a)&&Double.isFinite(x)&&Double.isFinite(b)&&Double.isFinite(ca)&&Double.isFinite(cx)&&Double.isFinite(cb)&&Math.min(a,Math.min(x,b))>1&&Math.min(ca,Math.min(cx,cb))>1&&a!=b;
       long confirmed=time(r.optString("observed_utc")),ko=time(r.optString("kickoff_utc"));
       boolean confirmedNow=confirmed>0&&now-confirmed>=-10000&&now-confirmed<180000&&ko>now;
       JSONObject item=new JSONObject().put("id",id).put("fixture",r.optString("fixture")).put("progress",progress)
         .put("news",r.optInt("news_count",0)).put("quoteTime",r.optString("current_utc")).put("kickoff",r.optString("kickoff_utc"));
       double amplitude=r.optDouble("inversion_amplitude_pp",Double.NaN);if(Double.isFinite(amplitude))item.put("amplitude",amplitude);
       if(valid&&confirmedNow){item.put("aOdds",ca).put("xOdds",cx).put("bOdds",cb).put("confirmedUtc",r.optString("observed_utc"));item.put("aDelta",100*(ca/a-1)).put("bDelta",100*(cb/b-1));double drop=100*(1-(a>b?ca/a:cb/b)),rise=100*((a>b?cb/b:ca/a)-1);boolean reversal=a>b?ca<cb:cb<ca;item.put("extreme",Math.max(0,Math.min(100,Math.min(drop*2,rise)))).put("drop",drop).put("rise",rise).put("reversal",reversal);}
       clean.put(item);
     }
     JSONObject feeds=d.optJSONObject("feeds");JSONObject sb=feeds==null?null:feeds.optJSONObject("SUPERBET");
     String feed=sb==null?"Necunoscut":sb.optString("status","Necunoscut");
     String sse=sb==null?"Necunoscut":sb.optString("sse_status","Necunoscut");
     prefs(c).edit().putString("rows",clean.toString()).putLong("rankAt",serverTime).putString("rest",feed).putString("sse",sse)
       .putBoolean("error",false).apply();
     SportsMatchWidget.refresh(c);publish(c);
   }catch(Exception e){
     prefs(c).edit().putBoolean("error",true).apply();SportsMatchWidget.refresh(c);
     publish(c);
   }
 }
 static JSONArray rows(Context c){try{return new JSONArray(prefs(c).getString("rows","[]"));}catch(Exception e){return new JSONArray();}}
 static String percent(JSONObject r){double n=r.optDouble("extreme",Double.NaN);return Double.isFinite(n)?String.format(Locale.forLanguageTag("ro-RO"),"%.1f%%",n):"—";}
 static boolean fresh(Context c){long t=prefs(c).getLong("rankAt",0),age=System.currentTimeMillis()-t;return t>0&&age>=-10000&&age<240000L&&!prefs(c).getBoolean("error",false);}
 static String pulse(Context c){
   SharedPreferences p=prefs(c);
   return "SSE "+p.getString("sse","—")+" · REST "+p.getString("rest","—");
 }
 static String live(Context c){
   SharedPreferences p=prefs(c);long t=p.getLong("liveAt",0);
   if(t<=0||System.currentTimeMillis()-t>180000L)return "Monitor live · date neconfirmate";
   return "Meciuri urmărite: "+p.getInt("live",0)+" live · "+p.getInt("waiting",0)+" programate";
 }
 static synchronized void publish(Context c){
   if(!enabled(c))return;
   NotificationManager n=c.getSystemService(NotificationManager.class);
   if(n==null||!n.areNotificationsEnabled())return;
   if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
   NotificationChannel ch=new NotificationChannel(CHANNEL,"Radar Live · Smart",NotificationManager.IMPORTANCE_DEFAULT);
   ch.setDescription("Sesiune de monitorizare activată manual");ch.setSound(null,null);ch.enableVibration(false);ch.setShowBadge(false);n.createNotificationChannel(ch);
   SmartRadar.State state=SmartRadar.current(c);
   String first=state.summary();
   StringBuilder body=new StringBuilder(first).append("\n").append(state.detail);
   if(state.stats)body.append("\nȘuturi ").append(state.shots).append(" · Pe poartă ").append(state.onTarget).append(" · Cornere ").append(state.corners);
   long t=state.observed>0?state.observed:System.currentTimeMillis();
   Intent stop=new Intent(c,SportsLiveStopReceiver.class);
   PendingIntent cancel=PendingIntent.getBroadcast(c,ID,stop,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
   Notification.Builder b=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.sbr_status_goalwatch)
     .setContentTitle(state.title).setContentText(first).setStyle(new Notification.BigTextStyle().bigText(body.toString()))
     .setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_STATUS)
     .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open(c,state.section,state.id))
     .setWhen(t).setShowWhen(true).setTimeoutAfter(Math.max(1000L,Math.min(240000L,prefs(c).getLong("sessionUntil",0)-System.currentTimeMillis())))
     .setDeleteIntent(cancel)
     .addAction(R.drawable.sbr_status_idle,"Oprește",cancel);
   if(Build.VERSION.SDK_INT>=36){
     try{Notification.Builder.class.getMethod("setRequestPromotedOngoing",boolean.class).invoke(b,true);}catch(ReflectiveOperationException ignored){}
     try{Notification.Builder.class.getMethod("setShortCriticalText",String.class).invoke(b,state.critical());}catch(ReflectiveOperationException ignored){}
   }
   if(state.bar)b.setProgress(100,state.progress,false);
   try{n.notify(ID,b.build());}catch(SecurityException ignored){}
 }
 static PendingIntent open(Context c,String section,String event){
   String url=MainActivity.BASE+"/app?tab=cutremur&section="+section;
   if("dna".equals(section))url=MainActivity.BASE+"/app?tab=cutremur&section=dna"+(event.matches("[0-9]{1,16}")?"&dna_event_id="+event:"");
   else if(event.matches("[0-9]{1,16}"))url=MainActivity.BASE+"/app?tab=cutremur&cutremur=1&event_id="+event;
   Intent i=new Intent(c,MainActivity.class).setAction(Intent.ACTION_VIEW).setData(Uri.parse(url)).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
   return PendingIntent.getActivity(c,(section+event).hashCode(),i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 }
}