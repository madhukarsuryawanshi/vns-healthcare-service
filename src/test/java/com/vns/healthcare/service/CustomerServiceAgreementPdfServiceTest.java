package com.vns.healthcare.service;

import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.ImageRenderInfo;
import com.itextpdf.text.pdf.parser.PdfReaderContentParser;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import com.itextpdf.text.pdf.parser.RenderListener;
import com.itextpdf.text.pdf.parser.TextRenderInfo;
import com.itextpdf.text.pdf.parser.Vector;
import com.itextpdf.text.Rectangle;
import com.vns.healthcare.domain.ServiceType;
import com.vns.healthcare.entity.Customer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomerServiceAgreementPdfServiceTest {

    private final CustomerServiceAgreementPdfService service = new CustomerServiceAgreementPdfService();

    @Test
    void generate_fillsPatientFieldsAndRetainsAgreementTerms() throws Exception {
        Customer customer = new Customer();
        customer.setPatientName("Test agreement");
        customer.setMobileNo("9876543210");
        customer.setEmail("testagreement@gmail.com");
        customer.setAddress("Pune");
        customer.setAge(78);
        customer.setServiceType(ServiceType.HOURS_24);
        customer.setServiceStartDate(LocalDate.of(2026, 12, 1));
        customer.setCharges(new BigDecimal("1500.00"));

        byte[] pdf = service.generate(customer);
        PdfReader reader = new PdfReader(pdf);
        try {
            assertEquals(3, reader.getNumberOfPages());
            String firstPage = PdfTextExtractor.getTextFromPage(reader, 1);
            assertTrue(firstPage.contains("Test agreement"));
            assertTrue(firstPage.contains("9876543210"));
            assertTrue(firstPage.contains("testagreement@gmail.com"));
            assertTrue(firstPage.contains("Pune"));
            assertTrue(firstPage.contains("78"));
            assertTrue(firstPage.contains("24-hour care service"));
            assertTrue(firstPage.contains("01/12/2026"));
            assertTrue(firstPage.contains("INR 1,500 per day"));

            BaseFont matchingFont = BaseFont.createFont(
                    BaseFont.TIMES_ROMAN, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
            FieldTypography fieldTypography = new FieldTypography(matchingFont);
            new PdfReaderContentParser(reader).processContent(1, fieldTypography);
            assertRegularAtTemplateSize(fieldTypography.rendered, "Test agreement");
            assertEquals(0, fieldTypography.rendered.stream()
                    .filter(text -> "Test agreement".equals(text.value)
                            && text.fontName.toLowerCase().contains("bold"))
                    .count());
            assertRegularAtTemplateSize(fieldTypography.rendered, "24-hour care service");
            assertRegularAtTemplateSize(fieldTypography.rendered, "78");
            assertRegularAtTemplateSize(fieldTypography.rendered, "testagreement@gmail.com");
            assertRegularAtTemplateSize(fieldTypography.rendered, "Pune");
            assertRegularAtTemplateSize(fieldTypography.rendered, "01/12/2026");
            assertRegularAtTemplateSize(fieldTypography.rendered, "INR 1,500 per day");

            String secondPage = PdfTextExtractor.getTextFromPage(reader, 2);
            String thirdPage = PdfTextExtractor.getTextFromPage(reader, 3);
            assertTrue(secondPage.length() > 0);
            assertTrue(thirdPage.length() > 0);
        } finally {
            reader.close();
        }
    }

    private void assertRegularAtTemplateSize(List<RenderedText> rendered, String value) {
        assertTrue(rendered.stream().anyMatch(text -> value.equals(text.value)
                && !text.fontName.toLowerCase().contains("bold")
                && text.fontSize >= 9 && text.fontSize <= 11),
                value + " should be regular and match the template body size");
    }

    private static class FieldTypography implements RenderListener {
        private final BaseFont matchingFont;
        private final List<RenderedText> rendered = new ArrayList<>();

        private FieldTypography(BaseFont matchingFont) {
            this.matchingFont = matchingFont;
        }

        @Override
        public void beginTextBlock() {
        }

        @Override
        public void endTextBlock() {
        }

        @Override
        public void renderImage(ImageRenderInfo renderInfo) {
        }

        @Override
        public void renderText(TextRenderInfo renderInfo) {
            String value = renderInfo.getText();
            if (value.trim().isEmpty()) {
                return;
            }
            Vector start = renderInfo.getBaseline().getStartPoint();
            Vector end = renderInfo.getBaseline().getEndPoint();
            float width = end.get(Vector.I1) - start.get(Vector.I1);
            float fontSize = width / matchingFont.getWidthPoint(value, 1);
            rendered.add(new RenderedText(value, renderInfo.getFont().getPostscriptFontName(), fontSize));
        }
    }

    private static class RenderedText {
        private final String value;
        private final String fontName;
        private final float fontSize;

        private RenderedText(String value, String fontName, float fontSize) {
            this.value = value;
            this.fontName = fontName;
            this.fontSize = fontSize;
        }
    }
}
