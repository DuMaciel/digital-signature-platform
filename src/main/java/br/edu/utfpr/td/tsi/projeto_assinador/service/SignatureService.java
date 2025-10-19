package br.edu.utfpr.td.tsi.projeto_assinador.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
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

    public void signPDF(InputStream input, OutputStream output, String userName, String userEmail) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream certStream = new FileInputStream(certificatePath)) {
            ks.load(certStream, certificatePassword.toCharArray());
        }

        String alias = ks.aliases().nextElement();
        PrivateKey privateKey = (PrivateKey) ks.getKey(alias, certificatePassword.toCharArray());
        Certificate[] chain = ks.getCertificateChain(alias);

        PDDocument document = PDDocument.load(input);

        try {
            addVisualSignature(document, userName, userEmail);
        } catch (IOException e) {
            System.err.println("Erro ao adicionar estampa visual: " + e.getMessage());
        }

        PDSignature signature = new PDSignature();
        signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
        signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
        signature.setName(userName);
        signature.setLocation("UTFPR");
        signature.setSignDate(Calendar.getInstance());

        SignatureServiceImpl signatureImpl = new SignatureServiceImpl(privateKey, chain);
        document.addSignature(signature, signatureImpl, new SignatureOptions());

        document.save(output);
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