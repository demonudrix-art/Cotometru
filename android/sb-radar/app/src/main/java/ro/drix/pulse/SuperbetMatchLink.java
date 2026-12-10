package ro.drix.pulse;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import java.text.Normalizer;
import java.util.Locale;

final class SuperbetMatchLink {
    private static final String PREFIX="https://superbet.ro/cote/fotbal/";
    private SuperbetMatchLink(){}
    private static String slug(String s){
        String v=Normalizer.normalize(s,Normalizer.Form.NFKD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","-").replaceAll("^-+|-+$","");
        return v.length()>110?v.substring(0,110).replaceAll("-+$",""):v;
    }
    static String exact(String eventId,String fixture,String candidate){
        if(eventId==null||!eventId.matches("[1-9][0-9]{0,15}"))return "";
        if(candidate!=null&&!candidate.isEmpty()){
            Uri u=Uri.parse(candidate);
            String p=u.getPath();
            if("https".equals(u.getScheme())&&"superbet.ro".equals(u.getHost())&&u.getPort()==-1&&u.getUserInfo()==null&&p!=null&&p.matches("/cote/fotbal/[a-zA-Z0-9-]+-"+eventId)&&u.getQuery()==null&&u.getFragment()==null)return PREFIX+p.substring("/cote/fotbal/".length());
        }
        if(fixture==null)return "";
        String[] parts=fixture.split("[·•|]|\\s+[–—-]\\s+",-1);
        if(parts.length!=2)return "";
        String h=slug(parts[0]),a=slug(parts[1]);
        if(h.isEmpty()||a.isEmpty())return "";
        return PREFIX+h+"-vs-"+a+"-"+eventId;
    }
    static void open(Context context,String url){
        if(url==null||url.isEmpty())return;
        try{
            Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(url));
            if(!(context instanceof android.app.Activity))i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(i);
        }catch(Exception e){Toast.makeText(context,"Nu s-a putut deschide pagina meciului.",Toast.LENGTH_SHORT).show();}
    }
}
