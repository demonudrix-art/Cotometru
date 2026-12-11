package ro.drix.pulse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import kotlinx.coroutines.launch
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
internal suspend fun externalRead(path:String):JSONObject=withContext(Dispatchers.IO){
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
    var byOperator by remember{mutableStateOf(false)}
    var performanceOpen by remember{mutableStateOf(false)}
    val listState=rememberLazyListState()
    val scope=rememberCoroutineScope()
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
    val fresh=last!=null&&Instant.now().epochSecond-last.optLong("finished_at") in 0..900&&last.optString("status")=="OK"&&error.isBlank()
    if(selected!=null&&chosen!=null){
        BackHandler{expanded=""}
        ExternalMatchDetail(selected,chosen,graph?.takeIf{it.optString("match_id")==selectedId&&it.optString("operator_id")==selectedOp},graphError,{expanded=""},{selectedBook=it},{revision++})
        return
    }
    LazyColumn(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF163B51),Color(0xFF111F2D),ExBg),endY=510f)),state=listState,contentPadding=PaddingValues(horizontal=12.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick={activity.finish()},contentPadding=PaddingValues(0.dp)){Text("‹  Radar",color=ExBlue,fontWeight=FontWeight.Bold)}
                Spacer(Modifier.weight(1f));Text("ODDSPLOT",fontSize=11.sp,fontWeight=FontWeight.Bold,color=ExBlue)
                TextButton(onClick={revision++}){Text("↻",fontSize=23.sp,color=ExBlue)}
            }
            Text("Cutremur Extrem Extern",fontSize=25.sp,fontWeight=FontWeight.Bold,color=ExText)
            Text("OddsPlot · detector independent",fontSize=11.sp,color=ExMuted)
        }
        item{
            ExCard {
                Row(verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(if(fresh)ExGreen else ExAmber))
                    Spacer(Modifier.width(6.dp))
                    Text(if(fresh)"COLECTARE VERIFICATĂ" else "DATE ÎN VERIFICARE",fontSize=10.sp,fontWeight=FontWeight.Bold,color=if(fresh)ExGreen else ExAmber)
                    Spacer(Modifier.weight(1f));Text(exClock(last?.optLong("finished_at")?:0),fontSize=10.sp,color=ExMuted)
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    ExMetric("Extrem active",if(overview==null)"—" else counts?.str("active_extreme_matches")?.ifBlank{current.size.toString()}?:current.size.toString(),Modifier.weight(1f))
                    ExMetric("Confirmări",if(overview==null)"—" else counts?.str("active_confirmations")?.ifBlank{current.sumOf{it.size}.toString()}?:current.sumOf{it.size}.toString(),Modifier.weight(1f))
                    ExMetric("Operatori",counts?.str("operators").orEmpty(),Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text(counts?.str("scheduled").orEmpty().ifBlank{"—"}+" meciuri în catalog",fontSize=10.sp,color=ExMuted,modifier=Modifier.weight(1f))
                    Text("−50% / +100% · 1X2",fontSize=10.sp,color=ExBlue)
                }
                if(error.isNotBlank())Text("Ultimele date disponibile · "+error,color=ExAmber,fontSize=11.sp)
            }
        }
        item{ExternalSportsSegments(listOf("Toate","Active","Arhivă","Operatori"),section){section=it}}
        if(section!="Arhivă"&&section!="Operatori")item{
            Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
                ExternalSportsSegments(listOf("Pe meci","Pe operator"),if(byOperator)"Pe operator" else "Pe meci"){byOperator=it=="Pe operator"}
                ExternalSportsRadar(rows,receipts,now,byOperator){id,book->
                    expanded=id;selectedBook=book;section="Toate"
                }
            }
        }
        if(section!="Operatori")item{
            ExCard{
                val perf=overview?.optJSONObject("performance")
                Row(Modifier.fillMaxWidth().clickable{performanceOpen=!performanceOpen},verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text("Registru virtual · 50 lei",fontSize=14.sp,fontWeight=FontWeight.Bold)
                        Text("WIN "+(perf?.optInt("wins")?:0)+"  ·  LOSS "+(perf?.optInt("losses")?:0)+"  ·  PENDING "+(perf?.optInt("pending")?:0),fontSize=11.sp,color=ExMuted)
                    }
                    Text(if(performanceOpen)"⌃" else "⌄",fontSize=17.sp,color=ExBlue)
                }
                if(performanceOpen)ExternalSportsPerformance(perf)
            }
        }
        if(section!="Operatori"){
            val paperVisible=receipts.filter{if(section=="Arhivă")it.optLong("kickoff")<=now else if(section=="Active")it.optLong("kickoff")>now else true}
            if(paperVisible.isNotEmpty())item{Text("Simulări · 50 lei virtuali",fontSize=15.sp,fontWeight=FontWeight.Bold,color=ExText)}
            items(paperVisible,key={"paper:"+it.str("match_id")}){r->ExternalSportsReceipt(r,now){expanded=r.str("match_id");selectedBook=r.str("operator_id");section="Toate"}}
        }
        val visible=when(section){"Arhivă"->history;"Active"->current;"Operatori"->emptyList();else->current+history}
        if(section!="Operatori"&&visible.isEmpty())item{
            ExCard{Text(if(overview==null)"Se încarcă sursa" else "Nicio observație confirmată",fontSize=16.sp,fontWeight=FontWeight.SemiBold);Text("Datele externe sunt verificate înainte de afișare. Istoricul incomplet nu produce o notificare.",fontSize=12.sp,color=ExMuted)}
        }
        items(visible,key={it.first().str("match_id")}){group->
            val first=group.first();val id=first.str("match_id");val opened=expanded==id
            val display=if(opened&&chosen?.str("match_id")==id)chosen?:first else first
            val family=fingerprint(display.str("fingerprint"))
            val familyColor=if(display.str("fingerprint").startsWith("ECHO"))ExPurple else ExBlue
            ExCard {
                Column(Modifier.fillMaxWidth().clip(ExRound).clickable{expanded=if(opened)"" else id;selectedBook=first.str("operator_id")}.animateContentSize(),verticalArrangement=Arrangement.spacedBy(7.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(family,modifier=Modifier.clip(RoundedCornerShape(7.dp)).background(familyColor.copy(alpha=.13f)).padding(horizontal=8.dp,vertical=4.dp),fontSize=10.sp,fontWeight=FontWeight.Bold,color=familyColor)
                        Spacer(Modifier.weight(1f));Text(exClock(first.optLong("kickoff"),true),fontSize=11.sp,color=ExMuted)
                    }
                    Text(first.str("league"),fontSize=10.sp,color=ExMuted)
                    ExTeam(first.str("home"),"1")
                    ExTeam(first.str("away"),"2")
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        val side=display.str("side")
                        val dropKey=if(side=="HOME")"1" else "2"
                        val riseKey=if(side=="HOME")"2" else "1"
                        ExDelta("Scădere",display.optDouble("opening_"+dropKey),display.optDouble("p"+dropKey),ExGreen,Modifier.weight(1f))
                        ExDelta("Creștere",display.optDouble("opening_"+riseKey),display.optDouble("p"+riseKey),ExAmber,Modifier.weight(1f))
                    }
                    ExOdds(display)
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){Text(first.str("operator"),fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=ExBlue);Text("Prima captură "+exClock(first.optLong("first_hit")),fontSize=10.sp,color=ExMuted)}
                        Text(group.size.toString()+" confirmări",fontSize=11.sp,color=ExMuted);Text("  Fișa ›",fontSize=12.sp,color=ExBlue,fontWeight=FontWeight.Bold)
                    }
                    if(first.has("result_home")&&!first.isNull("result_home")&&!first.isNull("result_away"))Text("Scor raportat: "+first.str("result_home")+"–"+first.str("result_away")+" · OddsPlot",fontSize=12.sp,color=ExMuted)
                }

            }
        }
        if(section=="Operatori"||section=="Toate")item{
            ExCard{
                Text("Operator DNA",fontSize=17.sp,fontWeight=FontWeight.Bold)
                Text("Primele capturi · numai meciuri comune",fontSize=10.sp,color=ExMuted)
                val dna=overview?.optJSONArray("dna")?.entries().orEmpty()
                if(dna.isEmpty())Text("Eșantion insuficient",fontSize=12.sp,color=ExMuted)
                dna.forEach{r->
                    val shared=r.optInt("shared_matches")
                    val first=r.optInt("first_shared")
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){Text(r.str("operator"),fontSize=13.sp,fontWeight=FontWeight.SemiBold);Text(r.optInt("detected_matches").toString()+" confirmări · "+shared+" cazuri comune",fontSize=10.sp,color=ExMuted)}
                        Text(if(shared>0)first.toString()+"/"+shared else "—",fontSize=15.sp,color=ExBlue,fontWeight=FontWeight.Bold)
                    }
                    if(shared>0)LinearProgressIndicator(progress={(first.toFloat()/shared).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),color=ExBlue,trackColor=ExBlue.copy(alpha=.12f))
                }
                if(dna.any{it.optInt("shared_matches")<10})Text("Eșantion mic · nu indică liderul real al pieței.",fontSize=10.sp,color=ExMuted)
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
@Composable private fun ExternalMatchDetail(group:List<JSONObject>,chosen:JSONObject,graph:JSONObject?,error:String,back:()->Unit,select:(String)->Unit,refresh:()->Unit){
    val first=group.first()
    val familyColor=if(chosen.str("fingerprint").startsWith("ECHO"))ExPurple else ExBlue
    LazyColumn(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF163B51),ExBg))),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick=back){Text("‹  Extern",color=ExBlue,fontWeight=FontWeight.Bold)}
                Spacer(Modifier.weight(1f));Text("FIȘĂ MECI",fontSize=11.sp,color=ExMuted)
                TextButton(onClick=refresh){Text("↻",fontSize=22.sp,color=ExBlue)}
            }
            ExCard{
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(fingerprint(chosen.str("fingerprint")),fontSize=12.sp,fontWeight=FontWeight.Bold,color=familyColor)
                    Spacer(Modifier.weight(1f));Text(exClock(first.optLong("kickoff"),true),fontSize=12.sp,color=ExMuted)
                }
                Text(first.str("league"),fontSize=12.sp,color=ExMuted)
                val reported=first.has("result_home")&&!first.isNull("result_home")&&!first.isNull("result_away")
                Row(Modifier.fillMaxWidth().padding(vertical=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                    Text(first.str("home"),modifier=Modifier.weight(1f),fontSize=20.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                    Column(horizontalAlignment=Alignment.CenterHorizontally){
                        Text(if(reported)first.str("result_home")+" – "+first.str("result_away") else "VS",fontSize=if(reported)28.sp else 20.sp,fontWeight=FontWeight.Bold,color=ExText)
                        Text(if(reported)"RAPORTAT" else "MECI",fontSize=9.sp,color=ExMuted)
                    }
                    Text(first.str("away"),modifier=Modifier.weight(1f),fontSize=20.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                }
                if(reported)Text("Scor furnizat de OddsPlot · neconfirmat independent",fontSize=10.sp,color=ExMuted)
                Text("Operator selectat · "+chosen.str("operator"),fontSize=12.sp,color=ExBlue,fontWeight=FontWeight.SemiBold)
                val down=if(chosen.str("side")=="HOME")"1" else "2"
                val up=if(down=="1")"2" else "1"
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    ExDelta("Scădere · "+down,chosen.optDouble("opening_"+down),chosen.optDouble("p"+down),ExGreen,Modifier.weight(1f))
                    ExDelta("Creștere · "+up,chosen.optDouble("opening_"+up),chosen.optDouble("p"+up),ExAmber,Modifier.weight(1f))
                }
                Text("Deschidere → prima anomalie · 1X2",fontSize=11.sp,color=ExMuted)
                ExOdds(chosen)
            }
        }
        item{ExCard{
            Text("Istoric cote · "+chosen.str("operator"),fontSize=18.sp,fontWeight=FontWeight.Bold)
            Text("Istoric salvat în D1 · "+chosen.str("operator"),fontSize=11.sp,color=ExMuted)
            if(error.isNotBlank())Text(error,fontSize=11.sp,color=ExAmber)
            if(graph!=null){key(chosen.str("operator_id")){ExternalChart(graph)};Text("D1 · "+graph.optInt("total_points")+" capturi stocate"+(if(graph.optBoolean("downsampled"))" · afișare eșantionată" else " · istoric integral"),fontSize=10.sp,color=ExMuted)}
            else Text(if(error.isBlank())"Grafic în încărcare…" else "Grafic indisponibil",fontSize=12.sp,color=ExMuted)
        }}
        item{ExCard{
            Text("Cronologie operatori",fontSize=18.sp,fontWeight=FontWeight.Bold)
            Text(group.size.toString()+" observații · atinge un operator pentru grafic",fontSize=11.sp,color=ExMuted)
            group.forEachIndexed{index,r->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable{select(r.str("operator_id"))}.background(if(chosen.str("operator_id")==r.str("operator_id"))Color(0xFF294861) else Color.Transparent).padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                    Text((index+1).toString().padStart(2,'0'),fontSize=13.sp,color=ExBlue,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)){Text(r.str("operator"),fontSize=15.sp,fontWeight=FontWeight.SemiBold);Text(exClock(r.optLong("first_hit"))+" · "+fingerprint(r.str("fingerprint")),fontSize=10.sp,color=ExMuted)}
                    val delta=(r.optLong("first_hit")-first.optLong("first_hit")).coerceAtLeast(0)
                    Text(if(index==0)"Prima" else "+"+(delta/60)+"m "+(delta%60)+"s",fontSize=11.sp,color=ExBlue)
                }
            }
            Text("Descoperit local "+exClock(chosen.optLong("discovered_at"))+" · OddsPlot",fontSize=10.sp,color=ExMuted)
        }}
    }
}

