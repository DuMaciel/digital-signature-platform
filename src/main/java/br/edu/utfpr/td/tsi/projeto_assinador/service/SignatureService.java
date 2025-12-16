package br.edu.utfpr.td.tsi.projeto_assinador.service;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import br.edu.utfpr.td.tsi.projeto_assinador.service.impl.SignatureServiceImpl;
import javax.imageio.ImageIO;
import java.io.*;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.*;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Calendar;
import java.util.Date;

@Service
public class SignatureService {

    @Value("${app.base-url:}")
    private String appBaseURL;

    private record StampRenderResult(PDImageXObject image, float width, float height) {
    }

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

    public static final class SignaturePlacement {
        public static final float DEFAULT_WIDTH = 250f;
        public static final float DEFAULT_HEIGHT = 80f;

        private final int pageIndex;
        private final double x;
        private final double yFromBottom;

        public SignaturePlacement(int pageIndex, double x, double yFromBottom) {
            this.pageIndex = pageIndex;
            this.x = x;
            this.yFromBottom = yFromBottom;
        }

        static SignaturePlacement defaultPlacement() {
            return new SignaturePlacement(-1, 40, 40);
        }

        int getPageIndex() {
            return pageIndex;
        }

        double getX() {
            return x;
        }

        double getYFromBottom() {
            return yFromBottom;
        }
    }

    private final SpringTemplateEngine templateEngine;
    private final ResourceLoader resourceLoader;
    private String cachedLogoDataUri;

    public SignatureService(SpringTemplateEngine templateEngine, ResourceLoader resourceLoader) {
        this.templateEngine = templateEngine;
        this.resourceLoader = resourceLoader;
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
                derivedKeyPair.getPublic());

        PrivateKey caPrivateKey = (PrivateKey) keyStore.getKey(alias, certificatePassword.toCharArray());
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").build(caPrivateKey);

        X509CertificateHolder certHolder = certBuilder.build(signer);
        X509Certificate derivedCert = new JcaX509CertificateConverter().setProvider("BC").getCertificate(certHolder);
        derivedCert.verify(caCert.getPublicKey());

