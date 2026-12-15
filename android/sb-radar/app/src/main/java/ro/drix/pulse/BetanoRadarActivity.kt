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
internal suspend fun betanoRead(path:String,token:String):JSONObject=withContext(Dispatchers.IO){
    check(token.isNotBlank()){ "Autorizare necesară" }
    val c=URL("https://betano-radar-mobile-v1.drix-beast-xray.workers.dev"+path).openConnection() as HttpURLConnection
    try{
        c.instanceFollowRedirects=false;c.requestMethod="GET";c.connectTimeout=10000;c.readTimeout=10000
        c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Accept","application/json")
        check(c.responseCode==200){"HTTP "+c.responseCode}
        val bytes=c.inputStream.use{it.readBytes()};check(bytes.size<=8000000){"Date prea mari"}
        JSONObject(bytes.toString(Charsets.UTF_8)).also{check(it.optString("source")=="TOTALCORNER"&&it.optString("operator")=="Betano"){"Sursă nevalidă"}}
    }finally{c.disconnect()}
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
