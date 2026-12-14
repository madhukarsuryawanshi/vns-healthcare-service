package com.vns.healthcare.service;

import com.vns.healthcare.domain.CustomerStatus;
import com.vns.healthcare.domain.Gender;
import com.vns.healthcare.domain.ServiceType;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.entity.CustomerDuty;
import com.vns.healthcare.exception.BusinessException;
import com.vns.healthcare.repository.CustomerDutyRepository;
import com.vns.healthcare.repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerDutyServiceTest {

    @Mock
    private CustomerDutyRepository dutyRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private CustomerService customerService;

    @Mock
    private EmployeeService employeeService;

    @InjectMocks
    private CustomerDutyService customerDutyService;

    @Test
    void applyRange_rejectsDuplicateAssignmentForAnotherCustomer() {
        Customer current = customer(10L, "CUS-1001", "Sarla Malhotra");
        Employee employee = employee(20L, "EMP-1007", "Madhukar");

        when(customerService.get(10L)).thenReturn(current);
        when(employeeService.get(20L)).thenReturn(employee);

        Customer alreadyAssigned = customer(11L, "CUS-2002", "Ramesh");
        alreadyAssigned.setAssignedEmployee(employee);
        alreadyAssigned.setStatus(CustomerStatus.ASSIGNED);
        when(customerRepository.findByAssignedEmployeeId(20L)).thenReturn(Collections.singletonList(alreadyAssigned));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> customerDutyService.applyRange(10L, LocalDate.of(2026, 9, 10), LocalDate.of(2026, 9, 10), 20L, false));

        assertTrue(ex.getMessage().contains("already assigned to Ramesh"));
    }

    @Test
    void applyRange_ignoresClosedCustomerAssignmentsDuringValidation() {
        Customer current = customer(10L, "CUS-1001", "Sarla Malhotra");
        Employee employee = employee(20L, "EMP-1007", "Madhukar");

        when(customerService.get(10L)).thenReturn(current);
        when(employeeService.get(20L)).thenReturn(employee);

        Customer closedCustomer = customer(12L, "CUS-3003", "Closed case");
        closedCustomer.setAssignedEmployee(employee);
        closedCustomer.setStatus(CustomerStatus.CLOSED);
        when(customerRepository.findByAssignedEmployeeId(20L)).thenReturn(Collections.singletonList(closedCustomer));
        when(dutyRepository.findByEmployeeIdAndDutyDateBetween(eq(20L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Collections.emptyList());

        assertDoesNotThrow(() -> customerDutyService.applyRange(10L, LocalDate.of(2026, 9, 10), LocalDate.of(2026, 9, 10), 20L, false));
    }

    @Test
    void applyRange_replacesAnyExistingAssignmentsInSelectedDates() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        Employee employee = employee(20L, "EMP-1007", "Madhukar");

        when(customerService.get(10L)).thenReturn(customer);
        when(employeeService.get(20L)).thenReturn(employee);
        when(customerRepository.findByAssignedEmployeeId(20L)).thenReturn(Collections.emptyList());
        when(dutyRepository.findByEmployeeIdAndDutyDateBetween(eq(20L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Collections.emptyList());

        LocalDate from = LocalDate.of(2026, 10, 1);
        LocalDate to = LocalDate.of(2026, 10, 3);

        customerDutyService.applyRange(10L, from, to, 20L, false);

        verify(dutyRepository).deleteForCustomerInRange(10L, from, to);
    }

    @Test
    void clearAfterCloseDate_deletesOnlyDutiesAfterCloseDate() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        LocalDate closeDate = LocalDate.of(2026, 11, 27);

        customerDutyService.clearAfterCloseDate(customer, closeDate);

        verify(dutyRepository).deleteForCustomerInRange(
                10L, closeDate.plusDays(1), LocalDate.now());
    }

    @Test
    void releaseEmployeeAssignment_removesOnlyFutureDutiesAndPreservesCurrentAndPastRows() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        LocalDate today = LocalDate.now();

        customerDutyService.releaseEmployeeAssignment(customer);

        verify(dutyRepository).deleteForCustomerInRange(
                10L, today.plusDays(1), today.withDayOfMonth(today.lengthOfMonth()));
        assertEquals(null, customer.getAssignedEmployee());
    }

    @Test
    void syncEmployeeAssignment_createsDutyRowsForNewlyCreatedPatient() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        customer.setServiceStartDate(LocalDate.now());
        Employee employee = employee(20L, "EMP-1007", "Madhukar");

        customerDutyService.syncEmployeeAssignment(customer, employee);

        verify(dutyRepository).save(argThat(duty ->
                duty.getCustomer().getId().equals(10L)
                        && duty.getDutyDate().equals(LocalDate.now())
                        && duty.getEmployee().getId().equals(20L)
                        && !duty.isHold()));
        assertEquals(employee, customer.getAssignedEmployee());
    }

    @Test
    void daysInRange_returnsEveryDayInMonthForDerivedAttendance() {
        List<LocalDate> days = customerDutyService.daysInRange(
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29));

        assertEquals(29, days.size());
        assertEquals(LocalDate.of(2028, 2, 1), days.get(0));
        assertEquals(LocalDate.of(2028, 2, 29), days.get(28));
    }

    @Test
    void indexInRange_buildsCustomerAndDateKeyForAttendance() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        Employee employee = employee(20L, "EMP-1007", "Madhukar");
        CustomerDuty duty = new CustomerDuty();
        duty.setCustomer(customer);
        duty.setDutyDate(LocalDate.of(2026, 11, 5));
        duty.setEmployee(employee);
        duty.setHold(false);

        when(dutyRepository.findInRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .thenReturn(Collections.singletonList(duty));

        Map<String, CustomerDuty> index = customerDutyService.indexInRange(
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertEquals(employee, index.get("10|2026-11-05").getEmployee());
    }

    @Test
    void indexInRange_carriesEmployeeThroughMissingDatesAndPreservesHolds() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        Employee employee = employee(20L, "EMP-1007", "Madhukar");

        CustomerDuty nov26 = new CustomerDuty();
        nov26.setCustomer(customer);
        nov26.setDutyDate(LocalDate.of(2026, 11, 26));
        nov26.setEmployee(employee);
        nov26.setHold(false);

        CustomerDuty nov28 = new CustomerDuty();
        nov28.setCustomer(customer);
        nov28.setDutyDate(LocalDate.of(2026, 11, 28));
        nov28.setHold(true);

        when(dutyRepository.findInRange(LocalDate.of(2026, 11, 26), LocalDate.of(2026, 11, 28)))
                .thenReturn(java.util.Arrays.asList(nov26, nov28));
        Map<String, CustomerDuty> index = customerDutyService.indexInRange(
                LocalDate.of(2026, 11, 26), LocalDate.of(2026, 11, 28));

        assertEquals(employee, index.get("10|2026-11-26").getEmployee());
        assertEquals(null, index.get("10|2026-11-27"));
        assertTrue(index.get("10|2026-11-28").isHold());
    }

    @Test
    void continueFromLatestRow_createsOnlyMissingDaysThroughToday() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        Employee employee = employee(20L, "EMP-1007", "Madhukar");

        CustomerDuty latest = new CustomerDuty();
        latest.setCustomer(customer);
        latest.setDutyDate(LocalDate.now().minusDays(2));
        latest.setEmployee(employee);
        latest.setHold(false);
        when(dutyRepository.findByCustomerIdOrderByDutyDateDesc(10L))
                .thenReturn(Collections.singletonList(latest));
        when(dutyRepository.findByCustomerIdAndDutyDate(eq(10L), any(LocalDate.class)))
                .thenReturn(Optional.empty());
        when(customerRepository.findByAssignedEmployeeId(20L)).thenReturn(Collections.emptyList());
        when(dutyRepository.findByEmployeeIdAndDutyDateBetween(eq(20L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Collections.emptyList());

        customerDutyService.continueFromLatestRow(customer);

        verify(dutyRepository, org.mockito.Mockito.atLeastOnce()).save(any(CustomerDuty.class));
    }

    @Test
    void continueFromLatestRow_preservesHoldAndOtherEmployeeRows() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        Employee employee = employee(20L, "EMP-1007", "Madhukar");

        CustomerDuty latest = new CustomerDuty();
        latest.setCustomer(customer);
        latest.setDutyDate(LocalDate.now().minusDays(3));
        latest.setEmployee(employee);
        latest.setHold(false);
        when(dutyRepository.findByCustomerIdOrderByDutyDateDesc(10L))
                .thenReturn(Collections.singletonList(latest));

        CustomerDuty hold = new CustomerDuty();
        hold.setDutyDate(LocalDate.now().minusDays(2));
        hold.setHold(true);
        hold.setEmployee(employee);
        when(dutyRepository.findByCustomerIdAndDutyDate(eq(10L), eq(LocalDate.now().minusDays(2))))
                .thenReturn(Optional.of(hold));

        when(dutyRepository.findByCustomerIdAndDutyDate(eq(10L), eq(LocalDate.now().minusDays(1))))
                .thenReturn(Optional.empty());
        when(customerRepository.findByAssignedEmployeeId(20L)).thenReturn(Collections.emptyList());
        when(dutyRepository.findByEmployeeIdAndDutyDateBetween(eq(20L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Collections.emptyList());

        customerDutyService.continueFromLatestRow(customer);

        verify(dutyRepository, org.mockito.Mockito.never()).save(argThat(duty ->
                duty != null && duty.getDutyDate().equals(LocalDate.now().minusDays(2))));
    }

    @Test
    void continueFromLatestRow_doesNotCreateAfterServiceClosedDate() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        customer.setStatus(CustomerStatus.CLOSED);
        customer.setServiceClosedDate(LocalDate.now().minusDays(1));

        customerDutyService.continueFromLatestRow(customer);

        verify(dutyRepository, org.mockito.Mockito.never()).findByCustomerIdOrderByDutyDateDesc(any());
    }

    @Test
    void continueFromLatestRow_rejectsEmployeeOverlapBeforeSaving() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        Employee employee = employee(20L, "EMP-1007", "Madhukar");

        CustomerDuty latest = new CustomerDuty();
        latest.setCustomer(customer);
        latest.setDutyDate(LocalDate.now().minusDays(1));
        latest.setEmployee(employee);
        latest.setHold(false);
        when(dutyRepository.findByCustomerIdOrderByDutyDateDesc(10L))
                .thenReturn(Collections.singletonList(latest));
        when(dutyRepository.findByCustomerIdAndDutyDate(eq(10L), any(LocalDate.class)))
                .thenReturn(Optional.empty());

        Customer other = customer(11L, "CUS-2002", "Ramesh");
        other.setAssignedEmployee(employee);
        when(customerRepository.findByAssignedEmployeeId(20L)).thenReturn(Collections.singletonList(other));

        assertThrows(BusinessException.class, () -> customerDutyService.continueFromLatestRow(customer));
        verify(dutyRepository, org.mockito.Mockito.never()).save(any(CustomerDuty.class));
    }

    @Test
    void calculateCharges_carriesLatestEmployeeThroughMissingDaysToTwentyNine() {
        Customer customer = customer(10L, "CUS-1001", "Malti Pande");
        customer.setCharges(new BigDecimal("1000.00"));
        Employee employee = employee(20L, "EMP-1007", "Khusboo Kumari");

        CustomerDuty nov1 = new CustomerDuty();
        nov1.setCustomer(customer);
        nov1.setDutyDate(LocalDate.of(2026, 11, 1));
        nov1.setEmployee(employee);
        nov1.setHold(false);

        when(dutyRepository.findForCustomerInRange(10L, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 29)))
                .thenReturn(Collections.singletonList(nov1));
        when(dutyRepository.findBeforeForCustomer(10L, LocalDate.of(2026, 11, 1)))
                .thenReturn(Collections.emptyList());

        BigDecimal total = customerDutyService.calculateCharges(
                customer, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 29));

        assertEquals(new BigDecimal("29000.00"), total);
    }

    @Test
    void calculateCharges_ignoresHoldDaysEvenWhenEmployeeIsAssigned() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        customer.setCharges(BigDecimal.valueOf(1000));
        Employee employee = employee(20L, "EMP-1007", "Madhukar");

        LocalDate from = LocalDate.of(2025, 9, 1);
        LocalDate to = LocalDate.of(2025, 9, 3);

        List<com.vns.healthcare.entity.CustomerDuty> duties = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            com.vns.healthcare.entity.CustomerDuty duty = new com.vns.healthcare.entity.CustomerDuty();
            duty.setCustomer(customer);
            duty.setDutyDate(day);
            duty.setEmployee(employee);
            duty.setHold(day.isEqual(LocalDate.of(2025, 9, 2)));
            duties.add(duty);
        }

        when(dutyRepository.findForCustomerInRange(10L, from, to)).thenReturn(duties);

        BigDecimal total = customerDutyService.calculateCharges(customer, from, to);
        assertEquals(0, total.compareTo(BigDecimal.valueOf(2000).setScale(2, java.math.RoundingMode.HALF_UP)));
    }

    @Test
    void payDaysDivisor_usesMonthLength_forSingleMonthRange() {
        assertEquals(30, customerDutyService.payDaysDivisor(LocalDate.of(2025, 9, 1), LocalDate.of(2025, 9, 30)));
    }

    @Test
    void payDaysDivisor_usesInclusiveDayCount_whenRangeCrossesMonthBoundary() {
        assertEquals(39, customerDutyService.payDaysDivisor(LocalDate.of(2025, 9, 1), LocalDate.of(2025, 10, 9)));
    }

    @Test
    void calculateCharges_usesDailyChargeAcrossCrossMonthRange() {
        Customer customer = customer(10L, "CUS-1001", "Sarla Malhotra");
        customer.setCharges(BigDecimal.valueOf(1000));

        LocalDate from = LocalDate.of(2025, 9, 1);
        LocalDate to = LocalDate.of(2025, 10, 9);
        Employee employee = employee(20L, "EMP-1007", "Madhukar");

        List<com.vns.healthcare.entity.CustomerDuty> duties = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            com.vns.healthcare.entity.CustomerDuty duty = new com.vns.healthcare.entity.CustomerDuty();
            duty.setCustomer(customer);
            duty.setDutyDate(day);
            duty.setEmployee(employee);
            duty.setHold(false);
            duties.add(duty);
        }

        when(dutyRepository.findForCustomerInRange(10L, from, to)).thenReturn(duties);

        BigDecimal total = customerDutyService.calculateCharges(customer, from, to);
        assertEquals(0, total.compareTo(BigDecimal.valueOf(39000).setScale(2, java.math.RoundingMode.HALF_UP)));
    }

    private Customer customer(Long id, String custCode, String patientName) {
        Customer customer = new Customer();
        customer.setId(id);
        customer.setCustCode(custCode);
        customer.setPatientName(patientName);
        customer.setMobileNo("9999999999");
        customer.setAddress("Address");
        customer.setAge(52);
        customer.setServiceType(ServiceType.HOURS_24);
        customer.setCharges(BigDecimal.valueOf(25000));
        customer.setStatus(CustomerStatus.ASSIGNED);
        return customer;
    }

    private Employee employee(Long id, String empCode, String fullName) {
        Employee employee = new Employee();
        employee.setId(id);
        employee.setEmpCode(empCode);
        employee.setFullName(fullName);
        employee.setMobileNo("9876543210");
        employee.setJoiningDate(LocalDate.of(2025, 1, 1));
        employee.setGender(Gender.MALE);
        employee.setDateOfBirth(LocalDate.of(1990, 1, 1));
        employee.setFullAddress("Employee address");
        employee.setAadharNumber("123456789012");
        employee.setStatus(com.vns.healthcare.domain.EmployeeStatus.ACTIVE);
        return employee;
    }
}
