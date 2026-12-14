package ro.drix.pulse
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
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
    fun backdrop(accent:Color=Color(0xFF253E60))=Brush.verticalGradient(listOf(accent,bg,bg),endY=800f)
    fun card()=Brush.linearGradient(listOf(panel,panelEnd))
    fun hero(home:Color,away:Color)=Brush.horizontalGradient(listOf(home,Color(0xFF18212E),away))
}
