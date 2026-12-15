package kr.smsm.goyo;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.util.*;
import javax.crypto.Cipher;
import static kr.smsm.goyo.Shutter.Command.*;

public final class CoreTest {
    static int passed;
    static void test(boolean ok,String label) {
        if(!ok) throw new AssertionError(label);
        System.out.println(++passed+"  "+label);
    }
    interface Checked { void run() throws Exception; }
    static void rejects(Checked action,String label) throws Exception {
        boolean caught=false;
        try{action.run();}catch(Exception expected){caught=true;}
        test(caught,label);
    }
    static class Fake implements Shutter.Device,Shutter.History,Shutter.Progress {
        String value,backup,last;
        boolean persist=true,failAfterWrite=false;
        int progress;
        List<Shutter.Command> calls=new ArrayList<>();
        Fake(String value){this.value=value;}
        public void step(int p,String s){if(p<progress)throw new AssertionError();progress=p;}
        public String original(){return backup;}
        public void backup(String v)throws Exception{backup=v;}
        public void finish(String v,boolean remove){last=v;if(remove)backup=null;}
        public String run(Shutter.Command c)throws Exception{
            calls.add(c);
            if(c==READ)return value+"\n";
            if(backup==null)throw new AssertionError("write without backup");
            if(persist)value=c==MUTE?"0":c==AUDIBLE?"1":"null";
            if(failAfterWrite)throw new EOFException();
            return "";
        }
        void apply(boolean restoring)throws Exception{
            calls.clear();progress=0;Shutter.apply(this,this,this,restoring);
        }
    }
    static byte[] part(int id,byte... body){
        return Transport.buffer(5+body.length).put((byte)id).putInt(body.length).put(body).array();
    }
    static byte[] join(byte[]... b)throws IOException {
        ByteArrayOutputStream o=new ByteArrayOutputStream();for(byte[] v:b)o.write(v);return o.toByteArray();
    }
    public static void main(String[] args)throws Exception{
        Fake first=new Fake("1");first.apply(false);
        test("1".equals(first.backup)&&"0".equals(first.last)&&first.calls.equals(Arrays.asList(READ,MUTE,READ)),"Mute, backup, read back");
        first.apply(false);
        test("1".equals(first.backup)&&first.calls.equals(Arrays.asList(READ,READ)),"Repeat preserves backup");
        first.apply(true);test(first.backup==null&&"1".equals(first.last),"Restore 1");
        Fake empty=new Fake("null");empty.apply(false);empty.apply(true);
        test(empty.calls.equals(Arrays.asList(READ,REMOVE,READ))&&"null".equals(empty.last),"Restore absence by deleting only the key");
        Fake prior=new Fake("0");prior.apply(false);
        test(prior.backup==null&&prior.calls.equals(Arrays.asList(READ,READ)),"Pre-existing mute not claimed");
        rejects(()->prior.apply(true),"No restore without backup");
        Fake denied=new Fake("permission denied");
        rejects(()->denied.apply(false),"Reject unexpected settings response");
        test(denied.calls.size()==1&&denied.backup==null,"No write on read failure");
        Fake refused=new Fake("1");refused.persist=false;
        rejects(()->refused.apply(false),"Refuse false success on write mismatch");
        test(refused.last==null&&refused.backup!=null,"Failed verification retains recovery value");
        Fake loss=new Fake("1");loss.failAfterWrite=true;
        rejects(()->loss.apply(false),"Interrupt mid-write");
        loss.failAfterWrite=false;loss.apply(true);
        test(loss.backup==null&&"1".equals(loss.last),"Recover after interruption");
        Fake changed=new Fake("null");changed.apply(false);changed.value="1";
        rejects(()->changed.apply(true),"External change stops restore");
        test("1".equals(changed.value)&&changed.calls.size()==1,"No external overwrite");
        Fake media=new Fake("1"){public void backup(String v)throws IOException{throw new IOException();}};
        rejects(()->media.apply(false),"Storage failure");
        test(media.calls.size()==1,"No write after backup failure");
        byte[] output=part(1,(byte)'0',(byte)'\n'),good=part(3,(byte)0);
        rejects(()->Transport.decode(output),"Missing shell exit status");
        rejects(()->Transport.decode(join(output,part(3,(byte)1))),"Nonzero exit");
        rejects(()->Transport.decode(join(output,part(2,(byte)'!'),good)),"Error stream");
        rejects(()->Transport.decode(join(good,output)),"Unexpected shell payload after exit");
        rejects(()->Transport.decode(new byte[]{1,127,0,0,0}),"Truncated shell payload");
        ByteArrayOutputStream wire=new ByteArrayOutputStream(),sink=new ByteArrayOutputStream();
        Transport mock=new Transport(null,wire);
        mock.send(Transport.CNXN,0,0,"device::features=shell_v2;\0".getBytes(StandardCharsets.US_ASCII));
        mock.send(Transport.OKAY,24,1,new byte[0]);
        mock.send(Transport.WRTE,24,1,Arrays.copyOfRange(output,0,3));
        mock.send(Transport.WRTE,24,1,join(Arrays.copyOfRange(output,3,output.length),good));
        mock.send(Transport.CLSE,24,1,new byte[0]);
        Transport session=new Transport(new ByteArrayInputStream(wire.toByteArray()),sink);
        session.connected();
        test("0".equals(session.run(READ)),"Fragmented shell v2 result");
        String sent=new String(sink.toByteArray(),StandardCharsets.US_ASCII);
        test(sent.contains("shell,v2,raw:"+READ.line+"\0"),"Requested only the allowlisted setting");
        byte[] tamper=wire.toByteArray();tamper[20]^=1;
        rejects(()->new Transport(new ByteArrayInputStream(tamper),sink).read(),"Corrupt ADB magic");
        rejects(()->new Transport(new ByteArrayInputStream(wire.toByteArray()),sink).startTls(),"Reject non-TLS endpoint");
        byte[] aes=new byte[16],info=new byte[8192];new SecureRandom().nextBytes(aes);
        byte[] enc=Pairing.crypt(Cipher.ENCRYPT_MODE,aes,info);enc[32]^=1;
        rejects(()->Pairing.crypt(Cipher.DECRYPT_MODE,aes,enc),"Reject tampered pairing message");
        rejects(()->Pairing.pair(null,null,new byte[64],"1234",null),"Reject invalid pairing code");
        KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA");gen.initialize(2048);
        byte[] pub=Pairing.publicInfo((RSAPublicKey)gen.generateKeyPair().getPublic());
        test(pub.length==8192&&pub[0]==0&&new String(pub,1,710,StandardCharsets.US_ASCII).contains(" Goyo@SMSM"),"ADB public key layout");
        test(LinkStatus.retry(54,new EOFException()),"Retry a transport interruption before commands");
        test(!LinkStatus.retry(82,new EOFException())&&!LinkStatus.retry(94,new EOFException()),"Do not replay a write after losing the reply");
        test(!LinkStatus.retry(58,new Transport.WireError("AUTH")),"No retries on authentication denial");
        test(LinkStatus.report(54,new javax.net.ssl.SSLHandshakeException("123456")).startsWith("[C54-TLS]"),"Label secure connection phase");
        test(LinkStatus.report(62,new EOFException("secret")).startsWith("[S62-EOF]")&&!LinkStatus.report(62,new EOFException("secret")).contains("secret"),"Redact error details");
        test(LinkStatus.report(94,new java.net.SocketTimeoutException()).startsWith("[S94-TIME]"),"Label readback timeout");
        wire.reset();sink.reset();
        mock.send(Transport.CNXN,0x01000001,1048576,"device::features=shell_v2".getBytes(StandardCharsets.US_ASCII));
        for(int i=1;i<=3;i++){
            mock.send(Transport.OKAY,30+i,i,new byte[0]);
            mock.send(Transport.WRTE,30+i,i,i==2?good:join(part(1,(byte)(i==1?'1':'0')),good));
            mock.send(Transport.CLSE,0,i,new byte[0]);
            if(i<3)mock.send(Transport.CLSE,30+i,i,new byte[0]);
        }
        Transport channel=new Transport(new ByteArrayInputStream(wire.toByteArray()),sink);
        channel.connected();
        Fake f=new Fake("1");Shutter.apply(channel,f,f,false);
        test("0".equals(f.last)&&"1".equals(f.backup),"Read/write/verify with zero and duplicate CLOSE");
        wire.reset();sink.reset();
        mock.send(Transport.CNXN,0x01000001,1048576,"device::features=cmd".getBytes(StandardCharsets.US_ASCII));
        mock.send(Transport.OKAY,13,1,new byte[0]);
        mock.send(Transport.WRTE,13,1,"1\r\n".getBytes(StandardCharsets.US_ASCII));
        mock.send(Transport.CLSE,13,1,new byte[0]);
        Transport older=new Transport(new ByteArrayInputStream(wire.toByteArray()),sink);
        older.connected();
        test(older.run(READ).equals("1") && sink.toString("US-ASCII").contains("shell:"+READ.line),"Secure legacy shell read");
        wire.reset();sink.reset();
        mock.send(Transport.CNXN,0x01000001,1048576,"device::features=shell_v2".getBytes(StandardCharsets.US_ASCII));
        mock.send(Transport.OKAY,12,1,new byte[0]);
        mock.send(Transport.CLSE,0,1,new byte[0]);
        Transport shortRead=new Transport(new ByteArrayInputStream(wire.toByteArray()),sink);
        shortRead.connected();
        rejects(()->shortRead.run(READ),"No premature success with zero-id close");
        wire.reset();
        mock.send(Transport.CNXN,0x01000001,1048576,"device::features=shell_v2".getBytes(StandardCharsets.US_ASCII));
        mock.send(Transport.OKAY,12,1,new byte[0]);
        mock.send(Transport.WRTE,666,1,good);
        Transport wrong=new Transport(new ByteArrayInputStream(wire.toByteArray()),sink);
        wrong.connected();
        rejects(()->wrong.run(READ),"Reject wrong stream id");
        System.out.println("PASS "+passed);
    }
}
