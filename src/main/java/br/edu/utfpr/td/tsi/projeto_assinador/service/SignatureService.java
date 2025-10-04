package br.edu.utfpr.td.tsi.projeto_assinador.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import br.edu.utfpr.td.tsi.projeto_assinador.service.impl.SignatureServiceImpl;

import java.io.*;
import java.security.*;
import java.security.cert.Certificate;
import java.util.Calendar;

@Service
public class SignatureService {

    @Value("${certificate.path}")
    private String certificatePath;

    @Value("${certificate.password}")
    private String certificatePassword;

    public void signPDF(InputStream input, OutputStream output) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream certStream = new FileInputStream(certificatePath)) {
            ks.load(certStream, certificatePassword.toCharArray());
        }

        String alias = ks.aliases().nextElement();
        PrivateKey privateKey = (PrivateKey) ks.getKey(alias, certificatePassword.toCharArray());
        Certificate[] chain = ks.getCertificateChain(alias);

        PDDocument document = PDDocument.load(input);

        PDSignature signature = new PDSignature();
        signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
        signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
        signature.setName("Assinatura Digital");
        signature.setLocation("UTFPR");
        signature.setSignDate(Calendar.getInstance());

        SignatureServiceImpl signatureImpl = new SignatureServiceImpl(privateKey, chain);
        document.addSignature(signature, signatureImpl, new SignatureOptions());

        document.saveIncremental(output);
        document.close();
    }
}
