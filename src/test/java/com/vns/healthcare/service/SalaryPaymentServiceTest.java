package com.vns.healthcare.service;

import com.vns.healthcare.domain.SalaryPayStatus;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.entity.SalaryPayment;
import com.vns.healthcare.repository.SalaryPaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;

@ExtendWith(MockitoExtension.class)
class SalaryPaymentServiceTest {

    @Mock
    private SalaryPaymentRepository paymentRepository;

    @Mock
    private EmployeeService employeeService;

    @InjectMocks
    private SalaryPaymentService salaryPaymentService;

    @Test
    void mark_persistsNotesAndPaidOnForPaidStatus() {
        Employee employee = new Employee();
        employee.setId(15L);
        employee.setSalary(BigDecimal.valueOf(18000));

        when(employeeService.get(15L)).thenReturn(employee);
        when(paymentRepository.findByEmployeeIdAndPayYearAndPayMonth(15L, 2026, 5)).thenReturn(Optional.empty());

        salaryPaymentService.mark(15L, 2026, 5, SalaryPayStatus.PAID, null, "Approved by finance",
                new BigDecimal("2500.00"));

        ArgumentCaptor<SalaryPayment> captor = ArgumentCaptor.forClass(SalaryPayment.class);
        verify(paymentRepository).save(captor.capture());

        SalaryPayment saved = captor.getValue();
        assertEquals("Approved by finance", saved.getNotes());
        assertEquals(BigDecimal.valueOf(18000), saved.getAmount());
        assertEquals(new BigDecimal("2500.00"), saved.getAdvancePayment());
        assertNotNull(saved.getPaidOn());
        assertEquals(SalaryPayStatus.PAID, saved.getStatus());
    }

    @Test
    void mark_allowsEditingExistingPaidSalary() {
        Employee employee = new Employee();
        employee.setId(15L);
        employee.setSalary(BigDecimal.valueOf(18000));

        SalaryPayment existing = new SalaryPayment();
        existing.setStatus(SalaryPayStatus.PAID);
        existing.setPaidOn(LocalDate.of(2026, 5, 31));

        when(employeeService.get(15L)).thenReturn(employee);
        when(paymentRepository.findByEmployeeIdAndPayYearAndPayMonth(15L, 2026, 5))
                .thenReturn(Optional.of(existing));

        salaryPaymentService.mark(15L, 2026, 5, SalaryPayStatus.PAID,
                LocalDate.of(2026, 5, 30), "Edited paid salary", new BigDecimal("2000.00"));

        ArgumentCaptor<SalaryPayment> captor = ArgumentCaptor.forClass(SalaryPayment.class);
        verify(paymentRepository).save(captor.capture());
        SalaryPayment saved = captor.getValue();
        assertEquals(LocalDate.of(2026, 5, 30), saved.getPaidOn());
        assertEquals("Edited paid salary", saved.getNotes());
        assertEquals(new BigDecimal("2000.00"), saved.getAdvancePayment());
        assertEquals(SalaryPayStatus.PAID, saved.getStatus());
    }

    @Test
    void mark_rejectsNegativeAdvancePayment() {
        org.junit.jupiter.api.Assertions.assertThrows(
                com.vns.healthcare.exception.BusinessException.class,
                () -> salaryPaymentService.mark(15L, 2026, 5, SalaryPayStatus.IN_PROGRESS, null, null,
                        new BigDecimal("-1.00")));
    }

    @Test
    void markAll_appliesBulkStatusToEmployeeNotInCurrentPageAndPreservesOverridesAndNotes() {
        YearMonth currentMonth = YearMonth.now();
        int year = currentMonth.getYear();
        int month = currentMonth.getMonthValue();
        Employee first = new Employee();
        first.setId(15L);
        first.setSalary(BigDecimal.valueOf(18000));
        Employee second = new Employee();
        second.setId(1157L);
        second.setEmpCode("EMP-1157");
        second.setSalary(BigDecimal.valueOf(20000));
        Employee notEligible = new Employee();
        notEligible.setId(17L);
        notEligible.setJoiningDate(currentMonth.plusMonths(1).atDay(1));

        SalaryPayment existingSecond = new SalaryPayment();
        existingSecond.setEmployee(second);
        existingSecond.setPayYear(year);
        existingSecond.setPayMonth(month);
        existingSecond.setStatus(SalaryPayStatus.IN_PROGRESS);
        existingSecond.setNotes("Keep existing comment");
        existingSecond.setAdvancePayment(new BigDecimal("500.00"));
        when(employeeService.activeStaff()).thenReturn(List.of(first, second, notEligible));
        when(paymentRepository.findByEmployeeIdsAndPayYearOrderByEmployeeIdAscPayMonthAsc(anyList(), eq(year)))
                .thenReturn(List.of(existingSecond));
        when(employeeService.get(15L)).thenReturn(first);
        when(employeeService.get(1157L)).thenReturn(second);

        salaryPaymentService.markAll(year, month, List.of(15L), List.of(SalaryPayStatus.IN_PROGRESS),
                List.of("Row override"), SalaryPayStatus.PAID);

        ArgumentCaptor<SalaryPayment> captor = ArgumentCaptor.forClass(SalaryPayment.class);
        verify(paymentRepository, times(2)).save(captor.capture());
        List<SalaryPayment> saved = captor.getAllValues();
        assertEquals(SalaryPayStatus.IN_PROGRESS, saved.get(0).getStatus());
        assertEquals("Row override", saved.get(0).getNotes());
        assertEquals(SalaryPayStatus.PAID, saved.get(1).getStatus());
        assertEquals("EMP-1157", saved.get(1).getEmployee().getEmpCode());
        assertEquals("Keep existing comment", saved.get(1).getNotes());
        assertEquals(new BigDecimal("500.00"), saved.get(1).getAdvancePayment());
        assertNotNull(saved.get(1).getPaidOn());
    }

    @Test
    void markAll_rejectsMismatchedUpdateListsBeforeSaving() {
        org.junit.jupiter.api.Assertions.assertThrows(
                com.vns.healthcare.exception.BusinessException.class,
                () -> salaryPaymentService.markAll(2026, 5, List.of(15L),
                        List.of(SalaryPayStatus.PAID, SalaryPayStatus.IN_PROGRESS), List.of("Paid")));
    }

    @Test
    void monthsForEmployee_marksMonthsBeforeJoining() {
        Employee employee = new Employee();
        employee.setId(15L);
        employee.setJoiningDate(LocalDate.of(2026, 9, 15));
        when(paymentRepository.findByEmployeeIdAndPayYearOrderByPayMonthAsc(15L, 2026)).thenReturn(List.of());

        List<com.vns.healthcare.web.SalaryMonthView> months = salaryPaymentService.monthsForEmployee(employee, 2026);

        assertTrue(months.get(7).isBeforeJoining());
        assertFalse(months.get(8).isBeforeJoining());
    }
}
