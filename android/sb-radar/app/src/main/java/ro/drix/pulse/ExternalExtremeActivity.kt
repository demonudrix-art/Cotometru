package ro.drix.pulse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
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
private val ExBg = SportsVisual.bg
private val ExPanel = SportsVisual.panel
private val ExText = SportsVisual.text
private val ExMuted = SportsVisual.muted
private val ExBlue = SportsVisual.blue
private val ExPurple=Color(0xFFB7A1FA)
private val ExGreen = SportsVisual.green
private val ExAmber = SportsVisual.gold
private val ExRound = SportsVisual.shape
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
    private var requestedMatch by mutableStateOf("")
    private var requestedBook by mutableStateOf("")
    private var openRevision by mutableIntStateOf(0)
    private fun consumeIntent(value:android.content.Intent){
        requestedMatch=value.getStringExtra("external_match_id").orEmpty()
        requestedBook=value.getStringExtra("operator_id").orEmpty()
        openRevision++
    }
    override fun onNewIntent(intent:android.content.Intent){
        super.onNewIntent(intent);setIntent(intent);consumeIntent(intent)
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        ExternalExtremeNotifier.ensureChannel(this)
        consumeIntent(intent)
        setContent{
            MaterialTheme(colorScheme=darkColorScheme(primary=ExBlue,onPrimary=ExBg,background=ExBg,onBackground=ExText,surface=ExPanel,onSurface=ExText)){
                Surface(Modifier.fillMaxSize(),color=ExBg,contentColor=ExText){key(openRevision){ExternalScreen(this,requestedMatch,requestedBook)}}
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
    var section by remember{mutableStateOf("Radar")}
    var matchFilter by remember{mutableStateOf("Toate")}
    var receiptFilter by remember{mutableStateOf("Toate")}
    var byOperator by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val tabs=listOf("Radar","Meciuri","Simulări","Operatori")
    LaunchedEffect(revision){
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
            while(true){
                try{overview=externalRead("/mobile/v1/overview");error=""}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Sursă indisponibilă"}
                delay(30000)
            }
        }
    }
    val rows=overview?.optJSONArray("rows")?.entries().orEmpty()
    val now=Instant.now().epochSecond
    val groups=rows.groupBy{it.str("match_id")}.values.map{it.sortedBy{r->r.optLong("first_hit")}}.filter{it.isNotEmpty()}
    val current=groups.filter{externalObservationActive(it.first(),now)}.sortedWith(compareBy<List<JSONObject>>{if(exLive(it.first()))0 else 1}.thenBy{it.first().optLong("kickoff")})
    val history=groups.filter{!externalObservationActive(it.first(),now)}.sortedByDescending{it.first().optLong("kickoff")}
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
    val enter=remember{Animatable(if(SportsMotion.enabled(activity))0f else 1f)}
    LaunchedEffect(Unit){enter.animateTo(1f,tween(300,easing=androidx.compose.animation.core.CubicBezierEasing(.18f,.83f,.2f,1f)))}
    Column(Modifier.fillMaxSize().background(SportsVisual.backdrop()).graphicsLayer{alpha=.65f+.35f*enter.value;translationX=-(1f-enter.value)*22.dp.toPx()}.padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            TextButton(onClick={activity.finish()},contentPadding=PaddingValues(0.dp)){Text("‹  Radar",color=ExBlue,fontWeight=FontWeight.Bold)}
            Spacer(Modifier.weight(1f))
            Text(if(fresh)"● ODDSPLOT" else "○ ODDSPLOT",fontSize=10.sp,fontWeight=FontWeight.Bold,color=if(fresh)ExGreen else ExAmber)
            TextButton(onClick={revision++}){Text("↻",fontSize=23.sp,color=ExBlue)}
        }
        Text("Cutremur Extrem Extern",fontSize=28.sp,fontWeight=FontWeight.Bold,color=ExText)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            ExMetric("Active",if(overview==null)"—" else current.size.toString(),Modifier.weight(1f))
            ExMetric("Arhivă",if(overview==null)"—" else history.size.toString(),Modifier.weight(1f))
            ExMetric("Operatori",counts?.str("operators").orEmpty(),Modifier.weight(1f))
        }
        Text(if(overview==null)"Sincronizare…" else rows.size.toString()+" confirmări totale · "+(if(fresh)"Actualizat "+exClock(last?.optLong("finished_at")?:0) else "Ultimele date disponibile"),fontSize=10.sp,color=ExMuted)
        if(error.isNotBlank())Text("Ultima captură · "+error,color=ExAmber,fontSize=10.sp)
        ExternalSportsSegments(tabs,section){section=it}
        ExGlide(section,tabs,Modifier.weight(1f)){page->
            LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                when(page){
                    "Meciuri"->{
                        item{ExternalSportsSegments(listOf("Toate","Active","Arhivă"),matchFilter){matchFilter=it}}
                        val visible=when(matchFilter){"Active"->current;"Arhivă"->history;else->current+history}
                        if(overview!=null&&current.isEmpty()&&matchFilter!="Arhivă")item{ExCard{
                            Text("Niciun cutremur activ",fontSize=14.sp,fontWeight=FontWeight.Bold)
                            Text("Detecțiile finalizate rămân în arhivă. Monitorizarea continuă.",fontSize=11.sp,color=ExMuted)
                            if(matchFilter=="Active"&&history.isNotEmpty())TextButton(onClick={matchFilter="Arhivă"}){Text("Vezi arhiva · "+history.size+" meciuri ›",color=ExBlue)}
                        }}
                        if(visible.isEmpty()&&(overview==null||current.isNotEmpty()||matchFilter=="Arhivă"))item{ExCard{Text(if(overview==null)"Se încarcă…" else "Niciun meci în această secțiune",fontSize=15.sp,color=ExMuted)}}
                        items(visible,key={it.first().str("match_id")}){group->
                            val first=group.first()
                            if(matchFilter=="Toate"&&(group==visible.firstOrNull()||group==history.firstOrNull()))Text(if(externalObservationActive(first,now))"MECIURI ACTIVE" else "ARHIVĂ · "+history.size+" meciuri",fontSize=11.sp,fontWeight=FontWeight.Bold,color=ExMuted,modifier=Modifier.padding(vertical=4.dp))
                            ExCard(Modifier.sportsTap{expanded=first.str("match_id");selectedBook=first.str("operator_id")}){
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    Text(first.str("league"),fontSize=11.sp,color=ExMuted,modifier=Modifier.weight(1f))
                                    Text(if(exLive(first))exPhase(first) else if(first.str("status")=="FINISHED")"FINAL" else if(first.optLong("kickoff")>now)exClock(first.optLong("kickoff"),true) else "AȘTEPTARE SCOR",fontSize=10.sp,color=if(exLive(first))ExGreen else ExBlue,fontWeight=FontWeight.Bold)
                                }
                                ExScoreTeams(first,false)
                                EarlyExtremeTag(first)
                                val side=if(first.str("side")=="HOME")"1" else "2"
                                val other=if(side=="1")"2" else "1"
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    ExDelta("Scădere",first.optDouble("opening_"+side),first.optDouble("p"+side),ExGreen,Modifier.weight(1f))
                                    ExDelta("Creștere",first.optDouble("opening_"+other),first.optDouble("p"+other),ExAmber,Modifier.weight(1f))
                                }
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    Text(first.str("operator")+" · "+exClock(first.optLong("first_hit"))+" · "+group.size+" confirmări",fontSize=11.sp,color=ExMuted,modifier=Modifier.weight(1f))
                                    Text("Fișa ›",fontSize=13.sp,color=ExBlue,fontWeight=FontWeight.Bold)
                                }
                            }
                        }
                    }
                    "Radar"->{
                        item{
                            ExternalSportsSegments(listOf("Pe meci","Pe operator"),if(byOperator)"Pe operator" else "Pe meci"){byOperator=it=="Pe operator"}
                            ExternalSportsRadar(rows,receipts,now,byOperator){id,book->expanded=id;selectedBook=book}
                        }
                    }
                    "Simulări"->{
                        item{ExCard{
                            Text("Registru virtual · 50 lei",fontSize=16.sp,fontWeight=FontWeight.Bold)
                            ExternalSportsPerformance(overview?.optJSONObject("performance"))
                        }}
                        item{ExternalSportsSegments(listOf("Toate","LIVE","Programate","Istoric"),receiptFilter){receiptFilter=it}}
                        fun category(r:JSONObject)=when{!externalObservationActive(r,now)->"Istoric";r.optLong("kickoff")>now->"Programate";else->"LIVE"}
                        val categories=listOf("LIVE","Programate","Istoric")
                        val visible=receipts.filter{receiptFilter=="Toate"||category(it)==receiptFilter}.sortedWith(compareBy<JSONObject>{categories.indexOf(category(it))}.thenByDescending{it.optLong("kickoff")})
                        if(visible.isEmpty())item{ExCard{
                            Text(if(overview==null)"Se încarcă simulările…" else "Nicio simulare în această secțiune",fontSize=13.sp,color=ExMuted)
                            if(receiptFilter!="Toate"&&receipts.isNotEmpty())TextButton(onClick={receiptFilter="Toate"}){Text("Vezi toate simulările ›",color=ExBlue)}
                        }}
                        items(visible,key={"paper:"+it.str("match_id")}){r->
                            if(receiptFilter=="Toate"&&r==visible.firstOrNull{category(it)==category(r)})Text(category(r).uppercase(Locale.ROOT),fontSize=11.sp,fontWeight=FontWeight.Bold,color=ExMuted,modifier=Modifier.padding(vertical=4.dp))
                            ExternalSportsReceipt(r,now){expanded=r.str("match_id");selectedBook=r.str("operator_id")}
                        }
                    }
                    "Operatori"->{
                        item{ExCard{
                            val coverage=overview?.optJSONArray("coverage")?.entries().orEmpty()
                            Text("Operatori OddsPlot",fontSize=18.sp,fontWeight=FontWeight.Bold)
                            Text(coverage.size.toString()+" în catalog · "+coverage.count{it.optInt("active_rows")>0}+" cu meciuri viitoare",fontSize=12.sp,color=ExBlue)
                            ExternalOperatorCoverage(coverage)
                        }}
                        item{ExCard{
                            val dna=overview?.optJSONArray("dna")?.entries().orEmpty()
                            Text("Confirmări istorice",fontSize=17.sp,fontWeight=FontWeight.Bold)
                            if(dna.isEmpty())Text("Eșantion insuficient",fontSize=12.sp,color=ExMuted)
                            dna.forEach{r->
                                val shared=r.optInt("shared_matches");val first=r.optInt("first_shared")
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                    Column(Modifier.weight(1f)){Text(r.str("operator"),fontSize=13.sp,fontWeight=FontWeight.SemiBold);Text(r.optInt("detected_matches").toString()+" confirmări · "+shared+" cazuri comune",fontSize=10.sp,color=ExMuted)}
                                    Text(if(shared>0)first.toString()+"/"+shared else "—",fontSize=15.sp,color=ExBlue,fontWeight=FontWeight.Bold)
                                }
                            }
                            Text("Eșantion disponibil · nu indică liderul real al pieței.",fontSize=10.sp,color=ExMuted)
                        }}
                    }
                }
            }
        }
    }
}

