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
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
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
private val Ink = Color(0xFF080B10)
private val White = Color(0xFFF4F6FB)
private val Soft = Color(0xFFA3AFBF)
private val Green = Color(0xFF80DFC3)
private val Panel = Color(0xFF1B2632)
private val Gold = Color(0xFFE4B15D)
private val Red = Color(0xFFF18A95)
private val R = RoundedCornerShape(14.dp)
private const val LOGO = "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"
private fun JSONObject.txt(k:String)=if(isNull(k))"" else optString(k)
private fun JSONArray.objs()=(0 until length()).mapNotNull{optJSONObject(it)}
private fun JSONObject?.number(k:String)=this?.optDouble(k)?.takeIf{it.isFinite()}
private fun number(v:Double?,digits:Int=0)=v?.let{String.format(Locale.forLanguageTag("ro-RO"),"%."+digits+"f",it)}?:"—"
private fun signed(v:Double?,digits:Int=1)=v?.let{(if(it>0)"+" else "")+number(it,digits)}?:"—"
private fun clock(v:String)=runCatching{DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.parse(v))}.getOrDefault("—")
private fun stateColor(s:String)=when(s){"ok"->Green;"warn","stale"->Gold;"down"->Red;else->Soft}
private fun stateText(s:String)=when(s){"ok"->"OK";"warn"->"ATENȚIE";"stale"->"EXPIRAT";"down"->"EROARE";"paused"->"PAUZĂ";else->"NECONFIRMAT"}
private suspend fun read(path:String,token:String=""):JSONObject=withContext(Dispatchers.IO){
    val c=URL(BASE_URL+path).openConnection() as HttpURLConnection
    try {
        c.instanceFollowRedirects=false;c.requestMethod="GET";c.connectTimeout=10000;c.readTimeout=10000
        c.setRequestProperty("Accept","application/json")
        if(token.isNotBlank())c.setRequestProperty("Authorization","Bearer "+token)
        check(c.responseCode==200){"HTTP "+c.responseCode}
        val bytes=c.inputStream.use{it.readBytes()}
        check(bytes.size<=8_000_000){"Răspuns prea mare"}
        JSONObject(bytes.toString(Charsets.UTF_8)).also{check(!it.has("error")){"Date indisponibile"}}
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
    var page by remember{mutableStateOf(initialSection)}
    BackHandler{if(page=="dna")page="monitor" else classic()}
    if(page=="dna"){MarketDnaPage(activity,token,{page="monitor"});return}
    var overview by remember{mutableStateOf<JSONObject?>(null)}
    var health by remember{mutableStateOf<JSONObject?>(null)}
    var error by remember{mutableStateOf("")}
    var loading by remember{mutableStateOf(false)}
    var revision by remember{mutableIntStateOf(0)}
    var pulseOpen by remember{mutableStateOf(false)}
    var paperOpen by remember{mutableStateOf(false)}
    var radarLive by remember{mutableStateOf(RadarSurface.enabled(activity))}
    var transparentWidget by remember{mutableStateOf(RadarSurface.transparent(activity))}
    var nowBarState by remember{mutableStateOf(RadarSurface.diagnostic(activity))}
    LaunchedEffect(Unit){
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){radarLive=RadarSurface.enabled(activity);nowBarState=RadarSurface.diagnostic(activity);kotlinx.coroutines.delay(3000)}
        }
    }
    val hItems=health?.optJSONArray("items")?.objs().orEmpty()
    val perf=overview?.optJSONObject("performance")
    val paper=overview?.optJSONArray("paperTickets")?.objs().orEmpty()
    fun open(p:String){if(p=="dna")page="dna" else if(p!="monitor")navigate(p)}
    LaunchedEffect(token,revision){
        if(token.isBlank()){overview=null;health=null;error="Sesiune indisponibilă. Revino la monitorul clasic.";return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){
                loading=true;error=""
                var unavailable=0
                try{overview=read("/api/mobile/cutremur-overview",token)}catch(e:CancellationException){throw e}catch(_:Exception){overview=null;unavailable++}
                try{health=read("/api/mobile/cutremur-health",token)}catch(e:CancellationException){throw e}catch(_:Exception){health=null;unavailable++}
                if(unavailable>0)error="Date indisponibile parțial ("+unavailable+"). Poți deschide monitorul clasic."
                loading=false
                kotlinx.coroutines.delay(60000)
            }
        }
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF124743),Color(0xFF172B43),Ink,Ink),endY=1000f))){
        val scroll=rememberScrollState(activity.nativeHomeScroll)
        DisposableEffect(scroll){onDispose{activity.nativeHomeScroll=scroll.value}}
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(15.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        val bitmap=remember{val b=Base64.decode(LOGO,Base64.DEFAULT);BitmapFactory.decodeByteArray(b,0,b.size)?.asImageBitmap()}
                        if(bitmap!=null)Image(bitmap,"Sigla SB Radar",Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)){
                            Text("SB RADAR",fontSize=23.sp,fontWeight=FontWeight.Bold,color=White)
                            Text("Market Intelligence",fontSize=11.sp,color=Color(0xFFC1D9D3))
                        }
                        Text(if(overview==null)"NECONFIRMAT" else if(overview!!.optBoolean("enabled"))"● Activ" else "Oprit",color=if(overview?.optBoolean("enabled")==true)Green else Soft,fontSize=10.sp)
                        TextButton(onClick={revision++},modifier=Modifier.size(42.dp),contentPadding=PaddingValues(0.dp)){Text("↻",fontSize=22.sp)}
                    }
                    Text(if(token.isBlank())"Autorizare necesară" else "Actualizare: "+clock(overview?.txt("now").orEmpty()),fontSize=10.sp,color=Soft)
                    if(error.isNotBlank())Text(error,color=Gold,fontSize=12.sp)
                    if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                        Feed("SSE",hItems.find{it.txt("key")=="sse"},Modifier.weight(1f),true)
                        Feed("REST",hItems.find{it.txt("key")=="prematch"},Modifier.weight(1f),false)
                    }
                    Row(Modifier.fillMaxWidth().clip(R).clickable{pulseOpen=!pulseOpen}.padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                        Text("♥  SYSTEM PULSE",fontSize=11.sp,color=Soft,fontWeight=FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        hItems.forEach{Text("♥",fontSize=11.sp,color=stateColor(it.txt("status")))}
                        Spacer(Modifier.width(6.dp))
                        Text(if(hItems.isEmpty())"—" else hItems.count{it.txt("status") !in listOf("ok","paused")}.let{if(it==0)"OK" else "$it atenționări"},fontSize=11.sp,color=Soft)
                        Text(if(pulseOpen)" ⌃" else " ⌄",color=Soft)
                    }
                    if(pulseOpen){if(hItems.isEmpty())Text("Telemetrie indisponibilă.",color=Soft,fontSize=12.sp)
                        hItems.chunked(2).forEach{items->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){items.forEach{item->Column(Modifier.weight(1f).clip(R).background(Panel).padding(8.dp)){Text(item.txt("label"),fontSize=11.sp,fontWeight=FontWeight.Bold);Text(stateText(item.txt("status")),color=stateColor(item.txt("status")),fontSize=10.sp);Text(item.txt("detail"),color=Soft,fontSize=10.sp)}};if(items.size==1)Spacer(Modifier.weight(1f))}}}
                    NavCard("dna","MARKET DNA","Anomaly · Similarity",Color(0xFF17425A),Color(0xFF272345),Color(0xFF83D7FF)){open("dna")}
                    NavCard("top3","Top 3 · Mișcări de cote","Superbet",Color(0xFF20534A),Color(0xFF1C303F),Green){open("top3")}
                    NavCard("extrem","CUTREMUR EXTREM","Radar · Simulări · Arhivă",Color(0xFF492936),Color(0xFF2C2334),Red){open("extrem")}
                    Column(Modifier.fillMaxWidth().clip(R).background(Panel).padding(horizontal=12.dp,vertical=5.dp)){
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){Text("Radar Live · Now Bar",fontSize=13.sp,fontWeight=FontWeight.SemiBold);Text("Sesiune 2h · stare contextuală",fontSize=10.sp,color=Soft)}
                            Switch(checked=radarLive,onCheckedChange={v->RadarSurface.setEnabled(activity,v);radarLive=v;nowBarState=RadarSurface.diagnostic(activity)})
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Text(nowBarState,modifier=Modifier.weight(1f),fontSize=10.sp,color=Soft)
                            TextButton(onClick={RadarSurface.openSettings(activity)}){Text("Setări Now Bar",fontSize=11.sp)}
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){Text("Widget transparent",fontSize=12.sp,fontWeight=FontWeight.SemiBold);Text("Fundal liber · carduri glass",fontSize=10.sp,color=Soft)}
                            Switch(checked=transparentWidget,onCheckedChange={v->RadarSurface.setTransparent(activity,v);transparentWidget=v})
                        }
                    }
                    OutlinedButton(onClick=classic,modifier=Modifier.fillMaxWidth()){Text("Monitor clasic · revenire")}
                }
    }
}
@Composable private fun Feed(name:String,item:JSONObject?,modifier:Modifier,sse:Boolean){
    val status=item?.txt("status").orEmpty()
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha=.055f)).heightIn(min=39.dp).padding(horizontal=10.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
        val heartbeat=item?.txt("status").orEmpty()+":"+item?.number("age_s").toString()
        val pulse=remember{androidx.compose.animation.core.Animatable(1f)}
        LaunchedEffect(heartbeat){if(status=="ok"){pulse.snapTo(1.45f);pulse.animateTo(1f,androidx.compose.animation.core.tween(360))}else pulse.snapTo(1f)}
        Box(Modifier.size(7.dp).graphicsLayer{scaleX=pulse.value;scaleY=pulse.value}.clip(RoundedCornerShape(50)).background(stateColor(status)))
        Spacer(Modifier.width(6.dp));Column{Text(name,fontWeight=FontWeight.Bold,fontSize=12.sp);Text((if(status=="ok")if(sse)"Conectat" else "HTTP 200" else stateText(status))+(item?.number("age_s")?.let{" · "+number(it)+"s"}?:""),fontSize=10.sp,color=Soft)}
    }
}
@Composable private fun NavCard(key:String,label:String,count:String,a:Color,b:Color,tint:Color,onClick:()->Unit){
    val interactions=remember{MutableInteractionSource()}
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed).97f else 1f,animationSpec=spring(dampingRatio=.8f,stiffness=550f),label="card press")
    val haptic=LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().heightIn(min=55.dp).graphicsLayer{scaleX=scale;scaleY=scale}.clip(R).background(Brush.linearGradient(listOf(a,b))).clickable(interactionSource=interactions,indication=null){haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);onClick()}.padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha=.075f)),contentAlignment=Alignment.Center){
            Canvas(Modifier.size(20.dp)){
                val w=size.width;val h=size.height;val stroke=1.8.dp.toPx()
                when(key){
                    "top3"->{val points=listOf(.08f to .5f,.25f to .5f,.37f to .20f,.54f to .80f,.67f to .5f,.92f to .5f);for(j in 1 until points.size)drawLine(tint,Offset(w*points[j-1].first,h*points[j-1].second),Offset(w*points[j].first,h*points[j].second),stroke)}
                    "breaking"->{drawRect(tint,Offset(w*.18f,h*.18f),androidx.compose.ui.geometry.Size(w*.64f,h*.64f),style=androidx.compose.ui.graphics.drawscope.Stroke(stroke));for(j in 1..3)drawLine(tint,Offset(w*.30f,h*(.22f+j*.14f)),Offset(w*.70f,h*(.22f+j*.14f)),stroke)}
                    else->{for(r in listOf(.40f,.25f,.10f))drawCircle(tint,w*r,style=androidx.compose.ui.graphics.drawscope.Stroke(stroke));drawLine(tint,center,Offset(w*.9f,h*.1f),stroke)}
                }
            }
        }
        Spacer(Modifier.width(11.dp));Text(label,modifier=Modifier.weight(1f),fontWeight=FontWeight.SemiBold,fontSize=14.sp,color=White)
        Crossfade(targetState=count,label="count") { value->Text(value,color=Color(0xFFB4C2CF),fontSize=11.sp) };Spacer(Modifier.width(8.dp));Text("›",fontSize=24.sp,color=Soft)
    }
}
@Composable private fun Performance(p:JSONObject?){
    val w=p.number("wins");val l=p.number("losses");val n=p.number("pending")
    val profit=p.number("profit");val stake=p.number("settled_stake")
    val roi=if(profit!=null&&stake!=null&&stake>0)100*profit/stake else null
    val total=(w?:0.0)+(l?:0.0)+(n?:0.0)
    Column(Modifier.fillMaxWidth().clip(R).background(Brush.linearGradient(listOf(Color(0xFF1D3D37),Color(0xFF1E2D40)))).padding(13.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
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
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Panel).clickable(onClick=onClick).padding(10.dp)){Text(label,fontSize=11.sp,color=Soft);Text(value,fontWeight=FontWeight.Bold,fontSize=23.sp)}
}

