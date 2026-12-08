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
    private final TextView totalMetric,newsMetric,xiMetric;
    private boolean shownOnce=false;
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
        super(activity);owner=activity;setOrientation(VERTICAL);setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff22304c,0xff121925,BG,BG}));
        overview=column();overview.setPadding(dp(13),dp(10),dp(13),dp(8));addView(overview,new LayoutParams(-1,-1));
        LinearLayout hero=column();hero.setPadding(dp(3),dp(10),dp(3),dp(5));
        LinearLayout title=row();LinearLayout names=column();names.addView(text("SB RADAR  /  INTELLIGENCE",10,0xffb5c7e9,true));names.addView(text("Dosare",34,WHITE,true));title.addView(names,new LayoutParams(0,-2,1));refresh=button("↻",()->load(true));refresh.setContentDescription("Actualizează meciurile");title.addView(refresh,new LayoutParams(dp(46),dp(46)));hero.addView(title);
        TextView sub=text("Cercetare sportivă documentată",13,0xffc7d7ef,false);hero.addView(sub);overview.addView(hero,new LayoutParams(-1,-2));gap(overview,12);
        LinearLayout metrics=row();metrics.setBackground(gradient(0xff283a55,0xff20243d,20));metrics.setPadding(dp(13),dp(11),dp(13),dp(11));totalMetric=metric(metrics,"Dosare");newsMetric=metric(metrics,"Cu știri");xiMetric=metric(metrics,"Cu XI");overview.addView(metrics,new LayoutParams(-1,-2));gap(overview,9);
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
    private TextView metric(LinearLayout host,String label){LinearLayout item=column();TextView n=text("—",23,WHITE,true);n.setFontFeatureSettings("tnum");item.addView(n);item.addView(text(label,11,0xffb9c9e0,false));host.addView(item,new LayoutParams(0,-2,1));return n;}
    private void enter(View v,int direction){if(!android.animation.ValueAnimator.areAnimatorsEnabled())return;v.animate().cancel();v.setAlpha(.38f);v.setTranslationX(dp(12)*direction);v.animate().alpha(1).translationX(0).setDuration(280).setInterpolator(new android.view.animation.DecelerateInterpolator(1.7f)).start();}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(owner);l.setOrientation(VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(owner);l.setOrientation(HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(owner);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));v.setIncludeFontPadding(false);v.setLineSpacing(dp(2),1f);return v;}
    private GradientDrawable shape(int fill,int border,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;}
    private GradientDrawable gradient(int a,int b,int radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});d.setCornerRadius(dp(radius));return d;}
    private TextView button(String s,Runnable action){TextView v=text(s,13,WHITE,true);v.setGravity(Gravity.CENTER);v.setPadding(dp(5),dp(5),dp(5),dp(5));v.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(0x22ffffff,0,22),null));v.setClickable(true);v.setOnClickListener(w->{w.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);action.run();});return v;}
    private void gap(LinearLayout parent,int h){View v=new View(owner);parent.addView(v,new LayoutParams(1,dp(h)));}
    private void updateDay(){dateLabel.setText(day.equals(LocalDate.now(ZONE))?"Astăzi · "+day.format(DATE):day.format(DATE));}
    private void changeDay(int delta){LocalDate d=day.plusDays(delta);if(Math.abs(java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(ZONE),d))>7)return;day=d;dateChanged();}
    private void dateChanged(){updateDay();fetchedAt=0;rows.clear();filter();load(true);}
    private void updateFilters(){filters.removeAllViews();String[] keys={"ALL","LIVE","SCHEDULED","FINAL"},labels={"Toate","Active","Program","Arhivă"};for(int i=0;i<keys.length;i++){final String key=keys[i];TextView b=button(labels[i],()->{mode=key;updateFilters();filter();});b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(mode.equals(key)?0xff41618c:0x15ffffff,0,19),null));b.setTextSize(11);LayoutParams p=new LayoutParams(0,dp(38),1);p.setMargins(dp(2),0,dp(2),0);filters.addView(b,p);}}
    void setActive(boolean on){if(disposed)return;boolean was=active;active=on;ui.removeCallbacks(ticker);if(on){if(!was)enter(detailOpen?detail:overview,1);if(!detailOpen)load(false);ui.postDelayed(ticker,120000);}}
    void dispose(){disposed=true;active=false;sequence++;detailSequence++;ui.removeCallbacksAndMessages(null);}
    private void load(boolean force){if(disposed||!active||detailOpen)return;String wanted=day.toString();if(!force&&wanted.equals(loadedDay)&&System.currentTimeMillis()-fetchedAt<110000)return;final int request=++sequence;status.setText(rows.isEmpty()?"Se încarcă dosarele…":"Actualizare…");refresh.setEnabled(false);
        new Thread(()->{JSONObject data=null;try{data=new JSONObject(MainActivity.readHttp(MainActivity.BASE+"/api/mobile/match-center?dossiers=1&day="+wanted,MainActivity.token(owner),null));}catch(Exception ignored){}final JSONObject result=data;ui.post(()->{if(disposed||request!=sequence||!day.toString().equals(wanted))return;refresh.setEnabled(true);if(result==null||!result.optBoolean("ok")||!wanted.equals(result.optString("day"))){status.setText(rows.isEmpty()?"Date indisponibile · apasă ↻ pentru reîncercare":"Actualizare indisponibilă · datele anterioare");return;}rows.clear();JSONArray a=result.optJSONArray("items");if(a!=null)for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null)rows.add(x);}loadedDay=wanted;fetchedAt=System.currentTimeMillis();limited=result.optBoolean("limited");filter();});},"sb-match-center").start();
    }
    private static boolean live(JSONObject x){String s=x.optString("state");return "LIVE".equals(s)||"HALFTIME".equals(s);}
    private void filter(){filtered.clear();for(JSONObject x:rows){if(!"ALL".equals(mode)&&!("LIVE".equals(mode)?live(x):mode.equals(x.optString("state"))))continue;String value=(x.optString("fixture")+" "+x.optString("competition")).toLowerCase(Locale.ROOT);if(!query.isEmpty()&&!value.contains(query))continue;filtered.add(x);}if("ALL".equals(mode))filtered.sort((a,b)->{int cmp=Integer.compare(groupOrder(a),groupOrder(b));return cmp!=0?cmp:a.optString("kickoff_utc").compareTo(b.optString("kickoff_utc"));});adapter.notifyDataSetChanged();totalMetric.setText(String.valueOf(rows.size()));newsMetric.setText(String.valueOf(rows.stream().filter(v->v.optBoolean("has_news")).count()));xiMetric.setText(String.valueOf(rows.stream().filter(v->v.optBoolean("has_xi")).count()));status.setText(filtered.size()+" dosare afișate"+(limited?" · listă limitată":"")+(rows.isEmpty()?" · date în așteptare":""));}
    private static String time(String s){try{return CLOCK.format(Instant.parse(s));}catch(Exception e){return "—";}}
    private static String score(JSONObject x){JSONArray a=x.optJSONArray("score");return a!=null&&a.length()==2?a.optInt(0)+" – "+a.optInt(1):"—";}
    private static String state(JSONObject x){String s=x.optString("state",x.optString("status"));switch(s){case "LIVE":return x.isNull("minute")?"LIVE":"LIVE · "+x.optInt("minute")+"′";case "HALFTIME":return "PAUZĂ";case "FINAL":return "FINAL VERIFICAT";case "SCHEDULED":return "PROGRAMAT · "+time(x.optString("kickoff_utc"));case "POSTPONED":return "AMÂNAT";case "CANCELLED":case "CANCELED":return "ANULAT";case "ABANDONED":return "ABANDONAT";case "SUSPENDED":return "SUSPENDAT";default:return x.optJSONArray("score")!=null?"ULTIMA CAPTURĂ · "+time(x.optString("checked_utc")):"STARE NECONFIRMATĂ";}}
    private static String[] teams(String fixture){String[] a=fixture.split("·|\\s+[–—-]\\s+",2);return new String[]{a.length>0?a[0].trim():"Gazde",a.length>1?a[1].trim():"Oaspeți"};}
    private int teamColor(String value,int fallback){try{if(value.matches("#[0-9a-fA-F]{6}"))return Color.parseColor(value);}catch(Exception ignored){}return fallback;}
    private TextView teamBadge(String name,int color){String[] words=name.trim().split("\\s+");String shortName="";for(String w:words)if(!w.isEmpty()&&shortName.length()<2)shortName+=w.substring(0,1).toUpperCase(Locale.ROOT);TextView t=text(shortName.isEmpty()?"•":shortName,12,WHITE,true);t.setGravity(Gravity.CENTER);t.setBackground(shape(color,0x33ffffff,10));return t;}
    private LinearLayout teamRow(String name,String color,String value){LinearLayout r=row();r.addView(teamBadge(name,teamColor(color,0xff35495f)),new LayoutParams(dp(34),dp(34)));TextView n=text(name,14,WHITE,true);n.setPadding(dp(10),0,dp(6),0);r.addView(n,new LayoutParams(0,-2,1));r.addView(text(value,17,WHITE,true));return r;}
    private void tag(LinearLayout row,String label,int tint){TextView v=text(label,10,tint,true);v.setPadding(dp(9),dp(6),dp(9),dp(6));v.setBackground(shape((tint&0x00ffffff)|0x20000000,0,12));LayoutParams p=new LayoutParams(-2,-2);p.setMargins(0,0,dp(6),0);row.addView(v,p);}
    private String group(JSONObject x){return live(x)?"LIVE ACUM":"SCHEDULED".equals(x.optString("state"))?"PROGRAMATE":"FINAL".equals(x.optString("state"))?"REZULTATE CONFIRMATE":"ALTE DOSARE";}
    private int groupOrder(JSONObject x){return live(x)?0:"SCHEDULED".equals(x.optString("state"))?1:"FINAL".equals(x.optString("state"))?2:3;}
    private final class MatchAdapter extends BaseAdapter {
        public int getCount(){return filtered.size();}public JSONObject getItem(int i){return filtered.get(i);}public long getItemId(int i){return getItem(i).optLong("event_id",i);}
        public View getView(int i,View unused,ViewGroup parent){
            JSONObject x=getItem(i);LinearLayout outer=column();outer.setPadding(dp(2),dp(3),dp(2),dp(9));
            if(i==0||!group(x).equals(group(getItem(i-1)))){TextView h=text(group(x),11,0xffaebcd3,true);h.setPadding(dp(4),dp(11),0,dp(10));outer.addView(h);}
            LinearLayout card=column();card.setPadding(dp(13),dp(12),dp(13),dp(13));card.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x22ffffff),gradient(0xff233044,0xff192332,19),null));outer.addView(card,new LayoutParams(-1,-2));
            LinearLayout head=row();TextView league=text(x.optString("competition","Competiție neconfirmată"),11,MUTED,false);head.addView(league,new LayoutParams(0,-2,1));TextView st=text(state(x),10,live(x)?GREEN:MUTED,true);head.addView(st);card.addView(head);gap(card,12);
            String[] teams=teams(x.optString("fixture"));JSONArray sc=x.optJSONArray("score");
            card.addView(teamRow(teams[0],x.optString("home_color"),sc==null?"":String.valueOf(sc.optInt(0))));gap(card,6);card.addView(teamRow(teams[1],x.optString("away_color"),sc==null?"":String.valueOf(sc.optInt(1))));gap(card,12);
            LinearLayout tags=row();if(x.optBoolean("has_news"))tag(tags,x.has("news_count")?x.optInt("news_count")+" ȘTIRI":"ȘTIRI",0xffa9c5ff);if(x.optBoolean("has_xi"))tag(tags,"XI_CONFIRMED".equals(x.optString("xi_evidence"))?"XI CONFIRMAT":"XI ARHIVAT",GREEN);if(x.optBoolean("has_investigation"))tag(tags,"DOSAR",0xffb9b1ee);else if(x.optBoolean("has_research"))tag(tags,"CERCETARE",0xffb9b1ee);if(tags.getChildCount()>0)card.addView(tags);
            return outer;
        }
    }
    boolean back(){if(!detailOpen)return false;detailOpen=false;detailSequence++;detail.removeAllViews();detail.setVisibility(GONE);overview.setVisibility(VISIBLE);enter(overview,-1);load(false);return true;}
    private void openDetail(JSONObject x){if(disposed)return;detailOpen=true;final int request=++detailSequence;overview.setVisibility(GONE);detail.removeAllViews();detail.setVisibility(VISIBLE);enter(detail,1);detail.setPadding(dp(13),dp(10),dp(13),dp(8));TextView back=button("‹  Dosare",()->back());back.setGravity(Gravity.CENTER);detail.addView(back,new LayoutParams(dp(108),dp(42)));gap(detail,9);ScrollView scroll=new ScrollView(owner);LinearLayout body=column();scroll.addView(body);detail.addView(scroll,new LayoutParams(-1,0,1));renderDetailHeader(body,x);
        TextView load=text("Se încarcă fișa sportivă…",12,MUTED,false);body.addView(load);
        String id=x.optString("event_id"),ko=x.optString("kickoff_utc");
        new Thread(()->{JSONObject d=null;try{d=new JSONObject(MainActivity.readHttp(MainActivity.BASE+"/api/mobile/match-center?event_id="+Uri.encode(id)+"&kickoff_utc="+Uri.encode(ko),MainActivity.token(owner),null));}catch(Exception ignored){}final JSONObject result=d;ui.post(()->{if(disposed||!detailOpen||request!=detailSequence)return;body.removeView(load);if(result==null||!result.optBoolean("ok")||!id.equals(result.optString("event_id"))){body.addView(text("Detaliile nu au putut fi confirmate.",13,MUTED,false));return;}body.removeAllViews();JSONObject h=result.optJSONObject("header");JSONObject latest=x;try{latest=new JSONObject(x.toString());if(h!=null){latest.put("state",h.optString("status",x.optString("state")));latest.put("score",h.optJSONArray("score"));latest.put("minute",h.opt("minute"));latest.put("checked_utc",h.opt("checked_utc"));}}catch(Exception ignored){}renderDetailHeader(body,latest);renderNews(body,result.optJSONArray("news"));renderStats(body,result.optJSONObject("stats"));renderLineup(body,result.optJSONObject("lineup"),teams(x.optString("fixture")));});},"sb-match-detail").start();
    }
    private int darken(int color){return Color.rgb((int)(Color.red(color)*.58),(int)(Color.green(color)*.58),(int)(Color.blue(color)*.58));}
    private void renderDetailHeader(LinearLayout body,JSONObject x){
        LinearLayout hero=column();hero.setPadding(dp(18),dp(18),dp(18),dp(18));hero.setBackground(gradient(darken(teamColor(x.optString("home_color"),0xff4a75b5)),darken(teamColor(x.optString("away_color"),0xff645897)),23));
        TextView league=text(x.optString("competition"),12,0xffd5e0ee,true);league.setGravity(Gravity.CENTER);hero.addView(league);gap(hero,17);
        String[] n=teams(x.optString("fixture"));LinearLayout duel=row();for(int i=0;i<2;i++){if(i==1){TextView result=text(score(x),29,WHITE,true);result.setGravity(Gravity.CENTER);result.setFontFeatureSettings("tnum");duel.addView(result,new LayoutParams(0,-2,1.05f));}LinearLayout team=column();team.setGravity(Gravity.CENTER);TextView crest=teamBadge(n[i],teamColor(x.optString(i==0?"home_color":"away_color"),0xff425975));team.addView(crest,new LayoutParams(dp(48),dp(48)));gap(team,8);TextView name=text(n[i],13,WHITE,true);name.setGravity(Gravity.CENTER);team.addView(name);duel.addView(team,new LayoutParams(0,-2,1));}hero.addView(duel);gap(hero,16);
        TextView st=text(state(x),12,live(x)?GREEN:0xffd1deef,true);st.setGravity(Gravity.CENTER);hero.addView(st);body.addView(hero);gap(body,14);
    }
    private LinearLayout section(LinearLayout body,String title){LinearLayout p=column();p.setPadding(dp(13),dp(13),dp(13),dp(13));p.setBackground(shape(0xff182332,0,18));p.addView(text(title,17,WHITE,true));gap(p,12);body.addView(p,new LayoutParams(-1,-2));gap(body,12);return p;}
    private LinearLayout collapsible(LinearLayout body,String title,String subtitle,boolean open){LinearLayout frame=column();frame.setBackground(shape(0xff182332,0,18));frame.setPadding(dp(14),dp(12),dp(14),dp(12));LinearLayout head=row();LinearLayout names=column();names.addView(text(title,16,WHITE,true));gap(names,4);names.addView(text(subtitle,11,MUTED,false));head.addView(names,new LayoutParams(0,-2,1));TextView arrow=text(open?"⌃":"⌄",20,BLUE,true);head.addView(arrow);frame.addView(head);LinearLayout content=column();content.setPadding(0,dp(13),0,0);content.setVisibility(open?VISIBLE:GONE);frame.addView(content);head.setMinimumHeight(dp(44));head.setOnClickListener(v->{boolean expand=content.getVisibility()!=VISIBLE;head.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);if(android.animation.ValueAnimator.areAnimatorsEnabled())android.transition.TransitionManager.beginDelayedTransition(frame,new android.transition.AutoTransition().setDuration(220));content.setVisibility(expand?VISIBLE:GONE);arrow.setText(expand?"⌃":"⌄");});body.addView(frame,new LayoutParams(-1,-2));gap(body,12);return content;}
    private void renderStats(LinearLayout body,JSONObject s){LinearLayout p=collapsible(body,"Statistici","Ultima captură disponibilă",s!=null);if(s==null){p.addView(text("Nu sunt disponibile.",12,MUTED,false));return;}String[][] fields={{"Cornere","corners_home","corners_away"},{"Cartonașe galbene","yellow_home","yellow_away"},{"Cartonașe roșii","red_home","red_away"},{"Șuturi","shots_home","shots_away"},{"Șuturi pe poartă","shots_on_home","shots_on_away"}};boolean any=false;for(String[] f:fields){if(s.isNull(f[1])&&s.isNull(f[2]))continue;any=true;LinearLayout r=row();r.addView(text(s.isNull(f[1])?"—":s.optString(f[1]),14,WHITE,true));TextView label=text(f[0],12,MUTED,false);label.setGravity(Gravity.CENTER);r.addView(label,new LayoutParams(0,-2,1));r.addView(text(s.isNull(f[2])?"—":s.optString(f[2]),14,WHITE,true));p.addView(r);gap(p,8);}if(!any)p.addView(text("Statistici numerice indisponibile.",12,MUTED,false));p.addView(text("Captură: "+time(s.optString("checked_utc"))+" · poate fi întârziată",11,MUTED,false));}
    private void renderLineup(LinearLayout body,JSONObject line,String[] names){JSONObject d=line==null?null:line.optJSONObject("data");LinearLayout p=collapsible(body,"Componențe",d==null?"În așteptare":("XI_CONFIRMED".equals(d.optString("evidence"))?"XI confirmat":"Componență arhivată"),false);if(d==null){p.addView(text("Nu avem un XI arhivat pentru acest meci.",12,MUTED,false));return;}p.addView(text(d.optString("evidence","Componență arhivată")+" · "+time(line.optString("checked_utc")),11,MUTED,false));for(int side=0;side<2;side++){JSONObject q=d.optJSONObject(side==0?"home":"away");JSONArray a=q==null?null:q.optJSONArray("starting_xi");gap(p,10);p.addView(text(names[side],14,BLUE,true));if(a==null||a.length()==0)p.addView(text("XI indisponibil",12,MUTED,false));else for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);String player=o==null?a.optString(i):o.optString("name",o.optString("player","—"));if(!player.isEmpty())p.addView(text(player,12,WHITE,false));}}JSONArray sources=d.optJSONArray("source_urls");if(sources!=null)for(int i=0;i<Math.min(3,sources.length());i++)addSource(p,"Sursa componenței "+(i+1),sources.optString(i));}
    private void renderNews(LinearLayout body,JSONArray news){LinearLayout p=collapsible(body,"Informații sportive",news==null?"0 știri arhivate":news.length()+" știri documentate",news!=null&&news.length()>0);if(news==null||news.length()==0){p.addView(text("Nicio știre verificată arhivată.",12,MUTED,false));return;}for(int i=0;i<news.length();i++){JSONObject n=news.optJSONObject(i);if(n==null)continue;String title=n.optString("title");LinearLayout article=column();article.setPadding(dp(12),dp(11),dp(12),dp(9));article.setBackground(shape(0xff222e40,0,13));for(String label:new String[]{"WATCH","HIGH","CRITICAL","RECONFIRMED"})if(title.startsWith(label+" ·")){TextView flag=text(label,10,0xffbbc9df,true);article.addView(flag);gap(article,5);title=title.substring(label.length()+2).trim();break;}article.addView(text(title,13,WHITE,true));addSource(article,n.optString("source","Sursa"),n.optString("url"));p.addView(article);gap(p,8);}}
    private void addSource(LinearLayout p,String label,String url){if(url==null||!url.startsWith("https://"))return;TextView link=text(label+" ↗",12,BLUE,true);link.setPadding(0,dp(7),0,dp(7));link.setOnClickListener(v->{try{owner.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception ignored){}});p.addView(link);}
}
