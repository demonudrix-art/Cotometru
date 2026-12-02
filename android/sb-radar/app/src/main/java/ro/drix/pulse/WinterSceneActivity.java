package ro.drix.pulse;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.*;
import android.animation.ValueAnimator;

public class WinterSceneActivity extends Activity {
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 @Override public void onCreate(Bundle b){super.onCreate(b);
  Intent i=getIntent();String kind=i.getStringExtra("kind"),title=i.getStringExtra("title"),body=i.getStringExtra("body"),path=i.getStringExtra("path");
  if(kind==null)kind=WinterNotice.GIFT;
  final String target=path!=null&&path.startsWith("/app?")?path:"/app?tab=slip";
  getWindow().setStatusBarColor(0xff102321);getWindow().setNavigationBarColor(0xff102321);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setGravity(Gravity.CENTER);root.setPadding(dp(24),dp(24),dp(24),dp(24));scroll.addView(root,new ScrollView.LayoutParams(-1,-1));
  root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff102321,0xff162b34,0xff10191f}));
  TextView brand=new TextView(this);brand.setText("SB RADAR · CHRISTMAS EDITION");brand.setTextSize(13);brand.setTextColor(0xffc2d7cf);brand.setGravity(Gravity.CENTER);root.addView(brand,new LinearLayout.LayoutParams(-1,-2));
  WinterNotice.Scene scene=new WinterNotice.Scene(this,kind);root.addView(scene,new LinearLayout.LayoutParams(-1,dp(230)));
  TextView h=new TextView(this);h.setText(title==null?"SB Radar":title);h.setTextColor(0xfff3e7d2);h.setTextSize(24);h.setTypeface(Typeface.DEFAULT,Typeface.BOLD);h.setGravity(Gravity.CENTER);root.addView(h,new LinearLayout.LayoutParams(-1,-2));
  TextView detail=new TextView(this);detail.setText(body==null?"":body);detail.setTextSize(16);detail.setTextColor(0xffd9e8e4);detail.setGravity(Gravity.CENTER);detail.setPadding(0,dp(18),0,dp(24));root.addView(detail,new LinearLayout.LayoutParams(-1,-2));
  Button open=new Button(this);open.setText("Vezi detalii");open.setAllCaps(false);root.addView(open,new LinearLayout.LayoutParams(-1,dp(50)));
  open.setOnClickListener(v->{Intent to=new Intent(this,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).setData(Uri.parse(MainActivity.BASE+target));startActivity(to);finish();});
  Button close=new Button(this);close.setText("Închide");close.setAllCaps(false);root.addView(close,new LinearLayout.LayoutParams(-1,dp(48)));close.setOnClickListener(v->finish());
  setContentView(scroll);if(ValueAnimator.areAnimatorsEnabled()){h.setAlpha(0f);h.setTranslationY(dp(8));h.animate().alpha(1).translationY(0).setDuration(380).start();}
 }
}