@Composable private fun ExGlide(selected:String,tabs:List<String>,modifier:Modifier=Modifier,content:@Composable (String)->Unit){
    val motion=SportsMotion.enabled(LocalContext.current)
    AnimatedContent(targetState=selected,modifier=modifier,transitionSpec={
        val direction=if(tabs.indexOf(targetState)>=tabs.indexOf(initialState))1 else -1
        val ms=if(motion)320 else 0
        (slideInHorizontally(tween(ms,easing=SportsVisual.easing)){it*direction/3}+fadeIn(tween(if(motion)220 else 0))) togetherWith
        (slideOutHorizontally(tween(ms,easing=SportsVisual.easing)){-it*direction/3}+fadeOut(tween(if(motion)160 else 0)))
    },label="External section glide"){page->content(page)}
}

@Composable private fun ExScoreTeams(r:JSONObject,large:Boolean){
    val live=exLive(r)
    val final=r.str("status")=="FINISHED"&&!r.isNull("result_home")&&!r.isNull("result_away")
    listOf("home","away").forEachIndexed{idx,side->
        val name=r.str(side)
        val score=if(live)r.str("live_"+side) else if(final)r.str("result_"+side) else "—"
        Row(Modifier.fillMaxWidth().padding(vertical=if(large)5.dp else 1.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
            val color=if(idx==0)Color(0xFF80B8EF) else Color(0xFF7BDDC5)
            Box(Modifier.size(if(large)40.dp else 30.dp).clip(RoundedCornerShape(11.dp)).background(color.copy(alpha=.15f)),contentAlignment=Alignment.Center){
                Text(name.trim().split(" ").take(2).joinToString(""){it.take(1)}.uppercase(Locale.ROOT),fontSize=if(large)13.sp else 10.sp,fontWeight=FontWeight.Bold,color=color)
            }
            Text(name,modifier=Modifier.weight(1f),fontSize=if(large)23.sp else 17.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
            AnimatedContent(targetState=score,label="External score"){s->Text(s,fontSize=if(large)32.sp else 24.sp,fontWeight=FontWeight.Bold,color=ExText)}
        }
    }
    if(live){
        Row(verticalAlignment=Alignment.CenterVertically){Text(exPhase(r),fontSize=12.sp,color=ExGreen,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text(r.str("score_source")+" · "+exClock(r.optLong("score_observed_at")),fontSize=10.sp,color=ExMuted)}
        val progress by animateFloatAsState(if(r.str("live_period")=="HT").5f else (r.optInt("live_minute")/90f).coerceIn(0f,1f),label="Live timeline")
        if(!r.isNull("live_minute")||r.str("live_period")=="HT")LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth().height(4.dp),color=ExGreen,trackColor=ExGreen.copy(alpha=.13f))
    }else if(final)Text("FINAL · "+if(r.str("result_source").contains("VERIFIED")&&!r.str("result_source").contains("UNVERIFIED"))"scor verificat" else "scor raportat",fontSize=10.sp,color=ExMuted)
}
@Composable private fun ExHero(r:JSONObject){
    val live=exLive(r)
    val final=r.str("status")=="FINISHED"&&!r.isNull("result_home")&&!r.isNull("result_away")
    val phase=if(live)exPhase(r) else if(final)"FINAL" else if(r.optLong("kickoff")>Instant.now().epochSecond)"PROGRAMAT" else "SCOR NECONFIRMAT"
    Column(Modifier.fillMaxWidth().clip(SportsVisual.shape).background(SportsVisual.hero(Color(0xFF472B48),Color(0xFF1D4161))).padding(14.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(phase,fontSize=12.sp,fontWeight=FontWeight.Bold,color=if(live)ExGreen else ExText)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            listOf("home","away").forEach{side->
                val name=r.str(side)
                val score=if(live)r.str("live_"+side) else if(final)r.str("result_"+side) else "—"
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
                    AnimatedContent(targetState=score,label="Hero score"){s->Text(s,fontSize=48.sp,fontWeight=FontWeight.Bold,color=ExText)}
                    Box(Modifier.size(42.dp).clip(SportsVisual.smallShape).background(Color.White.copy(alpha=.13f)),contentAlignment=Alignment.Center){Text(name.trim().split(" ").take(2).joinToString(""){it.take(1)}.uppercase(Locale.ROOT),fontSize=15.sp,fontWeight=FontWeight.Bold,color=ExText)}
                    Text(name,fontSize=17.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,maxLines=3,overflow=TextOverflow.Ellipsis,color=ExText)
                }
            }
        }
        if(live){
            val progress by animateFloatAsState(if(r.str("live_period")=="HT").5f else (r.optInt("live_minute")/90f).coerceIn(0f,1f),label="Hero timeline")
            if(!r.isNull("live_minute")||r.str("live_period")=="HT")LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth().height(4.dp),color=ExGreen,trackColor=Color.White.copy(alpha=.14f))
            Text("Scor "+r.str("score_source")+" · "+exClock(r.optLong("score_observed_at")),fontSize=11.sp,color=ExMuted)
        }else if(final)Text(if(r.str("result_source").contains("VERIFIED")&&!r.str("result_source").contains("UNVERIFIED"))"Scor verificat" else "Scor raportat",fontSize=11.sp,color=ExMuted)
        else Text(exClock(r.optLong("kickoff"),true),fontSize=11.sp,color=ExMuted)
    }
}
@Composable private fun ExCard(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
    ExternalSportsPanel(modifier,content)
}
@Composable private fun ExMetric(label:String,value:String,modifier:Modifier){
    ExternalSportsMetric(label,value.ifBlank{"—"},modifier)
}
@Composable private fun ExternalMatchDetail(group:List<JSONObject>,chosen:JSONObject,graph:JSONObject?,error:String,back:()->Unit,select:(String)->Unit,refresh:()->Unit){
    val first=group.first()
    val tabs=listOf("Rezumat","Cote","Formă","H2H")
    var tab by remember(first.str("match_id")){mutableStateOf("Rezumat")}
    Column(Modifier.fillMaxSize().background(SportsVisual.backdrop()).padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            TextButton(onClick=back){Text("‹  Extern",color=ExBlue,fontWeight=FontWeight.Bold)}
            Spacer(Modifier.weight(1f));Text("FIȘĂ MECI",fontSize=10.sp,color=ExMuted,fontWeight=FontWeight.Bold)
            TextButton(onClick=refresh){Text("↻",fontSize=22.sp,color=ExBlue)}
        }
        ExCard{
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(first.str("league"),fontSize=11.sp,color=ExMuted,modifier=Modifier.weight(1f))
                Text(exClock(first.optLong("kickoff"),true),fontSize=11.sp,color=ExMuted)
            }
            ExHero(first)
        }
        ExternalSportsSegments(tabs,tab){tab=it}
        ExGlide(tab,tabs,Modifier.weight(1f)){page->
            LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                when(page){
                    "Rezumat"->{
                        item{ExCard{
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Text("CUTREMUR EXTREM",fontSize=12.sp,color=ExBlue,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                                Text(fingerprint(chosen.str("fingerprint")),fontSize=11.sp,color=ExMuted)
                            }
                            EarlyExtremeTag(first)
                            Text(chosen.str("operator")+" · "+group.size+" confirmări",fontSize=14.sp,fontWeight=FontWeight.Bold)
                            val down=if(chosen.str("side")=="HOME")"1" else "2";val up=if(down=="1")"2" else "1"
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                ExDelta("Scădere · "+down,chosen.optDouble("opening_"+down),chosen.optDouble("p"+down),ExGreen,Modifier.weight(1f))
                                ExDelta("Creștere · "+up,chosen.optDouble("opening_"+up),chosen.optDouble("p"+up),ExAmber,Modifier.weight(1f))
                            }
                            ExOdds(chosen)
                            Text("Anomalie "+exClock(chosen.optLong("first_hit"))+" · detectată "+exClock(chosen.optLong("discovered_at")),fontSize=11.sp,color=ExMuted)
                            TextButton(onClick={tab="Cote"}){Text("Vezi graficul complet ›",color=ExBlue,fontWeight=FontWeight.Bold)}
                        }}
                        if(!first.isNull("live_corners_home")&&!first.isNull("live_corners_away")&&exLive(first))item{ExCard{
                            Text("Statistici LIVE",fontSize=16.sp,fontWeight=FontWeight.Bold)
                            Row(verticalAlignment=Alignment.CenterVertically){Text("Cornere",fontSize=13.sp,color=ExMuted,modifier=Modifier.weight(1f));Text(first.str("live_corners_home")+" – "+first.str("live_corners_away"),fontSize=16.sp,fontWeight=FontWeight.Bold)}
                        }}
                    }
                    "Cote"->{
                        item{ExCard{
                            Text("Operatori confirmați",fontSize=16.sp,fontWeight=FontWeight.Bold)
                            group.forEach{r->
                                val selected=chosen.str("operator_id")==r.str("operator_id")
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if(selected)ExBlue.copy(alpha=.12f) else Color.Transparent).sportsTap{select(r.str("operator_id"))}.padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                                    Column(Modifier.weight(1f)){Text(r.str("operator"),fontSize=14.sp,fontWeight=FontWeight.Bold);Text(exClock(r.optLong("first_hit")),fontSize=11.sp,color=ExMuted)}
                                    Text(if(selected)"● Selectat" else "Grafic ›",fontSize=11.sp,color=ExBlue)
                                }
                            }
                        }}
                        item{Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
                            Text("ISTORIC COTE · D1",fontSize=10.sp,fontWeight=FontWeight.Bold,color=ExMuted)
                            if(error.isNotBlank())Text(error,fontSize=11.sp,color=ExAmber)
                            if(graph!=null){key(chosen.str("operator_id")){ExternalSeismicPro(graph,chosen.str("operator"))};Text(graph.optInt("total_points").toString()+" capturi stocate"+(if(graph.optBoolean("downsampled"))" · eșantionat" else ""),fontSize=10.sp,color=ExMuted)}
                            else Text(if(error.isBlank())"Grafic în încărcare…" else "Grafic indisponibil",fontSize=12.sp,color=ExMuted)
                        }}
                        item{ExCard{ExternalAllMatchOperators(first.str("match_id"))}}
                    }
                    "Formă","H2H"->item{ExternalMatchContext(first.str("match_id"),page)}
                }
            }
        }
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

