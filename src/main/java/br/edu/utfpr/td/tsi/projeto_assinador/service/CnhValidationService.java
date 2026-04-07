package br.edu.utfpr.td.tsi.projeto_assinador.service;

import br.edu.utfpr.td.tsi.projeto_assinador.util.CpfValidator;
import lombok.extern.slf4j.Slf4j;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class CnhValidationService {

    private static final Pattern CPF_PATTERN = Pattern.compile(
            "\\d{3}[.\\s-]?\\d{3}[.\\s-]?\\d{3}[.\\s-]?\\d{2}");

    @Value("${tesseract.datapath:/usr/share/tesseract-ocr/4.00/tessdata}")
    private String tessdataPath;

    public record CnhData(String name, String cpf) {}

    public CnhData extractFromCnhPdf(byte[] pdfBytes) {
        try (PDDocument document = PDDocument.load(pdfBytes)) {

            List<PDSignature> signatures = document.getSignatureDictionaries();
            if (signatures.isEmpty()) {
                throw new IllegalArgumentException(
                        "O PDF da CNH não possui assinatura digital. Exporte a CNH pelo aplicativo CNH do Brasil.");
            }

            String ocrText = performOcr(document);
            if (ocrText == null || ocrText.isBlank()) {
                throw new IllegalArgumentException(
                        "Não foi possível ler o conteúdo do PDF da CNH.");
            }

            String cpf = extractCpf(ocrText);
            if (cpf == null) {
                throw new IllegalArgumentException(
                        "CPF não encontrado no PDF da CNH. Verifique se o arquivo é a CNH exportada pelo aplicativo CNH do Brasil.");
            }

            String name = extractName(ocrText);
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException(
                        "Nome não encontrado no PDF da CNH. Verifique se o arquivo é a CNH exportada pelo aplicativo CNH do Brasil.");
            }

            log.info("Dados extraídos da CNH - Nome: {}, CPF: {}", name, CpfValidator.mask(cpf));
            return new CnhData(name, cpf);

        } catch (IllegalArgumentException e) {
            throw e;
        } catch (IOException e) {
            log.error("Erro ao processar PDF da CNH: {}", e.getMessage());
            throw new IllegalArgumentException("Erro ao processar o PDF da CNH. Verifique se o arquivo é válido.", e);
        }
    }

    private String performOcr(PDDocument document) {
        StringBuilder allText = new StringBuilder();
        List<BufferedImage> images = extractEmbeddedImages(document);

        for (BufferedImage img : images) {
            Tesseract tesseract = new Tesseract();
            tesseract.setDatapath(tessdataPath);
            tesseract.setLanguage("por");
            try {
                allText.append(tesseract.doOCR(img)).append("\n");
            } catch (TesseractException e) {
                log.warn("OCR falhou em imagem: {}", e.getMessage());
            }
        }

        return allText.toString();
    }

    private List<BufferedImage> extractEmbeddedImages(PDDocument document) {
        List<BufferedImage> images = new ArrayList<>();
        for (PDPage page : document.getPages()) {
            PDResources resources = page.getResources();
            if (resources == null) continue;
            for (COSName name : resources.getXObjectNames()) {
                try {
                    PDXObject xObject = resources.getXObject(name);
                    if (xObject instanceof PDImageXObject imageObj) {
                        BufferedImage img = imageObj.getImage();
                        if (img.getWidth() > 200 && img.getHeight() > 200) {
                            images.add(img);
                        }
                    }
                } catch (IOException e) {
                    log.warn("Erro ao extrair imagem '{}': {}", name.getName(), e.getMessage());
                }
            }
        }
        return images;
    }

    private String extractCpf(String text) {
        if (text == null || text.isBlank()) return null;

        Matcher matcher = CPF_PATTERN.matcher(text);
        while (matcher.find()) {
            String raw = CpfValidator.sanitize(matcher.group());
            if (raw.length() == 11 && CpfValidator.isValid(raw)) {
                return raw;
            }
        }

        return null;
    }

    private String extractName(String text) {
        if (text == null || text.isBlank()) return null;

        String[] lines = text.split("\\r?\\n");

        // Strategy 1: Extract from MRZ (Machine Readable Zone)
        // Format: FIRSTNAME<<LASTNAME<<<<<<<<<<<<<<<
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.matches("^[A-Z<]{20,}$") && trimmed.contains("<<") && !trimmed.matches(".*\\d.*")) {
                if (trimmed.matches("^[A-Z]<[A-Z]{3}.*")) continue;

                String withoutPadding = trimmed.replaceAll("<+$", "");
                StringBuilder nameBuilder = new StringBuilder();
                for (String part : withoutPadding.split("<<")) {
                    for (String word : part.split("<")) {
                        if (!word.isEmpty()) {
                            if (nameBuilder.length() > 0) nameBuilder.append(" ");
                            nameBuilder.append(word);
                        }
                    }
                }
                String mrzName = nameBuilder.toString();
                if (mrzName.length() >= 3 && mrzName.contains(" ")) {
                    return normalizeName(mrzName);
                }
            }
        }

        // Strategy 2: Line after "NOME E SOBRENOME" label
        for (int i = 0; i < lines.length - 1; i++) {
            String upper = lines[i].toUpperCase();
            if (upper.contains("NOME") && upper.contains("SOBRENOME")) {
                String nextLine = lines[i + 1].trim();
                String nameCandidate = extractLeadingName(nextLine);
                if (nameCandidate != null) {
                    return normalizeName(nameCandidate);
                }
            }
        }

        return null;
    }

    private String extractLeadingName(String line) {
        StringBuilder name = new StringBuilder();
        for (String token : line.split("\\s+")) {
            if (token.matches("\\d{2}/\\d{2}/\\d{4}") || token.matches(".*\\d.*")) break;
            if (token.matches("^[A-ZÁÉÍÓÚÂÊÎÔÛÃÕÇa-záéíóúâêî��ûãõç]{2,}$")
                    || isPreposition(token.toLowerCase())) {
                if (name.length() > 0) name.append(" ");
                name.append(token);
            } else {
                break;
            }
        }
        String result = name.toString().trim();
        return result.contains(" ") ? result : null;
    }

    private String normalizeName(String name) {
        StringBuilder sb = new StringBuilder();
        for (String part : name.trim().split("\\s+")) {
            if (!part.isEmpty()) {
                if (sb.length() > 0) sb.append(" ");
                if (part.length() <= 3 && isPreposition(part.toLowerCase())) {
                    sb.append(part.toLowerCase());
                } else {
                    sb.append(part.substring(0, 1).toUpperCase())
                      .append(part.substring(1).toLowerCase());
                }
            }
        }
        return sb.toString();
    }

    private boolean isPreposition(String word) {
        return word.equals("de") || word.equals("da") || word.equals("do")
                || word.equals("das") || word.equals("dos") || word.equals("e");
    }
}
