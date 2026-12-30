package com.vns.healthcare.web;

import com.vns.healthcare.domain.SalaryPayStatus;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.exception.BusinessException;
import com.vns.healthcare.service.SalaryPaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Controller
@RequestMapping("/salary")
public class SalaryController {

    private static final Logger log = LoggerFactory.getLogger(SalaryController.class);

    private final SalaryPaymentService salaryPaymentService;

    public SalaryController(SalaryPaymentService salaryPaymentService) {
        this.salaryPaymentService = salaryPaymentService;
    }

    @GetMapping
    public String register(@RequestParam(value = "year", required = false) Integer year,
                           @RequestParam(value = "month", required = false) Integer month,
                           @RequestParam(value = "sort", required = false, defaultValue = "empCode") String sort,
                           @RequestParam(value = "dir", required = false, defaultValue = "asc") String dir,
                           @RequestParam(value = "page", required = false, defaultValue = "0") int page,
                           @RequestParam(value = "size", required = false, defaultValue = "10") int size,
                           Model model,
                           org.springframework.security.core.Authentication authentication,
                           org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes) {
        // If the user does not have salary read access, redirect out with a flash message
        boolean hasSalaryRead = false;
        boolean hasSalaryWrite = false;
        boolean isAdmin = false;
        if (authentication != null && authentication.isAuthenticated()) {
            for (org.springframework.security.core.GrantedAuthority a : authentication.getAuthorities()) {
                String auth = a.getAuthority();
                if ("salary:read".equalsIgnoreCase(auth)) hasSalaryRead = true;
                if ("salary:write".equalsIgnoreCase(auth)) hasSalaryWrite = true;
                if (("ROLE_ADMIN").equalsIgnoreCase(auth)) isAdmin = true;
            }
        }
        if (!(hasSalaryRead || hasSalaryWrite || isAdmin)) {
            log.warn("Denied salary access for user [{}]", authentication != null ? authentication.getName() : "anonymous");
            redirectAttributes.addFlashAttribute("error", "You do not have permission, Please contact your Admin");
            return "redirect:/";
        }
        int y = year == null ? YearMonth.now().getYear() : year;
        int selectedMonth = month == null ? YearMonth.now().getMonthValue() : Math.max(1, Math.min(12, month));
        int safePage = Math.max(page, 0);
        int safeSize = Math.max(size, 1);
        log.info("Loading salary register for [{}-{}], sort [{}], dir [{}], page [{}], size [{}]",
                y, selectedMonth, sort, dir, safePage, safeSize);
        Map<Employee, List<SalaryMonthView>> rows = salaryPaymentService.register(y);
        List<Map.Entry<Employee, List<SalaryMonthView>>> rowEntries = new ArrayList<Map.Entry<Employee, List<SalaryMonthView>>>(rows.entrySet());
        rowEntries.sort(sortSalaryRows(sort, dir));
        int totalRows = rowEntries.size();
        int totalPages = totalRows == 0 ? 1 : (int) Math.ceil(totalRows / (double) safeSize);
        int boundedPage = totalPages <= 1 ? 0 : Math.min(safePage, totalPages - 1);
        int start = boundedPage * safeSize;
        int end = Math.min(start + safeSize, totalRows);
        List<Map.Entry<Employee, List<SalaryMonthView>>> pageEntries = start >= totalRows ? new ArrayList<>() : rowEntries.subList(start, end);
        List<String> monthNames = new ArrayList<String>();
        for (int m = 1; m <= 12; m++) {
            monthNames.add(YearMonth.of(y, m).getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH));
        }
        model.addAttribute("page", "salary");
        model.addAttribute("year", y);
        model.addAttribute("selectedMonth", selectedMonth);
        model.addAttribute("sort", sort);
        model.addAttribute("dir", dir);
        model.addAttribute("pageNumber", boundedPage);
        model.addAttribute("pageSize", safeSize);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("totalRows", totalRows);
        model.addAttribute("monthNames", monthNames);
        model.addAttribute("rows", pageEntries);
        log.debug("Salary register page prepared with {} rows on page {} of {}", pageEntries.size(), boundedPage + 1, totalPages);
        return "salary/list";
    }

    private Comparator<Map.Entry<Employee, List<SalaryMonthView>>> sortSalaryRows(String sort, String dir) {
        Comparator<Map.Entry<Employee, List<SalaryMonthView>>> comparator;
        if ("fullName".equalsIgnoreCase(sort)) {
            comparator = Comparator.comparing(e -> e.getKey().getFullName() == null ? "" : e.getKey().getFullName(), Comparator.nullsLast(String::compareToIgnoreCase));
        } else if ("salary".equalsIgnoreCase(sort)) {
            comparator = Comparator.comparing(e -> e.getKey().getSalary() == null ? BigDecimal.ZERO : e.getKey().getSalary(), Comparator.nullsLast(BigDecimal::compareTo));
        } else {
            comparator = Comparator.comparing(e -> e.getKey().getEmpCode() == null ? "" : e.getKey().getEmpCode(), Comparator.nullsLast(String::compareToIgnoreCase));
        }
        if ("desc".equalsIgnoreCase(dir)) {
            comparator = comparator.reversed();
        }
        return comparator;
    }

    @PostMapping("/bulk")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('salary:write') or hasRole('ADMIN')")
    public String markAll(@RequestParam int year,
                          @RequestParam int month,
                          @RequestParam(required = false) List<Long> employeeIds,
                          @RequestParam(required = false) List<SalaryPayStatus> statuses,
                          @RequestParam(required = false) List<String> notes,
                          @RequestParam(required = false) SalaryPayStatus bulkStatus,
                          RedirectAttributes redirectAttributes) {
        int updateCount = employeeIds == null ? 0 : employeeIds.size();
        log.info("Saving [{}] salary status updates for [{}-{}] with bulk status [{}]",
                updateCount, year, month, bulkStatus);
        try {
            salaryPaymentService.markAll(year, month, employeeIds, statuses, notes, bulkStatus);
            redirectAttributes.addFlashAttribute("success", "Salary statuses saved.");
        } catch (BusinessException ex) {
            log.warn("Failed to save salary status updates for [{}-{}]: {}", year, month, ex.getMessage());
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/salary?year=" + year + "&month=" + month;
    }

    @PostMapping
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('salary:write') or hasRole('ADMIN')")
    public String mark(@RequestParam Long employeeId,
                       @RequestParam int year,
                       @RequestParam int month,
                       @RequestParam SalaryPayStatus status,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paidOn,
                       @RequestParam(required = false) String notes,
                       @RequestParam(required = false) String anchor,
                       @RequestHeader(value = "X-Requested-With", required = false) String requestedWith,
                       RedirectAttributes redirectAttributes) {
        log.info("Saving salary status for employee [{}] year [{}] month [{}] status [{}]", employeeId, year, month, status);
        try {
            salaryPaymentService.mark(employeeId, year, month, status, paidOn, notes);
            redirectAttributes.addFlashAttribute("success", "Salary status saved.");
            log.info("Salary status saved for employee [{}] year [{}] month [{}]", employeeId, year, month);
        } catch (BusinessException ex) {
            log.warn("Failed to save salary status for employee [{}]: {}", employeeId, ex.getMessage());
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        String redirect = "redirect:/salary?year=" + year + "&month=" + month;
        if (anchor != null && !anchor.trim().isEmpty()) {
            redirect += "#" + anchor.trim();
        }
        return redirect;
    }
}
