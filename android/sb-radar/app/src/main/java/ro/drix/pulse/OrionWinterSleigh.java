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
    host.addView(sprite,lp);
    sprite.setVisibility(View.INVISIBLE);
  }
  private boolean season(){
    Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Europe/Bucharest"));
    return c.get(Calendar.MONTH)==Calendar.DECEMBER||(c.get(Calendar.MONTH)==Calendar.JANUARY&&c.get(Calendar.DAY_OF_MONTH)<=7);
  }
  void start(WebView source){
    stop();
    if(!season()||!ValueAnimator.areAnimatorsEnabled())return;
    final int ticket=++generation;
    // Read the same seasonal preference and reuse the artwork already displayed
    // by the trusted SB Radar page. No tokens or additional fetches.
    source.evaluateJavascript("(function(){try{var s=document.querySelector('#sbWinterSleigh svg');return {on:localStorage.getItem('sb-radar-winter-v1')!=='off'&&!matchMedia('(prefers-reduced-motion: reduce)').matches,svg:s?s.outerHTML:''}}catch(e){return {on:false,svg:''}}})()",value->{
      if(ticket!=generation)return;
      try{
        JSONObject data=new JSONObject(value);
        if(!data.optBoolean("on",false))return;
        String art=data.optString("svg","");
        if(!art.startsWith("<svg")||art.length()>120000||art.contains("<script")||art.contains("<foreignObject"))art="<span style='font-size:42px'>🎅🛷🦌</span>";
        String page="<!doctype html><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; img-src data:; style-src 'unsafe-inline'\"><style>html,body{margin:0;background:transparent;overflow:hidden}svg{display:block;width:100%;height:auto}span{display:block;text-align:center}</style>"+art;
        sprite.loadDataWithBaseURL(null,page,"text/html","UTF-8",null);
        active=true; sprite.bringToFront();timer.postDelayed(next,1000);
      }catch(Exception ignored){}
    });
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
    sprite.setVisibility(View.INVISIBLE);
  }
  void destroy(){stop();host.removeView(sprite);sprite.destroy();}
}
