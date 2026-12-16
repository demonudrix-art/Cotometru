package ro.drix.pulse;
import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.*;
import java.util.concurrent.TimeUnit;
/** FCM only requests a verified API refresh; it cannot inject a detection or a score. */
public final class DirectRadarWakeWorker extends Worker {
 public DirectRadarWakeWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}
 @NonNull @Override public Result doWork(){
  if(isStopped())return Result.retry();
  if(DirectRadarNotifier.wakeSync(getApplicationContext()))return Result.success();
  return getRunAttemptCount()<5?Result.retry():Result.failure();
 }
 static void enqueue(Context c){
  Constraints constraints=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
  OneTimeWorkRequest request=new OneTimeWorkRequest.Builder(DirectRadarWakeWorker.class).setConstraints(constraints)
   .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,10,TimeUnit.SECONDS).build();
  WorkManager.getInstance(c).enqueueUniqueWork("sb-direct-rest-wake-v1",ExistingWorkPolicy.KEEP,request);
 }
}
