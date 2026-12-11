package ro.drix.pulse;
import android.app.NotificationManager;
import android.content.Context;

/** Retired external-only module: remove old notifications and cached surface state. */
final class ExternalExtremeNotifier {
  private static final String CHANNEL="sb_external_extreme_editorial_v1";
  static void clearRetired(Context ctx) {
    NotificationManager nm=ctx.getSystemService(NotificationManager.class);
    if(nm!=null){
      for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications()){
        if(n.getNotification()!=null&&CHANNEL.equals(n.getNotification().getChannelId()))nm.cancel(n.getTag(),n.getId());
      }
      nm.deleteNotificationChannel(CHANNEL);
    }
    SmartRadar.p(ctx).edit().remove("externalRows").remove("externalAt").apply();
    SportsMatchWidget.refresh(ctx);
    RadarSurface.publish(ctx);
  }
}
