package ro.drix.pulse

import android.os.Bundle
import android.graphics.BitmapFactory
import android.util.Base64
import android.webkit.*
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.Crossfade
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import androidx.lifecycle.repeatOnLifecycle
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.io.ByteArrayInputStream

private const val HOST = "ghost-equal-alert-v1.drix-beast-xray.workers.dev"
private const val BASE_URL = "https://"+HOST
private val Ink = SportsVisual.bg
private val White = SportsVisual.text
private val Soft = SportsVisual.muted
private val Green = SportsVisual.green
private val Panel = SportsVisual.panel
private val Gold = SportsVisual.gold
private val Red = SportsVisual.red
private val R = SportsVisual.smallShape
private const val LOGO = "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"
private fun JSONObject.txt(k:String)=if(isNull(k))"" else optString(k)
private fun JSONArray.objs()=(0 until length()).mapNotNull{optJSONObject(it)}
private fun JSONObject?.number(k:String)=this?.optDouble(k)?.takeIf{it.isFinite()}
private fun number(v:Double?,digits:Int=0)=v?.let{String.format(Locale.forLanguageTag("ro-RO"),"%."+digits+"f",it)}?:"—"
private fun signed(v:Double?,digits:Int=1)=v?.let{(if(it>0)"+" else "")+number(it,digits)}?:"—"
private fun clock(v:String)=runCatching{DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.parse(v))}.getOrDefault("—")
private fun stateColor(s:String)=when(s){"ok"->Green;"warn","stale"->Gold;"down"->Red;else->Soft}
private fun stateText(s:String)=when(s){"ok"->"OK";"warn"->"ATENȚIE";"stale"->"EXPIRAT";"down"->"EROARE";"paused"->"PAUZĂ";else->"NECONFIRMAT"}
private suspend fun read(path:String,token:String="",baseUrl:String=BASE_URL):JSONObject=withContext(Dispatchers.IO){
    val started=android.os.SystemClock.elapsedRealtime()
    val c=URL(baseUrl+path).openConnection() as HttpURLConnection
    try {
        c.instanceFollowRedirects=false;c.requestMethod="GET";c.connectTimeout=10000;c.readTimeout=10000
        c.setRequestProperty("Accept","application/json")
        if(token.isNotBlank())c.setRequestProperty("Authorization","Bearer "+token)
        check(c.responseCode==200){"HTTP "+c.responseCode}
        val bytes=c.inputStream.use{input->
            val out=java.io.ByteArrayOutputStream()
            val buffer=ByteArray(8192)
            var total=0
            while(true){val n=input.read(buffer);if(n<0)break;if(n==0)continue;total+=n;check(total<=8_000_000){"Răspuns prea mare"};out.write(buffer,0,n)}
            out.toByteArray()
        }
        JSONObject(bytes.toString(Charsets.UTF_8)).also{
            check(!it.has("error")){"Date indisponibile"}
            if(path.startsWith("/api/mobile/cutremur-ranking?")||path=="/v1/direct/pipeline"){
                val received=android.os.SystemClock.elapsedRealtime()
                it.put("_local_received_elapsed_ms",received).put("_local_fetch_parse_ms",received-started)
            }
        }
    }finally{c.disconnect()}
}

object SportsNativeHome {
    @JvmStatic fun create(activity: MainActivity, navigate: java.util.function.Consumer<String>, classic: Runnable): androidx.compose.ui.platform.ComposeView = create(activity,navigate,classic,"monitor")
    @JvmStatic fun create(activity: MainActivity, navigate: java.util.function.Consumer<String>, classic: Runnable, initialSection:String): androidx.compose.ui.platform.ComposeView =
        androidx.compose.ui.platform.ComposeView(activity).apply {
            setViewCompositionStrategy(androidx.compose.ui.platform.ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                MaterialTheme(colorScheme=darkColorScheme(primary=Green,onPrimary=Ink,background=Ink,onBackground=White,surface=Panel,onSurface=White,onSurfaceVariant=Soft,secondaryContainer=Color(0xFF25424B),onSecondaryContainer=White)) {
                    Surface(Modifier.fillMaxSize(),color=Ink,contentColor=White){
                        NativeHome(activity,{navigate.accept(it)},{classic.run()},initialSection)
                    }
                }
            }
        }
}

@Composable private fun NativeHome(activity: MainActivity, navigate:(String)->Unit, classic:()->Unit, initialSection:String){
    val token=MainActivity.token(activity)
    val page by activity.routeRequest.collectAsState()
    var direction by remember{mutableIntStateOf(1)}
    var directParent by remember{mutableStateOf("top3")}
    fun go(target:String,back:Boolean=false){
        if(target==page||!(target in listOf("monitor","top3","extrem","direct-nesine","direct-elitbet","direct-extrem-nesine","direct-extrem-elitbet","system")||target.startsWith("direct-match:")||target.startsWith("sb-match:")||target in listOf("inventory-nesine","inventory-elitbet")))return
        if((target.startsWith("direct-match:")||target.startsWith("sb-match:"))&&!back&&!page.contains(":"))directParent=page
        direction=if(back)-1 else 1
        activity.routeRequest.value=target
    }
    fun back(){
        if(page.startsWith("direct-match:")||page.startsWith("sb-match:"))go(directParent,true)
        else if(page.startsWith("inventory-"))go("system",true)
        else if(page!="monitor")go("monitor",true)
        else activity.moveTaskToBack(true)
    }
    fun openRoute(target:String){if(target.startsWith("event:")){val p=target.split(":");val id=p.getOrNull(1).orEmpty();if(id.matches(Regex("[0-9]{1,16}")))go("sb-match:"+id+":"+p.getOrNull(2).orEmpty().takeIf{it in listOf("chart","replay","timeline")}.orEmpty().ifBlank{"live"})}else go(target)}
    SideEffect{activity.reportSportsSection(page)}
    BackHandler{back()}
    // Only the incoming route is composed: no duplicate BackHandlers or polling loops.
    key(page){
        val motionEnabled=SportsMotion.enabled(activity)
        val entrance=remember{Animatable(if(motionEnabled&&page!="monitor")0f else 1f)}
        val sign=remember{direction}
        LaunchedEffect(Unit){
            if(motionEnabled&&page!="monitor")entrance.animateTo(1f,animationSpec=tween(SportsVisual.routeDuration,easing=SportsVisual.easing))
        }
        Box(Modifier.fillMaxSize().graphicsLayer{
            val p=entrance.value
            translationX=(1f-p)*40.dp.toPx()*sign
            translationY=(1f-p)*4.dp.toPx()
            alpha=.65f+.35f*p
            scaleX=.985f+.015f*p
            scaleY=scaleX
            clip=true
        }){
            when(page.substringBefore(":")){
                "top3","extrem"->SportsSection(activity,token,page,{back()},{openRoute(it)},directNavigate={go(it)})
                "sb-match"->{val parts=page.split(":");NativeSports.MatchPage(activity,parts.getOrNull(1).orEmpty(),parts.getOrNull(2).orEmpty(),{back()})}
                "system"->PersonalSystemPage(activity,token,{back()}){go("inventory-"+it.lowercase(Locale.ROOT))}
                "inventory-nesine"->ProviderInventoryPage(activity,token,"Nesine",{back()})
                "inventory-elitbet"->ProviderInventoryPage(activity,token,"ElitBet",{back()})
                "direct-match"->DirectMatchPage(activity,token,page,{back()})
                "direct-nesine"->SportsSection(activity,token,"top3",{back()},{openRoute(it)},"Nesine",page.substringAfter(":",""),{go(it)})
                "direct-elitbet"->SportsSection(activity,token,"top3",{back()},{openRoute(it)},"ElitBet",page.substringAfter(":",""),{go(it)})
                "direct-extrem-nesine"->SportsSection(activity,token,"extrem",{back()},{openRoute(it)},"Nesine",page.substringAfter(":",""),{go(it)})
                "direct-extrem-elitbet"->SportsSection(activity,token,"extrem",{back()},{openRoute(it)},"ElitBet",page.substringAfter(":",""),{go(it)})
                else->MonitorPage(activity,token,{openRoute(it)},classic){go(it)}
            }
        }
    }
}
@Composable private fun MonitorPage(activity:MainActivity,token:String,navigate:(String)->Unit,classic:()->Unit,selectPage:(String)->Unit){
    var overview by remember{mutableStateOf<JSONObject?>(null)}
     var error by remember{mutableStateOf("")}
    var loading by remember{mutableStateOf(false)}
    var revision by remember{mutableIntStateOf(0)}
    var firstLoad by remember{mutableStateOf(true)}
     var directRoot by remember{mutableStateOf<JSONObject?>(null)}
    var sbRanks by remember{mutableStateOf<JSONObject?>(HomeRankCache.snapshot(activity,HomeRankCache.SB))}
    var directRanks by remember{mutableStateOf<JSONObject?>(HomeRankCache.snapshot(activity,HomeRankCache.DIRECT))}
    DisposableEffect(activity){
        val prefs=HomeRankCache.prefs(activity)
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener{_,key->
            if(key==HomeRankCache.SB)sbRanks=HomeRankCache.snapshot(activity,HomeRankCache.SB)
            if(key==HomeRankCache.DIRECT)directRanks=HomeRankCache.snapshot(activity,HomeRankCache.DIRECT)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose{prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    var directError by remember{mutableStateOf(false)}
    var directPulse by remember{mutableStateOf<JSONObject?>(null)}
    LaunchedEffect(Unit){RadarSurface.setEnabled(activity,false)}
    val pulseFresh=directPulse!=null&&!directPulse!!.optBoolean("stale",true)&&millis(directPulse!!.txt("generated_utc"))>0&&System.currentTimeMillis()-millis(directPulse!!.txt("generated_utc")) in -5000L..180000L
    val sbFresh=overview!=null&&millis(overview!!.txt("now"))>0&&System.currentTimeMillis()-millis(overview!!.txt("now")) in -5000L..180000L
    val providers=listOf("Superbet","Nesine","ElitBet")
    val streams=providers.associateWith{provider->transportBadge(directPulse,provider,System.currentTimeMillis())}
    val connectedCount=streams.values.count{it.connected}
    val warningCount=streams.values.count{it.connected&&it.warning}
    fun providerStream(provider:String)=streams.getValue(provider)
     fun open(p:String){if(p in listOf("top3","extrem","direct-nesine","direct-elitbet","direct-extrem-nesine","direct-extrem-elitbet"))selectPage(p) else if(p!="monitor")navigate(p)}
    LaunchedEffect(token,revision){
        if(token.isBlank()){overview=null;error="Autorizare necesară.";firstLoad=false;return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){
                loading=true;error=""
                // Each panel loads independently; a slow provider must not delay another.
                coroutineScope {
                    launch {try{overview=read("/api/mobile/cutremur-overview",token)}catch(e:CancellationException){throw e}catch(_:Exception){overview=null}}
                    launch {try{val r=read(HomeRankCache.SB_PATH,token);withContext(Dispatchers.IO){HomeRankCache.publish(activity,HomeRankCache.SB,r)}}catch(e:CancellationException){throw e}catch(_:Exception){};sbRanks=HomeRankCache.snapshot(activity,HomeRankCache.SB)}
                     launch {try{val r=read("/v1/direct/pipeline",token,DIRECT_BASE);directRoot=r;directError=false;withContext(Dispatchers.IO){HomeRankCache.publish(activity,HomeRankCache.DIRECT,r)}}catch(e:CancellationException){throw e}catch(_:Exception){directError=true};directRanks=HomeRankCache.snapshot(activity,HomeRankCache.DIRECT)}
                    launch {try{directPulse=read("/v1/pulse",token,DIRECT_BASE)}catch(e:CancellationException){throw e}catch(_:Exception){directPulse=null}}
                }
                val unavailable=(if(overview==null)1 else 0)+(if(sbRanks==null)1 else 0)
                if(unavailable>0)error="Date indisponibile parțial ("+unavailable+"). Verifică conexiunea."
                loading=false;firstLoad=false
                kotlinx.coroutines.delay(60000)
            }
        }
    }
    Column(Modifier.fillMaxSize().background(SportsVisual.backdrop())){
        val scroll=rememberScrollState(activity.nativeHomeScroll)
        DisposableEffect(scroll){onDispose{activity.nativeHomeScroll=scroll.value}}
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal=11.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        val bitmap=remember{val b=Base64.decode(LOGO,Base64.DEFAULT);BitmapFactory.decodeByteArray(b,0,b.size)?.asImageBitmap()}
                        if(bitmap!=null)Image(bitmap,"Sigla SB Radar",Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)){
                            Text("SB Radar",fontSize=SportsVisual.pageTitle,fontWeight=FontWeight.Bold,color=White)
                            Text("Monitorizare cote",fontSize=11.sp,color=Soft)
                        }
                        Column(Modifier.sportsTap{navigate("system")},horizontalAlignment=Alignment.End){Text(if(firstLoad&&directPulse==null)"Sincronizare" else if(!pulseFresh)"Stare neconfirmată" else "$connectedCount/3 conectate",color=if(firstLoad&&directPulse==null)Soft else if(pulseFresh&&connectedCount==3&&warningCount==0)Green else Gold,fontSize=11.sp,fontWeight=FontWeight.Bold);if(pulseFresh&&warningCount>0)Text(if(warningCount==1)"1 avertisment" else "$warningCount avertismente",fontSize=10.sp,color=Gold)}
                        TextButton(onClick={revision++},modifier=Modifier.size(48.dp),contentPadding=PaddingValues(0.dp)){Text("↻",fontSize=22.sp)}
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){providers.forEach{provider->
                        val status=providerStream(provider)
                        val pending=firstLoad&&directPulse==null
                        val tone=if(pending)Soft else if(status.connected&&!status.warning)Green else Gold
                        Column(Modifier.weight(1f).heightIn(min=47.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha=.045f)).sportsTap{navigate("system")}.padding(horizontal=7.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                            Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(tone));Spacer(Modifier.width(4.dp));Text(provider,fontSize=11.sp,color=providerColor(provider),fontWeight=FontWeight.Bold,maxLines=1)}
                            Text(if(pending)"Sincronizare" else if(status.warning&&status.warningLabel.isNotBlank())status.warningLabel else status.label,fontSize=10.sp,color=tone,maxLines=1,overflow=TextOverflow.Ellipsis)
                        }
                    }}
                    if(firstLoad&&overview==null&&directRoot==null){
                        PanelCard{
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                                CircularProgressIndicator(Modifier.size(24.dp),color=Green,strokeWidth=2.dp)
                                Column(Modifier.weight(1f)){Text("Sincronizăm radarul",fontSize=16.sp,fontWeight=FontWeight.Bold,color=White);Text("Cote, detecții și starea operatorilor",fontSize=11.sp,color=Soft)}
                            }
                        }
                    }else{
                    if(error.isNotBlank())Text(error,color=Gold,fontSize=11.sp)
                    if(loading)LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp),color=Green)
                    PanelCard{
                        SectionTitle("Cutremur Extrem","3 operatori")
                        val sbPending=overview?.number("pending")?.toInt()
                        PremiumRadarEntry("Superbet",if(sbFresh&&sbPending!=null)sbPending.toString() else "—",if(!sbFresh)"Date neconfirmate" else if(overview!!.optBoolean("enabled"))"Monitorizare activă" else "Detector oprit",sbFresh&&overview?.optBoolean("enabled")==true,providerStream("Superbet")){open("extrem")}
                        listOf("Nesine","ElitBet").forEach{provider->
                            HorizontalDivider(color=Color.White.copy(alpha=.08f))
                            val s=directRoot?.optJSONArray("sources")?.objs()?.firstOrNull{it.txt("source")==provider.uppercase(Locale.ROOT)}
                            val last=s?.optLong("last_processed_ms")?:0L
                            val fresh=!directError&&last>0&&System.currentTimeMillis()-last in 0L..360000L&&s?.optBoolean("native_rank_verified")==true
                            val hits=s?.optJSONArray("detections")?.objs().orEmpty().count{it.txt("settlement")=="PENDING"&&DirectRadarNotifier.nativeIdentity(it,provider.uppercase(Locale.ROOT))}
                            PremiumRadarEntry(provider,if(fresh)hits.toString() else "—",if(fresh)"Monitorizare activă" else "Date neconfirmate",fresh,providerStream(provider)){open("direct-extrem-"+provider.lowercase(Locale.ROOT))}
                        }
                    }
                    val amplification=directRoot?.optJSONObject("amplification")
                    PanelCard{
                        SectionTitle("Amplificare · fără inversare",if(amplification?.optBoolean("ok")==true)"Observații curente" else "Date neconfirmate")
                        listOf("Superbet","Nesine","ElitBet").forEach{provider->
                            val group=amplification?.optJSONArray("sources")?.objs()?.firstOrNull{it.txt("source")==provider.uppercase(Locale.ROOT)}
                            Text(provider,fontSize=13.sp,fontWeight=FontWeight.Bold,color=providerColor(provider))
                            val rows=group?.optJSONArray("top3")?.objs().orEmpty()
                            if(rows.isEmpty())Text(if(group==null)"Indisponibil" else "Nicio amplificare observată",fontSize=11.sp,color=Soft)
                            rows.forEach{r->
                                val progress=(r.number("progress")?:0.0).coerceIn(0.0,100.0)
                                Row(Modifier.fillMaxWidth().sportsTap{if(provider=="Superbet")navigate(eventLink(r)) else selectPage(directMatchRoute(provider,r))},verticalAlignment=Alignment.CenterVertically){
                                    Column(Modifier.weight(1f)){Text(r.txt("fixture"),fontSize=12.sp,color=White);Text("−"+number(r.number("drop"),1)+"% / +"+number(r.number("rise"),1)+"%",fontSize=10.sp,color=Soft)}
                                    Text(number(progress,1)+"%",fontSize=12.sp,color=providerColor(provider))
                                }
                                LinearProgressIndicator(progress={(progress/100).toFloat()},modifier=Modifier.fillMaxWidth().height(3.dp),color=providerColor(provider))
                            }
                            if(provider!="ElitBet")HorizontalDivider(color=Color.White.copy(alpha=.08f))
                        }
                    }
                    Text("Mișcări de cote · ultimele 6 ore",fontSize=11.sp,fontWeight=FontWeight.SemiBold,color=Soft,modifier=Modifier.padding(start=3.dp,top=3.dp))
                    HomeTopBlock("Superbet",HomeRankCache.sbRows(sbRanks,System.currentTimeMillis()).objs(),sbRanks,token,{open("top3")},{navigate(eventLink(it))})
                    listOf("Nesine","ElitBet").forEach{provider->HomeTopBlock(provider,HomeRankCache.nativeRows(directRanks,provider.uppercase(Locale.ROOT),System.currentTimeMillis()).objs(),directRanks,token,{open("direct-"+provider.lowercase(Locale.ROOT))},{selectPage(directMatchRoute(provider,it))})}
                    Text("Diagnostic și acoperire operatori  ›",fontSize=10.sp,color=Soft,modifier=Modifier.fillMaxWidth().sportsTap{navigate("system")}.padding(vertical=10.dp,horizontal=3.dp))
                    }
                }
    }
}
private data class TransportBadge(val connected:Boolean,val confirmed:Boolean,val warning:Boolean,val label:String,val warningLabel:String)
private fun transportBadge(root:JSONObject?,provider:String,now:Long):TransportBadge{
    val protocol=if(provider=="Nesine")"WS" else "SSE"
    fun unknown()=TransportBadge(false,false,false,protocol+" · neconfirmat","")
    if(root==null||root.optBoolean("stale",true))return unknown()
    val key=if(provider=="Superbet")"sse" else "direct_"+provider.lowercase(Locale.ROOT)+"_push"
    val row=root.optJSONArray("components")?.objs()?.firstOrNull{it.txt("component")==key}?:return unknown()
    val observed=millis(row.txt("observed_utc"))
    val age=now-observed
    if(observed<=0||age !in -5000L..150000L)return unknown()
    val m=row.optJSONObject("metrics")?:return unknown()
    if(provider=="Superbet"){
        val heartbeat=millis(m.txt("heartbeat_utc"));val frame=millis(m.txt("last_frame_utc"))
        val connected=m.optInt("transport_ok")==1&&m.optInt("http_status")==200&&m.txt("session_status")=="CONNECTED"&&heartbeat>0&&now-heartbeat in -5000L..150000L&&frame>0&&now-frame in -5000L..150000L&&m.txt("session_error").isBlank()
        val conflict=m.optInt("identity_conflicts")>m.optInt("provider_identity_changes_confirmed")||m.optInt("mismatch_same_increment")>0||m.txt("status")=="DATA_CONFLICT"||m.txt("status")=="CROSSCHECK_ERROR"
        val warn=conflict||row.txt("status")!="ok"
        return TransportBadge(connected,connected&&m.optInt("corroborated_changes")>0,warn,if(connected)"SSE · conectat" else "SSE · neconfirmat",if(conflict)"Integritate" else if(warn)"Verificare" else "")
    }
    val ha=m.optDouble("heartbeat_age_sec",Double.NaN);val fa=m.optDouble("frame_age_sec",Double.NaN)
    val connected=m.optBoolean("transport_connected",false)&&ha.isFinite()&&fa.isFinite()&&ha>=0&&fa>=0&&ha+age.coerceAtLeast(0L)/1000.0<=150&&fa+age.coerceAtLeast(0L)/1000.0<=150
    val confirmed=connected&&m.optBoolean("connected",false)&&m.txt("transport_state")=="DATA_CONFIRMED"
    val warn=row.txt("status")!="ok"||connected&&!confirmed
    return TransportBadge(connected,confirmed,warn,if(connected)protocol+" · conectat" else protocol+" · neconfirmat",if(connected&&!confirmed)"Așteaptă cote" else if(warn)"Verificare" else "")
}
@Composable private fun HomeTopBlock(provider:String,rows:List<JSONObject>,root:JSONObject?,token:String,open:()->Unit,match:(JSONObject)->Unit){
    val accent=providerColor(provider)
    Column(Modifier.fillMaxWidth().clip(CardShape).background(SportsVisual.card()).border(1.dp,accent.copy(alpha=.20f),CardShape).padding(horizontal=9.dp,vertical=5.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
        Row(Modifier.fillMaxWidth().heightIn(min=40.dp).sportsTap{open()},verticalAlignment=Alignment.CenterVertically){ProviderIcon(provider);Spacer(Modifier.width(7.dp));Text("Top 3 · "+provider,fontSize=15.sp,color=accent,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text("Toate  ›",fontSize=11.sp,color=Soft)}
        if(rows.isEmpty()||root==null)Text(if(root==null)"Date neconfirmate" else "Nicio mișcare eligibilă",fontSize=11.sp,color=if(root==null)Gold else Soft,modifier=Modifier.padding(vertical=8.dp))
        else rows.take(3).forEachIndexed{i,r->
            val sb=provider=="Superbet";val ko=if(sb)millis(r.txt("kickoff_utc")) else r.optLong("kickoff_ms")
            val quote=if(sb)millis(r.txt("current_utc")) else r.optLong("last_change_ms")
            val odds=if(sb)listOf("current1","currentx","current2").map{r.number(it)} else (0..2).map{directQuote(r.optJSONArray("odds"),it)}
            val first=if(sb)listOf("o1","ox","o2").map{r.number(it)} else (0..2).map{directQuote(r.optJSONArray("first_odds"),it)}
            val event=if(sb)r.txt("sb_event_id").ifBlank{r.txt("event_id")}else r.txt("event_id")
            val name=if(sb)r.txt("fixture").replace("·"," – ")else r.txt("home")+" – "+r.txt("away")
            val receipt=root.optLong("_local_received_elapsed_ms");val net=root.optLong("_local_fetch_parse_ms",-1)
            val proof=displayProbeModifier(provider.uppercase(Locale.ROOT),event,ko,quote,odds,receipt,net,token,true)
            val progress=HomeRankCache.progress(r).takeIf{it.isFinite()}
            key(provider,event,ko){
                val motion=SportsMotion.enabled(LocalContext.current)
                var previous by remember{mutableStateOf(odds)}
                val flash=remember{Animatable(0f)}
                LaunchedEffect(odds,quote){if(odds!=previous){previous=odds;if(motion){flash.snapTo(1f);flash.animateTo(0f,tween(850))}}}
                HorizontalDivider(color=Color.White.copy(alpha=.06f))
                Column(proof.fillMaxWidth().heightIn(min=56.dp).clip(RoundedCornerShape(9.dp)).background(accent.copy(alpha=.075f*flash.value)).sportsTap{match(r)}.padding(horizontal=3.dp,vertical=3.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){Text("#"+r.optInt(if(sb)"_display_rank" else "rank",i+1),fontSize=10.sp,color=accent,modifier=Modifier.width(22.dp));Text(name,fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=White,modifier=Modifier.weight(1f));Text(progress?.let{number(it,1)+"%"}?:"—",color=accent,fontSize=14.sp,fontWeight=FontWeight.Bold)}
                    if(!sb&&r.txt("ranking_version")=="INVERSION_V4_NATIVE")r.number("inversion_amplitude_pp")?.let{amplitude->Text("Vârf 6h · "+number(amplitude,2)+" pp · "+directTime(r.optLong("peak_ms")),fontSize=9.sp,color=Soft)}
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){(0..2).forEach{k->
                        val v=odds[k]?.takeIf{it.isFinite()&&it>1&&it<=1000};val b=first[k]?.takeIf{it.isFinite()&&it>1&&it<=1000}
                        Row(Modifier.weight(1f).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha=.035f)).padding(horizontal=4.dp,vertical=3.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){
                            Text(listOf("1","X","2")[k],fontSize=9.sp,color=Soft)
                            Column(Modifier.weight(1f),horizontalAlignment=Alignment.End){
                                Text(number(v,2),fontSize=13.sp,fontWeight=FontWeight.Bold,color=White)
                                if(b!=null&&v!=null)Text("← "+number(b,2),fontSize=9.sp,color=if(v<b)Green else if(v>b)Red else Soft,maxLines=1)
                            }
                        }
                    }}
                    Row(verticalAlignment=Alignment.CenterVertically){Text(directTime(ko)+" · "+if(sb)"Superbet"else directVerifiedLabel(r),fontSize=9.sp,color=Soft,modifier=Modifier.weight(1f));if(progress!=null&&progress.isFinite()){Box(Modifier.width(44.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha=.09f))){Box(Modifier.fillMaxWidth((progress.toFloat()/100f).coerceIn(0f,1f)).fillMaxHeight().background(accent))}}}
                }
            }
        }
        if(rows.isNotEmpty()&&root!=null)Text("← prima cotă observată",fontSize=9.sp,color=Soft)
    }
}
@Composable private fun PersonalSystemPage(activity:MainActivity,token:String,back:()->Unit,openInventory:(String)->Unit){
    var pulse by remember{mutableStateOf<JSONObject?>(null)};var health by remember{mutableStateOf<JSONObject?>(null)};var failed by remember{mutableStateOf(false)};var revision by remember{mutableIntStateOf(0)}
    var technicalOpen by remember{mutableStateOf(false)}
    var inv by remember{mutableStateOf<JSONObject?>(null)}
    var invError by remember{mutableStateOf(false)}
    LaunchedEffect(token,revision,technicalOpen){
        if(!technicalOpen||token.isBlank())return@LaunchedEffect
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){
                try{inv=read("/v1/direct/inventory",token,DIRECT_BASE).optJSONObject("provider_inventory");invError=inv==null}catch(e:CancellationException){throw e}catch(_:Exception){inv=null;invError=true}
                kotlinx.coroutines.delay(60000)
            }
        }
    }
    LaunchedEffect(token,revision){activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){while(true){
        try{pulse=read("/v1/pulse",token,DIRECT_BASE);failed=false}catch(e:CancellationException){throw e}catch(_:Exception){pulse=null;failed=true}
        try{health=read("/api/mobile/cutremur-health",token)}catch(e:CancellationException){throw e}catch(_:Exception){health=null}
        kotlinx.coroutines.delay(60000)
    }}}
    val labels=mapOf("direct_provider_inventory" to "Inventar independent","direct_feeds" to "Fluxuri directe","direct_nesine_push" to "Nesine · WS","direct_elitbet_push" to "ElitBet · SSE","direct_nesine" to "Nesine · REST","direct_elitbet" to "ElitBet · REST","direct_frame_audit" to "Audit cote","direct_latency" to "Latență","direct_delivery" to "Notificări REST","direct_push_info" to "Notificări PUSH","direct_native_push_info" to "PUSH nativ","direct_market_clear" to "Suspendări","direct_nesine_mobile" to "Nesine · Android","direct_elitbet_mobile" to "ElitBet · Android","direct_provider_detector" to "Detector local")
    val fresh=pulse!=null&&!pulse!!.optBoolean("stale",true)&&System.currentTimeMillis()-millis(pulse!!.txt("generated_utc")) in -5000L..180000L
    val items=(pulse?.optJSONArray("components")?.objs().orEmpty().filter{it.txt("component") in labels}.map{r->JSONObject(r.toString()).put("key",r.txt("component")).put("label",labels[r.txt("component")]).apply{if(!fresh)put("status","stale")}}+health?.optJSONArray("items")?.objs().orEmpty().filter{r->r.txt("key") in listOf("sse","prematch","db","detector","cutremur","feed_guardian","origin_shield","integrity","notifications")}).distinctBy{it.txt("key")}
    Column(Modifier.fillMaxSize().background(SportsVisual.backdrop()).padding(12.dp)){
        SectionBar("SYSTEM PULSE",back,{revision++},Green)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)){
            if(failed||items.isEmpty())Text("Telemetrie indisponibilă sau neconfirmată",fontSize=12.sp,color=Gold)
            PanelCard{
                Row(Modifier.fillMaxWidth().heightIn(min=44.dp).sportsTap{technicalOpen=!technicalOpen},verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){Text("Colectare și inventar",fontSize=15.sp,color=White,fontWeight=FontWeight.Bold);Text("Acoperire REST, loturi și reconfirmări",fontSize=11.sp,color=Soft)}
                    Text(if(technicalOpen)"−" else "+",fontSize=23.sp,color=Soft)
                }
                if(technicalOpen&&invError)Text("Date tehnice indisponibile",fontSize=11.sp,color=Gold)
                else if(technicalOpen&&inv==null)Text("Se încarcă datele tehnice…",fontSize=11.sp,color=Soft)
            }
            if(technicalOpen&&inv!=null&&!invError){
                ElitbetCoverageCard(inv?.optJSONObject("elitbet_coverage")){openInventory("ElitBet")}
                ProviderInventorySummary(inv,openInventory)
            }
            PremiumHealthRows(items)
            PanelCard{Text("Dispozitiv autorizat",fontSize=17.sp,fontWeight=FontWeight.Bold,color=White);Text("APK "+BuildConfig.VERSION_NAME,fontSize=12.sp,color=Soft);SmallAction("Asociază telefon",Modifier.fillMaxWidth()){activity.approveDevice()}}
        }
    }
}
private fun inventoryFresh(inv:JSONObject?):Boolean{
    if(inv==null||inv.txt("status") !in listOf("OK","REVIEW"))return false
    val age=System.currentTimeMillis()-inv.optLong("checked_ms",0L)
    return age in -5000L..120000L
}
private fun inventorySourceFresh(inv:JSONObject?,row:JSONObject?):Boolean=inventoryFresh(inv)&&row!=null&&System.currentTimeMillis()-row.optLong("observed_ms",0L) in -5000L..360000L
@Composable private fun ElitbetCoverageCard(c:JSONObject?,open:(()->Unit)?=null){
    val now=System.currentTimeMillis()
    val age=now-(c?.optLong("observed_ms",0L)?:0L)
    val fresh=c?.txt("status")=="OK"&&age in -5000L..120000L
    val total=c?.optInt("catalog",0)?:0
    val recent=c?.optInt("fresh_3m",0)?:0
    val checked=c?.optInt("checked",0)?:0
    val post=if(c!=null&&!c.isNull("post_clear"))c.optInt("post_clear",-1) else -1
    val valid=c?.optInt("valid_count",0)?:0
    val selected=c?.optInt("selected_count",0)?:0
    val accent=providerColor("ElitBet")
    PanelCard{
        Row(Modifier.fillMaxWidth().then(if(open!=null)Modifier.sportsTap{open()} else Modifier),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
            ProviderIcon("ElitBet")
            Text("ElitBet · colectare",fontSize=15.sp,fontWeight=FontWeight.Bold,color=White,modifier=Modifier.weight(1f))
            Text(if(fresh)"REST" else "Date neconfirmate",fontSize=10.sp,color=if(fresh)Green else Soft)
            if(open!=null)Text("›",fontSize=20.sp,color=Soft)
        }
        if(fresh&&total>0){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Column(Modifier.weight(1f)){Text("$valid/min",fontSize=24.sp,fontWeight=FontWeight.Bold,color=accent);Text("validate în ultimul lot",fontSize=10.sp,color=Soft)}
                Column(Modifier.weight(1f)){Text("$recent/$total",fontSize=24.sp,fontWeight=FontWeight.Bold,color=if(recent==total)Green else White);Text("recepție în ultimele 3 min",fontSize=10.sp,color=Soft)}
            }
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha=.08f))){
                Box(Modifier.fillMaxWidth((recent.toFloat()/total).coerceIn(0f,1f)).fillMaxHeight().background(accent))
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Text("Catalog $checked/$total",fontSize=11.sp,color=Soft)
                Text(if(post>=0)"După clearMarkets $post/$total" else "clearMarkets neconfirmat",fontSize=11.sp,color=if(post==total)Green else Gold)
            }
            val req=c?.optInt("requests",-1)?:-1
            val elapsed=c?.optLong("elapsed_ms",-1L)?:-1L
            Text("Lot $valid/$selected"+(if(req>=0)" · $req cereri" else "")+(if(elapsed>=0)" · "+number(elapsed/1000.0,2)+" s" else "")+" · "+directTime(c?.optLong("observed_ms")?:0L),fontSize=10.sp,color=Soft)
        }else Text("Acoperirea va fi afișată după următoarea recepție verificată.",fontSize=11.sp,color=Soft)
    }
}

