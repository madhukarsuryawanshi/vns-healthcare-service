package com.vns.healthcare.web;

import com.vns.healthcare.entity.Vendor;
import com.vns.healthcare.repository.VendorRepository;
import com.vns.healthcare.repository.CustomerRepository;
import com.vns.healthcare.repository.BusinessBankAccountRepository;
import com.vns.healthcare.service.CustomerDutyService;
import com.vns.healthcare.service.VendorService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.ui.Model;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Controller
@RequestMapping("/vendors")
public class VendorController {

    private static final DateTimeFormatter ROSTER_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private final VendorService vendorService;
    private final VendorRepository vendorRepository;
    private final CustomerRepository customerRepository;
    private final CustomerDutyService customerDutyService;
    private final BusinessBankAccountRepository businessBankAccountRepository;

    public VendorController(VendorService vendorService,
                            VendorRepository vendorRepository,
                            CustomerRepository customerRepository,
                            CustomerDutyService customerDutyService,
                            BusinessBankAccountRepository businessBankAccountRepository) {
        this.vendorService = vendorService;
        this.vendorRepository = vendorRepository;
        this.customerRepository = customerRepository;
        this.customerDutyService = customerDutyService;
        this.businessBankAccountRepository = businessBankAccountRepository;
    }

    @PreAuthorize("hasAuthority('customers:read') or hasAuthority('customers:write') or hasRole('ADMIN')")
    @GetMapping
    public String list(org.springframework.ui.Model model) {
        model.addAttribute("page", "customers");
        model.addAttribute("vendors", vendorRepository.findAll());
        return "vendors/list";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("page", "customers");
        return "vendors/form";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping
    public Object create(@RequestParam String vendorName,
                         @RequestParam(required = false) String emailId,
                         @RequestParam(required = false) String address,
                         @RequestParam(required = false) String mobileNo,
                         @RequestParam(required = false) MultipartFile document,
                         RedirectAttributes redirectAttributes,
                         HttpServletRequest request) {
        boolean ajax = "XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))
                || (request.getHeader("Accept") != null && request.getHeader("Accept").contains("application/json"));
        try {
            Vendor vendor = vendorService.create(vendorName, emailId, address, mobileNo, document);
            redirectAttributes.addFlashAttribute("success", "Vendor created successfully.");
            if (ajax) {
                return ResponseEntity.ok(Map.of("success", true, "message", "Vendor created successfully.", "vendorId", vendor.getId()));
            }
            return "redirect:/vendors";
        } catch (Exception ex) {
            if (ajax) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", ex.getMessage()));
            }
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/vendors/new";
        }
    }

