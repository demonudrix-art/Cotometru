package ro.drix.pulse;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.webkit.WebView;
import android.widget.FrameLayout;
import java.util.Calendar;
import java.util.TimeZone;
import org.json.JSONObject;

/** Decorative, noninteractive seasonal overlay for the native Orion screen. */
final class OrionWinterSleigh {
  private final FrameLayout host;
  private final WebView sprite;
  private final View snow;
  private boolean cachedOn=true;
  private String cachedArt="";
  private boolean cached=false;
  private final Handler timer=new Handler(Looper.getMainLooper());
  private ValueAnimator flight;
  private boolean active;
  private int generation;
  private final int width;
  OrionWinterSleigh(FrameLayout host){
    this.host=host;
    Context c=host.getContext();
    float density=c.getResources().getDisplayMetrics().density;
    width=Math.round(240*density);
    sprite=new WebView(c){
      @Override public boolean dispatchTouchEvent(MotionEvent event){return false;}
    };
    sprite.setBackgroundColor(Color.TRANSPARENT);
    sprite.getSettings().setJavaScriptEnabled(false);
    sprite.getSettings().setAllowFileAccess(false);
    sprite.getSettings().setAllowContentAccess(false);
    sprite.getSettings().setBlockNetworkLoads(true);
    sprite.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    sprite.setFocusable(false);
    sprite.setClickable(false);
    FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(width,Math.round(103*density),Gravity.TOP|Gravity.START);
    lp.topMargin=Math.round(52*density);
    snow=new View(c){private final android.graphics.Paint p=new android.graphics.Paint(3);protected void onDraw(android.graphics.Canvas canvas){super.onDraw(canvas);if(!active)return;float density=getResources().getDisplayMetrics().density,w=getWidth(),h=getHeight(),t=(android.os.SystemClock.uptimeMillis()%600000L)/1000f;if(w<=0||h<=0)return;int[] colors={0xffd18b7c,0xffe4c18b,0xff83c4a4,0xffc5e0e8};for(int i=0;i<16;i++){p.setColor(colors[i%4]);p.setAlpha(150);canvas.drawOval(i*w/16+w/32-2*density,3*density,i*w/16+w/32+2*density,9*density,p);}p.setColor(0xffeefaff);for(int i=0;i<18;i++){p.setAlpha(55+(i*29)%120);float x=(i*173.7f*density+(float)Math.sin(t*.6+i)*16*density)%w;float y=(i*93f*density+t*(12+i%5*4)*density)%h;canvas.drawCircle((x+w)%w,y,(1+i%3*.45f)*density,p);}postInvalidateDelayed(45);}};
    snow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);snow.setClickable(false);snow.setVisibility(View.GONE);host.addView(snow,new FrameLayout.LayoutParams(-1,-1));
    host.addView(sprite,lp);
    sprite.setVisibility(View.INVISIBLE);
  }
  private boolean season(){
    Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Europe/Bucharest"));
    return c.get(Calendar.MONTH)==Calendar.DECEMBER||(c.get(Calendar.MONTH)==Calendar.JANUARY&&c.get(Calendar.DAY_OF_MONTH)<=7);
  }
  void setCompact(boolean compact){float density=host.getResources().getDisplayMetrics().density;FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)sprite.getLayoutParams();lp.width=Math.round((compact?58:240)*density);lp.height=Math.round((compact?25:103)*density);lp.topMargin=Math.round((compact?3:52)*density);sprite.setLayoutParams(lp);}
  void capture(WebView source){
    if(source==null||source.getUrl()==null||!source.getUrl().startsWith(MainActivity.BASE+"/app"))return;
    source.evaluateJavascript("(function(){try{var s=document.querySelector('#sbWinterSleigh svg');return {on:localStorage.getItem('sb-radar-winter-v1')!=='off'&&!matchMedia('(prefers-reduced-motion: reduce)').matches,svg:s?s.outerHTML:''}}catch(e){return null}})()",value->{try{JSONObject d=new JSONObject(value);cachedOn=d.optBoolean("on",false);cached=true;String art=d.optString("svg","");if(art.startsWith("<svg")&&art.length()<120000&&!art.contains("<script")&&!art.contains("<foreignObject"))cachedArt=art;if(active&&!cachedOn)stop();}catch(Exception ignored){}});
  }
  void start(WebView source){
    stop();
    if(!season()||!ValueAnimator.areAnimatorsEnabled())return;
    if(source==null||source.getUrl()==null||!source.getUrl().startsWith(MainActivity.BASE+"/app")){startCached();return;}
    final int ticket=++generation;
    source.evaluateJavascript("(function(){try{var s=document.querySelector('#sbWinterSleigh svg');return {on:localStorage.getItem('sb-radar-winter-v1')!=='off'&&!matchMedia('(prefers-reduced-motion: reduce)').matches,svg:s?s.outerHTML:''}}catch(e){return null}})()",value->{
      if(ticket!=generation)return;
      try{JSONObject d=new JSONObject(value);cachedOn=d.optBoolean("on",false);cached=true;String art=d.optString("svg","");if(art.startsWith("<svg")&&art.length()<120000&&!art.contains("<script")&&!art.contains("<foreignObject"))cachedArt=art;}catch(Exception ignored){}
      startCached();
    });
  }
  void startCached(){
    stop();if(!season()||!ValueAnimator.areAnimatorsEnabled()||!cached||!cachedOn)return;
    String art=cachedArt.isEmpty()?"<span style='font-size:42px'>🎅🛷🦌</span>":cachedArt;
    String page="<!doctype html><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; img-src data:; style-src 'unsafe-inline'\"><style>html,body{margin:0;background:transparent;overflow:hidden}svg{display:block;width:100%;height:auto}span{display:block;text-align:center}</style>"+art;
    sprite.loadDataWithBaseURL(null,page,"text/html","UTF-8",null);
    active=true;snow.setVisibility(View.VISIBLE);snow.bringToFront();snow.invalidate();sprite.bringToFront();timer.postDelayed(next,1000);
  }
  private final Runnable next=new Runnable(){
    @Override public void run(){
      if(!active||!season()||!ValueAnimator.areAnimatorsEnabled())return;
      int end=host.getWidth();
      if(end<=0){timer.postDelayed(this,500);return;}
      sprite.setTranslationX(-width);sprite.setVisibility(View.VISIBLE);
      flight=ValueAnimator.ofFloat(-width,end+10);
      flight.setDuration(9000);flight.setInterpolator(new LinearInterpolator());
      flight.addUpdateListener(a->sprite.setTranslationX((Float)a.getAnimatedValue()));
      flight.addListener(new android.animation.AnimatorListenerAdapter(){
        @Override public void onAnimationEnd(android.animation.Animator a){
          sprite.setVisibility(View.INVISIBLE);
          if(active)timer.postDelayed(next,18000);
        }
      });
      flight.start();
    }
  };
  void stop(){
    ++generation;active=false;timer.removeCallbacksAndMessages(null);
    if(flight!=null){flight.cancel();flight=null;}
    sprite.setVisibility(View.INVISIBLE);snow.setVisibility(View.GONE);
  }
  void destroy(){stop();host.removeView(snow);host.removeView(sprite);sprite.destroy();}
}