        return new DerivedCredential(derivedCert, derivedKeyPair.getPrivate());
    }

    public void signPDF(byte[] originalPdfBytes, OutputStream output, String userName, String userEmail,
            SignaturePlacement placement) throws Exception {
        SignaturePlacement effectivePlacement = placement != null ? placement : SignaturePlacement.defaultPlacement();
        byte[] stampedPdfBytes;
        try (PDDocument workingDocument = PDDocument.load(originalPdfBytes)) {
            addVisualSignature(workingDocument, userName, userEmail, effectivePlacement);
            try (ByteArrayOutputStream stampedOut = new ByteArrayOutputStream()) {
                workingDocument.save(stampedOut);
                stampedPdfBytes = stampedOut.toByteArray();
            }
        }

        // Salvar o PDF com assinatura visual temporariamente
        Path tempStampedPdf = Files.createTempFile("stamped-pdf-", ".pdf");
        try {
            Files.write(tempStampedPdf, stampedPdfBytes);
            System.out.println("[SignatureService] PDF com assinatura visual salvo temporariamente em: "
                    + tempStampedPdf.toAbsolutePath());

            dumpDocumentSnapshot(stampedPdfBytes, "target/stamp-before-sign.pdf");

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

            ByteArrayOutputStream signedOutputBuffer = new ByteArrayOutputStream();

            // Carregar o PDF temporário para assinatura digital
            try (PDDocument document = PDDocument.load(tempStampedPdf.toFile())) {
                PDSignature signature = new PDSignature();
                signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
                signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
                signature.setName(userName);
                signature.setContactInfo(userEmail);
                signature.setLocation(certificateLocation);
                signature.setSignDate(Calendar.getInstance());

                SignatureServiceImpl signatureImpl = new SignatureServiceImpl(credential.privateKey, newChain);
                try (SignatureOptions signatureOptions = new SignatureOptions()) {
                    document.addSignature(signature, signatureImpl, signatureOptions);
                }

                document.saveIncremental(signedOutputBuffer);
            }

            output.write(signedOutputBuffer.toByteArray());
            output.flush();
        } finally {
            // Remover o arquivo temporário
            try {
                Files.deleteIfExists(tempStampedPdf);
                System.out
                        .println("[SignatureService] Arquivo temporário removido: " + tempStampedPdf.toAbsolutePath());
            } catch (IOException e) {
                System.err.println("Erro ao remover arquivo temporário: " + e.getMessage());
            }
        }
    }

    private void dumpDocumentSnapshot(byte[] documentBytes, String targetPath) {
        try {
            Path targetFile = Paths.get(targetPath);
            Path parent = targetFile.getParent();
            if (parent != null && Files.notExists(parent)) {
                Files.createDirectories(parent);
            }
            Files.write(targetFile, documentBytes);
            System.out.println("[SignatureService] Snapshot salvo em " + targetFile.toAbsolutePath());
        } catch (IOException e) {
            System.err.println("Não foi possível salvar snapshot de depuração: " + e.getMessage());
        }
    }

    private void addVisualSignature(PDDocument document, String signerName, String signerEmail,
            SignaturePlacement placement) throws IOException {
        int numberOfPages = document.getNumberOfPages();
        if (numberOfPages == 0) {
            throw new IOException("Documento PDF sem páginas.");
        }

        int placementPage = placement.getPageIndex();
        int pageIndex = placementPage >= 0 ? Math.min(placementPage, numberOfPages - 1)
                : numberOfPages - 1;
        PDPage targetPage = document.getPage(pageIndex);

        float pageWidth = targetPage.getMediaBox().getWidth();
        float pageHeight = targetPage.getMediaBox().getHeight();

        StampRenderResult stampRenderResult = createStampForm(document, signerName, signerEmail);
        if (stampRenderResult == null) {
            System.err.println("Não foi possível renderizar a estampa HTML; assinatura sem elemento visual.");
            return;
        }

        float rectWidth = Math.min(SignaturePlacement.DEFAULT_WIDTH, pageWidth);
        float rectHeight = Math.min(SignaturePlacement.DEFAULT_HEIGHT, pageHeight);

        float safeX = Math.max(0, Math.min((float) placement.getX(), pageWidth - rectWidth));
        float safeYFromBottom = Math.max(0, Math.min((float) placement.getYFromBottom(), pageHeight - rectHeight));
        float rectX = safeX;
        float rectY = safeYFromBottom;

        try (PDPageContentStream contentStream = new PDPageContentStream(document, targetPage,
                PDPageContentStream.AppendMode.APPEND, true, true)) {

            System.out.printf(
                    "[SignatureService] Desenhando estampa na página %d em (%.2f, %.2f) dimensões %.2f x %.2f%n",
                    pageIndex + 1, rectX, rectY, rectWidth, rectHeight);
            contentStream.drawImage(stampRenderResult.image(), rectX, rectY, rectWidth, rectHeight);

        } catch (Exception e) {
            System.err.println("Erro ao adicionar estampa renderizada: " + e.getMessage());
        }
    }

    private StampRenderResult createStampForm(PDDocument targetDocument, String signerName, String signerEmail)
            throws IOException {
        byte[] stampPdfBytes;
        try {
            stampPdfBytes = renderStampPdf(signerName, signerEmail);
        } catch (IOException e) {
            System.err.println("Falha ao gerar estampa HTML: " + e.getMessage());
            return null;
        }

        try (PDDocument stampDocument = PDDocument.load(stampPdfBytes)) {
            PDFRenderer renderer = new PDFRenderer(stampDocument);
            renderer.setSubsamplingAllowed(false);
            float renderDpi = 180f;
            var bufferedImage = renderer.renderImageWithDPI(0, renderDpi, ImageType.ARGB);

            dumpStampDebugArtifacts(stampPdfBytes, bufferedImage);

            PDImageXObject imageObject = LosslessFactory.createFromImage(targetDocument, bufferedImage);

            return new StampRenderResult(imageObject,
                    SignaturePlacement.DEFAULT_WIDTH,
                    SignaturePlacement.DEFAULT_HEIGHT);
        }
    }

    private void dumpStampDebugArtifacts(byte[] stampPdfBytes, java.awt.image.BufferedImage image) {
        try {
            Path targetDir = Paths.get("target");
            if (Files.notExists(targetDir)) {
                Files.createDirectories(targetDir);
            }
            Files.write(targetDir.resolve("signature-stamp-debug.pdf"), stampPdfBytes);
            ImageIO.write(image, "png", targetDir.resolve("signature-stamp-debug.png").toFile());
            System.out.printf("[SignatureService] Estampa renderizada: %d x %d px%n", image.getWidth(),
                    image.getHeight());
        } catch (IOException e) {
            System.err.println("Não foi possível gravar artefatos de depuração da estampa: " + e.getMessage());
        }
    }

    private byte[] renderStampPdf(String signerName, String signerEmail) throws IOException {
        Context context = new Context();
        context.setVariable("elementId", null);
        context.setVariable("userName", signerName);
        context.setVariable("userEmail", signerEmail);
        String logoDataUri = loadLogoDataUri();
        String logoSrc = logoDataUri != null ? logoDataUri : resolveLogoFileUri();
        context.setVariable("logoSrc", logoSrc);
        context.setVariable("extraClasses", null);
        context.setVariable("stampWidth", SignaturePlacement.DEFAULT_WIDTH);
        context.setVariable("stampHeight", SignaturePlacement.DEFAULT_HEIGHT);
        context.setVariable("validatorURL", appBaseURL + "/validator");

        String html = templateEngine.process("pdf/signature-stamp", context);

        String baseUri = null;
        try {
            Resource staticResource = resourceLoader.getResource("classpath:/static/");
            baseUri = staticResource.getURL().toExternalForm();
        } catch (IOException ignored) {
            // Default to data URI only when base URI cannot be resolved.
        }

        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.withHtmlContent(html, baseUri);
            builder.toStream(output);
            builder.run();
            return output.toByteArray();
        } catch (Exception e) {
            throw new IOException("Erro ao renderizar HTML da estampa", e);
        }
    }

    private String loadLogoDataUri() {
        if (cachedLogoDataUri != null) {
            return cachedLogoDataUri;
        }

        try {
            Resource logoResource = resourceLoader.getResource("classpath:/static/images/utfpr_logo.png");
            if (!logoResource.exists()) {
                logoResource = resourceLoader.getResource("classpath:/resources/static/images/utfpr_logo.png");
            }
            try (InputStream inputStream = logoResource.getInputStream()) {
                byte[] logoBytes = inputStream.readAllBytes();
                cachedLogoDataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(logoBytes);
            }
        } catch (IOException e) {
            System.err.println("Não foi possível carregar o logo para a estampa: " + e.getMessage());
            cachedLogoDataUri = null;
        }

        return cachedLogoDataUri;
    }

    private String resolveLogoFileUri() {
        try {
            Resource logoResource = resourceLoader.getResource("classpath:/static/images/utfpr_logo.png");
            if (!logoResource.exists()) {
                logoResource = resourceLoader.getResource("classpath:/resources/static/images/utfpr_logo.png");
            }
            return logoResource.getURL().toExternalForm();
        } catch (IOException e) {
            System.err.println("Não foi possível localizar o logo como arquivo: " + e.getMessage());
            return "/images/utfpr_logo.png";
        }
    }
}
