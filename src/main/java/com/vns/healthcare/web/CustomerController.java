package com.vns.healthcare.web;

import com.vns.healthcare.domain.CustomerStatus;
import com.vns.healthcare.entity.BusinessBankAccount;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.CustomerDocument;
import com.vns.healthcare.entity.CustomerDuty;
import com.vns.healthcare.entity.CustomerInvoice;
import com.vns.healthcare.entity.AppSequence;
import com.vns.healthcare.exception.BusinessException;
import com.vns.healthcare.repository.AppSequenceRepository;
import com.vns.healthcare.repository.BusinessBankAccountRepository;
import com.vns.healthcare.repository.CustomerInvoiceRepository;
import com.vns.healthcare.service.CustomerChargeStatusService;
import com.vns.healthcare.service.CustomerDutyService;
import com.vns.healthcare.service.CustomerDutyRosterPdfService;
import com.vns.healthcare.service.CustomerReportService;
import com.vns.healthcare.service.PatientAttendanceExportService;
import com.vns.healthcare.service.CustomerService;
import com.vns.healthcare.service.EmployeeService;
import com.vns.healthcare.service.FileStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Controller
@RequestMapping("/customers")
public class CustomerController {

    private static final Logger log = LoggerFactory.getLogger(CustomerController.class);

    private final CustomerService customerService;
    private final EmployeeService employeeService;
    private final CustomerDutyService dutyService;
    private final com.vns.healthcare.service.AttendanceService attendanceService;
    private static final long SUGGESTION_CACHE_TTL_MS = 5000L;

    private final CustomerReportService reportService;
    private final FileStorageService fileStorageService;
    private final BusinessBankAccountRepository businessBankAccountRepository;
    private final CustomerInvoiceRepository customerInvoiceRepository;
    private final AppSequenceRepository appSequenceRepository;
    private final CustomerChargeStatusService chargeStatusService;
    private final PatientAttendanceExportService patientAttendanceExportService;
    private final CustomerDutyRosterPdfService customerDutyRosterPdfService;
    private final com.vns.healthcare.security.UserActivityService userActivityService;
    private final com.vns.healthcare.repository.VendorRepository vendorRepository;
    private final Map<String, SuggestionCacheEntry> suggestionCache = new ConcurrentHashMap<String, SuggestionCacheEntry>();

    public CustomerController(CustomerService customerService,
                              EmployeeService employeeService,
                              CustomerDutyService dutyService,
                              com.vns.healthcare.service.AttendanceService attendanceService,
                              CustomerReportService reportService,
                              FileStorageService fileStorageService,
                              BusinessBankAccountRepository businessBankAccountRepository,
                              CustomerInvoiceRepository customerInvoiceRepository,
                              AppSequenceRepository appSequenceRepository,
                              CustomerChargeStatusService chargeStatusService,
                              PatientAttendanceExportService patientAttendanceExportService,
                              CustomerDutyRosterPdfService customerDutyRosterPdfService,
                              com.vns.healthcare.security.UserActivityService userActivityService,
                              com.vns.healthcare.repository.VendorRepository vendorRepository) {
        this.customerService = customerService;
        this.employeeService = employeeService;
        this.dutyService = dutyService;
        this.attendanceService = attendanceService;
        this.reportService = reportService;
        this.fileStorageService = fileStorageService;
        this.businessBankAccountRepository = businessBankAccountRepository;
        this.customerInvoiceRepository = customerInvoiceRepository;
        this.appSequenceRepository = appSequenceRepository;
        this.chargeStatusService = chargeStatusService;
        this.patientAttendanceExportService = patientAttendanceExportService;
        this.customerDutyRosterPdfService = customerDutyRosterPdfService;
        this.userActivityService = userActivityService;
        this.vendorRepository = vendorRepository;
    }

    @GetMapping("/suggestions")
    @ResponseBody
    public List<String> suggestions(@RequestParam(value = "q", required = false) String query,
                                  @RequestParam(value = "limit", required = false, defaultValue = "10") int limit) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        int maxLimit = Math.max(1, Math.min(limit, 20));
        String cacheKey = (q + "|" + maxLimit).toLowerCase();
        long now = System.currentTimeMillis();
        SuggestionCacheEntry cached = suggestionCache.get(cacheKey);
        if (cached != null && now - cached.cachedAt < SUGGESTION_CACHE_TTL_MS) {
            return cached.values;
        }

