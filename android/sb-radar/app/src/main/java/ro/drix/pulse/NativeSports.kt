package ro.drix.pulse

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.function.Consumer
import kotlin.math.abs

private val Bg = Color(0xFF0B1119)
private val Panel = Color(0xFF1D2A38)
private val Mint = Color(0xFF8CDBCA)
private val Muted = Color(0xFFA8BBCD)
private val Shape = RoundedCornerShape(16.dp)
private fun JSONObject.str(key: String) = if(isNull(key)) "" else optString(key)
private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }
private fun JSONArray.strings() = (0 until length()).mapNotNull { if(isNull(it)) null else optString(it).takeIf(String::isNotBlank) }
private fun fmt(v: Double) = if(v.isFinite()) String.format(Locale.forLanguageTag("ro-RO"),"%.2f",v) else "—"
private fun date(v: String) = runCatching { DateTimeFormatter.ofPattern("dd.MM · HH:mm").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.parse(v)) }.getOrDefault("—")
private fun idOf(row: JSONObject) = row.str("sb_event_id").takeIf { it.matches(Regex("[0-9]{1,16}")) }
private suspend fun request(a: MainActivity, path: String): JSONObject = withContext(Dispatchers.IO) {
    val token = MainActivity.token(a)
    check(token.isNotBlank()) { "Acces autorizat necesar" }
    val raw = MainActivity.readHttp(MainActivity.BASE + path, token, null)
    JSONObject(raw).also { check(!it.has("error")) { "Date indisponibile" } }
}

object NativeSports {
    @JvmStatic fun create(activity: MainActivity, initialId: String?, legacy: Consumer<String?>): ComposeView =
        ComposeView(activity).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                MaterialTheme(colorScheme = darkColorScheme(primary = Mint, onPrimary = Color(0xFF102921), background = Bg, onBackground = Color(0xFFF0F5F9), surface = Panel, onSurface = Color(0xFFF0F5F9), onSurfaceVariant = Muted, secondaryContainer = Color(0xFF29444D), onSecondaryContainer = Color(0xFFE1F4F4))) {
                    Surface(modifier = Modifier.fillMaxSize(), color = Bg, contentColor = Color(0xFFF0F5F9)) {
                        SportsScreen(activity, initialId, { legacy.accept(it) })
                    }
                }
            }
        }
}

