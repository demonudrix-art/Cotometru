package ro.drix.pulse

import org.json.JSONObject
import org.json.JSONArray
import androidx.compose.ui.graphics.Color

/** Staged RC94 contract. Source IDs must never be inferred from bookmaker labels. */
internal enum class RadarProvider(val wire:String,val title:String,val color:Color) {
    SUPERBET("SUPERBET_DIRECT","Superbet",Color(0xFFED163C)),
    BETANO("BETANO_RO_DIRECT","Betano",Color(0xFFFF5900)),
    ODDSPLOT("ODDSPLOT_EXTERNAL","OddsPlot",Color(0xFF1D345C))
}

internal data class BetanoMatchKey(val eventId:String,val kickoffMs:Long) {
    init { require(eventId.matches(Regex("[A-Za-z0-9_-]{1,80}"))); require(kickoffMs>0) }
    val stableId:String get() = "BETANO_RO_DIRECT:$eventId:$kickoffMs"
    fun query():String = "id=$eventId&kickoffMs=$kickoffMs"
}

internal data class BetanoQuote(val observedMs:Long,val home:Double,val draw:Double,val away:Double) {
    init { require(observedMs>0); require(listOf(home,draw,away).all{it.isFinite()&&it>1}) }
}

internal data class BetanoReadiness(val state:String,val reason:String?,val freshFixtures:Int,val directRuns:Int,val lastSuccessMs:Long?) {
    val live:Boolean get()=state=="COLLECTOR_BASIC_CHECKS_PASSED"&&freshFixtures>0&&directRuns>=3
}

internal object BetanoContract {
    const val source="BETANO_RO_DIRECT"
    const val gateway="/api/mobile/betano"
    fun validate(body:JSONObject):JSONObject {
        require(body.optString("source")==source){"Sursă Betano invalidă"}
        require(body.optString("mode")=="SHADOW"||body.optString("mode")=="ACTIVE"){"Mod indisponibil"}
        return body
    }
    fun readiness(raw:JSONObject):BetanoReadiness {
        val body=validate(raw)
        val r=body.optJSONObject("readiness") ?: return BetanoReadiness("MISSING",null,0,0,null)
        return BetanoReadiness(r.optString("collector_gate","MISSING"),
            r.optString("last_run_error").takeIf{!r.isNull("last_run_error")&&it.isNotBlank()},
            r.optInt("fresh_fixtures"),r.optInt("recent_successful_direct_runs"),
            r.optLong("last_direct_success_ms").takeIf{it>0})
    }
    fun key(row:JSONObject)=BetanoMatchKey(row.getString("event_id"),row.getLong("kickoff_ms"))
    fun quote(row:JSONObject):BetanoQuote?=runCatching {
        BetanoQuote(row.getLong("observed_ms"),row.getDouble("p1"),row.getDouble("px"),row.getDouble("p2"))
    }.getOrNull()
    fun history(body:JSONObject,expected:BetanoMatchKey):List<BetanoQuote> {
        validate(body)
        val actual=key(body.getJSONObject("fixture"))
        require(actual==expected){"Identitate meci diferită"}
        val a=body.optJSONArray("quotes")?:JSONArray()
        return (0 until a.length()).mapNotNull{a.optJSONObject(it)?.let(::quote)}
            .filter{it.observedMs<expected.kickoffMs}
            .distinctBy{it.observedMs}.sortedBy{it.observedMs}
    }
    fun notificationKey(key:BetanoMatchKey,kind:String,version:String):String {
        require(kind in setOf("EXTREME","SETTLEMENT"))
        require(version.matches(Regex("[A-Za-z0-9_-]{1,100}")))
        return key.stableId+":$kind:$version"
    }
}
