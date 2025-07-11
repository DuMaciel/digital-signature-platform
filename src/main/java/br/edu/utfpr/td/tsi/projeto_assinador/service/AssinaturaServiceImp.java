package br.edu.utfpr.td.tsi.projeto_assinador.service;

import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureInterface;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

import java.io.InputStream;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.util.Collections;

public class AssinaturaServiceImp implements SignatureInterface {

    private final PrivateKey privateKey;
    private final Certificate[] chain;

    public AssinaturaServiceImp(PrivateKey privateKey, Certificate[] chain) {
        this.privateKey = privateKey;
        this.chain = chain;
    }

    @Override
    public byte[] sign(InputStream content) {
        try {
            byte[] contentBytes = content.readAllBytes();
            CMSProcessableByteArray contentData = new CMSProcessableByteArray(contentBytes);

            CMSSignedDataGenerator gen = new CMSSignedDataGenerator();
            var builder = new JcaSignerInfoGeneratorBuilder(
                    new JcaDigestCalculatorProviderBuilder().build());

            gen.addSignerInfoGenerator(builder.build(
                    new JcaContentSignerBuilder("SHA256withRSA").build(privateKey),
                    (java.security.cert.X509Certificate) chain[0]));

            gen.addCertificates(new JcaCertStore(Collections.singletonList(chain[0])));

            return gen.generate(contentData, false).getEncoded();

        } catch (Exception e) {
            throw new RuntimeException("Erro ao assinar o PDF", e);
        }
    }
}
