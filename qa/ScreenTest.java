package kr.smsm.goyo;

import android.graphics.*;
import android.view.*;
import android.os.*;
import android.app.*;
import android.widget.*;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowBuild;
import org.junit.*;
import org.junit.runner.RunWith;
import java.io.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=35,qualifiers="ko-rKR-w412dp-h892dp-normal-port-xxhdpi")
public class ScreenTest {
    @Before public void isolate() {
        RunService.status=new RunService.Status(0,"",false); RunService.listener=null;
        new Store(RuntimeEnvironment.getApplication()).prefs.edit().clear().commit();
    }
    private View find(View v,String txt){
        if(v instanceof TextView&&txt.contentEquals(((TextView)v).getText())||txt.equals(v.getContentDescription()))return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){View found=find(g.getChildAt(i),txt);if(found!=null)return found;}
        }
        return null;
    }
    private void shot(Activity a,String file,int w,int h) throws Exception {
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        View v=((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);
        float scale=a.getResources().getDisplayMetrics().density;
        int wi=Math.round(w*scale),he=Math.round(h*scale);
        v.measure(View.MeasureSpec.makeMeasureSpec(wi,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(he,View.MeasureSpec.EXACTLY));v.layout(0,0,wi,he);
        Bitmap bmp=Bitmap.createBitmap(wi,he,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bmp);
        canvas.drawColor(Art.INK);
        v.draw(canvas);
        try(FileOutputStream out=new FileOutputStream("work/"+file+".png")) {bmp.compress(Bitmap.CompressFormat.PNG,100,out);}
        System.out.println(file+" "+wi+"x"+he);
        Bitmap small=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas thumb=new Canvas(small);thumb.drawColor(Art.INK);thumb.scale(1f/scale,1f/scale);
        v.draw(thumb);
        try(FileOutputStream out=new FileOutputStream("work/"+file+"-s.png")){small.compress(Bitmap.CompressFormat.PNG,100,out);}
        small.recycle();bmp.recycle();
    }
    private void click(Activity a,String name){
        View v=find(a.findViewById(android.R.id.content),name);assertNotNull(name,v);assertTrue(v.performClick());
    }
    @Test public void errorStagesAndMigration() throws Exception {
        ShadowBuild.setManufacturer("samsung");
        try(ActivityController<MainActivity> a=Robolectric.buildActivity(MainActivity.class).setup()){
            Store db=new Store(a.get());
            db.prefs.edit().clear().putBoolean("paired",true).commit();
            db.backup("1");assertTrue(db.legacyKey());
            db.pairedNow();assertFalse(db.legacyKey());assertTrue(db.canRestore());
            db.prefs.edit().clear().commit();
            String text=PairStatus.error(21,new javax.net.ssl.SSLHandshakeException("PIN 888888")).getMessage();
            assertTrue(text.contains("[P21-TLS]"));assertFalse(text.contains("888888"));
            assertTrue(PairStatus.error(26,new javax.crypto.AEADBadTagException()).getMessage().contains("[P26-TAG]"));
            assertTrue(PairStatus.error(25,new EOFException()).getMessage().contains("[P25-END]"));
            RunService.update(new RunService.Status(-1,text,false));
            assertNotNull(find(a.get().findViewById(android.R.id.content),text));
            shot(a.get(),"diag",412,842);
            db.prefs.edit().clear().commit();
        }
    }
    @Test public void resumePostPairErrorAndDirectPort()throws Exception{
        ShadowBuild.setManufacturer("samsung");
        Store db=new Store(RuntimeEnvironment.getApplication());
        db.consent();db.pairedNow();
        String error=LinkStatus.report(54,new javax.net.ssl.SSLHandshakeException("secret 123456"));
        db.rememberError(error,false);
        try(ActivityController<MainActivity> a=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity m=a.get();
            assertNotNull(find(m.findViewById(android.R.id.content),error));
            assertFalse(error.contains("123456"));
            assertNotNull(find(m.findViewById(android.R.id.content),"저장된 키로 다시 연결"));
            shot(m,"connection",412,842);
            click(m,"연결 포트 직접 입력");
            assertNotNull(find(m.findViewById(android.R.id.content),"무선 디버깅 첫 화면의 연결 포트"));
            assertNull(find(m.findViewById(android.R.id.content),"페어링 코드 6자리"));
            assertTrue(db.paired());
            shot(m,"reconnect",412,842);
        }
    }
    @Test public void tokenExpiryAndConsent() throws Exception{
        ShadowBuild.setManufacturer("samsung");
        try(ActivityController<MainActivity> a=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity owner=a.get();
            Store db=new Store(owner);db.prefs.edit().clear().commit();
            String token=db.issue(false);assertFalse(db.accepts(token,false));
            db.consent();String next=db.issue(false);assertFalse(db.accepts(token,false));assertTrue(db.accepts(next,false));
            assertFalse(db.accepts(next,true));db.disarm();assertFalse(db.accepts(next,false));
            String exp=db.issue(false);db.prefs.edit().putLong("until",0).commit();assertFalse(db.accepts(exp,false));
            db.backup("1");db.clearConnection();assertFalse(db.authorized());assertTrue(db.canRestore());
        }
    }
    @Test public void unsupportedDevice(){
        ShadowBuild.setManufacturer("other");
        try(ActivityController<MainActivity> a=Robolectric.buildActivity(MainActivity.class).setup()){
            click(a.get(),"지원 기기 알아보기");
            assertNotNull(find(a.get().findViewById(android.R.id.content),"사용 안내"));
        }
    }
    @Test public void journey()throws Exception{
        ShadowBuild.setManufacturer("samsung");
        ActivityController<MainActivity> activity=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=activity.get();
        Store db=new Store(a);db.prefs.edit().clear().commit();
        shot(a,"home",412,842);
        click(a,"무음 설정하기");
        shot(a,"setup",412,842);
        click(a,"뒤로");
        click(a,"사용 안내");
        shot(a,"guide",412,842);
        click(a,"뒤로");
        db.consent();
        click(a,"무음 설정하기");
        shot(a,"code",412,842);
        click(a,"페어링하고 적용");
        assertTrue(RunService.status.percent==0);
        click(a,"자동 검색이 안 되면 포트 입력");
        shot(a,"manual",412,842);
        click(a,"뒤로");
        RunService.update(new RunService.Status(39,"무선 디버깅 찾는 중",false));
        shot(a,"progress",412,842);
        RunService.update(new RunService.Status(62,"현재 설정 확인 중",false));
        assertNotNull(find(a.findViewById(android.R.id.content),"현재 설정 확인 중"));
        RunService.update(new RunService.Status(-1,"무선 디버깅을 켜고 다시 시도하세요. 검색이 안 되면 무선 디버깅 첫 화면에 있는 연결 포트를 입력하세요.",false));
        shot(a,"error",412,842);
        db.pairedNow();db.backup("1");db.finish("0",false);
        RunService.update(new RunService.Status(100,"done",false));
        shot(a,"muted",412,842);
        assertNotNull(find(a.findViewById(android.R.id.content),"원래 설정으로 복원"));
        activity.pause().stop().destroy();
    }
    @Test @Config(qualifiers="ko-rKR-w344dp-h675dp-normal-port-xhdpi") public void slim()throws Exception{
        ShadowBuild.setManufacturer("samsung");
        try(ActivityController<MainActivity> a=Robolectric.buildActivity(MainActivity.class).setup()){
            shot(a.get(),"slim",344,624);
        }
    }
    @Test @Config(qualifiers="ko-rKR-w812dp-h770dp-large-land-xhdpi") public void wide()throws Exception{
        ShadowBuild.setManufacturer("samsung");
        try(ActivityController<MainActivity> a=Robolectric.buildActivity(MainActivity.class).setup()){
            shot(a.get(),"wide",812,710);
        }
    }
}
