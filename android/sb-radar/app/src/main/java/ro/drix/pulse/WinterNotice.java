package ro.drix.pulse;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.view.View;
import java.util.Calendar;
import java.util.TimeZone;

final class WinterNotice {
 static final String GIFT="gift", SANTA="santa", GRINCH="grinch";
 static boolean active(){Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Europe/Bucharest"));int m=c.get(Calendar.MONTH),d=c.get(Calendar.DAY_OF_MONTH);return m==Calendar.DECEMBER||(m==Calendar.JANUARY&&d<=7);}
 static String title(String kind,String original){return !active()?original:(GIFT.equals(kind)?"🎁 "+original:SANTA.equals(kind)?"🎅 Moș Crăciun · "+original:"💚 Grinch · "+original);}
 static Notification.Builder decorate(Notification.Builder b,String kind){if(active())b.setLargeIcon(icon(kind));return b;}
 static PendingIntent open(Context c,int id,String path,String title,String body,String kind,PendingIntent fallback){
  if(!active())return fallback;
  Intent i=new Intent(c,WinterSceneActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  i.putExtra("path",path);i.putExtra("title",title);i.putExtra("body",body);i.putExtra("kind",kind);i.putExtra("notification_id",id);
  return PendingIntent.getActivity(c,id+700000,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
 }
 static Bitmap icon(String kind){Bitmap b=Bitmap.createBitmap(160,160,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);Paint p=new Paint(3);p.setColor(0xff17302f);c.drawRoundRect(0,0,160,160,32,32,p);c.translate(16,16);c.scale(1.28f,1.28f);draw(c,p,kind,0);return b;}
 private static void color(Paint p,int v){p.setColor(v);p.setStyle(Paint.Style.FILL);}
 private static void round(Canvas c,Paint p,float l,float t,float r,float b,float rad,int color){color(p,color);c.drawRoundRect(l,t,r,b,rad,rad,p);}
 private static void circle(Canvas c,Paint p,float x,float y,float r,int color){color(p,color);c.drawCircle(x,y,r,p);}
 static void draw(Canvas c,Paint p,String kind,float motion){
  final int gold=0xffefc475,red=0xffc7434c,cream=0xfffff4df,green=0xff89bd63;
  if(GIFT.equals(kind)){
   round(c,p,16,42,84,86,8,red);round(c,p,43,42,57,86,2,gold);
   c.save();c.translate(0,-motion*12);round(c,p,10,31,90,47,5,0xffe26b62);round(c,p,43,31,57,47,2,gold);
   color(p,gold);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5);c.drawOval(24,16,50,32,p);c.drawOval(50,16,76,32,p);p.setStyle(Paint.Style.FILL);c.restore();
  } else {
   boolean santa=SANTA.equals(kind);int skin=santa?0xffefbc98:green;
   circle(c,p,50,55,33,skin);circle(c,p,20,55,7,skin);circle(c,p,80,55,7,skin);
   if(santa){for(int i=0;i<5;i++)circle(c,p,27+i*11,73,13,cream);circle(c,p,50,84,17,cream);}
   Path cap=new Path();cap.moveTo(15,35);cap.quadTo(24,2,68,7);cap.quadTo(80,9,83,32);cap.close();color(p,red);c.drawPath(cap,p);circle(c,p,76,12,9,cream);round(c,p,15,28,85,40,6,cream);
   circle(c,p,39,52,4,0xff14231f);circle(c,p,61,52,4,0xff14231f);
   if(!santa){color(p,0xff294425);p.setStrokeWidth(4);p.setStrokeCap(Paint.Cap.ROUND);c.drawLine(30,44,43,48,p);c.drawLine(70,44,57,48,p);}
   circle(c,p,50,61,5,santa?0xffdd8f83:0xff6ba449);
   color(p,0xff314238);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);c.drawArc(38,60,62,75,15,150,false,p);p.setStyle(Paint.Style.FILL);
  }
 }
 static class Scene extends View {
  final String kind;final Paint p=new Paint(3);final long start=android.os.SystemClock.uptimeMillis();final boolean animate=ValueAnimator.areAnimatorsEnabled();
  Scene(Context c,String kind){super(c);this.kind=kind;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
  @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;float t=animate?(android.os.SystemClock.uptimeMillis()-start)/1000f:0;
   float s=Math.min(w,h)*.82f/100f;float cx=w/2,cy=h/2;
   for(int i=0;i<24;i++){float x=(i*73%101)/100f*w;float y=((i*43%113)/113f*h+t*(9+i%4*3))%h;circle(c,p,x,y,1.3f+(i%4)*.7f,0x88e9f8ff);}
   c.save();c.translate(cx,cy);float pulse=1f+(float)Math.sin(t*2.2)*.025f;c.scale(s*pulse,s*pulse);c.translate(-50,-50);
   WinterNotice.draw(c,p,kind,animate?(float)(.5+.5*Math.sin(t*2)):0);c.restore();if(animate&&isShown()&&t<12)postInvalidateDelayed(33);
  }
 }
}
