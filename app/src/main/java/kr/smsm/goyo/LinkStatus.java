package kr.smsm.goyo;

import java.io.*;
import java.net.*;
import java.security.InvalidKeyException;
import java.security.cert.CertificateException;
import java.util.concurrent.TimeoutException;
import javax.net.ssl.SSLException;

/** Local, redacted failure report. Only fixed stage labels and categories are displayed. */
final class LinkStatus {
    static String kind(Throwable err){
        String code="IO";
        for(int i=0;i<10 && err!=null;i++,err=err.getCause()){
            if(err instanceof Transport.WireError)return ((Transport.WireError)err).reason;
            if(err instanceof SocketTimeoutException||err instanceof TimeoutException)return "TIME";
            if(err instanceof ConnectException)return "REFUSED";
            if(err instanceof InvalidKeyException)return "KEY";
            if(err instanceof CertificateException)return "CERT";
            if(err instanceof SecurityException)return "PERM";
            if(err instanceof EOFException)return "EOF";
            if(err instanceof InterruptedException)return "STOP";
            if(err instanceof SSLException)code="TLS";
            else if(err instanceof SocketException)code="SOCKET";
            else if(err instanceof Shutter.Problem)code="CHECK";
            else if(err instanceof RuntimeException)code="APP";
        }
        return code;
    }
    static boolean retry(int stage,Exception e){
        if(stage<43||stage>62||e instanceof Shutter.Problem||!(e instanceof IOException))return false;
        String type=kind(e);
        return !type.equals("KEY")&&!type.equals("CERT")&&!type.equals("AUTH")&&!type.equals("PERM")
                &&!type.equals("STATE")&&!type.equals("DENY");
    }
    static String report(int step,Exception e){
        String kind=kind(e);
        String id="["+(step>=62?"S":"C")+step+"-"+kind+"] ";
        if(e instanceof Shutter.Problem&&e.getMessage()!=null){
            if(e.getMessage().startsWith("["))return e.getMessage();
            return id+e.getMessage();
        }
        if(kind.equals("PERM"))return id+"주변 기기 권한과 무선 디버깅 허용 상태를 확인해 주세요.";
        if(step<=6)return id+"현재 Wi-Fi 연결을 확인할 수 없습니다.";
        if(step<=39)return id+"연결 포트를 찾지 못했습니다. 무선 디버깅 첫 화면의 포트를 직접 입력하세요.";
        if(step<=47)return id+"연결 포트에 접속하지 못했습니다. 무선 디버깅 첫 화면의 포트 번호를 확인하세요.";
        if(step==51)return id+"무선 디버깅 응답을 받지 못했습니다. 코드 창이 아닌 첫 화면의 연결 포트를 확인하세요.";
        if(step==54)return id+"보안 연결을 완료하지 못했습니다. 저장된 페어링은 그대로 유지됩니다.";
        if(step==58)return id+"기기에서 연결 승인을 받지 못했습니다. 무선 디버깅을 껐다 켜고 다시 시도하세요.";
        if(step==62)return id+"연결 후 촬영음 설정을 읽지 못했습니다. 변경을 시도하지 않았습니다.";
        if(step==72)return id+"원래 설정을 저장하지 못해 변경을 멈췄습니다.";
        if(step>=82)return id+"변경 여부를 확인하지 못했습니다. 원래 설정 기록을 확인하세요.";
        return id+"기기 연결 중 오류가 발생했습니다.";
    }
}
