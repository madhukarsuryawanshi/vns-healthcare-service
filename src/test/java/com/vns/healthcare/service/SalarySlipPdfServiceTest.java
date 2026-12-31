package com.vns.healthcare.service;

import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import com.vns.healthcare.entity.Attendance;
import com.vns.healthcare.domain.SalaryPayStatus;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.entity.SalaryPayment;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.lang.reflect.InvocationTargetException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SalarySlipPdfServiceTest {

    private final SalarySlipPdfService service = new SalarySlipPdfService();

    @Test
    void generate_includesEmployeeSalaryStatusAndAdvance() throws Exception {
        Employee employee = new Employee();
        employee.setEmpCode("EMP-1007");
        employee.setFullName("Anita Sharma");
        employee.setMobileNo("9876543210");
        employee.setSalary(new BigDecimal("25000.00"));

        SalaryPayment payment = new SalaryPayment();
        payment.setAmount(new BigDecimal("25000.00"));
        payment.setAdvancePayment(new BigDecimal("3000.00"));
        payment.setPaidOn(LocalDate.of(2026, 5, 31));
        payment.setNotes("Approved");

        byte[] pdf = service.generate(employee, YearMonth.of(2026, 5), SalaryPayStatus.PAID, payment);
        PdfReader reader = new PdfReader(pdf);
        String text = PdfTextExtractor.getTextFromPage(reader, 1);
        reader.close();

        assertTrue(new String(pdf, 0, 4, java.nio.charset.StandardCharsets.US_ASCII).startsWith("%PDF"));
        assertTrue(text.contains("VNS Healthcare"));
        assertTrue(text.contains("CHINCHWAD"));
        assertTrue(text.contains("May 2026"));
        assertTrue(text.contains("Anita Sharma"));
        assertTrue(text.contains("EMP-1007"));
        assertTrue(text.contains("Payslip for the Month of May-2026"));
        assertTrue(text.contains("Earnings"));
        assertTrue(text.contains("Income Details"));
        assertTrue(text.contains("Deductions"));
        assertTrue(text.contains("Total Deductions"));
        assertTrue(!text.contains("Tax Deducted at Source"));
        assertTrue(!text.contains("Medical Insurance"));
        assertTrue(text.contains("Total Net Payable"));
        assertTrue(text.contains("25000"));
        assertTrue(text.contains("3000"));
        assertTrue(text.contains("22000"));
        assertTrue(text.contains("system-generated document"));
    }

    @Test
    void generate_syncsPaidLopAndProRatedSalaryWithAttendance() throws Exception {
        com.vns.healthcare.repository.AttendanceRepository repository =
                org.mockito.Mockito.mock(com.vns.healthcare.repository.AttendanceRepository.class);
        SalarySlipPdfService attendanceService = new SalarySlipPdfService(repository);

        Employee employee = new Employee();
        employee.setId(1155L);
        employee.setEmpCode("EMP-1155");
        employee.setFullName("Dinesh K");
        employee.setJoiningDate(LocalDate.of(2026, 12, 13));
        employee.setSalary(new BigDecimal("16000.00"));

        java.util.ArrayList<Attendance> records = new java.util.ArrayList<>();
        for (int day = 13; day <= 25; day++) {
            Attendance attendance = new Attendance();
            attendance.setAttendanceDate(LocalDate.of(2026, 12, day));
            attendance.setStatus(com.vns.healthcare.domain.AttendanceStatus.PRESENT);
            records.add(attendance);
        }
        Attendance halfDay = new Attendance();
        halfDay.setAttendanceDate(LocalDate.of(2026, 12, 26));
        halfDay.setStatus(com.vns.healthcare.domain.AttendanceStatus.HALF_DAY);
        records.add(halfDay);
        for (int day = 27; day <= 29; day++) {
            Attendance attendance = new Attendance();
            attendance.setAttendanceDate(LocalDate.of(2026, 12, day));
            attendance.setStatus(com.vns.healthcare.domain.AttendanceStatus.ABSENT);
            records.add(attendance);
        }
        org.mockito.Mockito.when(repository.findByEmployeeAndDateRange(
                        1155L, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(records);

        SalaryPayment payment = new SalaryPayment();
        payment.setAmount(new BigDecimal("16000.00"));

        byte[] pdf = attendanceService.generate(employee, YearMonth.of(2026, 12),
                SalaryPayStatus.PAID, payment);
        PdfReader reader = new PdfReader(pdf);
        String text = PdfTextExtractor.getTextFromPage(reader, 1);
        reader.close();

        assertTrue(text.contains("Paid Days"));
        assertTrue(text.contains("13.5"));
        assertTrue(text.contains("LOP Days"));
        assertTrue(text.contains("3"));
        assertTrue(text.contains("Rs.16000.00"));
        assertTrue(text.contains("LOP Days"));
        assertTrue(text.contains("Rs.1548.39"));
    }

    @Test
    void generate_includesAmountInWordsForRupeeValues() throws Exception {
        Employee employee = new Employee();
        employee.setEmpCode("EMP-16350");
        employee.setFullName("Test Employee");
        employee.setSalary(new BigDecimal("16350.00"));

        SalaryPayment payment = new SalaryPayment();
        payment.setAmount(new BigDecimal("16350.00"));

        byte[] pdf = service.generate(employee, YearMonth.of(2026, 12), SalaryPayStatus.PAID, payment);
        PdfReader reader = new PdfReader(pdf);
        String text = PdfTextExtractor.getTextFromPage(reader, 1);
        reader.close();

        assertTrue(text.contains("Amount In Words: Sixteen Thousand Three Hundred and Fifty Only"));

        employee.setSalary(new BigDecimal("16300.00"));
        payment.setAmount(new BigDecimal("16300.00"));
        pdf = service.generate(employee, YearMonth.of(2026, 12), SalaryPayStatus.PAID, payment);
        reader = new PdfReader(pdf);
        text = PdfTextExtractor.getTextFromPage(reader, 1);
        reader.close();
        assertTrue(text.contains("Amount In Words: Sixteen Thousand Three Hundred Only"));

        employee.setSalary(new BigDecimal("16320.00"));
        payment.setAmount(new BigDecimal("16320.00"));
        pdf = service.generate(employee, YearMonth.of(2026, 12), SalaryPayStatus.PAID, payment);
        reader = new PdfReader(pdf);
        text = PdfTextExtractor.getTextFromPage(reader, 1);
        reader.close();
        assertTrue(text.contains("Amount In Words: Sixteen Thousand Three Hundred and Twenty Only"));
    }

    @Test
    void generate_formatsNegativeNetPayInWords() throws Exception {
        Employee employee = new Employee();
        employee.setEmpCode("EMP-NEGATIVE");
        employee.setFullName("Test Employee");
        employee.setSalary(new BigDecimal("16000.00"));

        SalaryPayment payment = new SalaryPayment();
        payment.setAmount(new BigDecimal("16000.00"));
        payment.setAdvancePayment(new BigDecimal("26000.00"));

        byte[] pdf = service.generate(employee, YearMonth.of(2026, 12), SalaryPayStatus.PAID, payment);
        PdfReader reader = new PdfReader(pdf);
        String text = PdfTextExtractor.getTextFromPage(reader, 1);
        reader.close();
        assertTrue(text.contains("Amount In Words: Minus Ten Thousand Only"));

        employee.setSalary(new BigDecimal("1000.00"));
        payment.setAmount(new BigDecimal("1000.00"));
        payment.setAdvancePayment(new BigDecimal("1000.50"));
        pdf = service.generate(employee, YearMonth.of(2026, 12), SalaryPayStatus.PAID, payment);
        reader = new PdfReader(pdf);
        text = PdfTextExtractor.getTextFromPage(reader, 1);
        reader.close();
        assertTrue(text.contains("Amount In Words: Minus Fifty Paise Only"));
    }

    @Test
    void underOneHundredInWords_rejectsValuesOutsideItsRange() throws Exception {
        java.lang.reflect.Method converter = SalarySlipPdfService.class
                .getDeclaredMethod("underOneHundredInWords", int.class);
        converter.setAccessible(true);

        InvocationTargetException negative = assertThrows(InvocationTargetException.class,
                () -> converter.invoke(service, -1));
        assertTrue(negative.getCause() instanceof IllegalArgumentException);

        InvocationTargetException tooLarge = assertThrows(InvocationTargetException.class,
                () -> converter.invoke(service, 100));
        assertTrue(tooLarge.getCause() instanceof IllegalArgumentException);
    }
}
