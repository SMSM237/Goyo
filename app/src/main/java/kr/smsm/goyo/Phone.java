package kr.smsm.goyo;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;

import java.io.IOException;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.SSLSocket;

/** Only the handset's own Wi-Fi and loopback addresses are candidates. */
@SuppressWarnings("deprecation")
final class Phone {
    private final Context app;
    private final Set<InetAddress> mine=new LinkedHashSet<>();
    private volatile boolean stopped;
    private volatile Socket socket;
    private final Shutter.Progress progress;
    private volatile int phase=6;
    int phase(){return phase;}
    private void step(int value,String message){phase=value;progress.step(value,message);}
    Phone(Context app,Shutter.Progress p) {this.app=app;progress=p;}
    void cancel() {
        stopped=true;
        try {if(socket!=null)socket.close();}catch(IOException ignored){}
    }
    private void check() throws InterruptedException { if(stopped||Thread.interrupted())throw new InterruptedException(); }
    private void addresses() throws Exception {
        ConnectivityManager cm=app.getSystemService(ConnectivityManager.class);
        for(Network net:cm.getAllNetworks()){
            NetworkCapabilities nc=cm.getNetworkCapabilities(net);
            if(nc==null||!nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
            LinkProperties lp=cm.getLinkProperties(net);
            if(lp==null)continue;
            for(LinkAddress a:lp.getLinkAddresses()) {
                InetAddress ip=a.getAddress();
                if(!ip.isAnyLocalAddress()&&!ip.isMulticastAddress())mine.add(ip);
            }
        }
        if(mine.isEmpty())throw new Shutter.Problem("신뢰하는 Wi-Fi에 연결한 뒤 무선 디버깅을 켜 주세요.");
        mine.add(InetAddress.getByAddress(new byte[]{127,0,0,1}));
    }
    private InetSocketAddress discover(boolean pairing) throws Exception {
        String type=pairing?"_adb-tls-pairing._tcp.":"_adb-tls-connect._tcp.";
        NsdManager nsd=app.getSystemService(NsdManager.class);
        BlockingQueue<NsdServiceInfo> pending=new LinkedBlockingQueue<>(32);
        AtomicBoolean failed=new AtomicBoolean();
        NsdManager.DiscoveryListener listener=new NsdManager.DiscoveryListener(){
            public void onStartDiscoveryFailed(String t,int error){failed.set(true);}
            public void onStopDiscoveryFailed(String t,int error){}
            public void onDiscoveryStarted(String t){}
            public void onDiscoveryStopped(String t){}
            public void onServiceLost(NsdServiceInfo item){}
            public void onServiceFound(NsdServiceInfo item){pending.offer(item);}
        };
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(7);
        nsd.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,listener);
        try {
            while(!failed.get()&&System.nanoTime()<end){
                check();
                NsdServiceInfo item=pending.poll(250,TimeUnit.MILLISECONDS);
                if(item==null)continue;
                CompletableFuture<NsdServiceInfo> result=new CompletableFuture<>();
                nsd.resolveService(item,new NsdManager.ResolveListener(){
                    public void onResolveFailed(NsdServiceInfo i,int error){result.complete(null);}
                    public void onServiceResolved(NsdServiceInfo i){result.complete(i);}
                });
                try {
                    NsdServiceInfo resolved=result.get(2,TimeUnit.SECONDS);
                    if(resolved==null||resolved.getPort()<1024||resolved.getPort()>65535)continue;
                    List<InetAddress> ips=Build.VERSION.SDK_INT>=34?resolved.getHostAddresses():Collections.singletonList(resolved.getHost());
                    for(InetAddress ip:ips)
                        if(ip!=null && mine.contains(ip) && !ip.isLoopbackAddress() && !ip.isLinkLocalAddress())
                            return new InetSocketAddress(ip,resolved.getPort());
                } catch(TimeoutException ignored){}
            }
        }finally{try{nsd.stopServiceDiscovery(listener);}catch(RuntimeException ignored){}}
        throw new Shutter.Problem(pairing?
            "[P13] 페어링 포트를 찾지 못했습니다. 코드 창을 열어 둔 채 알림에 포트와 코드를 한 칸 띄워 입력하세요.":
            "무선 디버깅을 켜고 다시 시도하세요. 검색이 안 되면 무선 디버깅 첫 화면에 있는 연결 포트를 입력하세요.");
    }
    private Socket dial(boolean pairing,int port,boolean preferLoopback) throws Exception {
        InetSocketAddress service=(port==0)?discover(pairing):null;
        if(service!=null)port=service.getPort();
        if(port<1024||port>65535)throw new Shutter.Problem("포트 번호를 확인해 주세요.");
        Set<InetAddress> candidates=new LinkedHashSet<>();
        if(!pairing)step(43,"연결 포트 확인 중");
        if(preferLoopback)for(InetAddress ip:mine)if(ip.isLoopbackAddress())candidates.add(ip);
        if(service!=null)candidates.add(service.getAddress());
        for(InetAddress ip:mine) if(ip instanceof Inet4Address)candidates.add(ip);
        for(InetAddress ip:mine) if(ip instanceof Inet6Address&&!ip.isLinkLocalAddress())candidates.add(ip);
        IOException last=null;
        for(InetAddress ip:candidates) {
            check();
            if(!mine.contains(ip) || (!ip.isLoopbackAddress()&&NetworkInterface.getByInetAddress(ip)==null))continue;
            Socket next=new Socket();
            socket=next;
            try {
                // Bind the source as well as the destination to this phone.
                next.bind(new InetSocketAddress(ip,0));next.connect(new InetSocketAddress(ip,port),1200);
                if(!next.getLocalAddress().equals(next.getInetAddress()))throw new IOException();
                next.setSoTimeout(5500);next.setTcpNoDelay(true);check();return next;
            }catch(IOException e){last=e;next.close();}
        }
        if(!pairing&&last!=null)throw last;
        throw new Shutter.Problem(pairing?"[P14] 페어링 포트에 연결되지 않습니다. 새로 연 코드 창의 포트를 확인하세요.":"무선 디버깅이 켜져 있는지 확인해 주세요. 연결 포트는 페어링 포트와 다릅니다.");
    }
    String execute(Store state,boolean restore,String code,int pairPort,int connectPort) throws Exception {
        if(!supported())throw new Shutter.Problem("삼성 기본 카메라가 있는 갤럭시에서만 설정할 수 있습니다.");
        if(!state.authorized())throw new Shutter.Problem("기기 연결에 먼저 동의해 주세요.");
        if(code.isEmpty()&&!state.paired())throw new Shutter.Problem("이 휴대폰에서 먼저 페어링해 주세요.");
        step(6,"Wi-Fi 연결 확인 중");
        addresses();
        LocalKey key;
        try {key=new LocalKey(!code.isEmpty(),state.legacyKey());}
        catch(Shutter.Problem e){throw e;}
        catch(Exception e){throw PairStatus.error(20,e);}
        if(!code.isEmpty()){
            step(14,"페어링 포트 찾는 중");
            try(Socket base=dial(true,pairPort,false)){
                key.pair(base,code,this::step);
                state.pairedNow();
            }
        }
        long started=android.os.SystemClock.elapsedRealtime();
        for(int attempt=0;;attempt++){
            check();
            step(39,attempt==0?"무선 디버깅 찾는 중":"저장된 키로 다시 연결 중");
            try{
                return connectOnce(key,state,restore,connectPort,attempt!=0);
            }catch(Exception e){
                // Only retry the connection / first read. Never replay a write on a lost reply.
                if(attempt!=0 || stopped || !LinkStatus.retry(phase,e) ||
                    android.os.SystemClock.elapsedRealtime()-started>15000)throw e;
                Thread.sleep(650);
            }
        }
    }
    private String connectOnce(LocalKey key,Store state,boolean restore,int port,boolean second) throws Exception{
        Socket base=dial(false,port,second);
        SSLSocket tls=null;
        try {
            check();
            step(51,"무선 디버깅 응답 확인 중");
            new Transport(base.getInputStream(),base.getOutputStream()).startTls();
            step(54,"보안 연결 확인 중");
            tls=key.open(base);
            step(58,"기기 연결 승인 확인 중");
            Transport channel=new Transport(tls.getInputStream(),tls.getOutputStream());
            channel.connected();check();
            return Shutter.apply(command->{check();return channel.run(command);},state,this::step,restore);
        } finally {
            // A close_notify error after a completed readback must not replace the result.
            if(tls!=null)try{tls.close();}catch(IOException ignored){}
            try{base.close();}catch(IOException ignored){}
        }
    }
    static boolean supported(){return "samsung".equalsIgnoreCase(Build.MANUFACTURER);}
}
