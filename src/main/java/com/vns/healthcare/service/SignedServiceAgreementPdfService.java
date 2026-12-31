package com.vns.healthcare.service;

import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Image;
import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.PdfContentByte;
import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.PdfStamper;
import com.vns.healthcare.exception.BusinessException;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;

@Service
public class SignedServiceAgreementPdfService {

    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public byte[] sign(byte[] agreementPdf, String representativeName,
                       String relationship, String place,
                       String signatureDataUrl, LocalDateTime signedAt) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(agreementPdf);
            PdfStamper stamper = new PdfStamper(reader, output);
            try {
                PdfContentByte canvas = stamper.getOverContent(reader.getNumberOfPages());
                BaseFont font = BaseFont.createFont(BaseFont.TIMES_ROMAN,
                        BaseFont.WINANSI, BaseFont.EMBEDDED);

                String dateTime = DATE_TIME_FORMAT.format(signedAt == null ? LocalDateTime.now() : signedAt);
                write(canvas, font, safe(representativeName), 100, 464.154f, 160, 9.5f);
                write(canvas, font, dateTime, 130, 443.154f, 150, 9.5f);
                write(canvas, font, safe(place), 100, 422.154f, 160, 9.5f);
                write(canvas, font, safe(relationship), 180, 401.154f, 150, 9.5f);

                byte[] signature = decodeSignature(signatureDataUrl);
                if (signature != null && signature.length > 0) {
                    Image image = Image.getInstance(signature);
                    image.scaleToFit(150, 40);
                    image.setAbsolutePosition(95, 482);
                    canvas.addImage(image);
                }
            } finally {
                stamper.close();
                reader.close();
            }
            return output.toByteArray();
        } catch (IOException | DocumentException ex) {
            throw new BusinessException("Could not sign the service agreement", ex);
        }
    }

    private void write(PdfContentByte canvas, BaseFont font, String value,
                       float x, float y, float maxWidth, float fontSize) {
        if (value.isEmpty()) {
            return;
        }
        float fittedSize = fontSize;
        while (fittedSize > 5 && font.getWidthPoint(value, fittedSize) > maxWidth) {
            fittedSize -= 0.5f;
        }
        canvas.beginText();
        canvas.setFontAndSize(font, fittedSize);
        canvas.setTextMatrix(x, y);
        canvas.showText(value);
        canvas.endText();
    }

    private byte[] decodeSignature(String dataUrl) {
        if (dataUrl == null || dataUrl.trim().isEmpty()) {
            return null;
        }
        int comma = dataUrl.indexOf(',');
        String encoded = comma >= 0 ? dataUrl.substring(comma + 1) : dataUrl;
        try {
            return Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException("Invalid signature image", ex);
        }
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
