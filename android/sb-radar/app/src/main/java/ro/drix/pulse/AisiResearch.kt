package ro.drix.pulse

import android.content.SharedPreferences
import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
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
    // Read the same existing cache used by the radar; exact native identity and baseline required.
    fun rankQuote(context:Context,provider:String,id:String,kickoff:Long,first:List<Double>?):AisiQuote?{
        if(first==null||kickoff<=0||!id.matches(Regex("[0-9]{1,16}")))return null
        val now=System.currentTimeMillis()
        val root=HomeRankCache.snapshot(context,if(provider=="Superbet")HomeRankCache.SB else HomeRankCache.DIRECT)
        val rows=if(provider=="Superbet")root?.optJSONArray("rows").objectsAisi() else {
            val source=provider.uppercase(Locale.ROOT)
            val s=root?.optJSONArray("sources").objectsAisi().firstOrNull{it.optString("source")==source&&it.optBoolean("native_rank_verified")}
            (s?.optJSONArray("rows").objectsAisi()+s?.optJSONArray("top3").objectsAisi()).filter{DirectRadarNotifier.nativeIdentity(it,source)&&it.optString("price_status")!="PUSH_PROVISIONAL"}
        }
        val candidates=rows.mapNotNull{r->
            val sb=provider=="Superbet"
            val rid=if(sb)r.optString("sb_event_id").ifBlank{r.optString("event_id")} else r.optString("event_id")
            val ko=if(sb)epoch(r.optString("kickoff_utc")) else r.optLong("kickoff_ms")
            val t=if(sb)epoch(r.optString("observed_utc")) else r.optLong("observed_ms")
            val baseline=if(sb)objectOdds(r,listOf("o1","ox","o2")) else arrayOdds(r.optJSONArray("first_odds"))
            val odds=if(sb)objectOdds(r,listOf("current1","currentx","current2")) else arrayOdds(r.optJSONArray("odds"))
            if(rid==id&&ko==kickoff&&baseline==first&&t>0&&t<kickoff&&t<=now+5000&&odds!=null)AisiQuote(t,odds) else null
        }
        return candidates.groupBy{it.time}.filterValues{a->a.map{it.odds}.distinct().size==1}.values.map{it.first()}.maxByOrNull{it.time}
    }
    fun neighbors(v:AisiValue):List<AisiArchiveCase>{
        val sx=sd(archive.map{it.aisi});val sy=sd(archive.map{it.tv})
        return archive.sortedBy{((it.aisi-v.aisi)/sx).pow(2)+((it.tv-v.tv)/sy).pow(2)}.take(3)
    }
}
private val Violet=Color(0xFFB9A1FF)
private val ArchiveRed=Color(0xFFF08086)
private val SelectedGold=Color(0xFFFFD56D)
private val MutedAisi=Color(0xFFB4C0D0)
private val AisiMint=Color(0xFF85E6BA)
private fun af(n:Double,d:Int=2)=String.format(Locale.forLanguageTag("ro-RO"),"%."+d+"f",n)
private fun at(ms:Long)=if(ms>0)DateTimeFormatter.ofPattern("dd.MM · HH:mm:ss").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.ofEpochMilli(ms))else "—"
private fun hour(ms:Long)=if(ms>0)DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Europe/Bucharest")).format(Instant.ofEpochMilli(ms))else "—"
private fun epoch(s:String)=runCatching{Instant.parse(s).toEpochMilli()}.getOrDefault(0L)
private fun JSONArray?.objectsAisi():List<JSONObject> = if(this==null)emptyList() else (0 until length()).mapNotNull{optJSONObject(it)}
private fun sourceColor(s:String)=when(s){"Superbet"->Color(0xFFFF687A);"Nesine"->SelectedGold;"ElitBet"->Color(0xFFB7DD69);else->Violet}
private fun strength(v:Double)=when{v>=100.0->"Mișcare foarte puternică";v>=AisiMath.threshold->"Mișcare puternică";v>=60->"Aproape de prag";else->"Sub prag"}
private fun targetName(v:AisiValue,home:String,away:String)=when(v.direction){"Spre 1"->home.ifBlank{"Gazde"};"Spre 2"->away.ifBlank{"Oaspeți"};else->"Nicio direcție"}
@Composable private fun AisiCard(accent:Color=Color.Transparent,content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(SportsVisual.panel,SportsVisual.panelEnd))).border(1.dp,if(accent==Color.Transparent)Color.White.copy(alpha=.07f) else accent.copy(alpha=.30f),RoundedCornerShape(18.dp)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}
@Composable private fun SourcePill(provider:String){
    Text(provider,color=sourceColor(provider),fontSize=12.sp,fontWeight=FontWeight.Bold,modifier=Modifier.clip(RoundedCornerShape(7.dp)).background(sourceColor(provider).copy(alpha=.12f)).padding(horizontal=8.dp,vertical=4.dp))
}
@Composable private fun AisiMeter(score:Double){
    val scale=max(150.0,ceil(score/50.0)*50.0)
    Canvas(Modifier.fillMaxWidth().height(12.dp).semantics{contentDescription="Intensitate "+af(score)+"; prag "+af(AisiMath.threshold)}){
        val y=size.height/2;val end=size.width*(score/scale).coerceIn(0.0,1.0).toFloat();val t=size.width*(AisiMath.threshold/scale).toFloat()
        drawLine(Color.White.copy(alpha=.12f),Offset(0f,y),Offset(size.width,y),strokeWidth=6.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(if(score>=AisiMath.threshold)SelectedGold else Violet,Offset(0f,y),Offset(end,y),strokeWidth=6.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(Color.White,Offset(t,0f),Offset(t,size.height),2.dp.toPx())
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Prag: 75,05",fontSize=11.sp,color=MutedAisi);Text("AISI · puncte, nu %",fontSize=11.sp,color=MutedAisi)}
}
@Composable private fun AisiOdds(first:List<Double>,current:List<Double>){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        listOf("1","X","2").forEachIndexed{i,label->
            val change=(current[i]/first[i]-1)*100
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(SportsVisual.bg.copy(alpha=.7f)).padding(9.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text(label,color=MutedAisi,fontSize=11.sp)
                Text(af(current[i]),fontSize=21.sp,fontWeight=FontWeight.Bold,color=SportsVisual.text)
                Text("de la "+af(first[i]),fontSize=11.sp,color=MutedAisi)
                Text((if(change>0)"+" else "")+af(change,1)+"%",fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=if(change<0)AisiMint else if(change>0)SportsVisual.red else MutedAisi)
            }
        }
    }
}
@Composable private fun AisiScatter(v:AisiValue,provider:String){
    val nearest=remember(v){AisiMath.neighbors(v)}
    var expanded by remember{mutableStateOf(false)}
    val a=AisiMath.archive
    val higher=a.count{it.aisi<v.aisi}
    val tvHigher=a.count{it.tv<v.tv}
    val xmax=max(250.0,ceil(v.aisi/50.0)*50.0+25.0)
    val ymax=max(70.0,ceil(v.tv/10.0)*10.0+5.0)
    Text("Unde se află acest meci?",fontSize=19.sp,fontWeight=FontWeight.Bold)
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Column(Modifier.weight(1f)){Text("$higher / 24",fontSize=29.sp,fontWeight=FontWeight.Bold,color=SelectedGold);Text("cazuri cu AISI mai mic",fontSize=12.sp,color=MutedAisi)}
        Column(Modifier.weight(1f)){Text("$tvHigher / 24",fontSize=29.sp,fontWeight=FontWeight.Bold,color=SportsVisual.text);Text("cazuri cu schimbare 1X2 mai mică",fontSize=12.sp,color=MutedAisi)}
    }
    Text("Schimbarea pieței 1X2 (pp)",fontSize=12.sp,color=MutedAisi)
    Canvas(Modifier.fillMaxWidth().height(242.dp).semantics{contentDescription="Comparație descriptivă cu 24 cazuri istorice; AISI "+af(v.aisi)+", schimbare "+af(v.tv)+" puncte procentuale"}){
        val left=32.dp.toPx();val right=size.width-14.dp.toPx();val top=16.dp.toPx();val bottom=size.height-26.dp.toPx()
        fun pt(x:Double,y:Double)=Offset(left+((right-left)*x/xmax).toFloat(),bottom-((bottom-top)*y/ymax).toFloat())
        val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=0xffb4c0d0.toInt();textSize=11.sp.toPx()}
        for(i in 0..5){val y=ymax*i/5;val p=pt(0.0,y);drawLine(Color.White.copy(alpha=.10f),p,Offset(right,p.y));drawContext.canvas.nativeCanvas.drawText(af(y,0),0f,p.y+3.dp.toPx(),paint)}
        for(i in 0..5){val x=xmax*i/5;val p=pt(x,0.0);drawContext.canvas.nativeCanvas.drawText(af(x,0),p.x-8.dp.toPx(),bottom+17.dp.toPx(),paint)}
        val th=pt(AisiMath.threshold,0.0).x
        for(i in 0..11){val y=top+(bottom-top)*i/12;drawLine(Violet.copy(alpha=.8f),Offset(th,y),Offset(th,y+(bottom-top)/24),1.2.dp.toPx())}
        a.forEach{c->drawCircle(ArchiveRed.copy(alpha=.85f),4.dp.toPx(),pt(c.aisi,c.tv))}
        val current=pt(v.aisi,v.tv)
        drawCircle(SelectedGold.copy(alpha=.18f),14.dp.toPx(),current)
        drawCircle(Color.White,6.5.dp.toPx(),current);drawCircle(SelectedGold,5.dp.toPx(),current)
        paint.color=0xffffd56d.toInt();paint.textSize=11.sp.toPx();paint.isFakeBoldText=true
        val label="ACEST MECI";val labelX=(current.x-paint.measureText(label)/2).coerceIn(left,max(left,right-paint.measureText(label)))
        drawContext.canvas.nativeCanvas.drawText(label,labelX,(current.y-16.dp.toPx()).coerceAtLeast(top),paint)
    }
    Text("Intensitate AISI →",fontSize=12.sp,color=MutedAisi,modifier=Modifier.alignForAisi())
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
        Text("● Arhivă (24)",color=ArchiveRed,fontSize=12.sp,modifier=Modifier.weight(1f));Text("● Acest meci",color=SelectedGold,fontSize=12.sp)
    }
    Text("Punctele roșii sunt cazuri etichetate ca trucate în arhivă. Asemănarea cotelor nu dovedește manipularea.",fontSize=12.sp,lineHeight=17.sp,color=MutedAisi)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable{expanded=!expanded}.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
        Text(if(expanded)"Ascunde comparația detaliată" else "Vezi 3 cazuri apropiate",fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=Violet,modifier=Modifier.weight(1f));Text(if(expanded)"⌃" else "›",fontSize=20.sp,color=Violet)
    }
    if(expanded){
        nearest.forEach{c->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Caz #"+c.id,color=ArchiveRed,fontSize=13.sp,fontWeight=FontWeight.Bold);Text("AISI "+af(c.aisi)+" · "+af(c.tv)+" pp",fontSize=12.sp,color=MutedAisi)}}
        Text("Referința din arhivă este teoretică; la meciul actual este prima cotă observată. Comparație numerică exploratorie, fără estimarea riscului real.",fontSize=12.sp,lineHeight=17.sp,color=MutedAisi)
    }
}
// Keep the chart label visually centered without requiring a ColumnScope modifier here.
private fun Modifier.alignForAisi()=this.fillMaxWidth()
@Composable internal fun AisiMatchPanel(provider:String,first:List<Double>?,current:List<Double>?,observed:Long,kickoff:Long,history:List<AisiQuote>,extreme:Long,notice:String="",home:String="",away:String="",ranked:AisiQuote?=null){
    val now=System.currentTimeMillis()
    val supplied=if(current!=null)listOf(AisiQuote(observed,current)) else emptyList()
    val clean=remember(history,kickoff,first,current,observed,ranked){
        (history+supplied+listOfNotNull(ranked)).filter{it.time>0&&it.time<kickoff&&it.time<=now+5000&&AisiMath.score(first,it.odds)!=null}
            .groupBy{it.time}.filterValues{rows->rows.map{it.odds}.distinct().size==1}.values.map{it.first()}.sortedBy{it.time}
    }
    val latest=clean.lastOrNull()
    val v=AisiMath.score(first,latest?.odds)
    val track=remember(clean,first){clean.mapNotNull{q->AisiMath.score(first,q.odds)?.let{q.time to it.aisi}}}
    val crossed=track.firstOrNull{it.second>=AisiMath.threshold}?.first
    val detectionQuote=clean.firstOrNull{it.time==extreme}
    val atDetection=AisiMath.score(first,detectionQuote?.odds)
    var technical by remember{mutableStateOf(false)}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        AisiCard(Violet){
            Row(verticalAlignment=Alignment.CenterVertically){SourcePill(provider);Spacer(Modifier.weight(1f));Text(if(latest!=null&&now-latest.time<=360000&&kickoff>now)"Ultima observație" else "Captură istorică",fontSize=11.sp,color=MutedAisi)}
            if(v==null||latest==null||first==null){Text("Date premeci insuficiente pentru AISI.",fontSize=15.sp,color=MutedAisi);return@AisiCard}
            Text(strength(v.aisi),fontSize=19.sp,fontWeight=FontWeight.Bold,color=if(v.aisi>=AisiMath.threshold)SelectedGold else Violet)
            Row(verticalAlignment=Alignment.Bottom){Text(af(v.aisi),fontSize=44.sp,fontWeight=FontWeight.Bold,color=SportsVisual.text);Text(" AISI",fontSize=16.sp,color=Violet,modifier=Modifier.padding(bottom=7.dp))}
            AisiMeter(v.aisi)
            Text("Mișcarea cotelor favorizează: "+targetName(v,home,away),fontSize=15.sp,lineHeight=21.sp,fontWeight=FontWeight.SemiBold)
            Text("Actualizat: "+at(latest.time),fontSize=12.sp,color=MutedAisi)
            AisiOdds(first,latest.odds)
            if(extreme>0){HorizontalDivider(color=Color.White.copy(alpha=.10f));Text("Cutremur Extrem · "+hour(extreme)+(if(atDetection!=null)" · AISI "+af(atDetection.aisi) else ""),fontSize=13.sp,color=SelectedGold)}
        }
        if(v!=null)AisiCard{AisiScatter(v,provider)}
        AisiCard{
            Text("Cum a evoluat mișcarea?",fontSize=18.sp,fontWeight=FontWeight.Bold)
            if(notice.isNotBlank())Text(notice,fontSize=12.sp,color=MutedAisi)
            if(track.size<2){Text("Istoric verificat insuficient.",fontSize=13.sp,color=MutedAisi);return@AisiCard}
            if(crossed!=null&&extreme>0&&extreme>=crossed)Text(((extreme-crossed)/60000).toString()+" min înainte de Extrem",fontSize=21.sp,fontWeight=FontWeight.Bold,color=SelectedGold)
            else if(crossed!=null)Text("Prag observat la "+hour(crossed),fontSize=17.sp,fontWeight=FontWeight.Bold,color=Violet)
            val lo=track.first().first;val hi=track.last().first
            val top=max(100.0,track.maxOf{it.second}*1.12)
            Canvas(Modifier.fillMaxWidth().height(160.dp).semantics{contentDescription="Evoluție AISI, "+track.size+" observații"}){
                val left=27.dp.toPx();val bottom=size.height-18.dp.toPx()
                fun pt(t:Long,n:Double)=Offset(left+((t-lo).toDouble()/(hi-lo).coerceAtLeast(1L).toDouble()*(size.width-left-5.dp.toPx())).toFloat(),bottom*(1-n/top).toFloat())
                val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=0xffb4c0d0.toInt();textSize=10.sp.toPx()}
                for(j in 0..3){val y=bottom*j/3;drawLine(Color.White.copy(alpha=.09f),Offset(left,y),Offset(size.width,y));drawContext.canvas.nativeCanvas.drawText(af(top*(1-j/3.0),0),0f,y.coerceAtLeast(10.dp.toPx()),paint)}
                val y=pt(lo,AisiMath.threshold).y;drawLine(ArchiveRed.copy(alpha=.7f),Offset(left,y),Offset(size.width,y),1.dp.toPx())
                for(i in 1 until track.size)drawLine(Violet,pt(track[i-1].first,track[i-1].second),pt(track[i].first,track[i].second),2.5.dp.toPx())
                if(extreme in lo..hi){val x=pt(extreme,0.0).x;drawLine(SelectedGold,Offset(x,0f),Offset(x,bottom),1.5.dp.toPx())}
                drawCircle(Violet,4.dp.toPx(),pt(hi,track.last().second))
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(at(lo),fontSize=11.sp,color=MutedAisi);Text(at(hi),fontSize=11.sp,color=MutedAisi)}
            Text("● AISI    ─ Prag 75,05    │ Extrem",fontSize=11.sp,color=MutedAisi)
            HorizontalDivider(color=Color.White.copy(alpha=.10f))
            Text("Maxim observat: "+af(track.maxOf{it.second})+" · "+track.size+" capturi",fontSize=13.sp)
            Text("Prima captură peste prag: "+(crossed?.let{at(it)}?:"—"),fontSize=12.sp,color=MutedAisi)
        }
        AisiCard{
            Row(Modifier.fillMaxWidth().clickable{technical=!technical},verticalAlignment=Alignment.CenterVertically){Text("Detalii pentru analiză",fontSize=15.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text(if(technical)"⌃" else "›",color=Violet,fontSize=20.sp)}
            if(technical&&v!=null){
                Text("Schimbare 1X2: "+af(v.tv)+" puncte procentuale",fontSize=13.sp)
                Text("Fenomen X (variație): "+af(v.deltaX)+" pp",fontSize=13.sp)
                Text("AISI măsoară deplasarea raportului cotelor 1 și 2, nu șansa de câștig. Nu măsoară banii pariați.",fontSize=12.sp,lineHeight=17.sp,color=MutedAisi)
            }
        }
    }
}
private data class AisiRadarRow(val provider:String,val home:String,val away:String,val route:String,val kickoff:Long,val observed:Long,val value:AisiValue,val first:List<Double>,val current:List<Double>)
private fun radarRows(sb:JSONObject?,direct:JSONObject?,now:Long):List<AisiRadarRow>{
    val result=mutableListOf<AisiRadarRow>()
    sb?.optJSONArray("rows").objectsAisi().forEach{r->
        val id=r.optString("sb_event_id").ifBlank{r.optString("event_id")}
        val ko=epoch(r.optString("kickoff_utc"));val obs=epoch(r.optString("observed_utc"))
        val names=r.optString("fixture").split("·",limit=2)
        val first=AisiMath.objectOdds(r,listOf("o1","ox","o2"));val current=AisiMath.objectOdds(r,listOf("current1","currentx","current2"))
        val v=AisiMath.score(first,current)
        if(id.matches(Regex("[0-9]{1,16}"))&&ko>now&&obs>0&&now-obs in -5000L..180000L&&v!=null&&first!=null&&current!=null&&names.size==2&&names.all{it.isNotBlank()})result.add(AisiRadarRow("Superbet",names[0].trim(),names[1].trim(),"sb-match:"+id+":aisi",ko,obs,v,first,current))
    }
    direct?.optJSONArray("sources").objectsAisi().forEach{ s->
        val source=s.optString("source")
        if(source !in listOf("NESINE","ELITBET")||!s.optBoolean("native_rank_verified"))return@forEach
        val provider=if(source=="NESINE")"Nesine" else "ElitBet"
        (s.optJSONArray("rows").objectsAisi()+s.optJSONArray("top3").objectsAisi()).forEach{r->
            val ko=r.optLong("kickoff_ms");val obs=r.optLong("observed_ms");val id=r.optString("event_id")
            val first=AisiMath.arrayOdds(r.optJSONArray("first_odds"));val current=AisiMath.arrayOdds(r.optJSONArray("odds"));val v=AisiMath.score(first,current)
            if(id.matches(Regex("[0-9]{1,16}"))&&ko>now&&obs>0&&now-obs in -5000L..360000L&&v!=null&&first!=null&&current!=null&&DirectRadarNotifier.nativeIdentity(r,source)&&r.optString("price_status")!="PUSH_PROVISIONAL"&&r.optString("home").isNotBlank()&&r.optString("away").isNotBlank())result.add(AisiRadarRow(provider,r.optString("home"),r.optString("away"),"direct-match:"+provider+":"+id+":"+ko+":aisi",ko,obs,v,first,current))
        }
    }
    return result.sortedByDescending{it.observed}.distinctBy{it.route}.sortedByDescending{it.value.aisi}
}
// Presentation-only grouping: ordered exact normalized names + same kickoff, no fuzzy join or shared event identity.
private fun nameKey(s:String):String=s.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+")," ").trim().replace(Regex(" (fc|sc)$"),"")
private fun groupRows(rows:List<AisiRadarRow>):List<List<AisiRadarRow>> =
    rows.groupBy{r->nameKey(r.home)+"|"+nameKey(r.away)+"|"+r.kickoff}.values.flatMap{g->
        if(g.map{it.provider}.distinct().size==g.size)listOf(g.sortedByDescending{it.value.aisi}) else g.map{listOf(it)}
    }.sortedByDescending{it.first().value.aisi}
