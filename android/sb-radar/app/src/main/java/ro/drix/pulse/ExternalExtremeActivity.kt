package ro.drix.pulse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val ExternalHost="https://sb-cutremur-external-v1.drix-beast-xray.workers.dev"
private val ExBg=Color(0xFF080B10)
private val ExPanel=Color(0xFF172431)
private val ExText=Color(0xFFF4F6FB)
private val ExMuted=Color(0xFFA3AFBF)
private val ExBlue=Color(0xFF75D4FB)
private val ExPurple=Color(0xFFB7A1FA)
private val ExGreen=Color(0xFF80DFC3)
private val ExAmber=Color(0xFFE4B15D)
private val ExRound=RoundedCornerShape(14.dp)
private fun JSONObject.str(k:String)=if(isNull(k))"" else optString(k)
private fun JSONArray.entries()=(0 until length()).mapNotNull{optJSONObject(it)}
private fun exClock(t:Long,day:Boolean=false)=if(t<=0)"—" else runCatching{DateTimeFormatter.ofPattern(if(day)"dd.MM · HH:mm" else "HH:mm:ss").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.ofEpochSecond(t))}.getOrDefault("—")
private fun price(v:Double)=if(v.isFinite())String.format(Locale.forLanguageTag("ro-RO"),"%.2f",v) else "—"
private fun triple(r:JSONObject,prefix:String="")=listOf(if(prefix.isEmpty())"p1" else prefix+"1",if(prefix.isEmpty())"px" else prefix+"x",if(prefix.isEmpty())"p2" else prefix+"2").joinToString(" / "){price(r.optDouble(it))}
private fun fingerprint(s:String)=when(s){"ECHO"->"ECHO";"ECHO_PROVISIONAL"->"ECHO · provizoriu";"ECHO_MINOR"->"ECHO minor";"VECTOR"->"VECTOR";"DRIFT_PENDING"->"Drift în observare";else->"Neclasificat"}
private suspend fun externalRead(path:String):JSONObject=withContext(Dispatchers.IO){
    val c=URL(ExternalHost+path).openConnection() as HttpURLConnection
    try{
        c.instanceFollowRedirects=false;c.requestMethod="GET";c.connectTimeout=10000;c.readTimeout=10000
        c.setRequestProperty("Accept","application/json")
        check(c.responseCode==200){"HTTP "+c.responseCode}
        val body=c.inputStream.use{it.readBytes()}
        check(body.size<=2000000){"Date prea mari"}
        JSONObject(body.toString(Charsets.UTF_8)).also{check(it.optString("source")=="ODDSPLOT"){"Sursă nevalidă"}}
    }finally{c.disconnect()}
}

class ExternalExtremeActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        ExternalExtremeNotifier.ensureChannel(this)
        val match=intent.getStringExtra("external_match_id").orEmpty()
        val book=intent.getStringExtra("operator_id").orEmpty()
        setContent{
            MaterialTheme(colorScheme=darkColorScheme(primary=ExBlue,onPrimary=ExBg,background=ExBg,onBackground=ExText,surface=ExPanel,onSurface=ExText)){
                Surface(Modifier.fillMaxSize(),color=ExBg,contentColor=ExText){ExternalScreen(this,match,book)}
            }
        }
    }
}

