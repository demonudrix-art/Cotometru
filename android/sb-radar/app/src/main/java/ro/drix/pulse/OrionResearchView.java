package ro.drix.pulse;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Read-only research dashboard. No bet placement or financial operations. */
final class OrionResearchView extends ScrollView {
  private final MainActivity host;
  private final LinearLayout content;
  private int generation;
  private static final int BG=0xff10101c, PANEL=0xff1d192b, PURPLE=0xffc4b5fd, FG=0xfff0ecfa, MUTED=0xffa8a2ba;
  OrionResearchView(MainActivity host){
    super(host); this.host=host;
    setBackgroundColor(BG); setFillViewport(true);
    content=new LinearLayout(host); content.setOrientation(LinearLayout.VERTICAL);
    content.setPadding(dp(18),dp(22),dp(18),dp(30)); addView(content);
    render(null,"Registrul ORION nu este conectat încă.");
  }
  private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
  private TextView line(LinearLayout parent,String value,int size,int tint,boolean bold){
    TextView t=new TextView(host); t.setText(value); t.setTextSize(size); t.setTextColor(tint);
    if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
    t.setPadding(0,dp(4),0,dp(4)); parent.addView(t); return t;
  }
  private LinearLayout panel(){
    LinearLayout box=new LinearLayout(host); box.setOrientation(LinearLayout.VERTICAL);
    GradientDrawable bg=new GradientDrawable(); bg.setColor(PANEL); bg.setCornerRadius(dp(15)); box.setBackground(bg);
    box.setPadding(dp(14),dp(12),dp(14),dp(12));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);content.addView(box,lp);return box;
  }
  private void render(JSONObject data,String status){
    content.removeAllViews();
    line(content,"✧  ORION AI",28,PURPLE,true);
    line(content,"AUTONOMOUS RESEARCH · SIMULARE",11,MUTED,true);
    line(content,status,13,MUTED,false);
    Button refresh=new Button(host);refresh.setText("Actualizează");refresh.setAllCaps(false);refresh.setOnClickListener(v->refresh());content.addView(refresh);
    LinearLayout stats=panel();line(stats,"Performanță simulată",18,FG,true);
    JSONObject m=data==null?null:data.optJSONObject("metrics");
    line(stats,"ROI: "+(m==null?"—":m.optString("roi_display","—")),24,PURPLE,true);
    line(stats,m==null?"WIN —   LOSS —   VOID —   PENDING —":
        "WIN "+m.optInt("win",0)+"   LOSS "+m.optInt("loss",0)+"   VOID "+m.optInt("void",0)+"   PENDING "+m.optInt("pending",0),13,FG,true);
    LinearLayout today=panel();line(today,"Cercetarea zilei",18,FG,true);
    line(today,data==null?"Nu există date confirmate.":data.optString("summary","Nicio observație publicată."),14,MUTED,false);
    appendRows("În curs",data==null?null:data.optJSONArray("pending"));
    appendRows("Istoric",data==null?null:data.optJSONArray("history"));
    JSONArray sections=data==null?null:data.optJSONArray("sections");
    if(sections!=null)for(int i=0;i<Math.min(20,sections.length());i++){
      JSONObject section=sections.optJSONObject(i);if(section==null)continue;
      String title=section.optString("title","ORION");
      if(title.length()>100)title=title.substring(0,100);
      appendRows(title,section.optJSONArray("rows"));
    }
    line(content,"Mod experimental. Fără plasare de pariuri reale.",12,MUTED,false);
  }
  private void appendRows(String title,JSONArray rows){
    LinearLayout box=panel();line(box,title,18,FG,true);
    if(rows==null||rows.length()==0){line(box,"Nicio înregistrare disponibilă.",14,MUTED,false);return;}
    for(int i=0;i<Math.min(rows.length(),50);i++){
      JSONObject row=rows.optJSONObject(i);if(row==null)continue;
      line(box,row.optString("label","Observație")+" · "+row.optString("status","NECONFIRMAT"),15,FG,true);
      line(box,row.optString("date","")+"  |  ORION_AI  |  "+row.optString("detail",""),12,MUTED,false);
    }
  }
  void refresh(){
    int request=++generation;render(null,"Se verifică registrul de cercetare…");
    new Thread(()->{
      JSONObject data=null;String status;
      try{
        String raw=MainActivity.readHttp(MainActivity.BASE+"/api/orion/research",MainActivity.token(host),null);
        data=new JSONObject(raw);
        if(!"ORION_AI".equals(data.optString("source"))||!data.optBoolean("simulation_only",false))throw new IllegalStateException("invalid research response");
        status="Date de cercetare · "+data.optString("updated_at","dată necunoscută");
      }catch(Exception e){data=null;status="Registrul ORION nu este conectat sau momentan indisponibil.";}
      final JSONObject response=data;final String message=status;
      host.runOnUiThread(()->{if(!host.isFinishing()&&!host.isDestroyed()&&request==generation)render(response,message);});
    },"orion-research").start();
  }
}