@Composable private fun ProviderInventorySummary(inv:JSONObject?,open:(String)->Unit){
    PanelCard{
        SectionTitle("Inventar independent","REST · 48h")
        Text("Cote proprii fiecărui operator · observații REST locale.",fontSize=10.sp,color=Soft)
        listOf("Nesine","ElitBet").forEach{provider->
            val row=inv?.optJSONArray("sources")?.objs()?.singleOrNull{it.txt("source")==provider.uppercase(Locale.ROOT)}
            val fresh=inventorySourceFresh(inv,row)
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).sportsTap{open(provider)},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                ProviderIcon(provider)
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    Text(provider,fontSize=14.sp,fontWeight=FontWeight.Bold,color=providerColor(provider))
                    if(fresh&&row!=null){
                        Text(row.optInt("time_verified").toString()+" ore de start verificate",fontSize=10.sp,color=Soft)
                        Text(if(row.txt("scope")=="ROTATING_BATCH")"Ultimul lot rotativ" else "Catalog complet · "+row.optInt("enumerated")+"/"+row.optInt("reported"),fontSize=9.sp,color=Soft)
                    }else Text("Inventar neconfirmat sau expirat",fontSize=10.sp,color=Gold)
                }
                Text(if(fresh&&row!=null)row.optInt("local_valid").toString()+"/"+row.optInt("in_window") else "—",fontSize=18.sp,fontWeight=FontWeight.Bold,color=if(fresh&&row!=null&&row.optInt("local_valid")==row.optInt("in_window"))Green else Gold)
                Text("›",fontSize=20.sp,color=Soft)
            }
        }
        Text("Lotul REST este distinct de acoperirea întregului catalog.",fontSize=10.sp,color=Soft)
    }
}
@Composable private fun ProviderInventoryPage(activity:MainActivity,token:String,provider:String,back:()->Unit){
    val source=provider.uppercase(Locale.ROOT)
    val accent=providerColor(provider)
    var inv by remember(provider){mutableStateOf<JSONObject?>(null)}
    var error by remember(provider){mutableStateOf("")}
    var revision by remember(provider){mutableIntStateOf(0)}
    var filter by remember(provider){mutableStateOf("Toate")}
    var query by remember(provider){mutableStateOf("")}
    LaunchedEffect(token,provider,revision){
        if(token.isBlank()){error="Autorizare necesară";return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){
                try{val root=read("/v1/direct/inventory",token,DIRECT_BASE);inv=root.optJSONObject("provider_inventory");error=if(inv==null)"Inventar indisponibil" else ""}
                catch(e:CancellationException){throw e}catch(_:Exception){inv=null;error="Inventar indisponibil · verifică conexiunea"}
                kotlinx.coroutines.delay(60000)
            }
        }
    }
    val summary=inv?.optJSONArray("sources")?.objs()?.singleOrNull{it.txt("source")==source}
    val fresh=inventorySourceFresh(inv,summary)&&error.isBlank()
    val all=if(fresh)inv?.optJSONArray("observations")?.objs().orEmpty().filter{
        it.txt("source")==source&&it.txt("local_status")=="LOCAL_SERIES_VALID"&&it.txt("scope_status")=="IN_48H_CANDIDATE"&&it.txt("evidence")=="LOCAL_REST_OBSERVATION_ONLY"&&!it.optBoolean("alert_eligible",true)&&
        System.currentTimeMillis()-it.optLong("observed_ms",0L) in -5000L..360000L&&
        (it.txt("time_proof")=="PROVIDER_LOCAL_TIME_UNVERIFIED"||it.optLong("candidate_utc_ms",0L)>System.currentTimeMillis())&&
        (0..2).all{k->listOf("odds","first_odds").all{field->directQuote(it.optJSONArray(field),k)?.let{v->v<=1000}==true}}
    }.distinctBy{it.txt("event_id")+"|"+it.txt("market_id")+"|"+it.txt("kickoff_raw")} else emptyList()
    val shown=all.filter{r->
        val matches=query.isBlank()||(r.txt("home")+" "+r.txt("away")).contains(query.trim(),ignoreCase=true)
        matches&&when(filter){"Oră validată"->r.txt("time_proof") in listOf("PROVIDER_EPOCH","CROSS_MATCHED_UTC");"Oră provizorie"->r.txt("time_proof")=="PROVIDER_LOCAL_TIME_UNVERIFIED";else->true}
    }.sortedWith(compareBy<JSONObject>{it.optLong("candidate_utc_ms",Long.MAX_VALUE)}.thenBy{it.txt("home")}.thenBy{it.txt("event_id")})
    Column(Modifier.fillMaxSize().background(SportsVisual.backdrop(providerBackground(provider))).padding(horizontal=11.dp,vertical=8.dp)){
        SectionBar("INVENTAR · "+provider,back,{revision++},accent)
        LazyColumn(Modifier.fillMaxWidth().weight(1f),verticalArrangement=Arrangement.spacedBy(7.dp)){
            item{
                PanelCard{
                    Text("Observații REST locale",fontSize=18.sp,fontWeight=FontWeight.Bold,color=White)
                    if(fresh&&summary!=null){
                        Text(summary.optInt("local_valid").toString()+"/"+summary.optInt("in_window")+" serii valide",fontSize=24.sp,fontWeight=FontWeight.Bold,color=Green)
                        Text(summary.optInt("time_verified").toString()+" ore de start verificate",fontSize=12.sp,color=Soft)
                        Text(if(summary.txt("scope")=="ROTATING_BATCH")"Lot rotativ · nu reprezintă întreaga ofertă ElitBet" else "Catalog complet · "+summary.optInt("enumerated")+"/"+summary.optInt("reported")+" evenimente citite",fontSize=11.sp,color=Soft)
                        Text("Reconfirmat: "+directTime(summary.optLong("observed_ms")),fontSize=10.sp,color=Soft)
                    }else Text(error.ifBlank{if(inv==null)"Se încarcă inventarul…" else "Date neconfirmate sau expirate"},fontSize=12.sp,color=Gold)
                    Text("Observații informative. Nu sunt detecții oficiale, alerte sau rezultate confirmate.",fontSize=11.sp,color=Soft)
                }
            }
            if(fresh){
                item{Segments(listOf("Toate","Oră validată","Oră provizorie"),filter){filter=it}}
                item{OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Caută echipă")})}
                item{Text(shown.size.toString()+" observații disponibile",fontSize=11.sp,color=Soft)}
                items(shown,key={it.txt("event_id")+"|"+it.txt("market_id")+"|"+it.txt("kickoff_raw")}){r->ProviderInventoryRow(r,provider)}
                if(shown.isEmpty())item{Text("Nicio observație în acest filtru",fontSize=12.sp,color=Soft)}
            }
        }
    }
}
@Composable private fun ProviderInventoryRow(r:JSONObject,provider:String){
    val verified=r.txt("time_proof") in listOf("PROVIDER_EPOCH","CROSS_MATCHED_UTC")
    PanelCard{
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(r.txt("home")+" – "+r.txt("away"),fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=White,modifier=Modifier.weight(1f))
            Text("REST local",fontSize=10.sp,color=Soft)
        }
        Text(if(verified)directTime(r.optLong("candidate_utc_ms")) else r.txt("kickoff_raw").replace("T"," ")+" · fus orar neconfirmat",fontSize=11.sp,color=if(verified)Soft else Gold)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){(0..2).forEach{k->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha=.035f)).padding(6.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text(listOf("1","X","2")[k],fontSize=10.sp,color=Soft)
                Text(number(directQuote(r.optJSONArray("odds"),k),2),fontSize=16.sp,fontWeight=FontWeight.Bold,color=White)
                Text("Inițial "+number(directQuote(r.optJSONArray("first_odds"),k),2),fontSize=10.sp,color=Soft)
            }
        }}
        Text("Capturi REST: "+r.optInt("history_count")+" · ultima schimbare "+directTime(r.optLong("changed_ms")),fontSize=10.sp,color=Soft)
        Text("Reconfirmare "+directTime(r.optLong("observed_ms")),fontSize=10.sp,color=Soft)
    }
}
@Composable private fun RadarPreview(provider:String,running:Boolean){
    val accent=providerColor(provider)
    val context=LocalContext.current
    val owner=generateSequence(context){(it as? android.content.ContextWrapper)?.baseContext?.takeIf{b->b!==it}}.filterIsInstance<androidx.lifecycle.LifecycleOwner>().firstOrNull()
    val motion=SportsMotion.enabled(context)
    var sweep by remember{mutableFloatStateOf(0f)}
    LaunchedEffect(running,motion,owner){
        if(running&&motion&&owner!=null)owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            var start=0L
            while(true){withFrameNanos{t->if(start==0L)start=t;sweep=((t-start)%4800000000L)/4800000000f}}
        }else sweep=0f
    }
    Canvas(Modifier.size(58.dp,47.dp).semantics{contentDescription=provider+if(running)" · flux confirmat" else " · flux neconfirmat"}){
        val tint=if(running)accent else Soft
        val c=Offset(size.width*.5f,size.height*.52f);val rx=size.width*.45f;val ry=size.height*.36f
        drawOval(Color(0xFF090F17),Offset(c.x-rx,c.y-ry+3.dp.toPx()),androidx.compose.ui.geometry.Size(rx*2,ry*2))
        drawOval(Brush.radialGradient(listOf(tint.copy(alpha=.17f),Color(0xFF101A26)),center=c,radius=rx.coerceAtLeast(1f)),Offset(c.x-rx,c.y-ry),androidx.compose.ui.geometry.Size(rx*2,ry*2))
        for(k in 1..3){val f=k/3f;drawOval(tint.copy(alpha=.38f),Offset(c.x-rx*f,c.y-ry*f),androidx.compose.ui.geometry.Size(rx*2*f,ry*2*f),style=Stroke(.8.dp.toPx()))}
        for(k in 0..7){val a=k*Math.PI/4;drawLine(tint.copy(alpha=.18f),c,Offset(c.x+rx*kotlin.math.cos(a).toFloat(),c.y+ry*kotlin.math.sin(a).toFloat()),.6.dp.toPx())}
        if(running){for(k in 0..22){val a=sweep*2*Math.PI-k*.035;drawLine(tint.copy(alpha=if(k==0).95f else .18f*(1-k/23f)),c,Offset(c.x+rx*kotlin.math.cos(a).toFloat(),c.y+ry*kotlin.math.sin(a).toFloat()),if(k==0)1.3.dp.toPx()else .8.dp.toPx())}}
        drawCircle(tint,1.8.dp.toPx(),c)
    }
}
@Composable private fun PremiumRadarEntry(provider:String,summary:String,state:String,fresh:Boolean,stream:TransportBadge,open:()->Unit){
    val tint=providerColor(provider)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).sportsTap(onClick=open).heightIn(min=54.dp).padding(horizontal=2.dp,vertical=2.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
        RadarPreview(provider,stream.connected&&stream.confirmed)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){ProviderIcon(provider);Spacer(Modifier.width(5.dp));Text(provider,fontSize=14.sp,fontWeight=FontWeight.Bold,color=White)}
            Text(if(!fresh)state else if(stream.connected&&stream.warning)stream.label+" · "+stream.warningLabel else if(stream.connected&&stream.confirmed)"Flux confirmat" else if(stream.connected)"Transport conectat · așteaptă cote" else "REST disponibil · PUSH neconfirmat",fontSize=10.sp,color=if(fresh&&stream.connected&&stream.confirmed&&!stream.warning)Soft else Gold)
        }
        Column(horizontalAlignment=Alignment.End){Text(summary,fontSize=23.sp,fontWeight=FontWeight.Bold,color=if(summary=="—")Soft else tint);Text("active",fontSize=9.sp,color=Soft)}
        Text("›",fontSize=20.sp,color=Soft)
    }
}
@Composable private fun PremiumHealthRows(items:List<JSONObject>){
    val warnings=items.filter{it.txt("status") !in listOf("ok","paused")}.sortedBy{when(it.txt("status")){"down"->0;"stale"->1;else->2}}
    val normal=items.filter{it.txt("status") in listOf("ok","paused")}
    if(warnings.isNotEmpty()){
        Text("Necesită atenție · "+warnings.size,fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=Gold)
        warnings.forEach{r->
            Column(Modifier.fillMaxWidth().clip(R).background(Panel).border(1.dp,stateColor(r.txt("status")).copy(alpha=.20f),R).padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){Text(r.txt("label"),fontSize=12.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f));Text(stateText(r.txt("status")),fontSize=10.sp,color=stateColor(r.txt("status")))}
                Text(r.txt("detail"),fontSize=11.sp,color=Soft)
            }
        }
    }
    if(normal.isNotEmpty()){
        Text("Servicii operaționale / în pauză · "+normal.size,fontSize=12.sp,color=Soft,fontWeight=FontWeight.SemiBold)
        normal.chunked(2).forEach{group->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){group.forEach{r->
            Column(Modifier.weight(1f).clip(R).background(Panel).padding(9.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(r.txt("label"),fontSize=12.sp,fontWeight=FontWeight.SemiBold)
                Text(stateText(r.txt("status")),fontSize=10.sp,color=stateColor(r.txt("status")))
                Text(r.txt("detail"),fontSize=11.sp,color=Soft)
            }
        };if(group.size==1)Spacer(Modifier.weight(1f))}}
    }
}
@Composable private fun Feed(name:String,item:JSONObject?,modifier:Modifier,sse:Boolean){
    val status=item?.txt("status").orEmpty()
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha=.055f)).heightIn(min=39.dp).padding(horizontal=10.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
        val heartbeat=item?.txt("status").orEmpty()+":"+item?.number("age_s").toString()
        val pulse=remember{androidx.compose.animation.core.Animatable(1f)}
        val motion=SportsMotion.enabled(LocalContext.current)
        LaunchedEffect(heartbeat,motion){if(status=="ok"&&motion){pulse.snapTo(1.45f);pulse.animateTo(1f,androidx.compose.animation.core.tween(360))}else pulse.snapTo(1f)}
        Box(Modifier.size(7.dp).graphicsLayer{scaleX=pulse.value;scaleY=pulse.value}.clip(RoundedCornerShape(50)).background(stateColor(status)))
        Spacer(Modifier.width(6.dp));Column{Text(name,fontWeight=FontWeight.Bold,fontSize=12.sp);Text((if(status=="ok")if(sse)"Conectat" else "HTTP 200" else stateText(status))+(item?.number("age_s")?.let{" · "+number(it)+"s"}?:""),fontSize=10.sp,color=Soft)}
    }
}
@Composable private fun NavCard(key:String,label:String,count:String,a:Color,b:Color,accent:Color,onClick:()->Unit){
    val tint=accent
    val interactions=remember{MutableInteractionSource()}
    val pressed by interactions.collectIsPressedAsState()
    val motion=SportsMotion.enabled(LocalContext.current)
    val scale by animateFloatAsState(if(pressed&&motion).98f else 1f,animationSpec=spring(dampingRatio=.9f,stiffness=650f),label="card press")
    val haptic=LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().heightIn(min=82.dp).graphicsLayer{scaleX=scale;scaleY=scale}.clip(SportsVisual.shape).background(Brush.horizontalGradient(listOf(a.copy(alpha=.68f),SportsVisual.panel,b.copy(alpha=.65f)))).border(1.dp,accent.copy(alpha=.20f),SportsVisual.shape).clickable(interactionSource=interactions,indication=LocalIndication.current){haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);onClick()}.padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha=.075f)),contentAlignment=Alignment.Center){
            Canvas(Modifier.size(20.dp)){
                val w=size.width;val h=size.height;val stroke=1.8.dp.toPx()
                when(key){
                    "top3"->{val points=listOf(.08f to .5f,.25f to .5f,.37f to .20f,.54f to .80f,.67f to .5f,.92f to .5f);for(j in 1 until points.size)drawLine(tint,Offset(w*points[j-1].first,h*points[j-1].second),Offset(w*points[j].first,h*points[j].second),stroke)}
                    "dna"->{for(j in 0..10){val t=j/10f;val x=w*(.5f+.31f*kotlin.math.sin(t*6.283185f));val xx=w-x;drawCircle(tint,1.3.dp.toPx(),Offset(x,h*t));drawCircle(tint,1.3.dp.toPx(),Offset(xx,h*t));if(j%2==0)drawLine(tint.copy(alpha=.7f),Offset(x,h*t),Offset(xx,h*t),stroke)}}
                    "breaking","news-intelligence"->{drawRect(tint,Offset(w*.18f,h*.18f),androidx.compose.ui.geometry.Size(w*.64f,h*.64f),style=androidx.compose.ui.graphics.drawscope.Stroke(stroke));for(j in 1..3)drawLine(tint,Offset(w*.30f,h*(.22f+j*.14f)),Offset(w*.70f,h*(.22f+j*.14f)),stroke)}
                    else->{for(r in listOf(.40f,.25f,.10f))drawCircle(tint,w*r,style=androidx.compose.ui.graphics.drawscope.Stroke(stroke));drawLine(tint,center,Offset(w*.9f,h*.1f),stroke)}
                }
            }
        }
        Spacer(Modifier.width(13.dp));Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(label,fontWeight=FontWeight.Bold,fontSize=17.sp,color=White);Text(count,color=Color(0xFFB4C2CF),fontSize=11.sp)};Spacer(Modifier.width(8.dp));Text("›",fontSize=24.sp,color=Soft)
    }
}
@Composable private fun Performance(p:JSONObject?){
    val w=p.number("wins");val l=p.number("losses");val n=p.number("pending")
    val profit=p.number("profit");val stake=p.number("settled_stake")
    val roi=if(profit!=null&&stake!=null&&stake>0)100*profit/stake else null
    val total=(w?:0.0)+(l?:0.0)+(n?:0.0)
    Column(Modifier.fillMaxWidth().clip(CardShape).background(Brush.linearGradient(listOf(Color(0xFF16352F),Color(0xFF14232D)))).border(1.dp,Green.copy(alpha=.19f),CardShape).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth()){Text("PERFORMANȚĂ · SIMULĂRI",fontSize=10.sp,color=Soft,fontWeight=FontWeight.SemiBold);Spacer(Modifier.weight(1f));Text("Tot istoricul",fontSize=10.sp,color=Soft)}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Column(Modifier.weight(1f)){Text("ROI decontat",fontSize=10.sp,color=Soft);Text(if(roi==null)"—" else signed(roi)+"%",fontSize=27.sp,fontWeight=FontWeight.Bold,color=if(roi!=null&&roi<0)Red else Green)}
            Column(Modifier.weight(1f)){Text("Profit / pierdere virtuală",fontSize=10.sp,color=Soft);Text(if(profit==null)"—" else signed(profit,2)+" lei",fontSize=25.sp,fontWeight=FontWeight.Bold,color=if(profit!=null&&profit<0)Red else Green)}
        }
        Canvas(Modifier.fillMaxWidth().height(3.dp)){
            drawLine(Color.White.copy(alpha=.12f),Offset(0f,size.height/2),Offset(size.width,size.height/2),size.height)
            if(total>0){var x=0f;listOf((w?:0.0) to Green,(l?:0.0) to Red,(n?:0.0) to Gold).forEach{(v,c)->val end=x+size.width*(v/total).toFloat();drawLine(c,Offset(x,size.height/2),Offset(end,size.height/2),size.height);x=end}}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("WIN "+number(w),color=Green,fontSize=11.sp);Text("LOSS "+number(l),color=Red,fontSize=11.sp);Text("PENDING "+number(n),color=Gold,fontSize=11.sp)}
        Text("Miză virtuală decontată: "+number(stake,2)+" lei",fontSize=10.sp,color=Soft)
    }
}
@Composable private fun Stat(label:String,value:String,modifier:Modifier,onClick:()->Unit){
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Panel).sportsTap(onClick=onClick).padding(10.dp)){Text(label,fontSize=11.sp,color=Soft);Text(value,fontWeight=FontWeight.Bold,fontSize=23.sp)}
}


private val DnaBlue = SportsVisual.blue
private val CardShape = SportsVisual.shape
private val PageBg = SportsVisual.bg
private fun dateTime(v:String)=runCatching{DateTimeFormatter.ofPattern("dd.MM · HH:mm").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.parse(v))}.getOrDefault(v.take(10).ifBlank{"—"})
private fun millis(v:String)=runCatching{Instant.parse(v).toEpochMilli()}.getOrDefault(0L)
private fun teams(f:String):List<String>{val t=f.split(Regex("\\s*[·–—]\\s*|\\s+-\\s+"),limit=2);return if(t.size==2)t else listOf(f,"")}
private fun identity(r:JSONObject)=r.txt("event_id")+"|"+r.txt("kickoff_utc")
private fun statusLabel(s:String)=when(s){"WIN"->"Câștig virtual";"LOSS"->"Pierdere virtuală";"VOID"->"Anulat";"NO_SIMULATION"->"Fără simulare";"PENDING"->"În așteptare";else->s.ifBlank{"—"}}
private fun matrixLabel(s:String)=when(s){"INSUFFICIENT_CAPTURES"->"Capturi insuficiente";"LOW_MOVEMENT"->"Mișcare redusă";"RARE_SEQUENCE"->"Secvență rară";"REPEATING_MOTIF"->"Secvență repetitivă";"COMPARABLE"->"Comparabilă";"NO_REFERENCE"->"Fără referințe";else->s.ifBlank{"—"}}
@Composable private fun SectionBar(title:String,back:()->Unit,reload:()->Unit,tint:Color=DnaBlue){
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
        TextButton(onClick=back,contentPadding=PaddingValues(horizontal=4.dp)){Text("‹ Înapoi",color=tint,fontSize=13.sp)}
        Spacer(Modifier.weight(1f));Text(title,fontSize=12.sp,color=Soft,fontWeight=FontWeight.SemiBold,maxLines=1)
        Spacer(Modifier.weight(1f));TextButton(onClick=reload,modifier=Modifier.size(48.dp),contentPadding=PaddingValues(0.dp)){Text("↻",fontSize=23.sp,color=tint)}
    }
}
@Composable private fun PanelCard(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().clip(CardShape).background(SportsVisual.card()).border(1.dp,Color.White.copy(alpha=.07f),CardShape).then(modifier).padding(13.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}
@Composable private fun SectionTitle(s:String,detail:String=""){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){Text(s,modifier=Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=15.sp,color=White,maxLines=3,overflow=TextOverflow.Ellipsis);if(detail.isNotBlank())Text(detail,modifier=Modifier.widthIn(max=110.dp),fontSize=10.sp,color=Soft,maxLines=2,overflow=TextOverflow.Ellipsis)}}
@Composable private fun Chip(label:String,tint:Color){Text(label,modifier=Modifier.clip(RoundedCornerShape(8.dp)).background(tint.copy(alpha=.14f)).padding(horizontal=8.dp,vertical=5.dp),fontSize=10.sp,color=tint,fontWeight=FontWeight.SemiBold,maxLines=1)}
@Composable internal fun SportsSegments(values:List<String>,selected:String,set:(String)->Unit){
    if(values.isEmpty())return
    val enabled=SportsMotion.enabled(LocalContext.current)
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SportsVisual.segment).padding(4.dp)){
        val cell=maxWidth/values.size
        val index=values.indexOf(selected).coerceAtLeast(0)
        val position by androidx.compose.animation.core.animateDpAsState(cell*index,animationSpec=tween(if(enabled)280 else 0,easing=SportsVisual.easing),label="segment glide")
        Box(Modifier.offset(x=position).width(cell).height(44.dp).padding(horizontal=2.dp).clip(SportsVisual.smallShape).background(SportsVisual.selection))
        Row(Modifier.fillMaxWidth()){
            values.forEach{v->
                val chosen=v==selected
                val foreground by androidx.compose.animation.animateColorAsState(if(chosen)White else Soft,animationSpec=tween(if(enabled)210 else 0),label="segment text")
                Box(Modifier.weight(1f).clip(SportsVisual.smallShape).sportsTap{if(!chosen)set(v)}.height(44.dp).padding(horizontal=3.dp),contentAlignment=Alignment.Center){
                    Text(v,color=foreground,fontSize=12.sp,fontWeight=if(chosen)FontWeight.Bold else FontWeight.Medium,maxLines=2,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}
@Composable private fun Segments(values:List<String>,selected:String,set:(String)->Unit)=SportsSegments(values,selected,set)
@Composable private fun TeamLine(name:String,score:String,tint:Color=White){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        val initials=name.trim().split(Regex("\\s+")).take(2).map{it.take(1)}.joinToString("").uppercase(Locale.ROOT)
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Color(0xFF35566C),Color(0xFF263448)))),contentAlignment=Alignment.Center){Text(initials.ifBlank{"—"},fontSize=11.sp,fontWeight=FontWeight.Bold,color=Color(0xFFDCEEFF))}
        Text(name.ifBlank{"—"},modifier=Modifier.weight(1f),fontSize=16.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
        AnimatedContent(targetState=score,label="score"){v->Text(v,fontSize=25.sp,fontWeight=FontWeight.Bold,color=tint)}
    }
}
@Composable private fun DnaStat(label:String,value:String,modifier:Modifier,tint:Color=DnaBlue){Column(modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF101A27)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(label,fontSize=10.sp,color=Soft);AnimatedContent(targetState=value,label="stat"){v->Text(v,fontSize=20.sp,fontWeight=FontWeight.Bold,color=tint,maxLines=2)}}}
@Composable private fun MarketDnaPage(activity:MainActivity,token:String,back:()->Unit,initialEvent:String="",openPuls:()->Unit={}){
    var payload by remember{mutableStateOf<JSONObject?>(null)}
    var error by remember{mutableStateOf("")}
    var refreshing by remember{mutableStateOf(false)}
    var revision by remember{mutableIntStateOf(0)}
    var tab by remember{mutableStateOf("Meciuri")}
    var area by remember{mutableStateOf("Radar")}
    var observation by remember{mutableStateOf<JSONObject?>(null)}
    var selected by remember{mutableStateOf("")}
    val listState=rememberLazyListState()
    val all=payload?.optJSONArray("items")?.objs().orEmpty()
    var monitorRows by remember(activity){mutableStateOf(SmartRadar.rows(activity))}
    DisposableEffect(activity){
        val prefs=SmartRadar.p(activity)
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener{_,k->if(k=="liveRows")activity.runOnUiThread{monitorRows=SmartRadar.rows(activity)}}
        prefs.registerOnSharedPreferenceChangeListener(listener)
        monitorRows=SmartRadar.rows(activity)
        onDispose{prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    val live=SmartRadar.mergeScores(payload?.optJSONArray("live")?:JSONArray(),monitorRows).objs()
    val perf=payload?.optJSONObject("performance")
    val health=payload?.optJSONObject("health")
    val engineAge=System.currentTimeMillis()-millis(health?.txt("checked_utc").orEmpty())
    val temporalHealth=payload?.optJSONObject("temporal")?.optJSONObject("health")
    val temporalAge=System.currentTimeMillis()-millis(temporalHealth?.txt("checked_utc").orEmpty())
    val engineFresh=health?.txt("status")=="OK"&&engineAge in 0L..360000L&&error.isBlank()
    val temporalFresh=temporalHealth?.txt("status")=="OK"&&temporalAge in 0L..180000L&&error.isBlank()
    LaunchedEffect(token,revision){
        if(token.isBlank()){error="Autorizare necesară";return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){refreshing=true;try{val next=read("/api/mobile/market-dna",token);payload=next;SmartRadar.acceptDnaScores(activity,next.optJSONArray("live")?:JSONArray());error=""}catch(e:CancellationException){throw e}catch(_:Exception){error="Date indisponibile · verifică conexiunea"}finally{refreshing=false};kotlinx.coroutines.delay(60000)}
        }
    }
    val ordered=all.sortedWith(compareBy<JSONObject>{r->when(sportState(r,live.find{identity(it)==identity(r)})){"LIVE"->0;"AWAITING_SCORE"->1;"UPCOMING"->2;"UNKNOWN"->3;else->4}}.thenBy{millis(it.txt("kickoff_utc"))})
    var initialHandled by remember(initialEvent){mutableStateOf(initialEvent.isBlank())}
    LaunchedEffect(payload,initialEvent){if(!initialHandled&&payload!=null){initialHandled=true;val matches=all.filter{it.txt("event_id")==initialEvent};if(matches.size==1)selected=identity(matches.first())}}
    LaunchedEffect(payload,selected){if(payload!=null&&selected.isNotEmpty()&&all.none{identity(it)==selected})selected=""}
    BackHandler(enabled=selected.isNotEmpty()||observation!=null||area!="Radar"){if(observation!=null)observation=null else if(selected.isNotEmpty())selected="" else area="Radar"}
    if(observation!=null){ObservationDossier(observation!!,token){observation=null};return}
    AnimatedContent(targetState=selected,transitionSpec={
        (fadeIn(tween(220))+slideInHorizontally(tween(290)){if(targetState.isNotEmpty())it/8 else -it/8})
          .togetherWith(fadeOut(tween(140)))
    },label="DNA detail"){screen->
        val active=all.find{identity(it)==screen}
        if(active!=null){
            val pager=rememberPagerState(initialPage=ordered.indexOfFirst{identity(it)==screen}.coerceAtLeast(0),pageCount={ordered.size})
            Column(Modifier.fillMaxSize()){
                HorizontalPager(state=pager,modifier=Modifier.weight(1f).fillMaxWidth(),key={i->identity(ordered[i])}){i->val r=ordered[i];DnaDetail(r,live.find{identity(it)==identity(r)},token,{selected=""})}
                Text("‹  "+(pager.currentPage+1)+" / "+ordered.size+"  ·  Glisează între meciuri  ›",modifier=Modifier.fillMaxWidth().padding(8.dp),fontSize=11.sp,color=Soft,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        else {
    val shown=ordered.filter{r->val state=sportState(r,live.find{identity(it)==identity(r)});if(area=="Arhivă")state in listOf("FINAL","VOID") else when(tab){"LIVE"->state=="LIVE";"Urmează"->state=="UPCOMING";else->state !in listOf("FINAL","VOID")}}.let{if(area=="Arhivă")it.sortedByDescending{r->millis(r.txt("kickoff_utc"))}else it}
    LaunchedEffect(area){listState.scrollToItem(0)}
    LazyColumn(state=listState,modifier=Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF19374C),PageBg,PageBg),endY=900f)),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{SectionBar("MARKET DNA",back,{revision++})}
        item{Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp)).background(Color(0xFF172637)).padding(17.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
            Text("SB RADAR · MARKET INTELLIGENCE",fontSize=10.sp,color=DnaBlue,fontWeight=FontWeight.Bold,letterSpacing=1.1.sp)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Market DNA",fontSize=30.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Canvas(Modifier.size(46.dp)){for(i in 0..10){val t=i/10f;val x=size.width*(.5f+.31f*kotlin.math.sin(t*6.283185f));val y=size.height*t;drawCircle(DnaBlue,2.dp.toPx(),Offset(x,y));drawCircle(DnaBlue,2.dp.toPx(),Offset(size.width-x,y));if(i%2==0)drawLine(DnaBlue.copy(alpha=.6f),Offset(x,y),Offset(size.width-x,y),1.3.dp.toPx())}}}
            Text("Fusion V3 · Market Language · Temporal",fontSize=12.sp,color=Soft)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                val enabled=payload?.optJSONObject("config")?.optInt("enabled")==1
                Chip(if(payload==null)"Neconfirmat" else if(!enabled)"Motor oprit" else if(engineFresh)"● Motor activ" else "Date neactualizate",if(enabled&&engineFresh)Green else Gold)
                Text(clock(health?.txt("checked_utc").orEmpty()),fontSize=10.sp,color=Soft)
            }
            Text("Ultima sincronizare API: "+dateTime(payload?.txt("now").orEmpty()),fontSize=11.sp,color=Soft)
            if(error.isNotBlank()&&payload!=null)Text("Afișare cache · nu sunt date live confirmate",fontSize=11.sp,color=Gold)
        }}
        if(refreshing)item{LinearProgressIndicator(Modifier.fillMaxWidth(),color=DnaBlue)}
        if(error.isNotBlank())item{Text(error,color=Gold,fontSize=12.sp)}

        item{Segments(listOf("Radar","Limbaj","Arhivă","Motor"),area){area=it;tab="Meciuri"}}
        if(area=="Radar"){
            item{Segments(listOf("Meciuri","LIVE","Urmează"),tab){tab=it}}
        if(shown.isEmpty())item{PanelCard{Text(if(payload==null)"Date indisponibile" else "Nicio înregistrare în această secțiune",color=Soft,fontSize=13.sp)}}
        shown.groupBy{r->sportState(r,live.find{identity(it)==identity(r)})}.forEach{(state,rows)->
            item(key="sport:"+state){Row(Modifier.fillMaxWidth().padding(horizontal=3.dp,vertical=3.dp),verticalAlignment=Alignment.CenterVertically){Text(sportGroup(state),fontSize=12.sp,color=if(state=="LIVE")Green else Soft,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text(rows.size.toString(),fontSize=11.sp,color=Soft)}}
            items(rows,key={identity(it)}){r->DnaMatchCard(r,live.find{identity(it)==identity(r)}){selected=identity(r)}}
        }

            if(tab!="LIVE"){
                val findings=payload?.optJSONObject("temporal")?.optJSONArray("findings")?.objs().orEmpty().filter{r->all.none{identity(it)==identity(r)}}
                item{SectionTitle("Observații Fusion","Analiză statistică")}
                if(findings.isEmpty())item{Text("Nicio observație suplimentară disponibilă.",fontSize=12.sp,color=Soft)}
                items(findings,key={"fusion:"+identity(it)}){r->ObservationCard(r){observation=r}}
            }
        }
        if(area=="Limbaj")item{LanguageDictionary(token,revision)}
        if(area=="Arhivă"){
        item{PanelCard{SectionTitle("Performanță simulări","50 lei virtuali");val profit=perf.number("profit");val stake=perf.number("settled_stake");Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){DnaStat("Profit virtual",signed(profit,2),Modifier.weight(1f),if((profit?:0.0)<0)Red else Green);DnaStat("ROI decontat",if(stake!=null&&stake>0&&profit!=null)signed(100*profit/stake)+"%" else "—",Modifier.weight(1f),if((profit?:0.0)<0)Red else Green)}
            Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){DnaStat("WIN",number(perf.number("wins")),Modifier.weight(1f),Green);DnaStat("LOSS",number(perf.number("losses")),Modifier.weight(1f),Red);DnaStat("În curs",number(perf.number("pending")),Modifier.weight(1f))}
            Text(number(perf.number("total"))+" detecții · "+number(perf.number("simulations"))+" simulări",fontSize=11.sp,color=Soft)
            Text("Referință statistică: favorit curent. Exclusiv virtual; fără predicție validată.",fontSize=10.sp,color=Soft)
        }}

            item{SectionTitle("Meciuri detectate","Rezultate")}
        if(shown.isEmpty())item{PanelCard{Text(if(payload==null)"Date indisponibile" else "Nicio înregistrare în această secțiune",color=Soft,fontSize=13.sp)}}
        shown.groupBy{r->sportState(r,live.find{identity(it)==identity(r)})}.forEach{(state,rows)->
            item(key="sport:"+state){Row(Modifier.fillMaxWidth().padding(horizontal=3.dp,vertical=3.dp),verticalAlignment=Alignment.CenterVertically){Text(sportGroup(state),fontSize=12.sp,color=if(state=="LIVE")Green else Soft,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text(rows.size.toString(),fontSize=11.sp,color=Soft)}}
            items(rows,key={identity(it)}){r->DnaMatchCard(r,live.find{identity(it)==identity(r)}){selected=identity(r)}}
        }

            item{FusionArchive(token,revision){r->observation=r}}
        }
        if(area=="Motor"){
            item{PanelCard(Modifier.sportsTap{openPuls()}){SectionTitle("PULS V5  ›","Cercetare");Text("Arhivă proprie · validare prospectivă · 50 lei virtuali",fontSize=12.sp,color=PulsPurple)}}
            item{ShadowLab(token,revision)}
            item{FusionStatus(payload?.optJSONObject("temporal"),token)}
            item{PanelCard{SectionTitle("Actualitatea motorului","Nu este test FCM");Text("Checkpoint · "+if(engineFresh)"actualizat" else "neconfirmat sau expirat",fontSize=13.sp,color=if(engineFresh)Green else Gold);Text("Temporal · "+if(temporalFresh)"actualizat" else "neconfirmat sau expirat",fontSize=13.sp,color=if(temporalFresh)Green else Gold);Text("Sănătatea motorului nu confirmă livrarea notificărilor pe telefon.",fontSize=11.sp,color=Soft)}}
        item{PanelCard{SectionTitle("Motorul ADN",(payload?.optJSONArray("models")?.length()?.toString()?:"—")+" modele");listOf("Isolation Forest" to "Anomalii globale","Local Outlier Factor" to "Raritate locală","Multivariate DTW" to "Traiectorii comparabile","Change Point" to "Schimbări de regim","Matrix Profile" to "Secvențe 45 / 90 min").forEach{(n,d)->Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(n,fontSize=12.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f));Text(d,fontSize=10.sp,color=Soft)}};Text("Consens 2/3: IF, LOF, DTW. Change Point și Matrix Profile sunt descriptive.",color=Soft,fontSize=10.sp)}}

        }
    }
        }
    }
}
private fun freshLive(l:JSONObject?):Boolean=l!=null&&!l.isNull("home_score")&&!l.isNull("away_score")&&millis(l.txt("live_utc"))>=millis(l.txt("kickoff_utc"))&&System.currentTimeMillis()-millis(l.txt("live_utc")) in 0L..119999L&&l.txt("period") in listOf("R1","R2","HT","1H","2H")

