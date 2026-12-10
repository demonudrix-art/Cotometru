package ro.drix.pulse;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.Map;
import java.util.Locale;

public class RadarFirebaseMessagingService extends FirebaseMessagingService {
  private void ackCutremur(String event){
    new Thread(()->{
      try{
        String auth=MainActivity.token(getApplicationContext());
        if(auth.isEmpty())return;
        org.json.JSONObject j=new org.json.JSONObject();
        j.put("event_id",Long.parseLong(event));j.put("stage","CUTREMUR_PREMATCH_INFO");
        MainActivity.readHttp(MainActivity.BASE+"/api/mobile/ack",auth,j.toString());
      }catch(Exception e){android.util.Log.w("SB_Radar_FCM","CUTREMUR receipt pending",e);}
    },"SB-Cutremur-receipt").start();
  }
  @Override public void onNewToken(String token){
    super.onNewToken(token);
    FirebaseBootstrap.registerToken(getApplicationContext(),token);
  }
  @Override public void onMessageReceived(RemoteMessage message){
    super.onMessageReceived(message);
    Map<String,String> d=message.getData();
    getSharedPreferences(MainActivity.PREF_NAME,MODE_PRIVATE).edit()
      .putLong("fcm_last_received_ms",System.currentTimeMillis())
      .putString("fcm_last_signal",d.getOrDefault("signal_label",""))
      .putString("fcm_last_priority",message.getPriority()==RemoteMessage.PRIORITY_HIGH?"HIGH":"NORMAL")
      .apply();
    if("PULS_V5_INFO".equals(d.get("stage"))){
      try{
        String event=d.getOrDefault("event_id",""),ko=d.getOrDefault("kickoff_utc",""),body=d.getOrDefault("body","");
        if(!"PULS_V5".equals(d.get("source"))||!"true".equals(d.get("paper_only"))||!"true".equals(d.get("no_auto_bet"))||!event.matches("[0-9]{1,16}")||body.isBlank())return;
        long age=System.currentTimeMillis()-java.time.Instant.parse(d.getOrDefault("triggered_utc","")).toEpochMilli();
        if(age< -30000||age>600000||java.time.Instant.parse(ko).toEpochMilli()<=System.currentTimeMillis())return;
        android.app.NotificationManager nm=getSystemService(android.app.NotificationManager.class);
        if(nm==null||!nm.areNotificationsEnabled()||(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED))return;
        String channel="sb_puls_v5_research_v1";
        android.app.NotificationChannel c=new android.app.NotificationChannel(channel,"PULS V5 · Cercetare",android.app.NotificationManager.IMPORTANCE_HIGH);
        c.enableVibration(true);c.setSound(null,null);c.setVibrationPattern(new long[]{0,160,100,160});nm.createNotificationChannel(c);
        if(nm.getNotificationChannel(channel)==null||nm.getNotificationChannel(channel).getImportance()==android.app.NotificationManager.IMPORTANCE_NONE)return;
        android.content.SharedPreferences prefs=getSharedPreferences(MainActivity.PREF_NAME,MODE_PRIVATE);
        String key="puls_v5_seen_"+event+"_"+ko;
        if(prefs.getBoolean(key,false))return;
        int nid=0x5E000000|((event+ko).hashCode()&0x00ffffff);
        android.content.Intent i=new android.content.Intent(this,MainActivity.class).setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP|android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("stage","PULS_V5_INFO").putExtra("tab","puls");
        android.app.PendingIntent pi=android.app.PendingIntent.getActivity(this,nid,i,android.app.PendingIntent.FLAG_UPDATE_CURRENT|android.app.PendingIntent.FLAG_IMMUTABLE);
        body=body.substring(0,Math.min(body.length(),420));
        android.app.Notification n=new android.app.Notification.Builder(this,channel).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("PULS V5 · Experimental").setContentText(body).setStyle(new android.app.Notification.BigTextStyle().bigText(body)).setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(true).setColor(0xffa78bfa).build();
        nm.notify(nid,n);prefs.edit().putBoolean(key,true).apply();
      }catch(Exception e){android.util.Log.w("SB_Radar_FCM","PULS V5 notification",e);}
      return;
    }
    if("MARKET_DNA_INFO".equals(d.get("stage"))){
      try{
        String event=d.getOrDefault("event_id",""),ko=d.getOrDefault("kickoff_utc",""),body=d.getOrDefault("body","");
        if(!"MARKET_DNA".equals(d.get("source"))||!"true".equals(d.get("paper_only"))||!"true".equals(d.get("no_auto_bet"))||!event.matches("[0-9]{1,16}")||body.isEmpty())return;
        String phase=d.getOrDefault("delivery_phase","");
        if(!phase.isEmpty()&&!"OBSERVATION".equals(phase)&&!"RECORD_CONFIRMED".equals(phase))return;
        boolean record="RECORD_CONFIRMED".equals(phase);
        long age=System.currentTimeMillis()-java.time.Instant.parse(d.getOrDefault("triggered_utc","")).toEpochMilli();
        if(age< -30000||age>600000||(!record&&java.time.Instant.parse(ko).toEpochMilli()<=System.currentTimeMillis()))return;
        android.app.NotificationManager nm=getSystemService(android.app.NotificationManager.class);
        if(nm==null||!nm.areNotificationsEnabled()||(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED))return;
        String channel="sb_market_dna_alerts_v1";
        android.app.NotificationChannel c=new android.app.NotificationChannel(channel,"Market DNA · Anomalii",android.app.NotificationManager.IMPORTANCE_HIGH);
        c.enableVibration(true);c.setSound(null,null);c.setVibrationPattern(new long[]{0,220,110,220});nm.createNotificationChannel(c);
        if(nm.getNotificationChannel(channel)==null||nm.getNotificationChannel(channel).getImportance()==android.app.NotificationManager.IMPORTANCE_NONE)return;
        android.content.SharedPreferences prefs=getSharedPreferences(MainActivity.PREF_NAME,MODE_PRIVATE);
        String key="market_dna_seen_"+event+"_"+ko+(phase.isEmpty()?"":"_"+phase);
        if(!prefs.getBoolean(key,false)){
          int nid=0x5D000000|((event+ko+phase).hashCode()&0x00ffffff);
          android.content.Intent i=new android.content.Intent(this,MainActivity.class).setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP|android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("stage","MARKET_DNA_INFO").putExtra("tab","market-dna").putExtra("event_id",event);
          android.app.PendingIntent pi=android.app.PendingIntent.getActivity(this,nid,i,android.app.PendingIntent.FLAG_UPDATE_CURRENT|android.app.PendingIntent.FLAG_IMMUTABLE);
          android.app.Notification n=new android.app.Notification.Builder(this,channel).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(record?"MARKET DNA · Înregistrare virtuală":"MARKET DNA · Anomalie").setContentText(body).setStyle(new android.app.Notification.BigTextStyle().bigText(body)).setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(true).setColor(0xff83d7ff).build();
          nm.notify(nid,n);prefs.edit().putBoolean(key,true).apply();
          SmartRadar.received(this,d,body);
        }
        new Thread(()->{try{String token=MainActivity.token(this);if(token.isEmpty())return;org.json.JSONObject j=new org.json.JSONObject().put("event_id",Long.parseLong(event)).put("kickoff_utc",ko);if(!phase.isEmpty())j.put("phase",phase);MainActivity.readHttp(MainActivity.BASE+"/api/mobile/market-dna-ack",token,j.toString());}catch(Exception ignored){}},"DNA-receipt").start();
      }catch(Exception e){android.util.Log.w("SB_Radar_FCM","Market DNA notification",e);}
      return;
    }
    // Informational confirmation only. Background tray uses FCM's notification payload.
    if("CUTREMUR_CAUSE_CONFIRMED".equals(d.get("stage"))){
      try{
        String event=d.getOrDefault("event_id",""),body=d.getOrDefault("body","");
        if(!"true".equals(d.get("cause_confirmed"))||!"OPERATOR_EXPLICIT".equals(d.get("proof_kind"))||
          !event.matches("[0-9]{1,16}")||body.trim().isEmpty())return;
        java.time.Instant verified=java.time.Instant.parse(d.getOrDefault("verified_utc",""));
        long age=System.currentTimeMillis()-verified.toEpochMilli();
        if(age< -30000||age>900000)return;
        int local=java.time.ZonedDateTime.now(java.time.ZoneId.of("Europe/Bucharest")).getHour();
        if(local>=22||local<5)return;
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
        android.app.NotificationManager nm=getSystemService(android.app.NotificationManager.class);
        if(nm==null||!nm.areNotificationsEnabled())return;
        String channel="sb_radar_vibration_night_v2315";
        android.app.NotificationChannel current=nm.getNotificationChannel(channel);
        if(current==null){current=new android.app.NotificationChannel(channel,"Cutremur Extrem",android.app.NotificationManager.IMPORTANCE_HIGH);current.enableVibration(true);current.setSound(null,null);nm.createNotificationChannel(current);}
        if(current.getImportance()==android.app.NotificationManager.IMPORTANCE_NONE)return;
        android.content.SharedPreferences prefs=getSharedPreferences(MainActivity.PREF_NAME,MODE_PRIVATE);
        String key="ct_confirmed_cause_seen_v1_"+event;if(prefs.getBoolean(key,false))return;
        int nid=0x5C000000|(event.hashCode()&0x00ffffff);
        android.content.Intent i=new android.content.Intent(this,MainActivity.class).setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP|android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra("stage","CUTREMUR_CAUSE_CONFIRMED");i.putExtra("tab","cutremur");i.putExtra("event_id",event);
        android.app.PendingIntent pi=android.app.PendingIntent.getActivity(this,nid,i,android.app.PendingIntent.FLAG_UPDATE_CURRENT|android.app.PendingIntent.FLAG_IMMUTABLE);
        body=body.substring(0,Math.min(body.length(),420));
        android.app.Notification notice=new android.app.Notification.Builder(this,channel).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Motiv confirmat").setContentText(body).setStyle(new android.app.Notification.BigTextStyle().bigText(body)).setContentIntent(pi).setAutoCancel(true).build();
        nm.notify(nid,notice);prefs.edit().putBoolean(key,true).apply();
      }catch(Exception e){android.util.Log.w("SB_Radar_FCM","Cutremur confirmed cause notification",e);}
      return;
    }
    if(OrionTicketNotifier.STAGE.equals(d.get("stage"))){
      // Never use FCM's automatic system-tray notification; only a validated data message.
      if(message.getNotification()==null)OrionTicketNotifier.post(this,d);
      return;
    }
    // Paper-only result: never acknowledges a real bet or starts any transaction.
    if("PAPER_WIN".equals(d.get("stage"))||"PAPER_LOSS".equals(d.get("stage"))){
      final boolean won="PAPER_WIN".equals(d.get("stage"));
      try{
        if(!"true".equals(d.get("paper_only")))return;
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
        String filter=d.getOrDefault("filter_id",""),event=d.getOrDefault("event_id","");
        if(!filter.matches("[A-Z0-9_]{1,48}")||!event.matches("[0-9]{1,16}"))return;
        String key=(won?"paper_win_seen_v1_":"paper_loss_seen_v1_")+filter+"_"+event;
        android.content.SharedPreferences prefs=getSharedPreferences(MainActivity.PREF_NAME,MODE_PRIVATE);
        if(prefs.getBoolean(key,false))return;
        android.app.NotificationManager nm=getSystemService(android.app.NotificationManager.class);
        if(nm==null||!nm.areNotificationsEnabled())return;
        String channel=won?"sb_radar_paper_win_vibration_v1":"sb_radar_paper_loss_vibration_v1";
        android.app.NotificationChannel c=new android.app.NotificationChannel(channel,won?"SB Radar · WIN simulat":"SB Radar · LOSS simulat",android.app.NotificationManager.IMPORTANCE_HIGH);
        c.enableVibration(true);c.setVibrationPattern(new long[]{0,300,150,300,150,500});c.setSound(null,null);nm.createNotificationChannel(c);
        android.app.NotificationChannel actual=nm.getNotificationChannel(channel);
        if(actual==null||actual.getImportance()==android.app.NotificationManager.IMPORTANCE_NONE)return;
        int nid=(won?0x56000000:0x57000000)|((filter+"_"+event).hashCode()&0x00ffffff);
        String body=d.getOrDefault("body","Rezultat simulat verificat.");
        String kind=won?WinterNotice.SANTA:WinterNotice.GRINCH;
        String title=WinterNotice.title(kind,won?"WIN SIMULAT":"LOSS SIMULAT");
        android.app.Notification note=WinterNotice.decorate(new android.app.Notification.Builder(this,channel),kind)
          .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title)
          .setContentText(body).setStyle(new android.app.Notification.BigTextStyle().bigText(body))
          .setContentIntent(WinterNotice.open(this,nid,"/app?tab=slip",title,body,kind,AlertService.open(this,nid,"/app?tab=slip"))).setAutoCancel(true)
          .setOnlyAlertOnce(true).setColor(won?0xff5acda9:0xff94ad7d).setVisibility(android.app.Notification.VISIBILITY_PUBLIC).build();
        nm.notify(nid,note);try{SmartRadar.received(this,d,body);}catch(Exception ignored){}prefs.edit().putBoolean(key,true).apply();
      }catch(Exception e){android.util.Log.w("SB_Radar_FCM","Paper WIN notification",e);}
      return;
    }
    if("CUTREMUR_MATCH_START".equals(d.get("stage"))){
      try{
        if(!"true".equals(d.get("paper_only")))return;
        String event=d.getOrDefault("event_id","");
        if(!event.matches("[0-9]{1,16}"))return;
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
        android.app.NotificationManager nm=getSystemService(android.app.NotificationManager.class);
        if(nm==null||!nm.areNotificationsEnabled())return;
        String channel="sb_cutremur_match_start_v1";
        android.app.NotificationChannel c=new android.app.NotificationChannel(channel,"CUTREMUR · Start meci",android.app.NotificationManager.IMPORTANCE_HIGH);
        c.enableVibration(true);c.setSound(null,null);c.setVibrationPattern(new long[]{0,250,150,250});nm.createNotificationChannel(c);
        android.app.NotificationChannel effective=nm.getNotificationChannel(channel);
        if(effective==null||effective.getImportance()==android.app.NotificationManager.IMPORTANCE_NONE)return;
        android.content.SharedPreferences prefs=getSharedPreferences(MainActivity.PREF_NAME,MODE_PRIVATE);
        String key="ct_start_seen_v1_"+event;
        if(prefs.getBoolean(key,false))return;
        int nid=0x54000000|(event.hashCode()&0x00ffffff);
        String body=d.getOrDefault("body","Meciul urmărit este LIVE.");
        android.app.Notification note=new android.app.Notification.Builder(this,channel)
          .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("CUTREMUR · Meci LIVE")
          .setContentText(body).setStyle(new android.app.Notification.BigTextStyle().bigText(body))
          .setContentIntent(AlertService.open(this,nid,"/app?tab=cutremur&cutremur=1&event_id="+event))
          .setAutoCancel(true).setOnlyAlertOnce(true).setColor(0xffe6b95e).build();
        nm.notify(nid,note);try{SmartRadar.received(this,d,body);}catch(Exception ignored){}prefs.edit().putBoolean(key,true).apply();
      }catch(Exception e){android.util.Log.w("SB_Radar_FCM","CUTREMUR start notification",e);}
      return;
    }
    if("CUTREMUR_PREMATCH_INFO".equals(d.get("stage"))){
      try{
        String event=d.getOrDefault("event_id","");
        if(!event.matches("[0-9]{1,16}"))return;
        android.app.NotificationManager nm=getSystemService(android.app.NotificationManager.class);
        if(nm==null||!nm.areNotificationsEnabled())return;
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
        String channel="sb_radar_vibration_night_v2315";
        if(nm.getNotificationChannel(channel)==null){
          android.app.NotificationChannel c=new android.app.NotificationChannel(channel,"SB Radar · Vibrație",android.app.NotificationManager.IMPORTANCE_HIGH);
          c.enableVibration(true);c.setVibrationPattern(new long[]{0,320,180,320,180,320});c.setSound(null,null);nm.createNotificationChannel(c);
        }
        android.app.NotificationChannel effective=nm.getNotificationChannel(channel);
        if(effective==null||effective.getImportance()==android.app.NotificationManager.IMPORTANCE_NONE)return;
        android.content.SharedPreferences prefs=getSharedPreferences(MainActivity.PREF_NAME,MODE_PRIVATE);
        String dedup="cutremur_notified_v1_"+event;
        if(prefs.getBoolean(dedup,false)){ackCutremur(event);return;}
        android.content.Intent i=new android.content.Intent(this,MainActivity.class).setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP|android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra("stage","CUTREMUR_PREMATCH_INFO");i.putExtra("tab","cutremur");i.putExtra("event_id",event);
        int nid=0x53000000|(event.hashCode()&0x00ffffff);
        android.app.PendingIntent pi=android.app.PendingIntent.getActivity(this,nid,i,android.app.PendingIntent.FLAG_UPDATE_CURRENT|android.app.PendingIntent.FLAG_IMMUTABLE);
        RemoteMessage.Notification n=message.getNotification();
        String body=d.getOrDefault("body",n!=null&&n.getBody()!=null?n.getBody():"Inversare extremă observată. Deschide fișa pentru detalii.");
        String title=WinterNotice.title(WinterNotice.GIFT,"CUTREMUR EXTREM");
        android.app.Notification note=WinterNotice.decorate(new android.app.Notification.Builder(this,channel),WinterNotice.GIFT).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body).setStyle(new android.app.Notification.BigTextStyle().bigText(body)).setContentIntent(WinterNotice.open(this,nid,"/app?tab=cutremur&cutremur=1&event_id="+event,title,body,WinterNotice.GIFT,pi)).setAutoCancel(true).build();
        nm.notify(nid,note);
        try{SmartRadar.received(this,d,body);}catch(Exception ignored){}
        prefs.edit().putBoolean(dedup,true).apply();
        ackCutremur(event);
      }catch(Exception e){android.util.Log.w("SB_Radar_FCM","CUTREMUR notification",e);}
      return;
    }
    if("CHROME_DIALOG_REQUEST".equals(d.get("stage"))){
      ChromeDialogNotifier.post(this,d.getOrDefault("request_id",""),d.getOrDefault("device_name","Calculator"),d.getOrDefault("body",""),d.getOrDefault("button_label","OK"),"true".equalsIgnoreCase(d.getOrDefault("clickable","false")));
      return;
    }
     if("OVER05_WATCH".equals(d.get("stage"))){
       GoalWatchNotifier.post(this,d);return;
     }
     if("AUTO_TICKET_PLACED".equals(d.get("stage"))){
      try{
        String ticket=d.getOrDefault("ticket_id","");
        double stake=Double.parseDouble(d.getOrDefault("stake_lei","0"));
        AutoTicketNotifier.post(this,ticket,d.getOrDefault("fixture","Meci"),d.getOrDefault("signal_type",""),stake);
      }catch(Exception e){android.util.Log.w("SB_Radar_FCM","Auto ticket receipt invalid",e);}
      return;
    }
    // Independent X57 research alert: never masquerades as BET_NOW, ML, GAP or Golden.
    if("X57_HALF".equals(d.get("stage")) || "X57_CONFIRM".equals(d.get("stage")) || "XCOREA_HT".equals(d.get("stage"))){
      X57CoreaNotifier.post(this,d);
      return;
    }
    // Separate informational and decontated-WIN FCM; never enter BET_NOW pipeline.
    if("X_COVERAGE_INFO".equals(d.get("stage")))return; // Hidden/deactivated by owner.
    if("BET_WON".equals(d.get("stage"))){RadarInfoWinNotifier.post(this,d);return;}
    if(!"BET_NOW".equals(d.get("stage")))return;
    boolean isTest="true".equalsIgnoreCase(d.getOrDefault("test","false"));
    String label=d.getOrDefault("signal_label","").toUpperCase(Locale.ROOT).trim();
    String type=d.getOrDefault("signal_type","").toUpperCase(Locale.ROOT).trim();
    String priority=d.getOrDefault("priority_code","").toUpperCase(Locale.ROOT).trim();
    String model=d.getOrDefault("model_version","").toUpperCase(Locale.ROOT);
    if("AWAY_57".equals(type))return; // retired signal family
          boolean classic="SB_GOLDEN_CLASSIC_00_M57_1PP_V1".equals(model);
    boolean gap="true".equalsIgnoreCase(d.getOrDefault("gap_pattern_match","false"))||
      "SB_RADAR_GAP_40_50_X50_V1".equalsIgnoreCase(d.getOrDefault("gap_model_version",""));
    boolean ml=false; // Do not re-activate ML SELECT/GENERAL via FCM.
    // Only the restored live models; legacy priority labels must not reactivate retired families.
    String category=gap?"GAP NAVY":classic?"GOLDEN TICKET":ml?"ML":
      isTest&&"GOLDEN TICKET".equals(label)?"GOLDEN TICKET":"";
    if(category.isEmpty())return;
    try{
      long event=Long.parseLong(d.getOrDefault("event_id","0"));
      if(event<=0)return;
      String fixture=d.getOrDefault("fixture","Meci");
      int minute=Integer.parseInt(d.getOrDefault("minute","0"));
      String px=d.getOrDefault("px","-");
      String score=d.getOrDefault("home_score","-")+"–"+d.getOrDefault("away_score","-");
      String tier57=d.getOrDefault("gold_category_label","");
      String heading=isTest?"TEST FCM • NU PARIA":gap?"🔵 GAP NAVY • X 50′ • +"+d.getOrDefault("gap50_pp","1.00")+" pp":ml?"🧠 ML SELECT • 2,05–2,09 · 5–7 pp":classic?"🟡 GOLDEN CLASSIC • 57′":"SEMNAL";
      String body=fixture+"\n"+heading+
        (tier57.isEmpty()?"":"\nREPER X57: "+tier57)+
        "\n⏱ MINUTUL "+minute+" • SCOR "+score+
        "\n🎯 PARIU: EGAL (X) • COTĂ "+px+
        "\nDESCHIDE SB RADAR ȘI VERIFICĂ PREȚUL";
      boolean high=message.getPriority()==RemoteMessage.PRIORITY_HIGH;
      AlertService.postFromFcm(this,category,event,fixture,body,
        "/app?tab=live&event_id="+event,high,model+" "+priority+(gap?" GAP_NAVY":""));
      // FCM was historically not acknowledged by the APK; acknowledge only real delivered alerts.
      // Keep the test queue isolated from the user's betting and signal history.
      if(!isTest){
        final long eventId=event;
        new Thread(()->{
          try{
            String auth=MainActivity.token(getApplicationContext());
            if(auth.isEmpty())return;
            org.json.JSONObject ack=new org.json.JSONObject();
            ack.put("event_id",eventId);
            ack.put("stage","BET_NOW");
            MainActivity.readHttp(MainActivity.BASE+"/api/mobile/ack",auth,ack.toString());
          }catch(Exception e){android.util.Log.w("SB_Radar_FCM","Receipt pending",e);}
        },"SB-Radar-FCM-receipt").start();
      }
    }catch(Exception e){
      android.util.Log.w("SB_Radar_FCM","Unable to display urgent alert",e);
    }
  }
}