@Composable
private fun SportsScreen(a: MainActivity, initialId: String?, legacy: (String?) -> Unit) {
    var hours by remember { mutableIntStateOf(6) }
    var selected by remember { mutableStateOf(initialId) }
    var rank by remember { mutableStateOf<JSONObject?>(null) }
    var rankHours by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var updated by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val cache = remember { linkedMapOf<String, Pair<Long,JSONObject>>() }
    val haptic = LocalHapticFeedback.current
    val current = selected
    val rows = rank?.optJSONArray("rows")?.objects()?.take(3).orEmpty()
    val deck = rows.mapNotNull(::idOf)
    fun choose(id: String?) {
        if(id==selected) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        selected=id;page=0;error="";updated=""
        detail=id?.let { cache[it]?.takeIf { p -> System.currentTimeMillis()-p.first < 30000 }?.second }
    }
    fun step(delta:Int) {
        val pos=deck.indexOf(selected)
        if(pos>=0) deck.getOrNull(pos+delta)?.let { choose(it) }
    }
    BackHandler { if(selected!=null) choose(null) else legacy(null) }
    LaunchedEffect(hours, current, refresh) {
        error=""
        if(current==null && rankHours!=hours) rank=null
        a.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while(true) {
                try {
                    if(current==null) {
                        val data=request(a,"/api/mobile/cutremur-ranking?hours="+hours)
                        if(selected==null){rank=data;rankHours=hours}
                    } else {
                        val data=request(a,"/api/mobile/cutremur-match?event_id="+current)
                        check(data.optJSONObject("match")?.str("event_id")==current) { "Identitate meci neconfirmată" }
                        if(selected==current) {
                            detail=data
                            cache.remove(current)
                            cache[current]=System.currentTimeMillis() to data
                            while(cache.size>5) cache.remove(cache.keys.first())
                        }
                    }
                    error="";updated=DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.now())
                } catch(e: CancellationException) { throw e }
                  catch(e: Exception) { error="Sincronizare nereușită · verifică accesul sau conexiunea." }
                delay(if(current==null && hours>6) 60000L else 30000L)
            }
        }
    }
    Column(Modifier.fillMaxSize().background(Bg).padding(horizontal=14.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=11.dp),verticalAlignment=Alignment.CenterVertically) {
            if(current!=null) TextButton(onClick={choose(null)}) { Text("‹ Înapoi") }
            Column(Modifier.weight(1f)) {
                Text(if(current==null) "SB RADAR" else "Fișa meciului",fontSize=22.sp,fontWeight=FontWeight.Bold)
                Text(if(current==null) "CUTREMUR · COMPOSE" else if(deck.indexOf(current)>=0) "${deck.indexOf(current)+1} / ${deck.size}" else "Date sportive",color=Muted,fontSize=11.sp)
            }
            TextButton(onClick={refresh++}) { Text("↻",fontSize=23.sp) }
        }
        if(error.isNotBlank()) Text(error + if(updated.isNotBlank()) " · Date anterioare" else "",color=Color(0xFFFFC38A),fontSize=12.sp,modifier=Modifier.padding(bottom=6.dp))
        if(updated.isNotBlank()) Text("Ultima sincronizare: "+updated,color=Muted,fontSize=11.sp)
        AnimatedContent(targetState=current,label="match-navigation",modifier=Modifier.weight(1f)) { target ->
            if(target==null) {
                LazyColumn(state=listState,verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(vertical=12.dp)) {
                    item {
                        Button(onClick={legacy(null)},modifier=Modifier.fillMaxWidth()) { Text("Monitor complet · secțiunile existente") }
                        Spacer(Modifier.height(9.dp))
                        Text("Top 3 · istoric piață",fontSize=19.sp,fontWeight=FontWeight.SemiBold)
                        val feed=rank?.optJSONObject("feeds")?.optJSONObject("SUPERBET")
                        Text("Superbet: "+(feed?.str("status")?.ifBlank{"—"} ?: "—"),color=Muted,fontSize=12.sp)
                        Row(horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                            listOf(1,3,6,12,24,48).forEach { h ->
                                FilterChip(selected=hours==h,onClick={hours=h},label={Text("${h}h",fontSize=11.sp)},modifier=Modifier.weight(1f))
                            }
                        }
                    }
                    if(rank==null) item { Loading(error, {refresh++}) }
                    else if(rows.isEmpty()) item { Text("Niciun meci disponibil în interval.") }
                    itemsIndexed(rows,key={index,row->idOf(row)?:index.toString()}) { index,row ->
                        val id=idOf(row)
                        Column(Modifier.fillMaxWidth().clip(Shape).background(Brush.linearGradient(listOf(Color(0xFF24433F),Panel))).clickable(enabled=id!=null){choose(id)}.padding(14.dp)) {
                            Text("#${index+1}  "+row.str("fixture").replace("·"," — "),fontWeight=FontWeight.Bold,fontSize=16.sp)
                            Text("Mișcare istorică · "+fmt(row.optDouble("progress"))+"%",color=Mint,fontSize=14.sp)
                            OddsRow(listOf(row.optDouble("current1"),row.optDouble("currentx"),row.optDouble("current2")))
                            Text("Captură: "+date(row.str("current_utc")),color=Muted,fontSize=11.sp)
                        }
                    }
                }
            } else {
                val d=detail?.takeIf{it.optJSONObject("match")?.str("event_id")==target}
                key(target) {
                    LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=10.dp)) {
                        if(d==null) item { Loading(error,{refresh++});TextButton(onClick={legacy(target)}){Text("Deschide fișa completă")} }
                        else {
                            item {
                                MatchHero(d, {step(it)})
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                                    TextButton(enabled=deck.indexOf(target)>0,onClick={step(-1)}){Text("‹ Anterior")}
                                    TextButton(enabled=deck.indexOf(target)>=0 && deck.indexOf(target)<deck.lastIndex,onClick={step(1)}){Text("Următor ›")}
                                }
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                    listOf("Rezumat","Cote","XI").forEachIndexed { index,label ->
                                        FilterChip(selected=page==index,onClick={page=index},label={Text(label)},modifier=Modifier.weight(1f))
                                    }
                                }
                            }
                            item {
                                when(page) {
                                    0 -> Summary(d)
                                    1 -> HistoryChart(d)
                                    2 -> Teams(d)
                                }
                            }
                            item { OutlinedButton(onClick={legacy(target)},modifier=Modifier.fillMaxWidth()) { Text("Fișa completă · știri, timeline, replay") } }
                        }
                    }
                }
            }
        }
    }
}
@Composable private fun Loading(error:String,retry:()->Unit){
    Column(Modifier.fillMaxWidth().clip(Shape).background(Panel).padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally){
        if(error.isBlank()) { CircularProgressIndicator(Modifier.size(24.dp));Text("Se sincronizează datele…",fontSize=12.sp,modifier=Modifier.padding(top=10.dp)) }
        else TextButton(onClick=retry){Text("Reîncearcă")}
    }
}
@Composable private fun OddsRow(values:List<Double>){
    Row(Modifier.fillMaxWidth().padding(vertical=7.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        values.forEachIndexed{ i,v ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(Color(0xFF14212D)).padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text(listOf("1","X","2")[i],color=Muted,fontSize=11.sp)
                Text(fmt(v),fontWeight=FontWeight.Bold,fontSize=19.sp)
            }
        }
    }
}
private fun safeColor(v:String,fallback:Color):Color {
    if(!v.matches(Regex("#[0-9a-fA-F]{8}")))return fallback
    return runCatching{Color(android.graphics.Color.parseColor("#"+v.takeLast(2)+v.substring(1,7)))}.getOrDefault(fallback)
}
@Composable private fun Crest(team:JSONObject?,name:String){
    val url=team?.str("logo").orEmpty()
    val bitmap by produceState<android.graphics.Bitmap?>(null,url){
        value=null
        if(url.isNotBlank()) value=withContext(Dispatchers.IO){
            runCatching{
                val u=URL(url)
                check(u.protocol=="https" && u.host in setOf("images.seeklogo.com","www.footylogos.com","superliga.fra1.digitaloceanspaces.com","a.espncdn.com"))
                val c=u.openConnection() as HttpURLConnection
                try { c.connectTimeout=5000;c.readTimeout=5000;c.instanceFollowRedirects=false
                    check(c.responseCode==200);check(c.contentLengthLong in 1..524288)
                    c.inputStream.use{BitmapFactory.decodeStream(it)}
                }finally{c.disconnect()}
            }.getOrNull()
        }
    }
    if(bitmap!=null) Image(bitmap!!.asImageBitmap(),contentDescription="Sigla "+name,modifier=Modifier.size(54.dp))
    else Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF3B4D60)),contentAlignment=Alignment.Center){Text(name.split(" ").take(3).mapNotNull{it.firstOrNull()}.joinToString("").uppercase(),fontWeight=FontWeight.Bold)}
}
@Composable private fun MatchHero(d:JSONObject,step:(Int)->Unit){
    val h=d.optJSONObject("header");val match=d.optJSONObject("match")
    val names=match?.str("fixture").orEmpty().split("·")
    val home=h?.optJSONObject("home");val away=h?.optJSONObject("away")
    val hName=home?.str("name")?.ifBlank{names.firstOrNull().orEmpty()}?:names.firstOrNull().orEmpty()
    val aName=away?.str("name")?.ifBlank{names.getOrNull(1).orEmpty()}?:names.getOrNull(1).orEmpty()
    val status=h?.str("status").orEmpty()
    val score=h?.optJSONArray("score")
    val scoreText=if(score?.length()==2) score.optString(0)+" – "+score.optString(1) else if(status=="SCHEDULED") "VS" else "—"
    val state=when(status){"LIVE"->"LIVE "+(h?.str("minute").orEmpty()).let{if(it.isBlank())"" else it+"′"};"HALFTIME"->"PAUZĂ";"FINAL"->"FINAL";"SCHEDULED"->"PROGRAMAT";"POSTPONED"->"AMÂNAT";"SUSPENDED"->"SUSPENDAT";"CANCELLED","CANCELED"->"ANULAT";else->"NECONFIRMAT"}
    var delta by remember { mutableFloatStateOf(0f) }
    Column(Modifier.fillMaxWidth().clip(Shape).background(Brush.linearGradient(listOf(safeColor(home?.str("color").orEmpty(),Color(0xFF63303E)),safeColor(away?.str("color").orEmpty(),Color(0xFF253E60))))).pointerInput(step){
        detectHorizontalDragGestures(onDragStart={delta=0f},onDragEnd={if(abs(delta)>85f)step(if(delta<0)1 else -1);delta=0f},onDragCancel={delta=0f}){_,amount->delta+=amount}
    }.padding(14.dp),horizontalAlignment=Alignment.CenterHorizontally){
        Text(h?.str("league")?.ifBlank{"Fotbal"}?:"Fotbal",fontSize=11.sp,color=Muted)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){Crest(home,hName);Text(hName,textAlign=TextAlign.Center,fontWeight=FontWeight.Bold,fontSize=13.sp)}
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                Text(state,color=Mint,fontSize=10.sp,fontWeight=FontWeight.SemiBold)
                AnimatedContent(scoreText,label="score"){Text(it,fontSize=29.sp,fontWeight=FontWeight.Bold)}
                Text(date(match?.str("kickoff_utc").orEmpty()),fontSize=10.sp,color=Muted)
            }
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){Crest(away,aName);Text(aName,textAlign=TextAlign.Center,fontWeight=FontWeight.Bold,fontSize=13.sp)}
        }
        val market=d.optJSONObject("parallel")?.optJSONObject("superbet")?.optJSONObject("current")
        if(market!=null) OddsRow(listOf("p1","px","p2").map{market.optDouble(it)})
    }
}
@Composable private fun Summary(d:JSONObject){
    Column(Modifier.fillMaxWidth().clip(Shape).background(Panel).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("Obiective sportive",fontSize=18.sp,fontWeight=FontWeight.Bold)
        val sides=d.optJSONObject("objectives")?.optJSONArray("sides")?.objects().orEmpty()
        if(sides.isEmpty())Text("Context sportiv necercetat.",color=Muted)
        sides.forEach{ s ->Text(s.str("club")+" · "+s.str("label"),fontWeight=FontWeight.SemiBold);Text(s.str("summary"),fontSize=13.sp,color=Muted)}
        Text("Capturi disponibile: "+(d.optJSONArray("snapshots")?.length()?:0),color=Muted,fontSize=12.sp)
    }
}
@Composable private fun HistoryChart(d:JSONObject){
    val snaps=d.optJSONArray("snapshots")?.objects().orEmpty()
    val points=snaps.mapNotNull { row ->
        val v=listOf("p1","px","p2").map{row.optDouble(it)}
        if(v.all{it.isFinite()&&it>1})v else null
    }.takeLast(300)
    Column(Modifier.fillMaxWidth().clip(Shape).background(Panel).padding(12.dp)){
        Text("Istoric 1X2 · Superbet",fontWeight=FontWeight.Bold)
        if(points.size<2){Text("Istoric insuficient.",color=Muted);return@Column}
        val min=points.flatten().minOrNull()?:1.0;val max=points.flatten().maxOrNull()?:min+1
        val colors=listOf(Mint,Color(0xFFFFCD86),Color(0xFF94B8F4))
        Canvas(Modifier.fillMaxWidth().height(170.dp).padding(vertical=12.dp)){
            for(j in 0..4){val y=size.height*j/4;drawLine(Color.White.copy(alpha=.09f),Offset(0f,y),Offset(size.width,y))}
            for(k in 0..2) for(i in 1 until points.size){
                fun pt(n:Int)=Offset(size.width*n/(points.size-1),size.height*(1-((points[n][k]-min)/((max-min).coerceAtLeast(.001))).toFloat()))
                drawLine(colors[k],pt(i-1),pt(i),strokeWidth=3f)
            }
        }
        OddsRow(points.last())
        Text("Succesiune capturi · maxim 300 puncte",fontSize=11.sp,color=Muted)
    }
}
@Composable private fun Teams(d:JSONObject){
    val ed=d.optJSONObject("header")?.optJSONObject("editorial")
    val xi=ed?.optJSONObject("lineups")
    val rotation=ed?.optJSONObject("rotation")
    Column(Modifier.fillMaxWidth().clip(Shape).background(Panel).padding(12.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
        Text("Echipe de start",fontWeight=FontWeight.Bold,fontSize=18.sp)
        Text(if(xi==null)"XI indisponibil" else if(xi.str("evidence")=="XI_CONFIRMED")"XI confirmat" else "XI raportat de surse",color=Muted,fontSize=12.sp)
        val home=xi?.optJSONObject("home");val away=xi?.optJSONObject("away")
        if(home!=null || away!=null){
            Column(Modifier.fillMaxWidth().clip(Shape).background(Color(0xFF1B493B)).padding(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                PitchSide(home,false);HorizontalDivider(color=Color.White.copy(alpha=.4f));PitchSide(away,true)
            }
        }
        for(side in listOf("home","away")){
            val name=d.optJSONObject("header")?.optJSONObject(side)?.str("name")?:side
            val r=rotation?.optJSONObject(side)
            Text(name,fontWeight=FontWeight.SemiBold)
            Text(if(r==null)"Rotații neconfirmate" else r.str("changed")+" / 11 schimbați · "+r.str("comparison_date"),color=Mint)
            val team=xi?.optJSONObject(side);team?.optJSONArray("starting_xi")?.strings()?.let{Text(it.joinToString(" · "),fontSize=12.sp,color=Muted)}
        }
        Text("Sursele și detaliile integrale rămân în fișa completă.",fontSize=11.sp,color=Muted)
    }
}
@Composable private fun PitchSide(team:JSONObject?,away:Boolean){
    val players=team?.optJSONArray("starting_xi")?.strings().orEmpty()
    val f=team?.str("formation").orEmpty()
    val counts=f.split("-").mapNotNull{it.toIntOrNull()}
    if(players.size!=11||counts.sum()!=10){Text("Poziții tactice indisponibile",fontSize=12.sp,color=Muted);return}
    val lines=(listOf(1)+counts).mapIndexed{ index,n->val offset=(listOf(1)+counts).take(index).sum();players.drop(offset).take(n)}
    Text(f,fontSize=11.sp,color=Muted)
    (if(away)lines.reversed() else lines).forEach{ line->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
            line.forEach{p->Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){Box(Modifier.size(19.dp).clip(RoundedCornerShape(50)).background(if(away)Color(0xFFE7C46B) else Color(0xFFC7A3F2)));Text(p.substringAfterLast(" "),fontSize=9.sp,textAlign=TextAlign.Center)}}
        }
    }
}
