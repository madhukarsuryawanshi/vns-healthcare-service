package com.vns.healthcare.service;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Chunk;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.PdfContentByte;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
import com.vns.healthcare.domain.SalaryPayStatus;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.entity.SalaryPayment;
import com.vns.healthcare.entity.Attendance;
import com.vns.healthcare.repository.AttendanceRepository;
import com.vns.healthcare.domain.AttendanceStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@Service
public class SalarySlipPdfService {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final BaseColor VNS_RED = new BaseColor(217, 31, 38);
    private static final BaseColor VNS_GREEN = new BaseColor(27, 92, 84);
    private static final BaseColor LIGHT_GRAY = new BaseColor(243, 243, 241);
    private static final BaseColor BORDER = new BaseColor(217, 217, 217);
    private AttendanceRepository attendanceRepository;

    public SalarySlipPdfService() {
    }

    @Autowired
    public SalarySlipPdfService(AttendanceRepository attendanceRepository) {
        this.attendanceRepository = attendanceRepository;
    }

    private static final String OFFICE_ADDRESS =
            "OFFICE: SR. NO. 56/1, SHEWANTI COLONY, NEAR CHINTAMANI CHOWK, CHINCHWAD, PUNE - 33";

    public byte[] generate(Employee employee, YearMonth month, SalaryPayStatus status, SalaryPayment payment) {
        BigDecimal baseSalary = employee.getSalary() != null
                ? employee.getSalary()
                : payment != null && payment.getAmount() != null
                    ? payment.getAmount()
                    : BigDecimal.ZERO;
        AttendanceSummary attendance = calculateAttendance(employee, month);
        BigDecimal salaryEarned = prorateSalary(baseSalary, attendance);
        BigDecimal advance = payment == null || payment.getAdvancePayment() == null
                ? BigDecimal.ZERO
                : payment.getAdvancePayment();
        BigDecimal lopAmount = calculateLopAmount(baseSalary, attendance, month);
        BigDecimal totalDeductions = advance.add(lopAmount).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal netSalary = salaryEarned.subtract(advance);

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 42, 42, 42, 42);
        try {
            PdfWriter writer = PdfWriter.getInstance(document, output);
            document.open();

            addScreenshotHeader(document, writer, month);
            addEmployeeSummary(document, employee, month, payment, attendance);
            addIncomeDetails(document, baseSalary, advance, lopAmount, totalDeductions);
            addNetPayable(document, netSalary);

            PdfPTable footerLine = new PdfPTable(1);
            footerLine.setWidthPercentage(100);
            footerLine.setSpacingBefore(28);
            PdfPCell line = new PdfPCell();
            line.setBorderWidthTop(0.8f);
            line.setBorderWidthBottom(0);
            line.setBorderWidthLeft(0);
            line.setBorderWidthRight(0);
            line.setBorderColor(BORDER);
            line.setFixedHeight(1);
            footerLine.addCell(line);
            document.add(footerLine);

            Paragraph footer = new Paragraph("-- This is a system-generated document. --",
                    new Font(Font.FontFamily.HELVETICA, 10, Font.NORMAL, new BaseColor(103, 113, 125)));
            footer.setAlignment(Element.ALIGN_CENTER);
            footer.setSpacingBefore(12);
            document.add(footer);
            document.close();
            return output.toByteArray();
        } catch (DocumentException ex) {
            throw new IllegalStateException("Unable to generate salary slip PDF", ex);
        }
    }

    private void addScreenshotHeader(Document document, PdfWriter writer, YearMonth month) throws DocumentException {
        float left = document.left();
        float width = document.right() - document.left();
        float top = document.top();
        float boxHeight = 68;
        float boxBottom = top - boxHeight;

        PdfContentByte canvas = writer.getDirectContent();
        canvas.saveState();
        canvas.setColorFill(LIGHT_GRAY);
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
            canvas.showTextAligned(PdfContentByte.ALIGN_CENTER, "VNS Healthcare", center, boxBottom + 43, 0);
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
            canvas.showTextAligned(PdfContentByte.ALIGN_CENTER, "HOME CARE DESK", center, boxBottom + 27, 0);
            canvas.setFontAndSize(regularFont, 6.8f);
            canvas.showTextAligned(PdfContentByte.ALIGN_CENTER,
                    "OFFICE: SR. NO. 56/1, SHEWANTI COLONY, NEAR CHINTAMANI CHOWK, CHINCHWAD, PUNE - 33",
                    center, boxBottom + 11, 0);
            canvas.endText();
        } catch (com.itextpdf.text.DocumentException ex) {
            throw ex;
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("Unable to add salary slip header", ex);
        }

        PdfPTable headerSpacer = new PdfPTable(1);
        headerSpacer.setWidthPercentage(100);
        headerSpacer.setSpacingAfter(8);
        PdfPCell spacer = new PdfPCell();
        spacer.setBorderWidth(0);
        spacer.setFixedHeight(boxHeight);
        headerSpacer.addCell(spacer);
        document.add(headerSpacer);

        String monthName = month.getMonth().getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH);
        Paragraph period = new Paragraph("Payslip for the Month of " + monthName + "-" + month.getYear(),
                new Font(Font.FontFamily.HELVETICA, 12, Font.BOLD, BaseColor.BLACK));
        period.setAlignment(Element.ALIGN_CENTER);
        period.setSpacingBefore(14);
        period.setSpacingAfter(10);
        document.add(period);

        PdfPTable periodLine = new PdfPTable(1);
        periodLine.setWidthPercentage(100);
        PdfPCell periodBorder = new PdfPCell();
        periodBorder.setBorderWidthTop(1f);
        periodBorder.setBorderWidthBottom(0);
        periodBorder.setBorderWidthLeft(0);
        periodBorder.setBorderWidthRight(0);
        periodBorder.setBorderColor(BORDER);
        periodBorder.setFixedHeight(1);
        periodLine.addCell(periodBorder);
        document.add(periodLine);
    }

    private void addEmployeeSummary(Document document, Employee employee, YearMonth month, SalaryPayment payment,
                                    AttendanceSummary attendance)
            throws DocumentException {
        PdfPTable summary = new PdfPTable(new float[]{3.2f, 2.8f});
        summary.setWidthPercentage(100);
        summary.setSpacingBefore(18);
        summary.setSpacingAfter(20);

        Font labelFont = new Font(Font.FontFamily.HELVETICA, 9, Font.NORMAL, new BaseColor(103, 113, 125));

        PdfPCell left = new PdfPCell();
        left.setBorderWidth(0);
        left.setPadding(0);
        addSummaryRow(left, "Employee Name", safe(employee.getFullName()));
        addSummaryRow(left, "Employee ID", safe(employee.getEmpCode()));
        addSummaryRow(left, "Pay Period", MONTH_FORMAT.format(month));
        addSummaryRow(left, "Pay Date", payment != null && payment.getPaidOn() != null
                ? DATE_FORMAT.format(payment.getPaidOn()) : "-");

        PdfPCell right = new PdfPCell();
        right.setBorderWidth(0);
        right.setPadding(0);

        BigDecimal baseSalary = employee.getSalary() != null
                ? employee.getSalary()
                : payment != null && payment.getAmount() != null
                    ? payment.getAmount()
                    : BigDecimal.ZERO;
        BigDecimal advance = payment == null || payment.getAdvancePayment() == null
                ? BigDecimal.ZERO : payment.getAdvancePayment();
        BigDecimal net = prorateSalary(baseSalary, attendance).subtract(advance);

        Font netFont = new Font(Font.FontFamily.HELVETICA, 12, Font.BOLD, VNS_GREEN);
        Font rightLabelFont = new Font(Font.FontFamily.HELVETICA, 9, Font.NORMAL, new BaseColor(103, 113, 125));
        Font rightValueFont = new Font(Font.FontFamily.HELVETICA, 9, Font.NORMAL, BaseColor.BLACK);

        PdfPTable rightTable = new PdfPTable(new float[]{1.15f, 1.65f});
        rightTable.setWidthPercentage(100);

        PdfPCell netCell = new PdfPCell(new Phrase(amount(net), netFont));
        netCell.setBorderWidth(0);
        netCell.setPadding(0);
        netCell.setPaddingBottom(7);
        netCell.setHorizontalAlignment(Element.ALIGN_LEFT);
        rightTable.addCell(netCell);

        PdfPCell netLabelCell = new PdfPCell(new Phrase("", rightLabelFont));
        netLabelCell.setBorderWidth(0);
        netLabelCell.setPadding(0);
        rightTable.addCell(netLabelCell);

        addRightSummaryRow(rightTable, "Total Net Pay", "", rightLabelFont, rightValueFont);
        addRightSummaryRow(rightTable, "Paid Days", formatDecimal(attendance.paidDays), rightLabelFont, rightValueFont);
        addRightSummaryRow(rightTable, "LOP Days", formatDecimal(attendance.lopDays), rightLabelFont, rightValueFont);

        right.addElement(rightTable);
        summary.addCell(left);
        summary.addCell(right);
        document.add(summary);

        PdfPTable separator = new PdfPTable(1);
        separator.setWidthPercentage(100);
        PdfPCell sep = new PdfPCell();
        sep.setBorderWidthTop(1f);
        sep.setBorderWidthBottom(0);
        sep.setBorderWidthLeft(0);
        sep.setBorderWidthRight(0);
        sep.setBorderColor(BORDER);
        sep.setFixedHeight(1);
        separator.addCell(sep);
        document.add(separator);
    }

    private AttendanceSummary calculateAttendance(Employee employee, YearMonth month) {
        LocalDate monthStart = month.atDay(1);
        LocalDate monthEnd = month.atEndOfMonth();
        LocalDate eligibleStart = monthStart;
        if (employee.getJoiningDate() != null && employee.getJoiningDate().isAfter(monthStart)
                && !employee.getJoiningDate().isAfter(monthEnd)) {
            eligibleStart = employee.getJoiningDate();
        }

        if (attendanceRepository == null || employee.getId() == null) {
            int monthDays = month.lengthOfMonth();
            return new AttendanceSummary(new BigDecimal(monthDays), BigDecimal.ZERO, monthDays);
        }

        BigDecimal paidDays = BigDecimal.ZERO;
        BigDecimal lopDays = BigDecimal.ZERO;
        List<Attendance> records = attendanceRepository.findByEmployeeAndDateRange(
                employee.getId(), monthStart, monthEnd);
        for (Attendance attendance : records) {
            if (attendance.getAttendanceDate() == null || attendance.getAttendanceDate().isBefore(eligibleStart)
                    || attendance.getAttendanceDate().isAfter(monthEnd) || attendance.getStatus() == null) {
                continue;
            }
            if (attendance.getStatus() == AttendanceStatus.PRESENT) {
                paidDays = paidDays.add(BigDecimal.ONE);
            } else if (attendance.getStatus() == AttendanceStatus.HALF_DAY) {
                paidDays = paidDays.add(new BigDecimal("0.5"));
            } else if (attendance.getStatus() == AttendanceStatus.ABSENT) {
                lopDays = lopDays.add(BigDecimal.ONE);
            }
        }

        int monthDays = month.lengthOfMonth();
        return new AttendanceSummary(paidDays, lopDays, monthDays);
    }

    private BigDecimal prorateSalary(BigDecimal baseSalary, AttendanceSummary attendance) {
        if (baseSalary == null || baseSalary.signum() == 0 || attendance == null
                || attendance.eligibleDays <= 0) {
            return BigDecimal.ZERO;
        }
        if (attendanceRepository == null) {
            return baseSalary.setScale(2, java.math.RoundingMode.HALF_UP);
        }
        return baseSalary.multiply(attendance.paidDays)
                .divide(new BigDecimal(attendance.eligibleDays), 2, java.math.RoundingMode.HALF_UP);
    }

    private BigDecimal calculateLopAmount(BigDecimal baseSalary, AttendanceSummary attendance, YearMonth month) {
        if (baseSalary == null || baseSalary.signum() == 0 || attendance == null
                || attendance.lopDays.signum() == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return baseSalary.divide(new BigDecimal(month.lengthOfMonth()), 2, java.math.RoundingMode.HALF_UP)
                .multiply(attendance.lopDays)
                .setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private String formatDecimal(BigDecimal value) {
        BigDecimal normalized = value.setScale(1, java.math.RoundingMode.HALF_UP).stripTrailingZeros();
        return normalized.toPlainString();
    }

    private static class AttendanceSummary {
        private final BigDecimal paidDays;
        private final BigDecimal lopDays;
        private final int eligibleDays;

        private AttendanceSummary(BigDecimal paidDays, BigDecimal lopDays, int eligibleDays) {
            this.paidDays = paidDays;
            this.lopDays = lopDays;
            this.eligibleDays = eligibleDays;
        }
    }

    private void addRightSummaryRow(PdfPTable table, String label, String value,
                                    Font labelFont, Font valueFont) {
        PdfPCell labelCell = new PdfPCell(new Phrase(label, labelFont));
        labelCell.setBorderWidth(0);
        labelCell.setPadding(0);
        labelCell.setPaddingBottom(7);
        table.addCell(labelCell);

        PdfPCell valueCell = new PdfPCell(new Phrase(value.isEmpty() ? "" : ": " + value, valueFont));
        valueCell.setBorderWidth(0);
        valueCell.setPadding(0);
        valueCell.setPaddingBottom(7);
        table.addCell(valueCell);
    }

    private void addSummaryRow(PdfPCell cell, String label, String value) {
        Font labelFont = new Font(Font.FontFamily.HELVETICA, 10, Font.NORMAL, new BaseColor(103, 113, 125));
        Font valueFont = new Font(Font.FontFamily.HELVETICA, 10, Font.NORMAL, BaseColor.BLACK);
        PdfPTable row = new PdfPTable(new float[]{1.18f, 0.08f, 2.65f});
        row.setWidthPercentage(100);
        row.setSpacingAfter(7);

        PdfPCell labelCell = new PdfPCell(new Phrase(label, labelFont));
        labelCell.setBorderWidth(0);
        labelCell.setPadding(0);
        row.addCell(labelCell);

        PdfPCell colonCell = new PdfPCell(new Phrase(":", valueFont));
        colonCell.setBorderWidth(0);
        colonCell.setPadding(0);
        colonCell.setHorizontalAlignment(Element.ALIGN_LEFT);
        row.addCell(colonCell);

        PdfPCell valueCell = new PdfPCell(new Phrase(value, valueFont));
        valueCell.setBorderWidth(0);
        valueCell.setPadding(0);
        valueCell.setPaddingLeft(2);
        row.addCell(valueCell);

        cell.addElement(row);
    }

    private void addIncomeDetails(Document document, BigDecimal salary, BigDecimal advance,
                                  BigDecimal lopAmount, BigDecimal totalDeductions)
            throws DocumentException {
        Paragraph heading = new Paragraph("Income Details",
                new Font(Font.FontFamily.HELVETICA, 12, Font.BOLD, BaseColor.BLACK));
        heading.setSpacingBefore(14);
        heading.setSpacingAfter(8);
        document.add(heading);

        PdfPTable wrapper = new PdfPTable(new float[]{1f, 1f});
        wrapper.setWidthPercentage(100);
        wrapper.setSpacingBefore(0);
        wrapper.setSpacingAfter(18);

        PdfPTable earnings = new PdfPTable(new float[]{2.8f, 1.6f});
        earnings.setWidthPercentage(100);
        addHeader(earnings, "Earnings");
        addAmountHeader(earnings, "Amount");
        addAmountRow(earnings, "Basic Salary", salary, false);
        addAmountRow(earnings, "Dearness Allowance", BigDecimal.ZERO, false);
        addAmountRow(earnings, "House Rent Allowance", BigDecimal.ZERO, false);
        addAmountRow(earnings, "Leave Travel Allowance", BigDecimal.ZERO, false);
        addAmountRow(earnings, "Gross Earnings", salary, true);

        PdfPTable deductions = new PdfPTable(new float[]{2.8f, 1.6f});
        deductions.setWidthPercentage(100);
        addHeader(deductions, "Deductions");
        addAmountHeader(deductions, "Amount");
        addAmountRow(deductions, "Employee Provident Fund", BigDecimal.ZERO, false);
        addAmountRow(deductions, "Professional Tax", BigDecimal.ZERO, false);
        addAmountRow(deductions, "Advance Payment", advance, false);
        addAmountRow(deductions, "LOP Days", lopAmount, false);
        addAmountRow(deductions, "Total Deductions", totalDeductions, true);

        PdfPCell earningsCell = new PdfPCell(earnings);
        earningsCell.setBorderColor(BORDER);
        earningsCell.setBorderWidthTop(0.5f);
        earningsCell.setBorderWidthBottom(0.5f);
        earningsCell.setBorderWidthLeft(0.5f);
        earningsCell.setBorderWidthRight(0.5f);
        earningsCell.setPadding(0);
        earningsCell.setPaddingRight(7);
        PdfPCell deductionsCell = new PdfPCell(deductions);
        deductionsCell.setBorderColor(BORDER);
        deductionsCell.setBorderWidthTop(0.5f);
        deductionsCell.setBorderWidthBottom(0.5f);
        deductionsCell.setBorderWidthLeft(0.5f);
        deductionsCell.setBorderWidthRight(0.5f);
        deductionsCell.setPadding(0);
        deductionsCell.setPaddingLeft(7);
        wrapper.addCell(earningsCell);
        wrapper.addCell(deductionsCell);
        document.add(wrapper);
    }

    private void addNetPayable(Document document, BigDecimal netSalary) throws DocumentException {
        Paragraph title = new Paragraph("Total Net Payable",
                new Font(Font.FontFamily.HELVETICA, 12, Font.BOLD, BaseColor.BLACK));
        title.setAlignment(Element.ALIGN_CENTER);
        title.setSpacingAfter(5);
        document.add(title);

        Paragraph formula = new Paragraph("Gross Earnings - Total Deductions",
                new Font(Font.FontFamily.HELVETICA, 10, Font.NORMAL, new BaseColor(103, 113, 125)));
        formula.setAlignment(Element.ALIGN_CENTER);
        formula.setSpacingAfter(4);
        document.add(formula);

        Paragraph net = new Paragraph(amount(netSalary),
                new Font(Font.FontFamily.HELVETICA, 16, Font.BOLD, VNS_GREEN));
        net.setAlignment(Element.ALIGN_CENTER);
        net.setSpacingAfter(5);
        document.add(net);

        Paragraph words = new Paragraph("Amount In Words: " + amountInWords(netSalary),
                new Font(Font.FontFamily.HELVETICA, 10, Font.ITALIC, new BaseColor(103, 113, 125)));
        words.setAlignment(Element.ALIGN_CENTER);
        document.add(words);
    }

    private String amountInWords(BigDecimal value) {
        if (value == null) {
            return "Zero Only";
        }

        BigDecimal normalized = value.setScale(2, java.math.RoundingMode.HALF_UP);
        boolean negative = normalized.signum() < 0;
        BigDecimal magnitude = normalized.abs();
        BigDecimal wholeValue = magnitude.setScale(0, java.math.RoundingMode.DOWN);
        if (wholeValue.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) > 0) {
            throw new IllegalArgumentException("Amount exceeds the supported range for words");
        }
        long whole = wholeValue.longValueExact();
        int paise = magnitude.subtract(wholeValue).movePointRight(2).intValueExact();

        if (whole == 0 && paise == 0) {
            return "Zero Only";
        }

        String words = whole == 0 ? "" : indianNumberInWords(whole);
        if (paise > 0) {
            words += (words.isEmpty() ? "" : " and ") + underOneHundredInWords(paise) + " Paise";
        }
        return (negative ? "Minus " : "") + words + " Only";
    }

    private String indianNumberInWords(long number) {
        if (number < 0) {
            throw new IllegalArgumentException("Number must not be negative");
        }
        if (number == 0) {
            return "Zero";
        }

        String[] scales = {"", " Thousand", " Lakh", " Crore", " Arab", " Kharab"};
        long[] divisors = {1L, 1000L, 100000L, 10000000L, 1000000000L, 100000000000L};
        StringBuilder words = new StringBuilder();

        for (int i = scales.length - 1; i >= 1; i--) {
            long scaleValue = number / divisors[i];
            if (scaleValue > 0) {
                appendWordsPart(words, underOneThousandInWords((int) scaleValue) + scales[i]);
                number %= divisors[i];
            }
        }

        appendWordsPart(words, underOneThousandInWords((int) number));
        return words.toString().trim();
    }

    private void appendWordsPart(StringBuilder words, String part) {
        if (part == null || part.isBlank()) {
            return;
        }
        if (words.length() > 0) {
            words.append(' ');
        }
        words.append(part.trim());
    }

    private String underOneThousandInWords(int number) {
        if (number < 0 || number > 999) {
            throw new IllegalArgumentException("Number must be between 0 and 999");
        }
        if (number == 0) {
            return "";
        }
        if (number < 100) {
            return underOneHundredInWords(number);
        }

        int remainder = number % 100;
        String words = underOneHundredInWords(number / 100) + " Hundred";
        if (remainder > 0) {
            words += " and " + underOneHundredInWords(remainder);
        }
        return words;
    }

    private String underOneHundredInWords(int number) {
        if (number < 0 || number > 99) {
            throw new IllegalArgumentException("Number must be between 0 and 99");
        }
        String[] belowTwenty = {
                "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
                "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen",
                "Eighteen", "Nineteen"
        };
        String[] tens = {"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"};

        if (number < 20) {
            return belowTwenty[number];
        }
        int tensIndex = number / 10;
        int remainder = number % 10;
        return tens[tensIndex] + (remainder == 0 ? "" : " " + belowTwenty[remainder]);
    }

    private void addBrandHeader(Document document) throws DocumentException {
        PdfPTable brand = new PdfPTable(1);
        brand.setWidthPercentage(100);

        Font brandFont = new Font(Font.FontFamily.TIMES_ROMAN, 25, Font.BOLD, VNS_RED);
        Font deskFont = new Font(Font.FontFamily.HELVETICA, 9, Font.NORMAL, new BaseColor(31, 51, 68));
        Font addressFont = new Font(Font.FontFamily.HELVETICA, 8, Font.NORMAL, new BaseColor(31, 51, 68));
        Chunk brandName = new Chunk("VNS Healthcare", brandFont);
        brandName.setUnderline(1.2f, -2f);

        Paragraph brandTitle = new Paragraph(brandName);
        brandTitle.setAlignment(Element.ALIGN_CENTER);
        brandTitle.setSpacingAfter(2);
        Paragraph desk = new Paragraph("HOME CARE DESK", deskFont);
        desk.setAlignment(Element.ALIGN_CENTER);
        desk.setSpacingAfter(3);
        Paragraph office = new Paragraph(OFFICE_ADDRESS, addressFont);
        office.setAlignment(Element.ALIGN_CENTER);

        PdfPCell brandCell = new PdfPCell();
        brandCell.addElement(brandTitle);
        brandCell.addElement(desk);
        brandCell.addElement(office);
        brandCell.setPadding(12);
        brandCell.setBackgroundColor(LIGHT_GRAY);
        brandCell.setBorderColor(BORDER);
        brandCell.setBorderWidth(0.8f);
        brand.addCell(brandCell);
        document.add(brand);
    }

    private void addDetail(PdfPTable table, String label, String value, Font labelFont) {
        PdfPCell labelCell = new PdfPCell(new Phrase(label, labelFont));
        labelCell.setPadding(7);
        labelCell.setBackgroundColor(new BaseColor(241, 245, 249));
        labelCell.setBorderColor(new BaseColor(210, 218, 224));
        table.addCell(labelCell);
        PdfPCell valueCell = new PdfPCell(new Phrase(value,
                new Font(Font.FontFamily.HELVETICA, 10, Font.NORMAL, new BaseColor(45, 55, 65))));
        valueCell.setPadding(7);
        valueCell.setBorderColor(new BaseColor(210, 218, 224));
        table.addCell(valueCell);
    }

    private void addHeader(PdfPTable table, String label) {
        PdfPCell cell = new PdfPCell(new Phrase(label,
                new Font(Font.FontFamily.HELVETICA, 10, Font.BOLD, BaseColor.WHITE)));
        cell.setPadding(8);
        cell.setBackgroundColor(LIGHT_GRAY);
        cell.setBorderColor(BORDER);
        cell.setBorderWidthTop(0.5f);
        cell.setBorderWidthBottom(0.5f);
        cell.setBorderWidthLeft(0);
        cell.setBorderWidthRight(0);
        Phrase phrase = new Phrase(label,
                new Font(Font.FontFamily.HELVETICA, 10, Font.BOLD, BaseColor.BLACK));
        cell.setPhrase(phrase);
        table.addCell(cell);
    }

    private void addAmountHeader(PdfPTable table, String label) {
        PdfPCell cell = new PdfPCell(new Phrase(label,
                new Font(Font.FontFamily.HELVETICA, 10, Font.BOLD, BaseColor.BLACK)));
        cell.setPadding(8);
        cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        cell.setBackgroundColor(LIGHT_GRAY);
        cell.setBorderColor(BORDER);
        cell.setBorderWidthTop(0.5f);
        cell.setBorderWidthBottom(0.5f);
        cell.setBorderWidthLeft(0);
        cell.setBorderWidthRight(0);
        table.addCell(cell);
    }

    private void addAmountRow(PdfPTable table, String label, BigDecimal amount, boolean bold) {
        Font font = new Font(Font.FontFamily.HELVETICA, 9, bold ? Font.BOLD : Font.NORMAL,
                bold ? VNS_GREEN : new BaseColor(45, 55, 65));
        PdfPCell labelCell = new PdfPCell(new Phrase(label, font));
        labelCell.setPadding(8);
        labelCell.setBorderColor(new BaseColor(223, 231, 227));
        labelCell.setBorderWidthTop(0);
        labelCell.setBorderWidthBottom(0.5f);
        labelCell.setBorderWidthLeft(0);
        labelCell.setBorderWidthRight(0);
        PdfPCell amountCell = new PdfPCell(new Phrase(amount(amount), font));
        amountCell.setNoWrap(true);
        amountCell.setPadding(8);
        amountCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        amountCell.setBorderColor(new BaseColor(223, 231, 227));
        amountCell.setBorderWidthTop(0);
        amountCell.setBorderWidthBottom(0.5f);
        amountCell.setBorderWidthLeft(0);
        amountCell.setBorderWidthRight(0);
        if (bold) {
            labelCell.setBackgroundColor(new BaseColor(234, 243, 239));
            amountCell.setBackgroundColor(new BaseColor(234, 243, 239));
        }
        table.addCell(labelCell);
        table.addCell(amountCell);
    }

    private String amount(BigDecimal value) {
        return "Rs." + value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private String statusLabel(SalaryPayStatus status) {
        return status == null ? "Not applicable"
                : status.name().replace('_', ' ').toLowerCase(Locale.ENGLISH);
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