@Composable private fun ExternalChart(payload:JSONObject?){
    val all=payload?.optJSONArray("points")?.entries().orEmpty().filter{it.optLong("captured_at")>0}.sortedBy{it.optLong("captured_at")}
    if(all.size<2){Text("Istoric insuficient în D1",fontSize=12.sp,color=ExMuted);return}
    val hit=payload?.optLong("first_hit")?:0
    var range by remember{mutableStateOf("Anomalie")}
    var visible by remember{mutableStateOf("Toate")}
    val keys=listOf("p1","px","p2")
    val labels=listOf("1","X","2")
    val colors=listOf(ExBlue,ExAmber,ExPurple)
    val hitValid=hit in all.first().optLong("captured_at")..all.last().optLong("captured_at")
    val center=if(hitValid)hit else all.last().optLong("captured_at")
    val filtered=when(range){
        "Anomalie"->all.filter{it.optLong("captured_at") in (center-3600)..(center+3600)}
        "6h"->all.filter{it.optLong("captured_at") in (all.last().optLong("captured_at")-21600)..all.last().optLong("captured_at")}
        else->all
    }
    val points=if(filtered.size>=2)filtered else all
    val times=points.map{it.optLong("captured_at")}
    val spanTime=(times.last()-times.first()).coerceAtLeast(1)
    var selectedAt by remember{mutableLongStateOf(center)}
    LaunchedEffect(range){selectedAt=if(hitValid&&hit in times.first()..times.last())hit else times.last()}
    val idx=times.indices.minByOrNull{kotlin.math.abs(times[it]-selectedAt)}?:points.lastIndex
    val capture=points[idx]
    val series=keys.indices.filter{visible=="Toate"||visible==labels[it]}
    val values=points.flatMap{p->series.map{p.optDouble(keys[it])}}.filter{it.isFinite()&&it>1}
    if(values.isEmpty()){Text("Cote indisponibile",fontSize=12.sp,color=ExMuted);return}
    val rawMin=values.minOrNull()?:1.0;val rawMax=values.maxOrNull()?:2.0
    val step=if(rawMax-rawMin<=1.0).25 else if(rawMax-rawMin<=3.0).5 else 1.0
    val lo=(kotlin.math.floor(rawMin/step)*step).coerceAtLeast(1.0)
    val hi=(kotlin.math.ceil(rawMax/step)*step).coerceAtLeast(lo+step)
    val span=hi-lo
    ExternalSportsSegments(listOf("Anomalie","6h","Tot"),range){range=it}
    if(filtered.size<2&&range!="Tot")Text("Prea puține capturi în interval · afișat istoricul integral",fontSize=10.sp,color=ExMuted)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        keys.forEachIndexed{j,k->
            val active=visible=="Toate"||visible==labels[j]
            Column(Modifier.weight(1f).clip(ExRound).background(colors[j].copy(alpha=if(active).12f else .035f)).clickable{visible=if(visible==labels[j])"Toate" else labels[j]}.padding(9.dp)){
                Text(labels[j],fontSize=11.sp,color=colors[j],fontWeight=FontWeight.Bold)
                Text(price(capture.optDouble(k)),fontSize=20.sp,fontWeight=FontWeight.Bold,color=if(active)colors[j] else ExMuted)
            }
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(exClock(times[idx],true)+" · "+exClock(times[idx]).takeLast(2)+"s",fontSize=12.sp,fontWeight=FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        TextButton(onClick={visible="Toate"},contentPadding=PaddingValues(horizontal=4.dp)){Text("Toate 1X2",fontSize=11.sp,color=ExBlue)}
    }
    if(times[idx]==hit)Text("PRIMA ANOMALIE · captură salvată",fontSize=10.sp,color=ExGreen,fontWeight=FontWeight.Bold)
    Row(Modifier.fillMaxWidth().height(205.dp)){
        Column(Modifier.width(40.dp).fillMaxHeight().padding(vertical=3.dp),verticalArrangement=Arrangement.SpaceBetween){
            for(i in 0..4)Text(price(hi-span*i/4),fontSize=10.sp,color=ExMuted)
        }
        Canvas(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(Color(0xFF101A27))
            .pointerInput(times.first(),times.last()){detectTapGestures{p->selectedAt=times.first()+((p.x/size.width).coerceIn(0f,1f)*spanTime).toLong()}}
            .pointerInput(times.first(),times.last()){detectHorizontalDragGestures{change,_->change.consume();selectedAt=times.first()+((change.position.x/size.width).coerceIn(0f,1f)*spanTime).toLong()}}
        ){
            val pad=7.dp.toPx()
            val w=(size.width-2*pad).coerceAtLeast(1f)
            val h=(size.height-2*pad).coerceAtLeast(1f)
            fun x(t:Long)=pad+((t-times.first()).toDouble()/spanTime*w).toFloat()
            fun y(n:Double)=pad+(h*(1-(n-lo)/span)).toFloat()
            for(i in 0..4){val yy=pad+h*i/4f;drawLine(Color.White.copy(alpha=.12f),Offset(pad,yy),Offset(pad+w,yy),1f)}
            for(i in 0..3){val xx=pad+w*i/3f;drawLine(Color.White.copy(alpha=.06f),Offset(xx,pad),Offset(xx,pad+h),1f)}
            if(hitValid&&hit in times.first()..times.last()){val hx=x(hit);drawLine(ExGreen.copy(alpha=.65f),Offset(hx,pad),Offset(hx,pad+h),1.5.dp.toPx())}
            series.forEach{j->
                var prev:Offset?=null
                points.forEachIndexed{i,p->val n=p.optDouble(keys[j])
                    if(n.isFinite()&&n>1){
                        val pt=Offset(x(times[i]),y(n))
                        prev?.let{old->val corner=Offset(pt.x,old.y);drawLine(colors[j],old,corner,2.dp.toPx(),cap=StrokeCap.Round);drawLine(colors[j],corner,pt,2.dp.toPx(),cap=StrokeCap.Round)}
                        prev=pt
                    }else prev=null
                }
            }
            val cursor=x(times[idx])
            drawLine(Color.White.copy(alpha=.55f),Offset(cursor,pad),Offset(cursor,pad+h),1.dp.toPx())
            series.forEach{j->val n=capture.optDouble(keys[j]);if(n.isFinite()&&n>1){drawCircle(ExBg,6.dp.toPx(),Offset(cursor,y(n)));drawCircle(colors[j],4.dp.toPx(),Offset(cursor,y(n)))}}
        }
    }
    Row(Modifier.fillMaxWidth().padding(start=40.dp),horizontalArrangement=Arrangement.SpaceBetween){
        Text(exClock(times.first(),true),fontSize=10.sp,color=ExMuted)
        Text(exClock(times.first()+spanTime/2,true),fontSize=10.sp,color=ExMuted)
        Text(exClock(times.last(),true),fontSize=10.sp,color=ExMuted)
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Text("● Anomalie",fontSize=10.sp,color=ExGreen)
        Text("│ Captură selectată",fontSize=10.sp,color=ExMuted)
        Spacer(Modifier.weight(1f));Text(points.size.toString()+" puncte",fontSize=10.sp,color=ExMuted)
    }
    Text("Atinge sau glisează pe grafic. Apasă 1, X sau 2 pentru o singură serie.",fontSize=10.sp,color=ExMuted)
}

@Composable private fun ExTeam(name:String,side:String){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Brush.linearGradient(listOf(Color(0xFF31546B),Color(0xFF1E3447)))),contentAlignment=Alignment.Center){Text(name.trim().split(" ").take(2).joinToString(""){it.take(1)}.uppercase(Locale.ROOT),fontSize=10.sp,color=ExBlue,fontWeight=FontWeight.Bold)}
        Text(name,modifier=Modifier.weight(1f),fontSize=16.sp,fontWeight=FontWeight.SemiBold)
        Text(side,fontSize=11.sp,color=ExMuted)
    }
}
@Composable private fun ExDelta(label:String,origin:Double,at:Double,tint:Color,modifier:Modifier){
    val delta=if(origin.isFinite()&&origin>1&&at.isFinite())100*(at/origin-1) else Double.NaN
    Column(modifier.clip(RoundedCornerShape(11.dp)).background(tint.copy(alpha=.07f)).border(1.dp,tint.copy(alpha=.16f),RoundedCornerShape(11.dp)).padding(9.dp)){
        Text(label,fontSize=10.sp,color=ExMuted)
        Text(if(delta.isFinite())String.format(Locale.forLanguageTag("ro-RO"),"%+.1f%%",delta) else "—",fontSize=22.sp,fontWeight=FontWeight.Bold,color=tint)
    }
}
@Composable private fun ExOdds(r:JSONObject){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        listOf("1" to "1","X" to "x","2" to "2").forEach{(label,key)->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(Color(0xFF101A27)).padding(7.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text(label,fontSize=10.sp,color=ExMuted)
                Text(price(r.optDouble("opening_"+key)),fontSize=11.sp,color=ExMuted)
                Text(price(r.optDouble("p"+key)),fontSize=16.sp,color=ExText,fontWeight=FontWeight.Bold)
            }
        }
    }
}
