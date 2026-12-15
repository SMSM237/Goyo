package kr.smsm.goyo;

import java.io.*;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import static java.math.BigInteger.ONE;
import static java.math.BigInteger.ZERO;
import static java.nio.charset.StandardCharsets.US_ASCII;

/** ADB Wi-Fi pairing v1. The six digits always come from the system pairing UI. */
final class Pairing {
    static final String LABEL = "adb-label\0";
    static final int INFO_SIZE = 8192;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final BigInteger P = ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    private static final BigInteger L = ONE.shiftLeft(252).add(new BigInteger("27742317777372353535851937790883648493"));
    private static final BigInteger D = BigInteger.valueOf(-121665).multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P);
    private static final BigInteger I = BigInteger.valueOf(2).modPow(P.subtract(ONE).shiftRight(2), P);
    private static final Point BASE = Point.from("5866666666666666666666666666666666666666666666666666666666666666");
    // Fixed public points for BoringSSL's Edwards25519 SPAKE2 protocol.
    private static final Point M = Point.from("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e");
    private static final Point N = Point.from("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778");

    static byte[] little(BigInteger x, int size) {
        byte[] out = new byte[size], be = x.toByteArray();
        for (int i=0; i<size && i<be.length; i++) out[i]=be[be.length-1-i];
        return out;
    }
    private static BigInteger integer(byte[] le) {
        byte[] be = new byte[le.length];
        for(int i=0;i<le.length;i++) be[i]=le[le.length-1-i];
        return new BigInteger(1,be);
    }
    private static BigInteger mul(BigInteger a, BigInteger b) { return a.multiply(b).mod(P); }
    private static final class Point {
        final BigInteger x,y,z,t;
        Point(BigInteger x,BigInteger y,BigInteger z,BigInteger t) {this.x=x;this.y=y;this.z=z;this.t=t;}
        static Point from(String hex) {
            byte[] a=new byte[32];
            for(int i=0;i<32;i++) a[i]=(byte)Integer.parseInt(hex.substring(2*i,2*i+2),16);
            return decode(a);
        }
        static Point decode(byte[] bytes) {
            if(bytes.length!=32) throw new IllegalArgumentException();
            BigInteger packed=integer(bytes), y=packed.clearBit(255);
            if(y.compareTo(P)>=0) throw new IllegalArgumentException();
            BigInteger yy=mul(y,y);
            BigInteger xx=mul(yy.subtract(ONE),mul(D,yy).add(ONE).modInverse(P));
            BigInteger x=xx.modPow(P.add(BigInteger.valueOf(3)).shiftRight(3),P);
            if(!mul(x,x).equals(xx)) x=mul(x,I);
            if(!mul(x,x).equals(xx) || (x.signum()==0 && packed.testBit(255))) throw new IllegalArgumentException();
            if(x.testBit(0)!=packed.testBit(255)) x=P.subtract(x);
            return new Point(x,y,ONE,mul(x,y));
        }
        Point add(Point q) {
            BigInteger a=mul(y.subtract(x),q.y.subtract(q.x)), b=mul(y.add(x),q.y.add(q.x));
            BigInteger c=mul(mul(t,q.t),D).shiftLeft(1), d=mul(z,q.z).shiftLeft(1);
            BigInteger e=b.subtract(a), f=d.subtract(c), g=d.add(c), h=b.add(a);
            return new Point(mul(e,f),mul(g,h),mul(f,g),mul(e,h));
        }
        Point negate() {return new Point(x.negate(),y,z,t.negate());}
        Point times(BigInteger s) {
            Point acc=new Point(ZERO,ONE,ONE,ZERO);
            for(int i=255;i>=0;i--) {
                Point dbl=acc.add(acc), sum=dbl.add(this);
                acc=s.testBit(i)?sum:dbl;
            }
            return acc;
        }
        byte[] encode() {
            BigInteger iz=z.modInverse(P), a=mul(x,iz), b=mul(y,iz);
            return little(a.testBit(0)?b.setBit(255):b,32);
        }
    }
    static final class Exchange {
        final byte[] message;
        private final byte[] passwordHash;
        private final BigInteger secret,mask;
        Exchange(byte[] password) throws Exception {
            byte[] tmp=new byte[64];
            do { RANDOM.nextBytes(tmp); } while(integer(tmp).mod(L).signum()==0);
            secret=integer(tmp).mod(L).shiftLeft(3);
            Arrays.fill(tmp,(byte)0);
            passwordHash=MessageDigest.getInstance("SHA-512").digest(password);
            BigInteger s=integer(passwordHash).mod(L);
            // Equivalent scalar modulo L that is also a multiple of the cofactor.
            mask=s.add(L.multiply(BigInteger.valueOf((-5*s.intValue())&7)));
            message=BASE.times(secret).add(M.times(mask)).encode();
        }
        byte[] derive(byte[] peer) throws Exception {
            Point other=Point.decode(peer).add(N.times(mask).negate());
            Point shared=other.times(secret);
            if(shared.x.signum()==0) throw new IOException("Invalid peer");
            MessageDigest hash=MessageDigest.getInstance("SHA-512");
            for(byte[] part:new byte[][]{"adb pair client\0".getBytes(US_ASCII),"adb pair server\0".getBytes(US_ASCII),
                    message,peer,shared.encode(),passwordHash}) {
                hash.update(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(part.length).array());
                hash.update(part);
            }
            Arrays.fill(passwordHash,(byte)0);
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(new byte[32],"HmacSHA256"));
            byte[] prk=mac.doFinal(hash.digest());
            mac.init(new SecretKeySpec(prk,"HmacSHA256"));
            Arrays.fill(prk,(byte)0);
            mac.update("adb pairing_auth aes-128-gcm key".getBytes(US_ASCII));
            mac.update((byte)1);
            return Arrays.copyOf(mac.doFinal(),16);
        }
    }
    static byte[] publicInfo(RSAPublicKey key) {
        BigInteger n=key.getModulus();
        if(n.bitLength()!=2048) throw new IllegalArgumentException();
        ByteBuffer b=ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(64).putInt(-n.modInverse(ONE.shiftLeft(32)).intValue());
        b.put(little(n,256)).put(little(ONE.shiftLeft(4096).mod(n),256)).putInt(key.getPublicExponent().intValue());
        byte[] info=new byte[INFO_SIZE];
        byte[] encoded=(Base64.getEncoder().encodeToString(b.array())+" Goyo@SMSM").getBytes(US_ASCII);
        System.arraycopy(encoded,0,info,1,encoded.length);
        return info;
    }
    static byte[] crypt(int op,byte[] key,byte[] data) throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(op,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,new byte[12]));
        return c.doFinal(data);
    }
    static void send(DataOutputStream out,int type,byte[] data) throws IOException {
        out.writeByte(1);out.writeByte(type);out.writeInt(data.length);out.write(data);out.flush();
    }
    static byte[] receive(DataInputStream in,int type,int size) throws IOException {
        if(in.readUnsignedByte()!=1 || in.readUnsignedByte()!=type || in.readInt()!=size)
            throw new IOException("Unexpected pairing packet");
        byte[] b=new byte[size];in.readFully(b);return b;
    }
    static void pair(InputStream input,OutputStream output,byte[] exporter,String code,RSAPublicKey publicKey) throws Exception {
        pair(input,output,exporter,code,publicKey,n->{});
    }
    static void pair(InputStream input,OutputStream output,byte[] exporter,String code,RSAPublicKey publicKey,
                     java.util.function.IntConsumer stage) throws Exception {
        stage.accept(23);
        if(!code.matches("[0-9]{6}") || exporter==null || exporter.length!=64) throw new IOException("Invalid pairing input");
        DataInputStream in=new DataInputStream(input);
        DataOutputStream out=new DataOutputStream(output);
        byte[] password=ByteBuffer.allocate(70).put(code.getBytes(US_ASCII)).put(exporter).array();
        Exchange ex=new Exchange(password);
        Arrays.fill(password,(byte)0);Arrays.fill(exporter,(byte)0);
        stage.accept(24);
        send(out,0,ex.message);
        byte[] key=ex.derive(receive(in,0,32));
        try {
            stage.accept(25);
            send(out,1,crypt(Cipher.ENCRYPT_MODE,key,publicInfo(publicKey)));
            byte[] encrypted=receive(in,1,INFO_SIZE+16);
            stage.accept(26);
            byte[] peer=crypt(Cipher.DECRYPT_MODE,key,encrypted);
            stage.accept(27);
            if(peer.length!=INFO_SIZE || peer[0]!=1 || peer[1]==0) throw new IOException("No device GUID");
        } finally { Arrays.fill(key,(byte)0); }
    }
}
