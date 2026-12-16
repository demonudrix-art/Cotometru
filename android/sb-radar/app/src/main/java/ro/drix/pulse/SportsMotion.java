package ro.drix.pulse;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/** Bounded, memory-only transition cover. No new requests or persistence. */
final class SportsMotion {
  private final Context ctx;
  private final FrameLayout host;
  private final Handler timer=new Handler(Looper.getMainLooper());
  private ImageView cover;
  private View animated;
  private int direction=1;
  private final Runnable timeout=()->{clear();};
  static final String WEB_SCRIPT="(function(){try{\nif(window.__sbMotionRC4)return;window.__sbMotionRC4=true;\nif(new URLSearchParams(location.search).has('event_id'))document.documentElement.classList.add('sb-rc62-match');\nconst reduced=matchMedia('(prefers-reduced-motion: reduce)');\nconst style=document.createElement('style');style.id='sb-motion-rc4';\nstyle.textContent=`\nhtml.sb-rc62-match .sports-back,html.sb-rc62-match .sports-bottom{border:1px solid #ffffff12!important;border-radius:13px!important;font-weight:650!important}\nhtml.sb-rc62-match .ct-cmd-tabs{border-radius:14px!important;padding:4px!important;gap:4px!important;background:#101b28!important}\nhtml.sb-rc62-match .ct-cmd-tabs button{border-radius:10px!important;min-height:42px!important}\nhtml.sb-rc62-match .ct-cmd-pane{scroll-margin-top:12px}\n@media (prefers-reduced-motion:no-preference){\n .sb-sports .sports-navrow,.sb-sports .sports-back,.sb-sports .sports-bottom,.sb-sports .cr-open,.sb-sports .nf-action,.sb-sports .ct-cmd-tabs button {transition:transform 150ms cubic-bezier(.2,.8,.2,1),filter 150ms ease!important;will-change: auto}\n .sb-sports .sports-navrow:active,.sb-sports .cr-open:active,.sb-sports .nf-action:active{transform:scale(.965)!important;filter:brightness(1.13)}\n .sb-sports .ct-cmd-pane.sports-enter{animation:sbRC4Forward 350ms cubic-bezier(.18,.83,.2,1) both!important}\n .sb-sports .ct-cmd-pane.sports-enter[data-motion=back]{animation-name:sbRC4Back!important}\n .sb-sports .ct-cmd-pane.sports-enter[data-motion=tab]{animation-name:sbRC4Tab!important}\n @keyframes sbRC4Forward{from{opacity:.42;transform:translate3d(38px,0,0) scale(.985)}to{opacity:1;transform:translate3d(0,0,0) scale(1)}}\n @keyframes sbRC4Back{from{opacity:.6;transform:translate3d(-26px,0,0) scale(.99)}to{opacity:1;transform:translate3d(0,0,0) scale(1)}}\n @keyframes sbRC4Tab{from{opacity:.64;transform:translate3d(0,9px,0)}to{opacity:1;transform:translate3d(0,0,0)}}\n .sb-sheet:not(.sb-sheet-closing){animation:sbRC4Sheet 360ms cubic-bezier(.16,.85,.25,1) both!important}\n @keyframes sbRC4Sheet{from{opacity:.35;transform:translate3d(0,38px,0) scale(.955)}to{opacity:1;transform:translate3d(0,0,0) scale(1)}}\n .sb-sheet.sb-sheet-closing{animation:sbRC4SheetOut 175ms cubic-bezier(.4,0,1,1) both!important}\n @keyframes sbRC4SheetOut{to{opacity:0;transform:translate3d(0,24px,0) scale(.97)}}\n}\n`;document.head.appendChild(style);\nconst visibleTab=()=>Array.from(document.querySelectorAll('[id^=\"tab-\"]')).find(e=>e.classList.contains('active')&&!e.hidden);\nlet last=visibleTab(),pending=false;\nconst sync=()=>{pending=false;const next=visibleTab();if(next&&next!==last&&!reduced.matches){next.animate([{opacity:.55,transform:'translateY(8px)'},{opacity:1,transform:'translateY(0)'}],{duration:270,easing:'cubic-bezier(.18,.83,.2,1)'})}last=next};\nconst observe=new MutationObserver(()=>{if(!pending){pending=true;requestAnimationFrame(sync)}});\ndocument.querySelectorAll('[id^=\"tab-\"]').forEach(e=>observe.observe(e,{attributes:true,attributeFilter:['class','hidden']}));\ndocument.addEventListener('click',e=>{\n const b=e.target.closest?.('.sports-back,.sports-bottom');\n if(!b||document.querySelector('.sb-sheet')||!window.DrixNative||typeof DrixNative.sportsHome!=='function')return;\n if(!new URLSearchParams(location.search).has('section'))return;\n // Original click handler navigates back immediately; native home handoff is opt-in in Java.\n setTimeout(()=>{try{DrixNative.sportsHome()}catch(_){}},0);\n},true);\n\ndocument.addEventListener('contextmenu',e=>{try{if(!window.DrixNative||typeof DrixNative.sportsMatch!=='function')return;const a=e.target.closest?.('a[href]');if(!a)return;const u=new URL(a.href,location.href),id=u.searchParams.get('event_id');if(u.origin!==location.origin||u.pathname!=='/app'||u.searchParams.get('cutremur')!=='1'||!id||!/^\\d{1,16}$/.test(id))return;e.preventDefault();DrixNative.sportsMatch(id,id);}catch(_){}},true);\n\nconst addPro=()=>{try{const bar=document.querySelector('.sb-sheet-bar');if(!bar||bar.querySelector('.sb-pro-chart'))return;const btn=document.createElement('button');btn.className='sb-pro-chart';btn.type='button';btn.textContent='Grafic Pro';btn.style.cssText='grid-column:1/-1;border:1px solid #518e86;border-radius:10px;padding:8px;color:#a6e9d8;background:#203e40;font-weight:700';btn.onclick=()=>{const f=document.querySelector('.sb-sheet-frame');if(!f)return;const u=new URL(f.src,location.href),id=u.searchParams.get('event_id');if(u.origin===location.origin&&u.pathname==='/app'&&u.searchParams.get('cutremur')==='1'&&id&&/^\\d{1,16}$/.test(id)&&window.DrixNative)DrixNative.sportsMatch(id,id);};bar.append(btn);}catch(_){}};\nnew MutationObserver(addPro).observe(document.body,{childList:true,subtree:true});addPro();\n}catch(_){}})();";
  static final String PREMIUM_ACCOUNT_SCRIPT="(function(){try{if(document.getElementById('sb-account-premium-rc113'))return;const style=document.createElement('style');style.id='sb-account-premium-rc113';style.textContent=\"body #roi.screen,body #profile.screen{font-family:Roboto,Arial,sans-serif!important;color:#f6f8fc!important;padding-inline:14px!important;font-variant-numeric:tabular-nums}\\nbody #roi.screen h2,body #profile.screen h2{font-family:Roboto,Arial,sans-serif!important;font-weight:700!important;letter-spacing:-.3px!important;font-size:25px!important;line-height:1.2}\\nbody #profile.screen .profile-hero h2{font-size:20px!important}\\nbody #roi.screen .panel,body #profile.screen .profile-form,body #profile.screen .profile-hero,body #roi.screen .sb-roi-summary,body #profile.screen details{background:linear-gradient(145deg,#192331,#111a26)!important;border:1px solid #ffffff15!important;border-radius:20px!important;padding:14px!important;box-shadow:none!important;margin-bottom:10px!important}\\nbody #roi.screen .kpis{gap:8px!important}\\nbody #roi.screen .kpi{min-width:0!important;background:#101a27!important;border-radius:12px!important;border:1px solid #ffffff0f!important;padding:11px!important;box-shadow:none!important}\\nbody #roi.screen .kpi strong{font:700 20px/1.3 Roboto,Arial,sans-serif!important;overflow-wrap:anywhere;letter-spacing:0!important}\\nbody #roi.screen .roiHuge{font:700 30px/1.2 Roboto,Arial,sans-serif!important;letter-spacing:0!important;overflow-wrap:anywhere}\\nbody #roi.screen .sub,body #profile.screen .sub,body #roi.screen .kpi small,body #profile.screen label{font-size:12px!important;line-height:1.5!important;color:#b7c4d4!important}\\nbody #roi.screen .sb-native-eyebrow,body #profile.screen .sb-native-eyebrow{font-size:11px!important;letter-spacing:.1px!important;color:#b7c4d4!important}\\nbody #profile.screen h3{font:700 17px/1.4 Roboto,Arial,sans-serif!important;letter-spacing:0!important}\\nbody #profile.screen input,body #profile.screen select{background:#101a27!important;color:#f6f8fc!important;border:1px solid #ffffff20!important;border-radius:12px!important;min-height:44px!important;font-size:14px!important;box-sizing:border-box}\\nbody #profile.screen .action{border-radius:12px!important;min-height:44px!important;font-family:Roboto,Arial,sans-serif!important;font-size:13px!important;font-weight:600!important;letter-spacing:0!important}\\nbody #profile.screen .profile-field{padding-block:10px!important;gap:8px!important;border-bottom:1px solid #ffffff0c!important}\\nbody #profile.screen .profile-field strong{overflow-wrap:anywhere;min-width:0}\\nbody #profile.screen summary{padding-block:6px;min-height:32px;font-size:13px!important}\\n@media(max-width:360px){body #profile.screen .two{grid-template-columns:1fr!important}}\\n@media(prefers-reduced-motion:no-preference){body #profile.screen .action,body #roi.screen button{transition:transform 150ms cubic-bezier(.18,.83,.2,1)}body #profile.screen .action:active,body #roi.screen button:active{transform:scale(.98)}}\\n@media(prefers-reduced-motion:reduce){body #roi.screen,body #profile.screen,body #roi.screen *,body #profile.screen *{animation-duration:0s!important;transition-duration:0s!important}}\";document.head.appendChild(style);}catch(e){}})();";
  SportsMotion(Context ctx,FrameLayout host){this.ctx=ctx;this.host=host;}
  static boolean enabled(Context c){
    try{return Build.VERSION.SDK_INT>=26?ValueAnimator.areAnimatorsEnabled():Settings.Global.getFloat(c.getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f;}catch(Exception e){return true;}
  }
  private float dp(float v){return v*ctx.getResources().getDisplayMetrics().density;}
  void begin(View source,int dir){
    if(source==null||!source.isShown()||source.getWidth()<=0||source.getHeight()<=0||!enabled(ctx))return;
    clear();direction=dir<0?-1:1;
    try{
      int w=source.getWidth(),h=source.getHeight();
      float scale=Math.min(1f,Math.min(720f/w,1280f/h));
      Bitmap bitmap=Bitmap.createBitmap(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)),Bitmap.Config.ARGB_8888);
      Canvas c=new Canvas(bitmap);c.scale(scale,scale);source.draw(c);
      cover=new ImageView(ctx);cover.setImageBitmap(bitmap);cover.setScaleType(ImageView.ScaleType.FIT_XY);
      cover.setContentDescription(null);cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      cover.setClickable(true);
      host.addView(cover,new FrameLayout.LayoutParams(-1,-1));raiseCover();
      timer.postDelayed(timeout,1100);
    }catch(RuntimeException|OutOfMemoryError e){clear();}
  }
  void raiseCover(){if(cover!=null)cover.bringToFront();}
  void reveal(View next){
    if(cover==null||next==null||!next.isShown())return;
    timer.removeCallbacks(timeout);
    if(!enabled(ctx)){clear();return;}
    final ImageView old=cover;cover=null;
    old.setClickable(false);
    animated=next;next.animate().cancel();
    next.setTranslationX(dp(24)*direction);next.setAlpha(.92f);
    next.animate().translationX(0).alpha(1).setDuration(280)
      .setInterpolator(new PathInterpolator(.18f,.83f,.2f,1f)).withEndAction(()->{if(animated==next)animated=null;}).start();
    old.animate().translationX(-dp(22)*direction).alpha(0).setDuration(260)
      .setInterpolator(new PathInterpolator(.2f,.7f,.3f,1f)).withEndAction(()->remove(old)).start();
  }
  private void remove(ImageView old){
    old.setImageDrawable(null);
    if(old.getParent()==host)host.removeView(old);
  }
  void clear(){
    timer.removeCallbacks(timeout);
    if(cover!=null){ImageView old=cover;cover=null;old.animate().cancel();remove(old);}
    if(animated!=null){animated.animate().cancel();animated.setTranslationX(0);animated.setAlpha(1);animated=null;}
  }
  static void press(View view,int action){
    if(!enabled(view.getContext()))return;
    if(action==MotionEvent.ACTION_DOWN)view.animate().scaleX(.98f).scaleY(.98f).setDuration(85).start();
    else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)view.animate().scaleX(1).scaleY(1).setDuration(180).setInterpolator(new PathInterpolator(.18f,.83f,.2f,1f)).start();
  }
}
