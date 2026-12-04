package ro.drix.pulse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.content.SharedPreferences;
import android.widget.Switch;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Native observatory. A failed refresh never becomes a zero-result portfolio. */
final class OrionResearchView extends ScrollView {
  private static final int BG=0xff0d1222, PANEL=0xff171e34, INSET=0xff11172a,
      LINE=0xff333d5d, FG=0xfff0f3ff, MUTED=0xffb3bcda, VIOLET=0xffc7b5ff,
      BLUE=0xffa4c9ff, GREEN=0xff9de4c8, AMBER=0xffffd18a, RED=0xffffb1bd;
  private static final long STALE_MS=26L*60*60*1000;
  private static final int MAX_SECTIONS=20, MAX_ROWS=50;
  private final MainActivity host;
  private final LinearLayout content;
  private int generation;
  private JSONObject lastGood;
  private String lastToken;
  private String state="Se pregătește observatorul.";
  private int stateColor=MUTED;
  private boolean loading, polling, preferenceInFlight;
  private long lastStarted;
  private int failures;
  private String preferenceStatus;
  private String renderedCardPhases="";
  private final Runnable nextPoll=()->refresh(false);

  OrionResearchView(MainActivity host){
    super(host); this.host=host;
    setBackgroundColor(BG);
    setFillViewport(true);
    content=new LinearLayout(host);
    content.setOrientation(LinearLayout.VERTICAL);
    content.setPadding(dp(16),dp(16),dp(16),dp(28));
    addView(content);
    render();
  }

