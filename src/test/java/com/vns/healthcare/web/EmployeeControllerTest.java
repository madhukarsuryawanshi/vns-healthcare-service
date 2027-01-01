package com.vns.healthcare.web;

import com.vns.healthcare.domain.EmployeeStatus;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.exception.BusinessException;
import com.vns.healthcare.service.EmployeeBrochurePdfService;
import com.vns.healthcare.service.EmployeeService;
import com.vns.healthcare.service.FileStorageService;
import com.vns.healthcare.service.SalaryPaymentService;
import com.vns.healthcare.service.SalarySlipPdfService;
import com.vns.healthcare.service.WhatsAppBusinessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeControllerTest {

    @Mock
    private EmployeeService employeeService;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private SalaryPaymentService salaryPaymentService;

    @Mock
    private SalarySlipPdfService salarySlipPdfService;

    @Mock
    private EmployeeBrochurePdfService employeeBrochurePdfService;

    @Mock
    private com.vns.healthcare.service.EmployeeOfferLetterPdfService employeeOfferLetterPdfService;

    @Mock
    private WhatsAppBusinessService whatsAppBusinessService;

    @Mock
    private com.vns.healthcare.security.UserActivityService userActivityService;

    private EmployeeController controller;

    @BeforeEach
    void setUp() {
        controller = new EmployeeController(employeeService, fileStorageService, salaryPaymentService, salarySlipPdfService,
                employeeBrochurePdfService, employeeOfferLetterPdfService, whatsAppBusinessService, userActivityService);
    }

    @Test
    void list_filtersAbsentEmployees_whenAttendanceIsAbsent() {
        Employee employee = new Employee();
        employee.setId(7L);
        employee.setEmpCode("EMP-1007");
        employee.setFullName("Madhukar");
        employee.setStatus(EmployeeStatus.ACTIVE);

        Page<Employee> page = new PageImpl<>(List.of(employee), PageRequest.of(0, Integer.MAX_VALUE), 1);
        when(employeeService.listPage(PageRequest.of(0, Integer.MAX_VALUE, org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.ASC, "empCode"))))
                .thenReturn(page);
        when(employeeService.todayAttendanceStatusMap()).thenReturn(Collections.emptyMap());
        when(employeeService.searchSuggestions(null, 15)).thenReturn(Collections.emptyList());
        when(employeeService.presentTodayEmployeeIds(Collections.emptyMap())).thenReturn(Collections.emptySet());

        Model model = new ExtendedModelMap();
        String view = controller.list(null, null, null, "ABSENT", "empCode", "asc", 0, 10, model);

        assertEquals("employees/list", view);
        assertEquals(1, ((List<Employee>) model.getAttribute("employees")).size());
    }

    @Test
    void list_filtersHalfDayEmployees_whenAttendanceIsHalfDay() {
        Employee employee = new Employee();
        employee.setId(9L);
        employee.setEmpCode("EMP-1009");
        employee.setFullName("Half Day User");
        employee.setStatus(EmployeeStatus.ACTIVE);

        Page<Employee> page = new PageImpl<>(List.of(employee), PageRequest.of(0, Integer.MAX_VALUE), 1);
        when(employeeService.listPage(PageRequest.of(0, Integer.MAX_VALUE, org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.ASC, "empCode"))))
                .thenReturn(page);
        when(employeeService.todayAttendanceStatusMap()).thenReturn(Map.of(9L, com.vns.healthcare.domain.AttendanceStatus.HALF_DAY));
        when(employeeService.searchSuggestions(null, 15)).thenReturn(Collections.emptyList());
        when(employeeService.presentTodayEmployeeIds(Map.of(9L, com.vns.healthcare.domain.AttendanceStatus.HALF_DAY))).thenReturn(Collections.singleton(9L));

        Model model = new ExtendedModelMap();
        String view = controller.list(null, null, null, "HALF_DAY", "empCode", "asc", 0, 10, model);

        assertEquals("employees/list", view);
        assertEquals(1, ((List<Employee>) model.getAttribute("employees")).size());
    }

    @Test
    void salarySlip_returnsMonthlyPdfAttachment() {
        Employee employee = new Employee();
        employee.setId(7L);
        employee.setEmpCode("EMP-1007");
        employee.setFullName("Anita");
        com.vns.healthcare.entity.SalaryPayment payment = new com.vns.healthcare.entity.SalaryPayment();
        payment.setPayYear(2026);
        payment.setPayMonth(5);
        payment.setStatus(com.vns.healthcare.domain.SalaryPayStatus.PAID);
        com.vns.healthcare.web.SalaryMonthView monthView = new com.vns.healthcare.web.SalaryMonthView(
                java.time.YearMonth.of(2026, 5), com.vns.healthcare.domain.SalaryPayStatus.PAID, payment, false);
        when(employeeService.get(7L)).thenReturn(employee);
        when(salaryPaymentService.monthsForEmployee(employee, 2026)).thenReturn(List.of(monthView));
        when(salarySlipPdfService.generate(employee, java.time.YearMonth.of(2026, 5),
                com.vns.healthcare.domain.SalaryPayStatus.PAID, payment)).thenReturn(new byte[]{1, 2, 3});

        var response = controller.salarySlip(7L, 2026, 5);

        assertEquals(200, response.getStatusCode().value());
        assertEquals("application/pdf", response.getHeaders().getContentType().toString());
        assertEquals("inline; filename=\"Anita_May-2026 · VNS Healthcare.pdf\"",
                response.getHeaders().getFirst(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION));
        assertArrayEquals(new byte[]{1, 2, 3}, response.getBody());
    }

    @Test
    void salarySlip_rejectsUnpaidMonthWithPaymentMessage() {
        Employee employee = new Employee();
        employee.setId(7L);
        employee.setEmpCode("EMP-1007");
        employee.setFullName("Anita");
        com.vns.healthcare.web.SalaryMonthView monthView = new com.vns.healthcare.web.SalaryMonthView(
                java.time.YearMonth.of(2026, 12), com.vns.healthcare.domain.SalaryPayStatus.UNPAID, null, false);
        when(employeeService.get(7L)).thenReturn(employee);
        when(salaryPaymentService.monthsForEmployee(employee, 2026)).thenReturn(List.of(monthView));

        org.springframework.web.server.ResponseStatusException exception = assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> controller.salarySlip(7L, 2026, 12));

        assertEquals("Salary is Pending", exception.getReason());
    }

    @Test
    void offerLetter_returnsGeneratedPdfAttachment() {
        Employee employee = new Employee();
        employee.setId(7L);
        employee.setEmpCode("EMP-1007");
        employee.setFullName("Anita");
        when(employeeService.get(7L)).thenReturn(employee);
        when(employeeOfferLetterPdfService.generate(employee)).thenReturn(new byte[]{4, 5, 6});

        var response = controller.offerLetter(7L);

        assertEquals(200, response.getStatusCode().value());
        assertEquals("application/pdf", response.getHeaders().getContentType().toString());
        assertEquals("inline; filename=\"offer-letter-EMP-1007.pdf\"",
                response.getHeaders().getFirst(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION));
        assertEquals("no-store",
                response.getHeaders().getFirst(org.springframework.http.HttpHeaders.CACHE_CONTROL));
        assertArrayEquals(new byte[]{4, 5, 6}, response.getBody());
    }

    @Test
    void create_generatesOfferLetterWhenRequested() {
        com.vns.healthcare.web.EmployeeForm form = new com.vns.healthcare.web.EmployeeForm();
        Employee saved = new Employee();
        saved.setId(12L);
        saved.setEmpCode("EMP-1012");
        saved.setFullName("Anita");
        when(employeeService.create(form, null)).thenReturn(saved);
        when(employeeOfferLetterPdfService.generate(saved)).thenReturn(new byte[]{7, 8, 9});

        Object result = controller.create(form, new BeanPropertyBindingResult(form, "form"), null,
                true, new ExtendedModelMap(), new RedirectAttributesModelMap());

        org.springframework.http.ResponseEntity<?> response =
                (org.springframework.http.ResponseEntity<?>) result;
        assertEquals(200, response.getStatusCode().value());
        assertArrayEquals(new byte[]{7, 8, 9}, (byte[]) response.getBody());
    }
}
