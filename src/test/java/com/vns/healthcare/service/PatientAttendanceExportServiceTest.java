package com.vns.healthcare.service;

import com.vns.healthcare.domain.AttendanceStatus;
import com.vns.healthcare.entity.Attendance;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.CustomerDuty;
import com.vns.healthcare.entity.Employee;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PatientAttendanceExportServiceTest {

    private final PatientAttendanceExportService exportService = new PatientAttendanceExportService();

    @Test
    void buildExcelWritesPatientStatusAndEmployeeRowsByDay() throws Exception {
        Customer patient = new Customer();
        patient.setId(7L);
        patient.setCustCode("CUS-1002");
        patient.setPatientName("Mrs Parwata Vardhini");
        Customer nextPatient = new Customer();
        nextPatient.setId(8L);
        nextPatient.setCustCode("CUS-1003");
        nextPatient.setPatientName("Another Patient");

        Employee firstEmployee = new Employee();
        firstEmployee.setId(11L);
        firstEmployee.setFullName("Bablu Chauhan");
        Employee nextEmployee = new Employee();
        nextEmployee.setId(12L);
        nextEmployee.setFullName("Kailash Patel");

        LocalDate firstDay = LocalDate.of(2026, 12, 1);
        List<LocalDate> days = List.of(firstDay, firstDay.plusDays(1), firstDay.plusDays(2),
                firstDay.plusDays(3), firstDay.plusDays(4), firstDay.plusDays(5));
        Map<String, CustomerDuty> duties = Map.of(
                "7|2026-12-01", duty(patient, firstEmployee, days.get(0), false),
                "7|2026-12-02", duty(patient, firstEmployee, days.get(1), false),
                "7|2026-12-03", duty(patient, null, days.get(2), true),
                "7|2026-12-04", duty(patient, null, days.get(3), true),
                "7|2026-12-05", duty(patient, nextEmployee, days.get(4), false),
                "7|2026-12-06", duty(patient, firstEmployee, days.get(5), false));

        Attendance absent = new Attendance();
        absent.setStatus(AttendanceStatus.ABSENT);
        byte[] excel = exportService.buildExcel(
                List.of(patient, nextPatient), days, duties,
                Map.of(11L, Map.of("2026-12-06", absent)));

        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(excel))) {
            var sheet = workbook.getSheet("Patient Attendance");
            assertEquals("Patient ID", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("Patient Name", sheet.getRow(0).getCell(1).getStringCellValue());
            assertEquals("1", sheet.getRow(0).getCell(2).getStringCellValue());
            assertEquals("CUS-1002", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("Mrs Parwata Vardhini", sheet.getRow(1).getCell(1).getStringCellValue());
            assertEquals("P", sheet.getRow(1).getCell(2).getStringCellValue());
            assertEquals("HOLD", sheet.getRow(1).getCell(4).getStringCellValue());
            assertEquals("A", sheet.getRow(1).getCell(7).getStringCellValue());
            assertEquals("Bablu Chauhan", sheet.getRow(2).getCell(2).getStringCellValue());
            assertEquals("Bablu Chauhan", sheet.getRow(2).getCell(3).getStringCellValue());
            assertEquals("Kailash Patel", sheet.getRow(2).getCell(6).getStringCellValue());
            assertEquals("Bablu Chauhan", sheet.getRow(2).getCell(7).getStringCellValue());
            assertEquals(FillPatternType.SOLID_FOREGROUND, sheet.getRow(0).getCell(0).getCellStyle().getFillPattern());
            assertEquals(IndexedColors.GREY_25_PERCENT.getIndex(),
                    sheet.getRow(0).getCell(0).getCellStyle().getFillForegroundColor());
            assertEquals(IndexedColors.GREEN.getIndex(),
                    workbook.getFontAt(sheet.getRow(1).getCell(2).getCellStyle().getFontIndexAsInt()).getColor());
            assertEquals(IndexedColors.RED.getIndex(),
                    workbook.getFontAt(sheet.getRow(1).getCell(4).getCellStyle().getFontIndexAsInt()).getColor());
            assertEquals(BorderStyle.THIN, sheet.getRow(2).getCell(0).getCellStyle().getBorderBottom());
            assertEquals(BorderStyle.NONE, sheet.getRow(1).getCell(2).getCellStyle().getBorderBottom());
            assertEquals(BorderStyle.NONE, sheet.getRow(2).getCell(2).getCellStyle().getBorderTop());
            assertEquals(BorderStyle.THIN, sheet.getRow(2).getCell(2).getCellStyle().getBorderBottom());
            assertEquals(BorderStyle.NONE, sheet.getRow(1).getCell(3).getCellStyle().getBorderBottom());
            assertEquals(BorderStyle.NONE, sheet.getRow(2).getCell(3).getCellStyle().getBorderTop());
            assertEquals("", sheet.getRow(2).getCell(0).getStringCellValue());
            assertEquals("", sheet.getRow(2).getCell(1).getStringCellValue());
            assertEquals(6, sheet.getNumMergedRegions());
            assertEquals(new CellRangeAddress(1, 2, 0, 0), sheet.getMergedRegion(0));
            assertEquals(new CellRangeAddress(1, 2, 1, 1), sheet.getMergedRegion(1));
            assertEquals(new CellRangeAddress(1, 2, 4, 4), sheet.getMergedRegion(2));
            assertEquals(new CellRangeAddress(1, 2, 5, 5), sheet.getMergedRegion(3));
            assertEquals(new CellRangeAddress(3, 4, 0, 0), sheet.getMergedRegion(4));
            assertEquals(new CellRangeAddress(3, 4, 1, 1), sheet.getMergedRegion(5));
            var light60 = (org.apache.poi.xssf.usermodel.XSSFCellStyle)
                    sheet.getRow(3).getCell(0).getCellStyle();
            var light80 = (org.apache.poi.xssf.usermodel.XSSFCellStyle)
                    sheet.getRow(1).getCell(0).getCellStyle();
            assertEquals(9, light60.getFillForegroundColorColor().getTheme());
            assertEquals(0.6, light60.getFillForegroundColorColor().getTint(), 0.001);
            assertEquals(9, light80.getFillForegroundColorColor().getTheme());
            assertEquals(0.8, light80.getFillForegroundColorColor().getTint(), 0.001);
            assertEquals(9, ((org.apache.poi.xssf.usermodel.XSSFCellStyle)
                    sheet.getRow(4).getCell(2).getCellStyle()).getFillForegroundColorColor().getTheme());
            assertEquals(2, sheet.getPaneInformation().getVerticalSplitPosition());
            assertEquals(1, sheet.getPaneInformation().getHorizontalSplitPosition());
        }
    }

    private CustomerDuty duty(Customer patient, Employee employee, LocalDate day, boolean hold) {
        CustomerDuty duty = new CustomerDuty();
        duty.setCustomer(patient);
        duty.setEmployee(employee);
        duty.setDutyDate(day);
        duty.setHold(hold);
        return duty;
    }
}
