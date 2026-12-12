package ro.drix.pulse

import android.graphics.Color as AndroidColor
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Local, offline copy of the exact SEISMIC / AI chart used by Superbet's match sheet.
 * No JavaScript bridge, no network requests, no credentials. Only the verified D1 series. */
@Composable internal fun ExternalSeismicPro(payload:JSONObject,operator:String){
    val points=remember(payload){
        val out=JSONArray()
        val byTime=java.util.TreeMap<Long,JSONObject>()
        fun addPoint(r:JSONObject?){
            if(r==null)return
            val ts=r.optLong("captured_at")
            val values=listOf("p1","px","p2").map{r.optDouble(it)}
            if(ts>0&&values.all{it.isFinite()&&it>1})byTime[ts]=JSONObject().put("captured_utc",Instant.ofEpochSecond(ts).toString()).put("p1",values[0]).put("px",values[1]).put("p2",values[2])
        }
        val src=payload.optJSONArray("points")?:JSONArray()
        for(i in 0 until src.length())addPoint(src.optJSONObject(i))
        // Preserve the server's explicit anchors even when the series is downsampled.
        addPoint(payload.optJSONObject("opening_point"))
        addPoint(payload.optJSONObject("detection_point"))
        addPoint(payload.optJSONObject("latest_point"))
        byTime.values.forEach{out.put(it)}
        out
    }
    val hit=payload.optLong("first_hit")
    val detect=if(hit>0)Instant.ofEpochSecond(hit).toString() else ""
    val serialized=remember(points,operator,detect){JSONObject().put("rows",points).put("operator","OddsPlot · "+operator).put("detect",detect).toString()}
    var expanded by remember{mutableStateOf(false)}
    SeismicView(serialized,false,Modifier.fillMaxWidth()){expanded=true}
    if(expanded)Dialog(onDismissRequest={expanded=false},properties=DialogProperties(usePlatformDefaultWidth=false)){
        Box(Modifier.fillMaxSize().background(Color(0xFF080E19))){
            SeismicView(serialized,true,Modifier.fillMaxSize()){expanded=false}
        }
    }
}

@Composable private fun SeismicView(serialized:String,expanded:Boolean,modifier:Modifier,onToggle:()->Unit){
    val context=LocalContext.current
    val html=remember{context.assets.open("seismic_external_pro.html").bufferedReader(Charsets.UTF_8).use{it.readText()}}
    var height by remember{mutableIntStateOf(550)}
    val callback by rememberUpdatedState(onToggle)
    AndroidView(
        modifier=if(expanded)modifier else modifier.height(height.dp),
        factory={ctx->
            WebView(ctx).apply{
                setBackgroundColor(AndroidColor.TRANSPARENT)
                isVerticalScrollBarEnabled=expanded
                isHorizontalScrollBarEnabled=false
                overScrollMode=android.view.View.OVER_SCROLL_NEVER
                settings.javaScriptEnabled=true
                settings.allowFileAccess=false
                settings.allowContentAccess=false
                settings.blockNetworkLoads=true
                settings.domStorageEnabled=false
                settings.setSupportZoom(false)
                webViewClient=object:WebViewClient(){
                    override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean{
                        val u=request.url
                        if(request.isForMainFrame&&u.scheme=="sbradar"&&u.host=="chart"&&(u.path=="/expand"||u.path=="/close"))callback()
                        return true
                    }
                    override fun onPageFinished(view:WebView,url:String){
                        if(!expanded)view.postDelayed({
                            view.evaluateJavascript("Math.ceil(document.getElementById('ctSeismicMarket').getBoundingClientRect().height+2)"){result->
                                result?.trim()?.toIntOrNull()?.let{height=it.coerceIn(260,1000)}
                            }
                        },70)
                    }
                }
            }
        },
        onReset=null,
        onRelease={it.stopLoading();it.destroy()},
        update={view->
            val data=JSONObject(serialized).put("expanded",expanded).toString().replace("<","\\u003c").replace(">","\\u003e").replace("&","\\u0026")
            if(view.tag!=data){
                view.tag=data
                view.loadDataWithBaseURL("https://appassets.androidplatform.net/",html.replace("</body>","<script>window.renderExternalGraph("+data+");</script></body>"),"text/html","UTF-8",null)
            }
        }
    )
}