private fun sportState(r:JSONObject,l:JSONObject?):String{
    if(r.txt("event_status") in listOf("CANCELLED","CANCELED","POSTPONED","ABANDONED")||r.txt("period_status") in listOf("AB","NÎ")||r.txt("sport_state")=="VOID")return "VOID"
    if(r.txt("event_status")=="FINISHED"||r.txt("sport_state")=="FINAL")return "FINAL"
    if(freshLive(l))return "LIVE"
    val k=millis(r.txt("kickoff_utc"));return if(k<=0L)"UNKNOWN" else if(k>System.currentTimeMillis())"UPCOMING" else "AWAITING_SCORE"
}
private fun sportGroup(s:String)=when(s){"LIVE"->"● MECIURI LIVE";"UPCOMING"->"URMEAZĂ · ORA STARTULUI";"AWAITING_SCORE"->"AȘTEPTARE SCOR";"FINAL"->"REZULTATE FINALE";"VOID"->"ANULATE / AMÂNATE";else->"NECONFIRMAT"}
@Composable private fun SportsTeamFace(name:String,tint:Color,modifier:Modifier=Modifier){
    Text(name.ifBlank{"—"},modifier=modifier.padding(vertical=8.dp),fontSize=15.sp,fontWeight=FontWeight.Bold,color=White,textAlign=androidx.compose.ui.text.style.TextAlign.Center,maxLines=3,overflow=TextOverflow.Ellipsis)
}
@Composable private fun DnaMatchCard(r:JSONObject,l:JSONObject?,open:(()->Unit)?=null){
    val sport=sportState(r,l);val fresh=sport=="LIVE";val final=sport=="FINAL";val state=r.txt("result_status");val nm=teams(r.txt("fixture"));val ticket=r.txt("selection").isNotBlank()
    val soon=sport=="UPCOMING"&&millis(r.txt("kickoff_utc"))-System.currentTimeMillis()<=15*60000L
    val accent=if(fresh)Green else if(soon)Gold else DnaBlue
    val label=when(sport){"LIVE"->if(l?.txt("period")=="HT")"PAUZĂ" else (l?.txt("minute")?:"—")+"′ LIVE";"UPCOMING"->if(soon)"ÎN CURÂND"else "PROGRAMAT";"FINAL"->"FINAL";"VOID"->"ANULAT / AMÂNAT";else->"SCOR NECONFIRMAT"}
    if(ticket){
        val ed=r.optJSONObject("editorial_summary")
        val footer=(ed?.let{it.optInt("news_count").toString()+" știri · "+(if(it.optInt("lineup_count")>0)"XI disponibil" else "XI neconfirmat")+" · "+it.optInt("context_count")+" contexte · "}.orEmpty())+"Detecție "+clock(r.txt("first_utc"))
        VirtualReceipt(r,l,"MARKET DNA",DnaBlue,r.txt("selection"),r.number("odds"),state,meta="ADN "+r.txt("votes")+"/3",footer=footer,compact=true,onOpen=open)
        return
    }
    val shades=when(sport){"LIVE"->listOf(Color(0xFF193D37),Color(0xFF14232B));"UPCOMING"->listOf(Color(0xFF24384E),Color(0xFF182330));else->listOf(Color(0xFF23303F),Color(0xFF17212B))}
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(shades)).border(1.dp,accent.copy(alpha=.28f),RoundedCornerShape(20.dp)).then(if(open!=null)Modifier.sportsTap{open()}else Modifier).padding(13.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){VoteMarks(r.optJSONObject("proof"),r.optInt("votes",-1));Text("ADN · "+r.txt("votes")+"/3",fontSize=10.sp,color=DnaBlue,fontWeight=FontWeight.Bold)};Chip(label,accent)}
        if(!ticket){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            SportsTeamFace(nm[0],Color(0xFF9CC9FF),Modifier.weight(1f))
            Column(Modifier.weight(1.05f),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)){
                val score=if(final&&!r.isNull("home90")&&!r.isNull("away90"))r.txt("home90")+" – "+r.txt("away90") else if(fresh)l?.txt("home_score")+" – "+l?.txt("away_score") else if(sport=="UPCOMING")hourStamp(r.txt("kickoff_utc"))else "—"
                AnimatedContent(targetState=score,label="sports score"){v->Text(v,fontSize=if(sport=="UPCOMING")24.sp else 32.sp,fontWeight=FontWeight.Bold,color=White,maxLines=1)}
                Text(if(fresh)label else if(sport=="UPCOMING")dateTime(r.txt("kickoff_utc")).substringBefore(" ·")else label,fontSize=10.sp,color=accent,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            }
            SportsTeamFace(nm[1],Color(0xFFEAC09C),Modifier.weight(1f))
        }
        if(fresh){
            val progress by animateFloatAsState((if(l?.txt("period")=="HT") .5f else (l?.optInt("minute",0)?:0)/90f).coerceIn(0f,1f),label="live progress")
            LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth().height(3.dp),color=Green,trackColor=Color.White.copy(alpha=.12f))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Cornere "+l?.txt("corners_home").orEmpty().ifBlank{"—"}+" – "+l?.txt("corners_away").orEmpty().ifBlank{"—"},fontSize=11.sp,color=Soft,modifier=Modifier.weight(1f));Text("Scor la "+clock(l?.txt("live_utc").orEmpty()),fontSize=10.sp,color=Soft)}
        }
        }
        Text("◉ Detecție ADN · fără simulare",fontSize=11.sp,color=Gold,modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF232F3B)).padding(9.dp))
        val ed=r.optJSONObject("editorial_summary")
        if(ed!=null)Text(ed.optInt("news_count").toString()+" știri asociate · "+(if(ed.optInt("lineup_count")>0)"Date XI disponibile" else "XI neconfirmat")+" · "+ed.optInt("context_count")+" contexte",fontSize=11.sp,color=Soft)
        if(open!=null)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Detecție "+clock(r.txt("first_utc")),fontSize=10.sp,color=Soft,modifier=Modifier.weight(1f));if(!ticket)Text("Fișa meciului  ›",fontSize=12.sp,color=DnaBlue,fontWeight=FontWeight.SemiBold)}
    }
}
@Composable private fun EditorialPanel(ed:JSONObject?,section:String){
    val context=LocalContext.current
    fun open(url:String){if(url.startsWith("https://")||url.startsWith("http://"))runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}}
    PanelCard{
        SectionTitle(when(section){"Știri"->"Știri din Dosare";"XI"->"Echipe și loturi";else->"Context sportiv"},"D1 · sursă comună")
        if(ed==null){Text("Date editoriale neîncărcate",color=Soft,fontSize=12.sp);return@PanelCard}
        if(ed.txt("source")=="UNAVAILABLE"){Text("Sursa editorială indisponibilă",fontSize=12.sp,color=Gold);return@PanelCard}
        if(section=="Știri"){
            val news=ed.optJSONArray("news")?.objs().orEmpty()
            if(news.isEmpty())Text("Nicio știre verificată asociată în Dosare. Aceasta nu confirmă absența știrilor.",fontSize=13.sp,color=Soft)
            news.forEach{n->Column(Modifier.fillMaxWidth().sportsTap{open(n.txt("url"))}.padding(vertical=5.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){Text(n.txt("title"),fontSize=14.sp,fontWeight=FontWeight.SemiBold);Text(n.txt("club")+" · "+n.txt("source")+" · "+dateTime(n.txt("published_utc").ifBlank{n.txt("first_seen_utc")}),fontSize=10.sp,color=Soft);if(n.optInt("late")==1)Text("Informație marcată tardivă",fontSize=10.sp,color=Gold);Text("Sursa originală ›",fontSize=11.sp,color=DnaBlue)};HorizontalDivider(color=Color.White.copy(alpha=.07f))}
        }else if(section=="XI"){
            val xi=ed.optJSONObject("lineup")
            if(xi==null)Text("XI neconfirmat · publicarea sau verificarea este încă necesară.",fontSize=13.sp,color=Soft)
            else{val complete=xi.txt("evidence")=="XI_CONFIRMED"&&listOf("home","away").all{xi.optJSONObject(it)?.optJSONArray("starting_xi")?.length()==11};Chip(if(complete)"XI confirmate · 11 + 11" else "XI parțial / neconfirmat",if(complete)Green else Gold);Text("Verificat "+dateTime(xi.txt("checked_utc")),fontSize=11.sp,color=Soft);listOf("home","away").forEachIndexed{j,side->val x=xi.optJSONObject(side);Text(if(j==0)"GAZDE" else "OASPEȚI",fontSize=11.sp,color=DnaBlue,fontWeight=FontWeight.Bold);listOf("starting_xi" to "Titulari","reserves" to "Rezerve").forEach{(key,title)->val arr=x?.optJSONArray(key);if(arr!=null&&arr.length()>0){Text(title,fontSize=11.sp,color=Soft);for(i in 0 until arr.length()){val name=arr.optJSONObject(i)?.txt("name")?:arr.optString(i);Text(name,fontSize=12.sp)}}}};val urls=xi.optJSONArray("source_urls");if(urls!=null)for(i in 0 until urls.length()){val u=urls.optString(i);TextButton(onClick={open(u)}){Text("Sursa "+(i+1)+" ›",color=DnaBlue)}}}
        }else{
            val obj=ed.optJSONArray("objectives")?.objs().orEmpty();val ctx=ed.optJSONArray("context")?.objs().orEmpty()
            if(obj.isEmpty()&&ctx.isEmpty())Text("Context încă nedocumentat pentru acest meci.",fontSize=13.sp,color=Soft)
            obj.forEach{o->Text(o.txt("club")+" · "+o.txt("confidence"),fontSize=12.sp,fontWeight=FontWeight.Bold);Text(o.txt("summary_ro"),fontSize=12.sp,color=Soft);if(o.txt("coach_context_ro").isNotBlank())Text(o.txt("coach_context_ro"),fontSize=12.sp);Text("Verificat "+dateTime(o.txt("checked_utc")),fontSize=10.sp,color=Soft);val urls=o.optJSONArray("source_urls");if(urls!=null)for(i in 0 until urls.length()){val u=urls.optString(i);TextButton(onClick={open(u)}){Text("Sursa "+(i+1)+" ›",color=DnaBlue)}}}
            ctx.forEach{c->val r=c.optJSONObject("research");Text((r?.txt("club")?:c.txt("side"))+" · "+c.txt("coverage"),fontSize=12.sp,fontWeight=FontWeight.Bold);Text("Verificat "+dateTime(c.txt("checked_utc")),fontSize=10.sp,color=Soft);val notes=r?.optJSONArray("notes");if(notes!=null)for(i in 0 until notes.length())Text(notes.optString(i),fontSize=12.sp,color=Soft);val sources=r?.optJSONArray("sources");if(sources!=null)for(i in 0 until sources.length()){val source=sources.optJSONObject(i);if(source!=null&&source.txt("url").isNotBlank())TextButton(onClick={open(source.txt("url"))}){Text(source.txt("label").ifBlank{"Sursa originală"},color=DnaBlue,fontSize=11.sp)}}}
        }
        Text("Context documentat, nu explicație cauzală demonstrată a mișcării cotelor.",fontSize=10.sp,color=Soft)
    }
}

private fun fusionLabel(s:String)=when(s){"KNOWN_PATTERN"->"Tipar cunoscut";"MIXED_EVIDENCE"->"Dovezi mixte";"CORROBORATED_ANOMALY"->"Anomalie coroborată";"TEMPORAL_ANOMALY"->"Raritate temporală";"CHECKPOINT_ANOMALY"->"Anomalie la checkpoint";"DATA_INSUFFICIENT"->"Date insuficiente";else->"Neclasificat"}
private fun rarityLabel(s:String)=when(s){"ANOMALY_CALIBRATION_REJECTED"->"Calibrare respinsă · fără vot";"RARE_TEMPORAL_PATTERN"->"Raritate peste prag";"WITHIN_REFERENCE"->"În intervalul de referință";"INSUFFICIENT_FEATURES"->"Caracteristici insuficiente";else->"Necalibrat / indisponibil"}
@Composable private fun FusionEvidence(f:JSONObject?){
    val similarity=f?.optJSONObject("similarity");val temporal=f?.optJSONObject("temporal");val checkpoint=f?.optJSONObject("checkpoint");val matrix=f?.optJSONObject("matrix");val cp=f?.optJSONObject("change_point")
    PanelCard{
        SectionTitle("DNA Fusion V3","Dovezi separate")
        if(f==null){Text("Fuziune încă indisponibilă",color=Soft,fontSize=12.sp);return@PanelCard}
        Text(fusionLabel(f.txt("state")),fontSize=22.sp,fontWeight=FontWeight.Bold,color=if(f.txt("state")=="KNOWN_PATTERN")Green else DnaBlue)
        Text("Temporal Anomaly · "+rarityLabel(temporal?.txt("status").orEmpty()),fontSize=12.sp,color=Gold)
        Text("DNA Similarity · "+when(similarity?.txt("status")){"KNOWN_PATTERN"->"Tipar cunoscut";"NOT_CLOSE"->"Niciun tipar suficient de apropiat";else->"Date insuficiente"},fontSize=12.sp,color=Green)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){DnaStat("Distanță",number(similarity.number("distance"),3),Modifier.weight(1f));DnaStat("Prag",number(similarity.number("threshold"),3),Modifier.weight(1f))}
        if(checkpoint!=null){Text("IF / LOF / DTW · "+checkpoint.txt("votes")+"/3 · "+if(checkpoint.optBoolean("contemporary"))"Contemporan"else "Dovadă istorică",fontSize=12.sp,color=DnaBlue);Text("Captură "+dateTime(checkpoint.txt("quote_utc")),fontSize=10.sp,color=Soft)}
        if(cp!=null)Text("Change Point · "+number(cp.number("value"),3)+" / "+number(cp.number("threshold"),3)+" · descriptiv",fontSize=11.sp,color=Soft)
        matrix?.optJSONArray("windows")?.objs().orEmpty().forEach{w->Text("Matrix "+w.txt("window_min")+" min · "+matrixLabel(w.txt("status"))+" · descriptiv",fontSize=11.sp,color=Soft)}
        val n=similarity?.optJSONArray("neighbors")?.objs().orEmpty()
        if(n.isNotEmpty()){Text("Vecini temporali istorici",fontSize=12.sp,fontWeight=FontWeight.SemiBold);n.forEach{q->Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(q.txt("fixture").ifBlank{"Meci #"+q.txt("event_id")},fontSize=11.sp,modifier=Modifier.weight(1f));Text(number(q.number("distance"),3),fontSize=11.sp,color=Soft)}}}
        Text("Observație statistică, nu predicție. Fără alertă sau simulare nouă din Fusion.",fontSize=10.sp,color=Soft)
    }
}
@Composable private fun TemporalPanel(t:JSONObject?){
    val o=t?.optJSONObject("observation");val f=o?.optJSONObject("features")
    PanelCard{
        SectionTitle("ADN temporal","1 · X · 2")
        if(o?.txt("status")!="EVALUATED"||f==null){Text("Capturi insuficiente sau analiză încă indisponibilă.",fontSize=12.sp,color=Soft);return@PanelCard}
        val quality=f.optJSONObject("quality")
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(quality?.txt("captures").orEmpty()+" capturi",fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Chip(if(quality?.txt("origin")=="ORIGIN_VERIFIED")"Origine verificată" else "Origine neconfirmată",Gold)}
        Text("Evaluat "+dateTime(o.txt("checked_utc"))+" · Cote "+dateTime(o.txt("quote_utc")),fontSize=10.sp,color=Soft)
        val rows=listOf("Viteză maximă · pp/min" to f.optJSONObject("velocity")?.optJSONArray("max_abs_pp_min"),"Viteză cote · %/min" to f.optJSONObject("velocity")?.optJSONArray("max_abs_odds_pct_min"),"Accelerație · pp/min²" to f.optJSONObject("acceleration")?.optJSONArray("max_abs_pp_min2"),"Oscilații/oră" to f.optJSONObject("oscillation")?.optJSONArray("per_hour"),"Stabilizare · minute" to f.optJSONObject("stabilization")?.optJSONArray("per_selection_minutes"))
        rows.forEach{(n,a)->Text(n,fontSize=11.sp,color=Soft,fontWeight=FontWeight.SemiBold);Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("1","X","2").forEachIndexed{j,label->Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF101A27)).padding(8.dp)){Text(label,fontSize=10.sp,color=Soft);Text(number(a?.optDouble(j)?.takeIf{it.isFinite()},3),fontSize=16.sp,fontWeight=FontWeight.Bold,color=DnaBlue)}}}}
        HorizontalDivider(color=Color.White.copy(alpha=.08f))
        Text("Ordinea mișcărilor observate",fontSize=13.sp,fontWeight=FontWeight.SemiBold)
        val moves=f.optJSONArray("movement_order")?.objs().orEmpty()
        if(moves.isEmpty())Text("Nicio mișcare peste prag",fontSize=11.sp,color=Soft)
        moves.groupBy{it.txt("observed_utc")}.toSortedMap().forEach{(at,group)->Text(dateTime(at)+" · "+group.joinToString(" + "){m->m.txt("selection")+" "+if(m.txt("direction")=="UP")"↑"else "↓"}+if(group.size>1)" · aceeași captură"else "",fontSize=11.sp,color=Soft)}
        val inv=f.optJSONObject("inversion");val first=inv?.optJSONObject("first")
        Text("Inversări observate: "+(inv?.txt("count")?:"—"),fontSize=13.sp,fontWeight=FontWeight.SemiBold)
        if(first!=null){Text(first.txt("from")+" → "+first.txt("to")+" · între "+dateTime(first.txt("interval_start_utc"))+" și "+dateTime(first.txt("observed_utc")),fontSize=11.sp,color=DnaBlue)}
        Text("Momentul exact dintre două capturi nu poate fi confirmat.",fontSize=10.sp,color=Soft)
        val c=f.optJSONObject("correlation");val m=f.optJSONObject("margin")
        Text("Corelații 1–X / 1–2 / X–2",fontSize=12.sp,fontWeight=FontWeight.SemiBold)
        Text(listOf("one_x","one_two","x_two").joinToString("  /  "){number(c.number(it),3)},fontSize=16.sp,color=DnaBlue,fontWeight=FontWeight.Bold)
        Text("Marjă · "+number(m.number("first_pct"),2)+"% → "+number(m.number("last_pct"),2)+"% · "+signed(m.number("delta_pp"),2)+" pp",fontSize=12.sp,color=Soft)
        Text("Stabilizare observată: "+number(f.optJSONObject("stabilization").number("observed_minutes"),1)+" min. Pauze >30 min: "+quality?.txt("gaps_over_30min").orEmpty()+".",fontSize=10.sp,color=Soft)
        if(quality?.optBoolean("truncated")==true)Text("Istoric trunchiat: analiza nu este completă.",fontSize=11.sp,color=Gold)
    }
    FusionEvidence(f?.optJSONObject("fusion"))
}
@Composable private fun FusionStatus(t:JSONObject?,token:String){
    val models=t?.optJSONArray("models")?.objs().orEmpty();val beats=t?.optJSONArray("heartbeat")?.objs().orEmpty();val findings=t?.optJSONArray("findings")?.objs().orEmpty();val health=t?.optJSONObject("health")
    var expanded by remember{mutableStateOf(false)}
    PanelCard(Modifier.clickable{expanded=!expanded}.animateContentSize()){
        SectionTitle("DNA Fusion V3","Motor temporal")
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){DnaStat("Similarity",models.count{it.optInt("similarity_validated")==1}.toString()+"/3",Modifier.weight(1f),Green);DnaStat("Anomaly",models.count{it.optInt("anomaly_validated")==1}.toString()+"/3",Modifier.weight(1f),Gold);DnaStat("Puls 1 min",beats.count{it.txt("trigger_kind")=="CRON_MINUTE"&&it.txt("status")=="OK"}.toString()+"/"+beats.size,Modifier.weight(1f))}
        Text("Ultima evaluare "+dateTime(health?.txt("checked_utc").orEmpty())+" · "+health?.txt("status").orEmpty(),fontSize=10.sp,color=Soft)
        Text("Raritatea nevalidată nu votează. Similaritatea este informativă.",fontSize=10.sp,color=Soft)
        Text(if(expanded)"Ascunde modelele  ⌃" else "Calibrare și validare  ⌄",color=DnaBlue,fontSize=13.sp)
        if(expanded)models.forEach{m->val a=m.optJSONObject("metrics");Text(when(m.txt("band")){"T0_30"->"0–30 min";"T30_180"->"30–180 min";else->"3–24h"},fontWeight=FontWeight.Bold,fontSize=12.sp);Text("Train "+m.optJSONObject("metrics")?.txt("train").orEmpty()+" · Test "+a?.txt("holdout").orEmpty()+" · Similarity "+number(a.number("similarity_rate")?.times(100),1)+"%",fontSize=10.sp,color=Soft);Text("Raritate în test "+number(a.number("anomaly_rate")?.times(100),1)+"% · "+if(m.optInt("anomaly_validated")==1)"Validată"else "Respinsă",fontSize=10.sp,color=Gold)}
    }
}


private fun languageBand(b:String)=when(b){"T0_30"->"0–30 min";"T30_180"->"30–180 min";"T180_1440"->"3–24h";else->b}
private fun languageMetric(k:String)=when(k){"velocity1"->"Viteză 1";"velocityX"->"Viteză X";"velocity2"->"Viteză 2";"acceleration1"->"Accelerație 1";"accelerationX"->"Accelerație X";"acceleration2"->"Accelerație 2";"onset1"->"Debut 1";"onsetX"->"Debut X";"onset2"->"Debut 2";"stability"->"Stabilizare";"inversions"->"Inversări";"first_inversion"->"Prima inversare";"oscillation1"->"Oscilații 1";"oscillationX"->"Oscilații X";"oscillation2"->"Oscilații 2";"corr1X"->"Corelație 1–X";"corr12"->"Corelație 1–2";"corrX2"->"Corelație X–2";"margin_delta"->"Variația marjei";"margin_range"->"Amplitudinea marjei";"delta1"->"Deplasare 1";"deltaX"->"Deplasare X";"delta2"->"Deplasare 2";else->k}
@Composable private fun LanguageProfile(p:JSONObject?){
    if(p==null)return
    Text("Caracteristici distinctive",fontSize=12.sp,fontWeight=FontWeight.SemiBold)
    p.optJSONArray("dominant")?.objs().orEmpty().forEach{d->
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(languageMetric(d.txt("key")),fontSize=12.sp,modifier=Modifier.weight(1f));val z=d.number("z");Box(Modifier.width(72.dp).height(8.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF283747))){if(z!=null)Box(Modifier.fillMaxHeight().fillMaxWidth((kotlin.math.abs(z)/5.0).toFloat().coerceIn(0f,1f)).background(if(z<0)Gold else DnaBlue))};Spacer(Modifier.width(7.dp));Text(signed(z,2)+" z",fontSize=11.sp,color=DnaBlue)}
    }
    Text("Antrenare "+p.txt("train_n")+" · Calibrare "+p.txt("cal_n"),fontSize=10.sp,color=Soft)
}
@Composable private fun LanguageMatch(l:JSONObject?){
    val state=l?.txt("status").orEmpty()
    PanelCard{
        SectionTitle("Market Language","Memorie statistică")
        Text(when(state){"MATCHED"->"Familie recunoscută";"UNKNOWN"->"Tipar necunoscut";"INSUFFICIENT"->"Date insuficiente";else->"Analiză indisponibilă"},fontSize=20.sp,fontWeight=FontWeight.Bold,color=if(state=="MATCHED")Green else Gold)
        if(state in listOf("MATCHED","UNKNOWN")){
            Text((if(state=="UNKNOWN")"Cea mai apropiată: "else "")+l?.txt("family").orEmpty()+" · "+languageBand(l?.txt("band").orEmpty()),fontSize=12.sp,color=DnaBlue)
            val e=l?.optJSONObject("evidence")
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){DnaStat("Distanță",number(e.number("distance"),3),Modifier.weight(1f));DnaStat("Prag",number(e.number("threshold"),3),Modifier.weight(1f))}
            LanguageProfile(l?.optJSONObject("profile"))
            Text("Captură "+dateTime(l?.txt("quote_utc").orEmpty())+" · Evaluare "+dateTime(l?.txt("checked_utc").orEmpty()),fontSize=10.sp,color=Soft)
            Text(l?.txt("revision").orEmpty(),fontSize=9.sp,color=Soft)
        }
        Text("Familie statistică exploratorie; nu indică rezultatul meciului sau o cauză demonstrată.",fontSize=10.sp,color=Soft)
    }
}
@Composable private fun LanguageDictionary(token:String,revision:Int){
    var open by remember{mutableStateOf(true)}
    var data by remember{mutableStateOf<JSONObject?>(null)}
    var error by remember{mutableStateOf("")}
    var band by remember{mutableStateOf("T0_30")}
    var selected by remember{mutableStateOf("")}
    LaunchedEffect(open,token,revision){if(open){try{data=read("/api/mobile/market-dna?language=1",token).optJSONObject("language");error=if(data==null)"Dicționar indisponibil"else ""}catch(e:CancellationException){throw e}catch(_:Exception){error="Dicționar indisponibil"}}}
    PanelCard(Modifier.clickable{open=!open}.animateContentSize()){
        SectionTitle("Market Language","Dicționar ADN")
        Text("Familii descoperite din comportamentul cotelor",fontSize=12.sp,color=Soft)
        Text(if(open)"Închide dicționarul  ⌃" else "Deschide dicționarul  ⌄",color=DnaBlue,fontSize=13.sp)
        if(open){
            if(error.isNotBlank())Text(error,color=Gold,fontSize=11.sp)
            if(data==null&&error.isBlank())Text("Se încarcă…",color=Soft,fontSize=11.sp)
            val models=data?.optJSONArray("models")?.objs().orEmpty()
            val m=models.find{it.txt("band")==band}
            val dict=data?.optJSONArray("dictionary")?.objs().orEmpty()
            val forward=data?.optJSONArray("forward")?.objs().orEmpty()
            val metrics=m?.optJSONObject("metrics")
            val total=models.sumOf{it.optJSONArray("families")?.length()?:0}
            val supported=models.sumOf{it.optJSONArray("families")?.objs().orEmpty().count{p->p.optInt("train_n")>=25&&p.optInt("cal_n")>=15}}
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){DnaStat("Familii",total.toString(),Modifier.weight(1f));DnaStat("Cu suport",supported.toString(),Modifier.weight(1f),Green);DnaStat("Prospectiv",forward.sumOf{it.optInt("n")}.toString(),Modifier.weight(1f))}
            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){listOf("T0_30","T30_180","T180_1440").forEach{b->TextButton(onClick={band=b;selected=""},modifier=Modifier.weight(1f)){Text(languageBand(b),color=if(b==band)DnaBlue else Soft,fontSize=10.sp)}}}
            if(metrics!=null){val n=metrics.optInt("holdout");val a=metrics.optInt("holdout_accepted");Text("Recunoaștere retrospectivă: "+a+"/"+n+" · "+if(n>0)number(100.0*a/n,1)+"%" else "—",fontSize=12.sp,fontWeight=FontWeight.SemiBold);Text("Antrenare "+metrics.txt("train")+" · Calibrare "+metrics.txt("cal"),fontSize=10.sp,color=Soft)}
            m?.optJSONArray("families")?.objs().orEmpty().forEach{p->
                val id=p.txt("id");val row=dict.find{it.txt("band")==band&&it.txt("family")==id};val adequate=p.optInt("train_n")>=25&&p.optInt("cal_n")>=15
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(Color(0xFF203D52),Color(0xFF202638)))).clickable{selected=if(selected==id)""else id}.animateContentSize().padding(11.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(id,fontSize=14.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Chip(if(adequate)"Suport suficient"else "Candidat",if(adequate)Green else Gold)}
                    Text(p.optJSONArray("dominant")?.objs().orEmpty().take(2).joinToString(" · "){languageMetric(it.txt("key"))},fontSize=11.sp,color=Soft)
                    Text(if(selected==id)"Ascunde profilul"else "Profilul familiei ›",fontSize=10.sp,color=DnaBlue)
                    if(selected==id){LanguageProfile(p);if(row!=null){Text("Test istoric · "+row.txt("observations")+" observații · "+row.txt("verified_results")+" rezultate verificate",fontSize=11.sp,color=Soft);Text("Știri cunoscute: "+row.txt("with_news_at_cutoff")+" · XI cunoscut: "+row.txt("with_xi_at_cutoff"),fontSize=11.sp,color=Soft)}else Text("Nicio observație asociată în setul de test.",fontSize=10.sp,color=Soft)}
                }
            }
            val run=data?.optJSONObject("health");val learn=data?.optJSONObject("learning")
            Text("Motor: "+run?.txt("status").orEmpty().ifBlank{"Neconfirmat"}+" · "+dateTime(run?.txt("checked_utc").orEmpty()),fontSize=10.sp,color=Soft)
            Text("Învățare: "+learn?.txt("status").orEmpty().ifBlank{"Neconfirmată"}+" · "+learn?.txt("detail").orEmpty(),fontSize=10.sp,color=Soft)
            Text("Recunoaștere statistică, nu precizie predictivă. Validarea prospectivă este separată.",fontSize=10.sp,color=Soft)
        }
    }
}


private fun observationStatus(r:JSONObject):String=when(r.txt("sport_state")){"FINAL"->"Final";"VOID"->"Anulat / amânat";"LIVE"->"LIVE";"AWAITING_SCORE"->"Scor neconfirmat";else->if(millis(r.txt("kickoff_utc"))>System.currentTimeMillis())"Programat" else "Scor neconfirmat"}
@Composable private fun ObservationCard(r:JSONObject,open:()->Unit){
    val nm=teams(r.txt("fixture"));val label=fusionLabel(r.txt("state"));val tint=if(r.txt("state")=="KNOWN_PATTERN")Green else Gold
    PanelCard(Modifier.sportsTap{open()}){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(label,fontSize=11.sp,fontWeight=FontWeight.Bold,color=tint,modifier=Modifier.weight(1f));Text(hourStamp(r.txt("kickoff_utc")),fontSize=11.sp,color=Soft)}
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Text(nm[0],modifier=Modifier.weight(1f),fontSize=15.sp,fontWeight=FontWeight.SemiBold,maxLines=2)
            Text(if(!r.isNull("home90")&&!r.isNull("away90"))r.txt("home90")+" – "+r.txt("away90") else "VS",fontSize=15.sp,color=DnaBlue,fontWeight=FontWeight.Bold)
            Text(nm[1],modifier=Modifier.weight(1f),fontSize=15.sp,fontWeight=FontWeight.SemiBold,maxLines=2,textAlign=androidx.compose.ui.text.style.TextAlign.End)
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(observationStatus(r)+" · "+dateTime(r.txt("quote_utc")),fontSize=10.sp,color=Soft,modifier=Modifier.weight(1f));Text("Fișă ›",fontSize=12.sp,color=DnaBlue,fontWeight=FontWeight.SemiBold)}
    }
}
@Composable private fun FusionArchive(token:String,revision:Int,open:(JSONObject)->Unit){
    var rows by remember{mutableStateOf<List<JSONObject>>(emptyList())}
    var status by remember{mutableStateOf("Se încarcă…")}
    LaunchedEffect(token,revision){try{rows=read("/api/mobile/market-dna?fusion_archive=1",token).optJSONArray("archive")?.objs().orEmpty();status=if(rows.isEmpty())"Nicio observație arhivată disponibilă."else ""}catch(e:CancellationException){throw e}catch(_:Exception){status="Arhivă indisponibilă"}}
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        SectionTitle("Arhivă Fusion","Ultimele 50")
        if(status.isNotBlank())Text(status,color=Soft,fontSize=12.sp)
        rows.forEach{r->ObservationCard(r){open(r)}}
    }
}
@Composable private fun MarketReading(t:JSONObject?,l:JSONObject?){
    val o=t?.optJSONObject("observation");val f=o?.optJSONObject("features");val fusion=f?.optJSONObject("fusion");val sim=fusion?.optJSONObject("similarity")
    var technical by remember(o?.txt("checked_utc")){mutableStateOf(false)}
    PanelCard{
        SectionTitle("Ce a observat motorul","Interpretare")
        if(f==null||o?.txt("status")!="EVALUATED"){Text("Analiza temporală nu este disponibilă.",fontSize=12.sp,color=Soft);return@PanelCard}
        val lang=l?.txt("status").orEmpty();val d=sim.number("distance");val threshold=sim.number("threshold");val rarity=fusion?.optJSONObject("temporal")
        Text("Market Language",fontSize=12.sp,color=DnaBlue,fontWeight=FontWeight.Bold)
        Text(when(lang){"MATCHED"->"Familie recunoscută · "+l?.txt("family").orEmpty();"UNKNOWN"->"Nicio familie confirmată";else->"Clasificare indisponibilă"},fontSize=18.sp,fontWeight=FontWeight.Bold,color=if(lang=="MATCHED")Green else Soft)
        Text("DNA Similarity",fontSize=12.sp,color=DnaBlue,fontWeight=FontWeight.Bold)
        Text(when(sim?.txt("status")){"KNOWN_PATTERN"->"Exemple individuale apropiate";"NOT_CLOSE"->"Fără exemple suficient de apropiate";"LOW_MOVEMENT"->"Mișcare redusă";else->"Comparație indisponibilă"},fontSize=14.sp,color=Soft)
        if(d!=null&&threshold!=null)Text("Distanță "+number(d,3)+" / limită "+number(threshold,3),fontSize=11.sp,color=Soft)
        if(lang=="MATCHED"&&sim?.txt("status")=="NOT_CLOSE")Text("Familia generală este recunoscută, dar detaliile traiectoriei diferă de exemplele individuale.",fontSize=12.sp,color=Soft)
        Text("Temporal Anomaly",fontSize=12.sp,color=DnaBlue,fontWeight=FontWeight.Bold)
        Text(rarityLabel(rarity?.txt("status").orEmpty()),fontSize=13.sp,color=Gold)
        val experimental=f.optJSONObject("rarity_candidate")
        if(experimental?.txt("status")=="PROVISIONAL_RESEARCH")Text("V5 experimental · fără vot în Fusion. Scor "+number(experimental.number("score"),3)+" / prag "+number(experimental.number("threshold"),3),fontSize=11.sp,color=Soft)
        Text("Fusion: "+fusionLabel(fusion?.txt("state").orEmpty()),fontSize=12.sp,color=Soft)
        val orig=f.optJSONArray("first_odds");val cur=f.optJSONArray("last_odds")
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("1","X","2").forEachIndexed{j,n->val v=priceDelta(orig?.optDouble(j)?.takeIf{it.isFinite()},cur?.optDouble(j)?.takeIf{it.isFinite()});Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF101A27)).padding(8.dp)){Text(n,fontSize=11.sp,color=Soft);Text(pct(v),fontSize=18.sp,fontWeight=FontWeight.Bold,color=pctColor(v));Text(number(orig?.optDouble(j)?.takeIf{it.isFinite()},2)+" → "+number(cur?.optDouble(j)?.takeIf{it.isFinite()},2),fontSize=10.sp,color=Soft)}}}
        val move=f.optJSONArray("movement_order")?.objs().orEmpty()
        if(move.isNotEmpty()){
            Text("Debuturi observate (probabilități normalizate)",fontSize=12.sp,fontWeight=FontWeight.SemiBold)
            move.groupBy{it.txt("observed_utc")}.toSortedMap().forEach{(at,group)->Text(dateTime(at)+" · "+group.joinToString(" + "){it.txt("selection")}+if(group.size>1)" · aceeași captură"else "",fontSize=12.sp,color=Soft)}
            Text("Ordinea este cea a capturilor, nu a debutului exact al mișcărilor.",fontSize=10.sp,color=Soft)
        }
        val inv=f.optJSONObject("inversion");val n=inv?.optInt("count",0)?:0
        if(n>0)Text("Au fost observate "+n+" inversări între 1 și 2.",fontSize=12.sp,color=Soft)
        val quality=f.optJSONObject("quality")
        Text((quality?.txt("captures")?:"—")+" capturi · "+dateTime(o.txt("quote_utc"))+" · "+if(quality?.txt("origin")=="ORIGIN_VERIFIED")"Origine verificată"else "Origine neconfirmată",fontSize=10.sp,color=Soft)
        Text("Aceste observații descriu piața, nu rezultatul sportiv sau cauza mișcării.",fontSize=11.sp,color=Soft)
        TextButton(onClick={technical=!technical}){Text(if(technical)"Ascunde profilul tehnic"else "Profil tehnic și dovezi ›",color=DnaBlue)}
    }
    if(technical){LanguageMatch(l);TemporalPanel(t)}
}
@Composable private fun ObservationDossier(r:JSONObject,token:String,back:()->Unit){
    var data by remember(identity(r)){mutableStateOf<JSONObject?>(null)}
    var error by remember(identity(r)){mutableStateOf("")}
    var retry by remember{mutableIntStateOf(0)}
    var section by remember{mutableStateOf("Rezumat")}
    LaunchedEffect(identity(r),retry){try{data=read("/api/mobile/market-dna?observation_only=1&event_id="+r.txt("event_id")+"&kickoff_utc="+Uri.encode(r.txt("kickoff_utc")),token).optJSONObject("dossier");error=if(data==null)"Dosar indisponibil"else ""}catch(e:CancellationException){throw e}catch(_:Exception){error="Dosar indisponibil · verifică conexiunea"}}
    BackHandler{back()}
    val match=data?.optJSONObject("match")?:r
    val nm=teams(match.txt("fixture"));val t=data?.optJSONObject("temporal")
    LazyColumn(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF173449),PageBg,PageBg),endY=700f)),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{SectionBar("FIȘA MECIULUI",back,{retry++})}
        item{PanelCard{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("OBSERVAȚIE FUSION",fontSize=10.sp,color=DnaBlue,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Chip(observationStatus(match),DnaBlue)}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Text(nm[0],fontSize=19.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                Column(horizontalAlignment=Alignment.CenterHorizontally){Text(if(!match.isNull("home90")&&!match.isNull("away90"))match.txt("home90")+" – "+match.txt("away90") else hourStamp(match.txt("kickoff_utc")),fontSize=24.sp,fontWeight=FontWeight.Bold);Text(dateTime(match.txt("kickoff_utc")),fontSize=10.sp,color=Soft)}
                Text(nm[1],fontSize=19.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            }
        }}
        item{Segments(listOf("Rezumat","ADN","Știri","XI"),section){section=it}}
        if(error.isNotBlank())item{Text(error,color=Gold,fontSize=12.sp)}
        if(data==null&&error.isBlank())item{Text("Se încarcă dosarul…",color=Soft,fontSize=12.sp)}
        if(section=="Rezumat")item{MarketReading(t,data?.optJSONObject("language"));EditorialPanel(data?.optJSONObject("editorial"),"Rezumat")}
        if(section=="ADN")item{LanguageMatch(data?.optJSONObject("language"));TemporalPanel(t)}
        if(section=="Știri"||section=="XI")item{EditorialPanel(data?.optJSONObject("editorial"),section)}
    }
}

