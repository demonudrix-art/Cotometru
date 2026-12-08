package ro.drix.pulse;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Locale;

final class MatchCenterView extends LinearLayout {
    private static final int BG=0xff0b1119, CARD=0xff182534, WHITE=0xfff3f6fb, MUTED=0xffa4b7ca, BLUE=0xffa8c8ff, GREEN=0xff81dfb5;
    private static final ZoneId ZONE=ZoneId.of("Europe/Bucharest");
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("EEE, d MMM",new Locale("ro","RO"));
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm").withZone(ZONE);
    private final MainActivity owner;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final LinearLayout overview,detail,filters;
    private final TextView dateLabel,status,refresh;
    private final EditText search;
    private final ListView list;
    private final MatchAdapter adapter=new MatchAdapter();
    private final ArrayList<JSONObject> rows=new ArrayList<>(),filtered=new ArrayList<>();
    private LocalDate day=LocalDate.now(ZONE);
    private String mode="ALL",loadedDay="",query="";
    private boolean active=false,disposed=false,detailOpen=false,limited=false;
    private long fetchedAt=0;
    private int sequence=0,detailSequence=0;
    private final Runnable ticker=new Runnable(){public void run(){if(!active||disposed)return;if(!detailOpen&&day.equals(LocalDate.now(ZONE)))load(false);ui.postDelayed(this,120000);}};
    MatchCenterView(MainActivity activity){
        super(activity);owner=activity;setOrientation(VERTICAL);setBackgroundColor(BG);
        overview=column();overview.setPadding(dp(13),dp(10),dp(13),dp(8));addView(overview,new LayoutParams(-1,-1));
        LinearLayout hero=column();hero.setPadding(dp(14),dp(15),dp(14),dp(15));hero.setBackground(gradient(0xff294b88,0xff20213f,17));
        LinearLayout title=row();LinearLayout names=column();names.addView(text("MATCH INTELLIGENCE",10,BLUE,true));names.addView(text("Dosare",27,WHITE,true));title.addView(names,new LayoutParams(0,-2,1));refresh=button("↻",()->load(true));refresh.setContentDescription("Actualizează meciurile");title.addView(refresh,new LayoutParams(dp(46),dp(46)));hero.addView(title);
        TextView sub=text("Cercetări, știri și componențe documentate",12,0xffc7d7ef,false);hero.addView(sub);overview.addView(hero,new LayoutParams(-1,-2));gap(overview,11);
        LinearLayout dates=row();TextView prev=button("‹",()->changeDay(-1));prev.setContentDescription("Ziua precedentă");dates.addView(prev,new LayoutParams(dp(44),dp(44)));
        dateLabel=text("",15,WHITE,true);dateLabel.setGravity(Gravity.CENTER);dateLabel.setOnClickListener(v->{day=LocalDate.now(ZONE);dateChanged();});dates.addView(dateLabel,new LayoutParams(0,dp(44),1));
        TextView next=button("›",()->changeDay(1));next.setContentDescription("Ziua următoare");dates.addView(next,new LayoutParams(dp(44),dp(44)));overview.addView(dates);gap(overview,8);
        search=new EditText(owner);search.setSingleLine(true);search.setHint("Caută în dosarele sportive");search.setHintTextColor(MUTED);search.setTextColor(WHITE);search.setTextSize(14);search.setPadding(dp(13),0,dp(13),0);search.setBackground(shape(0xff152131,0xff34465c,12));overview.addView(search,new LayoutParams(-1,dp(44)));
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString().trim().toLowerCase(Locale.ROOT);filter();}public void afterTextChanged(Editable e){}});
        gap(overview,8);filters=row();overview.addView(filters);updateFilters();
        status=text("Se încarcă dosarele…",11,MUTED,false);status.setPadding(0,dp(9),0,dp(9));overview.addView(status);
        list=new ListView(owner);list.setDivider(null);list.setDividerHeight(0);list.setCacheColorHint(Color.TRANSPARENT);list.setAdapter(adapter);list.setOnItemClickListener((p,v,i,id)->openDetail(filtered.get(i)));overview.addView(list,new LayoutParams(-1,0,1));
        detail=column();detail.setVisibility(GONE);addView(detail,new LayoutParams(-1,-1));updateDay();
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(owner);l.setOrientation(VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(owner);l.setOrientation(HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(owner);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    private GradientDrawable shape(int fill,int border,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;}
    private GradientDrawable gradient(int a,int b,int radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});d.setCornerRadius(dp(radius));return d;}
    private TextView button(String s,Runnable action){TextView v=text(s,13,WHITE,true);v.setGravity(Gravity.CENTER);v.setPadding(dp(5),dp(5),dp(5),dp(5));v.setBackground(shape(0xff26374c,0xff415673,12));v.setClickable(true);v.setOnClickListener(w->{w.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);action.run();});return v;}
    private void gap(LinearLayout parent,int h){View v=new View(owner);parent.addView(v,new LayoutParams(1,dp(h)));}
    private void updateDay(){dateLabel.setText(day.equals(LocalDate.now(ZONE))?"Astăzi · "+day.format(DATE):day.format(DATE));}
    private void changeDay(int delta){LocalDate d=day.plusDays(delta);if(Math.abs(java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(ZONE),d))>7)return;day=d;dateChanged();}
    private void dateChanged(){updateDay();fetchedAt=0;rows.clear();filter();load(true);}
    private void updateFilters(){filters.removeAllViews();String[] keys={"ALL","LIVE","SCHEDULED","FINAL"},labels={"Toate","Active","Program","Arhivă"};for(int i=0;i<keys.length;i++){final String key=keys[i];TextView b=button(labels[i],()->{mode=key;updateFilters();filter();});b.setBackground(shape(mode.equals(key)?0xff315884:0xff152131,mode.equals(key)?0xff779ccc:0xff34465c,10));b.setTextSize(11);LayoutParams p=new LayoutParams(0,dp(38),1);p.setMargins(dp(2),0,dp(2),0);filters.addView(b,p);}}
    void setActive(boolean on){if(disposed)return;active=on;ui.removeCallbacks(ticker);if(on){if(!detailOpen)load(false);ui.postDelayed(ticker,120000);}}
    void dispose(){disposed=true;active=false;sequence++;detailSequence++;ui.removeCallbacksAndMessages(null);}
    private void load(boolean force){if(disposed||!active||detailOpen)return;String wanted=day.toString();if(!force&&wanted.equals(loadedDay)&&System.currentTimeMillis()-fetchedAt<110000)return;final int request=++sequence;status.setText(rows.isEmpty()?"Se încarcă dosarele…":"Actualizare…");refresh.setEnabled(false);
        new Thread(()->{JSONObject data=null;try{data=new JSONObject(MainActivity.readHttp(MainActivity.BASE+"/api/mobile/match-center?dossiers=1&day="+wanted,MainActivity.token(owner),null));}catch(Exception ignored){}final JSONObject result=data;ui.post(()->{if(disposed||request!=sequence||!day.toString().equals(wanted))return;refresh.setEnabled(true);if(result==null||!result.optBoolean("ok")||!wanted.equals(result.optString("day"))){status.setText(rows.isEmpty()?"Date indisponibile · apasă ↻ pentru reîncercare":"Actualizare indisponibilă · datele anterioare");return;}rows.clear();JSONArray a=result.optJSONArray("items");if(a!=null)for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null)rows.add(x);}loadedDay=wanted;fetchedAt=System.currentTimeMillis();limited=result.optBoolean("limited");filter();});},"sb-match-center").start();
    }
    private static boolean live(JSONObject x){String s=x.optString("state");return "LIVE".equals(s)||"HALFTIME".equals(s);}
    private void filter(){filtered.clear();for(JSONObject x:rows){if(!"ALL".equals(mode)&&!("LIVE".equals(mode)?live(x):mode.equals(x.optString("state"))))continue;String value=(x.optString("fixture")+" "+x.optString("competition")).toLowerCase(Locale.ROOT);if(!query.isEmpty()&&!value.contains(query))continue;filtered.add(x);}if("ALL".equals(mode))filtered.sort((a,b)->{int cmp=Boolean.compare(live(b),live(a));return cmp!=0?cmp:a.optString("kickoff_utc").compareTo(b.optString("kickoff_utc"));});adapter.notifyDataSetChanged();status.setText(filtered.size()+" dosare · "+rows.stream().filter(v->v.optBoolean("has_xi")).count()+" cu XI"+(limited?" · listă limitată":"")+(rows.isEmpty()?" · date în așteptare":""));}
    private static String time(String s){try{return CLOCK.format(Instant.parse(s));}catch(Exception e){return "—";}}
    private static String score(JSONObject x){JSONArray a=x.optJSONArray("score");return a!=null&&a.length()==2?a.optInt(0)+" – "+a.optInt(1):"—";}
    private static String state(JSONObject x){String s=x.optString("state",x.optString("status"));switch(s){case "LIVE":return x.isNull("minute")?"LIVE":"LIVE · "+x.optInt("minute")+"′";case "HALFTIME":return "PAUZĂ";case "FINAL":return "FINAL VERIFICAT";case "SCHEDULED":return "PROGRAMAT · "+time(x.optString("kickoff_utc"));case "POSTPONED":return "AMÂNAT";case "CANCELLED":case "CANCELED":return "ANULAT";case "ABANDONED":return "ABANDONAT";case "SUSPENDED":return "SUSPENDAT";default:return x.optJSONArray("score")!=null?"ULTIMA CAPTURĂ · "+time(x.optString("checked_utc")):"STARE NECONFIRMATĂ";}}
    private static String[] teams(String fixture){String[] a=fixture.split("·|\\s+[–—-]\\s+",2);return new String[]{a.length>0?a[0].trim():"Gazde",a.length>1?a[1].trim():"Oaspeți"};}
    private int teamColor(String value,int fallback){try{if(value.matches("#[0-9a-fA-F]{6}"))return Color.parseColor(value);}catch(Exception ignored){}return fallback;}
    private TextView teamBadge(String name,int color){String[] words=name.trim().split("\\s+");String shortName="";for(String w:words)if(!w.isEmpty()&&shortName.length()<2)shortName+=w.substring(0,1).toUpperCase(Locale.ROOT);TextView t=text(shortName.isEmpty()?"•":shortName,12,WHITE,true);t.setGravity(Gravity.CENTER);t.setBackground(shape(color,0x33ffffff,10));return t;}
    private LinearLayout teamRow(String name,String color,String value){LinearLayout r=row();r.addView(teamBadge(name,teamColor(color,0xff35495f)),new LayoutParams(dp(34),dp(34)));TextView n=text(name,14,WHITE,true);n.setPadding(dp(10),0,dp(6),0);r.addView(n,new LayoutParams(0,-2,1));r.addView(text(value,17,WHITE,true));return r;}
    private final class MatchAdapter extends BaseAdapter {
        public int getCount(){return filtered.size();}public JSONObject getItem(int i){return filtered.get(i);}public long getItemId(int i){return getItem(i).optLong("event_id",i);}
        public View getView(int i,View unused,ViewGroup parent){JSONObject x=getItem(i);LinearLayout outer=column();outer.setPadding(0,dp(3),0,dp(7));LinearLayout card=column();card.setPadding(dp(12),dp(10),dp(12),dp(11));card.setBackground(shape(CARD,0xff2e4054,15));outer.addView(card,new LayoutParams(-1,-2));LinearLayout head=row();TextView league=text(x.optString("competition","Competiție neconfirmată"),11,MUTED,false);head.addView(league,new LayoutParams(0,-2,1));head.addView(text(state(x),10,live(x)?GREEN:BLUE,true));card.addView(head);gap(card,8);card.addView(text(x.optString("fixture").replace("·"," – "),16,WHITE,true));gap(card,7);StringBuilder evidence=new StringBuilder();if(x.optBoolean("has_detection"))evidence.append("Detecție arhivată  ·  ");if(x.optBoolean("has_news"))evidence.append("Știri documentate  ·  ");if(x.optBoolean("has_xi"))evidence.append("XI disponibil  ·  ");if(x.optBoolean("has_investigation"))evidence.append("Investigație  ·  ");if(x.optBoolean("has_research"))evidence.append("Cercetare calendar  ·  ");String tags=evidence.toString().replaceFirst("  ·  $","");card.addView(text(tags.isEmpty()?"Dosar documentat":tags,12,BLUE,true));gap(card,5);card.addView(text("Deschide dosarul  ›",11,MUTED,false));return outer;}
    }
    boolean back(){if(!detailOpen)return false;detailOpen=false;detailSequence++;detail.removeAllViews();detail.setVisibility(GONE);overview.setVisibility(VISIBLE);load(false);return true;}
    private void openDetail(JSONObject x){if(disposed)return;detailOpen=true;final int request=++detailSequence;overview.setVisibility(GONE);detail.removeAllViews();detail.setVisibility(VISIBLE);detail.setPadding(dp(13),dp(10),dp(13),dp(8));TextView back=button("‹  Dosare",()->back());back.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);detail.addView(back,new LayoutParams(-1,dp(43)));gap(detail,9);ScrollView scroll=new ScrollView(owner);LinearLayout body=column();scroll.addView(body);detail.addView(scroll,new LayoutParams(-1,0,1));renderDetailHeader(body,x);
        TextView load=text("Se încarcă fișa sportivă…",12,MUTED,false);body.addView(load);
        String id=x.optString("event_id"),ko=x.optString("kickoff_utc");
        new Thread(()->{JSONObject d=null;try{d=new JSONObject(MainActivity.readHttp(MainActivity.BASE+"/api/mobile/match-center?event_id="+Uri.encode(id)+"&kickoff_utc="+Uri.encode(ko),MainActivity.token(owner),null));}catch(Exception ignored){}final JSONObject result=d;ui.post(()->{if(disposed||!detailOpen||request!=detailSequence)return;body.removeView(load);if(result==null||!result.optBoolean("ok")||!id.equals(result.optString("event_id"))){body.addView(text("Detaliile nu au putut fi confirmate.",13,MUTED,false));return;}body.removeAllViews();JSONObject h=result.optJSONObject("header");JSONObject latest=x;try{latest=new JSONObject(x.toString());if(h!=null){latest.put("state",h.optString("status",x.optString("state")));latest.put("score",h.optJSONArray("score"));latest.put("minute",h.opt("minute"));latest.put("checked_utc",h.opt("checked_utc"));}}catch(Exception ignored){}renderDetailHeader(body,latest);renderStats(body,result.optJSONObject("stats"));renderLineup(body,result.optJSONObject("lineup"),teams(x.optString("fixture")));renderNews(body,result.optJSONArray("news"));});},"sb-match-detail").start();
    }
    private void renderDetailHeader(LinearLayout body,JSONObject x){LinearLayout hero=column();hero.setPadding(dp(16),dp(17),dp(16),dp(17));hero.setBackground(gradient(teamColor(x.optString("home_color"),0xff294b88),teamColor(x.optString("away_color"),0xff20213f),17));hero.addView(text(x.optString("competition"),12,WHITE,true));gap(hero,10);TextView result=text(score(x),32,WHITE,true);result.setGravity(Gravity.CENTER);hero.addView(result);TextView names=text(x.optString("fixture").replace("·"," – "),17,WHITE,true);names.setGravity(Gravity.CENTER);hero.addView(names);gap(hero,6);TextView st=text(state(x),12,WHITE,false);st.setGravity(Gravity.CENTER);hero.addView(st);body.addView(hero);gap(body,12);}
    private LinearLayout section(LinearLayout body,String title){LinearLayout p=column();p.setPadding(dp(13),dp(13),dp(13),dp(13));p.setBackground(shape(CARD,0xff2e4054,14));p.addView(text(title,15,WHITE,true));gap(p,8);body.addView(p,new LayoutParams(-1,-2));gap(body,9);return p;}
    private void renderStats(LinearLayout body,JSONObject s){LinearLayout p=section(body,"Statistici din ultima captură");if(s==null){p.addView(text("Nu sunt disponibile.",12,MUTED,false));return;}String[][] fields={{"Cornere","corners_home","corners_away"},{"Cartonașe galbene","yellow_home","yellow_away"},{"Cartonașe roșii","red_home","red_away"},{"Șuturi","shots_home","shots_away"},{"Șuturi pe poartă","shots_on_home","shots_on_away"}};boolean any=false;for(String[] f:fields){if(s.isNull(f[1])&&s.isNull(f[2]))continue;any=true;LinearLayout r=row();r.addView(text(s.isNull(f[1])?"—":s.optString(f[1]),14,WHITE,true));TextView label=text(f[0],12,MUTED,false);label.setGravity(Gravity.CENTER);r.addView(label,new LayoutParams(0,-2,1));r.addView(text(s.isNull(f[2])?"—":s.optString(f[2]),14,WHITE,true));p.addView(r);gap(p,8);}if(!any)p.addView(text("Statistici numerice indisponibile.",12,MUTED,false));p.addView(text("Captură: "+time(s.optString("checked_utc"))+" · poate fi întârziată",11,MUTED,false));}
    private void renderLineup(LinearLayout body,JSONObject line,String[] names){LinearLayout p=section(body,"Componențe");JSONObject d=line==null?null:line.optJSONObject("data");if(d==null){p.addView(text("Nu avem un XI arhivat pentru acest meci.",12,MUTED,false));return;}p.addView(text(d.optString("evidence","Componență arhivată")+" · "+time(line.optString("checked_utc")),11,MUTED,false));for(int side=0;side<2;side++){JSONObject q=d.optJSONObject(side==0?"home":"away");JSONArray a=q==null?null:q.optJSONArray("starting_xi");gap(p,10);p.addView(text(names[side],14,BLUE,true));if(a==null||a.length()==0)p.addView(text("XI indisponibil",12,MUTED,false));else for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);String player=o==null?a.optString(i):o.optString("name",o.optString("player","—"));if(!player.isEmpty())p.addView(text(player,12,WHITE,false));}}JSONArray sources=d.optJSONArray("source_urls");if(sources!=null)for(int i=0;i<Math.min(3,sources.length());i++)addSource(p,"Sursa componenței "+(i+1),sources.optString(i));}
    private void renderNews(LinearLayout body,JSONArray news){LinearLayout p=section(body,"Informații sportive");if(news==null||news.length()==0){p.addView(text("Nicio știre verificată arhivată.",12,MUTED,false));return;}for(int i=0;i<news.length();i++){JSONObject n=news.optJSONObject(i);if(n==null)continue;p.addView(text(n.optString("title"),13,WHITE,true));addSource(p,n.optString("source","Sursa"),n.optString("url"));gap(p,8);}}
    private void addSource(LinearLayout p,String label,String url){if(url==null||!url.startsWith("https://"))return;TextView link=text(label+" ↗",12,BLUE,true);link.setPadding(0,dp(7),0,dp(7));link.setOnClickListener(v->{try{owner.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception ignored){}});p.addView(link);}
}