private val DnaBlue=Color(0xFF83D7FF)
@Composable private fun MarketDnaPage(activity:MainActivity,token:String,back:()->Unit){
    var payload by remember{mutableStateOf<JSONObject?>(null)}
    var error by remember{mutableStateOf("")}
    var refreshing by remember{mutableStateOf(false)}
    var revision by remember{mutableIntStateOf(0)}
    var tab by remember{mutableStateOf("Anomalii")}
    var expanded by remember{mutableStateOf("")}
    var detail by remember{mutableStateOf<JSONObject?>(null)}
    val items=payload?.optJSONArray("items")?.objs().orEmpty()
    val live=payload?.optJSONArray("live")?.objs().orEmpty()
    val perf=payload?.optJSONObject("performance")
    val health=payload?.optJSONObject("health")
    LaunchedEffect(token,revision){
        if(token.isBlank()){error="Autorizare necesară";return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){
            while(true){refreshing=true;try{payload=read("/api/mobile/market-dna",token);error=""}catch(e:CancellationException){throw e}catch(_:Exception){error="Date indisponibile · verifică conexiunea"}finally{refreshing=false};kotlinx.coroutines.delay(60000)}
        }
    }
    LaunchedEffect(expanded){detail=null;val item=items.find{it.txt("event_id")+"|"+it.txt("kickoff_utc")==expanded};if(item!=null&&token.isNotBlank()){try{detail=read("/api/mobile/market-dna?event_id="+item.txt("event_id")+"&kickoff_utc="+Uri.encode(item.txt("kickoff_utc")),token).optJSONObject("item")}catch(e:CancellationException){throw e}catch(_:Exception){}}}
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF122C40),Color(0xFF201D34),Ink),endY=1000f)).verticalScroll(rememberScrollState()).padding(15.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){TextButton(onClick=back){Text("‹ Monitor",color=DnaBlue)};Spacer(Modifier.weight(1f));TextButton(onClick={revision++}){Text("↻",fontSize=22.sp,color=DnaBlue)}}
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF17425A),Color(0xFF272345)))).padding(18.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("MARKET BEHAVIOUR INTELLIGENCE",fontSize=10.sp,color=DnaBlue,fontWeight=FontWeight.Bold)
            Text("MARKET DNA",fontSize=29.sp,fontWeight=FontWeight.Bold,color=White)
            Text("Anomaly · Similarity · Change Point",fontSize=12.sp,color=Soft)
            Text(if(payload==null)"NECONFIRMAT" else (if(payload?.optJSONObject("config")?.optInt("enabled")==1)"● Activ" else "Oprit")+" · "+(health?.txt("status")?.ifBlank{"—"}?:"—"),color=if(health?.txt("status")=="OK")Green else Gold,fontSize=11.sp)
            Text((payload?.optJSONArray("models")?.length()?.toString()?:"—")+" modele · ultima rulare "+clock(health?.txt("checked_utc").orEmpty()),fontSize=10.sp,color=Soft)
        }
        if(refreshing)LinearProgressIndicator(Modifier.fillMaxWidth(),color=DnaBlue)
        if(error.isNotBlank())Text(error,color=Gold,fontSize=12.sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){DnaStat("Detecții",number(perf.number("total")),Modifier.weight(1f));DnaStat("În curs",number(perf.number("pending")),Modifier.weight(1f));DnaStat("Simulări",number(perf.number("simulations")),Modifier.weight(1f))}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){DnaStat("WIN",number(perf.number("wins")),Modifier.weight(1f));DnaStat("LOSS",number(perf.number("losses")),Modifier.weight(1f));DnaStat("P/L virtual",number(perf.number("profit"),2),Modifier.weight(1f))}
        Row(Modifier.fillMaxWidth().clip(R).background(Panel).padding(4.dp)){listOf("Anomalii","Simulări","Arhivă").forEach{v->Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if(tab==v)Color(0xFF284557)else Color.Transparent).clickable{tab=v;expanded=""}.padding(vertical=11.dp),contentAlignment=Alignment.Center){Text(v,color=if(tab==v)DnaBlue else Soft,fontSize=12.sp,fontWeight=FontWeight.SemiBold)}}}
        Text("50 lei virtuali · favorit curent de referință, nu predicție validată. Nicio tranzacție reală.",fontSize=10.sp,color=Soft)
        val shown=when(tab){"Simulări"->items.filter{it.txt("result_status")=="PENDING"};"Arhivă"->items.filter{it.txt("result_status") in listOf("WIN","LOSS","VOID","NO_SIMULATION")};else->items}
        if(shown.isEmpty())Text(if(payload==null)"Date indisponibile." else "Nu există încă înregistrări în această secțiune.",fontSize=13.sp,color=Soft,modifier=Modifier.padding(12.dp))
        shown.forEach{item->
            val key=item.txt("event_id")+"|"+item.txt("kickoff_utc")
            val l=live.find{it.txt("event_id")==item.txt("event_id")&&it.txt("kickoff_utc")==item.txt("kickoff_utc")}
            val state=item.txt("result_status")
            val fresh=l!=null&&runCatching{val dt=System.currentTimeMillis()-Instant.parse(l.txt("live_utc")).toEpochMilli();dt in 0..119999}.getOrDefault(false)&&!l.isNull("home_score")&&!l.isNull("away_score")
            val current=if(expanded==key&&detail!=null)detail!! else item
            Column(Modifier.fillMaxWidth().clip(R).background(Panel).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("◉ DNA · "+item.txt("votes")+"/3",fontSize=11.sp,color=DnaBlue,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text(state,fontSize=10.sp,color=when(state){"WIN"->Green;"LOSS"->Red;else->Soft})}
                Text(item.txt("fixture").replace("·"," — "),fontSize=17.sp,fontWeight=FontWeight.Bold)
                Text("Detectat "+clock(item.txt("first_utc"))+" · T−"+item.txt("cut_min")+" min",fontSize=11.sp,color=Soft)
                if(fresh){Text(l!!.txt("home_score")+" – "+l.txt("away_score")+" · "+l.txt("minute")+"′",fontSize=23.sp,fontWeight=FontWeight.Bold,color=Green);LinearProgressIndicator(progress={((l.optInt("minute",0))/90f).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth(),color=Green);Text("Cornere "+l.txt("corners_home").ifBlank{"—"}+"–"+l.txt("corners_away").ifBlank{"—"},fontSize=12.sp,color=Soft)}
                else if(!item.isNull("home90")&&!item.isNull("away90"))Text("FINAL "+item.txt("home90")+" – "+item.txt("away90"),fontSize=21.sp,fontWeight=FontWeight.Bold)
                else Text("Scor live neconfirmat",color=Soft,fontSize=11.sp)
                if(item.txt("selection").isNotBlank())Text("Simulare · 50 lei · "+item.txt("selection")+" @ "+number(item.number("odds"),2),fontSize=12.sp,color=DnaBlue)else Text("Fără simulare: cotă proaspătă indisponibilă",fontSize=11.sp,color=Gold)
                Row(Modifier.fillMaxWidth().clickable{expanded=if(expanded==key)"" else key}.padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically){Text("ADN · Dovezi & similarități",fontSize=12.sp,color=DnaBlue);Spacer(Modifier.weight(1f));Text(if(expanded==key)"⌃" else "›",color=DnaBlue)}
                if(expanded==key){
                    val proof=current.optJSONObject("proof")
                    Text("Origine: "+(proof?.txt("origin_quality")?:"—"),fontSize=10.sp,color=Soft)
                    val vals=proof?.optJSONArray("values");val thr=proof?.optJSONArray("thresholds")
                    listOf("Isolation Forest","LOF","Multivariate DTW","Change Point").forEachIndexed{j,n->Row(Modifier.fillMaxWidth()){Text(n,fontSize=11.sp,modifier=Modifier.weight(1f));Text(number(vals?.optDouble(j)?.takeIf{it.isFinite()},3)+" / "+number(thr?.optDouble(j)?.takeIf{it.isFinite()},3),color=Soft,fontSize=11.sp)}}
                    DnaChart(proof?.optJSONArray("sequence"))
                    Text("Meciuri similare",fontSize=12.sp,fontWeight=FontWeight.Bold,color=DnaBlue)
                    proof?.optJSONArray("neighbors")?.objs().orEmpty().forEach{n->Text(n.txt("fixture").ifBlank{"Meci #"+n.txt("event_id")}+" · "+number(n.number("distance"),3)+" · "+n.txt("method"),fontSize=11.sp,color=Soft)}
                }
            }
        }
        Text("Motor V1: IF + LOF + DTW, Change Point descriptiv. Matrix Profile / HDBSCAN: cercetare.",fontSize=10.sp,color=Soft)
    }
}
@Composable private fun DnaStat(label:String,value:String,modifier:Modifier){Column(modifier.clip(R).background(Panel).padding(10.dp)){Text(label,fontSize=10.sp,color=Soft);Text(value,fontSize=19.sp,fontWeight=FontWeight.Bold,color=DnaBlue)}}
@Composable private fun DnaChart(seq:JSONArray?){
    val points=if(seq==null)emptyList()else (0 until seq.length()).mapNotNull{seq.optJSONArray(it)}.map{a->(0..2).map{a.optDouble(it,0.0).toFloat()}}
    if(points.size<2){Text("Traiectorie insuficientă pentru grafic",fontSize=10.sp,color=Soft);return}
    val max=points.flatten().maxOf{ kotlin.math.abs(it) }.coerceAtLeast(1f)
    val colors=listOf(Red,Gold,Green)
    Canvas(Modifier.fillMaxWidth().height(100.dp).clip(R).background(Color(0xFF101A27))){val mid=size.height/2;drawLine(Soft.copy(alpha=.3f),Offset(0f,mid),Offset(size.width,mid));for(j in 0..2){for(i in 1 until points.size){val a=Offset(size.width*(i-1)/(points.size-1),mid-points[i-1][j]/max*mid*.8f);val b=Offset(size.width*i/(points.size-1),mid-points[i][j]/max*mid*.8f);drawLine(colors[j],a,b,strokeWidth=2.dp.toPx())}}}
    Text("Probabilități normalizate · favorit inițial / X / defavorizat",fontSize=9.sp,color=Soft)
}
