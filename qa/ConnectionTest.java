package kr.smsm.goyo;

import java.io.*;
import java.net.*;
import java.security.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static kr.smsm.goyo.Shutter.Command.*;
import static kr.smsm.goyo.Transport.*;

/** Loopback only. The simulated peer checks command order and never executes commands. */
public final class ConnectionTest {
    static void require(boolean ok){if(!ok)throw new AssertionError("unexpected exchange");}
    static SSLSocket upgrade(SSLContext ctx,Socket sock,boolean client)throws Exception{
        SSLSocket ssl=(SSLSocket)ctx.getSocketFactory().createSocket(sock,"127.0.0.1",sock.getPort(),true);
        ssl.setUseClientMode(client);
        if(!client)ssl.setNeedClientAuth(true);
        ssl.setEnabledProtocols(new String[]{"TLSv1.3"});
        ssl.setSoTimeout(4000);
        ssl.startHandshake();
        require(ssl.getSession().getPeerCertificates().length>0);
        return ssl;
    }
    static Transport stream(Socket s)throws IOException{return new Transport(s.getInputStream(),s.getOutputStream());}
    static void simulate(SSLContext ctx,ServerSocket listener)throws Exception{
        try(Socket sock=listener.accept()){
            sock.setSoTimeout(4000);
            Transport clear=stream(sock);
            require(clear.read().cmd==CNXN);
            clear.send(STLS,0x01000000,0,new byte[0]);
            require(clear.read().cmd==STLS);
            try(SSLSocket tls=upgrade(ctx,sock,false)){
                Transport peer=stream(tls);
                peer.send(CNXN,0x01000001,1<<20,"device::features=shell_v2".getBytes(US_ASCII));
                Shutter.Command[] order={READ,MUTE,READ,READ,AUDIBLE,READ};
                String[] results={"1\n","","0\n","0\n","","1\n"};
                for(int i=0;i<order.length;i++){
                    Packet p=peer.read();
                    int device=10+i;
                    require(p.cmd==OPEN&&new String(p.data,US_ASCII).equals("shell,v2,raw:"+order[i].line+"\0"));
                    peer.send(OKAY,device,p.a,new byte[0]);
                    byte[] data=CoreTest.join(CoreTest.part(1,results[i].getBytes(US_ASCII)),CoreTest.part(3,(byte)0));
                    peer.send(WRTE,device,p.a,data);
                    Packet ok=peer.read();require(ok.cmd==OKAY&&ok.b==device);
                    peer.send(CLSE,i%2==0?0:device,p.a,new byte[0]);
                    Packet close=peer.read();require(close.cmd==CLSE&&close.b==device);
                }
            }
        }
    }
    public static void main(String[] args)throws Exception{
        KeyStore keys=KeyStore.getInstance("PKCS12");
        char[] password="testpass".toCharArray();
        try(InputStream in=new FileInputStream(args[0])){keys.load(in,password);}
        KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(keys,password);
        TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tm.init(keys);
        SSLContext ctx=SSLContext.getInstance("TLSv1.3");
        ctx.init(km.getKeyManagers(),tm.getTrustManagers(),null);
        InetAddress ip=InetAddress.getByName("127.0.0.1");
        try(ServerSocket listener=new ServerSocket(0,1,ip)){
            listener.setSoTimeout(4000);
            FutureTask<Void> server=new FutureTask<>(()->{simulate(ctx,listener);return null;});
            new Thread(server).start();
            try(Socket base=new Socket(ip,listener.getLocalPort())){
                base.setSoTimeout(4000);
                stream(base).startTls();
                try(SSLSocket tls=upgrade(ctx,base,true)){
                    Transport t=stream(tls);t.connected();
                    CoreTest.Fake history=new CoreTest.Fake("1");
                    Shutter.apply(t,history,history,false);
                    require("1".equals(history.backup)&&"0".equals(history.last));
                    history.progress=0;
                    Shutter.apply(t,history,history,true);
                    require(history.backup==null&&"1".equals(history.last));
                }
            }
            server.get(5,TimeUnit.SECONDS);
            System.out.println("PASS loopback TLS 1.3 mutual authentication, apply and restore with both CLOSE variants");
        }
    }
}
