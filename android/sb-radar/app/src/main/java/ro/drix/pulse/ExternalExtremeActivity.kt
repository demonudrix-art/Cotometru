package ro.drix.pulse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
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
private fun exLive(r:JSONObject):Boolean{
    val age=Instant.now().epochSecond-r.optLong("score_observed_at")
    return r.str("status")=="LIVE"&&age in 0L..180L&&!r.isNull("live_home")&&!r.isNull("live_away")
}
private fun exPhase(r:JSONObject):String=if(r.str("live_period")=="HT")"PAUZĂ" else if(r.isNull("live_minute"))"LIVE" else r.str("live_minute")+"′ LIVE"
@Composable private fun ExLiveStrip(r:JSONObject){
    if(exLive(r)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(exPhase(r),fontSize=12.sp,color=ExGreen,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text(r.str("live_home")+" – "+r.str("live_away"),fontSize=23.sp,fontWeight=FontWeight.Bold,color=ExText)}
        if(!r.isNull("live_minute")||r.str("live_period")=="HT")LinearProgressIndicator(progress={if(r.str("live_period")=="HT") .5f else (r.optInt("live_minute")/90f).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(4.dp),color=ExGreen,trackColor=ExGreen.copy(alpha=.12f))
        Text("Scor "+r.str("score_source")+" · "+exClock(r.optLong("score_observed_at")),fontSize=10.sp,color=ExMuted)
    }else if(r.str("status")=="LIVE")Text("Ultima captură LIVE expirată",fontSize=11.sp,color=ExAmber)
}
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
    val current=groups.filter{it.first().optLong("kickoff")>now||exLive(it.first())}
    val history=groups.filter{it.first().optLong("kickoff")<=now&&!exLive(it.first())}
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
        key(selectedId){
            val enter=remember{Animatable(if(SportsMotion.enabled(activity))0f else 1f)}
            LaunchedEffect(Unit){enter.animateTo(1f,tween(300,easing=androidx.compose.animation.core.CubicBezierEasing(.18f,.83f,.2f,1f)))}
            Box(Modifier.fillMaxSize().graphicsLayer{alpha=.65f+.35f*enter.value;translationX=(1f-enter.value)*26.dp.toPx();scaleX=.98f+.02f*enter.value;scaleY=scaleX}){
                ExternalMatchDetail(selected,chosen,graph?.takeIf{it.optString("match_id")==selectedId&&it.optString("operator_id")==selectedOp},graphError,{expanded=""},{selectedBook=it},{revision++})
            }
        }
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
                Row(Modifier.fillMaxWidth().sportsTap{performanceOpen=!performanceOpen},verticalAlignment=Alignment.CenterVertically){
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
            val paperVisible=receipts.filter{if(section=="Arhivă")it.optLong("kickoff")<=now&&!exLive(it) else if(section=="Active")it.optLong("kickoff")>now||exLive(it) else true}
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
                Column(Modifier.fillMaxWidth().clip(ExRound).sportsTap{expanded=if(opened)"" else id;selectedBook=first.str("operator_id")}.animateContentSize(),verticalArrangement=Arrangement.spacedBy(7.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(family,modifier=Modifier.clip(RoundedCornerShape(7.dp)).background(familyColor.copy(alpha=.13f)).padding(horizontal=8.dp,vertical=4.dp),fontSize=10.sp,fontWeight=FontWeight.Bold,color=familyColor)
                        Spacer(Modifier.weight(1f));Text(exClock(first.optLong("kickoff"),true),fontSize=11.sp,color=ExMuted)
                    }
                    EarlyExtremeTag(first)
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
                    ExLiveStrip(first)
                    if(first.has("result_home")&&!first.isNull("result_home")&&!first.isNull("result_away"))Text("Scor final raportat: "+first.str("result_home")+"–"+first.str("result_away")+" · "+first.str("result_source"),fontSize=12.sp,color=ExMuted)
                }

            }
        }
        if(section=="Operatori"||section=="Toate")item{
            ExCard{
                Text("Operator DNA",fontSize=17.sp,fontWeight=FontWeight.Bold)
                Text("Primele capturi · numai meciuri comune",fontSize=10.sp,color=ExMuted)
                val dna=overview?.optJSONArray("dna")?.entries().orEmpty()
                val coverage=overview?.optJSONArray("coverage")?.entries().orEmpty()
                Text(coverage.size.toString()+" operatori în catalog · "+coverage.count{it.optInt("active_rows")>0}+" cu meciuri viitoare",fontSize=12.sp,color=ExBlue)
                ExternalOperatorCoverage(coverage)
                HorizontalDivider(color=ExMuted.copy(alpha=.2f))
                Text("Confirmări istorice · numai cazuri validate",fontSize=12.sp,color=ExMuted)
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
                EarlyExtremeTag(first)
                Text(first.str("league"),fontSize=12.sp,color=ExMuted)
                val reported=first.has("result_home")&&!first.isNull("result_home")&&!first.isNull("result_away")
                val live=exLive(first)
                Row(Modifier.fillMaxWidth().padding(vertical=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                    Text(first.str("home"),modifier=Modifier.weight(1f),fontSize=20.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                    Column(horizontalAlignment=Alignment.CenterHorizontally){
                        Text(if(live)first.str("live_home")+" – "+first.str("live_away") else if(reported)first.str("result_home")+" – "+first.str("result_away") else "VS",fontSize=if(reported||live)28.sp else 20.sp,fontWeight=FontWeight.Bold,color=ExText)
                        Text(if(live)exPhase(first) else if(reported)"FINAL RAPORTAT" else "MECI",fontSize=9.sp,color=if(live)ExGreen else ExMuted)
                    }
                    Text(first.str("away"),modifier=Modifier.weight(1f),fontSize=20.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                }
                if(live){
                    if(!first.isNull("live_minute")||first.str("live_period")=="HT")LinearProgressIndicator(progress={if(first.str("live_period")=="HT") .5f else (first.optInt("live_minute")/90f).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(4.dp),color=ExGreen)
                    Text("LIVE · "+first.str("score_source")+" · "+exClock(first.optLong("score_observed_at")),fontSize=10.sp,color=ExMuted)
                }else if(reported)Text("Rezultat · "+first.str("result_source"),fontSize=10.sp,color=ExMuted)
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
        item{Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(7.dp)){
            Text("ISTORIC COTE · D1",fontSize=10.sp,fontWeight=FontWeight.Bold,color=ExMuted,modifier=Modifier.padding(horizontal=4.dp))
            if(error.isNotBlank())Text(error,fontSize=11.sp,color=ExAmber)
            if(graph!=null){key(chosen.str("operator_id")){ExternalSeismicPro(graph,chosen.str("operator"))};Text("D1 · "+graph.optInt("total_points")+" capturi stocate"+(if(graph.optBoolean("downsampled"))" · afișare eșantionată" else " · istoric integral"),fontSize=10.sp,color=ExMuted)}
            else Text(if(error.isBlank())"Grafic în încărcare…" else "Grafic indisponibil",fontSize=12.sp,color=ExMuted)
        }}
        item{ExCard{
            Text("Cronologie operatori",fontSize=18.sp,fontWeight=FontWeight.Bold)
            Text(group.size.toString()+" confirmări ale acestui meci · selectează operatorul",fontSize=11.sp,color=ExMuted)
            group.forEachIndexed{index,r->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).sportsTap{select(r.str("operator_id"))}.background(if(chosen.str("operator_id")==r.str("operator_id"))Color(0xFF294861) else Color.Transparent).padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                    Text((index+1).toString().padStart(2,'0'),fontSize=13.sp,color=ExBlue,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)){Text(r.str("operator"),fontSize=15.sp,fontWeight=FontWeight.SemiBold);Text(exClock(r.optLong("first_hit"))+" · "+fingerprint(r.str("fingerprint")),fontSize=10.sp,color=ExMuted)}
                    val delta=(r.optLong("first_hit")-first.optLong("first_hit")).coerceAtLeast(0)
                    Text(if(index==0)"Prima" else "+"+(delta/60)+"m "+(delta%60)+"s",fontSize=11.sp,color=ExBlue)
                }
            }
            Text("Descoperit local "+exClock(chosen.optLong("discovered_at"))+" · OddsPlot",fontSize=10.sp,color=ExMuted)
        }}
        item{ExCard{ExternalAllMatchOperators(first.str("match_id"))}}
        item{ExCard{ExternalMatchContext(first.str("match_id"))}}
    }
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


@Composable private fun EarlyExtremeTag(r:JSONObject){
    val hit=r.optLong("first_hit");val kickoff=r.optLong("kickoff");val lead=kickoff-hit
    if(hit>0&&lead>36000L){
        val warning=Color(0xFFF18A95)
        Text("⛔ DETECTAT >10h · "+(lead/3600L)+"h "+((lead/60L)%60L)+"m",modifier=Modifier.clip(RoundedCornerShape(7.dp)).background(warning.copy(alpha=.12f)).padding(horizontal=8.dp,vertical=5.dp),fontSize=11.sp,fontWeight=FontWeight.Bold,color=warning)
    }
}


@Composable internal fun ExternalOperatorCoverage(coverage:List<JSONObject>){
    if(coverage.isEmpty())Text("Catalog operatori indisponibil",fontSize=11.sp,color=ExMuted)
    coverage.forEach{r->
        val jobs=r.optInt("history_jobs");val checked=r.optInt("history_checked")
        Row(Modifier.fillMaxWidth().padding(vertical=3.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text(r.str("operator"),fontSize=13.sp,fontWeight=FontWeight.SemiBold)
                Text(r.optInt("active_rows").toString()+" premeci · "+r.optInt("confirmations")+" confirmări istorice",fontSize=10.sp,color=ExMuted)
                Text(if(r.optLong("latest_quote")>0)"Cotă: "+exClock(r.optLong("latest_quote"),true) else "Nicio cotă viitoare",fontSize=10.sp,color=ExMuted)
            }
            Text(if(jobs>0)"$checked/$jobs" else "—",fontSize=12.sp,color=ExBlue)
        }
        if(jobs>0)LinearProgressIndicator(progress={(checked.toFloat()/jobs).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(3.dp),color=ExBlue,trackColor=ExBlue.copy(alpha=.12f))
    }
}
@Composable internal fun ExternalAllMatchOperators(matchId:String){
    var open by remember(matchId){mutableStateOf(false)}
    var data by remember(matchId){mutableStateOf<JSONObject?>(null)}
    var problem by remember(matchId){mutableStateOf("")}
    var book by remember(matchId){mutableStateOf("")}
    var graph by remember(matchId){mutableStateOf<JSONObject?>(null)}
    var graphProblem by remember(matchId){mutableStateOf("")}
    LaunchedEffect(matchId,open){
        if(!open||!matchId.matches(Regex("[A-Za-z0-9_-]{1,80}")))return@LaunchedEffect
        while(true){
            try{val result=externalRead("/mobile/v1/match-operators?match="+matchId);check(result.str("match_id")==matchId);data=result;problem=""}catch(e:CancellationException){throw e}catch(e:Exception){problem="Operatori indisponibili · ultima captură păstrată"}
            delay(30000)
        }
    }
    LaunchedEffect(matchId,book,open){
        graph=null;graphProblem=""
        if(!open||!book.matches(Regex("[0-9]{1,10}")))return@LaunchedEffect
        try{val result=externalRead("/mobile/v1/mover-graph?match="+matchId+"&operator="+book);check(result.str("match_id")==matchId&&result.str("operator_id")==book);graph=result}catch(e:CancellationException){throw e}catch(e:Exception){graphProblem="Istoric indisponibil în D1"}
    }
    val rows=data?.optJSONArray("rows")?.entries().orEmpty()
    TextButton(onClick={open=!open}){Text("Toți operatorii"+(if(rows.isNotEmpty())" · "+rows.size else "")+(if(open)"  ⌃" else "  ⌄"),color=ExBlue,fontWeight=FontWeight.Bold)}
    if(open){
        Text("Comparație cote · distinctă de cronologia confirmărilor",fontSize=11.sp,color=ExMuted)
        if(problem.isNotBlank())Text(problem,fontSize=11.sp,color=ExAmber)
        if(data==null&&problem.isBlank())Text("Se încarcă…",fontSize=11.sp,color=ExMuted)
        rows.forEach{r->
            val state=r.str("series_status")
            val label=when(state){"EXTREME"->"Extrem confirmat";"HISTORY_VERIFIED"->"Istoric verificat";"CATALOG"->"Catalog · neverificat";"REVIEW"->"Integritate în revizuire";else->"Fără cote pentru acest meci"}
            HorizontalDivider(color=ExMuted.copy(alpha=.15f))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text(r.str("operator"),fontSize=14.sp,fontWeight=FontWeight.Bold,color=ExText)
                    Text(label,fontSize=10.sp,color=if(state=="EXTREME")ExGreen else if(state=="REVIEW")ExAmber else ExMuted)
                }
                if(r.optBoolean("graph_available"))TextButton(onClick={book=if(book==r.str("operator_id"))"" else r.str("operator_id")}){Text(if(book==r.str("operator_id"))"Închide" else "Grafic",color=ExBlue)}
            }
            if(state!="UNAVAILABLE"&&state!="REVIEW"){
                Text("Inițială: "+triple(r,"opening_"),fontSize=11.sp,color=ExMuted)
                Text("Ultima: "+triple(r)+" · "+exClock(r.optLong("captured_at"),true),fontSize=12.sp,color=ExText)
            }
            if(book==r.str("operator_id")&&state!="REVIEW"){
                val current=graph?.takeIf{it.str("operator_id")==book}
                if(current!=null){
                    Text(if(current.str("series_quality")=="CHECKED_HISTORY")"Istoric verificat" else "Capturi catalog · istoric parțial",fontSize=10.sp,color=ExMuted)
                    ExternalSeismicPro(current,r.str("operator"))
                }else Text(graphProblem.ifBlank{"Se încarcă graficul…"},fontSize=11.sp,color=ExMuted)
            }
        }
    }
}

