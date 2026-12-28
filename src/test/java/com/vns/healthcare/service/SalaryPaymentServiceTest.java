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
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
