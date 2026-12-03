package ro.drix.pulse;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** Presentation boundary for the existing ORION response. */
final class OrionDisplay {
  private static final String UNKNOWN="—";
  private static final Pattern ROI=Pattern.compile("^[+−-]?[0-9]{1,12}(?:[.,][0-9]{1,6})?\\s*%$");
  private OrionDisplay(){}

  static boolean valid(JSONObject data){
    return data!=null&&"ORION_AI".equals(data.opt("source"))&&Boolean.TRUE.equals(data.opt("simulation_only"));
  }

  static String string(JSONObject object,String key,int max){
    if(object==null)return null;
    Object raw=object.opt(key);
    if(!(raw instanceof String))return null;
    String value=((String)raw).trim();
    if(value.isEmpty())return null;
    if(value.length()<=max)return value;
    int end=max;
    if(Character.isHighSurrogate(value.charAt(end-1)))end--;
    return value.substring(0,end)+"…";
  }

  static Long parseTimestamp(String value){
    if(value==null)return null;
    try{return Instant.parse(value).toEpochMilli();}catch(DateTimeParseException|ArithmeticException e){return null;}
  }

  static Long timestamp(JSONObject object,String key){return parseTimestamp(string(object,key,100));}

  static String count(JSONObject metrics,String key){
    if(metrics==null)return UNKNOWN;
    Object value=metrics.opt(key);
    if(!(value instanceof Number))return UNKNOWN;
    double d=((Number)value).doubleValue();
    if(!Double.isFinite(d)||d<0||d>9_007_199_254_740_991d||d!=Math.rint(d))return UNKNOWN;
    return Long.toString(((Number)value).longValue());
  }

  static String roi(JSONObject metrics){
    String value=string(metrics,"roi_display",32);
    return value!=null&&ROI.matcher(value).matches()?value:UNKNOWN;
  }
}
