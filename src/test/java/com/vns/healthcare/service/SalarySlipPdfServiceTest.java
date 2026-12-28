package com.vns.healthcare.service;

import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import com.vns.healthcare.domain.SalaryPayStatus;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.entity.SalaryPayment;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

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

        payment.setAmount(new BigDecimal("16300.00"));
        pdf = service.generate(employee, YearMonth.of(2026, 12), SalaryPayStatus.PAID, payment);
        reader = new PdfReader(pdf);
        text = PdfTextExtractor.getTextFromPage(reader, 1);
        reader.close();
        assertTrue(text.contains("Amount In Words: Sixteen Thousand Three Hundred Only"));

        payment.setAmount(new BigDecimal("16320.00"));
        pdf = service.generate(employee, YearMonth.of(2026, 12), SalaryPayStatus.PAID, payment);
        reader = new PdfReader(pdf);
        text = PdfTextExtractor.getTextFromPage(reader, 1);
        reader.close();
        assertTrue(text.contains("Amount In Words: Sixteen Thousand Three Hundred and Twenty Only"));
    }
}