@Composable private fun DnaDetail(r:JSONObject,l:JSONObject?,token:String,back:()->Unit){
    var detail by remember(identity(r)){mutableStateOf<JSONObject?>(null)}
    var problem by remember(identity(r)){mutableStateOf("")}
    var retry by remember{mutableIntStateOf(0)}
    var section by remember(identity(r)){mutableStateOf("Rezumat")}
    LaunchedEffect(identity(r),retry){try{detail=read("/api/mobile/market-dna?event_id="+r.txt("event_id")+"&kickoff_utc="+Uri.encode(r.txt("kickoff_utc")),token).optJSONObject("item");problem=""}catch(e:CancellationException){throw e}catch(_:Exception){problem="Detaliile suplimentare sunt indisponibile."}}
    val p=(detail?:r).optJSONObject("proof")
    LazyColumn(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF173449),PageBg,PageBg),endY=700f)),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
        item{Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){TextButton(onClick=back){Text("‹ Market DNA",color=DnaBlue)};Spacer(Modifier.weight(1f));Text("FIȘA ADN",fontSize=12.sp,color=Soft);TextButton(onClick={retry++}){Text("↻",color=DnaBlue)}}}
        item{DnaMatchCard(r,l)}
        item{
            val context=LocalContext.current
            val url=SuperbetMatchLink.exact(r.txt("event_id"),r.txt("fixture"),r.txt("superbet_url"))
            if(url.isNotBlank())OutlinedButton(onClick={SuperbetMatchLink.open(context,url)},modifier=Modifier.fillMaxWidth()){Text("Meci exact Superbet ↗",color=White,fontWeight=FontWeight.SemiBold)}
            else Text("Link Superbet indisponibil · identitate neconfirmată",fontSize=11.sp,color=Soft)
        }
        item{Segments(listOf("Rezumat","Cote","ADN","Știri","XI"),section){section=it}}
        if(section=="ADN")item{LanguageMatch(detail?.optJSONObject("language"));TemporalPanel(detail?.optJSONObject("temporal"))}
        if(section=="Rezumat")item{MatchTimeline(r,detail);MarketReading(detail?.optJSONObject("temporal"),detail?.optJSONObject("language"))}
        if(section=="Rezumat"||section=="Știri"||section=="XI")item{EditorialPanel(detail?.optJSONObject("editorial"),section)}
        if(problem.isNotBlank())item{Text(problem,color=Gold,fontSize=11.sp)}
        if(section=="Rezumat"||section=="Cote")item{PanelCard{SectionTitle("Prima detecție","T−"+r.txt("cut_min")+" min");Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){Text("Consens "+r.txt("votes")+"/3",fontSize=20.sp,fontWeight=FontWeight.Bold,color=DnaBlue);VoteMarks(p,r.optInt("votes",-1))};Text(if(p?.txt("origin_quality")=="ORIGIN_VERIFIED")"Origine verificată" else "Prima captură disponibilă · origine neconfirmată",fontSize=11.sp,color=Soft)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){val orig=p?.optJSONArray("origin_odds");val cur=p?.optJSONArray("checkpoint_odds");listOf("1","X","2").forEachIndexed{j,n->val o=orig?.optDouble(j)?.takeIf{it.isFinite()&&it>1};val q=cur?.optDouble(j)?.takeIf{it.isFinite()&&it>1};val delta=if(o!=null&&q!=null)100*(q/o-1)else null;Column(Modifier.weight(1f).clip(R).background(Color(0xFF101A27)).padding(9.dp)){Text("Cota "+n,fontSize=10.sp,color=Soft);Text(number(q,2),fontSize=21.sp,fontWeight=FontWeight.Bold);Text(number(o,2)+" → "+signed(delta)+"%",fontSize=10.sp,color=if((delta?:0.0)<0)Green else if((delta?:0.0)>0)Red else Soft)}}}
            DnaChart(p?.optJSONArray("sequence"),p?.optJSONObject("chart"),detail?.optJSONObject("temporal")?.optJSONObject("observation")?.optJSONObject("features"),r.txt("first_utc"))
        }}
        if(section=="ADN")item{PanelCard{SectionTitle("Dovezi algoritmice");val v=p?.optJSONArray("values");val t=p?.optJSONArray("thresholds");listOf("Isolation Forest","Local Outlier Factor","Multivariate DTW","Change Point").forEachIndexed{j,n->val x=v?.optDouble(j)?.takeIf{it.isFinite()};val y=t?.optDouble(j)?.takeIf{it.isFinite()&&it>0};val pass=j<3&&x!=null&&y!=null&&x>y;Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(n,fontSize=12.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f));Chip(if(x==null)"Fără date" else if(j==3)"Descriptiv" else if(pass)"Prag depășit" else "Sub prag",if(pass)Green else Soft)};Text(number(x,3)+" / "+number(y,3),fontSize=10.sp,color=Soft);if(x!=null&&y!=null)LinearProgressIndicator(progress={(x/y/2).toFloat().coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(4.dp),color=if(pass)Green else DnaBlue.copy(alpha=.65f),trackColor=Color(0xFF324358))}}}
        if(section=="ADN")item{PanelCard{SectionTitle("Meciuri istorice similare","Distanță");val n=p?.optJSONArray("neighbors")?.objs().orEmpty();if(n.isEmpty())Text("Fără comparații disponibile",color=Soft,fontSize=11.sp);n.forEach{q->Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(q.txt("fixture").ifBlank{"Meci #"+q.txt("event_id")}.replace("·"," — "),fontSize=12.sp,modifier=Modifier.weight(1f));Text(number(q.number("distance"),3),color=Soft,fontSize=11.sp)};HorizontalDivider(color=Color.White.copy(alpha=.06f))}}}
        if(section=="ADN")item{PanelCard{SectionTitle("Matrix Profile","45 / 90 min");val m=p?.optJSONObject("matrix_profile");if(m==null)Text("Nicio evaluare disponibilă",fontSize=12.sp,color=Soft)else{Text("Evaluare separată T−"+m.txt("evaluated_cut_min")+" min",fontSize=10.sp,color=Soft);m.optJSONArray("windows")?.objs().orEmpty().forEach{w->Column(Modifier.fillMaxWidth().clip(R).background(Color(0xFF101A27)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Text(w.txt("window_min")+" min · "+matrixLabel(w.txt("status")),fontWeight=FontWeight.SemiBold,fontSize=12.sp,color=DnaBlue);if(!w.isNull("distance"))Text("Distanță "+number(w.number("distance"),3)+" / "+number(w.number("threshold"),3)+" · "+w.txt("similar_matches")+" similare",fontSize=11.sp,color=Soft);w.optJSONArray("neighbors")?.objs().orEmpty().forEach{n->Text(n.txt("fixture").ifBlank{"Meci #"+n.txt("event_id")}+" · "+number(n.number("distance"),3),fontSize=11.sp,color=Soft)}}}}}}
    }
}
@Composable private fun DnaChart(seq:JSONArray?,chart:JSONObject?,features:JSONObject?=null,detected:String=""){
    val points=if(seq==null)emptyList()else (0 until seq.length()).mapNotNull{seq.optJSONArray(it)}.mapNotNull{a->(0..2).map{a.optDouble(it).toFloat()}.takeIf{it.all{v->v.isFinite()}}}
    if(points.size<2){Text("Traiectorie insuficientă pentru grafic",fontSize=10.sp,color=Soft);return}
    val captures=chart?.optJSONArray("points")?.objs().orEmpty()
    val times=captures.map{millis(it.txt("captured_utc"))}
    val verified=chart?.txt("status")=="VERIFIED_REPLAY"&&captures.size==points.size&&times.zipWithNext().all{it.second>it.first}&&times.firstOrNull()?.let{it>0}==true
    val xs=if(verified)times.map{(it-times.first()).toFloat()/(times.last()-times.first()).toFloat()}else points.indices.map{it.toFloat()/(points.size-1)}
    val peak=points.flatten().maxOf{kotlin.math.abs(it)}
    val max=kotlin.math.ceil(peak.coerceAtLeast(1f)/2f)*2f
    val colors=listOf(Red,Gold,Green)
    val marks=mutableListOf<Pair<Long,Color>>()
    if(verified){features?.optJSONArray("movement_order")?.objs().orEmpty().map{millis(it.txt("observed_utc"))}.filter{it>0}.minOrNull()?.let{marks.add(it to DnaBlue)};features?.optJSONObject("inversion")?.optJSONObject("first")?.txt("observed_utc")?.let{marks.add(millis(it) to Gold)};marks.add(millis(detected) to White)}
    val labels=(0..2).map{j->chart?.optJSONArray("labels")?.optString(j)?.ifBlank{null}?:listOf("Favorit inițial","X","Defavorizat")[j]}
    var selected by remember(seq.toString()){mutableIntStateOf(points.lastIndex)}
    val reveal=remember(seq.toString()){Animatable(0f)}
    LaunchedEffect(seq.toString()){reveal.animateTo(1f,tween(650))}
    val si=selected.coerceIn(0,points.lastIndex)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF101A27)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.height(152.dp).width(28.dp),verticalArrangement=Arrangement.SpaceBetween){Text("+"+number(max.toDouble(),0),fontSize=9.sp,color=Soft);Text("0",fontSize=9.sp,color=Soft);Text("−"+number(max.toDouble(),0),fontSize=9.sp,color=Soft)}
            Canvas(Modifier.weight(1f).height(152.dp).pointerInput(xs){detectTapGestures{p->val x=(p.x-8.dp.toPx())/(size.width-16.dp.toPx()).coerceAtLeast(1f);selected=xs.indices.minByOrNull{kotlin.math.abs(xs[it]-x)}?:points.lastIndex}}){
                val pad=8.dp.toPx();val width=(size.width-2*pad).coerceAtLeast(1f);val mid=size.height/2;val scale=(mid-pad)/max
                fun px(i:Int)=pad+xs[i]*width
                fun py(v:Float)=mid-v*scale
                for(j in 0..4){val y=py(max*(1-j/2f));drawLine(Soft.copy(alpha=if(j==2).35f else .10f),Offset(pad,y),Offset(size.width-pad,y),1.dp.toPx())}
                for(i in xs.indices){drawLine(Soft.copy(alpha=.07f),Offset(px(i),pad),Offset(px(i),size.height-pad))}
                if(verified)marks.filter{it.first in times.first()..times.last()}.forEach{(t,c)->val x=pad+width*(t-times.first()).toFloat()/(times.last()-times.first()).toFloat();drawLine(c.copy(alpha=.75f),Offset(x,pad),Offset(x,size.height-pad),1.dp.toPx());drawCircle(c,2.5.dp.toPx(),Offset(x,pad))}
                for(j in 0..2){
                    val area=Path().apply{moveTo(px(0),mid);points.forEachIndexed{i,p->lineTo(px(i),py(p[j]))};lineTo(px(points.lastIndex),mid);close()}
                    drawPath(area,brush=Brush.verticalGradient(listOf(colors[j].copy(alpha=.13f),colors[j].copy(alpha=.02f)),startY=0f,endY=size.height))
                    val line=Path().apply{moveTo(px(0),py(points[0][j]));for(i in 1 until points.size){val a=xs[i-1];val b=xs[i];if(reveal.value<=a)break;val f=((reveal.value-a)/(b-a).coerceAtLeast(.00001f)).coerceIn(0f,1f);lineTo(px(i-1)+(px(i)-px(i-1))*f,py(points[i-1][j]+(points[i][j]-points[i-1][j])*f));if(f<1f)break}}
                    drawPath(line,colors[j].copy(alpha=.13f),style=Stroke(width=7.dp.toPx(),cap=StrokeCap.Round))
                    drawPath(line,colors[j],style=Stroke(width=2.3.dp.toPx(),cap=StrokeCap.Round))
                    if(reveal.value>.99f){drawCircle(colors[j].copy(alpha=.20f),6.dp.toPx(),Offset(px(points.lastIndex),py(points.last()[j])));drawCircle(colors[j],3.dp.toPx(),Offset(px(points.lastIndex),py(points.last()[j])))}
                }
                drawLine(White.copy(alpha=.55f),Offset(px(si),pad),Offset(px(si),size.height-pad),1.dp.toPx())
                for(j in 0..2)drawCircle(colors[j],3.5.dp.toPx(),Offset(px(si),py(points[si][j])))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start=28.dp),horizontalArrangement=Arrangement.SpaceBetween){
            Text(if(verified)dateTime(captures.first().txt("captured_utc"))else "Prima captură",fontSize=9.sp,color=Soft)
            Text(if(verified)dateTime(captures.last().txt("captured_utc"))else "Detecție",fontSize=9.sp,color=Soft)
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){labels.forEachIndexed{j,n->Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(colors[j]));Spacer(Modifier.width(4.dp));Text(n,fontSize=9.sp,color=Soft,maxLines=2)}}}
        Text(if(verified)"Captură "+dateTime(captures[si].txt("captured_utc")) else "Captura "+(si+1)+"/"+points.size,fontSize=11.sp,color=DnaBlue,fontWeight=FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){points[si].forEachIndexed{j,v->Text(signed(v.toDouble(),2)+" pp",modifier=Modifier.weight(1f),fontSize=12.sp,color=colors[j],fontWeight=FontWeight.Bold)}}
        if(verified){val odds=captures[si].optJSONArray("odds");Text("1 / X / 2 · "+(0..2).joinToString("  ·  "){j->number(odds?.optDouble(j)?.takeIf{it.isFinite()},2)},fontSize=11.sp,color=Soft)}
        Text(if(verified)"Axă temporală verificată · apasă pe grafic"else "Ordinea capturilor · ore neconfirmate",fontSize=9.sp,color=Soft)
        if(verified&&marks.any{it.first in times.first()..times.last()})Text("Marcaje în interval: albastru · debut observat; auriu · inversare; alb · detecție",fontSize=10.sp,color=Soft)
    }
}

private val ClubColors=listOf(Color(0xFF73DABD),Color(0xFFE7BD77),Color(0xFF91B7FF))
private fun prettyDate(v:String)=if(v.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")))v.substring(8,10)+"."+v.substring(5,7) else dateTime(v)
private fun hourStamp(v:String)=if(millis(v)>0)DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.parse(v))+" h" else "—"
private fun priceDelta(a:Double?,b:Double?)=if(a!=null&&b!=null&&a.isFinite()&&b.isFinite()&&a>1&&b>1)100*(b/a-1)else null
private fun pct(v:Double?)=if(v==null)"—" else signed(v,2)+"%"
private fun pctColor(v:Double?)=when{v==null||kotlin.math.abs(v)<.00001->Soft;v<0->Green;else->Red}
private fun matchCount(n:Int)=if(n==1)"1 meci" else "$n meciuri"
private fun eventLink(r:JSONObject,view:String="live")="event:"+(if(r.optBoolean("external_radar"))r.txt("event_id") else r.txt("sb_event_id").ifBlank{r.txt("event_id")})+":"+view
@Composable private fun MiniTeam(name:String,side:String,tint:Color=Soft,compact:Boolean=false){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        val ini=name.split(Regex("\\s+")).take(2).joinToString(""){it.take(1)}.uppercase(Locale.ROOT)
        Box(Modifier.size(if(compact)23.dp else 28.dp).clip(RoundedCornerShape(8.dp)).background(tint.copy(alpha=.14f)),contentAlignment=Alignment.Center){Text(ini.ifBlank{"—"},fontSize=10.sp,color=tint,fontWeight=FontWeight.Bold)}
        Text(name.ifBlank{"—"},modifier=Modifier.weight(1f),fontSize=if(compact)14.sp else 16.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
        Text(side,fontSize=10.sp,color=Soft)
    }
}
@Composable private fun SmallAction(label:String,modifier:Modifier=Modifier,action:()->Unit){
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF26394A)).sportsTap(onClick=action).heightIn(min=37.dp).padding(horizontal=5.dp,vertical=9.dp),contentAlignment=Alignment.Center){Text(label,fontSize=11.sp,fontWeight=FontWeight.SemiBold,color=DnaBlue,maxLines=1)}
}
@Composable private fun OddsStrip(origin:List<Double?>,current:List<Double?>,compact:Boolean=false){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        listOf("A","X","B").forEachIndexed{j,n->
            val d=priceDelta(origin.getOrNull(j),current.getOrNull(j))
            Column(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(Color(0xFF0F1B28)).padding(if(compact)6.dp else 8.dp),verticalArrangement=Arrangement.spacedBy(if(compact)2.dp else 3.dp)){
                Text(n,fontSize=10.sp,color=ClubColors[j],fontWeight=FontWeight.Bold)
                Text(number(current.getOrNull(j),2),fontSize=if(compact)18.sp else 20.sp,fontWeight=FontWeight.Bold)
                Text("Inițial "+number(origin.getOrNull(j),2),fontSize=9.sp,color=Soft,maxLines=1)
                Text(pct(d),fontSize=12.sp,color=pctColor(d),fontWeight=FontWeight.SemiBold)
            }
        }
    }
}

@Composable private fun ThresholdLine(label:String,value:String,fraction:Double,tint:Color){
    val animated by animateFloatAsState(fraction.coerceIn(0.0,1.0).toFloat(),label=label)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(label,modifier=Modifier.weight(1f),fontSize=11.sp,color=Soft)
        Text(value,fontSize=11.sp,fontWeight=FontWeight.SemiBold,color=White)
    }
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF344859))){
        Box(Modifier.fillMaxWidth(animated.coerceIn(0f,1f)).fillMaxHeight().background(tint))
    }
}
@Composable private fun ExtremeThresholdStrip(origin:List<Double?>,current:List<Double?>,confirmed:Boolean,kickoff:String,accent:Color=Gold){
    val a=origin.getOrNull(0);val b=origin.getOrNull(2);val ca=current.getOrNull(0);val cb=current.getOrNull(2)
    val valid=origin.size==3&&current.size==3&&(origin+current).all{it!=null&&it.isFinite()&&it>1.0}&&a!=b
    val isPrematch=millis(kickoff)>System.currentTimeMillis()
    if(!valid||!confirmed||!isPrematch){
        Text("Praguri · date neconfirmate",fontSize=11.sp,color=Soft)
        return
    }
    val awayWasUnderdog=b!!>a!!
    val under0=if(awayWasUnderdog)b else a
    val other0=if(awayWasUnderdog)a else b
    val under=if(awayWasUnderdog)cb!! else ca!!
    val other=if(awayWasUnderdog)ca!! else cb!!
    val drop=100.0*(1.0-under/under0)
    val rise=100.0*(other/other0-1.0)
    val reversed=under<other
    val progress=(kotlin.math.min(drop/50.0,rise/100.0)*100.0).coerceIn(0.0,100.0)
    val complete=drop>=50.0&&rise>=100.0&&reversed
    Column(Modifier.fillMaxWidth().clip(R).background(Color.White.copy(alpha=.045f)).padding(9.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("Praguri detector",fontWeight=FontWeight.SemiBold,fontSize=12.sp,modifier=Modifier.weight(1f))
            Text(if(complete)"ATINSE" else if(reversed)"INVERSARE" else "NEATINS",fontWeight=FontWeight.Bold,fontSize=10.sp,color=if(complete)Green else Gold)
        }
        ThresholdLine((if(awayWasUnderdog)"B" else "A")+" · scădere",pct(-drop)+" / −50%",drop/50.0,if(drop>=50)Green else accent)
        ThresholdLine((if(awayWasUnderdog)"A" else "B")+" · creștere",pct(rise)+" / +100%",rise/100.0,if(rise>=100)Green else accent)
        Text((if(complete)"Inversare · validare server" else if(reversed)"Inversare · praguri incomplete" else "Favorit neschimbat")+" · prag "+number(progress,1)+"%",fontSize=10.sp,color=if(reversed)Green else Soft)
        Text("Progresul nu reprezintă probabilitate de câștig.",fontSize=9.sp,color=Soft)
    }
}


private fun providerColor(name:String)=when(name){"Superbet"->Color(0xFFFF3449);"Nesine"->Color(0xFFFFD000);"ElitBet"->Color(0xFFA0C040);"Betano"->Color(0xFFFF6B00);else->Color(0xFF426BA7)}
private fun providerBackground(name:String)=when(name){"Superbet"->Color(0xFF6D1827);"Nesine"->Color(0xFF494018);"ElitBet"->Color(0xFF30411D);"Betano"->Color(0xFF87400E);else->Color(0xFF142D55)}

private val providerIcons=mapOf<String,String>(
    "Nesine" to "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",
    "ElitBet" to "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",
    "Superbet" to "iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAMAAABEpIrGAAAABGdBTUEAALGPC/xhBQAAACBjSFJNAAB6JgAAgIQAAPoAAACA6AAAdTAAAOpgAAA6mAAAF3CculE8AAACIlBMVEX/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/AAD/BQX/CQn/CAj/BAT/AQH/ISH/YGD/lJT/srL/vr7/vb3/rq7/jo7/WFj/Gxv/Dg7/dXX/3Nz//f3/////+/v/1NT/Zmb/Cwv/lZX/9/f/fn7/YWH/+fn/7+//Rkb/vLz/8/P/sLD/iYn/09P//v7/np7/AgL/4uL/iIj/JCT/yMj/z8//EhL/KCj/6en/b2//VFT/ra3/rKz/ExP/2tr/39//e3v/Q0P/Jyf/Bgb/AwP/o6P/5+f/0dH/s7P/T0//Fhb/ODj/zs7/Bwf/RET//Pz/9vb/c3P/Fxf/YmL/8fH/4eH/KSn/V1f/enr/paX/5OT/XV3/SEj/nJz/hob/EBD/RUX/7Oz/dnb/cHD/Nzf/4OD/UVH/+vr/w8P/MDD/LCz/QkL/oqL/SUn/Hh7/1tb/7u7/6+v/x8f/FBT/aWn/UFD/cnL/2dn+dnb/NTX/ior/ycn/9PT/+Pj/5ub/wsL/IiL/Njb+eHj9/v795+f+j4//MzP/DAz/IyP+kJD/Kyv939/9///97e3+ubn+fX3+Tk7+RET9+/v98fH96ur+paX98PD/PT3+k5P91tb99/f/GRn+Rkb+m5v+s7P+vr64J54HAAAAH3RSTlMAMaHo/emkNUnZ3E4y2DegqOft7qzb3zvd4FMBqe86qQup+wAAAAFiS0dEMzfVfF4AAAAHdElNRQflAxgLIxmOxxVxAAAB7ElEQVQ4y2NgYGBkYmaRxwJYWNnYGYCAg1MeJ+DiZmDg4UUWUVBUUkZRwcfAD+eoqKqpa2hqaevo6iFUCDAIwpj6BoZGxmBgYmqmBBMVYoC5z9zCxBgOLK3gFjHAGNY2xkjA1g5dgbk9SNzB0Und2QXEcnVDU6DqDhL2UJCX9/QCsbx90BT4+oGE/UHMAMfAoCD1YDQFeiEgBaFh4RHBkSryKlFu6G5Qjoa6PyY2zik+AREQcF8khiL8YJNknYyhQD7FKxWhJC1dBUOBfEZmUEgWTFF2DqYCYFTpJebm5ReAFLgUoikoci0udi0pBcVZWTlIRQWagkqQYHkVOMyqQexKNAU1tSDRutz6hsYmkDssm9EUtLSC3Vbb1p4GZnR0ojuyKw05Nsu7McIhuScGId+bix7UGX39UfUTJsZMmmwzacrUsGlu0/syUBTMmDlr9pzkufMSU1ISVRUj58yfNXMGsoIFCxctWrR4ydJlcyIi5ixbumQxkLtwAZKC5bMWgcGKlatWrVwBYc9aDlEATrRRVavXLEIBa1ZXRUEUMEM9sXbd+g0w2Q3r162FxrcwAxvMP24bN/Vt3rJ165bNfZs2wn0pwsAuihSdKgqKigoqSAJi4gwM3BLyOIGkFDB3S/PJCGOXlhWRk2YAAC5i4YVlhyOYAAAAJXRFWHRkYXRlOmNyZWF0ZQAyMDIxLTAzLTI0VDExOjM1OjI1KzAxOjAwLxyC0gAAACV0RVh0ZGF0ZTptb2RpZnkAMjAyMS0wMy0yNFQxMTozNToyNSswMTowMF5BOm4AAABXelRYdFJhdyBwcm9maWxlIHR5cGUgaXB0YwAAeJzj8gwIcVYoKMpPy8xJ5VIAAyMLLmMLEyMTS5MUAxMgRIA0w2QDI7NUIMvY1MjEzMQcxAfLgEigSi4A6hcRdPJCNZUAAAAASUVORK5CYII=",
    "Betano" to "iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAADMUlEQVRYw+3XS4gcVRQG4K+cmkzeyUSdaEI0xkSjKIKguBhEXbkXRUHBjaABEUQQXfgEcSUuXIga0IUPslNRjKKCDiJESfAVCYFEcdS8fIxJxiQzXW5OadFzb3VJstMDRTd1q/r/zz3/+c9t/utR5BaqcUXbeseo/gaa+Of7QAIBvhDX4fSTAD+GafyGH/ED/mySaSNwCV7GBSe5Az0cxXf4GC9gZzGhB2XLy2uxGiOnoNQLcQYuw/nYVI2bLCZUp7VoYy2WnmLNlbgaVzVvpGIEGzCUWT8WV6qE8zHcQmKkmViOwCJszADM4hW8kVgfw70DdLMPu7IEQoCjOCfzA4ewBVtrNcc7w7gTq1rAjwfxHfWNnAbODRKp2I0vEvcvxh1Y3AL+Jp7GkZp8mRHghowAZ6OVDvVlvyTAL8qA/4JX8RT2NH2gzCh1Xab9fscnkU2T8DW4ISHaI/gcm/E6pvodMUVgaexASoDfYnufXlbhrhAgzETG2wP0LUyil7LjFIEVWJ/Z/m3Y3/D4YdyMK/FTENyG9+P7aCQ0FVezbIoJVZnogJWNbJrxBz6I7S+qcaL2x3E/vsFeHMAC3BI7Mw9fY3M17sO6fDkRFtHDixIE9uDnKM/ysNYv8Wxse70rK3F3tOSKuLcRl+MevN2ckv0EhnBhRoBjeBJnxoTcgU040SC/Hg/gpvD/ZmLrcDs+it1MElgQD6YseHVccBAv4vvIpsQVeATXtlhx7S9ZAmPxUFv0wlDeDfD5uB4Px7QrOoznuV0QAjwbawYQ2I3nwhOW4DbcF9NzUEzGe8k2LML/l7X8wDReih4/qyG20Q7gh/FOHE6SBMoQYNsh5VO8Ftk+iBtDNzqU7b0o3WyOwLxolxyBg3g+hPhQ2G/ZAbyeH4+FWc11wqj/8pYRPBPsh/AMLu14Yj4cVvwEvhpkxWuirjnxTOPxjmI7ip2hly3YnzuWlw0BnhfulopluLXljFgfweshtDUEtxczOfAmgWb9ZxLPLW6UoorP6QDcF0CfxbUrTk29NuB+AlVMsUcHPH8iXGwqwA/EfPg11ma7gM75ZxQiHOogrKpuo38L9H/k4i/Zk+ROW9ybQwAAAABJRU5ErkJggg==",
    "OddsPlot" to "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"
)
@Composable private fun ProviderIcon(name:String,modifier:Modifier=Modifier){
    val key=if(name.startsWith("OddsPlot"))"OddsPlot" else name
    val bitmap=remember(key){runCatching{val bytes=Base64.decode(providerIcons[key].orEmpty(),Base64.DEFAULT);BitmapFactory.decodeByteArray(bytes,0,bytes.size)?.asImageBitmap()}.getOrNull()}
    if(bitmap!=null)Image(bitmap,key,modifier.size(21.dp).clip(RoundedCornerShape(5.dp)))
    else Box(modifier.size(21.dp).clip(RoundedCornerShape(5.dp)).background(providerBackground(key)),contentAlignment=Alignment.Center){Text(key.take(1),fontSize=12.sp,color=White,fontWeight=FontWeight.Bold)}
}

@Composable private fun ProviderTabs(selected:String,change:(String)->Unit){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        listOf("Superbet","Nesine","ElitBet").forEach{v->
            val chosen=v==selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if(chosen)providerBackground(v) else Color(0xFF172331)).border(1.dp,providerColor(v).copy(alpha=if(chosen).9f else .3f),RoundedCornerShape(12.dp)).sportsTap{change(v)}.padding(vertical=13.dp,horizontal=3.dp),contentAlignment=Alignment.Center){
                Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)){ProviderIcon(v);Text(v,fontSize=11.sp,fontWeight=if(chosen)FontWeight.Bold else FontWeight.Medium,color=if(chosen)Color.White else providerColor(v),maxLines=1)}
            }
        }
    }
}
@Composable private fun ProviderPeek(data:JSONObject?,onSb:(String)->Unit,onBetano:(String)->Unit){
    val pairs=data?.optJSONArray("pairs")?.objs().orEmpty()
    var sectionOpen by remember { mutableStateOf(false) }
    PanelCard(Modifier.border(1.dp,Color(0xFFFF6B00).copy(alpha=.35f),CardShape)){
        Row(Modifier.fillMaxWidth().sportsTap{sectionOpen=!sectionOpen}.heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            ProviderIcon("Superbet");ProviderIcon("Betano")
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                Text("SNEAK PEEK",fontSize=13.sp,fontWeight=FontWeight.Bold,color=White)
                Text(if(data==null)"Sincronizare" else pairs.size.toString()+" asocieri · "+pairs.count{it.optBoolean("common_top3")||(it.optInt("sb_rank")>0&&it.optInt("betano_rank")>0)}+" comune Top 3",fontSize=10.sp,color=Soft)
            }
            Text(if(sectionOpen)"⌃" else "⌄",color=Soft,fontSize=20.sp)
        }
        AnimatedVisibility(visible=sectionOpen){
          Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        if(pairs.isEmpty()){
            val state=data?.txt("compare_state").orEmpty()
            Text(when(state){
                "BETANO_OFFLINE"->"Betano · colectare oprită"
                "NO_BETANO_ROWS"->"Nicio ofertă Betano recent verificată"
                "NO_COMMON_TOP3"->"Nicio asociere eligibilă momentan"
                else->"Comparație încă neconfirmată"
            },fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=Soft)
            if(data!=null)Text("Superbet: "+data.optInt("sb_top_count")+" · Betano: "+data.optInt("betano_top_count")+" · Asocieri: 0",fontSize=11.sp,color=Soft)
            Text("Ultima colectare Betano: "+dateTime(data?.txt("last_received").orEmpty()),fontSize=10.sp,color=Soft)
            if(data?.txt("source")=="TIPBOT")Text("Betano CZ · feed observațional",fontSize=10.sp,color=Soft)
        }
        if(pairs.isNotEmpty()){Text("Asocieri: "+pairs.size+" · Ambele Top 3: "+pairs.count{it.optBoolean("common_top3")||(it.optInt("sb_rank")>0&&it.optInt("betano_rank")>0)},fontSize=11.sp,color=Soft);Text("Valori observate · disponibilitatea nu este garantată",fontSize=10.sp,color=Soft)}
        pairs.forEach{r-> key(r.txt("sb_event_id"),r.txt("betano_event_id")){
            var peekExpanded by remember(identity(r),r.txt("sb_event_id"),r.txt("betano_event_id")){mutableStateOf(false)}
            Row(Modifier.fillMaxWidth().sportsTap{peekExpanded=!peekExpanded}.padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text(r.txt("fixture"),fontSize=15.sp,fontWeight=FontWeight.Bold);Text(when(r.txt("match_scope")){"BOTH_TOP3"->"AMBELE TOP 3";"BETANO_TOP3"->"TOP "+r.optInt("betano_rank")+" Betano · catalog Superbet";"SUPERBET_TOP3"->"TOP "+r.optInt("sb_rank")+" Superbet · catalog Betano";else->"Asociere confirmată"},fontSize=10.sp,color=if(r.optBoolean("common_top3"))Green else Soft);Text(dateTime(r.txt("kickoff_utc"))+" · "+if(data?.txt("source")=="TIPBOT")"Betano CZ · valori observate" else if(r.optBoolean("both_fresh"))"Ambele surse recente" else "Capturi cu prospețime diferită",fontSize=10.sp,color=Soft)}
                Text(if(peekExpanded)"▲" else "▼",color=Soft,fontSize=13.sp)
            }
            if(peekExpanded)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                listOf("Superbet" to "sb","Betano" to "betano").forEach{(label,key)->
                    val q=r.optJSONObject(key)
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(providerBackground(label).copy(alpha=.65f)).sportsTap{if(key=="sb")onSb(r.txt("sb_event_id"))else onBetano(r.txt("betano_event_id"))}.padding(9.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){ProviderIcon(label);Text(label+ r.optInt(if(key=="sb")"sb_rank" else "betano_rank").let{if(it>0)" #"+it else " · Catalog"},color=providerColor(label),fontSize=12.sp,fontWeight=FontWeight.Bold)}
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                            listOf("1" to "o1","X" to "ox","2" to "o2").forEach{(side,k)->
                                val value=q.number(k)
                                val other=r.optJSONObject(if(key=="sb")"betano" else "sb").number(k)
                                val higher=value!=null&&other!=null&&value>other
                                Column{Text(side,color=Soft,fontSize=9.sp);Text(number(value,2),fontSize=13.sp,fontWeight=FontWeight.Bold,color=if(higher)Green else White)}
                            }
                        }
                        Text(if(key=="betano"&&data?.txt("source")=="TIPBOT")"CZ · observat" else if(q?.optBoolean("fresh")==true)"Recent" else "Istoric / neconfirmat",color=if(q?.optBoolean("fresh")==true)Green else Gold,fontSize=9.sp)
                        Text(dateTime(q?.txt("captured_utc").orEmpty()),color=Soft,fontSize=9.sp)
                    }
                }
            }
        }}
          }
        }
    }
}

@Composable private fun UnifiedTopMatch(provider:String,rank:Int,home:String,away:String,league:String,kickoff:String,origin:List<Double?>,current:List<Double?>,progress:Double?,progressLabel:String,received:String,changed:String,status:String,detail:()->Unit,extra:@Composable ColumnScope.()->Unit={}){
    val accent=providerColor(provider)
    var technical by remember(provider,home,away,kickoff){mutableStateOf(false)}
    Column(Modifier.fillMaxWidth().clip(CardShape).background(SportsVisual.card()).border(1.dp,accent.copy(alpha=.28f),CardShape).padding(13.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            ProviderIcon(provider)
            Text("#"+rank+" · "+provider,fontSize=11.sp,fontWeight=FontWeight.Bold,color=accent,modifier=Modifier.weight(1f))
            Text(kickoff,fontSize=10.sp,color=Soft)
        }
        Column(Modifier.fillMaxWidth().sportsTap{detail()},verticalArrangement=Arrangement.spacedBy(4.dp)){
            if(league.isNotBlank())Text(league,fontSize=10.sp,color=Soft,maxLines=2,overflow=TextOverflow.Ellipsis)
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Text(home,fontSize=21.sp,fontWeight=FontWeight.Bold,color=White)
                    Text(away,fontSize=21.sp,fontWeight=FontWeight.Bold,color=White)
                }
                Text("›",fontSize=24.sp,color=accent)
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            listOf("1","X","2").forEachIndexed{i,label->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(accent.copy(alpha=.09f)).padding(8.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                    Text(label,fontSize=10.sp,fontWeight=FontWeight.SemiBold,color=Soft)
                    Text(number(current.getOrNull(i),2),fontSize=20.sp,fontWeight=FontWeight.Bold,color=accent)
                    Text("Prima "+number(origin.getOrNull(i),2),fontSize=10.sp,color=Soft,maxLines=1)
                    Text(pct(priceDelta(origin.getOrNull(i),current.getOrNull(i))),fontSize=11.sp,color=pctColor(priceDelta(origin.getOrNull(i),current.getOrNull(i))))
                }
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically){Text(progressLabel,fontSize=12.sp,color=Soft,modifier=Modifier.weight(1f));Text(progress?.let{number(it,1)+"%"}?:"—",fontSize=22.sp,fontWeight=FontWeight.Bold,color=accent)}
        if(progress!=null)LinearProgressIndicator(progress={(progress/100).coerceIn(0.0,1.0).toFloat()},modifier=Modifier.fillMaxWidth().height(4.dp),color=accent,trackColor=accent.copy(alpha=.16f))
        Text(if(status.contains("provizoriu"))"Cote observate · confirmare în așteptare" else if(status.contains("neconfirmată"))"Inversarea favoritului nu este confirmată" else status,fontSize=12.sp,color=Soft)
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).sportsTap{technical=!technical},verticalAlignment=Alignment.CenterVertically){
            Text("Detalii actualizare",fontSize=12.sp,color=Soft,modifier=Modifier.weight(1f));Text(if(technical)"⌃" else "⌄",color=Soft)
        }
        AnimatedVisibility(technical){Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(status,fontSize=11.sp,color=Soft)
            Text("Ultima verificare: "+received,fontSize=11.sp,color=Soft)
            Text("Ultima schimbare: "+changed,fontSize=11.sp,color=Soft)
            Text("Progresul măsoară pragurile, nu șansa de câștig.",fontSize=11.sp,color=Soft)
        }}
        SmallAction("Deschide fișa meciului",Modifier.fillMaxWidth(),detail)
        extra()
    }
}
@Composable private fun RankCard(r:JSONObject,index:Int,navigate:(String)->Unit,operator:String="Superbet"){
    var expanded by remember(identity(r),operator){mutableStateOf(false)}
    val origin=listOf("o1","ox","o2").map{r.number(it)}
    val current=listOf("current1","currentx","current2").map{r.number(it)}
    val peak=listOf("p1","px","p2").map{r.number(it)}
    val names=teams(r.txt("fixture"))

    val tint=providerColor(operator)
    if(operator=="Superbet"&&r.txt("ranking_metric")=="CURRENT_EXTREME_PROGRESS"){
        val progress=r.number("threshold_progress")?:r.number("progress")
        UnifiedTopMatch(operator,index+1,names[0],names[1],r.txt("competition"),dateTime(r.txt("kickoff_utc")),origin,current,progress,"Progres către Cutremur",dateTime(r.txt("observed_utc")),dateTime(r.txt("current_utc")),if(r.optBoolean("reversed")||r.optInt("reversed")==1)"Inversare confirmată matematic" else "Inversare neconfirmată",{navigate(eventLink(r))}){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){SmallAction("Grafic",Modifier.weight(1f)){navigate(eventLink(r,"chart"))}}
            Row(Modifier.fillMaxWidth().sportsTap{expanded=!expanded}.heightIn(min=36.dp),verticalAlignment=Alignment.CenterVertically){Text("Praguri și detalii",modifier=Modifier.weight(1f),fontSize=12.sp,color=Soft);Text(if(expanded)"⌃" else "⌄",color=tint)}
            AnimatedVisibility(expanded){Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                ExtremeThresholdStrip(origin,current,millis(r.txt("observed_utc"))>0&&System.currentTimeMillis()-millis(r.txt("observed_utc")) in -10000L..180000L,r.txt("kickoff_utc"),tint)
                SmallAction("Replay",Modifier.fillMaxWidth()){navigate(eventLink(r,"replay"))}
            }}
        }
        return
    }
    Column(Modifier.fillMaxWidth().clip(CardShape).background(SportsVisual.card()).border(1.dp,tint.copy(alpha=.45f),CardShape).sportsTap{navigate(eventLink(r))}.padding(10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){ProviderIcon(operator);Spacer(Modifier.width(6.dp));Chip("#"+(index+1)+" · "+operator,tint);Spacer(Modifier.weight(1f));Text("Start "+dateTime(r.txt("kickoff_utc")),fontSize=11.sp,color=Soft)}
        MiniTeam(names[0],"A",ClubColors[0],compact=true);MiniTeam(names[1],"B",ClubColors[2],compact=true)
        val metric=r.txt("ranking_metric")
        if(metric=="INVERSION_AMPLITUDE"||metric=="PEAK_EXTREME_PROGRESS"||metric=="CURRENT_EXTREME_PROGRESS"){val inv=metric=="INVERSION_AMPLITUDE";val threshold=metric=="CURRENT_EXTREME_PROGRESS";val title=if(inv)"Amplitudine la vârf" else if(threshold&&r.optBoolean("archive_only"))"Progres la ultima captură" else if(threshold)"Progres către Cutremur" else "Progres maxim în interval";val value=if(threshold)r.number("threshold_progress")?:r.number("progress") else r.number(if(inv)"inversion_amplitude_pp" else "progress");Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(title,fontSize=12.sp,color=Soft,modifier=Modifier.weight(1f));Text(number(value,2)+(if(inv)" pp" else "%"),fontSize=24.sp,fontWeight=FontWeight.Bold,color=tint)};if(threshold)Text(if(r.optBoolean("reversed")||r.optInt("reversed")==1)"Inversare confirmată matematic" else "Inversare neconfirmată",fontSize=10.sp,color=Soft)}
        if(operator=="Betano"){
            val snapshot=r.txt("current_utc")
            if(r.txt("source")=="TIPBOT")Text("Betano CZ · TipBot · observațional",fontSize=10.sp,color=Soft)
            ExtremeThresholdStrip(origin,current,snapshot.isNotBlank(),r.txt("kickoff_utc"),tint)
        }else ExtremeThresholdStrip(origin,current,millis(r.txt("observed_utc"))>0&&System.currentTimeMillis()-millis(r.txt("observed_utc")) in -10000L..180000L,r.txt("kickoff_utc"),tint)
        SectionTitle("Cote observate")
        OddsStrip(origin,current,compact=true)
        val seen=if(operator=="Betano")r.txt("last_received").ifBlank{r.txt("observed_utc")} else r.txt("observed_utc")
        Text("Recepție / verificare: "+dateTime(seen),fontSize=10.sp,color=Soft)
        Text("Timestamp cote: "+dateTime(r.txt("current_utc")),fontSize=10.sp,color=Soft)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){SmallAction("Fișa meciului",Modifier.weight(1.4f)){navigate(eventLink(r))};SmallAction("Grafic",Modifier.weight(1f)){navigate(eventLink(r,"chart"))}}
        HorizontalDivider(color=Color.White.copy(alpha=.08f))
        Row(Modifier.fillMaxWidth().sportsTap{expanded=!expanded}.heightIn(min=36.dp),verticalAlignment=Alignment.CenterVertically){Text("Detalii mișcare",modifier=Modifier.weight(1f),fontSize=12.sp,color=Soft);Text(if(expanded)"⌃" else "⌄",color=DnaBlue)}
        AnimatedVisibility(visible=expanded){Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
            Text("Amploare = schimbarea diferenței dintre probabilitățile implicite ale echipelor. Nu este pragul Extrem.",fontSize=11.sp,color=Soft)
            Text("Vârf "+hourStamp(r.txt("ts"))+" · cote "+peak.joinToString(" / "){number(it,2)},fontSize=12.sp,color=Soft)
            Text("Scădere la vârf "+pct(r.number("drop_pct")?.let{-it})+" · Creștere "+pct(r.number("rise_pct")),fontSize=11.sp,color=Soft)

            SmallAction("Replay",Modifier.fillMaxWidth()){navigate(eventLink(r,"replay"))}
        }}
    }
}

