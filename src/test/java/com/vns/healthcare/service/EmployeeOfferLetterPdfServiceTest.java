package com.vns.healthcare.service;

import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.ImageRenderInfo;
import com.itextpdf.text.pdf.parser.PdfReaderContentParser;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import com.itextpdf.text.pdf.parser.RenderListener;
import com.itextpdf.text.pdf.parser.TextRenderInfo;
import com.vns.healthcare.domain.Designation;
import com.vns.healthcare.domain.Gender;
import com.vns.healthcare.entity.Employee;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmployeeOfferLetterPdfServiceTest {

    private final EmployeeOfferLetterPdfService service = new EmployeeOfferLetterPdfService();

    @Test
    void generate_createsProfessionalCaregiverOfferWithOfferDetails() throws Exception {
        Employee employee = employee(Gender.FEMALE, Designation.CARE_GIVER);
        employee.setSalary(new BigDecimal("18000"));
        employee.setJoiningDate(LocalDate.of(2027, 2, 1));

        PdfReader reader = new PdfReader(service.generate(employee));
        try {
            assertEquals(1, reader.getNumberOfPages());
            String text = extractText(reader);
            String normalizedText = text.replaceAll("\\s+", " ");
            assertTrue(normalizedText.contains("VNS Healthcare"));
            assertTrue(normalizedText.contains("HOME CARE DESK"));
            assertTrue(normalizedText.contains("CHINCHWAD, PUNE - 33"));
            assertTrue(normalizedText.contains("OFFER OF EMPLOYMENT"));
            assertTrue(normalizedText.contains("Dear Ms. Anita Sharma,"));
            assertTrue(normalizedText.contains("Your joining date and salary are listed below."));
            assertTrue(normalizedText.contains("Care Giver"));
            assertTrue(normalizedText.contains("Joining date"));
            assertTrue(normalizedText.contains("01 February 2027"));
            assertTrue(normalizedText.contains("INR 18,000"));
            assertFalse(normalizedText.contains("COMPENSATION & BENEFITS"));
            assertTrue(normalizedText.contains("Your job responsibilities are as follows."));
            assertTrue(normalizedText.contains("Duties:"));
            assertTrue(normalizedText.contains("The following duties are guidelines"));
            assertTrue(normalizedText.contains("Caregiver duties are not limited to those listed"));
            assertTrue(normalizedText.contains("Please assist with the following duties:"));
            assertTrue(normalizedText.contains("personal hygiene and grooming"));
            assertTrue(normalizedText.contains("vital signs (temperature, pulse, blood pressure and respiration)"));
            assertTrue(normalizedText.contains("Record patient information in care records"));
            assertTrue(normalizedText.contains("special eating utensils, and personal-hygiene techniques and equipment"));
            assertTrue(normalizedText.contains("physical and mental condition, intake and output, and exercise"));
            assertTrue(normalizedText.contains("oral medication as prescribed by the doctor"));
            assertTrue(normalizedText.contains("Mobilize patients whenever necessary and change their position"));
            assertTrue(normalizedText.contains("providing and serving meals and snacks"));
            assertTrue(normalizedText.contains("teaching appropriate ways to lift, turn and reposition them"));
            assertTrue(normalizedText.contains("aseptic standards and procedures"));
            assertTrue(normalizedText.contains("maintaining security precautions"));
            assertTrue(normalizedText.contains("prescribed dietary requirements and nutrition standards"));
            assertTrue(normalizedText.contains("educational"));
            assertTrue(normalizedText.contains("opportunities"));
            assertTrue(normalizedText.contains("applicable federal, state and local requirements"));
            assertFalse(normalizedText.contains("We are pleased to welcome you"));
            assertTrue(normalizedText.contains("Authorized Signatory"));
            assertTrue(normalizedText.contains("info@vnshealthcare.in"));
            assertTrue(normalizedText.indexOf("For VNS Healthcare")
                    < normalizedText.indexOf("Authorized Signatory"));
            int firstDutyIndex = normalizedText.indexOf("Assist patients by providing personal services");
            int secondDutyIndex = normalizedText.indexOf("Monitor patients' vital signs");
            int finalDutyIndex = normalizedText.indexOf("applicable federal, state and local requirements");
            assertTrue(firstDutyIndex >= 0);
            assertTrue(firstDutyIndex < secondDutyIndex);
            assertTrue(secondDutyIndex < finalDutyIndex);
            assertTrue(countImages(reader) >= 2);
        } finally {
            reader.close();
        }
    }

    @Test
    void generate_usesMrSalutationForMaleEmployee() throws Exception {
        PdfReader reader = new PdfReader(service.generate(employee(Gender.MALE, Designation.NURSE)));
        try {
            assertEquals(1, reader.getNumberOfPages());
            assertTrue(extractText(reader).contains("Dear Mr. Amit Patil,"));
        } finally {
            reader.close();
        }
    }

    @Test
    void generate_includesResponsibilitiesForPhysiotherapyEmployee() throws Exception {
        PdfReader reader = new PdfReader(service.generate(employee(Gender.MALE, Designation.PHYSIOTHERAPY)));
        try {
            assertEquals(1, reader.getNumberOfPages());
            String normalizedText = extractText(reader).replaceAll("\\s+", " ");
            assertTrue(normalizedText.contains("Your job responsibilities are as follows."));
            assertTrue(normalizedText.contains("Assist patients by providing personal services"));
            assertTrue(normalizedText.contains("Monitor patients' vital signs"));
            assertTrue(normalizedText.contains("applicable federal, state and local requirements"));
        } finally {
            reader.close();
        }
    }

    @Test
    void generate_usesPlaceholdersForMissingOfferDetails() throws Exception {
        Employee employee = employee(Gender.FEMALE, null);
        PdfReader reader = new PdfReader(service.generate(employee));
        try {
            assertEquals(1, reader.getNumberOfPages());
            String text = extractText(reader);
            assertTrue(text.contains("Position"));
            assertTrue(text.contains("Salary offered"));
            assertTrue(text.contains("To be confirmed"));
            assertTrue(text.contains("Your job responsibilities are as follows."));
        } finally {
            reader.close();
        }
    }

    private Employee employee(Gender gender, Designation designation) {
        Employee employee = new Employee();
        employee.setFullName(gender == Gender.MALE ? "Amit Patil" : "Anita Sharma");
        employee.setGender(gender);
        employee.setDesignation(designation);
        return employee;
    }

    private String extractText(PdfReader reader) throws Exception {
        List<String> pages = new ArrayList<>();
        for (int page = 1; page <= reader.getNumberOfPages(); page++) {
            pages.add(PdfTextExtractor.getTextFromPage(reader, page));
        }
        return String.join("\n", pages);
    }

    private int countImages(PdfReader reader) throws IOException {
        int[] count = {0};
        PdfReaderContentParser parser = new PdfReaderContentParser(reader);
        for (int page = 1; page <= reader.getNumberOfPages(); page++) {
            parser.processContent(page, new RenderListener() {
                @Override
                public void beginTextBlock() {
                }

                @Override
                public void renderText(TextRenderInfo renderInfo) {
                }

                @Override
                public void endTextBlock() {
                }

                @Override
                public void renderImage(ImageRenderInfo renderInfo) {
                    count[0]++;
                }
            });
        }
        return count[0];
    }
}
