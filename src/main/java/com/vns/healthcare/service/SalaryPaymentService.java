package com.vns.healthcare.service;

import com.vns.healthcare.domain.SalaryPayStatus;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.entity.SalaryPayment;
import com.vns.healthcare.exception.BusinessException;
import com.vns.healthcare.repository.SalaryPaymentRepository;
import com.vns.healthcare.web.SalaryMonthView;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class SalaryPaymentService {

    private final SalaryPaymentRepository paymentRepository;
    private final EmployeeService employeeService;

    public SalaryPaymentService(SalaryPaymentRepository paymentRepository, EmployeeService employeeService) {
        this.paymentRepository = paymentRepository;
        this.employeeService = employeeService;
    }

    @Transactional(readOnly = true)
    public List<SalaryMonthView> monthsForEmployee(Employee employee, int year) {
        Map<Integer, SalaryPayment> byMonth = new LinkedHashMap<Integer, SalaryPayment>();
        for (SalaryPayment payment : paymentRepository.findByEmployeeIdAndPayYearOrderByPayMonthAsc(employee.getId(), year)) {
            byMonth.put(payment.getPayMonth(), payment);
        }
        List<SalaryMonthView> months = new ArrayList<SalaryMonthView>();
        YearMonth now = YearMonth.now();
        for (int m = 1; m <= 12; m++) {
            YearMonth ym = YearMonth.of(year, m);
            SalaryPayment payment = byMonth.get(m);
            months.add(new SalaryMonthView(ym, resolveStatus(employee, ym, payment, now), payment, ym.equals(now),
                    employee.getJoiningDate()));
        }
        return months;
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "salary-register", key = "#year")
    public Map<Employee, List<SalaryMonthView>> register(int year) {
        List<Employee> staff = employeeService.activeStaff();
        Map<Employee, List<SalaryMonthView>> rows = new LinkedHashMap<Employee, List<SalaryMonthView>>();
        if (staff == null || staff.isEmpty()) {
            return rows;
        }

        List<Long> employeeIds = new ArrayList<Long>();
        for (Employee employee : staff) {
            if (employee != null && employee.getId() != null) {
                employeeIds.add(employee.getId());
            }
        }
        Map<Long, Map<Integer, SalaryPayment>> byEmployeeMonth = new LinkedHashMap<Long, Map<Integer, SalaryPayment>>();
        for (SalaryPayment payment : paymentRepository.findByEmployeeIdsAndPayYearOrderByEmployeeIdAscPayMonthAsc(employeeIds, year)) {
            if (payment == null || payment.getEmployee() == null || payment.getEmployee().getId() == null) {
                continue;
            }
            Long employeeId = payment.getEmployee().getId();
            Map<Integer, SalaryPayment> byMonth = byEmployeeMonth.get(employeeId);
            if (byMonth == null) {
                byMonth = new LinkedHashMap<Integer, SalaryPayment>();
                byEmployeeMonth.put(employeeId, byMonth);
            }
            byMonth.put(payment.getPayMonth(), payment);
        }

        YearMonth now = YearMonth.now();
        for (Employee employee : staff) {
            if (employee == null) {
                continue;
            }
            Map<Integer, SalaryPayment> byMonth = byEmployeeMonth.get(employee.getId());
            List<SalaryMonthView> views = new ArrayList<SalaryMonthView>();
            for (int m = 1; m <= 12; m++) {
                YearMonth ym = YearMonth.of(year, m);
                SalaryPayment payment = byMonth == null ? null : byMonth.get(m);
                views.add(new SalaryMonthView(ym, resolveStatus(employee, ym, payment, now), payment, ym.equals(now),
                        employee.getJoiningDate()));
            }
            rows.put(detachEmployeeForCache(employee), views);
        }
        return rows;
    }

    @Transactional
    @CacheEvict(value = {"salary-register", "dashboard-stats"}, allEntries = true)
    public void mark(Long employeeId, int year, int month, SalaryPayStatus status, LocalDate paidOn, String notes) {
        BigDecimal existingAdvance = paymentRepository
                .findByEmployeeIdAndPayYearAndPayMonth(employeeId, year, month)
                .map(SalaryPayment::getAdvancePayment)
                .orElse(null);
        mark(employeeId, year, month, status, paidOn, notes, existingAdvance);
    }

    @Transactional
    @CacheEvict(value = {"salary-register", "dashboard-stats"}, allEntries = true)
    public void mark(Long employeeId, int year, int month, SalaryPayStatus status, LocalDate paidOn, String notes,
                     BigDecimal advancePayment) {
        if (month < 1 || month > 12) {
            throw new BusinessException("Invalid month");
        }
        if (advancePayment != null && advancePayment.signum() < 0) {
            throw new BusinessException("Advance payment cannot be negative");
        }
        Employee employee = employeeService.get(employeeId);
        SalaryPayment payment = paymentRepository
                .findByEmployeeIdAndPayYearAndPayMonth(employeeId, year, month)
                .orElse(new SalaryPayment());
        updatePayment(employee, payment, year, month, status, paidOn, notes, advancePayment);
    }

    private void updatePayment(Employee employee, SalaryPayment payment, int year, int month,
                               SalaryPayStatus status, LocalDate paidOn, String notes,
                               BigDecimal advancePayment) {
        payment.setEmployee(employee);
        payment.setPayYear(year);
        payment.setPayMonth(month);
        payment.setStatus(status);
        payment.setNotes(blankToNull(notes));
        payment.setAdvancePayment(advancePayment);
        if (status == SalaryPayStatus.PAID) {
            LocalDate effectivePaidOn = paidOn != null ? paidOn : LocalDate.now();
            payment.setPaidOn(effectivePaidOn);
            if (payment.getAmount() == null) {
                payment.setAmount(employee.getSalary());
            }
        } else {
            payment.setPaidOn(null);
        }
        paymentRepository.save(payment);
    }

    @Transactional
    @CacheEvict(value = {"salary-register", "dashboard-stats"}, allEntries = true)
    public void markAll(int year, int month, List<Long> employeeIds, List<SalaryPayStatus> statuses, List<String> notes) {
        markAll(year, month, employeeIds, statuses, notes, null);
    }

    @Transactional
    @CacheEvict(value = {"salary-register", "dashboard-stats"}, allEntries = true)
    public void markAll(int year, int month, List<Long> employeeIds, List<SalaryPayStatus> statuses,
                       List<String> notes, SalaryPayStatus bulkStatus) {
        if (month < 1 || month > 12) {
            throw new BusinessException("Invalid month");
        }
        List<Long> updateIds = employeeIds == null ? List.of() : employeeIds;
        List<SalaryPayStatus> updateStatuses = statuses == null ? List.of() : statuses;
        if (updateIds.size() != updateStatuses.size()
                || (notes != null && updateIds.size() != notes.size())) {
            throw new BusinessException("Salary status updates are incomplete");
        }
        Set<Long> uniqueEmployeeIds = new HashSet<Long>();
        Map<Long, SalaryPayStatus> statusOverrides = new LinkedHashMap<Long, SalaryPayStatus>();
        Map<Long, String> noteOverrides = new LinkedHashMap<Long, String>();
        for (int i = 0; i < updateIds.size(); i++) {
            Long employeeId = updateIds.get(i);
            if (employeeId == null || updateStatuses.get(i) == null || !uniqueEmployeeIds.add(employeeId)) {
                throw new BusinessException("Salary status updates contain invalid or duplicate employees");
            }
            statusOverrides.put(employeeId, updateStatuses.get(i));
            if (notes != null) {
                noteOverrides.put(employeeId, notes.get(i));
            }
        }
        if (bulkStatus == null && statusOverrides.isEmpty()) {
            return;
        }

        Map<Long, SalaryMonthView> applicableMonths = new LinkedHashMap<Long, SalaryMonthView>();
        for (Map.Entry<Employee, List<SalaryMonthView>> entry : register(year).entrySet()) {
            Employee employee = entry.getKey();
            if (employee == null || employee.getId() == null) {
                continue;
            }
            List<SalaryMonthView> employeeMonths = entry.getValue();
            if (employeeMonths == null || employeeMonths.size() < month) {
                continue;
            }
            SalaryMonthView salaryMonth = employeeMonths.get(month - 1);
            if (salaryMonth != null && salaryMonth.getStatus() != null) {
                applicableMonths.put(employee.getId(), salaryMonth);
            }
        }
        for (Long employeeId : statusOverrides.keySet()) {
            if (!applicableMonths.containsKey(employeeId)) {
                throw new BusinessException("Salary status cannot be set for an employee who is not eligible for this month");
            }
        }
        for (Map.Entry<Long, SalaryMonthView> entry : applicableMonths.entrySet()) {
            Long employeeId = entry.getKey();
            boolean hasOverride = statusOverrides.containsKey(employeeId);
            if (bulkStatus == null && !hasOverride) {
                continue;
            }
            SalaryMonthView salaryMonth = entry.getValue();
            SalaryPayment payment = salaryMonth.getPayment() == null
                    ? new SalaryPayment()
                    : salaryMonth.getPayment();
            String note = hasOverride && notes != null
                    ? noteOverrides.get(employeeId)
                    : payment.getNotes();
            SalaryPayStatus status = hasOverride ? statusOverrides.get(employeeId) : bulkStatus;
            Employee employee = employeeService.get(employeeId);
            updatePayment(employee, payment, year, month, status, null, note, payment.getAdvancePayment());
        }
    }

    public SalaryPayStatus resolveStatus(Employee employee, YearMonth month, SalaryPayment payment, YearMonth now) {
        if (payment != null && payment.getStatus() != null) {
            return payment.getStatus();
        }
        LocalDate start = employee.getSalaryStartDate() != null
                ? employee.getSalaryStartDate()
                : employee.getJoiningDate();
        if (start != null && month.isBefore(YearMonth.from(start))) {
            return null;
        }
        if (month.equals(now)) {
            return SalaryPayStatus.IN_PROGRESS;
        }
        if (month.isAfter(now)) {
            return null;
        }
        return SalaryPayStatus.UNPAID;
    }

    private Employee detachEmployeeForCache(Employee employee) {
        if (employee == null) {
            return null;
        }
        Employee detached = new Employee();
        detached.setId(employee.getId());
        detached.setEmpCode(employee.getEmpCode());
        detached.setFullName(employee.getFullName());
        detached.setMobileNo(employee.getMobileNo());
        detached.setJoiningDate(employee.getJoiningDate());
        detached.setDesignation(employee.getDesignation());
        detached.setStatus(employee.getStatus());
        detached.setSalary(employee.getSalary());
        detached.setSalaryStartDate(employee.getSalaryStartDate());
        detached.setKnownLanguages(employee.getKnownLanguages() == null ? new java.util.HashSet<String>() : new java.util.HashSet<String>(employee.getKnownLanguages()));
        detached.setDocuments(new java.util.ArrayList<com.vns.healthcare.entity.EmployeeDocument>());
        return detached;
    }

    private String blankToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }
}