    @PreAuthorize("hasAuthority('customers:read') or hasAuthority('customers:write') or hasRole('ADMIN')")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    @GetMapping("/{id}")
    public String profile(@PathVariable Long id,
                          @RequestParam(value = "month", required = false) String month,
                          Model model) {
        Vendor vendor = vendorRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Vendor not found"));
        java.time.YearMonth invoiceMonth = month == null || month.isBlank()
                ? java.time.YearMonth.now()
                : java.time.YearMonth.parse(month);
        java.time.LocalDate from = invoiceMonth.atDay(1);
        java.time.LocalDate to = invoiceMonth.atEndOfMonth();

        java.util.List<com.vns.healthcare.entity.Customer> patients = customerRepository.findByVendorId(id);
        java.math.BigDecimal grandTotal = java.math.BigDecimal.ZERO;
        java.util.List<Map<String, Object>> invoiceRows = new java.util.ArrayList<>();
        java.util.List<Map<String, Object>> rosterGroups = new java.util.ArrayList<>();
        for (com.vns.healthcare.entity.Customer patient : patients) {
            if (patient == null || patient.isClosed()) continue;
            java.util.List<com.vns.healthcare.entity.CustomerDuty> duties = customerDutyService.list(patient.getId(), from, to);
            Map<LocalDate, com.vns.healthcare.entity.CustomerDuty> dutiesByDate =
                    new HashMap<LocalDate, com.vns.healthcare.entity.CustomerDuty>();
            int billableDays = 0;
            java.util.Set<String> employeeNames = new java.util.LinkedHashSet<>();
            for (com.vns.healthcare.entity.CustomerDuty duty : duties) {
                dutiesByDate.put(duty.getDutyDate(), duty);
                if (!duty.isHold() && duty.getEmployee() != null) {
                    billableDays++;
                    String fullName = duty.getEmployee().getFullName();
                    employeeNames.add(fullName == null || fullName.isBlank() ? "Name unavailable" : fullName);
                }
            }
            java.util.List<Map<String, Object>> patientRosterRows = new java.util.ArrayList<>();
            for (LocalDate dutyDate = from; !dutyDate.isAfter(to); dutyDate = dutyDate.plusDays(1)) {
                com.vns.healthcare.entity.CustomerDuty duty = dutiesByDate.get(dutyDate);
                boolean hold = duty != null && duty.isHold();
                String assignment = "Unassigned";
                if (hold) {
                    assignment = "Hold";
                } else if (duty != null && duty.getEmployee() != null) {
                    String employeeName = duty.getEmployee().getFullName();
                    assignment = employeeName == null || employeeName.isBlank() ? "Name unavailable" : employeeName;
                }
                Map<String, Object> rosterRow = new LinkedHashMap<String, Object>();
                rosterRow.put("date", ROSTER_DATE_FORMAT.format(dutyDate));
                rosterRow.put("day", dutyDate.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH));
                rosterRow.put("assignment", assignment);
                rosterRow.put("hold", hold);
                patientRosterRows.add(rosterRow);
            }
            Map<String, Object> rosterGroup = new LinkedHashMap<String, Object>();
            rosterGroup.put("patientId", patient.getId());
            rosterGroup.put("patientName", patient.getPatientName());
            rosterGroup.put("days", patientRosterRows);
            rosterGroups.add(rosterGroup);
            java.math.BigDecimal rate = patient.getCharges() == null ? java.math.BigDecimal.ZERO : patient.getCharges();
            java.math.BigDecimal amount = rate.multiply(java.math.BigDecimal.valueOf(billableDays)).setScale(2, java.math.RoundingMode.HALF_UP);
            grandTotal = grandTotal.add(amount);
            Map<String, Object> row = new java.util.LinkedHashMap<String, Object>();
            row.put("patientId", patient.getId());
            row.put("patientName", patient.getPatientName());
            row.put("employeeLabel", employeeNames.isEmpty() ? "Unassigned" : String.join(", ", employeeNames));
            row.put("days", billableDays);
            row.put("rate", rate);
            row.put("amount", amount);
            invoiceRows.add(row);
        }

        model.addAttribute("page", "customers");
        model.addAttribute("vendor", vendor);
        model.addAttribute("bankAccounts", businessBankAccountRepository.findAll());
        model.addAttribute("invoiceMonth", invoiceMonth);
        model.addAttribute("previousMonth", invoiceMonth.minusMonths(1));
        model.addAttribute("nextMonth", invoiceMonth.plusMonths(1));
        model.addAttribute("invoiceRows", invoiceRows);
        model.addAttribute("rosterGroups", rosterGroups);
        model.addAttribute("grandTotal", grandTotal);
        return "vendors/profile";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        Vendor vendor = vendorRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Vendor not found"));
        model.addAttribute("page", "customers");
        model.addAttribute("vendor", vendor);
        return "vendors/edit";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id}/edit")
    public String update(@PathVariable Long id,
                         @RequestParam String vendorName,
                         @RequestParam(required = false) String emailId,
                         @RequestParam(required = false) String address,
                         @RequestParam(required = false) String mobileNo,
                         @RequestParam(required = false) MultipartFile document,
                         RedirectAttributes redirectAttributes) {
        try {
            vendorService.update(id, vendorName, emailId, address, mobileNo, document);
            redirectAttributes.addFlashAttribute("success", "Vendor updated successfully.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/vendors/" + id + "/edit";
        }
        return "redirect:/vendors";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            vendorService.delete(id);
            redirectAttributes.addFlashAttribute("success", "Vendor deleted successfully.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/vendors";
    }

    @PreAuthorize("hasAuthority('customers:read') or hasAuthority('customers:write') or hasRole('ADMIN')")
    @GetMapping("/{id}/document")
    public ResponseEntity<byte[]> downloadDocument(@PathVariable Long id) {
        Vendor vendor = vendorRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Vendor not found"));
        if (vendor.getDocumentData() == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + vendor.getDocumentFilename())
                .contentType(MediaType.parseMediaType(vendor.getDocumentContentType() == null ? "application/octet-stream" : vendor.getDocumentContentType()))
                .body(vendor.getDocumentData());
    }
}
