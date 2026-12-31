package com.vns.healthcare.service;

import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.ColumnText;
import com.itextpdf.text.pdf.PdfContentByte;
import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.PdfStamper;
import com.vns.healthcare.domain.ServiceType;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.exception.BusinessException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Service
public class CustomerServiceAgreementPdfService {

    private static final String TEMPLATE_PATH = "static/images/Agreement.pdf";
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public byte[] generate(Customer customer) {
        try (InputStream template = new ClassPathResource(TEMPLATE_PATH).getInputStream();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(template);
            try {
                PdfStamper stamper = new PdfStamper(reader, output);
                try {
                    fillFirstPage(stamper.getOverContent(1), customer);
                } finally {
                    stamper.close();
                }
                return output.toByteArray();
            } finally {
                reader.close();
            }
        } catch (IOException | DocumentException ex) {
            throw new BusinessException("Could not generate the patient service agreement", ex);
        }
    }

    private void fillFirstPage(PdfContentByte canvas, Customer customer) throws IOException, DocumentException {
        BaseFont font = BaseFont.createFont(BaseFont.TIMES_ROMAN, BaseFont.WINANSI, BaseFont.EMBEDDED);

        // Exact label baselines extracted from Agreement.pdf page 1.
        float leftValueX = 138;
        float leftValueWidth = 154;

        writeFitted(canvas, font, text(customer.getPatientName()), leftValueX, 565.89f, leftValueWidth, 9.5f);
        writeFitted(canvas, font, customer.getAge() == null ? "" : customer.getAge().toString(), leftValueX, 549.89f, leftValueWidth, 9.5f);
        writeFitted(canvas, font, text(customer.getMobileNo()), leftValueX, 533.89f, leftValueWidth, 9.5f);
        writeFitted(canvas, font, text(customer.getEmail()), leftValueX, 517.89f, leftValueWidth, 9.5f);
        writeWrapped(canvas, font, text(customer.getAddress()), leftValueX, 490, 292, 507, 9.5f);

        float rightValueX = 375;
        float rightValueWidth = 210;
        writeFitted(canvas, font, serviceDescription(customer), rightValueX, 563.89f, rightValueWidth, 9.5f);
        writeFitted(canvas, font, "VNS Healthcare, Pune", rightValueX, 547.89f, rightValueWidth, 9.5f);
        writeFitted(canvas, font, date(customer.getServiceStartDate()), rightValueX, 531.89f, rightValueWidth, 9.5f);
        writeFitted(canvas, font, endDate(customer), rightValueX, 515.89f, rightValueWidth, 9.5f);
        writeFitted(canvas, font, paymentMode(customer), rightValueX, 499.89f, rightValueWidth, 9.5f);
        writeFitted(canvas, font, price(customer.getCharges()), rightValueX, 483.89f, rightValueWidth, 9.5f);
    }

    private void writeFitted(PdfContentByte canvas, BaseFont font, String value,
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

    private void writeWrapped(PdfContentByte canvas, BaseFont baseFont, String value,
                              float left, float bottom, float right, float top, float fontSize)
            throws DocumentException {
        if (value.isEmpty()) {
            return;
        }
        float fittedSize = fontSize;
        ColumnText layout = new ColumnText(canvas);
        while (fittedSize > 4.5f) {
            Phrase phrase = new Phrase(value, new Font(baseFont, fittedSize));
            layout.setSimpleColumn(phrase, left, bottom, right, top, fittedSize + 1, Element.ALIGN_LEFT);
            if ((layout.go(true) & ColumnText.NO_MORE_TEXT) != 0) {
                ColumnText output = new ColumnText(canvas);
                output.setSimpleColumn(new Phrase(value, new Font(baseFont, fittedSize)),
                        left, bottom, right, top, fittedSize + 1, Element.ALIGN_LEFT);
                output.go();
                return;
            }
            fittedSize -= 0.5f;
            layout = new ColumnText(canvas);
        }
        ColumnText output = new ColumnText(canvas);
        output.setSimpleColumn(new Phrase(value, new Font(baseFont, fittedSize)),
                left, bottom, right, top, fittedSize + 1, Element.ALIGN_LEFT);
        output.go();
    }

    private String agreementDate(Customer customer) {
        LocalDate agreementDate = customer.getCreatedAt() == null
                ? LocalDate.now()
                : customer.getCreatedAt().toLocalDate();
        return DATE_FORMAT.format(agreementDate);
    }

    private String date(LocalDate value) {
        return value == null ? "" : DATE_FORMAT.format(value);
    }

    private String endDate(Customer customer) {
        String endDate = date(customer.getServiceClosedDate());
        return endDate.isEmpty() ? "To be confirmed" : endDate;
    }

    private String serviceDescription(Customer customer) {
        if (customer.getServiceType() == null) {
            return "";
        }
        return customer.getServiceType() == ServiceType.HOURS_24
                ? "24-hour care service"
                : "12-hour care service";
    }

    private String price(BigDecimal charges) {
        if (charges == null) {
            return "";
        }
        java.text.DecimalFormat formatter = new java.text.DecimalFormat("#,##0");
        formatter.setDecimalFormatSymbols(new java.text.DecimalFormatSymbols(java.util.Locale.ENGLISH));
        return "INR " + formatter.format(charges) + " per day";
    }

    private String serviceProvider(Customer customer) {
        if (customer.getAssignedEmployee() != null && customer.getAssignedEmployee().getFullName() != null) {
            return customer.getAssignedEmployee().getFullName().trim();
        }
        if (customer.getVendor() != null && customer.getVendor().getVendorName() != null) {
            return customer.getVendor().getVendorName().trim();
        }
        return "VNS Healthcare";
    }

    private String paymentMode(Customer customer) {
        if (customer.getAdvancePayment() != null && customer.getAdvancePayment().signum() > 0) {
            return "Advance payment";
        }
        return "To be confirmed";
    }

    private String text(String value) {
        return value == null ? "" : value.trim();
    }
}
