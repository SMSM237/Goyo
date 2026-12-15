package kr.smsm.goyo;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class RunService extends Service {
    static final String CHANNEL="goyo.operations";
    static final int PROMPT=101, WORK=102, RESULT=103;
    static final String REPLY="kr.smsm.goyo.REPLY", RUN="kr.smsm.goyo.RUN";
    static class Status {
        final int percent;
        final String text;
        final boolean restore;
        Status(int value,String message,boolean restore){this.percent=value;this.text=message;this.restore=restore;}
        boolean busy(){return percent>0&&percent<100;}
    }
    static Status status=new Status(0,"",false);
    static Runnable listener;
    static void update(Status next) {
        status=next;
        if(listener!=null)listener.run();
    }
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Phone phone;
    private boolean active;
    private boolean restoring;
    private NotificationManager nm;
    private final Runnable timeout=()->{
        if(active) {
            phone.cancel();
            finishOperation(false,LinkStatus.report(phone.phase(),new java.net.SocketTimeoutException()));
        }
    };
    static void channel(Context c) {
        NotificationChannel channel=new NotificationChannel(CHANNEL,"기기 연결 및 진행 상태",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);channel.setSound(null,null);
        c.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }
    static Notification.Builder note(Context c,String title,String line) {
        Intent i=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap=PendingIntent.getActivity(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_note).setColor(0xff208578)
            .setContentTitle(title).setContentText(line).setStyle(new Notification.BigTextStyle().bigText(line))
            .setContentIntent(tap).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_SECRET);
    }
    static void dismiss(Context c) {
        new Store(c).disarm();
        c.getSystemService(NotificationManager.class).cancel(PROMPT);
    }
    static void prompt(Context c,boolean restore,int connectPort){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(!nm.areNotificationsEnabled())return;
        Store db=new Store(c);
        channel(c);
        String token=db.issue(restore);
        Intent i=new Intent(c,RunService.class).setAction(REPLY).putExtra("token",token)
            .putExtra("restore",restore).putExtra("connectPort",connectPort);
        PendingIntent pending=PendingIntent.getForegroundService(c,42,i,PendingIntent.FLAG_CANCEL_CURRENT|PendingIntent.FLAG_MUTABLE|PendingIntent.FLAG_ONE_SHOT);
        RemoteInput remote=new RemoteInput.Builder("digits").setAllowFreeFormInput(true).setLabel("6자리 코드 또는 포트 코드").build();
        Notification.Action action=new Notification.Action.Builder(null,"코드 입력",pending)
            .setAllowGeneratedReplies(false).setSemanticAction(Notification.Action.SEMANTIC_ACTION_REPLY)
            .addRemoteInput(remote).setAuthenticationRequired(true).build();
        nm.notify(PROMPT,note(c,restore?"연결 후 원래 설정 복원":"연결 후 카메라 무음 설정",
            "페어링 창을 열어 두고 6자리 코드를 입력하세요. 직접 입력할 때는 페어링 포트와 코드를 한 칸 띄워 적으세요.")
            .setTimeoutAfter(300000).setCategory(Notification.CATEGORY_MESSAGE).addAction(action).build());
    }
    static void launch(Context c,boolean restore,String code,int pairPort,int connectPort){
        Intent i=new Intent(c,RunService.class).setAction(RUN).putExtra("restore",restore)
            .putExtra("code",code).putExtra("pairPort",pairPort).putExtra("connectPort",connectPort);
        c.startForegroundService(i);
    }
    private Notification ongoing(int percent,String text){
        return note(this,restoring?"원래 설정 복원":"카메라 무음 설정",text+" · "+percent+"%")
            .setOngoing(true).setProgress(100,percent,false).setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE).build();
    }
    public int onStartCommand(Intent i,int flags,int id) {
        if(active)return START_NOT_STICKY;
        nm=getSystemService(NotificationManager.class);
        channel(this);
        restoring=i!=null&&i.getBooleanExtra("restore",false);
        Notification first=ongoing(2,"연결 준비 중");
        if(Build.VERSION.SDK_INT>=34) startForeground(WORK,first,ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE);
        else startForeground(WORK,first);
        nm.cancel(RESULT);active=true;
        Store db=new Store(this);
        String digits="";
        int pairing=0;
        if(i==null||!db.authorized())return invalid();
        if(REPLY.equals(i.getAction())) {
            if(!db.accepts(i.getStringExtra("token"),restoring))return invalid();
            Bundle reply=RemoteInput.getResultsFromIntent(i);
            String text=reply==null?"":reply.getCharSequence("digits","").toString().trim();
            if(text.matches("[0-9]{4,5}\\s+[0-9]{6}")){
                String[] parts=text.split("\\s+");
                pairing=Integer.parseInt(parts[0]);digits=parts[1];
            } else digits=text.replaceAll("\\s+","");
            if(!digits.matches("[0-9]{6}")){
                dismiss(this);
                finishOperation(false,"페어링 창의 6자리 숫자를 입력해 주세요. 앱에서 다시 시도할 수 있습니다.");
                return START_NOT_STICKY;
            }
        } else if(RUN.equals(i.getAction())) {
            digits=i.getStringExtra("code");pairing=i.getIntExtra("pairPort",0);
            if(digits==null||(!digits.isEmpty()&&!digits.matches("[0-9]{6}")))return invalid();
        } else return invalid();
        int connection=i.getIntExtra("connectPort",0);
        final int pairPort=pairing;
        final String code=digits;
        dismiss(this);
        db.rememberError("",false);
        update(new Status(2,"연결 준비 중",restoring));
        phone=new Phone(this,(percent,text)->main.post(()->{
            if(!active)return;
            update(new Status(percent,text,restoring));
            nm.notify(WORK,ongoing(percent,text));
        }));
        main.postDelayed(timeout,45000);
        worker.execute(()->{
            try {
                String result=phone.execute(db,restoring,code,pairPort,connection);
                main.post(()->finishOperation(true,result));
            }catch(Exception ex){fail(LinkStatus.report(phone.phase(),ex));}
        });
        return START_NOT_STICKY;
    }
    private int invalid(){
        finishOperation(false,"연결 요청이 만료되었습니다. 앱에서 연결을 다시 시작해 주세요.");
        return START_NOT_STICKY;
    }
    private void fail(String message){main.post(()->finishOperation(false,message));}
    private void finishOperation(boolean success,String text){
        if(!active)return;
        active=false;main.removeCallbacks(timeout);
        if(!success && !text.startsWith("["))text="[A01] "+text;
        new Store(this).rememberError(success?"":text,restoring);
        update(new Status(success?100:-1,text,restoring));
        stopForeground(STOP_FOREGROUND_REMOVE);
        if(listener==null && nm.areNotificationsEnabled()){
            String title=success?(restoring?"원래 설정 복원 완료":"무음 설정값 확인 완료"):"연결 및 설정 확인 필요";
            String line=success&&!restoring?"진동·무음 모드에서 기본 카메라를 다시 열어 확인하세요. 사용 후 무선 디버깅을 꺼 주세요.":text;
            nm.notify(RESULT,note(this,title,line).setAutoCancel(true).build());
        }
        stopSelf();
    }
    @Override public void onDestroy(){
        active=false;main.removeCallbacksAndMessages(null);
        if(phone!=null)phone.cancel();
        worker.shutdownNow();super.onDestroy();
    }
    @Override public IBinder onBind(Intent i){return null;}
}
