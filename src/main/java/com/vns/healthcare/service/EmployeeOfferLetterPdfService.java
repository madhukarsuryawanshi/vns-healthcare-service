package com.vns.healthcare.service;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Chunk;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Image;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.Rectangle;
import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.PdfContentByte;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPCellEvent;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfPageEventHelper;
import com.itextpdf.text.pdf.PdfWriter;
import com.vns.healthcare.domain.Gender;
import com.vns.healthcare.entity.Employee;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@Service
public class EmployeeOfferLetterPdfService {

    private static final BaseColor VNS_RED = new BaseColor(217, 31, 38);
    private static final BaseColor VNS_TEAL = new BaseColor(25, 82, 77);
    private static final BaseColor INK = new BaseColor(42, 50, 58);
    private static final BaseColor MUTED = new BaseColor(99, 110, 119);
    private static final BaseColor BORDER = new BaseColor(217, 217, 217);
    private static final BaseColor LIGHT = new BaseColor(243, 243, 241);
    private static final String OFFICE_ADDRESS =
            "OFFICE: SR. NO. 56/1, SHEWANTI COLONY, NEAR CHINTAMANI CHOWK, CHINCHWAD, PUNE - 33";
    private static final String SIGNATURE_IMAGE_PATH = "static/images/vns-authorized-signature.png";
    private static final String STAMP_IMAGE_PATH = "static/images/vns_stamp.png";
    private static final String CONTACT_DETAILS =
            "8830378427 / 8625978623  |  info@vnshealthcare.in  |  www.vnshealthcare.in";
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);

    public byte[] generate(Employee employee) {
        validateEmployee(employee);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 30, 50);
        try {
            PdfWriter writer = PdfWriter.getInstance(document, output);
            BaseFont footerFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
            writer.setPageEvent(new FooterEvent(footerFont));
            document.open();

            BaseFont regularBase = BaseFont.createFont(BaseFont.TIMES_ROMAN, BaseFont.WINANSI, false);
            BaseFont boldBase = BaseFont.createFont(BaseFont.TIMES_BOLD, BaseFont.WINANSI, false);
            Font body = new Font(regularBase, 10.5f, Font.NORMAL, INK);
            Font small = new Font(regularBase, 9, Font.NORMAL, MUTED);

            addBrandHeader(document, writer);
            addTitle(document, boldBase);
            addOfferDate(document, regularBase);
            addSalutation(document, employee, boldBase);
            addOpeningParagraph(document, employee, body);
            addEmploymentDetails(document, employee, regularBase, boldBase);
            addResponsibilities(document, employee, body);
            addClosingAndSignatory(document, boldBase, body, small);
            document.close();
            return output.toByteArray();
        } catch (IOException | DocumentException ex) {
            throw new IllegalStateException("Unable to generate employee offer letter PDF", ex);
        } finally {
            if (document.isOpen()) {
                document.close();
            }
        }
    }

    private void addBrandHeader(Document document, PdfWriter writer) throws DocumentException {
        float left = document.left();
        float width = document.right() - left;
        float boxHeight = 72;
        float boxBottom = document.top() - boxHeight;
        PdfContentByte canvas = writer.getDirectContent();

        canvas.saveState();
        canvas.setColorFill(LIGHT);
        canvas.setColorStroke(BORDER);
        canvas.setLineWidth(0.8f);
        canvas.roundRectangle(left, boxBottom, width, boxHeight, 10);
        canvas.fillStroke();
        canvas.restoreState();

        try {
            BaseFont brandFont = BaseFont.createFont(BaseFont.TIMES_BOLD, BaseFont.WINANSI, BaseFont.EMBEDDED);
            BaseFont regularFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);
            float center = left + width / 2;

            canvas.beginText();
            canvas.setFontAndSize(brandFont, 24);
            canvas.setColorFill(VNS_RED);
            canvas.showTextAligned(Element.ALIGN_CENTER, "VNS Healthcare", center, boxBottom + 43, 0);
            canvas.endText();

            float titleWidth = brandFont.getWidthPoint("VNS Healthcare", 24);
            canvas.setColorStroke(VNS_RED);
            canvas.setLineWidth(1.2f);
            canvas.moveTo(center - titleWidth / 2, boxBottom + 38);
            canvas.lineTo(center + titleWidth / 2, boxBottom + 38);
            canvas.stroke();

            canvas.beginText();
            canvas.setFontAndSize(regularFont, 8);
            canvas.setColorFill(new BaseColor(75, 85, 99));
            canvas.showTextAligned(Element.ALIGN_CENTER, "HOME CARE DESK", center, boxBottom + 27, 0);
            canvas.setFontAndSize(regularFont, 6.8f);
            canvas.showTextAligned(Element.ALIGN_CENTER, OFFICE_ADDRESS, center, boxBottom + 11, 0);
            canvas.endText();
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to add VNS Healthcare offer-letter header", ex);
        }

        PdfPTable spacer = new PdfPTable(1);
        spacer.setWidthPercentage(100);
        spacer.setSpacingAfter(10);
        PdfPCell cell = new PdfPCell();
        cell.setBorderWidth(0);
        cell.setFixedHeight(boxHeight);
        spacer.addCell(cell);
        document.add(spacer);
    }

    private void addTitle(Document document, BaseFont boldBase) throws DocumentException {
        PdfPTable titleTable = new PdfPTable(1);
        titleTable.setWidthPercentage(100);
        titleTable.setSpacingBefore(8);
        titleTable.setSpacingAfter(8);
        Paragraph title = new Paragraph("OFFER OF EMPLOYMENT",
                new Font(boldBase, 16, Font.BOLD, VNS_TEAL));
        title.setAlignment(Element.ALIGN_CENTER);
        PdfPCell titleCell = new PdfPCell(title);
        titleCell.setBackgroundColor(LIGHT);
        titleCell.setBorder(Rectangle.NO_BORDER);
        titleCell.setPaddingTop(8);
        titleCell.setPaddingBottom(8);
        titleTable.addCell(titleCell);
        document.add(titleTable);
    }

    private void addOfferDate(Document document, BaseFont regularBase) throws DocumentException {
        Paragraph date = new Paragraph("Offer date: " + DATE_FORMAT.format(LocalDate.now()),
                new Font(regularBase, 9, Font.NORMAL, MUTED));
        date.setAlignment(Element.ALIGN_RIGHT);
        date.setSpacingAfter(9);
        document.add(date);
    }

    private void addSalutation(Document document, Employee employee, BaseFont boldBase) throws DocumentException {
        Paragraph salutation = new Paragraph(salutation(employee),
                new Font(boldBase, 11, Font.BOLD, INK));
        salutation.setSpacingAfter(6);
        document.add(salutation);
    }

    private void addOpeningParagraph(Document document, Employee employee, Font body) throws DocumentException {
        Paragraph opening = new Paragraph(
                "Following our discussions, we are pleased to offer you employment with VNS Healthcare in the position "
                        + "of " + designation(employee) + ". Your joining date and salary are listed below.",
                body);
        opening.setLeading(13);
        opening.setSpacingAfter(9);
        document.add(opening);
    }

    private void addEmploymentDetails(Document document, Employee employee, BaseFont regularBase,
                                      BaseFont boldBase) throws DocumentException {
        Font labelFont = new Font(boldBase, 10, Font.BOLD, VNS_TEAL);
        Font valueFont = new Font(regularBase, 10.5f, Font.NORMAL, INK);
        Font salaryFont = new Font(boldBase, 11, Font.BOLD, VNS_TEAL);
        PdfPTable details = new PdfPTable(new float[]{1.35f, 3.65f});
        details.setWidthPercentage(100);
        details.setSpacingAfter(10);
        details.setKeepTogether(true);
        addDetailRow(details, "Position", designation(employee), labelFont, valueFont, LIGHT);
        addDetailRow(details, "Joining date", formatDate(employee.getJoiningDate()), labelFont, valueFont, BaseColor.WHITE);
        addDetailRow(details, "Salary offered", "INR " + salary(employee.getSalary()), labelFont, salaryFont, LIGHT);
        document.add(details);
    }

    private void addDetailRow(PdfPTable table, String label, String value, Font labelFont,
                              Font valueFont, BaseColor background) {
        PdfPCell labelCell = detailCell(label, labelFont, background);
        PdfPCell valueCell = detailCell(value, valueFont, background);
        table.addCell(labelCell);
        table.addCell(valueCell);
    }

    private PdfPCell detailCell(String text, Font font, BaseColor background) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(background);
        cell.setBorderColor(BORDER);
        cell.setPadding(6);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return cell;
    }

    private void addResponsibilities(Document document, Employee employee, Font body) throws DocumentException {
        addSectionHeading(document, "Your job responsibilities are as follows.", new Font(
                Font.FontFamily.TIMES_ROMAN, 10, Font.BOLD, VNS_TEAL));
        Paragraph introduction = new Paragraph();
        introduction.add(new Chunk("Duties: ", new Font(body.getBaseFont(), body.getSize(), Font.BOLD, INK)));
        introduction.add(new Chunk("The following duties are guidelines for work that may be performed independently "
                + "or as a group while working with the client. Caregiver duties are not limited to those listed.", body));
        introduction.setLeading(11);
        introduction.setSpacingAfter(3);
        document.add(introduction);

        Paragraph assist = new Paragraph("Please assist with the following duties:", body);
        assist.setLeading(13);
        assist.setSpacingBefore(2);
        assist.setSpacingAfter(4);
        document.add(assist);

        List<String> duties = jobResponsibilities();
        PdfPTable dutyTable = new PdfPTable(new float[]{16, 495});
        dutyTable.setWidthPercentage(100);
        dutyTable.setKeepTogether(true);
        Font dutyFont = new Font(body.getBaseFont(), 10.2f, Font.NORMAL, INK);
        for (String duty : duties) {
            PdfPCell bullet = new PdfPCell(new Phrase(" "));
            bullet.setBorder(Rectangle.NO_BORDER);
            bullet.setPadding(0);
            bullet.setCellEvent(new CircleBulletCellEvent(VNS_TEAL));
            dutyTable.addCell(bullet);

            Paragraph dutyText = new Paragraph(duty, dutyFont);
            dutyText.setLeading(13);
            PdfPCell item = new PdfPCell(dutyText);
            item.setBorder(Rectangle.NO_BORDER);
            item.setPadding(2.5f);
            item.setPaddingLeft(0);
            item.setPaddingRight(0);
            item.setVerticalAlignment(Element.ALIGN_TOP);
            dutyTable.addCell(item);
        }
        document.add(dutyTable);
    }

    private void addClosingAndSignatory(Document document, BaseFont boldBase, Font body, Font small)
            throws DocumentException, IOException {
        PdfPTable closingBlock = new PdfPTable(1);
        closingBlock.setWidthPercentage(100);
        closingBlock.setKeepTogether(true);

        PdfPCell closingCell = new PdfPCell();
        closingCell.setBorder(Rectangle.NO_BORDER);
        closingCell.setPadding(0);
        Paragraph regards = new Paragraph("Yours sincerely,", body);
        regards.setSpacingAfter(12);
        closingCell.addElement(regards);

        PdfPTable signatureBlock = new PdfPTable(new float[]{2.1f, 1f});
        signatureBlock.setTotalWidth(160);
        signatureBlock.setLockedWidth(true);
        signatureBlock.setHorizontalAlignment(Element.ALIGN_LEFT);
        signatureBlock.setKeepTogether(true);

        PdfPCell company = new PdfPCell(new Phrase("For VNS Healthcare",
                new Font(boldBase, 9.5f, Font.BOLD, VNS_TEAL)));
        company.setBorder(Rectangle.NO_BORDER);
        company.setPadding(0);
        company.setColspan(2);
        signatureBlock.addCell(company);

        Image signature;
        try (var signatureStream = new ClassPathResource(SIGNATURE_IMAGE_PATH).getInputStream()) {
            signature = Image.getInstance(signatureStream.readAllBytes());
        }
        signature.scaleToFit(95, 45);
        PdfPCell signatureCell = new PdfPCell(signature, false);
        signatureCell.setBorder(Rectangle.NO_BORDER);
        signatureCell.setHorizontalAlignment(Element.ALIGN_LEFT);
        signatureCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        signatureCell.setPadding(0);
        signatureCell.setPaddingTop(3);
        signatureBlock.addCell(signatureCell);

        Image stamp;
        try (var stampStream = new ClassPathResource(STAMP_IMAGE_PATH).getInputStream()) {
            stamp = Image.getInstance(stampStream.readAllBytes());
        }
        stamp.scaleToFit(48, 48);
        PdfPCell stampCell = new PdfPCell(stamp, false);
        stampCell.setBorder(Rectangle.NO_BORDER);
        stampCell.setHorizontalAlignment(Element.ALIGN_LEFT);
        stampCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        stampCell.setPadding(0);
        stampCell.setPaddingTop(3);
        signatureBlock.addCell(stampCell);

        PdfPCell title = new PdfPCell(new Phrase("Authorized Signatory",
                new Font(boldBase, 9.5f, Font.BOLD, INK)));
        title.setBorder(Rectangle.NO_BORDER);
        title.setPadding(0);
        title.setPaddingTop(2);
        title.setPaddingBottom(small.getSize() / 2);
        signatureBlock.addCell(title);
        PdfPCell stampCaption = new PdfPCell();
        stampCaption.setBorder(Rectangle.NO_BORDER);
        stampCaption.setPadding(0);
        signatureBlock.addCell(stampCaption);

        closingCell.addElement(signatureBlock);
        closingBlock.addCell(closingCell);
        document.add(closingBlock);
    }

    private void addSectionHeading(Document document, String text, Font font) throws DocumentException {
        Paragraph heading = new Paragraph(text, font);
        heading.setSpacingBefore(7);
        heading.setSpacingAfter(4);
        document.add(heading);
    }

    private List<String> jobResponsibilities() {
        return List.of(
                "Assist patients by providing personal services, including personal hygiene and grooming.",
                "Monitor patients' vital signs (temperature, pulse, blood pressure and respiration).",
                "Record patient information in care records and notify the nursing supervisor of changing or unusual conditions.",
                "Help patients care for themselves by teaching them to use a cane or walker, special eating utensils, and personal-hygiene techniques and equipment.",
                "Monitor patients' physical and mental condition, intake and output, and exercise.",
                "Assist patients with oral medication as prescribed by the doctor.",
                "Mobilize patients whenever necessary and change their position as required.",
                "Support patients by providing and serving meals and snacks.",
                "Help family members care for patients by teaching appropriate ways to lift, turn and reposition them, and advising on nutrition and cleanliness.",
                "Maintain a safe, secure and healthy patient environment by following aseptic standards and procedures, maintaining security precautions, and following prescribed dietary requirements and nutrition standards.",
                "Update job knowledge by participating in educational opportunities.",
                "Protect the home-care company by adhering to professional standards, home-care policies and procedures, and applicable federal, state and local requirements."
        );
    }

    private void validateEmployee(Employee employee) {
        if (employee == null) {
            throw new IllegalArgumentException("Employee is required to generate an offer letter");
        }
        if (employee.getFullName() == null || employee.getFullName().isBlank() || employee.getGender() == null) {
            throw new IllegalArgumentException("Employee name and gender are required for an offer letter");
        }
    }

    private String salutation(Employee employee) {
        String title = employee.getGender() == Gender.MALE ? "Mr." : "Ms.";
        return "Dear " + title + " " + employee.getFullName().trim() + ",";
    }

    private String designation(Employee employee) {
        if (employee.getDesignation() == null) {
            return "To be confirmed";
        }
        String[] words = employee.getDesignation().name().toLowerCase(Locale.ENGLISH).split("_");
        StringBuilder result = new StringBuilder();
        for (String word : words) {
            if (result.length() > 0) {
                result.append(' ');
            }
            result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return result.toString();
    }

    private String formatDate(LocalDate date) {
        return date == null ? "To be confirmed" : DATE_FORMAT.format(date);
    }

    private String salary(BigDecimal amount) {
        if (amount == null) {
            return "To be confirmed";
        }
        NumberFormat formatter = NumberFormat.getNumberInstance(new Locale("en", "IN"));
        formatter.setMaximumFractionDigits(2);
        formatter.setMinimumFractionDigits(0);
        return formatter.format(amount);
    }

    private static class FooterEvent extends PdfPageEventHelper {
        private final BaseFont font;

        private FooterEvent(BaseFont font) {
            this.font = font;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte canvas = writer.getDirectContent();
            float lineY = document.bottom() - 13;
            float textY = document.bottom() - 29;
            canvas.saveState();
            canvas.setColorStroke(BORDER);
            canvas.setLineWidth(0.6f);
            canvas.moveTo(document.left(), lineY);
            canvas.lineTo(document.right(), lineY);
            canvas.stroke();
            canvas.beginText();
            canvas.setFontAndSize(font, 7.5f);
            canvas.setColorFill(MUTED);
            canvas.showTextAligned(Element.ALIGN_LEFT, CONTACT_DETAILS, document.left(), textY, 0);
            canvas.showTextAligned(Element.ALIGN_RIGHT, "Page " + writer.getPageNumber(),
                    document.right(), textY, 0);
            canvas.endText();
            canvas.restoreState();
        }
    }

    private static class CircleBulletCellEvent implements PdfPCellEvent {
        private final BaseColor color;

        private CircleBulletCellEvent(BaseColor color) {
            this.color = color;
        }

        @Override
        public void cellLayout(PdfPCell cell, Rectangle position, PdfContentByte[] canvases) {
            PdfContentByte canvas = canvases[PdfPTable.BACKGROUNDCANVAS];
            canvas.saveState();
            canvas.setColorFill(color);
            canvas.circle(position.getLeft() + 5, position.getTop() - 6, 1.6f);
            canvas.fill();
            canvas.restoreState();
        }
    }
}
