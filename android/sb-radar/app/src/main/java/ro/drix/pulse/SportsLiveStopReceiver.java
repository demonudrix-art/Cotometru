package ro.drix.pulse;
import android.content.*;
public class SportsLiveStopReceiver extends BroadcastReceiver{
 @Override public void onReceive(Context c,Intent i){RadarSurface.setEnabled(c,false);SportsLive.stop(c);}
}