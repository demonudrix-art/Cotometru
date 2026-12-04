package ro.drix.pulse;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Derives display state only; it never predicts a match clock or invents a score. */
final class OrionMatchState {
  private static final long FRESH_MS=180_000L, FUTURE_SKEW_MS=30_000L;
  private static final Pattern MINUTE=Pattern.compile("^(\\d{1,3})(?:\\+(\\d{1,2}))?$");
  enum Phase { SCHEDULED, LIVE, LAST_KNOWN, FINISHED, WAITING, UNKNOWN }
  final Phase phase;
  final String score;
  final String minuteLabel;
  final int progress;

  private OrionMatchState(Phase phase,String score,String minuteLabel,int progress){
    this.phase=phase;this.score=score;this.minuteLabel=minuteLabel;this.progress=progress;
  }

  private static Integer boundedInt(Object raw,int max){
    if(raw instanceof Number){
      double n=((Number)raw).doubleValue();
      return Double.isFinite(n)&&n>=0&&n<=max&&n==Math.rint(n)?(int)n:null;
    }
    if(raw instanceof String&&((String)raw).matches("[0-9]{1,3}")){
      int n=Integer.parseInt((String)raw);return n<=max?n:null;
    }
    return null;
  }

  static OrionMatchState of(String status,Long updatedAt,Long kickoff,long now,
                            Object minute,Object home,Object away){
    String code=status==null?"":status.trim().toUpperCase(Locale.ROOT);
    Phase phase;
    switch(code){
      case "FINISHED":case "FT":phase=Phase.FINISHED;break;
      case "STALE":case "LAST_KNOWN":phase=Phase.LAST_KNOWN;break;
      case "LIVE":case "IN_PLAY":case "IN_PROGRESS":case "HALFTIME":
        phase=updatedAt!=null&&updatedAt<=now+FUTURE_SKEW_MS&&updatedAt>=now-FRESH_MS?Phase.LIVE:Phase.LAST_KNOWN;
        break;
      case "SCHEDULED":case "NOT_STARTED":
        phase=kickoff!=null&&kickoff<=now?Phase.WAITING:Phase.SCHEDULED;
        break;
      default:
        phase=kickoff==null?Phase.UNKNOWN:kickoff>now?Phase.SCHEDULED:Phase.WAITING;
    }
    if(phase==Phase.SCHEDULED||phase==Phase.WAITING||phase==Phase.UNKNOWN)
      return new OrionMatchState(phase,null,null,-1);
    Integer h=boundedInt(home,99),a=boundedInt(away,99);
    String score=h!=null&&a!=null?h+" : "+a:null;
    Integer m=boundedInt(minute,150);
    String minuteLabel=m==null?null:m+"′";
    if(minute instanceof String&&m==null){
      Matcher match=MINUTE.matcher((String)minute);
      if(match.matches()&&match.group(2)!=null){
        int base=Integer.parseInt(match.group(1)),added=Integer.parseInt(match.group(2));
        if(base<=150&&added<=30){m=base;minuteLabel=base+"+"+added+"′";}
      }
    }
    if("HALFTIME".equals(code))minuteLabel="Pauză";
    return new OrionMatchState(phase,score,minuteLabel,m==null?-1:Math.min(90,m));
  }
}
