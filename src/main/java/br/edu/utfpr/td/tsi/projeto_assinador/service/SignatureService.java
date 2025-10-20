package br.edu.utfpr.td.tsi.projeto_assinador.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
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
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").build(caPrivateKey);

        X509CertificateHolder certHolder = certBuilder.build(signer);
        X509Certificate derivedCert = new JcaX509CertificateConverter().setProvider("BC").getCertificate(certHolder);
        derivedCert.verify(caCert.getPublicKey());

        return new DerivedCredential(derivedCert, derivedKeyPair.getPrivate());
    }

    public void signPDF(InputStream input, OutputStream output, String userName, String userEmail) throws Exception {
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

        File tempFile = File.createTempFile("pdf_com_estampa_", ".pdf");
        try (PDDocument tempDoc = PDDocument.load(input)) {
            addVisualSignature(tempDoc, userName, userEmail);
            tempDoc.save(tempFile);
        }

        PDDocument document = PDDocument.load(tempFile);

        try {
            addVisualSignature(document, userName, userEmail);
        } catch (IOException e) {
            System.err.println("Erro ao adicionar estampa visual: " + e.getMessage());
        }

        PDSignature signature = new PDSignature();
        signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
        signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
        signature.setName(userName);
        signature.setContactInfo(userEmail);
        signature.setLocation(certificateLocation);
        signature.setSignDate(Calendar.getInstance());

        SignatureServiceImpl signatureImpl = new SignatureServiceImpl(credential.privateKey, newChain);
        document.addSignature(signature, signatureImpl, new SignatureOptions());

        document.saveIncremental(output);
        document.close();
    }

    private void addVisualSignature(PDDocument document, String signerName, String signerEmail) throws IOException {
        PDPage lastPage = document.getPage(document.getNumberOfPages() - 1);

        try (PDPageContentStream contentStream = new PDPageContentStream(document, lastPage,
                PDPageContentStream.AppendMode.APPEND, true, true)) {

            float rectWidth = 250;
            float rectHeight = 80;
            float rectX = 40;
            float rectY = 40;

            contentStream.setLineWidth(0.5f);
            contentStream.addRect(rectX, rectY, rectWidth, rectHeight);
            contentStream.stroke();

            try (InputStream logoStream = getClass().getClassLoader().getResourceAsStream("images/utfpr_logo.png")) {
                if (logoStream == null) {
                    throw new FileNotFoundException("Logo não encontrado em 'resources/images/utfpr_logo.png'");
                }
                PDImageXObject logoImage = PDImageXObject.createFromByteArray(document, logoStream.readAllBytes(),
                        "utfpr_logo");

                float logoX = rectX + 10;
                float logoY = rectY + 15;
                float logoWidth = 50;
                float logoHeight = 50;

                contentStream.drawImage(logoImage, logoX, logoY, logoWidth, logoHeight);

            } catch (Exception e) {
                System.err.println("Erro ao carregar logo: " + e.getMessage());
            }

            PDType1Font fontRegular = PDType1Font.HELVETICA;
            PDType1Font fontBold = PDType1Font.HELVETICA_BOLD;

            contentStream.beginText();

            float textX = rectX + 75;
            float textY = rectY + 55;

            contentStream.setFont(fontRegular, 9);
            contentStream.newLineAtOffset(textX, textY);
            contentStream.showText("Assinado digitalmente por:");

            contentStream.setFont(fontBold, 10);
            contentStream.newLineAtOffset(0, -14);
            contentStream.showText(signerName);

            contentStream.setFont(fontRegular, 9);
            contentStream.newLineAtOffset(0, -14);
            contentStream.showText(signerEmail);

            contentStream.endText();

            System.out.println("Sucesso em adicionar estampa");

        } catch (Exception e) {
            System.err.println("Erro em adicionar estampa" + e.getMessage());
        }
    }
}
