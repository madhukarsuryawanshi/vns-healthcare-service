package com.vns.healthcare.service;

import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.CustomerDuty;
import com.vns.healthcare.entity.Employee;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomerDutyRosterPdfServiceTest {

    private final CustomerDutyRosterPdfService service = new CustomerDutyRosterPdfService();

    @Test
    void generate_includesPatientMonthAndDailyAssignments() throws Exception {
        Customer customer = new Customer();
        customer.setCustCode("CUS-1001");
        customer.setPatientName("Anita Sharma");

        Employee employee = new Employee();
        employee.setFullName("Bablu Chauhan");
        CustomerDuty assigned = new CustomerDuty();
        assigned.setDutyDate(LocalDate.of(2028, 2, 1));
        assigned.setEmployee(employee);
        CustomerDuty hold = new CustomerDuty();
        hold.setDutyDate(LocalDate.of(2028, 2, 2));
        hold.setHold(true);

        byte[] pdf = service.generate(customer, YearMonth.of(2028, 2), List.of(assigned, hold));
        PdfReader reader = new PdfReader(pdf);
        StringBuilder text = new StringBuilder();
        for (int page = 1; page <= reader.getNumberOfPages(); page++) {
            text.append(PdfTextExtractor.getTextFromPage(reader, page));
        }
        byte[] pageContent = reader.getPageContent(1);
        reader.close();

        assertTrue(new String(pdf, 0, 4, java.nio.charset.StandardCharsets.US_ASCII).startsWith("%PDF"));
        assertTrue(text.toString().contains("Anita Sharma"));
        assertTrue(text.toString().contains("CUS-1001"));
        assertTrue(text.toString().contains("February 2028"));
        assertTrue(text.toString().contains("Bablu Chauhan"));
        assertTrue(text.toString().contains("Hold"));
        assertTrue(text.toString().contains("Unassigned"));
        assertTrue(new String(pageContent, java.nio.charset.StandardCharsets.ISO_8859_1)
                .contains("1 0 0 rg"));
    }
}
