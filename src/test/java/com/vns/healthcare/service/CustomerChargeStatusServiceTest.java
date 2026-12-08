package com.vns.healthcare.service;

import com.vns.healthcare.domain.ChargePayStatus;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.exception.BusinessException;
import com.vns.healthcare.repository.CustomerChargeStatusRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerChargeStatusServiceTest {

    @Mock
    private CustomerChargeStatusRepository customerChargeStatusRepository;
    @Mock
    private CustomerService customerService;
    @Mock
    private CustomerDutyService customerDutyService;

    @Test
    void saveRejectsNegativeReceivedAmount() {
        CustomerChargeStatusService service = new CustomerChargeStatusService(customerChargeStatusRepository, customerService, customerDutyService);
        Customer customer = new Customer();
        customer.setId(10L);
        when(customerService.get(10L)).thenReturn(customer);

        assertThrows(BusinessException.class, () -> service.save(10L, 2026, 11, ChargePayStatus.PAID,
                LocalDate.of(2026, 11, 29), new BigDecimal("-1.00"), "test"));
    }

    @Test
    void savePersistsReceivedAmount() {
        CustomerChargeStatusService service = new CustomerChargeStatusService(
                customerChargeStatusRepository, customerService, customerDutyService);
        Customer customer = new Customer();
        customer.setId(10L);
        customer.setCharges(new BigDecimal("1000.00"));
        customer.setServiceStartDate(LocalDate.of(2026, 1, 1));
        when(customerService.get(10L)).thenReturn(customer);
        when(customerChargeStatusRepository.findByCustomerIdAndPayYearAndPayMonth(10L, 2026, 11))
                .thenReturn(java.util.Optional.empty());

        service.save(10L, 2026, 11, ChargePayStatus.PAID,
                LocalDate.of(2026, 11, 29), new BigDecimal("25000.00"), "test");

        verify(customerChargeStatusRepository).save(org.mockito.ArgumentMatchers.argThat(record ->
                record.getReceivedAmount().compareTo(new BigDecimal("25000.00")) == 0
                        && record.getBalanceAmount().compareTo(new BigDecimal("5000.00")) == 0
                        && record.getPaidOn().equals(LocalDate.of(2026, 11, 29))));
    }

    @Test
    void totalAmountUsesMonthLengthAndPerDayCharge() {
        CustomerChargeStatusService service = new CustomerChargeStatusService(
                customerChargeStatusRepository, customerService, customerDutyService);
        Customer customer = new Customer();
        customer.setId(10L);
        customer.setCharges(new BigDecimal("1000.00"));
        customer.setServiceStartDate(LocalDate.of(2026, 1, 1));
        when(customerChargeStatusRepository.findByCustomerIdAndPayYearOrderByPayMonthAsc(10L, 2026))
                .thenReturn(Collections.emptyList());

        var months = service.monthsForCustomer(customer, 2026);

        assertEquals(new BigDecimal("31000.00"), months.get(9).getTotalAmount());
        assertEquals(new BigDecimal("30000.00"), months.get(10).getTotalAmount());
    }
}
