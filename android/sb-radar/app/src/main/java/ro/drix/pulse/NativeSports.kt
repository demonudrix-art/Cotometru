package ro.drix.pulse

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.graphics.drawscope.clipRect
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

private val Bg = SportsVisual.bg
private val Panel = SportsVisual.panel
private val Mint = SportsVisual.green
private val Muted = SportsVisual.muted
private val Shape = SportsVisual.shape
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
    @JvmStatic fun createMatch(activity:MainActivity,id:String,deck:List<String>,close:Runnable,classic:Consumer<String>):ComposeView = createMatch(activity,id,deck,close,classic,"chart")

    @JvmStatic fun createMatch(activity:MainActivity,id:String,deck:List<String>,close:Runnable,classic:Consumer<String>,initialView:String):ComposeView =
        ComposeView(activity).apply{
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent{
                MaterialTheme(colorScheme=darkColorScheme(primary=Mint,onPrimary=Bg,background=Bg,onBackground=Color.White,surface=Panel,onSurface=Color.White,onSurfaceVariant=Muted)){
                    Surface(Modifier.fillMaxSize(),color=Bg,contentColor=Color.White){
                        MatchExperience(activity,id,deck,{close.run()},{classic.accept(it)},initialView)
                    }
                }
            }
        }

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
                        Column(Modifier.fillMaxWidth().clip(Shape).background(Brush.linearGradient(listOf(Color(0xFF24433F),Panel))).sportsTap(enabled=id!=null){choose(id)}.padding(14.dp)) {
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
                                    listOf("Rezumat","Cote","Știri").forEachIndexed { index,label ->
                                        FilterChip(selected=page==index,onClick={page=index},label={Text(label)},modifier=Modifier.weight(1f))
                                    }
                                }
                            }
                            item {
                                when(page) {
                                    0 -> Summary(d)
                                    1 -> HistoryChart(d)
                                    2 -> Text("Știrile complete sunt disponibile în fișa clasică.",color=Muted)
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
    if(bitmap!=null) Image(bitmap!!.asImageBitmap(),contentDescription="Sigla "+name,modifier=Modifier.size(40.dp))
    else Box(Modifier.size(40.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF3B4D60)),contentAlignment=Alignment.Center){Text(name.split(" ").take(3).mapNotNull{it.firstOrNull()}.joinToString("").uppercase(),fontWeight=FontWeight.Bold)}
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
    val validScore=score?.length()==2 && !score.isNull(0) && !score.isNull(1)

    SportsMatchHero(h?.str("league").orEmpty(),date(match?.str("kickoff_utc").orEmpty()),hName,aName,
        if(validScore)score?.optString(0) else null,if(validScore)score?.optString(1) else null,state,status=="LIVE"||status=="HALFTIME",
        if(h?.str("checked_utc").orEmpty().isNotBlank())"Scor · "+date(h?.str("checked_utc").orEmpty()) else "",
        safeColor(home?.str("color").orEmpty(),Color(0xFF472B48)),safeColor(away?.str("color").orEmpty(),Color(0xFF1D4161)),
        modifier=Modifier.pointerInput(step){
            detectHorizontalDragGestures(onDragStart={delta=0f},onDragEnd={if(abs(delta)>85f)step(if(delta<0)1 else -1);delta=0f},onDragCancel={delta=0f}){_,amount->delta+=amount}
        },homeMark={Crest(home,hName)},awayMark={Crest(away,aName)})
}
@Composable private fun MatchMarket(d:JSONObject){
    val match=d.optJSONObject("match")
    val market=d.optJSONObject("parallel")?.optJSONObject("superbet")?.optJSONObject("current")
    val context=LocalContext.current
    val url=SuperbetMatchLink.exact(match?.str("event_id").orEmpty(),match?.str("fixture").orEmpty(),match?.str("superbet_url").orEmpty())
    if(market!=null||url.isNotBlank())Column(Modifier.fillMaxWidth().clip(Shape).background(SportsVisual.card()).padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Text("Cote · Superbet",fontSize=15.sp,fontWeight=FontWeight.Bold)
        if(market!=null){OddsRow(listOf("p1","px","p2").map{market.optDouble(it)});Text("Captură · "+date(market.str("captured_utc")),fontSize=11.sp,color=Muted)}
        if(url.isNotBlank())TextButton(onClick={SuperbetMatchLink.open(context,url)},modifier=Modifier.fillMaxWidth()){Text("Meci exact Superbet ↗",color=SportsVisual.blue)}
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

@Composable private fun EditorialSource(url:String,label:String="Sursa originală"){
    val context=LocalContext.current
    if(url.startsWith("https://"))TextButton(onClick={runCatching{context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)))}}){Text(label,fontSize=11.sp)}
}
@Composable private fun MatchEditorial(d:JSONObject){
    val header=d.optJSONObject("header")
    val ed=header?.optJSONObject("editorial")
    val lineup=ed?.optJSONObject("lineups")
    val comparison=ed?.optJSONObject("comparison")
    val rotation=ed?.optJSONObject("rotation")
    val match=d.optJSONObject("match")
    val names=match?.str("fixture").orEmpty().split("·")
    fun club(side:String)=header?.optJSONObject(side)?.str("name")?.takeIf{it.isNotBlank()}?:names.getOrNull(if(side=="home")0 else 1)?.trim().orEmpty().ifBlank{if(side=="home")"Gazde" else "Oaspeți"}
    HorizontalDivider(color=Color.White.copy(alpha=.1f))
    Text("Componențe și H2H",fontWeight=FontWeight.Bold,fontSize=18.sp)
    val evidence=lineup?.str("evidence").orEmpty()
    val verified=evidence in listOf("XI_REPORTED","XI_CONFIRMED")
    listOf("home","away").forEach{side->
        val team=lineup?.optJSONObject(side)
        val players=team?.optJSONArray("starting_xi")?.strings().orEmpty()
        Text(club(side),fontWeight=FontWeight.SemiBold)
        if(verified&&players.size==11&&players.map{it.trim().lowercase()}.distinct().size==11){
            Text((if(evidence=="XI_CONFIRMED")"XI confirmat" else "XI raportat de sursă")+" · "+team?.str("formation").orEmpty().ifBlank{"sistem nespecificat"},color=Mint,fontSize=12.sp)
            Text(players.joinToString(" · "),fontSize=13.sp)
            val checked=team?.str("checked_utc").orEmpty().ifBlank{lineup?.str("checked_utc").orEmpty()}
            Text(if(checked.isBlank())"Ora verificării XI indisponibilă" else "Verificat: "+date(checked),fontSize=11.sp,color=Muted)
            listOf("reserves" to "Rezerve","absent" to "Absenți").forEach{(field,label)->
                val values=team?.optJSONArray(field)?.strings()
                Text(label+": "+(values?.joinToString(" · ")?.ifBlank{"niciunul raportat"}?:"date indisponibile"),color=Muted,fontSize=12.sp)
            }
        }else Text("XI verificat indisponibil.",color=Muted,fontSize=12.sp)
        val rows=comparison?.optJSONArray(side)?.objects().orEmpty().filter{
            it.str("date").isNotBlank()&&it.str("opponent").isNotBlank()&&it.str("competition").isNotBlank()&&it.str("source_url").startsWith("https://")&&it.optInt("changed",-1) in 0..11
        }.take(3)
        Text("Comparație: "+rows.size+" din 3 partide competitive",fontWeight=FontWeight.SemiBold,fontSize=12.sp)
        rows.forEach{row->
            Text(row.str("date")+" · "+row.str("opponent")+" · "+row.str("competition")+" · "+row.optInt("changed")+" schimbări",fontSize=12.sp)
            EditorialSource(row.str("source_url"),"Foaia de referință")
        }
        if(rows.isEmpty()){
            val last=rotation?.optJSONObject(side)
            val changed=last?.optInt("changed",-1)?:-1
            if(changed in 0..11)Text("Ultima partidă competitivă: "+changed+" schimbări · "+last?.str("comparison_date").orEmpty(),fontSize=12.sp,color=Muted)
        }
    }
    lineup?.optJSONArray("source_urls")?.strings().orEmpty().distinct().forEach{EditorialSource(it,"Sursa XI")}
    rotation?.optJSONArray("source_urls")?.strings().orEmpty().distinct().take(6).forEach{EditorialSource(it,"Sursa comparației")}
    Text("Întâlniri directe (H2H)",fontWeight=FontWeight.Bold,fontSize=15.sp)
    val h2h=ed?.optJSONArray("h2h")?.objects().orEmpty().filter{
        listOf("date","competition","home","away","score").all{k->it.str(k).isNotBlank()}&&it.str("source_url").startsWith("https://")
    }
    if(h2h.isEmpty())Text("H2H verificat și structurat indisponibil.",color=Muted,fontSize=12.sp)
    h2h.forEach{row->
        Text(row.str("date")+" · "+row.str("competition"),fontSize=11.sp,color=Muted)
        Text(row.str("home")+" "+row.str("score")+" "+row.str("away"),fontSize=13.sp)
        EditorialSource(row.str("source_url"))
    }
}

