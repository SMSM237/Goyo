package kr.smsm.goyo;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Minimal TLS-only ADB connection. No arbitrary shell, forwarding, install or file services. */
final class Transport implements Shutter.Device {
    static final int CNXN=0x4e584e43, STLS=0x534c5453, OPEN=0x4e45504f, OKAY=0x59414b4f, WRTE=0x45545257, CLSE=0x45534c43;
    private static final int LIMIT=1<<20;
    private final DataInputStream in;
    private final OutputStream out;
    private int next=1;
    private int lastClosed, lastRemote;
    private boolean modern, legacyShell;
    static class WireError extends IOException {
        final String reason;
        WireError(String reason){super(reason);this.reason=reason;}
    }
    Transport(InputStream in,OutputStream out){this.in=new DataInputStream(in);this.out=out;}
    static final class Packet {
        int cmd,a,b;
        byte[] data;
    }
    static ByteBuffer buffer(int n){return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);}
    void send(int op,int a,int b,byte[] payload) throws IOException {
        int check=0;
        if(!modern)for(byte v:payload)check+=v&255;
        // Use a single write for the header and body, including zero-payload ACKs.
        out.write(buffer(24+payload.length).putInt(op).putInt(a).putInt(b).putInt(payload.length)
                .putInt(check).putInt(~op).put(payload).array());
        out.flush();
    }
    private void ack(int op,int a,int b) throws IOException {send(op,a,b,new byte[0]);}
    Packet read() throws IOException {
        ByteBuffer h=buffer(24);
        in.readFully(h.array());
        Packet p=new Packet();
        p.cmd=h.getInt(); p.a=h.getInt(); p.b=h.getInt();
        int n=h.getInt(), checksum=h.getInt();
        if(n<0||n>LIMIT||h.getInt()!=~p.cmd) throw new WireError("FRAME");
        p.data=new byte[n];in.readFully(p.data);
        if(!modern && !(p.cmd==CNXN && p.a>=0x01000001) && checksum!=0) {
            int sum=0;for(byte k:p.data)sum+=k&255;
            if(checksum!=sum)throw new WireError("SUM");
        }
        return p;
    }
    void startTls() throws IOException {
        send(CNXN,0x01000001,LIMIT,"host::features=shell_v2".getBytes(UTF_8));
        Packet p=read();
        if(p.cmd!=STLS)throw new WireError(p.cmd==0x48545541?"AUTH":"STLS");
        ack(STLS,0x01000000,0);
    }
    void connected() throws IOException {
        Packet p=read();
        if(p.cmd!=CNXN)throw new WireError(p.cmd==0x48545541?"AUTH":"CNXN");
        String banner=new String(p.data,UTF_8);
        if(!banner.startsWith("device::"))throw new WireError("STATE");
        modern=p.a>=0x01000001;
        legacyShell=!banner.contains("shell_v2");
    }
    @Override public String run(Shutter.Command command) throws Exception {
        int local=next++,remote=0;
        String service=legacyShell?"shell:":"shell,v2,raw:";
        send(OPEN,local,0,(service+command.line+"\0").getBytes(UTF_8));
        ByteArrayOutputStream frames=new ByteArrayOutputStream();
        for(int i=0;i<128;i++){
            Packet p=read();
            // A late CLOSE for the immediately preceding stream must not fail the next request.
            if(p.cmd==CLSE && lastClosed!=0 && p.b==lastClosed && (p.a==lastRemote||p.a==0))continue;
            if(p.b!=local || (remote!=0 && remote!=p.a && !(p.cmd==CLSE && p.a==0)))
                throw new WireError("STREAM");
            if(p.cmd==OKAY && remote==0 && p.a!=0) remote=p.a;
            else if(p.cmd==WRTE && remote!=0) {
                if(frames.size()+p.data.length>32768) throw new IOException("Too much output");
                frames.write(p.data);ack(OKAY,local,remote);
            } else if(p.cmd==CLSE) {
                if(remote==0)throw new WireError("OPEN");
                lastClosed=local;lastRemote=remote;
                ack(CLSE,local,remote);
                if(legacyShell){
                    String text=new String(frames.toByteArray(),UTF_8).trim();
                    if(command==Shutter.Command.READ)return Shutter.check(text);
                    if(!text.isEmpty() && !(command==Shutter.Command.REMOVE && text.matches("Deleted [01] rows?")))
                        throw new WireError("DENY");
                    return ""; // Shutter requires a fresh readback before reporting success.
                }
                return decode(frames.toByteArray());
            } else throw new WireError("PACKET");
        }
        throw new WireError("LIMIT");
    }
    static String decode(byte[] raw) throws IOException {
        ByteBuffer data=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        ByteArrayOutputStream stdout=new ByteArrayOutputStream();
        boolean failure=false,done=false;
        while(data.hasRemaining()){
            if(done||data.remaining()<5)throw new WireError("PART");
            int channel=data.get()&255,len=data.getInt();
            if(len<0||len>data.remaining()) throw new WireError("SIZE");
            byte[] frame=new byte[len];data.get(frame);
            if(channel==1) stdout.write(frame);
            else if(channel==2)failure|=!new String(frame,UTF_8).trim().isEmpty();
            else if(channel==3&&len==1){done=true;failure|=frame[0]!=0;}
            else if(channel!=4)throw new WireError("CHANNEL");
        }
        if(!done||failure)throw new Shutter.Problem("휴대폰이 설정 요청을 거부했거나 완료 응답을 보내지 않았습니다. 연결과 기기 정책을 확인해 주세요.");
        return new String(stdout.toByteArray(),UTF_8).trim();
    }
}
