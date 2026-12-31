package com.vns.healthcare.service;

import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.ImageRenderInfo;
import com.itextpdf.text.pdf.parser.PdfReaderContentParser;
import com.itextpdf.text.pdf.parser.RenderListener;
import com.itextpdf.text.pdf.parser.TextRenderInfo;
import com.itextpdf.text.pdf.parser.Vector;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SignedServiceAgreementPdfServiceTest {

    @Test
    void sign_placesRepresentativeValuesOnTemplateRows() throws Exception {
        byte[] template = Files.readAllBytes(
                Path.of("src/main/resources/static/images/Agreement.pdf"));
        byte[] signedPdf = new SignedServiceAgreementPdfService().sign(
                template, "Ahmed", "Son", "Pune", null,
                LocalDateTime.of(2026, 12, 31, 14, 30));

        PdfReader reader = new PdfReader(signedPdf);
        try {
            assertEquals(3, reader.getNumberOfPages());
            List<PositionedText> text = new ArrayList<>();
            new PdfReaderContentParser(reader).processContent(3, new RenderListener() {
                @Override
                public void beginTextBlock() {}

                @Override
                public void endTextBlock() {}

                @Override
                public void renderImage(ImageRenderInfo renderInfo) {}

                @Override
                public void renderText(TextRenderInfo renderInfo) {
                    Vector baseline = renderInfo.getBaseline().getStartPoint();
                    text.add(new PositionedText(renderInfo.getText().trim(),
                            baseline.get(Vector.I1), baseline.get(Vector.I2)));
                }
            });

            assertOnRow(text, "Ahmed", 464.154f);
            assertOnRow(text, "31/12/2026 14:30", 443.154f);
            assertOnRow(text, "Pune", 422.154f);
            assertOnRow(text, "Son", 401.154f);
        } finally {
            reader.close();
        }
    }

    private void assertOnRow(List<PositionedText> text, String value, float expectedY) {
        assertTrue(text.stream().anyMatch(item -> value.equals(item.value)
                        && Math.abs(item.y - expectedY) < 0.1f),
                value + " should be placed on template baseline " + expectedY);
    }

    private static class PositionedText {
        private final String value;
        private final float x;
        private final float y;

        private PositionedText(String value, float x, float y) {
            this.value = value;
            this.x = x;
            this.y = y;
        }
    }
}
