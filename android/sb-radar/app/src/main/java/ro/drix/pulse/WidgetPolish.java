package ro.drix.pulse;
import android.content.*;
import android.graphics.*;
import org.json.*;
import java.util.*;

final class WidgetPolish {
 static final String HISTORY="widget_quote_history_v1",KEY="widget_quote_identity_v1";
 static final int[] COLORS={0xff80dfc3,0xffffcf85,0xffa4c4fa};
 static String identity(JSONObject r){return r==null?"":r.optString("id")+"|"+r.optString("kickoff");}
 static void record(Context c,SharedPreferences.Editor editor,JSONObject r){
   try{
     if(r==null){editor.remove(HISTORY).remove(KEY);return;}
     String key=identity(r);long t=RadarSurface.time(r.optString("quoteTime"));
     if(t<=0||RadarSurface.time(r.optString("kickoff"))<=0)return;
     double[] q={r.optDouble("current1"),r.optDouble("currentx"),r.optDouble("current2")};
     for(double v:q)if(!Double.isFinite(v)||v<=1)return;
     SharedPreferences p=RadarSurface.prefs(c);
     JSONArray old=key.equals(p.getString(KEY,""))?new JSONArray(p.getString(HISTORY,"[]")):new JSONArray();
     java.util.TreeMap<Long,JSONArray> samples=new java.util.TreeMap<>();
     long cutoff=System.currentTimeMillis()-24*3600000L;
     for(int i=0;i<old.length();i++){JSONArray a=old.optJSONArray(i);if(a!=null&&a.length()==4&&a.optLong(0)>cutoff)samples.put(a.optLong(0),a);}
     samples.put(t,new JSONArray().put(t).put(q[0]).put(q[1]).put(q[2]));
     while(samples.size()>32)samples.pollFirstEntry();
     JSONArray out=new JSONArray();for(JSONArray a:samples.values())out.put(a);
     editor.putString(KEY,key).putString(HISTORY,out.toString());
   }catch(Exception ignored){}
 }
 static String fmt(double v){return Double.isFinite(v)&&v>1?String.format(Locale.forLanguageTag("ro-RO"),"%.2f",v):"—";}
 static String prices(JSONObject r){return "1 "+fmt(r.optDouble("current1"))+"   X "+fmt(r.optDouble("currentx"))+"   2 "+fmt(r.optDouble("current2"));}
 static Bitmap ring(Context c,String label,int progress){
   Bitmap b=Bitmap.createBitmap(216,216,Bitmap.Config.ARGB_8888);Canvas cv=new Canvas(b);Paint p=new Paint(3);
   RectF oval=new RectF(15,15,201,201);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(12);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0x407ce3cd);cv.drawArc(oval,-90,360,false,p);
   p.setShader(new SweepGradient(108,108,new int[]{0xffa5f2d9,0xff4c9f96,0xffa5f2d9},null));
   cv.drawArc(oval,-90,360*Math.max(0,Math.min(100,progress))/100f,false,p);p.setShader(null);
   p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));p.setColor(0xffe6fff6);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(label.length()>6?38:45);
   cv.drawText(label,108,116,p);p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(20);p.setColor(0xffb7d4d7);cv.drawText("MIȘCARE",108,145,p);
   return b;
 }
 static Bitmap spark(Context c,JSONObject top){
   try{
     SharedPreferences p=RadarSurface.prefs(c);if(!identity(top).equals(p.getString(KEY,"")))return null;
     JSONArray a=new JSONArray(p.getString(HISTORY,"[]"));if(a.length()<2)return null;
     long first=a.getJSONArray(0).getLong(0),last=a.getJSONArray(a.length()-1).getLong(0);if(last<=first)return null;
     double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
     for(int i=0;i<a.length();i++)for(int k=1;k<=3;k++){double v=a.getJSONArray(i).getDouble(k);min=Math.min(min,v);max=Math.max(max,v);}
     double pad=Math.max(.025,(max-min)*.09);min-=pad;max+=pad;
     Bitmap b=Bitmap.createBitmap(480,96,Bitmap.Config.ARGB_8888);Canvas cv=new Canvas(b);Paint paint=new Paint(3);
     paint.setColor(0x32ffffff);paint.setStrokeWidth(1);cv.drawLine(4,48,476,48,paint);
     for(int k=1;k<=3;k++){
       Path path=new Path();
       for(int i=0;i<a.length();i++){JSONArray r=a.getJSONArray(i);float x=5+470*(float)((r.getLong(0)-first)/(double)(last-first));float y=5+86*(float)((max-r.getDouble(k))/(max-min));if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}
       paint.setColor(COLORS[k-1]);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(4);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);cv.drawPath(path,paint);
     }
     return b;
   }catch(Exception e){return null;}
 }
}