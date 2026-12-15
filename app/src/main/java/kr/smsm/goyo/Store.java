package kr.smsm.goyo;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.UUID;

final class Store implements Shutter.History {
    final SharedPreferences prefs;
    Store(Context context){prefs=context.getSharedPreferences("goyo.local",Context.MODE_PRIVATE);}
    void rememberError(String text,boolean restore){
        prefs.edit().putString("lastError",text).putBoolean("errorRestore",restore).apply();
    }
    String lastError(){return prefs.getString("lastError","");}
    boolean errorRestore(){return prefs.getBoolean("errorRestore",false);}
    boolean paired(){return prefs.getBoolean("paired",false);}
    boolean authorized(){return prefs.getBoolean("consent",false);}
    void consent(){prefs.edit().putBoolean("consent",true).apply();}
    boolean legacyKey(){return paired()&&prefs.getInt("keyVersion",1)==1;}
    void pairedNow(){prefs.edit().putBoolean("paired",true).putInt("keyVersion",2).apply();}
    void clearConnection(){prefs.edit().remove("lastError").remove("errorRestore").remove("paired").remove("keyVersion").remove("consent").remove("token").apply();}
    boolean lastMute(){return "0".equals(prefs.getString("last",""));}
    long lastTime(){return prefs.getLong("checked",0);}
    boolean canRestore(){return original()!=null;}
    public String original(){return prefs.getString("original",null);}
    public void backup(String old) throws Exception {
        if(!prefs.edit().putString("original",old).commit())throw new Shutter.Problem("기존 설정을 저장할 수 없어 변경을 중단했습니다.");
    }
    public void finish(String v,boolean reset) throws Exception {
        SharedPreferences.Editor e=prefs.edit().putString("last",v).putLong("checked",System.currentTimeMillis());
        if(reset)e.remove("original");
        if(!e.commit())throw new Shutter.Problem("설정값 확인 후 기록을 저장하지 못했습니다. 저장 공간을 확인하세요.");
    }
    String issue(boolean restore){
        String token=UUID.randomUUID().toString();
        prefs.edit().putString("token",token).putBoolean("restore",restore)
            .putLong("until",System.currentTimeMillis()+300000).apply();
        return token;
    }
    boolean accepts(String token,boolean restore) {
        return authorized() && token!=null && !token.isEmpty() && token.equals(prefs.getString("token",null))
            && prefs.getBoolean("restore",false)==restore && prefs.getLong("until",0)>System.currentTimeMillis();
    }
    void disarm(){prefs.edit().remove("token").apply();}
}
