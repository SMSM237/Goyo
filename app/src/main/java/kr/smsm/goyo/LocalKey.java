package kr.smsm.goyo;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.net.ssl.SSLSockets;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.security.cert.CertificateException;
import java.security.interfaces.RSAPublicKey;
import javax.net.ssl.*;
import javax.security.auth.x500.X500Principal;

/** Android Keystore keeps the client signing key non-exportable across restarts. */
final class LocalKey extends X509ExtendedKeyManager {
    private static final String LEGACY="goyo.pair.v1", CURRENT="goyo.pair.v2";
    private final String aliasName;
    private final X509Certificate cert;
    private final PrivateKey key;
    private final SSLContext tls;
    private static KeyStore store() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);return store;
    }
    static void forget() throws Exception {
        KeyStore ks=store();
        for(String name:new String[]{LEGACY,CURRENT})if(ks.containsAlias(name))ks.deleteEntry(name);
    }
    LocalKey(boolean create,boolean legacy) throws Exception {
        // A new pairing uses the updated key policy. Keep existing successful pairings intact.
        aliasName=(!create&&legacy)?LEGACY:CURRENT;
        KeyStore ks=store();
        if(!ks.containsAlias(aliasName)){
            if(!create) throw new Shutter.Problem("연결 키가 없습니다. 새 페어링 코드를 입력해 주세요.");
            KeyPairGenerator gen=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA,"AndroidKeyStore");
            gen.initialize(new KeyGenParameterSpec.Builder(aliasName,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
                    .setKeySize(2048).setCertificateSubject(new X500Principal("CN=Goyo, O=SMSM"))
                    // TLS 1.3 can prepare the digest and PSS block in Conscrypt before the
                    // final private-key operation. This key is still only for signing/verification.
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                    .build());
            gen.generateKeyPair();
        }
        cert=(X509Certificate)ks.getCertificate(aliasName);key=(PrivateKey)ks.getKey(aliasName,null);
        if(cert==null || key==null) throw new GeneralSecurityException();
        tls=SSLContext.getInstance("TLSv1.3");
        // adbd supplies ephemeral, self-signed server certificates. Only same-device
        // sockets checked immediately before TLS are accepted. Pairing also uses SPAKE2.
        tls.init(new KeyManager[]{this},new TrustManager[]{new X509TrustManager(){
            public void checkClientTrusted(X509Certificate[] chain,String authType) throws CertificateException {throw new CertificateException();}
            public void checkServerTrusted(X509Certificate[] chain,String authType) throws CertificateException {
                if(chain==null||chain.length==0||!(chain[0].getPublicKey() instanceof RSAPublicKey)
                        || ((RSAPublicKey)chain[0].getPublicKey()).getModulus().bitLength()<2048)
                    throw new CertificateException();
            }
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
        }},new SecureRandom());
    }
    private SSLSocket secure(Socket base) throws Exception {
        if(!base.isConnected()||!base.getLocalAddress().equals(base.getInetAddress()))
            throw new IOException("Non-local endpoint");
        SSLSocket s=(SSLSocket)tls.getSocketFactory().createSocket(base,base.getInetAddress().getHostAddress(),base.getPort(),true);
        s.setUseClientMode(true);s.setEnabledProtocols(new String[]{"TLSv1.3"});
        s.setSoTimeout(11000);
        s.startHandshake();return s;
    }
    void pair(Socket base,String code,Shutter.Progress progress) throws Shutter.Problem {
        final int[] stage={21};
        progress.step(21,"보안 연결 확인 중");
        SSLSocket s=null;
        try {
            s=secure(base);
            stage[0]=22;
            byte[] exporter=SSLSockets.exportKeyingMaterial(s,Pairing.LABEL,null,64);
            if(exporter==null || exporter.length!=64)throw new GeneralSecurityException();
            Pairing.pair(s.getInputStream(),s.getOutputStream(),exporter,code,(RSAPublicKey)cert.getPublicKey(),n->{
                stage[0]=n;
                if(n==23)progress.step(26,"인증 정보 준비 중");
                if(n==24)progress.step(30,"페어링 정보 교환 중");
                if(n==25)progress.step(34,"기기 응답 확인 중");
            });
        } catch(Exception e) {throw PairStatus.error(stage[0],e);}
        finally{if(s!=null)try{s.close();}catch(IOException ignored){}}
    }
    SSLSocket open(Socket base) throws Exception {return secure(base);}
    public String[] getClientAliases(String type,Principal[] issuers){return new String[]{aliasName};}
    public String chooseClientAlias(String[] types,Principal[] issuers,Socket s){return aliasName;}
    public String chooseEngineClientAlias(String[] types,Principal[] issuers,SSLEngine e){return aliasName;}
    public String[] getServerAliases(String t,Principal[] i){return null;}
    public String chooseServerAlias(String t,Principal[] i,Socket s){return null;}
    public X509Certificate[] getCertificateChain(String alias){return aliasName.equals(alias)?new X509Certificate[]{cert}:null;}
    public PrivateKey getPrivateKey(String alias){return aliasName.equals(alias)?key:null;}
}
