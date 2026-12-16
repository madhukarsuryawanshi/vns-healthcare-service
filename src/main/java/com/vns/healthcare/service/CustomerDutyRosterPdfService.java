package com.vns.healthcare.service;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.CustomerDuty;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class CustomerDutyRosterPdfService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

    public byte[] generate(Customer customer, YearMonth month, List<CustomerDuty> duties) {
        Map<LocalDate, CustomerDuty> dutiesByDate = new HashMap<LocalDate, CustomerDuty>();
        for (CustomerDuty duty : duties) {
            dutiesByDate.put(duty.getDutyDate(), duty);
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 36, 36);
        try {
            PdfWriter.getInstance(document, output);
            document.open();

            Font titleFont = new Font(Font.FontFamily.HELVETICA, 18, Font.BOLD, new BaseColor(31, 51, 68));
            Font detailFont = new Font(Font.FontFamily.HELVETICA, 10, Font.NORMAL, new BaseColor(83, 98, 110));
            Font headerFont = new Font(Font.FontFamily.HELVETICA, 10, Font.BOLD, BaseColor.WHITE);
            Paragraph title = new Paragraph("Duty Roster", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(8);
            document.add(title);

            Paragraph patientDetails = new Paragraph(
                    "Patient: " + safe(customer.getPatientName()) + "  |  Patient ID: " + safe(customer.getCustCode())
                            + "\nMonth: " + MONTH_FORMAT.format(month), detailFont);
            patientDetails.setSpacingAfter(14);
            document.add(patientDetails);

            PdfPTable table = new PdfPTable(new float[]{2.2f, 1.6f, 4.2f});
            table.setWidthPercentage(100);
            addHeader(table, "Date", headerFont);
            addHeader(table, "Day", headerFont);
            addHeader(table, "Staff / Hold", headerFont);

            Font bodyFont = new Font(Font.FontFamily.HELVETICA, 10, Font.NORMAL, new BaseColor(45, 55, 65));
            Font holdFont = new Font(Font.FontFamily.HELVETICA, 10, Font.NORMAL, BaseColor.RED);
            for (int day = 1; day <= month.lengthOfMonth(); day++) {
                LocalDate date = month.atDay(day);
                CustomerDuty duty = dutiesByDate.get(date);
                table.addCell(bodyCell(DATE_FORMAT.format(date), bodyFont));
                table.addCell(bodyCell(date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH), bodyFont));
                String assignment = "Unassigned";
                Font assignmentFont = bodyFont;
                if (duty != null && duty.isHold()) {
                    assignment = "Hold";
                    assignmentFont = holdFont;
                } else if (duty != null && duty.getEmployee() != null) {
                    assignment = safe(duty.getEmployee().getFullName());
                }
                table.addCell(bodyCell(assignment, assignmentFont));
            }
            document.add(table);
            document.close();
            return output.toByteArray();
        } catch (DocumentException ex) {
            throw new IllegalStateException("Unable to generate duty roster PDF", ex);
        }
    }

    private void addHeader(PdfPTable table, String label, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(label, font));
        cell.setBackgroundColor(new BaseColor(47, 74, 91));
        cell.setPadding(8);
        cell.setBorderColor(new BaseColor(210, 218, 224));
        table.addCell(cell);
    }

    private PdfPCell bodyCell(String value, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(value, font));
        cell.setPadding(7);
        cell.setBorderColor(new BaseColor(210, 218, 224));
        return cell;
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