// Best effort instrumentation only: report recording of draw commands, not physical pixels.
// Uses monotonic client time; the server verifies the quote's exact archived identity.
@Composable private fun displayProbeModifier(source:String,event:String,ko:Long,quoteMs:Long,odds:List<Double?>,receipt:Long,network:Long,token:String,visible:Boolean):Modifier{
    val scope=rememberCoroutineScope()
    val key=source+"|"+event+"|"+ko+"|"+quoteMs
    val sent=remember(key){java.util.concurrent.atomic.AtomicBoolean(false)}
    val prices=odds.mapNotNull{it}
    val eligible=visible&&token.isNotBlank()&&event.matches(Regex("[0-9]{1,16}"))&&ko>quoteMs&&quoteMs>0&&receipt>0&&network in 0L..30000L&&prices.size==3&&prices.all{it.isFinite()&&it>1&&it<=1000}
    if(!eligible)return Modifier
    return Modifier.drawWithContent{
        drawContent()
        val delayMs=android.os.SystemClock.elapsedRealtime()-receipt
        if(delayMs in 0L..300000L&&sent.compareAndSet(false,true)){
            scope.launch(Dispatchers.IO){
                try{
                    val body=JSONObject().put("kind","display_probe").put("source",source).put("event_id",event).put("kickoff_ms",ko).put("quote_ms",quoteMs).put("odds",JSONArray(prices)).put("network_ms",network).put("receive_to_draw_ms",delayMs).put("app_version",BuildConfig.VERSION_NAME)
                    MainActivity.readHttp(DIRECT_BASE+"/v1/direct/receipt",token,body.toString())
                }catch(e:CancellationException){throw e}catch(_:Exception){}
            }
        }
    }
}

@Composable private fun RankPager(rows:List<JSONObject>,navigate:(String)->Unit,operator:String="Superbet",token:String="",receipt:Long=0L,network:Long=-1L){
    val pager=rememberPagerState(pageCount={rows.size})
    val scope=rememberCoroutineScope()
    LaunchedEffect(rows.size){if(pager.currentPage>=rows.size)pager.scrollToPage((rows.size-1).coerceAtLeast(0))}
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth().padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
            Text("TOP "+rows.size+" · Glisează între meciuri",fontSize=11.sp,color=Soft,modifier=Modifier.weight(1f))
            Text((pager.currentPage+1).toString()+" / "+rows.size,fontSize=11.sp,color=DnaBlue,fontWeight=FontWeight.Bold)
        }
        HorizontalPager(state=pager,modifier=Modifier.fillMaxWidth(),pageSpacing=10.dp,contentPadding=PaddingValues(end=if(rows.size>1)12.dp else 0.dp),verticalAlignment=Alignment.Top,key={i->rows[i].txt("sb_event_id").ifBlank{i.toString()}}){i->
            val r=rows[i]
            val probe=displayProbeModifier("SUPERBET",r.txt("sb_event_id").ifBlank{r.txt("event_id")},millis(r.txt("kickoff_utc")),millis(r.txt("current_utc")),listOf("current1","currentx","current2").map{r.number(it)},receipt,network,token,operator=="Superbet"&&r.txt("ranking_metric")=="CURRENT_EXTREME_PROGRESS"&&pager.currentPage==i)
            Box(probe.fillMaxWidth()){RankCard(r,i,navigate,operator)}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){rows.indices.forEach{i->Box(Modifier.padding(2.dp).clip(RoundedCornerShape(12.dp)).sportsTap{scope.launch{pager.animateScrollToPage(i)}}.padding(9.dp)){Box(Modifier.size(if(i==pager.currentPage)20.dp else 7.dp,6.dp).clip(RoundedCornerShape(6.dp)).background(if(i==pager.currentPage)DnaBlue else Soft.copy(alpha=.35f)))}}}
    }
}
@Composable private fun QuoteSpark(rows:List<JSONObject>,modifier:Modifier=Modifier){
    val p=rows.filter{r->millis(r.txt("captured_utc"))>0&&listOf("p1","px","p2").all{k->(r.number(k)?:0.0)>1}}.sortedBy{millis(it.txt("captured_utc"))}
    if(p.size<2){Text(if(p.isEmpty())"Istoric indisponibil"else "O singură captură disponibilă",fontSize=10.sp,color=Soft);return}
    val keys=listOf("p1","px","p2");val all=p.flatMap{r->keys.map{r.number(it)!!.toFloat()}};val lo=all.minOrNull()!!;val hi=all.maxOrNull()!!;val span=(hi-lo).coerceAtLeast(.10f);val t0=millis(p.first().txt("captured_utc"));val duration=(millis(p.last().txt("captured_utc"))-t0).coerceAtLeast(1)
    Canvas(modifier.fillMaxWidth().height(78.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF0E1926))){
        val inset=7.dp.toPx()
        for(i in 0..3){val y=inset+(size.height-2*inset)*i/3f;drawLine(Soft.copy(alpha=.13f),Offset(inset,y),Offset(size.width-inset,y))}
        keys.forEachIndexed{j,k->val line=Path().apply{p.forEachIndexed{i,r->val x=inset+(size.width-2*inset)*(millis(r.txt("captured_utc"))-t0).toFloat()/duration.toFloat();val y=size.height-inset-(size.height-2*inset)*(r.number(k)!!.toFloat()-lo)/span;if(i==0)moveTo(x,y)else lineTo(x,y)}};drawPath(line,ClubColors[j],style=Stroke(width=2.dp.toPx(),cap=StrokeCap.Round))}
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(dateTime(p.first().txt("captured_utc")),fontSize=9.sp,color=Soft);Text(dateTime(p.last().txt("captured_utc")),fontSize=9.sp,color=Soft)}
}
@Composable private fun CompactMatchPager(rows:List<JSONObject>,label:String,card:@Composable (JSONObject)->Unit){
    val pager=rememberPagerState(pageCount={rows.size})
    val scope=rememberCoroutineScope()
    LaunchedEffect(rows.size){if(rows.isNotEmpty()&&pager.currentPage>=rows.size)pager.scrollToPage(rows.lastIndex)}
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(label,fontSize=13.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f));Text((pager.currentPage+1).toString()+" / "+rows.size,fontSize=11.sp,color=Soft)}
        HorizontalPager(state=pager,modifier=Modifier.fillMaxWidth(),pageSpacing=8.dp,contentPadding=PaddingValues(end=if(rows.size>1)10.dp else 0.dp),verticalAlignment=Alignment.Top,key={i->identity(rows[i])}){i->card(rows[i])}
        if(rows.size>1)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){rows.indices.forEach{i->Box(Modifier.sportsTap{scope.launch{pager.animateScrollToPage(i)}}.padding(9.dp)){Box(Modifier.size(if(i==pager.currentPage)20.dp else 7.dp,5.dp).clip(RoundedCornerShape(6.dp)).background(if(i==pager.currentPage)DnaBlue else Soft.copy(alpha=.35f)))}}}
    }
}
@Composable private fun OriginalSportCard(r:JSONObject,navigate:(String)->Unit){
    var expanded by remember(identity(r)){mutableStateOf(false)}
    val names=teams(r.txt("fixture"));val finished=r.txt("status")=="VERIFICAT"
    val status=r.txt("event_status")
    val label=if(finished)"FINAL" else if(status in listOf("CANCELLED","CANCELED","POSTPONED","ABANDONED"))"REPROGRAMAT / ANULAT" else if(millis(r.txt("kickoff_utc"))>System.currentTimeMillis())"PROGRAMAT" else "REZULTAT NECONFIRMAT"
    val origin=listOf("opening_1","opening_x","opening_2").map{r.number(it)}
    val current=listOf("p1","px","p2").map{r.number(it)}
    PanelCard(Modifier.sportsTap{navigate(eventLink(r))}.animateContentSize()){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Chip("EXTREM · "+label,if(finished)Soft else Red);Spacer(Modifier.weight(1f));Text(dateTime(r.txt("kickoff_utc")),fontSize=10.sp,color=Soft)}
        val hit=millis(r.txt("detected_utc"));val ko=millis(r.txt("kickoff_utc"))
        if(hit>0&&ko-hit>36000000L)Chip("⛔ DETECTAT >10h · "+((ko-hit)/3600000L)+"h "+(((ko-hit)/60000L)%60)+"m",Red)
        MiniTeam(names[0],if(finished)number(r.number("home_score")) else "A",ClubColors[0]);MiniTeam(names[1],if(finished)number(r.number("away_score")) else "B",ClubColors[2])
        if(origin.all{it!=null}&&current.all{it!=null}){Text("Cote la detecție",fontSize=11.sp,color=Soft);OddsStrip(origin,current)}
        else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Scădere "+pct(r.number("drop")?.let{-it}),fontSize=14.sp,color=Green);Text("Creștere "+pct(r.number("rise")),fontSize=14.sp,color=Red)}
        Row(Modifier.fillMaxWidth().sportsTap{expanded=!expanded}.heightIn(min=40.dp),verticalAlignment=Alignment.CenterVertically){Text("Detalii detecție",Modifier.weight(1f),fontSize=12.sp,color=Soft);Text(if(expanded)"⌃" else "⌄",color=DnaBlue)}
        if(expanded){Text("Detectat "+dateTime(r.txt("detected_utc")),color=Soft,fontSize=11.sp);Text("Start programat "+dateTime(r.txt("kickoff_utc")),fontSize=11.sp,color=Soft);Text("Referință: "+origin.joinToString(" / "){number(it,2)},fontSize=11.sp,color=Soft)}
        SmallAction("Fișa meciului",Modifier.fillMaxWidth()){navigate(eventLink(r))}
    }
}

private fun newsOrigin(s:String)=when(s){
    "CHATGPT_ON_DEMAND"->"ChatGPT · la cerere"
    "CHATGPT_AUTO"->"ChatGPT · automat"
    "ORION_AUTO"->"ORION · automat"
    "RADAR_AUTO"->"Radar · automat"
    "MANUAL_USER"->"Utilizator · manual"
    "ALL"->"Toate sursele de descoperire"
    else->"Origine neînregistrată"
}

@Composable private fun NewsIntelligencePage(activity:MainActivity,token:String,back:()->Unit,navigate:(String)->Unit){
    val blue=Color(0xFF4DA3FF)
    val context=LocalContext.current
    var payload by remember{mutableStateOf<JSONObject?>(null)}
    var error by remember{mutableStateOf("")}
    var revision by remember{mutableIntStateOf(0)}
    var offset by remember{mutableIntStateOf(0)}
    var section by remember{mutableStateOf("golden")}
    var loading by remember{mutableStateOf(false)}
    var expandedId by remember{mutableStateOf("")}
    val listState=rememberLazyListState()
    LaunchedEffect(section,offset){listState.scrollToItem(0);expandedId=""}
    LaunchedEffect(token,section,offset,revision){
        payload=null;error=""
        if(token.isBlank()){error="Autorizare necesară";return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){
                loading=true
                try{payload=read("/api/mobile/news-intelligence-v2?section="+section+"&offset="+offset,token);error=""}
                catch(e:CancellationException){throw e}
                catch(_:Exception){error="Știrile nu au putut fi actualizate. Reîncearcă."}
                finally{loading=false}
                kotlinx.coroutines.delay(60000)
            }
        }
    }
    val rows=payload?.optJSONArray("items")?.objs().orEmpty()
    val total=payload?.optInt("total")?:0
    val counts=payload?.optJSONObject("counts")
    val options=listOf("golden" to "Golden","watch" to "Watch","archive" to "Arhivă")
    LazyColumn(state=listState,modifier=Modifier.fillMaxSize().background(Color(0xFF0B0F14)),contentPadding=PaddingValues(horizontal=14.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        item{SectionBar("NEWS",back,{revision++},blue)}
        item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text("News Intelligence",fontSize=26.sp,fontWeight=FontWeight.Bold,color=White);Text("Selecție editorială · următoarele 48h",fontSize=11.sp,color=Soft)}
                if(counts!=null)Text("Actualizat "+clock(payload?.txt("now").orEmpty()).take(5),fontSize=10.sp,color=Soft)
            }
        }
        item{
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF151D27)).padding(4.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                options.forEach{(key,label)->
                    val active=section==key
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if(active)Color(0xFF263B51)else Color.Transparent).sportsTap{section=key;offset=0}.padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Text(label,fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=if(active)blue else Soft)
                        Text(counts?.optInt(key)?.toString()?:"—",fontSize=10.sp,color=if(active)White else Soft)
                    }
                }
            }
        }
        if(loading)item{LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp),color=blue)}
        if(error.isNotBlank())item{Text(error,color=Gold,fontSize=12.sp)}
        item{Text(when(section){"golden"->"Informații noi, surse verificate, minimum 6 jucători afectați.";"watch"->"Piste și reconfirmări. Necesită verificare înainte de promovare.";else->"Toate înregistrările, inclusiv informații istorice și context."},fontSize=11.sp,color=Soft)}
        if(payload!=null&&rows.isEmpty())item{
            Column(Modifier.fillMaxWidth().clip(CardShape).background(Color(0xFF121821)).padding(20.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                Text(if(section=="golden")"Nicio știre eligibilă momentan" else "Nicio înregistrare",fontSize=17.sp,fontWeight=FontWeight.SemiBold)
                Text(if(section=="golden")"Nu promovăm informații fără dovezi suficiente. Pistele rămân în Watch." else "Nu există informații în această secțiune.",fontSize=12.sp,color=Soft)
                if(section=="golden")TextButton(onClick={section="watch";offset=0}){Text("Vezi Watch",color=blue)}
            }
        }
        items(rows,key={it.txt("id")}){n->
            val source=n.txt("source").ifBlank{"Sursă neprecizată"}
            val provenance=n.txt("discovered_by")
            val title=n.txt("headline").ifBlank{n.txt("title")}
            val summary=n.txt("summary").ifBlank{n.txt("title")}
            val open=expandedId==n.txt("id")
            val published=dateTime(n.txt("published_utc"))
            val quality=n.txt("quality")
            Column(Modifier.fillMaxWidth().clip(CardShape).background(Color(0xFF121821)).clickable{expandedId=if(open)"" else n.txt("id")}.animateContentSize().padding(13.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text(n.txt("club").ifBlank{source},Modifier.weight(1f),fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=blue,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text(dateTime(n.txt("kickoff_utc")),fontSize=11.sp,color=Soft)
                }
                Text(title,fontSize=17.sp,fontWeight=FontWeight.SemiBold,color=White,maxLines=if(open)8 else 2,overflow=TextOverflow.Ellipsis)
                Text(n.txt("fixture"),fontSize=12.sp,color=White,maxLines=1,overflow=TextOverflow.Ellipsis)
                if(summary!=title)Text(summary,fontSize=12.sp,color=Soft,maxLines=if(open)12 else 2,overflow=TextOverflow.Ellipsis)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text(source+" · "+published,Modifier.weight(1f),fontSize=10.sp,color=Soft,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text(when{section=="golden"->"Verificată";quality=="WATCH"->"În verificare";quality=="CONTEXT"->"Context";quality=="REJECTED"->"Respinsă";else->"Nerevizuită"},fontSize=10.sp,color=if(section=="golden")Green else Soft)
                    Text(if(open)"  ⌃" else "  ⌄",color=blue,fontSize=16.sp)
                }
                if(open){
                    HorizontalDivider(color=Color(0xFF263241))
                    if(n.txt("reason").isNotBlank())Text(n.txt("reason"),fontSize=12.sp,color=Soft)
                    if(n.txt("title")!=title&&n.txt("title")!=summary)Text(n.txt("title"),fontSize=12.sp,color=Soft)
                    Text("Publicată · "+published+"  |  Identificată · "+dateTime(n.txt("first_seen_utc")),fontSize=11.sp,color=Soft)
                    Text("Salvată · "+dateTime(n.txt("indexed_utc")),fontSize=11.sp,color=Soft)
                    Text(newsOrigin(provenance),fontSize=11.sp,color=blue)
                    val pub=millis(n.txt("published_utc"));val seen=millis(n.txt("first_seen_utc"))
                    if(pub>0&&seen>=pub){val minutes=(seen-pub)/60000;Text("Timp până la identificare: "+(minutes/60)+"h "+(minutes%60)+"m",fontSize=11.sp,color=Soft)}
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        val url=n.txt("url")
                        if(url.startsWith("https://")||url.startsWith("http://"))TextButton(onClick={runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}},modifier=Modifier.weight(1f)){Text("Sursa originală",fontSize=12.sp,color=blue)}
                        if(n.txt("event_id").matches(Regex("[0-9]{1,16}")))TextButton(onClick={navigate(eventLink(n,"news"))},modifier=Modifier.weight(1f)){Text("Fișa meciului",fontSize=12.sp,color=blue)}
                    }
                }
            }
        }
        if(payload!=null&&total>0)item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                TextButton(enabled=offset>0&&!loading,onClick={offset=(offset-50).coerceAtLeast(0)}){Text("‹ Înapoi",color=blue)}
                Text((offset+1).toString()+"–"+(offset+rows.size)+" / "+total,Modifier.weight(1f),fontSize=12.sp,color=Soft)
                TextButton(enabled=offset+50<total&&!loading,onClick={offset+=50}){Text("Înainte ›",color=blue)}
            }
        }
    }
}

/** Shared display-only simulation receipt. Never generates or changes a selection. */
@Composable private fun VirtualReceipt(r:JSONObject,live:JSONObject?,module:String,accent:Color,selection:String,odds:Double?,result:String,meta:String="",footer:String="",compact:Boolean=false,allowSuperbet:Boolean=true,onOpen:(()->Unit)?=null){
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    LaunchedEffect(Unit){while(true){now=System.currentTimeMillis();kotlinx.coroutines.delay(15000)}}
    val names=teams(r.txt("fixture"))
    val ko=millis(r.txt("kickoff_utc"))
    val fresh=freshLive(live)&&result !in listOf("WIN","LOSS","VOID")
    val final=result in listOf("WIN","LOSS","VOID")||r.txt("event_status")=="FINISHED"||r.txt("sport_state")=="FINAL"
    val canceled=result=="VOID"||r.txt("event_status") in listOf("CANCELLED","CANCELED","POSTPONED","ABANDONED")
    val scheduled=!final&&!canceled&&!fresh&&ko>now
    val score=when{
        fresh->live?.txt("home_score").orEmpty()+" : "+live?.txt("away_score").orEmpty()
        final&&!r.isNull("home90")&&!r.isNull("away90")->r.txt("home90")+" : "+r.txt("away90")
        final&&r.txt("status")=="VERIFICAT"&&!r.isNull("home_score")&&!r.isNull("away_score")->r.txt("home_score")+" : "+r.txt("away_score")
        scheduled->hourStamp(r.txt("kickoff_utc")).removeSuffix(" h")
        else->"—"
    }
    val status=when{
        canceled->"ANULAT / AMÂNAT"
        final->if(result in listOf("WIN","LOSS","VOID"))result else "FINAL · DECONTARE ÎN AȘTEPTARE"
        fresh->if(live?.txt("period")=="HT")"PAUZĂ" else live?.txt("minute").orEmpty().ifBlank{"—"}+"′ LIVE"
        scheduled->"PROGRAMAT"
        else->"SCOR NECONFIRMAT"
    }
    val shape=SportsVisual.shape
    var details by remember(identity(r),module){mutableStateOf(false)}
    val context=LocalContext.current
    val id=r.txt("sb_event_id").ifBlank{r.txt("event_id")}
    val url=if(allowSuperbet)SuperbetMatchLink.exact(id,r.txt("fixture"),r.txt("superbet_url")) else ""
    Column(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(listOf(accent.copy(alpha=.10f),SportsVisual.panel,SportsVisual.panelEnd))).border(1.dp,accent.copy(alpha=.30f),shape).then(if(!allowSuperbet&&onOpen!=null)Modifier.sportsTap{onOpen()} else Modifier).animateContentSize(),verticalArrangement=Arrangement.spacedBy(0.dp)){
        Row(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text("SIMULARE · "+module,fontSize=10.sp,fontWeight=FontWeight.Bold,color=accent,maxLines=2)
                if(meta.startsWith("ADN ")){Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){VoteMarks(r.optJSONObject("proof"),r.optInt("votes",-1));Text(meta,fontSize=10.sp,color=Soft,fontWeight=FontWeight.SemiBold)}}else if(meta.isNotBlank())Text(meta,fontSize=10.sp,color=Soft)
            }
            Chip(status,if(fresh||result=="WIN")Green else if(result=="LOSS")Red else if(final)Soft else Gold)
        }
        Canvas(Modifier.fillMaxWidth().height(9.dp)){
            val y=size.height/2
            drawLine(accent.copy(alpha=.32f),Offset(7.dp.toPx(),y),Offset(size.width-7.dp.toPx(),y),.8.dp.toPx(),pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),3.dp.toPx())))
            drawCircle(PageBg,4.5.dp.toPx(),Offset(0f,y));drawCircle(PageBg,4.5.dp.toPx(),Offset(size.width,y))
        }
        Column(Modifier.padding(horizontal=13.dp,vertical=if(compact)7.dp else 10.dp),verticalArrangement=Arrangement.spacedBy(if(compact)5.dp else 7.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    MiniTeam(names[0].ifBlank{"—"},"",ClubColors[0])
                    MiniTeam(names[1].ifBlank{"—"},"",ClubColors[2])
                }
                Column(Modifier.widthIn(min=76.dp).clip(RoundedCornerShape(12.dp)).background(Ink.copy(alpha=.45f)).padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    AnimatedContent(targetState=score,label="receipt score"){v->Text(v,fontSize=23.sp,fontWeight=FontWeight.Bold,color=White,maxLines=1)}
                    Text(if(fresh)status else if(scheduled)"START" else if(final)"FINAL" else "SCOR",fontSize=9.sp,color=Soft)
                }
            }
            if(fresh){
                val minute=live?.optInt("minute",-1)?:-1
                if(minute>=0||live?.txt("period")=="HT"){
                    val progress by animateFloatAsState(if(live?.txt("period")=="HT").5f else (minute/90f).coerceIn(0f,1f),label="receipt live progress")
                    LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth().height(4.dp),color=Green,trackColor=Color.White.copy(alpha=.10f))
                }
                Text("Cornere "+live?.txt("corners_home").orEmpty().ifBlank{"—"}+" : "+live?.txt("corners_away").orEmpty().ifBlank{"—"}+" · Actualizat "+clock(live?.txt("live_utc").orEmpty()),fontSize=10.sp,color=Soft)
            }else if(scheduled){
                val minutes=((ko-now+59999L)/60000L).coerceAtLeast(0)
                Text("Start în "+if(minutes>=60) (minutes/60).toString()+"h "+(minutes%60)+" min" else minutes.toString()+" min",fontSize=10.sp,color=Soft)
            }
            if(selection.isNotBlank()){
                val selected=when(selection){"1","A"->names[0];"2","B"->names[1];"X"->"Egal";else->"Neconfirmată"}
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){Text("Selecție virtuală",fontSize=10.sp,color=Soft);Text(selection+" · "+selected,fontSize=13.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)}
                    Text("@ "+number(odds,2),fontSize=22.sp,fontWeight=FontWeight.Bold,color=accent)
                }
            }
            HorizontalDivider(color=Soft.copy(alpha=.16f))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text(dateTime(r.txt("kickoff_utc")),fontSize=11.sp,color=Soft,modifier=Modifier.weight(1f))
                Text(number(r.number("stake_lei")?:r.number("virtual_stake_lei")?:50.0)+" lei virtuali",fontSize=11.sp,color=White)
            }
            if(result in listOf("WIN","LOSS","VOID"))r.number("virtual_net_lei")?.let{Text("Rezultat virtual "+signed(it,2)+" lei",fontSize=12.sp,color=if(it<0)Red else if(it>0)Green else Soft)}
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
                if(onOpen!=null&&id.isNotBlank())SmallAction("Fișa meciului",Modifier.weight(1f),onOpen)
                if(url.isNotBlank())OutlinedButton(onClick={SuperbetMatchLink.open(context,url)},modifier=Modifier.weight(1f).heightIn(min=44.dp),shape=RoundedCornerShape(10.dp),border=androidx.compose.foundation.BorderStroke(1.dp,accent.copy(alpha=.34f)),contentPadding=PaddingValues(horizontal=4.dp,vertical=3.dp)){Text("Superbet ↗",fontSize=12.sp,color=Soft)}
            }
            if(compact){
                Row(Modifier.fillMaxWidth().sportsTap{details=!details}.heightIn(min=32.dp),verticalAlignment=Alignment.CenterVertically){Text("Registru virtual · detalii",fontSize=10.sp,color=Soft,modifier=Modifier.weight(1f));Text(if(details)"⌃" else "⌄",color=accent)}
                AnimatedVisibility(details){Column(verticalArrangement=Arrangement.spacedBy(5.dp)){if(footer.isNotBlank())Text(footer,fontSize=11.sp,color=Soft);Text("Fără miză reală",fontSize=10.sp,color=Soft)}}
            }else{if(footer.isNotBlank())Text(footer,fontSize=11.sp,color=Soft);Text("REGISTRU VIRTUAL · FĂRĂ MIZĂ REALĂ",fontSize=9.sp,color=Soft,letterSpacing=.65.sp)}
        }
    }
}

@Composable private fun receiptLiveRows(activity:MainActivity,server:JSONArray=JSONArray()):List<JSONObject>{
    var rows by remember(activity){mutableStateOf(SmartRadar.rows(activity))}
    DisposableEffect(activity){
        val prefs=SmartRadar.p(activity)
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener{_,k->if(k=="liveRows")activity.runOnUiThread{rows=SmartRadar.rows(activity)}}
        prefs.registerOnSharedPreferenceChangeListener(listener)
        rows=SmartRadar.rows(activity)
        onDispose{prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    // mergeScores preserves the primary membership. Keep locally observed rows even when the page has no live array.
    return SmartRadar.mergeScores(server,rows).objs()+SmartRadar.mergeScores(rows,server).objs()
}
private fun receiptMatch(a:JSONObject,b:JSONObject):Boolean{
    val x=a.txt("sb_event_id").ifBlank{a.txt("event_id")};val y=b.txt("sb_event_id").ifBlank{b.txt("event_id")}
    val k=millis(a.txt("kickoff_utc"));return x.isNotBlank()&&x==y&&k>0&&k==millis(b.txt("kickoff_utc"))
}

/** Time/radius projection, not a geographical map or a probability. */
private data class RadarMarker(val row:JSONObject,val base:Offset,val top:Offset)
private fun radarMarkers(rows:List<JSONObject>,w:Float,h:Float,spatial:Boolean,zoom:Float,pan:Offset):List<RadarMarker>{
    val c=Offset(w*.52f,h*(if(spatial).58f else .50f))+pan
    val rx=w*.36f*zoom;val ry=(if(spatial)h*.26f else minOf(w*.36f,h*.35f))*zoom
    return rows.map{r->
        val t=Instant.ofEpochMilli(millis(r.txt("detected_utc"))).atZone(ZoneId.of("Europe/Bucharest"))
        val a=(t.hour+t.minute/60.0)*Math.PI/12-Math.PI/2
        val radius=(kotlin.math.abs(r.number("drop")!!)/100).coerceIn(0.0,1.0).toFloat()
        val base=Offset(c.x+rx*radius*kotlin.math.cos(a).toFloat(),c.y+ry*radius*kotlin.math.sin(a).toFloat())
        val up=if(spatial)(kotlin.math.ln1p(kotlin.math.abs(r.number("rise")!!)/100)/kotlin.math.ln(5.0)).coerceIn(0.0,1.0).toFloat()*h*.29f*zoom else 0f
        RadarMarker(r,base,Offset(base.x,base.y-up))
    }
}
@Composable private fun ExtremeRadarPlot(points:List<JSONObject>,tickets:List<JSONObject>,navigate:(String)->Unit,external:Boolean=false,provider:String="Superbet",openPoint:((JSONObject)->Unit)?=null,scanActive:Boolean=false){
    var spatial by remember{mutableStateOf(true)}
    var all by remember(external){mutableStateOf(external)}
    var zoom by remember{mutableFloatStateOf(1f)}
    var pan by remember{mutableStateOf(Offset.Zero)}
    var selected by remember{mutableStateOf("")}
    var expanded by remember{mutableStateOf(false)}
    var radarHelp by remember{mutableStateOf(false)}
    val rows=points.filter{(all||it.txt("status")!="VERIFICAT")&&millis(it.txt("detected_utc"))>0&&it.number("drop")!=null&&it.number("rise")!=null}
    val focus=rows.find{identity(it)==selected}?:rows.firstOrNull()
    val teal=if(external)DnaBlue else providerColor(provider)
    var sweep by remember{mutableFloatStateOf(0f)}
    val motion=SportsMotion.enabled(LocalContext.current)
    val radarContext=LocalContext.current
    val radarActivity=generateSequence(radarContext){(it as? android.content.ContextWrapper)?.baseContext?.takeIf{b->b!==it}}.filterIsInstance<androidx.lifecycle.LifecycleOwner>().firstOrNull()
    LaunchedEffect(motion,radarActivity,scanActive){if(scanActive&&motion&&radarActivity!=null){radarActivity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){var first=0L;while(true){withFrameNanos{t->if(first==0L)first=t;sweep=((t-first)%6000000000L)/6000000000f}}}}}
    fun color(r:JSONObject)=if(r.txt("status")=="VERIFICAT")Soft else if(tickets.any{if(external)it.txt("event_id")==r.txt("event_id")&&it.txt("kickoff_utc")==r.txt("kickoff_utc") else receiptMatch(r,it)})Gold else teal
    PanelCard{
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){Text(if(external)"Radar Extern 1X2" else "Radar 1X2 · "+provider,fontSize=19.sp,fontWeight=FontWeight.Bold,color=White);Text(rows.size.toString()+(if(rows.size==1)" observație" else " observații")+" · ora RO",fontSize=10.sp,color=Soft)}
            Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Ink.copy(alpha=.55f)).padding(3.dp)){
                listOf(false,true).forEach{mode->Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if(spatial==mode)teal.copy(alpha=.16f)else Color.Transparent).sportsTap{spatial=mode;pan=Offset.Zero}.padding(horizontal=12.dp,vertical=9.dp)){Text(if(mode)"3D" else "2D",fontSize=12.sp,color=if(spatial==mode)teal else Soft,fontWeight=FontWeight.SemiBold)}}
            }
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.verticalGradient(listOf(Color(0xFF060F1B),Color(0xFF10292F),Color(0xFF07121D)))).border(1.dp,teal.copy(alpha=.22f),RoundedCornerShape(16.dp))){
            Canvas(Modifier.fillMaxWidth().height(248.dp).semantics{contentDescription="Radar "+provider+", "+rows.size+" observații. Selectează un meci din lista de sub radar."}
                .pointerInput(spatial,rows){detectTransformGestures{_,delta,scale,_->zoom=(zoom*scale).coerceIn(1f,2.4f);pan=if(zoom<=1f)Offset.Zero else Offset((pan.x+delta.x).coerceIn(-size.width*.35f,size.width*.35f),(pan.y+delta.y).coerceIn(-size.height*.35f,size.height*.35f))}}
                .pointerInput(spatial,rows,zoom,pan){detectTapGestures{tap->radarMarkers(rows,size.width.toFloat(),size.height.toFloat(),spatial,zoom,pan).minByOrNull{(it.top-tap).getDistance()}?.takeIf{(it.top-tap).getDistance()<32.dp.toPx()}?.let{selected=identity(it.row)}}}
            ){
                val c=Offset(size.width*.52f,size.height*(if(spatial).58f else .50f))+pan
                val rx=size.width*.36f*zoom;val ry=(if(spatial)size.height*.26f else minOf(size.width*.36f,size.height*.35f))*zoom
                val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=0xff9bb0c0.toInt();textSize=10.dp.toPx();textAlign=android.graphics.Paint.Align.CENTER}
                fun label(t:String,x:Float,y:Float){drawContext.canvas.nativeCanvas.drawText(t,x,y,paint)}
                for(j in 0..15){val y=j*size.height/15;drawLine(teal.copy(alpha=.035f),Offset(0f,y),Offset(size.width,y),1f)}
                if(spatial)drawOval(Color(0xFF07121D),Offset(c.x-rx,c.y-ry+9.dp.toPx()),androidx.compose.ui.geometry.Size(rx*2,ry*2))
                drawOval(Brush.radialGradient(listOf(Color(0xFF19434A),Color(0xFF0C1C29)),center=c,radius=rx.coerceAtLeast(1f)),Offset(c.x-rx,c.y-ry),androidx.compose.ui.geometry.Size(rx*2,ry*2))
                for(j in 1..4){
                    val f=j/4f
                    drawOval(if(j==2)Gold.copy(alpha=.78f) else teal.copy(alpha=.30f),Offset(c.x-rx*f,c.y-ry*f),androidx.compose.ui.geometry.Size(rx*2*f,ry*2*f),style=Stroke(if(j==2)1.5.dp.toPx() else 1.dp.toPx(),pathEffect=if(j==2)androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(),4.dp.toPx()))else null))
                    label((j*25).toString()+"%",c.x+rx*f*.85f,c.y+ry*f*.52f+8.dp.toPx())
                }
                for(j in 0..7){
                    val a=j*Math.PI/4-Math.PI/2
                    val p=Offset(c.x+rx*kotlin.math.cos(a).toFloat(),c.y+ry*kotlin.math.sin(a).toFloat())
                    drawLine(teal.copy(alpha=.26f),c,p,1.dp.toPx())
                    label(String.format(Locale.ROOT,"%02dh",j*3),c.x+(rx+15.dp.toPx())*kotlin.math.cos(a).toFloat(),c.y+(ry+12.dp.toPx())*kotlin.math.sin(a).toFloat()+3.dp.toPx())
                }
                if(scanActive)for(ray in 0..28){val a=(sweep*2*Math.PI-ray*.035);val p=Offset(c.x+rx*kotlin.math.cos(a).toFloat(),c.y+ry*kotlin.math.sin(a).toFloat());drawLine(teal.copy(alpha=if(ray==0).85f else .20f*(1f-ray/29f)),c,p,if(ray==0)1.8.dp.toPx() else 1.4.dp.toPx())}
                drawCircle(teal,2.5.dp.toPx(),c)
                if(spatial){
                    val x=c.x-rx-14.dp.toPx();val y=c.y;val h=size.height*.29f*zoom
                    drawLine(Soft.copy(alpha=.55f),Offset(x,y),Offset(x,y-h),1.dp.toPx())
                    listOf(100.0,200.0,400.0).forEach{v->val yy=y-(kotlin.math.ln1p(v/100)/kotlin.math.ln(5.0)).toFloat()*h;drawLine(Soft.copy(alpha=.5f),Offset(x-3.dp.toPx(),yy),Offset(x+3.dp.toPx(),yy),1.dp.toPx());label("+"+v.toInt()+"%",x+13.dp.toPx(),yy-4.dp.toPx())}
                }
                radarMarkers(rows,size.width,size.height,spatial,zoom,pan).sortedBy{it.base.y}.forEach{m->
                    val tint=color(m.row);val active=focus?.let{identity(it)==identity(m.row)}==true
                    if(spatial){drawLine(tint.copy(alpha=.8f),m.base,m.top,if(active)2.5.dp.toPx()else 1.5.dp.toPx());drawOval(tint.copy(alpha=.4f),Offset(m.base.x-7.dp.toPx(),m.base.y-3.dp.toPx()),androidx.compose.ui.geometry.Size(14.dp.toPx(),6.dp.toPx()),style=Stroke(1.dp.toPx()))}
                    if(active){drawCircle(Brush.radialGradient(listOf(tint.copy(alpha=.35f),Color.Transparent),center=m.top,radius=19.dp.toPx()),19.dp.toPx(),m.top);if(scanActive){val f=if(motion)sweep else .6f;drawCircle(tint.copy(alpha=.32f*(1-f)),(8+20*f).dp.toPx(),m.top,style=Stroke(1.dp.toPx()))}}
                    drawCircle(tint.copy(alpha=.12f),if(active)13.dp.toPx()else 8.dp.toPx(),m.top)
                    drawCircle(tint.copy(alpha=.65f),if(active)8.dp.toPx()else 5.dp.toPx(),m.top,style=Stroke(1.dp.toPx()))
                    drawCircle(tint,if(active)4.5.dp.toPx()else 3.dp.toPx(),m.top)

                }
            }
            Text(if(spatial)"Δ COTĂ · PROIECȚIE 3D" else "PROIECȚIE 2D",fontSize=9.sp,color=Soft,modifier=Modifier.align(Alignment.TopEnd).padding(10.dp))
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("Zoom · atingere punct",fontSize=10.sp,color=Soft,modifier=Modifier.weight(1f))
            Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Ink.copy(alpha=.55f)).padding(2.dp),verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick={zoom=(zoom-.2f).coerceAtLeast(1f);if(zoom==1f)pan=Offset.Zero},contentPadding=PaddingValues(0.dp),modifier=Modifier.size(48.dp)){Text("−",color=teal)}
                TextButton(onClick={zoom=1f;pan=Offset.Zero},contentPadding=PaddingValues(horizontal=3.dp),modifier=Modifier.width(58.dp).heightIn(min=48.dp)){Text((zoom*100).toInt().toString()+"%",fontSize=11.sp,color=teal)}
                TextButton(onClick={zoom=(zoom+.2f).coerceAtMost(2.4f)},contentPadding=PaddingValues(0.dp),modifier=Modifier.size(48.dp)){Text("+",color=teal)}
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Text("● Simulare",fontSize=10.sp,color=Gold);Text("● Activ",fontSize=10.sp,color=teal);Text("● Verificat",fontSize=10.sp,color=Soft)
        }
        if(focus!=null){
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color(focus).copy(alpha=.08f)).sportsTap{if(openPoint!=null)openPoint(focus) else navigate(eventLink(focus))}.padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(focus.txt("fixture").replace("·"," — "),fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=White)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(signed(focus.number("drop")?.let{-kotlin.math.abs(it)})+"% / "+signed(focus.number("rise"))+"%",fontSize=13.sp,color=color(focus),modifier=Modifier.weight(1f));Text(clock(focus.txt("detected_utc"))+"  ›",fontSize=11.sp,color=Soft)}
            }
        }
        Segments(listOf("Active","Toate"),if(all)"Toate" else "Active"){all=it=="Toate"}
        if(rows.isEmpty())Text("Nicio observație cu date complete în acest filtru.",fontSize=11.sp,color=Soft)
        if(rows.size>1){Row(Modifier.fillMaxWidth().sportsTap{expanded=!expanded}.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){Text("Observații · "+rows.size,modifier=Modifier.weight(1f),fontSize=12.sp,color=Soft);Text(if(expanded)"⌃"else "⌄",color=teal)}}
        AnimatedVisibility(expanded){Column{rows.forEach{r->Row(Modifier.fillMaxWidth().sportsTap{selected=identity(r)}.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically){Text(r.txt("fixture"),fontSize=12.sp,color=White,modifier=Modifier.weight(1f));Text(signed(r.number("drop")?.let{-kotlin.math.abs(it)})+"% / "+signed(r.number("rise"))+"%",fontSize=10.sp,color=color(r))}}}}
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).sportsTap{radarHelp=!radarHelp},verticalAlignment=Alignment.CenterVertically){Text("Cum se citește radarul",modifier=Modifier.weight(1f),fontSize=12.sp,color=Soft);Text(if(radarHelp)"⌃" else "⌄",color=teal)}
        AnimatedVisibility(radarHelp){Column(verticalArrangement=Arrangement.spacedBy(4.dp)){Text("Raza arată scăderea cotei, unghiul ora detectării"+if(spatial)", iar înălțimea creșterea cotei (scară logaritmică)." else ".",fontSize=12.sp,color=Soft);Text("Nu reprezintă probabilitatea de câștig.",fontSize=11.sp,color=Soft)}}
    }
}

