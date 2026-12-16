package ro.drix.pulse
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.Composable
import java.util.Locale
import androidx.compose.animation.core.CubicBezierEasing
internal object SportsVisual {
    val bg=Color(0xFF0B1018)
    val panel=Color(0xFF192331)
    val panelEnd=Color(0xFF111A26)
    val text=Color(0xFFF6F8FC)
    val muted=Color(0xFFB7C4D4)
    val blue=Color(0xFF83D3FF)
    val red=Color(0xFFFF8B9C)
    val green=Color(0xFF82E6BB)
    val gold=Color(0xFFF4C87D)
    val segment=Color(0xFF101A27)
    val selection=Color(0xFF344A63)
    val shape=RoundedCornerShape(20.dp)
    val smallShape=RoundedCornerShape(12.dp)
    val easing=CubicBezierEasing(.18f,.83f,.2f,1f)
    val pageTitle=26.sp
    val routeDuration=340
    fun backdrop(accent:Color=Color(0xFF253E60))=Brush.verticalGradient(listOf(accent,bg,bg),endY=800f)
    fun card()=Brush.linearGradient(listOf(panel,panelEnd))
    fun hero(home:Color,away:Color)=Brush.horizontalGradient(listOf(home,Color(0xFF18212E),away))
}

@Composable internal fun SportsMatchBar(back:()->Unit,reload:()->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
        TextButton(onClick=back,contentPadding=PaddingValues(horizontal=4.dp)){Text("‹ Înapoi",color=SportsVisual.blue,fontSize=14.sp,fontWeight=FontWeight.Bold)}
        Spacer(Modifier.weight(1f))
        Text("Fișa meciului",fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=SportsVisual.text)
        Spacer(Modifier.weight(1f))
        TextButton(onClick=reload,modifier=Modifier.size(48.dp),contentPadding=PaddingValues(0.dp)){Text("↻",fontSize=24.sp,color=SportsVisual.blue)}
    }
}
@Composable internal fun SportsTeamMark(name:String){
    Box(Modifier.size(40.dp).clip(SportsVisual.smallShape).background(Color.White.copy(alpha=.12f)),contentAlignment=Alignment.Center){
        Text(name.trim().split(Regex("\\s+")).take(2).joinToString(""){it.take(1)}.uppercase(Locale.ROOT).ifBlank{"—"},fontSize=15.sp,color=SportsVisual.text,fontWeight=FontWeight.Bold)
    }
}
@Composable internal fun SportsMatchHero(league:String,whenText:String,home:String,away:String,homeScore:String?,awayScore:String?,phase:String,live:Boolean,source:String,homeColor:Color,awayColor:Color,modifier:Modifier=Modifier,progress:Float?=null,homeMark:@Composable ()->Unit={SportsTeamMark(home)},awayMark:@Composable ()->Unit={SportsTeamMark(away)},extra:@Composable ColumnScope.()->Unit={}){
    Column(Modifier.fillMaxWidth().clip(SportsVisual.shape).background(SportsVisual.hero(homeColor,awayColor)).border(1.dp,Color.White.copy(alpha=.10f),SportsVisual.shape).then(modifier).padding(14.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(9.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text(league.ifBlank{"Fotbal"},fontSize=12.sp,fontWeight=FontWeight.Medium,color=SportsVisual.muted,modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(whenText,fontSize=11.sp,color=SportsVisual.muted)
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)){
                Box(Modifier.height(44.dp),contentAlignment=Alignment.Center){homeMark()}
                Box(Modifier.fillMaxWidth().heightIn(min=48.dp),contentAlignment=Alignment.TopCenter){Text(home,fontSize=17.sp,lineHeight=21.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,maxLines=3,overflow=TextOverflow.Ellipsis,color=SportsVisual.text)}
            }
            Column(Modifier.weight(1.05f).padding(top=3.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)){
                Text(phase,fontSize=11.sp,fontWeight=FontWeight.Bold,color=if(live)SportsVisual.green else SportsVisual.text,textAlign=TextAlign.Center,maxLines=2)
                val score=if(homeScore!=null&&awayScore!=null)homeScore+" – "+awayScore else if(phase=="PROGRAMAT")"VS" else "—"
                AnimatedContent(targetState=score,label="Shared match score"){s->Text(s,fontSize=34.sp,fontWeight=FontWeight.Bold,color=SportsVisual.text,maxLines=1)}
            }
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)){
                Box(Modifier.height(44.dp),contentAlignment=Alignment.Center){awayMark()}
                Box(Modifier.fillMaxWidth().heightIn(min=48.dp),contentAlignment=Alignment.TopCenter){Text(away,fontSize=17.sp,lineHeight=21.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,maxLines=3,overflow=TextOverflow.Ellipsis,color=SportsVisual.text)}
            }
        }
        if(progress!=null)LinearProgressIndicator(progress={progress.coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(4.dp),color=SportsVisual.green,trackColor=Color.White.copy(alpha=.16f))
        if(source.isNotBlank())Text(source,fontSize=12.sp,color=SportsVisual.muted,textAlign=TextAlign.Center)
        extra()
    }
}