@Composable private fun RadarMatchCard(group:List<AisiRadarRow>,open:(String)->Unit){
    val r=group.first()
    AisiCard(if(r.value.aisi>=100)SelectedGold else if(r.value.aisi>=AisiMath.threshold)Violet else Color.Transparent){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(strength(r.value.aisi),fontSize=12.sp,fontWeight=FontWeight.Bold,color=if(r.value.aisi>=100)SelectedGold else Violet,modifier=Modifier.weight(1f))
            Text(at(r.kickoff).substringBeforeLast(":"),fontSize=12.sp,color=MutedAisi)
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){SportsTeamMark(r.home);Text(r.home,fontSize=16.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f),maxLines=2,overflow=TextOverflow.Ellipsis)}
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){SportsTeamMark(r.away);Text(r.away,fontSize=16.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f),maxLines=2,overflow=TextOverflow.Ellipsis)}
            }
            Column(horizontalAlignment=Alignment.End){Text(af(r.value.aisi,1),fontSize=30.sp,fontWeight=FontWeight.Bold,color=SportsVisual.text);Text("AISI maxim",fontSize=11.sp,color=MutedAisi)}
        }
        val idx=if(r.value.direction=="Spre 1")0 else 2
        if(r.value.direction!="Neutru")Text(targetName(r.value,r.home,r.away)+" · "+af(r.first[idx])+" → "+af(r.current[idx]),fontSize=13.sp,color=MutedAisi)
        HorizontalDivider(color=Color.White.copy(alpha=.09f))
        group.forEach{q->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).clickable{open(q.route)}.background(SportsVisual.bg.copy(alpha=.45f)).padding(horizontal=9.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                SourcePill(q.provider);Text("AISI "+af(q.value.aisi,1),fontSize=14.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text(hour(q.observed),fontSize=11.sp,color=MutedAisi);Text("›",fontSize=21.sp,color=Violet)
            }
        }
        if(group.size>1)Text("Surse grupate după echipe și oră; fișe independente.",fontSize=11.sp,color=MutedAisi)
        TextButton(onClick={open(r.route)},modifier=Modifier.fillMaxWidth().heightIn(min=44.dp),contentPadding=PaddingValues(0.dp)){Text("Compară cu arhiva  ›",color=Violet,fontSize=14.sp,fontWeight=FontWeight.Bold)}
    }
}
@Composable internal fun AisiRadarPage(activity:MainActivity,back:()->Unit,open:(String)->Unit){
    var sb by remember{mutableStateOf<JSONObject?>(HomeRankCache.snapshot(activity,HomeRankCache.SB))}
    var direct by remember{mutableStateOf<JSONObject?>(HomeRankCache.snapshot(activity,HomeRankCache.DIRECT))}
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    var source by remember{mutableStateOf("Toate")}
    var all by remember{mutableStateOf(false)}
    var info by remember{mutableStateOf(false)}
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
    val signals=rows.count{it.value.aisi>=AisiMath.threshold}
    val shown=remember(rows,source,all){groupRows(rows.filter{(source=="Toate"||it.provider==source)&&(all||it.value.aisi>=AisiMath.threshold)}).take(60)}
    Column(Modifier.fillMaxSize().background(SportsVisual.backdrop()).padding(horizontal=12.dp)){
        Row(Modifier.fillMaxWidth().heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically){Text("AISI Radar",fontSize=26.sp,fontWeight=FontWeight.Bold,color=SportsVisual.text,modifier=Modifier.weight(1f));TextButton(onClick={info=!info}){Text("ⓘ",color=Violet,fontSize=24.sp)}}
        LazyColumn(Modifier.fillMaxWidth().weight(1f),verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(bottom=12.dp)){
            item{
                AisiCard(Violet){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){Text(signals.toString(),fontSize=40.sp,fontWeight=FontWeight.Bold,color=Violet);Text("semnale peste prag",fontSize=14.sp,fontWeight=FontWeight.SemiBold)}
                        Column(horizontalAlignment=Alignment.End){Text(rows.size.toString(),fontSize=27.sp,fontWeight=FontWeight.Bold);Text("observații de cote",fontSize=12.sp,color=MutedAisi)}
                    }
                    Text("Mișcări neobișnuite ale cotelor premeci",fontSize=13.sp,color=MutedAisi)
                    if(info)Text("AISI este un indicator experimental al mișcării cotelor, nu un verdict de manipulare. Sunt analizate numai datele disponibile în clasamentele existente; acoperirea totală nu este confirmată.",fontSize=12.sp,lineHeight=17.sp,color=MutedAisi)
                }
                Spacer(Modifier.height(9.dp))
                SportsSegments(listOf("Toate","Superbet","Nesine","ElitBet"),source){source=it}
                Row(Modifier.fillMaxWidth().padding(vertical=3.dp),verticalAlignment=Alignment.CenterVertically){Text(if(all)"Toate observațiile" else "Semnale peste prag",fontSize=14.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f));Text("Toate",fontSize=11.sp,color=MutedAisi);Switch(checked=all,onCheckedChange={all=it})}
            }
            if(shown.isEmpty())item{Text(if(rows.isEmpty())"Nu sunt cote premeci proaspete în cache." else "Niciun semnal în filtrul ales.",fontSize=14.sp,color=MutedAisi,modifier=Modifier.padding(12.dp))}
            itemsIndexed(shown,key={_,g->g.first().route}){_,g->RadarMatchCard(g,open)}
        }
    }
}
