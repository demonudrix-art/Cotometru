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
private const val LOGO = "UklGRkYNAABXRUJQVlA4IDoNAADQTACdASoAAQABPrVSok0nKKcrqfJ6kXAWiWJu1TnpAtX+gG+jlgIwbnZ4nISh2w/VfrPz6/MeW10P5z/9/6vfML/VPpneYb9d/3U97j0wf5X1Bf8V/yOtI9A/y4PZu/c79w/aQ//+sDxoaq4U0vcxm5Obei6jaYAG5ioWSQkwU1xl2NM2uf9FO4nBRu1xw3jhjWVD7O+zWK3YBuvk8VbSdyjpw7NXz/Om62vGizDPmpgCoDPvKvbVyuWXsZfR2YqIfs9P/lf+gpIfRq2vaPT37I472jXcb4Qdpbk2tMHK34IYMYQ0kgMBaIXzPSkcSSayTlGK/NqT8Mugv/+xgO2nJwKGd4n6PdzbvypdRpsl9ua3USIqMcrv9IrbYAw1PWfkGJgt4f46ebjVXMv5MySJ6/Mm7Zmwh6RWxL3LktGHBwhkzgI7h8VdP8hYR56BUYK2tjtX9tAKeL/6fL4mVLKCffa3BuCRjK1Ib6cjW0lmF1auk0q4OVdVdpMQx681wXpxSvcxnSZET6gmbrzPnuQWWgftD1wbrV/h1CFAu2ZM2O1Lf9xU69lEzryya78PH3g4XQsoEk0HoiMvmXBl/EN8ty4rF7+uO+yYVnP3X/g1c3im4onF+bXCMJ+l2vFkemxNRiehpWtZj+5USgzJUiC/b+ZXZATtUkumT4v+6gExshAzrSrNm1WaJ1v/uBlxNGv6DOkKEIsBwTJZMEolmRm+8FurOdD4gZRdl02P7sap37b40MFTsVVmbbyhR3/lIs33elKK2/zdKB2COc6V/nLsA4Hria3dpf+LLmiqTZecIfw0sKDdx0VKMje8yfzgAAD9oigoxX4KmOjZpDysTHM9ZFVqJzh++gmZjcr/MJQUkAbAJ+OAaH74rhFyizjXOK5BonQyRsnvjDqHH45Da4Z8npVlipCvrwxGiQ4IMhnc6ja/gUA0cx6nJpEznJt1VdnPhiGMFNjlwEzaF0UNlDJuSR+GV9d3F2M4XwX+UJXzrTi/Qr+d8fGwTVG/23lJwi69g7DIcXWAnnTkcaXC4e1Uf0uJvKuXPjmqgv3qW4nvFKwYsqVXEI+NY2+r2SsAuyV+0tozjiYnd/p+LoP+/1vlcz+VgR+tessTCeZeQmzdEPwyJ06SjI0az0n/KKDwHNAKdUunP3KQ6ZBIcaXjINkqIeCoh0fXpEuuLjIVORm2e2Y51lLXWUhrP1Dvzd7nmgRm45OvVTRwSbkEs6XX9oe5edbEa24mQ16EaePMR7xiifOCj14y6h2Se3LOHy4pSR+wGccCLXZW5cIRA6GOZGvkueKd6yzlEmqTO2THuQdx6BMYUJQWaNEe40RmR+volL/k8q5B6MXAruEC8q8P+Tmvpq8KDRqbgj+Uf+ig7NXiC0ah7G5ry1fTbBeh9swz72EZbZXY1UYj/ds4IYDlE4T/tZrkIl+WfZ54v/0R5r/fBd3vLOkpIqRkGI9WD+LJwVIsLn5/C1Ks46SosrjjdsieH4dkDntF8VJj34f3JiRW5lXm2YA/8F86H2QOXLfTXARIOkq6PcR0+px7+W+ql7Or35SA3PaAU+ZpTqvq5eFhOvFWycFCtGEBZKdOvYwcsfgM8dob7032VZqVRZfuBiZVOi6vFX4yRaCfM+NhdY2h4hMgC7baOWJZ3NkmRC1NYWjdPfHqxU3SMRBPKJc4YlJCHbACZi35vloJoeSwJW9c/naqAQGqst58pOntsNeIBptMqlyb332y4ZQaQZ0lPBJNM9bAnczXcB2t/OZ3x3Gbw/gN8on1BjkuJexM2lv5IkYNxDSNYq5DYX74rCI816NmcLS+qvVIvNEzIU9927OJ9lV8iYwxleiDs1Okrk2O5Pcgzv+iaTp9BaxU26+xFndhj/77fZE2UIniMueRBFPyGQUwzExHmiuBSYs/7rN62M/Lbc0JtPjr6IV7hcexR5QZl4oqyvSj4NneRt55emip6abH7kGOcubeRBG87mffy1A4RWm0s7eFfa5nhkzEkxpBtwPs7BLcBfWiDDtC8xRMZr4Y75TAabPyDeGdwQ3fQQC+P63q11C0jCwV6vEFnnpnXGteFlTQRj33R29XIw623BbV9n2JSZgwzVj0ABUP2sfwOkhC8OMM+/FwNz385YgrJobuoCoTkI1imONespHO2gGiVU+T5Kc2YCrWHS4dYeUGPpFG2RV3ei9S9cRzp55+xnMgNgAPtE6ajimK6b6ZJWwFBPJwVqiUHYOxTjdZbnMPOmE798FlpLf7/CawABgTMuTFq//e+A1C4t6hjrKz7Q71qRi1DYHpno6j8yhNSDUu7MTRMcDVNPXcnubLGhpFaVT5XXEDPnrADGhb+Dvk6FlkaU4RtyOF/FtL04qUH4co6P2eEnaMCRXH9vLSecwwlhx1Nx+UqAeIyOSvxAMtAgbqZuInHW9Uv7iQYJ/L8yMGGEoNLxUqxakpy/KxRsPFHamLy6hYs1k6DlQytHbiccUEWaHUgKYlJwibXiuUfZxebmM17lj1sOQKanEKJ1SJ6cYcb/7zUTp0sOttB0NRddFsp2fIC6c8Xn2baNoYGGnp4Zb4kfxh71Mpczg6+DTt1tG3H17v1vDor7XitAV9UxWn8bihvDwqm12l0FIwRI60YM9FJ68/6yOjNFaPE3DS+/uRgI8G+qLjEGzEat+A7J8H4uY1t0QK8T8rQtzeLD02X+6XXTnSYx9O4caBqTEVBSeuqyWRq8CndqQ2rO152fwHDHHPyOiCwxvNyA4/xO9OMnjGMznldWOESgQETJDtYuAaVv3N9vJc9dxZocpXR+FywfOKNzVjzZmKkRcaLnqvDz3XO+XlncGVwcVB1BVC9Uvjm8pON4MkDvzahCjeLMRuZkP1ZKj9DZ2jp1SMZOwnXnO/b9Uql2tz8RsO3/RZgu2z33ca9w4c+XeIi6lHvtFcc1FpbuvWGrRX9w3uMFTg4DP6xc//icrfx+NOuZi49AzYOQzWiT612lj4vgVJkL6SU7oLzq2ird84GMe7jfLKzba0NJzovIo+X+leKhrwQIRsj80gy2XeN4wWVqEZPwv+N2XJidQYO3iczi3eyU2GnEu8sUPTJwGqH7iRDrnDO+//0G20uL0otnJImfHRIMI4l36nKzLggNmq5mp26hNqtY6NU4fo7rmRUtdknPB2bjTt7lSIEXrGE95aAnjmB/p7RNa9gFN3WBXEkwBbvawZOSW1nJEnTx6/3rkHdIunGqpgM58eGXrJ5abMWh9eTVe89ycKSGLIvJ1B/dPQe93NYR7MzEeB1Wb98I4wo9Ce6lI7+clyhDB4J4m+9ExiK3Zi9Cg1Gni4rtJ8WiQqYThSq4/+KMvbv135Sm1SjKg+N5Vdfa5tWyQqAMef9tl5UUE6zaA7+ChEyFZrRZG+awKuUYS/XRYu1nebl1kzj46qFcBcOaE7bW2lRYDxVidX8CwbPIOKVm/xkI62sThqv16S32h+UduC0+xeyFoexBegNbCxALw4Fa6YTJtDxcvp42okDlvE61ptRjvHRTDCNrsf0t/mZ4qm1TXi9MK4rvViQktdZvbpZGzkMTLiD9XlKl++pYIndkG+46kGqDKQ/tRSjmo0d/gShdOP0++TBylZvJC/50tu4wrO2WhHFrl2E6TZlSYMgmhKO3NErnj7bz/fE71vDGn/8WOh+lNu2A32ekz1GOZEGm4YsCEYY2DTHH1e3kpWGv/yz4YTtxILQF84Iq0OUiTprMJcfPofnikw9v6SiJpr7vIZcM1Zj7ZM488Qo3v0IIl8T6aluqZ9w/6scFq+hyT7r+EN1Vh7Ej9mIK0oFma7FCpwljeZZR5p4G7WZ7wElBUTxepal3x/69rPsxIsC3rO4hvR3K5NNX96fM/3DR08HW9tLvGwcDpC5CXoSTCFxJZsVGy5Jw/5zAnOTMwN6yVW9fNHMwB9aHHou30G109NRVY9X+sqSdvFXNIuEvI1xP/fd/eyXuBaZjT42xOp6VT1wRZSaBe7PsVknDjvcJ2PEum7PgIYJi5I59536HpjBICO6IkDmzaAzxwfM12tp9DLayIS++4prbVrxKiAOc24KKmlNr3jDCdq8releADCzzNmGIifhzww7pgTB491hU6pW9abGqrwXgAwSYB2ur9jUTDcHEdqYMgFVN5eaYUB5sCt0RSwiKHm36h6OhclEJb9N0Q6vDWvO6qwIbnltX9NKULJ9uSWLxQrrPKZu5ZeQg2/MKfyLcQwAARydjSKnkWSSCL69XOKu/jlxE4NPsQ1O5I7sPJFOHXK8ad430uLX6eZc9y8D8jQuw9wmqZ30991x1gpJJHMaCVPDJ5y07wDfdDHfVnk0jc5N/yrIAX4UYrI3jKNoegB3IHrokcEHHt59r0OiGs+Gm90ruQF6yBBCDY5hyIDgG/53ZXi1aZ8u7Ss0Ft5nrPVBFZMVd3sOq1c7DYYPwRzyjWUhklJtYGlFFHs23LqwUf21eloOgOrqIdIh0dlkjrtOE2JyAL42/cActvVd495+SkYPOBwBbMrcsAAAA=="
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

class SportsPreviewActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.statusBarColor=0xFF103A35.toInt()
        window.navigationBarColor=0xFF080B10.toInt()
        setContent{
            MaterialTheme(colorScheme=darkColorScheme(primary=Green,onPrimary=Ink,background=Ink,onBackground=White,surface=Panel,onSurface=White,onSurfaceVariant=Soft,secondaryContainer=Color(0xFF25424B),onSecondaryContainer=White)){
                Surface(Modifier.fillMaxSize(),color=Ink,contentColor=White){PreviewHome()}
            }
        }
    }
}

@Composable private fun PreviewHome(){
    val ctx=LocalContext.current
    var token by remember{mutableStateOf("")}
    var entry by remember{mutableStateOf("")}
    var authDialog by remember{mutableStateOf(false)}
    var overview by remember{mutableStateOf<JSONObject?>(null)}
    var health by remember{mutableStateOf<JSONObject?>(null)}
    var newsCount by remember{mutableStateOf("—")}
    var breakCount by remember{mutableStateOf("—")}
    var error by remember{mutableStateOf("")}
    var loading by remember{mutableStateOf(false)}
    var revision by remember{mutableIntStateOf(0)}
    var page by remember{mutableStateOf("monitor")}
    var pulseOpen by remember{mutableStateOf(false)}
    var paperOpen by remember{mutableStateOf(false)}
    val hItems=health?.optJSONArray("items")?.objs().orEmpty()
    val perf=overview?.optJSONObject("performance")
    val paper=overview?.optJSONArray("paperTickets")?.objs().orEmpty()
    fun stable(){
        val launch=ctx.packageManager.getLaunchIntentForPackage("ro.drix.pulse")
        if(launch!=null)ctx.startActivity(launch) else error="Aplicația stabilă nu este instalată."
    }
    fun open(p:String){
        if(p=="monitor"){page=p;return}
        if(token.isBlank()){authDialog=true;return}
        page=p
    }
    BackHandler(enabled=page!="monitor"){page="monitor"}
    LaunchedEffect(token,revision){
        if(token.isBlank()){overview=null;health=null;newsCount="—";breakCount="—";return@LaunchedEffect}
        loading=true;error=""
        try{
            overview=read("/api/mobile/cutremur-overview",token)
            health=read("/api/mobile/cutremur-health",token)
            try{newsCount=read("/api/news-first?graph=0").optJSONObject("stats")?.txt("active")?.let{if(it.isBlank())"—" else it+" active"}?:"—"}catch(e:CancellationException){throw e}catch(_:Exception){}
        }catch(e:CancellationException){throw e}catch(e:Exception){error="Acces sau date indisponibile: "+(e.message?:"eroare")}
        finally{loading=false}
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF124743),Color(0xFF172B43),Ink,Ink),endY=1000f))){
        AnimatedContent(page,label="sports-home-route",modifier=Modifier.weight(1f)){current->
            if(current=="monitor"){
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(15.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        val bitmap=remember{val b=Base64.decode(LOGO,Base64.DEFAULT);BitmapFactory.decodeByteArray(b,0,b.size)?.asImageBitmap()}
                        if(bitmap!=null)Image(bitmap,"Sigla SB Radar",Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)){
                            Text("SB RADAR",fontSize=23.sp,fontWeight=FontWeight.Bold,color=White)
                            Text("Cutremur Extrem",fontSize=11.sp,color=Color(0xFFC1D9D3))
                        }
                        Text(if(overview==null)"NECONFIRMAT" else if(overview!!.optBoolean("enabled"))"● Activ" else "Oprit",color=if(overview?.optBoolean("enabled")==true)Green else Soft,fontSize=10.sp)
                        TextButton(onClick={if(token.isBlank())authDialog=true else revision++},modifier=Modifier.size(42.dp),contentPadding=PaddingValues(0.dp)){Text("↻",fontSize=22.sp)}
                    }
                    Text(if(token.isBlank())"PREVIZUALIZARE · fără acces la date" else "Actualizare: "+clock(overview?.txt("now").orEmpty()),fontSize=10.sp,color=Soft)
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
                    Row(Modifier.fillMaxWidth().clip(R).background(Color.White.copy(alpha=.045f)).padding(3.dp)){
                        listOf("monitor" to "Monitor","radar" to "Radar","archive" to "Arhivă").forEach{(key,label)->Box(Modifier.weight(1f).height(35.dp).clip(RoundedCornerShape(10.dp)).background(if(key=="monitor")Color.White.copy(alpha=.10f)else Color.Transparent).clickable{open(key)},contentAlignment=Alignment.Center){Text(label,fontSize=12.sp,color=if(key=="monitor")White else Soft,fontWeight=FontWeight.SemiBold)}}
                    }
                    NavCard("top3","Top 3 · Mișcări de cote","Superbet",Color(0xFF20534A),Color(0xFF1C303F),Green){open("top3")}
                    NavCard("breaking","Breaking News",breakCount,Color(0xFF53303B),Color(0xFF302B40),Color(0xFFFF9DA8)){open("breaking")}
                    NavCard("news","News First Radar",newsCount,Color(0xFF254962),Color(0xFF242F46),Color(0xFFA1C9FF)){open("news")}
                    Performance(perf)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Stat("Active / în așteptare",number(overview.number("pending")),Modifier.weight(1f)){open("archive")}
                        val total=overview.number("total");val pending=overview.number("pending")
                        Stat("Meciuri încheiate",number(if(total!=null&&pending!=null)(total-pending).coerceAtLeast(0.0)else null),Modifier.weight(1f)){open("archive")}
                    }
                    Column(Modifier.fillMaxWidth().clip(R).background(Color(0xFF1A2430))){
                        Row(Modifier.fillMaxWidth().clickable{paperOpen=!paperOpen}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                            Text("Bilete simulate",fontWeight=FontWeight.SemiBold,fontSize=13.sp,modifier=Modifier.weight(1f))
                            Text(if(overview==null)"—" else paper.size.toString(),color=Soft,fontSize=12.sp);Text(if(paperOpen)"  ⌃" else "  ⌄",color=Soft)
                        }
                        if(paperOpen){if(overview==null)Text("Date indisponibile.",color=Soft,fontSize=12.sp,modifier=Modifier.padding(12.dp))
                            else if(paper.isEmpty())Text("Niciun bilet simulat în curs.",color=Soft,fontSize=12.sp,modifier=Modifier.padding(12.dp))
                            else paper.forEach{r->Column(Modifier.fillMaxWidth().padding(12.dp)){Text(r.txt("fixture").replace("·"," — "),fontWeight=FontWeight.SemiBold);Text("Stare: "+r.txt("result_status"),fontSize=11.sp,color=Soft)}}}
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        OutlinedButton(onClick={authDialog=true},modifier=Modifier.weight(1f)){Text(if(token.isBlank())"Acces de test" else "Schimbă accesul",fontSize=11.sp)}
                        OutlinedButton(onClick={stable()},modifier=Modifier.weight(1f)){Text("Aplicația stabilă",fontSize=11.sp)}
                    }
                    Text("Test separat · Home nativ · restul secțiunilor în vizualizarea existentă, numai citire. Fără FCM și fără monitorizare duplicată.",color=Soft,fontSize=10.sp)
                }
            }else{
                Column(Modifier.fillMaxSize()){
                    Row(Modifier.fillMaxWidth().padding(6.dp),verticalAlignment=Alignment.CenterVertically){
                        TextButton(onClick={page="monitor"}){Text("‹ Monitor")}
                        Text(when(current){"top3"->"Top 3 · Mișcări de cote";"breaking"->"Breaking News";"news"->"News First Radar";"archive"->"Arhivă";"radar"->"Radar";else->current},modifier=Modifier.weight(1f),fontWeight=FontWeight.Bold)
                    }
                    val url=if(current in listOf("top3","breaking","news","archive","radar"))BASE_URL+"/app?tab=cutremur&section="+current else BASE_URL+"/app?tab="+current
                    LegacyReadOnly(url,token,Modifier.weight(1f))
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Color(0xFF17121C)).padding(horizontal=8.dp,vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            listOf(Triple("monitor","〽","CUTREMUR"),Triple("live","◎","RADAR"),Triple("slip","▤","SLIP"),Triple("roi","⌁","ROI"),Triple("profile","♙","PROFIL")).forEach{(key,glyph,label)->
                val active=if(key=="monitor")page in listOf("monitor","top3","breaking","news","archive","radar") else page==key
                Column(Modifier.weight(1f).height(60.dp).clip(R).background(if(active)Color(0xFF172832)else Color(0xFF19141F)).clickable{open(key)},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    Text(glyph,fontSize=24.sp,color=if(active)White else Soft);Text(label,fontSize=9.sp,color=if(active)White else Soft,fontWeight=FontWeight.Bold)
                }
            }
        }
    }
    if(authDialog)AlertDialog(onDismissRequest={authDialog=false;entry=""},title={Text("Acces separat de test")},text={Column{Text("Folosește numai un token de test autorizat separat. Nu trimite tokenul în chat. Datele nu se salvează pe disc.");OutlinedTextField(value=entry,onValueChange={entry=it},label={Text("Token de test")},visualTransformation=PasswordVisualTransformation(),singleLine=true)}},confirmButton={TextButton(onClick={token=entry.trim();entry="";authDialog=false;page="monitor"},enabled=entry.isNotBlank()){Text("Conectare")}},dismissButton={TextButton(onClick={entry="";authDialog=false}){Text("Renunță")}})
}
@Composable private fun Feed(name:String,item:JSONObject?,modifier:Modifier,sse:Boolean){
    val status=item?.txt("status").orEmpty()
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha=.055f)).heightIn(min=39.dp).padding(horizontal=10.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(stateColor(status)))
        Spacer(Modifier.width(6.dp));Column{Text(name,fontWeight=FontWeight.Bold,fontSize=12.sp);Text((if(status=="ok")if(sse)"Conectat" else "HTTP 200" else stateText(status))+(item?.number("age_s")?.let{" · "+number(it)+"s"}?:""),fontSize=10.sp,color=Soft)}
    }
}
@Composable private fun NavCard(key:String,label:String,count:String,a:Color,b:Color,tint:Color,onClick:()->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=55.dp).clip(R).background(Brush.linearGradient(listOf(a,b))).clickable(onClick=onClick).padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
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
        Text(count,color=Color(0xFFB4C2CF),fontSize=11.sp);Spacer(Modifier.width(8.dp));Text("›",fontSize=24.sp,color=Soft)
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
private class ReadOnlyBridge(private val token:String){
    @JavascriptInterface fun getToken()=token
    @JavascriptInterface fun getAppVersion()="2.3.81"
}
@Composable private fun LegacyReadOnly(url:String,token:String,modifier:Modifier){
    val context=LocalContext.current
    val view=remember(url,token){WebView(context).apply{
        setBackgroundColor(0xFF080B10.toInt())
        settings.javaScriptEnabled=true;settings.domStorageEnabled=false;settings.allowFileAccess=false;settings.allowContentAccess=false
        settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
        WebView.setWebContentsDebuggingEnabled(false)
        addJavascriptInterface(ReadOnlyBridge(token),"DrixNative")
        webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(v:WebView,r:WebResourceRequest):Boolean{
                val u=r.url
                return u.scheme!="https"||u.host!=HOST||u.path!="/app"
            }
            override fun shouldInterceptRequest(v:WebView,r:WebResourceRequest):WebResourceResponse?{
                val u=r.url
                val allowed=r.method=="GET"&&u.scheme=="https"&&u.host==HOST&&(u.path=="/app"||u.path?.startsWith("/api/")==true)
                if(allowed)return null
                val image=r.method=="GET"&&u.scheme=="https"&&u.host in setOf("images.seeklogo.com","www.footylogos.com","superliga.fra1.digitaloceanspaces.com","a.espncdn.com")
                return if(image)null else WebResourceResponse("text/plain","UTF-8",403,"Forbidden",emptyMap(),ByteArrayInputStream(ByteArray(0)))
            }
        }
        loadUrl(url)
    }}
    DisposableEffect(view){onDispose{view.stopLoading();view.removeJavascriptInterface("DrixNative");view.destroy()}}
    AndroidView(factory={view},modifier=modifier.fillMaxWidth())
}
