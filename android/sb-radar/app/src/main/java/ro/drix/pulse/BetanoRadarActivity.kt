package ro.drix.pulse
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
private suspend fun betanoHttp(path:String,token:String,expected:String):JSONObject=withContext(Dispatchers.IO){
    check(token.isNotBlank()){ "Autorizare necesară" }
    val c=URL("https://betano-radar-mobile-v1.drix-beast-xray.workers.dev"+path).openConnection() as HttpURLConnection
    try{
        c.instanceFollowRedirects=false;c.requestMethod="GET";c.connectTimeout=10000;c.readTimeout=10000
        c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Accept","application/json")
        check(c.responseCode==200){"HTTP "+c.responseCode}
        val bytes=c.inputStream.use{it.readBytes()};check(bytes.size<=8000000){"Date prea mari"}
        JSONObject(bytes.toString(Charsets.UTF_8)).also{check(it.optString("source")==expected&&it.optString("operator")=="Betano"){"Sursă nevalidă"}}
    }finally{c.disconnect()}
}
// The existing operator and archive remain available; CZ is an explicitly marked observational fallback.
internal suspend fun betanoRead(path:String,token:String):JSONObject {
    if(path.startsWith("/mobile/v1/history?event_id=cz-")){
        val id=path.substringAfter("event_id=")
        check(Regex("cz-[0-9]{1,15}").matches(id)){"ID Betano CZ invalid"}
        return betanoHttp("/mobile/v1/tipbot?view=history&event_id="+id,token,"TIPBOT")
    }
    val fallback=when {
        path=="/mobile/v1/compare" -> "/mobile/v1/tipbot?compare=1"
        path=="/mobile/v1/overview" -> "/mobile/v1/tipbot?view=overview"
        path.startsWith("/mobile/v1/ranking?mode=current&") -> "/mobile/v1/tipbot"
        else -> null
    }
    var primary:JSONObject?=null
    var failure:Exception?=null
    try{primary=betanoHttp(path,token,"TOTALCORNER")}
    catch(e:kotlinx.coroutines.CancellationException){throw e}
    catch(e:Exception){failure=e}
    if(fallback!=null&&primary?.optBoolean("production_active")!=true&&primary?.optBoolean("trial_active")!=true){
        try{
            val alt=betanoHttp(fallback,token,"TIPBOT")
            if(alt.optBoolean("active")){
                if(path.startsWith("/mobile/v1/ranking")){
                    alt.put("archive_rows",primary?.optJSONArray("archive_rows")?:org.json.JSONArray())
                    val c=alt.optJSONObject("coverage")
                    val old=primary?.optJSONObject("coverage")
                    c?.put("archive_ranked",old?.optInt("archive_ranked")?:0)
                    c?.put("archive_reversed",old?.optInt("archive_reversed")?:0)
                }
                if(path=="/mobile/v1/overview"){
                    // Keep legacy archived observations; the distinct CZ IDs never enter the legacy detector.
                    val all=org.json.JSONArray()
                    for(src in listOf(primary?.optJSONArray("points"),alt.optJSONArray("points"))){
                        if(src!=null)for(i in 0 until src.length()){val p=src.optJSONObject(i)?:continue;if(p.optString("source")!="TIPBOT")p.put("archive_only",true);p.put("alert_eligible",false);all.put(p)}
                    }
                    alt.put("points",all)
                    alt.put("total",all.length())
                }
                return alt
            }
        }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){if(failure==null)failure=e}
    }
    return primary?:throw (failure?:IllegalStateException("Date Betano indisponibile"))
}
class BetanoRadarActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        val section=intent.getStringExtra("section").orEmpty()
        setContent{
            MaterialTheme(colorScheme=darkColorScheme(primary=SportsVisual.green,background=SportsVisual.bg,surface=SportsVisual.panel,onSurface=SportsVisual.text)){
                Surface(Modifier.fillMaxSize(),color=SportsVisual.bg,contentColor=SportsVisual.text){BetanoNativeSection(this,section)}
            }
        }
    }
}
