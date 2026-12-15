package ro.drix.pulse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private const val BetanoHost="https://betano-radar-mobile-v1.drix-beast-xray.workers.dev"
private val Orange=Color(0xFFFFAB61)
private val Bg=Color(0xFF0D1420)
private val CardBg=Color(0xFF192333)
private val Muted=Color(0xFF9AABBE)
private val Green=Color(0xFF66D9B6)
private val Blue=Color(0xFF84B6FF)
private fun JSONArray?.objects():List<JSONObject> = if(this==null) emptyList() else (0 until length()).mapNotNull{optJSONObject(it)}
private fun JSONObject.str(k:String)=if(isNull(k)) "" else optString(k)
private fun fmt(n:Double)=if(n.isFinite()) String.format(Locale.US,"%.2f",n) else "—"
private suspend fun betanoRead(path:String,token:String):JSONObject=withContext(Dispatchers.IO){
    check(token.isNotBlank()){ "Autorizare necesară" }
    val c=URL(BetanoHost+path).openConnection() as HttpURLConnection
    try{
        c.instanceFollowRedirects=false;c.requestMethod="GET";c.connectTimeout=10000;c.readTimeout=10000
        c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Accept","application/json")
        check(c.responseCode==200){"HTTP "+c.responseCode}
        val bytes=c.inputStream.use{it.readBytes()};check(bytes.size<=2000000){"Date prea mari"}
        JSONObject(bytes.toString(Charsets.UTF_8)).also{check(it.optString("source")=="TOTALCORNER"&&it.optString("operator")=="Betano"){"Sursă nevalidă"}}
    }finally{c.disconnect()}
}
class BetanoRadarActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setContent{
            MaterialTheme(colorScheme=darkColorScheme(primary=Orange,background=Bg,surface=CardBg)){
                Surface(Modifier.fillMaxSize(),color=Bg){BetanoScreen(this)}
            }
        }
    }
}
@Composable private fun BetanoScreen(activity:BetanoRadarActivity){
    var overview by remember{mutableStateOf<JSONObject?>(null)}
    var history by remember{mutableStateOf<JSONObject?>(null)}
    var selected by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    var historyError by remember{mutableStateOf("")}
    var rev by remember{mutableIntStateOf(0)}
    val token=MainActivity.token(activity)
    BackHandler(selected.isNotEmpty()){selected="";history=null;historyError=""}
    LaunchedEffect(rev){
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
            while(true){
                try{overview=betanoRead("/mobile/v1/overview",token);error=""}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Backend indisponibil"}
                delay(30000)
            }
        }
    }
    LaunchedEffect(selected,rev){
        history=null;historyError=""
        if(selected.isNotEmpty())try{
            history=betanoRead("/mobile/v1/history?event_id="+android.net.Uri.encode(selected),token)
        }catch(e:CancellationException){throw e}catch(e:Exception){historyError=e.message?:"Istoric indisponibil"}
    }
    val data=overview
    val isActive=data?.optString("mode")=="SHADOW_ACTIVE"&&error.isBlank()
    Column(Modifier.fillMaxSize().padding(12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            TextButton(onClick={if(selected.isNotEmpty())selected="" else activity.finish()}){Text("‹ Înapoi")}
            Spacer(Modifier.weight(1f));Text("BETANO",color=Orange,fontSize=20.sp,fontWeight=FontWeight.Bold)
            Spacer(Modifier.weight(1f));TextButton(onClick={rev++}){Text("↻")}
        }
        Text(if(isActive)"SHADOW · colectare activă" else "TRIAL / OFFLINE · fără alerte",color=if(isActive)Green else Orange,fontSize=12.sp)
        Text("TotalCorner · regiune nespecificată · 1X2 pre-match",fontSize=11.sp,color=Muted)
        if(error.isNotBlank())Text(error,color=Orange,fontSize=12.sp)
        if(selected.isNotEmpty()){
            val detail=history
            if(historyError.isNotBlank())Text(historyError,color=Orange)
            if(detail==null&&historyError.isBlank())LinearProgressIndicator(Modifier.fillMaxWidth())
            if(detail!=null){
                val f=detail.optJSONObject("fixture")?:JSONObject()
                val quotes=detail.optJSONArray("rows").objects()
                LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)){
                    item{Text(f.str("home")+" – "+f.str("away"),fontSize=21.sp,fontWeight=FontWeight.Bold);Text(f.str("league"),color=Muted);Text(f.str("kickoff_raw")+" UTC",color=Muted)}
                    item{Text("Fluctuații 1X2 · "+quotes.size+" capturi",fontWeight=FontWeight.Bold);BetanoGraph(quotes);Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){Text("1 Gazde",color=Orange);Text("X Egal",color=Blue);Text("2 Oaspeți",color=Green)}}
                    item{Text("Istoric · ore UTC",color=Muted)}
                    items(quotes.asReversed()){q->Row(Modifier.fillMaxWidth().background(CardBg,RoundedCornerShape(8.dp)).padding(10.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(q.str("source_time_raw"),fontSize=11.sp,color=Muted);Text(if(q.optInt("closed")==1)"SUSPENDAT" else listOf("o1","ox","o2").joinToString(" / "){fmt(q.optDouble(it))},fontSize=13.sp)}}
                }
            }
        }else{
            val rows=data?.optJSONArray("rows").objects()
            val top=if(isActive)data?.optJSONArray("top3").objects() else emptyList()
            LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)){
                item{Text("Top 3 Betano",fontSize=20.sp,fontWeight=FontWeight.Bold);if(top.isEmpty())Text("Nicio detecție activă verificată.",color=Muted);Text("Capturi în D1: "+(data?.optInt("captures")?:0),color=Muted,fontSize=12.sp)}
                items(top){r->BetanoCard(r){selected=r.str("event_id")}}
                item{Text("Meciuri și istoric",fontSize=18.sp,fontWeight=FontWeight.Bold)}
                items(rows){r->BetanoCard(r){selected=r.str("event_id")}}
            }
        }
    }
}
@Composable private fun BetanoCard(r:JSONObject,open:()->Unit){
    Column(Modifier.fillMaxWidth().background(CardBg,RoundedCornerShape(14.dp)).clickable(onClick=open).padding(13.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
        Text(r.str("league"),fontSize=11.sp,color=Muted)
        Text(r.str("home")+" – "+r.str("away"),fontSize=16.sp,fontWeight=FontWeight.SemiBold)
        Text(r.str("kickoff_raw")+" UTC",fontSize=11.sp,color=Muted)
        val p=r.optDouble("progress")
        if(p.isFinite()){
            LinearProgressIndicator(progress={p.coerceIn(0.0,1.0).toFloat()},modifier=Modifier.fillMaxWidth(),color=Orange)
            Text("Shadow · "+fmt(r.optDouble("drop_pct"))+"% / "+fmt(r.optDouble("rise_pct"))+"%",fontSize=12.sp,color=Muted)
        }else Text("Istoric încă necolectat",fontSize=12.sp,color=Muted)
    }
}
@Composable private fun BetanoGraph(rows:List<JSONObject>){
    val active=rows.filter{it.optInt("closed")==0}
    val vals=active.flatMap{r->listOf("o1","ox","o2").map{r.optDouble(it)}}.filter{it.isFinite()&&it>1}
    if(vals.isEmpty()){Text("Nu există capturi valide.",color=Muted);return}
    val min=vals.minOrNull()?:1.0;val max=vals.maxOrNull()?:2.0;val span=(max-min).coerceAtLeast(.1)
    Canvas(Modifier.fillMaxWidth().height(170.dp).background(CardBg,RoundedCornerShape(10.dp)).padding(12.dp)){
        for((key,color) in listOf("o1" to Orange,"ox" to Blue,"o2" to Green)){
            var prev:Offset?=null
            rows.forEachIndexed{i,r->
                val v=r.optDouble(key)
                if(r.optInt("closed")!=0||!v.isFinite()||v<=1)prev=null
                else{val pt=Offset(size.width*i/(rows.size-1).coerceAtLeast(1),size.height*(1-((v-min)/span).toFloat()));prev?.let{drawLine(color,it,pt,2.dp.toPx(),StrokeCap.Round)};drawCircle(color,2.dp.toPx(),pt);prev=pt}
            }
        }
    }
}
