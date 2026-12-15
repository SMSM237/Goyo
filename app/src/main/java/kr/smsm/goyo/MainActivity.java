package kr.smsm.goyo;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static kr.smsm.goyo.Art.*;

public final class MainActivity extends Activity {
    private static final int PANEL=0xff15212f, LIGHT=0xffb2c1d0, SUB=0xff93a7bc, LINE=0xff283747, WARM=0xffffc493;
    private static final int HOME=0, SETUP=1, GUIDE=2, PERMS=99, NETWORK=98;
    private static final String LAN="android.permission.ACCESS_LOCAL_NETWORK";
    private Store db;
    private int page=HOME;
    private boolean restore=false,more=false,again=false;
    private String retainedPort="",retainedConnect="";
    private FrameLayout surface;
    private ScrollView scroll;
    private LinearLayout root;
    private TextView title,detail,badge,primary;
    private Art lens;
    private EditText code,linkPort,pairPort;
    private Sponsor sponsor;
    private boolean observing,rich;
    private Runnable afterPermission;
    private android.window.OnBackInvokedCallback back;

    @Override public void onCreate(Bundle bundle){
        super.onCreate(bundle);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarContrastEnforced(false);
        db=new Store(this);
        if(page==HOME&&RunService.status.percent==0&&!db.lastError().isEmpty())
            RunService.status=new RunService.Status(-1,db.lastError(),db.errorRestore());
        sponsor=new Sponsor(this);
        if(bundle!=null){
            page=bundle.getInt("page",HOME);restore=bundle.getBoolean("restore");
            more=bundle.getBoolean("more");again=bundle.getBoolean("again");
            retainedPort=bundle.getString("port","");retainedConnect=bundle.getString("connect","");
        }
        surface=new FrameLayout(this);surface.setBackgroundColor(INK);
        surface.setOnApplyWindowInsetsListener((v,w)->{
            Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);return w;
        });
        setContentView(surface);
        if(Build.VERSION.SDK_INT>=33)back=this::goBack;
        draw();
    }
    @Override protected void onSaveInstanceState(Bundle bundle){
        super.onSaveInstanceState(bundle);rememberPorts();
        bundle.putInt("page",page);bundle.putBoolean("restore",restore);
        bundle.putBoolean("more",more);bundle.putBoolean("again",again);
        bundle.putString("port",retainedPort);bundle.putString("connect",retainedConnect);
    }
    @Override protected void onStart(){
        super.onStart();RunService.listener=this::refresh;observing=true;
        if(page==SETUP&&RunService.status.percent!=0)page=HOME;
        if(page==HOME)draw();
        else if(page==SETUP&&db.authorized()&&code==null&&!db.paired())draw();
        getSystemService(NotificationManager.class).cancel(RunService.RESULT);
    }
    @Override protected void onResume(){super.onResume();sponsor.resume();}
    @Override protected void onPause(){sponsor.pause();super.onPause();}
    @Override protected void onStop(){
        if(observing){RunService.listener=null;observing=false;}
        super.onStop();
    }
    @Override protected void onDestroy(){sponsor.close();super.onDestroy();}
    @Override public void onBackPressed(){goBack();}
    private void goBack(){
        if(page==HOME){finish();return;}
        if(page==SETUP)RunService.dismiss(this);
        navigate(HOME);
    }
    private void navigate(int next){
        if(page==GUIDE)sponsor.detach();
        page=next;draw();
    }
    private void refresh(){
        RunService.Status s=RunService.status;
        if(s.busy()&&page==HOME&&primary!=null&&!primary.isEnabled()&&lens!=null){
            lens.state(s.percent,false);title.setText(s.text);badge.setText(s.restore?"복원 중":"적용 중");
            return;
        }
        if(s.percent!=0&&page!=HOME){navigate(HOME);return;}
        draw();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout box(boolean row){
        LinearLayout l=new LinearLayout(this);l.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(row?Gravity.CENTER_VERTICAL:Gravity.CENTER_HORIZONTAL);
        return l;
    }
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    private void insert(LinearLayout host,View view,int top){
        LinearLayout.LayoutParams spec=lp(MATCH_PARENT,WRAP_CONTENT);spec.topMargin=dp(top);host.addView(view,spec);
    }
    private void gap(LinearLayout host,int n){host.addView(new Space(this),lp(dp(n),dp(n)));}
    private void flex(LinearLayout host,int min){
        Space space=new Space(this);LinearLayout.LayoutParams params=lp(MATCH_PARENT,dp(min));params.weight=1;host.addView(space,params);
    }
    private GradientDrawable round(int color,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;
    }
    private Drawable tap(int color,int radius){
        return new RippleDrawable(ColorStateList.valueOf(0x335da6ac),round(color,radius),round(WHITE,radius));
    }
    private TextView label(String txt,float size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(txt);t.setTextSize(size);t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        t.setLineSpacing(dp(2),1.08f);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        return t;
    }
    private TextView center(String txt,float size,int color,boolean bold){
        TextView t=label(txt,size,color,bold);t.setGravity(Gravity.CENTER);return t;
    }
    private TextView button(String text,boolean main,Runnable action){
        TextView b=center(text,main?17:15,main?0xff072722:WHITE,true);
        b.setPadding(dp(12),dp(15),dp(12),dp(15));b.setMinHeight(dp(main?58:51));
        b.setBackground(tap(main?MINT:0xff213142,main?19:16));
        b.setOnClickListener(v->action.run());b.setFocusable(true);
        b.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());
            }
        });
        return b;
    }
    private TextView link(String name,Runnable action){
        TextView t=center(name,14,MINT,true);t.setPadding(dp(3),dp(11),dp(3),dp(11));
        t.setMinHeight(dp(48));t.setOnClickListener(v->action.run());t.setFocusable(true);
        t.setBackground(tap(Color.TRANSPARENT,13));return t;
    }
    private View glyph(String kind,String description,Runnable action){
        FrameLayout frame=new FrameLayout(this);frame.addView(new Art(this,kind,WHITE),new FrameLayout.LayoutParams(dp(23),dp(23),Gravity.CENTER));
        frame.setBackground(tap(PANEL,25));frame.setContentDescription(description);frame.setOnClickListener(v->action.run());frame.setFocusable(true);return frame;
    }
    private void rememberPorts(){
        if(linkPort!=null)retainedConnect=linkPort.getText().toString();
        if(pairPort!=null)retainedPort=pairPort.getText().toString();
    }
    private void draw(){
        rememberPorts();linkPort=pairPort=code=null;lens=null;primary=null;
        surface.removeAllViews();
        if(Build.VERSION.SDK_INT>=33){
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
            if(page!=HOME)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,back);
        }
        int w=getResources().getConfiguration().screenWidthDp,h=getResources().getConfiguration().screenHeightDp;
        rich=page==HOME&&w>=650&&h>=400;
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        int max=rich?960:540;
        surface.addView(scroll,new FrameLayout.LayoutParams(w>max?dp(max):MATCH_PARENT,MATCH_PARENT,Gravity.CENTER_HORIZONTAL));
        root=box(false);int edge=dp(w<365?18:24);
        root.setPadding(edge,dp(12),edge,dp(17));
        scroll.addView(root,new FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
        LinearLayout bar=box(true);
        if(page==HOME){
            bar.addView(new Art(this,"mark",MINT),lp(dp(26),dp(26)));gap(bar,8);
            bar.addView(label("고요",23,WHITE,true),new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
            if(!RunService.status.busy())bar.addView(glyph("help","사용 안내",()->navigate(GUIDE)),lp(dp(46),dp(46)));
        }else{
            bar.addView(glyph("back","뒤로",this::goBack),lp(dp(46),dp(46)));gap(bar,14);
            bar.addView(label(page==SETUP?"기기 연결":"사용 안내",21,WHITE,true));
        }
        root.addView(bar,lp(MATCH_PARENT,dp(49)));
        if(page==HOME)home(h);else if(page==SETUP)setup();else guide();
    }
    private void home(int h){
        RunService.Status s=RunService.status;
        boolean active=s.busy(),ok=s.percent==100,error=s.percent<0,mute=db.lastMute(),valid=Phone.supported();
        boolean done=mute&&db.canRestore();
        boolean linkError=error&&s.text.startsWith("[C");
        boolean settingError=error&&s.text.startsWith("[S");
        LinearLayout group=rich?box(true):root,hero=rich?box(false):root,controls=rich?box(false):root;
        if(rich){
            flex(root,12);group.setGravity(Gravity.CENTER);
            group.addView(hero,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
            gap(group,28);group.addView(controls,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1.05f));insert(root,group,0);flex(root,10);
        }else flex(root,4);
        lens=new Art(this,"lens",MINT);lens.state(s.percent,mute&&!error);
        int diameter=rich?Math.min(310,h-160):Math.max(128,Math.min(300,h-518));
        if(error)diameter=Math.min(diameter,220);
        if(active)diameter=rich?diameter:Math.min(310,diameter+50);
        hero.addView(lens,lp(MATCH_PARENT,dp(diameter)));
        String tag=!valid?"지원 기기 확인":active?(s.restore?"복원 중":"적용 중"):error?"확인 필요":
            db.lastTime()>0?(mute?"무음 설정값 확인":"원래 설정 복원됨"):db.paired()?"페어링 완료":"처음 연결";
        badge=center(tag,12.5f,error||!valid?WARM:MINT,true);
        badge.setBackground(round(error||!valid?0xff382a23:0xff12322f,20));badge.setPadding(dp(13),dp(6),dp(13),dp(6));
        LinearLayout.LayoutParams chip=lp(WRAP_CONTENT,WRAP_CONTENT);chip.topMargin=dp(rich?10:4);hero.addView(badge,chip);
        String heading=active?s.text:error?(linkError?"기기 연결이 중단됐습니다":settingError?"설정을 마치지 못했습니다":s.text.startsWith("[P")?"페어링이 중단됐습니다":"설정을 확인해 주세요"):ok&&s.restore?"복원 완료":mute?(ok?"무음 설정 완료":"최근 설정은 무음입니다"):"카메라 무음";
        title=center(heading,active?23:27,WHITE,true);title.setLetterSpacing(-.035f);title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        insert(hero,title,13);
        String text=active?"화면을 나가도 계속 진행됩니다.":error?s.text:!valid?"삼성 기본 카메라가 있는 갤럭시에서 사용할 수 있습니다.":
            mute?("소리".equals(ringer())?"소리 모드에서는 촬영음이 날 수 있습니다.\n진동·무음으로 바꾼 뒤 확인해 주세요.":"기본 카메라를 다시 열고\n촬영음을 직접 확인해 주세요."):
            ok&&s.restore?"변경 전 설정을 다시 확인했습니다.\n사용 후 무선 디버깅을 꺼 주세요.":
            "휴대폰이 진동·무음 모드일 때\n기본 카메라의 촬영음을 끕니다.";
        detail=center(text,14.5f,LIGHT,false);detail.setLineSpacing(dp(4),1.1f);insert(hero,detail,9);
        if(db.lastTime()>0&&!active&&!error){
            String time=new SimpleDateFormat("M월 d일 HH:mm",Locale.KOREA).format(new Date(db.lastTime()));
            insert(hero,center("마지막 확인  "+time,12,SUB,false),8);
        }
        if(!rich)flex(root,h<720?10:21);
        if(!active){
            LinearLayout panel=box(false);panel.setBackground(round(PANEL,22));
            panel.addView(row("sound","휴대폰 모드",ringer(),()->open(Settings.ACTION_SOUND_SETTINGS)),lp(MATCH_PARENT,WRAP_CONTENT));
            View rule=new View(this);rule.setBackgroundColor(LINE);LinearLayout.LayoutParams l=lp(MATCH_PARENT,dp(1));l.setMarginStart(dp(52));l.setMarginEnd(dp(18));panel.addView(rule,l);
            panel.addView(row("wifi","기기 연결",db.paired()?"페어링됨":"연결 설정",()->connectPage(false)),lp(MATCH_PARENT,WRAP_CONTENT));
            insert(controls,panel,0);
        }
        String action=!valid?"지원 기기 알아보기":error?(linkError&&db.paired()?"저장된 키로 다시 연결":"연결 확인하기"):done?"원래 설정으로 복원":mute?"무음 다시 적용하기":"무음 설정하기";
        primary=button(active?"진행 중":action,true,()->{
            if(!valid){navigate(GUIDE);return;}
            if(linkError&&db.paired()){begin(s.restore);return;}
            if(error){connectPage(s.restore);return;}
            begin(done);
        });
        if(active){primary.setEnabled(false);primary.setVisibility(View.GONE);}
        insert(controls,primary,active?0:18);
        if(active){insert(controls,center("설정값을 다시 읽은 후 완료됩니다.",13,SUB,false),12);}
        else if(linkError&&db.paired()){
            insert(controls,link("연결 포트 직접 입력",()->{connectPage(s.restore);more=true;draw();}),2);
        }
        else if(done||db.canRestore()){
            boolean alt=!done;
            insert(controls,link(alt?"저장한 설정으로 복원":"무음 다시 적용하기",()->begin(alt)),2);
            if(ok&&mute)insert(controls,link("무선 디버깅 설정 열기",()->open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)),0);
        }else if(mute)insert(controls,center("처음부터 무음이어서 저장된 복원값이 없습니다.",12,SUB,false),13);
        else insert(controls,center(db.paired()?"필요할 때만 무선 디버깅을 켜 주세요.":"첫 연결에는 Wi-Fi와 페어링 코드가 필요합니다.",12.5f,SUB,false),14);
    }
    private LinearLayout row(String kind,String key,String value,Runnable action){
        LinearLayout r=box(true);r.setPadding(dp(17),dp(11),dp(13),dp(11));r.setMinimumHeight(dp(59));r.setBackground(tap(Color.TRANSPARENT,20));
        r.addView(new Art(this,kind,0xffbbcfdf),lp(dp(21),dp(21)));gap(r,12);
        r.addView(label(key,15,WHITE,true),new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
        r.addView(label(value,14,LIGHT,false));gap(r,7);
        r.addView(new Art(this,"right",SUB),lp(dp(20),dp(20)));
        r.setOnClickListener(v->action.run());r.setFocusable(true);return r;
    }
    private String ringer(){
        AudioManager am=getSystemService(AudioManager.class);
        switch(am.getRingerMode()){
            case AudioManager.RINGER_MODE_VIBRATE:return "진동";
            case AudioManager.RINGER_MODE_SILENT:return "무음";
            default:return "소리";
        }
    }
    private void begin(boolean reverting){
        restore=reverting;
        if(!db.authorized()||!db.paired()){connectPage(reverting);return;}
        requireLocal(()->startOperation("",0,0));
    }
    private void connectPage(boolean reverting){
        restore=reverting;again=false;more=false;retainedConnect="";retainedPort="";
        db.rememberError("",false);
        RunService.status=new RunService.Status(0,"",false);
        navigate(SETUP);
    }
    private void startOperation(String digits,int pairing,int connect){
        if(RunService.status.busy())return;
        if(!Phone.supported()){toast("갤럭시에서만 사용할 수 있습니다.");return;}
        if(!db.authorized()){connectPage(restore);return;}
        if(code!=null)code.setText("");
        RunService.dismiss(this);
        navigate(HOME);
        RunService.update(new RunService.Status(1,"연결 준비 중",restore));
        try{RunService.launch(this,restore,digits,pairing,connect);}
        catch(RuntimeException ex){RunService.update(new RunService.Status(-1,"[A02] 앱을 화면에 열어 둔 채 다시 시도해 주세요.",restore));}
    }
    private void heading(String text){insert(root,label(text,22,WHITE,true),24);}
    private void copy(String text){
        TextView t=label(text,14.5f,LIGHT,false);t.setLineSpacing(dp(4),1.13f);insert(root,t,9);
    }
    private void step(int number,String name,String desc){
        LinearLayout row=box(true);row.setGravity(Gravity.TOP);
        TextView n=center(""+number,14,MINT,true);n.setBackground(round(0xff173735,16));row.addView(n,lp(dp(29),dp(29)));gap(row,12);
        LinearLayout v=box(false);insert(v,label(name,16,WHITE,true),2);
        TextView detail=label(desc,14,LIGHT,false);detail.setLineSpacing(dp(3),1.12f);insert(v,detail,6);
        row.addView(v,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));insert(root,row,20);
    }
    private void setup(){
        boolean paired=db.paired()&&!again;
        boolean consent=db.authorized();
        boolean notifications=getSystemService(NotificationManager.class).areNotificationsEnabled();
        if(!consent){
            heading("처음 한 번만 연결해 주세요");
            copy("PC 없이 이 휴대폰의 무선 디버깅을 사용합니다.");
            step(1,"Wi-Fi에 연결하기","개발자 옵션에서 무선 디버깅을 켜세요.");
            step(2,"페어링 코드 받기","무선 디버깅을 누른 후 ‘페어링 코드로 기기 페어링’을 선택하세요.");
            step(3,"알림창에서 코드 입력하기","코드 창을 열어 둔 채 고요 알림에 숫자 6자리를 입력하면 "+(restore?"기존 설정을 복원합니다.":"무음 설정을 적용합니다."));
            flex(root,20);
            LinearLayout privacy=box(false);privacy.setBackground(round(PANEL,18));int pad=dp(17);privacy.setPadding(pad,pad,pad,pad);
            insert(privacy,label("연결 권한 안내",15,MINT,true),0);
            insert(privacy,label("ADB로 시스템 설정을 바꿀 수 있습니다. 고요는 촬영음 설정만 변경하며 연결 키는 이 기기에 보관합니다. 페어링 코드는 저장하지 않습니다. 신뢰하는 Wi-Fi에서 사용하세요.",13.5f,LIGHT,false),7);
            insert(root,privacy,0);
            insert(root,button("동의하고 개발자 옵션 열기",true,this::approve),17);
            insert(root,link("개발자 옵션이 보이지 않아요",this::about),4);
            return;
        }
        heading(paired?"페어링된 휴대폰":restore?"연결 후 원래 설정 복원":"연결 후 무음 설정");
        copy(paired?"Wi-Fi에 연결하고 무선 디버깅을 켜세요. 연결 포트는 자동으로 찾습니다.":
            notifications?"코드 창을 열어 두고 고요 알림에서 ‘코드 입력’을 누르세요. 자동 검색이 안 되면 같은 창의 포트와 코드를 한 칸 띄워 입력하세요. 예시 37123 012345":
            "분할 화면으로 고요와 설정을 함께 열어 주세요. 무선 디버깅에서 ‘페어링 코드로 기기 페어링’을 누른 뒤 창을 열어 둔 채 코드를 입력하세요.");
        insert(root,button(paired?"개발자 옵션 열기":notifications?"입력 알림 띄우고 설정 열기":"개발자 옵션 열기",false,this::showSettings),18);
        if(!paired){
            insert(root,label("페어링 코드 6자리",15,WHITE,true),23);
            code=field("000000",true,"");insert(root,code,9);
            if(notifications)insert(root,label("분할 화면에서 설정과 고요를 함께 열어도 됩니다.",13,SUB,false),8);
        }
        insert(root,link(more?"포트 입력 접기":"자동 검색이 안 되면 포트 입력",()->{
            String input=code==null?"":code.getText().toString();
            more=!more;draw();if(code!=null)code.setText(input);
        }),6);
        if(more){
            if(!paired){
                insert(root,label("페어링 창의 포트",14,WHITE,true),3);
                pairPort=field("자동",false,retainedPort);insert(root,pairPort,6);
            }
            insert(root,label("무선 디버깅 첫 화면의 연결 포트",14,WHITE,true),14);
            linkPort=field("자동",false,retainedConnect);insert(root,linkPort,6);
            copy("IP 주소에서 콜론 뒤의 숫자만 입력하세요. 페어링 포트와 연결 포트는 서로 다릅니다.");
        }
        insert(root,button(paired?(restore?"다시 연결하고 복원":"다시 연결하고 적용"):(restore?"페어링하고 복원":"페어링하고 적용"),true,this::submit),16);
        if(db.paired())insert(root,link(again?"저장한 연결 사용하기":"새 코드로 다시 페어링",()->{again=!again;more=false;draw();}),5);
        if(restore)insert(root,link("무음 설정으로 전환",()->{restore=false;draw();}),0);
        insert(root,link("개발자 옵션이 보이지 않아요",this::about),0);
        if(!notifications)insert(root,link("알림 설정 열기",()->startSafe(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()))),0);
        if(!allowed())insert(root,link("주변 기기 권한 설정",this::appInfo),0);
        insert(root,link(db.paired()?"고요에서 연결 해제":"연결 동의 철회",this::forget),4);
    }
    private EditText field(String hint,boolean secret,String value){
        EditText e=new EditText(this);e.setSaveEnabled(false);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        e.setInputType(InputType.TYPE_CLASS_NUMBER|(secret?InputType.TYPE_NUMBER_VARIATION_PASSWORD:0));
        e.setSingleLine();e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(secret?6:5)});
        e.setTextSize(secret?23:17);e.setTextColor(WHITE);e.setLetterSpacing(secret?.23f:.05f);e.setHint(hint);e.setText(value);
        e.setHintTextColor(0xff8395aa);e.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);
        e.setBackground(round(PANEL,15));e.setGravity(Gravity.CENTER);e.setPadding(dp(12),dp(14),dp(12),dp(14));e.setMinHeight(dp(52));
        e.setOnEditorActionListener((v,action,event)->{if(action==EditorInfo.IME_ACTION_DONE){submit();return true;}return false;});
        return e;
    }
    private int parse(EditText field){
        if(field==null||field.getText().length()==0)return 0;
        try {
            int p=Integer.parseInt(field.getText().toString());
            if(p>=1024&&p<=65535)return p;
        }catch(NumberFormatException ignored){}
        field.setError("1024~65535 사이의 포트 번호를 입력하세요.");return -1;
    }
    private void submit(){
        String digits=code==null?"":code.getText().toString();
        if(code!=null&&!digits.matches("[0-9]{6}")){code.setError("숫자 6자리를 입력하세요.");return;}
        int a=parse(pairPort),b=parse(linkPort);
        if(a<0||b<0)return;
        if(a!=0&&a==b){linkPort.setError("연결 포트와 페어링 포트는 다릅니다.");return;}
        requireLocal(()->startOperation(digits,a,b));
    }
    private boolean allowed(){return Build.VERSION.SDK_INT<37||checkSelfPermission(LAN)==PackageManager.PERMISSION_GRANTED;}
    private void requireLocal(Runnable then){
        if(allowed()){then.run();return;}
        afterPermission=then;requestPermissions(new String[]{LAN},NETWORK);
    }
    private void approve(){
        if(!Phone.supported()){toast("삼성 갤럭시가 필요합니다.");return;}
        db.consent();
        ArrayList<String> list=new ArrayList<>();
        if(!allowed())list.add(LAN);
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            list.add(Manifest.permission.POST_NOTIFICATIONS);
        if(list.isEmpty()){draw();showSettings();return;}
        requestPermissions(list.toArray(new String[0]),PERMS);
    }
    @Override public void onRequestPermissionsResult(int id,String[] names,int[] result){
        super.onRequestPermissionsResult(id,names,result);
        if(!allowed()){
            afterPermission=null;
            if(page!=SETUP)connectPage(restore);else draw();
            toast("이 휴대폰의 무선 디버깅을 찾으려면 주변 기기 권한이 필요합니다.");return;
        }
        if(id==PERMS){draw();showSettings();}
        if(id==NETWORK&&afterPermission!=null){Runnable action=afterPermission;afterPermission=null;action.run();}
    }
    private void showSettings(){
        int port=parse(linkPort);if(port<0)return;
        requireLocal(()->{
            if(!db.paired()||again)RunService.prompt(this,restore,port);
            try{startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}
            catch(RuntimeException e){about();}
        });
    }
    private void about(){
        new AlertDialog.Builder(this).setTitle("개발자 옵션 켜기")
            .setMessage("휴대전화 정보에서 소프트웨어 정보로 이동해 빌드번호를 7번 누르세요. 잠금 인증 후 설정 첫 화면 아래에 개발자 옵션이 나타납니다.")
            .setPositiveButton("휴대전화 정보 열기",(d,w)->open(Settings.ACTION_DEVICE_INFO_SETTINGS)).setNegativeButton("닫기",null).show();
    }
    private void forget(){
        new AlertDialog.Builder(this).setTitle("연결 키를 지울까요?")
            .setMessage("촬영음 설정과 복원 기록은 유지됩니다. 기기에서도 무선 디버깅의 페어링된 기기 목록에서 Goyo@SMSM을 삭제하세요.")
            .setNegativeButton("취소",null).setPositiveButton("연결 해제",(d,w)->{
                try{LocalKey.forget();db.clearConnection();RunService.dismiss(this);navigate(HOME);toast("기기의 연결 키를 지웠습니다.");}
                catch(Exception ex){toast("연결 해제를 완료하지 못했습니다.");}
            }).show();
    }
    private void guide(){
        heading("조용한 촬영을 위한 안내");
        copy("갤럭시 기본 카메라 · Android 12 이상\n현재 기기  "+Build.MODEL+"  ·  Android "+Build.VERSION.RELEASE);
        step(1,"이 휴대폰만 연결합니다","Wi-Fi에 연결하고 개발자 옵션에서 무선 디버깅을 켜세요. 페어링 코드는 알림에 입력하거나 분할 화면에서 입력하세요.");
        step(2,"실제 촬영음을 확인하세요","설정값 확인 후 진동 또는 무음으로 바꾸고 카메라를 다시 여세요. 빈 책상처럼 사람이 없는 곳에서 확인하세요. 기종과 지역, One UI 버전에 따라 소리가 날 수 있습니다.");
        step(3,"사용 후 디버깅을 꺼 주세요","앱은 작업이 끝나면 연결을 닫습니다. 다음 작업에는 무선 디버깅을 다시 켜세요. 페어링이 만료되면 새 코드가 필요합니다.");
        step(4,"이전 설정을 복원할 수 있습니다","앱이 변경한 값은 홈 화면에서 복원하세요. 삭제 전 복원하는 것이 좋습니다. 소프트웨어 업데이트 뒤에는 설정이 바뀔 수 있습니다.");
        copy("타인의 사생활을 존중하고 촬영이 허용된 곳에서 동의를 받아 사용하세요. 앱은 사진·동영상·마이크에 접근하지 않습니다.");
        insert(root,button("소리 및 진동 설정",false,()->open(Settings.ACTION_SOUND_SETTINGS)),22);
        insert(root,link("개발자 옵션 열기",()->open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)),3);
        insert(root,center("고요  0.1.2     ·     SMSM",12,SUB,false),18);
        sponsor.attach(root);
    }
    private void open(String action){startSafe(new Intent(action));}
    private void appInfo(){startSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
    private void startSafe(Intent i){
        try{startActivity(i);}catch(RuntimeException e){toast("휴대폰 설정에서 해당 항목을 열어 주세요.");}
    }
    private void toast(String t){Toast.makeText(this,t,Toast.LENGTH_LONG).show();}
}
