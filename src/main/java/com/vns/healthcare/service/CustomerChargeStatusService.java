package com.vns.healthcare.service;

import com.vns.healthcare.domain.ChargePayStatus;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.CustomerChargeStatus;
import com.vns.healthcare.exception.BusinessException;
import com.vns.healthcare.repository.CustomerChargeStatusRepository;
import com.vns.healthcare.web.CustomerChargeMonthView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class CustomerChargeStatusService {

    private final CustomerChargeStatusRepository customerChargeStatusRepository;
    private final CustomerService customerService;
    private final CustomerDutyService customerDutyService;

    public CustomerChargeStatusService(CustomerChargeStatusRepository customerChargeStatusRepository,
                                      CustomerService customerService,
                                      CustomerDutyService customerDutyService) {
        this.customerChargeStatusRepository = customerChargeStatusRepository;
        this.customerService = customerService;
        this.customerDutyService = customerDutyService;
    }

    @Transactional(readOnly = true)
    public List<CustomerChargeMonthView> monthsForCustomer(Customer customer, int year) {
        Map<Integer, CustomerChargeStatus> byMonth = new LinkedHashMap<Integer, CustomerChargeStatus>();
        for (CustomerChargeStatus status : customerChargeStatusRepository.findByCustomerIdAndPayYearOrderByPayMonthAsc(customer.getId(), year)) {
            byMonth.put(status.getPayMonth(), status);
        }
        List<CustomerChargeMonthView> months = new ArrayList<CustomerChargeMonthView>();
        YearMonth now = YearMonth.now();
        for (int m = 1; m <= 12; m++) {
            YearMonth ym = YearMonth.of(year, m);
            CustomerChargeStatus record = byMonth.get(m);
            LocalDate monthFrom = ym.atDay(1);
            LocalDate monthTo = ym.atEndOfMonth();
            if (customer.getServiceStartDate() != null && monthFrom.isBefore(customer.getServiceStartDate())) {
                monthFrom = customer.getServiceStartDate();
            }
            if (customer.getServiceClosedDate() != null && monthTo.isAfter(customer.getServiceClosedDate())) {
                monthTo = customer.getServiceClosedDate();
            }
            BigDecimal perDayCharges = customer.getCharges() == null ? BigDecimal.ZERO : customer.getCharges();
            long billableDays = 0;
            if (!ym.isAfter(now)) {
                LocalDate day = monthFrom;
                while (!day.isAfter(monthTo)) {
                    billableDays++;
                    day = day.plusDays(1);
                }
            }
            BigDecimal totalAmount = perDayCharges.multiply(BigDecimal.valueOf(billableDays)).setScale(2, RoundingMode.HALF_UP);
            months.add(new CustomerChargeMonthView(ym, resolveStatus(ym, record, now), record, customer.getServiceStartDate(), totalAmount));
        }
        return months;
    }

    @Transactional
    public void save(Long customerId, int year, int month, ChargePayStatus status, LocalDate paidOn, BigDecimal receivedAmount, String remarks) {
        if (month < 1 || month > 12) {
            throw new BusinessException("Invalid month");
        }
        Customer customer = customerService.get(customerId);
        YearMonth targetMonth = YearMonth.of(year, month);
        LocalDate startDate = customer.getServiceStartDate();
        if (startDate != null && targetMonth.isBefore(YearMonth.from(startDate))) {
            throw new BusinessException("This month is before the service start date and cannot be edited.");
        }
        if (receivedAmount != null && receivedAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("Received amount cannot be negative.");
        }

        LocalDate monthFrom = targetMonth.atDay(1);
        LocalDate monthTo = targetMonth.atEndOfMonth();
        if (startDate != null && monthFrom.isBefore(startDate)) {
            monthFrom = startDate;
        }
        if (customer.getServiceClosedDate() != null && monthTo.isAfter(customer.getServiceClosedDate())) {
            monthTo = customer.getServiceClosedDate();
        }
        BigDecimal perDay = customer.getCharges() == null ? BigDecimal.ZERO : customer.getCharges();
        long billableDays = 0;
        if (!targetMonth.isAfter(YearMonth.now())) {
            LocalDate day = monthFrom;
            while (!day.isAfter(monthTo)) {
                billableDays++;
                day = day.plusDays(1);
            }
        }
        BigDecimal perDayCharges = customer.getCharges() == null ? BigDecimal.ZERO : customer.getCharges();
        BigDecimal monthlyTotal = perDayCharges.multiply(BigDecimal.valueOf(billableDays)).setScale(2, RoundingMode.HALF_UP);
        if (receivedAmount != null && receivedAmount.compareTo(monthlyTotal) > 0) {
            throw new BusinessException("Received amount cannot be greater than monthly total amount " + monthlyTotal.toPlainString() + ".");
        }

        CustomerChargeStatus record = customerChargeStatusRepository
                .findByCustomerIdAndPayYearAndPayMonth(customerId, year, month)
                .orElse(new CustomerChargeStatus());

        record.setCustomer(customer);
        record.setPayYear(year);
        record.setPayMonth(month);
        record.setStatus(status == null ? ChargePayStatus.UNPAID : status);
        BigDecimal receivedAmountValue = receivedAmount == null ? BigDecimal.ZERO : receivedAmount;
        record.setReceivedAmount(receivedAmountValue);
        BigDecimal balanceAmount = monthlyTotal.subtract(receivedAmountValue);
        record.setBalanceAmount(balanceAmount.compareTo(BigDecimal.ZERO) < 0
                ? BigDecimal.ZERO
                : balanceAmount.setScale(2, RoundingMode.HALF_UP));
        record.setRemarks(blankToNull(remarks));
        if (record.getStatus() == ChargePayStatus.PAID) {
            record.setPaidOn(paidOn == null ? LocalDate.now() : paidOn);
        } else {
            record.setPaidOn(null);
        }
        customerChargeStatusRepository.save(record);
    }

    public ChargePayStatus resolveStatus(YearMonth month, CustomerChargeStatus record, YearMonth now) {
        if (record != null && record.getStatus() != null) {
            return record.getStatus();
        }
        if (month.equals(now)) {
            return ChargePayStatus.IN_PROGRESS;
        }
        if (month.isAfter(now)) {
            return null;
        }
        return ChargePayStatus.UNPAID;
    }

    private String blankToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }
}
