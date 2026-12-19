package ro.drix.pulse

import android.content.SharedPreferences
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

internal data class AisiQuote(val time:Long,val odds:List<Double>)
internal data class AisiValue(val aisi:Double,val tv:Double,val deltaX:Double,val direction:String)
internal data class AisiArchiveCase(val id:Int,val aisi:Double,val tv:Double)
internal object AisiMath {
    const val threshold=75.05
    private fun valid(v:List<Double>)=v.size==3&&v.all{it.isFinite()&&it>1.0&&it<=1000.0}
    fun arrayOdds(a:JSONArray?):List<Double>?=a?.let{arr->(0..2).map{arr.optDouble(it)}}?.takeIf{valid(it)}
    fun objectOdds(a:JSONObject?,keys:List<String>):List<Double>?=a?.let{obj->keys.map{obj.optDouble(it)}}?.takeIf{valid(it)}
    fun score(first:List<Double>?,current:List<Double>?):AisiValue? {
        if(first==null||current==null||!valid(first)||!valid(current))return null
        fun p(v:List<Double>):List<Double>{val inv=v.map{1.0/it};val sum=inv.sum();return inv.map{it/sum}}
        fun x(p:List<Double>)=p[1]-sqrt(p[0]*p[2])
        val p0=p(first);val p1=p(current)
        val signed=50.0*ln((current[0]/current[2])/(first[0]/first[2]))/ln(2.0)
        return AisiValue(abs(signed),50.0*p0.indices.sumOf{abs(p1[it]-p0[it])},100.0*(x(p1)-x(p0)),when{signed>0.00001->"Spre 2";signed < -0.00001->"Spre 1";else->"Neutru"})
    }
    fun label(v:Double)=when{v>=100.0->"Anomalie majoră";v>=threshold->"Anomalie";v>=60.0->"Preanomalie";v>=40.0->"Activitate crescută";else->"Sub prag"}
    // Anonymized derived coordinates only. Archive uses model odds, live uses first observed odds.
    val archive=listOf(
        AisiArchiveCase(795,102.09337527300605,24.052579678728936),
        AisiArchiveCase(673,9.97161425934189,38.54934781334545),
        AisiArchiveCase(784,44.028428582737135,10.70250908024066),
        AisiArchiveCase(2667,9.007275277580924,2.317071831552578),
        AisiArchiveCase(747,90.43475341408724,19.748243069470146),
        AisiArchiveCase(904,32.78693238844469,9.50341179971992),
        AisiArchiveCase(2280,85.87457132367777,23.419186317397447),
        AisiArchiveCase(2441,19.170860604421097,4.889089098213842),
        AisiArchiveCase(2265,9.67365627414816,2.229503547909452),
        AisiArchiveCase(439,227.40079237528448,62.479230660824506),
        AisiArchiveCase(2281,23.28668694911283,6.8149633257292646),
        AisiArchiveCase(400,2.4249334752259006,0.5149653135350831),
        AisiArchiveCase(2715,14.19301693030452,3.6333089734705686),
        AisiArchiveCase(630,35.07496757876717,8.69210120784166),
        AisiArchiveCase(424,63.40397687871661,13.284708857992143),
        AisiArchiveCase(2688,56.0559056919673,13.790514172002707),
        AisiArchiveCase(2276,134.9790017719108,32.46828670678886),
        AisiArchiveCase(333,27.006267842527915,7.660320899806152),
        AisiArchiveCase(354,41.53056388396557,9.472152462461224),
        AisiArchiveCase(2672,1.979653309282058,1.1598438397222175),
        AisiArchiveCase(871,20.17362028685057,22.842302980634237),
        AisiArchiveCase(2080,45.24350978725197,12.075401390452074),
        AisiArchiveCase(2692,21.92418346343112,8.835492510613028),
        AisiArchiveCase(2738,36.1133580232538,7.396894796660404)
    )
    private fun sd(x:List<Double>):Double{val m=x.average();return sqrt(x.sumOf{(it-m)*(it-m)}/x.size).coerceAtLeast(.0001)}
    fun neighbors(v:AisiValue):List<AisiArchiveCase>{
        val sx=sd(archive.map{it.aisi});val sy=sd(archive.map{it.tv})
        return archive.sortedBy{((it.aisi-v.aisi)/sx).pow(2)+((it.tv-v.tv)/sy).pow(2)}.take(3)
    }
}
private val Violet=Color(0xFFB9A1FF)
private val ArchiveRed=Color(0xFFE46A72)
private val SelectedGold=Color(0xFFF8D04F)
private val MutedAisi=Color(0xFFB0BDCE)
private fun af(n:Double,d:Int=2)=String.format(Locale.forLanguageTag("ro-RO"),"%."+d+"f",n)
private fun at(ms:Long)=if(ms>0)DateTimeFormatter.ofPattern("dd.MM · HH:mm:ss").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.ofEpochMilli(ms))else "—"
private fun epoch(s:String)=runCatching{Instant.parse(s).toEpochMilli()}.getOrDefault(0L)
private fun JSONArray?.objectsAisi():List<JSONObject> = if(this==null)emptyList() else (0 until length()).mapNotNull{optJSONObject(it)}
@Composable private fun AisiCard(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SportsVisual.panel).padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}
@Composable private fun AisiScatter(v:AisiValue,provider:String){
    val nearest=remember(v){AisiMath.neighbors(v)}
    var showCases by remember{mutableStateOf(true)}
    val a=AisiMath.archive
    val xmax=max(250.0,ceil(v.aisi/50.0)*50.0+25.0)
    val ymax=max(70.0,ceil(v.tv/10.0)*10.0+5.0)
    Text("Comparație cu arhiva",fontSize=18.sp,fontWeight=FontWeight.Bold)
    Text("AISI / deformare 1X2 (pp)",fontSize=11.sp,color=MutedAisi)
    Canvas(Modifier.fillMaxWidth().height(238.dp).semantics{contentDescription="Arhiva de 24 cazuri, "+provider+", AISI "+af(v.aisi)+", deformare "+af(v.tv)+" puncte procentuale"}){
        val left=36.dp.toPx();val right=size.width-12.dp.toPx();val top=16.dp.toPx();val bottom=size.height-26.dp.toPx()
        fun pt(x:Double,y:Double)=Offset(left+((right-left)*x/xmax).toFloat(),bottom-((bottom-top)*y/ymax).toFloat())
        val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=0xffb0bdce.toInt();textSize=10.sp.toPx()}
        for(i in 0..5){val y=ymax*i/5;val p=pt(0.0,y);drawLine(Color.White.copy(alpha=.09f),p,Offset(right,p.y));drawContext.canvas.nativeCanvas.drawText(af(y,0),1.dp.toPx(),p.y+3.dp.toPx(),paint)}
        for(i in 0..5){val x=xmax*i/5;val p=pt(x,0.0);drawContext.canvas.nativeCanvas.drawText(af(x,0),p.x-8.dp.toPx(),bottom+17.dp.toPx(),paint)}
        val threshold=pt(AisiMath.threshold,0.0).x
        for(i in 0..11){val y=top+(bottom-top)*i/12;drawLine(Violet.copy(alpha=.75f),Offset(threshold,y),Offset(threshold,y+(bottom-top)/24),1.dp.toPx())}
        if(showCases)a.forEach{c->drawCircle(ArchiveRed,3.5.dp.toPx(),pt(c.aisi,c.tv))}
        val current=pt(v.aisi,v.tv)
        drawCircle(SelectedGold.copy(alpha=.16f),11.dp.toPx(),current)
        drawCircle(Color.White,6.dp.toPx(),current)
        drawCircle(SelectedGold,4.5.dp.toPx(),current)
    }
    Row(verticalAlignment=Alignment.CenterVertically){Text("● 24 cazuri etichetate FixedMatch",color=ArchiveRed,fontSize=11.sp,modifier=Modifier.weight(1f));Text("● "+provider,color=SelectedGold,fontSize=11.sp)}
    Row(verticalAlignment=Alignment.CenterVertically){Text("Puncte arhivă",fontSize=11.sp,color=MutedAisi,modifier=Modifier.weight(1f));Switch(checked=showCases,onCheckedChange={showCases=it})}
    Text("AISI peste "+a.count{it.aisi<v.aisi}+"/24 · TV peste "+a.count{it.tv<v.tv}+"/24",fontWeight=FontWeight.SemiBold,fontSize=13.sp)
    Text("Vecini descriptivi (AISI + TV)",fontWeight=FontWeight.Bold,fontSize=14.sp)
    nearest.forEach{c->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("#"+c.id,color=ArchiveRed,fontWeight=FontWeight.Bold);Text("AISI "+af(c.aisi)+" · TV "+af(c.tv)+" pp",fontSize=12.sp,color=MutedAisi)}}
    Text("Referințe diferite: arhiva folosește un model teoretic, meciul actual prima cotă observată. Analogie numerică, nu probabilitate de manipulare. Volume financiare și piețe O/U indisponibile.",fontSize=11.sp,color=MutedAisi)
}
@Composable internal fun AisiMatchPanel(provider:String,first:List<Double>?,current:List<Double>?,observed:Long,kickoff:Long,history:List<AisiQuote>,extreme:Long,notice:String=""){
    val v=if(observed>0&&kickoff>0&&observed<kickoff)AisiMath.score(first,current)else null
    val clean=remember(history,kickoff,first){history.filter{it.time>0&&it.time<kickoff&&AisiMath.score(first,it.odds)!=null}.groupBy{it.time}.filterValues{rows->rows.map{it.odds}.distinct().size==1}.values.map{it.first()}.sortedBy{it.time}}
    val track=remember(clean,first){clean.mapNotNull{q->AisiMath.score(first,q.odds)?.let{q.time to it.aisi}}}
    val crossed=track.firstOrNull{it.second>=AisiMath.threshold}?.first
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        AisiCard{
            Text("AISI · "+provider,fontWeight=FontWeight.Bold,color=Violet,fontSize=18.sp)
            Text("Cercetare observațională · prag experimental "+af(AisiMath.threshold),color=MutedAisi,fontSize=11.sp)
            if(v==null){Text("Referință sau cotă premeci verificabilă indisponibilă.",color=MutedAisi);return@AisiCard}
            Text(af(v.aisi),fontSize=36.sp,fontWeight=FontWeight.Bold,color=Violet)
            Text(AisiMath.label(v.aisi)+" · "+v.direction,fontSize=13.sp)
            Text("Deformare 1X2: "+af(v.tv)+" pp · ΔX: "+af(v.deltaX)+" pp",fontSize=13.sp)
            Text("Captură: "+at(observed),fontSize=11.sp,color=MutedAisi)
            if(System.currentTimeMillis()-observed>360000L)Text("Captură istorică / posibil expirată",fontSize=11.sp,color=SelectedGold)
        }
        if(v!=null)AisiCard{AisiScatter(v,provider)}
        AisiCard{
            Text("Cronologie AISI",fontWeight=FontWeight.Bold,fontSize=16.sp)
            if(notice.isNotBlank())Text(notice,fontSize=11.sp,color=MutedAisi)
            if(track.size<2){Text("Istoric verificat insuficient.",fontSize=12.sp,color=MutedAisi);return@AisiCard}
            val lo=track.first().first;val hi=track.last().first
            val top=max(100.0,track.maxOf{it.second}*1.12)
            Canvas(Modifier.fillMaxWidth().height(136.dp).semantics{contentDescription="Evoluție AISI din "+track.size+" observații"}){
                fun pt(t:Long,n:Double)=Offset(((t-lo).toDouble()/(hi-lo).coerceAtLeast(1L).toDouble()*size.width).toFloat(),size.height*(1-n/top).toFloat())
                val y=pt(lo,AisiMath.threshold).y;drawLine(Violet.copy(alpha=.6f),Offset(0f,y),Offset(size.width,y),1.dp.toPx())
                for(i in 1 until track.size)drawLine(Violet,pt(track[i-1].first,track[i-1].second),pt(track[i].first,track[i].second),2.dp.toPx())
                if(extreme in lo..hi){val x=pt(extreme,0.0).x;drawLine(SelectedGold,Offset(x,0f),Offset(x,size.height),1.dp.toPx())}
            }
            Text("Maxim observat: "+af(track.maxOf{it.second})+" · "+track.size+" capturi",fontSize=12.sp)
            Text("Prima captură disponibilă peste prag: "+(crossed?.let{at(it)}?:"—"),fontSize=12.sp,color=MutedAisi)
            if(crossed!=null&&extreme>0&&extreme>=crossed)Text("Interval observat până la Extrem: "+((extreme-crossed)/60000)+" min",fontSize=12.sp,color=SelectedGold)
            Text(at(lo)+" — "+at(hi),fontSize=10.sp,color=MutedAisi)
        }
    }
}
private data class AisiRadarRow(val provider:String,val name:String,val route:String,val kickoff:Long,val observed:Long,val value:AisiValue)
private fun radarRows(sb:JSONObject?,direct:JSONObject?,now:Long):List<AisiRadarRow>{
    val result=mutableListOf<AisiRadarRow>()
    sb?.optJSONArray("rows").objectsAisi().forEach{r->
        val id=r.optString("sb_event_id").ifBlank{r.optString("event_id")}
        val ko=epoch(r.optString("kickoff_utc"));val obs=epoch(r.optString("observed_utc"))
        val v=AisiMath.score(AisiMath.objectOdds(r,listOf("o1","ox","o2")),AisiMath.objectOdds(r,listOf("current1","currentx","current2")))
        if(id.matches(Regex("[0-9]{1,16}"))&&ko>now&&obs>0&&now-obs in -5000L..180000L&&v!=null&&r.optString("fixture").isNotBlank())result.add(AisiRadarRow("Superbet",r.optString("fixture"),"sb-match:"+id+":aisi",ko,obs,v))
    }
    direct?.optJSONArray("sources").objectsAisi().forEach{ s->
        val source=s.optString("source")
        if(source !in listOf("NESINE","ELITBET")||!s.optBoolean("native_rank_verified"))return@forEach
        val provider=if(source=="NESINE")"Nesine" else "ElitBet"
        (s.optJSONArray("rows").objectsAisi()+s.optJSONArray("top3").objectsAisi()).forEach{r->
            val ko=r.optLong("kickoff_ms");val obs=r.optLong("observed_ms");val id=r.optString("event_id")
            val v=AisiMath.score(AisiMath.arrayOdds(r.optJSONArray("first_odds")),AisiMath.arrayOdds(r.optJSONArray("odds")))
            if(id.matches(Regex("[0-9]{1,16}"))&&ko>now&&obs>0&&now-obs in -5000L..360000L&&v!=null&&DirectRadarNotifier.nativeIdentity(r,source)&&r.optString("home").isNotBlank()&&r.optString("away").isNotBlank())result.add(AisiRadarRow(provider,r.optString("home")+" – "+r.optString("away"),"direct-match:"+provider+":"+id+":"+ko+":aisi",ko,obs,v))
        }
    }
    return result.sortedByDescending{it.observed}.distinctBy{it.route}.sortedByDescending{it.value.aisi}
}
@Composable internal fun AisiRadarPage(activity:MainActivity,back:()->Unit,open:(String)->Unit){
    var sb by remember{mutableStateOf<JSONObject?>(HomeRankCache.snapshot(activity,HomeRankCache.SB))}
    var direct by remember{mutableStateOf<JSONObject?>(HomeRankCache.snapshot(activity,HomeRankCache.DIRECT))}
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    var source by remember{mutableStateOf("Toate")}
    DisposableEffect(activity){
        val prefs=HomeRankCache.prefs(activity)
        val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
            if(key==HomeRankCache.SB)sb=HomeRankCache.snapshot(activity,HomeRankCache.SB)
            if(key==HomeRankCache.DIRECT)direct=HomeRankCache.snapshot(activity,HomeRankCache.DIRECT)
            now=System.currentTimeMillis()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose{prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    LaunchedEffect(activity){while(true){now=System.currentTimeMillis();sb=HomeRankCache.snapshot(activity,HomeRankCache.SB);direct=HomeRankCache.snapshot(activity,HomeRankCache.DIRECT);kotlinx.coroutines.delay(30000)}}
    val rows=remember(sb,direct,now){radarRows(sb,direct,now)}
    val shown=rows.filter{source=="Toate"||it.provider==source}
    Column(Modifier.fillMaxSize().background(SportsVisual.backdrop()).padding(12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick=back){Text("‹ Înapoi")};Text("AISI Radar",fontSize=20.sp,fontWeight=FontWeight.Bold,color=Violet,modifier=Modifier.weight(1f))}
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            AisiCard{
                Text("Monitor observațional",color=Violet,fontWeight=FontWeight.Bold)
                Text(rows.count{it.value.aisi>=AisiMath.threshold}.toString()+" semnale peste prag · "+rows.size+" rânduri disponibile",fontSize=17.sp,fontWeight=FontWeight.Bold)
                Text("Reutilizează exclusiv datele existente de clasament. Acoperirea depinde de subsetul livrat de API, nu întregul catalog. Fără alerte sau pariuri automate.",color=MutedAisi,fontSize=11.sp)
            }
            SportsSegments(listOf("Toate","Superbet","Nesine","ElitBet"),source){source=it}
            if(shown.isEmpty())Text("Nicio cotă premeci proaspătă în cache.",color=MutedAisi,fontSize=13.sp)
            shown.take(60).forEachIndexed{i,r->
                AisiCard{
                    Row(Modifier.fillMaxWidth().clickable{open(r.route)},verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                            Text("#"+(i+1)+" · "+r.provider,color=Violet,fontSize=11.sp)
                            Text(r.name,fontSize=15.sp,fontWeight=FontWeight.Bold)
                            Text(at(r.kickoff)+" · "+r.value.direction+" · "+AisiMath.label(r.value.aisi),fontSize=11.sp,color=MutedAisi)
                        }
                        Column(horizontalAlignment=Alignment.End){Text(af(r.value.aisi),color=Violet,fontSize=23.sp,fontWeight=FontWeight.Bold);Text(af(r.value.tv)+" pp",fontSize=11.sp,color=MutedAisi)}
                    }
                    TextButton(onClick={open(r.route)},modifier=Modifier.fillMaxWidth()){Text("Fișa AISI · compară cu arhiva ›",color=Violet)}
                }
            }
        }
    }
}