@Composable private fun ExternalMatchContext(matchId:String){
    var data by remember(matchId){mutableStateOf<JSONObject?>(null)}
    var error by remember(matchId){mutableStateOf("")}
    LaunchedEffect(matchId){
        if(!matchId.matches(Regex("[A-Za-z0-9_-]{1,80}")))return@LaunchedEffect
        try{val r=externalRead("/mobile/v1/match-context?match="+matchId);check(r.str("match_id")==matchId);data=r}catch(e:CancellationException){throw e}catch(e:Exception){error="Istoric OddsPlot indisponibil"}
    }
    Text("Context sportiv · OddsPlot",fontSize=18.sp,fontWeight=FontWeight.Bold)
    val context=data
    if(context==null){Text(error.ifBlank{"Se încarcă istoricul disponibil…"},fontSize=11.sp,color=ExMuted)}
    else{
        listOf("home","away").forEach{k->
            val t=context.optJSONObject(k)
            if(t!=null){
                Text(t.str("name").ifBlank{if(k=="home")"Gazde" else "Oaspeți"},fontSize=15.sp,color=ExBlue,fontWeight=FontWeight.Bold)
                val stat=t.optJSONObject("stats")
                val n=stat?.optInt("played")?:0
                Text("Eșantion: "+n+" meciuri înainte de start"+(if(t.optBoolean("stale"))" · cache vechi" else ""),fontSize=10.sp,color=ExMuted)
                if(n>0&&stat!=null){
                    Text("V/E/Î "+stat.optInt("wins")+"/"+stat.optInt("draws")+"/"+stat.optInt("losses")+" · Goluri "+stat.optInt("gf")+":"+stat.optInt("ga"),fontSize=12.sp)
                    Text("BTTS "+stat.optInt("btts")+"/"+n+" · Peste 2,5 "+stat.optInt("over25")+"/"+n,fontSize=11.sp,color=ExMuted)
                    Text("Acasă "+stat.optInt("home_wins")+"/"+stat.optInt("home_played")+" victorii · Deplasare "+stat.optInt("away_wins")+"/"+stat.optInt("away_played"),fontSize=11.sp,color=ExMuted)
                }else Text("Fără rezultate disponibile în eșantion",fontSize=11.sp,color=ExMuted)
                t.optJSONArray("recent")?.entries().orEmpty().forEach{m->
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){Text(m.str("home")+" – "+m.str("away"),fontSize=12.sp);Text(exClock(m.optLong("kickoff"),true),fontSize=10.sp,color=ExMuted)}
                        Text(m.str("home_score")+":"+m.str("away_score"),fontSize=15.sp,fontWeight=FontWeight.Bold)
                    }
                }
                HorizontalDivider(color=ExMuted.copy(alpha=.15f))
            }
        }
        Text("H2H · întâlniri directe disponibile",fontSize=14.sp,fontWeight=FontWeight.Bold,color=ExBlue)
        val h=context.optJSONArray("h2h")?.entries().orEmpty()
        if(h.isEmpty())Text("Nicio întâlnire directă în eșantionul furnizat",fontSize=11.sp,color=ExMuted)
        h.forEach{m->Text(exClock(m.optLong("kickoff"),true)+" · "+m.str("home")+" "+m.str("home_score")+":"+m.str("away_score")+" "+m.str("away"),fontSize=12.sp)}
        Text("Istoric parțial · nu reprezintă clasamentul complet al sezonului.",fontSize=10.sp,color=ExMuted)
    }
}
