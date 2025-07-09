package br.edu.utfpr.td.tsi.projeto_assinador.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.security.*;
import java.security.cert.Certificate;
import java.util.Calendar;

@Service
public class AssinaturaService {

    @Value("${certificado.caminho}")
    private String caminhoCertificado;

    @Value("${certificado.senha}")
    private String senhaCertificado;

    public void assinarPDF(InputStream input, OutputStream output) throws Exception {
        // Carrega o certificado
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream certStream = new FileInputStream(caminhoCertificado)) {
            ks.load(certStream, senhaCertificado.toCharArray());
        }

        String alias = ks.aliases().nextElement();
        PrivateKey privateKey = (PrivateKey) ks.getKey(alias, senhaCertificado.toCharArray());
        Certificate[] chain = ks.getCertificateChain(alias);

        // Carrega o PDF
        PDDocument document = PDDocument.load(input);

        // Cria a assinatura
        PDSignature signature = new PDSignature();
        signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
        signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
        signature.setName("Assinatura Digital");
        signature.setLocation("UTFPR");
        signature.setSignDate(Calendar.getInstance());

        SignatureServiceImpl assinatura = new SignatureServiceImpl(privateKey, chain);
        document.addSignature(signature, assinatura, new SignatureOptions());

        // Salva
        document.saveIncremental(output);
        document.close();
    }
}