@Composable private fun SportsSection(activity:MainActivity,token:String,page:String,back:()->Unit,navigate:(String)->Unit,initialSource:String="Superbet",initialFocus:String="",directNavigate:(String)->Unit={}){
    var payload by remember(page){mutableStateOf<JSONObject?>(null)}
    var error by remember(page){mutableStateOf("")}
    var revision by remember(page){mutableIntStateOf(0)}
    var hours by remember{mutableStateOf("6")}
    var rankMode by remember(page){mutableStateOf("Extrem actual")}
    var topSource by remember(page,initialSource){mutableStateOf(initialSource)}







    var showAllRanks by remember(page){mutableStateOf(false)}
    val rankModeKey=when(rankMode){"Inversări"->"inversion";"Vârf Extrem"->"extreme";else->"current"}
    var tab by remember(page){mutableStateOf("Active")}
    var rankAdvanced by remember(page){mutableStateOf(false)}
    var archiveStats by remember(page){mutableStateOf(false)}
    var loading by remember(page){mutableStateOf(false)}
    val path=if(page=="top3")"/api/mobile/cutremur-ranking?hours="+hours+"&mode="+rankModeKey else "/api/mobile/cutremur-overview"
    val tint=if(page=="extrem"||topSource!="Superbet")providerColor(topSource) else DnaBlue
    val receiptLive=receiptLiveRows(activity,payload?.optJSONArray("live")?:JSONArray())
    LaunchedEffect(page,token,revision,hours,rankModeKey,topSource){
        if(topSource!="Superbet"){loading=false;error="";return@LaunchedEffect}
        if(token.isBlank()){error="Autorizare necesară";return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){while(true){loading=true;try{payload=read(path,token);error=""}catch(e:CancellationException){throw e}catch(_:Exception){error="Date indisponibile · verifică conexiunea"}finally{loading=false};kotlinx.coroutines.delay(if(page=="top3"&&hours.toInt()<=6)30000 else 60000)}}
    }
    LazyColumn(Modifier.fillMaxSize().background(SportsVisual.backdrop(if(page=="extrem"||topSource!="Superbet")providerBackground(topSource) else Color(0xFF253E60))),contentPadding=PaddingValues(horizontal=12.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
        item{SectionBar(if(page=="top3")"TOP 3" else "EXTREM",back,{revision++},tint)}
        item{Column(Modifier.fillMaxWidth().padding(horizontal=3.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){Text(if(page=="top3")"Mișcări de cote" else "Cutremur Extrem",fontSize=SportsVisual.pageTitle,fontWeight=FontWeight.Bold,color=White);Text(if(page=="top3"){when(topSource){"Superbet"->"Superbet · toate ofertele eligibile";"Nesine"->"Nesine · 1X2 · WS prioritar / REST";"ElitBet"->"ElitBet · 1X2 · SSE prioritar / REST";else->"Sursă indisponibilă"}} else topSource+" · −50% / +100% / inversare",fontSize=11.sp,color=Soft)}}
        if(loading)item{LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp),color=tint)}
        if(error.isNotBlank())item{Text(error,fontSize=12.sp,color=Gold)}
        if(page=="top3"||page=="extrem")item{ProviderTabs(topSource){topSource=it;showAllRanks=false}}
        if(topSource in listOf("Nesine","ElitBet")){
            item(key="direct:"+page+":"+topSource){DirectPipelinePanel(activity,token,topSource,revision,page=="extrem",initialFocus,directNavigate)}
        }else if(page=="top3"){
            item{Row(Modifier.fillMaxWidth().heightIn(min=48.dp).sportsTap{rankAdvanced=!rankAdvanced},verticalAlignment=Alignment.CenterVertically){Text("Clasament: "+rankMode,fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=White,modifier=Modifier.weight(1f));Text(if(rankAdvanced)"⌃" else "⌄",color=Soft)}
                AnimatedVisibility(rankAdvanced){Column(verticalArrangement=Arrangement.spacedBy(6.dp)){Segments(listOf("Extrem actual","Vârf Extrem","Inversări"),rankMode){rankMode=it;payload=null;showAllRanks=false}
                if(rankModeKey!="current")Segments(listOf("1h","3h","6h","12h","24h","48h"),hours+"h"){hours=it.removeSuffix("h");payload=null}
                val feed=payload?.optJSONObject("feeds")?.optJSONObject("SUPERBET")
                val coverage=payload?.optJSONObject("coverage")
                Text("Superbet "+(feed?.txt("status")?:"—")+" · "+hourStamp(feed?.txt("last_scan").orEmpty()),fontSize=10.sp,color=Soft)
                if(coverage!=null){Text(coverage.txt("eligible").ifBlank{"—"}+" evaluate · "+coverage.txt("reversed").ifBlank{"—"}+" inversări actuale · "+coverage.txt("ranked").ifBlank{"—"}+" în clasament",fontSize=12.sp,color=White)
                    if(coverage.optInt("excluded_from_universe",0)>0)Text(coverage.optInt("excluded_from_universe").toString()+" oferte fără eligibilitate confirmată",fontSize=10.sp,color=Gold)}
                Text(when(rankModeKey){"current"->"Ordine după progresul actual; fără inversare confirmată = 0%";"extreme"->"Ordine după maximul observat în interval, inclusiv starea moștenită";else->"Ordine după amplitudinea maximă a inversării, în puncte procentuale"},fontSize=10.sp,color=Soft)
                }}
            }
            val rows=payload?.takeIf{it.txt("mode")==rankModeKey}?.optJSONArray("rows")?.objs().orEmpty()
            if(rows.isEmpty()&&!loading)item{PanelCard{Text("Nicio observație eligibilă sau date indisponibile",color=Soft,fontSize=12.sp)}}
            if(rows.isNotEmpty())item(key="rank-pager:"+rankModeKey){RankPager(rows.take(3),navigate,token=token,receipt=payload?.optLong("_local_received_elapsed_ms")?:0L,network=payload?.optLong("_local_fetch_parse_ms")?:-1L)}
            if(rows.size>3)item{SmallAction(if(showAllRanks)"Ascunde restul" else "Alte "+(rows.size-3)+" meciuri",Modifier.fillMaxWidth()){showAllRanks=!showAllRanks}}
            if(showAllRanks)itemsIndexed(rows.drop(3),key={i,r->"rank:"+rankModeKey+":"+r.txt("sb_event_id").ifBlank{(i+3).toString()}}){index,r->
                val i=index+3
                PanelCard(Modifier.sportsTap{navigate(eventLink(r))}){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("#"+(i+1),fontWeight=FontWeight.Bold,color=DnaBlue,modifier=Modifier.width(38.dp));Text(r.txt("fixture").replace("·"," — "),fontSize=13.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f));val inv=rankModeKey=="inversion";Text(number(r.number(if(inv)"inversion_amplitude_pp" else "progress"),2)+(if(inv)" pp" else "%"),fontWeight=FontWeight.Bold,color=if(inv)DnaBlue else Gold)}
                    Text(dateTime(r.txt("kickoff_utc"))+" · actual "+number(r.number("current_progress"),1)+"%",fontSize=10.sp,color=Soft)
                }
            }
        }else if(page=="extrem"){
            item{PanelCard{Row(Modifier.fillMaxWidth().heightIn(min=48.dp).sportsTap{archiveStats=!archiveStats},verticalAlignment=Alignment.CenterVertically){Text("Rezultate istorice",fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=White,modifier=Modifier.weight(1f));Text(if(archiveStats)"⌃" else "⌄",color=Soft)};AnimatedVisibility(archiveStats){Performance(payload?.optJSONObject("performance"))}}}
            item{Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){DnaStat("Active",number(payload.number("pending")),Modifier.weight(1f),Green);DnaStat("Detecții",number(payload.number("total")),Modifier.weight(1f),Soft)}}
            item{Segments(listOf("Toate","Active","Arhivă"),tab){tab=it}}
            val points=payload?.optJSONArray("points")?.objs().orEmpty().filter{if(tab=="Active")it.txt("status")!="VERIFICAT" else if(tab=="Arhivă")it.txt("status")=="VERIFICAT" else true}.sortedWith(compareBy<JSONObject>{if(it.txt("status")=="VERIFICAT")1 else 0}.thenBy{if(it.txt("status")=="VERIFICAT")-millis(it.txt("kickoff_utc")) else millis(it.txt("kickoff_utc")).takeIf{v->v>0}?:Long.MAX_VALUE})
            val tickets=payload?.optJSONArray("paperTickets")?.objs().orEmpty().sortedBy{millis(it.txt("kickoff_utc")).takeIf{v->v>0}?:Long.MAX_VALUE}
            val allPoints=payload?.optJSONArray("points")?.objs().orEmpty()
            if(tab!="Arhivă")item{ExtremeRadarPlot(allPoints,tickets,navigate,scanActive=error.isBlank()&&payload?.optBoolean("enabled")==true&&System.currentTimeMillis()-millis(payload?.txt("now").orEmpty()) in -5000L..180000L)}
            if(tickets.isNotEmpty()){
                item{SectionTitle("Meciuri urmărite",tickets.size.toString()+" · detecții")}
                items(tickets,key={"ticket:"+identity(it)}){r->
                    val live=(receiptLive.filter{receiptMatch(r,it)&&freshLive(it)}+listOfNotNull(r.takeIf{freshLive(it)})).maxByOrNull{millis(it.txt("live_utc"))}
                    VirtualReceipt(r,live,ExtremeKind.label(r),Gold,r.txt("selection"),r.number("odds"),r.txt("result_status").ifBlank{r.txt("status")},compact=true){navigate(eventLink(r))}
                }
            }
            if(points.isEmpty())item{PanelCard{Text("Niciun meci în această secțiune",color=Soft,fontSize=13.sp)}}
            if(points.isNotEmpty())item{CompactMatchPager(points.take(3),if(points.first().txt("status")=="VERIFICAT")"Ultimele detecții" else "Meciuri urmărite"){r->OriginalSportCard(r,navigate)}}
            if(points.size>3)items(points.drop(3),key={identity(it)}){r->OriginalSportCard(r,navigate)}

        }
    }
}


@Composable private fun VoteMarks(proof:JSONObject?,votes:Int){
    val values=proof?.optJSONArray("values");val thresholds=proof?.optJSONArray("thresholds")
    Row(horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically){
        (0..2).forEach{j->
            val v=values?.optDouble(j)?.takeIf{it.isFinite()};val t=thresholds?.optDouble(j)?.takeIf{it.isFinite()}
            val color=if(v!=null&&t!=null){if(v>t)DnaBlue else Soft.copy(alpha=.35f)}else if(values==null&&votes in 0..3&&j<votes)DnaBlue.copy(alpha=.65f)else Soft.copy(alpha=.25f)
            Box(Modifier.width(5.dp).height(15.dp).clip(RoundedCornerShape(3.dp)).background(color))
        }
    }
}
@Composable private fun LabProgress(label:String,count:Int,target:Int,tint:Color=DnaBlue){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(label,fontSize=12.sp,color=Soft,modifier=Modifier.weight(1f));Text(count.toString()+" / "+target,fontSize=13.sp,fontWeight=FontWeight.Bold,color=tint)}
    val progress by animateFloatAsState((count.toFloat()/target.coerceAtLeast(1)).coerceIn(0f,1f),label="lab sample")
    LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),color=tint,trackColor=Color(0xFF29394B))
}


private val PulsPurple=Color(0xFFA78BFA)
private val PulsPanel=Color(0xFF151B28)
private val PulsMuted=Color(0xFFA6ADC0)
private fun pulsDirection(v:String)=when(v){"1"->"A";"X"->"X";"2"->"B";else->"—"}
private fun pulsName(v:String)=when(v){"1"->"Gazde";"X"->"Egal";"2"->"Oaspeți";else->"Necunoscut"}
@Composable private fun PulsMetric(label:String,value:String,tint:Color=White,modifier:Modifier=Modifier){
    Column(modifier,verticalArrangement=Arrangement.spacedBy(3.dp)){
        Text(label,fontSize=11.sp,color=PulsMuted,maxLines=1)
        AnimatedContent(targetState=value,label="Puls metric"){v->Text(v,fontSize=25.sp,fontWeight=FontWeight.Bold,color=tint,maxLines=1)}
    }
}
@Composable private fun PulsTeam(name:String){
    val initials=name.trim().split(Regex("\\s+")).take(2).joinToString(""){it.take(1)}.uppercase(Locale.ROOT)
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Box(Modifier.size(29.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF242B3B)),contentAlignment=Alignment.Center){Text(initials.ifBlank{"—"},fontSize=9.sp,color=Color(0xFFD8D5E8),fontWeight=FontWeight.Bold)}
        Text(name.ifBlank{"—"},fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=White,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}
@Composable private fun PulsMatchTile(r:JSONObject,live:JSONObject?,navigate:(String)->Unit){
    val state=r.txt("status")
    val footer="Referință "+pulsDirection(r.txt("baseline"))+" · Rezultat verificat "+pulsDirection(r.txt("actual"))+" · Înregistrat "+dateTime(r.txt("frozen_utc"))
    VirtualReceipt(r,live,"PULS V5",PulsPurple,r.txt("component"),r.number("virtual_odds"),state,meta="Observație "+pulsDirection(r.txt("component")),footer=footer,compact=true){navigate(eventLink(r))}
}
@Composable private fun PulsV5Page(activity:MainActivity,token:String,back:()->Unit,navigate:(String)->Unit){
    var data by remember(token){mutableStateOf<JSONObject?>(null)}
    var error by remember(token){mutableStateOf("")}
    var refreshing by remember{mutableStateOf(false)}
    var revision by remember{mutableIntStateOf(0)}
    var filter by remember{mutableStateOf("În curs")}
    var details by remember{mutableStateOf(false)}
    LaunchedEffect(token,revision){
        if(token.isBlank()){error="Autorizare necesară";return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){
                refreshing=true
                try{val next=read("/api/mobile/market-dna?puls=1",token).optJSONObject("puls")?:error("PULS indisponibil");check(next.txt("source")=="PULS V5"&&next.txt("mode")=="EXPERIMENTAL_VIRTUAL_ONLY");data=next;error=""}
                catch(e:CancellationException){throw e}catch(_:Exception){error="Date indisponibile · verifică conexiunea"}finally{refreshing=false}
                kotlinx.coroutines.delay(60000)
            }
        }
    }
    val receiptLive=receiptLiveRows(activity)
    val summary=data?.optJSONObject("summary")
    val stats=data?.optJSONArray("stats")?.objs().orEmpty()
    val archive=data?.optJSONArray("archive")?.objs().orEmpty()
    val shown=archive.filter{when(filter){"În curs"->it.txt("status")=="PENDING";"Final"->it.txt("status") in listOf("WIN","LOSS");else->true}}.let{rows->if(filter=="În curs")rows.sortedBy{millis(it.txt("kickoff_utc"))}else rows.sortedByDescending{millis(it.txt("kickoff_utc"))}}
    val all=stats.find{it.txt("component")=="ALL"}
    val wins=summary?.optInt("wins")?:0
    val losses=summary?.optInt("losses")?:0
    val pending=summary?.optInt("pending")?:0
    val total=summary?.optInt("total")?:0
    val net=summary.number("virtual_net_lei")
    val verified=wins+losses
    val percent=if(verified>0)wins.toFloat()/verified else 0f
    val animatedPercent by animateFloatAsState(percent,label="Puls verified ratio")
    LazyColumn(Modifier.fillMaxSize().background(Color(0xFF0A0E16)),contentPadding=PaddingValues(horizontal=14.dp,vertical=7.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{SectionBar("PULS V5",back,{revision++},PulsPurple)}
        item{
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF28213F),Color(0xFF151B2B),Color(0xFF111827)))).border(1.dp,PulsPurple.copy(alpha=.23f),RoundedCornerShape(24.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(43.dp).clip(RoundedCornerShape(15.dp)).background(PulsPurple.copy(alpha=.16f)),contentAlignment=Alignment.Center){
                        Canvas(Modifier.size(25.dp)){
                            val w=size.width;val h=size.height
                            val pts=listOf(Offset(0f,h*.58f),Offset(w*.23f,h*.58f),Offset(w*.37f,h*.16f),Offset(w*.55f,h*.9f),Offset(w*.72f,h*.34f),Offset(w*.85f,h*.58f),Offset(w,h*.58f))
                            for(i in 0 until pts.lastIndex)drawLine(PulsPurple,pts[i],pts[i+1],2.dp.toPx(),cap=StrokeCap.Round)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)){Text("PULS",fontSize=29.sp,fontWeight=FontWeight.Black,color=White,letterSpacing=(-.8).sp);Text("V5  /  TEMPORAL INTELLIGENCE",fontSize=9.sp,color=PulsPurple,letterSpacing=.9.sp,fontWeight=FontWeight.Bold)}
                    Text("LAB",fontSize=10.sp,fontWeight=FontWeight.Bold,color=PulsPurple,modifier=Modifier.clip(RoundedCornerShape(7.dp)).background(PulsPurple.copy(alpha=.12f)).padding(horizontal=8.dp,vertical=5.dp))
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text("REZULTAT VIRTUAL",fontSize=10.sp,color=PulsMuted,letterSpacing=1.sp)
                        AnimatedContent(targetState=if(verified==0)"—" else net?.let{signed(it,2)+" lei"}?:"—",label="Puls net"){v->Text(v,fontSize=32.sp,fontWeight=FontWeight.Bold,color=if(verified==0)White else if((net?:0.0)<0)Red else Green,maxLines=1)}
                        Text(if(verified==0)"Niciun rezultat final verificat" else "ROI  "+(summary.number("virtual_roi_pct")?.let{signed(it,1)+"%"}?:"—"),fontSize=11.sp,color=PulsMuted)
                    }
                    Box(Modifier.size(77.dp),contentAlignment=Alignment.Center){
                        Canvas(Modifier.fillMaxSize()){
                            val sw=7.dp.toPx();val inset=sw/2
                            drawArc(Color.White.copy(alpha=.09f),-90f,360f,false,topLeft=Offset(inset,inset),size=androidx.compose.ui.geometry.Size(size.width-sw,size.height-sw),style=Stroke(sw,cap=StrokeCap.Round))
                            if(verified>0){
                                drawArc(Red.copy(alpha=.75f),-90f,360f,false,topLeft=Offset(inset,inset),size=androidx.compose.ui.geometry.Size(size.width-sw,size.height-sw),style=Stroke(sw,cap=StrokeCap.Round))
                                if(animatedPercent>0)drawArc(Green,-90f,360f*animatedPercent,false,topLeft=Offset(inset,inset),size=androidx.compose.ui.geometry.Size(size.width-sw,size.height-sw),style=Stroke(sw,cap=StrokeCap.Round))
                            }
                        }
                        Column(horizontalAlignment=Alignment.CenterHorizontally){Text(if(verified>0)number(100.0*percent)+"%" else "—",fontSize=19.sp,color=White,fontWeight=FontWeight.Bold);Text("Acuratețe",fontSize=9.sp,color=PulsMuted)}
                    }
                }
                HorizontalDivider(color=Color.White.copy(alpha=.075f))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    PulsMetric("În curs",number(summary.number("pending")),PulsPurple,Modifier.weight(1f))
                    PulsMetric("WIN",number(summary.number("wins")),Green,Modifier.weight(1f))
                    PulsMetric("LOSS",number(summary.number("losses")),Red,Modifier.weight(1f))
                    PulsMetric("Total",number(summary.number("total")),White,Modifier.weight(1f))
                }
                Text("Experimental · 50 lei fictivi / observație",fontSize=10.sp,color=PulsMuted)
            }
        }
        if(refreshing)item{LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp),color=PulsPurple)}
        if(error.isNotBlank())item{Text(error+(if(data!=null)" · afișare cache" else ""),fontSize=11.sp,color=Gold)}
        item{
            Row(Modifier.fillMaxWidth().padding(top=3.dp),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text("Meciuri",fontSize=22.sp,fontWeight=FontWeight.Bold,color=White);Text("Observații prospective · arhivă proprie",fontSize=11.sp,color=PulsMuted)}
                Text("⏱ "+clock(data?.txt("now").orEmpty()),fontSize=10.sp,color=PulsMuted)
            }
        }
        item{
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(PulsPanel).padding(4.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                listOf("În curs" to pending,"Final" to verified,"Toate" to total).forEach{(label,n)->
                    val active=filter==label
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if(active)PulsPurple.copy(alpha=.19f)else Color.Transparent).sportsTap{filter=label}.padding(vertical=10.dp),contentAlignment=Alignment.Center){
                        Text(label+"  "+if(data==null)"—" else n.toString(),fontSize=12.sp,fontWeight=if(active)FontWeight.Bold else FontWeight.Medium,color=if(active)Color(0xFFDBCCFF)else PulsMuted,maxLines=1)
                    }
                }
            }
        }
        if(shown.isEmpty())item{Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PulsPanel).padding(20.dp)){Text(if(data==null)"Date indisponibile" else "Nicio observație în această secțiune.",fontSize=13.sp,color=PulsMuted)}}
        items(shown,key={identity(it)}){r->PulsMatchTile(r,receiptLive.filter{receiptMatch(r,it)&&freshLive(it)}.maxByOrNull{millis(it.txt("live_utc"))},navigate)}
        item{
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(PulsPanel).animateContentSize()){
                Row(Modifier.fillMaxWidth().sportsTap{details=!details}.padding(15.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){Text("Laboratorul PULS",fontSize=16.sp,fontWeight=FontWeight.Bold,color=White);Text("A / X / B · reper statistic · performanță",fontSize=11.sp,color=PulsMuted)}
                    Text(if(details)"⌃" else "⌄",fontSize=19.sp,color=PulsPurple)
                }
                AnimatedVisibility(details){
                    Column(Modifier.padding(start=15.dp,end=15.dp,bottom=15.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                        listOf("1","X","2").forEach{c->
                            val r=stats.find{it.txt("component")==c};val n=r?.optInt("verified")?:0;val pct=r.number("concordance_pct")
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                Text(pulsDirection(c),fontSize=17.sp,fontWeight=FontWeight.Bold,color=PulsPurple,modifier=Modifier.width(25.dp))
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){Text(pulsName(c),fontSize=12.sp,color=White);LinearProgressIndicator(progress={(pct?.div(100)?.toFloat()?:0f).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)),color=PulsPurple,trackColor=Color(0xFF2C3345))}
                                Spacer(Modifier.width(10.dp))
                                Text(if(n>0)number(r.number("matches"))+"/"+n+" · "+number(pct,1)+"%" else "Fără rezultate",fontSize=11.sp,color=PulsMuted)
                            }
                        }
                        HorizontalDivider(color=Color.White.copy(alpha=.08f))
                        Text("COMPARAȚIE PE ACELEAȘI MECIURI",fontSize=10.sp,color=PulsMuted,letterSpacing=.6.sp)
                        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){PulsMetric("PULS V5",all.number("paired_shadow_pct")?.let{number(it,1)+"%"}?:"—",PulsPurple,Modifier.weight(1f));PulsMetric("Favorit cote",all.number("paired_baseline_pct")?.let{number(it,1)+"%"}?:"—",White,Modifier.weight(1f))}
                        Text("Eșantion: "+number(all.number("paired_n"))+" · model nevalidat",fontSize=11.sp,color=PulsMuted)
                        Text("Volum decontat: "+number(summary.number("settled_virtual_stake"))+" lei virtuali",fontSize=11.sp,color=PulsMuted)
                    }
                }
            }
        }
        item{Text("PULS V5 este cercetare statistică experimentală, nu o predicție validată. Nicio tranzacție reală.",fontSize=10.sp,color=PulsMuted,modifier=Modifier.padding(bottom=12.dp))}
    }
}

@Composable private fun ShadowLab(token:String,revision:Int){
    var data by remember(token){mutableStateOf<JSONObject?>(null)}
    var error by remember(token){mutableStateOf("")}
    LaunchedEffect(token,revision){try{data=read("/api/mobile/market-dna?shadow=1",token).optJSONObject("shadow");error=if(data==null)"Date Shadow indisponibile"else ""}catch(e:CancellationException){throw e}catch(_:Exception){error="Date Shadow indisponibile · verifică conexiunea"}}
    val p=data?.optJSONObject("precursor");val m=data?.optJSONObject("matrix");val r=data?.optJSONObject("rarity");val h=p?.optJSONObject("health")
    PanelCard{
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("SHADOW LAB",fontSize=10.sp,fontWeight=FontWeight.Bold,color=Gold,letterSpacing=1.2.sp);Text("Validare în curs",fontSize=23.sp,fontWeight=FontWeight.Bold)};Chip("Cercetare",Gold)}
        if(error.isNotBlank())Text(error,fontSize=12.sp,color=Gold)
        if(data==null){Text("Datele se încarcă…",fontSize=12.sp,color=Soft);return@PanelCard}
        Text("Precursor, Temporal și Matrix rămân cercetare; PULS V5 are arhivă experimentală separată.",fontSize=11.sp,color=Soft)
        val st=p?.optJSONObject("last7d")
        SectionTitle("Precursor","Ultimele 7 zile")
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){DnaStat("Observații",st?.txt("observations")?:"—",Modifier.weight(1f));DnaStat("Meciuri",st?.txt("events")?:"—",Modifier.weight(1f));DnaStat("Secvențe",st?.txt("sequences")?:"—",Modifier.weight(1f))}
        val n=st?.optInt("events")?:0
        LabProgress("Volum cercetare",n,1000)
        val checks=p?.optJSONArray("followup")?.objs().orEmpty()
        listOf(15,30,60,120).forEach{window->val group=checks.filter{it.optInt("horizon_min")==window};Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("După "+window+" min",modifier=Modifier.weight(1f),fontSize=11.sp,color=Soft);Text(group.sumOf{it.optInt("n")}.toString()+" verificări",fontSize=11.sp,color=DnaBlue)}}
        Text("Execuție "+clock(h?.txt("checked_utc").orEmpty())+" · "+h?.txt("status").orEmpty(),fontSize=10.sp,color=Soft)
        HorizontalDivider(color=Color.White.copy(alpha=.09f))
        SectionTitle("Temporal Anomaly V5","Modele provizorii")
        val forward=r?.optJSONArray("forward")?.objs().orEmpty()
        r?.optJSONArray("models")?.objs().orEmpty().forEach{model->val band=model.txt("band");val scored=forward.filter{it.txt("band")==band&&it.txt("revision")==model.txt("revision")&&it.txt("status")=="SCORED"}.sumOf{it.optInt("n")};LabProgress(languageBand(band)+" · eșantioane",scored,80,Gold)}
        Text("Minimum 3 zile distincte și verificarea criteriilor; volumul singur nu validează modelul.",fontSize=10.sp,color=Soft)
        HorizontalDivider(color=Color.White.copy(alpha=.09f))
        SectionTitle("Matrix · confirmări","Ultimele 24h")
        val m24=m?.optJSONObject("last24h")
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){DnaStat("Confirmări",m24?.txt("confirmations")?:"—",Modifier.weight(1f));DnaStat("Meciuri",m24?.txt("events")?:"—",Modifier.weight(1f))}
        val windows=m?.optJSONArray("windows")?.objs().orEmpty()
        listOf(45,90).forEach{w->val group=windows.filter{it.optInt("window_min")==w};val total=group.sumOf{it.optInt("n")};val full=group.filter{it.txt("status")=="DESCRIPTIVE_CONFIRMED"}.sumOf{it.optInt("n")};Text(w.toString()+" min · "+full+"/"+total+" ferestre complete",fontSize=12.sp,color=if(full>0)DnaBlue else Soft)}
        Text("Confirmări reale, analiză descriptivă. Fără promovare automată.",fontSize=10.sp,color=Soft)
        Text("Date la "+clock(data?.txt("now").orEmpty()),fontSize=10.sp,color=Soft)
    }
}
@Composable private fun MatchTimeline(r:JSONObject,detail:JSONObject?){
    val f=detail?.optJSONObject("temporal")?.optJSONObject("observation")?.optJSONObject("features")
    val ed=detail?.optJSONObject("editorial")
    val events=mutableListOf<Triple<String,String,Color>>()
    fun add(at:String,label:String,tint:Color){if(millis(at)>0)events.add(Triple(at,label,tint))}
    add(f?.txt("first_capture_utc").orEmpty(),"Prima captură disponibilă",Soft)
    f?.optJSONArray("movement_order")?.objs().orEmpty().groupBy{it.txt("observed_utc")}.forEach{(at,group)->add(at,"Mișcare observată · "+group.joinToString(" + "){it.txt("selection")},DnaBlue)}
    f?.optJSONObject("inversion")?.optJSONObject("first")?.let{add(it.txt("observed_utc"),"Inversare observată",Gold)}
    add(r.txt("first_utc"),"Detecție ADN · "+r.txt("votes")+"/3",DnaBlue)
    val proof=(detail?:r).optJSONObject("proof")
    add(proof?.txt("paper_entry_utc").orEmpty(),"Înregistrare simulare virtuală",Soft)
    ed?.optJSONArray("news")?.objs().orEmpty().forEach{n->add(n.txt("first_seen_utc"),"Știre identificată · "+n.txt("title"),Soft)}
    ed?.optJSONObject("lineup")?.let{add(it.txt("checked_utc"),"XI verificat · "+it.txt("evidence"),Soft)}
    add(r.txt("kickoff_utc"),"Ora programată a startului",White)
    if(events.isEmpty())return
    var expanded by remember(identity(r)){mutableStateOf(false)}
    val sorted=events.sortedBy{millis(it.first)}
    PanelCard(Modifier.clickable(enabled=sorted.size>5){expanded=!expanded}.animateContentSize()){
        SectionTitle("Cronologia meciului","Capturi și surse")
        sorted.take(if(expanded)sorted.size else 5).forEach{(at,label,tint)->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically){Text(dateTime(at),fontSize=10.sp,color=Soft,modifier=Modifier.width(91.dp));Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(tint));Text(label,fontSize=12.sp,color=White,modifier=Modifier.weight(1f),maxLines=3,overflow=TextOverflow.Ellipsis)}}
        if(sorted.size>5)Text(if(expanded)"Restrânge  ⌃" else "Toate momentele · "+sorted.size+"  ⌄",color=DnaBlue,fontSize=13.sp)
        Text("Momente observate, nu debuturi exacte între capturi.",fontSize=10.sp,color=Soft)
    }
}


// External-only adapters reuse the original SB Radar visual components. No SB API,
// receipt store, live score cache, numeric match ID or Superbet link is involved.
internal fun externalObservationActive(r:JSONObject,now:Long):Boolean{
    if(r.txt("status") in listOf("FINISHED","CANCELLED","CANCELED","POSTPONED","ABANDONED","MARKET_SETTLED")||r.txt("result_status") in listOf("WIN","LOSS","VOID"))return false
    val kickoff=r.optLong("kickoff")
    return kickoff>0&&(kickoff>now||now-kickoff<=4*3600L)
}
private fun externalSportsRow(r:JSONObject,now:Long):JSONObject{
    val id=r.txt("match_id")
    val side=r.txt("side")
    val op=if(side=="HOME")"opening_1" else "opening_2"
    val cp=if(side=="HOME")"p1" else "p2"
    val other=if(side=="HOME")"opening_2" else "opening_1"
    val otherNow=if(side=="HOME")"p2" else "p1"
    val start=r.number(op);val at=r.number(cp);val startOther=r.number(other);val atOther=r.number(otherNow)
    val result=JSONObject(r.toString())
        .put("event_id",id).put("fixture",r.txt("home")+" — "+r.txt("away"))
        .put("kickoff_utc",Instant.ofEpochSecond(r.optLong("kickoff")).toString())
        .put("detected_utc",Instant.ofEpochSecond(r.optLong("first_hit")).toString())
        .put("status",if(externalObservationActive(r,now))"ACTIV" else "VERIFICAT")
        .put("event_status",r.txt("status"))
    if(start!=null&&at!=null&&start>1&&startOther!=null&&atOther!=null&&startOther>1){
        result.put("drop",100*(1-at/start));result.put("rise",100*(atOther/startOther-1))
    }
    return result
}
@Composable internal fun ExternalSportsPanel(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){PanelCard(modifier,content)}
@Composable internal fun ExternalSportsSegments(values:List<String>,selected:String,set:(String)->Unit){Segments(values,selected,set)}
@Composable internal fun ExternalSportsMetric(label:String,value:String,modifier:Modifier){DnaStat(label,value,modifier,DnaBlue)}
@Composable internal fun ExternalSportsPerformance(p:JSONObject?){Performance(p)}
@Composable internal fun ExternalSportsRadar(rows:List<JSONObject>,receipts:List<JSONObject>,now:Long,byOperator:Boolean,onOpen:(String,String)->Unit){
    fun adapt(r:JSONObject):JSONObject {
        val mapped=externalSportsRow(r,now).put("external_radar",true)
        if(byOperator)mapped.put("event_id",r.txt("match_id")+"~"+r.txt("operator_id")).put("fixture",mapped.txt("fixture")+" · "+r.txt("operator"))
        return mapped
    }
    val valid=rows.filter{it.txt("match_id").isNotBlank()&&it.optLong("first_hit")>0&&it.optLong("kickoff")>0}
    val chosen=if(byOperator)valid else valid.groupBy{it.txt("match_id")}.values.map{it.minByOrNull{r->r.optLong("first_hit")}!!}
    val points=chosen.map{adapt(it)}
    val paper=receipts.filter{it.txt("match_id").isNotBlank()}.map{adapt(it)}
    ExtremeRadarPlot(points,paper,{path->
        val key=path.removePrefix("event:").substringBefore(":")
        val row=chosen.find{if(byOperator)it.txt("match_id")+"~"+it.txt("operator_id")==key else it.txt("match_id")==key}
        if(row!=null)onOpen(row.txt("match_id"),row.txt("operator_id"))
    },external=true)
}
@Composable internal fun ExternalSportsReceipt(r:JSONObject,now:Long,onOpen:()->Unit){
    val state=r.txt("result_status").ifBlank{"PENDING"}
    val mapped=externalSportsRow(r,now).put("stake_lei",50)
    if(!r.isNull("result_home")&&!r.isNull("result_away"))mapped.put("home90",r.optInt("result_home")).put("away90",r.optInt("result_away"))
    val live=if(r.txt("status")=="LIVE"&&!r.isNull("live_home")&&!r.isNull("live_away")&&r.optLong("score_observed_at")>0)JSONObject()
        .put("home_score",r.optInt("live_home")).put("away_score",r.optInt("live_away"))
        .put("minute",r.opt("live_minute")).put("period",r.txt("live_period")).put("corners_home",r.opt("live_corners_home")).put("corners_away",r.opt("live_corners_away"))
        .put("live_utc",Instant.ofEpochSecond(r.optLong("score_observed_at")).toString())
        .put("kickoff_utc",mapped.txt("kickoff_utc")) else null
    VirtualReceipt(mapped,live,"EXTREM EXTERN",DnaBlue,r.txt("selection"),r.number("odds"),state,meta="OddsPlot · "+r.txt("operator")+(if(live!=null)" · Scor "+r.txt("score_source") else ""),footer="Observație virtuală înregistrată înainte de start. Fără tranzacții reale.",compact=true,allowSuperbet=false,onOpen=onOpen)
}


