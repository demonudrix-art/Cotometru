package ro.drix.pulse;

public final class OrionMatchStateTest {
  private static final long NOW=1_800_000_000_000L;
  private static void require(boolean ok,String name){if(!ok)throw new AssertionError(name);}
  public static void main(String[] args){
    OrionMatchState s=OrionMatchState.of("SCHEDULED",NOW,NOW+10_000,NOW,15,2,1);
    require(s.phase==OrionMatchState.Phase.SCHEDULED&&s.score==null&&s.progress<0,"scheduled ignores premature scores");
    s=OrionMatchState.of(null,null,NOW-10_000,NOW,null,null,null);
    require(s.phase==OrionMatchState.Phase.WAITING&&s.score==null,"kickoff alone does not assert live");
    s=OrionMatchState.of("LIVE",NOW-20_000,NOW-600_000,NOW,"45+2",2,1);
    require(s.phase==OrionMatchState.Phase.LIVE&&"2 : 1".equals(s.score)&&"45+2′".equals(s.minuteLabel)&&s.progress==45,"verified score and stoppage time");
    s=OrionMatchState.of("LIVE",NOW-180_001L,null,NOW,67,0,0);
    require(s.phase==OrionMatchState.Phase.LAST_KNOWN&&"0 : 0".equals(s.score),"stale data not presented as live");
    s=OrionMatchState.of("LIVE",null,null,NOW,67,0,null);
    require(s.phase==OrionMatchState.Phase.LAST_KNOWN&&s.score==null,"missing timestamp and score");
    s=OrionMatchState.of("LIVE",NOW+31_000L,null,NOW,67,-1,2);
    require(s.phase==OrionMatchState.Phase.LAST_KNOWN&&s.score==null,"future timestamp and malformed score");
    s=OrionMatchState.of("HALFTIME",NOW,null,NOW,45,0,0);
    require(s.phase==OrionMatchState.Phase.LIVE&&"Pauză".equals(s.minuteLabel)&&"0 : 0".equals(s.score),"verified goalless halftime");
    s=OrionMatchState.of("FINISHED",null,null,NOW,98,1,1);
    require(s.phase==OrionMatchState.Phase.FINISHED&&"1 : 1".equals(s.score),"finished does not claim settlement");
    s=OrionMatchState.of("STALE",NOW,null,NOW,64,3,2);
    require(s.phase==OrionMatchState.Phase.LAST_KNOWN&&"3 : 2".equals(s.score),"explicit server stale remains last known");
    System.out.println("ORION_MATCH_STATE_TESTS_PASS: 9");
  }
}
