package br.edu.utfpr.td.tsi.projeto_assinador.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;


import br.edu.utfpr.td.tsi.projeto_assinador.service.impl.SignatureServiceImpl;

import java.io.*;
import java.math.BigInteger;
import java.security.*;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Calendar;
import java.util.Date;

@Service
public class SignatureService {

    /**
     *  Internal class for easier data transportation between methods
     */
    private static class DerivedCredential {
        final X509Certificate certificate;
        final PrivateKey privateKey;

        DerivedCredential(X509Certificate certificate, PrivateKey privateKey) {
            this.certificate = certificate;
            this.privateKey = privateKey;
        }
    }

    static {
        Security.addProvider(new BouncyCastleProvider());
    }

    @Value("${certificate.path}")
    private String certificatePath;

    @Value("${certificate.password}")
    private String certificatePassword;

    @Value("${certificate.common_name}")
    private String certificateCommonName;

    @Value("${certificate.validity_time}")
    private int certificateValidityTime;

    @Value("${certificate.location}")
    private String certificateLocation;

    private DerivedCredential generateDerivedCertificate(String commonName) throws Exception {
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream certStream = new FileInputStream(certificatePath)) {
            keyStore.load(certStream, certificatePassword.toCharArray());
        }

        String alias = keyStore.aliases().nextElement();
        X509Certificate caCert = (X509Certificate) keyStore.getCertificate(alias);

        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        KeyPair derivedKeyPair = keyGen.generateKeyPair();

        Date notBefore = new Date();
        Calendar cal = Calendar.getInstance();
        cal.setTime(notBefore);
        cal.add(Calendar.MINUTE, certificateValidityTime);
        Date notAfter = cal.getTime();

        X500Name issuer = new X500Name(caCert.getSubjectX500Principal().getName());
        X500Name subject = new X500Name("CN=" + commonName);

        BigInteger serial = new BigInteger(64, new SecureRandom());
        X509v3CertificateBuilder certBuilder = new JcaX509v3CertificateBuilder(
                issuer,
                serial,
                notBefore,
                notAfter,
                subject,
                derivedKeyPair.getPublic()
        );

        PrivateKey caPrivateKey = (PrivateKey) keyStore.getKey(alias, certificatePassword.toCharArray());
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA")
                .build(caPrivateKey);

        X509CertificateHolder certHolder = certBuilder.build(signer);
        X509Certificate derivedCert = new JcaX509CertificateConverter()
                .setProvider("BC")
                .getCertificate(certHolder);

        derivedCert.verify(caCert.getPublicKey());

        return new DerivedCredential(derivedCert, derivedKeyPair.getPrivate());
    }

    public void signPDF(InputStream input, OutputStream output) throws Exception {
        DerivedCredential credential = generateDerivedCertificate(certificateCommonName);
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream certStream = new FileInputStream(certificatePath)) {
            ks.load(certStream, certificatePassword.toCharArray());
        }
        String alias = ks.aliases().nextElement();
        Certificate[] caChain = ks.getCertificateChain(alias);

        Certificate[] newChain = new Certificate[caChain.length + 1];
        newChain[0] = credential.certificate;
        System.arraycopy(caChain, 0, newChain, 1, caChain.length);

        PDDocument document = PDDocument.load(input);

        PDSignature signature = new PDSignature();
        signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
        signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
        signature.setName(certificateCommonName);
        signature.setLocation(certificateLocation);
        signature.setSignDate(Calendar.getInstance());

        SignatureServiceImpl signatureImpl = new SignatureServiceImpl(credential.privateKey, newChain);
        document.addSignature(signature, signatureImpl, new SignatureOptions());

        document.saveIncremental(output);
        document.close();
    }



}