@Composable private fun ExternalMoverCard(group:List<JSONObject>){
    val r=group.first()
    var expanded by remember(r.txt("match_id")){mutableStateOf(false)}
    var graphOperator by remember(r.txt("match_id")){mutableStateOf<Int?>(null)}
    var graph by remember(r.txt("match_id")){mutableStateOf<JSONObject?>(null)}
    var graphError by remember(r.txt("match_id")){mutableStateOf("")}
    LaunchedEffect(r.txt("match_id"),graphOperator){
        graph=null;graphError=""
        val op=graphOperator?:return@LaunchedEffect
        try{val result=externalRead("/mobile/v1/mover-graph?match="+r.txt("match_id")+"&operator="+op);if(result.txt("match_id")==r.txt("match_id")&&result.optInt("operator_id")==op)graph=result else graphError="Identitate grafic nevalidă"}catch(e:CancellationException){throw e}catch(e:Exception){graphError="Istoric indisponibil în D1"}
    }
    PanelCard(Modifier.border(1.dp,providerColor("OddsPlot").copy(alpha=.45f),CardShape).animateContentSize()){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            ProviderIcon("OddsPlot");Spacer(Modifier.width(6.dp));Chip("ODDSPLOT · >80%",providerColor("OddsPlot"))
            Spacer(Modifier.weight(1f))
            Text(dateTime(Instant.ofEpochSecond(r.optLong("kickoff")).toString()),fontSize=10.sp,color=Soft)
        }
        Text(r.txt("league"),fontSize=10.sp,color=Soft)
        MiniTeam(r.txt("home"),"1",ClubColors[0])
        MiniTeam(r.txt("away"),"2",ClubColors[2])
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text(when(r.txt("status")){"FINISHED"->"FINAL · "+r.txt("score");"SCHEDULED"->if(r.optLong("kickoff")>System.currentTimeMillis()/1000L)"PROGRAMAT" else "START DEPĂȘIT";else->r.txt("status")},fontSize=10.sp,color=Soft,modifier=Modifier.weight(1f))
            Text(group.size.toString()+" liste",fontSize=11.sp,color=DnaBlue)
        }
        (if(expanded)group else group.take(1)).forEach{b->
            HorizontalDivider(color=Soft.copy(alpha=.12f))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(b.txt("operator"),fontSize=13.sp,fontWeight=FontWeight.Bold,color=DnaBlue,modifier=Modifier.weight(1f));Text(clock(Instant.ofEpochSecond(b.optLong("source_ts")).toString())+if(b.optBoolean("stale"))" · vechi" else "",fontSize=10.sp,color=Soft)}
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf(Triple("1","p1","delta1"),Triple("X","px","deltax"),Triple("2","p2","delta2")).forEach{(label,priceKey,deltaKey)->
                    val delta=b.number(deltaKey)
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Ink.copy(alpha=.45f)).padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Text(label,fontSize=10.sp,color=Soft)
                        Text(number(b.number(priceKey),2),fontSize=17.sp,fontWeight=FontWeight.Bold,color=White)
                        Text(pct(delta),fontSize=11.sp,color=if(delta==null)Soft else if(delta<0)Green else Gold)
                    }
                }
            }
        }
        if(group.size>1)SmallAction(if(expanded)"Restrânge operatorii" else "Toți operatorii · "+group.size,Modifier.fillMaxWidth()){expanded=!expanded}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            (if(expanded)group else group.take(1)).forEach{b->
                SmallAction(if(graphOperator==b.optInt("operator_id"))"Închide grafic" else "Grafic · "+b.txt("operator"),Modifier.weight(1f)){graphOperator=if(graphOperator==b.optInt("operator_id"))null else b.optInt("operator_id")}
            }
        }
        if(graphOperator!=null){
            val currentGraph=graph?.takeIf{it.optInt("operator_id")==graphOperator}
            if(currentGraph==null){Text(graphError.ifBlank{"Se încarcă istoricul real…"},fontSize=11.sp,color=Soft)}
            else{
                Text(if(currentGraph.txt("series_quality")=="CHECKED_HISTORY")"Istoric verificat · "+currentGraph.optInt("total_points")+" puncte" else "Capturi catalog · istoric parțial, cota inițială neconfirmată",fontSize=11.sp,color=Soft)
                ExternalSeismicPro(currentGraph,group.firstOrNull{it.optInt("operator_id")==graphOperator}?.txt("operator").orEmpty())
            }
        }
        ExternalAllMatchOperators(r.txt("match_id"))
        Text("Mișcare raportată de sursă · nu este alertă Extrem.",fontSize=10.sp,color=Soft)
    }
}


// Betano uses the original Sports Radar components, not a second visual system.
@Composable internal fun BetanoNativeSection(activity:BetanoRadarActivity,initialSection:String){
    val token=MainActivity.token(activity)
    var page by remember{mutableStateOf(if(initialSection=="extrem")"extrem" else "top3")}
    var mode by remember{mutableStateOf("Extrem actual")}
    var hours by remember{mutableStateOf("6h")}
    var filter by remember{mutableStateOf("Active")}
    var tab by remember{mutableStateOf("Toate")}
    var revision by remember{mutableIntStateOf(0)}
    var overview by remember{mutableStateOf<JSONObject?>(null)}
    var ranking by remember{mutableStateOf<JSONObject?>(null)}
    var error by remember{mutableStateOf("")}
    var detailError by remember{mutableStateOf("")}
    var loading by remember{mutableStateOf(false)}
    var allRanks by remember{mutableStateOf(false)}
    var selected by remember{mutableStateOf(activity.intent.getStringExtra("event_id").orEmpty())}
    var detail by remember{mutableStateOf<JSONObject?>(null)}
    var showHistory by remember(selected){mutableStateOf(false)}
    var initialReplay by remember{mutableStateOf(false)}
    val modeKey=when(mode){"Vârf Extrem"->"extreme";"Inversări"->"inversion";else->"current"}
    fun back(){if(selected.isNotBlank()){selected="";detail=null}else activity.finish()}
    fun navigate(route:String){if(route.startsWith("event:")){initialReplay=route.split(":").getOrNull(2)=="replay";selected=route.split(":").getOrNull(1).orEmpty()}}
    BackHandler{back()}
    LaunchedEffect(page,modeKey,hours,revision){
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){
                loading=true
                try{
                    overview=betanoRead("/mobile/v1/overview",token)
                    if(page=="top3")ranking=betanoRead("/mobile/v1/ranking?mode="+modeKey+"&hours="+hours.removeSuffix("h"),token)
                    error=""
                }catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Date indisponibile"}
                finally{loading=false}
                kotlinx.coroutines.delay(30000)
            }
        }
    }
    LaunchedEffect(selected,revision){
        detail=null;detailError=""
        if(selected.isNotBlank())activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){
                try{detail=betanoRead("/mobile/v1/history?event_id="+Uri.encode(selected),token);detailError=""}
                catch(e:CancellationException){throw e}
                catch(e:Exception){detailError=e.message?:"Istoric indisponibil"}
                kotlinx.coroutines.delay(20000)
            }
        }
    }
    val active=(overview?.txt("mode")=="SHADOW_ACTIVE"||(overview?.txt("source")=="TIPBOT"&&overview?.optBoolean("active")==true))&&error.isBlank()
    val tint=if(page=="extrem")Green else DnaBlue
    val currentRank=ranking?.takeIf{it.txt("mode")==modeKey}
    val rows=if(filter=="Arhivă")currentRank?.optJSONArray("archive_rows")?.objs().orEmpty() else if(active)currentRank?.optJSONArray("rows")?.objs().orEmpty() else emptyList()
    LazyColumn(Modifier.fillMaxSize().background(SportsVisual.backdrop(if(page=="extrem")Color(0xFF432635) else Color(0xFF253E60))),contentPadding=PaddingValues(horizontal=12.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
        item{SectionBar(if(selected.isNotBlank())"BETANO · MECI" else if(page=="top3")"TOP 3 · BETANO" else "EXTREM · BETANO",{back()},{revision++},tint)}
        if(selected.isNotBlank()){
            if(detailError.isNotBlank())item{PanelCard{Text(detailError,color=Gold)}}
            val d=detail
            if(d==null&&detailError.isBlank())item{LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(d!=null){
                val f=d.optJSONObject("fixture")?:JSONObject()
                val raw=d.optJSONArray("rows")?.objs().orEmpty()
                val q=raw.filter{it.optInt("closed")==0}.map{r->JSONObject().put("captured_utc",r.txt("source_time_raw").replace(" ","T")+"Z").put("received_utc",r.txt("received_utc")).put("p1",r.opt("o1")).put("px",r.opt("ox")).put("p2",r.opt("o2"))}
                val history=d.optJSONObject("observation_history")
                val first=q.firstOrNull();val last=q.lastOrNull()
                val lastSeen=history?.txt("last_seen_utc").orEmpty().ifBlank{last?.txt("received_utc").orEmpty()}
                val origin=listOf("p1","px","p2").map{first?.number(it)}
                val current=listOf("p1","px","p2").map{last?.number(it)}
                val orange=providerColor("Betano")
                val kickoff=f.txt("kickoff_utc").ifBlank{f.txt("kickoff_raw").replace(" ","T")+"Z"}
                val live=f.txt("score_status")=="LIVE"&&freshLive(f)
                val final=f.txt("score_status")=="FINISHED"&&f.optBoolean("score_verified")
                val scheduled=millis(kickoff)>System.currentTimeMillis()&&!final&&!live
                val result=overview?.optJSONArray("paperTickets")?.objs().orEmpty().firstOrNull{it.txt("event_id")==selected&&millis(it.txt("kickoff_utc"))==millis(kickoff)}
                item{PanelCard{
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){ProviderIcon("Betano");Spacer(Modifier.width(6.dp));Chip(if(d.txt("source")=="TIPBOT")"BETANO CZ" else "BETANO",orange);Spacer(Modifier.weight(1f));Chip(if(final)"FINAL" else if(live)"LIVE · "+f.txt("minute")+"′" else if(scheduled)"PROGRAMAT" else "SCOR NECONFIRMAT",if(live||final)Green else Gold)}
                    SectionTitle(f.txt("league"),dateTime(kickoff))
                    TeamLine(f.txt("home"),if(live||final)f.txt("home_score").ifBlank{"—"} else "—",if(live)Green else White)
                    TeamLine(f.txt("away"),if(live||final)f.txt("away_score").ifBlank{"—"} else "—",if(live)Green else White)
                    if(live){LinearProgressIndicator(progress={(f.optInt("minute",0)/90f).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(4.dp),color=Green);Text("Actualizat "+dateTime(f.txt("live_utc"))+" · scor Superbet asociat",fontSize=10.sp,color=Soft)}
                    else if(final)Text("Rezultat confirmat · "+f.txt("score_source"),fontSize=10.sp,color=Soft)
                    else if(scheduled)Text("Start "+dateTime(kickoff),fontSize=11.sp,color=Soft)
                    else Text("Scor indisponibil sau neconfirmat",fontSize=11.sp,color=Soft)
                }}
                if(result!=null)item{VirtualReceipt(result,if(result.txt("score_status")=="LIVE")result else null,"CUTREMUR EXTREM · BETANO CZ",orange,result.txt("selection"),result.number("odds"),result.txt("result_status"),compact=true,allowSuperbet=false)}
                if(first!=null&&last!=null)item{PanelCard{
                    SectionTitle("Mișcarea cotelor 1X2",q.size.toString()+" capturi sursă")
                    ExtremeThresholdStrip(origin,current,millis(kickoff)>System.currentTimeMillis()&&millis(lastSeen)>0&&System.currentTimeMillis()-millis(lastSeen) in 0L..180000L,kickoff,orange)
                    OddsStrip(origin,current)
                    Text("Prima cotă sursă: "+dateTime(first.txt("captured_utc"))+" · ultima: "+dateTime(last.txt("captured_utc")),fontSize=10.sp,color=Soft)
                    if(history!=null){Text("Ultima reconfirmare: "+dateTime(lastSeen),fontSize=11.sp,color=if(System.currentTimeMillis()-millis(lastSeen) in 0L..180000L)Green else Gold);Text(history.optInt("total_accepted").toString()+" verificări acceptate · "+history.optInt("reconfirmations")+" puncte periodice păstrate",fontSize=10.sp,color=Soft)}
                    Text(if(d.txt("source")=="TIPBOT")"TipBot · cote Betano CZ observate, nu feed direct România" else "TotalCorner · cote istorice",fontSize=10.sp,color=Soft)
                }}
                item(key="betano-pro:"+selected){BetanoProChart(d,initialReplay)}
                item{PanelCard(Modifier.sportsTap{showHistory=!showHistory}){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Istoric sursă · "+raw.size+" capturi",fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text(if(showHistory)"⌃" else "⌄",color=orange)}}}
                if(showHistory)items(raw.asReversed()){r->PanelCard{Text("Timestamp sursă · "+dateTime(r.txt("source_time_raw").replace(" ","T")+"Z"),fontSize=11.sp,color=Soft);Text("Recepție · "+dateTime(r.txt("received_utc")),fontSize=10.sp,color=Soft);if(r.optInt("closed")==1)Chip("SUSPENDAT",Gold)else OddsStrip(origin,listOf("o1","ox","o2").map{r.number(it)},compact=true)}}

            }
        }else{
            item{Column(Modifier.padding(horizontal=3.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(if(page=="top3")"Mișcări de cote" else "Cutremur Extrem",fontSize=25.sp,fontWeight=FontWeight.Bold,color=White)
                Text("Betano · "+if(overview?.txt("source")=="TIPBOT")"CZ · TipBot · observații și simulări virtuale" else if(page=="top3")"TotalCorner · oferte eligibile" else "Detector −50% / +100% · inversare",fontSize=11.sp,color=Soft)
            }}
            item{Segments(listOf("Top 3","Cutremur Extrem"),if(page=="top3")"Top 3" else "Cutremur Extrem"){page=if(it=="Top 3")"top3" else "extrem"}}
            if(loading)item{LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp),color=tint)}
            if(error.isNotBlank())item{Text(error,color=Gold,fontSize=12.sp)}
            if(!active)item{PanelCard{Chip("TRIAL / OFFLINE · fără alerte",Gold);Text("Datele salvate sunt disponibile în arhivă. Feedul permanent nu este confirmat.",fontSize=11.sp,color=Soft);Text("Capturi D1: "+(overview?.optInt("captures")?:0),fontSize=11.sp,color=Soft)}}
            if(page=="top3"){
                item{
                    Segments(listOf("Extrem actual","Vârf Extrem","Inversări"),mode){mode=it;ranking=null;allRanks=false}
                    if(modeKey!="current")Segments(listOf("1h","3h","6h","12h","24h","48h"),hours){hours=it;ranking=null}
                    Segments(listOf("Active","Arhivă"),filter){filter=it;allRanks=false}
                    val coverage=currentRank?.optJSONObject("coverage")
                    Text("Betano · "+(coverage?.optInt("eligible")?:0)+" evaluate · "+(coverage?.optInt("reversed")?:0)+" inversări actuale",fontSize=11.sp,color=Soft)
                    Text(if(filter=="Arhivă")"Ultimele observații salvate · nu sunt cote live" else if(currentRank?.txt("source")=="TIPBOT")"Betano CZ · competiții "+(coverage?.optInt("competitions_scanned")?:0)+"/"+(coverage?.optInt("competitions")?:0)+" · praguri de la prima observație" else "Fără inversare confirmată = 0%",fontSize=10.sp,color=Soft)
                }
                if(rows.isEmpty()&&!loading)item{PanelCard{Text("Nicio observație eligibilă în acest filtru",color=Soft,fontSize=12.sp)}}
                if(rows.isNotEmpty())item(key="betano-rank:"+modeKey+":"+filter){RankPager(rows.take(3),{navigate(it)},"Betano")}
                if(rows.isNotEmpty())item{SmallAction(if(allRanks)"Ascunde lista completă" else "Toate meciurile · "+rows.size,Modifier.fillMaxWidth()){allRanks=!allRanks}}
                if(allRanks)itemsIndexed(rows){i,r->RankCard(r,i,{navigate(it)},"Betano")}
            }else{
                val allPoints=overview?.optJSONArray("points")?.objs().orEmpty()
                val activePoints=if(active)allPoints.filter{!it.optBoolean("archive_only",true)}else emptyList()
                val archivePoints=allPoints.filter{it.optBoolean("archive_only",true)||it.txt("status")=="VERIFICAT"}
                val points=when(tab){"Active"->activePoints;"Arhivă"->archivePoints;else->(activePoints+archivePoints).distinctBy{identity(it)}}
                val tickets=overview?.optJSONArray("paperTickets")?.objs().orEmpty()
                item{Performance(overview?.optJSONObject("performance"))}
                item{Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){DnaStat("Active",activePoints.size.toString(),Modifier.weight(1f),Green);DnaStat("Detecții",allPoints.size.toString(),Modifier.weight(1f),Soft)}}
                item{Segments(listOf("Toate","Active","Arhivă"),tab){tab=it}}
                if(tab!="Arhivă")item{ExtremeRadarPlot(activePoints,tickets,{navigate(it)})}
                if(tab!="Arhivă"&&tickets.isNotEmpty()){
                    item{SectionTitle("Bilete simulate",tickets.size.toString()+" · registru virtual")}
                    items(tickets.filter{r->when(tab){"Active"->r.txt("result_status")=="PENDING";"Arhivă"->r.txt("result_status")!="PENDING";else->true}},key={"betano-ticket:"+identity(it)}){r->VirtualReceipt(r,if(r.txt("score_status")=="LIVE")r else null,if(r.txt("source")=="TIPBOT")"CUTREMUR EXTREM · BETANO CZ" else "CUTREMUR EXTREM · BETANO",Gold,r.txt("selection"),r.number("odds"),r.txt("result_status"),compact=true,allowSuperbet=false){navigate(eventLink(r))}}
                }
                if(points.isEmpty())item{PanelCard{Text("Niciun meci în această secțiune",color=Soft,fontSize=13.sp)}}
                if(points.isNotEmpty())item{CompactMatchPager(points.take(3),"Detecții Betano"){r->OriginalSportCard(r){navigate(it)}}}
                if(points.size>3)items(points.drop(3),key={identity(it)}){r->OriginalSportCard(r){navigate(it)}}
                if(overview?.txt("source")=="TIPBOT")item{Text("Betano CZ · rezultate numai după confirmare · 40 lei virtuali · fără miză reală",fontSize=11.sp,color=Soft)}else if(overview?.optBoolean("alerts_enabled")!=true)item{Text("Alerte și simulări neactivate · feed de producție neconfirmat",fontSize=11.sp,color=Soft)}
            }
        }
    }
}


private const val DIRECT_BASE="https://sb-radar-system-pulse-v1.drix-beast-xray.workers.dev"
private fun directTime(ms:Long)=if(ms>0)dateTime(Instant.ofEpochMilli(ms).toString()) else "—"
private fun directQuote(a:JSONArray?,i:Int)=a?.optDouble(i)?.takeIf{it.isFinite()&&it>1.0}

@Composable private fun DirectHomeCard(provider:String,country:String,modifier:Modifier,onClick:()->Unit){
    Column(modifier.clip(R).background(providerBackground(provider)).border(1.dp,providerColor(provider).copy(alpha=.35f),R).sportsTap{onClick()}.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){ProviderIcon(provider);Text(provider,fontWeight=FontWeight.Bold,fontSize=16.sp,color=White)}
        Text(country+" · 1X2",fontSize=11.sp,color=Soft)
        Text("Top 3 · Radar  ›",fontSize=10.sp,color=providerColor(provider))
    }
}
@Composable private fun DirectFeedPanel(activity:MainActivity,token:String,provider:String,revision:Int){
    val source=provider.uppercase(Locale.ROOT)
    val color=providerColor(provider)
    var data by remember(provider){mutableStateOf<JSONObject?>(null)}
    var error by remember(provider){mutableStateOf("")}
    var expanded by remember(provider){mutableStateOf(false)}
    var selected by remember(provider){mutableStateOf("")}
    LaunchedEffect(token,provider,revision){
        if(token.isBlank()){error="Autorizare necesară";return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){
                try{val r=read("/v1/direct/overview",token,DIRECT_BASE);data=r.optJSONArray("sources")?.objs()?.firstOrNull{it.txt("source")==source};error=if(data==null)"Sursă indisponibilă" else ""}
                catch(e:CancellationException){throw e}catch(_:Exception){error="Date directe indisponibile · verifică conexiunea"}
                kotlinx.coroutines.delay(60000)
            }
        }
    }
    val rows=data?.optJSONArray("rows")?.objs().orEmpty()
    val shown=if(expanded)rows else rows.take(3)
    Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
        PanelCard{
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){ProviderIcon(provider);Text(provider,fontSize=22.sp,fontWeight=FontWeight.Bold,color=White)}
            Text("COLECTARE OBSERVAȚIONALĂ · REST",fontSize=10.sp,fontWeight=FontWeight.SemiBold,color=color)
            val receipt=data?.optLong("last_receipt_ms",0L)?:0L
            val age=System.currentTimeMillis()-receipt
            val live=error.isBlank()&&data?.optInt("collector_enabled")==1&&receipt>0&&age in 0L..900000L
            Text(if(live)"● Recepție recentă" else if(data==null)"Stare neconfirmată" else "Date vechi sau neconfirmate",fontSize=12.sp,color=if(live)Green else Gold)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                DnaStat("Înregistrate",data?.optInt("saved_count")?.toString()?:"—",Modifier.weight(1f),color)
                DnaStat("Ultimul lot",data?.optInt("observed_count")?.toString()?:"—",Modifier.weight(1f),color)
            }
            Text("Ultima recepție · "+directTime(receipt),fontSize=11.sp,color=Soft)
            Text(if(provider=="Nesine")"Fereastră 48h · clasament observațional, nu detecție confirmată." else "Ultimul lot rotativ · fusul orar al sursei nu este confirmat.",fontSize=11.sp,color=Soft)
            Text("PUSH și alerte Extrem: nevalidate",fontSize=11.sp,color=Gold)
            if(error.isNotBlank())Text(error,fontSize=11.sp,color=Gold)
            if(data==null&&error.isBlank())LinearProgressIndicator(Modifier.fillMaxWidth(),color=color)
        }
        Text(if(provider=="Nesine")"Top 3 observațional" else "Ultimele cote observate",fontSize=17.sp,fontWeight=FontWeight.Bold,color=White)
        if(rows.isEmpty()&&data!=null)PanelCard{Text("Nicio cotă disponibilă în ultima captură",fontSize=12.sp,color=Soft)}
        shown.forEach{r->
            val id=r.txt("event_id")+"|"+r.txt("market_id")+"|"+r.txt("kickoff_raw")
            key(id){
                DirectQuoteCard(r,provider,token,selected==id,{selected=if(selected==id)"" else id})
            }
        }
        if(rows.size>3)SmallAction(if(expanded)"Restrânge lista" else "Toate observațiile · "+rows.size,Modifier.fillMaxWidth()){expanded=!expanded}
    }
}
@Composable private fun DirectQuoteCard(r:JSONObject,provider:String,token:String,open:Boolean,toggle:()->Unit,openDetail:(()->Unit)?=null,showTeams:Boolean=true){
    val accent=providerColor(provider)
    var technical by remember(provider,r.txt("event_id"),r.optLong("kickoff_ms")){mutableStateOf(false)}
    val q=r.optJSONArray("odds")
    val first=r.optJSONArray("first_odds")
    PanelCard{
        if(showTeams)Row(Modifier.fillMaxWidth().sportsTap{if(openDetail!=null)openDetail() else toggle()},verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text(r.txt("league").ifBlank{"Fotbal"},fontSize=10.sp,color=Soft)
                Text(r.txt("home"),fontSize=20.sp,fontWeight=FontWeight.Bold,color=White)
                Text(r.txt("away"),fontSize=20.sp,fontWeight=FontWeight.Bold,color=White)
                val kick=r.optLong("kickoff_ms",0L)
                Text(if(kick>0)directTime(kick)+" · RO" else r.txt("kickoff_raw").replace("T"," ")+" · fus neconfirmat",fontSize=10.sp,color=Soft)
            }
            Text(if(openDetail!=null)"›" else if(open)"⌃" else "⌄",fontSize=24.sp,color=accent)
        }
        if(!showTeams)Text("Cote 1X2 · "+provider,fontSize=16.sp,fontWeight=FontWeight.Bold,color=White)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            listOf("1","X","2").forEachIndexed{i,label->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(providerBackground(provider).copy(alpha=.75f)).padding(9.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    Text(label,fontSize=10.sp,color=Soft)
                    Text(number(directQuote(q,i),2),fontSize=19.sp,fontWeight=FontWeight.Bold,color=accent)
                    Text("Prima "+number(directQuote(first,i),2),fontSize=10.sp,color=Soft)
                }
            }
        }
        val progress=r.optDouble("progress_observed",r.optDouble("progress")).takeIf{it.isFinite()}
        if(progress!=null){
            Text((if(r.txt("transport")=="REST_SNAPSHOT")"Progres verificat " else "Progres observat ")+number(progress,1)+"%",fontSize=11.sp,color=Soft)
            LinearProgressIndicator(progress={((progress/100).coerceIn(0.0,1.0)).toFloat()},modifier=Modifier.fillMaxWidth().height(4.dp),color=accent,trackColor=providerBackground(provider))
        }
        if(r.txt("ranking_version")=="INVERSION_V4_NATIVE")r.number("inversion_amplitude_pp")?.let{amplitude->
            Text("Amplitudine la vârf · "+number(amplitude,2)+" pp · "+directTime(r.optLong("peak_ms")),fontSize=11.sp,color=Soft)
            r.number("peak_progress")?.let{v->Text("Progres la vârf · "+number(v,1)+"%",fontSize=11.sp,color=Soft)}
        }
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).sportsTap{technical=!technical},verticalAlignment=Alignment.CenterVertically){Text(if(r.txt("price_status")=="PUSH_PROVISIONAL")"Cote observate · detalii" else "Detalii cote și actualizare",fontSize=12.sp,color=Soft,modifier=Modifier.weight(1f));Text(if(technical)"⌃" else "⌄",color=Soft)}
        AnimatedVisibility(technical){Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text("Ultima recepție: "+directTime(r.optLong("observed_ms",0L)),fontSize=11.sp,color=Soft)
            r.optJSONObject("push_reconciled")?.let{proof->Text("PUSH "+directTime(proof.optLong("received_ms"))+" · confirmat REST "+directTime(proof.optLong("confirmed_ms")),fontSize=11.sp,color=Soft)}
            Text("Ultima schimbare: "+directTime(r.optLong("last_change_ms",0L))+" · "+directVerifiedLabel(r),fontSize=11.sp,color=Soft)
        }}
        AnimatedVisibility(open){DirectQuoteHistory(r,provider,token)}
    }
}
@Composable private fun DirectQuoteHistory(r:JSONObject,provider:String,token:String){
    var points by remember{mutableStateOf<List<JSONObject>>(emptyList())}
    var error by remember{mutableStateOf("")}
    var loaded by remember{mutableStateOf(false)}
    LaunchedEffect(token,r.txt("source"),r.txt("event_id"),r.txt("market_id"),r.txt("kickoff_raw"),r.optLong("last_change_ms")){
        loaded=false
        try{
            val p="/v1/direct/history?source="+Uri.encode(r.txt("source"))+"&event_id="+Uri.encode(r.txt("event_id"))+"&market_id="+Uri.encode(r.txt("market_id"))+"&kickoff_raw="+Uri.encode(r.txt("kickoff_raw"))
            val history=read(p,token,DIRECT_BASE)
            if(!history.optBoolean("ok")){points=emptyList();error="Istoric nativ indisponibil"}else{points=history.optJSONArray("rows")?.objs().orEmpty();error=if(history.txt("history_mode")=="LEGACY_OFFICIAL_ARCHIVE")"Arhivă oficială istorică" else ""}
        }catch(e:CancellationException){throw e}catch(_:Exception){points=emptyList();error="Istoric indisponibil"}
        finally{loaded=true}
    }
    Column(Modifier.fillMaxWidth().padding(top=8.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
        Text("Evoluția cotelor",fontSize=15.sp,fontWeight=FontWeight.Bold,color=White)
        if(!loaded)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error.isNotBlank())Text(error,fontSize=11.sp,color=Gold)
        if(loaded&&points.size<2&&error.isBlank())Text("O singură observație sau istoric insuficient.",fontSize=11.sp,color=Soft)
        if(points.size>=2){
            val colors=listOf(providerColor(provider),Color(0xFFBCC7D5),Color(0xFF60A5FA))
            val values=points.flatMap{p->(0..2).mapNotNull{directQuote(p.optJSONArray("odds"),it)}}
            if(values.isNotEmpty()){
                val lo=values.minOrNull()?:1.0;val hi=values.maxOrNull()?:2.0
                val range=(hi-lo).coerceAtLeast(.1)
                val start=points.first().optLong("received_ms");val end=points.last().optLong("received_ms")
                val span=(end-start).coerceAtLeast(1L).toDouble()
                Canvas(Modifier.fillMaxWidth().height(196.dp).semantics{contentDescription="Graficul cotelor 1 X 2, "+points.size+" observații"}.clip(RoundedCornerShape(12.dp)).background(SportsVisual.segment).padding(8.dp)){
                    val left=34.dp.toPx();val plotW=(size.width-left).coerceAtLeast(1f)
                    val axis=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=0xffb7c4d4.toInt();textSize=10.sp.toPx()}
                    for(j in 0..3){val y=(size.height-12.dp.toPx())*j/3f+6.dp.toPx();drawLine(Color.White.copy(alpha=.10f),Offset(left,y),Offset(size.width,y),1.dp.toPx());drawContext.canvas.nativeCanvas.drawText(number(lo+range*(1-j/3.0),2),0f,y+3.dp.toPx(),axis)}
                    for(i in 0..2){
                        var prev:Offset?=null
                        points.forEach{p->
                            val v=directQuote(p.optJSONArray("odds"),i)
                            if(v!=null){val at=Offset(left+(((p.optLong("received_ms")-start)/span).coerceIn(0.0,1.0)*plotW).toFloat(),(6.dp.toPx()+(size.height-12.dp.toPx())*(1f-((v-lo)/range).coerceIn(0.0,1.0).toFloat())))
                                prev?.let{drawLine(colors[i],it,at,2.dp.toPx(),cap=StrokeCap.Round)}
                                drawCircle(colors[i],2.dp.toPx(),at);prev=at
                            }else prev=null
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(directTime(start),fontSize=9.sp,color=Soft);Text(directTime(end),fontSize=9.sp,color=Soft)}
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){listOf("1","X","2").forEachIndexed{i,label->Text("● "+label,color=colors[i],fontSize=12.sp)}}
                Text(points.size.toString()+" observații · "+number(lo,2)+"–"+number(hi,2),fontSize=10.sp,color=Soft)
                val pushCount=points.count{it.optString("transport").startsWith("WS_")||it.optString("transport").startsWith("SSE_")}
                if(pushCount>0)Text("PUSH: "+pushCount+" · REST: "+(points.size-pushCount)+" · observații PUSH pot fi provizorii",fontSize=10.sp,color=Soft)
            }
        }
    }
}