@Composable private fun HistoryChart(d:JSONObject){
    val snaps=d.optJSONArray("snapshots")?.objects().orEmpty()
    val valid=snaps.mapNotNull { row ->
        val v=listOf("p1","px","p2").map{row.optDouble(it)}
        if(v.all{it.isFinite()&&it>1}) Pair(millis(row.str("captured_utc")),v) else null
    }
    val complete=valid.isNotEmpty()&&valid.all{it.first!=null}
    val groups=if(complete)valid.groupBy{it.first!!} else emptyMap()
    val conflicts=groups.count{(_,rows)->rows.map{it.second}.distinct().size>1}
    val timed=complete&&conflicts==0
    val entries=if(timed)groups.toSortedMap().values.map{it.first()}.takeLast(300) else valid.takeLast(300)
    val points=entries.map{it.second}
    Column(Modifier.fillMaxWidth().clip(Shape).background(Panel).padding(12.dp)){
        Text("Istoric 1X2 · Superbet",fontWeight=FontWeight.Bold)
        if(points.size<2){Text("Istoric insuficient.",color=Muted);return@Column}
        val lo=points.flatten().minOrNull()?:1.0
        val hi=points.flatten().maxOrNull()?:lo+1
        val min=if(hi==lo)lo-.05 else lo
        val max=if(hi==lo)hi+.05 else hi
        val first=entries.first().first
        val last=entries.last().first
        val timeAxis=timed&&first!=null&&last!=null&&last>first
        val xs=entries.indices.map{i->if(timeAxis)((entries[i].first!!-first!!).toDouble()/(last!!-first).toDouble()).toFloat() else i.toFloat()/(entries.size-1)}
        val colors=listOf(Mint,Color(0xFFFFCD86),Color(0xFF94B8F4))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Text(fmt(max),fontSize=10.sp,color=Muted)
            Text("Cotă zecimală",fontSize=10.sp,color=Muted)
            Text(fmt(min),fontSize=10.sp,color=Muted)
        }
        Canvas(Modifier.fillMaxWidth().height(170.dp).padding(vertical=12.dp)){
            for(j in 0..4){val y=size.height*j/4;drawLine(Color.White.copy(alpha=.09f),Offset(0f,y),Offset(size.width,y))}
            for(k in 0..2) for(i in 1 until points.size){
                fun pt(n:Int)=Offset(size.width*xs[n],size.height*(1-((points[n][k]-min)/(max-min)).toFloat()))
                drawLine(colors[k],pt(i-1),pt(i),strokeWidth=3.dp.toPx())
            }
        }
        if(timeAxis){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Text(date(Instant.ofEpochMilli(first!!).toString()),fontSize=10.sp,color=Muted)
                Text(date(Instant.ofEpochMilli(last!!).toString()),fontSize=10.sp,color=Muted)
            }
        }
        OddsRow(points.last())
        Text(if(timeAxis)"Timp real între capturi · maxim 300 puncte" else if(conflicts>0)"Conflict de timestamp · cronologie necertificată" else "Ordinea capturilor · axă temporală neconfirmată",fontSize=11.sp,color=Muted)
    }
}

