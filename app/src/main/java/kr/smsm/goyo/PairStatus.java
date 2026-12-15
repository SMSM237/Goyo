package kr.smsm.goyo;

import java.net.SocketTimeoutException;
import java.io.EOFException;
import java.net.SocketException;
import javax.crypto.AEADBadTagException;
import javax.net.ssl.SSLHandshakeException;
import java.security.InvalidKeyException;

/** No exception messages, codes, keys, network identifiers or host addresses are logged. */
final class PairStatus {
    static Shutter.Problem error(int phase,Exception ex){
        String kind="";
        for(Throwable t=ex;t!=null;t=t.getCause()){
            if(t instanceof InvalidKeyException){kind="KEY";break;}
            if(t instanceof SocketTimeoutException){kind="TIME";break;}
            if(t instanceof AEADBadTagException){kind="TAG";break;}
            if(t instanceof SSLHandshakeException)kind="TLS";
            if(t instanceof EOFException || t instanceof SocketException)kind="END";
            if(t==t.getCause())break;
        }
        String prefix="[P"+phase+(kind.isEmpty()?"":"-"+kind)+"] ";
        String reason;
        switch(phase){
            case 20:reason="기기 인증 키를 열 수 없습니다. 화면 잠금을 해제하고 다시 시도하세요.";break;
            case 21:reason="코드 확인 전 보안 연결이 중단됐습니다. 페어링 창에 표시된 포트를 확인하세요.";break;
            case 22:reason="보안 연결에서 페어링용 키를 만들지 못했습니다.";break;
            case 23:reason="기기 인증 정보를 준비할 수 없습니다.";break;
            case 24:reason="페어링 정보 교환이 중단됐습니다. 코드 창을 닫지 말고 알림에서 입력하세요.";break;
            case 25:reason="등록 응답을 받지 못했습니다. 페어링 창을 새로 열고 그 창의 포트와 코드를 함께 입력하세요.";break;
            case 26:reason="인증 정보가 일치하지 않습니다. 새 창의 페어링 포트와 6자리 코드를 함께 입력하세요.";break;
            default:reason="기기에서 예상과 다른 페어링 응답을 보냈습니다.";
        }
        return new Shutter.Problem(prefix+reason);
    }
}
