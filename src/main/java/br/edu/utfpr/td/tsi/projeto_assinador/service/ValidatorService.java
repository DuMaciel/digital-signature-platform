package br.edu.utfpr.td.tsi.projeto_assinador.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.SignerInformationStore;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.util.Store;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.ValidationResultDTO;
import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.Security;
import java.security.cert.X509Certificate;
import java.util.Collection;
import java.util.List;

@Service
public class ValidatorService {

    static {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    @Value("${certificate.path}")
    private String certificatePath;

    @Value("${certificate.password}")
    private String certificatePassword;

    public ValidationResultDTO validateDocument(byte[] bytes) {
        boolean signedbyUs = false;
        boolean hasOtherSignatures = false;

        try (PDDocument document = PDDocument.load(bytes)) {
            List<PDSignature> signatureDictionaries = document.getSignatureDictionaries();

            if (signatureDictionaries.isEmpty()) {
                return new ValidationResultDTO(false, false);
            }

            X509Certificate certificate = loadCertificate();

            for (PDSignature signature : signatureDictionaries) {
                
                try (InputStream byteArrayStream = new ByteArrayInputStream(bytes)) {
                    byte[] contents = signature.getContents(byteArrayStream);
                    
                    boolean ourSignature = checkOurSignature(contents, certificate);

                    if (ourSignature) {
                        signedbyUs = true;
                    } else {
                        hasOtherSignatures = true;
                    }
                }
            }

        } catch (Exception e) {
            e.printStackTrace();
            return new ValidationResultDTO(false, false);
        }

        return new ValidationResultDTO(signedbyUs, hasOtherSignatures);
    }

    private X509Certificate loadCertificate() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream certStream = new FileInputStream(certificatePath)) {
            keyStore.load(certStream, certificatePassword.toCharArray());
        }
        
        String alias = keyStore.aliases().nextElement();
        return (X509Certificate) keyStore.getCertificate(alias);
    }

    private boolean checkOurSignature(byte[] cmsData, X509Certificate config) {
        try {
            CMSSignedData signedData = new CMSSignedData(cmsData);
            Store<X509CertificateHolder> certificatesStore = signedData.getCertificates();
            SignerInformationStore signers = signedData.getSignerInfos();
            Collection<SignerInformation> c = signers.getSigners();
            
            for (SignerInformation signer : c) {
                @SuppressWarnings("unchecked")
                Collection<X509CertificateHolder> certCollection = (Collection<X509CertificateHolder>) certificatesStore.getMatches(signer.getSID());
                
                for (X509CertificateHolder certHolder : certCollection) {
                    X509Certificate certSubscriber = new org.bouncycastle.cert.jcajce.JcaX509CertificateConverter()
                            .setProvider("BC")
                            .getCertificate(certHolder);

                    try {
                        certSubscriber.verify(config.getPublicKey());
                        return true; 
                    } catch (Exception e) {
                        System.err.println("Erro: " + e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Erro ao processar bloco CMS: " + e.getMessage());
        }
        return false;
    }
}