  private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}

  private GradientDrawable surface(int fill,int outline,int radius){
    GradientDrawable d=new GradientDrawable();
    d.setColor(fill); d.setCornerRadius(dp(radius)); d.setStroke(dp(1),outline); return d;
  }

  private TextView line(LinearLayout parent,String value,int size,int tint,boolean bold){
    TextView t=new TextView(host);
    t.setText(value); t.setTextSize(size); t.setTextColor(tint); t.setGravity(Gravity.START);
    if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
    t.setLineSpacing(dp(2),1f); t.setPadding(0,dp(3),0,dp(3)); parent.addView(t);
    return t;
  }

  private TextView heading(LinearLayout parent,String label,int size){
    TextView v=line(parent,label,size,FG,true);
    if(Build.VERSION.SDK_INT>=28)v.setAccessibilityHeading(true);
    return v;
  }

  private LinearLayout panel(){
    LinearLayout box=new LinearLayout(host); box.setOrientation(LinearLayout.VERTICAL);
    box.setBackground(surface(PANEL,LINE,18));
    box.setPadding(dp(14),dp(12),dp(14),dp(12));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);
    content.addView(box,lp);
    return box;
  }

  private void hero(){
    FrameLayout top=new FrameLayout(host);
    GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
        new int[]{0xff21264f,0xff231b3f,0xff111728});
    bg.setCornerRadius(dp(22)); bg.setStroke(dp(1),0xff514271);
    top.setBackground(bg);
    content.addView(top,new LinearLayout.LayoutParams(-1,-2));
    Orbit ornament=new Orbit(host);
    FrameLayout.LayoutParams orbit=new FrameLayout.LayoutParams(dp(136),dp(116),Gravity.END|Gravity.TOP);
    orbit.topMargin=dp(5);orbit.rightMargin=dp(3);
    top.addView(ornament,orbit);
    LinearLayout text=new LinearLayout(host);
    text.setPadding(dp(17),dp(14),dp(17),dp(14));
    text.setOrientation(LinearLayout.VERTICAL);
    top.addView(text,new FrameLayout.LayoutParams(-1,-2));
    line(text,"OBSERVATOR INDEPENDENT",11,VIOLET,true).setPadding(0,0,dp(72),dp(4));
    heading(text,"ORION AI",30).setPadding(0,0,dp(78),dp(6));
    line(text,"Date, semnale și ipoteze",15,FG,true).setPadding(0,0,dp(65),dp(4));
    line(text,"Cercetare sportivă. Fără pariuri reale.",13,MUTED,false);
  }

  private void connection(){
    LinearLayout box=panel();
    TextView status=line(box,state,14,stateColor,true);
    status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    if(lastGood!=null){
      String updated=localTime(OrionDisplay.timestamp(lastGood,"updated_at"));
      if(updated!=null)line(box,"Ultima actualizare a serverului: "+updated,12,MUTED,false);
    }
    Button refresh=new Button(host);
    refresh.setText(loading?"Se actualizează…":"Actualizează observatorul");
    refresh.setTextColor(FG); refresh.setAllCaps(false); refresh.setMinHeight(dp(48));
    refresh.setBackground(surface(INSET,LINE,12));
    LinearLayout.LayoutParams button=new LinearLayout.LayoutParams(-1,-2);
    button.topMargin=dp(8); box.addView(refresh,button);
    refresh.setEnabled(!loading);
    refresh.setOnClickListener(v->refresh(true));
    line(box,"Reîmprospătare automată cât timp ORION este deschis.",12,MUTED,false);
  }

  private void render(){
    final int scroll=getScrollY();
    content.removeAllViews();
    hero();
    JSONArray active=lastGood==null?null:lastGood.optJSONArray("pending");
    renderedCardPhases=cardPhases(active,System.currentTimeMillis());
    activeSimulations(active);
    connection(); notificationSettings();
    LinearLayout today=panel();
    heading(today,"Jurnalul de cercetare",19);
    String summary=OrionDisplay.string(lastGood,"summary",1000);
    line(today,summary!=null?summary:lastGood==null
        ?"Jurnalul va fi afișat după o conexiune reușită."
        :"Nu a fost publicată nicio observație.",14,MUTED,false);
    JSONArray sections=lastGood==null?null:lastGood.optJSONArray("sections");
    if(sections!=null)for(int i=0;i<Math.min(MAX_SECTIONS,sections.length());i++){
      JSONObject section=sections.optJSONObject(i);
      if(section==null)continue;
      String title=OrionDisplay.string(section,"title",100);
      rowsSection(title==null?"Cercetare ORION":title,section.optJSONArray("rows"),"Nu sunt încă înregistrări în această secțiune.");
    }
    portfolio();
     JSONArray history=lastGood==null?null:lastGood.optJSONArray("history");
    rowsSection("Istoric simulat",history,history==null
        ?"Istoricul nu este disponibil.":"Nu există simulări în istoric.");
    line(content,"Registrul simulat ORION_AI nu plasează pariuri și nu folosește bani reali.",12,MUTED,false).setPadding(dp(8),dp(14),dp(8),0);
    if(scroll>0)post(()->scrollTo(0,scroll));
  }

  private void activeSimulations(JSONArray rows){
    LinearLayout box=panel();
    heading(box,"Bilete simulate active",20);
    line(box,"Portofoliu ORION AI · fără miză reală",12,MUTED,false);
    boolean showed=false;
    if(rows!=null)for(int i=0;i<Math.min(MAX_ROWS,rows.length());i++){
      JSONObject row=rows.optJSONObject(i);
      if(row==null||OrionDisplay.string(row,"label",240)==null)continue;
      activeCard(box,row);
      showed=true;
    }
    if(!showed)line(box,rows==null?"Starea simulărilor nu este disponibilă.":"Nu există bilete simulate active.",14,MUTED,false);
  }

  private OrionMatchState matchState(JSONObject row,long now){
    JSONObject live=row.optJSONObject("live");
    String status=OrionDisplay.string(live,"status",40);
    String period=OrionDisplay.string(live,"period",40);
    if("LIVE".equalsIgnoreCase(status)&&"HALFTIME".equalsIgnoreCase(period))status="HALFTIME";
    return OrionMatchState.of(status,OrionDisplay.timestamp(live,"updated_at"),
        OrionDisplay.timestamp(row,"kickoff_utc"),now,
        live==null?null:live.opt("minute"),live==null?null:live.opt("home_score"),
        live==null?null:live.opt("away_score"));
  }

  private String cardPhases(JSONArray rows,long now){
    StringBuilder result=new StringBuilder();
    if(rows!=null)for(int i=0;i<Math.min(MAX_ROWS,rows.length());i++){
      JSONObject row=rows.optJSONObject(i);
      if(row!=null)result.append(matchState(row,now).phase.ordinal()).append(',');
    }
    return result.toString();
  }

  private void activeCard(LinearLayout parent,JSONObject row){
    Long kickoff=OrionDisplay.timestamp(row,"kickoff_utc");
    Long updated=OrionDisplay.timestamp(row.optJSONObject("live"),"updated_at");
    OrionMatchState match=matchState(row,System.currentTimeMillis());
    String badge;
    int accent;
    switch(match.phase){
      case LIVE:badge="LIVE";accent=GREEN;break;
      case LAST_KNOWN:badge="ACTUALIZARE LIVE ÎN AȘTEPTARE";accent=AMBER;break;
      case FINISHED:badge="MECI ÎNCHEIAT";accent=VIOLET;break;
      case SCHEDULED:badge="PROGRAMAT";accent=BLUE;break;
      case WAITING:badge="AȘTEAPTĂ STAREA MECIULUI";accent=AMBER;break;
      default:badge="STARE NECONFIRMATĂ";accent=MUTED;
    }
    GradientDrawable ticket=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
        new int[]{0xff26284c,0xff171e34,0xff12182b});
    ticket.setCornerRadius(dp(15));ticket.setStroke(dp(1),accent);
    LinearLayout card=new LinearLayout(host);
    card.setOrientation(LinearLayout.VERTICAL);card.setBackground(ticket);
    card.setPadding(dp(13),dp(10),dp(13),dp(12));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);
    parent.addView(card,lp);
    line(card,"ORION AI  ·  SIMULAT  ·  "+badge,12,accent,true);
    heading(card,OrionDisplay.string(row,"label",240),18);
    if(kickoff!=null&&match.phase==OrionMatchState.Phase.SCHEDULED)
      line(card,"Start: "+localTime(kickoff),13,BLUE,false);
    if(match.score!=null){
      String prefix=match.phase==OrionMatchState.Phase.LAST_KNOWN?"Ultimul scor: ":
          match.phase==OrionMatchState.Phase.FINISHED?"Scor final: ":"Scor: ";
      line(card,prefix+match.score+(match.minuteLabel==null?"":"   ·   "+match.minuteLabel),20,accent,true);
    }else if(match.phase==OrionMatchState.Phase.LIVE){
      line(card,(match.minuteLabel==null?"":"Minut "+match.minuteLabel+" · ")+"Scor în verificare",14,accent,true);
    }
    if(match.phase==OrionMatchState.Phase.LIVE&&match.progress>=0){
      ProgressBar bar=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
      bar.setMax(90);bar.setProgress(match.progress);
      bar.setProgressTintList(ColorStateList.valueOf(accent));
      bar.setProgressBackgroundTintList(ColorStateList.valueOf(LINE));
      bar.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
      LinearLayout.LayoutParams blp=new LinearLayout.LayoutParams(-1,dp(9));blp.topMargin=dp(7);
      card.addView(bar,blp);
    }
    String selection=OrionDisplay.string(row,"selection",120);
    if(selection!=null)line(card,"Selecție simulată: "+selection,14,VIOLET,true);
    String odds=positiveNumber(row,"archived_odds",1,1000);
    String units=positiveNumber(row,"virtual_units",0,100000);
    if(odds!=null||units!=null)line(card,(odds==null?"":"Cotă arhivată "+odds)
        +(odds!=null&&units!=null?"  ·  ":"")+(units==null?"":units+" u. virtuale"),13,MUTED,false);
    Long recorded=OrionDisplay.timestamp(row,"registered_at");
    if(recorded!=null)line(card,"Înregistrat: "+localTime(recorded),12,MUTED,false);
    String rationale=OrionDisplay.string(row,"rationale",1400);
    if(rationale!=null){
      line(card,"De ce a intrat în simulare",12,VIOLET,true);
      line(card,rationale,14,FG,false);
    }else{
      line(card,"Motivarea nu a fost publicată pentru această simulare.",13,MUTED,false);
    }
    String detail=OrionDisplay.string(row,"detail",1000);
    if(detail!=null&&!detail.equals(rationale))
      line(card,detail,12,MUTED,false);
    if(updated!=null&&(match.phase==OrionMatchState.Phase.LIVE||match.phase==OrionMatchState.Phase.LAST_KNOWN))
      line(card,"Date de meci: "+localTime(updated),12,MUTED,false);
  }

  private String positiveNumber(JSONObject row,String key,double min,double max){
    Object value=row.opt(key);
    if(!(value instanceof Number))return null;
    double n=((Number)value).doubleValue();
    if(!Double.isFinite(n)||n<=min||n>max)return null;
    return java.text.NumberFormat.getNumberInstance().format(n);
  }

  private void portfolio(){
    LinearLayout box=panel();
    heading(box,"Portofoliu simulat",19);
    JSONObject metrics=lastGood==null?null:lastGood.optJSONObject("metrics");
    String roi=OrionDisplay.roi(metrics);
    line(box,"ROI  "+roi,24,VIOLET,true);
    if("—".equals(roi))line(box,"Randamentul nu este confirmat încă.",12,MUTED,false);
    tiles(box,"WIN",OrionDisplay.count(metrics,"win"),GREEN,"LOSS",OrionDisplay.count(metrics,"loss"),RED);
    tiles(box,"VOID",OrionDisplay.count(metrics,"void"),MUTED,"PENDING",OrionDisplay.count(metrics,"pending"),AMBER);
  }

  private void tiles(LinearLayout parent,String a,String av,int ac,String b,String bv,int bc){
    LinearLayout row=new LinearLayout(host);
    row.setOrientation(LinearLayout.HORIZONTAL);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8); parent.addView(row,lp);
    metric(row,a,av,ac,0);
    metric(row,b,bv,bc,8);
  }

  private void metric(LinearLayout row,String label,String value,int tint,int gap){
    LinearLayout tile=new LinearLayout(host);tile.setOrientation(LinearLayout.VERTICAL);
    tile.setPadding(dp(11),dp(7),dp(11),dp(7));
    tile.setBackground(surface(INSET,LINE,12));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMarginStart(dp(gap));row.addView(tile,lp);
    line(tile,label,11,MUTED,true);line(tile,value,20,tint,true);
  }

  private void rowsSection(String title,JSONArray rows,String empty){
    LinearLayout card=panel();
    heading(card,title,19);
    boolean showed=false;
    if(rows!=null)for(int i=0;i<Math.min(MAX_ROWS,rows.length());i++){
      JSONObject row=rows.optJSONObject(i);
      String label=OrionDisplay.string(row,"label",240);
      if(label==null)continue;
      showed=true;
      LinearLayout item=new LinearLayout(host);
      item.setOrientation(LinearLayout.VERTICAL);
      item.setPadding(dp(11),dp(6),dp(11),dp(7));
      item.setBackground(surface(INSET,LINE,11));
      LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);card.addView(item,lp);
      line(item,label,15,FG,true);
      String status=OrionDisplay.string(row,"status",50), date=OrionDisplay.string(row,"date",100);
      Long dateMs=OrionDisplay.parseTimestamp(date);
      if(dateMs!=null)date=localTime(dateMs);
      if(status!=null||date!=null)line(item,(status==null?"":status)+(status!=null&&date!=null?"  ·  ":"")+(date==null?"":date),12,statusTint(status),true);
      String detail=OrionDisplay.string(row,"detail",1000);
      String rationale=OrionDisplay.string(row,"rationale",1400);
      if(rationale!=null){line(item,"Motivare",12,VIOLET,true);line(item,rationale,14,FG,false);}
      if(detail!=null&&!detail.equals(rationale))line(item,detail,14,MUTED,false);
    }
    if(!showed)line(card,empty,14,MUTED,false);
    if(rows!=null&&rows.length()>MAX_ROWS)line(card,"Sunt afișate cel mult "+MAX_ROWS+" de înregistrări în această secțiune.",12,MUTED,false);
  }

  private int statusTint(String status){
    if(status==null)return MUTED;
    switch(status.toUpperCase(java.util.Locale.ROOT)){
      case "WIN": return GREEN;
      case "LOSS": return RED;
      case "PENDING": return AMBER;
      case "VOID": return MUTED;
      default: return BLUE;
    }
  }

  private String localTime(Long timestamp){
    if(timestamp==null)return null;
    java.util.Date date=new java.util.Date(timestamp);
    return android.text.format.DateFormat.getMediumDateFormat(host).format(date)+" · "+
        android.text.format.DateFormat.getTimeFormat(host).format(date);
  }

  private void notificationSettings(){
    LinearLayout box=panel();
    heading(box,"Notificări ORION",19);
    SharedPreferences prefs=host.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE);
    Switch toggle=new Switch(host);
    toggle.setText("Simulări noi");
    toggle.setTextColor(FG);toggle.setMinHeight(dp(48));
    toggle.setChecked(OrionTicketNotifier.enabled(prefs));
    toggle.setEnabled(!preferenceInFlight);
    box.addView(toggle);
    toggle.setOnCheckedChangeListener((b,enabled)->setNoticePreference(enabled));
    String message=preferenceStatus;
    if(message==null&&prefs.getBoolean(OrionTicketNotifier.PENDING_DISABLE,false))
      message="Oprite pe telefon; sincronizarea opririi este în așteptare.";
    if(message==null&&OrionTicketNotifier.enabled(prefs)&&!OrionTicketNotifier.canNotify(host))
      message="Notificările ORION sunt active, dar blocate în setările Android.";
    if(message!=null)line(box,message,12,AMBER,false);
    line(box,"Doar simulări create după activare. Fără sunet sau alerte în timpul nopții (22:00–05:00, ora României).",12,MUTED,false);
  }

  private void setNoticePreference(boolean requested){
    if(preferenceInFlight)return;
    SharedPreferences prefs=host.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE);
    if(!requested)prefs.edit().remove(OrionTicketNotifier.OPTED_AT).putBoolean(OrionTicketNotifier.PENDING_DISABLE,true).apply();
    String token=MainActivity.token(host);
    if(token==null||token.isEmpty()){
      preferenceStatus=requested?"Nu s-a activat. Conectează-te și încearcă din nou.":"Oprite pe telefon; sincronizarea opririi este în așteptare.";
      render();return;
    }
    preferenceInFlight=true;preferenceStatus=requested?"Se verifică activarea…":"Se sincronizează dezactivarea…";
    if(polling)render();
    new Thread(()->{
      boolean ok=false;
      Long start=null;
      try{
        JSONObject req=new JSONObject().put("enabled",requested);
        JSONObject res=new JSONObject(MainActivity.readHttp(MainActivity.BASE+"/api/orion/notification-preference",token,req.toString()));
        start=OrionDisplay.timestamp(res,"enabled_at");
        ok="ORION_AI".equals(res.opt("source"))&&Boolean.valueOf(requested).equals(res.opt("enabled"))&&(!requested||start!=null);
      }catch(Exception ignored){}
      final boolean confirmed=ok;
      final long enabledAt=start==null?0L:start;
      host.runOnUiThread(()->{
        preferenceInFlight=false;
        if(!token.equals(MainActivity.token(host))){
          prefs.edit().remove(OrionTicketNotifier.OPTED_AT).remove(OrionTicketNotifier.PENDING_DISABLE).apply();
          preferenceStatus="Contul s-a schimbat. Verifică din nou setarea.";
        }else if(confirmed){
          SharedPreferences.Editor change=prefs.edit().remove(OrionTicketNotifier.PENDING_DISABLE);
          if(requested)change.putLong(OrionTicketNotifier.OPTED_AT,enabledAt);
          else change.remove(OrionTicketNotifier.OPTED_AT);
          change.apply();
          preferenceStatus=null;
        }else{
          preferenceStatus=requested?"Nu s-a putut confirma activarea. Încearcă din nou.":"Oprite pe telefon; sincronizarea opririi este în așteptare.";
        }
        if(polling&&!host.isFinishing()&&!host.isDestroyed())render();
      });
    },"orion-preference").start();
  }

  void setPollingActive(boolean active){
    if(polling==active)return;
    polling=active;removeCallbacks(nextPoll);
    if(active)refresh(false);
  }

  @Override protected void onDetachedFromWindow(){
    setPollingActive(false);
    super.onDetachedFromWindow();
  }

  private void schedule(long delay){
    removeCallbacks(nextPoll);
    if(polling)postDelayed(nextPoll,delay);
  }

  private void refresh(boolean manual){
    if(!polling||loading)return;
    final long nowElapsed=SystemClock.elapsedRealtime();
    long elapsed=nowElapsed-lastStarted;
    if(lastStarted>0&&elapsed<8000){schedule(8000-elapsed);return;}
    lastStarted=nowElapsed;
    removeCallbacks(nextPoll);
    String token=MainActivity.token(host);
    if(lastToken!=null&&!lastToken.equals(token)){
      lastGood=null;
      host.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE).edit()
        .remove(OrionTicketNotifier.OPTED_AT).remove(OrionTicketNotifier.PENDING_DISABLE).apply();
      preferenceStatus=null;
    }
    lastToken=token;
    final int request=++generation;
    if(token==null||token.isEmpty()){
      lastGood=null; state="Conectează-te pentru a vedea observatorul."; stateColor=AMBER; render(); schedule(30000); return;
    }
    SharedPreferences prefs=host.getSharedPreferences(MainActivity.PREF_NAME,Context.MODE_PRIVATE);
    if(!preferenceInFlight&&prefs.getBoolean(OrionTicketNotifier.PENDING_DISABLE,false))setNoticePreference(false);
    loading=true;
    if(lastGood==null||manual){state="Se actualizează datele…";stateColor=BLUE;render();}
    new Thread(()->{
      JSONObject data=null;
      try{
        JSONObject candidate=new JSONObject(MainActivity.readHttp(MainActivity.BASE+"/api/orion/research",token,null));
        if(OrionDisplay.valid(candidate))data=candidate;
      }catch(Exception ignored){}
      final JSONObject response=data;
      host.runOnUiThread(()->{
        if(host.isFinishing()||host.isDestroyed()||request!=generation)return;
        loading=false;
        if(!polling)return; // The bounded request may finish; no hidden refresh or follow-up.
        final String oldState=state;
        final JSONObject oldData=lastGood;
        if(!token.equals(MainActivity.token(host))){
          lastGood=null; state="Sesiunea s-a schimbat. Actualizarea se reia automat."; stateColor=AMBER;
        }else if(response==null){
          failures=Math.min(3,failures+1);
          state=lastGood==null?"Observatorul nu este disponibil momentan. Se reîncearcă automat.":"Conexiune indisponibilă. Sunt afișate ultimele date primite.";
          stateColor=AMBER;
        }else{
          failures=0;
          lastGood=response;
          Long at=OrionDisplay.timestamp(response,"updated_at");
          long now=System.currentTimeMillis();
          boolean stale=at!=null&&now-at>STALE_MS;
          boolean unconfirmed=at==null||at-now>5*60*1000;
          state=unconfirmed?"Date primite. Ora actualizării nu a putut fi confirmată.":
              stale?"Date primite, dar actualizarea nu este recentă.":"Date de cercetare sincronizate.";
          stateColor=unconfirmed||stale?AMBER:GREEN;
        }
        JSONArray active=lastGood==null?null:lastGood.optJSONArray("pending");
        boolean phaseChanged=!renderedCardPhases.equals(cardPhases(active,System.currentTimeMillis()));
        if(manual||phaseChanged||!oldState.equals(state)||!java.util.Objects.equals(String.valueOf(oldData),String.valueOf(lastGood)))render();
        schedule(failures>0?30000L<<Math.max(0,failures-1):
            active!=null&&active.length()>0?30000L:90000L);
      });
    },"orion-research").start();
  }

  private static class Orbit extends View{
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    Orbit(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    @Override protected void onDraw(Canvas c){
      super.onDraw(c);
      c.save();c.scale(getWidth()/136f,getHeight()/116f);
      p.setColor(0x608c86bd);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1f);
      c.rotate(-26,85,51);c.drawOval(36,20,131,82,p);c.drawOval(43,32,124,70,p);c.drawOval(54,41,113,62,p);c.rotate(26,85,51);
      p.setStyle(Paint.Style.FILL);p.setColor(0xffc7b5ff);c.drawCircle(85,51,3.8f,p);
      p.setColor(0xffa4c9ff);c.drawCircle(113,28,2.1f,p);c.drawCircle(49,77,1.8f,p);
      p.setColor(0xabc7b5ff);c.drawCircle(124,67,1.7f,p);c.drawCircle(61,14,1.5f,p);c.drawCircle(103,94,1.5f,p);
      c.restore();
    }
  }
}