        List<String> result = customerService.search(q, PageRequest.of(0, Math.max(1, Math.min(maxLimit, 20)), Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent()
                .stream()
                .flatMap(c -> java.util.stream.Stream.of(
                       c.getPatientName(),
                       c.getMobileNo(),
                       c.getCustCode(),
                       c.getAssignedEmployee() != null ? c.getAssignedEmployee().getFullName() : null,
                       c.getAssignedEmployee() != null ? c.getAssignedEmployee().getEmpCode() : null))
                .filter(v -> v != null && !v.trim().isEmpty())
                .distinct()
                .sorted()
                .limit(maxLimit)
                .collect(java.util.stream.Collectors.toList());
        suggestionCache.put(cacheKey, new SuggestionCacheEntry(result, now));
        return result;
    }

    @GetMapping
    public String list(@RequestParam(value = "q", required = false) String query,
                       @RequestParam(value = "status", required = false) String status,
                       @RequestParam(value = "sort", required = false, defaultValue = "custCode") String sort,
                       @RequestParam(value = "dir", required = false, defaultValue = "asc") String dir,
                       @RequestParam(value = "page", required = false, defaultValue = "0") int page,
                       @RequestParam(value = "size", required = false, defaultValue = "10") int size,
                       Model model) {
        log.info("Listing customers with query [{}], status [{}], sort [{}], dir [{}], page [{}], size [{}]", query, status, sort, dir, page, size);
        LocalDate today = LocalDate.now();
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String normalizedSort = normalizeSortField(sort);
        Sort.Direction sortDirection = "desc".equalsIgnoreCase(dir) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(sortDirection, normalizedSort));

        Page<Customer> customerPage;
        if (status != null && !status.trim().isEmpty()) {
            CustomerStatus normalizedStatus = CustomerStatus.valueOf(status.trim().toUpperCase());
            if (query != null && !query.trim().isEmpty()) {
                customerPage = customerService.searchByStatus(query.trim(), normalizedStatus, pageable);
            } else {
                customerPage = customerService.findByStatus(normalizedStatus, pageable);
            }
        } else if (query != null && !query.trim().isEmpty()) {
            customerPage = customerService.search(query.trim(), pageable);
        } else {
            customerPage = customerService.listPage(pageable);
        }

        java.util.Map<Long, com.vns.healthcare.entity.Employee> currentAssignedEmployees = new java.util.LinkedHashMap<Long, com.vns.healthcare.entity.Employee>();
        for (Customer customer : customerPage.getContent()) {
            if (!customer.isClosed()) {
                dutyService.continueFromLatestRow(customer);
            }
            com.vns.healthcare.entity.Employee currentStaff = dutyService.resolveCurrentAssignedEmployee(customer);
            if (currentStaff != null) {
                currentAssignedEmployees.put(customer.getId(), currentStaff);
            }
        }

        java.util.List<String> customerSuggestions = java.util.Collections.emptyList();
        if (query != null && !query.trim().isEmpty()) {
            customerSuggestions = customerService.search(query.trim(), PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent().stream()
                    .flatMap(c -> java.util.stream.Stream.of(
                           c.getPatientName(),
                           c.getMobileNo(),
                           c.getCustCode(),
                           c.getAssignedEmployee() != null ? c.getAssignedEmployee().getFullName() : null,
                           c.getAssignedEmployee() != null ? c.getAssignedEmployee().getEmpCode() : null))
                    .distinct()
                    .filter(v -> v != null && !v.trim().isEmpty())
                    .sorted()
                    .collect(java.util.stream.Collectors.toList());
        }

        model.addAttribute("page", "customers");
        model.addAttribute("customers", customerPage.getContent());
        model.addAttribute("currentAssignedEmployees", currentAssignedEmployees);
        model.addAttribute("pagination", customerPage);
        model.addAttribute("filteredRecordCount", customerPage.getTotalElements());
        model.addAttribute("filterSummary", buildFilterSummary(query, status));
        model.addAttribute("currentPage", safePage);
        model.addAttribute("pageSize", safeSize);
        model.addAttribute("q", query == null ? "" : query);
        model.addAttribute("status", status == null ? "" : status);
        model.addAttribute("sort", normalizedSort);
        model.addAttribute("dir", sortDirection.name().toLowerCase());
        model.addAttribute("statuses", CustomerStatus.values());
        model.addAttribute("reportFrom", today.withDayOfMonth(1));
        model.addAttribute("reportTo", today);
        model.addAttribute("customerSuggestions", customerSuggestions);
        return "customers/list";
    }

    private String buildFilterSummary(String query, String status) {
        if (status != null && !status.trim().isEmpty()) {
            return formatFilterLabel(status) + " records";
        }
        if (query != null && !query.trim().isEmpty()) {
            return "Search results";
        }
        return "Total records";
    }

    private String formatFilterLabel(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "Total";
        }
        String normalized = value.trim().replace('_', ' ');
        String[] parts = normalized.split("\\s+");
        StringBuilder formatted = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (formatted.length() > 0) {
                formatted.append(' ');
            }
            formatted.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1).toLowerCase());
        }
        return formatted.length() == 0 ? "Total" : formatted.toString();
    }

    private String normalizeSortField(String sort) {
        if (sort == null || sort.trim().isEmpty()) {
            return "custCode";
        }
        switch (sort) {
            case "fullName":
            case "patientName":
                return "patientName";
            case "serviceStartDate":
                return "serviceStartDate";
            case "charges":
                return "charges";
            case "status":
                return "status";
            case "billedAmount":
                return "billedAmount";
            case "assignedEmployee":
                return "assignedEmployee.fullName";
            case "createdAt":
                return "createdAt";
            case "custCode":
            default:
                return "custCode";
        }
    }

    private static class SuggestionCacheEntry {
        private final List<String> values;
        private final long cachedAt;

        private SuggestionCacheEntry(List<String> values, long cachedAt) {
            this.values = values == null ? java.util.Collections.emptyList() : new ArrayList<String>(values);
            this.cachedAt = cachedAt;
        }
    }

    private List<Customer> sortCustomers(List<Customer> customers, String sort, String dir) {
        Comparator<Customer> comparator = comparatorForCustomer(sort);
        if ("desc".equalsIgnoreCase(dir)) {
            comparator = comparator.reversed();
        }
        customers.sort(comparator);
        return customers;
    }

    private Comparator<Customer> comparatorForCustomer(String sort) {
        if (sort == null || sort.trim().isEmpty()) {
            sort = "custCode";
        }
        switch (sort) {
            case "fullName":
            case "patientName":
                return Comparator.comparing(c -> c.getPatientName() == null ? "" : c.getPatientName(), Comparator.nullsLast(String::compareToIgnoreCase));
            case "serviceStartDate":
                return Comparator.comparing(Customer::getServiceStartDate, Comparator.nullsLast(java.time.LocalDate::compareTo));
            case "charges":
                return Comparator.comparing(Customer::getCharges, Comparator.nullsLast(BigDecimal::compareTo));
            case "status":
                return Comparator.comparing(c -> c.getStatus() == null ? "" : c.getStatus().name(), Comparator.nullsLast(String::compareToIgnoreCase));
            case "billedAmount":
                return Comparator.comparing(Customer::getBilledAmount, Comparator.nullsLast(BigDecimal::compareTo));
            case "assignedEmployee":
                return Comparator.comparing(c -> c.getAssignedEmployee() == null ? "" : c.getAssignedEmployee().getFullName(), Comparator.nullsLast(String::compareToIgnoreCase));
            case "custCode":
            default:
                return Comparator.comparing(Customer::getCustCode, Comparator.nullsLast(String::compareToIgnoreCase));
        }
    }

    @PreAuthorize("hasAuthority('customers:read') or hasAuthority('customers:write') or hasRole('ADMIN')")
    @GetMapping("/attendance")
    public String patientAttendance(@RequestParam(value = "date", required = false)
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                    Model model) {
        LocalDate monthStart = (date == null ? LocalDate.now() : date).withDayOfMonth(1);
        LocalDate monthEnd = monthStart.withDayOfMonth(monthStart.lengthOfMonth());

        Page<Customer> customerPage = customerService.listPage(PageRequest.of(0, 1000, Sort.by(Sort.Direction.ASC, "custCode")));
        List<Customer> customers = new ArrayList<Customer>();
        for (Customer customer : customerPage.getContent()) {
            if (customer != null && !customer.isClosed()) {
                customers.add(customer);
            }
        }
        customers.sort(comparatorForCustomer("custCode"));

        Map<String, CustomerDuty> dutiesByKey = dutyService.indexInRange(monthStart, monthEnd);
        Map<Long, Map<String, com.vns.healthcare.entity.Attendance>> attendanceByEmployee = attendanceService.monthlyRoster(monthStart);
        List<LocalDate> monthDays = dutyService.daysInRange(monthStart, monthEnd);

        LocalDate currentDay = LocalDate.now();
        int presentCount = 0;
        int holdCount = 0;
        if (!monthStart.isAfter(currentDay) && !monthEnd.isBefore(currentDay)) {
            for (Customer customer : customers) {
                CustomerDuty duty = dutiesByKey.get(customer.getId() + "|" + currentDay.toString());
                if (duty == null) continue;
                if (duty.isHold()) {
                    holdCount++;
                } else if (duty.getEmployee() != null) {
                    presentCount++;
                }
            }
        }

        model.addAttribute("page", "customers");
        model.addAttribute("presentCount", presentCount);
        model.addAttribute("holdCount", holdCount);
        model.addAttribute("currentDay", currentDay);
        model.addAttribute("date", monthStart);
        model.addAttribute("monthDays", monthDays);
        model.addAttribute("customers", customers);
        model.addAttribute("dutiesByKey", dutiesByKey);
        model.addAttribute("attendanceByEmployee", attendanceByEmployee);
        model.addAttribute("previousMonth", monthStart.minusMonths(1));
        model.addAttribute("nextMonth", monthStart.plusMonths(1));
        return "customers/attendance";
    }

    @PreAuthorize("hasAuthority('customers:read') or hasAuthority('customers:write') or hasRole('ADMIN')")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    @GetMapping("/attendance/download")
    public ResponseEntity<byte[]> downloadPatientAttendance(@RequestParam(value = "date", required = false)
                                                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate monthStart = (date == null ? LocalDate.now() : date).withDayOfMonth(1);
        LocalDate monthEnd = monthStart.withDayOfMonth(monthStart.lengthOfMonth());
        Page<Customer> customerPage = customerService.listPage(
                PageRequest.of(0, 1000, Sort.by(Sort.Direction.ASC, "custCode")));
        List<Customer> customers = new ArrayList<Customer>();
        for (Customer customer : customerPage.getContent()) {
            if (customer != null && !customer.isClosed()) {
                customers.add(customer);
            }
        }
        customers.sort(comparatorForCustomer("custCode"));

        Map<String, CustomerDuty> dutiesByKey = dutyService.indexInRange(monthStart, monthEnd);
        Map<Long, Map<String, com.vns.healthcare.entity.Attendance>> attendanceByEmployee =
                attendanceService.monthlyRoster(monthStart);
        List<LocalDate> monthDays = dutyService.daysInRange(monthStart, monthEnd);
        byte[] excel = patientAttendanceExportService.buildExcel(
                customers, monthDays, dutiesByKey, attendanceByEmployee);
        String filename = "VNS-patient-attendance-" + monthStart.getYear() + "-"
                + String.format("%02d", monthStart.getMonthValue()) + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excel);
    }

    @GetMapping("/report")
    public ResponseEntity<byte[]> report(
            @RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (to == null) {
            to = LocalDate.now();
        }
        if (from == null) {
            from = to.withDayOfMonth(1);
        }
        log.info("Generating customer report from [{}] to [{}]", from, to);
        byte[] excel = reportService.buildExcel(from, to);
        String filename = "VNS-customer-charges-" + from + "-to-" + to + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excel);
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("page", "customers");
        model.addAttribute("form", new CustomerForm());
        model.addAttribute("mode", "create");
        model.addAttribute("staff", employeeService.activeCareStaffAvailable(null));
        model.addAttribute("vendors", vendorRepository.findAll());
        model.addAttribute("statuses", CustomerStatus.values());
        return "customers/form";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping
    public String create(@Valid @ModelAttribute("form") CustomerForm form,
                         BindingResult bindingResult,
                         @RequestParam(value = "documents", required = false) MultipartFile[] documents,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            log.warn("Customer create validation failed for form [{}]", form.getPatientName());
            model.addAttribute("page", "customers");
            model.addAttribute("mode", "create");
            model.addAttribute("staff", employeeService.activeCareStaffAvailable(null));
            model.addAttribute("statuses", CustomerStatus.values());
            return "customers/form";
        }
        try {
            Customer saved = customerService.create(form, documents);
            dutyService.syncEmployeeAssignment(saved, saved.getAssignedEmployee());
            userActivityService.logCurrentUser("CREATE", "CUSTOMER", saved.getId(),
                    "Created customer " + saved.getCustCode() + " - " + saved.getPatientName());
            log.info("Created customer [{}] with code [{}]", form.getPatientName(), saved.getCustCode());
            redirectAttributes.addFlashAttribute("success", "Lead " + saved.getCustCode() + " created.");
            return "redirect:/customers/" + saved.getId();
        } catch (BusinessException ex) {
            log.error("Failed to create customer [{}]", form.getPatientName(), ex);
            model.addAttribute("page", "customers");
            model.addAttribute("mode", "create");
            model.addAttribute("staff", employeeService.activeCareStaffAvailable(null));
            model.addAttribute("statuses", CustomerStatus.values());
            model.addAttribute("error", ex.getMessage());
            return "customers/form";
        }
    }

    @GetMapping("/{id:\\d+}")
    public String detail(@PathVariable Long id,
                         @RequestParam(value = "month", required = false) String month,
                         @RequestParam(value = "chargeYear", required = false) Integer chargeYear,
                         Model model) {
        Customer customer = customerService.get(id);
        if (!customer.isArchived()) {
            customer.setAssignedEmployee(dutyService.resolveCurrentAssignedEmployee(customer));
            dutyService.continueFromLatestRow(customer);
        }
        YearMonth yearMonth = parseMonth(month);
        int selectedChargeYear = chargeYear == null ? YearMonth.now().getYear() : chargeYear;
        LocalDate from = yearMonth.atDay(1);
        LocalDate to = yearMonth.atEndOfMonth();
        Map<LocalDate, CustomerDuty> dutyMap = new LinkedHashMap<LocalDate, CustomerDuty>();
        for (CustomerDuty duty : dutyService.list(id, from, to)) {
            dutyMap.put(duty.getDutyDate(), duty);
        }
        List<DutyDayView> dayRows = new ArrayList<DutyDayView>();
        for (LocalDate day : dutyService.daysInRange(from, to)) {
            dayRows.add(new DutyDayView(day, dutyMap.get(day)));
        }
        LocalDate billTo = customer.isClosed() && customer.getServiceClosedDate() != null
                ? customer.getServiceClosedDate()
                : LocalDate.now();
        LocalDate billFrom = resolveOpenChargesStart(customer, billTo);
        BigDecimal runningTotal = dutyService.calculateCharges(customer, billFrom, billTo);
        int serviceDays = dutyService.countBillableDays(customer, billFrom, billTo);
        BigDecimal invoiceDailyRate = customer.getCharges() == null ? BigDecimal.ZERO : customer.getCharges();

        model.addAttribute("page", "customers");
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("customer", customer);
        model.addAttribute("customerWritable",
                Boolean.TRUE.equals(model.getAttribute("canWriteCustomers")) && !customer.isArchived());
        model.addAttribute("archivedCustomer", customer.isArchived());
        String customerTypeLabel = "Individual";
        if ("VENDOR".equals(customer.getCustomerType()) && customer.getVendor() != null
                && customer.getVendor().getVendorName() != null) {
            customerTypeLabel = customer.getVendor().getVendorName();
        }
        model.addAttribute("customerTypeLabel", customerTypeLabel);
        model.addAttribute("staff", employeeService.activeCareStaffAvailable(customer.getId()));
        model.addAttribute("month", yearMonth.toString());
        model.addAttribute("monthLabel", yearMonth);
        model.addAttribute("dayRows", dayRows);
        model.addAttribute("runningTotal", runningTotal);
        model.addAttribute("billFrom", billFrom);
        model.addAttribute("billTo", billTo);
        model.addAttribute("serviceDays", serviceDays);
        model.addAttribute("invoiceDailyRate", invoiceDailyRate);
        model.addAttribute("bankAccounts", businessBankAccountRepository.findAll());
        model.addAttribute("customerInvoices", customerInvoiceRepository.findByCustomerOrderByFromDateDesc(customer));
        model.addAttribute("chargeStatusYear", selectedChargeYear);
        java.util.List<CustomerChargeMonthView> chargeStatusMonths = chargeStatusService.monthsForCustomer(customer, selectedChargeYear);
        YearMonth chargesThisMonth = YearMonth.from(billTo);
        if (selectedChargeYear == chargesThisMonth.getYear()) {
            for (CustomerChargeMonthView monthView : chargeStatusMonths) {
                if (monthView.getMonth().equals(chargesThisMonth)) {
                    monthView.setTotalAmount(runningTotal);
                    break;
                }
            }
        }
        model.addAttribute("chargeStatusMonths", chargeStatusMonths);
        model.addAttribute("chargeStatuses", com.vns.healthcare.domain.ChargePayStatus.values());
        model.addAttribute("chargeStatusPrevYear", selectedChargeYear - 1);
        model.addAttribute("chargeStatusNextYear", selectedChargeYear + 1);
        return "customers/detail";
    }

    @PreAuthorize("hasAuthority('customers:read') or hasAuthority('customers:write') or hasRole('ADMIN')")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    @GetMapping("/{id:\\d+}/duty-roster.pdf")
    public ResponseEntity<byte[]> downloadDutyRosterPdf(@PathVariable Long id,
                                                         @RequestParam(value = "month", required = false) String month) {
        Customer customer = customerService.get(id);
        YearMonth yearMonth = parseMonth(month);
        LocalDate from = yearMonth.atDay(1);
        LocalDate to = yearMonth.atEndOfMonth();
        byte[] pdf = customerDutyRosterPdfService.generate(customer, yearMonth, dutyService.list(id, from, to));
        String customerCode = customer.getCustCode() == null
                ? String.valueOf(id)
                : customer.getCustCode().replaceAll("[^A-Za-z0-9_-]", "_");
        String filename = "duty-roster-" + customerCode + "-" + yearMonth + ".pdf";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    private LocalDate resolveOpenChargesStart(Customer customer, LocalDate billTo) {
        YearMonth current = YearMonth.from(billTo);
        YearMonth startMonth = customer.getServiceStartDate() == null
                ? current
                : YearMonth.from(customer.getServiceStartDate());
        YearMonth cursor = current;
        while (!cursor.isBefore(startMonth)) {
            for (CustomerChargeMonthView monthView : chargeStatusService.monthsForCustomer(customer, cursor.getYear())) {
                if (!monthView.getMonth().equals(cursor)) {
                    continue;
                }
                if (monthView.getStatus() != null && monthView.getStatus() != com.vns.healthcare.domain.ChargePayStatus.PAID) {
                    return cursor.atDay(1);
                }
                break;
            }
            cursor = cursor.minusMonths(1);
        }
        return current.atDay(1);
    }

    @GetMapping("/{id:\\d+}/invoices/{invoiceId:\\d+}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getInvoice(@PathVariable Long id,
                                                         @PathVariable Long invoiceId) {
        try {
            Customer customer = customerService.get(id);
            CustomerInvoice invoice = customerInvoiceRepository.findById(invoiceId)
                    .orElseThrow(() -> new BusinessException("Invoice not found"));
            if (!invoice.getCustomer().getId().equals(customer.getId())) {
                throw new BusinessException("Invoice does not belong to this customer");
            }
            List<Object> rows = new ArrayList<Object>();
            if (invoice.getBreakdown() != null && !invoice.getBreakdown().trim().isEmpty()) {
                rows = new ObjectMapper().readValue(invoice.getBreakdown(), List.class);
            }
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("id", invoice.getId());
            result.put("invoiceNumber", invoice.getInvoiceNumber());
            result.put("fromDate", invoice.getFromDate() == null ? "" : invoice.getFromDate().toString());
            result.put("toDate", invoice.getToDate() == null ? "" : invoice.getToDate().toString());
            result.put("totalAmount", invoice.getTotalAmount() == null ? 0 : invoice.getTotalAmount());
            result.put("discountAmount", invoice.getDiscountAmount() == null ? 0 : invoice.getDiscountAmount());
            result.put("advanceAmount", invoice.getAdvanceAmount() == null ? 0 : invoice.getAdvanceAmount());
            result.put("netAmount", invoice.getNetAmount() == null ? 0 : invoice.getNetAmount());
            result.put("rows", rows);
            result.put("bankAccountId", invoice.getBankAccountId());
            if (invoice.getBankAccountId() != null && (invoice.getBankAccountName() == null || invoice.getBankName() == null || invoice.getBankAccountNo() == null || invoice.getIfscCode() == null || invoice.getGpayPhonepe() == null)) {
                businessBankAccountRepository.findById(invoice.getBankAccountId()).ifPresent(account -> {
                    if (invoice.getBankAccountName() == null) {
                        invoice.setBankAccountName(account.getAccountName());
                    }
                    if (invoice.getBankName() == null) {
                        invoice.setBankName(account.getBankName());
                    }
                    if (invoice.getBankAccountNo() == null) {
                        invoice.setBankAccountNo(account.getAccountNo());
                    }
                    if (invoice.getIfscCode() == null) {
                        invoice.setIfscCode(account.getIfscCode());
                    }
                    if (invoice.getGpayPhonepe() == null) {
                        invoice.setGpayPhonepe(account.getGpayPhonepe());
                    }
                });
            }
            result.put("bankAccountName", invoice.getBankAccountName());
            result.put("bankName", invoice.getBankName());
            result.put("bankAccountNo", invoice.getBankAccountNo());
            result.put("ifscCode", invoice.getIfscCode());
            result.put("gpayPhonepe", invoice.getGpayPhonepe());
            result.put("gpayQrImageUrl", invoice.getBankAccountId() != null ? "/admin/bank-accounts/" + invoice.getBankAccountId() + "/qr" : "");
            return ResponseEntity.ok(result);
        } catch (BusinessException ex) {
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("success", false);
            result.put("message", ex.getMessage());
            return ResponseEntity.badRequest().body(result);
        } catch (Exception ex) {
            log.error("Failed to load invoice [{}] for customer [{}]", invoiceId, id, ex);
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("success", false);
            result.put("message", "Could not load invoice.");
            return ResponseEntity.badRequest().body(result);
        }
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @DeleteMapping("/{id:\\d+}/invoices/{invoiceId:\\d+}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> deleteInvoice(@PathVariable Long id,
                                                           @PathVariable Long invoiceId) {
        try {
            Customer customer = customerService.get(id);
            CustomerInvoice invoice = customerInvoiceRepository.findById(invoiceId)
                    .orElseThrow(() -> new BusinessException("Invoice not found"));
            if (!invoice.getCustomer().getId().equals(customer.getId())) {
                throw new BusinessException("Invoice does not belong to this customer");
            }
            customerInvoiceRepository.delete(invoice);
            userActivityService.logCurrentUser("DELETE", "CUSTOMER_INVOICE", invoiceId,
                    "Deleted invoice " + invoice.getInvoiceNumber() + " for customer " + customer.getCustCode());
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("success", true);
            result.put("message", "Invoice deleted successfully.");
            return ResponseEntity.ok(result);
        } catch (BusinessException ex) {
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("success", false);
            result.put("message", ex.getMessage());
            return ResponseEntity.badRequest().body(result);
        } catch (Exception ex) {
            log.error("Failed to delete invoice [{}] for customer [{}]", invoiceId, id, ex);
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("success", false);
            result.put("message", "Could not delete invoice.");
            return ResponseEntity.badRequest().body(result);
        }
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id:\\d+}/invoices")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> saveInvoice(@PathVariable Long id,
                                                           @RequestBody Map<String, Object> payload) {
        try {
            Customer customer = customerService.get(id);
           String invoiceIdValue = safeString(payload.get("invoiceId"));
           String invoiceNumber = safeString(payload.get("invoiceNumber"));
           String fromDateString = safeString(payload.get("fromDate"));
           String toDateString = safeString(payload.get("toDate"));
           BigDecimal totalAmount = parseBigDecimal(payload.get("totalAmount"));
           BigDecimal discountAmount = parseBigDecimal(payload.get("discountAmount"));
           BigDecimal netAmount = parseBigDecimal(payload.get("netAmount"));
           boolean applyAdvance = "true".equalsIgnoreCase(String.valueOf(payload.getOrDefault("applyAdvance", false))) || Boolean.TRUE.equals(payload.get("applyAdvance"));
           BigDecimal advanceAmount = parseBigDecimal(payload.get("advanceAmount"));
           String breakdown = new ObjectMapper().writeValueAsString(payload.get("rows"));
           LocalDate fromDate = LocalDate.parse(fromDateString);
           LocalDate toDate = LocalDate.parse(toDateString);

           CustomerInvoice invoice;
           if (!invoiceIdValue.isEmpty()) {
               invoice = customerInvoiceRepository.findById(Long.valueOf(invoiceIdValue))
                       .orElseThrow(() -> new BusinessException("Invoice not found"));
               if (!invoice.getCustomer().getId().equals(customer.getId())) {
                   throw new BusinessException("Invoice does not belong to this customer");
               }
           } else {
               invoice = new CustomerInvoice();
               invoice.setCustomer(customer);
           }
           BigDecimal advanceDeduction = BigDecimal.ZERO;
           if (applyAdvance) {
               BigDecimal availableAdvance = customer.getAdvancePayment() == null ? BigDecimal.ZERO : customer.getAdvancePayment();
               advanceDeduction = advanceAmount.max(BigDecimal.ZERO).min(availableAdvance);
               if (advanceDeduction.compareTo(BigDecimal.ZERO) > 0) {
                   customer = customerService.applyAdvancePayment(id, advanceDeduction);
               }
               netAmount = totalAmount.subtract(discountAmount).subtract(advanceDeduction).max(BigDecimal.ZERO);
           } else {
               netAmount = totalAmount.subtract(discountAmount).max(BigDecimal.ZERO);
           }
           invoice.setInvoiceNumber(invoiceNumber.isEmpty() ? (invoice.getInvoiceNumber() == null ? buildInvoiceNumber(customer, toDate) : invoice.getInvoiceNumber()) : invoiceNumber);
           invoice.setFromDate(fromDate);
           invoice.setToDate(toDate);
           invoice.setInvoiceMonth(toDate.getMonthValue());
           invoice.setInvoiceYear(toDate.getYear());
           invoice.setTotalAmount(totalAmount);
           invoice.setDiscountAmount(discountAmount);
           invoice.setAdvanceAmount(advanceDeduction);
           invoice.setNetAmount(netAmount);
           invoice.setBreakdown(breakdown);

           Object accountId = payload.get("accountId");
           if (accountId != null && !accountId.toString().trim().isEmpty()) {
               try {
                   invoice.setBankAccountId(Long.valueOf(accountId.toString()));
               } catch (NumberFormatException ignore) {
                   // ignore invalid numeric account id
               }
           }
           invoice.setBankAccountName(safeString(payload.get("accountName")));
           invoice.setBankName(safeString(payload.get("bankName")));
           invoice.setBankAccountNo(safeString(payload.get("accountNo")));
           invoice.setIfscCode(safeString(payload.get("ifscCode")));
           invoice.setGpayPhonepe(safeString(payload.get("gpayPhonepe")));

           CustomerInvoice saved = customerInvoiceRepository.save(invoice);
           userActivityService.logCurrentUser("UPDATE", "CUSTOMER_INVOICE", saved.getId(),
                   "Saved invoice " + saved.getInvoiceNumber() + " for customer " + customer.getCustCode());
           Map<String, Object> result = new LinkedHashMap<String, Object>();
           result.put("success", true);
           result.put("message", "Invoice saved successfully.");
           result.put("invoiceId", saved.getId());
           result.put("invoiceNumber", saved.getInvoiceNumber());
           result.put("discountAmount", saved.getDiscountAmount() == null ? 0 : saved.getDiscountAmount());
           result.put("advanceAmount", saved.getAdvanceAmount() == null ? 0 : saved.getAdvanceAmount());
           result.put("netAmount", saved.getNetAmount() == null ? 0 : saved.getNetAmount());
           return ResponseEntity.ok(result);
        } catch (Exception ex) {
            log.error("Failed to save invoice for customer [{}]", id, ex);
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("success", false);
            result.put("message", ex.getMessage());
            return ResponseEntity.badRequest().body(result);
        }
    }

    private String buildInvoiceNumber(Customer customer, LocalDate toDate) {
        int currentYear = toDate.getYear();
        int nextYear = currentYear + 1;
        String yearLabel = currentYear + "-" + nextYear;
        String seqName = "INVOICE_" + currentYear;
        AppSequence sequence = appSequenceRepository.findById(seqName).orElse(null);
        if (sequence == null) {
            sequence = new AppSequence();
            sequence.setName(seqName);
            sequence.setNextValue(1);
        }
        long value = sequence.getNextValue();
        sequence.setNextValue(value + 1);
        appSequenceRepository.save(sequence);
        return "vns/" + yearLabel + "/" + String.format("%03d", value);
    }

    private BigDecimal parseBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof Number) {
            return BigDecimal.valueOf(((Number) value).doubleValue());
        }
        String raw = value.toString().trim();
        if (raw.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(raw);
    }

    private String safeString(Object value) {
        if (value == null) {
            return "";
        }
        return value.toString();
    }

    private CustomerStatus[] editableStatuses() {
        return new CustomerStatus[]{CustomerStatus.ACTIVE, CustomerStatus.CLOSED};
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @GetMapping("/{id:\\d+}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        Customer customer = customerService.get(id);
        if (customer.isArchived() || customer.isClosed()) {
            redirectAttributes.addFlashAttribute("error",
                    customer.isArchived() ? "Archived patients cannot be edited." : "Closed services cannot be edited.");
            return "redirect:/customers/" + id;
        }
        model.addAttribute("page", "customers");
        model.addAttribute("form", toForm(customer));
        model.addAttribute("mode", "edit");
        model.addAttribute("customerId", id);
        model.addAttribute("custCode", customer.getCustCode());
        model.addAttribute("staff", employeeService.activeCareStaff());
        model.addAttribute("vendors", vendorRepository.findAll());
        model.addAttribute("statuses", editableStatuses());
        return "customers/form";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id:\\d+}")
    public String update(@PathVariable Long id,
                         @Valid @ModelAttribute("form") CustomerForm form,
                         BindingResult bindingResult,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("page", "customers");
            model.addAttribute("mode", "edit");
            model.addAttribute("customerId", id);
            model.addAttribute("staff", employeeService.activeStaff());
            model.addAttribute("statuses", editableStatuses());
            return "customers/form";
        }
        try {
            customerService.update(id, form);
            redirectAttributes.addFlashAttribute("success", "Customer details updated.");
            return "redirect:/customers/" + id;
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/customers/" + id;
        }
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id:\\d+}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        customerService.delete(id);
        redirectAttributes.addFlashAttribute("success", "Patient archived. Related history has been preserved.");
        return "redirect:/customers";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id:\\d+}/assign")
    public String assign(@PathVariable Long id,
                         @RequestParam(required = false) Long employeeId,
                         RedirectAttributes redirectAttributes) {
        log.info("Assigning employee [{}] to customer [{}]", employeeId, id);
        try {
            customerService.assignEmployee(id, employeeId);
            Customer customer = customerService.get(id);
            if (employeeId == null) {
                dutyService.releaseEmployeeAssignment(customer);
            } else {
                dutyService.syncEmployeeAssignment(customer, customer.getAssignedEmployee());
            }
            redirectAttributes.addFlashAttribute("success", "Staff assignment updated.");
        } catch (BusinessException ex) {
            log.error("Failed to assign employee [{}] to customer [{}]", employeeId, id, ex);
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/customers/" + id;
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id:\\d+}/charge-status")
    public Object saveChargeStatus(@PathVariable Long id,
                                  @RequestParam int year,
                                  @RequestParam int month,
                                  @RequestParam(value = "status", required = false) com.vns.healthcare.domain.ChargePayStatus status,
                                  @RequestParam(value = "chargeYear", required = false) Integer chargeYear,
                                  @RequestParam(value = "tab", required = false) String tab,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paidOn,
                                  @RequestParam(required = false) BigDecimal receivedAmount,
                                  @RequestParam(required = false) String remarks,
                                  RedirectAttributes redirectAttributes,
                                  jakarta.servlet.http.HttpServletRequest request) {
        boolean ajax = "XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))
                || (request.getHeader("Accept") != null && request.getHeader("Accept").contains("application/json"));
        try {
            if (status == null) {
                redirectAttributes.addFlashAttribute("error", "Please select a charge status before saving.");
                if (ajax) return ResponseEntity.badRequest().body(java.util.Map.of("success", false, "message", "Please select a charge status before saving."));
                return "redirect:/customers/" + id + "?tab=" + (tab == null || tab.isBlank() ? "charges-tab" : tab);
            }
            if (status == com.vns.healthcare.domain.ChargePayStatus.PAID && paidOn == null) {
                redirectAttributes.addFlashAttribute("error", "Please select Paid on date before saving a Paid status.");
                if (ajax) return ResponseEntity.badRequest().body(java.util.Map.of("success", false, "message", "Please select Paid on date before saving a Paid status."));
                return "redirect:/customers/" + id + "?chargeYear=" + (chargeYear != null ? chargeYear : year) + "&tab=" + (tab == null || tab.isBlank() ? "charges-tab" : tab);
            }
            chargeStatusService.save(id, year, month, status, paidOn, receivedAmount, remarks);
            redirectAttributes.addFlashAttribute("success", "Charge status saved.");
            if (ajax) return ResponseEntity.ok(java.util.Map.of("success", true, "message", "Charge status saved."));
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            if (ajax) return ResponseEntity.badRequest().body(java.util.Map.of("success", false, "message", ex.getMessage()));
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", "Unable to save charge status. Please try again.");
            if (ajax) return ResponseEntity.status(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(java.util.Map.of("success", false, "message", "Unable to save charge status. Please try again."));
        }
        Integer redirectYear = chargeYear != null ? chargeYear : year;
        StringBuilder redirect = new StringBuilder("redirect:/customers/").append(id)
                .append("?chargeYear=").append(redirectYear)
                .append("&tab=").append(tab == null || tab.isBlank() ? "charges-tab" : tab);
        return redirect.toString();
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id:\\d+}/duties")
    public Object applyDuty(@PathVariable Long id,
                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                            @RequestParam(required = false) Long employeeId,
                            @RequestParam(value = "hold", required = false) boolean hold,
                            RedirectAttributes redirectAttributes,
                            jakarta.servlet.http.HttpServletRequest request) {
        try {
            dutyService.applyRange(id, from, to, employeeId, hold);
            redirectAttributes.addFlashAttribute("success",
                    hold ? "Hold saved for the selected days." : "Employee assigned for the selected days.");
            boolean ajax = "XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))
                    || (request.getHeader("Accept") != null && request.getHeader("Accept").contains("application/json"));
            if (ajax) {
                java.util.Map<String, Object> result = new java.util.LinkedHashMap<String, Object>();
                result.put("success", true);
                result.put("message", hold ? "Hold saved for the selected days." : "Employee assigned for the selected days.");
                result.put("from", from.toString());
                result.put("to", to.toString());
                return ResponseEntity.ok(result);
            }
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            boolean ajax = "XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))
                    || (request.getHeader("Accept") != null && request.getHeader("Accept").contains("application/json"));
            if (ajax) {
                return ResponseEntity.badRequest().body(java.util.Map.of("success", false, "message", ex.getMessage()));
            }
        }
        String month = from == null ? "" : from.getYear() + "-" + String.format("%02d", from.getMonthValue());
        StringBuilder redirect = new StringBuilder("redirect:/customers/").append(id);
        if (month.isEmpty()) {
            redirect.append("?tab=duty-tab");
        } else {
            redirect.append("?month=").append(month).append("&tab=duty-tab");
        }
        return redirect.toString();
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id:\\d+}/close")
    public String close(@PathVariable Long id,
                        @RequestParam("closeDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate closeDate,
                        RedirectAttributes redirectAttributes) {
        try {
            Customer closed = customerService.closeService(id, closeDate, dutyService);
            redirectAttributes.addFlashAttribute("success",
                    "Service closed. Billed amount for " + closed.getServiceClosedDate().withDayOfMonth(1)
                            + " to " + closed.getServiceClosedDate() + ": " + closed.getBilledAmount());
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/customers/" + id;
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id:\\d+}/recalculate")
    public String recalculate(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            Customer closed = customerService.recalculateBilledAmount(id, dutyService);
            redirectAttributes.addFlashAttribute("success",
                    "Billed amount updated: " + closed.getBilledAmount());
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/customers/" + id;
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id:\\d+}/documents")
    public String upload(@PathVariable Long id,
                         @RequestParam("documents") MultipartFile[] documents,
                         RedirectAttributes redirectAttributes) {
        log.info("Uploading customer documents for id [{}], count [{}]", id, documents == null ? 0 : documents.length);
        try {
            customerService.addDocuments(id, documents);
            redirectAttributes.addFlashAttribute("success", "Documents uploaded.");
        } catch (BusinessException ex) {
            log.error("Customer document upload failed for id [{}]", id, ex);
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/customers/" + id;
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id:\\d+}/documents/{docId}/sign")
    public String sendServiceAgreementForSigning(@PathVariable Long id,
                                                 @PathVariable Long docId,
                                                 RedirectAttributes redirectAttributes) {
        try {
            customerService.sendServiceAgreementForSigning(id, docId);
            redirectAttributes.addFlashAttribute("success",
                    "Service agreement sent for customer signature by email and/or WhatsApp.");
        } catch (BusinessException ex) {
            log.error("Service agreement delivery failed for customer [{}], document [{}]", id, docId, ex);
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/customers/" + id;
    }

    @GetMapping("/{id:\\d+}/documents/{docId}")
    public ResponseEntity<Resource> download(@PathVariable Long id, @PathVariable Long docId) {
        CustomerDocument document = customerService.getDocument(id, docId);
        Resource resource = fileStorageService.load(document);
        String filename = document.getOriginalFilename() == null ? "document" : document.getOriginalFilename();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(
                        document.getContentType() == null ? "application/octet-stream" : document.getContentType()))
                .body(resource);
    }

    private YearMonth parseMonth(String month) {
        if (month == null || month.trim().isEmpty()) {
            return YearMonth.from(LocalDate.now());
        }
        return YearMonth.parse(month.trim());
    }

    private CustomerForm toForm(Customer customer) {
        CustomerForm form = new CustomerForm();
        form.setMobileNo(customer.getMobileNo());
        form.setAddress(customer.getAddress());
        form.setPatientName(customer.getPatientName());
        form.setGender(customer.getGender() == null ? "" : customer.getGender().name());
        form.setAge(customer.getAge());
        form.setMedicalHistory(customer.getMedicalHistory());
        form.setServiceStartDate(customer.getServiceStartDate());
        form.setServiceType(customer.getServiceType().name());
        form.setCharges(customer.getCharges());
        form.setAdvancePayment(customer.getAdvancePayment());
        form.setEmployeeId(customer.getAssignedEmployee() == null ? null : customer.getAssignedEmployee().getId());
        form.setCustomerType(customer.getCustomerType() == null ? "INDIVIDUAL" : customer.getCustomerType());
        form.setVendorId(customer.getVendor() == null ? null : customer.getVendor().getId());
        form.setStatus(customer.getStatus().name());
        form.setEmail(customer.getEmail());
        return form;
    }
}