private fun directVerifiedLabel(r:JSONObject):String=when{r.optString("price_status")=="PUSH_PROVISIONAL"&&r.optString("transport").startsWith("WS_")->"WS · provizoriu";r.optString("price_status")=="PUSH_PROVISIONAL"&&r.optString("transport").startsWith("SSE_")->"SSE · provizoriu";else->when(r.optJSONObject("push_reconciled")?.optString("transport")){"WEBSOCKET_REST_CONFIRMED"->"WS + REST";"SSE_REST_CONFIRMED"->"SSE + REST";else->"REST"}}
private fun directSourceLabel(r:JSONObject?):String=if(r?.optString("push_promotion_mode")=="REST_CORROBORATED_ONLY") when(r?.optString("push_transport")){"WEBSOCKET"->"WS + REST";"SSE"->"SSE + REST";else->"REST"} else "REST"
private fun directProvider(s:String)=when(s){"NESINE"->"Nesine";"ELITBET"->"ElitBet";else->"Superbet"}
private fun directHistoryRow(r:JSONObject):JSONObject {
    val copy=JSONObject(r.toString())
    if(copy.txt("kickoff_raw").isBlank()){
        val ms=copy.optLong("kickoff_ms")
        if(ms>0)copy.put("kickoff_raw",if(copy.txt("source")=="NESINE")ms.toString() else Instant.ofEpochMilli(ms).toString().removeSuffix("Z"))
    }
    if(!copy.has("progress_observed")&&copy.has("progress"))copy.put("progress_observed",copy.optDouble("progress"))
    return copy
}
@Composable private fun DirectPipelinePanel(activity:MainActivity,token:String,provider:String,revision:Int,extrem:Boolean,focus:String,openMatch:(String)->Unit){
    val source=provider.uppercase(Locale.ROOT);val accent=providerColor(provider)
    var data by remember(provider,extrem){mutableStateOf<JSONObject?>(null)}
    var receipt by remember(provider,extrem){mutableLongStateOf(0L)}
    var network by remember(provider,extrem){mutableLongStateOf(-1L)}
    var error by remember(provider,extrem){mutableStateOf("")}
    var expanded by remember(provider,extrem){mutableStateOf(false)}
    var technicalOpen by remember(provider,extrem){mutableStateOf(false)}
    var selected by remember(provider,extrem,focus){mutableStateOf(focus)}
    var filter by remember(provider){mutableStateOf("Active")}
    LaunchedEffect(token,provider,revision){
        if(token.isBlank()){error="Autorizare necesară";return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){
                try{val root=read("/v1/direct/pipeline",token,DIRECT_BASE);data=root.optJSONArray("sources")?.objs()?.firstOrNull{it.txt("source")==source};data?.put("native_inventory",root.optJSONObject("provider_inventory")?.optJSONArray("sources")?.objs()?.firstOrNull{it.txt("source")==source}?:JSONObject());data?.put("elitbet_coverage",root.optJSONObject("provider_inventory")?.optJSONObject("elitbet_coverage")?:JSONObject());receipt=root.optLong("_local_received_elapsed_ms");network=root.optLong("_local_fetch_parse_ms",-1L);error=if(data==null)"Sursă indisponibilă" else ""}
                catch(e:CancellationException){throw e}catch(_:Exception){error="Date indisponibile · verifică conexiunea"}
                kotlinx.coroutines.delay(30000)
            }
        }
    }
    val rankReady=error.isBlank()&&data?.optBoolean("native_rank_verified")==true
    val rows=if(rankReady)data?.optJSONArray("rows")?.objs().orEmpty().filter{DirectRadarNotifier.nativeIdentity(it,source)} else emptyList()
    val top=if(rankReady)data?.optJSONArray("top3")?.objs().orEmpty().filter{DirectRadarNotifier.rankOK(it,source)} else emptyList()
    val hits=data?.optJSONArray("detections")?.objs().orEmpty()
    val active=hits.filter{it.txt("settlement")=="PENDING"&&DirectRadarNotifier.nativeIdentity(it,source)}
    fun route(r:JSONObject)=directMatchRoute(provider,r)
    LaunchedEffect(focus, data){if(focus.isNotBlank()){val candidates=(hits+rows).filter{it.txt("event_id")==focus}.distinctBy{it.optLong("kickoff_ms")};if(candidates.size==1)openMatch(route(candidates.first()))}}
    val shown=if(extrem){if(filter=="Active")active else hits.filter{it.txt("settlement")!="PENDING"}}else emptyList()
    Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
        PanelCard{
            val last=data?.optLong("last_processed_ms",0L)?:0L
            val fresh=rankReady&&last>0&&System.currentTimeMillis()-last in 0L..360000L
            val cov=data?.optJSONObject("native_inventory")
            Row(Modifier.fillMaxWidth().sportsTap{technicalOpen=!technicalOpen},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                ProviderIcon(provider)
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    Text(provider,fontSize=16.sp,fontWeight=FontWeight.Bold,color=White)
                    Text(if(fresh)"● Date disponibile · "+(data?.optInt("ranked_count")?:0)+" meciuri" else "● Date neconfirmate",fontSize=12.sp,color=if(fresh)Green else Gold)
                }
                Text(if(data==null)"—" else active.size.toString()+" active",fontSize=12.sp,color=accent)
                Text(if(technicalOpen)"⌃" else "⌄",color=Soft)
            }
            AnimatedVisibility(technicalOpen){Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
                Text("Ultima procesare: "+directTime(last)+" · "+directSourceLabel(data),fontSize=11.sp,color=Soft)
                Text(if(data?.optString("push_promotion_mode")=="REST_CORROBORATED_ONLY")"PUSH confirmat numai prin REST · "+(data?.optInt("push_reconciled_count")?:0)+" cote curente" else "Detector REST · subset verificat",fontSize=11.sp,color=Soft)
                if(cov!=null&&cov.has("local_valid"))Text((if(cov.txt("scope")=="ROTATING_BATCH")"Lot rotativ: " else "Fereastră 48h: ")+cov.optInt("local_valid")+"/"+cov.optInt("in_window")+" identități native",fontSize=11.sp,color=Soft)
                Text("Praguri: −50% / +100% · inversare sau amplificare",fontSize=11.sp,color=Gold)
            }}
            if(error.isNotBlank())Text(error,fontSize=11.sp,color=Gold)
            if(data==null&&error.isBlank())LinearProgressIndicator(Modifier.fillMaxWidth(),color=accent)
        }
         if(extrem){
            Segments(listOf("Active","Arhivă"),filter){filter=it}
            if(filter=="Active")DirectExtremeRadar(active,provider,error.isBlank()&&data?.txt("status")=="REST_VERIFIED_SUBSET"&&System.currentTimeMillis()-(data?.optLong("last_processed_ms")?:0L) in 0L..360000L){openMatch(route(it))}
            Text(if(filter=="Active")"Detecții active · bilete virtuale" else "Arhivă · rezultate verificate",fontSize=17.sp,fontWeight=FontWeight.Bold,color=White)
        }else Text("Top 3 · identitate verificată",fontSize=17.sp,fontWeight=FontWeight.Bold,color=White)
        if(!extrem&&top.isNotEmpty())DirectTopPager(top,provider,token,openMatch,if(error.isBlank())receipt else 0L,network)
        if((if(extrem)shown.isEmpty() else top.isEmpty())&&data!=null)PanelCard{Text(if(extrem)"Nicio detecție în acest filtru" else "Nicio observație verificată și recentă",fontSize=12.sp,color=Soft)}
        shown.forEach{r->
            val id=r.txt("event_id")
            key(r.txt("source")+":"+id+":"+r.optLong("kickoff_ms")){
                if(extrem)PanelCard{
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(ExtremeKind.label(r)+" · "+directVerifiedLabel(r),fontSize=11.sp,color=accent,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text(statusLabel(r.txt("settlement")),color=if(r.txt("settlement")=="WIN")Green else if(r.txt("settlement")=="LOSS")Red else Gold,fontSize=12.sp)}
                    Text("Detectat · "+directTime(r.optLong("detected_ms")),fontSize=10.sp,color=Soft)
                    Text("Scădere "+number(r.number("drop"),1)+"% · creștere "+number(r.number("rise"),1)+"%",fontSize=12.sp,color=White)
                    Text("Cotă la detecție · "+number(r.number("odds_at_detection"),2),fontSize=11.sp,color=Soft)
                    val result=r.optJSONObject("result")?.optJSONArray("score")
                    val live=r.optJSONObject("live");val score=live?.optJSONArray("score");val seen=live?.optLong("observed_ms")?:0L
                    if(result!=null&&result.length()==2&&result.optInt(0,-1)>=0&&result.optInt(1,-1)>=0)Text("Final verificat · "+result.optInt(0)+" – "+result.optInt(1),color=White,fontSize=14.sp)
                    else if(r.txt("settlement")=="PENDING"&&score!=null&&score.length()==2&&score.optInt(0,-1)>=0&&score.optInt(1,-1)>=0&&System.currentTimeMillis()-seen in 0L..120000L)Text("LIVE · "+score.optInt(0)+" – "+score.optInt(1)+" · "+live?.txt("minute").orEmpty()+"′ · Superbet asociat",fontSize=14.sp,color=Green)
                    else if(r.optLong("kickoff_ms")<=System.currentTimeMillis())Text("Scor live neconfirmat",fontSize=11.sp,color=Gold)
                }
                DirectQuoteCard(directHistoryRow(r),provider,token,false,{}, {openMatch(route(r))})
            }
        }
        if(!extrem&&rows.size>3){
            SmallAction(if(expanded)"Restrânge lista" else "Toate meciurile · "+rows.size,Modifier.fillMaxWidth()){expanded=!expanded}
            if(expanded){rows.filter{r->top.none{route(it)==route(r)}}.forEach{r->key(route(r)){
                PanelCard(Modifier.sportsTap{openMatch(route(r))}){Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(r.txt("home")+" – "+r.txt("away"),fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=White);Text(directTime(r.optLong("kickoff_ms")),fontSize=11.sp,color=Soft)}
                    Text((r.number("progress_observed")?:r.number("progress"))?.let{number(it,1)+"%"}?:"—",fontSize=17.sp,fontWeight=FontWeight.Bold,color=accent);Text("›",fontSize=20.sp,color=Soft)
                }}
            }}}
        }
    }
}
@Composable private fun DirectTopPager(rows:List<JSONObject>,provider:String,token:String,openMatch:(String)->Unit,receipt:Long,network:Long){
    if(rows.isEmpty())return
    val accent=providerColor(provider)
    val pager=rememberPagerState(pageCount={rows.size})
    val scope=rememberCoroutineScope()
    LaunchedEffect(rows.size){if(pager.currentPage>=rows.size)pager.scrollToPage(rows.lastIndex)}
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth().padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
            Text("TOP "+rows.size+" · Glisează între meciuri",fontSize=11.sp,color=Soft,modifier=Modifier.weight(1f))
            Text((pager.currentPage+1).toString()+" / "+rows.size,fontSize=11.sp,color=accent,fontWeight=FontWeight.Bold)
        }
        HorizontalPager(state=pager,modifier=Modifier.fillMaxWidth(),pageSpacing=10.dp,contentPadding=PaddingValues(end=if(rows.size>1)12.dp else 0.dp),verticalAlignment=Alignment.Top,key={i->directMatchRoute(provider,rows[i])}){i->
            val r=rows[i]
            val q=r.optJSONArray("odds")
            val first=r.optJSONArray("first_odds")
            val probe=displayProbeModifier(provider.uppercase(Locale.ROOT),r.txt("event_id"),r.optLong("kickoff_ms"),r.optLong("last_change_ms"),(0..2).map{directQuote(q,it)},receipt,network,token,pager.currentPage==i)
            Box(probe.fillMaxWidth()){
            UnifiedTopMatch(provider,i+1,r.txt("home"),r.txt("away"),r.txt("league"),directTime(r.optLong("kickoff_ms"))+" · RO",(0..2).map{directQuote(first,it)},(0..2).map{directQuote(q,it)},r.number("progress_observed")?:r.number("progress"),"Progres către Cutremur",directTime(r.optLong("observed_ms")),directTime(r.optLong("last_change_ms")),(if(r.optBoolean("inverted"))"Inversare observată · " else "Inversare neconfirmată · ")+directVerifiedLabel(r),{openMatch(directMatchRoute(provider,r))})
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
            rows.indices.forEach{i->Box(Modifier.padding(2.dp).clip(RoundedCornerShape(12.dp)).sportsTap{scope.launch{pager.animateScrollToPage(i)}}.padding(9.dp)){Box(Modifier.size(if(i==pager.currentPage)20.dp else 7.dp,6.dp).clip(RoundedCornerShape(6.dp)).background(if(i==pager.currentPage)accent else Soft.copy(alpha=.35f)))}}
        }
    }
}
private fun directMatchRoute(provider:String,r:JSONObject)="direct-match:"+provider+":"+r.txt("event_id")+":"+r.optLong("kickoff_ms")
@Composable private fun DirectExtremeRadar(hits:List<JSONObject>,provider:String,scanActive:Boolean,onPick:(JSONObject)->Unit){
    val points=hits.filter{it.optLong("detected_ms")>0&&it.optLong("kickoff_ms")>0&&it.number("drop")!=null&&it.number("rise")!=null}.map{r->
        JSONObject(r.toString()).put("detected_utc",Instant.ofEpochMilli(r.optLong("detected_ms")).toString()).put("kickoff_utc",Instant.ofEpochMilli(r.optLong("kickoff_ms")).toString()).put("fixture",r.txt("home")+" – "+r.txt("away")).put("status","ACTIV")
    }
    ExtremeRadarPlot(points,points,{},provider=provider,openPoint=onPick,scanActive=scanActive)
}
@Composable private fun DirectMatchPage(activity:MainActivity,token:String,route:String,back:()->Unit){
    val parts=route.split(":")
    val provider=parts.getOrNull(1).orEmpty()
    val id=parts.getOrNull(2).orEmpty()
    val kickoff=parts.getOrNull(3)?.toLongOrNull()?:0L
    var data by remember(route){mutableStateOf<JSONObject?>(null)}
    var error by remember(route){mutableStateOf("")}
    var revision by remember{mutableIntStateOf(0)}
    val localScores=receiptLiveRows(activity)
    LaunchedEffect(route,token,revision){
        if(provider !in listOf("Nesine","ElitBet")||!id.matches(Regex("[0-9]{1,16}"))||kickoff<=0||token.isBlank()){error="Identitate sau sesiune indisponibilă";return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){
                try{
                    val root=read("/v1/direct/match?source="+provider.uppercase(Locale.ROOT)+"&event_id="+id+"&kickoff_ms="+kickoff,token,DIRECT_BASE)
                    val match=root.optJSONObject("match")
                    if(root.optBoolean("ok")&&match!=null&&match.txt("event_id")==id&&match.optLong("kickoff_ms")==kickoff&&match.txt("source")==provider.uppercase(Locale.ROOT)&&(DirectRadarNotifier.nativeIdentity(match,provider.uppercase(Locale.ROOT))||root.txt("archive_mode")=="LEGACY_OFFICIAL_ARCHIVE")){data=match;error=""}else{data=null;error="Identitate nativă neconfirmată"}
                }catch(e:CancellationException){throw e}catch(_:Exception){error="Sincronizare indisponibilă · datele afișate pot fi vechi"}
                kotlinx.coroutines.delay(30000)
            }
        }
    }
    Column(Modifier.fillMaxSize().background(SportsVisual.backdrop(providerBackground(provider))).padding(12.dp)){
        SectionBar("FIȘĂ MECI",back,{revision++},providerColor(provider))
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){ProviderIcon(provider);Spacer(Modifier.width(8.dp));Text(provider+" · 1X2",fontSize=18.sp,fontWeight=FontWeight.Bold,color=White)}
            if(error.isNotBlank())Text(error,color=Gold,fontSize=11.sp)
            val r=data
            if(r==null){if(error.isBlank())LinearProgressIndicator(Modifier.fillMaxWidth(),color=providerColor(provider))}
            else{
                val final=r.optJSONObject("result")?.optJSONArray("score")
                val serverLive=r.optJSONObject("live");val serverScore=serverLive?.optJSONArray("score");val serverSeen=serverLive?.optLong("observed_ms")?:0L
                val live=localScores.filter{r.txt("identity_contract")!="PROVIDER_NATIVE_V1"&&r.optLong("sb_event_id")>0&&it.txt("event_id")==r.txt("sb_event_id")&&millis(it.txt("kickoff_utc"))==kickoff&&SmartRadar.live(it)}.maxByOrNull{millis(it.txt("live_utc"))}
                val finalValid=final!=null&&final.length()==2&&final.optInt(0,-1)>=0&&final.optInt(1,-1)>=0
                val serverValid=serverScore!=null&&serverScore.length()==2&&serverScore.optInt(0,-1)>=0&&serverScore.optInt(1,-1)>=0&&System.currentTimeMillis()-serverSeen in 0L..120000L
                val terminal=r.txt("settlement") in listOf("WIN","LOSS","VOID")
                val localValid=live!=null&&!terminal&&live.optInt("home_score",-1)>=0&&live.optInt("away_score",-1)>=0
                val scoreHome=when{finalValid->final?.optInt(0).toString();terminal->null;serverValid->serverScore?.optInt(0).toString();localValid->live?.optInt("home_score").toString();else->null}
                val scoreAway=when{finalValid->final?.optInt(1).toString();terminal->null;serverValid->serverScore?.optInt(1).toString();localValid->live?.optInt("away_score").toString();else->null}
                val phase=when{finalValid->"FINAL";r.txt("settlement")=="VOID"->"ANULAT";terminal->"DECONTAT";serverValid->if(serverLive?.txt("period")=="HT")"PAUZĂ" else "LIVE "+serverLive?.txt("minute").orEmpty()+"′";localValid->if(live?.txt("period")=="HT")"PAUZĂ" else "LIVE "+live?.txt("minute").orEmpty()+"′";kickoff>System.currentTimeMillis()->"PROGRAMAT";else->"NECONFIRMAT"}
                SportsMatchHero(r.txt("league"),directTime(kickoff),r.txt("home"),r.txt("away"),scoreHome,scoreAway,phase,!terminal&&(serverValid||localValid),if(finalValid)"Scor final verificat" else if(!terminal&&(serverValid||localValid))if(r.txt("identity_contract")=="PROVIDER_NATIVE_V1")"Scor nativ · cote "+provider else "Scor Superbet asociat · cote "+provider else "Cote "+provider+" · "+directVerifiedLabel(r),providerBackground(provider).copy(alpha=.72f),SportsVisual.panelEnd){
                    if(r.optLong("detected_ms")>0){HorizontalDivider(color=Color.White.copy(alpha=.10f));Text(ExtremeKind.label(r)+" · "+directTime(r.optLong("detected_ms")),fontSize=12.sp,color=providerColor(provider));Text("Cotă la detecție "+number(r.number("odds_at_detection"),2),fontSize=12.sp,color=White);Text(statusLabel(r.txt("settlement")),fontSize=12.sp,color=when(r.txt("settlement")){"WIN"->Green;"LOSS"->Red;else->Gold})}
                }
                val review=r.optJSONObject("settlement_review")
                if(review!=null&&r.txt("settlement")=="PENDING"&&kickoff<System.currentTimeMillis())Text("Decontare în verificare · "+review.txt("detail"),fontSize=11.sp,color=Gold)
                if(!r.optBoolean("observation_fresh")&&r.optLong("detected_ms")<=0)Text("Ultima cotă verificată · "+directTime(r.optLong("observed_ms"))+" · date istorice",fontSize=11.sp,color=Gold)
                DirectQuoteCard(directHistoryRow(r),provider,token,true,{},showTeams=false)
                if(r.txt("identity_contract")=="PROVIDER_NATIVE_V1")Text("Identitate nativă verificată · "+provider+" · "+directVerifiedLabel(r),fontSize=10.sp,color=Soft) else if(r.txt("archive_mode")=="LEGACY_OFFICIAL_ARCHIVE")Text("Arhivă oficială istorică · asociere veche",fontSize=10.sp,color=Soft)
            }
        }
    }
}
private fun peekProviders(r:JSONObject,now:Long):List<JSONObject>{
    val all=r.optJSONArray("providers")?.objs().orEmpty()
    return listOf("SUPERBET","NESINE","ELITBET").mapNotNull{source->
        all.filter{p->p.txt("source")==source&&p.optLong("observed_ms")>0&&now-p.optLong("observed_ms") in -5000L..(if(source=="SUPERBET")180000L else 360000L)&&(0..2).all{directQuote(p.optJSONArray("odds"),it)!=null}}.singleOrNull()
    }
}
private fun peekRank(p:JSONObject)=p.optInt("rank",0) in 1..3
private fun peekClock(ms:Long)=if(ms>0)clock(Instant.ofEpochMilli(ms).toString()).take(5) else "—"
@Composable private fun DirectSneakPeek(root:JSONObject?,err:Boolean,navigate:(String)->Unit,selectPage:(String)->Unit){
    var open by remember{mutableStateOf(false)}
    val now=System.currentTimeMillis()
    val current=!err&&root!=null&&now-root.optLong("now_ms") in -5000L..180000L
    val pairs=if(current)root?.optJSONArray("pairs")?.objs().orEmpty().filter{r->
        val p=peekProviders(r,now)
        r.optLong("kickoff_ms")>now&&p.size>=2&&p.any{peekRank(it)}
    }.sortedWith(compareByDescending<JSONObject>{r->peekProviders(r,now).count{peekRank(it)}}.thenByDescending{r->peekProviders(r,now).size}.thenBy{it.optLong("kickoff_ms")}) else emptyList()
    val common=pairs.count{r->peekProviders(r,now).count{peekRank(it)}>=2}
    val accent=Color(0xFF79C5EE)
    PanelCard{
        Row(Modifier.fillMaxWidth().sportsTap{open=!open}.heightIn(min=42.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text("Sneak Peek",fontSize=16.sp,fontWeight=FontWeight.Bold,color=White)
                Text(if(err||root!=null&&!current)"Date neconfirmate" else if(root==null)"Sincronizare" else common.toString()+" comune Top 3 · "+pairs.size+" meciuri",fontSize=11.sp,color=if(current&&common>0)Green else Soft)
            }
            ProviderIcon("Superbet");ProviderIcon("Nesine");ProviderIcon("ElitBet")
            if(current&&common>0)Chip(common.toString()+" comune",Green)
            Text(if(open)"⌃" else "⌄",fontSize=17.sp,color=Soft)
        }
        AnimatedVisibility(open){
            if(pairs.isEmpty()){
                Text(if(current)"Nicio comparație recentă verificată" else "Sincronizare indisponibilă",fontSize=11.sp,color=Soft,modifier=Modifier.padding(vertical=8.dp))
            }else{
                val pager=rememberPagerState(pageCount={pairs.size})
                val scope=rememberCoroutineScope()
                LaunchedEffect(pairs.size){if(pager.currentPage>=pairs.size)pager.scrollToPage(pairs.lastIndex)}
                Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
                    HorizontalPager(state=pager,modifier=Modifier.fillMaxWidth(),pageSpacing=8.dp,verticalAlignment=Alignment.Top,key={i->pairs[i].txt("sb_event_id")+":"+pairs[i].optLong("kickoff_ms")}){i->
                        val r=pairs[i]
                        val providers=peekProviders(r,now)
                        val shared=providers.count{peekRank(it)}>=2
                        var technical by remember(r.txt("sb_event_id"),r.optLong("kickoff_ms")){mutableStateOf(false)}
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Color(0xFF101D2A)).border(1.dp,if(shared)Green.copy(alpha=.38f) else Color.White.copy(alpha=.08f),RoundedCornerShape(15.dp)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                Text(directTime(r.optLong("kickoff_ms")),fontSize=10.sp,color=Soft,modifier=Modifier.weight(1f))
                                Text(if(shared)"COMUN TOP 3" else providers.size.toString()+"/3 OPERATORI",fontSize=9.sp,fontWeight=FontWeight.Bold,color=if(shared)Green else accent)
                            }
                            Column(verticalArrangement=Arrangement.spacedBy(2.dp)){
                                Text(r.txt("home"),fontSize=17.sp,fontWeight=FontWeight.Bold,color=White)
                                Text(r.txt("away"),fontSize=17.sp,fontWeight=FontWeight.Bold,color=White)
                            }
                            HorizontalDivider(color=Color.White.copy(alpha=.08f))
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                Text("Operator",fontSize=10.sp,color=Soft,modifier=Modifier.weight(1.7f))
                                listOf("1","X","2").forEach{label->Text(label,fontSize=10.sp,fontWeight=FontWeight.Bold,color=Soft,modifier=Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center)}
                            }
                            providers.forEach{p->
                                val name=directProvider(p.txt("source"))
                                val tint=providerColor(name)
                                val odds=p.optJSONArray("odds")
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).sportsTap{
                                    if(name=="Superbet"){navigate(eventLink(JSONObject().put("event_id",r.txt("sb_event_id")).put("sb_event_id",r.txt("sb_event_id")).put("kickoff_utc",Instant.ofEpochMilli(r.optLong("kickoff_ms")).toString())))}
                                    else if(p.txt("event_id").matches(Regex("[0-9]{1,16}"))){selectPage("direct-match:"+name+":"+p.txt("event_id")+":"+r.optLong("kickoff_ms"))}
                                },verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                    Row(Modifier.weight(1.7f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                        ProviderIcon(name)
                                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(1.dp)){
                                            Text(name,fontSize=10.sp,fontWeight=FontWeight.SemiBold,color=tint,maxLines=1)
                                            Text(if(p.txt("price_status")=="PUSH_PROVISIONAL")"Observată" else if(peekRank(p))"TOP "+p.optInt("rank") else peekClock(p.optLong("observed_ms")),fontSize=10.sp,color=if(peekRank(p))tint else Soft)
                                        }
                                    }
                                    (0..2).forEach{j->
                                        Box(Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(tint.copy(alpha=.09f)).heightIn(min=35.dp),contentAlignment=Alignment.Center){
                                            Text(number(directQuote(odds,j),2),fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=White)
                                        }
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth().sportsTap{technical=!technical}.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
                                Text("Detalii actualizare",fontSize=12.sp,color=Soft,modifier=Modifier.weight(1f))
                                Text(if(technical)"⌃" else "⌄",fontSize=13.sp,color=Soft)
                            }
                            AnimatedVisibility(technical){
                                Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
                                    providers.forEach{p->Text(directProvider(p.txt("source"))+" · recepție "+directTime(p.optLong("observed_ms"))+" · schimbare "+directTime(p.optLong("last_change_ms")),fontSize=10.sp,color=Soft)}
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        SmallAction("‹",Modifier.width(38.dp)){if(pager.currentPage>0)scope.launch{pager.animateScrollToPage(pager.currentPage-1)}}
                        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                            Text((pager.currentPage+1).coerceAtMost(pairs.size).toString()+" / "+pairs.size+" · Glisează",fontSize=11.sp,color=Soft)
                            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                pairs.indices.take(9).forEach{j->Box(Modifier.padding(top=4.dp).size(if(j==pager.currentPage)14.dp else 5.dp,5.dp).clip(RoundedCornerShape(4.dp)).background(if(j==pager.currentPage)accent else Soft.copy(alpha=.35f)))}
                            }
                        }
                        SmallAction("›",Modifier.width(38.dp)){if(pager.currentPage<pairs.lastIndex)scope.launch{pager.animateScrollToPage(pager.currentPage+1)}}
                    }
                }
            }
        }
    }
}


private data class IntelligencePair(val source:String,val target:String,val same:Int,val opposite:Int,val flat:Int,val simultaneous:Int,val uncertain:Int){
    val eligible:Int get()=same+opposite+flat
    val total:Int get()=eligible+simultaneous+uncertain
}
@Composable private fun IntelligenceTab(label:String,active:Boolean,modifier:Modifier=Modifier,onClick:()->Unit){
    Box(modifier.heightIn(min=44.dp).clip(RoundedCornerShape(10.dp)).background(if(active)Color(0xFF25485B) else Color(0xFF162431)).border(1.dp,if(active)Green.copy(alpha=.65f) else Color.Transparent,RoundedCornerShape(10.dp)).sportsTap{onClick()}.padding(horizontal=4.dp,vertical=8.dp),contentAlignment=Alignment.Center){
        Text(label,fontSize=11.sp,fontWeight=if(active)FontWeight.Bold else FontWeight.Medium,color=if(active)Green else Soft,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    }
}
@Composable private fun IntelligenceBar(same:Int,opposite:Int,flat:Int){
    val total=same+opposite+flat
    Row(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF233443))){
        if(total>0){
            if(same>0)Box(Modifier.weight(same.toFloat()).fillMaxHeight().background(Green))
            if(opposite>0)Box(Modifier.weight(opposite.toFloat()).fillMaxHeight().background(Red))
            if(flat>0)Box(Modifier.weight(flat.toFloat()).fillMaxHeight().background(Color(0xFF8293A5)))
        }
    }
}
@Composable private fun IntelligenceTiming(timing:JSONObject?){
    var window by remember{mutableStateOf(5)}
    var expanded by remember{mutableStateOf("")}
    val groups=timing?.optJSONArray("groups")?.objs().orEmpty()
    val ok=timing?.txt("status")=="OK"
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("Apropierea în timp a capturilor PUSH",fontSize=12.sp,fontWeight=FontWeight.Bold,color=White)
        Text(if(ok)"${timing?.optInt("direct_points")?:0} capturi WS/SSE externe · ${timing?.optInt("sb_points")?:0} capturi SSE Superbet" else "Date de recepție încă indisponibile",fontSize=11.sp,color=Soft)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            listOf(1,5,15,30,60).forEach{sec->IntelligenceTab("${sec}s",window==sec,Modifier.weight(1f)){window=sec;expanded=""}}
        }
        groups.forEach{p->
            val a=p.txt("source");val b=p.txt("target");val id=a+"|"+b
            val n=p.optInt("paired_count")
            val within=p.optJSONArray("windows")?.objs()?.firstOrNull{it.optInt("seconds")==window}?.optInt("count")?:0
            val details=expanded==id
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF101D2A)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Row(Modifier.fillMaxWidth().heightIn(min=44.dp).sportsTap{expanded=if(details)"" else id},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    ProviderIcon(directProvider(a));Text(directProvider(a),color=providerColor(directProvider(a)),fontSize=12.sp,fontWeight=FontWeight.Bold)
                    Text("↔",fontSize=15.sp,color=Soft);ProviderIcon(directProvider(b));Text(directProvider(b),color=providerColor(directProvider(b)),fontSize=12.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                    Text("$within / $n",fontSize=12.sp,fontWeight=FontWeight.Bold,color=White);Text(if(details)"⌃" else "⌄",fontSize=14.sp,color=Soft)
                }
                Row(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF233443))){
                    if(n>0){if(within>0)Box(Modifier.weight(within.toFloat()).fillMaxHeight().background(Color(0xFF529FCE)));if(n>within)Box(Modifier.weight((n-within).toFloat()).fillMaxHeight().background(Color(0xFF8293A5)))}
                }
                Text(if(n>0)"$within capturi pereche la cel mult ${window}s · mediană "+number(p.number("median_abs_ms")?.div(1000),2)+" s" else "Nicio captură pereche în 60s",fontSize=10.sp,color=Soft)
                AnimatedVisibility(details){
                    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                        val examples=p.optJSONArray("examples")?.objs().orEmpty().filter{it.optLong("abs_ms",Long.MAX_VALUE)<=window.toLong()*1000L}
                        if(examples.isEmpty())Text("Nu sunt exemple salvate în această fereastră.",fontSize=11.sp,color=Soft)
                        examples.forEach{x->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF162431)).padding(7.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                                Text(x.txt("fixture"),fontSize=11.sp,color=White,fontWeight=FontWeight.Medium)
                                Text("Decalaj recepție: "+number(x.number("abs_ms")?.div(1000),3)+" s",fontSize=11.sp,color=Soft)
                                listOf(a to "source_odds",b to "target_odds").forEach{(provider,field)->
                                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                        Text(directProvider(provider),fontSize=10.sp,color=providerColor(directProvider(provider)),modifier=Modifier.weight(1.4f))
                                        val q=x.optJSONArray(field)
                                        (0..2).forEach{i->Text(number(directQuote(q,i),2),fontSize=11.sp,fontWeight=FontWeight.SemiBold,color=White,modifier=Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center)}
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Text("Capturi ale aceluiași meci asociate unu-la-unu în maximum 60s. Nu demonstrează aceeași mișcare de cotă sau ordinea reală a operatorilor.",fontSize=10.sp,color=Soft)
    }
}
@Composable private fun IntelligenceSimple(report:JSONObject?,fresh:Boolean){
    val timing=report?.optJSONObject("timing")
    val groups=timing?.optJSONArray("groups")?.objs().orEmpty()
    val ready=timing?.txt("status")=="OK"
    val order=listOf("NESINE" to "SUPERBET","ELITBET" to "SUPERBET","ELITBET" to "NESINE")
    val paired=groups.sumOf{it.optInt("paired_count")}
    Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF162431)).padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            Text("Ce am descoperit până acum?",fontSize=14.sp,fontWeight=FontWeight.Bold,color=White)
            Text(if(!fresh)"Raportul nu este actualizat. Concluziile de mai jos sunt istorice." else if(!ready||paired==0)"Încă strângem date pentru comparație." else "Avem capturi apropiate în timp. Nu știm încă dacă un operator anticipează constant mișcările celuilalt.",fontSize=13.sp,color=White)
            Text("Niciun avantaj predictiv confirmat",fontSize=11.sp,fontWeight=FontWeight.Medium,color=Gold)
        }
        order.forEach{(a,b)->
            val p=groups.firstOrNull{it.txt("source")==a&&it.txt("target")==b}
            val n=p?.optInt("paired_count")?:0
            val near=p?.optJSONArray("windows")?.objs()?.firstOrNull{it.optInt("seconds")==5}?.optInt("count")?:0
            val counts=p?.optJSONObject("first_received")
            val first=counts?.optInt("source")?:0
            val second=counts?.optInt("target")?:0
            val equal=counts?.optInt("equal")?:0
            val matchCount=counts?.optInt("distinct_matches")?:0
            val orderValid=counts!=null&&first+second+equal==n&&n>0
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF101D2A)).padding(11.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    ProviderIcon(directProvider(a))
                    Text(directProvider(a),color=providerColor(directProvider(a)),fontSize=13.sp,fontWeight=FontWeight.Bold)
                    Text("vs.",color=Soft,fontSize=11.sp)
                    ProviderIcon(directProvider(b))
                    Text(directProvider(b),color=providerColor(directProvider(b)),fontSize=13.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                }
                if(!ready||n==0){
                    Text("Încă nu avem suficiente date.",fontSize=13.sp,color=Soft)
                }else{
                    Text("$near din $n capturi pereche au sosit la cel mult 5 secunde distanță.",fontSize=13.sp,color=White)
                    val median=p?.number("median_abs_ms")
                    if(median!=null)Text("Diferența tipică: "+number(median/1000,2)+" secunde.",fontSize=12.sp,color=Soft)
                    if(orderValid){
                        Text("Cine a fost recepționat primul?",fontSize=11.sp,color=Soft)
                        Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF233443))){
                            if(first>0)Box(Modifier.weight(first.toFloat()).fillMaxHeight().background(providerColor(directProvider(a))))
                            if(second>0)Box(Modifier.weight(second.toFloat()).fillMaxHeight().background(providerColor(directProvider(b))))
                            if(equal>0)Box(Modifier.weight(equal.toFloat()).fillMaxHeight().background(Soft))
                        }
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                            Text(directProvider(a)+": "+first,fontSize=12.sp,fontWeight=FontWeight.Bold,color=providerColor(directProvider(a)))
                            Text(directProvider(b)+": "+second,fontSize=12.sp,fontWeight=FontWeight.Bold,color=providerColor(directProvider(b)))
                        }
                        if(equal>0)Text("Același timestamp: $equal",fontSize=11.sp,color=Soft)
                        Text("$matchCount meciuri distincte · observații, nu predicții",fontSize=11.sp,color=Soft)
                    }
                }
            }
        }
        Text("Ordinea recepției nu dovedește cine a modificat primul cota. Continuăm să verificăm tiparele pe date istorice.",fontSize=11.sp,color=Soft)
    }
}
@Composable private fun SneakResearchLab(report:JSONObject?,err:Boolean,initialOpen:Boolean=false){
    var open by remember{mutableStateOf(initialOpen)}
    var selection by remember{mutableStateOf("1")}
    var horizon by remember{mutableStateOf(5)}
    var cohort by remember{mutableStateOf("ALL")}
    var expanded by remember{mutableStateOf("")}
    var technical by remember{mutableStateOf(false)}
    var timingMode by remember{mutableStateOf(false)}
    var advanced by remember{mutableStateOf(false)}
    val age=System.currentTimeMillis()-(report?.optLong("updated_ms")?:0L)
    val fresh=!err&&report!=null&&report.txt("status")=="OK"&&age in 0L..180000L
    val inventory=report?.optInt("inventory")?:0
    val completed=report?.optInt("completed_matches")?:0
    val rows=report?.optJSONArray("groups")?.objs().orEmpty()
    val selected=rows.filter{it.txt("selection")==selection&&it.optInt("horizon_min")==horizon&&(cohort=="ALL"||it.txt("cohort")==cohort)}
    val directions=listOf("ELITBET" to "SUPERBET","NESINE" to "SUPERBET","SUPERBET" to "ELITBET","SUPERBET" to "NESINE","ELITBET" to "NESINE","NESINE" to "ELITBET")
    val pairs=directions.map{(a,b)->val rr=selected.filter{it.txt("source")==a&&it.txt("target")==b};IntelligencePair(a,b,rr.sumOf{it.optInt("same")},rr.sumOf{it.optInt("opposite")},rr.sumOf{it.optInt("flat")},rr.sumOf{it.optInt("simultaneous")},rr.sumOf{it.optInt("uncertain")})}
    val same=pairs.sumOf{it.same};val opposite=pairs.sumOf{it.opposite};val flat=pairs.sumOf{it.flat};val eligible=pairs.sumOf{it.eligible}
    PanelCard{
        Row(Modifier.fillMaxWidth().sportsTap{open=!open}.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text("Sneak Peek · Analiză inteligentă",fontSize=16.sp,fontWeight=FontWeight.Bold,color=White)
                Text(if(fresh)"$inventory meciuri · $completed finalizate" else "Raport retrospectiv · actualizare neconfirmată",fontSize=11.sp,color=if(fresh)Green else Gold)
            }
            Text(if(open)"⌃" else "⌄",fontSize=18.sp,color=Soft)
        }
        AnimatedVisibility(open){
            Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
                IntelligenceSimple(report,fresh)
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF20384A)).sportsTap{advanced=!advanced}.padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
                    Text("Analiză avansată",fontSize=13.sp,fontWeight=FontWeight.Bold,color=White,modifier=Modifier.weight(1f))
                    Text(if(advanced)"⌃" else "⌄",fontSize=16.sp,color=Soft)
                }
                AnimatedVisibility(advanced){
                Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                    listOf("Meciuri" to inventory,"Finalizate" to completed,"Teste" to eligible).forEach{(label,n)->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF162431)).padding(9.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                            Text(label,fontSize=10.sp,color=Soft)
                            Text(n.toString(),fontSize=21.sp,fontWeight=FontWeight.Bold,color=White)
                        }
                    }
                }
                if(!fresh)Text(if(report==null)"Raport indisponibil" else "Date posibil întârziate",fontSize=11.sp,color=Gold)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    IntelligenceTab("Direcție · minute",!timingMode,Modifier.weight(1f)){timingMode=false}
                    IntelligenceTab("Recepție · secunde",timingMode,Modifier.weight(1f)){timingMode=true}
                }
                if(timingMode){
                    IntelligenceTiming(report?.optJSONObject("timing"))
                }else{
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    listOf("1","X","2").forEach{v->IntelligenceTab("Cota "+v,selection==v,Modifier.weight(1f)){selection=v;expanded=""}}
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    listOf(5,15,30).forEach{v->IntelligenceTab("$v min",horizon==v,Modifier.weight(1f)){horizon=v;expanded=""}}
                }
                val cohorts=listOf("ALL" to "Toate","COMMON_TOP3" to "Top 3 comun","ONE_TOP3" to "Un Top 3","OUTSIDE_TOP3" to "În afara Top 3")
                cohorts.chunked(2).forEach{line->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        line.forEach{(v,label)->IntelligenceTab(label,cohort==v,Modifier.weight(1f)){cohort=v;expanded=""}}
                    }
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF162431)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Text("Rezultatul comparațiilor",fontSize=12.sp,fontWeight=FontWeight.Bold,color=White)
                    IntelligenceBar(same,opposite,flat)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        Text("● $same aceeași",fontSize=11.sp,color=Green)
                        Text("● $opposite opusă",fontSize=11.sp,color=Red)
                        Text("● $flat stabilă",fontSize=11.sp,color=Soft)
                    }
                    Text(if(eligible==0)"Nu sunt încă teste eligibile." else if(same==0)"Nicio confirmare în aceeași direcție în filtrul ales." else "$same din $eligible teste în aceeași direcție · rezultat retrospectiv",fontSize=11.sp,color=Soft)
                    Text("Simultan: "+pairs.sumOf{it.simultaneous}+" · Date insuficiente: "+pairs.sumOf{it.uncertain},fontSize=10.sp,color=Soft)
                }
                Text("Sursă observată → operator comparat",fontSize=11.sp,color=Soft)
                pairs.forEach{p->
                    val id=p.source+"|"+p.target
                    val details=expanded==id
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF101D2A)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                        Row(Modifier.fillMaxWidth().heightIn(min=42.dp).sportsTap{expanded=if(details)"" else id},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            ProviderIcon(directProvider(p.source))
                            Text(directProvider(p.source),fontSize=12.sp,fontWeight=FontWeight.Bold,color=providerColor(directProvider(p.source)))
                            Text("→",fontSize=15.sp,color=Soft)
                            ProviderIcon(directProvider(p.target))
                            Text(directProvider(p.target),fontSize=12.sp,fontWeight=FontWeight.Bold,color=providerColor(directProvider(p.target)),modifier=Modifier.weight(1f),maxLines=1)
                            Text(p.eligible.toString(),fontSize=13.sp,fontWeight=FontWeight.Bold,color=White)
                            Text(if(details)"⌃" else "⌄",fontSize=14.sp,color=Soft)
                        }
                        IntelligenceBar(p.same,p.opposite,p.flat)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                            Text(if(p.eligible>0)"${p.same} / ${p.eligible} aceeași direcție" else "Date insuficiente",fontSize=10.sp,color=if(p.same>0)Green else Soft)
                            Text(if(p.eligible>0)"${p.flat} stabile" else "${p.total} observații",fontSize=10.sp,color=Soft)
                        }
                        AnimatedVisibility(details){
                            Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
                                HorizontalDivider(color=Color.White.copy(alpha=.08f))
                                Text("Aceeași direcție: ${p.same} · Opusă: ${p.opposite} · Stabilă: ${p.flat}",fontSize=11.sp,color=White)
                                Text("Simultan: ${p.simultaneous} · Date insuficiente: ${p.uncertain}",fontSize=11.sp,color=Soft)
                                Text("Fereastră: $horizon min · selecție $selection · prag 2 pp",fontSize=10.sp,color=Soft)
                                val examples=selected.filter{it.txt("source")==p.source&&it.txt("target")==p.target}.flatMap{it.optJSONArray("examples")?.objs().orEmpty()}.distinctBy{it.txt("fixture")}.take(5)
                                if(examples.isNotEmpty()){
                                    Text("Meciuri din istoric",fontSize=11.sp,fontWeight=FontWeight.Bold,color=White)
                                    examples.forEach{x->
                                        val score=x.optJSONArray("final_score")
                                        val result=when{ x.optInt("same")>0->"Aceeași direcție";x.optInt("opposite")>0->"Direcție opusă";x.optInt("flat")>0->"Fără mișcare";x.optInt("simultaneous")>0->"Simultan";else->"Date insuficiente"}
                                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                            Text(x.txt("fixture")+(if(score!=null&&score.length()==2)" · "+score.optInt(0)+":"+score.optInt(1) else ""),fontSize=10.sp,color=White,modifier=Modifier.weight(1f))
                                            Text(result,fontSize=10.sp,color=when{ x.optInt("same")>0->Green;x.optInt("opposite")>0->Red;else->Soft})
                                        }
                                    }
                                }
                                Text("Direcția se referă la variația probabilității normalizate 1X2. Eșantionul la minut nu permite estimarea exactă a decalajului în secunde.",fontSize=10.sp,color=Soft)
                            }
                        }
                    }
                }
                }
                Row(Modifier.fillMaxWidth().heightIn(min=44.dp).sportsTap{technical=!technical},verticalAlignment=Alignment.CenterVertically){
                    Text("Metodologie și calitatea datelor",modifier=Modifier.weight(1f),fontSize=12.sp,color=Soft)
                    Text(if(technical)"⌃" else "⌄",color=Soft)
                }
                AnimatedVisibility(technical){
                    Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
                        Text("Eșantion: "+(report?.optInt("cadence_sec",60)?:60)+" secunde · fereastră "+(report?.optInt("window_days",7)?:7)+" zile · 1X2 fără marjă",fontSize=11.sp,color=Soft)
                        Text("Ultima captură: "+directTime(report?.optLong("last_sample_ms")?:0L)+" · meciuri comune: "+(report?.optInt("current_pairs")?:0),fontSize=11.sp,color=Soft)
                        Text("Scor verificat: "+(report?.optInt("completed_with_score")?:0)+" / "+completed,fontSize=11.sp,color=Soft)
                        Text("Maxim o observație pe meci, pereche, selecție și interval. Timpul recepției nu dovedește ordinea reală a operatorilor. Nu este semnal de pariere.",fontSize=10.sp,color=Soft)
                    }
                }
                }
                }
            }
        }
    }
}
