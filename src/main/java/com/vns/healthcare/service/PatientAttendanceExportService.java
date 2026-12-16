package com.vns.healthcare.service;

import com.vns.healthcare.domain.AttendanceStatus;
import com.vns.healthcare.entity.Attendance;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.CustomerDuty;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
public class PatientAttendanceExportService {

    public byte[] buildExcel(List<Customer> customers,
                             List<LocalDate> monthDays,
                             Map<String, CustomerDuty> dutiesByKey,
                             Map<Long, Map<String, Attendance>> attendanceByEmployee) {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Patient Attendance");
            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            setBorders(headerStyle);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            org.apache.poi.ss.usermodel.Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            CellStyle bodyStyle = workbook.createCellStyle();
            setBorders(bodyStyle);
            bodyStyle.setAlignment(HorizontalAlignment.CENTER);
            bodyStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            CellStyle dayStatusStyle = workbook.createCellStyle();
            dayStatusStyle.cloneStyleFrom(bodyStyle);
            dayStatusStyle.setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.NONE);

            CellStyle dayEmployeeStyle = workbook.createCellStyle();
            dayEmployeeStyle.cloneStyleFrom(bodyStyle);
            dayEmployeeStyle.setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.NONE);

            CellStyle light80BodyStyle = createAccentStyle(workbook, bodyStyle, 0.8);
            CellStyle light60BodyStyle = createAccentStyle(workbook, bodyStyle, 0.6);

            CellStyle presentStyle = workbook.createCellStyle();
            presentStyle.cloneStyleFrom(dayStatusStyle);
            org.apache.poi.ss.usermodel.Font presentFont = workbook.createFont();
            presentFont.setColor(IndexedColors.GREEN.getIndex());
            presentStyle.setFont(presentFont);

            CellStyle light80DayStatusStyle = createAccentStyle(workbook, dayStatusStyle, 0.8);
            CellStyle light60DayStatusStyle = createAccentStyle(workbook, dayStatusStyle, 0.6);
            CellStyle light80DayEmployeeStyle = createAccentStyle(workbook, dayEmployeeStyle, 0.8);
            CellStyle light60DayEmployeeStyle = createAccentStyle(workbook, dayEmployeeStyle, 0.6);

            CellStyle light80PresentStyle = workbook.createCellStyle();
            light80PresentStyle.cloneStyleFrom(light80DayStatusStyle);
            light80PresentStyle.setFont(presentFont);

            CellStyle light60PresentStyle = workbook.createCellStyle();
            light60PresentStyle.cloneStyleFrom(light60DayStatusStyle);
            light60PresentStyle.setFont(presentFont);

            CellStyle holdStyle = workbook.createCellStyle();
            holdStyle.cloneStyleFrom(bodyStyle);
            org.apache.poi.ss.usermodel.Font holdFont = workbook.createFont();
            holdFont.setColor(IndexedColors.RED.getIndex());
            holdStyle.setFont(holdFont);

            CellStyle light80HoldStyle = workbook.createCellStyle();
            light80HoldStyle.cloneStyleFrom(light80BodyStyle);
            light80HoldStyle.setFont(holdFont);

            CellStyle light60HoldStyle = workbook.createCellStyle();
            light60HoldStyle.cloneStyleFrom(light60BodyStyle);
            light60HoldStyle.setFont(holdFont);

            Row header = sheet.createRow(0);
            setCell(header, 0, "Patient ID", headerStyle);
            setCell(header, 1, "Patient Name", headerStyle);
            for (int dayIndex = 0; dayIndex < monthDays.size(); dayIndex++) {
                setCell(header, dayIndex + 2, Integer.toString(monthDays.get(dayIndex).getDayOfMonth()), headerStyle);
            }

            int rowIndex = 1;
            boolean alternateRecord = false;
            for (Customer customer : customers) {
                CellStyle recordStyle = alternateRecord ? light60BodyStyle : light80BodyStyle;
                CellStyle recordPresentStyle = alternateRecord ? light60PresentStyle : light80PresentStyle;
                CellStyle recordDayStatusStyle = alternateRecord ? light60DayStatusStyle : light80DayStatusStyle;
                CellStyle recordDayEmployeeStyle = alternateRecord ? light60DayEmployeeStyle : light80DayEmployeeStyle;
                CellStyle recordHoldStyle = alternateRecord ? light60HoldStyle : light80HoldStyle;
                int statusRowIndex = rowIndex++;
                int employeeRowIndex = rowIndex++;
                Row statusRow = sheet.createRow(statusRowIndex);
                Row employeeRow = sheet.createRow(employeeRowIndex);
                for (int columnIndex = 0; columnIndex < 2; columnIndex++) {
                    setCell(statusRow, columnIndex, null, recordStyle);
                    setCell(employeeRow, columnIndex, null, recordStyle);
                }
                for (int dayIndex = 0; dayIndex < monthDays.size(); dayIndex++) {
                    int columnIndex = dayIndex + 2;
                    setCell(statusRow, columnIndex, null, recordDayStatusStyle);
                    setCell(employeeRow, columnIndex, null, recordDayEmployeeStyle);
                }
                setCell(statusRow, 0, customer.getCustCode(), recordStyle);
                setCell(statusRow, 1, customer.getPatientName(), recordStyle);
                sheet.addMergedRegion(new CellRangeAddress(statusRowIndex, employeeRowIndex, 0, 0));
                sheet.addMergedRegion(new CellRangeAddress(statusRowIndex, employeeRowIndex, 1, 1));

                for (int dayIndex = 0; dayIndex < monthDays.size(); dayIndex++) {
                    LocalDate day = monthDays.get(dayIndex);
                    CustomerDuty duty = dutiesByKey.get(customer.getId() + "|" + day);
                    if (duty == null) {
                        continue;
                    }

                    int columnIndex = dayIndex + 2;
                    if (duty.isHold()) {
                        setCell(statusRow, columnIndex, "HOLD", recordHoldStyle);
                        sheet.addMergedRegion(new CellRangeAddress(
                                statusRowIndex, employeeRowIndex, columnIndex, columnIndex));
                        continue;
                    }
                    if (duty.getEmployee() == null) {
                        continue;
                    }

                    Attendance attendance = null;
                    Map<String, Attendance> employeeAttendance = attendanceByEmployee.get(duty.getEmployee().getId());
                    if (employeeAttendance != null) {
                        attendance = employeeAttendance.get(day.toString());
                    }
                    String label = attendanceLabel(attendance);
                    CellStyle statusStyle = "P".equals(label) ? recordPresentStyle : recordDayStatusStyle;
                    setCell(statusRow, columnIndex, label, statusStyle);
                    setCell(employeeRow, columnIndex, duty.getEmployee().getFullName(), recordDayEmployeeStyle);
                }
                alternateRecord = !alternateRecord;
            }

            sheet.setColumnWidth(0, 16 * 256);
            sheet.setColumnWidth(1, 30 * 256);
            for (int columnIndex = 2; columnIndex < monthDays.size() + 2; columnIndex++) {
                sheet.setColumnWidth(columnIndex, 24 * 256);
            }
            sheet.createFreezePane(2, 1);
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not create the Patient Attendance download", ex);
        }
    }

    private String attendanceLabel(Attendance attendance) {
        if (attendance == null || attendance.getStatus() == AttendanceStatus.PRESENT) {
            return "P";
        }
        switch (attendance.getStatus()) {
            case ABSENT:
                return "A";
            case HALF_DAY:
                return "HALF";
            case LEAVE:
                return "BENCH";
            default:
                return "";
        }
    }

    private CellStyle createAccentStyle(Workbook workbook, CellStyle baseStyle, double tint) {
        CellStyle style = workbook.createCellStyle();
        style.cloneStyleFrom(baseStyle);
        XSSFColor accent6 = new XSSFColor();
        accent6.setTheme(9);
        accent6.setTint(tint);
        style.setFillForegroundColor(accent6);
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private void setBorders(CellStyle style) {
        style.setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        style.setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        style.setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        style.setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.THIN);
    }

    private void setCell(Row row, int columnIndex, String value, CellStyle style) {
        Cell cell = row.getCell(columnIndex);
        if (cell == null) {
            cell = row.createCell(columnIndex);
        }
        if (value != null) {
            cell.setCellValue(value);
        }
        if (style != null) {
            cell.setCellStyle(style);
        }
    }
}