@Composable private fun ExternalScreen(activity:ExternalExtremeActivity,initialMatch:String,initialBook:String){
    var overview by remember{mutableStateOf<JSONObject?>(null)}
    var error by remember{mutableStateOf("")}
    var revision by remember{mutableIntStateOf(0)}
    var expanded by remember{mutableStateOf(initialMatch)}
    var selectedBook by remember{mutableStateOf(initialBook)}
    var graph by remember{mutableStateOf<JSONObject?>(null)}
    var graphError by remember{mutableStateOf("")}
    var section by remember{mutableStateOf("Toate")}
    LaunchedEffect(revision){
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
            while(true){
                try{overview=externalRead("/mobile/v1/overview");error=""}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Sursă indisponibilă"}
                delay(30000)
            }
        }
    }
    val rows=overview?.optJSONArray("rows")?.entries().orEmpty()
    val now=overview?.optLong("as_of")?:Instant.now().epochSecond
    val groups=rows.groupBy{it.str("match_id")}.values.map{it.sortedBy{r->r.optLong("first_hit")}}.filter{it.isNotEmpty()}
    val current=groups.filter{it.first().optLong("kickoff")>now}
    val history=groups.filter{it.first().optLong("kickoff")<=now}
    val selected=groups.firstOrNull{it.first().str("match_id")==expanded}
    val chosen=selected?.firstOrNull{it.str("operator_id")==selectedBook}?:selected?.firstOrNull()
    val selectedId=chosen?.str("match_id").orEmpty()
    val selectedOp=chosen?.str("operator_id").orEmpty()
    LaunchedEffect(selectedId,selectedOp,overview?.optLong("as_of")){
        if(graph?.optString("match_id")!=selectedId||graph?.optString("operator_id")!=selectedOp){graph=null;graphError=""}
        if(selectedId.isNotBlank()&&selectedOp.isNotBlank()&&selectedId.matches(Regex("[A-Za-z0-9_-]{1,80}"))&&selectedOp.matches(Regex("[0-9]{1,10}"))){
            try{graph=externalRead("/mobile/v1/graph?match="+selectedId+"&operator="+selectedOp);graphError=""}catch(e:CancellationException){throw e}catch(e:Exception){graphError=e.message?:"Grafic indisponibil"}
        }
    }
    val receipts=overview?.optJSONArray("paper")?.entries().orEmpty()
    val counts=overview?.optJSONObject("counts")
    val last=overview?.optJSONObject("last")
    val fresh=last!=null&&now-last.optLong("finished_at")<=900&&last.optString("status")=="OK"
    LazyColumn(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF173B52),Color(0xFF112031),ExBg),endY=650f)),contentPadding=PaddingValues(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick={activity.finish()},contentPadding=PaddingValues(0.dp)){Text("‹  Radar",color=ExBlue,fontWeight=FontWeight.Bold)}
                Spacer(Modifier.weight(1f));Text("ODDSPLOT",fontSize=11.sp,fontWeight=FontWeight.Bold,color=ExBlue)
                TextButton(onClick={revision++}){Text("↻",fontSize=23.sp,color=ExBlue)}
            }
            Text("Cutremur Extrem Extern",fontSize=25.sp,fontWeight=FontWeight.Bold,color=ExText)
            Text("Observații 1X2 · detector independent",fontSize=12.sp,color=ExMuted)
        }
        item{
            ExCard {
                Row(verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(if(fresh)ExGreen else ExAmber))
                    Spacer(Modifier.width(6.dp))
                    Text(if(fresh)"COLECTARE VERIFICATĂ" else "STARE ÎN VERIFICARE",fontSize=11.sp,fontWeight=FontWeight.Bold,color=if(fresh)ExGreen else ExAmber)
                    Spacer(Modifier.weight(1f));Text(exClock(last?.optLong("finished_at")?:0),fontSize=10.sp,color=ExMuted)
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    ExMetric("Meciuri",counts?.str("scheduled").orEmpty(),Modifier.weight(1f))
                    ExMetric("Operatori",counts?.str("operators").orEmpty(),Modifier.weight(1f))
                    ExMetric("Observații",counts?.str("detections").orEmpty(),Modifier.weight(1f))
                }
                if(error.isNotBlank())Text("Ultimele date disponibile · "+error,color=ExAmber,fontSize=11.sp)
                Text("Praguri documentare: −50% / +100% · inversare favorit",fontSize=11.sp,color=ExMuted)
            }
        }
        item{ExternalSportsPerformance(overview?.optJSONObject("performance"))}
        item{ExternalSportsSegments(listOf("Toate","Active","Arhivă","Operatori"),section){section=it}}
        if(section!="Arhivă"&&section!="Operatori")item{
            ExternalSportsRadar(groups.map{it.first()},receipts,now){id->
                expanded=id;selectedBook=groups.firstOrNull{it.first().str("match_id")==id}?.firstOrNull()?.str("operator_id").orEmpty();section="Toate"
            }
        }
        if(section!="Operatori"){
            val paperVisible=receipts.filter{if(section=="Arhivă")it.optLong("kickoff")<=now else if(section=="Active")it.optLong("kickoff")>now else true}
            item{Text("Simulări · 50 lei virtuali",fontSize=16.sp,fontWeight=FontWeight.Bold,color=ExText)}
            if(paperVisible.isEmpty())item{ExCard{Text("Nicio simulare înregistrată",fontSize=12.sp,color=ExMuted);Text("Numai observații eligibile, sigilate înainte de kickoff. Fără miză reală.",fontSize=11.sp,color=ExMuted)}}
            items(paperVisible,key={"paper:"+it.str("match_id")}){r->ExternalSportsReceipt(r,now){expanded=r.str("match_id");selectedBook=r.str("operator_id");section="Toate"}}
        }
        val visible=when(section){"Arhivă"->history;"Active"->current;"Operatori"->emptyList();else->current+history}
        if(section!="Operatori"&&visible.isEmpty())item{
            ExCard{Text(if(overview==null)"Se încarcă sursa" else "Nicio observație confirmată",fontSize=16.sp,fontWeight=FontWeight.SemiBold);Text("Datele externe sunt verificate înainte de afișare. Istoricul incomplet nu produce o notificare.",fontSize=12.sp,color=ExMuted)}
        }
        items(visible,key={it.first().str("match_id")}){group->
            val first=group.first();val id=first.str("match_id");val opened=expanded==id
            ExCard {
                Column(Modifier.fillMaxWidth().clip(ExRound).clickable{expanded=if(opened)"" else id;selectedBook=first.str("operator_id")}.animateContentSize(),verticalArrangement=Arrangement.spacedBy(7.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text("EXTREM EXTERN",fontSize=10.sp,fontWeight=FontWeight.Bold,color=ExBlue);Spacer(Modifier.weight(1f));Text(exClock(first.optLong("kickoff"),true),fontSize=11.sp,color=ExMuted)
                    }
                    Text(first.str("home")+" — "+first.str("away"),fontSize=18.sp,fontWeight=FontWeight.Bold)
                    Text(first.str("league"),fontSize=11.sp,color=ExMuted)
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(first.str("operator"),fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=ExBlue)
                        Spacer(Modifier.weight(1f));Text(group.size.toString()+" operatori",fontSize=11.sp,color=ExMuted);Text(if(opened)"  ⌃" else "  ⌄",color=ExBlue)
                    }
                    Text("Prima captură observată · "+exClock(first.optLong("first_hit")),fontSize=11.sp,color=ExMuted)
                    Text(triple(first,"opening_")+"  →  "+triple(first),fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=ExText)
                    if(first.has("result_home")&&!first.isNull("result_home")&&!first.isNull("result_away"))Text("Scor raportat: "+first.str("result_home")+"–"+first.str("result_away")+" · OddsPlot",fontSize=12.sp,color=ExMuted)
                }
                if(opened){
                    HorizontalDivider(color=Color.White.copy(alpha=.08f))
                    Text("Cronologie operatori",fontSize=14.sp,fontWeight=FontWeight.Bold)
                    group.forEach{r->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable{selectedBook=r.str("operator_id")}.background(if(chosen?.str("operator_id")==r.str("operator_id"))Color(0xFF294861) else Color.Transparent).padding(8.dp),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){Text(r.str("operator"),fontWeight=FontWeight.SemiBold,fontSize=13.sp);Text(exClock(r.optLong("first_hit"))+" · "+fingerprint(r.str("fingerprint")),fontSize=11.sp,color=if(r.str("fingerprint").startsWith("ECHO"))ExPurple else ExMuted)}
                            Text(triple(r),fontSize=11.sp,color=ExText)
                        }
                    }
                    if(graphError.isNotBlank())Text(graphError,fontSize=11.sp,color=ExAmber)
                    if(graph?.optString("match_id")==id&&graph?.optString("operator_id")==selectedOp){Text("Grafic 1X2 · "+(chosen?.str("operator")?:""),fontSize=13.sp,fontWeight=FontWeight.SemiBold);ExternalChart(graph);Text("Capturi sursă: "+graph?.optInt("total_points")+" · axă temporală",fontSize=10.sp,color=ExMuted)}
                    else Text("Grafic în încărcare…",fontSize=11.sp,color=ExMuted)
                    Text("Observat de sursă ≠ momentul descoperirii locale. Nu indică o predicție sportivă.",fontSize=10.sp,color=ExMuted)
                }
            }
        }
        if(section=="Operatori"||section=="Toate")item{
            ExCard{
                Text("Operator DNA",fontSize=17.sp,fontWeight=FontWeight.Bold)
                Text("Cronologie observată · fără clasament dacă nu există date comune",fontSize=11.sp,color=ExMuted)
                val dna=overview?.optJSONArray("dna")?.entries().orEmpty()
                if(dna.isEmpty())Text("Eșantion insuficient",fontSize=12.sp,color=ExMuted)
                dna.forEach{r->Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically){Text(r.str("operator"),modifier=Modifier.weight(1f),fontSize=13.sp,fontWeight=FontWeight.SemiBold);Text("Primele "+r.str("first_shared")+"/"+r.str("shared_matches")+" · "+r.str("detected_matches")+" cazuri",fontSize=11.sp,color=ExMuted)}}
            }
        }
    }
}
@Composable private fun ExCard(content:@Composable ColumnScope.()->Unit){
    ExternalSportsPanel(content)
}
@Composable private fun ExMetric(label:String,value:String,modifier:Modifier){
    ExternalSportsMetric(label,value.ifBlank{"—"},modifier)
}
@Composable private fun ExternalChart(payload:JSONObject?){
    val points=payload?.optJSONArray("points")?.entries().orEmpty()
    if(points.size<2){Text("Istoric insuficient",fontSize=12.sp,color=ExMuted);return}
    val times=points.map{it.optLong("captured_at")}
    val v=points.flatMap{p->listOf(p.optDouble("p1"),p.optDouble("px"),p.optDouble("p2"))}.filter{it.isFinite()&&it>1}
    if(v.isEmpty())return
    val lo=v.minOrNull()?:1.0;val hi=v.maxOrNull()?:2.0
    val span=(hi-lo).coerceAtLeast(.1);val timeSpan=(times.last()-times.first()).coerceAtLeast(1)
    val colors=listOf(ExBlue,ExAmber,ExPurple)
    Canvas(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF101A27)).padding(10.dp)){
        for(i in 0..4){val y=size.height*i/4f;drawLine(Color.White.copy(alpha=.09f),Offset(0f,y),Offset(size.width,y),1f)}
        listOf("p1","px","p2").forEachIndexed{j,key->
            var prev:Offset?=null
            points.forEachIndexed{i,p->val n=p.optDouble(key)
                if(n.isFinite()&&n>1){val pt=Offset(((times[i]-times.first()).toDouble()/timeSpan*size.width).toFloat(),(size.height*(1-(n-lo)/span)).toFloat());prev?.let{drawLine(colors[j],it,pt,2.dp.toPx(),cap=StrokeCap.Round)};prev=pt}else prev=null
            }
        }
        val hit=payload?.optLong("first_hit")?:0
        if(hit>=times.first()&&hit<=times.last()){val x=((hit-times.first()).toDouble()/timeSpan*size.width).toFloat();drawLine(Color.White.copy(alpha=.6f),Offset(x,0f),Offset(x,size.height),1.5.dp.toPx())}
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("1",fontSize=11.sp,color=ExBlue);Text("X",fontSize=11.sp,color=ExAmber);Text("2",fontSize=11.sp,color=ExPurple)}
}
