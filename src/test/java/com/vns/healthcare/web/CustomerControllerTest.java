package com.vns.healthcare.web;

import com.vns.healthcare.domain.CustomerStatus;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.CustomerInvoice;
import com.vns.healthcare.entity.Vendor;
import com.vns.healthcare.repository.AppSequenceRepository;
import com.vns.healthcare.repository.BusinessBankAccountRepository;
import com.vns.healthcare.repository.CustomerInvoiceRepository;
import com.vns.healthcare.security.UserActivityService;
import com.vns.healthcare.service.CustomerChargeStatusService;
import com.vns.healthcare.service.CustomerDutyService;
import com.vns.healthcare.service.CustomerDutyRosterPdfService;
import com.vns.healthcare.service.CustomerReportService;
import com.vns.healthcare.service.CustomerService;
import com.vns.healthcare.service.EmployeeService;
import com.vns.healthcare.service.FileStorageService;
import com.vns.healthcare.service.PatientAttendanceExportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerControllerTest {

    @Mock
    private CustomerService customerService;
    @Mock
    private EmployeeService employeeService;
    @Mock
    private CustomerDutyService dutyService;
    @Mock
    private CustomerReportService reportService;
    @Mock
    private FileStorageService fileStorageService;
    @Mock
    private BusinessBankAccountRepository businessBankAccountRepository;
    @Mock
    private CustomerInvoiceRepository customerInvoiceRepository;
    @Mock
    private AppSequenceRepository appSequenceRepository;
    @Mock
    private CustomerChargeStatusService chargeStatusService;
    @Mock
    private PatientAttendanceExportService patientAttendanceExportService;
    @Mock
    private CustomerDutyRosterPdfService customerDutyRosterPdfService;
    @Mock
    private UserActivityService userActivityService;
    @Mock
    private com.vns.healthcare.repository.VendorRepository vendorRepository;
    @Mock
    private com.vns.healthcare.service.AttendanceService attendanceService;

    private CustomerController controller;

    @BeforeEach
    void setUp() {
        controller = new CustomerController(
                customerService,
                employeeService,
                dutyService,
                attendanceService,
                reportService,
                fileStorageService,
                businessBankAccountRepository,
                customerInvoiceRepository,
                appSequenceRepository,
                chargeStatusService,
                patientAttendanceExportService,
                customerDutyRosterPdfService,
                userActivityService,
                vendorRepository);
    }

    @Test
    void editForm_restoresVendorSelection() {
        Vendor vendor = new Vendor();
        vendor.setId(20L);
        vendor.setVendorName("ABC Vendor");

        Customer customer = new Customer();
        customer.setId(12L);
        customer.setCustCode("CUS-1001");
        customer.setPatientName("Anita");
        customer.setServiceType(com.vns.healthcare.domain.ServiceType.HOURS_24);
        customer.setStatus(CustomerStatus.ACTIVE);
        customer.setCustomerType("VENDOR");
        customer.setVendor(vendor);

        when(customerService.get(12L)).thenReturn(customer);
        when(employeeService.activeCareStaff()).thenReturn(Collections.emptyList());
        when(vendorRepository.findAll()).thenReturn(java.util.List.of(vendor));

        ExtendedModelMap model = new ExtendedModelMap();
        String view = controller.editForm(12L, model, new RedirectAttributesModelMap());

        assertEquals("customers/form", view);
        CustomerForm form = (CustomerForm) model.getAttribute("form");
        assertEquals("VENDOR", form.getCustomerType());
        assertEquals(20L, form.getVendorId());
        assertEquals(java.util.List.of(vendor), model.getAttribute("vendors"));
    }

    @Test
    void detail_setsIndividualCustomerTypeLabel() {
        Customer customer = new Customer();
        customer.setId(12L);
        customer.setCustCode("CUS-1001");
        customer.setPatientName("Anita");
        customer.setCustomerType("INDIVIDUAL");
        customer.setServiceType(com.vns.healthcare.domain.ServiceType.HOURS_24);
        customer.setAssignedEmployee(null);

        when(customerService.get(12L)).thenReturn(customer);
        when(dutyService.resolveCurrentAssignedEmployee(customer)).thenReturn(null);
        when(dutyService.list(any(Long.class), any(LocalDate.class), any(LocalDate.class))).thenReturn(Collections.emptyList());
        when(dutyService.daysInRange(any(LocalDate.class), any(LocalDate.class))).thenReturn(Collections.emptyList());

        ExtendedModelMap model = new ExtendedModelMap();
        controller.detail(12L, null, null, model);

        assertEquals("Individual", model.getAttribute("customerTypeLabel"));
    }

    @Test
    void editForm_restrictsStatusOptionsToActiveAndClosed() {
        Customer customer = new Customer();
        customer.setId(12L);
        customer.setCustCode("CUS-1001");
        customer.setPatientName("Anita");
        customer.setServiceType(com.vns.healthcare.domain.ServiceType.HOURS_24);
        customer.setStatus(CustomerStatus.ACTIVE);

        when(customerService.get(12L)).thenReturn(customer);
        when(employeeService.activeCareStaff()).thenReturn(Collections.emptyList());

        ExtendedModelMap model = new ExtendedModelMap();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String view = controller.editForm(12L, model, flash);

        assertEquals("customers/form", view);
        assertEquals("edit", model.getAttribute("mode"));
        assertArrayEquals(new CustomerStatus[]{CustomerStatus.ACTIVE, CustomerStatus.CLOSED},
                (CustomerStatus[]) model.getAttribute("statuses"));
    }

    @Test
    void update_validationFailure_usesRestrictedStatusOptions() {
        CustomerForm form = new CustomerForm();
        form.setPatientName("");
        BindingResult bindingResult = new BeanPropertyBindingResult(form, "form");
        bindingResult.rejectValue("patientName", "NotBlank", "Patient name is required");

        when(employeeService.activeStaff()).thenReturn(Collections.emptyList());

        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller.update(12L, form, bindingResult, model, new RedirectAttributesModelMap());

        assertEquals("customers/form", view);
        assertArrayEquals(new CustomerStatus[]{CustomerStatus.ACTIVE, CustomerStatus.CLOSED},
                (CustomerStatus[]) model.getAttribute("statuses"));
    }

    @Test
    void saveChargeStatus_ajaxReturnsSuccessAndSavesRecord() {
        org.springframework.mock.web.MockHttpServletRequest request =
                new org.springframework.mock.web.MockHttpServletRequest();
        request.addHeader("X-Requested-With", "XMLHttpRequest");
        request.addHeader("Accept", "application/json");

        Object response = controller.saveChargeStatus(
                12L, 2026, 12, com.vns.healthcare.domain.ChargePayStatus.PAID,
                2026, "charges-tab", LocalDate.of(2026, 12, 8),
                new BigDecimal("10000.00"), "paid", new RedirectAttributesModelMap(), request);

        verify(chargeStatusService).save(12L, 2026, 12,
                com.vns.healthcare.domain.ChargePayStatus.PAID,
                LocalDate.of(2026, 12, 8), new BigDecimal("10000.00"), "paid");
        ResponseEntity<?> entity = (ResponseEntity<?>) response;
        assertEquals(200, entity.getStatusCode().value());
        Map<?, ?> body = (Map<?, ?>) entity.getBody();
        assertEquals(true, body.get("success"));
        assertEquals("Charge status saved.", body.get("message"));
    }

    @Test
    void patientAttendance_buildsDynamicMonthModelFromDutyIndex() {
        Customer customer = new Customer();
        customer.setId(12L);
        customer.setCustCode("CUS-1001");
        customer.setPatientName("Anita");

        Customer closedCustomer = new Customer();
        closedCustomer.setId(13L);
        closedCustomer.setCustCode("CUS-1002");
        closedCustomer.setPatientName("Closed Patient");
        closedCustomer.setStatus(com.vns.healthcare.domain.CustomerStatus.CLOSED);

        org.springframework.data.domain.Page<Customer> page =
                new org.springframework.data.domain.PageImpl<Customer>(java.util.Arrays.asList(customer, closedCustomer));
        when(customerService.listPage(any(org.springframework.data.domain.Pageable.class))).thenReturn(page);
        when(dutyService.indexInRange(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29)))
                .thenReturn(java.util.Collections.emptyMap());
        when(dutyService.daysInRange(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29)))
                .thenReturn(java.util.stream.IntStream.rangeClosed(1, 29)
                        .mapToObj(day -> LocalDate.of(2028, 2, day))
                        .collect(java.util.stream.Collectors.toList()));
        java.util.Map<Long, java.util.Map<String, com.vns.healthcare.entity.Attendance>> monthlyRoster =
                new java.util.LinkedHashMap<>();
        when(attendanceService.monthlyRoster(LocalDate.of(2028, 2, 1))).thenReturn(monthlyRoster);

        ExtendedModelMap model = new ExtendedModelMap();
        String view = controller.patientAttendance(LocalDate.of(2028, 2, 17), model);

        assertEquals("customers/attendance", view);
        assertEquals(LocalDate.of(2028, 2, 1), model.getAttribute("date"));
        assertEquals(29, ((java.util.List<?>) model.getAttribute("monthDays")).size());
        assertEquals(LocalDate.of(2028, 1, 1), model.getAttribute("previousMonth"));
        assertEquals(LocalDate.of(2028, 3, 1), model.getAttribute("nextMonth"));
        assertEquals(monthlyRoster, model.getAttribute("attendanceByEmployee"));
        assertEquals(java.util.Collections.emptyMap(), model.getAttribute("dutiesByKey"));
        assertEquals(0, model.getAttribute("presentCount"));
        assertEquals(0, model.getAttribute("holdCount"));
        assertEquals(java.util.List.of(customer), model.getAttribute("customers"));
    }

    @Test
    void downloadPatientAttendance_returnsExcelAttachmentForRequestedMonth() {
        LocalDate month = LocalDate.of(2028, 2, 1);
        org.springframework.data.domain.Page<Customer> page =
                new org.springframework.data.domain.PageImpl<>(Collections.emptyList());
        when(customerService.listPage(any(org.springframework.data.domain.Pageable.class))).thenReturn(page);
        when(dutyService.indexInRange(month, LocalDate.of(2028, 2, 29))).thenReturn(Collections.emptyMap());
        when(dutyService.daysInRange(month, LocalDate.of(2028, 2, 29)))
                .thenReturn(java.util.List.of(month, month.plusDays(1)));
        when(attendanceService.monthlyRoster(month)).thenReturn(Collections.emptyMap());
        when(patientAttendanceExportService.buildExcel(
                any(), any(), any(), any())).thenReturn(new byte[]{1, 2, 3});

        ResponseEntity<byte[]> response = controller.downloadPatientAttendance(LocalDate.of(2028, 2, 17));

        assertEquals(200, response.getStatusCode().value());
        assertArrayEquals(new byte[]{1, 2, 3}, response.getBody());
        assertEquals("attachment; filename=\"VNS-patient-attendance-2028-02.xlsx\"",
                response.getHeaders().getFirst(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION));
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                response.getHeaders().getContentType().toString());
        verify(patientAttendanceExportService).buildExcel(
                Collections.emptyList(), java.util.List.of(month, month.plusDays(1)),
                Collections.emptyMap(), Collections.emptyMap());
    }

    @Test
    void downloadDutyRosterPdf_returnsAttachmentForRequestedMonth() {
        Customer customer = new Customer();
        customer.setId(12L);
        customer.setCustCode("CUS-1001");
        customer.setPatientName("Anita");
        LocalDate monthStart = LocalDate.of(2028, 2, 1);
        when(customerService.get(12L)).thenReturn(customer);
        when(dutyService.list(12L, monthStart, LocalDate.of(2028, 2, 29))).thenReturn(Collections.emptyList());
        when(customerDutyRosterPdfService.generate(customer, java.time.YearMonth.of(2028, 2), Collections.emptyList()))
                .thenReturn(new byte[]{4, 5, 6});

        ResponseEntity<byte[]> response = controller.downloadDutyRosterPdf(12L, "2028-02");

        assertEquals(200, response.getStatusCode().value());
        assertArrayEquals(new byte[]{4, 5, 6}, response.getBody());
        assertEquals("attachment; filename=\"duty-roster-CUS-1001-2028-02.pdf\"",
                response.getHeaders().getFirst(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION));
        assertEquals("application/pdf", response.getHeaders().getContentType().toString());
        verify(customerDutyRosterPdfService).generate(customer, java.time.YearMonth.of(2028, 2), Collections.emptyList());
    }

    @Test
    void saveInvoice_persistsAdvanceDeductionAndReturnsItInResponse() {
        Customer customer = new Customer();
        customer.setId(12L);
        customer.setCustCode("CUS-1001");
        customer.setPatientName("Anita");
        customer.setAdvancePayment(new BigDecimal("5000.00"));

        when(customerService.get(12L)).thenReturn(customer);
        when(customerService.applyAdvancePayment(any(Long.class), any(BigDecimal.class)))
                .thenReturn(customer);
        when(customerInvoiceRepository.save(any(CustomerInvoice.class))).thenAnswer(invocation -> {
            CustomerInvoice invoice = invocation.getArgument(0);
            invoice.setId(88L);
            invoice.setInvoiceNumber("vns/2026-2027/001");
            return invoice;
        });

        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("invoiceId", "");
        payload.put("invoiceNumber", "");
        payload.put("fromDate", "2026-10-01");
        payload.put("toDate", "2026-10-10");
        payload.put("totalAmount", new BigDecimal("2500.00"));
        payload.put("discountAmount", new BigDecimal("0.00"));
        payload.put("applyAdvance", true);
        payload.put("advanceAmount", new BigDecimal("1500.00"));
        payload.put("netAmount", new BigDecimal("1000.00"));
        payload.put("rows", Collections.emptyList());
        payload.put("accountId", "1");
        payload.put("accountName", "Sample");
        payload.put("bankName", "Bank");
        payload.put("accountNo", "123456");
        payload.put("ifscCode", "IFSC0001");
        payload.put("gpayPhonepe", "9999999999");

        ResponseEntity<Map<String, Object>> response = controller.saveInvoice(12L, payload);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(new BigDecimal("1500.0"), response.getBody().get("advanceAmount"));
    }

    @Test
    void getInvoice_returnsAdvanceAmountFromSavedRecord() {
        Customer customer = new Customer();
        customer.setId(12L);
        customer.setCustCode("CUS-1001");

        CustomerInvoice invoice = new CustomerInvoice();
        invoice.setId(88L);
        invoice.setCustomer(customer);
        invoice.setInvoiceNumber("vns/2026-2027/001");
        invoice.setFromDate(LocalDate.of(2026, 10, 1));
        invoice.setToDate(LocalDate.of(2026, 10, 10));
        invoice.setTotalAmount(new BigDecimal("2500.00"));
        invoice.setDiscountAmount(BigDecimal.ZERO);
        invoice.setAdvanceAmount(new BigDecimal("500.00"));
        invoice.setNetAmount(new BigDecimal("2000.00"));
        invoice.setBreakdown("[]");

        when(customerService.get(12L)).thenReturn(customer);
        when(customerInvoiceRepository.findById(88L)).thenReturn(Optional.of(invoice));

        ResponseEntity<Map<String, Object>> response = controller.getInvoice(12L, 88L);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(new BigDecimal("500.00"), response.getBody().get("advanceAmount"));
    }
}