@Composable private fun ExternalMatchContext(matchId:String,mode:String){
    var data by remember(matchId){mutableStateOf<JSONObject?>(null)}
    var error by remember(matchId){mutableStateOf("")}
    LaunchedEffect(matchId){
        if(!matchId.matches(Regex("[A-Za-z0-9_-]{1,80}")))return@LaunchedEffect
        try{val r=externalRead("/mobile/v1/match-context?match="+matchId);check(r.str("match_id")==matchId);data=r}catch(e:CancellationException){throw e}catch(e:Exception){error="Istoric OddsPlot indisponibil"}
    }
    val context=data
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        if(context==null)ExCard{Text(error.ifBlank{"Se încarcă istoricul disponibil…"},fontSize=12.sp,color=ExMuted)}
        else if(mode=="Formă"){
            listOf("home","away").forEach{k->
                val t=context.optJSONObject(k)
                if(t!=null)ExCard{
                    Text(t.str("name").ifBlank{if(k=="home")"Gazde" else "Oaspeți"},fontSize=19.sp,color=ExText,fontWeight=FontWeight.Bold)
                    val stat=t.optJSONObject("stats");val n=stat?.optInt("played")?:0
                    Text("Ultimele "+n+" meciuri disponibile"+(if(t.optBoolean("stale"))" · cache vechi" else ""),fontSize=11.sp,color=ExMuted)
                    if(n>0&&stat!=null){
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                            ExMetric("Victorii",stat.optInt("wins").toString(),Modifier.weight(1f));ExMetric("Egaluri",stat.optInt("draws").toString(),Modifier.weight(1f));ExMetric("Înfrângeri",stat.optInt("losses").toString(),Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                            ExMetric("Goluri",stat.optInt("gf").toString()+":"+stat.optInt("ga"),Modifier.weight(1f));ExMetric("BTTS",stat.optInt("btts").toString()+"/"+n,Modifier.weight(1f));ExMetric("Peste 2,5",stat.optInt("over25").toString()+"/"+n,Modifier.weight(1f))
                        }
                        Text("Acasă "+stat.optInt("home_wins")+"/"+stat.optInt("home_played")+" · Deplasare "+stat.optInt("away_wins")+"/"+stat.optInt("away_played"),fontSize=11.sp,color=ExMuted)
                    }
                    t.optJSONArray("recent")?.entries().orEmpty().forEach{m->
                        val home=m.str("home_id")==t.str("team_id");val gf=m.optInt(if(home)"home_score" else "away_score");val ga=m.optInt(if(home)"away_score" else "home_score")
                        val result=if(gf>ga)"V" else if(gf<ga)"Î" else "E";val tint=if(gf>ga)ExGreen else if(gf<ga)Color(0xFFF18A95) else ExMuted
                        HorizontalDivider(color=ExMuted.copy(alpha=.12f))
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                            Box(Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).background(tint.copy(alpha=.15f)),contentAlignment=Alignment.Center){Text(result,fontWeight=FontWeight.Bold,color=tint)}
                            Column(Modifier.weight(1f)){Text(m.str("home")+" – "+m.str("away"),fontSize=12.sp,fontWeight=FontWeight.Medium);Text(exClock(m.optLong("kickoff"),true),fontSize=10.sp,color=ExMuted)}
                            Text(m.str("home_score")+":"+m.str("away_score"),fontSize=16.sp,fontWeight=FontWeight.Bold)
                        }
                    }
                    if(n==0)Text("Niciun rezultat disponibil",fontSize=12.sp,color=ExMuted)
                }
            }
        }else ExCard{
            Text("Întâlniri directe",fontSize=18.sp,fontWeight=FontWeight.Bold)
            val h=context.optJSONArray("h2h")?.entries().orEmpty()
            if(h.isEmpty())Text("Nicio întâlnire directă în eșantionul OddsPlot",fontSize=12.sp,color=ExMuted)
            h.forEach{m->
                HorizontalDivider(color=ExMuted.copy(alpha=.12f))
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){Text(m.str("home")+" – "+m.str("away"),fontSize=13.sp,fontWeight=FontWeight.Medium);Text(exClock(m.optLong("kickoff"),true),fontSize=10.sp,color=ExMuted)}
                    Text(m.str("home_score")+":"+m.str("away_score"),fontSize=17.sp,fontWeight=FontWeight.Bold)
                }
            }
        }
        Text("OddsPlot · eșantion istoric disponibil, nu sezonul complet.",fontSize=10.sp,color=ExMuted)
    }
}