private fun millis(s:String)=runCatching{Instant.parse(s).toEpochMilli()}.getOrNull()
private data class TimedQuote(val t:Long,val values:List<Double>)
private fun matchQuotes(d:JSONObject):List<TimedQuote>{
    val hist=d.optJSONObject("parallel")?.optJSONObject("superbet")?.optJSONArray("history")?:d.optJSONArray("snapshots")
    return hist?.objects().orEmpty().mapNotNull{r->
        val time=millis(r.str("captured_utc"))?:return@mapNotNull null
        val vs=listOf("p1","px","p2").map{r.optDouble(it)}
        if(vs.all{it.isFinite()&&it>1})TimedQuote(time,vs)else null
    }.sortedBy{it.t}.distinctBy{it.t}.takeLast(4000)
}
@Composable private fun MatchExperience(a:MainActivity,initial:String,deck:List<String>,close:()->Unit,classic:(String)->Unit,initialView:String){
    var id by remember{mutableStateOf(initial)}
    var detail by remember{mutableStateOf<JSONObject?>(null)}
    var news by remember{mutableStateOf<JSONObject?>(null)}
    var error by remember{mutableStateOf("")}
    var newsError by remember{mutableStateOf(false)}
    var refresh by remember{mutableIntStateOf(0)}
    var tab by remember{mutableIntStateOf(when(initialView){"chart"->1;"news"->2;"replay"->4;else->0})}
    var following by remember{mutableStateOf(SportsLive.isFollowing(a,id))}
    val cache=remember{linkedMapOf<String,Pair<Long,JSONObject>>()}
    val haptic=LocalHapticFeedback.current
    fun choose(next:String){
        if(next==id)return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        id=next;detail=cache[next]?.takeIf{System.currentTimeMillis()-it.first<30000}?.second
        news=null;newsError=false;error="";following=SportsLive.isFollowing(a,next)
    }
    fun step(delta:Int){deck.getOrNull(deck.indexOf(id)+delta)?.let{choose(it)}}
    BackHandler{close()}
    LaunchedEffect(id,refresh){
        val target=id
        a.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
            while(true){
                try{
                    val d=request(a,"/api/mobile/cutremur-match?event_id="+target)
                    check(d.optJSONObject("match")?.str("event_id")==target)
                    if(id==target){
                        detail=d;error=""
                        cache[target]=System.currentTimeMillis() to d
                        while(cache.size>3)cache.remove(cache.keys.first())
                        SportsLive.acceptDetail(a,d)
                        following=SportsLive.isFollowing(a,target)
                    }
                }catch(e:CancellationException){throw e}catch(_:Exception){error="Sincronizare indisponibilă · datele afișate pot fi vechi."}
                delay(60000)
            }
        }
    }
    LaunchedEffect(id,refresh,tab){
        if(tab!=2)return@LaunchedEffect
        val target=id
        try{
            val d=request(a,"/api/breaking-news?event_id="+target)
            if(id==target){news=d;newsError=false}
        }catch(e:CancellationException){throw e}catch(_:Exception){newsError=true}
    }
    Column(Modifier.fillMaxSize().background(SportsVisual.backdrop()).padding(horizontal=14.dp)){
        SportsMatchBar(close){refresh++}
        if(error.isNotBlank())Text(error,color=Color(0xFFFFC38A),fontSize=12.sp)
        AnimatedContent(id,transitionSpec={(slideInHorizontally{it/5}+fadeIn()).togetherWith(slideOutHorizontally{-it/7}+fadeOut())},label="match slide",modifier=Modifier.weight(1f)){target->
            val d=detail?.takeIf{it.optJSONObject("match")?.str("event_id")==target}
            if(d==null){
                Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    Loading(error,{refresh++})
                    OutlinedButton(onClick={classic(target)},modifier=Modifier.fillMaxWidth()){Text("Fișa clasică")}
                }
            }else{
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=14.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
                    MatchHero(d,{step(it)})
                    if(deck.size>1)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                        TextButton(enabled=deck.indexOf(target)>0,onClick={step(-1)}){Text("‹ Anterior")}
                        Text("${deck.indexOf(target)+1} / ${deck.size}",fontSize=12.sp,color=Muted)
                        TextButton(enabled=deck.indexOf(target)<deck.lastIndex,onClick={step(1)}){Text("Următor ›")}
                    }
                    val mainTabs=listOf("Rezumat","Cote","Evenimente","Echipe")
                    val mainTab=when(tab){1,4->"Cote";2,3->"Evenimente";5->"Echipe";else->"Rezumat"}
                    SportsSegments(mainTabs,mainTab){tab=when(it){"Cote"->1;"Evenimente"->2;"Echipe"->5;else->0}}
                    if(mainTab=="Cote")SportsSegments(listOf("Grafic","Replay"),if(tab==4)"Replay" else "Grafic"){tab=if(it=="Replay")4 else 1}
                    if(mainTab=="Evenimente")SportsSegments(listOf("Știri","Timeline"),if(tab==3)"Timeline" else "Știri"){tab=if(it=="Timeline")3 else 2}
                    AnimatedContent(tab,transitionSpec={(fadeIn()+slideInHorizontally{if(targetState>initialState)it/10 else -it/10}).togetherWith(fadeOut()+slideOutHorizontally{if(targetState>initialState)-it/10 else it/10})},label="match tabs"){selectedTab->
                        Column(Modifier.fillMaxWidth()){
                            when(selectedTab){
                                0->Column(verticalArrangement=Arrangement.spacedBy(10.dp)){MatchMarket(d);Summary(d)}
                                1->InteractiveHistory(d,news,false)
                                2->EditorialNews(news,newsError)
                                3->MatchTimeline(d,news)
                                4->key("replay",target){InteractiveHistory(d,news,true)}
                                else->Column(Modifier.fillMaxWidth().clip(Shape).background(Panel).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){MatchEditorial(d)}
                            }
                        }
                    }
                    OutlinedButton(onClick={classic(target)},modifier=Modifier.fillMaxWidth()){Text("Fișa clasică · toate detaliile")}
                }
            }
        }
    }
}
@Composable internal fun ExternalProChart(payload:JSONObject,operator:String){
    val adapted=remember(payload){
        val points=JSONArray()
        payload.optJSONArray("points")?.objects().orEmpty().forEach{r->
            val ts=r.optLong("captured_at")
            if(ts>0)points.put(JSONObject().put("captured_utc",Instant.ofEpochSecond(ts).toString()).put("p1",r.opt("p1")).put("px",r.opt("px")).put("p2",r.opt("p2")))
        }
        val hit=payload.optLong("first_hit")
        JSONObject().put("snapshots",points).put("detection",JSONObject().put("captured_utc",if(hit>0)Instant.ofEpochSecond(hit).toString() else ""))
    }
    InteractiveHistory(adapted,null,false,"OddsPlot · "+operator)
}
@Composable internal fun BetanoProChart(payload:JSONObject,initialReplay:Boolean=false){
    val adapted=remember(payload){
        val points=payload.optJSONArray("snapshots")?:JSONArray().apply{
            payload.optJSONArray("rows")?.objects().orEmpty().filter{it.optInt("closed")==0}.forEach{r->
                val t=r.str("received_utc").ifBlank{r.str("source_time_raw").replace(" ","T")+"Z"}
                if(millis(t)!=null)put(JSONObject().put("captured_utc",t).put("p1",r.opt("o1")).put("px",r.opt("ox")).put("p2",r.opt("o2")))
            }
        }
        JSONObject().put("snapshots",points).put("match",payload.optJSONObject("fixture")).put("baseline",points.optJSONObject(0)).put("observation_history",payload.optJSONObject("observation_history"))
    }
    InteractiveHistory(adapted,null,initialReplay,if(payload.str("source")=="TIPBOT")"Betano CZ" else "Betano")
}
@Composable private fun InteractiveHistory(d:JSONObject,news:JSONObject?,initialReplay:Boolean=false,sourceLabel:String="Superbet"){
    val points=remember(d){matchQuotes(d)}
    if(points.size<2){Text("Istoric insuficient.",color=Muted);return}
    val first=points.first().t;val last=points.last().t
    if(last<=first){Text("Istoric temporal insuficient.",color=Muted);return}
    var range by remember{mutableIntStateOf(0)}
    val rangeFirst=if(range==0)first else maxOf(first,last-range*3600000L)
    val span=(last-rangeFirst).coerceAtLeast(1L).toDouble()
    var zoom by remember{mutableFloatStateOf(1f)}
    var cursor by remember{mutableFloatStateOf(1f)}
    var center by remember{mutableFloatStateOf(1f)}
    var replay by remember{mutableStateOf(initialReplay)}
    var mask by remember{mutableIntStateOf(7)}
    var changeMode by remember{mutableStateOf(false)}
    val start=(center-(.5f/zoom)).coerceIn(0f,(1f-1f/zoom).coerceAtLeast(0f))
    val end=(start+1f/zoom).coerceAtMost(1f)
    val from=rangeFirst+(span*start).toLong();val to=rangeFirst+(span*end).toLong()
    val target=rangeFirst+(span*cursor).toLong()
    val rangePoints=remember(points,rangeFirst){points.filter{it.t>=rangeFirst}.ifEmpty{listOf(points.last())}}
    val picked=rangePoints.minByOrNull{kotlin.math.abs(it.t-target)}?:points.last()
    val base=points.first().values
    fun plot(k:Int,v:Double)=if(changeMode)(v/base[k]-1.0)*100.0 else v
    val markers=remember(d,news){timelineItems(d,news)}
    val colors=listOf(Mint,Color(0xFFFFCD86),Color(0xFF94B8F4))
    val series=(0..2).filter{mask and (1 shl it)!=0}
    val visible=rangePoints.filter{it.t in from..to}.ifEmpty{listOf(picked)}
    val values=visible.flatMap{p->series.map{k->plot(k,p.values[k])}}
    val rawMin=values.minOrNull()?:0.0;val rawMax=values.maxOrNull()?:1.0;val pad=((rawMax-rawMin)*.12).coerceAtLeast(if(changeMode)1.0 else .03);val min=rawMin-pad;val max=rawMax+pad
    val labels=listOf("1","X","2")
    val timeLabel={t:Long->DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.ofEpochMilli(t))}
    LaunchedEffect(replay,rangeFirst,last){
        if(replay){
            if(cursor>=.999f)cursor=0f
            val frames=rangePoints.filter{it.t>=rangeFirst+span*cursor}
            for(p in frames){cursor=((p.t-rangeFirst)/span).toFloat().coerceIn(0f,1f);center=cursor;delay((6500L/frames.size.coerceAtLeast(1)).coerceIn(50L,280L))}
            replay=false
        }
    }
    Column(Modifier.fillMaxWidth().clip(Shape).background(Brush.verticalGradient(listOf(Color(0xFF243746),Panel,Color(0xFF14212D)))).padding(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
        Text("Grafic Pro · "+sourceLabel,fontWeight=FontWeight.Bold,fontSize=18.sp)
        Text(if(sourceLabel=="Betano CZ")"Observații reale · "+points.size+" puncte · axă recepție" else "Capturi reale · "+points.size+" puncte",fontSize=11.sp,color=Muted)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            listOf(1,6,24,0).forEach{h->FilterChip(selected=range==h,onClick={range=h;zoom=1f;cursor=1f;center=1f;replay=false},label={Text(if(h==0)"Tot" else "${h}h",fontSize=10.sp)},modifier=Modifier.weight(1f))}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            labels.forEachIndexed{k,label->FilterChip(selected=mask and (1 shl k)!=0,onClick={val m=mask xor (1 shl k);if(m!=0)mask=m},label={Text(label,color=colors[k],fontWeight=FontWeight.Bold)},modifier=Modifier.weight(1f))}
            FilterChip(selected=changeMode,onClick={changeMode=!changeMode},label={Text("%",fontSize=12.sp)},modifier=Modifier.weight(1f))
        }
        Text(timeLabel(picked.t)+if(sourceLabel=="Betano CZ")" · recepție observată" else " · captură efectivă",color=Muted,fontSize=11.sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            picked.values.forEachIndexed{k,v->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF111E2A)).padding(7.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text(labels[k],color=colors[k],fontSize=11.sp)
                    Text(fmt(v),fontWeight=FontWeight.Bold,fontSize=19.sp)
                    val pct=(v/base[k]-1)*100
                    Text((if(pct>0)"+" else "")+fmt(pct)+"%",fontSize=10.sp,color=if(pct>0)Color(0xFFFFCD86)else Mint)
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(205.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            Column(Modifier.width(42.dp).fillMaxHeight(),verticalArrangement=Arrangement.SpaceBetween){
                (0..4).forEach{i->Text(fmt(max-(max-min)*i/4)+(if(changeMode)"%" else ""),fontSize=9.sp,color=Muted)}
            }
            Canvas(Modifier.weight(1f).fillMaxHeight().pointerInput(rangeFirst,last){
                detectTransformGestures{_,pan,z,_->replay=false;zoom=(zoom*z).coerceIn(1f,12f);center=(center-pan.x/size.width/zoom).coerceIn(0f,1f)}
            }.pointerInput(rangeFirst,last,start,end){
                detectTapGestures{tap->cursor=(start+(end-start)*(tap.x/size.width)).coerceIn(0f,1f);replay=false}
            }){
                fun x(t:Long)=((t-from).toDouble()/(to-from).coerceAtLeast(1)).toFloat()*size.width
                fun y(v:Double)=size.height*(1f-((v-min)/(max-min).coerceAtLeast(.001)).toFloat())
                for(i in 0..4){drawLine(Color.White.copy(alpha=.09f),Offset(0f,size.height*i/4),Offset(size.width,size.height*i/4));drawLine(Color.White.copy(alpha=.06f),Offset(size.width*i/4,0f),Offset(size.width*i/4,size.height))}
                clipRect{
                    markers.forEach{m->if(m.first in from..to)drawLine(Color(0xFFFFB781).copy(alpha=.6f),Offset(x(m.first),0f),Offset(x(m.first),size.height),strokeWidth=1.dp.toPx(),pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(),4.dp.toPx())))}
                    for(k in series)for(i in 1 until points.size){
                        val p=points[i-1];val q=points[i];if(q.t<from||p.t>to)continue
                        val a=Offset(x(p.t),y(plot(k,p.values[k])));val b=Offset(x(q.t),y(plot(k,q.values[k])))
                        drawLine(colors[k].copy(alpha=.13f),a,b,strokeWidth=6.dp.toPx())
                        drawLine(colors[k],a,b,strokeWidth=2.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                    if(changeMode&&0.0 in min..max)drawLine(Color.White.copy(alpha=.3f),Offset(0f,y(0.0)),Offset(size.width,y(0.0)),strokeWidth=1.dp.toPx())
                    if(picked.t in from..to){drawLine(Color.White.copy(alpha=.8f),Offset(x(picked.t),0f),Offset(x(picked.t),size.height),strokeWidth=1.dp.toPx())
                        for(k in series){val at=Offset(x(picked.t),y(plot(k,picked.values[k])));drawCircle(colors[k].copy(alpha=.22f),8.dp.toPx(),at);drawCircle(colors[k],4.dp.toPx(),at)}
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start=45.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(timeLabel(from),fontSize=9.sp,color=Muted);Text(timeLabel(to),fontSize=9.sp,color=Muted)}
        Slider(value=cursor,onValueChange={cursor=it;center=it;replay=false})
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            TextButton(onClick={replay=!replay}){Text(if(replay)"Pauză" else "▶ Replay")}
            TextButton(onClick={zoom=1f;center=1f;cursor=1f;replay=false}){Text("Reset zoom")}
        }
        Text("Pinch pentru zoom · atinge graficul sau glisează cursorul. Marcaje portocalii: evenimente documentate. Procente față de prima captură disponibilă, nu neapărat cota de deschidere.",fontSize=10.sp,color=Muted)
    }
}
private fun timelineItems(d:JSONObject,news:JSONObject?):List<Pair<Long,String>>{
    val m=d.optJSONObject("match");val id=m?.str("event_id").orEmpty();val ko=millis(m?.str("kickoff_utc").orEmpty())
    val result=mutableListOf<Pair<Long,String>>()
    fun add(t:String,label:String){millis(t)?.let{result.add(it to label)}}
    add(d.optJSONObject("baseline")?.str("captured_utc").orEmpty(),"Prima captură disponibilă")
    add(d.optJSONObject("detection")?.str("captured_utc").orEmpty(),"Detecție documentată")
    news?.optJSONArray("items")?.objects().orEmpty().filter{it.str("event_id")==id&&millis(it.str("kickoff_utc"))==ko}.forEach{
        val time=it.str("first_seen_utc").ifBlank{it.str("published_utc")}
        add(time,"Știre · "+it.str("title"))
    }
    add(m?.str("kickoff_utc").orEmpty(),"Ora programată de start")
    return result.sortedBy{it.first}
}
@Composable private fun MatchTimeline(d:JSONObject,news:JSONObject?){
    Column(Modifier.fillMaxWidth().clip(Shape).background(Panel).padding(13.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Timeline · evenimente documentate",fontWeight=FontWeight.Bold)
        timelineItems(d,news).forEach{(t,label)->Row{Text("●",color=Mint,modifier=Modifier.padding(end=8.dp));Column{Text(date(Instant.ofEpochMilli(t).toString()),fontSize=11.sp,color=Muted);Text(label,fontSize=13.sp)}}}
        Text("Blackout și inversări fără timestamp confirmat nu sunt inventate. Pentru istoricul complet folosește fișa clasică.",color=Muted,fontSize=11.sp)
    }
}
@Composable private fun EditorialNews(news:JSONObject?,failed:Boolean){
    val context=LocalContext.current
    Column(Modifier.fillMaxWidth().clip(Shape).background(Panel).padding(13.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Știri asociate",fontWeight=FontWeight.Bold)
        if(news==null){Text(if(failed)"Știri indisponibile." else "Se încarcă știrile…",color=Muted);return@Column}
        val items=news.optJSONArray("items")?.objects().orEmpty()
        if(items.isEmpty())Text("Nicio știre eligibilă în baza curentă.",color=Muted)
        items.forEach{r->
            var expanded by remember(r.str("id"),r.str("url")){mutableStateOf(false)}
            Column(Modifier.fillMaxWidth().clip(Shape).background(Color(0xFF121821)).clickable{expanded=!expanded}.animateContentSize().padding(13.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                Text(r.str("title"),fontWeight=FontWeight.SemiBold,fontSize=15.sp,maxLines=if(expanded)Int.MAX_VALUE else 2,overflow=TextOverflow.Ellipsis)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text(r.str("club")+" · "+r.str("source")+" · "+date(r.str("published_utc")),Modifier.weight(1f),fontSize=11.sp,color=Muted,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(if(expanded)"⌃" else "⌄",color=Mint)
                }
                if(expanded){
                    Text("Identificată · "+date(r.str("first_seen_utc")),fontSize=11.sp,color=Muted)
                    val url=r.str("url")
                    if(url.startsWith("https://"))TextButton(onClick={runCatching{context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)))}}){Text("Sursa originală")}
                }
            }
        }
    }
}
